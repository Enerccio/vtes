package com.github.enerccio.vtes.engine;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Abilities of cards in play: in a phase, as an action is announced, during an action, and as actions of their own. */
class AbilitiesTest {

    static boolean offered(Scenario s, String label) {
        return s.asked.stream().anyMatch(q -> q.options().stream().anyMatch(o -> o.label().startsWith(label)));
    }

    /**
     * Hunting grounds: during your unlock phase a ready vampire you control can gain 1 blood, once each unlock phase
     * with each card ("During X, do Y", Rulebook p. 16), and a vampire gains blood from only one hunting ground each
     * turn. Academic Hunting Ground feeds a vampire of any clan (FAQ p. 47).
     */
    @Test
    void huntingGrounds() {
        Scenario s = Scenario.table("Anna", "Bob");
        int ayelech = s.ready("Anna", "Ayelech", 1);
        int tamoszius = s.ready("Anna", "Tamoszius", 1);
        s.card("Anna", "Academic Hunting Ground", Zone.IN_PLAY);
        s.card("Anna", "Society Hunting Ground", Zone.IN_PLAY);
        s.turn("Anna", Phase.UNLOCK).run("Anna: use Academic Hunting Ground", "Anna: Tamoszius",
                "Anna: use Society Hunting Ground");
        assertEquals(List.of("Ayelech"), s.labels(), "Tamoszius already gained blood from a hunting ground");
        s.run("Anna: Ayelech");
        assertEquals(2, s.c(ayelech).counters());
        assertEquals(2, s.c(tamoszius).counters());
        assertEquals(2, s.asked.stream().filter(q -> q.kind().equals("unlock")).count(),
                "each card once: after both, the unlock phase has nothing left to offer");
    }

    /** Camera Phone: a bleed at +1 bleed as an action of the equipment, directed at the prey by default, and the minion's one bleed action of the turn (Rulebook p. 20). */
    @Test
    void cameraPhone() {
        Scenario s = Scenario.table("Anna", "Bob", "Cid");
        int lauren = s.ready("Anna", "Lauren", 3);
        int phone = s.on("Anna", "Camera Phone", lauren);
        s.turn("Anna", Phase.MINION).run("Anna: useact:" + phone + ":0:" + lauren);
        assertEquals(28, s.pool("Bob"));
        s.c(lauren).locked = false;
        assertTrue(Abilities.actions(s.g, 0, List.of(lauren)).isEmpty(), "she has bled this turn");
    }

    /** Vessel: once during the bearer's controller's unlock phase, 1 blood to the pool or the other way (p. 16). */
    @Test
    void vessel() {
        Scenario s = Scenario.table("Anna", "Bob");
        int lauren = s.ready("Anna", "Lauren", 3);
        s.on("Anna", "Vessel", lauren);
        s.turn("Anna", Phase.UNLOCK).run("Anna: use Vessel", "Anna: blood_to_pool");
        assertEquals(31, s.pool("Anna"));
        assertEquals(2, s.c(lauren).counters());
        assertEquals(1, s.asked.stream().filter(q -> q.kind().equals("unlock")).count());
    }

    /** Arcane Library: lock it during your influence phase to add 1 blood to a Tremere in your uncontrolled region. */
    @Test
    void arcaneLibrary() {
        Scenario s = Scenario.table("Anna", "Bob");
        int lauren = s.uncontrolled("Anna", "Lauren", 0);
        s.uncontrolled("Anna", "Tamoszius", 0); // a Toreador: not a target
        int library = s.card("Anna", "Arcane Library", Zone.IN_PLAY);
        s.turn("Anna", Phase.INFLUENCE).answer("Anna: use Arcane Library");
        assertEquals(List.of("Lauren"), s.labels());
        s.run("Anna: Lauren");
        assertEquals(1, s.c(lauren).counters());
        assertTrue(s.c(library).locked());
        assertFalse(s.labels().stream().anyMatch(l -> l.startsWith("use Arcane Library")), "locked: no second use");
    }

