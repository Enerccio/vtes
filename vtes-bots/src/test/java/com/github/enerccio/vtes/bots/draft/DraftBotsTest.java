package com.github.enerccio.vtes.bots.draft;

import com.github.enerccio.vtes.bots.BotGamesTest;
import com.github.enerccio.vtes.bots.DeckTrial;
import com.github.enerccio.vtes.bots.event.Event;
import com.github.enerccio.vtes.engine.CardRegistry;
import com.github.enerccio.vtes.engine.Deck;
import com.github.enerccio.vtes.engine.draft.CardStock;
import com.github.enerccio.vtes.engine.draft.Draft;
import com.github.enerccio.vtes.engine.draft.LimitedRules;
import com.github.enerccio.vtes.engine.draft.OfficialBoosters;
import com.github.enerccio.vtes.engine.draft.Product;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

import java.io.PrintStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** What the bots' picks and decks are worth. */
class DraftBotsTest {

    static final CardRegistry REGISTRY = BotGamesTest.REGISTRY;
    private static final CardStock STOCK = new CardStock(REGISTRY);

    static Product official(String set) {
        return OfficialBoosters.of(set).plan().product(set, STOCK);
    }

    private static final ProductRuns.Setup SMALL = new ProductRuns.Setup(5, 7, 2, 12, true, DeckTrial.Bot.RULES, 1);

    /** The bots' decks from drafts of old and new sets: by the rules, of cards that were drafted, and hardly a card in them that nobody in the crypt can use. */
    @Test
    void buildsDecksToPlay() {
        for (OfficialBoosters b : OfficialBoosters.all()) {
            ProductRuns t = new ProductRuns(official(b.set().code()), REGISTRY, SMALL);
            Draft d = t.draft(1);
            assertTrue(d.over());
            int unusable = 0;
            int cards = 0;
            for (int s = 0; s < 5; s++) {
                Deck deck = t.deck(1, s, d.picks(s));
                assertEquals(List.of(), t.rules().check(deck, d.picks(s)), b.set().code() + " player " + (s + 1));
                assertEquals(t.rules().library(), deck.library().size(), "as small as allowed");
                assertEquals(deck, t.deck(1, s, d.picks(s)), "the same cards, the same deck");
                cards += deck.library().size();
                unusable += (int) deck.library().stream().filter(c -> deck.crypt().stream().noneMatch(v -> t.fit().use(v, c) > 0)).count();
            }
            assertTrue(unusable <= 0.05 * cards, b.set().code() + ": " + unusable + " of " + cards);
        }
    }

    /** From cards taken at random the deck is still by the rules, whatever there is: few vampires, few library cards, no more than one kind. */
    @Test
    void buildsFromAnyCards() {
        Random random = new Random(3);
        List<Integer> all = REGISTRY.cards().stream().map(p -> p.id()).sorted().toList();
        DeckMaker maker = new DeckMaker(new CardFit(REGISTRY));
        for (int i = 0; i < 60; i++) {
            int size = 1 + random.nextInt(110);
            List<Integer> pool = IntStream.range(0, size).mapToObj(k -> all.get(random.nextInt(all.size()))).toList();
            LimitedRules rules = LimitedRules.of(size);
            Deck deck = maker.build("D", pool, rules);
            long crypt = pool.stream().filter(c -> REGISTRY.get(c).traits().crypt()).count();
            assertEquals(Math.min(rules.crypt(), crypt), deck.crypt().size());
            assertEquals(Math.min(rules.library(), size - crypt), deck.library().size());
            if (crypt >= rules.crypt() && size - crypt >= rules.library()) {
                assertEquals(List.of(), rules.check(deck, pool));
            }
        }
    }

