package com.github.enerccio.vtes.engine;

import org.junit.jupiter.api.Test;

import java.util.List;

import static com.github.enerccio.vtes.engine.DeckRulingsTest.log;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The rulings of Kindred Most Wanted's cards, a scenario each. */
class KindredMostWantedRulingsTest {

    /** Gitane St. Claire plays Dual Form [PRO]: returns the new vampire. */
    static int turn = 4;

    static int dualForm(Scenario s, int gitane) {
        s.hand("Anna", "Dual Form");
        s.c(gitane).locked = false;
        s.turn("Anna", Phase.MINION, ++turn).run("Anna: Gitane St. Claire plays Dual Form [PRO]");
        return s.g.player(0).zone(Zone.READY).stream().filter(i -> s.g.name(i).equals("Dual Form")).reduce((a, b) -> b)
                .orElseThrow(() -> new AssertionError(log(s)));
    }

    /**
     * Dual Form [PRO]: the capacity is reduced first, so the copy has the reduced capacity (LSJ 20050116); only the clan,
     * sect, capacity and Disciplines are copied, not the title (LSJ 20050116); the Disciplines are copied as the action
     * resolves, a granted one included (ANK 20170226).
     */
    @Test
    void dualFormCopies() {
        Scenario s = Scenario.table("Anna", "Bob");
        int gitane = s.ready("Anna", "Gitane St. Claire", 7);
        s.on("Anna", "Hand of Conrad", gitane);
        int copy = dualForm(s, gitane);
        assertEquals(6, s.g.capacity(gitane), log(s));
        assertEquals(6, s.g.capacity(copy), log(s));
        assertEquals(List.of("Gangrel"), s.g.clans(copy), log(s));
        assertEquals("Camarilla", s.g.sect(copy), log(s));
        assertNull(s.g.title(copy), log(s));
        assertTrue(s.g.has(copy, new com.github.enerccio.vtes.cards.DisciplineLevel(com.github.enerccio.vtes.cards.Discipline.POTENCE, false)), log(s));
        assertTrue(s.c(copy).locked, log(s));
        assertFalse(s.g.unique(copy), log(s));
    }

    /** Dual Form [PRO]: the reduction stays after Dual Form is burned, in the uncontrolled region too (LSJ 20051103). */
    @Test
    void dualFormReductionIsPermanent() {
        Scenario s = Scenario.table("Anna", "Bob");
        int gitane = s.ready("Anna", "Gitane St. Claire", 7);
        int copy = dualForm(s, gitane);
        s.g.burn(copy);
        s.g.move(gitane, Zone.UNCONTROLLED, 0);
        assertEquals(6, s.g.capacity(gitane), log(s));
    }

    /** Dual Form [PRO]: a vampire's capacity is never reduced below 1 (RTR 19990712). */
    @Test
    void dualFormNotBelowOne() {
        Scenario s = Scenario.table("Anna", "Bob");
        int gunnar = s.ready("Anna", "Gunnar", 4);
        for (int i = 0; i < 4; i++) {
            s.hand("Anna", "Dual Form");
            s.c(gunnar).locked = false;
            s.c(gunnar).counters = 3;
            s.turn("Anna", Phase.MINION, 4 + 2 * i).run("Anna: Gunnar plays Dual Form [PRO]");
        }
        assertEquals(1, s.g.capacity(gunnar), log(s));
    }

    /** Dual Form [PRO]: the copy leaves the ready region, the original burns, not the copy in turn (LSJ 20050117). */
    @Test
    void dualFormPairBurns() {
        Scenario s = Scenario.table("Anna", "Bob");
        int gitane = s.ready("Anna", "Gitane St. Claire", 7);
        int copy = dualForm(s, gitane);
        s.g.sendToTorpor(copy);
        s.turn("Bob", Phase.MINION, 40).pending();
        assertEquals(Zone.ASH_HEAP, s.c(gitane).zone, log(s));
        assertEquals(Zone.TORPOR, s.c(copy).zone, log(s));
    }

    /** Dual Form [PRO]: with two copies, all the others burn when one leaves the ready region (LSJ 20050117). */
    @Test
    void dualFormChain() {
        Scenario s = Scenario.table("Anna", "Bob");
        int gitane = s.ready("Anna", "Gitane St. Claire", 7);
        int a = dualForm(s, gitane);
        int b = dualForm(s, gitane);
        s.g.sendToTorpor(a);
        s.turn("Bob", Phase.MINION, 40).pending();
        assertEquals(Zone.ASH_HEAP, s.c(gitane).zone, log(s));
        assertEquals(Zone.ASH_HEAP, s.c(b).zone, log(s));
        assertEquals(Zone.TORPOR, s.c(a).zone, log(s));
    }

    /** Dual Form [PRO]: both to torpor at once, the controller chooses which one to keep (LSJ 20050805). */
    @Test
    void dualFormBothToTorpor() {
        Scenario s = Scenario.table("Anna", "Bob");
        int gitane = s.ready("Anna", "Gitane St. Claire", 7);
        int copy = dualForm(s, gitane);
        s.g.sendToTorpor(copy);
        s.g.sendToTorpor(gitane);
        s.turn("Bob", Phase.MINION, 40).run("Anna: burn");
        assertEquals(1, (s.c(copy).zone == Zone.ASH_HEAP ? 1 : 0) + (s.c(gitane).zone == Zone.ASH_HEAP ? 1 : 0), log(s));
    }

    /** The Book of Going Forth by Night: the requirements of the stolen ally do not apply (TOM 19960226-1). */
    @Test
    void bookStealsWithoutRequirements() {
        Scenario s = Scenario.table("Anna", "Bob");
        int ayelech = s.ready("Anna", "Ayelech", 5);
        s.on("Anna", "Book of Going Forth by Night, The", ayelech);
        int hunter = s.card("Bob", "Abyssal Hunter", Zone.READY);
        s.c(hunter).counters = 1;
        s.turn("Anna", Phase.MINION).run("Anna: Ayelech bleeds Bob", "Bob: Abyssal Hunter blocks");
        assertEquals(Zone.READY, s.c(hunter).zone, log(s));
        assertEquals(0, s.g.controller(hunter), log(s));
    }

