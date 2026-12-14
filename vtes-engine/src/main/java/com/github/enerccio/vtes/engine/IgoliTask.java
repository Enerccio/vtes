package com.github.enerccio.vtes.engine;

import java.util.ArrayList;
import java.util.List;

/**
 * Igoli's Loyalty: "Starting with your prey and going clockwise, each Methuselah with any ready titled vampires may elect
 * to cast all of his or her vampires' votes and ballots in favor for 1 pool. Each time a Methuselah declines, this
 * Ishtarri burns 1 blood to add 1 pool to that amount. Continue until a Methuselah accepts or this Ishtarri fails to burn
 * a blood." The acting Methuselah takes part, last in the round, and a Methuselah may decline as often as they like
 * (LSJ 20051026): the offer goes round the table as long as the Ishtarri pays, and the pool comes from the blood bank
 * (with only their own titled vampire, its player turns the Ishtarri's blood into pool).
 */
final class IgoliTask extends Task {

    private final int minion;
    private final int seat;
    private int offer = 1;
    private int next;
    private boolean done;

    IgoliTask(Game g, int minion) {
        this.minion = minion;
        this.seat = g.controller(minion);
    }

    /** The Methuselahs with a ready titled vampire, from the prey clockwise, its player last. */
    private List<Integer> eligible(Game g) {
        List<Integer> out = new ArrayList<>();
        int s = g.prey(seat);
        for (int i = 0; i < g.players().size() && s >= 0; i++) {
            final int t = s;
            if (g.player(t).zone(Zone.READY).stream().anyMatch(v -> g.isVampire(v) && g.title(v) != null)) {
                out.add(t);
            }
            if (t == seat) {
                break;
            }
            s = g.prey(s);
        }
        return out;
    }

    @Override
    protected Step step(Game g) {
        if (done || g.referendum == null) {
            return DONE;
        }
        List<Integer> e = eligible(g);
        if (e.isEmpty()) {
            return DONE;
        }
        int s = e.get(next % e.size());
        return ask(new Question(s, "referendum.igoli", g.name(minion) + " offers " + offer + " pool to cast all your vampires'"
                + " votes and ballots in favor", List.of(Question.Option.of("igoli:accept", "accept " + offer + " pool"),
                Question.Option.pass("decline")), false));
    }

    @Override
    protected void answer(Game g, Question q, Question.Option chosen) {
        if (!chosen.pass()) {
            done = true;
            g.gainPool(q.seat(), offer, "Igoli's Loyalty");
            ReferendumState r = g.referendum;
            for (int v : g.player(q.seat()).zone(Zone.READY)) {
                if ((g.votes(v) > 0 || g.ballots(v) > 0) && !r.cast.containsKey("minion:" + v) && !r.abstained.contains(v)) {
                    r.cast.put("minion:" + v, true);
                    g.log(g.name(v) + " casts its votes and ballots for");
                }
            }
            return;
        }
        if (g.card(minion).counters <= 0 || g.card(minion).zone != Zone.READY) {
            g.log(g.name(minion) + " cannot burn a blood: Igoli's Loyalty ends");
            done = true;
            return;
        }
        g.card(minion).counters--;
        g.log(g.name(minion) + " burns 1 blood, the offer is now " + (offer + 1) + " pool");
        offer++;
        next++;
    }
}
