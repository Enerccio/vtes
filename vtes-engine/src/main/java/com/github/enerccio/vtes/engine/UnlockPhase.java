package com.github.enerccio.vtes.engine;

import java.util.ArrayList;
import java.util.List;

/**
 * Unlock all your cards, then the unlock-phase effects in the order you choose; one of them is gaining 1 pool if you
 * have the Edge, which is optional (Rulebook p. 17).
 */
final class UnlockPhase extends Task {

    private boolean unlocked;
    private boolean edgeDone;

    @Override
    protected Step step(Game g) {
        int seat = g.turnPlayer;
        if (!unlocked) {
            unlocked = true;
            PlayerState p = g.player(seat);
            List<Integer> all = new ArrayList<>();
            for (Zone z : List.of(Zone.READY, Zone.TORPOR, Zone.IN_PLAY)) {
                for (int iid : p.zone(z)) {
                    all.add(iid);
                    all.addAll(g.card(iid).attached);
                }
            }
            all.forEach(g::unlock);
        }
        if (!edgeDone && g.edge == seat) {
            return ask(new Question(seat, "unlock.edge", "You have the Edge",
                    List.of(Question.Option.of("edge", "gain 1 pool from the Edge"), Question.Option.pass("pass")), false));
        }
        return DONE;
    }

    @Override
    protected void answer(Game g, Question q, Question.Option chosen) {
        edgeDone = true;
        if (chosen.id().equals("edge")) {
            g.gainPool(q.seat(), 1);
            g.log(g.seatName(q.seat()) + " gains 1 pool from the Edge");
        }
    }
}
