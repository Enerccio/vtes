package com.github.enerccio.vtes.engine;

import java.util.ArrayList;
import java.util.List;

/** One discard phase action: discard a card from your hand and draw to replace it (Rulebook p. 37). */
final class DiscardPhase extends Task {

    private boolean done;

    @Override
    protected Step step(Game g) {
        int seat = g.turnPlayer;
        List<Integer> hand = g.player(seat).zone(Zone.HAND);
        if (done || hand.isEmpty()) {
            return DONE;
        }
        List<Question.Option> options = new ArrayList<>();
        for (int c : hand) {
            options.add(Question.Option.of("discard:" + c, "discard " + g.name(c)));
        }
        options.add(Question.Option.pass("end the discard phase"));
        return ask(new Question(seat, "discard", "Discard phase", options, true));
    }

    @Override
    protected void answer(Game g, Question q, Question.Option chosen) {
        done = true;
        if (!chosen.pass()) {
            int c = Integer.parseInt(chosen.id().split(":")[1]);
            g.move(c, Zone.ASH_HEAP, g.card(c).owner);
            g.draw(q.seat());
            g.log(g.seatName(q.seat()) + " discards " + g.name(c));
        }
    }
}
