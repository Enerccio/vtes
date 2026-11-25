package com.github.enerccio.vtes.engine;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Combat (Rulebook pp. 28-34) with the Milestone 1 combat cards, weapons and equipment. */
class CombatTest {

    static String log(Scenario s) {
        return String.join("\n", s.g.log());
    }

    static boolean offered(Scenario s, String kind, String label) {
        return s.asked.stream().filter(q -> q.kind().equals(kind))
                .anyMatch(q -> q.options().stream().anyMatch(o -> o.label().startsWith(label)));
    }

    /** Majesty [pre]: strike, combat ends; combat-ends strikes resolve first, so the opposing strike never does (p. 33). */
    @Test
    void majestyEndsCombatFirst() {
        Scenario s = Scenario.table("Anna", "Bob");
        int tamoszius = s.ready("Anna", "Tamoszius", 3);
        int ayelech = s.ready("Bob", "Ayelech", 3);
        s.hand("Anna", "Majesty");
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius bleeds Bob", "Bob: Ayelech blocks",
                "Anna: strike with Majesty [pre]");
        assertEquals(2, s.c(tamoszius).counters(), "Majesty's blood cost, no damage");
        assertEquals(3, s.c(ayelech).counters());
        assertTrue(s.c(tamoszius).locked());
        assertTrue(s.g.log().contains("combat ends"), log(s));
    }

    /** Majesty [PRE]: as above, and the vampire unlocks before combat ends. */
    @Test
    void superiorMajestyUnlocks() {
        Scenario s = Scenario.table("Anna", "Bob");
        int tamoszius = s.ready("Anna", "Tamoszius", 3);
        s.ready("Bob", "Ayelech", 3);
        s.hand("Anna", "Majesty");
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius bleeds Bob", "Bob: Ayelech blocks",
                "Anna: strike with Majesty [PRE]");
        assertFalse(s.c(tamoszius).locked());
    }

    /**
     * Apportation [THA], a maneuver to long range; Theft of Vitae, a ranged strike stealing blood, which is not damage
     * (p. 33); a hand strike does nothing at long range (p. 30).
     */
    @Test
    void longRangeTheft() {
        Scenario s = Scenario.table("Anna", "Bob");
        int tamoszius = s.ready("Anna", "Tamoszius", 3);
        int ayelech = s.ready("Bob", "Ayelech", 3);
        s.hand("Bob", "Apportation", "Theft of Vitae");
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius bleeds Bob", "Bob: Ayelech blocks",
                "Bob: play Apportation [THA] with Ayelech", "Bob: strike with Theft of Vitae [tha]");
        assertTrue(s.g.log().contains("range: long"), log(s));
        assertEquals(2, s.c(tamoszius).counters());
        assertEquals(4, s.c(ayelech).counters());
    }

    /**
     * .44 Magnum: its optional maneuver commits Ayelech to its 2R strike (pp. 29-30), so it is the only strike offered.
     * Kevlar Vest prevents 2 damage from a gun strike, once each combat.
     */
    @Test
    void magnumAgainstKevlar() {
        Scenario s = Scenario.table("Anna", "Bob");
        int tamoszius = s.ready("Anna", "Tamoszius", 3);
        int ayelech = s.ready("Bob", "Ayelech", 3);
        s.on("Anna", "Kevlar Vest", tamoszius);
        s.on("Bob", ".44 Magnum", ayelech);
        s.hand("Bob", "Theft of Vitae");
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius bleeds Bob", "Bob: Ayelech blocks",
                "Bob: use .44 Magnum", "Bob: .44 Magnum: 2R damage", "Anna: use Kevlar Vest");
        List<Question> strike = s.asked("Bob", "combat.strike");
        assertEquals(List.of(".44 Magnum: 2R damage"), strike.getFirst().options().stream().map(Question.Option::label).toList(),
                "committed to the Magnum's strike");
        assertEquals(3, s.c(tamoszius).counters(), "2 gun damage prevented");
        assertEquals(3, s.c(ayelech).counters(), "the hand strike misses at long range");
    }

    /**
     * Resist Earth's Grasp [cel]: in the press step, a press to continue: a second round (p. 32). Each round, both
     * hand strikes hit and each vampire mends 1 damage with 1 blood (p. 31).
     */
    @Test
    void pressForAnotherRound() {
        Scenario s = Scenario.table("Anna", "Bob");
        int tamoszius = s.ready("Anna", "Tamoszius", 4);
        int ayelech = s.ready("Bob", "Ayelech", 4);
        s.hand("Anna", "Resist Earth's Grasp");
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius bleeds Bob", "Bob: Ayelech blocks",
                "Anna: pass", "Anna: pass", "Anna: play Resist Earth's Grasp [cel] with Tamoszius", "Anna: press");
        assertTrue(s.g.log().contains("round 2"), log(s));
        assertEquals(1, s.c(tamoszius).counters(), "1 blood for Resist, 2 damage mended");
        assertEquals(2, s.c(ayelech).counters());
        assertEquals(List.of("press"), s.asked("Anna", "effect.either").getFirst().options().stream()
                .map(Question.Option::label).toList(), "in the press step only the press is usable");
    }

    /** A press to continue can be cancelled by the opponent's press (p. 32): combat ends after one round. */
    @Test
    void pressCancelled() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Tamoszius", 4);
        s.ready("Bob", "Kathy Glens", 4);
        s.hand("Anna", "Resist Earth's Grasp");
        s.hand("Bob", "Resist Earth's Grasp");
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius bleeds Bob", "Bob: Kathy Glens blocks",
                "Anna: pass", "Anna: pass", "Anna: play Resist Earth's Grasp [cel] with Tamoszius", "Anna: press",
                "Bob: play Resist Earth's Grasp [cel] with Kathy Glens", "Bob: press");
        assertTrue(s.g.log().contains("Kathy Glens presses to end combat"), log(s));
        assertFalse(s.g.log().contains("round 2"), log(s));
    }

    /** Flávio Gonçalves: once each combat he can strike: dodge, and takes nothing from the opposing hand strike. */
    @Test
    void flavioDodges() {
        Scenario s = Scenario.table("Anna", "Bob");
        int flavio = s.ready("Anna", "Flávio Gonçalves", 3);
        int ayelech = s.ready("Bob", "Ayelech", 3);
        s.turn("Anna", Phase.MINION).run("Anna: Flávio Gonçalves bleeds Bob", "Bob: Ayelech blocks",
                "Anna: Flávio Gonçalves: dodge");
        assertEquals(3, s.c(flavio).counters());
        assertEquals(3, s.c(ayelech).counters());
        assertTrue(s.g.log().contains("Flávio Gonçalves dodges Ayelech's strike"), log(s));
    }

    /** Unmended damage sends a vampire to torpor after all the damage (p. 31); two hand strikes resolve together. */
    @Test
    void woundedToTorpor() {
        Scenario s = Scenario.table("Anna", "Bob");
        int tamoszius = s.ready("Anna", "Tamoszius", 0 + 1);
        int ayelech = s.ready("Bob", "Ayelech", 0);
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius bleeds Bob", "Bob: Ayelech blocks");
        assertEquals(Zone.TORPOR, s.c(ayelech).zone());
        assertEquals(0, s.c(tamoszius).counters());
        assertEquals(Zone.READY, s.c(tamoszius).zone());
    }

    /**
     * Anesthetic Touch [OBE]: a hand strike with first strike, and combat ends right after its resolution. So it resolves
     * before the opposing strike, its damage is resolved, and combat ends before the opposing strike resolves (p. 34,
     * LSJ 20011210).
     */
    @Test
    void anestheticTouchFirstStrikeEndsCombatFirst() {
        Scenario s = Scenario.table("Anna", "Bob");
        int obeah = s.ready("Anna", "Test Obeah", 3);
        int ayelech = s.ready("Bob", "Ayelech", 3);
        s.hand("Anna", "Anesthetic Touch");
        s.turn("Anna", Phase.MINION).run("Anna: Test Obeah bleeds Bob", "Bob: Ayelech blocks",
                "Anna: strike with Anesthetic Touch [OBE]");
        assertEquals(2, s.c(ayelech).counters(), "1 damage, mended");
        assertEquals(3, s.c(obeah).counters(), "Ayelech's strike never resolved");
        assertTrue(s.g.log().contains("combat ends"), log(s));
    }

    /**
     * Anesthetic Touch [obe]: not a combat-ends strike, just a hand strike resolving with the other: both take damage,
     * mended as normal (LSJ 20011210-1, -3); then combat ends, with no press step.
     */
    @Test
    void anestheticTouchHandStrikeThenCombatEnds() {
        Scenario s = Scenario.table("Anna", "Bob");
        int obeah = s.ready("Anna", "Test Obeah", 3);
        int tamoszius = s.ready("Bob", "Tamoszius", 3);
        s.hand("Anna", "Anesthetic Touch");
        s.hand("Bob", "Resist Earth's Grasp");
        s.turn("Anna", Phase.MINION).run("Anna: Test Obeah bleeds Bob", "Bob: Tamoszius blocks",
                "Anna: strike with Anesthetic Touch [obe]");
        assertEquals(2, s.c(tamoszius).counters());
        assertEquals(2, s.c(obeah).counters());
        assertTrue(s.asked("Bob", "combat.press").isEmpty(), "combat ended after strike resolution: no press");
    }

    /** A dodge protects from the strike's damage but does not stop combat from ending after it (LSJ 20011210-2). */
    @Test
    void anestheticTouchDodgedStillEndsCombat() {
        Scenario s = Scenario.table("Anna", "Bob");
        int obeah = s.ready("Anna", "Test Obeah", 3);
        int flavio = s.ready("Bob", "Flávio Gonçalves", 3);
        s.hand("Anna", "Anesthetic Touch");
        s.hand("Bob", "Resist Earth's Grasp");
        s.turn("Anna", Phase.MINION).run("Anna: Test Obeah bleeds Bob", "Bob: Flávio Gonçalves blocks",
                "Anna: strike with Anesthetic Touch [obe]", "Bob: Flávio Gonçalves: dodge");
        assertEquals(3, s.c(flavio).counters(), "dodged");
        assertEquals(3, s.c(obeah).counters(), "a dodge deals no damage");
        assertTrue(s.asked("Bob", "combat.press").isEmpty(), "combat still ended: no press");
    }

    /** A dodge protects even from a first strike (p. 33): [OBE] dodged deals nothing, and combat still ends after it. */
    @Test
    void anestheticTouchFirstStrikeDodged() {
        Scenario s = Scenario.table("Anna", "Bob");
        int obeah = s.ready("Anna", "Test Obeah", 3);
        int flavio = s.ready("Bob", "Flávio Gonçalves", 3);
        s.hand("Anna", "Anesthetic Touch");
        s.hand("Bob", "Resist Earth's Grasp");
        s.turn("Anna", Phase.MINION).run("Anna: Test Obeah bleeds Bob", "Bob: Flávio Gonçalves blocks",
                "Anna: strike with Anesthetic Touch [OBE]", "Bob: Flávio Gonçalves: dodge");
        assertEquals(3, s.c(flavio).counters(), "dodged, first strike or not");
        assertEquals(3, s.c(obeah).counters());
        assertTrue(s.asked("Bob", "combat.press").isEmpty(), "combat ended after the strike's resolution");
    }

    /** A combat-ends strike resolves before everything, first strike included (p. 33): [OBE] never resolves. */
    @Test
    void majestyBeatsFirstStrike() {
        Scenario s = Scenario.table("Anna", "Bob");
        int obeah = s.ready("Anna", "Test Obeah", 3);
        int tamoszius = s.ready("Bob", "Tamoszius", 3);
        s.hand("Anna", "Anesthetic Touch");
        s.hand("Bob", "Majesty");
        s.turn("Anna", Phase.MINION).run("Anna: Test Obeah bleeds Bob", "Bob: Tamoszius blocks",
                "Anna: strike with Anesthetic Touch [OBE]", "Bob: strike with Majesty [pre]");
        assertEquals(2, s.c(tamoszius).counters(), "Majesty's cost only");
        assertEquals(3, s.c(obeah).counters());
    }

    /**
     * Anesthetic Touch is "only usable at close range", its [aus] dodge too, though a dodge is otherwise effective at
     * any range (p. 33): at long range it is not offered.
     */
    @Test
    void anestheticTouchOnlyAtCloseRange() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Ayelech", 3);
        s.ready("Bob", "Nassir", 3);
        s.hand("Anna", "Anesthetic Touch");
        s.hand("Bob", "Apportation");
        s.turn("Anna", Phase.MINION).run("Anna: Ayelech bleeds Bob", "Bob: Nassir blocks",
                "Bob: play Apportation [THA] with Nassir");
        assertFalse(offered(s, "combat.strike", "strike with Anesthetic Touch"), log(s));

        Scenario close = Scenario.table("Anna", "Bob");
        int ayelech = close.ready("Anna", "Ayelech", 3);
        close.ready("Bob", "Nassir", 3);
        close.hand("Anna", "Anesthetic Touch");
        close.turn("Anna", Phase.MINION).run("Anna: Ayelech bleeds Bob", "Bob: Nassir blocks",
                "Anna: strike with Anesthetic Touch [aus]");
        assertEquals(3, close.c(ayelech).counters(), "dodged Nassir's hand strike");
    }
}
