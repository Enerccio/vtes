package com.github.enerccio.vtes.engine;

import com.github.enerccio.vtes.cards.CardType;
import com.github.enerccio.vtes.dsl.ir.Ir;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * An action (Rulebook pp. 25-26). Announce: choose the action card's targets, lock the acting minion, set the card
 * aside and replace it. Then the block states: A (no block attempt: cards under sequencing, then each eligible
 * Methuselah declares a block or passes, a pass being final for the action unless the target changes), B (a block
 * attempt: stealth against intercept, each side adding only when needed), C (blocks declined by all: cards under
 * sequencing). Then resolution: the action card's cost is paid and its effect runs; or, if blocked, the card is burned,
 * the blocker locks and combat begins.
 * <p>
 * Sequencing (p. 8): the acting Methuselah first; then the target of a directed action, or the prey then the predator
 * of an undirected one; then the others clockwise; any card played gives the impulse back to the acting Methuselah.
 * Directed actions can be blocked only by the target; undirected ones by the prey, then the predator (p. 25). A bleed
 * burns the target's pool by the bleed amount; 1 or more is a successful bleed, giving the Edge (p. 20). Hunt (+1
 * stealth, +1 blood, p. 21) and equip (+1 stealth, the card goes on the minion, p. 21).
 */
final class ActionTask extends Task {

    private enum State { TARGETS, ANNOUNCE, A_IMPULSE, A_BLOCKERS, B, C_IMPULSE, RESOLVE, BLOCKED, END }

    private final int acting;
    private final String kind;
    private final int target;
    /** The action card, -1 for a basic action. */
    private final int card;
    private final int mode;
    private State state;
    private Map<String, Object> env = Map.of();
    private int targetIndex;
    /** Methuselahs who declined to block: final for the rest of the action unless the target changes (p. 25). */
    private List<Integer> passed = List.of();
    /** Index into the sequencing order of who has the impulse. */
    private int impulse;

    /** A basic action: bleed (target: the prey) or hunt. */
    ActionTask(int acting, String kind, int target) {
        this(acting, kind, target, -1, 0);
    }

    ActionTask(int acting, String kind, int target, int card, int mode) {
        this.acting = acting;
        this.kind = kind;
        this.target = target;
        this.card = card;
        this.mode = mode;
        this.state = card >= 0 ? State.TARGETS : State.ANNOUNCE;
    }

    private Ir.Play play(Game g) {
        return g.program(card).modes().get(mode).play();
    }

    /** The action card's targets, plus "directed at m" (Kindred Spirits). */
    private List<Ir.Target> targets(Game g) {
        Ir.Play p = play(g);
        if (p == null) {
            return List.of();
        }
        List<Ir.Target> out = new ArrayList<>(p.targets());
        if (p.act() != null && p.act().at() != null) {
            out.add(p.act().at());
        }
        return out;
    }

