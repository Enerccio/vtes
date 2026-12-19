package com.github.enerccio.vtes.engine;

import org.junit.jupiter.api.Test;

import static com.github.enerccio.vtes.engine.DeckRulingsTest.asked;
import static com.github.enerccio.vtes.engine.DeckRulingsTest.log;
import static com.github.enerccio.vtes.engine.DeckRulingsTest.offered;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Scenarios for the rulings of Sabbat V5's cards. */
class SabbatV5RulingsTest {

    /** Hedonism [pre]: no Psyche! before its combat, which is waiting (LSJ 20021121, ANK 20250613). */
    @Test
    void hedonismNoPsycheBeforeItsCombat() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Tamoszius", 5);
        s.hand("Anna", "Psyche!");
        int m = s.ready("Anna", "Massimo Falconi", 4);
        s.c(m).sect = "Sabbat";
        s.c(m).path = "Cathari";
        s.hand("Anna", "Hedonism");
        s.ready("Bob", "Ayelech", 7);
        s.ready("Bob", "Trevon Parker", 6);
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius bleeds Bob", "Bob: Ayelech blocks",
                "Anna: play Hedonism [pre] with Massimo Falconi", "Bob: Trevon Parker blocks");
        assertTrue(log(s).contains("combat: Tamoszius and Trevon Parker"), log(s));
        assertFalse(offered(s, "Anna", "Psyche! [CEL]"), asked(s));
        assertTrue(log(s).contains("combat: Massimo Falconi and Ayelech"), log(s));
    }

    /** Hunting the Quarry [cel]: no "combat would end" effect after it, Telepathic Tracking's new round (ANK 20191219). */
    @Test
    void huntingTheQuarryNoWouldEndAfter() {
        Scenario s = Scenario.table("Anna", "Bob");
        int k = s.ready("Anna", "Klaus Konrecht", 8);
        s.c(k).path = "Caine";
        s.hand("Anna", "Hunting the Quarry");
        s.ready("Bob", "Ayelech", 7);
        s.hand("Bob", "Telepathic Tracking");
        s.turn("Anna", Phase.MINION).run("Anna: Klaus Konrecht bleeds Bob", "Bob: Ayelech blocks",
                "Anna: play Hunting the Quarry [cel]");
        assertFalse(offered(s, "Bob", "Telepathic Tracking [AUS]"), asked(s));

        Scenario t = Scenario.table("Anna", "Bob");
        int l = t.ready("Anna", "Klaus Konrecht", 8);
        t.c(l).path = "Caine";
        t.ready("Bob", "Ayelech", 7);
        t.hand("Bob", "Telepathic Tracking");
        t.turn("Anna", Phase.MINION).run("Anna: Klaus Konrecht bleeds Bob", "Bob: Ayelech blocks");
        assertTrue(offered(t, "Bob", "Telepathic Tracking [AUS]"), asked(t));
    }

    /** Kiss of Cathari [PRE]: a dodged strike stuns nobody (LSJ 20070124). */
    @Test
    void kissOfCathariDodged() {
        Scenario s = Scenario.table("Anna", "Bob");
        int k = s.ready("Anna", "Klaus Konrecht", 8);
        s.c(k).path = "Cathari";
        s.hand("Anna", "Kiss of Cathari");
        int a = s.ready("Bob", "Ayelech", 7);
        s.hand("Bob", "Dodge");
        s.turn("Anna", Phase.MINION).run("Anna: Klaus Konrecht bleeds Bob", "Bob: Ayelech blocks",
                "Anna: strike with Kiss of Cathari [PRE]", "Bob: strike with Dodge");
        assertTrue(log(s).contains("combat ends"), log(s));
        assertFalse(s.g.lasting.stream().anyMatch(e -> e.toString().contains("next_unlock")), log(s));
        assertTrue(s.c(a).locked, "the block's lock only: " + log(s));
    }

    /** Věnceslava gains 1 pool after her action burned the prey's pool; not when her controller is ousted by it (ANK 20220808). */
    @Test
    void venceslavaNotWhenOusted() {
        Scenario s = Scenario.table("Anna", "Bob", "Carl");
        AnarchsTest.put(s, "Anna", 201776, Zone.READY, 9);
        s.hand("Anna", "Kine Resources Contested");
        s.ready("Bob", "Ayelech", 7);
        s.ready("Carl", "Tamoszius", 5);
        s.turn("Anna", Phase.MINION).run("Anna: Věnceslava, The Implacable plays Kine Resources Contested",
                "Anna: 1 point to Bob", "Anna: 1 point to Bob", "Anna: 1 point to Bob", "Anna: 1 point to Carl",
                "Anna: Věnceslava, The Implacable: 2 votes for", "Anna: use Věnceslava");
        assertTrue(log(s).contains("Anna gains 1 pool"), log(s));

        Scenario t = Scenario.table("Anna", "Bob", "Carl");
        AnarchsTest.put(t, "Anna", 201776, Zone.READY, 9);
        t.pool("Anna", 2);
        t.hand("Anna", "Kine Resources Contested");
        t.ready("Bob", "Ayelech", 7);
        t.ready("Carl", "Tamoszius", 5);
        t.turn("Anna", Phase.MINION).run("Anna: Věnceslava, The Implacable plays Kine Resources Contested",
                "Anna: 1 point to Bob", "Anna: 1 point to Bob", "Anna: 1 point to Anna", "Anna: 1 point to Anna",
                "Anna: Věnceslava, The Implacable: 2 votes for");
        assertTrue(t.g.player(t.seat("Anna")).ousted, log(t));
        assertFalse(log(t).contains("Anna gains 1 pool"), log(t));
        assertFalse(offered(t, "Anna", "use Věnceslava"), asked(t));
    }
}
