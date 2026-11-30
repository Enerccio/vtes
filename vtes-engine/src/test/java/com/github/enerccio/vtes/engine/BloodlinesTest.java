package com.github.enerccio.vtes.engine;

import com.github.enerccio.vtes.cards.Card;
import com.github.enerccio.vtes.cards.CardDatabase;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;

import static com.github.enerccio.vtes.engine.AncientHeartsTest.problems;
import static com.github.enerccio.vtes.engine.DeckRulingsTest.log;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Bloodlines (2001) and its promos: every card runs, and a scenario for each kernel piece it brought. */
class BloodlinesTest {

    /**
     * Not yet: Call the Great Beast (three chosen Disciplines on the vampire it becomes), and The Grandest Trick, a reprint
     * whose action properties (costs blood, requires a vampire) are not built.
     */
    static final List<String> WAITING = List.of("Call the Great Beast", "Grandest Trick, The");

    static List<Card> bl() {
        CardDatabase db = CardDatabase.load(Path.of(System.getProperty("vtes.root", "..")));
        return db.all().stream().filter(c -> c.inSet("BL") || c.inSet("Promo-20011201")).toList();
    }

    @Test
    void everyBloodlinesCardRuns() {
        List<Card> cards = bl().stream().filter(c -> !WAITING.contains(c.name())).toList();
        assertEquals(194, cards.size());
        assertEquals(List.of(), problems(cards));
    }

    /** Circles (Rulebook p. 41): Jerry moves blood only between Blood Brothers of the Chicago Circle. */
    @Test
    void jerryMovesBloodWithinHisCircle() {
        Scenario s = Scenario.table("Anna", "Bob");
        int jerry = s.ready("Anna", "Jerry", 3);
        int larry = s.ready("Anna", "Larry", 1);
        int karl = s.ready("Anna", "Karl", 1);
        assertEquals("Chicago", Statics.circle(s.g, jerry));
        assertEquals("Torrance", Statics.circle(s.g, karl));
        s.turn("Anna", Phase.MASTER).run();
        String o = s.pending().options().toString();
        assertTrue(o.contains("Jerry"), o);
        assertFalse(o.contains("Karl"), o);
        assertEquals(1, s.c(larry).counters);
    }

    /** A slave (Rulebook p. 41) takes no directed action unless a ready vampire of its master clan is controlled. */
    @Test
    void slaveNeedsItsMasterClan() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Saxum, Master of Slaves", 4);
        s.turn("Anna", Phase.MINION).run();
        String o = s.pending().options().toString();
        assertFalse(o.contains("Saxum, Master of Slaves bleeds"), o);
        Scenario t = Scenario.table("Anna", "Bob");
        t.ready("Anna", "Saxum, Master of Slaves", 4);
        t.ready("Anna", "Ayelech", 3);
        t.turn("Anna", Phase.MINION).run();
        o = t.pending().options().toString();
        assertTrue(o.contains("Saxum, Master of Slaves bleeds"), o);
    }

    /** The slave cancels its master's combat: the Tremere unlocks and the slave fights the blocker. */
    @Test
    void slaveTakesTheCombat() {
        Scenario s = Scenario.table("Anna", "Bob");
        int saxum = s.ready("Anna", "Saxum, Master of Slaves", 4);
        int ayelech = s.ready("Anna", "Ayelech", 3);
        s.ready("Bob", "Caliban", 6);
        s.turn("Anna", Phase.MINION).run("Anna: Ayelech bleeds Bob", "Bob: Caliban blocks", "Anna: slave");
        String l = log(s);
        assertTrue(s.c(saxum).locked, l);
        assertFalse(s.c(ayelech).locked, l);
        assertTrue(l.contains("Saxum, Master of Slaves") && l.contains("combat"), l);
    }

    /** Ferox: a younger vampire burns 1 blood to attempt to block him, and one with none can't. */
    @Test
    void feroxCostsYoungerBlockersBlood() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Ferox, The Rock Lord", 4);
        int andrei = s.ready("Bob", "Andrei Puxon", 2);
        s.turn("Anna", Phase.MINION).run("Anna: Ferox, The Rock Lord bleeds Bob", "Bob: Andrei Puxon blocks");
        assertTrue(log(s).contains("Andrei Puxon burns 1 blood to attempt to block"), log(s));
        Scenario t = Scenario.table("Anna", "Bob");
        t.ready("Anna", "Ferox, The Rock Lord", 4);
        t.ready("Bob", "Andrei Puxon", 0);
        t.turn("Anna", Phase.MINION).run("Anna: Ferox, The Rock Lord bleeds Bob");
        assertFalse(log(t).contains("Andrei Puxon attempts to block"), log(t));
        assertEquals(29, t.pool("Bob"), log(t));
    }

    /** Engling Fury [spi]: a delayed trigger for the turn unlocks the vampire in the discard phase. */
    @Test
    void englingFuryUnlocksInTheDiscardPhase() {
        Scenario s = Scenario.table("Anna", "Bob");
        int nettie = s.ready("Anna", "Nettie Hale", 1);
        s.hand("Anna", "Engling Fury");
        s.turn("Anna", Phase.MINION).run("Anna: Nettie Hale plays Engling Fury [spi]");
        assertEquals(3, s.c(nettie).counters, log(s));
        assertTrue(s.c(nettie).locked, log(s));
        s.run("Anna: end the influence phase");
        assertFalse(s.c(nettie).locked, log(s));
    }
}
