package com.github.enerccio.vtes.engine;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The base rules the kernel runs, each scenario with its rulebook page. */
class BaseRulesTest {

    /** Rulebook p. 20: the target burns pool equal to the bleed amount, and a bleed of 1 or more gives the Edge. */
    @Test
    void successfulBleedGivesTheEdge() {
        Scenario s = Scenario.table("Anna", "Bob");
        int ayelech = s.ready("Anna", "Ayelech", 3);
        s.turn("Anna", Phase.MINION).run("Anna: Ayelech bleeds Bob");
        assertEquals(29, s.pool("Bob"));
        assertEquals("Anna", s.edge());
        assertTrue(s.c(ayelech).locked());
    }

    /** Rulebook p. 20: one bleed action each turn, even if the minion unlocks. */
    @Test
    void oneBleedEachTurnEvenAfterUnlocking() {
        Scenario s = Scenario.table("Anna", "Bob");
        int ayelech = s.ready("Anna", "Ayelech", 3);
        s.ready("Anna", "Lauren", 3);
        s.turn("Anna", Phase.MINION).run("Anna: Ayelech bleeds Bob");
        s.g.unlock(ayelech);
        s.g.pending = null; // ask the minion phase question again, now that Ayelech is unlocked
        assertEquals(List.of("Ayelech hunts", "Lauren bleeds Bob", "Lauren hunts", "Lauren becomes Anarch", "end the minion phase"), s.labels());
    }

    /** Rulebook p. 25: only the target of a directed action may block it. */
    @Test
    void onlyTheTargetBlocksADirectedAction() {
        Scenario s = Scenario.table("Anna", "Bob", "Carl");
        s.ready("Anna", "Ayelech", 3);
        s.ready("Bob", "Tamoszius", 3);
        s.ready("Carl", "Lauren", 3);
        s.turn("Anna", Phase.MINION).run("Anna: Ayelech bleeds Bob");
        assertEquals(1, s.asked("Bob", "action.block").size());
        assertTrue(s.asked("Carl", "action.block").isEmpty());
        assertEquals(29, s.pool("Bob"));
    }

    /**
     * Rulebook pp. 21, 25-26: a hunt is undirected with +1 stealth; the prey may try to block first, as often as they
     * like, then the predator. A block fails when the stealth exceeds the intercept.
     */
    @Test
    void undirectedActionPreyThenPredator() {
        Scenario s = Scenario.table("Anna", "Bob", "Carl");
        int ayelech = s.ready("Anna", "Ayelech", 3);
        s.ready("Bob", "Tamoszius", 3);
        s.ready("Carl", "Lauren", 3);
        s.turn("Anna", Phase.MINION).run("Anna: Ayelech hunts", "Bob: Tamoszius blocks");
        List<Integer> order = s.asked.stream().filter(q -> q.kind().equals("action.block")).map(Question::seat).toList();
        assertEquals(List.of(s.seat("Bob"), s.seat("Bob"), s.seat("Carl")), order);
        assertTrue(s.g.log().contains("Tamoszius fails to block"));
        assertEquals(4, s.c(ayelech).counters());
    }

    /** Rulebook p. 21: blood above capacity drains at once. */
    @Test
    void huntingAtCapacityGainsNothing() {
        Scenario s = Scenario.table("Anna", "Bob");
        int ayelech = s.ready("Anna", "Ayelech", 7);
        s.turn("Anna", Phase.MINION).run("Anna: Ayelech hunts");
        assertEquals(7, s.c(ayelech).counters());
    }

