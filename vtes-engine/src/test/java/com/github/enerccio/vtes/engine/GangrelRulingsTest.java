package com.github.enerccio.vtes.engine;

import com.github.enerccio.vtes.cards.Discipline;
import com.github.enerccio.vtes.cards.DisciplineLevel;
import org.junit.jupiter.api.Test;

import static com.github.enerccio.vtes.engine.DeckRulingsTest.asked;
import static com.github.enerccio.vtes.engine.DeckRulingsTest.log;
import static com.github.enerccio.vtes.engine.DeckRulingsTest.offered;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Rulings of the Milestone 5 decks (25th Anniversary, Gangrel Anarch Toolbox) that no other scenario covered; the
 * kernel pieces themselves are in {@link GangrelDecksTest}.
 */
class GangrelRulingsTest {

    /**
     * Beast Meld [ani][pro]'s prevention comes again on a second block of the same action, after Form of Mist [PRO]
     * (LSJ 20010814-2): its "on blocked" fires on each block.
     */
    @Test
    void beastMeldOnASecondBlock() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Mark Decker", 8);
        s.hand("Anna", "Beast Meld", "Form of Mist");
        s.ready("Bob", "Trevon Parker", 6);
        s.ready("Bob", "Ayelech", 4);
        s.hand("Bob", "Eyes of Argus", "Eyes of Argus");
        // a minion plays a card once in an action, so the second block is Ayelech's
        s.turn("Anna", Phase.MINION).run("Anna: Mark Decker bleeds Bob", "Bob: Trevon Parker blocks",
                "Anna: play Beast Meld [ani][pro]", "Bob: play Eyes of Argus [aus] with Trevon",
                "Anna: Form of Mist [PRO]", "Anna: yes",
                "Bob: Ayelech blocks", "Bob: play Eyes of Argus [aus] with Ayelech",
                "Anna: use Beast Meld");
        assertEquals(2, s.g.log().stream().filter(l -> l.startsWith("Mark Decker is blocked by")).count(), log(s));
        assertTrue(s.g.log().contains("Mark Decker prevents 1 damage"), log(s));
    }

    /** Form of the Bat [pro]'s maneuver comes again on a second block after Form of Mist (LSJ 20010814-2). */
    @Test
    void formOfTheBatOnASecondBlock() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Mark Decker", 8);
        s.hand("Anna", "Form of the Bat", "Form of Mist");
        s.ready("Bob", "Trevon Parker", 6);
        s.ready("Bob", "Ayelech", 4);
        s.hand("Bob", "Eyes of Argus", "Eyes of Argus");
        s.turn("Anna", Phase.MINION).run("Anna: Mark Decker bleeds Bob", "Bob: Trevon Parker blocks",
                "Anna: play Form of the Bat [pro]", "Bob: play Eyes of Argus [aus] with Trevon",
                "Anna: Form of Mist [PRO]", "Anna: yes",
                "Bob: Ayelech blocks", "Bob: play Eyes of Argus [aus] with Ayelech",
                "Anna: use an optional maneuver");
        assertEquals(2, s.g.log().stream().filter(l -> l.startsWith("Mark Decker is blocked by")).count(), log(s));
        assertTrue(s.g.log().stream().anyMatch(l -> l.startsWith("Mark Decker maneuvers")), log(s));
    }

    /**
     * Beast Meld [ANI][PRO] is played as the action is announced, and the action card is replaced first (ANK 20181208):
     * the replacement is in hand when the window opens.
     */
    @Test
    void beastMeldAfterTheReplacement() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Stanislava", 11);
        s.uncontrolled("Anna", "Indira", 0);
        s.hand("Anna", "Govern the Unaligned", "Beast Meld");
        int drawn = s.card("Anna", "Earth Meld", Zone.LIBRARY);
        s.turn("Anna", Phase.MINION).run();
        s.answer("Anna: Stanislava plays Govern the Unaligned [DOM]");
        while (s.pending() != null && !s.pending().kind().equals("action.announced")) {
            s.answer("Anna: Indira");
        }
        assertTrue(s.labels().contains("play Beast Meld [ANI][PRO] with Stanislava"), s.labels().toString());
        assertEquals(Zone.HAND, s.c(drawn).zone(), "replaced before the window: " + log(s));
    }

    /**
     * Foreshadowing Destruction [DOM]'s +3 is lost when Deflection sends the bleed to a target with more than 9 pool,
     * and then it no longer counts against the limit, so another limited bleed modifier can be played (RTR 20191031,
     * ANK 20211019-2).
     */
    @Test
    void foreshadowingBouncedOffTheLimit() {
        Scenario s = Scenario.table("Anna", "Bob", "Carol");
        int grimgroth = s.ready("Anna", "Grimgroth", 10);
        s.on("Anna", "Praxis Seizure: Berlin", grimgroth); // a prince, for Conditioning
        s.hand("Anna", "Foreshadowing Destruction", "Conditioning");
        s.pool("Bob", 8);
        s.pool("Carol", 12);
        s.ready("Bob", "Ayelech", 4);
        s.hand("Bob", "Deflection");
        s.turn("Anna", Phase.MINION).run("Anna: Grimgroth bleeds Bob", "Anna: play Foreshadowing Destruction [DOM]",
                "Bob: play Deflection [dom]", "Bob: Carol", "Anna: play Conditioning [dom]");
        assertEquals(8, s.pool("Bob"), log(s));
        assertEquals(7, s.pool("Carol"), "Grimgroth's bleed 3 and Conditioning's +2, the +3 off at 12 pool: " + log(s));
    }

    /** Entombment's strike is effective only at close range (RBK resolve-strike, LSJ 20000110). */
    @Test
    void entombmentAtLongRange() {
        Scenario t = Scenario.table("Anna", "Bob");
        t.ready("Anna", "Test Shadow", 6);
        t.hand("Anna", "Entombment");
        int close = t.ready("Bob", "Indira", 3);
        t.turn("Anna", Phase.MINION).run("Anna: Test Shadow bleeds Bob", "Bob: Indira blocks", "Anna: Entombment [OBT]",
                "Anna: Indira");
        assertEquals(Zone.TORPOR, t.c(close).zone(), "close range: " + log(t));
        Scenario u = Scenario.table("Anna", "Bob");
        u.ready("Anna", "Test Shadow", 6);
        u.hand("Anna", "Entombment");
        int far = u.ready("Bob", "Indira", 3);
        u.hand("Anna", "Test Hex");
        u.hand("Bob", "Form of the Bat");
        u.turn("Anna", Phase.MINION).run("Anna: Test Shadow plays Test Hex", "Anna: Indira", "Bob: Indira blocks",
                "Bob: play Form of the Bat [PRO]", "Bob: use an optional maneuver");
        assertTrue(u.g.log().contains("range: long"), log(u));
        assertFalse(offered(u, "Anna", "Entombment"), "not a strike at long range: " + asked(u));
        assertEquals(Zone.READY, u.c(far).zone(), "long range: " + log(u));
    }

    /**
     * Talbot's Chainsaw: entering combat with its action does not force the bearer to strike with it (LSJ 19971215):
     * the hand strike is still offered.
     */
    @Test
    void chainsawActionThenAHandStrike() {
        Scenario s = Scenario.table("Anna", "Bob");
        int indira = s.ready("Anna", "Indira", 3);
        s.on("Anna", "Talbot's Chainsaw", indira);
        s.ready("Bob", "Kamile Paukstys", 5);
        s.turn("Anna", Phase.MINION).run("Anna: Indira others Talbot's Chainsaw", "Anna: Bob", "Anna: Kamile Paukstys",
                "Anna: hand strike");
        assertTrue(s.g.log().stream().anyMatch(l -> l.contains("Indira") && l.contains("hand strike")), log(s));
    }

    /**
     * The Ankara Citadel with another blood cost change: the halving comes first, then additions and subtractions
     * (RTR 20070707). Una's -1 on a Fortitude combat card costing 3: half of 3 is 1, less 1 is 0 (not 3 - 1 = 2, half 1).
     */
    @Test
    void ankaraHalvesFirst() {
        Scenario s = Scenario.table("Anna", "Bob");
        int una = s.ready("Anna", "Una", 5);
        s.on("Anna", "Ankara Citadel, Turkey, The", una);
        s.hand("Anna", "Test Endurance");
        s.ready("Bob", "Kamile Paukstys", 5);
        s.turn("Anna", Phase.MINION).run("Anna: Una bleeds Bob", "Bob: Kamile Paukstys blocks", "Anna: Test Endurance");
        assertTrue(s.g.log().stream().anyMatch(l -> l.contains("Test Endurance")), log(s));
        assertEquals(5, s.c(una).counters(), "0 blood: " + log(s));
    }

    /**
     * Burning Ancient Influence for a vote is not playing it (ANK 20210309-2), so "only one Ancient Influence can be
     * played" still allows another copy to be played afterwards.
     */
    @Test
    void ancientInfluenceDiscardedForAVote() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Stanislava", 11);
        s.ready("Bob", "Ingrid Rossler", 9);
        s.hand("Anna", "Ancient Influence", "Ancient Influence");
        s.hand("Bob", "Parity Shift");
        s.pool("Bob", 20);
        s.turn("Bob", Phase.MINION).run("Bob: Ingrid Rossler plays Parity Shift", "Bob: Anna",
                "Bob: 1 point to Bob", "Bob: 1 point to Bob", "Bob: 1 point to Bob", "Anna: discard Ancient Influence: 1 vote for");
        assertTrue(s.g.log().stream().anyMatch(l -> l.contains("Ancient Influence")), log(s));
        s.turn("Anna", Phase.MINION).run();
        assertTrue(s.labels().stream().anyMatch(l -> l.contains("Ancient Influence")), s.labels().toString());
    }

    /**
     * Heidelberg Castle can't be used between a diablerie and its blood hunt: the blood hunt is part of the action
     * (LSJ 20090722-2, LSJ 20030618).
     */
    @Test
    void heidelbergNotDuringTheBloodHunt() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.card("Anna", "Heidelberg Castle, Germany", Zone.IN_PLAY);
        s.ready("Anna", "Stanislava", 11);
        s.ready("Anna", "Indira", 2);
        s.torpor("Bob", "Kamile Paukstys", 1);
        s.turn("Anna", Phase.MINION).run();
        s.answer("Anna: Stanislava diablerises Kamile Paukstys");
        boolean hunted = false;
        while (s.pending() != null && !s.pending().kind().equals("minion.action")) {
            Question q = s.pending();
            hunted |= q.kind().startsWith("referendum");
            assertFalse(s.labels().stream().anyMatch(l -> l.contains("Heidelberg")), q.toString());
            s.g.answer(q.options().stream().filter(Question.Option::pass).findFirst().orElse(q.options().getFirst()).id());
        }
        assertTrue(hunted, "a blood hunt was polled: " + log(s));
    }

    /**
     * The Sargon Fragment: the card to retrieve is named as the action is declared (LSJ 20010627), and any copy of the
     * named card in the ash heap can be fetched at resolution (LSJ 20050228).
     */
    @Test
    void sargonFragmentNamesTheCard() {
        Scenario s = Scenario.table("Anna", "Bob");
        int indira = s.ready("Anna", "Indira", 3);
        s.on("Anna", "Sargon Fragment, The", indira);
        int first = s.card("Anna", "Form of Mist", Zone.ASH_HEAP);
        int second = s.card("Anna", "Form of Mist", Zone.ASH_HEAP);
        s.turn("Anna", Phase.MINION).run();
        s.answer("Anna: Indira others Sargon Fragment, The");
        Question q = s.pending();
        assertTrue(q.kind().endsWith("target"), "named as the action is declared: " + q);
        s.g.answer(q.options().getFirst().id());
        // whichever copy was named, the first one leaves the ash heap before resolution: the other is taken
        s.g.move(first, Zone.REMOVED, s.seat("Anna"));
        s.run();
        assertEquals(Zone.HAND, s.c(second).zone(), log(s));
    }

    /**
     * Form of Mist [PRO] after an action card's action is blocked: "continue as if unblocked" moves the action card back
     * from the ash heap, where the block put it; if it is no longer there, the action can't be continued (LSJ 20070808-1).
     */
    @Test
    void formOfMistTakesTheActionCardBack() {
        for (boolean gone : new boolean[]{false, true}) {
            Scenario s = Scenario.table("Anna", "Bob");
            s.ready("Anna", "Indira", 3);
            int hex = s.card("Anna", "Test Hex", Zone.HAND);
            s.hand("Anna", "Form of Mist");
            int kamile = s.ready("Bob", "Kamile Paukstys", 5);
            s.hand("Bob", "Form of the Bat");
            s.turn("Anna", Phase.MINION).run();
            s.answer("Anna: Indira plays Test Hex");
            s.answer("Anna: Kamile Paukstys");
            s.answer("Bob: Kamile Paukstys blocks");
            s.answer("Bob: play Form of the Bat [PRO]");
            while (!s.pending().kind().equals("combat.strike") || s.pending().seat() != s.seat("Anna")) {
                Question q = s.pending();
                s.g.answer(q.options().stream().filter(Question.Option::pass).findFirst().orElse(q.options().getFirst()).id());
            }
            assertEquals(Zone.ASH_HEAP, s.c(hex).zone(), "burned by the block: " + log(s));
            if (gone) {
                s.g.move(hex, Zone.REMOVED, s.seat("Anna"));
            }
            s.run("Anna: Form of Mist [PRO]", "Anna: yes");
            if (gone) {
                assertFalse(s.g.log().contains("Indira's action continues as if unblocked"), log(s));
                assertEquals(5, s.c(kamile).counters(), log(s));
            } else {
                assertTrue(s.g.log().contains("Indira's action continues as if unblocked"), log(s));
                assertEquals(4, s.c(kamile).counters(), "the Hex resolved: " + log(s));
                assertEquals(Zone.ASH_HEAP, s.c(hex).zone(), "and went to the ash heap after it");
            }
        }
    }

    /**
     * Claws of the Dead [pro] can be played after both strikes are chosen, and still makes that round's hand strike
     * aggravated: it is used before strike resolution (RTR 19960112).
     */
    @Test
    void clawsAfterTheStrikesAreChosen() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Hanna Nokelainen", 4);
        int kamile = s.ready("Bob", "Kamile Paukstys", 5);
        s.hand("Anna", "Claws of the Dead");
        s.turn("Anna", Phase.MINION).run();
        s.answer("Anna: Hanna Nokelainen bleeds Bob");
        while (!s.pending().kind().equals("combat.after_strikes")) {
            Question q = s.pending();
            Question.Option block = q.options().stream().filter(o -> o.label().equals("Kamile Paukstys blocks")).findFirst().orElse(null);
            s.g.answer(block != null ? block.id()
                    : q.options().stream().filter(Question.Option::pass).findFirst().orElse(q.options().getFirst()).id());
        }
        assertTrue(s.g.log().stream().anyMatch(l -> l.startsWith("Hanna Nokelainen strikes")), "both strikes chosen: " + log(s));
        s.run("Anna: play Claws of the Dead [pro]");
        assertEquals(Zone.TORPOR, s.c(kamile).zone(), "aggravated: " + log(s));
    }

    /**
     * Hand of Conrad's Potence is unusable while its bearer cannot use equipment (RTR 20010711): Mark Decker bleeds with
     * Form of the Bat [pro] blocked, and in the resulting combat he has no Potence.
     */
    @Test
    void handOfConradUnderFormOfTheBat() {
        Scenario s = Scenario.table("Anna", "Bob");
        int mark = s.ready("Anna", "Mark Decker", 8);
        s.on("Anna", "Hand of Conrad", mark);
        s.hand("Anna", "Form of the Bat");
        s.ready("Bob", "Trevon Parker", 6);
        s.hand("Bob", "Eyes of Argus");
        DisciplineLevel pot = new DisciplineLevel(Discipline.POTENCE, true);
        assertTrue(s.g.has(mark, pot));
        s.turn("Anna", Phase.MINION).run();
        s.answer("Anna: Mark Decker bleeds Bob");
        boolean blocked = false;
        boolean bat = false;
        for (int i = 0; s.g.combat == null; i++) {
            assertTrue(i < 50 && s.pending() != null, "no combat: " + log(s));
            if (!blocked && s.labels().stream().anyMatch(l -> l.contains("Trevon Parker blocks"))) {
                blocked = true;
                s.answer("Bob: Trevon Parker blocks");
                continue;
            }
            if (!bat && s.labels().stream().anyMatch(l -> l.contains("Form of the Bat [pro]"))) {
                bat = true;
                s.answer("Anna: play Form of the Bat [pro]");
                s.answer("Bob: play Eyes of Argus [aus] with Trevon");
                continue;
            }
            Question q = s.pending();
            s.g.answer(q.options().stream().filter(Question.Option::pass).findFirst().orElse(q.options().getFirst()).id());
        }
        assertFalse(s.g.has(mark, pot), "no Potence in the combat: " + log(s));
    }

    /**
     * Equipping from another minion you control (Rulebook p. 21): no cost and the card's requirements aren't checked, so
     * a non-Tzimisce takes Femur of Toomler (ANK 20180719-3); blocked, the equipment stays where it is.
     */
    @Test
    void femurFromAnotherMinion() {
        Scenario s = Scenario.table("Anna", "Bob");
        int lauren = s.ready("Anna", "Lauren", 4);
        int ayelech = s.ready("Anna", "Ayelech", 4);
        int femur = s.on("Anna", "Femur of Toomler", lauren);
        s.turn("Anna", Phase.MINION).run("Anna: Ayelech takes Femur of Toomler from Lauren");
        assertEquals(ayelech, s.c(femur).host(), log(s));
        assertEquals(30, s.g.player(s.seat("Anna")).pool(), "no cost");
        assertTrue(s.c(ayelech).locked);

        Scenario t = Scenario.table("Anna", "Bob");
        int lauren2 = t.ready("Anna", "Lauren", 4);
        t.ready("Anna", "Ayelech", 4);
        int femur2 = t.on("Anna", "Femur of Toomler", lauren2);
        t.ready("Bob", "Trevon Parker", 6);
        t.hand("Bob", "Spirit's Touch");
        t.turn("Anna", Phase.MINION).run("Anna: Ayelech takes Femur of Toomler from Lauren", "Bob: Trevon Parker blocks",
                "Bob: Spirit's Touch [aus]");
        assertEquals(lauren2, t.c(femur2).host(), "blocked: it stays where it is: " + log(t));
    }

    /**
     * The Coven can be locked during damage resolution, before the damage is mended (PIB 20121031): Trevon Parker, with
     * no blood, takes 1 damage, gets 2 blood from The Coven first, and stays ready.
     */
    @Test
    void covenDuringDamageResolution() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Ayelech", 4);
        int trevon = s.ready("Bob", "Trevon Parker", 0);
        int coven = s.card("Bob", "Coven, The", Zone.IN_PLAY);
        s.turn("Anna", Phase.MINION).run("Anna: Ayelech bleeds Bob", "Bob: Trevon Parker blocks", "Bob: Coven",
                "Bob: Trevon Parker");
        assertTrue(s.c(coven).locked, log(s));
        assertEquals(Zone.READY, s.c(trevon).zone(), log(s));
        assertEquals(1, s.c(trevon).counters(), "2 blood, then 1 damage mended: " + log(s));
    }

    /**
     * The Coven goes to the predator during its controller's discard phase (LSJ 20100723), as the phase starts: the
     * predator's first chance to play effects, so the controller can't use it after ending the turn.
     */
    @Test
    void covenGoesToThePredator() {
        Scenario s = Scenario.table("Anna", "Bob", "Carol");
        s.ready("Anna", "Ayelech", 4);
        int coven = s.card("Anna", "Coven, The", Zone.IN_PLAY);
        s.turn("Anna", Phase.DISCARD).run();
        assertEquals(s.g.predator(s.seat("Anna")), s.g.controller(coven), log(s));
    }
}
