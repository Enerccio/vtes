package com.github.enerccio.vtes.engine;

import java.util.ArrayList;
import java.util.List;

/**
 * An action (Rulebook pp. 25-26). Announce: lock the acting minion. Then the block states: A (no block attempt; each
 * eligible Methuselah declares a block or passes, and a pass is final for the action), B (a block attempt: stealth
 * against intercept, each side adding only when needed), C (blocks declined by all). Then resolution, or, if blocked,
 * the blocker locks and combat begins.
 * <p>
 * Directed actions can be blocked only by the target; undirected ones by the prey, then the predator (p. 25). A bleed
 * burns the target's pool by the bleed amount; a bleed of 1 or more is successful and gives the acting minion's
 * controller the Edge (p. 20). A hunt has +1 stealth and gains 1 blood (p. 21).
 * <p>
 * Not yet: reactions in states A and C, target changes (back to state A with the passes cleared), action cards.
 */
final class ActionTask extends Task {

    private enum State { ANNOUNCE, A_ACTING, A_BLOCKERS, B, C_ACTING, RESOLVE, BLOCKED, END }

    private final int acting;
    private final String kind;
    private final int target;
    private State state = State.ANNOUNCE;
    /** Methuselahs who declined to block: final for the rest of the action (p. 25). */
    private List<Integer> passed = List.of();

    ActionTask(int acting, String kind, int target) {
        this.acting = acting;
        this.kind = kind;
        this.target = target;
    }

    @Override
    protected Step step(Game g) {
        ActionState a = g.action;
        switch (state) {
            case ANNOUNCE -> {
                a = g.startAction(acting, kind, target);
                g.lock(acting);
                if (kind.equals("bleed")) {
                    g.card(acting).bledTurn = g.turnNumber;
                }
                g.log(g.name(acting) + (kind.equals("bleed") ? " bleeds " + g.seatName(target) : " hunts"));
                state = State.A_ACTING;
                return AGAIN;
            }
            case A_ACTING, C_ACTING -> {
                CardPlays.Window w = state == State.A_ACTING ? CardPlays.Window.ACTING : CardPlays.Window.BLOCKS_DECLINED;
                List<CardPlays.Play> plays = CardPlays.legal(g, a.actingSeat, w);
                if (plays.isEmpty()) {
                    state = state == State.A_ACTING ? State.A_BLOCKERS : State.RESOLVE;
                    return AGAIN;
                }
                List<Question.Option> options = new ArrayList<>(CardPlays.options(g, plays));
                options.add(Question.Option.pass("pass"));
                return ask(new Question(a.actingSeat, "action.modifiers", "Play action modifiers", options, false));
            }
            case A_BLOCKERS -> {
                for (int m : eligible(g, a)) {
                    if (passed.contains(m)) {
                        continue;
                    }
                    List<Question.Option> options = new ArrayList<>();
                    for (int b : g.readyUnlocked(m)) {
                        options.add(Question.Option.of("block:" + b, g.name(b) + " blocks"));
                    }
                    if (options.isEmpty()) {
                        passed = append(passed, m);
                        continue;
                    }
                    options.add(Question.Option.pass("no block"));
                    return ask(new Question(m, "action.block", g.name(acting) + " " + kind + "s", options, false));
                }
                state = State.C_ACTING;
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
                resolve(g, a);
                state = State.END;
                return AGAIN;
            }
            case BLOCKED -> {
                state = State.END;
                g.lock(a.blocker);
                g.push(new CombatTask(acting, a.blocker));
                return AGAIN;
            }
            case END -> {
                g.endAction();
                return DONE;
            }
        }
        throw new IllegalStateException(state.toString());
    }

    @Override
    protected void answer(Game g, Question q, Question.Option chosen) {
        ActionState a = g.action;
        if (chosen.id().startsWith("play:")) {
            CardPlays.execute(g, q.seat(), CardPlays.Play.parse(chosen.id()));
            return;
        }
        switch (state) {
            case A_ACTING -> state = State.A_BLOCKERS;
            case C_ACTING -> state = State.RESOLVE;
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
            state = State.A_ACTING;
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

    private void resolve(Game g, ActionState a) {
        a.resolved = true;
        switch (kind) {
            case "bleed" -> {
                int amount = Math.max(0, g.bleedAmount(acting));
                g.log(g.name(acting) + " bleeds " + g.seatName(a.target) + " for " + amount);
                if (amount >= 1) {
                    a.bleedSuccessful = true;
                    g.giveEdge(a.actingSeat);
                }
                g.burnPool(a.target, amount);
            }
            case "hunt" -> {
                g.gainBlood(acting, 1);
                g.log(g.name(acting) + " hunts");
            }
            default -> throw new IllegalStateException(kind);
        }
    }

    private static List<Integer> append(List<Integer> list, int x) {
        List<Integer> out = new ArrayList<>(list);
        out.add(x);
        return List.copyOf(out);
    }
}