    /** Rulebook p. 21: a ready unlocked vampire with no blood must hunt, and nothing else can be done first. */
    @Test
    void emptyVampireMustHunt() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Ayelech", 0);
        s.ready("Anna", "Lauren", 2);
        s.turn("Anna", Phase.MINION).run();
        assertEquals(List.of("Ayelech hunts"), s.labels());
    }

    /** Rulebook p. 17: with the Edge, gaining 1 pool in the unlock phase is optional. */
    @Test
    void theEdgePoolIsOptional() {
        Scenario taken = Scenario.table("Anna", "Bob").edge("Anna");
        taken.turn("Anna", Phase.UNLOCK).run("Anna: gain 1 pool from the Edge");
        assertEquals(31, taken.pool("Anna"));

        Scenario declined = Scenario.table("Anna", "Bob").edge("Anna");
        declined.turn("Anna", Phase.UNLOCK).run();
        assertEquals(30, declined.pool("Anna"));
        assertEquals(1, declined.asked("Anna", "unlock").size());
    }

    /** Rulebook p. 17: the unlock phase unlocks all your cards. */
    @Test
    void unlockPhaseUnlocksYourMinions() {
        Scenario s = Scenario.table("Anna", "Bob");
        int ayelech = s.ready("Anna", "Ayelech", 3);
        int tamoszius = s.ready("Bob", "Tamoszius", 3);
        s.g.lock(ayelech);
        s.g.lock(tamoszius);
        s.turn("Anna", Phase.UNLOCK).run();
        assertFalse(s.c(ayelech).locked());
        assertTrue(s.c(tamoszius).locked());
    }

    /** Rulebook p. 35: 1, 2 and 3 transfers in the first three turns of the game, then 4. */
    @Test
    void transfersInTheFirstTurns() {
        for (int turn = 1; turn <= 5; turn++) {
            Scenario s = Scenario.table("Anna", "Bob");
            s.uncontrolled("Anna", "Ayelech", 0);
            s.turn("Anna", Phase.INFLUENCE, turn).run();
            int used = 0;
            while (s.labels().contains("move 1 pool to Ayelech")) {
                s.run("Anna: move 1 pool to Ayelech");
                used++;
            }
            assertEquals(Math.min(turn, 4), used, "turn " + turn);
            assertEquals(30 - used, s.pool("Anna"));
        }
    }

    /**
     * Rulebook p. 36: a vampire with blood at least its capacity moves to the ready region; p. 17: you cannot
     * voluntarily contest your own unique card, so a second copy of a vampire you control cannot.
     */
    @Test
    void influencingButNotContestingYourself() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Flávio Gonçalves", 3);
        s.uncontrolled("Anna", "Flávio Gonçalves", 7);
        int lauren = s.uncontrolled("Anna", "Lauren", 4);
        s.turn("Anna", Phase.INFLUENCE).run();
        assertFalse(s.labels().contains("move Flávio Gonçalves to the ready region"), s.labels().toString());
        s.run("Anna: move Lauren to the ready region");
        assertEquals(Zone.READY, s.c(lauren).zone());
        assertFalse(s.c(lauren).locked());
    }

    /**
     * Rulebook p. 37: ousting your prey gives you 1 victory point and 6 pool; the ousted Methuselah's cards leave the
     * game and their prey becomes yours.
     */
    @Test
    void oustingYourPrey() {
        Scenario s = Scenario.table("Anna", "Bob", "Carl").pool("Bob", 1);
        s.ready("Anna", "Ayelech", 3);
        int tamoszius = s.ready("Bob", "Tamoszius", 3);
        s.turn("Anna", Phase.MINION).run("Anna: Ayelech bleeds Bob");
        assertTrue(s.ousted("Bob"));
        assertEquals(Vp.ONE, s.vp("Anna"));
        assertEquals(36, s.pool("Anna"));
        assertEquals(Zone.REMOVED, s.c(tamoszius).zone());
        assertEquals(s.seat("Carl"), s.g.prey(s.seat("Anna")));
        assertFalse(s.g.over());
    }

    /** Rulebook p. 37: the last Methuselah left gets 1 more victory point. */
    @Test
    void lastMethuselahGetsAnotherPoint() {
        Scenario s = Scenario.table("Anna", "Bob").pool("Bob", 1);
        s.ready("Anna", "Ayelech", 3);
        s.turn("Anna", Phase.MINION).run("Anna: Ayelech bleeds Bob");
        assertEquals(Vp.of(2), s.vp("Anna"));
        assertTrue(s.g.over());
        assertNull(s.pending());
    }

    /**
     * Rulebook p. 38: ousted at the same time as your prey, you get the victory point but not the 6 pool. Bob and Carl
     * go out together: Anna gets 1 VP and 6 pool for Bob, Bob gets 1 VP for Carl.
     */
    @Test
    void simultaneousOusts() {
        Scenario s = Scenario.table("Anna", "Bob", "Carl", "Dana").pool("Bob", 2).pool("Carl", 1);
        s.burnPool("Bob", 2, "Carl", 1);
        assertTrue(s.ousted("Bob") && s.ousted("Carl"));
        assertEquals(Vp.ONE, s.vp("Anna"));
        assertEquals(36, s.pool("Anna"));
        assertEquals(Vp.ONE, s.vp("Bob"));
        assertEquals(0, s.pool("Bob"));
        assertEquals(Vp.ZERO, s.vp("Dana"));
        assertEquals(s.seat("Dana"), s.g.prey(s.seat("Anna")));
    }

    /**
     * Rulebook p. 20 and p. 25: an action modifier adds to the bleed, and the same minion cannot play the same card
     * twice in one action. Bonding [DOM] is +1 stealth and +1 bleed: not usable when the stealth isn't needed
     * (TOM 19951109, ENGINE-CONV-018), so with no block only [dom] is offered.
     */
    @Test
    void bleedModifiers() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Ayelech", 3);
        s.hand("Anna", "Bonding", "Bonding");
        s.turn("Anna", Phase.MINION).answer("Anna: Ayelech bleeds Bob");
        assertEquals(List.of("play Bonding [dom] with Ayelech", "pass"), s.labels());
        s.run("Anna: play Bonding [dom]");
        // the second Bonding stayed in hand: never offered again in this action
        assertEquals(1, s.asked("Anna", "action.modifiers").size());
        assertEquals("Bonding", s.g.name(s.g.player(s.seat("Anna")).cards(Zone.HAND).getFirst()));
        assertEquals(28, s.pool("Bob"));
    }

    /** Rulebook p. 26: stealth can be added only when needed, so a stealth-only card is not offered with no block. */
    @Test
    void stealthOnlyWhenNeeded() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Tamoszius", 3);
        s.hand("Anna", "Resist Earth's Grasp");
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius bleeds Bob");
        assertTrue(s.asked("Anna", "action.modifiers").isEmpty());
        assertEquals(29, s.pool("Bob"));
    }

    /**
     * Rulebook pp. 26, 29-32: a block attempt is stealth against intercept, each side adding only when needed. Blocked:
     * the blocker locks and both strike with their hands for 1 damage, mended with 1 blood each.
     */
    @Test
    void blockedBleedGoesToCombat() {
        Scenario s = Scenario.table("Anna", "Bob");
        int ayelech = s.ready("Anna", "Ayelech", 3);
        int tamoszius = s.ready("Bob", "Tamoszius", 2);
        s.hand("Anna", "Bonding");
        s.hand("Bob", "Eyes of Argus");
        s.turn("Anna", Phase.MINION).run("Anna: Ayelech bleeds Bob", "Bob: Tamoszius blocks",
                "Anna: play Bonding [DOM]", "Bob: play Eyes of Argus [aus]");
        assertEquals(30, s.pool("Bob"));
        assertNull(s.edge());
        assertTrue(s.c(tamoszius).locked());
        assertEquals(2, s.c(ayelech).counters());
        assertEquals(1, s.c(tamoszius).counters());
        assertTrue(s.g.log().contains("Ayelech is blocked by Tamoszius"));
    }

    /** Rulebook p. 31: damage a vampire cannot mend leaves it wounded, and it goes to torpor. */
    @Test
    void unmendedDamageSendsToTorpor() {
        Scenario s = Scenario.table("Anna", "Bob");
        int ayelech = s.ready("Anna", "Ayelech", 3);
        int tamoszius = s.ready("Bob", "Tamoszius", 0);
        s.turn("Anna", Phase.MINION).run("Anna: Ayelech bleeds Bob", "Bob: Tamoszius blocks");
        assertEquals(Zone.TORPOR, s.c(tamoszius).zone());
        assertEquals(2, s.c(ayelech).counters());
    }

    /** A copy at any question continues on its own: answering in one does not change the other. */
    @Test
    void copiesAreIndependent() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Ayelech", 3);
        s.ready("Bob", "Tamoszius", 3);
        s.turn("Anna", Phase.MINION).answer("Anna: Ayelech bleeds Bob");
        assertEquals("action.block", s.pending().kind());
        Game copy = s.g.copy();
        for (Question q = copy.next(); q != null && !q.main(); q = copy.next()) {
            copy.answer("pass");
        }
        assertEquals(29, copy.player(s.seat("Bob")).pool());
        assertEquals(30, s.pool("Bob"));
        assertEquals("action.block", s.pending().kind());
        assertFalse(s.g.log().equals(copy.log()));
    }
}
