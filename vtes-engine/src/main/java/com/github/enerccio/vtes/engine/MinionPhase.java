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
            if (g.card(m).recruitedTurn == g.turnNumber) {
                continue; // an ally cannot act the turn it is recruited (p. 22)
            }
            if (g.isVampire(m) && g.card(m).counters == 0) {
                // a vampire that must hunt but may not (Change of Target) is stuck and cannot act (LSJ 19980112)
                if (g.mayTake(m, "basic:hunt:-1") && !Statics.has(g, "cannot_hunt", m)) {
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
                if (g.isVampire(m) && g.mayTake(m, "basic:hunt:-1") && !Statics.has(g, "cannot_hunt", m)) {
                    options.add(Question.Option.of("hunt:" + m, g.name(m) + " hunts"));
                }
                if (g.isVampire(m)) {
                    torporActions(g, m, options);
                }
            }
            // a vampire in torpor can take no action but leave torpor (Rulebook p. 34): 2 blood (p. 23)
            for (int m : g.player(seat).zone(Zone.TORPOR)) {
                if (g.isVampire(m) && !g.card(m).locked && g.card(m).counters >= 2 + Torpor.actionCost(g, m)
                        && g.mayTake(m, ActionTask.basicKey("leave_torpor", -1, -1))) {
                    options.add(Question.Option.of("leave_torpor:" + m, g.name(m) + " leaves torpor"));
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
        if (parts[0].equals("rescue") || parts[0].equals("diablerise")) {
            g.push(ActionTask.atVictim(g, minion, parts[0], Integer.parseInt(parts[2])));
            return;
        }
        int target = parts[0].equals("bleed") ? g.prey(q.seat()) : -1;
        g.push(new ActionTask(minion, parts[0], target));
    }

    /**
     * A ready vampire may rescue or diablerise a vampire in any Methuselah's torpor region (Rulebook p. 23); a rescue
     * costs 2 blood, from either vampire or split between them.
     */
    private static void torporActions(Game g, int m, List<Question.Option> options) {
        for (int seat : g.alive()) {
            for (int v : g.player(seat).zone(Zone.TORPOR)) {
                if (v == m || !g.isVampire(v)) {
                    continue;
                }
                int at = ActionTask.victimTarget(g, m, v);
                if (!Torpor.rescueSplits(g, m, v).isEmpty() && g.mayTake(m, ActionTask.basicKey("rescue", at, v))) {
                    options.add(Question.Option.of("rescue:" + m + ":" + v, g.name(m) + " rescues " + g.name(v)));
                }
                if (g.mayTake(m, ActionTask.basicKey("diablerise", at, v))) {
                    options.add(Question.Option.of("diablerise:" + m + ":" + v, g.name(m) + " diablerises " + g.name(v)));
                }
            }
        }
    }

}
