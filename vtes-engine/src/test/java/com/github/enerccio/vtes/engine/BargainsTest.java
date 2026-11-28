package com.github.enerccio.vtes.engine;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Bargains (docs/design.md, Bots → Bargains): the engine asks for them, keeps the promises on record and notes when one
 * is broken, but never stops a player from breaking one (the rules don't enforce table deals).
 */
class BargainsTest {

    private static Scenario table() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Ayelech", 3);
        s.ready("Bob", "Tamoszius", 4);
        s.g.bargains(true);
        return s;
    }

    /** The turn player offers a truce, the prey accepts: two promises for the turn, on public record. */
    @Test
    void aTruceIsStruck() {
        Scenario s = table();
        s.turn("Anna", Phase.MINION).run("Anna: offer:", "Bob: accept");
        assertEquals(2, s.g.promises.size());
        assertTrue(s.g.log.stream().anyMatch(l -> l.contains("Anna and Bob strike a truce")));
        assertTrue(Bargains.active(s.g, s.seat("Anna"), Bargains.NO_BLEED, s.seat("Bob")));
        assertTrue(Bargains.active(s.g, s.seat("Bob"), Bargains.NO_BLOCK, s.seat("Anna")));
        // the promises last the turn only
        s.g.turnNumber++;
        assertFalse(Bargains.active(s.g, s.seat("Anna"), Bargains.NO_BLEED, s.seat("Bob")));
    }

    /** A bleed against the promise is still a legal action: the engine records the promise as broken. */
    @Test
    void aBleedBreaksTheTruce() {
        Scenario s = table();
        s.turn("Anna", Phase.MINION).run("Anna: offer:", "Bob: accept", "Anna: Ayelech bleeds Bob");
        assertEquals(29, s.pool("Bob")); // Ayelech bleeds for 1
        assertTrue(s.g.log.stream().anyMatch(l -> l.contains("Anna breaks the bargain with Bob (no bleed)")));
        assertTrue(s.g.promises.stream().anyMatch(p -> p.broken() && p.kind().equals(Bargains.NO_BLEED)));
    }

    /** The prey blocking the turn player's undirected action breaks its side of it. */
    @Test
    void aBlockBreaksTheTruce() {
        Scenario s = table();
        s.turn("Anna", Phase.MINION).run("Anna: offer:", "Bob: accept", "Anna: Ayelech hunts", "Bob: Tamoszius blocks");
        assertTrue(s.g.log.stream().anyMatch(l -> l.contains("Bob breaks the bargain with Anna (no block)")));
    }

    /** When the turn player makes no offer, the prey may; a declined truce is not offered back. */
    @Test
    void thePreyMayOfferAndBeDeclined() {
        Scenario s = table();
        s.turn("Anna", Phase.MINION).run("Anna: no offer", "Bob: offer:", "Anna: decline");
        assertTrue(s.g.promises.isEmpty());
        assertTrue(s.g.log.stream().anyMatch(l -> l.contains("Anna declines the truce")));
        assertEquals(1, s.asked("Bob", "bargain.offer").size());
    }

    /** Off by default: no bargaining questions, so older saved games replay as they were. */
    @Test
    void offByDefault() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Ayelech", 3);
        s.turn("Anna", Phase.MINION).run("Anna: Ayelech bleeds Bob");
        assertTrue(s.asked("Anna", "bargain.offer").isEmpty());
        assertEquals(29, s.pool("Bob")); // Ayelech bleeds for 1
    }
}
