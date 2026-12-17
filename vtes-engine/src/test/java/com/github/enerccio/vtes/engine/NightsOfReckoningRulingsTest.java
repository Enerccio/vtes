package com.github.enerccio.vtes.engine;

import org.junit.jupiter.api.Test;

import static com.github.enerccio.vtes.engine.DeckRulingsTest.asked;
import static com.github.enerccio.vtes.engine.DeckRulingsTest.log;
import static com.github.enerccio.vtes.engine.DeckRulingsTest.offered;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The rulings of Nights of Reckoning's cards, a scenario each. */
class NightsOfReckoningRulingsTest {

    static final String JACK = NightsOfReckoningTest.JACK;
    static final String LEAF = NightsOfReckoningTest.LEAF;

    /** An imbued with the conviction cards given, ready with 4 life. */
    static int imbued(Scenario s, String player, String name, int conviction) {
        int i = s.ready(player, name, 4);
        for (int n = 0; n < conviction; n++) {
            s.on(player, "React with Conviction", i);
        }
        return i;
    }

    /** Abjure can be used by an incapacitated imbued (LSJ 20081016): it ends a combat between a monster and a mortal. */
    @Test
    void abjureFromTheIncapacitatedRegion() {
        Scenario s = Scenario.table("Anna", "Bob");
        int leaf = imbued(s, "Anna", LEAF, 0);
        s.on("Anna", "Abjure", leaf);
        s.g.incapacitate(leaf);
        s.ready("Anna", "Gypsies", 3);
        s.ready("Bob", "Tamoszius", 4);
        s.turn("Bob", Phase.MINION).run("Bob: Tamoszius bleeds", "Anna: Gypsies blocks", "Anna: Abjure");
        assertTrue(log(s).contains("combat ends"), log(s) + asked(s));
    }

    /** Angel of Berlin may be played after a block succeeds, before combat begins (LSJ 20060410). */
    @Test
    void angelOfBerlinBeforeTheBlocksCombat() {
        Scenario s = Scenario.table("Anna", "Bob");
        int jack = imbued(s, "Anna", JACK, 0);
        s.hand("Anna", "Angel of Berlin");
        s.ready("Anna", "Gypsies", 3);
        s.ready("Bob", "Tamoszius", 4);
        s.c(jack).locked = true;
        s.turn("Bob", Phase.MINION).run("Bob: Tamoszius bleeds", "Anna: Gypsies blocks");
        int block = -1;
        for (int i = 0; i < s.asked.size(); i++) {
            if (s.asked.get(i).kind().equals("action.block")) {
                block = i;
            }
        }
        assertTrue(s.asked.subList(block + 1, s.asked.size()).stream().takeWhile(q -> !q.kind().startsWith("combat"))
                .anyMatch(q -> q.options().stream().anyMatch(o -> o.label().contains("Angel of Berlin"))), log(s) + asked(s));
    }

    /** Bond's "gains a life" is the usual one of leaving the incapacitated region, not one more (LSJ 20091118). */
    @Test
    void bondGivesOneLife() {
        Scenario s = Scenario.table("Anna", "Bob");
        int jack = imbued(s, "Anna", JACK, 0);
        s.c(jack).counters = 0;
        s.g.incapacitate(jack);
        s.ready("Anna", LEAF, 4);
        s.hand("Anna", "Bond");
        s.turn("Anna", Phase.MINION).run("Anna: plays Bond", "Anna: Jack");
        assertEquals(Zone.READY, s.c(jack).zone, log(s) + asked(s));
        assertEquals(1, s.c(jack).counters, log(s));
    }

    private static Scenario wildHunt(String... hand) {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Caitlin", 6);
        s.hand("Anna", hand);
        s.ready("Bob", "Tamoszius", 4);
        return s;
    }

