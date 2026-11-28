package com.github.enerccio.vtes.engine;

import org.junit.jupiter.api.Test;

import static com.github.enerccio.vtes.engine.DeckRulingsTest.asked;
import static com.github.enerccio.vtes.engine.DeckRulingsTest.log;
import static com.github.enerccio.vtes.engine.DeckRulingsTest.offered;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The Milestone 9 decks, "Bedlam Asylum" and "Deranged &amp; Unchained" (Malkavians: Madness Network, Derange, Malkavian
 * Dementia, Sudden Reversal, Leverage) and "Saulot for EC" (Spirit Marionette, The Rack, Neutral Guard, Aranthebes): each
 * kernel piece with a card that uses it, then the rulings.
 */
class MalkaviansSaulotTest {

    // ---- Madness Network: actions in another Methuselah's minion phase -------------------------------------------

    private static Scenario network() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Ayelech", 4);
        s.card("Bob", "Madness Network", Zone.IN_PLAY);
        return s;
    }

    /** "Unlocked Malkavians can take actions in any Methuselah's minion phase": Persia bleeds on Anna's turn. */
    @Test
    void networkActionOnAnotherTurn() {
        Scenario s = network();
        s.ready("Bob", "Persia, The Beautiful Statue", 3);
        s.turn("Anna", Phase.MINION).run("Bob: Persia, The Beautiful Statue bleeds Anna");
        assertEquals(29, s.pool("Anna"), log(s));
        assertEquals(s.seat("Anna"), s.g.turnPlayer, "the turn player stays: " + log(s));
    }

    /** A Malkavian in torpor may leave torpor through the Network (RTR 19950509). */
    @Test
    void networkLeaveTorpor() {
        Scenario s = network();
        int persia = s.card("Bob", "Persia, The Beautiful Statue", Zone.TORPOR);
        s.c(persia).counters = 3;
        s.turn("Anna", Phase.MINION).run("Bob: Persia, The Beautiful Statue leaves torpor");
        assertEquals(Zone.READY, s.c(persia).zone(), log(s));
    }

    /** With no blood, a Malkavian acting through the Network may only hunt (LSJ 20060508). */
    @Test
    void networkWithNoBloodHunts() {
        Scenario s = network();
        s.ready("Bob", "Persia, The Beautiful Statue", 0);
        s.turn("Anna", Phase.MINION).run("Anna: end the minion phase");
        assertTrue(offered(s, "Bob", "Persia, The Beautiful Statue hunts"), asked(s));
        assertFalse(offered(s, "Bob", "Persia, The Beautiful Statue bleeds"), asked(s));
    }

    /** Not a Malkavian, no action off turn; and none on the Network's own controller's turn but the usual ones. */
    @Test
    void networkOnlyForMalkavians() {
        Scenario s = network();
        s.ready("Bob", "Tamoszius", 3);
        s.turn("Anna", Phase.MINION).run("Anna: end the minion phase");
        assertFalse(offered(s, "Bob", "Tamoszius bleeds"), asked(s));
    }

    /** The action to burn the Network: any unlocked Malkavian may attempt to block it, beside the normal blockers. */
    @Test
    void networkBurnBlockedByAnyMalkavian() {
        Scenario s = Scenario.table("Anna", "Bob", "Carl");
        s.ready("Carl", "Ayelech", 4);
        int network = s.card("Anna", "Madness Network", Zone.IN_PLAY);
        int persia = s.ready("Bob", "Persia, The Beautiful Statue", 3);
        s.ready("Bob", "Jackie", 3); // a Malkavian antitribu is not a Malkavian
        s.turn("Carl", Phase.MINION).run("Carl: Ayelech others Madness Network", "Bob: Persia, The Beautiful Statue blocks");
        assertFalse(offered(s, "Bob", "Jackie blocks"), asked(s));
        assertTrue(s.c(persia).locked(), log(s));
        assertEquals(Zone.IN_PLAY, s.c(network).zone(), log(s));
    }

    /** A locked Malkavian may wake to attempt to block the action to burn the Network (LSJ 20041022-2). */
    @Test
    void networkBurnBlockedByAWokenMalkavian() {
        Scenario s = Scenario.table("Anna", "Bob", "Carl");
        s.ready("Carl", "Ayelech", 4);
        s.card("Anna", "Madness Network", Zone.IN_PLAY);
        int unmada = s.ready("Bob", "Unmada", 3);
        s.c(unmada).locked = true;
        s.hand("Bob", "Eyes of Argus");
        s.turn("Carl", Phase.MINION).run("Carl: Ayelech others Madness Network",
                "Bob: play Eyes of Argus [AUS] with Unmada", "Bob: Unmada blocks");
        assertTrue(s.g.log().stream().anyMatch(l -> l.contains("is blocked by Unmada")), log(s));
    }

    // ---- Derange: a clan and sect set as it is played --------------------------------------------------------------

    /**
     * The attached vampire has the clan and sect of the acting vampire as it was played (LSJ 20070707), from a Malkavian
     * antitribu too (ANK 20190203), and its own again once the card is gone (RTR 20201130).
     */
    @Test
    void derangeSetsClanAndSect() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Apache Jones", 4);
        int eddie = s.ready("Bob", "Eddie Gaines", 3);
        String sect = s.g.sect(eddie);
        int derange = s.card("Anna", "Derange", Zone.HAND);
        s.turn("Anna", Phase.MINION).run("Anna: Apache Jones plays Derange", "Anna: Bob", "Anna: Eddie Gaines");
        assertEquals(eddie, s.c(derange).host(), log(s));
        assertEquals(java.util.List.of("Malkavian antitribu"), s.g.clans(eddie), log(s));
        assertEquals("Sabbat", s.g.sect(eddie), log(s));
        s.g.burn(derange);
        assertEquals(java.util.List.of("Caitiff"), s.g.clans(eddie), log(s));
        assertEquals(sect, s.g.sect(eddie), log(s));
    }

    // ---- Malkavian Dementia: control until the next unlock phase ---------------------------------------------------

    /** Control ends at the start of the next unlock phase, before unlocking: the Malkavian is not unlocked (ANK 20200629-2). */
    @Test
    void malkavianDementiaEndsBeforeUnlocking() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Ayelech", 4);
        int persia = s.ready("Bob", "Persia, The Beautiful Statue", 3);
        s.hand("Anna", "Malkavian Dementia");
        s.turn("Anna", Phase.MASTER).run("Anna: play Malkavian Dementia", "Anna: Persia, The Beautiful Statue");
        assertEquals(s.seat("Anna"), s.g.controller(persia), log(s));
        s.c(persia).locked = true;
        s.turn("Anna", Phase.UNLOCK).run();
        assertEquals(s.seat("Bob"), s.g.controller(persia), log(s));
        assertTrue(s.c(persia).locked(), "not unlocked by Anna's unlock phase: " + log(s));
    }

    // ---- Spirit Marionette [OBE]: control until the end of the next action, a forced bleed --------------------------

    /**
     * The taken minion must bleed its new controller's prey before any other action (LSJ 20011216-2), and goes back after
     * that action (RTR 20020501); requirements don't apply to a card already in play (TOM 19960226-1).
     */
    @Test
    void spiritMarionetteForcedBleed() {
        Scenario s = Scenario.table("Anna", "Bob", "Carl");
        s.ready("Anna", "Saulot, The Wanderer", 6);
        s.ready("Anna", "Neighbor John", 4);
        int tamoszius = s.ready("Bob", "Tamoszius", 3);
        s.hand("Anna", "Spirit Marionette");
        s.turn("Anna", Phase.MINION).run("Anna: Saulot, The Wanderer plays Spirit Marionette [OBE]", "Anna: Bob", "Anna: Tamoszius");
        assertEquals(s.seat("Anna"), s.g.controller(tamoszius), log(s));
        Question next = s.g.next();
        assertTrue(next.options().stream().allMatch(o -> o.label().startsWith("Tamoszius bleeds Bob")),
                "only the bleed of the prey: " + next);
        s.run("Anna: Tamoszius bleeds Bob");
        assertEquals(29, s.pool("Bob"), log(s));
        assertEquals(s.seat("Bob"), s.g.controller(tamoszius), "back after the action: " + log(s));
    }

    // ---- Sudden Reversal ---------------------------------------------------------------------------------------

    /** Sudden Reversal on a trifle: no cost paid, and the cancelled trifle gives no extra master phase action (LSJ 20090626). */
    @Test
    void suddenReversalOnATrifle() {
        Scenario s = Scenario.table("Anna", "Bob");
        int ayelech = s.ready("Anna", "Ayelech", 7);
        s.hand("Anna", "Villein", "Villein");
        s.hand("Bob", "Sudden Reversal");
        s.turn("Anna", Phase.MASTER).run("Anna: play Villein", "Anna: Ayelech", "Anna: 2", "Bob: play Sudden Reversal");
        assertEquals(0, s.c(ayelech).attached().size(), log(s));
        assertEquals(7, s.c(ayelech).counters, "its cost is not paid: " + log(s));
        assertFalse(s.labels().stream().anyMatch(l -> l.contains("play Villein")), "no bonus action: " + s.labels());
    }

    // ---- Leverage and Confusion --------------------------------------------------------------------------------

    /** Leverage's +1 does not count against the limit: Confusion [dem] after it still adds (LSJ 20100218). */
    @Test
    void leverageThenALimitedBleed() {
        Scenario s = Scenario.table("Anna", "Bob").edge("Anna");
        s.ready("Anna", "Jackie", 3);
        s.hand("Anna", "Leverage", "Confusion");
        s.turn("Anna", Phase.MINION).run("Anna: Jackie bleeds Bob", "Anna: play Leverage", "Anna: play Confusion [dem]");
        assertEquals(27, s.pool("Bob"), log(s));
        assertEquals(null, s.edge(), "burned instead of gained: " + log(s));
    }

    /** Confusion [DEM] too is only usable during a bleed (ANK 20171023). */
    @Test
    void confusionOnlyInABleed() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Jackie", 1);
        s.ready("Bob", "Tamoszius", 3);
        s.hand("Anna", "Confusion");
        s.turn("Anna", Phase.MINION).run("Anna: Jackie hunts", "Bob: Tamoszius blocks");
        assertFalse(offered(s, "Anna", "Confusion"), asked(s));
    }

    // ---- Touch of Clarity, Dive into Madness ---------------------------------------------------------------------

    /**
     * Touch of Clarity is usable by a ready unlocked vampire of the acting minion's controller, other than the acting
     * minion (LSJ 20090425): Jackie cancels Bob's Deflection as it is played, and the bleed stays on Bob.
     */
    @Test
    void touchOfClarityByAnotherOfYourVampires() {
        Scenario s = Scenario.table("Anna", "Bob", "Carl");
        s.ready("Anna", "Tamoszius", 3);
        s.ready("Anna", "Jackie", 3);
        s.ready("Bob", "Neighbor John", 3);
        s.hand("Anna", "Touch of Clarity");
        s.hand("Bob", "Deflection");
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius bleeds Bob", "Bob: play Deflection", "Bob: Carl", "Anna: play Touch of Clarity [DEM] with Jackie");
        assertEquals(29, s.pool("Bob"), log(s));
    }

    /** Dive into Madness [dem] can be played by a vampire with superior Dementation (PIB 20130311). */
    @Test
    void diveIntoMadnessBySuperior() {
        Scenario s = Scenario.table("Anna", "Bob");
        int jackie = s.ready("Anna", "Jackie", 3);
        s.ready("Anna", "Persia, The Beautiful Statue", 3);
        s.hand("Anna", "Dive into Madness");
        s.turn("Anna", Phase.MINION).run("Anna: Jackie plays Dive into Madness [dem]");
        assertFalse(s.c(jackie).locked(), "unlocks: " + log(s));
    }

    // ---- Pentex(TM) Loves You!, Anarch Troublemaker, The Bitter and Sweet Story ------------------------------------

    /** Pentex(TM) Loves You! gives +1 bleed during a bleed, before resolution (ANK 20231124); not in a hunt. */
    @Test
    void pentexLovesYouInABleedOnly() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Neighbor John", 3);
        s.card("Anna", "Pentex(TM) Loves You!", Zone.IN_PLAY);
        s.turn("Anna", Phase.MINION).run("Anna: Neighbor John bleeds Bob", "Anna: use Pentex(TM) Loves You!");
        assertEquals(28, s.pool("Bob"), log(s));

        Scenario t = Scenario.table("Anna", "Bob");
        t.ready("Anna", "Neighbor John", 1);
        t.ready("Bob", "Tamoszius", 3);
        t.card("Anna", "Pentex(TM) Loves You!", Zone.IN_PLAY);
        t.turn("Anna", Phase.MINION).run("Anna: Neighbor John hunts");
        assertFalse(offered(t, "Anna", "Pentex"), asked(t));
    }

    /** Anarch Troublemaker can lock a vampire that is already locked (PIB 20121031), and goes to the prey. */
    @Test
    void anarchTroublemakerLocksALockedVampire() {
        Scenario s = Scenario.table("Anna", "Bob");
        int troublemaker = s.card("Anna", "Anarch Troublemaker", Zone.IN_PLAY);
        int tamoszius = s.ready("Bob", "Tamoszius", 3);
        s.c(tamoszius).locked = true;
        s.turn("Anna", Phase.UNLOCK).run("Anna: use Anarch Troublemaker", "Anna: lock, may", "Anna: Tamoszius");
        assertTrue(s.c(tamoszius).locked(), log(s));
        assertEquals(s.seat("Bob"), s.g.controller(troublemaker), log(s));
    }

    /** The Bitter and Sweet Story leaves with its ousted controller: their predator gets no hand size from it (ANK 20230527-2). */
    @Test
    void bitterAndSweetStoryOusted() {
        Scenario s = Scenario.table("Anna", "Bob", "Carl").pool("Bob", 1);
        s.ready("Anna", "Ayelech", 4);
        s.card("Bob", "Bitter and Sweet Story, The", Zone.IN_PLAY);
        s.turn("Anna", Phase.MINION).run("Anna: Ayelech bleeds Bob");
        assertTrue(s.ousted("Bob"), log(s));
        assertEquals(7, s.g.handSize(s.seat("Anna")), log(s));
    }

    // ---- Saulot, Maldavis, Lutz ---------------------------------------------------------------------------------

    /** Damage Baali inflict on Saulot is reduced to 0. */
    @Test
    void saulotTakesNoDamageFromBaali() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Cybele", 4);
        int saulot = s.ready("Bob", "Saulot, The Wanderer", 4);
        s.turn("Anna", Phase.MINION).run("Anna: Cybele bleeds Bob", "Bob: Saulot, The Wanderer blocks");
        assertEquals(4, s.c(saulot).counters, log(s));
    }

    /**
     * Scarce: a scarce vampire influenced costs 3 pool for each vampire of its clan already controlled (Rulebook,
     * glossary), by the clans they have now (LSJ 20011015): a vampire made Salubri counts. Saulot is the only Salubri
     * scripted, and unique, so the other is a Tamoszius given the clan as Derange would.
     */
    @Test
    void scarceCostsPool() {
        Scenario s = Scenario.table("Anna", "Bob");
        int tamoszius = s.ready("Anna", "Tamoszius", 4);
        int derange = s.card("Anna", "Derange", Zone.ASH_HEAP);
        s.g.putOn(derange, tamoszius);
        s.c(derange).imprintClan = "Salubri";
        int other = s.card("Anna", "Saulot, The Wanderer", Zone.UNCONTROLLED);
        s.c(other).counters = 11;
        s.pool("Anna", 20);
        s.turn("Anna", Phase.INFLUENCE).run("Anna: move Saulot, The Wanderer to the ready region");
        assertEquals(17, s.pool("Anna"), log(s));
    }

    /** Lutz: the prey burns 1 pool after a political action's referendum passes, after its effects (ANK 20220808). */
    @Test
    void lutzAfterAPassedReferendum() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Lutz von Hohenzollern", 4);
        s.hand("Anna", "Kine Resources Contested");
        s.turn("Anna", Phase.MINION).run("Anna: Lutz von Hohenzollern plays Kine Resources Contested",
                "Anna: 1 point to Bob", "Anna: 1 point to Bob", "Anna: 1 point to Bob", "Anna: 1 point to Anna", "Anna: Kine Resources Contested: 1 vote for",
                "Anna: Lutz von Hohenzollern: 4 votes for");
        assertEquals(26, s.pool("Bob"), "3 points, then 1 for Lutz: " + log(s));
    }

    /** Conservative Agitation: not all the points to one Methuselah, but some to yourself (LSJ 20000622). */
    @Test
    void conservativeAgitationTwoRecipients() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Lutz von Hohenzollern", 4);
        s.hand("Anna", "Conservative Agitation");
        s.turn("Anna", Phase.MINION).run("Anna: Lutz von Hohenzollern plays Conservative Agitation", "Anna: 1 point to Bob");
        Question q = s.g.next();
        assertTrue(q.options().stream().noneMatch(o -> o.label().contains("to Bob")), "a second recipient: " + q);
        assertTrue(q.options().stream().anyMatch(o -> o.label().contains("to Anna")), String.valueOf(q));
    }

    // ---- The Rack ------------------------------------------------------------------------------------------------

    /** The chosen vampire gains 2 blood in the controller's unlock phase, in torpor too (PIB 20150522). */
    @Test
    void rackFeedsTheChosenVampire() {
        Scenario s = Scenario.table("Anna", "Bob");
        int saulot = s.ready("Anna", "Saulot, The Wanderer", 4);
        s.hand("Anna", "Rack, The");
        s.turn("Anna", Phase.MASTER).run("Anna: play Rack, The", "Anna: Saulot, The Wanderer");
        s.g.move(saulot, Zone.TORPOR, s.seat("Anna"));
        s.turn("Anna", Phase.UNLOCK).run("Anna: use Rack, The");
        assertEquals(6, s.c(saulot).counters, log(s));
    }

    /** The Rack does not choose again when its vampire is burned, nor take a new copy (TOM 19960122). */
    @Test
    void rackDoesNotFollowANewCopy() {
        Scenario s = Scenario.table("Anna", "Bob");
        int saulot = s.ready("Anna", "Saulot, The Wanderer", 4);
        s.hand("Anna", "Rack, The");
        s.turn("Anna", Phase.MASTER).run("Anna: play Rack, The", "Anna: Saulot, The Wanderer");
        s.g.burn(saulot);
        s.ready("Anna", "Saulot, The Wanderer", 4);
        s.turn("Anna", Phase.UNLOCK).run();
        assertFalse(offered(s, "Anna", "use Rack, The"), asked(s));
    }

    /** The Rack tracks its vampire out of play and back (LSJ 20010809-2): the same vampire, fed again. */
    @Test
    void rackTracksAVampireBack() {
        Scenario s = Scenario.table("Anna", "Bob");
        int saulot = s.ready("Anna", "Saulot, The Wanderer", 4);
        s.hand("Anna", "Rack, The");
        s.turn("Anna", Phase.MASTER).run("Anna: play Rack, The", "Anna: Saulot, The Wanderer");
        s.g.move(saulot, Zone.UNCONTROLLED, s.seat("Anna"));
        s.turn("Anna", Phase.UNLOCK).run();
        assertFalse(offered(s, "Anna", "use Rack, The"), "not while uncontrolled: " + asked(s));
        s.g.enterReady(saulot, s.seat("Anna"));
        s.turn("Anna", Phase.UNLOCK).run("Anna: use Rack, The");
        assertEquals(6, s.c(saulot).counters, log(s));
    }

    // ---- Aranthebes, Mylan Horseed, Neutral Guard, Repulsion, Eagle's Sight, Cloak the Gathering ---------------------

    /** Aranthebes's -1 stealth needs no block attempt (LSJ 20020612); a small vampire bleeds Anna for 1 less. */
    @Test
    void aranthebes() {
        Scenario s = Scenario.table("Anna", "Bob");
        int aranthebes = s.card("Anna", "Aranthebes, The Immortal", Zone.IN_PLAY);
        s.ready("Bob", "Jackie", 3);
        s.turn("Bob", Phase.MINION).run("Bob: Jackie bleeds Anna", "Anna: use Aranthebes, The Immortal");
        assertTrue(s.c(aranthebes).locked(), log(s));
        assertEquals(29, s.pool("Anna"), "locked, it gives no -1 bleed: " + log(s));

        Scenario t = Scenario.table("Anna", "Bob");
        t.card("Anna", "Aranthebes, The Immortal", Zone.IN_PLAY);
        t.ready("Bob", "Jackie", 3);
        t.turn("Bob", Phase.MINION).run("Bob: Jackie bleeds Anna");
        assertEquals(30, t.pool("Anna"), "capacity 3: -1 bleed against Anna: " + log(t));
    }

    /** Mylan's unlock is undirected on its controller's vampire, directed on another's (PIB 20121028). */
    @Test
    void mylanUnlockDirectedOrNot() {
        Scenario s = Scenario.table("Anna", "Bob", "Carl");
        s.card("Anna", "Mylan Horseed", Zone.READY);
        int saulot = s.ready("Carl", "Saulot, The Wanderer", 3);
        s.c(saulot).locked = true;
        s.ready("Bob", "Tamoszius", 3);
        s.turn("Anna", Phase.MINION).run("Anna: Mylan Horseed action: unlock another's", "Anna: Carl", "Anna: Saulot, The Wanderer");
        assertFalse(s.c(saulot).locked(), log(s));
        assertFalse(s.asked.stream().anyMatch(q -> q.seat() == s.seat("Bob") && q.kind().equals("action.block")),
                "directed at Carl: only Carl may block:\n" + asked(s));
    }

    /**
     * Neutral Guard [obe]: each round is at long range, and Immortal Grapple's "next round at close range" doesn't
     * reset it (G00127, PIB 20120214; RTR 19970630).
     */
    @Test
    void neutralGuardEachRoundLong() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Saulot, The Wanderer", 4);
        s.ready("Bob", "Tamoszius", 4);
        s.hand("Anna", "Neutral Guard");
        s.turn("Anna", Phase.MINION).run("Anna: Saulot, The Wanderer bleeds Bob", "Anna: play Neutral Guard [obe]",
                "Bob: Tamoszius blocks");
        assertTrue(s.g.log().stream().anyMatch(l -> l.contains("the round is at long range")), log(s));
    }

    /** Neutral Guard [for]: a vampire burns 1 blood to attempt to block; [OBE]: younger vampires cannot block. */
    @Test
    void neutralGuardBlockCostAndYounger() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Saulot, The Wanderer", 4);
        int tamoszius = s.ready("Bob", "Tamoszius", 4);
        s.hand("Anna", "Neutral Guard");
        s.turn("Anna", Phase.MINION).run("Anna: Saulot, The Wanderer bleeds Bob", "Anna: play Neutral Guard [for]",
                "Bob: Tamoszius blocks");
        assertTrue(s.g.log().stream().anyMatch(l -> l.contains("burns 1 blood to attempt to block")), log(s));

        Scenario t = Scenario.table("Anna", "Bob");
        t.ready("Anna", "Saulot, The Wanderer", 4);
        t.ready("Bob", "Tamoszius", 4);
        t.hand("Anna", "Neutral Guard");
        t.turn("Anna", Phase.MINION).run("Anna: Saulot, The Wanderer bleeds Bob", "Anna: play Neutral Guard [OBE]");
        assertFalse(offered(t, "Bob", "Tamoszius blocks"), asked(t));
        assertTrue(tamoszius >= 0);
    }

    /** Repulsion [OBE] can be played even if the stealth is not needed (LSJ 20011214-2). */
    @Test
    void repulsionWithoutNeed() {
        Scenario s = Scenario.table("Anna", "Bob");
        int saulot = s.ready("Anna", "Saulot, The Wanderer", 4);
        int repulsion = s.card("Anna", "Repulsion", Zone.HAND);
        s.turn("Anna", Phase.MINION).run("Anna: Saulot, The Wanderer bleeds Bob", "Anna: play Repulsion [OBE]");
        assertEquals(saulot, s.c(repulsion).host(), log(s));
    }

    /** Eagle's Sight [AUS]: a vampire not otherwise allowed to block attempts to block (RTR 19950413). */
    @Test
    void eaglesSightIgnoresSeating() {
        Scenario s = Scenario.table("Anna", "Bob", "Carl", "Dana");
        s.ready("Anna", "Tamoszius", 3);
        int john = s.ready("Carl", "Neighbor John", 4);
        s.hand("Carl", "Eagle's Sight");
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius bleeds Bob", "Carl: play Eagle's Sight [AUS]");
        assertTrue(s.c(john).locked(), "blocked: " + log(s));
        assertEquals(30, s.pool("Bob"), log(s));
    }

    /**
     * Cloak the Gathering [OBF]: played by another vampire of the acting minion's controller (LSJ 19990425), a locked one
     * too (RTR 19941109), and several copies by different vampires (ANK 20200515).
     */
    @Test
    void cloakTheGatheringByOtherVampires() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Jackie", 3);
        int lutz = s.ready("Anna", "Lutz von Hohenzollern", 4);
        s.ready("Anna", "Unmada", 4);
        s.c(lutz).locked = true;
        s.ready("Bob", "Tamoszius", 4);
        s.hand("Anna", "Cloak the Gathering", "Cloak the Gathering");
        s.hand("Bob", "Eagle's Sight");
        s.turn("Anna", Phase.MINION).run("Anna: Jackie bleeds Bob", "Bob: Tamoszius blocks",
                "Anna: play Cloak the Gathering [OBF] with Lutz von Hohenzollern",
                "Bob: play Eagle's Sight [aus] with Tamoszius", "Anna: play Cloak the Gathering [OBF] with Unmada");
        assertEquals(29, s.pool("Bob"), log(s));
    }
}
