package com.github.enerccio.vtes.engine;

import org.junit.jupiter.api.Test;

import static com.github.enerccio.vtes.engine.DeckRulingsTest.asked;
import static com.github.enerccio.vtes.engine.DeckRulingsTest.log;
import static com.github.enerccio.vtes.engine.DeckRulingsTest.offered;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The Milestone 11 decks, "Carna with Guns" (Tremere with Ivory Bows, Target Vitals, Rego Motum, Telepathic Tracking)
 * and "fakir matador" (Fakir al Sidi and the Akunanse with Fortitude, Abombwe and Animalism combat): each kernel piece
 * with a card that uses it, then the rulings.
 */
class CarnaFakirTest {

    // ---- the crypt -------------------------------------------------------------------------------------------------

    /** Fakir burns 3 blood before votes are cast to have the referendum fail, whatever the votes. */
    @Test
    void fakirMakesTheReferendumFail() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Arika", 11);
        s.hand("Anna", "Kine Resources Contested");
        int fakir = s.ready("Bob", "Fakir al Sidi", 11);
        s.turn("Anna", Phase.MINION).run("Anna: Arika plays Kine Resources Contested", "Bob: no block",
                "Anna: 1 point to Bob", "Anna: 1 point to Bob", "Anna: 1 point to Bob", "Anna: 1 point to Anna",
                "Bob: referendum fails");
        assertEquals(8, s.c(fakir).counters(), log(s));
        assertTrue(s.g.log().contains("the referendum fails, 0 to 0"), log(s));
        assertTrue(s.asked("Anna", "referendum.polling").isEmpty(), "no votes cast: " + asked(s));
        assertEquals(30, s.pool("Bob"), log(s));
    }

    /** Frondator's rescue costs 1 blood, not 2 (p. 23); another rescuer pays 2. */
    @Test
    void frondatorRescuesForOne() {
        Scenario s = Scenario.table("Anna", "Bob");
        int ayelech = s.torpor("Anna", "Ayelech", 1);
        int frondator = s.ready("Anna", "Frondator", 3);
        s.ready("Bob", "Trevon Parker", 3);
        s.turn("Anna", Phase.MINION).run("Anna: Frondator rescues Ayelech", "Bob: no block",
                "Anna: Frondator pays 1, Ayelech pays 0");
        assertEquals(Zone.READY, s.c(ayelech).zone(), log(s));
        assertEquals(2, s.c(frondator).counters(), log(s));
        int other = s.ready("Anna", "Tamoszius", 3);
        assertEquals(2, Torpor.rescueCost(s.g, other, ayelech), "not Frondator: 2");
        assertEquals(1, Torpor.rescueCost(s.g, frondator, ayelech));
    }

    /** Martin gets -1 bleed against a Methuselah with no ready Tremere or Tremere antitribu. */
    @Test
    void martinBleedsLessAgainstNoTremere() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Martin Franckel", 3);
        s.ready("Bob", "Tamoszius", 3); // a Toreador
        s.turn("Anna", Phase.MINION).run("Anna: Martin Franckel bleeds Bob", "Bob: no block");
        assertEquals(30, s.pool("Bob"), log(s)); // 1 - 1

        s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Martin Franckel", 3);
        s.ready("Bob", "Eugenio Estevez", 3);
        s.turn("Anna", Phase.MINION).run("Anna: Martin Franckel bleeds Bob", "Bob: no block");
        assertEquals(29, s.pool("Bob"), log(s));
    }

    /**
     * Andrew Stuart plays a card requiring Thaumaturgy: the top card of his library is revealed, and if it requires
     * Thaumaturgy too the card is cancelled and he burns 1 blood (before anyone else may cancel it, LSJ 20100728).
     */
    @Test
    void andrewStuartRevealsTheTopCard() {
        Scenario s = Scenario.table("Anna", "Bob");
        int andrew = s.ready("Anna", "Andrew Stuart", 5);
        int bob = s.ready("Bob", "Trevon Parker", 3);
        s.hand("Anna", "Rego Motum");
        s.library("Anna", "Rego Motum");
        s.on("Bob", "Ivory Bow", bob);
        s.turn("Anna", Phase.MINION).run("Anna: Andrew Stuart bleeds Bob", "Bob: Trevon Parker blocks",
                "Bob: Ivory Bow", "Anna: Rego Motum [tha]");
        assertTrue(s.g.log().stream().anyMatch(l -> l.contains("Rego Motum is cancelled")), log(s));
        // the Bow's aggravated damage is not prevented: torpor; 5, -1 for Rego Motum's cost (a cancelled card's cost
        // is paid), -1 burned
        assertEquals(Zone.TORPOR, s.c(andrew).zone(), log(s));
        assertEquals(3, s.c(andrew).counters(), log(s));

        // a top card that doesn't require Thaumaturgy: Rego Motum prevents 2
        s = Scenario.table("Anna", "Bob");
        andrew = s.ready("Anna", "Andrew Stuart", 5);
        bob = s.ready("Bob", "Trevon Parker", 3);
        s.hand("Anna", "Rego Motum");
        s.library("Anna", "Target Vitals");
        s.on("Bob", "Ivory Bow", bob);
        s.turn("Anna", Phase.MINION).run("Anna: Andrew Stuart bleeds Bob", "Bob: Trevon Parker blocks",
                "Bob: Ivory Bow", "Anna: Rego Motum [tha]");
        assertEquals(Zone.READY, s.c(andrew).zone(), log(s));
        assertEquals(4, s.c(andrew).counters(), log(s)); // the cost only
    }

    /** Carna burns one of her retainers in the unlock phase to gain 2 blood. */
    @Test
    void carnaBurnsARetainer() {
        Scenario s = Scenario.table("Anna", "Bob");
        int carna = s.ready("Anna", "Carna, The Princess Witch", 3);
        int raven = s.on("Anna", "Raven Spy", carna);
        s.turn("Anna", Phase.UNLOCK).run("Anna: burn a retainer", "Anna: Raven Spy");
        assertEquals(5, s.c(carna).counters(), log(s));
        assertEquals(Zone.ASH_HEAP, s.c(raven).zone(), log(s));
    }

    // ---- the library -----------------------------------------------------------------------------------------------

    /** Owl Companion: while the employer is in combat, the opposing minion's controller plays with an open hand. */
    @Test
    void owlCompanionOpensTheHand() {
        Scenario s = Scenario.table("Anna", "Bob");
        int amavi = s.ready("Anna", "Amavi", 8);
        s.on("Anna", "Owl Companion", amavi);
        s.ready("Bob", "Trevon Parker", 3);
        s.hand("Bob", "Target Vitals");
        PlayerView anna = s.g.view(s.seat("Anna"));
        assertNull(anna.handOf(s.seat("Bob")), "not in combat");
        s.turn("Anna", Phase.MINION).run("Anna: Amavi bleeds Bob", "Bob: Trevon Parker blocks");
        // the run stops in combat, at Anna's first question there
        if (s.g.combat != null) {
            assertNotNull(anna.handOf(s.seat("Bob")), log(s));
        }
        assertTrue(Statics.of(s.g, "open_hand").isEmpty() || s.g.combat != null);
    }

    /** Devil-Channel: Hands [abo] cancels a frenzy card played on its vampire as it is played (Rötschreck). */
    @Test
    void devilChannelCancelsRotschreck() {
        Scenario s = Scenario.table("Anna", "Bob", "Carl");
        int amavi = s.ready("Anna", "Amavi", 8);
        int tamoszius = s.ready("Bob", "Tamoszius", 4);
        s.on("Bob", "Flamethrower", tamoszius); // the aggravated strike Rötschreck needs
        s.hand("Anna", "Devil-Channel: Hands");
        s.hand("Carl", "Rötschreck");
        s.turn("Anna", Phase.MINION).run("Anna: Amavi bleeds Bob", "Bob: Tamoszius blocks",
                "Bob: Flamethrower", "Carl: play Rötschreck", "Carl: Amavi",
                "Anna: play Devil-Channel: Hands [abo] \"reflex\" with Amavi");
        assertTrue(s.g.log().stream().anyMatch(l -> l.contains("Rötschreck is cancelled")), log(s) + "\n" + asked(s));
        // no Rötschreck on Amavi: the combat goes on, and the Flamethrower's aggravated damage sends her to torpor
        assertTrue(s.c(amavi).attached().isEmpty(), log(s));
        assertFalse(s.g.log().stream().anyMatch(l -> l.contains("combat ends") && l.contains("Rötschreck")), log(s));
    }

    /** Devil-Channel: Hands [abo] as a frenzy card: the vampire's hand damage is aggravated this combat. */
    @Test
    void devilChannelAggravatesHandStrikes() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Amavi", 8);
        int trevon = s.ready("Bob", "Trevon Parker", 1);
        s.hand("Anna", "Devil-Channel: Hands");
        s.turn("Anna", Phase.MINION).run("Anna: Amavi bleeds Bob", "Bob: Trevon Parker blocks",
                "Anna: Devil-Channel: Hands [abo]");
        // 1 aggravated against 1 blood: mended by the blood, then wounded by the aggravated point? 1 point: 1 blood
        // used, so no: aggravated damage can't be mended (p. 31): Trevon goes to torpor
        assertEquals(Zone.TORPOR, s.c(trevon).zone(), log(s));
    }

    /**
     * Target Vitals: if the strike inflicts damage, +2 damage and the opponent cannot press this round; the opposing
     * Methuselah may discard two combat cards to cancel it as it is played.
     */
    @Test
    void targetVitals() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Amavi", 8);
        int trevon = s.ready("Bob", "Trevon Parker", 5);
        s.hand("Anna", "Target Vitals");
        s.turn("Anna", Phase.MINION).run("Anna: Amavi bleeds Bob", "Bob: Trevon Parker blocks",
                "Anna: Target Vitals");
        assertTrue(s.g.log().stream().anyMatch(l -> l.contains("aim: +2 damage")), log(s) + "\n" + asked(s));
        assertEquals(2, s.c(trevon).counters(), log(s)); // 1 + 2

        s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Amavi", 8);
        trevon = s.ready("Bob", "Trevon Parker", 5);
        s.hand("Anna", "Target Vitals");
        s.hand("Bob", "Rego Motum", "Hidden Strength");
        s.turn("Anna", Phase.MINION).run("Anna: Amavi bleeds Bob", "Bob: Trevon Parker blocks",
                "Anna: Target Vitals", "Bob: to cancel Target Vitals");
        assertTrue(s.g.log().stream().anyMatch(l -> l.contains("Target Vitals is cancelled")), log(s) + "\n" + asked(s));
        assertEquals(4, s.c(trevon).counters(), log(s));
    }

    /** Hidden Strength prevents X+1 for X blood. */
    @Test
    void hiddenStrength() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Fakir al Sidi", 11); // strength 2
        int nestor = s.ready("Bob", "Nestor Kaba", 4);
        s.hand("Bob", "Hidden Strength");
        s.turn("Anna", Phase.MINION).run("Anna: Fakir al Sidi bleeds Bob", "Bob: Nestor Kaba blocks",
                "Bob: play Hidden Strength [for] with Nestor Kaba (X = 1)");
        assertEquals(3, s.c(nestor).counters(), log(s) + "\n" + asked(s)); // 1 paid, 2 prevented
    }

    /** Telepathic Tracking [AUS]: combat would end with both ready; instead a new round starts. */
    @Test
    void telepathicTrackingStartsANewRound() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Carna, The Princess Witch", 7);
        s.ready("Bob", "Trevon Parker", 5);
        s.hand("Anna", "Telepathic Tracking");
        s.turn("Anna", Phase.MINION).run("Anna: Carna, The Princess Witch bleeds Bob", "Bob: Trevon Parker blocks",
                "Anna: pass", "Anna: play Telepathic Tracking [AUS] with Carna, The Princess Witch");
        assertTrue(s.g.log().stream().anyMatch(l -> l.contains("round 2 instead of the end of combat")), log(s) + "\n" + asked(s));
    }

    /**
     * Undead Persistence [for]: the vampire that should go to torpor doesn't until combat ends, gets an optional press,
     * and goes to torpor after combat.
     */
    @Test
    void undeadPersistence() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Fakir al Sidi", 11);
        int nestor = s.ready("Bob", "Nestor Kaba", 1);
        s.hand("Bob", "Undead Persistence");
        s.turn("Anna", Phase.MINION).run("Anna: Fakir al Sidi bleeds Bob", "Bob: Nestor Kaba blocks",
                "Bob: Undead Persistence [for]");
        assertTrue(s.g.log().stream().anyMatch(l -> l.contains("Nestor Kaba will not go to torpor until combat ends")), log(s));
        assertEquals(Zone.TORPOR, s.c(nestor).zone(), log(s));
        assertTrue(s.g.log().stream().anyMatch(l -> l.contains("Nestor Kaba goes to torpor after combat")), log(s));
    }

    /** Conquer the Beast [ani]: a mandatory press each round while its counters last. */
    @Test
    void conquerTheBeastPresses() {
        Scenario s = Scenario.table("Anna", "Bob");
        int amavi = s.ready("Anna", "Amavi", 8);
        s.ready("Bob", "Trevon Parker", 8);
        s.hand("Anna", "Conquer the Beast");
        s.turn("Anna", Phase.MINION).run("Anna: Amavi bleeds Bob", "Bob: Trevon Parker blocks",
                "Anna: Conquer the Beast [ani]");
        assertTrue(s.g.log().stream().anyMatch(l -> l.contains("Amavi presses to continue")), log(s));
        assertTrue(s.g.log().stream().anyMatch(l -> l.equals("round 4")), log(s));
        assertFalse(s.g.log().stream().anyMatch(l -> l.equals("round 5")), log(s));
        assertEquals(Zone.ASH_HEAP, s.g.card(s.g.players.get(0).zone(Zone.ASH_HEAP).getFirst()).zone(), log(s));
        assertTrue(s.c(amavi).counters() < 8, log(s));
    }

    /**
     * The Erciyes Fragments: lock to move a library card from the prey's ash heap to it; the card is played from it as
     * from the hand, not replaced, and removed from the game when it would be burned.
     */
    @Test
    void erciyesFragments() {
        Scenario s = Scenario.table("Anna", "Bob");
        int fragments = s.card("Anna", "Erciyes Fragments, The", Zone.IN_PLAY);
        int amavi = s.ready("Anna", "Amavi", 8);
        s.ready("Bob", "Trevon Parker", 5);
        int vitals = s.card("Bob", "Target Vitals", Zone.ASH_HEAP);
        s.library("Anna", "Rego Motum");
        s.turn("Anna", Phase.MINION).run("Anna: take", "Anna: Target Vitals");
        assertEquals(Zone.STORED, s.c(vitals).zone(), log(s));
        assertTrue(s.c(fragments).locked());
        int hand = s.g.players.get(0).zone(Zone.HAND).size();
        s.run("Anna: Amavi bleeds Bob", "Bob: Trevon Parker blocks", "Anna: Target Vitals");
        assertEquals(Zone.REMOVED, s.c(vitals).zone(), log(s));
        assertEquals(hand, s.g.players.get(0).zone(Zone.HAND).size(), "not replaced");
        assertEquals(7, s.c(amavi).counters(), log(s)); // Trevon's hand strike
    }

    /** Mapatano Utando: lock to reduce a bleed against you by 1; lock and burn the Edge for 4 transfers. */
    @Test
    void mapatanoUtando() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Fakir al Sidi", 11); // +1 bleed
        s.ready("Bob", "Nestor Kaba", 4);
        int mapatano = s.card("Bob", "Mapatano Utando", Zone.IN_PLAY);
        s.turn("Anna", Phase.MINION).run("Anna: Fakir al Sidi bleeds Bob", "Bob: no block", "Bob: reduce bleed");
        assertEquals(29, s.pool("Bob"), log(s) + "\n" + asked(s));
        assertTrue(s.c(mapatano).locked());

        s = Scenario.table("Anna", "Bob");
        s.card("Anna", "Mapatano Utando", Zone.IN_PLAY);
        s.uncontrolled("Anna", "Nestor Kaba", 0);
        s.edge("Anna");
        s.turn("Anna", Phase.INFLUENCE);
        s.run("Anna: transfers");
        assertEquals(8, s.g.players.get(s.seat("Anna")).transfers, log(s)); // turn 4: 4, and 4 more
        assertEquals(-1, s.g.edge);
    }

    /** Monster: after a combat in which the opponent went to torpor, its vampire can burn 1 blood to unlock. */
    @Test
    void monsterUnlocks() {
        Scenario s = Scenario.table("Anna", "Bob");
        int fakir = s.ready("Anna", "Fakir al Sidi", 11);
        s.on("Anna", "Monster", fakir);
        int dolie = s.ready("Bob", "Dolie", 1);
        s.turn("Anna", Phase.MINION).run("Anna: Fakir al Sidi bleeds Bob", "Bob: Dolie blocks", "Anna: unlock");
        assertEquals(Zone.TORPOR, s.c(dolie).zone(), log(s));
        assertFalse(s.c(fakir).locked(), log(s) + "\n" + asked(s));
        assertEquals(9, s.c(fakir).counters(), log(s)); // Dolie's hand strike, then the 1 burned
    }

    /** Redirection [dom]: only against a younger bleeder; it locks the reacting vampire and changes the target. */
    @Test
    void redirection() {
        Scenario s = Scenario.table("Anna", "Bob", "Carl");
        s.ready("Anna", "Dolie", 3);
        int carna = s.ready("Bob", "Carna, The Princess Witch", 7);
        s.hand("Bob", "Redirection");
        s.turn("Anna", Phase.MINION).run("Anna: Dolie bleeds Bob", "Bob: no block", "Bob: Redirection [dom]", "Bob: Carl");
        assertTrue(s.c(carna).locked(), log(s));
        assertEquals(30, s.pool("Bob"), log(s));

        s = Scenario.table("Anna", "Bob", "Carl");
        s.ready("Anna", "Fakir al Sidi", 11);
        s.ready("Bob", "Carna, The Princess Witch", 7);
        s.hand("Bob", "Redirection");
        s.turn("Anna", Phase.MINION).run("Anna: Fakir al Sidi bleeds Bob", "Bob: no block");
        assertFalse(offered(s, "Bob", "Redirection [dom]"), "Fakir is older: " + asked(s));
    }

    // ---- the rulings -----------------------------------------------------------------------------------------------

    /** Fakir's ability can be used while he is locked or in torpor (ANK 20220705). */
    @Test
    void fakirFromTorpor() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Arika", 11);
        s.hand("Anna", "Kine Resources Contested");
        int fakir = s.torpor("Bob", "Fakir al Sidi", 5);
        s.turn("Anna", Phase.MINION).run("Anna: Arika plays Kine Resources Contested",
                "Anna: 1 point to Bob", "Anna: 1 point to Bob", "Anna: 1 point to Bob", "Anna: 1 point to Anna",
                "Bob: referendum fails");
        assertEquals(2, s.c(fakir).counters(), log(s));
        assertTrue(s.g.log().contains("the referendum fails, 0 to 0"), log(s));
    }

    /** Frondator's discount is the action's, whoever pays the blood (PIB 20110918): the rescued vampire may pay it. */
    @Test
    void frondatorsDiscountWhoeverPays() {
        Scenario s = Scenario.table("Anna", "Bob");
        int ayelech = s.torpor("Anna", "Ayelech", 1);
        int frondator = s.ready("Anna", "Frondator", 3);
        s.ready("Bob", "Trevon Parker", 3);
        s.turn("Anna", Phase.MINION).run("Anna: Frondator rescues Ayelech", "Bob: no block",
                "Anna: Frondator pays 0, Ayelech pays 1");
        assertEquals(Zone.READY, s.c(ayelech).zone(), log(s));
        assertEquals(0, s.c(ayelech).counters(), log(s));
        assertEquals(3, s.c(frondator).counters(), log(s));
    }

    /** Hidden Strength prevents up to X+1: X may be more than is needed (RTR 20041202). */
    @Test
    void hiddenStrengthMayPayMore() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Fakir al Sidi", 11); // strength 2
        int nestor = s.ready("Bob", "Nestor Kaba", 4);
        s.hand("Bob", "Hidden Strength");
        s.turn("Anna", Phase.MINION).run("Anna: Fakir al Sidi bleeds Bob", "Bob: Nestor Kaba blocks",
                "Bob: play Hidden Strength [for] with Nestor Kaba (X = 3)");
        assertEquals(1, s.c(nestor).counters(), log(s)); // 3 paid, the 2 prevented
        assertEquals(Zone.READY, s.c(nestor).zone(), log(s));
    }

    /**
     * Hidden Strength and Rego Motum can't be used with no damage to prevent (LSJ 20001114): Majesty ends combat before
     * the strikes resolve, so neither is ever offered.
     */
    @Test
    void noPreventionWithoutDamage() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Tamoszius", 4);
        s.hand("Anna", "Majesty");
        s.ready("Bob", "Nestor Kaba", 4);
        s.hand("Bob", "Hidden Strength");
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius bleeds Bob", "Bob: Nestor Kaba blocks",
                "Anna: strike with Majesty [pre]");
        assertTrue(s.g.combat == null, log(s));
        assertFalse(offered(s, "Bob", "Hidden Strength"), asked(s));

        s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Tamoszius", 4);
        s.hand("Anna", "Majesty");
        s.ready("Bob", "Carna, The Princess Witch", 7);
        s.hand("Bob", "Rego Motum");
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius bleeds Bob", "Bob: Carna, The Princess Witch blocks",
                "Anna: strike with Majesty [pre]");
        assertFalse(offered(s, "Bob", "Rego Motum"), asked(s));
    }

    /**
     * Target Vitals' damage is of the strike's type (RTR 19970630): on a hand strike it is normal damage, so Ponticulus,
     * immune to non-aggravated damage, takes none of the 3.
     */
    @Test
    void targetVitalsDamageIsTheStrikes() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Amavi", 8);
        int ponticulus = s.ready("Bob", "Ponticulus", 1);
        s.hand("Anna", "Target Vitals");
        s.turn("Anna", Phase.MINION).run("Anna: Amavi bleeds Bob", "Bob: Ponticulus blocks", "Anna: Target Vitals");
        assertTrue(s.g.log().stream().anyMatch(l -> l.contains("aim: +2 damage")), log(s) + "\n" + asked(s));
        assertEquals(Zone.READY, s.c(ponticulus).zone(), log(s));
    }

    /** Target Vitals can be played on a strike that does no damage, a combat ends, with no effect (RTR 19960221). */
    @Test
    void targetVitalsOnMajesty() {
        Scenario s = Scenario.table("Anna", "Bob");
        int tamoszius = s.ready("Anna", "Tamoszius", 4);
        s.hand("Anna", "Majesty", "Target Vitals");
        int trevon = s.ready("Bob", "Trevon Parker", 5);
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius bleeds Bob", "Bob: Trevon Parker blocks",
                "Anna: strike with Majesty [pre]", "Anna: Target Vitals");
        assertTrue(s.g.log().stream().anyMatch(l -> l.contains("Target Vitals")), log(s) + "\n" + asked(s));
        assertFalse(s.g.log().stream().anyMatch(l -> l.contains("aim: +2 damage")), log(s));
        assertEquals(5, s.c(trevon).counters(), log(s));
        assertEquals(3, s.c(tamoszius).counters(), log(s)); // Majesty's cost
    }

    /**
     * Undead Persistence [for] can't be played twice in one combat (LSJ 20030214): after the first the vampire is no
     * longer going to torpor.
     */
    @Test
    void undeadPersistenceOnce() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Fakir al Sidi", 11);
        int nestor = s.ready("Bob", "Nestor Kaba", 1);
        s.hand("Bob", "Undead Persistence", "Undead Persistence");
        s.turn("Anna", Phase.MINION).run("Anna: Fakir al Sidi bleeds Bob", "Bob: Nestor Kaba blocks",
                "Bob: Undead Persistence [for]", "Bob: press");
        assertTrue(s.g.log().stream().anyMatch(l -> l.equals("round 2")), log(s) + "\n" + asked(s));
        assertEquals(1, s.g.log().stream().filter(l -> l.contains("will not go to torpor until combat ends")).count(), log(s));
        assertEquals(1, s.g.players.get(s.seat("Bob")).zone(Zone.HAND).stream()
                .filter(c -> s.g.name(c).equals("Undead Persistence")).count(), log(s));
        assertEquals(Zone.TORPOR, s.c(nestor).zone(), log(s));
    }

    /**
     * Carrion Crows' damage is inflicted even against a dodge; a "strike: combat ends" ends combat before it (RTR
     * 19941109).
     */
    @Test
    void carrionCrows() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Amavi", 8);
        s.hand("Anna", "Carrion Crows");
        int kamile = s.ready("Bob", "Kamile Paukstys", 5);
        s.hand("Bob", "Form of Mist");
        s.turn("Anna", Phase.MINION).run("Anna: Amavi bleeds Bob", "Bob: Kamile Paukstys blocks",
                "Anna: Carrion Crows [ani]", "Bob: Form of Mist [pro]");
        assertTrue(s.g.log().stream().anyMatch(l -> l.contains("Kamile Paukstys takes 1 damage at strike resolution")),
                log(s) + "\n" + asked(s));
        assertEquals(4, s.c(kamile).counters(), log(s)); // the crows' 1, mended; Amavi's hand strike dodged

        s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Amavi", 8);
        s.hand("Anna", "Carrion Crows");
        int tamoszius = s.ready("Bob", "Tamoszius", 4);
        s.hand("Bob", "Majesty");
        s.turn("Anna", Phase.MINION).run("Anna: Amavi bleeds Bob", "Bob: Tamoszius blocks",
                "Anna: Carrion Crows [ani]", "Bob: strike with Majesty [pre]");
        assertFalse(s.g.log().stream().anyMatch(l -> l.contains("damage at strike resolution")), log(s));
        assertEquals(3, s.c(tamoszius).counters(), log(s)); // Majesty's cost
    }

    /** Telepathic Tracking [AUS] can be played when the round ended early, a strike ending combat (RTR 20030519). */
    @Test
    void telepathicTrackingAfterMajesty() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Carna, The Princess Witch", 7);
        s.hand("Anna", "Telepathic Tracking");
        s.ready("Bob", "Tamoszius", 4);
        s.hand("Bob", "Majesty");
        s.turn("Anna", Phase.MINION).run("Anna: Carna, The Princess Witch bleeds Bob", "Bob: Tamoszius blocks",
                "Bob: strike with Majesty [pre]", "Anna: play Telepathic Tracking [AUS] with Carna, The Princess Witch");
        assertTrue(s.g.log().stream().anyMatch(l -> l.contains("round 2 instead of the end of combat")), log(s) + "\n" + asked(s));
    }

    /**
     * Telepathic Tracking [AUS] after Form of Mist [PRO]: combat goes on, and the effect waiting for its end (continuing
     * the action as if unblocked) is lost (RTR 20020501).
     */
    @Test
    void telepathicTrackingLosesFormOfMist() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Indira", 3);
        s.hand("Anna", "Form of Mist");
        s.ready("Bob", "Carna, The Princess Witch", 7);
        s.hand("Bob", "Telepathic Tracking");
        s.turn("Anna", Phase.MINION).run("Anna: Indira bleeds Bob", "Bob: Carna, The Princess Witch blocks",
                "Anna: Form of Mist [PRO]", "Bob: play Telepathic Tracking [AUS] with Carna, The Princess Witch");
        assertTrue(s.g.log().stream().anyMatch(l -> l.contains("round 2 instead of the end of combat")), log(s) + "\n" + asked(s));
        assertTrue(s.g.log().stream().anyMatch(l -> l.contains("the effects waiting for the end of combat are lost")), log(s));
        assertTrue(s.asked("Anna", "effect.may").isEmpty(), asked(s));
        assertEquals(30, s.pool("Bob"), log(s));
    }

    /**
     * The Erciyes Fragments: everyone sees the card taken (ANK 20200523); a political action played from it and
     * cancelled by Delaying Tactics goes to its owner's hand (LSJ 20050322).
     */
    @Test
    void erciyesPoliticalActionBackToItsOwner() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.card("Anna", "Erciyes Fragments, The", Zone.IN_PLAY);
        s.ready("Anna", "Ayelech", 4);
        s.ready("Bob", "Lauren", 4);
        int kine = s.card("Bob", "Kine Resources Contested", Zone.ASH_HEAP);
        s.hand("Bob", "Delaying Tactics");
        s.turn("Anna", Phase.MINION).run("Anna: take", "Anna: Kine Resources Contested");
        assertEquals(Zone.STORED, s.c(kine).zone(), log(s));
        assertEquals("Kine Resources Contested", s.g.view(s.seat("Bob")).cardName(kine), "public");
        s.run("Anna: Ayelech plays Kine Resources Contested", "Anna: 1 point to Bob", "Anna: 1 point to Bob",
                "Anna: 1 point to Bob", "Anna: 1 point to Anna", "Anna: Ayelech: 2 votes for", "Bob: play Delaying Tactics");
        assertEquals(Zone.HAND, s.c(kine).zone(), log(s) + "\n" + asked(s));
        assertEquals(s.seat("Bob"), s.g.areaSeat(s.c(kine)), log(s));
    }

    /**
     * The card on the Erciyes Fragments can't be discarded for a vote (LSJ 20050118), and it can be cancelled as it is
     * played (LSJ 20060106).
     */
    @Test
    void erciyesCardIsNotInHand() {
        Scenario s = Scenario.table("Anna", "Bob");
        int fragments = s.card("Anna", "Erciyes Fragments, The", Zone.IN_PLAY);
        s.ready("Anna", "Ayelech", 4);
        s.ready("Bob", "Lauren", 4);
        s.hand("Bob", "Kine Resources Contested");
        int kine = s.card("Bob", "Kine Resources Contested", Zone.ASH_HEAP);
        s.g.store(kine, fragments);
        s.turn("Bob", Phase.MINION).run("Bob: Lauren plays Kine Resources Contested", "Anna: no block",
                "Bob: 1 point to Anna", "Bob: 1 point to Anna", "Bob: 1 point to Anna", "Bob: 1 point to Bob");
        assertFalse(offered(s, "Anna", "discard Kine Resources Contested"), asked(s));

        s = Scenario.table("Anna", "Bob");
        fragments = s.card("Anna", "Erciyes Fragments, The", Zone.IN_PLAY);
        s.ready("Anna", "Amavi", 8);
        int trevon = s.ready("Bob", "Trevon Parker", 5);
        int vitals = s.card("Bob", "Target Vitals", Zone.ASH_HEAP);
        s.g.store(vitals, fragments);
        s.hand("Bob", "Rego Motum", "Hidden Strength");
        s.turn("Anna", Phase.MINION).run("Anna: Amavi bleeds Bob", "Bob: Trevon Parker blocks",
                "Anna: Target Vitals", "Bob: to cancel Target Vitals");
        assertTrue(s.g.log().stream().anyMatch(l -> l.contains("Target Vitals is cancelled")), log(s) + "\n" + asked(s));
        assertEquals(Zone.REMOVED, s.c(vitals).zone(), log(s));
        assertEquals(4, s.c(trevon).counters(), log(s));
    }

    /**
     * The Erciyes Fragments can't be used as a card is played, to take a card that would cancel it (RTR 20040501):
     * its ability is never offered in the "as played" window.
     */
    @Test
    void erciyesNotAsACardIsPlayed() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.card("Anna", "Erciyes Fragments, The", Zone.IN_PLAY);
        s.ready("Anna", "Amavi", 8);
        s.ready("Bob", "Trevon Parker", 5);
        s.hand("Bob", "Target Vitals");
        s.card("Bob", "Rego Motum", Zone.ASH_HEAP);
        s.turn("Anna", Phase.MINION).run("Anna: Amavi bleeds Bob", "Bob: Trevon Parker blocks", "Bob: Target Vitals");
        assertTrue(s.g.log().stream().anyMatch(l -> l.contains("aim: +2 damage")), log(s) + "\n" + asked(s));
        assertTrue(s.asked("Anna", "card.as_played").isEmpty(), asked(s));
    }
    // ---- earlier rulings that waited for these cards ---------------------------------------------------------------

    /** Concealed Weapon can't pick a weapon on The Erciyes Fragments, playable "as if in hand" (LSJ 20050913). */
    @Test
    void concealedWeaponNotFromErciyes() {
        Scenario s = Scenario.table("Anna", "Bob");
        int fragments = s.card("Anna", "Erciyes Fragments, The", Zone.IN_PLAY);
        s.ready("Anna", "Amavi", 8);
        s.ready("Bob", "Trevon Parker", 5);
        int magnum = s.card("Bob", ".44 Magnum", Zone.ASH_HEAP);
        s.g.store(magnum, fragments);
        s.hand("Anna", "Concealed Weapon");
        s.turn("Anna", Phase.MINION).run("Anna: Amavi bleeds Bob", "Bob: Trevon Parker blocks");
        assertFalse(offered(s, "Anna", "Concealed Weapon"), asked(s));
    }

    /** Nephandus's reduction doesn't apply to environmental damage: Carrion Crows (PIB 20111017). */
    @Test
    void nephandusAgainstCarrionCrows() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Amavi", 8);
        s.hand("Anna", "Carrion Crows");
        int nephandus = s.ready("Bob", "Nephandus", 2);
        s.turn("Anna", Phase.MINION).run("Anna: Amavi bleeds Bob", "Bob: Nephandus blocks", "Anna: Carrion Crows [ani]");
        assertEquals(1, s.c(nephandus).counters(), log(s) + "\n" + asked(s)); // the hand strike reduced to 0, the crows' 1 not
    }

    /** Disarm doesn't count environmental damage (LSJ 20010812): Carrion Crows' point doesn't make Mark's 2 more than 2. */
    @Test
    void disarmIgnoresCarrionCrows() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Mark Decker", 6); // strength 2
        s.hand("Anna", "Carrion Crows", "Disarm");
        s.ready("Bob", "Fakir al Sidi", 11); // strength 2
        s.turn("Anna", Phase.MINION).run("Anna: Mark Decker bleeds Bob", "Bob: Fakir al Sidi blocks",
                "Anna: Carrion Crows [ani]");
        assertTrue(s.g.log().stream().anyMatch(l -> l.contains("damage at strike resolution")), log(s));
        assertFalse(offered(s, "Anna", "Disarm"), asked(s));
    }

    /** Earth Meld [PRO]: the vampire still unlocks when Telepathic Tracking continues the combat (RTR 20020501). */
    @Test
    void earthMeldUnlocksThoughCombatGoesOn() {
        Scenario s = Scenario.table("Anna", "Bob");
        int indira = s.ready("Anna", "Indira", 3);
        s.hand("Anna", "Earth Meld");
        s.ready("Bob", "Carna, The Princess Witch", 7);
        s.hand("Bob", "Telepathic Tracking");
        s.turn("Anna", Phase.MINION).run("Anna: Indira bleeds Bob", "Bob: Carna, The Princess Witch blocks",
                "Anna: Earth Meld [PRO]", "Bob: play Telepathic Tracking [AUS] with Carna, The Princess Witch");
        assertTrue(s.g.log().stream().anyMatch(l -> l.contains("round 2 instead of the end of combat")), log(s) + "\n" + asked(s));
        assertFalse(s.c(indira).locked() && s.c(indira).zone() == Zone.READY
                && s.g.log().stream().noneMatch(l -> l.contains("Indira unlocks")), log(s));
    }

    /**
     * Decapitate [POT] after Undead Persistence: the vampire is no longer going to torpor, so Decapitate can't be played
     * (RTR 20010711).
     */
    @Test
    void undeadPersistenceStopsDecapitate() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Mateusz Gryzbowsky", 8);
        s.hand("Anna", "Decapitate");
        int nestor = s.ready("Bob", "Nestor Kaba", 1);
        s.hand("Bob", "Undead Persistence");
        s.turn("Anna", Phase.MINION).run("Anna: Mateusz Gryzbowsky bleeds Bob", "Bob: Nestor Kaba blocks",
                "Anna: pass", "Bob: Undead Persistence [for]");
        assertTrue(s.g.log().stream().anyMatch(l -> l.contains("Nestor Kaba will not go to torpor until combat ends")),
                log(s) + "\n" + asked(s));
        java.util.List<Question> torpor = s.asked("Anna", "combat.torpor_replacement");
        // Anna passed first; after the Undead Persistence she is not asked again
        assertEquals(1, torpor.size(), asked(s));
        assertTrue(s.c(nestor).zone() != Zone.ASH_HEAP, log(s));
    }
}
