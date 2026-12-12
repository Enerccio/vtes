package com.github.enerccio.vtes.engine;

import java.util.ArrayList;
import java.util.List;

/**
 * A card on a minion whose control changes for good (Disputed Territory on a Living Manse, Dominate Kine [DOM]): its new
 * controller puts it on a ready minion of theirs that may hold it (RTR 19960112, as an auction's card, LSJ 20030606),
 * or it is burned if none may (ENGINE-CONV-032).
 */
final class PlaceTask extends Task {
    private final int card;
    private final int seat;
    private boolean done;

    PlaceTask(int card, int seat) {
        this.card = card;
        this.seat = seat;
    }

    @Override
    protected Step step(Game g) {
        if (done || g.card(card).zone != Zone.ON_CARD) {
            return DONE;
        }
        List<Question.Option> options = new ArrayList<>();
        for (int m : g.readyMinions(seat)) {
            if (m != card && Rearrange.mayHold(g, card, m)) {
                options.add(Question.Option.of("on:" + m, "put " + g.name(card) + " on " + g.name(m)));
            }
        }
        if (options.isEmpty()) {
            done = true;
            g.log(g.seatName(seat) + " has no minion to hold " + g.name(card) + ": it is burned");
            g.burn(card);
            return DONE;
        }
        return ask(new Question(seat, "effect.place", "Where does " + g.name(card) + " go?", options, false));
    }

    @Override
    protected void answer(Game g, Question q, Question.Option chosen) {
        done = true;
        int minion = Integer.parseInt(chosen.id().substring("on:".length()));
        g.putOn(card, minion);
        g.log(g.name(card) + " goes on " + g.name(minion));
    }
}
