package com.github.enerccio.vtes.bots;

import com.github.enerccio.vtes.engine.Deck;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Trials of a deck against a field ({@link DeckTrial}), and what they cost (by hand: {@code -Dtrial.games=1000}). */
class DeckTrialTest {

    private static final List<String> FIELD = List.of("v5-toreador.txt", "v5-tremere.txt", "v5-ventrue.txt", "v5-malkavian.txt",
            "v5-nosferatu.txt", "v5a-brujah.txt", "v5a-gangrel.txt", "Bleed and Burn.txt");

    private static Deck deck(String file) {
        return TournamentTest.decks(List.of(file)).getFirst();
    }

    private static List<DeckTrial.Entrant> field(List<String> files) {
        return TournamentTest.decks(files).stream().map(DeckTrial.Entrant::new).toList();
    }

    private static DeckTrial trial(Deck deck, Deck other, int games, long seed) {
        return new DeckTrial(BotGamesTest.REGISTRY, new DeckTrial.Setup(new DeckTrial.Entrant(deck), other == null ? null : new DeckTrial.Entrant(other),
                field(FIELD), games, seed, DeckTrial.Bot.RULES));
    }

    /** The deck with some copies of a card out and as many of another in. */
    private static Deck swap(Deck d, String out, String in, int copies) {
        List<Integer> library = new ArrayList<>(d.library());
        for (int i = 0; i < copies; i++) {
            assertTrue(library.remove((Integer) BotGamesTest.REGISTRY.byName(out).id()), out);
            library.add(BotGamesTest.REGISTRY.byName(in).id());
        }
        return new Deck(d.name(), d.crypt(), library);
    }

    /** The numbers hang together: what is counted twice agrees, and nothing is counted of cards the deck doesn't have. */
    @Test
    void theNumbersOfATrial() {
        Deck d = deck("v5a-ministry.txt");
        TrialReport r = trial(d, null, 60, 1).run(4);
        assertEquals(List.of(), r.errors());
        assertEquals(60, r.games());
        TrialReport.Result t = r.tested();
        TrialReport.Endings e = t.endings();
        assertEquals(60, e.last() + e.time() + e.ousted() + e.withdrawn() + e.stuck());
        assertEquals(e.ousted(), t.rounds().stream().mapToInt(TrialReport.Round::ousted).sum());
        assertEquals(12, t.rounds().size());
        assertEquals(e.time(), t.rounds().getLast().in(), "still in at the end of the last round");
        // every oust gives a victory point, the last one in another, the time limit a half (withdrawing gives one too)
        double vp = t.rounds().stream().mapToInt(TrialReport.Round::made).sum() + e.last() + 0.5 * e.time() + e.withdrawn();
        assertEquals(vp / 60, t.vp().value(), 0.05);
        for (int i = 0; i < 12; i++) {
            TrialReport.Round x = t.rounds().get(i);
            assertTrue(x.in() == 0 || x.low() <= x.pool() + 20 && x.low() <= x.high() && x.pool() > 0, x.toString());
            assertTrue(i == 0 || x.in() <= t.rounds().get(i - 1).in());
        }
        assertEquals(d.crypt().stream().distinct().count(), t.crypt().size());
        t.crypt().forEach(c -> assertTrue(c.played() <= c.drawn() && c.drawn() <= 60, c.toString()));
        assertEquals(d.library().stream().distinct().count(), t.library().size());
        for (TrialReport.LibraryUse c : t.library()) {
            assertTrue(c.drawn() >= c.played() + c.discarded() + c.kept() && c.drawn() <= c.played() + c.discarded() + c.kept() + 3, c.toString());
            assertTrue(c.held() >= 0 && c.held() <= 12, c.toString());
        }
        assertTrue(t.drawn() > 10 && t.played() > 3 && t.played() < t.drawn(), t.drawn() + " drawn, " + t.played() + " played");
        assertTrue(t.vp().error() > 0 && t.averageVp() > 0.3 && t.averageVp() <= 1, t.toString());
    }

    /** The same setup gives the same report with one thread and with many, however the deck's list is written. */
    @Test
    void aSeedGivesOneReport() {
        Deck d = deck("v5a-ministry.txt");
        List<Integer> library = new ArrayList<>(d.library());
        java.util.Collections.reverse(library);
        TrialReport one = trial(d, null, 25, 7).run(1);
        assertEquals(one, trial(new Deck(d.name(), d.crypt(), library), null, 25, 7).run(6));
        assertNotEquals(one, trial(d, null, 25, 8).run(6));
    }

