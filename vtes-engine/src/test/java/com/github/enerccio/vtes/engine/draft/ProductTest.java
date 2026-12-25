package com.github.enerccio.vtes.engine.draft;

import com.github.enerccio.vtes.cards.CardType;
import com.github.enerccio.vtes.dsl.CardScripts;
import com.github.enerccio.vtes.engine.CardSets;
import com.github.enerccio.vtes.engine.CardRegistry;
import com.github.enerccio.vtes.engine.Rarity;
import com.github.enerccio.vtes.engine.draft.Boosters.Place;
import com.github.enerccio.vtes.engine.draft.Boosters.Weighted;
import com.github.enerccio.vtes.engine.draft.ProductPlan.Pool;
import com.github.enerccio.vtes.engine.draft.ProductPlan.Slot;
import com.github.enerccio.vtes.scripts.CardScriptSources;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** What is opened for a draft: cubes, boosters by slots, and those of the official sets. */
class ProductTest {

    private static final CardRegistry REGISTRY = registry();
    private static final CardStock STOCK = new CardStock(REGISTRY);

    private static CardRegistry registry() {
        CardScripts.Result r = CardScripts.compileCardFiles(CardScriptSources.load(), null);
        assertTrue(r.ok(), () -> r.errors().toString());
        return new CardRegistry(r.scripts());
    }

    private static Map<Integer, Integer> count(List<List<Integer>> boosters) {
        Map<Integer, Integer> n = new TreeMap<>();
        boosters.forEach(b -> b.forEach(c -> n.merge(c, 1, Integer::sum)));
        return n;
    }

    private static Map<Integer, Integer> cards(int from, int different, int copies) {
        return IntStream.range(from, from + different).boxed().collect(Collectors.toMap(i -> i, i -> copies));
    }

    @Test
    void aCubeIsDealtWithoutReplacement() {
        Cube cube = new Cube("Cube", 11, 0, cards(200_001, 60, 1), cards(100_001, 120, 3));
        assertEquals(420, cube.cards());
        assertEquals(38, cube.most());
        List<List<Integer>> all = cube.open(38, 7);
        assertTrue(all.stream().allMatch(b -> b.size() == 11));
        count(all).forEach((card, n) -> assertTrue(n <= (card >= 200_000 ? 1 : 3), card + ": " + n));
        assertEquals(all, cube.open(38, 7));
        assertEquals(all.subList(0, 5), cube.open(5, 7), "what is opened later changes nothing");
        assertNotEquals(all, cube.open(38, 8));
        assertEquals("Cube has cards for 38 boosters of 11, not for 39.", assertThrows(IllegalArgumentException.class, () -> cube.open(39, 7)).getMessage());
        assertEquals(418, cube.expected(38).values().stream().mapToDouble(d -> d).sum(), 1e-6);
        assertEquals(2, cube.table(3, 2, 7).get(1).size());
        assertEquals(all.subList(2, 4), cube.table(3, 2, 7).get(1));
    }

    /** The numbers themselves: another machine, or a later version, has to open the same. */
    @Test
    void aSeedIsTheSameEverywhere() {
        assertEquals(List.of(List.of(9, 8, 2), List.of(7, 1, 6)), new Cube("", 3, 0, Map.of(), cards(1, 9, 1)).open(2, 1));
        assertEquals(List.of(List.of(3, 1), List.of(1, 3)), new Boosters("", List.of(new Place(2, List.of(new Weighted(1, 5), new Weighted(2, 1), new Weighted(3, 2)), 1, 1, List.of()))).open(2, 1));
    }

    @Test
    void aCubeCanGiveEachBoosterItsCrypt() {
        Cube cube = new Cube("Cube", 11, 3, cards(200_001, 50, 1), cards(100_001, 300, 1));
        assertEquals(16, cube.most());
        for (List<Integer> b : cube.open(16, 3)) {
            assertEquals(3, b.stream().filter(c -> c > 200_000).count());
        }
        assertThrows(IllegalArgumentException.class, () -> new Cube("", 5, 6, Map.of(), Map.of()));
    }

    @Test
    void weightsAndChancesComeOutAsTheyShould() {
        Boosters b = new Boosters("", List.of(new Place(1, List.of(new Weighted(1, 1), new Weighted(2, 3)), 1, 1, List.of()),
                new Place(1, List.of(new Weighted(8, 1)), 1, 8, List.of(new Weighted(9, 1))), new Place(1, List.of(new Weighted(10, 1)), 1, 4, List.of())));
        List<List<Integer>> all = b.open(40_000, 11);
        Map<Integer, Integer> n = count(all);
        b.expected(40_000).forEach((card, expected) -> assertEquals(expected, n.get(card), 4 * Math.sqrt(expected), "card " + card));
        assertEquals(30_000, b.expected(40_000).get(2), 1e-6);
        assertEquals(5_000, b.expected(40_000).get(8), 1e-6);
        assertEquals(10_000, all.stream().filter(x -> x.size() == 3).count(), 400);
    }

