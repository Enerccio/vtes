package com.github.enerccio.vtes.engine;

import org.junit.jupiter.api.Test;

import static com.github.enerccio.vtes.engine.AnarchsRulingsTest.offered;
import static com.github.enerccio.vtes.engine.DeckRulingsTest.log;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The rulings of the Bloodlines cards (2001) that no other scenario covers, one scenario each. */
class BloodlinesRulingsTest {

    static int line(Scenario s, String text) {
        for (int i = 0; i < s.g.log.size(); i++) {
            if (s.g.log.get(i).contains(text)) {
                return i;
            }
        }
        return -1;
    }

    /** Absorb the Mind is played against a vampire with no blood (RTR 20010711). */
    @Test
    void absorbTheMindAgainstAnEmptyVampire() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Béatrice L'Angou", 5);
        s.ready("Bob", "Kathy Glens", 0);
        s.hand("Anna", "Absorb the Mind");
        s.turn("Anna", Phase.MINION).run("Anna: Béatrice L'Angou bleeds Bob", "Bob: Kathy Glens blocks");
        assertTrue(offered(s, "Anna", "Absorb the Mind [MYT]"), log(s));
    }

    /** Armor of Terra at [vis] is played by a Gargoyle that is not a slave (LSJ 20011204-2). */
    @Test
    void armorOfTerraByANonSlaveGargoyle() {
        Scenario s = Scenario.table("Anna", "Bob");
        int obsidian = s.ready("Anna", "Obsidian", 5);
        int armor = s.card("Anna", "Armor of Terra", Zone.HAND);
        s.turn("Anna", Phase.MINION).run("Anna: Obsidian plays Armor of Terra [VIS]");
        assertEquals(obsidian, s.c(armor).host(), log(s));
    }

    /** Blissful Agony [val]: its damage is environmental, so Nephandus doesn't reduce it (RTR 19970630). */
    @Test
    void blissfulAgonyIsEnvironmental() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Ariel", 5);
        int nephandus = s.ready("Bob", "Nephandus", 0);
        s.c(nephandus).counters = 4;
        s.hand("Anna", "Blissful Agony");
        s.turn("Anna", Phase.MINION).run("Anna: Ariel bleeds Bob", "Bob: Nephandus blocks",
                "Anna: play Blissful Agony [val] with Ariel");
        assertEquals(4 - 1, s.c(nephandus).counters, "the hand strike reduced to 0, the card's point not: " + log(s));
    }

    /** Blissful Agony [val]: its damage gets through a dodge (RTR 19941109). */
    @Test
    void blissfulAgonyThroughADodge() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Ariel", 5);
        int kathy = s.ready("Bob", "Kathy Glens", 5);
        s.hand("Anna", "Blissful Agony");
        s.hand("Bob", "Side Strike");
        s.turn("Anna", Phase.MINION).run("Anna: Ariel bleeds Bob", "Bob: Kathy Glens blocks",
                "Anna: play Blissful Agony [val] with Ariel", "Bob: strike with Side Strike [cel]");
        assertTrue(log(s).contains("dodges"), log(s));
        assertEquals(5 - 1, s.c(kathy).counters, "the card's point, mended: " + log(s));
    }

    /** Blissful Agony [VAL] is not played against an ally (PIB 20111105). */
    @Test
    void blissfulAgonyNotAgainstAnAlly() {
        Scenario s = Scenario.table("Anna", "Bob", "Carl");
        s.ready("Anna", "Ariel", 5);
        int nephandus = s.ready("Bob", "Nephandus", 0);
        s.c(nephandus).counters = 4;
        s.ready("Carl", "Tamoszius", 4);
        s.hand("Anna", "Blissful Agony");
        s.turn("Anna", Phase.MINION).run("Anna: Ariel bleeds Bob", "Bob: Nephandus blocks");
        assertFalse(offered(s, "Anna", "Blissful Agony [VAL]"), log(s));
    }

    /** Blissful Agony [VAL]: the opposing vampire goes first in the new combat (LSJ 20011214-3); dodged, no new combat (LSJ 20051020). */
    @Test
    void blissfulAgonyNewCombat() {
        Scenario s = Scenario.table("Anna", "Bob", "Carl");
        s.ready("Anna", "Ariel", 5);
        s.ready("Bob", "Kathy Glens", 5);
        s.ready("Carl", "Tamoszius", 4);
        s.hand("Anna", "Blissful Agony");
        s.turn("Anna", Phase.MINION).run("Anna: Ariel bleeds Bob", "Bob: Kathy Glens blocks",
                "Anna: strike with Blissful Agony [VAL]", "Anna: Tamoszius");
        assertTrue(log(s).contains("combat: Kathy Glens and Tamoszius"), log(s));

        Scenario t = Scenario.table("Anna", "Bob", "Carl");
        t.ready("Anna", "Ariel", 5);
        t.ready("Bob", "Kathy Glens", 5);
        t.ready("Carl", "Tamoszius", 4);
        t.hand("Anna", "Blissful Agony");
        t.hand("Bob", "Side Strike");
        t.turn("Anna", Phase.MINION).run("Anna: Ariel bleeds Bob", "Bob: Kathy Glens blocks",
                "Anna: strike with Blissful Agony [VAL]", "Bob: strike with Side Strike [cel]");
        assertFalse(log(t).contains("combat: Kathy Glens and Tamoszius"), log(t));
    }

    /** Bond with the Mountain [vis]: combat ends and both combatants unlock (RTR 19970630). */
    @Test
    void bondWithTheMountainUnlocksBoth() {
        Scenario s = Scenario.table("Anna", "Bob");
        int kathy = s.ready("Anna", "Kathy Glens", 5);
        int obsidian = s.ready("Bob", "Obsidian", 5);
        s.hand("Bob", "Bond with the Mountain");
        s.turn("Anna", Phase.MINION).run("Anna: Kathy Glens bleeds Bob", "Bob: Obsidian blocks",
                "Bob: strike with Bond with the Mountain [vis]");
        assertFalse(s.c(kathy).locked, log(s));
        assertFalse(s.c(obsidian).locked, log(s));
    }

    /** Conscripted Statue [vis]: its damage is environmental (RTR 19970630): Nephandus doesn't reduce it. */
    @Test
    void conscriptedStatueIsEnvironmental() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Obsidian", 5);
        int nephandus = s.ready("Bob", "Nephandus", 0);
        s.c(nephandus).counters = 4;
        s.hand("Anna", "Conscripted Statue");
        s.turn("Anna", Phase.MINION).run("Anna: Obsidian bleeds Bob", "Bob: Nephandus blocks",
                "Anna: play Conscripted Statue [vis] with Obsidian");
        assertEquals(4 - 1, s.c(nephandus).counters, log(s));
    }

    /** Create Gargoyle, Defender of the Haven and Soul of the Earth need a Tremere or a Tremere antitribu (ANK 20190203). */
    @Test
    void gargoyleCardsByATremereAntitribu() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Brooke", 5);
        s.ready("Anna", "Pugfar", 5);
        s.hand("Anna", "Create Gargoyle", "Defender of the Haven", "Soul of the Earth");
        s.turn("Anna", Phase.MINION);
        for (String card : new String[] {"Create Gargoyle", "Defender of the Haven", "Soul of the Earth"}) {
            assertTrue(s.labels().contains("Brooke plays " + card), card + ": " + s.labels());
        }
    }

    /** Panacea [aus] and Rayzeel's Song [ani] burn blood: not played by a vampire without it (ANK 20210226). */
    @Test
    void panaceaAndRayzeelNeedTheBlood() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Ariel", 0);
        int nephandus = s.ready("Anna", "Nephandus", 0);
        s.c(nephandus).counters = 4;
        s.c(nephandus).locked = true;
        s.ready("Anna", "Tamoszius", 4);
        s.hand("Anna", "Panacea", "Rayzeel's Song");
        s.turn("Anna", Phase.MINION);
        assertFalse(s.labels().stream().anyMatch(l -> l.startsWith("Ariel plays Panacea [aus]")), s.labels().toString());
        assertFalse(s.labels().stream().anyMatch(l -> l.startsWith("Ariel plays Rayzeel's Song [ani]")), s.labels().toString());
    }

    /** What an action card says is burned "to" do something is paid when its action succeeds, before the effect (Rulebook p. 25): Panacea [aus], Enticement. */
    @Test
    void theCostInAnActionCardsTextIsPaid() {
        Scenario s = Scenario.table("Anna", "Bob");
        int ariel = s.ready("Anna", "Ariel", 6);
        int young = s.ready("Anna", "Tamoszius", 3);
        s.c(young).locked = true;
        s.hand("Anna", "Panacea");
        s.turn("Anna", Phase.MINION).run("Anna: Ariel plays Panacea [aus]", "Anna: Tamoszius");
        assertEquals(5, s.c(ariel).counters, log(s));
        assertFalse(s.c(young).locked, log(s));

        Scenario t = Scenario.table("Anna", "Bob");
        t.ready("Anna", "Cao Nguyen", 3);
        t.ready("Bob", "Kathy Glens", 5);
        t.edge("Anna");
        t.hand("Anna", "Enticement");
        Scenario blocked = Scenario.table("Anna", "Bob");
        blocked.ready("Anna", "Cao Nguyen", 3);
        blocked.ready("Bob", "Kathy Glens", 5);
        blocked.edge("Anna");
        blocked.hand("Anna", "Enticement");
        t.turn("Anna", Phase.MINION).run("Anna: Cao Nguyen plays Enticement [SER]", "Anna: Bob");
        assertEquals(27, t.pool("Bob"), log(t));
        assertNull(t.edge(), log(t));
        blocked.turn("Anna", Phase.MINION).run("Anna: Cao Nguyen plays Enticement [SER]", "Anna: Bob", "Bob: Kathy Glens blocks");
        assertEquals(30, blocked.pool("Bob"), log(blocked));
        assertEquals("Anna", blocked.edge(), "a blocked action is not paid for: " + log(blocked));
    }

    /**
     * The cost in an action card's text as any other: only who can pay it takes the action (Rulebook p. 8), and when it can't be
     * paid any more as the action succeeds, there is no effect (G00077).
     */
    @Test
    void theCostInAnActionCardsTextMustBePayable() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Ariel", 0);
        s.c(s.ready("Anna", "Tamoszius", 3)).locked = true;
        s.hand("Anna", "Panacea");
        s.turn("Anna", Phase.MINION);
        assertTrue(s.labels().stream().noneMatch(o -> o.contains("Panacea")), s.labels().toString());

        Scenario t = Scenario.table("Anna", "Bob");
        int ariel = t.ready("Anna", "Ariel", 1);
        int young = t.ready("Anna", "Tamoszius", 3);
        t.c(young).locked = true;
        t.hand("Anna", "Panacea");
        t.turn("Anna", Phase.MINION).until("Anna: Ariel plays Panacea [aus]").until("Anna: Tamoszius");
        t.c(ariel).counters = 0;
        t.run();
        assertTrue(log(t).contains("its cost can't be paid in full"), log(t));
        assertTrue(t.c(young).locked, log(t));

        // it fizzles for its target: the cost is paid (G00078)
        Scenario u = Scenario.table("Anna", "Bob");
        ariel = u.ready("Anna", "Ariel", 2);
        young = u.ready("Anna", "Tamoszius", 3);
        u.c(young).locked = true;
        u.hand("Anna", "Panacea");
        u.turn("Anna", Phase.MINION).until("Anna: Ariel plays Panacea [aus]").until("Anna: Tamoszius");
        u.g.burn(young);
        u.run();
        assertTrue(log(u).contains("fizzles"), log(u));
        assertEquals(1, u.c(ariel).counters, log(u));
    }

    /** "Pariah cannot take undirected actions other than hunting": one with a cost of X (Bloodlust) neither. */
    @Test
    void pariahTakesNoUndirectedActionOfX() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Pariah", 4);
        s.hand("Anna", "Bloodlust");
        s.turn("Anna", Phase.MINION);
        assertTrue(s.labels().stream().noneMatch(o -> o.contains("Bloodlust")), s.labels().toString());
    }

    /** Riddle Phantastique with no counters burns at once (LSJ 20070307). */
    @Test
    void riddlePhantastiqueWithNoCounters() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Tamoszius", 4);
        int kathy = s.ready("Bob", "Kathy Glens", 4);
        int riddle = s.on("Anna", "Riddle Phantastique", kathy);
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius hunts");
        assertEquals(Zone.ASH_HEAP, s.c(riddle).zone(), log(s));
    }

    /** Withering's -1 strength doesn't touch the opposing strike of the same round (LSJ 20020211). */
    @Test
    void witheringNotOnTheCurrentStrike() {
        Scenario s = Scenario.table("Anna", "Bob");
        int tamoszius = s.ready("Anna", "Tamoszius", 4);
        int schwartz = s.ready("Bob", "Mister Schwartz", 6);
        s.hand("Bob", "Withering");
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius bleeds Bob", "Bob: Mister Schwartz blocks",
                "Bob: strike with Withering [thn]");
        assertEquals(6 - 1, s.c(schwartz).counters, "Tamoszius's hand strike at full strength: " + log(s));
        assertEquals(4 - 1, s.c(tamoszius).counters, log(s));
    }

    /** Sargon's Edge comes after the action, after its referendum (LSJ 20011222). */
    @Test
    void sargonGetsTheEdgeAfterTheReferendum() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Sargon", 5);
        s.hand("Anna", "Kine Resources Contested");
        s.turn("Anna", Phase.MINION).run("Anna: Sargon plays Kine Resources Contested",
                "Anna: 1 point to Bob", "Anna: 1 point to Bob", "Anna: 1 point to Bob", "Anna: 1 point to Anna",
                "Anna: Kine Resources Contested: 1 vote for");
        assertEquals(s.seat("Anna"), s.g.edge, log(s));
        int referendum = line(s, "the referendum");
        int edge = line(s, "Anna gains the Edge");
        assertTrue(referendum >= 0 && edge > referendum, log(s));
    }

    /** Terry's press is used only in the press step (PIB 20150121). */
    @Test
    void terryPressOnlyInThePressStep() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Tamoszius", 4);
        s.ready("Bob", "Terry", 5);
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius bleeds Bob", "Bob: Terry blocks");
        assertTrue(s.asked.stream().anyMatch(q -> q.options().stream().anyMatch(o -> o.label().contains("use Terry"))), log(s));
        assertTrue(s.asked.stream().filter(q -> q.options().stream().anyMatch(o -> o.label().contains("use Terry")))
                .allMatch(q -> q.kind().contains("press")), s.asked.toString());
    }

    /** Howler may equip a weapon but not use it (LSJ 20100321). */
    @Test
    void howlerEquipsButCannotStrikeWithAWeapon() {
        Scenario s = Scenario.table("Anna", "Bob");
        int howler = s.ready("Anna", "Howler", 6);
        int magnum = s.card("Anna", ".44 Magnum", Zone.HAND);
        s.ready("Bob", "Kathy Glens", 5);
        s.turn("Anna", Phase.MINION).run("Anna: Howler equips with .44 Magnum");
        assertEquals(howler, s.c(magnum).host(), log(s));
        s.c(howler).locked = false;
        s.turn("Anna", Phase.MINION, s.g.turnNumber).run("Anna: Howler bleeds Bob", "Bob: Kathy Glens blocks");
        assertFalse(offered(s, "Anna", ".44 Magnum: 2R damage"), log(s));
    }

    /** The Baron is not a baron: no card requiring one (PIB 20151116). */
    @Test
    void theBaronIsNoBaron() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Tamoszius", 4);
        s.ready("Bob", "Baron, The", 5);
        s.hand("Bob", "Organized Resistance");
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius bleeds Bob");
        assertFalse(offered(s, "Bob", "Organized Resistance"), log(s));
    }

    /** Synesios doesn't let his player play a second out-of-turn master card before their master phase (ANK 20191004). */
    @Test
    void synesiosOneOutOfTurnMaster() {
        Scenario s = Scenario.table("Anna", "Bob", "Carl");
        s.ready("Anna", "Tamoszius", 5);
        s.ready("Bob", "Kathy Glens", 5);
        s.ready("Carl", "Synesios", 5);
        s.g.player(s.seat("Carl")).outOfTurnPlayed = true;
        s.hand("Carl", "Frenzy");
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius bleeds Bob", "Bob: Kathy Glens blocks");
        assertFalse(offered(s, "Carl", "Frenzy"), log(s));
    }

    /** Krassimir's escape ends the action at resolution: the same action can't be taken again this turn (LSJ 20011202-2). */
    @Test
    void krassimirsEscapeIsResolved() {
        Scenario s = Scenario.table("Anna", "Bob");
        int krassimir = s.ready("Anna", "Krassimir", 6);
        s.ready("Bob", "Kathy Glens", 5);
        s.card("Bob", "Lauren", Zone.UNCONTROLLED);
        s.hand("Anna", "Govern the Unaligned", "Govern the Unaligned");
        s.turn("Anna", Phase.MINION).run("Anna: Krassimir plays Govern the Unaligned [dom]", "Bob: Kathy Glens blocks",
                "Anna: use Krassimir");
        assertFalse(s.c(krassimir).locked, log(s));
        assertFalse(s.labels().stream().anyMatch(l -> l.startsWith("Krassimir plays Govern the Unaligned")), s.labels().toString());
    }

    /**
     * Echo of Harmonies [mel]: only by the acting minion's controller (LSJ 19990425), by a locked vampire too
     * (LSJ 19980210), one copy for each of their vampires (ANK 20200515).
     */
    @Test
    void echoOfHarmoniesByTheActingMethuselahsVampires() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Tamoszius", 3);
        int cat = s.ready("Anna", "Angela Preston", 4);
        s.c(cat).locked = true;
        s.ready("Anna", "Delilah Monroe", 4);
        s.ready("Bob", "Kathy Glens", 4);
        s.hand("Anna", "Kine Resources Contested", "Echo of Harmonies", "Echo of Harmonies");
        s.hand("Bob", "Echo of Harmonies");
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius plays Kine Resources Contested",
                "Anna: 1 point to Bob", "Anna: 1 point to Bob", "Anna: 1 point to Bob", "Anna: 1 point to Anna",
                "Anna: play Echo of Harmonies [mel] with Angela Preston", "Anna: play Echo of Harmonies [mel] with Delilah Monroe");
        assertFalse(offered(s, "Bob", "Echo of Harmonies"), log(s));
        assertEquals(2, s.g.log().stream().filter(l -> l.contains("play Echo of Harmonies [mel]")).count(), log(s));
    }
    /** Madrigal [MEL]: nothing if its vampire abstains (LSJ 20020123). */
    @Test
    void madrigalNothingWhenAbstaining() {
        Scenario s = Scenario.table("Anna", "Bob");
        int tam = s.ready("Anna", "Tamoszius", 3);
        int angela = s.ready("Bob", "Angela Preston", 4);
        s.hand("Anna", "Kine Resources Contested");
        s.hand("Bob", "Madrigal");
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius plays Kine Resources Contested", "Bob: no block",
                "Anna: 1 point to Bob", "Anna: 1 point to Bob", "Anna: 1 point to Bob", "Anna: 1 point to Anna",
                "Bob: play Madrigal [MEL] with Angela Preston", "Anna: Kine Resources Contested: 1 vote for");
        assertTrue(log(s).contains("Madrigal"), log(s));
        assertEquals(4, s.c(angela).counters, "nothing gained: " + log(s));
        assertEquals(3, s.c(tam).counters, "no blood burned: " + log(s));
    }

    /** Madrigal [MEL] as an action modifier: the acting vampire, voting, agrees with itself and gains 1 blood (LSJ 20020123). */
    @Test
    void madrigalActingVampireGains() {
        Scenario s = Scenario.table("Anna", "Bob");
        int angela = s.ready("Anna", "Angela Preston", 4);
        s.hand("Anna", "Kine Resources Contested", "Madrigal");
        s.turn("Anna", Phase.MINION).run("Anna: Angela Preston plays Kine Resources Contested",
                "Anna: 1 point to Bob", "Anna: 1 point to Bob", "Anna: 1 point to Bob", "Anna: 1 point to Anna",
                "Anna: play Madrigal [MEL] with Angela Preston", "Anna: Angela Preston: 2 votes for");
        assertEquals(4 + 1, s.c(angela).counters, log(s));
    }

    /** Lapse [TEM]: the opposing minion cannot strike, so it cannot use a strike's maneuver either (LSJ 20001126). */
    @Test
    void lapseNoStrikeManeuver() {
        Scenario s = Scenario.table("Anna", "Bob");
        int kathy = s.ready("Anna", "Kathy Glens", 4);
        s.on("Anna", ".44 Magnum", kathy);
        s.ready("Bob", "Krassimir", 6);
        s.hand("Bob", "Lapse");
        s.turn("Anna", Phase.MINION).run("Anna: Kathy Glens bleeds Bob", "Bob: Krassimir blocks",
                "Bob: play Lapse [TEM] with Krassimir");
        assertTrue(log(s).contains("Lapse"), log(s));
        assertFalse(offered(s, "Anna", ".44 Magnum: maneuver"), log(s));
    }

    /** Internal Recursion is played before combat begins (LSJ 20020204). */
    @Test
    void internalRecursionBeforeCombat() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Kathy Glens", 4);
        s.ready("Bob", "Krassimir", 6);
        s.hand("Bob", "Internal Recursion");
        s.turn("Anna", Phase.MINION).run("Anna: Kathy Glens bleeds Bob", "Bob: Krassimir blocks",
                "Bob: play Internal Recursion [pre] with Krassimir");
        String l = log(s);
        assertTrue(line(s, "Internal Recursion") >= 0 && line(s, "Internal Recursion") < line(s, "combat: "), l);
    }

    /** Internal Recursion [pre]: ending combat with another strike doesn't unlock the blocker (RTR 20020501). */
    @Test
    void internalRecursionOnlyItsOwnStrikeUnlocks() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Kathy Glens", 4);
        int kr = s.ready("Bob", "Krassimir", 6);
        s.hand("Bob", "Internal Recursion", "Majesty");
        s.turn("Anna", Phase.MINION).run("Anna: Kathy Glens bleeds Bob", "Bob: Krassimir blocks",
                "Bob: play Internal Recursion [pre] with Krassimir", "Bob: strike with Majesty");
        assertTrue(log(s).contains("combat ends"), log(s));
        assertTrue(s.c(kr).locked, log(s));
    }

    /** Improvised Flamethrower: ranged damage on its bearer at long range, the range set by an effect, burns it (LSJ 20040802). */
    @Test
    void improvisedFlamethrowerAtLongRange() {
        Scenario s = Scenario.table("Anna", "Bob");
        int kathy = s.ready("Anna", "Kathy Glens", 4);
        int fl = s.on("Anna", "Improvised Flamethrower", kathy);
        int sargon = s.ready("Bob", "Sargon", 6);
        s.on("Bob", ".44 Magnum", sargon);
        s.hand("Bob", "Fear of the Void Below");
        s.turn("Anna", Phase.MINION).run("Anna: Kathy Glens bleeds Bob", "Bob: Sargon blocks",
                "Bob: play Fear of the Void Below [dai] with Sargon", "Anna: hand strike", "Bob: .44 Magnum: 2R damage");
        assertTrue(log(s).contains("range: long"), log(s));
        assertEquals(Zone.ASH_HEAP, s.c(fl).zone(), log(s));
    }

    /** Fear of the Void Below [dai] sets the range at once: long in its round (LSJ 20100709). */
    @Test
    void fearOfTheVoidSetsTheRangeAtOnce() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Kathy Glens", 4);
        s.ready("Bob", "Sargon", 6);
        s.hand("Bob", "Fear of the Void Below");
        s.turn("Anna", Phase.MINION).run("Anna: Kathy Glens bleeds Bob", "Bob: Sargon blocks",
                "Bob: play Fear of the Void Below [dai] with Sargon");
        assertTrue(log(s).contains("range: long"), log(s));
        assertFalse(log(s).contains("range: close"), log(s));
    }

    /** Feline Saboteur [ANI][OBF]: the discard, then the four cards burned, then the replacement (ANK 20180725). */
    @Test
    void felineSaboteurOrder() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Cybele", 10);
        s.hand("Anna", "Feline Saboteur");
        s.hand("Bob", "Deflection");
        s.library("Bob", "Kine Resources Contested", "Majesty", "Telepathic Tracking", "Lapse", "Madrigal", "Withering");
        s.turn("Anna", Phase.MINION).run("Anna: Cybele plays Feline Saboteur [ANI][OBF]", "Anna: Bob");
        String l = log(s);
        assertTrue(s.g.players.get(1).cards(Zone.HAND).stream().anyMatch(c -> s.g.name(c).equals("Madrigal")), l);
    }

    /** Bond with the Mountain [vis]: the unlocks stay if the combat goes on (Telepathic Tracking, RTR 20020501). */
    @Test
    void bondWithTheMountainUnlocksIfCombatContinues() {
        Scenario s = Scenario.table("Anna", "Bob");
        int carna = s.ready("Anna", "Carna, The Princess Witch", 7);
        int obsidian = s.ready("Bob", "Obsidian", 5);
        s.hand("Anna", "Telepathic Tracking");
        s.hand("Bob", "Bond with the Mountain");
        s.turn("Anna", Phase.MINION).run("Anna: Carna, The Princess Witch bleeds Bob", "Bob: Obsidian blocks",
                "Bob: strike with Bond with the Mountain [vis]", "Anna: play Telepathic Tracking [AUS] with Carna, The Princess Witch");
        assertTrue(log(s).contains("instead of the end of combat"), log(s));
        assertFalse(s.c(carna).locked, log(s));
        assertFalse(s.c(obsidian).locked, log(s));
    }

    /** Ashes to Ashes [for] can't be played when the blood hunt burns the vampire (LSJ 20070417). */
    @Test
    void ashesToAshesNotOnTheBloodHunt() {
        Scenario s = Scenario.table("Anna", "Bob");
        int ariel = s.ready("Anna", "Ariel", 4);
        s.torpor("Bob", "Kathy Glens", 2);
        s.hand("Anna", "Ashes to Ashes");
        s.hand("Bob", "Kine Resources Contested");
        s.turn("Anna", Phase.MINION).run("Anna: Ariel diablerises Kathy Glens",
                "Bob: discard Kine Resources Contested: 1 vote for");
        assertEquals(Zone.ASH_HEAP, s.c(ariel).zone(), log(s));
        assertFalse(offered(s, "Anna", "Ashes to Ashes"), log(s));
    }

    /** Ashes to Ashes [for] against Amaranth: the diablerie is unsuccessful (LSJ 19970224). */
    @Test
    void ashesToAshesAgainstAmaranth() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Branimira", 3);
        int ariel = s.ready("Bob", "Ariel", 0);
        s.hand("Anna", "Amaranth");
        s.hand("Bob", "Ashes to Ashes");
        s.pool("Anna", 9);
        s.turn("Bob", Phase.MINION).run("Bob: Ariel hunts", "Anna: Branimira blocks", "Anna: play Amaranth",
                "Bob: play Ashes to Ashes [for]");
        assertEquals(Zone.TORPOR, s.c(ariel).zone(), log(s));
        assertFalse(log(s).contains("blood hunt"), log(s));
    }

    /** Sense Vitality [val] is not the basic rescue: no blood is paid (ANK 20181017). */
    @Test
    void senseVitalityPaysNoBlood() {
        Scenario s = Scenario.table("Anna", "Bob");
        int ariel = s.ready("Anna", "Ariel", 4);
        int kathy = s.torpor("Anna", "Kathy Glens", 1);
        s.hand("Anna", "Sense Vitality");
        s.turn("Anna", Phase.MINION).run("Anna: Ariel plays Sense Vitality [val]", "Anna: Kathy Glens");
        assertEquals(Zone.READY, s.c(kathy).zone(), log(s));
        assertEquals(4, s.c(ariel).counters, "no blood paid for the rescue: " + log(s));
    }

    /** Resurrection: an ally discarded doesn't qualify, only one burned from play (LSJ 20011216-1). */
    @Test
    void resurrectionOnlyFromPlay() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Ariel", 4);
        int ally = s.card("Anna", "Renegade Garou", Zone.ASH_HEAP);
        s.hand("Anna", "Resurrection");
        s.turn("Anna", Phase.MINION).run("Anna: Ariel plays Resurrection [val]");
        assertEquals(Zone.ASH_HEAP, s.c(ally).zone(), log(s));
    }

    /** Shadow Feint [CEL][OBF]: the opponent may dodge, the dodge just has no effect (LSJ 20030902-2). */
    @Test
    void shadowFeintDodgeHasNoEffect() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Kathy Glens", 4);
        int sargon = s.ready("Bob", "Darrell Boyce, Consul", 6);
        s.c(sargon).counters = 6;
        s.ready("Anna", "Asmin Kobane", 5);
        s.hand("Anna", "Side Strike");
        s.hand("Bob", "Shadow Feint");
        s.turn("Anna", Phase.MINION).run("Anna: Kathy Glens bleeds Bob", "Bob: Darrell Boyce, Consul blocks",
                "Bob: play Shadow Feint [CEL][OBF] with Darrell Boyce, Consul", "Anna: strike with Side Strike");
        assertTrue(log(s).contains("Side Strike"), log(s));
        assertTrue(s.c(s.g.players.get(0).cards(Zone.READY).get(0)).counters < 4, "the dodge had no effect: " + log(s));
    }

    /** Rigor Mortis [THN]: a strike's maneuver cancelled leaves the strike chosen (LSJ 20050228-3). */
    @Test
    void rigorMortisLeavesTheStrike() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Mister Schwartz", 4);
        int george = s.ready("Bob", "George Frederick", 4);
        s.on("Bob", ".44 Magnum", george);
        s.hand("Anna", "Rigor Mortis");
        s.turn("Bob", Phase.MINION).run("Bob: George Frederick bleeds Anna", "Anna: Mister Schwartz blocks",
                "Anna: Rigor Mortis [THN]", "Bob: .44 Magnum", "Anna: cancel the maneuver", "Bob: .44 Magnum: 2R damage");
        String l = log(s);
        assertTrue(l.contains("George Frederick's maneuver is cancelled"), l);
        assertTrue(l.contains("George Frederick strikes: .44 Magnum"), l);
    }
    /** Blissful Agony [VAL] queues a combat: no Psyche! after it (LSJ 19971003). */
    @Test
    void blissfulAgonyAndQueuedCombats() {
        Scenario t = Scenario.table("Anna", "Bob", "Carl");
        t.ready("Anna", "Ariel", 5);
        t.ready("Bob", "Darrell Boyce, Consul", 5);
        t.ready("Carl", "Tamoszius", 4);
        t.hand("Anna", "Blissful Agony");
        t.hand("Bob", "Psyche!");
        t.turn("Anna", Phase.MINION).run("Anna: Ariel bleeds Bob", "Bob: Darrell Boyce, Consul blocks",
                "Anna: strike with Blissful Agony [VAL]", "Anna: Tamoszius");
        assertTrue(log(t).contains("combat: Darrell Boyce, Consul and Tamoszius"), log(t));
        // offered as the second combat would end, not as the first one would (its combat is begun already)
        assertEquals(1, t.asked.stream().filter(q -> q.seat() == t.seat("Bob")
                && q.options().stream().anyMatch(o -> o.label().contains("Psyche! [CEL]"))).count(), log(t));
    }

    /** Blissful Agony [VAL]: if the combat goes on (Telepathic Tracking), no new combat (RTR 20020501). */
    @Test
    void blissfulAgonyAndTelepathicTracking() {
        Scenario s = Scenario.table("Anna", "Bob", "Carl");
        s.ready("Anna", "Carna, The Princess Witch", 7);
        s.ready("Bob", "Ariel", 5);
        s.ready("Carl", "Tamoszius", 4);
        s.hand("Anna", "Telepathic Tracking");
        s.hand("Bob", "Blissful Agony");
        s.turn("Anna", Phase.MINION).run("Anna: Carna, The Princess Witch bleeds Bob", "Bob: Ariel blocks",
                "Bob: strike with Blissful Agony [VAL]", "Bob: Tamoszius",
                "Anna: play Telepathic Tracking [AUS] with Carna, The Princess Witch");
        assertTrue(log(s).contains("instead of the end of combat"), log(s));
        assertFalse(log(s).contains("and Tamoszius"), log(s));
    }

    /** Martyr's Resilience: by a vampire in torpor (LSJ 20020416), of a Methuselah with no minion in the combat (ANK 20181101). */
    @Test
    void martyrsResilienceFromTorporAndOutside() {
        Scenario s = Scenario.table("Anna", "Bob", "Carl");
        s.ready("Anna", "Kathy Glens", 4);
        s.ready("Bob", "Tamoszius", 4);
        s.torpor("Carl", "Ariel", 3);
        s.hand("Carl", "Martyr's Resilience");
        s.turn("Anna", Phase.MINION).run("Anna: Kathy Glens bleeds Bob", "Bob: Tamoszius blocks");
        assertTrue(offered(s, "Carl", "Martyr's Resilience"), log(s));
    }

    /** Martyr's Resilience [AUS][FOR]: X no more than the blood the vampire has (ANK 20210226). */
    @Test
    void martyrsResilienceBurnsOnlyWhatItHas() {
        Scenario s = Scenario.table("Anna", "Bob", "Carl");
        s.ready("Anna", "Kathy Glens", 4);
        s.ready("Bob", "Tamoszius", 4);
        s.ready("Carl", "Ariel", 2);
        s.hand("Carl", "Martyr's Resilience");
        s.turn("Anna", Phase.MINION).run("Anna: Kathy Glens bleeds Bob", "Bob: Tamoszius blocks",
                "Carl: play Martyr's Resilience [AUS][FOR] with Ariel");
        // X from 0 to Ariel's 2 blood, chosen before the minion or retainer
        assertTrue(s.pending() != null && s.pending().options().size() == 3, s.pending() + "\n" + log(s));
    }

    /** Renewed Vigor [obe] on another Methuselah's vampire is directed at them (PIB 20121210): only they may block. */
    @Test
    void renewedVigorDirectedAtTheTargetsController() {
        Scenario s = Scenario.table("Anna", "Bob", "Carl");
        s.ready("Anna", "Blanche Hill", 6);
        s.torpor("Carl", "Kathy Glens", 2);
        s.ready("Bob", "Tamoszius", 4);
        s.ready("Carl", "Ariel", 4);
        s.hand("Anna", "Renewed Vigor");
        s.turn("Anna", Phase.MINION).run("Anna: Blanche Hill plays Renewed Vigor [obe]", "Anna: Kathy Glens");
        assertTrue(s.asked.stream().anyMatch(q -> q.seat() == s.seat("Carl") && q.kind().equals("action.block")), log(s));
        assertFalse(s.asked.stream().anyMatch(q -> q.seat() == s.seat("Bob") && q.kind().equals("action.block")), log(s));
    }

    /** Riddle Phantastique's burn option: only with no ready Kiasyd, target or not (ANK 20240610). */
    @Test
    void riddlePhantastiqueBurnOption() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Tamoszius", 4);
        s.hand("Anna", "Riddle Phantastique");
        s.turn("Anna", Phase.UNLOCK);
        assertTrue(s.labels().stream().anyMatch(l -> l.contains("burn option: discard Riddle Phantastique")), s.labels().toString());

        Scenario t = Scenario.table("Anna", "Bob");
        t.ready("Anna", "Bartholomew", 4);
        t.hand("Anna", "Riddle Phantastique");
        t.turn("Anna", Phase.UNLOCK);
        assertFalse(t.labels().stream().anyMatch(l -> l.contains("burn option")), t.labels().toString());
    }

    /** Siren's Lure [mel]: only the acting minion's Methuselah plays it (LSJ 19990425); the combat comes after resolution (ANK 20250614). */
    @Test
    void sirensLure() {
        Scenario s = Scenario.table("Anna", "Bob", "Carl");
        s.ready("Anna", "Tamoszius", 4);
        s.ready("Anna", "Angela Preston", 5);
        s.ready("Bob", "Kathy Glens", 5);
        s.ready("Carl", "Delilah Monroe", 4);
        s.hand("Anna", "Siren's Lure");
        s.hand("Carl", "Siren's Lure");
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius bleeds Bob", "Bob: Kathy Glens blocks",
                "Anna: play Siren's Lure [mel] with Angela Preston");
        assertFalse(offered(s, "Carl", "Siren's Lure"), log(s));
        int bled = line(s, "burns 1 pool");
        int combat = line(s, "combat: Angela Preston and Kathy Glens");
        assertTrue(bled >= 0 && combat > bled, log(s));
    }

    /** Pugfar's press is given only in the press step (PIB 20150121). */
    @Test
    void pugfarPressOnlyInThePressStep() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Tamoszius", 4);
        s.ready("Bob", "Brooke", 5);
        s.ready("Bob", "Pugfar", 5);
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius bleeds Bob", "Bob: Brooke blocks");
        assertTrue(s.asked.stream().anyMatch(q -> q.options().stream().anyMatch(o -> o.label().contains("use Pugfar"))), log(s));
        assertTrue(s.asked.stream().filter(q -> q.options().stream().anyMatch(o -> o.label().contains("use Pugfar")))
                .allMatch(q -> q.kind().contains("press")), s.asked.toString());
    }

    /** Angela Preston influenced out may unlock a vampire in that same influence phase (RTR 20180303). */
    @Test
    void angelaPrestonTheSameInfluencePhase() {
        Scenario s = Scenario.table("Anna", "Bob");
        int tam = s.ready("Anna", "Tamoszius", 4);
        s.c(tam).locked = true;
        s.uncontrolled("Anna", "Angela Preston", 5);
        s.turn("Anna", Phase.INFLUENCE).run("Anna: move Angela Preston to the ready region", "Anna: use Angela Preston",
                "Anna: Tamoszius");
        assertFalse(s.c(tam).locked, log(s));
    }

    /** The Stranger Among Us: the crypt is shuffled afterwards (LSJ 20020304-1). */
    @Test
    void strangerAmongUsShuffles() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Tamoszius", 4);
        s.hand("Anna", "Stranger Among Us, The");
        s.turn("Anna", Phase.MASTER).run("Anna: play Stranger Among Us, The");
        assertTrue(log(s).contains("shuffle"), log(s));
    }
    /**
     * Chanjelin Ward: an action targeting its vampire costs 1 more blood, and the vampire's controller may burn the ward to
     * make it fail, or not (G00161, ANK 20210309-3); an action targeting another minion leaves it out (LSJ 20080809-2).
     */
    @Test
    void chanjelinWard() {
        Scenario s = Scenario.table("Anna", "Bob");
        int ariel = s.ready("Anna", "Ariel", 5);
        int kathy = s.ready("Bob", "Kathy Glens", 4);
        s.ready("Bob", "Tamoszius", 4);
        int ward = s.on("Bob", "Chanjelin Ward", kathy);
        s.hand("Anna", "Bum's Rush", "Bum's Rush");
        s.turn("Anna", Phase.MINION).run("Anna: Ariel plays Bum's Rush", "Anna: Bob", "Anna: Tamoszius");
        assertFalse(offered(s, "Bob", "use Kathy Glens"), log(s));
        assertFalse(s.asked.stream().anyMatch(q -> q.options().stream().anyMatch(o -> o.label().contains("Chanjelin"))), log(s));

        Scenario t = Scenario.table("Anna", "Bob");
        int ariel2 = t.ready("Anna", "Ariel", 5);
        int kathy2 = t.ready("Bob", "Kathy Glens", 4);
        int ward2 = t.on("Bob", "Chanjelin Ward", kathy2);
        t.hand("Anna", "Bum's Rush");
        t.turn("Anna", Phase.MINION).run("Anna: Ariel plays Bum's Rush", "Anna: Bob", "Anna: Kathy Glens");
        assertTrue(t.asked.stream().anyMatch(q -> q.seat() == t.seat("Bob")
                && q.options().stream().anyMatch(o -> o.label().contains("Chanjelin Ward")) && q.options().stream().anyMatch(o -> o.pass())), log(t));
        assertEquals(Zone.ON_CARD, t.c(ward2).zone(), "kept, not used: " + log(t));
        assertTrue(log(t).contains("combat: Ariel and Kathy Glens"), log(t));
        assertEquals(5 - 1 - 1, t.c(ariel2).counters, "1 more blood for the action, 1 to mend: " + log(t));
    }
    /** Conscripted Statue [vis]: its damage gets through a dodge (RTR 19941109). */
    @Test
    void conscriptedStatueThroughADodge() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Obsidian", 5);
        int kathy = s.ready("Bob", "Kathy Glens", 5);
        s.hand("Anna", "Conscripted Statue");
        s.hand("Bob", "Side Strike");
        s.turn("Anna", Phase.MINION).run("Anna: Obsidian bleeds Bob", "Bob: Kathy Glens blocks",
                "Anna: play Conscripted Statue [vis] with Obsidian", "Bob: strike with Side Strike [cel]");
        assertTrue(log(s).contains("dodges"), log(s));
        assertEquals(5 - 1, s.c(kathy).counters, "the card's point, mended: " + log(s));
    }

    /** Compress [pot]: the +2 is part of the hand strike, aggravated with it (TOM 19960225). */
    @Test
    void compressBonusIsAggravatedWithTheStrike() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Badger", 6);
        int kathy = s.ready("Bob", "Kathy Glens", 5);
        s.hand("Anna", "Claws of the Dead", "Compress");
        s.turn("Anna", Phase.MINION).run("Anna: Badger bleeds Bob", "Bob: Kathy Glens blocks",
                "Anna: strike with Compress [pot]", "Anna: play Claws of the Dead [pro] with Badger");
        assertTrue(log(s).contains("Claws of the Dead"), log(s));
        assertEquals(Zone.TORPOR, s.c(kathy).zone(), "3 aggravated: " + log(s));
    }

    /** Compress [thn] is not a hand strike: King of the Mountain [FOR] doesn't reflect it (LSJ 20020211). */
    @Test
    void compressThnIsNotAHandStrike() {
        Scenario s = Scenario.table("Anna", "Bob");
        int schwartz = s.ready("Anna", "Mister Schwartz", 6);
        s.ready("Bob", "Ariel", 6);
        s.hand("Anna", "Compress");
        s.hand("Bob", "King of the Mountain");
        s.turn("Anna", Phase.MINION).run("Anna: Mister Schwartz bleeds Bob", "Bob: Ariel blocks",
                "Bob: play King of the Mountain [FOR] with Ariel", "Anna: strike with Compress [thn]");
        assertTrue(log(s).contains("King of the Mountain"), log(s));
        assertEquals(Zone.READY, s.c(schwartz).zone(), log(s));
        assertEquals(6 - 2 - 1, s.c(schwartz).counters, "the card's 2 and Ariel's hand strike, nothing reflected: " + log(s));
    }

    /** Gift of Bellona [val] after taking a weapon from another minion (ANK 20170326). */
    @Test
    void giftOfBellonaOnEquippingFromAnother() {
        Scenario s = Scenario.table("Anna", "Bob");
        int ariel = s.ready("Anna", "Ariel", 5);
        int kathy = s.ready("Anna", "Kathy Glens", 4);
        s.on("Anna", ".44 Magnum", kathy);
        s.hand("Anna", "Gift of Bellona");
        s.turn("Anna", Phase.MINION).run("Anna: Ariel takes .44 Magnum from Kathy Glens", "Anna: play Gift of Bellona [val] with Ariel");
        assertFalse(s.c(ariel).locked, log(s));
    }

    /** Putrefaction: burned in the unlock phase even when the vampire doesn't unlock anyway (RTR 20070707). */
    @Test
    void putrefactionBurnedWhenNotUnlockingAnyway() {
        Scenario s = Scenario.table("Anna", "Bob");
        int kathy = s.ready("Anna", "Kathy Glens", 4);
        s.c(kathy).locked = true;
        s.on("Bob", "Putrefaction", kathy);
        s.on("Bob", "Rötschreck", kathy);
        s.turn("Anna", Phase.UNLOCK);
        assertTrue(s.labels().stream().anyMatch(l -> l.contains("Putrefaction")), s.labels().toString());
    }

    /** Putrefaction [THN]: a strike committed by a maneuver can't be declined (LSJ 20090528-2-2). */
    @Test
    void putrefactionNoDeclineWhenCommitted() {
        Scenario s = Scenario.table("Anna", "Bob");
        int kathy = s.ready("Anna", "Kathy Glens", 4);
        int putre = s.on("Bob", "Putrefaction", kathy);
        s.c(putre).kinds.put("superior", 1);
        s.on("Anna", ".44 Magnum", kathy);
        s.ready("Bob", "Tamoszius", 4);
        s.turn("Anna", Phase.MINION).run("Anna: Kathy Glens bleeds Bob", "Bob: Tamoszius blocks", "Anna: .44 Magnum");
        assertTrue(s.pending() != null && s.pending().options().stream().noneMatch(o -> o.label().contains("no strike")),
                s.pending() + "\n" + log(s));
    }

    /** Reg Driscoll can't move the Eye of Hazimel he equips (LSJ 20020211). */
    @Test
    void regDriscollNotTheEye() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Reg Driscoll", 6);
        s.ready("Anna", "Kathy Glens", 4);
        s.hand("Anna", "Eye of Hazimel");
        s.turn("Anna", Phase.MINION).run("Anna: Reg Driscoll equips with Eye of Hazimel");
        assertFalse(s.asked.stream().anyMatch(q -> q.options().stream().anyMatch(o -> o.label().contains("Kathy Glens")
                && q.kind().startsWith("effect"))), log(s));
    }

    /** Echo of Harmonies [MEL]: not after a referendum no political action card called (LSJ 20020911). */
    @Test
    void echoOfHarmoniesNeedsThePoliticalActionCard() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Tamoszius", 4);
        s.ready("Anna", "Angela Preston", 5);
        s.card("Anna", "Anarch Revolt", Zone.IN_PLAY);
        s.hand("Anna", "Echo of Harmonies");
        s.turn("Anna", Phase.MINION);
        String l = s.labels().stream().filter(x -> x.contains("Anarch Revolt") && x.startsWith("Tamoszius")).findFirst().orElseThrow();
        s.run("Anna: " + l);
        assertFalse(offered(s, "Anna", "Echo of Harmonies [MEL]"), log(s));

        Scenario t = Scenario.table("Anna", "Bob");
        t.ready("Anna", "Tamoszius", 4);
        int angela = t.ready("Anna", "Angela Preston", 5);
        int kine = t.card("Anna", "Kine Resources Contested", Zone.HAND);
        t.hand("Anna", "Echo of Harmonies");
        t.turn("Anna", Phase.MINION).run("Anna: Tamoszius plays Kine Resources Contested",
                "Anna: 1 point to Bob", "Anna: 1 point to Bob", "Anna: 1 point to Bob", "Anna: 1 point to Anna",
                "Anna: Kine Resources Contested: 1 vote for", "Anna: done voting",
                "Anna: play Echo of Harmonies [MEL] with Angela Preston");
        assertEquals(angela, t.c(kine).host(), log(t));
    }

    /** Pounce dodged: the striker takes 1 environmental damage (LSJ 19970801) and the opponent gets an optional press. */
    @Test
    void pounceDodged() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Kathy Glens", 5);
        int obsidian = s.ready("Bob", "Obsidian", 5);
        s.hand("Anna", "Side Strike");
        s.hand("Bob", "Pounce");
        s.turn("Anna", Phase.MINION).run("Anna: Kathy Glens bleeds Bob", "Bob: Obsidian blocks",
                "Anna: strike with Side Strike [cel]", "Bob: strike with Pounce");
        assertTrue(log(s).contains("takes 1 damage, its strike dodged"), log(s));
        assertEquals(5 - 1, s.c(obsidian).counters, log(s));
    }

    /** Putrefaction [THN]: the damage its bearer takes when striking is environmental, so Nephandus doesn't reduce it (RTR 19970630). */
    @Test
    void putrefactionDamageIsEnvironmental() {
        Scenario s = Scenario.table("Anna", "Bob");
        int nephandus = s.ready("Anna", "Nephandus", 4);
        int putrefaction = s.on("Bob", "Putrefaction", nephandus);
        s.c(putrefaction).kinds.put("superior", 1);
        s.ready("Bob", "Kathy Glens", 5);
        s.turn("Anna", Phase.MINION).run("Anna: Nephandus bleeds Bob", "Bob: Kathy Glens blocks");
        assertTrue(log(s).contains("combat"), log(s));
        assertTrue(log(s).contains("takes 1 unpreventable damage for striking"), log(s));
        assertEquals(4 - 2, s.c(nephandus).counters, "the action's 1 and the strike's 1, Kathy's hand strike reduced to 0: " + log(s));
    }

    /** Concordance keeps working on a vampire that is no longer infernal (LSJ 20090207). */
    @Test
    void concordanceOutlastsInfernal() {
        Scenario s = Scenario.table("Anna", "Bob");
        int kathy = s.ready("Anna", "unnamed, The", 4);
        s.on("Anna", "Concordance", kathy);
        s.on("Anna", "Test Absolution", kathy);
        assertFalse(s.g.infernal(kathy), "no longer infernal");
        int caliban = s.ready("Bob", "Caliban", 6);
        s.on("Bob", "Flamethrower", caliban);
        s.turn("Bob", Phase.MINION).run("Bob: Caliban bleeds Anna", "Anna: unnamed, The blocks", "Bob: Flamethrower: 2R");
        assertEquals(Zone.READY, s.c(kathy).zone, "aggravated treated as normal, mended: " + log(s));
        assertEquals(4 - 2, s.c(kathy).counters, log(s));
    }

    /** Pounce with first strike: the opponent can't strike for the round, so its hand strike never resolves (LSJ 20011214). */
    @Test
    void pounceWithFirstStrike() {
        Scenario s = Scenario.table("Anna", "Bob");
        int kathy = s.ready("Anna", "Kathy Glens", 5);
        int chris = s.ready("Bob", "Christopher Houghton", 6);
        s.on("Bob", "Patagia: Flaps Allowing Limited Flight", chris);
        s.hand("Bob", "Pounce");
        s.turn("Anna", Phase.MINION).run("Anna: Kathy Glens bleeds Bob", "Bob: Christopher Houghton blocks",
                "Bob: first strike", "Bob: flight", "Bob: strike with Pounce");
        assertEquals(6 - 2, s.c(chris).counters, "two blood for the abilities, no damage from Kathy: " + log(s));
        assertTrue(s.c(kathy).zone() == Zone.TORPOR || s.c(kathy).counters < 5, log(s));
    }

    /** Falcon's Eye [SPI] lifts only the seating restriction: Seduction still stops the vampire (LSJ 20030227 group, RTR 20020501). */
    @Test
    void falconsEyeKeepsOtherRestrictions() {
        Scenario s = Scenario.table("Anna", "Bob", "Carl");
        s.ready("Anna", "Arika", 6);
        int cynthia = s.ready("Carl", "Cynthia Ingold", 4);
        s.hand("Anna", "Seduction");
        s.hand("Carl", "Falcon's Eye");
        s.turn("Anna", Phase.MINION).run("Anna: Arika bleeds Bob", "Anna: play Seduction [DOM]", "Anna: Cynthia Ingold");
        assertFalse(s.c(cynthia).locked(), log(s));
        assertFalse(offered(s, "Carl", "Falcon's Eye [SPI]"), log(s));

        s = Scenario.table("Anna", "Bob", "Carl");
        s.ready("Anna", "Arika", 6);
        cynthia = s.ready("Carl", "Cynthia Ingold", 4);
        s.hand("Carl", "Falcon's Eye");
        s.turn("Anna", Phase.MINION).run("Anna: Arika bleeds Bob", "Carl: play Falcon's Eye [SPI]");
        assertTrue(s.c(cynthia).locked(), "blocked from across the table: " + log(s));
    }

    /** Falcon's Eye [SPI] is one block attempt: after Form of Mist's continuation, it doesn't block again (LSJ 20030227). */
    @Test
    void falconsEyeOneAttempt() {
        Scenario s = Scenario.table("Anna", "Bob", "Carl");
        s.ready("Anna", "Indira", 3);
        s.hand("Anna", "Form of Mist");
        s.ready("Carl", "Cynthia Ingold", 4);
        s.hand("Carl", "Falcon's Eye");
        s.turn("Anna", Phase.MINION).run("Anna: Indira bleeds Bob", "Carl: play Falcon's Eye [SPI]",
                "Anna: Form of Mist [PRO]", "Anna: yes");
        assertTrue(log(s).contains("continues as if unblocked"), log(s));
        assertEquals(29, s.pool("Bob"), log(s));
    }

    /** Reg Driscoll moves the equipment of his successful equip action to one minion, or none (LSJ 20050217). */
    @Test
    void regDriscollMovesEquipment() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Reg Driscoll", 8);
        int kathy = s.ready("Anna", "Kathy Glens", 4);
        int magnum = s.card("Anna", ".44 Magnum", Zone.HAND);
        s.turn("Anna", Phase.MINION).run("Anna: Reg Driscoll equips with .44 Magnum", "Anna: yes", "Anna: Kathy Glens");
        assertEquals(kathy, s.c(magnum).host(), log(s));
    }

    /** Absorb the Mind [MYT] steals only a Master: Discipline card its vampire may have: no Dominate for superior Dominate (LSJ 20011205-2). */
    @Test
    void absorbTheMindOnlyEligible() {
        Scenario s = Scenario.table("Anna", "Bob");
        int marconius = s.ready("Anna", "Marconius", 6);
        int kathy = s.ready("Bob", "Kathy Glens", 6);
        int dominate = s.on("Bob", "Dominate", kathy);
        int auspex = s.on("Bob", "Auspex", kathy);
        s.hand("Anna", "Absorb the Mind");
        s.turn("Anna", Phase.MINION).run("Anna: Marconius bleeds Bob", "Bob: Kathy Glens blocks", "Anna: strike with Absorb the Mind [MYT]", "Anna: Auspex");
        assertFalse(offered(s, "Anna", "Dominate"), "superior Dominate already: " + FinalNightsRulingsTest.asked(s));
        assertEquals(marconius, s.c(auspex).host(), log(s));
        assertEquals(kathy, s.c(dominate).host(), log(s));
    }

    /** Le Dinh Tho looks at the hand and discards a card; the card Bob draws to replace it stays unseen (PIB 20121031). */
    @Test
    void leDinhThoDoesNotSeeTheDraw() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Le Dinh Tho", 5);
        int deflection = s.card("Bob", "Deflection", Zone.HAND);
        int majesty = s.card("Bob", "Majesty", Zone.HAND);
        int lapse = s.card("Bob", "Lapse", Zone.LIBRARY);
        s.turn("Anna", Phase.MINION).run("Anna: Le Dinh Tho action: discard", "Anna: Bob", "Anna: Deflection");
        assertEquals(Zone.ASH_HEAP, s.c(deflection).zone(), log(s));
        assertEquals(Zone.HAND, s.c(lapse).zone(), log(s));
        assertTrue(s.g.knows(0, majesty), "the card looked at, still in hand");
        assertFalse(s.g.knows(0, lapse), "the replacement is not seen");
    }
}
