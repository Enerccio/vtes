package com.github.enerccio.vtes.engine;

import org.junit.jupiter.api.Test;

import static com.github.enerccio.vtes.engine.DeckRulingsTest.asked;
import static com.github.enerccio.vtes.engine.DeckRulingsTest.log;
import static com.github.enerccio.vtes.engine.DeckRulingsTest.offered;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The Milestone 10 deck, "unnamed" (Baali: The unnamed and The Horde with Maleficia, Psalm of the Damned, Evil Eye,
 * Psychomachia, Sense the Sin, Contagion, Infernal Servitor): Maleficia, "not a Discipline", then each card, then the
 * rulings.
 */
class MaleficiaTest {

    private static int unnamed;
    private static int tam;

    private static Scenario baali() {
        Scenario s = Scenario.table("Anna", "Bob");
        unnamed = s.ready("Anna", "unnamed, The", 6);
        tam = s.ready("Bob", "Tamoszius", 3);
        return s;
    }

    // ---- Maleficia [mal]: a level from trifles, not a Discipline ---------------------------------------------------

    /** With one Maleficia the vampire plays [mal] cards, with two [MAL]; with none, neither. */
    @Test
    void maleficiaLevels() {
        Scenario s = baali();
        s.hand("Anna", "Psalm of the Damned");
        s.turn("Anna", Phase.MINION).run("Anna: unnamed, The bleeds Bob");
        assertFalse(offered(s, "Anna", "play Psalm of the Damned [mal] with unnamed, The"), asked(s));

        s = baali();
        s.on("Anna", "Maleficia", unnamed);
        s.hand("Anna", "Psalm of the Damned");
        s.turn("Anna", Phase.MINION).run("Anna: unnamed, The bleeds Bob");
        assertTrue(offered(s, "Anna", "play Psalm of the Damned [mal] with unnamed, The"), asked(s));
        assertFalse(offered(s, "Anna", "play Psalm of the Damned [MAL] with unnamed, The"), asked(s));

        s = baali();
        s.on("Anna", "Maleficia", unnamed);
        s.on("Anna", "Maleficia", unnamed);
        s.hand("Anna", "Psalm of the Damned");
        s.turn("Anna", Phase.MINION).run("Anna: unnamed, The bleeds Bob");
        assertTrue(offered(s, "Anna", "play Psalm of the Damned [MAL] with unnamed, The"), asked(s));
    }

    /** Maleficia goes on an infernal vampire only: The unnamed, not Tamoszius. */
    @Test
    void maleficiaOnAnInfernalVampire() {
        Scenario s = baali();
        s.ready("Anna", "Ayelech", 3);
        s.hand("Anna", "Maleficia");
        s.turn("Anna", Phase.MASTER).run("Anna: play Maleficia");
        assertTrue(s.asked("Anna", "play.target").stream().allMatch(q -> q.options().stream()
                .noneMatch(o -> o.label().contains("Ayelech"))), asked(s));
        s = baali();
        s.hand("Anna", "Maleficia");
        s.turn("Anna", Phase.MASTER).run("Anna: play Maleficia", "Anna: unnamed, The");
        assertEquals(1, s.g.card(unnamed).attached().size(), log(s));
    }

    /**
     * "[mal] is not a Discipline": a card requiring only Maleficia is not "a card requiring a Discipline", so Blood
     * Weakens doesn't hold back its replacement.
     */
    @Test
    void maleficiaIsNotADiscipline() {
        Scenario s = baali();
        s.on("Anna", "Maleficia", unnamed);
        s.card("Bob", "Blood Weakens", Zone.IN_PLAY);
        int psalm = s.card("Anna", "Psalm of the Damned", Zone.HAND);
        assertFalse(s.g.requiresDiscipline(psalm) && s.g.card(psalm).mode == 1, "the [mal] mode is not a Discipline's");
        s.g.card(psalm).mode = 1; // [mal]
        assertFalse(s.g.requiresDiscipline(psalm));
        s.g.card(psalm).mode = 0; // [pre]
        assertTrue(s.g.requiresDiscipline(psalm));
    }