    /** Chantry: lock it and burn 1 pool or 1 blood of a ready Tremere to move a Tremere from torpor to ready. */
    @Test
    void chantry() {
        Scenario s = Scenario.table("Anna", "Bob");
        int nassir = s.ready("Anna", "Nassir", 2);
        int lauren = s.card("Anna", "Lauren", Zone.TORPOR);
        int chantry = s.card("Anna", "Chantry", Zone.IN_PLAY);
        s.turn("Anna", Phase.MASTER).run("Anna: use Chantry", "Anna: Lauren", "Anna: burn_blood", "Anna: Nassir");
        assertEquals(Zone.READY, s.c(lauren).zone());
        assertEquals(1, s.c(nassir).counters());
        assertEquals(30, s.pool("Anna"));
        assertTrue(s.c(chantry).locked());
    }

    /** Wasserschloss: store blood in the master phase (one Tremere each turn), release it in the influence phase. */
    @Test
    void wasserschloss() {
        Scenario s = Scenario.table("Anna", "Bob");
        int nassir = s.ready("Anna", "Nassir", 3);
        int lauren = s.uncontrolled("Anna", "Lauren", 1);
        int castle = s.card("Anna", "Wasserschloss Anif, Austria", Zone.IN_PLAY);
        s.c(castle).counters = 2;
        s.turn("Anna", Phase.MASTER).run("Anna: use Wasserschloss Anif, Austria \"store blood\"", "Anna: Nassir");
        assertEquals(2, s.c(nassir).counters());
        assertEquals(3, s.c(castle).counters());
        assertEquals(1, s.asked.stream().filter(q -> q.kind().equals("master")).count(), "one Tremere each turn");
        s.turn("Anna", Phase.INFLUENCE).run("Anna: use Wasserschloss Anif, Austria \"release\"", "Anna: Lauren");
        assertEquals(4, s.c(lauren).counters());
        assertEquals(0, s.c(castle).counters());
    }

    /** Wider View: 1 transfer to draw a crypt card and remove one from the uncontrolled region; 4 to cash it in. */
    @Test
    void widerView() {
        Scenario s = Scenario.table("Anna", "Bob");
        int lauren = s.uncontrolled("Anna", "Lauren", 0);
        s.crypt("Anna", "Nassir");
        int view = s.card("Anna", "Wider View", Zone.IN_PLAY);
        s.turn("Anna", Phase.INFLUENCE).run("Anna: use Wider View \"draw from crypt\"", "Anna: Lauren");
        assertEquals(Zone.REMOVED, s.c(lauren).zone());
        assertEquals(3, s.g.player(0).transfers);
        assertFalse(s.labels().stream().anyMatch(l -> l.contains("cash in")), "3 transfers left: no cash in");
        assertEquals(Zone.IN_PLAY, s.c(view).zone());
    }

    /**
     * Creepshow Casino: lock it as one of your vampires announces an undirected action, for +1 stealth even if not
     * needed. Played as the action is announced, before other cards (p. 24); not on a directed action.
     */
    @Test
    void creepshowCasino() {
        Scenario s = Scenario.table("Anna", "Bob");
        int tamoszius = s.ready("Anna", "Tamoszius", 2);
        s.ready("Bob", "Lauren", 2);
        s.card("Anna", "Creepshow Casino", Zone.IN_PLAY);
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius hunts", "Anna: use Creepshow Casino", "Bob: Lauren blocks");
        assertEquals(1, s.asked("Anna", "action.announced").size());
        assertTrue(s.g.log().contains("Lauren fails to block"), String.join("\n", s.g.log()));
        assertEquals(3, s.c(tamoszius).counters());

        Scenario bleed = Scenario.table("Anna", "Bob");
        bleed.ready("Anna", "Tamoszius", 2);
        bleed.card("Anna", "Creepshow Casino", Zone.IN_PLAY);
        bleed.turn("Anna", Phase.MINION).run("Anna: Tamoszius bleeds Bob");
        assertTrue(bleed.asked("Anna", "action.announced").isEmpty(), "a bleed is directed");
    }

