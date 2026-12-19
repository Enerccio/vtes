package com.github.enerccio.vtes.engine;

import org.junit.jupiter.api.Test;

import static com.github.enerccio.vtes.engine.DeckRulingsTest.asked;
import static com.github.enerccio.vtes.engine.DeckRulingsTest.offered;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Scenarios for the rulings of Thirtieth Anniversary's cards. */
class ThirtiethAnniversaryRulingsTest {

    /** Loup is usable even when no stealth is needed (LSJ 20011214-2). */
    @Test
    void loupWithNoStealthNeeded() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Nik Sikko", 3);
        s.hand("Anna", "Loup");
        s.turn("Anna", Phase.MINION).run("Anna: Nik Sikko bleeds Bob");
        assertTrue(offered(s, "Anna", "Loup"), asked(s));
    }
}
