package com.github.enerccio.vtes.engine;

import org.junit.jupiter.api.Test;

import static com.github.enerccio.vtes.engine.RulingsTest.log;
import static com.github.enerccio.vtes.engine.RulingsTest.offeredAnywhere;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The torpor actions, diablerie and the blood hunt (Rulebook pp. 22-23, 34-35). */
class TorporTest {

    /** Leave torpor: 2 blood paid on success, +1 stealth, to the ready region, still locked from acting (p. 23). */
    @Test
    void leaveTorpor() {
        Scenario s = Scenario.table("Anna", "Bob");
        int ayelech = s.torpor("Anna", "Ayelech", 3);
        s.ready("Bob", "Trevon Parker", 3);
        s.turn("Anna", Phase.MINION).run("Anna: Ayelech leaves torpor", "Bob: no block");
        assertEquals(Zone.READY, s.c(ayelech).zone(), log(s));
        assertEquals(1, s.c(ayelech).counters());
        assertTrue(s.c(ayelech).locked());
    }

    /** The cost must be payable: a vampire in torpor with 1 blood cannot leave it. */
    @Test
    void leaveTorporCostsTwoBlood() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.torpor("Anna", "Ayelech", 1);
        s.ready("Anna", "Tamoszius", 3);
        s.turn("Anna", Phase.MINION).run();
        assertFalse(s.labels().stream().anyMatch(l -> l.contains("leaves torpor")), s.labels().toString());
    }

    /** A vampire in torpor takes no other action (p. 34). */
    @Test
    void noOtherActionInTorpor() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.torpor("Anna", "Ayelech", 3);
        s.ready("Anna", "Tamoszius", 3);
        s.turn("Anna", Phase.MINION).run();
        assertFalse(s.labels().stream().anyMatch(l -> l.startsWith("Ayelech") && !l.contains("leaves torpor")),
                s.labels().toString());
    }

    /** Blocked, no combat: the blocking vampire may decline to diablerise, and the action fails with no cost (p. 23). */
    @Test
    void leaveTorporBlockedNoDiablerie() {
        Scenario s = Scenario.table("Anna", "Bob");
        int ayelech = s.torpor("Anna", "Ayelech", 3);
        int trevon = s.ready("Bob", "Trevon Parker", 3);
        s.on("Bob", "Sport Bike", trevon); // +1 intercept against the +1 stealth
        s.turn("Anna", Phase.MINION).run("Anna: Ayelech leaves torpor", "Bob: Trevon Parker blocks",
                "Bob: no diablerie");
        assertTrue(s.g.log().contains("Ayelech is blocked by Trevon Parker"), log(s));
        assertFalse(s.g.log().stream().anyMatch(l -> l.startsWith("combat")), log(s));
        assertEquals(Zone.TORPOR, s.c(ayelech).zone());
        assertEquals(3, s.c(ayelech).counters(), "no cost paid");
        assertTrue(s.c(trevon).locked(), "the blocker locks (ENGINE-CONV-021)");
    }

    /**
     * Blocked, the blocker diablerises: the victim's blood moves to it (excess drains), it may take the equipment, the
     * victim is burned (p. 34); then a blood hunt, which fails 0 to 0 when no one votes (p. 35).
     */
    @Test
    void leaveTorporBlockedDiablerie() {
        Scenario s = Scenario.table("Anna", "Bob");
        int ayelech = s.torpor("Anna", "Ayelech", 4);
        int vest = s.on("Anna", "Kevlar Vest", ayelech);
        int trevon = s.ready("Bob", "Trevon Parker", 3);
        s.on("Bob", "Sport Bike", trevon);
        s.turn("Anna", Phase.MINION).run("Anna: Ayelech leaves torpor", "Bob: Trevon Parker blocks",
                "Bob: Trevon Parker diablerises Ayelech", "Bob: Trevon Parker takes Kevlar Vest");
        assertEquals(Zone.ASH_HEAP, s.c(ayelech).zone(), log(s));
        assertEquals(6, s.c(trevon).counters(), "3 + 4, capacity 6");
        assertEquals(trevon, s.c(vest).host());
        assertTrue(s.g.log().contains("referendum: blood hunt on Trevon Parker"), log(s));
        assertTrue(s.g.log().contains("the referendum fails, 0 to 0"), log(s));
        assertEquals(Zone.READY, s.c(trevon).zone());
        assertEquals(null, s.g.referendum);
    }

    /**
     * The blood hunt has no caller: every Methuselah may discard a political action card for 1 vote, the turn player
     * included; if it passes, the diablerist is burned (p. 35).
     */
    @Test
    void bloodHuntBurnsTheDiablerist() {
        Scenario s = Scenario.table("Anna", "Bob");
        int ayelech = s.torpor("Anna", "Ayelech", 4);
        int trevon = s.ready("Bob", "Trevon Parker", 3);
        s.on("Bob", "Sport Bike", trevon);
        s.hand("Anna", "Kine Resources Contested");
        s.turn("Anna", Phase.MINION).run("Anna: Ayelech leaves torpor", "Bob: Trevon Parker blocks",
                "Bob: Trevon Parker diablerises Ayelech", "Anna: discard Kine Resources Contested: 1 vote for");
        assertTrue(s.g.log().contains("the referendum passes, 1 to 0"), log(s));
        assertEquals(Zone.ASH_HEAP, s.c(trevon).zone());
        assertEquals(Zone.ASH_HEAP, s.c(ayelech).zone());
    }

    /**
     * Rescue your own vampire: undirected, +1 stealth, 2 blood from either or split as the acting Methuselah chooses;
     * the rescued vampire moves to the ready region and is not locked by it (p. 23).
     */
    @Test
    void rescueYourOwnVampire() {
        Scenario s = Scenario.table("Anna", "Bob");
        int ayelech = s.torpor("Anna", "Ayelech", 1);
        int tamoszius = s.ready("Anna", "Tamoszius", 3);
        s.ready("Bob", "Trevon Parker", 3);
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius rescues Ayelech", "Bob: no block",
                "Anna: Tamoszius pays 2, Ayelech pays 0");
        assertEquals(2, s.asked("Anna", "rescue.cost").getFirst().options().size(), "1+1 or 2+0, not 0+2");
        assertEquals(Zone.READY, s.c(ayelech).zone(), log(s));
        assertFalse(s.c(ayelech).locked());
        assertEquals(1, s.c(ayelech).counters());
        assertEquals(1, s.c(tamoszius).counters());
    }

    /**
     * Diablerise another Methuselah's vampire: directed at them, 0 stealth (p. 23); the diablerist may take its
     * equipment, and excess blood drains (p. 34).
     */
    @Test
    void diableriseAnotherMethuselahsVampire() {
        Scenario s = Scenario.table("Anna", "Bob");
        int tamoszius = s.ready("Anna", "Tamoszius", 3);
        int trevon = s.torpor("Bob", "Trevon Parker", 4);
        int bike = s.on("Bob", "Sport Bike", trevon);
        s.ready("Bob", "Ayelech", 3);
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius diablerises Trevon Parker", "Bob: no block",
                "Anna: Tamoszius takes Sport Bike");
        assertEquals(1, s.asked("Bob", "action.block").size(), "Bob is the target and may block");
        assertEquals(Zone.ASH_HEAP, s.c(trevon).zone(), log(s));
        assertEquals(5, s.c(tamoszius).counters(), "3 + 4, capacity 5");
        assertEquals(tamoszius, s.c(bike).host());
        assertEquals(Zone.READY, s.c(tamoszius).zone(), "the blood hunt fails 0 to 0: " + log(s));
    }

    /** A diablerise action that is blocked leads to combat as normal (p. 23). */
    @Test
    void diableriseBlockedIsCombat() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Tamoszius", 3);
        int trevon = s.torpor("Bob", "Trevon Parker", 4);
        s.ready("Bob", "Ayelech", 3);
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius diablerises Trevon Parker", "Bob: Ayelech blocks");
        assertTrue(s.g.log().stream().anyMatch(l -> l.startsWith("combat")), log(s));
        assertEquals(Zone.TORPOR, s.c(trevon).zone());
        assertFalse(offeredAnywhere(s, "Ayelech diablerises"));
    }

    /**
     * A vampire in torpor "cannot block or play reaction cards" (Rulebook p. 34): Saiz has Dominate but, in torpor, is
     * offered neither Deflection nor a block; ready, she is offered both.
     */
    @Test
    void noReactionsOrBlocksFromTorpor() {
        for (boolean inTorpor : new boolean[]{true, false}) {
            Scenario s = Scenario.table("Anna", "Bob", "Carl"); // Carl: somewhere for Deflection to send the bleed
            s.ready("Anna", "Tamoszius", 3);
            if (inTorpor) {
                s.torpor("Bob", "Saiz", 2);
            } else {
                s.ready("Bob", "Saiz", 2);
            }
            s.hand("Bob", "Deflection");
            s.turn("Anna", Phase.MINION).run("Anna: Tamoszius bleeds Bob");
            assertEquals(!inTorpor, offeredAnywhere(s, "play Deflection"), log(s));
            assertEquals(!inTorpor, offeredAnywhere(s, "Saiz blocks"), log(s));
        }
    }
}
