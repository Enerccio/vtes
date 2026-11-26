package com.github.enerccio.vtes.engine;

import java.util.ArrayList;
import java.util.List;

/**
 * Unlock all your cards, except those that do not unlock as normal; then the unlock-phase effects in the order you
 * choose (Rulebook p. 17): gaining 1 pool if you have the Edge, which is optional, and the abilities of your cards that
 * are used during your unlock phase (hunting grounds, Vessel).
 */
final class UnlockPhase extends Task {

    private boolean unlocked;
    private boolean edgeDone;
    private boolean finished;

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
            all.stream().filter(iid -> !Statics.doesNotUnlock(g, iid)).forEach(g::unlock);
            p.unlocks++; // the unlocking is the boundary between unlock cycles
            // then the unlock phase's effects: delayed replacements, triggers (Rulebook p. 17)
            g.raise("unlock_phase", seat, -1, java.util.Map.of());
            return AGAIN;
        }
        if (finished) {
            return end(g);
        }
        List<Question.Option> options = new ArrayList<>();
        if (!edgeDone && g.edge == seat) {
            options.add(Question.Option.of("edge", "gain 1 pool from the Edge"));
        }
        options.addAll(Abilities.options(g, Abilities.legal(g, seat, Abilities.Window.PHASE)));
        if (options.isEmpty()) {
            return end(g);
        }
        options.add(Question.Option.pass("end the unlock phase"));
        return ask(new Question(seat, "unlock", "Unlock phase", options, false));
    }

    @Override
    protected void answer(Game g, Question q, Question.Option chosen) {
        if (chosen.pass()) {
            finished = true;
        } else if (chosen.id().equals("edge")) {
            edgeDone = true;
            g.gainPool(q.seat(), 1);
            g.log(g.seatName(q.seat()) + " gains 1 pool from the Edge");
        } else {
            g.push(new AbilityTask(g, q.seat(), Abilities.Use.parse(chosen.id())));
        }
    }

    private boolean others;

    /** The turn player is done: the others may use the phase's effects (OthersInPhase), then the phase ends. */
    private Step end(Game g) {
        if (!others) {
            others = true;
            g.push(new OthersInPhase());
            return AGAIN;
        }
        return DONE;
    }
}
