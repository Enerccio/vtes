package com.github.enerccio.vtes.engine;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Locked minions: only ready unlocked minions react and block (Rulebook pp. 12, 25); a woken minion does both as though
 * unlocked for the rest of the action (glossary p. 44); cards "only usable by a locked minion".
 */
class WakeTest {

    static String log(Scenario s) {
        return String.join("\n", s.g.log());
    }

    static boolean offered(Scenario s, String player, String kind, String label) {
        return s.asked(player, kind).stream().anyMatch(q -> q.options().stream().anyMatch(o -> o.label().contains(label)));
    }

    /** A locked minion can't block (p. 25). */
    @Test
    void lockedCannotBlock() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Tamoszius", 3);
        int trevon = s.ready("Bob", "Trevon Parker", 3);
        s.g.lock(trevon);
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius bleeds Bob");
        assertEquals(29, s.pool("Bob"));
        assertTrue(s.asked("Bob", "action.block").isEmpty());
    }

    /** Eyes of Argus [AUS]: a locked vampire wakes and blocks; the block locks it as usual. */
    @Test
    void eyesOfArgusWakes() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Tamoszius", 3);
        int trevon = s.ready("Bob", "Trevon Parker", 3);
        s.g.lock(trevon);
        s.hand("Bob", "Eyes of Argus");
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius bleeds Bob", "Bob: play Eyes of Argus [AUS] with Trevon Parker",
                "Bob: Trevon Parker blocks");
        assertTrue(s.g.log().contains("Trevon Parker wakes"), log(s));
        assertTrue(s.g.log().contains("Tamoszius is blocked by Trevon Parker"), log(s));
        assertEquals(30, s.pool("Bob"));
        assertTrue(s.c(trevon).locked());
        assertFalse(offered(s, "Bob", "action.reactions", "Eyes of Argus [aus]"), "[aus] needs an unlocked vampire");
    }

    /** On the Qui Vive: one per minion between their unlock phases, so not again in the next action of the turn. */
    @Test
    void onTheQuiViveOncePerUnlockCycle() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Tamoszius", 3);
        s.ready("Anna", "Bret Stryker", 3);
        int trevon = s.ready("Bob", "Trevon Parker", 3);
        s.g.lock(trevon);
        s.hand("Bob", "On the Qui Vive", "On the Qui Vive");
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius bleeds Bob", "Bob: play On the Qui Vive with Trevon Parker",
                "Bob: Trevon Parker blocks");
        assertTrue(s.g.log().contains("Tamoszius is blocked by Trevon Parker"), log(s));
        int before = s.asked("Bob", "action.reactions").size();
        s.run("Anna: Bret Stryker bleeds Bob");
        assertEquals(before, s.asked("Bob", "action.reactions").size(), "nothing to play: the limit is used");
        assertEquals(29, s.pool("Bob"));
    }

    /**
     * On the Qui Vive on an ally: it doesn't unlock as normal in its controller's next unlock phase, and unlocks in the
     * one after (a lasting effect through the next unlock phase).
     */
    @Test
    void onTheQuiViveAllyStaysLocked() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Tamoszius", 3);
        int ally = s.ready("Bob", "Test Ally", 2);
        s.ready("Bob", "Trevon Parker", 3); // so Bob's minion phase waits
        s.g.lock(ally);
        s.hand("Bob", "On the Qui Vive");
        s.turn("Anna", Phase.MINION, 2);
        s.g.turnLimit(5);
        s.run("Anna: Tamoszius bleeds Bob", "Bob: play On the Qui Vive with Test Ally", "Bob: Test Ally blocks");
        assertTrue(s.g.log().contains("Tamoszius is blocked by Test Ally"), log(s));
        // Anna has nobody left to act: the run goes on to Bob's turn 3, past his unlock phase
        assertEquals(s.seat("Bob"), s.g.turnPlayer, log(s));
        assertEquals(Phase.MINION, s.g.phase, log(s));
        assertTrue(s.c(ally).locked(), "not unlocked in Bob's next unlock phase");
        s.run("Bob: end the minion phase", "Anna: end the minion phase");
        assertEquals(s.seat("Bob"), s.g.turnPlayer, log(s));
        assertFalse(s.c(ally).locked(), "unlocked in the one after");
    }

    /**
     * Second Tradition: Domain, by a locked prince: burn 1 blood to unlock and attempt to block with +2 intercept, a
     * block declaration made by a card.
     */
    @Test
    void secondTraditionUnlocksToBlock() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Tamoszius", 3);
        int ayelech = s.ready("Bob", "Ayelech", 3);
        s.g.lock(ayelech);
        s.hand("Bob", "Second Tradition: Domain");
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius bleeds Bob", "Bob: unlock and block");
        assertTrue(s.g.log().contains("Ayelech attempts to block"), log(s));
        assertTrue(s.g.log().contains("Tamoszius is blocked by Ayelech"), log(s));
        assertEquals(30, s.pool("Bob"));
        assertEquals(1, s.c(ayelech).counters(), "1 blood for the card, 1 damage from the hand strike");
        assertTrue(s.c(ayelech).locked(), "locked again by the block");
    }

    /** Second Tradition's block can't be declared by a Methuselah who may not block the action (p. 25). */
    @Test
    void secondTraditionNeedsTheRightToBlock() {
        Scenario s = Scenario.table("Anna", "Bob", "Carl");
        s.ready("Anna", "Tamoszius", 3);
        int ayelech = s.ready("Carl", "Ayelech", 3);
        s.g.lock(ayelech);
        s.hand("Carl", "Second Tradition: Domain");
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius bleeds Bob");
        assertEquals(29, s.pool("Bob"));
        assertFalse(offered(s, "Carl", "action.reactions", "unlock and block"));
    }
}
