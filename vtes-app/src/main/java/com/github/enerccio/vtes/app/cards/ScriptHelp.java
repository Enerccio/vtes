package com.github.enerccio.vtes.app.cards;

import com.github.enerccio.vtes.app.replay.CardLibrary;
import com.github.enerccio.vtes.dsl.assist.ScriptPlace;
import com.github.enerccio.vtes.dsl.assist.Signature;
import com.github.enerccio.vtes.dsl.catalog.Catalog;
import com.github.enerccio.vtes.dsl.catalog.Param;
import com.github.enerccio.vtes.dsl.catalog.Primitive;
import com.github.enerccio.vtes.dsl.catalog.Property;
import com.github.enerccio.vtes.dsl.catalog.Timing;
import com.github.enerccio.vtes.dsl.catalog.Type;
import com.github.enerccio.vtes.dsl.ir.Ir;
import com.github.enerccio.vtes.engine.CardSearch;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/** What a card designer can look up: every word of the language ({@link Catalog}) with what it means, and the official cards that use it. */
public final class ScriptHelp {

    /** What a word is. */
    public enum Kind {
        PART("part of a card"), STATEMENT("statement"), EFFECT("effect"), MODIFIER("modifier"), QUERY("value"), PROPERTY("property"), TIMING("time"),
        TAG("tag"), VALUE("name");

        private final String label;

        Kind(String label) {
            this.label = label;
        }

        /** For people. */
        public String label() {
            return label;
        }
    }

    /**
     * @param sign how it is written, with what stands in its brackets; what may be left out has a question mark
     * @param doc  what it means, empty when its name says it
     * @param params what stands in its brackets, with the words that each takes; empty for a word without
     */
    public record Word(String name, Kind kind, String sign, String doc, List<Signature.Parameter> params) {

        Word(String name, Kind kind, String sign, String doc) {
            this(name, kind, sign, doc, List.of());
        }

        /**
         * What the parameters that take certain words are given, a line for each: <code>phase: a phase of the turn, one of "unlock", "master"</code>.
         *
         * @param docs with what a word means, where that isn't plain
         */
        public List<String> values(boolean docs) {
            return params.stream().filter(p -> !p.values().isEmpty()).map(p -> p.name() + ": " + p.means() + (p.only() ? ", one of " : ", such as ") + p.values().stream()
                    .filter(v -> !v.text().equals("\"\"")).map(v -> v.text() + (docs && !v.doc().isEmpty() ? " (" + v.doc() + ")" : "")).collect(Collectors.joining(", "))).toList();
        }
    }

    private static final Pattern TOKEN = Pattern.compile("\"\"\".*?\"\"\"|\"(?:[^\"\\\\\\n]|\\\\.)*\"|//[^\\n]*|/\\*.*?\\*/|#?[A-Za-z_]\\w*", Pattern.DOTALL);
    private static final Pattern ICON = Pattern.compile("\\[[A-Za-z]{3}]");
    private static final Pattern SAID = Pattern.compile("[+-]?\\d+r?|[a-z]+");
    /** How many cards that are like a text are worth a look. */
    private static final int LIKE = 200;
    private static final int WORDS = 20;
    /** Words of a sentence that say nothing about what is looked for. */
    private static final Set<String> SMALL = Set.of("a", "an", "the", "with", "of", "to", "for", "in", "on", "at", "your", "you", "this", "that", "is", "it", "its", "and", "or", "from",
            "gets", "get", "can", "card", "how", "do", "i", "s", "r");

    private final CardLibrary library;
    private final List<Word> words;
    /** The official cards whose rules use a word, those with the shortest scripts first. */
    private Map<String, List<Ir.CardProgram>> uses;
    /** How many official cards use a word. */
    private final Map<String, Integer> counts = new HashMap<>();
    private List<Said> said;
    /** In how many official texts a word, or two or three in a row, stand. */
    private final Map<String, Integer> frequency = new HashMap<>();

    /** What a card's text says: its words, and those that stand in a row. */
    private record Said(Ir.CardProgram card, Set<String> parts) {
    }

