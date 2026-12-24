package com.github.enerccio.vtes.engine;

import com.github.enerccio.vtes.cards.CardType;
import com.github.enerccio.vtes.dsl.compile.CustomChecks;
import com.github.enerccio.vtes.dsl.ir.Ir;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * The compiled card scripts, by id and name: the engine's only card source (it never reads the CSVs or images).
 * Immutable and shared between game copies.
 * <p>
 * A registry may lie over another ({@link #with}): the official cards, shared by every game, and a few custom ones of its own.
 */
public final class CardRegistry {

    private final String version;
    private final List<Ir.CardProgram> cards;
    /** The registry this one lies over, null for one that stands alone; never itself over another. */
    private final CardRegistry base;
    /** The cards laid over the base, as they were given. */
    private final List<Ir.CardProgram> extra;
    /** This registry's own cards. */
    private final Map<Integer, Ir.CardProgram> byId = new HashMap<>();
    private final Map<String, List<Ir.CardProgram>> byName = new HashMap<>();
    private final CardNames names;
    /** This registry without draft effects, null for one that has none. */
    private final CardRegistry plain;
    /** This registry with them, made when it is first asked for. */
    private CardRegistry drafted;

    public CardRegistry(Ir.ScriptSet scripts) {
        version = scripts.version();
        base = null;
        plain = null;
        extra = List.of();
        cards = List.copyOf(own(scripts.cards()));
        names = new CardNames(this);
    }

    private CardRegistry(CardRegistry base, List<Ir.CardProgram> extra) {
        this.base = base;
        this.plain = null;
        this.extra = List.copyOf(extra);
        List<Ir.CardProgram> own = own(extra);
        List<Ir.CardProgram> all = new ArrayList<>(base.cards.size() + own.size());
        all.addAll(base.cards);
        all.addAll(own);
        cards = java.util.Collections.unmodifiableList(all);
        names = new CardNames(base.names, own);
        version = version(base.version, own);
    }

    /** The same cards with their draft effects. */
    private CardRegistry(CardRegistry plain) {
        this.plain = plain;
        base = plain.base == null ? null : plain.base.withDraft();
        extra = plain.extra.stream().map(Ir.CardProgram::withDraft).toList();
        version = plain.version;
        names = plain.names;
        int below = plain.base == null ? 0 : plain.base.cards.size();
        List<Ir.CardProgram> all = new ArrayList<>(base == null ? List.of() : base.cards);
        for (Ir.CardProgram p : plain.cards.subList(below, plain.cards.size())) {
            Ir.CardProgram d = p.withDraft();
            all.add(d);
            byId.put(d.id(), d);
            byName.computeIfAbsent(d.name(), k -> new ArrayList<>()).add(d);
        }
        cards = java.util.Collections.unmodifiableList(all);
    }

    /**
     * These cards for a game with draft effects: the modes of each card's draft block stand after its own. The {@link #version} is the
     * same, since the scripts are.
     */
    public synchronized CardRegistry withDraft() {
        if (plain != null) {
            return this;
        }
        if (drafted == null) {
            drafted = new CardRegistry(this);
        }
        return drafted;
    }

    /** Whether the cards' draft effects can be used: the switch of the game that is played with this registry. */
    public boolean draftEffects() {
        return plain != null;
    }

    private List<Ir.CardProgram> own(List<Ir.CardProgram> programs) {
        List<Ir.CardProgram> all = new ArrayList<>();
        for (Ir.CardProgram p0 : programs) {
            Ir.CardProgram p = p0.tags().contains("combine_modes") ? combined(p0) : p0;
            all.add(p);
            byId.put(p.id(), p);
            byName.computeIfAbsent(p.name(), k -> new ArrayList<>()).add(p);
        }
        return all;
    }

    /**
     * This registry with more cards: it shares everything of this one, and looks in its own first. The cards' ids must be new.
     * The same cards make the same {@link #version}, in whatever order they are given; without any it is this registry.
     */
    public CardRegistry with(List<Ir.CardProgram> extra) {
        if (extra.isEmpty()) {
            return this;
        }
        if (plain != null) {
            return plain.with(extra).withDraft();
        }
        List<Ir.CardProgram> own = new ArrayList<>(this.extra);
        own.addAll(extra);
        own.sort(Comparator.comparingInt(Ir.CardProgram::id));
        for (int i = 0; i < own.size(); i++) {
            int id = own.get(i).id();
            if ((base == null ? this : base).byId.containsKey(id) || i > 0 && own.get(i - 1).id() == id) {
                throw new IllegalArgumentException("card " + id + " is there already");
            }
        }
        return new CardRegistry(base == null ? this : base, own);
    }

    private static String version(String base, List<Ir.CardProgram> own) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            md.update(base.getBytes(StandardCharsets.UTF_8));
            for (Ir.CardProgram p : own) {
                md.update(("\n" + p.id() + ":" + p.version()).getBytes(StandardCharsets.UTF_8));
            }
            return HexFormat.of().formatHex(md.digest(), 0, 8);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Whether the id is a custom card's: one that a user of the server made. */
    public static boolean custom(int id) {
        return id >= CustomChecks.FIRST_ID;
    }

    /** The cards this registry has beyond the one it lies over, by id; none for one that stands alone. */
    public List<Ir.CardProgram> extra() {
        return extra;
    }

    /** The cards by name as deck lists write them. */
    public CardNames names() {
        return names;
    }

    /**
     * "More than one Discipline can be used to play this card" (Illegalism, tag {@code combine_modes}): each set of two
     * or more of its modes is a mode of its own, after the card's own, requiring every Discipline it uses (G00086) and
     * doing all of their effects, in the card's order: one action, its modifiers together.
     */
    static Ir.CardProgram combined(Ir.CardProgram p) {
        List<Ir.ModeProgram> modes = new java.util.ArrayList<>(p.modes());
        int n = p.modes().size();
        for (int mask = 1; mask < (1 << n); mask++) {
            if (Integer.bitCount(mask) < 2) {
                continue;
            }
            List<Ir.ModeProgram> parts = new java.util.ArrayList<>();
            for (int i = 0; i < n; i++) {
                if ((mask & (1 << i)) != 0) {
                    parts.add(p.modes().get(i));
                }
            }
            modes.add(merge(parts));
        }
        return new Ir.CardProgram(p.id(), p.name(), p.file(), p.version(), p.traits(), p.tags(), List.copyOf(modes),
                p.nativeId(), p.rulings(), p.draft());
    }

    private static Ir.ModeProgram merge(List<Ir.ModeProgram> parts) {
        Ir.ModeProgram first = parts.getFirst();
        List<com.github.enerccio.vtes.cards.DisciplineLevel> disciplines = new java.util.ArrayList<>();
        List<String> tags = new java.util.ArrayList<>();
        List<Ir.Target> targets = new java.util.ArrayList<>();
        List<Ir.Effect> costs = new java.util.ArrayList<>();
        List<Ir.Effect> effects = new java.util.ArrayList<>();
        List<Ir.Effect> modifiers = new java.util.ArrayList<>();
        for (Ir.ModeProgram m : parts) {
            disciplines.addAll(m.selector().disciplines());
            m.tags().stream().filter(t -> !tags.contains(t)).forEach(tags::add);
            Ir.Play play = m.play();
            for (Ir.Target t : play.targets()) {
                if (targets.stream().noneMatch(o -> o.name().equals(t.name()))) {
                    targets.add(t);
                }
            }
            if (play.cost() != null) {
                costs.add(play.cost());
            }
            if (play.effect() != null) {
                effects.add(play.effect());
            }
            if (play.act() != null && play.act().modifiers() != null) {
                modifiers.add(play.act().modifiers());
            }
        }
        Ir.Play f = first.play();
        Ir.Act act = f.act() == null ? null
                : new Ir.Act(f.act().kind(), f.act().directed(), f.act().at(), modifiers.isEmpty() ? null : new Ir.Seq(List.copyOf(modifiers)));
        Ir.Play play = new Ir.Play(f.when(), f.condition(), f.requires(), List.copyOf(targets),
                costs.isEmpty() ? null : new Ir.Seq(List.copyOf(costs)), effects.isEmpty() ? null : new Ir.Seq(List.copyOf(effects)),
                act, f.terms(), f.passes(), f.replaceUntil(), f.limits());
        Ir.Selector sel = new Ir.Selector(List.copyOf(disciplines), first.selector().type(), null);
        return new Ir.ModeProgram(sel, List.copyOf(tags), play, first.statics(), first.triggers(), first.abilities(),
                first.strikes(), first.holdingLimit());
    }

    public String version() {
        return version;
    }

    public Ir.CardProgram get(int id) {
        Ir.CardProgram p = program(id);
        if (p == null) {
            throw new IllegalArgumentException("card " + id + " has no script");
        }
        return p;
    }

    /** The one script with this name; fails when none or several (advanced and base vampires share a name). */
    public Ir.CardProgram byName(String name) {
        List<Ir.CardProgram> all = new ArrayList<>(byName.getOrDefault(name, List.of()));
        if (base != null) {
            all.addAll(base.byName.getOrDefault(name, List.of()));
        }
        if (all.size() != 1) {
            throw new IllegalArgumentException(all.isEmpty() ? "no script named " + name : "several scripts named " + name);
        }
        return all.getFirst();
    }

    /** Every scripted card, in the script set's order, this registry's own after those it lies over. */
    public List<Ir.CardProgram> cards() {
        return cards;
    }

    public Optional<Ir.CardProgram> find(int id) {
        return Optional.ofNullable(program(id));
    }

    private Ir.CardProgram program(int id) {
        Ir.CardProgram p = byId.get(id);
        return p == null && base != null ? base.byId.get(id) : p;
    }

    static boolean is(Ir.CardProgram p, CardType t) {
        return p.traits().types().contains(t);
    }
}
