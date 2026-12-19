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

/** Anthology (2017): every card runs, a scenario for each kernel piece it brought. */
class AnthologyTest {

    static List<Card> anthology() {
        CardDatabase db = CardDatabase.load(Path.of(System.getProperty("vtes.root", "..")));
        return db.all().stream().filter(c -> c.inSet("Anthology")).toList();
    }

    @Test
    void everyAnthologyCardRuns() {
        assertEquals(List.of(), problems(anthology()));
    }

    /** Styles Margs: a blood hunt on him gets +2 votes for. */
    @Test
    void stylesMargsBloodHunt() {
        Scenario s = Scenario.table("Anna", "Bob");
        int st = s.ready("Anna", "Styles Margs", 3);
        s.torpor("Bob", "Trevon Parker", 1);
        s.turn("Anna", Phase.MINION).run("Anna: Styles Margs diablerises Trevon Parker");
        assertEquals(Zone.ASH_HEAP, s.c(st).zone(), log(s));
    }

    /** The Line: locked to reduce an action card's cost by 1 blood. */
    @Test
    void theLineReducesTheCost() {
        Scenario s = Scenario.table("Anna", "Bob");
        int t = s.ready("Anna", "Tamoszius", 3);
        s.card("Anna", "Line, The", Zone.IN_PLAY);
        s.ready("Bob", "Brandon Grime", 4);
        s.hand("Anna", "Mind Numb");
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius plays Mind Numb [pre]", "Anna: Bob", "Anna: Brandon Grime", "Bob: no block",
                "Anna: use Line, The \"reduce cost\"");
        assertEquals(3, s.c(t).counters, log(s));
    }

    /** Vivienne Géroux: vampires you control get -1 stealth during political actions. */
    @Test
    void vivienneSlowsPolitics() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.card("Anna", "Vivienne Géroux", Zone.READY);
        int t = s.ready("Anna", "Ariane", 3);
        s.ready("Bob", "Brandon Grime", 4);
        s.hand("Anna", "Kine Resources Contested");
        s.turn("Anna", Phase.MINION).run("Anna: Ariane plays Kine Resources Contested", "Bob: Brandon Grime blocks");
        assertTrue(log(s).contains("Ariane is blocked by Brandon Grime"), "0 stealth against 0 intercept: " + log(s));
        assertEquals(Zone.READY, s.c(t).zone(), log(s));
    }
}