    public ScriptHelp(CardLibrary library) {
        this.library = library;
        this.words = words();
    }

    /** Every word there is. */
    public List<Word> all() {
        return words;
    }

    /** What the word in a script can mean: a property of several things is there once for each. */
    public List<Word> named(String word) {
        return words.stream().filter(w -> w.name().equals(word)).toList();
    }

    /** How a word is called: its parameters with their types, explanations and words. More than one when several things have a property of that name. */
    public List<Signature> signature(String word) {
        return Signature.named(word);
    }

    /**
     * What is at a place of a script: the call and the parameter, what fits there, and which parameters have no value yet.
     *
     * @param offset counted in characters from the beginning of the script
     */
    public ScriptPlace at(String script, int offset) {
        return ScriptPlace.at(script, offset);
    }

    /** The words that fit what is asked in plain words: by their names first, then by what is written about them; those that fit all of it before the others. */
    public List<Word> find(String asked) {
        List<String> parts = Arrays.stream(asked.toLowerCase(Locale.ROOT).split("[^a-z]+")).filter(p -> !p.isEmpty() && !SMALL.contains(p)).distinct().toList();
        if (parts.isEmpty()) {
            return List.of();
        }
        List<Word> all = words.stream().filter(w -> parts.stream().allMatch(p -> text(w).contains(p))).toList();
        if (all.isEmpty()) {
            all = words.stream().filter(w -> parts.stream().anyMatch(p -> List.of(w.name().split("_")).contains(p))).toList();
        }
        return all.stream().sorted(Comparator.comparingInt((Word w) -> rank(w, parts)).thenComparing(Word::kind).thenComparing(w -> w.name().length())).toList();
    }

    /** The words whose names and explanations share the most with what is asked, when none fits all of it; rarer words count more, and endings don't. */
    public List<Word> near(String asked) {
        Set<String> parts = stems(asked);
        Map<String, Long> often = words.stream().flatMap(w -> stems(text(w)).stream()).collect(Collectors.groupingBy(x -> x, Collectors.counting()));
        Map<Word, Double> near = new HashMap<>();
        for (Word w : words) {
            Set<String> its = stems(text(w));
            double shared = parts.stream().filter(its::contains).mapToDouble(p -> Math.log((double) (words.size() + 1) / often.get(p))).sum();
            if (shared > 0) {
                near.put(w, shared / Math.sqrt(8 + its.size()));
            }
        }
        return near.entrySet().stream().sorted(Comparator.comparing((Map.Entry<Word, Double> e) -> -e.getValue()).thenComparing(e -> e.getKey().sign())).limit(WORDS).map(Map.Entry::getKey).toList();
    }

    private static Set<String> stems(String text) {
        return Arrays.stream(text.toLowerCase(Locale.ROOT).split("[^a-z]+")).filter(p -> p.length() > 1 && !SMALL.contains(p))
                .map(p -> p.length() > 4 ? p.replaceFirst("(?:ing|ed|es|s)$", "") : p).collect(Collectors.toSet());
    }

    private static String text(Word w) {
        return (w.name() + " " + w.doc() + " " + given(w)).toLowerCase(Locale.ROOT);
    }

    /** The words its parameters take. */
    private static String given(Word w) {
        return w.params().stream().flatMap(p -> p.values().stream()).map(Signature.Value::text).collect(Collectors.joining(" "));
    }

    private static int rank(Word w, List<String> parts) {
        String name = w.name().toLowerCase(Locale.ROOT);
        List<String> of = List.of(name.split("_"));
        Set<String> its = Arrays.stream((name + " " + given(w)).toLowerCase(Locale.ROOT).split("[^a-z]+")).collect(Collectors.toSet());
        return name.equals(String.join("_", parts)) ? 0 : of.size() == parts.size() && of.containsAll(parts) || !of.containsAll(parts) && its.containsAll(parts) && parts.stream().anyMatch(of::contains) ? 1 : of.containsAll(parts) ? 2
                : parts.stream().allMatch(name::contains) ? 3 : 4;
    }

