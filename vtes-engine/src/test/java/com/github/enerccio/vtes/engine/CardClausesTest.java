package com.github.enerccio.vtes.engine;

import org.junit.jupiter.api.Test;

import static com.github.enerccio.vtes.engine.DeckRulingsTest.asked;
import static com.github.enerccio.vtes.engine.DeckRulingsTest.log;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Single clauses of card texts: limits per vampire, mandatory strikes, votes against, directed actions and keywords. */
class CardClausesTest {

    /** "A vampire can play only one Immortal Grapple each round": the opposing vampire may still play its own. */
    @Test
    void immortalGrappleOnePerVampire() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Calebos", 6);
        s.hand("Anna", "Immortal Grapple");
        s.ready("Bob", "Agrippina", 5);
        s.hand("Bob", "Immortal Grapple");
        s.turn("Anna", Phase.MINION).run("Anna: Calebos bleeds Bob", "Bob: Agrippina blocks", "Anna: Immortal Grapple [pot]");
        assertTrue(s.asked("Bob", "combat.before_strikes").stream()
                .anyMatch(q -> q.options().stream().anyMatch(o -> o.label().contains("Immortal Grapple"))), asked(s));
    }

    /** "A vampire can play only one Quickness each round": not [cel] and then [CEL] in the same round. */
    @Test
    void quicknessOncePerRoundAcrossModes() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Tamoszius", 6);
        s.hand("Anna", "Quickness", "Quickness");
        s.ready("Bob", "Kathy Glens", 5);
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius bleeds Bob", "Bob: Kathy Glens blocks", "Anna: Quickness [cel]");
        long offers = s.asked("Anna", "combat.additional").stream()
                .filter(q -> q.options().stream().anyMatch(o -> o.label().contains("Quickness"))).count();
        assertEquals(1, offers, asked(s));
    }

    /** Renegade Garou's additional strike each round is mandatory (G00134, PIB 20121028): taken with no question. */
    @Test
    void renegadeGarouAdditionalStrikeIsMandatory() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Renegade Garou", 3);
        s.ready("Bob", "Kathy Glens", 5);
        s.turn("Bob", Phase.MINION).run("Bob: Kathy Glens bleeds Anna", "Anna: Renegade Garou blocks");
        assertTrue(log(s).contains("Renegade Garou gets 1 additional strike(s) from Renegade Garou"), log(s));
        assertFalse(s.asked("Anna", "combat.additional").stream()
                .anyMatch(q -> q.options().stream().anyMatch(o -> o.label().contains("use the additional strike"))), asked(s));
    }

    /** Protected District: the primogen's +3 votes are against the referendum (G00159). */
    @Test
    void protectedDistrictVotesAgainst() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Addison Payne", 6);
        s.hand("Anna", "Protected District");
        s.ready("Bob", "Kathy Glens", 6);
        s.hand("Bob", "Kine Resources Contested");
        s.turn("Bob", Phase.MINION).run("Bob: Kathy Glens plays Kine Resources Contested", "Bob: Anna", "Bob: Anna",
                "Bob: Anna", "Bob: Bob", "Bob: Kine Resources Contested: 1 vote for", "Anna: Protected District");
        assertTrue(log(s).contains("the referendum fails"), log(s));
    }

    /** Dogged Pursuit [ani]: the locked Ravnos unlocks and blocks. */
    @Test
    void doggedPursuitUnlocksAndBlocks() {
        Scenario s = Scenario.table("Anna", "Bob");
        int andrei = s.ready("Anna", "Andrei Puxon", 6);
        s.c(andrei).locked = true;
        s.hand("Anna", "Dogged Pursuit");
        s.ready("Bob", "Kathy Glens", 5);
        s.turn("Bob", Phase.MINION).run("Bob: Kathy Glens bleeds Anna", "Anna: Dogged Pursuit [ani]");
        assertTrue(log(s).contains("is blocked by Andrei Puxon"), log(s));
    }

    /** Distant Friend is a (D) action: at a cross-table Methuselah's vampire, that Methuselah may block it. */
    @Test
    void distantFriendIsDirected() {
        Scenario s = Scenario.table("Anna", "Bob", "Carl", "Dan");
        s.ready("Anna", "Alexa Draper", 6);
        s.hand("Anna", "Distant Friend");
        s.ready("Carl", "Kathy Glens", 5);
        s.turn("Anna", Phase.MINION).until("Anna: Alexa Draper plays Distant Friend [dom][pre]");
        s.run("Anna: Carl", "Anna: Kathy Glens");
        assertTrue(s.asked("Carl", "action.block").stream().findAny().isPresent()
                || DeckRulingsTest.offered(s, "Carl", "Kathy Glens blocks"), asked(s) + log(s));
    }

    /** "Infernal." on a vampire's card makes it infernal (Sargon). */
    @Test
    void sargonIsInfernal() {
        Scenario s = Scenario.table("Anna", "Bob");
        int sargon = s.ready("Anna", "Sargon", 5);
        assertTrue(s.g.infernal(sargon));
    }

    /** Aye: "If this Laibon burns a minion ... he or she burns one Aye": in combat, the ally the Laibon burned. */
    @Test
    void ayeBurnsWhenTheLaibonBurnsAnAlly() {
        Scenario s = Scenario.table("Anna", "Bob");
        int abu = s.ready("Anna", "Abu Nuwasi", 3);
        int aye = s.on("Anna", "Aye", abu);
        s.card("Bob", "Political Ally", Zone.READY);
        s.turn("Bob", Phase.MINION).run("Bob: Political Ally bleeds Anna", "Anna: Abu Nuwasi blocks");
        assertTrue(log(s).contains("Political Ally") && s.g.card(aye).zone == Zone.ASH_HEAP, log(s) + asked(s));
    }

    /** Dagger: "Burn this weapon if any damage from it is prevented." */
    @Test
    void daggerBurnsWhenItsDamageIsPrevented() {
        Scenario s = Scenario.table("Anna", "Bob");
        int kathy = s.ready("Anna", "Kathy Glens", 5);
        int dagger = s.on("Anna", "Dagger", kathy);
        int tam = s.ready("Bob", "Tamoszius", 5);
        s.on("Bob", "Flak Jacket", tam);
        s.turn("Anna", Phase.MINION).run("Anna: Kathy Glens bleeds Bob", "Bob: Tamoszius blocks", "Anna: Dagger: strength+1",
                "Bob: Flak Jacket");
        assertEquals(Zone.ASH_HEAP, s.g.card(dagger).zone, log(s) + asked(s));
    }

    /** Dark Influences: "That card cannot be played again this turn." */
    @Test
    void darkInfluencesBansTheCardThisTurn() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Kathy Glens", 5);
        s.ready("Anna", "Tamoszius", 5);
        s.hand("Anna", "Computer Hacking", "Computer Hacking");
        s.hand("Bob", "Dark Influences");
        s.turn("Anna", Phase.MINION).run("Anna: Kathy Glens plays Computer Hacking", "Bob: Dark Influences");
        assertTrue(log(s).contains("Computer Hacking is cancelled"), log(s) + asked(s));
        assertFalse(s.labels().stream().anyMatch(l -> l.contains("plays Computer Hacking")), s.labels().toString());
    }

    /** Deal with the Devil: "Do not replace this card until after you discard your hand": the replacement is kept. */
    @Test
    void dealWithTheDevilReplacesAfterTheDiscard() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Kathy Glens", 5);
        s.hand("Anna", "Deal with the Devil", "Computer Hacking", "Computer Hacking");
        s.library("Anna", "Bum's Rush", "Bum's Rush", "Bum's Rush", "Bum's Rush", "Bum's Rush", "Bum's Rush", "Bum's Rush",
                "Bum's Rush", "Bum's Rush", "Bum's Rush");
        s.turn("Anna", Phase.MASTER).run("Anna: play Deal with the Devil");
        assertEquals(3, s.g.player(s.seat("Anna")).zone(Zone.ASH_HEAP).size(), "two discarded and the card: " + log(s));
    }

    /** Cryptic Mission [THA]: "1 unpreventable damage to any ally or retainer": a retainer too. */
    @Test
    void crypticMissionDamagesARetainer() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Arjun Shah", 5);
        s.hand("Anna", "Cryptic Mission");
        int kathy = s.ready("Bob", "Kathy Glens", 5);
        int spy = s.on("Bob", "Raven Spy", kathy);
        s.c(spy).counters = 1;
        s.turn("Anna", Phase.MINION).run("Anna: Arjun Shah plays Cryptic Mission [THA]", "Anna: Bob", "Anna: Raven Spy");
        assertEquals(Zone.ASH_HEAP, s.g.card(spy).zone, log(s) + asked(s));
    }

    /** Poker: "If all of the damage done by this strike is prevented by ... Fortitude, burn this weapon." */
    @Test
    void pokerBurnsWhenFortitudePreventsItAll() {
        Scenario s = Scenario.table("Anna", "Bob");
        int kathy = s.ready("Anna", "Kathy Glens", 5);
        int poker = s.on("Anna", "Poker", kathy);
        s.ready("Bob", "Lindsay Yates", 5);
        s.hand("Bob", "Hidden Strength");
        s.turn("Anna", Phase.MINION).run("Anna: Kathy Glens bleeds Bob", "Bob: Lindsay Yates blocks", "Anna: Poker",
                "Bob: (X = 1)");
        assertEquals(Zone.ASH_HEAP, s.g.card(poker).zone, log(s) + asked(s));
    }

    /** Proxy Kissed: "+1 level of Potence": an inferior Potence becomes superior, without being a Master: Discipline card. */
    @Test
    void proxyKissedRaisesALevel() {
        Scenario s = Scenario.table("Anna", "Bob");
        int eric = s.ready("Anna", "Eric Milliner", 2);
        s.on("Anna", "Proxy Kissed", eric);
        assertTrue(s.g.has(eric, new com.github.enerccio.vtes.cards.DisciplineLevel(com.github.enerccio.vtes.cards.Discipline.POTENCE, true)));
        assertTrue(s.g.has(eric, new com.github.enerccio.vtes.cards.DisciplineLevel(com.github.enerccio.vtes.cards.Discipline.FORTITUDE, false)));
        assertEquals(3, s.g.capacity(eric));
    }

    /** Polaris Coach: "A minion may have only one haven and only one vehicle": both limits hold. */
    @Test
    void polarisCoachHoldsBothLimits() {
        Scenario s = Scenario.table("Anna", "Bob");
        int kathy = s.ready("Anna", "Kathy Glens", 5);
        int tam = s.ready("Anna", "Tamoszius", 5);
        s.on("Anna", "Helicopter", kathy);
        int coach = s.card("Anna", "Polaris Coach", Zone.HAND);
        assertFalse(Rearrange.mayHold(s.g, coach, kathy), "a second vehicle");
        assertTrue(Rearrange.mayHold(s.g, coach, tam));
    }

    /** Haunt: "A location can have only one Haunt": a haunted location is no target. */
    @Test
    void oneHauntForALocation() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Brigitte Mandisa", 5);
        int barrens = s.card("Anna", "Barrens, The", Zone.IN_PLAY);
        int old = s.card("Anna", "Haunt", Zone.IN_PLAY);
        s.c(old).marked = barrens;
        s.hand("Anna", "Haunt");
        s.turn("Anna", Phase.MINION);
        assertFalse(s.labels().stream().anyMatch(l -> l.contains("plays Haunt [nec]")), s.labels().toString());
    }

    /** Minor Curse: "doesn't replace cards played by this minion until the end of the action". */
    @Test
    void minorCurseHoldsReplacements() {
        Scenario s = Scenario.table("Anna", "Bob");
        int kathy = s.ready("Anna", "Kathy Glens", 5);
        s.on("Bob", "Minor Curse", kathy);
        s.hand("Anna", "Computer Hacking");
        s.library("Anna", "Bum's Rush", "Bum's Rush");
        s.turn("Anna", Phase.MINION).run("Anna: Kathy Glens plays Computer Hacking");
        assertTrue(log(s).contains("Computer Hacking is not replaced until the action ends"), log(s));
    }

    /** Journal of Hrorsh: "Burn these counters if this card is moved." */
    @Test
    void journalLosesItsCountersWhenMoved() {
        Scenario s = Scenario.table("Anna", "Bob");
        int malachi = s.ready("Anna", "Malachi", 6);
        int tam = s.ready("Bob", "Tamoszius", 5);
        int journal = s.on("Anna", "Journal of Hrorsh", malachi);
        s.c(journal).counters = 2;
        s.turn("Anna", Phase.MINION);
        s.g.putOn(journal, tam);
        s.run("Anna: Malachi hunts");
        assertEquals(0, s.c(journal).counters, log(s));
    }

    /** Hexaped: "The Tremere antitribu who recruited it gets +1 bleed and +1 stealth when bleeding" the linked Methuselah. */
    @Test
    void hexapedLinksItsRecruiter() {
        Scenario s = Scenario.table("Anna", "Bob");
        int brooke = s.ready("Anna", "Brooke", 3);
        int hex = s.card("Anna", "Hexaped", Zone.READY);
        s.c(hex).counters = 3;
        s.c(hex).recruitedBy = brooke;
        s.turn("Anna", Phase.MINION).run("Anna: Hexaped action: link", "Anna: Bob");
        assertEquals(Zone.REMOVED, s.c(hex).zone, log(s) + asked(s));
        int pool = s.g.player(s.seat("Bob")).pool;
        s.run("Anna: Brooke bleeds Bob");
        assertEquals(pool - 2, s.g.player(s.seat("Bob")).pool, log(s) + asked(s));
    }

    /** The Path of Blood: "1 unpreventable environmental damage on acting vampires": not on an acting ally. */
    @Test
    void pathOfBloodSparesAnAlly() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Kathy Glens", 5);
        s.card("Anna", "Path of Blood, The", Zone.IN_PLAY);
        int ally = s.card("Bob", "Political Ally", Zone.READY);
        s.c(ally).counters = 1;
        s.turn("Bob", Phase.MINION).run("Bob: Political Ally burn");
        assertEquals(1, s.c(ally).counters, log(s) + asked(s));
    }

    /** Propaganda: "Titled vampires cannot block this action": a titled vampire is offered no block, an untitled one is. */
    @Test
    void propagandaKeepsTitledBlockersOut() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Kathy Glens", 5);
        s.ready("Bob", "Ayelech", 3);
        s.ready("Bob", "Brazil", 2);
        s.hand("Anna", "Propaganda");
        s.turn("Anna", Phase.MINION).run("Anna: Kathy Glens plays Propaganda [pre]");
        assertTrue(AnarchsRulingsTest.offered(s, "Bob", "Brazil blocks"), asked(s));
        assertFalse(AnarchsRulingsTest.offered(s, "Bob", "Ayelech blocks"), asked(s));
    }

    /** Sanguine Instruction: a Discipline the acting vampire has at superior, not one the other has at superior. */
    @Test
    void sanguineInstructionOffersItsDisciplines() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Tamoszius", 5);
        s.ready("Anna", "Felicia Mostrom", 5);
        s.hand("Anna", "Sanguine Instruction");
        s.turn("Anna", Phase.MINION).run("Anna: Tamoszius plays Sanguine Instruction", "Anna: Felicia Mostrom");
        java.util.List<String> labels = s.labels();
        assertEquals(java.util.List.of("PRESENCE"), labels, "not Celerity, Felicia's superior; not Auspex, Tamoszius's inferior");
    }

    /** Repulsion [pre]: the optional maneuver is only usable to get to long range. */
    @Test
    void repulsionManeuversOnlyToLongRange() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Lindsay Yates", 5);
        s.ready("Bob", "Tamoszius", 5);
        s.hand("Anna", "Repulsion");
        s.turn("Anna", Phase.MINION).run("Anna: Lindsay Yates bleeds Bob", "Anna: Repulsion [pre]", "Bob: Tamoszius blocks",
                "Anna: use an optional maneuver");
        assertTrue(log(s).contains("maneuvers to long range"), log(s) + asked(s));
    }

    /** Saulot's Avenging Fist: entering combat with a Tremere is a +1 stealth action, with another clan it is not. */
    @Test
    void avengingFistStealthOnlyAgainstTremere() {
        Scenario s = Scenario.table("Anna", "Bob");
        int a = s.ready("Anna", "Aniel", 6);
        s.on("Anna", "Saulot's Avenging Fist", a);
        s.ready("Bob", "Aidan Lyle", 7);
        s.ready("Bob", "Brazil", 2);
        s.turn("Anna", Phase.MINION).run("Anna: Aniel uses Saulot's Avenging Fist", "Anna: Bob", "Anna: Aidan Lyle",
                "Bob: Brazil blocks");
        assertTrue(log(s).contains("combat: Aniel and Aidan Lyle"), "+1 stealth, Brazil's block fails: " + log(s));
        Scenario t = Scenario.table("Anna", "Bob");
        int b = t.ready("Anna", "Aniel", 6);
        t.on("Anna", "Saulot's Avenging Fist", b);
        t.ready("Bob", "Aidan Lyle", 7);
        t.ready("Bob", "Brazil", 2);
        t.turn("Anna", Phase.MINION).run("Anna: Aniel uses Saulot's Avenging Fist", "Anna: Bob", "Anna: Brazil",
                "Bob: Aidan Lyle blocks");
        assertTrue(log(t).contains("blocked by Aidan Lyle"), log(t));
    }

    /** Veles' Hunt: once one fails, no minion can play another this game, not even one that came into play later. */
    @Test
    void velesHuntFailingBansTheCard() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "André the Manipulator", 6);
        s.ready("Anna", "Angus the Unruled", 10);
        s.ready("Bob", "Brazil", 2);
        s.hand("Anna", "Veles' Hunt", "Veles' Hunt");
        s.turn("Anna", Phase.MINION).run("Anna: André the Manipulator plays Veles' Hunt", "Bob: no block",
                "Anna: Brazil", "Anna: done voting");
        assertTrue(log(s).contains("the referendum fails"), log(s));
        assertTrue(s.labels().contains("Angus the Unruled hunts"), s.labels().toString());
        assertTrue(s.labels().stream().noneMatch(l -> l.contains("Veles")), s.labels().toString());
    }

    /** Angel's Gift: the optional maneuver is only usable to get to close range, so not at close range. */
    @Test
    void angelsGiftManeuverOnlyToClose() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Aniel", 6);
        s.ready("Bob", "Tamoszius", 5);
        s.hand("Anna", "Angel's Gift");
        s.turn("Anna", Phase.MINION).run("Anna: Aniel bleeds Bob", "Bob: Tamoszius blocks",
                "Anna: play Angel's Gift with Aniel");
        assertTrue(s.asked.stream().noneMatch(q -> q.options().stream().anyMatch(o -> o.label().contains("optional maneuver"))),
                "at close range: " + asked(s));
        assertTrue(log(s).contains("range: close"), log(s));
    }

    /** Talith: its "burn weapon with first strike" strike resolves first, so the opposing weapon is gone before it strikes. */
    @Test
    void talithBurnsTheWeaponFirst() {
        Scenario s = Scenario.table("Anna", "Bob");
        int r = s.ready("Anna", "Alexis Sorokin", 5);
        s.on("Anna", "Talith", r);
        int bob = s.ready("Bob", "Brandon Grime", 4);
        int saw = s.on("Bob", "Chainsaw", bob);
        s.turn("Anna", Phase.MINION).run("Anna: Alexis Sorokin bleeds Bob", "Bob: Brandon Grime blocks",
                "Anna: Talith: burn weapon with first strike", "Bob: Chainsaw: 3 damage", "Anna: Chainsaw");
        assertEquals(Zone.ASH_HEAP, s.c(saw).zone(), log(s));
        assertEquals(5, s.c(r).counters, "the Chainsaw burned before its strike: " + log(s));
    }
    /** "At close range, a vampire with Potence may destroy this weapon as a strike with first strike that costs 1 blood." */
    @Test
    void meatHookDestroyedByPotence() {
        Scenario s = Scenario.table("Anna", "Bob");
        int abiku = s.ready("Anna", "Abiku", 6);
        int hook = s.on("Anna", "Meat Hook", abiku);
        int agatha = s.ready("Bob", "Agatha", 4);
        s.turn("Anna", Phase.MINION).run("Anna: Abiku bleeds Bob", "Bob: Agatha blocks", "Bob: destroy Meat Hook");
        assertEquals(Zone.ASH_HEAP, s.c(hook).zone, log(s) + asked(s));
        assertEquals(2, s.c(agatha).counters, "1 blood for the strike, 1 to Abiku's hand strike: " + log(s));
    }

    /** Nocturn [OBT]: recruited again the same turn, at 1 more blood each time. */
    @Test
    void nocturnRecruitedAgainAtOneMoreBlood() {
        Scenario s = Scenario.table("Anna", "Bob");
        int badr = s.ready("Anna", "Badr, Shadow of Granada", 8);
        s.hand("Anna", "Nocturn", "Nocturn");
        s.turn("Anna", Phase.MINION).run("Anna: Badr, Shadow of Granada recruits Nocturn [OBT]", "Anna: Badr, Shadow of Granada recruits Nocturn [OBT]");
        assertEquals(8 - 1 - 2, s.c(badr).counters, log(s) + asked(s));
    }

    /** Blessed Audience is directed at the predator and the prey, each controlling a younger vampire: both may block. */
    @Test
    void blessedAudiencePredatorAndPreyMayBlock() {
        Scenario s = Scenario.table("Anna", "Bob", "Carl", "Dan");
        s.ready("Anna", "Gaël Pilet", 6);
        s.ready("Bob", "Muse", 3);
        s.ready("Dan", "Delilah Monroe", 4);
        s.ready("Carl", "Janet Langer", 3);
        s.hand("Anna", "Blessed Audience");
        s.turn("Anna", Phase.MINION).run("Anna: Gaël Pilet plays Blessed Audience [mel] (X = 3)");
        assertFalse(s.asked("Bob", "action.block").isEmpty(), log(s) + asked(s));
        assertFalse(s.asked("Dan", "action.block").isEmpty(), log(s) + asked(s));
        assertTrue(s.asked("Carl", "action.block").isEmpty(), log(s) + asked(s));
    }

    /** Inquisition: the controllers of the bishops it may choose may block, not only the prey (ENGINE-CONV-041). */
    @Test
    void inquisitionBlockedByBishopsControllers() {
        Scenario s = Scenario.table("Anna", "Bob", "Carl");
        s.ready("Anna", "Black Wallace", 6);
        s.ready("Carl", "Amelia", 7);
        s.ready("Bob", "Agatha", 4);
        s.hand("Anna", "Inquisition");
        s.turn("Anna", Phase.MINION).run("Anna: Black Wallace plays Inquisition");
        assertFalse(s.asked("Carl", "action.block").isEmpty(), log(s) + asked(s));
        assertTrue(s.asked("Bob", "action.block").isEmpty(), "Bob controls no bishop: " + log(s) + asked(s));
    }

    /** Pulse of the Canaille [aus]: "For the remainder of this turn, you may look at all Methuselahs' hands." */
    @Test
    void pulseOfTheCanailleShowsHandsForTheTurn() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Abiku", 6);
        s.hand("Anna", "Pulse of the Canaille");
        s.hand("Bob", "Deflection");
        s.turn("Anna", Phase.MINION).run("Anna: Abiku plays Pulse of the Canaille [aus]");
        assertTrue(new PlayerView(s.g, s.seat("Anna")).handOf(s.seat("Bob")) != null, log(s) + asked(s));
        assertTrue(new PlayerView(s.g, s.seat("Bob")).handOf(s.seat("Anna")) == null, log(s));
    }
    /** Final Loosening [aus] replaces the gain of a basic hunt: the hunter and the reacting Anarch gain 1 blood each. */
    @Test
    void finalLooseningReplacesAHunt() {
        Scenario s = Scenario.table("Anna", "Bob");
        int kathy = s.ready("Anna", "Kathy Glens", 2);
        s.on("Anna", "Aaron's Feeding Razor", kathy);
        int aluc = s.ready("Bob", "Aluc Romas de Leon", 3);
        s.hand("Bob", "Final Loosening");
        s.turn("Anna", Phase.MINION).run("Anna: Kathy Glens hunts", "Bob: play Final Loosening [aus] with Aluc Romas de Leon");
        assertEquals(3, s.c(kathy).counters, "1 instead of the razor's 2: " + log(s) + asked(s));
        assertEquals(4, s.c(aluc).counters, log(s));
    }

    /** Final Loosening [aus] replaces a diablerie's gain: the victim's blood goes to the bank. */
    @Test
    void finalLooseningReplacesADiablerie() {
        Scenario s = Scenario.table("Anna", "Bob", "Carl");
        int kathy = s.ready("Anna", "Kathy Glens", 1);
        s.torpor("Bob", "Trevon Parker", 4);
        int aluc = s.ready("Carl", "Aluc Romas de Leon", 3);
        s.hand("Carl", "Final Loosening");
        s.turn("Anna", Phase.MINION).run("Anna: Kathy Glens diablerises Trevon Parker",
                "Carl: play Final Loosening [aus] with Aluc Romas de Leon");
        assertEquals(2, s.c(kathy).counters, "1 instead of Trevon's 4: " + log(s) + asked(s));
        assertEquals(4, s.c(aluc).counters, log(s));
    }

    /** "The only minion cards that can be played during combat are combat cards" (p. 29): no Final Loosening on a strike's steal. */
    @Test
    void finalLooseningNotInCombat() {
        Scenario s = Scenario.table("Anna", "Bob", "Carl");
        int cao = s.ready("Anna", "Cao Nguyen", 1);
        s.ready("Bob", "Agatha", 4);
        s.ready("Carl", "Aluc Romas de Leon", 3);
        s.hand("Anna", "Tongue of the Serpent");
        s.hand("Carl", "Final Loosening");
        s.turn("Anna", Phase.MINION).run("Anna: Cao Nguyen bleeds Bob", "Bob: Agatha blocks",
                "Anna: strike with Tongue of the Serpent [SER]");
        assertTrue(s.asked("Carl", "action.would_gain").isEmpty(), log(s) + asked(s));
        assertEquals(2, s.c(cao).counters, "1 + 2 stolen, less 1 to Agatha's hand strike: " + log(s));
    }

    /** Final Loosening [aus] replaces a steal outside combat (Legacy of Caine's hunt): the blood is still taken. */
    @Test
    void finalLooseningReplacesASteal() {
        Scenario s = Scenario.table("Anna", "Bob", "Carl");
        int ayelech = s.ready("Anna", "Ayelech", 2);
        s.on("Anna", "Legacy of Caine", ayelech);
        int agatha = s.torpor("Bob", "Agatha", 4);
        int aluc = s.ready("Carl", "Aluc Romas de Leon", 3);
        s.hand("Carl", "Final Loosening");
        s.turn("Anna", Phase.MINION).run("Anna: Ayelech hunts Legacy of Caine", "Anna: Agatha",
                "Carl: play Final Loosening [aus] with Aluc Romas de Leon");
        assertEquals(3, s.c(agatha).counters, log(s) + asked(s));
        assertEquals(3, s.c(ayelech).counters, log(s));
        assertEquals(4, s.c(aluc).counters, log(s));
        assertTrue(log(s).contains("is replaced") && !log(s).contains("not a successful hunt"), log(s));
    }

    /** Redistribution: the acting vampire's gain of 1 is one gain, all the blood then moved to it another. */
    @Test
    void finalLooseningReplacesMovedBlood() {
        Scenario s = Scenario.table("Anna", "Bob", "Carl");
        int terry = s.ready("Anna", "Terry", 1);
        int tom = s.ready("Anna", "Tom", 3);
        int aluc = s.ready("Carl", "Aluc Romas de Leon", 3);
        s.hand("Anna", "Redistribution");
        s.hand("Carl", "Final Loosening");
        s.turn("Anna", Phase.MINION).run("Anna: Terry plays Redistribution", "Carl: no block", "Carl: pass",
                "Anna: move 1 blood from Tom to Terry", "Anna: move 1 blood from Tom to Terry", "Anna: done",
                "Carl: play Final Loosening [aus] with Aluc Romas de Leon");
        assertEquals(2, s.asked("Carl", "action.would_gain").size(), log(s) + asked(s));
        assertEquals(1, s.c(tom).counters, log(s));
        assertEquals(3, s.c(terry).counters, "1 + 1, then 1 instead of the 2 moved: " + log(s));
        assertEquals(4, s.c(aluc).counters, log(s));
    }

    /** Azrael moves 1 of the blood he would gain from a hunt to another vampire, before he gains it. */
    @Test
    void azraelMovesTheHuntsBlood() {
        Scenario s = Scenario.table("Anna", "Bob");
        int azrael = s.ready("Anna", "Azrael", 3);
        int kathy = s.ready("Anna", "Kathy Glens", 2);
        s.turn("Anna", Phase.MINION).run("Anna: Azrael hunts", "Anna: use Azrael \"move blood\"", "Anna: Kathy Glens");
        assertEquals(3, s.c(azrael).counters, log(s) + asked(s));
        assertEquals(3, s.c(kathy).counters, log(s));
    }

    /** Forger's Hammer and Blood Tempering lie on an equipment, not on the minion: "this weapon inflicts +1 damage each strike", its other strikes not. */
    @Test
    void cardsOnAWeapon() {
        for (String card : java.util.List.of("", "Forger's Hammer", "Blood Tempering")) {
            for (String weapon : java.util.List.of("Bastard Sword", ".44 Magnum")) {
                Scenario s = Scenario.table("Anna", "Bob");
                int v = s.ready("Anna", "Kathy Glens", 5);
                int bob = s.ready("Bob", "Calebos", 6);
                int w = s.on("Anna", weapon, v);
                if (!card.isEmpty()) {
                    s.on("Anna", card, w);
                }
                s.turn("Anna", Phase.MINION).run("Anna: Kathy Glens bleeds Bob", "Bob: Calebos blocks", "Anna: " + weapon + ":");
                int plus = card.isEmpty() || card.equals("Blood Tempering") && weapon.equals(".44 Magnum") ? 0 : 1; // "this melee weapon"
                assertEquals(6 - 2 - plus, s.c(bob).counters, card + " on " + weapon + "\n" + log(s));
            }
        }
        Scenario s = Scenario.table("Anna", "Bob");
        int v = s.ready("Anna", "Kathy Glens", 5);
        int w = s.on("Anna", "Bastard Sword", v);
        s.on("Anna", "Forger's Hammer", w);
        s.ready("Bob", "Calebos", 6);
        s.turn("Anna", Phase.MINION).run("Anna: Kathy Glens bleeds Bob", "Bob: Calebos blocks", "Anna: hand strike");
        assertEquals(5, s.c(s.g.player(1).zone(Zone.READY).getFirst()).counters, "not with her hands\n" + log(s));
    }

    /** Blood Tempering on a Flak Jacket: it prevents 1 more. */
    @Test
    void bloodTemperingPrevents() {
        // Calebos's 2 strength and the sword's 1
        for (boolean tempered : new boolean[]{false, true}) {
            Scenario s = Scenario.table("Anna", "Bob");
            int v = s.ready("Anna", "Kathy Glens", 5);
            int jacket = s.on("Anna", "Flak Jacket", v);
            if (tempered) {
                s.on("Anna", "Blood Tempering", jacket);
            }
            int bob = s.ready("Bob", "Calebos", 6);
            s.on("Bob", "Bastard Sword", bob);
            s.turn("Anna", Phase.MINION).run("Anna: Kathy Glens bleeds Bob", "Bob: Calebos blocks", "Bob: Bastard Sword", "Anna: use Flak Jacket");
            assertEquals(tempered ? 4 : 3, s.c(v).counters, log(s));
        }
    }

    /** Salt of Thoth and Ensconced lie on a location, in play by itself or one that a minion has (Living Manse): burned, they make the action directed at it fail. */
    @Test
    void cardsOnALocation() {
        for (String card : java.util.List.of("Salt of Thoth", "Ensconced")) {
            for (String location : java.util.List.of("Barrens, The", "Living Manse")) {
                Scenario s = Scenario.table("Anna", "Bob");
                s.ready("Anna", "Kathy Glens", 5);
                int bob = s.ready("Bob", "Calebos", 6);
                int l = location.equals("Living Manse") ? s.on("Bob", location, bob) : s.card("Bob", location, Zone.IN_PLAY);
                int c = s.on("Bob", card, l);
                s.c(c).marked = bob;
                s.hand("Anna", "Arson");
                s.turn("Anna", Phase.MINION).run("Anna: Kathy Glens plays Arson", "Anna: Bob", "Anna: " + location, "Bob: use " + card);
                assertTrue(s.g.inPlayNow(l), log(s));
                assertEquals(Zone.ASH_HEAP, s.c(c).zone, log(s));
                assertEquals(card.equals("Ensconced"), log(s).contains("combat: Kathy Glens and Calebos"), log(s));
            }
        }
    }

    /** Skin of the Adder [SER]: "hand strikes inflict +1 damage": the basic hand strike too, a weapon's strike not. */
    @Test
    void handStrikesInflictMore() {
        for (boolean sword : new boolean[]{false, true}) {
            Scenario s = Scenario.table("Anna", "Bob");
            int v = s.ready("Anna", "Shahara al-Rashwa", 5);
            int bob = s.ready("Bob", "Calebos", 6);
            s.hand("Anna", "Skin of the Adder");
            if (sword) {
                s.on("Anna", "Bastard Sword", v);
            }
            s.turn("Anna", Phase.MINION).run("Anna: Shahara al-Rashwa bleeds Bob", "Bob: Calebos blocks", "Anna: Skin of the Adder [SER]", sword ? "Anna: Bastard Sword" : "Anna: take the damage");
            assertEquals(4, s.c(bob).counters, "1 + 1, or the sword's strength + 1\n" + log(s));
        }
    }
}