    /** From a Sinking Ship: the requirements of the minion taken do not apply (TOM 19960226-1). */
    @Test
    void sinkingShipWithoutRequirements() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Ayelech", 5);
        int hunter = s.card("Bob", "Abyssal Hunter", Zone.READY);
        s.c(hunter).counters = 1;
        s.g.player(1).pool = 3;
        s.hand("Anna", "From a Sinking Ship");
        s.turn("Anna", Phase.MASTER).run("Anna: play From a Sinking Ship", "Anna: Abyssal Hunter");
        assertEquals(0, s.g.controller(hunter), log(s));
    }

    /** Victim of Habit: fewer than three copies may be removed, and then the prey burns no pool (LSJ 20050408-2). */
    @Test
    void victimOfHabitFewer() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Ayelech", 5);
        s.card("Bob", "Deflection", Zone.ASH_HEAP);
        s.card("Bob", "Deflection", Zone.ASH_HEAP);
        s.hand("Anna", "Victim of Habit");
        s.turn("Anna", Phase.MINION).run("Anna: Ayelech plays Victim of Habit", "Anna: Deflection");
        int pool = s.g.player(1).pool;
        s.turn("Bob", Phase.UNLOCK).run("Anna: remove");
        assertEquals(0, s.g.player(1).zone(Zone.ASH_HEAP).size(), log(s));
        assertEquals(pool, s.g.player(1).pool, log(s));
    }

    /** Victim of Habit: once the prey is ousted, the name stays and the new prey's ash heap is used (ANK 20230103). */
    @Test
    void victimOfHabitNewPrey() {
        Scenario s = Scenario.table("Anna", "Bob", "Carl");
        s.ready("Anna", "Ayelech", 5);
        s.card("Bob", "Deflection", Zone.ASH_HEAP);
        for (int i = 0; i < 3; i++) {
            s.card("Carl", "Deflection", Zone.ASH_HEAP);
        }
        s.hand("Anna", "Victim of Habit");
        s.turn("Anna", Phase.MINION).run("Anna: Ayelech plays Victim of Habit", "Anna: Deflection");
        s.g.player(1).pool = 0;
        s.g.checkOusts();
        int pool = s.g.player(2).pool;
        s.turn("Carl", Phase.UNLOCK, 5).run("Anna: remove");
        assertEquals(0, s.g.player(2).zone(Zone.ASH_HEAP).size(), log(s));
        assertEquals(pool - 1, s.g.player(2).pool, log(s));
    }

    /** Trophy: Retainers: the retainer's mode is chosen by the vampire's Disciplines, the normal way (LSJ 20080803). */
    @Test
    void trophyRetainersByLevel() {
        Scenario s = Scenario.table("Anna", "Bob");
        int gitane = s.ready("Anna", "Gitane St. Claire", 7);
        s.on("Anna", "Trophy: Retainers", gitane);
        int homunculus = s.card("Anna", "Homunculus", Zone.HAND);
        s.turn("Anna", Phase.UNLOCK).run("Anna: retainer", "Anna: hand", "Anna: Homunculus");
        assertEquals(gitane, s.c(homunculus).host, log(s));
        assertEquals(1, s.c(homunculus).mode, log(s));
        assertEquals(2, s.c(homunculus).counters, log(s));
    }

    /** Trophy: Diablerie: taken for diablerising a Red List vampire, before the blood hunt, it protects the vampire there (LSJ 20050222). */
    @Test
    void trophyDiablerieBeforeTheBloodHunt() {
        Scenario s = Scenario.table("Anna", "Bob");
        int ayelech = s.ready("Anna", "Ayelech", 2);
        int kemintiri = s.torpor("Bob", "Alexis Sorokin", 0);
        s.hand("Anna", "Trophy: Diablerie");
        s.turn("Anna", Phase.MINION);
        s.run("Anna: Ayelech diablerises Alexis Sorokin", "Anna: Trophy: Diablerie from hand on Ayelech");
        assertEquals(Zone.ASH_HEAP, s.c(kemintiri).zone, log(s));
        assertEquals(Zone.READY, s.c(ayelech).zone, log(s));
        assertTrue(s.g.log.stream().noneMatch(l -> l.contains("blood hunt")) || s.g.log.stream().anyMatch(l -> l.contains("no blood hunt")), log(s));
        // burned at the end of the action
        assertTrue(s.g.player(0).zone(Zone.ASH_HEAP).stream().anyMatch(i -> s.g.name(i).equals("Trophy: Diablerie")), log(s));
    }

    /** Proxy Kissed: on a vampire that already has one, moved out and influenced in again (LSJ 20050720-1). */
    @Test
    void proxyKissedTwice() {
        Scenario s = Scenario.table("Anna", "Bob");
        int almodo = s.uncontrolled("Anna", "Almodo Giovanni", 3);
        s.on("Anna", "Proxy Kissed", almodo);
        s.hand("Anna", "Proxy Kissed");
        s.turn("Anna", Phase.INFLUENCE).run("Anna: move Almodo Giovanni to the ready region", "Anna: play Proxy Kissed");
        assertEquals(2, s.c(almodo).attached.stream().filter(i -> s.g.name(i).equals("Proxy Kissed")).count(), log(s));
    }

    /**
     * Proxy Kissed: played in your own influence phase, it uses a master phase action of your next master phase and no
     * other out-of-turn master card may be played before it (PIB 20150524).
     */
    @Test
    void proxyKissedIsOutOfTurn() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.uncontrolled("Anna", "Almodo Giovanni", 3);
        s.uncontrolled("Anna", "Cristofero Giovanni", 3);
        s.hand("Anna", "Proxy Kissed", "Proxy Kissed");
        s.turn("Anna", Phase.INFLUENCE).run("Anna: move Almodo Giovanni to the ready region", "Anna: play Proxy Kissed",
                "Anna: move Cristofero Giovanni to the ready region");
        assertEquals(1, s.asked.stream().filter(q -> q.options().stream().anyMatch(o -> o.label().contains("play Proxy Kissed")))
                .count(), log(s));
        assertEquals(1, s.g.player(0).zone(Zone.HAND).size(), log(s));
        assertEquals(1, s.g.player(0).masterDebt, log(s));
    }

    /** Anima Gathering: not burned when its vampire goes through the uncontrolled region and comes back unlocked (LSJ 20060808-2). */
    @Test
    void animaGatheringThroughUncontrolled() {
        Scenario s = Scenario.table("Anna", "Bob");
        int ayelech = s.ready("Anna", "Ayelech", 5);
        int anima = s.on("Anna", "Anima Gathering", ayelech);
        s.c(ayelech).locked = true;
        s.g.move(ayelech, Zone.UNCONTROLLED, 0);
        s.g.move(ayelech, Zone.READY, 0);
        s.c(ayelech).locked = false;
        s.turn("Anna", Phase.MINION).pending();
        assertEquals(ayelech, s.c(anima).host, log(s));
    }

    /** Big Game: "that minion" is the target, "this minion" the acting minion, who unlocks after the action (ANK 20180518). */
    @Test
    void bigGameUnlocksTheActingMinion() {
        Scenario s = Scenario.table("Anna", "Bob");
        int ayelech = s.ready("Anna", "Ayelech", 5);
        int ossian = s.card("Bob", "Ossian", Zone.READY);
        s.c(ossian).counters = 4;
        s.hand("Anna", "Big Game");
        s.turn("Anna", Phase.MINION).run("Anna: Ayelech plays Big Game", "Anna: Bob", "Anna: Ossian", "Anna: grant_optional_press");
        assertFalse(s.c(ayelech).locked, log(s));
    }

    /** Bloodstorm of Chorazin: the action ends at once, with no combat, the Baali locked (RTR 20180719). */
    @Test
    void bloodstormEndsTheAction() {
        Scenario s = Scenario.table("Anna", "Bob");
        int rosalina = s.ready("Anna", "Rosalina Cortez", 3);
        int elihu = s.ready("Bob", "Elihu", 4);
        s.hand("Bob", "Bloodstorm of Chorazin", "Deflection");
        s.turn("Anna", Phase.MINION).run("Anna: Rosalina Cortez bleeds Bob", "Bob: Elihu blocks", "Bob: play Bloodstorm of Chorazin with Elihu");
        assertTrue(s.c(elihu).locked, log(s));
        assertEquals(2, s.c(rosalina).counters, log(s));
        assertTrue(s.g.log.stream().noneMatch(l -> l.contains("combat")), log(s));
        assertTrue(s.g.player(1).zone(Zone.HAND).stream().anyMatch(i -> s.g.name(i).equals("Deflection")), log(s));
    }

    /**
     * Bujo: the chosen card gives no vote, being not played to call the referendum, and the acting Methuselah may discard
     * another political action card for 1 vote (LSJ 20080219); Delaying Tactics returns no card (LSJ 20100527).
     */
    @Test
    void bujoVotes() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Anjalika Underwood", 5);
        int kine = s.card("Bob", "Kine Resources Contested", Zone.ASH_HEAP);
        s.hand("Anna", "Bujo", "Parity Shift");
        s.turn("Anna", Phase.MINION).run("Anna: Anjalika Underwood plays Bujo", "Anna: Kine Resources Contested",
                "Anna: 1 point to Bob", "Anna: 1 point to Bob", "Anna: 1 point to Bob", "Anna: 1 point to Anna");
        assertEquals(Zone.REMOVED, s.c(kine).zone, log(s));
        List<String> votes = s.asked("Anna", "referendum.polling").stream().flatMap(q -> q.options().stream())
                .map(Question.Option::label).toList();
        assertTrue(votes.stream().noneMatch(l -> l.startsWith("Kine Resources Contested")), votes.toString());
        assertTrue(votes.stream().anyMatch(l -> l.contains("Parity Shift")), votes.toString());
    }

    @Test
    void bujoDelayingTactics() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Anjalika Underwood", 5);
        s.ready("Bob", "Ayelech", 5);
        int kine = s.card("Bob", "Kine Resources Contested", Zone.ASH_HEAP);
        s.hand("Anna", "Bujo");
        s.hand("Bob", "Delaying Tactics");
        s.turn("Anna", Phase.MINION).run("Anna: Anjalika Underwood plays Bujo", "Anna: Kine Resources Contested",
                "Anna: 1 point to Bob", "Anna: 1 point to Bob", "Anna: 1 point to Bob", "Anna: 1 point to Anna",
                "Bob: play Delaying Tactics with Ayelech");
        assertEquals(Zone.REMOVED, s.c(kine).zone, log(s));
    }

    /** The Crocodile Temple: not used when the action ousted its controller (ANK 20180326). */
    @Test
    void crocodileTempleNotWhenOusted() {
        Scenario s = Scenario.table("Anna", "Bob", "Carl");
        int ayelech = s.ready("Anna", "Ayelech", 5);
        s.card("Bob", "Crocodile Temple, The", Zone.IN_PLAY);
        s.g.player(1).pool = 1;
        s.turn("Anna", Phase.MINION).run("Anna: Ayelech bleeds Bob");
        assertTrue(s.ousted("Bob"), log(s));
        assertEquals(5, s.c(ayelech).counters, log(s));
    }

    /** Condemnation: Mute takes votes, not ballots (PIB 20110802). */
    @Test
    void muteLeavesBallots() {
        Scenario s = Scenario.table("Anna", "Bob");
        int bronwen = s.ready("Bob", "Bronwen", 5);
        int mute = s.on("Anna", "Condemnation: Mute", bronwen);
        s.c(mute).mode = 1;
        s.turn("Anna", Phase.MINION).pending();
        assertEquals(1, s.g.ballots(bronwen), log(s));
        assertTrue(s.g.votes(bronwen) <= 0, log(s));
    }

    /** Dead Hand [NEC]: the +1 is unpreventable by Fortitude cards too, as the strike's own damage (TOM 19960225). */
    @Test
    void deadHandBonusInherits() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Isabel Giovanni", 6);
        int apache = s.ready("Bob", "Apache Jones", 5);
        int skin = s.on("Bob", "Ablative Skin", apache);
        s.c(skin).counters = 3;
        s.hand("Anna", "Dead Hand");
        s.turn("Anna", Phase.MINION).run("Anna: Isabel Giovanni bleeds Bob", "Bob: Apache Jones blocks",
                "Anna: strike with Dead Hand [NEC]");
        assertTrue(log(s).contains("Dead Hand"), log(s));
        assertFalse(AnarchsRulingsTest.offered(s, "Bob", "Ablative Skin"), log(s));
        assertEquals(3, s.c(skin).counters, log(s));
    }

    /** Haymaker: its +1 is aggravated with an aggravated hand strike (TOM 19960225). */
    @Test
    void haymakerBonusInherits() {
        LibraryRulingsTest.aggravatedBonus("Samantha", "Haymaker", "Anna: strike with Haymaker");
    }

    /** Ignore the Searing Flames [DAI]: immune, the aggravated damage is not inflicted at all (LSJ 20010627). */
    @Test
    void ignoreSearingFlamesImmune() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Samantha", 6);
        int azaneal = s.ready("Bob", "Azaneal", 5);
        s.hand("Bob", "Ignore the Searing Flames");
        s.turn("Anna", Phase.MINION).run("Anna: Samantha bleeds Bob", "Bob: Azaneal blocks",
                "Bob: play Ignore the Searing Flames [DAI] with Azaneal");
        assertTrue(log(s).contains("Ignore the Searing Flames"), log(s));
        assertEquals(Zone.READY, s.c(azaneal).zone, log(s));
        assertEquals(4, s.c(azaneal).counters, log(s));
    }

    /** The Name Forgotten: every copy of the vampire, wherever each Methuselah has one, is removed (LSJ 20050611). */
    @Test
    void nameForgottenEveryCopy() {
        Scenario s = Scenario.table("Anna", "Bob");
        int ayelech = s.ready("Anna", "Ayelech", 5);
        s.on("Bob", "Name Forgotten, The", ayelech);
        int a2 = s.card("Anna", "Ayelech", Zone.CRYPT);
        int a3 = s.card("Bob", "Ayelech", Zone.UNCONTROLLED);
        int a4 = s.card("Bob", "Ayelech", Zone.ASH_HEAP);
        s.turn("Anna", Phase.MINION).pending();
        s.g.burn(ayelech);
        s.turn("Bob", Phase.MINION, 40).pending();
        for (int c : new int[]{ayelech, a2, a3, a4}) {
            assertEquals(Zone.REMOVED, s.c(c).zone, log(s));
        }
    }

    /** NSA Trio: only the first such combat each turn; in the second, a combat-ends strike may be used (LSJ 20050215). */
    @Test
    void nsaTrioOncePerTurn() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Antoinette, She Who Watches", 5);
        s.ready("Anna", "Amber", 5);
        s.ready("Bob", "Kathy Glens", 5);
        s.ready("Bob", "Apache Jones", 5);
        s.card("Bob", "NSA Trio", Zone.IN_PLAY);
        s.hand("Anna", "Majesty", "Majesty");
        s.turn("Anna", Phase.MINION).run("Anna: Amber bleeds Bob", "Bob: Kathy Glens blocks");
        assertFalse(AnarchsRulingsTest.offered(s, "Anna", "Majesty"), s.labels() + log(s));
        s.run("Anna: Antoinette, She Who Watches bleeds Bob", "Bob: Apache Jones blocks");
        assertTrue(AnarchsRulingsTest.offered(s, "Anna", "Majesty"), s.labels() + log(s));
    }

    /** Phased Motion Detector: +1 intercept before its bearer blocks, so the block succeeds (LSJ 20100329). */
    @Test
    void phasedMotionDetector() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Azaneal", 5);
        int ayelech = s.ready("Bob", "Ayelech", 5);
        s.on("Bob", "Phased Motion Detector", ayelech);
        s.hand("Anna", "Lost in Crowds");
        s.turn("Anna", Phase.MINION).run("Anna: Azaneal bleeds Bob", "Bob: Ayelech blocks",
                "Anna: play Lost in Crowds [obf] with Azaneal");
        assertTrue(log(s).contains("blocked by Ayelech"), log(s));
    }

    static boolean offeredLabel(Scenario s, String player, String text) {
        int seat = s.seat(player);
        return s.asked.stream().filter(q -> q.seat() == seat).flatMap(q -> q.options().stream())
                .anyMatch(o -> o.label().contains(text));
    }

    /** Phased Motion Detector: its +1 intercept once each action, however many such modifiers (ANK 20230116). */
    @Test
    void phasedMotionDetectorOnce() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Azaneal", 5);
        int ayelech = s.ready("Bob", "Ayelech", 5);
        s.on("Bob", "Phased Motion Detector", ayelech);
        s.hand("Anna", "Lost in Crowds", "Swallowed by the Night");
        s.turn("Anna", Phase.MINION).run("Anna: Azaneal bleeds Bob", "Bob: Ayelech blocks",
                "Anna: play Lost in Crowds [obf] with Azaneal", "Anna: play Swallowed by the Night [obf] with Azaneal");
        assertFalse(log(s).contains("blocked by Ayelech"), log(s));
    }

    private static Scenario groundfighting(String card, String... steps) {
        Scenario s = Scenario.table("Anna", "Bob");
        int crow = s.ready("Anna", "Crow", 6);
        s.on("Anna", ".44 Magnum", crow);
        s.ready("Bob", "Desiree Narayan, Anarch Historian", 6);
        s.ready("Bob", "Brigitte Mandisa", 6);
        s.hand("Anna", "Groundfighting");
        s.hand("Bob", card);
        String[] all = new String[steps.length + 2];
        all[0] = "Anna: Crow bleeds Bob";
        System.arraycopy(steps, 0, all, 1, steps.length);
        all[all.length - 1] = "Anna: XYZ";
        try {
            s.turn("Anna", Phase.MINION).run(all);
        } catch (AssertionError e) {
            // stops at the first unmatched step, where Groundfighting would be asked
            if (!e.getMessage().contains("XYZ")) {
                throw e;
            }
        }
        assertTrue(log(s).contains(card), log(s) + DeckRulingsTest.asked(s));
        return s;
    }

    /** Groundfighting: not against an undodgeable strike (LSJ 20050221). */
    @Test
    void groundfightingNotAgainstUndodgeable() {
        Scenario s = groundfighting("Projectile", "Bob: Desiree Narayan, Anarch Historian blocks", "Bob: strike with Projectile [cel]");
        assertFalse(offeredLabel(s, "Anna", "cancel"), s.labels() + log(s));
    }

    /** Groundfighting: not against a strike that steals equipment (LSJ 20050221). */
    @Test
    void groundfightingNotAgainstASteal() {
        Scenario s = groundfighting("Fast Hands", "Bob: Desiree Narayan, Anarch Historian blocks", "Bob: strike with Fast Hands");
        assertFalse(offeredLabel(s, "Anna", "cancel"), s.labels() + log(s));
    }

    /** Groundfighting: not against a card that prevents additional strikes (LSJ 20050221). */
    @Test
    void groundfightingNotAgainstRigorMortis() {
        Scenario s = groundfighting("Rigor Mortis", "Bob: Brigitte Mandisa blocks", "Bob: play Rigor Mortis");
        assertFalse(offeredLabel(s, "Anna", "cancel"), s.labels() + log(s));
    }

    /** Sudario Refraction: any copies, never itself; fewer if fewer are there, the 3 discards all the same (LSJ 20090722). */
    @Test
    void sudarioRefraction() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Isabel Giovanni", 5);
        int d1 = s.card("Anna", "Deflection", Zone.ASH_HEAP);
        int d2 = s.card("Anna", "Deflection", Zone.ASH_HEAP);
        s.card("Anna", "Bonding", Zone.ASH_HEAP);
        s.hand("Anna", "Sudario Refraction", "Bonding", "Bonding", "Bonding", "Bonding");
        s.turn("Anna", Phase.MINION).run("Anna: Isabel Giovanni plays Sudario Refraction", "Anna: Deflection",
                "Anna: Deflection", "Anna: Bonding");
        int sudario = s.g.player(0).zone(Zone.ASH_HEAP).stream().filter(i -> s.g.name(i).equals("Sudario Refraction"))
                .findFirst().orElse(-1);
        assertTrue(sudario >= 0, log(s));
        assertTrue(s.c(d1).zone != Zone.ASH_HEAP || s.c(d2).zone != Zone.ASH_HEAP, log(s));
        assertTrue(log(s).contains("at random") || log(s).contains("discards"), log(s));
    }

    /** Suppressing Fire: only by the acting Methuselah's minions (LSJ 19990425); copies from different minions add up (ANK 20200515). */
    @Test
    void suppressingFire() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Ayelech", 5);
        int amber = s.ready("Anna", "Amber", 5);
        int crow = s.ready("Anna", "Crow", 5);
        s.on("Anna", ".44 Magnum", amber);
        s.on("Anna", ".44 Magnum", crow);
        int kathy = s.ready("Bob", "Kathy Glens", 5);
        s.ready("Bob", "Apache Jones", 5);
        s.on("Bob", ".44 Magnum", kathy);
        s.hand("Anna", "Suppressing Fire", "Suppressing Fire");
        s.hand("Bob", "Suppressing Fire");
        s.turn("Anna", Phase.MINION).run("Anna: Ayelech bleeds Bob", "Bob: Kathy Glens blocks",
                "Anna: play Suppressing Fire with Amber");
        assertFalse(offeredLabel(s, "Bob", "Suppressing Fire"), s.labels() + log(s));
        assertFalse(log(s).contains("blocked by Kathy Glens"), log(s));
    }

    /** Undue Influence: not playable with no vampire in your uncontrolled region (LSJ 20060623). */
    @Test
    void undueInfluenceNeedsAVampire() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Desiree Narayan, Anarch Historian", 5);
        s.uncontrolled("Bob", "Kathy Glens", 2);
        s.hand("Anna", "Undue Influence");
        s.turn("Anna", Phase.MINION).pending();
        assertFalse(s.labels().stream().anyMatch(l -> l.contains("Undue Influence")), s.labels().toString());
        s.uncontrolled("Anna", "Amber", 0);
        s.turn("Anna", Phase.MINION, 40).pending();
        assertTrue(s.labels().stream().anyMatch(l -> l.contains("Undue Influence")), s.labels().toString());
    }

    /** Undying Thirst: an empty vampire must hunt or diablerise (LSJ 20081213-2); none of it for one who can't diablerise (LSJ 20050324-2). */
    @Test
    void undyingThirst() {
        Scenario s = Scenario.table("Anna", "Bob");
        int ayelech = s.ready("Anna", "Ayelech", 0);
        s.on("Bob", "Undying Thirst", ayelech);
        s.torpor("Bob", "Kathy Glens", 1);
        s.turn("Anna", Phase.MINION).pending();
        List<String> l = s.labels();
        assertTrue(l.stream().anyMatch(x -> x.contains("diablerises")), l.toString());
        assertTrue(l.stream().noneMatch(x -> x.contains("bleeds")), l.toString());
        assertTrue(l.stream().noneMatch(x -> x.contains("end the minion phase")), l.toString());
    }

    @Test
    void undyingThirstWithHumanitas() {
        Scenario s = Scenario.table("Anna", "Bob");
        int ayelech = s.ready("Anna", "Ayelech", 3);
        s.on("Bob", "Undying Thirst", ayelech);
        s.on("Anna", "Humanitas", ayelech);
        s.torpor("Bob", "Kathy Glens", 1);
        s.turn("Anna", Phase.MINION).pending();
        assertTrue(s.labels().stream().anyMatch(x -> x.contains("Ayelech bleeds")), s.labels().toString());
    }

    /** Rebirth: not after Amaranth, which is not a diablerie action (ANK 20190701); after one, it is offered. */
    @Test
    void rebirthNotAfterAmaranth() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Alexis Sorokin", 5);
        s.ready("Bob", "Kathy Glens", 0);
        s.hand("Anna", "Amaranth", "Rebirth");
        s.turn("Anna", Phase.MINION).run("Anna: Alexis Sorokin bleeds Bob", "Bob: Kathy Glens blocks", "Anna: play Amaranth");
        assertTrue(log(s).contains("Amaranth"), log(s) + DeckRulingsTest.asked(s));
        assertFalse(offeredLabel(s, "Anna", "Rebirth"), DeckRulingsTest.asked(s));
        Scenario t = Scenario.table("Anna", "Bob");
        t.ready("Anna", "Alexis Sorokin", 5);
        t.torpor("Bob", "Kathy Glens", 0);
        t.hand("Anna", "Rebirth");
        t.turn("Anna", Phase.MINION).run("Anna: Alexis Sorokin diablerises Kathy Glens");
        assertTrue(offeredLabel(t, "Anna", "Rebirth"), DeckRulingsTest.asked(t));
    }

    /**
     * Revelation of Wrath: at the end of the round, by a vampire going to torpor (ANK 20201122); it gives no control of the
     * opposing minion, whatever the counters (ANK 20200925).
     */
    @Test
    void revelationOfWrath() {
        Scenario s = Scenario.table("Anna", "Bob");
        int crow = s.ready("Anna", "Crow", 5);
        s.on("Anna", ".44 Magnum", crow);
        s.c(crow).kinds.put("corruption@1", 10);
        int makarios = s.ready("Bob", "Makarios, The Seducer", 1);
        s.hand("Bob", "Revelation of Wrath");
        s.turn("Anna", Phase.MINION).run("Anna: Crow bleeds Bob", "Bob: Makarios, The Seducer blocks",
                "Anna: .44 Magnum: 2R damage", "Bob: play Revelation of Wrath [ser]");
        assertTrue(log(s).contains("Revelation of Wrath"), log(s) + DeckRulingsTest.asked(s));
        assertEquals(Zone.TORPOR, s.c(makarios).zone, log(s));
        assertEquals(11, s.c(crow).kinds.get("corruption@1"), log(s));
        assertEquals(0, s.g.controller(crow), log(s));
    }

    /** Ruins of Charizel: no counter for a vampire unlocked another way (Metro Underground: LSJ 20050228-2). */
    @Test
    void ruinsOnlyForTheInfernalUnlock() {
        Scenario s = Scenario.table("Anna", "Bob");
        int elihu = s.ready("Anna", "Elihu", 3);
        s.c(elihu).locked = true;
        int ruins = s.card("Anna", "Ruins of Charizel", Zone.IN_PLAY);
        s.card("Anna", "Metro Underground", Zone.IN_PLAY);
        s.turn("Anna", Phase.DISCARD).run("Anna: use Metro Underground", "Anna: Elihu");
        assertFalse(s.c(elihu).locked, log(s) + DeckRulingsTest.asked(s));
        assertEquals(0, s.c(ruins).counters, log(s));
    }

    /** Edged Illusion [CHI]: each ready minion of the Methuselah (LSJ 20071024), not one it may not target (RTR 20080808). */
    @Test
    void edgedIllusionEachMinion() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Desiree Narayan, Anarch Historian", 5);
        int kathy = s.ready("Bob", "Kathy Glens", 3);
        int apache = s.ready("Bob", "Apache Jones", 3);
        s.on("Bob", "Secure Haven", apache);
        s.hand("Anna", "Edged Illusion");
        s.turn("Anna", Phase.MINION).run("Anna: Desiree Narayan, Anarch Historian plays Edged Illusion [CHI]", "Anna: Bob");
        assertEquals(2, s.c(kathy).counters, log(s));
        assertEquals(3, s.c(apache).counters, log(s));
    }

    /** The Summoning [PRE]: the ally is not played, so Louhi can't cancel it (ANK 20201229). */
    @Test
    void summoningAllyNotCancelled() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Amber", 5);
        s.ready("Bob", "Louhi", 5);
        s.card("Anna", "Carlton Van Wyk", Zone.LIBRARY);
        s.card("Anna", "Carlton Van Wyk", Zone.LIBRARY);
        s.card("Anna", "Carlton Van Wyk", Zone.LIBRARY);
        s.hand("Anna", "Summoning, The");
        s.turn("Anna", Phase.MINION).run("Anna: Amber plays Summoning, The [PRE]", "Anna: Carlton Van Wyk");
        assertTrue(s.g.player(0).zone(Zone.READY).stream().anyMatch(i -> s.g.name(i).equals("Carlton Van Wyk")), log(s) + s.g.log);
        assertTrue(s.asked.stream().filter(q -> q.seat() == 1 && q.options().stream().anyMatch(o -> o.label().contains("Louhi \"cancel\"")))
                .count() <= 1, DeckRulingsTest.asked(s));
    }

    /** Carmine Giovanni: her stealth for an acting ally is used from torpor too (LSJ 20011022). */
    @Test
    void carmineFromTorpor() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.torpor("Anna", "Carmine Giovanni", 2);
        s.card("Anna", "Carlton Van Wyk", Zone.READY);
        s.ready("Bob", "Kathy Glens", 5);
        s.turn("Anna", Phase.MINION).run("Anna: Carlton Van Wyk bleeds Bob", "Bob: Kathy Glens blocks", "Anna: use Carmine Giovanni");
        assertTrue(log(s).contains("Carmine Giovanni"), log(s) + DeckRulingsTest.asked(s));
        assertFalse(log(s).contains("blocked by Kathy Glens"), log(s));
    }

    /** Enkidu: no equip action (LSJ 20050315). */
    @Test
    void enkiduCannotEquip() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Enkidu, The Noah", 8);
        s.hand("Anna", ".44 Magnum");
        s.turn("Anna", Phase.MINION).pending();
        assertTrue(s.labels().stream().noneMatch(l -> l.contains(".44 Magnum")), s.labels().toString());
    }

    /** Lorrie Dunsirn: no equip or employ action (LSJ 20050315). */
    @Test
    void lorrieCannotEquipOrEmploy() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Lorrie Dunsirn", 6);
        s.hand("Anna", ".44 Magnum", "Ghoul Retainer");
        s.turn("Anna", Phase.MINION).pending();
        assertTrue(s.labels().stream().noneMatch(l -> l.contains(".44 Magnum") || l.contains("Ghoul Retainer")), s.labels().toString());
    }

    /** Pariah: his master phase cost applies in torpor too (LSJ 20011022). */
    @Test
    void pariahInTorpor() {
        Scenario s = Scenario.table("Anna", "Bob");
        int pariah = s.torpor("Anna", "Pariah", 2);
        s.turn("Anna", Phase.UNLOCK).run("Anna: lock");
        assertTrue(s.c(pariah).locked, log(s) + DeckRulingsTest.asked(s));
    }

    /** Paul Forrest: his +1 bleed is used locked or in torpor (ANK 20220705). */
    @Test
    void paulForrestFromTorpor() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.torpor("Anna", "Paul Forrest, False Prophet", 3);
        s.ready("Anna", "Anjalika Underwood", 5);
        int pool = s.g.player(1).pool;
        s.turn("Anna", Phase.MINION).run("Anna: Anjalika Underwood bleeds Bob", "Anna: use Paul Forrest, False Prophet");
        assertEquals(pool - 2, s.g.player(1).pool, log(s) + DeckRulingsTest.asked(s));
    }

    /** Phillipe Rigaud: when he can't diablerise, he is not stuck: he may take other actions (LSJ 20050514). */
    @Test
    void phillipeNotStuck() {
        Scenario s = Scenario.table("Anna", "Bob");
        int phillipe = s.ready("Anna", "Phillipe Rigaud", 3);
        s.on("Anna", "Humanitas", phillipe);
        s.torpor("Bob", "Bronwen", 1);
        s.turn("Anna", Phase.MINION).pending();
        assertTrue(s.labels().stream().anyMatch(l -> l.contains("Phillipe Rigaud bleeds")), s.labels().toString());
    }

    /** Rabbat: at full capacity she hunts, and 1 blood goes to the pool however full she is (LSJ 20050331). */
    @Test
    void rabbatHuntsWhenFull() {
        Scenario s = Scenario.table("Anna", "Bob");
        int rabbat = s.ready("Anna", "Rabbat, The Sewer Goddess", 0);
        s.c(rabbat).counters = s.g.capacity(rabbat);
        int pool = s.g.player(0).pool;
        s.turn("Anna", Phase.MINION).run("Anna: Rabbat, The Sewer Goddess hunts", "Anna: yes");
        assertEquals(pool + 1, s.g.player(0).pool, log(s) + DeckRulingsTest.asked(s));
    }

    /** Sonja Blue: The Unmasking gives her no intercept (LSJ 20060503). */
    @Test
    void sonjaBlueNotUnmasked() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Ayelech", 5);
        s.ready("Bob", "Sonja Blue", 5);
        s.card("Bob", "Unmasking, The", Zone.IN_PLAY);
        s.turn("Anna", Phase.MINION).run("Anna: Ayelech bleeds Bob", "Bob: Sonja Blue blocks");
        assertTrue(log(s).contains("blocked by Sonja Blue"), log(s));
        int sonja = s.g.player(1).zone(Zone.READY).stream().filter(i -> s.g.name(i).equals("Sonja Blue")).findFirst().orElse(-1);
        assertEquals(0, s.g.intercept(sonja), log(s));
    }

    /** Tariq: his capacity is reduced as soon as he is controlled (ANK 20190522). */
    @Test
    void tariqCapacity() {
        Scenario s = Scenario.table("Anna", "Bob");
        int tariq = s.g.newCard(201345, s.seat("Anna"), Zone.READY); // the advanced Tariq
        assertEquals(s.g.program(tariq).traits().capacity() - 4, s.g.capacity(tariq));
    }

    /** Valerius Maior: the acting minion can't play Obfuscate modifiers once he attempts to block, failed or not (LSJ 20050607-1). */
    @Test
    void valeriusFromTheAttempt() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Azaneal", 5);
        int valerius = s.g.newCard(201422, s.seat("Bob"), Zone.READY); // the advanced Valerius
        s.c(valerius).counters = 5;
        s.hand("Anna", "Lost in Crowds");
        s.turn("Anna", Phase.MINION).run("Anna: Azaneal bleeds Bob", "Bob: Valerius Maior, Hell's Fool blocks");
        assertFalse(offeredLabel(s, "Anna", "play Lost in Crowds"), DeckRulingsTest.asked(s) + log(s));
    }

    /** Revelation of Despair [SER]: the acting minion stolen, the block still happens and the blocker locks (ANK 20220127). */
    @Test
    void revelationOfDespairSteal() {
        Scenario s = Scenario.table("Anna", "Bob");
        int crow = s.ready("Anna", "Crow", 5);
        s.c(crow).kinds.put("corruption@1", 9);
        int makarios = s.ready("Bob", "Makarios, The Seducer", 5);
        s.hand("Bob", "Revelation of Despair");
        s.turn("Anna", Phase.MINION).run("Anna: Crow bleeds Bob", "Bob: Makarios, The Seducer blocks",
                "Bob: play Revelation of Despair [SER]", "Bob: yes");
        assertEquals(1, s.g.controller(crow), log(s) + DeckRulingsTest.asked(s));
        assertTrue(s.c(makarios).locked, log(s));
    }

    /** Truth of a Thousand Lies [SER]: after it, only "after resolution" cards (ANK 20190425). */
    @Test
    void truthOfAThousandLies() {
        Scenario s = Scenario.table("Anna", "Bob");
        int makarios = s.ready("Anna", "Makarios, The Seducer", 1);
        s.hand("Anna", "Truth of a Thousand Lies", "Deflection");
        s.turn("Anna", Phase.MINION).run("Anna: Makarios, The Seducer hunts",
                "Anna: play Truth of a Thousand Lies [SER] with Makarios, The Seducer");
        assertFalse(s.c(makarios).locked, log(s) + DeckRulingsTest.asked(s));
    }

    /** Weigh the Heart [AUS][SER]: a corruption counter on a minion of the target Methuselah after a successful action (ANK 20180515). */
    @Test
    void weighTheHeart() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Makarios, The Seducer", 5);
        int kathy = s.ready("Bob", "Kathy Glens", 5);
        s.hand("Anna", "Weigh the Heart");
        s.turn("Anna", Phase.MINION).run("Anna: Makarios, The Seducer bleeds Bob", "Anna: play Weigh the Heart [AUS][SER]",
                "Anna: Kathy Glens");
        assertEquals(1, s.c(kathy).kinds.getOrDefault("corruption@0", 0), log(s) + DeckRulingsTest.asked(s));
    }

    /** Heidelberg Castle: no equipment moved onto Enkidu, who may not have it (LSJ 19980831). */
    @Test
    void heidelbergNotOntoEnkidu() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Enkidu, The Noah", 5);
        int ayelech = s.ready("Anna", "Ayelech", 5);
        int magnum = s.on("Anna", ".44 Magnum", ayelech);
        s.card("Anna", "Heidelberg Castle, Germany", Zone.IN_PLAY);
        s.turn("Anna", Phase.MASTER).run("Anna: use Heidelberg Castle, Germany", "Anna: Enkidu, The Noah", "Anna: Ayelech");
        assertEquals(ayelech, s.c(magnum).host, log(s) + DeckRulingsTest.asked(s));
        assertFalse(s.asked.stream().flatMap(q -> q.options().stream()).anyMatch(o -> o.label().contains(".44 Magnum")
                && o.label().contains("Enkidu")), DeckRulingsTest.asked(s));
    }

    /** Samuel Haight: no equipment-stealing strike with nothing to steal (RTR 19980928). */
    @Test
    void samuelHaightNothingToSteal() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.card("Anna", "Samuel Haight", Zone.READY);
        s.ready("Bob", "Kathy Glens", 5);
        s.turn("Anna", Phase.MINION).run("Anna: Samuel Haight bleeds Bob", "Bob: Kathy Glens blocks");
        assertTrue(log(s).contains("combat"), log(s));
        assertFalse(offeredLabel(s, "Anna", "steal equipment"), DeckRulingsTest.asked(s));
    }

    /** Michael diCarlo: his long range is set, and nothing sets it again (RTR 19970630). */
    @Test
    void michaelDiCarloSetsTheRange() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Michael diCarlo", 5);
        int kathy = s.ready("Bob", "Kathy Glens", 5);
        s.on("Bob", ".44 Magnum", kathy);
        s.hand("Anna", "Big Game");
        s.turn("Anna", Phase.MINION).run("Anna: Michael diCarlo plays Big Game", "Anna: Bob", "Anna: Kathy Glens",
                "Anna: use Michael diCarlo");
        assertTrue(log(s).contains("range: long"), log(s) + DeckRulingsTest.asked(s));
        assertFalse(offeredLabel(s, "Bob", "optional maneuver"), DeckRulingsTest.asked(s));
    }

    /** Petaniqua: her press only in the press step (PIB 20150121). */
    @Test
    void petaniquaPressStep() {
        Scenario s = Scenario.table("Anna", "Bob");
        int pet = s.g.newCard(201113, s.seat("Anna"), Zone.READY); // the advanced Petaniqua
        s.c(pet).counters = 5;
        s.ready("Bob", "Kathy Glens", 5);
        s.turn("Anna", Phase.MINION).run("Anna: Petaniqua bleeds Bob", "Bob: Kathy Glens blocks");
        List<Question> with = s.asked.stream().filter(q -> q.options().stream().anyMatch(o -> o.label().contains("Petaniqua \"press\"")))
                .toList();
        assertFalse(with.isEmpty(), DeckRulingsTest.asked(s));
        assertTrue(with.stream().allMatch(q -> q.kind().equals("combat.press")), DeckRulingsTest.asked(s));
    }

    /** Concealed Weapon: the weapon is not played, so Louhi has nothing to cancel (ANK 20201229). */
    @Test
    void concealedWeaponNotPlayed() {
        Scenario s = Scenario.table("Anna", "Bob");
        int ayelech = s.ready("Anna", "Ayelech", 5);
        s.ready("Bob", "Louhi", 5);
        s.hand("Anna", "Concealed Weapon", ".44 Magnum");
        s.turn("Anna", Phase.MINION).run("Anna: Ayelech bleeds Bob", "Bob: Louhi blocks", "Anna: play Concealed Weapon",
                "Anna: .44 Magnum");
        assertTrue(s.g.player(0).zone(Zone.ASH_HEAP).stream().anyMatch(i -> s.g.name(i).equals("Concealed Weapon"))
                || log(s).contains("Concealed Weapon"), log(s) + DeckRulingsTest.asked(s));
        assertFalse(offeredLabel(s, "Bob", "Louhi \"cancel\""), DeckRulingsTest.asked(s));
        assertTrue(s.c(ayelech).attached.stream().anyMatch(i -> s.g.name(i).equals(".44 Magnum")), log(s));
    }

    /** Delaying Tactics: no card returned for a referendum called by a card in play (LSJ 20050720: Rumors of Gehenna). */
    @Test
    void delayingTacticsCardInPlay() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Ayelech", 5);
        s.ready("Bob", "Kathy Glens", 5);
        int rumors = s.card("Anna", "Rumors of Gehenna", Zone.IN_PLAY);
        s.hand("Bob", "Delaying Tactics");
        s.turn("Anna", Phase.MINION).run("Anna: Rumors of Gehenna", "Bob: play Delaying Tactics with Kathy Glens");
        assertTrue(log(s).contains("Delaying Tactics"), log(s) + DeckRulingsTest.asked(s));
        assertEquals(Zone.IN_PLAY, s.c(rumors).zone, log(s));
    }

    /** Dis Pater: after it, only "would be successful" cards; Deflection comes before (LSJ 20050422). */
    @Test
    void disPaterLast() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Isabel Giovanni", 5);
        s.ready("Bob", "Ayelech", 5);
        s.card("Anna", "Dis Pater", Zone.IN_PLAY);
        for (int i = 0; i < 7; i++) {
            s.card("Anna", "Deflection", Zone.ASH_HEAP);
        }
        s.hand("Bob", "Deflection");
        int pool = s.g.player(1).pool;
        s.turn("Anna", Phase.MINION).run("Anna: Isabel Giovanni bleeds Bob", "Anna: use Dis Pater");
        assertEquals(pool - 2, s.g.player(1).pool, log(s) + DeckRulingsTest.asked(s));
        int dis = -1;
        int lastDeflection = -1;
        for (int i = 0; i < s.asked.size(); i++) {
            Question q = s.asked.get(i);
            if (q.options().stream().anyMatch(o -> o.label().contains("Dis Pater"))) {
                dis = i;
            }
            if (q.seat() == 1 && q.options().stream().anyMatch(o -> o.label().contains("play Deflection"))) {
                lastDeflection = i;
            }
        }
        assertTrue(dis >= 0 && lastDeflection < dis, DeckRulingsTest.asked(s));
    }

    /** Ferraille: a Methuselah its cost ousts casts no votes with it (LSJ 20081105). */
    @Test
    void ferrailleOusts() {
        Scenario s = Scenario.table("Anna", "Bob", "Carl");
        s.ready("Anna", "Ayelech", 5);
        s.card("Bob", "Ferraille", Zone.IN_PLAY);
        s.g.player(1).pool = 1;
        s.hand("Anna", "Kine Resources Contested");
        s.turn("Anna", Phase.MINION).run("Anna: Ayelech plays Kine Resources Contested", "Anna: 1 point to Carl",
                "Anna: 1 point to Carl", "Anna: 1 point to Carl", "Anna: 1 point to Anna", "Anna: Ayelech: 2 votes for",
                "Bob: use Ferraille");
        assertTrue(s.ousted("Bob"), log(s) + DeckRulingsTest.asked(s));
        assertTrue(log(s).contains("passes"), log(s) + DeckRulingsTest.asked(s));
    }

    /** The Shard lets an ally pay a blood cost it could not (Procurer equips Catacombs, RTR 19980623). */
    @Test
    void shardForAnAlly() {
        Scenario s = Scenario.table("Anna", "Bob");
        int procurer = s.card("Anna", "Procurer", Zone.READY);
        s.c(procurer).counters = 1;
        s.card("Anna", "Shard, London, The", Zone.IN_PLAY);
        s.edge("Anna");
        s.hand("Anna", "Catacombs");
        s.turn("Anna", Phase.MINION).pending();
        assertTrue(s.labels().stream().anyMatch(l -> l.contains("Procurer") && l.contains("Catacombs")), s.labels().toString());
    }

    /** Deviki Prasanta: no Master: Discipline card on a vampire with that Discipline at superior (ANK 20200320). */
    @Test
    void devikiNotOnSuperior() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.card("Anna", "Deviki Prasanta", Zone.READY);
        s.ready("Anna", "Michael diCarlo", 5);
        s.library("Anna", "Celerity");
        s.turn("Anna", Phase.MASTER).run("Anna: use Deviki Prasanta");
        assertTrue(s.g.player(0).zone(Zone.LIBRARY).stream().anyMatch(i -> s.g.name(i).equals("Celerity")), log(s) + DeckRulingsTest.asked(s));
    }

    /** Distant Friend is not burned in a referendum that passes automatically: there is no polling (PIB 20150105). */
    @Test
    void distantFriendNotInAutoPass() {
        Scenario s = Scenario.table("Anna", "Bob", "Carl");
        s.ready("Anna", "Ayelech", 5);
        int kathy = s.ready("Bob", "Kathy Glens", 5);
        int friend = s.card("Bob", "Distant Friend", Zone.IN_PLAY);
        s.c(friend).marked = kathy;
        s.hand("Anna", "Kine Resources Contested");
        s.g.autoPassNext = true;
        s.turn("Anna", Phase.MINION).run("Anna: Ayelech plays Kine Resources Contested", "Anna: 1 point to Carl",
                "Anna: 1 point to Carl", "Anna: 1 point to Carl", "Anna: 1 point to Bob");
        assertTrue(log(s).contains("passes"), log(s));
        assertFalse(offeredLabel(s, "Bob", "Distant Friend"), DeckRulingsTest.asked(s));
    }

    /** Earthshock at long range may target a retainer, its employer's flight aside (LSJ 20060509). */
    @Test
    void earthshockAtARetainer() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Enkidu, The Noah", 8);
        int kathy = s.ready("Bob", "Kathy Glens", 5);
        int spy = s.on("Bob", "Raven Spy", kathy);
        s.c(spy).counters = 1;
        s.hand("Anna", "Earthshock", "Resist Earth's Grasp");
        s.turn("Anna", Phase.MINION).run("Anna: Enkidu, The Noah bleeds Bob", "Bob: Kathy Glens blocks",
                "Anna: pass", "Anna: Resist Earth's Grasp [cel]", "Anna: maneuver", "Anna: strike with Earthshock [pot] at Raven Spy");
        assertTrue(log(s).contains("Raven Spy"), log(s) + DeckRulingsTest.asked(s));
        org.junit.jupiter.api.Assertions.assertNotEquals(Zone.ON_CARD, s.c(spy).zone, log(s));
    }

    /** Groundfighting cancels Thoughts Betrayed [DOM]: no strike cards restricts the anarch's strikes (LSJ 20050224-2). */
    @Test
    void groundfightingThoughtsBetrayed() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Crow", 6);
        s.ready("Bob", "Ayelech", 6);
        s.hand("Anna", "Groundfighting");
        s.hand("Bob", "Thoughts Betrayed");
        s.turn("Anna", Phase.MINION).run("Anna: Crow bleeds Bob", "Bob: Ayelech blocks", "Bob: play Thoughts Betrayed [DOM]",
                "Anna: play Groundfighting");
        assertTrue(log(s).contains("Thoughts Betrayed is cancelled") || log(s).contains("cancels Thoughts Betrayed"), log(s) + DeckRulingsTest.asked(s));
    }

    /** Groundfighting cancels a card barring equipment only when the anarch has a weapon (LSJ 20050221). */
    @Test
    void groundfightingEquipmentWithAWeapon() {
        Scenario with = groundfighting("Terror Frenzy", "Bob: Desiree Narayan, Anarch Historian blocks", "Bob: play Terror Frenzy [ani]");
        assertTrue(offeredLabel(with, "Anna", "Groundfighting \"cancel\""), DeckRulingsTest.asked(with));
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Crow", 6);
        s.ready("Bob", "Desiree Narayan, Anarch Historian", 6);
        s.hand("Anna", "Groundfighting");
        s.hand("Bob", "Terror Frenzy");
        s.turn("Anna", Phase.MINION).run("Anna: Crow bleeds Bob", "Bob: Desiree Narayan, Anarch Historian blocks",
                "Bob: play Terror Frenzy [ani]");
        assertFalse(offeredLabel(s, "Anna", "Groundfighting \"cancel\""), DeckRulingsTest.asked(s));
    }

    /** Projectile shoots with the gun the minion maneuvered with, as its initial strike (LSJ 20050304). */
    @Test
    void projectileWithTheGun() {
        Scenario s = Scenario.table("Anna", "Bob");
        int desiree = s.ready("Anna", "Desiree Narayan, Anarch Historian", 6);
        s.on("Anna", ".44 Magnum", desiree);
        int kathy = s.ready("Bob", "Kathy Glens", 6);
        s.hand("Anna", "Projectile");
        s.turn("Anna", Phase.MINION).run("Anna: Desiree Narayan, Anarch Historian bleeds Bob", "Bob: Kathy Glens blocks",
                "Anna: .44 Magnum", "Anna: strike with Projectile [cel]", "Anna: weapon_strike");
        assertEquals(4, s.c(kathy).counters, log(s) + DeckRulingsTest.asked(s));
    }

    /** Projectile uses no weapon whose strike isn't ranged (LSJ 20050224-3). */
    @Test
    void projectileNotAMeleeWeapon() {
        Scenario s = Scenario.table("Anna", "Bob");
        int desiree = s.ready("Anna", "Desiree Narayan, Anarch Historian", 6);
        s.on("Anna", "Bastard Sword", desiree);
        s.ready("Bob", "Kathy Glens", 6);
        s.hand("Anna", "Projectile");
        s.turn("Anna", Phase.MINION).run("Anna: Desiree Narayan, Anarch Historian bleeds Bob", "Bob: Kathy Glens blocks",
                "Anna: strike with Projectile [cel]");
        assertTrue(log(s).contains("Projectile"), log(s));
        assertFalse(s.asked.stream().flatMap(q -> q.options().stream()).anyMatch(o -> o.label().contains("weapon_strike")),
                DeckRulingsTest.asked(s));
    }

    /** Sudario Refraction: an empty library and a short hand draw the returned cards before the discard (LSJ 20080612-2). */
    @Test
    void sudarioDrawsUpFirst() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Isabel Giovanni", 5);
        s.g.player(0).zone(Zone.LIBRARY).clear();
        s.card("Anna", "Deflection", Zone.ASH_HEAP);
        s.card("Anna", "Bonding", Zone.ASH_HEAP);
        s.card("Anna", "Conditioning", Zone.ASH_HEAP);
        s.hand("Anna", "Sudario Refraction", "Bonding", "Bonding", "Bonding", "Bonding");
        s.g.handRule = true;
        s.turn("Anna", Phase.MINION).run("Anna: Isabel Giovanni plays Sudario Refraction", "Anna: Deflection",
                "Anna: Bonding", "Anna: Conditioning");
        assertEquals(4, s.g.player(0).zone(Zone.HAND).size(), log(s));
        assertEquals(0, s.g.player(0).zone(Zone.LIBRARY).size(), log(s));
    }

    /** Ossian gains life for the blood the opposing vampire mended with, after the presses, above his starting life
     * (RTR 20030519, ANK 20171109). */
    @Test
    void ossianGainsLife() {
        Scenario s = Scenario.table("Anna", "Bob");
        int ossian = s.card("Anna", "Ossian", Zone.READY);
        s.c(ossian).counters = 4;
        int kathy = s.ready("Bob", "Kathy Glens", 6);
        s.turn("Anna", Phase.MINION).run("Anna: Ossian action: enter combat", "Anna: Bob", "Anna: Kathy Glens");
        assertEquals(4, s.c(kathy).counters, log(s));
        assertEquals(5, s.c(ossian).counters, log(s) + DeckRulingsTest.asked(s));
    }

    /** Ossian: any action where the vampire played an Auspex card, his block too (LSJ 20050201). */
    @Test
    void ossianBlocksAnAuspexVampire() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Makarios, The Seducer", 6);
        s.hand("Anna", "Weigh the Heart");
        int ossian = s.card("Bob", "Ossian", Zone.READY);
        s.c(ossian).counters = 4;
        s.turn("Anna", Phase.MINION).run("Anna: Makarios, The Seducer bleeds Bob", "Anna: pass",
                "Anna: play Weigh the Heart [aus][ser]", "Bob: Ossian blocks");
        assertTrue(log(s).contains("blocked by Ossian"), log(s) + DeckRulingsTest.asked(s));
        assertFalse(log(s).contains("Makarios, The Seducer strikes"), log(s));
    }

    /** Ossian: a vampire that blocked him with Auspex may not use a Sniper Rifle's range, its strike being barred (LSJ 20100827). */
    @Test
    void ossianNoSniperRifle() {
        Scenario s = Scenario.table("Anna", "Bob");
        int ossian = s.card("Anna", "Ossian", Zone.READY);
        s.c(ossian).counters = 4;
        int ayelech = s.ready("Bob", "Ayelech", 6);
        s.on("Bob", "Sniper Rifle", ayelech);
        s.hand("Bob", "Eyes of Argus");
        s.turn("Anna", Phase.MINION).run("Anna: Ossian action: enter combat", "Anna: Bob", "Anna: Ayelech", "Bob: Ayelech blocks",
                "Bob: play Eyes of Argus [aus]");
        assertTrue(log(s).contains("blocked by Ayelech"), log(s) + DeckRulingsTest.asked(s));
        assertFalse(offeredLabel(s, "Bob", "Sniper Rifle"), DeckRulingsTest.asked(s));
    }

    /** Follow the Alpha's new combat drops Form of Mist's continuation (LSJ 19980109). */
    @Test
    void followTheAlphaDropsFormOfMist() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Enkidu, The Noah", 8);
        s.ready("Anna", "Bill Butler", 5);
        s.ready("Bob", "Kathy Glens", 6);
        s.hand("Anna", "Form of Mist", "Follow the Alpha");
        s.turn("Anna", Phase.MINION).run("Anna: Enkidu, The Noah bleeds Bob", "Bob: Kathy Glens blocks",
                "Anna: Form of Mist [PRO]", "Anna: yes", "Anna: play Follow the Alpha with Bill Butler");
        assertTrue(log(s).contains("combat: Bill Butler and Kathy Glens"), log(s) + DeckRulingsTest.asked(s));
        assertFalse(log(s).contains("continues as if unblocked"), log(s));
    }

    /** Pack Alpha: the retainer's cost reductions apply (The Shard, RTR 20070707). */
    @Test
    void packAlphaShard() {
        Scenario s = Scenario.table("Anna", "Bob");
        int desiree = s.ready("Anna", "Desiree Narayan, Anarch Historian", 3);
        s.ready("Bob", "Kathy Glens", 6);
        s.card("Anna", "Shard, London, The", Zone.IN_PLAY);
        s.edge("Anna");
        s.hand("Anna", "Pack Alpha", "Raven Spy");
        s.turn("Anna", Phase.MINION).run("Anna: Desiree Narayan, Anarch Historian bleeds Bob", "Bob: Kathy Glens blocks",
                "Anna: play Pack Alpha [ani]", "Anna: Raven Spy", "Anna: use Shard, London, The");
        assertTrue(log(s).contains("Raven Spy costs"), log(s) + DeckRulingsTest.asked(s));
        assertTrue(s.c(desiree).attached.stream().anyMatch(i -> s.g.name(i).equals("Raven Spy")), log(s));
    }

    /** Revelation of Wrath does not count environmental damage (ANK 20200925). */
    @Test
    void revelationOfWrathNotEnvironmental() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Crow", 5);
        s.ready("Bob", "Makarios, The Seducer", 6);
        s.hand("Anna", "Carrion Crows");
        s.hand("Bob", "Revelation of Wrath");
        s.turn("Anna", Phase.MINION).run("Anna: Crow bleeds Bob", "Bob: Makarios, The Seducer blocks", "Anna: play Carrion Crows [ANI]");
        assertTrue(log(s).contains("Carrion Crows"), log(s));
        assertFalse(offeredLabel(s, "Bob", "Revelation of Wrath"), DeckRulingsTest.asked(s));
    }

    /** Weigh the Heart [AUS][SER] is played as the action is announced, before any other action modifier (ANK 20190425). */
    @Test
    void weighTheHeartBeforeModifiers() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Makarios, The Seducer", 5);
        s.ready("Bob", "Kathy Glens", 5);
        s.hand("Anna", "Weigh the Heart");
        try {
            s.turn("Anna", Phase.MINION).run("Anna: Makarios, The Seducer bleeds Bob", "Anna: pass", "Anna: XYZ");
        } catch (AssertionError e) {
            assertTrue(e.getMessage().contains("XYZ"), e.getMessage());
        }
        // passed as the action was announced: later only the regular mode is offered
        assertTrue(offeredLabel(s, "Anna", "Weigh the Heart [aus][ser]"), DeckRulingsTest.asked(s));
        assertFalse(s.labels().stream().anyMatch(l -> l.contains("[AUS][SER]")), s.labels().toString());

    }

    /** Weigh the Heart [AUS][SER]: the action card is replaced first, so the card drawn can be it (ANK 20181208). */
    @Test
    void weighTheHeartAfterTheReplacement() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Makarios, The Seducer", 5);
        s.ready("Bob", "Kathy Glens", 5);
        s.hand("Anna", "Govern the Unaligned");
        s.library("Anna", "Weigh the Heart");
        s.turn("Anna", Phase.MINION).run("Anna: Makarios, The Seducer plays Govern the Unaligned [dom]",
                "Anna: play Weigh the Heart [AUS][SER]");
        assertTrue(log(s).contains("Weigh the Heart"), log(s) + DeckRulingsTest.asked(s));
    }

    /** Enkidu and Lorrie Dunsirn may equip with a location that is no equipment in play (LSJ 20050315). */
    @Test
    void enkiduAndLorrieEquipALocation() {
        for (String v : List.of("Enkidu, The Noah", "Lorrie Dunsirn")) {
            Scenario s = Scenario.table("Anna", "Bob");
            s.ready("Anna", v, 6);
            s.hand("Anna", "Catacombs");
            s.turn("Anna", Phase.MINION).pending();
            assertTrue(s.labels().stream().anyMatch(l -> l.contains(v) && l.contains("Catacombs")), v + ": " + s.labels());
        }
    }

    /** Jane Sims: a card of two types costs her as the type it is played as (PIB 20150924-2). */
    @Test
    void janeSimsPlayedAsCombat() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Ayelech", 5);
        int jane = s.ready("Bob", "Jane Sims", 1);
        s.hand("Bob", "Plasmic Form");
        s.turn("Anna", Phase.MINION).run("Anna: Ayelech bleeds Bob", "Bob: Jane Sims blocks", "Bob: strike with Plasmic Form [VIC]");
        assertTrue(log(s).contains("Plasmic Form"), log(s) + DeckRulingsTest.asked(s));
        assertEquals(0, s.c(jane).counters, log(s));
    }

    private static int mergedKemintiri(Scenario s, String player) {
        int k = s.g.newCard(200770, s.seat(player), Zone.READY);
        int base = s.g.newCard(200769, s.seat(player), Zone.UNCONTROLLED);
        s.g.merge(k, base);
        s.c(k).counters = 8;
        return k;
    }

    /** Kemintiri [MERGED] plays minion cards only: no master card requiring a justicar (LSJ 20050721). */
    @Test
    void kemintiriNoMasterCards() {
        Scenario s = Scenario.table("Anna", "Bob");
        mergedKemintiri(s, "Anna");
        s.hand("Anna", "Absolution of the Diabolist");
        s.turn("Anna", Phase.MASTER).pending();
        assertFalse(s.labels().stream().anyMatch(l -> l.contains("Absolution")), s.labels().toString());
    }

    /** Kemintiri [MERGED] calls Anathema as a justicar, so a Camarilla one (LSJ 20050128), even under Fall of the
     * Camarilla (G00070, ANK 20230503), and casts only her own 3 votes, not a justicar's (G00069, ANK 20231221). */
    @Test
    void kemintiriAnathema() {
        Scenario s = Scenario.table("Anna", "Bob");
        int k = mergedKemintiri(s, "Anna");
        s.ready("Bob", "Kathy Glens", 5);
        s.card("Bob", "Fall of the Camarilla", Zone.IN_PLAY);
        s.hand("Anna", "Anathema");
        s.turn("Anna", Phase.MINION).run("Anna: Kemintiri plays Anathema", "Anna: Kathy Glens", "Anna: Kemintiri: 3 votes for",
                "Anna: Anathema: 1 vote for");
        assertTrue(log(s).contains("Anathema"), log(s) + DeckRulingsTest.asked(s));
        assertTrue(log(s).contains("passes, 4 to 0"), log(s) + DeckRulingsTest.asked(s));
        // a justicar for that card only (G00073)
        assertNotEquals("justicar", s.g.title(k), log(s));
    }

    /** Mata Hari plays Hand Intervention as a titled Sabbat vampire (LSJ 20050526). */
    @Test
    void mataHariHandIntervention() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Mata Hari", 5);
        s.ready("Bob", "Kathy Glens", 5);
        s.hand("Anna", "Hand Intervention");
        s.turn("Anna", Phase.MINION).pending();
        assertTrue(s.labels().stream().anyMatch(l -> l.contains("Mata Hari plays Hand Intervention")), s.labels().toString());
    }

    /** Mata Hari's burn options: a card she could play as any clan, which no vampire of yours meets in play (LSJ 20050225). */
    @Test
    void mataHariBurnOption() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Mata Hari", 5);
        s.hand("Anna", "Tremere Convocation");
        s.turn("Anna", Phase.UNLOCK).pending();
        assertTrue(s.labels().stream().anyMatch(l -> l.contains("Tremere Convocation")), DeckRulingsTest.asked(s) + s.labels());
    }

    /** Mata Hari and Call the Great Beast: below capacity 11 the card goes on her with her capacity in counters, and she
     * can't add more (ANK 20180723). */
    @Test
    void mataHariCallTheGreatBeast() {
        Scenario s = Scenario.table("Anna", "Bob");
        int mata = s.ready("Anna", "Mata Hari", 5);
        s.hand("Anna", "Call the Great Beast");
        s.turn("Anna", Phase.MINION).run("Anna: Mata Hari plays Call the Great Beast");
        int beast = s.c(mata).attached.stream().filter(i -> s.g.name(i).equals("Call the Great Beast")).findFirst().orElse(-1);
        assertTrue(beast >= 0, log(s) + DeckRulingsTest.asked(s));
        assertEquals(7, s.c(beast).kinds.getOrDefault("ritual", 0), log(s));
        Scenario t = Scenario.table("Anna", "Bob");
        int mata2 = t.ready("Anna", "Mata Hari", 5);
        int beast2 = t.on("Anna", "Call the Great Beast", mata2);
        t.c(beast2).kinds.put("ritual", 7);
        t.turn("Anna", Phase.MINION).pending();
        assertFalse(t.labels().stream().anyMatch(l -> l.contains("Call the Great Beast")), t.labels().toString());
    }

    /** Neferu can't make an abstaining vampire vote: its votes are only bound to go her way if it casts them (ANK 20190731). */
    @Test
    void neferuNoForcedVote() {
        Scenario s = Scenario.table("Anna", "Bob");
        int neferu = s.ready("Anna", "Neferu", 5);
        int ayelech = s.ready("Bob", "Ayelech", 5);
        s.c(ayelech).kinds.put("corruption@0", 1);
        s.hand("Anna", "Kine Resources Contested");
        s.turn("Anna", Phase.MINION).run("Anna: Neferu plays Kine Resources Contested", "Anna: 1 point to Bob",
                "Anna: 1 point to Bob", "Anna: 1 point to Bob", "Anna: 1 point to Anna", "Anna: use Neferu", "Anna: Ayelech",
                "Anna: votes for");
        assertTrue(log(s).contains("Ayelech may only vote for"), log(s) + DeckRulingsTest.asked(s));
        assertFalse(log(s).contains("Ayelech casts") || log(s).contains("Ayelech votes"), log(s));
        assertNotNull(neferu);
    }

    /** Petaniqua's damage before range is environmental: Nephandus does not reduce it (RTR 19970630). */
    @Test
    void petaniquaDamageEnvironmental() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Petaniqua", 8);
        int neph = s.ready("Bob", "Nephandus", 0);
        s.c(neph).counters = 6;
        s.turn("Anna", Phase.MINION).run("Anna: Petaniqua bleeds Bob", "Bob: Nephandus blocks", "Bob: hand strike",
                "Bob: use an optional press");
        assertTrue(log(s).contains("Nephandus takes 2"), log(s) + DeckRulingsTest.asked(s));
    }

    /** Petaniqua and Tariq [MERGED]: merged onto the base made Anarch, they are Independent (ANK 20180524, ANK 20180523). */
    @Test
    void mergedSectWins() {
        for (int[] ids : new int[][]{{201112, 201113}, {201344, 201345}}) {
            Scenario s = Scenario.table("Anna", "Bob");
            int base = s.g.newCard(ids[0], s.seat("Anna"), Zone.READY);
            s.c(base).counters = 3;
            s.c(base).sect = "Anarch";
            int adv = s.g.newCard(ids[1], s.seat("Anna"), Zone.UNCONTROLLED);
            s.g.merge(base, adv);
            assertEquals("Independent", s.g.sect(base), s.g.name(base));
        }
    }

    /** Phillipe Rigaud unlocked after a diablerie must attempt another while one is possible (ANK 20211010). */
    @Test
    void phillipeDiablerisesAgain() {
        Scenario s = Scenario.table("Anna", "Bob");
        int phillipe = s.ready("Anna", "Phillipe Rigaud", 3);
        s.torpor("Bob", "Arika", 1);
        s.torpor("Bob", "Enkidu, The Noah", 1);
        s.turn("Anna", Phase.MINION).run("Anna: Phillipe Rigaud diablerises Arika");
        s.c(phillipe).locked = false;
        s.turn("Anna", Phase.MINION).pending();
        assertTrue(s.labels().stream().filter(l -> l.startsWith("Phillipe Rigaud")).allMatch(l -> l.contains("diablerises Enkidu")),
                s.labels().toString());
    }

    /** Sonja Blue blocking as an ally may play cards requiring Disciplines (LSJ 20050224-1). */
    @Test
    void sonjaBluePlaysDisciplineCards() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Ayelech", 5);
        s.ready("Bob", "Sonja Blue", 5);
        s.hand("Bob", "Torn Signpost");
        s.turn("Anna", Phase.MINION).run("Anna: Ayelech bleeds Bob", "Bob: Sonja Blue blocks");
        assertTrue(log(s).contains("blocked by Sonja Blue"), log(s));
        assertTrue(s.asked.stream().flatMap(q -> q.options().stream()).anyMatch(o -> o.label().contains("Torn Signpost")),
                DeckRulingsTest.asked(s));
    }

    /** Sonja Blue: the copy that contests her gives its 4 pool, and the old one is removed from the game (LSJ 20050603). */
    @Test
    void sonjaBlueContest() {
        Scenario s = Scenario.table("Anna", "Bob");
        int old = s.ready("Bob", "Sonja Blue", 5);
        int sonja = s.card("Anna", "Sonja Blue", Zone.UNCONTROLLED);
        s.c(sonja).counters = 8;
        s.pool("Anna", 10);
        s.turn("Anna", Phase.INFLUENCE).run("Anna: move Sonja Blue to the ready region");
        assertEquals(14, s.g.player(0).pool(), log(s) + DeckRulingsTest.asked(s));
        assertEquals(Zone.REMOVED, s.c(old).zone, log(s));
        assertEquals(Zone.CONTESTED, s.c(sonja).zone, log(s));
    }

    /** Suppressing Fire: several copies, by different minions, on one action (ANK 20200515). */
    @Test
    void suppressingFireByTwoMinions() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Ayelech", 5);
        int amber = s.ready("Anna", "Amber", 5);
        int crow = s.ready("Anna", "Crow", 5);
        s.on("Anna", ".44 Magnum", amber);
        s.on("Anna", ".44 Magnum", crow);
        int kathy = s.ready("Bob", "Kathy Glens", 5);
        s.on("Bob", ".44 Magnum", kathy);
        s.on("Bob", "Raven Spy", kathy);
        s.on("Bob", "Raven Spy", kathy);
        s.hand("Anna", "Suppressing Fire", "Suppressing Fire");
        s.turn("Anna", Phase.MINION).run("Anna: Ayelech bleeds Bob", "Bob: Kathy Glens blocks",
                "Anna: play Suppressing Fire with Amber", "Anna: play Suppressing Fire with Crow");
        assertEquals(2, s.g.player(0).zone(Zone.ASH_HEAP).stream().filter(i -> s.g.name(i).equals("Suppressing Fire")).count()
                + s.g.player(0).zone(Zone.SET_ASIDE).stream().filter(i -> s.g.name(i).equals("Suppressing Fire")).count(), log(s));
    }

    /** Lorrie Dunsirn's press and additional strike are mandatory (LSJ 20051016, LSJ 20051017). */
    @Test
    void lorrieMandatory() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Lorrie Dunsirn", 6);
        s.ready("Bob", "Kathy Glens", 8);
        s.turn("Anna", Phase.MINION).run("Anna: Lorrie Dunsirn bleeds Bob", "Bob: Kathy Glens blocks");
        assertTrue(log(s).contains("round 2") || log(s).contains("presses"), log(s) + DeckRulingsTest.asked(s));
        assertTrue(log(s).contains("additional strike"), log(s));
    }

    /** Groundfighting doesn't cancel a card restricting Disciplines (Withering [THN], LSJ 20050221). */
    @Test
    void groundfightingNotAgainstWithering() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Crow", 6);
        s.ready("Bob", "Angel Chavarria", 6);
        s.hand("Anna", "Groundfighting");
        s.hand("Bob", "Withering");
        s.turn("Anna", Phase.MINION).run("Anna: Crow bleeds Bob", "Bob: Angel Chavarria blocks", "Bob: strike with Withering [THN]");
        assertTrue(log(s).contains("Withering"), log(s) + DeckRulingsTest.asked(s));
        assertFalse(offeredLabel(s, "Anna", "Groundfighting \"cancel\""), DeckRulingsTest.asked(s));
    }
}
