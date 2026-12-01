package com.github.enerccio.vtes.engine;

import com.github.enerccio.vtes.cards.Card;
import com.github.enerccio.vtes.cards.CardDatabase;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;

import static com.github.enerccio.vtes.engine.AncientHeartsTest.problems;
import static com.github.enerccio.vtes.engine.DeckRulingsTest.asked;
import static com.github.enerccio.vtes.engine.DeckRulingsTest.log;
import static com.github.enerccio.vtes.engine.DeckRulingsTest.offered;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Sabbat War (2000): its cards not in its precons (the precons' are in {@link SabbatTest}), each kernel piece they
 * brought with a scenario.
 */
class SabbatWarTest {

    static List<Card> sw() {
        CardDatabase db = CardDatabase.load(Path.of(System.getProperty("vtes.root", "..")));
        return db.all().stream().filter(c -> c.inSet("SW")).toList();
    }

    @Test
    void everySabbatWarCardRuns() {
        List<Card> cards = sw();
        assertEquals(437, cards.size());
        assertEquals(List.of(), problems(cards));
    }

    /**
     * Ellen Fence enters combat with a locked minion of her prey; Ambrosio's "actions directed at him cost 1 additional
     * pool" makes it cost Anna 1 pool.
     */
    @Test
    void ellenAttacksAmbrosioForAPool() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Ellen Fence, the Tracker", 8);
        int ambrosio = s.ready("Bob", "Ambrosio Luis Monçada, Plenipotentiary", 10);
        s.c(ambrosio).locked = true;
        s.turn("Anna", Phase.MINION).run("Anna: Ellen Fence, the Tracker action: enter combat", "Anna: Bob", "Anna: Ambrosio");
        assertEquals(29, s.pool("Anna"), log(s) + "\n" + asked(s));
    }

    /** Ellen can't attack an unlocked minion. */
    @Test
    void ellenNeedsALockedMinion() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Ellen Fence, the Tracker", 8);
        s.ready("Bob", "Caliban", 6);
        s.turn("Anna", Phase.MINION).run();
        assertFalse(offered(s, "Anna", "enter combat"), asked(s));
    }

    /** Skin Trap [vic]: the opposing minion cannot dodge this round. */
    @Test
    void skinTrapStopsTheDodge() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Ellen Fence, the Tracker", 8);
        int caliban = s.ready("Bob", "Caliban", 6);
        s.c(caliban).locked = true;
        s.hand("Anna", "Dodge");
        s.hand("Bob", "Skin Trap");
        s.turn("Anna", Phase.MINION).run("Anna: Ellen Fence, the Tracker action: enter combat", "Anna: Bob", "Anna: Caliban", "Bob: play Skin Trap [vic]");
        assertTrue(log(s).contains("Skin Trap"), log(s));
        assertFalse(offered(s, "Anna", "Dodge"), asked(s));
    }

    /** Without Skin Trap, the dodge is offered. */
    @Test
    void theDodgeWithoutSkinTrap() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Ellen Fence, the Tracker", 8);
        int caliban = s.ready("Bob", "Caliban", 6);
        s.c(caliban).locked = true;
        s.hand("Anna", "Dodge");
        s.turn("Anna", Phase.MINION).run("Anna: Ellen Fence, the Tracker action: enter combat", "Anna: Bob", "Anna: Caliban");
        assertTrue(offered(s, "Anna", "Dodge"), asked(s));
    }

    /** Shock Troops: two Master: Discipline cards become 1-capacity Sabbat vampires with their Discipline. */
    @Test
    void shockTroopsMakesVampires() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Hartmut Stover", 9);
        s.ready("Bob", "Caliban", 6);
        s.hand("Anna", "Shock Troops", "Celerity", "Auspex");
        s.turn("Anna", Phase.MASTER).run("Anna: play Shock Troops (X = 2)", "Anna: Celerity", "Anna: Auspex");
        String l = log(s);
        assertTrue(l.contains("Celerity becomes a 1-capacity Sabbat vampire"), l);
        assertTrue(l.contains("Auspex becomes a 1-capacity Sabbat vampire"), l);
        int celerity = s.g.player(s.seat("Anna")).zone(Zone.READY).stream()
                .filter(c -> s.g.name(c).equals("Celerity")).findFirst().orElseThrow();
        assertTrue(s.g.has(celerity, new com.github.enerccio.vtes.cards.DisciplineLevel(
                com.github.enerccio.vtes.cards.Discipline.CELERITY, false)), l);
        assertEquals(28, s.pool("Anna"), l);
    }

    /** The Haunting: the attached minion burns 1 blood in its unlock phase. */
    @Test
    void theHauntingBurnsBlood() {
        Scenario s = Scenario.table("Anna", "Bob");
        int dolphin = s.ready("Anna", "Dolphin Black", 6);
        int caliban = s.ready("Bob", "Caliban", 6);
        s.hand("Anna", "Haunting, The");
        s.turn("Anna", Phase.MINION).run("Anna: Dolphin Black plays Haunting, The [dem]", "Anna: Bob", "Anna: Caliban");
        assertTrue(s.c(caliban).attached.stream().anyMatch(c -> s.g.name(c).equals("Haunting, The")), log(s));
        s.turn("Bob", Phase.UNLOCK).run();
        assertEquals(5, s.c(caliban).counters(), log(s));
    }

    /** Lunatic Eruption: the attached minion must enter combat with a minion of its prey before any other action. */
    @Test
    void lunaticEruptionForcesTheAttack() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Dolphin Black", 6);
        int caliban = s.ready("Bob", "Caliban", 6);
        s.hand("Anna", "Lunatic Eruption");
        s.turn("Anna", Phase.MINION).run("Anna: Dolphin Black plays Lunatic Eruption [dem]", "Anna: Bob", "Anna: Caliban");
        assertTrue(s.c(caliban).attached.stream().anyMatch(c -> s.g.name(c).equals("Lunatic Eruption")), log(s));
        s.turn("Bob", Phase.MINION).run();
        String q = s.pending().options().toString();
        assertTrue(q.contains("useact:"), q);
        assertFalse(q.contains("Caliban bleeds"), q);
    }

    /** Darkness Within moves 1 blood from the opposing minion to itself each round, then half of it to the vampire. */
    @Test
    void darknessWithinDrains() {
        Scenario t = Scenario.table("Anna", "Bob");
        int ellen = t.ready("Anna", "Ellen Fence, the Tracker", 8);
        int amb = t.ready("Bob", "Ambrosio Luis Mon\u00e7ada, Plenipotentiary", 10);
        t.c(amb).locked = true;
        t.hand("Bob", "Darkness Within");
        t.turn("Anna", Phase.MINION).run("Anna: Ellen Fence, the Tracker action: enter combat", "Anna: Bob", "Anna: Ambrosio", "Bob: play Darkness Within [obt]");
        String l = log(t);
        assertTrue(l.contains("1 blood moves from Ellen Fence, the Tracker to Darkness Within"), l);
        assertTrue(t.c(ellen).counters() <= 7, l);
    }

    /** Reality Mirror plays a combat card from the opposing Methuselah's ash heap, a Discipline it lacks met at basic. */
    @Test
    void realityMirrorPlaysFromTheAshHeap() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Ellen Fence, the Tracker", 8);
        int dolphin = s.ready("Bob", "Dolphin Black", 6);
        s.c(dolphin).locked = true;
        s.card("Anna", "Claws of the Dead", Zone.ASH_HEAP);
        s.hand("Bob", "Reality Mirror");
        s.turn("Anna", Phase.MINION).run("Anna: Ellen Fence, the Tracker action: enter combat", "Anna: Bob", "Anna: Dolphin",
                "Bob: play Reality Mirror", "Bob: Claws of the Dead", "Bob: play Claws of the Dead");
        String l = log(s);
        assertTrue(l.contains("Dolphin Black may play Claws of the Dead"), l);
        assertTrue(l.contains("Dolphin Black plays Claws of the Dead") || l.contains("Claws of the Dead [pro]"), l + asked(s));
    }

    /** Blood Siege: any ready vampire may burn blood for votes in its referendum. */
    @Test
    void bloodSiegeBuysVotesWithBlood() {
        Scenario s = Scenario.table("Anna", "Bob");
        int hartmut = s.ready("Anna", "Hartmut Stover", 6);
        s.ready("Bob", "Anson", 8);
        s.hand("Anna", "Blood Siege");
        s.turn("Anna", Phase.MINION).run("Anna: Blood Siege", "Anna: Hartmut", "Anna: Anson",
                "Anna: Hartmut Stover: burn 1 blood for 1 vote");
        assertTrue(log(s).contains("Hartmut Stover burns 1 blood for 1 vote"), log(s) + asked(s));
        assertEquals(5, s.c(hartmut).counters(), log(s));
    }

    /** Blood Siege names the archbishop for the prince's city, and no action modifier can follow its referendum. */
    @Test
    void bloodSiegeTakesThePrincesCity() {
        Scenario s = Scenario.table("Anna", "Bob");
        int hartmut = s.ready("Anna", "Hartmut Stover", 6);
        int anson = s.ready("Bob", "Anson", 8);
        String city = s.g.held(Statics.all(s.g), anson).city();
        s.hand("Anna", "Blood Siege");
        s.turn("Anna", Phase.MINION).run("Anna: Blood Siege", "Anna: Hartmut", "Anna: Anson",
                "Anna: Hartmut Stover: burn 1 blood for 1 vote", "Anna: Hartmut Stover: burn 1 blood for 1 vote",
                "Anna: Hartmut Stover: 4 votes for");
        String l = log(s) + asked(s);
        assertEquals("archbishop", s.g.title(hartmut), l + asked(s));
        assertEquals(city, s.g.held(Statics.all(s.g), hartmut).city(), l);
    }

    /** Lunatic Eruption: a minion with two is stuck and cannot act (LSJ 20041103). */
    @Test
    void twoLunaticEruptionsLeaveTheMinionStuck() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Dolphin Black", 6);
        int caliban = s.ready("Bob", "Caliban", 6);
        s.on("Anna", "Lunatic Eruption", caliban);
        s.on("Anna", "Lunatic Eruption", caliban);
        s.turn("Bob", Phase.MINION).run();
        assertTrue(s.asked("Bob", "minion.action").stream().noneMatch(q -> q.options().toString().contains("Caliban")), asked(s));
    }

    /** Greta Kircher reduces a younger vampire's bleed against her Methuselah, locked or not. */
    @Test
    void gretaReducesTheBleedLocked() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Andrei Puxon", 3);
        int greta = s.ready("Bob", "Greta Kircher", 4);
        s.c(greta).locked = true;
        s.turn("Anna", Phase.MINION).run("Anna: Andrei Puxon bleeds Bob", "Bob: reduce");
        assertEquals(30, s.pool("Bob"), log(s) + asked(s)); // bled for 0
        assertEquals(3, s.c(greta).counters(), log(s));
    }

    /** High Museum of Art: gaining control of it gains 4 pool, losing it burns 4, however control changes. */
    @Test
    void highMuseumMovesPoolWithControl() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Dolphin Black", 6);
        int museum = s.card("Bob", "High Museum of Art, Atlanta", Zone.IN_PLAY);
        s.c(museum).markedSeat = 1;
        s.turn("Anna", Phase.MINION).run("Anna: Dolphin Black others High Museum");
        String l = log(s);
        assertEquals(0, s.g.controller(museum), l + asked(s));
        assertEquals(34, s.pool("Anna"), l);
    }

    /** Patterns in the Chaos [dem]: the card looked at is known to its player while it stays on top of the library. */
    @Test
    void patternsInTheChaosShowsTheTopCard() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Dolphin Black", 6);
        s.hand("Anna", "Patterns in the Chaos");
        s.library("Bob", "Deflection");
        int top = s.g.player(1).zone(Zone.LIBRARY).getFirst();
        assertThrows(IllegalArgumentException.class, () -> s.g.view(0).card(top));
        s.turn("Anna", Phase.MINION).run("Anna: Dolphin Black bleeds Bob", "Anna: Patterns in the Chaos [dem]");
        assertEquals("Deflection", s.g.view(0).cardName(top), log(s) + asked(s));
    }

    /** Folderol [aus]: a reaction's bleed reduction changes the acting minion's bleed. */
    @Test
    void folderolReducesTheBleed() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Andrei Puxon", 3);
        s.ready("Bob", "Dolphin Black", 6);
        s.hand("Bob", "Folderol");
        s.turn("Anna", Phase.MINION).run("Anna: Andrei Puxon bleeds Bob", "Bob: Folderol [aus]");
        assertEquals(30, s.pool("Bob"), log(s) + asked(s));
    }
}
