package com.github.enerccio.vtes.bots;

import com.github.enerccio.vtes.engine.Agent;
import com.github.enerccio.vtes.engine.CardRegistry;
import com.github.enerccio.vtes.engine.Deck;
import com.github.enerccio.vtes.engine.Game;
import com.github.enerccio.vtes.engine.PlayerState;
import com.github.enerccio.vtes.engine.Question;
import com.github.enerccio.vtes.engine.Vp;

import java.util.ArrayList;
import java.util.List;
import java.util.function.LongFunction;
import java.util.stream.IntStream;

/**
 * Fits the evaluation's weights to game outcomes (docs/design.md, Bots: value targets labelled with the final outcome).
 * It plays games between bots, records at the start of every turn each Methuselah's features minus the mean of the
 * others' (the shape {@link Evaluation#of} scores), labels each record with how that Methuselah's game ended (1 a win,
 * 1/k a tie of k, 0 otherwise; Rulebook p. 37), and fits a logistic regression: the weights whose score best predicts
 * winning. The score's scale doesn't matter to a search (it keeps the option with the best mean), so the log-odds
 * weights are used as they are.
 */
public final class EvaluationFit {

    private EvaluationFit() {
    }

    /** Plays {@code games} games of {@code players} seats by {@code bot}, the decks rotated as in a tournament. */
    public static List<double[]> samples(CardRegistry registry, List<Deck> decks, LongFunction<Agent> bot, int players,
                                         int games, long seed, int turnLimit) {
        return IntStream.range(0, games).parallel()
                .mapToObj(i -> game(registry, decks, bot, players, i, seed, turnLimit))
                .flatMap(List::stream)
                .toList();
    }

    /** A game's records, each the features followed by the label. */
    private static List<double[]> game(CardRegistry registry, List<Deck> decks, LongFunction<Agent> bot, int players,
                                       int i, long seed, int turnLimit) {
        int n = decks.size();
        int step = n < 2 ? 0 : 1 + (i / n) % (n - 1);
        List<Deck> table = new ArrayList<>();
        for (int s = 0; s < players; s++) {
            table.add(decks.get((i + s * step) % n));
        }
        long gameSeed = seed * 1_000_003L + i;
        Game g = Game.start(registry, table, gameSeed);
        g.turnLimit(turnLimit);
        Agent[] bots = new Agent[players];
        for (int s = 0; s < players; s++) {
            bots[s] = bot.apply(gameSeed * 31 + s);
        }
        List<double[][]> turns = new ArrayList<>();
        int lastTurn = -1;
        try {
            for (int k = 0; k < 200_000; k++) {
                Question q = g.next();
                if (q == null) {
                    break;
                }
                if (g.turnNumber() != lastTurn) {
                    lastTurn = g.turnNumber();
                    turns.add(differences(g));
                }
                g.answer(bots[q.seat()].choose(g.view(q.seat()), q));
            }
        } catch (RuntimeException e) {
            return List.of(); // a game the engine fails in teaches nothing
        }
        double[] share = shares(g);
        List<double[]> out = new ArrayList<>();
        for (double[][] t : turns) {
            for (int s = 0; s < players; s++) {
                if (t[s] == null) {
                    continue;
                }
                double[] row = java.util.Arrays.copyOf(t[s], t[s].length + 1);
                row[t[s].length] = share[s];
                out.add(row);
            }
        }
        return out;
    }

    /** Each Methuselah still in the game: its features minus the mean of the others'; null for an ousted one. */
    static double[][] differences(Game g) {
        List<PlayerState> ps = g.players();
        int n = ps.size();
        double[][] f = new double[n][];
        for (PlayerState p : ps) {
            f[p.seat()] = Evaluation.features(g, p);
        }
        double[][] d = new double[n][];
        for (PlayerState p : ps) {
            if (p.ousted()) {
                continue;
            }
            double[] x = f[p.seat()].clone();
            for (PlayerState o : ps) {
                if (o.seat() != p.seat()) {
                    for (int j = 0; j < x.length; j++) {
                        x[j] -= f[o.seat()][j] / (n - 1);
                    }
                }
            }
            d[p.seat()] = x;
        }
        return d;
    }

