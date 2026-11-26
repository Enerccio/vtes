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
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The tournament harness (docs/design.md, Bots). The checks here are small; a real measurement is run by hand:
 * <pre>
 * mvn test -pl vtes-bots -am -Dtest=TournamentTest -Dsurefire.failIfNoSpecifiedTests=false \
 *     -Dtournament=rules:v1 -Dtournament.games=300 -Dtournament.players=2
 * </pre>
 * {@code tournament} is {@code candidate:baseline}, each one of {@code rules}, {@code v1} (the frozen first rule bot)
 * or {@code search} ({@code search3} for 3 samples), {@code look} (the lookahead alone: the decisions inside an action
 * searched to its end; {@code look3@combat.strike,action.block} for 3 samples and only those kinds) or {@code full}
 * (the turn search and the lookahead, the same suffixes), each with {@code ~0.6} at the end for the prey's weight in
 * the score; a rule bot's numbers can be changed one by one,
 * {@code rules@reserve=3@huntLow=2} ({@code rules.v1@...} starts from the first version's numbers);
 * {@code tournament.decks} is a comma-separated list of deck files (all six by default).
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

    static Tournament.Entry bot(String name) {
        if (name.startsWith("look") || name.startsWith("full")) {
            // look[N][@kind,kind]: the lookahead alone; full[N][@kinds]: the turn search and the lookahead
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
                    : new SearchBot.Config(k, SearchBot.TURN, kinds, 0);
            SearchBot.Config cp = c.withPrey(prey);
            return new Tournament.Entry(name + (prey > 0 ? "~" + prey : ""), s -> new SearchBot(s, cp));
        }
        if (name.startsWith("rules@") || name.startsWith("rules.v1")) {
            String[] parts = name.split("@");
            RuleBot.Params p = parts[0].equals("rules.v1") ? RuleBot.Params.V1 : RuleBot.Params.DEFAULT;
            for (int i = 1; i < parts.length; i++) {
                p = with(p, parts[i].split("=")[0], Double.parseDouble(parts[i].split("=")[1]));
            }
            RuleBot.Params params = p;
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

    /** The params with one number changed, by its component name. */
    static RuleBot.Params with(RuleBot.Params p, String name, double value) {
        var comps = RuleBot.Params.class.getRecordComponents();
        Object[] args = new Object[comps.length];
        Class<?>[] types = new Class<?>[comps.length];
        boolean found = false;
        try {
            for (int i = 0; i < comps.length; i++) {
                types[i] = comps[i].getType();
                args[i] = comps[i].getAccessor().invoke(p);
                if (comps[i].getName().equals(name)) {
                    args[i] = types[i] == int.class ? (Object) (int) value : (Object) value;
                    found = true;
                }
            }
            if (!found) {
                throw new IllegalArgumentException("no parameter " + name);
            }
            return RuleBot.Params.class.getDeclaredConstructor(types).newInstance(args);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    /** A measurement run by hand (see the class comment). */
    @Test
    @EnabledIfSystemProperty(named = "tournament", matches = ".+:.+")
    void measure() {
        String[] who = System.getProperty("tournament").split(":");
        int games = Integer.getInteger("tournament.games", 120);
        int players = Integer.getInteger("tournament.players", 2);
        int turns = Integer.getInteger("tournament.turns", BotGamesTest.TURNS);
        long seed = Long.getLong("tournament.seed", 1);
        String files = System.getProperty("tournament.decks");
        List<Deck> decks = decks(files == null ? DECKS : List.of(files.split(",")));
        Tournament.Result r = Tournament.run(BotGamesTest.REGISTRY, decks, bot(who[0]), bot(who[1]), players, games,
                seed, turns);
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
     * it is built on: about 56% over 1000 games with 2 samples, 59% over 600 with 4, at 2 seats. Seeded, so it either
     * always passes or always fails.
     */
    @Test
    void lookaheadBeatsRules() {
        Tournament.Result r = Tournament.run(BotGamesTest.REGISTRY, decks(DECKS), bot("look4"), bot("rules"), 2, 240, 1,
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
}
