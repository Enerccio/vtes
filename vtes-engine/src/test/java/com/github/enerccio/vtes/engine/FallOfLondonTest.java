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

/**
 * Fall of London (2022), New Blood II (2023) and the promos of 2022 to 2025 not in a set, with Lambach and Legion (2003
 * promos): every card runs, a scenario for each kernel piece they brought.
 */
class FallOfLondonTest {

    static final Set<Integer> PROMOS = Set.of(201633, 201654, 201527, 102307, 200811, 101092);

    static List<Card> cards(String set) {
        CardDatabase db = CardDatabase.load(Path.of(System.getProperty("vtes.root", "..")));
        return db.all().stream().filter(c -> c.inSet(set)).toList();
    }

    @Test
    void everyFallOfLondonCardRuns() {
        assertEquals(List.of(), problems(cards("FoL")));
    }

    @Test
    void everyNewBloodTwoCardRuns() {
        assertEquals(List.of(), problems(cards("NB2")));
    }

    @Test
    void everyPromoRuns() {
        CardDatabase db = CardDatabase.load(Path.of(System.getProperty("vtes.root", "..")));
        List<Card> promos = db.all().stream().filter(c -> PROMOS.contains(c.id())).toList();
        assertEquals(6, promos.size());
        assertEquals(List.of(), problems(promos));
    }

    /** Mithras: a younger vampire burns 1 blood to attempt to block him, and he gets +2 bleed. */
    @Test
    void mithrasYoungerBlockersPay() {
        Scenario s = Scenario.table("Anna", "Bob");
        AnarchsTest.put(s, "Anna", 201645, Zone.READY, 5);
        int b = s.ready("Bob", "Brandon Grime", 4);
        s.turn("Anna", Phase.MINION).run("Anna: Mithras bleeds Bob", "Bob: Brandon Grime blocks");
        assertTrue(s.g.log.stream().anyMatch(l -> l.contains("burns 1 blood")), log(s));
    }

