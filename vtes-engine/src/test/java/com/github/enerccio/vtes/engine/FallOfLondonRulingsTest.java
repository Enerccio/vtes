package com.github.enerccio.vtes.engine;

import org.junit.jupiter.api.Test;

import static com.github.enerccio.vtes.engine.DeckRulingsTest.log;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The rulings of Fall of London, New Blood II and the promos ported with them, one scenario each. */
class FallOfLondonRulingsTest {

    /** Enhanced Coagulant stays with its bearer when its strike is dodged (ANK 20220923). */
    @Test
    void coagulantStaysWhenDodged() {
        Scenario s = Scenario.table("Anna", "Bob");
        int a = s.ready("Anna", "Abraham Mellon", 5);
        int e = s.on("Anna", "Enhanced Coagulant", a);
        int b = s.ready("Bob", "Brandon Grime", 8);
        s.hand("Bob", "Dodge");
        s.turn("Anna", Phase.MINION).run("Anna: Abraham Mellon bleeds Bob", "Bob: Brandon Grime blocks", "Anna: Enhanced Coagulant",
                "Bob: Dodge");
        assertTrue(s.c(a).attached.contains(e), log(s));
        assertEquals(8, s.c(b).counters, log(s));
    }

    /** Enhanced Coagulant can't be used against an ally (ANK 20220818). */
    @Test
    void coagulantNotAgainstAnAlly() {
        Scenario t = Scenario.table("Anna", "Bob");
        int a2 = t.ready("Anna", "Abraham Mellon", 5);
        t.on("Anna", "Enhanced Coagulant", a2);
        t.ready("Bob", "Muddled Vampire Hunter", 1);
        t.turn("Anna", Phase.MINION).run("Anna: Abraham Mellon bleeds Bob", "Bob: Muddled Vampire Hunter blocks");
        assertFalse(t.asked("Anna", "combat.strike").stream().anyMatch(q -> q.toString().contains("Enhanced Coagulant")), log(t));
    }

    /** Once used, Enhanced Coagulant is no weapon any more: its new bearer can't strike with it (ANK 20220818). */
    @Test
    void coagulantNoWeaponOnceUsed() {
        Scenario s = Scenario.table("Anna", "Bob");
        int a = s.ready("Anna", "Abraham Mellon", 5);
        int b = s.ready("Bob", "Brandon Grime", 8);
        int e = s.on("Bob", "Enhanced Coagulant", b);
        s.c(e).kinds.put("coagulant", 1);
        s.turn("Anna", Phase.MINION).run("Anna: Abraham Mellon bleeds Bob", "Bob: Brandon Grime blocks");
        assertFalse(s.asked("Bob", "combat.strike").stream().anyMatch(q -> q.toString().contains("Enhanced Coagulant")), log(s));
    }

    /** Mobile HQ locks as its ally's action is announced, so it stays locked when the action is blocked (ANK 20221102). */
    @Test
    void mobileHqLockedEvenIfBlocked() {
        Scenario s = Scenario.table("Anna", "Bob");
        int hq = s.card("Anna", "Mobile HQ, Operation Antigen", Zone.IN_PLAY);
        s.ready("Anna", "Valerie Diaz, Antigen Commander", 3);
        s.ready("Bob", "Brandon Grime", 8);
        s.turn("Anna", Phase.MINION).run("Anna: Valerie Diaz, Antigen Commander others Mobile HQ", "Anna: Bob", "Anna: Brandon Grime",
                "Bob: Brandon Grime blocks");
        assertTrue(s.c(hq).locked, log(s));
    }

    /** Lambach's search is an equip action (TOM 19960130). */
    @Test
    void lambachTakesAnEquipAction() {
        Scenario s = Scenario.table("Anna", "Bob");
        AnarchsTest.put(s, "Anna", 200811, Zone.READY, 4);
        s.library("Anna", "Eye of Hazimel");
        s.ready("Bob", "Brandon Grime", 4);
        s.turn("Anna", Phase.MINION).run("Anna: Lambach action: eye", "Bob: no block", "Anna: Eye of Hazimel");
        assertTrue(s.g.log.stream().anyMatch(l -> l.contains("takes an action: equip")), log(s));
    }

