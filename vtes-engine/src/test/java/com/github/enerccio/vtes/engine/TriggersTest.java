package com.github.enerccio.vtes.engine;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Delayed triggers ({@code on} inside an effect) and lasting effects: a successful block, the window before block
 * resolution (Rulebook p. 26), "the same action" (p. 24), effects granted for the resulting combat, and a delayed
 * replacement.
 */
class TriggersTest {

    static String log(Scenario s) {
        return String.join("\n", s.g.log());
    }

    static boolean offered(Scenario s, String kind, String label) {
        return s.asked.stream().filter(q -> q.kind().equals(kind))
                .anyMatch(q -> q.options().stream().anyMatch(o -> o.label().startsWith(label)));
    }

    /**
     * Mirror Walk [THA]: blocked anyway (Precognition's intercept), so the blocker is locked and the action ends before
     * block resolution: no combat (p. 26). Not replaced until the discard phase.
     */
    @Test
    void mirrorWalkEndsTheAction() {
        Scenario s = Scenario.table("Anna", "Bob");
        int ayelech = s.ready("Anna", "Ayelech", 3);
        int trevon = s.ready("Bob", "Trevon Parker", 3);
        s.ready("Anna", "Lauren", 3); // so the minion phase waits after the action
        int walk = s.card("Anna", "Mirror Walk", Zone.HAND);
        s.library("Anna", "Bonding");
        s.hand("Bob", "Precognition");
        s.turn("Anna", Phase.MINION).run("Anna: Ayelech bleeds Bob", "Bob: Trevon Parker blocks",
                "Anna: play Mirror Walk [THA]", "Bob: play Precognition [aus]");
        assertTrue(s.g.log().contains("Ayelech is blocked by Trevon Parker"), log(s));
        assertTrue(s.g.log().contains("the action ends"), log(s));
        assertFalse(s.g.log().stream().anyMatch(l -> l.startsWith("combat")), log(s));
        assertTrue(s.c(trevon).locked(), "locked by Mirror Walk");
        assertEquals(30, s.pool("Bob"));
        assertEquals(Zone.ASH_HEAP, s.c(walk).zone());
        assertEquals(0, s.g.player(s.seat("Anna")).cards(Zone.HAND).size(), "not replaced yet");
        assertTrue(s.c(ayelech).locked());
        s.run("Anna: end the minion phase");
        assertEquals(1, s.g.player(s.seat("Anna")).cards(Zone.HAND).size(), "replaced in the discard phase");
    }

    /**
     * Change of Target, in the window before block resolution: the minion unlocks and the action ends, so the blocker
     * isn't locked and no combat (FAQ p. 47). The minion can't hunt again this turn, but may bleed.
     */
    @Test
    void changeOfTarget() {
        Scenario s = Scenario.table("Anna", "Bob");
        int tamoszius = s.ready("Anna", "Tamoszius", 3);
        int ayelech = s.ready("Bob", "Ayelech", 3);
        s.hand("Anna", "Change of Target");
        s.hand("Bob", "Precognition");
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius hunts", "Bob: Ayelech blocks", "Bob: play Precognition [aus]",
                "Anna: play Change of Target");
        assertTrue(s.g.log().contains("Tamoszius is blocked by Ayelech"), log(s));
        assertFalse(s.c(tamoszius).locked());
        assertFalse(s.c(ayelech).locked(), "the block never resolved");
        assertFalse(s.g.log().stream().anyMatch(l -> l.startsWith("combat")), log(s));
        assertEquals(3, s.c(tamoszius).counters(), "the hunt did not resolve");
        assertTrue(s.labels().contains("Tamoszius bleeds Bob"), String.valueOf(s.labels()));
        assertFalse(s.labels().contains("Tamoszius hunts"), "the same action, this turn");
    }

    /** Spirit's Touch [AUS]: blocked, so the blocker has an optional maneuver in the resulting combat. */
    @Test
    void spiritsTouchManeuver() {
        Scenario s = Scenario.table("Anna", "Bob");
        int ayelech = s.ready("Anna", "Ayelech", 3);
        int trevon = s.ready("Bob", "Trevon Parker", 3);
        s.hand("Anna", "Mirror Walk");
        s.hand("Bob", "Spirit's Touch");
        s.turn("Anna", Phase.MINION).run("Anna: Ayelech bleeds Bob", "Bob: Trevon Parker blocks",
                "Anna: play Mirror Walk [tha]", "Bob: play Spirit's Touch [AUS]", "Bob: use an optional maneuver");
        assertTrue(s.g.log().contains("Trevon Parker maneuvers to long range"), log(s));
        assertEquals(3, s.c(ayelech).counters(), "hand strikes do nothing at long range");
        assertEquals(3, s.c(trevon).counters());
    }

    /** Without a block, Spirit's Touch gives nothing: the maneuver is for a block-induced combat only (LSJ 20010813). */
    @Test
    void spiritsTouchNeedsTheBlock() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Ayelech", 3);
        s.ready("Bob", "Trevon Parker", 3);
        s.hand("Anna", "Mirror Walk");
        s.hand("Bob", "Spirit's Touch");
        s.turn("Anna", Phase.MINION).run("Anna: Ayelech hunts", "Bob: Trevon Parker blocks",
                "Bob: play Spirit's Touch [AUS]", "Anna: play Mirror Walk [tha]");
        assertTrue(s.g.log().contains("Trevon Parker fails to block"), log(s));
        assertTrue(s.g.pendingManeuvers.isEmpty() && s.g.triggers.isEmpty(), "gone with the action");
    }

    /** Precognition [AUS]: blocked, so the blocker can prevent 1 damage in the first round of the combat. */
    @Test
    void precognitionPrevents() {
        Scenario s = Scenario.table("Anna", "Bob");
        int ayelech = s.ready("Anna", "Ayelech", 3);
        int trevon = s.ready("Bob", "Trevon Parker", 3);
        s.hand("Anna", "Mirror Walk");
        s.hand("Bob", "Precognition");
        s.turn("Anna", Phase.MINION).run("Anna: Ayelech bleeds Bob", "Bob: Trevon Parker blocks",
                "Anna: play Mirror Walk [tha]", "Bob: play Precognition [AUS]", "Bob: use Precognition");
        assertTrue(s.g.log().contains("Trevon Parker prevents 1 damage"), log(s));
        assertEquals(3, s.c(trevon).counters());
        assertEquals(2, s.c(ayelech).counters());
        assertTrue(s.g.lastingAlive().isEmpty(), "the first round is over");
    }
}