    /** The official cards that use a word outside of their texts, the simplest first. */
    public synchronized List<Ir.CardProgram> cards(String word) {
        if (uses == null) {
            uses = uses();
        }
        return uses.getOrDefault(word, List.of());
    }

    /** The official cards whose text says these words, those that say them in this order first, then the ones with the shortest texts. */
    public List<Ir.CardProgram> saying(String text) {
        String whole = text.toLowerCase(Locale.ROOT).strip();
        CardSearch.Query q = new CardSearch.Query();
        q.text = text;
        return library.search().find(q).stream().sorted(Comparator.comparing((Ir.CardProgram p) -> !p.traits().text().toLowerCase(Locale.ROOT).contains(whole))
                .thenComparing(p -> p.traits().text().length())).toList();
    }

    /**
     * The official cards whose texts are most like this one, the nearest first: they share its rarer words and turns of phrase and say little else. Which
     * Discipline an icon names makes no difference.
     */
    public synchronized List<Ir.CardProgram> like(String text) {
        if (said == null) {
            said = library.registry().cards().stream().map(p -> new Said(p, parts(p.traits().text()))).toList();
            said.forEach(s -> s.parts().forEach(x -> frequency.merge(x, 1, Integer::sum)));
        }
        Set<String> asked = parts(text);
        Map<Ir.CardProgram, Double> near = new HashMap<>();
        for (Said s : said) {
            double shared = s.parts().stream().filter(asked::contains).mapToDouble(this::weight).sum();
            if (shared > 0) {
                near.put(s.card(), shared / Math.sqrt(20 + s.parts().stream().mapToDouble(this::weight).sum()));
            }
        }
        return near.entrySet().stream().sorted(Comparator.comparing((Map.Entry<Ir.CardProgram, Double> e) -> -e.getValue()).thenComparing(e -> e.getKey().id()))
                .limit(LIKE).map(Map.Entry::getKey).toList();
    }

    private double weight(String part) {
        return Math.log((double) (said.size() + 1) / frequency.getOrDefault(part, 1));
    }

    private static Set<String> parts(String text) {
        List<String> w = SAID.matcher(ICON.matcher(text).replaceAll(" icon ").toLowerCase(Locale.ROOT)).results().map(m -> m.group()).toList();
        Set<String> out = new HashSet<>(w);
        for (int i = 0; i + 1 < w.size(); i++) {
            out.add(w.get(i) + " " + w.get(i + 1));
            if (i + 2 < w.size()) {
                out.add(w.get(i) + " " + w.get(i + 1) + " " + w.get(i + 2));
            }
        }
        return out;
    }

    /** The words of a kind that the most official cards use, by their names. */
    public synchronized List<Word> common(Kind kind, int most) {
        cards("");
        return words.stream().filter(w -> w.kind() == kind && counts.containsKey(w.name())).sorted(Comparator.comparing((Word w) -> -counts.get(w.name())).thenComparing(Word::sign))
                .limit(most).sorted(Comparator.comparing(Word::sign)).toList();
    }

    /** A script as that of the card with this number and name, without what is only for official cards. */
    public String own(String script, int number, String name) {
        return ScriptText.copied(script, number, name);
    }

    /** The script of an official card. */
    public String script(Ir.CardProgram card) {
        return ScriptText.official(card);
    }

    /** What a script says about playing the card: all but its traits and what is only for official cards. */
    public String rules(String script) {
        return ScriptText.rules(script);
    }