    /** Who holds Ventrue takes their card rather than one of a Discipline nobody has; who has no vampire at the end takes one. */
    @Test
    void picksWhatFits() {
        Product p = official("Jyhad");
        Drafter drafter = new Drafter(new CardFit(REGISTRY.withDraft()), p.expected(35), 77);
        List<Integer> ventrue = REGISTRY.cards().stream().filter(c -> c.traits().crypt() && c.traits().clans().equals(List.of("Ventrue")) && p.expected(1).containsKey(c.id())).map(c -> c.id()).limit(5).toList();
        int govern = REGISTRY.byName("Govern the Unaligned").id();
        int claws = REGISTRY.byName("Wolf Claws").id();
        assertEquals(govern, drafter.pick(ventrue, List.of(claws, govern), 0, 1));
        List<Integer> library = java.util.Collections.nCopies(75, claws);
        assertEquals(ventrue.getFirst(), drafter.pick(library, List.of(govern, ventrue.getFirst()), 0, 1));
        assertEquals(drafter.pick(ventrue, List.of(claws, govern), 0.9, 7), drafter.pick(ventrue, List.of(claws, govern), 0.9, 7), "its fancy is its own");
    }

    /** A small test of a set: the same whatever thread plays which draft, every card counted once, a game played again as it was, and a report of it. */
    @Test
    void aSmallTest() {
        ProductRuns t = new ProductRuns(official("SW"), REGISTRY, SMALL);
        List<ProductRuns.Run> runs = IntStream.rangeClosed(1, 6).parallel().mapToObj(n -> t.run(n, () -> true)).toList();
        ProductRuns other = new ProductRuns(official("SW"), REGISTRY, SMALL);
        for (int n : List.of(6, 2)) {
            assertEquals(runs.get(n - 1), other.run(n, () -> true));
        }
        for (ProductRuns.Run r : runs) {
            assertEquals(1, r.players().stream().filter(ProductRuns.Player::fancy).count());
            assertEquals(5 * 7 * 11, r.players().stream().mapToInt(p -> p.picks().size()).sum());
            assertEquals(2, r.results().size());
            assertTrue(r.players().stream().anyMatch(p -> !p.played().isEmpty()));
        }
        ProductRuns.Run r = runs.get(3);
        Event.Result x = r.results().getLast();
        assertEquals(x, t.again(r, x.round(), x.table()).result());
        assertNull(t.run(1, () -> false), "stopped");
        ProductReport report = ProductReport.of(t, runs);
        assertEquals(6 * 5 * 7 * 11, report.cards().stream().mapToInt(ProductReport.CardLine::opened).sum());
        assertEquals(6 * 5 * (t.rules().crypt() + t.rules().library()), report.cards().stream().mapToInt(ProductReport.CardLine::decked).sum());
        assertEquals(12, report.whole().games());
        assertEquals(0, report.whole().broken());
        assertTrue(report.cards().stream().allMatch(c -> c.place() >= 1 && c.place() <= 11));
    }

    /** The victory points a game of those who pick by judgement and those who pick anything, their decks built alike. */
    private static double[] against(String set, int runs, int each) {
        ProductRuns t = new ProductRuns(official(set), REGISTRY, new ProductRuns.Setup(10, each, 3, 12, true, DeckTrial.Bot.RULES, 1));
        Drafter drafter = new Drafter(t.fit(), t.product().expected(10 * each), each * t.product().size());
        DeckMaker maker = new DeckMaker(t.fit());
        double[][] all = IntStream.rangeClosed(1, runs).parallel().mapToObj(run -> {
            Random any = new Random(run);
            Draft d = t.draft(run, IntStream.range(0, 10).mapToObj(p -> List.<Integer>of()).toList());
            while (!d.over()) {
                for (int s = 0; s < 10; s++) {
                    List<Integer> pack = d.pack(s);
                    if (!pack.isEmpty()) {
                        d.pick(s, (s + run) % 2 == 0 ? drafter.pick(d.picks(s), pack, ProductRuns.STEADY_NOISE, run * 100L + s) : pack.get(any.nextInt(pack.size())));
                    }
                }
            }
            List<Deck> decks = IntStream.range(0, 10).mapToObj(p -> maker.build("P" + p, d.picks(p), t.rules())).toList();
            ProductRuns.Run r = t.play(run, d.picks(), decks, () -> true);
            double[] vp = new double[4];
            Event e = t.event(run, r.results());
            e.standings().forEach(s -> {
                vp[(s.player() + run) % 2] += s.vp() / 3 / 5;
                vp[2 + (s.player() + run) % 2] += s.wins() / 5.0;
            });
            return vp;
        }).toArray(double[][]::new);
        double[] out = new double[5];
        for (double[] v : all) {
            for (int i = 0; i < 4; i++) {
                out[i] += v[i] / runs;
            }
        }
        double mean = out[0] - out[1];
        out[4] = Math.sqrt(java.util.Arrays.stream(all).mapToDouble(v -> Math.pow(v[0] - v[1] - mean, 2)).sum() / (runs - 1) / runs);
        return out;
    }