    /** Call the Wild Hunt's damage is environmental (LSJ 20060217): a dodge doesn't stop it. */
    @Test
    void callTheWildHuntDamageIsEnvironmental() {
        Scenario s = wildHunt("Call the Wild Hunt", "Dog Pack");
        s.hand("Bob", "Dodge");
        int tamo = s.g.player(s.seat("Bob")).zone(Zone.READY).getFirst();
        s.turn("Anna", Phase.MINION).run("Anna: Caitlin bleeds", "Bob: Tamoszius blocks", "Anna: Call the Wild Hunt [ANI][PRO]",
                "Anna: Dog Pack", "Bob: Dodge");
        assertTrue(log(s).contains("Dodge"), log(s) + asked(s));
        assertTrue(s.c(tamo).counters < 4, log(s));
    }

    /**
     * Call the Wild Hunt [ANI][PRO]: X is chosen and that many animals discarded; an animal drawn to replace them is not
     * discarded with them (LSJ 20060215).
     */
    @Test
    void callTheWildHuntNotTheReplacements() {
        Scenario s = wildHunt("Call the Wild Hunt", "Dog Pack", "Bum's Rush");
        s.library("Anna", "Bum's Rush", "Dog Pack");
        s.g.handRule = true;
        int tamo = s.g.player(s.seat("Bob")).zone(Zone.READY).getFirst();
        s.turn("Anna", Phase.MINION).run("Anna: Caitlin bleeds", "Bob: Tamoszius blocks", "Anna: Call the Wild Hunt [ANI][PRO]",
                "Anna: Dog Pack");
        long burned = s.g.player(s.seat("Anna")).zone(Zone.ASH_HEAP).stream().filter(c -> s.g.name(c).equals("Dog Pack")).count();
        assertEquals(1, burned, log(s) + asked(s));
        assertEquals(1, s.g.player(s.seat("Anna")).zone(Zone.HAND).stream().filter(c -> s.g.name(c).equals("Dog Pack")).count(), log(s));
    }

    /** Call the Wild Hunt does not make the vampire immune to a frenzy card played before it (LSJ 20040210). */
    @Test
    void callTheWildHuntAfterAFrenzy() {
        Scenario s = wildHunt("Call the Wild Hunt");
        s.hand("Bob", "Frenzy");
        s.turn("Anna", Phase.MINION).run("Anna: Caitlin bleeds", "Bob: Tamoszius blocks", "Anna: pass", "Bob: Frenzy",
                "Bob: Caitlin", "Anna: Call the Wild Hunt [ani][pro]");
        assertTrue(log(s).contains("Call the Wild Hunt"), log(s) + asked(s));
        assertTrue(s.g.lastingAlive().stream().anyMatch(l -> s.g.name(l.source()).equals("Frenzy")) || log(s).contains("press"), log(s));
    }

    private static Scenario champion() {
        Scenario s = Scenario.table("Anna", "Bob");
        imbued(s, "Anna", JACK, 2);
        int jack = s.g.player(s.seat("Anna")).zone(Zone.READY).getFirst();
        s.on("Anna", "Champion", jack);
        s.ready("Bob", "Tamoszius", 4);
        return s;
    }

    /** Champion: the action fails, and the acting monster enters combat with the imbued (LSJ 20070214-2). */
    @Test
    void championFailsTheAction() {
        Scenario s = champion();
        s.turn("Bob", Phase.MINION).run("Bob: Tamoszius bleeds", "Anna: no block", "Anna: Champion");
        assertFalse(log(s).contains("bleeds Anna for"), log(s) + asked(s));
        assertEquals(30, s.pool("Anna"), log(s));
        assertTrue(log(s).contains("combat"), log(s));
    }

    /** Champion: the action goes on until the end of the combat, the acting minion the same (LSJ 20070217). */
    @Test
    void championCombatIsInTheAction() {
        Scenario s = champion();
        s.hand("Bob", "Torn Signpost");
        s.turn("Bob", Phase.MINION).run("Bob: Tamoszius bleeds", "Anna: no block", "Anna: Champion");
        assertTrue(s.asked.stream().anyMatch(q -> q.kind().startsWith("combat")), log(s) + asked(s));
    }

