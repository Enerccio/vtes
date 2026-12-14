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

/** Kindred Most Wanted (2005): every card runs, a scenario for each kernel piece it brought (the Red List, trophies). */
class KindredMostWantedTest {

    static List<Card> kmw() {
        CardDatabase db = CardDatabase.load(Path.of(System.getProperty("vtes.root", "..")));
        return db.all().stream().filter(c -> c.inSet("KMW")).toList();
    }

    @Test
    void everyKmwCardRuns() {
        List<Card> cards = kmw();
        assertEquals(List.of(), problems(cards));
        assertEquals(314, cards.size());
    }

    /** The Red List (Rulebook p. 41): a master phase action marks a Red List minion; then a ready vampire may enter combat with it. */
    @Test
    void redListMarkAndHunt() {
        Scenario s = Scenario.table("Anna", "Bob");
        int ayelech = s.ready("Anna", "Ayelech", 5);
        int ossian = s.card("Bob", "Ossian", Zone.READY);
        s.c(ossian).counters = 1;
        assertTrue(s.g.redList(ossian));
        s.turn("Anna", Phase.MASTER).run("Anna: mark Ossian (Red List)");
        assertTrue(s.g.redMarked(0, ossian), log(s));
        s.hand("Anna", "Trophy: Discipline");
        s.turn("Anna", Phase.MINION).run("Anna: Ayelech enters combat with Ossian (Red List)");
        // Ossian, at 1 life, is burned by Ayelech's hand strike: a trophy for her
        assertEquals(Zone.ASH_HEAP, s.c(ossian).zone, log(s));
        assertTrue(s.asked("Anna", "trophy.search").stream().anyMatch(q -> q.options().stream()
                .anyMatch(o -> o.label().equals("Trophy: Discipline from hand on Ayelech"))), log(s));
    }

    /** Without the master phase mark, no action to enter combat with a Red List minion. */
    @Test
    void redListNeedsTheMark() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Ayelech", 5);
        int ossian = s.card("Bob", "Ossian", Zone.READY);
        s.c(ossian).counters = 4;
        s.turn("Anna", Phase.MINION);
        assertTrue(s.labels().stream().noneMatch(l -> l.contains("(Red List)")), s.labels().toString());
    }

    /** Red List: the chosen younger vampire becomes Red List. */
    @Test
    void redListCardMakesRedList() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Anson", 5);
        int bob = s.ready("Bob", "Ayelech", 3);
        assertFalse(s.g.redList(bob));
        s.hand("Anna", "Red List");
        s.turn("Anna", Phase.MINION).run("Anna: Anson plays Red List", "Anna: Bob", "Anna: Ayelech");
        assertTrue(s.g.redList(bob), log(s));
    }

    /** Anarch Secession: untitled minions cannot block; the vampire becomes Anarch. */
    @Test
    void anarchSecession() {
        Scenario s = Scenario.table("Anna", "Bob");
        int anson = s.ready("Anna", "Anson", 5);
        s.ready("Bob", "Banjoko", 3);
        s.hand("Anna", "Anarch Secession");
        s.turn("Anna", Phase.MINION).run("Anna: Anson plays Anarch Secession");
        assertTrue(s.asked("Bob", "action.block").isEmpty() || s.asked("Bob", "action.block").stream()
                .noneMatch(q -> q.options().stream().anyMatch(o -> o.label().contains("Banjoko blocks"))), log(s));
        assertEquals("Anarch", s.g.sect(anson), log(s));
    }

    /** Victim of Habit: three copies of the chosen card leave the prey's ash heap, and the prey burns 1 pool. */
    @Test
    void victimOfHabit() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Ayelech", 5);
        for (int i = 0; i < 3; i++) {
            s.card("Bob", "Deflection", Zone.ASH_HEAP);
        }
        s.hand("Anna", "Victim of Habit");
        s.turn("Anna", Phase.MINION).run("Anna: Ayelech plays Victim of Habit", "Anna: Deflection");
        int pool = s.g.player(1).pool;
        s.turn("Bob", Phase.UNLOCK).run("Anna: remove");
        assertEquals(0, s.g.player(1).zone(Zone.ASH_HEAP).size(), log(s));
        assertEquals(pool - 1, s.g.player(1).pool, log(s));
    }

    /** Proxy Kissed: offered right after a Giovanni is influenced in. */
    @Test
    void proxyKissedAfterInfluence() {
        Scenario s = Scenario.table("Anna", "Bob");
        int g = s.uncontrolled("Anna", "Ambrogino Giovanni", 9);
        s.hand("Anna", "Proxy Kissed");
        s.turn("Anna", Phase.INFLUENCE).run("Anna: move Ambrogino Giovanni to the ready region", "Anna: play Proxy Kissed");
        assertEquals(Zone.READY, s.c(g).zone, log(s));
        assertTrue(s.g.player(0).zone(Zone.HAND).isEmpty(), log(s));
    }

    /** Trumped-Up Charges: the chosen minion becomes Red List as it passes; the card burns once it no longer is. */
    @Test
    void trumpedUpCharges() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Anson", 5);
        int banjoko = s.ready("Bob", "Banjoko", 3);
        s.hand("Anna", "Trumped-Up Charges");
        s.turn("Anna", Phase.MINION).run("Anna: Anson plays Trumped-Up Charges", "Anna: Banjoko",
                "Anna: Anson: 2 votes for", "Anna: Trumped-Up Charges: 1 vote for");
        assertTrue(s.g.redList(banjoko), log(s));
    }

    /** The Book of Going Forth by Night: an ally opposing its bearer that would be burned is stolen and locked instead. */
    @Test
    void bookStealsTheAlly() {
        Scenario s = Scenario.table("Anna", "Bob");
        int ayelech = s.ready("Anna", "Ayelech", 5);
        s.on("Anna", "Book of Going Forth by Night, The", ayelech);
        int ossian = s.card("Bob", "Ossian", Zone.READY);
        s.c(ossian).counters = 1;
        s.turn("Anna", Phase.MASTER).run("Anna: mark Ossian (Red List)");
        s.turn("Anna", Phase.MINION).run("Anna: Ayelech enters combat with Ossian (Red List)");
        assertEquals(Zone.READY, s.c(ossian).zone, log(s));
        assertEquals(0, s.g.controller(ossian), log(s));
        assertTrue(s.c(ossian).locked, log(s));
        // kept with 1 life, then 2 more for the 2 blood Ayelech burned to mend his damage that round
        assertEquals(3, s.c(ossian).counters, log(s));
    }
}
