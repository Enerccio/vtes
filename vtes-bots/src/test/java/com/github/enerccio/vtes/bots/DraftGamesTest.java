package com.github.enerccio.vtes.bots;

import com.github.enerccio.vtes.engine.DeckGenerator;
import com.github.enerccio.vtes.dsl.ir.Ir;
import com.github.enerccio.vtes.engine.Agent;
import com.github.enerccio.vtes.engine.CardRegistry;
import com.github.enerccio.vtes.engine.Deck;
import com.github.enerccio.vtes.engine.Game;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Bots' games with draft effects and without: decks of the sets whose cards have them. */
class DraftGamesTest {

    private static final List<String> SETS = List.of("Third", "EK", "HttB", "LotN");

    private static Game game(CardRegistry registry, String set, long seed, int seats) {
        DeckGenerator.Pool pool = RandomDecksTest.GENERATOR.pool(RandomDecksTest.DB, set);
        List<Deck> decks = new ArrayList<>();
        for (int i = 0; i < seats; i++) {
            decks.add(RandomDecksTest.GENERATOR.generate(pool, seed % 2 == 0 ? DeckGenerator.Mode.RANDOM : DeckGenerator.Mode.COHERENT, seed * 101 + i));
        }
        Game g = Game.start(registry, decks, seed);
        g.turnLimit(40);
        List<Agent> bots = IntStream.range(0, seats).mapToObj(i -> (Agent) new RuleBot(seed * 31 + i)).toList();
        g.play(bots::get, 100_000);
        return g;
    }

    /** Without draft effects a game is as if no card had a draft block. */
    @Test
    void offTheyChangeNothing() {
        CardRegistry with = BotGamesTest.REGISTRY;
        CardRegistry never = new CardRegistry(new Ir.ScriptSet(with.cards().stream().map(p -> new Ir.CardProgram(p.id(), p.name(), p.file(), p.version(), p.traits(), p.tags(), p.modes(),
                p.nativeId(), p.rulings())).toList(), with.version()));
        assertTrue(with.cards().stream().filter(p -> p.draft() != null).count() > 100);
        assertTrue(never.cards().stream().allMatch(p -> p.draft() == null));
        for (String set : SETS) {
            for (long seed = 1; seed <= 4; seed++) {
                Game a = game(with, set, seed, 4);
                Game b = game(never, set, seed, 4);
                assertEquals(b.log(), a.log(), set + " " + seed);
                assertEquals(b.answers(), a.answers(), set + " " + seed);
                assertTrue(a.log().stream().noneMatch(l -> l.contains("\"draft")), set + " " + seed);
            }
        }
    }

    /** With them the bots play them, and the same seed gives the same game. */
    @Test
    void onTheBotsPlayThem() {
        CardRegistry draft = BotGamesTest.REGISTRY.withDraft();
        List<String> played = new ArrayList<>();
        int games = Integer.getInteger("draft.games", 6);
        for (String set : SETS) {
            for (long seed = 1; seed <= games; seed++) {
                Game g = game(draft, set, seed, 4);
                assertEquals(List.of(), g.skipped(), set + " " + seed);
                g.log().stream().filter(l -> l.contains("\"draft")).forEach(played::add);
                if (seed == 1) {
                    assertEquals(g.log(), game(draft, set, seed, 4).log());
                }
            }
        }
        System.out.println(played.size() + " draft effects played: " + played.stream().map(l -> l.replaceFirst(".*?: play ", "").replaceFirst("^.* strikes: strike with ", "").replaceFirst(" with .*", "")).collect(Collectors.groupingBy(l -> l, java.util.TreeMap::new, Collectors.counting())));
        assertTrue(played.size() >= 5, played.toString());
    }

    /** What a model is told of a card: its draft effect only in a game that has them. */
    @Test
    void theModelsReadThem() {
        int id = BotGamesTest.REGISTRY.names().find("Shroud of Night", null, false).getFirst().id();
        String off = com.github.enerccio.vtes.bots.llm.PlayerTools.brief(BotGamesTest.REGISTRY.get(id));
        String on = com.github.enerccio.vtes.bots.llm.PlayerTools.brief(BotGamesTest.REGISTRY.withDraft().get(id));
        assertTrue(!off.toLowerCase().contains("draft"), off);
        assertTrue(on.contains("Draft effect: [dom] As [obt] above.") && on.contains("[dom] \"draft\": "), on);
    }
}
