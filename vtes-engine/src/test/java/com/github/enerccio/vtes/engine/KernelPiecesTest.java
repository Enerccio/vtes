package com.github.enerccio.vtes.engine;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The last nine cards of the Milestone 2 and 3 decks, each with the kernel piece it needed: targeting restrictions
 * and costs (Secure Haven), delayed Discipline-card replacement (Blood Weakens), the paying_cost window (The Shard),
 * minions burned in combat and damage after it (FBI Special Affairs Division), cancels in the "as played" window
 * (Bollix, Direct Intervention), additional strikes (Hell-for-Leather), a card that becomes a vampire (Childe of the
 * Revolution) and an action in another Methuselah's minion phase (Enkil Cog).
 */
class KernelPiecesTest {

    private static final String SHARD = "Shard, London, The";

    /** Secure Haven: other Methuselahs' actions can't target the minion; master cards on it cost 1 more pool, for its controller too (TOM 19951208-1). */
    @Test
    void secureHaven() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Ayelech", 4);
        int trevon = s.ready("Bob", "Trevon Parker", 4);
        s.on("Bob", "Secure Haven", trevon);
        s.hand("Anna", "Test Hex");
        s.turn("Anna", Phase.MINION).run("Anna: Ayelech plays Test Hex");
        assertEquals(List.of("Ayelech"), s.labels(), "Trevon Parker can't be the target of Anna's action");

