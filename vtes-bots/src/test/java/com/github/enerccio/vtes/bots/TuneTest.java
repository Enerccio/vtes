package com.github.enerccio.vtes.bots;

import com.github.enerccio.vtes.engine.Deck;
import org.apache.commons.math3.optim.InitialGuess;
import org.apache.commons.math3.optim.MaxEval;
import org.apache.commons.math3.optim.PointValuePair;
import org.apache.commons.math3.optim.SimpleBounds;
import org.apache.commons.math3.optim.nonlinear.scalar.GoalType;
import org.apache.commons.math3.optim.nonlinear.scalar.ObjectiveFunction;
import org.apache.commons.math3.optim.nonlinear.scalar.noderiv.CMAESOptimizer;
import org.apache.commons.math3.random.MersenneTwister;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

import java.util.Arrays;
import java.util.List;

/**
 * Tunes a bot's numbers by CMA-ES over the tournament harness (docs/design.md, Bots): the rule bot's
 * ({@link RuleBot.Params}, {@code -Dtune=rules}) or a search bot's evaluation weights. Run by hand:
 * <pre>
 * mvn test -pl vtes-bots -am -Dtest=TuneTest -Dsurefire.failIfNoSpecifiedTests=false \
 *     -Dtune=turn -Dtune.games=150 -Dtune.players=5 -Dtune.evals=150
 * </pre>
 * {@code tune} is the bot whose evaluation is tuned: {@code look} (the lookahead, 2 samples) or {@code turn} (the turn
 * search, 1 sample), at {@code tune.players} seats (5 by default: the table that matters most). Each candidate weight vector plays {@code tune.games} games against the same bot with
 * {@link Evaluation#DEFAULT}, always on the same seeds (so the score of a vector is a fixed number, and vectors are
 * compared on equal luck); its fitness is the tournament score. The search runs in a space where 0 is the start
 * ({@code tune.from}: {@code fitted} or {@code first}) and 1 moves a weight by its own size, so every weight moves at
 * the same relative scale. It prints each improvement and the best vector, which must then be checked on other seeds.
 */
class TuneTest {

    @Test
    @EnabledIfSystemProperty(named = "tune", matches = "look|turn")
    void tune() {
        String bot = System.getProperty("tune");
        int games = Integer.getInteger("tune.games", 200);
        int players = Integer.getInteger("tune.players", 5);
        int evals = Integer.getInteger("tune.evals", 150);
        Evaluation start = "first".equals(System.getProperty("tune.from")) ? Evaluation.FIRST : Evaluation.FITTED;
        List<Deck> decks = TournamentTest.decks(TournamentTest.DECKS);
        double[] base = start.weights();
        double[] scale = new double[base.length];
        for (int i = 0; i < base.length; i++) {
            scale[i] = Math.max(Math.abs(base[i]), 0.05);
        }
        Tournament.Entry baseline = entry(bot, Evaluation.DEFAULT);
        double[] best = {Double.NEGATIVE_INFINITY};
        ObjectiveFunction f = new ObjectiveFunction(x -> {
            Evaluation e = Evaluation.of(weights(base, scale, x));
            Tournament.Result r = Tournament.run(BotGamesTest.REGISTRY, decks, entry(bot, e), baseline, players, games,
                    101, turns(players), scoring());
            double score = r.winRate();
            synchronized (best) {
                if (score > best[0]) {
                    best[0] = score;
                    System.out.printf(java.util.Locale.ROOT, "%.1f%% %s%n", 100 * score, e);
                }
            }
            return score;
        });
        PointValuePair p = cmaes(base.length, evals, f);
        System.out.printf(java.util.Locale.ROOT, "best %.1f%% %s%n", 100 * p.getValue(), Evaluation.of(weights(base, scale, p.getPoint())));
    }

