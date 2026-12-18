package com.github.enerccio.vtes.engine;

import com.github.enerccio.vtes.cards.Card;
import com.github.enerccio.vtes.cards.CardDatabase;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;
import java.util.Set;


import static com.github.enerccio.vtes.engine.AncientHeartsTest.problems;
import static com.github.enerccio.vtes.engine.DeckRulingsTest.log;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Twilight Rebellion (2008), with Blood Shadowed Court (2008, reprints) and the tournament promos of February 2008: every
 * card runs, a scenario for each kernel piece it brought.
 */
class TwilightRebellionTest {

    static final Set<String> SETS = Set.of("TR", "BSC", "Promo-20080203");

    static List<Card> tr() {
        CardDatabase db = CardDatabase.load(Path.of(System.getProperty("vtes.root", "..")));
        return db.all().stream().filter(c -> SETS.stream().anyMatch(c::inSet)).toList();
    }

    @Test
    void everyTwilightRebellionCardRuns() {
        assertEquals(List.of(), problems(tr()));
    }

    private static final com.github.enerccio.vtes.cards.DisciplineLevel THA =
            new com.github.enerccio.vtes.cards.DisciplineLevel(com.github.enerccio.vtes.cards.Discipline.THAUMATURGY, false);
    private static final com.github.enerccio.vtes.cards.DisciplineLevel SER_SUP =
            new com.github.enerccio.vtes.cards.DisciplineLevel(com.github.enerccio.vtes.cards.Discipline.SERPENTIS, true);

    /** Treaty of Laibach: a Follower of Set has Thaumaturgy at its Serpentis level, a Tremere Serpentis at its Thaumaturgy. */
    @Test
    void treatyOfLaibachLinksTheDisciplines() {
        Scenario s = Scenario.table("Anna", "Bob");
        int celine = s.ready("Anna", "Celine Chevalier", 3);
        int cohn = s.ready("Anna", "Cohn Rose", 5);
        assertFalse(s.g.has(celine, THA));
        assertFalse(s.g.has(cohn, SER_SUP));
        s.card("Anna", "Treaty of Laibach", Zone.IN_PLAY);
        assertTrue(s.g.has(celine, THA));
        assertTrue(s.g.has(cohn, SER_SUP));
    }

