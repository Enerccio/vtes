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

    /**
     * The plays of a reaction with a keeps_control mode (Sound of a Breaking Oath [AUS][DOM]: "play when an action to steal
     * a minion you control is successful"): "oath:card:mode:vampire", by a ready unlocked vampire of the Methuselah that
     * meets the mode and can pay its blood.
     */
    static List<Question.Option> oaths(Game g, int seat, int stolen) {
        List<Question.Option> out = new java.util.ArrayList<>();
        if (seat < 0 || g.player(seat).ousted() || g.action == null) {
            return out;
        }
        for (int c : g.player(seat).zone(Zone.HAND)) {
            Ir.CardProgram p = g.find(c).orElse(null);
            if (p == null || !CardRegistry.is(p, com.github.enerccio.vtes.cards.CardType.REACTION)) {
                continue; // a master card that keeps control (The Diamond Thunderbolt) is offered as such
            }
            for (int i = 0; i < p.modes().size(); i++) {
                Ir.ModeProgram mode = p.modes().get(i);
                if (!mode.tags().contains("keeps_control")) {
                    continue;
                }
                for (int v : g.player(seat).zone(Zone.READY)) {
                    if (g.isVampire(v) && !g.card(v).locked && CardPlays.meetsRequirements(g, seat, p, mode, v)
                            && CardPlays.bloodCost(g, p, i, v) <= g.card(v).counters) {
                        out.add(Question.Option.of("oath:" + c + ":" + i + ":" + v,
                                g.name(v) + " plays " + g.name(c) + ": " + g.name(stolen) + " is burned instead"));
                    }
                }
            }
        }
        return out;
    }

    @Override
    protected Step step(Game g) {
        if (done) {
            return DONE;
        }
        List<Question.Option> options = new java.util.ArrayList<>();
        int c = g.isVampire(vampire) ? card(g, seat) : -1;
        if (c >= 0) {
            options.add(Question.Option.of("keep:" + c, "play " + g.name(c) + ": keep " + g.name(vampire)));
        }
        options.addAll(oaths(g, seat, vampire));
        if (options.isEmpty() || !Game.inPlay(g.card(vampire).zone)) {
            done = true;
            Prims.exec(g, change, env, source);
            return AGAIN;
        }
        options.add(Question.Option.pass("pass"));
        return ask(new Question(seat, "card.keeps_control", "control of " + g.name(vampire) + " is about to change",
                options, false));
    }

    @Override
    protected void answer(Game g, Question q, Question.Option chosen) {
        done = true;
        if (chosen.pass()) {
            Prims.exec(g, change, env, source);
            return;
        }
        if (chosen.id().startsWith("oath:")) {
            String[] f = chosen.id().split(":");
            int card = Integer.parseInt(f[1]);
            int mode = Integer.parseInt(f[2]);
            int v = Integer.parseInt(f[3]);
            int blood = CardPlays.bloodCost(g, g.program(card), mode, v);
            g.card(v).counters -= blood;
            g.log(g.name(v) + " plays " + g.name(card) + (blood > 0 ? ", burning " + blood + " blood" : ""));
            g.putOn(card, vampire);
            g.replacePlayed(seat, card, v, null, Map.of());
            Prims.exec(g, change, env, source); // the steal now burns the minion instead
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
