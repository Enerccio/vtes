package com.github.enerccio.vtes.dsl.compile;

import com.github.enerccio.vtes.cards.CardType;
import com.github.enerccio.vtes.cards.Clans;
import com.github.enerccio.vtes.cards.DisciplineLevel;
import com.github.enerccio.vtes.dsl.Diagnostic;
import com.github.enerccio.vtes.dsl.Near;
import com.github.enerccio.vtes.dsl.ast.Ast;
import com.github.enerccio.vtes.dsl.catalog.Catalog;
import com.github.enerccio.vtes.dsl.catalog.Param;
import com.github.enerccio.vtes.dsl.catalog.Primitive;
import com.github.enerccio.vtes.dsl.catalog.Primitive.Place;
import com.github.enerccio.vtes.dsl.catalog.Property;
import com.github.enerccio.vtes.dsl.catalog.Timing;
import com.github.enerccio.vtes.dsl.catalog.Type;
import com.github.enerccio.vtes.dsl.catalog.Values;
import com.github.enerccio.vtes.dsl.ir.Ir;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;

/**
 * AST → IR for one card: resolves every name against the catalog and the scope, type-checks expressions and argument
 * lists, checks which statements are allowed where, and merges card-level members into each mode. Errors are collected
 * as diagnostics; compilation goes on after an error so one run reports them all.
 */
public final class Compiler {

    /** What a block may contain. */
    private enum Ctx {
        /** {@code effect}, {@code terms}, {@code passes}, trigger bodies: effects and modifiers (modifiers last the action). */
        EFFECT,
        /** {@code cost}: only costable primitives, plus choices. */
        COST,
        /** {@code static} and {@code act}: modifiers only, recomputed on read. */
        MODIFIERS,
        /** {@code act}: the action's own modifiers, and its delayed triggers (Force of Will's damage "even if blocked"). */
        ACT,
        /** {@code lasting}: modifiers and grants. A delayed trigger stands beside it, and waits as long as its timing says. */
        LASTING,
        /** {@code lasting referendum}: applied once, with the terms, so what an effect may say of the votes. */
        REFERENDUM;

        /** @return where the engine meets what stands in the block, null for a cost */
        Place place() {
            return switch (this) {
                case EFFECT, ACT, REFERENDUM -> Place.EFFECT;
                case MODIFIERS -> Place.STATIC;
                case LASTING -> Place.LASTING;
                case COST -> null;
            };
        }

        boolean modifiers() {
            return this != EFFECT && this != COST;
        }
    }

    /** What an event is named for. */
    enum Event {
        /** {@code on} on the card itself or in a mode or ability of it. */
        CARD(t -> !Catalog.ONLY_AWAITED.contains(t)),
        /** {@code on} inside an effect. */
        AWAITED(Catalog.AWAITED::contains),
        /** {@code replace until}. */
        RELEASE(Catalog.RELEASES::contains);

        private final Predicate<String> runs;

        Event(Predicate<String> runs) {
            this.runs = runs;
        }

        boolean runs(Timing t) {
            return t.usableAsEvent() && runs.test(t.name());
        }
    }

    /** Where a member list sits: decides which members are allowed. */
    private enum Where { CARD, ABILITY, STRIKE, GRANT }

    private final List<Diagnostic> diagnostics;
    private Ir.Traits traits;

    private Compiler(List<Diagnostic> diagnostics) {
        this.diagnostics = diagnostics;
    }

    /** Compiles one card on its own: everything it needs is in the script (the CSV is only an import source). */
    public static Ir.CardProgram compile(Ast.CardDecl decl, List<Diagnostic> diagnostics) {
        return new Compiler(diagnostics).card(decl);
    }

    private void error(Ast.Pos pos, String message) {
        diagnostics.add(Diagnostic.error(pos, message));
    }

    private static String sorted(Set<String> words) {
        return String.join(", ", new java.util.TreeSet<>(words));
    }

    private void warning(Ast.Pos pos, String message) {
        diagnostics.add(Diagnostic.warning(pos, message));
    }

    // ---- card and modes -----------------------------------------------------------------------------------------

    private Ir.CardProgram card(Ast.CardDecl decl) {
        traits = new TraitCompiler(diagnostics).compile(decl);
        List<Ast.Member> common = new ArrayList<>();
        List<Ast.Mode> modes = new ArrayList<>();
        Set<String> tags = new LinkedHashSet<>();
        List<Ir.RulingNote> rulings = new ArrayList<>();
        String nativeId = null;
        Ast.Draft draft = null;
        for (Ast.Member m : decl.members()) {
            switch (m) {
                case Ast.Mode mode -> modes.add(mode);
                case Ast.Repeat r -> error(r.pos(), "'mode ... as' repeats a mode for a draft effect: it stands in draft { }");
                case Ast.Draft d -> {
                    if (draft != null) {
                        error(d.pos(), "draft given twice");
                    }
                    draft = d;
                }
                case Ast.Traits t -> {
                }
                case Ast.Native n -> {
                    if (nativeId != null) {
                        error(n.pos(), "native given twice");
                    }
                    nativeId = n.id();
                }
                default -> common.add(m);
            }
        }
        collectNotes(common, tags, rulings);
        List<Ir.ModeProgram> programs = new ArrayList<>();
        if (modes.isEmpty()) {
            programs.add(mode(Ir.Selector.BASIC, decl.pos(), common, List.of(), tags));
        } else {
            for (Ast.Mode mode : modes) {
                if (mode.selectors().isEmpty() && mode.label() == null) {
                    error(mode.pos(), "a mode needs its markers or a name: mode [aus] { ... }");
                }
                Set<String> modeTags = new LinkedHashSet<>(tags);
                collectNotes(mode.members(), modeTags, rulings);
                for (Ast.Member inner : mode.members()) {
                    noInner(inner, true);
                }
                programs.add(mode(selector(mode), mode.pos(), common, mode.members(), modeTags));
            }
        }
        Ir.Draft irDraft = draft == null ? null : new DraftModes(draft, decl, common, modes, tags, rulings).compile();
        return new Ir.CardProgram(decl.id(), decl.name(), decl.pos().file(), version(decl.source()), traits, List.copyOf(tags),
                List.copyOf(programs), nativeId, List.copyOf(rulings), irDraft);
    }

    private void noInner(Ast.Member m, boolean noTraits) {
        if (m instanceof Ast.Mode || m instanceof Ast.Repeat || m instanceof Ast.Draft || m instanceof Ast.Native || noTraits && m instanceof Ast.Traits) {
            error(m.pos(), "a mode cannot contain a mode, " + (noTraits ? "traits" : "draft") + " or native");
        }
    }

    /**
     * The modes of a {@code draft} block. One that repeats a mode of the card takes over all of it but its requirement of a clan, a Discipline or
     * a path, which is the one in its own markers (none: none), and what it writes itself in place of the same thing there. One without
     * {@code as} stands alone: nothing of the card is in it but its type and costs (ENGINE-CONV-045).
     */
    private final class DraftModes {
        private static final List<String> CHANGEABLE = List.of("pool_cost", "blood_cost", "conviction_cost", "life", "strength", "bleed");