    /** Bowl of Convergence: +1 intercept with [aus]; with [AUS], burn 1 blood for +1 intercept, only when needed. */
    @Test
    void bowlOfConvergence() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Tamoszius", 2);
        int ayelech = s.ready("Bob", "Ayelech", 3);
        s.on("Bob", "Bowl of Convergence", ayelech);
        s.card("Anna", "Creepshow Casino", Zone.IN_PLAY);
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius hunts", "Anna: use Creepshow Casino", "Bob: Ayelech blocks",
                "Bob: use Bowl of Convergence");
        assertTrue(s.g.log().contains("Tamoszius is blocked by Ayelech"), String.join("\n", s.g.log()));
        assertEquals(1, s.asked("Bob", "block.intercept").size(), "intercept 1 against stealth 2: needed once");
    }

    /** Bowl of Convergence's [AUS] intercept is "during an action": once each action (Rulebook p. 16). */
    @Test
    void bowlOfConvergenceOnceEachAction() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Tamoszius", 3);
        int ayelech = s.ready("Bob", "Ayelech", 3);
        s.on("Bob", "Bowl of Convergence", ayelech);
        s.card("Anna", "Creepshow Casino", Zone.IN_PLAY);
        s.hand("Anna", "Resist Earth's Grasp");
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius hunts", "Anna: use Creepshow Casino", "Bob: Ayelech blocks",
                "Bob: use Bowl of Convergence", "Anna: play Resist Earth's Grasp [CEL] with Tamoszius");
        assertTrue(s.g.log().contains("Ayelech fails to block"), String.join("\n", s.g.log()));
        assertEquals(1, s.asked.stream().filter(q -> q.options().stream().anyMatch(o -> o.label().startsWith("use Bowl")))
                .count(), "not offered again after the stealth went up");
    }

    /**
     * Pentex(TM) Subversion: any minion but the bearer can burn it as a (D) action, directed at its controller (the
     * Methuselah who played it, Rulebook p. 9), who may block.
     */
    @Test
    void pentexBurnAction() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Ayelech", 3);
        int tamoszius = s.ready("Bob", "Tamoszius", 3);
        s.ready("Bob", "Lauren", 3);
        int pentex = s.on("Anna", "Pentex(TM) Subversion", tamoszius);
        assertEquals(0, s.g.controller(pentex));
        s.turn("Bob", Phase.MINION).answer("Bob: Lauren burns Pentex(TM) Subversion");
        assertFalse(s.asked.getFirst().options().stream().anyMatch(o -> o.label().startsWith("Tamoszius burns")));
        s.run("Anna: no block");
        assertEquals(Zone.ASH_HEAP, s.c(pentex).zone());
        assertEquals(1, s.asked("Anna", "action.block").size(), "directed at Anna");
    }

    /**
     * Toreador Grand Ball: one Toreador is locked and does not unlock as normal; another cannot be blocked except
     * when bleeding.
     */
    @Test
    void toreadorGrandBall() {
        Scenario s = Scenario.table("Anna", "Bob");
        int tamoszius = s.ready("Anna", "Tamoszius", 3);
        s.ready("Anna", "Bret Stryker", 3);
        s.ready("Bob", "Lauren", 3);
        s.hand("Anna", "Toreador Grand Ball");
        s.turn("Anna", Phase.MASTER).run("Anna: play Toreador Grand Ball", "Anna: Tamoszius", "Anna: Bret Stryker",
                "Anna: Bret Stryker hunts");
        assertTrue(s.c(tamoszius).locked());
        assertTrue(s.asked("Bob", "action.block").isEmpty(), "Bret's hunt cannot be blocked");
        s.turn("Anna", Phase.UNLOCK, 5).run("Anna: Bret Stryker bleeds Bob", "Bob: no block");
        assertTrue(s.c(tamoszius).locked(), "does not unlock as normal");
        assertEquals(1, s.asked("Bob", "action.block").size(), "a bleed can be blocked");
        assertFalse(s.labels().stream().anyMatch(l -> l.startsWith("Tamoszius")), "still locked: no action");
    }

    /** Shaal Fragment: "Any vampire can steal this equipment as a (D) action". The acting vampire need not bear it, unlike in G00139. */
    @Test
    void equipmentStolenByItsOwnAction() {
        Scenario s = Scenario.table("Anna", "Bob");
        int angel = s.ready("Anna", "Angel", 2);
        int anson = s.ready("Bob", "Anson", 3);
        int shaal = s.on("Bob", "Shaal Fragment", anson);
        s.turn("Anna", Phase.MINION).g.next();
        String steal = s.labels().stream().filter(l -> l.contains("Shaal Fragment")).findFirst().orElseThrow(() -> new AssertionError(s.labels().toString()));
        s.answer("Anna: " + steal);
        s.run();
        assertEquals(angel, s.c(shaal).host, String.join("\n", s.g.log()));
        assertTrue(s.c(anson).attached.isEmpty());
    }
}
