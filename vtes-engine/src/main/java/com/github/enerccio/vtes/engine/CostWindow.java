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
    private boolean started;
    private boolean done;
    private boolean settled;

    CostWindow(int seat, int card, int blood, int pool) {
        this.seat = seat;
        this.card = card;
        this.blood = blood;
        this.pool = pool;
    }

    @Override
    protected Step step(Game g) {
        if (settled) {
            return DONE;
        }
        if (!started) {
            started = true;
            g.paying = card;
            g.costReduction = 0;
        }
        int r = g.costReduction;
        if (!done && r < blood + pool) {
            List<Question.Option> options = new ArrayList<>(Abilities.options(g, Abilities.legal(g, seat, Abilities.Window.PAYING)));
            if (!options.isEmpty()) {
                options.add(Question.Option.pass("pay"));
                return ask(new Question(seat, "play.cost", g.name(card) + ": pay its cost", options, false));
            }
        }
        if (r > 0 && pool > 0 && blood > 0) {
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
