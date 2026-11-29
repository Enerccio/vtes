package com.github.enerccio.vtes.engine;

import com.github.enerccio.vtes.cards.Card;
import com.github.enerccio.vtes.cards.CardDatabase;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static com.github.enerccio.vtes.engine.DeckRulingsTest.asked;
import static com.github.enerccio.vtes.engine.DeckRulingsTest.log;
import static com.github.enerccio.vtes.engine.DeckRulingsTest.offered;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The vampires of Jyhad (1994), the first set: every one is scripted and runs, and each kernel piece they brought has a
 * scenario with the vampire that uses it.
 */
class JyhadCryptTest {

    static List<Card> jyhad(boolean crypt) {
        CardDatabase db = CardDatabase.load(Path.of(System.getProperty("vtes.root", "..")));
        return db.all().stream().filter(c -> c.inSet("Jyhad") && (c instanceof Card.Crypt) == crypt).toList();
    }

    @Test
    void everyJyhadVampireRuns() {
        List<Card> crypt = jyhad(true);
        assertEquals(111, crypt.size());
        List<String> problems = new ArrayList<>();
        for (Card c : crypt) {
            var p = Scenario.REGISTRY.find(c.id());
            if (p.isEmpty()) {
                problems.add(c.name() + ": no script");
            } else {
                RunnableCardsTest.missing(p.get()).forEach(m -> problems.add(c.name() + ": " + m));
            }
        }
        assertEquals(List.of(), problems);
    }

    /** Anneke may block an action of her predator's predator: the seating restriction is lifted. */
    @Test
    void annekeBlocksAnySeat() {
        Scenario s = Scenario.table("Anna", "Bob", "Cid", "Dee");
        s.ready("Anna", "Tamoszius", 3);
        s.ready("Cid", "Anneke", 10); // across the table from Anna: neither prey nor predator
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius bleeds Bob", "Cid: Anneke blocks");
        assertTrue(s.g.log().stream().anyMatch(l -> l.contains("Anneke") && l.contains("block")), log(s));
    }

