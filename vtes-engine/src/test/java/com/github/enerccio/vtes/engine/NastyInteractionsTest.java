package com.github.enerccio.vtes.engine;

import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The known nasty interactions from docs/design.md, written first so the kernel is designed until each can run
 * (docs/design.md, Testing). Each is disabled with the piece of kernel or the scripts it waits for; enabling one is
 * the test that the piece is done.
 */
class NastyInteractionsTest {

    /**
     * Rötschreck then Psyche! in the after-combat window (RTR 20020501): the card goes on the vampire, but no lock and
     * no torpor; it still does not unlock as normal and burns in its next unlock phase.
     */
    @Test
    @Disabled("kernel: combat cards and strike windows, out-of-turn masters, after-combat window; script: Psyche!")
    void rotschreckThenPsyche() {
        Scenario s = Scenario.table("Anna", "Bob", "Carl");
        int ayelech = s.ready("Anna", "Ayelech", 4);
        int tamoszius = s.ready("Bob", "Tamoszius", 4);
        // Rötschreck needs an opposing strike declared aggravated and usable at the range: a Flamethrower
        s.on("Bob", "Flamethrower", tamoszius);
        s.hand("Bob", "Psyche!");
        s.hand("Carl", "Rötschreck");
        s.turn("Anna", Phase.MINION).run("Anna: Ayelech bleeds Bob", "Bob: Tamoszius blocks",
                "Bob: strike with Flamethrower", "Carl: play Rötschreck", "Bob: play Psyche!");
        assertEquals(Zone.READY, s.c(ayelech).zone());
        assertFalse(s.c(ayelech).locked());
        assertEquals(1, s.c(ayelech).attached().size());
        assertTrue(s.c(tamoszius).locked());
    }

