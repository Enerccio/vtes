package com.github.enerccio.vtes.bots;

import com.github.enerccio.vtes.dsl.ir.Ir;
import com.github.enerccio.vtes.engine.CardInstance;
import com.github.enerccio.vtes.engine.Game;
import com.github.enerccio.vtes.engine.PlayerState;
import com.github.enerccio.vtes.engine.Zone;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/**
 * How good a position is for one seat (docs/design.md, Bots: the evaluation function of layer 1): a weighted sum of
 * features of each Methuselah ({@link Feature}), the seat's own value minus the others' (their mean, or the prey
 * weighted more), so taking pool from a rival counts twice. The weights are a vector, so a tuner can move them
 * (CMA-ES over the tournament harness); {@link #FIRST} is the first hand-set evaluation, {@link #DEFAULT} the one bots
 * use.
 *
 * @param weights one per {@link Feature}, in its order
 */
public record Evaluation(double[] weights) {

    /** What a Methuselah's value is made of. */
    public enum Feature {
        /** Victory points (Rulebook p. 37). */
        VP,
        /** Pool. */
        POOL,
        /** Ready minions. */
        READY_MINION,
        /** Blood (or life) on ready minions. */
        BLOOD_READY,
        /** Minions in torpor. */
        TORPOR_MINION,
        /** Blood on minions in torpor. */
        BLOOD_TORPOR,
        /** Blood on vampires in the uncontrolled region. */
        UNCONTROLLED_BLOOD,
        /** Ousted: the player's value is this plus the victory points only. */
        OUSTED,
        /** Holding the Edge. */
        EDGE,
        /** Ready unlocked minions: those that can still act or block this turn. */
        UNLOCKED,
        /** Cards on its minions (equipment, master cards) and its cards in play (locations, events). */
        CARDS_IN_PLAY,
        /** Cards in hand (short of the hand size while a replacement is delayed). */
        HAND,
        /** Uncontrolled vampires with enough blood to come into play (blood at least capacity). */
        UNCONTROLLED_READY,
        /**
         * The predator's threat: the bleed of its ready unlocked minions over this Methuselah's pool, capped at 1 (1:
         * one turn of bleeds could oust it).
         */
        THREAT,
        /** How close the prey is to being ousted: (10 - its pool) / 10, 0 when it has 10 or more. */
        PREY_LOW,
        /**
         * A game win, read only at the end of the game (all ousted but one, or the time limit): at least 2 victory
         * points and more than anyone else (VEKN Tournament Rules 3.7.1).
         */
        GAME_WIN
    }

    /** The first hand-set evaluation: the features it had, the new ones at 0. */
    public static final Evaluation FIRST = of(25, 1, 3, 0.5, 1, 0.25, 0.4, -60, 0, 0, 0, 0, 0, 0, 0, 0);
    /**
     * Fitted to game outcomes ({@link EvaluationFit}: 1500 rule bot games at each of 2 and 4 seats, 271,524 records,
     * 2026-11-26), except the ousted weight: no record has an ousted Methuselah at 2 seats (the game ends) and at 4 the
     * fit confounds it with the victory point the predator took, so it is set to 60 pool as in {@link #FIRST}. The fit
     * puts a victory point at 24 pool, as the first evaluation did by hand.
     */
    public static final Evaluation FITTED = of(1.36, 0.0563, 0.225, 0.0390, -0.0689, 0.0374, 0.0164, -60 * 0.0563,
            0.156, 0.0892, 0.0738, 0.0315, -0.197, -0.304, 1.68, 0);
    /** The one the search bots use. */
    public static final Evaluation DEFAULT = FIRST;

    public Evaluation {
        if (weights.length != Feature.values().length) {
            throw new IllegalArgumentException("one weight per feature: " + Arrays.toString(Feature.values()));
        }
        weights = weights.clone();
    }

    public static Evaluation of(double... weights) {
        return new Evaluation(weights);
    }

    public double weight(Feature f) {
        return weights[f.ordinal()];
    }

    /** A copy with one weight changed. */
    public Evaluation with(Feature f, double w) {
        double[] out = weights.clone();
        out[f.ordinal()] = w;
        return new Evaluation(out);
    }

    @Override
    public double[] weights() {
        return weights.clone();
    }

    /** The position for {@code seat}: its value minus the mean value of the others. */
    public static double score(Game g, int seat) {
        return DEFAULT.of(g, seat, 0);
    }

    /** As {@link #of(Game, int, double)} with the default weights. */
    public static double score(Game g, int seat, double prey) {
        return DEFAULT.of(g, seat, prey);
    }

    /**
     * The position for {@code seat}: its value minus the others', the prey weighted {@code prey} (0 for none) and the
     * rest sharing what is left. The prey is the seat's prey at the start of the game ({@code seat + 1}), so an ousted
     * prey still counts as one and the weights stay the same through a rollout. With two seats the prey is the only
     * other, whatever the weight.
     */
    public double of(Game g, int seat, double prey) {
        return of(g, seat, prey, false);
    }

