package com.github.enerccio.vtes.engine;

import org.junit.jupiter.api.Test;

import static com.github.enerccio.vtes.engine.AnarchsRulingsTest.offered;
import static com.github.enerccio.vtes.engine.DeckRulingsTest.log;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The rulings of the Final Nights cards (2001) that no other scenario covers, one scenario each. */
class FinalNightsRulingsTest {

    static String asked(Scenario s) {
        StringBuilder b = new StringBuilder();
        for (Question q : s.asked) {
            b.append(q.seat()).append(": ");
            q.options().forEach(o -> b.append(o.label()).append(" | "));
            b.append('\n');
        }
        return b.toString();
    }

    /** The question the run stopped at (a phase-level one is not recorded in {@code asked}). */
    static boolean pending(Scenario s, String text) {
        Question q = s.g.next();
        return q != null && q.options().stream().anyMatch(o -> o.label().contains(text));
    }

    static String pendingLabels(Scenario s) {
        Question q = s.g.next();
        return q == null ? "none" : q.seat() + ": " + q.options().stream().map(Question.Option::label).toList();
    }

    /** FBI Special Affairs Division does nothing when Left for Dead saves the ally (PIB 20121028). */
    @Test
    void fbiNotAfterLeftForDead() {
        Scenario s = Scenario.table("Anna", "Bob");
        int kathy = s.ready("Anna", "Kathy Glens", 5);
        s.ready("Bob", "Arms Dealer", 1);
        int fbi = s.card("Bob", "FBI Special Affairs Division", Zone.IN_PLAY);
        s.hand("Bob", "Left for Dead");
        s.turn("Anna", Phase.MINION).run("Anna: Kathy Glens bleeds Bob", "Bob: Arms Dealer blocks", "Bob: Left for Dead");
        assertTrue(log(s).contains("Left for Dead"), log(s) + asked(s));
        assertEquals(0, s.c(fbi).counters, log(s));
        assertFalse(log(s).contains("unpreventable"), log(s));
    }

    /** Ex Nihilo: in the master phase its controller chooses to burn the blood or the vampire (ANK 20220503). */
    @Test
    void exNihiloMasterPhaseChoice() {
        Scenario s = Scenario.table("Anna", "Bob");
        int brigitte = s.ready("Anna", "Brigitte Mandisa", 3);
        s.on("Anna", "Ex Nihilo", brigitte);
        s.turn("Anna", Phase.MASTER).run();
        Question q = s.g.next();
        assertTrue(q != null && q.options().size() >= 2, pendingLabels(s) + asked(s) + log(s));
    }

    /** Ex Nihilo: aggravated damage treated as normal is normal damage, and the vampire is immune to it (LSJ 20040120). */
    @Test
    void exNihiloWithAggravatedAsNormal() {
        Scenario s = Scenario.table("Anna", "Bob");
        int brigitte = s.ready("Anna", "Brigitte Mandisa", 4);
        s.on("Anna", "Ex Nihilo", brigitte);
        s.hand("Anna", "Skin of Night");
        int kathy = s.ready("Bob", "Kathy Glens", 5);
        s.on("Bob", "Flamethrower", kathy);
        s.turn("Bob", Phase.MINION).run("Bob: Kathy Glens bleeds Anna", "Anna: Brigitte Mandisa blocks",
                "Bob: Flamethrower: 2R", "Anna: Skin of Night");
        assertTrue(log(s).contains("Skin of Night"), log(s) + asked(s));
        assertEquals(4, s.c(brigitte).counters, log(s));
        assertEquals(Zone.READY, s.c(brigitte).zone, log(s));
    }

