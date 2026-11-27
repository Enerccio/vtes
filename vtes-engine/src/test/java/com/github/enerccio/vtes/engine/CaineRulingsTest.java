package com.github.enerccio.vtes.engine;

import org.junit.jupiter.api.Test;

import java.util.List;

import static com.github.enerccio.vtes.engine.DeckRulingsTest.asked;
import static com.github.enerccio.vtes.engine.DeckRulingsTest.log;
import static com.github.enerccio.vtes.engine.DeckRulingsTest.offered;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The Milestone 6 decks ("Polish Caine Murderhobos" and "Magebabes"): the kernel pieces their cards needed, each with a
 * card that uses it, then the rulings no other scenario covered.
 */
class CaineRulingsTest {

    /** The index of the first question of that kind asked of anyone, or -1. */
    private static int first(Scenario s, String kind) {
        for (int i = 0; i < s.asked.size(); i++) {
            if (s.asked.get(i).kind().equals(kind)) {
                return i;
            }
        }
        return -1;
    }

    // ---- the end of a round: Taste of Vitae, Disarm ----------------------------------------------------------------

    /**
     * Taste of Vitae is played at the end of the round, after the presses are handled (RTR 20030519), and gains the blood
     * the opponent lost to damage that round.
     */
    @Test
    void tasteOfVitaeAfterThePresses() {
        Scenario s = Scenario.table("Anna", "Bob");
        int calebos = s.ready("Anna", "Calebos", 4);
        s.hand("Anna", "Taste of Vitae", "Shadow Boxing");
        int gerald = s.ready("Bob", "Gerald Windham", 5);
        s.turn("Anna", Phase.MINION).run("Anna: Calebos bleeds Bob", "Bob: Gerald Windham blocks",
                "Anna: Taste of Vitae");
        int press = first(s, "combat.press");
        int end = first(s, "combat.round_ends");
        assertTrue(press >= 0 && end > press, "the presses first: " + asked(s));
        assertEquals(3, s.c(gerald).counters, "2 blood lost to Calebos's hand strike (strength 2): " + log(s));
        assertEquals(5, s.c(calebos).counters, "3 after Gerald's hand strike, +2 from Taste of Vitae: " + log(s));
    }

    /** Taste of Vitae can be played if the opponent was burned that round (LSJ 20031201-2). */
    @Test
    void tasteOfVitaeAfterTheOpponentBurned() {
        Scenario s = Scenario.table("Anna", "Bob");
        int calebos = s.ready("Anna", "Calebos", 6);
        s.hand("Anna", "Taste of Vitae", "Decapitate", "Decapitate");
        int gerald = s.ready("Bob", "Gerald Windham", 1);
        s.turn("Anna", Phase.MINION).run("Anna: Calebos bleeds Bob", "Bob: Gerald Windham blocks",
                "Anna: Decapitate [pot]", "Anna: hand_strike", "Anna: Decapitate [POT]", "Anna: Taste of Vitae");
        assertEquals(Zone.ASH_HEAP, s.c(gerald).zone(), log(s));
        assertTrue(s.g.log().stream().anyMatch(l -> l.contains("Taste of Vitae")), log(s));
        assertEquals(6 - 2 - 1 - 2 + 1, s.c(calebos).counters, "two Decapitates, a hand strike, Gerald's 1 blood lost to "
                + "damage: " + log(s));
    }

