package com.github.enerccio.vtes.engine;

import org.junit.jupiter.api.Test;

import static com.github.enerccio.vtes.engine.DeckRulingsTest.log;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The rulings of Sabbat Preconstructed and the promos up to the 2020 Promo Pack 2, each a scenario. */
class SabbatPreconstructedRulingsTest {

    /** Merged Menele is Independent: the base one in play changes sect as it merges, its anarch token burned (ANK 20180524). */
    @Test
    void meneleBecomesIndependentAsHeMerges() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.pool("Anna", 10);
        int base = s.g.newCard(200975, s.seat("Anna"), Zone.READY);
        s.c(base).counters = 5;
        s.c(base).sect = "Anarch";
        s.g.newCard(200976, s.seat("Anna"), Zone.UNCONTROLLED);
        s.turn("Anna", Phase.INFLUENCE);
        s.g.player(s.seat("Anna")).transfers = 4;
        s.run("Anna: merge Menele with Menele");
        assertEquals("Independent", s.g.sect(base), log(s));
    }

    /** Merged Yazid Tamari is an Anarch, Black Hand and a Seraph: the base one in play changes sect as it merges (ANK 20180524). */
    @Test
    void yazidTamariBecomesAnarchAsHeMerges() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.pool("Anna", 10);
        int base = s.g.newCard(201485, s.seat("Anna"), Zone.READY);
        s.c(base).counters = 5;
        s.g.newCard(201486, s.seat("Anna"), Zone.UNCONTROLLED);
        s.turn("Anna", Phase.INFLUENCE);
        s.g.player(s.seat("Anna")).transfers = 4;
        s.run("Anna: merge Yazid Tamari with Yazid Tamari");
        assertEquals("Anarch", s.g.sect(base), log(s));
        assertTrue(s.g.blackHand(base), log(s));
        assertTrue(s.g.seraph(base), log(s));
    }
}
