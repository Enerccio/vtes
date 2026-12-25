package com.github.enerccio.vtes.bots.draft;

import com.github.enerccio.vtes.bots.BotGamesTest;
import com.github.enerccio.vtes.bots.DeckTrial;
import com.github.enerccio.vtes.bots.draft.ProductReport.CardLine;
import com.github.enerccio.vtes.bots.draft.ProductReport.Group;
import com.github.enerccio.vtes.bots.draft.ProductReport.Verdict;
import com.github.enerccio.vtes.bots.event.Event;
import com.github.enerccio.vtes.cards.Discipline;
import com.github.enerccio.vtes.dsl.ir.Ir;
import com.github.enerccio.vtes.engine.CardRegistry;
import com.github.enerccio.vtes.engine.draft.Boosters;
import com.github.enerccio.vtes.engine.draft.Boosters.Place;
import com.github.enerccio.vtes.engine.draft.Boosters.Weighted;
import com.github.enerccio.vtes.engine.draft.Draft;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The report of made-up runs, against numbers worked out by hand. */
class ProductReportTest {

    private static final CardRegistry REGISTRY = BotGamesTest.REGISTRY;

    private static int id(String name) {
        return REGISTRY.byName(name).id();
    }

    private static final int DOLL = id("Blood Doll");
    private static final int GOVERN = id("Govern the Unaligned"); // Dominate
    private static final int CLAWS = id("Wolf Claws"); // Protean
    private static final int VENTRUE = REGISTRY.cards().stream().filter(p -> p.traits().crypt() && p.traits().clans().equals(List.of("Ventrue")) && has(p, Discipline.DOMINATE)
            && !has(p, Discipline.PROTEAN)).findFirst().orElseThrow().id();

    private static boolean has(Ir.CardProgram p, Discipline d) {
        return p.traits().disciplines().stream().flatMap(List::stream).anyMatch(x -> x.discipline() == d);
    }

    /** Every booster has a Blood Doll, a Govern the Unaligned, a Wolf Claws and a Ventrue. */
    private static ProductRuns test(int players, long seed) {
        Boosters b = new Boosters("Four cards", IntStream.of(DOLL, GOVERN, CLAWS, VENTRUE).mapToObj(c -> new Place(1, List.of(new Weighted(c, 1)), 1, 1, List.of())).toList());
        return new ProductRuns(b, REGISTRY, new ProductRuns.Setup(players, 1, 2, 12, false, DeckTrial.Bot.RULES, seed));
    }

    /**
     * A run with decks and points as wanted.
     *
     * @param library of each player
     * @param vps     of each player in every round
     */
    private static ProductRuns.Run run(ProductRuns t, int number, List<List<Integer>> library, double[] vps, boolean[] fancy) {
        int n = library.size();
        Draft d = t.draft(number, IntStream.range(0, n).mapToObj(p -> List.<Integer>of()).toList());
        while (!d.over()) {
            for (int s = 0; s < n; s++) {
                if (!d.pack(s).isEmpty()) {
                    d.pick(s, d.pack(s).getFirst()); // the Blood Doll first, the Ventrue last
                }
            }
        }
        Event e = t.event(number, List.of());
        List<Integer> ousts = new ArrayList<>();
        while (e.round() <= 2 && !e.open().isEmpty()) {
            for (Event.Table x : e.open()) {
                e.played(new Event.Result(x.round(), x.table(), x.seats().stream().map(p -> vps[p]).toList(), x.round() == 1 ? Event.End.OVER : Event.End.TIME, x.round() == 1 ? 30 : 60));
                ousts.add(x.round() == 1 ? 4 : 1);
            }
        }
        List<ProductRuns.Player> players = IntStream.range(0, n).mapToObj(p -> new ProductRuns.Player(fancy != null && fancy[p], d.picks(p), List.of(VENTRUE), library.get(p),
                library.get(p).contains(DOLL) ? Map.of(DOLL, 1) : Map.of())).toList();
        return new ProductRuns.Run(number, players, e.results(), ousts);
    }

