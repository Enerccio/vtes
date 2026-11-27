package com.github.enerccio.vtes.engine;

import org.junit.jupiter.api.Test;

import static com.github.enerccio.vtes.engine.DeckRulingsTest.asked;
import static com.github.enerccio.vtes.engine.DeckRulingsTest.log;
import static com.github.enerccio.vtes.engine.DeckRulingsTest.offered;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The Milestone 8 decks, "Unnamed with snakes" (the unnamed and Ministry Anarchs: The Platinum Protocol's corruption counters,
 * Spying Mission) and "Taste of the bitter rose" (Tzimisce Anarch barons: Lay Low, Amaranth, Ritual of the Bitter Rose):
 * each kernel piece with a card that uses it.
 */
class SnakesRoseTest {

    private static String corruption(Scenario s, String owner) {
        return "corruption@" + s.seat(owner);
    }

    // ---- the unnamed: infernal, a strike that costs blood, pool after a bleed ---------------------------------------

    /** An infernal minion does not unlock as normal; its controller may burn 1 pool to unlock it (Rulebook p. 41). */
    @Test
    void infernalUnlocksForAPool() {
        Scenario s = Scenario.table("Anna", "Bob");
        int unnamed = s.ready("Anna", "unnamed, The", 10);
        int jenny = s.ready("Anna", "Jenny Silver", 3);
        s.c(unnamed).locked = true;
        s.c(jenny).locked = true;
        s.pool("Anna", 10);
        s.turn("Anna", Phase.UNLOCK).run("Anna: burn 1 pool to unlock unnamed, The");
        assertFalse(s.c(jenny).locked, log(s));
        assertFalse(s.c(unnamed).locked, log(s));
        assertEquals(9, s.pool("Anna"), log(s));

        Scenario t = Scenario.table("Anna", "Bob");
        int other = t.ready("Anna", "unnamed, The", 10);
        t.c(other).locked = true;
        t.turn("Anna", Phase.UNLOCK).run();
        assertTrue(t.c(other).locked, "not unlocked as normal: " + log(t));
    }

    /** "The unnamed can burn 1 blood to strike: 2R aggravated damage": the blood is paid as the strike is chosen. */
    @Test
    void unnamedStrikeCostsBlood() {
        Scenario s = Scenario.table("Anna", "Bob");
        int unnamed = s.ready("Anna", "unnamed, The", 4);
        int marialena = s.ready("Bob", "Marialena", 4);
        s.turn("Bob", Phase.MINION).run("Bob: Marialena bleeds Anna", "Anna: unnamed, The blocks",
                "Anna: unnamed, The: aggravated");
        assertEquals(2, s.c(unnamed).counters, "1 blood for the strike, 1 to mend the hand strike: " + log(s));
        assertEquals(Zone.TORPOR, s.c(marialena).zone(), "2 aggravated against 4 blood, 1 burned on the block: " + log(s));
    }

