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

/** New Blood (2022), its five precons: every card runs, a scenario for each new vampire. */
class NewBloodTest {

    static List<Card> newBlood() {
        CardDatabase db = CardDatabase.load(Path.of(System.getProperty("vtes.root", "..")));
        return db.all().stream().filter(c -> c.inSet("NB")).toList();
    }

    @Test
    void everyNewBloodCardRuns() {
        assertEquals(List.of(), problems(newBlood()));
    }

    /** Jason "Son" Newberry gets +2 votes when he casts his votes against a blood hunt. */
    @Test
    void jasonVotesAgainstABloodHunt() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.torpor("Anna", "Ayelech", 4);
        int trevon = s.ready("Bob", "Trevon Parker", 3);
        s.on("Bob", "Sport Bike", trevon);
        s.ready("Bob", "Jason \"Son\" Newberry", 7);
        s.hand("Anna", "Kine Resources Contested");
        s.turn("Anna", Phase.MINION).run("Anna: Ayelech leaves torpor", "Bob: Trevon Parker blocks",
                "Bob: Trevon Parker diablerises Ayelech", "Anna: discard Kine Resources Contested: 1 vote for",
                "Bob: Jason \"Son\" Newberry: 1 vote against");
        assertTrue(log(s).contains("the referendum fails, 1 to 3"), log(s));
        assertEquals(Zone.READY, s.c(trevon).zone());
    }

    /** Kevin Jackson and a Brujah in combat both get +1 strength. */
    @Test
    void kevinAndABrujahHitHarder() {
        Scenario s = Scenario.table("Anna", "Bob");
        int anvil = s.ready("Anna", "Anvil", 4);
        int kevin = s.ready("Bob", "Kevin Jackson", 4);
        s.turn("Anna", Phase.MINION).run("Anna: Anvil bleeds Bob", "Bob: Kevin Jackson blocks");
        assertEquals(2, s.c(anvil).counters(), log(s));
        assertEquals(2, s.c(kevin).counters(), log(s));
    }
}
