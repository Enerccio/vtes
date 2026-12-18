package com.github.enerccio.vtes.engine;

import com.github.enerccio.vtes.cards.Discipline;
import com.github.enerccio.vtes.cards.DisciplineLevel;
import org.junit.jupiter.api.Test;

import static com.github.enerccio.vtes.engine.DeckRulingsTest.log;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The rulings of Twilight Rebellion's cards, and the earlier rulings that waited for them. */
class TwilightRebellionRulingsTest {

    private static boolean offered(Scenario s, String text) {
        return s.asked.stream().anyMatch(q -> q.options().stream().anyMatch(o -> o.label().contains(text)));
    }

    /** Walks-With-Might: only the master cards of his controller cost more (LSJ 20081124-1). */
    @Test
    void walksWithMightOnlyHisController() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Anita Wainwright", 3);
        s.card("Anna", "Walks-With-Might", Zone.READY);
        s.ready("Bob", "Brandon Grime", 3);
        s.hand("Bob", "Smiling Jack, The Anarch");
        int pool = s.pool("Bob");
        s.turn("Bob", Phase.MASTER).run("Bob: play Smiling Jack, The Anarch");
        assertEquals(pool, s.pool("Bob"), log(s));
    }

    /** Power of One [pre]: only during a bleed action (ANK 20171023). */
    @Test
    void powerOfOnePreOnlyOnABleed() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Brandon Grime", 2);
        s.hand("Anna", "Power of One");
        s.turn("Anna", Phase.MINION).until("Anna: Brandon Grime hunts");
        s.run();
        assertFalse(offered(s, "Power of One"), log(s));
    }

    /** Power of One [pot]: a limited bleed modifier can be played before or after it (LSJ 20100218). */
    @Test
    void powerOfOnePotWithALimitedModifier() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Adrino Manauara", 8);
        s.hand("Anna", "Bonding", "Power of One");
        int pool = s.pool("Bob");
        s.turn("Anna", Phase.MINION).until("Anna: Adrino Manauara bleeds Bob");
        s.run("Anna: play Bonding [dom] with Adrino Manauara", "Anna: play Power of One [pot] with Adrino Manauara");
        assertEquals(pool - 3, s.pool("Bob"), log(s));
    }

    /** T.J.: he must be unlocked, with 2 blood, to cancel the referendum (ANK 20200508-2). */
    @Test
    void tjNeedsTwoBlood() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Arika", 11);
        s.ready("Bob", "T.J.", 1);
        s.hand("Anna", "Kine Resources Contested");
        s.turn("Anna", Phase.MINION).run("Anna: Arika plays Kine Resources Contested", "Bob: no block",
                "Anna: 1 point to Bob", "Anna: 1 point to Bob", "Anna: 1 point to Bob", "Anna: 1 point to Anna");
        assertFalse(offered(s, "use T.J."), log(s));

        Scenario t = Scenario.table("Anna", "Bob");
        t.ready("Anna", "Arika", 11);
        t.ready("Bob", "T.J.", 2);
        t.hand("Anna", "Kine Resources Contested");
        t.turn("Anna", Phase.MINION).run("Anna: Arika plays Kine Resources Contested", "Bob: no block",
                "Anna: 1 point to Bob", "Anna: 1 point to Bob", "Anna: 1 point to Bob", "Anna: 1 point to Anna",
                "Bob: use T.J.");
        assertTrue(t.g.log().stream().anyMatch(l -> l.contains("cancelled")), log(t));
    }

    /** Toby: his ability can be used while he is locked or in torpor (ANK 20220705). */
    @Test
    void tobyFromTorpor() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.torpor("Anna", "Toby", 2);
        s.ready("Anna", "Anita Wainwright", 3);
        int pool = s.pool("Bob");
        s.turn("Anna", Phase.MINION).run("Anna: Anita Wainwright bleeds Bob", "Anna: use Toby");
        assertEquals(pool - 2, s.pool("Bob"), log(s));
    }

    /** No Confidence: a vampire with two has no votes, is not titled and yields its title if it would contest (LSJ 20080602). */
    @Test
    void noConfidenceNotTitled() {
        Scenario s = Scenario.table("Anna", "Bob");
        int arika = s.ready("Bob", "Arika", 11);
        s.on("Anna", "No Confidence", arika);
        s.on("Anna", "No Confidence", arika);
        assertEquals(0, s.g.votes(arika));
        assertEquals(Boolean.FALSE, Eval.cardProperty(s.g, arika, "titled"), log(s));

        // a rival prince of the same city comes in: the vampire yields at once, without a contest
        int anson = s.ready("Bob", "Anson", 8);
        s.on("Anna", "No Confidence", anson);
        s.on("Anna", "No Confidence", anson);
        int casino = s.ready("Anna", "Casino Reeds", 9);
        s.turn("Anna", Phase.MASTER).run();
        assertEquals(null, s.g.title(anson), log(s));
        assertTrue(s.g.log().contains("Anson yields the title"), log(s));
        // Casino Reeds, left alone, acquires it in his controller's next unlock phase (p. 18)
        s.turn("Anna", Phase.UNLOCK).run();
        assertEquals("prince", s.g.title(casino), log(s));
    }

    /** Revolutionary Council: the Anarchs are chosen with the terms and count even if locked during the vote (LSJ 20081203). */
    @Test
    void revolutionaryCouncilCountsTheLockedAnarch() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Casey Snyder", 6);
        int anita = s.ready("Anna", "Anita Wainwright", 3);
        s.hand("Anna", "Revolutionary Council");
        int pool = s.pool("Bob");
        s.turn("Anna", Phase.MINION).run("Anna: Casey Snyder plays Revolutionary Council", "Anna: Anita Wainwright",
                "Anna: 1 point to Bob");
        s.until("Anna: 1 point to Bob");
        s.g.lock(anita);
        s.run("Anna: Casey Snyder: 2 votes for");
        assertEquals(pool - 2, s.pool("Bob"), log(s));
    }

    /** Treaty of Laibach: it can lower a level, a Follower of Set's Thaumaturgy to its Serpentis (LSJ 20080205). */
    @Test
    void treatyLowersALevel() {
        Scenario s = Scenario.table("Anna", "Bob");
        int sahira = s.ready("Anna", "Sahira Siraj", 4);
        s.on("Anna", "Thaumaturgy", sahira);
        DisciplineLevel tha = new DisciplineLevel(Discipline.THAUMATURGY, true);
        assertTrue(s.g.has(sahira, tha));
        s.card("Anna", "Treaty of Laibach", Zone.IN_PLAY);
        assertFalse(s.g.has(sahira, tha));
        assertTrue(s.g.has(sahira, new DisciplineLevel(Discipline.THAUMATURGY, false)));
    }

    /** Elixir of Distillation: it is not burned if combat ends before it resolves (LSJ 20001127-2). */
    @Test
    void elixirStaysIfCombatEndsFirst() {
        Scenario s = Scenario.table("Anna", "Bob");
        int anita = s.ready("Anna", "Anita Wainwright", 3);
        int elixir = s.on("Anna", "Elixir of Distillation", anita);
        s.ready("Bob", "Reverend Adams", 4);
        s.hand("Bob", "Majesty");
        s.turn("Bob", Phase.MINION).run("Bob: Reverend Adams bleeds Anna", "Anna: Anita Wainwright blocks",
                "Bob: strike with Majesty [pre]", "Anna: Elixir of Distillation: burn 1 blood and capacity");
        assertEquals(Zone.ON_CARD, s.c(elixir).zone(), log(s));
    }

    /** Grey Thorne plays cards as an Anarch vampire, but is not Anarch himself (ANK 20230417). */
    @Test
    void greyThorneIsNotAnarch() {
        Scenario s = Scenario.table("Anna", "Bob");
        int grey = s.card("Anna", "Grey Thorne", Zone.READY);
        s.c(grey).counters = 2;
        assertNotEquals("Anarch", s.g.sect(grey), log(s));
    }
}