    /**
     * The rule bot's numbers ({@link RuleBot.Params}), from {@link RuleBot.Params#DEFAULT}: each candidate plays
     * {@code tune.games} games against the default, on the same seeds. A number moves by its own size (at least 2) for
     * 1 in the search space; whole numbers are rounded, and none goes below 0 (the minion cap below 1).
     */
    @Test
    @EnabledIfSystemProperty(named = "tune", matches = "rules")
    void tuneRules() {
        int games = Integer.getInteger("tune.games", 500);
        int players = Integer.getInteger("tune.players", 5);
        int evals = Integer.getInteger("tune.evals", 150);
        List<Deck> decks = TournamentTest.decks(TournamentTest.DECKS);
        var comps = RuleBot.Params.class.getRecordComponents();
        double[] base = new double[comps.length];
        double[] scale = new double[comps.length];
        try {
            for (int i = 0; i < comps.length; i++) {
                base[i] = ((Number) comps[i].getAccessor().invoke(RuleBot.Params.DEFAULT)).doubleValue();
                scale[i] = Math.max(Math.abs(base[i]), 2);
            }
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
        Tournament.Entry baseline = new Tournament.Entry("RuleBot", RuleBot::new);
        double[] best = {Double.NEGATIVE_INFINITY};
        ObjectiveFunction f = new ObjectiveFunction(x -> {
            RuleBot.Params params = params(base, scale, x);
            Tournament.Result r = Tournament.run(BotGamesTest.REGISTRY, decks,
                    new Tournament.Entry("tuned", s -> new RuleBot(s, params)), baseline, players, games, 101,
                    turns(players), scoring());
            double score = r.winRate();
            if (score > best[0]) {
                best[0] = score;
                System.out.printf(java.util.Locale.ROOT, "%.1f%% %s%n", 100 * score, params);
            }
            return score;
        });
        PointValuePair p = cmaes(base.length, evals, f);
        System.out.printf(java.util.Locale.ROOT, "best %.1f%% %s%n", 100 * p.getValue(), params(base, scale, p.getPoint()));
    }

    static RuleBot.Params params(double[] base, double[] scale, double[] x) {
        var comps = RuleBot.Params.class.getRecordComponents();
        RuleBot.Params p = RuleBot.Params.DEFAULT;
        for (int i = 0; i < comps.length; i++) {
            double v = base[i] + scale[i] * x[i];
            if (comps[i].getType() == int.class) {
                v = Math.max(comps[i].getName().equals("maxMinions") ? 1 : 0, Math.round(v));
            }
            p = TournamentTest.with(p, comps[i].getName(), v);
        }
        return p;
    }

    /** The default time limit in rounds: a two-hour tournament round reaches about 12 at the user's table. */
    static final int ROUNDS = 12;

    /**
     * {@code tune.rounds} rounds (12 by default), a tournament round's time limit; with 0, 30 rounds ({@code tune.turns};
     * at 5 seats 150 turns: 80 had left most search games unfinished).
     */
    static int turns(int players) {
        int rounds = Integer.getInteger("tune.rounds", ROUNDS);
        return rounds > 0 ? rounds * players : Integer.getInteger("tune.turns", 30 * players);
    }

    /** Tournament scoring under a time limit, the rulebook's with {@code tune.rounds=0}. */
    static Tournament.Scoring scoring() {
        return Integer.getInteger("tune.rounds", ROUNDS) > 0 ? Tournament.Scoring.TOURNAMENT
                : Tournament.Scoring.RULEBOOK;
    }

    private static PointValuePair cmaes(int n, int evals, ObjectiveFunction f) {
        double[] sigma = new double[n];
        Arrays.fill(sigma, 0.5);
        double[] lower = new double[n];
        double[] upper = new double[n];
        Arrays.fill(lower, -4);
        Arrays.fill(upper, 4);
        CMAESOptimizer cmaes = new CMAESOptimizer(evals, 0, true, 0, 0, new MersenneTwister(7), false, null);
        return cmaes.optimize(new MaxEval(evals), f, GoalType.MAXIMIZE, new InitialGuess(new double[n]),
                new SimpleBounds(lower, upper), new CMAESOptimizer.Sigma(sigma),
                new CMAESOptimizer.PopulationSize(4 + (int) (3 * Math.log(n))));
    }

    static double[] weights(double[] base, double[] scale, double[] x) {
        double[] w = new double[base.length];
        for (int i = 0; i < w.length; i++) {
            w[i] = base[i] + scale[i] * x[i];
        }
        return w;
    }

    static Tournament.Entry entry(String bot, Evaluation e) {
        SearchBot.Config c = bot.equals("look") ? SearchBot.Config.lookahead(2, SearchBot.ACTION).with(e)
                : SearchBot.Config.turnOnly(1).with(e);
        return new Tournament.Entry(bot + " " + e, s -> new SearchBot(s, c));
    }
}