    @Test
    void aCardIsTwiceInABoosterOnlyWhenItHasToBe() {
        List<Weighted> five = IntStream.rangeClosed(1, 5).mapToObj(i -> new Weighted(i, i)).toList();
        for (List<Integer> b : new Boosters("", List.of(new Place(3, five, 1, 1, List.of()), new Place(2, five, 1, 1, List.of()))).open(200, 5)) {
            assertEquals(5, new HashSet<>(b).size());
        }
        for (List<Integer> b : new Boosters("", List.of(new Place(7, five, 1, 1, List.of()))).open(50, 5)) {
            assertEquals(5, new HashSet<>(b).size());
            assertEquals(7, b.size());
        }
    }

    @Test
    void aSlotIsFilledFromWhatItAsksFor() {
        ProductPlan plan = ProductPlan.boosters(List.of());
        assertEquals(100, plan.cards(Pool.set("CE", Rarity.VAMPIRE), STOCK).size());
        assertEquals(84, plan.cards(Pool.set("SW", Rarity.COMMON).only(false), STOCK).size());
        assertEquals(66, plan.cards(Pool.set("SW").only(true), STOCK).stream().filter(w -> !CardSets.sheets(w.card(), "SW").isEmpty()).count());
        assertTrue(plan.cards(Pool.set("CE").of(CardType.MASTER), STOCK).stream().allMatch(w -> REGISTRY.get(w.card()).traits().types().contains(CardType.MASTER)));
        // Ancient Hearts: 25 uncommon cards five times on the sheet and one once, 37 rare ones twice
        Map<Integer, Integer> sheet = plan.cards(Pool.set("AH", Rarity.UNCOMMON, Rarity.RARE), STOCK).stream().collect(Collectors.toMap(Weighted::card, Weighted::weight));
        assertEquals(63, sheet.size());
        assertEquals(2 * 200, sheet.values().stream().mapToInt(w -> w).sum());
        // Ebony Kingdom has Aye and Orun half as often as another common card
        assertEquals(List.of(1, 2), plan.cards(Pool.set("EK", Rarity.COMMON), STOCK).stream().map(Weighted::weight).distinct().sorted().toList());
    }

    @Test
    void aRarityCanBeAnotherOneInTheProduct() {
        List<Integer> commons = ProductPlan.boosters(List.of()).cards(Pool.set("Gehenna", Rarity.COMMON), STOCK).stream().map(Weighted::card).toList();
        ProductPlan plan = ProductPlan.boosters(List.of()).withRarities(Map.of(commons.get(0), Optional.of(Rarity.RARE), commons.get(1), Optional.empty()));
        assertEquals(commons.subList(2, commons.size()), plan.cards(Pool.set("Gehenna", Rarity.COMMON), STOCK).stream().map(Weighted::card).toList());
        assertTrue(plan.cards(Pool.set("Gehenna", Rarity.RARE), STOCK).stream().anyMatch(w -> w.card() == commons.getFirst()));
        assertTrue(plan.cards(Pool.set("Gehenna"), STOCK).stream().anyMatch(w -> w.card() == commons.get(1)), "without a rarity asked for it is there");

        // the product's own cards by the rarity they have here, or in their last set
        plan = plan.withCards(Map.of(commons.get(0), 1, commons.get(2), 4));
        assertEquals(List.of(new Weighted(commons.get(0), 1)), plan.cards(Pool.product(Rarity.RARE), STOCK));
        assertEquals(List.of(new Weighted(commons.get(2), 4)), plan.cards(Pool.product(Rarity.COMMON), STOCK));
    }

    @Test
    void customSetsAreSetsToo() {
        Map<Integer, Rarity> cards = new LinkedHashMap<>();
        cards.put(100_001, Rarity.COMMON);
        cards.put(100_002, null);
        CardStock stock = new CardStock(REGISTRY, Map.of("some-uuid", cards));
        ProductPlan plan = ProductPlan.boosters(List.of(new Slot(1, Pool.set("some-uuid", Rarity.COMMON))));
        assertEquals(List.of(List.of(100_001)), plan.product("", stock).open(1, 1));
        assertEquals(2, plan.cards(Pool.set("some-uuid"), stock).size());
        assertEquals(List.of("Slot 1: its set is not there any more, or you may not see it."), plan.problems(STOCK));
    }

