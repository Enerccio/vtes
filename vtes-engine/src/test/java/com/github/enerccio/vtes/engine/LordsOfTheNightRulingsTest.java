package com.github.enerccio.vtes.engine;

import org.junit.jupiter.api.Test;

import static com.github.enerccio.vtes.engine.DeckRulingsTest.log;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Scenarios for the rulings of Lords of the Night's cards. */
class LordsOfTheNightRulingsTest {

    /** A strike sends the opposing vampire to torpor: it is wounded, and Undying Tenacity holds it until combat ends. */
    private static void tenacity(Scenario s, int bob, String... strike) {
        s.hand("Bob", "Undying Tenacity");
        String acting = s.g.name(s.g.player(s.seat("Anna")).zone(Zone.READY).getFirst());
        java.util.List<String> steps = new java.util.ArrayList<>(java.util.List.of(
                "Anna: " + acting + (acting.startsWith("Rabbat") ? " hunts" : " bleeds Bob"), "Bob: " + s.g.name(bob) + " blocks"));
        for (String x : strike) {
            steps.add("Anna: " + x);
        }
        steps.add("Bob: play Undying Tenacity [for]");
        s.turn("Anna", Phase.MINION).run(steps.toArray(String[]::new));
        assertTrue(s.g.log().contains(s.g.name(bob) + " will not go to torpor until combat ends"), log(s));
        assertEquals(Zone.TORPOR, s.c(bob).zone(), log(s));
    }