    /**
     * Rötschreck against a vampire that chose Majesty: still playable and effective (LSJ 20011005, ANK 20211102); combat
     * ends at once with no strike resolved, Majesty included (LSJ 19990217), so no Majesty blood cost refund and no
     * damage, then the vampire is locked and goes to torpor.
     */
    @Test
    void rotschreckThroughMajesty() {
        Scenario s = Scenario.table("Anna", "Bob", "Carl");
        int tamoszius = s.ready("Anna", "Tamoszius", 4);
        int trevon = s.ready("Bob", "Trevon Parker", 4);
        s.on("Bob", "Flamethrower", trevon);
        s.hand("Anna", "Majesty");
        s.hand("Carl", "Rötschreck");
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius bleeds Bob", "Bob: Trevon Parker blocks",
                "Anna: strike with Majesty [pre]", "Bob: Flamethrower: 2R aggravated damage", "Carl: play Rötschreck", "Carl: Tamoszius");
        assertEquals(Zone.TORPOR, s.c(tamoszius).zone(), DeckRulingsTest.log(s) + "\n" + DeckRulingsTest.asked(s));
        assertEquals(4, s.c(trevon).counters(), DeckRulingsTest.log(s));
    }

    /**
     * Rötschreck's "Combat ends." replaced by Telepathic Tracking: combat continues, so no lock and no torpor, but the card
     * is on the vampire, which still does not unlock as normal (RTR 20020501, LSJ 20071009).
     */
    @Test
    void rotschreckAgainstTelepathicTracking() {
        Scenario s = Scenario.table("Anna", "Bob", "Carl");
        int ayelech = s.ready("Anna", "Ayelech", 4);
        int aitana = s.ready("Bob", "Aitana, The Unholy", 4);
        s.on("Bob", "Flamethrower", aitana); // the aggravated strike Rötschreck needs
        s.hand("Bob", "Telepathic Tracking");
        int rot = s.card("Carl", "Rötschreck", Zone.HAND);
        s.turn("Anna", Phase.MINION).run("Anna: Ayelech bleeds Bob", "Bob: Aitana, The Unholy blocks",
                "Bob: Flamethrower: 2R aggravated damage", "Carl: play Rötschreck", "Carl: Ayelech", "Bob: play Telepathic Tracking [AUS]");
        String log = DeckRulingsTest.log(s) + "\n" + DeckRulingsTest.asked(s);
        assertTrue(log.contains("instead of the end of combat"), log);
        assertEquals(Zone.READY, s.c(ayelech).zone(), log);
        assertEquals(ayelech, s.c(rot).host(), log);
    }

    /**
     * Sudden Reversal chains (docs/design.md, Cancel effects): the as-played windows stack; odd lengths cancel the
     * master card, even lengths let it resolve; every SR player loses a master phase action, cancelled or not.
     */
    @ParameterizedTest
    @ValueSource(ints = {1, 2, 3, 4})
    void suddenReversalChain(int length) {
        String[] names = {"Anna", "Bob", "Carl", "Dana", "Eve"};
        Scenario s = Scenario.table(names);
        int villein = s.card("Anna", "Villein", Zone.HAND);
        s.ready("Anna", "Ayelech", 4);
        String[] steps = new String[length + 3];
        steps[0] = "Anna: play Villein";
        steps[1] = "Anna: Ayelech";
        steps[2] = "Anna: 2";
        for (int i = 1; i <= length; i++) {
            s.hand(names[i], "Sudden Reversal");
            steps[i + 2] = names[i] + ": play Sudden Reversal";
        }
        s.turn("Anna", Phase.MASTER).run(steps);
        // an odd chain cancels Villein (to the ash heap), an even one lets it resolve (on Ayelech)
        assertEquals(length % 2 == 0 ? Zone.ON_CARD : Zone.ASH_HEAP, s.c(villein).zone());
    }

    /** Kine Resources Contested: "each Methuselah burns" is one batch, so the ousts are simultaneous (ENGINE-CONV-008). */
    @Test
    void kineResourcesContestedOustsTogether() {
        Scenario s = Scenario.table("Anna", "Bob", "Carl", "Dana").pool("Bob", 2).pool("Carl", 2);
        s.ready("Anna", "Ayelech", 4);
        s.hand("Anna", "Kine Resources Contested");
        s.turn("Anna", Phase.MINION).run("Anna: Ayelech plays Kine Resources Contested", "Anna: 1 point to Bob",
                "Anna: 1 point to Bob", "Anna: 1 point to Carl", "Anna: 1 point to Carl",
                "Anna: Kine Resources Contested: 1 vote for");
        assertTrue(s.ousted("Bob") && s.ousted("Carl"));
        // Bob ousted his prey Carl as he was ousted: the VP but not the 6 pool (Rulebook p. 37)
        assertEquals(Vp.ONE, s.vp("Bob"));
        assertEquals(0, s.pool("Bob"));
        assertEquals(Vp.ONE, s.vp("Anna"));
        assertEquals(36, s.pool("Anna"));
    }

    /** Deflection changes the target: back to state A, and the new target may block (Rulebook p. 26). */
    @Test
    void deflectionReopensBlocks() {
        Scenario s = Scenario.table("Anna", "Bob", "Carl");
        s.ready("Anna", "Ayelech", 4);
        s.ready("Bob", "Trevon Parker", 4);
        s.ready("Carl", "Tamoszius", 4);
        s.hand("Bob", "Deflection");
        s.turn("Anna", Phase.MINION).run("Anna: Ayelech bleeds Bob", "Bob: play Deflection [DOM]", "Bob: Carl",
                "Carl: Tamoszius blocks");
        assertEquals(30, s.pool("Carl"));
        assertEquals(30, s.pool("Bob"));
        assertTrue(s.g.log().contains("Ayelech is blocked by Tamoszius"));
    }

    /**
     * Foreshadowing Destruction against a 10+ pool target, a limited +1 bleed, then a bounce to a 9-pool target: the +3
     * switches on (ENGINE-CONV-014).
     */
    @Test
    @Disabled("kernel: reactions, change_target, live conditional modifiers; scripts: Foreshadowing Destruction, Conditioning")
    void foreshadowingDestructionBounce() {
        Scenario s = Scenario.table("Anna", "Bob", "Carl").pool("Carl", 9);
        s.ready("Anna", "Ayelech", 4);
        s.ready("Bob", "Trevon Parker", 4);
        s.hand("Anna", "Foreshadowing Destruction", "Conditioning");
        s.hand("Bob", "Deflection");
        s.turn("Anna", Phase.MINION).run("Anna: Ayelech bleeds Bob", "Anna: play Foreshadowing Destruction [DOM]",
                "Anna: play Conditioning", "Bob: play Deflection", "Bob: Carl");
        assertEquals(0, s.pool("Carl"));
    }

    /** Spying Missions stack, one each turn, and all burn at once on the bleed let through (ANK 20200609). */
    @Test
    @Disabled("kernel: would-be-successful window, replacement of the bleed, cards on minions; script: Spying Mission")
    void spyingMissionStack() {
        Scenario s = Scenario.table("Anna", "Bob");
        int v = s.ready("Anna", "Ayelech", 4);
        s.hand("Anna", "Spying Mission", "Spying Mission");
        s.turn("Anna", Phase.MINION).run("Anna: Ayelech bleeds Bob", "Anna: play Spying Mission");
        assertEquals(30, s.pool("Bob"));
        assertEquals(1, s.c(v).attached().size());
    }

    /** Leverage: burn the Edge as a cost, and an Edge gained during the action is burned instead. */
    @Test
    void leverageBurnsTheEdgeInstead() {
        Scenario s = Scenario.table("Anna", "Bob").edge("Anna");
        s.ready("Anna", "Ayelech", 4);
        s.hand("Anna", "Leverage");
        s.turn("Anna", Phase.MINION).run("Anna: Ayelech bleeds Bob", "Anna: play Leverage");
        assertEquals(28, s.pool("Bob"));
        assertEquals(null, s.edge());
    }

    /** Mirror Walk is not replaced until the discard phase: hand size 6 until then (FAQ p. 50). */
    @Test
    void mirrorWalkDelaysReplacement() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Ayelech", 4);
        s.ready("Anna", "Lauren", 4); // so the minion phase waits after the action
        s.ready("Bob", "Tamoszius", 4);
        s.hand("Anna", "Mirror Walk");
        s.library("Anna", "Bonding");
        s.turn("Anna", Phase.MINION).run("Anna: Ayelech bleeds Bob", "Bob: Tamoszius blocks", "Anna: play Mirror Walk [tha]");
        assertEquals(29, s.pool("Bob"), "the block failed: stealth 1 against intercept 0");
        assertEquals(0, s.g.player(s.seat("Anna")).cards(Zone.HAND).size());
    }

    /**
     * The Arika Turbo loop (docs/design.md, Milestone 4): Soul Gem brings the next Arika because the burned one was a
     * capacity-12 prince (ENGINE-CONV-017).
     */
    @Test
    @Disabled("kernel: equipment, unpreventable damage after resolution, Soul Gem trigger, layered capacity; scripts: Milestone 4")
    void arikaTurboLoop() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Arika", 2);
        s.crypt("Anna", "Arika");
        s.turn("Anna", Phase.MINION).run("Anna: play Force of Will");
        assertEquals(22, s.pool("Bob"));
    }

    /** Ousted while temporarily controlling a minion: it is removed from the game, not returned (ANK 20181110). */
    @Test
    @Disabled("kernel: control-change effects and the oust order trap; script: Puppet Master or Malkavian Dementia")
    void temporaryControlRemovedOnOust() {
        Scenario s = Scenario.table("Anna", "Bob", "Carl").pool("Anna", 1);
        int v = s.ready("Bob", "Tamoszius", 4);
        s.turn("Carl", Phase.MINION).run();
        assertEquals(Zone.REMOVED, s.c(v).zone());
    }

    /** Life Boon: the booner gains the victory point the target would gain (RTR 19951017, queue of reserved VPs). */
    @Test
    @Disabled("kernel: being-ousted window, boon relationships, VP awards as replaceable events; script: Life Boon")
    void lifeBoonTakesTheVictoryPoint() {
        Scenario s = Scenario.table("Anna", "Bob", "Carl").pool("Bob", 1);
        s.ready("Anna", "Ayelech", 4);
        s.hand("Carl", "Life Boon");
        s.turn("Anna", Phase.MINION).run("Anna: Ayelech bleeds Bob", "Carl: play Life Boon");
        assertFalse(s.ousted("Bob"));
    }
}
