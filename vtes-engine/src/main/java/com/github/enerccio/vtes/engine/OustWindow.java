package com.github.enerccio.vtes.engine;

import java.util.ArrayList;
import java.util.List;

/**
 * The moment a Methuselah would be ousted (Rulebook p. 37: at 0 pool or less), before they are: the window of the
 * out-of-turn master cards usable then (Life Boon: "give pool to a Methuselah with no pool to keep them in the game").
 * {@link Game#checkOusts} holds the ousts back when someone could play such a card, and this task opens the window at
 * the next step boundary, for each of those Methuselahs in turn, under sequencing from the turn player (no action is
 * acting then; ActionTask's order), the impulse going back to the first after any card. Then the ousts are checked
 * again, all at once, so Methuselahs who would have been ousted together still are (p. 38).
 */
final class OustWindow extends Task {

    private final List<Integer> seats;
    private int index;
    private int impulse;
    private int passes;

    OustWindow(List<Integer> seats) {
        this.seats = seats;
    }

    /** Whether a Methuselah could play a card into the window for this one: another (Life Boon), or they themselves (Extremis Boon). */
    static boolean anyone(Game g, int ousted) {
        int before = g.beingOusted;
        g.beingOusted = ousted;
        try {
            for (int s : g.alive()) {
                if (!CardPlays.legal(g, s, CardPlays.Window.OUSTING).isEmpty()) {
                    return true;
                }
            }
            return false;
        } finally {
            g.beingOusted = before;
        }
    }

    @Override
    protected Step step(Game g) {
        while (index < seats.size()) {
            int ousted = seats.get(index);
            g.beingOusted = ousted;
            List<Integer> order = new ArrayList<>(ActionTask.order(g, g.turnPlayer, -1));
            if (!order.contains(ousted)) {
                order.add(ousted); // "only usable when you are being ousted" (Extremis Boon)
            }
            while (g.player(ousted).pool <= 0 && passes < order.size()) {
                int s = order.get(impulse % order.size());
                List<Question.Option> options = new ArrayList<>(CardPlays.options(g, CardPlays.legal(g, s, CardPlays.Window.OUSTING)));
                if (!options.isEmpty()) {
                    options.add(Question.Option.pass("pass"));
                    return ask(new Question(s, "card.ousting", g.seatName(ousted) + " would be ousted", options, false));
                }
                passes++;
                impulse++;
            }
            index++;
            impulse = 0;
            passes = 0;
        }
        g.beingOusted = -1;
        g.oustPending = new ArrayList<>();
        g.oustWindowDone = true;
        try {
            g.checkOusts();
        } finally {
            g.oustWindowDone = false;
        }
        return DONE;
    }

    @Override
    protected void answer(Game g, Question q, Question.Option chosen) {
        if (chosen.pass()) {
            passes++;
            impulse++;
        } else {
            impulse = 0;
            passes = 0;
            g.push(new PlayTask(g, q.seat(), CardPlays.Play.parse(chosen.id())));
        }
    }
}
