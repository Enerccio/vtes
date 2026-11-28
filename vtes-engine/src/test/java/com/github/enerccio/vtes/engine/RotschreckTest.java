package com.github.enerccio.vtes.engine;

import org.junit.jupiter.api.Test;

import static com.github.enerccio.vtes.engine.DeckRulingsTest.asked;
import static com.github.enerccio.vtes.engine.DeckRulingsTest.log;
import static com.github.enerccio.vtes.engine.DeckRulingsTest.offered;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Rötschreck (in "Unnamed with snakes", where the unnamed's aggravated strike sets it up): an out-of-turn master card
 * played after a strike is declared, before strikes resolve, on the vampire an opposing aggravated strike is aimed at.
 * Combat ends at once, the vampire is locked and sent to torpor, does not unlock as normal, and the card burns in its
 * next unlock phase. Its scenario against Majesty is {@code NastyInteractionsTest.rotschreckThroughMajesty}.
 */
class RotschreckTest {

    private static Scenario table() {
        Scenario s = Scenario.table("Anna", "Bob", "Carl");
        int trevon = s.ready("Anna", "Trevon Parker", 4);
        s.on("Anna", "Flamethrower", trevon);
        s.pool("Bob", 20);
        return s;
    }

    /**
     * Played after the acting minion's aggravated strike is declared, before the opponent chooses its strike
     * (LSJ 19990217): combat ends with no strike resolved, and the blocker is locked and sent to torpor.
     */
    @Test
    void beforeTheOpponentStrikes() {
        Scenario s = table();
        int tamoszius = s.ready("Bob", "Tamoszius", 4);
        int rot = s.card("Carl", "Rötschreck", Zone.HAND);
        s.turn("Anna", Phase.MINION).run("Anna: Trevon Parker bleeds Bob", "Bob: Tamoszius blocks",
                "Anna: Flamethrower: 2R aggravated damage", "Carl: play Rötschreck", "Carl: Tamoszius");
        assertEquals(Zone.TORPOR, s.c(tamoszius).zone(), log(s));
        assertTrue(s.c(tamoszius).locked(), log(s));
        assertEquals(4, s.c(tamoszius).counters(), "no damage: the strikes never resolve: " + log(s));
        assertEquals(tamoszius, s.c(rot).host(), log(s));
        assertFalse(s.asked.stream().anyMatch(q -> q.seat() == s.seat("Bob") && q.kind().equals("combat.strike")),
                "Bob never chose a strike:\n" + asked(s));
    }

    /** It does not unlock as normal, and Rötschreck burns in its next unlock phase (ANK 20191025: then it is gone). */
    @Test
    void doesNotUnlockThenBurns() {
        Scenario s = table();
        int tamoszius = s.ready("Bob", "Tamoszius", 4);
        int rot = s.card("Carl", "Rötschreck", Zone.HAND);
        s.turn("Anna", Phase.MINION).run("Anna: Trevon Parker bleeds Bob", "Bob: Tamoszius blocks",
                "Anna: Flamethrower: 2R aggravated damage", "Carl: play Rötschreck", "Carl: Tamoszius");
        s.turn("Bob", Phase.UNLOCK).run();
        assertTrue(s.c(tamoszius).locked(), log(s));
        assertEquals(Zone.ASH_HEAP, s.c(rot).zone(), log(s));
    }

    /** An out-of-turn master card can't be played on your own turn (Rulebook p. 9), nor without an aggravated strike. */
    @Test
    void notOnYourOwnTurnNorWithoutAnAggravatedStrike() {
        Scenario s = table();
        s.ready("Bob", "Tamoszius", 4);
        s.hand("Anna", "Rötschreck");
        s.turn("Anna", Phase.MINION).run("Anna: Trevon Parker bleeds Bob", "Bob: Tamoszius blocks",
                "Anna: Flamethrower: 2R aggravated damage");
        assertFalse(offered(s, "Anna", "play Rötschreck"), asked(s));

        Scenario t = table();
        t.ready("Bob", "Tamoszius", 4);
        t.hand("Carl", "Rötschreck");
        t.turn("Anna", Phase.MINION).run("Anna: Trevon Parker bleeds Bob", "Bob: Tamoszius blocks");
        assertFalse(offered(t, "Carl", "play Rötschreck"), "hand strikes only: " + asked(t));
    }
}