    /** Enticement is directed at the prey: only the prey may block it (LSJ 20010807). */
    @Test
    void enticementIsDirectedAtThePrey() {
        Scenario s = Scenario.table("Anna", "Bob", "Carl");
        s.ready("Anna", "Cao Nguyen", 3);
        s.ready("Bob", "Kathy Glens", 5);
        s.ready("Carl", "Tamoszius", 4);
        s.edge("Anna");
        s.hand("Anna", "Enticement");
        s.turn("Anna", Phase.MINION).run("Anna: Cao Nguyen plays Enticement [SER]", "Anna: Bob");
        assertTrue(log(s).contains("Enticement"), log(s) + asked(s));
        assertTrue(offered(s, "Bob", "Kathy Glens blocks"), asked(s));
        assertFalse(offered(s, "Carl", "Tamoszius blocks"), asked(s));
    }

    /** Fata Amria is burned in the unlock phase even by an unlocked vampire (LSJ 20010814-3), but not by one that does not unlock as normal (LSJ 20020109). */
    @Test
    void fataAmriaBurnedAtUnlock() {
        Scenario s = Scenario.table("Anna", "Bob");
        int kathy = s.ready("Bob", "Kathy Glens", 5);
        s.on("Anna", "Fata Amria", kathy);
        s.turn("Bob", Phase.UNLOCK).run();
        assertTrue(offered(s, "Bob", "Fata Amria"), asked(s));

        Scenario t = Scenario.table("Anna", "Bob");
        int k2 = t.ready("Bob", "Kathy Glens", 5);
        t.on("Anna", "Fata Amria", k2);
        t.on("Anna", "Sensory Deprivation", k2);
        t.c(k2).locked = true;
        t.turn("Bob", Phase.UNLOCK).run();
        assertFalse(offered(t, "Bob", "Fata Amria"), asked(t));
    }

    /** Free States Rant can't be played when its points can't all be allocated (LSJ 20010810). */
    @Test
    void freeStatesRantNeedsItsTargets() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Andrea Giovanni", 9);
        s.hand("Anna", "Free States Rant");
        s.turn("Anna", Phase.MINION).run();
        assertFalse(pending(s, "Free States Rant"), pendingLabels(s));

