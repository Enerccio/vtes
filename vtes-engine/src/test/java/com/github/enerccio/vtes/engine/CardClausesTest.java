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
}
