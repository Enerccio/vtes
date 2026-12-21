package com.github.enerccio.vtes.engine;

import com.github.enerccio.vtes.dsl.ir.Ir;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Using an ability of a card in play (not an action): choose its targets (only those its limits still allow), count the
 * use, pay its {@code cost} block, then run its effect.
 */
final class AbilityTask extends Task {

    private enum State { TARGETS, PAY, EFFECT, END }

    private final int seat;
    private final Abilities.Use use;
    private State state = State.TARGETS;
    private int targetIndex;
    private Map<String, Object> env;

    AbilityTask(Game g, int seat, Abilities.Use use) {
        this.seat = seat;
        this.use = use;
        Map<String, Object> e = new java.util.HashMap<>(Abilities.env(g, use));
        e.put("user", new Eval.Meth(seat));
        // "+1 bleed (limited)" given by a card in play's ability (Donate)
        if (g.program(use.card()).tags().contains("limited")) {
            e.put("$limited", true);
        }
        this.env = Map.copyOf(e);
    }

    private Ir.Play play(Game g) {
        return Abilities.ability(g, use.card(), use.index()).play();
    }

    @Override
    protected Step step(Game g) {
        Ir.Play p = play(g);
        switch (state) {
            case TARGETS -> {
                if (targetIndex >= p.targets().size()) {
                    state = State.PAY;
                    return AGAIN;
                }
                Ir.Target t = p.targets().get(targetIndex);
                List<Question.Option> options = new ArrayList<>();
                for (Object o : Choices.candidates(g, t.name(), t.type(), t.zone(), t.where(), env)) {
                    Map<String, Object> e = new HashMap<>(env);
                    e.put(t.name(), o);
                    if (Abilities.exists(g, p.targets(), targetIndex + 1, e,
                            x -> Abilities.limitsOk(g, p.limits(), x, use.card(), use.index(), seat))) {
                        options.add(Question.Option.of(Choices.id(o), Choices.label(g, o, seat)));
                    }
                }
                return ask(new Question(seat, "ability.target", g.name(use.card()) + ": choose " + t.name(), options, false));
            }
            case PAY -> {
                g.log(g.seatName(seat) + ": " + Abilities.label(g, use));
                Abilities.recordUse(g, p.limits(), env, use.card(), use.index(), seat);
                state = State.EFFECT;
                if (!CardPlays.empty(p.cost())) {
                    g.push(new EffectTask(p.cost(), env, seat, use.card(), true));
                }
                return AGAIN;
            }
            case EFFECT -> {
                state = State.END;
                g.push(new EffectTask(p.effect(), env, seat, use.card()));
                return AGAIN;
            }
            case END -> {
                return DONE;
            }
        }
        throw new IllegalStateException(state.toString());
    }

    @Override
    protected void answer(Game g, Question q, Question.Option chosen) {
        Ir.Target t = play(g).targets().get(targetIndex);
        Map<String, Object> e = new HashMap<>(env);
        e.put(t.name(), Choices.parse(chosen.id()));
        env = Map.copyOf(e);
        targetIndex++;
    }
}
