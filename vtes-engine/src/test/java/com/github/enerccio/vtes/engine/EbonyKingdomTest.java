package com.github.enerccio.vtes.engine;

import com.github.enerccio.vtes.cards.Card;
import com.github.enerccio.vtes.cards.CardDatabase;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;
import java.util.Set;

import static com.github.enerccio.vtes.engine.AncientHeartsTest.problems;
import static com.github.enerccio.vtes.engine.DeckRulingsTest.log;
import static com.github.enerccio.vtes.engine.TwilightRebellionRulingsTest.offered;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Ebony Kingdom (2009), with the promos of April 2009: every card runs, a scenario for each kernel piece it brought.
 */
class EbonyKingdomTest {

    static final Set<String> SETS = Set.of("EK", "Promo-20090401");

    static List<Card> ek() {
        CardDatabase db = CardDatabase.load(Path.of(System.getProperty("vtes.root", "..")));
        return db.all().stream().filter(c -> SETS.stream().anyMatch(c::inSet)).toList();
    }

    @Test
    void everyEbonyKingdomCardRuns() {
        assertEquals(List.of(), problems(ek()));
    }

    /** Abactor: +5 blood from a hunt, and a blood hunt called on the vampire as if it had committed diablerie. */
    @Test
    void abactorCallsABloodHunt() {
        Scenario s = Scenario.table("Anna", "Bob");
        int v = s.ready("Anna", "Mamadou Keita", 1);
        s.hand("Anna", "Abactor");
        s.turn("Anna", Phase.MINION).run("Anna: Mamadou Keita plays Abactor");
        assertTrue(log(s).contains("a blood hunt is called on Mamadou Keita"), log(s));
        assertTrue(log(s).contains("blood hunt on Mamadou Keita"), log(s));
    }

