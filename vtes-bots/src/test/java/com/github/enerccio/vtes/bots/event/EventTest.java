package com.github.enerccio.vtes.bots.event;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Tournaments without games: seating, scores, standings and the final, by the examples of the VEKN Tournament Rules and archon's own numbers. */
class EventTest {

    private static final int[] SIZES = {5, 8, 9, 10, 12, 13, 14, 15, 16, 17, 18, 19, 20};

    /** archon's score of its table's three rounds, of its first round played twice, and of the three rounds and the first one read backwards: its own code (seating.ts, fast_score), run on them. */
    private static final Map<Integer, String> ARCHON = Map.ofEntries(
            Map.entry(5, "0,10,0,10,0,0,1,0,10 5,10,0,10,1,10,5,3,10 0,10,0,10,0,0,1,0,20"),
            Map.entry(8, "0,0,0,12,0,0,0,0,4 8,12,0,12,0,12,8,4,12 2,0,0,16,0,6,2,0,14"),
            Map.entry(9, "0,1,3,16,0,0,0,0,6 9,16,4,16,1,16,9,5,16 2,1,5,21,1,5,6,1,18"),
            Map.entry(10, "0,2,0,20,0,0,0,1,4 10,20,0,20,2,20,10,6,20 1,2,0,26,1,2,9,1,22"),
            Map.entry(12, "0,0,0,9,0,0,0,0,0 12,18,0,18,0,18,12,6,18 0,0,0,21,0,6,10,0,18"),
            Map.entry(13, "0,0,1,12,0,0,0,0,3 13,22,5,22,1,22,13,7,22 0,0,1,26,0,4,9,3,22"),
            Map.entry(14, "0,0,0,18,0,0,0,0,2 14,26,4,26,2,26,14,8,26 1,0,2,32,1,3,6,2,27"),
            Map.entry(15, "0,0,0,18,0,0,0,0,1 15,30,0,30,3,30,15,9,30 0,0,0,36,2,0,10,1,31"),
            Map.entry(16, "0,0,0,0,0,0,0,0,0 16,24,0,24,0,24,16,8,24 0,0,0,24,0,8,12,0,24"),
            Map.entry(17, "0,0,0,12,0,0,0,0,1 17,28,5,28,1,28,17,9,28 1,0,2,32,0,7,10,2,28"),
            Map.entry(18, "0,0,0,12,0,0,0,0,0 18,32,8,32,2,32,18,10,32 0,0,4,36,0,4,10,2,32"),
            Map.entry(19, "0,0,0,12,0,0,0,0,0 19,36,4,36,3,36,19,11,36 0,0,4,40,2,2,14,4,36"),
            Map.entry(20, "0,0,0,12,0,0,0,0,0 20,40,0,40,4,40,20,12,40 0,0,0,44,3,0,13,1,40"));

    private static List<List<List<Integer>>> seating(int players, int rounds, long seed) {
        List<List<List<Integer>>> out = new ArrayList<>();
        for (int r = 0; r < rounds; r++) {
            out.add(Seatings.next(players, List.copyOf(out), seed));
        }
        return out;
    }

    @Test
    void theNumbersOfPlayers() {
        assertEquals(List.of(5, 5, 8, 8, 9, 10, 12, 12), IntStream.rangeClosed(5, 12).map(Seatings::players).boxed().toList());
        for (int n = 12; n <= 20; n++) {
            assertEquals(n, Seatings.players(n));
        }
        assertEquals(List.of(4, 4), Seatings.tables(8));
        assertEquals(List.of(5, 4), Seatings.tables(9));
        assertEquals(List.of(4, 4, 4, 4), Seatings.tables(16));
        assertEquals(List.of(5, 5, 5, 4), Seatings.tables(19));
        assertThrows(IllegalArgumentException.class, () -> Seatings.tables(11));
        assertThrows(IllegalArgumentException.class, () -> new Event.Plan(4, 3, 12, 1));
        assertThrows(IllegalArgumentException.class, () -> new Event.Plan(10, 1, 12, 1));
        assertThrows(IllegalArgumentException.class, () -> new Event.Plan(3, 1, 12, 1));
        assertThrows(IllegalArgumentException.class, () -> new Event.Plan(8, 1, 12, 1));
        for (int players : List.of(4, 5)) { // one round at a single table is a game by itself
            Event one = new Event(new Event.Plan(players, 1, 12, 1), 0);
            assertEquals(List.of(players), one.open().stream().map(t -> t.seats().size()).toList());
            assertTrue(one.played(new Event.Result(1, 1, java.util.Collections.nCopies(players, 0.5), Event.End.TIME, 9)));
            assertTrue(one.over());
            assertEquals(players, one.standings().size());
        }
        assertEquals(13, new Event.Plan(20, 3, 12, 1).games());
        assertEquals(3, new Event.Plan(5, 3, 12, 1).games());
    }

