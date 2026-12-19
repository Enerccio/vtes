package com.github.enerccio.vtes.engine;

/**
 * An effect employs a retainer from hand for a vampire, its requirements and cost as normal (Pack Alpha [ani], Trophy:
 * Retainers), or puts an ally in play paying its cost (Antonio d'Erlette, minion -1): the cost is paid after its
 * paying_cost window ({@link CostWindow}), so cost reductions apply (The Shard,
 * RTR 20070707, ANK 20230824), and the retainer goes on the vampire with its life.
 */
final class EmployTask extends Task {

    private final int seat;
    private final int retainer;
    private final int minion;
    private final int blood;
    private final int pool;
    private final boolean ally;
    private boolean windowed;

    EmployTask(int seat, int retainer, int minion, int blood, int pool) {
        this(seat, retainer, minion, blood, pool, false);
    }

    /** An ally recruited by the minion outside an action (Piper): the minion pays its blood cost. */
    EmployTask(int seat, int retainer, int minion, int blood, int pool, boolean ally) {
        this.ally = ally;
        this.seat = seat;
        this.retainer = retainer;
        this.minion = minion;
        this.blood = blood;
        this.pool = pool;
    }

    @Override
    protected Step step(Game g) {
        if (!windowed) {
            windowed = true;
            g.reducedPool = 0;
            g.reducedBlood = 0;
            if (blood + pool > 0) {
                g.push(new CostWindow(seat, retainer, blood, pool, minion));
                return AGAIN;
            }
        }
        int b = Math.max(0, blood - g.reducedBlood);
        int p = Math.max(0, pool - g.reducedPool);
        g.reducedPool = 0;
        g.reducedBlood = 0;
        if (b > 0) {
            int paid = Math.min(b, g.card(minion).counters);
            g.card(minion).counters -= paid;
            g.log(g.name(minion) + " pays " + paid + " blood for " + g.name(retainer));
        }
        if (p > 0) {
            g.payPool(seat, p, g.name(retainer));
        }
        if (minion < 0 || ally) {
            // an ally put in play (Antonio d'Erlette): in the ready region with its life
            g.enterReady(retainer, seat);
            g.card(retainer).entryChooser = -1;
            Integer life = g.program(retainer).traits().life();
            g.card(retainer).counters = life == null ? 1 : life;
            g.log(g.name(retainer) + " is put into play");
            raiseEmployed(g);
            return DONE;
        }
        g.putOn(retainer, minion);
        g.card(retainer).entryChooser = -1;
        g.card(retainer).counters = Rearrange.startingLife(g, retainer);
        g.log(g.name(retainer) + " is put on " + g.name(minion));
        raiseEmployed(g);
        return DONE;
    }

    /** Recruited or employed by a minion outside an action (Pack Alpha, Piper): Baba Yaga's unlock hears it. */
    private void raiseEmployed(Game g) {
        if (minion >= 0) {
            g.raise("employed_by_effect", -1, minion, java.util.Map.of("minion", new Eval.CardRef(minion),
                    "card", new Eval.CardRef(retainer)));
        }
    }
}
