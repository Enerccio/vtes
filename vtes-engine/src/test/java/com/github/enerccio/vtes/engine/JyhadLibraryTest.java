package com.github.enerccio.vtes.engine;

import com.github.enerccio.vtes.cards.Card;
import com.github.enerccio.vtes.cards.Discipline;
import com.github.enerccio.vtes.cards.DisciplineLevel;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static com.github.enerccio.vtes.engine.DeckRulingsTest.asked;
import static com.github.enerccio.vtes.engine.DeckRulingsTest.log;
import static com.github.enerccio.vtes.engine.DeckRulingsTest.offered;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The library cards of Jyhad (1994), ported card by card: every one scripted so far runs, and each kernel piece they
 * brought has a scenario with a card that uses it.
 */
class JyhadLibraryTest {

    @Test
    void everyScriptedJyhadLibraryCardRuns() {
        List<Card> library = JyhadCryptTest.jyhad(false);
        assertEquals(326, library.size());
        List<String> problems = new ArrayList<>();
        int scripted = 0;
        for (Card c : library) {
            var p = Scenario.REGISTRY.find(c.id());
            if (p.isPresent()) {
                scripted++;
                RunnableCardsTest.missing(p.get()).forEach(m -> problems.add(c.name() + ": " + m));
            }
        }
        System.out.println("Jyhad library: " + scripted + " of " + library.size() + " scripted");
        assertEquals(List.of(), problems);
    }

    /**
     * A Master: Discipline card gives +1 level and +1 capacity ("Discipline." on the card, Celerity, as "Master: Discipline."
     * on Auspex); a second makes it superior, and none goes on a vampire with the superior level.
     */
    @Test
    void disciplineCardsGiveALevelAndCapacity() {
        Scenario s = Scenario.table("Anna", "Bob");
        int v = s.ready("Anna", "Test Bleeder", 4);
        s.hand("Anna", "Celerity", "Celerity", "Celerity", "Auspex");
        s.turn("Anna", Phase.MASTER).run("Anna: play Celerity", "Anna: Test Bleeder");
        assertTrue(s.g.has(v, new DisciplineLevel(Discipline.CELERITY, false)), log(s));
        assertFalse(s.g.has(v, new DisciplineLevel(Discipline.CELERITY, true)));
        assertEquals(5, s.g.capacity(v));
        s.turn("Anna", Phase.MASTER, 3).run("Anna: play Celerity", "Anna: Test Bleeder");
        assertTrue(s.g.has(v, new DisciplineLevel(Discipline.CELERITY, true)), log(s));
        assertEquals(6, s.g.capacity(v));
        s.turn("Anna", Phase.MASTER, 5).run();
        assertFalse(s.labels().stream().anyMatch(l -> l.contains("play Celerity")),
                "no third Celerity on a superior one: " + s.labels());
        s.run("Anna: play Auspex", "Anna: Test Bleeder");
        assertTrue(s.g.has(v, new DisciplineLevel(Discipline.AUSPEX, false)), log(s));
        assertEquals(7, s.g.capacity(v));
    }

