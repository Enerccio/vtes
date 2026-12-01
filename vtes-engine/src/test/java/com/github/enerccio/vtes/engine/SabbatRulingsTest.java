package com.github.enerccio.vtes.engine;

import com.github.enerccio.vtes.cards.Discipline;
import com.github.enerccio.vtes.cards.DisciplineLevel;
import org.junit.jupiter.api.Test;

import static com.github.enerccio.vtes.engine.AnarchsRulingsTest.offered;
import static com.github.enerccio.vtes.engine.DeckRulingsTest.log;
import static com.github.enerccio.vtes.engine.FinalNightsRulingsTest.asked;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The rulings of the Sabbat cards (1996) that no other scenario covers, one scenario each. */
class SabbatRulingsTest {

    /** Rex, The Necronomist: a card of two types is of the type it is played as, so Plasmic Form [vic] costs him no more (PIB 20150924-2). */
    @Test
    void rexPaysForTheTypePlayedAs() {
        Scenario s = Scenario.table("Anna", "Bob");
        int rex = s.ready("Anna", "Rex, The Necronomist", 3);
        s.ready("Bob", "Kathy Glens", 4);
        s.hand("Anna", "Plasmic Form");
        s.turn("Anna", Phase.MINION).run("Anna: Rex, The Necronomist bleeds Bob", "Bob: Kathy Glens blocks",
                "Anna: play Plasmic Form [vic]");
        assertTrue(log(s).contains("Plasmic Form"), log(s) + asked(s));
        assertEquals(2, s.c(rex).counters, log(s));
    }

    /** Changeling Skin Mask: the superior Obfuscate is not optional (RTR 19980707). */
    @Test
    void changelingSkinMaskObfuscate() {
        Scenario s = Scenario.table("Anna", "Bob");
        int kathy = s.ready("Anna", "Kathy Glens", 4);
        s.on("Anna", "Changeling Skin Mask", kathy);
        assertTrue(s.g.has(kathy, new DisciplineLevel(Discipline.OBFUSCATE, true)), log(s));
    }

