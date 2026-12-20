package com.github.enerccio.vtes.engine;

import java.util.ArrayList;
import java.util.List;

/**
 * Triggers of one card set off together, ordered by the acting Methuselah (tag ordered_by_acting): Tension in the Ranks,
 * when several minions burn or go to torpor at once, burns its pool in the order they choose (LSJ 20090208-2).
 */
final class FiringOrderTask extends Task {
    private final int seat;
    private List<Game.Firing> left;

    FiringOrderTask(int seat, List<Game.Firing> firings) {
        this.seat = seat;
        this.left = List.copyOf(firings);
    }

    @Override
    protected Step step(Game g) {
        if (left.isEmpty()) {
            return DONE;
        }
        // copies of one card doing the same: the order changes nothing
        boolean same = left.stream().map(f -> g.program(f.card()).id()).distinct().count() == 1
                && left.stream().map(f -> about(g, f)).distinct().count() == 1;
        if (left.size() == 1 || same || g.player(seat).ousted) {
            run(g, 0);
            return AGAIN;
        }
        List<Question.Option> options = new ArrayList<>();
        for (int i = 0; i < left.size(); i++) {
            options.add(Question.Option.of("order:" + i, "resolve " + g.name(left.get(i).card()) + " for " + about(g, left.get(i))));
        }
        return ask(new Question(seat, "effect.order", "effects at once: which next?", options, false));
    }

    /** The minion the firing is about, by its bindings. */
    private static String about(Game g, Game.Firing f) {
        for (String k : List.of("minion", "vampire", "card")) {
            if (f.env().get(k) instanceof Eval.CardRef r) {
                return g.name(r.iid());
            }
        }
        return "an effect";
    }

    private void run(Game g, int i) {
        Game.Firing f = left.get(i);
        List<Game.Firing> rest = new ArrayList<>(left);
        rest.remove(i);
        left = List.copyOf(rest);
        g.push(new EffectTask(f.body(), f.env(), f.seat(), f.card()));
    }

    @Override
    protected void answer(Game g, Question q, Question.Option chosen) {
        run(g, Integer.parseInt(chosen.id().substring("order:".length())));
    }
}
