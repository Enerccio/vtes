package com.github.enerccio.vtes.engine;

import java.util.ArrayList;
import java.util.List;

/**
 * The other Methuselahs' turn at a phase's effects, once the turn player is done: abilities usable in that phase by
 * someone else ("your prey can burn the Edge ...", Keith Moody; "during each Methuselah's unlock phase"). Each in
 * clockwise order from the turn player's prey uses what they want, then passes. A simplification of sequencing at
 * every stage (Rulebook p. 8): the impulse does not go back to the turn player afterwards (docs/design.md, Effects
 * with no timing).
 */
final class OthersInPhase extends Task {

    private int index = 1;

    @Override
    protected Step step(Game g) {
        int n = g.players.size();
        while (index < n) {
            int seat = g.around(g.turnPlayer, index);
            if (!g.player(seat).ousted) {
                List<Question.Option> options = new ArrayList<>(Abilities.options(g, Abilities.legal(g, seat, Abilities.Window.PHASE)));
                options.addAll(BurnOption.options(g, seat)); // in ANY Methuselah's unlock phase (p. 17)
                if (!options.isEmpty()) {
                    options.add(Question.Option.pass("done"));
                    return ask(new Question(seat, "phase.others", g.phase.name().toLowerCase(java.util.Locale.ROOT)
                            + " phase of " + g.seatName(g.turnPlayer), options, false));
                }
            }
            index++;
        }
        return DONE;
    }

    @Override
    protected void answer(Game g, Question q, Question.Option chosen) {
        if (chosen.pass()) {
            index++;
        } else if (chosen.id().startsWith(BurnOption.PREFIX)) {
            BurnOption.answer(g, q.seat(), chosen.id());
        } else {
            g.push(new AbilityTask(g, q.seat(), Abilities.Use.parse(chosen.id())));
        }
    }
}
