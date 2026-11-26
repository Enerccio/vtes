package com.github.enerccio.vtes.bots;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Fitting the evaluation to game outcomes ({@link EvaluationFit}). A fit is run by hand:
 * <pre>
 * mvn test -pl vtes-bots -am -Dtest=EvaluationFitTest -Dsurefire.failIfNoSpecifiedTests=false -Dfit=2000
 * </pre>
 * ({@code fit} the number of games at each of 2 and 4 seats, rule bots in every seat); it prints the weights.
 */
class EvaluationFitTest {

    @Test
    @EnabledIfSystemProperty(named = "fit", matches = "\\d+")
    void fitByHand() {
        int games = Integer.getInteger("fit");
        List<double[]> rows = new ArrayList<>();
        for (int players : List.of(2, 4)) {
            List<double[]> r = EvaluationFit.samples(BotGamesTest.REGISTRY, TournamentTest.decks(TournamentTest.DECKS),
                    RuleBot::new, players, games, 11, BotGamesTest.TURNS);
            System.out.println(players + " seats: " + r.size() + " records, " + Evaluation.of(EvaluationFit.fit(r, 1)));
            rows.addAll(r);
        }
        System.out.println("both: " + rows.size() + " records, " + Evaluation.of(EvaluationFit.fit(rows, 1)));
    }

    /** On a few games the fit gives the obvious signs: pool and victory points help, being ousted hurts. */
    @Test
    void theFitHasTheObviousSigns() {
        List<double[]> rows = EvaluationFit.samples(BotGamesTest.REGISTRY, TournamentTest.decks(TournamentTest.DECKS),
                RuleBot::new, 4, 60, 3, BotGamesTest.TURNS);
        Evaluation e = Evaluation.of(EvaluationFit.fit(rows, 1));
        System.out.println(e);
        assertEquals(Evaluation.Feature.values().length, e.weights().length);
        assertTrue(e.weight(Evaluation.Feature.POOL) > 0, e.toString());
        assertTrue(e.weight(Evaluation.Feature.VP) > 0, e.toString());
    }
}
