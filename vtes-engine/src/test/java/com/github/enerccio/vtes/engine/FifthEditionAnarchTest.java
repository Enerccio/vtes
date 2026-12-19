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

/** Fifth Edition: Anarch (2021), its four precons and the promos of 2021: every card runs, a scenario for each piece. */
class FifthEditionAnarchTest {

    static List<Card> fifthEditionAnarch() {
        CardDatabase db = CardDatabase.load(Path.of(System.getProperty("vtes.root", "..")));
        return db.all().stream().filter(c -> c.inSet("V5A") || c.sets().stream().anyMatch(p -> p.startsWith("Promo-2021"))).toList();
    }

    @Test
    void everyFifthEditionAnarchCardRuns() {
        assertEquals(List.of(), problems(fifthEditionAnarch()));
    }

    /** Elen Kamjian must bleed with +1 bleed while her Methuselah controls a locked minion. */
    @Test
    void elenMustBleed() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Elen Kamjian", 4);
        int l = s.ready("Anna", "Lauren", 3);
        s.c(l).locked = true;
        s.turn("Anna", Phase.MINION);
        assertTrue(s.labels().contains("Elen Kamjian bleeds Bob"), s.labels().toString());
        assertFalse(s.labels().stream().anyMatch(o -> o.startsWith("Elen Kamjian hunts")), s.labels().toString());
        int before = s.pool("Bob");
        s.run("Anna: Elen Kamjian bleeds Bob");
        assertEquals(before - 2, s.pool("Bob"), log(s));
    }

    /** Fiorenza Savona: the Edge burned for a vote and a political action card discarded for one are worth 2 each. */
    @Test
    void fiorenzaVotesMore() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Tamoszius", 3);
        s.ready("Bob", "Fiorenza Savona", 7);
        s.hand("Anna", "Kine Resources Contested");
        s.hand("Bob", "Parity Shift");
        s.edge("Bob");
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius plays Kine Resources Contested", "Bob: no block",
                "Anna: 1 point to Bob", "Anna: 1 point to Bob", "Anna: 1 point to Bob", "Anna: 1 point to Anna",
                "Anna: Kine Resources Contested: 1 vote for", "Bob: burn the Edge: 1 vote against",
                "Bob: discard Parity Shift: 1 vote against");
        assertTrue(s.g.log().contains("the referendum fails, 1 to 4"), log(s));
    }
}
