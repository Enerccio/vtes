package com.github.enerccio.vtes.engine;

import java.util.List;
import org.junit.jupiter.api.Test;

import static com.github.enerccio.vtes.engine.DeckRulingsTest.log;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The rulings of Keepers of Tradition's cards, and the earlier rulings that waited for them. */
class KeepersOfTraditionRulingsTest {

    private static boolean offered(Scenario s, String text) {
        return s.asked.stream().anyMatch(q -> q.options().stream().anyMatch(o -> o.label().contains(text)))
                || s.labels().stream().anyMatch(l -> l.contains(text));
    }

    /**
     * Andre LeRoux on his own bleed: used as the bleed would be successful, like Spying Mission (LSJ 20081123), -1 then
     * +2 for the turn, so +1 (LSJ 20081124-2).
     */
    @Test
    void andreOnHisOwnBleed() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Andre LeRoux", 3);
        int pool = s.pool("Bob");
        s.turn("Anna", Phase.MINION).run("Anna: Andre LeRoux bleeds Bob", "Anna: use Andre LeRoux");
        assertTrue(s.asked("Anna", "action.would_succeed").stream()
                .anyMatch(q -> q.options().stream().anyMatch(o -> o.label().contains("Andre LeRoux"))), log(s));
        assertEquals(pool - 2, s.pool("Bob"), log(s));
    }

    /**
     * Andre LeRoux: once per successful bleed, but again on another bleed in the turn (LSJ 20081123); after it only the
     * cards usable when the bleed would be successful may be played (LSJ 20090205).
     */
    @Test
    void andreOncePerBleed() {
        Scenario s = Scenario.table("Anna", "Bob");
        int andre = s.ready("Anna", "Andre LeRoux", 3);
        s.ready("Anna", "Johannes Castelein", 5);
        s.ready("Anna", "Hiram \"Hide\" DeVries", 3);
        s.hand("Anna", "Conditioning");
        int pool = s.pool("Bob");
        s.turn("Anna", Phase.MINION).run("Anna: Johannes Castelein bleeds Bob", "Anna: use Andre LeRoux");
        assertEquals(pool, s.pool("Bob"), log(s)); // his bleed of 1 reduced to 0
        // the window after his use: nothing but Spying Mission-like cards, and not Andre again
        long offers = s.asked("Anna", "action.would_succeed").stream()
                .filter(q -> q.options().stream().anyMatch(o -> o.label().contains("Andre LeRoux"))).count();
        assertEquals(1, offers, log(s));
        assertFalse(s.asked("Anna", "action.would_succeed").stream()
                .anyMatch(q -> q.options().stream().anyMatch(o -> o.label().contains("Conditioning"))), log(s));
        pool = s.pool("Bob");
        s.run("Anna: Hiram \"Hide\" DeVries bleeds Bob", "Anna: use Andre LeRoux");
        assertEquals(pool, s.pool("Bob"), log(s)); // Hiram's bleed of 1 reduced to 0
        pool = s.pool("Bob");
        s.run("Anna: Andre LeRoux bleeds Bob");
        assertEquals(pool - 5, s.pool("Bob"), log(s)); // 1, +2 twice
        assertEquals(3, s.c(andre).counters, log(s));
    }

    /**
     * Andre LeRoux: not after Spying Mission, and once he has reduced a bleed to 0 it is no longer successful, so no
     * Spying Mission (PIB 20150612).
     */
    @Test
    void andreAndSpyingMission() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Andre LeRoux", 3);
        s.ready("Anna", "Santaleous", 6);
        s.hand("Anna", "Spying Mission");
        s.turn("Anna", Phase.MINION).until("Anna: Santaleous bleeds Bob").until("Anna: use Andre LeRoux");
        s.asked.clear();
        s.run();
        assertFalse(offered(s, "Spying Mission"), log(s));

        Scenario t = Scenario.table("Anna", "Bob");
        t.ready("Anna", "Andre LeRoux", 3);
        t.ready("Anna", "Santaleous", 6);
        t.hand("Anna", "Spying Mission");
        t.turn("Anna", Phase.MINION).run("Anna: Santaleous bleeds Bob", "Anna: play Spying Mission");
        long andre = t.asked.stream().filter(q -> q.kind().equals("action.would_succeed"))
                .filter(q -> q.options().stream().anyMatch(o -> o.label().contains("Andre LeRoux"))).count();
        assertEquals(1, andre, log(t)); // offered beside Spying Mission, not after it
    }

    /**
     * Santaleous: he may cancel master cards as often as his blood lasts (ANK 20200420-2), and the cancelled card's cost
     * is paid (LSJ 20090601-2).
     */
    @Test
    void santaleousCancelsMasterCards() {
        Scenario s = Scenario.table("Anna", "Bob");
        int san = s.ready("Anna", "Santaleous", 7);
        s.ready("Bob", "Hiram \"Hide\" DeVries", 3);
        s.hand("Bob", "Dreams of the Sphinx", "Information Highway");
        int pool = s.pool("Bob");
        s.turn("Bob", Phase.MASTER);
        s.g.extraMasterActions = 1; // two master cards to cancel
        s.run("Bob: play Dreams of the Sphinx", "Anna: use Santaleous",
                "Bob: play Information Highway", "Anna: use Santaleous");
        assertEquals(1, s.c(san).counters, log(s));
        assertEquals(pool - 1, s.pool("Bob"), log(s)); // Dreams' 1 pool paid, Information Highway costs none
        assertEquals(2, log(s).split("is cancelled", -1).length - 1, log(s));
    }

    /**
     * Donald Cargill burns his blood after the referendum's effects, an oust included (LSJ 20090115-2), even when his
     * predator is ousted by them.
     */
    @Test
    void donaldCargillAfterTheReferendum() {
        Scenario s = Scenario.table("Anna", "Bob", "Carl");
        int donald = s.ready("Anna", "Donald Cargill", 3);
        String pred = s.g.seatName(s.g.predator(s.seat("Anna")));
        s.ready(pred, "Johannes Castelein", 5);
        s.hand(pred, "Kine Resources Contested");
        s.pool(pred, 1);
        String other = s.g.seatName(s.g.prey(s.seat("Anna")));
        s.turn(pred, Phase.MINION).run(pred + ": Johannes Castelein plays Kine Resources Contested",
                pred + ": 1 point to " + pred, pred + ": 1 point to " + other, pred + ": 1 point to " + other,
                pred + ": 1 point to " + other, pred + ": Johannes Castelein: 2 votes for");
        assertTrue(s.ousted(pred), log(s));
        assertEquals(2, s.c(donald).counters, log(s));
        String l = log(s);
        assertTrue(l.indexOf("ousted") < l.indexOf("Donald Cargill burns"), l);
    }

    /** Epikasta Rigatos takes back only the action card she played in that action (ANK 20180628). */
    @Test
    void epikastaOnlyThisActionsCard() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Epikasta Rigatos", 5);
        s.card("Anna", "Soul Scan", Zone.ASH_HEAP);
        s.turn("Anna", Phase.MINION).run("Anna: Epikasta Rigatos hunts");
        assertFalse(offered(s, "use Epikasta"), log(s));
    }

    /**
     * Kateline Nadasdy makes a priscus abstain, its ballot too (LSJ 19971001), and her abstention cancels votes and
     * ballots already cast (LSJ 20100311).
     */
    @Test
    void katelineCancelsAPriscussBallot() {
        Scenario s = Scenario.table("Anna", "Bob");
        int k = s.ready("Anna", "Kateline Nadasdy", 4);
        s.ready("Bob", "Gisela Harden, The Winnower", 5);
        s.ready("Bob", "Bronwen", 5);
        s.hand("Bob", "Kine Resources Contested");
        s.turn("Bob", Phase.MINION).run("Bob: Gisela Harden, The Winnower plays Kine Resources Contested",
                "Bob: 1 point to Anna", "Bob: 1 point to Anna", "Bob: 1 point to Anna", "Bob: 1 point to Bob",
                "Bob: Bronwen: 1 ballot for", "Anna: use Kateline Nadasdy", "Anna: Bronwen");
        assertEquals(3, s.c(k).counters, log(s));
        assertTrue(log(s).contains("Bronwen abstains"), log(s));
        assertFalse(log(s).contains("prisci block casts"), log(s)); // its ballot cast already is cancelled
    }

    /** Walker Grimes: only his controller's master cards targeting him cost more (LSJ 20081124-1). */
    @Test
    void walkerGrimesOnlyHisController() {
        Scenario s = Scenario.table("Anna", "Bob");
        int w = s.ready("Anna", "Walker Grimes", 3);
        assertEquals(1, Statics.targetingCost(s.g, Scenario.byName("Aching Beauty"), java.util.List.of(w), s.seat("Anna")));
        assertEquals(0, Statics.targetingCost(s.g, Scenario.byName("Aching Beauty"), java.util.List.of(w), s.seat("Bob")));
    }

    /** Tryphosa: a Malkavian's bleed costs its extra blood only if it succeeds (PIB 20121031). */
    @Test
    void tryphosaCostOnlyOnSuccess() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Tryphosa", 5);
        int san = s.ready("Anna", "Santaleous", 6);
        s.ready("Bob", "Ariadne", 3);
        s.hand("Bob", "Eyes of the Beast");
        s.turn("Anna", Phase.MINION).run("Anna: Santaleous bleeds Bob", "Bob: Ariadne blocks", "Bob: Eyes of the Beast [pro]");
        assertTrue(log(s).contains("is blocked"), log(s));
        assertFalse(log(s).contains("Santaleous pays"), log(s));
    }

    /** Dr. Solomon Grey: his pool is burned as he enters play, before a contest with another copy (LSJ 20080526). */
    @Test
    void solomonGreyBurnsBeforeTheContest() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Bob", "Dr. Solomon Grey", 2);
        s.uncontrolled("Anna", "Dr. Solomon Grey", 2);
        int pool = s.pool("Anna");
        s.turn("Anna", Phase.INFLUENCE).run("Anna: move Dr. Solomon Grey to the ready region");
        assertEquals(pool - 1, s.pool("Anna"), log(s));
        String l = log(s);
        assertTrue(l.indexOf("burns 1 pool") < l.indexOf("contest"), l);
    }

    /** Baron Dieudonne is no baron: he cannot play cards requiring one (PIB 20151116). */
    @Test
    void baronDieudonneIsNoBaron() {
        Scenario s = Scenario.table("Anna", "Bob");
        int d = s.ready("Anna", "Baron Dieudonne", 5);
        assertFalse(s.g.title(d) != null && s.g.title(d).toString().equalsIgnoreCase("baron"), log(s));
        assertEquals("prince", String.valueOf(s.g.title(d)).toLowerCase(java.util.Locale.ROOT), log(s));
    }

    /** Ruxandra: the cards are all discarded at once, then replaced (LSJ 19981005). */
    @Test
    void ruxandraDiscardsAtOnce() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Ruxandra", 5);
        s.g.handRule = true;
        s.hand("Anna", "Conditioning", "Bonding", "Soul Scan");
        s.library("Anna", "Auspex", "Celerity", "Potence");
        s.turn("Anna", Phase.DISCARD).run("Anna: use Ruxandra", "Anna: Conditioning", "Anna: Bonding", "Anna: Soul Scan");
        String l = log(s);
        assertEquals(3, s.g.player(s.seat("Anna")).zone(Zone.ASH_HEAP).size(), l);
        assertTrue(!l.contains("draws") || l.lastIndexOf("discards") < l.indexOf("draws"), l);
    }

    /** Sergei Voshkov: the card drawn to replace the one he discards is not seen (ANK 20211020). */
    @Test
    void sergeiDoesNotSeeTheReplacement() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Johannes Castelein", 5);
        s.ready("Bob", "Sergei Voshkov, The Eye", 5);
        s.hand("Anna", "Soul Scan");
        s.library("Anna", "Charisma");
        s.turn("Anna", Phase.MINION).run("Anna: Johannes Castelein bleeds Bob", "Bob: Sergei Voshkov, The Eye blocks",
                "Bob: use Sergei", "Bob: yes", "Bob: Soul Scan");
        int charisma = ArikaTurboTest.find(s, "Charisma");
        assertEquals(Zone.HAND, s.c(charisma).zone, log(s));
        assertFalse(s.g.knows(s.seat("Bob"), charisma), log(s));
    }

    /** Josef von Bauren: once for each discard phase action (ANK 20190725). */
    @Test
    void josefWithTwoDiscardPhaseActions() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Josef von Bauren", 5);
        s.card("Anna", "Powerbase: Los Angeles", Zone.IN_PLAY);
        s.hand("Bob", "Conditioning", "Bonding", "Soul Scan");
        s.turn("Anna", Phase.DISCARD).run("Anna: use Powerbase: Los Angeles", "Anna: gain_discard", "Anna: use Josef",
                "Anna: Bob", "Anna: use Josef", "Anna: Bob");
        assertEquals(2, s.g.player(s.seat("Bob")).zone(Zone.ASH_HEAP).size(), log(s));
    }

    /** Osric Vladislav: only as the acting minion when stealth is needed, and again when it is needed again (LSJ 20020814). */
    @Test
    void osricOnlyWhenStealthIsNeeded() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Osric Vladislav", 5);
        s.card("Anna", "Palace Hunting Ground", Zone.IN_PLAY);
        s.card("Anna", "Jungle Hunting Ground", Zone.IN_PLAY);
        s.turn("Anna", Phase.MINION).run("Anna: Osric Vladislav bleeds Bob");
        assertFalse(offered(s, "use Osric"), log(s));
    }

    /** Karen Suadela keeps her title, and her sect, under Fall of the Camarilla, a Gehenna event (LSJ 20081124). */
    @Test
    void karenKeepsHerTitleUnderTheFall() {
        Scenario s = Scenario.table("Anna", "Bob");
        int karen = s.ready("Anna", "Karen Suadela", 3);
        int johannes = s.ready("Anna", "Johannes Castelein", 3);
        s.card("Bob", "Fall of the Camarilla", Zone.IN_PLAY);
        assertEquals("Camarilla", String.valueOf(s.g.sect(karen)), log(s));
        assertEquals("Independent", String.valueOf(s.g.sect(johannes)), log(s));
        // no action from a Gehenna event; no Veil of Darkness reveal for her cards
        Scenario t = Scenario.table("Anna", "Bob");
        t.ready("Anna", "Karen Suadela", 3);
        t.ready("Bob", "Brandon Grime", 4);
        t.card("Bob", "Restricted Vitae", Zone.IN_PLAY);
        t.card("Bob", "Veil of Darkness", Zone.IN_PLAY);
        t.hand("Anna", "Enchant Kindred");
        t.uncontrolled("Anna", "Andre LeRoux", 0);
        t.library("Anna", "Charisma");
        t.turn("Anna", Phase.MINION).pending();
        assertFalse(t.labels().stream().anyMatch(l -> l.contains("Restricted Vitae")), t.labels().toString());
        t.run("Anna: Karen Suadela plays Enchant Kindred");
        assertFalse(log(t).contains("reveals"), log(t));
    }

    /** Agate Talisman: a vampire with capacity below 4 may hold it, but not lock it for the vote (LSJ 20030607). */
    @Test
    void agateTalismanOnASmallVampire() {
        Scenario s = Scenario.table("Anna", "Bob");
        int andre = s.ready("Anna", "Andre LeRoux", 3);
        s.hand("Anna", "Agate Talisman");
        s.turn("Anna", Phase.MINION).run("Anna: Andre LeRoux equips with Agate Talisman");
        int talisman = ArikaTurboTest.find(s, "Agate Talisman");
        assertEquals(andre, s.c(talisman).host(), log(s));
        assertFalse(Abilities.legal(s.g, s.seat("Anna"), Abilities.Window.PHASE).stream()
                .anyMatch(u -> u.card() == talisman), log(s));
    }

    /** Leech may steal from a vampire with no blood (RTR 20010711). */
    @Test
    void leechTargetsAnEmptyVampire() {
        Scenario t = Scenario.table("Anna", "Bob");
        t.card("Anna", "Ghouled Street Thug", Zone.READY);
        t.ready("Bob", "Brandon Grime", 0);
        t.hand("Anna", "Leech");
        t.turn("Anna", Phase.MINION).run();
        assertTrue(t.labels().stream().anyMatch(l -> l.contains("Leech")), t.labels().toString());
    }

    /** Kaymakli Fragment makes no vampire Sabbat: a Camarilla bearer can't draw with it (PIB 20150809). */
    @Test
    void kaymakliFragmentGivesNoSect() {
        Scenario s = Scenario.table("Anna", "Bob");
        int j = s.ready("Anna", "Johannes Castelein", 5);
        s.on("Anna", "Kaymakli Fragment", j);
        s.turn("Anna", Phase.MINION).run();
        assertFalse(s.labels().stream().anyMatch(l -> l.contains("draw")), s.labels().toString());
        assertEquals("Camarilla", String.valueOf(s.g.sect(j)), log(s));
    }

    /** Heroic Might's strikes are Potence strikes: Increased Strength adds to its 2R damage (LSJ 20081120-2). */
    @Test
    void heroicMightStrikesArePotence() {
        Scenario s = Scenario.table("Anna", "Bob");
        int u = s.ready("Anna", "Ugadja", 8);
        s.on("Anna", "Heroic Might", u);
        s.c(ArikaTurboTest.find(s, "Heroic Might")).kinds.put("superior", 1);
        int b = s.ready("Bob", "Brandon Grime", 5);
        s.hand("Anna", "Increased Strength");
        s.turn("Anna", Phase.MINION).run("Anna: Ugadja bleeds Bob", "Bob: Brandon Grime blocks",
                "Anna: play Increased Strength [POT]", "Anna: 2R damage");
        assertEquals(1, s.c(b).counters, log(s)); // 2 + 2 from Increased Strength
    }

    /** Loki's Gift [PRO]: the blood burned from the other vampire is 1, whatever the hunt's bonuses (ANK 20220809). */
    @Test
    void lokisGiftBurnIgnoresHuntBonus() {
        Scenario s = Scenario.table("Anna", "Bob");
        int a = s.ready("Anna", "Ariadne", 3);
        int b = s.ready("Bob", "Brandon Grime", 4);
        s.hand("Anna", "Loki's Gift");
        s.turn("Anna", Phase.MINION).run("Anna: Ariadne plays Loki's Gift [PRO]", "Anna: Brandon Grime");
        assertEquals(3, s.c(b).counters, log(s));
    }

    /**
     * Force of Personality [PRE] is played as the action is announced, before any other modifier (ANK 20190425), and
     * the action card is replaced before it is played (ANK 20181208).
     */
    @Test
    void forceOfPersonalityAsAnnounced() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Johannes Castelein", 5);
        s.hand("Anna", "Force of Personality", "Bonding");
        s.turn("Anna", Phase.MINION).run("Anna: Johannes Castelein bleeds Bob", "Anna: Bonding");
        assertFalse(log(s).contains("Force of Personality"), log(s)); // its window was before Bonding's
        Scenario t = Scenario.table("Anna", "Bob");
        t.ready("Anna", "Johannes Castelein", 5);
        t.g.handRule = true;
        t.hand("Anna", "Kine Resources Contested", "Force of Personality", "Bonding", "Bonding", "Bonding", "Bonding", "Bonding");
        t.library("Anna", "Charisma");
        t.turn("Anna", Phase.MINION).until("Anna: Johannes Castelein plays Kine Resources Contested").until("Anna: Force of Personality");
        // the action card was replaced before Force of Personality was played (ANK 20181208)
        assertTrue(t.g.player(t.seat("Anna")).zone(Zone.HAND).stream().anyMatch(c -> t.g.name(c).equals("Charisma")), log(t));
    }

    /** Horseshoes burning an ally is a (D) action burning it: Predator's Transformation [ABO] (ANK 20220507). */
    @Test
    void horseshoesBurnsAnAlly() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Ugadja", 8);
        int thug = s.card("Bob", "Ghouled Street Thug", Zone.READY);
        s.c(thug).counters = 1;
        s.hand("Anna", "Horseshoes", "Predator's Transformation");
        int pool = s.pool("Bob");
        s.turn("Anna", Phase.MINION).run("Anna: Ugadja plays Horseshoes [pot]", "Anna: Ghouled Street Thug",
                "Anna: \"as a (D) action\"");
        assertEquals(Zone.ASH_HEAP, s.c(thug).zone, log(s));
        assertEquals(pool - 2, s.pool("Bob"), log(s));
    }

    /**
     * Warsaw Station burned after a diablerie action against its Nosferatu is announced: the action succeeds unblocked but
     * does nothing (ANK 20220218, ANK 20181107).
     */
    @Test
    void warsawStationSavesFromDiablerie() {
        Scenario s = Scenario.table("Anna", "Bob");
        int slag = s.torpor("Anna", "Slag", 1);
        s.card("Anna", "Warsaw Station", Zone.IN_PLAY);
        int b = s.ready("Bob", "Brandon Grime", 3);
        s.turn("Bob", Phase.MINION).run("Bob: Brandon Grime diablerises Slag", "Anna: use Warsaw Station \"burn\"", "Anna: Slag");
        assertEquals(Zone.READY, s.c(slag).zone, log(s));
        assertEquals(Zone.READY, s.c(b).zone, log(s));
        assertFalse(log(s).contains("blood hunt"), log(s));
    }

    /**
     * Warsaw Station's unlock comes after the action's referendum (LSJ 20090216), and even with the Station gone by then
     * (ANK 20250120).
     */
    @Test
    void warsawStationUnlocksAfterTheReferendum() {
        Scenario s = Scenario.table("Anna", "Bob");
        int z = s.ready("Anna", "Zelios", 5);
        int slag = s.torpor("Anna", "Slag", 1);
        int ws = s.card("Anna", "Warsaw Station", Zone.IN_PLAY);
        s.hand("Anna", "Kine Resources Contested");
        s.turn("Anna", Phase.MINION);
        for (String step : List.of("Anna: Zelios plays Kine Resources Contested", "Anna: use Warsaw Station \"lock\"",
                "Anna: use Warsaw Station \"burn\"", "Anna: Slag", "Anna: 1 point to Bob", "Anna: 1 point to Bob",
                "Anna: 1 point to Bob", "Anna: 1 point to Anna", "Anna: Zelios: 1 vote for")) {
            s.until(step);
        }
        assertTrue(s.c(z).locked, log(s)); // still locked while votes are cast
        s.run();
        assertTrue(log(s).contains("referendum passes"), log(s));
        assertEquals(Zone.ASH_HEAP, s.c(ws).zone, log(s));
        assertEquals(Zone.READY, s.c(slag).zone, log(s));
        assertFalse(s.c(z).locked, log(s));
    }

    /** An action from torpor whose vampire Warsaw Station brings out before it resolves fizzles (ANK 20220218). */
    @Test
    void regenerationFizzlesOutOfTorpor() {
        Scenario s = Scenario.table("Anna", "Bob");
        int slag = s.torpor("Anna", "Cock Robin", 0);
        s.card("Anna", "Warsaw Station", Zone.IN_PLAY);
        s.hand("Anna", "Regeneration");
        s.turn("Anna", Phase.MINION).run("Anna: Cock Robin plays Regeneration", "Anna: use Warsaw Station \"burn\"", "Anna: Cock Robin");
        assertEquals(Zone.READY, s.c(slag).zone, log(s));
        assertEquals(0, s.c(slag).counters, log(s));
        assertTrue(log(s).contains("fizzles"), log(s));
    }

    /** Waiting Game: an action card cancelled as it is played is no action taken (ANK 20210124). */
    @Test
    void waitingGameNotForACancelledActionCard() {
        Scenario s = Scenario.table("Anna", "Bob");
        int wg = s.card("Bob", "Waiting Game", Zone.IN_PLAY);
        s.c(wg).counters = 10;
        s.ready("Anna", "Reiner Stoschka", 5);
        s.hand("Anna", "Soul Scan");
        s.hand("Bob", "Direct Intervention");
        s.turn("Anna", Phase.MINION).run("Anna: Reiner Stoschka plays Soul Scan [aus]", "Bob: play Direct Intervention");
        assertEquals(10, s.c(wg).counters, log(s));
        s.run("Anna: Reiner Stoschka hunts");
        assertEquals(9, s.c(wg).counters, log(s));
    }

    /** Veles' Hunt is a political action: Voter Captivation follows its referendum (LSJ 20081202-2). */
    @Test
    void velesHuntIsAPoliticalAction() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Ariadne", 6);
        s.ready("Anna", "Johannes Castelein", 5);
        int h = s.ready("Bob", "Andre LeRoux", 3);
        s.hand("Anna", "Veles' Hunt", "Voter Captivation");
        s.turn("Anna", Phase.MINION).run("Anna: Ariadne plays Veles' Hunt", "Anna: Andre LeRoux",
                "Anna: Johannes Castelein: 2 votes for", "Anna: Voter Captivation");
        assertEquals(Zone.ASH_HEAP, s.c(h).zone, log(s));
        assertTrue(log(s).contains("Voter Captivation"), log(s));
    }

    /** Bernard's blood hunt is a political action: Voter Captivation follows it (LSJ 20081202-2). */
    @Test
    void bernardsBloodHuntIsPolitical() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Bernard, the Scourge", 6);
        s.ready("Anna", "Johannes Castelein", 5);
        int h = s.ready("Bob", "Andre LeRoux", 3);
        s.hand("Anna", "Voter Captivation");
        s.turn("Anna", Phase.MINION).run("Anna: Bernard, The Scourge calls a referendum", "Anna: Andre LeRoux",
                "Anna: Johannes Castelein: 2 votes for", "Anna: Voter Captivation");
        assertEquals(Zone.ASH_HEAP, s.c(h).zone, log(s));
        assertTrue(log(s).contains("Voter Captivation"), log(s));
    }

    /**
     * Eyes of the Beast [PRO]: its maneuver is for this action only (ANK 20191108), and comes again when the action,
     * continued after its combat, is blocked again by the same vampire.
     */
    @Test
    void eyesOfTheBeastAgainAfterAContinuation() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Samantha", 6);
        s.ready("Bob", "Joseph Fischer", 6);
        s.hand("Anna", "Cloak the Gathering", "Form of Mist");
        s.hand("Bob", "Eyes of the Beast", "Protection Racket", "On the Qui Vive");
        s.turn("Anna", Phase.MINION).run("Anna: Samantha bleeds Bob", "Bob: Joseph Fischer blocks", "Anna: Cloak the Gathering",
                "Bob: Eyes of the Beast [PRO]", "Anna: Form of Mist [PRO]", "Anna: yes", "Bob: On the Qui Vive",
                "Bob: Joseph Fischer blocks", "Bob: Protection Racket");
        assertTrue(log(s).contains("continues as if unblocked"), log(s));
        // the maneuver of the first block, and again for the block after the continuation (ANK 20191108)
        long grants = s.asked.stream().filter(q -> q.seat() == s.seat("Bob") && q.kind().equals("combat.maneuver"))
                .filter(q -> q.options().stream().anyMatch(o -> o.label().contains("optional maneuver"))).count();
        assertEquals(2, grants, log(s));
    }

    /**
     * Mouthpiece [DOM]: played by another vampire of the acting Methuselah, locked too (LSJ 19980210), never another
     * Methuselah's (LSJ 19990425); the acting minion then plays a [dom] action modifier as a vampire with it, though not
     * the action card already played (LSJ 20100527); two copies by two minions on one action (ANK 20200515).
     */
    @Test
    void mouthpieceGivesBasicDominate() {
        Scenario s = Scenario.table("Anna", "Bob");
        int hiram = s.ready("Anna", "Hiram \"Hide\" DeVries", 3);
        int j = s.ready("Anna", "Johannes Castelein", 5);
        s.c(j).locked = true;
        s.ready("Anna", "Hardestadt", 5);
        s.ready("Bob", "Ugadja", 5);
        s.hand("Anna", "Mouthpiece", "Mouthpiece", "Bonding");
        s.hand("Bob", "Mouthpiece");
        int pool = s.pool("Bob");
        s.turn("Anna", Phase.MINION).run("Anna: Hiram \"Hide\" DeVries bleeds Bob", "Anna: Mouthpiece [DOM] with Johannes",
                "Anna: Mouthpiece [DOM] with Hardestadt", "Anna: Bonding");
        assertTrue(log(s).contains("Bonding"), log(s));
        assertEquals(2, log(s).split("Mouthpiece").length - 1, log(s));
        assertFalse(s.asked("Bob", "action.react").stream()
                .anyMatch(q -> q.options().stream().anyMatch(o -> o.label().contains("Mouthpiece"))), log(s));
        assertTrue(s.pool("Bob") < pool, log(s));
        // LSJ 20100527: no [dom] action card with it; the grant lasts only the action, so Hiram, unlocked, is not offered one
        s.c(hiram).locked = false;
        s.hand("Anna", "Govern the Unaligned");
        s.turn("Anna", Phase.MINION);
        assertFalse(s.labels().stream().anyMatch(l -> l.contains("Hiram") && l.contains("Govern the Unaligned")), s.labels().toString());
    }

    /**
     * Adana de Sforza: a card of two types is the type it is played as, so Force of Personality played as an action
     * modifier costs its blood (PIB 20150924-2); and the blood Charismatic Aura burns is no cost her reduction lowers
     * (ANK 20210226).
     */
    @Test
    void adanaPaysForAnActionModifier() {
        Scenario s = Scenario.table("Anna", "Bob");
        int a = s.ready("Anna", "Adana de Sforza", 6);
        s.hand("Anna", "Force of Personality");
        s.turn("Anna", Phase.MINION).run("Anna: Adana de Sforza bleeds Bob", "Anna: Force of Personality");
        assertEquals(5, s.c(a).counters, log(s));
    }

    /** Adana de Sforza: Charismatic Aura's burn of 1 blood is not reduced (ANK 20210226). */
    @Test
    void adanaBurnsForCharismaticAura() {
        Scenario s = Scenario.table("Anna", "Bob");
        int a = s.ready("Anna", "Adana de Sforza", 6);
        s.ready("Bob", "Brandon Grime", 5);
        s.hand("Anna", "Charismatic Aura");
        s.hand("Bob", "Compress");
        s.turn("Bob", Phase.MINION).run("Bob: Brandon Grime bleeds Anna", "Anna: Adana de Sforza blocks",
                "Bob: Compress", "Anna: Charismatic Aura");
        assertTrue(log(s).contains("Compress is cancelled"), log(s));
        assertTrue(log(s).contains("Adana de Sforza burns 1 blood"), log(s));
    }

    /** Vidal Jarbeaux: a contract that chooses him as it is played makes him chosen; one chosen by its effect does not (LSJ 20070708, LSJ 20071109). */
    @Test
    void vidalChosenForAContract() {
        Scenario s = Scenario.table("Anna", "Bob");
        int vidal = s.ready("Anna", "Vidal Jarbeaux", 7);
        int dirty = s.card("Anna", "Dirty Contract", Zone.HAND);
        s.ready("Bob", "Aaron Bathurst", 4);
        s.turn("Anna", Phase.MASTER).run("Anna: play Dirty Contract", "Anna: Aaron Bathurst", "Anna: Vidal Jarbeaux");
        assertEquals(vidal, s.c(dirty).marked, log(s));
    }

    /** Vidal Jarbeaux: no Orun on him while he is no Laibon (LSJ 20110611). */
    @Test
    void vidalTakesNoOrun() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Vidal Jarbeaux", 7);
        s.ready("Anna", "Kamaria", 3);
        s.hand("Anna", "Orun");
        s.turn("Anna", Phase.MASTER).run("Anna: Orun");
        assertEquals(List.of("Kamaria"), s.pending().options().stream().map(Question.Option::label).toList(), log(s));
    }

    /**
     * Vidal Jarbeaux: Call the Great Beast goes on him with counters equal to his capacity (ANK 20180723), Baali used;
     * a card cancelled as it is played still uses the requirement (ANK 20200710), so a second one is not offered.
     */
    @Test
    void vidalMeetsAClanOnceEvenCancelled() {
        Scenario s = Scenario.table("Anna", "Bob");
        int vidal = s.ready("Anna", "Vidal Jarbeaux", 5);
        s.hand("Anna", "Call the Great Beast", "Call the Great Beast");
        s.hand("Bob", "Direct Intervention");
        s.turn("Anna", Phase.MINION).run("Anna: Vidal Jarbeaux plays Call the Great Beast", "Bob: play Direct Intervention");
        assertTrue(log(s).contains("cancel"), log(s));
        assertTrue(s.c(vidal).attached.stream().noneMatch(i -> s.g.name(i).equals("Call the Great Beast")), log(s));
        assertFalse(s.labels().stream().anyMatch(l -> l.contains("Call the Great Beast")), s.labels().toString());

        Scenario t = Scenario.table("Anna", "Bob");
        int v2 = t.ready("Anna", "Vidal Jarbeaux", 5);
        t.hand("Anna", "Call the Great Beast");
        t.turn("Anna", Phase.MINION).run("Anna: Vidal Jarbeaux plays Call the Great Beast");
        int beast = t.c(v2).attached.stream().filter(i -> t.g.name(i).equals("Call the Great Beast")).findFirst().orElse(-1);
        assertTrue(beast >= 0, log(t));
        assertEquals(8, t.c(beast).kinds.getOrDefault("ritual", 0), log(t));
    }

    /** Vidal Jarbeaux: a burn option whose requirement he could meet as it is played (LSJ 20050225). */
    @Test
    void vidalBurnOption() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Vidal Jarbeaux", 5);
        s.hand("Anna", "Tremere Convocation");
        s.turn("Anna", Phase.UNLOCK).pending();
        assertTrue(s.labels().stream().anyMatch(l -> l.contains("Tremere Convocation")), s.labels().toString());
    }

    /** Target Retainer cancelled as it is played: the strike resolves at the opposing minion (ANK 20200311). */
    @Test
    void targetRetainerCancelled() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Karen Suadela", 3);
        int b = s.ready("Bob", "Brandon Grime", 5);
        int spy = s.on("Bob", "Raven Spy", b);
        s.c(spy).counters = 1;
        s.hand("Anna", "Target Retainer");
        s.hand("Bob", "Thrown Sewer Lid", "Charismatic Aura");
        s.turn("Anna", Phase.MINION).run("Anna: Karen Suadela bleeds Bob", "Bob: Brandon Grime blocks",
                "Anna: play Target Retainer", "Bob: discard");
        assertEquals(1, s.c(spy).counters, log(s));
        assertTrue(log(s).contains("Target Retainer is cancelled") || log(s).contains("cancels Target Retainer"), log(s));
    }

    /** Don Caravelli's press is given only in the press step (PIB 20150121). */
    @Test
    void donCaravelliOnlyInThePressStep() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Don Caravelli", 6);
        s.ready("Anna", "Johannes Castelein", 5);
        s.ready("Bob", "Brandon Grime", 5);
        s.turn("Anna", Phase.MINION).run("Anna: Johannes Castelein bleeds Bob", "Bob: Brandon Grime blocks");
        boolean before = s.asked.stream().filter(q -> !q.kind().contains("press"))
                .anyMatch(q -> q.options().stream().anyMatch(o -> o.label().startsWith("use Don Caravelli")));
        assertFalse(before, log(s));
        assertTrue(offered(s, "use Don Caravelli"), log(s));
    }

    /** Epikasta Rigatos takes back only the action card, not the political action card Charming Lobby played (LSJ 20090430). */
    @Test
    void epikastaNotTheLobbiedCard() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Epikasta Rigatos", 6);
        s.hand("Anna", "Charming Lobby", "Kine Resources Contested");
        s.turn("Anna", Phase.MINION).run("Anna: Epikasta Rigatos plays Charming Lobby [pre]", "Anna: Kine Resources Contested",
                "Anna: 1 point to Bob", "Anna: 1 point to Bob", "Anna: 1 point to Bob", "Anna: 1 point to Anna",
                "Anna: Epikasta Rigatos: 2 votes for", "Anna: use Epikasta");
        int krc = ArikaTurboTest.find(s, "Kine Resources Contested");
        assertEquals(Zone.ASH_HEAP, s.c(krc).zone, log(s));
        assertEquals(Zone.LIBRARY, s.c(ArikaTurboTest.find(s, "Charming Lobby")).zone, log(s));
    }

    /** Talbot's Chainsaw's unlock phase damage is weapon damage: Mictlantecuhtli may be chosen and takes none (LSJ 20090304-1). */
    @Test
    void talbotsChainsawOnMictlantecuhtli() {
        Scenario s = Scenario.table("Anna", "Bob");
        int b = s.ready("Anna", "Brandon Grime", 5);
        s.on("Anna", "Talbot's Chainsaw", b);
        int m = s.ready("Anna", "Mictlantecuhtli", 6);
        s.turn("Anna", Phase.UNLOCK).run("Anna: Mictlantecuhtli");
        assertEquals(6, s.c(m).counters, log(s));
        assertEquals(Zone.READY, s.c(m).zone, log(s));
    }

    /** Bujo can't call a Veles' Hunt once no more can be played this game (LSJ 20050308). */
    @Test
    void bujoNotAnUnplayableVelesHunt() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Ariadne", 6);
        s.ready("Anna", "Johannes Castelein", 3);
        s.ready("Bob", "Andre LeRoux", 3);
        s.ready("Bob", "Brian Thompson", 4);
        s.hand("Anna", "Veles' Hunt");
        s.turn("Anna", Phase.MINION).run("Anna: Ariadne plays Veles' Hunt", "Anna: Andre LeRoux");
        assertTrue(log(s).contains("fails"), log(s));
        int vh = ArikaTurboTest.find(s, "Veles' Hunt");
        assertEquals(Zone.ASH_HEAP, s.c(vh).zone, log(s));
        // the game-long ban holds for any vampire, so a Bujo has nothing to call with it
        s.hand("Bob", "Bujo");
        s.turn("Bob", Phase.MINION).pending();
        assertFalse(s.labels().stream().anyMatch(l -> l.contains("Bujo")), s.labels().toString());
    }

    /** The Becoming moved to the uncontrolled region (Banishment) is a 1-capacity vampire there (LSJ 20090625). */
    @Test
    void theBecomingInTheUncontrolledRegion() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Johannes Castelein", 5);
        s.hand("Anna", "Becoming, The", "Potence");
        s.turn("Anna", Phase.MINION).run("Anna: Johannes Castelein plays Becoming, The", "Anna: yes", "Anna: Potence");
        int b = ArikaTurboTest.find(s, "Becoming, The");
        assertEquals(Zone.READY, s.c(b).zone, log(s));
        s.ready("Bob", "Brandon Grime", 6);
        s.ready("Bob", "Andre LeRoux", 3);
        s.hand("Bob", "Banishment");
        s.turn("Bob", Phase.MINION).run("Bob: Brandon Grime plays Banishment", "Bob: Becoming, The",
                "Bob: Banishment: 1 vote for");
        assertEquals(Zone.UNCONTROLLED, s.c(b).zone, log(s));
        assertEquals(1, s.g.capacity(b), log(s));
    }

    /** Igo the Hungry: a hunt from a card keeps its stealth (Loki's Gift), only the basic hunt's is gone (PIB 20150820-2). */
    @Test
    void igoKeepsACardsHuntStealth() {
        Scenario s = Scenario.table("Anna", "Bob");
        int igo = s.ready("Anna", "Igo the Hungry", 0);
        s.ready("Bob", "Brandon Grime", 3);
        s.hand("Anna", "Loki's Gift");
        s.turn("Anna", Phase.MINION).run("Anna: Igo the Hungry plays Loki's Gift [pro]", "Bob: Brandon Grime blocks");
        assertEquals(1, s.c(igo).counters, log(s)); // the block failed against the card's +1 stealth
    }

    /** Karen Suadela may be chosen for Recalled to the Founder, and does not burn (LSJ 20081124). */
    @Test
    void karenChosenButNotRecalled() {
        Scenario s = Scenario.table("Anna", "Bob");
        int karen = s.ready("Anna", "Karen Suadela", 3);
        s.ready("Anna", "Brandon Grime", 3);
        s.ready("Anna", "Akram", 3);
        s.card("Bob", "Recalled to the Founder", Zone.IN_PLAY);
        s.turn("Anna", Phase.UNLOCK).run("Anna: Brujah", "Anna: Karen Suadela");
        assertEquals(Zone.READY, s.c(karen).zone, log(s));
    }

    /** Karen Suadela: allies still get The Unmasking's +1 intercept to block her (LSJ 20081124). */
    @Test
    void karenBlockedThroughTheUnmasking() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Karen Suadela", 0);
        s.card("Bob", "Ghouled Street Thug", Zone.READY);
        // her hunt has +2 stealth (+1 her own); a Gehenna event's +1 intercept to the ally is still read, twice here
        s.card("Anna", "Unmasking, The", Zone.IN_PLAY);
        s.card("Bob", "Unmasking, The", Zone.IN_PLAY);
        s.turn("Anna", Phase.MINION).run("Anna: Karen Suadela hunts", "Bob: Ghouled Street Thug blocks");
        assertTrue(log(s).contains("combat") || log(s).contains("blocked"), log(s));
    }

    /** Coterie Tactics: the vampire that ceases to block still blocked, so it may play Cats' Guidance (LSJ 20090309). */
    @Test
    void coterieTacticsBothBlocked() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Johannes Castelein", 5);
        int b = s.ready("Bob", "Ariadne", 5);
        s.ready("Bob", "Karen Suadela", 6);
        s.hand("Bob", "Coterie Tactics", "Cats' Guidance");
        s.turn("Anna", Phase.MINION).run("Anna: Johannes Castelein bleeds Bob", "Bob: Coterie Tactics with Ariadne",
                "Bob: Karen Suadela", "Bob: no");
        assertTrue(s.c(b).locked || log(s).contains("Cats' Guidance"), log(s));
        assertTrue(offered(s, "Cats' Guidance"), log(s));
    }

    /** Flames of Insurrection: two anarchs that both go to torpor in combat give both controllers a counter (ANK 20180627-2). */
    @Test
    void flamesOfInsurrectionForBoth() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Brandon Grime", 0);
        s.ready("Bob", "Crow", 0);
        s.card("Anna", "Flames of Insurrection", Zone.IN_PLAY);
        int ua = s.uncontrolled("Anna", "Andre LeRoux", 0);
        int ub = s.uncontrolled("Bob", "Catherine du Bois", 0);
        s.hand("Bob", "Eyes of the Beast");
        s.turn("Anna", Phase.MINION).run("Anna: Brandon Grime hunts", "Bob: Crow blocks", "Bob: Eyes of the Beast", "Anna: yes", "Anna: Andre LeRoux",
                "Bob: yes", "Bob: Catherine du Bois");
        assertEquals(1, s.c(ua).counters, log(s));
        assertEquals(1, s.c(ub).counters, log(s));
    }

    /** Ossian: with no Auspex card played before, an Auspex strike can be used, Charismatic Aura's (ANK 20210614). */
    @Test
    void ossianAllowsAnAuspexStrike() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Amber", 6);
        s.hand("Anna", "Charismatic Aura");
        int ossian = s.card("Bob", "Ossian", Zone.READY);
        s.c(ossian).counters = 4;
        s.turn("Anna", Phase.MINION).run("Anna: Amber bleeds Bob", "Bob: Ossian blocks", "Anna: Charismatic Aura");
        assertTrue(log(s).contains("Charismatic Aura"), log(s));
        assertTrue(log(s).contains("combat ends"), log(s));
    }

    /** Yawp Court sends the acting vampire to torpor; brought out at once by Warsaw Station, there is still no referendum (LSJ 20090325-1). */
    @Test
    void yawpCourtThenWarsawStation() {
        Scenario s = Scenario.table("Anna", "Bob");
        int slag = s.ready("Anna", "Slag", 1);
        s.card("Anna", "Warsaw Station", Zone.IN_PLAY);
        s.hand("Anna", "Kine Resources Contested");
        int gisela = s.ready("Bob", "Gisela Harden, The Winnower", 5);
        s.on("Bob", "Chainsaw", gisela);
        s.card("Bob", "Yawp Court", Zone.IN_PLAY);
        s.turn("Anna", Phase.MINION).run("Anna: Slag plays Kine Resources Contested", "Bob: use Yawp Court",
                "Bob: Gisela Harden, The Winnower", "Bob: Chainsaw", "Anna: use Warsaw Station \"burn\"", "Anna: Slag");
        assertEquals(Zone.READY, s.c(slag).zone, log(s));
        assertTrue(log(s).contains("no referendum"), log(s));
    }

    /** Count Zaroff: his cancel has no limit, so it can be used for a second blood hunt in the same turn (RTR 20180511). */
    @Test
    void countZaroffMoreThanOnceEachTurn() {
        Scenario s = Scenario.table("Anna", "Bob");
        int z = s.ready("Anna", "Count Zaroff", 6);
        s.ready("Anna", "Joseph Fischer", 3);
        s.torpor("Bob", "Crystal Lynn", 2);
        s.torpor("Bob", "Andre LeRoux", 2);
        s.edge("Bob");
        s.turn("Anna", Phase.MINION).until("Anna: Count Zaroff diablerises Crystal Lynn").until("Bob: burn the Edge: 1 vote for")
                .until("Anna: use Count Zaroff");
        s.g.next();
        assertEquals(Zone.UNCONTROLLED, s.c(z).zone, log(s));
        // back in play the same turn (as by Lay Low's way back), he may cancel another blood hunt
        s.g.move(z, Zone.READY, s.seat("Anna"));
        s.c(z).locked = false;
        s.c(z).counters = 6;
        s.edge("Bob");
        s.until("Anna: Joseph Fischer hunts").until("Anna: Count Zaroff diablerises Andre LeRoux").until("Bob: burn the Edge: 1 vote for");
        assertTrue(s.labels().stream().anyMatch(l -> l.startsWith("use Count Zaroff")), s.labels() + "\n" + log(s));
    }

    /** Botched Move cancels a card as it is played, and Dark Influences in play doesn't stop it: it is not a minion card cancel (LSJ 20081120-2). */
    @Test
    void botchedMoveNotStoppedByDarkInfluences() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Brandon Grime", 5);
        s.ready("Bob", "Crow", 5);
        int di = s.card("Bob", "Dark Influences", Zone.IN_PLAY);
        s.hand("Anna", "Compress");
        s.hand("Bob", "Botched Move");
        s.library("Anna", "Compress", "Charisma");
        s.turn("Anna", Phase.MINION).run("Anna: Brandon Grime bleeds Bob", "Bob: Crow blocks", "Anna: Compress", "Bob: Botched Move");
        assertTrue(log(s).contains("Compress is cancelled"), log(s));
        assertEquals(Zone.IN_PLAY, s.c(di).zone, log(s));
    }


    /**
     * Sword of Nuln: aggravated damage from it is not doubled, but a vampire that can heal it (Repair the Undead Flesh)
     * pays twice the blood (LSJ 20031219).
     */
    @Test
    void swordOfNulnDoublesHealingAggravated() {
        Scenario s = Scenario.table("Anna", "Bob");
        int a = s.ready("Anna", "Ariadne", 8);
        int rep = s.on("Anna", "Repair the Undead Flesh", a);
        s.c(rep).kinds.put("superior", 1);
        int t = s.ready("Bob", "Cohn Rose", 6);
        s.on("Bob", "Sword of Nuln", t);
        s.hand("Anna", "Dawn Operation");
        s.turn("Anna", Phase.MINION).run("Anna: Ariadne bleeds Bob", "Anna: Dawn Operation [FOR]", "Bob: Cohn Rose blocks",
                "Bob: Sword of Nuln: strength damage");
        assertTrue(log(s).contains("burns 4 blood to heal 1 aggravated damage"), log(s));
    }


    /** Tainted Spring's +1 damage on a damage-dealing retainer is the same damage: environmental, close range only (TOM 19960225). */
    @Test
    void taintedSpringRetainerDamageInherits() {
        Scenario s = Scenario.table("Anna", "Bob");
        int a = s.ready("Anna", "Ariadne", 8);
        int crow = s.ready("Bob", "Crow", 8);
        s.hand("Anna", "Wolf Companion", "Tainted Spring");
        s.turn("Anna", Phase.MINION).run("Anna: Ariadne employs Wolf Companion [ani]", "Anna: Tainted Spring [ani]");
        assertTrue(s.c(a).attached.stream().anyMatch(x -> s.g.name(x).equals("Wolf Companion")), log(s));
        s.c(a).locked = false;
        s.turn("Bob", Phase.MINION).run("Bob: Crow bleeds Anna", "Anna: Ariadne blocks");
        assertTrue(log(s).contains("Crow takes 2 damage at strike resolution"), log(s));
    }


    /** Target Retainer is played as the strike is chosen, after a strike committed by a maneuver (LSJ 20080409). */
    @Test
    void targetRetainerAfterACommitment() {
        LordsOfTheNightRulingsTest.aimAfterACommitment("Target Retainer");
    }

    /** Target Retainer cancelled by two discarded combat cards: the strike's blood cost is still paid (PIB 20121031). */
    @Test
    void targetRetainerCancelledStrikeCostPaid() {
        LordsOfTheNightRulingsTest.aimCancelled("Target Retainer", "Rego Motum", "Hidden Strength");
    }


    /**
     * Jann Berger against Lucian: his reduction comes off the strike's extra blood only when the card is played as the
     * strike is chosen (LSJ 20090529): Thrown Gate for its maneuver costs him 1 blood, as the strike costs 0.
     */
    @Test
    void jannBergerThrownGateForTheManeuverAgainstLucian() {
        Scenario s = Scenario.table("Anna", "Bob");
        int j = s.ready("Anna", "Jann Berger", 6);
        s.ready("Bob", "Lucian, the Perfect", 6);
        s.hand("Anna", "Thrown Gate");
        s.turn("Anna", Phase.MINION).run("Anna: Jann Berger bleeds Bob", "Bob: Lucian, the Perfect blocks",
                "Anna: play Thrown Gate [pot] for its maneuver", "Anna: strike with Thrown Gate [pot]");
        assertTrue(log(s).contains("Jann Berger strikes: strike with Thrown Gate"), log(s));
        assertEquals(5, s.c(j).counters, "1 blood for the strike, at long range: " + log(s));
    }

    /** As the strike is chosen, Thrown Gate costs Jann nothing against Lucian (LSJ 20090529). */
    @Test
    void jannBergerThrownGateAsTheStrikeAgainstLucian() {
        Scenario s = Scenario.table("Anna", "Bob");
        int j = s.ready("Anna", "Jann Berger", 6);
        s.ready("Bob", "Lucian, the Perfect", 6);
        s.hand("Anna", "Thrown Gate");
        s.turn("Anna", Phase.MINION).run("Anna: Jann Berger bleeds Bob", "Bob: Lucian, the Perfect blocks",
                "Anna: strike with Thrown Gate [pot]");
        assertTrue(log(s).contains("Jann Berger strikes: strike with Thrown Gate"), log(s));
        assertEquals(5, s.c(j).counters, "nothing for the strike, 1 mended: " + log(s));
    }


    /** Unleash Hell's Fury is a vampire with 0 blood as it attempts to block: it may block under "burns 1 blood" (Camarilla Exemplary, LSJ 19970707). */
    @Test
    void unleashHellsFuryBlocksUnderCamarillaExemplary() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Tamoszius", 3);
        s.ready("Anna", "Ayelech", 3);
        s.ready("Bob", "Kathy Glens", 4);
        int fury = s.card("Bob", "Unleash Hell's Fury", Zone.IN_PLAY);
        s.hand("Anna", "Camarilla Exemplary");
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius plays Camarilla Exemplary", "Bob: no block", "Anna: Ayelech",
                "Anna: Camarilla Exemplary: 1 vote for", "Anna: Ayelech bleeds Bob", "Bob: Unleash Hell's Fury blocks");
        assertTrue(log(s).contains("is blocked by Unleash Hell's Fury"), log(s));
        assertEquals(Zone.ASH_HEAP, s.c(fury).zone, log(s));
    }

    /** Unleash Hell's Fury can't attempt a block that costs blood it must burn in full (Tenebrous Form [OBT], ANK 20230226). */
    @Test
    void unleashHellsFuryNoBlockUnderTenebrousForm() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Guido Lucciano", 5);
        s.ready("Bob", "Kathy Glens", 4);
        s.card("Bob", "Unleash Hell's Fury", Zone.IN_PLAY);
        s.hand("Anna", "Tenebrous Form");
        s.turn("Anna", Phase.MINION).until("Anna: Guido Lucciano bleeds Bob").until("Bob: Kathy Glens blocks")
                .until("Anna: Tenebrous Form [OBT]").until("Bob: resigns");
        int from = s.asked.size();
        s.until("Bob: no block");
        assertTrue(log(s).contains("Tenebrous Form"), log(s));
        java.util.List<Question> after = s.asked.subList(from, s.asked.size());
        assertTrue(after.stream().anyMatch(q -> q.seat() == s.seat("Bob") && q.options().stream().anyMatch(o -> o.label().equals("no block"))), log(s));
        assertTrue(after.stream().filter(q -> q.seat() == s.seat("Bob")).flatMap(q -> q.options().stream())
                .noneMatch(o -> o.label().contains("Unleash Hell's Fury blocks")), log(s));
    }


    /**
     * Demdemeh's animal retainer turned ally keeps its life, and loses its own abilities as a retainer (LSJ 20051116-1):
     * Wolf Companion's damage at strike resolution is gone.
     */
    @Test
    void demdemehAllyKeepsLifeLosesAbilities() {
        Scenario s = Scenario.table("Anna", "Bob");
        int d = s.ready("Anna", "Demdemeh", 5);
        int wolf = s.on("Anna", "Wolf Companion", d);
        s.c(wolf).counters = 2;
        s.card("Bob", "Unmasking, The", Zone.IN_PLAY);
        s.ready("Bob", "Crow", 5);
        s.turn("Anna", Phase.UNLOCK).until("Anna: use Demdemeh").until("Anna: Wolf Companion");
        s.g.next();
        assertEquals(Zone.READY, s.c(wolf).zone, log(s));
        assertEquals(2, s.c(wolf).counters, log(s));
        assertTrue(s.g.isAlly(wolf), log(s));
        s.turn("Bob", Phase.MINION).run("Bob: Crow bleeds Anna", "Anna: Wolf Companion blocks");
        assertTrue(log(s).contains("combat: Crow and Wolf Companion"), log(s));
        assertFalse(log(s).contains("Crow takes 1 damage at strike resolution"), log(s));
    }


    /**
     * A round ended before range is determined (Alpha Glint) is at the default close range for the end-of-round cards
     * (Disarm, Pulled Fangs), unless an effect set it (Neutral Guard [obe]'s long range, LSJ 20100709).
     */
    @Test
    void roundEndedBeforeRangeIsAtDefaultRange() {
        assertFalse(alphaGlintRange(false), "close by default");
        assertTrue(alphaGlintRange(true), "long under Neutral Guard [obe]");
    }

    private static boolean alphaGlintRange(boolean neutralGuard) {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Matthias", 5);
        s.ready("Bob", "Basilia", 6);
        s.hand("Anna", "Neutral Guard");
        s.hand("Bob", "Alpha Glint");
        if (neutralGuard) {
            s.turn("Anna", Phase.MINION).run("Anna: Matthias bleeds Bob", "Anna: play Neutral Guard [obe]", "Bob: Basilia blocks",
                    "Bob: Alpha Glint [ANI][FOR]");
        } else {
            s.turn("Anna", Phase.MINION).run("Anna: Matthias bleeds Bob", "Bob: Basilia blocks", "Bob: Alpha Glint [ANI][FOR]");
        }
        assertTrue(log(s).contains("Alpha Glint"), log(s));
        assertFalse(log(s).contains("range: "), log(s));
        return s.g.lastCombat.longRange;
    }


    /** Resilient Mind is used as Form of Corruption is put into play, which then can't steal its vampire (LSJ 20031223). */
    @Test
    void resilientMindAgainstFormOfCorruption() {
        Scenario s = Scenario.table("Anna", "Bob");
        int c = s.ready("Anna", "Crow", 3);
        s.on("Anna", "Resilient Mind", c);
        s.ready("Bob", "Ahmose Chambers", 6);
        s.hand("Bob", "Form of Corruption");
        s.turn("Bob", Phase.MINION).run("Bob: Ahmose Chambers plays Form of Corruption", "Anna: use Resilient Mind");
        int foc = s.g.player(s.seat("Bob")).zone(Zone.IN_PLAY).stream()
                .filter(x -> s.g.name(x).equals("Form of Corruption")).findFirst().orElseThrow(() -> new AssertionError(log(s)));
        assertEquals(2, s.c(c).counters, "1 blood burned: " + log(s));
        s.c(foc).counters = 5;
        s.turn("Bob", Phase.MASTER).until("Bob: use Form of Corruption").until("Bob: Crow");
        s.g.next();
        assertTrue(log(s).contains("Form of Corruption has no effect on Crow"), log(s));
        assertEquals(s.seat("Anna"), s.g.controller(c), log(s));
    }


    /**
     * Warsaw Station brings back a vampire sent to torpor in the action's combat, but the action ends and can't be
     * continued (Ambulance, ANK 20220218, LSJ 20090325-2).
     */
    @Test
    void warsawStationEndsTheActionNoAmbulance() {
        Scenario s = Scenario.table("Anna", "Bob");
        int slag = s.ready("Anna", "Slag", 1);
        s.on("Anna", "Ambulance", slag);
        s.card("Anna", "Warsaw Station", Zone.IN_PLAY);
        int grime = s.ready("Bob", "Brandon Grime", 3);
        s.on("Bob", ".44 Magnum", grime);
        s.turn("Anna", Phase.MINION).until("Anna: Slag bleeds Bob").until("Bob: Brandon Grime blocks")
                .until("Bob: .44 Magnum: 2R damage");
        int from = s.asked.size();
        s.until("Anna: use Warsaw Station \"burn\"").until("Anna: Slag");
        s.run();
        assertEquals(Zone.READY, s.c(slag).zone, log(s));
        assertTrue(s.asked.subList(from, s.asked.size()).stream().flatMap(q -> q.options().stream())
                .noneMatch(o -> o.label().contains("use Ambulance")), log(s));
        assertFalse(log(s).contains("bleeds Bob for"), log(s));
    }


    /**
     * Vidal Jarbeaux meeting a clan requirement is treated as of that clan for the card's effects (RTR 20070707): Enforcer,
     * requiring an Osebo, resolves and goes on him, giving +1 strength.
     */
    @Test
    void vidalEffectsSeeTheClan() {
        Scenario s = Scenario.table("Anna", "Bob");
        int v = s.ready("Anna", "Vidal Jarbeaux", 5);
        s.ready("Bob", "Brandon Grime", 3);
        int e = s.card("Anna", "Enforcer", Zone.HAND);
        s.turn("Anna", Phase.MINION).run("Anna: Vidal Jarbeaux plays Enforcer");
        assertEquals(Zone.ON_CARD, s.c(e).zone, log(s));
        assertEquals(v, s.c(e).host, log(s));
        assertFalse(log(s).contains("fizzles"), log(s));
    }

    /** Vidal Jarbeaux meets a clan requirement for his controller's master cards too (LSJ 20091015): Tremere Convocation. */
    @Test
    void vidalMeetsAMasterCardsClan() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Vidal Jarbeaux", 5);
        s.ready("Bob", "Brandon Grime", 3);
        s.hand("Anna", "Tremere Convocation");
        s.turn("Anna", Phase.MASTER).pending();
        assertTrue(s.labels().stream().anyMatch(l -> l.contains("Tremere Convocation")), s.labels().toString());
        Scenario t = Scenario.table("Anna", "Bob");
        t.ready("Anna", "Kathy Glens", 5);
        t.hand("Anna", "Tremere Convocation");
        t.turn("Anna", Phase.MASTER).pending();
        assertTrue(t.labels().stream().noneMatch(l -> l.contains("play Tremere Convocation")), t.labels().toString());
    }

    /** Vidal Jarbeaux can't meet an ally's clan requirement when Piper brings it in, not played normally (LSJ 20050119). */
    @Test
    void vidalNotThroughPiper() {
        Scenario s = Scenario.table("Anna", "Bob");
        int v = s.ready("Anna", "Vidal Jarbeaux", 7);
        s.c(v).sect = "Anarch";
        s.ready("Bob", "Brandon Grime", 3);
        s.hand("Anna", "Piper", "Guardian Ghoul");
        s.turn("Anna", Phase.MASTER);
        s.run();
        assertFalse(TwilightRebellionRulingsTest.offered(s, "play Piper"), log(s));
        s.hand("Anna", "Mylan Horseed");
        s.turn("Anna", Phase.MASTER);
        s.run();
        assertTrue(TwilightRebellionRulingsTest.offered(s, "play Piper"), log(s));
    }


    /**
     * Vidal Jarbeaux meets a title requirement once for each title (LSJ 20050128, PIB 20150306): Beyond Reproach as a
     * prince, then not a second Beyond Reproach, while Corruption's Purge may still use another title (justicar).
     */
    @Test
    void vidalMeetsATitleOnce() {
        Scenario s = Scenario.table("Anna", "Bob");
        int v = s.ready("Anna", "Vidal Jarbeaux", 5);
        s.ready("Anna", "Kathy Glens", 3);
        s.ready("Bob", "Brandon Grime", 3);
        s.hand("Anna", "Beyond Reproach");
        s.turn("Anna", Phase.MINION).until("Anna: Vidal Jarbeaux plays Beyond Reproach");
        s.g.next();
        assertTrue(log(s).contains("Vidal Jarbeaux plays Beyond Reproach as if prince"), log(s));
        assertTrue(s.g.asIfUsed.containsKey(v + "|title|prince"), s.g.asIfUsed.toString());
        s.hand("Anna", "Beyond Reproach", "Corruption's Purge");
        s.c(v).locked = false;
        s.turn("Anna", Phase.MINION, s.g.turnNumber + 2).pending();
        assertTrue(s.labels().stream().noneMatch(l -> l.contains("Vidal Jarbeaux plays Beyond Reproach")), s.labels().toString());
        assertTrue(s.labels().stream().anyMatch(l -> l.contains("Vidal Jarbeaux plays Corruption's Purge")), s.labels().toString());
    }

    /**
     * Vidal Jarbeaux meets a vampire trait such as Black Hand, once each game (LSJ 20081120-1): Chronicle of the Lost
     * Tribe, then no other card requiring a Black Hand vampire.
     */
    @Test
    void vidalMeetsBlackHandOnce() {
        Scenario s = Scenario.table("Anna", "Bob");
        int v = s.ready("Anna", "Vidal Jarbeaux", 5);
        s.ready("Anna", "Kathy Glens", 3);
        s.ready("Bob", "Brandon Grime", 3);
        int ch = s.card("Anna", "Chronicle of the Lost Tribe", Zone.HAND);
        s.turn("Anna", Phase.MINION).run("Anna: Vidal Jarbeaux plays Chronicle of the Lost Tribe");
        assertEquals(Zone.IN_PLAY, s.c(ch).zone, log(s));
        assertTrue(log(s).contains("as if black hand"), log(s));
        s.hand("Anna", "Circumspect Revelation", "Chronicle of the Lost Tribe");
        s.c(v).locked = false;
        s.turn("Anna", Phase.MINION).pending();
        assertTrue(s.labels().stream().noneMatch(l -> l.contains("Vidal Jarbeaux plays Chronicle")), s.labels().toString());
        Scenario t = Scenario.table("Anna", "Bob");
        t.ready("Anna", "Kathy Glens", 3);
        t.ready("Bob", "Brandon Grime", 3);
        t.hand("Anna", "Chronicle of the Lost Tribe");
        t.turn("Anna", Phase.MINION).pending();
        assertTrue(t.labels().stream().noneMatch(l -> l.contains("plays Chronicle")), t.labels().toString());
    }

}
