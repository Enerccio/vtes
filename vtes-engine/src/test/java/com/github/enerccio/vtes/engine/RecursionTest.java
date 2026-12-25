package com.github.enerccio.vtes.engine;

import org.junit.jupiter.api.Test;

import java.util.List;

import static com.github.enerccio.vtes.engine.WakeTest.log;
import static com.github.enerccio.vtes.engine.WakeTest.offered;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Recursions, the discard phase action of limited play (VEKN tournament rules 7.2.2). */
class RecursionTest {

    private static Scenario table(int recursions) {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Tamoszius", 3);
        s.hand("Anna", "Deflection");
        for (String c : List.of("Govern the Unaligned", "Conditioning", "Blood Doll", "Seduction")) {
            s.card("Anna", c, Zone.ASH_HEAP);
        }
        s.card("Anna", "Kathy Glens", Zone.ASH_HEAP);
        s.g.recursions(recursions);
        return s;
    }

    private static int size(Scenario s, String who, Zone zone) {
        return s.g.player(s.seat(who)).cards(zone).size();
    }

    /** The library cards of the ash heap go back, the vampire stays; it takes the phase's one action, and the hand is drawn up again. */
    @Test
    void shufflesTheAshHeap() {
        Scenario s = table(2);
        s.g.handRule = true;
        s.turn("Anna", Phase.DISCARD).run("Anna: recursion");
        assertEquals(1, size(s, "Anna", Zone.ASH_HEAP), log(s));
        assertEquals(5, size(s, "Anna", Zone.HAND), "the hand was short: " + log(s));
        assertEquals(0, size(s, "Anna", Zone.LIBRARY), log(s));
        assertEquals(1, s.g.player(s.seat("Anna")).recursions, log(s));
        assertEquals(1, s.asked("Anna", "discard").size(), "its one discard phase action is used");
        assertTrue(log(s).contains("Anna uses a recursion: 4 cards of the ash heap shuffled into the library, 1 left"), log(s));
    }

    /** "Whether or not there are any cards left in the player's library": not only when it is empty. */
    @Test
    void withCardsLeftInTheLibrary() {
        Scenario s = table(1);
        s.card("Anna", "Majesty", Zone.LIBRARY);
        s.turn("Anna", Phase.DISCARD).run("Anna: recursion");
        assertEquals(5, size(s, "Anna", Zone.LIBRARY), log(s));
        assertEquals(0, s.g.view(0).recursions(0));
        Scenario after = table(1);
        after.g.player(after.seat("Anna")).recursions = 0;
        after.turn("Anna", Phase.DISCARD).run();
        assertEquals(List.of("discard Deflection", "end the discard phase"), after.labels(), "the last one is used");
    }

    @Test
    void notWithoutTheSettingNorForNothing() {
        Scenario s = table(0);
        s.turn("Anna", Phase.DISCARD).run();
        assertEquals(List.of("discard Deflection", "end the discard phase"), s.labels());
        Scenario empty = Scenario.table("Anna", "Bob");
        empty.hand("Anna", "Deflection");
        empty.g.recursions(1);
        empty.turn("Anna", Phase.DISCARD).run();
        assertEquals(List.of("discard Deflection", "end the discard phase"), empty.labels(), "no library card in the ash heap");
    }

    /** "A player cannot attempt to withdraw if he or she has any recursions left." */
    @Test
    void whoHasOneLeftCannotWithdraw() {
        for (int left : new int[]{0, 1}) {
            Scenario s = Scenario.table("Anna", "Bob", "Carl");
            s.ready("Bob", "Kathy Glens", 3);
            s.hand("Bob", "Deflection");
            s.g.recursions(left);
            s.g.handRule = true;
            s.turn("Bob", Phase.UNLOCK).run();
            assertEquals(left == 0, offered(s, "Bob", "unlock", "announce the intent to withdraw"), log(s));
        }
    }

    /** A copy of the game has its own; the setting stays with the game. */
    @Test
    void copied() {
        Scenario s = table(3);
        Game copy = s.g.copy();
        copy.player(0).recursions--;
        assertEquals(3, s.g.view(0).recursions(0));
        assertEquals(2, copy.view(0).recursions(0));
        assertTrue(copy.view(0).limited());
        assertEquals(3, copy.recursions());
    }
}
