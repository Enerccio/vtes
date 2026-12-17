package com.github.enerccio.vtes.engine;

import java.util.ArrayList;
import java.util.List;

/**
 * "You may then cut your library once" (Unity): the Methuselah chooses how many cards go from the top to the bottom,
 * any number or none (LSJ 20060413: "you can cut however you want").
 */
final class CutTask extends Task {
    private final int seat;
    private boolean done;

    CutTask(int seat) {
        this.seat = seat;
    }

    @Override
    protected Step step(Game g) {
        int size = g.player(seat).zone(Zone.LIBRARY).size();
        if (done || size < 2) {
            return DONE;
        }
        List<Question.Option> options = new ArrayList<>();
        for (int k = 1; k < size; k++) {
            options.add(Question.Option.of("cut:" + k, "cut " + k + " card" + (k == 1 ? "" : "s") + " to the bottom"));
        }
        options.add(Question.Option.pass("no cut"));
        return ask(new Question(seat, "effect.cut", "cut your library", options, false));
    }

    @Override
    protected void answer(Game g, Question q, Question.Option chosen) {
        done = true;
        if (chosen.pass()) {
            return;
        }
        int k = Integer.parseInt(chosen.id().substring("cut:".length()));
        List<Integer> library = g.player(seat).zone(Zone.LIBRARY);
        List<Integer> top = new ArrayList<>(library.subList(0, k));
        library.subList(0, k).clear();
        library.addAll(top);
        g.log(g.seatName(seat) + " cuts their library: " + k + " card" + (k == 1 ? "" : "s") + " to the bottom");
    }
}
