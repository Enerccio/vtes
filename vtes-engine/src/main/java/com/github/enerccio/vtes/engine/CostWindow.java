package com.github.enerccio.vtes.engine;

import java.util.ArrayList;
import java.util.List;

/**
 * The cost of a card is being paid: the "paying_cost" window, where its player may use effects that reduce it (The
 * Shard: "reduce the cost of a card you play by 2 pool or blood"; minion cards too, ANK 20221102). When the card costs
 * both pool and blood, its player chooses which the reduction takes. What is settled is left in
 * {@link Game#reducedPool} and {@link Game#reducedBlood} for the task that pays.
 */
final class CostWindow extends Task {

    private final int seat;
    private final int card;
    private final int blood;
    private final int pool;
    /** The minion paying the blood, -1 for none: with the pool, what decides whether the cost can be paid unreduced. */
    private final int minion;
    private boolean started;
    private boolean done;
    private boolean settled;

    CostWindow(int seat, int card, int blood, int pool, int minion) {
        this.seat = seat;
        this.card = card;
        this.blood = blood;
        this.pool = pool;
        this.minion = minion;
    }

    /** Whether the cost can be paid with this much taken off one of its kinds (a card played only thanks to it). */
    private boolean payable(Game g, int r, boolean onPool) {
        int haveBlood = minion >= 0 ? g.card(minion).counters : Integer.MAX_VALUE;
        int b = onPool ? blood : Math.max(0, blood - r);
        int p = onPool ? Math.max(0, pool - r) : pool;
        return b <= haveBlood && p <= g.player(seat).pool();
    }

    private boolean payable(Game g, int r) {
        return payable(g, r, true) || payable(g, r, false);
    }

    @Override
    protected Step step(Game g) {
        if (settled) {
            return DONE;
        }
        if (!started) {
            started = true;
            g.paying = card;
            g.payingMinion = minion;
            g.costReduction = 0;
        }
        int r = g.costReduction;
        // a cost that can't be paid even reduced: no reduction is used for it (Nergal, LSJ 20091021-2)
        boolean hopeless = !payable(g, r) && !g.canPay(seat, card, minion, Math.max(0, blood - r), Math.max(0, pool - Math.max(0, r - blood)));
        if (!done && !hopeless && r < blood + pool) {
            List<Question.Option> options = new ArrayList<>(Abilities.options(g, Abilities.legal(g, seat, Abilities.Window.PAYING)));
            if (!options.isEmpty()) {
                if (payable(g, r)) {
                    // a card affordable only with the reduction must use it (LSJ 20090705): no paying without it
                    options.add(Question.Option.pass("pay"));
                }
                return ask(new Question(seat, "play.cost", g.name(card) + ": pay its cost", options, false));
            }
        }
        if (r > 0 && pool > 0 && blood > 0) {
            boolean onPool = payable(g, r, true);
            boolean onBlood = payable(g, r, false);
            if (onPool != onBlood) {
                settle(g, onPool); // only one way pays it
                return DONE;
            }
            List<Question.Option> options = List.of(Question.Option.of("pool", r + " less pool"),
                    Question.Option.of("blood", r + " less blood"));
            return ask(new Question(seat, "play.reduce", g.name(card) + ": reduce which cost", options, false));
        }
        settle(g, pool > 0);
        return DONE;
    }

    private void settle(Game g, boolean onPool) {
        int r = g.costReduction;
        g.reducedPool = onPool ? Math.min(pool, r) : 0;
        g.reducedBlood = onPool ? 0 : Math.min(blood, r);
        g.paying = -1;
        g.payingMinion = -1;
        g.costReduction = 0;
        if (r > 0) {
            g.log(g.name(card) + " costs " + r + " less " + (onPool ? "pool" : "blood"));
        }
    }

    @Override
    protected void answer(Game g, Question q, Question.Option chosen) {
        switch (chosen.id()) {
            case "pool", "blood" -> {
                settle(g, chosen.id().equals("pool"));
                settled = true;
            }
            default -> {
                if (chosen.pass()) {
                    done = true;
                } else {
                    g.push(new AbilityTask(g, q.seat(), Abilities.Use.parse(chosen.id())));
                }
            }
        }
    }
}