    /** {@code -Ddraft.measure=Jyhad,Third -Ddraft.runs=200}: how much better than picks at random. */
    @Test
    @EnabledIfSystemProperty(named = "draft.measure", matches = ".+")
    void measure() {
        for (String set : System.getProperty("draft.measure").split(",")) {
            long begun = System.nanoTime();
            double[] r = against(set, Integer.getInteger("draft.runs", 100), Integer.getInteger("draft.each", 7));
            System.out.printf("AGAINST %-6s %.2f VP a game, picks at random %.2f (difference %.2f +- %.2f), wins in three games %.2f and %.2f, %.0f s%n", set, r[0], r[1], r[0] - r[1], 2 * r[4], r[2], r[3],
                    (System.nanoTime() - begun) / 1e9);
        }
    }

    /**
     * {@code -Ddraft.fit=<file>}: decks of cards picked at random and chosen only by whether they can be played, with what they scored: for the numbers of {@link CardWorth}. Each line is a
     * deck: the set, the points of victory a game, then for each feature its sum over the library cards by how much of the crypt can use them, or its mean over the crypt.
     */
    @Test
    @EnabledIfSystemProperty(named = "draft.fit", matches = ".+")
    void fit() throws Exception {
        int runs = Integer.getInteger("draft.runs", 100);
        try (PrintStream out = new PrintStream(System.getProperty("draft.fit"))) {
            for (OfficialBoosters b : OfficialBoosters.all()) {
                String set = b.set().code();
                ProductRuns t = new ProductRuns(official(set), REGISTRY, new ProductRuns.Setup(10, 7, 3, 12, true, DeckTrial.Bot.RULES, 5));
                CardFit flat = new CardFit(REGISTRY.withDraft(), c -> 1);
                DeckMaker maker = new DeckMaker(flat);
                IntStream.rangeClosed(1, runs).parallel().forEach(run -> {
                    Random any = new Random(run);
                    Draft d = t.draft(run, IntStream.range(0, 10).mapToObj(p -> List.<Integer>of()).toList());
                    while (!d.over()) {
                        for (int s = 0; s < 10; s++) {
                            List<Integer> pack = d.pack(s);
                            if (!pack.isEmpty()) {
                                d.pick(s, pack.get(any.nextInt(pack.size())));
                            }
                        }
                    }
                    List<Deck> decks = IntStream.range(0, 10).mapToObj(p -> maker.build("P" + p, d.picks(p), t.rules())).toList();
                    Event e = t.event(run, t.play(run, d.picks(), decks, () -> true).results());
                    e.standings().forEach(s -> {
                        Deck deck = decks.get(s.player());
                        double[] sum = new double[CardWorth.FEATURES.size()];
                        for (int c : deck.library()) {
                            double use = DeckMaker.played(deck.crypt().stream().mapToDouble(v -> flat.use(v, c)).average().orElse(0));
                            double[] f = CardWorth.features(flat.card(c));
                            for (int i = 0; i < sum.length; i++) {
                                sum[i] += use * f[i];
                            }
                        }
                        for (int c : deck.crypt()) {
                            double[] f = CardWorth.features(flat.card(c));
                            for (int i = 0; i < sum.length; i++) {
                                sum[i] += f[i];
                            }
                        }
                        StringBuilder line = new StringBuilder(set + "," + s.vp() / 3);
                        for (double x : sum) {
                            line.append(',').append(String.format(java.util.Locale.ROOT, "%.3f", x));
                        }
                        synchronized (out) {
                            out.println(line);
                        }
                    });
                });
                System.out.println("AGAINST " + set);
            }
        }
        System.out.println("AGAINST names " + String.join(",", CardWorth.FEATURES));
    }
}
