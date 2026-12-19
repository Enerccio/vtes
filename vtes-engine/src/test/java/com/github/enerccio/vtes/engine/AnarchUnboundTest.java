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

/** Anarch Unbound (2014): every card runs, a scenario for each kernel piece it brought. */
class AnarchUnboundTest {

    static List<Card> anarchUnbound() {
        CardDatabase db = CardDatabase.load(Path.of(System.getProperty("vtes.root", "..")));
        return db.all().stream().filter(c -> c.inSet("AU")).toList();
    }

    @Test
    void everyAnarchUnboundCardRuns() {
        assertEquals(List.of(), problems(anarchUnbound()));
    }

    /** Become Anarch (the basic action): +1 stealth, 2 blood; Hackerspace gains a counter. */
    @Test
    void becomeAnarch() {
        Scenario s = Scenario.table("Anna", "Bob");
        int t = s.ready("Anna", "Tamoszius", 3);
        int hs = s.card("Anna", "Hackerspace", Zone.IN_PLAY);
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius becomes Anarch");
        assertEquals("Anarch", s.g.sect(t), log(s));
        assertEquals(1, s.c(t).counters, log(s));
        assertEquals(1, s.c(hs).counters, log(s));
    }

    /** Become Anarch costs 1 blood when you control another ready Anarch. */
    @Test
    void becomeAnarchCostsOneWithAnotherAnarch() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Ariane", 3);
        int t = s.ready("Anna", "Tamoszius", 3);
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius becomes Anarch");
        assertEquals(2, s.c(t).counters, log(s));
    }

    /** Brunhilde: the action to become Anarch costs your vampires no blood. */
    @Test
    void brunhildeMakesItFree() {
        Scenario s = Scenario.table("Anna", "Bob");
        int b = s.g.newCard(200224, s.seat("Anna"), Zone.READY);
        s.c(b).counters = 5;
        int t = s.ready("Anna", "Tamoszius", 3);
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius becomes Anarch");
        assertEquals("Anarch", s.g.sect(t), log(s));
        assertEquals(3, s.c(t).counters, log(s));
    }

    /** Field Training with Salvador Garcia ready: free; the attached vampire is Anarch with +1 level of the Discipline. */
    @Test
    void fieldTrainingWithSalvador() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Salvador Garcia", 4);
        int t = s.ready("Anna", "Tamoszius", 3);
        s.c(t).sect = "Anarch";
        int r = s.ready("Anna", "Rosalina Cortez", 2);
        s.hand("Anna", "Field Training");
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius plays Field Training", "Anna: Rosalina Cortez", "Anna: Celerity");
        assertEquals(3, s.c(t).counters, log(s));
        assertEquals("Anarch", s.g.sect(r), log(s));
        assertTrue(s.g.has(r, new com.github.enerccio.vtes.cards.DisciplineLevel(com.github.enerccio.vtes.cards.Discipline.CELERITY, false)), log(s));
    }

    /** Eat the Rich: burning the Edge is worth 2 votes; titled vampires get -1 vote; a Methuselah with a titled vampire burns 4. */
    @Test
    void eatTheRich() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Ariane", 3);
        s.ready("Bob", "Ayelech", 3);
        s.edge("Anna");
        s.hand("Anna", "Eat the Rich");
        int pool = s.g.player(1).pool;
        s.turn("Anna", Phase.MINION).run("Anna: Ariane plays Eat the Rich", "Bob: no block", "Anna: choose Bob", "Anna: done choosing",
                "Anna: burn the Edge: 1 vote for", "Bob: Ayelech: 1 vote against");
        assertEquals(pool - 4, s.g.player(1).pool, log(s));
    }
}