    @Test
    void everybodySitsOnceARound() {
        for (int n : SIZES) {
            List<List<List<Integer>>> rounds = seating(n, 5, 7);
            for (List<List<Integer>> r : rounds) {
                assertEquals(Seatings.tables(n), r.stream().map(List::size).toList());
                assertEquals(IntStream.range(0, n).boxed().toList(), r.stream().flatMap(List::stream).sorted().toList());
            }
            assertEquals(rounds, seating(n, 5, 7), "the same seed, the same seating");
            assertFalse(rounds.equals(seating(n, 5, 8)));
            assertEquals(0, Seatings.issues(n, rounds.subList(0, 3))[0], n + " players: nobody has the same predator or prey twice in three rounds");
        }
    }

    /** The search finds a fourth and a fifth round without a repeated predator or prey, and with four rounds no two players who always meet, where there is one. */
    @Test
    void theRoundsAfterTheTable() {
        for (int n : SIZES) {
            int[] four = Seatings.issues(n, seating(n, 4, 3));
            if (n > 5) {
                assertEquals(0, four[0], n + " players: " + Arrays.toString(four));
            }
            if (n > 8) {
                assertEquals(0, four[1], n + " players: " + Arrays.toString(four));
            }
            if (n >= 9) {
                assertEquals(0, Seatings.issues(n, seating(n, 5, 3))[0], n + " players, five rounds");
            }
        }
    }

    @Test
    void theScoreOfASeatingIsArchons() {
        ARCHON.forEach((n, scores) -> {
            // a player's number is their seat in the first round, as in the table
            List<List<List<Integer>>> rounds = seating(n, 3, 5);
            List<Integer> first = rounds.getFirst().stream().flatMap(List::stream).toList();
            List<List<List<Integer>>> own = rounds.stream().map(r -> r.stream().map(t -> t.stream().map(first::indexOf).toList()).toList()).toList();
            List<List<List<Integer>>> more = new ArrayList<>(own);
            more.add(own.getFirst().stream().map(List::reversed).toList());
            List<List<List<List<Integer>>>> cases = List.of(own, List.of(own.getFirst(), own.getFirst()), more);
            for (int i = 0; i < 3; i++) {
                assertArrayEquals(Arrays.stream(scores.split(" ")[i].split(",")).mapToInt(Integer::parseInt).toArray(), Seatings.issues(n, cases.get(i)), n + " players, case " + i);
            }
        });
    }

    /** The two examples of Tournament Rules 3.7.4, and ties of more. */
    @Test
    void theScoresOfATable() {
        List<Scores.Score> five = Scores.of(List.of(1.5, 0.0, 1.5, 0.0, 0.5));
        assertEquals(List.of(54, 18, 54, 18, 36), five.stream().map(Scores.Score::points).toList());
        assertTrue(five.stream().noneMatch(Scores.Score::win));
        assertEquals(List.of(60, 12, 36, 36), Scores.of(List.of(1.5, 0.0, 0.5, 0.5)).stream().map(Scores.Score::points).toList());
        assertEquals(List.of(true, false, false, false, false), Scores.of(List.of(2.0, 1.0, 1.0, 1.0, 0.0)).stream().map(Scores.Score::win).toList());
        assertEquals(List.of(60, 36, 36, 36, 12), Scores.of(List.of(2.0, 1.0, 1.0, 1.0, 0.0)).stream().map(Scores.Score::points).toList());
        assertTrue(Scores.of(List.of(2.5, 2.5, 0.0, 0.0)).stream().noneMatch(Scores.Score::win), "a tie is no win");
        assertEquals(List.of(36, 36, 36, 36), Scores.of(List.of(0.5, 0.5, 0.5, 0.5)).stream().map(Scores.Score::points).toList());
    }

    /** The first seat of each table ousts everybody. */
    private static Event.Result sweep(Event.Table t) {
        List<Double> vps = new ArrayList<>(List.of((double) t.seats().size()));
        t.seats().stream().skip(1).forEach(s -> vps.add(0.0));
        return new Event.Result(t.round(), t.table(), vps, Event.End.OVER, 30);
    }

