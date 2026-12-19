package com.github.enerccio.vtes.engine;

import org.junit.jupiter.api.Test;

import java.util.List;

import static com.github.enerccio.vtes.engine.AncientHeartsTest.problems;
import static com.github.enerccio.vtes.engine.FallOfLondonTest.cards;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Thirtieth Anniversary (2024): every card runs, a scenario for each kernel piece it brought.
 */
class ThirtiethAnniversaryTest {

    @Test
    void everyThirtiethCardRuns() {
        assertEquals(55, cards("30th").size(), "the set's cards with its reprints");
        assertEquals(List.of(), problems(cards("30th")));
    }
}
