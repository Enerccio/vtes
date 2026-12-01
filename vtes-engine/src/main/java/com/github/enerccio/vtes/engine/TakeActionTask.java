package com.github.enerccio.vtes.engine;

import java.util.ArrayList;
import java.util.List;

/**
 * A minion takes an action now, out of the normal turn ({@code take_action}: Enkil Cog, "during any Methuselah's minion
 * phase, this vampire can lock this card to take an action"). Its controller chooses the action among those it may
 * take now, or none; the acting Methuselah is its controller and the turn player stays who it is (ENGINE-CONV-005). If
 * the action card is cancelled as it is played, the minion may choose an action again or let the effect go
 * (LSJ 20081213-1): a cancel after that uses it up.
 */
final class TakeActionTask extends Task {

    private final int minion;
    /** Only the basic bleed of the prey (The Portrait: "bleeds your prey ... as a +1 stealth (D) action"). */
    private final boolean bleedPrey;
    private boolean acted;
    private int cancelledBefore;

    TakeActionTask(int minion) {
        this(minion, false);
    }

    TakeActionTask(int minion, boolean bleedPrey) {
        this.minion = minion;
        this.bleedPrey = bleedPrey;
    }

    /** The actions the minion may take now, for its controller. */
    static MinionPhase.Offer choices(Game g, int minion) {
        return MinionPhase.actions(g, g.controller(minion), List.of(minion));
    }

    @Override
    protected Step step(Game g) {
        if (acted && g.cancelledActions == cancelledBefore) {
            return DONE;
        }
        MinionPhase.Offer c = choices(g, minion);
        if (c.options().isEmpty()) {
            return DONE;
        }
        List<Question.Option> options = new ArrayList<>(c.options());
        if (bleedPrey) {
            options.removeIf(o -> !o.id().equals("bleed:" + minion));
            if (options.isEmpty()) {
                return DONE; // one that has bled already this turn only unlocks (LSJ 20021118)
            }
        }
        options.add(Question.Option.pass("take no action"));
        return ask(new Question(g.controller(minion), "minion.take_action", g.name(minion) + ": take an action", options, false));
    }

    @Override
    protected void answer(Game g, Question q, Question.Option chosen) {
        acted = true;
        cancelledBefore = g.cancelledActions;
        if (!chosen.pass()) {
            MinionPhase.start(g, q.seat(), chosen.id());
        }
    }
}
