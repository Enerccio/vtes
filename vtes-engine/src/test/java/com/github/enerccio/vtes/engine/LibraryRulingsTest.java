package com.github.enerccio.vtes.engine;

import org.junit.jupiter.api.Test;

import java.util.List;

import static com.github.enerccio.vtes.engine.AnarchsRulingsTest.offered;
import static com.github.enerccio.vtes.engine.DeckRulingsTest.log;
import static com.github.enerccio.vtes.engine.FinalNightsRulingsTest.asked;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.fail;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The rulings of the ported sets' cards that waited only for a scenario, written after the sets were ported
 * (2026-12-07), one scenario each.
 */
class LibraryRulingsTest {

    /**
     * A strike's bonus damage is of the strike's own type (TOM 19960225): with an aggravated hand strike, the bonus is
     * aggravated too, so Ablative Skin [for] (non-aggravated damage only) has nothing to prevent. The blood left can't
     * tell: 2 aggravated wound and burn 1, as 1 normal mended and 1 aggravated would (Rulebook p. 31).
     */
    static Scenario aggravatedBonus(String attacker, String card, String... steps) {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", attacker, 8);
        int apache = s.ready("Bob", "Apache Jones", 5);
        int skin = s.on("Bob", "Ablative Skin", apache);
        s.c(skin).counters = 3;
        s.hand("Anna", card);
        String[] all = new String[steps.length + 2];
        all[0] = "Anna: " + attacker + " bleeds Bob";
        all[1] = "Bob: Apache Jones blocks";
        System.arraycopy(steps, 0, all, 2, steps.length);
        s.turn("Anna", Phase.MINION).run(all);
        assertTrue(log(s).contains(card), log(s) + asked(s));
        assertEquals(Zone.TORPOR, s.c(apache).zone(), log(s));
        assertFalse(offered(s, "Bob", "Ablative Skin"), "nothing normal to prevent: " + asked(s) + log(s));
        assertEquals(3, s.c(skin).counters, log(s));
        return s;
    }

    /** The control: a normal hand strike's damage is offered to Ablative Skin [for]. */
    @Test
    void ablativeSkinPreventsANormalHandStrike() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Badger", 6);
        int apache = s.ready("Bob", "Apache Jones", 5);
        int skin = s.on("Bob", "Ablative Skin", apache);
        s.c(skin).counters = 3;
        s.hand("Anna", "Scorpion Sting");
        s.turn("Anna", Phase.MINION).run("Anna: Badger bleeds Bob", "Bob: Apache Jones blocks",
                "Anna: strike with Scorpion Sting [ani]", "Bob: use Ablative Skin \"prevent\"", "Bob: use Ablative Skin \"prevent\"");
        assertEquals(1, s.c(skin).counters, log(s) + asked(s));
        assertEquals(5, s.c(apache).counters, log(s));
    }

    /** Scorpion Sting [ani]: its +1 is aggravated with Samantha's hand strike (TOM 19960225). */
    @Test
    void scorpionStingBonusIsAggravated() {
        aggravatedBonus("Samantha", "Scorpion Sting", "Anna: strike with Scorpion Sting [ani]");
    }

    /** Blissful Agony [ani]: its +1 is aggravated with Samantha's hand strike (TOM 19960225). */
    @Test
    void blissfulAgonyBonusIsAggravated() {
        aggravatedBonus("Samantha", "Blissful Agony", "Anna: strike with Blissful Agony [ani]");
    }

    /** Dagon's Call [QUI]: its +1 is aggravated with Thetmes's hand strike (TOM 19960225). */
    @Test
    void dagonsCallBonusIsAggravated() {
        aggravatedBonus("Thetmes, Caliph of Alamut", "Dagon's Call", "Anna: strike with Dagon's Call [QUI]");
    }

    /** Increased Strength: its +1 is of the strike's type, aggravated with Basilia's Potence hand strike (RTR 19970630). */
    @Test
    void increasedStrengthBonusIsAggravated() {
        Scenario s = aggravatedBonus("Basilia", "Increased Strength", "Anna: play Increased Strength [pot] with Basilia");
        assertTrue(log(s).contains("Increased Strength"), log(s));
    }

    /** Bone Spur may be played after both strikes are chosen, before they resolve (RTR 19960112). */
    @Test
    void boneSpurAfterStrikesAreChosen() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Badger", 6);
        int kathy = s.ready("Bob", "Kathy Glens", 5);
        s.hand("Anna", "Bone Spur");
        s.turn("Anna", Phase.MINION).run("Anna: Badger bleeds Bob", "Bob: Kathy Glens blocks",
                "Anna: play Bone Spur [pro] with Badger");
        assertTrue(log(s).contains("Bone Spur"), log(s) + asked(s));
        assertEquals(Zone.TORPOR, s.c(kathy).zone(), "the hand strike aggravated: " + log(s));
    }

    /** Bonecraft: dodged, the card is not put on the opposing minion (LSJ 19990106-2). */
    @Test
    void bonecraftDodged() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Matteus, Flesh Sculptor", 6);
        int kathy = s.ready("Bob", "Kathy Glens", 5);
        s.hand("Anna", "Bonecraft");
        s.hand("Bob", "Side Strike");
        s.turn("Anna", Phase.MINION).run("Anna: Matteus, Flesh Sculptor bleeds Bob", "Bob: Kathy Glens blocks",
                "Anna: strike with Bonecraft [vic]", "Bob: strike with Side Strike [cel]");
        assertTrue(log(s).contains("dodges"), log(s) + asked(s));
        assertEquals(Zone.ASH_HEAP, s.c(ArikaTurboTest.find(s, "Bonecraft")).zone(), log(s));
        assertEquals(5, s.c(kathy).counters, log(s));
    }

    /** Bonecraft: its damage prevented, the card still goes on the opposing minion (LSJ 19990106-2). */
    @Test
    void bonecraftPrevented() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Matteus, Flesh Sculptor", 6);
        int ariel = s.ready("Bob", "Ariel", 6);
        s.hand("Anna", "Bonecraft");
        s.hand("Bob", "Skin of Rock");
        s.turn("Anna", Phase.MINION).run("Anna: Matteus, Flesh Sculptor bleeds Bob", "Bob: Ariel blocks",
                "Anna: strike with Bonecraft [vic]", "Bob: play Skin of Rock [for]");
        assertTrue(log(s).contains("Skin of Rock"), log(s) + asked(s));
        assertEquals(ariel, s.c(ArikaTurboTest.find(s, "Bonecraft")).host(), log(s));
    }

    /** Scorpion Sting [ANI]: the opponent may still dodge, the dodge just has no effect (LSJ 20030902-2). */
    @Test
    void scorpionStingThroughADodge() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Basilia", 6);
        int kathy = s.ready("Bob", "Kathy Glens", 5);
        s.hand("Anna", "Scorpion Sting");
        s.hand("Bob", "Side Strike");
        s.turn("Anna", Phase.MINION).run("Anna: Basilia bleeds Bob", "Bob: Kathy Glens blocks",
                "Anna: strike with Scorpion Sting [ANI]", "Bob: strike with Side Strike [cel]");
        assertTrue(log(s).contains("Side Strike"), log(s) + asked(s));
        assertEquals(Zone.TORPOR, s.c(kathy).zone(), "the dodge has no effect: " + log(s));
    }

    /** Backstab may be played after both strikes are chosen (LSJ 20000215). */
    @Test
    void backstabAfterStrikesAreChosen() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Guido Lucciano", 5);
        s.ready("Bob", "Kathy Glens", 5);
        s.hand("Bob", "Backstab");
        s.turn("Anna", Phase.MINION).run("Anna: Guido Lucciano bleeds Bob", "Bob: Kathy Glens blocks",
                "Bob: play Backstab [cel] with Kathy Glens");
        assertTrue(log(s).contains("Backstab"), log(s) + asked(s));
    }

    /** Escaped Mental Patient chooses, as he declares his strike, between a hand strike and his own (ANK 20190717-2). */
    @Test
    void escapedMentalPatientChoosesHisStrike() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Guido Lucciano", 5);
        s.ready("Bob", "Escaped Mental Patient", 1);
        s.turn("Anna", Phase.MINION).run("Anna: Guido Lucciano bleeds Bob", "Bob: Escaped Mental Patient blocks");
        assertTrue(offered(s, "Bob", "hand strike") && offered(s, "Bob", "Escaped Mental Patient"), asked(s) + log(s));
    }

    /** Escaped Mental Patient is not burned when his strike doesn't resolve: Majesty ends combat first (LSJ 20001127-2). */
    @Test
    void escapedMentalPatientNotBurnedWithoutHisStrike() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Kathy Glens", 5);
        int patient = s.ready("Bob", "Escaped Mental Patient", 1);
        s.hand("Anna", "Majesty");
        s.turn("Anna", Phase.MINION).run("Anna: Kathy Glens bleeds Bob", "Bob: Escaped Mental Patient blocks",
                "Anna: strike with Majesty [PRE]", "Bob: Escaped Mental Patient: hand strike");
        assertTrue(log(s).contains("Majesty"), log(s) + asked(s));
        assertEquals(Zone.READY, s.c(patient).zone(), log(s));
    }

    /** Writ of Acceptance on a Sabbat bishop: Camarilla, he keeps the title but not its vote (LSJ 20060904). */
    @Test
    void writTakesTheBishopsVote() {
        Scenario s = Scenario.table("Anna", "Bob");
        int andrew = s.ready("Anna", "Andrew Emory", 5);
        assertEquals(1, s.g.votes(andrew));
        s.hand("Anna", "Writ of Acceptance");
        s.turn("Anna", Phase.MINION).run("Anna: Andrew Emory equips with Writ of Acceptance");
        assertEquals("Camarilla", s.g.sect(andrew), log(s));
        assertEquals(0, s.g.votes(andrew), log(s));
    }

    /** Writ of Acceptance overrides a later change of the underlying sect: Go Anarch leaves him Camarilla (LSJ 20100811). */
    @Test
    void writOverridesALaterSectChange() {
        Scenario s = Scenario.table("Anna", "Bob");
        int v = s.ready("Anna", "Guido Lucciano", 5);
        s.hand("Anna", "Writ of Acceptance", "Go Anarch");
        s.turn("Anna", Phase.MINION).run("Anna: Guido Lucciano equips with Writ of Acceptance");
        assertEquals("Camarilla", s.g.sect(v), log(s));
        s.c(v).locked = false;
        s.turn("Anna", Phase.MINION).run("Anna: Guido Lucciano plays Go Anarch");
        assertTrue(log(s).contains("Go Anarch"), log(s) + asked(s));
        assertEquals("Camarilla", s.g.sect(v), log(s));
    }

    /** Reform Body can't be played when the blood hunt burns the vampire (LSJ 20010814-4). */
    @Test
    void reformBodyNotOnTheBloodHunt() {
        Scenario s = Scenario.table("Anna", "Bob");
        int ana = s.ready("Anna", "Ana Rita Montaña", 4);
        s.torpor("Bob", "Kathy Glens", 2);
        s.hand("Anna", "Reform Body");
        s.hand("Bob", "Kine Resources Contested");
        s.turn("Anna", Phase.MINION).run("Anna: Ana Rita Montaña diablerises Kathy Glens",
                "Bob: discard Kine Resources Contested: 1 vote for");
        assertEquals(Zone.ASH_HEAP, s.c(ana).zone(), log(s));
        assertFalse(offered(s, "Anna", "Reform Body"), log(s));
    }

    /** Gangrel Conspiracy only once a blood hunt has passed (LSJ 20081203-2). */
    @Test
    void gangrelConspiracyOnlyOnAPassedBloodHunt() {
        Scenario s = Scenario.table("Anna", "Bob");
        int blaise = s.ready("Anna", "Blaise", 4);
        s.torpor("Bob", "Kathy Glens", 2);
        s.hand("Anna", "Gangrel Conspiracy");
        s.turn("Anna", Phase.MINION).run("Anna: Blaise diablerises Kathy Glens");
        assertTrue(log(s).contains("blood hunt"), log(s));
        assertEquals(Zone.READY, s.c(blaise).zone(), log(s));
        assertFalse(offered(s, "Anna", "Gangrel Conspiracy"), log(s));

        Scenario t = Scenario.table("Anna", "Bob");
        blaise = t.ready("Anna", "Blaise", 4);
        t.torpor("Bob", "Kathy Glens", 2);
        t.hand("Anna", "Gangrel Conspiracy");
        t.hand("Bob", "Kine Resources Contested");
        t.turn("Anna", Phase.MINION).run("Anna: Blaise diablerises Kathy Glens",
                "Bob: discard Kine Resources Contested: 1 vote for", "Anna: play Gangrel Conspiracy");
        assertEquals(Zone.READY, t.c(blaise).zone(), log(t) + asked(t));
    }

    /** Oubliette [OBT] dodged: combat ends, but no blood is burned (LSJ 19980526). */
    @Test
    void oublietteDodged() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Lord Vauxhall", 7);
        int kathy = s.ready("Bob", "Kathy Glens", 5);
        s.hand("Anna", "Oubliette");
        s.hand("Bob", "Side Strike");
        s.turn("Anna", Phase.MINION).run("Anna: Lord Vauxhall bleeds Bob", "Bob: Kathy Glens blocks",
                "Anna: strike with Oubliette [OBT]", "Bob: strike with Side Strike [cel]");
        assertTrue(log(s).contains("Side Strike") && log(s).contains("combat ends"), log(s) + asked(s));
        assertEquals(5, s.c(kathy).counters, log(s));
    }

    /** Oubliette [OBT]: if the combat goes on (Telepathic Tracking), no blood is burned (RTR 20020501). */
    @Test
    void oublietteWhenCombatContinues() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Carna, The Princess Witch", 7);
        s.ready("Bob", "Lord Vauxhall", 7);
        s.hand("Anna", "Telepathic Tracking");
        s.hand("Bob", "Oubliette");
        s.turn("Anna", Phase.MINION).run("Anna: Carna, The Princess Witch bleeds Bob", "Bob: Lord Vauxhall blocks",
                "Bob: strike with Oubliette [OBT]", "Anna: play Telepathic Tracking [AUS] with Carna, The Princess Witch");
        assertTrue(log(s).contains("instead of the end of combat"), log(s) + asked(s));
        assertFalse(log(s).contains("burns 1 blood (Oubliette"), log(s));
    }

    /** Storage Annex can't be played as the only card in hand: there is nothing to put on it (LSJ 20100527). */
    @Test
    void storageAnnexNotAlone() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Guido Lucciano", 5);
        s.hand("Anna", "Storage Annex");
        s.turn("Anna", Phase.MASTER).run();
        assertFalse(FinalNightsRulingsTest.pending(s, "Storage Annex"), FinalNightsRulingsTest.pendingLabels(s));

        Scenario t = Scenario.table("Anna", "Bob");
        t.ready("Anna", "Guido Lucciano", 5);
        t.hand("Anna", "Storage Annex", "Bum's Rush");
        t.turn("Anna", Phase.MASTER).run();
        assertTrue(FinalNightsRulingsTest.pending(t, "Storage Annex"), FinalNightsRulingsTest.pendingLabels(t));
    }

    /**
     * Political Struggle: the acting vampire gets the votes however the attached vampire is burned (LSJ 19990119); by
     * diablerie, before the blood hunt (LSJ 20050707), so Guido's 2 new votes save him. The votes are those the vampire
     * had while ready.
     */
    @Test
    void politicalStruggleOnADiablerie() {
        Scenario s = Scenario.table("Anna", "Bob");
        int guido = s.ready("Anna", "Guido Lucciano", 5);
        s.ready("Anna", "Lord Vauxhall", 3);
        int ayelech = s.ready("Bob", "Ayelech", 5);
        s.hand("Anna", "Political Struggle");
        s.hand("Bob", "Kine Resources Contested");
        s.turn("Anna", Phase.MINION).run("Anna: Guido Lucciano plays Political Struggle", "Anna: Ayelech");
        int ps = ArikaTurboTest.find(s, "Political Struggle");
        assertEquals(ayelech, s.c(ps).host(), log(s) + asked(s));
        assertEquals(0, s.g.votes(guido), log(s));
        s.g.move(ayelech, Zone.TORPOR, s.seat("Bob"));
        s.c(ayelech).counters = 1;
        assertEquals(ayelech, s.c(ps).host(), "not yet burned: " + log(s));
        s.turn("Anna", Phase.MINION).run("Anna: Lord Vauxhall diablerises Ayelech",
                "Bob: discard Kine Resources Contested: 1 vote for", "Anna: Guido Lucciano: 2 votes against");
        assertEquals(Zone.ASH_HEAP, s.c(ayelech).zone(), log(s));
        assertEquals(2, s.g.votes(guido), log(s));
        assertTrue(log(s).contains("blood hunt"), log(s));
        assertEquals(Zone.READY, s.g.card(ArikaTurboTest.find(s, "Lord Vauxhall")).zone(), log(s) + asked(s));
    }

    /** Fleshcraft: dodged, the card is not put on the opposing minion (LSJ 19990106-2). */
    @Test
    void fleshcraftDodged() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Matteus, Flesh Sculptor", 6);
        s.ready("Bob", "Kathy Glens", 5);
        s.hand("Anna", "Fleshcraft");
        s.hand("Bob", "Side Strike");
        s.turn("Anna", Phase.MINION).run("Anna: Matteus, Flesh Sculptor bleeds Bob", "Bob: Kathy Glens blocks",
                "Anna: strike with Fleshcraft [vic]", "Bob: strike with Side Strike [cel]");
        assertTrue(log(s).contains("Side Strike"), log(s) + asked(s));
        assertEquals(Zone.ASH_HEAP, s.c(ArikaTurboTest.find(s, "Fleshcraft")).zone(), log(s));
    }

    /** Fleshcraft: its damage prevented, the card still goes on the opposing minion (LSJ 19990106-2). */
    @Test
    void fleshcraftPrevented() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Matteus, Flesh Sculptor", 6);
        int ariel = s.ready("Bob", "Ariel", 6);
        s.hand("Anna", "Fleshcraft");
        s.hand("Bob", "Skin of Rock");
        s.turn("Anna", Phase.MINION).run("Anna: Matteus, Flesh Sculptor bleeds Bob", "Bob: Ariel blocks",
                "Anna: strike with Fleshcraft [vic]", "Bob: play Skin of Rock [for]");
        assertTrue(log(s).contains("Skin of Rock"), log(s) + asked(s));
        assertEquals(ariel, s.c(ArikaTurboTest.find(s, "Fleshcraft")).host(), log(s));
    }

    /** Fleshcraft's -1 stealth applies to the action to burn it too, so it is at 0 stealth and blocked (LSJ 19970224). */
    @Test
    void fleshcraftBurnActionAtZeroStealth() {
        Scenario s = Scenario.table("Anna", "Bob");
        int kathy = s.ready("Anna", "Kathy Glens", 5);
        s.on("Bob", "Fleshcraft", kathy);
        s.ready("Bob", "Ariel", 6);
        s.turn("Anna", Phase.MINION).run("Anna: Kathy Glens others Fleshcraft", "Bob: Ariel blocks");
        assertTrue(log(s).contains("is blocked by Ariel"), log(s) + asked(s));
    }

    /** Pulled Fangs can be played when the round ends early, the opposing vampire sent to torpor (RTR 20030519). */
    @Test
    void pulledFangsWhenTheRoundEndsEarly() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Badger", 6);
        int kathy = s.ready("Bob", "Kathy Glens", 0);
        s.hand("Anna", "Compress", "Pulled Fangs");
        s.turn("Anna", Phase.MINION).run("Anna: Badger bleeds Bob", "Bob: Kathy Glens blocks",
                "Anna: strike with Compress [pot]", "Anna: play Pulled Fangs with Badger", "Anna: Kathy Glens");
        assertEquals(Zone.TORPOR, s.c(kathy).zone(), log(s));
        assertEquals(kathy, s.c(ArikaTurboTest.find(s, "Pulled Fangs")).host(), log(s) + asked(s));
    }

    /** Pulled Fangs: two +1 stealth actions remove it, by whomever: one by each Methuselah's vampire (ANK 20170202-2). */
    @Test
    void pulledFangsTwoActionsByAnyone() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Guido Lucciano", 5);
        int kathy = s.ready("Bob", "Kathy Glens", 5);
        int fangs = s.on("Anna", "Pulled Fangs", kathy);
        s.turn("Anna", Phase.MINION).run("Anna: Guido Lucciano others Pulled Fangs");
        assertEquals(kathy, s.c(fangs).host(), log(s) + asked(s));
        s.turn("Bob", Phase.MINION).run("Bob: Kathy Glens others Pulled Fangs");
        assertEquals(Zone.ASH_HEAP, s.c(fangs).zone(), log(s) + asked(s));
    }

    /** Masochism [FOR]: its extra counter comes at the end of a round that ended early (RTR 20030519). */
    @Test
    void masochismWhenTheRoundEndsEarly() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Badger", 6);
        int ariel = s.ready("Bob", "Ariel", 0);
        int m = s.on("Bob", "Masochism", ariel);
        s.c(m).kinds.put("superior", 1);
        s.hand("Anna", "Compress");
        s.turn("Anna", Phase.MINION).run("Anna: Badger bleeds Bob", "Bob: Ariel blocks", "Anna: strike with Compress [pot]");
        assertEquals(Zone.TORPOR, s.c(ariel).zone(), log(s));
        assertEquals(3 + 1, s.c(m).kinds.getOrDefault("rush", 0), log(s) + s.c(m).kinds);
    }

    /** Infection [THN] can be played when the round ends early, the opposing vampire sent to torpor (RTR 20030519). */
    @Test
    void infectionWhenTheRoundEndsEarly() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Mister Schwartz", 6);
        int kathy = s.ready("Bob", "Kathy Glens", 0);
        s.hand("Anna", "Infection");
        s.turn("Anna", Phase.MINION).run("Anna: Mister Schwartz bleeds Bob", "Bob: Kathy Glens blocks",
                "Anna: play Infection [THN] with Mister Schwartz");
        assertEquals(Zone.TORPOR, s.c(kathy).zone(), log(s));
        assertEquals(kathy, s.c(ArikaTurboTest.find(s, "Infection")).host(), log(s) + asked(s));
    }

    /** Hell-for-Leather [cel] after a limited additional strike: it isn't limited (LSJ 20001206). */
    @Test
    void hellForLeatherAfterLightningReflexes() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Leumeah", 4);
        int tamoszius = s.ready("Bob", "Tamoszius", 4);
        s.hand("Anna", "Lightning Reflexes", "Hell-for-Leather");
        s.turn("Anna", Phase.MINION).run("Anna: Leumeah bleeds Bob", "Bob: Tamoszius blocks",
                "Anna: play Lightning Reflexes [cel]", "Anna: play Hell-for-Leather [cel]");
        assertEquals(1, s.c(tamoszius).counters(), "three hand strikes: " + log(s) + asked(s));
    }

    /** Quickness [CEL] before a limited additional strike: it isn't limited, so Lightning Reflexes still follows (LSJ 20001206). */
    @Test
    void quicknessBeforeLightningReflexes() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Mark Decker", 6);
        int tamoszius = s.ready("Bob", "Tamoszius", 6);
        s.hand("Anna", "Quickness", "Lightning Reflexes");
        s.turn("Anna", Phase.MINION).run("Anna: Mark Decker bleeds Bob", "Bob: Tamoszius blocks",
                "Anna: play Quickness [CEL]", "Anna: play Lightning Reflexes [cel]");
        assertTrue(log(s).contains("Lightning Reflexes"), log(s) + asked(s));
        assertEquals(6 - 2 * 3, s.c(tamoszius).counters(), "three strikes of 2: " + log(s));
    }

    /** Telepathic Counter may be played after the block attempts, before the bleed succeeds (TOM 19960303). */
    @Test
    void telepathicCounterAfterBlocksDeclined() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Kathy Glens", 5);
        s.ready("Bob", "Ariel", 6);
        s.hand("Bob", "Telepathic Counter");
        s.turn("Anna", Phase.MINION).run("Anna: Kathy Glens bleeds Bob", "Bob: no block",
                "Bob: play Telepathic Counter [AUS] with Ariel");
        assertTrue(log(s).contains("Telepathic Counter"), log(s) + asked(s));
        assertEquals(30, s.pool("Bob"), log(s));
    }

    /** Sins of the Cauchemar [AUS]: with no block attempt, and by two reacting vampires on the same action (LSJ 19990611). */
    @Test
    void sinsOfTheCauchemarTwiceWithoutABlock() {
        Scenario s = Scenario.table("Anna", "Bob");
        int kathy = s.ready("Anna", "Kathy Glens", 5);
        s.ready("Bob", "Ariel", 6);
        s.ready("Bob", "Ayelech", 6);
        s.hand("Bob", "Sins of the Cauchemar", "Sins of the Cauchemar");
        s.turn("Anna", Phase.MINION).run("Anna: Kathy Glens bleeds Bob", "Bob: no block",
                "Bob: play Sins of the Cauchemar [AUS] with Ariel", "Bob: play Sins of the Cauchemar [AUS] with Ayelech");
        assertEquals(2, s.c(kathy).attached.size(), log(s) + asked(s));
    }

    /** Templar: each copy gives its own action, so a vampire that unlocks may take it again with the other (RTR 20030519). */
    @Test
    void templarEachCopyItsOwnAction() {
        Scenario s = Scenario.table("Anna", "Bob");
        int andrew = s.ready("Anna", "Andrew Emory", 5);
        s.on("Anna", "Templar", andrew);
        s.ready("Anna", "Guido Lucciano", 5); // keeps the minion phase open
        s.ready("Bob", "Kathy Glens", 5);
        s.turn("Anna", Phase.MINION).run("Anna: Andrew Emory others Templar", "Anna: Kathy Glens");
        assertTrue(log(s).contains("combat: Andrew Emory and Kathy Glens"), String.join("\n", s.g.log) + asked(s) + FinalNightsRulingsTest.pendingLabels(s));
        s.c(andrew).locked = false;
        s.run("Anna: Guido Lucciano hunts");
        assertTrue(FinalNightsRulingsTest.pending(s, "Andrew Emory bleeds Bob"), FinalNightsRulingsTest.pendingLabels(s));
        assertFalse(FinalNightsRulingsTest.pending(s, "Andrew Emory others Templar"), "the same action: " + FinalNightsRulingsTest.pendingLabels(s));

        Scenario t = Scenario.table("Anna", "Bob");
        andrew = t.ready("Anna", "Andrew Emory", 5);
        t.on("Anna", "Templar", andrew);
        t.on("Anna", "Templar", andrew);
        t.ready("Anna", "Guido Lucciano", 5);
        t.ready("Bob", "Kathy Glens", 5);
        t.turn("Anna", Phase.MINION).run("Anna: Andrew Emory others Templar", "Anna: Kathy Glens");
        assertTrue(log(t).contains("combat: Andrew Emory and Kathy Glens"), log(t) + asked(t));
        t.c(andrew).locked = false;
        t.run("Anna: Guido Lucciano hunts");
        assertTrue(FinalNightsRulingsTest.pending(t, "Andrew Emory others Templar"), "the other copy: " + FinalNightsRulingsTest.pendingLabels(t));
    }

    /** Preternatural Evasion [CEL]: the blood is burned as it is played, even if a combat-ends strike ends combat first (ANK 20200703-2). */
    @Test
    void preternaturalEvasionBloodBurnedAsPlayed() {
        Scenario s = Scenario.table("Anna", "Bob");
        int mark = s.ready("Anna", "Mark Decker", 6);
        s.ready("Bob", "Kathy Glens", 5);
        s.hand("Anna", "Preternatural Evasion");
        s.hand("Bob", "Majesty");
        s.turn("Anna", Phase.MINION).run("Anna: Mark Decker bleeds Bob", "Bob: Kathy Glens blocks",
                "Anna: strike with Preternatural Evasion [CEL]", "Bob: strike with Majesty [PRE]");
        assertTrue(log(s).contains("Majesty"), log(s) + asked(s));
        assertEquals(5, s.c(mark).counters(), log(s));
        java.util.List<String> lines = s.g.log;
        int burned = lines.indexOf(lines.stream().filter(l -> l.startsWith("Mark Decker burns 1 blood")).findFirst().orElseThrow());
        int kathy = lines.indexOf(lines.stream().filter(l -> l.startsWith("Kathy Glens strikes")).findFirst().orElseThrow());
        assertTrue(burned < kathy, "as the strike is chosen: " + log(s));
    }

    /** Sword of Judgment: its additional strike comes even when the weapon's strike isn't used (LSJ 20030213-2). */
    @Test
    void swordOfJudgmentAdditionalStrikeWithoutTheSword() {
        Scenario s = Scenario.table("Anna", "Bob");
        int amelia = s.ready("Anna", "Amelia", 7);
        s.on("Anna", "Sword of Judgment", amelia);
        int tamoszius = s.ready("Bob", "Tamoszius", 4);
        s.turn("Anna", Phase.MINION).run("Anna: Amelia bleeds Bob", "Bob: Tamoszius blocks",
                "Anna: hand strike", "Anna: use the additional strike from Sword of Judgment");
        assertEquals(4 - 2, s.c(tamoszius).counters(), "two hand strikes: " + log(s) + asked(s));
    }

    /** Infernal Familiar: a counter even when the card it let the vampire play is cancelled as it is played (LSJ 20000424). */
    @Test
    void infernalFamiliarCounterForACancelledCard() {
        Scenario s = Scenario.table("Anna", "Bob");
        int dani = s.ready("Anna", "Dani", 2);
        int familiar = s.on("Anna", "Infernal Familiar", dani);
        s.c(familiar).counters = 2;
        s.ready("Bob", "Kathy Glens", 1);
        s.hand("Anna", "Aire of Elation");
        s.hand("Bob", "Direct Intervention");
        s.turn("Anna", Phase.MINION).run("Anna: Dani bleeds Bob", "Anna: play Aire of Elation [pre]", "Bob: play Direct Intervention");
        assertTrue(log(s).contains("Direct Intervention"), log(s) + asked(s));
        assertEquals(1, s.c(familiar).kinds.getOrDefault("investment", 0), log(s));
    }

    /** Infernal Familiar: no counter when another effect lets the vampire play the card (Ian Forestal, RTR 20020501). */
    @Test
    void infernalFamiliarNoCounterThroughAnotherGrant() {
        Scenario s = Scenario.table("Anna", "Bob");
        int ian = s.ready("Anna", "Ian Forestal", 4);
        int familiar = s.on("Anna", "Infernal Familiar", ian);
        s.c(familiar).counters = 2;
        s.hand("Anna", "Aire of Elation");
        s.turn("Anna", Phase.MINION).run("Anna: Ian Forestal bleeds Bob", "Anna: play Aire of Elation [pre]");
        assertTrue(log(s).contains("Aire of Elation"), log(s) + asked(s));
        assertEquals(0, s.c(familiar).kinds.getOrDefault("investment", 0), log(s));

        Scenario t = Scenario.table("Anna", "Bob");
        int dani = t.ready("Anna", "Dani", 2);
        familiar = t.on("Anna", "Infernal Familiar", dani);
        t.c(familiar).counters = 2;
        t.hand("Anna", "Aire of Elation");
        t.turn("Anna", Phase.MINION).run("Anna: Dani bleeds Bob", "Anna: play Aire of Elation [pre]");
        assertEquals(1, t.c(familiar).kinds.getOrDefault("investment", 0), "the Familiar alone: " + log(t));
    }

    /** Power Structure: during a political action's polling, not in a blood hunt, which no political action calls (ANK 20190606-2). */
    @Test
    void powerStructureNotInABloodHunt() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Andrew Emory", 4);
        s.card("Anna", "Power Structure", Zone.IN_PLAY);
        s.torpor("Bob", "Kathy Glens", 2);
        s.turn("Anna", Phase.MINION).run("Anna: Andrew Emory diablerises Kathy Glens");
        assertTrue(log(s).contains("blood hunt"), log(s));
        assertFalse(asked(s).contains("Power Structure"), asked(s));

        Scenario t = Scenario.table("Anna", "Bob");
        t.ready("Anna", "Andrew Emory", 4);
        t.card("Anna", "Power Structure", Zone.IN_PLAY);
        t.hand("Anna", "Kine Resources Contested");
        t.turn("Anna", Phase.MINION).run("Anna: Andrew Emory plays Kine Resources Contested",
                "Anna: 1 point to Bob", "Anna: 1 point to Bob", "Anna: 1 point to Bob", "Anna: 1 point to Anna");
        assertTrue(asked(t).contains("Power Structure"), "in a political action: " + asked(t));
    }

    /** The Sleeping Mind [DOM]: no unlock after the action's resolution, Freak Drive's either (PIB 20150703). */
    @Test
    void sleepingMindStopsFreakDrive() {
        Scenario s = Scenario.table("Anna", "Bob");
        int arika = s.ready("Anna", "Arika", 6);
        s.hand("Anna", "Sleeping Mind, The", "Freak Drive");
        s.turn("Anna", Phase.MINION).run("Anna: Arika bleeds Bob", "Anna: play Sleeping Mind, The [DOM]",
                "Anna: play Freak Drive [for]");
        assertTrue(log(s).contains("Sleeping Mind"), log(s));
        assertTrue(s.c(arika).locked, "no unlock during the action: " + log(s) + asked(s));
    }

    /** Orgy of Blood by a vampire going to torpor in the same round (LSJ 20100721). */
    @Test
    void orgyOfBloodGoingToTorpor() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Political Antagonist", 1);
        int hester = s.ready("Bob", "Hester Reed", 0);
        int greer = s.ready("Bob", "Greer Worder", 1);
        s.hand("Bob", "Orgy of Blood");
        s.turn("Anna", Phase.MINION).run("Anna: Political Antagonist bleeds Bob", "Bob: Hester Reed blocks", "Bob: Orgy of Blood");
        assertEquals(Zone.TORPOR, s.c(hester).zone(), log(s));
        assertEquals(3, s.c(greer).counters(), log(s) + asked(s));
    }

    /** Gang Tactics: the combat is at close range, and no other effect resets it, Sniper Rifle's either (RTR 19970630, PIB 20120214). */
    @Test
    void gangTacticsBeforeSniperRifle() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Agatha", 4);
        int kathy = s.ready("Bob", "Kathy Glens", 5);
        s.on("Bob", "Sniper Rifle", kathy);
        s.hand("Anna", "Gang Tactics");
        s.turn("Anna", Phase.MINION).run("Anna: Agatha bleeds Bob", "Anna: play Gang Tactics", "Bob: Kathy Glens blocks");
        assertTrue(log(s).contains("the round is at close range"), log(s) + asked(s));
        assertFalse(offered(s, "Bob", "set long range"), asked(s));
        assertFalse(log(s).contains("the round is at long range"), log(s));
    }

    /** Fractured Armament: [pot] destroys the equipment and does no damage, [POT] also inflicts 1 (LSJ 19970225). */
    @Test
    void fracturedArmamentDamage() {
        for (String mode : new String[] {"pot", "POT"}) {
            Scenario s = Scenario.table("Anna", "Bob");
            int tamoszius = s.ready("Anna", "Tamoszius", 5);
            int magnum = s.on("Anna", ".44 Magnum", tamoszius);
            s.ready("Bob", "Hector Sosa", 4);
            s.hand("Bob", "Fractured Armament");
            s.turn("Anna", Phase.MINION).run("Anna: Tamoszius bleeds Bob", "Bob: Hector Sosa blocks",
                    "Anna: hand strike", "Bob: strike with Fractured Armament [" + mode + "]", "Bob: .44 Magnum");
            assertEquals(Zone.ASH_HEAP, s.c(magnum).zone(), log(s) + asked(s));
            assertEquals(mode.equals("pot") ? 5 : 4, s.c(tamoszius).counters(), mode + ": " + log(s));
        }
    }

    /** Answers pass until the player is offered an option containing the text. */
    private static void until(Scenario s, String player, String text) {
        for (int i = 0; i < 200; i++) {
            Question q = s.pending();
            assertNotNull(q, "the game stopped before " + text + ": " + log(s));
            if (q.seat() == s.seat(player) && q.options().stream().anyMatch(o -> o.label().contains(text))) {
                return;
            }
            Question.Option pass = q.options().stream().filter(Question.Option::pass).findFirst().orElseThrow(
                    () -> new AssertionError("no pass before " + text + ": " + q));
            s.g.answer(pass.id());
        }
        fail("never offered " + text);
    }

    /** Machine Blitz: the weapon's damage as a strike, normal even when the weapon's is aggravated (LSJ 20010806-1). */
    @Test
    void machineBlitzNotAggravated() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Ian Forestal", 4);
        int apache = s.ready("Bob", "Apache Jones", 5);
        s.on("Bob", "Flamethrower", apache);
        int skin = s.on("Bob", "Ablative Skin", apache);
        s.c(skin).counters = 3;
        s.hand("Anna", "Machine Blitz");
        s.turn("Anna", Phase.MINION).run("Anna: Ian Forestal bleeds Bob", "Bob: Apache Jones blocks",
                "Anna: strike with Machine Blitz [tha]", "Anna: Flamethrower", "Bob: hand strike", "Bob: use Ablative Skin \"prevent\"",
                "Bob: use Ablative Skin \"prevent\"");
        assertEquals(1, s.c(skin).counters, "2 normal damage prevented: " + log(s) + asked(s));
        assertEquals(5, s.c(apache).counters, log(s));
    }

    /** Machine Blitz doesn't use the weapon: the Bomb's 5 damage, and the Bomb stays (RTR 19980623, LSJ 20010806-1). */
    @Test
    void machineBlitzDoesNotUseTheBomb() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Ian Forestal", 4);
        int kathy = s.ready("Bob", "Kathy Glens", 6);
        int bomb = s.on("Bob", "Bomb", kathy);
        s.hand("Anna", "Machine Blitz");
        s.turn("Anna", Phase.MINION).run("Anna: Ian Forestal bleeds Bob", "Bob: Kathy Glens blocks",
                "Anna: strike with Machine Blitz [tha]", "Anna: Bomb", "Bob: hand strike");
        assertEquals(1, s.c(kathy).counters(), "5 damage mended: " + log(s) + asked(s));
        assertEquals(Zone.ON_CARD, s.c(bomb).zone(), log(s));
    }

    /** Melange [AUS]: on the acting minion after the block; burned for +1 bleed during the bleed, before its resolution (ANK 20180531). */
    @Test
    void melangeBurnedDuringTheBleed() {
        Scenario s = Scenario.table("Anna", "Bob");
        int tamoszius = s.ready("Anna", "Tamoszius", 4);
        int ian = s.ready("Bob", "Ian Forestal", 6);
        s.hand("Bob", "Melange");
        int melange = ArikaTurboTest.find(s, "Melange");
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius hunts", "Bob: Ian Forestal blocks", "Bob: play Melange [AUS]");
        assertEquals(tamoszius, s.c(melange).host(), log(s) + asked(s));
        s.c(ian).locked = false;
        s.turn("Bob", Phase.MINION).run("Bob: Ian Forestal bleeds Anna", "Bob: use Melange");
        assertEquals(Zone.ASH_HEAP, s.c(melange).zone(), log(s) + asked(s));
        assertEquals(28, s.pool("Anna"), log(s));
    }

    /** Melange [AUS] and Darksight [OBT] removed from the ash heap before the block: nothing is put on the acting minion (ANK 20220805). */
    @Test
    void removedBeforeTheBlock() {
        for (String[] c : new String[][] {{"Melange", "AUS", "Ian Forestal"}, {"Darksight", "OBT", "Andrew Emory"}}) {
            Scenario s = Scenario.table("Anna", "Bob");
            s.ready("Anna", "Arika", 6);
            s.hand("Anna", "Elder Impersonation");
            s.ready("Bob", c[2], 6);
            s.hand("Bob", c[0]);
            int card = ArikaTurboTest.find(s, c[0]);
            s.turn("Anna", Phase.MINION).answer("Anna: Arika hunts");
            until(s, "Bob", c[2] + " blocks");
            s.answer("Bob: " + c[2] + " blocks");
            until(s, "Bob", c[0] + " [" + c[1] + "]");
            s.answer("Bob: play " + c[0] + " [" + c[1] + "]");
            until(s, "Anna", "Elder Impersonation"); // the acting Methuselah's impulse, with the card in the ash heap
            assertEquals(Zone.ASH_HEAP, s.c(card).zone(), log(s));
            s.g.move(card, Zone.REMOVED, s.seat("Bob"));
            s.run();
            assertTrue(log(s).contains("combat"), log(s));
            assertEquals(Zone.REMOVED, s.c(card).zone(), c[0] + ": " + log(s));
        }
    }

    /** Drawing Out the Beast [ANI]: no press step damage when a combat-ends strike ends the combat first (LSJ 20010312). */
    @Test
    void drawingOutTheBeastNoPressStepAfterCombatEnds() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Amavi", 8);
        int kathy = s.ready("Bob", "Kathy Glens", 4);
        s.hand("Anna", "Drawing Out the Beast");
        s.hand("Bob", "Majesty");
        s.turn("Anna", Phase.MINION).run("Anna: Amavi bleeds Bob", "Bob: Kathy Glens blocks",
                "Anna: play Drawing Out the Beast [ANI] with Amavi", "Bob: strike with Majesty [PRE]");
        assertTrue(log(s).contains("Majesty"), log(s) + asked(s));
        assertEquals(4 - 1, s.c(kathy).counters(), "only Majesty's blood: " + log(s));
    }

    /** Wooden Stake: its "does not unlock as normal" stays when the Stake is burned (LSJ 19980831). */
    @Test
    void woodenStakeUnlockAfterTheStakeIsBurned() {
        Scenario s = Scenario.table("Anna", "Bob");
        int tamoszius = s.ready("Anna", "Tamoszius", 5);
        int bianca = s.ready("Bob", "Bianca", 4);
        int stake = s.on("Bob", "Wooden Stake", bianca);
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius bleeds Bob", "Bob: Bianca blocks", "Bob: Wooden Stake: strength damage");
        assertEquals(tamoszius, s.c(stake).host(), log(s));
        s.g.burn(stake);
        assertEquals(Zone.ASH_HEAP, s.c(stake).zone(), log(s));
        assertTrue(Statics.has(s.g, "does_not_unlock", tamoszius), log(s));
    }

    /** Meld with the Land [vic]: the opposing minion unlocks as the strike resolves (RTR 19970630). */
    @Test
    void meldWithTheLandUnlocks() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Olivia", 5);
        int kathy = s.ready("Bob", "Kathy Glens", 4);
        s.hand("Anna", "Meld with the Land");
        s.turn("Anna", Phase.MINION).run("Anna: Olivia bleeds Bob", "Bob: Kathy Glens blocks", "Anna: strike with Meld with the Land [vic]");
        assertTrue(log(s).contains("Meld with the Land"), log(s) + asked(s));
        assertFalse(s.c(kathy).locked, log(s));
    }

    /** Meld with the Land [vic]: the opposing minion still unlocks when Telepathic Tracking continues the combat (RTR 20020501). */
    @Test
    void meldWithTheLandUnlocksThoughCombatGoesOn() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Olivia", 5);
        int ian = s.ready("Bob", "Ian Forestal", 6);
        s.hand("Anna", "Meld with the Land");
        s.hand("Bob", "Telepathic Tracking");
        s.turn("Anna", Phase.MINION).run("Anna: Olivia bleeds Bob", "Bob: Ian Forestal blocks",
                "Anna: strike with Meld with the Land [vic]", "Bob: play Telepathic Tracking [AUS]");
        assertTrue(s.g.log().stream().anyMatch(l -> l.contains("round 2 instead of the end of combat")), log(s) + asked(s));
        assertFalse(s.c(ian).locked, log(s));
    }

    /** Weighted Walking Stick: damage reduced by Nephandus burns no counter for the reduced point (LSJ 20100519). */
    @Test
    void walkingStickAgainstNephandus() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Tamoszius", 5);
        int stick = s.on("Anna", "Weighted Walking Stick", ArikaTurboTest.find(s, "Tamoszius"));
        s.c(stick).counters = 5;
        s.ready("Bob", "Nephandus", 2);
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius bleeds Bob", "Bob: Nephandus blocks", "Anna: Weighted Walking Stick");
        assertTrue(log(s).contains("Weighted Walking Stick"), log(s) + asked(s));
        assertEquals(5 - 1, s.c(stick).counters, "2 damage, 1 reduced: " + log(s));
    }

    /** Coma: a strike only effective at close range (LSJ 20000110): at long range it isn't offered. */
    @Test
    void comaOnlyAtCloseRange() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Apache Jones", 6);
        int kathy = s.ready("Bob", "Kathy Glens", 5);
        s.on("Bob", "Sniper Rifle", kathy);
        s.hand("Anna", "Coma");
        s.turn("Anna", Phase.MINION).run("Anna: Apache Jones bleeds Bob", "Bob: Kathy Glens blocks", "Bob: set long range");
        assertTrue(log(s).contains("long range"), log(s) + asked(s));
        assertFalse(asked(s).contains("Coma"), asked(s));

        Scenario t = Scenario.table("Anna", "Bob");
        t.ready("Anna", "Apache Jones", 6);
        t.ready("Bob", "Kathy Glens", 5);
        t.hand("Anna", "Coma");
        t.turn("Anna", Phase.MINION).run("Anna: Apache Jones bleeds Bob", "Bob: Kathy Glens blocks", "Anna: strike with Coma [dem]");
        assertEquals(Zone.TORPOR, t.c(ArikaTurboTest.find(t, "Kathy Glens")).zone(), "at close range: " + log(t));
    }

    /** Soul Burn nullifies the weapon's damage only as it resolves: Rötschreck still answers the declared Ivory Bow (ANK 20170519). */
    @Test
    void soulBurnThenRotschreck() {
        Scenario s = Scenario.table("Anna", "Bob");
        int ian = s.ready("Anna", "Ian Forestal", 6);
        int kathy = s.ready("Bob", "Kathy Glens", 5);
        s.on("Bob", "Ivory Bow", kathy);
        s.hand("Anna", "Soul Burn");
        s.hand("Bob", "Rötschreck");
        s.turn("Anna", Phase.MINION).run("Anna: Ian Forestal bleeds Bob", "Bob: Kathy Glens blocks",
                "Anna: strike with Soul Burn [tha]", "Bob: Ivory Bow: 1R aggravated damage", "Bob: play Rötschreck", "Bob: Ian Forestal");
        assertEquals(Zone.TORPOR, s.c(ian).zone(), log(s) + asked(s));
    }

    /** Alvaro gains 2 blood after a political action he cast nothing in, even in torpor (LSJ 20010326). */
    @Test
    void alvaroAbstainsInTorpor() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Andrew Emory", 4);
        int alvaro = s.torpor("Bob", "Alvaro, The Scion of Angelica", 1);
        s.hand("Anna", "Kine Resources Contested");
        s.turn("Anna", Phase.MINION).run("Anna: Andrew Emory plays Kine Resources Contested",
                "Anna: 1 point to Bob", "Anna: 1 point to Bob", "Anna: 1 point to Bob", "Anna: 1 point to Anna",
                "Anna: Kine Resources Contested: 1 vote for", "Bob: yes");
        assertTrue(log(s).contains("Kine Resources Contested"), log(s) + asked(s));
        assertEquals(1 + 2, s.c(alvaro).counters(), log(s));
    }

    /** Cailean sets the range: no other effect resets it, High Ground not offered (RTR 19970630). */
    @Test
    void caileanSetsTheRange() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Cailean", 6);
        s.ready("Bob", "Obsidian", 5);
        s.hand("Bob", "High Ground");
        s.turn("Anna", Phase.MINION).run("Anna: Cailean bleeds Bob", "Bob: Obsidian blocks", "Anna: use Cailean", "Anna: option:0");
        assertTrue(log(s).contains("the round is at close range"), log(s) + asked(s));
        assertFalse(offered(s, "Bob", "High Ground"), asked(s));
    }

    private static Scenario treachery(String mode) {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Andrew Emory", 4);
        s.ready("Bob", "Tamoszius", 4);
        s.hand("Anna", "Kine Resources Contested");
        s.hand("Bob", "Treachery");
        s.turn("Anna", Phase.MINION).run("Anna: Andrew Emory plays Kine Resources Contested",
                "Anna: 1 point to Bob", "Anna: 1 point to Bob", "Anna: 1 point to Bob", "Anna: 1 point to Anna",
                "Bob: play Treachery [" + mode + "]", "Anna: Kine Resources Contested: 1 vote for");
        assertTrue(log(s).contains("Treachery"), log(s) + asked(s));
        return s;
    }

    private static int line(Scenario s, String text) {
        for (int i = 0; i < s.g.log.size(); i++) {
            if (s.g.log.get(i).contains(text)) {
                return i;
            }
        }
        throw new AssertionError("no line with " + text + ":\n" + log(s));
    }

    /** Treachery [pre]: the pool is burned after the referendum's effects (LSJ 20090115-2). */
    @Test
    void treacheryAfterTheEffects() {
        Scenario s = treachery("pre");
        assertTrue(line(s, "(Treachery)") > line(s, "(Kine Resources Contested)"), log(s));
    }

    /** Treachery [PRE]: the pool is burned as the votes are tallied, before the referendum's effects (RTR 20010711). */
    @Test
    void treacheryAtTheTally() {
        Scenario s = treachery("PRE");
        assertTrue(line(s, "(Treachery)") < line(s, "(Kine Resources Contested)"), log(s));
    }

    /** Concoction of Vitality: usable after an action using a Discipline is announced (Govern the Unaligned, LSJ 20100402). */
    @Test
    void concoctionAfterADisciplineAction() {
        Scenario s = Scenario.table("Anna", "Bob");
        int arika = s.ready("Anna", "Arika", 5);
        int concoction = s.on("Anna", "Concoction of Vitality", arika);
        s.uncontrolled("Anna", "Ayelech", 0);
        s.ready("Bob", "Tamoszius", 3);
        s.hand("Anna", "Govern the Unaligned");
        s.turn("Anna", Phase.MINION).answer("Anna: Arika plays Govern the Unaligned [DOM]").answer("Anna: Ayelech");
        s.run("Anna: use Concoction of Vitality");
        assertEquals(Zone.ASH_HEAP, s.c(concoction).zone(), log(s) + asked(s));
        assertFalse(log(s).contains("blocked by"), log(s));
    }

    /** A second copy of a weapon limited to once a round or combat gives a second use (Combat Shotgun, Brass Knuckles: ANK 20230316). */
    @Test
    void secondCopyOfALimitedWeapon() {
        for (String[] w : new String[][] {{"Combat Shotgun", "Combat Shotgun: 3R damage"}, {"Brass Knuckles", "Brass Knuckles: strength+1 damage"}}) {
            Scenario s = Scenario.table("Anna", "Bob");
            int leumeah = s.ready("Anna", "Leumeah", 4);
            s.on("Anna", w[0], leumeah);
            s.on("Anna", w[0], leumeah);
            s.ready("Bob", "Tamoszius", 6);
            s.hand("Anna", "Lightning Reflexes");
            s.turn("Anna", Phase.MINION).run("Anna: Leumeah bleeds Bob", "Bob: Tamoszius blocks", "Anna: " + w[1],
                    "Anna: play Lightning Reflexes [cel]", "Anna: " + w[1]);
            long uses = s.g.log.stream().filter(l -> l.startsWith("Leumeah strikes: " + w[1])).count();
            assertEquals(2, uses, w[0] + ": " + log(s) + asked(s));
        }
    }

    /** Kindred Manipulation is playable on a vampire that has not voted (RTR 19991001). */
    @Test
    void kindredManipulationOnAnAbstainingVampire() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Charice Fontaigne", 4);
        s.ready("Bob", "Andrew Emory", 4);
        s.hand("Anna", "Kine Resources Contested", "Kindred Manipulation");
        s.turn("Anna", Phase.MINION).run("Anna: Charice Fontaigne plays Kine Resources Contested",
                "Anna: 1 point to Bob", "Anna: 1 point to Bob", "Anna: 1 point to Bob", "Anna: 1 point to Anna",
                "Anna: play Kindred Manipulation");
        assertTrue(log(s).contains("Kindred Manipulation"), log(s) + asked(s));
        assertFalse(log(s).contains("Andrew Emory casts"), "he had not voted: " + log(s));
    }

    /** Trap's press is applied first: another press can't continue the combat, only end it (Boxed In, ANK 20200525-1). */
    @Test
    void trapsPressBeforeBoxedIn() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Tamoszius", 6);
        s.ready("Bob", "Hector Sosa", 6);
        s.card("Anna", "Trap", Zone.HAND);
        s.hand("Anna", "Boxed In");
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius bleeds Bob", "Bob: Hector Sosa blocks", "Anna: play Trap",
                "Anna: play Boxed In");
        assertTrue(s.g.log().contains("Tamoszius presses to end combat"), log(s) + asked(s));
        assertFalse(s.g.log().contains("round 2"), log(s));
    }

    /** Oubliette [OBT] inflicts no damage, so Target Vitals adds none: only the blood burned after combat (LSJ 20080226). */
    @Test
    void oublietteWithTargetVitals() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Andrew Emory", 6);
        int kathy = s.ready("Bob", "Kathy Glens", 5);
        s.hand("Anna", "Oubliette", "Target Vitals");
        s.turn("Anna", Phase.MINION).run("Anna: Andrew Emory bleeds Bob", "Bob: Kathy Glens blocks",
                "Anna: strike with Oubliette [OBT]", "Anna: play Target Vitals");
        assertTrue(log(s).contains("Target Vitals"), log(s) + asked(s));
        assertEquals(5 - 1, s.c(kathy).counters(), log(s));
    }

    /** Shadow Twin [OBT] on a retainer: its 1 damage, and the card is not put on it (LSJ 20010503). */
    @Test
    void shadowTwinSuperiorOnARetainer() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Andrew Emory", 4);
        int caliban = s.ready("Bob", "Caliban", 6);
        int ghoul = s.on("Bob", "Ghoul Retainer", caliban);
        s.c(ghoul).counters = 2;
        s.hand("Anna", "Shadow Twin");
        int twin = ArikaTurboTest.find(s, "Shadow Twin");
        s.turn("Anna", Phase.MINION).run("Anna: Andrew Emory plays Shadow Twin [OBT]", "Anna: Bob", "Anna: Ghoul Retainer");
        assertEquals(1, s.c(ghoul).counters(), log(s) + asked(s));
        assertEquals(Zone.ASH_HEAP, s.c(twin).zone(), log(s));
    }

    /** Lucky Blow, replaced only after combat, is replaced before a combat Psyche! queues (LSJ 20001122). */
    @Test
    void luckyBlowReplacedBeforeTheQueuedCombat() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Tamoszius", 6);
        s.ready("Bob", "Felicia Mostrom", 6);
        s.hand("Anna", "Lucky Blow");
        s.library("Anna", "Lucky Blow");
        s.hand("Bob", "Psyche!");
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius bleeds Bob", "Bob: Felicia Mostrom blocks",
                "Anna: strike with Lucky Blow", "Anna: option:0", "Bob: pass", "Bob: play Psyche! [CEL]",
                "Anna: strike with Lucky Blow", "Anna: option:0");
        assertTrue(s.g.log().contains("the queued combat begins"), log(s));
        assertEquals(2, s.g.log().stream().filter(l -> l.startsWith("Tamoszius strikes: strike with Lucky Blow")).count(), log(s) + asked(s));
    }

    /** Smoke Grenade still burns when the opponent's combat-ends strike ends the combat too (LSJ 20001127-2). */
    @Test
    void smokeGrenadeBurnsWithMajesty() {
        Scenario s = Scenario.table("Anna", "Bob");
        int cailean = s.ready("Anna", "Cailean", 6);
        int grenade = s.on("Anna", "Smoke Grenade", cailean);
        s.ready("Bob", "Kathy Glens", 5);
        s.hand("Bob", "Majesty");
        s.turn("Anna", Phase.MINION).run("Anna: Cailean bleeds Bob", "Bob: Kathy Glens blocks", "Anna: use Cailean", "Anna: option:1",
                "Anna: Smoke Grenade: end combat", "Bob: strike with Majesty [PRE]");
        assertTrue(log(s).contains("long range"), log(s) + asked(s));
        assertEquals(Zone.ASH_HEAP, s.c(grenade).zone(), log(s));
    }

    /** Smoke Grenade still burns when the combat goes on (Telepathic Tracking, RTR 20020501). */
    @Test
    void smokeGrenadeBurnsThoughCombatGoesOn() {
        Scenario s = Scenario.table("Anna", "Bob");
        int cailean = s.ready("Anna", "Cailean", 6);
        int grenade = s.on("Anna", "Smoke Grenade", cailean);
        s.ready("Bob", "Ian Forestal", 6);
        s.hand("Bob", "Telepathic Tracking");
        s.turn("Anna", Phase.MINION).run("Anna: Cailean bleeds Bob", "Bob: Ian Forestal blocks", "Anna: use Cailean", "Anna: option:1",
                "Anna: Smoke Grenade: end combat", "Bob: play Telepathic Tracking [AUS]");
        assertTrue(s.g.log().stream().anyMatch(l -> l.contains("round 2 instead of the end of combat")), log(s) + asked(s));
        assertEquals(Zone.ASH_HEAP, s.c(grenade).zone(), log(s));
    }

    /** Courier: several Couriers look at and discard the top card one after another (LSJ 20001102); each once a bleed (LSJ 20001102-2). */
    @Test
    void couriersOneAfterAnother() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Tamoszius", 4);
        s.ready("Anna", "Courier", 1);
        s.ready("Anna", "Courier", 1);
        s.library("Bob", "Kine Resources Contested", "Majesty", "Deflection");
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius bleeds Bob", "Anna: yes", "Anna: yes");
        assertTrue(log(s).contains("bleeds Bob for"), log(s) + asked(s));
        long discarded = s.g.cards.stream().filter(c -> c.owner == s.seat("Bob") && c.zone() == Zone.ASH_HEAP).count();
        assertEquals(2, discarded, "one card for each Courier: " + log(s) + asked(s));

        Scenario t = Scenario.table("Anna", "Bob");
        t.ready("Anna", "Tamoszius", 4);
        t.ready("Anna", "Courier", 1);
        t.library("Bob", "Kine Resources Contested", "Majesty", "Deflection");
        t.turn("Anna", Phase.MINION).run("Anna: Tamoszius bleeds Bob", "Anna: yes");
        long offers = t.asked.stream().filter(q -> q.seat() == t.seat("Anna") && q.kind().startsWith("effect.may")).count();
        assertEquals(1, offers, "one Courier, one look: " + asked(t));
    }

    /** Bindusara's search puts Arcane Library in play with no Tremere (ANK 20200810), and is once a turn as the same action. */
    @Test
    void bindusaraSearchesOnceWithNoRequirements() {
        Scenario s = Scenario.table("Anna", "Bob");
        int b = s.ready("Anna", "Bindusara, Historian of the Kindred", 9);
        s.ready("Bob", "Ayelech", 4);
        s.library("Anna", "Arcane Library", "Elder Library", "Deflection");
        s.pool("Anna", 10);
        s.turn("Anna", Phase.MINION).run("Anna: Bindusara, Historian of the Kindred action: search", "Anna: Arcane Library");
        int lib = ArikaTurboTest.find(s, "Arcane Library");
        assertEquals(Zone.IN_PLAY, s.c(lib).zone(), log(s) + asked(s));
        s.c(b).locked = false;
        s.turn("Anna", Phase.MINION, s.g.turnNumber).run();
        assertTrue(s.labels().stream().anyMatch(l -> l.endsWith("bleeds Bob")), s.labels() + log(s));
        assertFalse(s.labels().stream().anyMatch(l -> l.endsWith("action: search")), "the same action again: " + s.labels());
    }

    /** Arcanum Investigator's action is directed at the Methuselah controlling the equipment (LSJ 20090324): they may block it. */
    @Test
    void arcanumInvestigatorDirectedAtTheEquipmentsController() {
        Scenario s = Scenario.table("Anna", "Bob", "Carl");
        s.ready("Anna", "Arcanum Investigator", 2);
        int ayelech = s.ready("Bob", "Ayelech", 4);
        int vest = s.on("Bob", "Kevlar Vest", ayelech);
        s.ready("Carl", "Caliban", 6);
        s.turn("Anna", Phase.MINION).run("Anna: Arcanum Investigator action: burn equipment", "Anna: Bob", "Anna: Kevlar Vest");
        assertTrue(s.asked.stream().anyMatch(q -> q.seat() == s.seat("Bob") && q.kind().equals("action.block")), asked(s) + log(s));
        assertFalse(s.asked.stream().anyMatch(q -> q.seat() == s.seat("Carl") && q.kind().equals("action.block")), asked(s));
        assertEquals(Zone.ASH_HEAP, s.c(vest).zone(), log(s));
    }

    /** Ethan Locke steals a Master: Discipline card (directed at its controller, LSJ 19970224), and his controller then controls it (LSJ 19990709). */
    @Test
    void ethanLockeStealsAMasterDiscipline() {
        Scenario s = Scenario.table("Anna", "Bob");
        int ethan = s.ready("Anna", "Ethan Locke", 9);
        int itzahk = s.ready("Bob", "Itzahk Levine", 3);
        int md = s.on("Bob", "Potence", itzahk);
        s.turn("Anna", Phase.MINION).run("Anna: Ethan Locke action: steal", "Anna: Bob", "Anna: Potence");
        assertEquals(ethan, s.c(md).host(), log(s) + asked(s));
        assertEquals(s.seat("Anna"), s.g.controller(md), log(s));
        assertTrue(s.asked.stream().anyMatch(q -> q.seat() == s.seat("Bob") && q.kind().equals("action.block")), asked(s));
    }

    /** Taking control of an ally in play ignores its requirements (TOM 19960226-1): a Gargoyle Slave with no Tremere antitribu. */
    @Test
    void stealingAnAllyIgnoresItsRequirements() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Amber", 6);
        int slave = s.ready("Bob", "Gargoyle Slave", 3);
        s.hand("Anna", "Art of Love, The");
        s.turn("Anna", Phase.MASTER).run("Anna: play Art of Love, The", "Anna: Gargoyle Slave");
        assertEquals(s.seat("Anna"), s.g.controller(slave), log(s) + asked(s));

        Scenario t = Scenario.table("Anna", "Bob");
        t.ready("Anna", "Accorri Giovanni", 6);
        int slave2 = t.ready("Bob", "Gargoyle Slave", 3);
        t.hand("Anna", "Far Mastery");
        t.turn("Anna", Phase.MINION).run("Anna: Accorri Giovanni plays Far Mastery [DOM]", "Anna: Bob", "Anna: Gargoyle Slave");
        assertEquals(t.seat("Anna"), t.g.controller(slave2), log(t) + asked(t));

        Scenario u = Scenario.table("Anna", "Bob");
        u.ready("Anna", "Cao Nguyen", 3);
        int slave3 = u.ready("Bob", "Gargoyle Slave", 3);
        u.hand("Anna", "Lure of the Serpent");
        u.turn("Anna", Phase.MINION).run("Anna: Cao Nguyen plays Lure of the Serpent [SER]", "Anna: Bob", "Anna: Gargoyle Slave");
        assertEquals(u.seat("Anna"), u.g.controller(slave3), log(u) + asked(u));
    }

    /** Ablative Skin prevents no aggravated damage, even treated as normal by Skin of Night (LSJ 20040812-2). */
    @Test
    void ablativeSkinNotAgainstAggravatedTreatedAsNormal() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Samantha", 8);
        int apache = s.ready("Bob", "Apache Jones", 5);
        int skin = s.on("Bob", "Ablative Skin", apache);
        s.c(skin).counters = 3;
        s.hand("Bob", "Skin of Night");
        s.turn("Anna", Phase.MINION).run("Anna: Samantha bleeds Bob", "Bob: Apache Jones blocks",
                "Bob: play Skin of Night [for]");
        assertTrue(log(s).contains("Skin of Night"), log(s) + asked(s));
        assertFalse(offered(s, "Bob", "Ablative Skin"), asked(s) + log(s));
        assertEquals(3, s.c(skin).counters, log(s));
        assertEquals(4, s.c(apache).counters, "mended as normal: " + log(s));
    }

    /** Cryptic Rider can follow a referendum that passed automatically (PIB 20150105), which had no polling (LSJ 19980107). */
    @Test
    void crypticRiderAfterAnAutomaticPass() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Ayelech", 4);
        s.ready("Anna", "Tamoszius", 3);
        s.ready("Anna", "Lord Vauxhall", 3);
        s.edge("Bob");
        s.hand("Anna", "Political Flux", "Reversal of Fortunes", "Cryptic Rider", "Cryptic Rider", "Kine Resources Contested");
        s.hand("Bob", "Kine Resources Contested");
        s.turn("Anna", Phase.MINION).run("Anna: Ayelech plays Political Flux", "Anna: 8",
                "Anna: Ayelech: 2 votes for", "Anna: Cryptic Rider", "Anna: Tamoszius plays Reversal of Fortunes",
                "Anna: Cryptic Rider");
        assertTrue(s.g.log().contains("the referendum passes automatically"), log(s));
        assertEquals(2, s.g.log().stream().filter(l -> l.contains("play Cryptic Rider")).count(), log(s) + asked(s));
        assertEquals(s.seat("Bob"), s.g.edge, "no polling, so no Edge burned: " + log(s));
    }

    /** Gargoyle Slave is neither a slave nor a Gargoyle (LSJ 20011210-4): it bleeds with no Tremere antitribu in play. */
    @Test
    void gargoyleSlaveIsNoSlave() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Gargoyle Slave", 3);
        s.ready("Bob", "Ayelech", 4);
        s.turn("Anna", Phase.MINION).run();
        assertTrue(s.labels().contains("Gargoyle Slave bleeds Bob"), s.labels() + log(s));
    }

    /** Ammo goes only on your own minion's gun (LSJ 20020425), after the strikes are declared (RTR 19990105). */
    @Test
    void manstopperRoundsNotOnAnOpponentsGun() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Tamoszius", 5);
        int felicia = s.ready("Bob", "Felicia Mostrom", 5);
        s.on("Bob", ".44 Magnum", felicia);
        s.hand("Anna", "Manstopper Rounds");
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius bleeds Bob", "Bob: Felicia Mostrom blocks", "Bob: pass", "Bob: .44 Magnum: 2R");
        assertTrue(log(s).contains("strikes: .44 Magnum"), log(s) + asked(s));
        assertFalse(offered(s, "Anna", "Manstopper Rounds"), asked(s));

        Scenario t = Scenario.table("Anna", "Bob");
        int tam = t.ready("Anna", "Tamoszius", 5);
        t.on("Anna", ".44 Magnum", tam);
        t.ready("Bob", "Felicia Mostrom", 5);
        t.hand("Anna", "Manstopper Rounds");
        t.turn("Anna", Phase.MINION).run("Anna: Tamoszius bleeds Bob", "Bob: Felicia Mostrom blocks", "Anna: pass", "Anna: .44 Magnum: 2R");
        assertTrue(offered(t, "Anna", "Manstopper Rounds"), asked(t) + log(t));
    }

    /** Disputed Territory gives the location to a Methuselah who couldn't play it (TOM 19960226-1). */
    @Test
    void disputedTerritoryIgnoresRequirements() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Arika", 11);
        s.ready("Bob", "Ayelech", 4);
        int lib = s.card("Bob", "Arcane Library", Zone.IN_PLAY);
        s.hand("Anna", "Disputed Territory");
        s.turn("Anna", Phase.MINION).run("Anna: Arika plays Disputed Territory", "Anna: Arcane Library", "Anna: Anna",
                "Anna: Arika: 4 votes for");
        assertEquals(s.seat("Anna"), s.g.controller(lib), log(s) + asked(s));
    }

    /** Fire Dance's vampire is chosen as the action is announced (RTR 19970425), before any block. */
    @Test
    void fireDanceTargetChosenAsAnnounced() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Genevieve", 8);
        s.ready("Bob", "Ayelech", 4);
        s.hand("Anna", "Fire Dance");
        s.turn("Anna", Phase.MINION).run("Anna: Genevieve plays Fire Dance", "Anna: Genevieve");
        int target = -1, block = -1;
        for (int i = 0; i < s.asked.size(); i++) {
            if (target < 0 && s.asked.get(i).kind().equals("action.target")) {
                target = i;
            }
            if (block < 0 && s.asked.get(i).kind().equals("action.block")) {
                block = i;
            }
        }
        assertTrue(target >= 0 && block > target, asked(s));
        int fd = ArikaTurboTest.find(s, "Fire Dance");
        assertEquals(Zone.ON_CARD, s.c(fd).zone(), log(s));
    }

    /** Clandestine Contract: playing it and the action it then gives are different actions (ANK 20220910). */
    @Test
    void clandestineContractsTwoActions() {
        Scenario s = Scenario.table("Anna", "Bob");
        int asmin = s.ready("Anna", "Asmin Kobane", 6);
        s.ready("Bob", "Ayelech", 4);
        s.hand("Anna", "Clandestine Contract");
        s.turn("Anna", Phase.MINION).run("Anna: Asmin Kobane plays Clandestine Contract", "Anna: Ayelech");
        int cc = ArikaTurboTest.find(s, "Clandestine Contract");
        assertEquals(Zone.ON_CARD, s.c(cc).zone(), log(s) + asked(s));
        s.c(asmin).locked = false;
        s.turn("Anna", Phase.MINION, s.g.turnNumber).run();
        assertTrue(s.labels().stream().anyMatch(l -> l.equals("Asmin Kobane others Clandestine Contract")), s.labels() + log(s));
    }

    /** Infernal Pursuit [CEL]: the card discarded down to the hand size may be any card in hand, not only one just drawn (TOM 19950924). */
    @Test
    void infernalPursuitDiscardsAnyCard() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Tamoszius", 5);
        s.ready("Bob", "Felicia Mostrom", 5);
        s.g.handRule = true;
        s.hand("Bob", "Infernal Pursuit", "Kine Resources Contested", "Kine Resources Contested", "Kine Resources Contested",
                "Kine Resources Contested", "Kine Resources Contested", "Kine Resources Contested");
        s.library("Bob", "Open Grate", "Open Grate", "Open Grate", "Open Grate");
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius bleeds Bob", "Bob: Felicia Mostrom blocks",
                "Bob: play Infernal Pursuit [CEL]", "Bob: discard Kine Resources Contested");
        assertTrue(offered(s, "Bob", "discard Kine Resources Contested"), asked(s) + log(s));
        long krc = s.g.player(s.seat("Bob")).zone(Zone.HAND).stream().filter(c -> s.g.name(c).equals("Kine Resources Contested")).count();
        assertEquals(5, krc, "an old card discarded: " + log(s) + asked(s));
    }

    /** Veiled Sight [CHI]'s steal can be used against a minion with no blood, stealing nothing (RTR 20010711). */
    @Test
    void veiledSightStealsFromAnEmptyVampire() {
        Scenario s = Scenario.table("Anna", "Bob");
        int walter = s.ready("Anna", "Sir Walter Nash", 0);
        int salbatore = s.ready("Bob", "Salbatore Bokkengro", 3);
        s.hand("Bob", "Veiled Sight");
        s.turn("Anna", Phase.MINION).run("Anna: Sir Walter Nash hunts", "Bob: Salbatore Bokkengro blocks",
                "Bob: play Veiled Sight [CHI] with Salbatore Bokkengro", "Bob: Veiled Sight: steal");
        assertTrue(s.g.log().stream().anyMatch(l -> l.startsWith("Salbatore Bokkengro strikes: Veiled Sight: steal")), log(s) + asked(s));
        assertEquals(0, s.c(walter).counters, log(s));
        assertEquals(0, s.c(salbatore).counters, "3 - 2 for the card, nothing stolen, 1 to mend the hand strike: " + log(s));
    }

    /** Concealed Weapon: Poker's aggravated damage against Kiasyd is conditional, so not checked (LSJ 20020729). */
    @Test
    void concealedWeaponWithPoker() {
        Scenario s = Scenario.table("Anna", "Bob");
        int tam = s.ready("Anna", "Tamoszius", 5);
        s.ready("Bob", "Felicia Mostrom", 5);
        s.hand("Anna", "Concealed Weapon", "Poker");
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius bleeds Bob", "Bob: Felicia Mostrom blocks",
                "Anna: play Concealed Weapon", "Anna: Poker");
        int poker = ArikaTurboTest.find(s, "Poker");
        assertEquals(tam, s.c(poker).host(), log(s) + asked(s));
    }

    /**
     * Political Struggle counts neither a priscus's ballots (ANK 20211009, Gratiano) nor votes only had during a political
     * action (Genevieve's): both prisci count 0 votes.
     */
    @Test
    void politicalStruggleOnPrisci() {
        for (String priscus : new String[] {"Gratiano", "Genevieve"}) {
            Scenario s = Scenario.table("Anna", "Bob");
            s.ready("Anna", "Guido Lucciano", 5);
            s.ready("Bob", priscus, 5);
            s.hand("Anna", "Political Struggle");
            s.turn("Anna", Phase.MINION).run("Anna: Guido Lucciano plays Political Struggle", "Anna: " + priscus);
            int ps = ArikaTurboTest.find(s, "Political Struggle");
            assertEquals(Zone.ON_CARD, s.c(ps).zone(), log(s) + asked(s));
            assertEquals(0, s.c(ps).kinds.getOrDefault("votes", 0), priscus + ": " + s.c(ps).kinds + log(s));
        }
    }

    /**
     * Temptation on your own vampire is undirected, blocked by prey and predator, and its counters unlock it
     * (LSJ 20010828, ANK 20180917).
     */
    @Test
    void temptationOnYourOwnVampire() {
        Scenario s = Scenario.table("Anna", "Bob", "Cara");
        s.ready("Anna", "Aisha", 3);
        int tamoszius = s.ready("Anna", "Tamoszius", 1);
        s.ready("Cara", "Kathy Glens", 3);
        s.hand("Anna", "Temptation");
        s.turn("Anna", Phase.MINION).run("Anna: Aisha plays Temptation [ser]", "Anna: Anna", "Anna: Tamoszius");
        assertTrue(s.asked("Cara", "action.block").size() > 0, "the predator may block: " + log(s) + asked(s));
        int t = ArikaTurboTest.find(s, "Temptation");
        assertEquals(tamoszius, s.c(t).host(), log(s));
        s.c(t).counters = 1;
        s.c(tamoszius).locked = true;
        s.turn("Anna", Phase.MINION).run("Anna: use Temptation \"take control\"");
        assertFalse(s.c(tamoszius).locked, "unlocked: " + log(s) + asked(s));
        assertEquals(s.seat("Anna"), s.g.controller(tamoszius), log(s));
    }

    /** Temptation with no counters takes a vampire with no blood (LSJ 20010828-2). */
    @Test
    void temptationWithNoCounters() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Aisha", 3);
        int itzahk = s.ready("Bob", "Itzahk Levine", 0);
        int t = s.on("Anna", "Temptation", itzahk);
        s.turn("Anna", Phase.MINION).run("Anna: use Temptation \"take control\"");
        assertEquals(s.seat("Anna"), s.g.controller(itzahk), log(s) + asked(s));
        assertEquals(0, s.c(t).counters, log(s));
    }

    /** Two Temptations on one vampire count their counters separately (LSJ 20010227). */
    @Test
    void twoTemptationsAreSeparate() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Aisha", 3);
        int itzahk = s.ready("Bob", "Itzahk Levine", 2);
        int t1 = s.on("Anna", "Temptation", itzahk);
        int t2 = s.on("Anna", "Temptation", itzahk);
        s.c(t1).counters = 1;
        s.c(t2).counters = 1;
        s.turn("Anna", Phase.MINION).run();
        assertFalse(s.labels().stream().anyMatch(l -> l.contains("take control")), "1 and 1 are not 2: " + s.labels());
        s.c(t2).counters = 2;
        s.turn("Anna", Phase.MINION).run("Anna: use Temptation \"take control\"");
        assertEquals(s.seat("Anna"), s.g.controller(itzahk), log(s) + asked(s));
        assertEquals(0, s.c(t2).counters, log(s));
        assertEquals(1, s.c(t1).counters, "the other's counters stay: " + log(s));
    }

    /** Parmenides comes back as his owner's unlock phase begins and unlocks as normal (LSJ 20010622). */
    @Test
    void parmenidesComesBackAndUnlocks() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Tamoszius", 3);
        int parmenides = s.card("Anna", "Parmenides", Zone.UNCONTROLLED);
        s.c(parmenides).counters = 4;
        s.turn("Anna", Phase.INFLUENCE).run("Anna: move Parmenides to the ready region");
        assertEquals(s.seat("Bob"), s.g.controller(parmenides), log(s) + asked(s));
        s.c(parmenides).locked = true;
        s.turn("Anna", Phase.UNLOCK, s.g.turnNumber + 2).run();
        assertEquals(s.seat("Anna"), s.g.controller(parmenides), log(s));
        assertFalse(s.c(parmenides).locked, log(s));
    }

    /** Genevieve's votes and ballots are cast the same way (RBK gaining-votes): no option splits them. */
    @Test
    void genevieveCastsVotesAndBallotsOneWay() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Genevieve", 3);
        s.ready("Bob", "Kendrick", 3);
        s.hand("Anna", "Kine Resources Contested");
        s.turn("Anna", Phase.MINION).run("Anna: Genevieve plays Kine Resources Contested",
                "Anna: 1 point to Bob", "Anna: 1 point to Bob", "Anna: 1 point to Bob", "Anna: 1 point to Anna");
        List<String> genevieve = s.asked("Anna", "referendum.polling").get(0).options().stream()
                .map(o -> o.label()).filter(l -> l.startsWith("Genevieve")).toList();
        assertEquals(List.of("Genevieve: 1 vote and 1 ballot for", "Genevieve: 1 vote and 1 ballot against"), genevieve,
                log(s));
    }

    /** Parmenides's owner ousted before he comes back: the predator keeps him for good (LSJ 20021111). */
    @Test
    void parmenidesKeptWhenItsOwnerIsOusted() {
        Scenario s = Scenario.table("Anna", "Bob", "Cara");
        s.ready("Anna", "Tamoszius", 3);
        s.ready("Bob", "Ayelech", 3);
        s.ready("Cara", "Kathy Glens", 3);
        int parmenides = s.card("Anna", "Parmenides", Zone.UNCONTROLLED);
        s.c(parmenides).counters = 4;
        s.turn("Anna", Phase.INFLUENCE).run("Anna: move Parmenides to the ready region");
        assertEquals(s.seat("Cara"), s.g.controller(parmenides), log(s) + asked(s));
        s.pool("Anna", 0);
        s.g.checkOusts();
        int turn = s.g.turnNumber;
        s.turn("Bob", Phase.UNLOCK, turn + 1).run();
        assertTrue(s.g.player(s.seat("Anna")).ousted, log(s));
        s.turn("Cara", Phase.UNLOCK, turn + 2).run();
        s.turn("Bob", Phase.UNLOCK, turn + 3).run();
        assertEquals(s.seat("Cara"), s.g.controller(parmenides), log(s));
        assertEquals(Zone.READY, s.c(parmenides).zone(), log(s));
    }

    /**
     * The referendum the Malkavian Rider Clause passes is not polled: no "during a referendum" effect, no Edge burned
     * for a vote (LSJ 19980107).
     */
    @Test
    void malkavianRiderClausePassesWithoutPolling() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Ayelech", 4);
        s.ready("Bob", "Adelaide Davis", 4);
        s.ready("Bob", "Arthur Denholm", 4);
        s.edge("Anna");
        s.hand("Anna", "Political Flux");
        s.hand("Bob", "Malkavian Rider Clause", "Kine Resources Contested");
        s.turn("Anna", Phase.MINION).run("Anna: Ayelech plays Political Flux", "Anna: 8",
                "Bob: Malkavian Rider Clause with Arthur Denholm", "Anna: Ayelech: 2 votes for");
        assertTrue(s.g.log().stream().anyMatch(l -> l.contains("play Malkavian Rider Clause")), log(s) + asked(s));
        assertTrue(s.g.log().stream().anyMatch(l -> l.contains("the referendum passes")), log(s));
        int polled = s.asked("Anna", "referendum.polling").size();
        s.turn("Bob", Phase.MINION, s.g.turnNumber + 1).run("Bob: Adelaide Davis plays Kine Resources Contested",
                "Bob: 1 point to Anna", "Bob: 1 point to Anna", "Bob: 1 point to Anna", "Bob: 1 point to Bob");
        assertTrue(s.g.log().contains("the referendum passes automatically"), log(s) + asked(s));
        assertEquals(polled, s.asked("Anna", "referendum.polling").size(), "no polling: " + log(s));
        assertEquals(s.seat("Anna"), s.g.edge, "no Edge burned: " + log(s));
    }

    /** Memory's Fading Glimpse burns the cards on the vampire it moves to the crypt (SFC 19960919). */
    @Test
    void memorysFadingGlimpseBurnsTheCardsOnIt() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Adelaide Davis", 4);
        s.ready("Bob", "Ayelech", 3);
        int kathy = s.card("Bob", "Kathy Glens", Zone.UNCONTROLLED);
        s.c(kathy).counters = 2;
        int jacket = s.on("Bob", "Leather Jacket", kathy);
        s.hand("Anna", "Memory's Fading Glimpse");
        s.turn("Anna", Phase.MINION).run("Anna: Adelaide Davis plays Memory's Fading Glimpse [obf]", "Anna: Bob",
                "Anna: card 1 of Bob's uncontrolled region");
        assertEquals(Zone.CRYPT, s.c(kathy).zone(), log(s) + asked(s));
        assertEquals(Zone.ASH_HEAP, s.c(jacket).zone(), "the card on it is burned: " + log(s));
    }

    /**
     * Tortured Confession is not usable by a vampire being burned in combat (RTR 19950622). Inner Essence makes it
     * cost nothing, so only that keeps Caliban, burned by the Flamethrower, from playing it; with 1 blood against a
     * hand strike he mends and stays ready, and may.
     */
    @Test
    void torturedConfessionNotByABurningVampire() {
        for (boolean burning : new boolean[] {true, false}) {
            Scenario s = Scenario.table("Anna", "Bob");
            int caliban = s.ready("Anna", "Caliban", burning ? 0 : 1);
            s.on("Anna", ".44 Magnum", caliban);
            int ayelech = s.ready("Bob", "Ayelech", 1);
            s.on("Bob", "Flamethrower", ayelech);
            s.hand("Anna", "Inner Essence", "Tortured Confession");
            s.turn("Bob", Phase.MINION).run("Bob: Ayelech bleeds Anna", "Anna: Caliban blocks", "Anna: play Inner Essence [vic]",
                    "Anna: pass",
                    "Bob: " + (burning ? "Flamethrower: 2R aggravated damage" : "hand strike"), "Anna: .44 Magnum: 2R");
            assertEquals(!burning, offered(s, "Anna", "Tortured Confession"), "burning " + burning + ": " + log(s) + asked(s));
        }
        // Inner Essence pays the 1 blood Caliban no longer has after mending (a reduction counts for legality)
        Scenario s = Scenario.table("Anna", "Bob");
        int caliban = s.ready("Anna", "Caliban", 1);
        s.on("Anna", ".44 Magnum", caliban);
        int ayelech = s.ready("Bob", "Ayelech", 1);
        s.on("Bob", "Flamethrower", ayelech);
        s.hand("Anna", "Inner Essence", "Tortured Confession");
        s.turn("Bob", Phase.MINION).run("Bob: Ayelech bleeds Anna", "Anna: Caliban blocks", "Anna: play Inner Essence [vic]",
                "Anna: pass", "Bob: hand strike", "Anna: .44 Magnum: 2R", "Anna: play Tortured Confession");
        assertTrue(s.g.log().stream().anyMatch(l -> l.contains("play Tortured Confession")), log(s) + asked(s));
        assertEquals(0, s.c(caliban).counters, log(s));
        assertEquals(Zone.READY, s.c(caliban).zone(), log(s));
    }

    /**
     * Stutter-Step [CEL] is a hand strike and a dodge, so it can't be used when only hand strikes are allowed (Immortal
     * Grapple, LSJ 20010919).
     */
    @Test
    void stutterStepNotWhenOnlyHandStrikes() {
        for (boolean grapple : new boolean[] {true, false}) {
            Scenario s = Scenario.table("Anna", "Bob");
            s.ready("Anna", "Abd al-Rashid", 5);
            s.hand("Anna", "Stutter-Step");
            s.ready("Bob", "Calebos", 6);
            s.hand("Bob", "Immortal Grapple");
            s.turn("Anna", Phase.MINION).run("Anna: Abd al-Rashid bleeds Bob", "Bob: Calebos blocks",
                    grapple ? "Bob: Immortal Grapple [pot]" : "Bob: pass");
            List<String> strikes = s.asked("Anna", "combat.strike").stream().flatMap(q -> q.options().stream())
                    .map(o -> o.label()).toList();
            assertEquals(!grapple, strikes.stream().anyMatch(l -> l.contains("Stutter-Step [CEL]")), grapple + " " + strikes);
        }
    }

    /**
     * Lucky Blow and Scorpion's Touch are their own hand strike: no other strike card is played as it (LSJ 20010627).
     * Lucky Blow's strike does strength + 1, and Scorpion's Touch stays in hand.
     */
    @Test
    void luckyBlowIsItsOwnHandStrike() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Homa", 5);
        s.hand("Anna", "Lucky Blow");
        int scorpion = s.card("Anna", "Scorpion's Touch", Zone.HAND);
        int tamoszius = s.ready("Bob", "Tamoszius", 5);
        s.turn("Anna", Phase.MINION).run("Anna: Homa bleeds Bob", "Bob: Tamoszius blocks", "Anna: strike with Lucky Blow",
                "Anna: hand_strike");
        assertEquals(1, s.asked("Anna", "combat.strike").size(), "one strike chosen: " + asked(s));
        assertEquals(Zone.HAND, s.c(scorpion).zone(), log(s));
        assertEquals(5 - 2, s.c(tamoszius).counters, "strength 1, +1: " + log(s));
        assertTrue(s.g.log().stream().anyMatch(l -> l.contains("Lucky Blow")), log(s));
    }

    /** Pulled Fangs counts the minions' damage only: a Wolf Companion's environmental bite doesn't (TOM 19950304). */
    @Test
    void pulledFangsCountsNoEnvironmentalDamage() {
        Scenario s = Scenario.table("Anna", "Bob");
        int hector = s.ready("Anna", "Hector Sosa", 4);
        s.on("Anna", "Wolf Companion", hector);
        s.ready("Bob", "Tamoszius", 5);
        s.hand("Anna", "Pulled Fangs");
        s.turn("Anna", Phase.MINION).run("Anna: Hector Sosa bleeds Bob", "Bob: Tamoszius blocks");
        assertFalse(offered(s, "Anna", "Pulled Fangs"), "1 to 1, the bite aside: " + log(s) + asked(s));
    }

    /** Kraken's Kiss [VIC]'s steal in a later round takes what a minion with less than 2 blood has (RTR 20010711). */
    @Test
    void krakensKissStealsFromAnAlmostEmptyMinion() {
        Scenario s = Scenario.table("Anna", "Bob");
        int lolita = s.ready("Anna", "Lolita Houston", 5);
        s.hand("Anna", "Kraken's Kiss");
        int tamoszius = s.ready("Bob", "Tamoszius", 3);
        s.turn("Anna", Phase.MINION).run("Anna: Lolita Houston bleeds Bob", "Bob: Tamoszius blocks",
                "Anna: Kraken's Kiss [VIC]", "Anna: use an optional press", "Anna: Kraken's Kiss: steal");
        assertEquals(0, s.c(tamoszius).counters, "3, less the 2 damage, less the 1 stolen: " + log(s) + asked(s));
        assertEquals(5 - 1 - 1 + 1 - 1, s.c(lolita).counters, "the card's blood, two hand strikes, the steal: " + log(s));
    }

    /** Tariq's -4 capacity applies as he becomes controlled, so his excess blood drains as he comes in (ANK 20190522). */
    @Test
    void tariqLosesCapacityAsHeIsControlled() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Tamoszius", 3);
        int tariq = s.card("Anna", "Tariq, The Silent", Zone.UNCONTROLLED);
        s.c(tariq).counters = 7;
        s.turn("Anna", Phase.INFLUENCE).run("Anna: move Tariq, The Silent to the ready region");
        assertEquals(Zone.READY, s.c(tariq).zone(), log(s) + asked(s));
        assertEquals(3, s.c(tariq).counters, "capacity 3 once controlled: " + log(s));
    }

    /** Ambrosio's surcharge is for other Methuselahs' actions: his own Methuselah's action at him is undirected (LSJ 20030214-2). */
    @Test
    void ambrosioCostsNothingToHisOwnMethuselah() {
        Scenario s = Scenario.table("Anna", "Bob", "Cara");
        s.ready("Anna", "Aisha", 3);
        int ambrosio = s.ready("Anna", "Ambrosio Luis Monçada, Plenipotentiary", 10);
        s.hand("Anna", "Temptation");
        int pool = s.pool("Anna");
        s.turn("Anna", Phase.MINION).run("Anna: Aisha plays Temptation [ser]", "Anna: Anna", "Anna: Ambrosio");
        assertTrue(s.c(ambrosio).attached.stream().anyMatch(c -> s.g.name(c).equals("Temptation")), log(s) + asked(s));
        assertEquals(pool, s.pool("Anna"), "no additional pool: " + log(s));
    }

    /** Lunatic Eruption's minion that entered combat and unlocks may take any other action (LSJ 20090226). */
    @Test
    void lunaticEruptionFreeAfterItsCombat() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Dolphin Black", 6);
        int caliban = s.ready("Bob", "Caliban", 6);
        s.on("Anna", "Lunatic Eruption", caliban);
        s.turn("Bob", Phase.MINION).run();
        String forced = s.pending().options().stream().filter(o -> o.id().startsWith("useact:")).findFirst().orElseThrow().id();
        s.answer("Bob: " + forced);
        s.run("Bob: Anna", "Bob: Dolphin Black");
        assertTrue(s.g.log().stream().anyMatch(l -> l.contains("combat: Caliban and Dolphin Black")), log(s) + asked(s));
        s.c(caliban).locked = false;
        s.turn("Bob", Phase.MINION, s.g.turnNumber).run();
        assertTrue(s.labels().contains("Caliban bleeds Anna"), s.labels() + log(s));
    }

    /** Waste Management Operation into an empty library, the hand short: the card is drawn at once (ANK 20211201). */
    @Test
    void wasteManagementDrawsAtOnce() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Tamoszius", 3);
        s.card("Anna", "Waste Management Operation", Zone.IN_PLAY);
        int heap = s.card("Anna", "Kine Resources Contested", Zone.ASH_HEAP);
        s.hand("Anna", "Bonding", "Bonding", "Bonding", "Bonding", "Bonding", "Bonding");
        s.g.handRule = true;
        s.turn("Anna", Phase.DISCARD).run("Anna: use Waste Management Operation \"recycle\"", "Anna: Kine Resources Contested");
        assertEquals(Zone.HAND, s.c(heap).zone(), log(s) + asked(s));
        assertEquals(7, s.g.player(s.seat("Anna")).zone(Zone.HAND).size(), log(s));
    }

    /**
     * Thanks for the Donation with a prey who can't afford the contest: the prey pays what they have and is ousted, and
     * the card is still yielded (RTR 20010711).
     */
    @Test
    void thanksForTheDonationOustsAPoorPrey() {
        Scenario s = Scenario.table("Anna", "Bob", "Cara");
        s.ready("Anna", "Tamoszius", 3);
        s.ready("Bob", "Ayelech", 3);
        s.ready("Cara", "Democritus", 3); // the contest costs Anna 2 pool
        int annas = s.card("Anna", "Dreams of the Sphinx", Zone.HAND);
        s.card("Cara", "Dreams of the Sphinx", Zone.IN_PLAY);
        s.turn("Anna", Phase.MASTER).run("Anna: play Dreams of the Sphinx");
        assertEquals(Zone.CONTESTED, s.c(annas).zone(), log(s) + asked(s));
        int thanks = s.card("Anna", "Thanks for the Donation", Zone.IN_PLAY);
        s.c(thanks).marked = annas;
        s.pool("Bob", 1);
        s.turn("Anna", Phase.UNLOCK, s.g.turnNumber + 3).run("Anna: Bob pays the 1 pool they have");
        assertTrue(s.g.player(s.seat("Bob")).ousted, "Bob is ousted: " + log(s) + asked(s));
        assertEquals(Zone.ASH_HEAP, s.c(annas).zone(), "and Anna still yields: " + log(s));
    }

    /**
     * Blessing of Chaos: once its vampire has attempted to block, the acting vampire can't play Dementation action
     * modifiers for the rest of the action, even though the block failed (LSJ 20080818).
     */
    @Test
    void blessingOfChaosFromTheFailedAttempt() {
        for (boolean blessed : new boolean[] {true, false}) {
            Scenario s = Scenario.table("Anna", "Bob");
            s.ready("Anna", "Adelaide Davis", 5);
            s.hand("Anna", "Lost in Crowds", "Confusion");
            int kathy = s.ready("Bob", "Kathy Glens", 4);
            if (blessed) {
                s.on("Bob", "Blessing of Chaos", kathy);
            }
            s.turn("Anna", Phase.MINION).run("Anna: Adelaide Davis bleeds Bob", "Bob: Kathy Glens blocks",
                    "Anna: play Lost in Crowds [obf]");
            assertTrue(s.g.log().stream().anyMatch(l -> l.contains("fails to block")), log(s) + asked(s));
            int attempt = -1;
            for (int i = 0; i < s.asked.size(); i++) {
                if (s.asked.get(i).kind().equals("action.block")) {
                    attempt = i;
                }
            }
            boolean confusion = false;
            for (int i = attempt + 1; i < s.asked.size(); i++) {
                Question q = s.asked.get(i);
                confusion |= q.seat() == s.seat("Anna") && q.options().stream().anyMatch(o -> o.label().contains("Confusion"));
            }
            assertEquals(!blessed, confusion, "blessed " + blessed + ": " + asked(s));
        }
    }

    /** Blood of Acid reflects only the damage the opposing minion inflicts: a Wolf Companion's bite is not counted (RTR 19970630). */
    @Test
    void bloodOfAcidCountsNoEnvironmentalDamage() {
        Scenario s = Scenario.table("Anna", "Bob");
        int hector = s.ready("Anna", "Hector Sosa", 4);
        s.on("Anna", "Wolf Companion", hector);
        s.ready("Bob", "Lolita Houston", 6);
        s.hand("Bob", "Blood of Acid");
        s.turn("Anna", Phase.MINION).run("Anna: Hector Sosa bleeds Bob", "Bob: Lolita Houston blocks",
                "Bob: play Blood of Acid [vic]");
        assertTrue(s.g.log().stream().anyMatch(l -> l.contains("Blood of Acid")), log(s) + asked(s));
        assertEquals(4 - 1 - 1, s.c(hector).counters, "the hand strike and 1 reflected, not the bite's: " + log(s));
    }

    /** Horrid Reality burns the weapon found if the vampire doesn't meet its requirements (RTR 20010711). */
    @Test
    void horridRealityBurnsAWeaponItCannotUse() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Timothy Crowley", 3);
        int salbatore = s.ready("Bob", "Salbatore Bokkengro", 4);
        s.library("Bob", "Kevlar Vest", "Sword of Nuln", ".44 Magnum");
        s.hand("Bob", "Horrid Reality");
        s.turn("Anna", Phase.MINION).run("Anna: Timothy Crowley bleeds Bob", "Bob: Salbatore Bokkengro blocks",
                "Bob: play Horrid Reality [chi] with Salbatore Bokkengro");
        int sword = ArikaTurboTest.find(s, "Sword of Nuln");
        assertEquals(Zone.ASH_HEAP, s.c(sword).zone(), "a Tremere's sword, burned: " + log(s) + asked(s));
        assertEquals(Zone.LIBRARY, s.c(ArikaTurboTest.find(s, ".44 Magnum")).zone(), "not the next weapon: " + log(s));
        assertTrue(s.c(salbatore).attached.isEmpty(), log(s));
    }

    /** The card a minion takes back with its action is named as the action is announced, before any block (LSJ 20010627). */
    @Test
    void retrievedCardNamedAsTheActionIsAnnounced() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Patrizia Giovanni, Collector of Secrets", 4);
        s.card("Anna", "Faithful Servant", Zone.ASH_HEAP);
        s.ready("Bob", "Kathy Glens", 4);
        s.turn("Anna", Phase.MINION).run("Anna: Patrizia Giovanni, Collector of Secrets action: employ from the ash heap",
                "Anna: Faithful Servant");
        assertTrue(firstIndex(s, "action.block") < Integer.MAX_VALUE
                && firstIndex(s, "action.target") < firstIndex(s, "action.block"),
                asked(s));

        Scenario t = Scenario.table("Anna", "Bob");
        t.ready("Anna", "Pochtli", 4);
        t.card("Anna", "Kine Resources Contested", Zone.ASH_HEAP);
        t.hand("Anna", "Whispers from the Dead");
        t.ready("Bob", "Kathy Glens", 4);
        t.turn("Anna", Phase.MINION).run("Anna: Pochtli plays Whispers from the Dead [NEC]", "Anna: Kine Resources Contested");
        assertTrue(firstIndex(t, "action.block") < Integer.MAX_VALUE
                && firstIndex(t, "action.target") < firstIndex(t, "action.block"),
                asked(t));
    }

    private static int firstIndex(Scenario s, String kind) {
        for (int i = 0; i < s.asked.size(); i++) {
            if (s.asked.get(i).kind().equals(kind)) {
                return i;
            }
        }
        return Integer.MAX_VALUE;
    }

    /** Guard Dogs [ANI]: the maneuver is for the block's combat, not a combat queued after it (LSJ 20010813). */
    @Test
    void guardDogsNotInAQueuedCombat() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Anneke", 6);
        int angus = s.ready("Bob", "Angus the Unruled", 6);
        s.c(angus).locked = true;
        s.hand("Anna", "Psyche!");
        s.hand("Bob", "Guard Dogs");
        s.turn("Anna", Phase.MINION).run();
        JyhadLibraryTest.until(s, "Anna: Anneke bleeds Bob");
        JyhadLibraryTest.until(s, "Bob: Guard Dogs [ANI]");
        JyhadLibraryTest.until(s, "Bob: Angus the Unruled blocks");
        JyhadLibraryTest.until(s, "Anna: Psyche! [CEL]");
        assertFalse(JyhadLibraryTest.offeredBetween(s, "Bob", "optional maneuver", "the queued combat begins", null), log(s));
        assertTrue(s.g.log().contains("the queued combat begins"), log(s));
    }

    /** Forced Awakening: a vampire that blocked burns no blood, even when the action goes on as if unblocked (LSJ 20070417). */
    @Test
    void forcedAwakeningNoBloodAfterABlockContinued() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Angus the Unruled", 6);
        s.hand("Anna", "Form of Mist");
        int corine = s.ready("Bob", "Corine Marcón", 4);
        s.c(corine).locked = true;
        s.hand("Bob", "Forced Awakening");
        s.turn("Anna", Phase.MINION).run();
        JyhadLibraryTest.until(s, "Anna: Angus the Unruled bleeds Bob");
        JyhadLibraryTest.until(s, "Bob: play Forced Awakening with Corine Marcón");
        JyhadLibraryTest.until(s, "Bob: Corine Marcón blocks");
        JyhadLibraryTest.until(s, "Anna: Form of Mist [PRO]");
        JyhadLibraryTest.until(s, "Anna: yes");
        s.run();
        assertTrue(s.g.log().contains("Angus the Unruled's action continues as if unblocked"), log(s));
        assertFalse(log(s).contains("Corine Marcón burns 1 blood"), log(s));
    }

    /** Forced Awakening played after a block the action went on from: that block doesn't count (ANK 20230319). */
    @Test
    void forcedAwakeningIgnoresAnEarlierBlock() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Angus the Unruled", 6);
        s.hand("Anna", "Form of Mist");
        s.ready("Bob", "Corine Marcón", 4);
        s.hand("Bob", "Forced Awakening");
        s.turn("Anna", Phase.MINION).run();
        JyhadLibraryTest.until(s, "Anna: Angus the Unruled bleeds Bob");
        JyhadLibraryTest.until(s, "Bob: Corine Marcón blocks");
        JyhadLibraryTest.until(s, "Anna: Form of Mist [PRO]");
        JyhadLibraryTest.until(s, "Anna: yes");
        JyhadLibraryTest.until(s, "Bob: play Forced Awakening with Corine Marcón");
        s.run();
        assertTrue(log(s).contains("Corine Marcón burns 1 blood"), log(s));
    }

    /** Goth Band: the counter moved becomes the kind of counter the new card uses, here blood on Wasserschloss Anif (RTR 19970306). */
    @Test
    void gothBandMovesACounterAsTheNewCardsKind() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Goth Band", 2);
        int anif = s.card("Anna", "Wasserschloss Anif, Austria", Zone.IN_PLAY);
        s.c(anif).counters = 1;
        int carnival = s.card("Bob", "Ravnos Carnival", Zone.IN_PLAY);
        s.c(carnival).counters = 2;
        s.turn("Anna", Phase.MINION).run();
        JyhadLibraryTest.until(s, "Anna: Goth Band action: move counter");
        s.run("Anna: Bob", "Anna: Ravnos Carnival", "Anna: Wasserschloss Anif, Austria");
        assertEquals(1, s.c(carnival).counters, log(s) + asked(s));
        assertEquals(2, s.c(anif).counters, "a blood more on the location: " + log(s));
    }

    /** Goth Band can't move a counter from a card its Methuselah controls (RTR 19980707). */
    @Test
    void gothBandNotFromYourOwnCard() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Goth Band", 2);
        int anif = s.card("Anna", "Wasserschloss Anif, Austria", Zone.IN_PLAY);
        s.c(anif).counters = 1;
        int carnival = s.card("Anna", "Ravnos Carnival", Zone.IN_PLAY);
        s.c(carnival).counters = 2;
        s.turn("Anna", Phase.MINION).run();
        assertFalse(offered(s, "Anna", "move counter"), asked(s));
    }

    /** Wooden Stake moved to a vampire that can't have equipment is burned, and the vampire still doesn't unlock (LSJ 19980831). */
    @Test
    void woodenStakeOnAVampireWithoutEquipment() {
        Scenario s = Scenario.table("Anna", "Bob");
        int beast = s.ready("Anna", "Beast, The Leatherface of Detroit", 5);
        int bianca = s.ready("Bob", "Bianca", 4);
        int stake = s.on("Bob", "Wooden Stake", bianca);
        s.turn("Anna", Phase.MINION).run("Anna: Beast, The Leatherface of Detroit bleeds Bob", "Bob: Bianca blocks",
                "Bob: Wooden Stake: strength damage");
        assertEquals(Zone.TORPOR, s.c(beast).zone(), log(s));
        assertEquals(Zone.ASH_HEAP, s.c(stake).zone(), log(s));
        assertTrue(Statics.has(s.g, "does_not_unlock", beast), log(s));
    }

    /** Rowan Ring moved to a vampire that can't have equipment is burned, and the vampire still doesn't unlock (LSJ 19980831). */
    @Test
    void rowanRingOnAVampireWithoutEquipment() {
        Scenario s = Scenario.table("Anna", "Bob");
        int beast = s.ready("Anna", "Beast, The Leatherface of Detroit", 5);
        int hector = s.ready("Bob", "Hector Sosa", 4);
        int ring = s.on("Bob", "Rowan Ring", hector);
        s.turn("Anna", Phase.MINION).run("Anna: Beast, The Leatherface of Detroit bleeds Bob", "Bob: Hector Sosa blocks",
                "Bob: Rowan Ring", "Bob: Beast, The Leatherface of Detroit");
        assertEquals(Zone.TORPOR, s.c(beast).zone(), log(s));
        assertEquals(Zone.ASH_HEAP, s.c(ring).zone(), log(s));
        assertTrue(Statics.has(s.g, "does_not_unlock", beast), log(s));
    }

    /** Succulent Vitae needs a hunt about to succeed: after Foul Blood's -1 the hunt gains nothing, so it is no use (LSJ 20050720-2). */
    @Test
    void succulentVitaeNotAfterFoulBlood() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Harika Guljan", 1);
        s.hand("Anna", "Succulent Vitae");
        s.ready("Bob", "Kamau Jafari", 6);
        s.hand("Bob", "Foul Blood");
        s.turn("Anna", Phase.MINION).run();
        JyhadLibraryTest.until(s, "Anna: Harika Guljan hunts");
        JyhadLibraryTest.until(s, "Bob: Foul Blood [QUI]");
        assertFalse(JyhadLibraryTest.offeredBetween(s, "Anna", "play Succulent Vitae", "Foul Blood", null), asked(s) + log(s));

        Scenario t = Scenario.table("Anna", "Bob");
        t.ready("Anna", "Harika Guljan", 1);
        t.hand("Anna", "Succulent Vitae");
        t.ready("Bob", "Kamau Jafari", 6);
        t.turn("Anna", Phase.MINION).run("Anna: Harika Guljan hunts");
        assertTrue(offered(t, "Anna", "play Succulent Vitae"), asked(t) + log(t));
    }

    /** Terror Frenzy [ANI] also raises the cost of a combat card played at the end of a round (ANK 20180910-3). */
    @Test
    void terrorFrenzyRaisesTasteOfVitae() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Lisé", 6);
        int kathy = s.ready("Bob", "Kathy Glens", 5);
        s.hand("Anna", "Terror Frenzy");
        s.hand("Bob", "Taste of Vitae");
        s.turn("Anna", Phase.MINION).run("Anna: Lisé bleeds Bob", "Bob: Kathy Glens blocks",
                "Anna: play Terror Frenzy [ANI] with Lisé", "Bob: play Taste of Vitae");
        assertTrue(log(s).contains("Taste of Vitae"), log(s) + asked(s));
        assertEquals(5 - 1 - 1 + 1, s.c(kathy).counters, "the hand strike, Terror Frenzy's +1, Lisé's lost blood: " + log(s));
    }

    /** Target Vitals cancelled as it is played: its blood cost from Terror Frenzy [ANI] is still paid (PIB 20121031). */
    @Test
    void targetVitalsCancelledPaysTerrorFrenzy() {
        Scenario s = Scenario.table("Anna", "Bob");
        int kathy = s.ready("Anna", "Kathy Glens", 5);
        s.ready("Bob", "Lisé", 6);
        s.hand("Anna", "Target Vitals");
        s.hand("Bob", "Terror Frenzy", "Rego Motum", "Hidden Strength");
        s.turn("Anna", Phase.MINION).run("Anna: Kathy Glens bleeds Bob", "Bob: Lisé blocks",
                "Bob: play Terror Frenzy [ANI] with Lisé", "Anna: Target Vitals", "Bob: to cancel Target Vitals");
        assertTrue(log(s).contains("Target Vitals is cancelled"), log(s) + asked(s));
        assertEquals(5 - 1 - 1, s.c(kathy).counters, "Terror Frenzy's +1 on the cancelled card, Lisé's hand strike: " + log(s));
    }

    /** Kraken's Kiss counts only the damage taken after it was played (LSJ 20010610). */
    @Test
    void krakensKissIgnoresEarlierDamage() {
        Scenario s = Scenario.table("Anna", "Bob");
        int lolita = s.ready("Anna", "Lolita Houston", 8);
        s.hand("Anna", "Kraken's Kiss");
        int kathy = s.ready("Bob", "Kathy Glens", 5);
        s.on("Bob", ".44 Magnum", kathy);
        s.hand("Bob", "Resist Earth's Grasp");
        s.turn("Anna", Phase.MINION).run("Anna: Lolita Houston bleeds Bob", "Bob: Kathy Glens blocks",
                "Bob: .44 Magnum: 2R damage", "Bob: play Resist Earth's Grasp [cel] with Kathy Glens", "Bob: press",
                "Anna: Kraken's Kiss [vic]", "Bob: .44 Magnum: 2R damage");
        assertTrue(log(s).contains("Kraken's Kiss"), log(s) + asked(s));
        assertEquals(Zone.READY, s.c(lolita).zone(), "4 damage this combat, 2 since Kraken's Kiss: " + log(s));
    }

    /** King of the Mountain [FOR]'s reflected damage is environmental: not inflicted by its vampire, so no Disarm (RTR 19970630). */
    @Test
    void kingOfTheMountainDamageIsEnvironmental() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Lisé", 6);
        int kathy = s.ready("Bob", "Kathy Glens", 5);
        s.hand("Anna", "King of the Mountain", "Disarm");
        s.turn("Anna", Phase.MINION).run("Anna: Lisé bleeds Bob", "Bob: Kathy Glens blocks",
                "Anna: play King of the Mountain [FOR] with Lisé");
        assertTrue(log(s).contains("King of the Mountain"), log(s) + asked(s));
        assertEquals(5 - 2, s.c(kathy).counters, "the hand strike and the reflected point: " + log(s));
        assertFalse(offered(s, "Anna", "Disarm"), "1 to 1 by the minions: " + log(s) + asked(s));
    }

    /** Escaped Mental Patient's burn after his strike can't be saved: he isn't burned in combat, so no Left for Dead (LSJ 20070507). */
    @Test
    void escapedMentalPatientNotSavedByLeftForDead() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Kathy Glens", 5);
        int patient = s.ready("Bob", "Escaped Mental Patient", 1);
        s.hand("Bob", "Left for Dead");
        s.turn("Anna", Phase.MINION).run("Anna: Kathy Glens bleeds Bob", "Bob: Escaped Mental Patient blocks",
                "Bob: Escaped Mental Patient: hand strike");
        assertEquals(Zone.ASH_HEAP, s.c(patient).zone(), log(s) + asked(s));
        assertFalse(log(s).contains("Left for Dead"), log(s));
    }

    /** FBI Special Affairs Division counts Escaped Mental Patient burning himself after combat with an acting vampire (LSJ 20100527). */
    @Test
    void fbiCountsEscapedMentalPatient() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Kathy Glens", 8);
        int patient = s.ready("Bob", "Escaped Mental Patient", 1);
        int fbi = s.card("Bob", "FBI Special Affairs Division", Zone.IN_PLAY);
        s.turn("Anna", Phase.MINION).run("Anna: Kathy Glens bleeds Bob", "Bob: Escaped Mental Patient blocks",
                "Bob: Escaped Mental Patient: hand strike", "Anna: resolve FBI Special Affairs Division");
        assertEquals(Zone.ASH_HEAP, s.c(patient).zone(), log(s) + asked(s));
        assertEquals(1, s.c(fbi).counters(), log(s));
        assertTrue(log(s).indexOf("Kathy Glens takes 2 unpreventable damage") > log(s).indexOf("combat ends"), log(s));
    }

    /** Dominique: a location costing X blood takes X vandal counters to burn (LSJ 20001118). */
    @Test
    void dominiqueCountsABloodCost() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Dominique", 7);
        int trevon = s.ready("Bob", "Trevon Parker", 4);
        int ankara = s.on("Bob", "Ankara Citadel, Turkey, The", trevon);
        s.turn("Anna", Phase.MINION).run("Anna: Dominique action: vandalize", "Anna: Bob", "Anna: Ankara Citadel, Turkey, The");
        assertEquals(1, s.c(ankara).kinds.getOrDefault("vandal", 0), log(s) + asked(s));
        assertEquals(trevon, s.c(ankara).host(), "2 blood: not burned with 1 counter: " + log(s));

        s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Dominique", 7);
        trevon = s.ready("Bob", "Trevon Parker", 4);
        ankara = s.on("Bob", "Ankara Citadel, Turkey, The", trevon);
        s.c(ankara).kinds.put("vandal", 1);
        s.turn("Anna", Phase.MINION).run("Anna: Dominique action: vandalize", "Anna: Bob", "Anna: Ankara Citadel, Turkey, The");
        assertEquals(Zone.ASH_HEAP, s.c(ankara).zone(), "burned with 2: " + log(s) + asked(s));
    }

    /** Escaped Mental Patient making a plain hand strike is not burned after combat: only his own strike burns him (LSJ 20001127-2). */
    @Test
    void escapedMentalPatientPlainHandStrike() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Kathy Glens", 5);
        int patient = s.ready("Bob", "Escaped Mental Patient", 3);
        s.turn("Anna", Phase.MINION).run("Anna: Kathy Glens bleeds Bob", "Bob: Escaped Mental Patient blocks", "Bob: hand strike");
        assertTrue(log(s).contains("combat ends"), log(s) + asked(s));
        assertEquals(Zone.READY, s.c(patient).zone(), log(s));
    }

    /** Garrote's burn is not part of its strike: a dodged Garrote still burns a vampire going to torpor from other damage (ANK 20210612). */
    @Test
    void garroteAfterADodge() {
        Scenario s = Scenario.table("Anna", "Bob");
        int lise = s.ready("Anna", "Lisé", 6);
        s.on("Anna", "Garrote", lise);
        s.hand("Anna", "Carrion Crows");
        int kathy = s.ready("Bob", "Kathy Glens", 0);
        s.hand("Bob", "Dodge");
        s.turn("Anna", Phase.MINION).run("Anna: Lisé bleeds Bob", "Bob: Kathy Glens blocks",
                "Anna: play Carrion Crows [ani] with Lisé", "Anna: Garrote: strength damage", "Bob: strike with Dodge",
                "Anna: use Garrote \"burn\"");
        assertEquals(Zone.ASH_HEAP, s.c(kathy).zone(), log(s) + asked(s));
    }

    /** Spiridonas's bleed is used as an action modifier: after the blocks are declined too (SFC 19960819). */
    @Test
    void spiridonasAfterBlocksDeclined() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Spiridonas", 9);
        s.ready("Bob", "Kathy Glens", 5);
        int pool = s.pool("Bob");
        s.turn("Anna", Phase.MINION).run("Anna: Spiridonas bleeds Bob", "Bob: no block", "Anna: use Spiridonas \"+1 bleed\"");
        assertEquals(pool - 2, s.pool("Bob"), log(s) + asked(s));
    }

    /** Marciana Giovanni: the vampire she chooses may burn 1 blood for +1 intercept for the action (LSJ 20100604-2). */
    @Test
    void marcianaGivesInterceptForTheAction() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Lisé", 6);
        s.ready("Bob", "Marciana Giovanni, Investigator", 2);
        int kathy = s.ready("Bob", "Kathy Glens", 5);
        s.turn("Anna", Phase.MINION).run("Anna: Lisé hunts", "Bob: use Marciana Giovanni, Investigator \"intercept\"",
                "Bob: Kathy Glens", "Bob: yes", "Bob: Kathy Glens blocks");
        assertTrue(log(s).contains("Lisé is blocked by Kathy Glens"), log(s) + asked(s));
        assertEquals(5 - 1 - 1, s.c(kathy).counters, "Marciana's blood, Lisé's hand strike: " + log(s));
    }

    /** Shambling Hordes's damage is set as strike resolution begins, before an opposing steal takes its life (LSJ 20030307). */
    @Test
    void shamblingHordesDamageBeforeASteal() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Shambling Hordes", 3);
        int spiridonas = s.ready("Bob", "Spiridonas", 5);
        s.hand("Bob", "Theft of Vitae");
        s.turn("Anna", Phase.MINION).run("Anna: Shambling Hordes action: enter combat", "Anna: Spiridonas",
                "Bob: strike with Theft of Vitae [THA]");
        assertTrue(log(s).contains("Theft of Vitae"), log(s) + asked(s));
        assertEquals(5 + 2 - 3, s.c(spiridonas).counters, "3 damage from 3 life, the steal after: " + log(s));
    }

    /** A locked prince's "unlock and attempt to block" against Ambush: the block still happens, and its combat (LSJ 20090514). */
    @Test
    void ambushBlockedByAnUnlockedTarget() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Kathy Glens", 5);
        int spiridonas = s.ready("Bob", "Spiridonas", 9);
        s.c(spiridonas).locked = true;
        s.hand("Anna", "Ambush");
        s.hand("Bob", "Second Tradition: Domain");
        s.turn("Anna", Phase.MINION).run("Anna: Kathy Glens plays Ambush", "Anna: Bob", "Anna: Spiridonas",
                "Bob: play Second Tradition: Domain \"unlock and block\" with Spiridonas");
        assertTrue(log(s).contains("Kathy Glens is blocked by Spiridonas"), log(s) + asked(s));
        assertTrue(log(s).contains("combat: Kathy Glens and Spiridonas"), log(s));
    }

    /** Arson is not replaced when blocked until the action ends, after its combat (LSJ 20001120). */
    @Test
    void arsonReplacedAfterTheCombat() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Kathy Glens", 5);
        int trevon = s.ready("Bob", "Trevon Parker", 4);
        s.on("Bob", "Ankara Citadel, Turkey, The", trevon);
        s.hand("Anna", "Arson");
        s.library("Anna", "Dodge");
        s.turn("Anna", Phase.MINION).run("Anna: Kathy Glens plays Arson", "Anna: Bob", "Anna: Ankara Citadel, Turkey, The",
                "Bob: Trevon Parker blocks");
        assertTrue(log(s).contains("combat ends"), log(s) + asked(s));
        assertFalse(offered(s, "Anna", "Dodge"), "not drawn during the combat: " + asked(s));
        assertTrue(s.g.player(s.seat("Anna")).zone(Zone.HAND).stream().anyMatch(c -> s.g.name(c).equals("Dodge")), "drawn after: " + log(s));
    }

    /** Blood Rage [THA]: the +1 of the hand strike is no more preventable by Fortitude cards than the rest (TOM 19960225). */
    @Test
    void bloodRageBonusNotPreventedByFortitude() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Spiridonas", 9);
        int lise = s.ready("Bob", "Lisé", 6);
        s.hand("Anna", "Blood Rage");
        s.hand("Bob", "Hidden Strength");
        s.turn("Anna", Phase.MINION).run("Anna: Spiridonas bleeds Bob", "Bob: Lisé blocks", "Anna: strike with Blood Rage [THA]");
        assertTrue(log(s).contains("Blood Rage"), log(s) + asked(s));
        assertFalse(offered(s, "Bob", "Hidden Strength"), asked(s));
        assertEquals(6 - 2, s.c(lise).counters, log(s));
    }

    /** Blood of Acid's damage is environmental: Nephandus doesn't reduce it as a damaging effect of the opposing minion (RTR 19970630). */
    @Test
    void bloodOfAcidDamageIsEnvironmental() {
        Scenario s = Scenario.table("Anna", "Bob");
        int nephandus = s.ready("Anna", "Nephandus", 2);
        s.ready("Bob", "Lolita Houston", 4);
        s.hand("Bob", "Blood of Acid");
        s.turn("Anna", Phase.MINION).run("Anna: Nephandus bleeds Bob", "Bob: Lolita Houston blocks",
                "Bob: play Blood of Acid [vic] with Lolita Houston", "Anna: Nephandus: 1R damage");
        assertTrue(log(s).contains("Blood of Acid"), log(s) + asked(s));
        assertEquals(2 - 1, s.c(nephandus).counters, "the hand strike reduced to 0, the acid's 1 not: " + log(s));
    }

    /** Watenda cancels only cards played by the minion in combat with him (ANK 20221021). */
    @Test
    void watendaOnlyInHisOwnCombat() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Spiridonas", 9);
        s.ready("Bob", "Watenda", 3);
        s.ready("Bob", "Kathy Glens", 5);
        s.hand("Anna", "Theft of Vitae");
        s.turn("Anna", Phase.MINION).run("Anna: Spiridonas bleeds Bob", "Bob: Kathy Glens blocks",
                "Anna: strike with Theft of Vitae [tha]");
        assertTrue(log(s).contains("Theft of Vitae"), log(s) + asked(s));
        assertFalse(offered(s, "Bob", "use Watenda"), asked(s));
    }

    /** Watenda pays the card's cost as it is for the opposing minion: nothing for a card Dragos plays free (LSJ 20091124). */
    @Test
    void watendaPaysTheModifiedCost() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Dragos", 7);
        int watenda = s.ready("Bob", "Watenda", 3);
        s.hand("Anna", "Terror Frenzy");
        s.turn("Anna", Phase.MINION).run("Anna: Dragos bleeds Bob", "Bob: Watenda blocks",
                "Anna: play Terror Frenzy [ani] with Dragos", "Bob: use Watenda \"cancel\"");
        assertTrue(log(s).contains("Terror Frenzy is cancelled"), log(s) + asked(s));
        assertEquals(3 - 1, s.c(watenda).counters, "no blood for the cancel, 1 to mend Dragos's hand strike: " + log(s));
    }

    /** Infernal Pursuit [CEL] cancelled as it is played: no effect, a single replacement (LSJ 20021022). */
    @Test
    void infernalPursuitCancelledDrawsOne() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Felicia Mostrom", 5);
        s.ready("Bob", "Watenda", 3);
        s.hand("Anna", "Infernal Pursuit");
        s.library("Anna", "Dodge", "Majesty", "Theft of Vitae");
        s.turn("Anna", Phase.MINION).run("Anna: Felicia Mostrom bleeds Bob", "Bob: Watenda blocks",
                "Anna: play Infernal Pursuit [CEL] with Felicia Mostrom", "Bob: use Watenda \"cancel\"");
        assertTrue(log(s).contains("Infernal Pursuit is cancelled"), log(s) + asked(s));
        assertEquals(1, s.g.player(s.seat("Anna")).zone(Zone.HAND).size(), log(s));
    }

    /** Pounce: the opposing minion, unable to strike, can still (uselessly) gain additional strikes (LSJ 19970814-2). */
    @Test
    void pounceOpponentStillGainsAdditionalStrikes() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Ferox, The Rock Lord", 7);
        s.hand("Anna", "Pounce");
        s.ready("Bob", "Desiree Narayan, Anarch Historian", 6);
        s.hand("Bob", "Hell-for-Leather");
        s.turn("Anna", Phase.MINION).run("Anna: Ferox, The Rock Lord bleeds Bob", "Bob: Desiree Narayan, Anarch Historian blocks",
                "Anna: strike with Pounce");
        assertTrue(log(s).contains("Pounce"), log(s) + asked(s));
        assertTrue(offered(s, "Bob", "Hell-for-Leather [cel]"), asked(s));
    }

    /** Domain of Evernight [tem] makes the combat's damage aggravated, not Catatonic Fear [PRE]'s after it (LSJ 20020314). */
    @Test
    void domainOfEvernightNotAfterCombat() {
        Scenario s = Scenario.table("Anna", "Bob");
        int synesios = s.ready("Anna", "Synesios", 8);
        s.hand("Anna", "Domain of Evernight");
        s.ready("Bob", "Kathy Glens", 5);
        s.hand("Bob", "Catatonic Fear");
        s.turn("Anna", Phase.MINION).run("Anna: Synesios bleeds Bob", "Anna: play Domain of Evernight [tem] with Synesios",
                "Bob: Kathy Glens blocks", "Bob: strike with Catatonic Fear [PRE]");
        assertTrue(log(s).contains("Catatonic Fear"), log(s) + asked(s));
        assertEquals(Zone.READY, s.c(synesios).zone(), "a normal point, mended: " + log(s));
        assertEquals(8 - 1, s.c(synesios).counters, log(s));
    }

    /** Draught of the Soul as a combat card: a vampire burned in combat was burned by its opponent (LSJ 20090922). */
    @Test
    void draughtOfTheSoulAfterABurnInCombat() {
        Scenario s = Scenario.table("Anna", "Bob");
        int kamau = s.ready("Anna", "Kamau Jafari", 4);
        s.on("Anna", "Flamethrower", kamau);
        s.hand("Anna", "Draught of the Soul");
        int kathy = s.ready("Bob", "Kathy Glens", 0);
        s.turn("Anna", Phase.MINION).run("Anna: Kamau Jafari bleeds Bob", "Bob: Kathy Glens blocks",
                "Anna: Flamethrower: 2R aggravated damage", "Anna: play Draught of the Soul [qui] with Kamau Jafari");
        assertEquals(Zone.ASH_HEAP, s.c(kathy).zone(), log(s) + asked(s));
        assertTrue(log(s).contains("Draught of the Soul"), log(s) + asked(s));
    }

    /** Nu, The Pillar can unlock during an action of his minion phase, in the polling of his own referendum (LSJ 20020309). */
    @Test
    void nuUnlocksDuringAnAction() {
        Scenario s = Scenario.table("Anna", "Bob");
        int nu = s.ready("Anna", "Nu, The Pillar", 9);
        s.hand("Anna", "Kine Resources Contested");
        s.turn("Anna", Phase.MINION).run("Anna: Nu, The Pillar plays Kine Resources Contested",
                "Anna: 1 point to Bob", "Anna: 1 point to Bob", "Anna: 1 point to Anna", "Anna: 1 point to Bob", "Anna: use Nu, The Pillar \"unlock\"");
        assertFalse(s.c(nu).locked, log(s) + asked(s));
    }

    /** Fragment of the Book of Nod can't be locked to draw in a card's "as played" window, for a cancel (RTR 20040501). */
    @Test
    void fragmentOfTheBookOfNodNotAsACardIsPlayed() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Kathy Glens", 5);
        s.hand("Anna", "Blood Doll");
        s.ready("Bob", "Spiridonas", 9);
        s.card("Bob", "Fragment of the Book of Nod", Zone.IN_PLAY);
        s.hand("Bob", "Sudden Reversal");
        s.turn("Anna", Phase.MASTER).run("Anna: play Blood Doll", "Anna: Kathy Glens");
        assertTrue(s.asked.stream().anyMatch(q -> q.options().stream().anyMatch(o -> o.label().contains("Sudden Reversal"))), log(s) + asked(s));
        assertFalse(s.asked.stream().filter(q -> q.options().stream().anyMatch(o -> o.label().contains("Sudden Reversal")))
                .anyMatch(q -> q.options().stream().anyMatch(o -> o.label().contains("Fragment"))), asked(s));
    }

    /** Blood Brother Ambush: nothing more is played before block resolution, combat begins at once (LSJ 20010806-2). */
    @Test
    void bloodBrotherAmbushCombatAtOnce() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Bronwen", 10);
        s.hand("Anna", "Blood Brother Ambush", "Blood Brother Ambush");
        s.ready("Bob", "Kathy Glens", 5);
        s.turn("Anna", Phase.MINION).run("Anna: Bronwen bleeds Bob", "Bob: Kathy Glens blocks", "Anna: play Blood Brother Ambush with Bronwen");
        assertTrue(log(s).contains("combat:"), log(s) + asked(s));
        assertEquals(1, s.asked.stream().filter(q -> q.options().stream().anyMatch(o -> o.label().startsWith("play Blood Brother Ambush"))).count(), asked(s));
    }

    /** Guard Duty can't unlock its minion to block an action vampires cannot block (Daring the Dawn, LSJ 20010714-2). */
    @Test
    void guardDutyNotAgainstDaringTheDawn() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Lisé", 6);
        s.hand("Anna", "Arson", "Daring the Dawn");
        int kathy = s.ready("Bob", "Kathy Glens", 5);
        s.c(kathy).locked = true;
        int trevon = s.ready("Bob", "Trevon Parker", 4);
        s.c(trevon).locked = true;
        int ankara = s.on("Bob", "Ankara Citadel, Turkey, The", trevon);
        int duty = s.on("Bob", "Guard Duty", kathy);
        s.c(duty).marked = ankara;
        s.turn("Anna", Phase.MINION).run("Anna: Lisé plays Arson", "Anna: Bob", "Anna: Ankara Citadel, Turkey, The",
                "Anna: play Daring the Dawn [for] with Lisé");
        assertTrue(log(s).contains("Daring the Dawn"), log(s) + asked(s));
        assertFalse(offered(s, "Bob", "Guard Duty"), asked(s));

        s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Lisé", 6);
        s.hand("Anna", "Arson");
        kathy = s.ready("Bob", "Kathy Glens", 5);
        s.c(kathy).locked = true;
        trevon = s.ready("Bob", "Trevon Parker", 4);
        s.c(trevon).locked = true;
        ankara = s.on("Bob", "Ankara Citadel, Turkey, The", trevon);
        duty = s.on("Bob", "Guard Duty", kathy);
        s.c(duty).marked = ankara;
        s.turn("Anna", Phase.MINION).run("Anna: Lisé plays Arson", "Anna: Bob", "Anna: Ankara Citadel, Turkey, The");
        assertTrue(offered(s, "Bob", "Guard Duty"), "without it: " + asked(s));
    }

    /** Ecstasy [SER]: the acting Methuselah orders the effects after resolution, Daring the Dawn's damage among them (ANK 20180206). */
    @Test
    void ecstasyOrderedByTheActingMethuselah() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Lisé", 6);
        s.hand("Anna", "Daring the Dawn");
        s.ready("Bob", "Cao Nguyen", 3);
        s.hand("Bob", "Ecstasy");
        s.turn("Anna", Phase.MINION).run("Anna: Lisé bleeds Bob", "Anna: play Daring the Dawn [for] with Lisé",
                "Bob: play Ecstasy [SER] with Cao Nguyen");
        assertTrue(log(s).contains("Ecstasy"), log(s) + asked(s));
        assertTrue(s.asked.stream().filter(q -> q.seat() == s.seat("Anna")).anyMatch(q -> q.options().stream()
                .filter(o -> o.label().startsWith("resolve the effect of")).count() == 2), asked(s));
    }

    /** Skin of the Chameleon [tha] is played as the action is announced, before any other action modifier (ANK 20190425). */
    @Test
    void skinOfTheChameleonBeforeOtherModifiers() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Spiridonas", 9);
        s.hand("Anna", "Skin of the Chameleon", "Conditioning");
        s.turn("Anna", Phase.MINION).run("Anna: Spiridonas bleeds Bob", "Anna: play Conditioning [DOM] with Spiridonas");
        assertTrue(log(s).contains("Conditioning"), log(s) + asked(s));
        assertTrue(offered(s, "Anna", "Skin of the Chameleon [tha]"), "as the action is announced: " + asked(s));
        assertFalse(s.asked.stream().filter(q -> q.options().stream().anyMatch(o -> o.label().contains("Conditioning")))
                .anyMatch(q -> q.options().stream().anyMatch(o -> o.label().contains("Skin of the Chameleon [tha]"))), asked(s));
    }

    /** Malleable Visage: played by a vampire that couldn't take the action, and the acting minion stays the same (LSJ 20011023). */
    @Test
    void malleableVisageKeepsTheActingMinion() {
        Scenario s = Scenario.table("Anna", "Bob");
        int kathy = s.ready("Anna", "Kathy Glens", 5);
        int ana = s.ready("Anna", "Ana Rita Montaña", 5);
        s.hand("Anna", "Intimidation", "Intimidation", "Malleable Visage");
        s.ready("Bob", "Trevon Parker", 4);
        s.turn("Anna", Phase.MINION).run("Anna: Kathy Glens plays Intimidation [PRE]", "Bob: Trevon Parker blocks",
                "Anna: play Malleable Visage [VIC] with Ana Rita Montaña");
        assertTrue(log(s).contains("combat: Ana Rita Montaña and Trevon Parker"), log(s) + asked(s));
        assertFalse(s.c(kathy).locked, log(s));
        assertTrue(s.c(ana).locked || s.c(ana).zone() != Zone.READY, log(s));
        assertTrue(s.asked.stream().skip(3).filter(q -> q.kind().equals("minion.action"))
                .noneMatch(q -> q.options().stream().anyMatch(o -> o.label().startsWith("Kathy Glens plays Intimidation"))), asked(s));
    }

    /** Rigor Mortis [THN]: cancelling a maneuver that comes with a press cancels the press too (ANK 20230114). */
    @Test
    void rigorMortisCancelsTheManeuversPress() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Kathy Glens", 5);
        s.hand("Anna", "Resist Earth's Grasp");
        s.ready("Bob", "George Frederick", 6);
        s.hand("Bob", "Rigor Mortis");
        s.turn("Anna", Phase.MINION).run("Anna: Kathy Glens bleeds Bob", "Bob: George Frederick blocks",
                "Bob: play Rigor Mortis [THN] with George Frederick", "Anna: play Resist Earth's Grasp [cel] with Kathy Glens",
                "Anna: maneuver", "Bob: cancel the maneuver");
        assertTrue(log(s).contains("maneuver is cancelled"), log(s) + asked(s));
        assertFalse(offered(s, "Anna", "use an optional press"), log(s) + asked(s));
    }

    /** Hidden Lurker's new combat drops Form of Mist's continuation as if unblocked (LSJ 19980109). */
    @Test
    void hiddenLurkerDropsFormOfMist() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Mirembe Kabbada", 5);
        s.ready("Anna", "Aaron Bathurst", 4);
        s.hand("Anna", "Form of Mist", "Hidden Lurker");
        s.ready("Bob", "Trevon Parker", 4);
        int pool = s.pool("Bob");
        s.turn("Anna", Phase.MINION).run("Anna: Mirembe Kabbada bleeds Bob", "Bob: Trevon Parker blocks",
                "Anna: strike with Form of Mist [PRO]", "Anna: yes", "Anna: play Hidden Lurker [obf] with Aaron Bathurst");
        assertTrue(log(s).contains("combat: Aaron Bathurst and Trevon Parker"), log(s) + asked(s));
        assertEquals(1, s.asked.stream().filter(q -> q.options().stream().anyMatch(o -> o.label().equals("yes"))).count(), asked(s));
        assertTrue(log(s).contains("no longer continue as if unblocked"), log(s));
        assertEquals(pool, s.pool("Bob"), log(s));
    }

    /** Political Seizure yielded: the location it contested stays with its controller (LSJ 19980223). */
    @Test
    void politicalSeizureYielded() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Aaron Duggan, Cameron's Toady", 2);
        s.hand("Anna", "Political Seizure");
        s.ready("Bob", "Trevon Parker", 4);
        int library = s.card("Bob", "Arcane Library", Zone.IN_PLAY);
        s.turn("Anna", Phase.MASTER).run("Anna: play Political Seizure", "Anna: Arcane Library");
        assertTrue(log(s).contains("Political Seizure"), log(s) + asked(s));
        s.turn("Anna", Phase.UNLOCK).run("Anna: yield");
        assertTrue(log(s).contains("yield"), log(s) + asked(s));
        assertEquals(s.seat("Bob"), s.g.controller(library), log(s));
    }

    /** A True Brujah plays a multi-Discipline card through its other Discipline, unused Celerity aside (LSJ 20050322-2). */
    @Test
    void krassimirPlaysIllegalismWithoutCelerity() {
        Scenario s = Scenario.table("Anna", "Bob");
        int k = s.ready("Anna", "Krassimir", 7);
        s.c(k).sect = "Anarch";
        s.hand("Anna", "Illegalism");
        s.ready("Bob", "Trevon Parker", 4);
        s.turn("Anna", Phase.MINION).run("Anna: Krassimir hunts");
        assertTrue(offered(s, "Anna", "Krassimir plays Illegalism [pre]"), asked(s));
        assertFalse(offered(s, "Anna", "Krassimir plays Illegalism [cel]"), asked(s));
    }

    /** Rewind Time [TEM] with no action: no wake lets a locked vampire play it (PIB 20120808). */
    @Test
    void rewindTimeNotByALockedVampire() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Kathy Glens", 5);
        s.hand("Anna", "Blood Doll");
        int k = s.ready("Bob", "Krassimir", 7);
        s.c(k).locked = true;
        s.hand("Bob", "Rewind Time", "On the Qui Vive");
        s.turn("Anna", Phase.MASTER).run("Anna: play Blood Doll", "Anna: Kathy Glens");
        assertTrue(log(s).contains("Blood Doll"), log(s) + asked(s));
        assertFalse(offered(s, "Bob", "Rewind Time"), asked(s));
        assertFalse(offered(s, "Bob", "On the Qui Vive"), asked(s));

        s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Kathy Glens", 5);
        s.hand("Anna", "Blood Doll");
        s.ready("Bob", "Krassimir", 7);
        s.hand("Bob", "Rewind Time");
        s.turn("Anna", Phase.MASTER).run("Anna: play Blood Doll", "Anna: Kathy Glens");
        assertTrue(offered(s, "Bob", "Rewind Time [TEM]"), "unlocked: " + asked(s));
    }

    /** The Damned's blood burn after a successful bleed is ordered by the acting Methuselah with the other after-resolution effects (ANK 20180206). */
    @Test
    void theDamnedOrderedAfterResolution() {
        Scenario s = Scenario.table("Anna", "Bob");
        int trevon = s.ready("Anna", "Trevon Parker", 4);
        s.on("Anna", "Damned, The", trevon);
        s.ready("Bob", "Cao Nguyen", 3);
        s.hand("Bob", "Ecstasy");
        s.turn("Anna", Phase.MINION).run("Anna: Trevon Parker bleeds Bob", "Bob: play Ecstasy [SER] with Cao Nguyen");
        assertTrue(log(s).contains("Ecstasy"), log(s) + asked(s));
        assertTrue(log(s).contains("Damned"), log(s));
        assertTrue(s.asked.stream().filter(q -> q.seat() == s.seat("Anna")).anyMatch(q -> q.options().stream()
                .filter(o -> o.label().startsWith("resolve the effect of")).count() == 2), asked(s));
    }

    /** Infernal Pursuit [CEL]: a later combat card of the minion cancelled as it is played draws the additional card too (ANK 20191211). */
    @Test
    void infernalPursuitThenACancelledCard() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Felicia Mostrom", 5);
        s.ready("Bob", "Watenda", 3);
        s.hand("Anna", "Infernal Pursuit", "Infernal Pursuit");
        s.library("Anna", "Majesty", "Theft of Vitae", "Blood Doll", "Conditioning", "Bonding", "Deflection");
        s.turn("Anna", Phase.MINION).run("Anna: Felicia Mostrom bleeds Bob", "Bob: Watenda blocks",
                "Anna: play Infernal Pursuit [CEL] with Felicia Mostrom", "Bob: pass",
                "Anna: play Infernal Pursuit [cel] with Felicia Mostrom", "Bob: use Watenda \"cancel\"");
        assertTrue(log(s).contains("Infernal Pursuit is cancelled"), log(s) + asked(s));
        assertTrue(log(s).indexOf("Infernal Pursuit is cancelled") > log(s).indexOf("presses") || !log(s).contains("presses"), log(s));
        assertEquals(4, s.g.player(s.seat("Anna")).zone(Zone.HAND).size(), log(s));
    }

    /** Revelations [aus]: the card the prey draws to replace the discarded one is not seen (LSJ 20100119). */
    @Test
    void revelationsDoesNotSeeTheReplacement() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Kathy Glens", 5);
        s.hand("Anna", "Revelations");
        s.ready("Bob", "Trevon Parker", 4);
        s.hand("Bob", "Dodge", "Majesty");
        s.library("Bob", "Theft of Vitae");
        s.turn("Anna", Phase.MINION).run("Anna: Kathy Glens plays Revelations [aus]", "Anna: Bob", "Anna: Dodge");
        List<Integer> hand = s.g.player(s.seat("Bob")).zone(Zone.HAND);
        assertTrue(log(s).contains("Revelations"), log(s) + asked(s));
        int majesty = hand.stream().filter(c -> s.g.name(c).equals("Majesty")).findFirst().orElseThrow();
        int theft = hand.stream().filter(c -> s.g.name(c).equals("Theft of Vitae")).findFirst().orElseThrow();
        assertTrue(s.g.knows(s.seat("Anna"), majesty), log(s));
        assertFalse(s.g.knows(s.seat("Anna"), theft), log(s));
    }

    /** Gratiano keeps his ballot from his card in the prisci sub-referendum without his title (LSJ 20040519). */
    @Test
    void gratianoBallotWithoutHisTitle() {
        Scenario s = Scenario.table("Anna", "Bob");
        int g = s.ready("Anna", "Gratiano", 8);
        assertEquals(2, s.g.ballots(g));
        s.c(g).printedTitleLost = true;
        assertEquals(1, s.g.ballots(g));
    }

    /** Violet Tremain's capacity reduction comes at the end of combat even after Psyche! (LSJ 20020915). */
    @Test
    void violetTremainAfterPsyche() {
        Scenario s = Scenario.table("Anna", "Bob");
        int felicia = s.ready("Anna", "Felicia Mostrom", 5);
        s.hand("Anna", "Psyche!", "Psyche!");
        s.ready("Bob", "Violet Tremain", 6);
        s.hand("Bob", "Cauldron of Blood");
        s.turn("Anna", Phase.MINION).run("Anna: Felicia Mostrom bleeds Bob", "Bob: Violet Tremain blocks",
                "Anna: play Psyche! [cel] with Felicia Mostrom", "Bob: strike with Cauldron of Blood [tha]",
                "Anna: play Psyche! [CEL] with Felicia Mostrom");
        assertTrue(log(s).contains("Cauldron of Blood"), log(s) + asked(s));
        assertTrue(log(s).contains("Psyche!"), log(s) + asked(s));
        assertEquals(5 - 1, s.g.capacity(felicia), log(s));
    }

    /** Monomancy: the opposing Sabbat vampire may end the combat before range in its first round, and takes the card and -1 bleed. */
    @Test
    void monomancyEndedByTheTarget() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Klaus Konrecht", 8);
        s.hand("Anna", "Monomancy");
        int kij = s.ready("Bob", "Kij Dansky", 8);
        s.turn("Anna", Phase.MINION).run("Anna: Klaus Konrecht plays Monomancy", "Anna: Bob", "Anna: Kij Dansky", "Bob: no block", "Bob: use Monomancy \"end combat\"");
        assertTrue(log(s).contains("combat ends"), log(s) + asked(s));
        int card = s.g.player(s.seat("Anna")).zone(Zone.ASH_HEAP).stream().filter(c -> s.g.name(c).equals("Monomancy")).findFirst().orElse(-1);
        assertEquals(-1, card, "the card is on Kij: " + log(s));
        assertEquals(0, s.g.bleedAmount(kij), log(s));
    }

    /** Monomancy: combat ended another way, the card is not put on the vampire (RTR 20020501). */
    @Test
    void monomancyNotEndedByIt() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Klaus Konrecht", 8);
        s.hand("Anna", "Monomancy");
        int kij = s.ready("Bob", "Kij Dansky", 8);
        s.turn("Anna", Phase.MINION).run("Anna: Klaus Konrecht plays Monomancy", "Anna: Bob", "Anna: Kij Dansky", "Bob: no block", "Bob: pass");
        assertTrue(log(s).contains("combat: Klaus Konrecht and Kij Dansky"), log(s) + asked(s));
        assertEquals(1, s.g.bleedAmount(kij), log(s));
        assertTrue(s.g.player(s.seat("Anna")).zone(Zone.ASH_HEAP).stream().anyMatch(c -> s.g.name(c).equals("Monomancy")), log(s));
    }

    /** Consecration Rites, on a location, burned to make an action directed at the location fail. */
    @Test
    void consecrationRitesFailsAnActionAtTheLocation() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Leumeah", 6);
        s.hand("Anna", "Smash and Grab");
        s.ready("Bob", "Klaus Konrecht", 8);
        int ground = s.card("Bob", "Academic Hunting Ground", Zone.IN_PLAY);
        s.hand("Bob", "Consecration Rites");
        s.turn("Bob", Phase.MINION).run("Bob: Klaus Konrecht plays Consecration Rites", "Bob: Academic Hunting Ground", "Anna: no block");
        assertTrue(log(s).contains("Consecration Rites"), log(s) + asked(s));
        s.turn("Anna", Phase.MINION).run("Anna: Leumeah plays Smash and Grab [pot]", "Anna: Academic Hunting Ground", "Bob: use Consecration Rites \"fail\"");
        assertEquals(Zone.IN_PLAY, s.g.card(ground).zone, log(s));
        assertTrue(log(s).contains("the action ends"), log(s));
    }

    /** Vaulderie: burned as a Sabbat vampire attempts to block the vampire, the attempt fails and it can't block again. */
    @Test
    void vaulderieBlockFails() {
        Scenario s = Scenario.table("Anna", "Bob");
        int klaus = s.ready("Anna", "Klaus Konrecht", 8);
        s.hand("Anna", "Vaulderie");
        s.ready("Bob", "Agatha", 4);
        s.turn("Anna", Phase.MINION).run("Anna: Klaus Konrecht plays Vaulderie", "Bob: no block");
        s.c(klaus).locked = false;
        s.turn("Anna", Phase.MINION).run("Anna: Klaus Konrecht bleeds Bob", "Bob: Agatha blocks", "Anna: use Vaulderie \"block fails\"");
        assertTrue(log(s).contains("Klaus Konrecht bleeds Bob for"), log(s) + asked(s));
        assertFalse(log(s).contains("is blocked by"), log(s));
    }

    /** War Party: any vampire may enter combat with the vampire it is on as a +1 stealth (D) action. */
    @Test
    void warPartyEnterCombat() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Klaus Konrecht", 8);
        s.ready("Anna", "Aaron Bathurst", 4);
        s.hand("Anna", "War Party");
        s.ready("Bob", "Agatha", 4);
        s.turn("Anna", Phase.MINION).run("Anna: Klaus Konrecht plays War Party", "Anna: Bob", "Anna: Agatha", "Bob: no block",
                "Anna: Aaron Bathurst others War Party", "Bob: no block");
        assertTrue(log(s).contains("combat: Aaron Bathurst and Agatha"), log(s) + asked(s));
    }

    /** Riposte dodged: no damage after combat (LSJ 19980526). */
    @Test
    void riposteDodged() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Felicia Mostrom", 5);
        s.hand("Anna", "Psyche!", "Riposte");
        int trevon = s.ready("Bob", "Trevon Parker", 4);
        s.hand("Bob", "Dodge");
        s.turn("Anna", Phase.MINION).run("Anna: Felicia Mostrom bleeds Bob", "Bob: Trevon Parker blocks",
                "Bob: hand strike", "Anna: play Psyche! [cel] with Felicia Mostrom", "Anna: strike with Riposte [cel]",
                "Bob: strike with Dodge");
        assertTrue(log(s).contains("Riposte") && log(s).contains("combat ends"), log(s) + asked(s));
        assertEquals(3, s.c(trevon).counters, log(s));
    }

    /** Mercy for the Weak: the opposing vampire gains its blood after combat (RTR 19970630). */
    @Test
    void mercyForTheWeakAfterCombat() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Felicia Mostrom", 5);
        s.hand("Anna", "Mercy for the Weak");
        int trevon = s.ready("Bob", "Trevon Parker", 2);
        s.turn("Anna", Phase.MINION).run("Anna: Felicia Mostrom bleeds Bob", "Bob: Trevon Parker blocks",
                "Anna: strike with Mercy for the Weak");
        assertTrue(log(s).contains("combat ends"), log(s) + asked(s));
        assertEquals(3, s.c(trevon).counters, log(s));
    }

    /** Mercy for the Weak: no blood when a new combat begins (Psyche!, RTR 20020501). */
    @Test
    void mercyForTheWeakLostToPsyche() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Felicia Mostrom", 7);
        s.hand("Anna", "Mercy for the Weak", "Psyche!");
        int trevon = s.ready("Bob", "Trevon Parker", 2);
        s.turn("Anna", Phase.MINION).run("Anna: Felicia Mostrom bleeds Bob", "Bob: Trevon Parker blocks",
                "Anna: strike with Mercy for the Weak", "Anna: play Psyche! [CEL] with Felicia Mostrom");
        assertTrue(log(s).contains("Psyche!"), log(s) + asked(s));
        assertTrue(s.c(trevon).counters < 3, log(s));
    }

    /** Mummify: the vampire unlocks, and goes to torpor once combat ends (RTR 19970630). */
    @Test
    void mummifyAfterCombat() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Felicia Mostrom", 5);
        int cao = s.ready("Bob", "Cao Nguyen", 4);
        s.hand("Bob", "Mummify");
        s.turn("Anna", Phase.MINION).run("Anna: Felicia Mostrom bleeds Bob", "Bob: Cao Nguyen blocks",
                "Bob: strike with Mummify [SER]");
        assertEquals(Zone.TORPOR, s.c(cao).zone(), log(s) + asked(s));
        assertFalse(s.c(cao).locked, log(s));
    }

    /** Mummify: a new combat (Psyche!), the vampire unlocks but does not go to torpor (RTR 20020501). */
    @Test
    void mummifyLostToPsyche() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Felicia Mostrom", 5);
        s.hand("Anna", "Psyche!");
        int cao = s.ready("Bob", "Cao Nguyen", 6);
        s.hand("Bob", "Mummify");
        s.turn("Anna", Phase.MINION).run("Anna: Felicia Mostrom bleeds Bob", "Bob: Cao Nguyen blocks",
                "Bob: strike with Mummify [SER]", "Anna: play Psyche! [CEL] with Felicia Mostrom");
        assertTrue(log(s).contains("Psyche!"), log(s) + asked(s));
        assertEquals(Zone.READY, s.c(cao).zone(), log(s));
        assertFalse(s.c(cao).locked, log(s));
    }

    /** Island of Yiaros gives no strength for a priscus's ballots (RTR 19970630). */
    @Test
    void islandOfYiarosNotForBallots() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Kij Dansky", 8);
        s.card("Anna", "Island of Yiaros", Zone.IN_PLAY);
        s.ready("Bob", "Trevon Parker", 4);
        s.turn("Anna", Phase.MINION).run("Anna: Kij Dansky bleeds Bob", "Bob: Trevon Parker blocks");
        assertTrue(log(s).contains("combat: Kij Dansky"), log(s) + asked(s));
        assertFalse(offered(s, "Anna", "use Island of Yiaros"), asked(s));
    }

    /** Left for Dead: no new combat with its ally, which is not ready (LSJ 20020509). */
    @Test
    void leftForDeadNoNewCombat() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Felicia Mostrom", 7);
        s.hand("Anna", "Psyche!");
        int garou = s.ready("Bob", "Renegade Garou", 1);
        s.hand("Bob", "Left for Dead");
        s.turn("Anna", Phase.MINION).run("Anna: Felicia Mostrom bleeds Bob", "Bob: Renegade Garou blocks",
                "Bob: play Left for Dead");
        assertTrue(log(s).contains("Left for Dead"), log(s) + asked(s));
        assertEquals(Zone.READY, s.c(garou).zone(), log(s));
        assertFalse(offered(s, "Anna", "play Psyche! [CEL]"), asked(s));
    }

    /** Erosion sets the strength to 0; a later base strength (Torn Signpost) wins over it (LSJ 19971211-2). */
    @Test
    void erosionThenTornSignpost() {
        Scenario s = Scenario.table("Anna", "Bob");
        int cat = s.ready("Anna", "Rock Cat", 4);
        s.on("Bob", "Erosion", cat);
        int kathy = s.ready("Bob", "Kathy Glens", 5);
        s.hand("Anna", "Torn Signpost");
        s.turn("Anna", Phase.MINION).run("Anna: Rock Cat action: enter combat", "Anna: Kathy Glens", "Bob: no block",
                "Anna: play Torn Signpost [pot]");
        assertTrue(log(s).contains("Torn Signpost"), log(s) + asked(s));
        assertEquals(3, s.c(kathy).counters, log(s));
    }

    /** Erosion alone: the hand strike does no damage. */
    @Test
    void erosionStrengthZero() {
        Scenario s = Scenario.table("Anna", "Bob");
        int cat = s.ready("Anna", "Rock Cat", 4);
        s.on("Bob", "Erosion", cat);
        int kathy = s.ready("Bob", "Kathy Glens", 5);
        s.turn("Anna", Phase.MINION).run("Anna: Rock Cat action: enter combat", "Anna: Kathy Glens", "Bob: no block");
        assertTrue(log(s).contains("combat"), log(s) + asked(s));
        assertEquals(5, s.c(kathy).counters, log(s));
    }

    /** Darkling Trickery [MYT]: its damage is inflicted even though its vampire dodges (RTR 19941109). */
    @Test
    void darklingTrickeryThroughADodge() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Greer Worder", 4);
        s.hand("Anna", "Darkling Trickery", "Dodge");
        int trevon = s.ready("Bob", "Trevon Parker", 4);
        s.on("Bob", ".44 Magnum", trevon);
        s.turn("Anna", Phase.MINION).run("Anna: Greer Worder bleeds Bob", "Bob: Trevon Parker blocks", "Anna: strike with Dodge",
                "Bob: .44 Magnum", "Anna: play Darkling Trickery [MYT] with Greer Worder");
        assertTrue(log(s).contains("Darkling Trickery"), log(s) + asked(s));
        assertEquals(3, s.c(trevon).counters, log(s));
    }

    /** Festivo dello Estinto fills a Sabbat vampire after a hunt from a card, from the bank, not from the target (RTR 20030519, RTR 20180511). */
    @Test
    void festivoAfterRestrictedVitae() {
        Scenario s = Scenario.table("Anna", "Bob");
        int lauren = s.ready("Anna", "Lauren", 0);
        s.c(lauren).sect = "Sabbat";
        s.card("Anna", "Festivo dello Estinto", Zone.IN_PLAY);
        s.card("Bob", "Restricted Vitae", Zone.IN_PLAY);
        int rosalina = s.ready("Bob", "Rosalina Cortez", 3);
        s.turn("Anna", Phase.MINION).run("Anna: Lauren hunts Restricted Vitae", "Anna: Rosalina Cortez");
        assertEquals(2, s.c(rosalina).counters(), log(s) + asked(s));
        assertEquals(4, s.c(lauren).counters(), log(s));
    }

    /** Inbase Discotek's blood after a hunt from a card comes from the bank (RTR 20030519). */
    @Test
    void inbaseDiscotekAfterRestrictedVitae() {
        Scenario s = Scenario.table("Anna", "Bob");
        int lauren = s.ready("Anna", "Lauren", 0);
        s.card("Anna", "Inbase Discotek, Frankfurt", Zone.IN_PLAY);
        s.card("Bob", "Restricted Vitae", Zone.IN_PLAY);
        int rosalina = s.ready("Bob", "Rosalina Cortez", 3);
        s.turn("Anna", Phase.MINION).run("Anna: Lauren hunts Restricted Vitae", "Anna: Rosalina Cortez", "Anna: use Inbase Discotek");
        assertEquals(2, s.c(rosalina).counters(), log(s) + asked(s));
        assertEquals(2, s.c(lauren).counters(), log(s));
    }

    /** Brainwash forbids only transfers: Govern the Unaligned [DOM] still adds blood to the vampire (LSJ 20010211). */
    @Test
    void brainwashLetsGovernThrough() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Tamoszius", 3);
        s.hand("Anna", "Brainwash");
        s.ready("Bob", "Arika", 6);
        int kathy = s.uncontrolled("Bob", "Kathy Glens", 1);
        s.hand("Bob", "Govern the Unaligned");
        s.turn("Anna", Phase.MASTER).run("Anna: play Brainwash", "Anna: card 1 of Bob's uncontrolled region");
        assertTrue(s.c(kathy).attached.stream().anyMatch(c -> s.g.name(c).equals("Brainwash")), log(s));
        s.turn("Bob", Phase.MINION).answer("Bob: Arika plays Govern the Unaligned [DOM]").answer("Bob: Kathy Glens");
        s.run("Anna: no block");
        assertEquals(4, s.c(kathy).counters, log(s) + asked(s));
    }

    /** Coordinate Attacks can be played when the round ended early, a strike having ended combat (RTR 20030519). */
    @Test
    void coordinateAttacksAfterAnEarlyEnd() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Jack", 6);
        s.ready("Anna", "Ilse", 6);
        s.hand("Anna", "Mercy for the Weak", "Coordinate Attacks");
        s.ready("Bob", "Trevon Parker", 2);
        s.turn("Anna", Phase.MINION).run("Anna: Jack bleeds Bob", "Bob: Trevon Parker blocks", "Anna: strike with Mercy for the Weak",
                "Anna: play Coordinate Attacks [SAN] with Ilse");
        assertTrue(log(s).contains("combat: Ilse and Trevon Parker"), log(s) + asked(s));
    }

    /**
     * Vagabond Mystic can't add life in the middle of a damage resolution step (LSJ 20001111): his life comes before the
     * damage is applied, in the step where prevention is played (as The Coven, PIB 20121031), and then all of it at once.
     */
    @Test
    void vagabondMysticBeforeTheDamage() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Felicia Mostrom", 5);
        int garou = s.ready("Bob", "Renegade Garou", 1);
        s.card("Bob", "Vagabond Mystic", Zone.READY);
        s.turn("Anna", Phase.MINION).run("Anna: Felicia Mostrom bleeds Bob", "Bob: Renegade Garou blocks", "Bob: pass",
                "Bob: use Vagabond Mystic \"life\"", "Bob: Renegade Garou");
        assertEquals(Zone.READY, s.c(garou).zone(), log(s) + asked(s));
        assertEquals(1, s.c(garou).counters, log(s));
    }

    /** Soul Burn dodged: the opponent's weapons are unaffected and inflict their damage this round (LSJ 20040928). */
    @Test
    void soulBurnDodgedLeavesWeapons() {
        Scenario s = Scenario.table("Anna", "Bob");
        int kathy = s.ready("Anna", "Kathy Glens", 5);
        s.hand("Anna", "Soul Burn");
        int felicia = s.ready("Bob", "Felicia Mostrom", 5);
        s.on("Bob", ".44 Magnum", felicia);
        s.hand("Bob", "Dodge", "Lightning Reflexes");
        s.turn("Anna", Phase.MINION).run("Anna: Kathy Glens bleeds Bob", "Bob: Felicia Mostrom blocks",
                "Anna: strike with Soul Burn [tha]", "Bob: strike with Dodge", "Bob: play Lightning Reflexes [cel]",
                "Bob: .44 Magnum");
        assertTrue(log(s).contains("Lightning Reflexes"), log(s) + asked(s));
        assertEquals(2, s.c(kathy).counters, "1 blood for Soul Burn, 2 to mend the Magnum's damage: " + log(s) + asked(s));
    }

    /** Talley, The Hound gets his intercept when any one target of the action is another minion of his Methuselah (RTR 20080808). */
    @Test
    void talleyAgainstAnActionAtAnotherMinion() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Tamoszius", 4);
        s.hand("Anna", "Distraction");
        int talley = s.ready("Bob", "Talley, The Hound", 6);
        s.ready("Bob", "Ayelech", 3);
        int before = s.g.intercept(talley);
        s.turn("Anna", Phase.MINION).answer("Anna: Tamoszius plays Distraction [CEL]").answer("Anna: Bob").answer("Anna: Ayelech");
        Question q = s.g.next();
        assertEquals(s.seat("Bob"), q.seat(), q.toString());
        assertEquals(before + 1, s.g.intercept(talley), log(s) + asked(s));
    }

    /** Starshell Grenade Launcher's -1 stealth again in the same action once its bearer unlocks (LSJ 20011023-2). */
    @Test
    void starshellTwiceAfterAnUnlock() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Felicia Mostrom", 5);
        int barry = s.ready("Bob", "Barry", 5);
        s.on("Bob", "Starshell Grenade Launcher", barry);
        s.hand("Bob", "Guard Dogs");
        s.turn("Anna", Phase.MINION).run("Anna: Felicia Mostrom bleeds Bob", "Bob: use Starshell Grenade Launcher",
                "Bob: play Guard Dogs [ani] with Barry", "Bob: use Starshell Grenade Launcher");
        assertTrue(s.asked.stream().filter(q -> q.options().stream().anyMatch(o -> o.label().contains("use Starshell")))
                .count() >= 2, asked(s));
    }

    /** Personal Scourge dodged: the opponent's weapons are unaffected and inflict their damage this round (LSJ 20040928). */
    @Test
    void personalScourgeDodgedLeavesWeapons() {
        Scenario s = Scenario.table("Anna", "Bob");
        int larry = s.ready("Anna", "Larry", 5);
        s.hand("Anna", "Personal Scourge");
        int felicia = s.ready("Bob", "Felicia Mostrom", 5);
        s.on("Bob", ".44 Magnum", felicia);
        s.hand("Bob", "Dodge", "Lightning Reflexes");
        s.turn("Anna", Phase.MINION).run("Anna: Larry bleeds Bob", "Bob: Felicia Mostrom blocks",
                "Anna: strike with Personal Scourge [dem]", "Bob: strike with Dodge", "Bob: play Lightning Reflexes [cel]",
                "Bob: .44 Magnum");
        assertTrue(log(s).contains("Lightning Reflexes"), log(s) + asked(s));
        assertEquals(3, s.c(larry).counters, log(s) + asked(s));
    }

    /** Arson is replaced after the "after resolution" cards (Freak Drive), as the action ends (LSJ 20101021). */
    @Test
    void arsonReplacedAfterFreakDrive() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Arika", 6);
        s.hand("Anna", "Arson", "Freak Drive");
        s.library("Anna", "Dodge", "Dodge", "Dodge");
        s.card("Bob", "Academic Hunting Ground", Zone.IN_PLAY);
        s.ready("Bob", "Tamoszius", 3);
        s.turn("Anna", Phase.MINION).answer("Anna: Arika plays Arson").answer("Anna: Bob").answer("Anna: Academic Hunting Ground")
                .answer("Bob: no block");
        Question q = s.g.next();
        while (q.seat() != s.seat("Anna") || q.options().stream().noneMatch(o -> o.label().contains("Freak Drive"))) {
            s.answer(q.seat() == s.seat("Anna") ? "Anna: pass" : "Bob: pass");
            q = s.g.next();
        }
        assertTrue(q.options().stream().anyMatch(o -> o.label().contains("Freak Drive")), log(s) + asked(s) + q);
        assertEquals(1, s.g.player(s.seat("Anna")).zone(Zone.HAND).size(), "Arson not replaced yet: " + log(s) + s.g.player(s.seat("Anna")).zone(Zone.HAND).stream().map(s.g::name).toList() + s.g.player(s.seat("Anna")).zone(Zone.ASH_HEAP).stream().map(s.g::name).toList());
        s.run("Anna: play Freak Drive [for] with Arika");
        assertEquals(2, s.g.player(s.seat("Anna")).zone(Zone.HAND).size(), log(s) + asked(s));
    }

    /** Creation Rites: whether to move the blood is decided as the action resolves (PIB 20150418). */
    @Test
    void creationRitesBloodAtResolution() {
        Scenario s = Scenario.table("Anna", "Bob");
        int klaus = s.ready("Anna", "Klaus Konrecht", 6);
        s.hand("Anna", "Creation Rites");
        s.ready("Bob", "Tamoszius", 3);
        s.turn("Anna", Phase.MINION).run("Anna: Klaus Konrecht plays Creation Rites", "Bob: no block", "Anna: pass", "Anna: 1");
        assertEquals(4, s.c(klaus).counters, "1 blood for the card, 1 moved: " + log(s) + asked(s));
    }

    /** Talaq plays Thaumaturgy cards as a vampire but has no Thaumaturgy: no superior combat cards from Tremere Convocation (LSJ 19980303). */
    @Test
    void talaqNotHelpedByTremereConvocation() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Felicia Mostrom", 5);
        s.card("Bob", "Talaq, The Immortal", Zone.READY);
        s.card("Bob", "Tremere Convocation", Zone.IN_PLAY);
        s.hand("Bob", "Theft of Vitae");
        s.turn("Anna", Phase.MINION).run("Anna: Felicia Mostrom bleeds Bob", "Bob: Talaq, The Immortal blocks");
        assertTrue(s.asked.stream().anyMatch(q -> q.options().stream().anyMatch(o -> o.label().equals("strike with Theft of Vitae [tha]"))),
                asked(s));
        assertFalse(s.asked.stream().anyMatch(q -> q.options().stream().anyMatch(o -> o.label().equals("strike with Theft of Vitae [THA]"))),
                asked(s));
    }

    /** An acting minion sent to torpor before block resolution (Frozen Object [tem]) ends the action; the blocker doesn't lock (RBK resolve-the-action). */
    @Test
    void frozenObjectTorporsTheActingMinion() {
        Scenario s = Scenario.table("Anna", "Bob");
        int felicia = s.ready("Anna", "Felicia Mostrom", 1);
        int tamoszius = s.ready("Bob", "Tamoszius", 4);
        s.on("Bob", "Frozen Object", tamoszius);
        s.turn("Anna", Phase.MINION).run("Anna: Felicia Mostrom bleeds Bob", "Bob: Tamoszius blocks", "Bob: use Frozen Object");
        assertEquals(Zone.TORPOR, s.c(felicia).zone(), log(s) + asked(s));
        assertFalse(s.c(tamoszius).locked, log(s));
        assertFalse(log(s).contains("combat:"), log(s));
    }

    /** Mask of a Thousand Faces can't take over an action given by an equipment (The Sargon Fragment, LSJ 20020926). */
    @Test
    void maskNotOnAnEquipmentAction() {
        Scenario s = Scenario.table("Anna", "Bob");
        int kathy = s.ready("Anna", "Kathy Glens", 5);
        s.on("Anna", "Sargon Fragment, The", kathy);
        s.ready("Anna", "Arika", 6);
        s.hand("Anna", "Mask of a Thousand Faces", "Dodge");
        s.card("Anna", "Dodge", Zone.ASH_HEAP);
        s.ready("Bob", "Tamoszius", 3);
        s.turn("Anna", Phase.MINION).answer("Anna: Kathy Glens others Sargon Fragment, The").answer("Anna: Dodge");
        assertFalse(s.g.next().options().stream().anyMatch(o -> o.label().contains("Mask of a Thousand Faces")), log(s) + asked(s));
    }

    /** Mask of a Thousand Faces: the masking vampire can't add a limited bleed once one is used on the action (ANK 20190117-1). */
    @Test
    void maskKeepsTheBleedLimit() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Alejandro Aguirre", 5);
        s.ready("Anna", "Arika", 6);
        s.hand("Anna", "Conditioning", "Conditioning", "Mask of a Thousand Faces");
        s.turn("Anna", Phase.MINION).answer("Anna: Alejandro Aguirre bleeds Bob");
        Question q = s.g.next();
        assertTrue(q.options().stream().anyMatch(o -> o.label().contains("Conditioning")), q.toString());
        s.answer("Anna: " + q.options().stream().filter(o -> o.label().contains("Conditioning [dom]")).findFirst().orElseThrow().label());
        q = s.g.next();
        s.answer("Anna: " + q.options().stream().filter(o -> o.label().contains("Mask of a Thousand Faces [obf]")).findFirst().orElseThrow().label());
        q = s.g.next();
        assertTrue(log(s).contains("Mask of a Thousand Faces"), log(s) + q);
        assertFalse(q.options().stream().anyMatch(o -> o.label().contains("Conditioning")), log(s) + q);
    }

    /** Scorpion's Touch with first strike: its -1 strength applies to the opposing hand strike when that resolves (PIB 20110830). */
    @Test
    void scorpionsTouchWithFirstStrike() {
        Scenario s = Scenario.table("Anna", "Bob");
        int tam = s.ready("Anna", "Tamoszius", 4);
        int kamau = s.ready("Bob", "Kamau Jafari", 5);
        s.hand("Bob", "Veil of Silence", "Scorpion's Touch");
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius bleeds Bob", "Bob: Kamau Jafari blocks", "Bob: play Veil of Silence [qui]",
                "Bob: strike with Scorpion's Touch [qui]");
        assertTrue(log(s).contains("Scorpion's Touch"), log(s) + asked(s));
        assertEquals(3, s.c(kamau).counters, "1 blood each for Veil of Silence and the strike, no damage from a 0-strength hand strike: "
                + log(s));
        assertEquals(3, s.c(tam).counters, log(s));
    }

    /** Disputed Territory on an equipment that is a location: the new controller puts it on any minion of theirs (RTR 19960112). */
    @Test
    void disputedTerritoryMovesLivingManse() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Arika", 6);
        int kathy = s.ready("Anna", "Kathy Glens", 5);
        s.hand("Anna", "Disputed Territory");
        int tamoszius = s.ready("Bob", "Tamoszius", 3);
        int manse = s.on("Bob", "Living Manse", tamoszius);
        s.turn("Anna", Phase.MINION).run("Anna: Arika plays Disputed Territory", "Bob: no block", "Anna: Living Manse", "Anna: Anna",
                "Anna: Arika: 4 votes for", "Anna: Disputed Territory: 1 vote for", "Anna: put Living Manse on Kathy Glens");
        assertEquals(s.seat("Anna"), s.g.controller(manse), log(s) + asked(s));
        assertEquals(kathy, s.c(manse).host(), log(s) + asked(s));
    }

    /** Disputed Territory giving a location on a minion to its own controller: it stays on that minion (LSJ 19971002). */
    @Test
    void disputedTerritoryToTheSameMethuselah() {
        Scenario s = Scenario.table("Anna", "Bob");
        int arika = s.ready("Anna", "Arika", 6);
        s.ready("Anna", "Kathy Glens", 5);
        s.hand("Anna", "Disputed Territory");
        int manse = s.on("Anna", "Living Manse", arika);
        s.ready("Bob", "Tamoszius", 3);
        s.turn("Anna", Phase.MINION).run("Anna: Arika plays Disputed Territory", "Bob: no block", "Anna: Living Manse", "Anna: Anna",
                "Anna: Arika: 4 votes for", "Anna: Disputed Territory: 1 vote for");
        assertTrue(log(s).contains("the referendum passes"), log(s) + asked(s));
        assertEquals(arika, s.c(manse).host(), log(s) + asked(s));
        assertFalse(s.asked.stream().anyMatch(q -> q.kind().equals("effect.place")), asked(s));
    }

    /** Dominate Kine [DOM] stealing an equipment that is a location: it goes on a minion of the thief's choice (RTR 19960112). */
    @Test
    void dominateKineStealsLivingManse() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Arika", 6);
        int kathy = s.ready("Anna", "Kathy Glens", 5);
        s.hand("Anna", "Dominate Kine");
        int tamoszius = s.ready("Bob", "Tamoszius", 3);
        int manse = s.on("Bob", "Living Manse", tamoszius);
        s.turn("Anna", Phase.MINION).run("Anna: Arika plays Dominate Kine [DOM]", "Anna: Bob", "Anna: Living Manse", "Bob: no block",
                "Anna: put Living Manse on Kathy Glens");
        assertEquals(kathy, s.c(manse).host(), log(s) + asked(s));
        assertEquals(s.seat("Anna"), s.g.controller(manse), log(s));
    }

    /** Skin of the Chameleon [tha], as the action is announced: the action card is replaced before it is played (ANK 20181208). */
    @Test
    void skinOfTheChameleonAfterTheReplacement() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Kathy Glens", 5);
        s.hand("Anna", "Ambush", "Skin of the Chameleon");
        s.library("Anna", "Dodge");
        int tamoszius = s.ready("Bob", "Tamoszius", 3);
        s.c(tamoszius).locked = true;
        s.turn("Anna", Phase.MINION).answer("Anna: Kathy Glens plays Ambush").answer("Anna: Bob").answer("Anna: Tamoszius");
        Question q = s.g.next();
        assertTrue(q.options().stream().anyMatch(o -> o.label().contains("Skin of the Chameleon")), log(s) + q);
        assertTrue(s.g.player(s.seat("Anna")).zone(Zone.HAND).stream().anyMatch(c -> s.g.name(c).equals("Dodge")), log(s));
    }

    /** Raptor [ANI]: after a new combat (Psyche! [CEL]), the opposing Methuselah draws up and discards again (LSJ 20030530). */
    @Test
    void raptorAgainAfterPsyche() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Felicia Mostrom", 6);
        s.hand("Anna", "Psyche!", "Dodge", "Dodge", "Dodge", "Dodge", "Dodge", "Dodge");
        s.library("Anna", "Dodge", "Dodge", "Dodge", "Dodge");
        int barry = s.ready("Bob", "Barry", 5);
        int raptor = s.on("Bob", "Raptor", barry);
        s.c(raptor).mode = 1;
        s.g.handRule = true;
        s.turn("Anna", Phase.MINION).run("Anna: Felicia Mostrom bleeds Bob", "Bob: Barry blocks", "Anna: discard Dodge",
                "Anna: hand strike", "Anna: pass", "Anna: play Psyche! [CEL] with Felicia Mostrom", "Anna: discard Dodge");
        assertTrue(log(s).contains("a combat is queued"), log(s) + asked(s));
        assertEquals(2, s.g.player(s.seat("Anna")).zone(Zone.ASH_HEAP).stream().filter(c -> s.g.name(c).equals("Dodge")).count(),
                log(s) + asked(s));
    }

    /**
     * Echo of Harmonies [MEL]: the political action card kept on the vampire is played as a political action, with its 1
     * vote (LSJ 20100426), and not through Charming Lobby, which names a card in hand (ANK 20201029).
     */
    @Test
    void echoOfHarmoniesStoredCardPlayed() {
        Scenario s = Scenario.table("Anna", "Bob");
        int tam = s.ready("Anna", "Tamoszius", 4);
        s.ready("Anna", "Angela Preston", 5);
        s.hand("Anna", "Kine Resources Contested", "Echo of Harmonies", "Charming Lobby");
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius plays Kine Resources Contested",
                "Anna: 1 point to Bob", "Anna: 1 point to Bob", "Anna: 1 point to Bob", "Anna: 1 point to Anna",
                "Anna: Kine Resources Contested: 1 vote for", "Anna: done voting",
                "Anna: play Echo of Harmonies [MEL] with Angela Preston");
        s.c(tam).locked = false;
        s.turn("Anna", Phase.MINION, 6);
        assertFalse(s.labels().stream().anyMatch(l -> l.contains("Charming Lobby")), s.labels().toString());
        assertTrue(s.labels().contains("Angela Preston plays Kine Resources Contested"), s.labels().toString() + log(s)
                + s.g.player(s.seat("Anna")).zone(Zone.HAND).stream().map(s.g::name).toList());
        s.run("Anna: Angela Preston plays Kine Resources Contested",
                "Anna: 1 point to Bob", "Anna: 1 point to Bob", "Anna: 1 point to Bob", "Anna: 1 point to Anna",
                "Anna: Kine Resources Contested: 1 vote for");
        assertTrue(log(s).contains("Anna casts Kine Resources Contested: 1 vote for"), log(s));
    }

    /** New Blood may join the circle of one of a vampire with no circle (LSJ 20020609, ANK 20211113). */
    @Test
    void newBloodJoinsACircleOfOne() {
        Scenario s = Scenario.table("Anna", "Bob");
        int ayelech = s.ready("Anna", "Ayelech", 3);
        int nb = s.card("Anna", "New Blood", Zone.UNCONTROLLED);
        s.c(nb).counters = 2;
        s.library("Anna", "Dodge");
        s.turn("Anna", Phase.INFLUENCE).run("Anna: move New Blood to the ready region", "Anna: Ayelech's circle of one");
        assertNotNull(Statics.circle(s.g, nb), log(s) + asked(s));
        assertEquals(Statics.circle(s.g, ayelech), Statics.circle(s.g, nb), log(s));
    }

    /** An uncontrolled New Blood is in no circle but its own, so Unwholesome Bond [SAN] gives it no blood (ANK 20211113). */
    @Test
    void unwholesomeBondSkipsAnUncontrolledNewBlood() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Ilse", 4);
        int nb = s.card("Anna", "New Blood", Zone.UNCONTROLLED);
        int mark = s.card("Anna", "Mark", Zone.UNCONTROLLED);
        s.hand("Anna", "Unwholesome Bond");
        s.turn("Anna", Phase.MINION).run("Anna: Ilse plays Unwholesome Bond [SAN]");
        assertTrue(log(s).contains("Unwholesome Bond"), log(s) + asked(s));
        assertEquals(0, s.c(nb).counters, log(s));
        assertEquals(1, s.c(mark).counters, log(s));
    }

    /** A slave that takes its master's combat makes a new combat, so the blocker's Sniper Rifle can't set the range (ANK 20200115). */
    @Test
    void sniperRifleNotAgainstASlave() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Saxum, Master of Slaves", 4);
        s.ready("Anna", "Ayelech", 3);
        int kathy = s.ready("Bob", "Kathy Glens", 5);
        s.on("Bob", "Sniper Rifle", kathy);
        s.turn("Anna", Phase.MINION).run("Anna: Ayelech bleeds Bob", "Bob: Kathy Glens blocks", "Anna: slave");
        assertTrue(log(s).contains("combat: Saxum, Master of Slaves and Kathy Glens")
                || log(s).contains("combat: Kathy Glens and Saxum, Master of Slaves"), log(s) + asked(s));
        assertFalse(asked(s).contains("set long range"), asked(s));
    }

    /** Ambush whose target is unlocked when it resolves unblocked fizzles: successful, its cost paid, no combat (ANK 20210124). */
    @Test
    void ambushFizzlesOnAnUnlockedTarget() {
        Scenario s = Scenario.table("Anna", "Bob");
        int kathy = s.ready("Anna", "Kathy Glens", 5);
        int tamoszius = s.ready("Bob", "Tamoszius", 3);
        s.c(tamoszius).locked = true;
        s.hand("Anna", "Ambush");
        s.turn("Anna", Phase.MINION).answer("Anna: Kathy Glens plays Ambush").answer("Anna: Bob").answer("Anna: Tamoszius");
        s.c(tamoszius).locked = false; // unlocked during the action
        s.run("Bob: no block");
        assertTrue(log(s).contains("fizzles"), log(s) + asked(s));
        assertFalse(log(s).contains("combat: Kathy Glens"), log(s));
        assertTrue(s.c(kathy).locked, log(s));
    }

    /** Breath of the Dragon at close range: the striker's own damage is environmental, so the opponent's dodge leaves it (LSJ 19970801). */
    @Test
    void breathOfTheDragonDodged() {
        Scenario s = Scenario.table("Anna", "Bob");
        int ana = s.ready("Anna", "Ana Rita Montaña", 5);
        int tamoszius = s.ready("Bob", "Tamoszius", 4);
        s.hand("Anna", "Breath of the Dragon");
        s.hand("Bob", "Dodge");
        s.turn("Anna", Phase.MINION).run("Anna: Ana Rita Montaña bleeds Bob", "Bob: Tamoszius blocks",
                "Anna: strike with Breath of the Dragon [VIC]", "Bob: strike with Dodge");
        assertEquals(4, s.c(tamoszius).counters, log(s));
        assertEquals(5 - 2, s.c(ana).counters, "2 aggravated: 2 blood: " + log(s));
    }

    /** Soul Burn doesn't stop a weapon strike with first strike, which resolves before it (LSJ 20040928). */
    @Test
    void soulBurnAfterAFirstStrikeWeapon() {
        Scenario s = Scenario.table("Anna", "Bob");
        int ruth = s.ready("Anna", "Ruth McGinley", 6);
        s.on("Anna", ".44 Magnum", ruth);
        int gerald = s.ready("Bob", "Gerald Windham", 5);
        s.hand("Bob", "Soul Burn");
        s.turn("Anna", Phase.MINION).run("Anna: Ruth McGinley bleeds Bob", "Bob: Gerald Windham blocks",
                "Anna: .44 Magnum: 2R damage", "Bob: strike with Soul Burn [tha]");
        assertTrue(log(s).contains("Soul Burn"), log(s) + asked(s));
        assertEquals(5 - 1 - 2, s.c(gerald).counters, "the Magnum's 2 before Soul Burn: " + log(s));
    }

    /** Dirty Little Secrets burns a card for each pool the target actually burned, so Protected Resources' cap counts (LSJ 19970224). */
    @Test
    void dirtyLittleSecretsCountsThePoolBurned() {
        Scenario s = Scenario.table("Anna", "Bob");
        int aaron = s.ready("Anna", "Aaron Bathurst", 4);
        int pulse = s.on("Anna", "Pulse of the Canaille", aaron);
        s.c(pulse).mode = 1;
        s.hand("Anna", "Dirty Little Secrets");
        s.card("Bob", "Protected Resources", Zone.IN_PLAY);
        s.library("Bob", "Dodge", "Dodge", "Dodge", "Dodge");
        s.turn("Anna", Phase.MINION).run("Anna: Aaron Bathurst bleeds Bob", "Anna: play Dirty Little Secrets with Aaron Bathurst");
        assertTrue(log(s).contains("Dirty Little Secrets"), log(s) + asked(s));
        assertEquals(2, s.g.player(s.seat("Bob")).zone(Zone.LIBRARY).size(), log(s));
    }

    /** Echo of Harmonies [MEL] is not offered when the political action card went back to hand (Delaying Tactics, LSJ 20050804). */
    @Test
    void echoOfHarmoniesAfterDelayingTactics() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Tamoszius", 4);
        s.ready("Anna", "Angela Preston", 5);
        s.ready("Bob", "Lauren", 4);
        s.hand("Anna", "Kine Resources Contested", "Echo of Harmonies");
        s.hand("Bob", "Delaying Tactics");
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius plays Kine Resources Contested",
                "Anna: 1 point to Bob", "Anna: 1 point to Bob", "Anna: 1 point to Bob", "Anna: 1 point to Anna",
                "Anna: Kine Resources Contested: 1 vote for", "Bob: play Delaying Tactics");
        assertTrue(s.g.log().contains("the referendum is cancelled"), log(s) + asked(s));
        assertFalse(offered(s, "Anna", "Echo of Harmonies [MEL]"), asked(s));
    }

    /** Starshell Grenade Launcher's -1 stealth doesn't commit its bearer to strike with it if he then blocks (LSJ 19971215). */
    @Test
    void starshellDoesNotCommitTheStrike() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Felicia Mostrom", 5);
        int barry = s.ready("Bob", "Barry", 5);
        s.on("Bob", "Starshell Grenade Launcher", barry);
        s.hand("Bob", "Guard Dogs");
        s.turn("Anna", Phase.MINION).run("Anna: Felicia Mostrom bleeds Bob", "Bob: use Starshell Grenade Launcher",
                "Bob: play Guard Dogs [ani] with Barry", "Bob: Barry blocks");
        assertTrue(log(s).contains("Barry strikes: hand strike"), log(s) + asked(s));
    }

    /** Lucian can't steal an equipment he may not have: a second vehicle (LSJ 19980206). */
    @Test
    void lucianNotASecondVehicle() {
        Scenario s = Scenario.table("Anna", "Bob");
        int lucian = s.ready("Anna", "Lucian", 10);
        s.on("Anna", "Hawg", lucian);
        int tamoszius = s.ready("Bob", "Tamoszius", 3);
        int heli = s.on("Bob", "Helicopter", tamoszius);
        int magnum = s.on("Bob", ".44 Magnum", tamoszius);
        s.turn("Anna", Phase.MINION).run("Anna: Lucian bleeds Bob", "Bob: Tamoszius blocks", "Anna: steal equipment");
        assertTrue(s.asked.stream().anyMatch(q -> q.options().stream().anyMatch(o -> o.label().contains(".44 Magnum"))
                && q.options().stream().noneMatch(o -> o.label().contains("Helicopter"))), asked(s));
        assertEquals(tamoszius, s.c(heli).host(), log(s));
    }

    /** Anathema: Riposte's damage after combat ends takes the last blood, but not in combat, so it doesn't burn the vampire (LSJ 19980225). */
    @Test
    void anathemaNotAfterCombat() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Felicia Mostrom", 5);
        s.hand("Anna", "Psyche!", "Riposte");
        int trevon = s.ready("Bob", "Trevon Parker", 2);
        s.on("Anna", "Anathema", trevon);
        s.turn("Anna", Phase.MINION).run("Anna: Felicia Mostrom bleeds Bob", "Bob: Trevon Parker blocks",
                "Anna: play Psyche! [cel] with Felicia Mostrom", "Anna: strike with Riposte [cel]");
        assertTrue(log(s).contains("Riposte") && log(s).contains("combat ends"), log(s) + asked(s));
        assertEquals(0, s.c(trevon).counters, log(s));
        assertEquals(Zone.READY, s.c(trevon).zone, log(s));
    }

    /** After Charming Lobby, the blood hunt after a diablerie is not "the next referendum called by a vampire" (TOM 19950921). */
    @Test
    void charmingLobbyNotABloodHunt() {
        Scenario s = Scenario.table("Anna", "Bob");
        int tamoszius = s.ready("Anna", "Tamoszius", 3);
        int trevon = s.torpor("Bob", "Trevon Parker", 4);
        s.g.autoPassNext = true; // a Charming Lobby that passed earlier this turn
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius diablerises Trevon Parker");
        assertEquals(Zone.ASH_HEAP, s.c(trevon).zone(), log(s));
        assertEquals(Zone.READY, s.c(tamoszius).zone(), "the blood hunt fails 0 to 0: " + log(s));
        assertTrue(s.g.autoPassNext, "still waiting for a referendum called by a vampire: " + log(s));
    }

    /** Charming Lobby: the political action card it plays can't be cancelled as it is played (Direct Intervention, LSJ 20090113-3). */
    @Test
    void charmingLobbyCardNotCancelled() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Anneke", 6);
        s.hand("Anna", "Kine Resources Contested", "Charming Lobby");
        s.hand("Bob", "Direct Intervention");
        s.turn("Anna", Phase.MINION).run("Anna: Anneke plays Charming Lobby [PRE]", "Anna: Kine Resources Contested",
                "Anna: Bob", "Anna: Bob", "Anna: Bob", "Anna: Anna", "Anna: Kine Resources Contested: 1 vote for", "Anna: Anneke: 5 votes for");
        assertTrue(s.g.log().contains("Anneke calls the referendum of Kine Resources Contested"), log(s) + asked(s));
        assertEquals(1, s.asked.stream().filter(q -> q.seat() == s.seat("Bob")
                && q.options().stream().anyMatch(o -> o.label().contains("Direct Intervention"))).count(),
                "only as Charming Lobby is played: " + asked(s));
    }

    /** Mask of a Thousand Faces: the action modifiers stay, the masked vampire's own +1 bleed doesn't (RTR 19951110). */
    @Test
    void maskKeepsModifiersNotInherentBleed() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Bryan Van Duesen", 5);
        s.ready("Anna", "Black Lotus", 4); // with Dominate: she could have played Conditioning (RTR 19980623)
        s.hand("Anna", "Conditioning", "Mask of a Thousand Faces");
        int bob = s.pool("Bob");
        s.turn("Anna", Phase.MINION).answer("Anna: Bryan Van Duesen bleeds Bob");
        Question q = s.g.next();
        s.answer("Anna: " + q.options().stream().filter(o -> o.label().contains("Conditioning [dom]")).findFirst().orElseThrow().label());
        q = s.g.next();
        s.answer("Anna: " + q.options().stream().filter(o -> o.label().contains("Mask of a Thousand Faces [obf]")).findFirst().orElseThrow().label());
        s.run();
        assertTrue(log(s).contains("Mask of a Thousand Faces"), log(s));
        assertEquals(bob - 3, s.pool("Bob"), "1 + Conditioning's 2, without Bryan's +1: " + log(s));
    }

    /** Tegyrius: an Assamite with an allegiance counter stays Camarilla when its underlying sect changes (ANK 20180626-2). */
    @Test
    void tegyriusAllegianceOverASectChange() {
        Scenario s = Scenario.table("Anna", "Bob");
        int abd = s.ready("Anna", "Abd al-Rashid", 5);
        AnarchsTest.put(s, "Bob", 201352, Zone.READY, 8);
        s.turn("Anna", Phase.MINION).run("Anna: Abd al-Rashid others Tegyrius");
        assertEquals("Camarilla", s.g.sect(abd), log(s) + asked(s));
        s.c(abd).sect = "Anarch"; // the underlying sect changed by another effect
        assertEquals("Camarilla", s.g.sect(abd), log(s));
    }

    /** Clan Impersonation and Derange on one vampire: the most recent one's clan wins (LSJ 20021209). */
    @Test
    void clanImpersonationThenDerange() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Apache Jones", 4);
        int eddie = s.ready("Bob", "Eddie Gaines", 3);
        s.hand("Bob", "Clan Impersonation");
        s.hand("Anna", "Derange");
        s.turn("Bob", Phase.MINION).run("Bob: Eddie Gaines plays Clan Impersonation", "Bob: Tremere");
        assertEquals(List.of("Tremere"), s.g.clans(eddie), log(s) + asked(s));
        s.turn("Anna", Phase.MINION, 6).run("Anna: Apache Jones plays Derange", "Anna: Bob", "Anna: Eddie Gaines");
        assertEquals(List.of("Malkavian antitribu"), s.g.clans(eddie), log(s) + asked(s));
    }

    /** A library card that became a vampire can't go into a crypt: Memory's Fading Glimpse burns it instead (LSJ 20041201, LSJ 20041201-2). */
    @Test
    void memorysFadingGlimpseOnAnEmbrace() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Adelaide Davis", 4);
        s.ready("Bob", "Ayelech", 3);
        int embrace = s.card("Bob", "Childe of the Revolution", Zone.UNCONTROLLED);
        s.c(embrace).minted = new CardInstance.Minted(1, "Ravnos", false);
        s.c(embrace).counters = 1;
        s.hand("Anna", "Memory's Fading Glimpse");
        s.turn("Anna", Phase.MINION).run("Anna: Adelaide Davis plays Memory's Fading Glimpse [obf]", "Anna: Bob",
                "Anna: card 1 of Bob's uncontrolled region");
        assertEquals(Zone.ASH_HEAP, s.c(embrace).zone(), log(s) + asked(s));
        assertFalse(s.g.player(s.seat("Bob")).zone(Zone.CRYPT).contains(embrace), log(s));
    }

    /** Memory's Fading Glimpse on a merged vampire in the uncontrolled region: both cards to the bottom of the crypt, the advanced one last, separate again (LSJ 20030422). */
    @Test
    void memorysFadingGlimpseOnAMergedVampire() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Adelaide Davis", 4);
        s.ready("Bob", "Ayelech", 3);
        int lazarus = s.g.newCard(200821, s.seat("Bob"), Zone.READY);
        int base = s.g.newCard(200820, s.seat("Bob"), Zone.UNCONTROLLED);
        s.g.merge(lazarus, base);
        s.g.move(lazarus, Zone.UNCONTROLLED, s.seat("Bob")); // banished, still merged
        s.hand("Anna", "Memory's Fading Glimpse");
        s.turn("Anna", Phase.MINION).run("Anna: Adelaide Davis plays Memory's Fading Glimpse [obf]", "Anna: Bob",
                "Anna: card 1 of Bob's uncontrolled region");
        List<Integer> crypt = s.g.player(s.seat("Bob")).zone(Zone.CRYPT);
        assertEquals(List.of(base, lazarus), crypt.subList(crypt.size() - 2, crypt.size()), log(s) + asked(s));
        assertEquals(-1, s.c(lazarus).merged, log(s));
    }

    /** Bauble: its equipment burned and returned to play is not the one chosen, so Bauble can't burn it (LSJ 20040726, ANK 20191031). */
    @Test
    void baubleNotAfterItsEquipmentReturned() {
        Scenario s = Scenario.table("Anna", "Bob");
        int kathy = s.ready("Anna", "Kathy Glens", 4);
        int ariel = s.ready("Anna", "Ariel", 4);
        int bauble = s.on("Anna", "Bauble", kathy);
        int magnum = s.on("Anna", ".44 Magnum", ariel);
        s.c(bauble).marked = magnum;
        s.turn("Bob", Phase.DISCARD, 3);
        s.g.burn(magnum); // burned in Bob's turn
        s.run();
        s.g.putOn(magnum, ariel); // and back in play
        assertEquals(Zone.ON_CARD, s.c(magnum).zone(), log(s));
        s.turn("Anna", Phase.UNLOCK);
        assertEquals(1, s.c(bauble).kinds.getOrDefault("gone", 0), log(s));
        assertFalse(FinalNightsRulingsTest.pending(s, "Bauble"), FinalNightsRulingsTest.pendingLabels(s) + log(s));
    }

    /** Clan Impersonation does not free a slave: Fidus made Brujah still can't bleed without a ready Tremere (LSJ 20030511). */
    @Test
    void clanImpersonationKeepsSlaveStatus() {
        Scenario s = Scenario.table("Anna", "Bob");
        int fidus = s.ready("Anna", "Fidus, The Shrunken Beast", 4);
        s.hand("Anna", "Clan Impersonation");
        s.turn("Anna", Phase.MINION).run("Anna: Fidus, The Shrunken Beast plays Clan Impersonation", "Anna: Brujah");
        assertEquals(List.of("Brujah"), s.g.clans(fidus), log(s) + asked(s));
        s.c(fidus).locked = false;
        s.turn("Anna", Phase.MINION, 6);
        Question q = s.g.next();
        assertFalse(q.options().stream().anyMatch(o -> o.label().startsWith("Fidus, The Shrunken Beast bleeds")), q.toString());
        assertTrue(q.options().stream().anyMatch(o -> o.label().startsWith("Fidus, The Shrunken Beast hunts")), q.toString());
    }

    /** Terrorists: their special is an equip action (TOM 19960130); unlocked, they may still equip a Bomb from hand that turn, not the same action (ANK 20180817). */
    @Test
    void terroristsEquipAction() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Ayelech", 4);
        int terrorists = s.ready("Anna", "Terrorists", 1);
        int bomb = s.card("Anna", "Bomb", Zone.LIBRARY);
        s.hand("Anna", "Bomb");
        s.turn("Anna", Phase.MINION).run("Anna: Terrorists action: find a bomb", "Anna: Bomb");
        assertEquals(terrorists, s.c(bomb).host(), log(s) + asked(s));
        s.c(terrorists).locked = false;
        s.turn("Anna", Phase.MINION); // the same turn, Terrorists unlocked
        Question q = s.g.next();
        assertTrue(q.options().stream().anyMatch(o -> o.label().equals("Terrorists equips with Bomb")), q.toString());
    }

    /** The Meddling of Semsith with a card's own "do not replace until after combat": the longer wins, so Dodge is replaced as the minion phase ends (LSJ 20070320-1). */
    @Test
    void meddlingOfSemsithLongestDelayWins() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Tamoszius", 4);
        s.ready("Anna", "Ayelech", 3); // the minion phase goes on
        s.ready("Bob", "Kathy Glens", 4);
        int meddling = s.card("Anna", "Meddling of Semsith, The", Zone.IN_PLAY);
        s.c(meddling).markedSeat = s.seat("Bob");
        s.hand("Bob", "Dodge", "Deflection");
        s.library("Bob", "Bonding", "Bonding", "Bonding");
        int hand = s.g.player(s.seat("Bob")).zone(Zone.HAND).size();
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius bleeds Bob", "Bob: Kathy Glens blocks", "Bob: Dodge");
        assertTrue(log(s).contains("Dodge"), log(s) + asked(s));
        assertTrue(s.g.combat == null, log(s));
        assertEquals(hand - 1, s.g.player(s.seat("Bob")).zone(Zone.HAND).size(), "not replaced after combat in the minion phase: " + log(s));
        s.run("Anna: end the minion phase");
        assertEquals(hand, s.g.player(s.seat("Bob")).zone(Zone.HAND).size(), "replaced as the minion phase ends: " + log(s));
    }

    /** Jaroslav Pascek's action has no effect on a vampire it may not target, a Secure Haven's (RTR 20080808). */
    @Test
    void jaroslavSkipsAnUntargetableVampire() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Jaroslav Pascek", 6);
        int bryan = s.ready("Bob", "Bryan Van Duesen", 5);
        int alvaro = s.ready("Bob", "Alvaro, The Scion of Angelica", 5);
        s.on("Bob", "Secure Haven", alvaro);
        s.turn("Anna", Phase.MINION).run("Anna: Jaroslav Pascek action: damage", "Anna: Bob");
        assertTrue(log(s).contains("Jaroslav"), log(s) + asked(s));
        assertEquals(4, s.c(bryan).counters, log(s));
        assertEquals(5, s.c(alvaro).counters, "untargetable, untouched: " + log(s));
    }

    /** Mask of a Thousand Faces after blocks are declined, on a bleed made unblockable for the masked vampire only (PIB 20150924-1). */
    @Test
    void maskAfterAnUnblockableBleed() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Arika", 6);
        int aaron = s.ready("Anna", "Aaron Bathurst", 4);
        s.ready("Bob", "Kathy Glens", 4);
        s.hand("Anna", "Daring the Dawn", "Mask of a Thousand Faces");
        int bob = s.pool("Bob");
        s.turn("Anna", Phase.MINION).answer("Anna: Arika bleeds Bob");
        Question q = s.g.next();
        s.answer("Anna: " + q.options().stream().filter(o -> o.label().contains("Daring the Dawn")).findFirst().orElseThrow().label());
        s.run("Anna: " + "play Mask of a Thousand Faces [obf] with Aaron Bathurst");
        assertTrue(log(s).contains("Aaron Bathurst takes over the action"), log(s) + asked(s));
        assertTrue(s.pool("Bob") < bob, log(s));
    }

    /** Guard Dogs [ANI]: the optional maneuver comes again on a second block of the same action, after Form of Mist (LSJ 20010814-2). */
    @Test
    void guardDogsSecondBlock() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Indira", 3);
        s.hand("Anna", "Form of Mist");
        int anton = s.ready("Bob", "Anton", 6);
        s.c(anton).locked = true;
        s.hand("Bob", "Guard Dogs", "Eyes of Argus");
        s.turn("Anna", Phase.MINION).run("Anna: Indira bleeds Bob", "Bob: play Guard Dogs [ANI]", "Bob: Anton blocks",
                "Bob: use an optional maneuver",
                "Anna: Form of Mist [PRO]", "Anna: yes",
                "Bob: play Eyes of Argus [AUS]", "Bob: Anton blocks", "Bob: use an optional maneuver");
        assertTrue(s.g.log().stream().filter(l -> l.startsWith("Indira is blocked by Anton")).count() == 2, log(s) + asked(s));
        assertEquals(2, s.g.log().stream().filter(l -> l.startsWith("Anton maneuvers")).count(), log(s));
    }

    /** Consecration Rites can't make the action fail while a block is attempted, nor once the block has succeeded (G00156: ANK 20260316, LSJ 20041022). */
    @Test
    void consecrationRitesNotDuringABlock() {
        Scenario s = Scenario.table("Anna", "Bob");
        int kathy = s.ready("Anna", "Kathy Glens", 4);
        s.on("Anna", "Bomb", kathy);
        s.ready("Bob", "Anton", 6);
        int ground = s.card("Bob", "Academic Hunting Ground", Zone.IN_PLAY);
        int rites = s.card("Bob", "Consecration Rites", Zone.IN_PLAY);
        s.c(rites).marked = ground;
        s.turn("Anna", Phase.MINION).run("Anna: Kathy Glens burns Bomb", "Anna: Bob", "Anna: Academic Hunting Ground",
                "Bob: Anton blocks");
        assertTrue(log(s).contains("Kathy Glens is blocked by Anton"), log(s) + asked(s));
        int block = -1;
        for (int i = 0; i < s.asked.size(); i++) {
            if (s.asked.get(i).options().stream().anyMatch(o -> o.label().equals("Anton blocks"))) {
                block = i;
                break;
            }
        }
        assertTrue(block > 0, asked(s));
        java.util.function.Predicate<Question> rites2 = x -> x.options().stream().anyMatch(o -> o.label().contains("Consecration Rites"));
        assertTrue(s.asked.subList(0, block + 1).stream().anyMatch(rites2), "offered before the block: " + asked(s));
        assertFalse(s.asked.subList(block + 1, s.asked.size()).stream().anyMatch(rites2), "not once the block is attempted: " + asked(s));
        assertEquals(Zone.IN_PLAY, s.c(rites).zone(), log(s));
    }

    /** Rapid Healing is a leave torpor action (LSJ 19980126): a vampire under Mummify [ser], which "cannot attempt a leave torpor action", can't take it. */
    @Test
    void rapidHealingIsALeaveTorporAction() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Ayelech", 3);
        int abu = s.torpor("Anna", "Abu Nuwasi", 4);
        s.hand("Anna", "Rapid Healing");
        s.turn("Anna", Phase.MINION);
        assertTrue(s.g.next().options().stream().anyMatch(o -> o.label().contains("Rapid Healing")), s.labels().toString());
        s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Ayelech", 3);
        abu = s.torpor("Anna", "Abu Nuwasi", 4);
        s.on("Bob", "Mummify", abu);
        s.hand("Anna", "Rapid Healing");
        s.turn("Anna", Phase.MINION);
        assertFalse(s.g.next().options().stream().anyMatch(o -> o.label().contains("Rapid Healing") || o.label().contains("leaves torpor")),
                s.labels().toString());
    }

    /** Wave of Insanity [DEM] is directed at every Methuselah controlling an ally: those may block, the others not (LSJ 20080809-1, RTR 20081119). */
    @Test
    void waveOfInsanityDirectedAtAllyControllers() {
        Scenario s = Scenario.table("Anna", "Bob", "Carl", "Dan");
        s.ready("Anna", "Apache Jones", 4);
        s.ready("Bob", "Kathy Glens", 4);
        s.ready("Dan", "Tamoszius", 4);
        int carlV = s.ready("Carl", "Ayelech", 4);
        int cat = s.ready("Carl", "Rock Cat", 3);
        s.hand("Anna", "Wave of Insanity");
        s.turn("Anna", Phase.MINION).run("Anna: Apache Jones plays Wave of Insanity [DEM]");
        assertTrue(log(s).contains("Wave of Insanity"), log(s) + asked(s));
        List<Integer> blockers = s.asked.stream().filter(q -> q.kind().equals("action.block")).map(Question::seat).distinct().toList();
        assertEquals(List.of(s.seat("Carl")), blockers, asked(s));
        assertTrue(s.c(cat).locked, log(s));
    }

    /** Parmenides entering a contest stays contested on his owner's side: control doesn't change (LSJ 20030304). */
    @Test
    void parmenidesContestedKeepsHisController() {
        Scenario s = Scenario.table("Anna", "Bob", "Carl");
        s.ready("Anna", "Tamoszius", 3);
        s.ready("Carl", "Parmenides", 4);
        int parmenides = s.card("Anna", "Parmenides", Zone.UNCONTROLLED);
        s.c(parmenides).counters = 4;
        s.turn("Anna", Phase.INFLUENCE).run("Anna: move Parmenides to the ready region");
        assertEquals(Zone.CONTESTED, s.c(parmenides).zone(), log(s) + asked(s));
        assertEquals(s.seat("Anna"), s.g.controller(parmenides), log(s));
    }

    /** Domain of Evernight [TEM] is played after resolution, still in the action: Marked Path can follow it (LSJ 19981028, ANK 20190425). */
    @Test
    void domainOfEvernightThenMarkedPath() {
        Scenario s = Scenario.table("Anna", "Bob");
        int synesios = s.ready("Anna", "Synesios", 8);
        s.ready("Anna", "Ayelech", 3);
        s.hand("Anna", "Domain of Evernight", "Marked Path");
        s.turn("Anna", Phase.MINION).run("Anna: Synesios bleeds Bob", "Anna: pass", "Anna: pass",
                "Anna: play Domain of Evernight [TEM] with Synesios", "Anna: play Marked Path [obf] with Synesios");
        assertTrue(log(s).contains("Domain of Evernight"), log(s) + asked(s));
        assertTrue(log(s).contains("Marked Path"), log(s) + asked(s));
        assertFalse(s.c(synesios).locked, log(s));
        assertTrue(s.g.find(synesios).isPresent() && s.c(synesios).zone() == Zone.READY, log(s));
    }

    /** Scrying of Secrets is played after resolution, and after-resolution cards can follow it (Marked Path; ANK 20190425). */
    @Test
    void scryingOfSecretsThenMarkedPath() {
        Scenario s = Scenario.table("Anna", "Bob");
        int adelaide = s.ready("Anna", "Adelaide Davis", 6);
        s.ready("Anna", "Ayelech", 3);
        s.hand("Anna", "Scrying of Secrets", "Marked Path");
        s.turn("Anna", Phase.MINION).run("Anna: Adelaide Davis bleeds Bob", "Anna: play Scrying of Secrets [aus] with Adelaide Davis",
                "Anna: play Marked Path [obf] with Adelaide Davis");
        String l = log(s);
        assertTrue(l.indexOf("Scrying of Secrets") >= 0 && l.indexOf("Marked Path") > l.indexOf("Scrying of Secrets"), l + asked(s));
        assertTrue(s.c(adelaide).attached().stream().anyMatch(c -> s.g.name(c).equals("Marked Path")), l);
    }

    /** Drawing Out the Beast [ANI]'s damage in the press step is environmental: a dodge doesn't stop it (RTR 19970630). */
    @Test
    void drawingOutTheBeastThroughADodge() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Amavi", 8);
        int kathy = s.ready("Bob", "Kathy Glens", 4);
        s.hand("Anna", "Drawing Out the Beast");
        s.hand("Bob", "Dodge");
        s.turn("Anna", Phase.MINION).run("Anna: Amavi bleeds Bob", "Bob: Kathy Glens blocks",
                "Anna: play Drawing Out the Beast [ANI] with Amavi", "Bob: strike with Dodge");
        assertTrue(log(s).contains("Dodge"), log(s) + asked(s));
        assertEquals(4 - 1, s.c(kathy).counters, "only the press step's point: " + log(s));
    }

    /** A "shuffle when burned" card discarded from hand stays in the ash heap (Akhenaten, RTR 20010711). */
    @Test
    void akhenatenDiscardedIsNotShuffled() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Ayelech", 3);
        int akh = s.card("Anna", "Akhenaten, The Sun Pharaoh", Zone.HAND);
        s.turn("Anna", Phase.DISCARD).run("Anna: discard Akhenaten");
        assertEquals(Zone.ASH_HEAP, s.c(akh).zone, log(s) + asked(s));
    }

    /** Kherebutu meets only the [nec] of a card requiring [aus][nec]: Inevitability of the Void is not his (LSJ 20011217, LSJ 20090508). */
    @Test
    void kherebutuMeetsOneDisciplineOnly() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Kherebutu", 3);
        s.ready("Anna", "Valois Sang, The Watcher", 4);
        s.hand("Anna", "Inevitability of the Void");
        s.turn("Anna", Phase.MINION).run("Anna: Kherebutu bleeds Bob");
        assertTrue(log(s).contains("Kherebutu bleeds Bob"), log(s) + asked(s));
        assertFalse(s.asked.stream().anyMatch(q -> q.options().stream().anyMatch(o -> o.label().contains("Inevitability"))), asked(s));
        s.turn("Anna", Phase.MINION, s.g.turnNumber + 2).run("Anna: Valois Sang, The Watcher bleeds Bob");
        assertTrue(s.asked.stream().anyMatch(q -> q.options().stream().anyMatch(o -> o.label().contains("Inevitability"))),
                "a vampire with both is offered it: " + asked(s));
    }

    /** Pochtli names the cards he takes back as the action is announced, before any block (LSJ 20010627). */
    @Test
    void pochtliNamesHisCardsAsAnnounced() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Pochtli", 4);
        int defl = s.card("Anna", "Deflection", Zone.ASH_HEAP);
        int bond = s.card("Anna", "Bonding", Zone.ASH_HEAP);
        s.ready("Bob", "Kathy Glens", 4);
        s.turn("Anna", Phase.MINION).run("Anna: Pochtli action: recycle two", "Anna: Deflection", "Anna: Bonding");
        List<String> kinds = s.asked.stream().map(Question::kind).toList();
        int target = kinds.indexOf("action.target");
        int block = kinds.indexOf("action.block");
        assertTrue(target >= 0 && block > target, asked(s));
        assertEquals(Zone.LIBRARY, s.c(defl).zone, log(s));
        assertEquals(Zone.LIBRARY, s.c(bond).zone, log(s));
    }

    /** Blood Brother Ambush by a Brujah antitribu leaving torpor: the blocker loses its chance of diablerie (RTR 20010711). */
    @Test
    void bloodBrotherAmbushFromTorpor() {
        Scenario s = Scenario.table("Anna", "Bob");
        int axel = s.torpor("Anna", "Axel Von Anders", 4);
        s.hand("Anna", "Blood Brother Ambush");
        int kathy = s.ready("Bob", "Kathy Glens", 4);
        s.on("Bob", "Mr. Winthrop", kathy); // +1 intercept
        s.turn("Anna", Phase.MINION).run("Anna: Axel Von Anders leaves torpor", "Bob: Kathy Glens blocks",
                "Anna: play Blood Brother Ambush");
        assertTrue(log(s).contains("Blood Brother Ambush"), log(s) + asked(s));
        assertEquals(Zone.TORPOR, s.c(axel).zone, log(s));
        assertFalse(s.asked.stream().anyMatch(q -> q.options().stream().anyMatch(o -> o.id().startsWith("diablerie:"))), asked(s));
        assertTrue(log(s).contains("combat:"), "the ally and the blocker fight: " + log(s));
    }

    /** Jalal Sayad's new combat drops Form of Mist's continuation (LSJ 19980109, RTR 20020501). */
    @Test
    void jalalSayadDropsFormOfMist() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Indira", 3);
        s.hand("Anna", "Form of Mist");
        s.ready("Bob", "Jalal Sayad", 5);
        s.turn("Anna", Phase.MINION).run("Anna: Indira bleeds Bob", "Bob: Jalal Sayad blocks",
                "Anna: Form of Mist [PRO]", "Anna: yes", "Bob: use Jalal Sayad");
        String l = log(s);
        assertTrue(l.indexOf("combat:") != l.lastIndexOf("combat:"), "a second combat: " + l + asked(s));
        assertFalse(l.contains("continues as if unblocked"), l);
        assertEquals(30, s.pool("Bob"), l);
    }

    /** Shroud Mastery [NEC] is played as the recruit is announced, not with the action modifiers after it (ANK 20190425). */
    @Test
    void shroudMasteryOnlyAsAnnounced() {
        Scenario s = Scenario.table("Anna", "Bob");
        int raphaela = s.ready("Anna", "Raphaela Giovanni", 6);
        s.ready("Anna", "Ayelech", 3);
        s.card("Anna", "Felix \"Fix\" Hessian", Zone.HAND);
        s.hand("Anna", "Shroud Mastery");
        s.turn("Anna", Phase.MINION).run("Anna: Raphaela Giovanni recruits Felix", "Anna: play Shroud Mastery [NEC]");
        assertTrue(log(s).contains("Shroud Mastery"), log(s) + asked(s));
        assertFalse(s.c(raphaela).locked, "unlocked after the successful recruit: " + log(s));

        Scenario t = Scenario.table("Anna", "Bob");
        t.ready("Anna", "Raphaela Giovanni", 6);
        t.ready("Anna", "Ayelech", 3);
        t.card("Anna", "Felix \"Fix\" Hessian", Zone.HAND);
        t.hand("Anna", "Shroud Mastery");
        t.turn("Anna", Phase.MINION).run("Anna: Raphaela Giovanni recruits Felix", "Anna: pass");
        long offers = t.asked.stream().filter(q -> q.options().stream().anyMatch(o -> o.label().contains("Shroud Mastery [NEC]"))).count();
        assertEquals(1, offers, "only in the announcement's round: " + asked(t));
    }

    /** Illegal Search and Seizure reads a weapon's current damage, struck by its bearer (RTR 19980623): Bang Nakh on a
     *  2-strength vampire inflicts 4 and may be burned, on a 1-strength one 3 and may not. */
    @Test
    void illegalSearchReadsTheCurrentDamage() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Ayelech", 3);
        int parm = s.ready("Bob", "Parmenides", 4);
        int claws = s.on("Bob", "Bang Nakh — Tiger's Claws", parm);
        s.hand("Anna", "Illegal Search and Seizure");
        s.turn("Anna", Phase.MASTER).run("Anna: Illegal Search and Seizure", "Anna: Bang Nakh");
        assertEquals(Zone.ASH_HEAP, s.c(claws).zone, log(s) + asked(s));

        Scenario t = Scenario.table("Anna", "Bob");
        t.ready("Anna", "Ayelech", 3);
        int kathy = t.ready("Bob", "Kathy Glens", 4);
        t.on("Bob", "Bang Nakh — Tiger's Claws", kathy);
        t.hand("Anna", "Illegal Search and Seizure");
        t.turn("Anna", Phase.MASTER);
        assertFalse(t.g.next().options().stream().anyMatch(o -> o.label().contains("Illegal Search")), t.labels().toString());
    }

    /** Charnas the Imp put on another Methuselah's minion is still an employ action (ANK 20230408): Set's Call [ser] steals it. */
    @Test
    void charnasOnAnotherMinionIsAnEmploy() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Ayelech", 5);
        int cao = s.ready("Bob", "Cao Nguyen", 5);
        s.on("Bob", "Mr. Winthrop", cao); // +1 intercept
        s.on("Bob", "Abbot", cao); // +1 intercept against actions directed at Bob
        int charnas = s.card("Anna", "Charnas the Imp", Zone.HAND);
        s.hand("Bob", "Set's Call");
        s.turn("Anna", Phase.MINION).run("Anna: Ayelech plays Charnas the Imp \"another's\"", "Anna: Bob", "Anna: Cao Nguyen",
                "Bob: Cao Nguyen blocks", "Bob: play Set's Call [ser]");
        assertTrue(log(s).contains("Set's Call"), log(s) + asked(s));
        assertEquals(cao, s.c(charnas).host(), log(s));
        assertEquals(s.seat("Bob"), s.g.controller(charnas), log(s));
    }

    /** Storage Annex gives the stored card to its controller's hand, whoever owns it (Agaitas's cards from the prey, PIB 20150224). */
    @Test
    void storageAnnexToTheControllersHand() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Guido Lucciano", 5);
        s.hand("Anna", "Storage Annex", "Bum's Rush");
        int prey = s.card("Bob", "Deflection", Zone.HAND);
        s.g.move(prey, Zone.HAND, s.seat("Anna")); // drawn from the prey's library (Agaitas)
        s.turn("Anna", Phase.MASTER).run("Anna: Storage Annex", "Anna: Deflection");
        assertEquals(Zone.STORED, s.c(prey).zone, log(s) + asked(s));
        s.turn("Anna", Phase.MASTER, s.g.turnNumber + 2).run("Anna: Storage Annex", "Anna: Bum's Rush", "Anna: Deflection");
        assertEquals(Zone.HAND, s.c(prey).zone, log(s) + asked(s));
        assertTrue(s.g.player(s.seat("Anna")).zone(Zone.HAND).contains(prey), "in Anna's hand, not its owner's: " + log(s));
    }

    /** A brainwashed advanced vampire can still merge with its base version in play (LSJ 20030422). */
    @Test
    void brainwashedVampireStillMerges() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.pool("Anna", 10);
        int base = s.g.newCard(200874, s.seat("Anna"), Zone.READY);
        s.c(base).counters = 4;
        int adv = s.g.newCard(200875, s.seat("Anna"), Zone.UNCONTROLLED);
        s.c(adv).counters = 2;
        s.on("Bob", "Brainwash", adv);
        s.turn("Anna", Phase.INFLUENCE);
        s.g.player(s.seat("Anna")).transfers = 4;
        s.run("Anna: merge Lucita with Lucita");
        assertEquals(adv, s.c(base).merged, log(s) + asked(s));
    }

    /** Akram's new combat drops Form of Mist's continuation (LSJ 19980109, RTR 20020501). */
    @Test
    void akramDropsFormOfMist() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Indira", 3);
        s.hand("Anna", "Form of Mist");
        s.ready("Bob", "Akram", 6);
        s.turn("Anna", Phase.MINION).run("Anna: Indira bleeds Bob", "Bob: Akram blocks",
                "Anna: Form of Mist [PRO]", "Bob: use Akram");
        String l = log(s);
        assertTrue(l.indexOf("combat:") != l.lastIndexOf("combat:"), "a second combat: " + l + asked(s));
        assertFalse(l.contains("continues as if unblocked"), l);
        assertEquals(30, s.pool("Bob"), l);
    }

    /** Akram can't begin another combat while one is queued already (Psyche!, RTR 20020501). */
    @Test
    void akramNotWithAQueuedCombat() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Indira", 3);
        s.ready("Bob", "Akram", 6);
        s.hand("Bob", "Psyche!");
        s.turn("Anna", Phase.MINION).run("Anna: Indira bleeds Bob", "Bob: Akram blocks", "Bob: pass",
                "Bob: play Psyche! [CEL]", "Bob: use Akram");
        String l = log(s);
        assertTrue(l.contains("a combat is queued"), l + asked(s));
        // not in the window where Psyche! queued its combat: only as the queued combat would end
        assertTrue(l.indexOf("Akram burns 1 blood") > l.indexOf("the queued combat begins"), l);
    }

    /** Spiritual Protector restricts only a combat a block began: Deep Song's combat leaves its opponent's equipment usable (TOM 19951208-2). */
    @Test
    void spiritualProtectorNotWithoutABlock() {
        Scenario s = Scenario.table("Anna", "Bob");
        int stan = s.ready("Anna", "Stanislava", 11);
        s.on("Anna", "Chainsaw", stan);
        int kamile = s.ready("Bob", "Kamile Paukstys", 5);
        int sp = s.on("Bob", "Spiritual Protector", kamile);
        s.c(sp).counters = 1;
        s.hand("Anna", "Deep Song");
        s.turn("Anna", Phase.MINION).run("Anna: Stanislava plays Deep Song [ANI]", "Anna: Bob", "Anna: Kamile Paukstys");
        assertTrue(log(s).contains("combat: Kamile Paukstys and Stanislava"), log(s));
        assertTrue(s.asked.stream().anyMatch(q -> q.seat() == s.seat("Anna")
                && q.options().stream().anyMatch(o -> o.label().contains("Chainsaw"))), asked(s));
    }

    /** Incriminating Videotape put on a vampire by Alastor chooses no minion, so nobody is kept from blocking (LSJ 20090506). */
    @Test
    void incriminatingVideotapePutOnChoosesNobody() {
        Scenario t = Scenario.table("Anna", "Bob", "Carol");
        int fanchon = t.ready("Anna", "Mistress Fanchon", 6);
        t.ready("Bob", "Kathy Glens", 4);
        t.hand("Anna", "Alastor");
        t.library("Anna", "Deflection");
        int tape = t.card("Anna", "Incriminating Videotape", Zone.LIBRARY);
        t.pool("Anna", 20);
        t.turn("Anna", Phase.MINION).run("Anna: Mistress Fanchon plays Alastor", "Anna: Mistress Fanchon",
                "Anna: Mistress Fanchon: 4 votes for", "Anna: yes", "Anna: Incriminating Videotape");
        assertEquals(fanchon, t.c(tape).host(), log(t) + asked(t));
        assertEquals(-1, t.c(tape).marked, "no minion chosen: " + log(t));
    }

    /** The Treatment works only while its vampire is a prince: not once the title is lost, again once it is regained (LSJ 19980209). */
    @Test
    void treatmentFollowsThePrinceTitle() {
        Scenario s = Scenario.table("Anna", "Bob");
        int ay = s.ready("Anna", "Ayelech", 4);
        int praxis = s.on("Anna", "Praxis Seizure: Berlin", ay);
        s.on("Bob", "Treatment, The", ay);
        assertEquals("prince", s.g.title(ay));
        s.c(ay).locked = true;
        s.turn("Anna", Phase.UNLOCK).run();
        assertEquals(4 - 1, s.c(ay).counters, "a prince unlocking: " + log(s));
        s.g.burn(praxis);
        assertFalse("prince".equals(s.g.title(ay)), s.g.title(ay));
        s.c(ay).locked = true;
        s.turn("Anna", Phase.UNLOCK, s.g.turnNumber + 2).run();
        assertFalse(s.c(ay).locked, log(s));
        assertEquals(3, s.c(ay).counters, "no longer a prince: " + log(s));
        s.on("Anna", "Praxis Seizure: Cairo", ay);
        s.c(ay).locked = true;
        s.turn("Anna", Phase.UNLOCK, s.g.turnNumber + 2).run();
        assertEquals(3 - 1, s.c(ay).counters, "a prince again: " + log(s));
    }

    /** An ally brought back by Compel the Spirit [NEC] is a new ally: it may take an action its previous incarnation took this turn (LSJ 20010627). */
    @Test
    void compelledAllyIsNew() {
        Scenario s = Scenario.table("Anna", "Bob");
        int rudolfo = s.ready("Anna", "Rudolfo Giovanni", 4);
        int garou = s.ready("Anna", "Renegade Garou", 1); // burned by Kathy's hand strike
        s.ready("Bob", "Kathy Glens", 4);
        s.hand("Anna", "Bum's Rush", "Bum's Rush", "Compel the Spirit");
        s.turn("Anna", Phase.MINION).run("Anna: Renegade Garou plays Bum's Rush", "Anna: Bob", "Anna: Kathy Glens");
        assertEquals(Zone.ASH_HEAP, s.c(garou).zone, log(s) + asked(s));
        s.run("Anna: Rudolfo Giovanni plays Compel the Spirit [NEC]", "Anna: Renegade Garou");
        assertEquals(Zone.READY, s.c(garou).zone, log(s) + asked(s));
        assertTrue(offered(s, "Anna", "Renegade Garou plays Bum's Rush"), asked(s));
    }

    /** Frenzy stops only later uses of equipment: a Sniper Rifle that set long range before it keeps the range (TOM 19960326). */
    @Test
    void frenzyKeepsEquipmentUsedBefore() {
        Scenario s = Scenario.table("Anna", "Bob", "Carl");
        s.ready("Anna", "Tamoszius", 5);
        int kathy = s.ready("Bob", "Kathy Glens", 5);
        s.on("Bob", "Sniper Rifle", kathy);
        s.hand("Carl", "Frenzy");
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius bleeds Bob", "Bob: Kathy Glens blocks", "Bob: set long range",
                "Carl: play Frenzy", "Carl: Kathy Glens");
        String l = log(s);
        assertTrue(l.contains("Frenzy"), l + asked(s));
        assertTrue(l.indexOf("range: long") > 0, l);
        assertFalse(l.contains("Kathy Glens strikes: Sniper Rifle"), "the rifle can't be used after Frenzy: " + l);
    }

    /** Charnas the Imp put into play another way (Compel the Spirit [NEC]) goes on the acting minion, never another's (LSJ 20090824). */
    @Test
    void charnasPutInPlayGoesOnTheActingMinion() {
        Scenario s = Scenario.table("Anna", "Bob");
        int rudolfo = s.ready("Anna", "Rudolfo Giovanni", 4);
        s.ready("Bob", "Kathy Glens", 4);
        int charnas = s.on("Anna", "Charnas the Imp", rudolfo);
        s.g.burn(charnas);
        s.hand("Anna", "Compel the Spirit");
        s.turn("Anna", Phase.MINION).run("Anna: Rudolfo Giovanni plays Compel the Spirit [NEC]", "Anna: Charnas the Imp");
        assertEquals(rudolfo, s.c(charnas).host(), log(s) + asked(s));
    }

    /** A minion attempting to block before Mask of a Thousand Faces is still attempting to block after it (LSJ 19990106). */
    @Test
    void maskKeepsTheBlockAttempt() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Tamoszius", 5);
        s.ready("Anna", "Agrippina", 5);
        int kathy = s.ready("Bob", "Kathy Glens", 4);
        s.on("Bob", "Mr. Winthrop", kathy); // +1 intercept against [OBF]'s +1 stealth
        s.hand("Anna", "Mask of a Thousand Faces");
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius bleeds Bob", "Bob: Kathy Glens blocks",
                "Anna: play Mask of a Thousand Faces [OBF] with Agrippina");
        String l = log(s);
        assertTrue(l.contains("Agrippina takes over the action"), l + asked(s));
        assertTrue(l.contains("Agrippina is blocked by Kathy Glens"), l + asked(s));
    }

    /** The political action card's requirements don't make Charming Lobby an action requiring an Anarch: no CrimethInc. (LSJ 20100725). */
    @Test
    void charmingLobbyDoesNotRequireTheCardsSect() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Crystal Lynn", 6);
        s.ready("Bob", "Kathy Glens", 4);
        s.hand("Anna", "Anarch Salon", "Charming Lobby", "CrimethInc.");
        s.turn("Anna", Phase.MINION).run("Anna: Crystal Lynn plays Charming Lobby [pre]", "Anna: Anarch Salon",
                "Anna: Anarch Salon: 1 vote for");
        assertTrue(log(s).contains("referendum passes"), log(s) + asked(s));
        assertFalse(s.asked.stream().anyMatch(q -> q.options().stream().anyMatch(o -> o.label().contains("CrimethInc."))), asked(s));

        Scenario t = Scenario.table("Anna", "Bob");
        t.ready("Anna", "Crystal Lynn", 6);
        t.ready("Bob", "Kathy Glens", 4);
        t.hand("Anna", "Anarch Salon", "CrimethInc.");
        t.turn("Anna", Phase.MINION).run("Anna: Crystal Lynn plays Anarch Salon", "Anna: Anarch Salon: 1 vote for");
        assertTrue(t.asked.stream().anyMatch(q -> q.options().stream().anyMatch(o -> o.label().contains("CrimethInc."))), log(t) + asked(t));
    }

    /** Siren's Lure's combat does not occur if the action ends before it resolves (The Kiss of Ra, LSJ 20090826). */
    @Test
    void sirensLureNotWhenTheActionEnds() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Erlik", 4);
        s.ready("Anna", "Delilah Monroe", 5);
        int kathy = s.ready("Bob", "Kathy Glens", 4);
        s.ready("Bob", "Ayelech", 3);
        s.hand("Anna", "Siren's Lure", "Kiss of Ra, The");
        s.turn("Anna", Phase.MINION).run("Anna: Erlik bleeds Bob", "Bob: Kathy Glens blocks",
                "Anna: play Siren's Lure [mel] with Delilah Monroe", "Bob: Ayelech blocks", "Anna: play Kiss of Ra, The [for]");
        String l = log(s);
        assertTrue(l.contains("Siren's Lure"), l + asked(s));
        assertTrue(l.contains("Kiss of Ra"), l + asked(s));
        assertFalse(l.contains("combat: Delilah Monroe") || l.contains("combat: Kathy Glens and Delilah"), l);
    }

    /** An ally taken with The Art of Love is used in the discard phase before it goes back; lost before then, it doesn't go back (ANK 20210313). */
    @Test
    void artOfLoveAllyLostIsNotReturned() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Amber", 6);
        int garou = s.ready("Bob", "Gargoyle Slave", 3);
        s.hand("Anna", "Art of Love, The");
        s.turn("Anna", Phase.MASTER).run("Anna: play Art of Love, The", "Anna: Gargoyle Slave");
        assertEquals(s.seat("Anna"), s.g.controller(garou), log(s) + asked(s));
        s.g.burn(garou);
        s.run("Anna: end the minion phase");
        assertEquals(Zone.ASH_HEAP, s.c(garou).zone, log(s));
        assertEquals(s.seat("Bob"), s.c(garou).owner, log(s));
        assertTrue(s.g.player(s.seat("Bob")).zone(Zone.ASH_HEAP).contains(garou), log(s));
    }

    /** A strike's additional damage has the base damage's properties: Cauldron of Blood's +2 is aggravated with Claws of the Dead (TOM 19960225). */
    @Test
    void cauldronBonusIsAggravatedToo() {
        Scenario s = Scenario.table("Anna", "Bob", "Carl");
        s.ready("Anna", "Crow", 4);
        int kathy = s.ready("Bob", "Kathy Glens", 2); // 1 left after round 1
        s.hand("Anna", "Cauldron of Blood", "Claws of the Dead");
        s.hand("Carl", "Frenzy");
        s.turn("Anna", Phase.MINION).run("Anna: Crow bleeds Bob", "Bob: Kathy Glens blocks", "Carl: play Frenzy", "Carl: Kathy Glens",
                "Anna: Cauldron of Blood [tha]", "Anna: play Claws of the Dead [pro]");
        String l = log(s);
        assertTrue(l.contains("round 2"), l + asked(s));
        assertTrue(l.contains("Cauldron of Blood"), l + asked(s));
        // all 3 points aggravated: the first wounds her, the next two need 2 blood she lacks, so she burns (Rulebook
        // p. 32); with the +2 normal she would mend 1, be wounded by the rest and only go to torpor
        assertEquals(Zone.ASH_HEAP, s.c(kathy).zone, l);
    }

    /** Watenda can use his ability while he is going to torpor: he cancels Decapitate [POT] (LSJ 20021007). */
    @Test
    void watendaCancelsWhileGoingToTorpor() {
        Scenario s = Scenario.table("Anna", "Bob");
        int calebos = s.ready("Anna", "Calebos", 8);
        s.on("Anna", "Flamethrower", calebos);
        s.hand("Anna", "Decapitate");
        int watenda = s.ready("Bob", "Watenda", 3);
        s.turn("Anna", Phase.MINION).run("Anna: Calebos bleeds Bob", "Bob: Watenda blocks",
                "Anna: Flamethrower: 2R aggravated damage", "Anna: Decapitate [POT]", "Bob: use Watenda \"cancel\"");
        String l = log(s);
        assertTrue(s.g.log().stream().anyMatch(x -> x.contains("Decapitate") && x.contains("cancel")), l + asked(s));
        assertEquals(Zone.TORPOR, s.c(watenda).zone, l + asked(s));
    }

    /** Cards the Meddling of Semsith keeps from being replaced count against the hand size: the hand rule draws nothing for them (ANK 20180318). */
    @Test
    void meddlingOfSemsithUnreplacedCountAgainstHandSize() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Tamoszius", 4);
        s.ready("Anna", "Ayelech", 3); // the minion phase goes on
        s.ready("Bob", "Kathy Glens", 4);
        int meddling = s.card("Anna", "Meddling of Semsith, The", Zone.IN_PLAY);
        s.c(meddling).markedSeat = s.seat("Bob");
        s.hand("Bob", "Dodge", "Deflection", "Deflection", "Deflection", "Deflection", "Deflection", "Deflection");
        s.library("Bob", "Bonding", "Bonding", "Bonding", "Bonding");
        s.g.handRule = true;
        int hand = s.g.player(s.seat("Bob")).zone(Zone.HAND).size();
        assertEquals(s.g.handSize(s.seat("Bob")), hand);
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius bleeds Bob", "Bob: Kathy Glens blocks", "Bob: Dodge");
        assertTrue(log(s).contains("Dodge"), log(s) + asked(s));
        assertEquals(hand - 1, s.g.player(s.seat("Bob")).zone(Zone.HAND).size(), "no draw up in the minion phase: " + log(s) + asked(s));
        s.run("Anna: end the minion phase");
        assertEquals(hand, s.g.player(s.seat("Bob")).zone(Zone.HAND).size(), log(s));
    }

    /**
     * Blood of Acid's damage comes after the strike damage, with a prevention pass of its own: one Indomitability [for]
     * prevents the strike's point, not the acid's too (ANK 20200517-2, ANK 20170427).
     */
    @Test
    void bloodOfAcidNeedsItsOwnPrevention() {
        Scenario s = Scenario.table("Anna", "Bob");
        int v = s.ready("Anna", "Aaron Bathurst", 4);
        s.hand("Anna", "Indomitability");
        s.ready("Bob", "Lolita Houston", 6);
        s.hand("Bob", "Blood of Acid");
        s.turn("Anna", Phase.MINION).run("Anna: Aaron Bathurst bleeds Bob", "Bob: Lolita Houston blocks",
                "Bob: play Blood of Acid [vic]", "Anna: play Indomitability [for]");
        String l = log(s);
        assertTrue(l.contains("Blood of Acid") && l.contains("Indomitability"), l + asked(s));
        assertEquals(4 - 1, s.c(v).counters, "the strike's point prevented, the acid's mended: " + l + asked(s));
    }

    /** Jalal Sayad can't start a new combat while one is queued (Psyche!, RTR 20020501): only once the queued one is over. */
    @Test
    void jalalSayadNotWithAQueuedCombat() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Indira", 3);
        s.ready("Bob", "Jalal Sayad", 6);
        s.hand("Bob", "Psyche!");
        s.turn("Anna", Phase.MINION).run("Anna: Indira bleeds Bob", "Bob: Jalal Sayad blocks", "Bob: pass",
                "Bob: play Psyche! [CEL]", "Bob: use Jalal Sayad");
        String l = log(s);
        assertTrue(l.contains("a combat is queued"), l + asked(s));
        assertTrue(l.indexOf("Jalal Sayad burns 1 blood") > l.indexOf("the queued combat begins"), l + asked(s));
    }

    /**
     * Brother's Blood is played by a Blood Brother outside the combat, of the circle of one in it, even before any damage
     * (LSJ 20100527): [SAN] goes on the vampire after strikes are chosen.
     */
    @Test
    void brothersBloodBeforeAnyDamage() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Karl", 6);
        int ilse = s.ready("Anna", "Ilse", 6);
        s.ready("Bob", "Kathy Glens", 4);
        s.hand("Anna", "Brother's Blood");
        s.turn("Anna", Phase.MINION).run("Anna: Karl bleeds Bob", "Bob: Kathy Glens blocks", "Anna: play Brother's Blood [SAN] with Ilse");
        int bb = ArikaTurboTest.find(s, "Brother's Blood");
        assertEquals(ilse, s.c(bb).host(), log(s) + asked(s));
    }

    /** Herald of Topheth plays Charming Lobby [pre] as a vampire and calls the referendum of a political action card in hand (RTR 20020501). */
    @Test
    void heraldOfTophethCallsAReferendumWithCharmingLobby() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Herald of Topheth", 5);
        s.ready("Bob", "Kathy Glens", 4);
        s.hand("Anna", "Kine Resources Contested", "Charming Lobby");
        s.turn("Anna", Phase.MINION).run("Anna: Herald of Topheth plays Charming Lobby [pre]", "Anna: Kine Resources Contested");
        for (int i = 0; i < 10 && s.pending() != null && s.pending().kind().equals("effect.allocate"); i++) {
            s.g.answer(s.pending().options().getFirst().id());
        }
        s.run("Anna: Kine Resources Contested: 1 vote for");
        assertTrue(log(s).contains("referendum passes"), log(s) + asked(s));
    }

    /** Draught of the Soul on a diablerie is played before the blood hunt (RTR 19991206). */
    @Test
    void draughtOfTheSoulBeforeTheBloodHunt() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Rodrigo", 4);
        s.hand("Anna", "Draught of the Soul");
        s.torpor("Bob", "Kathy Glens", 2);
        s.turn("Anna", Phase.MINION).run("Anna: Rodrigo diablerises Kathy Glens", "Anna: play Draught of the Soul [qui] with Rodrigo");
        String l = log(s);
        int draught = l.indexOf("Draught of the Soul");
        int hunt = l.indexOf("blood hunt");
        assertTrue(draught >= 0 && hunt > draught, l + asked(s));
    }

    /** Shackles of Enkidu put on a minion that cannot have equipment are burned (LSJ 19980831). */
    @Test
    void shacklesBurnedOnAMinionWithoutEquipment() {
        Scenario s = Scenario.table("Anna", "Bob");
        int beast = s.ready("Anna", "Beast, The Leatherface of Detroit", 5);
        int kathy = s.ready("Bob", "Kathy Glens", 5);
        int shackles = s.on("Bob", "Shackles of Enkidu", kathy);
        s.turn("Anna", Phase.MINION).run("Anna: Beast, The Leatherface of Detroit bleeds Bob", "Bob: Kathy Glens blocks",
                "Bob: use Shackles of Enkidu");
        String l = log(s);
        assertTrue(l.contains("Shackles"), l + asked(s));
        assertEquals(Zone.ASH_HEAP, s.c(shackles).zone, l + asked(s));
    }

    /**
     * Siren's Lure's combat after resolution is still part of the action (ANK 20170918-2): Heidelberg Castle, which
     * can't be used during an action, is offered only between actions.
     */
    @Test
    void sirensLureCombatIsPartOfTheAction() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Tamoszius", 4);
        s.ready("Anna", "Angela Preston", 5);
        s.card("Anna", "Heidelberg Castle, Germany", Zone.IN_PLAY);
        s.ready("Bob", "Kathy Glens", 5);
        s.hand("Anna", "Siren's Lure");
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius bleeds Bob", "Bob: Kathy Glens blocks",
                "Anna: play Siren's Lure [mel] with Angela Preston");
        assertTrue(log(s).contains("combat: Angela Preston and Kathy Glens"), log(s) + asked(s));
        boolean seen = false;
        for (Question q : s.asked) {
            boolean heidelberg = q.options().stream().anyMatch(o -> o.label().contains("Heidelberg"));
            seen |= heidelberg;
            assertTrue(!heidelberg || q.kind().startsWith("minion") || q.kind().startsWith("phase"), q.kind() + ": " + log(s));
        }
        assertTrue(seen, "offered between actions: " + asked(s));
    }

    /** While Siren's Lure's combat waits, no other effect may queue a combat: Psyche! [CEL] is not offered in a block's combat before it (LSJ 20021121). */
    @Test
    void sirensLureKeepsOutPsyche() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Tamoszius", 5);
        s.ready("Anna", "Delilah Monroe", 5);
        s.ready("Bob", "Kathy Glens", 4);
        s.ready("Bob", "Ayelech", 3);
        s.hand("Anna", "Siren's Lure", "Psyche!");
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius bleeds Bob", "Bob: Kathy Glens blocks",
                "Anna: play Siren's Lure [mel] with Delilah Monroe", "Bob: Ayelech blocks");
        String l = log(s);
        assertTrue(l.contains("combat: Tamoszius and Ayelech"), l + asked(s));
        assertTrue(s.asked.stream().noneMatch(q -> q.options().stream().anyMatch(o -> o.label().contains("Psyche! [CEL]"))), asked(s));
        assertTrue(l.contains("combat: Delilah Monroe and Kathy Glens") || l.contains("combat: Kathy Glens and Delilah Monroe"), l);
    }

    /** Shackles of Enkidu taken by diablerie still hold the minion they are on: it doesn't unlock (LSJ 19990602). */
    @Test
    void shacklesTakenByDiablerieHoldTheDiablerist() {
        Scenario s = Scenario.table("Anna", "Bob");
        int rodrigo = s.ready("Anna", "Rodrigo", 4);
        int kathy = s.torpor("Bob", "Kathy Glens", 2);
        int shackles = s.on("Anna", "Shackles of Enkidu", kathy);
        s.c(shackles).kinds.put("shackled", 1);
        s.turn("Anna", Phase.MINION).run("Anna: Rodrigo diablerises Kathy Glens", "Anna: Rodrigo takes Shackles of Enkidu");
        assertEquals(rodrigo, s.c(shackles).host(), log(s) + asked(s));
        s.turn("Anna", Phase.UNLOCK).run();
        assertTrue(s.c(rodrigo).locked, log(s));
    }

    /**
     * Horrid Reality's weapon is burned at the end of combat even when it is no longer on the minion: a Wooden Stake
     * that moved onto the staked vampire (LSJ 20001019).
     */
    @Test
    void horridRealityBurnsAMovedWeapon() {
        Scenario s = Scenario.table("Anna", "Bob");
        int timothy = s.ready("Anna", "Timothy Crowley", 6);
        s.ready("Bob", "Salbatore Bokkengro", 6);
        s.library("Bob", "Kevlar Vest", "Wooden Stake", "Kevlar Vest");
        s.hand("Bob", "Horrid Reality", "Boxed In");
        s.turn("Anna", Phase.MINION).run("Anna: Timothy Crowley bleeds Bob", "Bob: Salbatore Bokkengro blocks",
                "Bob: play Horrid Reality [chi] with Salbatore Bokkengro", "Bob: Wooden Stake", "Bob: Boxed In", "Bob: Wooden Stake");
        int stake = ArikaTurboTest.find(s, "Wooden Stake");
        String l = log(s);
        assertTrue(l.contains("Wooden Stake"), l + asked(s));
        assertEquals(Zone.TORPOR, s.c(timothy).zone, l + asked(s));
        assertEquals(Zone.ASH_HEAP, s.c(stake).zone, l + asked(s));
    }

    /**
     * Reality Mirror gives only the Discipline: a card's other requirements stand, so a Sabbat vampire can't play
     * Hell-for-Leather, which requires an Anarch, from the opposing ash heap (LSJ 20020426).
     */
    @Test
    void realityMirrorKeepsOtherRequirements() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Ellen Fence, the Tracker", 8);
        int dolphin = s.ready("Bob", "Dolphin Black", 6);
        s.c(dolphin).locked = true;
        s.card("Anna", "Hell-for-Leather", Zone.ASH_HEAP);
        s.card("Anna", "Claws of the Dead", Zone.ASH_HEAP);
        s.hand("Bob", "Reality Mirror");
        s.turn("Anna", Phase.MINION).run("Anna: Ellen Fence, the Tracker action: enter combat", "Anna: Bob", "Anna: Dolphin",
                "Bob: play Reality Mirror", "Bob: Hell-for-Leather");
        String l = log(s);
        assertTrue(l.contains("Dolphin Black may play Hell-for-Leather"), l + asked(s));
        assertTrue(s.asked.stream().noneMatch(q -> q.seat() == 1
                && q.options().stream().anyMatch(o -> o.label().startsWith("play Hell-for-Leather"))), asked(s));
    }

    /**
     * Spirit Marionette [OBE]: the "after resolution" cards of the forced bleed come before the vampire goes back, so
     * its taker plays Scrying of Secrets with it (LSJ 20030219).
     */
    @Test
    void spiritMarionetteAfterResolutionBeforeReturning() {
        Scenario s = Scenario.table("Anna", "Bob", "Carl");
        s.ready("Anna", "Saulot, The Wanderer", 6);
        s.ready("Anna", "Neighbor John", 4);
        int tamoszius = s.ready("Bob", "Tamoszius", 3);
        s.library("Bob", "Kevlar Vest", "Kevlar Vest");
        s.hand("Anna", "Spirit Marionette", "Scrying of Secrets");
        s.turn("Anna", Phase.MINION).run("Anna: Saulot, The Wanderer plays Spirit Marionette [OBE]", "Anna: Bob", "Anna: Tamoszius",
                "Anna: Tamoszius bleeds Bob", "Anna: play Scrying of Secrets [aus] with Tamoszius");
        String l = log(s);
        assertTrue(l.contains("Scrying of Secrets"), l + asked(s));
        assertEquals(s.seat("Bob"), s.g.controller(tamoszius), "back after the action: " + l);
    }

    /**
     * Mask of a Thousand Faces needs a vampire capable of the action: Agrippina, with no Dominate, can't take over a
     * Govern the Unaligned; Tamoszius's bleed she can (RTR 19980623).
     */
    @Test
    void maskNeedsAVampireThatCanTakeTheAction() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Timothy Crowley", 5);
        s.ready("Anna", "Agrippina", 5);
        s.ready("Bob", "Kathy Glens", 4);
        s.hand("Anna", "Govern the Unaligned", "Mask of a Thousand Faces");
        s.turn("Anna", Phase.MINION).run("Anna: Timothy Crowley plays Govern the Unaligned [dom]", "Bob: Kathy Glens blocks");
        String l = log(s);
        assertTrue(l.contains("Timothy Crowley is blocked by Kathy Glens"), l + asked(s));
        assertTrue(s.asked.stream().noneMatch(q -> q.options().stream().anyMatch(o -> o.label().contains("Mask of a Thousand Faces"))),
                asked(s));
        // the control: the same table with a basic bleed, which Agrippina can take
        Scenario c = Scenario.table("Anna", "Bob");
        c.ready("Anna", "Timothy Crowley", 5);
        c.ready("Anna", "Agrippina", 5);
        c.ready("Bob", "Kathy Glens", 4);
        c.hand("Anna", "Mask of a Thousand Faces");
        c.turn("Anna", Phase.MINION).run("Anna: Timothy Crowley bleeds Bob", "Bob: Kathy Glens blocks");
        assertTrue(c.asked.stream().anyMatch(q -> q.options().stream().anyMatch(o -> o.label().contains("Mask of a Thousand Faces"))),
                asked(c));
        assertTrue(log(c).contains("Timothy Crowley is blocked by Kathy Glens"), log(c));
    }

    /**
     * Shadow Court Satyr may use any one Discipline effect of a split card on him (LSJ 20021210-2), and only in
     * combat (LSJ 20060502).
     */
    @Test
    void satyrUsesAnyModeOnlyInCombat() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Tamoszius", 3);
        int satyr = s.ready("Bob", "Shadow Court Satyr", 3);
        int card = s.card("Bob", "Compress", Zone.HAND);
        s.g.store(card, satyr);
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius bleeds Bob", "Bob: Shadow Court Satyr blocks",
                "Bob: strike with Compress [thn]");
        String l = log(s);
        assertTrue(l.contains("Compress"), l + asked(s));
        boolean both = false;
        for (Question q : s.asked) {
            boolean pot = q.options().stream().anyMatch(o -> o.label().contains("Compress [pot]"));
            boolean thn = q.options().stream().anyMatch(o -> o.label().contains("Compress [thn]"));
            both |= pot && thn;
            assertTrue(!(pot || thn) || q.kind().startsWith("combat"), q.kind() + ": " + asked(s));
        }
        assertTrue(both, asked(s));
    }

    /** Shadow Court Satyr plays the card on him as a vampire even when it requires no Discipline: Boxed In's press (LSJ 20010716). */
    @Test
    void satyrUsesACardWithNoDiscipline() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Tamoszius", 3);
        int satyr = s.ready("Bob", "Shadow Court Satyr", 3);
        int card = s.card("Bob", "Boxed In", Zone.HAND);
        s.g.store(card, satyr);
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius bleeds Bob", "Bob: Shadow Court Satyr blocks", "Bob: play Boxed In");
        assertTrue(log(s).contains("round 2"), log(s) + asked(s));
        assertEquals(Zone.STORED, s.c(card).zone(), log(s));
    }

    /** The card Shadow Court Satyr uses is not played from hand, so it can't be cancelled as it is played: no Bollix [pre] against his grapple (LSJ 20010716). */
    @Test
    void satyrsCardIsNotCancelledAsPlayed() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Leumeah", 4);
        int satyr = s.ready("Bob", "Shadow Court Satyr", 3);
        int grapple = s.card("Bob", "Test Grapple", Zone.HAND);
        s.g.store(grapple, satyr);
        s.hand("Anna", "Bollix");
        s.turn("Anna", Phase.MINION).run("Anna: Leumeah bleeds Bob", "Bob: Shadow Court Satyr blocks",
                "Bob: strike with Test Grapple");
        String l = log(s);
        assertTrue(l.contains("Test Grapple"), l + asked(s));
        assertTrue(s.asked.stream().noneMatch(q -> q.options().stream().anyMatch(o -> o.label().contains("Bollix [pre]"))), asked(s));
        assertEquals(Zone.STORED, s.c(grapple).zone(), l);
    }

    /** A card that turns damage aggravated turns Alejandro Aguirre's too: under Dawn Operation his 1 damage before range sends a vampire to torpor (ANK 20210620). */
    @Test
    void alejandroAguirreAggravatedByDawnOperation() {
        Scenario s = Scenario.table("Anna", "Bob", "Carl");
        s.ready("Anna", "Amavi", 8);
        int kathy = s.ready("Bob", "Kathy Glens", 1);
        s.ready("Carl", "Alejandro Aguirre", 4);
        s.hand("Anna", "Dawn Operation");
        s.turn("Anna", Phase.MINION).run("Anna: Amavi bleeds Bob", "Anna: play Dawn Operation [FOR] with Amavi",
                "Bob: Kathy Glens blocks", "Carl: use Alejandro Aguirre");
        String l = log(s);
        assertTrue(l.contains("Alejandro"), l + asked(s));
        assertEquals(Zone.TORPOR, s.c(kathy).zone, l);
        assertFalse(l.contains("range:"), "torpor before range, so no round: " + l);
    }

    /** Shroud Mastery [NEC]: the recruit's ally card is replaced as the action is announced, before Shroud Mastery is played (ANK 20181208). */
    @Test
    void shroudMasteryAfterTheReplacement() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Raphaela Giovanni", 6);
        s.ready("Anna", "Ayelech", 3);
        s.card("Anna", "Felix \"Fix\" Hessian", Zone.HAND);
        s.hand("Anna", "Shroud Mastery");
        int top = s.card("Anna", "Kevlar Vest", Zone.LIBRARY);
        s.turn("Anna", Phase.MINION).answer("Anna: Raphaela Giovanni recruits Felix");
        Question q = s.g.next();
        for (int i = 0; i < 20 && q.options().stream().noneMatch(o -> o.label().contains("Shroud Mastery [NEC]")); i++) {
            s.g.answer(q.options().stream().filter(o -> o.id().startsWith("pass")).findFirst().orElseThrow().id());
            q = s.g.next();
        }
        assertNotNull(q, log(s));
        assertTrue(q.options().stream().anyMatch(o -> o.label().contains("Shroud Mastery [NEC]")), q.toString());
        assertEquals(Zone.HAND, s.c(top).zone, "drawn for Felix before Shroud Mastery: " + log(s));
    }

    /**
     * A second Jimmy Dunn brought out during an action burns the first, but the acting vampire is not burning him
     * (LSJ 19990719): Soul Stealing [nec] is not offered after Possession [NEC] brings one back.
     */
    @Test
    void jimmyDunnBurnedByPossessionIsNotTheActorsBurn() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Raphaela Giovanni", 6);
        int first = s.ready("Bob", "Jimmy Dunn", 2);
        int second = s.card("Anna", "Jimmy Dunn", Zone.ASH_HEAP);
        s.hand("Anna", "Possession", "Soul Stealing");
        s.turn("Anna", Phase.MINION).run("Anna: Raphaela Giovanni plays Possession [NEC]", "Anna: Jimmy Dunn");
        String l = log(s);
        assertEquals(Zone.READY, s.c(second).zone, l + asked(s));
        assertEquals(Zone.ASH_HEAP, s.c(first).zone, l + asked(s));
        assertTrue(s.asked.stream().noneMatch(q -> q.options().stream().anyMatch(o -> o.label().contains("Soul Stealing"))), asked(s));
    }

    /** Both combatants playing Blissful Agony [VAL]: one resolves, here the acting minion's, and the other is lost (PIB 20120225). */
    @Test
    void blissfulAgonyTwiceOnlyOneResolves() {
        Scenario s = Scenario.table("Anna", "Bob", "Carl");
        s.ready("Anna", "Ariel", 6);
        s.ready("Bob", "Lailah", 6);
        s.ready("Carl", "Kathy Glens", 4);
        s.ready("Carl", "Ayelech", 4);
        s.hand("Anna", "Blissful Agony");
        s.hand("Bob", "Blissful Agony");
        s.turn("Anna", Phase.MINION).run("Anna: Ariel bleeds Bob", "Bob: Lailah blocks",
                "Anna: strike with Blissful Agony [VAL]", "Bob: strike with Blissful Agony [VAL]",
                "Anna: Ariel's strike first", "Anna: Kathy Glens");
        String l = log(s);
        int combats = l.split("combat: ", -1).length - 1;
        assertEquals(2, combats, "the block's and one more: " + l + asked(s));
    }

    /**
     * Both combatants' Blissful Agony [VAL]: the acting Methuselah decides which resolves first, and the other is lost
     * (PIB 20120225): Anna lets Lailah's resolve, so Bob moves Ariel into a combat with Ayelech.
     */
    @Test
    void blissfulAgonyTwiceActingMethuselahChooses() {
        Scenario s = Scenario.table("Anna", "Bob", "Carl");
        s.ready("Anna", "Ariel", 6);
        s.ready("Bob", "Lailah", 6);
        s.ready("Carl", "Kathy Glens", 4);
        s.ready("Carl", "Ayelech", 4);
        s.hand("Anna", "Blissful Agony");
        s.hand("Bob", "Blissful Agony");
        s.turn("Anna", Phase.MINION).run("Anna: Ariel bleeds Bob", "Bob: Lailah blocks",
                "Anna: strike with Blissful Agony [VAL]", "Bob: strike with Blissful Agony [VAL]",
                "Anna: Lailah's strike first", "Bob: Ayelech");
        String l = log(s);
        assertTrue(s.asked.stream().anyMatch(q -> q.kind().equals("combat.resolve_order")), l + asked(s));
        assertEquals(2, l.split("combat: ", -1).length - 1, l + asked(s));
        assertTrue(l.contains("combat: Ariel and Ayelech") || l.contains("combat: Ayelech and Ariel"), l);
    }

    /**
     * A card that gives two actions gives two different actions (G00035, LSJ 20100909): Archon's bearer, unlocked by
     * Freak Drive after entering combat, may still call the referendum to burn it, but not enter combat again.
     */
    @Test
    void archonsTwoActionsAreNotTheSame() {
        Scenario s = Scenario.table("Anna", "Bob");
        int timothy = s.ready("Anna", "Timothy Crowley", 6);
        s.on("Anna", "Archon", timothy);
        s.ready("Bob", "Kathy Glens", 3);
        s.hand("Anna", "Freak Drive");
        s.turn("Anna", Phase.MINION).run("Anna: Timothy Crowley others Archon", "Anna: Bob", "Anna: Kathy Glens",
                "Anna: play Freak Drive [for]");
        assertFalse(s.c(timothy).locked, log(s) + asked(s));
        Question q = s.g.next();
        assertTrue(q.options().stream().anyMatch(o -> o.label().equals("Timothy Crowley calls a referendum on Archon")), q.toString());
        assertTrue(q.options().stream().noneMatch(o -> o.label().equals("Timothy Crowley others Archon")), q.toString());
    }

    /**
     * Equipment Lucian steals cannot be used until the next round (LSJ 19980206): the Kevlar Vest he takes doesn't
     * prevent the hand strike that resolves with his steal.
     */
    @Test
    void lucianStolenEquipmentUnusableThisRound() {
        Scenario s = Scenario.table("Anna", "Bob");
        int lucian = s.ready("Anna", "Lucian", 10);
        int tamoszius = s.ready("Bob", "Tamoszius", 3);
        int vest = s.on("Bob", "Kevlar Vest", tamoszius);
        s.turn("Anna", Phase.MINION).run("Anna: Lucian bleeds Bob", "Bob: Tamoszius blocks", "Anna: steal equipment",
                "Anna: Kevlar Vest");
        assertEquals(lucian, s.c(vest).host, log(s));
        assertTrue(s.asked.stream().filter(q -> q.seat() == 0)
                .noneMatch(q -> q.options().stream().anyMatch(o -> o.label().contains("Kevlar Vest") && !q.kind().equals("effect.choose"))),
                asked(s));
        assertEquals(10 - 1, s.c(lucian).counters(), "the hand strike's damage mended, not prevented: " + log(s));
    }

    /**
     * The Khabar: Honor's +3 inherits the hand strike's properties (TOM 19960225): with Thetmes's aggravated hand strikes
     * all of it is aggravated, so Ablative Skin, which prevents only normal damage, is not offered.
     */
    @Test
    void khabarHonorBonusIsAggravated() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Thetmes, Caliph of Alamut", 8);
        int apache = s.ready("Bob", "Apache Jones", 5);
        int skin = s.on("Bob", "Ablative Skin", apache);
        s.c(skin).counters = 3;
        s.hand("Anna", "Contract", "Khabar: Honor, The");
        s.turn("Anna", Phase.MASTER).run("Anna: play Contract", "Anna: Thetmes, Caliph of Alamut", "Anna: Apache Jones");
        s.turn("Anna", Phase.MINION).run("Anna: Thetmes, Caliph of Alamut bleeds Bob", "Bob: Apache Jones blocks",
                "Anna: strike with Khabar: Honor, The");
        assertTrue(log(s).contains("Khabar"), log(s) + asked(s));
        assertEquals(Zone.TORPOR, s.c(apache).zone(), log(s));
        assertFalse(offered(s, "Bob", "Ablative Skin"), "nothing normal to prevent: " + asked(s) + log(s));
    }

    /**
     * Draught of the Soul [ACTION MODIFIER]: a vampire burned by the action's referendum is not burned by the acting
     * vampire (RTR 19960124): not offered after Sacrifice burns one (after a diablerie it is: draughtOfTheSoulBeforeTheBloodHunt).
     */
    @Test
    void draughtOfTheSoulNotAfterAReferendumBurn() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Anisa Marianna Lopez", 8);
        int agaitas = s.ready("Bob", "Agaitas, The Scholar of Antiquities", 3);
        s.hand("Anna", "Sacrifice", "Draught of the Soul");
        s.turn("Anna", Phase.MINION).run("Anna: Anisa Marianna Lopez plays Sacrifice", "Anna: Agaitas",
                "Anna: Sacrifice: 1 vote for");
        assertEquals(Zone.ASH_HEAP, s.c(agaitas).zone, log(s) + asked(s));
        assertFalse(offered(s, "Anna", "Draught of the Soul"), asked(s));
    }

    /** Amadeo's +1 hunt applies to a hunt from a card, the blood from the hunt's target (RTR 20030519): Legacy of Caine's steal takes 2. */
    @Test
    void amadeoHuntBonusOnACardHunt() {
        Scenario s = Scenario.table("Anna", "Bob");
        int amadeo = s.ready("Anna", "Amadeo", 2);
        s.on("Bob", "Legacy of Caine", amadeo);
        int tamoszius = s.ready("Bob", "Tamoszius", 3);
        s.turn("Anna", Phase.MINION).run("Anna: Amadeo hunts Legacy of Caine", "Anna: Tamoszius");
        assertEquals(2 + 2, s.c(amadeo).counters(), log(s) + asked(s));
        assertEquals(3 - 2, s.c(tamoszius).counters(), log(s));
    }

    /**
     * Shadow Court Satyr loses the card on him once it is moved, even onto him (LSJ 20010716): Weighted Walking Stick
     * played from him becomes equipment on him, and in the next combat it is a weapon, not a card to play again.
     */
    @Test
    void satyrLosesAMovedCard() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Tamoszius", 6);
        s.ready("Anna", "Ayelech", 6);
        int satyr = s.ready("Bob", "Shadow Court Satyr", 3);
        int stick = s.card("Bob", "Weighted Walking Stick", Zone.HAND);
        s.g.store(stick, satyr);
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius bleeds Bob", "Bob: Shadow Court Satyr blocks",
                "Bob: play Weighted Walking Stick");
        assertEquals(Zone.ON_CARD, s.c(stick).zone, log(s) + asked(s));
        assertEquals(satyr, s.c(stick).host(), log(s));
        int before = s.asked.size();
        s.c(satyr).locked = false;
        s.turn("Anna", Phase.MINION).run("Anna: Ayelech bleeds Bob", "Bob: Shadow Court Satyr blocks");
        assertTrue(s.asked.subList(before, s.asked.size()).stream()
                .noneMatch(q -> q.options().stream().anyMatch(o -> o.label().contains("play Weighted Walking Stick"))), asked(s));
    }

    /**
     * A stolen Storage Annex keeps its card, and its new controller may take it; the card still goes to its owner's ash
     * heap (LSJ 20001031).
     */
    @Test
    void stolenStorageAnnexKeepsItsCard() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Arika", 11);
        s.ready("Bob", "Ayelech", 4);
        int annex = s.card("Bob", "Storage Annex", Zone.IN_PLAY);
        int deflection = s.card("Bob", "Deflection", Zone.HAND);
        s.g.store(deflection, annex);
        s.hand("Anna", "Disputed Territory", "Bum's Rush");
        s.turn("Anna", Phase.MINION).run("Anna: Arika plays Disputed Territory", "Anna: Storage Annex", "Anna: Anna",
                "Anna: Arika: 4 votes for");
        assertEquals(s.seat("Anna"), s.g.controller(annex), log(s) + asked(s));
        assertEquals(Zone.STORED, s.c(deflection).zone, log(s));
        s.turn("Anna", Phase.MASTER, s.g.turnNumber + 2).run("Anna: Storage Annex", "Anna: Bum's Rush", "Anna: Deflection");
        assertTrue(s.g.player(s.seat("Anna")).zone(Zone.HAND).contains(deflection), log(s) + asked(s));
        s.turn("Anna", Phase.DISCARD).run("Anna: discard Deflection");
        assertTrue(s.g.player(s.seat("Bob")).zone(Zone.ASH_HEAP).contains(deflection), "its owner's ash heap: " + log(s));
    }

    /**
     * After a Major Boon is played, only cards usable "when the bleed would be successful" may follow (LSJ 20090205): the
     * bled Methuselah's Deflection, offered before it, is not offered after.
     */
    @Test
    void majorBoonOnlyWouldSucceedCardsAfter() {
        Scenario s = Scenario.table("Anna", "Bob", "Carl");
        s.ready("Bob", "Bianca", 4);
        s.ready("Carl", "Neighbor John", 3);
        s.hand("Anna", "Major Boon");
        s.hand("Carl", "Deflection");
        s.turn("Bob", Phase.MINION).answer("Bob: Bianca bleeds Carl");
        boolean before = false;
        boolean after = false;
        boolean boon = false;
        for (int i = 0; i < 30; i++) {
            Question q = s.g.next();
            if (q == null || s.g.action == null) {
                break;
            }
            boolean deflection = q.options().stream().anyMatch(o -> o.label().contains("Deflection"));
            if (boon) {
                after |= deflection;
            } else {
                before |= deflection;
            }
            var play = q.options().stream().filter(o -> o.label().equals("play Major Boon")).findFirst();
            if (play.isPresent()) {
                s.g.answer(play.get().id());
                boon = true;
            } else {
                s.g.answer(q.options().stream().filter(o -> o.id().startsWith("pass") || o.label().equals("no block"))
                        .findFirst().orElse(q.options().getLast()).id());
            }
        }
        assertTrue(boon, log(s));
        assertTrue(before, "offered before the Boon: " + log(s));
        assertFalse(after, "not after it: " + log(s));
    }

    /** Black Spiral Buddy's additional strike is mandatory (PIB 20121028): it strikes twice in the first round, unasked. */
    @Test
    void blackSpiralBuddyAdditionalStrikeIsMandatory() {
        Scenario s = Scenario.table("Anna", "Bob");
        int tamoszius = s.ready("Anna", "Tamoszius", 6);
        s.on("Anna", "Kevlar Vest", tamoszius); // its aggravated hand strike would send him to torpor at once
        s.ready("Bob", "Black Spiral Buddy", 3);
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius bleeds Bob", "Bob: Black Spiral Buddy blocks",
                "Anna: use Kevlar Vest \"prevent\"");
        String l = log(s);
        assertEquals(2, l.split("Black Spiral Buddy strikes", -1).length - 1, l + asked(s));
        assertTrue(l.contains("Black Spiral Buddy gets 1 additional strike"), l);
    }

    /**
     * The Portrait revealing a vampire of capacity 7 to 10 when the acting vampire has bled this turn already: it only
     * unlocks, and the rest of the effect is lost (LSJ 20021118).
     */
    @Test
    void portraitOnlyUnlocksAfterABleed() {
        Scenario s = Scenario.table("Anna", "Bob");
        int colin = s.ready("Anna", "Colin Flynn", 4);
        s.ready("Bob", "Tamoszius", 3);
        s.card("Bob", "Amadeo", Zone.CRYPT);
        s.hand("Anna", "Portrait, The");
        s.turn("Anna", Phase.MINION).run("Anna: Colin Flynn bleeds Bob");
        int pool = s.g.player(s.seat("Bob")).pool;
        s.c(colin).locked = false;
        s.turn("Anna", Phase.MINION).run("Anna: Colin Flynn plays Portrait, The", "Anna: Bob");
        String l = log(s);
        assertTrue(l.contains("Portrait"), l + asked(s));
        assertFalse(s.c(colin).locked, "unlocked: " + l);
        assertEquals(pool, s.g.player(s.seat("Bob")).pool, "no second bleed: " + l);
    }

    /**
     * A Jimmy Dunn burned because a second one is brought out during an action is burned anyhow, Reform Body in hand
     * (LSJ 19990719): he may play Reform Body as he would be burned, goes to torpor, and is burned all the same.
     */
    @Test
    void jimmyDunnBurnedDespiteReformBody() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Raphaela Giovanni", 6);
        int second = s.card("Anna", "Jimmy Dunn", Zone.ASH_HEAP);
        int first = s.ready("Bob", "Jimmy Dunn", 2);
        s.on("Bob", "Vicissitude", first); // Master: Discipline, so he may play Reform Body [vic]
        s.hand("Anna", "Possession");
        s.hand("Bob", "Reform Body");
        s.turn("Anna", Phase.MINION).run("Anna: Raphaela Giovanni plays Possession [NEC]", "Anna: Jimmy Dunn",
                "Bob: play Reform Body [vic]");
        String l = log(s);
        assertEquals(Zone.READY, s.c(second).zone, l + asked(s));
        assertTrue(l.contains("Reform Body"), l + asked(s));
        assertEquals(Zone.ASH_HEAP, s.c(first).zone, l + asked(s));
    }

    /**
     * Two Infernal Pursuits [CEL] add up: replacing the second draws it and both additional cards at once, then the hand
     * is discarded down to its size (TOM 19950921-2).
     */
    @Test
    void infernalPursuitTwiceAddsUp() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Tamoszius", 5);
        s.ready("Bob", "Felicia Mostrom", 8);
        s.g.handRule = true;
        s.hand("Bob", "Infernal Pursuit", "Infernal Pursuit", "Kine Resources Contested", "Kine Resources Contested",
                "Kine Resources Contested", "Kine Resources Contested", "Kine Resources Contested");
        s.library("Bob", "Open Grate", "Open Grate", "Open Grate", "Open Grate", "Open Grate", "Open Grate", "Open Grate",
                "Open Grate", "Open Grate", "Open Grate");
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius bleeds Bob", "Bob: Felicia Mostrom blocks",
                "Bob: play Infernal Pursuit [CEL]", "Bob: discard Open Grate", "Bob: play Infernal Pursuit [CEL]",
                "Bob: discard Open Grate", "Bob: discard Open Grate");
        assertTrue(log(s).split("Infernal Pursuit", -1).length > 2, log(s) + asked(s));
        assertEquals(10 - 2 - 3, s.g.player(s.seat("Bob")).zone(Zone.LIBRARY).size(), "2 drawn for the first, 3 for the second: " + log(s));
        assertEquals(7, s.g.player(s.seat("Bob")).zone(Zone.HAND).size(), log(s));
    }

    /**
     * Millicent Smith's burn comes as the vampire is blocked, before any other card or effect (ANK 20220116): Change of
     * Target is not offered to save the bleeding vampire.
     */
    @Test
    void millicentSmithBurnsBeforeChangeOfTarget() {
        Scenario s = Scenario.table("Anna", "Bob");
        int tamoszius = s.ready("Anna", "Tamoszius", 4);
        int millicent = s.card("Anna", "Millicent Smith, Puritan Vampire Hunter", Zone.IN_PLAY);
        s.ready("Bob", "Kathy Glens", 4);
        s.hand("Anna", "Change of Target");
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius bleeds Bob", "Bob: Kathy Glens blocks");
        String l = log(s);
        assertEquals(Zone.ASH_HEAP, s.c(tamoszius).zone, l + asked(s));
        assertEquals(Zone.ASH_HEAP, s.c(millicent).zone, l);
        assertFalse(offered(s, "Anna", "Change of Target"), asked(s));
        assertFalse(l.contains("combat:"), l);

        Scenario t = Scenario.table("Anna", "Bob");
        t.ready("Anna", "Tamoszius", 4);
        t.ready("Bob", "Kathy Glens", 4);
        t.hand("Anna", "Change of Target");
        t.turn("Anna", Phase.MINION).run("Anna: Tamoszius bleeds Bob", "Bob: Kathy Glens blocks");
        assertTrue(offered(t, "Anna", "Change of Target"), "offered without Millicent: " + asked(t));
    }

    /**
     * Disguised Weapon equipping a unique weapon already in play contests it: neither copy can be used in the combat
     * (LSJ 19980319). Tamoszius's Sengir Dagger is not offered as his strike.
     */
    @Test
    void disguisedWeaponContestsAUniqueWeapon() {
        Scenario s = Scenario.table("Anna", "Bob");
        int tamoszius = s.ready("Anna", "Tamoszius", 5);
        int dagger = s.on("Anna", "Sengir Dagger", tamoszius);
        s.ready("Bob", "Lucretia, Cess Queen", 5);
        int other = s.card("Bob", "Sengir Dagger", Zone.HAND);
        s.hand("Bob", "Disguised Weapon");
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius bleeds Bob", "Bob: Lucretia, Cess Queen blocks",
                "Bob: Disguised Weapon [obf]", "Bob: Sengir Dagger");
        String l = log(s);
        assertEquals(Zone.CONTESTED, s.c(dagger).zone, l + asked(s));
        assertEquals(Zone.CONTESTED, s.c(other).zone, l);
        assertTrue(s.asked.stream().noneMatch(q -> q.kind().equals("combat.strike")
                && q.options().stream().anyMatch(o -> o.label().contains("Sengir Dagger"))), asked(s));
    }

    /** "Blood hunts cannot be called on Muaziz" doesn't stop the Blood Hunt card (TOM 19960604): it goes on her. */
    @Test
    void bloodHuntCardOnMuaziz() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Cardano", 6);
        int muaziz = s.ready("Bob", "Muaziz, Archon of Ulugh Beg", 4);
        int hunt = s.card("Anna", "Blood Hunt", Zone.HAND);
        s.turn("Anna", Phase.MINION).run("Anna: Cardano plays Blood Hunt", "Anna: Bob", "Anna: Muaziz");
        assertEquals(muaziz, s.c(hunt).host(), log(s) + asked(s));
    }

    /**
     * Charming Lobby: the political action card's own cost is paid as its referendum is called, not as a cost of the
     * action (LSJ 20091021): Arika burns Protect Thine Own's blood.
     */
    @Test
    void charmingLobbyPaysThePoliticalActionsCost() {
        Scenario s = Scenario.table("Anna", "Bob");
        int arika = s.ready("Anna", "Arika", 8);
        s.ready("Bob", "Jimmy Dunn", 2);
        s.hand("Anna", "Protect Thine Own", "Charming Lobby");
        s.turn("Anna", Phase.MINION).run("Anna: Arika plays Charming Lobby [pre]", "Anna: Protect Thine Own");
        String l = log(s);
        assertTrue(l.contains("burns 1 blood for Protect Thine Own"), l + asked(s));
        assertEquals(8 - 1, s.c(arika).counters(), l);
    }

    /**
     * Enticement with the Edge lost during the action: the prey burns nothing, but your minions still cannot bleed
     * this turn (LSJ 20100527).
     */
    @Test
    void enticementWithTheEdgeLostStillBansBleeds() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Cao Nguyen", 3);
        s.ready("Anna", "Tamoszius", 3);
        s.ready("Bob", "Kathy Glens", 5);
        s.edge("Anna");
        s.hand("Anna", "Enticement");
        int pool = s.pool("Bob");
        s.turn("Anna", Phase.MINION).answer("Anna: Cao Nguyen plays Enticement [SER]").answer("Anna: Bob");
        s.g.next();
        s.g.edge = -1; // lost meanwhile (High Priest Angra Mainyu)
        s.run();
        String l = log(s);
        assertTrue(l.contains("Enticement"), l + asked(s));
        assertEquals(pool, s.pool("Bob"), "no pool burned: " + l);
        List<String> now = s.pending().options().stream().map(Question.Option::label).toList();
        assertFalse(now.contains("Tamoszius bleeds Bob"), "no bleed after it: " + now + l);
        assertTrue(now.contains("Tamoszius hunts"), now.toString());
    }

    /**
     * Ashes to Ashes [thn] sends its vampire to torpor as combat's mend step does, so a card played as a vampire goes to
     * torpor can be played before combat ends: Decapitate [POT] burns him (LSJ 20011214-4).
     */
    @Test
    void ashesToAshesLetsDecapitateIn() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Calebos", 8);
        s.hand("Anna", "Decapitate");
        int abebe = s.ready("Bob", "Abebe", 4);
        s.hand("Bob", "Ashes to Ashes");
        s.turn("Anna", Phase.MINION).run("Anna: Calebos bleeds Bob", "Bob: Abebe blocks",
                "Bob: play Ashes to Ashes [thn]", "Anna: Decapitate [POT]");
        String l = log(s);
        assertTrue(l.contains("Ashes to Ashes"), l + asked(s));
        assertEquals(Zone.ASH_HEAP, s.c(abebe).zone, l + asked(s));
    }

    /**
     * Ashes to Ashes [THN] interrupted by Undead Persistence: the vampire doesn't go to torpor, but he still unlocks and
     * gains the blood (LSJ 20021122).
     */
    @Test
    void ashesToAshesThenUndeadPersistence() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Calebos", 8);
        int abebe = s.ready("Bob", "Abebe", 4);
        s.on("Bob", "Fortitude", abebe); // Master: Discipline, so he may play Undead Persistence [for]
        s.hand("Bob", "Ashes to Ashes", "Undead Persistence");
        s.turn("Anna", Phase.MINION).run("Anna: Calebos bleeds Bob", "Bob: Abebe blocks",
                "Bob: play Ashes to Ashes [THN]", "Bob: Undead Persistence");
        String l = log(s);
        assertTrue(l.contains("doesn't go to torpor until combat ends"), l + asked(s));
        assertTrue(l.contains("Ashes to Ashes"), l);
    }

    /**
     * Darkness Within's drain is ordered against a steal by the acting minion's controller (LSJ 20020301): against a
     * blocker with 1 blood, Anna takes the steal first, and the drain finds nothing left.
     */
    @Test
    void darknessWithinOrderedAgainstASteal() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Black Wallace", 4);
        int within = s.card("Anna", "Darkness Within", Zone.HAND);
        s.hand("Anna", "Theft of Vitae");
        int kathy = s.ready("Bob", "Kathy Glens", 1);
        s.turn("Anna", Phase.MINION).run("Anna: Black Wallace bleeds Bob", "Bob: Kathy Glens blocks",
                "Anna: play Darkness Within [obt] with Black Wallace", "Anna: strike with Theft of Vitae [tha]",
                "Anna: the steal first");
        String l = log(s);
        assertTrue(l.contains("Black Wallace steals 1 from Kathy Glens"), l + asked(s));
        assertFalse(l.contains("blood moves from Kathy Glens"), "nothing left to drain: " + l);
        assertEquals(0, s.c(within).counters(), l);
        assertEquals(0, s.c(kathy).counters(), l);
    }

    /** Darkness Within ordered first: the drain takes Kathy Glens's last blood, and the steal finds none (LSJ 20020301). */
    @Test
    void darknessWithinDrainFirst() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Black Wallace", 4);
        int within = s.card("Anna", "Darkness Within", Zone.HAND);
        s.hand("Anna", "Theft of Vitae");
        s.ready("Bob", "Kathy Glens", 1);
        s.turn("Anna", Phase.MINION).run("Anna: Black Wallace bleeds Bob", "Bob: Kathy Glens blocks",
                "Anna: play Darkness Within [obt] with Black Wallace", "Anna: strike with Theft of Vitae [tha]",
                "Anna: Darkness Within's drain first");
        String l = log(s);
        assertTrue(l.contains("1 blood moves from Kathy Glens to Darkness Within"), l + asked(s));
    }

    /**
     * Clan Impersonation making a justicar of another clan: he keeps the title but has none of its votes until his clan
     * fits again (RTR 20201130).
     */
    @Test
    void clanImpersonationTakesAJusticarsVotes() {
        Scenario s = Scenario.table("Anna", "Bob");
        int angus = s.ready("Anna", "Angus the Unruled", 6);
        assertEquals(3, s.g.votes(angus));
        int ci = s.on("Anna", "Clan Impersonation", angus);
        s.c(ci).imprintClan = "Brujah";
        assertEquals("justicar", s.g.title(angus));
        assertEquals(0, s.g.votes(angus), "a Brujah is no Gangrel justicar");
        s.c(ci).imprintClan = "Gangrel";
        assertEquals(3, s.g.votes(angus), "the clan fits again");
    }

    /**
     * A justicar made Brujah by Clan Impersonation yields his title at once when it is contested, with no blood offered
     * (RTR 20201130): Angus against a Gangrel Justicar title card on another Gangrel.
     */
    @Test
    void clanImpersonatedJusticarYieldsAtOnce() {
        Scenario s = Scenario.table("Anna", "Bob");
        int angus = s.ready("Anna", "Angus the Unruled", 6);
        int ci = s.on("Anna", "Clan Impersonation", angus);
        s.c(ci).imprintClan = "Brujah";
        int rival = s.ready("Bob", "Gitane St. Claire", 6);
        s.on("Bob", "Gangrel Justicar", rival);
        assertEquals(null, s.g.title(rival), "contested");
        s.turn("Anna", Phase.UNLOCK).run();
        String l = log(s);
        assertTrue(l.contains("doesn't fit"), l + asked(s));
        assertFalse(s.asked.stream().anyMatch(q -> q.kind().equals("unlock.contest")), asked(s));
        assertEquals(null, s.g.title(angus), l);
    }

    /** Derange making a justicar Sabbat and of another clan: no title votes until it fits again (RTR 20201130). */
    @Test
    void derangedJusticarHasNoVotes() {
        Scenario s = Scenario.table("Anna", "Bob");
        int angus = s.ready("Anna", "Angus the Unruled", 6);
        int d = s.on("Bob", "Derange", angus);
        s.c(d).imprintClan = "Malkavian antitribu";
        s.c(d).imprintSect = "Sabbat";
        assertEquals(0, s.g.votes(angus));
        s.c(d).imprintClan = null;
        s.c(d).imprintSect = null;
        assertEquals(3, s.g.votes(angus));
    }

    /**
     * Set's Call [SER] on a Shambling Hordes: the acting vampire's controller makes its entry choice (LSJ 20030701-2), and
     * may decline to remove a minion from their ash heap, so the Hordes are burned.
     */
    @Test
    void setsCallEntryChoiceIsTheActingMethuselahs() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Raphaela Giovanni", 6);
        s.card("Anna", "Kathy Glens", Zone.ASH_HEAP);
        int cao = s.ready("Bob", "Cao Nguyen", 5);
        s.on("Bob", "Mr. Winthrop", cao); // +1 intercept
        int hordes = s.card("Anna", "Shambling Hordes", Zone.HAND);
        s.hand("Bob", "Set's Call");
        s.turn("Anna", Phase.MINION).answer("Anna: Raphaela Giovanni recruits Shambling Hordes [nec]");
        s.run("Bob: Cao Nguyen blocks", "Bob: Set's Call");
        Question q = s.pending();
        assertNotNull(q, log(s));
        assertEquals(s.seat("Anna"), q.seat(), "Anna chooses: " + q + log(s));
        Question.Option burn = q.options().stream().filter(o -> o.label().contains("burn")).findFirst().orElseThrow(() -> new AssertionError(q.toString()));
        s.g.answer(burn.id());
        s.g.next();
        assertEquals(Zone.ASH_HEAP, s.c(hordes).zone, log(s));
    }

    /**
     * Mariel's damage is blood lost after combat (LSJ 20031123): a vampire under Anathema whose last blood goes to it is
     * not burned, as the blood is not reduced to 0 in combat.
     */
    @Test
    void marielsDamageIsAfterCombatForAnathema() {
        Scenario s = Scenario.table("Anna", "Bob", "Cid");
        s.ready("Anna", "Tamoszius", 3);
        int ayelech = s.ready("Bob", "Ayelech", 1);
        s.on("Anna", "Anathema", ayelech);
        s.ready("Cid", "Mariel, Lady Thunder", 7);
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius bleeds Bob", "Bob: Ayelech blocks", "Cid: use Mariel");
        String l = log(s);
        assertEquals(0, s.c(ayelech).counters(), l + asked(s));
        assertEquals(Zone.READY, s.c(ayelech).zone, "not burned by Anathema: " + l);
    }

    /**
     * Riposte is a damage dealing strike: an aim (Target Vitals) adds its +2 to the damage that comes once combat ends
     * (ANK 20170111).
     */
    @Test
    void riposteWithTargetVitals() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Allison Maller", 6);
        s.hand("Anna", "Infernal Pursuit", "Riposte", "Target Vitals");
        int kathy = s.ready("Bob", "Kathy Glens", 6);
        s.turn("Anna", Phase.MINION).run("Anna: Allison Maller bleeds Bob", "Bob: Kathy Glens blocks",
                "Anna: play Infernal Pursuit [cel]", "Anna: strike with Riposte [cel]", "Anna: Target Vitals");
        String l = log(s);
        assertTrue(l.contains("Riposte") && l.contains("Target Vitals"), l + asked(s));
        // round 1: Allison's hand strike (1); after combat: Riposte's 1 + the aim's 2, unpreventable
        assertEquals(6 - 1 - 3, s.c(kathy).counters(), l);
    }

    /**
     * The Shackles of Enkidu are controlled by the controller of the vampire who used them (RTR 19960708): when that
     * vampire changes controller, so do the Shackles on the opposing minion.
     */
    @Test
    void shacklesFollowTheirUsersController() {
        Scenario s = Scenario.table("Anna", "Bob", "Cid");
        int tamoszius = s.ready("Anna", "Tamoszius", 5);
        int kathy = s.ready("Bob", "Kathy Glens", 5);
        int shackles = s.on("Bob", "Shackles of Enkidu", kathy);
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius bleeds Bob", "Bob: Kathy Glens blocks",
                "Bob: use Shackles of Enkidu");
        String l = log(s);
        assertEquals(tamoszius, s.c(shackles).host(), l + asked(s));
        assertEquals(s.seat("Bob"), s.g.controller(shackles), l);
        // Kathy changes controller for good (Dominate Kine, a won auction)
        CardInstance k = s.g.card(kathy);
        s.g.player(k.zoneSeat).zone(k.zone).remove(Integer.valueOf(kathy));
        k.zoneSeat = s.seat("Cid");
        s.g.player(k.zoneSeat).zone(k.zone).add(kathy);
        assertEquals(s.seat("Cid"), s.g.controller(shackles), "the user's controller: " + l);
    }

    /** Xaviar: the merged vampire is Camarilla, the advanced card's sect, the base's set sect gone (ANK 20180524). */
    @Test
    void xaviarBecomesCamarillaAsHeMerges() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.pool("Anna", 10);
        int base = s.g.newCard(201477, s.seat("Anna"), Zone.READY);
        s.c(base).counters = 5;
        s.c(base).sect = "Anarch";
        s.g.newCard(201478, s.seat("Anna"), Zone.UNCONTROLLED);
        s.turn("Anna", Phase.INFLUENCE);
        s.g.player(s.seat("Anna")).transfers = 4;
        s.run("Anna: merge Xaviar with Xaviar");
        assertEquals("Camarilla", s.g.sect(base), log(s));
        assertEquals("justicar", s.g.title(base), log(s));
    }

    /**
     * Legendary Vampire can't go on a vampire that merged in the last influence phase: merging is not entering play
     * (LSJ 20030519-2). A vampire influenced in then can have it.
     */
    @Test
    void legendaryVampireNotOnAMergedVampire() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.pool("Anna", 10);
        int base = s.g.newCard(200874, s.seat("Anna"), Zone.READY);
        s.c(base).counters = 4;
        s.g.newCard(200875, s.seat("Anna"), Zone.UNCONTROLLED);
        s.turn("Anna", Phase.INFLUENCE);
        s.g.player(s.seat("Anna")).transfers = 4;
        s.run("Anna: merge Lucita with Lucita");
        assertEquals(8, s.g.capacity(base), log(s));
        s.hand("Anna", "Legendary Vampire");
        s.g.player(s.seat("Anna")).previousTurn = 4;
        s.turn("Anna", Phase.MASTER, 6).run();
        assertFalse(s.labels().stream().anyMatch(l -> l.contains("Legendary Vampire")), s.labels().toString());

        int other = s.ready("Anna", "Arika", 11);
        s.c(other).influencedTurn = 4;
        s.turn("Anna", Phase.MASTER, 6).run();
        assertTrue(s.labels().stream().anyMatch(l -> l.contains("Legendary Vampire")), "influenced in: " + s.labels());
    }

    /**
     * Rutor's Hand comes in locked, so a vampire stolen before its controller's next turn gets no unlock from it until a
     * Methuselah begins a turn with it (LSJ 20031106): Bob, who took it in his turn, is not offered the Hand.
     */
    @Test
    void rutorsHandOnAStolenVampire() {
        Scenario s = Scenario.table("Anna", "Bob");
        int v = s.ready("Anna", "Anastasz di Zagreb", 6);
        s.hand("Anna", "Rutor's Hand");
        s.turn("Anna", Phase.MINION).run("Anna: Anastasz di Zagreb plays Rutor's Hand [tha]");
        int hand = s.g.card(v).attached.stream().filter(c -> s.g.name(c).equals("Rutor's Hand")).findFirst().orElseThrow();
        assertTrue(s.c(hand).locked(), log(s));
        CardInstance k = s.g.card(v);
        s.g.player(k.zoneSeat).zone(k.zone).remove(Integer.valueOf(v));
        k.zoneSeat = s.seat("Bob");
        s.g.player(k.zoneSeat).zone(k.zone).add(v);
        s.turn("Bob", Phase.MINION).run();
        assertFalse(s.labels().stream().anyMatch(l -> l.contains("Rutor's Hand")), s.labels().toString());
        s.c(hand).locked = false; // Bob begins a turn with it: the Hand unlocks in his unlock phase
        s.c(v).locked = true;
        s.turn("Bob", Phase.MINION).run();
        assertTrue(s.labels().stream().anyMatch(l -> l.contains("Rutor's Hand")), s.labels().toString());
    }

    /**
     * Fee Stake: Perth's "non-Anarch titles are worth 1 vote less" doesn't touch the prisci block (ANK 20180307-1):
     * Kendrick's ballot still brings the block's 3 votes.
     */
    @Test
    void feeStakeLeavesThePrisciBlock() {
        Scenario s = Scenario.table("Anna", "Bob");
        int baron = s.ready("Anna", "Tamoszius", 6);
        s.c(baron).sect = "Anarch";
        s.on("Anna", "Fee Stake: Perth", baron);
        s.ready("Bob", "Kendrick", 3);
        s.turn("Bob", Phase.MINION).run("Bob: Kendrick calls a referendum on Fee Stake: Perth",
                "Bob: Kendrick: 1 ballot for");
        String l = log(s);
        assertTrue(l.contains("the prisci block casts 3 votes for"), l + asked(s));
    }

    /**
     * "Once each turn" is once in each Methuselah's turn (ANK 20180719-4, group G00014): Aisha's +1 intercept is used
     * in Anna's turn and again in Bob's.
     */
    @Test
    void onceEachTurnIsEachMethuselahsTurn() {
        Scenario s = Scenario.table("Anna", "Bob", "Cid");
        s.ready("Anna", "Tamoszius", 5);
        s.ready("Bob", "Kathy Glens", 5);
        int aisha = s.ready("Cid", "Aisha", 6);
        s.hand("Anna", "Kine Resources Contested");
        s.hand("Bob", "Kine Resources Contested");
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius plays Kine Resources Contested", "Cid: Aisha blocks",
                "Cid: use Aisha");
        String l = log(s);
        assertTrue(l.contains("is blocked by Aisha"), l + asked(s));
        s.c(aisha).locked = false;
        s.turn("Bob", Phase.MINION, 5).run("Bob: Kathy Glens plays Kine Resources Contested", "Cid: Aisha blocks",
                "Cid: use Aisha");
        l = log(s);
        assertTrue(l.contains("Kathy Glens is blocked by Aisha"), l + asked(s));
    }

    /**
     * Spirit Marionette [OBE]: if the forced bleed is cancelled, the vampire still goes back to its controller
     * (RTR 20020501). Bob cancels Tamoszius's Intimidation with Rewind Time.
     */
    @Test
    void spiritMarionetteCancelledBleedReturnsTheVampire() {
        Scenario s = Scenario.table("Anna", "Bob", "Carl");
        s.ready("Anna", "Saulot, The Wanderer", 6);
        int tamoszius = s.ready("Bob", "Tamoszius", 3);
        s.ready("Bob", "Krassimir", 6);
        s.hand("Anna", "Spirit Marionette", "Intimidation");
        s.hand("Bob", "Rewind Time");
        s.turn("Anna", Phase.MINION).run("Anna: Saulot, The Wanderer plays Spirit Marionette [OBE]", "Anna: Bob", "Anna: Tamoszius",
                "Anna: Tamoszius plays Intimidation [PRE]", "Bob: play Rewind Time [tem] with Krassimir");
        String l = log(s);
        assertTrue(l.contains("Intimidation is cancelled"), l + asked(s));
        assertEquals(s.seat("Bob"), s.g.controller(tamoszius), "back after the cancelled bleed: " + l + asked(s));
    }

    /**
     * An action that fails has reached resolution, so cards usable after an action can still be used (G00157,
     * ANK 20221205): Bum's Rush fails to Chanjelin Ward, and Ariel's Dabbler ("after an action, successful or not")
     * is offered.
     */
    @Test
    void afterResolutionCardsAfterAFailedAction() {
        Scenario s = Scenario.table("Anna", "Bob");
        int ariel = s.ready("Anna", "Ariel", 5);
        s.on("Anna", "Dabbler", ariel);
        int kathy = s.ready("Bob", "Kathy Glens", 4);
        s.on("Bob", "Chanjelin Ward", kathy);
        s.hand("Anna", "Bum's Rush");
        s.turn("Anna", Phase.MINION).run("Anna: Ariel plays Bum's Rush", "Anna: Bob").answer("Anna: Kathy Glens");
        s.pending();
        assertNotNull(s.g.action, log(s));
        s.g.action.disciplines.addAll(List.of(ariel + ":ani", ariel + ":aus", ariel + ":pre")); // three Disciplines used
        s.run("Bob: use Chanjelin Ward", "Anna: use Dabbler");
        String l = log(s);
        assertTrue(l.contains("the action ends"), l + asked(s));
        assertFalse(l.contains("combat: Ariel"), l);
        assertTrue(s.asked.stream().anyMatch(q -> q.seat() == s.seat("Anna")
                && q.options().stream().anyMatch(o -> o.label().contains("Dabbler"))), l + asked(s));
    }

    /**
     * Cards played at the end of the round can come after Telepathic Tracking [AUS] ("when the combat would end",
     * LSJ 20021113): Bob plays Taste of Vitae once Tracking has started a new round.
     */
    @Test
    void tasteOfVitaeAfterTelepathicTracking() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Badger", 6);
        int ian = s.ready("Bob", "Ian Forestal", 6);
        s.hand("Anna", "Compress");
        s.hand("Bob", "Telepathic Tracking", "Taste of Vitae");
        int tt = ArikaTurboTest.find(s, "Telepathic Tracking");
        s.turn("Anna", Phase.MINION).run("Anna: Badger bleeds Bob", "Bob: Ian Forestal blocks",
                "Anna: strike with Compress [pot]", "Bob: play:" + tt + ":1:" + ian, "Bob: play Taste of Vitae");
        List<String> l = s.g.log();
        int tracking = indexOf(l, "Telepathic Tracking");
        int taste = indexOf(l, "Taste of Vitae");
        assertTrue(tracking >= 0 && taste > tracking && taste < indexOf(l, "round 2"), "in round 1, after Tracking: " + log(s) + asked(s));
        assertTrue(l.stream().anyMatch(x -> x.contains("round 2 instead of the end of combat")), log(s));
    }

    /** Pulled Fangs after Telepathic Tracking [AUS] (LSJ 20021113): played as the combat would end, it goes on the vampire. */
    @Test
    void pulledFangsAfterTelepathicTracking() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Badger", 6);
        int ian = s.ready("Bob", "Ian Forestal", 6);
        s.hand("Anna", "Compress", "Pulled Fangs");
        s.hand("Bob", "Telepathic Tracking");
        int tt = ArikaTurboTest.find(s, "Telepathic Tracking");
        s.turn("Anna", Phase.MINION).run("Anna: Badger bleeds Bob", "Bob: Ian Forestal blocks",
                "Anna: strike with Compress [pot]", "Bob: play:" + tt + ":1:" + ian,
                "Anna: play Pulled Fangs with Badger", "Anna: Ian Forestal");
        List<String> l = s.g.log();
        assertTrue(indexOf(l, "Pulled Fangs") > indexOf(l, "Telepathic Tracking")
                && indexOf(l, "Pulled Fangs") < indexOf(l, "round 2"), log(s) + asked(s));
        assertEquals(ian, s.c(ArikaTurboTest.find(s, "Pulled Fangs")).host(), log(s) + asked(s));
    }

    private static int indexOf(List<String> log, String text) {
        for (int i = 0; i < log.size(); i++) {
            if (log.get(i).contains(text)) {
                return i;
            }
        }
        return -1;
    }

    /**
     * Disarm after Telepathic Tracking [AUS] (LSJ 20021113): played once the new round is set, it sends the opposing
     * vampire to torpor, and the new round doesn't begin.
     */
    @Test
    void disarmAfterTelepathicTracking() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Badger", 6);
        int ian = s.ready("Bob", "Ian Forestal", 6);
        s.hand("Anna", "Compress", "Disarm");
        s.hand("Bob", "Telepathic Tracking");
        int tt = ArikaTurboTest.find(s, "Telepathic Tracking");
        s.turn("Anna", Phase.MINION).run("Anna: Badger bleeds Bob", "Bob: Ian Forestal blocks",
                "Anna: strike with Compress [pot]", "Bob: play:" + tt + ":1:" + ian, "Anna: play Disarm [pot] with Badger", "Anna: Ian Forestal");
        List<String> l = s.g.log();
        assertTrue(indexOf(l, "Disarm") > indexOf(l, "Telepathic Tracking"), log(s) + asked(s));
        assertEquals(Zone.TORPOR, s.c(ian).zone(), log(s));
        assertEquals(-1, indexOf(l, "round 2"), log(s));
    }

    /**
     * Legacy of Power: if the combat goes on, the vampires don't go to torpor (RTR 20020501). Bob answers its end of
     * combat with Telepathic Tracking [AUS], and a new round begins with both still ready.
     */
    @Test
    void legacyOfPowerAndTelepathicTracking() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Sir Walter Nash", 4);
        int timothy = s.ready("Anna", "Timothy Crowley", 3);
        int ian = s.ready("Bob", "Ian Forestal", 6);
        s.hand("Anna", "Legacy of Power");
        s.hand("Bob", "Telepathic Tracking");
        int tt = ArikaTurboTest.find(s, "Telepathic Tracking");
        s.turn("Anna", Phase.MINION).run("Anna: Timothy Crowley bleeds Bob", "Bob: Ian Forestal blocks",
                "Anna: play Legacy of Power with Sir Walter Nash", "Bob: play:" + tt + ":1:" + ian);
        String l = log(s);
        assertTrue(l.contains("round 2 instead of the end of combat"), l + asked(s));
        assertEquals(Zone.READY, s.c(ian).zone(), l);
        int torpor = indexOf(s.g.log(), "torpor");
        assertTrue(torpor < 0 || torpor > indexOf(s.g.log(), "round 2"), "no torpor from Legacy of Power: " + l);
        assertEquals(Zone.READY, s.c(timothy).zone(), l);
    }

    /**
     * Monster and Provision of the Silsila are both used after combat and may be ordered either way (ANK 20230314):
     * Kalinda unlocks with Monster and then fills up with Silsila, or the other way round.
     */
    @Test
    void monsterAndSilsilaInEitherOrder() {
        for (boolean monsterFirst : new boolean[] {true, false}) {
            Scenario s = Scenario.table("Anna", "Bob");
            int kalinda = AnarchsTest.put(s, "Anna", 200745, Zone.READY, 2);
            s.on("Anna", "Monster", kalinda);
            int brachah = s.ready("Bob", "Brachah", 0);
            int contract = s.on("Anna", "Contract", brachah);
            s.c(contract).marked = kalinda;
            s.hand("Anna", "Provision of the Silsila");
            String[] after = monsterFirst
                    ? new String[] {"Anna: use Monster", "Anna: play Provision of the Silsila"}
                    : new String[] {"Anna: play Provision of the Silsila", "Anna: use Monster"};
            s.turn("Anna", Phase.MINION).run("Anna: Kalinda bleeds Bob", "Bob: Brachah blocks", after[0], after[1]);
            List<String> l = s.g.log();
            assertEquals(Zone.TORPOR, s.c(brachah).zone(), log(s));
            int monster = indexOf(l, "Monster");
            int silsila = indexOf(l, "Provision of the Silsila");
            assertTrue(monster >= 0 && silsila >= 0 && (monster < silsila) == monsterFirst, log(s) + asked(s));
            assertFalse(s.c(kalinda).locked(), log(s));
            assertEquals(monsterFirst ? s.g.capacity(kalinda) : s.g.capacity(kalinda) - 1, s.c(kalinda).counters, log(s));
        }
    }

    /**
     * Save Face's blood comes after combat ends, and the acting Methuselah orders it against the other after-combat
     * effects (LSJ 20071116): Anna takes Save Face's blood before Form of Mist [PRO]'s continuation.
     */
    @Test
    void saveFaceOrderedAfterCombat() {
        Scenario s = Scenario.table("Anna", "Bob");
        int indira = s.ready("Anna", "Indira", 3);
        s.ready("Anna", "Bear Paw", 5);
        s.ready("Bob", "Anton", 6);
        s.hand("Anna", "Save Face", "Form of Mist");
        s.turn("Anna", Phase.MINION).run("Anna: Indira bleeds Bob", "Bob: Anton blocks",
                "Anna: play Save Face with Bear Paw", "Anna: Indira", "Anna: Form of Mist [PRO]",
                "Anna: resolve Save Face", "Anna: yes");
        String l = log(s);
        assertTrue(s.asked.stream().anyMatch(q -> q.kind().equals("effect.order")), l + asked(s));
        assertTrue(s.asked.stream().anyMatch(q -> q.kind().equals("effect.order")
                && q.options().stream().anyMatch(o -> o.label().contains("Save Face"))
                && q.options().stream().anyMatch(o -> o.label().contains("Form of Mist"))), l + asked(s));
        // 3, 1 damage mended in round 1, 1 from Save Face after combat, 1 burned for Form of Mist's continuation
        assertEquals(2, s.c(indira).counters, l);
        assertTrue(l.contains("as if unblocked") || l.contains("continues"), l);
    }

    /**
     * Manstopper Rounds' +1 damage takes the properties of the gun's damage (TOM 19960225): it is ranged, so it counts at
     * long range too.
     */
    @Test
    void manstopperRoundsAtLongRange() {
        Scenario s = Scenario.table("Anna", "Bob");
        int tamoszius = s.ready("Anna", "Tamoszius", 5);
        s.on("Anna", ".44 Magnum", tamoszius);
        int gerald = s.ready("Bob", "Gerald Windham", 9);
        s.hand("Anna", "Manstopper Rounds");
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius bleeds Bob", "Bob: Gerald Windham blocks",
                "Anna: maneuver", "Anna: .44 Magnum: 2R damage", "Anna: play Manstopper Rounds");
        String l = log(s);
        assertTrue(l.contains("range: long"), l + asked(s));
        assertEquals(9 - 3, s.c(gerald).counters, l + asked(s));
    }

    /**
     * Illegal Search and Seizure reads a weapon's cost with the cost changes not limited to cards played (ANK 20181215):
     * Combat Shotgun costs Black Cat 2 pool, so it is no target on her; on Kathy Glens it costs 3.
     */
    @Test
    void illegalSearchReadsBlackCatsCost() {
        Scenario s = Scenario.table("Anna", "Bob");
        int cat = s.ready("Bob", "Black Cat", 4);
        s.on("Bob", "Combat Shotgun", cat);
        s.hand("Anna", "Illegal Search and Seizure");
        s.turn("Anna", Phase.MASTER).run();
        assertFalse(s.labels().stream().anyMatch(l -> l.contains("play Illegal Search")), s.labels().toString());

        Scenario t = Scenario.table("Anna", "Bob");
        int kathy = t.ready("Bob", "Kathy Glens", 4);
        t.on("Bob", "Combat Shotgun", kathy);
        t.hand("Anna", "Illegal Search and Seizure");
        t.turn("Anna", Phase.MASTER).run();
        assertTrue(t.labels().stream().anyMatch(l -> l.contains("play Illegal Search")), t.labels().toString());
    }

    /**
     * Of Noble Blood is directed only when another Methuselah's vampire is chosen (ANK 20190606): on Carl's Don Cerro,
     * only Carl may block (Bob, the prey, isn't asked); on Anna's own, her prey and predator may.
     */
    @Test
    void ofNobleBloodDirectedOnlyAtAnother() {
        Scenario s = Scenario.table("Anna", "Bob", "Carl", "Dan");
        s.ready("Anna", "Amadeo", 8);
        s.ready("Bob", "Badger", 4);
        s.ready("Carl", "Don Cerro", 7);
        s.ready("Dan", "Adrianne", 4);
        s.hand("Anna", "Of Noble Blood");
        s.turn("Anna", Phase.MINION).run("Anna: Amadeo plays Of Noble Blood", "Anna: Don Cerro");
        assertTrue(s.asked.stream().anyMatch(q -> q.seat() == 2 && q.kind().equals("action.block")), asked(s));
        assertTrue(s.asked.stream().noneMatch(q -> q.seat() == 1 && q.kind().equals("action.block")), asked(s));

        Scenario t = Scenario.table("Anna", "Bob", "Carl", "Dan");
        t.ready("Anna", "Amadeo", 8);
        t.ready("Anna", "Don Cerro", 7);
        t.ready("Bob", "Badger", 4);
        t.ready("Dan", "Adrianne", 4);
        t.hand("Anna", "Of Noble Blood");
        t.turn("Anna", Phase.MINION).run("Anna: Amadeo plays Of Noble Blood", "Anna: Don Cerro");
        assertTrue(t.asked.stream().anyMatch(q -> q.seat() == 1 && q.kind().equals("action.block")), asked(t));
        assertTrue(t.asked.stream().anyMatch(q -> q.seat() == 3 && q.kind().equals("action.block")), asked(t));
    }

    /**
     * Shepherd's Innocence [ANI] is directed at every Methuselah controlling a card requiring Animalism (RBK
     * who-may-attempt-to-block): Carl, across the table, with a Jackal, may block it; Bob, the prey, with none, may not.
     */
    @Test
    void shepherdsInnocenceDirectedAtAnimalismControllers() {
        Scenario s = Scenario.table("Anna", "Bob", "Carl", "Dan");
        s.ready("Anna", "Bear Paw", 8);
        s.ready("Bob", "Badger", 4);
        int don = s.ready("Carl", "Don Cerro", 7);
        int jackal = s.on("Carl", "Jackal", don);
        s.ready("Dan", "Adrianne", 4);
        s.hand("Anna", "Shepherd's Innocence");
        s.turn("Anna", Phase.MINION).run("Anna: Bear Paw plays Shepherd's Innocence [ANI]");
        assertTrue(s.asked.stream().anyMatch(q -> q.seat() == 2 && q.kind().equals("action.block")), asked(s));
        assertTrue(s.asked.stream().noneMatch(q -> (q.seat() == 1 || q.seat() == 3) && q.kind().equals("action.block")), asked(s));
        s.run("Anna: Bear Paw");
        assertEquals(0, s.g.controller(jackal), log(s) + asked(s));
    }

    /**
     * Apparition can be played at any time in combat, even with no damage to prevent yet (LSJ 20010315): Andrei Puxon,
     * blocking, plays it before range in the first round.
     */
    @Test
    void apparitionBeforeRange() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Ayelech", 4);
        s.ready("Bob", "Andrei Puxon", 3);
        s.hand("Bob", "Apparition");
        s.turn("Anna", Phase.MINION).run("Anna: Ayelech bleeds Bob", "Bob: Andrei Puxon blocks", "Bob: play Apparition");
        String l = log(s);
        int played = indexOf(s.g.log, "Apparition");
        int range = indexOf(s.g.log, "range");
        assertTrue(played >= 0, l + asked(s));
        assertTrue(range < 0 || played < range, l);
        assertTrue(s.asked.stream().anyMatch(q -> (q.kind() + q.prompt()).contains("before")
                && q.options().stream().anyMatch(o -> o.label().contains("Apparition"))),
                s.asked.stream().map(q -> q.kind() + " " + q.prompt()).toList().toString());
    }

    /**
     * War Ghoul can lock and burn itself to burn a location during an action that would steal it (PIB 20121031): Bob
     * burns it against Entrancement [PRE], burning Anna's Alamut; the action fizzles: successful, with no effect.
     */
    @Test
    void warGhoulBurnsItselfBeforeEntrancement() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Amber", 5);
        int alamut = s.card("Anna", "Alamut", Zone.IN_PLAY);
        int war = s.ready("Bob", "War Ghoul", 5);
        s.hand("Anna", "Entrancement");
        s.turn("Anna", Phase.MINION).run("Anna: Amber plays Entrancement [PRE]", "Anna: Bob", "Anna: War Ghoul",
                "Bob: no block", "Bob: use War Ghoul \"burn location\"", "Bob: Alamut");
        String l = log(s);
        assertEquals(Zone.ASH_HEAP, s.c(war).zone, l + asked(s));
        assertEquals(Zone.ASH_HEAP, s.c(alamut).zone, l + asked(s));
        assertTrue(l.contains("fizzles"), l); // successful, with no effect (G00078)
    }

    /**
     * Alexandra can use her lock-or-unlock ability at any point during the turn, during a political action too
     * (TOM 19960214): while her Kine Resources Contested is under way, she locks another Toreador.
     */
    @Test
    void alexandraDuringAPoliticalAction() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Alexandra", 11);
        int other = s.ready("Anna", "Colin Flynn", 3);
        s.ready("Bob", "Badger", 4);
        s.hand("Anna", "Kine Resources Contested");
        s.turn("Anna", Phase.MINION).run("Anna: Alexandra plays Kine Resources Contested",
                "Anna: use Alexandra \"lock or unlock\"", "Anna: Colin Flynn", "Anna: lock");
        String l = log(s);
        assertTrue(s.c(other).locked, l + asked(s));
        assertTrue(indexOf(s.g.log, "Colin Flynn") < indexOf(s.g.log, "referendum") || indexOf(s.g.log, "referendum") < 0, l);
    }

    /**
     * Puppet Master used on the minion an action targets (G00108, LSJ 20020725): the action continues with the same
     * target, and Slaughtering the Herd [DOM], which needs a vampire of the predator's, fizzles once Anna has taken
     * Christanius.
     */
    @Test
    void puppetMasterStealsTheTargetDuringAnAction() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Accorri Giovanni", 6);
        int c = s.ready("Bob", "Christanius Lionel, The Mad Chronicler", 3);
        s.c(c).locked = true;
        int pm = s.on("Anna", "Puppet Master", c);
        s.c(pm).mode = 1;
        s.hand("Anna", "Slaughtering the Herd");
        s.turn("Anna", Phase.MINION).run("Anna: Accorri Giovanni plays Slaughtering the Herd [DOM]", "Anna: Bob",
                "Anna: Christanius", "Anna: use Puppet Master");
        String l = log(s);
        assertTrue(indexOf(s.g.log, "takes control of Christanius") < indexOf(s.g.log, "fizzles"), l);
        assertTrue(indexOf(s.g.log, "takes an action") < indexOf(s.g.log, "takes control of Christanius"), l);
    }

    /**
     * Puppet Master used on the minion attempting to block (G00108, LSJ 20080326): Anna takes Christanius as he
     * blocks her bleed, the attempt is no longer legal and fails, and the bleed goes through.
     */
    @Test
    void puppetMasterStealsTheBlocker() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Accorri Giovanni", 6);
        int c = s.ready("Bob", "Christanius Lionel, The Mad Chronicler", 3);
        int pm = s.on("Anna", "Puppet Master", c);
        s.c(pm).mode = 1;
        s.pool("Bob", 20);
        s.turn("Anna", Phase.MINION).run("Anna: Accorri Giovanni bleeds Bob", "Bob: Christanius Lionel, The Mad Chronicler blocks",
                "Anna: use Puppet Master");
        String l = log(s);
        assertTrue(indexOf(s.g.log, "takes control of Christanius") >= 0, l + asked(s));
        assertTrue(indexOf(s.g.log, "fails to block") > indexOf(s.g.log, "takes control of Christanius"), l);
        assertTrue(s.pool("Bob") < 20, l);
    }

    /**
     * Puppet Master used on a vampire in combat (G00108, LSJ 20020618): Christanius blocked Anna's bleed, and Anna takes
     * him before range; combat ends, and no strike is made.
     */
    @Test
    void puppetMasterStealsACombatant() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Accorri Giovanni", 6);
        int c = s.ready("Bob", "Christanius Lionel, The Mad Chronicler", 3);
        int pm = s.on("Anna", "Puppet Master", c);
        s.c(pm).mode = 1;
        s.ready("Bob", "Calebos", 4);
        s.c(s.ready("Anna", "Amber", 1)).locked = true;
        s.turn("Anna", Phase.MINION).run("Anna: Accorri Giovanni bleeds Bob", "Bob: Christanius Lionel, The Mad Chronicler blocks",
                "Anna: pass", "Anna: use Puppet Master");
        String l = log(s);
        assertTrue(indexOf(s.g.log, "combat ends") > indexOf(s.g.log, "takes control of Christanius"), l + asked(s));
        assertTrue(indexOf(s.g.log, "takes control of Christanius") > indexOf(s.g.log, "is blocked by"), l);
        assertTrue(s.g.log.stream().noneMatch(x -> x.contains("strikes") || x.contains("damage")), l);
    }

    /**
     * Mask of a Thousand Faces can't be used once an action modifier was played that the masking vampire could not have
     * played (RTR 19980623): after Bryan Van Duesen's Conditioning, Aaron Bathurst, with no Dominate, is not offered it.
     */
    @Test
    void maskNotAfterAModifierTheMaskerCouldNotPlay() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Bryan Van Duesen", 5);
        s.ready("Anna", "Aaron Bathurst", 4);
        s.hand("Anna", "Conditioning", "Mask of a Thousand Faces");
        s.turn("Anna", Phase.MINION).answer("Anna: Bryan Van Duesen bleeds Bob");
        Question q = s.g.next();
        assertTrue(q.options().stream().anyMatch(o -> o.label().contains("Mask of a Thousand Faces")), q.toString());
        s.answer("Anna: " + q.options().stream().filter(o -> o.label().contains("Conditioning [dom]")).findFirst().orElseThrow().label());
        q = s.g.next();
        assertFalse(q.options().stream().anyMatch(o -> o.label().contains("Mask of a Thousand Faces")), q.toString());
    }

    /**
     * A Ghoul Retainer may use a weapon of its employer's instead of its 1 damage, as if making the strike, side effects
     * included, its employer the bearer (LSJ 20080210, TOM 19951114): it fires Kathy Glens's Zip Gun, so Tamoszius takes
     * Kathy's hand strike and the gun's 1, and the gun's kick goes to Kathy.
     */
    @Test
    void ghoulRetainerUsesTheEmployersZipGun() {
        Scenario s = Scenario.table("Anna", "Bob");
        int tamoszius = s.ready("Anna", "Tamoszius", 5);
        int kathy = s.ready("Bob", "Kathy Glens", 4);
        s.c(s.on("Bob", "Ghoul Retainer", kathy)).counters = 2;
        s.on("Bob", "Zip Gun", kathy);
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius bleeds Bob", "Bob: Kathy Glens blocks", "Bob: hand strike",
                "Bob: Ghoul Retainer uses Zip Gun");
        String l = log(s);
        assertTrue(l.contains("Ghoul Retainer uses Zip Gun"), l + asked(s));
        assertEquals(5 - 1 - 1, s.c(tamoszius).counters, "Kathy's hand strike and the gun's 1: " + l);
        assertEquals(4 - 1 - 1, s.c(kathy).counters, "Tamoszius's hand strike and the gun's kick: " + l);
    }

    /**
     * Howler cannot use weapons, but a Ghoul Retainer on her can use a weapon she holds (LSJ 20040607): her .44 Magnum
     * is not offered as her strike, and the Ghoul fires it.
     */
    @Test
    void ghoulRetainerUsesHowlersWeapon() {
        Scenario s = Scenario.table("Anna", "Bob");
        int tamoszius = s.ready("Anna", "Tamoszius", 8);
        int howler = s.ready("Bob", "Howler", 6);
        s.c(s.on("Bob", "Ghoul Retainer", howler)).counters = 2;
        s.on("Bob", ".44 Magnum", howler);
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius bleeds Bob", "Bob: Howler blocks",
                "Bob: Ghoul Retainer uses .44 Magnum");
        String l = log(s);
        assertTrue(s.asked.stream().noneMatch(q -> q.kind().equals("combat.strike") && q.seat() == 1
                && q.options().stream().anyMatch(o -> o.label().contains(".44 Magnum"))), asked(s));
        assertTrue(l.contains("Ghoul Retainer uses .44 Magnum"), l + asked(s));
        assertEquals(8 - 2 - 2, s.c(tamoszius).counters, "Howler's hand strike at 2 strength and the Magnum's 2: " + l);
    }

    /**
     * A Ghoul Retainer uses a weapon as if making the strike, not only for damage, and gives no maneuver or press
     * (LSJ 20080210): it uses Kathy Glens's Rowan Ring, sending Tamoszius to torpor with the ring on him; with her Meat
     * Hook at close range, Kathy gets no optional press.
     */
    @Test
    void ghoulRetainerUsesRowanRingNotMeatHooksPress() {
        Scenario s = Scenario.table("Anna", "Bob");
        int tamoszius = s.ready("Anna", "Tamoszius", 5);
        int kathy = s.ready("Bob", "Kathy Glens", 4);
        s.c(s.on("Bob", "Ghoul Retainer", kathy)).counters = 2;
        int ring = s.on("Bob", "Rowan Ring", kathy);
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius bleeds Bob", "Bob: Kathy Glens blocks", "Bob: hand strike",
                "Bob: Ghoul Retainer uses Rowan Ring", "Bob: Tamoszius");
        String l = log(s);
        assertEquals(Zone.TORPOR, s.c(tamoszius).zone, l + asked(s));
        assertEquals(tamoszius, s.c(ring).host(), l);

        Scenario t = Scenario.table("Anna", "Bob");
        t.ready("Anna", "Tamoszius", 5);
        int k = t.ready("Bob", "Kathy Glens", 4);
        t.c(t.on("Bob", "Ghoul Retainer", k)).counters = 2;
        t.on("Bob", "Meat Hook", k);
        t.turn("Anna", Phase.MINION).run("Anna: Tamoszius bleeds Bob", "Bob: Kathy Glens blocks", "Bob: hand strike",
                "Bob: Ghoul Retainer uses Meat Hook");
        String m = log(t);
        assertTrue(m.contains("Ghoul Retainer uses Meat Hook"), m + asked(t));
        assertTrue(t.asked.stream().noneMatch(q -> q.seat() == 1 && q.kind().contains("press")
                && q.options().stream().anyMatch(o -> !o.pass())), m + asked(t));
    }

    /**
     * Blood to Water is played after range is chosen, before or after strikes are chosen (ANK 20200703, LSJ 20031008):
     * in the second round, Cohn Rose plays it before strikes are chosen.
     */
    @Test
    void bloodToWaterBeforeStrikes() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Cohn Rose", 5);
        int kathy = s.ready("Bob", "Kathy Glens", 4);
        s.hand("Anna", "Boxed In", "Blood to Water");
        s.turn("Anna", Phase.MINION).run("Anna: Cohn Rose bleeds Bob", "Bob: Kathy Glens blocks", "Anna: play Boxed In",
                "Anna: play Blood to Water [THA]");
        String l = log(s);
        assertTrue(s.asked.stream().anyMatch(q -> q.kind().equals("combat.before_strikes")
                && q.options().stream().anyMatch(o -> o.label().contains("Blood to Water"))), l + asked(s));
        int played = indexOf(s.g.log, "Blood to Water");
        assertTrue(played >= 0, l);
        assertTrue(s.g.log.subList(played, s.g.log.size()).stream().anyMatch(x -> x.contains("Cohn Rose strikes")), l);
        assertEquals(0, s.c(kathy).counters, l);
    }

    /**
     * A Ghoul Retainer cannot play ammo, but benefits from ammo its employer played in an earlier round (LSJ 20080210):
     * Tamoszius fires his .44 Magnum with Manstopper Rounds in the first round; in the second, he strikes by hand and the
     * Ghoul fires the gun, for 3.
     */
    @Test
    void ghoulRetainerBenefitsFromEarlierAmmo() {
        Scenario s = Scenario.table("Anna", "Bob");
        int tamoszius = s.ready("Anna", "Tamoszius", 8);
        s.c(s.on("Anna", "Ghoul Retainer", tamoszius)).counters = 2;
        s.on("Anna", ".44 Magnum", tamoszius);
        int alexandra = s.ready("Bob", "Alexandra", 10);
        s.hand("Anna", "Manstopper Rounds", "Boxed In");
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius bleeds Bob", "Bob: Alexandra blocks",
                "Anna: .44 Magnum: 2R damage", "Anna: play Manstopper Rounds", "Anna: play Boxed In", "Anna: hand strike",
                "Anna: Ghoul Retainer uses .44 Magnum");
        String l = log(s);
        assertTrue(l.contains("Ghoul Retainer uses .44 Magnum"), l + asked(s));
        // round 1: the Magnum's 3 and the Ghoul's 1; round 2: the hand strike's 1 and the Ghoul's Magnum, 3
        assertEquals(10 - 4 - 4, s.c(alexandra).counters, l);
    }

    /** Weather Control: each retainer on the combatants takes the same damage before range (its text). */
    @Test
    void weatherControlDamagesTheRetainers() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Ayelech", 7);
        int kathy = s.ready("Bob", "Kathy Glens", 4);
        int ghoul = s.on("Bob", "Ghoul Retainer", kathy);
        s.c(ghoul).counters = 2;
        s.hand("Anna", "Weather Control");
        s.turn("Anna", Phase.MINION).run("Anna: Ayelech bleeds Bob", "Bob: Kathy Glens blocks",
                "Anna: play Weather Control [tha] with Ayelech");
        String l = log(s);
        assertTrue(l.contains("Ghoul Retainer takes 1 damage, 1 life left"), l + asked(s));
    }

    /**
     * Disguised Weapon [OBF] is usable as the vampire chooses its strike, and a unique weapon the opposing minion already
     * chose as its strike, contested by it, has no effect (LSJ 19980319): Tamoszius strikes with his Sengir Dagger,
     * Lucretia equips her own copy as she chooses her strike, and the dagger's strike does nothing.
     */
    @Test
    void disguisedWeaponWhenChoosingAStrike() {
        Scenario s = Scenario.table("Anna", "Bob");
        int tamoszius = s.ready("Anna", "Tamoszius", 5);
        int dagger = s.on("Anna", "Sengir Dagger", tamoszius);
        int lucretia = s.ready("Bob", "Lucretia, Cess Queen", 5);
        s.card("Bob", "Sengir Dagger", Zone.HAND);
        s.hand("Bob", "Disguised Weapon");
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius bleeds Bob", "Bob: Lucretia, Cess Queen blocks",
                "Anna: Sengir Dagger: strength aggravated damage", "Bob: Disguised Weapon [OBF]", "Bob: Sengir Dagger");
        String l = log(s);
        assertEquals(Zone.CONTESTED, s.c(dagger).zone, l + asked(s));
        assertEquals(5 - 1, s.c(tamoszius).counters, "Lucretia's hand strike: " + l);
        assertEquals(5, s.c(lucretia).counters, "the dagger's strike does nothing: " + l);
    }

    /**
     * Veiled Sight can be played on a minion with 0 stealth, leaving the stealth unchanged (LSJ 20021211): against a
     * basic bleed at 0 stealth, Salbatore plays [CHI] for its strike.
     */
    @Test
    void veiledSightAtZeroStealth() {
        Scenario s = Scenario.table("Anna", "Bob");
        int walter = s.ready("Anna", "Sir Walter Nash", 3);
        s.ready("Bob", "Salbatore Bokkengro", 3);
        s.hand("Bob", "Veiled Sight");
        s.turn("Anna", Phase.MINION).run("Anna: Sir Walter Nash bleeds Bob", "Bob: Salbatore Bokkengro blocks",
                "Bob: play Veiled Sight [CHI] with Salbatore Bokkengro", "Bob: Veiled Sight: steal");
        String l = log(s);
        assertTrue(l.contains("Sir Walter Nash is blocked by Salbatore Bokkengro"), l + asked(s));
        assertTrue(s.g.log().stream().anyMatch(x -> x.startsWith("Salbatore Bokkengro strikes: Veiled Sight: steal")), l + asked(s));
        assertEquals(3 - 1, s.c(walter).counters, "1 stolen: " + l);
    }

    /**
     * Machine Blitz's damage is set as it is announced (LSJ 19970224): Ian Forestal's Blitz copies Hector Sosa's .44
     * Magnum at 2, and the Manstopper Rounds Hector plays on the gun afterwards don't raise it.
     */
    @Test
    void machineBlitzDamageSetAsAnnounced() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Ian Forestal", 8);
        int hector = s.ready("Bob", "Hector Sosa", 6);
        s.on("Bob", ".44 Magnum", hector);
        s.hand("Anna", "Machine Blitz");
        s.hand("Bob", "Manstopper Rounds");
        s.turn("Anna", Phase.MINION).run("Anna: Ian Forestal bleeds Bob", "Bob: Hector Sosa blocks",
                "Anna: strike with Machine Blitz [tha]", "Anna: .44 Magnum", "Bob: .44 Magnum: 2R damage",
                "Bob: play Manstopper Rounds");
        String l = log(s);
        assertTrue(l.contains("Manstopper Rounds"), l + asked(s));
        assertEquals(6 - 2, s.c(hector).counters, "the Blitz's 2, not the gun's 3: " + l);
    }

    /**
     * Blood of the Cobra [QUI] plays a non-ranged Quietus strike from hand as if ranged, but a hand or melee weapon portion
     * stays close range only (RTR 20010711): at long range, Kamau Jafari's Scorpion's Touch through the Cobra inflicts no
     * hand damage, and still goes on Kathy Glens.
     */
    @Test
    void bloodOfTheCobraPlaysAQuietusStrikeAsRanged() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Kamau Jafari", 4);
        int kathy = s.ready("Bob", "Kathy Glens", 4);
        int touch = s.card("Anna", "Scorpion's Touch", Zone.HAND);
        s.hand("Anna", "Fake Out", "Blood of the Cobra");
        s.turn("Anna", Phase.MINION).run("Anna: Kamau Jafari bleeds Bob", "Bob: Kathy Glens blocks", "Anna: play Fake Out",
                "Anna: strike with Blood of the Cobra [QUI]", "Anna: Scorpion's Touch");
        String l = log(s);
        assertTrue(l.contains("plays Scorpion's Touch with Blood of the Cobra"), l + asked(s));
        assertEquals(kathy, s.c(touch).host(), l);
        assertEquals(4, s.c(kathy).counters, "no hand damage at long range: " + l);
    }

    /**
     * A wake can be used in a card's "as played" window, so that a locked vampire may then cancel it (LSJ 20021011):
     * Arthur Denholm, locked, wakes with Eyes of Argus [AUS] as Conditioning is played and cancels it with Touch of
     * Clarity [DEM].
     */
    @Test
    void wakeInTheAsPlayedWindowThenTouchOfClarity() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Accorri Giovanni", 6);
        int arthur = s.ready("Bob", "Arthur Denholm", 5);
        s.c(arthur).locked = true;
        s.hand("Anna", "Conditioning");
        s.hand("Bob", "Eyes of Argus", "Touch of Clarity");
        int bob = s.pool("Bob");
        s.turn("Anna", Phase.MINION).run("Anna: Accorri Giovanni bleeds Bob", "Anna: play Conditioning [DOM]",
                "Bob: play Eyes of Argus [AUS]", "Bob: play Touch of Clarity [DEM]");
        String l = log(s);
        assertTrue(l.contains("Conditioning is cancelled") || l.contains("cancels Conditioning"), l + asked(s));
        assertEquals(bob - 1, s.pool("Bob"), "the basic bleed only: " + l);
    }

    /**
     * An opponent can play a reaction to wake as Psalm of the Damned is played, before its effects apply (ANK 20231028):
     * Arthur Denholm, locked and chosen by the Psalm, wakes with Eyes of Argus [AUS] in its "as played" window.
     */
    @Test
    void wakeAsPsalmOfTheDamnedIsPlayed() {
        Scenario s = Scenario.table("Anna", "Bob");
        int unnamed = s.ready("Anna", "unnamed, The", 6);
        s.on("Anna", "Maleficia", unnamed);
        int arthur = s.ready("Bob", "Arthur Denholm", 5);
        s.c(arthur).locked = true;
        s.hand("Anna", "Psalm of the Damned");
        s.hand("Bob", "Eyes of Argus");
        s.turn("Anna", Phase.MINION).run("Anna: unnamed, The bleeds Bob", "Anna: play Psalm of the Damned [mal]",
                "Anna: Arthur Denholm", "Bob: play Eyes of Argus [AUS]");
        String l = log(s);
        int eyes = indexOf(s.g.log, "Eyes of Argus");
        assertTrue(eyes >= 0, l + asked(s));
        assertTrue(indexOf(s.g.log, "Arthur Denholm wakes") > indexOf(s.g.log, "play Psalm of the Damned"), l);
        assertTrue(indexOf(s.g.log, "Arthur Denholm wakes") < indexOf(s.g.log, "bleeds Bob for"), l);
    }

    /**
     * Once Unleash Hell's Fury attempts to block, other cards affect its intercept as they would a minion's
     * (ANK 20211112-2): Anna's KRCG News Radio gives it +1 intercept against Dolphin Black's 3 stealth, and it blocks.
     */
    @Test
    void krcgNewsRadioOnUnleashHellsFury() {
        Scenario s = Scenario.table("Anna", "Bob");
        int fury = s.card("Anna", "Unleash Hell's Fury", Zone.IN_PLAY);
        s.card("Anna", "KRCG News Radio", Zone.IN_PLAY);
        s.ready("Anna", "unnamed, The", 4);
        int dolphin = s.ready("Bob", "Dolphin Black", 6);
        s.hand("Bob", "Lost in Crowds", "Swallowed by the Night");
        s.pool("Anna", 20);
        s.turn("Bob", Phase.MINION).run("Bob: Dolphin Black bleeds Anna", "Anna: Unleash Hell's Fury blocks",
                "Bob: play Lost in Crowds [OBF]", "Bob: play Swallowed by the Night [obf]",
                "Anna: use KRCG News Radio \"intercept\"", "Anna: Unleash Hell's Fury");
        String l = log(s);
        assertTrue(l.contains("Dolphin Black is blocked by Unleash Hell's Fury"), l + asked(s));
        assertEquals(20, s.pool("Anna"), l);
        assertEquals(Zone.ASH_HEAP, s.c(fury).zone(), l);
        assertEquals(Zone.TORPOR, s.c(dolphin).zone(), "the Fury's aggravated damage: " + l);
    }

    /** Felicia Mostrom bleeds Anna and Andrei Puxon blocks; Anna holds Illusions of the Kindred. */
    static Scenario illusions() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Andrei Puxon", 5);
        s.ready("Bob", "Felicia Mostrom", 5);
        s.hand("Anna", "Illusions of the Kindred");
        return s;
    }

    /**
     * Illusions of the Kindred [chi]: combat ends, the bottom card of the crypt comes into play with half its capacity in
     * blood, contesting nothing even with the same name as a vampire in play (LSJ 19991110), enters combat with the
     * opposing minion, and is removed from the game at the end of that combat.
     */
    @Test
    void illusionsOfTheKindred() {
        Scenario s = illusions();
        int andrei = s.g.player(s.seat("Anna")).zone(Zone.READY).getFirst();
        int copy = s.card("Anna", "Andrei Puxon", Zone.CRYPT);
        s.turn("Bob", Phase.MINION).run("Bob: Felicia Mostrom bleeds Anna", "Anna: Andrei Puxon blocks",
                "Anna: play Illusions of the Kindred [chi]");
        String l = log(s);
        assertEquals(Zone.READY, s.c(andrei).zone(), "no contest: " + l);
        assertEquals(2L, s.g.log.stream().filter(x -> x.startsWith("combat: ")).count(), l);
        assertEquals(Zone.REMOVED, s.c(copy).zone(), l);
    }

    /** If the combat goes on (Telepathic Tracking), Illusions of the Kindred does nothing (RTR 20020501). */
    @Test
    void illusionsOfTheKindredNotWhenCombatGoesOn() {
        Scenario s = illusions();
        int copy = s.card("Anna", "Andrei Puxon", Zone.CRYPT);
        s.hand("Bob", "Telepathic Tracking");
        s.turn("Bob", Phase.MINION).run("Bob: Felicia Mostrom bleeds Anna", "Anna: Andrei Puxon blocks",
                "Anna: play Illusions of the Kindred [chi]", "Bob: play Telepathic Tracking [AUS] with Felicia Mostrom");
        String l = log(s);
        assertTrue(l.contains("round 2 instead of the end of combat"), l + asked(s));
        assertEquals(Zone.CRYPT, s.c(copy).zone(), l);
        assertEquals(1L, s.g.log.stream().filter(x -> x.startsWith("combat: ")).count(), l);
    }

    /** Illusions of the Kindred queues a combat: Psyche! can't queue another after it (LSJ 19971003). */
    @Test
    void noPsycheAfterIllusionsOfTheKindred() {
        Scenario s = illusions();
        s.card("Anna", "Andrei Puxon", Zone.CRYPT);
        s.hand("Bob", "Psyche!");
        s.turn("Bob", Phase.MINION).run("Bob: Felicia Mostrom bleeds Anna", "Anna: Andrei Puxon blocks",
                "Anna: play Illusions of the Kindred [chi]");
        // the first combat ends before range, so the [cel] press is the illusion's combat's: [CEL] is not offered before it
        List<String> psyche = s.asked.stream().flatMap(q -> q.options().stream()).map(o -> o.label())
                .filter(x -> x.contains("Psyche!")).toList();
        assertTrue(psyche.isEmpty() || psyche.getFirst().contains("[cel]"), asked(s));
        // without the Illusions it is offered as that combat would end
        s = illusions();
        s.hand("Bob", "Psyche!");
        s.turn("Bob", Phase.MINION).run("Bob: Felicia Mostrom bleeds Anna", "Anna: Andrei Puxon blocks");
        assertTrue(s.asked.stream().anyMatch(q -> q.options().stream().anyMatch(o -> o.label().contains("Psyche!"))), asked(s));
    }

    /** A second Jimmy Dunn brought in by Illusions of the Kindred doesn't contest, so the first doesn't burn (LSJ 19991110). */
    @Test
    void illusionsOfTheKindredJimmyDunn() {
        Scenario s = illusions();
        int jimmy = s.ready("Anna", "Jimmy Dunn", 2);
        int copy = s.card("Anna", "Jimmy Dunn", Zone.CRYPT);
        s.turn("Bob", Phase.MINION).run("Bob: Felicia Mostrom bleeds Anna", "Anna: Andrei Puxon blocks",
                "Anna: play Illusions of the Kindred [chi]");
        String l = log(s);
        assertEquals(Zone.READY, s.c(jimmy).zone(), l);
        assertEquals(2L, s.g.log.stream().filter(x -> x.startsWith("combat: ")).count(), l);
        assertTrue(s.c(copy).zone() != Zone.CRYPT, l);
    }

    /**
     * The card's effect, its blood included, resolves before what the vampire's entering play sets off (ANK 20240724):
     * Erlik comes in with 5 blood and may hand it out as he enters play.
     */
    @Test
    void illusionsOfTheKindredErlik() {
        Scenario s = illusions();
        int egothha = s.uncontrolled("Anna", "Egothha", 0);
        s.card("Anna", "Erlik", Zone.CRYPT);
        s.turn("Bob", Phase.MINION).run("Bob: Felicia Mostrom bleeds Anna", "Anna: Andrei Puxon blocks",
                "Anna: play Illusions of the Kindred [chi]", "Anna: 1 blood to Egothha", "Anna: 1 blood to Egothha",
                "Anna: stop");
        assertEquals(2, s.c(egothha).counters(), "Erlik's blood, gained before his ability: " + log(s) + asked(s));
    }

    /** Illusions of the Kindred can't be played while another combat waits (Siren's Lure's: RTR 20020501). */
    @Test
    void noIllusionsWithACombatWaiting() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Tamoszius", 5);
        s.ready("Anna", "Delilah Monroe", 5);
        s.ready("Bob", "Kathy Glens", 4);
        s.ready("Bob", "Andrei Puxon", 5);
        s.card("Bob", "Andrei Puxon", Zone.CRYPT);
        s.hand("Anna", "Siren's Lure");
        s.hand("Bob", "Illusions of the Kindred");
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius bleeds Bob", "Bob: Kathy Glens blocks",
                "Anna: play Siren's Lure [mel] with Delilah Monroe", "Bob: Andrei Puxon blocks");
        String l = log(s);
        assertTrue(l.contains("combat: Tamoszius and Andrei Puxon"), l + asked(s));
        assertFalse(offered(s, "Bob", "Illusions of the Kindred"), asked(s));
    }

    /**
     * An illusion that doesn't enter combat is removed at the end of the action (LSJ 19991110): Nestor Kaba, kept ready by
     * Undead Persistence, goes to torpor as the combat Illusions of the Kindred ends ends, so the illusion has no opponent.
     */
    @Test
    void illusionWithNoOpponentRemovedAfterTheAction() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Andrei Puxon", 6);
        int copy = s.card("Anna", "Andrei Puxon", Zone.CRYPT);
        int nestor = s.ready("Bob", "Nestor Kaba", 0);
        s.hand("Anna", "Illusions of the Kindred");
        s.hand("Bob", "Undead Persistence");
        s.turn("Anna", Phase.MINION).run("Anna: Andrei Puxon bleeds Bob", "Bob: Nestor Kaba blocks", "Anna: pass",
                "Bob: Undead Persistence [for]", "Bob: press", "Anna: play Illusions of the Kindred [chi]");
        String l = log(s);
        assertEquals(Zone.TORPOR, s.c(nestor).zone(), l);
        assertEquals(1L, s.g.log.stream().filter(x -> x.startsWith("combat: ")).count(), "no combat for the illusion: " + l);
        assertEquals(Zone.REMOVED, s.c(copy).zone(), l);
    }

    /** An illusion burned in combat goes to the ash heap and stays there (PIB 20110810). */
    @Test
    void illusionBurnedInCombatStaysInTheAshHeap() {
        Scenario s = illusions();
        int felicia = s.g.player(s.seat("Bob")).zone(Zone.READY).getFirst();
        s.on("Bob", "Flamethrower", felicia);
        int copy = s.card("Anna", "Eddie Gaines", Zone.CRYPT);
        s.turn("Bob", Phase.MINION).run("Bob: Felicia Mostrom bleeds Anna", "Anna: Andrei Puxon blocks",
                "Anna: play Illusions of the Kindred [chi]", "Bob: Flamethrower: 2R aggravated damage");
        String l = log(s);
        assertTrue(l.contains("Eddie Gaines is burned by aggravated damage"), l);
        assertEquals(Zone.ASH_HEAP, s.c(copy).zone(), l);
    }

    /**
     * An illusion with a title casts its votes even with another copy of the title in play (LSJ 20030419): Cardano's
     * illusion diablerises Felicia Mostrom with Amaranth, and votes in the blood hunt beside Anna's own Cardano.
     */
    @Test
    void illusionVotesWithItsTitle() {
        Scenario s = illusions();
        s.ready("Anna", "Cardano", 9);
        int felicia = s.g.player(s.seat("Bob")).zone(Zone.READY).getFirst();
        s.c(felicia).counters = 0;
        int copy = s.card("Anna", "Cardano", Zone.CRYPT);
        s.hand("Anna", "Amaranth");
        s.turn("Anna", Phase.MINION).run("Anna: Andrei Puxon bleeds Bob", "Bob: Felicia Mostrom blocks",
                "Anna: play Illusions of the Kindred [chi]", "Anna: play Amaranth",
                "Anna: Cardano: 2 votes against", "Anna: Cardano: 2 votes against");
        String l = log(s);
        assertTrue(l.contains("the referendum fails, 0 to 4"), "both Cardanos vote: " + l + asked(s));
    }

    /**
     * The new combat of Illusions of the Kindred happens even if the vampire who played it goes to torpor (ANK 20180104):
     * Andrei Puxon, wounded and kept ready by Undead Persistence, plays it (The Shard paying its blood) and goes to torpor
     * as that combat ends; the illusion still fights Felicia Mostrom.
     */
    @Test
    void illusionFightsThoughItsPlayerGoesToTorpor() {
        Scenario s = Scenario.table("Anna", "Bob").edge("Anna");
        int andrei = s.ready("Anna", "Andrei Puxon", 0);
        s.card("Anna", "Shard, London, The", Zone.IN_PLAY);
        int copy = s.card("Anna", "Eddie Gaines", Zone.CRYPT);
        s.ready("Bob", "Felicia Mostrom", 5);
        s.hand("Anna", "Illusions of the Kindred", "Undead Persistence");
        s.turn("Bob", Phase.MINION).run("Bob: Felicia Mostrom bleeds Anna", "Anna: Andrei Puxon blocks",
                "Anna: Undead Persistence [for]", "Anna: press", "Anna: play Illusions of the Kindred [chi]",
                "Anna: use Shard, London, The");
        String l = log(s);
        assertEquals(Zone.TORPOR, s.c(andrei).zone(), l + asked(s));
        assertTrue(l.contains("combat: Eddie Gaines and Felicia Mostrom"), l + asked(s));
        assertEquals(Zone.REMOVED, s.c(copy).zone(), l);
    }

    /**
     * Telepathic Tracking and Psyche! can be played before or after "at the end of combat" effects (G00142, LSJ
     * 20021113): Anna resolves Conquer the Beast's burn as the combat would end, then Bob's Telepathic Tracking starts a
     * new round, with no more presses from it.
     */
    @Test
    void telepathicTrackingAfterAnEndOfCombatEffect() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Amavi", 8);
        s.ready("Bob", "Felicia Mostrom", 6);
        s.hand("Anna", "Conquer the Beast");
        s.hand("Bob", "Telepathic Tracking");
        int conquer = ArikaTurboTest.find(s, "Conquer the Beast");
        s.turn("Anna", Phase.MINION).run("Anna: Amavi bleeds Bob", "Bob: Felicia Mostrom blocks",
                "Anna: Conquer the Beast [ani]", "Anna: resolve Conquer the Beast's end of combat now",
                "Bob: play Telepathic Tracking [AUS] with Felicia Mostrom");
        List<String> l = s.g.log();
        int burn = indexOf(l, "Conquer the Beast's end of combat resolves now");
        assertTrue(burn >= 0 && burn < indexOf(l, "instead of the end of combat"), log(s) + asked(s));
        assertEquals(Zone.ASH_HEAP, s.c(conquer).zone(), log(s));
    }

    /** Psyche! [CEL] after an "at the end of combat" effect (LSJ 20021113): Conquer the Beast burned first, then the combat queued. */
    @Test
    void psycheAfterAnEndOfCombatEffect() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Amavi", 8);
        s.ready("Bob", "Felicia Mostrom", 6);
        s.hand("Anna", "Conquer the Beast");
        s.hand("Bob", "Psyche!");
        int conquer = ArikaTurboTest.find(s, "Conquer the Beast");
        s.turn("Anna", Phase.MINION).run("Anna: Amavi bleeds Bob", "Bob: Felicia Mostrom blocks",
                "Anna: Conquer the Beast [ani]", "Anna: resolve Conquer the Beast's end of combat now",
                "Bob: play Psyche! [CEL] with Felicia Mostrom");
        List<String> l = s.g.log();
        int burn = indexOf(l, "Conquer the Beast's end of combat resolves now");
        int psyche = indexOf(l, "play Psyche! [CEL]");
        assertTrue(burn >= 0 && psyche > burn, log(s) + asked(s));
        assertEquals(Zone.ASH_HEAP, s.c(conquer).zone(), log(s));
        assertEquals(2L, l.stream().filter(x -> x.startsWith("combat: ")).count(), log(s));
    }

    /**
     * Primal Instincts [AUS] cancels the strike with the rest of its card's effect (RTR 20040501): Homa's Thrown Sewer
     * Lid [POT], cancelled, deals no damage and gives no optional press.
     */
    @Test
    void primalInstinctsCancelsTheWholeStrike() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Homa", 6);
        int felicia = s.ready("Bob", "Felicia Mostrom", 6);
        s.hand("Anna", "Fake Out", "Thrown Sewer Lid", "Primal Instincts");
        s.turn("Anna", Phase.MINION).run("Anna: Homa bleeds Bob", "Bob: Felicia Mostrom blocks", "Anna: play Fake Out",
                "Anna: strike with Thrown Sewer Lid [POT]", "Anna: play Primal Instincts [AUS]");
        String l = log(s);
        assertTrue(l.contains("Primal Instincts"), l + asked(s));
        assertEquals(6, s.c(felicia).counters, l);
        assertFalse(offered(s, "Anna", "optional press"), asked(s));
    }

    /**
     * Weather Control's damage waits while both minions play their pre-range effects, and other damage dealt before range
     * is prevented and mended with it (ANK 20170930): Krassimir's Outside the Hourglass [TEM] adds 2 to Claus Wegener's 1,
     * who prevents the 2 with Elemental Stoicism but not Weather Control's unpreventable 1.
     */
    @Test
    void weatherControlMendedWithOtherPreRangeDamage() {
        Scenario s = Scenario.table("Anna", "Bob");
        int claus = s.ready("Anna", "Claus Wegener", 6);
        int krassimir = s.ready("Bob", "Krassimir", 6);
        s.hand("Anna", "Weather Control", "Elemental Stoicism", "Elemental Stoicism", "Elemental Stoicism");
        s.hand("Bob", "Outside the Hourglass");
        s.turn("Bob", Phase.MINION).run("Bob: Krassimir bleeds Anna", "Anna: Claus Wegener blocks", "Bob: pass",
                "Anna: play Weather Control [tha]", "Bob: play Outside the Hourglass [TEM]",
                "Anna: play Elemental Stoicism [for]", "Anna: play Elemental Stoicism [for]");
        String l = log(s);
        assertTrue(s.asked.stream().anyMatch(q -> q.prompt().contains("Claus Wegener takes 3 damage")), l + asked(s));
        assertEquals(4, s.c(claus).counters, "Weather Control's 1 and the hand strike's 1: " + l);
        assertEquals(1, s.g.player(s.seat("Anna")).zone(Zone.HAND).stream().filter(c -> s.g.name(c).equals("Elemental Stoicism")).count(), l);
        assertTrue(indexOf(s.g.log, "prevents") < indexOf(s.g.log, "range: "), l);
    }

    /**
     * Outside the Hourglass [TEM]'s damage at a range already set to long sets off Improvised Flamethrower (LSJ 20100709):
     * Krassimir's Sniper Rifle sets the range, and his 2 damage before range burns Kathy Glens's Flamethrower.
     */
    @Test
    void outsideTheHourglassAtLongRangeSetsOffImprovisedFlamethrower() {
        Scenario s = Scenario.table("Anna", "Bob");
        int kathy = s.ready("Anna", "Kathy Glens", 6);
        int fl = s.on("Anna", "Improvised Flamethrower", kathy);
        int krassimir = s.ready("Bob", "Krassimir", 6);
        s.on("Bob", "Sniper Rifle", krassimir);
        s.hand("Bob", "Outside the Hourglass");
        s.turn("Anna", Phase.MINION).run("Anna: Kathy Glens bleeds Bob", "Bob: Krassimir blocks", "Bob: use Sniper Rifle",
                "Bob: play Outside the Hourglass [TEM]");
        String l = log(s);
        assertTrue(l.contains("long"), l + asked(s));
        assertEquals(Zone.ASH_HEAP, s.c(fl).zone(), l + asked(s));
    }

    /**
     * Puppet Master used during another Methuselah's action in your minion phase (G00108, PIB 20150501): Bob's Persia
     * hunts through Madness Network in Anna's minion phase; Carl declines to block, Ayelech's attempt fails, then Anna
     * takes Carl's Christanius. Carl still may not block, and Anna, who has not declined, may block with Christanius.
     */
    @Test
    void puppetMasterStealsAMinionBlockerDeclined() {
        Scenario s = Scenario.table("Anna", "Bob", "Carl");
        s.ready("Anna", "Ayelech", 4);
        s.card("Bob", "Madness Network", Zone.IN_PLAY);
        s.ready("Bob", "Persia, The Beautiful Statue", 3);
        int c = s.ready("Carl", "Christanius Lionel, The Mad Chronicler", 3);
        int pm = s.on("Anna", "Puppet Master", c);
        s.c(pm).mode = 1;
        s.turn("Anna", Phase.MINION).run("Anna: end the minion phase", "Bob: Persia, The Beautiful Statue hunts",
                "Carl: no block", "Anna: Ayelech blocks", "Anna: use Puppet Master");
        String l = log(s);
        assertTrue(l.contains("takes control of Christanius"), l + asked(s));
        assertTrue(offered(s, "Anna", "Christanius Lionel, The Mad Chronicler blocks"), l + asked(s));
    }

    /**
     * Marked Path after an action directed at a set of Methuselahs: the controller of its vampire is not part of the set
     * (LSJ 20100527). Arthur Denholm's Path marks Bob and Carl (his Wave of Insanity [DEM] against both); taken by Bob with
     * Puppet Master, his Wave against Carl alone is against the same set, and the Path's stealth is offered against Luma.
     */
    @Test
    void markedPathSetLeavesOutItsController() {
        Scenario s = Scenario.table("Anna", "Bob", "Carl");
        int arthur = s.ready("Anna", "Arthur Denholm", 6);
        int pm = s.on("Bob", "Puppet Master", arthur);
        s.c(pm).mode = 1;
        int path = s.on("Anna", "Marked Path", arthur);
        s.c(path).markedSeats = List.of(s.seat("Bob"), s.seat("Carl"));
        s.c(path).kinds.put("stealth", 1);
        s.hand("Bob", "Wave of Insanity");
        s.ready("Carl", "Political Ally", 1);
        int luma = s.ready("Carl", "Luma, Stone Beauty", 6);
        s.on("Carl", "Defender of the Haven", luma);
        s.turn("Bob", Phase.MINION).run("Bob: use Puppet Master", "Bob: Arthur Denholm plays Wave of Insanity [DEM]",
                "Carl: Luma, Stone Beauty blocks");
        String l = log(s);
        assertTrue(l.contains("takes control of Arthur"), l + asked(s));
        assertTrue(offered(s, "Bob", "Marked Path"), l + asked(s));
    }

    /**
     * Mask of a Thousand Faces is not usable once the acting vampire's inherent stealth has been used on the action and
     * the masking vampire has none (RTR 19980623): Gerald Windham's +1 stealth beats Kathy Glens's attempt, and Aaron
     * Bathurst may no longer take the bleed over.
     */
    @Test
    void maskNotAfterInherentStealthUsed() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Gerald Windham", 5);
        s.ready("Anna", "Aaron Bathurst", 4);
        s.ready("Bob", "Kathy Glens", 4);
        s.hand("Anna", "Mask of a Thousand Faces", "Conditioning");
        s.turn("Anna", Phase.MINION).answer("Anna: Gerald Windham bleeds Bob");
        Question q = s.g.next();
        assertTrue(q.options().stream().anyMatch(o -> o.label().contains("Mask of a Thousand Faces")), q.toString());
        s.answer("Anna: pass");
        s.run("Bob: Kathy Glens blocks");
        String l = log(s);
        assertTrue(l.contains("Kathy Glens fails to block"), l + asked(s));
        assertTrue(s.asked.stream().skip(3).anyMatch(x -> x.seat() == s.seat("Anna") && x.options().size() > 1), asked(s));
        assertFalse(s.asked.stream().skip(3).anyMatch(x -> x.options().stream().anyMatch(o -> o.label().contains("Mask of a Thousand Faces"))),
                l + asked(s));
    }

    /**
     * Infernal Pursuit [CEL] with two cards to replace at once (Disguised Weapon and the weapon it equips from hand): each
     * is replaced on its own, its additional card drawn and the hand discarded down before the next (ANK 20180925-1).
     */
    @Test
    void infernalPursuitReplacesOneCardAtATime() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Tamoszius", 5);
        s.ready("Bob", "Darrell Boyce, Consul", 6);
        s.g.handRule = true;
        s.hand("Bob", "Infernal Pursuit", "Disguised Weapon", ".44 Magnum", "Kine Resources Contested",
                "Kine Resources Contested", "Kine Resources Contested", "Kine Resources Contested");
        s.library("Bob", "Open Grate", "Open Grate", "Open Grate", "Open Grate", "Open Grate", "Open Grate", "Open Grate",
                "Open Grate", "Open Grate", "Open Grate");
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius bleeds Bob", "Bob: Darrell Boyce, Consul blocks",
                "Bob: play Infernal Pursuit [CEL]", "Bob: discard Kine Resources Contested",
                "Bob: play Disguised Weapon [OBF]", "Bob: .44 Magnum", "Bob: discard Kine Resources Contested",
                "Bob: discard Kine Resources Contested");
        List<String> lines = s.g.log();
        int eq = indexOf(lines, "is equipped with .44 Magnum");
        // the weapon's replacement: drawn, its additional card, then the discard down, after the card's own
        int extras = 0;
        for (String x : lines) {
            if (x.equals("Bob draws an additional card")) {
                extras++;
            }
        }
        assertEquals(2, extras, "one for Disguised Weapon, one for the weapon: " + log(s));
        int last = lines.lastIndexOf("Bob draws an additional card");
        assertTrue(last > eq && lines.subList(last, lines.size()).stream().anyMatch(x -> x.contains("down to hand size")), log(s));
        int prev = lines.subList(0, last).lastIndexOf("Bob draws an additional card");
        assertTrue(lines.subList(prev, last).stream().anyMatch(x -> x.contains("down to hand size")),
                "the discard comes between the two replacements: " + log(s));
    }

    /**
     * Brainwash targets a vampire in the prey's uncontrolled region by position, its player not knowing which it is
     * (LSJ 20040728): the choice names the cards' places, never the vampires.
     */
    @Test
    void brainwashTargetsByPosition() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Tamoszius", 3);
        s.hand("Anna", "Brainwash");
        s.ready("Bob", "Arika", 6);
        s.uncontrolled("Bob", "Kathy Glens", 1);
        int felicia = s.uncontrolled("Bob", "Felicia Mostrom", 0);
        s.turn("Anna", Phase.MASTER).run("Anna: play Brainwash", "Anna: card 2 of Bob's uncontrolled region");
        assertTrue(s.c(felicia).attached.stream().anyMatch(c -> s.g.name(c).equals("Brainwash")), log(s) + asked(s));
        assertTrue(s.asked.stream().flatMap(q -> q.options().stream())
                .noneMatch(o -> o.label().contains("Kathy") || o.label().contains("Felicia")), asked(s));
    }

    /**
     * Pounce's +2 takes the properties of the hand strike's damage (TOM 19960225): Ebanezer Roush's hand strikes are
     * aggravated (Claws of the Dead [pro]), flying with Patagia, so all 3 of Pounce's damage is aggravated, and Daliyah's
     * Mythic Form, which prevents only non-aggravated damage, is not offered; without Claws it is.
     */
    @Test
    void pouncesBonusIsAggravatedWithTheHandStrike() {
        assertFalse(offered(pounce(true), "Bob", "prevent 1"));
        assertTrue(offered(pounce(false), "Bob", "prevent 1"));
    }

    private static Scenario pounce(boolean claws) {
        Scenario s = Scenario.table("Anna", "Bob");
        int eb = s.ready("Anna", "Ebanezer Roush", 6);
        s.on("Anna", "Patagia: Flaps Allowing Limited Flight", eb);
        s.hand("Anna", "Claws of the Dead", "Pounce");
        s.ready("Bob", "Daliyah", 4);
        s.hand("Bob", "Mythic Form");
        List<String> steps = new java.util.ArrayList<>(List.of("Anna: Ebanezer Roush bleeds Bob", "Bob: Daliyah blocks"));
        if (claws) {
            steps.add("Anna: play Claws of the Dead [pro]");
        }
        steps.addAll(List.of("Anna: use Patagia", "Bob: play Mythic Form [pro]", "Anna: strike with Pounce"));
        s.turn("Anna", Phase.MINION).run(steps.toArray(String[]::new));
        assertTrue(log(s).contains("strikes: strike with Pounce"), log(s) + asked(s));
        return s;
    }

    /**
     * The Grandest Trick: the acting Kiasyd is a mortal ally for the action, with no starting life, so Vagabond Mystic
     * cannot add life to him (LSJ 20011214-1); vampires cannot block him.
     */
    @Test
    void grandestTrickNoStartingLife() {
        Scenario s = Scenario.table("Anna", "Bob");
        int greer = s.ready("Anna", "Greer Worder", 3);
        s.ready("Anna", "Vagabond Mystic", 2);
        s.hand("Anna", "Grandest Trick, The", "Leverage");
        s.edge("Anna");
        s.ready("Bob", "Kathy Glens", 4);
        s.turn("Anna", Phase.MINION).answer("Anna: Greer Worder bleeds Bob").answer("Anna: play Grandest Trick, The");
        Question q = s.g.next();
        assertTrue(s.g.isAlly(greer) && !s.g.isVampire(greer), log(s) + q);
        assertEquals(1, s.c(greer).counters, "2 blood paid: " + log(s));
        assertFalse(q.options().stream().anyMatch(o -> o.label().contains("Vagabond Mystic")), q.toString());
        s.run();
        assertFalse(offered(s, "Bob", "Kathy Glens blocks"), asked(s));
        assertTrue(s.g.isVampire(greer), "a vampire again after the action: " + log(s));
    }

    /**
     * Left for Dead can be used on a vampire treated as an ally by The Grandest Trick (LSJ 20100527): Bob's Greer
     * Worder, down to 0 life against Anna's Renegade Garou, is not burned.
     */
    @Test
    void grandestTrickLeftForDead() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Renegade Garou", 3);
        s.hand("Anna", "Left for Dead");
        int greer = s.ready("Bob", "Greer Worder", 3);
        s.hand("Bob", "Grandest Trick, The");
        s.turn("Bob", Phase.MINION).run("Bob: Greer Worder bleeds Anna", "Bob: play Grandest Trick, The", "Anna: Renegade Garou blocks",
                "Anna: play Left for Dead");
        String l = log(s);
        assertTrue(l.contains("Left for Dead"), l + asked(s));
        assertEquals(Zone.READY, s.c(greer).zone(), l + asked(s));
        assertTrue(s.c(greer).attached.stream().anyMatch(c -> s.g.name(c).equals("Left for Dead")), l);
    }

    /**
     * Call the Great Beast: Cybele puts it on herself with 10 ritual counters; her +1 stealth action adds the 11th, so
     * the card becomes a 9-capacity Independent infernal vampire with 9 blood, 4 strength, 3 bleed and the three
     * Disciplines chosen at the superior level, and Cybele burns.
     */
    @Test
    void callTheGreatBeast() {
        Scenario s = Scenario.table("Anna", "Bob");
        int cybele = s.ready("Anna", "Cybele", 4);
        s.hand("Anna", "Call the Great Beast");
        s.ready("Bob", "Kathy Glens", 4);
        s.turn("Anna", Phase.MINION).run("Anna: Cybele plays Call the Great Beast", "Bob: no block");
        int beast = ArikaTurboTest.find(s, "Call the Great Beast");
        assertEquals(10, s.c(beast).kinds.getOrDefault("ritual", 0), log(s) + asked(s));
        s.c(cybele).locked = false;
        s.turn("Anna", Phase.MINION).run("Anna: Cybele others Call the Great Beast", "Bob: no block", "Anna: Potence", "Anna: Celerity", "Anna: Fortitude");
        String l = log(s);
        assertEquals(Zone.READY, s.c(beast).zone(), l + asked(s));
        assertEquals(Zone.ASH_HEAP, s.c(cybele).zone(), l);
        assertTrue(s.g.isVampire(beast) && s.g.capacity(beast) == 9 && s.c(beast).counters == 9, l);
        assertTrue(s.g.has(beast, com.github.enerccio.vtes.cards.DisciplineLevel.parse("[POT]").orElseThrow()) && s.g.has(beast, com.github.enerccio.vtes.cards.DisciplineLevel.parse("[CEL]").orElseThrow())
                && s.g.has(beast, com.github.enerccio.vtes.cards.DisciplineLevel.parse("[FOR]").orElseThrow()) && !s.g.has(beast, com.github.enerccio.vtes.cards.DisciplineLevel.parse("[ani]").orElseThrow()), l);
        assertEquals(4, s.g.strength(beast), l);
        assertTrue(s.g.infernal(beast), l);
    }

    /**
     * The action that puts the 11th counter on Call the Great Beast puts a vampire into play, so Blood Cult Awareness
     * Network gives it -1 stealth (LSJ 20060815): at 0 stealth, a blocker with no intercept blocks it.
     */
    @Test
    void callTheGreatBeastUnderBloodCultAwarenessNetwork() {
        Scenario s = Scenario.table("Anna", "Bob");
        int cybele = s.ready("Anna", "Cybele", 4);
        int beast = s.on("Anna", "Call the Great Beast", cybele);
        s.c(beast).kinds.put("ritual", 10);
        s.card("Bob", "Blood Cult Awareness Network", Zone.IN_PLAY);
        s.ready("Bob", "Jack \"Hannibal137\" Harmon", 4);
        s.turn("Anna", Phase.MINION).run("Anna: Cybele others Call the Great Beast", "Bob: blocks");
        assertTrue(s.c(beast).kinds.getOrDefault("ritual", 0) == 10 && s.c(beast).zone() != Zone.READY, log(s) + asked(s));
        assertTrue(log(s).contains("Cybele is blocked by Jack"), log(s));
    }

    /** Undue Influence adds blood to an uncontrolled vampire, so Blood Cult Awareness Network gives it -1 stealth (G00076). */
    @Test
    void undueInfluenceUnderBloodCultAwarenessNetwork() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Laura Goldman", 3);
        s.uncontrolled("Anna", "Tamoszius", 0);
        s.hand("Anna", "Undue Influence");
        s.card("Bob", "Blood Cult Awareness Network", Zone.IN_PLAY);
        s.ready("Bob", "Jack \"Hannibal137\" Harmon", 4);
        s.turn("Anna", Phase.MINION).run("Anna: Laura Goldman plays Undue Influence", "Anna: Tamoszius", "Bob: blocks");
        assertTrue(log(s).contains("Laura Goldman is blocked by Jack"), log(s) + asked(s));
    }

    /** Web of Knives Recruit is not an action to put a vampire in play: no -1 stealth from Blood Cult Awareness Network (LSJ 20060616-2). */
    @Test
    void webOfKnivesRecruitIsNotUnderBloodCultAwarenessNetwork() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Kamau Jafari", 5);
        s.hand("Anna", "Web of Knives Recruit");
        s.card("Bob", "Blood Cult Awareness Network", Zone.IN_PLAY);
        s.ready("Bob", "Jack \"Hannibal137\" Harmon", 4);
        s.turn("Anna", Phase.MINION).run("Anna: Kamau Jafari plays Web of Knives Recruit", "Bob: blocks");
        assertFalse(log(s).contains("Kamau Jafari is blocked"), log(s) + asked(s));
    }

    /**
     * Call the Great Beast with an 11-capacity Baali becomes a vampire at once, so it cannot be played while you control
     * a Great Beast vampire already (LSJ 20101130): Cybele with a Celerity master card is capacity 11.
     */
    @Test
    void callTheGreatBeastNotWithASecondBeast() {
        Scenario s = beastScenario(false);
        assertTrue(log(s).contains("becomes a 9-capacity"), log(s) + asked(s));
        assertFalse(offered(beastScenario(true), "Anna", "Cybele plays Call the Great Beast"));
    }

    private static Scenario beastScenario(boolean beastInPlay) {
        Scenario s = Scenario.table("Anna", "Bob");
        int cybele = s.ready("Anna", "Cybele", 4);
        s.on("Anna", "Celerity", cybele);
        if (beastInPlay) {
            int b = s.card("Anna", "Call the Great Beast", Zone.READY);
            s.c(b).minted = new CardInstance.Minted(9, null, true);
            s.c(b).counters = 9;
        }
        s.hand("Anna", "Call the Great Beast");
        s.ready("Bob", "Kathy Glens", 4);
        s.turn("Anna", Phase.MINION);
        if (!beastInPlay) {
            s.run("Anna: Cybele plays Call the Great Beast", "Bob: no block", "Anna: Potence", "Anna: Celerity", "Anna: Fortitude");
        } else {
            s.run();
        }
        return s;
    }

    /**
     * Withdrawing (Rulebook p. 38): Bob, his library exhausted and his hand short, announces the intent in his unlock
     * phase; with nothing lost by his next one, he leaves the game with 1 victory point, Anna, his predator, gaining
     * nothing. Under Anna's Brinksmanship he must attempt it, and his success ousts her.
     */
    @Test
    void withdrawalSucceeds() {
        Scenario s = withdrawal(false);
        assertTrue(s.g.player(s.seat("Bob")).ousted(), log(s));
        assertEquals(Vp.ONE, s.g.player(s.seat("Bob")).vp(), log(s));
        assertEquals(30, s.pool("Anna"), log(s));
        assertEquals(Vp.ZERO, s.g.player(s.seat("Anna")).vp(), log(s));
    }

    /** A withdrawal fails if the Methuselah loses pool before the next unlock phase, even if gained back (p. 38). */
    @Test
    void withdrawalFailsOnALoss() {
        Scenario s = withdrawal(true);
        assertFalse(s.g.player(s.seat("Bob")).ousted(), log(s));
        assertTrue(log(s).contains("withdrawal fails"), log(s));
    }

    private static Scenario withdrawal(boolean loss) {
        Scenario s = Scenario.table("Anna", "Bob", "Carl");
        s.ready("Anna", "Tamoszius", 3);
        s.ready("Bob", "Kathy Glens", 3);
        s.ready("Carl", "Ayelech", 3);
        s.hand("Bob", "Deflection");
        s.g.handRule = true;
        s.turn("Bob", Phase.UNLOCK).run("Bob: announce the intent to withdraw");
        assertTrue(log(s).contains("announces the intent to withdraw"), log(s) + asked(s));
        if (loss) {
            s.g.burnPool(s.seat("Bob"), 1);
            s.g.gainPool(s.seat("Bob"), 1, "test");
        }
        s.turn("Bob", Phase.UNLOCK).run();
        return s;
    }

    /** Brinksmanship: Bob must attempt to withdraw; when he does, its player Anna is ousted. */
    @Test
    void brinksmanshipOustsItsPlayer() {
        Scenario s = Scenario.table("Anna", "Bob", "Carl");
        s.ready("Anna", "Tamoszius", 3);
        s.card("Anna", "Brinksmanship", Zone.IN_PLAY);
        s.ready("Bob", "Kathy Glens", 3);
        s.ready("Carl", "Ayelech", 3);
        s.hand("Bob", "Deflection");
        s.g.handRule = true;
        s.turn("Bob", Phase.UNLOCK).run();
        assertTrue(log(s).contains("announces the intent to withdraw (Brinksmanship)"), log(s) + asked(s));
        s.turn("Bob", Phase.UNLOCK).run();
        assertTrue(s.g.player(s.seat("Bob")).ousted() && s.g.player(s.seat("Anna")).ousted(), log(s));
    }

    /**
     * Will of the Council: Akram, a primogen, burns it to play Parity Shift, which requires a prince, as if he were one;
     * without it he is not offered the card.
     */
    @Test
    void willOfTheCouncilPlaysAsAPrince() {
        Scenario s = Scenario.table("Anna", "Bob");
        int akram = s.ready("Anna", "Akram", 4);
        s.hand("Anna", "Parity Shift");
        s.ready("Bob", "Kathy Glens", 3);
        s.pool("Anna", 10);
        s.turn("Anna", Phase.MINION);
        assertFalse(labels(s.g.next()).contains("Akram plays Parity Shift"), labels(s.g.next()));
        int will = s.on("Anna", "Will of the Council", akram);
        s.turn("Anna", Phase.MINION).run("Anna: Akram plays Parity Shift", "Bob: no block");
        String l = log(s);
        assertTrue(l.contains("as if prince"), l + asked(s));
        assertEquals(Zone.ASH_HEAP, s.c(will).zone(), l);
    }

    /**
     * Mata Hari plays cards requiring a clan or a sect as if she were of it: The Grandest Trick (Kiasyd) as her action is
     * announced, still usable while she is then treated as an ally (LSJ 20070301), and Command of the Harpies, which
     * requires a Camarilla vampire; Kathy Glens, a Toreador, is offered neither.
     */
    @Test
    void mataHariPlaysAsAnyClanAndSect() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Mata Hari", 4);
        s.ready("Anna", "Akram", 4);
        s.hand("Anna", "Grandest Trick, The", "Command of the Harpies");
        s.ready("Bob", "Kathy Glens", 3);
        s.ready("Bob", "Anson", 3);
        s.turn("Anna", Phase.MINION);
        assertTrue(labels(s.g.next()).contains("Mata Hari plays Command of the Harpies"), labels(s.g.next()));
        s.answer("Anna: Mata Hari bleeds Bob");
        assertTrue(labels(s.g.next()).contains("play Grandest Trick, The"), labels(s.g.next()));
        Scenario t = Scenario.table("Anna", "Bob");
        t.ready("Anna", "Cybele", 4);
        t.hand("Anna", "Grandest Trick, The", "Command of the Harpies");
        t.ready("Bob", "Anson", 3);
        t.turn("Anna", Phase.MINION);
        assertFalse(labels(t.g.next()).contains("Command of the Harpies"), labels(t.g.next()));
        t.answer("Anna: Cybele bleeds Bob");
        assertFalse(labels(t.g.next()).contains("Grandest Trick"), labels(t.g.next()));
    }

    private static String labels(Question q) {
        return q.options().stream().map(Question.Option::label).toList().toString();
    }

    /**
     * Mata Hari's ability still works while The Grandest Trick treats her as an ally (LSJ 20070301): she plays Gang
     * Tactics (Nosferatu antitribu) after it.
     */
    @Test
    void mataHariGrantWhileAnAlly() {
        Scenario s = Scenario.table("Anna", "Bob");
        int mata = s.ready("Anna", "Mata Hari", 4);
        s.hand("Anna", "Grandest Trick, The", "Gang Tactics");
        s.ready("Bob", "Kathy Glens", 3);
        s.turn("Anna", Phase.MINION).answer("Anna: Mata Hari bleeds Bob").answer("Anna: play Grandest Trick, The");
        Question q = s.g.next();
        assertTrue(s.g.isAlly(mata), log(s));
        assertTrue(labels(q).contains("play Gang Tactics"), labels(q));
    }

    /**
     * Sacrifice: Mata Hari, made capacity 8 with a Master: Discipline card, calls it as if Sabbat, but its target must
     * share her real clan (LSJ 20100526): Sasha Miklos (Ravnos) may be chosen, Kathy Glens (Toreador) may not.
     */
    @Test
    void sacrificeMatchesMataHarisOwnClan() {
        Scenario s = Scenario.table("Anna", "Bob");
        int mata = s.ready("Anna", "Mata Hari", 4);
        s.on("Anna", "Potence", mata);
        s.hand("Anna", "Sacrifice");
        s.ready("Bob", "Kathy Glens", 3);
        s.ready("Bob", "Sasha Miklos", 3);
        s.turn("Anna", Phase.MINION).answer("Anna: Mata Hari plays Sacrifice").answer("Bob: no block");
        Question q = s.g.next();
        assertTrue(labels(q).contains("Sasha Miklos") && !labels(q).contains("Kathy Glens"), log(s) + labels(q));
    }

    /** The predator of a Methuselah who withdraws with Gambit Accepted in play gains its victory point (RTR 20040501). */
    @Test
    void gambitAcceptedOnWithdrawal() {
        Scenario s = Scenario.table("Anna", "Bob", "Carl");
        s.ready("Anna", "Tamoszius", 3);
        s.ready("Bob", "Kathy Glens", 3);
        s.card("Bob", "Gambit Accepted", Zone.IN_PLAY);
        s.ready("Carl", "Ayelech", 3);
        s.hand("Bob", "Deflection");
        s.g.handRule = true;
        s.turn("Bob", Phase.UNLOCK).run("Bob: announce the intent to withdraw");
        s.turn("Bob", Phase.UNLOCK).run();
        assertEquals(Vp.ONE, s.g.player(s.seat("Bob")).vp(), log(s));
        assertEquals(Vp.ONE, s.g.player(s.seat("Anna")).vp(), log(s));
    }
}
