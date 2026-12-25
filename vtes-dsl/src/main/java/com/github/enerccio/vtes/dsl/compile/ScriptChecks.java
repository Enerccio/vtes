package com.github.enerccio.vtes.dsl.compile;

import com.github.enerccio.vtes.cards.CardType;
import com.github.enerccio.vtes.cards.Discipline;
import com.github.enerccio.vtes.cards.DisciplineLevel;
import com.github.enerccio.vtes.cards.Rulings;
import com.github.enerccio.vtes.dsl.Diagnostic;
import com.github.enerccio.vtes.dsl.ast.Ast;
import com.github.enerccio.vtes.dsl.ir.Ir;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Checks a script against its own {@code text} trait, so the behaviour can't drift from the wording it claims to
 * implement: the modes against the text's {@code [dis]} markers, the keyword tags of the first line, "Do not replace
 * until", the mode disciplines against the {@code disciplines} trait, a script with no rules on a card whose text has
 * some, and that cited rulings exist for the card. None of this needs the CSV.
 */
public final class ScriptChecks {

    private static final Pattern MARKERS = Pattern.compile("^((?:\\[[^\\]]+]\\s*)+)");
    private static final Pattern ALTERNATIVES = Pattern.compile("^\\[[^\\]]+](?:\\s+or\\s+\\[[^\\]]+])+");
    private static final Pattern ONE_MARKER = Pattern.compile("\\[([^\\]]+)]");
    private static final Pattern POLITICAL_STEALTH = Pattern.compile("act political[^{\\n]*\\{\\s*stealth\\(\\+1\\)");

    /** Keyword in the card text → tag the script must carry. Checked on the first line, where keywords are printed. */
    private static final Map<Pattern, String> KEYWORDS = new LinkedHashMap<>();

    static {
        KEYWORDS.put(Pattern.compile("^Unique\\b"), "unique");
        // the keyword ("Location.", "Master: unique location.", "Unique location. Hunting ground."), not a location named in
        // the rules ("Burn a location": Rewilding, Rampage; "Choose a location": Disputed Territory)
        KEYWORDS.put(Pattern.compile("(^|: |\\bunique )location\\b", Pattern.CASE_INSENSITIVE), "location");
        KEYWORDS.put(Pattern.compile("\\bHunting ground\\b", Pattern.CASE_INSENSITIVE), "hunting_ground");
        KEYWORDS.put(Pattern.compile("^Trifle\\."), "trifle");
        KEYWORDS.put(Pattern.compile("^Boon\\."), "boon");
        KEYWORDS.put(Pattern.compile("^Title\\."), "title");
        KEYWORDS.put(Pattern.compile("^Weapon\\b"), "weapon");
        KEYWORDS.put(Pattern.compile("^Weapon: gun\\b"), "gun");
        KEYWORDS.put(Pattern.compile("^Vehicle\\."), "vehicle");
        KEYWORDS.put(Pattern.compile("\\bFrenzy\\."), "frenzy");
        KEYWORDS.put(Pattern.compile("^Master: out-of-turn\\b"), "out_of_turn");
        // a vampire's "Infernal." sentence (Sargon), which the engine reads from the tag
        KEYWORDS.put(Pattern.compile("(^|[.:] )Infernal\\."), "infernal");
    }

    private ScriptChecks() {
    }

    /**
     * A crypt card with nothing to script beyond its traits: its text is one sentence of sect and title
     * ("Camarilla.", "Camarilla Prince of Cape Town."), with no ability after a colon.
     */
    public static boolean vanilla(Ir.Traits traits) {
        String text = traits.text().trim();
        // "Sabbat: Black Hand." (Piotr Andreikov): a sect keyword after the colon, nothing to run (G00012)
        if (traits.crypt() && text.matches("[A-Za-z ]+[:.] Black Hand( Seraph)?\\.( Seraph\\.)?")) {
            return true;
        }
        // an ally whose text is only its data: "Unique mortal with 2 life. 2 strength, 0 bleed." (The Knights)
        if (traits.types().contains(CardType.ALLY)
                && text.matches("(Unique )?[A-Za-z ]+ with \\d+ life\\. \\d+ strength, \\d+ bleed\\.")) {
            return true;
        }
        return traits.crypt() && !text.contains(":") && text.split("\\.\\s").length == 1;
    }

