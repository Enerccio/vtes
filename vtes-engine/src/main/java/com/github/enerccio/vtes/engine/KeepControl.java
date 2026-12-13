package com.github.enerccio.vtes.engine;

import com.github.enerccio.vtes.dsl.ir.Ir;

import java.util.List;
import java.util.Map;

/**
 * "Only usable when control of a vampire you control is about to change ... Control of that vampire does not change, and
 * that vampire gains 1 blood" (The Diamond Thunderbolt, tag keeps_control): an out-of-turn master card its controller
 * may play as the change is about to happen; otherwise the change goes on.
 */
final class KeepControl extends Task {

    private final int seat;
    private final int vampire;
    private final Ir.Invoke change;
    private final Map<String, Object> env;
    private final int source;
    private boolean done;

    KeepControl(int seat, int vampire, Ir.Invoke change, Map<String, Object> env, int source) {
        this.seat = seat;
        this.vampire = vampire;
        this.change = change;
        this.env = env;
        this.source = source;
    }

    /** A keeps_control card the Methuselah may play now: an out-of-turn master card, not on their own turn. */
    static int card(Game g, int seat) {
        if (seat < 0 || seat == g.turnPlayer || g.player(seat).outOfTurnPlayed || g.player(seat).ousted()) {
            return -1;
        }
        for (int c : g.player(seat).zone(Zone.HAND)) {
            Ir.CardProgram p = g.find(c).orElse(null);
            if (p != null && p.tags().contains("keeps_control") && CardPlays.poolCost(p, -1) <= g.player(seat).pool) {
                return c;
            }
        }
        return -1;
    }

    @Override
    protected Step step(Game g) {
        if (done) {
            return DONE;
        }
        int c = card(g, seat);
        if (c < 0 || !Game.inPlay(g.card(vampire).zone)) {
            done = true;
            Prims.exec(g, change, env, source);
            return AGAIN;
        }
        return ask(new Question(seat, "card.keeps_control", "control of " + g.name(vampire) + " is about to change",
                List.of(Question.Option.of("keep:" + c, "play " + g.name(c) + ": keep " + g.name(vampire)),
                        Question.Option.pass("pass")), false));
    }

    @Override
    protected void answer(Game g, Question q, Question.Option chosen) {
        done = true;
        if (chosen.pass()) {
            Prims.exec(g, change, env, source);
            return;
        }
        int c = Integer.parseInt(chosen.id().substring("keep:".length()));
        Ir.CardProgram p = g.program(c);
        g.payPool(seat, CardPlays.poolCost(p, -1), g.name(c));
        g.player(seat).outOfTurnPlayed = true;
        g.player(seat).masterDebt++; // a master phase action of the next master phase (Rulebook p. 9)
        g.move(c, Zone.ASH_HEAP, g.card(c).owner);
        g.replacePlayed(seat, c, -1, null, Map.of());
        g.log(g.seatName(seat) + " plays " + g.name(c) + ": control of " + g.name(vampire) + " does not change");
        g.gainBlood(vampire, 1);
    }
}
