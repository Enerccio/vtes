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
 * Fifth Edition (Companion) (2024): every card runs, a scenario for each kernel piece it brought.
 */
class FifthEditionCompanionTest {

    @Test
    void everyCompanionCardRuns() {
        assertEquals(115, cards("V5C").size(), "the set's cards with its reprints");
        assertEquals(List.of(), problems(cards("V5C")));
    }

    /** Saulot's Healing Touch: rescuing a non-Tremere costs its Salubri 2 less blood, a Tremere's rescue the full 2. */
    @Test
    void healingTouchCheaperRescue() {
        Scenario s = Scenario.table("Anna", "Bob");
        int m = s.ready("Anna", "Malachi", 6);
        s.on("Anna", "Saulot's Healing Touch", m);
        int b = s.torpor("Anna", "Baixinho", 1);
        int t = s.torpor("Anna", "Tarrence Moore", 1);
        s.ready("Bob", "Ayelech", 7);
        assertEquals(0, Torpor.rescueCost(s.g, m, b));
        assertEquals(2, Torpor.rescueCost(s.g, m, t));
    }

    /** Saulot's Guiding Wisdom: an Independent title worth 2 votes. */
    @Test
    void guidingWisdomIsATitle() {
        Scenario s = Scenario.table("Anna", "Bob");
        int m = s.ready("Anna", "Malachi", 6);
        s.on("Anna", "Saulot's Guiding Wisdom", m);
        assertEquals("guiding_wisdom", String.valueOf(s.g.title(m)), log(s));
    }
}
