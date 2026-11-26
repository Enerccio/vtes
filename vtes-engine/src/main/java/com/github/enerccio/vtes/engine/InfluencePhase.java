package com.github.enerccio.vtes.engine;

import java.util.ArrayList;
import java.util.List;

/**
 * Transfers (Rulebook pp. 35-36): 4 each influence phase, but 1, 2 and 3 in the first three turns of the game. 1
 * transfer moves 1 pool to a vampire in your uncontrolled region; 2 move 1 blood from it back to your pool; 4 and 1
 * pool move a crypt card to the uncontrolled region. At any time a vampire with blood at least equal to its capacity
 * can move to the ready region, unlocked; the excess drains. You cannot voluntarily contest your own unique card
 * (p. 17), so a second copy of a vampire you control cannot be moved.
 */
final class InfluencePhase extends Task {

    private boolean started;
    private boolean finished;

    @Override
    protected Step step(Game g) {
        int seat = g.turnPlayer;
        PlayerState p = g.player(seat);
        if (!started) {
            started = true;
            p.transfers = Math.min(g.turnNumber, 4);
        }
        if (finished || p.ousted) {
            p.transfers = 0;
            return p.ousted ? DONE : end(g);
        }
        List<Question.Option> options = new ArrayList<>();
        for (int v : p.zone(Zone.UNCONTROLLED)) {
            String n = g.name(v);
            CardInstance c = g.card(v);
            if (p.transfers >= 1 && p.pool >= 1) {
                options.add(Question.Option.of("transfer:" + v, "move 1 pool to " + n));
            }
            if (p.transfers >= 2 && c.counters >= 1) {
                options.add(Question.Option.of("withdraw:" + v, "move 1 blood from " + n + " to your pool"));
            }
            if (g.isVampire(v) && c.counters >= g.capacity(v) && !controlsSameName(g, seat, n)) {
                options.add(Question.Option.of("ready:" + v, "move " + n + " to the ready region"));
            }
        }
        if (p.transfers >= 4 && p.pool >= 1 && !p.zone(Zone.CRYPT).isEmpty()) {
            options.add(Question.Option.of("crypt", "move a crypt card to your uncontrolled region"));
        }
        options.addAll(Abilities.options(g, Abilities.legal(g, seat, Abilities.Window.PHASE)));
        if (options.isEmpty()) {
            finished = true;
            return AGAIN;
        }
        options.add(Question.Option.pass("end the influence phase"));
        return ask(new Question(seat, "influence", "Influence phase: " + p.transfers + " transfers left", options, true));
    }

    private static boolean controlsSameName(Game g, int seat, String name) {
        for (Zone z : List.of(Zone.READY, Zone.TORPOR)) {
            for (int iid : g.player(seat).zone(z)) {
                if (g.name(iid).equals(name)) {
                    return true;
                }
            }
        }
        return false;
    }

    @Override
    protected void answer(Game g, Question q, Question.Option chosen) {
        PlayerState p = g.player(q.seat());
        String[] parts = chosen.id().split(":");
        switch (parts[0]) {
            case "pass" -> finished = true;
            case "use" -> g.push(new AbilityTask(g, q.seat(), Abilities.Use.parse(chosen.id())));
            case "transfer" -> {
                int v = Integer.parseInt(parts[1]);
                p.transfers -= 1;
                g.card(v).counters += 1;
                g.burnPool(q.seat(), 1);
            }
            case "withdraw" -> {
                int v = Integer.parseInt(parts[1]);
                p.transfers -= 2;
                g.card(v).counters -= 1;
                g.gainPool(q.seat(), 1);
            }
            case "crypt" -> {
                p.transfers -= 4;
                g.drawCrypt(q.seat());
                g.burnPool(q.seat(), 1);
            }
            case "ready" -> {
                int v = Integer.parseInt(parts[1]);
                g.enterReady(v, q.seat());
                g.gainBlood(v, 0);
                g.log(p.name + " influences " + g.name(v));
            }
            default -> throw new IllegalStateException(chosen.id());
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