    @Test
    void theStandingsAndTheFinal() {
        Event e = new Event(new Event.Plan(10, 2, 12, 11), -1);
        assertEquals(2, e.open().size());
        assertEquals(List.of(), e.tables(2));
        assertEquals(List.of(), e.finalists());
        Event.Table a = e.open().getFirst();
        assertTrue(e.played(sweep(a)));
        assertFalse(e.played(new Event.Result(1, 1, List.of(0.0, 5.0, 0.0, 0.0, 0.0), Event.End.OVER, 3)), "a result stays");
        assertEquals(a.seats().getFirst(), e.standings().getFirst().player());
        assertEquals(1, e.round());
        while (!e.last(e.round())) {
            e.played(sweep(e.open().getFirst()));
        }
        List<Event.Standing> before = e.standings();
        assertEquals(IntStream.rangeClosed(1, 10).boxed().toList(), before.stream().map(Event.Standing::rank).toList());
        assertTrue(before.get(9).drawn() || before.get(8).points() > before.get(9).points());
        List<Integer> finalists = e.finalists();
        assertEquals(before.stream().limit(5).map(Event.Standing::player).toList(), finalists);
        Event.Table last = e.open().getFirst();
        assertEquals(3, last.round());
        assertEquals(new HashSet<>(finalists), new HashSet<>(last.seats()));
        // the third and the fifth are tied in the final: the better place before it wins, and the rest share the second (3.7.5)
        List<Double> vps = last.seats().stream().map(p -> p.equals(finalists.get(2)) || p.equals(finalists.get(4)) ? 2.0 : p.equals(finalists.get(0)) ? 1.0 : 0.0).toList();
        e.played(new Event.Result(3, 1, vps, Event.End.OVER, 40));
        assertTrue(e.over());
        assertEquals(List.of(), e.open());
        List<Event.Standing> after = e.standings();
        assertEquals(finalists.get(2), after.getFirst().player());
        assertEquals(List.of(1, 2, 2, 2, 2, 6, 7, 8, 9, 10), after.stream().map(Event.Standing::rank).toList());
        assertEquals(before.get(2).vp(), after.getFirst().vp(), "the final's points are not among those of the rounds");
        assertEquals(2.0, after.getFirst().last());
        // all of it follows from the results
        Event again = new Event(e.plan(), -1, e.results(), -1);
        assertEquals(after, again.standings());
        assertEquals(e.tables(3), again.tables(3));
    }

    /** With nothing between them a lot decides, the same one for the same seed. */
    @Test
    void aLotDecides() {
        List<List<Integer>> orders = new ArrayList<>();
        for (long seed : new long[]{1, 1, 2}) {
            Event e = new Event(new Event.Plan(5, 2, 12, seed), -1);
            assertFalse(e.standings().getFirst().drawn(), "nothing is drawn before a game");
            while (!e.over()) {
                Event.Table t = e.open().getFirst();
                e.played(new Event.Result(t.round(), t.table(), List.of(0.5, 0.5, 0.5, 0.5, 0.5), Event.End.TIME, 60));
            }
            assertEquals(2, e.round(), "no final with five players (3.1.6)");
            assertEquals(List.of(), e.finalists());
            assertTrue(e.standings().stream().allMatch(s -> s.drawn() && s.points() == 72 && s.vp() == 1.0 && s.wins() == 0));
            orders.add(e.standings().stream().map(Event.Standing::player).toList());
        }
        assertEquals(orders.get(0), orders.get(1));
        assertFalse(orders.get(0).equals(orders.get(2)));
    }

    /** A person in the final is asked where to sit once those behind them have sat down (3.1.3). */
    @Test
    void aPersonChoosesTheirPlaceInTheFinal() {
        for (int rank = 0; rank < 5; rank++) {
            Event bots = new Event(new Event.Plan(8, 2, 12, 4), -1);
            while (!bots.last(bots.round())) {
                bots.played(sweep(bots.open().getFirst()));
            }
            int person = bots.finalists().get(rank);
            Event e = new Event(bots.plan(), person, bots.results(), -1);
            if (rank == 4) { // the first in the row
                assertEquals(1, e.open().size());
                assertEquals(List.of(), e.places());
                continue;
            }
            assertEquals(List.of(), e.open());
            assertFalse(e.over());
            assertEquals(new HashSet<>(bots.finalists().subList(rank + 1, 5)), new HashSet<>(e.places()));
            assertThrows(IllegalArgumentException.class, () -> e.sit(person));
            int predator = e.places().getLast();
            e.sit(predator);
            List<Integer> seats = e.open().getFirst().seats();
            if (rank == 0) { // nobody comes between them any more
                assertEquals(person, seats.get((seats.indexOf(predator) + 1) % 5));
            }
            assertEquals(seats, new Event(e.plan(), person, e.results(), predator).open().getFirst().seats());
        }
        // the winner can come from every seat, and everybody plays first now and then
        Set<Integer> firsts = new HashSet<>();
        for (long seed = 0; seed < 40; seed++) {
            Event e = new Event(new Event.Plan(8, 2, 12, seed), -1);
            while (!e.last(e.round())) {
                e.played(sweep(e.open().getFirst()));
            }
            firsts.add(e.finalists().indexOf(e.open().getFirst().seats().getFirst()));
        }
        assertEquals(5, firsts.size());
    }

