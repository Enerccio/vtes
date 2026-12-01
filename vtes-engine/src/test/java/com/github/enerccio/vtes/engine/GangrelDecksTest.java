package com.github.enerccio.vtes.engine;

import com.github.enerccio.vtes.cards.Discipline;
import com.github.enerccio.vtes.cards.DisciplineLevel;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The Milestone 5 decks (25th Anniversary (Stanislava), Gangrel Anarch Toolbox): each kernel piece their cards needed,
 * with a card that uses it.
 */
class GangrelDecksTest {

    private static String log(Scenario s) {
        return String.join("\n", s.g.log());
    }

    /** "+1 strength" (Massimiliano, Mark Decker); Mark's extra +1 only against a werewolf. */
    @Test
    void strengthFromTheCrypt() {
        Scenario s = Scenario.table("Anna", "Bob");
        int mark = s.ready("Anna", "Mark Decker", 8);
        int massimiliano = s.ready("Bob", "Massimiliano", 7);
        int indira = s.ready("Bob", "Indira", 3);
        assertEquals(2, s.g.strength(mark));
        assertEquals(2, s.g.strength(massimiliano));
        assertEquals(1, s.g.strength(indira));
    }

    /** Information Highway (+2 transfers) and Ingrid Rossler (+2 if ready as the influence phase starts). */
    @Test
    void moreTransfers() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.card("Anna", "Information Highway", Zone.IN_PLAY);
        s.ready("Anna", "Ingrid Rossler", 9);
        s.uncontrolled("Anna", "Indira", 0);
        s.turn("Anna", Phase.INFLUENCE).run();
        assertEquals(8, s.g.player(s.seat("Anna")).transfers, "4 + 2 + 2");
    }

    /** Martina Srnankova: +1 intercept during bleed actions only (a static during an action). */
    @Test
    void interceptDuringBleeds() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Indira", 3);
        int martina = s.ready("Bob", "Martina Srnankova", 6);
        assertEquals(0, Statics.sum(s.g, Modifier.Stat.INTERCEPT, martina), "no action");
        s.turn("Anna", Phase.MINION).run();
        s.answer("Anna: Indira bleeds Bob");
        s.g.next();
        assertEquals(1, Statics.sum(s.g, Modifier.Stat.INTERCEPT, martina));
    }

    /** The Signet of King Saul: vampires with capacity 8 or more cannot attempt to block the bearer. */
    @Test
    void signetOfKingSaul() {
        Scenario s = Scenario.table("Anna", "Bob");
        int indira = s.ready("Anna", "Indira", 3);
        s.on("Anna", "Signet of King Saul, The", indira);
        s.ready("Bob", "Stanislava", 11);
        s.ready("Bob", "Kamile Paukstys", 5);
        s.turn("Anna", Phase.MINION).run();
        s.answer("Anna: Indira bleeds Bob");
        Question q = s.g.next();
        assertTrue(s.labels().contains("Kamile Paukstys blocks"), q.toString());
        assertFalse(s.labels().contains("Stanislava blocks"), q.toString());
    }

    /** Foreshadowing Destruction [DOM]: +3 bleed only while the target has 9 or fewer pool. */
    @Test
    void foreshadowingDestruction() {
        for (int pool : new int[]{8, 12}) {
            Scenario s = Scenario.table("Anna", "Bob");
            s.ready("Anna", "Stanislava", 11);
            s.hand("Anna", "Foreshadowing Destruction");
            s.pool("Bob", pool);
            s.turn("Anna", Phase.MINION).run("Anna: Stanislava bleeds Bob", "Anna: play Foreshadowing Destruction [DOM]");
            assertEquals(pool <= 9 ? pool - 6 : pool - 3, s.pool("Bob"), pool + " pool\n" + log(s));
        }
    }

    /** Anarch Revolt: a Methuselah with no ready Anarch at the end of their unlock phase burns 1 pool. */
    @Test
    void anarchRevolt() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.card("Anna", "Anarch Revolt", Zone.IN_PLAY);
        s.ready("Anna", "Indira", 3);
        s.ready("Bob", "Stanislava", 11);
        s.turn("Bob", Phase.UNLOCK).run();
        assertEquals(29, s.pool("Bob"), log(s));
        Scenario t = Scenario.table("Anna", "Bob");
        t.card("Anna", "Anarch Revolt", Zone.IN_PLAY);
        t.ready("Anna", "Indira", 3);
        t.turn("Anna", Phase.UNLOCK).run();
        assertEquals(30, t.pool("Anna"), "Indira is a ready Anarch");
    }

    /** Political Stranglehold: 3 pool for each vampire with capacity 8 or more; only one in a game. */
    @Test
    void politicalStranglehold() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Stanislava", 11);
        s.ready("Anna", "Mark Decker", 8);
        s.ready("Bob", "Kamile Paukstys", 5);
        s.hand("Anna", "Political Stranglehold", "Political Stranglehold");
        s.turn("Anna", Phase.MINION).run("Anna: Stanislava plays Political Stranglehold", "Bob: no block",
                "Anna: Stanislava: 4 votes for");
        assertTrue(s.g.log().contains("the referendum passes, 4 to 0") || s.g.log().stream().anyMatch(l -> l.startsWith("the referendum passes")), log(s));
        assertEquals(36, s.pool("Anna"), log(s));
        assertEquals(30, s.pool("Bob"));
        assertFalse(s.labels().contains("Mark Decker plays Political Stranglehold"), "only one in a game");
    }

    /** Banishment: the younger vampire goes to the uncontrolled region with its cards, out of play. */
    @Test
    void banishment() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Stanislava", 11);
        int kamile = s.ready("Bob", "Kamile Paukstys", 5);
        int signet = s.on("Bob", "Signet of King Saul, The", kamile);
        s.hand("Anna", "Banishment");
        s.turn("Anna", Phase.MINION).run("Anna: Stanislava plays Banishment", "Bob: no block", "Anna: Kamile Paukstys",
                "Anna: Stanislava: 4 votes for");
        assertEquals(Zone.UNCONTROLLED, s.c(kamile).zone(), log(s));
        assertEquals(5, s.c(kamile).counters(), "counters stay");
        assertEquals(kamile, s.c(signet).host(), "cards stay on him");
        assertFalse(Abilities.inPlay(s.g).contains(signet), "out of play while he is uncontrolled");
    }

    /** Hartmut Stover: a vampire voting against his referendum burns 1 blood once the results are tallied. */
    @Test
    void hartmutStover() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Hartmut Stover", 10);
        int ingrid = s.ready("Bob", "Ingrid Rossler", 9);
        s.hand("Anna", "Political Stranglehold");
        s.turn("Anna", Phase.MINION).run("Anna: Hartmut Stover plays Political Stranglehold", "Bob: no block",
                "Anna: Hartmut Stover: 2 votes for", "Bob: Ingrid Rossler: 2 votes against");
        assertEquals(8, s.c(ingrid).counters(), log(s));
    }

    /** Deep Song [ANI]: lock a vampire and enter combat with it, the target the acting minion of that combat. */
    @Test
    void deepSong() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Stanislava", 11);
        int kamile = s.ready("Bob", "Kamile Paukstys", 5);
        s.hand("Anna", "Deep Song");
        s.turn("Anna", Phase.MINION).run("Anna: Stanislava plays Deep Song [ANI]", "Anna: Bob", "Anna: Kamile Paukstys");
        assertTrue(s.c(kamile).locked(), log(s));
        assertTrue(s.g.log().contains("combat: Kamile Paukstys and Stanislava"), log(s));
    }

    /** Claws of the Dead [pro]: this round, the vampire's hand strikes inflict aggravated damage. */
    @Test
    void clawsOfTheDead() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Hanna Nokelainen", 4);
        int kamile = s.ready("Bob", "Kamile Paukstys", 5);
        s.hand("Anna", "Claws of the Dead");
        s.turn("Anna", Phase.MINION).run("Anna: Hanna Nokelainen bleeds Bob", "Bob: Kamile Paukstys blocks",
                "Anna: play Claws of the Dead [pro]");
        assertEquals(Zone.TORPOR, s.c(kamile).zone(), "aggravated damage can't be mended: " + log(s));
    }

    /** Hand of Conrad: the bearer has superior Potence. */
    @Test
    void handOfConrad() {
        Scenario s = Scenario.table("Anna", "Bob");
        int indira = s.ready("Anna", "Indira", 3);
        assertFalse(s.g.has(indira, new DisciplineLevel(Discipline.POTENCE, false)));
        s.on("Anna", "Hand of Conrad", indira);
        assertTrue(s.g.has(indira, new DisciplineLevel(Discipline.POTENCE, true)));
    }

    /** Army of Rats: the prey burns 1 pool in its controller's unlock phase, only 1 for all the copies. */
    @Test
    void armyOfRats() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Indira", 3);
        s.card("Anna", "Army of Rats", Zone.IN_PLAY);
        s.card("Anna", "Army of Rats", Zone.IN_PLAY);
        s.turn("Anna", Phase.UNLOCK).run();
        assertEquals(29, s.pool("Bob"), log(s));
    }

    /**
     * Army of Rats burned by its own controller's minion: "(D)" is aimed at the card's controller, and an action not aimed
     * at another Methuselah or their cards is undirected, blocked by the prey and then the predator (Rulebook p. 25).
     */
    @Test
    void armyOfRatsBurnedByItsController() {
        Scenario s = Scenario.table("Anna", "Bob", "Carl");
        s.ready("Anna", "Indira", 3);
        s.ready("Bob", "Mark Decker", 3);
        s.ready("Carl", "Kamile Paukstys", 3);
        int rats = s.card("Anna", "Army of Rats", Zone.IN_PLAY);
        s.turn("Anna", Phase.MINION).run("Anna: Indira burns Army of Rats", "Bob: no block", "Carl: no block");
        assertEquals(Zone.ASH_HEAP, s.c(rats).zone(), log(s));
        assertEquals(1, s.asked("Bob", "action.block").size(), "the prey may block: " + log(s));
        assertEquals(1, s.asked("Carl", "action.block").size(), "so may the predator");
        assertTrue(s.asked("Anna", "action.block").isEmpty(), "not directed at Anna");
    }

    /** Legendary Vampire: on a vampire that entered the ready region in your last influence phase, +2 bleed, +2 votes. */
    @Test
    void legendaryVampire() {
        Scenario s = Scenario.table("Anna", "Bob");
        int stanislava = s.ready("Anna", "Stanislava", 11);
        s.ready("Anna", "Mark Decker", 8);
        s.hand("Anna", "Legendary Vampire");
        s.g.player(s.seat("Anna")).previousTurn = 2;
        s.c(stanislava).influencedTurn = 2;
        s.turn("Anna", Phase.MASTER).run("Anna: play Legendary Vampire");
        assertEquals(java.util.List.of("Stanislava"), s.labels(), "Mark Decker came in earlier");
        s.run("Anna: Stanislava");
        assertEquals(5, s.g.bleedAmount(stanislava), "1 + 2 + 2");
        assertEquals(6, s.g.votes(stanislava), "Inner Circle 4 + 2");
    }

    /** Fee Stake: Perth: the Anarch becomes Baron of Perth; any vampire can call a referendum to burn it. */
    @Test
    void feeStakePerth() {
        Scenario s = Scenario.table("Anna", "Bob");
        int kamile = s.ready("Anna", "Kamile Paukstys", 5);
        s.hand("Anna", "Fee Stake: Perth");
        s.turn("Anna", Phase.MINION).run("Anna: Kamile Paukstys plays Fee Stake: Perth");
        assertEquals("baron", s.g.title(kamile), log(s));
        int fee = s.c(kamile).attached().getFirst();
        s.ready("Bob", "Stanislava", 11);
        // Kamile is locked from her action: no block
        // no card called it, so no caller's vote: her 3 title votes against Kamile's 2 as a baron
        s.turn("Bob", Phase.MINION).run("Bob: Stanislava calls a referendum on Fee Stake: Perth",
                "Bob: Stanislava: 3 votes for");
        assertEquals(Zone.ASH_HEAP, s.c(fee).zone(), log(s));
    }

    /** Employ retainer (Rulebook p. 22): +1 stealth, on the acting minion with its life; Homunculus [PRO] has 2. */
    @Test
    void employRetainers() {
        Scenario s = Scenario.table("Anna", "Bob");
        int indira = s.ready("Anna", "Indira", 3);
        int kamile = s.ready("Anna", "Kamile Paukstys", 5);
        int homunculus = s.card("Anna", "Homunculus", Zone.HAND);
        s.hand("Anna", "Mr. Winthrop");
        s.turn("Anna", Phase.MINION).run();
        assertTrue(s.labels().contains("Indira employs Homunculus [pro]"), s.labels().toString());
        s.run("Anna: Indira employs Homunculus [PRO]");
        assertEquals(indira, s.c(homunculus).host(), log(s));
        assertEquals(2, s.c(homunculus).counters(), "[PRO]: 2 life");
        s.run("Anna: Kamile Paukstys employs Mr. Winthrop");
        assertEquals(1, Statics.sum(s.g, Modifier.Stat.INTERCEPT, kamile), "the employer gets +1 intercept");
    }

    /** Stanislava: retainers of the minion opposing her in combat lose their abilities (Mr. Winthrop's intercept). */
    @Test
    void stanislavaSilencesRetainers() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Stanislava", 11);
        s.hand("Anna", "Claws of the Dead");
        int kamile = s.ready("Bob", "Kamile Paukstys", 5);
        s.on("Bob", "Mr. Winthrop", kamile);
        assertEquals(1, Statics.sum(s.g, Modifier.Stat.INTERCEPT, kamile));
        s.turn("Anna", Phase.MINION).run();
        s.answer("Anna: Stanislava bleeds Bob");
        s.answer("Bob: Kamile Paukstys blocks");
        Question q = s.g.next();
        assertTrue(s.g.combat != null, q.toString());
        assertEquals(0, Statics.sum(s.g, Modifier.Stat.INTERCEPT, kamile), "in combat with Stanislava");
    }

    /** Camarilla Vitae Slave: +1 capacity, and in the master phase +1 level of an inferior Discipline until the next. */
    @Test
    void camarillaVitaeSlave() {
        Scenario s = Scenario.table("Anna", "Bob");
        int mark = s.ready("Anna", "Mark Decker", 8);
        s.on("Anna", "Camarilla Vitae Slave", mark);
        assertEquals(9, s.g.capacity(mark));
        DisciplineLevel ani = new DisciplineLevel(Discipline.ANIMALISM, true);
        assertFalse(s.g.has(mark, ani));
        s.turn("Anna", Phase.MASTER).run("Anna: use Camarilla Vitae Slave", "Anna: ANI");
        assertTrue(s.g.has(mark, ani), log(s));
        s.g.player(s.seat("Anna")).masters++; // her next master phase
        assertFalse(s.g.has(mark, ani));
    }

    /** Heidelberg Castle: lock to move blood and equipment between two ready vampires; excess blood to the bank. */
    @Test
    void heidelbergCastle() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.card("Anna", "Heidelberg Castle, Germany", Zone.IN_PLAY);
        int stanislava = s.ready("Anna", "Stanislava", 11);
        int indira = s.ready("Anna", "Indira", 2);
        int signet = s.on("Anna", "Signet of King Saul, The", stanislava);
        s.turn("Anna", Phase.MINION).run("Anna: use Heidelberg Castle, Germany", "Anna: Stanislava", "Anna: Indira",
                "Anna: move 1 blood from Stanislava to Indira", "Anna: move Signet of King Saul, The to Indira",
                "Anna: move 1 blood from Stanislava to Indira", "Anna: done");
        assertEquals(9, s.c(stanislava).counters(), log(s));
        assertEquals(3, s.c(indira).counters(), "capacity 3: the second blood goes to the bank");
        assertEquals(indira, s.c(signet).host());
    }

    /** Black Metamorphosis: 1 optional additional strike (limited) each round. */
    @Test
    void blackMetamorphosis() {
        Scenario s = Scenario.table("Anna", "Bob");
        int stanislava = s.ready("Anna", "Stanislava", 11);
        s.on("Anna", "Black Metamorphosis", stanislava);
        s.ready("Bob", "Kamile Paukstys", 5);
        s.turn("Anna", Phase.MINION).run("Anna: Stanislava bleeds Bob", "Bob: Kamile Paukstys blocks",
                "Anna: use the additional strike from Black Metamorphosis");
        assertTrue(s.g.log().contains("Stanislava gets 1 additional strike(s) from Black Metamorphosis"), log(s));
    }

    /** Form of Mist [PRO]: combat ends, then the blocked vampire may burn 1 blood to go on as if unblocked, +1 stealth. */
    @Test
    void formOfMist() {
        Scenario s = Scenario.table("Anna", "Bob");
        int indira = s.ready("Anna", "Indira", 3);
        s.hand("Anna", "Form of Mist");
        int kamile = s.ready("Bob", "Kamile Paukstys", 5);
        s.turn("Anna", Phase.MINION).run("Anna: Indira bleeds Bob", "Bob: Kamile Paukstys blocks",
                "Anna: Form of Mist [PRO]", "Anna: yes");
        assertTrue(s.g.log().contains("Indira's action continues as if unblocked"), log(s));
        assertTrue(s.c(kamile).locked(), "the blocker stays locked");
        assertEquals(29, s.pool("Bob"), log(s));
        assertEquals(2, s.c(indira).counters());
    }

    /**
     * Life Boon: played as a Methuselah would be ousted, it keeps them in the game; the booner then takes the victory
     * point they would gain, and the card burns.
     */
    @Test
    void lifeBoon() {
        Scenario s = Scenario.table("Anna", "Bob", "Carol", "Dave");
        s.ready("Anna", "Indira", 3);
        s.ready("Bob", "Kamile Paukstys", 5);
        int boon = s.card("Dave", "Life Boon", Zone.HAND);
        s.pool("Bob", 1);
        s.pool("Carol", 1);
        s.pool("Dave", 10);
        s.turn("Anna", Phase.MINION).run("Anna: Indira bleeds Bob", "Dave: play Life Boon", "Dave: 1");
        assertFalse(s.g.player(s.seat("Bob")).ousted, log(s));
        assertEquals(1, s.pool("Bob"));
        assertEquals(9, s.pool("Dave"));
        assertEquals(Zone.IN_PLAY, s.c(boon).zone());
        s.turn("Bob", Phase.MINION).run("Bob: Kamile Paukstys bleeds Carol");
        assertTrue(s.g.player(s.seat("Carol")).ousted, log(s));
        assertEquals(Vp.ONE, s.g.player(s.seat("Dave")).vp, log(s));
        assertEquals(Vp.ZERO, s.g.player(s.seat("Bob")).vp);
        assertEquals(7, s.pool("Bob"), "the 6 pool stays with Bob");
        assertEquals(Zone.ASH_HEAP, s.c(boon).zone());
    }

    /** The pool Parity Shift gives can pay for a Life Boon that saves its target from the oust (LSJ 20100527). */
    @Test
    void lifeBoonWithParityShiftPool() {
        Scenario s = Scenario.table("Anna", "Bob", "Carl");
        s.ready("Anna", "Ayelech", 3);
        s.pool("Anna", 1);
        s.pool("Bob", 3);
        s.pool("Carl", 1);
        s.hand("Anna", "Parity Shift");
        s.hand("Carl", "Life Boon");
        s.turn("Anna", Phase.MINION).run("Anna: Ayelech plays Parity Shift", "Anna: Bob",
                "Anna: 1 point to Anna", "Anna: 1 point to Carl", "Anna: 1 point to Carl", "Anna: Ayelech: 2 votes for",
                "Carl: play Life Boon", "Carl: 1");
        assertFalse(s.g.player(s.seat("Bob")).ousted, log(s));
        assertEquals(1, s.pool("Bob"));
        assertEquals(2, s.pool("Carl"), "1 + 2 from Parity Shift, 1 given");
    }

    /**
     * After Form of Mist [PRO] the action may be blocked again, and a card made for "the resulting combat" if this
     * vampire blocks gives its effect again in the second one (LSJ 20010814-2): Spirit's Touch's maneuver, woken by
     * Eyes of Argus [AUS] to block a second time.
     */
    @Test
    void secondBlockAfterFormOfMist() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Indira", 3);
        s.hand("Anna", "Form of Mist");
        s.ready("Bob", "Trevon Parker", 6);
        s.hand("Bob", "Spirit's Touch", "Eyes of Argus", "Precognition");
        s.turn("Anna", Phase.MINION).run("Anna: Indira hunts", "Bob: Trevon Parker blocks", "Bob: play Spirit's Touch [AUS]",
                "Anna: Form of Mist [PRO]", "Anna: yes",
                "Bob: play Eyes of Argus [AUS]", "Bob: Trevon Parker blocks", "Bob: play Precognition [aus]",
                "Bob: use an optional maneuver");
        assertTrue(s.g.log().contains("Indira's action continues as if unblocked"), log(s));
        assertTrue(s.g.log().stream().filter(l -> l.startsWith("Indira is blocked by Trevon Parker")).count() == 2, log(s));
        assertTrue(s.g.log().contains("Trevon Parker maneuvers to long range"), log(s));
    }

    /** The same for Precognition [AUS]'s prevention (LSJ 20010814-2). */
    @Test
    void secondBlockPrecognition() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Indira", 3);
        s.hand("Anna", "Form of Mist");
        s.ready("Bob", "Trevon Parker", 6);
        s.hand("Bob", "Precognition", "Eyes of Argus", "Spirit's Touch");
        s.turn("Anna", Phase.MINION).run("Anna: Indira hunts", "Bob: Trevon Parker blocks", "Bob: play Precognition [AUS]",
                "Anna: Form of Mist [PRO]", "Anna: yes",
                "Bob: play Eyes of Argus [AUS]", "Bob: Trevon Parker blocks", "Bob: play Spirit's Touch [aus]",
                "Bob: use Precognition");
        assertTrue(s.g.log().stream().filter(l -> l.startsWith("Indira is blocked by Trevon Parker")).count() == 2, log(s));
        assertTrue(s.g.log().contains("Trevon Parker prevents 1 damage"), log(s));
    }

    /** A card that became a vampire stays one when Banishment moves it to the uncontrolled region (G00054, RTR 19990712). */
    @Test
    void banishedChildeStaysAVampire() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Leumeah", 4);
        s.ready("Anna", "Stanislava", 11);
        int childe = s.card("Anna", "Childe of the Revolution", Zone.HAND);
        s.hand("Anna", "Banishment");
        s.turn("Anna", Phase.MINION).run("Anna: Leumeah plays Childe of the Revolution",
                "Anna: Childe of the Revolution hunts", "Anna: Stanislava plays Banishment",
                "Anna: Childe of the Revolution", "Anna: Stanislava: 4 votes for");
        assertEquals(Zone.UNCONTROLLED, s.c(childe).zone(), log(s));
        assertTrue(s.g.isVampire(childe), "still a vampire, to be influenced again");
        assertEquals(1, s.g.capacity(childe));
    }

    /**
     * Delaying Tactics on the referendum of one Anarch Revolt does not stop one called on another copy: the actions of
     * different cards in play are different actions (LSJ 20020201).
     */
    @Test
    void delayingTacticsOnAnarchRevolt() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Ayelech", 4);
        s.ready("Anna", "Leumeah", 4);
        s.card("Bob", "Anarch Revolt", Zone.IN_PLAY);
        s.card("Bob", "Anarch Revolt", Zone.IN_PLAY);
        s.ready("Bob", "Lauren", 4);
        s.hand("Bob", "Delaying Tactics");
        s.turn("Anna", Phase.MINION).run();
        Question q = s.pending();
        String call = q.options().stream().filter(o -> o.label().equals("Ayelech calls a referendum on Anarch Revolt"))
                .findFirst().orElseThrow(() -> new AssertionError(q.toString())).id();
        s.g.answer(call);
        s.run("Anna: Ayelech: 2 votes for", "Bob: play Delaying Tactics");
        assertTrue(s.g.log().contains("the referendum is cancelled"), log(s));
        assertEquals(1, s.labels().stream().filter(l -> l.equals("Leumeah calls a referendum on Anarch Revolt")).count(),
                "the other copy's referendum, not the delayed one's: " + s.labels());
    }

    // ---- Milestone 5 rulings ------------------------------------------------------------------------------------

    /** Ingrid Rossler influenced out: her +2 transfers are not for the influence phase under way (RTR 20180303). */
    @Test
    void ingridInfluencedOut() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Indira", 3);
        s.uncontrolled("Anna", "Ingrid Rossler", 9);
        s.uncontrolled("Anna", "Kamile Paukstys", 0); // the phase stays open
        s.turn("Anna", Phase.INFLUENCE).run();
        s.answer("Anna: move Ingrid Rossler to the ready region");
        s.pending();
        assertEquals(4, s.g.player(s.seat("Anna")).transfers, log(s));
    }

    /** Ennoia's Theater requires a Gangrel or a Gangrel antitribu (ANK 20190203); its transfer any time in the phase (RTR 20180303). */
    @Test
    void ennoiasTheater() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Hartmut Stover", 10);
        s.hand("Anna", "Ennoia's Theater");
        s.turn("Anna", Phase.MASTER).run("Anna: play Ennoia's Theater");
        assertTrue(s.g.log().stream().anyMatch(l -> l.contains("Ennoia's Theater")), log(s));
        s.uncontrolled("Anna", "Indira", 0);
        s.turn("Anna", Phase.INFLUENCE).run();
        s.answer("Anna: move 1 pool to Indira");
        s.answer("Anna: use Ennoia's Theater \"transfer\"");
        s.pending();
        assertEquals(4, s.g.player(s.seat("Anna")).transfers, "4 - 1 + 1: " + log(s));
    }

    /** Giant's Blood cannot target an uncontrolled vampire (LSJ 20061109). */
    @Test
    void giantsBloodNotUncontrolled() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Indira", 1);
        s.uncontrolled("Anna", "Kamile Paukstys", 1);
        s.hand("Anna", "Giant's Blood");
        s.turn("Anna", Phase.MASTER).run("Anna: play Giant's Blood");
        assertFalse(s.labels().contains("Kamile Paukstys"), s.labels().toString());
    }

    /** Heidelberg Castle is not used during an action: its after-resolution windows included (ANK 20171124). */
    @Test
    void heidelbergNotDuringAnAction() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.card("Anna", "Heidelberg Castle, Germany", Zone.IN_PLAY);
        s.ready("Anna", "Stanislava", 11);
        s.ready("Anna", "Indira", 2);
        s.turn("Anna", Phase.MINION).run();
        s.answer("Anna: Stanislava bleeds Bob");
        while (s.g.action != null && s.pending() != null) {
            assertFalse(s.labels().stream().anyMatch(l -> l.contains("Heidelberg")), s.pending().toString());
            Question q = s.pending();
            s.g.answer(q.options().stream().filter(Question.Option::pass).findFirst().orElse(q.options().getFirst()).id());
        }
        assertTrue(s.labels().contains("use Heidelberg Castle, Germany"), "between actions: " + s.labels());
    }

    /** Heidelberg Castle can be used between two actions in another Methuselah's turn (ANK 20210608). */
    @Test
    void heidelbergInAnotherTurn() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.card("Anna", "Heidelberg Castle, Germany", Zone.IN_PLAY);
        int stanislava = s.ready("Anna", "Stanislava", 11);
        int indira = s.ready("Anna", "Indira", 1);
        s.ready("Bob", "Kamile Paukstys", 5);
        s.turn("Bob", Phase.MINION).run("Bob: Kamile Paukstys hunts", "Anna: use Heidelberg Castle, Germany", "Anna: Stanislava", "Anna: Indira",
                "Anna: move 1 blood from Stanislava to Indira", "Anna: done");
        assertEquals(10, s.c(stanislava).counters(), log(s));
        assertEquals(2, s.c(indira).counters());
    }

    /** Several Life Boons on one Methuselah reserve a series of victory points, in order (RTR 19951017). */
    @Test
    void lifeBoonsInSeries() {
        Scenario s = Scenario.table("Anna", "Bob", "Carol", "Dave", "Eve");
        s.ready("Anna", "Indira", 3);
        s.ready("Anna", "Hanna Nokelainen", 4);
        s.ready("Bob", "Kamile Paukstys", 5);
        s.hand("Dave", "Life Boon");
        s.hand("Eve", "Life Boon");
        s.pool("Bob", 1);
        s.pool("Carol", 1);
        s.turn("Anna", Phase.MINION).run("Anna: Indira bleeds Bob", "Dave: play Life Boon", "Dave: 1",
                "Anna: Hanna Nokelainen bleeds Bob", "Eve: play Life Boon", "Eve: 1");
        assertEquals(1, s.pool("Bob"), log(s));
        s.pool("Dave", 1);
        s.turn("Bob", Phase.MINION).run("Bob: Kamile Paukstys bleeds Carol");
        assertEquals(Vp.ONE, s.g.player(s.seat("Dave")).vp, "the first Boon's point: " + log(s));
        s.g.player(s.seat("Bob")).zone(Zone.READY).forEach(m -> s.g.card(m).locked = false);
        s.turn("Bob", Phase.MINION, 5).run("Bob: Kamile Paukstys bleeds Dave");
        assertTrue(s.ousted("Dave"), log(s));
        assertEquals(Vp.ONE, s.g.player(s.seat("Eve")).vp, "the second Boon's point");
        assertEquals(Vp.ZERO, s.g.player(s.seat("Bob")).vp);
    }

    /** A Methuselah gone below 0 pool: the Life Boon must give enough to make up for it (RTR 19970630). */
    @Test
    void lifeBoonCoversNegativePool() {
        Scenario s = Scenario.table("Anna", "Bob", "Carol");
        s.ready("Anna", "Stanislava", 11);
        s.hand("Carol", "Life Boon");
        s.pool("Bob", 1);
        s.turn("Anna", Phase.MINION).run("Anna: Stanislava bleeds Bob", "Carol: play Life Boon");
        Question q = s.pending();
        assertEquals(-2, s.pool("Bob"), log(s));
        assertFalse(s.labels().contains("1") || s.labels().contains("2"), q.toString());
        assertTrue(s.labels().contains("3"), q.toString());
    }

    /**
     * Ousted together with their prey, the Boon's target keeps the 6 pool and the booner takes the point
     * (LSJ 20021029); a Life Boon on your predator gives you nothing when they oust you (RTR 20000501).
     */
    @Test
    void lifeBoonAndSimultaneousOusts() {
        Scenario s = Scenario.table("Anna", "Bob", "Carol", "Dave");
        s.hand("Dave", "Life Boon");
        s.pool("Bob", 1);
        s.pool("Carol", 1);
        s.turn("Anna", Phase.MINION);
        s.g.batch++;
        s.g.burnPool(s.seat("Bob"), 1);
        s.g.burnPool(s.seat("Carol"), 1);
        s.g.endBatch();
        s.run("Dave: play Life Boon", "Dave: 1");
        assertFalse(s.ousted("Bob"), log(s));
        assertTrue(s.ousted("Carol"));
        assertEquals(7, s.pool("Bob"), "1 + 6");
        assertEquals(Vp.ONE, s.g.player(s.seat("Dave")).vp);
        Scenario t = Scenario.table("Anna", "Bob", "Carol", "Dave");
        t.hand("Dave", "Life Boon");
        t.pool("Carol", 1);
        t.turn("Anna", Phase.MINION);
        t.g.burnPool(t.seat("Carol"), 1);
        t.run("Dave: play Life Boon", "Dave: 1");
        t.pool("Dave", 1);
        t.g.burnPool(t.seat("Dave"), 1);
        t.run();
        assertTrue(t.ousted("Dave"), String.join("\n", t.g.log()));
        assertEquals(Vp.ONE, t.g.player(t.seat("Carol")).vp, "Dave is being ousted: Carol keeps her point");
    }

    /** Banishment is not directed: Secure Haven does not protect the vampire (ANK 20221019-3). */
    @Test
    void banishmentPastSecureHaven() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Stanislava", 11);
        int kamile = s.ready("Bob", "Kamile Paukstys", 5);
        s.on("Bob", "Secure Haven", kamile);
        s.hand("Anna", "Banishment");
        s.turn("Anna", Phase.MINION).run("Anna: Stanislava plays Banishment", "Anna: Kamile Paukstys",
                "Anna: Stanislava: 4 votes for");
        assertEquals(Zone.UNCONTROLLED, s.c(kamile).zone(), log(s));
    }

    /**
     * A banished vampire's capacity from cards on it is paused while uncontrolled, and its blood does not drain when
     * it comes back: the effects resume (PIB 20140122); it comes back unlocked (LSJ 20060213).
     */
    @Test
    void banishedVampireComesBack() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Stanislava", 11);
        int kamile = s.ready("Bob", "Kamile Paukstys", 6);
        s.on("Bob", "Camarilla Vitae Slave", kamile);
        s.c(kamile).locked = true;
        s.hand("Anna", "Banishment");
        s.turn("Anna", Phase.MINION).run("Anna: Stanislava plays Banishment", "Anna: Kamile Paukstys",
                "Anna: Stanislava: 4 votes for");
        assertEquals(5, s.g.capacity(kamile), "the Slave's +1 is paused");
        s.turn("Bob", Phase.INFLUENCE).run("Bob: move Kamile Paukstys to the ready region");
        assertEquals(Zone.READY, s.c(kamile).zone(), log(s));
        assertEquals(6, s.c(kamile).counters(), "no drain: the +1 capacity is back");
        assertFalse(s.c(kamile).locked());
    }

    /**
     * Rewilding is directed at the location's controller (G00036): only they may block. On a location on a minion
     * (The Ankara Citadel), still the Methuselah who controls it (LSJ 20090324).
     */
    @Test
    void rewildingIsDirectedAtTheController() {
        Scenario s = Scenario.table("Anna", "Bob", "Carol");
        s.ready("Anna", "Stanislava", 11);
        int kamile = s.ready("Bob", "Kamile Paukstys", 5);
        int ankara = s.on("Bob", "Ankara Citadel, Turkey, The", kamile);
        s.ready("Carol", "Indira", 3);
        s.hand("Anna", "Rewilding");
        s.turn("Anna", Phase.MINION).run("Anna: Stanislava plays Rewilding", "Anna: Bob",
                "Anna: Ankara Citadel, Turkey, The");
        assertEquals(Zone.ASH_HEAP, s.c(ankara).zone(), log(s) + "\n" + s.pending());
        assertEquals(28, s.pool("Bob"));
        assertTrue(s.asked("Carol", "action.block").isEmpty(), "only Bob may block");
    }

    /** The Slave's Discipline stays when the retainer is burned (LSJ 19970224). */
    @Test
    void vitaeSlaveDisciplineStays() {
        Scenario s = Scenario.table("Anna", "Bob");
        int mark = s.ready("Anna", "Mark Decker", 8);
        int slave = s.on("Anna", "Camarilla Vitae Slave", mark);
        s.turn("Anna", Phase.MASTER).run("Anna: use Camarilla Vitae Slave", "Anna: ANI");
        s.g.burn(slave);
        assertTrue(s.g.has(mark, new DisciplineLevel(Discipline.ANIMALISM, true)), log(s));
    }

    /** Beast Meld [ANI][PRO] is played as the action is announced, before other modifiers (ANK 20190425). */
    @Test
    void beastMeldAsAnnounced() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Stanislava", 11);
        s.hand("Anna", "Beast Meld");
        s.turn("Anna", Phase.MINION).run();
        s.answer("Anna: Stanislava hunts");
        Question q = s.pending();
        assertEquals("action.announced", q.kind(), q.toString());
        assertTrue(s.labels().contains("play Beast Meld [ANI][PRO] with Stanislava"), q.toString());
    }

    /** Instantaneous Transformation [CEL][PRO] unlocks the vampire after a successful action (LSJ 20070411). */
    @Test
    void instantaneousTransformation() {
        Scenario s = Scenario.table("Anna", "Bob");
        int stanislava = s.ready("Anna", "Stanislava", 10);
        s.hand("Anna", "Instantaneous Transformation");
        s.turn("Anna", Phase.MINION).run("Anna: Stanislava hunts", "Anna: play Instantaneous Transformation [CEL][PRO]");
        assertFalse(s.c(stanislava).locked(), log(s));
    }

    /** Form of Mist [PRO] in a combat that a successful action began (Deep Song): no "as if unblocked" (G00098). */
    @Test
    void formOfMistAfterASuccessfulAction() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Stanislava", 11);
        s.hand("Anna", "Deep Song");
        s.ready("Bob", "Kamile Paukstys", 5);
        s.hand("Bob", "Form of Mist");
        s.turn("Anna", Phase.MINION).run("Anna: Stanislava plays Deep Song [ANI]", "Anna: Bob", "Anna: Kamile Paukstys",
                "Bob: Form of Mist [PRO]");
        assertTrue(s.g.log().stream().noneMatch(l -> l.contains("as if unblocked")), log(s));
    }

    /** After Form of Mist, the Methuselahs who declined to block don't get another chance (ANK 20190116). */
    @Test
    void formOfMistDeclinersStayDeclined() {
        Scenario s = Scenario.table("Anna", "Bob", "Carol");
        s.ready("Anna", "Indira", 3);
        s.hand("Anna", "Form of Mist");
        s.ready("Bob", "Kamile Paukstys", 5);
        s.ready("Carol", "Trevon Parker", 4);
        s.hand("Carol", "Spirit's Touch");
        // a hunt is undirected: the prey Bob and the predator Carol may block; Bob declines, Carol blocks
        s.turn("Anna", Phase.MINION).run("Anna: Indira hunts", "Bob: no block", "Carol: Trevon Parker blocks",
                "Carol: play Spirit's Touch [aus]", "Anna: Form of Mist [PRO]", "Anna: yes");
        assertTrue(s.g.log().contains("Indira's action continues as if unblocked"), log(s));
        assertEquals(1, s.asked("Bob", "action.block").size(), "Bob is not asked again");
    }

    /** Two Anarch Revolts: 1 pool each (LSJ 19980225). */
    @Test
    void anarchRevoltsAreCumulative() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.card("Anna", "Anarch Revolt", Zone.IN_PLAY);
        s.card("Anna", "Anarch Revolt", Zone.IN_PLAY);
        s.ready("Bob", "Stanislava", 11);
        s.turn("Bob", Phase.UNLOCK).run();
        assertEquals(28, s.pool("Bob"), log(s));
    }

    /** Effective Management cannot be played with an empty crypt (G00126). */
    @Test
    void effectiveManagementNeedsACrypt() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Indira", 3);
        s.hand("Anna", "Effective Management");
        s.turn("Anna", Phase.MASTER);
        assertFalse(s.labels().contains("play Effective Management"), s.labels().toString());
        s.crypt("Anna", "Kamile Paukstys");
        s.turn("Anna", Phase.MASTER);
        assertTrue(s.labels().contains("play Effective Management"), s.labels().toString());
    }

    /** Fear of Mekhet can move onto a vampire in torpor (ANK 20210109). */
    @Test
    void fearOfMekhetMovesIntoTorpor() {
        Scenario s = Scenario.table("Anna", "Bob");
        int stanislava = s.ready("Bob", "Stanislava", 8);
        int fear = s.on("Anna", "Fear of Mekhet", stanislava);
        int xaviar = s.g.newCard(201478, s.seat("Bob"), Zone.TORPOR); // the advanced Xaviar
        s.g.card(xaviar).counters = 2;
        s.ready("Anna", "Indira", 3);
        s.turn("Bob", Phase.UNLOCK).run("Anna: Xaviar");
        assertEquals(xaviar, s.c(fear).host(), log(s));
        assertEquals(3, s.c(stanislava).counters());
    }

    /** Hand of Conrad's action fizzles if the Hand is no longer on the acting vampire as it resolves (G00139, RTR 19960221). */
    @Test
    void handOfConradActionFizzles() {
        Scenario s = Scenario.table("Anna", "Bob");
        int indira = s.ready("Anna", "Indira", 3);
        int mark = s.ready("Anna", "Mark Decker", 8);
        int hand = s.on("Anna", "Hand of Conrad", indira);
        int kamile = s.card("Anna", "Kamile Paukstys", Zone.ASH_HEAP);
        s.turn("Anna", Phase.MINION).run();
        s.answer("Anna: Indira others Hand of Conrad");
        if (s.pending() != null && s.pending().kind().equals("action.target")) {
            s.answer("Anna: Kamile Paukstys");
        }
        s.g.putOn(hand, mark); // moved away during the action (Heidelberg Castle could do it)
        s.run();
        assertEquals(Zone.ASH_HEAP, s.c(kamile).zone(), log(s));
        assertTrue(s.g.log().stream().anyMatch(l -> l.contains("no longer provides it")), log(s));
    }

    /**
     * Grimgroth: "mage allies cost Tremere you control 2 fewer pool", pool only. A mage costing 3 pool and 1 blood costs
     * 1 pool and still 1 blood; Erebus's "blood or pool" takes it off both (ENGINE-CONV-027).
     */
    @Test
    void grimgrothTakesOnlyPoolOffAMage() {
        Scenario s = Scenario.table("Anna", "Bob");
        int grimgroth = s.ready("Anna", "Grimgroth", 4);
        int mage = s.card("Anna", "Test Blood Mage", Zone.HAND);
        s.turn("Anna", Phase.MINION).run("Anna: Grimgroth recruits Test Blood Mage");
        assertEquals(Zone.READY, s.c(mage).zone(), log(s));
        assertEquals(29, s.pool("Anna"), "3 pool less 2");
        assertEquals(3, s.c(grimgroth).counters(), "the blood cost stays: 1 blood paid");
    }

    /** Erebus: "1 fewer blood or pool" comes off a blood cost and a pool cost alike (ENGINE-CONV-027). */
    @Test
    void erebusTakesOffBloodAndPool() {
        Scenario s = Scenario.table("Anna", "Bob");
        int erebus = s.ready("Anna", "Erebus", 3);
        int wraith = s.card("Anna", "Test Blood Mage", Zone.HAND); // a test card that is a mage and a wraith
        s.turn("Anna", Phase.MINION).run("Anna: Erebus recruits Test Blood Mage");
        assertEquals(Zone.READY, s.c(wraith).zone(), log(s));
        assertEquals(28, s.pool("Anna"), "3 pool less 1");
        assertEquals(3, s.c(erebus).counters(), "1 blood less 1: none paid");
    }
}
