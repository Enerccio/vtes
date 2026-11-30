package com.github.enerccio.vtes.engine;

import java.util.ArrayList;
import java.util.List;

/**
 * "If a card played or controlled by another Methuselah would burn a location you control, you can instead burn Guardian
 * Ghoul": the location's controller chooses, before the burn, one of their ready Guardian Ghouls
 * ({@code guards_locations}) to burn instead, or lets the location burn.
 */
final class GuardTask extends Task {
    private final int location;
    private boolean done;

    GuardTask(int location) {
        this.location = location;
    }

    /** A location in play, burned by an effect of a Methuselah other than its controller, who has a ghoul to guard it. */
    static boolean guarded(Game g, int card, int by) {
        if (card < 0 || !g.inPlayNow(card) || by < 0 || g.program(card) == null || !g.program(card).tags().contains("location")) {
            return false;
        }
        int seat = g.controller(card);
        return seat != by && !ghouls(g, seat).isEmpty();
    }

    private static List<Integer> ghouls(Game g, int seat) {
        List<Integer> out = new ArrayList<>();
        for (int m : g.player(seat).zone(Zone.READY)) {
            if (Statics.has(g, "guards_locations", m)) {
                out.add(m);
            }
        }
        return out;
    }

    @Override
    protected Step step(Game g) {
        if (done || !g.inPlayNow(location)) {
            return DONE;
        }
        int seat = g.controller(location);
        List<Question.Option> options = new ArrayList<>();
        for (int m : ghouls(g, seat)) {
            options.add(Question.Option.of("guard:" + m, "burn " + g.name(m) + " instead of " + g.name(location)));
        }
        if (options.isEmpty()) {
            done = true;
            g.burn(location);
            return DONE;
        }
        options.add(Question.Option.pass("let " + g.name(location) + " burn"));
        return ask(new Question(seat, "effect.guard", g.name(location) + " would be burned", options, false));
    }

    @Override
    protected void answer(Game g, Question q, Question.Option chosen) {
        done = true;
        if (chosen.pass()) {
            g.burn(location);
            return;
        }
        int m = Integer.parseInt(chosen.id().substring("guard:".length()));
        g.log(g.name(m) + " is burned instead of " + g.name(location));
        g.burn(m);
    }
}