    /** A member that does something when the card is played or in play (in a mode, an ability or a strike too). */
    static boolean behaviour(Ast.Member m) {
        return switch (m) {
            case Ast.Mode mode -> mode.members().stream().anyMatch(ScriptChecks::behaviour);
            case Ast.Effect e -> true;
            case Ast.Cost c -> true;
            case Ast.Terms t -> true;
            case Ast.Passes p -> true;
            case Ast.Act a -> true;
            case Ast.Static st -> true;
            case Ast.Trigger t -> true;
            case Ast.Ability a -> true;
            case Ast.Strike st -> true;
            case Ast.Replace r -> true;
            case Ast.Native n -> true;
            default -> false;
        };
    }

    private static boolean referendum(Ast.Member m) {
        return m instanceof Ast.Passes || m instanceof Ast.Terms
                || m instanceof Ast.Mode mode && mode.members().stream().anyMatch(ScriptChecks::referendum);
    }

    /** @param rulings may be null to skip the ruling-reference check */
    public static void check(Ast.CardDecl decl, Ir.CardProgram program, Rulings rulings, List<Diagnostic> out) {
        Ir.Traits traits = program.traits();
        String text = traits.text();
        // an empty mode is no rule: a skeleton imported with "mode [vic] { }" for each Discipline is not scripted
        // a requirement, a limit or a target alone does nothing: the importer writes "requires" from the text's
        // "Requires a ..." line, so a skeleton with only that is not scripted
        boolean rules = decl.members().stream().anyMatch(ScriptChecks::behaviour);
        if (!rules && !vanilla(traits) && !text.isBlank()) {
            out.add(Diagnostic.error(decl.pos(), "the script has no rules, but the card text has: \"" + firstLine(text) + "\""));
        }
        // a political action does what its referendum passes (or what its terms choose): with neither it calls a
        // referendum that changes nothing
        if (rules && program.nativeId() == null && traits.types().contains(CardType.POLITICAL_ACTION)
                && decl.members().stream().noneMatch(ScriptChecks::referendum)) {
            out.add(Diagnostic.error(decl.pos(), "a political action with no passes or terms: \"" + firstLine(text) + "\""));
        }
        // a political action is at +1 stealth already (Rulebook p. 22): "as a +1 stealth political action" is that default,
        // and a stealth(+1) among the action's modifiers would make it +2. An action card played from hand says its own
        // stealth instead (Charming Lobby: "+1 stealth political action" is its stealth(+1))
        if (decl.source() != null && !traits.types().contains(CardType.ACTION)
                && POLITICAL_STEALTH.matcher(decl.source()).find() && !text.contains("+2 stealth political")) {
            out.add(Diagnostic.error(decl.pos(), "a political action has +1 stealth by default (Rulebook p. 22): "
                    + "stealth(+1) in its act would make it +2"));
        }
        // an action card is played as an action: the engine offers a mode only with its act ("act other undirected"
        // for an action of no basic kind), so a mode with none would never be played
        if (rules && program.nativeId() == null && traits.types().equals(List.of(CardType.ACTION))
                && program.modes().stream().anyMatch(m -> m.play() != null && m.play().act() == null)) {
            out.add(Diagnostic.error(decl.pos(), "an action card with no act, never offered: \"" + firstLine(text) + "\""));
        }
        List<Ast.Mode> modes = new ArrayList<>();
        Set<String> tags = new HashSet<>();
        boolean replace = false;
        List<Ast.Ruling> cited = new ArrayList<>();
        for (Ast.Member m : decl.members()) {
            collect(m, modes, tags, cited);
            replace |= m instanceof Ast.Replace;
        }
        for (Ast.Mode mode : modes) {
            for (Ast.Member m : mode.members()) {
                collect(m, new ArrayList<>(), tags, cited);
                replace |= m instanceof Ast.Replace;
            }
        }
        if (!traits.crypt()) {
            checkModes(decl, text, modes, out, traits.types().contains(com.github.enerccio.vtes.cards.CardType.POWER));
            checkDisciplines(traits, modes, out);
            checkDraft(decl, program, cited, out);
        }
        String first = firstLine(text);
        if (traits.crypt() && first.contains(":")) {
            // a crypt card's keywords are its sect, clan and title before the colon; the ability after it may name
            // locations or weapons without being one (Arika)
            first = first.substring(0, first.indexOf(':'));
        }
        for (Map.Entry<Pattern, String> k : KEYWORDS.entrySet()) {
            if (k.getKey().matcher(first).find() && !tags.contains(k.getValue())) {
                out.add(Diagnostic.error(decl.pos(), "the card text says \"" + first + "\": add tag " + k.getValue()));
            }
        }
        // the Black Hand traits of a vampire (Rulebook p. 41), not "Black Hand vampires can ..." (Olga Triminov)
        if (traits.crypt() && Pattern.compile("(^|[:.] )Black Hand( Seraph)?[.:]").matcher(text).find() && !tags.contains("black_hand")) {
            out.add(Diagnostic.error(decl.pos(), "the card text says Black Hand: add tag black_hand"));
        }
        if (traits.crypt() && Pattern.compile("\\bSeraph[.:]").matcher(text).find() && !tags.contains("seraph")) {
            out.add(Diagnostic.error(decl.pos(), "the card text says Seraph: add tag seraph"));
        }
        if (text.contains("(limited)") && !tags.contains("limited")) {
            out.add(Diagnostic.error(decl.pos(), "the card text says (limited): add tag limited"));
        }
        // "Do not replace as long as this card is in play" (the Falls, Recalled to the Founder) is a delay too
        // a quoted "Do not replace until" names another card's directive (Black Hand Ritual), not this card's
        boolean textDelays = text.replace("\"Do not replace until\"", "").contains("Do not replace until")
                || text.contains("Do not replace this card until") || text.contains("Do not replace as long as");
        if (textDelays != replace) {
            out.add(Diagnostic.error(decl.pos(), textDelays ? "the card text delays replacement: add 'replace until ...'"
                    : "'replace until' but the card text has no \"Do not replace until\""));
        }
        // "During X, do Y": only one Y per X with this card (Rulebook p. 16), so such an ability needs a limit, or a
        // lock as its cost (locked, it can't be used again); one whose cost is a master phase action is limited by those
        // (Powerbase: Rome: "during the polling step" is another ability's), and one paid in transfers by the transfers
        // (Tomb of Rameses III: "for each blood counter you transfer")
        // "burn X blood to get +X votes" (Bela Kardoza): a blood for each, as often as the blood lasts
        if (DURING.matcher(text).find() && !text.contains("burn X blood")) {
            for (Ir.ModeProgram mode : program.modes()) {
                for (Ir.Ability a : mode.abilities()) {
                    Ir.Play p = a.play();
                    // paying a card's cost is no "During X" window: once for each card paid (Fatuus Mastery)
                    if (p.when() != null && p.act() == null && p.limits().isEmpty() && !invokes(p.cost(), "lock")
                            && !p.when().timing().name().equals("paying_cost")
                            && !invokes(p.cost(), "spend_master_phase_action") && !invokes(p.cost(), "spend_transfers")) {
                        out.add(Diagnostic.error(decl.pos(), "the card text says \"During ...\": ability "
                                + (a.label() == null ? "" : "\"" + a.label() + "\" ")
                                + "needs a limit (one per that window, Rulebook p. 16) or a lock cost"));
                    }
                }
            }
        }
        checkTimes(decl, program, rulings != null, out);
        if (rulings != null) {
            Set<String> known = rulings.referencesForCard(decl.id());
            for (Ast.Ruling r : cited) {
                if (!rulings.referenceExists(r.reference())) {
                    out.add(Diagnostic.error(r.pos(), "ruling reference \"" + r.reference() + "\" is not in references.yaml"));
                } else if (!known.contains(r.reference())) {
                    out.add(Diagnostic.error(r.pos(), "ruling \"" + r.reference() + "\" is not a ruling of this card or its groups"));
                }
            }
        }
    }

