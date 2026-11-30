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
}