    @Override
    protected Step step(Game g) {
        ActionState a = g.action;
        if (a != null && a.retargeted) {
            a.retargeted = false;
            passed = List.of();
            impulse = 0;
            state = State.A_IMPULSE;
        }
        switch (state) {
            case TARGETS -> {
                List<Ir.Target> ts = targets(g);
                if (targetIndex >= ts.size()) {
                    state = State.ANNOUNCE;
                    return AGAIN;
                }
                if (targetIndex == 0) {
                    env = Map.copyOf(baseEnv(g));
                }
                Ir.Target t = ts.get(targetIndex);
                List<Question.Option> options = new ArrayList<>();
                for (Object o : Choices.candidates(g, t.name(), t.type(), t.zone(), t.where(), env)) {
                    Map<String, Object> e = new HashMap<>(env);
                    e.put(t.name(), o);
                    if (Choices.targetsExist(g, ts, targetIndex + 1, e)) {
                        options.add(Question.Option.of(Choices.id(o), Choices.label(g, o)));
                    }
                }
                return ask(new Question(g.controller(acting), "action.target", g.name(card) + ": choose " + t.name(),
                        options, false));
            }
            case ANNOUNCE -> {
                int seat = g.controller(acting);
                int at = target;
                if (card >= 0 && play(g) != null && play(g).act() != null && play(g).act().at() != null) {
                    at = ((Eval.Meth) env.get(play(g).act().at().name())).seat();
                }
                a = g.startAction(acting, kind, at);
                g.lock(acting);
                if (kind.equals("bleed")) {
                    g.card(acting).bledTurn = g.turnNumber;
                }
                state = State.A_IMPULSE;
                if (card >= 0) {
                    // played face up and set aside until the action resolves (p. 25); hidden targets stay unnamed
                    g.log(g.name(acting) + " takes an action with " + g.name(card) + (at >= 0 ? " at " + g.seatName(at) : ""));
                    g.move(card, Zone.SET_ASIDE, seat);
                    g.draw(seat);
                    if (env.isEmpty()) {
                        env = Map.copyOf(baseEnv(g));
                    }
                    Map<String, Object> e = new HashMap<>(env);
                    e.put("action", new Eval.ActionRef());
                    env = Map.copyOf(e);
                    Ir.Act act = play(g) == null ? null : play(g).act();
                    if (act != null && !CardPlays.empty(act.modifiers())) {
                        g.push(new EffectTask(act.modifiers(), env, seat, card));
                    }
                } else {
                    g.log(g.name(acting) + (kind.equals("bleed") ? " bleeds " + g.seatName(at) : " " + kind + "s"));
                }
                return AGAIN;
            }
            case A_IMPULSE, C_IMPULSE -> {
                List<Integer> order = order(g, a);
                while (impulse < order.size()) {
                    int seat = order.get(impulse);
                    CardPlays.Window w = impulse == 0
                            ? (state == State.A_IMPULSE ? CardPlays.Window.ACTING : CardPlays.Window.BLOCKS_DECLINED)
                            : (state == State.A_IMPULSE ? CardPlays.Window.REACT : CardPlays.Window.REACT_DECLINED);
                    List<CardPlays.Play> plays = CardPlays.legal(g, seat, w);
                    if (!plays.isEmpty()) {
                        List<Question.Option> options = new ArrayList<>(CardPlays.options(g, plays));
                        options.add(Question.Option.pass("pass"));
                        String kindName = impulse == 0 ? "action.modifiers" : "action.reactions";
                        return ask(new Question(seat, kindName, "Play cards during the action", options, false));
                    }
                    impulse++;
                }
                impulse = 0;
                state = state == State.A_IMPULSE ? State.A_BLOCKERS : State.RESOLVE;
                return AGAIN;
            }
            case A_BLOCKERS -> {
                for (int m : eligible(g, a)) {
                    if (passed.contains(m)) {
                        continue;
                    }
                    List<Question.Option> options = new ArrayList<>();
                    for (int b : g.readyUnlocked(m)) {
                        if (!Statics.cannotBlock(g, b)) {
                            options.add(Question.Option.of("block:" + b, g.name(b) + " blocks"));
                        }
                    }
                    if (options.isEmpty()) {
                        passed = append(passed, m);
                        continue;
                    }
                    options.add(Question.Option.pass("no block"));
                    return ask(new Question(m, "action.block", g.name(acting) + " " + kind + "s", options, false));
                }
                state = State.C_IMPULSE;
                impulse = 0;
                return AGAIN;
            }
            case B -> {
                boolean wouldBlock = g.intercept(a.blocker) >= g.stealth(acting);
                int seat = wouldBlock ? a.actingSeat : g.controller(a.blocker);
                List<CardPlays.Play> plays = CardPlays.legal(g, seat,
                        wouldBlock ? CardPlays.Window.STEALTH : CardPlays.Window.INTERCEPT);
                if (plays.isEmpty()) {
                    resolveBlock(g, a, wouldBlock);
                    return AGAIN;
                }
                List<Question.Option> options = new ArrayList<>(CardPlays.options(g, plays));
                options.add(Question.Option.pass("pass"));
                String prompt = g.name(a.blocker) + " blocks " + g.name(acting) + ": stealth " + g.stealth(acting)
                        + ", intercept " + g.intercept(a.blocker);
                return ask(new Question(seat, wouldBlock ? "block.stealth" : "block.intercept", prompt, options, false));
            }
            case RESOLVE -> {
                state = State.END;
                resolve(g, a);
                return AGAIN;
            }
            case BLOCKED -> {
                state = State.END;
                if (card >= 0) {
                    g.burn(card); // a blocked action's card is burned (p. 26)
                }
                g.lock(a.blocker);
                g.push(new CombatTask(acting, a.blocker));
                return AGAIN;
            }
            case END -> {
                if (card >= 0 && g.card(card).zone == Zone.SET_ASIDE) {
                    g.move(card, Zone.ASH_HEAP, g.card(card).owner);
                }
                g.endAction();
                return DONE;
            }
        }
        throw new IllegalStateException(state.toString());
    }

    private Map<String, Object> baseEnv(Game g) {
        Map<String, Object> e = new HashMap<>();
        e.put("this", new Eval.CardRef(acting));
        e.put("you", new Eval.Meth(g.controller(acting)));
        e.put("self", new Eval.CardRef(card));
        return e;
    }

