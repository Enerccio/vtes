package com.github.enerccio.vtes.bots;

import com.github.enerccio.vtes.engine.Deck;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The tournament harness (docs/design.md, Bots). The checks here are small; a real measurement is run by hand:
 * <pre>
 * mvn test -pl vtes-bots -am -Dtest=TournamentTest -Dsurefire.failIfNoSpecifiedTests=false \
 *     -Dtournament=rules:v1 -Dtournament.games=300 -Dtournament.players=5
 * </pre>
 * {@code tournament} is {@code candidate:baseline}, each one of {@code rules}, {@code v1} (the frozen first rule bot)
 * or {@code search} ({@code search3} for 3 samples), {@code look} (the lookahead alone: the decisions inside an action
 * searched to its end; {@code look3@combat.strike,action.block} for 3 samples and only those kinds) or {@code full}
 * (the turn search and the lookahead, the same suffixes) or {@code turn} (the turn search alone, as {@code search} but
 * with the suffixes), each with {@code ~0.6} for the prey's weight in the score
 * and {@code +edge=5+threat=-10} at the end for the evaluation's weights (by {@link Evaluation.Feature}); a rule bot's numbers can be changed one by one,
 * {@code rules@reserve=3@huntLow=2} ({@code rules.v1@...} starts from the first version's numbers, {@code rules.hand}
 * from the hand-tuned ones);
 * {@code tournament.decks} is a comma-separated list of deck files (all six by default); {@code tournament.players}
 * is 5 by default, the table that matters most (4 and 5 seats are what is played; 2 is only a quick check).
 * {@code tournament.rounds} is the time limit in rounds, 12 by default (about what a two-hour round reaches at the
 * user's table), scored as a tournament round ({@link Tournament.Scoring#TOURNAMENT}: 1/2 victory point for each
 * Methuselah still in at the limit, a win only with 2 or more victory points); {@code tournament.rounds=0} plays to
 * 30 rounds ({@code tournament.turns}) scored by the rulebook.
 * <p>
 * Deck plans (docs/design.md, Bots → Deck plans): a bot name ending in {@code /plan} ({@code rules/plan},
 * {@code look4/plan}) plays its deck to its plan in {@code data/decks/plans}; {@code tournament.deck=Arika Turbo.txt}
 * seats the candidate with that deck in every game (the others' decks still rotate), so
 * {@code -Dtournament=rules/plan:rules} against {@code -Dtournament=rules:rules} on the same seeds measures the plan.
 */
class TournamentTest {

    static final List<String> DECKS = List.of("v5-toreador.txt", "v5-tremere.txt",
            "Agaitas Takes a Learjet to the Slaughterhouse.txt", "Only Barons.txt", "Nephando events V5.txt",
            "Arika Turbo.txt");

    static final Map<String, Tournament.Entry> BOTS = Map.of(
            "rules", new Tournament.Entry("RuleBot", RuleBot::new),
            "v1", new Tournament.Entry("RuleBotV1", RuleBotV1::new),
            "search", new Tournament.Entry("SearchBot(2)", s -> new SearchBot(s, 2)));

    static List<Deck> decks(List<String> files) {
        Path dir = Path.of(System.getProperty("vtes.root", "..")).resolve("data/decks");
        List<Deck> out = new ArrayList<>();
        for (String f : files) {
            try {
                Deck.Read r = Deck.read(dir.resolve(f), BotGamesTest.REGISTRY);
                assertTrue(r.complete(), f + ": " + r.unknown());
                out.add(r.deck());
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        }
        return out;
    }

    /** An evaluation: {@code fitted} or {@code first} (else the default), then {@code +feature=weight} changes. */
    static Evaluation evaluation(String spec) {
        Evaluation eval = Evaluation.DEFAULT;
        for (String w : spec.split("\\+")) {
            if (w.isEmpty()) {
                continue;
            }
            if (w.equals("fitted") || w.equals("first")) { // a named evaluation to start from
                eval = w.equals("fitted") ? Evaluation.FITTED : Evaluation.FIRST;
                continue;
            }
            eval = eval.with(Evaluation.Feature.valueOf(w.split("=")[0].toUpperCase(java.util.Locale.ROOT)),
                    Double.parseDouble(w.split("=")[1]));
        }
        return eval;
    }

    /** A search bot's name (look, full, turn; see the class comment) and its configuration. */
    record Search(String label, SearchBot.Config config) {
    }

    static boolean isSearch(String name) {
        return name.startsWith("look") || name.startsWith("full") || name.startsWith("turn");
    }

    static Search search(String name) {
        // look[N][@kind,kind]: the lookahead alone; full[N][@kinds]: the turn search and the lookahead;
        // turn[N][@kinds]: the turn search, of those kinds only
        // +feature=weight (repeatable): the evaluation's weights changed from the default
        Evaluation e = Evaluation.DEFAULT;
        int plus = name.indexOf('+');
        if (plus >= 0) {
            e = evaluation(name.substring(plus + 1));
            name = name.substring(0, plus);
        }
        double prey = 0;
        int p = name.indexOf("~");
        if (p >= 0) { // ~0.6: the prey's weight in the score
            prey = Double.parseDouble(name.substring(p + 1));
            name = name.substring(0, p);
        }
        String[] parts = name.split("@", 2);
        String head = parts[0];
        int k = head.length() > 4 ? Integer.parseInt(head.substring(4)) : 2;
        java.util.Set<String> kinds = parts.length > 1 ? java.util.Set.of(parts[1].split(",")) : SearchBot.ACTION;
        SearchBot.Config c = head.startsWith("look") ? SearchBot.Config.lookahead(k, kinds)
                : head.startsWith("turn") ? (parts.length > 1
                ? new SearchBot.Config(k, kinds, java.util.Set.of(), 0) : SearchBot.Config.turnOnly(k))
                : new SearchBot.Config(k, SearchBot.TURN, kinds, 0);
        return new Search(name + (prey > 0 ? "~" + prey : "") + (e.equals(Evaluation.DEFAULT) ? "" : " " + e),
                c.withPrey(prey).with(e));
    }

    /** The deck plans of data/decks/plans, for every deck of data/decks that has one. */
    static DeckPlan.Library plans() {
        try {
            Path dir = Path.of(System.getProperty("vtes.root", "..")).resolve("data/decks");
            List<String> all = java.nio.file.Files.readAllLines(dir.resolve("index.txt")).stream()
                    .map(String::strip).filter(l -> !l.isEmpty()).toList();
            return DeckPlan.Library.load(dir.resolve("plans"), BotGamesTest.REGISTRY, decks(all));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    static Tournament.Entry bot(String name) {
        if (name.contains("~")) { // a rule bot with tactics turned off: rules~hold, rules/plan~archon~bounce
            String[] parts = name.split("~");
            java.util.EnumSet<RuleBot.Tactic> on = java.util.EnumSet.allOf(RuleBot.Tactic.class);
            for (int i = 1; i < parts.length; i++) {
                on.remove(RuleBot.Tactic.valueOf(parts[i].toUpperCase(java.util.Locale.ROOT)));
            }
            Tournament.Entry inner = bot(parts[0]);
            return new Tournament.Entry(inner.name() + "~" + String.join("~", java.util.Arrays.copyOfRange(parts, 1, parts.length)),
                    seed -> inner.make().apply(seed) instanceof RuleBot r ? r.tactics(on) : inner.make().apply(seed));
        }
        if (name.endsWith("/plan")) { // the same bot, playing its deck to its plan
            String inner = name.substring(0, name.length() - "/plan".length());
            DeckPlan.Library plans = plans();
            if (isSearch(inner)) {
                Search s = search(inner);
                SearchBot.Config c = s.config().with(plans);
                return new Tournament.Entry(s.label() + "/plan", seed -> new SearchBot(seed, c));
            }
            RuleBot.Params params = params(inner);
            return new Tournament.Entry("RuleBot" + params + "/plan", s -> new RuleBot(s, params, plans));
        }
        if (isSearch(name)) {
            Search s = search(name);
            return new Tournament.Entry(s.label(), seed -> new SearchBot(seed, s.config()));
        }
        if (name.startsWith("rules@") || name.startsWith("rules.v1") || name.startsWith("rules.hand")) {
            RuleBot.Params params = params(name);
            return new Tournament.Entry("RuleBot" + params, s -> new RuleBot(s, params));
        }
        if (name.startsWith("search") && name.length() > "search".length()) {
            int k = Integer.parseInt(name.substring("search".length()));
            return new Tournament.Entry("SearchBot(" + k + ")", s -> new SearchBot(s, k));
        }
        Tournament.Entry e = BOTS.get(name);
        if (e == null) {
            throw new IllegalArgumentException("no bot " + name + "; one of " + BOTS.keySet());
        }
        return e;
    }

    /** A rule bot's numbers: {@code rules}, {@code rules.v1} or {@code rules.hand}, then {@code @name=value} changes. */
    static RuleBot.Params params(String name) {
        String[] parts = name.split("@");
        RuleBot.Params p = switch (parts[0]) {
            case "rules.v1" -> RuleBot.Params.V1;
            case "rules.hand" -> RuleBot.Params.HAND;
            case "rules" -> RuleBot.Params.DEFAULT;
            default -> throw new IllegalArgumentException("no rule bot " + parts[0]);
        };
        for (int i = 1; i < parts.length; i++) {
            p = with(p, parts[i].split("=")[0], Double.parseDouble(parts[i].split("=")[1]));
        }
        return p;
    }

    /** The params with one number changed, by its component name. */
    static RuleBot.Params with(RuleBot.Params p, String name, double value) {
        return RuleBot.Params.with(p, name, value);
    }

    /** A measurement run by hand (see the class comment). */
    @Test
    @EnabledIfSystemProperty(named = "tournament", matches = ".+:.+")
    void measure() {
        String[] who = System.getProperty("tournament").split(":");
        int games = Integer.getInteger("tournament.games", 120);
        int players = Integer.getInteger("tournament.players", 5);
        int rounds = Integer.getInteger("tournament.rounds", TuneTest.ROUNDS);
        int turns = rounds > 0 ? rounds * players : Integer.getInteger("tournament.turns", 30 * players);
        long seed = Long.getLong("tournament.seed", 1);
        String files = System.getProperty("tournament.decks");
        List<Deck> decks = decks(files == null ? DECKS : List.of(files.split(",")));
        String add = System.getProperty("tournament.add"); // card id x copies, added to every rotating deck: 100085x4
        if (add != null) {
            int id = Integer.parseInt(add.split("x")[0]);
            int copies = Integer.parseInt(add.split("x")[1]);
            decks = decks.stream().map(d -> {
                List<Integer> library = new ArrayList<>(d.library());
                library.addAll(java.util.Collections.nCopies(copies, id));
                return new Deck(d.name(), d.crypt(), library);
            }).toList();
        }
        String fixed = System.getProperty("tournament.deck");
        Tournament.Result r = Tournament.run(BotGamesTest.REGISTRY, decks, bot(who[0]), bot(who[1]), players, games,
                seed, turns, rounds > 0 ? Tournament.Scoring.TOURNAMENT : Tournament.Scoring.RULEBOOK,
                fixed == null ? null : decks(List.of(fixed)).getFirst());
        System.out.println(r);
        assertTrue(r.errors().isEmpty(), "games failed in the engine:\n" + r);
    }

    /**
     * The tuned rule bot beats the first one (RuleBot.Params.DEFAULT: about 60% over 1000 games at 2 seats). The
     * games are seeded, so this either always passes or always fails; it guards against a change that loses the gain.
     * No game may fail in the engine (the harness found Restricted Vitae offered with no target that way).
     */
    @Test
    void rulesBeatTheFirstRules() {
        Tournament.Result r = Tournament.run(BotGamesTest.REGISTRY, decks(DECKS), bot("rules"), bot("v1"), 2, 300, 1,
                BotGamesTest.TURNS);
        System.out.println(r);
        assertTrue(r.errors().isEmpty(), r.toString());
        assertTrue(r.winRate() > 0.53, r.toString());
    }

    /**
     * The lookahead (the decisions inside an action searched to its end, the rest the rule bot's) beats the rule bot
     * it is built on: about 56% over 1000 games with 2 samples, 59% over 600 with 4, at 2 seats (55.9% with the vote
     * tactics, 2026-11-28). Seeded, so it either always passes or always fails; 1000 games, since 240 put a 56% edge
     * at 52.9% once the rule bot voted by terms.
     */
    @Test
    void lookaheadBeatsRules() {
        Tournament.Result r = Tournament.run(BotGamesTest.REGISTRY, decks(DECKS), bot("look4"), bot("rules"), 2, 1000, 1,
                BotGamesTest.TURNS);
        System.out.println(r);
        assertTrue(r.errors().isEmpty(), r.toString());
        assertTrue(r.winRate() > 0.53, r.toString());
    }

    /** The same arguments give the same tournament, though its games run in parallel. */
    @Test
    void deterministic() {
        List<Deck> decks = decks(DECKS.subList(0, 2));
        Tournament.Result a = Tournament.run(BotGamesTest.REGISTRY, decks, bot("rules"), bot("v1"), 2, 8, 3, 80);
        Tournament.Result b = Tournament.run(BotGamesTest.REGISTRY, decks, bot("rules"), bot("v1"), 2, 8, 3, 80);
        assertEquals(List.of(a.wins(), a.ties(), a.losses(), a.meanVp(), a.meanTurns()),
                List.of(b.wins(), b.ties(), b.losses(), b.meanVp(), b.meanTurns()));
        assertEquals(8, a.wins() + a.ties() + a.losses());
    }

    /** Four seats: every game ends, and the victory points add up (1 an oust, 1 more for the last one left). */
    @Test
    void fourPlayers() {
        Tournament.Result r = Tournament.run(BotGamesTest.REGISTRY, decks(DECKS.subList(0, 2)), bot("rules"),
                bot("rules"), 4, 4, 7, 120);
        System.out.println(r);
        assertEquals(0, r.stuck(), r.toString());
        assertTrue(r.errors().isEmpty(), r.toString());
    }

    /** The two decks with The unnamed (unique) are never seated together, the candidate's fixed deck first. */
    @Test
    void uniqueVampiresApart() {
        List<Deck> decks = decks(List.of("unnamed.txt", "Unnamed with snakes.txt", "v5-toreador.txt", "v5-tremere.txt"));
        assertTrue(Tournament.shareUnique(BotGamesTest.REGISTRY, decks.get(0), decks.get(1)));
        assertFalse(Tournament.shareUnique(BotGamesTest.REGISTRY, decks.get(0), decks.get(2)));
        List<Deck> table = new ArrayList<>(List.of(decks.get(2), decks.get(0), decks.get(1)));
        Tournament.apart(BotGamesTest.REGISTRY, table, decks, 2, true);
        assertEquals(decks.get(1), table.get(2), "the fixed deck stays");
        assertEquals(decks.get(3), table.get(1), "the clashing deck gets the next one that shares nothing");
        assertEquals(decks.get(2), table.get(0));
    }
}
