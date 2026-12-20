package com.github.enerccio.vtes.engine;

import com.github.enerccio.vtes.cards.Card;
import com.github.enerccio.vtes.cards.CardDatabase;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;
import java.util.Set;

import static com.github.enerccio.vtes.engine.AncientHeartsTest.problems;
import static com.github.enerccio.vtes.engine.DeckRulingsTest.log;
import static com.github.enerccio.vtes.engine.TwilightRebellionRulingsTest.offered;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Heirs to the Blood (2010), with the storyline promos of May 2010: every card runs, a scenario for each kernel piece it
 * brought.
 */
class HeirsToTheBloodTest {

    static final Set<String> SETS = Set.of("HttB", "Promo-20100510");

    static List<Card> httb() {
        CardDatabase db = CardDatabase.load(Path.of(System.getProperty("vtes.root", "..")));
        return db.all().stream().filter(c -> SETS.stream().anyMatch(c::inSet)).toList();
    }

    @Test
    void everyHeirsToTheBloodCardRuns() {
        assertEquals(List.of(), problems(httb()));
    }

    /** The Rising: no pool gained in your own turn without the Edge or a victory point; it goes to the blood bank. */
    @Test
    void theRisingSendsOwnTurnPoolToTheBank() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Ayelech", 3);
        s.card("Bob", "Rising, The", Zone.IN_PLAY);
        s.turn("Anna", Phase.MINION);
        int before = s.pool("Anna");
        s.g.gainPool(s.seat("Anna"), 2, "test");
        assertEquals(before, s.pool("Anna"), log(s));
        int bob = s.pool("Bob");
        s.g.gainPool(s.seat("Bob"), 1, "test");
        assertEquals(bob + 1, s.pool("Bob"), log(s)); // not Bob's turn
        s.edge("Anna");
        s.g.gainPool(s.seat("Anna"), 2, "test");
        assertEquals(before + 2, s.pool("Anna"), log(s));
    }

    /** Din of the Damned: equipment grants no intercept for the action, so the block with Bowl of Convergence fails. */
    @Test
    void dinOfTheDamnedTakesEquipmentIntercept() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Erebus", 4);
        int ayelech = s.ready("Bob", "Ayelech", 3);
        s.on("Bob", "Bowl of Convergence", ayelech);
        s.hand("Anna", "Din of the Damned");
        s.turn("Anna", Phase.MINION).run("Anna: Erebus hunts", "Anna: play Din of the Damned with Erebus", "Bob: Ayelech blocks");
        assertTrue(log(s).contains("Ayelech fails to block"), log(s));
    }

    /** Shadowed Eyes: the attached minion cannot use ranged strikes. */
    @Test
    void shadowedEyesKeepsRangedStrikesAway() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Ayelech", 5);
        int bob = s.ready("Bob", "Gerard", 4);
        s.on("Bob", "Flamethrower", bob);
        s.on("Anna", "Shadowed Eyes", bob);
        s.turn("Anna", Phase.MINION).run("Anna: Ayelech bleeds Bob", "Bob: Gerard blocks");
        assertFalse(offered(s, "Flamethrower"), log(s));
    }

    /** Lord of Serenity [for]: a vampire across the table may block the rescue. */
    @Test
    void lordOfSerenityBlockedFromAnySeat() {
        Scenario s = Scenario.table("Anna", "Bob", "Cid", "Dan");
        s.ready("Anna", "Brock Sterling", 4);
        s.torpor("Anna", "Ariel", 0);
        s.ready("Cid", "Ayelech", 3);
        s.hand("Anna", "Lord of Serenity");
        s.turn("Anna", Phase.MINION).run("Anna: Brock Sterling plays Lord of Serenity [for]", "Anna: Ariel", "Anna: Ariel");
        assertTrue(offered(s, "Ayelech blocks"), log(s));
    }

    /** Warding the Beast [VAL]: in the blood hunt, vampires but Baali and Tremere cannot vote for it. */
    @Test
    void wardingTheBeastKeepsVotesFromTheBloodHunt() {
        Scenario s = Scenario.table("Anna", "Bob");
        s.ready("Anna", "Dela Eden", 4);
        s.torpor("Bob", "Lailah", 2);
        s.ready("Bob", "Timothy Crowley", 3);
        s.ready("Bob", "Ayelech", 3);
        s.hand("Anna", "Warding the Beast");
        s.turn("Anna", Phase.MINION).run("Anna: Dela Eden plays Warding the Beast [VAL]", "Anna: Lailah");
        assertFalse(offered(s, "Timothy Crowley: 2 votes for"), log(s));
        assertTrue(offered(s, "Timothy Crowley: 2 votes against"), log(s));
        assertTrue(offered(s, "Ayelech: 2 votes for"), log(s));
    }
}