    /**
     * A strike card's maneuver: "the minion plays the strike card during this step instead of during the choose strike
     * step", and it is then their strike (Rulebook p. 29). Thrown Gate [pot] takes Hector Sosa to long range, where his
     * 1R strike hits and the hand strike misses.
     */
    @Test
    void strikeCardPlayedForItsManeuver() {
        Scenario s = Scenario.table("Anna", "Bob");
        int tamoszius = s.ready("Anna", "Tamoszius", 3);
        int hector = s.ready("Bob", "Hector Sosa", 3);
        s.hand("Bob", "Thrown Gate");
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius bleeds Bob", "Bob: Hector Sosa blocks",
                "Bob: play Thrown Gate [pot] for its maneuver", "Bob: strike with Thrown Gate [pot]");
        assertTrue(s.g.log().contains("range: long"), log(s));
        assertEquals(List.of("strike with Thrown Gate [pot]"), s.asked("Bob", "combat.strike").getFirst().options().stream()
                .map(Question.Option::label).toList(), "committed to the card's strike");
        assertEquals(2, s.c(tamoszius).counters(), "1R damage, mended with 1 blood: " + log(s));
        assertEquals(3, s.c(hector).counters(), "the hand strike misses at long range");
        assertEquals(Zone.ASH_HEAP, s.c(s.g.player(s.seat("Bob")).zone(Zone.ASH_HEAP).getFirst()).zone);
    }

    /**
     * Dodge: "Do not replace until after combat", even chosen as a strike; and Open Grate, a press only usable to end
     * combat, needs a press to continue to answer. Bob draws Open Grate only once combat is over, so he can't end the
     * second round Anna pressed for.
     */
    @Test
    void dodgeIsReplacedAfterCombat() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Tamoszius", 4);
        s.ready("Bob", "Kathy Glens", 4);
        s.hand("Anna", "Resist Earth's Grasp");
        s.hand("Bob", "Dodge");
        s.library("Bob", "Open Grate");
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius bleeds Bob", "Bob: Kathy Glens blocks",
                "Bob: strike with Dodge", "Anna: play Resist Earth's Grasp [cel] with Tamoszius", "Anna: press");
        assertTrue(s.g.log().contains("round 2"), log(s));
        assertFalse(offered(s, "Bob", "Open Grate"), "not drawn until combat ends: " + asked(s));
        assertEquals(List.of("Open Grate"), s.g.player(s.seat("Bob")).zone(Zone.HAND).stream().map(s.g::name).toList(),
                "replaced after combat");
    }

    // ---- rulings that waited for these cards --------------------------------------------------------------------------

    /** Thoughts Betrayed [DOM]: a strike card can't be played for its maneuver either (ANK 20210928-2). */
    @Test
    void thoughtsBetrayedStopsAStrikeCardsManeuver() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Adrino Manauara", 4);
        s.ready("Bob", "Calebos", 5);
        s.hand("Anna", "Thoughts Betrayed");
        s.hand("Bob", "Aid from Bats");
        s.library("Anna", "Lost in Crowds");
        s.turn("Bob", Phase.MINION).run("Bob: Calebos bleeds Anna", "Anna: Adrino Manauara blocks",
                "Anna: play Thoughts Betrayed [DOM]");
        assertTrue(s.g.log().stream().anyMatch(l -> l.contains("Thoughts Betrayed")), log(s));
        assertFalse(offered(s, "Bob", "Aid from Bats"), asked(s));
    }

    /** Ensnare a Beast's extra cost is paid by a strike card played for its maneuver (LSJ 20090529). */
    @Test
    void ensnareABeastTaxesAStrikeCardsManeuver() {
        Scenario s = Scenario.table("Anna", "Bob");
        int bear = s.ready("Anna", "Lucretia, Cess Queen", 6); // +1 stealth: Ensnare's intercept is needed
        s.hand("Anna", "Aid from Bats");
        int calebos = s.ready("Bob", "Calebos", 6);
        s.c(calebos).path = "Caine"; // Ensnare a Beast requires the Path of Caine
        s.hand("Bob", "Ensnare a Beast");
        s.turn("Anna", Phase.MINION).run("Anna: Lucretia, Cess Queen bleeds Bob", "Bob: Calebos blocks",
                "Bob: Ensnare a Beast [ANI]", "Anna: play Aid from Bats [ANI] for its maneuver",
                "Anna: strike with Aid from Bats [ANI]");
        assertTrue(s.g.log().contains("range: long"), log(s));
        assertEquals(6 - 1, s.c(bear).counters, "Ensnare's 1 blood; the hand strike misses at long range: " + log(s));
        assertEquals(6 - 1, s.c(calebos).counters, log(s));
    }

    /**
     * Target Vitals is played as the strike is chosen, even when Thrown Gate's maneuver committed the minion to it in the
     * determine range step (LSJ 20080409).
     */
    @Test
    void targetVitalsOnACommittedStrike() {
        Scenario s = Scenario.table("Anna", "Bob");
        int tamoszius = s.ready("Anna", "Tamoszius", 4);
        s.ready("Bob", "Hector Sosa", 3);
        s.hand("Bob", "Thrown Gate", "Target Vitals");
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius bleeds Bob", "Bob: Hector Sosa blocks",
                "Bob: play Thrown Gate [pot] for its maneuver", "Bob: strike with Thrown Gate [pot]", "Bob: Target Vitals");
        assertTrue(s.g.log().stream().anyMatch(l -> l.contains("Target Vitals")), log(s));
        assertEquals(4 - 3, s.c(tamoszius).counters, "1R and 2 more, each mended with 1 blood: " + log(s));
    }

    /** Spirit Marionette [OBE]'s forced bleed can be a bleed card: Computer Hacking (LSJ 20021121-2). */
    @Test
    void spiritMarionetteBleedsWithACard() {
        Scenario s = Scenario.table("Anna", "Bob", "Carl");
        s.ready("Anna", "Saulot, The Wanderer", 6);
        s.ready("Anna", "Neighbor John", 4);
        int tamoszius = s.ready("Bob", "Tamoszius", 3);
        s.hand("Anna", "Spirit Marionette", "Computer Hacking");
        s.turn("Anna", Phase.MINION).run("Anna: Saulot, The Wanderer plays Spirit Marionette [OBE]", "Anna: Bob", "Anna: Tamoszius");
        Question next = s.g.next();
        assertTrue(next.options().stream().anyMatch(o -> o.label().contains("Computer Hacking")), "the card is offered: " + next);
        s.run("Anna: Tamoszius plays Computer Hacking");
        assertEquals(28, s.pool("Bob"), "bleed 1 and Computer Hacking's +1: " + log(s));
        assertEquals(s.seat("Bob"), s.g.controller(tamoszius), "back after the action: " + log(s));
    }

    /** Open Grate answers a press to continue, ending combat; with no press to continue it isn't offered. */
    @Test
    void openGrateOnlyEndsCombat() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Tamoszius", 4);
        s.ready("Bob", "Kathy Glens", 4);
        s.hand("Bob", "Open Grate");
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius bleeds Bob", "Bob: Kathy Glens blocks");
        assertFalse(offered(s, "Bob", "Open Grate"), asked(s));

        Scenario t = Scenario.table("Anna", "Bob");
        t.ready("Anna", "Tamoszius", 4);
        t.ready("Bob", "Kathy Glens", 4);
        t.hand("Anna", "Resist Earth's Grasp");
        t.hand("Bob", "Open Grate");
        t.turn("Anna", Phase.MINION).run("Anna: Tamoszius bleeds Bob", "Bob: Kathy Glens blocks",
                "Anna: pass", "Anna: pass", "Anna: play Resist Earth's Grasp [cel] with Tamoszius", "Anna: press",
                "Bob: play Open Grate with Kathy Glens");
        assertTrue(t.g.log().contains("Kathy Glens presses to end combat"), log(t));
        assertFalse(t.g.log().contains("round 2"), log(t));
    }

    /** Cat Burglary: "If more than 1 pool is bled with this action, ignore the excess", with Leverage's +1 on top. */
    @Test
    void catBurglaryIgnoresTheExcess() {
        Scenario s = Scenario.table("Anna", "Bob").edge("Anna");
        s.ready("Anna", "Tamoszius", 4);
        s.hand("Anna", "Cat Burglary", "Leverage");
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius plays Cat Burglary [cel]", "Anna: play Leverage");
        assertTrue(s.g.log().stream().anyMatch(l -> l.contains("Leverage")), log(s));
        assertEquals(29, s.pool("Bob"), "bleed 2, 1 burned: " + log(s));
    }

    /** Dominate Kine [DOM]: (D) steal a location. */
    @Test
    void dominateKineStealsALocation() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Gerald Windham", 4);
        int haven = s.card("Bob", "Powerbase: Chicago", Zone.IN_PLAY);
        s.hand("Anna", "Dominate Kine");
        s.turn("Anna", Phase.MINION).run("Anna: Gerald Windham plays Dominate Kine [DOM]", "Anna: Bob",
                "Anna: Powerbase: Chicago");
        assertEquals(s.seat("Anna"), s.g.controller(haven), log(s));
    }

    /** Powerbase: Chicago: a blood each unlock phase, then all of it to the pool. */
    @Test
    void powerbaseChicagoSavesBlood() {
        Scenario s = Scenario.table("Anna", "Bob");
        int chicago = s.card("Anna", "Powerbase: Chicago", Zone.IN_PLAY);
        s.c(chicago).counters = 3;
        s.turn("Anna", Phase.UNLOCK).run("Anna: blood", "Anna: gain_pool");
        assertEquals(33, s.pool("Anna"), log(s));
        assertEquals(0, s.c(chicago).counters);
    }

    /** Society of Leopold: in its bearer's controller's unlock phase, 1 blood or the vampire is burned. */
    @Test
    void societyOfLeopoldTakesItsBlood() {
        Scenario s = Scenario.table("Anna", "Bob");
        int v = s.ready("Bob", "Tamoszius", 3);
        s.hand("Anna", "Society of Leopold");
        s.turn("Anna", Phase.MASTER).run("Anna: play Society of Leopold", "Anna: Tamoszius");
        s.turn("Bob", Phase.UNLOCK, 2).run("Bob: burn_blood");
        assertEquals(2, s.c(v).counters, log(s));
    }

    /** Aching Beauty's pool burn is triggered by the block, so it applies even when Change of Target ends the action (RTR 19991206). */
    @Test
    void achingBeautyAgainstChangeOfTarget() {
        Scenario s = Scenario.table("Anna", "Bob");
        int tamoszius = s.ready("Anna", "Tamoszius", 3);
        s.on("Anna", "Aching Beauty", tamoszius);
        s.ready("Bob", "Ayelech", 3);
        s.hand("Anna", "Change of Target");
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius bleeds Bob", "Bob: Ayelech blocks", "Anna: play Change of Target");
        assertTrue(s.g.log().contains("the action ends"), log(s));
        assertEquals(29, s.pool("Bob"), log(s));
    }

    /** KRCG News Radio's intercept for a minion under Secure Haven costs nothing more: a card in play (ANK 20221120). */
    @Test
    void krcgNewsRadioOnASecureHaven() {
        Scenario s = Scenario.table("Anna", "Bob");
        int tamoszius = s.ready("Anna", "Tamoszius", 3);
        s.on("Anna", "Secure Haven", tamoszius);
        s.card("Anna", "KRCG News Radio", Zone.IN_PLAY);
        s.ready("Bob", "Lucretia, Cess Queen", 4);
        s.turn("Bob", Phase.MINION).run("Bob: Lucretia, Cess Queen bleeds Anna", "Anna: Tamoszius blocks",
                "Anna: use KRCG News Radio \"intercept\"", "Anna: Tamoszius");
        assertTrue(s.g.log().stream().anyMatch(l -> l.contains("KRCG")), log(s));
        assertTrue(s.g.log().stream().anyMatch(l -> l.contains("is blocked by Tamoszius")), log(s));
        assertEquals(30, s.pool("Anna"), "no bleed, nothing more paid: " + log(s));
    }

    /** XTC-Laced Blood, played as a hunt succeeds: in the vampire's next minion phase it must hunt, even at capacity. */
    @Test
    void xtcLacedBloodForcesAHunt() {
        Scenario s = Scenario.table("Anna", "Bob");
        int v = s.ready("Anna", "Test Bleeder", 1);
        s.ready("Anna", "Lauren", 4); // so the minion phase waits after the hunt
        s.hand("Bob", "XTC-Laced Blood");
        s.turn("Anna", Phase.MINION).run("Anna: Test Bleeder hunts", "Bob: play XTC-Laced Blood", "Bob: Test Bleeder");
        assertTrue(s.g.log().stream().anyMatch(l -> l.contains("XTC-Laced Blood")), log(s));
        s.c(v).counters = 4;
        s.c(v).locked = false;
        s.turn("Anna", Phase.MINION, 5).run();
        assertTrue(s.labels().contains("Test Bleeder hunts"), s.labels().toString());
        assertFalse(s.labels().contains("Test Bleeder bleeds Bob"), "must hunt at capacity: " + s.labels());
    }

    /** Day Operation [for]: vampires cannot block, and the acting vampire goes to torpor after the action. */
    @Test
    void dayOperationThenTorpor() {
        Scenario s = Scenario.table("Anna", "Bob");
        int arika = s.ready("Anna", "Arika", 6);
        s.ready("Bob", "Tamoszius", 4);
        s.hand("Anna", "Day Operation");
        s.turn("Anna", Phase.MINION).run("Anna: Arika bleeds Bob", "Anna: play Day Operation [for]", "Anna: Arika");
        assertFalse(s.asked("Bob", "action.block").stream().anyMatch(q -> q.options().stream()
                .anyMatch(o -> o.label().contains("Tamoszius blocks"))), log(s));
        assertEquals(27, s.pool("Bob"), "Arika bleeds for 3: " + log(s));
        assertEquals(Zone.TORPOR, s.c(arika).zone(), log(s));
    }

    /** Graverobbing [DOM]: steal a vampire in torpor, and burn 2 blood to move it to the ready region. */
    @Test
    void graverobbingStealsFromTorpor() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Gerald Windham", 4);
        int v = s.torpor("Bob", "Tamoszius", 2);
        s.hand("Anna", "Graverobbing");
        s.turn("Anna", Phase.MINION).run("Anna: Gerald Windham plays Graverobbing [DOM]", "Anna: Bob", "Anna: Tamoszius",
                "Anna: yes");
        assertEquals(s.seat("Anna"), s.g.controller(v), log(s));
        assertEquals(Zone.READY, s.c(v).zone(), log(s));
    }

    /** Kindred Segregation: every ally is burned unless its controller pays its pool cost again. */
    @Test
    void kindredSegregationBurnsAllies() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Tamoszius", 3);
        int carlton = s.ready("Bob", "Carlton Van Wyk", 2);
        s.hand("Anna", "Kindred Segregation");
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius plays Kindred Segregation", "Bob: no block",
                "Anna: Kindred Segregation: 1 vote for", "Bob: burn_pool");
        assertTrue(s.g.log().stream().anyMatch(l -> l.contains("the referendum passes")), log(s));
        assertEquals(Zone.READY, s.c(carlton).zone(), log(s));
        assertEquals(28, s.pool("Bob"), "Carlton's 2 pool again: " + log(s));
    }

    /** Millicent Smith: a blocked vampire of hers is burned with her, without combat. */
    @Test
    void millicentSmithBurnsTheBlockedVampire() {
        Scenario s = Scenario.table("Anna", "Bob");
        int tamoszius = s.ready("Anna", "Tamoszius", 3);
        int millicent = s.card("Anna", "Millicent Smith, Puritan Vampire Hunter", Zone.IN_PLAY);
        s.ready("Bob", "Ayelech", 3);
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius bleeds Bob", "Bob: Ayelech blocks");
        assertEquals(Zone.ASH_HEAP, s.c(tamoszius).zone(), log(s));
        assertEquals(Zone.ASH_HEAP, s.c(millicent).zone(), log(s));
        assertFalse(s.g.log().stream().anyMatch(l -> l.startsWith("combat:")), log(s));
    }

    /** Police Department: lock to give a minion you control in combat a press, only usable to end combat. */
    @Test
    void policeDepartmentEndsCombat() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Tamoszius", 4);
        s.ready("Bob", "Kathy Glens", 4);
        s.card("Bob", "Police Department", Zone.IN_PLAY);
        s.hand("Anna", "Resist Earth's Grasp");
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius bleeds Bob", "Bob: Kathy Glens blocks",
                "Anna: pass", "Anna: pass", "Anna: play Resist Earth's Grasp [cel] with Tamoszius", "Anna: press",
                "Bob: use Police Department", "Bob: Kathy Glens");
        assertTrue(s.g.log().contains("Kathy Glens presses to end combat"), log(s));
        assertFalse(s.g.log().contains("round 2"), log(s));
    }

    /** Mob Connections: lock to give a minion you control in combat a press, only usable to continue combat. */
    @Test
    void mobConnectionsContinuesCombat() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Tamoszius", 4);
        s.ready("Bob", "Kathy Glens", 4);
        s.card("Anna", "Mob Connections", Zone.IN_PLAY);
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius bleeds Bob", "Bob: Kathy Glens blocks",
                "Anna: use Mob Connections", "Anna: Tamoszius");
        assertTrue(s.g.log().contains("round 2"), log(s));
    }

    /** Tragic Love Affair: the Methuselah with the Edge may burn it to burn the card. */
    @Test
    void tragicLoveAffairBurnedWithTheEdge() {
        Scenario s = Scenario.table("Anna", "Bob").edge("Bob");
        int tamoszius = s.ready("Anna", "Tamoszius", 4);
        int affair = s.on("Anna", "Tragic Love Affair", tamoszius);
        s.turn("Bob", Phase.MASTER).run("Bob: use Tragic Love Affair \"burn\"");
        assertEquals(Zone.ASH_HEAP, s.c(affair).zone(), log(s));
        assertEquals(null, s.edge(), log(s));
    }

    /** Manstopper Rounds: the gun inflicts 1 more damage each strike for the rest of the combat. */
    @Test
    void manstopperRoundsOnAGun() {
        Scenario s = Scenario.table("Anna", "Bob");
        int tamoszius = s.ready("Anna", "Tamoszius", 5);
        int hector = s.ready("Bob", "Hector Sosa", 4);
        s.on("Bob", ".44 Magnum", hector);
        s.hand("Bob", "Manstopper Rounds");
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius bleeds Bob", "Bob: Hector Sosa blocks",
                "Bob: .44 Magnum: 2R damage", "Bob: play Manstopper Rounds");
        assertTrue(s.g.log().stream().anyMatch(l -> l.contains("Manstopper Rounds")), log(s));
        assertEquals(5 - 3, s.c(tamoszius).counters, "3 damage, mended with 1 blood each: " + log(s));
    }

    /** Aaron's Feeding Razor: +1 hunt, so the basic hunt gains 2 blood. */
    @Test
    void feedingRazorAddsToTheHunt() {
        Scenario s = Scenario.table("Anna", "Bob");
        int v = s.ready("Anna", "Tamoszius", 1);
        s.on("Anna", "Aaron's Feeding Razor", v);
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius hunts");
        assertEquals(3, s.c(v).counters, log(s));
    }

    /** Grenade: 3R damage; at close range its bearer takes 1 damage too, and it is burned after use. */
    @Test
    void grenadeHurtsItsBearerAtCloseRange() {
        Scenario s = Scenario.table("Anna", "Bob");
        int tamoszius = s.ready("Anna", "Tamoszius", 5);
        int hector = s.ready("Bob", "Hector Sosa", 4);
        int grenade = s.on("Bob", "Grenade", hector);
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius bleeds Bob", "Bob: Hector Sosa blocks", "Bob: Grenade: 3R damage");
        assertEquals(5 - 3, s.c(tamoszius).counters, log(s));
        assertEquals(4 - 2, s.c(hector).counters, "its own 1 and Tamoszius's hand strike: " + log(s));
        assertEquals(Zone.ASH_HEAP, s.c(grenade).zone(), log(s));
    }

    /** Burst of Sunlight [THA]: 2R aggravated damage, and the striking vampire takes 2 aggravated damage as well. */
    @Test
    void burstOfSunlightBurnsBoth() {
        Scenario s = Scenario.table("Anna", "Bob");
        int tamoszius = s.ready("Anna", "Tamoszius", 5);
        int gerald = s.ready("Bob", "Gerald Windham", 5);
        s.hand("Bob", "Burst of Sunlight");
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius bleeds Bob", "Bob: Gerald Windham blocks",
                "Bob: strike with Burst of Sunlight [THA]");
        assertTrue(s.g.log().stream().anyMatch(l -> l.contains("Burst of Sunlight")), log(s));
        assertTrue(s.c(tamoszius).counters < 5, log(s));
        assertTrue(s.c(gerald).counters < 4, "2 aggravated and the hand strike: " + log(s));
    }

    /** Rampage [pot]: (D) burn a location. */
    @Test
    void rampageBurnsALocation() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Hector Sosa", 4);
        int chicago = s.card("Bob", "Powerbase: Chicago", Zone.IN_PLAY);
        s.hand("Anna", "Rampage");
        s.turn("Anna", Phase.MINION).run("Anna: Hector Sosa plays Rampage", "Anna: Bob", "Anna: Powerbase: Chicago");
        assertEquals(Zone.ASH_HEAP, s.c(chicago).zone(), log(s));
    }

    /** Gird Minions: pool to one or more of your vampires, as many as you like. */
    @Test
    void girdMinionsMovesPool() {
        Scenario s = Scenario.table("Anna", "Bob");
        int tamoszius = s.ready("Anna", "Tamoszius", 1);
        int lauren = s.ready("Anna", "Lauren", 1);
        s.hand("Anna", "Gird Minions");
        s.turn("Anna", Phase.MASTER).run("Anna: play Gird Minions", "Anna: 3", "Anna: 2");
        assertEquals(1 + 3, s.c(tamoszius).counters, log(s));
        assertEquals(1 + 2, s.c(lauren).counters, log(s));
        assertEquals(25, s.pool("Anna"), log(s));
    }

    /** Political Backlash: as a referendum fails, the acting vampire's controller burns 2 pool. */
    @Test
    void politicalBacklashOnAFailedReferendum() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Tamoszius", 3);
        s.ready("Bob", "Lauren", 3);
        s.hand("Anna", "Kine Resources Contested");
        s.hand("Bob", "Political Backlash");
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius plays Kine Resources Contested", "Bob: no block",
                "Anna: 1 point to Bob", "Anna: 1 point to Bob", "Anna: 1 point to Bob", "Anna: 1 point to Anna",
                "Bob: play Political Backlash");
        assertTrue(s.g.log().stream().anyMatch(l -> l.contains("fails")), log(s));
        assertEquals(28, s.pool("Anna"), log(s));
    }

    /** Scorn of Adonis: each Methuselah who cast votes or ballots against burns 1 pool once the results are tallied. */
    @Test
    void scornOfAdonisBurnsTheNays() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Tamoszius", 3);
        s.hand("Anna", "Kine Resources Contested", "Scorn of Adonis");
        s.edge("Bob");
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius plays Kine Resources Contested",
                "Anna: 1 point to Bob", "Anna: 1 point to Bob", "Anna: 1 point to Bob", "Anna: 1 point to Anna",
                "Anna: Scorn of Adonis", "Anna: Kine Resources Contested: 1 vote for", "Bob: burn the Edge: 1 vote against");
        assertTrue(s.g.log().contains("the referendum fails, 1 to 1"), log(s));
        assertEquals(29, s.pool("Bob"), log(s));
        assertEquals(30, s.pool("Anna"), "voted for: " + log(s));
    }

    /** A referendum cancelled by Delaying Tactics is not tallied: no Scorn of Adonis, no Bribes payout (LSJ 20010209). */
    @Test
    void delayingTacticsStopsTheTally() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Tamoszius", 3);
        s.ready("Bob", "Lauren", 4);
        s.hand("Anna", "Kine Resources Contested", "Scorn of Adonis", "Bribes");
        s.hand("Bob", "Delaying Tactics");
        s.edge("Bob");
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius plays Kine Resources Contested",
                "Anna: 1 point to Bob", "Anna: 1 point to Bob", "Anna: 1 point to Bob", "Anna: 1 point to Anna",
                "Anna: Bribes", "Anna: Scorn of Adonis", "Anna: Kine Resources Contested: 1 vote for",
                "Bob: burn the Edge: 1 vote against", "Bob: play Delaying Tactics");
        assertTrue(s.g.log().contains("the referendum is cancelled"), log(s));
        assertEquals(30, s.pool("Bob"), "no Scorn of Adonis: " + log(s));
        assertEquals(31, s.pool("Anna"), "Bribes' own pool only: " + log(s));
    }

    /** Bribes: +1 pool, and each other Methuselah who voted only for gains 1 pool as the referendum is tallied. */
    @Test
    void bribesPaysTheAyes() {
        Scenario s = Scenario.table("Anna", "Bob", "Cora");
        s.ready("Anna", "Tamoszius", 3);
        s.hand("Anna", "Kine Resources Contested", "Bribes");
        s.edge("Cora");
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius plays Kine Resources Contested",
                "Anna: 1 point to Bob", "Anna: 1 point to Cora", "Anna: 1 point to Bob", "Anna: 1 point to Bob",
                "Anna: Bribes", "Anna: Kine Resources Contested: 1 vote for", "Cora: burn the Edge: 1 vote for");
        assertTrue(s.g.log().contains("the referendum passes, 2 to 0"), log(s));
        assertEquals(31, s.pool("Anna"), log(s));
        assertEquals(27, s.pool("Bob"), "voted nothing: " + log(s));
        assertEquals(30, s.pool("Cora"), "1 point, and 1 pool for the vote: " + log(s));
    }

    /** Camarilla Exemplary: for the rest of the game, a vampire attempting to block the chosen vampire burns 1 blood. */
    @Test
    void camarillaExemplaryForTheRestOfTheGame() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Tamoszius", 3);
        int ayelech = s.ready("Anna", "Ayelech", 3);
        s.ready("Bob", "Kathy Glens", 4);
        s.hand("Anna", "Camarilla Exemplary");
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius plays Camarilla Exemplary", "Bob: no block", "Anna: Ayelech",
                "Anna: Camarilla Exemplary: 1 vote for", "Anna: Ayelech bleeds Bob", "Bob: Kathy Glens blocks");
        assertTrue(s.g.log().stream().anyMatch(l -> l.contains("burns 1 blood to attempt to block")), log(s));
        s.g.turnNumber += 5;
        assertTrue(Statics.of(s.g, "block_cost").stream().anyMatch(e -> e.minion() == ayelech), "still there turns later");
    }

    /** Bomb: 5R damage, its bearer takes 5 too, and it is burned; or a (D) action to burn a location. */
    @Test
    void bombStrikesAndBurnsALocation() {
        Scenario s = Scenario.table("Anna", "Bob");
        int tamoszius = s.ready("Anna", "Tamoszius", 7);
        int hector = s.ready("Bob", "Hector Sosa", 7);
        int bomb = s.on("Bob", "Bomb", hector);
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius bleeds Bob", "Bob: Hector Sosa blocks", "Bob: Bomb: 5R damage");
        assertEquals(7 - 5, s.c(tamoszius).counters, log(s));
        assertEquals(7 - 5 - 1, s.c(hector).counters, "its own 5 and Tamoszius's hand strike: " + log(s));
        assertEquals(Zone.ASH_HEAP, s.c(bomb).zone(), log(s));

        Scenario t = Scenario.table("Anna", "Bob");
        int hector2 = t.ready("Anna", "Hector Sosa", 4);
        int bomb2 = t.on("Anna", "Bomb", hector2);
        int chicago = t.card("Bob", "Powerbase: Chicago", Zone.IN_PLAY);
        t.turn("Anna", Phase.MINION).run("Anna: Hector Sosa burns Bomb", "Anna: Bob", "Anna: Powerbase: Chicago");
        assertEquals(Zone.ASH_HEAP, t.c(chicago).zone(), log(t));
        assertEquals(Zone.ASH_HEAP, t.c(bomb2).zone(), log(t));
    }

    /** Muddled Vampire Hunter: enters combat as a (D) action and strikes with first strike, hand strikes too. */
    @Test
    void muddledVampireHunterStrikesFirst() {
        Scenario s = Scenario.table("Anna", "Bob");
        int hunter = s.ready("Anna", "Muddled Vampire Hunter", 1);
        int kathy = s.ready("Bob", "Kathy Glens", 3);
        s.turn("Anna", Phase.MINION).run("Anna: Muddled Vampire Hunter action: enter combat", "Anna: Bob", "Anna: Kathy Glens", "Bob: no block");
        assertEquals(Zone.TORPOR, s.c(kathy).zone(), log(s));
        assertEquals(Zone.READY, s.c(hunter).zone(), "Kathy goes to torpor before she strikes: " + log(s));
    }

    /** Rowan Ring: its strike sends the opposing vampire to torpor and moves the ring to it; it doesn't unlock there. */
    @Test
    void rowanRingStakesTheVampire() {
        Scenario s = Scenario.table("Anna", "Bob");
        int tamoszius = s.ready("Anna", "Tamoszius", 5);
        int hector = s.ready("Bob", "Hector Sosa", 4);
        int ring = s.on("Bob", "Rowan Ring", hector);
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius bleeds Bob", "Bob: Hector Sosa blocks", "Bob: Rowan Ring", "Bob: Tamoszius");
        assertEquals(Zone.TORPOR, s.c(tamoszius).zone(), log(s));
        assertEquals(tamoszius, s.c(ring).host, log(s));
        assertTrue(Statics.of(s.g, "does_not_unlock").stream().anyMatch(e -> e.minion() == tamoszius), log(s));
    }

    /** Aura Reading [aus]: the opposing minion's controller plays with an open hand for the rest of the combat. */
    @Test
    void auraReadingOpensTheHand() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Tamoszius", 5);
        s.ready("Bob", "Gerald Windham", 5);
        s.hand("Bob", "Aura Reading");
        s.hand("Anna", "Resist Earth's Grasp"); // a maneuver, so Anna is asked in the range step
        s.turn("Anna", Phase.MINION).run();
        s.answer("Anna: Tamoszius bleeds Bob");
        until(s, "Bob: Gerald Windham blocks");
        until(s, "Bob: Aura Reading [aus]");
        s.pending();
        assertTrue(s.g.combat != null, log(s));
        assertTrue(Statics.of(s.g, "open_hand").stream().anyMatch(e -> e.player() == s.seat("Anna")), log(s));
    }

    /** Elysium: The Arboretum: lock before range to end a combat between two Camarilla vampires, yours one of them. */
    @Test
    void arboretumEndsCamarillaCombat() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Tamoszius", 5);
        s.ready("Bob", "Ayelech", 5);
        int arboretum = s.card("Bob", "Elysium: The Arboretum", Zone.IN_PLAY);
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius bleeds Bob", "Bob: Ayelech blocks",
                "Bob: use Elysium: The Arboretum", "Bob: Ayelech");
        assertTrue(s.c(arboretum).locked(), log(s));
        assertFalse(s.g.log().stream().anyMatch(l -> l.contains("hand strike")), log(s));
    }

    /** Illegal Search and Seizure: burns a big weapon, and its bearer takes 1 unpreventable damage. */
    @Test
    void illegalSearchAndSeizureBurnsABigGun() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Tamoszius", 3);
        int hector = s.ready("Bob", "Hector Sosa", 4);
        int bomb = s.on("Bob", "Bomb", hector);
        s.hand("Anna", "Illegal Search and Seizure");
        s.turn("Anna", Phase.MASTER).run("Anna: play Illegal Search and Seizure", "Anna: Bomb");
        assertEquals(Zone.ASH_HEAP, s.c(bomb).zone(), log(s));
        assertEquals(3, s.c(hector).counters, log(s));
    }

    /**
     * An ally's strength and bleed come from its text ("2 strength, 0 bleed") when its script has no such trait: the
     * Muddled Vampire Hunter's import had none, and six other allies were played at 1 and 1.
     */
    @Test
    void allyStrengthAndBleedFromItsText() {
        Scenario s = Scenario.table("Anna", "Bob");
        int garou = s.ready("Anna", "Renegade Garou", 3);
        int zho = s.ready("Anna", "Thadius Zho", 3);
        assertEquals(2, s.g.strength(garou));
        assertEquals(0, s.g.bleedAmount(garou));
        assertEquals(0, s.g.strength(zho));
        assertEquals(2, s.g.bleedAmount(zho));
    }

    /**
     * Third Tradition: Progeny: the card becomes a 1-capacity Camarilla vampire of the acting vampire's clan, which cannot
     * act this turn, and gets up to 2 blood from the acting vampire.
     */
    @Test
    void progenyBecomesACamarillaVampire() {
        Scenario s = Scenario.table("Anna", "Bob");
        int ayelech = s.ready("Anna", "Ayelech", 5);
        s.ready("Bob", "Lauren", 3);
        int progeny = s.card("Anna", "Third Tradition: Progeny", Zone.HAND);
        s.turn("Anna", Phase.MINION).run("Anna: Ayelech plays Third Tradition: Progeny", "Anna: no", "Anna: 2");
        assertEquals(Zone.READY, s.c(progeny).zone(), log(s));
        assertTrue(s.g.isVampire(progeny), log(s));
        assertEquals("Camarilla", s.g.sect(progeny));
        assertEquals(s.g.clans(ayelech), s.g.clans(progeny));
        assertEquals(1, s.c(progeny).counters, "2 moved, the excess over its capacity drains: " + log(s));
        assertEquals(5 - 1 - 2, s.c(ayelech).counters, log(s));
        assertTrue(Statics.has(s.g, "cannot_act", progeny), "not this turn");
    }

    /**
     * Pulled Fangs: after a round in which this minion inflicted more damage, put it on the opposing vampire with 1
     * damage; that vampire cannot hunt, and goes to torpor when it must.
     */
    @Test
    void pulledFangsSendsAHungryVampireToTorpor() {
        Scenario s = Scenario.table("Anna", "Bob");
        int hector = s.ready("Anna", "Hector Sosa", 4);
        s.on("Anna", ".44 Magnum", hector);
        int tamoszius = s.ready("Bob", "Tamoszius", 5);
        int fangs = s.card("Anna", "Pulled Fangs", Zone.HAND);
        s.turn("Anna", Phase.MINION).run("Anna: Hector Sosa bleeds Bob", "Bob: Tamoszius blocks",
                "Anna: .44 Magnum: 2R damage", "Anna: Pulled Fangs", "Anna: Tamoszius");
        assertEquals(tamoszius, s.c(fangs).host, log(s));
        assertEquals(5 - 2 - 1, s.c(tamoszius).counters, log(s));
        assertTrue(Statics.has(s.g, "cannot_hunt", tamoszius));
        s.c(tamoszius).counters = 0;
        s.c(tamoszius).locked = false;
        s.turn("Bob", Phase.MINION).run("Bob: Tamoszius must hunt");
        assertEquals(Zone.TORPOR, s.c(tamoszius).zone(), log(s));
    }

    /** Elder Kindred Network: if the referendum fails, its caller burns 1 pool plus 1 for each vote of the difference. */
    @Test
    void elderKindredNetworkTaxesAFailedReferendum() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Tamoszius", 3);
        s.ready("Bob", "Arika", 5);
        s.hand("Anna", "Kine Resources Contested");
        s.hand("Bob", "Elder Kindred Network");
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius plays Kine Resources Contested", "Bob: no block",
                "Anna: 1 point to Bob", "Anna: 1 point to Bob", "Anna: 1 point to Bob", "Anna: 1 point to Anna",
                "Bob: Elder Kindred Network", "Anna: Kine Resources Contested: 1 vote for", "Bob: Arika: 4 votes against");
        assertTrue(s.g.log().contains("the referendum fails, 1 to 4"), log(s));
        assertEquals(30 - 1 - 3, s.pool("Anna"), log(s));
    }

    /** Disguised Weapon [obf]: before range, equip this vampire with a weapon from hand, paying its cost. */
    @Test
    void disguisedWeaponEquipsInCombat() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Tamoszius", 5);
        int lucretia = s.ready("Bob", "Lucretia, Cess Queen", 5);
        int magnum = s.card("Bob", ".44 Magnum", Zone.HAND);
        s.hand("Bob", "Disguised Weapon");
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius bleeds Bob", "Bob: Lucretia, Cess Queen blocks",
                "Bob: Disguised Weapon [obf]", "Bob: .44 Magnum");
        assertEquals(lucretia, s.c(magnum).host, log(s));
        assertEquals(28, s.pool("Bob"), "the Magnum's cost: " + log(s));
    }

    /** A Sniper Rifle equipped by Disguised Weapon after the block can't set the range (LSJ 20021028). */
    @Test
    void disguisedSniperRifleSetsNoRange() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Tamoszius", 5);
        int lucretia = s.ready("Bob", "Lucretia, Cess Queen", 5);
        int rifle = s.card("Bob", "Sniper Rifle", Zone.HAND);
        s.hand("Bob", "Disguised Weapon");
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius bleeds Bob", "Bob: Lucretia, Cess Queen blocks",
                "Bob: Disguised Weapon [obf]", "Bob: Sniper Rifle");
        assertEquals(lucretia, s.c(rifle).host, log(s));
        assertFalse(s.g.log().stream().anyMatch(l -> l.contains("long range")), log(s));
        assertFalse(s.asked("Bob", "combat.before_range").stream().flatMap(q -> q.options().stream())
                .anyMatch(o -> o.label().contains("set long range")), log(s));
    }

    /**
     * Lextalionis: a Methuselah who gained a victory point since your last turn locks all their minions, which don't
     * unlock in their next unlock phase.
     */
    @Test
    void lextalionisLocksTheWinner() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Tamoszius", 3);
        int lauren = s.ready("Bob", "Lauren", 3);
        s.hand("Anna", "Lextalionis");
        s.turn("Anna", Phase.MINION);
        s.g.player(s.seat("Bob")).vpTurn = s.g.turnNumber;
        s.run("Anna: Tamoszius plays Lextalionis", "Anna: Bob", "Anna: Lextalionis: 1 vote for");
        assertTrue(s.c(lauren).locked(), log(s));
        assertTrue(Statics.has(s.g, "does_not_unlock", lauren), log(s));
    }

    /** Masquerade Enforcement: moving a vampire from uncontrolled to controlled burns 1 more pool. */
    @Test
    void masqueradeEnforcementTaxesInfluence() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Tamoszius", 3);
        s.card("Bob", "Masquerade Enforcement", Zone.IN_PLAY);
        int bleeder = s.uncontrolled("Anna", "Test Bleeder", 4);
        s.turn("Anna", Phase.INFLUENCE).run("Anna: move Test Bleeder to the ready region");
        assertEquals(Zone.READY, s.c(bleeder).zone(), log(s));
        assertEquals(29, s.pool("Anna"), log(s));
    }

    /** Reversal of Fortunes: the next turn is the predator's; prey and predator stay (ENGINE-CONV-006). */
    @Test
    void reversalOfFortunesTurnsToThePredator() {
        Scenario s = Scenario.table("Anna", "Bob", "Cora");
        s.ready("Anna", "Tamoszius", 3);
        s.hand("Anna", "Reversal of Fortunes");
        s.turn("Anna", Phase.MINION);
        s.g.turnLimit(6);
        s.run("Anna: Tamoszius plays Reversal of Fortunes", "Anna: Reversal of Fortunes: 1 vote for");
        assertTrue(s.g.reversed, log(s));
        assertEquals(s.seat("Bob"), s.g.prey(s.seat("Anna")), "prey is still to the left");
        assertTrue(s.g.log().contains("turn 5: Cora") && s.g.log().contains("turn 6: Bob"), log(s));
    }

    /** Political Flux: the next predator to oust their prey earns the amount chosen instead of 6. */
    @Test
    void politicalFluxChangesTheOustReward() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Tamoszius", 3);
        s.hand("Anna", "Political Flux");
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius plays Political Flux", "Anna: 11",
                "Anna: Political Flux: 1 vote for");
        s.burnPool("Bob", 30);
        assertTrue(s.ousted("Bob"), log(s));
        assertEquals(30 + 11, s.pool("Anna"), log(s));
    }

    /** Rumors of Gehenna: each chosen Methuselah gets two master phase actions instead of one. */
    @Test
    void rumorsOfGehennaGivesTwoMasterPhaseActions() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Tamoszius", 3);
        s.ready("Bob", "Lauren", 3);
        s.hand("Anna", "Rumors of Gehenna", "Powerbase: Chicago");
        s.hand("Bob", "Powerbase: Chicago"); // a master card, so the master phase asks
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius plays Rumors of Gehenna", "Anna: choose Bob",
                "Anna: done choosing", "Anna: Rumors of Gehenna: 1 vote for");
        s.turn("Bob", Phase.MASTER);
        s.pending();
        assertEquals(2, s.g.masterActionsLeft, log(s));
        s.turn("Anna", Phase.MASTER);
        s.pending();
        assertEquals(1, s.g.masterActionsLeft, "not chosen: " + log(s));
    }

    /** Cryptic Rider: after a successful referendum, the next one a vampire you control calls this turn passes automatically. */
    @Test
    void crypticRiderPassesTheNextReferendum() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Ayelech", 4);
        s.ready("Anna", "Tamoszius", 3);
        s.edge("Bob");
        s.hand("Anna", "Political Flux", "Reversal of Fortunes", "Cryptic Rider");
        s.turn("Anna", Phase.MINION).run("Anna: Ayelech plays Political Flux", "Anna: 8",
                "Anna: Ayelech: 2 votes for", "Anna: Cryptic Rider", "Anna: Tamoszius plays Reversal of Fortunes");
        assertTrue(s.g.log().contains("the referendum passes automatically"), log(s));
        assertTrue(s.g.reversed, log(s));
        assertEquals(s.seat("Bob"), s.g.edge, "no polling, so no Edge burned: " + log(s));
    }

    /** Torn Signpost [POT]: the vampire's strength is 3 this combat. */
    @Test
    void tornSignpostSetsTheStrength() {
        Scenario s = Scenario.table("Anna", "Bob");
        int tamoszius = s.ready("Anna", "Tamoszius", 5);
        s.ready("Bob", "Hector Sosa", 4);
        s.hand("Bob", "Torn Signpost");
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius bleeds Bob", "Bob: Hector Sosa blocks",
                "Bob: Torn Signpost [POT]");
        assertEquals(5 - 3, s.c(tamoszius).counters, log(s));
    }

    /** Wolf Companion: the opposing minion takes 1 damage at strike resolution, at close range only. */
    @Test
    void wolfCompanionBitesAtCloseRange() {
        Scenario s = Scenario.table("Anna", "Bob");
        int tamoszius = s.ready("Anna", "Tamoszius", 5);
        int kathy = s.ready("Bob", "Kathy Glens", 4);
        s.on("Bob", "Wolf Companion", kathy);
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius bleeds Bob", "Bob: Kathy Glens blocks");
        assertEquals(5 - 1 - 1, s.c(tamoszius).counters, "the hand strike and the wolf: " + log(s));
    }

    /** Minor Boon: another Methuselah's vampire going to torpor at the mend step stays ready, combat ends, and it can't bleed you. */
    @Test
    void minorBoonKeepsTheVampireOutOfTorpor() {
        Scenario s = Scenario.table("Anna", "Bob");
        int tamoszius = s.ready("Anna", "Tamoszius", 1);
        int hector = s.ready("Bob", "Hector Sosa", 4);
        s.on("Bob", "Flamethrower", hector); // aggravated damage, which the blood can't mend
        s.hand("Bob", "Minor Boon");
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius bleeds Bob", "Bob: Hector Sosa blocks", "Bob: Flamethrower",
                "Bob: play Minor Boon");
        assertEquals(Zone.READY, s.c(tamoszius).zone(), log(s));
        assertTrue(s.g.log().contains("Tamoszius is wounded, but doesn't go to torpor; combat ends"), log(s));
        assertFalse(s.g.log().contains("round 2"), log(s));
        assertTrue(Statics.cannotBleed(s.g, tamoszius, s.seat("Bob")), log(s));
    }

    /** Frenzy: an out-of-turn master by a Methuselah outside the combat; the round has a press to continue. */
    @Test
    void frenzyGivesTheRoundAPress() {
        Scenario s = Scenario.table("Anna", "Bob", "Carl");
        s.ready("Anna", "Tamoszius", 5);
        int kathy = s.ready("Bob", "Kathy Glens", 5);
        s.hand("Carl", "Frenzy");
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius bleeds Bob", "Bob: Kathy Glens blocks", "Carl: play Frenzy", "Carl: Kathy Glens");
        assertTrue(s.g.log().contains("the round has a press to continue combat"), log(s));
        assertTrue(s.g.log().contains("round 2"), log(s));
        assertTrue(s.g.player(s.seat("Carl")).outOfTurnPlayed, log(s));
        assertEquals(Zone.READY, s.c(kathy).zone(), log(s));
    }

    /** Drawing Out the Beast [ANI]: +1 strength for the opposing vampire, and 1 unpreventable damage in the press step. */
    @Test
    void drawingOutTheBeastHurtsInThePressStep() {
        Scenario s = Scenario.table("Anna", "Bob");
        int amavi = s.ready("Anna", "Amavi", 8);
        int kathy = s.ready("Bob", "Kathy Glens", 4);
        s.hand("Anna", "Drawing Out the Beast");
        s.turn("Anna", Phase.MINION).run("Anna: Amavi bleeds Bob", "Bob: Kathy Glens blocks",
                "Anna: play Drawing Out the Beast [ANI] with Amavi");
        assertEquals(8 - 2, s.c(amavi).counters, "Kathy strikes for 2: " + log(s));
        assertEquals(4 - 1 - 1, s.c(kathy).counters, "the hand strike and the press step: " + log(s));
    }

    /** Weather Control [THA]: both combatants take 1 environmental damage before range, 2 the next round. */
    @Test
    void weatherControlGrowsEachRound() {
        Scenario s = Scenario.table("Anna", "Bob");
        int ayelech = s.ready("Anna", "Ayelech", 7);
        int kathy = s.ready("Bob", "Kathy Glens", 6);
        s.hand("Anna", "Weather Control");
        s.card("Anna", "Mob Connections", Zone.IN_PLAY);
        s.turn("Anna", Phase.MINION).run("Anna: Ayelech bleeds Bob", "Bob: Kathy Glens blocks",
                "Anna: play Weather Control [THA] with Ayelech", "Anna: use Mob Connections", "Anna: Ayelech");
        assertTrue(s.g.log().contains("round 2"), log(s));
        assertEquals(7 - 1 - 1 - 2 - 1, s.c(ayelech).counters, log(s));
        assertEquals(6 - 1 - 1 - 2 - 1, s.c(kathy).counters, log(s));
    }

    /** Disarming Presence [pre]: a vampire is locked as it casts its votes, and its votes count (RTR 19941109). */
    @Test
    void disarmingPresenceLocksTheVoter() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Tamoszius", 3);
        int ayelech = s.ready("Bob", "Ayelech", 3);
        s.hand("Anna", "Kine Resources Contested", "Disarming Presence");
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius plays Kine Resources Contested", "Bob: no block",
                "Anna: 1 point to Bob", "Anna: 1 point to Bob", "Anna: 1 point to Bob", "Anna: 1 point to Anna",
                "Anna: play Disarming Presence [pre] with Tamoszius", "Bob: Ayelech: 2 votes against");
        assertTrue(s.c(ayelech).locked, log(s));
        assertTrue(s.g.log().stream().anyMatch(l -> l.contains("the referendum fails")), log(s));
    }

    /** Dawn Operation [FOR]: all damage on vampires in the resulting combat is aggravated, so neither can mend it. */
    @Test
    void dawnOperationAggravatesTheCombat() {
        Scenario s = Scenario.table("Anna", "Bob");
        int amavi = s.ready("Anna", "Amavi", 8);
        int kathy = s.ready("Bob", "Kathy Glens", 4);
        s.hand("Anna", "Dawn Operation");
        s.turn("Anna", Phase.MINION).run("Anna: Amavi bleeds Bob", "Anna: play Dawn Operation [FOR] with Amavi",
                "Bob: Kathy Glens blocks");
        assertEquals(Zone.TORPOR, s.c(kathy).zone(), log(s));
        assertEquals(Zone.TORPOR, s.c(amavi).zone(), log(s));
    }

    /** Soul Gem of Etrius works even when Drawing Out the Beast stopped its burned bearer using equipment (LSJ 20010729). */
    @Test
    void soulGemAfterDrawingOutTheBeast() {
        Scenario s = Scenario.table("Anna", "Bob");
        int amavi = s.ready("Anna", "Amavi", 8);
        s.on("Anna", "Flamethrower", amavi);
        int kathy = s.ready("Bob", "Kathy Glens", 0);
        int gem = s.on("Bob", "Soul Gem of Etrius", kathy);
        int lauren = s.card("Bob", "Lauren", Zone.CRYPT);
        s.hand("Anna", "Drawing Out the Beast");
        s.turn("Anna", Phase.MINION).run("Anna: Amavi bleeds Bob", "Bob: Kathy Glens blocks",
                "Anna: play Drawing Out the Beast [ani] with Amavi", "Anna: Flamethrower");
        assertEquals(Zone.ASH_HEAP, s.c(kathy).zone(), log(s));
        assertEquals(Zone.READY, s.c(lauren).zone(), log(s));
        assertEquals(lauren, s.c(gem).host(), log(s));
    }

    /** Psychic Veil [obf]: your vampires' later actions this turn are at +1 stealth. */
    @Test
    void psychicVeilHidesTheNextActions() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Apache Jones", 4);
        int tamoszius = s.ready("Anna", "Tamoszius", 4);
        s.ready("Bob", "Kathy Glens", 4);
        s.hand("Anna", "Psychic Veil");
        s.turn("Anna", Phase.MINION).run();
        until(s, "Anna: Psychic Veil [obf]");
        until(s, "Anna: Tamoszius bleeds Bob");
        s.pending();
        assertEquals(1, s.g.stealth(tamoszius), log(s));
    }

    /** Storm Sewers: locked as the action is announced, each round of the resulting combat is at close range. */
    @Test
    void stormSewersFixesCloseRange() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Tamoszius", 4);
        s.ready("Bob", "Kathy Glens", 4);
        int sewers = s.card("Anna", "Storm Sewers", Zone.IN_PLAY);
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius bleeds Bob", "Anna: use Storm Sewers", "Bob: Kathy Glens blocks");
        assertTrue(s.c(sewers).locked, log(s));
        assertTrue(s.g.log().contains("the round is at close range"), log(s));
    }

    /** Skin of Night [FOR]: aggravated damage is treated as normal this round, and 1 is prevented. */
    @Test
    void skinOfNightMendsAggravatedDamage() {
        Scenario s = Scenario.table("Anna", "Bob");
        int amavi = s.ready("Anna", "Amavi", 8);
        s.on("Anna", "Flamethrower", amavi);
        int gerald = s.ready("Bob", "Gerald Windham", 5);
        s.hand("Bob", "Skin of Night");
        s.turn("Anna", Phase.MINION).run("Anna: Amavi bleeds Bob", "Bob: Gerald Windham blocks", "Anna: Flamethrower",
                "Bob: play Skin of Night [FOR] with Gerald Windham");
        assertEquals(Zone.READY, s.c(gerald).zone(), log(s));
        assertEquals(5 - 1, s.c(gerald).counters, log(s));
    }

    /** Glaser Rounds: not on a gun's first use in the combat (RTR 19941109); from its second, +2 damage. */
    @Test
    void glaserRoundsOnTheSecondShot() {
        Scenario s = Scenario.table("Anna", "Bob");
        int tamoszius = s.ready("Anna", "Tamoszius", 5);
        s.on("Anna", ".44 Magnum", tamoszius);
        s.card("Anna", "Mob Connections", Zone.IN_PLAY);
        int gerald = s.ready("Bob", "Gerald Windham", 9);
        s.hand("Anna", "Glaser Rounds");
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius bleeds Bob", "Bob: Gerald Windham blocks",
                "Anna: .44 Magnum: 2R damage", "Anna: use Mob Connections", "Anna: Tamoszius", "Anna: .44 Magnum: 2R damage",
                "Anna: play Glaser Rounds");
        assertEquals(1, s.asked("Anna", "combat.after_strikes").stream().filter(q -> q.options().stream()
                .anyMatch(o -> o.label().contains("Glaser Rounds"))).count(), "offered on the second shot only: " + log(s));
        assertEquals(9 - 2 - 4, s.c(gerald).counters, log(s));
    }

    /** Ventrue Headquarters: lock during the polling step of any referendum for +3 votes. */
    @Test
    void ventrueHeadquartersVotes() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Tamoszius", 3);
        s.ready("Bob", "Lauren", 3);
        int hq = s.card("Bob", "Ventrue Headquarters", Zone.IN_PLAY);
        s.hand("Anna", "Kine Resources Contested");
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius plays Kine Resources Contested", "Bob: no block",
                "Anna: 1 point to Bob", "Anna: 1 point to Bob", "Anna: 1 point to Bob", "Anna: 1 point to Anna",
                "Anna: Kine Resources Contested: 1 vote for", "Bob: use Ventrue Headquarters",
                "Bob: Ventrue Headquarters: 3 votes against");
        assertTrue(s.c(hq).locked, log(s));
        assertTrue(s.g.log().contains("the referendum fails, 1 to 3"), log(s));
    }

    /** Rapid Healing [FOR]: a vampire in torpor leaves it with no blood paid (ANK 20181017), and gains 1 blood. */
    @Test
    void rapidHealingLeavesTorpor() {
        Scenario s = Scenario.table("Anna", "Bob");
        int gerald = s.torpor("Anna", "Gerald Windham", 0);
        s.hand("Anna", "Rapid Healing");
        s.turn("Anna", Phase.MINION).run();
        until(s, "Anna: Gerald Windham plays Rapid Healing [FOR]");
        s.run();
        assertEquals(Zone.READY, s.c(gerald).zone(), log(s));
        assertEquals(1, s.c(gerald).counters, log(s));
    }

    /** Movement of the Slow Body blocked: no combat, the blocking vampire may diablerise; declined, it stays in torpor. */
    @Test
    void movementOfTheSlowBodyBlockedWithoutCombat() {
        Scenario s = Scenario.table("Anna", "Bob");
        int amavi = s.torpor("Anna", "Amavi", 2);
        s.c(amavi).locked = true;
        int trevon = s.ready("Bob", "Trevon Parker", 3);
        s.on("Bob", "Sport Bike", trevon);
        s.on("Bob", "Sport Bike", trevon);
        s.hand("Anna", "Movement of the Slow Body");
        s.turn("Anna", Phase.MINION).run();
        until(s, "Anna: Amavi plays Movement of the Slow Body [pro]");
        until(s, "Bob: Trevon Parker blocks");
        until(s, "Bob: no diablerie");
        assertFalse(s.g.log().stream().anyMatch(l -> l.startsWith("combat")), log(s));
        assertEquals(Zone.TORPOR, s.c(amavi).zone(), log(s));
        assertTrue(s.c(amavi).locked, "the action failed: " + log(s));
    }

    /** Fast Reaction [AUS]: after your blocker's combat, another vampire of yours fights the acting minion, which can't strike in the first round. */
    @Test
    void fastReactionStartsANewCombat() {
        Scenario s = Scenario.table("Anna", "Bob");
        int tamoszius = s.ready("Anna", "Tamoszius", 5);
        s.ready("Bob", "Kathy Glens", 5);
        int lauren = s.ready("Bob", "Lauren", 4);
        s.hand("Bob", "Fast Reaction");
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius bleeds Bob", "Bob: Kathy Glens blocks",
                "Bob: play Fast Reaction [aus] with Lauren");
        assertTrue(s.g.log().contains("combat: Lauren and Tamoszius"), log(s));
        assertTrue(s.c(lauren).locked, log(s));
        assertEquals(5 - 1 - 1, s.c(tamoszius).counters, "Kathy's strike, then Lauren's: " + log(s));
        assertEquals(4, s.c(lauren).counters, "Tamoszius cannot strike in the first round: " + log(s));
    }

    /** Hidden Lurker [obf]: after your acting minion's combat, another vampire of yours fights the blocker. */
    @Test
    void hiddenLurkerAmbushesTheBlocker() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Tamoszius", 5);
        int apache = s.ready("Anna", "Apache Jones", 4);
        int kathy = s.ready("Bob", "Kathy Glens", 5);
        s.hand("Anna", "Hidden Lurker");
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius bleeds Bob", "Bob: Kathy Glens blocks",
                "Anna: play Hidden Lurker [obf] with Apache Jones");
        assertTrue(s.g.log().contains("combat: Apache Jones and Kathy Glens"), log(s));
        assertEquals(5 - 1 - 1, s.c(kathy).counters, log(s));
        assertEquals(4, s.c(apache).counters, "Kathy cannot strike in the first round: " + log(s));
    }

    /** Blood Bond: the vampire with it cannot block the vampire that put it there. */
    @Test
    void bloodBondStopsTheBlocks() {
        Scenario s = Scenario.table("Anna", "Bob");
        int tamoszius = s.ready("Anna", "Tamoszius", 5);
        int kathy = s.ready("Bob", "Kathy Glens", 5);
        int bond = s.on("Anna", "Blood Bond", kathy);
        s.c(bond).marked = tamoszius;
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius bleeds Bob");
        assertTrue(s.asked("Bob", "action.block").stream().noneMatch(q -> q.options().stream()
                .anyMatch(o -> o.label().contains("Kathy Glens blocks"))), log(s));
    }

    /** A weapon's maneuver is not usable when its strike can't be (G00024, LSJ 20021028): the blocker under Hidden Lurker. */
    @Test
    void hiddenLurkerStopsTheMagnumsManeuver() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Tamoszius", 5);
        s.ready("Anna", "Apache Jones", 4);
        int kathy = s.ready("Bob", "Kathy Glens", 5);
        s.on("Bob", ".44 Magnum", kathy);
        s.hand("Anna", "Hidden Lurker");
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius bleeds Bob", "Bob: Kathy Glens blocks",
                "Anna: play Hidden Lurker [obf] with Apache Jones");
        assertTrue(s.g.log().contains("combat: Apache Jones and Kathy Glens"), log(s));
        long offered = s.asked("Bob", "combat.maneuver").stream().filter(q -> q.options().stream()
                .anyMatch(o -> o.label().contains(".44 Magnum"))).count();
        assertEquals(1, offered, "only in the first combat: " + log(s));
    }

    /** A wake may be played after the block's combat to play a reaction then (G00115, LSJ 20091123): Eyes of Argus for Fast Reaction. */
    @Test
    void eyesOfArgusWakesForFastReaction() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Tamoszius", 5);
        s.ready("Bob", "Kathy Glens", 5);
        int john = s.ready("Bob", "Neighbor John", 3);
        s.c(john).locked = true;
        s.hand("Bob", "Eyes of Argus", "Fast Reaction");
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius bleeds Bob", "Bob: Kathy Glens blocks",
                "Bob: play Eyes of Argus [AUS] with Neighbor John", "Bob: play Fast Reaction [aus] with Neighbor John");
        assertTrue(s.g.log().contains("combat: Neighbor John and Tamoszius"), log(s));
    }

    /**
     * Malkavian Time Auction: the others bid from the player's left, clockwise, the player not bidding (LSJ 20030604);
     * the highest takes control, and the two highest both pay the player.
     */
    @Test
    void malkavianTimeAuctionTopTwoPay() {
        Scenario s = Scenario.table("Anna", "Bob", "Carl");
        s.ready("Anna", "Aleph", 2);
        int tamoszius = s.ready("Anna", "Tamoszius", 3);
        s.hand("Anna", "Malkavian Time Auction");
        s.turn("Anna", Phase.MASTER).run("Anna: play Malkavian Time Auction", "Anna: Tamoszius",
                "Bob: bid 2 pool", "Carl: bid 3 pool", "Bob: bid 5 pool");
        assertEquals(1, s.g.controller(tamoszius), log(s));
        assertEquals(38, s.pool("Anna"), log(s));
        assertEquals(25, s.pool("Bob"));
        assertEquals(27, s.pool("Carl"));
        assertTrue(s.asked("Anna", "auction.bid").isEmpty(), "the player doesn't bid");
    }

    /** Hostile Takeover: the controller may outbid the others and keeps the vampire, burning half the bid rounded up. */
    @Test
    void hostileTakeoverWonByTheController() {
        Scenario s = Scenario.table("Anna", "Bob", "Carl");
        s.ready("Anna", "Courtland Leighton", 2);
        int kathy = s.ready("Bob", "Kathy Glens", 3);
        s.hand("Anna", "Hostile Takeover");
        s.turn("Anna", Phase.MASTER).run("Anna: play Hostile Takeover", "Anna: Kathy Glens",
                "Anna: bid 4 pool", "Bob: bid 5 pool");
        assertEquals(1, s.g.controller(kathy), log(s));
        assertEquals(29, s.pool("Anna"), log(s));
        assertEquals(27, s.pool("Bob"));
        assertEquals(30, s.pool("Carl"));
    }

    /** Hostile Takeover won by another Methuselah: the bid goes to the controller, and the vampire changes hands. */
    @Test
    void hostileTakeoverWonByAnother() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Courtland Leighton", 2);
        int kathy = s.ready("Bob", "Kathy Glens", 3);
        s.hand("Anna", "Hostile Takeover");
        s.turn("Anna", Phase.MASTER).run("Anna: play Hostile Takeover", "Anna: Kathy Glens", "Anna: bid 4 pool");
        assertEquals(0, s.g.controller(kathy), log(s));
        assertEquals(Zone.READY, s.c(kathy).zone());
        assertEquals(25, s.pool("Anna"), log(s));
        assertEquals(34, s.pool("Bob"));
    }

    /** Temptation of Greater Power: up to 5 pool of the bid on credit, repaid 1 pool each discard phase; once a game. */
    @Test
    void temptationOfGreaterPowerOnCredit() {
        Scenario s = Scenario.table("Anna", "Bob").pool("Anna", 10);
        s.ready("Anna", "Anneke", 2);
        int kathy = s.ready("Bob", "Kathy Glens", 3);
        s.hand("Anna", "Temptation of Greater Power", "Temptation of Greater Power");
        s.turn("Anna", Phase.MASTER).run("Anna: play Temptation of Greater Power", "Anna: Kathy Glens", "Anna: bid 9 pool");
        assertEquals(0, s.g.controller(kathy), log(s));
        assertEquals(3, s.pool("Anna"), log(s)); // 10 - 3 for the card - 4, the other 5 on credit
        assertEquals(5, s.g.player(0).debt);
        assertFalse(s.labels().stream().anyMatch(l -> l.contains("play Temptation")), "once a game: " + s.labels());
        s.turn("Anna", Phase.DISCARD, 3).run();
        assertEquals(4, s.g.player(0).debt, log(s));
        assertEquals(2, s.pool("Anna"));
    }

    /** Equipment won at an auction goes on a minion of the new controller's choosing (LSJ 20030606). */
    @Test
    void auctionedEquipmentMovesToTheWinner() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Aleph", 2);
        int tamoszius = s.ready("Anna", "Tamoszius", 3);
        int kathy = s.ready("Bob", "Kathy Glens", 3);
        int magnum = s.on("Anna", ".44 Magnum", tamoszius);
        s.hand("Anna", "Malkavian Time Auction");
        s.turn("Anna", Phase.MASTER).run("Anna: play Malkavian Time Auction", "Anna: .44 Magnum", "Bob: bid 1 pool",
                "Bob: put .44 Magnum on Kathy Glens");
        assertEquals(kathy, s.c(magnum).host(), log(s));
        assertEquals(1, s.g.controller(magnum));
    }

    /** Game of Malkav: a number 1 more than another's is burned instead of gained. */
    @Test
    void gameOfMalkavUndercuts() {
        Scenario s = Scenario.table("Anna", "Bob", "Carl");
        s.ready("Anna", "Aleph", 2);
        s.hand("Anna", "Game of Malkav");
        s.turn("Anna", Phase.MASTER).run("Anna: play Game of Malkav", "Bob: 3", "Carl: 2", "Anna: 4");
        assertEquals(26, s.pool("Anna"), log(s));
        assertEquals(27, s.pool("Bob"));
        assertEquals(32, s.pool("Carl"));
    }

    /** Malkavian Prank: a right guess takes the pool from that Methuselah, a wrong one gives them pool from the bank. */
    @Test
    void malkavianPrankGuesses() {
        Scenario s = Scenario.table("Anna", "Bob", "Carl");
        s.ready("Anna", "Aleph", 2);
        s.hand("Anna", "Malkavian Prank");
        s.turn("Anna", Phase.MASTER).run("Anna: play Malkavian Prank", "Bob: 2", "Carl: 4",
                "Anna: guess 2 for Bob", "Anna: guess 1 for Carl");
        assertEquals(32, s.pool("Anna"), log(s));
        assertEquals(28, s.pool("Bob"));
        assertEquals(34, s.pool("Carl"));
    }

    /** Sabbat Threat: each threat counter costs its Methuselah 1 pool in their unlock phase; two at most. */
    @Test
    void sabbatThreatBurnsPool() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Anson", 3);
        s.hand("Anna", "Sabbat Threat", "Sabbat Threat", "Sabbat Threat");
        s.turn("Anna", Phase.MINION).run("Anna: Anson plays Sabbat Threat", "Anna: choose Bob", "Anna: done choosing",
                "Anna: Sabbat Threat: 1 vote for");
        s.turn("Bob", Phase.UNLOCK, 2).run();
        assertEquals(29, s.pool("Bob"), log(s));
        s.edge("Bob");
        s.turn("Bob", Phase.UNLOCK, 4).run("Bob: burn_edge");
        assertEquals(29, s.pool("Bob"), log(s));
        assertEquals(null, s.edge(), "the Edge burned for the counters: " + log(s));
        s.turn("Bob", Phase.UNLOCK, 6).run();
        assertEquals(29, s.pool("Bob"), "no counters left: " + log(s));
    }

    /**
     * Vampiric Disease: a hunt gains no blood, each unlock costs 1 blood, and it spreads to the other vampire in a combat
     * at close range before strikes.
     */
    @Test
    void vampiricDiseaseSpreads() {
        Scenario s = Scenario.table("Anna", "Bob");
        int tamoszius = s.ready("Anna", "Tamoszius", 3);
        int kathy = s.ready("Bob", "Kathy Glens", 3);
        s.hand("Anna", "Vampiric Disease", "Vampiric Disease");
        s.turn("Anna", Phase.MASTER).run("Anna: play Vampiric Disease", "Anna: Tamoszius");
        assertEquals(1, s.c(tamoszius).kinds.getOrDefault("disease", 0), log(s));
        s.turn("Anna", Phase.MINION, 3).run("Anna: Tamoszius bleeds Bob", "Bob: Kathy Glens blocks");
        assertEquals(1, s.c(kathy).kinds.getOrDefault("disease", 0), log(s));
        int blood = s.c(tamoszius).counters;
        s.turn("Anna", Phase.UNLOCK, 5).run();
        assertEquals(blood - 1, s.c(tamoszius).counters, "1 blood as it unlocks: " + log(s));
        s.turn("Anna", Phase.MINION, 5).run("Anna: Tamoszius hunts");
        assertEquals(blood - 1, s.c(tamoszius).counters, "no blood from hunting: " + log(s));
    }

    /** Nosferatu Putrescence: a Methuselah with no minion in the combat may play it on a Nosferatu in it. */
    @Test
    void nosferatuPutrescenceFromOutside() {
        Scenario s = Scenario.table("Anna", "Bob", "Cora");
        s.ready("Anna", "Tamoszius", 3);
        int agrippina = s.ready("Bob", "Agrippina", 3);
        s.hand("Cora", "Nosferatu Putrescence");
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius bleeds Bob", "Bob: Agrippina blocks",
                "Cora: play Nosferatu Putrescence", "Cora: Agrippina");
        assertTrue(s.c(agrippina).attached.stream().anyMatch(c -> s.g.name(c).equals("Nosferatu Putrescence")), log(s));
    }

    /** Brainwash: no transfers to or from the card in the prey's uncontrolled region. */
    @Test
    void brainwashForbidsTransfers() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Tamoszius", 3);
        s.uncontrolled("Bob", "Kathy Glens", 1);
        s.uncontrolled("Bob", "Lauren", 1);
        s.hand("Anna", "Brainwash", "Brainwash");
        s.turn("Anna", Phase.MASTER).run("Anna: play Brainwash", "Anna: card 1 of Bob's uncontrolled region");
        s.turn("Bob", Phase.INFLUENCE, 4).run();
        assertTrue(s.labels().stream().anyMatch(l -> l.contains("move 1 pool to Lauren")), s.labels().toString());
        assertFalse(s.labels().stream().anyMatch(l -> l.contains("Kathy Glens")), s.labels().toString());
    }

    /** First Tradition: each Methuselah burns 2 pool in their unlock phase, or skips the whole turn. */
    @Test
    void firstTraditionPayOrSkip() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Anson", 3);
        s.ready("Bob", "Kathy Glens", 3);
        s.hand("Anna", "First Tradition: The Masquerade");
        s.turn("Anna", Phase.MINION).run("Anna: Anson plays First Tradition: The Masquerade",
                "Anna: First Tradition: The Masquerade: 1 vote for");
        s.turn("Bob", Phase.UNLOCK, 2).run();
        s.run("Bob: skip_turn");
        assertTrue(s.g.log().contains("Bob skips the turn"), log(s));
        assertEquals(30, s.pool("Bob"));
        s.turn("Anna", Phase.UNLOCK, 3).run("Anna: burn_pool");
        assertEquals(28, s.pool("Anna"), log(s));
    }

    /** Dramatic Upheaval: the caller switches places with the chosen Methuselah. */
    @Test
    void dramaticUpheavalSwitchesPlaces() {
        Scenario s = Scenario.table("Anna", "Bob", "Cora");
        s.ready("Anna", "Tamoszius", 3);
        s.hand("Anna", "Dramatic Upheaval");
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius plays Dramatic Upheaval", "Anna: Cora",
                "Anna: Dramatic Upheaval: 1 vote for");
        assertEquals(s.seat("Cora"), s.g.prey(s.seat("Anna")), log(s));
        assertEquals(s.seat("Bob"), s.g.predator(s.seat("Anna")));
        assertEquals(s.seat("Bob"), s.g.prey(s.seat("Cora")));
    }

    /** Kindred Restructure: the caller chooses the new seating, one seat to the left at a time. */
    @Test
    void kindredRestructureReseats() {
        Scenario s = Scenario.table("Anna", "Bob", "Cora", "Dora");
        s.ready("Anna", "Anson", 3);
        s.hand("Anna", "Kindred Restructure");
        s.turn("Anna", Phase.MINION).run("Anna: Anson plays Kindred Restructure", "Anna: Dora", "Anna: Bob",
                "Anna: Kindred Restructure: 1 vote for");
        assertEquals(s.seat("Dora"), s.g.prey(s.seat("Anna")), log(s));
        assertEquals(s.seat("Bob"), s.g.prey(s.seat("Dora")));
        assertEquals(s.seat("Cora"), s.g.prey(s.seat("Bob")));
        assertEquals(s.seat("Anna"), s.g.prey(s.seat("Cora")));
    }

    /** Kindred Society Games: in its controller's unlock phase, 1 blood to unlock, or the card moves to a younger locked vampire. */
    @Test
    void kindredSocietyGamesMovesOn() {
        Scenario s = Scenario.table("Anna", "Bob");
        int tamoszius = s.ready("Anna", "Tamoszius", 3);
        int lauren = s.ready("Bob", "Lauren", 2);
        s.hand("Anna", "Kindred Society Games", "Kindred Society Games");
        s.turn("Anna", Phase.MASTER).run("Anna: play Kindred Society Games", "Anna: Tamoszius");
        s.c(tamoszius).locked = true;
        s.c(lauren).locked = true;
        s.turn("Anna", Phase.UNLOCK, 3).run("Anna: put_on", "Anna: Lauren");
        int games = s.c(lauren).attached.stream().filter(c -> s.g.name(c).equals("Kindred Society Games")).findFirst().orElse(-1);
        assertTrue(games >= 0, "moved to Lauren: " + log(s));
        assertTrue(s.c(lauren).locked, "Lauren doesn't unlock as normal");
        s.turn("Bob", Phase.UNLOCK, 4).run("Bob: burn_blood");
        assertFalse(s.c(lauren).locked, log(s));
        assertEquals(1, s.c(lauren).counters);
        s.c(lauren).locked = true;
        s.turn("Bob", Phase.UNLOCK, 6).run("Bob: put_on");
        assertEquals(Zone.ASH_HEAP, s.c(games).zone(), "no younger locked vampire: burned: " + log(s));
    }

    /** Masquerade Endangered: the hunt's blood is burned again, and the vampire doesn't unlock in its next unlock phase. */
    @Test
    void masqueradeEndangeredSpoilsTheHunt() {
        Scenario s = Scenario.table("Anna", "Bob");
        int tamoszius = s.ready("Anna", "Tamoszius", 1);
        s.ready("Anna", "Lauren", 4); // so the minion phase waits after the hunt
        s.hand("Bob", "Masquerade Endangered");
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius hunts", "Bob: play Masquerade Endangered", "Bob: Tamoszius");
        assertEquals(1, s.c(tamoszius).counters, log(s));
        int card = s.c(tamoszius).attached.getFirst();
        s.turn("Anna", Phase.UNLOCK, 3).run();
        assertTrue(s.c(tamoszius).locked, log(s));
        assertEquals(Zone.ASH_HEAP, s.c(card).zone(), log(s));
    }

    /** Praxis Solomon: the caller chooses which copy of each contested card yields. */
    @Test
    void praxisSolomonEndsAContest() {
        Scenario s = Scenario.table("Anna", "Bob", "Cora");
        s.ready("Anna", "Tamoszius", 3);
        int bobs = s.card("Bob", "Ventrue Headquarters", Zone.CONTESTED);
        int coras = s.card("Cora", "Ventrue Headquarters", Zone.CONTESTED);
        s.hand("Anna", "Praxis Solomon");
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius plays Praxis Solomon", "Anna: Bob's Ventrue Headquarters",
                "Anna: Praxis Solomon: 1 vote for");
        assertEquals(Zone.ASH_HEAP, s.c(bobs).zone(), log(s));
        assertEquals(Zone.CONTESTED, s.c(coras).zone());
    }

    /** Passes every question until {@code step}'s Methuselah is asked one that offers it, then answers it. */
    static void until(Scenario s, String step) {
        String who = step.substring(0, step.indexOf(':'));
        String text = step.substring(step.indexOf(':') + 1).trim();
        for (int guard = 0; guard < 200; guard++) {
            Question q = s.pending();
            assertTrue(q != null, "the game stopped before " + step + ": " + log(s));
            if (q.seat() == s.seat(who) && q.options().stream().anyMatch(o -> o.label().contains(text))) {
                s.answer(step);
                return;
            }
            Question.Option pass = q.options().stream().filter(Question.Option::pass).findFirst().orElseThrow(
                    () -> new AssertionError("no pass before " + step + ": " + q));
            s.g.answer(pass.id());
        }
        throw new AssertionError("never offered: " + step);
    }

    // ---- batch 15: combat --------------------------------------------------------------------------------------------

    /** Trap: 3 counters, a press to continue each round for one of them, reset by each card played; burned as combat ends. */
    @Test
    void trapKeepsTheCombatGoing() {
        Scenario s = Scenario.table("Anna", "Bob");
        int tamoszius = s.ready("Anna", "Tamoszius", 5);
        int hector = s.ready("Bob", "Hector Sosa", 4);
        int trap = s.card("Anna", "Trap", Zone.HAND);
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius bleeds Bob", "Bob: Hector Sosa blocks", "Anna: play Trap");
        assertTrue(s.g.log().contains("round 4"), log(s));
        assertFalse(s.g.log().contains("round 5"), log(s));
        assertEquals(5 - 4, s.c(tamoszius).counters, "a hand strike each of four rounds: " + log(s));
        assertEquals(Zone.ASH_HEAP, s.c(trap).zone(), log(s));
        assertEquals(Zone.READY, s.c(hector).zone(), log(s));
    }

    /** Zip Gun: put on the minion before range, a 1R strike from play (not from hand), and 1 damage to its bearer once a combat. */
    @Test
    void zipGunKicksItsBearer() {
        Scenario s = Scenario.table("Anna", "Bob");
        int tamoszius = s.ready("Anna", "Tamoszius", 5);
        int hector = s.ready("Bob", "Hector Sosa", 4);
        int gun = s.card("Bob", "Zip Gun", Zone.HAND);
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius bleeds Bob", "Bob: Hector Sosa blocks", "Bob: play Zip Gun",
                "Bob: Zip Gun: 1R damage");
        assertEquals(5 - 1, s.c(tamoszius).counters, log(s));
        assertEquals(4 - 2, s.c(hector).counters, "the kick and the hand strike: " + log(s));
        assertEquals(Zone.ON_CARD, s.c(gun).zone(), "kept as equipment: " + log(s));
    }

    /** Dragon's Breath Rounds: the gun's strike gets +2 aggravated, and the gun is burned after the strike. */
    @Test
    void dragonsBreathRoundsBurnTheGun() {
        Scenario s = Scenario.table("Anna", "Bob");
        int tamoszius = s.ready("Anna", "Tamoszius", 5);
        int hector = s.ready("Bob", "Hector Sosa", 4);
        int magnum = s.on("Bob", ".44 Magnum", hector);
        s.hand("Bob", "Dragon's Breath Rounds");
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius bleeds Bob", "Bob: Hector Sosa blocks",
                "Bob: .44 Magnum: 2R damage", "Bob: play Dragon's Breath Rounds");
        assertEquals(Zone.ASH_HEAP, s.c(magnum).zone(), log(s));
        assertEquals(Zone.TORPOR, s.c(tamoszius).zone(), "2 aggravated damage can't be mended: " + log(s));
    }

    /** Zip Gun takes no ammo. */
    @Test
    void noAmmoOnAZipGun() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Tamoszius", 5);
        int hector = s.ready("Bob", "Hector Sosa", 4);
        s.on("Bob", "Zip Gun", hector);
        s.hand("Bob", "Manstopper Rounds");
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius bleeds Bob", "Bob: Hector Sosa blocks", "Bob: Zip Gun: 1R damage");
        assertFalse(s.g.log().stream().anyMatch(l -> l.contains("Manstopper")), log(s));
    }

    /** Wooden Stake: more than 1 damage from it in a combat sends the vampire to torpor, the Stake on it, no unlock there. */
    @Test
    void woodenStakeStakes() {
        Scenario s = Scenario.table("Anna", "Bob");
        int tamoszius = s.ready("Anna", "Tamoszius", 5);
        int bianca = s.ready("Bob", "Bianca", 4);
        int stake = s.on("Bob", "Wooden Stake", bianca);
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius bleeds Bob", "Bob: Bianca blocks", "Bob: Wooden Stake: strength damage");
        assertEquals(Zone.TORPOR, s.c(tamoszius).zone(), log(s));
        assertEquals(tamoszius, s.c(stake).host(), log(s));
        assertTrue(Statics.has(s.g, "does_not_unlock", tamoszius), log(s));
    }

    /** Flesh of Marble [PRO]: after the first damage of the round, the rest is prevented. */
    @Test
    void fleshOfMarbleTakesOnlyOne() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Bianca", 5);
        int camille = s.ready("Bob", "Camille Devereux, The Raven", 5);
        s.hand("Bob", "Flesh of Marble");
        s.turn("Anna", Phase.MINION).run("Anna: Bianca bleeds Bob", "Bob: Camille Devereux, The Raven blocks",
                "Bob: play Flesh of Marble [PRO]");
        assertEquals(5 - 1, s.c(camille).counters, "Bianca's 2 damage, 1 prevented: " + log(s));
    }

    /** Mighty Grapple [POT]: a hand strike at +1 damage. */
    @Test
    void mightyGrappleHitsHarder() {
        Scenario s = Scenario.table("Anna", "Bob");
        int tamoszius = s.ready("Anna", "Tamoszius", 5);
        s.ready("Bob", "Hector Sosa", 4);
        s.hand("Bob", "Mighty Grapple");
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius bleeds Bob", "Bob: Hector Sosa blocks",
                "Bob: strike with Mighty Grapple", "Bob: hand_strike");
        assertEquals(5 - 2, s.c(tamoszius).counters, log(s));
    }

    /** Patagia: put on the acting Nosferatu, an optional maneuver each combat. */
    @Test
    void patagiaGoesOnTheNosferatu() {
        Scenario s = Scenario.table("Anna", "Bob");
        int agrippina = s.ready("Anna", "Agrippina", 4);
        int patagia = s.card("Anna", "Patagia: Flaps Allowing Limited Flight", Zone.HAND);
        s.turn("Anna", Phase.MINION).run("Anna: Agrippina plays Patagia");
        assertEquals(agrippina, s.c(patagia).host(), log(s));
        assertEquals(4 - 1, s.c(agrippina).counters, log(s));
    }

    /** Infernal Pursuit [CEL]: each replacement this combat, its own included, brings an additional card. */
    @Test
    void infernalPursuitDrawsMore() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Tamoszius", 5);
        s.ready("Bob", "Felicia Mostrom", 5);
        s.hand("Bob", "Infernal Pursuit");
        s.library("Bob", "Open Grate", "Open Grate", "Open Grate");
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius bleeds Bob", "Bob: Felicia Mostrom blocks",
                "Bob: play Infernal Pursuit [CEL]");
        assertEquals(2, s.g.player(s.seat("Bob")).zone(Zone.HAND).size(), "its replacement and the additional card: " + log(s));
        assertTrue(Statics.of(s.g, "draw_extra_on_replace").isEmpty(), "only for the remainder of the combat: " + log(s));
    }

    /** Psyche! [CEL]: as combat would end, a new combat with the opposing minion is queued. */
    @Test
    void psycheQueuesACombat() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Tamoszius", 5);
        s.ready("Bob", "Felicia Mostrom", 5);
        s.hand("Bob", "Psyche!");
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius bleeds Bob", "Bob: Felicia Mostrom blocks",
                "Bob: pass", "Bob: play Psyche! [CEL]");
        assertTrue(s.g.log().contains("the queued combat begins"), log(s));
        assertEquals(2, s.g.log().stream().filter(l -> l.equals("combat: Tamoszius and Felicia Mostrom")).count(), log(s));
    }

    /** Majesty [PRE] then Psyche! [CEL]: the vampire is unlocked by Majesty even though a new combat begins (RTR 20020501). */
    @Test
    void majestyUnlocksBeforeAQueuedCombat() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Tamoszius", 5);
        int anson = s.ready("Bob", "Anson", 8);
        s.hand("Bob", "Majesty", "Psyche!");
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius bleeds Bob", "Bob: Anson blocks", "Bob: strike with Majesty [PRE]",
                "Bob: play Psyche! [CEL]");
        assertTrue(s.g.log().contains("the queued combat begins"), log(s));
        assertEquals(Zone.READY, s.c(anson).zone(), log(s));
        assertFalse(s.c(anson).locked, log(s));
    }

    // ---- the rulings that waited for Psyche!: a queued combat is a new combat --------------------------------------

    /**
     * Passes every question and tells whether the Methuselah was offered an option containing {@code text} once the log
     * has a line containing {@code from} and before a later line containing {@code to} (null: to the end).
     */
    static boolean offeredBetween(Scenario s, String who, String text, String from, String to) {
        for (int guard = 0; guard < 400; guard++) {
            Question q = s.pending();
            if (q == null) {
                return false;
            }
            List<String> log = s.g.log();
            int i = -1;
            for (int k = 0; k < log.size(); k++) {
                if (log.get(k).contains(from)) {
                    i = k;
                    break;
                }
            }
            boolean inside = i >= 0 && (to == null || log.subList(i + 1, log.size()).stream().noneMatch(l -> l.contains(to)));
            if (i >= 0 && !inside) {
                return false;
            }
            if (inside && q.seat() == s.seat(who) && q.options().stream().anyMatch(o -> o.label().contains(text))) {
                return true;
            }
            Question.Option pass = q.options().stream().filter(Question.Option::pass).findFirst().orElse(null);
            if (pass == null) {
                return false; // a mandatory question: the turn player's phase question at the end
            }
            s.g.answer(pass.id());
        }
        return false;
    }

    /** Precognition [AUS]: its prevention is for the block's combat, not a combat queued after it (LSJ 20010819-2). */
    @Test
    void precognitionNotInAQueuedCombat() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Lucretia, Cess Queen", 6);
        s.ready("Bob", "Anneke", 6);
        s.hand("Bob", "Precognition", "Psyche!");
        s.turn("Anna", Phase.MINION).run();
        until(s, "Anna: Lucretia, Cess Queen bleeds Bob");
        until(s, "Bob: Anneke blocks");
        until(s, "Bob: Precognition [AUS]");
        until(s, "Bob: Psyche! [CEL]");
        assertFalse(offeredBetween(s, "Bob", "prevent 1", "the queued combat begins", null), log(s));
        assertTrue(s.g.log().contains("the queued combat begins"), log(s));
    }

    /** Beast Meld: the prevention is for the block's combat only (LSJ 20010813). */
    @Test
    void beastMeldNotInAQueuedCombat() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Angus the Unruled", 6);
        s.ready("Bob", "Anneke", 6);
        s.hand("Anna", "Beast Meld");
        s.hand("Bob", "Precognition", "Psyche!");
        s.turn("Anna", Phase.MINION).run();
        until(s, "Anna: Angus the Unruled bleeds Bob");
        until(s, "Bob: Anneke blocks");
        until(s, "Anna: Beast Meld [ani][pro]");
        until(s, "Bob: Precognition [aus]");
        until(s, "Bob: Psyche! [CEL]");
        assertFalse(offeredBetween(s, "Anna", "prevent 1", "the queued combat begins", null), log(s));
        assertTrue(s.g.log().contains("the queued combat begins"), log(s));
    }

    /** Form of Mist [PRO]: a combat queued after it loses the continuation of the action (G00071, RTR 20020501). */
    @Test
    void formOfMistLostToAQueuedCombat() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Angus the Unruled", 6);
        s.ready("Bob", "Anneke", 6);
        s.hand("Anna", "Form of Mist");
        s.hand("Bob", "Psyche!");
        int pool = s.pool("Bob");
        s.turn("Anna", Phase.MINION).run();
        until(s, "Anna: Angus the Unruled bleeds Bob");
        until(s, "Bob: Anneke blocks");
        until(s, "Anna: Form of Mist [PRO]");
        until(s, "Bob: Psyche! [CEL]");
        offeredBetween(s, "Anna", "never", "never", null);
        assertTrue(s.g.log().contains("the effects waiting for the end of combat are lost"), log(s));
        assertEquals(pool, s.pool("Bob"), "the bleed doesn't go on: " + log(s));
    }

    /** Form of the Bat: its equipment restriction holds in the block's combat only (LSJ 20010813). */
    @Test
    void formOfTheBatNotInAQueuedCombat() {
        Scenario s = Scenario.table("Anna", "Bob");
        int angus = s.ready("Anna", "Angus the Unruled", 6);
        s.on("Anna", ".44 Magnum", angus);
        s.ready("Bob", "Anneke", 6);
        s.hand("Anna", "Form of the Bat");
        s.hand("Bob", "Psyche!", "Precognition");
        s.turn("Anna", Phase.MINION).run();
        until(s, "Anna: Angus the Unruled bleeds Bob");
        until(s, "Bob: Anneke blocks");
        until(s, "Anna: Form of the Bat [pro]");
        until(s, "Bob: Precognition [aus]");
        until(s, "Bob: Psyche! [CEL]");
        assertTrue(offeredBetween(s, "Anna", ".44 Magnum", "the queued combat begins", null), log(s));
    }

    /** One With the Land [PRO]: no strikes in the first round of the block's combat only (LSJ 20010813). */
    @Test
    void oneWithTheLandNotInAQueuedCombat() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Anneke", 6);
        int marialena = s.ready("Bob", "Marialena", 4);
        s.c(marialena).locked = true;
        s.hand("Anna", "Psyche!");
        s.hand("Bob", "One With the Land");
        s.turn("Anna", Phase.MINION).run();
        until(s, "Anna: Anneke bleeds Bob");
        until(s, "Bob: One With the Land [PRO]");
        until(s, "Anna: Psyche! [CEL]");
        offeredBetween(s, "Anna", "never", "never", null);
        List<String> log = s.g.log();
        int queued = log.indexOf("the queued combat begins");
        assertTrue(queued >= 0, log(s));
        assertTrue(log.subList(queued, log.size()).stream().anyMatch(l -> l.startsWith("Anneke strikes")), log(s));
        assertTrue(log.subList(0, queued).stream().noneMatch(l -> l.startsWith("Anneke strikes")), log(s));
    }

    /** Sniper Rifle: sets the range of its bearer's block's combat, not of a combat queued after it (LSJ 20010814). */
    @Test
    void sniperRifleNotInAQueuedCombat() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Tamoszius", 6);
        int anneke = s.ready("Bob", "Anneke", 6);
        s.on("Bob", "Sniper Rifle", anneke);
        s.hand("Bob", "Psyche!");
        s.turn("Anna", Phase.MINION).run();
        until(s, "Anna: Tamoszius bleeds Bob");
        until(s, "Bob: Anneke blocks");
        until(s, "Bob: set long range");
        until(s, "Bob: Sniper Rifle: 2R damage");
        until(s, "Bob: Psyche! [CEL]");
        assertFalse(offeredBetween(s, "Bob", "set long range", "the queued combat begins", null), log(s));
        assertTrue(s.g.log().contains("the round is at long range"), "the rifle set the block's combat's range: " + log(s));
        assertTrue(s.g.log().contains("the queued combat begins"), log(s));
    }

    /** Telepathic Tracking [AUS] can't follow a Psyche! (ANK 20191219). */
    @Test
    void telepathicTrackingNotAfterPsyche() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Tamoszius", 6);
        s.ready("Bob", "Anneke", 6);
        s.hand("Bob", "Psyche!", "Telepathic Tracking");
        s.turn("Anna", Phase.MINION).run();
        until(s, "Anna: Tamoszius bleeds Bob");
        until(s, "Bob: Anneke blocks");
        until(s, "Bob: Psyche! [CEL]");
        assertFalse(offeredBetween(s, "Bob", "Telepathic Tracking", "a combat is queued", "combat ends"), log(s));
        assertTrue(s.g.log().contains("a combat is queued"), log(s));
    }

    /**
     * Undead Persistence [for]: the vampire goes to torpor after the combat; a combat queued after it would end at once
     * with the vampire not ready (LSJ 20030214), so it doesn't begin.
     */
    @Test
    void undeadPersistenceAndAQueuedCombat() {
        Scenario s = Scenario.table("Anna", "Bob");
        int angus = s.ready("Anna", "Angus the Unruled", 1);
        s.ready("Bob", "Bianca", 6);
        s.hand("Anna", "Undead Persistence");
        s.hand("Bob", "Psyche!");
        s.turn("Anna", Phase.MINION).run();
        until(s, "Anna: Angus the Unruled bleeds Bob");
        until(s, "Bob: Bianca blocks");
        until(s, "Anna: Undead Persistence [for]");
        until(s, "Bob: Psyche! [CEL]");
        offeredBetween(s, "Anna", "never", "never", null);
        assertEquals(Zone.TORPOR, s.c(angus).zone(), log(s));
        assertFalse(s.g.log().contains("the queued combat begins"), log(s));
    }

    /** Ghoul Retainer: 1 damage at the initial strike resolution, at close range only (ANK 20210929). */
    @Test
    void ghoulRetainerHitsAtCloseRange() {
        Scenario s = Scenario.table("Anna", "Bob");
        int tamoszius = s.ready("Anna", "Tamoszius", 5);
        int kathy = s.ready("Bob", "Kathy Glens", 4);
        s.c(s.on("Bob", "Ghoul Retainer", kathy)).counters = 2;
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius bleeds Bob", "Bob: Kathy Glens blocks");
        assertEquals(5 - 1 - 1, s.c(tamoszius).counters, "the hand strike and the ghoul: " + log(s));
    }

    /** Body of Sun [PRO]: 3 aggravated damage at close range, the same on every retainer of both combatants, none on the striker. */
    @Test
    void bodyOfSunBurnsTheRetainers() {
        Scenario s = Scenario.table("Anna", "Bob");
        int camille = s.ready("Anna", "Camille Devereux, The Raven", 5);
        int kathy = s.ready("Bob", "Kathy Glens", 4);
        int hers = s.on("Bob", "Homunculus", kathy);
        s.c(hers).counters = 1;
        int mine = s.on("Anna", "Homunculus", camille);
        s.c(mine).counters = 1;
        s.hand("Anna", "Body of Sun");
        s.turn("Anna", Phase.MINION).run("Anna: Camille Devereux, The Raven bleeds Bob", "Bob: Kathy Glens blocks",
                "Anna: strike with Body of Sun [PRO]");
        assertEquals(Zone.ASH_HEAP, s.c(hers).zone(), log(s));
        assertEquals(Zone.ASH_HEAP, s.c(mine).zone(), "the striker's own retainers too: " + log(s));
        assertEquals(Zone.TORPOR, s.c(kathy).zone(), log(s));
        assertEquals(Zone.READY, s.c(camille).zone(), "[PRO]: the striker takes none: " + log(s));
    }

    /** Ghoul Escort: the blocked vampire burns it and unlocks instead of entering combat; the blocker still locks. */
    @Test
    void ghoulEscortAvoidsTheCombat() {
        Scenario s = Scenario.table("Anna", "Bob");
        int tamoszius = s.ready("Anna", "Tamoszius", 5);
        int escort = s.on("Anna", "Ghoul Escort", tamoszius);
        s.c(escort).counters = 4;
        int kathy = s.ready("Bob", "Kathy Glens", 4);
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius bleeds Bob", "Bob: Kathy Glens blocks", "Anna: yes");
        assertEquals(Zone.ASH_HEAP, s.c(escort).zone(), log(s));
        assertFalse(s.c(tamoszius).locked, log(s));
        assertTrue(s.c(kathy).locked, log(s));
        assertFalse(s.g.log().contains("combat: Tamoszius and Kathy Glens"), log(s));
    }

    /** Ghoul Escort can't be used when its vampire is blocked leaving torpor: there is no combat (ANK 20181122-1). */
    @Test
    void ghoulEscortNotLeavingTorpor() {
        Scenario s = Scenario.table("Anna", "Bob");
        int tamoszius = s.torpor("Anna", "Tamoszius", 3);
        int escort = s.on("Anna", "Ghoul Escort", tamoszius);
        s.c(escort).counters = 4;
        s.ready("Bob", "Felicia Mostrom", 5);
        s.hand("Bob", "Spirit's Touch");
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius leaves torpor", "Bob: Felicia Mostrom blocks",
                "Bob: play Spirit's Touch [aus]");
        assertTrue(s.g.log().contains("Tamoszius stays in torpor"), log(s));
        assertFalse(s.g.log().stream().anyMatch(l -> l.contains("optional effect")), log(s));
        assertEquals(Zone.ON_CARD, s.c(escort).zone(), log(s));
    }

    /** Charnas the Imp: put on another Methuselah's minion as a +1 stealth (D) action, 1 damage to it in its unlock phase. */
    @Test
    void charnasHurtsItsEmployer() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Ayelech", 5);
        int kathy = s.ready("Bob", "Kathy Glens", 4);
        int charnas = s.card("Anna", "Charnas the Imp", Zone.HAND);
        s.turn("Anna", Phase.MINION).run("Anna: Ayelech plays Charnas the Imp \"another's\"", "Anna: Bob", "Anna: Kathy Glens");
        assertEquals(kathy, s.c(charnas).host(), log(s));
        assertEquals(1, s.c(charnas).counters, log(s));
        assertEquals(Zone.ON_CARD, s.c(charnas).zone(), log(s));
        s.turn("Bob", Phase.UNLOCK).run();
        assertEquals(4 - 1, s.c(kathy).counters, "1 damage, mended with 1 blood: " + log(s));
    }

    /** Charnas the Imp: when its employer is burned, its controller may put it on another minion. */
    @Test
    void charnasMovesOnWhenTheEmployerBurns() {
        Scenario s = Scenario.table("Anna", "Bob");
        int ayelech = s.ready("Anna", "Ayelech", 5);
        int other = s.ready("Anna", "Tamoszius", 5);
        int charnas = s.on("Anna", "Charnas the Imp", ayelech);
        s.c(charnas).counters = 1;
        s.g.burn(ayelech);
        s.turn("Anna", Phase.MINION).run("Anna: put_on", "Anna: Tamoszius");
        assertEquals(other, s.c(charnas).host(), log(s));
    }

    /** The Spawning Pool: blood stored in the unlock phase, then unpreventable damage in the second round of a block of a bleed. */
    @Test
    void spawningPoolBitesInTheSecondRound() {
        Scenario s = Scenario.table("Anna", "Bob");
        int tamoszius = s.ready("Anna", "Tamoszius", 6);
        int agrippina = s.ready("Bob", "Agrippina", 6);
        int pool = s.card("Bob", "Spawning Pool, The", Zone.IN_PLAY);
        s.c(pool).counters = 2;
        s.hand("Anna", "Resist Earth's Grasp");
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius bleeds Bob", "Bob: Agrippina blocks",
                "Anna: pass", "Anna: pass", "Anna: play Resist Earth's Grasp [cel] with Tamoszius", "Anna: press", "Bob: lock");
        assertTrue(s.g.log().contains("Tamoszius takes 2 unpreventable damage"), log(s));
        assertTrue(s.c(pool).locked, log(s));
    }

    /** Vast Wealth: an equip action with the first equipment found in the library, its cost paid; then the library is shuffled. */
    @Test
    void vastWealthEquipsTheFirstEquipment() {
        Scenario s = Scenario.table("Anna", "Bob");
        int tamoszius = s.ready("Anna", "Tamoszius", 5);
        int wealth = s.on("Anna", "Vast Wealth", tamoszius);
        s.library("Anna", "Deflection", "Flamethrower", "Kevlar Vest");
        int pool = s.g.player(s.seat("Anna")).pool;
        s.turn("Anna", Phase.MINION).run("Anna: useact:" + wealth + ":0:" + tamoszius);
        assertTrue(s.g.card(tamoszius).attached.stream().anyMatch(c -> s.g.name(c).equals("Flamethrower")), log(s));
        assertFalse(s.g.card(tamoszius).attached.stream().anyMatch(c -> s.g.name(c).equals("Kevlar Vest")), "only the first: " + log(s));
        assertTrue(s.g.player(s.seat("Anna")).pool < pool, "its cost paid: " + log(s));
    }

    /** Brujah Frenzy: an unblocked Brujah's action fails, and it enters combat with a ready unlocked minion of another Methuselah, locked. */
    @Test
    void brujahFrenzySendsTheBrujahIntoCombat() {
        Scenario s = Scenario.table("Anna", "Bob");
        int tamoszius = s.ready("Anna", "Tamoszius", 5);
        s.ready("Bob", "Bianca", 4);
        s.hand("Anna", "Brujah Frenzy");
        int pool = s.g.player(s.seat("Anna")).pool;
        s.turn("Bob", Phase.MINION).run("Bob: Bianca bleeds Anna", "Anna: no block", "Anna: play Brujah Frenzy", "Anna: Tamoszius");
        assertTrue(s.g.log().contains("combat: Bianca and Tamoszius"), log(s));
        assertEquals(pool, s.g.player(s.seat("Anna")).pool, "the bleed is unsuccessful: " + log(s));
        assertTrue(s.c(tamoszius).locked || s.c(tamoszius).zone() != Zone.READY, log(s));
    }

    /** Business Pressure [PRE]: each Methuselah may burn pool for votes, +2 each, its player +3 (RTR 19960530). */
    @Test
    void businessPressureSellsVotes() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Anneke", 6);
        s.hand("Anna", "Business Pressure", "Kine Resources Contested");
        int anna = s.g.player(s.seat("Anna")).pool;
        int bob = s.g.player(s.seat("Bob")).pool;
        s.turn("Anna", Phase.MINION).run("Anna: Anneke plays Kine Resources Contested", "Anna: Bob", "Anna: Bob",
                "Anna: Bob", "Anna: Anna", "Anna: play Business Pressure [PRE]", "Anna: burn 2 pool for 6 votes",
                "Bob: burn 1 pool for 2 votes", "Anna: Business Pressure: 6 votes for", "Bob: Business Pressure: 2 votes against");
        assertTrue(s.g.log().contains("Anna gets 6 votes (Business Pressure)"), log(s));
        assertTrue(s.g.log().contains("Bob gets 2 votes (Business Pressure)"), log(s));
        assertTrue(s.g.log().stream().anyMatch(l -> l.startsWith("the referendum passes")), log(s));
        assertTrue(s.g.log().contains("Anna burns 2 pool (Business Pressure), " + (anna - 2) + " left"), log(s));
    }

    /** Major Boon: you burn the pool for another Methuselah's bleed; later, bled yourself, you burn it to have them pay instead. */
    @Test
    void majorBoonTakesTheBleedAndCallsItIn() {
        Scenario s = Scenario.table("Anna", "Bob", "Carl");
        s.ready("Bob", "Bianca", 4);
        s.ready("Carl", "Kathy Glens", 4);
        s.hand("Anna", "Major Boon");
        int anna = s.g.player(s.seat("Anna")).pool;
        int carl = s.g.player(s.seat("Carl")).pool;
        s.turn("Bob", Phase.MINION).run("Bob: Bianca bleeds Carl", "Carl: no block", "Anna: play Major Boon");
        assertEquals(anna - 1, s.g.player(s.seat("Anna")).pool, log(s));
        assertEquals(carl, s.g.player(s.seat("Carl")).pool, log(s));
        assertEquals(s.seat("Bob"), s.g.edge, "the bleed is still successful: " + log(s));
        s.turn("Carl", Phase.MINION).run("Carl: Kathy Glens bleeds Anna", "Anna: Major Boon");
        assertEquals(anna - 1, s.g.player(s.seat("Anna")).pool, log(s));
        assertEquals(carl - 1, s.g.player(s.seat("Carl")).pool, "Carl pays for his own bleed: " + log(s));
    }

    /** Mask of a Thousand Faces: another ready unlocked vampire of the acting Methuselah takes over the action; the first unlocks. */
    @Test
    void maskOfAThousandFacesTakesOver() {
        Scenario s = Scenario.table("Anna", "Bob");
        int tamoszius = s.ready("Anna", "Tamoszius", 5);
        int agrippina = s.ready("Anna", "Agrippina", 5);
        s.hand("Anna", "Mask of a Thousand Faces");
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius bleeds Bob", "Anna: play Mask of a Thousand Faces [obf] with Agrippina");
        assertTrue(s.g.log().contains("Agrippina takes over the action from Tamoszius"), log(s));
        assertTrue(s.g.log().stream().anyMatch(l -> l.startsWith("Agrippina bleeds Bob for")), log(s));
        assertFalse(s.c(tamoszius).locked, log(s));
        assertTrue(s.c(agrippina).locked, log(s));
    }

    /** Charming Lobby [PRE]: calls the referendum of a political action card in hand, +2 votes; if it passes, the next one passes. */
    @Test
    void charmingLobbyCallsAReferendumFromHand() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Anneke", 6);
        int kine = s.card("Anna", "Kine Resources Contested", Zone.HAND);
        s.hand("Anna", "Charming Lobby");
        s.turn("Anna", Phase.MINION).run("Anna: Anneke plays Charming Lobby [PRE]", "Anna: Kine Resources Contested",
                "Anna: Bob", "Anna: Bob", "Anna: Bob", "Anna: Anna", "Anna: Kine Resources Contested: 1 vote for", "Anna: Anneke: 5 votes for");
        assertTrue(s.g.log().contains("Anneke calls the referendum of Kine Resources Contested"), log(s));
        assertEquals(Zone.ASH_HEAP, s.c(kine).zone(), log(s));
        assertTrue(s.g.log().stream().anyMatch(l -> l.startsWith("the referendum passes")), log(s));
        assertTrue(s.g.autoPassNext, log(s));
    }

    /** Betrayer: the named Methuselah burns 1 pool each unlock phase, and may burn 1 more to guess the vampire; right, it burns. */
    @Test
    void betrayerCostsPoolUntilGuessed() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.card("Anna", "Tamoszius", Zone.UNCONTROLLED);
        s.ready("Bob", "Tamoszius", 5);
        s.ready("Bob", "Kathy Glens", 4);
        int betrayer = s.card("Anna", "Betrayer", Zone.HAND);
        int bob = s.g.player(s.seat("Bob")).pool;
        s.turn("Anna", Phase.MASTER).run("Anna: play Betrayer", "Anna: Bob", "Anna: Tamoszius");
        assertEquals(Zone.IN_PLAY, s.c(betrayer).zone(), log(s));
        s.turn("Bob", Phase.UNLOCK).run("Bob: no");
        assertEquals(bob - 1, s.g.player(s.seat("Bob")).pool, log(s));
        s.turn("Bob", Phase.UNLOCK).run("Bob: yes", "Bob: Kathy Glens");
        assertEquals(bob - 3, s.g.player(s.seat("Bob")).pool, "a wrong guess: " + log(s));
        assertEquals(Zone.IN_PLAY, s.c(betrayer).zone(), log(s));
        s.turn("Bob", Phase.UNLOCK).run("Bob: yes", "Bob: Tamoszius");
        assertEquals(Zone.ASH_HEAP, s.c(betrayer).zone(), "the right guess: " + log(s));
    }

    /** Succubus Club: a trade of pool, hand cards one for one and cards in play, made only if the other Methuselah accepts. */
    @Test
    void succubusClubTrades() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Tamoszius", 4);
        int kathy = s.ready("Bob", "Kathy Glens", 4);
        int club = s.card("Anna", "Succubus Club", Zone.IN_PLAY);
        int deflection = s.card("Anna", "Deflection", Zone.HAND);
        int majesty = s.card("Bob", "Majesty", Zone.HAND);
        int anna = s.g.player(s.seat("Anna")).pool;
        int bob = s.g.player(s.seat("Bob")).pool;
        s.turn("Anna", Phase.UNLOCK).run("Anna: use Succubus Club", "Anna: trade with Bob", "Anna: give 1 pool",
                "Anna: give 1 pool", "Anna: ask Kathy Glens", "Anna: give Deflection from your hand",
                "Anna: ask a card from their hand", "Anna: make the offer", "Bob: accept the trade", "Bob: give Majesty");
        assertTrue(s.c(club).locked, log(s));
        assertEquals(anna - 2, s.g.player(s.seat("Anna")).pool, log(s));
        assertEquals(bob + 2, s.g.player(s.seat("Bob")).pool, log(s));
        assertEquals(s.seat("Anna"), s.g.controller(kathy), log(s));
        assertTrue(s.g.player(s.seat("Bob")).zone(Zone.HAND).contains(deflection), log(s));
        assertTrue(s.g.player(s.seat("Anna")).zone(Zone.HAND).contains(majesty), log(s));
    }

    /** Succubus Club: a declined offer changes nothing. */
    @Test
    void succubusClubDeclined() {
        Scenario s = Scenario.table("Anna", "Bob");
        int kathy = s.ready("Bob", "Kathy Glens", 4);
        s.card("Anna", "Succubus Club", Zone.IN_PLAY);
        int anna = s.g.player(s.seat("Anna")).pool;
        s.turn("Anna", Phase.UNLOCK).run("Anna: use Succubus Club", "Anna: trade with Bob", "Anna: give 1 pool",
                "Anna: ask Kathy Glens", "Anna: make the offer", "Bob: decline");
        assertEquals(anna, s.g.player(s.seat("Anna")).pool, log(s));
        assertEquals(s.seat("Bob"), s.g.controller(kathy), log(s));
    }

    /** Mask of a Thousand Faces can't take over Force of Will: it requires a locked minion, and the masker is unlocked (LSJ 20020927). */
    @Test
    void maskNotOnForceOfWill() {
        Scenario s = Scenario.table("Anna", "Bob");
        int arika = s.ready("Anna", "Arika", 5);
        s.c(arika).locked = true;
        s.ready("Anna", "Agrippina", 5);
        s.hand("Anna", "Force of Will", "Mask of a Thousand Faces");
        s.turn("Anna", Phase.MINION).run("Anna: Arika plays Force of Will [FOR]");
        assertTrue(s.g.log().stream().anyMatch(l -> l.contains("Force of Will")), log(s));
        assertFalse(DeckRulingsTest.offered(s, "Anna", "Mask of a Thousand Faces"), DeckRulingsTest.asked(s));

        Scenario t = Scenario.table("Anna", "Bob");
        t.ready("Anna", "Arika", 5);
        t.ready("Anna", "Agrippina", 5);
        t.hand("Anna", "Mask of a Thousand Faces");
        t.turn("Anna", Phase.MINION).run("Anna: Arika bleeds Bob");
        assertTrue(DeckRulingsTest.offered(t, "Anna", "Mask of a Thousand Faces"), "an ordinary bleed: " + DeckRulingsTest.asked(t));
    }

    /** A non-Malkavian can't use Mask of a Thousand Faces to take over a Malkavian's action on another's turn (LSJ 19981007). */
    @Test
    void maskNotOnANetworkAction() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Ayelech", 4);
        s.card("Bob", "Madness Network", Zone.IN_PLAY);
        s.ready("Bob", "Persia, The Beautiful Statue", 4);
        s.ready("Bob", "Agrippina", 4);
        s.hand("Bob", "Mask of a Thousand Faces");
        s.turn("Anna", Phase.MINION).run("Anna: end the minion phase", "Bob: Persia, The Beautiful Statue bleeds Anna");
        assertTrue(s.g.log().stream().anyMatch(l -> l.startsWith("Persia, The Beautiful Statue bleeds Anna")), log(s));
        assertFalse(DeckRulingsTest.offered(s, "Bob", "Mask of a Thousand Faces"), DeckRulingsTest.asked(s));
    }

    /** Delaying Tactics on a Charming Lobby's referendum: the political action card goes back to hand, and no more Lobby (ANK 20201029-2). */
    @Test
    void delayingTacticsOnCharmingLobby() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Anneke", 6);
        s.ready("Anna", "Felicia Mostrom", 6);
        int kine = s.card("Anna", "Kine Resources Contested", Zone.HAND);
        s.hand("Anna", "Charming Lobby", "Charming Lobby");
        s.ready("Bob", "Lauren", 4);
        s.hand("Bob", "Delaying Tactics");
        s.turn("Anna", Phase.MINION).run("Anna: Anneke plays Charming Lobby [PRE]", "Anna: Kine Resources Contested",
                "Anna: Bob", "Anna: Bob", "Anna: Bob", "Anna: Anna", "Anna: Kine Resources Contested: 1 vote for",
                "Bob: play Delaying Tactics");
        assertTrue(s.g.log().contains("the referendum is cancelled"), log(s));
        assertEquals(Zone.HAND, s.c(kine).zone(), "the political action card back in hand: " + log(s));
        assertFalse(s.labels().stream().anyMatch(l -> l.contains("plays Charming Lobby")), s.labels().toString());
    }

    // ---- rulings of four Jyhad cards ------------------------------------------------------------------------------

    /** Body of Sun [pro]: the damage on the striking minion is environmental, so a dodge doesn't stop it (LSJ 19970801). */
    @Test
    void bodyOfSunStrikerDamagedThroughADodge() {
        Scenario s = Scenario.table("Anna", "Bob");
        int camille = s.ready("Anna", "Camille Devereux, The Raven", 5);
        s.ready("Bob", "Kathy Glens", 4);
        s.hand("Anna", "Body of Sun");
        s.hand("Bob", "Dodge");
        s.turn("Anna", Phase.MINION).run("Anna: Camille Devereux, The Raven bleeds Bob", "Bob: Kathy Glens blocks",
                "Anna: strike with Body of Sun [pro]", "Bob: Dodge");
        assertTrue(log(s).contains("Dodge"), log(s));
        // 3 aggravated damage she cannot heal: torpor, then burned by the rest (Rulebook p. 33)
        assertEquals(Zone.ASH_HEAP, s.c(camille).zone(), "3 aggravated damage on Camille despite the dodge: " + log(s));
    }

    /** Brujah Frenzy needs a ready unlocked minion of another Methuselah to send the Brujah into combat with (RTR 19951110, RTR 19980928). */
    @Test
    void brujahFrenzyNeedsAMinionToFight() {
        Scenario s = Scenario.table("Anna", "Bob");
        int tamoszius = s.ready("Anna", "Tamoszius", 5);
        s.c(tamoszius).locked = true;
        s.ready("Bob", "Bianca", 4);
        s.hand("Anna", "Brujah Frenzy");
        s.turn("Bob", Phase.MINION).run("Bob: Bianca bleeds Anna");
        assertFalse(s.labels().stream().anyMatch(l -> l.contains("Brujah Frenzy")), s.labels().toString());
    }

    /** Brujah Frenzy only on a ready acting Brujah: not on one leaving torpor (RTR 19980623). */
    @Test
    void brujahFrenzyNotOnABrujahInTorpor() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Tamoszius", 5);
        s.torpor("Bob", "Bianca", 4);
        s.hand("Anna", "Brujah Frenzy");
        s.turn("Bob", Phase.MINION).run("Bob: Bianca leaves torpor");
        assertFalse(s.labels().stream().anyMatch(l -> l.contains("Brujah Frenzy")), s.labels().toString());
    }

    /**
     * Brujah Frenzy: the combat begins at once, with no window for action modifiers or reactions (TOM 19950829), and the
     * minion the Brujah fights is not blocking it (RTR 19950906).
     */
    @Test
    void brujahFrenzyCombatAtOnceAndNoBlock() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Tamoszius", 5);
        s.ready("Bob", "Bianca", 4);
        s.hand("Anna", "Brujah Frenzy");
        s.turn("Bob", Phase.MINION).run("Bob: Bianca bleeds Anna", "Anna: no block", "Anna: play Brujah Frenzy", "Anna: Tamoszius");
        String log = log(s);
        int frenzy = log.indexOf("Brujah Frenzy");
        int combat = log.indexOf("combat: Bianca and Tamoszius");
        assertTrue(frenzy >= 0 && combat > frenzy, log);
        assertFalse(log.substring(frenzy, combat).contains(" plays "), "nothing played before the combat: " + log);
        assertFalse(log.contains("Tamoszius blocks"), log);
    }

    /** Malkavian Time Auction: requirements don't apply to taking control of a card in play (TOM 19960226-1). */
    @Test
    void malkavianTimeAuctionIgnoresRequirements() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Aleph", 2);
        int library = s.card("Anna", "Arcane Library", Zone.READY);
        s.ready("Bob", "Kathy Glens", 3);
        s.hand("Anna", "Malkavian Time Auction");
        s.turn("Anna", Phase.MASTER).run("Anna: play Malkavian Time Auction", "Anna: Arcane Library", "Bob: bid 1 pool");
        assertEquals(1, s.g.controller(library), "Bob, with no Tremere, takes the Tremere location: " + log(s));
    }

    /** Nosferatu Putrescence may be played by a Methuselah whose only vampire is in torpor (LSJ 20020416). */
    @Test
    void nosferatuPutrescenceFromTorpor() {
        Scenario s = Scenario.table("Anna", "Bob", "Cora");
        s.ready("Anna", "Tamoszius", 3);
        int agrippina = s.ready("Bob", "Agrippina", 3);
        s.torpor("Cora", "Kathy Glens", 2);
        s.hand("Cora", "Nosferatu Putrescence");
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius bleeds Bob", "Bob: Agrippina blocks",
                "Cora: play Nosferatu Putrescence", "Cora: Agrippina");
        assertTrue(s.c(agrippina).attached.stream().anyMatch(c -> s.g.name(c).equals("Nosferatu Putrescence")), log(s));
    }
}