        private final Ast.Draft draft;
        private final Ast.CardDecl decl;
        private final List<Ast.Member> common;
        private final List<Ast.Mode> modes;
        private final Set<String> tags;
        private final List<Ir.RulingNote> rulings;
        private final Ir.Traits printed = traits;

        DraftModes(Ast.Draft draft, Ast.CardDecl decl, List<Ast.Member> common, List<Ast.Mode> modes, Set<String> tags, List<Ir.RulingNote> rulings) {
            this.draft = draft;
            this.decl = decl;
            this.common = common;
            this.modes = modes;
            this.tags = tags;
            this.rulings = rulings;
        }

        Ir.Draft compile() {
            if (printed.crypt()) {
                error(draft.pos(), "a draft effect is for library cards");
                return null;
            }
            String text = "";
            for (Ast.Trait t : draft.traits()) {
                if (!t.name().equals("text") || !text.isEmpty()) {
                    error(t.pos(), "a draft block has one text and modes: write a cost, life, strength or bleed that differs into the mode, as traits { " + t.name() + ": ... }");
                } else if (t.values() != null && t.values().size() == 1 && t.values().getFirst() instanceof Ast.StrLit s && !s.value().isBlank()) {
                    text = s.value();
                } else {
                    error(t.pos(), "text: the draft text in quotes, as the card has it");
                }
            }
            List<Ir.ModeProgram> out = new ArrayList<>();
            for (Ast.Member m : draft.members()) {
                switch (m) {
                    case Ast.Mode own -> out.add(own(own));
                    case Ast.Repeat r -> {
                        Ir.ModeProgram p = repeat(r);
                        if (p != null) {
                            out.add(p);
                        }
                    }
                    default -> error(m.pos(), "a draft block has a text and modes: write mode { ... } around " + memberName(m));
                }
            }
            if (draft.traits().isEmpty() && draft.members().isEmpty()) {
                return new Ir.Draft("", asPrinted(), null, null);
            }
            if (text.isEmpty() && draft.traits().isEmpty()) {
                error(draft.pos(), "the draft block needs its text: text: \"...\"");
            }
            if (draft.members().isEmpty()) {
                error(draft.pos(), "the draft text needs a mode: mode [aus] as [cel] repeats a mode, mode [aus] { ... } is an effect of its own");
            }
            return new Ir.Draft(text, List.copyOf(out), null, null);
        }

        /** An empty block: each mode of the card without its requirements. */
        private List<Ir.ModeProgram> asPrinted() {
            if (!printed.types().equals(List.of(CardType.MASTER))) {
                error(draft.pos(), "an empty draft block lets a card be played without its requirements: only a master card can have one. Write the draft text and its modes");
                return List.of();
            }
            boolean required = !printed.clans().isEmpty() || !printed.disciplines().isEmpty() || printed.requirement() != null || printed.path() != null
                    || common.stream().anyMatch(Ast.Requires.class::isInstance)
                    || modes.stream().anyMatch(m -> !m.selectors().isEmpty() || m.members().stream().anyMatch(Ast.Requires.class::isInstance));
            if (!required) {
                error(draft.pos(), "the card has no requirement, so an empty draft block changes nothing");
            }
            List<Ir.ModeProgram> out = new ArrayList<>();
            for (Ast.Mode m : modes.isEmpty() ? List.of(new Ast.Mode(draft.pos(), List.of(), null, List.of())) : modes) {
                Set<String> modeTags = new LinkedHashSet<>(tags);
                collectNotes(m.members(), modeTags, new ArrayList<>());
                List<Ast.Member> all = new ArrayList<>(common);
                all.addAll(m.members());
                all.removeIf(Ast.Requires.class::isInstance);
                Ir.Traits t = with(printed.types(), printed, printed.text().replaceAll("Requires [^.]*\\.\\s*", ""), List.of(), List.of(), null, null);
                out.add(compiled(new Ir.Selector(List.of(), null, m.label() == null ? "draft" : m.label()), m.pos(), all, modeTags, t));
            }
            return List.copyOf(out);
        }

        private Ir.ModeProgram own(Ast.Mode m) {
            Set<String> modeTags = new LinkedHashSet<>();
            collectNotes(m.members(), modeTags, rulings);
            m.members().forEach(x -> noInner(x, false));
            Requirement r = requirement(m, null);
            return compiled(r.selector, m.pos(), without(m.members()), modeTags, changed(m.members(), r, false));
        }

        private Ir.ModeProgram repeat(Ast.Repeat r) {
            Ast.Mode base = base(r);
            if (base == null) {
                return null;
            }
            r.members().forEach(x -> noInner(x, false));
            List<Ast.Member> all = new ArrayList<>(common);
            all.addAll(base.members());
            Set<String> modeTags = new LinkedHashSet<>();
            boolean retagged = r.members().stream().anyMatch(Ast.Tags.class::isInstance);
            if (!retagged) {
                modeTags.addAll(tags);
                collectNotes(base.members(), modeTags, new ArrayList<>());
            }
            collectNotes(r.members(), modeTags, rulings);
            List<Ast.Member> mine = without(r.members());
            for (Ast.Member m : mine) {
                int at = all.size();
                if (!(m instanceof Ast.Static) && !(m instanceof Ast.Ruling)) {
                    for (int i = all.size() - 1; i >= 0; i--) {
                        if (same(all.get(i), m) && !mine.contains(all.get(i))) {
                            all.remove(i);
                            at = i; // in its place: targets are chosen in their order
                        }
                    }
                }
                // an empty one takes away what was there
                if (!(m instanceof Ast.Trigger t && t.block().statements().isEmpty()) && !(m instanceof Ast.Ability a && a.members().isEmpty())) {
                    all.add(at, m);
                }
            }
            Ir.Selector of = selector(base);
            Requirement q = requirement(new Ast.Mode(r.pos(), r.selectors(), r.label(), List.of()), of.type());
            return compiled(q.selector, r.pos(), all, modeTags, changed(r.members(), q, true));
        }

        /** What {@code m} is written in place of. */
        private static boolean same(Ast.Member old, Ast.Member m) {
            return switch (m) {
                case Ast.Target t -> old instanceof Ast.Target o && o.name().equals(t.name());
                case Ast.Trigger t -> old instanceof Ast.Trigger o && o.timing().name().equals(t.timing().name());
                case Ast.Ability a -> old instanceof Ast.Ability o && java.util.Objects.equals(o.label(), a.label());
                case Ast.Strike s -> old instanceof Ast.Strike o && java.util.Objects.equals(o.label(), s.label());
                default -> old.getClass() == m.getClass();
            };
        }

