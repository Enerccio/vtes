package com.github.enerccio.vtes.engine;

import org.junit.jupiter.api.Test;

import static com.github.enerccio.vtes.engine.DeckRulingsTest.log;
import static com.github.enerccio.vtes.engine.DeckRulingsTest.offered;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The rulings of Heirs to the Blood's cards, and the earlier ones that waited for them. */
class HeirsToTheBloodRulingsTest {

    /** Xeper is not titled: his votes are his own, not a title's (LSJ 20100601). */
    @Test
    void xeperIsNotTitled() {
        Scenario s = Scenario.table("Anna", "Bob");
        int xeper = s.ready("Anna", "Xeper, Sultan of Lepers", 5);
        s.ready("Anna", "Annazir", 5);
        assertNull(s.g.title(xeper));
        assertEquals(2, s.g.votes(xeper), log(s));
    }

    /** Byzar's ability makes a diablerie unsuccessful: his blood and equipment stay on him (LSJ 20100228). */
    @Test
    void byzarEscapesADiablerie() {
        Scenario s = Scenario.table("Anna", "Bob");
        int ayelech = s.ready("Anna", "Ayelech", 3);
        int byzar = s.torpor("Bob", "Byzar", 2);
        s.turn("Anna", Phase.MINION).run("Anna: Ayelech diablerises Byzar", "Bob: use Byzar \"instead\"");
        assertEquals(Zone.TORPOR, s.c(byzar).zone(), log(s));
        assertEquals(2, s.c(byzar).counters, log(s));
        assertEquals(3, s.c(ayelech).counters, log(s));
        assertEquals(1, (int) s.c(byzar).kinds.getOrDefault("burn", 0), log(s));
    }

    /** Barrenness, Minor Curse: their burn option is usable while every vampire of yours with [mal] is in torpor (LSJ 20091203). */
    @Test
    void maleficiaBurnOptionWithTheVampireInTorpor() {
        Scenario s = Scenario.table("Anna", "Bob");
        int unnamed = s.torpor("Anna", "unnamed, The", 4);
        s.on("Anna", "Maleficia", unnamed);
        s.hand("Anna", "Barrenness");
        s.hand("Anna", "Minor Curse");
        s.turn("Anna", Phase.UNLOCK);
        s.g.next();
        assertTrue(s.labels().stream().anyMatch(l -> l.contains("burn option") && l.contains("Barrenness")), s.labels().toString());
        assertTrue(s.labels().stream().anyMatch(l -> l.contains("burn option") && l.contains("Minor Curse")), s.labels().toString());
    }

    /** Strix: its burn option is usable while every vampire of yours with [str] is in torpor (LSJ 20091203). */
    @Test
    void strigaBurnOptionWithTheVampireInTorpor() {
        Scenario s = Scenario.table("Anna", "Bob");
        int unnamed = s.torpor("Anna", "unnamed, The", 4);
        s.on("Anna", "Striga", unnamed);
        s.hand("Anna", "Strix");
        s.turn("Anna", Phase.UNLOCK);
        s.g.next();
        assertTrue(s.labels().stream().anyMatch(l -> l.contains("burn option") && l.contains("Strix")), s.labels().toString());
    }

    /** Qawiyya el-Ghaduba unlocks once each minion phase (ANK 20190207). */
    @Test
    void qawiyyaUnlocksOnceEachMinionPhase() {
        Scenario s = Scenario.table("Anna", "Bob");
        int q = s.ready("Anna", "Qawiyya el-Ghaduba", 6);
        s.turn("Anna", Phase.MINION).run("Anna: Qawiyya el-Ghaduba hunts", "Anna: use Qawiyya el-Ghaduba \"unlock\"",
                "Anna: Qawiyya el-Ghaduba hunts");
        assertTrue(s.c(q).locked, log(s));
        assertFalse(s.labels().stream().anyMatch(l -> l.contains("\"unlock\"")), s.labels().toString());
    }

    /** Arishat's abstain cancels the votes the vampire had cast (LSJ 20100311), a priscus's ballot too (LSJ 19971001). */
    @Test
    void arishatCancelsCastVotes() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Ayelech", 4);
        s.ready("Anna", "Arishat", 4);
        int t = s.ready("Bob", "Timothy Crowley", 4);
        s.hand("Anna", "Kine Resources Contested");
        s.turn("Anna", Phase.MINION).run("Anna: Ayelech plays Kine Resources Contested", "Anna: Anna", "Anna: Anna",
                "Anna: Anna", "Anna: Bob", "Anna: Ayelech: 2 votes for", "Bob: Timothy Crowley: 2 votes against",
                "Anna: use Arishat \"abstain\"", "Anna: Timothy Crowley");
        assertTrue(log(s).contains("passes, 2 to 0"), log(s));
        assertEquals(Zone.READY, s.c(t).zone());
    }

    /** Helen Fairchild cannot take an action to equip (LSJ 20050315). */
    @Test
    void helenFairchildCannotEquip() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Helen Fairchild", 4);
        s.hand("Anna", "Flak Jacket");
        s.turn("Anna", Phase.MINION);
        assertFalse(s.labels().stream().anyMatch(l -> l.contains("Flak Jacket")), s.labels().toString());
    }

    /** Annazir can't take his ability's action twice in a turn (ANK 20220615). */
    @Test
    void annazirOnceEachTurn() {
        Scenario s = Scenario.table("Anna", "Bob");
        int a = s.ready("Anna", "Annazir", 6);
        s.card("Bob", "Ventrue Headquarters", Zone.IN_PLAY);
        s.card("Bob", "Elysium: The Arboretum", Zone.IN_PLAY);
        s.turn("Anna", Phase.MINION).run("Anna: Annazir action: burn location", "Anna: Bob", "Anna: Ventrue Headquarters");
        s.c(a).locked = false;
        assertFalse(s.labels().stream().anyMatch(l -> l.contains("burn location")), s.labels().toString());
    }

    /** Annazir's action is directed at the location's controller (LSJ 20090324). */
    @Test
    void annazirDirectedAtTheController() {
        Scenario s = Scenario.table("Anna", "Bob", "Cara");
        s.ready("Anna", "Annazir", 6);
        s.card("Cara", "Ventrue Headquarters", Zone.IN_PLAY);
        s.ready("Bob", "Ayelech", 3);
        s.ready("Cara", "Tamoszius", 3);
        s.turn("Anna", Phase.MINION).run("Anna: Annazir action: burn location", "Anna: Cara", "Anna: Ventrue Headquarters");
        assertTrue(offered(s, "Cara", "Tamoszius blocks"), log(s));
        assertFalse(offered(s, "Bob", "Ayelech blocks"), log(s));
    }

    /** Grotesque, with no location to choose, removes itself from the game as it enters play (LSJ 20091216). */
    @Test
    void grotesqueWithNoLocation() {
        Scenario s = Scenario.table("Anna", "Bob");
        int g = s.card("Anna", "Grotesque", Zone.UNCONTROLLED);
        s.c(g).counters = 5;
        s.turn("Anna", Phase.INFLUENCE).run("Anna: move Grotesque to the ready region");
        assertEquals(Zone.REMOVED, s.c(g).zone(), log(s));
    }
}
