package com.github.enerccio.vtes.engine;

import java.util.ArrayList;
import java.util.List;

/** Slake the Thirst: which of the vampire's gains of blood it answers, when they differ (LSJ 20100203). */
final class SlakeTask extends Task {
    private final int seat;
    private final int to;
    private final List<Integer> amounts;
    private boolean asked;

    SlakeTask(int seat, int to, List<Integer> amounts) {
        this.seat = seat;
        this.to = to;
        this.amounts = List.copyOf(amounts);
    }

    @Override
    protected Step step(Game g) {
        if (asked) {
            return DONE;
        }
        asked = true;
        List<Question.Option> options = new ArrayList<>();
        for (int n : amounts.stream().distinct().toList()) {
            options.add(Question.Option.of("gain:" + n, g.name(to) + " gains " + n + " blood"));
        }
        return ask(new Question(seat, "slake.gain", "which gain of blood?", options, false));
    }

    @Override
    protected void answer(Game g, Question q, Question.Option chosen) {
        Prims.gain(g, to, Integer.parseInt(chosen.id().substring("gain:".length())));
    }
}
