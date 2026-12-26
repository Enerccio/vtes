package com.github.enerccio.vtes.bots;

import com.github.enerccio.vtes.engine.Agent;
import com.github.enerccio.vtes.engine.Deck;
import com.github.enerccio.vtes.engine.DeckGenerator;
import com.github.enerccio.vtes.engine.Game;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentSkipListSet;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * The search plays each option on copies of the game whose hidden cards are dealt again: no such copy breaks off with an error, whatever is in the decks. A wide run by hand:
 * {@code -Dtest=SearchSamplesTest -Dsamples.games=600 -Dsamples.from=1}.
 */
class SearchSamplesTest {

    /** Games with a Brainwash on a vampire in an uncontrolled region, whose burning is offered in the game and has to be in its copies. */
    private static final List<Integer> SEEDS = List.of(181, 232, 330);

    @Test
    void noSampleBreaksOff() {
        Map<Integer, Double> crypt = new LinkedHashMap<>(), library = new LinkedHashMap<>();
        for (var c : BotGamesTest.REGISTRY.cards()) {
            (c.traits().crypt() ? crypt : library).put(c.id(), 1.0);
        }
        DeckGenerator.Pool pool = new DeckGenerator.Pool(crypt, library);
        int from = Integer.getInteger("samples.from", 1), games = Integer.getInteger("samples.games", 0);
        Set<String> wrong = new ConcurrentSkipListSet<>();
        IntStream.concat(SEEDS.stream().mapToInt(i -> i), IntStream.range(from, from + games)).parallel().forEach(seed -> {
            try {
                List<Deck> decks = new ArrayList<>();
                for (int i = 0; i < 4; i++) {
                    decks.add(RandomDecksTest.GENERATOR.generate(pool, seed % 3 == 0 ? DeckGenerator.Mode.RANDOM : DeckGenerator.Mode.COHERENT, seed * 101L + i));
                }
                Game g = Game.start(BotGamesTest.REGISTRY, decks, seed);
                g.turnLimit(40);
                Agent[] bots = {new SearchBot(seed * 31L, 1), new RuleBot(seed * 31L + 1), new SearchBot(seed * 31L + 2, 1), new RuleBot(seed * 31L + 3)};
                g.play(s -> bots[s], 100_000);
                for (Agent b : bots) {
                    if (b instanceof SearchBot s && s.failure != null) {
                        throw s.failure;
                    }
                }
            } catch (Exception e) {
                wrong.add("seed " + seed + ": " + e);
            }
        });
        assertEquals(Set.of(), wrong);
    }
}
