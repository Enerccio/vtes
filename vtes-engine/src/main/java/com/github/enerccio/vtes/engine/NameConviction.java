package com.github.enerccio.vtes.engine;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * An action whose cost burns conviction names, as it is announced, which of the imbued's conviction cards it burns
 * (Travis "Traveler72" Miller, RTR 20111202): asked when the imbued has conviction cards of more than one name.
 */
final class NameConviction extends Task {
    private final int imbued;
    private boolean done;

    NameConviction(int imbued) {
        this.imbued = imbued;
    }

    @Override
    protected Step step(Game g) {
        if (done || g.action == null) {
            return DONE;
        }
        List<Question.Option> options = new ArrayList<>();
        Set<String> names = new HashSet<>();
        for (int on : g.card(imbued).attached) {
            if (CardRegistry.is(g.program(on), com.github.enerccio.vtes.cards.CardType.CONVICTION) && names.add(g.name(on))) {
                options.add(Question.Option.of("conviction:" + on, "burn " + g.name(on)));
            }
        }
        if (options.size() < 2) {
            done = true;
            return DONE;
        }
        return ask(new Question(g.controller(imbued), "action.conviction", g.name(imbued) + ": the conviction burned for the action",
                options, false));
    }

    @Override
    protected void answer(Game g, Question q, Question.Option chosen) {
        done = true;
        int card = Integer.parseInt(chosen.id().substring("conviction:".length()));
        g.action.convictionNamed.add(card);
        g.log(g.name(imbued) + " names " + g.name(card) + " as the conviction burned");
    }
}
