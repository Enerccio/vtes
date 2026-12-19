package com.github.enerccio.vtes.engine;

import org.junit.jupiter.api.Test;

import java.util.List;

import static com.github.enerccio.vtes.engine.AncientHeartsTest.problems;
import static com.github.enerccio.vtes.engine.FallOfLondonTest.cards;
import static com.github.enerccio.vtes.engine.DeckRulingsTest.log;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Sabbat V5 (2025): every card runs, a scenario for each kernel piece it brought.
 */
class SabbatV5Test {

    @Test
    void everySabbatV5CardRuns() {
        assertEquals(146, cards("SV5").size(), "the set's cards with its reprints");
        assertEquals(List.of(), problems(cards("SV5")));
    }

    /** Privileged Position needs two ready vampires on the Path of Power and the Inner Voice. */
    @Test
    void privilegedPositionNeedsTwoFollowers() {
        Scenario s = Scenario.table("Anna", "Bob");
        int a = s.ready("Anna", "Klaus Konrecht", 8);
        s.c(a).path = "Power and the Inner Voice";
        int b = s.ready("Anna", "Conchita Morales", 5);
        s.hand("Anna", "Privileged Position");
        s.pool("Anna", 10);
        s.ready("Bob", "Ayelech", 7);
        s.turn("Anna", Phase.MASTER).run();
        assertFalse(DeckRulingsTest.offered(s, "Anna", "Privileged Position"), DeckRulingsTest.asked(s));
        Scenario t = Scenario.table("Anna", "Bob");
        t.c(t.ready("Anna", "Klaus Konrecht", 8)).path = "Power and the Inner Voice";
        t.c(t.ready("Anna", "Conchita Morales", 5)).path = "Power and the Inner Voice";
        t.hand("Anna", "Privileged Position");
        t.pool("Anna", 10);
        t.ready("Bob", "Ayelech", 7);
        t.turn("Anna", Phase.MASTER).run("Anna: play Privileged Position");
        assertTrue(t.g.player(t.seat("Anna")).zone(Zone.IN_PLAY).stream().anyMatch(x -> t.g.name(x).equals("Privileged Position")), log(t));
    }

    /** Forward Momentum gains a counter after a successful bleed by a vampire on the Path of Cathari. */
    @Test
    void forwardMomentumCountsCathariBleeds() {
        Scenario s = Scenario.table("Anna", "Bob");
        int k = s.ready("Anna", "Klaus Konrecht", 8);
        s.c(k).path = "Cathari";
        int f = s.card("Anna", "Forward Momentum", Zone.IN_PLAY);
        s.turn("Anna", Phase.MINION).run("Anna: Klaus Konrecht bleeds Bob");
        assertEquals(1, s.c(f).counters, log(s));
    }
}