    /** The deck sits in every seat equally often, against four other decks of the field, each about as often as another. */
    @Test
    void theSeatsAreBalanced() {
        DeckTrial t = trial(deck("v5a-ministry.txt"), null, 400, 9);
        int[] seats = new int[DeckTrial.SEATS];
        java.util.Map<String, Integer> met = new java.util.TreeMap<>();
        for (int i = 0; i < 400; i++) {
            List<Deck> table = t.table(i);
            assertEquals(5, table.size());
            seats[table.indexOf(null)]++;
            List<String> others = table.stream().filter(java.util.Objects::nonNull).map(Deck::name).toList();
            assertEquals(4, others.stream().distinct().count(), others.toString());
            others.forEach(n -> met.merge(n, 1, Integer::sum));
        }
        assertEquals(List.of(80, 80, 80, 80, 80), java.util.Arrays.stream(seats).boxed().toList());
        assertEquals(FIELD.size(), met.size());
        met.forEach((name, n) -> assertTrue(n > 100, met.toString()));
    }

    /** A deck against itself: every game goes the same way, whatever the order of its list. */
    @Test
    void theSameDeckIsNoDifference() {
        Deck d = deck("v5a-ministry.txt");
        List<Integer> library = new ArrayList<>(d.library());
        java.util.Collections.reverse(library);
        TrialReport r = trial(d, new Deck("another name", d.crypt(), library), 40, 3).run(4);
        assertEquals(0, r.difference().vp().value());
        assertEquals(0, r.difference().vp().error());
        assertEquals(40, r.difference().same());
        assertEquals(TrialReport.Verdict.SAME, r.difference().verdict());
        assertEquals(r.tested(), r.other());
    }

    /**
     * One card changed: many games go the same way, so the paired error is well under that of two trials apart. Another number
     * of cards does not reshuffle the rest: the pairing holds there too.
     */
    @Test
    void pairingLessensTheError() {
        Deck d = deck("v5-tremere.txt");
        String out = BotGamesTest.REGISTRY.get(d.library().getFirst()).name();
        TrialReport r = trial(d, swap(d, out, "Villein", 1), 200, 5).run(5);
        System.out.println(r.difference());
        assertTrue(r.difference().same() > 20, r.difference().toString());
        assertTrue(r.difference().vp().error() < 0.9 * r.difference().unpaired(), r.difference().toString());
        List<Integer> longer = new ArrayList<>(d.library());
        longer.add(BotGamesTest.REGISTRY.byName("Villein").id());
        TrialReport more = trial(d, new Deck(d.name(), d.crypt(), longer), 200, 5).run(5);
        System.out.println(more.difference());
        assertTrue(more.difference().vp().error() < more.difference().unpaired(), more.difference().toString());
    }

    /** A deck that can do nothing is told from a deck that can. */
    @Test
    void aWorseDeckIsFound() {
        Deck d = deck("v5-tremere.txt");
        int junk = BotGamesTest.REGISTRY.byName("Wooden Stake").id();
        TrialReport r = trial(d, new Deck(d.name(), d.crypt(), java.util.Collections.nCopies(d.library().size(), junk)), 200, 2).run(5);
        assertEquals(TrialReport.Verdict.BETTER, r.difference().verdict(), r.toString());
        assertTrue(r.other().vp().value() < r.other().averageVp(), r.toString());
    }

    /** Stopped, a trial reports what a shorter one would have; its thread is free at once. */
    @Test
    void aStoppedTrialSaysWhatAShorterOneDoes() {
        Deck d = deck("v5a-ministry.txt");
        try (ExecutorService pool = Executors.newFixedThreadPool(4)) {
            DeckTrial t = trial(d, null, 100_000, 7);
            TrialReport r = t.start(pool, 4, () -> {
                if (t.finished() >= 30) {
                    t.stop();
                }
            }).join();
            assertTrue(r.games() >= 20 && r.games() < 60, r.games() + " games");
            assertEquals(100_000, r.asked());
            assertEquals(r.tested(), trial(d, null, r.games(), 7).run(4).tested());
        }
    }

    /** Trials on one executor take turns: the second one is not left waiting for the end of the first. */
    @Test
    void trialsTakeTurns() {
        Deck d = deck("v5a-ministry.txt");
        try (ExecutorService pool = Executors.newFixedThreadPool(2)) {
            DeckTrial first = trial(d, null, 100_000, 1);
            var end = first.start(pool, 2, () -> { });
            assertEquals(20, trial(d, null, 20, 2).start(pool, 2, () -> { }).join().games());
            assertTrue(first.finished() < 100, first.finished() + " games of the first trial");
            first.stop();
            end.join();
        }
    }