        Scenario t = Scenario.table("Anna", "Bob");
        t.ready("Anna", "Andrea Giovanni", 9);
        t.ready("Bob", "Kathy Glens", 5);
        t.hand("Anna", "Free States Rant");
        t.turn("Anna", Phase.MINION).run();
        assertTrue(pending(t, "Free States Rant"), pendingLabels(t));
    }

    /** Red Herring: the action reached resolution, so the same basic bleed is not taken again this turn by any vampire of
     *  its player (LSJ 20070709); a hunt is another action (LSJ 20060522). */
    @Test
    void redHerringStopsTheSameAction() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Andrei Puxon", 5);
        s.ready("Anna", "Kathy Glens", 2);
        s.ready("Bob", "Caliban", 6);
        s.hand("Anna", "Red Herring");
        s.turn("Anna", Phase.MINION).run("Anna: Andrei Puxon bleeds Bob", "Bob: Caliban blocks", "Anna: play Red Herring");
        assertTrue(pending(s, "Kathy Glens hunts"), pendingLabels(s) + log(s));
        assertFalse(pending(s, "Kathy Glens bleeds"), pendingLabels(s));
    }

    /** Perfect Clarity stops a bleed redirection (LSJ 20010621). */
    @Test
    void perfectClarityStopsDeflection() {
        Scenario s = Scenario.table("Anna", "Bob", "Carl");
        s.ready("Anna", "Cohn Rose", 5);
        s.ready("Bob", "Accorri Giovanni", 5);
        s.ready("Carl", "Tamoszius", 4);
        s.hand("Anna", "Perfect Clarity");
        s.hand("Bob", "Deflection");
        s.turn("Anna", Phase.MINION).run("Anna: Cohn Rose bleeds Bob", "Anna: play Perfect Clarity [tha] with");
        assertTrue(log(s).contains("Perfect Clarity"), log(s) + asked(s));
        assertFalse(offered(s, "Bob", "Deflection"), asked(s));
    }

    /** Malleable Visage needs a ready unlocked vampire (RTR 20010711). */
    @Test
    void malleableVisageNeedsAnUnlockedVampire() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Kathy Glens", 5);
        int ana = s.ready("Anna", "Ana Rita Montaña", 5);
        s.c(ana).locked = true;
        s.ready("Bob", "Caliban", 6);
        s.hand("Anna", "Malleable Visage");
        s.turn("Anna", Phase.MINION).run("Anna: Kathy Glens bleeds Bob", "Bob: Caliban blocks");
        assertFalse(offered(s, "Anna", "Malleable Visage"), asked(s));

        Scenario t = Scenario.table("Anna", "Bob");
        t.ready("Anna", "Kathy Glens", 5);
        t.ready("Anna", "Ana Rita Montaña", 5);
        t.ready("Bob", "Caliban", 6);
        t.hand("Anna", "Malleable Visage");
        t.turn("Anna", Phase.MINION).run("Anna: Kathy Glens bleeds Bob", "Bob: Caliban blocks");
        assertTrue(offered(t, "Anna", "Malleable Visage"), asked(t));
    }

    /** Save Face by a vampire in torpor (LSJ 20020416) of a Methuselah with no minion in the combat (ANK 20181101). */
    @Test
    void saveFaceFromTorporOutsideTheCombat() {
        Scenario s = Scenario.table("Anna", "Bob", "Carl");
        s.ready("Anna", "Kathy Glens", 5);
        s.ready("Bob", "Caliban", 6);
        s.torpor("Carl", "Suzanne Kadim", 3);
        s.hand("Carl", "Save Face");
        s.turn("Anna", Phase.MINION).run("Anna: Kathy Glens bleeds Bob", "Bob: Caliban blocks");
        assertTrue(offered(s, "Carl", "Save Face"), asked(s));
    }

    /** Marciana Giovanni gives her intercept from torpor (LSJ 20010813-2). */
    @Test
    void marcianaFromTorpor() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Kathy Glens", 5);
        s.torpor("Bob", "Marciana Giovanni, Investigator", 3);
        s.ready("Bob", "Caliban", 6);
        s.turn("Anna", Phase.MINION).run("Anna: Kathy Glens bleeds Bob");
        assertTrue(offered(s, "Bob", "Marciana"), asked(s));
    }

    /** Goratrix steals life from an ally (ANK 20190701). */
    @Test
    void goratrixStealsLife() {
        Scenario s = Scenario.table("Anna", "Bob");
        int nephandus = s.ready("Anna", "Nephandus", 4);
        s.ready("Bob", "Goratrix", 5);
        s.turn("Anna", Phase.MINION).run("Anna: Nephandus bleeds Bob", "Bob: Goratrix blocks", "Bob: steal 2 blood");
        assertEquals(4 - 2, s.c(nephandus).counters, log(s) + asked(s));
    }

    /** Abomination burns a werewolf recruited the same turn (RTR 20180303). */
    @Test
    void abominationWithAWerewolfRecruitedThisTurn() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Anastasia Grey", 6);
        s.ready("Anna", "Kathy Glens", 5);
        s.hand("Anna", "Renegade Garou", "Abomination");
        s.turn("Anna", Phase.MINION).run("Anna: Anastasia Grey recruits Renegade Garou");
        assertTrue(log(s).contains("Renegade Garou"), log(s) + asked(s));
        assertTrue(pending(s, "Kathy Glens plays Abomination"), pendingLabels(s) + log(s));
    }

    /** The Summoning [PRE]: the ally recruited cannot act this turn (Rulebook, recruit ally). */
    @Test
    void summoningAllyDoesNotActThisTurn() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Amelia Locke", 6);
        s.hand("Anna", "Summoning, The");
        s.library("Anna", "Arms Dealer");
        s.turn("Anna", Phase.MINION).run("Anna: Amelia Locke plays Summoning, The [PRE]", "Anna: Arms Dealer");
        assertTrue(log(s).contains("Arms Dealer"), log(s) + asked(s));
        assertFalse(pending(s, "Arms Dealer bleeds"), pendingLabels(s) + log(s));
    }

    /** Shambling Hordes: its player may burn it rather than remove a card from the ash heap (LSJ 20030701-2). */
    @Test
    void shamblingHordesMayBurnItself() {
        Scenario s = Scenario.table("Anna", "Bob");
        int brigitte = s.ready("Anna", "Brigitte Mandisa", 6);
        int kathy = s.card("Anna", "Kathy Glens", Zone.ASH_HEAP);
        int hordes = s.card("Anna", "Shambling Hordes", Zone.HAND);
        s.turn("Anna", Phase.MINION).run("Anna: Brigitte Mandisa recruits Shambling Hordes [NEC]", "Anna: burn");
        assertEquals(Zone.ASH_HEAP, s.c(hordes).zone, log(s) + asked(s));
        assertEquals(Zone.ASH_HEAP, s.c(kathy).zone, log(s));
    }

    /** Tegyrius: allegiance counters keep working after he leaves play (LSJ 20010616). */
    @Test
    void tegyriusAllegianceOutlastsHim() {
        Scenario s = Scenario.table("Anna", "Bob");
        int abd = s.ready("Anna", "Abd al-Rashid", 5);
        int teg = AnarchsTest.put(s, "Bob", 201352, Zone.READY, 8);
        s.turn("Anna", Phase.MINION).run("Anna: Abd al-Rashid others Tegyrius");
        assertEquals("Camarilla", s.g.sect(abd), log(s) + asked(s));
        s.g.move(teg, Zone.ASH_HEAP, s.c(teg).owner);
        assertEquals("Camarilla", s.g.sect(abd), log(s));
    }

    /** Venenation: the stolen blocker still locks, and no combat occurs (ANK 20181003). */
    @Test
    void venenationStealsTheBlocker() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Cao Nguyen", 5);
        int dealer = s.ready("Bob", "Arms Dealer", 1);
        s.c(dealer).kinds.put("corruption@0", 1);
        s.hand("Anna", "Venenation");
        s.turn("Anna", Phase.MINION).run("Anna: Cao Nguyen bleeds Bob", "Bob: Arms Dealer blocks",
                "Anna: play Venenation [SER]", "Anna: yes");
        assertEquals(s.seat("Anna"), s.g.controller(dealer), log(s) + asked(s));
        assertTrue(s.c(dealer).locked, log(s));
        assertFalse(log(s).contains("combat:"), log(s));
    }

    /** Baleful Doll: a locked bearer unlocks as the unlock phase begins, then may use it (PIB 20151009). */
    @Test
    void balefulDollAfterUnlocking() {
        Scenario s = Scenario.table("Anna", "Bob");
        int brigitte = s.ready("Anna", "Brigitte Mandisa", 5);
        s.c(brigitte).locked = true;
        int doll = s.on("Anna", "Baleful Doll", brigitte);
        int kathy = s.ready("Bob", "Kathy Glens", 5);
        s.c(doll).marked = kathy;
        s.turn("Anna", Phase.UNLOCK).run();
        assertTrue(offered(s, "Anna", "Baleful Doll") || pending(s, "Baleful Doll"), asked(s) + pendingLabels(s) + log(s));
    }

    /** Haunt [NEC] is directed at the location's controller: only they may block it (LSJ 20090324). */
    @Test
    void hauntIsDirectedAtTheLocationsController() {
        Scenario s = Scenario.table("Anna", "Bob", "Carl", "Dan");
        s.ready("Anna", "Brigitte Mandisa", 5);
        s.ready("Bob", "Kathy Glens", 5);
        s.ready("Carl", "Tamoszius", 5);
        s.ready("Dan", "Caliban", 6);
        s.card("Carl", "Barrens, The", Zone.IN_PLAY);
        s.hand("Anna", "Haunt");
        s.turn("Anna", Phase.MINION).run("Anna: Brigitte Mandisa plays Haunt [NEC]", "Anna: Barrens");
        assertTrue(offered(s, "Carl", "Tamoszius blocks"), asked(s) + log(s));
        assertFalse(offered(s, "Bob", "Kathy Glens blocks"), asked(s));
        assertFalse(offered(s, "Dan", "Caliban blocks"), asked(s));
    }

    /** A vampire that cannot gain blood steals none: the blood goes to the blood bank (G00163, ANK 20221021). */
    @Test
    void cannotGainBloodByStealing() {
        Scenario s = Scenario.table("Anna", "Bob");
        int nephandus = s.ready("Anna", "Nephandus", 4);
        int goratrix = s.ready("Bob", "Goratrix", 5);
        s.on("Bob", "Ex Nihilo", goratrix);
        s.turn("Anna", Phase.MINION).run("Anna: Nephandus bleeds Bob", "Bob: Goratrix blocks", "Bob: steal 2 blood");
        assertEquals(4 - 2, s.c(nephandus).counters, log(s) + asked(s));
        assertEquals(5, s.c(goratrix).counters, log(s));
    }

    /** Fatima al-Faqadi equips only in a combat she is in (ANK 20221021). */
    @Test
    void fatimaOnlyInHerOwnCombat() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Kathy Glens", 5);
        s.ready("Bob", "Fatima al-Faqadi", 5);
        s.ready("Bob", "Caliban", 6);
        s.hand("Bob", "Kevlar Vest");
        s.card("Bob", "Flamethrower", Zone.HAND);
        s.turn("Anna", Phase.MINION).run("Anna: Kathy Glens bleeds Bob", "Bob: Caliban blocks");
        assertFalse(offered(s, "Bob", "equip"), asked(s) + log(s));

        Scenario t = Scenario.table("Anna", "Bob");
        t.ready("Anna", "Kathy Glens", 5);
        t.ready("Bob", "Fatima al-Faqadi", 5);
        t.card("Bob", "Flamethrower", Zone.HAND);
        t.turn("Anna", Phase.MINION).run("Anna: Kathy Glens bleeds Bob", "Bob: Fatima al-Faqadi blocks");
        assertTrue(offered(t, "Bob", "equip"), asked(t) + log(t));
    }

    /** Grasp the Ghostly: the equipment burned before its pathos counters run out goes to its owner's ash heap (LSJ 20060209). */
    @Test
    void graspTheGhostlyEquipmentBurned() {
        Scenario s = Scenario.table("Anna", "Bob");
        int brigitte = s.ready("Anna", "Brigitte Mandisa", 5);
        int vest = s.card("Bob", "Kevlar Vest", Zone.ASH_HEAP);
        s.hand("Anna", "Grasp the Ghostly");
        s.turn("Anna", Phase.MINION).run("Anna: Brigitte Mandisa plays Grasp the Ghostly [NEC]", "Anna: Kevlar Vest");
        assertEquals(brigitte, s.c(vest).host(), log(s) + asked(s));
        s.g.burn(vest);
        assertEquals(Zone.ASH_HEAP, s.c(vest).zone, log(s));
        assertEquals(s.seat("Bob"), s.c(vest).owner, log(s));
    }

    /** Set's Call [SER]: the ally comes in for the blocker whatever its requirements (TOM 19960226-1). */
    @Test
    void setsCallIgnoresRequirements() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Anastasia Grey", 6);
        int cao = s.ready("Bob", "Cao Nguyen", 5);
        s.on("Bob", "Mr. Winthrop", cao); // +1 intercept
        int garou = s.card("Anna", "Renegade Garou", Zone.HAND);
        s.hand("Bob", "Set's Call");
        s.turn("Anna", Phase.MINION).run("Anna: Anastasia Grey recruits Renegade Garou", "Bob: Cao Nguyen blocks",
                "Bob: Set's Call");
        assertEquals(s.seat("Bob"), s.g.controller(garou), log(s) + asked(s));
        assertEquals(Zone.READY, s.c(garou).zone, log(s));
    }

    /** A card targeting a card in an ash heap is undirected (LSJ 20010627) and not played with no target there (ANK 20200420-3). */
    @Test
    void ashHeapTargetsAreUndirected() {
        Scenario s = Scenario.table("Anna", "Bob", "Carl");
        s.ready("Anna", "Brigitte Mandisa", 5);
        s.ready("Bob", "Kathy Glens", 5);
        s.ready("Carl", "Tamoszius", 5);
        s.card("Bob", "Kevlar Vest", Zone.ASH_HEAP);
        s.hand("Anna", "Grasp the Ghostly");
        s.turn("Anna", Phase.MINION).run("Anna: Brigitte Mandisa plays Grasp the Ghostly [NEC]", "Anna: Kevlar Vest");
        assertTrue(offered(s, "Bob", "Kathy Glens blocks"), asked(s) + log(s));
        assertTrue(offered(s, "Carl", "Tamoszius blocks"), asked(s));

        Scenario t = Scenario.table("Anna", "Bob");
        t.ready("Anna", "Brigitte Mandisa", 5);
        t.hand("Anna", "Grasp the Ghostly");
        t.turn("Anna", Phase.MINION).run();
        assertFalse(pending(t, "Grasp the Ghostly"), pendingLabels(t));
    }

    /** Venenation leaves the window before block resolution open: Change of Target may follow it (ANK 20190524). */
    @Test
    void venenationThenChangeOfTarget() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Cao Nguyen", 5);
        s.ready("Bob", "Kathy Glens", 5);
        s.hand("Anna", "Venenation", "Change of Target");
        s.turn("Anna", Phase.MINION).run("Anna: Cao Nguyen bleeds Bob", "Bob: Kathy Glens blocks",
                "Anna: play Venenation [SER]", "Anna: play Change of Target");
        assertTrue(log(s).contains("Change of Target"), log(s) + asked(s));
    }

    /** The Summoning [PRE] is not an action to recruit a wraith: no Shroud Mastery [NEC] (ANK 20250526). */
    @Test
    void summoningIsNotARecruitAction() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Sutekh, The Dark God", 11);
        s.hand("Anna", "Summoning, The", "Shroud Mastery");
        s.library("Anna", "Puppeteer");
        s.turn("Anna", Phase.MINION).run("Anna: Sutekh, The Dark God plays Summoning, The [PRE]", "Anna: Puppeteer");
        assertFalse(offered(s, "Anna", "play Shroud Mastery"), asked(s) + log(s));

        Scenario t = Scenario.table("Anna", "Bob");
        t.ready("Anna", "Sutekh, The Dark God", 11);
        t.hand("Anna", "Puppeteer", "Shroud Mastery");
        t.turn("Anna", Phase.MINION).run("Anna: Sutekh, The Dark God recruits Puppeteer [NEC]");
        assertTrue(offered(t, "Anna", "play Shroud Mastery"), asked(t) + log(t));
    }

    /** A minion that cannot use additional strikes cannot play a card that gives one, even for its other effect (G00137, LSJ 20011214-5). */
    @Test
    void noAdditionalStrikeCardsAfterStutterStep() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Kathy Glens", 5);
        s.ready("Bob", "Abd al-Rashid", 5);
        s.hand("Bob", "Stutter-Step", "Acrobatics");
        s.turn("Anna", Phase.MINION).run("Anna: Kathy Glens bleeds Bob", "Bob: Abd al-Rashid blocks",
                "Bob: strike with Stutter-Step [CEL]");
        assertTrue(log(s).contains("Stutter-Step"), log(s) + asked(s));
        assertFalse(offered(s, "Bob", "play Acrobatics"), asked(s));

        Scenario t = Scenario.table("Anna", "Bob");
        t.ready("Anna", "Kathy Glens", 5);
        t.ready("Bob", "Abd al-Rashid", 5);
        t.hand("Bob", "Acrobatics");
        t.turn("Anna", Phase.MINION).run("Anna: Kathy Glens bleeds Bob", "Bob: Abd al-Rashid blocks");
        assertTrue(offered(t, "Bob", "play Acrobatics"), asked(t) + log(t));
    }

    /** White Phosphorus Grenade: not burned when a combat-ends strike ends combat before it resolves (LSJ 20001127-2). */
    @Test
    void whitePhosphorusNotBurnedWhenCombatEndsFirst() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Tamoszius", 5);
        s.hand("Anna", "Majesty");
        int hector = s.ready("Bob", "Hector Sosa", 5);
        int wpg = s.on("Bob", "White Phosphorus Grenade", hector);
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius bleeds Bob", "Bob: Hector Sosa blocks",
                "Anna: strike with Majesty [PRE]", "Bob: White Phosphorus Grenade: 2R aggravated damage");
        assertEquals(Zone.ON_CARD, s.c(wpg).zone(), log(s));
    }

    /** White Phosphorus Grenade: the damage to its bearer is environmental, so Blood Fury doesn't stop it (LSJ 19970801). */
    @Test
    void whitePhosphorusSelfDamageIsEnvironmental() {
        Scenario s = Scenario.table("Anna", "Bob");
        int hector = s.ready("Anna", "Hector Sosa", 9);
        s.on("Anna", "White Phosphorus Grenade", hector);
        int gerald = s.ready("Bob", "Gerald Windham", 5);
        s.hand("Bob", "Blood Fury");
        s.turn("Anna", Phase.MINION).run("Anna: Hector Sosa bleeds Bob", "Bob: Gerald Windham blocks",
                "Anna: White Phosphorus Grenade: 2R aggravated damage", "Bob: strike with Blood Fury [THA]");
        assertEquals(5 - 1, s.c(gerald).counters, "only Blood Fury's cost: " + log(s));
        assertEquals(Zone.TORPOR, s.c(hector).zone(), "its own aggravated point, which no blood mends: " + log(s));
    }

    /** Tongue of the Serpent [SER] is used against a minion with less blood than it steals (RTR 20010711). */
    @Test
    void tongueOfTheSerpentOnALowMinion() {
        Scenario s = Scenario.table("Anna", "Bob");
        int cao = s.ready("Anna", "Cao Nguyen", 3);
        s.hand("Anna", "Tongue of the Serpent");
        int kathy = s.ready("Bob", "Kathy Glens", 1);
        s.turn("Anna", Phase.MINION).run("Anna: Cao Nguyen bleeds Bob", "Bob: Kathy Glens blocks",
                "Anna: strike with Tongue of the Serpent [SER]");
        assertEquals(0, s.c(kathy).counters, log(s));
        assertTrue(log(s).contains("Cao Nguyen steals 1"), log(s));
    }

    /** Mass Reality: two copies add up (LSJ 20020904). */
    @Test
    void massRealitiesStack() {
        Scenario s = Scenario.table("Anna", "Bob");
        int hector = s.ready("Anna", "Hector Sosa", 5);
        s.on("Anna", ".44 Magnum", hector);
        s.card("Anna", "Mass Reality", Zone.IN_PLAY);
        s.card("Anna", "Mass Reality", Zone.IN_PLAY);
        int gerald = s.ready("Bob", "Gerald Windham", 9);
        s.turn("Anna", Phase.MINION).run("Anna: Hector Sosa bleeds Bob", "Bob: Gerald Windham blocks", "Anna: .44 Magnum: 2R damage");
        assertEquals(9 - 4, s.c(gerald).counters, log(s));
    }
}
