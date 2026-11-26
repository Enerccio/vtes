package com.github.enerccio.vtes.engine;

import java.util.ArrayList;
import java.util.List;

/**
 * An effect done point by point, the Methuselah choosing where each point goes: {@code distribute_blood} (Erlik: "move
 * up to 5 blood from him to Harbinger vampires in your uncontrolled region", optional, stop any time) and
 * {@code burn_controlled_blood} (Smiling Jack: "burns 1 blood from a vampire they control" for each counter, required
 * while any of their vampires has blood).
 */
final class PointTask extends Task {

    private final int seat;
    /** distribute: the minion the blood comes from; -1 for burn_controlled_blood. */
    private final int from;
    private final Choices.ZoneRef zone;
    private final String clan;
    private int left;

    private PointTask(int seat, int from, int left, Choices.ZoneRef zone, String clan) {
        this.seat = seat;
        this.from = from;
        this.left = left;
        this.zone = zone;
        this.clan = clan;
    }

    static PointTask distribute(int seat, int from, int max, Choices.ZoneRef zone, String clan) {
        return new PointTask(seat, from, max, zone, clan);
    }

    static PointTask burnControlled(int seat, int amount) {
        return new PointTask(seat, -1, amount, null, null);
    }

    @Override
    protected Step step(Game g) {
        if (left <= 0 || g.player(seat).ousted) {
            return DONE;
        }
        List<Question.Option> options = new ArrayList<>();
        if (from >= 0) {
            if (g.card(from).counters <= 0) {
                return DONE;
            }
            for (int v : Choices.zoneCards(g, zone)) {
                if (v != from && g.isVampire(v) && (clan == null || g.program(v).traits().clans().contains(clan))) {
                    options.add(Question.Option.of("card:" + v, "1 blood to " + g.name(v)));
                }
            }
            if (options.isEmpty()) {
                return DONE;
            }
            options.add(Question.Option.pass("stop"));
            return ask(new Question(seat, "effect.distribute", g.name(from) + ": move blood (" + left + " left)", options, false));
        }
        for (int v : g.player(seat).zone(Zone.READY)) {
            if (g.isVampire(v) && g.card(v).counters > 0) {
                options.add(Question.Option.of("card:" + v, "burn 1 blood from " + g.name(v)));
            }
        }
        for (int v : g.player(seat).zone(Zone.TORPOR)) {
            if (g.isVampire(v) && g.card(v).counters > 0) {
                options.add(Question.Option.of("card:" + v, "burn 1 blood from " + g.name(v)));
            }
        }
        if (options.isEmpty()) {
            return DONE;
        }
        return ask(new Question(seat, "effect.burn_blood", "burn " + left + " blood from your vampires", options, false));
    }

    @Override
    protected void answer(Game g, Question q, Question.Option chosen) {
        if (chosen.pass()) {
            left = 0;
            return;
        }
        int v = Integer.parseInt(chosen.id().substring("card:".length()));
        if (from >= 0) {
            g.card(from).counters--;
            g.card(v).counters++; // in the uncontrolled region: no capacity limit yet
        } else {
            g.card(v).counters--;
        }
        left--;
    }
}
