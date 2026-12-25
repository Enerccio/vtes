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
public class BotGamesTest {

    public static final CardRegistry REGISTRY = load();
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

    /**
     * The decks of Milestones 2 to 5 (VDB exports): rule bots play them against each other and the precons without the
     * engine failing, each game to an oust or the turn limit.
     */
    @Test
    void theNewDecksPlay() throws IOException {
        List<String> files = List.of("Agaitas Takes a Learjet to the Slaughterhouse.txt", "Only Barons.txt",
                "Nephando events V5.txt", "Arika Turbo.txt", "25th Anniversary (Stanislava).txt",
                "Gangrel Anarch Toolbox.txt", "Magebabes.txt", "Polish Caine Murderhobos.txt", "Clown Car.txt",
                "Unnamed with snakes.txt", "Taste of the bitter rose.txt", "Bedlam Asylum.txt", "Deranged & Unchained.txt",
                "Saulot for EC.txt", "v5-toreador.txt", "v5-tremere.txt", "unnamed.txt", "Carna with Guns.txt",
                "fakir matador.txt", "sw-brujah-antitribu.txt", "sw-lasombra.txt", "sw-tzimisce.txt",
                "sw-ventrue-antitribu.txt", "sp-den-of-fiends.txt", "sp-parliament-of-shadows.txt",
                "sp-pact-with-nephandi.txt", "sp-libertine-ball.txt", "v5-hecata.txt", "v5-lasombra.txt",
                "v5-malkavian.txt", "v5-nosferatu.txt", "v5-ventrue.txt", "v5a-brujah.txt", "v5a-banu-haqim.txt",
                "v5a-gangrel.txt", "v5a-ministry.txt", "nb-malkavian.txt", "nb-nosferatu.txt", "nb-toreador.txt",
                "nb-tremere.txt", "nb-ventrue.txt", "v5c-ravnos.txt", "v5c-salubri.txt", "v5c-tzimisce.txt",
                "nb3-hecata.txt", "nb3-lasombra.txt", "nb3-ravnos.txt", "nb3-salubri.txt", "nb3-tzimisce.txt",
                "sv5-caine.txt", "sv5-cathari.txt", "sv5-death.txt", "sv5-power.txt");
        StringBuilder report = new StringBuilder();
        for (long seed = 1; seed <= 66; seed++) {
            String a = files.get((int) (seed % files.size()));
            String b = files.get((int) ((seed + 1) % files.size()));
            List<Deck> decks = new ArrayList<>();
            for (String f : List.of(a, b)) {
                Deck.Read r = Deck.read(Path.of(System.getProperty("vtes.root", "..")).resolve("data/decks").resolve(f), REGISTRY);
                assertTrue(r.complete(), f + ": " + r.unknown());
                decks.add(r.deck());
            }
            Game g = Game.start(REGISTRY, decks, seed);
            g.turnLimit(TURNS);
            Agent[] bots = {new RuleBot(seed * 31), new RuleBot(seed * 37)};
            g.play(x -> bots[x], 100_000);
            report.append(a).append(" vs ").append(b).append(", seed ").append(seed).append(": turn ")
                    .append(g.turnNumber()).append(g.over() ? " over" : " not over").append('\n');
            assertTrue(g.over() || g.turnNumber() >= TURNS, report.toString());
        }
        System.out.println(report);
    }

    /** The Nephando deck is mostly events: the bots put them in play as their discard phase action. */
    @Test
    void eventsArePlayed() throws IOException {
        Path dir = Path.of(System.getProperty("vtes.root", "..")).resolve("data/decks");
        List<Deck> decks = new ArrayList<>();
        for (String f : List.of("Nephando events V5.txt", "v5-toreador.txt")) {
            Deck.Read r = Deck.read(dir.resolve(f), REGISTRY);
            assertTrue(r.complete(), f + ": " + r.unknown());
            decks.add(r.deck());
        }
        long events = 0;
        for (long seed = 1; seed <= 3; seed++) {
            Game g = Game.start(REGISTRY, decks, seed);
            g.turnLimit(TURNS);
            Agent[] bots = {new RuleBot(seed * 31), new SearchBot(seed * 37, 2)};
            g.play(x -> bots[x], 100_000);
            events += g.log().stream().filter(l -> l.matches(".*: (play )?(Wormwood|The Unmasking|Unmasking, The|Blood Trade"
                    + "|Blood Weakens|Fall of the Camarilla|Thirst|Torpid Blood|Restricted Vitae)\\b.*")).count();
        }
        assertTrue(events > 0, "no event was played");
    }

    @Test
    void deterministic() throws IOException {
        Game a = play(5, false);
        Game b = play(5, false);
        assertEquals(a.answers(), b.answers());
        assertEquals(a.log(), b.log());
    }
}