    /** Several people in the final are asked one after the other, from the fifth to the first; for who says nothing it is drawn. */
    @Test
    void severalChooseTheirPlacesInTheFinal() {
        Event bots = new Event(new Event.Plan(8, 2, 12, 4), -1);
        while (!bots.last(bots.round())) {
            bots.played(sweep(bots.open().getFirst()));
        }
        List<Integer> in = bots.finalists();
        Set<Integer> people = Set.of(in.get(0), in.get(2), in.get(3), in.get(4));
        Event e = new Event(bots.plan(), people, bots.results(), Map.of());
        assertEquals(in.get(3), e.chooser(), "the fifth has nothing to choose");
        assertEquals(List.of(in.get(4)), e.places());
        e.sit(in.get(4));
        assertEquals(in.get(2), e.chooser());
        assertEquals(2, e.places().size());
        e.drawn(in.get(2));
        assertEquals(in.get(0), e.chooser());
        assertEquals(4, e.places().size());
        // as far as it is, from what is kept
        Event again = new Event(e.plan(), e.choosers(), e.results(), e.afters());
        assertEquals(in.get(0), again.chooser());
        assertEquals(e.places(), again.places());
        int predator = e.places().get(1);
        e.sit(predator);
        e.drawn(in.get(0)); // too late, it is said
        assertEquals(-1, e.chooser());
        assertThrows(IllegalArgumentException.class, () -> e.sit(predator));
        List<Integer> seats = e.open().getFirst().seats();
        assertEquals(in.get(0), seats.get((seats.indexOf(predator) + 1) % 5));
        assertEquals(new HashSet<>(in), new HashSet<>(seats));
        assertEquals(seats, new Event(e.plan(), e.choosers(), e.results(), e.afters()).open().getFirst().seats());
    }

    /** Invented games of different lengths on one thread, on several, and in two parts with one game left to somebody else. */
    @Test
    void howManyThreadsPlayMakesNoDifference() throws Exception {
        List<List<Event.Standing>> found = new ArrayList<>();
        for (int threads : new int[]{1, 4, 7}) {
            ExecutorService pool = Executors.newFixedThreadPool(threads);
            try {
                Event e = new Event(new Event.Plan(17, 4, 12, 99), -1);
                List<Event.Result> told = new ArrayList<>();
                EventRun.Games games = t -> {
                    Random r = new Random(t.seed());
                    Thread.sleep(r.nextInt(3));
                    return new Event.Result(t.round(), t.table(), t.seats().stream().map(s -> r.nextInt(5) / 2.0).toList(), Event.End.TIME, 60);
                };
                if (threads == 7) {
                    CompletableFuture<Void> part = EventRun.start(e, t -> t.round() == 2 && t.table() == 3 ? null : pool, games, () -> true, told::add);
                    part.get(20, TimeUnit.SECONDS);
                    assertEquals(1, e.open().size());
                    e.played(games.play(e.open().getFirst()));
                    told.add(e.result(2, 3));
                }
                EventRun.start(e, t -> pool, games, () -> true, told::add).get(20, TimeUnit.SECONDS);
                assertTrue(e.over());
                assertEquals(e.plan().games(), told.size());
                found.add(e.standings());
            } finally {
                pool.shutdownNow();
            }
        }
        assertEquals(found.get(0), found.get(1));
        assertEquals(found.get(0), found.get(2));
    }

    @Test
    void aRunIsStoppedOrFails() throws Exception {
        try (ExecutorService pool = Executors.newFixedThreadPool(2)) {
            Event e = new Event(new Event.Plan(20, 3, 12, 1), -1);
            EventRun.start(e, t -> pool, EventTest::sweep, () -> e.results().size() < 5, r -> { }).get(20, TimeUnit.SECONDS);
            assertTrue(e.results().size() >= 5 && !e.over());
            var failed = EventRun.start(e, t -> pool, t -> {
                throw new IllegalStateException("broken");
            }, () -> true, r -> { });
            assertThrows(java.util.concurrent.ExecutionException.class, () -> failed.get(20, TimeUnit.SECONDS));
        }
    }
}
