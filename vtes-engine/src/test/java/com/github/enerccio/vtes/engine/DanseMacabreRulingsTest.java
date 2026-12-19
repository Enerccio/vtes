package com.github.enerccio.vtes.engine;

import org.junit.jupiter.api.Test;

import static com.github.enerccio.vtes.engine.DeckRulingsTest.log;
import static com.github.enerccio.vtes.engine.DeckRulingsTest.offered;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Danse Macabre: a scenario for each ruling on its cards. */
class DanseMacabreRulingsTest {

    /** Public Vilification with less than 3 blood on the target: the blood there is moved as allocated (LSJ 20010606). */
    @Test
    void publicVilificationWithLessBlood() {
        Scenario s = Scenario.table("Anna", "Bob");
        int aeron = s.ready("Anna", "Aeron", 4);
        int t = s.ready("Bob", "Tamoszius", 2);
        s.hand("Anna", "Public Vilification");
        s.turn("Anna", Phase.MINION).run("Anna: Aeron plays Public Vilification", "Anna: Tamoszius", "Anna: 1 point to Aeron",
                "Anna: 1 point to Aeron", "Anna: 1 point to Aeron", "Anna: Aeron: 2 votes for");
        assertEquals(6, s.c(aeron).counters, log(s));
        assertEquals(0, s.c(t).counters, log(s));
    }

    /** Under Siege may give its intercept to a vampire already unlocked (PIB 20150216). */
    @Test
    void underSiegeOnAnUnlockedVampire() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Aaron Bathurst", 3);
        int siege = s.card("Anna", "Under Siege", Zone.IN_PLAY);
        s.c(siege).counters = 3;
        s.ready("Bob", "Tamoszius", 4);
        s.turn("Bob", Phase.MINION).run("Bob: Tamoszius bleeds Anna", "Anna: use Under Siege \"block\"", "Anna: Aaron Bathurst");
        assertTrue(log(s).contains("Aaron Bathurst attempts to block"), log(s));
        assertEquals(2, s.c(siege).counters, log(s));
    }

    /** Carolina Vález is immune to an ally's damage in the unlock phase (Abyssal Hunter, ANK 20210228). */
    @Test
    void carolinaValezImmuneToAbyssalHunter() {
        Scenario s = Scenario.table("Anna", "Bob");
        int c = s.ready("Anna", "Carolina Vález", 5);
        s.card("Anna", "Abyssal Hunter", Zone.READY);
        s.turn("Anna", Phase.UNLOCK).run("Anna: Carolina Vález");
        assertEquals(5, s.c(c).counters, log(s));
    }

    /** De Sade: the blood is burned as votes are first cast against, not when they are changed later (ANK 20221019). */
    @Test
    void deSadeOnlyForTheFirstCast() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "De Sade", 6);
        int alfred = s.ready("Bob", "Alfred Benezri", 4);
        s.ready("Bob", "Tamoszius", 5);
        s.hand("Anna", "Public Vilification", "Kindred Manipulation");
        s.turn("Anna", Phase.MINION).run("Anna: De Sade plays Public Vilification", "Anna: Tamoszius", "Anna: 1 point to De Sade",
                "Anna: 1 point to De Sade", "Anna: 1 point to De Sade", "Bob: Alfred Benezri: 1 vote against",
                "Anna: play Kindred Manipulation with De Sade", "Anna: Alfred Benezri");
        assertTrue(log(s).contains("Kindred Manipulation"), log(s));
        assertEquals(3, s.c(alfred).counters, log(s));
    }

    /** Drozodny names the political action card as the action is announced (LSJ 20010627): none, no action. */
    @Test
    void drozodnyNamesTheCard() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Drozodny", 4);
        s.turn("Anna", Phase.MINION);
        assertFalse(s.labels().stream().anyMatch(l -> l.contains("fetch")), s.labels().toString());
        Scenario t = Scenario.table("Anna", "Bob");
        t.ready("Anna", "Drozodny", 4);
        int k = t.card("Anna", "Kine Resources Contested", Zone.ASH_HEAP);
        t.turn("Anna", Phase.MINION).run("Anna: Drozodny action: fetch", "Anna: Kine Resources Contested");
        assertEquals(Zone.HAND, t.c(k).zone(), log(t));
    }

    /** Karif al Numair's ability works while he is in torpor (LSJ 20011022). */
    @Test
    void karifAlNumairFromTorpor() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.torpor("Anna", "Karif al Numair", 2);
        int g = s.ready("Anna", "Gerald FitzGerald", 4);
        s.c(g).locked = true;
        s.turn("Anna", Phase.MINION).run("Anna: use Karif al Numair \"lock or unlock\"", "Anna: Gerald FitzGerald", "Anna: unlock");
        assertFalse(s.c(g).locked, log(s));
    }

    /** Synner-G unlocks after an electronic equipment is equipped from hand another way: Pier 13 (PIB 20150105-2). */
    @Test
    void synnerGWithPier13() {
        Scenario s = Scenario.table("Anna", "Bob");
        int sg = s.ready("Anna", "Synner-G", 4);
        s.c(sg).locked = true;
        s.on("Anna", "Pier 13, Port of Baltimore", sg);
        s.hand("Anna", "Laptop Computer");
        s.turn("Anna", Phase.INFLUENCE).run("Anna: use Pier 13, Port of Baltimore \"equip\"", "Anna: Laptop Computer", "Anna: yes");
        assertFalse(s.c(sg).locked, log(s));
    }
}