    /** What decides who blocks an action and what it bleeds for: settled before the action's effect runs. */
    private static final Set<String> BEFORE_RESOLUTION = Set.of("stealth", "intercept", "bleed", "bleed_cap", "cannot_block", "cannot_be_blocked");
    /** Moves before range, which is long determined as a strike resolves. */
    private static final Set<String> BEFORE_STRIKES = Set.of("maneuver", "grant_optional_maneuver");

    /**
     * An effect that comes too late: an action's effect runs as the action resolves, after the block attempts and the bleed
     * (Rulebook p. 26), and a strike's as the strike resolves, after range. A custom card is told, not refused.
     */
    private static void checkTimes(Ast.CardDecl decl, Ir.CardProgram program, boolean official, List<Diagnostic> out) {
        List<Ir.ModeProgram> modes = new ArrayList<>(program.modes());
        if (program.draft() != null) {
            modes.addAll(program.draft().modes());
        }
        List<Ir.Play> actions = new ArrayList<>();
        List<Ir.Play> strikes = new ArrayList<>();
        for (Ir.ModeProgram mode : modes) {
            actions.add(mode.play());
            mode.abilities().forEach(a -> actions.add(a.play()));
            mode.strikes().forEach(st -> strikes.add(st.play()));
        }
        Set<String> late = new java.util.TreeSet<>();
        actions.stream().filter(p -> p != null && p.act() != null).forEach(p -> late(p.effect(), BEFORE_RESOLUTION, "action", late));
        for (String l : late) {
            String message = l.equals("hunt_successful")
                    ? "action.hunt_successful is not known yet in the action's effect: ask it in the act block, on action_resolved if action.hunt_successful { … }"
                    : l + " in an action's effect holds only as the action resolves, too late for blocks and the bleed: write it in the act block, act … { " + l + "(…) }";
            out.add(official ? Diagnostic.error(decl.pos(), message) : Diagnostic.warning(decl.pos(), message));
        }
        late.clear();
        strikes.stream().filter(java.util.Objects::nonNull).forEach(p -> late(p.effect(), BEFORE_STRIKES, "round", late));
        for (String l : late) {
            String message = l + " in a strike's effect comes after range is determined: write it as an ability of the strike, ability { when maneuver effect { maneuver() } }";
            out.add(official ? Diagnostic.error(decl.pos(), message) : Diagnostic.warning(decl.pos(), message));
        }
    }

