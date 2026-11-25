package com.github.enerccio.vtes.engine;

import java.util.ArrayList;
import java.util.List;

/**
 * The turn player's ready unlocked minions take actions one at a time (Rulebook pp. 18-19). A ready unlocked vampire
 * with no blood must hunt, and while one has a hunt to make no other action can be taken (p. 21).
 */
final class MinionPhase extends Task {

    private boolean finished;

    @Override
    protected Step step(Game g) {
        if (finished) {
            return DONE;
        }
        int seat = g.turnPlayer;
        List<Question.Option> options = new ArrayList<>();
        List<Integer> mandatory = new ArrayList<>();
        List<Integer> free = new ArrayList<>();
        for (int m : g.readyUnlocked(seat)) {
            if (g.isVampire(m) && g.card(m).counters == 0) {
                // a vampire that must hunt but may not (Change of Target) is stuck and cannot act (LSJ 19980112)
                if (g.mayTake(m, "basic:hunt:-1")) {
                    mandatory.add(m);
                }
            } else {
                free.add(m);
            }
        }
        if (!mandatory.isEmpty()) {
            for (int m : mandatory) {
                options.add(Question.Option.of("hunt:" + m, g.name(m) + " hunts"));
            }
        } else {
            int prey = g.prey(seat);
            for (int m : free) {
                // one bleed action each turn, even if the minion unlocks (Rulebook p. 20)
                if (prey >= 0 && g.card(m).bledTurn != g.turnNumber && g.mayTake(m, "basic:bleed:" + prey)) {
                    options.add(Question.Option.of("bleed:" + m, g.name(m) + " bleeds " + g.seatName(prey)));
                }
                if (g.isVampire(m) && g.mayTake(m, "basic:hunt:-1")) {
                    options.add(Question.Option.of("hunt:" + m, g.name(m) + " hunts"));
                }
            }
            for (CardPlays.ActionPlay a : CardPlays.actions(g, seat, free)) {
                options.add(Question.Option.of(a.id(), a.label()));
            }
            for (CardPlays.ActionPlay a : Abilities.actions(g, seat, free)) {
                options.add(Question.Option.of(Abilities.actionId(a), a.label()));
            }
            if (options.isEmpty()) {
                return DONE;
            }
            options.add(Question.Option.pass("end the minion phase"));
        }
        return ask(new Question(seat, "minion.action", "Minion phase", options, true));
    }

    @Override
    protected void answer(Game g, Question q, Question.Option chosen) {
        if (chosen.pass()) {
            finished = true;
            return;
        }
        String[] parts = chosen.id().split(":");
        if (parts[0].equals("act")) {
            int card = Integer.parseInt(parts[1]);
            int mode = Integer.parseInt(parts[2]);
            int minion = Integer.parseInt(parts[3]);
            CardPlays.ActionPlay a = CardPlays.actions(g, q.seat(), List.of(minion)).stream()
                    .filter(x -> x.card() == card && x.mode() == mode).findFirst().orElseThrow();
            g.push(new ActionTask(minion, a.kind(), a.target(), card, mode));
            return;
        }
        if (parts[0].equals("useact")) {
            int card = Integer.parseInt(parts[1]);
            int index = Integer.parseInt(parts[2]);
            int minion = Integer.parseInt(parts[3]);
            CardPlays.ActionPlay a = Abilities.actions(g, q.seat(), List.of(minion)).stream()
                    .filter(x -> x.card() == card && x.mode() == index).findFirst().orElseThrow();
            g.push(new ActionTask(minion, a.kind(), a.target(), card, index, true));
            return;
        }
        int minion = Integer.parseInt(parts[1]);
        int target = parts[0].equals("bleed") ? g.prey(q.seat()) : -1;
        g.push(new ActionTask(minion, parts[0], target));
    }

}
