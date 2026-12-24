package com.github.enerccio.vtes.engine;

import org.junit.jupiter.api.Test;

import java.util.List;

import static com.github.enerccio.vtes.engine.DeckRulingsTest.asked;
import static com.github.enerccio.vtes.engine.DeckRulingsTest.log;
import static com.github.enerccio.vtes.engine.DeckRulingsTest.offered;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Scenarios for rulings that waited for a card, now that every card is scripted. */
class OpenRulingsTest {

    static java.util.List<Integer> named(Scenario s, String name, Zone zone) {
        var out = new java.util.ArrayList<Integer>();
        for (int i = 0; i < s.g.cards.size(); i++) {
            if (s.g.name(i).equals(name) && s.c(i).zone == zone) {
                out.add(i);
            }
        }
        return out;
    }

    static long offeredCount(Scenario s, String player, String label) {
        return s.asked.stream().filter(q -> q.seat() == s.seat(player))
                .filter(q -> q.options().stream().anyMatch(o -> o.label().contains(label))).count();
    }

    /** Night Terrors [OBF][PRE]: its strike is given again when its vampire blocks a second time (LSJ 20010814-2). */
    @Test
    void nightTerrorsAgainAfterASecondBlock() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Indira", 3);
        s.hand("Anna", "Form of Mist");
        s.ready("Bob", "Noluthando", 8);
        s.hand("Bob", "Night Terrors", "Wake with Evening's Freshness", "Spirit's Touch");
        s.turn("Anna", Phase.MINION).run("Anna: Indira hunts", "Bob: play Night Terrors [OBF][PRE]", "Bob: Noluthando blocks",
                "Anna: strike with Form of Mist [PRO]", "Bob: hand strike", "Anna: yes",
                "Bob: play Wake with Evening's Freshness", "Bob: Noluthando blocks", "Bob: play Spirit's Touch [aus]");
        assertEquals(2, s.g.log.stream().filter(l -> l.startsWith("Indira is blocked by Noluthando")).count(), log(s));
        assertEquals(2, offeredCount(s, "Bob", "Night Terrors: combat ends"), asked(s));
    }

    /** Smoke and Mirrors [chi]: its maneuver is given again on a second block (LSJ 20010814-2). */
    @Test
    void smokeAndMirrorsAgainAfterASecondBlock() {
        Scenario s = Scenario.table("Anna", "Bob");
        int d = s.ready("Anna", "Danielle Diron", 6);
        s.c(d).sect = "Anarch";
        s.hand("Anna", "Smoke and Mirrors", "Form of Mist");
        s.ready("Bob", "Hafthor Thorsteinsson", 7);
        s.ready("Bob", "Noluthando", 8);
        s.hand("Bob", "Eyes of Argus");
        s.turn("Anna", Phase.MINION).run("Anna: Danielle Diron bleeds Bob", "Bob: Hafthor Thorsteinsson blocks",
                "Anna: play Smoke and Mirrors [chi]", "Anna: strike with Form of Mist [PRO]", "Anna: yes",
                "Bob: Noluthando blocks", "Bob: play Eyes of Argus [aus]");
        assertTrue(log(s).contains("Danielle Diron is blocked by Noluthando"), log(s));
        assertEquals(2, offeredCount(s, "Anna", "optional maneuver"), asked(s));
    }

    /** A Hedonism [pre] table: Anna's acting vampire, Massimo Falconi on the Path of Cathari with Hedonism, Bob's two blockers. */
    static Scenario hedonism(String acting, int blood) {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", acting, blood);
        int m = s.ready("Anna", "Massimo Falconi", 4);
        s.c(m).sect = "Sabbat";
        s.c(m).path = "Cathari";
        s.hand("Anna", "Hedonism");
        s.ready("Bob", "Ayelech", 7);
        s.ready("Bob", "Trevon Parker", 6);
        return s;
    }

    /** Hedonism [pre]: its combat does not occur if the action ends prematurely (LSJ 20090826). */
    @Test
    void hedonismNoCombatWhenTheActionEnds() {
        Scenario s = hedonism("Anvil", 6);
        s.hand("Anna", "Tangle Atropos' Hand");
        s.turn("Anna", Phase.MINION).run("Anna: Anvil bleeds Bob", "Bob: Ayelech blocks",
                "Anna: play Hedonism [pre] with Massimo Falconi", "Bob: Trevon Parker blocks", "Anna: play Tangle Atropos' Hand [pot]");
        assertTrue(log(s).contains("Tangle Atropos' Hand"), log(s));
        assertFalse(log(s).contains("combat: Massimo Falconi"), log(s));
    }

    /** Hedonism [pre]: its combat is still part of the action, so Heidelberg Castle is not used between the combats (ANK 20170918-2). */
    @Test
    void hedonismNoHeidelbergBetweenCombats() {
        Scenario s = hedonism("Tamoszius", 5);
        s.card("Anna", "Heidelberg Castle, Germany", Zone.READY);
        s.hand("Anna", "Dodge", "Dodge");
        s.hand("Bob", "Dodge", "Dodge");
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius bleeds Bob", "Bob: Ayelech blocks",
                "Anna: play Hedonism [pre] with Massimo Falconi", "Bob: Trevon Parker blocks");
        assertTrue(log(s).contains("combat: Massimo Falconi and Ayelech"), log(s));
        int first = -1;
        int last = -1;
        for (int i = 0; i < s.asked.size(); i++) {
            if (s.asked.get(i).kind().startsWith("combat")) {
                last = i;
                first = first < 0 ? i : first;
            }
        }
        for (int i = first; i <= last; i++) {
            assertFalse(s.asked.get(i).options().stream().anyMatch(o -> o.label().contains("Heidelberg")), asked(s));
        }
        assertEquals(4, last - first + 1, "both combats' strikes: " + asked(s));
    }

    /** Hedonism [pre]: the slave rule may still be used on a block after Hedonism queued its combat (ANK 20251103). */
    @Test
    void hedonismThenTheSlaveRule() {
        Scenario s = hedonism("Ayelech", 3);
        int saxum = s.ready("Anna", "Saxum, Master of Slaves", 4);
        s.turn("Anna", Phase.MINION).run("Anna: Ayelech bleeds Bob", "Bob: Ayelech blocks",
                "Anna: play Hedonism [pre] with Massimo Falconi", "Bob: Trevon Parker blocks", "Anna: slave");
        assertTrue(s.c(saxum).locked, log(s));
        assertTrue(log(s).contains("combat: Saxum, Master of Slaves and Trevon Parker"), log(s));
        assertTrue(log(s).contains("combat: Massimo Falconi and Ayelech"), log(s));
    }

    /** Hedonism [pre]: Hidden Lurker is not used after a later block's combat, nor after the queued one (ANK 20250613). */
    @Test
    void hedonismNoHiddenLurker() {
        Scenario s = hedonism("Tamoszius", 5);
        s.ready("Anna", "Isouda de Blaise", 7);
        s.hand("Anna", "Hidden Lurker");
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius bleeds Bob", "Bob: Ayelech blocks",
                "Anna: play Hedonism [pre] with Massimo Falconi", "Bob: Trevon Parker blocks");
        assertTrue(log(s).contains("combat: Massimo Falconi and Ayelech"), log(s));
        assertFalse(offered(s, "Anna", "Hidden Lurker"), asked(s));

        Scenario t = Scenario.table("Anna", "Bob");
        t.ready("Anna", "Tamoszius", 5);
        t.ready("Anna", "Isouda de Blaise", 7);
        t.hand("Anna", "Hidden Lurker");
        t.ready("Bob", "Trevon Parker", 6);
        t.turn("Anna", Phase.MINION).run("Anna: Tamoszius bleeds Bob", "Bob: Trevon Parker blocks");
        assertTrue(offered(t, "Anna", "Hidden Lurker"), asked(t));
    }

    /** Fast Reaction and Follow the Alpha start no combat while Hedonism's waits: only one combat may be queued (RTR 20020501). */
    @Test
    void noSecondQueuedCombatAfterHedonism() {
        Scenario s = hedonism("Tamoszius", 5);
        s.ready("Bob", "Devin Bisley", 5);
        s.hand("Bob", "Fast Reaction");
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius bleeds Bob", "Bob: Ayelech blocks",
                "Anna: play Hedonism [pre] with Massimo Falconi", "Bob: Trevon Parker blocks");
        assertFalse(offered(s, "Bob", "Fast Reaction"), asked(s));

        Scenario t = hedonism("Bill Butler", 3);
        t.ready("Anna", "Jesús Alcalá", 2);
        t.hand("Anna", "Follow the Alpha");
        t.turn("Anna", Phase.MINION).run("Anna: Bill Butler bleeds Bob", "Bob: Ayelech blocks",
                "Anna: play Hedonism [pre] with Massimo Falconi", "Bob: Trevon Parker blocks");
        assertFalse(offered(t, "Anna", "Follow the Alpha"), asked(t));

        Scenario u = Scenario.table("Anna", "Bob");
        u.ready("Anna", "Bill Butler", 3);
        u.ready("Anna", "Jesús Alcalá", 2);
        u.hand("Anna", "Follow the Alpha");
        u.ready("Bob", "Trevon Parker", 6);
        u.ready("Bob", "Devin Bisley", 5);
        u.hand("Bob", "Fast Reaction");
        u.turn("Anna", Phase.MINION).run("Anna: Bill Butler bleeds Bob", "Bob: Trevon Parker blocks");
        assertTrue(offered(u, "Anna", "Follow the Alpha"), asked(u));
        assertTrue(offered(u, "Bob", "Fast Reaction"), asked(u));
    }

    /** Pocket Out of Time [TEM] starts no new combat while Hedonism's waits (RTR 20020501). */
    @Test
    void pocketOutOfTimeNotWithAQueuedCombat() {
        Scenario s = hedonism("Ibn Khaldun, Scholar", 7);
        s.hand("Anna", "Pocket Out of Time");
        s.turn("Anna", Phase.MINION).run("Anna: Ibn Khaldun, Scholar bleeds Bob", "Bob: Ayelech blocks",
                "Anna: play Hedonism [pre] with Massimo Falconi", "Bob: Trevon Parker blocks");
        assertFalse(offered(s, "Anna", "Pocket Out of Time [TEM]"), asked(s));

        Scenario t = Scenario.table("Anna", "Bob");
        t.ready("Anna", "Ibn Khaldun, Scholar", 7);
        t.hand("Anna", "Pocket Out of Time");
        t.ready("Bob", "Trevon Parker", 6);
        t.turn("Anna", Phase.MINION).run("Anna: Ibn Khaldun, Scholar bleeds Bob", "Bob: Trevon Parker blocks");
        assertTrue(offered(t, "Anna", "Pocket Out of Time [TEM]"), asked(t));
    }

    /** WMRH Talk Radio: a block made before it was used doesn't count, after Form of Mist continued the action (ANK 20230319). */
    @Test
    void wmrhIgnoresAnEarlierBlock() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Indira", 3);
        s.hand("Anna", "Form of Mist");
        s.ready("Bob", "Devin Bisley", 5);
        s.ready("Bob", "Trevon Parker", 6);
        s.card("Bob", "WMRH Talk Radio", Zone.READY);
        s.turn("Anna", Phase.MINION).run("Anna: Indira bleeds Bob", "Bob: Devin Bisley blocks",
                "Anna: strike with Form of Mist [PRO]", "Anna: yes", "Bob: Trevon Parker blocks", "Bob: use WMRH Talk Radio", "Bob: Devin Bisley");
        assertTrue(log(s).contains("WMRH"), log(s));
        assertEquals(28, s.pool("Bob"), "1 for the bleed, 1 for the radio: " + log(s));
    }

    /** Henry Taylor: a card of two types played as an action modifier is not a combat card he played (LSJ 20031221). */
    @Test
    void henryTaylorOnlyCombatCards() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Henry Taylor", 6);
        s.hand("Anna", "Rapid Change");
        s.ready("Bob", "Hafthor Thorsteinsson", 7);
        s.turn("Anna", Phase.MINION).run("Anna: Henry Taylor hunts", "Bob: Hafthor Thorsteinsson blocks", "Anna: play Rapid Change [pro]", "Anna: yes");
        assertTrue(log(s).contains("Rapid Change"), log(s));
        assertTrue(s.g.players.get(s.seat("Anna")).zone(Zone.ASH_HEAP).stream().anyMatch(c -> s.g.name(c).equals("Rapid Change")), log(s));

        Scenario t = Scenario.table("Anna", "Bob");
        t.ready("Anna", "Henry Taylor", 6);
        t.hand("Anna", "Dodge");
        t.ready("Bob", "Hafthor Thorsteinsson", 7);
        t.turn("Anna", Phase.MINION).run("Anna: Henry Taylor bleeds Bob", "Bob: Hafthor Thorsteinsson blocks", "Anna: strike with Dodge",
                "Anna: yes", "Anna: Dodge");
        assertTrue(t.g.players.get(t.seat("Anna")).zone(Zone.LIBRARY).stream().anyMatch(c -> t.g.name(c).equals("Dodge")), log(t));
    }

    /** Curse of Nitocris moves only when a Methuselah who doesn't have the Edge gets it (LSJ 19971006). */
    @Test
    void curseOfNitocrisNotWhenTheEdgeStays() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Tamoszius", 5);
        s.edge("Anna");
        int curse = s.card("Anna", "Curse of Nitocris", Zone.READY);
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius bleeds Bob");
        assertEquals("Anna", s.edge(), log(s));
        assertEquals(s.seat("Anna"), s.g.controller(curse), log(s));
        assertFalse(s.asked.stream().anyMatch(q -> q.kind().contains("choose") && q.options().stream().anyMatch(o -> o.label().equals("Bob"))), asked(s));
    }

    /** Rastacourere doesn't touch the prisci sub-referendum: the priscus keeps its ballot (LSJ 20041202). */
    @Test
    void rastacourereKeepsTheBallot() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Tamoszius", 3);
        int k = s.ready("Bob", "Kendrick", 3);
        s.on("Bob", "Rastacourere", k);
        s.hand("Anna", "Kine Resources Contested");
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius plays Kine Resources Contested",
                "Anna: 1 point to Bob", "Anna: 1 point to Bob", "Anna: 1 point to Bob", "Anna: 1 point to Anna",
                "Anna: Kine Resources Contested: 1 vote for", "Bob: Kendrick: 1 ballot against");
        assertTrue(s.g.log().contains("the prisci block casts 3 votes against, 1 ballots to 0"), log(s));
    }

    /** Vampiric Disease: the unlock and its blood come before the unlock phase's other effects (ANK 20180702). */
    @Test
    void vampiricDiseaseBeforeTheUnlockEffects() {
        Scenario s = Scenario.table("Anna", "Bob");
        int d = s.ready("Anna", "Danielle Diron", 1);
        s.c(d).locked = true;
        s.c(d).kinds.put("disease", 1);
        s.card("Anna", "Vampiric Disease", Zone.READY);
        s.turn("Anna", Phase.UNLOCK).run();
        assertEquals(2, s.c(d).counters, "the blood burned, then Danielle's 2 for having none: " + log(s));
    }

    /** Vampiric Disease: unlocking a vampire that is unlocked already burns nothing (ANK 20170227). */
    @Test
    void vampiricDiseaseNotOnAnUnlockedVampire() {
        Scenario s = Scenario.table("Anna", "Bob");
        int t = s.ready("Anna", "Tamoszius", 3);
        s.c(t).kinds.put("disease", 1);
        s.card("Anna", "Vampiric Disease", Zone.READY);
        s.turn("Anna", Phase.UNLOCK).run();
        assertEquals(3, s.c(t).counters, log(s));
    }

    /** Vampiric Disease: any unlock burns the blood, Freak Drive's too (ANK 20221210-2). */
    @Test
    void vampiricDiseaseWithFreakDrive() {
        Scenario s = Scenario.table("Anna", "Bob");
        int t = s.ready("Anna", "Arika", 6);
        s.c(t).kinds.put("disease", 1);
        s.card("Anna", "Vampiric Disease", Zone.READY);
        s.hand("Anna", "Freak Drive");
        s.turn("Anna", Phase.MINION).run("Anna: Arika bleeds Bob", "Anna: play Freak Drive [for]");
        assertFalse(s.c(t).locked, log(s));
        assertEquals(4, s.c(t).counters, "1 for Freak Drive, 1 for the disease: " + log(s));
    }

    /** Vampiric Disease: the counter comes after range, even against a dodge; not if the range step is skipped (ANK 20210422). */
    @Test
    void vampiricDiseaseAfterRange() {
        Scenario s = Scenario.table("Anna", "Bob");
        int t = s.ready("Anna", "Tamoszius", 3);
        s.c(t).kinds.put("disease", 1);
        s.card("Anna", "Vampiric Disease", Zone.READY);
        int k = s.ready("Bob", "Kathy Glens", 3);
        s.hand("Bob", "Dodge");
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius bleeds Bob", "Bob: Kathy Glens blocks", "Bob: strike with Dodge");
        assertEquals(1, s.c(k).kinds.getOrDefault("disease", 0), log(s));

        Scenario u = Scenario.table("Anna", "Bob");
        int v = u.ready("Anna", "Tamoszius", 3);
        u.c(v).kinds.put("disease", 1);
        u.card("Anna", "Vampiric Disease", Zone.READY);
        int c = u.ready("Bob", "Gitane St. Claire", 7);
        u.hand("Bob", "Alpha Glint");
        u.turn("Anna", Phase.MINION).run("Anna: Tamoszius bleeds Bob", "Bob: Gitane St. Claire blocks", "Bob: play Alpha Glint [ANI][FOR]");
        assertTrue(log(u).contains("combat ends"), log(u));
        assertEquals(0, u.c(c).kinds.getOrDefault("disease", 0), log(u));
    }

    /** Betrayer adds up: two Betrayers on one Methuselah cost 1 pool each in their unlock phase (RTR 19941109). */
    @Test
    void twoBetrayers() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Tamoszius", 3);
        s.uncontrolled("Anna", "Kathy Glens", 0);
        s.ready("Bob", "Kathy Glens", 3);
        s.hand("Anna", "Betrayer", "Betrayer");
        s.turn("Anna", Phase.MASTER).run("Anna: play Betrayer", "Anna: Bob", "Anna: Kathy Glens");
        s.turn("Anna", Phase.MASTER, 3).run("Anna: play Betrayer", "Anna: Bob", "Anna: Kathy Glens");
        assertEquals(2, named(s, "Betrayer", Zone.IN_PLAY).size(), log(s));
        int pool = s.pool("Bob");
        s.turn("Bob", Phase.UNLOCK, 5).run("Bob: no", "Bob: no");
        assertEquals(pool - 2, s.pool("Bob"), log(s));
    }

    /** Betrayer: with two uncontrolled vampires the other Methuselah controls, only one is chosen (LSJ 19990419). */
    @Test
    void betrayerChoosesOne() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Tamoszius", 3);
        s.uncontrolled("Anna", "Kathy Glens", 0);
        s.uncontrolled("Anna", "Lauren", 0);
        s.ready("Bob", "Kathy Glens", 3);
        s.ready("Bob", "Lauren", 3);
        s.hand("Anna", "Betrayer");
        s.turn("Anna", Phase.MASTER).run("Anna: play Betrayer", "Anna: Bob", "Anna: Lauren");
        int b = named(s, "Betrayer", Zone.IN_PLAY).getFirst();
        assertEquals("Lauren", s.g.name(s.c(b).marked), log(s));
    }

    /** Business Pressure is used only in polling, not before the terms are set (RTR 20040501). */
    @Test
    void businessPressureOnlyInPolling() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Tamoszius", 3);
        s.ready("Bob", "Kathy Glens", 3);
        s.hand("Anna", "Kine Resources Contested", "Business Pressure");
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius plays Kine Resources Contested",
                "Anna: 1 point to Bob", "Anna: 1 point to Bob", "Anna: 1 point to Bob", "Anna: 1 point to Anna");
        for (var q : s.asked) {
            if (q.options().stream().anyMatch(o -> o.label().contains("Business Pressure"))) {
                assertTrue(q.kind().contains("poll") || q.kind().contains("referendum"), q.kind() + " " + asked(s));
            }
        }
        assertTrue(offered(s, "Anna", "Business Pressure"), asked(s));
    }

    /** Jar of Skin Eaters requires a Tremere or a Tremere antitribu, either one (ANK 20190203). */
    @Test
    void jarOfSkinEatersForATremereAntitribu() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Bryan Van Duesen", 7);
        s.hand("Anna", "Jar of Skin Eaters");
        s.turn("Anna", Phase.MINION);
        assertTrue(s.labels().stream().anyMatch(l -> l.contains("Jar of Skin Eaters")), s.labels().toString());
    }

    /** Mind of the Wilds: the blocker can't use a strike: combat ends for the whole action, not only the first round (LSJ 20100308). */
    @Test
    void mindOfTheWildsAllTheAction() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Caliban", 6);
        s.hand("Anna", "Mind of the Wilds", "Telepathic Tracking");
        s.ready("Bob", "Klaus Konrecht", 8);
        s.hand("Bob", "Majesty", "Dodge");
        s.turn("Anna", Phase.MINION).run("Anna: Caliban bleeds Bob", "Anna: play Mind of the Wilds [ani][aus]", "Bob: Klaus Konrecht blocks",
                "Anna: pass", "Bob: hand strike", "Anna: pass", "Anna: play Telepathic Tracking [AUS] with Caliban", "Bob: hand strike");
        assertTrue(s.g.log().stream().anyMatch(l -> l.contains("round 2 instead of the end of combat")), log(s) + asked(s));
        long strikes = s.asked.stream().filter(q -> q.seat() == s.seat("Bob") && q.kind().equals("combat.strike")).count();
        assertEquals(2, strikes, asked(s));
        assertFalse(offered(s, "Bob", "Majesty"), asked(s));
    }

    /** Arishat's abstain reaches a priscus's ballots too (LSJ 19971001, LSJ 20100311). */
    @Test
    void arishatCancelsABallot() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Tamoszius", 3);
        s.ready("Anna", "Arishat", 3);
        s.ready("Bob", "Kendrick", 3);
        s.hand("Anna", "Kine Resources Contested");
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius plays Kine Resources Contested",
                "Anna: 1 point to Bob", "Anna: 1 point to Bob", "Anna: 1 point to Bob", "Anna: 1 point to Anna",
                "Anna: Kine Resources Contested: 1 vote for", "Bob: Kendrick: 1 ballot against", "Anna: use Arishat", "Anna: Kendrick");
        assertFalse(s.g.log().contains("the prisci block casts 3 votes against, 1 ballots to 0"), log(s));
        assertTrue(log(s).contains("passes"), log(s) + asked(s));
    }

    /** Dagger: a second Dagger after an equip action from hand, and after Gift of Bellona [VAL] equips it once blocked (LSJ 20100421). */
    @Test
    void daggerFetchesASecondDagger() {
        Scenario s = Scenario.table("Anna", "Bob");
        int a = s.ready("Anna", "Ariel", 6);
        s.hand("Anna", "Dagger", "Dagger");
        s.turn("Anna", Phase.MINION).run("Anna: Ariel equips with Dagger", "Anna: yes", "Anna: from hand", "Anna: Dagger");
        assertEquals(2, s.c(a).attached.stream().filter(c -> s.g.name(c).equals("Dagger")).count(), log(s) + asked(s));

        Scenario t = Scenario.table("Anna", "Bob");
        int b = t.ready("Anna", "Ariel", 6);
        t.hand("Anna", "Dagger", "Dagger", "Gift of Bellona");
        t.ready("Bob", "Hafthor Thorsteinsson", 7);
        t.turn("Anna", Phase.MINION).run("Anna: Ariel equips with Dagger", "Bob: Hafthor Thorsteinsson blocks",
                "Anna: play Gift of Bellona [VAL]", "Anna: yes", "Anna: from hand", "Anna: Dagger");
        assertEquals(2, t.c(b).attached.stream().filter(c -> t.g.name(c).equals("Dagger")).count(), log(t) + asked(t));
    }

    /** Amulet of Temporal Perception is used once each turn; a second copy is a second use (ANK 20230316). */
    @Test
    void amuletOnceEachTurnASecondCopyAgain() {
        for (boolean second : new boolean[]{false, true}) {
            Scenario s = Scenario.table("Anna", "Bob");
            s.ready("Anna", "Tamoszius", 3);
            s.ready("Anna", "Danielle Diron", 3);
            int t = s.ready("Bob", "Trevon Parker", 6);
            int amulet = s.on("Bob", "Amulet of Temporal Perception", t);
            s.hand("Bob", "Quicksilver Contemplation", "Quicksilver Contemplation");
            s.turn("Anna", Phase.MINION).run("Anna: Tamoszius bleeds Bob", "Bob: play Quicksilver Contemplation [tem]");
            assertTrue(log(s).contains("Quicksilver Contemplation"), log(s) + asked(s));
            if (second) {
                s.g.move(amulet, Zone.ASH_HEAP, s.seat("Bob"));
                s.on("Bob", "Amulet of Temporal Perception", t);
            }
            int before = s.asked.size();
            s.run("Anna: Danielle Diron bleeds Bob");
            boolean offeredAgain = s.asked.subList(before, s.asked.size()).stream()
                    .anyMatch(q -> q.options().stream().anyMatch(o -> o.label().contains("Quicksilver")));
            assertEquals(second, offeredAgain, asked(s));
        }
    }

    /** Bewitching Oration is not usable in a referendum that passes automatically: there is no polling (PIB 20150105). */
    @Test
    void bewitchingOrationNotWhenAutoPassing() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Ayelech", 4);
        s.ready("Anna", "Tamoszius", 3);
        s.edge("Bob");
        s.hand("Anna", "Political Flux", "Reversal of Fortunes", "Cryptic Rider", "Bewitching Oration");
        s.turn("Anna", Phase.MINION).run("Anna: Ayelech plays Political Flux", "Anna: 8", "Anna: Ayelech: 2 votes for", "Anna: Cryptic Rider");
        int before = s.asked.size();
        s.run("Anna: Tamoszius plays Reversal of Fortunes");
        assertTrue(log(s).contains("passes automatically") || log(s).contains("automatically"), log(s));
        assertFalse(s.asked.subList(before, s.asked.size()).stream()
                .anyMatch(q -> q.options().stream().anyMatch(o -> o.label().contains("Bewitching Oration"))), asked(s));
    }

    /** Toreador Justicar: only a Camarilla Toreador may be chosen, and with none it is not played (LSJ 20041026). */
    @Test
    void toreadorJusticarNeedsACamarillaToreador() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Ayelech", 3);
        int t = s.ready("Anna", "Tamoszius", 3);
        s.c(t).sect = "Sabbat";
        s.hand("Anna", "Toreador Justicar");
        s.turn("Anna", Phase.MINION);
        assertFalse(s.labels().stream().anyMatch(l -> l.contains("Toreador Justicar")), s.labels().toString());
        s.c(t).sect = "Camarilla";
        s.turn("Anna", Phase.MINION);
        assertTrue(s.labels().stream().anyMatch(l -> l.contains("Toreador Justicar")), s.labels().toString());
    }

    /** Dreams of the Sphinx moves no blood to an imbued in the uncontrolled region (LSJ 20070516). */
    @Test
    void dreamsOfTheSphinxNotToAnImbued() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Ayelech", 3);
        s.card("Anna", "Dreams of the Sphinx", Zone.IN_PLAY);
        s.uncontrolled("Anna", "Anna \"Dictatrix11\" Suljic", 0);
        s.turn("Anna", Phase.MINION);
        assertFalse(s.labels().stream().anyMatch(l -> l.contains("\"blood\"")), s.labels().toString());
        s.uncontrolled("Anna", "Lauren", 0);
        s.turn("Anna", Phase.MINION);
        assertTrue(s.labels().stream().anyMatch(l -> l.contains("\"blood\"")), s.labels().toString());
    }

    /** Magic of the Smith fetches an equipment that is a location in play (Catacombs, LSJ 19971001-2). */
    @Test
    void magicOfTheSmithFetchesALocation() {
        Scenario s = Scenario.table("Anna", "Bob");
        int ayelech = s.ready("Anna", "Ayelech", 3);
        s.hand("Anna", "Magic of the Smith");
        s.library("Anna", "Bonding");
        int c = s.card("Anna", "Catacombs", Zone.LIBRARY);
        s.turn("Anna", Phase.MINION).run("Anna: Ayelech plays Magic of the Smith [tha]", "Anna: Catacombs");
        assertEquals(ayelech, s.c(c).host(), log(s));
    }

    /** Nephandus: an aim's +2 is not reduced on its own; the strike is reduced by 1 once (LSJ 20091123-2). */
    @Test
    void nephandusAndAnAim() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Dela Eden", 5);
        int nephandus = s.ready("Bob", "Nephandus", 0);
        s.c(nephandus).counters = 4;
        s.hand("Anna", "Target Vitals", "Dodge");
        s.turn("Anna", Phase.MINION).run("Anna: Dela Eden bleeds Bob", "Bob: Nephandus blocks", "Anna: hand strike", "Anna: play Target Vitals");
        assertTrue(log(s).contains("Target Vitals"), log(s) + asked(s));
        assertEquals(4 - 3, s.c(nephandus).counters, "2 less 1, then the aim's +2: " + log(s));
    }

    // ---- the not-testable rulings revisited, every card being scripted --------------------------------------------

    /** Voter Captivation after a referendum that passed automatically: it passed by 0 votes (LSJ 19980107). */
    @Test
    void voterCaptivationAfterAnAutomaticPass() {
        Scenario s = Scenario.table("Anna", "Bob");
        int ayelech = s.ready("Anna", "Ayelech", 4);
        int tamoszius = s.ready("Anna", "Tamoszius", 3);
        s.edge("Bob");
        s.hand("Anna", "Political Flux", "Reversal of Fortunes", "Cryptic Rider", "Voter Captivation");
        s.turn("Anna", Phase.MINION).run("Anna: Ayelech plays Political Flux", "Anna: 8", "Anna: Ayelech: 2 votes for", "Anna: Cryptic Rider",
                "Anna: Tamoszius plays Reversal of Fortunes", "Anna: play Voter Captivation [pre]");
        assertTrue(log(s).contains("Voter Captivation"), log(s) + asked(s));
        assertEquals(3, s.c(tamoszius).counters, "no blood for a pass by 0: " + log(s));
    }

    /** "Does not unlock as normal" on an infernal vampire: its controller may still burn a pool to unlock it (LSJ 20050114). */
    @Test
    void infernalUnlocksUnderDoesNotUnlock() {
        Scenario s = Scenario.table("Anna", "Bob");
        int unnamed = s.ready("Anna", "unnamed, The", 10);
        s.ready("Bob", "Tamoszius", 4);
        s.hand("Bob", "Mind Numb");
        s.turn("Bob", Phase.MINION).run("Bob: Tamoszius plays Mind Numb [pre]", "Bob: Anna", "Bob: unnamed, The");
        assertTrue(s.c(unnamed).locked, log(s) + asked(s));
        s.pool("Anna", 10);
        s.turn("Anna", Phase.UNLOCK).run("Anna: burn 1 pool to unlock unnamed, The");
        assertFalse(s.c(unnamed).locked, log(s));
        assertEquals(9, s.pool("Anna"), log(s));
    }

    /** Magic of the Smith is an equip action (TOM 19960130): Carmen's +1 stealth on equip actions applies. */
    @Test
    void magicOfTheSmithIsAnEquipAction() {
        Scenario s = Scenario.table("Anna", "Bob");
        int monica = s.ready("Anna", "Monica Chang", 3);
        s.ready("Anna", "Carmen", 3);
        s.hand("Anna", "Magic of the Smith");
        s.library("Anna", "Bonding");
        s.card("Anna", "Sport Bike", Zone.LIBRARY);
        s.turn("Anna", Phase.MINION).until("Anna: Monica Chang plays Magic of the Smith [tha]");
        s.pending();
        assertEquals(2, s.g.stealth(monica), log(s));
    }

    /**
     * Magic of the Smith's equipment requirements don't make it an action requiring them (ANK 20180817): an equipment
     * requiring an Anarch fetched by it leaves no CrimethInc. after the action.
     */
    @Test
    void magicOfTheSmithNoCrimethInc() {
        Scenario s = Scenario.table("Anna", "Bob");
        int monica = s.ready("Anna", "Monica Chang", 3);
        s.ready("Anna", "Crow", 5);
        s.hand("Anna", "Magic of the Smith", "CrimethInc.");
        s.library("Anna", "Bonding");
        int e = s.card("Anna", "Elixir of Distillation", Zone.LIBRARY);
        s.turn("Anna", Phase.MINION).run("Anna: Monica Chang plays Magic of the Smith [tha]", "Anna: Elixir of Distillation");
        assertEquals(monica, s.c(e).host(), log(s));
        assertFalse(offered(s, "Anna", "CrimethInc."), asked(s));
    }

    /** Mirror Walk [THA] locks the blocker even when blocking doesn't lock it (Justine), by its own effect (ANK 20191204). */
    @Test
    void mirrorWalkLocksJustine() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Rosalina Cortez", 3);
        int justine = s.ready("Bob", "Justine, Elder of Dallas", 5);
        s.hand("Anna", "Mirror Walk");
        s.hand("Bob", "Eyes of Argus");
        s.turn("Anna", Phase.MINION).run("Anna: Rosalina Cortez bleeds Bob", "Bob: Justine, Elder of Dallas blocks",
                "Anna: play Mirror Walk [THA]", "Bob: play Eyes of Argus [aus]");
        assertTrue(log(s).contains("Mirror Walk") && !log(s).contains("fails to block"), log(s) + asked(s));
        assertTrue(s.c(justine).locked, log(s));
    }

    /** Deflection cancelled as it is played: the blocks declined stay declined (LSJ 20061211). */
    @Test
    void deflectionCancelledBlocksStayDeclined() {
        Scenario s = Scenario.table("Anna", "Bob", "Carl");
        s.ready("Anna", "Tamoszius", 3);
        s.ready("Anna", "Jackie", 3);
        s.ready("Bob", "Neighbor John", 3);
        s.hand("Anna", "Touch of Clarity");
        s.hand("Bob", "Deflection");
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius bleeds Bob", "Bob: no block", "Bob: play Deflection", "Bob: Carl",
                "Anna: play Touch of Clarity [DEM] with Jackie");
        int cancel = -1;
        for (int i = 0; i < s.asked.size(); i++) {
            if (s.asked.get(i).options().stream().anyMatch(o -> o.label().contains("Touch of Clarity"))) {
                cancel = i;
            }
        }
        assertTrue(cancel >= 0, asked(s));
        assertFalse(s.asked.subList(cancel, s.asked.size()).stream().anyMatch(q -> q.kind().equals("action.block")), asked(s));
        assertEquals(29, s.pool("Bob"), log(s));
    }

    /** A wake is not offered as a card is played in combat (ANK 20210817). */
    @Test
    void noWakeAsACardIsPlayedInCombat() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Tamoszius", 3);
        s.ready("Bob", "Ayelech", 4);
        int locked = s.ready("Bob", "Lauren", 4);
        s.c(locked).locked = true;
        s.hand("Anna", "Majesty");
        s.hand("Bob", "Eyes of Argus");
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius bleeds Bob", "Bob: Ayelech blocks", "Anna: strike with Majesty [pre]");
        assertTrue(log(s).contains("Majesty"), log(s) + asked(s));
        // offered after the combat, in the after-combat window, never as Majesty is played
        assertFalse(s.asked.stream().filter(q -> q.seat() == s.seat("Bob") && !q.kind().startsWith("action.after"))
                .anyMatch(q -> q.options().stream().anyMatch(o -> o.label().contains("Eyes of Argus"))), asked(s));
    }

    /** Soul Gem of Etrius draws an imbued younger than the burned vampire: it goes empty into the incapacitated region with the Gem (LSJ 20060323). */
    @Test
    void soulGemGrabsAnImbued() {
        Scenario s = Scenario.table("Anna", "Bob");
        int ayelech = s.ready("Anna", "Ayelech", 1);
        int gem = s.on("Anna", "Soul Gem of Etrius", ayelech);
        int imbued = s.card("Anna", "Béatrice \"Oracle171\" Tremblay", Zone.CRYPT);
        s.turn("Anna", Phase.MINION);
        s.g.burn(ayelech);
        s.run();
        assertEquals(Zone.INCAPACITATED, s.c(imbued).zone(), log(s));
        assertEquals(0, s.c(imbued).counters(), log(s));
        assertEquals(imbued, s.c(gem).host(), log(s));
    }

    /** Nightmares upon Nightmares: an already locked infernal minion may be locked, then unlocked with a pool (ANK 20210322-2). */
    @Test
    void nightmaresLockAnInfernalThenUnlock() {
        Scenario s = Scenario.table("Anna", "Bob");
        int horde = s.ready("Anna", "Horde, The", 3);
        s.c(horde).locked = true;
        s.hand("Anna", "Bonding");
        // capacity 3 is not above the Gehenna events in play, so Nightmares upon Nightmares reaches the Horde
        s.card("Bob", "Nightmares upon Nightmares", Zone.IN_PLAY);
        s.card("Bob", "Restricted Vitae", Zone.IN_PLAY);
        s.card("Bob", "Torpid Blood", Zone.IN_PLAY);
        s.pool("Anna", 10);
        s.turn("Anna", Phase.UNLOCK).run("Anna: resolve the effect of Nightmares", "Anna: lock", "Anna: burn 1 pool to unlock Horde, The");
        assertFalse(s.c(horde).locked, log(s) + asked(s));
        assertEquals(1, named(s, "Bonding", Zone.HAND).size(), "nothing discarded: " + log(s));
    }

    /** Aline Gädeke unlocks after another vampire's action to become Anarch: it is an Anarch once the action succeeds (ANK 20220814). */
    @Test
    void alineAfterAnActionToBecomeAnarch() {
        Scenario s = Scenario.table("Anna", "Bob");
        int aline = s.ready("Anna", "Aline Gädeke", 5);
        s.c(aline).locked = true;
        s.ready("Anna", "Tamoszius", 3);
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius becomes Anarch");
        assertTrue(offered(s, "Anna", "Aline"), asked(s));
    }

    /** The Anarch Free Press's hunt bonus doesn't make the hunt an action requiring an Anarch: no CrimethInc. (ANK 20220317). */
    @Test
    void anarchFreePressHuntNoCrimethInc() {
        Scenario s = Scenario.table("Anna", "Bob");
        int monica = s.ready("Anna", "Monica Chang", 0);
        s.card("Anna", "Anarch Free Press, The", Zone.IN_PLAY);
        s.hand("Anna", "CrimethInc.");
        s.turn("Anna", Phase.MINION).run("Anna: Monica Chang hunts", "Anna: Anarch Free Press");
        assertEquals(2, s.c(monica).counters(), "the hunt's 1 and the Press's 1: " + log(s) + asked(s));
        assertFalse(offered(s, "Anna", "CrimethInc."), asked(s));
    }

    /** Bollix [tha]: its damage can't be prevented by cards requiring Fortitude, so none is offered, even to cycle it (LSJ 20050628). */
    @Test
    void bollixNoFortitudePrevention() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Monica Chang", 3);
        s.ready("Bob", "Bear Paw", 5);
        s.hand("Anna", "Bollix");
        s.hand("Bob", "Superior Mettle");
        s.turn("Anna", Phase.MINION).run("Anna: Monica Chang bleeds Bob", "Bob: Bear Paw blocks", "Anna: strike with Bollix [tha]");
        assertTrue(log(s).contains("Bollix"), log(s) + asked(s));
        assertFalse(offered(s, "Bob", "Superior Mettle"), asked(s));
        // against a plain hand strike it is offered
        Scenario t = Scenario.table("Anna", "Bob");
        t.ready("Anna", "Monica Chang", 3);
        t.ready("Bob", "Bear Paw", 5);
        t.hand("Bob", "Superior Mettle");
        t.turn("Anna", Phase.MINION).run("Anna: Monica Chang bleeds Bob", "Bob: Bear Paw blocks");
        assertTrue(offered(t, "Bob", "Superior Mettle"), asked(t));
    }

    /** Restricted Vitae's special hunt: blood the hunter can't take goes to the blood bank (LSJ 20010809-1). */
    @Test
    void restrictedVitaeExcessToTheBank() {
        Scenario s = Scenario.table("Anna", "Bob");
        int lauren = s.ready("Anna", "Lauren", 3);
        s.on("Anna", "Aaron's Feeding Razor", lauren);
        s.on("Bob", "XTC-Laced Blood", lauren);
        s.card("Bob", "Restricted Vitae", Zone.IN_PLAY);
        int saiz = s.ready("Bob", "Saiz", 3);
        s.turn("Anna", Phase.MINION).run("Anna: Lauren hunts Restricted Vitae", "Anna: Saiz");
        assertEquals(4, s.c(lauren).counters(), "capacity 4: " + log(s) + asked(s));
        assertEquals(1, s.c(saiz).counters(), "1 and the razor's 1 stolen: " + log(s));
    }

    /** New Blood joins a circle, never the Inner Circle: no title (ANK 20190117-2). */
    @Test
    void newBloodGetsNoTitle() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Ayelech", 3);
        int nb = s.uncontrolled("Anna", "New Blood", 4);
        s.turn("Anna", Phase.INFLUENCE).run("Anna: move New Blood to the ready region", "Anna: Ayelech's circle of one");
        assertEquals(Zone.READY, s.c(nb).zone(), log(s));
        assertNull(s.g.title(nb), log(s));
    }

    /** Secure Haven allows actions targeting the equipment on its minion (TOM 19951208-1): Loss burns it. */
    @Test
    void secureHavenAllowsTargetingEquipment() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Ali Kar", 3);
        int ayelech = s.ready("Bob", "Ayelech", 3);
        s.on("Bob", "Secure Haven", ayelech);
        int vest = s.on("Bob", "Kevlar Vest", ayelech);
        s.hand("Anna", "Loss");
        s.turn("Anna", Phase.MINION).run("Anna: Ali Kar plays Loss [qui]", "Anna: Kevlar Vest");
        assertEquals(Zone.ASH_HEAP, s.c(vest).zone(), log(s) + asked(s));
    }

    /** Fall of the Camarilla: a card making a vampire Camarilla still goes on it, and it is Independent (LSJ 20040519). */
    @Test
    void writOfAcceptanceUnderTheFall() {
        Scenario s = Scenario.table("Anna", "Bob");
        int d = s.ready("Anna", "Dame Hollerton", 5);
        s.card("Bob", "Fall of the Camarilla", Zone.IN_PLAY);
        s.hand("Anna", "Writ of Acceptance");
        s.turn("Anna", Phase.MINION).run("Anna: Dame Hollerton equips with Writ of Acceptance");
        assertTrue(log(s).contains("Writ of Acceptance"), log(s) + asked(s));
        assertEquals("Independent", s.g.sect(d), log(s));
    }

    /** Concealed Weapon's damage limit counts the weapon alone, not the minion's strength (LSJ 20020821): Khurshid, +2 strength, takes Bang Nakh. */
    @Test
    void concealedWeaponIgnoresStrength() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Khurshid", 5);
        s.ready("Bob", "Anson", 8);
        s.pool("Anna", 10);
        s.hand("Anna", "Concealed Weapon", "Bang Nakh — Tiger's Claws");
        s.turn("Anna", Phase.MINION).run("Anna: Khurshid bleeds Bob", "Bob: Anson blocks", "Anna: Concealed Weapon",
                "Anna: Bang Nakh");
        assertTrue(log(s).contains("Bang Nakh"), log(s) + asked(s));
    }

    /** Nephandus's reduction applies to unpreventable damage (LSJ 20100519): Vascular Explosion's 3 against an ally does 2. */
    @Test
    void nephandusReducesUnpreventableDamage() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Ali Kar", 3);
        int nephandus = s.ready("Bob", "Nephandus", 0);
        s.c(nephandus).counters = 4;
        s.hand("Anna", "Vascular Explosion");
        s.turn("Anna", Phase.MINION).run("Anna: Ali Kar bleeds Bob", "Bob: Nephandus blocks", "Anna: strike with Vascular Explosion");
        assertTrue(log(s).contains("Vascular Explosion"), log(s) + asked(s));
        assertEquals(4 - 2, s.c(nephandus).counters, "2 and 1 against an ally, less 1: " + log(s));
    }

    /** Obedience is not played once a slave has taken the acting vampire's place in the combat (ANK 20171212). */
    @Test
    void noObedienceAfterASlave() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Cedric", 6);
        s.ready("Anna", "Almiro Suarez", 3);
        s.ready("Bob", "Alice Chen", 5);
        s.hand("Bob", "Obedience");
        s.turn("Anna", Phase.MINION).run("Anna: Almiro Suarez bleeds Bob", "Bob: Alice Chen blocks", "Anna: slave");
        assertTrue(log(s).contains("Cedric"), log(s) + asked(s));
        assertFalse(offered(s, "Bob", "Obedience"), asked(s));
        // with no slave, it is offered
        Scenario t = Scenario.table("Anna", "Bob");
        t.ready("Anna", "Almiro Suarez", 3);
        t.ready("Bob", "Alice Chen", 5);
        t.hand("Bob", "Obedience");
        t.turn("Anna", Phase.MINION).run("Anna: Almiro Suarez bleeds Bob", "Bob: Alice Chen blocks");
        assertTrue(offered(t, "Bob", "Obedience"), asked(t));
    }

    /** Eagle's Sight [AUS] is one block attempt: after Form of Mist's continuation it doesn't block again (LSJ 20030227). */
    @Test
    void eaglesSightOneAttempt() {
        Scenario s = Scenario.table("Anna", "Bob", "Carl");
        s.ready("Anna", "Indira", 3);
        s.hand("Anna", "Form of Mist");
        s.ready("Carl", "Aitana, The Unholy", 4);
        s.hand("Carl", "Eagle's Sight");
        s.turn("Anna", Phase.MINION).run("Anna: Indira bleeds Bob", "Carl: play Eagle's Sight [AUS]",
                "Anna: Form of Mist [PRO]", "Anna: yes");
        assertTrue(log(s).contains("continues as if unblocked"), log(s) + asked(s));
        assertEquals(29, s.pool("Bob"), log(s));
    }

    /** Faceless Night [OBF] locks only the minions whose attempt fails after it is played (ANK 20190509). */
    @Test
    void facelessNightOnlyLaterFailures() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Abid bin Haji, Scholar of Mirrors", 7);
        int ayelech = s.ready("Bob", "Ayelech", 3);
        int tamoszius = s.ready("Bob", "Tamoszius", 3);
        s.hand("Anna", "Elder Impersonation", "Faceless Night");
        s.hand("Bob", "Eyes of Argus");
        s.turn("Anna", Phase.MINION).run("Anna: Abid bin Haji, Scholar of Mirrors bleeds Bob", "Bob: Tamoszius blocks",
                "Anna: play Elder Impersonation [obf]", "Bob: Ayelech blocks", "Bob: play Eyes of Argus [aus]",
                "Anna: play Faceless Night [OBF]");
        assertTrue(log(s).contains("Faceless Night"), log(s) + asked(s));
        assertFalse(s.c(tamoszius).locked, "failed before Faceless Night: " + log(s));
        assertTrue(s.c(ayelech).locked, "failed after it: " + log(s));
    }

    /**
     * Beast, The Leatherface of Detroit may have a location that is equipment, but not by playing it from hand, an action
     * card he cannot play; Vast Wealth's equip action gives it to him (LSJ 20050413-1).
     */
    @Test
    void beastEquipsALocationOnlyThroughVastWealth() {
        Scenario s = Scenario.table("Anna", "Bob");
        int beast = s.ready("Anna", "Beast, The Leatherface of Detroit", 6);
        s.hand("Anna", "Catacombs");
        s.on("Anna", "Vast Wealth", beast);
        int cat = s.card("Anna", "Catacombs", Zone.LIBRARY);
        s.pool("Anna", 10);
        s.turn("Anna", Phase.MINION).pending();
        assertTrue(s.labels().stream().noneMatch(l -> l.contains("equips with Catacombs")), s.labels().toString());
        s.run("Anna: Beast, The Leatherface of Detroit equip");
        assertEquals(beast, s.c(cat).host(), log(s) + asked(s));
    }

    /** Rötschreck works on a vampire that treats aggravated damage as normal (ANK 20200130-1): Merrill Molitor. */
    @Test
    void rotschreckOnMerrillMolitor() {
        Scenario s = Scenario.table("Anna", "Bob", "Carl");
        int merrill = s.ready("Anna", "Merrill Molitor", 4);
        int aitana = s.ready("Bob", "Aitana, The Unholy", 4);
        s.on("Bob", "Flamethrower", aitana);
        s.hand("Carl", "Rötschreck");
        s.turn("Anna", Phase.MINION).run("Anna: Merrill Molitor bleeds Bob", "Bob: Aitana, The Unholy blocks",
                "Bob: Flamethrower: 2R aggravated damage", "Carl: play Rötschreck", "Carl: Merrill Molitor");
        assertEquals(Zone.TORPOR, s.c(merrill).zone(), log(s) + asked(s));
    }

    /** Rötschreck followed by Psyche!: a new combat begins, so no lock and no torpor (RTR 20020501). */
    @Test
    void rotschreckThenPsyche() {
        Scenario s = Scenario.table("Anna", "Bob", "Carl");
        int ayelech = s.ready("Anna", "Ayelech", 4);
        int abid = s.ready("Bob", "Abid bin Haji, Scholar of Mirrors", 6);
        s.on("Bob", "Flamethrower", abid);
        s.hand("Bob", "Psyche!");
        int rot = s.card("Carl", "Rötschreck", Zone.HAND);
        s.turn("Anna", Phase.MINION).run("Anna: Ayelech bleeds Bob", "Bob: Abid bin Haji, Scholar of Mirrors blocks",
                "Bob: Flamethrower: 2R aggravated damage", "Carl: play Rötschreck", "Carl: Ayelech", "Bob: play Psyche! [CEL]");
        assertTrue(log(s).contains("the queued combat begins"), log(s) + asked(s));
        assertEquals(ayelech, s.c(rot).host(), log(s));
        assertEquals(Zone.READY, s.c(ayelech).zone(), log(s));
    }

    /** Rötschreck ends combat with both minions ready: no Decapitate as the vampire goes to torpor after it (LSJ 20070907). */
    @Test
    void noDecapitateAfterRotschreck() {
        Scenario s = Scenario.table("Anna", "Bob", "Carl");
        int ayelech = s.ready("Anna", "Ayelech", 4);
        int khurshid = s.ready("Bob", "Khurshid", 6);
        s.on("Bob", "Flamethrower", khurshid);
        s.hand("Bob", "Decapitate");
        s.hand("Carl", "Rötschreck");
        s.turn("Anna", Phase.MINION).run("Anna: Ayelech bleeds Bob", "Bob: Khurshid blocks",
                "Bob: Flamethrower: 2R aggravated damage", "Carl: play Rötschreck", "Carl: Ayelech");
        assertEquals(Zone.TORPOR, s.c(ayelech).zone(), log(s) + asked(s));
        assertFalse(offered(s, "Bob", "Decapitate [POT]"), asked(s));
    }

    /** Donnybrook [ser] may steal from a minion with less than 2 blood (RTR 20010711): it takes what there is. */
    @Test
    void donnybrookAgainstOneBlood() {
        Scenario s = Scenario.table("Anna", "Bob");
        int aziz = s.ready("Anna", "Aziz, Dammar of Istanbul", 3);
        s.c(aziz).sect = "Anarch";
        int ayelech = s.ready("Bob", "Ayelech", 1);
        s.hand("Anna", "Donnybrook");
        s.turn("Anna", Phase.MINION).run("Anna: Aziz, Dammar of Istanbul bleeds Bob", "Bob: Ayelech blocks",
                "Anna: strike with Donnybrook [ser]");
        assertTrue(log(s).contains("Aziz, Dammar of Istanbul steals 1 from Ayelech"), log(s) + asked(s));
    }

    /** Tension in the Ranks: an imbued that is incapacitated is neither burned nor sent to torpor, so no pool (LSJ 20060409-2). */
    @Test
    void tensionInTheRanksNotForAnIncapacitatedImbued() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Ayelech", 4);
        int imbued = s.ready("Bob", "Béatrice \"Oracle171\" Tremblay", 1);
        s.card("Anna", "Tension in the Ranks", Zone.IN_PLAY);
        s.turn("Anna", Phase.MINION).run("Anna: Ayelech bleeds Bob", "Bob: Béatrice");
        assertEquals(Zone.INCAPACITATED, s.c(imbued).zone(), log(s) + asked(s));
        assertEquals(30, s.pool("Bob"), log(s));
    }

    /** Derange overrides the underlying sect and stays on top of the action to become Anarch (LSJ 20100811). */
    @Test
    void derangeOverTheActionToBecomeAnarch() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Apache Jones", 4);
        int eddie = s.ready("Bob", "Eddie Gaines", 3);
        int derange = s.card("Anna", "Derange", Zone.HAND);
        s.turn("Anna", Phase.MINION).run("Anna: Apache Jones plays Derange", "Anna: Bob", "Anna: Eddie Gaines");
        s.turn("Bob", Phase.MINION).run("Bob: Eddie Gaines becomes Anarch");
        assertEquals("Sabbat", s.g.sect(eddie), log(s) + asked(s));
        s.g.burn(derange);
        assertEquals("Anarch", s.g.sect(eddie), log(s));
    }

    // ---- the rulings owed a scenario ------------------------------------------------------------------------------

    /**
     * Kevlar Vest prevents the damage of two separate 1-damage gun strikes (LSJ 20081210): its "can prevent" keeps the
     * unused point for the second (ANK 20200318), and against one strike of 1 it prevents all of it (RTR 20041202).
     */
    @Test
    void kevlarVestAgainstTwoOneDamageGunStrikes() {
        Scenario s = Scenario.table("Anna", "Bob");
        int ayelech = s.ready("Anna", "Ayelech", 4);
        s.on("Anna", "Kpist m/45", ayelech);
        int tamoszius = s.ready("Bob", "Tamoszius", 5);
        s.on("Bob", "Kevlar Vest", tamoszius);
        s.turn("Anna", Phase.MINION).run("Anna: Ayelech bleeds Bob", "Bob: Tamoszius blocks",
                "Anna: Kpist m/45: 1R damage", "Bob: use Kevlar Vest", "Anna: Kpist m/45: 1R damage",
                "Bob: use Kevlar Vest");
        assertEquals(5, s.c(tamoszius).counters, log(s) + asked(s));
    }

    /**
     * Mortal and monster, as the imbued's cards read them (Abjure, Lock): a ghoul is a monster, not a mortal (ANK
     * 20200203-2); an animal (Owl Companion, Murder of Crows) is neither; Camarilla Vitae Slave has no subtype, neither
     * ghoul nor mortal (ANK 20230308).
     */
    @Test
    void mortalsAndMonsters() {
        Scenario s = Scenario.table("Anna", "Bob");
        int tamoszius = s.ready("Anna", "Tamoszius", 5);
        int ghoul = s.on("Anna", "Ghoul Retainer", tamoszius);
        int owl = s.on("Anna", "Owl Companion", tamoszius);
        int crows = s.on("Anna", "Murder of Crows", tamoszius);
        int slave = s.on("Anna", "Camarilla Vitae Slave", tamoszius);
        assertTrue(Eval.monster(s.g, ghoul) && !Eval.mortal(s.g, ghoul), "a ghoul is a monster");
        assertFalse(Eval.monster(s.g, owl) || Eval.mortal(s.g, owl), "an animal is neither");
        assertFalse(Eval.monster(s.g, crows) || Eval.mortal(s.g, crows), "an animal is neither");
        assertFalse(Eval.mortal(s.g, slave), "Camarilla Vitae Slave is no mortal");
        assertTrue(Eval.monster(s.g, slave), "with no subtype it is neither mortal nor animal, so a monster");
        assertTrue(Eval.monster(s.g, tamoszius) && !Eval.mortal(s.g, tamoszius));
    }

    /**
     * A minion that locks while it attempts to block fails to block (G00136: LSJ 20010702): Hafthor Thorsteinsson,
     * attempting to block a bleed his intercept matches, locks himself for Visions of Zapathasura [OBF][PRE].
     */
    @Test
    void lockedWhileAttemptingToBlock() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Roberto Rivamonte", 4);
        s.hand("Anna", "Lost in Crowds");
        int hafthor = s.ready("Bob", "Hafthor Thorsteinsson", 5);
        s.hand("Bob", "Visions of Zapathasura");
        s.turn("Anna", Phase.MINION).run("Anna: Roberto Rivamonte bleeds Bob", "Bob: Hafthor Thorsteinsson blocks",
                "Anna: play Lost in Crowds [obf]", "Bob: play Visions of Zapathasura [OBF][PRE]");
        assertTrue(s.c(hafthor).locked, log(s) + asked(s));
        assertFalse(log(s).contains("is blocked by Hafthor"), log(s));
    }

    /** Rötschreck is not played when the aggravated strike is not effective at the range (RTR 19980928): a Blow Torch at long range. */
    @Test
    void noRotschreckAgainstAMeleeStrikeAtLongRange() {
        Scenario s = Scenario.table("Anna", "Bob", "Carl");
        s.ready("Anna", "Leumeah", 5);
        s.hand("Anna", "Pursuit");
        int tamoszius = s.ready("Bob", "Tamoszius", 5);
        s.on("Bob", "Blow Torch", tamoszius);
        s.hand("Carl", "Rötschreck");
        s.turn("Anna", Phase.MINION).run("Anna: Leumeah bleeds Bob", "Bob: Tamoszius blocks", "Anna: play Pursuit [cel]");
        assertTrue(log(s).contains("range: long"), log(s) + asked(s));
        assertFalse(offered(s, "Carl", "play Rötschreck"), asked(s));
        Scenario t = Scenario.table("Anna", "Bob", "Carl");
        t.ready("Anna", "Leumeah", 5);
        int tam = t.ready("Bob", "Tamoszius", 5);
        t.on("Bob", "Blow Torch", tam);
        t.hand("Carl", "Rötschreck");
        t.turn("Anna", Phase.MINION).run("Anna: Leumeah bleeds Bob", "Bob: Tamoszius blocks", "Bob: Blow Torch: 1 aggravated damage",
                "Carl: play Rötschreck", "Carl: Leumeah");
        assertTrue(log(t).contains("Rötschreck"), log(t) + asked(t));
    }

    /**
     * Rötschreck answers a strike, never a non-strike effect (ANK 20220114): Outside the Hourglass [TEM]'s 2 damage,
     * aggravated under Domain of Evernight [tem], does not let it be played against the opposing vampire.
     */
    @Test
    void noRotschreckAgainstOutsideTheHourglass() {
        Scenario s = Scenario.table("Anna", "Bob", "Carl");
        s.ready("Anna", "Ibn Khaldun, Scholar", 7);
        s.hand("Anna", "Domain of Evernight", "Outside the Hourglass", "Outside the Hourglass");
        int tamoszius = s.ready("Bob", "Tamoszius", 5);
        s.hand("Carl", "Rötschreck");
        s.turn("Anna", Phase.MINION).run("Anna: Ibn Khaldun, Scholar bleeds Bob", "Anna: play Domain of Evernight [tem]",
                "Bob: Tamoszius blocks", "Anna: play Outside the Hourglass [TEM]");
        assertTrue(log(s).contains("Outside the Hourglass"), log(s) + asked(s));
        assertFalse(offered(s, "Carl", "play Rötschreck"), asked(s));
    }

    /**
     * Thoughts Betrayed [dom]: the damage is inflicted even against a dodge, and not when a combat-ends strike ends
     * combat first (RTR 19941109, TOM 19951216).
     */
    @Test
    void thoughtsBetrayedAgainstDodgeAndMajesty() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Ayelech", 5);
        s.hand("Anna", "Thoughts Betrayed");
        int roberto = s.ready("Bob", "Roberto Rivamonte", 5);
        s.hand("Bob", "Outside the Hourglass");
        s.turn("Anna", Phase.MINION).run("Anna: Ayelech bleeds Bob", "Bob: Roberto Rivamonte blocks",
                "Anna: play Thoughts Betrayed [dom]", "Bob: strike with Outside the Hourglass [obf]");
        assertTrue(log(s).contains("dodge") || log(s).contains("Outside the Hourglass"), log(s) + asked(s));
        assertEquals(5 - 1, s.c(roberto).counters, "1 damage through the dodge, mended: " + log(s));
        Scenario t = Scenario.table("Anna", "Bob");
        t.ready("Anna", "Ayelech", 5);
        t.hand("Anna", "Thoughts Betrayed");
        int rob = t.ready("Bob", "Roberto Rivamonte", 5);
        t.hand("Bob", "Majesty");
        t.turn("Anna", Phase.MINION).run("Anna: Ayelech bleeds Bob", "Bob: Roberto Rivamonte blocks",
                "Anna: play Thoughts Betrayed [dom]", "Bob: strike with Majesty [PRE]");
        assertEquals(5 - 1, t.c(rob).counters, "Majesty's blood only, combat ended first: " + log(t) + asked(t));
        assertFalse(log(t).contains("prevent") || log(t).contains("mends"), log(t));
    }

    /** Lutz: not applied when the referendum's own effects oust his controller (ANK 20220808). */
    @Test
    void lutzNotWhenHisControllerIsOusted() {
        Scenario s = Scenario.table("Anna", "Bob", "Carl");
        s.ready("Anna", "Lutz von Hohenzollern", 4);
        s.pool("Anna", 2);
        s.hand("Anna", "Kine Resources Contested");
        s.turn("Anna", Phase.MINION).run("Anna: Lutz von Hohenzollern plays Kine Resources Contested",
                "Anna: 1 point to Anna", "Anna: 1 point to Anna", "Anna: 1 point to Carl", "Anna: 1 point to Carl",
                "Anna: Kine Resources Contested: 1 vote for", "Anna: Lutz von Hohenzollern: 4 votes for");
        assertTrue(s.ousted("Anna"), log(s));
        assertEquals(30, s.pool("Bob"), "no pool for Lutz: " + log(s));
    }

    /** Malkavian Dementia: the control stays when the Malkavian then changes clan (ANK 20221208-2). */
    @Test
    void malkavianDementiaAfterAClanChange() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Ayelech", 4);
        int persia = s.ready("Bob", "Persia, The Beautiful Statue", 3);
        s.hand("Anna", "Malkavian Dementia", "Clan Impersonation");
        s.turn("Anna", Phase.MASTER).run("Anna: play Malkavian Dementia", "Anna: Persia, The Beautiful Statue");
        s.turn("Anna", Phase.MINION).run("Anna: Persia, The Beautiful Statue plays Clan Impersonation", "Anna: Toreador");
        assertEquals(List.of("Toreador"), s.g.clans(persia), log(s) + asked(s));
        assertEquals(s.seat("Anna"), s.g.controller(persia), log(s));
    }

    /**
     * An action aimed at an unlocked minion whose target is locked as it resolves unblocked fizzles: successful, with
     * no effect (G00081: ANK 20210124); Perfectionist still gives its blood (LSJ 20070411).
     */
    @Test
    void lockedTargetFizzlesForPerfectionist() {
        Scenario s = Scenario.table("Anna", "Bob");
        int ayelech = s.ready("Anna", "Ayelech", 3);
        s.on("Anna", "Perfectionist", ayelech);
        s.hand("Anna", "Art's Traumatic Essence");
        int tamoszius = s.ready("Bob", "Tamoszius", 4);
        s.turn("Anna", Phase.MINION).until("Anna: Ayelech plays Art's Traumatic Essence");
        s.until("Anna: Tamoszius");
        s.until("Bob: no block");
        s.c(tamoszius).locked = true; // an effect locks it before the action resolves
        s.c(tamoszius).counters = 4;
        s.run("Anna: use Perfectionist");
        assertEquals(4, s.c(tamoszius).counters, "no blood burned: " + log(s));
        assertTrue(log(s).contains("fizzles"), log(s));
        assertEquals(3 + 1, s.c(ayelech).counters, log(s) + asked(s));
    }

    /** Kindred Segregation: an imbued is kept for 0 pool, its pool cost being 0 (LSJ 20060409). */
    @Test
    void kindredSegregationKeepsAnImbuedForNothing() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Tamoszius", 3);
        int pedro = s.ready("Bob", "Pedro Cortez", 4);
        s.hand("Anna", "Kindred Segregation");
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius plays Kindred Segregation", "Bob: no block",
                "Anna: Kindred Segregation: 1 vote for", "Bob: burn_pool");
        assertTrue(log(s).contains("the referendum passes"), log(s));
        assertEquals(Zone.READY, s.c(pedro).zone(), log(s));
        assertEquals(30, s.pool("Bob"), log(s));
    }

    /** The Book of Going Forth by Night does not take an imbued going to the incapacitated region (ANK 20220816). */
    @Test
    void bookOfGoingForthByNightNotForAnImbued() {
        Scenario s = Scenario.table("Anna", "Bob");
        int ayelech = s.ready("Anna", "Ayelech", 5);
        s.on("Anna", "Book of Going Forth by Night, The", ayelech);
        int pedro = s.ready("Bob", "Pedro Cortez", 1);
        s.turn("Anna", Phase.MINION).run("Anna: Ayelech bleeds Bob", "Bob: Pedro Cortez blocks");
        assertEquals(Zone.INCAPACITATED, s.c(pedro).zone(), log(s) + asked(s));
        assertEquals(s.seat("Bob"), s.g.controller(pedro), log(s));
    }

    /** The Rack's vampire taken by another Methuselah: its new controller decides whether it gains the blood (ANK 20200130-2). */
    @Test
    void rackChosenVampireStolen() {
        Scenario s = Scenario.table("Anna", "Bob");
        int saulot = s.ready("Anna", "Saulot, The Wanderer", 4);
        s.hand("Anna", "Rack, The");
        s.turn("Anna", Phase.MASTER).run("Anna: play Rack, The", "Anna: Saulot, The Wanderer");
        // taken for good (an auction, Succubus Club)
        s.g.player(s.seat("Anna")).zone(Zone.READY).remove(Integer.valueOf(saulot));
        s.g.player(s.seat("Bob")).zone(Zone.READY).add(saulot);
        s.c(saulot).zoneSeat = s.seat("Bob");
        s.turn("Anna", Phase.UNLOCK).run("Bob: use Rack, The");
        assertFalse(offered(s, "Anna", "use Rack, The"), asked(s));
        assertEquals(6, s.c(saulot).counters, log(s) + asked(s));
    }

    /** The Rack is not given a new vampire as it comes out of a contest (RTR 19960112). */
    @Test
    void rackKeepsItsVampireAfterAContest() {
        Scenario s = Scenario.table("Anna", "Bob");
        int saulot = s.ready("Anna", "Saulot, The Wanderer", 4);
        s.ready("Anna", "Ayelech", 4);
        s.ready("Bob", "Tamoszius", 4);
        s.hand("Anna", "Rack, The");
        s.hand("Bob", "Rack, The");
        s.turn("Anna", Phase.MASTER).run("Anna: play Rack, The", "Anna: Saulot, The Wanderer");
        s.turn("Bob", Phase.MASTER).run("Bob: play Rack, The", "Bob: Tamoszius");
        assertTrue(log(s).contains("contest"), log(s));
        s.turn("Bob", Phase.UNLOCK).run("Bob: yield");
        s.turn("Anna", Phase.UNLOCK).run("Anna: use Rack, The");
        assertEquals(6, s.c(saulot).counters, "still Saulot's: " + log(s) + asked(s));
        assertEquals(1, s.asked("Anna", "effect.choose").size(), "no new choice: " + asked(s));
    }

    /**
     * A block cost made after the attempt was declared (Tenebrous Form [OBT]): the blocker may resign its attempt and pay
     * no blood (G00088: LSJ 20031121-2), or pay and go on.
     */
    @Test
    void blockCostAddedDuringTheAttempt() {
        for (boolean pay : new boolean[]{false, true}) {
            Scenario s = Scenario.table("Anna", "Bob");
            s.ready("Anna", "Guido Lucciano", 5);
            s.hand("Anna", "Tenebrous Form");
            int hafthor = s.ready("Bob", "Hafthor Thorsteinsson", 5);
            s.turn("Anna", Phase.MINION).run("Anna: Guido Lucciano bleeds Bob", "Bob: Hafthor Thorsteinsson blocks",
                    "Anna: play Tenebrous Form [OBT]", pay ? "Bob: burns 1 blood to go on blocking" : "Bob: resigns");
            assertEquals(pay, log(s).contains("burns 1 blood to go on blocking"), log(s) + asked(s));
            if (!pay) {
                assertEquals(5, s.c(hafthor).counters, log(s));
            }
            assertEquals(pay, log(s).contains("is blocked by Hafthor"), log(s));
        }
    }

    /** Owain Evans: once each unlock phase, even when his control changes during it (LSJ 20040127). */
    @Test
    void owainEvansOnceEvenAfterAChangeOfControl() {
        Scenario s = Scenario.table("Anna", "Bob", "Carl");
        int owain = s.ready("Anna", "Owain Evans, The Wanderer", 4);
        int tamoszius = s.ready("Bob", "Tamoszius", 2);
        s.turn("Bob", Phase.UNLOCK).until("Anna: use Owain Evans");
        s.until("Anna: Tamoszius");
        s.g.player(s.seat("Anna")).zone(Zone.READY).remove(Integer.valueOf(owain));
        s.g.player(s.seat("Carl")).zone(Zone.READY).add(owain);
        s.c(owain).zoneSeat = s.seat("Carl");
        s.run();
        assertFalse(offered(s, "Carl", "use Owain Evans"), asked(s));
        assertEquals(3, s.c(tamoszius).counters, log(s));
    }

    /**
     * Magic of the Smith fetching equipment whose effect depends on a Discipline level: the vampire uses it at its own
     * level, as when equipping normally (G00132: LSJ 20080803): Inscription at [THA].
     */
    @Test
    void magicOfTheSmithFetchesAtTheVampiresLevel() {
        for (String name : new String[]{"Lauren", "Lord Vauxhall"}) {
            Scenario s = Scenario.table("Anna", "Bob");
            int v = s.ready("Anna", name, 6);
            s.hand("Anna", "Magic of the Smith", "Theft of Vitae");
            s.library("Anna", "Blood Doll", "Inscription");
            s.turn("Anna", Phase.MINION).run("Anna: " + name + " plays Magic of the Smith [tha]", "Anna: Inscription",
                    "Anna: " + name, "Anna: Theft of Vitae");
            int ins = s.c(v).attached.stream().filter(c -> s.g.name(c).equals("Inscription")).findFirst().orElseThrow();
            assertEquals(name.equals("Lauren") ? 0 : 1, (int) s.c(ins).kinds.getOrDefault("superior", 0),
                    name + ": " + log(s) + asked(s));
        }
    }

    /**
     * Parity Shift: pool changes during polling don't change the outcome (LSJ 20041004): the Methuselah chosen burns pool
     * for votes under Business Pressure, ending with less than the caller, and still pays the 3.
     */
    @Test
    void parityShiftAfterPoolBurnedForVotes() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Sir Walter Nash", 5);
        s.hand("Anna", "Parity Shift", "Business Pressure");
        s.pool("Anna", 10);
        s.pool("Bob", 12);
        s.turn("Anna", Phase.MINION).run("Anna: Sir Walter Nash plays Parity Shift", "Anna: Bob",
                "Anna: 1 point to Anna", "Anna: 1 point to Anna", "Anna: 1 point to Anna",
                "Anna: play Business Pressure [PRE]", "Anna: burn no pool", "Bob: burn 5 pool",
                "Anna: Parity Shift: 1 vote for", "Anna: Sir Walter Nash: 2 votes for");
        assertTrue(log(s).contains("the referendum passes"), log(s) + asked(s));
        assertEquals(12 - 5 - 3, s.pool("Bob"), "7 pool, below Anna's 10, and still pays: " + log(s));
    }

    /**
     * An ally burned by the steal of Succubus's action, or by Abyssal Hunter's damage, is burned by a (D) action (ANK
     * 20220507): the action records it, as it does for a vampire's (Predator's Transformation, trophies).
     */
    @Test
    void demonAlliesBurnAnAllyByADirectedAction() {
        for (String demon : new String[]{"Succubus", "Abyssal Hunter"}) {
            Scenario s = Scenario.table("Anna", "Bob");
            s.ready("Anna", demon, 3);
            int gypsies = s.ready("Bob", "Gypsies", 1);
            if (demon.equals("Succubus")) {
                s.turn("Anna", Phase.MINION).run("Anna: Succubus action", "Anna: Gypsies");
            } else {
                s.turn("Anna", Phase.MINION).run("Anna: Abyssal Hunter action", "Anna: Bob", "Anna: Gypsies");
            }
            assertEquals(Zone.ASH_HEAP, s.c(gypsies).zone(), demon + ": " + log(s) + asked(s));
            assertTrue(s.g.lastAction.burned.stream().anyMatch(b -> b[0] == gypsies), demon + " target " + s.g.lastAction.target + ": " + log(s));
        }
    }

    /** Illusions of the Kindred drawing an imbued: it comes into play, is incapacitated and removed from the game (LSJ 20060323). */
    @Test
    void illusionsOfTheKindredDrawsAnImbued() {
        Scenario s = LibraryRulingsTest.illusions();
        int pedro = s.card("Anna", "Pedro Cortez", Zone.CRYPT);
        s.turn("Bob", Phase.MINION).run("Bob: Felicia Mostrom bleeds Anna", "Anna: Andrei Puxon blocks",
                "Anna: play Illusions of the Kindred [chi]");
        assertEquals(Zone.REMOVED, s.c(pedro).zone(), log(s) + asked(s));
        assertFalse(log(s).contains("combat: Felicia Mostrom and Pedro Cortez"), "no combat: " + log(s));
    }

    /**
     * Lay Low on a vampire another Methuselah controls for good: it goes to that Methuselah's uncontrolled region, still
     * theirs, kept when its owner is ousted and removed from the game when they are (ANK 20200408-2).
     */
    @Test
    void layLowUnderPermanentControl() {
        Scenario s = Scenario.table("Anna", "Bob", "Carl", "Dan");
        int adrino = s.card("Carl", "Adrino Manauara", Zone.READY);
        s.c(adrino).counters = 3;
        s.g.player(s.seat("Carl")).zone(Zone.READY).remove(Integer.valueOf(adrino));
        s.g.player(s.seat("Anna")).zone(Zone.READY).add(adrino);
        s.c(adrino).zoneSeat = s.seat("Anna");
        s.torpor("Bob", "Crystal Lynn", 2);
        s.hand("Anna", "Lay Low");
        s.library("Anna", "Lost in Crowds");
        s.edge("Bob");
        s.turn("Anna", Phase.MINION).run("Anna: Adrino Manauara diablerises Crystal Lynn",
                "Bob: burn the Edge: 1 vote for", "Anna: play Lay Low");
        assertEquals(Zone.UNCONTROLLED, s.c(adrino).zone(), log(s) + asked(s));
        assertEquals(s.seat("Anna"), s.g.controller(adrino), log(s));
        assertTrue(s.g.player(s.seat("Anna")).zone(Zone.UNCONTROLLED).contains(adrino), log(s));
        s.pool("Carl", 0);
        s.g.checkOusts();
        assertTrue(s.ousted("Carl"), log(s));
        assertEquals(Zone.UNCONTROLLED, s.c(adrino).zone(), "kept when its owner is ousted: " + log(s));
        s.pool("Anna", 0);
        s.g.checkOusts();
        assertEquals(Zone.REMOVED, s.c(adrino).zone(), "removed with its controller: " + log(s));
    }

    /**
     * Two grants of the basic level of one Discipline don't add up to the superior level (ANK 20180111): Ghouled Street
     * Thug with Putrescent Servitude plays Brick Laying at [pot] only.
     */
    @Test
    void twoBasicGrantsDoNotMakeSuperior() {
        Scenario s = Scenario.table("Anna", "Bob");
        int thug = s.ready("Anna", "Ghouled Street Thug", 2);
        s.on("Anna", "Putrescent Servitude", thug);
        s.ready("Bob", "Gypsies", 1);
        s.hand("Anna", "Brick Laying");
        s.turn("Anna", Phase.MINION).until("Anna: end the minion phase");
        assertTrue(offered(s, "Anna", "Ghouled Street Thug plays Brick Laying [pot]"), asked(s));
        assertFalse(offered(s, "Anna", "Ghouled Street Thug plays Brick Laying [POT]"), asked(s));
    }

    /**
     * Two "as if it had the basic level" grants (Ian Forestal with an Infernal Familiar) can't meet a card requiring two
     * Disciplines the vampire lacks (LSJ 20020218): no Meia Lua [cel][pot]; one lacking Discipline is met (G00084).
     */
    @Test
    void twoGrantsDoNotMeetTwoMissingDisciplines() {
        Scenario s = Scenario.table("Anna", "Bob");
        int ian = s.ready("Anna", "Ian Forestal", 6);
        s.on("Anna", "Infernal Familiar", ian);
        s.ready("Bob", "Felicia Mostrom", 5);
        s.hand("Anna", "Meia Lua", "Dodge");
        s.turn("Bob", Phase.MINION).until("Bob: Felicia Mostrom bleeds Anna").until("Anna: Ian Forestal blocks");
        s.run();
        assertTrue(offered(s, "Anna", "Dodge"), "one missing Discipline is met: " + asked(s));
        assertFalse(offered(s, "Anna", "Meia Lua"), asked(s));
    }

    /**
     * A Discipline met by a grant is met for the card the effect brings in too (LSJ 20080205-2): Ian Forestal, with no
     * Animalism, plays Pack Alpha [ani] and employs Raven Spy, which requires Animalism.
     */
    @Test
    void grantedDisciplineCarriesToTheCardBroughtIn() {
        Scenario s = Scenario.table("Anna", "Bob");
        int ian = s.ready("Anna", "Ian Forestal", 6);
        s.ready("Bob", "Felicia Mostrom", 5);
        s.hand("Anna", "Pack Alpha", "Raven Spy");
        s.turn("Bob", Phase.MINION).run("Bob: Felicia Mostrom bleeds Anna", "Anna: Ian Forestal blocks",
                "Anna: play Pack Alpha [ani]", "Anna: Raven Spy");
        assertTrue(s.c(ian).attached.stream().anyMatch(c -> s.g.name(c).equals("Raven Spy")), log(s) + asked(s));
    }

    /**
     * An ally with no sect plays cards as an Independent vampire (G00111, LSJ 20020503): the Infernal Servitor [DAI] is
     * not an Anarch, so it can't play Make the Misere [obf], though it may play Obfuscate cards.
     */
    @Test
    void servitorPlaysAsAnIndependent() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "unnamed, The", 6);
        int sv = s.ready("Anna", "Infernal Servitor", 2);
        s.c(sv).mode = 1;
        s.ready("Bob", "Tamoszius", 3);
        s.c(s.g.player(1).zone(Zone.READY).getFirst()).locked = true;
        s.hand("Anna", "Make the Misere");
        s.turn("Anna", Phase.MINION).until("Anna: end the minion phase");
        assertFalse(offered(s, "Anna", "Infernal Servitor plays Make the Misere"), asked(s));
    }

    /**
     * Infernal Pursuit [CEL] adds its card to effects that make you draw up (ANK 20180925-1): Nicomedes shuffles the
     * hand into the library during the combat, and each card drawn up brings an additional card, then a discard down.
     */
    @Test
    void infernalPursuitWithNicomedesDrawingUp() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Catalina Vega", 6);
        s.ready("Anna", "Nicomedes", 5);
        s.ready("Bob", "Tamoszius", 5);
        s.hand("Anna", "Infernal Pursuit", "Dodge", "Dodge", "Dodge", "Dodge", "Dodge", "Dodge");
        s.library("Anna", "Blood Doll", "Blood Doll", "Blood Doll", "Blood Doll", "Blood Doll", "Blood Doll", "Blood Doll",
                "Blood Doll", "Blood Doll", "Blood Doll", "Blood Doll", "Blood Doll", "Blood Doll", "Blood Doll",
                "Blood Doll", "Blood Doll", "Blood Doll", "Blood Doll", "Blood Doll", "Blood Doll");
        s.turn("Anna", Phase.MINION).run("Anna: Catalina Vega bleeds Bob", "Bob: Tamoszius blocks",
                "Anna: play Infernal Pursuit [CEL]", "Anna: use Nicomedes", "Anna: discard Blood Doll");
        String l = log(s);
        int from = l.indexOf("shuffles their library");
        assertTrue(from >= 0, l + asked(s));
        int extras = (l.substring(from).length() - l.substring(from).replace("draws an additional card", "").length())
                / "draws an additional card".length();
        // drawn one at a time from an empty hand: each draw and its additional card count toward the 7, the last one
        // discarded down: four replacements
        assertEquals(4, extras, l);
        assertEquals(7, s.g.player(0).zone(Zone.HAND).size(), l);
    }

    /**
     * A Ghoul Retainer is not the Jar of Skin Eaters' bearer, so it uses the Jar with no blood on it (ANK 20171003),
     * where its employer may not.
     */
    @Test
    void ghoulRetainerUsesAnEmptyJar() {
        Scenario s = Scenario.table("Anna", "Bob");
        int tamoszius = s.ready("Anna", "Tamoszius", 8);
        int kathy = s.ready("Bob", "Kathy Glens", 4);
        s.c(s.on("Bob", "Ghoul Retainer", kathy)).counters = 2;
        int jar = s.on("Bob", "Jar of Skin Eaters", kathy);
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius bleeds Bob", "Bob: Kathy Glens blocks",
                "Bob: Ghoul Retainer uses Jar of Skin Eaters");
        String l = log(s);
        assertFalse(offered(s, "Bob", "strike with Jar of Skin Eaters"), "not by its bearer: " + asked(s));
        assertTrue(l.contains("Ghoul Retainer uses Jar of Skin Eaters"), l + asked(s));
        assertEquals(Zone.TORPOR, s.c(tamoszius).zone(), "the Jar's 3 aggravated: " + l);
        assertEquals(Zone.ASH_HEAP, s.c(jar).zone(), "burned after use: " + l);
    }

    /** Shatter the Gate's counters stay active once its player is ousted (LSJ 20100206-2): Bob still burns 3 pool. */
    @Test
    void shatterTheGateAfterItsPlayerIsOusted() {
        Scenario s = Scenario.table("Anna", "Bob", "Carl");
        int gate = s.card("Anna", "Shatter the Gate", Zone.IN_PLAY);
        s.c(gate).kinds.put("shattered@" + s.seat("Bob"), 1);
        s.pool("Anna", 0);
        s.g.checkOusts();
        assertTrue(s.ousted("Anna"), log(s));
        int pool = s.pool("Bob");
        s.turn("Bob", Phase.UNLOCK).run();
        assertEquals(pool - 3, s.pool("Bob"), log(s));
    }

    /**
     * Barrenness [MAL] reads Orun's +2 capacity for other Methuselahs' cards, added and subtracted before the minimum
     * of 1 (ANK 20180719-1): a 3-capacity Laibon under a Barrenness is a 1-capacity vampire, but not with an Orun.
     */
    @Test
    void barrennessAgainstOrun() {
        for (boolean orun : new boolean[]{false, true}) {
            Scenario s = Scenario.table("Anna", "Bob");
            int baali = s.ready("Anna", "unnamed, The", 6);
            s.on("Anna", "Maleficia", baali);
            s.on("Anna", "Maleficia", baali);
            int kamaria = s.ready("Bob", "Kamaria", 3);
            s.on("Anna", "Barrenness", kamaria);
            if (orun) {
                s.on("Bob", "Orun", kamaria);
            }
            s.hand("Anna", "Barrenness");
            s.turn("Anna", Phase.MINION).until("Anna: end the minion phase");
            assertEquals(!orun, offered(s, "Anna", "unnamed, The plays Barrenness [MAL]"), "Orun " + orun + ": " + asked(s));
        }
    }

    /**
     * Undele returns its cards by name (LSJ 20100917): one named card removed from the ash heap during polling, another
     * copy of it comes back instead.
     */
    @Test
    void undeleReturnsCardsByName() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Undele", 6);
        int first = s.card("Anna", "Gypsies", Zone.ASH_HEAP);
        int second = s.card("Anna", "Gypsies", Zone.ASH_HEAP);
        int other = s.card("Anna", "Raven Spy", Zone.ASH_HEAP);
        s.turn("Anna", Phase.MINION).until("Anna: Undele calls a referendum");
        s.until("Anna: Gypsies");
        s.until("Anna: Raven Spy");
        s.g.move(first, Zone.REMOVED, 0); // removed during polling
        s.run("Anna: Undele: 2 votes for", "Anna: Gypsies");
        assertEquals(Zone.HAND, s.c(second).zone(), "the other copy: " + log(s) + asked(s));
        assertEquals(Zone.HAND, s.c(other).zone(), log(s));
    }

    /** "Put Ilomba on any minion": on one of yours too, also when the others have none. */
    @Test
    void ilombaOnOnesOwnMinion() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Adhiambo", 3);
        int mystic = s.ready("Anna", "Vagabond Mystic", 1);
        int ilomba = s.card("Anna", "Ilomba", Zone.HAND);
        s.turn("Anna", Phase.MINION);
        assertEquals(1, s.labels().stream().filter(o -> o.startsWith("Adhiambo") && o.contains("Ilomba")).count(), s.labels().toString());
        s.run("Anna: Adhiambo plays Ilomba", "Anna: Vagabond Mystic");
        assertEquals(mystic, s.c(ilomba).host(), log(s));
        assertEquals(1, s.c(ilomba).counters, log(s));

        Scenario t = Scenario.table("Anna", "Bob");
        t.ready("Anna", "Adhiambo", 3);
        mystic = t.ready("Anna", "Vagabond Mystic", 1);
        int swarm = t.card("Anna", "Swarm", Zone.HAND);
        t.turn("Anna", Phase.MINION).run("Anna: Adhiambo plays Swarm", "Anna: Anna", "Anna: Vagabond Mystic");
        assertEquals(mystic, t.c(swarm).host(), log(t));
        assertEquals(1, t.c(swarm).counters, log(t));
    }

    /** With one minion card in the ash heap Undele's terms can't be met: "move two minion cards" (G00158). */
    @Test
    void undeleNeedsTwoCards() {
        for (int cards : new int[] {1, 2}) {
            Scenario s = Scenario.table("Anna", "Bob");
            s.ready("Anna", "Undele", 6);
            for (int i = 0; i < cards; i++) {
                s.card("Anna", "Raven Spy", Zone.ASH_HEAP);
            }
            s.turn("Anna", Phase.MINION);
            assertEquals(cards == 2, s.labels().stream().anyMatch(o -> o.startsWith("Undele calls a referendum")), s.labels().toString());
        }
    }

    /** "Choose an ally or retainer. If the acting Laibon is a magaji, choose up to two": the second choice reads the first. */
    @Test
    void theSecretMustBeKeptByAnyLaibon() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Adhiambo", 3);
        s.ready("Bob", "Vagabond Mystic", 1);
        s.hand("Anna", "Secret Must Be Kept, The");
        s.turn("Anna", Phase.MINION);
        assertTrue(s.labels().stream().anyMatch(o -> o.contains("Secret Must Be Kept")), s.labels().toString());
    }

    /** "At the end of that combat, if only one combatant is ready, the controller of the opposing minion burns 1 pool" (Abuse of Power). */
    @Test
    void abuseOfPowerAtTheEndOfItsCombat() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Berenguela, The Vicious", 6);
        int other = s.ready("Bob", "Mister Schwartz", 0);
        s.hand("Anna", "Abuse of Power");
        int pool = s.pool("Bob");
        s.turn("Anna", Phase.MINION).run("Anna: plays Abuse of Power", "Anna: Bob", "Anna: Mister Schwartz");
        assertEquals(Zone.TORPOR, s.c(other).zone(), log(s));
        assertEquals(pool - 1, s.pool("Bob"), log(s));
    }

    /**
     * Lord of Serenity [for] chooses its vampires as it is announced, and fizzles only when none of them is in torpor
     * any more as it resolves (G00080): with one of the two gone it rescues the other; with both gone it fizzles.
     */
    @Test
    void lordOfSerenityFizzlesOnlyWhenAllTargetsAreGone() {
        for (boolean both : new boolean[]{false, true}) {
            Scenario s = Scenario.table("Anna", "Bob");
            s.ready("Anna", "Blanche Hill", 4);
            int ayelech = s.torpor("Anna", "Ayelech", 1);
            int tam = s.torpor("Anna", "Tamoszius", 1);
            s.hand("Anna", "Lord of Serenity");
            s.turn("Anna", Phase.MINION).until("Anna: Blanche Hill plays Lord of Serenity [for]");
            s.until("Anna: Ayelech");
            s.until("Anna: Tamoszius");
            s.g.move(ayelech, Zone.ASH_HEAP, 0);
            if (both) {
                s.g.move(tam, Zone.ASH_HEAP, 0);
            }
            s.run();
            assertEquals(both, log(s).contains("fizzles"), log(s));
            if (!both) {
                assertEquals(Zone.READY, s.c(tam).zone(), log(s));
            }
        }
    }

    /** Safe Passage [obe]'s extra cost on reactions doesn't apply to an imbued's reaction power (ANK 20180805): Discern. */
    @Test
    void safePassageNotOnReactionPowers() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Saulot, The Wanderer", 8);
        int jack = s.ready("Bob", "Jack \"Hannibal137\" Harmon", 4);
        s.on("Bob", "Discern", jack);
        s.hand("Anna", "Safe Passage");
        s.turn("Anna", Phase.MINION).run("Anna: Saulot, The Wanderer hunts", "Anna: play Safe Passage [obe]",
                "Bob: Jack \"Hannibal137\" Harmon blocks", "Bob: use Discern");
        String l = log(s);
        assertTrue(l.contains("Discern"), l + asked(s));
        assertEquals(4, s.c(jack).counters, "no life paid: " + l);
    }

    /**
     * Mikael Birkholm's aim is the first one from the top of his library (LSJ 20100511): with Target Head above Target
     * Vitals, Target Head is offered as he chooses his gun strike, played from the library and not from the hand.
     */
    @Test
    void mikaelBirkholmTakesTheFirstAimFromTheTop() {
        Scenario s = Scenario.table("Anna", "Bob");
        int mikael = s.ready("Anna", "Mikael Birkholm", 4);
        s.on("Anna", ".44 Magnum", mikael);
        s.ready("Bob", "Tamoszius", 8);
        s.library("Anna", "Raven Spy", "Target Head", "Target Vitals");
        s.turn("Anna", Phase.MINION).until("Anna: Mikael Birkholm bleeds Bob");
        s.until("Bob: Tamoszius blocks");
        s.until("Anna: .44 Magnum: 2R damage");
        assertTrue(s.labels().stream().anyMatch(x -> x.contains("Target Head")), s.labels().toString());
        assertFalse(s.labels().stream().anyMatch(x -> x.contains("Target Vitals")), s.labels().toString());
        s.run("Anna: play Target Head");
        String l = log(s);
        assertTrue(l.contains("finds Target Head"), l);
        assertTrue(l.contains("Anna shuffles their library"), l);
        assertEquals(Zone.ASH_HEAP, s.c(s.g.player(0).zone(Zone.ASH_HEAP).stream()
                .filter(c -> s.g.name(c).equals("Target Head")).findFirst().orElseThrow()).zone(), l);
    }

    /**
     * An aim used with Mikael's ability may be moved to the Light Intensifying Goggles on him (LSJ 20100209).
     */
    @Test
    void mikaelBirkholmsAimToTheGoggles() {
        Scenario s = Scenario.table("Anna", "Bob");
        int mikael = s.ready("Anna", "Mikael Birkholm", 4);
        s.on("Anna", ".44 Magnum", mikael);
        int goggles = s.on("Anna", "Light Intensifying Goggles", mikael);
        s.ready("Bob", "Tamoszius", 8);
        s.library("Anna", "Target Vitals");
        s.turn("Anna", Phase.MINION).until("Anna: Mikael Birkholm bleeds Bob");
        s.until("Bob: Tamoszius blocks");
        s.until("Anna: .44 Magnum: 2R damage");
        s.run("Anna: play Target Vitals", "Anna: yes");
        assertTrue(s.c(goggles).stored.stream().anyMatch(c -> s.g.name(c).equals("Target Vitals")), log(s) + asked(s));
    }

    /**
     * Mikael's ability is not used once he has played an aim that was cancelled (LSJ 20100511): one aim each strike,
     * so his library aim stays in the library.
     */
    @Test
    void mikaelBirkholmAfterACancelledAim() {
        Scenario s = Scenario.table("Anna", "Bob");
        int mikael = s.ready("Anna", "Mikael Birkholm", 4);
        s.on("Anna", ".44 Magnum", mikael);
        s.ready("Bob", "Tamoszius", 8);
        s.hand("Anna", "Target Head");
        s.hand("Bob", "Dodge");
        int vitals = s.card("Anna", "Target Vitals", Zone.LIBRARY);
        s.turn("Anna", Phase.MINION).until("Anna: Mikael Birkholm bleeds Bob");
        s.until("Bob: Tamoszius blocks");
        s.until("Anna: .44 Magnum: 2R damage");
        s.run("Anna: play Target Head", "Bob: discard Dodge");
        String l = log(s);
        assertTrue(l.contains("Target Head is cancelled"), l + asked(s));
        assertFalse(l.contains("play Target Vitals"), l);
        assertEquals(1, s.asked.stream().filter(q -> q.kind().equals("combat.strike_chosen")).count(), "one aim each strike: " + l);
    }

    /**
     * Pressing Flesh brings an imbued back as a zombie ally, no imbued any more: no creed and no virtues
     * (LSJ 20100211).
     */
    @Test
    void pressingFleshOnAnImbued() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Abebe", 4);
        int jack = s.card("Bob", "Jack \"Hannibal137\" Harmon", Zone.ASH_HEAP);
        s.c(jack).burnedTurn = 0;
        s.hand("Anna", "Pressing Flesh");
        s.turn("Anna", Phase.MINION).run("Anna: Abebe plays Pressing Flesh [thn]", "Anna: Jack");
        String l = log(s);
        assertEquals(Zone.READY, s.c(jack).zone(), l);
        assertEquals(0, s.g.controller(jack), l);
        assertTrue(s.g.isAlly(jack), l);
        assertFalse(s.g.isImbued(jack), l);
        assertTrue(s.g.clans(jack).isEmpty(), "no creed: " + l);
        assertFalse(s.g.has(jack, com.github.enerccio.vtes.cards.DisciplineLevel.parse("[jud]").orElseThrow()), "no virtues: " + l);
    }

    /**
     * A card burned while it stood for something else (Khazar's Diary's wraith) is not an ally burned from play for
     * Pressing Flesh (LSJ 20100325-2).
     */
    @Test
    void pressingFleshNotOnAPlaceholder() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Abebe", 4);
        int wraith = s.card("Bob", "Gypsies", Zone.ASH_HEAP);
        s.c(wraith).burnedTurn = 0;
        s.c(wraith).wasPlaceholder = true;
        s.hand("Anna", "Pressing Flesh");
        int other = s.card("Anna", "Gypsies", Zone.ASH_HEAP);
        s.c(other).burnedTurn = 0;
        s.turn("Anna", Phase.MINION).until("Anna: Abebe plays Pressing Flesh [thn]");
        assertEquals(List.of("Gypsies"), s.labels(), "only the ally that was no placeholder");
    }

    /**
     * Under The Rising, Kindred Spirits' pool is gained only by a Methuselah who had the Edge or a victory point before
     * the bleed: the Edge the bleed gives comes too late (LSJ 20100206-2).
     */
    @Test
    void theRisingAgainstKindredSpirits() {
        for (boolean edge : new boolean[]{false, true}) {
            Scenario s = Scenario.table("Anna", "Bob", "Cid");
            s.ready("Anna", "Adelaide Davis", 4);
            s.card("Bob", "Rising, The", Zone.IN_PLAY);
            s.hand("Anna", "Kindred Spirits");
            if (edge) {
                s.edge("Anna");
            }
            int before = s.pool("Anna");
            s.turn("Anna", Phase.MINION).run("Anna: Adelaide Davis plays Kindred Spirits", "Anna: Cid");
            String l = log(s);
            assertTrue(l.contains("Cid burns 1 pool"), l + asked(s));
            assertEquals(edge ? before + 1 : before, s.pool("Anna"), "Edge before: " + edge + "\n" + l);
        }
    }

    /**
     * Ousting their prey under The Rising, a Methuselah takes the victory point and then the pool, so the 6 pool are
     * gained (LSJ 20100208).
     */
    @Test
    void theRisingVictoryPointBeforeThePool() {
        Scenario s = Scenario.table("Anna", "Bob", "Cid");
        s.ready("Anna", "Ayelech", 4);
        s.card("Cid", "Rising, The", Zone.IN_PLAY);
        s.edge("Cid");
        int before = s.pool("Anna");
        s.turn("Anna", Phase.MINION);
        s.pool("Bob", 0); // ousted with no bleed, so Anna has neither the Edge nor a victory point before
        s.g.checkOusts();
        String l = log(s);
        assertTrue(s.ousted("Bob"), l);
        assertEquals(before + 6, s.pool("Anna"), l);
    }

    /**
     * Virtuosa [MEL] is played as the action is announced, after the action card is replaced (ANK 20181208): the
     * replacement drawn for Enchant Kindred is the Virtuosa played.
     */
    @Test
    void virtuosaAfterTheActionCardIsReplaced() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Angela Preston", 6);
        s.ready("Bob", "Annazir", 6);
        s.hand("Anna", "Enchant Kindred");
        s.library("Anna", "Virtuosa");
        s.turn("Anna", Phase.MINION).run("Anna: Angela Preston plays Enchant Kindred [pre]", "Anna: play Virtuosa [MEL]");
        String l = log(s);
        assertTrue(l.contains("Virtuosa"), l + asked(s));
        assertFalse(offered(s, "Bob", "Annazir blocks"), "unblockable: " + l + asked(s));
    }

    /**
     * Cards played as the action is announced come before the regular action modifiers and reactions (ANK 20190425):
     * once a stealth card is played, Virtuosa [MEL] is not offered.
     */
    @Test
    void virtuosaBeforeRegularModifiers() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Angela Preston", 6);
        s.ready("Bob", "Annazir", 6);
        s.hand("Anna", "Virtuosa", "Virtuosa");
        s.turn("Anna", Phase.MINION).until("Anna: Angela Preston bleeds Bob");
        assertTrue(s.labels().stream().anyMatch(x -> x.contains("Virtuosa [MEL]")), s.labels().toString());
        s.until("Anna: pass");
        s.until("Bob: Annazir blocks");
        assertFalse(s.labels().stream().anyMatch(x -> x.contains("Virtuosa [MEL]")), s.labels().toString());
    }

    /**
     * Loving Agony [VAL]'s blood to unlock may be paid until combat ends, after the cards played at the end of the round
     * too (ANK 20180618): Lailah unlocks once Carna's Taste of Vitae is through.
     */
    @Test
    void lovingAgonyUnlockUntilTheEndOfCombat() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Carna, The Princess Witch", 7);
        int lailah = s.ready("Bob", "Lailah", 6);
        s.hand("Bob", "Loving Agony");
        s.turn("Anna", Phase.MINION).until("Anna: Carna, The Princess Witch bleeds Bob").until("Bob: Lailah blocks")
                .until("Bob: strike with Loving Agony [VAL]");
        assertTrue(s.c(lailah).locked(), log(s));
        s.run("Bob: unlock");
        String l = log(s);
        assertFalse(s.c(lailah).locked(), l + asked(s));
        assertEquals(6 - 2, s.c(lailah).counters, "the card's blood and the unlock's: " + l);
    }

    /**
     * A card used from an Inscription is not played normally: the vampire may still play its own copy of the same
     * action modifier in that action (ANK 20180627-1).
     */
    @Test
    void inscriptionCardIsNotPlayedNormally() {
        Scenario s = Scenario.table("Anna", "Bob");
        int lauren = s.ready("Anna", "Lauren", 6);
        int ins = s.on("Anna", "Inscription", lauren);
        int stored = s.card("Anna", "Serenading the Kami", Zone.HAND);
        s.g.store(stored, ins);
        s.hand("Anna", "Serenading the Kami");
        s.turn("Anna", Phase.MINION).until("Anna: Lauren bleeds Bob");
        s.until("Anna: play Serenading the Kami [tha] with Lauren from Inscription");
        s.until("Anna: play Serenading the Kami [tha] with Lauren");
        s.run();
        String l = log(s);
        assertEquals(2, l.split("Anna: play Serenading the Kami", -1).length - 1, "both copies: " + l);
        assertEquals(Zone.ASH_HEAP, s.c(ins).zone(), l);
    }

    /**
     * Baal's Bloody Talons doesn't burn a weapon that is out of play as the round ends: Kerrie, turned face down after its
     * ranged strike (LSJ 20100211-2).
     */
    @Test
    void baalsBloodyTalonsNotOnAWeaponOutOfPlay() {
        for (boolean ranged : new boolean[]{true, false}) {
            Scenario s = Scenario.table("Anna", "Bob");
            int kamau = s.ready("Anna", "Kamau Jafari", 6);
            int kerrie = s.on("Anna", "Kerrie", kamau);
            s.ready("Bob", "Tamoszius", 8);
            s.hand("Anna", "Baal's Bloody Talons");
            s.turn("Anna", Phase.MINION).run("Anna: Kamau Jafari bleeds Bob", "Bob: Tamoszius blocks",
                    ranged ? "Anna: Kerrie: strength ranged" : "Anna: Kerrie: strength+1", "Anna: play Baal's Bloody Talons [qui]");
            String l = log(s);
            assertTrue(l.contains("Baal's Bloody Talons"), l + asked(s));
            assertEquals(ranged ? Zone.ON_CARD : Zone.ASH_HEAP, s.c(kerrie).zone(), "ranged: " + ranged + "\n" + l);
        }
    }

    /** Cleave doesn't burn a Dagger out of play at the end of the action, after its ranged strike (LSJ 20100211-2). */
    @Test
    void cleaveNotOnAWeaponOutOfPlay() {
        Scenario s = Scenario.table("Anna", "Bob");
        int pedro = NightsOfReckoningRulingsTest.imbued(s, "Anna", "Pedro Cortez", 1);
        int dagger = s.on("Anna", "Dagger", pedro);
        s.hand("Anna", "Cleave");
        s.ready("Bob", "Tamoszius", 8);
        s.turn("Anna", Phase.MINION).run("Anna: Pedro Cortez bleeds", "Bob: Tamoszius blocks", "Anna: ranged strength damage",
                "Anna: Cleave", "Anna: option:0", "Anna: Dagger");
        String l = log(s);
        assertTrue(l.contains("Cleave"), l + asked(s));
        assertEquals(Zone.ON_CARD, s.c(dagger).zone(), l);
    }

    /**
     * Tension in the Ranks with two minions sent to torpor at once: the acting Methuselah orders the pool burned
     * (LSJ 20090208-2).
     */
    @Test
    void tensionInTheRanksOrderedByTheActingMethuselah() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.card("Bob", "Tension in the Ranks", Zone.IN_PLAY);
        int ayelech = s.ready("Anna", "Ayelech", 1);
        s.on("Anna", ".44 Magnum", ayelech);
        int gerald = s.ready("Bob", "Gerald Windham", 1);
        s.on("Bob", ".44 Magnum", gerald);
        s.turn("Anna", Phase.MINION).run("Anna: Ayelech bleeds Bob", "Bob: Gerald Windham blocks",
                "Anna: .44 Magnum: 2R damage", "Bob: .44 Magnum: 2R damage", "Anna: resolve Tension in the Ranks for Gerald Windham");
        String l = log(s);
        assertEquals(Zone.TORPOR, s.c(ayelech).zone(), l);
        assertEquals(Zone.TORPOR, s.c(gerald).zone(), l);
        assertTrue(l.indexOf("Bob burns 1 pool") < l.indexOf("Anna burns 1 pool"), l);
        assertEquals("Anna", s.asked.stream().filter(q -> q.kind().equals("effect.order"))
                .map(q -> s.g.player(q.seat()).name()).findFirst().orElse(null), l);
    }

    /**
     * Powerbase: Barranquilla at 0 counters may get one from the Church of the Order of St. Blaise before it burns
     * (LSJ 20050105-1); without the Church, it burns.
     */
    @Test
    void barranquillaSavedByTheChurch() {
        for (boolean church : new boolean[]{true, false}) {
            Scenario s = Scenario.table("Anna", "Bob");
            s.ready("Anna", "Ayelech", 3);
            int pb = s.card("Anna", "Powerbase: Barranquilla", Zone.IN_PLAY);
            s.c(pb).counters = 1;
            if (church) {
                s.card("Anna", "Church of the Order of St. Blaise", Zone.IN_PLAY);
            }
            if (church) {
                s.turn("Anna", Phase.UNLOCK).run("Anna: use Powerbase: Barranquilla", "Anna: yes",
                        "Anna: Church of the Order of St. Blaise");
            } else {
                s.turn("Anna", Phase.UNLOCK).run("Anna: use Powerbase: Barranquilla");
            }
            String l = log(s);
            assertEquals(church ? Zone.IN_PLAY : Zone.ASH_HEAP, s.c(pb).zone(), "church: " + church + "\n" + l + asked(s));
            if (church) {
                assertEquals(1, s.c(pb).counters, l + asked(s));
            }
        }
    }

    /**
     * Vlad Tepes chooses how he meets a requirement: he plays Anarch Secession as a prince of a city of his choice, and
     * becomes the baron of that city (PIB 20150306, PIB 20150307).
     */
    @Test
    void vladTepesAsThePrinceOfAnyCity() {
        Scenario s = Scenario.table("Anna", "Bob");
        int vlad = s.ready("Anna", "Vlad Tepes", 10);
        s.hand("Anna", "Anarch Secession");
        s.turn("Anna", Phase.MINION).run("Anna: Vlad Tepes plays Anarch Secession as a prince");
        String l = log(s);
        assertEquals("Anarch", String.valueOf(s.g.sect(vlad)), l + asked(s));
        assertEquals("baron", s.g.title(vlad), l + asked(s));
        assertNotNull(s.g.held(Statics.all(s.g), vlad).city(), l);
    }

    /**
     * Two Methuselahs forcing Mustafa's votes in one referendum: whoever uses the ability last has the final say
     * (LSJ 20090304-2).
     */
    @Test
    void mustafaTheLastForcingHasTheFinalSay() {
        Scenario s = Scenario.table("Anna", "Bob", "Carl");
        int mustafa = s.ready("Anna", "Mustafa, The Heir", 6);
        s.ready("Bob", "Suzanne Kadim", 4);
        s.ready("Carl", "Allanyan Serata", 4);
        s.hand("Anna", "Kine Resources Contested");
        s.turn("Anna", Phase.MINION).run("Anna: Mustafa, The Heir plays Kine Resources Contested");
        for (int i = 0; i < 4; i++) {
            s.until("Anna: 1 point to " + (i % 2 == 0 ? "Bob" : "Carl"));
        }
        s.until("Bob: use Mustafa");
        s.until("Bob: Suzanne Kadim");
        s.until("Bob: Mustafa, The Heir");
        s.until("Bob: votes for");
        s.until("Carl: use Mustafa");
        s.until("Carl: Allanyan Serata");
        s.until("Carl: Mustafa, The Heir");
        s.until("Carl: votes against");
        s.until("Anna: Mustafa, The Heir: 2 votes against");
        String l = log(s);
        Question last = s.asked.stream().filter(q -> q.seat() == 0 && q.kind().equals("referendum.polling"))
                .reduce((a, b) -> b).orElseThrow();
        assertTrue(last.options().stream().noneMatch(o -> o.label().equals("Mustafa, The Heir: 2 votes for")), l + asked(s));
        assertEquals(Boolean.FALSE, s.g.referendum.cast.get("minion:" + mustafa), l + asked(s));
    }

    /**
     * Betrayer's vampire stolen: its new controller burns the pool; contested: nobody does; burned: so is Betrayer
     * (RTR 19941109).
     */
    @Test
    void betrayerFollowsItsVampire() {
        Scenario s = Scenario.table("Anna", "Bob", "Carl");
        s.card("Anna", "Tamoszius", Zone.UNCONTROLLED);
        int tamo = s.ready("Bob", "Tamoszius", 5);
        int betrayer = s.card("Anna", "Betrayer", Zone.HAND);
        s.turn("Anna", Phase.MASTER).run("Anna: play Betrayer", "Anna: Bob", "Anna: Tamoszius");
        s.g.move(tamo, Zone.READY, s.seat("Carl")); // stolen by Carl
        int bob = s.pool("Bob");
        int carl = s.pool("Carl");
        s.turn("Bob", Phase.UNLOCK).run();
        s.turn("Carl", Phase.UNLOCK).run("Carl: no");
        assertEquals(bob, s.pool("Bob"), log(s));
        assertEquals(carl - 1, s.pool("Carl"), log(s));
        s.g.move(tamo, Zone.CONTESTED, s.seat("Carl")); // contested: out of play, nobody pays
        s.turn("Carl", Phase.UNLOCK).run();
        assertEquals(carl - 1, s.pool("Carl"), log(s));
        s.g.move(tamo, Zone.READY, s.seat("Carl"));
        s.g.burn(tamo); // burned with it
        s.turn("Carl", Phase.UNLOCK).run();
        assertEquals(Zone.ASH_HEAP, s.c(betrayer).zone(), log(s));
    }

    /** Business Pressure has give and take: a Methuselah may burn one pool at a time as the others burn theirs (RTR 19960530). */
    @Test
    void businessPressureOnePoolAtATime() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Anneke", 6);
        s.hand("Anna", "Business Pressure", "Kine Resources Contested");
        s.turn("Anna", Phase.MINION).run("Anna: Anneke plays Kine Resources Contested", "Anna: Bob", "Anna: Bob",
                "Anna: Bob", "Anna: Anna", "Anna: play Business Pressure [PRE]", "Anna: burn 1 pool for 3 votes",
                "Bob: burn 1 pool for 2 votes", "Anna: burn 1 pool for 3 votes", "Bob: burn 1 pool for 2 votes");
        String l = log(s);
        assertEquals(2, s.g.log().stream().filter(x -> x.equals("Anna gets 3 votes (Business Pressure)")).count(), l);
        assertEquals(2, s.g.log().stream().filter(x -> x.equals("Bob gets 2 votes (Business Pressure)")).count(), l);
    }

    /**
     * Blessing of the Beast takes its cards from the hand before it is replaced: a Spiritus card drawn as its replacement
     * stays in hand (PIB 20150428).
     */
    @Test
    void blessingOfTheBeastBeforeReplacing() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Sahana", 5);
        int ears = s.card("Anna", "Ears of the Hare", Zone.HAND);
        s.card("Anna", "Blessing of the Beast", Zone.HAND);
        int leap = s.card("Anna", "Leapfrog", Zone.LIBRARY);
        s.turn("Anna", Phase.MASTER).run("Anna: play Blessing of the Beast", "Anna: Sahana", "Anna: yes");
        String l = log(s);
        assertEquals(Zone.STORED, s.c(ears).zone(), l + asked(s));
        assertEquals(Zone.HAND, s.c(leap).zone(), l + asked(s));
    }

    /**
     * Momentary Delay is played after resolution: Freak Drive may come before it, unlocking the vampire before the action
     * continues (LSJ 19981028).
     */
    @Test
    void freakDriveBeforeMomentaryDelay() {
        Scenario s = Scenario.table("Anna", "Bob");
        int arika = s.ready("Anna", "Arika", 8);
        s.ready("Bob", "Agatha", 4);
        s.hand("Anna", "Freak Drive", "Momentary Delay");
        s.turn("Anna", Phase.MINION).run("Anna: Arika bleeds Bob", "Bob: Agatha blocks", "Anna: play Freak Drive [FOR] with Arika",
                "Anna: play Momentary Delay with Arika");
        String l = log(s);
        assertTrue(l.indexOf("Freak Drive") < l.indexOf("Momentary Delay") && l.contains("Momentary Delay"), l + asked(s));
        assertTrue(s.pool("Bob") < 30, l); // the bleed went through
        assertFalse(s.c(arika).locked, l); // unlocked by Freak Drive, the action continued
    }

    /**
     * Ensconced [VIS]: the action fails, but goes on until the end of the combat it starts, with the same acting minion
     * (LSJ 20070217).
     */
    @Test
    void ensconcedKeepsTheActionThroughItsCombat() {
        Scenario s = Scenario.table("Anna", "Bob");
        int leumeah = s.ready("Anna", "Leumeah", 6);
        int ground = s.card("Bob", "Academic Hunting Ground", Zone.IN_PLAY);
        s.ready("Bob", "Obsidian", 5);
        s.hand("Bob", "Ensconced");
        s.hand("Anna", "Smash and Grab");
        s.turn("Anna", Phase.MINION).run("Anna: Leumeah plays Smash and Grab [pot]", "Anna: Academic Hunting Ground",
                "Bob: play Ensconced [VIS]");
        String l = log(s);
        assertTrue(l.contains("combat: Leumeah and Obsidian"), l + asked(s));
        assertTrue(l.indexOf("combat ends") < l.indexOf("the action ends"), "the action runs until the combat ends\n" + l);
        assertEquals(Zone.IN_PLAY, s.c(ground).zone(), l);
    }

    /** Ensconced's action fails even when it was continued as if unblocked (Form of Mist) before (LSJ 20070214-2). */
    @Test
    void ensconcedFailsAContinuedAction() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Ragnar Nordstrom", 6);
        int ground = s.card("Bob", "Academic Hunting Ground", Zone.IN_PLAY);
        int gerald = s.ready("Bob", "Gerald Windham", 3);
        s.on("Bob", "Raven Spy", gerald);
        s.ready("Bob", "Obsidian", 5);
        s.hand("Bob", "Ensconced");
        s.hand("Anna", "Smash and Grab", "Form of Mist");
        s.turn("Anna", Phase.MINION).run("Anna: Ragnar Nordstrom plays Smash and Grab [pot]", "Anna: Academic Hunting Ground",
                "Bob: Gerald Windham blocks", "Anna: Form of Mist [PRO]", "Anna: yes", "Bob: play Ensconced [VIS]");
        String l = log(s);
        assertTrue(l.contains("combat: Ragnar Nordstrom and Obsidian"), l + asked(s));
        assertEquals(Zone.IN_PLAY, s.c(ground).zone(), l);
        assertFalse(l.contains("action with Smash and Grab succeeds"), l);
    }

    /**
     * A contested card on a vampire stored by Descent into Darkness goes out of the contest until the vampire comes back
     * (LSJ 20080816): the rival copy, left alone, turns face up, and the two contest again on its return.
     */
    @Test
    void descentIntoDarknessTakesAContestedCardOut() {
        Scenario s = Scenario.table("Anna", "Bob");
        int black = s.ready("Anna", "Black Wallace", 6);
        int mine = s.on("Anna", "Sengir Dagger", black);
        int bobs = s.on("Bob", "Sengir Dagger", s.ready("Bob", "Gerald Windham", 3));
        s.g.toContest(mine);
        s.g.toContest(bobs);
        s.hand("Anna", "Descent into Darkness");
        s.turn("Anna", Phase.MINION).run("Anna: Black Wallace plays Descent into Darkness");
        String l = log(s);
        assertEquals(Zone.STORED, s.c(black).zone(), l + asked(s));
        assertEquals(Zone.ON_CARD, s.c(mine).zone(), l);
        assertEquals(black, s.c(mine).host, l);
        s.turn("Bob", Phase.UNLOCK).run();
        assertEquals(Zone.ON_CARD, s.c(bobs).zone(), "alone, Bob's copy turns face up\n" + log(s));
        s.turn("Anna", Phase.INFLUENCE).run("Anna: use Descent into Darkness", "Anna: yes");
        l = log(s);
        assertEquals(Zone.READY, s.c(black).zone(), l + asked(s));
        assertEquals(Zone.CONTESTED, s.c(mine).zone(), l);
        assertEquals(Zone.CONTESTED, s.c(bobs).zone(), l);
    }

    /**
     * Several "if blocked" effects (Phantasmagoria [PRE], Aching Beauty) are ordered by the acting Methuselah, before any
     * other card or effect (G00105, ANK 20220116).
     */
    @Test
    void ifBlockedEffectsOrderedByTheActingMethuselah() {
        Scenario s = Scenario.table("Anna", "Bob");
        int ayelech = s.ready("Anna", "Ayelech", 3);
        int ph = s.on("Bob", "Phantasmagoria", ayelech);
        s.c(ph).mode = 1; // [PRE]
        s.on("Anna", "Aching Beauty", ayelech);
        s.ready("Bob", "Gerald Windham", 3);
        s.turn("Anna", Phase.MINION).run("Anna: Ayelech bleeds Bob", "Bob: Gerald Windham blocks",
                "Anna: resolve Phantasmagoria");
        String l = log(s);
        Question q = s.asked.stream().filter(x -> x.kind().equals("effect.order")).findFirst().orElse(null);
        assertNotNull(q, l + asked(s));
        assertEquals(0, q.seat(), l);
    }

    /**
     * Slake the Thirst after several gains of blood from one card (Redistribution): its player chooses which it answers
     * (LSJ 20100203), and [SAN] is played after the action's resolution (LSJ 20100325).
     */
    @Test
    void slakeTheThirstChoosesTheGain() {
        Scenario s = Scenario.table("Anna", "Bob");
        int ilse = s.ready("Anna", "Ilse", 2);
        s.ready("Anna", "Truman", 4);
        int karl = s.ready("Anna", "Karl", 1);
        s.hand("Anna", "Redistribution", "Slake the Thirst");
        s.turn("Anna", Phase.MINION).run("Anna: Ilse plays Redistribution [SAN]", "Anna: move 1 blood from Truman to Ilse",
                "Anna: move 1 blood from Truman to Ilse", "Anna: done", "Anna: play Slake the Thirst [SAN] with Ilse", "Anna: Karl",
                "Anna: Karl gains 2 blood");
        String l = log(s);
        assertEquals(5, s.c(ilse).counters, l + asked(s));
        assertEquals(3, s.c(karl).counters, l + asked(s));
    }

    /** Slake the Thirst [san] twice on one gain of blood (Taste of Vitae) (LSJ 20100206-2). */
    @Test
    void slakeTheThirstTwiceOnOneGain() {
        Scenario s = Scenario.table("Anna", "Bob");
        int ilse = s.ready("Anna", "Ilse", 2);
        int truman = s.ready("Anna", "Truman", 1);
        s.ready("Bob", "Gerald Windham", 3);
        s.hand("Anna", "Taste of Vitae", "Slake the Thirst", "Slake the Thirst");
        s.turn("Anna", Phase.MINION).run("Anna: Ilse bleeds Bob", "Bob: Gerald Windham blocks",
                "Anna: play Taste of Vitae with Ilse", "Anna: play Slake the Thirst [san] with Ilse", "Anna: Truman",
                "Anna: play Slake the Thirst [san] with Ilse", "Anna: Truman");
        String l = log(s);
        assertEquals(3, s.c(truman).counters, l + asked(s));
    }

    /** Slake the Thirst [SAN] after a diablerie, before its blood hunt (ANK 20201228). */
    @Test
    void slakeTheThirstAfterADiablerie() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Ilse", 1);
        int truman = s.ready("Anna", "Truman", 1);
        s.torpor("Bob", "Gerald Windham", 3);
        s.hand("Anna", "Slake the Thirst");
        s.turn("Anna", Phase.MINION).run("Anna: Ilse diablerises Gerald Windham",
                "Anna: play Slake the Thirst [SAN] with Ilse", "Anna: Truman");
        String l = log(s);
        assertEquals(4, s.c(truman).counters, l + asked(s));
        assertTrue(l.indexOf("Slake the Thirst") < l.indexOf("blood hunt"), l);
    }

    /** Slake the Thirst [SAN] answers the blood Perfectionist gives after the action's resolution (LSJ 20100325). */
    @Test
    void slakeTheThirstAfterPerfectionist() {
        Scenario s = Scenario.table("Anna", "Bob");
        int ilse = s.ready("Anna", "Ilse", 2);
        s.on("Anna", "Perfectionist", ilse);
        int truman = s.ready("Anna", "Truman", 1);
        s.hand("Anna", "Slake the Thirst");
        s.turn("Anna", Phase.MINION).run("Anna: Ilse bleeds Bob", "Anna: use Perfectionist",
                "Anna: play Slake the Thirst [SAN] with Ilse", "Anna: Truman");
        String l = log(s);
        assertEquals(2, s.c(truman).counters, l + asked(s));
    }

    /**
     * Damage done at once to Ilomba and its bearer (Body of Sun): the controller chooses the order (LSJ 20090617-2), here
     * the bearer's damage resolution first, Ilomba's loss of its blood after.
     */
    @Test
    void ilombaAfterItsBearersDamage() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Ragnar Nordstrom", 6);
        int obsidian = s.ready("Bob", "Obsidian", 5);
        int ilomba = s.on("Bob", "Ilomba", obsidian);
        s.c(ilomba).counters = 1;
        s.hand("Anna", "Body of Sun");
        s.turn("Anna", Phase.MINION).run("Anna: Ragnar Nordstrom bleeds Bob", "Bob: Obsidian blocks",
                "Anna: strike with Body of Sun [PRO]", "Bob: Obsidian's damage first");
        String l = log(s);
        Question q = s.asked.stream().filter(x -> x.kind().equals("damage.order")).findFirst().orElse(null);
        assertNotNull(q, l + asked(s));
        assertEquals(1, q.seat(), l);
        assertTrue(l.indexOf("in Ilomba's place") > l.indexOf("Obsidian takes"), l);
    }

    /**
     * Strix [STR]: the bleed burns no pool but is successful, the Edge gained; the action resolves before the combat, and
     * the effects after resolution come after it (ANK 20200221).
     */
    @Test
    void strixAfterTheBleedResolves() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Ayelech", 3);
        int unnamed = s.ready("Bob", "unnamed, The", 6);
        s.on("Bob", "Striga", unnamed);
        s.on("Bob", "Striga", unnamed);
        s.hand("Bob", "Strix");
        s.turn("Anna", Phase.MINION).run("Anna: Ayelech bleeds Bob", "Bob: pass", "Bob: no block", "Bob: pass",
                "Bob: play Strix [STR] with unnamed, The");
        String l = log(s);
        assertTrue(l.contains("combat: unnamed, The and Ayelech") || l.contains("combat: Ayelech and unnamed, The"), l + asked(s));
        assertEquals(30, s.pool("Bob"), l);
        assertEquals(0, s.g.edge, l);
        assertTrue(l.indexOf("succeeds") < l.indexOf("combat:"), l);
    }
}
