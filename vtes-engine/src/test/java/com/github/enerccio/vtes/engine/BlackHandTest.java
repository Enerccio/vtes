package com.github.enerccio.vtes.engine;

import com.github.enerccio.vtes.cards.Card;
import com.github.enerccio.vtes.cards.CardDatabase;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;
import java.util.Set;

import static com.github.enerccio.vtes.engine.AncientHeartsTest.problems;
import static com.github.enerccio.vtes.engine.DeckRulingsTest.log;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Black Hand (2003) and its promo: every card runs, and a scenario for each kernel piece it brought. */
class BlackHandTest {

    /** Waiting for a kernel piece of their own. */
    static final Set<String> LEFT_OUT = Set.of("Extremis Boon", "Gemini's Mirror", "Inscription", "Last Stand",
            "Lessons in the Steel", "Resilient Mind");

    static List<Card> bh() {
        CardDatabase db = CardDatabase.load(Path.of(System.getProperty("vtes.root", "..")));
        return db.all().stream().filter(c -> c.inSet("BH") || c.inSet("Promo-20031105")).toList();
    }

    @Test
    void everyBlackHandCardRuns() {
        List<Card> cards = bh().stream().filter(c -> !LEFT_OUT.contains(c.name())).toList();
        assertEquals(List.of(), problems(cards));
        assertEquals(286 - LEFT_OUT.size(), cards.size());
    }

    /** Blooding makes a Sabbat vampire Black Hand, and the Seraph referendum then makes it a Seraph with 2 blood. */
    @Test
    void bloodingThenSeraph() {
        Scenario s = Scenario.table("Anna", "Bob");
        int henry = s.ready("Anna", "Henry Taylor", 2);
        s.hand("Anna", "Blooding");
        s.turn("Anna", Phase.MINION).run("Anna: Henry Taylor plays Blooding");
        assertTrue(s.g.blackHand(henry), log(s));
        assertFalse(s.g.seraph(henry), log(s));
        s.c(henry).locked = false;
        s.hand("Anna", "Seraph");
        s.turn("Anna", Phase.MINION, 6).run("Anna: Henry Taylor plays Seraph", "Anna: Henry Taylor",
                "Anna: Seraph: 1 vote for");
        assertTrue(s.g.seraph(henry), log(s));
        assertEquals(5, s.c(henry).counters(), log(s));
    }

    /** Blackhorse Tanner: once each turn, a card drawn goes to the bottom of the library and another is drawn. */
    @Test
    void blackhorseTannerRedrawsOnce() {
        Scenario s = Scenario.table("Anna", "Bob");
        int tanner = s.ready("Anna", "Blackhorse Tanner", 5);
        s.library("Anna", "Dodge", "Majesty", "Deflection");
        var lib = s.g.player(s.seat("Anna")).zone(Zone.LIBRARY);
        int first = lib.getFirst();
        int second = lib.get(1);
        s.hand("Anna", "Corporal Reservoir");
        s.turn("Anna", Phase.MASTER).run("Anna: play Corporal Reservoir", "Anna: Blackhorse Tanner", "Anna: yes");
        var hand = s.g.player(s.seat("Anna")).zone(Zone.HAND);
        assertTrue(hand.contains(second), log(s));
        assertFalse(hand.contains(first), log(s));
        assertEquals(first, lib.getLast(), log(s));
        assertEquals(1, s.c(tanner).attached.size(), log(s));
    }

