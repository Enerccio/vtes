package com.github.enerccio.vtes.bots;

import com.github.enerccio.vtes.cards.Discipline;
import com.github.enerccio.vtes.dsl.ir.Ir;
import com.github.enerccio.vtes.engine.CardRegistry;
import com.github.enerccio.vtes.engine.draft.CardStock;
import com.github.enerccio.vtes.engine.draft.OfficialBoosters;
import com.github.enerccio.vtes.engine.draft.Product;
import com.github.enerccio.vtes.engine.draft.ProductPlan;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** What is said of a product before anybody opens it. */
class ProductCheckTest {

    private static final CardRegistry REGISTRY = BotGamesTest.REGISTRY;
    private static final CardStock STOCK = new CardStock(REGISTRY);

    private static int id(String name) {
        return REGISTRY.byName(name).id();
    }

    @Test
    void aCubeThatIsTooSmallSaysSo() {
        Map<Integer, Integer> cards = new TreeMap<>(Map.of(id("Govern the Unaligned"), 60, id("Blood Doll"), 30, id("Majesty"), 5));
        REGISTRY.cards().stream().filter(p -> p.traits().crypt() && p.traits().clans().equals(List.of("Ventrue")) && !p.traits().advanced()).limit(15).forEach(p -> cards.put(p.id(), 1));
        ProductPlan plan = ProductPlan.cube(cards, 11);
        ProductCheck c = ProductCheck.of(plan.product("Small", STOCK), REGISTRY, 5, 3, false);
        assertEquals(List.of("There are cards for 10 boosters; 5 players with 3 each need 15."), c.warnings());
        c = ProductCheck.of(plan.product("Small", STOCK), REGISTRY, 3, 3, false);
        assertEquals(9, c.needed());
        assertEquals(3, c.rules().crypt());
        assertEquals(99 / 3.0 * 15 / 110, c.crypt(), 1e-6);
        assertEquals("Ventrue", c.clans().getFirst().name());
        assertEquals(0, c.clans().getFirst().different(), "no card of the cube asks for a Ventrue");
        assertEquals(1, c.disciplines().stream().filter(u -> u.name().equals("Dominate")).findFirst().orElseThrow().different());
        assertEquals(List.of(), c.warnings());
        assertEquals(List.of(), c.nobody().stream().map(n -> n.card().name()).toList());
    }

    /** A card of another clan is of use in a draft when its draft effect is. */
    @Test
    void draftEffectsCountWhenTheyAreAskedFor() {
        Product third = OfficialBoosters.of("Third").plan().product("Third Edition", STOCK);
        ProductCheck plain = ProductCheck.of(third, REGISTRY, 5, 6, false);
        ProductCheck draft = ProductCheck.of(third, REGISTRY, 5, 6, true);
        assertEquals(18, plain.crypt(), 1e-6);
        assertEquals(6, plain.rules().crypt());
        assertTrue(draft.nobody().size() <= plain.nobody().size());

        // cards that ask for a Discipline no vampire of the cube has
        Map<Integer, Integer> cards = new TreeMap<>();
        REGISTRY.cards().stream().filter(p -> p.traits().crypt() && p.traits().clans().equals(List.of("Ventrue")) && !p.traits().advanced()).limit(15).forEach(p -> cards.put(p.id(), 1));
        REGISTRY.cards().stream().filter(p -> p.draft() != null).forEach(p -> cards.put(p.id(), 1));
        Product cube = ProductPlan.cube(cards, 11).product("Cube", STOCK);
        List<String> without = ProductCheck.of(cube, REGISTRY, 4, 4, false).nobody().stream().map(ProductCheck.Nobody::card).map(Ir.CardProgram::name).toList();
        List<String> with = ProductCheck.of(cube, REGISTRY, 4, 4, true).nobody().stream().map(ProductCheck.Nobody::card).map(Ir.CardProgram::name).toList();
        assertTrue(with.size() < without.size() && without.containsAll(with), without.size() + " and " + with.size());
    }

    /** What another card may give is named, and is no reason to leave the card out. */
    @Test
    void aCardThatNeedsAnotherIsNamedWithIt() {
        Map<Integer, Integer> cards = new TreeMap<>(Map.of(id("Majesty"), 5, id("Presence"), 5));
        REGISTRY.cards().stream().filter(p -> p.traits().crypt() && p.traits().clans().equals(List.of("Nosferatu")) && !p.traits().advanced()
                && p.traits().disciplines().stream().flatMap(List::stream).noneMatch(d -> d.discipline() == Discipline.PRESENCE)).limit(8).forEach(p -> cards.put(p.id(), 1));
        List<ProductCheck.Nobody> nobody = ProductCheck.of(ProductPlan.cube(cards, 9).product("Cube", STOCK), REGISTRY, 2, 1, false).nobody();
        assertEquals(List.of("Majesty"), nobody.stream().map(n -> n.card().name()).toList());
        assertEquals(List.of("Presence"), nobody.getFirst().helpers());
    }
}