    /** After the unnamed successfully bleeds, its controller can gain 2 pool. */
    @Test
    void unnamedGainsPoolAfterABleed() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "unnamed, The", 4);
        s.pool("Anna", 10);
        s.turn("Anna", Phase.MINION).run("Anna: unnamed, The bleeds Bob", "Anna: yes");
        assertEquals(12, s.pool("Anna"), log(s));
    }

    // ---- The Platinum Protocol, Revelation of the Serpent, Enchanting Gaze: corruption counters ----------------------

    /** The Platinum Protocol [pro]: a successful bleed puts 1 of your corruption counters on a minion of the target. */
    @Test
    void platinumProtocolCorrupts() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Crystal Lynn", 4);
        int branimira = s.ready("Bob", "Branimira", 4);
        s.hand("Anna", "Platinum Protocol, The");
        s.library("Anna", "Lost in Crowds");
        s.pool("Bob", 20);
        s.turn("Anna", Phase.MINION).run("Anna: Crystal Lynn plays Platinum Protocol, The [pro]", "Anna: Branimira");
        assertEquals(19, s.pool("Bob"), log(s));
        assertEquals(1, s.c(branimira).kinds.getOrDefault(corruption(s, "Anna"), 0), log(s));
    }

    /** More than one Discipline can be used: [obf][pre][pro] is +1 stealth, +1 bleed and the counter. */
    @Test
    void platinumProtocolCombined() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Crystal Lynn", 4);
        int branimira = s.ready("Bob", "Branimira", 4);
        s.hand("Anna", "Platinum Protocol, The");
        s.library("Anna", "Lost in Crowds");
        s.pool("Bob", 20);
        s.turn("Anna", Phase.MINION).run("Anna: Crystal Lynn plays Platinum Protocol, The [obf][pre][pro]", "Anna: Branimira");
        assertEquals(18, s.pool("Bob"), log(s));
        assertEquals(1, s.c(branimira).kinds.getOrDefault(corruption(s, "Anna"), 0), log(s));
    }

    /** Revelation of the Serpent [PRE][PRO]: after the successful bleed, burn 2 of your corruption counters to unlock. */
    @Test
    void revelationOfTheSerpentUnlocks() {
        Scenario s = Scenario.table("Anna", "Bob");
        int crystal = s.ready("Anna", "Crystal Lynn", 4);
        int branimira = s.ready("Bob", "Branimira", 4);
        s.c(branimira).kinds.put(corruption(s, "Anna"), 2);
        s.hand("Anna", "Revelation of the Serpent");
        s.library("Anna", "Lost in Crowds");
        s.pool("Bob", 20);
        s.turn("Anna", Phase.MINION).run("Anna: Crystal Lynn bleeds Bob", "Anna: play Revelation of the Serpent [PRE][PRO]",
                "Anna: bleed", "Anna: yes", "Anna: Branimira");
        assertEquals(18, s.pool("Bob"), log(s));
        assertFalse(s.c(crystal).locked, log(s));
        assertFalse(s.c(branimira).kinds.containsKey(corruption(s, "Anna")), log(s));
    }

    /** Enchanting Gaze [PRE][PRO]: burn 1 of your corruption counters from the blocker to have its attempt fail. */
    @Test
    void enchantingGazeFailsTheBlock() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Crystal Lynn", 4);
        int branimira = s.ready("Bob", "Branimira", 4);
        s.c(branimira).kinds.put(corruption(s, "Anna"), 1);
        s.hand("Anna", "Enchanting Gaze");
        s.library("Anna", "Lost in Crowds");
        s.pool("Bob", 9); // Branimira: +1 intercept
        s.pool("Anna", 20);
        s.turn("Anna", Phase.MINION).run("Anna: Crystal Lynn bleeds Bob", "Bob: Branimira blocks",
                "Anna: play Enchanting Gaze [PRE][PRO]", "Anna: use Enchanting Gaze");
        assertEquals(8, s.pool("Bob"), "the block failed, and Branimira can't try again: " + log(s));
        assertFalse(s.c(branimira).kinds.containsKey(corruption(s, "Anna")), log(s));
    }

    // ---- Faceless Night, Spying Mission, Party Out Of Bounds, Visions of Zapathasura --------------------------------

    /** Faceless Night [OBF]: a minion whose block attempt fails is locked as the action resolves. */
    @Test
    void facelessNightLocksTheFailedBlocker() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Crystal Lynn", 4);
        int branimira = s.ready("Bob", "Branimira", 4);
        s.hand("Anna", "Faceless Night", "Lost in Crowds");
        s.library("Anna", "Lost in Crowds", "Lost in Crowds");
        s.pool("Bob", 9); // Branimira: +1 intercept
        s.turn("Anna", Phase.MINION).run("Anna: Crystal Lynn bleeds Bob", "Bob: Branimira blocks",
                "Anna: play Faceless Night [OBF]", "Anna: play Lost in Crowds [OBF]");
        assertTrue(s.c(branimira).locked, log(s));
        assertEquals(8, s.pool("Bob"), log(s));
    }

    /**
     * Spying Mission [OBF]: when the bleed would succeed, it burns no pool and the card goes on the vampire; the next bleed
     * of the same Methuselah burns it for +2 bleed (ANK 20200609).
     */
    @Test
    void spyingMissionWaitsForTheNextBleed() {
        Scenario s = Scenario.table("Anna", "Bob");
        int crystal = s.ready("Anna", "Crystal Lynn", 4);
        int mission = s.card("Anna", "Spying Mission", Zone.HAND);
        s.library("Anna", "Lost in Crowds");
        s.pool("Bob", 20);
        s.turn("Anna", Phase.MINION).run("Anna: Crystal Lynn bleeds Bob", "Anna: play Spying Mission [OBF]");
        assertEquals(20, s.pool("Bob"), "no pool burned: " + log(s));
        assertEquals(Zone.ON_CARD, s.c(mission).zone(), log(s));
        assertEquals(null, s.edge(), "not a successful bleed: " + log(s));
        s.c(crystal).locked = false;
        s.turn("Anna", Phase.MINION, 6).run("Anna: Crystal Lynn bleeds Bob");
        assertEquals(17, s.pool("Bob"), "+2 bleed: " + log(s));
        assertEquals(Zone.ASH_HEAP, s.c(mission).zone(), log(s));
    }

    /** Party Out Of Bounds [obf]: -2 bleed against a bleed of you. */
    @Test
    void partyOutOfBoundsReducesTheBleed() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Crystal Lynn", 4);
        s.ready("Bob", "Jenny Silver", 4);
        s.hand("Anna", "Platinum Protocol, The");
        s.hand("Bob", "Party Out Of Bounds");
        s.library("Anna", "Lost in Crowds");
        s.library("Bob", "Lost in Crowds");
        s.pool("Bob", 20);
        s.turn("Anna", Phase.MINION).run("Anna: Crystal Lynn plays Platinum Protocol, The [pre]",
                "Bob: play Party Out Of Bounds [obf]");
        assertEquals(20, s.pool("Bob"), log(s));
    }

    /** Visions of Zapathasura [OBF][PRE]: lock to reduce the bleed to 0. */
    @Test
    void visionsOfZapathasuraStopsTheBleed() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Crystal Lynn", 4);
        int jenny = s.ready("Bob", "Crystal Lynn", 4);
        s.hand("Anna", "Platinum Protocol, The");
        s.hand("Bob", "Visions of Zapathasura");
        s.library("Anna", "Lost in Crowds");
        s.library("Bob", "Lost in Crowds");
        s.pool("Bob", 20);
        s.turn("Anna", Phase.MINION).run("Anna: Crystal Lynn plays Platinum Protocol, The [pre]",
                "Bob: play Visions of Zapathasura [OBF][PRE]");
        assertEquals(20, s.pool("Bob"), log(s));
        assertTrue(s.c(jenny).locked, log(s));
    }

    // ---- master cards: Dabbler, Anarch Railroad, Libertas, Powerbase: Los Angeles, Narrow Minds -----------------------

    /** Dabbler: after an action during which the vampire used 3 Disciplines to play cards, gain 1 blood (or unlock). */
    @Test
    void dabblerAfterThreeDisciplines() {
        Scenario s = Scenario.table("Anna", "Bob");
        int crystal = s.ready("Anna", "Crystal Lynn", 4);
        s.on("Anna", "Dabbler", crystal);
        s.hand("Anna", "Platinum Protocol, The");
        s.library("Anna", "Lost in Crowds");
        s.pool("Bob", 20);
        s.turn("Anna", Phase.MINION).run("Anna: Crystal Lynn plays Platinum Protocol, The [obf][pre][pro]",
                "Anna: use Dabbler", "Anna: gain");
        assertEquals(5, s.c(crystal).counters, log(s));
    }

    /** Anarch Railroad: lock to give an acting Anarch +1 stealth, when it is needed. */
    @Test
    void anarchRailroadStealth() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Jenny Silver", 4);
        int railroad = s.card("Anna", "Anarch Railroad", Zone.IN_PLAY);
        s.ready("Bob", "Branimira", 4);
        s.pool("Bob", 20);
        s.turn("Anna", Phase.MINION).run("Anna: Jenny Silver bleeds Bob", "Bob: Branimira blocks", "Anna: use Anarch Railroad");
        assertTrue(s.c(railroad).locked, log(s));
        assertEquals(19, s.pool("Bob"), log(s));
    }

    /** Libertas: allies cannot block the Anarch; cards requiring Dominate cost other minions +1 blood while it acts. */
    @Test
    void libertasTaxesDominate() {
        Scenario s = Scenario.table("Anna", "Bob");
        int jenny = s.ready("Anna", "Jenny Silver", 4);
        s.on("Anna", "Libertas", jenny);
        int marialena = s.ready("Bob", "Marialena", 2);
        s.hand("Bob", "Obedient Flesh");
        s.library("Bob", "Lost in Crowds");
        s.turn("Anna", Phase.MINION);
        s.g.action = s.g.startAction(jenny, "bleed", s.seat("Bob"));
        var program = s.g.program(s.card("Bob", "Obedient Flesh", Zone.HAND));
        assertEquals(1, CardPlays.bloodCost(s.g, program, 0, marialena) - CardPlays.bloodCost(program), log(s));
        s.g.action = null;
    }

    /** Narrow Minds: minion cards that change the target of a bleed cost +1 blood. */
    @Test
    void narrowMindsTaxesRedirection() {
        Scenario s = Scenario.table("Anna", "Bob");
        int jenny = s.ready("Anna", "Jenny Silver", 4);
        s.card("Anna", "Narrow Minds", Zone.IN_PLAY);
        int b = s.ready("Bob", "Crystal Lynn", 4);
        s.turn("Anna", Phase.MINION);
        s.g.action = s.g.startAction(jenny, "bleed", s.seat("Bob"));
        int deflection = s.card("Bob", "Deflection", Zone.HAND);
        var program = s.g.program(deflection);
        assertEquals(CardPlays.bloodCost(program) + 1, CardPlays.bloodCost(s.g, program, 0, b), log(s));
        s.g.action = null;
    }

    /** Powerbase: Los Angeles: lock in your discard phase for an additional discard phase action. */
    @Test
    void powerbaseLosAngelesDiscards() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Jenny Silver", 4);
        s.card("Anna", "Powerbase: Los Angeles", Zone.IN_PLAY);
        s.hand("Anna", "Lost in Crowds", "Spying Mission");
        s.library("Anna", "Faceless Night", "Faceless Night");
        s.turn("Anna", Phase.DISCARD).run("Anna: use Powerbase: Los Angeles", "Anna: gain_discard", "Anna: discard Lost in Crowds",
                "Anna: discard Spying Mission");
        assertEquals(2, s.g.player(s.seat("Anna")).zone(Zone.ASH_HEAP).size(), log(s));
    }

    /** CrimethInc. [pro]: after a successful action requiring an Anarch, the acting Anarch unlocks. */
    @Test
    void crimethIncUnlocks() {
        Scenario s = Scenario.table("Anna", "Bob");
        int crystal = s.ready("Anna", "Crystal Lynn", 4);
        s.hand("Anna", "Platinum Protocol, The", "CrimethInc.");
        s.library("Anna", "Lost in Crowds", "Lost in Crowds");
        s.pool("Bob", 20);
        s.turn("Anna", Phase.MINION).run("Anna: Crystal Lynn plays Platinum Protocol, The [pre]", "Anna: play CrimethInc. [pro]");
        assertFalse(s.c(crystal).locked, log(s));
        assertEquals(18, s.pool("Bob"), log(s));
    }

    /**
     * Unleash Hell's Fury: in play, it attempts to block an action directed at you as a 9-capacity vampire with +2
     * intercept; if it blocks, the acting minion takes 1 unpreventable aggravated damage and the card is burned.
     */
    @Test
    void unleashHellsFuryBlocks() {
        Scenario s = Scenario.table("Anna", "Bob");
        int fury = s.card("Anna", "Unleash Hell's Fury", Zone.IN_PLAY);
        s.c(fury).locked = true; // it attempts to block even if locked (LSJ 20100210)
        s.ready("Anna", "unnamed, The", 4);
        int branimira = s.ready("Bob", "Branimira", 3);
        s.pool("Anna", 20);
        s.turn("Bob", Phase.MINION).run("Bob: Branimira bleeds Anna", "Anna: Unleash Hell's Fury blocks");
        assertEquals(20, s.pool("Anna"), log(s));
        assertEquals(Zone.ASH_HEAP, s.c(fury).zone(), log(s));
        assertEquals(Zone.TORPOR, s.c(branimira).zone(), "1 aggravated, wounded with no prevention: " + log(s));
    }

    // ---- Taste of the bitter rose: the Tzimisce barons ----------------------------------------------------------------

    /** Adrino Manauara: 1 press (mandatory) each combat, only usable to continue combat. */
    @Test
    void adrinoMustPress() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Adrino Manauara", 8);
        s.ready("Bob", "Crystal Lynn", 5);
        s.turn("Bob", Phase.MINION).run("Bob: Crystal Lynn bleeds Anna", "Anna: Adrino Manauara blocks");
        assertTrue(s.g.log().contains("Adrino Manauara presses to continue"), log(s));
    }

    /** Branimira: +1 intercept while you have 9 or fewer pool. */
    @Test
    void branimiraInterceptsWhenLow() {
        Scenario s = Scenario.table("Anna", "Bob");
        int b = s.ready("Anna", "Branimira", 4);
        s.pool("Anna", 10);
        assertEquals(0, s.g.intercept(b));
        s.pool("Anna", 9);
        assertEquals(1, s.g.intercept(b));
    }

    /** Neserian: -1 bleed while you control no locations, +1 vote while you control one. */
    @Test
    void neserianNeedsALocation() {
        Scenario s = Scenario.table("Anna", "Bob");
        int n = s.ready("Anna", "Neserian", 4);
        assertEquals(0, s.g.bleedAmount(n));
        assertEquals(0, s.g.votes(n));
        s.card("Anna", "Carfax Abbey", Zone.IN_PLAY);
        assertEquals(1, s.g.bleedAmount(n));
        assertEquals(1, s.g.votes(n));
    }

    /** Marialena: if she is blocked, she burns 1 blood before block resolution. */
    @Test
    void marialenaBurnsBloodWhenBlocked() {
        Scenario s = Scenario.table("Anna", "Bob");
        int m = s.ready("Anna", "Marialena", 4);
        s.ready("Bob", "Crystal Lynn", 5);
        s.turn("Anna", Phase.MINION).run("Anna: Marialena bleeds Bob", "Bob: Crystal Lynn blocks");
        assertTrue(s.g.log().contains("Marialena is blocked by Crystal Lynn"), log(s));
        assertTrue(s.c(m).counters <= 3, log(s));
    }

    /**
     * The British Museum: +1 hand size; after a successful action, the acting minion may unlock and equip with a
     * non-weapon equipment from hand, which costs it 1 fewer blood.
     */
    @Test
    void britishMuseumEquipsAfterAnAction() {
        Scenario s = Scenario.table("Anna", "Bob");
        int w = s.ready("Anna", "Whisper", 4);
        s.card("Anna", "British Museum, London, The", Zone.IN_PLAY);
        int manse = s.card("Anna", "Living Manse", Zone.HAND);
        s.library("Anna", "Lost in Crowds", "Lost in Crowds");
        s.pool("Bob", 20);
        assertEquals(8, s.g.handSize(s.seat("Anna")));
        s.turn("Anna", Phase.MINION).run("Anna: Whisper bleeds Bob", "Anna: use British Museum", "Anna: Living Manse");
        assertEquals(w, s.c(manse).host(), log(s));
        assertEquals(4, s.c(w).counters, "the Manse costs 1 blood, 1 fewer: " + log(s));
        assertFalse(s.c(w).locked, log(s));
    }

    /** Living Manse: +1 bleed; burn it before range to end combat; in play it is not equipment. */
    @Test
    void livingManseEndsCombat() {
        Scenario s = Scenario.table("Anna", "Bob");
        int w = s.ready("Anna", "Whisper", 4);
        int manse = s.on("Anna", "Living Manse", w);
        int c = s.ready("Bob", "Crystal Lynn", 5);
        assertEquals(2, s.g.bleedAmount(w));
        s.turn("Bob", Phase.MINION).run("Bob: Crystal Lynn bleeds Anna", "Anna: Whisper blocks", "Anna: use Living Manse");
        assertEquals(Zone.ASH_HEAP, s.c(manse).zone(), log(s));
        assertEquals(5, s.c(c).counters, "no strikes: " + log(s));
    }

    /** Lay Low: when a blood hunt passes and would burn the anarch, it goes to the uncontrolled region instead. */
    @Test
    void layLowEscapesTheBloodHunt() {
        Scenario s = Scenario.table("Anna", "Bob");
        int adrino = s.ready("Anna", "Adrino Manauara", 3);
        s.torpor("Bob", "Crystal Lynn", 2);
        int layLow = s.card("Anna", "Lay Low", Zone.HAND);
        s.library("Anna", "Lost in Crowds");
        s.edge("Bob");
        s.turn("Anna", Phase.MINION).run("Anna: Adrino Manauara diablerises Crystal Lynn",
                "Bob: burn the Edge: 1 vote for", "Anna: play Lay Low");
        assertEquals(Zone.UNCONTROLLED, s.c(adrino).zone(), log(s));
        assertEquals(4, s.c(adrino).counters, "3 + 2, 1 for Lay Low: " + log(s));
        assertEquals(Zone.ASH_HEAP, s.c(layLow).zone(), log(s));
    }

    /** Ritual of the Bitter Rose: after a diablerie, each ready vampire you control gains the victim's blood. */
    @Test
    void ritualOfTheBitterRoseFeedsEveryone() {
        Scenario s = Scenario.table("Anna", "Bob");
        int adrino = s.ready("Anna", "Adrino Manauara", 3);
        int whisper = s.ready("Anna", "Whisper", 1);
        s.torpor("Bob", "Crystal Lynn", 2);
        s.hand("Anna", "Ritual of the Bitter Rose");
        s.library("Anna", "Lost in Crowds");
        s.turn("Anna", Phase.MINION).run("Anna: Adrino Manauara diablerises Crystal Lynn",
                "Anna: play Ritual of the Bitter Rose");
        assertEquals(7, s.c(adrino).counters, "3 + 2 from the diablerie, + 2: " + log(s));
        assertEquals(3, s.c(whisper).counters, log(s));
    }

    /** Amaranth: when the opposing vampire should go to torpor, diablerize it instead. */
    @Test
    void amaranthDiablerizesInCombat() {
        Scenario s = Scenario.table("Anna", "Bob");
        int adrino = s.ready("Anna", "Branimira", 3);
        int c = s.ready("Bob", "Jenny Silver", 0);
        s.hand("Anna", "Amaranth");
        s.library("Anna", "Lost in Crowds");
        s.pool("Anna", 9); // Branimira: +1 intercept against the hunt's +1 stealth
        s.turn("Bob", Phase.MINION).run("Bob: Jenny Silver hunts", "Anna: Branimira blocks", "Anna: play Amaranth");
        assertEquals(Zone.ASH_HEAP, s.c(c).zone(), log(s));
        assertTrue(s.g.log().stream().anyMatch(l -> l.contains("diablerises Jenny Silver")), log(s));
        assertEquals(Zone.READY, s.c(adrino).zone(), "the blood hunt fails 0 to 0: " + log(s));
    }

    /** Obedient Flesh [DOM][PRO] before range: +1 strength this round. */
    @Test
    void obedientFleshStrength() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Adrino Manauara", 4);
        int c = s.ready("Bob", "Crystal Lynn", 5);
        s.hand("Anna", "Obedient Flesh");
        s.library("Anna", "Lost in Crowds");
        s.turn("Bob", Phase.MINION).run("Bob: Crystal Lynn bleeds Anna", "Anna: Adrino Manauara blocks",
                "Anna: play Obedient Flesh [DOM][PRO]");
        assertTrue(s.c(c).counters <= 3, "a hand strike for 2: " + log(s));
    }

    /**
     * One With the Land [PRO]: a locked Tzimisce unlocks and attempts to block an action directed at you; in the first
     * round of the resulting combat neither can strike.
     */
    @Test
    void oneWithTheLandBlocksWithoutStrikes() {
        Scenario s = Scenario.table("Anna", "Bob");
        int w = s.ready("Anna", "Marialena", 4);
        s.c(w).locked = true;
        int c = s.ready("Bob", "Crystal Lynn", 5);
        s.hand("Anna", "One With the Land");
        s.library("Anna", "Lost in Crowds");
        s.pool("Anna", 20);
        s.turn("Bob", Phase.MINION).run("Bob: Crystal Lynn bleeds Anna", "Anna: play One With the Land [PRO]");
        assertEquals(20, s.pool("Anna"), log(s));
        assertEquals(5, s.c(c).counters, "no strike in the first round: " + log(s));
        assertEquals(4, s.c(w).counters, log(s));
    }

    /** Thoughts Betrayed [dom]: the opposing minion takes 1 damage at strike resolution, even against a dodge. */
    @Test
    void thoughtsBetrayedDamages() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Neserian", 4);
        int c = s.ready("Bob", "Jenny Silver", 5);
        s.hand("Anna", "Thoughts Betrayed");
        s.library("Anna", "Lost in Crowds");
        s.turn("Bob", Phase.MINION).run("Bob: Jenny Silver bleeds Anna", "Anna: Neserian blocks",
                "Anna: play Thoughts Betrayed [dom]");
        assertTrue(s.g.log().contains("Jenny Silver takes 1 damage at strike resolution"), log(s));
        assertEquals(3, s.c(c).counters, "1 hand strike and 1 more: " + log(s));
    }

    /** Thoughts Betrayed [DOM]: the opposing minion cannot play strike cards this combat. */
    @Test
    void thoughtsBetrayedNoStrikeCards() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Adrino Manauara", 4);
        s.ready("Bob", "Jenny Silver", 5);
        s.hand("Anna", "Thoughts Betrayed");
        s.hand("Bob", "Donnybrook");
        s.library("Anna", "Lost in Crowds");
        s.turn("Bob", Phase.MINION).run("Bob: Jenny Silver bleeds Anna", "Anna: Adrino Manauara blocks",
                "Anna: play Thoughts Betrayed [DOM]");
        assertFalse(offered(s, "Bob", "strike with Donnybrook"), asked(s));
    }

    /** Donnybrook [obf]: burn the opponent's equipment with first strike; a Living Manse is not equipment in play. */
    @Test
    void donnybrookBurnsEquipment() {
        Scenario s = Scenario.table("Anna", "Bob");
        int jenny = s.ready("Anna", "Jenny Silver", 4);
        int c = s.ready("Bob", "Crystal Lynn", 5);
        int vest = s.on("Bob", "Kevlar Vest", c);
        s.hand("Anna", "Donnybrook");
        s.library("Anna", "Lost in Crowds");
        s.turn("Anna", Phase.MINION).run("Anna: Jenny Silver bleeds Bob", "Bob: Crystal Lynn blocks",
                "Anna: strike with Donnybrook [obf]", "Anna: Kevlar Vest");
        assertEquals(Zone.ASH_HEAP, s.c(vest).zone(), log(s));
        assertTrue(s.g.log().stream().noneMatch(l -> l.contains("Kevlar Vest") && l.contains("prevents")), log(s));
    }

    // ---- the rulings ---------------------------------------------------------------------------------------------------

    /** Unleash Hell's Fury is not locked by Faceless Night: it is not a minion (LSJ 20100210). */
    @Test
    void unleashHellsFuryNotLockedByFacelessNight() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Crystal Lynn", 4);
        int fury = s.card("Bob", "Unleash Hell's Fury", Zone.IN_PLAY);
        s.hand("Anna", "Faceless Night", "Lost in Crowds");
        s.library("Anna", "Lost in Crowds", "Lost in Crowds");
        s.pool("Bob", 20);
        s.turn("Anna", Phase.MINION).run("Anna: Crystal Lynn bleeds Bob", "Bob: Unleash Hell's Fury blocks",
                "Anna: play Faceless Night [OBF]", "Anna: play Lost in Crowds [OBF]");
        assertEquals(19, s.pool("Bob"), "stealth 3 against intercept 2: " + log(s));
        assertEquals(Zone.IN_PLAY, s.c(fury).zone(), log(s));
        assertFalse(s.c(fury).locked, log(s));
    }

    /** Elder Impersonation on Unleash Hell's Fury: the attempt fails and it cannot attempt to block again (LSJ 20100210). */
    @Test
    void elderImpersonationStopsUnleashHellsFury() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Crystal Lynn", 4);
        int fury = s.card("Bob", "Unleash Hell's Fury", Zone.IN_PLAY);
        s.hand("Anna", "Elder Impersonation");
        s.library("Anna", "Lost in Crowds");
        s.pool("Bob", 20);
        s.turn("Anna", Phase.MINION).run("Anna: Crystal Lynn bleeds Bob", "Bob: Unleash Hell's Fury blocks",
                "Anna: play Elder Impersonation [OBF]");
        assertEquals(19, s.pool("Bob"), log(s) + "\n" + asked(s));
        assertEquals(Zone.IN_PLAY, s.c(fury).zone(), log(s));
        assertEquals(1, s.asked.stream().filter(q -> q.options().stream()
                .anyMatch(o -> o.label().equals("Unleash Hell's Fury blocks"))).count(), "one attempt only:\n" + asked(s));
    }

    /** The Kiss of Ra on Unleash Hell's Fury, a vampire while it attempts to block: the block does not happen (LSJ 20100210). */
    @Test
    void kissOfRaStopsUnleashHellsFury() {
        Scenario s = Scenario.table("Anna", "Bob");
        int arika = s.ready("Anna", "Arika", 6);
        int fury = s.card("Bob", "Unleash Hell's Fury", Zone.IN_PLAY);
        s.hand("Anna", "Kiss of Ra, The");
        s.library("Anna", "Lost in Crowds");
        s.pool("Bob", 20);
        s.turn("Anna", Phase.MINION).run("Anna: Arika bleeds Bob", "Bob: Unleash Hell's Fury blocks",
                "Anna: play Kiss of Ra, The [for]");
        assertEquals(Zone.IN_PLAY, s.c(fury).zone(), "no block, nothing burned: " + log(s));
        assertEquals(Zone.READY, s.c(arika).zone(), log(s));
        assertEquals(20, s.pool("Bob"), "the action is ended: " + log(s));
    }

    /** Revelation of the Serpent [PRE][PRO] does not unlock when the bleed ousts its target (ANK 20220210). */
    @Test
    void revelationNotAfterAnOust() {
        Scenario s = Scenario.table("Anna", "Bob", "Cid");
        int crystal = s.ready("Anna", "Crystal Lynn", 4);
        int branimira = s.ready("Bob", "Branimira", 4);
        s.ready("Cid", "Jenny Silver", 4);
        s.c(branimira).kinds.put(corruption(s, "Anna"), 2);
        s.hand("Anna", "Revelation of the Serpent");
        s.library("Anna", "Lost in Crowds");
        s.pool("Bob", 2);
        s.turn("Anna", Phase.MINION).run("Anna: Crystal Lynn bleeds Bob", "Anna: play Revelation of the Serpent [PRE][PRO]",
                "Anna: bleed");
        assertTrue(s.g.player(s.seat("Bob")).ousted, log(s));
        assertTrue(s.c(crystal).locked, log(s));
    }

    /** Libertas: the extra cost stops once the Anarch has failed to block, so not on the action card's cost (LSJ 20080818). */
    @Test
    void libertasNotAfterAFailedBlock() {
        Scenario s = Scenario.table("Anna", "Bob");
        int jenny = s.ready("Anna", "Jenny Silver", 4);
        s.on("Anna", "Libertas", jenny);
        int marialena = s.ready("Bob", "Marialena", 2);
        s.hand("Bob", "Obedient Flesh");
        s.turn("Bob", Phase.MINION);
        s.g.action = s.g.startAction(marialena, "bleed", s.seat("Anna"));
        s.g.action.blocker = jenny;
        var program = s.g.program(s.card("Bob", "Obedient Flesh", Zone.HAND));
        assertEquals(1, CardPlays.bloodCost(s.g, program, 0, marialena) - CardPlays.bloodCost(program), "while it blocks");
        s.g.action.blockFailed = true;
        assertEquals(0, CardPlays.bloodCost(s.g, program, 0, marialena) - CardPlays.bloodCost(program), "once it failed");
        s.g.action = null;
    }

    /**
     * Spying Mission is played as the bleed is about to be successful, after every other card, and nothing can be played
     * after it until the action resolves (LSJ 19980105): Bob, holding Archon Investigation and Deflection, is never asked again.
     */
    @Test
    void nothingAfterSpyingMission() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Crystal Lynn", 4);
        s.ready("Bob", "Branimira", 4);
        s.hand("Anna", "Spying Mission");
        s.hand("Bob", "Archon Investigation", "Deflection");
        s.library("Anna", "Lost in Crowds");
        s.pool("Bob", 20);
        s.turn("Anna", Phase.MINION).run("Anna: Crystal Lynn bleeds Bob", "Anna: play Spying Mission [OBF]");
        int mission = -1;
        for (int i = 0; i < s.asked.size(); i++) {
            if (s.asked.get(i).options().stream().anyMatch(o -> o.label().contains("Spying Mission"))) {
                mission = i;
            }
        }
        assertTrue(mission >= 0, asked(s));
        for (int i = mission + 1; i < s.asked.size(); i++) {
            assertTrue(s.asked.get(i).seat() != s.seat("Bob"), "Bob asked after Spying Mission:\n" + asked(s));
        }
        assertEquals(20, s.pool("Bob"), log(s));
    }

    /** Dabbler is not usable when the action is cancelled as it is played (ANK 20220411). */
    @Test
    void dabblerNotAfterACancel() {
        Scenario s = Scenario.table("Anna", "Bob");
        int crystal = s.ready("Anna", "Crystal Lynn", 4);
        s.on("Anna", "Dabbler", crystal);
        s.hand("Anna", "Platinum Protocol, The");
        s.hand("Bob", "Direct Intervention");
        s.library("Anna", "Lost in Crowds");
        s.pool("Bob", 20);
        s.turn("Anna", Phase.MINION).run("Anna: Crystal Lynn plays Platinum Protocol, The [obf][pre][pro]",
                "Bob: play Direct Intervention");
        assertFalse(offered(s, "Anna", "use Dabbler"), asked(s));
        assertEquals(4, s.c(crystal).counters, log(s));
    }
    /**
     * Spying Mission cancelled as it is played (Direct Intervention): the bleed goes on, and it is too late for the target
     * to play reactions (LSJ 20050607).
     */
    @Test
    void spyingMissionCancelled() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Crystal Lynn", 4);
        s.ready("Bob", "Branimira", 4);
        int mission = s.card("Anna", "Spying Mission", Zone.HAND);
        s.hand("Bob", "Direct Intervention", "Deflection");
        s.library("Anna", "Lost in Crowds");
        s.pool("Bob", 20);
        s.turn("Anna", Phase.MINION).run("Anna: Crystal Lynn bleeds Bob", "Anna: play Spying Mission [OBF]",
                "Bob: play Direct Intervention");
        assertEquals(Zone.ASH_HEAP, s.c(mission).zone(), log(s));
        assertEquals(18, s.pool("Bob"), "1 for Direct Intervention, the bleed succeeds: " + log(s));
        assertFalse(s.g.log().stream().anyMatch(l -> l.contains("Deflection")), log(s));
    }

    /** The British Museum's reduction applies to every such equipment, the basic equip action too (ANK 20221026). */
    @Test
    void britishMuseumReducesEveryEquip() {
        Scenario s = Scenario.table("Anna", "Bob");
        int w = s.ready("Anna", "Whisper", 4);
        s.card("Anna", "British Museum, London, The", Zone.IN_PLAY);
        int manse = s.card("Anna", "Living Manse", Zone.HAND);
        s.library("Anna", "Lost in Crowds");
        s.turn("Anna", Phase.MINION).run("Anna: Whisper equips with Living Manse");
        assertEquals(w, s.c(manse).host(), log(s));
        assertEquals(4, s.c(w).counters, "the Manse's 1 blood, 1 fewer: " + log(s));
    }

    /** A vampire that laid low comes back by the normal influence rule, once it has blood equal to its capacity (TOM 19951209). */
    @Test
    void layLowReturnsByInfluence() {
        Scenario s = Scenario.table("Anna", "Bob");
        int adrino = s.ready("Anna", "Adrino Manauara", 3);
        s.torpor("Bob", "Crystal Lynn", 2);
        s.hand("Anna", "Lay Low");
        s.library("Anna", "Lost in Crowds");
        s.edge("Bob");
        s.turn("Anna", Phase.MINION).run("Anna: Adrino Manauara diablerises Crystal Lynn",
                "Bob: burn the Edge: 1 vote for", "Anna: play Lay Low");
        assertEquals(Zone.UNCONTROLLED, s.c(adrino).zone(), log(s));
        s.c(adrino).counters = 8;
        s.turn("Anna", Phase.INFLUENCE).run();
        assertTrue(offered(s, "Anna", "Adrino Manauara"), asked(s));
    }
    /** Dabbler counts every card played, a cancelled one too (ANK 20220411): [obf], then [pre][pro] cancelled. */
    @Test
    void dabblerCountsACancelledCard() {
        Scenario s = Scenario.table("Anna", "Bob");
        int crystal = s.ready("Anna", "Crystal Lynn", 4);
        s.on("Anna", "Dabbler", crystal);
        s.hand("Anna", "Platinum Protocol, The", "Revelation of the Serpent");
        s.hand("Bob", "Direct Intervention");
        s.library("Anna", "Lost in Crowds", "Lost in Crowds");
        s.pool("Bob", 20);
        s.turn("Anna", Phase.MINION).run("Anna: Crystal Lynn plays Platinum Protocol, The [obf]", "Bob: pass",
                "Anna: play Revelation of the Serpent [pre][pro]", "Bob: play Direct Intervention", "Anna: use Dabbler",
                "Anna: gain");
        assertTrue(s.g.log().stream().anyMatch(l -> l.contains("Revelation of the Serpent") && l.contains("cancel")), log(s));
        assertEquals(5, s.c(crystal).counters, log(s));
    }
}