    /** Entombment [OBT]: the opponent is wounded; with Undying Tenacity it goes to torpor after combat (LSJ 20090622-2). */
    @Test
    void entombmentWoundsTheOpponent() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Andrew Emory", 5);
        s.hand("Anna", "Entombment");
        int bob = s.ready("Bob", "Aaron Bathurst", 4);
        tenacity(s, bob, "strike with Entombment [OBT]", "Aaron Bathurst");
    }

    /** Coma: the opponent is wounded; with Undying Tenacity it goes to torpor after combat (LSJ 20090622-2). */
    @Test
    void comaWoundsTheOpponent() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Apache Jones", 5);
        s.hand("Anna", "Coma");
        int bob = s.ready("Bob", "Aaron Bathurst", 4);
        tenacity(s, bob, "strike with Coma [DEM]");
    }

    /** Rowan Ring: the opponent is wounded; with Undying Tenacity it goes to torpor after combat (LSJ 20090622-2). */
    @Test
    void rowanRingWoundsTheOpponent() {
        Scenario s = Scenario.table("Anna", "Bob");
        int apache = s.ready("Anna", "Apache Jones", 5);
        int ring = s.on("Anna", "Rowan Ring", apache);
        int bob = s.ready("Bob", "Aaron Bathurst", 4);
        tenacity(s, bob, "Rowan Ring", "Aaron Bathurst");
        assertEquals(bob, s.c(ring).host(), log(s));
    }

    /** Rabbat: her strike to send a vampire to torpor wounds it (LSJ 20090622-2). */
    @Test
    void rabbatWoundsTheOpponent() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Rabbat, The Sewer Goddess", 7);
        int bob = s.ready("Bob", "Aaron Bathurst", 4);
        s.on("Bob", "Raven Spy", bob);
        s.on("Bob", "Mr. Winthrop", bob);
        tenacity(s, bob, "send to torpor or burn an ally");
    }

    /** Conceal on a Living Manse is directed at its controller, not at the minion's (LSJ 20090324). */
    @Test
    void concealIsDirectedAtTheManseController() {
        Scenario s = Scenario.table("Anna", "Bob", "Cara", "Dan");
        s.ready("Anna", "Antoine, The Lost", 5);
        s.hand("Anna", "Conceal");
        int colin = s.ready("Cara", "Colin Flynn", 3);
        int manse = s.on("Cara", "Living Manse", colin);
        s.ready("Bob", "Min-seo", 3);
        s.ready("Cara", "Yvette, The Hopeless", 3);
        s.turn("Anna", Phase.MINION).run("Anna: Antoine, The Lost plays Conceal [OBF]", "Anna: Living Manse");
        assertFalse(s.asked("Cara", "action.block").isEmpty(), log(s));
        assertTrue(s.asked("Bob", "action.block").isEmpty(), log(s));
        assertEquals(Zone.ASH_HEAP, s.c(manse).zone(), log(s));
    }

    /** Summon Soul [NEC] is removed from the game as it resolves, so Shroudsight cannot take it back (ANK 20170331). */
    @Test
    void summonSoulOutOfShroudsightsReach() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Rudolfo Giovanni", 3);
        s.hand("Anna", "Summon Soul", "Shroudsight");
        int soul = s.g.player(s.seat("Anna")).zone(Zone.HAND).getFirst();
        s.turn("Anna", Phase.MINION).run("Anna: Rudolfo Giovanni plays Summon Soul [NEC]",
                "Anna: play Shroudsight [NEC] with Rudolfo Giovanni", "Anna: yes");
        assertEquals(Zone.REMOVED, s.c(soul).zone(), log(s));
    }

    /** Set's Curse on Kherebutu: he is shuffled into his library and the Curse still becomes an ally (ANK 20200813). */
    @Test
    void setsCurseOnKherebutu() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Seren Sukardi", 7);
        int curse = s.card("Anna", "Set's Curse", Zone.HAND);
        int kher = s.ready("Bob", "Kherebutu", 3);
        s.turn("Anna", Phase.MINION).run("Anna: Seren Sukardi plays Set's Curse [ser]", "Anna: Kherebutu");
        assertEquals(Zone.LIBRARY, s.c(kher).zone(), log(s));
        assertEquals(Zone.READY, s.c(curse).zone(), log(s));
    }

    /** Violet Tremain: a strike for 2 with a Bundi is a hand strike, so her capacity reduction applies (LSJ 20090902). */
    @Test
    void violetWithBundi() {
        Scenario s = Scenario.table("Anna", "Bob");
        int violet = s.ready("Anna", "Violet Tremain", 6);
        s.on("Anna", "Bundi", violet);
        int colin = s.ready("Bob", "Colin Flynn", 3);
        s.turn("Anna", Phase.MINION).run("Anna: Violet Tremain bleeds Bob", "Bob: Colin Flynn blocks",
                "Anna: Bundi: hand strike at +1 damage");
        assertEquals(2, s.g.capacity(colin), log(s));
    }

    /** Bundi: preventing damage with it does not make its bearer strike with it (LSJ 19971215). */
    @Test
    void bundiPreventsWithoutStriking() {
        Scenario s = Scenario.table("Anna", "Bob");
        int violet = s.ready("Anna", "Violet Tremain", 6);
        s.on("Anna", "Bundi", violet);
        int colin = s.ready("Bob", "Colin Flynn", 3);
        s.on("Bob", "Bundi", colin);
        s.turn("Anna", Phase.MINION).run("Anna: Violet Tremain bleeds Bob", "Bob: Colin Flynn blocks",
                "Anna: Bundi: hand strike at +1 damage", "Bob: hand strike", "Bob: use Bundi \"prevent\"");
        assertTrue(s.g.log().contains("Colin Flynn strikes: hand strike"), log(s));
        assertEquals(2, s.c(colin).counters(), "1 damage after the prevention, mended: " + log(s));
    }

    /** Bundi's strike is a hand strike: it may be chosen under Immortal Grapple (LSJ 20071020). */
    @Test
    void bundiUnderImmortalGrapple() {
        Scenario s = Scenario.table("Anna", "Bob");
        int domenic = s.ready("Anna", "Domenic Giovanni", 4);
        s.on("Anna", "Bundi", domenic);
        s.hand("Anna", "Immortal Grapple");
        s.ready("Bob", "Colin Flynn", 3);
        s.turn("Anna", Phase.MINION).run("Anna: Domenic Giovanni bleeds Bob", "Bob: Colin Flynn blocks",
                "Anna: play Immortal Grapple [pot]", "Anna: Bundi: hand strike at +1 damage");
        assertTrue(s.g.log().contains("Domenic Giovanni strikes: Bundi: hand strike at +1 damage"), log(s));
    }
}
