package com.github.enerccio.vtes.engine;

import com.github.enerccio.vtes.cards.CardType;
import com.github.enerccio.vtes.dsl.ir.Ir;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Playing a card that is not an action: an action modifier, a reaction, a master card. Its targets are chosen as it is
 * played; then its "as played" window, where it may be cancelled (p. 16); then its costs are paid (blood by the minion,
 * pool by the Methuselah, Rulebook p. 8, less what the paying_cost window takes off), it is replaced from the library,
 * its {@code cost} block runs, then its effect. A card that ends up nowhere goes to its owner's ash heap; a master card
 * with nothing to do but stay (a location) stays in play (p. 9).
 * <p>
 * A cancelled card has no effect but still counts as played (p. 16, G00058): the same minion can't play it again this
 * action, limits it is under are used, an out-of-turn master still takes a master phase action; its cost is paid
 * unless the cancel says otherwise, and it is replaced at once, its "do not replace until" cancelled too (LSJ 20080630).
 */
final class PlayTask extends Task {

    private enum State { TARGETS, PLAYED, WINDOW, COST, EFFECT, END }

    private final int seat;

    /** The card left the hand and is replaced only after its "as played" window and its cost (the hand rule waits). */
    boolean replacementOwed(int s) {
        return s == seat && (state == State.WINDOW || state == State.COST) && !cancelled;
    }
    private final CardPlays.Play play;
    private State state = State.TARGETS;
    private boolean cancelled;
    private int targetIndex;
    private Map<String, Object> env;
    /** "+1 blood or pool" on a card by tag (Lord Aaron): -1 not yet asked; paid in blood when chosen. */
    private int surcharge = -1;
    private boolean surchargeInBlood;

    PlayTask(Game g, int seat, CardPlays.Play play) {
        CardPlays.useTitleGrant(g, seat, play);
        this.seat = seat;
        this.play = play;
        this.env = Map.copyOf(CardPlays.env(g, seat, play));
    }

    /** The card played. */
    int card() {
        return play.card();
    }

    private Ir.ModeProgram mode(Game g) {
        return g.program(play.card()).modes().get(play.mode());
    }