    /** Lucian, the Perfect: a strike against him costs its minion 1 more blood or life. */
    @Test
    void lucianTaxesStrikesAgainstHim() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Lucian, the Perfect", 5);
        int bob = s.ready("Bob", "Brandon Grime", 4);
        s.turn("Anna", Phase.MINION).run("Anna: Lucian, the Perfect bleeds Bob", "Bob: Brandon Grime blocks");
        assertTrue(log(s).contains("Brandon Grime burns 1 blood to strike"), log(s));
    }

    /** Kuta: its vampire cannot block an older vampire. */
    @Test
    void kutaKeepsFromBlockingOlder() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Mamadou Keita", 5);
        int hiram = s.ready("Bob", "Hiram \"Hide\" DeVries", 3);
        s.on("Anna", "Kuta", hiram);
        s.turn("Anna", Phase.MINION).run("Anna: Mamadou Keita bleeds Bob");
        assertFalse(offered(s, "Hiram \"Hide\" DeVries blocks"), log(s));
    }

    /** Remnant of the Endless Storm: damage over 2 from one effect is ignored. */
    @Test
    void remnantIgnoresExcessDamage() {
        Scenario s = Scenario.table("Anna", "Bob");
        int r = s.ready("Anna", "Remnant of the Endless Storm", 5);
        int bob = s.ready("Bob", "Brandon Grime", 4);
        s.on("Bob", "Chainsaw", bob);
        s.turn("Anna", Phase.MINION).run("Anna: Remnant of the Endless Storm bleeds Bob", "Bob: Brandon Grime blocks",
                "Bob: Chainsaw");
        assertTrue(log(s).contains("Remnant of the Endless Storm ignores"), log(s));
    }

    /** Tunnel Runner: a vampire stealing life from him takes 1 damage for each point stolen. */
    @Test
    void tunnelRunnerHurtsWhoStealsFromHim() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Tunnel Runner", 3);
        s.ready("Bob", "Brandon Grime", 4);
        s.hand("Bob", "Theft of Vitae");
        s.turn("Anna", Phase.MINION).run("Anna: Tunnel Runner bleeds Bob", "Bob: Brandon Grime blocks", "Bob: strike with Theft of Vitae");
        assertTrue(log(s).contains("takes 1 damage for stealing from Tunnel Runner"), log(s));
    }

    /** Ilomba: damage to it is taken by its bearer, a blood for each point. */
    @Test
    void ilombaTakesFromItsBearer() {
        Scenario s = Scenario.table("Anna", "Bob");
        int v = s.ready("Anna", "Mamadou Keita", 4);
        int il = s.on("Anna", "Ilomba", v);
        s.c(il).counters = 1;
        s.g.burn(il);
        assertEquals(Zone.ON_CARD, s.c(il).zone, log(s));
        assertEquals(3, s.c(v).counters, log(s));
    }

    /** Rubicon: only a vampire that has burned one of your non-Red List vampires since your last turn. */
    @Test
    void rubiconNeedsABurner() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Lucian, the Perfect", 5);
        s.on("Anna", "Praxis Seizure: Berlin", s.ready("Anna", "Nana Buruku", 3));
        s.ready("Bob", "Hiram \"Hide\" DeVries", 3);
        s.hand("Anna", "Rubicon");
        s.turn("Anna", Phase.MINION).run();
        assertFalse(offered(s, "plays Rubicon"), log(s));
    }

    /** Edge of the World: only after a victory point gained during the action. */
    @Test
    void edgeOfTheWorldAfterAVictoryPoint() {
        Scenario s = Scenario.table("Anna", "Bob", "Cara");
        int nana = s.ready("Anna", "Nana Buruku", 3);
        s.ready("Cara", "Brandon Grime", 3);
        s.hand("Anna", "Edge of the World");
        s.pool("Bob", 1);
        int pool = s.pool("Anna");
        s.turn("Anna", Phase.MINION).run("Anna: Nana Buruku bleeds Bob", "Anna: play Edge of the World");
        assertEquals(pool + 6 + 4, s.pool("Anna"), log(s));
    }

    /** Imperator: a Camarilla title worth 3 votes, and Blood Hunt played from the ash heap as a prince. */
    @Test
    void imperatorPlaysBloodHuntFromTheAshHeap() {
        Scenario s = Scenario.table("Anna", "Bob");
        int arika = s.ready("Anna", "Arika", 8);
        s.on("Anna", "Imperator", arika);
        assertEquals("imperator", s.g.title(arika), log(s));
        s.card("Anna", "Blood Hunt", Zone.ASH_HEAP);
        s.ready("Bob", "Brandon Grime", 4);
        s.turn("Anna", Phase.MINION).run("Anna: Arika plays Blood Hunt", "Anna: Bob", "Anna: Brandon Grime");
        assertTrue(log(s).contains("plays Blood Hunt as if prince"), log(s));
    }

    /** Inceptor: copies of the cards stored on it are played as if with the Discipline at superior. */
    @Test
    void inceptorPlaysStoredNamesSuperior() {
        Scenario s = Scenario.table("Anna", "Bob");
        int v = s.ready("Anna", "Abiku", 3);
        int inc = s.on("Anna", "Inceptor", v);
        int stored = s.card("Anna", "Conditioning", Zone.HAND);
        s.g.store(stored, inc);
        s.hand("Anna", "Conditioning");
        s.turn("Anna", Phase.MINION).run("Anna: Abiku bleeds Bob");
        assertTrue(offered(s, "Conditioning [DOM]"), log(s));
    }

    /** Hiding in the Open: cards that require a non-Laibon title cannot be played on its Laibon. */
    @Test
    void hidingInTheOpenKeepsPrinceCardsAway() {
        Scenario s = Scenario.table("Anna", "Bob");
        int arika = s.ready("Anna", "Arika", 8);
        s.on("Anna", "Praxis Seizure: Berlin", arika);
        int v = s.ready("Bob", "Mamadou Keita", 3);
        s.on("Bob", "Hiding in the Open", v);
        s.hand("Anna", "Blood Hunt");
        s.turn("Anna", Phase.MINION).run();
        assertFalse(offered(s, "plays Blood Hunt"), log(s));
    }
}
