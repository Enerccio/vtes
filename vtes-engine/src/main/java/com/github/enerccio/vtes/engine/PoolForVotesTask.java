package com.github.enerccio.vtes.engine;

import java.util.ArrayList;
import java.util.List;

/**
 * "Methuselahs can burn pool to get votes during the resolution of this card" (Business Pressure): each Methuselah, from
 * the card's player clockwise, decides how much pool to burn (RTR 19960530: each decides during the resolution; the
 * engine asks each once, in seating order) and gets that many times {@code per} votes, the card's player
 * {@code youPer}, as a vote source of their own named after the card, cast like the Edge's.
 */
final class PoolForVotesTask extends Task {

    private static final int MAX_OFFERED = 10;

    private final int you;
    private final int source;
    private final int per;
    private final int youPer;
    private final List<Integer> order;
    private int next;

    PoolForVotesTask(Game g, int you, int source, int per, int youPer) {
        this.you = you;
        this.source = source;
        this.per = per;
        this.youPer = youPer;
        List<Integer> o = new ArrayList<>();
        o.add(you);
        o.addAll(AuctionTask.clockwise(g, g.prey(you), you));
        this.order = List.copyOf(o);
    }

    @Override
    protected Step step(Game g) {
        while (next < order.size()) {
            int seat = order.get(next);
            PlayerState p = g.player(seat);
            if (p.ousted || p.pool <= 0 || g.referendum == null) {
                next++;
                continue;
            }
            int each = seat == you ? youPer : per;
            List<Question.Option> options = new ArrayList<>();
            options.add(Question.Option.pass("burn no pool"));
            for (int n = 1; n <= Math.min(p.pool, MAX_OFFERED); n++) {
                options.add(Question.Option.of("poolvotes:" + n, "burn " + n + " pool for " + n * each + " votes"));
            }
            return ask(new Question(seat, "referendum.pool_for_votes", g.name(source) + ": burn pool for votes", options, false));
        }
        return DONE;
    }

    @Override
    protected void answer(Game g, Question q, Question.Option chosen) {
        next++;
        if (chosen.pass() || g.referendum == null) {
            return;
        }
        int n = Integer.parseInt(chosen.id().split(":")[1]);
        int each = q.seat() == you ? youPer : per;
        g.burnPool(q.seat(), n, g.name(source));
        g.referendum.extra.merge("extra:" + q.seat() + ":" + source, n * each, Integer::sum);
        g.log(g.seatName(q.seat()) + " gets " + n * each + " votes (" + g.name(source) + ")");
    }
}
