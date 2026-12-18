package com.github.enerccio.vtes.engine;

import org.junit.jupiter.api.Test;

import static com.github.enerccio.vtes.engine.DeckRulingsTest.log;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Scenarios for the rulings of Sword of Caine's cards. */
class SwordOfCaineRulingsTest {

    private static boolean blackHand(Scenario s, int v) {
        return (Boolean) Eval.cardProperty(s.g, v, "black_hand");
    }

    /** Cadet: the vampire with it is Black Hand only while it is Sabbat (LSJ 20070322). */
    @Test
    void cadetOnlyForASabbatVampire() {
        Scenario s = Scenario.table("Anna", "Bob");
        int alicia = s.ready("Anna", "Alicia Barrows", 4);
        int tamo = s.ready("Anna", "Tamoszius", 4);
        s.on("Anna", "Cadet", alicia);
        s.on("Anna", "Cadet", tamo);
        assertTrue(blackHand(s, alicia));
        assertFalse(blackHand(s, tamo));
    }

    /** Mustajib: the vampire with it is Black Hand only while it is Sabbat (LSJ 20070322). */
    @Test
    void mustajibOnlyForASabbatVampire() {
        Scenario s = Scenario.table("Anna", "Bob");
        int alicia = s.ready("Anna", "Alicia Barrows", 4);
        int tamo = s.ready("Anna", "Tamoszius", 4);
        s.on("Anna", "Mustajib", alicia);
        s.on("Anna", "Mustajib", tamo);
        assertTrue(blackHand(s, alicia));
        assertFalse(blackHand(s, tamo));
    }

    /** Drink the Blood of Ahriman: in the unlock phase its controller chooses to burn 1 blood or the card (ANK 20220503). */
    @Test
    void drinkTheBloodOfAhrimanIsAChoice() {
        Scenario s = Scenario.table("Anna", "Bob");
        int anton = s.ready("Anna", "Antón de Concepción", 4);
        int drink = s.on("Anna", "Drink the Blood of Ahriman", anton);
        s.turn("Anna", Phase.UNLOCK).run("Anna: option:1");
        assertEquals(Zone.ASH_HEAP, s.c(drink).zone(), log(s));
        assertEquals(4, s.c(anton).counters, log(s));
    }

    /** Empowering the Puppet King: only the acting minion's controller plays it (LSJ 19990425). */
    @Test
    void empoweringThePuppetKingByTheActingSide() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Antón de Concepción", 4);
        s.ready("Bob", "Ayelech", 4);
        s.hand("Bob", "Empowering the Puppet King");
        s.turn("Anna", Phase.MINION).run("Anna: Antón de Concepción bleeds Bob");
        assertFalse(s.asked.stream().anyMatch(q -> q.options().stream().anyMatch(o -> o.label().contains("Empowering"))), log(s));
        assertTrue(log(s).contains("bleeds Bob for 1"), log(s));
    }

    /** Veil the Legions: only the acting minion's controller plays it (LSJ 19990425). */
    @Test
    void veilTheLegionsByTheActingSide() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Hektor", 4);
        s.ready("Bob", "Alicia Barrows", 6);
        s.ready("Bob", "Tamoszius", 4);
        s.hand("Bob", "Veil the Legions");
        s.turn("Anna", Phase.MINION).run("Anna: Hektor bleeds Bob", "Bob: Tamoszius blocks");
        assertFalse(s.asked.stream().anyMatch(q -> q.options().stream().anyMatch(o -> o.label().contains("Veil"))), log(s));
    }

    /** Enrage [PRE]: a vampire that can't burn the 2 blood may only hunt or enter combat (ANK 20180327). */
    @Test
    void enrageWithoutTheBloodOnlyHunts() {
        Scenario s = Scenario.table("Anna", "Bob");
        int hektor = s.ready("Anna", "Hektor", 1);
        int enrage = s.on("Bob", "Enrage", hektor);
        s.c(enrage).mode = 1;
        s.turn("Anna", Phase.MINION);
        assertFalse(s.labels().stream().anyMatch(l -> l.contains("bleeds")), String.valueOf(s.labels()));
        assertTrue(s.labels().stream().anyMatch(l -> l.contains("hunts")), String.valueOf(s.labels()));
    }

    /** Enrage [PRE]: an action card cancelled as it is played costs no 2 blood (LSJ 20090208). */
    @Test
    void enrageNotPaidForACancelledAction() {
        Scenario s = Scenario.table("Anna", "Bob");
        int hektor = s.ready("Anna", "Hektor", 5);
        int enrage = s.on("Bob", "Enrage", hektor);
        s.c(enrage).mode = 1;
        s.hand("Anna", "Enrage");
        s.hand("Bob", "Direct Intervention");
        s.turn("Anna", Phase.MINION).until("Anna: Hektor plays Enrage [pre]").until("Anna: Hektor").until("Bob: play Direct Intervention").run();
        assertTrue(log(s).contains("cancel"), log(s));
        assertEquals(5, s.c(hektor).counters, log(s));
    }

    /** Lubomira Hradok: after her successful bleed of a Methuselah with a ready titled vampire, she does not unlock (PIB 20110915-1). */
    @Test
    void lubomiraIsTheOneNotToUnlock() {
        Scenario s = Scenario.table("Anna", "Bob");
        int lubo = s.ready("Anna", "Lubomira Hradok", 3);
        int alicia = s.ready("Anna", "Alicia Barrows", 3);
        s.ready("Bob", "Ayelech", 3);
        s.turn("Anna", Phase.MINION).run("Anna: Lubomira Hradok bleeds Bob", "Anna: Alicia Barrows bleeds Bob");
        assertTrue(log(s).contains("Lubomira Hradok bleeds Bob for"), log(s));
        s.turn("Anna", Phase.UNLOCK, 3).run();
        assertTrue(s.c(lubo).locked(), log(s));
        assertFalse(s.c(alicia).locked(), log(s));
    }

    /** Tattoo Signal: its burn option is usable when all your Seraphs are in torpor (LSJ 20091203). */
    @Test
    void tattooSignalBurnOptionWithSeraphsInTorpor() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.torpor("Anna", "Elimelech the Twice-Damned", 3);
        s.ready("Anna", "Alicia Barrows", 3);
        int tattoo = s.card("Anna", "Tattoo Signal", Zone.HAND);
        s.turn("Bob", Phase.UNLOCK).run("Anna: burn option: discard Tattoo Signal and replace it");
        assertEquals(Zone.ASH_HEAP, s.c(tattoo).zone(), log(s));
    }

    /** Tattoo Signal: no burn option with a ready Seraph, even one that has a Tattoo Signal already (LSJ 20070410). */
    @Test
    void tattooSignalNoBurnOptionWithAReadySeraph() {
        Scenario s = Scenario.table("Anna", "Bob");
        int eli = s.ready("Anna", "Elimelech the Twice-Damned", 3);
        s.on("Anna", "Tattoo Signal", eli);
        s.card("Anna", "Tattoo Signal", Zone.HAND);
        s.turn("Bob", Phase.UNLOCK).run();
        assertFalse(s.asked.stream().anyMatch(q -> q.options().stream().anyMatch(o -> o.label().startsWith("burn option"))), log(s));
    }
}