        private Ast.Mode base(Ast.Repeat r) {
            Ast.Mode only = new Ast.Mode(decl.pos(), List.of(), null, List.of());
            if (r.word() != null) {
                if (!r.word().equals("above")) {
                    error(r.pos(), "mode as " + r.word() + ": write 'as above', or the markers of a mode: as [aus]");
                    return null;
                }
                if (modes.size() > 1) {
                    error(r.pos(), "'as above' is for a card with one mode: say which, as " + names());
                    return null;
                }
                return modes.isEmpty() ? only : modes.getFirst();
            }
            List<Ast.Mode> named = modes.stream().filter(m -> m.selectors().equals(r.base())
                    && (r.baseLabel() == null || r.baseLabel().equals(m.label()))).toList();
            if (named.size() == 1) {
                return named.getFirst();
            }
            String asked = String.join("", r.base().stream().map(b -> "[" + b + "]").toList());
            error(r.pos(), named.isEmpty() ? "the card has no mode " + asked + ": write " + (modes.size() < 2 ? "'as above'" : "as " + names())
                    : "the card has several modes " + asked + ": add the name of one, as " + asked + " \"...\"");
            return null;
        }

        private String names() {
            return Messages.oneOf(modes.stream().map(m -> String.join("", m.selectors().stream().map(b -> "[" + b + "]").toList())
                    + (m.label() == null ? "" : " \"" + m.label() + "\"")).toList());
        }

        /** The markers of a draft mode: Disciplines and a card type as anywhere, or a clan. */
        private record Requirement(Ir.Selector selector, List<String> clans) {
        }

        private Requirement requirement(Ast.Mode m, CardType inherited) {
            List<String> rest = new ArrayList<>();
            List<String> clans = new ArrayList<>();
            for (String s : m.selectors()) {
                var clan = DisciplineLevel.parse(s).isPresent() || CardType.find(s).isPresent() ? java.util.Optional.<String>empty()
                        : Clans.canonical(s.trim().replace(' ', '_'));
                clan.ifPresentOrElse(clans::add, () -> rest.add(s));
            }
            // a card type the card does not have: it is one of that type in this mode ("(action)" on a political action card: Warrant)
            CardType other = rest.stream().flatMap(x -> CardType.find(x).stream()).filter(x -> !printed.types().contains(x)).findFirst().orElse(null);
            if (other != null && inherited == null) {
                rest.removeIf(x -> CardType.find(x).filter(other::equals).isPresent());
            }
            Ir.Selector s = selector(new Ast.Mode(m.pos(), rest, m.label() == null ? "draft" : m.label(), List.of()));
            if (other != null && inherited == null) {
                return new Requirement(new Ir.Selector(s.disciplines(), other, s.label()), List.copyOf(clans));
            }
            return new Requirement(s.type() != null || inherited == null ? s : new Ir.Selector(s.disciplines(), inherited, s.label()), List.copyOf(clans));
        }

        /** The members the compiler of a mode takes. */
        private static List<Ast.Member> without(List<Ast.Member> members) {
            return members.stream().filter(m -> !(m instanceof Ast.Traits) && !(m instanceof Ast.Tags)).toList();
        }

        /** The card's traits as the mode has them. */
        private Ir.Traits changed(List<Ast.Member> members, Requirement r, boolean repeats) {
            List<Ast.Trait> changes = new ArrayList<>();
            for (Ast.Member m : members) {
                if (m instanceof Ast.Traits ts) {
                    for (Ast.Trait t : ts.traits()) {
                        if (CHANGEABLE.contains(t.name())) {
                            changes.add(t);
                        } else {
                            error(t.pos(), "the traits of a draft mode change " + Messages.oneOf(CHANGEABLE)
                                    + "; a clan or Discipline it requires stands in its markers: mode [Tremere] as above");
                        }
                    }
                }
            }
            Ir.Traits t = printed;
            if (!changes.isEmpty()) {
                List<Ast.Trait> all = new ArrayList<>();
                decl.members().stream().filter(Ast.Traits.class::isInstance).map(Ast.Traits.class::cast).forEach(x -> all.addAll(x.traits()));
                all.removeIf(x -> changes.stream().anyMatch(c -> c.name().equals(x.name())));
                all.addAll(changes);
                List<Diagnostic> found = new ArrayList<>();
                t = new TraitCompiler(found).compile(new Ast.CardDecl(decl.pos(), decl.id(), decl.name(), List.of(new Ast.Traits(draft.pos(), all)), decl.source()));
                Set<Ast.Pos> mine = changes.stream().map(Ast.Trait::pos).collect(java.util.stream.Collectors.toSet());
                found.stream().filter(d -> mine.contains(d.pos())).forEach(diagnostics::add);
            }
            List<List<DisciplineLevel>> disciplines = r.selector.disciplines().isEmpty() ? List.of() : List.of(r.selector.disciplines());
            boolean requires = members.stream().anyMatch(Ast.Requires.class::isInstance);
            // an effect of its own reads only its own text, the repeated one the card's
            return with(repeats || r.selector.type() == null || printed.types().contains(r.selector.type()) ? t.types() : List.of(r.selector.type()), t, repeats ? t.text() : draftText(), r.clans, disciplines, repeats && !requires ? t.requirement() : null, null);
        }

        private String draftText() {
            return draft.traits().stream().filter(t -> t.values() != null && !t.values().isEmpty()).map(t -> t.values().getFirst())
                    .filter(Ast.StrLit.class::isInstance).map(s -> ((Ast.StrLit) s).value()).findFirst().orElse("");
        }

        private static Ir.Traits with(List<CardType> types, Ir.Traits t, String text, List<String> clans, List<List<DisciplineLevel>> disciplines, String requirement, String path) {
            return new Ir.Traits(types, text, t.poolCost(), t.bloodCost(), t.convictionCost(), t.burnOption(), clans, disciplines, requirement,
                    t.capacity(), t.sect(), t.title(), t.city(), t.group(), t.advanced(), t.life(), t.strength(), t.bleed(), t.playsAsCapacity(), path);
        }

        private Ir.ModeProgram compiled(Ir.Selector selector, Ast.Pos pos, List<Ast.Member> members, Set<String> modeTags, Ir.Traits t) {
            traits = t;
            try {
                Ir.ModeProgram p = mode(selector, pos, List.of(), members, modeTags);
                return new Ir.ModeProgram(p.selector(), p.tags(), p.play(), p.statics(), p.triggers(), p.abilities(), p.strikes(), p.holdingLimit(), t);
            } finally {
                traits = printed;
            }
        }
    }

    private void collectNotes(List<Ast.Member> members, Set<String> tags, List<Ir.RulingNote> rulings) {
        for (Ast.Member m : members) {
            if (m instanceof Ast.Tags t) {
                for (String tag : t.tags()) {
                    if (!Catalog.TAGS.contains(tag)) {
                        warning(t.pos(), "unknown tag '" + tag + "'" + Near.question(tag, Catalog.TAGS));
                    }
                    tags.add(tag);
                }
            } else if (m instanceof Ast.Ruling r) {
                rulings.add(new Ir.RulingNote(r.reference(), r.note()));
            }
        }
    }

