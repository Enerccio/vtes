package com.github.enerccio.vtes.bots;

import com.github.enerccio.vtes.engine.CardInstance;
import com.github.enerccio.vtes.engine.Game;
import com.github.enerccio.vtes.engine.PlayerState;
import com.github.enerccio.vtes.engine.Zone;

import java.util.List;

/**
 * How good a position is for one seat (docs/design.md, Bots: the evaluation function of layer 1). Hand-set weights for
 * now, to be tuned by self-play later: victory points first, then pool, then the minions that bring and protect it.
 * The score is the seat's own value minus the mean of the others', so taking pool from a rival counts twice.
 */
public final class Evaluation {

    static final double VP = 25;
    static final double POOL = 1;
    static final double READY_MINION = 3;
    static final double BLOOD_READY = 0.5;
    static final double TORPOR_MINION = 1;
    static final double UNCONTROLLED_BLOOD = 0.4;
    static final double OUSTED = -60;

    private Evaluation() {
    }

    /** The position for {@code seat}: its value minus the mean value of the others. */
    public static double score(Game g, int seat) {
        return score(g, seat, 0);
    }

    /**
     * The position for {@code seat}: its value minus the others', the prey weighted {@code prey} (0 for none) and the
     * rest sharing what is left. The prey matters most: its pool is the next victory point (Rulebook p. 37). The
     * prey is the seat's prey at the start of the game ({@code seat + 1}), so an ousted prey still counts as one, and
     * the weights stay the same through a rollout. With two seats the prey is the only other, whatever the weight.
     */
    public static double score(Game g, int seat, double prey) {
        List<PlayerState> players = g.players();
        int n = players.size();
        if (n < 2) {
            return value(g, players.getFirst());
        }
        int preySeat = (seat + 1) % n;
        double p = n == 2 ? 1 : prey <= 0 ? 1.0 / (n - 1) : prey;
        double rest = n == 2 ? 0 : (1 - p) / (n - 2);
        double mine = 0;
        double others = 0;
        for (PlayerState ps : players) {
            double v = value(g, ps);
            if (ps.seat() == seat) {
                mine = v;
            } else {
                others += (ps.seat() == preySeat ? p : rest) * v;
            }
        }
        return mine - others;
    }

    /** One Methuselah's value, on its own. */
    static double value(Game g, PlayerState p) {
        double vp = (double) p.vp().num() / p.vp().den();
        if (p.ousted()) {
            return OUSTED + VP * vp;
        }
        double v = VP * vp + POOL * p.pool();
        for (int m : p.cards(Zone.READY)) {
            CardInstance c = g.card(m);
            v += READY_MINION + BLOOD_READY * c.counters();
        }
        for (int m : p.cards(Zone.TORPOR)) {
            v += TORPOR_MINION + 0.25 * g.card(m).counters();
        }
        for (int m : p.cards(Zone.UNCONTROLLED)) {
            v += UNCONTROLLED_BLOOD * g.card(m).counters();
        }
        return v;
    }
}