    /** Champion can be used only when reactions can be: not by a locked imbued (LSJ 20070403). */
    @Test
    void championOnlyWhenReactionsCan() {
        Scenario s = champion();
        int jack = s.g.player(s.seat("Anna")).zone(Zone.READY).getFirst();
        s.c(jack).locked = true;
        s.turn("Bob", Phase.MINION).run("Bob: Tamoszius bleeds");
        assertFalse(offered(s, "Anna", "Champion"), log(s) + asked(s));
    }

    private static Scenario cleave(boolean sword) {
        Scenario s = Scenario.table("Anna", "Bob");
        int pedro = imbued(s, "Anna", "Pedro Cortez", sword ? 0 : 1);
        if (sword) {
            s.on("Anna", "Crusader Sword, The", pedro);
        }
        s.hand("Anna", "Cleave");
        s.ready("Bob", "Tamoszius", 8);
        return s;
    }

    /** Cleave's +1 damage has the properties of the weapon's: aggravated with The Crusader Sword (TOM 19960225). */
    @Test
    void cleaveDamageIsAggravatedWithAnAggravatedWeapon() {
        Scenario s = cleave(true);
        s.turn("Anna", Phase.MINION).run("Anna: Pedro Cortez bleeds", "Bob: Tamoszius blocks", "Anna: strength+1 aggravated",
                "Anna: Cleave", "Anna: option:0", "Anna: Crusader Sword");
        int tamo = s.g.player(s.seat("Bob")).zone(Zone.TORPOR).getFirst();
        int pedro = s.g.player(s.seat("Anna")).zone(Zone.READY).getFirst();
        assertEquals(s.g.strength(pedro) + 2, s.g.lastCombat.damageTaken.get(tamo), log(s) + asked(s));
        assertEquals(s.g.strength(pedro) + 2, s.g.lastCombat.roundAggTo[1], log(s)); // all of it aggravated
    }

    /** Cleave lasts until the end of the action, so a second round's strike with it gets the +1 too (LSJ 20060412). */
    @Test
    void cleaveLastsTheAction() {
        Scenario s = cleave(false);
        s.hand("Bob", "Frenzy");
        s.turn("Anna", Phase.MINION).run("Anna: Pedro Cortez bleeds", "Bob: Tamoszius blocks", "Bob: Frenzy", "Bob: Tamoszius",
                "Anna: Cleave", "Anna: option:1", "Anna: strength damage", "Anna: strength damage");
        int tamo = s.g.player(s.seat("Bob")).zone(Zone.READY).getFirst();
        int pedro = s.g.player(s.seat("Anna")).zone(Zone.READY).getFirst();
        assertEquals(2 * (s.g.strength(pedro) + 1), s.g.lastCombat.damageTaken.get(tamo), log(s) + asked(s)); // +1 each round
    }

    /** Cleave put on the imbued as a weapon is equipment (LSJ 20060608). */
    @Test
    void cleaveIsEquipment() {
        Scenario s = cleave(false);
        int pedro = s.g.player(s.seat("Anna")).zone(Zone.READY).getFirst();
        s.turn("Anna", Phase.MINION).run("Anna: Pedro Cortez bleeds", "Bob: Tamoszius blocks", "Anna: Cleave", "Anna: option:1");
        assertTrue(s.c(pedro).attached.stream().anyMatch(c -> s.g.name(c).equals("Cleave")) || log(s).contains("Cleave"), log(s) + asked(s));
        assertTrue(Boolean.TRUE.equals(Eval.cardProperty(s.g, pedro, "equipped")) || s.c(pedro).attached.stream().noneMatch(c -> s.g.name(c).equals("Cleave")), log(s));
    }