    /** Black Cat equips a .44 Magnum for 1 pool instead of 2. */
    @Test
    void blackCatPaysLessForEquipment() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Black Cat", 5);
        s.hand("Anna", ".44 Magnum");
        s.ready("Bob", "Tamoszius", 3);
        s.turn("Anna", Phase.MINION).run("Anna: Black Cat equips with .44 Magnum", "Bob: no block");
        assertEquals(29, s.pool("Anna"), log(s));
    }

    /** Jazz takes the Edge from the central area as a +1 stealth action; with the Edge held, no such action. */
    @Test
    void jazzTakesTheEdge() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Jazz Wentworth", 5);
        s.ready("Bob", "Tamoszius", 3);
        s.turn("Anna", Phase.MINION).run("Anna: take the Edge", "Bob: no block");
        assertEquals("Anna", s.edge(), log(s));
        Scenario t = Scenario.table("Anna", "Bob");
        t.ready("Anna", "Jazz Wentworth", 5);
        t.edge("Bob");
        t.turn("Anna", Phase.MINION).run();
        assertFalse(offered(t, "Anna", "take the Edge"), asked(t));
    }

    /** Lucian's strike takes the opposing minion's equipment. */
    @Test
    void lucianStealsEquipment() {
        Scenario s = Scenario.table("Anna", "Bob");
        int lucian = s.ready("Anna", "Lucian", 10);
        int tamoszius = s.ready("Bob", "Tamoszius", 3);
        int magnum = s.on("Bob", ".44 Magnum", tamoszius);
        s.turn("Anna", Phase.MINION).run("Anna: Lucian bleeds Bob", "Bob: Tamoszius blocks", "Anna: steal equipment",
                "Anna: .44 Magnum");
        assertEquals(lucian, s.c(magnum).host, log(s));
    }

    /** Crusher's dodge costs 1 blood, once each combat. */
    @Test
    void crusherDodgesForABlood() {
        Scenario s = Scenario.table("Anna", "Bob");
        int crusher = s.ready("Anna", "Crusher", 5);
        s.ready("Bob", "Tamoszius", 3);
        s.turn("Anna", Phase.MINION).run("Anna: Crusher bleeds Bob", "Bob: Tamoszius blocks", "Anna: Crusher: dodge");
        assertEquals(4, s.c(crusher).counters(), log(s));
        assertTrue(s.g.log().contains("Crusher dodges Tamoszius's strike"), log(s));
    }

    /** Dr. Jest, unlocked as the turn began, makes the prey discard at random, then draw back up. */
    @Test
    void drJestDiscardsAtRandom() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Dr. Jest", 8);
        s.hand("Bob", "Deflection", "Bonding");
        s.library("Bob", "Majesty");
        s.turn("Anna", Phase.UNLOCK).run("Anna: use Dr. Jest");
        assertTrue(s.g.log().stream().anyMatch(l -> l.contains("discards") && l.contains("at random")), log(s));
        assertEquals(2, s.g.player(s.seat("Bob")).zone(Zone.HAND).size(), log(s));
        // locked as the turn began: not offered, though the unlock phase unlocks him
        Scenario t = Scenario.table("Anna", "Bob");
        int jest = t.ready("Anna", "Dr. Jest", 8);
        t.c(jest);
        t.g.card(jest).locked = true;
        t.hand("Bob", "Deflection");
        t.turn("Anna", Phase.UNLOCK).run();
        assertFalse(offered(t, "Anna", "Dr. Jest"), asked(t));
    }

    /** Heather takes the Edge's pool as a blood. */
    @Test
    void heatherTakesTheEdgePool() {
        Scenario s = Scenario.table("Anna", "Bob");
        int heather = s.ready("Anna", "Heather Florent, The Opportunist", 3);
        s.edge("Anna");
        s.turn("Anna", Phase.UNLOCK).run("Anna: moved to Heather");
        assertEquals(4, s.c(heather).counters(), log(s));
        assertEquals(30, s.pool("Anna"), log(s));
    }

    /** Justine doesn't lock when she blocks a vampire with capacity below 4, and does against an older one. */
    @Test
    void justineStaysUnlocked() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Uriah Winter", 1); // capacity 1
        int justine = s.ready("Bob", "Justine, Elder of Dallas", 8);
        s.turn("Anna", Phase.MINION).run("Anna: Uriah Winter bleeds Bob", "Bob: Justine, Elder of Dallas blocks");
        assertFalse(s.c(justine).locked(), log(s));
        Scenario t = Scenario.table("Anna", "Bob");
        t.ready("Anna", "Tamoszius", 3);
        int j2 = t.ready("Bob", "Justine, Elder of Dallas", 8);
        t.turn("Anna", Phase.MINION).run("Anna: Tamoszius bleeds Bob", "Bob: Justine, Elder of Dallas blocks");
        assertTrue(t.c(j2).locked(), log(t));
    }

    /** Mariel locks to end a combat she is not in; each combatant takes 1 unpreventable damage after it ends. */
    @Test
    void marielEndsACombat() {
        Scenario s = Scenario.table("Anna", "Bob", "Cid");
        int tamoszius = s.ready("Anna", "Tamoszius", 3);
        int ayelech = s.ready("Bob", "Ayelech", 3);
        int mariel = s.ready("Cid", "Mariel, Lady Thunder", 7);
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius bleeds Bob", "Bob: Ayelech blocks", "Cid: use Mariel");
        assertTrue(s.c(mariel).locked(), log(s));
        assertEquals(2, s.c(tamoszius).counters(), log(s));
        assertEquals(2, s.c(ayelech).counters(), log(s));
    }

    /** Melissa gains a blood whenever any Methuselah burns the Edge for a vote. */
    @Test
    void melissaGainsWhenTheEdgeIsBurned() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Arika", 11);
        s.hand("Anna", "Kine Resources Contested");
        int melissa = s.ready("Bob", "Melissa Barton", 2);
        s.edge("Bob");
        s.turn("Anna", Phase.MINION).run("Anna: Arika plays Kine Resources Contested", "Bob: no block",
                "Anna: 1 point to Bob", "Anna: 1 point to Bob", "Anna: 1 point to Bob", "Anna: 1 point to Anna",
                "Bob: burn the Edge: 1 vote for");
        assertEquals(3, s.c(melissa).counters(), log(s));
    }

    /** Merrill treats 1 aggravated damage as normal, which he can mend. */
    @Test
    void merrillTreatsAggravatedAsNormal() {
        Scenario s = Scenario.table("Anna", "Bob");
        int tamoszius = s.ready("Anna", "Tamoszius", 3);
        s.on("Anna", "Flamethrower", tamoszius);
        int merrill = s.ready("Bob", "Merrill Molitor", 3);
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius bleeds Bob", "Bob: Merrill Molitor blocks",
                "Anna: Flamethrower: 2R aggravated damage", "Bob: use Merrill");
        assertTrue(s.g.log().contains("Merrill Molitor treats 1 aggravated damage as normal"), log(s));
        // 1 aggravated and 1 normal: the normal one mended with 1 blood, the aggravated one sends him to torpor
        assertEquals(Zone.TORPOR, s.c(merrill).zone(), log(s));
    }

    /** Astrid's Tremere cast their votes with her when the results are tallied. */
    @Test
    void astridsTremereVoteWithHer() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Arika", 11);
        s.hand("Anna", "Kine Resources Contested");
        s.ready("Anna", "Ulugh Beg, The Watcher", 9); // a Tremere justicar: 3 votes
        s.ready("Bob", "Astrid Thomas", 7); // primogen: 1 vote
        s.turn("Anna", Phase.MINION).run("Anna: Arika plays Kine Resources Contested", "Bob: no block",
                "Anna: 1 point to Bob", "Anna: 1 point to Bob", "Anna: 1 point to Bob", "Anna: 1 point to Anna",
                "Anna: Arika: 4 votes for", "Anna: Ulugh Beg, The Watcher: 3 votes for",
                "Anna: Kine Resources Contested: 1 vote for", "Bob: Astrid Thomas: 1 vote against");
        assertTrue(s.g.log().contains("Ulugh Beg, The Watcher casts its votes with Astrid Thomas"), log(s));
        assertTrue(s.g.log().contains("the referendum passes, 5 to 4"), log(s));
    }

    /** Tusk lets his Methuselah see the top card of their library while he is ready. */
    @Test
    void tuskSeesTheTopCard() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Tusk, The Talebearer", 6);
        s.library("Anna", "Majesty", "Deflection");
        PlayerView anna = new PlayerView(s.g, s.seat("Anna"));
        int top = anna.seenTop(s.seat("Anna"), Zone.LIBRARY);
        assertTrue(top >= 0);
        assertEquals("Majesty", anna.cardName(top));
        assertEquals(-1, new PlayerView(s.g, s.seat("Bob")).seenTop(s.seat("Anna"), Zone.LIBRARY));
    }

    /** Uriah goes to the prey if the prey has more pool as the unlock phase begins. */
    @Test
    void uriahGoesToThePrey() {
        Scenario s = Scenario.table("Anna", "Bob");
        int uriah = s.ready("Anna", "Uriah Winter", 1);
        s.pool("Anna", 10);
        s.turn("Anna", Phase.UNLOCK).run();
        assertEquals(s.seat("Bob"), s.g.controller(uriah), log(s));
    }

    /** Navar cannot block an older vampire. */
    @Test
    void navarCannotBlockOlder() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Tamoszius", 3);
        s.ready("Bob", "Navar McClaren", 1);
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius bleeds Bob");
        assertFalse(offered(s, "Bob", "Navar McClaren blocks"), asked(s));
    }

    /** Anson gives two master phase actions while ready. */
    @Test
    void ansonGivesTwoMasterPhaseActions() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Anson", 8);
        s.hand("Anna", "Anarch Revolt", "Fortschritt Library");
        s.turn("Anna", Phase.MASTER).run("Anna: play Anarch Revolt", "Anna: play Fortschritt Library");
        assertTrue(s.g.log().contains("Anna: play Fortschritt Library"), log(s));
        // without him, one
        Scenario t = Scenario.table("Anna", "Bob");
        t.ready("Anna", "Arika", 11);
        t.hand("Anna", "Anarch Revolt", "Fortschritt Library");
        t.turn("Anna", Phase.MASTER).run("Anna: play Anarch Revolt");
        assertFalse(t.g.log().contains("Anna: play Fortschritt Library"), log(t));
        assertEquals(1, t.asked("Anna", "master").size(), "one master phase action: " + asked(t));
    }

    /** With Democritus ready, a Methuselah contesting a card with his pays 2 pool a turn to go on. */
    @Test
    void democritusRaisesTheContestCost() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Democritus", 10);
        s.card("Anna", "Elder Library", Zone.IN_PLAY);
        s.card("Bob", "Elder Library", Zone.HAND);
        s.turn("Bob", Phase.MASTER).run("Bob: play Elder Library");
        s.turn("Bob", Phase.UNLOCK).run("Bob: pay 2 pool to go on contesting Elder Library");
        assertEquals(27, s.pool("Bob"), "1 for the card, 2 for the contest: " + log(s));
        s.turn("Anna", Phase.UNLOCK).run("Anna: pay 1 pool to go on contesting Elder Library");
        assertEquals(29, s.pool("Anna"), log(s));
    }

    /** Gunther burns 1 blood to unlock in his Methuselah's discard phase. */
    @Test
    void guntherUnlocksInTheDiscardPhase() {
        Scenario s = Scenario.table("Anna", "Bob");
        int gunther = s.ready("Anna", "Gunther, Beast Lord", 4);
        s.g.card(gunther).locked = true;
        s.turn("Anna", Phase.DISCARD).run("Anna: use Gunther");
        assertFalse(s.c(gunther).locked(), log(s));
        assertEquals(3, s.c(gunther).counters(), log(s));
    }

    /** Sabine moves 1 blood to another Tremere in the unlock phase. */
    @Test
    void sabineMovesBloodToATremere() {
        Scenario s = Scenario.table("Anna", "Bob");
        int sabine = s.ready("Anna", "Sabine Lafitte", 3);
        int astrid = s.ready("Anna", "Astrid Thomas", 1);
        s.turn("Anna", Phase.UNLOCK).run("Anna: use Sabine", "Anna: Astrid Thomas");
        assertEquals(2, s.c(sabine).counters(), log(s));
        assertEquals(2, s.c(astrid).counters(), log(s));
    }

    /** Wynn enters combat with a vampire of his prey as a +1 stealth (D) action. */
    @Test
    void wynnEntersCombat() {
        Scenario s = Scenario.table("Anna", "Bob");
        int wynn = s.ready("Anna", "Wynn", 5);
        int tamoszius = s.ready("Bob", "Tamoszius", 3);
        s.turn("Anna", Phase.MINION).run("Anna: enter combat", "Anna: Bob", "Anna: Tamoszius", "Bob: no block");
        assertTrue(s.g.log().contains("combat: Wynn and Tamoszius"), log(s));
        assertEquals(2, s.c(tamoszius).counters(), log(s));
        assertEquals(4, s.c(wynn).counters(), log(s));
    }

    // ---- the rulings ------------------------------------------------------------------------------------------------

    /** Anneke lifts only the seating: a vampire Seduction keeps from blocking can't (RTR 20020501). */
    @Test
    void annekeKeepsTheOtherRestrictions() {
        Scenario s = Scenario.table("Anna", "Bob", "Cid", "Dee");
        s.ready("Anna", "Arika", 11);
        s.hand("Anna", "Seduction");
        s.ready("Cid", "Anneke", 10);
        s.turn("Anna", Phase.MINION).run("Anna: Arika bleeds Bob", "Anna: play Seduction [dom] with Arika", "Anna: Anneke");
        assertFalse(offered(s, "Cid", "Anneke blocks"), asked(s));
    }

    /** A Tremere that casts nothing stays out of it: only the Tremere who cast votes follow Astrid (RTR 19941006). */
    @Test
    void astridLeavesAbstainersOut() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Arika", 11);
        s.hand("Anna", "Kine Resources Contested");
        s.ready("Anna", "Ulugh Beg, The Watcher", 9);
        s.ready("Bob", "Astrid Thomas", 7);
        s.turn("Anna", Phase.MINION).run("Anna: Arika plays Kine Resources Contested", "Bob: no block",
                "Anna: 1 point to Bob", "Anna: 1 point to Bob", "Anna: 1 point to Bob", "Anna: 1 point to Anna",
                "Anna: Arika: 4 votes for", "Anna: Kine Resources Contested: 1 vote for", "Anna: done voting",
                "Bob: Astrid Thomas: 1 vote against");
        assertTrue(s.g.log().contains("the referendum passes, 5 to 1"), log(s));
    }

    /** Democritus doesn't touch a title contest, paid in blood (RTR 19950509). */
    @Test
    void democritusLeavesTitleContestsAlone() {
        Scenario s = Scenario.table("Anna", "Bob");
        int arika = s.ready("Anna", "Arika", 5);
        s.on("Anna", "Praxis Seizure: Berlin", arika);
        int ayelech = s.ready("Bob", "Ayelech", 3);
        s.on("Bob", "Praxis Seizure: Berlin", ayelech);
        s.ready("Bob", "Democritus", 10);
        s.turn("Anna", Phase.UNLOCK).run("Anna: Arika pays 1 blood to contest the title");
        assertEquals(4, s.c(arika).counters(), log(s));
        assertEquals(30, s.pool("Anna"), log(s));
    }

    /** Igo's hunt has no stealth, so a blocker with no intercept may block it; another vampire's hunt has +1. */
    @Test
    void igoHuntsWithNoStealth() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Igo the Hungry", 1);
        s.ready("Bob", "Tamoszius", 3);
        s.turn("Anna", Phase.MINION).run("Anna: Igo the Hungry hunts", "Bob: Tamoszius blocks");
        assertTrue(s.g.log().contains("Igo the Hungry is blocked by Tamoszius"), log(s));
    }

    /** Uriah defects from torpor too, and stays in torpor (RTR 19941109). */
    @Test
    void uriahDefectsFromTorpor() {
        Scenario s = Scenario.table("Anna", "Bob");
        int uriah = s.torpor("Anna", "Uriah Winter", 0);
        s.pool("Anna", 10);
        s.turn("Anna", Phase.UNLOCK).run();
        assertEquals(s.seat("Bob"), s.g.controller(uriah), log(s));
        assertEquals(Zone.TORPOR, s.c(uriah).zone(), log(s));
    }

    /** Marty's press is used in the press step, for 1 blood (PIB 20150121). */
    @Test
    void martyPressesForABlood() {
        Scenario s = Scenario.table("Anna", "Bob");
        int marty = s.ready("Anna", "Marty Lechtansi", 5);
        s.ready("Bob", "Tamoszius", 6);
        s.turn("Anna", Phase.MINION).run("Anna: Marty Lechtansi bleeds Bob", "Bob: Tamoszius blocks", "Anna: use Marty");
        assertTrue(s.asked("Anna", "combat.press").size() >= 1, asked(s));
        assertTrue(s.asked("Anna", "combat.before_range").stream().noneMatch(q -> q.options().stream()
                .anyMatch(o -> o.label().contains("Marty"))), "not before range: " + asked(s));
        assertTrue(s.g.log().stream().anyMatch(l -> l.contains("round 2") || l.contains("presses")), log(s));
        assertTrue(s.c(marty).counters() <= 4, log(s));
    }

    /** Target Vitals' 2 more stay aggravated: Merrill treats only 1 as normal (LSJ 20100527). */
    @Test
    void merrillAgainstTargetVitals() {
        Scenario s = Scenario.table("Anna", "Bob");
        int tamoszius = s.ready("Anna", "Tamoszius", 3);
        s.on("Anna", "Flamethrower", tamoszius);
        s.hand("Anna", "Target Vitals");
        int merrill = s.ready("Bob", "Merrill Molitor", 5);
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius bleeds Bob", "Bob: Merrill Molitor blocks",
                "Anna: Flamethrower: 2R aggravated damage", "Anna: Target Vitals", "Bob: use Merrill");
        assertTrue(s.g.log().contains("Merrill Molitor treats 1 aggravated damage as normal"), log(s));
        // 4 aggravated, 1 of them normal now: that one mended with 1 blood; the first aggravated one wounds him, and
        // each further one burns 1 blood (Rulebook p. 32): 5 - 1 - 2
        assertEquals(Zone.TORPOR, s.c(merrill).zone(), log(s));
        assertEquals(2, s.c(merrill).counters(), log(s));
    }
}
