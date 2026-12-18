package com.github.enerccio.vtes.engine;

import org.junit.jupiter.api.Test;

import static com.github.enerccio.vtes.engine.DeckRulingsTest.asked;
import static com.github.enerccio.vtes.engine.DeckRulingsTest.log;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Scenarios for the rulings of Lords of the Night's cards. */
class LordsOfTheNightRulingsTest {

    /** A strike sends the opposing vampire to torpor: it is wounded, and Undying Tenacity holds it until combat ends. */
    private static void tenacity(Scenario s, int bob, String... strike) {
        s.hand("Bob", "Undying Tenacity");
        String acting = s.g.name(s.g.player(s.seat("Anna")).zone(Zone.READY).getFirst());
        java.util.List<String> steps = new java.util.ArrayList<>(java.util.List.of(
                "Anna: " + acting + (acting.startsWith("Rabbat") ? " hunts" : " bleeds Bob"), "Bob: " + s.g.name(bob) + " blocks"));
        for (String x : strike) {
            steps.add("Anna: " + x);
        }
        steps.add("Bob: play Undying Tenacity [for]");
        s.turn("Anna", Phase.MINION).run(steps.toArray(String[]::new));
        assertTrue(s.g.log().contains(s.g.name(bob) + " will not go to torpor until combat ends"), log(s));
        assertEquals(Zone.TORPOR, s.c(bob).zone(), log(s));
    }

