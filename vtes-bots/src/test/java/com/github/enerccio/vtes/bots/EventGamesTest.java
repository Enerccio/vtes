package com.github.enerccio.vtes.bots;

import com.github.enerccio.vtes.bots.event.Event;
import com.github.enerccio.vtes.bots.event.EventGame;
import com.github.enerccio.vtes.bots.event.EventRun;
import com.github.enerccio.vtes.bots.event.Scores;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** A tournament with the bots' real games (by hand, with how long it takes: {@code -Dtest=EventGamesTest#measure -Devent=20 -Devent.bot=RULES}). */
class EventGamesTest {

    private static final List<String> FIELD = List.of("v5-toreador.txt", "v5-tremere.txt", "v5-ventrue.txt", "v5-malkavian.txt", "v5-nosferatu.txt", "v5a-brujah.txt", "v5a-gangrel.txt",
            "Bleed and Burn.txt");

    private static Event play(Event.Plan plan, DeckTrial.Bot bot, int threads) throws Exception {
        List<DeckTrial.Entrant> field = TournamentTest.decks(FIELD).stream().map(DeckTrial.Entrant::new).toList();
        List<DeckTrial.Entrant> players = IntStream.range(0, plan.players()).mapToObj(p -> field.get(p % field.size())).toList();
        Event e = new Event(plan, -1);
        try (ExecutorService pool = Executors.newFixedThreadPool(threads)) {
            EventRun.start(e, t -> pool, t -> EventGame.play(BotGamesTest.REGISTRY, plan, players, bot, t), () -> true, r -> { }).get(1, TimeUnit.HOURS);
        }
        return e;
    }

    @Test
    void tenBots() throws Exception {
        Event.Plan plan = new Event.Plan(10, 2, 12, 5);
        Event e = play(plan, DeckTrial.Bot.RULES, 4);
        assertTrue(e.over());
        assertEquals(5, e.results().size());
        for (Event.Result r : e.results()) {
            assertTrue(r.end() != Event.End.BROKEN && r.turns() <= plan.turns(5), r.toString());
            double sum = r.vps().stream().mapToDouble(x -> x).sum();
            assertTrue(sum > 0 && sum <= 5, r.toString());
            assertEquals(180, Scores.of(r.vps()).stream().mapToInt(Scores.Score::points).sum(), 2, "but for a tie of three, which may not divide");
        }
        assertEquals(e.standings(), play(plan, DeckTrial.Bot.RULES, 1).standings());
    }

    @Test
    @EnabledIfSystemProperty(named = "event", matches = "\\d+")
    void measure() throws Exception {
        DeckTrial.Bot bot = DeckTrial.Bot.valueOf(System.getProperty("event.bot", "RULES"));
        List<Integer> threads = new ArrayList<>(List.of(1, Math.max(1, Runtime.getRuntime().availableProcessors() / 2)));
        play(new Event.Plan(8, 2, 12, 1), DeckTrial.Bot.RULES, threads.getLast()); // the JIT
        for (int n : threads) {
            long begun = System.nanoTime();
            Event e = play(new Event.Plan(Integer.getInteger("event"), 3, 12, 1), bot, n);
            System.out.printf("%d players, %s, %d games on %d threads: %.1f s; ends %s%n", e.plan().players(), bot, e.results().size(), n, (System.nanoTime() - begun) / 1e9,
                    e.results().stream().map(r -> r.end() + " " + r.vps()).toList());
        }
    }
}
