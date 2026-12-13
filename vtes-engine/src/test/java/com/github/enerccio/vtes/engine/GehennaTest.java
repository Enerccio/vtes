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

/** Gehenna (2004) and the promos of early 2004: every card runs, and a scenario for each kernel piece it brought. */
class GehennaTest {

    static List<Card> gehenna() {
        CardDatabase db = CardDatabase.load(Path.of(System.getProperty("vtes.root", "..")));
        return db.all().stream().filter(c -> c.inSet("Gehenna") || c.inSet("Promo-20040409") || c.inSet("Promo-20040411")
                || c.inSet("Promo-20040301")).toList();
    }

    @Test
    void everyGehennaCardRuns() {
        List<Card> cards = gehenna();
        assertEquals(List.of(), problems(cards));
        assertEquals(156, cards.size());
    }

    /** Personal Involvement: any other Methuselah may cancel it as it is played by burning 2 pool, its cost not paid. */
    @Test
    void personalInvolvementCancelledForTwoPool() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Hector Trelane", 3);
        s.pool("Anna", 5).pool("Bob", 10);
        s.hand("Anna", "Personal Involvement");
        s.turn("Anna", Phase.MASTER).run("Anna: play Personal Involvement", "Bob: burn 2 pool to cancel");
        assertEquals(8, s.pool("Bob"), log(s));
        assertTrue(log(s).contains("Personal Involvement is cancelled"), log(s));
    }

    /** Nod: each Methuselah, from its player clockwise, may move equipment between their ready minions. */
    @Test
    void nodRearrangesEquipment() {
        Scenario s = Scenario.table("Anna", "Bob");
        int hector = s.ready("Anna", "Hector Trelane", 3);
        int angel = s.ready("Anna", "Angel", 2);
        int gun = s.on("Anna", ".44 Magnum", hector);
        s.hand("Anna", "Nod");
        s.turn("Anna", Phase.MASTER).run("Anna: play Nod", "Anna: move .44 Magnum to Angel", "Anna: done");
        assertEquals(angel, s.c(gun).host, log(s));
    }

    /** Hector Trelane is burned instead of going to torpor in combat, and the opposing minion's controller gains 4 pool. */
    @Test
    void hectorIsBurnedInsteadOfTorpor() {
        Scenario s = Scenario.table("Anna", "Bob");
        int hector = s.ready("Anna", "Hector Trelane", 1);
        int anson = s.ready("Bob", "Anson", 4);
        s.on("Bob", ".44 Magnum", anson);
        s.pool("Bob", 10);
        s.turn("Anna", Phase.MINION).run("Anna: Hector Trelane bleeds Bob", "Bob: Anson blocks", "Bob: .44 Magnum: 2R damage");
        assertEquals(Zone.ASH_HEAP, s.c(hector).zone, log(s));
        assertEquals(14, s.pool("Bob"), log(s));
    }

    /**
     * Leadership Vacuum: played (even on your own turn) as another Methuselah's ready titled vampire goes to torpor, with
     * counters equal to its votes; that Methuselah burns that much pool in each of their unlock phases.
     */
    @Test
    void leadershipVacuumAsAPrinceGoesToTorpor() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Hector Trelane", 5);
        int anson = s.ready("Bob", "Anson", 0);
        s.pool("Bob", 10);
        s.hand("Anna", "Leadership Vacuum");
        s.turn("Anna", Phase.MINION).run("Anna: Hector Trelane bleeds Bob", "Bob: Anson blocks", "Anna: play Leadership Vacuum");
        assertEquals(Zone.TORPOR, s.c(anson).zone, log(s));
        int lv = s.g.player(s.seat("Anna")).zone(Zone.IN_PLAY).stream().filter(c -> s.g.name(c).equals("Leadership Vacuum"))
                .findFirst().orElseThrow();
        assertEquals(2, s.c(lv).counters(), log(s));
        s.turn("Bob", Phase.UNLOCK, s.g.turnNumber + 1).run();
        assertTrue(s.pool("Bob") <= 8, log(s));
    }

    /** Rise of the Nephtali: an Independent vampire becomes a liaison (4 votes), which releases its delayed replacement. */
    @Test
    void riseOfTheNephtaliMakesALiaison() {
        Scenario s = Scenario.table("Anna", "Bob");
        int hector = s.ready("Anna", "Hector Trelane", 3);
        s.card("Anna", "Absimiliard's Army", Zone.IN_PLAY);
        s.hand("Anna", "Rise of the Nephtali");
        s.turn("Anna", Phase.DISCARD).run("Anna: play Rise of the Nephtali");
        assertTrue(s.g.delayed.stream().anyMatch(d -> d.timing().equals("becomes_liaison")), log(s));
        s.turn("Anna", Phase.MINION, s.g.turnNumber).run("Anna: Hector Trelane others Rise of the Nephtali");
        assertEquals("liaison", s.g.title(hector), log(s));
        assertEquals(4, s.g.votes(hector), log(s));
        assertFalse(s.g.delayed.stream().anyMatch(d -> d.timing().equals("becomes_liaison")), log(s));
    }

    /** Absimiliard's Army: the top card of the library becomes a textless 2-life ghoul ally. */
    @Test
    void absimiliardsArmyMakesATextlessGhoul() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Hector Trelane", 3);
        s.card("Anna", "Absimiliard's Army", Zone.IN_PLAY);
        s.library("Anna", "Personal Involvement", "Nod");
        int top = s.g.player(s.seat("Anna")).zone(Zone.LIBRARY).getFirst();
        s.turn("Anna", Phase.UNLOCK).run("Anna: yes");
        assertEquals(Zone.READY, s.c(top).zone, log(s));
        assertTrue(s.g.isAlly(top), log(s));
        assertTrue(s.g.program(top).modes().isEmpty(), log(s));
        assertEquals(2, s.c(top).counters(), log(s));
        s.g.burn(top);
        assertEquals(Zone.REMOVED, s.c(top).zone, log(s));
    }

    /** Carver's Meat Packing and Storage: a vampire of capacity 3 or less going to torpor is a hostage, kept there. */
    @Test
    void carversHostageCannotLeaveTorpor() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.card("Anna", "Carver's Meat Packing and Storage", Zone.IN_PLAY);
        int angel = s.ready("Bob", "Angel", 4);
        s.g.sendToTorpor(angel);
        s.turn("Bob", Phase.MINION).run();
        assertEquals(1, s.c(angel).kinds.getOrDefault("hostage", 0), log(s));
        assertFalse(s.labels().stream().anyMatch(l -> l.contains("leaves torpor")), s.labels().toString());
    }

    /** The Diamond Thunderbolt: as control of a vampire of yours is about to change, it doesn't, and it gains 1 blood. */
    @Test
    void diamondThunderboltKeepsControl() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Hector Trelane", 3);
        int adelaide = s.ready("Bob", "Adelaide Davis", 2);
        s.hand("Anna", "Malkavian Dementia");
        s.hand("Bob", "Diamond Thunderbolt, The");
        s.turn("Anna", Phase.MASTER).run("Anna: play Malkavian Dementia", "Anna: Adelaide Davis", "Bob: keep");
        assertEquals(s.seat("Bob"), s.g.controller(adelaide), log(s));
        assertEquals(3, s.c(adelaide).counters(), log(s));
        assertTrue(s.g.player(s.seat("Bob")).outOfTurnPlayed, log(s));
    }

    /** Count Germaine: the minion opposing him in combat cannot use weapons, so its gun's strike is not offered. */
    @Test
    void countGermaineOpponentCannotUseWeapons() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Count Germaine", 5);
        int anson = s.ready("Bob", "Anson", 4);
        s.on("Bob", ".44 Magnum", anson);
        s.turn("Anna", Phase.MINION).run("Anna: Count Germaine bleeds Bob", "Bob: Anson blocks");
        assertTrue(log(s).contains("combat: Count Germaine and Anson"), log(s));
        assertTrue(s.asked("Bob", "combat.strike").stream().flatMap(q -> q.options().stream())
                .noneMatch(o -> o.label().contains(".44 Magnum")), log(s));
    }

    /**
     * Descent into Darkness: the vampire goes out of play with the card; in a later influence phase it gains 2 blood and
     * may come back to the region it left, locked with [obt].
     */
    @Test
    void descentIntoDarknessStoresAndReturns() {
        Scenario s = Scenario.table("Anna", "Bob");
        int aaron = s.ready("Anna", "Aaron Duggan, Cameron's Toady", 1);
        s.hand("Anna", "Descent into Darkness");
        s.turn("Anna", Phase.MINION).run("Anna: Aaron Duggan, Cameron's Toady plays Descent into Darkness");
        assertEquals(Zone.STORED, s.c(aaron).zone, log(s));
        s.turn("Anna", Phase.INFLUENCE, s.g.turnNumber + 2).run("Anna: Descent into Darkness", "Anna: yes");
        assertEquals(Zone.READY, s.c(aaron).zone, log(s));
        assertEquals(2, s.c(aaron).counters(), log(s)); // its 1 blood paid the action's cost, then 2 gained
        assertTrue(s.c(aaron).locked, log(s));
    }

    /**
     * Chain of Command: X younger vampires from the uncontrolled region come in with 1 blood and must bleed; after one
     * of them bleeds successfully they all go to the bottom of the crypt.
     */
    @Test
    void chainOfCommandBringsBleedersForATurn() {
        Scenario s = Scenario.table("Anna", "Bob");
        int anvil = s.ready("Anna", "Anvil", 5);
        int angel = s.uncontrolled("Anna", "Angel", 0);
        s.pool("Bob", 20);
        s.hand("Anna", "Chain of Command");
        s.turn("Anna", Phase.MINION).run("Anna: Anvil plays Chain of Command [dom] (X = 1)");
        assertEquals(Zone.READY, s.c(angel).zone, log(s));
        assertEquals(1, s.c(angel).counters(), log(s));
        s.run("Anna: Angel bleeds Bob");
        assertEquals(Zone.CRYPT, s.c(angel).zone, log(s));
        assertEquals(19, s.pool("Bob"), log(s));
        assertEquals(Zone.READY, s.c(anvil).zone, log(s));
    }
}