    /**
     * "Burn this card if this vampire is not infernal": no printed card takes infernal away yet, so a card made for the
     * test does (Test Absolution: "this vampire is not infernal"). The vampire then unlocks as normal (Rulebook p. 41).
     */
    @Test
    void maleficiaBurnsWhenNotInfernal() {
        Scenario s = baali();
        int m = s.on("Anna", "Maleficia", unnamed);
        s.hand("Anna", "Test Absolution");
        s.turn("Anna", Phase.MASTER).run("Anna: play Test Absolution", "Anna: unnamed, The");
        assertEquals(Zone.ASH_HEAP, s.c(m).zone(), log(s));
        assertFalse(s.g.has(unnamed, new com.github.enerccio.vtes.cards.DisciplineLevel(com.github.enerccio.vtes.cards.Discipline.MALEFICIA, false)), "no [mal] left: " + log(s));

        s = baali();
        s.on("Anna", "Test Absolution", unnamed);
        s.c(unnamed).locked = true;
        s.turn("Anna", Phase.UNLOCK).run();
        assertFalse(s.c(unnamed).locked(), "not infernal: unlocks as normal, no pool: " + log(s));
        assertEquals(30, s.pool("Anna"), log(s));
    }

    // ---- The Horde -------------------------------------------------------------------------------------------------

    /** "During a bleed action, The Horde can lock to give another acting infernal minion +1 bleed", from torpor too. */
    @Test
    void hordeGivesBleed() {
        Scenario s = baali();
        int horde = s.ready("Anna", "Horde, The", 2);
        s.turn("Anna", Phase.MINION).run("Anna: unnamed, The bleeds Bob", "Anna: use Horde, The");
        assertTrue(s.c(horde).locked(), log(s));
        assertEquals(30 - 2, s.pool("Bob"), "1 bleed and the Horde's +1: " + log(s));

        s = baali();
        horde = s.card("Anna", "Horde, The", Zone.TORPOR);
        s.c(horde).counters = 1;
        s.turn("Anna", Phase.MINION).run("Anna: unnamed, The bleeds Bob", "Anna: use Horde, The");
        assertEquals(30 - 2, s.pool("Bob"), "from torpor (LSJ 20011022): " + log(s));
    }