    private static CardLine line(ProductReport r, int card) {
        return r.cards().stream().filter(c -> c.card() == card).findFirst().orElseThrow();
    }

    /**
     * Two runs of five players, the first two of whom have a Blood Doll in their deck. They score 3, 1 and 3, 2, the others 1, 0, 0 and 0, 0, 0: 9/4 against 1/6 on average, which is 25/12
     * apart. The first run's part in that is (3 + 1 - 2 * 9/4) / 4 - (1 - 3 * 1/6) / 6 = -5/24, the second's 5/24, so the error is the root of 2 * (5/24)^2 * 2/1 = 5/12.
     */
    @Test
    void worksOutTheNumbers() {
        ProductRuns t = test(5, 1);
        List<List<Integer>> library = List.of(List.of(DOLL, GOVERN), List.of(DOLL, CLAWS), List.of(GOVERN, CLAWS), List.of(GOVERN), List.of(GOVERN));
        ProductReport r = ProductReport.of(t, List.of(run(t, 2, library, new double[]{3, 2, 0, 0, 0}, null), run(t, 1, library, new double[]{3, 1, 1, 0, 0}, null)));
        assertEquals(2, r.runs());
        CardLine doll = line(r, DOLL);
        assertEquals(10, doll.opened());
        assertEquals(4, doll.decked());
        assertEquals(1.0, doll.place(), 1e-9);
        assertEquals(0.5, doll.played(), 1e-9, "in one of two games");
        assertEquals(4.0, line(r, VENTRUE).place(), 1e-9);
        assertEquals(0, line(r, VENTRUE).score().without(), "everybody has it");
        assertEquals(4, doll.score().with());
        assertEquals(6, doll.score().without());
        assertEquals(25 / 12.0, doll.score().value(), 1e-9);
        assertEquals(5 / 12.0, doll.score().error(), 1e-9);
        assertEquals(12.706 * 5 / 12, doll.score().margin(), 1e-3, "one freedom");
        assertEquals(Verdict.UNKNOWN, doll.score().verdict(), "far too few games");
        assertEquals(0, r.tested());

        Group ventrue = r.clans().getFirst();
        assertEquals("Ventrue", ventrue.name());
        assertEquals(1.0, ventrue.part());
        Group dominate = r.disciplines().stream().filter(g -> g.name().equals("Dominate")).findFirst().orElseThrow();
        assertEquals(0.8, dominate.cards(), 1e-9, "four of five decks have one Govern the Unaligned");
        assertFalse(dominate.few());
        assertTrue(r.disciplines().stream().noneMatch(g -> g.name().equals("Protean")), "nobody in a crypt has it");

        ProductReport.Whole w = r.whole();
        assertEquals(1, w.crypt());
        assertEquals(5, w.library());
        assertEquals(11, w.recursions());
        assertEquals(4, w.games());
        assertEquals(1.0, w.few().value(), "nobody has five cards");
        assertEquals(0.4, w.unusable().value(), 1e-9, "a Wolf Claws in two of five decks");
        assertEquals((30 / 5.0 + 60 / 5.0) / 2, w.rounds().value(), 1e-9);
        assertEquals(2.5, w.ousts().value(), 1e-9);
        assertEquals(0.5, w.time().value(), 1e-9);
        assertEquals(0, w.time().margin(), 1e-9);
        assertEquals(0, w.broken());
    }

    /** A card that only those who pick by fancy have: they score less, but among themselves it makes no difference. */
    @Test
    void fancyIsComparedWithFancy() {
        ProductRuns t = test(5, 1);
        List<List<Integer>> library = List.of(List.of(DOLL), List.of(GOVERN), List.of(GOVERN), List.of(GOVERN), List.of(GOVERN));
        boolean[] fancy = {true, true, false, false, false};
        ProductReport r = ProductReport.of(t, List.of(run(t, 1, library, new double[]{0, 0, 2, 1, 2}, fancy)));
        assertEquals(0, line(r, DOLL).score().value(), 1e-9);
    }

