package com.github.enerccio.vtes.engine;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Political actions and referendums (Rulebook pp. 22, 27-28; polling order ENGINE-CONV-001). */
class PoliticsTest {

    static String log(Scenario s) {
        return String.join("\n", s.g.log());
    }

    /**
     * Kine Resources Contested: the terms are chosen after the action succeeds (p. 27); 4 points among two or more
     * Methuselahs, so the last point must go to a second one. The calling card is its caller's 1 vote (p. 28).
     */
    @Test
    void kineResourcesContested() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Tamoszius", 3);
        s.ready("Bob", "Lauren", 3);
        s.hand("Anna", "Kine Resources Contested");
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius plays Kine Resources Contested", "Bob: no block",
                "Anna: 1 point to Bob", "Anna: 1 point to Bob", "Anna: 1 point to Bob");
        assertEquals(List.of("1 point to Anna"), s.labels(), "two or more Methuselahs");
        s.run("Anna: 1 point to Anna", "Anna: Kine Resources Contested: 1 vote for");
        assertTrue(s.g.log().contains("the referendum passes, 1 to 0"), log(s));
        assertEquals(27, s.pool("Bob"));
        assertEquals(29, s.pool("Anna"));
        assertEquals(1, s.asked("Anna", "action.block").size() + s.asked("Bob", "action.block").size());
    }

    /** Ties fail (p. 28). The Edge burned for 1 vote goes back to the central area (p. 28). */
    @Test
    void tieFailsAndEdgeVote() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Tamoszius", 3);
        s.hand("Anna", "Kine Resources Contested");
        s.edge("Bob");
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius plays Kine Resources Contested",
                "Anna: 1 point to Bob", "Anna: 1 point to Bob", "Anna: 1 point to Bob", "Anna: 1 point to Anna",
                "Anna: Kine Resources Contested: 1 vote for", "Bob: burn the Edge: 1 vote against");
        assertTrue(s.g.log().contains("the referendum fails, 1 to 1"), log(s));
        assertEquals(30, s.pool("Bob"));
        assertEquals(null, s.edge());
    }

    /**
     * Each Methuselah may discard one political action card from hand for 1 vote, burned without regard to its text
     * and replaced (p. 28); the caller may not, the calling card being their vote (FAQ p. 46).
     */
    @Test
    void politicalCardForAVote() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Tamoszius", 3);
        s.hand("Anna", "Kine Resources Contested", "Parity Shift");
        int parity = s.card("Bob", "Parity Shift", Zone.HAND);
        s.library("Bob", "Bonding");
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius plays Kine Resources Contested",
                "Anna: 1 point to Bob", "Anna: 1 point to Bob", "Anna: 1 point to Bob", "Anna: 1 point to Anna",
                "Anna: Kine Resources Contested: 1 vote for", "Bob: discard Parity Shift: 1 vote against");
        assertTrue(s.g.log().contains("the referendum fails, 1 to 1"), log(s));
        assertEquals(Zone.ASH_HEAP, s.c(parity).zone());
        assertEquals(1, s.g.player(1).cards(Zone.HAND).size(), "replaced");
        assertTrue(s.asked("Anna", "referendum.polling").stream()
                .allMatch(q -> q.options().stream().noneMatch(o -> o.label().startsWith("discard"))));
    }

    /**
     * Toreador Justicar: in this referendum each ready Toreador gets +1 vote; a ready prince has 2 votes (p. 28).
     * Passed, the card goes on the chosen Toreador as the justicar title: 3 votes from then on.
     */
    @Test
    void toreadorJusticar() {
        Scenario s = Scenario.table("Anna", "Bob");
        int tamoszius = s.ready("Anna", "Tamoszius", 3);
        s.ready("Anna", "Bret Stryker", 3);
        s.ready("Bob", "Ayelech", 3);
        int justicar = s.card("Anna", "Toreador Justicar", Zone.HAND);
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius plays Toreador Justicar", "Bob: no block", "Anna: Tamoszius",
                "Anna: Tamoszius: 1 vote for", "Anna: Bret Stryker: 1 vote for", "Bob: Ayelech: 2 votes against",
                "Anna: Toreador Justicar: 1 vote for");
        assertTrue(s.g.log().contains("the referendum passes, 3 to 2"), log(s));
        assertEquals(tamoszius, s.c(justicar).host());
        assertEquals("justicar", s.g.title(tamoszius));
        assertEquals(3, s.g.votes(tamoszius));
    }

    /** Bewitching Oration [pre], an action modifier usable during polling: +2 votes for the acting vampire. */
    @Test
    void bewitchingOration() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Tamoszius", 3);
        s.ready("Bob", "Ayelech", 3);
        s.hand("Anna", "Kine Resources Contested", "Bewitching Oration");
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius plays Kine Resources Contested", "Bob: no block",
                "Anna: 1 point to Bob", "Anna: 1 point to Bob", "Anna: 1 point to Bob", "Anna: 1 point to Anna",
                "Anna: play Bewitching Oration [pre] with Tamoszius", "Anna: Tamoszius: 2 votes for",
                "Anna: Kine Resources Contested: 1 vote for", "Bob: Ayelech: 2 votes against");
        assertTrue(s.g.log().contains("the referendum passes, 3 to 2"), log(s));
    }

    /**
     * Scalpel Tongue [cel][pre], a reaction in polling: the chosen vampire who cast votes is locked and abstains, its
     * votes cancelled. Parity Shift needs a prince or justicar and moves 3 pool from a richer Methuselah.
     */
    @Test
    void scalpelTongueAgainstParityShift() {
        Scenario s = Scenario.table("Anna", "Bob");
        int ayelech = s.ready("Anna", "Ayelech", 3);
        int tamoszius = s.ready("Bob", "Tamoszius", 3);
        s.pool("Anna", 20);
        s.hand("Anna", "Parity Shift");
        s.hand("Bob", "Scalpel Tongue");
        s.turn("Anna", Phase.MINION).run("Anna: Ayelech plays Parity Shift", "Bob: no block", "Anna: Bob",
                "Anna: 1 point to Anna", "Anna: 1 point to Anna", "Anna: 1 point to Anna",
                "Anna: Ayelech: 2 votes for", "Bob: play Scalpel Tongue [cel][pre] with Tamoszius", "Bob: Ayelech",
                "Anna: Parity Shift: 1 vote for");
        assertTrue(s.g.log().contains("Ayelech abstains"), log(s));
        assertTrue(s.g.log().contains("the referendum passes, 1 to 0"), log(s));
        assertEquals(23, s.pool("Anna"));
        assertEquals(27, s.pool("Bob"));
        assertEquals(2, s.c(tamoszius).counters());
        assertTrue(s.c(ayelech).locked());
        assertTrue(s.asked("Anna", "referendum.polling").stream().skip(1)
                .noneMatch(q -> q.options().stream().anyMatch(o -> o.label().startsWith("Ayelech"))), "abstained");
    }

    /** Consanguineous Boon: each Methuselah gains 1 pool for each vampire of the chosen clan they control. */
    @Test
    void consanguineousBoon() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Tamoszius", 3);
        s.ready("Anna", "Bret Stryker", 3);
        s.ready("Bob", "Min-seo", 3);
        s.ready("Bob", "Lauren", 3);
        s.hand("Anna", "Consanguineous Boon");
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius plays Consanguineous Boon", "Bob: no block", "Anna: Toreador",
                "Anna: Consanguineous Boon: 1 vote for");
        assertEquals(32, s.pool("Anna"));
        assertEquals(31, s.pool("Bob"));
    }

    /** Voter Captivation [pre], after resolution of a passed referendum: 1 blood for each vote of the margin. */
    @Test
    void voterCaptivation() {
        Scenario s = Scenario.table("Anna", "Bob");
        int tamoszius = s.ready("Anna", "Tamoszius", 1);
        s.hand("Anna", "Kine Resources Contested", "Voter Captivation");
        s.edge("Anna");
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius plays Kine Resources Contested",
                "Anna: 1 point to Bob", "Anna: 1 point to Bob", "Anna: 1 point to Bob", "Anna: 1 point to Anna",
                "Anna: Kine Resources Contested: 1 vote for", "Anna: burn the Edge: 1 vote for",
                "Anna: play Voter Captivation [pre] with Tamoszius");
        assertTrue(s.g.log().contains("the referendum passes, 2 to 0"), log(s));
        assertEquals(3, s.c(tamoszius).counters());
        assertEquals(1, s.asked("Anna", "action.after").size());
    }

    /** Elysium: lock it during polling for +1 vote to each titled Camarilla vampire you control. */
    @Test
    void elysium() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Tamoszius", 3);
        s.ready("Anna", "Ayelech", 3);
        int elysium = s.card("Anna", "Elysium: The Palace of Versailles", Zone.IN_PLAY);
        s.ready("Bob", "Catalina Vega", 3);
        s.ready("Bob", "Chrysanthemum", 3);
        s.hand("Anna", "Kine Resources Contested");
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius plays Kine Resources Contested", "Bob: no block",
                "Anna: 1 point to Bob", "Anna: 1 point to Bob", "Anna: 1 point to Bob", "Anna: 1 point to Anna",
                "Anna: use Elysium", "Anna: Ayelech: 3 votes for",
                "Bob: Catalina Vega: 2 votes against", "Bob: Chrysanthemum: 1 vote against");
        assertTrue(s.g.log().contains("the referendum fails, 3 to 3"), log(s));
        assertTrue(s.c(elysium).locked());
        assertFalse(s.asked("Anna", "referendum.polling").getLast().options().stream()
                .anyMatch(o -> o.label().startsWith("Tamoszius")), "untitled: no votes");
    }
}