    /** The Horde doesn't help itself, nor a non-infernal minion. */
    @Test
    void hordeOnlyAnother() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Horde, The", 2);
        s.ready("Anna", "Ayelech", 3);
        s.ready("Bob", "Tamoszius", 3);
        s.turn("Anna", Phase.MINION).run("Anna: Ayelech bleeds Bob");
        assertFalse(offered(s, "Anna", "use Horde, The"), asked(s));
    }

    // ---- Flurry of Action --------------------------------------------------------------------------------------------

    /** [cel]: a successful bleed draws two cards, then the hand is discarded down; [CEL]: the vampire unlocks. */
    @Test
    void flurryOfAction() {
        Scenario s = baali();
        s.hand("Anna", "Flurry of Action");
        s.library("Anna", "Maleficia", "Maleficia", "Maleficia");
        s.turn("Anna", Phase.MINION).run("Anna: unnamed, The plays Flurry of Action [CEL]");
        assertFalse(s.c(unnamed).locked(), log(s));
        assertEquals(30 - 1, s.pool("Bob"), log(s));
    }

    // ---- Psychomachia ------------------------------------------------------------------------------------------------

    /** [dai]: the block by a younger vampire fails, the blocker isn't locked (LSJ 20030902-1) and can't block again. */
    @Test
    void psychomachiaBlockFails() {
        Scenario s = baali();
        s.hand("Anna", "Psychomachia");
        s.turn("Anna", Phase.MINION).run("Anna: unnamed, The bleeds Bob", "Bob: Tamoszius blocks",
                "Anna: play Psychomachia [dai] with unnamed, The");
        assertFalse(s.c(tam).locked(), log(s));
        assertEquals(30 - 1, s.pool("Bob"), log(s));
    }

    /** [pre]: the vampire unlocks and the action ends; it reached resolution, so it can't be taken again (RTR 20020501). */
    @Test
    void psychomachiaEndsTheAction() {
        Scenario s = baali();
        s.hand("Anna", "Psychomachia");
        s.turn("Anna", Phase.MINION).run("Anna: unnamed, The bleeds Bob", "Bob: Tamoszius blocks",
                "Anna: play Psychomachia [pre] with unnamed, The");
        assertFalse(s.c(unnamed).locked(), log(s));
        assertEquals(30, s.pool("Bob"), log(s));
        assertFalse(offered(s, "Anna", "unnamed, The bleeds Bob") && s.asked("Anna", "minion.action").size() > 1
                && s.asked("Anna", "minion.action").getLast().options().stream()
                        .anyMatch(o -> o.label().equals("unnamed, The bleeds Bob")), asked(s));
    }

    // ---- Psalm of the Damned -----------------------------------------------------------------------------------------

    /** [MAL]: the chosen minion can't block this action, nor play reactions. */
    @Test
    void psalmStopsBlocksAndReactions() {
        Scenario s = baali();
        s.on("Anna", "Maleficia", unnamed);
        s.on("Anna", "Maleficia", unnamed);
        s.hand("Anna", "Psalm of the Damned");
        s.hand("Bob", "Deflection");
        s.turn("Anna", Phase.MINION).run("Anna: unnamed, The bleeds Bob", "Anna: play Psalm of the Damned [MAL] with unnamed, The",
                "Anna: Tamoszius");
        assertFalse(offered(s, "Bob", "Tamoszius blocks") && s.asked("Bob", "action.block").size() > 1, asked(s));
        assertTrue(s.asked("Bob", "action.reactions").stream().allMatch(q -> q.options().stream()
                .noneMatch(o -> o.label().contains("Deflection"))), asked(s));
    }

    // ---- Evil Eye ----------------------------------------------------------------------------------------------------

    /** [MAL] reaction: cancel an action card as it is played, and lock the acting minion. */
    @Test
    void evilEyeCancelsAnActionCard() {
        Scenario s = Scenario.table("Anna", "Bob");
        int aye = s.ready("Anna", "Ayelech", 3);
        int u = s.ready("Bob", "unnamed, The", 6);
        s.on("Bob", "Maleficia", u);
        s.on("Bob", "Maleficia", u);
        s.hand("Anna", "Govern the Unaligned");
        s.uncontrolled("Anna", "Rosalina Cortez", 0);
        s.hand("Bob", "Evil Eye");
        s.turn("Anna", Phase.MINION).run("Anna: Ayelech plays Govern the Unaligned [dom]", "Bob: play Evil Eye [MAL] with unnamed, The");
        assertTrue(s.c(aye).locked(), log(s));
        assertTrue(s.g.log().stream().anyMatch(l -> l.contains("cancel")), log(s));
    }

    // ---- Tend the Flock ----------------------------------------------------------------------------------------------

    /** Three blood on a younger infernal vampire in the uncontrolled region, from the blood bank (ANK 20190311). */
    @Test
    void tendTheFlock() {
        Scenario s = baali();
        int horde = s.uncontrolled("Anna", "Horde, The", 0);
        s.hand("Anna", "Tend the Flock");
        s.turn("Anna", Phase.MASTER).run("Anna: play Tend the Flock", "Anna: unnamed, The", "Anna: Horde, The");
        assertEquals(3, s.c(horde).counters(), log(s));
        assertEquals(6, s.c(unnamed).counters(), "the blood comes from the bank: " + log(s));
    }

    // ---- Contagion ---------------------------------------------------------------------------------------------------

    /** "During each other Methuselah's unlock phase, they burn 1 pool if this vampire is ready." */
    @Test
    void contagionBurnsPool() {
        Scenario s = baali();
        s.on("Anna", "Contagion", unnamed);
        s.turn("Bob", Phase.UNLOCK).run();
        assertEquals(29, s.pool("Bob"), log(s));
    }

    /** [DAI]: the strike puts a corruption counter; with enough, the opposing minion is stolen after the strike. */
    @Test
    void contagionStealsTheMinion() {
        Scenario s = baali();
        int c = s.on("Anna", "Contagion", unnamed);
        s.c(c).mode = 1;
        s.c(tam).kinds.put("corruption@0", 4); // Tamoszius: capacity 5
        s.turn("Anna", Phase.MINION).run("Anna: unnamed, The bleeds Bob", "Bob: Tamoszius blocks",
                "Anna: Contagion: corruption", "Anna: yes");
        assertEquals(0, s.g.controller(tam), log(s));
    }

    /** The steal is part of the strike's resolution: a dodge stops it (ANK 20200909). */
    @Test
    void contagionIsDodged() {
        Scenario s = baali();
        int c = s.on("Anna", "Contagion", unnamed);
        s.c(c).mode = 1;
        int anka = s.ready("Bob", "Anka, Priestess of Thorns", 3);
        s.hand("Bob", "Form of Mist");
        s.turn("Anna", Phase.MINION).run("Anna: unnamed, The bleeds Bob", "Bob: Anka, Priestess of Thorns blocks",
                "Anna: Contagion: corruption", "Bob: strike with Form of Mist [pro]");
        assertEquals(1, s.g.controller(anka), log(s));
        assertEquals(0, s.c(anka).kinds.getOrDefault("corruption@0", 0), log(s));
    }

    // ---- Perfectionist -----------------------------------------------------------------------------------------------

    /** A successful action with no reaction played: 1 blood, once each turn. */
    @Test
    void perfectionistGainsBlood() {
        Scenario s = baali();
        s.on("Anna", "Perfectionist", unnamed);
        s.turn("Anna", Phase.MINION).run("Anna: unnamed, The bleeds Bob", "Anna: use Perfectionist");
        assertEquals(7, s.c(unnamed).counters(), log(s));
    }

    /** No blood when a reaction was played, even one cancelled as it was played (LSJ 20070330): I am Legion's cancel. */
    @Test
    void perfectionistNotAfterACancelledReaction() {
        Scenario s = baali();
        s.on("Anna", "Perfectionist", unnamed);
        s.hand("Anna", "Lost in Crowds", "I am Legion");
        s.hand("Bob", "Eyes of Argus");
        s.turn("Anna", Phase.MINION).run("Anna: unnamed, The bleeds Bob", "Bob: Tamoszius blocks",
                "Anna: play Lost in Crowds [obf]", "Bob: play Eyes of Argus [aus]", "Anna: play I am Legion [dai][obf]");
        assertTrue(s.g.log().stream().anyMatch(l -> l.contains("Eyes of Argus") && l.contains("cancel")), log(s));
        assertEquals(29, s.pool("Bob"), log(s));
        assertFalse(offered(s, "Anna", "use Perfectionist"), asked(s));
    }

    /** Cards usable after resolution can be played after the blood is gained (ANK 20190113): Freak Drive. */
    @Test
    void perfectionistThenFreakDrive() {
        Scenario s = Scenario.table("Anna", "Bob");
        int arika = s.ready("Anna", "Arika", 5);
        s.ready("Bob", "Tamoszius", 3);
        s.on("Anna", "Perfectionist", arika);
        s.hand("Anna", "Freak Drive");
        s.turn("Anna", Phase.MINION).run("Anna: Arika bleeds Bob", "Anna: use Perfectionist", "Anna: play Freak Drive [for]");
        assertFalse(s.c(arika).locked(), log(s));
        assertEquals(5, s.c(arika).counters(), "+1 from Perfectionist, -1 for Freak Drive: " + log(s));
    }

    // ---- I am Legion -------------------------------------------------------------------------------------------------

    /** [DAI][OBF]: 1 pool after a successful action, without cancelling an [aus] card (LSJ 20100902-2). */
    @Test
    void iAmLegionForThePool() {
        Scenario s = baali();
        s.hand("Anna", "I am Legion");
        s.turn("Anna", Phase.MINION).run("Anna: unnamed, The bleeds Bob", "Anna: play I am Legion [DAI][OBF] \"pool\"");
        assertEquals(30 + 1, s.pool("Anna"), log(s));
    }

    // ---- burn options ------------------------------------------------------------------------------------------------

    /** Evil Eye's burn option with every vampire with Maleficia in torpor (LSJ 20091203). */
    @Test
    void evilEyeBurnOption() {
        Scenario s = Scenario.table("Anna", "Bob");
        int u = s.torpor("Anna", "unnamed, The", 4);
        s.on("Anna", "Maleficia", u);
        s.ready("Anna", "Crystal Lynn", 4);
        int eye = s.card("Anna", "Evil Eye", Zone.HAND);
        s.turn("Bob", Phase.UNLOCK).run("Anna: burn option: discard Evil Eye and replace it");
        assertEquals(Zone.ASH_HEAP, s.c(eye).zone(), log(s));
    }

    /** Veneficti's burn option with every infernal vampire in torpor (LSJ 20091203). */
    @Test
    void veneficitiBurnOption() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.torpor("Anna", "unnamed, The", 4);
        s.ready("Anna", "Crystal Lynn", 4);
        int v = s.card("Anna", "Veneficti", Zone.HAND);
        s.turn("Bob", Phase.UNLOCK).run("Anna: burn option: discard Veneficti and replace it");
        assertEquals(Zone.ASH_HEAP, s.c(v).zone(), log(s));
    }

    // ---- Infernal Servitor, Veneficti, D'habi Revenant -------------------------------------------------------------

    /** The Servitor acts the turn it is recruited, and is removed from the game after a successful action. */
    @Test
    void infernalServitorActsAndGoes() {
        Scenario s = baali();
        s.hand("Anna", "Infernal Servitor");
        s.turn("Anna", Phase.MINION).run("Anna: unnamed, The recruits Infernal Servitor [dai]", "Bob: no block",
                "Anna: Infernal Servitor bleeds Bob", "Bob: no block");
        assertEquals(30 - 3, s.pool("Bob"), "3 bleed: " + log(s));
        assertTrue(s.g.player(0).cards(Zone.REMOVED).stream().anyMatch(c -> s.g.name(c).equals("Infernal Servitor")), log(s));
    }

    /** [DAI]: it plays cards requiring basic Obfuscate as a vampire (Lost in Crowds against a block). */
    @Test
    void infernalServitorPlaysAsAVampire() {
        Scenario s = baali();
        int sv = s.ready("Anna", "Infernal Servitor", 2);
        s.c(sv).mode = 1;
        s.hand("Anna", "Lost in Crowds");
        s.turn("Anna", Phase.MINION).run("Anna: Infernal Servitor bleeds Bob", "Bob: Tamoszius blocks",
                "Anna: play Lost in Crowds [obf]");
        assertEquals(30 - 3, s.pool("Bob"), log(s));
    }

    /** Veneficti can't be the target of a directed action by a vampire with capacity 6 or less (Tamoszius, 5). */
    @Test
    void veneficitiCannotBeTargeted() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Tamoszius", 5);
        s.ready("Bob", "unnamed, The", 6);
        int v = s.ready("Bob", "Veneficti", 2);
        s.hand("Anna", "Distraction");
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius plays Distraction [CEL]", "Anna: Bob");
        assertTrue(s.asked.stream().noneMatch(q -> q.options().stream().anyMatch(o -> o.label().contains("Veneficti"))), asked(s));
        assertFalse(s.c(v).locked(), log(s));
    }

    /** D'habi Revenant: +1 bleed for its bearer. */
    @Test
    void dhabiRevenant() {
        Scenario s = baali();
        s.on("Anna", "D'habi Revenant", unnamed);
        s.turn("Anna", Phase.MINION).run("Anna: unnamed, The bleeds Bob");
        assertEquals(30 - 2, s.pool("Bob"), log(s));
    }

    // ---- Sense the Sin, Evil Eye [mal] -----------------------------------------------------------------------------

    /** [DAI]: +2 bleed, and minions with corruption counters get -1 intercept. */
    @Test
    void senseTheSinBleeds() {
        Scenario s = baali();
        s.hand("Anna", "Sense the Sin");
        s.turn("Anna", Phase.MINION).run("Anna: unnamed, The bleeds Bob", "Anna: play Sense the Sin [DAI]");
        assertEquals(30 - 3, s.pool("Bob"), log(s));
    }

    /** [dai] reaction: +1 intercept, +1 more against an acting minion with corruption counters. */
    @Test
    void senseTheSinIntercepts() {
        Scenario s = Scenario.table("Anna", "Bob");
        int horde = s.ready("Anna", "Horde, The", 3);
        s.c(horde).kinds.put("corruption@1", 1);
        s.hand("Anna", "Lost in Crowds");
        s.ready("Bob", "unnamed, The", 6);
        s.hand("Bob", "Sense the Sin");
        s.turn("Anna", Phase.MINION).run("Anna: Horde, The bleeds Bob", "Bob: unnamed, The blocks",
                "Anna: play Lost in Crowds [obf]", "Bob: play Sense the Sin [dai]");
        assertTrue(s.g.log().stream().anyMatch(l -> l.contains("is blocked by")), "2 intercept: " + log(s));
    }

    /** [mal] combat: the opposing strike card is cancelled, no cost paid, and the opposing minion gets no strike. */
    @Test
    void evilEyeCancelsAStrike() {
        Scenario s = Scenario.table("Anna", "Bob");
        int t = s.ready("Anna", "Tamoszius", 3);
        int u = s.ready("Bob", "unnamed, The", 6);
        s.on("Bob", "Maleficia", u);
        s.hand("Anna", "Majesty");
        s.hand("Bob", "Evil Eye");
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius bleeds Bob", "Bob: unnamed, The blocks",
                "Anna: strike with Majesty [pre]", "Bob: play Evil Eye [mal]");
        assertEquals(3 - 1, s.c(t).counters(), "the unnamed's hand strike, Majesty's cost not paid: " + log(s));
        assertTrue(s.g.log().contains("Tamoszius has no strike"), log(s));
    }
}