    /** Walks-With-Might: master cards cost his controller 1 more pool. */
    @Test
    void walksWithMightTaxesMasterCards() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Anita Wainwright", 3);
        s.card("Anna", "Walks-With-Might", Zone.READY);
        s.hand("Anna", "Smiling Jack, The Anarch");
        int pool = s.pool("Anna");
        s.turn("Anna", Phase.MASTER).run("Anna: play Smiling Jack, The Anarch");
        assertEquals(pool - 1, s.pool("Anna"), log(s));
    }

    /** No Confidence: a vampire with two No Confidence cards loses the benefit of its title. */
    @Test
    void noConfidenceTwiceTakesTheTitleVotes() {
        Scenario s = Scenario.table("Anna", "Bob");
        int carlak = s.ready("Bob", "Arika", 11);
        s.on("Anna", "No Confidence", carlak);
        assertEquals(4, s.g.votes(carlak));
        s.on("Anna", "No Confidence", carlak);
        assertEquals(0, s.g.votes(carlak));
    }

    /** Elixir of Distillation: the capacity is 1 lower until its controller locks it with a master phase action. */
    @Test
    void elixirReducesCapacityUntilLocked() {
        Scenario s = Scenario.table("Anna", "Bob");
        int anita = s.ready("Anna", "Anita Wainwright", 3);
        s.on("Anna", "Elixir of Distillation", anita);
        int belle = s.ready("Bob", "Belle Equitone", 2);
        s.turn("Bob", Phase.MINION).until("Bob: Belle Equitone bleeds Anna");
        s.until("Anna: Anita Wainwright blocks");
        s.run("Anna: Elixir of Distillation: burn 1 blood and capacity");
        assertEquals(1, s.g.capacity(belle), log(s));
        assertTrue(s.g.log().contains("Elixir of Distillation is burned") || s.c(belle).zone() != Zone.READY
                || s.g.player(s.seat("Anna")).zone(Zone.ASH_HEAP).stream().anyMatch(c -> s.g.name(c).equals("Elixir of Distillation")), log(s));
        s.turn("Bob", Phase.MASTER).run("Bob: lock Belle Equitone to end its capacity reduction");
        assertEquals(2, s.g.capacity(belle), log(s));
        assertTrue(s.c(belle).locked, log(s));
    }

    /** Twilight Camp: a vampire put in play from the uncontrolled region may be made Anarch for 1 of its blood. */
    @Test
    void twilightCampMakesTheNewcomerAnarch() {
        Scenario s = Scenario.table("Anna", "Bob");
        int camp = s.card("Anna", "Twilight Camp", Zone.IN_PLAY);
        s.c(camp).counters = 4;
        int claus = s.uncontrolled("Anna", "Claus Wegener", 5);
        s.turn("Anna", Phase.INFLUENCE).run("Anna: move Claus Wegener to the ready region", "Anna: yes");
        assertEquals("Anarch", s.g.sect(claus), log(s));
        assertEquals(3, s.c(camp).counters, log(s));
    }

    /** Poacher's Hunting Ground: X anarchs gain blood, X the other Methuselahs' non-derivative hunting grounds. */
    @Test
    void poachersHuntingGroundCountsTheOthersGrounds() {
        Scenario s = Scenario.table("Anna", "Bob");
        int anita = s.ready("Anna", "Anita Wainwright", 1);
        int brandon = s.ready("Anna", "Brandon Grime", 1);
        s.card("Anna", "Poacher's Hunting Ground", Zone.IN_PLAY);
        s.card("Bob", "Palace Hunting Ground", Zone.IN_PLAY);
        s.card("Bob", "Poacher's Hunting Ground", Zone.IN_PLAY);
        s.turn("Anna", Phase.UNLOCK).run("Anna: use Poacher's Hunting Ground", "Anna: Anita Wainwright");
        assertEquals(3, s.c(anita).counters() + s.c(brandon).counters(), log(s));
    }

    /** Sound of a Breaking Oath: an action stealing the minion with it burns the minion instead, and hurts the thief. */
    @Test
    void breakingOathBurnsTheStolenMinion() {
        Scenario s = Scenario.table("Anna", "Bob");
        int juniper = s.ready("Anna", "Juniper", 6);
        int mylan = s.card("Bob", "Mylan Horseed", Zone.READY);
        s.c(mylan).counters = 1;
        s.on("Bob", "Sound of a Breaking Oath", mylan);
        s.turn("Anna", Phase.MINION).run("Anna: Juniper action: steal an ally", "Anna: Bob", "Anna: Mylan Horseed");
        assertEquals(Zone.ASH_HEAP, s.c(mylan).zone(), log(s));
        assertEquals(5, s.c(juniper).counters(), log(s));
    }

    /** Nergal: while he acts, reaction cards cost other minions 1 more blood. */
    @Test
    void nergalTaxesReactions() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Nergal", 6);
        s.ready("Bob", "Claus Wegener", 0);
        s.hand("Bob", "Deflection");
        s.turn("Anna", Phase.MINION).until("Anna: Nergal bleeds Bob");
        s.answer("Bob: no block");
        assertFalse(s.labels().stream().anyMatch(l -> l.contains("Deflection")), s.labels().toString());
    }

    /** Revolutionary Council: points may go to locations and equipment, each burned if it passes. */
    @Test
    void revolutionaryCouncilBurnsALocation() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Casey Snyder", 5);
        int anita = s.ready("Anna", "Anita Wainwright", 3);
        int haven = s.card("Bob", "Palace Hunting Ground", Zone.IN_PLAY);
        s.hand("Anna", "Revolutionary Council");
        s.turn("Anna", Phase.MINION).run("Anna: Casey Snyder plays Revolutionary Council", "Anna: Anita Wainwright",
                "Anna: 1 point to Palace Hunting Ground", "Anna: 1 point to Bob", "Anna: Casey Snyder: 2 votes for");
        assertEquals(Zone.ASH_HEAP, s.c(haven).zone(), log(s));
        assertTrue(s.c(anita).locked, log(s));
        assertEquals(0, (int) s.c(anita).kinds.getOrDefault("council", 0), log(s));
    }
}
