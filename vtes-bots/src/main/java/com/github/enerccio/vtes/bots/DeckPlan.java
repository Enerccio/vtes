package com.github.enerccio.vtes.bots;

import com.github.enerccio.vtes.engine.CardRegistry;
import com.github.enerccio.vtes.engine.Deck;
import com.github.enerccio.vtes.engine.PlayerView;
import org.yaml.snakeyaml.LoaderOptions;
import org.yaml.snakeyaml.Yaml;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * A deck plan (docs/design.md, Bots → Deck plans): how a deck is meant to be played, written once (by a person or an
 * LLM, from the deck list) and read by {@link RuleBot}, so a game is played to it with no LLM call. A plan names only
 * cards and vampires its deck has; {@link #parse} checks that against the deck and the card registry, and every other
 * part of the file, and reports every mistake at once.
 * <p>
 * The parts: {@code groups} (names for sets of cards: the three Praxis Seizures), {@code vampires} (roles),
 * {@code priorities} (the rule bot's numbers by phase, {@link RuleBot.Params}), {@code cards} (the score for playing a
 * card), {@code reserve} (copies held in hand for a combo: not played outside one of its steps, never discarded),
 * {@code targeting}, {@code combos}: ordered steps, each a card played by the combo's vampire when its conditions
 * hold, and {@code search}: the library cards (or groups) a tutor fetches (Mistress Fanchon), first first, skipping one
 * already in hand.
 */
public record DeckPlan(String deck, String notes, Map<String, Set<Integer>> groups, Map<Integer, Set<Role>> roles,
                       Map<String, Double> priorities, Map<Integer, Double> cards, Map<Set<Integer>, Integer> reserve,
                       Targeting targeting, List<Combo> combos, Style style, List<Set<Integer>> search) {

    /** How the deck plays its combats. */
    public enum Style {
        /** The rule bot's own way. */
        DEFAULT,
        /**
         * A bruise deck (the user's advice, 2026-11-28): keep the table until it is down to three, then beat predator and
         * prey. It blocks every action it may, wins its combats with its combat cards (cycling them is fine) but doesn't
         * press on, nor take rush actions (Abuse of Power), while four or more Methuselahs remain: a beaten prey turtles,
         * transferring pool back, and a beaten predator gives up the game to its own predator. With three or fewer it
         * presses on and rushes.
         */
        BRUISE
    }

    /** What a vampire is for. */
    public enum Role {
        /** A combo piece: never blocks, gets transfers first. */
        COMBO,
        /** Takes the actions: its actions come first, it gets transfers before the rest. */
        ACTS,
        /** Stays unlocked to block: its actions come last, its blocks first. */
        BLOCKER,
        /** Is there for its ability: takes no action but hunting and leaving torpor, never blocks. */
        SUPPORT
    }

    /** Whom the plan's cards aim at when they choose a Methuselah. */
    public enum Targeting {
        /** The prey (the rule bot's default). */
        PREY,
        /** The opponent with the least pool. */
        WEAKEST,
        /** The opponent with the most pool. */
        STRONGEST
    }

    /**
     * A combo: its steps, played by {@code by} (a vampire's card ids, or every vampire with a role) when the combo's
     * conditions and the step's hold.
     */
    public record Combo(String name, Set<Integer> byCards, Role byRole, List<Condition> when, List<Step> steps) {
    }

    /**
     * One step: play one of {@code cards}, when its conditions hold for the acting vampire; a cost of X is chosen by
     * {@code x} (null: any), the Discipline level by {@code mode} (null: superior first).
     */
    public record Step(Set<Integer> cards, List<Condition> when, X x, Mode mode) {
    }

    /** Which level of a card with Discipline modes a step plays. */
    public enum Mode { INFERIOR, SUPERIOR }

    /** X for a card with a cost of X: a number, or the vampire's blood less a number ("blood-2": leave 2 blood). */
    public record X(boolean fromBlood, int n) {
        public int of(int blood) {
            return fromBlood ? blood - n : n;
        }
    }

    /** A condition on a vampire and its Methuselah's view. */
    public record Condition(String text, Kind kind, boolean negated, Set<Integer> cards, String op, int n) {

        public enum Kind { HAS, HAND, LOCKED, ACTING, BLOOD, POOL, PREY_POOL, CAPACITY }

        public boolean test(PlayerView v, int vampire) {
            return negated != holds(v, vampire);
        }

        private boolean holds(PlayerView v, int vampire) {
            return switch (kind) {
                case HAS -> v.card(vampire).attached().stream().anyMatch(c -> cards.contains(v.card(c).cardId()));
                case HAND -> v.hand().stream().anyMatch(c -> cards.contains(v.card(c).cardId()));
                case LOCKED -> v.card(vampire).locked();
                case ACTING -> v.action() != null && v.action().acting() == vampire;
                case BLOOD -> compare(v.card(vampire).counters());
                case POOL -> compare(v.pool(v.seat()));
                case PREY_POOL -> compare(v.pool(v.prey(v.seat())));
                case CAPACITY -> {
                    Integer c = v.program(vampire).traits().capacity();
                    yield compare(c == null ? 0 : c);
                }
            };
        }

        private boolean compare(int value) {
            return switch (op) {
                case ">=" -> value >= n;
                case "<=" -> value <= n;
                case ">" -> value > n;
                case "<" -> value < n;
                default -> value == n;
            };
        }

        @Override
        public String toString() {
            return text;
        }
    }

    /** The phases the rule bot's numbers are grouped by in a plan, each with the {@link RuleBot.Params} it may set. */
    static final Map<String, List<String>> PHASES = Map.of(
            "influence", List.of("reserve", "maxMinions", "cryptMargin"),
            "minion", List.of("huntLow", "bleed", "actionCard", "equip", "political", "diablerise"),
            "master", List.of("master"),
            "discard", List.of("discardDead"),
            "responses", List.of("blockBleed", "blockPolitical", "blockTorpor", "modifier"));

    private static final Set<String> KEYS = Set.of("deck", "notes", "groups", "vampires", "priorities", "cards",
            "reserve", "targeting", "combos", "style", "search");
    private static final Pattern COMPARE = Pattern.compile("(blood|pool|prey_pool|capacity)\\s*(>=|<=|=|>|<)\\s*(\\d+)");
    private static final Pattern X_BLOOD = Pattern.compile("blood\\s*-\\s*(\\d+)");

    /** The roles of a vampire, none if it has none. */
    public Set<Role> rolesOf(int cardId) {
        return roles.getOrDefault(cardId, Set.of());
    }

    /** The plan's numbers applied over {@code base}. */
    public RuleBot.Params params(RuleBot.Params base) {
        RuleBot.Params p = base;
        for (Map.Entry<String, Double> e : priorities.entrySet()) {
            p = RuleBot.Params.with(p, e.getKey(), e.getValue());
        }
        return p;
    }

    /** Reads a plan file and checks it against its deck. */
    public static DeckPlan read(Path file, CardRegistry registry, Deck deck) throws IOException {
        return parse(Files.readString(file), file.getFileName().toString(), registry, deck);
    }

    /**
     * Parses a plan and checks it: every name must be a card of {@code deck} (or a group of them), every vampire a crypt
     * card of it, every number a rule bot's number of its phase.
     *
     * @throws IllegalArgumentException listing every mistake found
     */
    public static DeckPlan parse(String text, String source, CardRegistry registry, Deck deck) {
        return new Reader(source, registry, deck).read(yaml(text, source));
    }

    /**
     * Parses a plan for a deck that has changed since, or has another name now: its cards may be of any of the versions, and
     * the name it gives is not compared.
     *
     * @throws IllegalArgumentException as {@link #parse}
     */
    public static DeckPlan parse(String text, String source, CardRegistry registry, List<Deck> versions) {
        List<Integer> crypt = new ArrayList<>();
        List<Integer> library = new ArrayList<>();
        versions.forEach(d -> {
            crypt.addAll(d.crypt());
            library.addAll(d.library());
        });
        return new Reader(source, registry, new Deck(null, crypt, library)).read(yaml(text, source));
    }

    private static Object yaml(String text, String source) {
        try {
            return new Yaml(new LoaderOptions()).load(text);
        } catch (RuntimeException e) {
            throw new IllegalArgumentException(source + ": not YAML: " + e.getMessage(), e);
        }
    }

    /** Reads one plan, collecting its mistakes. */
    private static final class Reader {
        final String source;
        final Deck deck;
        final List<String> errors = new ArrayList<>();
        /** The deck's cards by name: library and crypt. */
        final Map<String, Set<Integer>> library = new HashMap<>();
        final Map<String, Set<Integer>> crypt = new HashMap<>();
        final Map<String, Set<Integer>> groups = new LinkedHashMap<>();

        Reader(String source, CardRegistry registry, Deck deck) {
            this.source = source;
            this.deck = deck;
            for (int id : deck.library()) {
                library.computeIfAbsent(registry.get(id).name(), k -> new LinkedHashSet<>()).add(id);
            }
            for (int id : deck.crypt()) {
                crypt.computeIfAbsent(registry.get(id).name(), k -> new LinkedHashSet<>()).add(id);
            }
        }

        DeckPlan read(Object root) {
            if (!(root instanceof Map<?, ?> top)) {
                throw new IllegalArgumentException(source + ": a plan is a map of its parts");
            }
            for (Object k : top.keySet()) {
                if (!KEYS.contains(String.valueOf(k))) {
                    errors.add("unknown part '" + k + "' (one of " + KEYS + ")");
                }
            }
            String name = string(top.get("deck"), "deck");
            String deckName = deck.name() == null ? name : deck.name().endsWith(".txt") ? deck.name().substring(0, deck.name().length() - 4) : deck.name();
            if (name != null && !name.equals(deckName)) {
                errors.add("the plan is for deck '" + name + "', not '" + deckName + "'");
            }
            String notes = top.get("notes") == null ? "" : String.valueOf(top.get("notes")).strip();
            for (Map.Entry<String, Object> e : map(top.get("groups"), "groups").entrySet()) {
                Set<Integer> ids = new LinkedHashSet<>();
                for (Object member : list(e.getValue(), "group " + e.getKey())) {
                    ids.addAll(card(String.valueOf(member), "group " + e.getKey(), true));
                }
                if (library.containsKey(e.getKey()) || crypt.containsKey(e.getKey())) {
                    errors.add("group '" + e.getKey() + "' has a card's name");
                }
                groups.put(e.getKey(), Set.copyOf(ids));
            }
            Map<Integer, Set<Role>> roles = new HashMap<>();
            for (Map.Entry<String, Object> e : map(top.get("vampires"), "vampires").entrySet()) {
                Set<Integer> ids = crypt.get(e.getKey());
                if (ids == null) {
                    errors.add("vampires: '" + e.getKey() + "' is not a vampire of the deck");
                    continue;
                }
                Set<Role> rs = new LinkedHashSet<>();
                for (Object r : list(e.getValue(), "vampire " + e.getKey())) {
                    Role role = role(String.valueOf(r), "vampire " + e.getKey());
                    if (role != null) {
                        rs.add(role);
                    }
                }
                for (int id : ids) {
                    roles.put(id, Set.copyOf(rs));
                }
            }
            Map<String, Double> priorities = new LinkedHashMap<>();
            for (Map.Entry<String, Object> phase : map(top.get("priorities"), "priorities").entrySet()) {
                List<String> allowed = PHASES.get(phase.getKey());
                if (allowed == null) {
                    errors.add("priorities: no phase '" + phase.getKey() + "' (one of " + PHASES.keySet() + ")");
                    continue;
                }
                for (Map.Entry<String, Object> n : map(phase.getValue(), "priorities " + phase.getKey()).entrySet()) {
                    if (!allowed.contains(n.getKey())) {
                        errors.add("priorities " + phase.getKey() + ": no number '" + n.getKey() + "' (one of " + allowed + ")");
                    } else if (!(n.getValue() instanceof Number num)) {
                        errors.add("priorities " + phase.getKey() + " " + n.getKey() + ": not a number");
                    } else {
                        priorities.put(n.getKey(), num.doubleValue());
                    }
                }
            }
            Map<Integer, Double> cards = new HashMap<>();
            for (Map.Entry<String, Object> e : map(top.get("cards"), "cards").entrySet()) {
                if (!(e.getValue() instanceof Number num)) {
                    errors.add("cards " + e.getKey() + ": not a number");
                    continue;
                }
                for (int id : card(e.getKey(), "cards", true)) {
                    cards.put(id, num.doubleValue());
                }
            }
            Map<Set<Integer>, Integer> reserve = new LinkedHashMap<>();
            for (Map.Entry<String, Object> e : map(top.get("reserve"), "reserve").entrySet()) {
                if (!(e.getValue() instanceof Integer n) || n < 1) {
                    errors.add("reserve " + e.getKey() + ": not a count of 1 or more");
                    continue;
                }
                Set<Integer> ids = card(e.getKey(), "reserve", true);
                if (!ids.isEmpty()) {
                    reserve.put(ids, n);
                }
            }
            Targeting targeting = Targeting.PREY;
            Map<String, Object> t = map(top.get("targeting"), "targeting");
            for (Map.Entry<String, Object> e : t.entrySet()) {
                if (!e.getKey().equals("methuselah")) {
                    errors.add("targeting: no '" + e.getKey() + "' (only methuselah)");
                    continue;
                }
                try {
                    targeting = Targeting.valueOf(String.valueOf(e.getValue()).toUpperCase(Locale.ROOT));
                } catch (IllegalArgumentException x) {
                    errors.add("targeting methuselah: '" + e.getValue() + "' is not prey, weakest or strongest");
                }
            }
            Style style = Style.DEFAULT;
            if (top.get("style") != null) {
                try {
                    style = Style.valueOf(String.valueOf(top.get("style")).toUpperCase(Locale.ROOT));
                } catch (IllegalArgumentException x) {
                    errors.add("style: '" + top.get("style") + "' is not default or bruise");
                }
            }
            List<Set<Integer>> search = new ArrayList<>();
            for (Object c : list(top.get("search"), "search")) {
                Set<Integer> ids = card(String.valueOf(c), "search", true);
                if (!ids.isEmpty()) {
                    search.add(ids);
                }
            }
            List<Combo> combos = new ArrayList<>();
            int i = 0;
            for (Object c : list(top.get("combos"), "combos")) {
                Combo combo = combo(c, i++);
                if (combo != null) {
                    combos.add(combo);
                }
            }
            if (!errors.isEmpty()) {
                throw new IllegalArgumentException(source + ":\n  " + String.join("\n  ", errors));
            }
            return new DeckPlan(name, notes, Map.copyOf(groups), Map.copyOf(roles), Map.copyOf(priorities),
                    Map.copyOf(cards), reserve, targeting, List.copyOf(combos), style, List.copyOf(search));
        }

        Combo combo(Object o, int index) {
            String where = "combo " + (index + 1);
            if (!(o instanceof Map<?, ?> m)) {
                errors.add(where + ": a combo is a map (name, by, when, steps)");
                return null;
            }
            for (Object k : m.keySet()) {
                if (!Set.of("name", "by", "when", "steps").contains(String.valueOf(k))) {
                    errors.add(where + ": unknown part '" + k + "'");
                }
            }
            String name = m.get("name") == null ? where : String.valueOf(m.get("name"));
            where = "combo '" + name + "'";
            String by = string(m.get("by"), where + " by");
            Set<Integer> byCards = Set.of();
            Role byRole = null;
            if (by != null) {
                if (crypt.containsKey(by)) {
                    byCards = Set.copyOf(crypt.get(by));
                } else {
                    byRole = role(by, where + " by");
                }
            }
            List<Condition> when = conditions(m.get("when"), where);
            List<Step> steps = new ArrayList<>();
            int i = 0;
            for (Object s : list(m.get("steps"), where + " steps")) {
                i++;
                String sw = where + " step " + i;
                if (!(s instanceof Map<?, ?> sm)) {
                    errors.add(sw + ": a step is a map (card, when, x, mode)");
                    continue;
                }
                for (Object k : sm.keySet()) {
                    if (!Set.of("card", "when", "x", "mode").contains(String.valueOf(k))) {
                        errors.add(sw + ": unknown part '" + k + "'");
                    }
                }
                String card = string(sm.get("card"), sw + " card");
                Set<Integer> cards = card == null ? Set.of() : card(card, sw, true);
                X x = null;
                if (sm.get("x") instanceof Integer n) {
                    x = new X(false, n);
                } else if (sm.get("x") != null) {
                    Matcher xm = X_BLOOD.matcher(String.valueOf(sm.get("x")).strip());
                    if (xm.matches()) {
                        x = new X(true, Integer.parseInt(xm.group(1)));
                    } else {
                        errors.add(sw + ": x is a number or blood-N, not '" + sm.get("x") + "'");
                    }
                }
                Mode mode = null;
                if (sm.get("mode") != null) {
                    try {
                        mode = Mode.valueOf(String.valueOf(sm.get("mode")).toUpperCase(Locale.ROOT));
                    } catch (IllegalArgumentException e) {
                        errors.add(sw + ": mode is inferior or superior, not '" + sm.get("mode") + "'");
                    }
                }
                steps.add(new Step(Set.copyOf(cards), conditions(sm.get("when"), sw), x, mode));
            }
            if (steps.isEmpty()) {
                errors.add(where + ": no steps");
            }
            return new Combo(name, byCards, byRole, when, List.copyOf(steps));
        }

        List<Condition> conditions(Object o, String where) {
            List<Condition> out = new ArrayList<>();
            for (Object c : list(o, where + " when")) {
                Condition x = condition(String.valueOf(c).strip(), where);
                if (x != null) {
                    out.add(x);
                }
            }
            return List.copyOf(out);
        }

        Condition condition(String text, String where) {
            boolean not = text.startsWith("not ");
            String body = not ? text.substring(4).strip() : text;
            if (body.equals("acting")) {
                return new Condition(text, Condition.Kind.ACTING, not, Set.of(), "", 0);
            }
            if (body.equals("locked") || body.equals("unlocked")) {
                return new Condition(text, Condition.Kind.LOCKED, not != body.equals("unlocked"), Set.of(), "", 0);
            }
            for (String verb : List.of("has ", "hand ")) {
                if (body.startsWith(verb)) {
                    Set<Integer> ids = card(body.substring(verb.length()).strip(), where, false);
                    return new Condition(text, verb.equals("has ") ? Condition.Kind.HAS : Condition.Kind.HAND, not,
                            Set.copyOf(ids), "", 0);
                }
            }
            Matcher m = COMPARE.matcher(body);
            if (m.matches()) {
                Condition.Kind k = Condition.Kind.valueOf(m.group(1).toUpperCase(Locale.ROOT));
                return new Condition(text, k, not, Set.of(), m.group(2), Integer.parseInt(m.group(3)));
            }
            errors.add(where + ": no condition '" + text + "' (has X, hand X, locked, unlocked, acting, blood/pool/prey_pool/"
                    + "capacity with >=, <=, =, >, <, each may start with 'not')");
            return null;
        }

        /** A library card of the deck or a group of them; with {@code libraryOnly} false, a crypt card too. */
        Set<Integer> card(String name, String where, boolean libraryOnly) {
            if (groups.containsKey(name)) {
                return groups.get(name);
            }
            if (library.containsKey(name)) {
                return library.get(name);
            }
            if (!libraryOnly && crypt.containsKey(name)) {
                return crypt.get(name);
            }
            errors.add(where + ": '" + name + "' is not a " + (libraryOnly ? "library card" : "card") + " of the deck"
                    + " or a group");
            return Set.of();
        }

        Role role(String r, String where) {
            try {
                return Role.valueOf(r.toUpperCase(Locale.ROOT));
            } catch (IllegalArgumentException e) {
                errors.add(where + ": '" + r + "' is neither a vampire of the deck nor a role (combo, acts, blocker, support)");
                return null;
            }
        }

        String string(Object o, String where) {
            if (o == null) {
                errors.add(where + ": missing");
                return null;
            }
            if (o instanceof Map || o instanceof List) {
                errors.add(where + ": not a name");
                return null;
            }
            return String.valueOf(o).strip();
        }

        @SuppressWarnings("unchecked")
        Map<String, Object> map(Object o, String where) {
            if (o == null) {
                return Map.of();
            }
            if (!(o instanceof Map<?, ?> m)) {
                errors.add(where + ": not a map");
                return Map.of();
            }
            Map<String, Object> out = new LinkedHashMap<>();
            m.forEach((k, v) -> out.put(String.valueOf(k), v));
            return out;
        }

        List<?> list(Object o, String where) {
            if (o == null) {
                return List.of();
            }
            if (o instanceof List<?> l) {
                return l;
            }
            if (o instanceof Map) {
                errors.add(where + ": not a list");
                return List.of();
            }
            return List.of(o);
        }
    }

    // ---- reading the view for the bot -----------------------------------------------------------------------------

    /** The copies of any of {@code cards} in the hand. */
    static int inHand(PlayerView v, Set<Integer> cards) {
        int n = 0;
        for (int c : v.hand()) {
            if (cards.contains(v.card(c).cardId())) {
                n++;
            }
        }
        return n;
    }

    /** Whether the combo is played by this vampire. */
    boolean by(Combo c, int cardId) {
        return c.byRole() == null ? c.byCards().contains(cardId) : rolesOf(cardId).contains(c.byRole());
    }

    /** The reserve that holds this card, or null. */
    Map.Entry<Set<Integer>, Integer> reserveOf(int cardId) {
        for (Map.Entry<Set<Integer>, Integer> e : reserve.entrySet()) {
            if (e.getKey().contains(cardId)) {
                return e;
            }
        }
        return null;
    }

    /** Whether all conditions hold for the vampire. */
    static boolean all(List<Condition> cs, PlayerView v, int vampire) {
        for (Condition c : cs) {
            if (!c.test(v, vampire)) {
                return false;
            }
        }
        return true;
    }

    /** The plans for a set of decks, by deck name (the file name without ".txt"). */
    public record Library(Map<String, DeckPlan> plans) {

        public static final Library NONE = new Library(Map.of());

        /** The plan for a deck named so (with or without ".txt"), or null. */
        public DeckPlan forDeck(String name) {
            return plans.get(name.endsWith(".txt") ? name.substring(0, name.length() - 4) : name);
        }

        /**
         * Reads {@code <dir>/<deck>.yaml} for each deck that has one, checking it against the deck.
         *
         * @throws IllegalArgumentException if a plan has mistakes
         */
        public static Library load(Path dir, CardRegistry registry, List<Deck> decks) throws IOException {
            Map<String, DeckPlan> out = new HashMap<>();
            for (Deck d : decks) {
                String name = d.name().endsWith(".txt") ? d.name().substring(0, d.name().length() - 4) : d.name();
                Path f = dir.resolve(name + ".yaml");
                if (Files.exists(f)) {
                    out.put(name, read(f, registry, d));
                }
            }
            return new Library(Map.copyOf(out));
        }
    }
}