    /** The primitives among {@code names} that the effect runs at once or for no longer than {@code scope}, and a question for a hunt's success. */
    private static void late(Ir.Effect e, Set<String> names, String scope, Set<String> found) {
        switch (e) {
            case Ir.Invoke i when names.contains(i.primitive().name()) -> found.add(i.primitive().name());
            case Ir.Seq q -> q.steps().forEach(x -> late(x, names, scope, found));
            case Ir.Together t -> t.parts().forEach(x -> late(x, names, scope, found));
            case Ir.Either o -> o.options().forEach(x -> late(x, names, scope, found));
            case Ir.May m -> late(m.body(), names, scope, found);
            case Ir.Choose c -> late(c.body(), names, scope, found);
            case Ir.ForEach f -> late(f.body(), names, scope, found);
            case Ir.Lasting l when l.scope().equals(scope) -> late(l.body(), names, scope, found);
            case Ir.If i -> {
                if (scope.equals("action") && asksHunt(i.condition())) {
                    found.add("hunt_successful");
                }
                late(i.then(), names, scope, found);
                late(i.otherwise(), names, scope, found);
            }
            case null, default -> {
            }
        }
    }

    private static boolean asksHunt(Ir.Expr e) {
        return switch (e) {
            case Ir.Prop p -> p.property().name().equals("hunt_successful");
            case Ir.Unary u -> asksHunt(u.operand());
            case Ir.Binary b -> asksHunt(b.left()) || asksHunt(b.right());
            case null, default -> false;
        };
    }

