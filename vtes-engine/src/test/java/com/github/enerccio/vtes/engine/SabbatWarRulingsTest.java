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

    /** Blood of Acid: the damage comes even when its vampire goes to torpor from the opponent's strike (PIB 20150426). */
    @Test
    void bloodOfAcidWhileGoingToTorpor() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Tamoszius", 3);
        int corine = s.ready("Bob", "Corine Marcón", 2);
        s.hand("Bob", "Blood of Acid");
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius bleeds Bob", "Bob: Corine Marcón blocks",
                "Bob: play Blood of Acid [vic] with Corine Marcón");
        assertEquals(Zone.TORPOR, s.c(corine).zone(), log(s));
        assertTrue(log(s).contains("Tamoszius takes 1 damage from Blood of Acid"), log(s));
    }

    /** Ablative Skin requires Fortitude, so it can't prevent damage cards requiring Fortitude can't prevent: Soul Burn's (LSJ 19990216). */
    @Test
    void ablativeSkinAgainstSoulBurn() {
        Scenario s = Scenario.table("Anna", "Bob");
        int ariel = s.ready("Anna", "Ariel", 6);
        s.c(s.on("Anna", "Ablative Skin", ariel)).counters = 3;
        s.ready("Bob", "Gerald Windham", 5);
        s.hand("Bob", "Soul Burn");
        s.turn("Anna", Phase.MINION).run("Anna: Ariel bleeds Bob", "Bob: Gerald Windham blocks",
                "Bob: strike with Soul Burn [tha]");
        assertFalse(offered(s, "Anna", "Ablative Skin"), asked(s) + log(s));

        s = Scenario.table("Anna", "Bob");
        ariel = s.ready("Anna", "Ariel", 6);
        s.c(s.on("Anna", "Ablative Skin", ariel)).counters = 3;
        s.ready("Bob", "Gerald Windham", 5);
        s.turn("Anna", Phase.MINION).run("Anna: Ariel bleeds Bob", "Bob: Gerald Windham blocks");
        assertTrue(offered(s, "Anna", "Ablative Skin"), "against a hand strike: " + asked(s) + log(s));
    }

    /** Bauble can't be burned once its equipment is out of play (RTR 20080808). */
    @Test
    void baubleNeedsItsEquipment() {
        Scenario s = Scenario.table("Anna", "Bob");
        int kathy = s.ready("Anna", "Kathy Glens", 4);
        int ariel = s.ready("Anna", "Ariel", 4);
        int bauble = s.on("Anna", "Bauble", kathy);
        int magnum = s.on("Anna", ".44 Magnum", ariel);
        s.c(bauble).marked = magnum;
        s.turn("Anna", Phase.UNLOCK);
        assertTrue(FinalNightsRulingsTest.pending(s, "Bauble"), FinalNightsRulingsTest.pendingLabels(s));
        // burned another way, the equipment stays (LSJ 20090113-1)
        s.g.burn(bauble);
        assertEquals(Zone.ON_CARD, s.c(magnum).zone(), log(s));

        s = Scenario.table("Anna", "Bob");
        kathy = s.ready("Anna", "Kathy Glens", 4);
        bauble = s.on("Anna", "Bauble", kathy);
        magnum = s.card("Anna", ".44 Magnum", Zone.ASH_HEAP);
        s.c(bauble).marked = magnum;
        s.turn("Anna", Phase.UNLOCK);
        assertFalse(FinalNightsRulingsTest.pending(s, "Bauble"), FinalNightsRulingsTest.pendingLabels(s));
    }

    /** Sabbat Priest: copies add up, the same vampire chosen for both (LSJ 19980225, LSJ 19970707), and a blocker with too little blood burns what it has. */
    @Test
    void sabbatPriestsAddUp() {
        Scenario s = Scenario.table("Anna", "Bob");
        int corine = s.ready("Anna", "Corine Marcón", 4);
        s.ready("Anna", "Ariel", 4);
        int kathy = s.ready("Bob", "Kathy Glens", 1);
        s.hand("Anna", "Sabbat Priest", "Sabbat Priest");
        s.turn("Anna", Phase.MINION).run("Anna: Corine Marcón plays Sabbat Priest", "Bob: no block", "Anna: Corine Marcón",
                "Anna: Sabbat Priest: 1 vote for", "Anna: Ariel plays Sabbat Priest", "Bob: no block", "Anna: Corine Marcón",
                "Anna: Sabbat Priest: 1 vote for");
        s.c(corine).locked = false;
        s.turn("Anna", Phase.MINION).run("Anna: Corine Marcón bleeds Bob", "Bob: Kathy Glens blocks");
        assertTrue(log(s).contains("Kathy Glens attempts to block"), log(s));
        assertEquals(0, s.c(kathy).counters, "two blood owed, the one she has burned: " + log(s));
    }

    /** Tribute to the Master is played with no ready vampire (ANK 20210717). */
    @Test
    void tributeWithNoReadyVampire() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.torpor("Anna", "Kathy Glens", 2);
        s.ready("Bob", "Ariel", 4);
        s.hand("Anna", "Tribute to the Master");
        s.turn("Anna", Phase.MASTER);
        assertTrue(FinalNightsRulingsTest.pending(s, "Tribute to the Master"), FinalNightsRulingsTest.pendingLabels(s));
    }
}
