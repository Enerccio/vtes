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
}