    static String version(String source) {
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256").digest(source.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash, 0, 6);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private Ir.Selector selector(Ast.Mode mode) {
        List<DisciplineLevel> disciplines = new ArrayList<>();
        CardType type = null;
        String label = mode.label();
        for (String s : mode.selectors()) {
            var level = DisciplineLevel.parse(s);
            if (level.isPresent()) {
                disciplines.add(level.get());
                continue;
            }
            if (s.equals("REFLEX")) {
                // the reflex keyword (Devil-Channel: Hands, Invoking the Beast): a combat card's cancel, scripted as
                // an as_played mode; it marks the mode (its label, so the two [abo] modes read apart), not a card type
                if (label == null) {
                    label = "reflex";
                }
                continue;
            }
            var t = CardType.find(s);
            if (t.isEmpty()) {
                error(mode.pos(), "mode selector [" + s + "] is neither a discipline level nor a card type");
            } else if (type != null) {
                error(mode.pos(), "a mode can be played as one card type only");
            } else {
                if (!traits.types().contains(t.get())) {
                    error(mode.pos(), "mode [" + s + "]: the card is not of type " + t.get().csvName());
                }
                type = t.get();
            }
        }
        return new Ir.Selector(List.copyOf(disciplines), type, label);
    }

    private Ir.ModeProgram mode(Ir.Selector selector, Ast.Pos pos, List<Ast.Member> common, List<Ast.Member> own, Set<String> tags) {
        List<CardType> types = selector.type() != null ? List.of(selector.type()) : traits.types();
        Scope scope = new Scope(null);
        boolean crypt = traits.crypt();
        // an ally is a minion: its own abilities and strikes name it as self
        scope.bind("self", crypt ? Type.VAMPIRE : traits.types().contains(CardType.ALLY) ? Type.MINION : Type.CARD);
        scope.bind("you", Type.METHUSELAH);
        // a cost of X ("+X bleed. X must be 1, 2 or 3."): the X chosen as the card is played
        // or a number announced as the action is (tag announced_count: Gift of Proteus's cards)
        if ("X".equals(traits.poolCost()) || "X".equals(traits.bloodCost()) || "X".equals(traits.convictionCost())
                || tags.contains("announced_count")) {
            scope.bind("X", Type.INT);
        }
        if (crypt) {
            scope.bind("this", Type.VAMPIRE);
        } else {
            scope.bind("bearer", Type.MINION);
            if (types.stream().anyMatch(CardType::playedByMinion)) {
                scope.bind("this", Type.MINION);
            }
        }
        if (types.stream().anyMatch(t -> t == CardType.ACTION || t == CardType.ACTION_MODIFIER || t == CardType.REACTION
                || t == CardType.POLITICAL_ACTION)) {
            scope.bind("action", Type.ACTION);
        }
        if (types.contains(CardType.POLITICAL_ACTION)) {
            scope.bind("referendum", Type.REFERENDUM);
        }
        if (types.contains(CardType.COMBAT)) {
            scope.bind("combat", Type.COMBAT);
            scope.bind("opponent", Type.MINION);
        }
        List<Ast.Member> members = new ArrayList<>(common);
        members.addAll(own);
        Container c = container(members, scope, Where.CARD, pos);
        return new Ir.ModeProgram(selector, List.copyOf(tags), c.play, c.statics, c.triggers, c.abilities, c.strikes, c.holdingLimit);
    }

    // ---- containers (card mode, ability, strike, grant) ---------------------------------------------------------

    private record Container(Ir.Play play, List<Ir.StaticEffect> statics, List<Ir.Trigger> triggers, List<Ir.Ability> abilities,
                             List<Ir.Strike> strikes, Ir.HoldingLimit holdingLimit, String range, Ir.Expr by) {
    }

    private <T extends Ast.Member> T single(List<Ast.Member> members, Class<T> type, String what) {
        T found = null;
        for (Ast.Member m : members) {
            if (type.isInstance(m)) {
                if (found != null) {
                    error(m.pos(), what + " given twice");
                } else {
                    found = type.cast(m);
                }
            }
        }
        return found;
    }