        Scenario t = Scenario.table("Anna", "Bob");
        int v = t.ready("Bob", "Trevon Parker", 4);
        t.on("Bob", "Secure Haven", v);
        t.hand("Bob", "Villein");
        t.turn("Bob", Phase.MASTER).run("Bob: play Villein", "Bob: Trevon Parker", "Bob: 2");
        assertEquals(31, t.pool("Bob"), "Villein costs 1 pool on a minion with Secure Haven, and moves 2 blood");
    }

    /** Blood Weakens: a card requiring a Discipline played during an action is replaced only at the end of the action. */
    @Test
    void bloodWeakensDelaysTheReplacement() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", ReplacementTest.AGAITAS, 4);
        s.card("Bob", "Blood Weakens", Zone.IN_PLAY);
        s.hand("Anna", "Inevitability of the Void", "Deflection");
        int drawn = s.card("Anna", "Bonding", Zone.LIBRARY);
        s.turn("Anna", Phase.MINION).run("Anna: " + ReplacementTest.AGAITAS + " bleeds Bob",
                "Anna: play Inevitability of the Void [aus]");
        List<String> log = s.g.log();
        int delayed = log.indexOf("Inevitability of the Void is not replaced until the end of the action");
        int bleed = log.indexOf(ReplacementTest.AGAITAS + " bleeds Bob for 2");
        assertTrue(delayed >= 0 && bleed > delayed, String.join("\n", log));
        assertEquals(Zone.HAND, s.c(drawn).zone(), "replaced once the action is over");
        assertTrue(s.g.delayed.isEmpty());
    }

    /** The Shard: with the Edge, lock it to reduce the cost of a card you play by 2. */
    @Test
    void theShardReducesACost() {
        Scenario s = Scenario.table("Anna", "Bob").edge("Anna");
        int ayelech = s.ready("Anna", "Ayelech", 4);
        int shard = s.card("Anna", SHARD, Zone.IN_PLAY);
        int haven = s.card("Anna", "Secure Haven", Zone.HAND);
        s.turn("Anna", Phase.MASTER).run("Anna: play Secure Haven", "Anna: Ayelech", "Anna: use " + SHARD);
        assertEquals(30, s.pool("Anna"), "1 pool, reduced by 2");
        assertTrue(s.c(shard).locked());
        assertEquals(ayelech, s.c(haven).host());
    }

    /**
     * FBI Special Affairs Division: an ally burned in combat with an acting vampire adds a counter, and the acting
     * vampire takes 2 unpreventable damage after the combat ends.
     */
    @Test
    void fbiSpecialAffairsDivision() {
        Scenario s = Scenario.table("Anna", "Bob");
        int ayelech = s.ready("Anna", "Ayelech", 4);
        int ally = s.ready("Bob", "Test Ally", 1);
        int fbi = s.card("Bob", "FBI Special Affairs Division", Zone.IN_PLAY);
        s.turn("Anna", Phase.MINION).run("Anna: Ayelech bleeds Bob", "Bob: Test Ally blocks");
        assertEquals(Zone.ASH_HEAP, s.c(ally).zone());
        assertEquals(1, s.c(fbi).counters());
        assertEquals(1, s.c(ayelech).counters(), "4 - 1 (the ally's hand strike) - 2 after combat");
        assertTrue(s.g.log().indexOf("Ayelech takes 2 unpreventable damage") > s.g.log().indexOf("combat ends"));
    }

    /** Bollix [pre]: the opposing minion's grapple strike card is cancelled as it is played, so another strike is chosen. */
    @Test
    void bollixCancelsAGrapple() {
        Scenario s = Scenario.table("Anna", "Bob");
        int ayelech = s.ready("Anna", "Ayelech", 4);
        int leumeah = s.ready("Bob", "Leumeah", 4);
        int grapple = s.card("Anna", "Test Grapple", Zone.HAND);
        s.hand("Bob", "Bollix");
        s.turn("Anna", Phase.MINION).run("Anna: Ayelech bleeds Bob", "Bob: Leumeah blocks",
                "Anna: strike with Test Grapple", "Bob: play Bollix [pre]");
        assertEquals(Zone.ASH_HEAP, s.c(grapple).zone());
        assertEquals(3, s.c(leumeah).counters(), "Ayelech's hand strike instead: 1 damage, not 2");
        assertEquals(3, s.c(ayelech).counters());
    }

    /**
     * Direct Intervention on an action card: cancelled as it is played, its cost not paid; the acting minion does not
     * lock and may act again (Rulebook p. 16). It takes a master phase action of Bob's next master phase (p. 9).
     */
    @Test
    void directInterventionCancelsAnActionCard() {
        Scenario s = Scenario.table("Anna", "Bob");
        int ayelech = s.ready("Anna", "Ayelech", 4);
        int hex = s.card("Anna", "Test Hex", Zone.HAND);
        s.hand("Bob", "Direct Intervention");
        s.library("Anna", "Deflection");
        s.turn("Anna", Phase.MINION).run("Anna: Ayelech plays Test Hex", "Anna: Ayelech", "Bob: play Direct Intervention");
        assertEquals(Zone.ASH_HEAP, s.c(hex).zone());
        assertFalse(s.c(ayelech).locked());
        assertEquals(4, s.c(ayelech).counters(), "no blood burned");
        assertEquals(29, s.pool("Bob"));
        assertEquals(1, s.g.player(s.seat("Bob")).masterDebt);
        assertEquals(1, s.g.player(s.seat("Anna")).zone(Zone.HAND).size(), "replaced");
        assertTrue(s.labels().contains("Ayelech bleeds Bob"), "Ayelech may still act: " + s.labels());
    }

    /** Hell-for-Leather [cel]: an additional strike, after the first pair, at the same range (Rulebook p. 31). */
    @Test
    void hellForLeatherAdditionalStrike() {
        Scenario s = Scenario.table("Anna", "Bob");
        int leumeah = s.ready("Anna", "Leumeah", 4);
        int tamoszius = s.ready("Bob", "Tamoszius", 4);
        s.hand("Anna", "Hell-for-Leather");
        s.turn("Anna", Phase.MINION).run("Anna: Leumeah bleeds Bob", "Bob: Tamoszius blocks",
                "Anna: play Hell-for-Leather [cel]");
        assertEquals(2, s.c(tamoszius).counters(), "two hand strikes");
        assertEquals(3, s.c(leumeah).counters(), "Tamoszius has no additional strike");
    }

    /**
     * Childe of the Revolution: the card becomes a 1-capacity non-unique Anarch vampire of the acting vampire's clan,
     * in the ready region, and must hunt this turn.
     */
    @Test
    void childeOfTheRevolution() {
        Scenario s = Scenario.table("Anna", "Bob");
        int leumeah = s.ready("Anna", "Leumeah", 4);
        int childe = s.card("Anna", "Childe of the Revolution", Zone.HAND);
        s.turn("Anna", Phase.MINION).run("Anna: Leumeah plays Childe of the Revolution");
        assertEquals(Zone.READY, s.c(childe).zone());
        assertTrue(s.g.isVampire(childe));
        assertEquals(1, s.g.capacity(childe));
        assertEquals(List.of("Brujah"), s.g.clans(childe));
        assertEquals("Anarch", s.g.sect(childe));
        assertFalse(s.g.unique(childe));
        assertEquals(3, s.c(leumeah).counters(), "1 blood");
        assertEquals(List.of("Childe of the Revolution hunts"), s.labels(), "it must hunt");
        s.run("Anna: Childe of the Revolution hunts");
        assertEquals(1, s.c(childe).counters());
        s.g.burn(childe);
        assertFalse(s.g.isVampire(childe), "not a vampire in the ash heap (LSJ 20020115)");
    }

    /**
     * Enkil Cog: during another Methuselah's minion phase, once they are done, the bearer locks the Cog to take an
     * action; its controller is the acting Methuselah (ENGINE-CONV-005), and the impulse goes back to the turn player.
     */
    @Test
    void enkilCogActsInAnotherMinionPhase() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Ayelech", 4);
        int erlik = s.ready("Bob", "Erlik", 3);
        int cog = s.on("Bob", "Enkil Cog", erlik);
        s.turn("Anna", Phase.MINION).run("Anna: end the minion phase", "Bob: use Enkil Cog", "Bob: Erlik bleeds Anna");
        assertEquals(27, s.pool("Anna"), "bleed 1, +1 Erlik, +1 the Cog");
        assertTrue(s.c(cog).locked());
        assertTrue(s.c(erlik).locked());
        assertEquals(s.seat("Anna"), s.g.turnPlayer(), "still Anna's turn");
        assertEquals("minion.action", s.pending().kind(), "the impulse is back with Anna");
    }
}
