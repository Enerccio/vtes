package com.github.enerccio.vtes.engine;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Replacement draws (Rulebook p. 16; docs/design.md, Replacement obligations, Drawing from another library): Agaitas'
 * draw from the prey's library, Learjet's additional draw, Visit from the Capuchin's "instead", and the hand rule.
 */
class ReplacementTest {

    static final String AGAITAS = "Agaitas, The Scholar of Antiquities";

    /** Agaitas: the replacement may come from the prey's library, face up, still the prey's card (RTR 19970425). */
    @Test
    void agaitasDrawsFromThePrey() {
        Scenario s = Scenario.table("Anna", "Bob");
        int agaitas = s.ready("Anna", AGAITAS, 4);
        s.hand("Anna", "Villein");
        s.library("Anna", "Deflection");
        int bobs = s.card("Bob", "Bonding", Zone.LIBRARY);
        s.turn("Anna", Phase.MASTER).run("Anna: play Villein", "Anna: " + AGAITAS, "Anna: 2",
                "Anna: draw from Bob's library");
        CardInstance c = s.c(bobs);
        assertEquals(Zone.HAND, c.zone());
        assertEquals(s.seat("Anna"), c.zoneSeat);
        assertEquals(s.seat("Bob"), c.owner());
        assertTrue(c.faceUp(), "put face up in front of you");
        assertEquals(2, s.c(agaitas).counters());
        assertEquals(1, s.g.player(s.seat("Anna")).zone(Zone.LIBRARY).size(), "nothing drawn from Anna's own library");
    }