    /** Each seat's share of the win: 1, 1/k for a tie of k, else 0 (Rulebook p. 37). */
    static double[] shares(Game g) {
        int n = g.players().size();
        double[] vp = new double[n];
        for (PlayerState p : g.players()) {
            Vp v = p.vp();
            vp[p.seat()] = (double) v.num() / v.den();
        }
        double best = java.util.Arrays.stream(vp).max().orElse(0);
        long top = java.util.Arrays.stream(vp).filter(v -> v == best).count();
        double[] out = new double[n];
        for (int s = 0; s < n; s++) {
            out[s] = vp[s] == best ? 1.0 / top : 0;
        }
        return out;
    }

    /**
     * A logistic regression on the records (features, then the label in [0, 1]) by Newton's method, with no intercept
     * (the features are differences, so an equal position is even) and a small ridge {@code l2} for features that never
     * vary. The features are standardized for the fit and the weights scaled back.
     */
    public static double[] fit(List<double[]> rows, double l2) {
        int d = rows.getFirst().length - 1;
        double[] scale = new double[d];
        for (double[] r : rows) {
            for (int j = 0; j < d; j++) {
                scale[j] += r[j] * r[j];
            }
        }
        for (int j = 0; j < d; j++) {
            scale[j] = Math.sqrt(scale[j] / rows.size());
            if (scale[j] == 0) {
                scale[j] = 1;
            }
        }
        double[] w = new double[d];
        for (int it = 0; it < 30; it++) {
            double[] grad = new double[d];
            double[][] hess = new double[d][d];
            for (double[] r : rows) {
                double z = 0;
                for (int j = 0; j < d; j++) {
                    z += w[j] * r[j] / scale[j];
                }
                double p = 1 / (1 + Math.exp(-z));
                double y = r[d];
                double h = p * (1 - p);
                for (int j = 0; j < d; j++) {
                    double xj = r[j] / scale[j];
                    grad[j] += (p - y) * xj;
                    for (int k = j; k < d; k++) {
                        hess[j][k] += h * xj * r[k] / scale[k];
                    }
                }
            }
            for (int j = 0; j < d; j++) {
                grad[j] += l2 * w[j];
                hess[j][j] += l2;
                for (int k = 0; k < j; k++) {
                    hess[j][k] = hess[k][j];
                }
            }
            double[] step = solve(hess, grad);
            double change = 0;
            for (int j = 0; j < d; j++) {
                w[j] -= step[j];
                change = Math.max(change, Math.abs(step[j]));
            }
            if (change < 1e-6) {
                break;
            }
        }
        double[] out = new double[d];
        for (int j = 0; j < d; j++) {
            out[j] = w[j] / scale[j];
        }
        return out;
    }

    /** Gaussian elimination with partial pivoting. */
    private static double[] solve(double[][] a, double[] b) {
        int n = b.length;
        double[][] m = new double[n][];
        for (int i = 0; i < n; i++) {
            m[i] = java.util.Arrays.copyOf(a[i], n + 1);
            m[i][n] = b[i];
        }
        for (int c = 0; c < n; c++) {
            int p = c;
            for (int r = c + 1; r < n; r++) {
                if (Math.abs(m[r][c]) > Math.abs(m[p][c])) {
                    p = r;
                }
            }
            double[] t = m[c];
            m[c] = m[p];
            m[p] = t;
            for (int r = c + 1; r < n; r++) {
                double f = m[r][c] / m[c][c];
                for (int k = c; k <= n; k++) {
                    m[r][k] -= f * m[c][k];
                }
            }
        }
        double[] x = new double[n];
        for (int r = n - 1; r >= 0; r--) {
            double s = m[r][n];
            for (int k = r + 1; k < n; k++) {
                s -= m[r][k] * x[k];
            }
            x[r] = s / m[r][r];
        }
        return x;
    }
}
