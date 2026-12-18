package com.github.enerccio.vtes.engine;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Delayed triggers that come due together and are ordered by a Methuselah: the "after combat ends" effects of an action
 * (Save Face's blood, Riposte's damage), which the acting Methuselah resolves in the order they choose (LSJ 20071116).
 * Each is resolved before the next is chosen; one whose condition no longer holds is skipped.
 */
final class OrderTask extends Task {
    private final int seat;
    private final Map<String, Object> bindings;
    private List<Game.Trigger> left;

    OrderTask(int seat, List<Game.Trigger> triggers, Map<String, Object> bindings) {
        this.seat = seat;
        this.left = List.copyOf(triggers);
        this.bindings = Map.copyOf(bindings);
    }

    private boolean holds(Game g, Game.Trigger t) {
        if (t.condition() == null) {
            return true;
        }
        Map<String, Object> env = new HashMap<>(t.env());
        env.putAll(bindings);
        try {
            return Eval.bool(g, t.condition(), env);
        } catch (Unbound e) {
            return false;
        }
    }

    @Override
    protected Step step(Game g) {
        List<Game.Trigger> live = new ArrayList<>();
        for (Game.Trigger t : left) {
            if (holds(g, t)) {
                live.add(t);
            }
        }
        left = List.copyOf(live);
        if (left.isEmpty()) {
            return DONE;
        }
        if (left.size() == 1 || g.player(seat).ousted) {
            Game.Trigger t = left.getFirst();
            left = List.copyOf(left.subList(1, left.size()));
            g.run(t, bindings);
            return AGAIN;
        }
        List<Question.Option> options = new ArrayList<>();
        for (int i = 0; i < left.size(); i++) {
            Game.Trigger t = left.get(i);
            options.add(Question.Option.of("order:" + i, "resolve " + (t.source() >= 0 ? g.name(t.source()) : "an effect")
                    + "'s effect next"));
        }
        return ask(new Question(seat, "effect.order", "the effects after combat: which next?", options, false));
    }

    /** Drops the effects of that action a new combat loses (Haven Hunting's beside Form of Mist [PRO]'s continuation). */
    boolean drop(Game g, int action) {
        List<Game.Trigger> kept = left.stream().filter(t -> !(t.action() == action && t.timing().equals("combat_ends")
                && !Prims.contains(t.body(), "unlock")
                && !(t.source() >= 0 && g.program(t.source()).tags().contains("kept_after_new_combat")))).toList();
        boolean dropped = kept.size() < left.size();
        left = List.copyOf(kept);
        return dropped;
    }

    @Override
    protected void answer(Game g, Question q, Question.Option chosen) {
        int i = Integer.parseInt(chosen.id().substring("order:".length()));
        Game.Trigger t = left.get(i);
        List<Game.Trigger> rest = new ArrayList<>(left);
        rest.remove(i);
        left = List.copyOf(rest);
        g.run(t, bindings);
    }
}
