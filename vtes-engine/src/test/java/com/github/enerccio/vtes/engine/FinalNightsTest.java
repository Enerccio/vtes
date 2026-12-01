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

/** Final Nights (2001): every card runs, and a scenario for each kernel piece it brought. */
class FinalNightsTest {

    static List<Card> fn() {
        CardDatabase db = CardDatabase.load(Path.of(System.getProperty("vtes.root", "..")));
        return db.all().stream().filter(c -> c.inSet("FN")).toList();
    }

    /** Not yet: Illusions of the Kindred (a crypt card brought into a queued combat, with no contest). */
    @Test
    void everyFinalNightsCardRuns() {
        List<Card> cards = fn().stream().filter(c -> !AncientHeartsTest.WAITING.contains(c.name())).toList();
        assertEquals(385, cards.size());
        assertEquals(List.of(), problems(cards));
    }

    /** Jan Pieterzoon: while he is ready, every Methuselah's hand size is reduced by 1. */
    @Test
    void janShrinksEveryHand() {
        Scenario s = Scenario.table("Anna", "Bob");
        int jan = s.ready("Anna", "Jan Pieterzoon", 7);
        assertEquals(6, s.g.handSize(s.seat("Bob")));
        assertEquals(6, s.g.handSize(s.seat("Anna")));
        s.c(jan).zone = Zone.TORPOR;
        assertEquals(7, s.g.handSize(s.seat("Bob")));
    }

    /** Aabbt Kindred cannot perform directed actions unless Nefertiti is ready: no bleed, a hunt still. */
    @Test
    void aabbtKindredTakesNoDirectedActions() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Aabbt Kindred", 2);
        s.ready("Bob", "Caliban", 6);
        s.turn("Anna", Phase.MINION).run();
        String o = s.pending().options().toString();
        assertFalse(o.contains("Aabbt Kindred bleeds"), o);
        assertTrue(o.contains("Aabbt Kindred hunts"), o);
    }

    /** Tajdid lifts the Blood Curse for the rest of the game: an Assamite may diablerise. */
    @Test
    void tajdidLiftsTheBloodCurse() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Abd al-Rashid", 3);
        s.torpor("Bob", "Brachah", 2);
        s.hand("Anna", "Tajdid");
        s.turn("Anna", Phase.MASTER).run("Anna: play Tajdid");
        assertTrue(s.g.bloodCurseLifted, log(s));
        Scenario t = Scenario.table("Anna", "Bob");
        t.ready("Anna", "Abd al-Rashid", 3);
        t.torpor("Bob", "Brachah", 2);
        t.g.bloodCurseLifted = true;
        t.turn("Anna", Phase.MINION).run();
        assertTrue(t.pending().options().toString().contains("diablerises"), t.pending().options().toString());
    }

    /** Reality [chi]: the vampire under it cannot act but to burn the card. */
    @Test
    void realityLeavesOnlyTheBurn() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Caliban", 6);
        int v = s.ready("Bob", "Andrei Puxon", 5);
        s.on("Anna", "Reality", v);
        s.turn("Bob", Phase.MINION).run();
        String o = s.pending().options().toString();
        assertFalse(o.contains("Andrei Puxon bleeds"), o);
        assertFalse(o.contains("Andrei Puxon hunts"), o);
        assertTrue(o.contains("Andrei Puxon others Reality"), o);
    }

    /** Red Herring [chi]: blocked, the vampire unlocks and the action ends; no combat. */
    @Test
    void redHerringEndsTheBlockedAction() {
        Scenario s = Scenario.table("Anna", "Bob");
        int andrei = s.ready("Anna", "Andrei Puxon", 5);
        s.ready("Bob", "Caliban", 6);
        s.hand("Anna", "Red Herring");
        s.turn("Anna", Phase.MINION).run("Anna: Andrei Puxon bleeds Bob", "Bob: Caliban blocks", "Anna: play Red Herring");
        String l = log(s);
        assertTrue(l.contains("Red Herring"), l);
        assertFalse(s.c(andrei).locked, l);
        assertFalse(l.contains("combat begins"), l);
        assertEquals(30, s.pool("Bob"), l);
    }

    /** Veil of Silence [qui]: the blocker's hand strike has first strike, so the acting ally is burned before it strikes. */
    @Test
    void veilOfSilenceGivesTheHandStrikeFirstStrike() {
        Scenario s = Scenario.table("Anna", "Bob");
        int ally = s.ready("Anna", "Political Antagonist", 1);
        int rodrigo = s.ready("Bob", "Rodrigo", 5);
        s.hand("Bob", "Veil of Silence");
        s.turn("Anna", Phase.MINION).run("Anna: Political Antagonist bleeds Bob", "Bob: Rodrigo blocks", "Bob: Veil of Silence");
        String l = log(s);
        assertTrue(l.contains("Veil of Silence"), l);
        // the ally is burned by the first strike before its own strike resolves
        assertEquals(4, s.c(rodrigo).counters, l);
        assertEquals(Zone.ASH_HEAP, s.c(ally).zone, l);
    }

    /** Reinforcements is removed from the game even when the action is blocked. */
    @Test
    void reinforcementsIsRemovedWhenBlocked() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Anson", 8);
        s.ready("Bob", "Caliban", 6);
        int r = s.card("Anna", "Reinforcements", Zone.HAND);
        s.turn("Anna", Phase.MINION).run("Anna: Anson plays Reinforcements", "Anna: choose Bob");
        assertEquals(Zone.REMOVED, s.c(r).zone, log(s) + s.pending());
    }
}
