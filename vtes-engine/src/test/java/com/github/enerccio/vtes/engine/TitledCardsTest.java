package com.github.enerccio.vtes.engine;

import org.junit.jupiter.api.Test;

import static com.github.enerccio.vtes.engine.DeckRulingsTest.log;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Library cards that require a title: political actions of princes, justicars and the Sabbat prelacy, and their reactions and allies. */
class TitledCardsTest {

    /** Harzomatuili is recruited by a cardinal only, and heals 1 life in its controller's unlock phase below 4. */
    @Test
    void harzomatuili() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Angelica, The Canonicus", 6);
        s.ready("Anna", "Aeron", 6);
        s.hand("Anna", "Harzomatuili");
        s.turn("Anna", Phase.MINION).pending();
        assertTrue(s.labels().stream().anyMatch(l -> l.contains("Angelica, The Canonicus recruits Harzomatuili")), s.labels().toString());
        assertFalse(s.labels().stream().anyMatch(l -> l.contains("Aeron recruits Harzomatuili")), "an archbishop can't: " + s.labels());

        Scenario t = Scenario.table("Anna", "Bob");
        int harzomatuili = t.ready("Anna", "Harzomatuili", 2);
        t.turn("Anna", Phase.UNLOCK).run();
        assertEquals(3, t.c(harzomatuili).counters, log(t));
    }

    /** Beyond Reproach: once in play, a primogen cannot take political actions. */
    @Test
    void beyondReproach() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Alexa Draper", 6);
        s.ready("Bob", "Addison Payne", 6);
        s.hand("Anna", "Beyond Reproach");
        s.turn("Anna", Phase.MINION).run("Anna: Alexa Draper plays Beyond Reproach",
                "Anna: Beyond Reproach: 1 vote for");
        assertTrue(log(s).contains("the referendum passes"), log(s));
        assertTrue(s.g.log().stream().noneMatch(l -> l.contains("Beyond Reproach") && l.contains("ash heap")), log(s));
        s.hand("Bob", "Kine Resources Contested");
        s.turn("Bob", Phase.MINION, 5).pending();
        assertFalse(s.labels().stream().anyMatch(l -> l.contains("Addison Payne plays Kine Resources Contested")), s.labels().toString());
    }

    /** Protect Thine Own: a justicar's successful referendum burns a non-Camarilla vampire of capacity below 6. */
    @Test
    void protectThineOwn() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Anneke", 10);
        int agatha = s.ready("Bob", "Agatha", 4);
        s.hand("Anna", "Protect Thine Own");
        s.turn("Anna", Phase.MINION).run("Anna: Anneke plays Protect Thine Own",
                "Anna: Agatha", "Anna: Protect Thine Own: 1 vote for");
        assertEquals(Zone.ASH_HEAP, s.c(agatha).zone(), log(s));
    }

    /** Sabbat Inquisitor: on a Sabbat vampire, +1 bleed, and its (D) action burns a Thaumaturgy vampire on top of a crypt. */
    @Test
    void sabbatInquisitor() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Aeron", 9);
        int agatha = s.ready("Anna", "Agatha", 4);
        s.hand("Anna", "Sabbat Inquisitor");
        int ash = s.card("Bob", "Ash Harrison", Zone.CRYPT);
        s.turn("Anna", Phase.MINION).run("Anna: Aeron plays Sabbat Inquisitor",
                "Anna: Agatha", "Anna: Sabbat Inquisitor: 1 vote for");
        assertTrue(s.c(agatha).attached.stream().anyMatch(c -> s.g.name(c).equals("Sabbat Inquisitor")), log(s));
        s.run("Anna: Agatha others Sabbat Inquisitor", "Anna: Bob");
        assertEquals(Zone.ASH_HEAP, s.c(ash).zone(), "the Thaumaturgy vampire is burned: " + log(s));
    }

    /** Deploy the Hand: each chosen Methuselah's ready minion takes 2 unpreventable damage in their unlock phase. */
    @Test
    void deployTheHand() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Aeron", 9);
        int kathy = s.ready("Bob", "Kathy Glens", 5);
        s.hand("Anna", "Deploy the Hand");
        s.turn("Anna", Phase.MINION).run("Anna: Aeron plays Deploy the Hand",
                "Anna: choose Bob", "Anna: done choosing", "Anna: Deploy the Hand: 1 vote for");
        assertTrue(log(s).contains("the referendum passes"), log(s));
        s.turn("Bob", Phase.UNLOCK, 5).run("Bob: Kathy Glens");
        assertEquals(3, s.c(kathy).counters, log(s));
    }

    /** Cardinal Sin: Failure of Mission goes on the untitled Sabbat vampire the archbishop blocked. */
    @Test
    void cardinalSinFailureOfMission() {
        Scenario s = Scenario.table("Anna", "Bob");
        int agatha = s.ready("Anna", "Agatha", 4);
        s.ready("Bob", "Aeron", 9);
        s.hand("Bob", "Cardinal Sin: Failure of Mission");
        s.turn("Anna", Phase.MINION).run("Anna: Agatha bleeds Bob", "Bob: Aeron blocks", "Bob: play Cardinal Sin: Failure of Mission");
        assertTrue(s.c(agatha).attached.stream().anyMatch(c -> s.g.name(c).equals("Cardinal Sin: Failure of Mission")), log(s));
    }

    /** Cardinal Sin: Insubordination: after a combat with an untitled ready Sabbat vampire, that vampire goes into torpor. */
    @Test
    void cardinalSinInsubordination() {
        Scenario s = Scenario.table("Anna", "Bob");
        int agatha = s.ready("Anna", "Agatha", 4);
        s.ready("Bob", "Aeron", 9);
        s.hand("Bob", "Cardinal Sin: Insubordination");
        s.turn("Anna", Phase.MINION).run("Anna: Agatha bleeds Bob", "Bob: Aeron blocks", "Bob: play Cardinal Sin: Insubordination");
        assertEquals(Zone.TORPOR, s.c(agatha).zone(), log(s));
    }
}