    /** Sergio Bueno: a minion with one of your corruption counters burns 1 blood to attempt to block him; one without doesn't. */
    @Test
    void sergioCorruptedBlockersPay() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Sergio Bueno", 5);
        int b = s.ready("Bob", "Brandon Grime", 4);
        s.c(b).kinds.put("corruption@" + s.seat("Anna"), 1);
        s.turn("Anna", Phase.MINION).run("Anna: Sergio Bueno bleeds Bob", "Bob: Brandon Grime blocks");
        assertTrue(s.g.log.contains("Brandon Grime burns 1 blood to attempt to block"), log(s));
        Scenario t = Scenario.table("Anna", "Bob");
        t.ready("Anna", "Sergio Bueno", 5);
        int c = t.ready("Bob", "Brandon Grime", 4);
        t.turn("Anna", Phase.MINION).run("Anna: Sergio Bueno bleeds Bob", "Bob: Brandon Grime blocks");
        assertFalse(t.g.log.stream().anyMatch(l -> l.contains("Brandon Grime") && l.contains("burns 1 blood")), log(t));
    }

    /** Valerius takes a prince's title, with its city, as a (D) action; the prince loses it. */
    @Test
    void valeriusStealsATitle() {
        Scenario s = Scenario.table("Anna", "Bob");
        int v = s.ready("Anna", "Valerius", 5);
        int a = s.ready("Bob", "Alexa Draper", 4);
        s.turn("Anna", Phase.MINION).run("Anna: Valerius action: steal title", "Anna: Bob", "Anna: Alexa Draper", "Bob: no block");
        assertEquals("prince", String.valueOf(s.g.title(v)), log(s));
        assertEquals("Melbourne", s.c(v).city, log(s));
        assertFalse("prince".equals(String.valueOf(s.g.title(a))), log(s));
    }

    /** Regina Blake pays 1 of a location's pool cost with her blood. */
    @Test
    void reginaPaysForALocation() {
        Scenario s = Scenario.table("Anna", "Bob");
        int r = s.ready("Anna", "Regina Blake", 3);
        s.hand("Anna", "Art Museum");
        s.pool("Anna", 10);
        s.ready("Bob", "Brandon Grime", 4);
        s.turn("Anna", Phase.MASTER).run("Anna: play Art Museum", "Anna: use Regina Blake \"pay\"");
        assertEquals(2, s.c(r).counters, log(s));
        assertEquals(9, s.pool("Anna"), log(s));
    }

    /** Enhanced Coagulant: 3 unpreventable damage, then it goes on the opposing vampire, whose Discipline cards cost 1 more blood. */
    @Test
    void enhancedCoagulantSticks() {
        Scenario s = Scenario.table("Anna", "Bob");
        int a = s.ready("Anna", "Abraham Mellon", 5);
        int e = s.on("Anna", "Enhanced Coagulant", a);
        int b = s.ready("Bob", "Brandon Grime", 8);
        s.turn("Anna", Phase.MINION).run("Anna: Abraham Mellon bleeds Bob", "Bob: Brandon Grime blocks", "Anna: Enhanced Coagulant");
        assertEquals(5, s.c(b).counters, log(s));
        assertTrue(s.c(b).attached.contains(e), log(s));
    }

    /** Mithraic Cultist: +1 intercept during an action directed at Mithras. */
    @Test
    void mithraicCultistDefendsMithras() {
        Scenario s = Scenario.table("Anna", "Bob");
        AnarchsTest.put(s, "Anna", 201645, Zone.READY, 5);
        int c = s.ready("Anna", "Abraham Mellon", 5);
        s.on("Anna", "Mithraic Cultist", c);
        int b = s.ready("Bob", "Brandon Grime", 5);
        s.on("Bob", "Eye of Hazimel", b);
        int before = s.g.intercept(c);
        s.turn("Bob", Phase.MINION).answer("Bob: Brandon Grime others Eye of Hazimel").answer("Bob: Mithras");
        s.g.next();
        assertEquals(before + 1, s.g.intercept(c), log(s));
    }

    /** Ayse Dhanial: a discard phase action adds 1 blood to her. */
    @Test
    void ayseGainsBloodForADiscardAction() {
        Scenario s = Scenario.table("Anna", "Bob");
        int a = s.ready("Anna", "Ayse Dhanial", 1);
        s.ready("Bob", "Brandon Grime", 4);
        s.turn("Anna", Phase.DISCARD).run("Anna: use Ayse Dhanial \"blood\"");
        assertEquals(2, s.c(a).counters, log(s));
    }

    /** Abraham Mellon: +1 hand size while he is ready. */
    @Test
    void abrahamGivesHandSize() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Abraham Mellon", 3);
        assertEquals(8, s.g.handSize(s.seat("Anna")), log(s));
    }

    /** Lambach fetches the Eye of Hazimel from the library and equips it at no cost. */
    @Test
    void lambachFetchesTheEye() {
        Scenario s = Scenario.table("Anna", "Bob");
        int l = AnarchsTest.put(s, "Anna", 200811, Zone.READY, 4);
        s.library("Anna", "Eye of Hazimel", "Cedric");
        s.pool("Anna", 10);
        s.ready("Bob", "Brandon Grime", 4);
        s.turn("Anna", Phase.MINION).run("Anna: Lambach action: eye", "Bob: no block", "Anna: Eye of Hazimel");
        assertTrue(s.c(l).attached.stream().anyMatch(x -> s.g.name(x).equals("Eye of Hazimel")), log(s));
        assertEquals(10, s.pool("Anna"), log(s));
    }

    /** Legion: its vampire turns a Master: Discipline card from hand into a 1-capacity fledgling of its clan and sect. */
    @Test
    void legionMakesAFledgling() {
        Scenario s = Scenario.table("Anna", "Bob");
        int v = AnarchsTest.put(s, "Anna", 201645, Zone.READY, 8);
        int l = s.on("Anna", "Legion", v);
        s.hand("Anna", "Potence");
        s.ready("Bob", "Brandon Grime", 4);
        s.turn("Anna", Phase.MINION).run("Anna: Mithras others Legion", "Bob: no block", "Anna: from hand", "Anna: Potence");
        int f = s.g.player(s.seat("Anna")).zone(Zone.READY).stream().filter(x -> s.g.name(x).equals("Potence")).findFirst().orElse(-1);
        assertTrue(f >= 0 && s.g.isVampire(f), log(s));
        assertEquals(1, s.g.capacity(f), log(s));
        assertEquals("Ventrue", s.g.clans(f).iterator().next(), log(s));
    }
}
