package com.github.enerccio.vtes.engine;

import java.util.ArrayList;
import java.util.List;

/**
 * A window of one Methuselah's cards, with no sequencing among others: the controller of the vampire a passed blood hunt
 * would burn (Lay Low), the diablerist's controller as a diablerie begins (Ritual of the Bitter Rose). They may play cards
 * one after another until they pass; the state it is about is in {@link Game} ({@code bloodHuntBurning},
 * {@code diablerieDone}) while it is open.
 */
final class SoloWindow extends Task {

    private final int seat;
    private final CardPlays.Window window;
    private boolean done;

    SoloWindow(int seat, CardPlays.Window window) {
        this.seat = seat;
        this.window = window;
    }

    /** Whether the Methuselah has anything to play in the window now. */
    static boolean any(Game g, int seat, CardPlays.Window window) {
        return !CardPlays.legal(g, seat, window).isEmpty()
                || window == CardPlays.Window.WOULD_BURN && !Abilities.legal(g, seat, Abilities.Window.WOULD_BURN).isEmpty()
                || window == CardPlays.Window.BLOOD_HUNT_BURNS && !Abilities.legal(g, seat, Abilities.Window.BLOOD_HUNT_BURNS).isEmpty();
    }

    @Override
    protected Step step(Game g) {
        if (done) {
            return DONE;
        }
        List<Question.Option> options = new ArrayList<>(CardPlays.options(g, CardPlays.legal(g, seat, window)));
        if (window == CardPlays.Window.WOULD_BURN) {
            // a replacement of a card in play (Charigger, The Axe)
            options.addAll(Abilities.options(g, Abilities.legal(g, seat, Abilities.Window.WOULD_BURN)));
        } else if (window == CardPlays.Window.BLOOD_HUNT_BURNS && g.bloodHuntBurning >= 0 && !g.bloodHuntCancelled) {
            // "you can burn 1 pool to cancel a blood hunt called on Zaroff" (Count Zaroff)
            options.addAll(Abilities.options(g, Abilities.legal(g, seat, Abilities.Window.BLOOD_HUNT_BURNS)));
        }
        if (options.isEmpty()) {
            return DONE;
        }
        options.add(Question.Option.pass("pass"));
        return ask(new Question(seat, "card." + window.name().toLowerCase(java.util.Locale.ROOT),
                window == CardPlays.Window.BLOOD_HUNT_BURNS ? "The blood hunt would burn a vampire"
                        : window == CardPlays.Window.WOULD_BURN ? g.name(g.wouldBurn) + " would be burned"
                        : window == CardPlays.Window.TITLED_LEFT ? g.name(g.titledLeaving) + " has left the ready region" : "After the diablerie",
                options, false));
    }

    @Override
    protected void answer(Game g, Question q, Question.Option chosen) {
        if (chosen.pass()) {
            done = true;
        } else if (chosen.id().startsWith("use:")) {
            g.push(new AbilityTask(g, q.seat(), Abilities.Use.parse(chosen.id())));
        } else {
            g.push(new PlayTask(g, q.seat(), CardPlays.Play.parse(chosen.id())));
        }
    }
}
