package com.github.enerccio.vtes.engine;

import org.junit.jupiter.api.Test;

import static com.github.enerccio.vtes.engine.AnarchsRulingsTest.offered;
import static com.github.enerccio.vtes.engine.DeckRulingsTest.log;
import static com.github.enerccio.vtes.engine.FinalNightsRulingsTest.asked;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The rulings of the Sabbat War cards (2000) that no other scenario covers, one scenario each. */
class SabbatWarRulingsTest {

    /** Blanket of Night [OBT]: only by the acting minion's controller (LSJ 19990425), each of their vampires may play one (ANK 20200515). */
    @Test
    void blanketOfNightByTheActingController() {
        Scenario s = Scenario.table("Anna", "Bob", "Carl");
        s.ready("Anna", "Kathy Glens", 5);
        s.ready("Anna", "Guido Lucciano", 5);
        s.ready("Anna", "Lord Vauxhall", 7);
        s.ready("Bob", "Caliban", 6);
        s.ready("Carl", "Agrippina", 4);
        s.hand("Anna", "Blanket of Night", "Blanket of Night");
        s.hand("Carl", "Blanket of Night");
        s.turn("Anna", Phase.MINION).run("Anna: Kathy Glens bleeds Bob", "Bob: Caliban blocks");
        assertTrue(offered(s, "Anna", "Blanket of Night [OBT] with Guido Lucciano"), asked(s) + log(s));
        assertTrue(offered(s, "Anna", "Blanket of Night [OBT] with Lord Vauxhall"), asked(s));
        assertFalse(offered(s, "Carl", "Blanket of Night"), asked(s));
    }

    /** Bloodform [VIC]: immune means unpreventable damage is not inflicted either (LSJ 20010627). */
    @Test
    void bloodformImmuneToUnpreventableDamage() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Ariel", 5);
        int caliban = s.ready("Bob", "Caliban", 6);
        s.hand("Anna", "Blissful Agony");
        s.hand("Bob", "Bloodform");
        s.turn("Anna", Phase.MINION).run("Anna: Ariel bleeds Bob", "Bob: Caliban blocks", "Bob: play Bloodform [VIC]",
                "Anna: play Blissful Agony [val] with Ariel");
        assertTrue(log(s).contains("Bloodform") && log(s).contains("Blissful Agony"), log(s) + asked(s));
        assertEquals(6, s.c(caliban).counters, log(s));
    }

    /** Courier looks at the card even when locked (LSJ 20001102). */
    @Test
    void courierLooksWhenLocked() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Kathy Glens", 5);
        int courier = s.ready("Anna", "Courier", 1);
        s.c(courier).locked = true;
        s.library("Bob", "Kevlar Vest");
        s.turn("Anna", Phase.MINION).run("Anna: Kathy Glens bleeds Bob");
        assertTrue(log(s).contains("looks at"), log(s) + asked(s));
    }

    /** Hidden Lurker: not against a blocker on its way to torpor (LSJ 20100604-1). */
    @Test
    void hiddenLurkerNotWithATorporedBlocker() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Kathy Glens", 5);
        s.ready("Anna", "Agrippina", 4);
        s.ready("Bob", "Caliban", 0);
        s.hand("Anna", "Hidden Lurker");
        s.turn("Anna", Phase.MINION).run("Anna: Kathy Glens bleeds Bob", "Bob: Caliban blocks");
        assertTrue(log(s).contains("torpor"), log(s));
        assertFalse(offered(s, "Anna", "Hidden Lurker"), asked(s) + log(s));

        Scenario t = Scenario.table("Anna", "Bob");
        t.ready("Anna", "Kathy Glens", 5);
        t.ready("Anna", "Agrippina", 4);
        t.ready("Bob", "Caliban", 6);
        t.hand("Anna", "Hidden Lurker");
        t.turn("Anna", Phase.MINION).run("Anna: Kathy Glens bleeds Bob", "Bob: Caliban blocks");
        assertTrue(offered(t, "Anna", "Hidden Lurker"), asked(t) + log(t));
    }

    /** Lunatic Eruption: burning it is directed at the bearer's controller (LSJ 20010328). */
    @Test
    void lunaticEruptionBurnIsDirected() {
        Scenario s = Scenario.table("Anna", "Bob", "Carl");
        s.ready("Anna", "Kathy Glens", 5);
        int caliban = s.ready("Bob", "Caliban", 6);
        s.on("Carl", "Lunatic Eruption", caliban);
        s.ready("Carl", "Agrippina", 4);
        s.turn("Anna", Phase.MINION).run("Anna: Kathy Glens others Lunatic Eruption", "Anna: Bob");
        assertTrue(offered(s, "Bob", "Caliban blocks"), asked(s) + log(s));
        assertFalse(offered(s, "Carl", "Agrippina blocks"), asked(s));
    }

    /** Restructure [DEM] steals an ally whatever its requirements (TOM 19960226-1). */
    @Test
    void restructureIgnoresRequirements() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Apache Jones", 5);
        int garou = s.ready("Bob", "Renegade Garou", 3);
        s.hand("Anna", "Restructure");
        s.turn("Anna", Phase.MINION).run("Anna: Apache Jones plays Restructure [DEM]", "Anna: Bob", "Anna: Renegade Garou");
        assertEquals(s.seat("Anna"), s.g.controller(garou), log(s) + asked(s));
    }
}