    private Container container(List<Ast.Member> members, Scope base, Where where, Ast.Pos pos) {
        for (Ast.Member m : members) {
            boolean ok = switch (m) {
                case Ast.Range r -> where == Where.STRIKE;
                case Ast.By b -> where == Where.ABILITY || where == Where.GRANT;
                // an ability that is a political action ("can call a referendum to burn this card") has its own
                case Ast.Terms t -> where == Where.CARD || where == Where.ABILITY;
                case Ast.Passes p -> where == Where.CARD || where == Where.ABILITY;
                case Ast.Replace r -> where == Where.CARD;
                case Ast.HoldingLimit h -> where == Where.CARD;
                case Ast.Mode md -> where == Where.CARD;
                case Ast.Native n -> where == Where.CARD;
                case Ast.Traits t -> false;
                case Ast.Strike s -> where != Where.STRIKE;
                case Ast.Ability a -> where == Where.CARD || where == Where.STRIKE;
                case Ast.Tags t -> where == Where.CARD;
                default -> true;
            };
            if (!ok) {
                error(m.pos(), memberName(m) + " is not allowed in " + where.name().toLowerCase(java.util.Locale.ROOT));
            }
        }
        Scope play = base.child();
        if (where == Where.ABILITY) {
            play.bind("user", Type.METHUSELAH); // who uses it: by anyone() lets any Methuselah
        }

        // the window, and what it binds
        Ast.When when = single(members, Ast.When.class, "when");
        Ir.TimingUse whenUse = null;
        Ir.Expr whenCond = null;
        if (when != null) {
            whenUse = timing(when.timing(), null, play, play);
            if (when.condition() != null) {
                whenCond = bool(when.condition(), play, "when condition");
            }
        }

        // an action of its own
        Ast.Act act = single(members, Ast.Act.class, "act");
        Ir.Act irAct = null;
        if (act != null) {
            play.bind("this", Type.MINION);
            play.bind("action", Type.ACTION);
            if (!Catalog.ACTION_KINDS.contains(act.kind())) {
                error(act.pos(), "unknown action kind '" + act.kind() + "'" + Near.question(act.kind(), Catalog.ACTION_KINDS) + " (known: " + sorted(Catalog.ACTION_KINDS) + ")");
            }
            if (!Catalog.DIRECTIONS.contains(act.direction())) {
                error(act.pos(), "action direction must be directed or undirected");
            }
            Ir.Target at = null;
            if (act.at() != null) {
                if (!"directed".equals(act.direction())) {
                    error(act.pos(), "only a directed action has a target Methuselah ('at')");
                }
                at = target(act.at(), play);
                if (at.type() != Type.METHUSELAH) {
                    error(act.pos(), "an action is directed at a methuselah, not a " + at.type());
                }
            }
            irAct = new Ir.Act(act.kind(), "directed".equals(act.direction()), at, Ir.Seq.EMPTY);
        } else if (where == Where.ABILITY && when == null) {
            error(pos, "an ability needs a 'when' window or an 'act'");
        }

        // targets, chosen as played, in order
        List<Ir.Target> targets = new ArrayList<>();
        for (Ast.Member m : members) {
            if (m instanceof Ast.Target t) {
                targets.add(target(t, play));
            }
        }
        // the action's modifiers hold from its announcement, when its targets are chosen: they can name them
        if (act != null && act.modifiers() != null) {
            irAct = new Ir.Act(irAct.kind(), irAct.directed(), irAct.at(), block(act.modifiers(), play, Ctx.ACT));
        }

        Ir.Expr requires = null;
        for (Ast.Member m : members) {
            if (m instanceof Ast.Requires r) {
                Ir.Expr cond = bool(r.condition(), play, "requires");
                requires = requires == null ? cond : new Ir.Binary("and", requires, cond, Type.BOOL);
            }
        }

        Ast.Cost cost = single(members, Ast.Cost.class, "cost");
        Ast.Effect effect = single(members, Ast.Effect.class, "effect");
        Ast.Terms terms = single(members, Ast.Terms.class, "terms");
        Ast.Passes passes = single(members, Ast.Passes.class, "passes");
        Ir.Effect irCost = cost == null ? Ir.Seq.EMPTY : block(cost.block(), play, Ctx.COST);
        Ir.Effect irEffect = effect == null ? Ir.Seq.EMPTY : block(effect.block(), play, Ctx.EFFECT);
        Scope termsScope = play.child();
        Ir.Effect irTerms = terms == null ? Ir.Seq.EMPTY : stmts(terms.block().statements(), termsScope, Ctx.EFFECT);
        Ir.Effect irPasses = passes == null ? Ir.Seq.EMPTY : block(passes.block(), termsScope, Ctx.EFFECT);
        // an action card that is a political action (Charming Lobby: "+1 stealth political action") may add terms
        boolean political = where == Where.ABILITY || !traits.types().contains(CardType.POLITICAL_ACTION)
                ? irAct != null && "political".equals(irAct.kind()) : true;
        if ((terms != null || passes != null) && !political) {
            error(terms != null ? terms.pos() : passes.pos(), "terms/passes are for political actions");
        }

        Ast.Replace replace = single(members, Ast.Replace.class, "replace");
        Ir.TimingUse replaceUntil = replace == null ? null : timing(replace.until(), Event.RELEASE, base, null);

        List<Ir.Limit> limits = new ArrayList<>();
        for (Ast.Member m : members) {
            if (m instanceof Ast.Limit l) {
                limits.add(limit(l));
            }
        }

        List<Ir.StaticEffect> statics = new ArrayList<>();
        List<Ir.Trigger> triggers = new ArrayList<>();
        List<Ir.Ability> abilities = new ArrayList<>();
        List<Ir.Strike> strikes = new ArrayList<>();
        for (Ast.Member m : members) {
            switch (m) {
                case Ast.Static s -> {
                    Scope ss = play.child();
                    Ir.TimingUse during = s.during() == null ? null : timing(s.during(), null, ss, ss);
                    if (during != null && !Catalog.DURING.contains(during.timing().name())) {
                        error(s.during().pos(), "'static during' can't look at '" + during.timing().name() + "', only at " + Messages.oneOf(Catalog.DURING)
                                + Messages.phaseInstead(during.timing().name()));
                    }
                    Ir.Expr cond = s.condition() == null ? null : bool(s.condition(), ss, "static condition");
                    statics.add(new Ir.StaticEffect(during, cond, block(s.block(), ss, Ctx.MODIFIERS)));
                }
                case Ast.Trigger t -> triggers.add(trigger(t.timing(), t.condition(), t.block(), play, Event.CARD));
                case Ast.Ability a -> abilities.add(ability(a.label(), a.members(), base, a.pos(), Where.ABILITY));
                case Ast.Strike s -> strikes.add(strike(s, play));
                default -> {
                }
            }
        }

        // several holding limits by tag, each kept ("only one haven and only one vehicle": Polaris Coach), as one limit
        // whose tag lists them
        List<Ast.HoldingLimit> hls = members.stream().filter(Ast.HoldingLimit.class::isInstance).map(Ast.HoldingLimit.class::cast).toList();
        Ast.HoldingLimit hl = hls.isEmpty() ? null : hls.getFirst();
        if (hls.size() > 1) {
            if (hls.stream().anyMatch(h -> h.tag() == null || h.count() != hls.getFirst().count())) {
                error(hls.get(1).pos(), "holding_limit given twice");
            } else {
                hl = new Ast.HoldingLimit(hl.pos(), hl.count(), String.join(",", hls.stream().map(Ast.HoldingLimit::tag).toList()));
            }
        }
        Ast.Range range = single(members, Ast.Range.class, "range");
        if (range != null && !Catalog.RANGES.contains(range.range())) {
            error(range.pos(), "range must be one of " + sorted(Catalog.RANGES));
        }
        Ast.By by = single(members, Ast.By.class, "by");
        // typed in the play's scope, so it can name what the window binds ("by turn_player": Tension in the Ranks)
        Ir.Expr irBy = by == null ? null : typed(by.who(), play, Type.METHUSELAH, "by");

        Ir.Play irPlay = new Ir.Play(whenUse, whenCond, requires, List.copyOf(targets), irCost, irEffect, irAct, irTerms,
                irPasses, replaceUntil, List.copyOf(limits));
        return new Container(irPlay, List.copyOf(statics), List.copyOf(triggers), List.copyOf(abilities), List.copyOf(strikes),
                hl == null ? null : new Ir.HoldingLimit(hl.count(), hl.tag()), range == null ? null : range.range(), irBy);
    }

    private static String memberName(Ast.Member m) {
        String n = m.getClass().getSimpleName();
        return "'" + n.toLowerCase(java.util.Locale.ROOT) + "'";
    }

    private Ir.Ability ability(String label, List<Ast.Member> members, Scope base, Ast.Pos pos, Where where) {
        Container c = container(members, base, where, pos);
        return new Ir.Ability(label, c.by, c.play, c.statics);
    }

    private static final List<String> STRIKE_CHOOSING_WINDOWS = List.of("before_range", "maneuver");

    private Ir.Strike strike(Ast.Strike s, Scope outer) {
        Scope scope = outer.child();
        scope.bind("combat", Type.COMBAT);
        scope.bind("opponent", Type.MINION);
        if (scope.lookup("this") == null) {
            scope.bind("this", Type.MINION);
        }
        Container c = container(s.members(), scope, Where.STRIKE, s.pos());
        // an ability inside a strike comes with it: using it, before strikes are chosen, chooses the strike (Rulebook p. 29)
        List<Ast.Member> abilityMembers = s.members().stream().filter(m -> m instanceof Ast.Ability).toList();
        for (int i = 0; i < c.abilities.size(); i++) {
            Ir.TimingUse when = c.abilities.get(i).play().when();
            if (when == null || !STRIKE_CHOOSING_WINDOWS.contains(when.timing().name())) {
                error(abilityMembers.get(i).pos(), "an ability inside a strike chooses the strike, so it is used before strikes "
                        + "are chosen: its window is one of " + STRIKE_CHOOSING_WINDOWS);
            }
        }
        return new Ir.Strike(s.label(), c.range, c.play, c.abilities);
    }

    private Ir.Trigger trigger(Ast.TimingRef timing, Ast.Expr condition, Ast.Block block, Scope outer, Event event) {
        Scope scope = outer.child();
        Ir.TimingUse use = timing(timing, event, scope, scope);
        Ir.Expr cond = condition == null ? null : bool(condition, scope, "trigger condition");
        return new Ir.Trigger(use, cond, block(block, scope, Ctx.EFFECT));
    }

