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

    /** Seraph's Second unlocks a vampire that has just become Black Hand by the action it resolved (LSJ 20070702). */
    @Test
    void seraphsSecondAfterBecomingBlackHand() {
        Scenario s = Scenario.table("Anna", "Bob");
        int alicia = s.ready("Anna", "Alicia Barrows", 4);
        s.ready("Anna", "Elimelech the Twice-Damned", 4);
        s.hand("Anna", "Blooding", "Seraph's Second");
        s.turn("Anna", Phase.MINION).run("Anna: Alicia Barrows plays Blooding", "Anna: play Seraph's Second");
        assertTrue(log(s).contains("Seraph's Second"), log(s));
        assertFalse(s.c(alicia).locked(), log(s));
    }

    /** Trophy: Chosen burned by its recipient does nothing more: no unlock and no blood (LSJ 20070309-1). */
    @Test
    void trophyChosenBurnedDoesNothing() {
        Scenario s = Scenario.table("Anna", "Bob");
        int alicia = s.ready("Anna", "Alicia Barrows", 5);
        int ossian = s.card("Bob", "Ossian", Zone.READY);
        s.c(ossian).counters = 1;
        s.turn("Anna", Phase.MASTER).run("Anna: mark Ossian (Red List)");
        int trophy = s.card("Anna", "Trophy: Chosen", Zone.HAND);
        s.turn("Anna", Phase.MINION).run("Anna: Alicia Barrows enters combat with Ossian (Red List)",
                "Anna: Trophy: Chosen from hand on Alicia Barrows", "Anna: option:1");
        assertEquals(Zone.ASH_HEAP, s.c(trophy).zone(), log(s));
        assertTrue(s.c(alicia).locked(), log(s));
        assertTrue(s.c(alicia).counters <= 5, log(s));
    }

    /** Trophy: Chosen kept: 4 blood, unlocked, Black Hand, and a Seraph only if Black Hand already. */
    @Test
    void trophyChosenKeptMakesBlackHand() {
        Scenario s = Scenario.table("Anna", "Bob");
        int alicia = s.ready("Anna", "Alicia Barrows", 5);
        int ossian = s.card("Bob", "Ossian", Zone.READY);
        s.c(ossian).counters = 1;
        s.turn("Anna", Phase.MASTER).run("Anna: mark Ossian (Red List)");
        s.hand("Anna", "Trophy: Chosen");
        s.turn("Anna", Phase.MINION).run("Anna: Alicia Barrows enters combat with Ossian (Red List)",
                "Anna: Trophy: Chosen from hand on Alicia Barrows", "Anna: option:0");
        assertFalse(s.c(alicia).locked(), log(s));
        assertTrue((Boolean) Eval.cardProperty(s.g, alicia, "black_hand"), log(s));
        assertFalse((Boolean) Eval.cardProperty(s.g, alicia, "seraph"), log(s));
    }

    /** Dr. Morrow: an ally with several graft counters gets -1 stealth, not -X (LSJ 20070306). */
    @Test
    void drMorrowGraftsAreMinusOne() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Dr. Morrow, The Skindoctor", 3);
        int greg = s.card("Bob", "Gregory Winter", Zone.READY);
        s.c(greg).counters = 4;
        s.c(greg).kinds.put("graft", 3);
        s.ready("Anna", "Tamoszius", 3);
        s.turn("Bob", Phase.MINION).until("Bob: Gregory Winter bleeds Anna").until("Anna: Tamoszius blocks");
        assertEquals(-1, s.g.stealth(greg), log(s));
    }

    /** Hagar Stone's delay and a card's own "do not replace until after combat": the longest wins (LSJ 20070320-1). */
    @Test
    void hagarAndDodgeLongestWins() {
        Scenario s = Scenario.table("Anna", "Bob");
        int hagar = s.ready("Anna", "Hagar Stone", 4);
        s.ready("Anna", "Alicia Barrows", 4);
        s.ready("Bob", "Tamoszius", 4);
        int dodge = s.card("Anna", "Dodge", Zone.HAND);
        s.library("Anna", "Deflection", "Deflection", "Deflection");
        s.turn("Anna", Phase.MINION).run("Anna: Alicia Barrows bleeds Bob", "Bob: Tamoszius blocks", "Anna: Dodge");
        assertEquals(Zone.ASH_HEAP, s.c(dodge).zone(), log(s));
        // combat is over, but Hagar is still unlocked: not replaced yet
        assertEquals(0, s.g.player(0).zone(Zone.HAND).size(), log(s));
        s.run("Anna: Hagar Stone bleeds Bob");
        assertTrue(s.c(hagar).locked(), log(s));
        assertEquals(1, s.g.player(0).zone(Zone.HAND).size(), log(s));
    }

    /** Taunt the Caged Beast [ANI]: the prey's vampire goes first in the combat (LSJ 20070319). */
    @Test
    void tauntThePreyGoesFirst() {
        Scenario s = Scenario.table("Anna", "Bob", "Cara");
        s.ready("Anna", "Antón de Concepción", 4);
        int b = s.ready("Bob", "Tamoszius", 4);
        int c = s.ready("Cara", "Ayelech", 4);
        s.hand("Anna", "Taunt the Caged Beast");
        s.turn("Anna", Phase.MINION).run("Anna: Antón de Concepción plays Taunt the Caged Beast [ANI]",
                "Anna: Ayelech", "Anna: Tamoszius");
        String l = log(s);
        int prey = s.g.prey(0);
        String first = s.g.name(prey == 1 ? b : c);
        assertTrue(l.indexOf(first + " strikes") >= 0 && l.indexOf(first + " strikes") < l.indexOf(s.g.name(prey == 1 ? c : b) + " strikes"), l);
    }

    /** Biothaumaturgic Experiment [tha]: the retainer's mode follows the acting vampire's Disciplines (LSJ 20080803). */
    @Test
    void biothaumaturgicExperimentModeByDisciplines() {
        Scenario s = Scenario.table("Anna", "Bob");
        int beckett = s.ready("Anna", "Crow", 5);
        int spy = s.card("Anna", "Raven Spy", Zone.HAND);
        s.hand("Anna", "Biothaumaturgic Experiment");
        s.turn("Anna", Phase.MINION).run("Anna: Crow plays Biothaumaturgic Experiment [tha]", "Anna: Raven Spy");
        assertEquals(beckett, s.c(spy).host, log(s));
        assertEquals(2, s.c(spy).counters, log(s));
    }

    /** Biothaumaturgic Experiment [tha] doesn't keep the vampire, unlocked again, from employing a retainer this turn (ANK 20180817). */
    @Test
    void biothaumaturgicExperimentNotTheSameAction() {
        Scenario s = Scenario.table("Anna", "Bob");
        int beckett = s.ready("Anna", "Crow", 5);
        s.hand("Anna", "Biothaumaturgic Experiment", "Raven Spy", "Raven Spy");
        s.turn("Anna", Phase.MINION).run("Anna: Crow plays Biothaumaturgic Experiment [tha]", "Anna: Raven Spy");
        s.c(beckett).locked = false;
        s.turn("Anna", Phase.MINION);
        assertTrue(s.labels().stream().anyMatch(l -> l.contains("employs Raven Spy")), s.labels().toString());
    }

    /** Biothaumaturgic Experiment: the retainer's requirements are not the action's, so no CrimethInc after it (LSJ 20100725). */
    @Test
    void biothaumaturgicExperimentNotAnAnarchAction() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Crow", 5);
        s.hand("Anna", "Biothaumaturgic Experiment", "Raven Spy", "CrimethInc.");
        s.turn("Anna", Phase.MINION).run("Anna: Crow plays Biothaumaturgic Experiment [tha]", "Anna: Raven Spy");
        assertTrue(log(s).contains("Raven Spy"), log(s));
        assertFalse(s.asked.stream().anyMatch(q -> q.options().stream().anyMatch(o -> o.label().contains("CrimethInc"))), log(s));
    }

    /** Khobar Towers is ordered with the unlock phase's other effects: used on Nocturn before it burns (ANK 20170625). */
    @Test
    void khobarTowersOnNocturnBeforeItBurns() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Crow", 3);
        s.card("Anna", "Khobar Towers, Al-Khubar", Zone.IN_PLAY);
        int noc = s.card("Anna", "Nocturn", Zone.READY);
        s.c(noc).counters = 1;
        s.turn("Anna", Phase.UNLOCK).run("Anna: use Khobar Towers, Al-Khubar", "Anna: Nocturn");
        // removed from the game, not burned by its own unlock-phase trigger afterwards
        assertEquals(Zone.REMOVED, s.c(noc).zone(), log(s));
    }

    /** Kestrelle Hayes: +1 stealth on an action directed at several Methuselahs if one of them has no ready Sabbat vampire (PIB 20150526). */
    @Test
    void kestrelleOnASetDirectedAction() {
        for (boolean sabbatEverywhere : new boolean[] {false, true}) {
            Scenario s = Scenario.table("Anna", "Bob", "Cara");
            int k = s.ready("Anna", "Kestrelle Hayes", 4);
            s.on("Anna", "Dementation", k);
            s.on("Anna", "Dementation", k);
            s.ready("Bob", "Alicia Barrows", 4);
            s.ready("Cara", sabbatEverywhere ? "Hektor" : "Ayelech", 4);
            s.card("Bob", "Gregory Winter", Zone.READY);
            s.card("Cara", "Renegade Garou", Zone.READY);
            s.hand("Anna", "Wave of Insanity");
            s.turn("Anna", Phase.MINION).until("Anna: Kestrelle Hayes plays Wave of Insanity [DEM]");
            // Wave's own +1, and Kestrelle's when Cara controls no ready Sabbat vampire
            s.labels(); // to the block attempts
            assertEquals(sabbatEverywhere ? 1 : 2, s.g.stealth(k), log(s));
        }
    }

    /** Eccentric Billionaire may be locked as the equip action is announced, the reduced cost paid as it succeeds (LSJ 20090705). */
    @Test
    void eccentricBillionaireAsTheActionIsAnnounced() {
        Scenario s = Scenario.table("Anna", "Bob");
        int hektor = s.ready("Anna", "Hektor", 4);
        int billionaire = s.card("Anna", "Eccentric Billionaire", Zone.READY);
        s.ready("Bob", "Tamoszius", 4);
        s.pool("Anna", 2);
        int gun = s.card("Anna", "Combat Shotgun", Zone.HAND);
        // Anna has 2 pool for a 3-pool gun: the Billionaire is locked as the action is announced, before anyone may block
        s.turn("Anna", Phase.MINION).until("Anna: Hektor equips with Combat Shotgun");
        assertTrue(s.labels().stream().anyMatch(l -> l.contains("Eccentric Billionaire")), s.labels().toString());
        s.answer("Anna: use Eccentric Billionaire");
        // locked already as Bob decides whether to block
        assertTrue(s.labels().stream().anyMatch(l -> l.contains("Tamoszius blocks")), s.labels().toString());
        assertTrue(s.c(billionaire).locked(), log(s));
        assertEquals(-1, s.c(gun).host, log(s));
    }

    /** Seraph's Second is played after the action's combat, on a vampire sent to torpor in it (LSJ 20030130, G00007). */
    @Test
    void seraphsSecondAfterCombatFromTorpor() {
        Scenario s = Scenario.table("Anna", "Bob");
        int alicia = s.ready("Anna", "Alicia Barrows", 1);
        s.on("Anna", "Cadet", alicia);
        s.ready("Anna", "Elimelech the Twice-Damned", 4);
        int tamo = s.ready("Bob", "Tamoszius", 4);
        s.on("Bob", ".44 Magnum", tamo);
        s.hand("Anna", "Seraph's Second");
        s.turn("Anna", Phase.MINION).run("Anna: Alicia Barrows bleeds Bob", "Bob: Tamoszius blocks",
                "Bob: .44 Magnum", "Bob: .44 Magnum", "Anna: play Seraph's Second");
        assertEquals(Zone.TORPOR, s.c(alicia).zone(), log(s));
        assertTrue(log(s).indexOf("Seraph's Second") > log(s).indexOf("combat ends"), log(s));
        assertFalse(s.c(alicia).locked(), log(s));
    }

    /** Veil the Legions [OBF]: an action cancelled after it was played (Tangle Atropos' Hand) still counts as one of the next X;
     * one cancelled as it is played (Direct Intervention) does not (LSJ 20070526). */
    @Test
    void veilTheLegionsCountsCancelledActions() {
        for (boolean tangle : new boolean[] {true, false}) {
            Scenario s = Scenario.table("Anna", "Bob");
            s.ready("Anna", "Hektor", 4);
            s.ready("Anna", "Alicia Barrows", 6);
            s.ready("Anna", "Xaviar", 8);
            s.ready("Bob", "Tamoszius", 4);
            s.ready("Bob", "Ayelech", 4);
            s.ready("Bob", "Kamaria", 3);
            s.hand("Anna", "Veil the Legions", tangle ? "Tangle Atropos' Hand" : "Brick Laying");
            if (!tangle) {
                s.hand("Bob", "Direct Intervention");
            }
            s.turn("Anna", Phase.MINION).until("Anna: Hektor bleeds Bob").until("Bob: Tamoszius blocks");
            s.until("Anna: play Veil the Legions [OBF]");
            s.run("Anna: yes", "Anna: option:0");
            assertEquals(1, s.g.player(0).veilActions, log(s));
            if (tangle) {
                s.run("Anna: Xaviar bleeds Bob", "Bob: Ayelech blocks", "Anna: Tangle Atropos' Hand [pot]");
                assertEquals(0, s.g.player(0).veilActions, log(s));
            } else {
                s.until("Anna: Xaviar plays Brick Laying [pot]").until("Anna: Bob").until("Anna: Kamaria")
                        .until("Bob: play Direct Intervention").labels();
                assertTrue(log(s).contains("cancel"), log(s));
                assertEquals(1, s.g.player(0).veilActions, log(s));
            }
        }
    }

    /** Hagar Stone's held replacements make the hand smaller: an additional card drawn (Ashur Tablets) needs a discard (ANK 20180318). */
    @Test
    void hagarHeldReplacementsNeedADiscard() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Hagar Stone", 4);
        s.card("Anna", "Ashur Tablets", Zone.IN_PLAY);
        s.card("Anna", "Ashur Tablets", Zone.IN_PLAY);
        // hand size 8 with Hagar ready
        s.hand("Anna", "Ashur Tablets", "Deflection", "Deflection", "Deflection", "Deflection", "Deflection", "Deflection",
                "Deflection");
        int govern = s.card("Anna", "Govern the Unaligned", Zone.ASH_HEAP);
        s.library("Anna", "Bonding", "Bonding", "Bonding");
        s.g.handRule = true;
        s.turn("Anna", Phase.MASTER).run("Anna: play Ashur Tablets", "Anna: Govern the Unaligned",
                "Anna: Govern the Unaligned");
        assertTrue(log(s).contains("Ashur Tablets is not replaced"), log(s));
        // 7 cards and the card drawn from the ash heap, one replacement owed: a discard down to 7
        assertTrue(s.labels().contains("discard Govern the Unaligned"), s.labels().toString());
        s.answer("Anna: discard Deflection");
        assertEquals(7, s.g.player(0).zone(Zone.HAND).size(), log(s));
    }
}
