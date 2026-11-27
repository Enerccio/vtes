package com.github.enerccio.vtes.engine;

import org.junit.jupiter.api.Test;

import java.util.List;

import static com.github.enerccio.vtes.engine.DeckRulingsTest.asked;
import static com.github.enerccio.vtes.engine.DeckRulingsTest.log;
import static com.github.enerccio.vtes.engine.DeckRulingsTest.offered;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Rulings of the Milestone 6 "Magebabes" deck that no other scenario covered, with the kernel pieces they needed. */
class MagebabesRulingsTest {

    private static boolean onIt(Scenario s, int card, int host) {
        return s.c(card).zone() == Zone.ON_CARD && s.c(card).host == host;
    }

    // ---- Camarilla's Iron Fist -----------------------------------------------------------------------------------

    /** Camarilla's Iron Fist can't be played with only one opponent left (LSJ 20100129): two others are needed. */
    @Test
    void ironFistNeedsTwoOthers() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Mistress Fanchon", 6);
        s.hand("Anna", "Camarilla's Iron Fist");
        s.turn("Anna", Phase.MINION).run();
        assertFalse(s.labels().stream().anyMatch(l -> l.contains("Iron Fist")), s.labels().toString());

        Scenario t = Scenario.table("Anna", "Bob", "Carol");
        t.ready("Anna", "Mistress Fanchon", 6);
        t.hand("Anna", "Camarilla's Iron Fist");
        t.turn("Anna", Phase.MINION).run();
        assertTrue(t.labels().stream().anyMatch(l -> l.contains("Iron Fist")), t.labels().toString());
    }

    /**
     * Camarilla's Iron Fist: no point to the chosen Methuselah, and not all 5 to one Methuselah (ANK 20241106); the
     * chosen one gains 1 pool.
     */
    @Test
    void ironFistAllocation() {
        Scenario s = Scenario.table("Anna", "Bob", "Carol", "Dave");
        s.ready("Anna", "Mistress Fanchon", 6);
        s.hand("Anna", "Camarilla's Iron Fist");
        s.pool("Bob", 20);
        s.pool("Carol", 20);
        s.pool("Dave", 20);
        s.turn("Anna", Phase.MINION).run("Anna: Mistress Fanchon plays Camarilla's Iron Fist", "Anna: Bob",
                "Anna: 1 point to Carol", "Anna: 1 point to Carol", "Anna: 1 point to Carol", "Anna: 1 point to Carol");
        assertFalse(s.labels().contains("1 point to Carol"), "two or more recipients: " + s.labels());
        s.run("Anna: 1 point to Dave", "Anna: Mistress Fanchon: 4 votes for");
        assertFalse(offered(s, "Anna", "1 point to Bob"), asked(s));
        assertEquals(21, s.pool("Bob"), log(s));
        assertEquals(16, s.pool("Carol"), log(s));
        assertEquals(19, s.pool("Dave"), log(s));
    }

    // ---- Telepathic Vote Counting, Gerald Windham, Camarilla Conclave, Dr. John Dee, Closed Session ----------------

    /**
     * Telepathic Vote Counting [aus] may be played after votes have been cast (LSJ 19980130); the referendum's results
     * are not tallied (LSJ 20010209), and the acting Methuselah's political action card goes back to their hand.
     */
    @Test
    void telepathicVoteCountingAfterVotes() {
        Scenario s = Scenario.table("Anna", "Bob", "Carol");
        s.ready("Anna", "Mistress Fanchon", 6);
        int fist = s.card("Anna", "Camarilla's Iron Fist", Zone.HAND);
        s.hand("Anna", "Telepathic Vote Counting");
        s.pool("Bob", 20);
        s.turn("Anna", Phase.MINION).run("Anna: Mistress Fanchon plays Camarilla's Iron Fist", "Anna: Bob",
                "Anna: 1 point to Carol", "Anna: 1 point to Carol", "Anna: 1 point to Anna", "Anna: 1 point to Anna",
                "Anna: 1 point to Anna", "Anna: Mistress Fanchon: 4 votes for", "Anna: Telepathic Vote Counting [aus]");
        assertTrue(s.g.log().contains("the referendum is cancelled"), log(s));
        assertEquals(20, s.pool("Bob"), "nothing tallied: " + log(s));
        assertEquals(Zone.HAND, s.c(fist).zone(), log(s));
    }

    /**
     * Gerald Windham's ability gives him votes but no title (ANK 20190725): he casts them, and can't play a card that
     * requires a titled vampire.
     */
    @Test
    void geraldWindhamVotesWithoutATitle() {
        Scenario s = Scenario.table("Anna", "Bob", "Carol");
        s.ready("Anna", "Gerald Windham", 6);
        s.ready("Anna", "Mistress Fanchon", 6);
        s.hand("Anna", "Camarilla's Iron Fist");
        s.ready("Bob", "Dr. John Dee", 4); // a prince
        s.turn("Anna", Phase.MINION).run();
        assertFalse(s.labels().stream().anyMatch(l -> l.startsWith("Gerald Windham plays Camarilla's Iron Fist")),
                s.labels().toString());
        assertEquals(1, s.g.votes(s.g.player(0).zone(Zone.READY).getFirst()), "one titled vampire of another Methuselah");
        s.run("Anna: Mistress Fanchon plays Camarilla's Iron Fist", "Anna: Bob", "Anna: 1 point to Carol",
                "Anna: 1 point to Carol", "Anna: 1 point to Anna", "Anna: 1 point to Anna", "Anna: 1 point to Anna",
                "Anna: Gerald Windham: 1 vote for");
        assertTrue(s.g.log().stream().anyMatch(l -> l.contains("Gerald Windham: 1 vote for")), log(s));
    }

    /**
     * Dr. John Dee's +2 votes can be used while he is locked (he took the political action), once each referendum
     * (ANK 20220705).
     */
    @Test
    void johnDeeVotesOnceWhileLocked() {
        Scenario s = Scenario.table("Anna", "Bob", "Carol");
        s.ready("Anna", "Dr. John Dee", 6);
        s.hand("Anna", "Camarilla's Iron Fist", "Apportation", "Apportation");
        s.turn("Anna", Phase.MINION).run("Anna: Dr. John Dee plays Camarilla's Iron Fist", "Anna: Bob",
                "Anna: 1 point to Carol", "Anna: 1 point to Carol", "Anna: 1 point to Anna", "Anna: 1 point to Anna",
                "Anna: 1 point to Anna", "Anna: use Dr. John Dee", "Anna: Apportation");
        assertTrue(s.g.log().stream().anyMatch(l -> l.contains("Dr. John Dee") && l.contains("votes")), log(s));
        List<Question> polls = s.asked("Anna", "referendum.polling");
        long offeredAfter = polls.subList(1, polls.size()).stream()
                .filter(q -> q.options().stream().anyMatch(o -> o.label().contains("use Dr. John Dee"))).count();
        assertEquals(0, offeredAfter, asked(s));
    }

    /**
     * Camarilla Conclave's -1 vote: a vampire's votes are counted as it has them when the referendum is resolved, and net
     * negative votes don't subtract from the total (G00146: ANK 20251125).
     */
    @Test
    void conclaveNegativeVotesDontSubtract() {
        Scenario s = Scenario.table("Anna", "Bob", "Carol");
        s.ready("Anna", "Mistress Fanchon", 6);
        s.c(s.card("Anna", "Camarilla Conclave", Zone.IN_PLAY)).counters = 4;
        s.hand("Anna", "Camarilla's Iron Fist");
        s.ready("Bob", "Beast, The Leatherface of Detroit", 4); // no votes: -1
        s.ready("Bob", "Calebos", 4); // a bishop: 1 vote
        s.turn("Anna", Phase.MINION).run("Anna: Mistress Fanchon plays Camarilla's Iron Fist", "Anna: Bob",
                "Anna: 1 point to Carol", "Anna: 1 point to Carol", "Anna: 1 point to Anna", "Anna: 1 point to Anna",
                "Anna: 1 point to Anna", "Bob: Calebos: 1 vote against", "Anna: use Camarilla Conclave \"-1 vote\"",
                "Anna: Mistress Fanchon: 4 votes for");
        // Calebos's vote, cast before the Conclave, counts as he has it at resolution: none; Beast's -1 counts nothing
        assertTrue(s.g.log().contains("the referendum passes, 4 to 0"), log(s));
    }

    /**
     * Closed Session is played before votes and ballots are cast (Rulebook p. 27's first sub-step of polling); then the
     * non-Camarilla vampires cannot vote.
     */
    @Test
    void closedSessionBeforeTheVotes() {
        Scenario s = Scenario.table("Anna", "Bob", "Carol");
        s.ready("Anna", "Mistress Fanchon", 6);
        s.hand("Anna", "Camarilla's Iron Fist", "Closed Session");
        s.ready("Bob", "Calebos", 4); // a Sabbat bishop
        s.turn("Anna", Phase.MINION).run("Anna: Mistress Fanchon plays Camarilla's Iron Fist", "Anna: Bob",
                "Anna: 1 point to Carol", "Anna: 1 point to Carol", "Anna: 1 point to Anna", "Anna: 1 point to Anna",
                "Anna: 1 point to Anna", "Anna: Closed Session");
        assertFalse(s.asked("Anna", "referendum.before_votes").isEmpty(), log(s) + "\n" + asked(s));
        int before = s.asked.indexOf(s.asked("Anna", "referendum.before_votes").getFirst());
        int polling = s.asked.indexOf(s.asked("Anna", "referendum.polling").getFirst());
        assertTrue(before < polling, asked(s));
        assertFalse(offered(s, "Bob", "Calebos:"), "no votes for a Sabbat vampire: " + asked(s));
    }

    // ---- Ponticulus, Helicopter, Alastor --------------------------------------------------------------------------

    /** Ponticulus is immune to non-aggravated damage: it is not inflicted at all (LSJ 20010627). */
    @Test
    void ponticulusImmune() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Calebos", 6);
        int ponticulus = s.ready("Bob", "Ponticulus", 1);
        s.turn("Anna", Phase.MINION).run("Anna: Calebos bleeds Bob", "Bob: Ponticulus blocks");
        assertTrue(s.g.log().contains("Calebos is blocked by Ponticulus"), log(s));
        assertEquals(Zone.READY, s.c(ponticulus).zone(), log(s));
        assertEquals(1, s.c(ponticulus).counters, log(s));
    }

    /**
     * The Helicopter comes locked when it is equipped, even by an effect (Magic of the Smith, LSJ 20100119), and not when
     * it is put on the vampire (Alastor, LSJ 20090415).
     */
    @Test
    void helicopterLockedWhenEquipped() {
        Scenario s = Scenario.table("Anna", "Bob");
        int gerald = s.ready("Anna", "Gerald Windham", 6);
        s.hand("Anna", "Magic of the Smith");
        s.library("Anna", "Deflection"); // the replacement draw
        int heli = s.card("Anna", "Helicopter", Zone.LIBRARY);
        s.turn("Anna", Phase.MINION).run("Anna: Gerald Windham plays Magic of the Smith [tha]", "Anna: Helicopter");
        assertTrue(onIt(s, heli, gerald), log(s));
        assertTrue(s.c(heli).locked, log(s));

        Scenario t = Scenario.table("Anna", "Bob", "Carol");
        int fanchon = t.ready("Anna", "Mistress Fanchon", 6);
        t.hand("Anna", "Alastor");
        t.library("Anna", "Deflection");
        int h = t.card("Anna", "Helicopter", Zone.LIBRARY);
        t.pool("Anna", 20);
        t.turn("Anna", Phase.MINION).run("Anna: Mistress Fanchon plays Alastor", "Anna: Mistress Fanchon",
                "Anna: Mistress Fanchon: 4 votes for", "Anna: yes", "Anna: Helicopter");
        assertTrue(onIt(t, h, fanchon), log(t));
        assertFalse(t.c(h).locked, log(t));
        assertEquals(20 - 1, t.pool("Anna"), "half the Helicopter's 3 pool, rounded down: " + log(t));
    }

    /** Alastor: the retrieved equipment's blood cost is paid by the vampire chosen by the terms (LSJ 20040518). */
    @Test
    void alastorBloodCostFromTheChosenVampire() {
        Scenario s = Scenario.table("Anna", "Bob", "Carol");
        int fanchon = s.ready("Anna", "Mistress Fanchon", 6);
        int gerald = s.ready("Anna", "Gerald Windham", 6);
        s.hand("Anna", "Alastor");
        s.library("Anna", "Deflection");
        int citadel = s.card("Anna", "Ankara Citadel, Turkey, The", Zone.LIBRARY);
        s.turn("Anna", Phase.MINION).run("Anna: Mistress Fanchon plays Alastor", "Anna: Gerald Windham",
                "Anna: Mistress Fanchon: 4 votes for", "Anna: yes", "Anna: Ankara Citadel");
        assertTrue(onIt(s, citadel, gerald), log(s));
        assertEquals(6 - 1, s.c(gerald).counters, "half of 2 blood: " + log(s));
        assertEquals(6, s.c(fanchon).counters, "not the acting vampire: " + log(s));
    }

    /** Alastor: finding equipment is optional, and with none found Alastor is still attached (LSJ 20050331-2). */
    @Test
    void alastorWithNoEquipment() {
        Scenario s = Scenario.table("Anna", "Bob", "Carol");
        int fanchon = s.ready("Anna", "Mistress Fanchon", 6);
        int alastor = s.card("Anna", "Alastor", Zone.HAND);
        s.library("Anna", "Deflection"); // the replacement; no equipment to find
        s.turn("Anna", Phase.MINION).run("Anna: Mistress Fanchon plays Alastor", "Anna: Mistress Fanchon",
                "Anna: Mistress Fanchon: 4 votes for");
        assertTrue(onIt(s, alastor, fanchon), log(s));
    }

    // ---- Puppet Master ----------------------------------------------------------------------------------------------

    /** Puppet Master [DOM] can be played on a locked vampire (PIB 20150412). */
    @Test
    void puppetMasterOnALockedVampire() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Mistress Fanchon", 6);
        s.hand("Anna", "Puppet Master");
        int christanius = s.ready("Bob", "Christanius Lionel, The Mad Chronicler", 3);
        s.c(christanius).locked = true;
        s.turn("Anna", Phase.MINION).run("Anna: Mistress Fanchon plays Puppet Master [DOM]", "Anna: Bob",
                "Anna: Christanius");
        assertTrue(s.g.log().stream().anyMatch(l -> l.contains("Puppet Master")), log(s));
        assertEquals(1, s.c(christanius).attached.size(), log(s));
    }

    /** A table where Anna's Puppet Master is on Bob's locked Christanius, Anna's minion phase. */
    private static Scenario puppet(String... names) {
        Scenario s = Scenario.table(names);
        s.ready("Anna", "Mistress Fanchon", 6);
        int christanius = s.ready("Bob", "Christanius Lionel, The Mad Chronicler", 3);
        s.c(christanius).locked = true;
        int pm = s.on("Anna", "Puppet Master", christanius);
        s.c(pm).mode = 1;
        s.ready("Bob", "Calebos", 4);
        return s;
    }

    private static int christanius(Scenario s) {
        return s.g.cards.stream().filter(c -> s.g.name(c.iid).startsWith("Christanius")).findFirst().orElseThrow().iid;
    }

    /**
     * Puppet Master's control can be taken at any point of the minion phase, not only before other actions
     * (LSJ 20001201); the stolen vampire acts for Anna, and goes back to Bob as the turn ends, in torpor too
     * (LSJ 20010119).
     */
    @Test
    void puppetMasterTakesControlForTheTurn() {
        Scenario s = puppet("Anna", "Bob");
        int c = christanius(s);
        s.turn("Anna", Phase.MINION).run("Anna: Mistress Fanchon hunts", "Anna: use Puppet Master");
        assertEquals(s.seat("Anna"), s.c(c).zoneSeat, log(s));
        assertFalse(s.c(c).locked, log(s));
        assertTrue(s.labels().stream().anyMatch(l -> l.startsWith("Christanius")), s.labels().toString());
        s.c(c).counters = 0;
        s.g.sendToTorpor(c);
        s.run("Anna: end the minion phase");
        while (s.g.turnPlayer == s.seat("Anna") && s.pending() != null && s.pending().seat() == s.seat("Anna")) {
            Question q = s.pending();
            s.answer("Anna: " + q.options().stream().filter(Question.Option::pass).findFirst()
                    .map(Question.Option::label).orElse(q.options().getLast().label()));
        }
        assertEquals(s.seat("Bob"), s.c(c).zoneSeat, log(s) + "\npending: " + s.pending() + " turn " + s.g.turnPlayer);
        assertEquals(Zone.TORPOR, s.c(c).zone(), log(s));
        assertTrue(s.g.player(s.seat("Bob")).zone(Zone.TORPOR).contains(c), log(s));
    }

    /** Ousted while temporarily controlling a minion: the minion is removed from the game (ANK 20181110). */
    @Test
    void puppetMasterControllerOusted() {
        Scenario s = puppet("Anna", "Bob", "Carol");
        int c = christanius(s);
        s.turn("Anna", Phase.MINION).run("Anna: use Puppet Master");
        assertEquals(s.seat("Anna"), s.c(c).zoneSeat, log(s));
        s.burnPool("Anna", 30);
        assertTrue(s.ousted("Anna"), log(s));
        assertEquals(Zone.REMOVED, s.c(c).zone(), log(s));
    }

    /** The stolen minion is removed from the game when it should return to a Methuselah who was ousted (ANK 20181110). */
    @Test
    void puppetMasterReturnsToAnOustedMethuselah() {
        Scenario s = puppet("Anna", "Bob", "Carol");
        int c = christanius(s);
        s.turn("Anna", Phase.MINION).run("Anna: use Puppet Master");
        s.burnPool("Bob", 30);
        assertTrue(s.ousted("Bob"), log(s));
        s.g.endTemporaryControl();
        assertEquals(Zone.REMOVED, s.c(c).zone(), log(s));
    }

    // ---- Into Thin Air -----------------------------------------------------------------------------------------------

    /**
     * Into Thin Air is replaced as its player's unlock phase begins, before unlocking: no unlock effect can be ordered
     * before it (ANK 20200629-2).
     */
    @Test
    void intoThinAirReplacedBeforeUnlocking() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Mistress Fanchon", 6);
        int card = s.card("Anna", "Into Thin Air", Zone.HAND);
        s.library("Anna", "Deflection");
        s.ready("Bob", "Ponticulus", 1);
        s.turn("Anna", Phase.MINION).run("Anna: Mistress Fanchon bleeds Bob", "Bob: Ponticulus blocks",
                "Anna: Into Thin Air [obf]");
        assertTrue(s.g.log().stream().anyMatch(l -> l.contains("Into Thin Air")), log(s));
        int hand = s.g.player(s.seat("Anna")).zone(Zone.HAND).size();
        s.edge("Anna");
        s.turn("Anna", Phase.UNLOCK);
        Question q = s.pending();
        assertEquals(s.seat("Anna"), q.seat(), q.toString());
        assertEquals(hand + 1, s.g.player(s.seat("Anna")).zone(Zone.HAND).size(), "replaced first: " + log(s));
        assertEquals(Zone.ASH_HEAP, s.c(card).zone(), log(s));
    }
}