    /** Entombment [OBT]: the opponent is wounded; with Undying Tenacity it goes to torpor after combat (LSJ 20090622-2). */
    @Test
    void entombmentWoundsTheOpponent() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Andrew Emory", 5);
        s.hand("Anna", "Entombment");
        int bob = s.ready("Bob", "Aaron Bathurst", 4);
        tenacity(s, bob, "strike with Entombment [OBT]", "Aaron Bathurst");
    }

    /** Coma: the opponent is wounded; with Undying Tenacity it goes to torpor after combat (LSJ 20090622-2). */
    @Test
    void comaWoundsTheOpponent() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Apache Jones", 5);
        s.hand("Anna", "Coma");
        int bob = s.ready("Bob", "Aaron Bathurst", 4);
        tenacity(s, bob, "strike with Coma [DEM]");
    }

    /** Rowan Ring: the opponent is wounded; with Undying Tenacity it goes to torpor after combat (LSJ 20090622-2). */
    @Test
    void rowanRingWoundsTheOpponent() {
        Scenario s = Scenario.table("Anna", "Bob");
        int apache = s.ready("Anna", "Apache Jones", 5);
        int ring = s.on("Anna", "Rowan Ring", apache);
        int bob = s.ready("Bob", "Aaron Bathurst", 4);
        tenacity(s, bob, "Rowan Ring", "Aaron Bathurst");
        assertEquals(bob, s.c(ring).host(), log(s));
    }

    /** Rabbat: her strike to send a vampire to torpor wounds it (LSJ 20090622-2). */
    @Test
    void rabbatWoundsTheOpponent() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Rabbat, The Sewer Goddess", 7);
        int bob = s.ready("Bob", "Aaron Bathurst", 4);
        s.on("Bob", "Raven Spy", bob);
        s.on("Bob", "Mr. Winthrop", bob);
        tenacity(s, bob, "send to torpor or burn an ally");
    }

    /** Conceal on a Living Manse is directed at its controller, not at the minion's (LSJ 20090324). */
    @Test
    void concealIsDirectedAtTheManseController() {
        Scenario s = Scenario.table("Anna", "Bob", "Cara", "Dan");
        s.ready("Anna", "Antoine, The Lost", 5);
        s.hand("Anna", "Conceal");
        int colin = s.ready("Cara", "Colin Flynn", 3);
        int manse = s.on("Cara", "Living Manse", colin);
        s.ready("Bob", "Min-seo", 3);
        s.ready("Cara", "Yvette, The Hopeless", 3);
        s.turn("Anna", Phase.MINION).run("Anna: Antoine, The Lost plays Conceal [OBF]", "Anna: Living Manse");
        assertFalse(s.asked("Cara", "action.block").isEmpty(), log(s));
        assertTrue(s.asked("Bob", "action.block").isEmpty(), log(s));
        assertEquals(Zone.ASH_HEAP, s.c(manse).zone(), log(s));
    }

    /** Summon Soul [NEC] is removed from the game as it resolves, so Shroudsight cannot take it back (ANK 20170331). */
    @Test
    void summonSoulOutOfShroudsightsReach() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Rudolfo Giovanni", 3);
        s.hand("Anna", "Summon Soul", "Shroudsight");
        int soul = s.g.player(s.seat("Anna")).zone(Zone.HAND).getFirst();
        s.turn("Anna", Phase.MINION).run("Anna: Rudolfo Giovanni plays Summon Soul [NEC]",
                "Anna: play Shroudsight [NEC] with Rudolfo Giovanni", "Anna: yes");
        assertEquals(Zone.REMOVED, s.c(soul).zone(), log(s));
    }

    /** Set's Curse on Kherebutu: he is shuffled into his library and the Curse still becomes an ally (ANK 20200813). */
    @Test
    void setsCurseOnKherebutu() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Seren Sukardi", 7);
        int curse = s.card("Anna", "Set's Curse", Zone.HAND);
        int kher = s.ready("Bob", "Kherebutu", 3);
        s.turn("Anna", Phase.MINION).run("Anna: Seren Sukardi plays Set's Curse [ser]", "Anna: Kherebutu");
        assertEquals(Zone.LIBRARY, s.c(kher).zone(), log(s));
        assertEquals(Zone.READY, s.c(curse).zone(), log(s));
    }

    /** Violet Tremain: a strike for 2 with a Bundi is a hand strike, so her capacity reduction applies (LSJ 20090902). */
    @Test
    void violetWithBundi() {
        Scenario s = Scenario.table("Anna", "Bob");
        int violet = s.ready("Anna", "Violet Tremain", 6);
        s.on("Anna", "Bundi", violet);
        int colin = s.ready("Bob", "Colin Flynn", 3);
        s.turn("Anna", Phase.MINION).run("Anna: Violet Tremain bleeds Bob", "Bob: Colin Flynn blocks",
                "Anna: Bundi: hand strike at +1 damage");
        assertEquals(2, s.g.capacity(colin), log(s));
    }

    /** Bundi: preventing damage with it does not make its bearer strike with it (LSJ 19971215). */
    @Test
    void bundiPreventsWithoutStriking() {
        Scenario s = Scenario.table("Anna", "Bob");
        int violet = s.ready("Anna", "Violet Tremain", 6);
        s.on("Anna", "Bundi", violet);
        int colin = s.ready("Bob", "Colin Flynn", 3);
        s.on("Bob", "Bundi", colin);
        s.turn("Anna", Phase.MINION).run("Anna: Violet Tremain bleeds Bob", "Bob: Colin Flynn blocks",
                "Anna: Bundi: hand strike at +1 damage", "Bob: hand strike", "Bob: use Bundi \"prevent\"");
        assertTrue(s.g.log().contains("Colin Flynn strikes: hand strike"), log(s));
        assertEquals(2, s.c(colin).counters(), "1 damage after the prevention, mended: " + log(s));
    }

    /** Bundi's strike is a hand strike: it may be chosen under Immortal Grapple (LSJ 20071020). */
    @Test
    void bundiUnderImmortalGrapple() {
        Scenario s = Scenario.table("Anna", "Bob");
        int domenic = s.ready("Anna", "Domenic Giovanni", 4);
        s.on("Anna", "Bundi", domenic);
        s.hand("Anna", "Immortal Grapple");
        s.ready("Bob", "Colin Flynn", 3);
        s.turn("Anna", Phase.MINION).run("Anna: Domenic Giovanni bleeds Bob", "Bob: Colin Flynn blocks",
                "Anna: play Immortal Grapple [pot]", "Anna: Bundi: hand strike at +1 damage");
        assertTrue(s.g.log().contains("Domenic Giovanni strikes: Bundi: hand strike at +1 damage"), log(s));
    }

    /** Loss [qui] on an equipment is directed at the Methuselah who controls it, here the predator (LSJ 20090324). */
    @Test
    void lossIsDirectedAtTheEquipmentController() {
        Scenario s = Scenario.table("Anna", "Bob", "Cara", "Dan");
        s.ready("Anna", "Bertrand d'Anjou", 4);
        s.hand("Anna", "Loss");
        int dan = s.ready("Dan", "Colin Flynn", 3);
        int vest = s.on("Dan", "Kevlar Vest", dan);
        s.ready("Bob", "Min-seo", 3);
        s.turn("Anna", Phase.MINION).run("Anna: Bertrand d'Anjou plays Loss [qui]", "Anna: Kevlar Vest");
        assertFalse(s.asked("Dan", "action.block").isEmpty(), log(s));
        assertTrue(s.asked("Bob", "action.block").isEmpty(), log(s));
        assertEquals(Zone.ASH_HEAP, s.c(vest).zone(), log(s));
    }

    /** Can't Take it with You: each Methuselah burns 1 pool for each equipment, location and retainer (LSJ 20071005-2). */
    @Test
    void cantTakeItWithYouCountsEachCard() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Colin Flynn", 3);
        s.hand("Anna", "Can't Take it with You");
        int min = s.ready("Bob", "Min-seo", 3);
        s.on("Bob", "Kevlar Vest", min);
        s.on("Bob", "Raven Spy", min);
        s.card("Bob", "Carver's Meat Packing and Storage", Zone.IN_PLAY);
        s.turn("Anna", Phase.MINION).run("Anna: Colin Flynn plays Can't Take it with You", "Bob: no block",
                "Anna: Can't Take it with You: 1 vote for");
        assertEquals(31, s.pool("Anna"), log(s));
        assertEquals(28, s.pool("Bob"), log(s));
    }

    /** The Eternals of Sirius: playable at 4 pool, its cost paid as the 5 pool come (LSJ 20020620, LSJ 20080612). */
    @Test
    void eternalsOfSiriusAtFourPool() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Seren Sukardi", 7);
        s.hand("Anna", "Eternals of Sirius, The");
        s.pool("Anna", 4);
        s.turn("Anna", Phase.MASTER).run("Anna: play Eternals of Sirius, The", "Anna: if");
        assertEquals(5, s.pool("Anna"), log(s));
        assertFalse(s.ousted("Anna"));
    }

    /** The Eternals of Sirius: not playable at 3 pool, its cost can't be paid (ANK 20210714-2). */
    @Test
    void eternalsOfSiriusNotAtThreePool() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Seren Sukardi", 7);
        s.hand("Anna", "Eternals of Sirius, The");
        s.pool("Anna", 3);
        s.turn("Anna", Phase.MASTER);
        assertFalse(s.labels().stream().anyMatch(l -> l.contains("Eternals")), s.labels().toString());
    }

    /** Hard Case: the block is successful, so the blocker locks, with no combat (ANK 20190708). */
    @Test
    void hardCaseLocksTheBlocker() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Colin Flynn", 3);
        int aaron = s.ready("Bob", "Aaron Bathurst", 4);
        s.hand("Bob", "Hard Case");
        s.turn("Anna", Phase.MINION).run("Anna: Colin Flynn bleeds Bob", "Bob: Aaron Bathurst blocks",
                "Bob: play Hard Case [for]");
        assertTrue(s.c(aaron).locked(), log(s));
        assertFalse(s.g.log().stream().anyMatch(l -> l.startsWith("combat:")), log(s));
    }

    /** Nightstick: its prevention strike can be used at long range (ANK 20260522). */
    @Test
    void nightstickPreventsAtLongRange() {
        Scenario s = Scenario.table("Anna", "Bob");
        int colin = s.ready("Anna", "Colin Flynn", 3);
        s.on("Anna", ".44 Magnum", colin);
        int min = s.ready("Bob", "Min-seo", 3);
        s.on("Bob", "Nightstick", min);
        s.turn("Anna", Phase.MINION).run("Anna: Colin Flynn bleeds Bob", "Bob: Min-seo blocks", "Anna: use .44 Magnum \"optional maneuver\"",
                "Anna: .44 Magnum: 2R damage", "Bob: Nightstick: prevent 3");
        assertTrue(s.g.log().contains("Min-seo strikes: Nightstick: prevent 3"), log(s));
    }

    /** Brute Force's melee weapon strike with a Bundi is a hand strike: usable under Immortal Grapple (LSJ 20090114). */
    @Test
    void bruteForceWithBundiUnderGrapple() {
        Scenario s = Scenario.table("Anna", "Bob");
        int domenic = s.ready("Anna", "Domenic Giovanni", 4);
        s.on("Anna", "Bundi", domenic);
        s.hand("Anna", "Immortal Grapple", "Brute Force");
        s.ready("Bob", "Colin Flynn", 3);
        s.turn("Anna", Phase.MINION).run("Anna: Domenic Giovanni bleeds Bob", "Bob: Colin Flynn blocks",
                "Anna: play Immortal Grapple [pot]", "Anna: strike with Brute Force [pot]");
        assertTrue(s.g.log().contains("Domenic Giovanni strikes: strike with Brute Force [pot]"), log(s));
    }

    /** Claws of the Dead makes a Bundi strike aggravated: effects on hand strikes apply to it (LSJ 20071020). */
    @Test
    void clawsOfTheDeadWithBundi() {
        Scenario s = Scenario.table("Anna", "Bob");
        int kay = s.ready("Anna", "Kay Polerno", 4);
        s.on("Anna", "Bundi", kay);
        s.hand("Anna", "Claws of the Dead");
        int colin = s.ready("Bob", "Colin Flynn", 3);
        s.turn("Anna", Phase.MINION).run("Anna: Kay Polerno bleeds Bob", "Bob: Colin Flynn blocks",
                "Anna: Bundi: hand strike at +1 damage", "Anna: play Claws of the Dead [pro]");
        assertEquals(Zone.TORPOR, s.c(colin).zone(), "2 aggravated damage: " + log(s));
    }

    /** Khazar's Diary: a wraith it puts into play may act that turn (LSJ 20080426). */
    @Test
    void khazarsWraithActsAtOnce() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Rudolfo Giovanni", 3);
        int diary = s.card("Anna", "Khazar's Diary (Endless Night)", Zone.IN_PLAY);
        s.g.card(diary).counters = 7;
        s.card("Anna", "Min-seo", Zone.ASH_HEAP);
        s.turn("Anna", Phase.MINION).run("Anna: Rudolfo Giovanni others Khazar's Diary (Endless Night)", "Anna: Min-seo");
        assertTrue(s.labels().stream().anyMatch(l -> l.startsWith("Min-seo bleeds Bob")), s.labels() + log(s));
    }

    /** Quick Jab inflicts only 1 damage, so preventing 1 prevents all of it (LSJ 20071117). */
    @Test
    void quickJabNeedsOnlyOnePrevented() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Angus the Unruled", 10);
        s.hand("Anna", "Quick Jab");
        int colin = s.ready("Bob", "Colin Flynn", 3);
        s.on("Bob", "Kevlar Vest", colin);
        s.turn("Anna", Phase.MINION).run("Anna: Angus the Unruled bleeds Bob", "Bob: Colin Flynn blocks",
                "Anna: strike with Quick Jab", "Bob: use Kevlar Vest");
        assertEquals(3, s.c(colin).counters(), log(s));
    }

    /** Reckless Agitation: not playable with only one other Methuselah left (LSJ 20100129). */
    @Test
    void recklessAgitationNeedsTwoOpponents() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Isabel Giovanni", 5);
        s.hand("Anna", "Reckless Agitation");
        s.turn("Anna", Phase.MINION);
        assertFalse(s.labels().stream().anyMatch(l -> l.contains("Reckless Agitation")), s.labels().toString());
    }

    /** Reckless Agitation: the 6 points never all go to one Methuselah, none to you (LSJ 20000622). */
    @Test
    void recklessAgitationSpreadsItsPoints() {
        Scenario s = Scenario.table("Anna", "Bob", "Cara");
        s.ready("Anna", "Isabel Giovanni", 5);
        s.hand("Anna", "Reckless Agitation");
        s.turn("Anna", Phase.MINION).run("Anna: Isabel Giovanni plays Reckless Agitation", "Anna: 1 point to Bob",
                "Anna: 1 point to Bob", "Anna: 1 point to Bob", "Anna: 1 point to Bob", "Anna: 1 point to Bob");
        assertEquals(java.util.List.of("1 point to Cara"), s.labels(), log(s));
    }

    /** Resume the Coil [nec]: no blood is paid to leave torpor, it isn't the basic action (ANK 20181017). */
    @Test
    void resumeTheCoilCostsNoBlood() {
        Scenario s = Scenario.table("Anna", "Bob");
        int isabel = s.torpor("Anna", "Isabel Giovanni", 3);
        s.hand("Anna", "Resume the Coil");
        s.turn("Anna", Phase.MINION).run("Anna: Isabel Giovanni plays Resume the Coil [nec]");
        assertEquals(Zone.READY, s.c(isabel).zone(), log(s));
        assertEquals(3, s.c(isabel).counters(), log(s));
    }

    /** Revelation of Ecstasy may target a locked minion (ANK 20170303). */
    @Test
    void revelationOfEcstasyOnALockedMinion() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Seren Sukardi", 7);
        s.hand("Anna", "Revelation of Ecstasy");
        int colin = s.ready("Bob", "Colin Flynn", 3);
        s.g.card(colin).locked = true;
        s.turn("Anna", Phase.MINION).run("Anna: Seren Sukardi plays Revelation of Ecstasy [SER]", "Anna: Colin Flynn");
        assertTrue(s.g.log().contains("Colin Flynn gets 1 corruption counter of Anna"), log(s));
    }

    /** Talith's "burn weapon" strike can't be chosen with no weapon to burn (RTR 19980928). */
    @Test
    void talithNeedsAWeapon() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Colin Flynn", 3);
        int brian = s.ready("Bob", "Brian Thompson", 4);
        s.on("Bob", "Talith", brian);
        s.turn("Anna", Phase.MINION).run("Anna: Colin Flynn bleeds Bob", "Bob: Brian Thompson blocks");
        java.util.List<String> strikes = s.asked("Bob", "combat.strike").getFirst().options().stream()
                .map(Question.Option::label).toList();
        assertTrue(strikes.contains("Talith: strength+1 damage"), strikes.toString());
        assertFalse(strikes.stream().anyMatch(l -> l.contains("burn weapon")), strikes.toString());
    }

    /** Therbold Realty: an equipment that is a location (Palatial Estate) costs 1 less blood (LSJ 20080107). */
    @Test
    void therboldOnPalatialEstate() {
        Scenario s = Scenario.table("Anna", "Bob");
        int colin = s.ready("Anna", "Colin Flynn", 3);
        s.card("Anna", "Therbold Realty", Zone.IN_PLAY);
        s.hand("Anna", "Palatial Estate");
        s.turn("Anna", Phase.MINION).run("Anna: Colin Flynn equips with Palatial Estate");
        assertEquals(2, s.c(colin).counters(), "2 blood less 1: " + log(s));
    }

    /** Trochomancy: its player chooses the cards, removed from the game at once (LSJ 20090710, PIB 20120525). */
    @Test
    void trochomancyRemovesAtOnce() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Isabel Giovanni", 5);
        s.hand("Anna", "Trochomancy");
        for (int i = 0; i < 14; i++) {
            s.card("Bob", "Kevlar Vest", Zone.ASH_HEAP);
        }
        s.turn("Anna", Phase.MINION).run("Anna: Isabel Giovanni bleeds Bob", "Anna: play Trochomancy [nec] with Isabel Giovanni");
        for (int i = 0; i < 13; i++) {
            s.answer("Anna: Kevlar Vest");
        }
        s.g.next();
        assertEquals(1, s.g.player(s.seat("Bob")).zone(Zone.ASH_HEAP).size(), log(s));
    }

    /** Zapaderin is played only by a vampire of the acting minion's controller (LSJ 19990425). */
    @Test
    void zapaderinOnlyForTheActingSide() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Colin Flynn", 3);
        s.ready("Bob", "Brian Thompson", 4);
        s.hand("Bob", "Zapaderin");
        s.turn("Anna", Phase.MINION).run("Anna: Colin Flynn bleeds Bob");
        assertTrue(s.asked("Bob", null).stream().flatMap(q -> q.options().stream())
                .noneMatch(o -> o.label().contains("Zapaderin")), log(s));
    }

    /** Zapaderin: two copies by two Ravnos on the same action (ANK 20200515). */
    @Test
    void zapaderinTwoCopies() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Colin Flynn", 3);
        s.ready("Anna", "Brian Thompson", 4);
        s.ready("Anna", "Ashlesha", 3);
        s.hand("Anna", "Zapaderin", "Zapaderin");
        s.turn("Anna", Phase.MINION).run("Anna: Colin Flynn bleeds Bob", "Anna: play Zapaderin with Brian Thompson",
                "Anna: play Zapaderin with Ashlesha");
        assertEquals(2, s.g.player(s.seat("Anna")).zone(Zone.ASH_HEAP).stream()
                .filter(c -> s.g.name(c).equals("Zapaderin")).count(), log(s));
    }

    /** Slam's extra damage inherits the hand strike's properties: aggravated under Claws of the Dead (TOM 19960225). */
    @Test
    void slamInheritsAggravation() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Bill Butler", 3);
        s.hand("Anna", "Slam", "Claws of the Dead");
        int colin = s.ready("Bob", "Colin Flynn", 3);
        s.turn("Anna", Phase.MINION).run("Anna: Bill Butler bleeds Bob", "Bob: Colin Flynn blocks",
                "Anna: strike with Slam [pot]", "Anna: play Claws of the Dead [pro]");
        assertEquals(Zone.TORPOR, s.c(colin).zone(), "3 aggravated damage: " + log(s));
    }

    /** Divine Image [SER]'s bleed doesn't count against the limit: a limited bleed modifier can follow (LSJ 20100218). */
    @Test
    void divineImageWithALimitedModifier() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Seren Sukardi", 7);
        s.hand("Anna", "Divine Image", "Revelation of Desire");
        s.turn("Anna", Phase.MINION).run("Anna: Seren Sukardi bleeds Bob", "Anna: play Divine Image [SER] with Seren Sukardi",
                "Anna: play Revelation of Desire [ser] with Seren Sukardi");
        assertEquals(27, s.pool("Bob"), log(s));
    }

    /** The Eternal Mask: Seren brings back Colin Flynn, marked by the Mask. */
    private static int[] eternalMask(Scenario s) {
        int seren = s.ready("Anna", "Seren Sukardi", 7);
        s.hand("Anna", "Eternal Mask, The");
        int colin = s.card("Bob", "Colin Flynn", Zone.ASH_HEAP);
        s.turn("Anna", Phase.MINION).run("Anna: Seren Sukardi plays Eternal Mask, The [SER]", "Anna: Colin Flynn");
        int mask = s.g.card(seren).attached().getFirst();
        assertEquals(Zone.READY, s.c(colin).zone(), log(s));
        return new int[]{seren, colin, mask};
    }

    private static boolean maskOffered(Scenario s) {
        s.turn("Anna", Phase.UNLOCK);
        return s.labels().stream().anyMatch(l -> l.contains("Eternal Mask"));
    }

    /** The Eternal Mask: not usable once the vampire it brought back is no longer in play (LSJ 20070928-1). */
    @Test
    void eternalMaskNeedsItsVampire() {
        Scenario s = Scenario.table("Anna", "Bob");
        int[] m = eternalMask(s);
        assertTrue(maskOffered(s), s.labels().toString());
        s.g.burn(m[1]);
        assertFalse(maskOffered(s), s.labels().toString());
    }

    /** The Eternal Mask: a vampire burned and returned to play is a new one, so the Mask can't burn it (LSJ 20040726). */
    @Test
    void eternalMaskForgetsAReturnedVampire() {
        Scenario s = Scenario.table("Anna", "Bob");
        int[] m = eternalMask(s);
        s.g.burn(m[1]);
        s.g.move(m[1], Zone.READY, s.seat("Anna"));
        assertFalse(maskOffered(s), s.labels().toString());
    }

    /** The Eternal Mask burned with its bearer leaves the vampire it brought back alone (LSJ 20071206). */
    @Test
    void eternalMaskBurnedWithItsBearer() {
        Scenario s = Scenario.table("Anna", "Bob");
        int[] m = eternalMask(s);
        s.g.burn(m[0]);
        assertEquals(Zone.ASH_HEAP, s.c(m[2]).zone(), log(s));
        assertEquals(Zone.READY, s.c(m[1]).zone(), log(s));
    }

    /** Hide the Mind cancels only a combat card played with Auspex: not Anesthetic Touch played with Obeah (PIB 20130704). */
    @Test
    void hideTheMindNotOnObeahAnestheticTouch() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Test Obeah", 3);
        s.hand("Anna", "Anesthetic Touch");
        s.ready("Bob", "Seren Sukardi", 7);
        s.hand("Bob", "Hide the Mind");
        s.turn("Anna", Phase.MINION).run("Anna: Test Obeah bleeds Bob", "Bob: Seren Sukardi blocks",
                "Anna: strike with Anesthetic Touch [obe]");
        assertTrue(s.asked("Bob", null).stream().flatMap(q -> q.options().stream())
                .noneMatch(o -> o.label().contains("Hide the Mind")), log(s));
    }

    /** Hide the Mind cancels Anesthetic Touch played with Auspex. */
    @Test
    void hideTheMindOnAuspexAnestheticTouch() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Test Obeah", 3);
        s.hand("Anna", "Anesthetic Touch");
        s.ready("Bob", "Seren Sukardi", 7);
        s.hand("Bob", "Hide the Mind");
        s.turn("Anna", Phase.MINION).run("Anna: Test Obeah bleeds Bob", "Bob: Seren Sukardi blocks",
                "Anna: strike with Anesthetic Touch [aus]", "Bob: play Hide the Mind [obf] with Seren Sukardi");
        assertTrue(s.g.log().stream().anyMatch(l -> l.contains("cancel")), log(s));
    }

    /** Autonomic Mastery [DOM]: a hand strike, simultaneous with the opposing strike, which does its damage (LSJ 20071112). */
    @Test
    void autonomicMasteryLetsTheOpponentStrike() {
        Scenario s = Scenario.table("Anna", "Bob");
        int raph = s.ready("Anna", "Raphaela Giovanni", 6);
        s.hand("Anna", "Autonomic Mastery");
        int colin = s.ready("Bob", "Colin Flynn", 3);
        s.turn("Anna", Phase.MINION).run("Anna: Raphaela Giovanni bleeds Bob", "Bob: Colin Flynn blocks",
                "Anna: strike with Autonomic Mastery [DOM]");
        assertEquals(5, s.c(raph).counters(), "Colin's damage, mended: " + log(s));
        assertEquals(3, s.c(colin).counters(), log(s));
        assertTrue(s.g.log().contains("combat ends"), log(s));
    }

    /** Lost in Translation: a block that failed on stealth is a block declined (ANK 20211003). */
    @Test
    void lostInTranslationAfterAFailedBlock() {
        Scenario s = Scenario.table("Anna", "Bob", "Cara");
        int seren = s.ready("Anna", "Seren Sukardi", 7);
        s.on("Anna", "Blithe Acceptance", seren);
        s.ready("Bob", "Angus the Unruled", 10);
        s.hand("Bob", "Lost in Translation");
        s.ready("Cara", "Colin Flynn", 3);
        s.turn("Anna", Phase.MINION).run("Anna: Seren Sukardi bleeds Bob", "Bob: Angus the Unruled blocks",
                "Bob: play Lost in Translation with Angus the Unruled", "Bob: Cara");
        assertEquals(29, s.pool("Cara"), log(s));
        assertEquals(30, s.pool("Bob"), log(s));
    }

    /** Blithe Acceptance [OBF]: a new combat (Psyche!) asks for the blood again (ANK 20230527). */
    @Test
    void blitheAcceptanceAgainInANewCombat() {
        Scenario s = Scenario.table("Anna", "Bob");
        int seren = s.ready("Anna", "Seren Sukardi", 7);
        int blithe = s.on("Anna", "Blithe Acceptance", seren);
        s.g.card(blithe).kinds.put("superior", 1);
        int idrissa = s.ready("Bob", "Idrissa", 4);
        s.on("Bob", "Raven Spy", idrissa);
        s.hand("Bob", "Psyche!");
        s.turn("Anna", Phase.MINION).run("Anna: Seren Sukardi bleeds Bob", "Bob: Idrissa blocks", "Anna: burn_blood",
                "Bob: pass", "Bob: play Psyche! [CEL] with Idrissa", "Anna: burn_blood");
        assertEquals(2, s.g.log().stream().filter(l -> l.startsWith("combat:")).count(), log(s));
        assertEquals(2, s.g.log().stream().filter(l -> l.contains("burns 1 blood (Blithe Acceptance)")).count(), log(s));
    }

    /** Blithe Acceptance is an action: the vampire takes it and gets the card (+1 stealth while it stays). */
    @Test
    void blitheAcceptanceIsAnAction() {
        Scenario s = Scenario.table("Anna", "Bob");
        int seren = s.ready("Anna", "Seren Sukardi", 7);
        int blithe = s.card("Anna", "Blithe Acceptance", Zone.HAND);
        s.turn("Anna", Phase.MINION).run("Anna: Seren Sukardi plays Blithe Acceptance [obf]");
        assertEquals(seren, s.c(blithe).host(), log(s));
    }

    /**
     * Seren Sukardi's strike sends the opposing vampire to torpor by wounding it, so Undying Tenacity holds it ready until
     * combat ends (LSJ 20090622-2): round 1 at long range with no damage on him, then his strike.
     */
    @Test
    void serenSukardiWoundsTheOpponent() {
        Scenario s = Scenario.table("Anna", "Bob");
        int seren = s.ready("Anna", "Seren Sukardi", 7);
        s.on("Anna", ".44 Magnum", seren);
        s.hand("Anna", "Dead-End Alley");
        int bob = s.ready("Bob", "Aaron Bathurst", 4);
        s.hand("Bob", "Undying Tenacity");
        s.turn("Anna", Phase.MINION).run("Anna: Seren Sukardi bleeds Bob", "Bob: Aaron Bathurst blocks",
                "Anna: use .44 Magnum \"optional maneuver\"", "Anna: .44 Magnum", "Anna: play Dead-End Alley", "Anna: torpor",
                "Bob: play Undying Tenacity [for]");
        assertTrue(s.g.log().contains("Aaron Bathurst will not go to torpor until combat ends"), log(s));
        assertEquals(Zone.TORPOR, s.c(bob).zone(), log(s));
    }

    /** Giovanni del Georgio's hunt is undirected: his prey and predator may block it (ANK 20180202). */
    @Test
    void giovanniDelGeorgioHuntsUndirected() {
        Scenario s = Scenario.table("Anna", "Bob", "Cara");
        s.ready("Anna", "Giovanni del Georgio", 6);
        s.card("Bob", "Deflection", Zone.ASH_HEAP);
        s.card("Bob", "Deflection", Zone.ASH_HEAP);
        s.ready("Bob", "Colin Flynn", 3);
        s.ready("Cara", "Aaron Bathurst", 4);
        s.turn("Anna", Phase.MINION).run("Anna: Giovanni del Georgio action: hunt", "Anna: Deflection");
        assertTrue(s.asked("Cara", "action.block").size() > 0, log(s));
    }

    /** Guillaume Giovanni counts no location played into a contest (LSJ 20080107). */
    @Test
    void guillaumeCountsNoContestedLocation() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Guillaume Giovanni", 7);
        s.card("Bob", "Virolax Facility", Zone.IN_PLAY);
        s.hand("Anna", "Virolax Facility");
        int before = s.g.handSize(s.seat("Anna"));
        s.turn("Anna", Phase.MASTER).run("Anna: play Virolax Facility");
        assertTrue(s.g.log().stream().anyMatch(l -> l.contains("contest")), log(s));
        assertEquals(before, s.g.handSize(s.seat("Anna")), log(s));
    }

    /** Guillaume Giovanni: +1 hand size for a location his Methuselah controls. */
    @Test
    void guillaumeCountsALocation() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Guillaume Giovanni", 7);
        s.hand("Anna", "Virolax Facility");
        int before = s.g.handSize(s.seat("Anna"));
        s.turn("Anna", Phase.MASTER).run("Anna: play Virolax Facility");
        assertEquals(before + 1, s.g.handSize(s.seat("Anna")), log(s));
    }

    /** Shemti: 1 environmental damage on the minion after its successful action directed at her Methuselah (RTR 19970630). */
    @Test
    void shemtiDamageIsEnvironmental() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Shemti", 8);
        int colin = s.ready("Bob", "Colin Flynn", 3);
        s.turn("Bob", Phase.MINION).run("Bob: Colin Flynn bleeds Anna");
        assertEquals(2, s.c(colin).counters(), log(s));
    }

    /** Porphyrion's "as he enters play" comes before he enters a contest with another Porphyrion (LSJ 20080526). */
    @Test
    void porphyrionBeforeTheContest() {
        Scenario s = Scenario.table("Anna", "Bob");
        int bobs = s.ready("Bob", "Porphyrion", 5);
        int porph = s.uncontrolled("Anna", "Porphyrion", 10);
        s.card("Anna", "Deflection", Zone.LIBRARY);
        s.turn("Anna", Phase.INFLUENCE).run("Anna: move Porphyrion to the ready region", "Anna: use Porphyrion \"treaty\"");
        java.util.List<String> l = s.g.log();
        int shuffled = -1, contested = -1;
        for (int i = 0; i < l.size(); i++) {
            if (shuffled < 0 && l.get(i).contains("shuffle")) {
                shuffled = i;
            }
            if (contested < 0 && l.get(i).contains("contest")) {
                contested = i;
            }
        }
        assertTrue(shuffled >= 0 && shuffled < contested, "the search, then the contest: " + log(s));
        assertEquals(Zone.CONTESTED, s.c(porph).zone(), log(s));
        assertEquals(Zone.CONTESTED, s.c(bobs).zone(), log(s));
    }

    /** Seterpenre's "as he enters play" comes before he enters a contest with another Seterpenre (LSJ 20080526). */
    @Test
    void seterpenreBeforeTheContest() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Bob", "Seterpenre", 5);
        int seter = s.uncontrolled("Anna", "Seterpenre", 10);
        int agent = s.card("Anna", "Animalism", Zone.HAND);
        s.turn("Anna", Phase.INFLUENCE).run("Anna: move Seterpenre to the ready region", "Anna: use Seterpenre \"disciplines\"",
                "Anna: yes", "Anna: from hand", "Anna: Animalism");
        assertEquals(seter, s.c(agent).host(), log(s));
        assertEquals(Zone.CONTESTED, s.c(seter).zone(), log(s));
    }

    /** Target Head may be played on a strike that does no damage, a combat-ends strike, to no effect (RTR 19960221). */
    @Test
    void targetHeadOnACombatEndsStrike() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Seren Sukardi", 7);
        s.hand("Anna", "Majesty", "Target Head");
        int bob = s.ready("Bob", "Aaron Bathurst", 4);
        s.turn("Anna", Phase.MINION).run("Anna: Seren Sukardi bleeds Bob", "Bob: Aaron Bathurst blocks",
                "Anna: strike with Majesty [pre]", "Anna: play Target Head");
        assertTrue(s.g.log().stream().anyMatch(l -> l.contains("Target Head")), log(s));
        assertEquals(4, s.c(bob).counters(), log(s));
        assertTrue(s.g.log().contains("combat ends"), log(s));
    }

    /** Luna Giovanni can't remove the political action card of the current referendum: it isn't in an ash heap (LSJ 20070927). */
    @Test
    void lunaLeavesTheCurrentPoliticalActionCard() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Luna Giovanni", 7);
        int kine = s.card("Anna", "Kine Resources Contested", Zone.HAND);
        int old = s.card("Bob", "Kine Resources Contested", Zone.ASH_HEAP);
        s.turn("Anna", Phase.MINION).run("Anna: Luna Giovanni plays Kine Resources Contested", "Anna: 1 point to Bob",
                "Anna: 1 point to Bob", "Anna: 1 point to Bob", "Anna: 1 point to Anna", "Anna: use Luna Giovanni \"votes\"",
                "Anna: from ash_heaps: remove_from_game, votes", "Anna: Kine Resources Contested");
        assertEquals(Zone.REMOVED, s.c(old).zone(), log(s));
        assertEquals(Zone.ASH_HEAP, s.c(kine).zone(), log(s));
    }

    /** Lorenzo Detuono can't take the opposing vampire once Amaranth has resolved on it (ANK 20210705). */
    @Test
    void lorenzoNotAfterAmaranth() {
        Scenario s = Scenario.table("Anna", "Bob");
        int lorenzo = s.ready("Anna", "Lorenzo Detuono", 9);
        s.hand("Anna", "Amaranth");
        int colin = s.ready("Bob", "Colin Flynn", 3);
        s.c(colin).counters = 0;
        s.turn("Anna", Phase.MINION).run("Anna: Lorenzo Detuono bleeds Bob", "Bob: Colin Flynn blocks", "Anna: play Amaranth");
        assertEquals(Zone.ASH_HEAP, s.c(colin).zone(), log(s));
        java.util.List<Question> qs = s.asked("Anna", null);
        int at = -1;
        for (int i = 0; i < qs.size(); i++) {
            if (qs.get(i).options().stream().anyMatch(o -> o.label().contains("Amaranth"))) {
                at = i;
            }
        }
        assertTrue(at >= 0, log(s));
        assertTrue(qs.subList(at + 1, qs.size()).stream().flatMap(q -> q.options().stream())
                .noneMatch(o -> o.label().contains("\"take\"")), log(s));
        assertEquals(Zone.READY, s.c(lorenzo).zone(), log(s));
    }

    /** Spell of Life burns five copies in play, whoever controls them (LSJ 20090428). */
    @Test
    void spellOfLifeBurnsAnyCopies() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Colin Flynn", 3);
        int[] spells = new int[5];
        for (int i = 0; i < 5; i++) {
            spells[i] = s.card(i < 3 ? "Anna" : "Bob", "Spell of Life", Zone.IN_PLAY);
        }
        int mummy = s.uncontrolled("Anna", "Aaron Bathurst", 0);
        s.turn("Anna", Phase.MINION).run("Anna: use Spell of Life \"mummies\"", "Anna: Spell of Life", "Anna: Spell of Life",
                "Anna: Spell of Life", "Anna: Spell of Life", "Anna: Spell of Life", "Anna: Aaron Bathurst");
        for (int sp : spells) {
            assertEquals(Zone.ASH_HEAP, s.c(sp).zone(), log(s));
        }
        assertEquals(Zone.READY, s.c(mummy).zone(), log(s));
    }

    /** An aim cancelled: the strike card's blood cost is still paid (PIB 20121031). */
    static void aimCancelled(String aim, String... discards) {
        Scenario s = Scenario.table("Anna", "Bob");
        int seren = s.ready("Anna", "Seren Sukardi", 7);
        s.hand("Anna", "Cobra Fangs", aim);
        s.ready("Bob", "Aaron Bathurst", 4);
        s.hand("Bob", discards);
        s.turn("Anna", Phase.MINION).run("Anna: Seren Sukardi bleeds Bob", "Bob: Aaron Bathurst blocks",
                "Anna: strike with Cobra Fangs [ser]", "Anna: " + aim, "Bob: to cancel " + aim);
        assertTrue(s.g.log().contains(aim + " is cancelled"), log(s));
        assertEquals(5, s.c(seren).counters(), "1 blood for Cobra Fangs, 1 mended: " + log(s));
    }

    @Test
    void targetHandCancelledStrikeCostPaid() {
        aimCancelled("Target Hand", "Rego Motum", "Hidden Strength");
    }

    @Test
    void targetHeadCancelledStrikeCostPaid() {
        aimCancelled("Target Head", "Rego Motum");
    }

    @Test
    void targetLegCancelledStrikeCostPaid() {
        aimCancelled("Target Leg", "Rego Motum", "Hidden Strength");
    }

    /** Spell of Life: five copies in play, and the vampires of the uncontrolled region to make mummies of. */
    private static Scenario spellOfLife(String... vampires) {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Colin Flynn", 3);
        for (int i = 0; i < 5; i++) {
            s.card("Anna", "Spell of Life", Zone.IN_PLAY);
        }
        java.util.List<String> steps = new java.util.ArrayList<>(java.util.List.of("Anna: use Spell of Life \"mummies\""));
        for (int i = 0; i < 5; i++) {
            steps.add("Anna: Spell of Life");
        }
        for (String v : vampires) {
            s.uncontrolled("Anna", v, 0);
            steps.add("Anna: " + v);
        }
        s.turn("Anna", Phase.MINION).run(steps.toArray(String[]::new));
        return s;
    }

    /** Spell of Life: a mummy is unique by name and contests a unique minion of that name in play (LSJ 20070928-2). */
    @Test
    void mummyContestsAUniqueVampire() {
        Scenario t = Scenario.table("Anna", "Bob");
        int bobs = t.ready("Bob", "Aaron Bathurst", 4);
        Scenario s = spellOfLifeWith(t, "Aaron Bathurst");
        assertEquals(Zone.CONTESTED, s.c(bobs).zone(), log(s));
    }

    private static Scenario spellOfLifeWith(Scenario s, String... vampires) {
        s.ready("Anna", "Colin Flynn", 3);
        for (int i = 0; i < 5; i++) {
            s.card("Anna", "Spell of Life", Zone.IN_PLAY);
        }
        java.util.List<String> steps = new java.util.ArrayList<>(java.util.List.of("Anna: use Spell of Life \"mummies\""));
        for (int i = 0; i < 5; i++) {
            steps.add("Anna: Spell of Life");
        }
        for (String v : vampires) {
            s.uncontrolled("Anna", v, 0);
            steps.add("Anna: " + v);
        }
        s.turn("Anna", Phase.MINION).run(steps.toArray(String[]::new));
        return s;
    }

    /** Spell of Life: a mummy of a non-unique vampire contests no copy of it (LSJ 20070928-2). */
    @Test
    void mummyOfANonUniqueVampire() {
        Scenario t = Scenario.table("Anna", "Bob");
        int bobs = t.ready("Bob", "Aabbt Kindred", 2);
        Scenario s = spellOfLifeWith(t, "Aabbt Kindred");
        assertEquals(Zone.READY, s.c(bobs).zone(), log(s));
        assertFalse(s.g.log().stream().anyMatch(l -> l.contains("contested")), log(s));
    }

    /**
     * Spell of Life: two mummies made of the same non-unique vampire contest one another (LSJ 20070928-2); under one
     * Methuselah that is a contest with their own copy, so the second is burned (Rulebook p. 17).
     */
    @Test
    void twoMummiesOfTheSameNonUniqueVampire() {
        Scenario s = spellOfLife("Aabbt Kindred", "Aabbt Kindred");
        assertTrue(s.g.log().contains("Aabbt Kindred would contest Anna's own copy and is burned"), log(s));
        assertEquals(1, s.g.player(s.seat("Anna")).zone(Zone.READY).stream()
                .filter(c -> s.g.name(c).equals("Aabbt Kindred")).count(), log(s));
    }

    /** Spell of Life: a mummy's life is its printed capacity, which Wormwood does not cap (LSJ 20100716). */
    @Test
    void mummyNotCappedByWormwood() {
        Scenario t = Scenario.table("Anna", "Bob");
        int worm = t.card("Bob", "Wormwood", Zone.IN_PLAY);
        t.c(worm).counters = 2;
        Scenario s = spellOfLifeWith(t, "Aaron Bathurst");
        int mummy = s.g.player(s.seat("Anna")).zone(Zone.READY).stream().filter(c -> s.g.name(c).equals("Aaron Bathurst"))
                .findFirst().orElseThrow();
        assertEquals(4, s.c(mummy).counters(), log(s));
    }

    /** Mokolé Blood equipped from hand gets its Serpentis cards (LSJ 20090506). */
    @Test
    void mokoleBloodEquippedGetsCards() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Seren Sukardi", 7);
        int blood = s.card("Anna", "Mokolé Blood", Zone.HAND);
        int fangs = s.card("Anna", "Cobra Fangs", Zone.ASH_HEAP);
        s.turn("Anna", Phase.MINION).run("Anna: Seren Sukardi equips with Mokolé Blood", "Anna: Cobra Fangs");
        assertTrue(s.c(blood).stored.contains(fangs), log(s) + asked(s));
    }

    /** Mokolé Blood merely put on a minion (not equipped) gets no cards (LSJ 20090506). */
    @Test
    void mokoleBloodPutOnGetsNoCards() {
        Scenario s = Scenario.table("Anna", "Bob");
        int seren = s.ready("Anna", "Seren Sukardi", 7);
        s.card("Anna", "Cobra Fangs", Zone.ASH_HEAP);
        int blood = s.on("Anna", "Mokolé Blood", seren);
        assertTrue(s.c(blood).stored.isEmpty());
    }

    /**
     * Shemti's damage after a successful action directed at her Methuselah is ordered by the acting Methuselah with the
     * action's other after-resolution effects (ANK 20180206): Daring the Dawn's damage.
     */
    @Test
    void shemtiOrderedAfterResolution() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Shemti", 8);
        s.ready("Bob", "Aaron Bathurst", 4);
        s.hand("Bob", "Daring the Dawn");
        s.turn("Bob", Phase.MINION).run("Bob: Aaron Bathurst bleeds Anna", "Bob: play Daring the Dawn [for] with Aaron Bathurst");
        assertTrue(s.asked.stream().filter(q -> q.seat() == s.seat("Bob")).anyMatch(q -> q.options().stream()
                .filter(o -> o.label().startsWith("resolve the effect of")).count() == 2), log(s) + asked(s));
    }

    /** Lost in Translation is not played after a Spying Mission in the "would be successful" window (LSJ 19980105). */
    @Test
    void lostInTranslationNotAfterSpyingMission() {
        Scenario s = Scenario.table("Anna", "Bob", "Cara");
        s.ready("Anna", "Seren Sukardi", 7);
        s.hand("Anna", "Spying Mission");
        s.ready("Bob", "Angus the Unruled", 10);
        s.hand("Bob", "Lost in Translation");
        s.ready("Cara", "Colin Flynn", 3);
        s.turn("Anna", Phase.MINION).run("Anna: Seren Sukardi bleeds Bob", "Anna: play Spying Mission [OBF] with Seren Sukardi");
        assertTrue(s.g.log().stream().anyMatch(l -> l.contains("Spying Mission")), log(s) + asked(s));
        int at = -1;
        for (int i = 0; i < s.asked.size(); i++) {
            if (s.asked.get(i).options().stream().anyMatch(o -> o.label().contains("Spying Mission"))) {
                at = i;
            }
        }
        assertTrue(at >= 0, asked(s));
        assertTrue(s.asked.subList(at + 1, s.asked.size()).stream().flatMap(q -> q.options().stream())
                .noneMatch(o -> o.label().contains("Lost in Translation")), asked(s));
        assertEquals(30, s.pool("Bob"), log(s));
    }

    /** Mokolé Blood entering a contest gets its cards first (ANK 20221028). */
    @Test
    void mokoleBloodCardsBeforeTheContest() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Seren Sukardi", 7);
        int blood = s.card("Anna", "Mokolé Blood", Zone.HAND);
        int fangs = s.card("Anna", "Cobra Fangs", Zone.ASH_HEAP);
        int bobs = s.ready("Bob", "Seren Sukardi", 7);
        int other = s.on("Bob", "Mokolé Blood", bobs);
        s.g.store(s.card("Bob", "Cobra Fangs", Zone.ASH_HEAP), other);
        s.turn("Anna", Phase.MINION).run("Anna: Seren Sukardi equips with Mokolé Blood", "Anna: Cobra Fangs");
        assertTrue(s.c(blood).stored.contains(fangs), log(s) + asked(s));
        assertEquals(Zone.CONTESTED, s.c(blood).zone(), log(s));
        assertEquals(Zone.CONTESTED, s.c(other).zone(), log(s));
    }

    /** Street Cred is played at the end of a round that ended early, a minion sent to torpor (RTR 20030519). */
    @Test
    void streetCredAfterARoundEndedEarly() {
        Scenario s = Scenario.table("Anna", "Bob");
        int aaron = s.ready("Anna", "Aaron Bathurst", 4);
        s.on("Anna", ".44 Magnum", aaron);
        s.hand("Anna", "Street Cred");
        int grey = s.uncontrolled("Anna", "Anastasia Grey", 0);
        int colin = s.ready("Bob", "Colin Flynn", 3);
        s.c(colin).counters = 0;
        s.turn("Anna", Phase.MINION).run("Anna: Aaron Bathurst bleeds Bob", "Bob: Colin Flynn blocks", "Anna: .44 Magnum: 2R damage",
                "Anna: play Street Cred [pot]", "Anna: Anastasia Grey");
        assertEquals(Zone.TORPOR, s.c(colin).zone(), log(s));
        assertEquals(1, s.c(grey).counters(), log(s) + asked(s));
    }

    /** Public Trust [PRE]: the uncontrolled vampire is chosen as the action is announced (ANK 20240706). */
    @Test
    void publicTrustChoosesItsVampireAsAnnounced() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Arika", 11);
        s.hand("Anna", "Public Trust");
        int grey = s.uncontrolled("Anna", "Anastasia Grey", 0);
        s.uncontrolled("Anna", "Andrei Puxon", 0);
        s.ready("Bob", "Colin Flynn", 3);
        s.turn("Anna", Phase.MINION).run("Anna: Arika plays Public Trust [PRE]", "Anna: Anastasia Grey");
        int target = -1, block = -1;
        for (int i = 0; i < s.asked.size(); i++) {
            Question q = s.asked.get(i);
            if (target < 0 && q.options().stream().anyMatch(o -> o.label().contains("Anastasia Grey"))) {
                target = i;
            }
            if (block < 0 && q.kind().equals("action.block")) {
                block = i;
            }
        }
        assertTrue(target >= 0 && target < block, asked(s));
        assertEquals(1, s.c(grey).counters(), log(s));
        assertEquals(25, s.pool("Bob"), "+2 from Arika, +2 from Public Trust: " + log(s));
    }

    /** Revelation of Ecstasy [SER] steals a minion with no regard to the requirements of its card (TOM 19960226-1). */
    @Test
    void revelationOfEcstasyIgnoresRequirements() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Seren Sukardi", 7);
        s.hand("Anna", "Revelation of Ecstasy");
        int stray = s.ready("Bob", "Underbridge Stray", 1);
        s.turn("Anna", Phase.MINION).run("Anna: Seren Sukardi plays Revelation of Ecstasy [SER]", "Anna: Underbridge Stray",
                "Anna: yes");
        assertEquals(s.seat("Anna"), s.g.controller(stray), log(s) + asked(s));
    }

    /** Underbridge Stray gives a press the turn it is recruited (ANK 20180517). */
    @Test
    void underbridgeStrayTheTurnItIsRecruited() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Anastasia Grey", 3);
        s.ready("Anna", "Aaron Bathurst", 4);
        s.hand("Anna", "Underbridge Stray");
        s.ready("Bob", "Colin Flynn", 3);
        s.turn("Anna", Phase.MINION).run("Anna: Anastasia Grey recruits Underbridge Stray", "Anna: Aaron Bathurst bleeds Bob",
                "Bob: Colin Flynn blocks", "Anna: use Underbridge Stray \"press\"");
        assertTrue(s.g.log().contains("round 2"), log(s) + asked(s));
    }

    /** An aim is played in the strike step on a strike committed in the maneuver step (Thrown Gate) (LSJ 20080409). */
    static void aimAfterACommitment(String aim) {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Tamoszius", 3);
        s.ready("Bob", "Hector Sosa", 3);
        s.hand("Bob", "Thrown Gate", aim);
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius bleeds Bob", "Bob: Hector Sosa blocks",
                "Bob: play Thrown Gate [pot] for its maneuver", "Bob: strike with Thrown Gate [pot]", "Bob: " + aim);
        assertTrue(s.g.log().stream().anyMatch(l -> l.contains(aim)), log(s) + asked(s));
    }

    @Test
    void targetHandAfterACommitment() {
        aimAfterACommitment("Target Hand");
    }

    @Test
    void targetHeadAfterACommitment() {
        aimAfterACommitment("Target Head");
    }

    @Test
    void targetLegAfterACommitment() {
        aimAfterACommitment("Target Leg");
    }

    /**
     * An aim is not played when the committed strike can no longer be chosen (LSJ 20080409): Thrown Gate's maneuver,
     * then Immortal Grapple's "only hand strikes" leave Hector Sosa no strike.
     */
    @Test
    void noAimWhenTheCommittedStrikeIsGone() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Tamoszius", 3);
        s.hand("Anna", "Flash");
        s.ready("Bob", "Hector Sosa", 3);
        s.hand("Bob", "Thrown Gate", "Immortal Grapple", "Target Hand", "Target Head", "Target Leg", "Target Retainer");
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius bleeds Bob", "Bob: Hector Sosa blocks",
                "Bob: play Thrown Gate [pot] for its maneuver", "Anna: play Flash [cel]", "Anna: maneuver", "Bob: Immortal Grapple [pot]");
        assertTrue(s.g.log().stream().anyMatch(l -> l.contains("Immortal Grapple")), log(s) + asked(s));
        assertTrue(s.asked.stream().filter(q -> q.seat() == s.seat("Bob")).flatMap(q -> q.options().stream())
                .noneMatch(o -> o.label().contains("Target ")), asked(s));
    }

    /** Lesser Boon: effects that depend on the successful block don't see it (RTR 20080808): Freak Drive [FOR] isn't offered. */
    @Test
    void lesserBoonBlockNotSuccessful() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Arika", 11);
        s.hand("Anna", "Freak Drive");
        s.ready("Bob", "Colin Flynn", 3);
        s.hand("Bob", "Lesser Boon");
        s.turn("Anna", Phase.MINION).run("Anna: Arika bleeds Bob", "Bob: Colin Flynn blocks", "Bob: Lesser Boon");
        assertTrue(s.g.log().stream().anyMatch(l -> l.contains("Lesser Boon")), log(s) + asked(s));
        assertEquals(27, s.pool("Bob"), log(s));
        java.util.List<String> labels = s.asked.stream().filter(q -> q.seat() == s.seat("Anna"))
                .flatMap(q -> q.options().stream()).map(Question.Option::label).toList();
        assertTrue(labels.stream().anyMatch(l -> l.contains("Freak Drive [for]")), asked(s));
        assertFalse(labels.stream().anyMatch(l -> l.contains("Freak Drive [FOR]")), asked(s));
    }

    /** Nakhthorheb blocked: a corruption counter put on the blocker afterwards (Venenation) doesn't undo the block (LSJ 20071021). */
    @Test
    void nakhthorhebStillBlockedAfterVenenation() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Nakhthorheb", 8);
        s.hand("Anna", "Venenation");
        int colin = s.ready("Bob", "Colin Flynn", 3);
        s.turn("Anna", Phase.MINION).run("Anna: Nakhthorheb bleeds Bob", "Bob: Colin Flynn blocks",
                "Anna: play Venenation [ser]");
        assertEquals(1, s.c(colin).kinds.getOrDefault("corruption@" + s.seat("Anna"), 0), log(s) + asked(s) + s.c(colin).kinds);
        assertTrue(s.g.log().contains("combat: Nakhthorheb and Colin Flynn"), log(s));
        assertEquals(30, s.pool("Bob"), log(s));
    }

    /** Will-o'-the-Wisp [CHI]: the action card is replaced before the "as announced" window, so the drawn Wisp is offered there (ANK 20181208). */
    @Test
    void willOTheWispAfterTheActionCardIsReplaced() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Dhita Choudhair", 5);
        s.hand("Anna", "Deep Song");
        s.card("Anna", "Will-o'-the-Wisp", Zone.LIBRARY);
        s.ready("Bob", "Colin Flynn", 3);
        s.turn("Anna", Phase.MINION).run("Anna: Dhita Choudhair plays Deep Song [ani]");
        assertTrue(s.asked.stream().filter(q -> q.seat() == s.seat("Anna")).flatMap(q -> q.options().stream())
                .anyMatch(o -> o.label().contains("Will-o'-the-Wisp [CHI]")), log(s) + asked(s));
    }

    /**
     * Will-o'-the-Wisp [CHI]: "as the action is announced" comes before the regular action modifiers (ANK 20190425): it is
     * offered only in the "as announced" window, and [chi] only after it.
     */
    @Test
    void willOTheWispBeforeRegularModifiers() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Dhita Choudhair", 5);
        s.hand("Anna", "Will-o'-the-Wisp");
        s.ready("Bob", "Colin Flynn", 3);
        s.turn("Anna", Phase.MINION).run("Anna: Dhita Choudhair bleeds Bob");
        java.util.List<Question> wisp = s.asked.stream().filter(q -> q.options().stream()
                .anyMatch(o -> o.label().contains("Will-o'-the-Wisp"))).toList();
        assertTrue(wisp.size() >= 2, asked(s));
        assertEquals("action.announced", wisp.getFirst().kind(), asked(s));
        assertTrue(wisp.getFirst().options().stream().noneMatch(o -> o.label().contains("[chi]")), asked(s));
        for (Question q : wisp.subList(1, wisp.size())) {
            assertTrue(q.options().stream().noneMatch(o -> o.label().contains("[CHI]")), asked(s));
            assertTrue(q.options().stream().anyMatch(o -> o.label().contains("[chi]")), asked(s));
        }
    }

    /** Unholy Penance [PRE]: the card goes on the opposing minion after the end of combat (RTR 19970630). */
    @Test
    void unholyPenanceAfterCombat() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Arika", 11);
        int penance = s.card("Anna", "Unholy Penance", Zone.HAND);
        int colin = s.ready("Bob", "Colin Flynn", 3);
        s.turn("Bob", Phase.MINION).run("Bob: Colin Flynn bleeds Anna", "Anna: Arika blocks",
                "Anna: strike with Unholy Penance [PRE]");
        assertEquals(colin, s.c(penance).host, log(s) + asked(s));
    }

    /** Street Cred is played after Psyche! [CEL] at the end of the round (ANK 20191219, LSJ 20021113). */
    @Test
    void streetCredAfterPsyche() {
        Scenario s = Scenario.table("Anna", "Bob");
        int anvil = s.ready("Anna", "Anvil", 6);
        s.on("Anna", ".44 Magnum", anvil);
        s.hand("Anna", "Psyche!", "Street Cred");
        int grey = s.uncontrolled("Anna", "Anastasia Grey", 0);
        s.ready("Bob", "Colin Flynn", 3);
        s.turn("Anna", Phase.MINION).run("Anna: Anvil bleeds Bob", "Bob: Colin Flynn blocks", "Anna: pass",
                "Anna: .44 Magnum: 2R damage", "Anna: play Psyche! [CEL] with", "Anna: play Street Cred [pot]",
                "Anna: Anastasia Grey");
        int psyche = s.g.log().indexOf(s.g.log().stream().filter(l -> l.contains("Psyche!")).findFirst().orElse(""));
        assertTrue(psyche >= 0, log(s) + asked(s));
        assertEquals(1, s.c(grey).counters(), log(s) + asked(s));
    }

    /** A table with Bob's Colin Flynn under a Contract for which Anna's Dr. Lawrence Mayhew is chosen. */
    private static Scenario dossier(boolean locked) {
        Scenario s = Scenario.table("Anna", "Bob");
        int mayhew = s.ready("Anna", "Dr. Lawrence Mayhew", 6);
        s.c(mayhew).locked = locked;
        s.hand("Anna", "Open Dossier", "Sins of the Cauchemar");
        int colin = s.ready("Bob", "Colin Flynn", 3);
        int contract = s.on("Bob", "Contract", colin);
        s.g.card(contract).marked = mayhew;
        return s;
    }

    private static boolean sinsOffered(Scenario s) {
        return s.asked.stream().filter(q -> q.seat() == s.seat("Anna")).flatMap(q -> q.options().stream())
                .anyMatch(o -> o.label().contains("Sins of the Cauchemar"));
    }

    /** Open Dossier: the locked vampire attempts to block, but may not play reaction cards as if unlocked (LSJ 20080605). */
    @Test
    void openDossierGivesNoReactions() {
        Scenario s = dossier(false);
        s.turn("Bob", Phase.MINION).run("Bob: Colin Flynn bleeds Anna");
        assertTrue(sinsOffered(s), "an unlocked vampire plays it: " + asked(s));

        Scenario t = dossier(true);
        t.turn("Bob", Phase.MINION).run("Bob: Colin Flynn bleeds Anna", "Anna: Open Dossier");
        assertTrue(t.g.log().contains("Colin Flynn is blocked by Dr. Lawrence Mayhew"), log(t) + asked(t));
        assertFalse(sinsOffered(t), asked(t));
    }

    /**
     * Open Dossier is one block attempt (LSJ 20030227): after Form of Mist [PRO] continues the action as if unblocked,
     * the vampire doesn't block again unless another is played; its +2 intercept lasts the action.
     */
    @Test
    void openDossierOneAttempt() {
        Scenario s = Scenario.table("Anna", "Bob");
        int mayhew = s.ready("Anna", "Dr. Lawrence Mayhew", 6);
        s.c(mayhew).locked = true;
        s.hand("Anna", "Open Dossier");
        int badger = s.ready("Bob", "Badger", 6);
        int contract = s.on("Bob", "Contract", badger);
        s.g.card(contract).marked = mayhew;
        s.hand("Bob", "Form of Mist");
        s.turn("Bob", Phase.MINION).run("Bob: Badger bleeds Anna", "Anna: Open Dossier", "Bob: Form of Mist [PRO]",
                "Bob: yes");
        assertTrue(log(s).contains("continues as if unblocked"), log(s) + asked(s));
        assertEquals(1, s.g.log().stream().filter(l -> l.contains("Badger is blocked by")).count(), log(s));
        assertEquals(29, s.pool("Anna"), log(s));
    }

    /**
     * Agent of Power put on Bima applies its text: a Discipline chosen, the card burned in the discard phase
     * (LSJ 20071001-1); it gives the Discipline though it was not played (LSJ 20100422).
     */
    @Test
    void agentOfPowerOnBima() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Seren Sukardi", 7);
        s.ready("Anna", "Colin Flynn", 3);
        int agent = s.card("Anna", "Agent of Power", Zone.HAND);
        s.hand("Anna", "Bima");
        s.turn("Anna", Phase.MINION).run("Anna: Seren Sukardi recruits Bima", "Anna: put_on", "Anna: Agent of Power",
                "Anna: Dominate");
        int bima = s.c(agent).host();
        assertTrue(bima >= 0, s.c(agent).zone() + " " + log(s) + asked(s));
        assertEquals("Bima", s.g.name(bima), log(s) + asked(s));
        assertTrue(s.g.has(bima, new com.github.enerccio.vtes.cards.DisciplineLevel(com.github.enerccio.vtes.cards.Discipline.DOMINATE, false)), log(s));
        assertTrue(s.g.log().contains("Agent of Power: DOMINATE is chosen"), log(s));
        s.run("Anna: end the minion phase");
        assertEquals(Zone.ASH_HEAP, s.c(agent).zone(), log(s) + asked(s));
    }

    /**
     * Agent of Power: a vampire that plays Dual Form [PRO] while it has the Agent's Discipline gives it to the copy, which
     * keeps it once the Agent of Power burns (LSJ 20071005-1).
     */
    @Test
    void agentOfPowerDisciplineCopiedByDualForm() {
        Scenario s = Scenario.table("Anna", "Bob");
        int gitane = s.ready("Anna", "Gitane St. Claire", 7);
        int agent = s.card("Anna", "Agent of Power", Zone.HAND);
        s.turn("Anna", Phase.MASTER).run("Anna: play Agent of Power", "Anna: Gitane St. Claire", "Anna: DOMINATE");
        assertEquals(gitane, s.c(agent).host(), log(s));
        com.github.enerccio.vtes.cards.DisciplineLevel dom = new com.github.enerccio.vtes.cards.DisciplineLevel(
                com.github.enerccio.vtes.cards.Discipline.DOMINATE, false);
        assertTrue(s.g.has(gitane, dom));
        int copy = KindredMostWantedRulingsTest.dualForm(s, gitane);
        assertTrue(s.g.has(copy, dom), log(s));
        s.g.burn(agent);
        assertFalse(s.g.has(gitane, dom), log(s));
        assertTrue(s.g.has(copy, dom), log(s));
    }

    /**
     * Shock Troops with an Agent of Power: the card's text does not apply (G00113, LSJ 20071001-1): a non-unique 1-capacity
     * Sabbat vampire with no Discipline, which doesn't burn in the discard phase.
     */
    @Test
    void shockTroopsWithAnAgentOfPower() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Hartmut Stover", 9);
        s.ready("Bob", "Caliban", 6);
        int agent = s.card("Anna", "Agent of Power", Zone.HAND);
        s.hand("Anna", "Shock Troops");
        s.turn("Anna", Phase.MASTER).run("Anna: play Shock Troops (X = 1)", "Anna: Agent of Power");
        assertEquals(Zone.READY, s.c(agent).zone(), log(s) + asked(s));
        assertFalse(s.g.log().stream().anyMatch(l -> l.contains("is chosen")), log(s));
        assertFalse(s.g.unique(agent), log(s));
        for (com.github.enerccio.vtes.cards.Discipline d : com.github.enerccio.vtes.cards.Discipline.values()) {
            assertFalse(s.g.has(agent, new com.github.enerccio.vtes.cards.DisciplineLevel(d, false)), d + " " + log(s));
        }
        s.turn("Anna", Phase.DISCARD, 5).run();
        assertEquals(Zone.READY, s.c(agent).zone(), log(s));
    }

    /**
     * A burned mummy's card is a vampire in the ash heap (LSJ 20071014): Possession may bring it back, and Compel the
     * Spirit can't take it, an ally that represented something other than an ally.
     */
    @Test
    void burnedMummyIsAVampireInTheAshHeap() {
        Scenario t = Scenario.table("Anna", "Bob");
        t.ready("Anna", "Accorri Giovanni", 6);
        t.hand("Anna", "Possession", "Compel the Spirit");
        Scenario s = spellOfLifeWith(t, "Aaron Bathurst");
        int mummy = s.g.player(s.seat("Anna")).zone(Zone.READY).stream().filter(c -> s.g.name(c).equals("Aaron Bathurst"))
                .findFirst().orElseThrow();
        s.g.burn(mummy);
        assertEquals(Zone.ASH_HEAP, s.c(mummy).zone(), log(s));
        s.turn("Anna", Phase.MINION, 5).run();
        java.util.List<String> labels = s.g.next().options().stream().map(Question.Option::label).toList();
        assertTrue(labels.stream().anyMatch(l -> l.contains("plays Possession")), labels.toString());
        assertFalse(labels.stream().anyMatch(l -> l.contains("plays Compel the Spirit")), labels.toString());
    }

    /**
     * Khazar's Diary: a wraith goes back to its owner's ash heap when burned (PIB 20130128-2), a vampire's card there
     * again, not an ally burned from play.
     */
    @Test
    void khazarsWraithBackToItsOwnersAshHeap() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Rudolfo Giovanni", 3);
        s.ready("Anna", "Colin Flynn", 3);
        int diary = s.card("Anna", "Khazar's Diary (Endless Night)", Zone.IN_PLAY);
        s.g.card(diary).counters = 7;
        int aaron = s.card("Bob", "Aaron Bathurst", Zone.ASH_HEAP);
        s.turn("Anna", Phase.MINION).run("Anna: Rudolfo Giovanni others Khazar's Diary (Endless Night)", "Anna: Aaron Bathurst");
        assertEquals(Zone.READY, s.c(aaron).zone(), log(s) + asked(s));
        assertEquals(s.seat("Anna"), s.g.controller(aaron), log(s));
        s.g.burn(aaron);
        assertEquals(Zone.ASH_HEAP, s.c(aaron).zone(), log(s));
        assertTrue(s.g.player(s.seat("Bob")).zone(Zone.ASH_HEAP).contains(aaron), log(s));
    }

    /** Set's Curse in play is an ally with a cost of zero (LSJ 20080804): one corruption counter lets Revelation of Ecstasy steal it. */
    @Test
    void setsCurseCostsZero() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Nakhthorheb", 8);
        s.hand("Anna", "Revelation of Ecstasy");
        int stray = s.ready("Anna", "Underbridge Stray", 1);
        s.ready("Bob", "Seren Sukardi", 7);
        int curse = s.card("Bob", "Set's Curse", Zone.HAND);
        s.turn("Bob", Phase.MINION).run("Bob: Seren Sukardi plays Set's Curse [ser]", "Bob: Underbridge Stray");
        assertEquals(Zone.READY, s.c(curse).zone(), log(s) + asked(s));
        assertEquals(Zone.ASH_HEAP, s.c(stray).zone(), log(s));
        s.turn("Anna", Phase.MINION, 5).run("Anna: Nakhthorheb plays Revelation of Ecstasy [SER]", "Anna: Set's Curse",
                "Anna: yes");
        assertEquals(s.seat("Anna"), s.g.controller(curse), log(s) + asked(s));
    }

    /**
     * Condemn the Sins of the Father names its clan as the action is announced and is directed at every Methuselah
     * controlling one of the younger vampires of that clan (RTR 20081119): only they may block.
     */
    @Test
    void condemnTheSinsDirectedAtTheirControllers() {
        Scenario s = Scenario.table("Anna", "Bob", "Cara");
        s.ready("Anna", "Ubende", 7);
        s.hand("Anna", "Condemn the Sins of the Father");
        int brock = s.ready("Bob", "Brock Sterling", 3);
        s.ready("Cara", "Colin Flynn", 3);
        s.turn("Anna", Phase.MINION).run("Anna: Ubende plays Condemn the Sins of the Father [qui]", "Anna: Ventrue");
        java.util.List<Question> blocks = s.asked.stream().filter(q -> q.kind().equals("action.block")).toList();
        assertTrue(blocks.stream().anyMatch(q -> q.seat() == s.seat("Bob")), log(s) + asked(s));
        assertTrue(blocks.stream().noneMatch(q -> q.seat() == s.seat("Cara")), asked(s));
        assertTrue(s.c(brock).locked, log(s));
    }

    /**
     * False Resonance [CHI] played for stealth can't then cancel the [aus] reaction that gave the blocker its intercept
     * (ANK 20180201): that card is past its "as played" window.
     */
    @Test
    void falseResonanceNotAfterTheIntercept() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Dhita Choudhair", 5);
        s.hand("Anna", "False Resonance", "Fata Morgana");
        s.ready("Bob", "Dr. Lawrence Mayhew", 6);
        s.hand("Bob", "Sins of the Cauchemar");
        s.turn("Anna", Phase.MINION).run("Anna: Dhita Choudhair bleeds Bob", "Bob: Dr. Lawrence Mayhew blocks",
                "Anna: play Fata Morgana [chi]", "Bob: play Sins of the Cauchemar [aus]", "Anna: pass",
                "Anna: play False Resonance [CHI]");
        assertTrue(s.g.log().stream().anyMatch(l -> l.contains("False Resonance")), log(s) + asked(s));
        int at = -1;
        for (int i = 0; i < s.asked.size(); i++) {
            if (s.asked.get(i).options().stream().anyMatch(o -> o.label().contains("False Resonance [CHI]"))) {
                at = i;
            }
        }
        assertTrue(s.asked.subList(at + 1, s.asked.size()).stream().flatMap(q -> q.options().stream())
                .noneMatch(o -> o.label().contains("False Resonance")), asked(s));
        assertFalse(s.g.log().stream().anyMatch(l -> l.contains("Sins of the Cauchemar is cancelled")), log(s));
    }

    /**
     * Powerbase: Savannah reads who is the acting vampire in the combat (ANK 20230814): after Deep Song [ANI] the target
     * is, so its controller may end the combat, and the Methuselah who played Deep Song may not.
     */
    @Test
    void savannahAfterDeepSong() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Stanislava", 11);
        s.hand("Anna", "Deep Song");
        s.card("Anna", "Powerbase: Savannah", Zone.IN_PLAY);
        s.card("Anna", "Powerbase: Madrid", Zone.IN_PLAY);
        s.ready("Bob", "Kamile Paukstys", 5);
        s.card("Bob", "Powerbase: Savannah", Zone.IN_PLAY);
        int montreal = s.card("Bob", "Powerbase: Montreal", Zone.IN_PLAY);
        s.turn("Anna", Phase.MINION).run("Anna: Stanislava plays Deep Song [ANI]", "Anna: Bob", "Anna: Kamile Paukstys",
                "Bob: Powerbase: Savannah", "Bob: Powerbase: Montreal");
        assertTrue(s.g.log().contains("combat: Kamile Paukstys and Stanislava"), log(s));
        assertTrue(s.c(montreal).locked, log(s) + asked(s));
        assertTrue(s.g.log().stream().noneMatch(l -> l.contains("strikes")), log(s));
        assertTrue(s.asked.stream().filter(q -> q.seat() == s.seat("Anna")).flatMap(q -> q.options().stream())
                .noneMatch(o -> o.label().contains("\"end combat\"")), asked(s));
    }

    /**
     * Mental Maze: the blocked vampire was younger when the block was made, so it may be played even after an older
     * slave took over the combat (ANK 20171212); the action ends with no combat.
     */
    @Test
    void mentalMazeAfterAnOlderSlave() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Cedric", 6);
        s.ready("Anna", "Almiro Suarez", 3);
        s.ready("Bob", "Aluc Romas de Leon", 5);
        s.hand("Bob", "Mental Maze");
        s.turn("Anna", Phase.MINION).run("Anna: Almiro Suarez bleeds Bob", "Bob: Aluc Romas de Leon blocks", "Anna: slave",
                "Bob: play Mental Maze [obf]");
        assertTrue(s.g.log().stream().anyMatch(l -> l.contains("Mental Maze")), log(s) + asked(s));
        assertTrue(s.g.log().stream().noneMatch(l -> l.startsWith("combat:")), log(s));
    }

    /** The Black Throne: a minion with a contract burned (PIB 20150512) gives its pool all the same. */
    @Test
    void blackThroneAfterAContractedMinionBurns() {
        Scenario s = Scenario.table("Anna", "Bob");
        int abd = s.ready("Anna", "Abd al-Rashid", 5);
        s.ready("Anna", "Colin Flynn", 3);
        int throne = s.card("Anna", "Black Throne, The", Zone.IN_PLAY);
        int target = s.ready("Bob", "Aaron Bathurst", 4);
        int contract = s.on("Anna", "Contract", target);
        s.c(contract).marked = abd;
        int pool = s.g.player(0).pool;
        s.g.burn(target);
        s.turn("Anna", Phase.MINION).run("Anna: yes");
        assertTrue(s.c(throne).locked, log(s) + asked(s));
        assertEquals(pool + 1, s.g.player(0).pool, log(s));
    }

    /** The Black Throne: a minion with a contract removed as its Methuselah is ousted leaves the ready region (ANK 20180129-2). */
    @Test
    void blackThroneAfterAnOust() {
        Scenario s = Scenario.table("Anna", "Bob", "Cara");
        int abd = s.ready("Anna", "Abd al-Rashid", 5);
        s.ready("Anna", "Colin Flynn", 3);
        int throne = s.card("Anna", "Black Throne, The", Zone.IN_PLAY);
        int target = s.ready("Cara", "Aaron Bathurst", 4);
        int contract = s.on("Anna", "Contract", target);
        s.c(contract).marked = abd;
        int pool = s.g.player(0).pool;
        s.g.player(2).pool = 0;
        s.g.checkOusts();
        assertEquals(Zone.REMOVED, s.c(target).zone(), log(s));
        s.turn("Anna", Phase.MINION).run("Anna: yes");
        assertTrue(s.c(throne).locked, log(s) + asked(s));
        assertEquals(pool + 1, s.g.player(0).pool, log(s));
    }

    /**
     * Charigger's replacement and Heaven's Gate's answer the same burn, in sequencing order (ANK 20230816): the ally's
     * Methuselah first, so Heaven's Gate keeps the ally and Charigger has nothing left to replace.
     */
    @Test
    void heavensGateBeforeCharigger() {
        Scenario s = Scenario.table("Anna", "Bob");
        int dealer = s.card("Bob", "Arms Dealer", Zone.READY);
        s.c(dealer).counters = 1;
        s.ready("Bob", "Blanche Hill", 6);
        s.hand("Bob", "Heaven's Gate");
        int rudolfo = s.ready("Anna", "Rudolfo Giovanni", 5);
        int axe = s.on("Anna", "Charigger, The Axe", rudolfo);
        s.c(axe).counters = 1;
        s.turn("Bob", Phase.MINION).run("Bob: Arms Dealer bleeds", "Anna: Rudolfo Giovanni blocks",
                "Bob: Heaven's Gate [obe]");
        assertEquals(Zone.READY, s.c(dealer).zone(), log(s) + asked(s));
        assertEquals(0, s.c(axe).kinds.getOrDefault("soul", 0), log(s));
    }

    /**
     * Charigger: with no other replacement played first, the ally Anna's prey controls is removed from the game instead
     * of burning, and Charigger gets a soul counter (LSJ 20071003-2, ANK 20230816).
     */
    @Test
    void chariggerRemovesThePreysMinion() {
        Scenario s = Scenario.table("Anna", "Bob");
        int dealer = s.card("Bob", "Arms Dealer", Zone.READY);
        s.c(dealer).counters = 1;
        s.ready("Bob", "Blanche Hill", 6);
        s.hand("Bob", "Heaven's Gate");
        int rudolfo = s.ready("Anna", "Rudolfo Giovanni", 5);
        int axe = s.on("Anna", "Charigger, The Axe", rudolfo);
        s.c(axe).counters = 1;
        s.turn("Bob", Phase.MINION).run("Bob: Arms Dealer bleeds", "Anna: Rudolfo Giovanni blocks",
                "Bob: pass", "Anna: soul");
        assertEquals(Zone.REMOVED, s.c(dealer).zone(), log(s) + asked(s));
        assertEquals(1, s.c(axe).kinds.getOrDefault("soul", 0), log(s));
    }

    /**
     * Charigger replaces the burn before what depends on the burning (LSJ 20071003-2): the diablerised vampire of Anna's
     * prey is removed from the game instead, so its Soul Gem of Etrius brings no next vampire.
     */
    @Test
    void chariggerBeforeTheSoulGem() {
        Scenario s = Scenario.table("Anna", "Bob");
        int rudolfo = s.ready("Anna", "Rudolfo Giovanni", 5);
        int axe = s.on("Anna", "Charigger, The Axe", rudolfo);
        s.c(axe).counters = 1;
        int trevon = s.torpor("Bob", "Trevon Parker", 4);
        s.on("Bob", "Soul Gem of Etrius", trevon);
        int next = s.card("Bob", "Ayelech", Zone.CRYPT);
        s.ready("Bob", "Colin Flynn", 3);
        s.turn("Anna", Phase.MINION).run("Anna: Rudolfo Giovanni diablerises Trevon Parker", "Bob: no block", "Anna: soul");
        assertEquals(Zone.REMOVED, s.c(trevon).zone(), log(s) + asked(s));
        assertEquals(1, s.c(axe).kinds.getOrDefault("soul", 0), log(s));
        assertEquals(Zone.CRYPT, s.c(next).zone(), log(s));
    }

    /**
     * Powerbase: Zürich's action blocked: the Edge is burned as it is blocked, before any other card can be played
     * (ANK 20220116): Change of Target comes after.
     */
    @Test
    void zurichBurnsTheEdgeBeforeChangeOfTarget() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Tamoszius", 4);
        s.card("Anna", "Powerbase: Zürich", Zone.IN_PLAY);
        s.uncontrolled("Anna", "Almiro Suarez", 0);
        s.hand("Anna", "Change of Target");
        s.ready("Bob", "Dr. Lawrence Mayhew", 6);
        s.hand("Bob", "Sins of the Cauchemar");
        s.g.edge = s.seat("Anna");
        s.turn("Anna", Phase.MINION).until("Anna: Tamoszius others Powerbase: Zürich").until("Anna: Almiro Suarez")
                .until("Bob: Dr. Lawrence Mayhew blocks").until("Bob: play Sins of the Cauchemar [aus]");
        Question q = s.pending();
        assertTrue(q.options().stream().anyMatch(o -> o.label().contains("Change of Target")), q + log(s) + asked(s));
        assertEquals(-1, s.g.edge, log(s));
    }

    /**
     * Ambulance: the action continued and blocked again, the Ambulance burns as it is blocked, before any other card
     * (ANK 20220116): Change of Target comes after.
     */
    @Test
    void ambulanceBurnsBeforeChangeOfTarget() {
        Scenario s = Scenario.table("Anna", "Bob");
        int tamoszius = s.ready("Anna", "Tamoszius", 4);
        int ambulance = s.on("Anna", "Ambulance", tamoszius);
        s.hand("Anna", "Change of Target");
        s.ready("Bob", "Kathy Glens", 4);
        s.ready("Bob", "Trevon Parker", 4);
        s.turn("Anna", Phase.MINION).until("Anna: Tamoszius bleeds Bob").until("Bob: Kathy Glens blocks")
                .until("Anna: Ambulance").until("Bob: Trevon Parker blocks");
        Question q = s.pending();
        assertTrue(q.options().stream().anyMatch(o -> o.label().contains("Change of Target")), q + log(s) + asked(s));
        assertEquals(Zone.ASH_HEAP, s.c(ambulance).zone(), log(s));
    }

    /**
     * Mata Hari is chosen for a contract that chooses her as it is played (Dirty Contract: "choose any Samedi"), so Open
     * Dossier is hers (LSJ 20070708); a contract whose choice is its own effect in play does not choose her (Clandestine
     * Contract, LSJ 20071109).
     */
    @Test
    void mataHariChosenForAContract() {
        Scenario s = Scenario.table("Anna", "Bob");
        int mata = s.ready("Anna", "Mata Hari", 7);
        int dirty = s.card("Anna", "Dirty Contract", Zone.HAND);
        s.hand("Anna", "Open Dossier");
        s.ready("Bob", "Aaron Bathurst", 4);
        s.turn("Anna", Phase.MASTER).run("Anna: play Dirty Contract", "Anna: Aaron Bathurst", "Anna: Mata Hari");
        assertEquals(mata, s.c(dirty).marked, log(s) + asked(s));
        s.asked.clear();
        s.turn("Bob", Phase.MINION, 5).run("Bob: Aaron Bathurst bleeds Anna");
        assertTrue(LegaciesOfBloodRulingsTest.offered(s, "Anna", "Open Dossier"), asked(s));

        Scenario t = Scenario.table("Anna", "Bob");
        int mata2 = t.ready("Anna", "Mata Hari", 7);
        t.hand("Anna", "Clandestine Contract");
        int aaron = t.ready("Bob", "Aaron Bathurst", 4);
        t.turn("Anna", Phase.MINION).run("Anna: Mata Hari plays Clandestine Contract", "Anna: Aaron Bathurst");
        int contract = t.c(aaron).attached.stream().filter(c -> t.g.name(c).equals("Clandestine Contract")).findFirst()
                .orElseThrow(() -> new AssertionError(log(t) + asked(t)));
        assertTrue(t.c(contract).marked != mata2, log(t));
    }

    /**
     * Kemintiri [MERGED] calls a referendum as a justicar, but other cards don't see her as one (LSJ 20050128-2):
     * Elysium: The Palace of Versailles gives her no vote; her own Closed Session, played as a Camarilla vampire, still
     * lets her vote.
     */
    @Test
    void kemintiriSeenAsJusticarOnlyByHerCard() {
        Scenario s = Scenario.table("Anna", "Bob");
        KindredMostWantedRulingsTest.mergedKemintiri(s, "Anna");
        s.ready("Bob", "Kathy Glens", 5);
        s.card("Anna", "Elysium: The Palace of Versailles", Zone.IN_PLAY);
        s.hand("Anna", "Anathema", "Closed Session");
        s.turn("Anna", Phase.MINION).run("Anna: Kemintiri plays Anathema", "Anna: Kathy Glens",
                "Anna: play Closed Session", "Anna: Elysium: The Palace of Versailles", "Anna: Kemintiri: 3 votes for",
                "Anna: Anathema: 1 vote for");
        assertTrue(log(s).contains("Closed Session"), log(s) + asked(s));
        assertTrue(log(s).contains("passes, 4 to 0"), log(s) + asked(s));
    }
}
