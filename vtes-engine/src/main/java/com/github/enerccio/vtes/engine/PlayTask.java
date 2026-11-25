package com.github.enerccio.vtes.engine;

import com.github.enerccio.vtes.cards.CardType;
import com.github.enerccio.vtes.dsl.ir.Ir;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Playing a card that is not an action: an action modifier, a reaction, a master card. Its targets are chosen as it is
 * played; then its costs are paid (blood by the minion, pool by the Methuselah, Rulebook p. 8), it is replaced from
 * the library, its {@code cost} block runs, then its effect. A card that ends up nowhere goes to its owner's ash heap;
 * a master card with nothing to do but stay (a location) stays in play (p. 9).
 */
final class PlayTask extends Task {

    private enum State { TARGETS, PAY, EFFECT, END }

    private final int seat;
    private final CardPlays.Play play;
    private State state = State.TARGETS;
    private int targetIndex;
    private Map<String, Object> env;

    PlayTask(Game g, int seat, CardPlays.Play play) {
        this.seat = seat;
        this.play = play;
        this.env = Map.copyOf(CardPlays.env(g, seat, play));
    }

    private Ir.ModeProgram mode(Game g) {
        return g.program(play.card()).modes().get(play.mode());
    }

    @Override
    protected Step step(Game g) {
        Ir.CardProgram program = g.program(play.card());
        Ir.Play p = mode(g).play();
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
                    if (Abilities.exists(g, p.targets(), targetIndex + 1, e, x -> CardPlays.affordable(g, program, seat, x))) {
                        options.add(Question.Option.of(Choices.id(o), Choices.label(g, o)));
                    }
                }
                return ask(new Question(seat, "play.target", program.name() + ": choose " + t.name(), options, false));
            }
            case PAY -> {
                g.log(g.seatName(seat) + ": " + CardPlays.label(g, play));
                Abilities.recordUse(g, p.limits(), env, -program.id(), play.mode(), seat);
                if (play.minion() >= 0) {
                    CardInstance m = g.card(play.minion());
                    m.counters -= CardPlays.bloodCost(program);
                    if (g.action != null) {
                        g.action.played.add(play.minion() + ":" + program.id());
                    }
                }
                int pool = CardPlays.poolCost(g, program, seat, env);
                g.card(play.card()).mode = play.mode();
                g.move(play.card(), Zone.SET_ASIDE, seat);
                if (p.replaceUntil() == null) {
                    g.draw(seat);
                } else {
                    // "do not replace until your next discard phase": the hand is short until then (p. 16). When
                    // cancels come, this decision moves after the as-played window: a cancelled card loses the
                    // clause and is replaced normally, at once (G00058, LSJ 20080630, LSJ 20011023)
                    Ir.TimingUse u = p.replaceUntil();
                    int whose = u.args().isEmpty() || u.args().getFirst() == null ? seat : Prims.seatArg(g, u.args().getFirst(), env);
                    g.delayed.add(new Game.Delayed(seat, u.timing().name(), whose));
                }
                state = State.EFFECT;
                Map<String, Object> e = new HashMap<>(env);
                e.put("$limited", CardPlays.limited(program, mode(g)));
                env = Map.copyOf(e);
                if (master(g)) {
                    // a master card's cost is paid as its effect resolves: no oust in between (Villein, LSJ 20020620;
                    // ENGINE-CONV-020)
                    g.batch++;
                }
                if (pool > 0) {
                    g.burnPool(seat, pool);
                }
                if (!CardPlays.empty(p.cost())) {
                    g.push(new EffectTask(p.cost(), env, seat, play.card(), true));
                }
                return AGAIN;
            }
            case EFFECT -> {
                state = State.END;
                g.push(new EffectTask(p.effect(), env, seat, play.card()));
                return AGAIN;
            }
            case END -> {
                if (master(g)) {
                    g.endBatch();
                }
                CardInstance c = g.card(play.card());
                Map<String, Object> bindings = new HashMap<>(env);
                bindings.keySet().removeAll(List.of("you", "self", "this", "action", "$limited"));
                c.bindings = Map.copyOf(bindings);
                if (c.zone == Zone.SET_ASIDE) {
                    Ir.ModeProgram m = mode(g);
                    boolean stays = CardRegistry.is(program, CardType.MASTER)
                            && (program.tags().contains("location") || !m.abilities().isEmpty() || !m.statics().isEmpty());
                    if (stays) {
                        g.move(play.card(), Zone.IN_PLAY, seat);
                    } else {
                        g.move(play.card(), Zone.ASH_HEAP, c.owner);
                    }
                }
                return DONE;
            }
        }
        throw new IllegalStateException(state.toString());
    }

    private boolean master(Game g) {
        return CardRegistry.is(g.program(play.card()), CardType.MASTER);
    }

    @Override
    protected void answer(Game g, Question q, Question.Option chosen) {
        Ir.Target t = mode(g).play().targets().get(targetIndex);
        Map<String, Object> e = new HashMap<>(env);
        e.put(t.name(), Choices.parse(chosen.id()));
        env = Map.copyOf(e);
        targetIndex++;
    }
}
