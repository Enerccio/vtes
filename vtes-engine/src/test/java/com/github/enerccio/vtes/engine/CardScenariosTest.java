package com.github.enerccio.vtes.engine;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Milestone 1 cards played through the kernel. */
class CardScenariosTest {

    /** Govern the Unaligned [dom]: a +2 bleed action; the blood cost is paid when the action succeeds (p. 25). */
    @Test
    void governBleeds() {
        Scenario s = Scenario.table("Anna", "Bob");
        int ayelech = s.ready("Anna", "Ayelech", 3);
        int govern = s.card("Anna", "Govern the Unaligned", Zone.HAND);
        s.turn("Anna", Phase.MINION).run("Anna: Ayelech plays Govern the Unaligned [dom]");
        assertEquals(27, s.pool("Bob"));
        assertEquals(2, s.c(ayelech).counters());
        assertEquals(Zone.ASH_HEAP, s.c(govern).zone());
        assertEquals("Anna", s.edge());
    }

    /** Govern the Unaligned [DOM]: +1 stealth, 3 blood to a younger vampire chosen and kept hidden (LSJ 20010108). */
    @Test
    void governAddsBlood() {
        Scenario s = Scenario.table("Anna", "Bob");
        int ayelech = s.ready("Anna", "Ayelech", 3);
        int lauren = s.uncontrolled("Anna", "Lauren", 0);
        s.uncontrolled("Anna", "Catalina Vega", 0); // capacity 8: not younger than Ayelech (7)
        s.ready("Bob", "Tamoszius", 3);
        s.hand("Anna", "Govern the Unaligned");
        s.turn("Anna", Phase.MINION).answer("Anna: Ayelech plays Govern the Unaligned [DOM]");
        assertEquals(java.util.List.of("Lauren"), s.labels());
        s.run("Anna: Lauren", "Bob: Tamoszius blocks");
        assertEquals(3, s.c(lauren).counters());
        assertEquals(2, s.c(ayelech).counters());
        assertTrue(s.g.log().contains("Tamoszius fails to block"));
        assertTrue(s.g.log().stream().noneMatch(l -> l.contains("Lauren")), "the target stays hidden");
    }

    /** A blocked action's card is burned and its cost is not paid (p. 26). */
    @Test
    void blockedActionCard() {
        Scenario s = Scenario.table("Anna", "Bob");
        int ayelech = s.ready("Anna", "Ayelech", 3);
        s.ready("Bob", "Tamoszius", 3);
        int govern = s.card("Anna", "Govern the Unaligned", Zone.HAND);
        s.turn("Anna", Phase.MINION).run("Anna: Ayelech plays Govern the Unaligned [dom]", "Bob: Tamoszius blocks");
        assertEquals(Zone.ASH_HEAP, s.c(govern).zone());
        assertEquals(2, s.c(ayelech).counters(), "1 damage mended; Govern's blood cost not paid");
        assertEquals(30, s.pool("Bob"));
    }

    /** Enchant Kindred [pre]: a +1 bleed action. */
    @Test
    void enchantKindredBleeds() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Tamoszius", 3);
        s.hand("Anna", "Enchant Kindred");
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius plays Enchant Kindred [pre]");
        assertEquals(28, s.pool("Bob"));
    }

    /** Equip from hand: +1 stealth, cost paid on success, the card goes on the minion (p. 21); Sport Bike's +1 intercept. */
    @Test
    void equipSportBike() {
        Scenario s = Scenario.table("Anna", "Bob");
        int ayelech = s.ready("Anna", "Ayelech", 3);
        s.ready("Bob", "Tamoszius", 3);
        int bike = s.card("Anna", "Sport Bike", Zone.HAND);
        s.turn("Anna", Phase.MINION).run("Anna: Ayelech equips with Sport Bike", "Bob: Tamoszius blocks");
        assertEquals(ayelech, s.c(bike).host());
        assertEquals(29, s.pool("Anna"));
        assertEquals(1, s.g.intercept(ayelech));
    }

    /** Magic of the Smith: search the library for an equipment and equip with it, its cost applying as normal. */
    @Test
    void magicOfTheSmith() {
        Scenario s = Scenario.table("Anna", "Bob");
        int ayelech = s.ready("Anna", "Ayelech", 3);
        s.hand("Anna", "Magic of the Smith");
        s.library("Anna", "Bonding");
        int bike = s.card("Anna", "Sport Bike", Zone.LIBRARY);
        s.turn("Anna", Phase.MINION).run("Anna: Ayelech plays Magic of the Smith [tha]", "Anna: Sport Bike");
        assertEquals(ayelech, s.c(bike).host());
        assertEquals(2, s.c(ayelech).counters());
        assertEquals(29, s.pool("Anna"));
    }

    /** Pentex(TM) Subversion: a master card put on a minion, which then cannot block. */
    @Test
    void pentexStopsBlocks() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Ayelech", 3);
        int tamoszius = s.ready("Bob", "Tamoszius", 3);
        int pentex = s.card("Anna", "Pentex(TM) Subversion", Zone.HAND);
        s.turn("Anna", Phase.MASTER).run("Anna: play Pentex(TM) Subversion", "Anna: Tamoszius", "Anna: Ayelech bleeds Bob");
        assertEquals(tamoszius, s.c(pentex).host());
        assertEquals(28, s.pool("Anna"));
        assertTrue(s.asked("Bob", "action.block").isEmpty());
        assertEquals(29, s.pool("Bob"));
    }

    /**
     * Villein, a trifle: the first trifle gives one more master phase action, later ones don't (p. 9). Villein costs +1
     * pool to play on a vampire that already has one.
     */
    @Test
    void villeinTrifles() {
        Scenario s = Scenario.table("Anna", "Bob");
        int ayelech = s.ready("Anna", "Ayelech", 7);
        s.hand("Anna", "Villein", "Villein", "Misdirection");
        s.turn("Anna", Phase.MASTER).run("Anna: play Villein", "Anna: Ayelech", "Anna: 2",
                "Anna: play Villein", "Anna: Ayelech", "Anna: 2");
        assertEquals(33, s.pool("Anna"));
        assertEquals(3, s.c(ayelech).counters());
        assertEquals(2, s.c(ayelech).attached().size());
        assertEquals(2, s.asked("Anna", "master").size(), "the second trifle gives no more action");
    }

    /** A location stays in play (p. 9). */
    @Test
    void locationStaysInPlay() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Tamoszius", 3);
        int museum = s.card("Anna", "Art Museum", Zone.HAND);
        s.turn("Anna", Phase.MASTER).run("Anna: play Art Museum");
        assertEquals(Zone.IN_PLAY, s.c(museum).zone());
        assertEquals(28, s.pool("Anna"));
    }

    /** Misdirection locks a minion, any Methuselah's. */
    @Test
    void misdirection() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Ayelech", 3);
        int tamoszius = s.ready("Bob", "Tamoszius", 3);
        s.hand("Anna", "Misdirection");
        s.turn("Anna", Phase.MASTER).run("Anna: play Misdirection", "Anna: Tamoszius");
        assertTrue(s.c(tamoszius).locked());
        assertFalse(s.labels().isEmpty());
    }
}