    private Map<String, List<Ir.CardProgram>> uses() {
        Map<String, List<Ir.CardProgram>> out = new HashMap<>();
        Map<Ir.CardProgram, Integer> length = new HashMap<>();
        Set<String> known = words.stream().map(Word::name).collect(Collectors.toSet());
        for (Ir.CardProgram p : library.registry().cards()) {
            String rules = ScriptText.rules(ScriptText.printed(p));
            length.put(p, rules.length());
            Set<String> in = new HashSet<>();
            for (Matcher m = TOKEN.matcher(rules); m.find(); ) {
                String t = m.group().startsWith("#") ? m.group().substring(1) : m.group();
                if (known.contains(t)) {
                    in.add(t);
                }
            }
            if (p.draft() != null) {
                in.add("draft");
            }
            in.forEach(w -> counts.merge(w, 1, Integer::sum));
            in.forEach(w -> out.computeIfAbsent(w, x -> new ArrayList<>()).add(p));
        }
        out.replaceAll((w, cards) -> cards.stream().sorted(Comparator.comparing((Ir.CardProgram p) -> length.get(p)).thenComparing(Ir.CardProgram::name)).toList());
        return out;
    }

    // ---- the words --------------------------------------------------------------------------------------------------

    private static List<Word> words() {
        List<Word> out = new ArrayList<>();
        part(out, "traits", "traits { \u2026 }", "What is printed on the card: its type, its cost, its Disciplines, its text. The form beside the script writes them.");
        part(out, "tags", "tags unique, location", "The words on the card's first line that mean something in the rules: unique, location, gun, trifle.");
        part(out, "mode", "mode [aus] { \u2026 }", "One way to play the card: [aus] with the basic Discipline, [AUS] with the superior one, [REACTION] for a card of two types, or \"a name\" for a choice that has no icon.");
        part(out, "requires", "requires this.titled", "What has to be true to play the card. \"this\" is the minion that plays it.");
        part(out, "when", "when during_action", "When it can be used, if its type doesn't say that already. Which times there are: look for \"time\" words.");
        part(out, "target", "target v: vampire where v.ready", "Something that is chosen as the card is played. It gets a name, here v, and \"where\" says what fits.");
        part(out, "cost", "cost { burn_blood(self, 1) }", "What is paid to use it, beside the costs in the traits: \"Lock this card to \u2026\", \"Burn 1 blood to \u2026\".");
        part(out, "effect", "effect { gain_pool(you, 2) }", "What the card does. For an action: what it does when it succeeds. One line for each sentence of the text.");
        part(out, "act", "act other undirected { stealth(+1) }", "Using it is an action: first its kind (bleed, hunt, political, equip, recruit, employ, other), then directed (the text has (D)) or undirected, then what the action has from the start.");
        part(out, "terms", "terms { \u2026 }", "Political action: what is chosen before the vote.");
        part(out, "passes", "passes { \u2026 }", "Political action: what happens when the referendum passes.");
        part(out, "replace", "replace until discard_phase(you)", "\"Do not replace until \u2026\": when the card is replaced in the hand.");
        part(out, "limit", "limit 1 per turn", "How often it can be used: per action, combat, round, turn, game. \"per minion\" and \"per name\" behind it say for whom that is counted.");
        part(out, "holding_limit", "holding_limit 1", "A minion can have only so many of this card.");
        part(out, "static", "static { bleed(self, +1) }", "What holds all the time while the card is in play. \"static if \u2026\" and \"static during \u2026\" say when.");
        part(out, "on", "on unlock_phase(you) { \u2026 }", "Something that happens by itself each time something else happens. In an effect: from then on, until the action or the combat is over.");
        part(out, "ability", "ability \"name\" { \u2026 }", "Something a card in play can do when its controller wants it. It needs a \"when\" or an \"act\" of its own.");
        part(out, "strike", "strike { range ranged effect { damage(opponent, 1) } }", "A strike, of a combat card, a weapon or a minion.");
        part(out, "range", "range ranged", "Of a strike: close, ranged (usable at both ranges), long or any.");
        part(out, "draft", "draft { text: \"\"\"[aus] As [cel] above.\"\"\" mode [aus] as [cel] }", "What the card can do besides, in a game with draft effects. \"as\" repeats a mode of the card for another Discipline or clan; in braces behind it stands what is different.");
        statement(out, "together", "together { \u2026 }", "What the text joins with \"and\": it happens at the same time.");
        statement(out, "if", "if this.blood == 0 { \u2026 } else { \u2026 }", "Only when something is true.");
        statement(out, "choose", "choose v: vampire where v.ready", "A choice in the middle of an effect.");
        statement(out, "for", "for each m: methuselah { burn_pool(m, 1) }", "The same for everything that fits.");
        statement(out, "each", "for each m: methuselah { burn_pool(m, 1) }", "The same for everything that fits.");
        statement(out, "let", "let n = you.pool", "Gives a value a name, to use it further down.");
        statement(out, "may", "may { draw(you) }", "\"You may \u2026\": the player says whether.");
        statement(out, "either", "either { \u2026 } or { \u2026 }", "The player takes one of them.");
        statement(out, "lasting", "lasting turn { bleed(v, +1) }", "What holds for a while: for the action, combat, round, turn, referendum or game. An \"on\" stands beside it, not in it.");
        statement(out, "grant", "grant \"name\" { \u2026 }", "Inside \"lasting\": gives something that can be done meanwhile, written like an ability.");
        statement(out, "where", "where v.ready and v.clan == Toreador", "What has to be true of something that is chosen.");
        statement(out, "not", "not this.locked", "The opposite.");
        for (Primitive p : Catalog.primitives().values()) {
            Kind kind = switch (p.kind()) {
                case EFFECT -> Kind.EFFECT;
                case MODIFIER -> Kind.MODIFIER;
                case QUERY -> Kind.QUERY;
            };
            out.add(new Word(p.name(), kind, p.name() + brackets(p.params()), p.doc() + (p.costable() ? " It can be a cost." : "") + (p.where().isEmpty() ? "" : " " + p.where()), Signature.of(p).params()));
        }
        for (Property p : Catalog.properties()) {
            out.add(new Word(p.name(), Kind.PROPERTY, p.owner().dslName() + "." + p.name() + (p.callable() ? brackets(p.params()) : ""), p.doc(), Signature.of(p).params()));
        }
        for (Timing t : Catalog.timings().values()) {
            String use = (t.usableAsWindow() ? "when" : "") + (t.kind() == Timing.Kind.WINDOW_AND_EVENT ? " or " : "") + (t.usableAsEvent() ? "on" : "");
            out.add(new Word(t.name(), Kind.TIMING, use + " " + t.name() + (t.params().isEmpty() ? "" : brackets(t.params())),
                    t.doc() + (t.bindings().isEmpty() ? "" : (t.doc().isEmpty() ? "" : " ") + "Names it gives: " + t.bindings().entrySet().stream()
                            .map(b -> b.getKey() + " (" + b.getValue().dslName() + ")").collect(Collectors.joining(", ")) + "."), Signature.of(t).params()));
        }
        Map<String, List<Type>> names = new LinkedHashMap<>();
        Catalog.constants().values().stream().sorted(Comparator.comparing(Catalog.Const::name)).forEach(c -> names.computeIfAbsent(c.name(), x -> new ArrayList<>()).add(c.type()));
        names.forEach((name, types) -> out.add(new Word(name, Kind.VALUE, name, "A name: " + types.stream().map(t -> t.dslName().replace('_', ' ')).distinct().collect(Collectors.joining(", ")) + ".")));
        for (String t : new TreeSet<>(Catalog.TAGS)) {
            out.add(new Word(t, Kind.TAG, "tags " + t, Catalog.tag(t) + " In a condition it is written #" + t + "."));
        }
        return List.copyOf(out);
    }

    private static void part(Collection<Word> to, String name, String sign, String doc) {
        to.add(new Word(name, Kind.PART, sign, doc));
    }

    private static void statement(Collection<Word> to, String name, String sign, String doc) {
        to.add(new Word(name, Kind.STATEMENT, sign, doc));
    }

    private static String brackets(List<Param> of) {
        return of.stream().map(p -> p.name() + ": " + p.type().dslName() + (p.optional() ? "?" : "")).collect(Collectors.joining(", ", "(", ")"));
    }
}
