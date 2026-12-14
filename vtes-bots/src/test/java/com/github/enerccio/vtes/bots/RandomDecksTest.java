package com.github.enerccio.vtes.bots;

import com.github.enerccio.vtes.cards.CardDatabase;
import com.github.enerccio.vtes.engine.Agent;
import com.github.enerccio.vtes.engine.Deck;
import com.github.enerccio.vtes.engine.DeckGenerator;
import com.github.enerccio.vtes.engine.Game;
import org.junit.jupiter.api.Test;

import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Random decks from a set's scripted cards ({@link DeckGenerator}), played by rule bots: a fuzzer for the engine. Every
 * game must run without an engine failure; a failing game is reported by its seed and mode, which replay it exactly
 * ({@link #game}). By hand, more games and another set: {@code -Dtest=RandomDecksTest#fuzz -Dfuzz.games=500
 * -Dfuzz.set=Jyhad -Dfuzz.seats=5}.
 */
class RandomDecksTest {

    static final CardDatabase DB = CardDatabase.load(Path.of(System.getProperty("vtes.root", "..")));
    static final DeckGenerator GENERATOR = new DeckGenerator(BotGamesTest.REGISTRY);

    /** The game of that seed: the mode by the seed's parity (odd coherent), a deck for each seat from the seed. */
    static Game game(DeckGenerator.Pool pool, long seed, int seats) {
        DeckGenerator.Mode mode = seed % 2 == 0 ? DeckGenerator.Mode.RANDOM : DeckGenerator.Mode.COHERENT;
        List<Deck> decks = new ArrayList<>();
        for (int i = 0; i < seats; i++) {
            decks.add(GENERATOR.generate(pool, mode, seed * 101 + i));
        }
        Game g = Game.start(BotGamesTest.REGISTRY, decks, seed);
        g.turnLimit(BotGamesTest.TURNS);
        Agent[] bots = new Agent[seats];
        for (int i = 0; i < seats; i++) {
            bots[i] = new RuleBot(seed * 31 + i);
        }
        g.play(s -> bots[s], 100_000);
        return g;
    }

    /** The decks are legal (Rulebook p. 3), and a coherent deck's library is cards its crypt can play. */
    @Test
    void decksAreLegal() {
        DeckGenerator.Pool pool = GENERATOR.pool(DB, "Jyhad");
        assertEquals(111, pool.crypt().size(), "every Jyhad vampire is scripted");
        for (long seed = 1; seed <= 40; seed++) {
            for (DeckGenerator.Mode mode : DeckGenerator.Mode.values()) {
                Deck d = GENERATOR.generate(pool, mode, seed);
                assertTrue(d.crypt().size() >= 12, d.name());
                assertTrue(d.library().size() >= 60 && d.library().size() <= 90, d.name() + ": " + d.library().size());
                Set<Integer> groups = new HashSet<>();
                for (int id : d.crypt()) {
                    String g = BotGamesTest.REGISTRY.find(id).orElseThrow().traits().group();
                    if (g != null && g.trim().matches("\\d+")) {
                        groups.add(Integer.parseInt(g.trim()));
                    }
                }
                assertTrue(groups.isEmpty() || groups.stream().mapToInt(i -> i).max().getAsInt()
                        - groups.stream().mapToInt(i -> i).min().getAsInt() <= 1, d.name() + " groups " + groups);
                assertEquals(d, GENERATOR.generate(pool, mode, seed), "the same seed gives the same deck");
                if (mode == DeckGenerator.Mode.COHERENT) {
                    Set<String> clans = new HashSet<>();
                    d.crypt().forEach(id -> clans.addAll(BotGamesTest.REGISTRY.find(id).orElseThrow().traits().clans()));
                    assertTrue(clans.size() <= 2, d.name() + ": " + clans);
                }
            }
        }
    }

    /** Rule bots play random Jyhad decks at four seats, every game with no engine failure. */
    @Test
    void fuzz() {
        String set = System.getProperty("fuzz.set", "Jyhad");
        int games = Integer.getInteger("fuzz.games", 24);
        int seats = Integer.getInteger("fuzz.seats", 4);
        DeckGenerator.Pool pool = GENERATOR.pool(DB, set);
        List<String> failures = new ArrayList<>();
        int over = 0;
        // -Dfuzz.from=N starts at that seed (one failing game played again alone)
        for (long seed = Long.getLong("fuzz.from", 1); seed <= games; seed++) {
            long start = System.nanoTime();
            try {
                if (Boolean.getBoolean("fuzz.verbose")) {
                    System.out.println("seed " + seed + "...");
                }
                Game g = game(pool, seed, seats);
                if (Boolean.getBoolean("fuzz.verbose")) {
                    System.out.println("seed " + seed + ": " + (System.nanoTime() - start) / 1_000_000 + " ms");
                }
                if (g.over()) {
                    over++;
                }
            } catch (RuntimeException | StackOverflowError e) {
                StringWriter w = new StringWriter();
                e.printStackTrace(new PrintWriter(w));
                String[] lines = w.toString().split("\n");
                failures.add("seed " + seed + " (" + (seed % 2 == 0 ? "random" : "coherent") + "): "
                        + String.join("\n    ", java.util.Arrays.copyOf(lines, Math.min(Integer.getInteger("fuzz.lines", 8), lines.length))));
            }
        }
        System.out.println(set + ": " + games + " games, " + over + " ended with an oust, " + failures.size() + " failed");
        assertEquals(List.of(), failures, String.join("\n", failures));
    }
}