    /** A game that breaks is counted and named, and the others go on. */
    @Test
    void aBrokenGameIsReported() {
        Deck d = deck("v5a-ministry.txt");
        List<DeckTrial.Entrant> field = new ArrayList<>(field(FIELD));
        // a plan with holes in it: the bot that plays to it fails at its first question
        field.set(0, new DeckTrial.Entrant(field.getFirst().deck(), new DeckPlan(null, null, null, null, null, null, null, null, null, null, null)));
        TrialReport r = new DeckTrial(BotGamesTest.REGISTRY, new DeckTrial.Setup(new DeckTrial.Entrant(d), null, field, 40, 1, DeckTrial.Bot.RULES)).run(4);
        assertTrue(r.failed() > 5 && r.games() > 5, r.failed() + " failed, " + r.games() + " played");
        assertEquals(40, r.failed() + r.games());
        assertTrue(r.errors().getFirst().startsWith("game "), r.errors().toString());
        assertEquals(5, r.errors().size());
        assertNull(r.other());
    }

    /** A plan goes on being used when the deck has changed since, if a version of it had the plan's cards. */
    @Test
    void aPlanOutlivesAnEdit() {
        Deck d = deck("v5-toreador.txt");
        DeckPlan plan = TournamentTest.plans().forDeck("v5-toreador");
        Integer ball = 101989; // Toreador Grand Ball, which the plan never plays
        Deck without = new Deck("Mine (anna)", d.crypt(), d.library().stream().filter(c -> !c.equals(ball)).toList());
        String text = "deck: v5-toreador\ncards: {Toreador Grand Ball: -1}\n";
        assertEquals(plan.cards().get(ball), DeckPlan.parse(text, "test", BotGamesTest.REGISTRY, List.of(without, d)).cards().get(ball));
        org.junit.jupiter.api.Assertions.assertThrows(IllegalArgumentException.class, () -> DeckPlan.parse(text, "test", BotGamesTest.REGISTRY, List.of(without)));
    }

    /** What a trial costs: games a second, and how many games a difference of 0.2 victory points needs, for some changes to some decks. */
    @Test
    @EnabledIfSystemProperty(named = "trial.games", matches = "\\d+")
    void measure() {
        int games = Integer.getInteger("trial.games");
        int threads = Integer.getInteger("trial.threads", 5);
        for (DeckTrial.Bot bot : DeckTrial.Bot.values()) {
            for (String file : List.of("v5-tremere.txt", "v5a-ministry.txt", "Bedlam Asylum.txt")) {
                Deck d = deck(file);
                List<Integer> ids = d.library();
                for (int cards : new int[]{1, 4, 12}) {
                    // the cards that change: evenly out of the list, for Villeins
                    List<Integer> library = new ArrayList<>(ids);
                    for (int i = 0; i < cards; i++) {
                        library.set(i * ids.size() / cards, BotGamesTest.REGISTRY.byName("Villein").id());
                    }
                    int n = bot == DeckTrial.Bot.RULES ? games : games / 4;
                    long start = System.nanoTime();
                    TrialReport r = new DeckTrial(BotGamesTest.REGISTRY, new DeckTrial.Setup(new DeckTrial.Entrant(d), new DeckTrial.Entrant(
                            new Deck(d.name(), d.crypt(), library)), field(FIELD), n, 1, bot)).run(threads);
                    double seconds = (System.nanoTime() - start) / 1e9;
                    System.out.printf("%s %s, %d cards: %.0f games/s; VP %.2f of %.2f (dev. %.2f), other %.2f; difference %.3f +- %.3f, unpaired %.3f, same %d of %d;"
                                    + " %s; for 0.2 VP %d pairs (unpaired %d); failed %d%n", bot, file, cards, 2 * n / seconds, r.tested().vp().value(),
                            r.tested().averageVp(), r.tested().vp().error() * Math.sqrt(n), r.other().vp().value(), r.difference().vp().value(),
                            r.difference().vp().error(), r.difference().unpaired(), r.difference().same(), n, r.difference().verdict(),
                            r.difference().needed(0.2), TrialReport.needed(r.difference().unpaired() * Math.sqrt(n), 0.2), r.failed());
                }
            }
        }
    }
}
