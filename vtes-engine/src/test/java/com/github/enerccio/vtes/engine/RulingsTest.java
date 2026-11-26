package com.github.enerccio.vtes.engine;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Scenarios for the official rulings on the Milestone 1 cards that no other scenario covers; each names its ruling.
 * {@code rulings-coverage.yaml} links every ruling to its scenario (RulingCoverageTest).
 */
class RulingsTest {

    static String log(Scenario s) {
        return String.join("\n", s.g.log());
    }

    static boolean offered(Scenario s, String player, String kind, String label) {
        return s.asked(player, kind).stream().anyMatch(q -> q.options().stream().anyMatch(o -> o.label().startsWith(label)));
    }

    static boolean offeredAnywhere(Scenario s, String label) {
        return s.asked.stream().anyMatch(q -> q.options().stream().anyMatch(o -> o.label().startsWith(label)));
    }

    // ---- .44 Magnum -------------------------------------------------------------------------------------------------

    /** .44 Magnum provides only one maneuver each combat (LSJ 19980302-2): none in the second round. */
    @Test
    void magnumOneManeuverEachCombat() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Tamoszius", 5);
        int ayelech = s.ready("Bob", "Ayelech", 6);
        s.on("Bob", ".44 Magnum", ayelech);
        s.hand("Anna", "Resist Earth's Grasp");
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius bleeds Bob", "Bob: Ayelech blocks", "Anna: pass",
                "Bob: use .44 Magnum", "Bob: .44 Magnum: 2R damage",
                "Anna: play Resist Earth's Grasp [cel] with Tamoszius", "Anna: press");
        assertTrue(s.g.log().contains("round 2"), log(s));
        List<Question> maneuvers = s.asked("Bob", "combat.maneuver");
        assertEquals(1, maneuvers.stream().filter(q -> q.options().stream().anyMatch(o -> o.label().startsWith("use .44 Magnum")))
                .count(), "the Magnum's maneuver only in the first round: " + log(s));
    }

    // ---- Bonding ----------------------------------------------------------------------------------------------------

    /** Bonding cannot be used to increase the stealth of a non-bleed action (LSJ 19980824, RTR 19941109). */
    @Test
    void bondingOnlyOnABleed() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Ayelech", 3);
        int trevon = s.ready("Bob", "Trevon Parker", 3);
        s.on("Bob", "Sport Bike", trevon); // +1 intercept: the hunt's stealth is needed
        s.hand("Anna", "Bonding");
        s.turn("Anna", Phase.MINION).run("Anna: Ayelech hunts", "Bob: Trevon Parker blocks");
        assertFalse(offeredAnywhere(s, "play Bonding"), log(s));
        assertTrue(s.g.log().contains("Ayelech is blocked by Trevon Parker"), log(s));
    }

    // ---- Change of Target -------------------------------------------------------------------------------------------

    /** Change of Target is played after a successful block; not on an action that isn't blocked (LSJ 19980224). */
    @Test
    void changeOfTargetNeedsABlock() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Tamoszius", 3);
        s.ready("Bob", "Ayelech", 3);
        s.hand("Anna", "Change of Target");
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius hunts", "Bob: no block");
        assertFalse(offeredAnywhere(s, "play Change of Target"), log(s));
        assertEquals(4, s.c(s.g.player(0).cards(Zone.READY).getFirst()).counters());
    }

    /**
     * After Change of Target no other modifier or reaction can be played: the action has ended (LSJ 20010803-1,
     * RTR 20180719). Bob holds On the Qui Vive, a reaction he could otherwise play.
     */
    @Test
    void changeOfTargetEndsTheAction() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Tamoszius", 3);
        s.ready("Bob", "Ayelech", 3);
        s.ready("Bob", "Lauren", 3);
        s.hand("Anna", "Change of Target", "Resist Earth's Grasp");
        s.hand("Bob", "Precognition", "Eyes of Argus");
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius hunts", "Bob: Ayelech blocks", "Bob: play Precognition [aus]",
                "Anna: play Change of Target");
        int cot = 0;
        while (!s.asked.get(cot).kind().equals("action.blocked")) {
            cot++;
        }
        assertTrue(s.asked.subList(cot + 1, s.asked.size()).stream()
                .noneMatch(q -> q.kind().startsWith("action.") && q.options().stream().anyMatch(o -> o.label().startsWith("play"))),
                log(s));
        assertTrue(s.g.log().contains("the action ends"), log(s));
    }

    /**
     * Actions without a card are not "the same" as actions from a card (LSJ 20060522), and Magic of the Smith doesn't
     * stop the vampire equipping from hand if it unlocks (G00132, ANK 20180817): after Change of Target unlocks Ayelech,
     * she can equip with a Sport Bike from hand.
     */
    @Test
    void changeOfTargetThenADifferentAction() {
        Scenario s = Scenario.table("Anna", "Bob");
        int ayelech = s.ready("Anna", "Ayelech", 4);
        s.ready("Bob", "Trevon Parker", 3);
        s.hand("Anna", "Magic of the Smith", "Change of Target", "Sport Bike");
        s.library("Anna", ".44 Magnum");
        s.hand("Bob", "Precognition");
        s.turn("Anna", Phase.MINION).run("Anna: Ayelech plays Magic of the Smith [tha]", "Bob: Trevon Parker blocks",
                "Bob: play Precognition [aus]", "Anna: play Change of Target");
        assertFalse(s.c(ayelech).locked(), log(s));
        assertTrue(s.labels().contains("Ayelech equips with Sport Bike"), String.valueOf(s.labels()));
    }

    /**
     * A basic action may be repeated with a different target (RTR 19950509): after Change of Target on equipping with
     * a Sport Bike, Ayelech may equip with a .44 Magnum. (A bleed can't show it: one bleed action each turn, p. 20.)
     */
    @Test
    void changeOfTargetDifferentTarget() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Ayelech", 4);
        s.ready("Bob", "Trevon Parker", 3);
        s.hand("Anna", "Change of Target", "Sport Bike", ".44 Magnum");
        s.hand("Bob", "Precognition");
        s.turn("Anna", Phase.MINION).run("Anna: Ayelech equips with Sport Bike", "Bob: Trevon Parker blocks",
                "Bob: play Precognition [aus]", "Anna: play Change of Target");
        assertTrue(s.labels().contains("Ayelech equips with .44 Magnum"), String.valueOf(s.labels()));
    }

    /**
     * Actions provided by different cards in play are not the same, even if the cards have the same name
     * (LSJ 20080725): after Change of Target on burning one Toreador Grand Ball, the minion may still burn the other
     * copy, but not the first one.
     */
    @Test
    void changeOfTargetDifferentCardsInPlay() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Tamoszius", 3);
        s.ready("Anna", "Bret Stryker", 3);
        s.ready("Anna", "Ayelech", 3);
        int lauren = s.ready("Bob", "Lauren", 3);
        int first = s.card("Anna", "Toreador Grand Ball", Zone.HAND);
        s.turn("Anna", Phase.MASTER, 1).run("Anna: play Toreador Grand Ball", "Anna: Tamoszius", "Anna: Bret Stryker");
        int second = s.card("Anna", "Toreador Grand Ball", Zone.HAND);
        s.turn("Anna", Phase.MASTER, 3).run("Anna: play Toreador Grand Ball", "Anna: Tamoszius", "Anna: Bret Stryker");
        assertEquals(Zone.IN_PLAY, s.c(first).zone(), log(s));
        assertEquals(Zone.IN_PLAY, s.c(second).zone(), log(s));
        s.hand("Bob", "Change of Target");
        s.turn("Bob", Phase.MINION, 4).run("Bob: useact:" + first + ":0:" + lauren, "Anna: Ayelech blocks",
                "Bob: play Change of Target");
        assertEquals(Zone.IN_PLAY, s.c(first).zone(), log(s));
        assertFalse(s.c(lauren).locked());
        List<String> ids = s.pending().options().stream().map(Question.Option::id).toList();
        assertTrue(ids.contains("useact:" + second + ":0:" + lauren), "the other copy: " + ids);
        assertFalse(ids.contains("useact:" + first + ":0:" + lauren), "the same card in play: " + ids);
    }

    /**
     * Change of Target that stops a mandatory action leaves the minion stuck (LSJ 19980112): an empty vampire must
     * hunt, and after its hunt is changed it can take no action this turn.
     */
    @Test
    void changeOfTargetStuckMinion() {
        Scenario s = Scenario.table("Anna", "Bob");
        int nassir = s.ready("Anna", "Nassir", 0);
        s.ready("Anna", "Tamoszius", 3);
        s.ready("Bob", "Ayelech", 3);
        s.hand("Anna", "Change of Target");
        s.hand("Bob", "Precognition");
        s.turn("Anna", Phase.MINION).run("Anna: Nassir hunts", "Bob: Ayelech blocks", "Bob: play Precognition [aus]",
                "Anna: play Change of Target");
        assertFalse(s.c(nassir).locked(), log(s));
        assertFalse(s.labels().stream().anyMatch(l -> l.startsWith("Nassir")), String.valueOf(s.labels()));
        assertTrue(s.labels().stream().anyMatch(l -> l.startsWith("Tamoszius")), "the others may still act");
    }

    // ---- Deflection, Telepathic Misdirection (G00106) --------------------------------------------------------------

    /** Deflection can be used after a block attempt fails, once blocks are declined (ANK 20211003). */
    @Test
    void deflectionAfterAFailedBlock() {
        Scenario s = Scenario.table("Anna", "Bob", "Carl");
        s.ready("Anna", "Ayelech", 4);
        s.ready("Bob", "Trevon Parker", 4);
        s.ready("Carl", "Lauren", 4);
        s.hand("Anna", "Bonding");
        s.hand("Bob", "Deflection");
        s.turn("Anna", Phase.MINION).run("Anna: Ayelech bleeds Bob", "Bob: Trevon Parker blocks",
                "Anna: play Bonding [DOM]", "Bob: play Deflection [DOM]", "Bob: Carl");
        assertTrue(s.g.log().contains("Trevon Parker fails to block"), log(s));
        assertEquals(30, s.pool("Bob"), log(s));
        assertEquals(28, s.pool("Carl"), log(s));
    }

    /** Deflection cannot be used before all blocks have been declined (LSJ 20061213): not in state A. */
    @Test
    void deflectionNotBeforeBlocksAreDeclined() {
        Scenario s = Scenario.table("Anna", "Bob", "Carl");
        s.ready("Anna", "Ayelech", 4);
        s.ready("Bob", "Trevon Parker", 4);
        s.ready("Carl", "Lauren", 4);
        s.hand("Bob", "Deflection");
        s.turn("Anna", Phase.MINION).answer("Anna: Ayelech bleeds Bob");
        assertEquals("action.block", s.pending().kind(), String.valueOf(s.labels()));
        assertFalse(offered(s, "Bob", "action.reactions", "play Deflection"), "nothing offered before the block question");
        s.run("Bob: no block", "Bob: play Deflection [DOM]", "Bob: Carl");
        assertEquals(30, s.pool("Bob"), log(s));
    }

    /** Deflection can't send a bleed to an invalid target (PIB 20130711): at two players only the bleeder is left. */
    @Test
    void deflectionNeedsAValidTarget() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Ayelech", 4);
        s.ready("Bob", "Trevon Parker", 4);
        s.hand("Bob", "Deflection");
        s.turn("Anna", Phase.MINION).run("Anna: Ayelech bleeds Bob", "Bob: no block");
        assertFalse(offeredAnywhere(s, "play Deflection"), log(s));
        assertEquals(29, s.pool("Bob"));
    }

    // ---- Wake (G00115) ----------------------------------------------------------------------------------------------

    /** A woken minion need not block nor play anything more (TOM 19951129). */
    @Test
    void wokenMinionNeedNotBlock() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Tamoszius", 3);
        int trevon = s.ready("Bob", "Trevon Parker", 3);
        s.g.lock(trevon);
        s.hand("Bob", "Eyes of Argus");
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius bleeds Bob", "Bob: play Eyes of Argus [AUS] with Trevon Parker",
                "Bob: no block");
        assertTrue(s.g.log().contains("Trevon Parker wakes"), log(s));
        assertEquals(29, s.pool("Bob"));
        assertTrue(s.c(trevon).locked(), "still locked");
    }

    // ---- Kine Resources Contested ----------------------------------------------------------------------------------

    /** Points can be allocated beyond a Methuselah's pool (G00135, LSJ 20020819): Bob, at 2 pool, takes 3 and is ousted. */
    @Test
    void kineResourcesContestedBeyondPool() {
        Scenario s = Scenario.table("Anna", "Bob", "Carl");
        s.ready("Anna", "Tamoszius", 3);
        s.pool("Bob", 2);
        s.hand("Anna", "Kine Resources Contested");
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius plays Kine Resources Contested",
                "Anna: 1 point to Bob", "Anna: 1 point to Bob", "Anna: 1 point to Bob", "Anna: 1 point to Carl",
                "Anna: Kine Resources Contested: 1 vote for");
        assertTrue(s.ousted("Bob"), log(s));
        assertEquals(29, s.pool("Carl"));
    }

    // ---- Mirror Walk (G00105, G00166) -------------------------------------------------------------------------------

    /**
     * "If blocked" effects apply before any other card (G00105, ANK 20220116): Mirror Walk [THA] ends the action as the
     * block succeeds, so Change of Target can't follow it (G00166: nothing more can be played).
     */
    @Test
    void mirrorWalkBeforeChangeOfTarget() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Ayelech", 3);
        s.ready("Anna", "Lauren", 3);
        int trevon = s.ready("Bob", "Trevon Parker", 3);
        s.hand("Anna", "Mirror Walk", "Change of Target");
        s.hand("Bob", "Precognition");
        s.turn("Anna", Phase.MINION).run("Anna: Ayelech bleeds Bob", "Bob: Trevon Parker blocks",
                "Anna: play Mirror Walk [THA]", "Bob: play Precognition [aus]");
        assertTrue(s.g.log().contains("the action ends"), log(s));
        assertTrue(s.c(trevon).locked());
        assertFalse(offeredAnywhere(s, "play Change of Target"), log(s));
    }

    /**
     * [THA] If the action is blocked and it was leaving torpor, the blocker does not get an opportunity for diablerie
     * (PIB 20121216): the action ends before block resolution.
     */
    @Test
    void mirrorWalkLeavingTorpor() {
        Scenario s = Scenario.table("Anna", "Bob");
        int ayelech = s.torpor("Anna", "Ayelech", 3);
        int trevon = s.ready("Bob", "Trevon Parker", 3);
        s.on("Bob", "Sport Bike", trevon);
        s.hand("Anna", "Mirror Walk");
        s.hand("Bob", "Spirit's Touch");
        s.turn("Anna", Phase.MINION).run("Anna: Ayelech leaves torpor", "Bob: Trevon Parker blocks",
                "Anna: play Mirror Walk [THA]", "Bob: play Spirit's Touch [aus]");
        assertTrue(s.g.log().contains("Ayelech is blocked by Trevon Parker"), log(s));
        assertTrue(s.g.log().contains("the action ends"), log(s));
        assertTrue(s.asked("Bob", "torpor.diablerie").isEmpty(), log(s));
        assertEquals(Zone.TORPOR, s.c(ayelech).zone());
        assertTrue(s.c(trevon).locked(), "locked by Mirror Walk");
    }

    /** Change of Target used while leaving torpor: the blocker gets no opportunity for diablerie (LSJ 20050105-2). */
    @Test
    void changeOfTargetLeavingTorpor() {
        Scenario s = Scenario.table("Anna", "Bob");
        int ayelech = s.torpor("Anna", "Ayelech", 3);
        int trevon = s.ready("Bob", "Trevon Parker", 3);
        s.on("Bob", "Sport Bike", trevon);
        s.hand("Anna", "Change of Target");
        s.turn("Anna", Phase.MINION).run("Anna: Ayelech leaves torpor", "Bob: Trevon Parker blocks",
                "Anna: play Change of Target");
        assertTrue(s.g.log().contains("Ayelech is blocked by Trevon Parker"), log(s));
        assertTrue(s.asked("Bob", "torpor.diablerie").isEmpty(), log(s));
        assertEquals(Zone.TORPOR, s.c(ayelech).zone());
        assertFalse(s.c(ayelech).locked(), "unlocked by Change of Target");
        assertEquals(3, s.c(ayelech).counters(), "the action failed: no cost");
    }

    // ---- Parity Shift, Toreador Justicar (G00158) ------------------------------------------------------------------

    /** A political action whose terms can't be met can't be played (G00158): Parity Shift with no richer Methuselah. */
    @Test
    void parityShiftNeedsARicherMethuselah() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Ayelech", 3);
        s.pool("Bob", 30);
        s.hand("Anna", "Parity Shift");
        s.turn("Anna", Phase.MINION);
        assertFalse(s.labels().stream().anyMatch(l -> l.contains("Parity Shift")), String.valueOf(s.labels()));
        s.pool("Bob", 31);
        s.turn("Anna", Phase.MINION);
        assertTrue(s.labels().stream().anyMatch(l -> l.contains("Parity Shift")), String.valueOf(s.labels()));
    }

    /**
     * If the target has less than 3 pool when the referendum passes, the caller chooses how to distribute it within
     * the bounds of the terms (LSJ 20010606): 2 points to Anna and 1 to Carl, but Bob has only 2 pool.
     */
    @Test
    void parityShiftTargetWithLessThanThree() {
        Scenario s = Scenario.table("Anna", "Bob", "Carl");
        s.ready("Anna", "Ayelech", 3);
        s.pool("Anna", 1);
        s.pool("Bob", 2);
        s.hand("Anna", "Parity Shift");
        s.turn("Anna", Phase.MINION).run("Anna: Ayelech plays Parity Shift", "Anna: Bob",
                "Anna: 1 point to Anna", "Anna: 1 point to Anna", "Anna: 1 point to Carl",
                "Anna: Ayelech: 2 votes for", "Anna: 1 point to Carl", "Anna: 1 point to Anna");
        assertTrue(s.g.log().contains("the referendum passes, 2 to 0"), log(s));
        List<Question> keep = s.asked("Anna", "effect.allocate");
        assertEquals(5, keep.size(), log(s));
        assertEquals(1, keep.get(4).options().size(), "Carl got his 1 point: only Anna has room left");
        assertTrue(s.ousted("Bob"), "0 pool");
        assertEquals(31, s.pool("Carl"));
        assertEquals(1 + 1 + 6, s.pool("Anna"), "her point, and 6 for ousting her prey");
    }

    // ---- Wider View ---------------------------------------------------------------------------------------------

    /**
     * Cards removed from the game are public (LSJ 20080314): Bob can't see the vampire in Anna's uncontrolled region,
     * and can once Wider View removes it.
     */
    @Test
    void widerViewRemovedCardsArePublic() {
        Scenario s = Scenario.table("Anna", "Bob");
        int lauren = s.uncontrolled("Anna", "Lauren", 0);
        s.crypt("Anna", "Nassir");
        s.card("Anna", "Wider View", Zone.IN_PLAY);
        PlayerView bob = new PlayerView(s.g, s.seat("Bob"));
        assertThrows(IllegalArgumentException.class, () -> bob.cardName(lauren));
        s.turn("Anna", Phase.INFLUENCE).run("Anna: use Wider View \"draw from crypt\"", "Anna: Lauren");
        assertEquals("Lauren", bob.cardName(lauren));
        assertTrue(bob.publicZone(s.seat("Anna"), Zone.REMOVED).contains(lauren));
    }

    // ---- Perfect Paragon (G00102) -----------------------------------------------------------------------------------

    /** [PRE] -1 intercept can be played any time before resolution; no block attempt is needed (LSJ 20020612). */
    @Test
    void perfectParagonWithoutABlock() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Tamoszius", 3);
        s.ready("Bob", "Lauren", 3);
        s.hand("Anna", "Perfect Paragon");
        s.turn("Anna", Phase.MINION).answer("Anna: Tamoszius bleeds Bob");
        assertTrue(s.labels().contains("play Perfect Paragon [PRE] with Tamoszius"), String.valueOf(s.labels()));
    }

    // ---- Precognition ------------------------------------------------------------------------------------------------

    /** Precognition's prevention needs a successful block (LSJ 20010813): a failed block leaves nothing. */
    @Test
    void precognitionNeedsTheBlock() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Ayelech", 3);
        s.ready("Bob", "Trevon Parker", 3);
        s.hand("Anna", "Mirror Walk");
        s.hand("Bob", "Precognition");
        s.turn("Anna", Phase.MINION).run("Anna: Ayelech hunts", "Bob: Trevon Parker blocks",
                "Bob: play Precognition [AUS]", "Anna: play Mirror Walk [tha]");
        assertTrue(s.g.log().contains("Trevon Parker fails to block"), log(s));
        assertTrue(s.g.triggers.isEmpty() && s.g.lastingAlive().isEmpty(), "gone with the action");
    }

    // ---- Resist Earth's Grasp (G00096) ------------------------------------------------------------------------------

    /**
     * An optional press can only be used during the current round (TOM 19960521): granted by Resist's maneuver in
     * round 1, unused (a second Resist presses instead), it is gone in round 2.
     */
    @Test
    void optionalPressOnlyThisRound() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Tamoszius", 8);
        s.ready("Bob", "Ayelech", 8);
        s.hand("Anna", "Resist Earth's Grasp", "Resist Earth's Grasp");
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius bleeds Bob", "Bob: Ayelech blocks", "Anna: pass",
                "Anna: play Resist Earth's Grasp [cel] with Tamoszius", "Anna: maneuver",
                "Anna: play Resist Earth's Grasp [cel] with Tamoszius", "Anna: press");
        assertTrue(s.g.log().contains("round 2"), log(s));
        // offered in round 1's press step only: in round 2 Anna has nothing left to press with, so isn't even asked
        assertEquals(1, s.asked("Anna", "combat.press").stream()
                .filter(q -> q.options().stream().anyMatch(o -> o.label().equals("use an optional press"))).count(), log(s));
        assertFalse(s.g.log().stream().anyMatch(l -> l.contains("optional press")), log(s));
    }

    // ---- Second Tradition: Domain -----------------------------------------------------------------------------------

    /** The card can't be played if the vampire can't burn the blood (G00097, ANK 20210226). */
    @Test
    void secondTraditionNeedsTheBlood() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Tamoszius", 3);
        int ayelech = s.ready("Bob", "Ayelech", 0);
        s.g.lock(ayelech);
        s.hand("Bob", "Second Tradition: Domain");
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius bleeds Bob");
        assertFalse(offeredAnywhere(s, "unlock and block"), log(s));
        assertEquals(29, s.pool("Bob"));
    }

    /** It can't be used by a vampire who can't attempt to block (G00124, LSJ 20010714-2): Pentex(TM) Subversion. */
    @Test
    void secondTraditionNotIfItCannotBlock() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Tamoszius", 3);
        int ayelech = s.ready("Bob", "Ayelech", 3);
        s.g.lock(ayelech);
        s.on("Anna", "Pentex(TM) Subversion", ayelech);
        s.hand("Bob", "Second Tradition: Domain");
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius bleeds Bob");
        assertFalse(offeredAnywhere(s, "unlock and block"), log(s));
        assertEquals(29, s.pool("Bob"));
    }

    /**
     * It can be used by a vampire already attempting to block (G00124, ANK 20181122-2): Ayelech woken by Eyes of Argus
     * attempts to block, still locked, and plays it for +2 intercept.
     */
    @Test
    void secondTraditionByTheBlocker() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Tamoszius", 3);
        int ayelech = s.ready("Bob", "Ayelech", 3);
        s.g.lock(ayelech);
        s.hand("Anna", "Resist Earth's Grasp");
        s.hand("Bob", "Eyes of Argus", "Second Tradition: Domain");
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius bleeds Bob", "Bob: play Eyes of Argus [AUS] with Ayelech",
                "Bob: Ayelech blocks", "Anna: play Resist Earth's Grasp [CEL] with Tamoszius", "Bob: unlock and block");
        assertTrue(s.g.log().contains("Tamoszius is blocked by Ayelech"), log(s));
        assertEquals(30, s.pool("Bob"));
    }

    // ---- Theft of Vitae ---------------------------------------------------------------------------------------------

    /** Theft of Vitae can target a minion with less blood than it steals (RTR 20010711): it takes what there is. */
    @Test
    void theftOfVitaeFromLessBlood() {
        Scenario s = Scenario.table("Anna", "Bob");
        int nassir = s.ready("Anna", "Nassir", 1);
        int ayelech = s.ready("Bob", "Ayelech", 3);
        s.hand("Bob", "Theft of Vitae");
        s.turn("Anna", Phase.MINION).run("Anna: Nassir bleeds Bob", "Bob: Ayelech blocks",
                "Bob: strike with Theft of Vitae [THA]");
        assertTrue(s.g.log().contains("Ayelech steals 1 from Nassir"), log(s));
        assertEquals(0, s.c(nassir).counters(), log(s));
        assertEquals(3, s.c(ayelech).counters(), "+1 stolen, 1 blood to mend the hand strike: " + log(s));
    }

    /**
     * Two Thefts of Vitae resolve together: blood is adjusted by the net gain and loss, and none drains (ANK 20200123):
     * Ayelech at capacity steals 2 and loses 1, so ends 1 over, then drains to capacity... unless netted: she ends at
     * capacity + 1 - excess drains only after the net. Both at capacity: net 0 each for [tha] against [tha].
     */
    @Test
    void theftOfVitaeBothWays() {
        Scenario s = Scenario.table("Anna", "Bob");
        int nassir = s.ready("Anna", "Nassir", 4);
        int ayelech = s.ready("Bob", "Ayelech", 7);
        s.hand("Anna", "Theft of Vitae");
        s.hand("Bob", "Theft of Vitae");
        s.turn("Anna", Phase.MINION).run("Anna: Nassir bleeds Bob", "Bob: Ayelech blocks",
                "Anna: strike with Theft of Vitae [tha]", "Bob: strike with Theft of Vitae [tha]");
        assertEquals(4, s.c(nassir).counters(), log(s));
        assertEquals(7, s.c(ayelech).counters(), "at capacity, 1 gained and 1 lost at once: nothing drains; " + log(s));
    }

    // ---- Toreador Grand Ball ----------------------------------------------------------------------------------------

    /**
     * The first Toreador of a Grand Ball can't be blocked on non-bleed actions even after it bleeds (LSJ 19970814):
     * Bret bleeds, is blocked, Change of Target unlocks him, and his hunt is unblockable.
     */
    @Test
    void grandBallAfterABleed() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Tamoszius", 3);
        int bret = s.ready("Anna", "Bret Stryker", 3);
        s.ready("Bob", "Lauren", 3);
        s.hand("Anna", "Toreador Grand Ball", "Change of Target");
        s.turn("Anna", Phase.MASTER).run("Anna: play Toreador Grand Ball", "Anna: Tamoszius", "Anna: Bret Stryker",
                "Anna: Bret Stryker bleeds Bob", "Bob: Lauren blocks", "Anna: play Change of Target");
        int blocks = s.asked("Bob", "action.block").size();
        assertFalse(s.c(bret).locked(), log(s));
        s.run("Anna: Bret Stryker hunts");
        assertEquals(blocks, s.asked("Bob", "action.block").size(), "the hunt can't be blocked: " + log(s));
    }

    /** The same vampire can be the other Toreador of several Grand Balls (TOM 19960528). */
    @Test
    void grandBallSameOtherToreador() {
        Scenario s = Scenario.table("Anna", "Bob");
        int tamoszius = s.ready("Anna", "Tamoszius", 3);
        int kathy = s.ready("Anna", "Kathy Glens", 3);
        s.ready("Anna", "Bret Stryker", 3);
        s.ready("Bob", "Lauren", 3);
        s.hand("Anna", "Toreador Grand Ball", "Toreador Grand Ball");
        s.turn("Anna", Phase.MASTER).run("Anna: play Toreador Grand Ball", "Anna: Tamoszius", "Anna: Bret Stryker");
        s.turn("Anna", Phase.MASTER, 3).run("Anna: play Toreador Grand Ball", "Anna: Kathy Glens", "Anna: Bret Stryker");
        assertTrue(s.c(tamoszius).locked() && s.c(kathy).locked(), log(s));
        assertEquals(2, s.g.player(0).cards(Zone.IN_PLAY).stream().filter(c -> s.g.name(c).equals("Toreador Grand Ball")).count());
    }

    // ---- Vessel -----------------------------------------------------------------------------------------------------

    /** Vessel can be used when the vampire is in torpor (PIB 20150522). */
    @Test
    void vesselInTorpor() {
        Scenario s = Scenario.table("Anna", "Bob");
        int lauren = s.ready("Anna", "Lauren", 3);
        s.on("Anna", "Vessel", lauren);
        s.g.sendToTorpor(lauren);
        s.turn("Anna", Phase.UNLOCK).run("Anna: use Vessel", "Anna: blood_to_pool");
        assertEquals(31, s.pool("Anna"), log(s));
        assertEquals(2, s.c(lauren).counters());
    }

    // ---- Villein ----------------------------------------------------------------------------------------------------

    /** The cost is paid as the pool is gained, so no oust in between (LSJ 20020620): Anna plays it with her last pool. */
    @Test
    void villeinWithTheLastPool() {
        Scenario s = Scenario.table("Anna", "Bob");
        int ayelech = s.ready("Anna", "Ayelech", 5);
        s.on("Anna", "Villein", ayelech);
        s.pool("Anna", 1);
        s.hand("Anna", "Villein");
        s.turn("Anna", Phase.MASTER).run("Anna: play Villein", "Anna: Ayelech", "Anna: 2");
        assertFalse(s.ousted("Anna"), log(s));
        assertEquals(2, s.pool("Anna"));
    }

    /** You must be able to pay the cost (ANK 20210714): a third Villein on her costs 2, not playable with 1 pool. */
    @Test
    void villeinMustBePayable() {
        Scenario s = Scenario.table("Anna", "Bob");
        int ayelech = s.ready("Anna", "Ayelech", 5);
        s.on("Anna", "Villein", ayelech);
        s.on("Anna", "Villein", ayelech);
        s.ready("Anna", "Nassir", 1);
        s.pool("Anna", 1);
        s.hand("Anna", "Villein");
        s.turn("Anna", Phase.MASTER).run("Anna: play Villein");
        assertFalse(s.labels().contains("Ayelech"), String.valueOf(s.labels()));
    }

    /** With less blood at resolution than announced, you take what you can (LSJ 20100216): 5 announced, 2 there. */
    @Test
    void villeinTakesWhatThereIs() {
        Scenario s = Scenario.table("Anna", "Bob");
        int ayelech = s.ready("Anna", "Ayelech", 2);
        s.hand("Anna", "Villein");
        s.turn("Anna", Phase.MASTER).run("Anna: play Villein", "Anna: Ayelech", "Anna: 5");
        assertEquals(32, s.pool("Anna"), log(s));
        assertEquals(0, s.c(ayelech).counters());
    }

    // ---- Voter Captivation (G00087) ---------------------------------------------------------------------------------

    /** A referendum that ousts the acting Methuselah leaves no time for Voter Captivation (RTR 19951110). */
    @Test
    void voterCaptivationTooLateWhenOusted() {
        Scenario s = Scenario.table("Anna", "Bob", "Carl");
        s.ready("Anna", "Tamoszius", 1);
        s.pool("Anna", 1);
        s.hand("Anna", "Kine Resources Contested", "Voter Captivation");
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius plays Kine Resources Contested",
                "Anna: 1 point to Anna", "Anna: 1 point to Bob", "Anna: 1 point to Bob", "Anna: 1 point to Carl",
                "Anna: Kine Resources Contested: 1 vote for");
        assertTrue(s.ousted("Anna"), log(s));
        assertFalse(offeredAnywhere(s, "play Voter Captivation"), log(s));
    }
}