    /** Sixty drafts in which a Blood Doll is worth a point and a half, a Govern the Unaligned nothing: the one is found, the other isn't, and a second version of the product shows the change. */
    @Test
    void findsWhatIsThere() {
        ProductReport with = many(1.5);
        assertEquals(Verdict.BETTER, line(with, DOLL).score().verdict());
        assertEquals(1.5, line(with, DOLL).score().value(), line(with, DOLL).score().margin() + 0.2);
        assertEquals(Verdict.UNCLEAR, line(with, GOVERN).score().verdict());
        ProductReport without = many(0);
        assertEquals(Verdict.UNCLEAR, line(without, DOLL).score().verdict());
        ProductReport.Comparison c = ProductReport.compare(without, with, true);
        assertTrue(c.paired());
        ProductReport.Change doll = c.cards().stream().filter(x -> x.card() == DOLL).findFirst().orElseThrow().score();
        assertTrue(doll.clear() && doll.change() > 0.8, doll.toString());
        assertFalse(c.cards().stream().filter(x -> x.card() == GOVERN).findFirst().orElseThrow().score().clear());
        assertNull(c.cards().stream().filter(x -> x.card() == VENTRUE).findFirst().orElseThrow().score(), "everybody has it");
        assertFalse(c.rounds().clear());
        assertEquals(0, c.rounds().change(), 1e-9);
    }

    private static ProductReport many(double worth) {
        ProductRuns t = test(5, 1);
        Random random = new Random(4);
        List<ProductRuns.Run> runs = new ArrayList<>();
        for (int i = 1; i <= 60; i++) {
            List<List<Integer>> library = new ArrayList<>();
            double[] vps = new double[5];
            for (int p = 0; p < 5; p++) {
                List<Integer> of = new ArrayList<>(List.of(CLAWS));
                if (random.nextBoolean()) {
                    of.add(DOLL);
                }
                if (random.nextBoolean()) {
                    of.add(GOVERN);
                }
                library.add(of);
                vps[p] = Math.round(2 * (1 + random.nextGaussian() / 2 + (of.contains(DOLL) ? worth : 0))) / 2.0;
            }
            runs.add(run(t, i, library, vps, null));
        }
        return ProductReport.of(t, runs);
    }

    /** Of many cards by luck alone hardly any is called clear, though one in twenty is beyond its margin; what is far off is. */
    @Test
    void manyComparisonsAtOnce() {
        assertArrayEquals(new boolean[]{true, false, true, false}, ProductReport.clear(new double[]{0.001, 0.04, 0.02, 0.9})); // up to 0.0125, 0.025, 0.0375 and 0.05
        assertArrayEquals(new boolean[]{true, true, true}, ProductReport.clear(new double[]{0.04, 0.045, 0.049}), "the last one carries those before it");
        assertArrayEquals(new boolean[0], ProductReport.clear(new double[0]));
        Random random = new Random(1);
        int alone = 0;
        int marked = 0;
        for (int i = 0; i < 200; i++) {
            double[] luck = IntStream.range(0, 300).mapToDouble(x -> ProductReport.chance(random.nextGaussian(), 5000)).toArray();
            alone += (int) java.util.Arrays.stream(luck).filter(x -> x < 0.05).count();
            for (boolean c : ProductReport.clear(luck)) {
                marked += c ? 1 : 0;
            }
        }
        assertEquals(15, alone / 200.0, 1);
        assertTrue(marked < 30, marked + " in 200 reports of 300 cards");
        // Student's distribution, from tables
        assertEquals(2.228, ProductReport.critical(10), 0.003);
        assertEquals(2.045, ProductReport.critical(29), 0.001);
        assertEquals(0.05, ProductReport.chance(2.228, 10), 0.003);
        assertEquals(0.01, ProductReport.chance(-2.756, 29), 0.0005);
    }
}
