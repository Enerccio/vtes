package com.github.enerccio.vtes.engine;

import java.util.ArrayList;
import java.util.List;

/**
 * The "as it enters play" step of a card (docs/design.md, Unique cards and contests: the entering-play pipeline): its
 * controller may use the card's abilities timed {@code when enters_play} (Anarch Convert: "as the convert enters play,
 * you can remove him from the game to ..."), once, before anything else happens. Then the contest check
 * ({@link Game#checkContest}): those abilities come before the contest, not after (LSJ 20080526).
 */
final class EntersPlay extends Task {

    private final int card;
    private boolean asked;
    private boolean checked;

    EntersPlay(int card) {
        this.card = card;
    }

    @Override
    protected Step step(Game g) {
        if (asked) {
            return contest(g);
        }
        asked = true;
        int seat = g.controller(card);
        g.entering = card;
        List<Abilities.Use> uses;
        try {
            uses = Abilities.legal(g, seat, Abilities.Window.ENTERS).stream().filter(u -> u.card() == card).toList();
        } finally {
            g.entering = -1;
        }
        if (uses.isEmpty()) {
            return contest(g);
        }
        List<Question.Option> options = new ArrayList<>(Abilities.options(g, uses));
        options.add(Question.Option.pass("no"));
        return ask(new Question(seat, "enters_play", g.name(card) + " enters play", options, false));
    }

    private Step contest(Game g) {
        if (!checked) {
            checked = true;
            g.checkContest(card);
            return AGAIN; // a burn instead of a contest may have pushed its would-burn window (Jimmy Dunn)
        }
        return DONE;
    }

    @Override
    protected void answer(Game g, Question q, Question.Option chosen) {
        if (!chosen.pass()) {
            g.push(new AbilityTask(g, q.seat(), Abilities.Use.parse(chosen.id())));
        }
    }
}