    /** Angelica, The Canonicus: once each action, and she may get more intercept than she needs (LSJ 20010111). */
    @Test
    void angelicaOnceEachAction() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Kathy Glens", 4);
        s.ready("Bob", "Angelica, The Canonicus", 6);
        s.hand("Anna", ".44 Magnum");
        s.hand("Bob", "Sudden Reversal", "Sudden Reversal", "Sudden Reversal");
        s.turn("Anna", Phase.MINION).run("Anna: Kathy Glens equips with .44 Magnum", "Bob: Angelica, The Canonicus blocks",
                "Bob: use Angelica, The Canonicus \"intercept\"", "Bob: discard, discard, discard",
                "Bob: Sudden Reversal", "Bob: Sudden Reversal", "Bob: Sudden Reversal");
        assertTrue(log(s).contains("is blocked by Angelica, The Canonicus"), log(s) + asked(s) + FinalNightsRulingsTest.pendingLabels(s));
        assertEquals(1, s.asked.stream().filter(q -> q.options().stream()
                .anyMatch(o -> o.label().contains("\"intercept\""))).count(), asked(s));
    }

    /** Matteus, Flesh Sculptor: his intercept may be used again in the same action (ANK 20180307-2). */
    @Test
    void matteusInterceptAgain() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Alvaro, The Scion of Angelica", 6);
        s.ready("Bob", "Matteus, Flesh Sculptor", 6);
        s.hand("Anna", "Kine Resources Contested", "Shadow Play");
        s.turn("Anna", Phase.MINION).run("Anna: Alvaro, The Scion of Angelica plays Kine Resources Contested",
                "Bob: Matteus, Flesh Sculptor blocks", "Bob: use Matteus, Flesh Sculptor \"intercept\"",
                "Anna: play Shadow Play [OBT]", "Bob: use Matteus, Flesh Sculptor \"intercept\"",
                "Bob: use Matteus, Flesh Sculptor \"intercept\"");
        assertTrue(log(s).contains("is blocked by Matteus, Flesh Sculptor"), log(s) + asked(s));
        assertEquals(3, s.g.log.stream().filter(l -> l.startsWith("Matteus, Flesh Sculptor burns 1 blood (Matteus")).count(), log(s));
    }

    /** Enchanted Marionette: its bleed and stealth are not optional (RTR 19980707). */
    @Test
    void enchantedMarionetteNotOptional() {
        Scenario s = Scenario.table("Anna", "Bob");
        int apache = s.ready("Anna", "Apache Jones", 4);
        s.on("Anna", "Enchanted Marionette", apache);
        assertEquals(2, s.g.bleedAmount(apache), log(s));
    }

    /** Succubus may steal from a vampire with no blood (RTR 20010711). */
    @Test
    void succubusOnAnEmptyVampire() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Succubus", 2);
        s.ready("Bob", "Kathy Glens", 0);
        s.turn("Anna", Phase.MINION).run();
        assertTrue(FinalNightsRulingsTest.pending(s, "Succubus action: steal"), FinalNightsRulingsTest.pendingLabels(s));
    }

    /** Call the Lamprey [OBT] may be played against a vampire with no blood (RTR 20010711). */
    @Test
    void callTheLampreyOnAnEmptyVampire() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Alvaro, The Scion of Angelica", 6);
        s.ready("Bob", "Kathy Glens", 0);
        s.hand("Anna", "Call the Lamprey");
        s.turn("Anna", Phase.MINION).run("Anna: Alvaro, The Scion of Angelica bleeds Bob", "Bob: Kathy Glens blocks");
        assertTrue(offered(s, "Anna", "Call the Lamprey [OBT]"), asked(s) + log(s));
    }

    /** Jimmy Dunn can be influenced out while you control one: the first is burned (RTR 20180303). */
    @Test
    void jimmyDunnInfluencedOut() {
        Scenario s = Scenario.table("Anna", "Bob");
        int first = s.ready("Anna", "Jimmy Dunn", 2);
        int second = s.card("Anna", "Jimmy Dunn", Zone.UNCONTROLLED);
        s.c(second).counters = s.g.capacity(second);
        s.turn("Anna", Phase.INFLUENCE).run("Anna: move Jimmy Dunn to the ready region");
        assertEquals(Zone.READY, s.c(second).zone(), log(s));
        assertEquals(Zone.ASH_HEAP, s.c(first).zone(), log(s));
    }

    /** Bloodbath: no additional vote for a vampire who has a title (LSJ 19970224). */
    @Test
    void bloodbathOnlyUntitled() {
        Scenario s = Scenario.table("Anna", "Bob");
        int guido = s.ready("Anna", "Guido Lucciano", 5);
        int alvaro = s.ready("Anna", "Alvaro, The Scion of Angelica", 6);
        int titled = s.g.votes(alvaro);
        s.on("Anna", "Bloodbath", guido);
        s.on("Anna", "Bloodbath", alvaro);
        assertEquals(1, s.g.votes(guido), log(s));
        assertEquals(titled, s.g.votes(alvaro), log(s));
    }

    /** Legacy of Pander: copies in play give a non-titled Pander 1 vote in all (LSJ 20010819, PIB 20130723). */
    @Test
    void legacyOfPanderCopiesDontAdd() {
        Scenario s = Scenario.table("Anna", "Bob");
        int amelia = s.ready("Anna", "Amelia", 4);
        s.card("Anna", "Legacy of Pander", Zone.IN_PLAY);
        s.card("Bob", "Legacy of Pander", Zone.IN_PLAY);
        assertEquals(1, s.g.votes(amelia), log(s));
    }

    /** Powerbase: New York: its controller's own vampires can't take the action to steal its blood (RTR 19980928). */
    @Test
    void powerbaseNewYorkNotByItsController() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Guido Lucciano", 5);
        s.ready("Bob", "Lord Vauxhall", 7);
        int nyc = s.card("Anna", "Powerbase: New York", Zone.IN_PLAY);
        s.c(nyc).counters = 3;
        s.turn("Anna", Phase.MINION).run();
        assertFalse(FinalNightsRulingsTest.pending(s, "Guido Lucciano others Powerbase: New York"), FinalNightsRulingsTest.pendingLabels(s));

        Scenario t = Scenario.table("Anna", "Bob");
        t.ready("Anna", "Guido Lucciano", 5);
        t.ready("Bob", "Lord Vauxhall", 7);
        nyc = t.card("Bob", "Powerbase: New York", Zone.IN_PLAY);
        t.c(nyc).counters = 3;
        t.turn("Anna", Phase.MINION).run();
        assertTrue(FinalNightsRulingsTest.pending(t, "Guido Lucciano others Powerbase: New York"), FinalNightsRulingsTest.pendingLabels(t));
    }
}