    @Override
    protected void answer(Game g, Question q, Question.Option chosen) {
        ActionState a = g.action;
        if (state == State.TARGETS) {
            Map<String, Object> e = new HashMap<>(env);
            e.put(targets(g).get(targetIndex).name(), Choices.parse(chosen.id()));
            env = Map.copyOf(e);
            targetIndex++;
            return;
        }
        if (chosen.id().startsWith("play:")) {
            impulse = 0; // a card played gives the impulse back to the acting Methuselah (p. 8)
            g.push(new PlayTask(g, q.seat(), CardPlays.Play.parse(chosen.id())));
            return;
        }
        switch (state) {
            case A_IMPULSE, C_IMPULSE -> impulse++;
            case A_BLOCKERS -> {
                if (chosen.pass()) {
                    passed = append(passed, q.seat());
                } else {
                    a.blocker = Integer.parseInt(chosen.id().split(":")[1]);
                    g.log(g.name(a.blocker) + " attempts to block");
                    state = State.B;
                }
            }
            case B -> resolveBlock(g, a, q.kind().equals("block.stealth"));
            default -> throw new IllegalStateException(state.toString());
        }
    }

    /** Everyone passed in state B: blocked if the blocker's intercept is at least the stealth (p. 26). */
    private void resolveBlock(Game g, ActionState a, boolean blocked) {
        if (blocked) {
            a.blocked = true;
            g.log(g.name(acting) + " is blocked by " + g.name(a.blocker));
            state = State.BLOCKED;
        } else {
            g.log(g.name(a.blocker) + " fails to block");
            a.blocker = -1;
            impulse = 0;
            state = State.A_IMPULSE;
        }
    }

    /** The Methuselahs who may block, in order (p. 25). */
    private static List<Integer> eligible(Game g, ActionState a) {
        if (a.directed()) {
            return List.of(a.target);
        }
        List<Integer> out = new ArrayList<>();
        int prey = g.prey(a.actingSeat);
        int predator = g.predator(a.actingSeat);
        if (prey >= 0) {
            out.add(prey);
        }
        if (predator >= 0 && predator != prey) {
            out.add(predator);
        }
        return out;
    }

    /** Sequencing order (p. 8): acting, then the target or prey and predator, then the rest clockwise. */
    private static List<Integer> order(Game g, ActionState a) {
        List<Integer> out = new ArrayList<>();
        out.add(a.actingSeat);
        for (int s : eligible(g, a)) {
            if (!out.contains(s)) {
                out.add(s);
            }
        }
        int n = g.players.size();
        for (int i = 1; i < n; i++) {
            int s = (a.actingSeat + i) % n;
            if (!g.players.get(s).ousted && !out.contains(s)) {
                out.add(s);
            }
        }
        return out;
    }

    private void resolve(Game g, ActionState a) {
        a.resolved = true;
        int seat = a.actingSeat;
        if (card >= 0) {
            // the action's cost is paid when it succeeds (p. 25)
            Ir.CardProgram program = g.program(card);
            CardInstance m = g.card(acting);
            m.counters -= Math.min(m.counters, CardPlays.bloodCost(program));
            int pool = CardPlays.poolCost(program);
            if (pool > 0) {
                g.burnPool(seat, pool);
            }
        }
        switch (kind) {
            case "bleed" -> {
                int amount = Math.max(0, g.bleedAmount(acting));
                g.log(g.name(acting) + " bleeds " + g.seatName(a.target) + " for " + amount);
                if (amount >= 1) {
                    a.bleedSuccessful = true;
                    g.giveEdge(seat);
                }
                g.burnPool(a.target, amount);
            }
            case "hunt" -> {
                g.gainBlood(acting, 1);
                g.log(g.name(acting) + " hunts");
            }
            case "equip" -> {
                g.putOn(card, acting);
                g.log(g.name(acting) + " equips with " + g.name(card));
            }
            default -> g.log(g.name(acting) + "'s action succeeds");
        }
        if (card >= 0 && !g.over && !CardRegistry.is(g.program(card), CardType.EQUIPMENT)) {
            Ir.Play p = play(g);
            if (p != null && !CardPlays.empty(p.effect())) {
                g.push(new EffectTask(p.effect(), env, seat, card));
            }
        }
    }

    private static List<Integer> append(List<Integer> list, int x) {
        List<Integer> out = new ArrayList<>(list);
        out.add(x);
        return List.copyOf(out);
    }
}