    /** The draft modes require what the markers at the beginning of the draft text's lines say: "[cel] As [aus] above." */
    private static void checkDraft(Ast.CardDecl decl, Ir.CardProgram program, List<Ast.Ruling> cited, List<Diagnostic> out) {
        Ast.Draft draft = decl.members().stream().filter(Ast.Draft.class::isInstance).map(Ast.Draft.class::cast).findFirst().orElse(null);
        if (draft == null || program.draft() == null || program.draft().text().isEmpty()) {
            return;
        }
        for (Ast.Member m : draft.members()) {
            List<Ast.Member> inner = m instanceof Ast.Repeat r ? r.members() : m instanceof Ast.Mode mode ? mode.members() : List.of();
            inner.forEach(x -> collect(x, new ArrayList<>(), new HashSet<>(), cited));
        }
        Set<String> disciplines = new java.util.TreeSet<>();
        boolean clan = false;
        for (String line : program.draft().text().lines().map(String::trim).toList()) {
            Matcher alt = ALTERNATIVES.matcher(line);
            Matcher marks = MARKERS.matcher(line);
            if (!alt.find() && !marks.find()) {
                continue;
            }
            Matcher one = ONE_MARKER.matcher(alt.reset().find() ? alt.group() : marks.group());
            while (one.find()) {
                String s = one.group(1).trim();
                if (DisciplineLevel.parse(s).isPresent()) {
                    disciplines.add(DisciplineLevel.parse(s).get().toString());
                } else if (!TWO_TYPE_MARKERS.contains(s)) {
                    clan = true;
                }
            }
        }
        Set<String> required = new java.util.TreeSet<>();
        program.draft().modes().forEach(m -> m.traits().disciplines().forEach(g -> g.forEach(d -> required.add(d.toString()))));
        if (!disciplines.equals(required)) {
            out.add(Diagnostic.error(draft.pos(), "the draft modes require " + required + ", the draft text " + disciplines));
        }
        if (clan != program.draft().modes().stream().anyMatch(m -> !m.traits().clans().isEmpty())) {
            out.add(Diagnostic.error(draft.pos(), clan ? "the draft text requires a clan: write it into the mode's markers, mode [Tremere] as above"
                    : "a draft mode requires a clan, the draft text does not"));
        }
    }

    private static final Pattern DURING = Pattern.compile("\\b[Dd]uring (your|any|each|a|an|the)\\b");

    private static boolean invokes(Ir.Effect e, String name) {
        return switch (e) {
            case null -> false;
            case Ir.Invoke i -> i.primitive().name().equals(name);
            case Ir.Seq q -> q.steps().stream().anyMatch(x -> invokes(x, name));
            case Ir.Together t -> t.parts().stream().anyMatch(x -> invokes(x, name));
            case Ir.Either o -> o.options().stream().allMatch(x -> invokes(x, name));
            case Ir.If i -> invokes(i.then(), name) && invokes(i.otherwise(), name);
            case Ir.Choose c -> invokes(c.body(), name);
            case Ir.May m -> false;
            default -> false;
        };
    }

    private static String firstLine(String text) {
        return text.lines().findFirst().orElse("").trim();
    }

    private static void collect(Ast.Member m, List<Ast.Mode> modes, Set<String> tags, List<Ast.Ruling> cited) {
        switch (m) {
            case Ast.Mode mode -> modes.add(mode);
            case Ast.Tags t -> tags.addAll(t.tags());
            case Ast.Ruling r -> cited.add(r);
            case Ast.Ability a -> a.members().forEach(x -> collect(x, modes, tags, cited));
            case Ast.Strike s -> s.members().forEach(x -> collect(x, modes, tags, cited));
            default -> {
            }
        }
    }

    /**
     * The modes must match the text's line markers one to one ({@code [cel][pre]}, {@code [REACTION]}, ...); a mode with a
     * label and no marker is an "Alternatively" use and is left out.
     */
    private static final Set<String> TWO_TYPE_MARKERS = Set.of("ACTION", "ACTION MODIFIER", "REACTION", "COMBAT");

