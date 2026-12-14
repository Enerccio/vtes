package com.github.enerccio.vtes.engine;

import java.util.ArrayList;
import java.util.List;

/**
 * "After this action, the chosen Osebo must attempt the same action (with the same target, if any) ... Burn this card at
 * the end of that action or if the action is not possible" (Massassi's Honor): the minion's controller is offered only
 * that action, with no way to decline it; the card is burned once that action is over, or at once if it can't be taken.
 */
final class RepeatTask extends Task {

    private final int minion;
    private final int card;
    private final String key;
    private boolean acted;

    RepeatTask(int minion, int card, String key) {
        this.minion = minion;
        this.card = card;
        this.key = key;
    }

    @Override
    protected Step step(Game g) {
        if (acted) {
            burn(g);
            return DONE;
        }
        List<Question.Option> options = new ArrayList<>();
        if (g.isMinion(minion) && g.card(minion).zone == Zone.READY) {
            for (Question.Option o : TakeActionTask.choices(g, minion).options()) {
                if (same(g, o.id())) {
                    options.add(o);
                }
            }
        }
        if (options.isEmpty()) {
            g.log(g.name(minion) + " cannot attempt the same action");
            burn(g);
            return DONE;
        }
        return ask(new Question(g.controller(minion), "minion.repeat_action", g.name(minion) + " must attempt the same action",
                options, false));
    }

    /** The option is the same action: the same action card, the same ability, or the same basic action and target. */
    private boolean same(Game g, String id) {
        String[] p = id.split(":");
        if (key.startsWith("card:")) {
            return p[0].equals("act") && g.card(Integer.parseInt(p[1])).cardId == Integer.parseInt(key.substring(5));
        }
        if (key.startsWith("ability:")) {
            String[] k = key.split(":");
            return p[0].equals("useact") && p[1].equals(k[1]) && p[2].equals(k[2]);
        }
        // basic:<kind>:<target>[:<victim>]
        String[] k = key.split(":");
        if (!p[0].equals(k[1])) {
            return false;
        }
        return k.length < 4 || p.length > 2 && p[2].equals(k[3]);
    }

    private void burn(Game g) {
        if (Game.inPlay(g.card(card).zone)) {
            g.log(g.name(card) + " is burned");
            g.burn(card);
        }
    }

    @Override
    protected void answer(Game g, Question q, Question.Option chosen) {
        acted = true;
        MinionPhase.start(g, q.seat(), chosen.id());
    }
}