    /** Without Agaitas the replacement comes from your own library and nothing is asked. */
    @Test
    void ownLibraryWithoutAsking() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Ayelech", 4);
        s.hand("Anna", "Villein");
        int own = s.card("Anna", "Deflection", Zone.LIBRARY);
        s.library("Bob", "Bonding");
        s.turn("Anna", Phase.MASTER).run("Anna: play Villein", "Anna: Ayelech", "Anna: 2");
        assertEquals(Zone.HAND, s.c(own).zone());
        assertTrue(s.asked("Anna", "replace").isEmpty());
    }

    /**
     * LSJ 20020718: Agaitas works only when the card is played, so a delayed replacement ("do not replace until your next
     * discard phase", Liquidation) is drawn from your own library when it comes.
     */
    @Test
    void agaitasNotForADelayedReplacement() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", AGAITAS, 4);
        s.hand("Anna", "Liquidation");
        for (int i = 0; i < 7; i++) {
            s.library("Anna", "Deflection");
        }
        int own = s.card("Anna", "Bonding", Zone.LIBRARY);
        int bobs = s.card("Bob", "Bonding", Zone.LIBRARY);
        // Agaitas is Sabbat with no path, so the influence phase asks (the Sabbat paths)
        s.turn("Anna", Phase.MASTER).run("Anna: play Liquidation", "Anna: end the minion phase", "Anna: end the influence phase");
        assertEquals(33, s.pool("Anna"), "Liquidation: 7 library cards burned, 3 pool");
        assertEquals(Phase.DISCARD, s.g.phase(), "the run stops at the discard phase");
        assertEquals(Zone.HAND, s.c(own).zone(), "replaced as the discard phase starts, from Anna's own library");
        assertEquals(Zone.LIBRARY, s.c(bobs).zone());
        assertTrue(s.asked("Anna", "replace").isEmpty(), "no choice of library for a delayed replacement");
    }

    /**
     * LSJ 20100304: once Agaitas is burned, the prey's cards in front of you can still be played and discarded (to their
     * owner's ash heap), but no new draws come from the prey's library.
     */
    @Test
    void afterAgaitasIsBurned() {
        Scenario s = Scenario.table("Anna", "Bob");
        int ayelech = s.ready("Anna", "Ayelech", 4);
        int agaitas = s.card("Anna", AGAITAS, Zone.ASH_HEAP);
        int villein = s.card("Bob", "Villein", Zone.LIBRARY);
        s.g.move(villein, Zone.HAND, s.seat("Anna"));
        s.c(villein).faceUp = true;
        int bobsCard = s.card("Bob", "Bonding", Zone.LIBRARY);
        s.g.move(bobsCard, Zone.HAND, s.seat("Anna"));
        s.c(bobsCard).faceUp = true;
        int own = s.card("Anna", "Deflection", Zone.LIBRARY);
        s.library("Bob", "Deflection");
        assertEquals(Zone.ASH_HEAP, s.c(agaitas).zone());
        s.turn("Anna", Phase.MASTER).run("Anna: play Villein", "Anna: Ayelech", "Anna: 2", "Anna: end the minion phase",
                "Anna: discard Bonding");
        assertEquals(ayelech, s.c(villein).host(), "the prey's face-up card is still played");
        assertEquals(Zone.HAND, s.c(own).zone(), "replaced from Anna's own library");
        assertTrue(s.asked("Anna", "replace").isEmpty(), "Bob's library is no longer offered");
        assertEquals(Zone.ASH_HEAP, s.c(bobsCard).zone());
        assertEquals(s.seat("Bob"), s.c(bobsCard).zoneSeat, "discarded to its owner's ash heap");
    }

    /**
     * Learjet: drawing to replace a card the bearer played as the acting minion, its controller may draw an additional
     * card and discard afterward, decided after seeing the replacement (LSJ 20050224-4); the additional card comes from
     * their own library even with Agaitas (LSJ 20011202). With the Agaitas draw, discarding the prey's card sends it to
     * the prey's ash heap.
     */
    @Test
    void learjetWithAgaitas() {
        Scenario s = Scenario.table("Anna", "Bob");
        int agaitas = s.ready("Anna", AGAITAS, 4);
        s.on("Anna", "Learjet", agaitas);
        s.hand("Anna", "Inevitability of the Void", "Deflection", "Deflection", "Deflection", "Deflection", "Deflection",
                "Deflection");
        int own = s.card("Anna", "Bonding", Zone.LIBRARY);
        int bobs = s.card("Bob", "Villein", Zone.LIBRARY);
        for (int i = 0; i < 7; i++) {
            s.hand("Bob", "Deflection"); // a full hand: the hand rule draws nothing from Bob's library
        }
        s.g.handRule = true;
        s.turn("Anna", Phase.MINION).run("Anna: " + AGAITAS + " bleeds Bob", "Anna: play Inevitability of the Void [aus]",
                "Anna: draw from Bob's library", "Anna: draw an additional card", "Anna: discard Villein");
        assertEquals(Zone.HAND, s.c(own).zone(), "the additional card, from Anna's own library");
        assertEquals(Zone.ASH_HEAP, s.c(bobs).zone());
        assertEquals(s.seat("Bob"), s.c(bobs).zoneSeat, "the prey's card, discarded to the prey's ash heap");
        assertEquals(7, s.g.player(s.seat("Anna")).zone(Zone.HAND).size());
        assertEquals(28, s.pool("Bob"), "bleed 1 + 1");
    }

    /** Learjet's draw is only for cards the bearer played as the acting minion: a master card gets none. */
    @Test
    void learjetNotForAMasterCard() {
        Scenario s = Scenario.table("Anna", "Bob");
        int ayelech = s.ready("Anna", "Ayelech", 4);
        s.on("Anna", "Learjet", ayelech);
        s.hand("Anna", "Villein");
        s.library("Anna", "Deflection", "Deflection");
        s.turn("Anna", Phase.MASTER).run("Anna: play Villein", "Anna: Ayelech", "Anna: 2");
        assertTrue(s.asked("Anna", "replace.extra").isEmpty());
    }

    /**
     * Visit from the Capuchin: +1 hand size for each counter, so the hand is drawn up (p. 16); each later replacement
     * of another card is replaced by burning a counter. With Agaitas, the player chooses which applies (ANK 20200905).
     */
    @Test
    void capuchin() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Ayelech", 4);
        s.hand("Anna", "Visit from the Capuchin", "Villein", "Deflection", "Deflection", "Deflection", "Deflection",
                "Deflection");
        for (int i = 0; i < 8; i++) {
            s.library("Anna", "Bonding");
        }
        for (int i = 0; i < 7; i++) {
            s.hand("Bob", "Deflection");
        }
        s.g.handRule = true;
        s.turn("Anna", Phase.MASTER).run("Anna: play Visit from the Capuchin");
        int capuchin = s.g.player(s.seat("Anna")).zone(Zone.IN_PLAY).getFirst();
        assertEquals(4, s.c(capuchin).counters());
        assertEquals(11, s.g.handSize(s.seat("Anna")));
        assertEquals(11, s.g.player(s.seat("Anna")).zone(Zone.HAND).size(), "replaced, then drawn up to 11");
        assertEquals(3, s.g.player(s.seat("Anna")).zone(Zone.LIBRARY).size());
    }

    @Test
    void capuchinReplacesTheDraw() {
        Scenario s = Scenario.table("Anna", "Bob");
        int agaitas = s.ready("Anna", AGAITAS, 4);
        int capuchin = s.card("Anna", "Visit from the Capuchin", Zone.IN_PLAY);
        s.c(capuchin).counters = 4;
        s.hand("Anna", "Villein");
        s.library("Anna", "Bonding");
        s.library("Bob", "Bonding");
        s.turn("Anna", Phase.MASTER).answer("Anna: play Villein").answer("Anna: " + AGAITAS).answer("Anna: 2");
        List<String> options = s.labels();
        assertEquals(2, options.size(), "Capuchin or Agaitas, the player's choice; no plain draw: " + options);
        assertFalse(options.contains("draw from your library"));
        s.run("Anna: instead: Visit from the Capuchin");
        assertEquals(3, s.c(capuchin).counters());
        assertEquals(0, s.g.player(s.seat("Anna")).zone(Zone.HAND).size(), "nothing drawn");
        assertEquals(2, s.c(agaitas).counters());
    }
}