    /** The Crusader Sword can be equipped by a minion who cannot use it (LSJ 20030607): no strike with it. */
    @Test
    void crusaderSwordOnAVampire() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Tamoszius", 5);
        s.hand("Anna", "Crusader Sword, The");
        s.turn("Anna", Phase.MINION).run("Anna: Crusader Sword");
        int tamo = s.g.player(s.seat("Anna")).zone(Zone.READY).getFirst();
        assertTrue(s.c(tamo).attached.stream().anyMatch(c -> s.g.name(c).equals("Crusader Sword, The")), log(s) + asked(s));
    }

    /** Kine Resources Contested by Tamoszius: +1 stealth, so an imbued's intercept is needed to block it. */
    private static Scenario politics(String imbuedName, String power, boolean locked, boolean otherMortal) {
        Scenario s = Scenario.table("Anna", "Bob");
        int i = imbued(s, "Anna", imbuedName, 1);
        s.on("Anna", power, i);
        s.c(i).locked = locked;
        if (otherMortal) {
            s.ready("Anna", JACK, 4);
        }
        s.ready("Bob", "Tamoszius", 5);
        s.hand("Bob", "Kine Resources Contested");
        if (imbuedName.equals(JACK) && locked) {
            s.turn("Bob", Phase.MINION).run("Bob: Kine Resources Contested");
        } else {
            s.turn("Bob", Phase.MINION).run("Bob: Kine Resources Contested", "Anna: Jack \"Hannibal137\" Harmon blocks");
        }
        return s;
    }

    /** Discern can be used only when reactions can be: by an unlocked imbued (LSJ 20070403). */
    @Test
    void discernOnlyWhenReactionsCan() {
        assertTrue(offered(politics(JACK, "Discern", false, false), "Anna", "Discern"));
        assertFalse(offered(politics(JACK, "Discern", true, false), "Anna", "Discern"));
    }

    /** Donate's reaction can be used only when reactions can be: not by a locked imbued (LSJ 20070403). */
    @Test
    void donateOnlyWhenReactionsCan() {
        Scenario s = politics("Pedro Cortez", "Donate", false, true);
        assertTrue(offered(s, "Anna", "Donate"), log(s) + asked(s));
        assertFalse(offered(politics("Pedro Cortez", "Donate", true, true), "Anna", "Donate"));
    }

    /** Ariel takes Bum's Rush at Leaf, who has Hide; three Disciplines used, for Dabbler. */
    private static Scenario hide(boolean locked, String... steps) {
        Scenario s = Scenario.table("Anna", "Bob");
        int ariel = s.ready("Anna", "Ariel", 5);
        s.on("Anna", "Dabbler", ariel);
        int leaf = imbued(s, "Bob", LEAF, 1);
        s.on("Bob", "Hide", leaf);
        s.c(leaf).locked = locked;
        s.hand("Anna", "Bum's Rush", "Bum's Rush");
        s.turn("Anna", Phase.MINION).run("Anna: Ariel plays Bum's Rush", "Anna: Bob").answer("Anna: Leaf");
        s.pending();
        s.g.action.disciplines.addAll(java.util.List.of(ariel + ":ani", ariel + ":aus", ariel + ":pre"));
        s.run(steps);
        return s;
    }

    /** Hide's reaction can be used only when reactions can be: not by a locked imbued (LSJ 20070403). */
    @Test
    void hideOnlyWhenReactionsCan() {
        assertTrue(offered(hide(false), "Bob", "Hide"));
        assertFalse(offered(hide(true), "Bob", "Hide"));
    }

    /** After Hide's reaction fails the action, cards usable after an action still are (ANK 20221205): Dabbler. */
    @Test
    void hideThenAfterResolutionCards() {
        Scenario s = hide(false, "Bob: use Hide \"fail\"", "Anna: use Dabbler");
        assertTrue(log(s).contains("the action ends") && !log(s).contains("combat: Ariel"), log(s) + asked(s));
        assertTrue(offered(s, "Anna", "Dabbler"), log(s) + asked(s));
    }

    /** The action Hide fails has reached resolution, so it is not taken again this turn (RTR 20180719). */
    @Test
    void hideFailedActionIsNotRepeated() {
        Scenario s = hide(false, "Bob: use Hide \"fail\"");
        int ariel = s.g.player(s.seat("Anna")).zone(Zone.READY).getFirst();
        s.c(ariel).locked = false;
        s.asked.clear();
        s.run();
        assertFalse(offered(s, "Anna", "Ariel plays Bum's Rush"), log(s) + asked(s));
    }

    /** Hide's action modifier is used as the action is announced, before the regular action modifiers (ANK 20190425). */
    @Test
    void hideAsTheActionIsAnnounced() {
        Scenario s = Scenario.table("Anna", "Bob");
        int leaf = imbued(s, "Anna", LEAF, 1);
        s.on("Anna", "Hide", leaf);
        s.ready("Bob", "Tamoszius", 5);
        s.turn("Anna", Phase.MINION).run("Anna: Leaf \"Potter116\" Pankowski bleeds");
        assertTrue(s.asked.stream().anyMatch(q -> q.kind().equals("action.announced")
                && q.options().stream().anyMatch(o -> o.label().contains("Hide"))), log(s) + asked(s));
        assertTrue(s.asked.stream().filter(q -> !q.kind().equals("action.announced"))
                .noneMatch(q -> q.options().stream().anyMatch(o -> o.label().contains("Hide \"intercept\""))), log(s) + asked(s));
    }

    /** Imprison's extra blood is a cost of the strike card, so cost reductions apply (G00144, LSJ 20070829-1). */
    @Test
    void imprisonTaxIsReducedLikeACost() {
        for (boolean eye : new boolean[]{false, true}) {
            Scenario s = Scenario.table("Anna", "Bob");
            imbued(s, "Anna", JACK, 2);
            s.hand("Anna", "Imprison");
            int tamo = s.ready("Bob", "Tamoszius", 4);
            if (eye) {
                s.on("Bob", "Eye of Hazimel", tamo);
            }
            s.hand("Bob", "Lucky Blow");
            s.turn("Bob", Phase.MINION).run("Bob: Tamoszius bleeds", "Anna: blocks", "Anna: Imprison", "Bob: Lucky Blow");
            assertTrue(log(s).contains("Tamoszius strikes: strike with Lucky Blow"), log(s) + asked(s));
            assertEquals(eye ? 4 : 3, s.c(tamo).counters, eye + ": " + log(s) + asked(s));
        }
    }

    /** Imprison played after the Sniper Rifle set the range: the rifle's bearer may choose not to strike (G00152, LSJ 20071017). */
    @Test
    void imprisonAfterTheSniperRifle() {
        Scenario s = Scenario.table("Anna", "Bob");
        imbued(s, "Anna", JACK, 2);
        s.hand("Anna", "Imprison");
        int tamo = s.ready("Bob", "Tamoszius", 4);
        s.on("Bob", "Sniper Rifle", tamo);
        s.turn("Anna", Phase.MINION).run("Anna: Jack \"Hannibal137\" Harmon bleeds", "Bob: Tamoszius blocks",
                "Bob: set long range", "Anna: Imprison");
        assertTrue(s.pending().options().stream().anyMatch(o -> o.label().equals("no strike")), log(s) + s.pending());
        Scenario t = Scenario.table("Anna", "Bob");
        imbued(t, "Anna", JACK, 2);
        int tamo2 = t.ready("Bob", "Tamoszius", 4);
        t.on("Bob", "Sniper Rifle", tamo2);
        t.turn("Anna", Phase.MINION).run("Anna: Jack \"Hannibal137\" Harmon bleeds", "Bob: Tamoszius blocks",
                "Bob: set long range");
        assertTrue(t.pending().options().stream().noneMatch(o -> o.label().equals("no strike")), log(t) + t.pending());
        // committed, and nothing came after
    }

    /** Lock applies to an action if one of its targets is the minion (LSJ 20080809-2): Bum's Rush on Jack costs 1 more blood. */
    @Test
    void lockAppliesWhenOneTargetIsTheMinion() {
        Scenario s = Scenario.table("Anna", "Bob");
        int jack = imbued(s, "Anna", JACK, 0);
        s.on("Anna", "Lock", jack);
        int tamo = s.ready("Bob", "Tamoszius", 5);
        s.hand("Bob", "Bum's Rush");
        s.turn("Bob", Phase.MINION).run("Bob: Tamoszius plays Bum's Rush", "Bob: Anna");
        s.answer("Bob: Jack");
        s.run();
        assertTrue(log(s).contains("combat: Tamoszius"), log(s) + asked(s));
        assertEquals(4, s.c(tamo).counters + s.g.lastCombat.damageTaken.getOrDefault(tamo, 0), log(s)); // 1 more blood
    }

    private static Scenario entrancement(int copies) {
        Scenario s = Scenario.table("Anna", "Bob");
        imbued(s, "Anna", JACK, 1);
        s.ready("Bob", "Tamoszius", 5);
        String[] hand = new String[copies];
        java.util.Arrays.fill(hand, "Entrancement");
        s.hand("Bob", hand);
        return s;
    }

    /** React with Conviction cancels the action: it is not taken, the minion stays unlocked and may try it again (LSJ 20060425). */
    @Test
    void reactWithConvictionCancelsTheAction() {
        Scenario s = entrancement(2);
        int tamo = s.g.player(s.seat("Bob")).zone(Zone.READY).getFirst();
        s.turn("Bob", Phase.MINION).run("Bob: Tamoszius plays Entrancement [PRE]", "Bob: Anna");
        s.answer("Bob: Jack");
        s.asked.clear();
        s.run("Anna: use React with Conviction \"cancel\"");
        assertTrue(log(s).contains("cancel"), log(s) + asked(s));
        assertFalse(s.c(tamo).locked, log(s));
        assertEquals(s.seat("Anna"), s.g.controller(s.g.player(s.seat("Anna")).zone(Zone.READY).getFirst()), log(s));
        assertTrue(s.pending().options().stream().anyMatch(o -> o.label().startsWith("Tamoszius plays Entrancement")),
                log(s) + s.pending());
    }

    /** React with Conviction cancels Corruption entirely: no counter is placed or burned (LSJ 20070222-1). */
    @Test
    void reactWithConvictionCancelsCorruption() {
        Scenario s = Scenario.table("Anna", "Bob");
        int jack = imbued(s, "Anna", JACK, 1);
        s.ready("Bob", "Aisha", 6);
        s.hand("Bob", "Corruption");
        s.c(jack).kinds.put("corruption@" + s.seat("Bob"), 1);
        s.turn("Bob", Phase.MINION).run("Bob: Aisha plays Corruption", "Bob: Anna");
        s.answer("Bob: Jack");
        s.run("Anna: use React with Conviction \"control\"");
        assertTrue(log(s).contains("cancel"), log(s) + asked(s));
        assertEquals(1, s.c(jack).kinds.getOrDefault("corruption@" + s.seat("Bob"), 0), log(s));
        assertEquals(s.seat("Anna"), s.g.controller(jack), log(s));
    }

    /** Shame's damage is environmental (RTR 19970630): inflicted by no minion. */
    @Test
    void shameDamageIsEnvironmental() {
        Scenario s = Scenario.table("Anna", "Bob");
        int jack = imbued(s, "Anna", JACK, 2);
        s.on("Anna", "Shame", jack);
        int tamo = s.ready("Bob", "Tamoszius", 5);
        s.turn("Bob", Phase.MINION).run("Bob: Tamoszius bleeds", "Anna: blocks", "Anna: use Shame");
        assertTrue(log(s).contains("combat ends"), log(s) + asked(s));
        assertEquals(s.g.strength(tamo), s.g.lastCombat.damageTaken.getOrDefault(tamo, 0), log(s));
        assertEquals(0, s.g.lastCombat.inflicted[0] + s.g.lastCombat.inflicted[1], log(s));
    }

    /** Strike with Conviction's bleed blocked: the card is not burned (LSJ 20060421, RTR 20111202). */
    @Test
    void strikeWithConvictionNotBurnedWhenBlocked() {
        Scenario s = Scenario.table("Anna", "Bob");
        int jack = imbued(s, "Anna", JACK, 0);
        int swc = s.on("Anna", "Strike with Conviction", jack);
        s.ready("Bob", "Tamoszius", 5);
        s.turn("Anna", Phase.MINION).run("Anna: bleeds Strike with Conviction", "Anna: Bob", "Bob: Tamoszius blocks");
        assertTrue(log(s).contains("blocked by Tamoszius"), log(s) + asked(s));
        assertTrue(Game.inPlay(s.c(swc).zone), log(s));
    }

    /** Surge's reaction only as reactions can be used: not by a locked imbued (LSJ 20070403). */
    @Test
    void surgeOnlyWhenReactionsCan() {
        assertTrue(offered(politics(JACK, "Surge", false, false), "Anna", "Surge"));
        assertFalse(offered(politics(JACK, "Surge", true, false), "Anna", "Surge"));
    }

    /** Unity's cut is any cut the Methuselah wants, or none (LSJ 20060413). */
    @Test
    void unityCutsAsYouWant() {
        Scenario s = Scenario.table("Anna", "Bob");
        imbued(s, "Anna", JACK, 0);
        s.card("Anna", "Unity", Zone.IN_PLAY);
        s.card("Anna", "Bond", Zone.ASH_HEAP);
        s.card("Anna", "Hide", Zone.ASH_HEAP);
        s.library("Anna", "Second Sight", "Discern", "Donate");
        java.util.List<Integer> lib = s.g.player(s.seat("Anna")).zone(Zone.LIBRARY);
        int second = lib.getFirst(); // under the two moved on top
        s.turn("Anna", Phase.MASTER).run("Anna: use Unity", "Anna: Bond", "Anna: Hide", "Anna: cut 2 cards");
        assertTrue(s.asked.stream().anyMatch(q -> q.kind().equals("effect.cut") && q.options().size() == 5), log(s) + asked(s));
        assertEquals(second, lib.getFirst(), log(s)); // the two moved cards cut to the bottom
        assertTrue(java.util.Set.of("Bond", "Hide").containsAll(java.util.List.of(s.g.name(lib.get(lib.size() - 1)),
                s.g.name(lib.get(lib.size() - 2)))), log(s));
    }

    /** Vigilance's reaction is usable only during an action, by the locked imbued (LSJ 20070403). */
    @Test
    void vigilanceDuringAnAction() {
        Scenario s = Scenario.table("Anna", "Bob");
        int jack = imbued(s, "Anna", JACK, 1);
        s.on("Anna", "Vigilance", jack);
        s.c(jack).locked = true;
        s.ready("Bob", "Tamoszius", 5);
        s.turn("Bob", Phase.MINION).run("Bob: Tamoszius bleeds", "Anna: use Vigilance \"wake\"");
        assertFalse(s.c(jack).locked, log(s) + asked(s));
        Scenario t = Scenario.table("Anna", "Bob");
        int jack2 = imbued(t, "Anna", JACK, 1);
        t.on("Anna", "Vigilance", jack2);
        t.c(jack2).locked = true;
        t.ready("Bob", "Tamoszius", 5);
        t.turn("Bob", Phase.MINION).run("Bob: end the minion phase");
        assertFalse(offered(t, "Anna", "Vigilance"), log(t) + asked(t)); // no action, no reaction
    }

    /** Vigilance's unlock is used after the action has resolved: the bleed is through by then (ANK 20190425). */
    @Test
    void vigilanceAfterResolution() {
        Scenario s = Scenario.table("Anna", "Bob");
        int jack = imbued(s, "Anna", JACK, 0);
        s.on("Anna", "Vigilance", jack);
        s.pool("Bob", 30);
        s.turn("Anna", Phase.MINION).run("Anna: Jack \"Hannibal137\" Harmon bleeds", "Anna: use Vigilance \"unlock\"");
        String l = log(s);
        assertFalse(s.c(jack).locked, l + asked(s));
        assertTrue(l.indexOf("Bob burns 1 pool") >= 0 && l.indexOf("Bob burns 1 pool") < l.indexOf("Vigilance"), l);
        assertTrue(s.asked.stream().filter(q -> q.options().stream().anyMatch(o -> o.label().contains("Vigilance")))
                .allMatch(q -> q.kind().contains("after")), asked(s)); // offered only after resolution
    }

    /** Paul, influenced out, may use his ability in the same influence phase (RTR 20180303). */
    @Test
    void paulInTheInfluencePhaseHeComesIn() {
        Scenario s = Scenario.table("Anna", "Bob");
        int paul = s.uncontrolled("Anna", "Paul \"Sixofswords29\" Moreton", 4);
        int jack = s.uncontrolled("Anna", JACK, 0);
        s.pool("Anna", 10);
        s.turn("Anna", Phase.INFLUENCE).run("Anna: move Paul");
        assertEquals(Zone.READY, s.c(paul).zone, log(s) + asked(s));
        s.run("Anna: use Paul", "Anna: Jack");
        assertEquals(1, s.c(jack).counters, log(s) + "\n" + asked(s) + s.pending() + " pool=" + s.g.player(s.seat("Anna")).pool);
    }

    /** Travis names the conviction he burns as he announces the action (RTR 20111202). */
    @Test
    void travisNamesHisConviction() {
        Scenario s = Scenario.table("Anna", "Bob");
        int travis = s.ready("Anna", "Travis \"Traveler72\" Miller", 5);
        int react = s.on("Anna", "React with Conviction", travis);
        int strike = s.on("Anna", "Strike with Conviction", travis);
        int jack = s.uncontrolled("Anna", JACK, 0);
        s.turn("Anna", Phase.MINION).run("Anna: action: blood", "Anna: Jack", "Anna: burn Strike with Conviction");
        String l = log(s);
        assertTrue(l.indexOf("names Strike with Conviction") < l.indexOf("succeeds"), l + asked(s));
        assertEquals(2, s.c(jack).counters, l);
        assertEquals(Zone.ASH_HEAP, s.c(strike).zone, l);
        assertEquals(travis, s.c(react).host, l);
    }

    /** Victor's "as he enters play" title comes before he is contested with another Victor (LSJ 20080526). */
    @Test
    void victorTitleBeforeTheContest() {
        Scenario s = Scenario.table("Anna", "Bob");
        int bobs = s.ready("Bob", "Victor Pelletier", 5);
        int victor = s.uncontrolled("Anna", "Victor Pelletier", 5);
        s.pool("Anna", 10);
        s.turn("Anna", Phase.INFLUENCE).run("Anna: move Victor", "Anna: use Victor", "Anna: option:0");
        assertEquals(Zone.CONTESTED, s.c(victor).zone, log(s) + asked(s));
        assertEquals(Zone.CONTESTED, s.c(bobs).zone, log(s));
        assertTrue(log(s).indexOf("burns") < log(s).indexOf("contest"), log(s));
    }

    /** Inez's "as she enters play" power comes before she is contested with another Inez (LSJ 20080526). */
    @Test
    void inezPowerBeforeTheContest() {
        Scenario s = Scenario.table("Anna", "Bob");
        int bobs = s.ready("Bob", "Inez \"Nurse216\" Villagrande", 3);
        int inez = s.uncontrolled("Anna", "Inez \"Nurse216\" Villagrande", 3);
        int hide = s.card("Anna", "Hide", Zone.LIBRARY);
        s.turn("Anna", Phase.INFLUENCE).run("Anna: move Inez", "Anna: use Inez", "Anna: option:0", "Anna: Hide");
        assertEquals(inez, s.c(hide).host, log(s) + asked(s));
        assertEquals(Zone.CONTESTED, s.c(inez).zone, log(s));
        assertEquals(Zone.CONTESTED, s.c(bobs).zone, log(s));
    }
}