    private static void checkModes(Ast.CardDecl decl, String text, List<Ast.Mode> modes, List<Diagnostic> out, boolean power) {
        Map<String, Integer> expected = new TreeMap<>();
        Set<String> eitherOrBoth = new java.util.HashSet<>();
        // a line with only type markers ("[ACTION MODIFIER][REACTION]": Wanderer's Counsel) is a use with no Discipline,
        // written as a mode with a label only
        boolean typeOnly = false;
        // a line whose use has two alternatives ("[vis] Press, or prevent 1 damage": Stonestrength), two labelled modes
        // of that marker
        Set<String> twoUses = new java.util.HashSet<>();
        for (String line : text.lines().toList()) {
            Matcher alt = ALTERNATIVES.matcher(line.trim());
            if (alt.find()) {
                // "[obf] or [tha] ...": either Discipline plays the card, so each is a mode of its own
                Matcher one = ONE_MARKER.matcher(alt.group());
                while (one.find()) {
                    expected.merge("[" + one.group(1).trim() + "]", 1, Integer::sum);
                }
                continue;
            }
            Matcher m = MARKERS.matcher(line.trim());
            if (m.find()) {
                List<String> parts = new ArrayList<>();
                Matcher one = ONE_MARKER.matcher(m.group(1));
                while (one.find()) {
                    parts.add(one.group(1).trim());
                }
                // a power's uses ("[COMBAT] [2 CONVICTION] ..."): abilities of the power in play, used by locking it (the
                // VEKN imbued appendix), not modes
                if (power) {
                    parts.removeIf(p -> TWO_TYPE_MARKERS.contains(p) || p.matches("\\d+ CONVICTION"));
                }
                // "[mel] [ACTION MODIFIER][REACTION]": either type, by who plays it (Madrigal), so the mode names none
                if (parts.stream().filter(TWO_TYPE_MARKERS::contains).count() > 1) {
                    parts.removeIf(TWO_TYPE_MARKERS::contains);
                }
                String key = String.join("", parts.stream().map(p -> "[" + p + "]").toList());
                if (key.isEmpty()) {
                    typeOnly = true;
                    continue;
                }
                // "either in combat or as a (D) action" (Predator's Transformation [ABO]): one use in two windows
                if (line.contains(", or ") || line.matches(".* either in .* or as .*")) {
                    twoUses.add(key);
                }
                if (key.equals("[MERGED]")) {
                    // an advanced vampire's text once merged (Rulebook p. 36): members guarded by self.merged, not a mode
                    continue;
                }
                expected.merge(key, 1, Integer::sum);
                if (line.contains("and/or")) {
                    eitherOrBoth.add(key); // "X and/or Y": two plays of the line, Y alone or with X (I am Legion)
                }
            }
        }
        Map<String, Integer> actual = new TreeMap<>();
        for (Ast.Mode mode : modes) {
            if (mode.selectors().isEmpty()) {
                // a mode with a label only: a way to play the card that the text gives with "Alternatively"
                // (Emergency Preparations), or a second timing it names ("play before range is determined to set the
                // range": High Ground), not a line marker
                // or one of two effects joined by "or (D)", the second directed (Black Hand Ritual), or a cancel offered
                // beside the card's other effect ("maneuver or press or burn 1 blood to cancel": Groundfighting)
                // ("Or play when ...": Determine), or one of two windows the text names ("Only usable during a bleed
                // action against you or during the polling step": Protected District)
                if (!text.contains("Alternatively") && !text.contains("\nOr play when") && !text.contains("play before range is determined to")
                        && !text.contains(" or (D) ") && !text.matches("(?s).*\\(this is a [^)]*\\(D\\) action if .*") && !text.matches("(?s).*Only usable during [^.]* or during .*") && !text.matches("(?s).*Only usable if [^.]*, or during the polling step .*") && !text.matches("(?s).* or burn (\\d+|a) blood to cancel .*") && !typeOnly) {
                    out.add(Diagnostic.error(mode.pos(), "a mode with no marker needs an \"Alternatively\" in the card text"));
                }
                continue;
            }
            String key = String.join("", mode.selectors().stream().map(p -> "[" + p + "]").toList());
            if (mode.label() != null && twoUses.contains(key)) {
                actual.put(key, 1);
                continue;
            }
            actual.merge(key, 1, Integer::sum);
        }
        for (String key : eitherOrBoth) {
            if (actual.getOrDefault(key, 0) == 2 && expected.get(key) == 1) {
                actual.put(key, 1);
            }
        }
        if (!expected.equals(actual)) {
            out.add(Diagnostic.error(decl.pos(), "modes " + actual.keySet() + " do not match the card text's markers "
                    + expected.keySet()));
        }
    }

    private static void checkDisciplines(Ir.Traits traits, List<Ast.Mode> modes, List<Diagnostic> out) {
        Set<Discipline> allowed = new HashSet<>();
        for (List<DisciplineLevel> group : traits.disciplines()) {
            group.forEach(l -> allowed.add(l.discipline()));
        }
        for (Ast.Mode mode : modes) {
            for (String s : mode.selectors()) {
                DisciplineLevel.parse(s).ifPresent(l -> {
                    if (!allowed.contains(l.discipline())) {
                        out.add(Diagnostic.error(mode.pos(), "mode [" + s + "]: the card's disciplines trait does not include "
                                + l.discipline()));
                    }
                });
            }
        }
    }

    private static boolean empty(Ir.Effect e) {
        return e == null || e instanceof Ir.Seq s && s.steps().stream().allMatch(ScriptChecks::empty);
    }
}