    /** Lambach merged is Independent, the advanced card's sect, though the base was the one in play (ANK 20180524). */
    @Test
    void lambachMergedIsIndependent() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.pool("Anna", 10);
        int base = s.g.newCard(200810, s.seat("Anna"), Zone.READY);
        s.c(base).counters = 5;
        s.g.newCard(200811, s.seat("Anna"), Zone.UNCONTROLLED);
        s.turn("Anna", Phase.INFLUENCE);
        s.g.player(s.seat("Anna")).transfers = 4;
        s.run("Anna: merge Lambach with Lambach");
        assertEquals("Independent", s.g.sect(base), log(s));
    }

    /** Maila's stealth is once during each of your turns (ANK 20230122). */
    @Test
    void mailaOnceEachTurn() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Maila", 3);
        int a = s.ready("Anna", "Abraham Mellon", 5);
        s.hand("Anna", "Kine Resources Contested", "Kine Resources Contested");
        s.ready("Bob", "Brandon Grime", 4);
        s.ready("Anna", "Ayse Dhanial", 3);
        s.turn("Anna", Phase.MINION).run("Anna: Abraham Mellon bleeds Bob", "Bob: Brandon Grime blocks",
                "Anna: use Maila \"stealth\"", "Anna: Kine Resources Contested", "Anna: Ayse Dhanial bleeds Bob", "Bob: Brandon Grime blocks");
        assertTrue(log(s).contains("Abraham Mellon bleeds Bob for"), log(s));
        assertEquals(1, s.asked.stream().filter(q -> q.toString().contains("use Maila")).count(), log(s));
    }

    /** The Guardian's combat after a bleed: the bleeder is the acting minion (ANK 20221102). */
    @Test
    void guardianOpponentActs() {
        Scenario s = Scenario.table("Anna", "Bob");
        int g = s.ready("Anna", "Guardian, The", 4);
        int b = s.ready("Bob", "Brandon Grime", 8);
        s.turn("Bob", Phase.MINION).until("Bob: Brandon Grime bleeds Anna");
        s.until("Anna: use Guardian, The");
        s.g.next();
        // the acting minion is named first and strikes first
        assertTrue(log(s).contains("combat: Brandon Grime and Guardian, The"), log(s));
    }

    /** Regina Blake pays for equipment that is a location (Palatial Estate) as it is equipped (LSJ 20080107). */
    @Test
    void reginaPaysForPalatialEstate() {
        Scenario s = Scenario.table("Anna", "Bob");
        int r = s.ready("Anna", "Regina Blake", 3);
        int a = s.ready("Anna", "Abraham Mellon", 5);
        s.hand("Anna", "Palatial Estate");
        s.ready("Bob", "Brandon Grime", 4);
        s.turn("Anna", Phase.MINION).run("Anna: Abraham Mellon equips with Palatial Estate", "Bob: no block", "Anna: use Regina Blake \"pay\"");
        assertEquals(2, s.c(r).counters, log(s));
        assertEquals(4, s.c(a).counters, log(s));
    }

    /** Obedience can't cancel a combat Hedonism queued: no acting minion enters it (LSJ 19991025). */
    @Test
    void obedienceNotAgainstHedonism() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Nik Sikko", 3);
        int m = s.ready("Anna", "Massimo Falconi", 4);
        s.c(m).sect = "Sabbat";
        s.c(m).path = "Cathari"; // Hedonism requires the Path of Cathari
        s.hand("Anna", "Hedonism");
        s.ready("Bob", "Ayelech", 7);
        s.hand("Bob", "Obedience");
        s.turn("Anna", Phase.MINION).run("Anna: Nik Sikko bleeds Bob", "Bob: Ayelech blocks", "Anna: play Hedonism [pre] with Massimo Falconi");
        assertTrue(log(s).contains("combat: Massimo Falconi and Ayelech"), log(s));
        assertFalse(s.asked.stream().anyMatch(q -> q.toString().contains("Obedience")), log(s));
        assertTrue(log(s).contains("Nik Sikko bleeds Bob for"), log(s));
    }

    /** Cats' Guidance [ani] comes after every combat of the block, a queued one too (RTR 19980623). */
    @Test
    void catsGuidanceAfterTheQueuedCombat() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Tamoszius", 5);
        s.hand("Anna", "Psyche!");
        int beast = s.ready("Bob", "Beast, The Leatherface of Detroit", 6);
        s.hand("Bob", "Cats' Guidance");
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius bleeds Bob", "Bob: Beast, The Leatherface of Detroit blocks",
                "Anna: pass", "Anna: play Psyche! [CEL]", "Bob: Cats' Guidance [ani]");
        String log = log(s);
        assertTrue(log.contains("the queued combat begins"), log);
        assertTrue(log.indexOf("Cats' Guidance") > log.lastIndexOf("combat ends"), log);
        assertFalse(s.c(beast).locked, log);
    }
}
