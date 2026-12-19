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
 * New Blood III (2025): every card runs, a scenario for each kernel piece it brought.
 */
class NewBloodThreeTest {

    @Test
    void everyNewBloodThreeCardRuns() {
        assertEquals(131, cards("NB3").size(), "the set's cards with its reprints");
        assertEquals(List.of(), problems(cards("NB3")));
    }

    /** Roger de Camden: a card requiring Oblivion costs him 1 less blood (a Hecata card or an Oblivion one). */
    @Test
    void rogerPaysLessForOblivion() {
        Scenario s = Scenario.table("Anna", "Bob");
        int r = AnarchsTest.put(s, "Anna", 201732, Zone.READY, 5);
        s.hand("Anna", "Bone Shambler");
        s.ready("Bob", "Ayelech", 7);
        s.turn("Anna", Phase.MINION).run("Anna: Roger de Camden recruits Bone Shambler [obl]", "Bob: no block");
        assertEquals(5, s.c(r).counters, log(s));
    }
}
