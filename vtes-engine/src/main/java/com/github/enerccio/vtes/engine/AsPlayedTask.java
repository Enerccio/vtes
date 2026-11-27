package com.github.enerccio.vtes.engine;

import java.util.ArrayList;
import java.util.List;

/**
 * The "as played" window of a card (Rulebook p. 16; docs/design.md, "As played" window): only effects that cancel the
 * card as it is played go into it (Bollix [pre], Direct Intervention). It is offered under sequencing: the acting
 * Methuselah first (the turn player when there is no action), then in impulse order, the impulse going back to the
 * first after any card; it closes when all pass in a row, or at once when the card is cancelled. A cancel played into
 * it opens its own window, so they stack ({@link Game#asPlayed}). The task that opened it reads
 * {@link Game#lastAsPlayed} once it is done. Not yet: wakes in the window (no deck needs them: ANK 20210817 leaves
 * none in combat, and the Milestone 2 and 3 cancels are a combat card and a master card).
 */
final class AsPlayedTask extends Task {

    private final int card;
    private final int minion;
    private final int seat;
    private boolean started;
    private int impulse;
    private int passes;

    AsPlayedTask(int card, int minion, int seat) {
        this.card = card;
        this.minion = minion;
        this.seat = seat;
    }

    private static List<Integer> order(Game g) {
        return g.action != null ? ActionTask.order(g, g.action) : ActionTask.order(g, g.turnPlayer, -1);
    }

    private Game.AsPlayed frame(Game g) {
        for (Game.AsPlayed f : g.asPlayed) {
            if (f.card() == card) {
                return f;
            }
        }
        throw new IllegalStateException("no as-played window for " + g.name(card));
    }

    @Override
    protected Step step(Game g) {
        if (!started) {
            started = true;
            g.asPlayed.add(new Game.AsPlayed(card, minion, seat, false, true));
        }
        List<Integer> order = order(g);
        while (!frame(g).cancelled() && passes < order.size()) {
            int s = order.get(impulse % order.size());
            List<Question.Option> options = new ArrayList<>(CardPlays.options(g, CardPlays.legal(g, s, CardPlays.Window.AS_PLAYED)));
            // abilities of cards in play that cancel as the card is played (Bleeding the Vine)
            options.addAll(Abilities.options(g, Abilities.legal(g, s, Abilities.Window.AS_PLAYED)));
            if (!options.isEmpty()) {
                options.add(Question.Option.pass("pass"));
                return ask(new Question(s, "card.as_played", g.name(card) + " is played", options, false));
            }
            passes++;
            impulse++;
        }
        Game.AsPlayed f = frame(g);
        g.asPlayed.remove(f);
        g.lastAsPlayed = f;
        return DONE;
    }

    @Override
    protected void answer(Game g, Question q, Question.Option chosen) {
        if (chosen.pass()) {
            passes++;
            impulse++;
        } else {
            impulse = 0; // the impulse goes back to the first (p. 8)
            passes = 0;
            if (chosen.id().startsWith("use:")) {
                g.push(new AbilityTask(g, q.seat(), Abilities.Use.parse(chosen.id())));
            } else {
                g.push(new PlayTask(g, q.seat(), CardPlays.Play.parse(chosen.id())));
            }
        }
    }
}
