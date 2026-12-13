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

/** Tenth Anniversary (2004) and the promos of late 2004 and January 2005: every card runs, a scenario for each new card. */
class TenthAnniversaryTest {

    static List<Card> tenth() {
        CardDatabase db = CardDatabase.load(Path.of(System.getProperty("vtes.root", "..")));
        return db.all().stream().filter(c -> c.inSet("Tenth") || c.inSet("Promo-20041015") || c.inSet("Promo-20050115")
                || c.inSet("Promo-20050122")).toList();
    }

    @Test
    void everyTenthCardRuns() {
        List<Card> cards = tenth();
        assertEquals(List.of(), problems(cards));
        assertEquals(194, cards.size());
    }

    /** Barbaro Lucchese: the second taint counter is burned and the minion becomes infernal, for good. */
    @Test
    void barbaroTaintMakesInfernal() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Barbaro Lucchese", 5);
        int anson = s.ready("Bob", "Anson", 3);
        s.c(anson).kinds.put("taint", 1);
        assertFalse(s.g.infernal(anson));
        s.turn("Anna", Phase.MINION).run("Anna: action: taint", "Anna: Anson");
        assertTrue(s.g.infernal(anson), log(s));
        assertEquals(0, s.c(anson).kinds.getOrDefault("taint", 0), log(s));
    }

    /** Barbaro Lucchese: his clan becomes Tremere antitribu as a +1 stealth action. */
    @Test
    void barbaroChangesClan() {
        Scenario s = Scenario.table("Anna", "Bob");
        int barbaro = s.ready("Anna", "Barbaro Lucchese", 5);
        s.turn("Anna", Phase.MINION).run("Anna: action: change clan");
        assertEquals(List.of("Tremere antitribu"), s.g.clans(barbaro), log(s));
    }

    /** Echo: +1 strength in combat with a Red List minion. */
    @Test
    void echoAgainstRedList() {
        Scenario s = Scenario.table("Anna", "Bob");
        int mata = s.ready("Anna", "Mata Hari", 5);
        int echo = s.ready("Bob", "Echo", 5);
        s.turn("Anna", Phase.MINION).run("Anna: Mata Hari bleeds Bob", "Bob: Echo blocks");
        // Echo's hand strike for 2 against her 1: 2 blood to mend against 1
        assertEquals(3, s.c(mata).counters, log(s));
        assertEquals(4, s.c(echo).counters, log(s));
    }

    /** Caiaphas Smith: a vampire blocking him is burned after the combat; he cannot bleed. */
    @Test
    void caiaphasBurnsHisBlocker() {
        Scenario s = Scenario.table("Anna", "Bob");
        int caiaphas = s.card("Anna", "Caiaphas Smith", Zone.READY);
        s.c(caiaphas).counters = 2;
        int anson = s.ready("Bob", "Banjoko", 5);
        s.hand("Anna", ".44 Magnum");
        s.hand("Bob", "Ministry");
        s.turn("Anna", Phase.MINION);
        assertTrue(s.labels().stream().noneMatch(l -> l.contains("Caiaphas Smith bleeds")), s.labels().toString());
        s.run("Anna: Caiaphas Smith equips with .44 Magnum", "Bob: Banjoko blocks", "Bob: Ministry");
        assertEquals(Zone.ASH_HEAP, s.c(anson).zone, log(s));
    }

    /** Caiaphas Smith: unlocked as his controller's turn begins, he goes to their predator. */
    @Test
    void caiaphasGoesToThePredator() {
        Scenario s = Scenario.table("Anna", "Bob", "Carol");
        int caiaphas = s.card("Anna", "Caiaphas Smith", Zone.READY);
        s.c(caiaphas).counters = 2;
        s.ready("Bob", "Anson", 3);
        s.ready("Carol", "Angel", 2);
        s.turn("Anna", Phase.UNLOCK, 4).run();
        assertEquals(s.seat("Carol"), s.g.controller(caiaphas), log(s));
    }

    /** Insurance Scam: lock it and burn locations for that much pool. */
    @Test
    void insuranceScam() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Anson", 3);
        s.card("Anna", "Insurance Scam", Zone.IN_PLAY);
        int a = s.card("Anna", "Ministry", Zone.IN_PLAY);
        int b = s.card("Anna", "Elysium: The Arboretum", Zone.IN_PLAY);
        int c = s.card("Anna", "Alamut", Zone.IN_PLAY);
        s.pool("Anna", 10);
        s.turn("Anna", Phase.MASTER).run("Anna: Insurance Scam", "Anna: yes", "Anna: yes");
        assertEquals(12, s.pool("Anna"), log(s));
        assertEquals(Zone.ASH_HEAP, s.c(b).zone, log(s));
        assertEquals(Zone.ASH_HEAP, s.c(c).zone, log(s));
        assertEquals(Zone.IN_PLAY, s.c(a).zone, log(s)); // not a location
    }

    /** Orb of Ulain: reactions requiring Dominate cost 1 more blood while its ally acts. */
    @Test
    void orbOfUlainReactionCost() {
        Scenario s = Scenario.table("Anna", "Bob");
        int courier = s.card("Anna", "Courier", Zone.READY);
        s.c(courier).counters = 2;
        s.on("Anna", "Orb of Ulain", courier);
        int anson = s.ready("Bob", "Anson", 5);
        int deflection = s.card("Bob", "Deflection", Zone.HAND);
        s.turn("Anna", Phase.MINION).until("Anna: Courier bleeds Bob");
        s.g.next();
        assertEquals(2, CardPlays.bloodCost(s.g, s.g.program(deflection), 0, anson), log(s));
    }

    /** Polaris Coach: no block of an action not directed at its vampire (a bleed of its controller). */
    @Test
    void polarisCoachNoBlock() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Angel", 2);
        int anson = s.ready("Bob", "Anson", 5);
        s.on("Bob", "Polaris Coach", anson);
        s.turn("Anna", Phase.MINION).run("Anna: Angel bleeds Bob");
        assertTrue(s.asked.stream().noneMatch(q -> q.kind().equals("action.block")), log(s));
    }

    /** Polaris Coach: in the unlock phase 1 blood moves onto it, or it burns; a counter for +1 stealth. */
    @Test
    void polarisCoachUnlockPhase() {
        Scenario s = Scenario.table("Anna", "Bob");
        int anson = s.ready("Anna", "Anson", 5);
        int coach = s.on("Anna", "Polaris Coach", anson);
        s.turn("Anna", Phase.UNLOCK).run("Anna: move_blood_to_card");
        assertEquals(1, s.c(coach).counters, log(s));
        assertEquals(4, s.c(anson).counters, log(s));
    }

    /** Port Authority: a discard phase discard is replaced only as the next unlock phase begins (ANK 20200629-2). */
    @Test
    void portAuthority() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Anson", 3);
        s.ready("Bob", "Angel", 3);
        s.card("Bob", "Port Authority", Zone.IN_PLAY);
        s.hand("Anna", "Dodge", "Dodge");
        s.library("Anna", "Fame", "Fame", "Fame");
        s.turn("Anna", Phase.DISCARD).until("Anna: discard Dodge");
        s.g.next();
        assertEquals(1, s.g.player(0).zone(Zone.HAND).size(), log(s));
        s.turn("Anna", Phase.UNLOCK, 9);
        s.g.next();
        assertEquals(2, s.g.player(0).zone(Zone.HAND).size(), log(s));
    }

    /** Rastacourere: a titled vampire's votes 1 fewer, its capacity 1 less. */
    @Test
    void rastacourere() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Anson", 5);
        s.hand("Anna", "Rastacourere");
        int tamo = s.ready("Bob", "Jefferson Foster", 3);
        int votes = s.g.votes(tamo);
        int cap = s.g.capacity(tamo);
        s.turn("Anna", Phase.MINION).run("Anna: Anson plays Rastacourere", "Anna: Jefferson Foster");
        assertEquals(cap - 1, s.g.capacity(tamo), log(s));
        assertEquals(votes - 1, s.g.votes(tamo), log(s));
    }

    /** Retribution: 3 unpreventable damage to a minion that bled you for more than 1 since your last turn, not for 1. */
    @Test
    void retribution() {
        Scenario s = Scenario.table("Anna", "Bob");
        int nahir = s.ready("Anna", "Nahir", 5);
        int angel = s.ready("Anna", "Angel", 2);
        s.hand("Bob", "Retribution");
        s.turn("Anna", Phase.MINION, 1).run("Anna: Nahir bleeds Bob", "Anna: Angel bleeds Bob");
        s.turn("Bob", Phase.MASTER, 2);
        assertTrue(s.labels().stream().anyMatch(l -> l.contains("Retribution")), s.labels().toString());
        s.run("Bob: Retribution", "Bob: Nahir");
        assertEquals(2, s.c(nahir).counters, log(s));
        s = null;
    }

    /** Retribution: not against a minion that bled for 1. */
    @Test
    void retributionNotForOne() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Angel", 2);
        s.hand("Bob", "Retribution");
        s.turn("Anna", Phase.MINION, 1).run("Anna: Angel bleeds Bob");
        s.turn("Bob", Phase.MASTER, 2);
        assertTrue(s.labels().stream().noneMatch(l -> l.startsWith("play Retribution")), s.labels().toString());
    }
}