    @Test
    void whatCantBeOpenedSaysWhy() {
        assertEquals(List.of("The cube has no cards yet."), ProductPlan.cube(Map.of(), 11).problems(STOCK));
        assertEquals(List.of("There are not cards enough for one booster."), ProductPlan.cube(Map.of(100_001, 3), 11).problems(STOCK));
        assertEquals(List.of("A booster needs a slot."), ProductPlan.boosters(List.of()).problems(STOCK));
        assertEquals(List.of("Slot 1: no card fits what it asks for."), ProductPlan.boosters(List.of(new Slot(1, Pool.set("V5", Rarity.RARE)))).problems(STOCK));
        assertEquals("A booster needs a slot.", assertThrows(IllegalArgumentException.class, () -> ProductPlan.boosters(List.of()).product("", STOCK)).getMessage());
    }

    @Test
    void everyOfficialSetWithRaritiesHasItsBoosters() {
        assertEquals(CardSets.cards().stream().flatMap(c -> CardSets.of(c.id()).stream().filter(s -> !CardSets.sheets(c.id(), s).isEmpty())).collect(Collectors.toSet()),
                OfficialBoosters.all().stream().map(b -> b.set().code()).collect(Collectors.toSet()));
        Map<String, Integer> sizes = Map.of("Jyhad", 19, "VTES", 19, "DS", 15, "AH", 12, "Sabbat", 28, "NoR", 10);
        Map<String, Integer> missing = new HashMap<>();
        for (OfficialBoosters b : OfficialBoosters.all()) {
            String set = b.set().code();
            assertEquals(List.of(), b.plan().problems(STOCK), set);
            Product p = b.plan().product(b.set().name(), STOCK);
            assertEquals(sizes.getOrDefault(set, 11), p.size(), set);
            List<List<Integer>> opened = p.open(36, 1);
            assertTrue(opened.stream().flatMap(List::stream).allMatch(c -> !CardSets.sheets(c, set).isEmpty()), set);
            assertTrue(opened.stream().allMatch(x -> x.stream().anyMatch(c -> CardSets.card(c).crypt()) || !b.inside().contains("vampire")), set);
            // every card of its sheets can come
            assertEquals(CardSets.cards().stream().filter(c -> !CardSets.sheets(c.id(), set).isEmpty()).count(), b.plan().all(STOCK).size() + b.plan().missing(STOCK).size(), set);
            if (!b.plan().missing(STOCK).isEmpty()) {
                missing.put(set, b.plan().missing(STOCK).size());
            }
            assertEquals(b.guess(), List.of("DM", "TU", "AU").contains(set), set);
        }
        assertEquals(Map.of("Jyhad", 3, "VTES", 2, "DS", 2, "CE", 1, "KoT", 1), missing);
        assertEquals("7 common, 3 uncommon, 1 rare", OfficialBoosters.of("LoB").inside());
        assertEquals("6 common, 4 vampire, 2 uncommon or rare", OfficialBoosters.of("AH").inside());
        assertEquals("5 common library, 1 common crypt, 2 uncommon crypt, 2 uncommon library, 1 rare", OfficialBoosters.of("SW").inside());
    }

    /** "On average, you'll get one reprint rare from every four packs you open" (the set's page). */
    @Test
    void aRareCardOfBloodlinesComesOnceInFourBoostersOfLegaciesOfBlood() {
        Slot rare = OfficialBoosters.of("LoB").plan().slots().getLast();
        assertEquals(50, rare.pool().cards().size());
        assertEquals(50, rare.otherwise().cards().size());
        List<List<Integer>> all = OfficialBoosters.of("LoB").plan().product("", STOCK).open(4_000, 2);
        assertEquals(1_000, all.stream().filter(b -> rare.pool().cards().containsKey(b.getLast())).count(), 110);
    }

    /** VEKN tournament rules, 7.2.2. */
    @Test
    void theLeastNumbersOfLimitedPlay() {
        assertEquals(new LimitedRules(1, 1, 5, 11), LimitedRules.of(11));
        assertEquals(new LimitedRules(2, 2, 10, 5), LimitedRules.of(22));
        assertEquals(new LimitedRules(3, 3, 15, 3), LimitedRules.of(33));
        assertEquals(new LimitedRules(4, 4, 20, 2), LimitedRules.of(44));
        assertEquals(new LimitedRules(7, 7, 35, 1), LimitedRules.of(76), "four boosters of 19 cards");
        assertEquals(new LimitedRules(9, 9, 40, 0), LimitedRules.of(99));
        assertEquals(new LimitedRules(14, 12, 40, 0), LimitedRules.of(150));
    }
}
