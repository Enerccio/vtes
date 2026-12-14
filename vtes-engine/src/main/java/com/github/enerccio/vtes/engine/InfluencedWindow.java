package com.github.enerccio.vtes.engine;

import java.util.ArrayList;
import java.util.List;

/**
 * Right after the turn player moves a vampire from the uncontrolled region to the ready region in the influence phase:
 * out-of-turn master cards usable then (Proxy Kissed), with the vampire bound as {@code vampire}.
 */
final class InfluencedWindow extends Task {

    private final int seat;
    private final int vampire;
    private boolean done;

    InfluencedWindow(int seat, int vampire) {
        this.seat = seat;
        this.vampire = vampire;
    }

    @Override
    protected Step step(Game g) {
        if (done || g.card(vampire).zone != Zone.READY) {
            return DONE;
        }
        g.influenced = vampire;
        List<Question.Option> options;
        try {
            options = new ArrayList<>(CardPlays.options(g, CardPlays.legal(g, seat, CardPlays.Window.INFLUENCED)));
        } finally {
            g.influenced = -1;
        }
        if (options.isEmpty()) {
            return DONE;
        }
        options.add(Question.Option.pass("pass"));
        return ask(new Question(seat, "card.influenced", g.name(vampire) + " is influenced in", options, false));
    }

    @Override
    protected void answer(Game g, Question q, Question.Option chosen) {
        done = true;
        if (!chosen.pass()) {
            g.influenced = vampire;
            g.push(new Release(vampire));
            g.push(new PlayTask(g, q.seat(), CardPlays.Play.parse(chosen.id())));
        }
    }

    /** Clears the binding once the card played in the window is through. */
    static final class Release extends Task {
        private final int vampire;

        Release(int vampire) {
            this.vampire = vampire;
        }

        @Override
        protected Step step(Game g) {
            g.influenced = -1;
            return DONE;
        }

        @Override
        protected void answer(Game g, Question q, Question.Option chosen) {
        }
    }
}
