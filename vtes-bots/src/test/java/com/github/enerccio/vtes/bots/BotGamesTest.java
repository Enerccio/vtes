package com.github.enerccio.vtes.bots;

import com.github.enerccio.vtes.dsl.CardScripts;
import com.github.enerccio.vtes.engine.Agent;
import com.github.enerccio.vtes.engine.CardRegistry;
import com.github.enerccio.vtes.engine.Deck;
import com.github.enerccio.vtes.engine.Game;
import com.github.enerccio.vtes.engine.PlayerState;
import com.github.enerccio.vtes.scripts.CardScriptSources;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Milestone 1's goal (docs/design.md): full games between scripted bots with the two V5 precons run to the end. Each
 * game is deterministic: the same seed gives the same game.
 */
class BotGamesTest {

    static final CardRegistry REGISTRY = load();
    static final int TURNS = 80;

    private static CardRegistry load() {
        CardScripts.Result r = CardScripts.compileCardFiles(CardScriptSources.load(), null);
        if (!r.ok()) {
            throw new IllegalStateException("the card scripts do not compile: " + r.errors());
        }
        return new CardRegistry(r.scripts());
    }

    static Deck deck(String file) throws IOException {
        return Deck.read(Path.of(System.getProperty("vtes.root", "..")).resolve("data/decks").resolve(file));
    }

    /** A game with the two precons, Toreador first unless {@code swap}, played by rule bots to the end. */
    static Game play(long seed, boolean swap) throws IOException {
        List<Deck> decks = new ArrayList<>(List.of(deck("v5-toreador.txt"), deck("v5-tremere.txt")));
        if (swap) {
            decks = decks.reversed();
        }
        Game g = Game.start(REGISTRY, decks, seed);
        g.turnLimit(TURNS);
        Agent[] bots = {new RuleBot(seed * 31), new RuleBot(seed * 37)};
        g.play(s -> bots[s], 100_000);
        return g;
    }

    @Test
    void gamesRunToTheEnd() throws IOException {
        int finished = 0;
        int[] wins = new int[2];
        StringBuilder report = new StringBuilder();
        for (long seed = 1; seed <= 20; seed++) {
            Game g = play(seed, seed % 2 == 0);
            if (g.over()) {
                finished++;
                for (PlayerState p : g.players()) {
                    if (!p.ousted()) {
                        wins[p.name().contains("toreador") ? 0 : 1]++;
                    }
                }
            }
            report.append("seed ").append(seed).append(": turn ").append(g.turnNumber())
                    .append(g.over() ? " over" : " not over").append(", pools ")
                    .append(g.players().stream().map(p -> p.name() + " " + p.pool()).toList()).append('\n');
        }
        System.out.println(report + "Toreador wins " + wins[0] + ", Tremere wins " + wins[1]);
        assertEquals(20, finished, "every game ends with an oust before turn " + TURNS + ":\n" + report);
    }

    /**
     * The search bot against the rule bot, each deck and seat in turn: it should win more often than it loses. Games
     * that don't finish count for neither.
     */
    @Test
    void searchBeatsRules() throws IOException {
        int won = 0;
        int lost = 0;
        StringBuilder report = new StringBuilder();
        for (long seed = 1; seed <= GAMES; seed++) {
            boolean swap = seed % 2 == 0; // the decks' seats
            int searchSeat = (int) (seed / 2 % 2); // the search bot's seat
            List<Deck> decks = new ArrayList<>(List.of(deck("v5-toreador.txt"), deck("v5-tremere.txt")));
            if (swap) {
                decks = decks.reversed();
            }
            Game g = Game.start(REGISTRY, decks, seed);
            g.turnLimit(TURNS);
            Agent[] bots = new Agent[2];
            bots[searchSeat] = new SearchBot(seed * 41, 2);
            bots[1 - searchSeat] = new RuleBot(seed * 43);
            long start = System.nanoTime();
            g.play(x -> bots[x], 100_000);
            boolean searchOusted = g.player(searchSeat).ousted();
            boolean ruleOusted = g.player(1 - searchSeat).ousted();
            if (ruleOusted && !searchOusted) {
                won++;
            } else if (searchOusted && !ruleOusted) {
                lost++;
            }
            report.append("seed ").append(seed).append(": search plays ").append(g.player(searchSeat).name())
                    .append(searchOusted ? " and loses" : ruleOusted ? " and wins" : ", no result").append(" in ")
                    .append(g.turnNumber()).append(" turns, ").append((System.nanoTime() - start) / 1_000_000)
                    .append(" ms\n");
            System.out.println(report.substring(report.lastIndexOf("seed ")).trim());
        }
        System.out.println(report + "search " + won + " - " + lost + " rules");
        assertTrue(won > lost, report.toString());
    }

    static final int GAMES = 12;

    @Test
    void deterministic() throws IOException {
        Game a = play(5, false);
        Game b = play(5, false);
        assertEquals(a.answers(), b.answers());
        assertEquals(a.log(), b.log());
    }
}
