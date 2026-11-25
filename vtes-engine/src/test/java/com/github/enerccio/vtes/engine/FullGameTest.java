package com.github.enerccio.vtes.engine;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Whole games with the two Milestone 1 precons and random agents: they run, and a seed plus the answers replays them. */
class FullGameTest {

    static Deck deck(String file) throws IOException {
        Path root = Path.of(System.getProperty("vtes.root", "..."));
        List<Integer> crypt = new ArrayList<>();
        List<Integer> library = new ArrayList<>();
        List<Integer> into = crypt;
        for (String line : Files.readAllLines(root.resolve("data/decks").resolve(file))) {
            if (line.startsWith("[library]")) {
                into = library;
            }
            String[] f = line.split("\t");
            if (f.length >= 3 && f[0].matches("\\d+")) {
                for (int i = 0; i < Integer.parseInt(f[0]); i++) {
                    into.add(Integer.parseInt(f[1]));
                }
            }
        }
        return new Deck(file, crypt, library);
    }

    /** Picks uniformly among the options, from its own seeded random. */
    static Agent random(long seed) {
        Random r = new Random(seed);
        return (view, q) -> q.options().get(r.nextInt(q.options().size())).id();
    }

    static Game newGame(long seed) throws IOException {
        Game g = Game.start(Scenario.REGISTRY, List.of(deck("v5-toreador.txt"), deck("v5-tremere.txt")), seed);
        g.turnLimit(30);
        return g;
    }

    @Test
    void precons() throws IOException {
        for (long seed = 1; seed <= 20; seed++) {
            Game g = newGame(seed);
            Agent[] agents = {random(seed * 31), random(seed * 37)};
            g.play(s -> agents[s], 20_000);
            assertTrue(g.over() || g.turnNumber() == 30 || g.answers().size() == 20_000, "seed " + seed);
            // every card played is replaced, so the hand never grows beyond 7 (Rulebook p. 16)
            assertTrue(g.player(0).cards(Zone.HAND).size() <= 7 && g.player(1).cards(Zone.HAND).size() <= 7);

            // replay: the same seed and the same answers give the same game
            Game replay = newGame(seed);
            for (String a : g.answers()) {
                replay.next();
                replay.answer(a);
            }
            replay.next();
            assertEquals(g.log(), replay.log(), "seed " + seed);
        }
    }

    /** A copy taken mid-game and given the same answers ends exactly like the original. */
    @Test
    void copyMidGame() throws IOException {
        Game g = newGame(7);
        Agent[] agents = {random(1), random(2)};
        g.play(s -> agents[s], 300);
        Game copy = g.copy();
        Agent[] again = {random(3), random(4)};
        Agent[] same = {random(3), random(4)};
        g.play(s -> again[s], 2_000);
        copy.play(s -> same[s], 2_000);
        assertEquals(g.log(), copy.log());
        assertEquals(g.answers(), copy.answers());
    }
}