    private Ir.Target target(Ast.Target t, Scope scope) {
        Type type = choosable(t.type(), t.pos());
        Ir.Expr zone = t.zone() == null ? null : typed(t.zone(), scope, Type.ZONE, "zone");
        if (!scope.define(t.name(), type)) {
            error(t.pos(), "'" + t.name() + "' is already defined");
        }
        Ir.Expr where = t.where() == null ? null : bool(t.where(), scope, "target condition");
        return new Ir.Target(t.name(), type, zone, where, t.hidden());
    }

    private Type choosable(String name, Ast.Pos pos) {
        Type type = Type.byName(name).orElse(null);
        if (type == null || !type.choosable()) {
            error(pos, "'" + name + "' is not a type that can be chosen (vampire, minion, card, methuselah, clan, int)"
                    + (type == Type.SECT || type == Type.TITLE ? "; let the player take one of several ways: either { \u2026 } or { \u2026 }" : ""));
            return Type.ANY;
        }
        return type;
    }

    private Ir.Limit limit(Ast.Limit l) {
        if (!Catalog.LIMIT_SCOPES.contains(l.scope())) {
            error(l.pos(), "limit scope must be one of " + sorted(Catalog.LIMIT_SCOPES));
        }
        String subject = l.subject() == null ? "card" : l.subject();
        if (!Catalog.LIMIT_SUBJECTS.contains(subject)) {
            error(l.pos(), "limit subject must be one of " + sorted(Catalog.LIMIT_SUBJECTS));
        }
        if (l.sharedTag() != null && !Catalog.TAGS.contains(l.sharedTag())) {
            warning(l.pos(), "unknown tag '" + l.sharedTag() + "'" + Near.question(l.sharedTag(), Catalog.TAGS));
        }
        return new Ir.Limit(l.count(), l.scope(), subject, l.sharedTag());
    }

    /**
     * Resolves a timing. As a window ({@code when}, {@code static during}) it must be a window or phase; as an event
     * ({@code on}, {@code replace until}) an event or phase that is told there. Its bindings go into {@code bindInto} (null: none).
     *
     * @param event what for, null for a window
     */
    private Ir.TimingUse timing(Ast.TimingRef ref, Event event, Scope argScope, Scope bindInto) {
        boolean asWindow = event == null;
        Timing t = Catalog.timing(ref.name()).orElse(null);
        if (t == null) {
            error(ref.pos(), Messages.unknownTiming(ref, asWindow));
            return null;
        }
        if (asWindow && !t.usableAsWindow()) {
            error(ref.pos(), "'" + t.name() + "' is an event, not a window: use it with 'on'");
        }
        if (!asWindow && !t.usableAsEvent()) {
            error(ref.pos(), "'" + t.name() + "' is a window, not an event: use it with 'when'");
        } else if (!asWindow && !event.runs(t)) {
            error(ref.pos(), Messages.notTold(t, event));
        }
        List<Ir.Expr> args = args(t.params(), ref.args(), argScope, ref.pos(), "timing " + t.name());
        if (bindInto != null) {
            for (Map.Entry<String, Type> b : t.bindings().entrySet()) {
                bindInto.bind(b.getKey(), b.getValue());
            }
        }
        return new Ir.TimingUse(t, args);
    }

    // ---- statements ---------------------------------------------------------------------------------------------

    private Ir.Effect block(Ast.Block block, Scope parent, Ctx ctx) {
        return stmts(block.statements(), parent.child(), ctx);
    }

    /** Compiles statements in {@code scope} itself, so lets and open choices stay visible to later code there. */
    private Ir.Effect stmts(List<Ast.Stmt> list, Scope scope, Ctx ctx) {
        List<Ir.Effect> out = new ArrayList<>();
        for (Ast.Stmt s : list) {
            Ir.Effect e = stmt(s, scope, ctx);
            if (e != null) {
                out.add(e);
            }
        }
        return out.size() == 1 ? out.getFirst() : new Ir.Seq(List.copyOf(out));
    }

    private boolean allowed(Ast.Stmt s, Ctx ctx, Ctx... ok) {
        for (Ctx c : ok) {
            if (c == ctx) {
                return true;
            }
        }
        error(s.pos(), statementName(s) + " is not allowed in a " + ctx.name().toLowerCase(java.util.Locale.ROOT) + " block");
        return false;
    }

    private static String statementName(Ast.Stmt s) {
        return "'" + s.getClass().getSimpleName().toLowerCase(java.util.Locale.ROOT) + "'";
    }

    private Ir.Effect stmt(Ast.Stmt s, Scope scope, Ctx ctx) {
        switch (s) {
            case Ast.CallStmt c -> {
                return invoke(c.call(), scope, ctx);
            }
            case Ast.Together t -> {
                allowed(s, ctx, Ctx.EFFECT, Ctx.COST);
                Ir.Effect body = block(t.block(), scope, ctx);
                return new Ir.Together(body instanceof Ir.Seq seq ? seq.steps() : List.of(body));
            }
            case Ast.If i -> {
                Ir.Expr cond = bool(i.condition(), scope, "if");
                Ir.Effect then = block(i.then(), scope, ctx);
                Ir.Effect otherwise = i.otherwise() == null ? Ir.Seq.EMPTY : block(i.otherwise(), scope, ctx);
                return new Ir.If(cond, then, otherwise);
            }
            case Ast.Choose c -> {
                allowed(s, ctx, Ctx.EFFECT, Ctx.COST);
                Scope inner = c.body() == null ? scope : scope.child();
                Type type = choosable(c.type(), c.pos());
                Ir.Expr zone = c.zone() == null ? null : typed(c.zone(), scope, Type.ZONE, "zone");
                Ir.Expr by = c.by() == null ? null : typed(c.by(), scope, Type.METHUSELAH, "by");
                if (!inner.define(c.name(), type)) {
                    error(c.pos(), "'" + c.name() + "' is already defined");
                }
                Ir.Expr where = c.where() == null ? null : bool(c.where(), inner, "choose condition");
                if (type == Type.INT && where == null) {
                    error(c.pos(), "choosing an int needs a 'where' that bounds it");
                }
                Ir.Effect body = c.body() == null ? null : stmts(c.body().statements(), inner, ctx);
                return new Ir.Choose(c.name(), type, zone, where, by, body);
            }
            case Ast.ForEach f -> {
                Scope inner = scope.child();
                Type type = choosable(f.type(), f.pos());
                if (type == Type.INT) {
                    error(f.pos(), "for each needs a type of game objects, not int");
                }
                Ir.Expr zone = f.zone() == null ? null : typed(f.zone(), scope, Type.ZONE, "zone");
                if (!inner.define(f.name(), type)) {
                    error(f.pos(), "'" + f.name() + "' is already defined");
                }
                Ir.Expr where = f.where() == null ? null : bool(f.where(), inner, "for each condition");
                return new Ir.ForEach(f.name(), type, zone, where, stmts(f.body().statements(), inner, ctx));
            }
            case Ast.Let l -> {
                if (ctx == Ctx.MODIFIERS || ctx == Ctx.LASTING) {
                    error(s.pos(), "'let' is for effects: here everything is read again all the time, so write the value where it is used");
                }
                Ir.Expr value = expr(l.value(), scope);
                if (value.type() == Type.VOID) {
                    error(l.pos(), "let needs a value");
                }
                if (!scope.define(l.name(), value.type())) {
                    error(l.pos(), "'" + l.name() + "' is already defined");
                }
                return new Ir.Let(l.name(), value);
            }
            case Ast.May m -> {
                allowed(s, ctx, Ctx.EFFECT);
                Ir.Expr by = m.by() == null ? null : typed(m.by(), scope, Type.METHUSELAH, "by");
                return new Ir.May(block(m.block(), scope, Ctx.EFFECT), by);
            }
            case Ast.Either e -> {
                allowed(s, ctx, Ctx.EFFECT, Ctx.COST);
                Ir.Expr by = e.by() == null ? null : typed(e.by(), scope, Type.METHUSELAH, "by");
                return new Ir.Either(e.options().stream().map(b -> block(b, scope, ctx)).toList(), by);
            }
            case Ast.Lasting l -> {
                allowed(s, ctx, Ctx.EFFECT);
                if (!Catalog.LASTING_SCOPES.contains(l.scope())) {
                    error(l.pos(), "lasting scope must be one of " + sorted(Catalog.LASTING_SCOPES));
                }
                return new Ir.Lasting(l.scope(), block(l.block(), scope, l.scope().equals("referendum") ? Ctx.REFERENDUM : Ctx.LASTING));
            }
            case Ast.On o -> {
                allowed(s, ctx, Ctx.EFFECT, Ctx.ACT);
                Ir.Trigger t = trigger(o.timing(), o.condition(), o.block(), scope, Event.AWAITED);
                return new Ir.On(t.on(), t.condition(), t.body());
            }
            case Ast.Grant g -> {
                if (ctx == Ctx.EFFECT) {
                    error(s.pos(), "'grant' needs a time: write lasting action { grant \u2026 }, or turn, combat \u2026 for as long as it holds");
                } else {
                    allowed(s, ctx, Ctx.LASTING);
                }
                Ir.Ability granted = ability(g.label(), g.members(), scope, g.pos(), Where.GRANT);
                if (granted.play().act() != null) {
                    error(s.pos(), "'grant' can't give an action: give the ability with a 'when', or put a card with the ability in play");
                }
                return new Ir.Grant(granted);
            }
        }
    }