    /** Taste of Vitae cannot be played against an ally (PIB 20121028). */
    @Test
    void tasteOfVitaeNotAgainstAnAlly() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Calebos", 4);
        s.hand("Anna", "Taste of Vitae");
        s.ready("Bob", "Test Ally", 3);
        s.turn("Anna", Phase.MINION).run("Anna: Calebos bleeds Bob", "Bob: Test Ally blocks");
        assertTrue(s.g.log().contains("combat ends"), log(s));
        assertFalse(offered(s, "Anna", "Taste of Vitae"), asked(s));
    }

    /**
     * Disarm is played at the end of a round at close range in which this vampire inflicted more damage, after the
     * presses (RTR 20030519): Calebos (strength 2) against Gerald Windham (1).
     */
    @Test
    void disarmAtTheEndOfTheRound() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Calebos", 6);
        s.hand("Anna", "Disarm", "Shadow Boxing");
        int gerald = s.ready("Bob", "Gerald Windham", 5);
        s.turn("Anna", Phase.MINION).run("Anna: Calebos bleeds Bob", "Bob: Gerald Windham blocks", "Anna: Disarm [pot]",
                "Anna: Gerald Windham");
        int press = first(s, "combat.press");
        int end = first(s, "combat.round_ends");
        assertTrue(press >= 0 && end > press, "the presses first: " + asked(s));
        assertEquals(Zone.TORPOR, s.c(gerald).zone(), log(s) + "\n" + asked(s) + "\npending: " + s.pending());
        assertTrue(s.g.player(s.seat("Bob")).zone(Zone.TORPOR).contains(gerald)
                && s.c(gerald).attached.stream().anyMatch(c -> s.g.name(c).equals("Disarm")), log(s));
    }

    // ---- Immortal Grapple ----------------------------------------------------------------------------------------

    /** A second Immortal Grapple cannot be played in the same round (ANK 20200525-2: the card text forbids it). */
    @Test
    void immortalGrappleOncePerRound() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Calebos", 6);
        s.hand("Anna", "Immortal Grapple", "Immortal Grapple");
        s.ready("Bob", "Gerald Windham", 5);
        s.turn("Anna", Phase.MINION).run("Anna: Calebos bleeds Bob", "Bob: Gerald Windham blocks",
                "Anna: Immortal Grapple [pot]");
        long offers = s.asked("Anna", "combat.before_strikes").stream()
                .filter(q -> q.options().stream().anyMatch(o -> o.label().contains("Immortal Grapple"))).count();
        assertEquals(1, offers, asked(s));
    }

    /**
     * Immortal Grapple [POT] sets the next round's range: once set, the determine range step is skipped (RTR 19970630),
     * so Gerald Windham's Apportation [THA] maneuver is offered in the first round only.
     */
    @Test
    void immortalGrappleSetsTheNextRange() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Calebos", 8);
        s.hand("Anna", "Immortal Grapple");
        s.ready("Bob", "Gerald Windham", 8);
        s.hand("Bob", "Apportation");
        s.turn("Anna", Phase.MINION).run("Anna: Calebos bleeds Bob", "Bob: Gerald Windham blocks",
                "Anna: Immortal Grapple [POT]", "Anna: use an optional press");
        assertTrue(s.g.log().contains("round 2"), log(s));
        long maneuvers = s.asked("Bob", "combat.maneuver").stream()
                .filter(q -> q.options().stream().anyMatch(o -> o.label().contains("Apportation"))).count();
        assertEquals(1, maneuvers, "the first round only: " + asked(s));
    }

    /**
     * A minion committed to a strike that is not a hand strike (the maneuver of a .44 Magnum) gets no strike under
     * Immortal Grapple (TOM 19951217).
     */
    @Test
    void immortalGrappleAgainstACommittedGun() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Calebos", 8);
        s.hand("Anna", "Immortal Grapple", "Shadow Boxing");
        int gerald = s.ready("Bob", "Gerald Windham", 8);
        s.on("Bob", ".44 Magnum", gerald);
        s.turn("Anna", Phase.MINION).run("Anna: Calebos bleeds Bob", "Bob: Gerald Windham blocks",
                "Bob: use .44 Magnum", "Anna: Shadow Boxing", "Anna: maneuver", "Anna: Immortal Grapple [pot]");
        assertTrue(s.g.log().contains("range: close"), log(s));
        assertTrue(s.g.log().contains("Gerald Windham has no strike"), log(s));
    }

    // ---- Canine Horde, Ensnare a Beast ---------------------------------------------------------------------------

    /** Canine Horde [ANI] cannot be used if there is no equipment to destroy (RTR 19980928). */
    @Test
    void canineHordeNeedsEquipment() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Calebos", 6);
        s.hand("Anna", "Canine Horde");
        s.ready("Bob", "Gerald Windham", 5);
        s.turn("Anna", Phase.MINION).run("Anna: Calebos bleeds Bob", "Bob: Gerald Windham blocks");
        assertTrue(offered(s, "Anna", "Canine Horde [ani]"), asked(s));
        assertFalse(offered(s, "Anna", "Canine Horde [ANI]"), asked(s));

        Scenario t = Scenario.table("Anna", "Bob");
        t.ready("Anna", "Calebos", 6);
        t.hand("Anna", "Canine Horde");
        int g = t.ready("Bob", "Gerald Windham", 5);
        int magnum = t.on("Bob", ".44 Magnum", g);
        t.turn("Anna", Phase.MINION).run("Anna: Calebos bleeds Bob", "Bob: Gerald Windham blocks",
                "Anna: Canine Horde [ANI]", "Anna: .44 Magnum");
        assertEquals(Zone.ASH_HEAP, t.c(magnum).zone(), log(t));
    }

    /**
     * Ensnare a Beast [ANI]: the acting minion's strike cards cost 1 more blood, paid as the strike is declared
     * (LSJ 20090703).
     */
    @Test
    void ensnareABeastTaxesStrikeCards() {
        Scenario s = Scenario.table("Anna", "Bob");
        int gerald = s.ready("Anna", "Gerald Windham", 6);
        s.hand("Anna", "Test Grapple");
        int calebos = s.ready("Bob", "Calebos", 6);
        s.c(calebos).path = "Caine"; // Ensnare a Beast requires the Path of Caine
        s.hand("Bob", "Ensnare a Beast");
        s.turn("Anna", Phase.MINION).run("Anna: Gerald Windham bleeds Bob", "Bob: Calebos blocks",
                "Bob: Ensnare a Beast [ANI]", "Anna: Test Grapple");
        assertTrue(s.g.log().stream().anyMatch(l -> l.contains("Gerald Windham strikes") && l.contains("Test Grapple")), log(s));
        // the card's own cost (none) and Ensnare's 1, then Calebos's hand strike for 2
        assertEquals(6 - 1 - 2, s.c(gerald).counters, log(s));
    }

    // ---- after the combat of a block: Cats' Guidance, Shadow Boxing ---------------------------------------------

    /**
     * Cats' Guidance [ani] is played after the combat resulting from the block (RTR 19980623) and unlocks the blocker;
     * not by a blocker sent to torpor in that combat (RBK reaction-cards).
     */
    @Test
    void catsGuidanceAfterTheCombat() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Calebos", 6);
        // Beast has inferior Animalism only, so the [ANI] intercept isn't offered first
        int beast = s.ready("Bob", "Beast, The Leatherface of Detroit", 6);
        s.hand("Bob", "Cats' Guidance");
        s.turn("Anna", Phase.MINION).run("Anna: Calebos bleeds Bob", "Bob: Beast, The Leatherface of Detroit blocks",
                "Bob: Cats' Guidance [ani]");
        assertFalse(s.c(beast).locked, log(s));
        assertEquals(1, s.asked("Bob", "action.after_combat").size(), asked(s));

        Scenario t = Scenario.table("Anna", "Bob");
        t.ready("Anna", "Calebos", 6);
        t.hand("Anna", "Decapitate");
        int gerald = t.ready("Bob", "Gerald Windham", 1);
        t.hand("Bob", "Cats' Guidance");
        t.turn("Anna", Phase.MINION).run("Anna: Calebos bleeds Bob", "Bob: Gerald Windham blocks",
                "Anna: Decapitate [pot]", "Anna: hand_strike");
        assertEquals(Zone.TORPOR, t.c(gerald).zone(), log(t));
        assertFalse(offered(t, "Bob", "Cats' Guidance"), asked(t));
    }

    /**
     * Shadow Boxing [OBF][POT]: after the combat of a block, the blocker gone to torpor, the acting vampire burns 1 blood
     * to continue the action as if unblocked, and the bleed goes through.
     */
    @Test
    void shadowBoxingContinuesTheAction() {
        Scenario s = Scenario.table("Anna", "Bob");
        int calebos = s.ready("Anna", "Calebos", 8);
        s.hand("Anna", "Shadow Boxing", "Decapitate");
        int gerald = s.ready("Bob", "Gerald Windham", 1);
        s.pool("Bob", 20);
        s.turn("Anna", Phase.MINION).run("Anna: Calebos bleeds Bob", "Bob: Gerald Windham blocks",
                "Anna: Decapitate [pot]", "Anna: hand_strike", "Anna: Shadow Boxing [OBF][POT]");
        assertEquals(Zone.TORPOR, s.c(gerald).zone(), log(s));
        assertTrue(s.g.log().contains("Calebos's action continues as if unblocked"), log(s));
        assertEquals(19, s.pool("Bob"), log(s));
        assertEquals(8 - 2 - 1 - 1, s.c(calebos).counters, "Decapitate, Gerald's hand strike, Shadow Boxing: " + log(s));
    }

    // ---- Decapitate --------------------------------------------------------------------------------------------

    /**
     * Decapitate's +2 is added to a melee weapon's strike and inherits its properties (RTR 19970630): Femur of Toomler's
     * strength+1 aggravated becomes 2 + 1 + 2 aggravated.
     */
    @Test
    void decapitateWithAnAggravatedWeapon() {
        Scenario s = Scenario.table("Anna", "Bob");
        int calebos = s.ready("Anna", "Calebos", 6);
        s.on("Anna", "Femur of Toomler", calebos);
        s.hand("Anna", "Decapitate");
        int gerald = s.ready("Bob", "Gerald Windham", 8);
        s.turn("Anna", Phase.MINION).run("Anna: Calebos bleeds Bob", "Bob: Gerald Windham blocks",
                "Anna: Decapitate [pot]", "Anna: weapon_strike");
        assertEquals(5, s.g.lastCombat.inflicted[0], log(s));
        assertEquals(Zone.TORPOR, s.c(gerald).zone(), "aggravated damage can't be mended: " + log(s));
    }

    // ---- Tension in the Ranks, Fame, Abbot, Beast -------------------------------------------------------------

    /** Tension in the Ranks: a ready vampire sent to torpor, or burned, costs its controller 1 pool. */
    @Test
    void tensionInTheRanks() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.card("Anna", "Tension in the Ranks", Zone.IN_PLAY);
        s.ready("Anna", "Calebos", 6);
        int gerald = s.ready("Bob", "Gerald Windham", 1);
        s.pool("Bob", 20);
        s.turn("Anna", Phase.MINION).run("Anna: Calebos bleeds Bob", "Bob: Gerald Windham blocks");
        assertEquals(Zone.TORPOR, s.c(gerald).zone(), log(s));
        assertEquals(19, s.pool("Bob"), log(s));

        Scenario t = Scenario.table("Anna", "Bob");
        t.card("Anna", "Tension in the Ranks", Zone.IN_PLAY);
        t.ready("Anna", "Calebos", 8);
        t.hand("Anna", "Decapitate", "Decapitate");
        int g = t.ready("Bob", "Gerald Windham", 1);
        t.pool("Bob", 20);
        t.turn("Anna", Phase.MINION).run("Anna: Calebos bleeds Bob", "Bob: Gerald Windham blocks",
                "Anna: Decapitate [pot]", "Anna: hand_strike", "Anna: Decapitate [POT]");
        assertEquals(Zone.ASH_HEAP, t.c(g).zone(), log(t));
        assertEquals(19, t.pool("Bob"), "burned instead of going to torpor: 1 pool, once: " + log(t));
    }

    /**
     * Fame: the pool burned during the unlock phase is one of the turn player's unlock effects, ordered with the others
     * (LSJ 20110121): offered beside the Edge.
     */
    @Test
    void fameInTheUnlockPhase() {
        Scenario s = Scenario.table("Anna", "Bob");
        int gerald = s.torpor("Bob", "Gerald Windham", 2);
        s.on("Bob", "Fame", gerald);
        s.ready("Anna", "Calebos", 3);
        s.edge("Anna");
        s.pool("Anna", 20);
        s.turn("Anna", Phase.UNLOCK).run("Anna: gain 1 pool from the Edge");
        assertEquals(20, s.pool("Anna"), "the Edge's 1, then Fame's 1: " + log(s));
        assertTrue(s.asked("Anna", "unlock").stream().anyMatch(q -> q.options().stream()
                .anyMatch(o -> o.label().contains("Fame"))), asked(s));
    }

    /**
     * Abbot's +1 intercept applies to actions directed at its bearer's controller, their cards included (LSJ 20061222):
     * Puppet Master [DOM] aimed at Bob's vampire is blocked by Bob's vampire with Abbot.
     */
    @Test
    void abbotAgainstAnActionAtYourCard() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Gerald Windham", 6); // +1 stealth
        s.hand("Anna", "Puppet Master");
        int calebos = s.ready("Bob", "Calebos", 6);
        s.on("Bob", "Abbot", calebos);
        s.ready("Bob", "Christanius Lionel, The Mad Chronicler", 3);
        s.turn("Anna", Phase.MINION).run("Anna: Gerald Windham plays Puppet Master [DOM]", "Anna: Bob",
                "Anna: Christanius",
                "Bob: Calebos blocks");
        assertTrue(s.g.log().contains("Gerald Windham is blocked by Calebos"), log(s));
    }

    /** Beast cannot take an action to equip or to employ a retainer (LSJ 20050315). */
    @Test
    void beastCannotEquipOrEmploy() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Beast, The Leatherface of Detroit", 6);
        s.ready("Anna", "Calebos", 6);
        s.hand("Anna", ".44 Magnum", "Twisted Bloodhound");
        s.ready("Bob", "Gerald Windham", 5);
        s.turn("Anna", Phase.MINION).run();
        List<String> labels = s.labels();
        assertTrue(labels.stream().anyMatch(l -> l.startsWith("Calebos") && l.contains(".44 Magnum")), labels.toString());
        assertFalse(labels.stream().anyMatch(l -> l.startsWith("Beast") && (l.contains(".44 Magnum")
                || l.contains("Twisted Bloodhound"))), labels.toString());
    }

    // ---- paths, Obedience, Golconda ------------------------------------------------------------------------------

    /**
     * A Sabbat vampire with no path may burn 1 blood in its controller's influence phase to follow one (the user's
     * table rule, docs/design.md); a card that requires a path is played only by a vampire following it.
     */
    @Test
    void sabbatVampireTakesAPath() {
        Scenario s = Scenario.table("Anna", "Bob");
        int calebos = s.ready("Anna", "Calebos", 4);
        s.turn("Anna", Phase.INFLUENCE).run("Anna: Calebos burns 1 blood to follow the Path of Caine");
        assertEquals("Caine", s.c(calebos).path, log(s));
        assertEquals(3, s.c(calebos).counters, log(s));
        assertFalse(s.labels().stream().anyMatch(l -> l.startsWith("Calebos burns 1 blood")), "one path: " + s.labels());

        Scenario t = Scenario.table("Anna", "Bob");
        t.ready("Anna", "Gerald Windham", 6);
        t.ready("Bob", "Calebos", 6); // no path
        t.hand("Bob", "Ensnare a Beast");
        t.turn("Anna", Phase.MINION).run("Anna: Gerald Windham bleeds Bob", "Bob: Calebos blocks");
        assertFalse(offered(t, "Bob", "Ensnare a Beast"), asked(t));
    }

    /**
     * Obedience [dom]: the action ends before the combat, the acting vampire unlocks, and it has reached resolution, so
     * it can't be repeated (LSJ 20070709); a different basic action can still be taken (LSJ 20060522).
     */
    @Test
    void obedienceEndsTheAction() {
        Scenario s = Scenario.table("Anna", "Bob");
        int christanius = s.ready("Anna", "Christanius Lionel, The Mad Chronicler", 3);
        s.ready("Bob", "Gerald Windham", 6);
        s.hand("Bob", "Obedience");
        s.turn("Anna", Phase.MINION).run("Anna: Christanius Lionel, The Mad Chronicler bleeds Bob",
                "Bob: Gerald Windham blocks", "Bob: Obedience [dom]");
        assertFalse(s.g.log().contains("combat: Christanius Lionel, The Mad Chronicler and Gerald Windham"), log(s));
        assertFalse(s.c(christanius).locked, log(s));
        List<String> labels = s.labels();
        assertFalse(labels.contains("Christanius Lionel, The Mad Chronicler bleeds Bob"), labels.toString());
        assertTrue(labels.contains("Christanius Lionel, The Mad Chronicler hunts"), labels.toString());
    }

    /** Soul Gem of Etrius does not trigger when its bearer is removed from the game (Golconda: Inner Peace, LSJ 20000113). */
    @Test
    void soulGemNotOnARemoval() {
        Scenario s = Scenario.table("Anna", "Bob");
        int arika = s.ready("Bob", "Arika", 11);
        int gem = s.on("Bob", "Soul Gem of Etrius", arika);
        s.crypt("Bob", "Calebos");
        s.hand("Anna", "Golconda: Inner Peace");
        s.pool("Bob", 20);
        s.turn("Anna", Phase.MASTER).run("Anna: play Golconda", "Anna: Arika", "Bob: gain_pool");
        assertEquals(Zone.REMOVED, s.c(arika).zone(), log(s));
        assertEquals(31, s.pool("Bob"), "her capacity: " + log(s));
        assertTrue(s.g.player(s.seat("Bob")).zone(Zone.CRYPT).size() == 1, "no crypt card drawn: " + log(s));
        assertEquals(Zone.ASH_HEAP, s.c(gem).zone(), log(s));
    }

    /**
     * Garibaldi-Meucci Museum ends a combat before range: the end of the round still comes, so Taste of Vitae can be
     * played (RTR 20001020, with RTR 20030519's "if the round ends prematurely").
     */
    @Test
    void tasteOfVitaeAfterGaribaldiEndsTheCombat() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Leumeah", 6);
        s.hand("Anna", "Taste of Vitae");
        s.ready("Bob", "Atiena", 6);
        s.card("Bob", "Garibaldi-Meucci Museum", Zone.IN_PLAY);
        s.turn("Anna", Phase.MINION).run("Anna: Leumeah bleeds Bob", "Bob: Atiena blocks",
                "Bob: use Garibaldi-Meucci Museum", "Bob: Atiena", "Anna: Taste of Vitae");
        assertTrue(s.g.log().stream().anyMatch(l -> l.contains("play Taste of Vitae")), log(s));
    }

    /** Soul Gem of Etrius still puts itself on the new vampire when that one cannot have equipment (LSJ 20100527). */
    @Test
    void soulGemOnBeast() {
        Scenario s = Scenario.table("Anna", "Bob");
        int arika = s.ready("Bob", "Arika", 1);
        int gem = s.on("Bob", "Soul Gem of Etrius", arika);
        s.crypt("Bob", "Beast, The Leatherface of Detroit");
        s.ready("Anna", "Calebos", 8);
        s.hand("Anna", "Decapitate", "Decapitate");
        s.turn("Anna", Phase.MINION).run("Anna: Calebos bleeds Bob", "Bob: Arika blocks", "Anna: Decapitate [pot]",
                "Anna: hand_strike", "Anna: Decapitate [POT]");
        int beast = s.g.player(s.seat("Bob")).zone(Zone.READY).stream()
                .filter(c -> s.g.name(c).startsWith("Beast")).findFirst().orElse(-1);
        assertTrue(beast >= 0, log(s));
        assertEquals(beast, s.c(gem).host, log(s));
    }
}