    /** Día de los Muertos: the first referendum a Sabbat vampire of yours calls this turn passes with no polling. */
    @Test
    void diaDeLosMuertosPassesASabbatReferendum() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Henry Taylor", 4);
        s.hand("Anna", "Día de los Muertos", "Kine Resources Contested");
        s.turn("Anna", Phase.MASTER).run("Anna: play Día de los Muertos");
        s.g.phase = Phase.MINION;
        s.turn("Anna", Phase.MINION, s.g.turnNumber).run("Anna: Henry Taylor plays Kine Resources Contested",
                "Anna: 1 point to Bob", "Anna: 1 point to Bob", "Anna: 1 point to Bob", "Anna: 1 point to Anna");
        assertTrue(log(s).contains("the referendum passes automatically"), log(s));
    }

    /** Vox Senis in play: every Methuselah has a vote of their own in each referendum. */
    @Test
    void voxSenisGivesEveryoneAVote() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Tamoszius", 3);
        s.card("Anna", "Vox Senis", Zone.IN_PLAY);
        s.hand("Anna", "Kine Resources Contested");
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius plays Kine Resources Contested",
                "Anna: 1 point to Bob", "Anna: 1 point to Bob", "Anna: 1 point to Bob", "Anna: 1 point to Anna",
                "Anna: Kine Resources Contested: 1 vote for", "Bob: Vox Senis: 1 vote against");
        assertTrue(log(s).contains("the referendum fails, 1 to 1"), log(s));
    }

    /** Loyalist, by a locked Ventrue antitribu: 3 votes against, cast at once. */
    @Test
    void loyalistVotesAgainst() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Tamoszius", 3);
        int tanner = s.ready("Bob", "Blackhorse Tanner", 3);
        s.c(tanner).locked = true;
        s.hand("Anna", "Kine Resources Contested");
        s.hand("Bob", "Loyalist");
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius plays Kine Resources Contested",
                "Anna: 1 point to Bob", "Anna: 1 point to Bob", "Anna: 1 point to Bob", "Anna: 1 point to Anna",
                "Anna: Kine Resources Contested: 1 vote for", "Bob: play Loyalist with Blackhorse Tanner");
        assertTrue(log(s).contains("the referendum fails, 1 to 3"), log(s));
    }

    /** Thin-Blooded Seer: the new vampire pays twice the blood for its cards, and it is sterile. */
    @Test
    void thinBloodedSeerDoublesBloodCosts() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Olga Triminov", 3);
        s.hand("Anna", "Thin-Blooded Seer");
        s.turn("Anna", Phase.MINION).run("Anna: Olga Triminov plays Thin-Blooded Seer");
        int seer = s.g.player(s.seat("Anna")).zone(Zone.READY).stream()
                .filter(i -> s.g.name(i).equals("Thin-Blooded Seer")).findFirst().orElseThrow();
        assertTrue(s.g.isVampire(seer), log(s));
        int card = s.card("Anna", "Tenebrous Form", Zone.HAND);
        assertEquals(2, CardPlays.bloodCost(s.g, s.g.program(card), 0, seer), log(s));
        assertTrue(Statics.has(s.g, "sterile", seer), log(s));
    }

    /** Talons of the Dead: the vampire's directed actions cost 1 more blood, paid as the action succeeds. */
    @Test
    void talonsMakeDirectedActionsCostBlood() {
        Scenario s = Scenario.table("Anna", "Bob");
        int caitlin = s.ready("Anna", "Caitlin", 3);
        s.on("Anna", "Talons of the Dead", caitlin);
        s.turn("Anna", Phase.MINION).run("Anna: Caitlin bleeds Bob");
        assertEquals(2, s.c(caitlin).counters(), log(s));
        assertEquals(29, s.pool("Bob"), log(s));
    }

    /** The Admonitions: in its controller's discard phase, control passes counter-clockwise to a Methuselah with a ready Sabbat vampire. */
    @Test
    void admonitionsPassCounterClockwise() {
        Scenario s = Scenario.table("Anna", "Bob", "Cid");
        s.ready("Anna", "Tamoszius", 3);
        s.ready("Bob", "Caitlin", 3);
        s.ready("Cid", "Lauren", 3);
        int adm = s.card("Anna", "Admonitions, The", Zone.IN_PLAY);
        s.turn("Anna", Phase.DISCARD).run();
        assertEquals(s.seat("Bob"), s.g.controller(adm), log(s));
    }
}