    private Ir.Effect invoke(Ast.Call call, Scope scope, Ctx ctx) {
        Primitive p = Catalog.primitive(call.name()).orElse(null);
        if (p == null) {
            error(call.pos(), Messages.unknownEffect(call.name(), ctx.modifiers() ? ctx.place() : null));
            return null;
        }
        switch (p.kind()) {
            case QUERY -> error(call.pos(), "'" + p.name() + "' is a query; use it in an expression or a let");
            case EFFECT -> {
                if (ctx.modifiers()) {
                    error(call.pos(), "'" + p.name() + "' is a one-shot effect; only modifiers are allowed here");
                } else if (ctx == Ctx.COST && !p.costable()) {
                    error(call.pos(), "'" + p.name() + "' cannot be a cost");
                }
            }
            case MODIFIER -> {
                if (ctx == Ctx.COST) {
                    error(call.pos(), "'" + p.name() + "' is a modifier, not a cost");
                } else if (!p.places().contains(ctx.place())) {
                    error(call.pos(), Messages.wrongPlace(p, ctx.place()));
                }
            }
        }
        List<Ir.Expr> args = args(p.params(), call.args(), scope, call.pos(), p.name());
        if (p.name().equals("play_as_vampire") && args.get(1) instanceof Ir.Const(DisciplineLevel level, Type ignored)
                && level.superior()) {
            error(call.pos(), "play_as_vampire: an ally plays cards requiring the basic level (" + level
                    + " is superior; Rulebook p. 11)");
        }
        return new Ir.Invoke(p, args);
    }

    // ---- arguments ----------------------------------------------------------------------------------------------

    /**
     * Binds arguments to parameters. Up to as many positional arguments as there are required parameters fill the
     * required ones in order; more than that fill the parameters in declaration order (so {@code bleed(+1)} and
     * {@code bleed(self, +1)} both work). Named arguments fill the rest.
     */
    private List<Ir.Expr> args(List<Param> params, List<Ast.Arg> args, Scope scope, Ast.Pos pos, String what) {
        Ir.Expr[] bound = new Ir.Expr[params.size()];
        List<Ast.Arg> positional = args.stream().filter(a -> a.name() == null).toList();
        long required = params.stream().filter(p -> !p.optional()).count();
        List<Integer> slots = new ArrayList<>();
        if (positional.size() <= required) {
            for (int i = 0; i < params.size() && slots.size() < positional.size(); i++) {
                if (!params.get(i).optional()) {
                    slots.add(i);
                }
            }
        } else if (positional.size() <= params.size()) {
            for (int i = 0; i < positional.size(); i++) {
                slots.add(i);
            }
        } else {
            error(pos, what + ": " + positional.size() + " positional arguments do not fit " + signature(params));
            return nulls(params.size());
        }
        for (int i = 0; i < positional.size(); i++) {
            int slot = slots.get(i);
            bound[slot] = argument(positional.get(i).value(), scope, params.get(slot), what);
        }
        boolean namedSeen = false;
        for (Ast.Arg a : args) {
            if (a.name() == null) {
                if (namedSeen) {
                    error(a.pos(), what + ": positional argument after a named one");
                }
                continue;
            }
            namedSeen = true;
            int index = -1;
            for (int i = 0; i < params.size(); i++) {
                if (params.get(i).name().equals(a.name())) {
                    index = i;
                }
            }
            if (index < 0) {
                error(a.pos(), what + " has no parameter '" + a.name() + "'; " + signature(params));
            } else if (bound[index] != null) {
                error(a.pos(), what + ": '" + a.name() + "' given twice");
            } else {
                bound[index] = argument(a.value(), scope, params.get(index), what);
            }
        }
        for (int i = 0; i < params.size(); i++) {
            if (bound[i] == null && !params.get(i).optional()) {
                error(pos, what + ": missing '" + params.get(i).name() + "'; " + signature(params));
            }
        }
        return java.util.Collections.unmodifiableList(java.util.Arrays.asList(bound));
    }

    /** One argument: of the parameter's type, and one of its words where it takes only those. */
    private Ir.Expr argument(Ast.Expr e, Scope scope, Param p, String what) {
        String slot = what + " " + p.name();
        Values words = Catalog.values(p);
        if (p.type() == Type.STRING && Messages.bareWord(e) != null && scope.lookup(Messages.bareWord(e)) == null) {
            error(e.pos(), slot + ": " + Messages.quotes(Messages.bareWord(e), words));
            return BAD;
        }
        if (p.type() != Type.STRING && words != null && e instanceof Ast.StrLit s) {
            error(e.pos(), slot + ": " + Messages.noQuotes(s.value(), words));
            return BAD;
        }
        Ir.Expr out = typed(e, scope, p.type(), slot);
        if (p.type() == Type.STRING && out instanceof Ir.Const c && c.value() instanceof String s) {
            word(e.pos(), s, words, slot);
        }
        return out;
    }