    @Override
    protected Step step(Game g) {
        Ir.CardProgram program = g.program(play.card()).as(play.mode());
        Ir.Play p = mode(g).play();
        switch (state) {
            case TARGETS -> {
                if (targetIndex >= p.targets().size()) {
                    state = State.PLAYED;
                    return AGAIN;
                }
                Ir.Target t = p.targets().get(targetIndex);
                List<Question.Option> options = new ArrayList<>();
                List<Object> found = new ArrayList<>(Choices.candidates(g, t.name(), t.type(), t.zone(), t.where(), env));
                Prims.onlyBlocker(g, play.card(), p.effect(), t.name(), found);
                for (Object o : found) {
                    Map<String, Object> e = new HashMap<>(env);
                    e.put(t.name(), o);
                    if (Abilities.exists(g, p.targets(), targetIndex + 1, e, x -> CardPlays.affordable(g, program, seat, x))) {
                        options.add(Question.Option.of(Choices.id(o), Choices.label(g, o, seat)));
                    }
                }
                return ask(new Question(seat, "play.target", program.name() + ": choose " + t.name(), options, false));
            }
            case PLAYED -> {
                // played: it counts as played from now on, cancelled or not (p. 16, G00058)
                g.log(g.seatName(seat) + ": " + CardPlays.label(g, play));
                Abilities.recordUse(g, p.limits(), env, -program.id(), play.mode(), seat);
                if (play.minion() >= 0 && g.combat != null && !g.isVampire(play.minion())) {
                    g.card(play.minion()).asVampireCombat = g.combat.id; // once each combat (Ghouled)
                }
                if (play.minion() >= 0 && !g.isVampire(play.minion()) && !program.traits().disciplines().isEmpty()) {
                    g.card(play.minion()).asVampireTurn = g.turnNumber; // once each turn (Ananasi Vampirephile)
                }
                if (g.combat != null) {
                    g.combat.playedNames.add(program.name());
                    if (play.minion() >= 0) { // by whom, this round (The Oath: "gains blood from a Taste of Vitae")
                        g.combat.playedNames.add(program.name() + "#" + play.minion() + "#" + g.combat.round);
                    }
                }
                if (play.minion() >= 0 && g.action != null) {
                    // a card used from an Inscription is not played normally: the vampire may still play its own copy
                    // (ANK 20180627-1)
                    if (g.card(play.card()).inscribedBy < 0 && g.inscriptionBearer(play.card()) < 0) {
                        g.action.played.add(play.minion() + ":" + program.id());
                    }
                    g.action.useDisciplines(play.minion(), program, play.mode());
                    if (CardRegistry.is(program, CardType.ACTION_MODIFIER) && g.isVampire(play.minion()) && !program.modes().isEmpty()) {
                        for (var d : program.modes().get(Math.min(play.mode(), program.modes().size() - 1)).selector().disciplines()) {
                            g.action.modifierDisciplines.add(d.discipline().name());
                        }
                    }
                }
                if (g.action != null) {
                    // a card of both kinds (Sense the Sin) is a reaction when the acting Methuselah's opponents play it
                    boolean modifier = CardRegistry.is(program, CardType.ACTION_MODIFIER);
                    boolean reaction = CardRegistry.is(program, CardType.REACTION) && (!modifier || seat != g.action.actingSeat);
                    g.action.play(new ActionState.Played(play.card(), seat, play.minion(), reaction
                            ? "reaction" : modifier ? "modifier"
                            : CardRegistry.is(program, CardType.COMBAT) ? "combat" : "card"));
                }
                if (CardRegistry.is(program, CardType.EVENT)) {
                    List<String> ev = new ArrayList<>(g.eventsPlayed);
                    ev.add(program.name());
                    g.eventsPlayed = List.copyOf(ev);
                } else if (master(g) && (seat != g.turnPlayer || g.phase != Phase.MASTER && program.tags().contains("out_of_turn"))) {
                    // an out-of-turn master: one between your turns, a master phase action of your next one (p. 9); one
                    // played on your own turn as its text allows counts the same way (ENGINE-CONV-030; in your influence
                    // phase, Proxy Kissed: PIB 20150524)
                    g.player(seat).outOfTurnPlayed = true;
                    g.player(seat).masterDebt++;
                }
                if (master(g) && g.card(play.card()).zone == Zone.HAND && g.phase == Phase.MASTER && seat == g.turnPlayer) {
                    g.player(seat).masterFromHandTurn = g.turnNumber; // Winchester Mansion
                }
                g.card(play.card()).mode = play.mode();
                g.move(play.card(), Zone.SET_ASIDE, seat);
                state = State.WINDOW;
                List<Integer> targets = new ArrayList<>();
                for (Object o : env.values()) {
                    if (o instanceof Eval.CardRef r && r.iid() != play.card() && r.iid() != play.minion()) {
                        targets.add(r.iid());
                    }
                }
                g.push(new AsPlayedTask(play.card(), play.minion(), seat, targets));
                return AGAIN;
            }
            case WINDOW -> {
                Game.AsPlayed f = g.lastAsPlayed;
                if (!(f != null && f.card() == play.card() && f.cancelled()) && play.minion() >= 0) {
                    CardPlays.useGrant(g, program, play.mode(), play.minion());
                }
                if (f != null && f.card() == play.card() && f.cancelled()) {
                    // no effect; the cost paid unless the cancel says not; replaced now (G00058, LSJ 20080630)
                    if (f.costPaid()) {
                        if (play.minion() >= 0) {
                            CardInstance m = g.card(play.minion());
                            m.counters -= Math.min(m.counters, CardPlays.bloodCost(g, program, play.mode(), play.minion(), play.x()));
                            Imbued.pay(g, program, play.minion(), play.x());
                        }
                        int pool = CardPlays.poolCost(g, program, seat, env);
                        if (pool > 0) {
                            g.payPool(seat, pool, g.name(play.card()));
                        }
                    }
                    g.move(play.card(), Zone.ASH_HEAP, g.card(play.card()).owner);
                    g.replacingCancelled = true;
                    try {
                        g.replacePlayed(seat, play.card(), play.minion(), null, env);
                    } finally {
                        g.replacingCancelled = false;
                    }
                    g.raise("card_played", -1, play.card(), Map.of("played", new Eval.CardRef(play.card())));
                    cancelled = true;
                    state = State.END;
                    return AGAIN;
                }
                state = State.COST;
                int blood = play.minion() >= 0 ? CardPlays.bloodCost(g, program, play.mode(), play.minion(), play.x()) : 0;
                g.reducedPool = 0;
                g.reducedBlood = 0;
                g.push(new CostWindow(seat, play.card(), blood, CardPlays.poolCost(g, program, seat, env), play.minion()));
                return AGAIN;
            }
            case COST -> {
                if (surcharge < 0) {
                    // "frenzy cards played on Aaron cost +1 blood or pool": the Methuselah playing it chooses (LSJ 20060831)
                    surcharge = play.minion() >= 0 ? Statics.tagTargetingCost(g, program, CardPlays.targets(env)) : 0;
                    int bloodDue = play.minion() >= 0
                            ? CardPlays.bloodCost(g, program, play.mode(), play.minion(), play.x()) - g.reducedBlood : 0;
                    if (surcharge > 0 && g.card(play.minion()).counters >= Math.max(0, bloodDue) + surcharge) {
                        return ask(new Question(seat, "play.surcharge", program.name() + ": the additional cost", List.of(
                                Question.Option.of("pool", "pay " + surcharge + " pool"),
                                Question.Option.of("blood", "burn " + surcharge + " blood from " + g.name(play.minion()))), false));
                    }
                }
                if (surchargeInBlood) {
                    g.reducedPool += surcharge;
                }
                if (play.minion() >= 0) {
                    CardInstance m = g.card(play.minion());
                    int blood = CardPlays.bloodCost(g, program, play.mode(), play.minion(), play.x()) - g.reducedBlood
                            + (surchargeInBlood ? surcharge : 0);
                    int spent = Math.min(m.counters, Math.max(0, blood));
                    m.counters -= spent;
                    CardPlays.spentBlood(g, program, play.mode(), play.minion(), spent);
                    Imbued.pay(g, program, play.minion(), play.x());
                }
                int pool = Math.max(0, CardPlays.poolCost(g, program, seat, env) - g.reducedPool);
                g.reducedPool = 0;
                g.reducedBlood = 0;
                // "do not replace until your next discard phase": the hand is short until then (p. 16)
                boolean replaceNow = p.replaceUntil() == null;
                if (!replaceNow) {
                    g.replace(seat, play.card(), g.actingIf(play.minion()), p.replaceUntil(), env);
                }
                g.raise("card_played", -1, play.card(), Map.of("played", new Eval.CardRef(play.card())));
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
                    g.payPool(seat, pool, g.name(play.card()));
                }
                if (!CardPlays.empty(p.cost())) {
                    g.push(new EffectTask(p.cost(), env, seat, play.card(), true));
                }
                if (replaceNow) {
                    g.replacePlayed(seat, play.card(), play.minion(), null, env); // first, before its cost block
                }
                return AGAIN;
            }
            case EFFECT -> {
                state = State.END;
                g.push(new EffectTask(p.effect(), env, seat, play.card()));
                return AGAIN;
            }
            case END -> {
                if (cancelled) {
                    return DONE;
                }
                g.raise("card_resolved", -1, play.card(), Map.of("played", new Eval.CardRef(play.card())));
                if (master(g)) {
                    g.endBatch();
                }
                CardInstance c = g.card(play.card());
                Map<String, Object> bindings = new HashMap<>(env);
                bindings.keySet().removeAll(List.of("you", "self", "this", "action", "$limited"));
                c.bindings = Map.copyOf(bindings);
                if (c.zone == Zone.SET_ASIDE) {
                    Ir.ModeProgram m = mode(g);
                    // an event is put in play (p. 13); a master card with nothing left to do but stay stays (p. 9)
                    boolean stays = CardRegistry.is(program, CardType.EVENT) || CardRegistry.is(program, CardType.MASTER)
                            && (program.tags().contains("location") || !m.abilities().isEmpty() || !m.statics().isEmpty()
                            || !m.triggers().isEmpty());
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
        if (state == State.COST) {
            surchargeInBlood = chosen.id().equals("blood");
            return;
        }
        Ir.Target t = mode(g).play().targets().get(targetIndex);
        Map<String, Object> e = new HashMap<>(env);
        e.put(t.name(), Choices.parse(chosen.id()));
        env = Map.copyOf(e);
        targetIndex++;
    }
}