    /**
     * As {@link #of(Game, int, double)}; {@code timeUp} when the game has reached its time limit, scored as a
     * tournament round there (VEKN Tournament Rules 3.7.2): each Methuselah still in the game gets 1/2 victory point.
     * A game over or timed up also has its {@link Feature#GAME_WIN}.
     */
    public double of(Game g, int seat, double prey, boolean timeUp) {
        double[][] f = table(g, timeUp);
        List<PlayerState> players = g.players();
        int n = players.size();
        if (n < 2) {
            return value(f[players.getFirst().seat()]);
        }
        int preySeat = (seat + 1) % n;
        double p = n == 2 ? 1 : prey <= 0 ? 1.0 / (n - 1) : prey;
        double rest = n == 2 ? 0 : (1 - p) / (n - 2);
        double mine = 0;
        double others = 0;
        for (PlayerState ps : players) {
            double v = value(f[ps.seat()]);
            if (ps.seat() == seat) {
                mine = v;
            } else {
                others += (ps.seat() == preySeat ? p : rest) * v;
            }
        }
        return mine - others;
    }

    /**
     * Every Methuselah's features, by seat; at the end of the game ({@code timeUp}, or over) with the time limit's
     * 1/2 victory point to those still in ({@code timeUp} only) and the game win.
     */
    static double[][] table(Game g, boolean timeUp) {
        List<PlayerState> players = g.players();
        double[][] f = new double[players.size()][];
        for (PlayerState p : players) {
            f[p.seat()] = features(g, p);
        }
        if (timeUp || g.over()) {
            int vp = Feature.VP.ordinal();
            for (PlayerState p : players) {
                if (timeUp && !p.ousted()) {
                    f[p.seat()][vp] += 0.5;
                }
            }
            double best = -1;
            int top = 0;
            for (double[] x : f) {
                if (x[vp] > best) {
                    best = x[vp];
                    top = 1;
                } else if (x[vp] == best) {
                    top++;
                }
            }
            if (top == 1 && best >= 2) {
                for (double[] x : f) {
                    if (x[vp] == best) {
                        x[Feature.GAME_WIN.ordinal()] = 1;
                    }
                }
            }
        }
        return f;
    }

    /** One Methuselah's value from its features. */
    double value(double[] f) {
        double v = 0;
        for (int i = 0; i < f.length; i++) {
            v += weights[i] * f[i];
        }
        return v;
    }

    /** A Methuselah's features, in {@link Feature} order; an ousted one has only its victory points and the flag. */
    static double[] features(Game g, PlayerState p) {
        double[] f = new double[Feature.values().length];
        f[Feature.VP.ordinal()] = (double) p.vp().num() / p.vp().den();
        if (p.ousted()) {
            f[Feature.OUSTED.ordinal()] = 1;
            return f;
        }
        f[Feature.POOL.ordinal()] = p.pool();
        for (int m : p.cards(Zone.READY)) {
            CardInstance c = g.card(m);
            f[Feature.READY_MINION.ordinal()]++;
            f[Feature.BLOOD_READY.ordinal()] += c.counters();
            if (!c.locked()) {
                f[Feature.UNLOCKED.ordinal()]++;
            }
            f[Feature.CARDS_IN_PLAY.ordinal()] += c.attached().size();
        }
        for (int m : p.cards(Zone.TORPOR)) {
            f[Feature.TORPOR_MINION.ordinal()]++;
            f[Feature.BLOOD_TORPOR.ordinal()] += g.card(m).counters();
        }
        for (int m : p.cards(Zone.UNCONTROLLED)) {
            CardInstance c = g.card(m);
            f[Feature.UNCONTROLLED_BLOOD.ordinal()] += c.counters();
            Integer cap = g.registry().get(c.cardId()).traits().capacity();
            if (cap != null && c.counters() >= cap) {
                f[Feature.UNCONTROLLED_READY.ordinal()]++;
            }
        }
        f[Feature.CARDS_IN_PLAY.ordinal()] += p.cards(Zone.IN_PLAY).size();
        f[Feature.HAND.ordinal()] = p.cards(Zone.HAND).size();
        f[Feature.EDGE.ordinal()] = g.edge() == p.seat() ? 1 : 0;
        int predator = g.predator(p.seat());
        if (predator >= 0 && predator != p.seat()) {
            double bleed = 0;
            for (int m : g.player(predator).cards(Zone.READY)) {
                CardInstance c = g.card(m);
                if (!c.locked()) {
                    Ir.CardProgram prog = g.registry().get(c.cardId());
                    Integer b = prog.traits().bleed();
                    bleed += b == null ? 1 : b;
                }
            }
            f[Feature.THREAT.ordinal()] = Math.min(1, bleed / Math.max(1, p.pool()));
        }
        int prey = g.prey(p.seat());
        if (prey >= 0 && prey != p.seat()) {
            f[Feature.PREY_LOW.ordinal()] = Math.max(0, 10 - g.player(prey).pool()) / 10.0;
        }
        return f;
    }

    @Override
    public String toString() {
        StringBuilder b = new StringBuilder("Evaluation[");
        for (Feature f : Feature.values()) {
            b.append(f.name().toLowerCase(Locale.ROOT)).append('=')
                    .append(String.format(Locale.ROOT, "%.3g", weights[f.ordinal()]))
                    .append(f.ordinal() + 1 < weights.length ? ", " : "]");
        }
        return b.toString();
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof Evaluation e && Arrays.equals(weights, e.weights);
    }

    @Override
    public int hashCode() {
        return Arrays.hashCode(weights);
    }
}
