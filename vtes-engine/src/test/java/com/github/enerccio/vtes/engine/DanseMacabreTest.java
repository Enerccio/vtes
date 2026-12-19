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

/** Danse Macabre (2013): every card runs, a scenario for each kernel piece it brought. */
class DanseMacabreTest {

    static List<Card> dm() {
        CardDatabase db = CardDatabase.load(Path.of(System.getProperty("vtes.root", "..")));
        return db.all().stream().filter(c -> c.inSet("DM")).toList();
    }

    @Test
    void everyDanseMacabreCardRuns() {
        assertEquals(List.of(), problems(dm()));
    }

    /** Gerald FitzGerald makes a younger untitled Sabbat vampire Black Hand, for the rest of the game. */
    @Test
    void geraldFitzGeraldMakesBlackHand() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Gerald FitzGerald", 5);
        int aaron = s.ready("Anna", "Aaron Bathurst", 3);
        assertFalse(s.g.blackHand(aaron));
        s.turn("Anna", Phase.UNLOCK).run("Anna: use Gerald FitzGerald \"black hand\"", "Anna: Aaron Bathurst");
        assertTrue(s.g.blackHand(aaron), log(s));
    }

    /** Esprit de Corps [POT][PRE]: burned to cancel an action card requiring Presence that targets a card you control. */
    @Test
    void espritDeCorpsCancelsAPresenceActionAtYou() {
        Scenario s = Scenario.table("Anna", "Bob");
        int a = s.ready("Anna", "Ayelech", 3);
        int esprit = s.card("Anna", "Esprit de Corps", Zone.IN_PLAY);
        s.c(esprit).kinds.put("superior", 1);
        s.ready("Bob", "Tamoszius", 4);
        s.hand("Bob", "Mind Numb");
        s.turn("Bob", Phase.MINION).run("Bob: Tamoszius plays Mind Numb [pre]", "Bob: Anna", "Bob: Ayelech",
                "Anna: use Esprit de Corps \"cancel\"");
        assertTrue(log(s).contains("Mind Numb is cancelled"), log(s));
        assertFalse(s.c(a).locked, log(s));
        assertEquals(Zone.ASH_HEAP, s.c(esprit).zone(), log(s));
    }

    /** Public Vilification: 3 of the chosen vampire's blood allocated among other vampires, moved if it passes. */
    @Test
    void publicVilificationMovesTheBlood() {
        Scenario s = Scenario.table("Anna", "Bob");
        int aeron = s.ready("Anna", "Aeron", 4);
        int t = s.ready("Bob", "Tamoszius", 5);
        s.hand("Anna", "Public Vilification");
        s.turn("Anna", Phase.MINION).run("Anna: Aeron plays Public Vilification", "Anna: Tamoszius", "Anna: 1 point to Aeron",
                "Anna: 1 point to Aeron", "Anna: 1 point to Aeron", "Anna: Aeron: 2 votes for");
        assertEquals(7, s.c(aeron).counters, log(s));
        assertEquals(2, s.c(t).counters, log(s));
    }
}