    /** A text in quotes where only certain words work, or where it looks like a slip for one of the usual ones. */
    private void word(Ast.Pos pos, String s, Values words, String what) {
        if (words == null || words.names().contains(s)) {
            return;
        }
        if (words.closed()) {
            error(pos, what + ": " + Messages.unknownWord(s, words));
        } else {
            String near = Messages.slip(s, words);
            if (near != null) {
                warning(pos, what + ": \"" + s + "\" is not " + words.what() + " on any official card; did you mean \"" + near + "\"?");
            }
        }
    }

    private static List<Ir.Expr> nulls(int n) {
        return java.util.Collections.unmodifiableList(java.util.Arrays.asList(new Ir.Expr[n]));
    }

    private static String signature(List<Param> params) {
        StringBuilder b = new StringBuilder("(");
        for (int i = 0; i < params.size(); i++) {
            Param p = params.get(i);
            b.append(i == 0 ? "" : ", ").append(p.name()).append(p.optional() ? "?" : "").append(": ").append(p.type());
        }
        return b.append(")").toString();
    }

    // ---- expressions --------------------------------------------------------------------------------------------

    private static final Ir.Expr BAD = new Ir.Const(null, Type.ANY);

    private Ir.Expr typed(Ast.Expr e, Scope scope, Type expected, String what) {
        Ir.Expr out = expr(e, scope);
        if (out != BAD && !out.type().isAssignableTo(expected)) {
            error(e.pos(), what + ": expected " + expected + ", found " + out.type());
        }
        return out;
    }

    private Ir.Expr bool(Ast.Expr e, Scope scope, String what) {
        return typed(e, scope, Type.BOOL, what);
    }

    private Ir.Expr expr(Ast.Expr e, Scope scope) {
        return switch (e) {
            case Ast.IntLit i -> new Ir.Const(i.value(), Type.INT);
            case Ast.StrLit s -> new Ir.Const(s.value(), Type.STRING);
            case Ast.BoolLit b -> new Ir.Const(b.value(), Type.BOOL);
            case Ast.BracketLit b -> {
                var level = DisciplineLevel.parse(b.text());
                if (level.isEmpty()) {
                    error(b.pos(), "[" + b.text() + "] is not a discipline level");
                    yield BAD;
                }
                yield new Ir.Const(level.get(), Type.DISCIPLINE);
            }
            case Ast.TagLit t -> {
                if (!Catalog.TAGS.contains(t.tag())) {
                    warning(t.pos(), "unknown tag '#" + t.tag() + "'" + Near.question(t.tag(), Catalog.TAGS));
                }
                yield new Ir.Const(t.tag(), Type.TAG);
            }
            case Ast.Name n -> {
                Type t = scope.lookup(n.name());
                if (t != null) {
                    yield new Ir.Var(n.name(), t);
                }
                var c = Catalog.constant(n.name());
                if (c.isPresent()) {
                    yield new Ir.Const(c.get().value(), c.get().type());
                }
                error(n.pos(), Messages.unknownName(n.name(), null, scope.names()));
                yield BAD;
            }
            case Ast.CallExpr c -> {
                Primitive p = Catalog.primitive(c.call().name()).orElse(null);
                if (p == null) {
                    error(c.pos(), Messages.unknownName(c.call().name(), c.call().args(), scope.names()));
                    yield BAD;
                }
                if (p.kind() != Primitive.Kind.QUERY) {
                    error(c.pos(), "'" + p.name() + "' is an effect, not a value");
                    yield BAD;
                }
                yield new Ir.Query(p, args(p.params(), c.call().args(), scope, c.pos(), p.name()));
            }
            case Ast.Access a -> {
                Ir.Expr target = expr(a.target(), scope);
                if (target == BAD) {
                    yield BAD;
                }
                Property p = Catalog.property(target.type(), a.name()).orElse(null);
                if (p == null) {
                    error(a.pos(), target.type() + " has no property '" + a.name() + "'" + Messages.properties(target.type(), a.name()));
                    yield BAD;
                }
                if (p.callable() != (a.args() != null)) {
                    error(a.pos(), p.callable() ? "'" + a.name() + "' needs arguments " + signature(p.params())
                            : "'" + a.name() + "' is not callable");
                    yield BAD;
                }
                List<Ir.Expr> args = p.callable() ? args(p.params(), a.args(), scope, a.pos(), a.name()) : List.of();
                yield new Ir.Prop(target, p, args);
            }
            case Ast.Unary u -> {
                Type t = u.op().equals("not") ? Type.BOOL : Type.INT;
                yield new Ir.Unary(u.op(), typed(u.operand(), scope, t, u.op()), t);
            }
            case Ast.Binary b -> binary(b, scope);
            case Ast.In in -> {
                Ir.Expr value = expr(in.value(), scope);
                List<Ir.Expr> options = new ArrayList<>();
                for (Ast.Expr o : in.options()) {
                    Ir.Expr oe = expr(o, scope);
                    if (value != BAD && oe != BAD && !comparable(value.type(), oe.type())) {
                        error(o.pos(), "'in': " + oe.type() + " cannot be compared with " + value.type());
                    }
                    options.add(oe);
                }
                options.forEach(o -> compared(in.pos(), value, o));
                yield new Ir.In(value, List.copyOf(options));
            }
        };
    }

    /** A property that is only ever one of certain words, compared with a text. */
    private void compared(Ast.Pos pos, Ir.Expr property, Ir.Expr text) {
        if (property instanceof Ir.Prop p && p.type() == Type.STRING && text instanceof Ir.Const c && c.value() instanceof String s) {
            word(pos, s, Catalog.values(p.property()), "." + p.property().name());
        }
    }

    private static boolean comparable(Type a, Type b) {
        return a.isAssignableTo(b) || b.isAssignableTo(a);
    }

    private Ir.Expr binary(Ast.Binary b, Scope scope) {
        switch (b.op()) {
            case "and", "or" -> {
                return new Ir.Binary(b.op(), bool(b.left(), scope, b.op()), bool(b.right(), scope, b.op()), Type.BOOL);
            }
            case "+", "-", "*", "/" -> {
                return new Ir.Binary(b.op(), typed(b.left(), scope, Type.INT, b.op()), typed(b.right(), scope, Type.INT, b.op()), Type.INT);
            }
            case "<", "<=", ">", ">=" -> {
                return new Ir.Binary(b.op(), typed(b.left(), scope, Type.INT, b.op()), typed(b.right(), scope, Type.INT, b.op()), Type.BOOL);
            }
            default -> {
                Ir.Expr l = expr(b.left(), scope);
                Ir.Expr r = expr(b.right(), scope);
                if (l != BAD && r != BAD && !comparable(l.type(), r.type())) {
                    error(b.pos(), "'" + b.op() + "': " + l.type() + " cannot be compared with " + r.type() + Messages.instead(l, b.right()) + Messages.instead(r, b.left()));
                }
                compared(b.pos(), l, r);
                compared(b.pos(), r, l);
                return new Ir.Binary(b.op(), l, r, Type.BOOL);
            }
        }
    }
}
