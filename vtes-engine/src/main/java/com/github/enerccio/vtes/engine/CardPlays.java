package com.github.enerccio.vtes.engine;

import com.github.enerccio.vtes.cards.CardType;
import com.github.enerccio.vtes.cards.DisciplineLevel;
import com.github.enerccio.vtes.dsl.ir.Ir;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Which cards a Methuselah may play now, and in which mode with which minion. A card's whole program must be runnable
 * by the kernel ({@link Prims#check}); otherwise it is left out, never guessed.
 */
final class CardPlays {

    /**
     * Where the play happens (Rulebook pp. 25-26). ACTING / BLOCKS_DECLINED: the acting Methuselah's action modifiers in
     * state A / C; STEALTH: theirs during a block attempt; INTERCEPT: the blocker's reactions during a block attempt;
     * REACT / REACT_DECLINED: other Methuselahs' reactions in state A / C; MASTER: a master phase action; ANNOUNCED /
     * ANNOUNCED_REACT: cards played "as the action is announced", before any other (p. 24); POLLING: the polling step of
     * the referendum (p. 27); AFTER: after the action's resolution. In POLLING and AFTER the acting Methuselah plays
     * action modifiers with the acting minion and the others reactions (p. 28).
     */
    enum Window { ANNOUNCED, ANNOUNCED_REACT, ACTING, BLOCKS_DECLINED, STEALTH, INTERCEPT, REACT, REACT_DECLINED, POLLING, AFTER,
        BLOCKED, BLOCKED_REACT, MASTER }

    /** @param minion the minion playing it, -1 for a master card */
    record Play(int card, int mode, int minion) {
        String id() {
            return "play:" + card + ":" + mode + ":" + minion;
        }

        static Play parse(String id) {
            String[] p = id.split(":");
            return new Play(Integer.parseInt(p[1]), Integer.parseInt(p[2]), Integer.parseInt(p[3]));
        }
    }

    private CardPlays() {
    }

    static List<Question.Option> options(Game g, List<Play> plays) {
        List<Question.Option> out = new ArrayList<>();
        for (Play p : plays) {
            out.add(Question.Option.of(p.id(), label(g, p)));
        }
        return out;
    }

    static String label(Game g, Play p) {
        Ir.ModeProgram mode = g.program(p.card).modes().get(p.mode);
        String sel = String.join("", mode.selector().disciplines().stream().map(DisciplineLevel::toString).toList());
        if (mode.selector().label() != null) {
            sel = (sel.isEmpty() ? "" : sel + " ") + "\"" + mode.selector().label() + "\"";
        }
        return "play " + g.name(p.card) + (sel.isEmpty() ? "" : " " + sel) + (p.minion < 0 ? "" : " with " + g.name(p.minion));
    }

    static List<Play> legal(Game g, int seat, Window w) {
        ActionState a = g.action;
        List<Play> out = new ArrayList<>();
        List<Integer> minions = new ArrayList<>();
        CardType type;
        switch (w) {
            case POLLING, AFTER -> {
                ReferendumState r = g.referendum;
                if (a == null || (w == Window.POLLING ? r == null || r.resolved : !a.resolved)) {
                    return out;
                }
                if (w == Window.POLLING && !r.political) {
                    return out; // a blood hunt is not an action: no action modifiers or reactions (Rulebook p. 35)
                }
                if (a.actingSeat == seat) {
                    minions.add(a.acting);
                    type = CardType.ACTION_MODIFIER;
                } else {
                    minions.addAll(g.readyMinions(seat)); // the locked ones only for wakes and locked-only cards
                    type = CardType.REACTION;
                }
            }
            case ANNOUNCED, ACTING, BLOCKS_DECLINED, STEALTH, BLOCKED -> {
                if (a == null || a.actingSeat != seat) {
                    return out;
                }
                minions.add(a.acting);
                type = CardType.ACTION_MODIFIER;
            }
            case INTERCEPT -> {
                if (a == null || a.blocker < 0 || g.controller(a.blocker) != seat) {
                    return out;
                }
                minions.add(a.blocker);
                type = CardType.REACTION;
            }
            case ANNOUNCED_REACT, REACT, REACT_DECLINED, BLOCKED_REACT -> {
                // reactions: other Methuselahs' ready unlocked minions (Rulebook p. 25); woken ones as though
                // unlocked (glossary p. 44); locked ones for cards "only usable by a locked minion"
                if (a == null || a.actingSeat == seat) {
                    return out;
                }
                minions.addAll(g.readyMinions(seat));
                type = CardType.REACTION;
            }
            case MASTER -> {
                minions.add(-1);
                type = CardType.MASTER;
            }
            default -> throw new IllegalStateException(w.toString());
        }
        Set<String> seen = new HashSet<>();
        for (int c : g.player(seat).zone(Zone.HAND)) {
            Ir.CardProgram program = g.registry.find(g.card(c).cardId).orElse(null);
            if (program == null || !program.traits().types().contains(type)) {
                continue;
            }
            for (int i = 0; i < program.modes().size(); i++) {
                for (int m : minions) {
                    Play p = new Play(c, i, m);
                    // copies of a card in hand are the same play: offer one
                    if (!seen.add(program.id() + ":" + i + ":" + m)) {
                        continue;
                    }
                    try {
                        if (legal(g, seat, w, type, program, p)) {
                            out.add(p);
                        }
                    } catch (Unsupported e) {
                        // the kernel cannot run this mode yet: not offered
                    }
                }
            }
        }
        return out;
    }

    private static boolean legal(Game g, int seat, Window w, CardType type, Ir.CardProgram program, Play p) {
        ActionState a = g.action;
        Ir.ModeProgram mode = program.modes().get(p.mode);
        Ir.Play play = mode.play();
        checkRunnable(program, play);
        if (play.act() != null) {
            return false;
        }
        if (mode.selector().type() != null && mode.selector().type() != type) {
            return false;
        }
        if (type == CardType.MASTER && program.tags().contains("out_of_turn")) {
            return false;
        }
        if (!meetsRequirements(g, seat, program, mode, p.minion)) {
            return false;
        }
        if (type == CardType.REACTION && p.minion >= 0 && !g.mayReact(seat).contains(p.minion) && !lockedOnly(play.requires())) {
            return false;
        }
        if (Prims.contains(play.effect(), "attempt_block") && !mayDeclareBlock(g, seat, w)) {
            return false;
        }
        if (!play.limits().isEmpty() && !Abilities.limitsOk(g, play.limits(), env(g, seat, p), -program.id(), p.mode, seat)) {
            return false; // "only one On the Qui Vive between their unlock phases"
        }
        Set<String> windows = switch (w) {
            case ANNOUNCED, ANNOUNCED_REACT -> Set.of("action_announced");
            case POLLING -> Set.of("polling");
            case AFTER -> Set.of("after_resolution");
            case BLOCKED, BLOCKED_REACT -> Set.of("blocked_before_resolution");
            case BLOCKS_DECLINED, REACT_DECLINED -> Set.of("during_action", "blocks_declined");
            case MASTER -> Set.of("master_phase");
            default -> Set.of("during_action");
        };
        if (play.when() != null ? !windows.contains(play.when().timing().name())
                : List.of(Window.ANNOUNCED, Window.ANNOUNCED_REACT, Window.POLLING, Window.AFTER, Window.BLOCKED,
                Window.BLOCKED_REACT).contains(w)) {
            return false;
        }
        Map<String, Object> env = env(g, seat, p);
        if (play.condition() != null && !Eval.bool(g, play.condition(), env)) {
            return false;
        }
        if (play.requires() != null && !Eval.bool(g, play.requires(), env)) {
            return false;
        }
        // the same minion cannot play the same card more than once each action (Rulebook p. 25)
        if (a != null && w != Window.MASTER && a.played.contains(p.minion + ":" + program.id())) {
            return false;
        }
        // only a vampire with enough blood, a Methuselah with enough pool, can play a card with that cost (p. 8)
        if (p.minion >= 0 && bloodCost(program) > g.card(p.minion).counters || poolCost(program) > g.player(seat).pool) {
            return false;
        }
        // the cost with its changes for the chosen targets must be payable ("Villein costs +1 pool to play on this
        // vampire": a third one with 1 pool is not playable, ANK 20210714)
        if (!Abilities.exists(g, play.targets(), 0, env, e -> affordable(g, program, seat, e))) {
            return false;
        }
        if (w == Window.MASTER) {
            return true;
        }
        Prims.Shape shape = Prims.shape(g, play.effect(), env);
        if (limited(program, mode) && shape.bleed()
                && g.modifiers.stream().anyMatch(m -> m.action() == a.id && m.limited() && m.amount() > 0)) {
            return false; // Rulebook p. 20: the bleed is already increased by a card counting against the limit
        }
        return switch (w) {
            // stealth and intercept only when needed (Rulebook p. 26), even on a card that also does something else
            // (Bonding [DOM], TOM 19951109; ENGINE-CONV-018)
            case STEALTH -> shape.stealth() > 0;
            case INTERCEPT -> shape.intercept() > 0;
            default -> shape.anyTime();
        };
    }

    /** A card "only usable by a locked minion": its requirements include {@code this.locked}. */
    static boolean lockedOnly(Ir.Expr e) {
        return switch (e) {
            case Ir.Binary b when b.op().equals("and") -> lockedOnly(b.left()) || lockedOnly(b.right());
            case Ir.Prop pr -> pr.property().name().equals("locked") && pr.target() instanceof Ir.Var v && v.name().equals("this");
            case null, default -> false;
        };
    }

    /**
     * A card that declares a block attempt (Second Tradition's "attempt to block") is a block declaration: only in state
     * A (p. 26), by a Methuselah who may block this action and hasn't declined to.
     */
    private static boolean mayDeclareBlock(Game g, int seat, Window w) {
        ActionState a = g.action;
        return a != null && w == Window.REACT && a.blocker < 0 && !a.blocked && !a.passed.contains(seat)
                && ActionTask.eligible(g, a).contains(seat);
    }

    /** An action card or equipment the minion could use for an action now (Rulebook pp. 19-21). */
    record ActionPlay(int card, int mode, int minion, String kind, int target, String label) {
        String id() {
            return "act:" + card + ":" + mode + ":" + minion;
        }
    }

    static List<ActionPlay> actions(Game g, int seat, List<Integer> minions) {
        List<ActionPlay> out = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (int c : g.player(seat).zone(Zone.HAND)) {
            Ir.CardProgram program = g.registry.find(g.card(c).cardId).orElse(null);
            if (program == null) {
                continue;
            }
            boolean equipment = CardRegistry.is(program, CardType.EQUIPMENT);
            boolean political = CardRegistry.is(program, CardType.POLITICAL_ACTION);
            if (!equipment && !political && !CardRegistry.is(program, CardType.ACTION)) {
                continue;
            }
            for (int i = 0; i < Math.max(1, program.modes().size()); i++) {
                for (int m : minions) {
                    if (!seen.add(program.id() + ":" + i + ":" + m)) {
                        continue;
                    }
                    try {
                        ActionPlay a = equipment ? equip(g, seat, program, c, m)
                                : political ? political(g, seat, program, c, i, m) : action(g, seat, program, c, i, m);
                        if (a != null && g.mayTake(m, "card:" + program.id())) {
                            out.add(a);
                        }
                    } catch (Unsupported e) {
                        // not offered
                    }
                }
            }
        }
        return out;
    }

    private static ActionPlay equip(Game g, int seat, Ir.CardProgram program, int c, int m) {
        Ir.ModeProgram mode = program.modes().isEmpty() ? null : program.modes().getFirst();
        if (mode != null && !meetsRequirements(g, seat, program, mode, m)
                || bloodCost(program) > g.card(m).counters || poolCost(program) > g.player(seat).pool) {
            return null;
        }
        return new ActionPlay(c, 0, m, "equip", -1, g.name(m) + " equips with " + program.name());
    }

    /**
     * A political action: any ready vampire, at most one each turn; undirected, +1 stealth (Rulebook p. 22). Its terms
     * are chosen only once it succeeds (p. 27).
     */
    private static ActionPlay political(Game g, int seat, Ir.CardProgram program, int c, int i, int m) {
        Ir.ModeProgram mode = program.modes().get(i);
        Ir.Play play = mode.play();
        checkPolitical(program, play);
        if (!g.isVampire(m) || g.card(m).politicalTurn == g.turnNumber || !meetsRequirements(g, seat, program, mode, m)) {
            return null;
        }
        Map<String, Object> env = env(g, seat, new Play(c, i, m));
        env.remove("action");
        if (play.condition() != null && !Eval.bool(g, play.condition(), env)
                || play.requires() != null && !Eval.bool(g, play.requires(), env)
                || bloodCost(program) > g.card(m).counters || poolCost(program) > g.player(seat).pool
                || !Choices.targetsExist(g, play.targets(), 0, env) || !termsPossible(g, play.terms(), env)) {
            return null;
        }
        return new ActionPlay(c, i, m, "political", -1, g.name(m) + " plays " + program.name());
    }

    /**
     * A political action whose terms can't be met can't be played (G00158, LSJ 20100129): each {@code choose} of its
     * terms has a candidate now (Parity Shift needs a Methuselah with more pool, Toreador Justicar a Camarilla Toreador).
     */
    static boolean termsPossible(Game g, Ir.Effect terms, Map<String, Object> env) {
        return switch (terms) {
            case null -> true;
            case Ir.Seq s -> s.steps().stream().allMatch(x -> termsPossible(g, x, env));
            case Ir.Together t -> t.parts().stream().allMatch(x -> termsPossible(g, x, env));
            case Ir.Choose c -> !Choices.candidates(g, c.name(), c.type(), c.zone(), c.where(), env).isEmpty();
            default -> true;
        };
    }

    static void checkPolitical(Ir.CardProgram program, Ir.Play play) {
        if (play == null || play.act() != null || play.replaceUntil() != null || !play.limits().isEmpty()
                || program.traits().requirement() != null || !play.targets().isEmpty() || !empty(play.effect())) {
            throw new Unsupported("political action not runnable yet");
        }
        Prims.check(play.cost());
        Prims.check(play.terms());
        Prims.check(play.passes());
    }

    private static ActionPlay action(Game g, int seat, Ir.CardProgram program, int c, int i, int m) {
        Ir.ModeProgram mode = program.modes().get(i);
        Ir.Play play = mode.play();
        if (play == null || play.act() == null) {
            return null;
        }
        checkRunnable(program, play);
        if (mode.selector().type() != null && mode.selector().type() != CardType.ACTION || play.when() != null
                || !meetsRequirements(g, seat, program, mode, m)) {
            return null;
        }
        Map<String, Object> env = env(g, seat, new Play(c, i, m));
        env.remove("action");
        if (play.condition() != null && !Eval.bool(g, play.condition(), env)
                || play.requires() != null && !Eval.bool(g, play.requires(), env)
                || bloodCost(program) > g.card(m).counters || poolCost(program) > g.player(seat).pool) {
            return null;
        }
        List<Ir.Target> targets = new ArrayList<>(play.targets());
        if (play.act().at() != null) {
            targets.add(play.act().at());
        }
        if (!Choices.targetsExist(g, targets, 0, env)) {
            return null;
        }
        String kind = play.act().kind();
        int target = -1;
        if (kind.equals("bleed")) {
            // one bleed action each turn (p. 20); a bleed is directed at the prey by default (p. 20)
            if (g.card(m).bledTurn == g.turnNumber || play.act().at() == null && g.prey(seat) < 0) {
                return null;
            }
            target = play.act().at() == null ? g.prey(seat) : -1;
        } else if (play.act().directed() && play.act().at() == null) {
            return null; // directed at a card: not yet
        }
        String sel = String.join("", mode.selector().disciplines().stream().map(DisciplineLevel::toString).toList());
        return new ActionPlay(c, i, m, kind, target, g.name(m) + " plays " + program.name() + (sel.isEmpty() ? "" : " " + sel));
    }

    /** Throws {@link Unsupported} unless the kernel can run every part of the play. */
    static void checkRunnable(Ir.CardProgram program, Ir.Play play) {
        if (play == null || !empty(play.terms()) || !empty(play.passes())
                || play.replaceUntil() != null && (play.act() != null || !play.replaceUntil().timing().name().equals("discard_phase"))
                || play.limits().stream().anyMatch(l -> !l.scope().equals("unlock_cycle")) || program.traits().requirement() != null) {
            throw new Unsupported("not runnable yet");
        }
        Prims.checkTargets(play.targets());
        Prims.check(play.cost());
        Prims.check(play.effect());
        if (play.act() != null) {
            Prims.check(play.act().modifiers());
        }
    }

    /** The compiler writes a left-out block as an empty sequence. */
    static boolean empty(Ir.Effect e) {
        return e == null || e instanceof Ir.Seq seq && seq.steps().isEmpty();
    }

    /**
     * A minion card: the minion meets its disciplines and clan. A master card: the Methuselah controls a ready minion
     * who does (Rulebook p. 8).
     */
    static boolean meetsRequirements(Game g, int seat, Ir.CardProgram program, Ir.ModeProgram mode, int minion) {
        if (minion >= 0) {
            return meetsDisciplines(g, program, mode, minion) && meetsClan(g, program, minion);
        }
        if (mode.selector().disciplines().isEmpty() && program.traits().disciplines().isEmpty() && program.traits().clans().isEmpty()) {
            return true;
        }
        return g.player(seat).zone(Zone.READY).stream()
                .anyMatch(m -> g.isMinion(m) && meetsDisciplines(g, program, mode, m) && meetsClan(g, program, m));
    }

    private static boolean meetsDisciplines(Game g, Ir.CardProgram program, Ir.ModeProgram mode, int minion) {
        List<DisciplineLevel> sel = mode.selector().disciplines();
        if (!sel.isEmpty()) {
            return sel.stream().allMatch(d -> g.has(minion, d));
        }
        List<List<DisciplineLevel>> groups = program.traits().disciplines();
        return groups.isEmpty() || groups.stream().anyMatch(gr -> gr.stream().allMatch(d -> g.has(minion, d)));
    }

    private static boolean meetsClan(Game g, Ir.CardProgram program, int minion) {
        List<String> clans = program.traits().clans();
        if (clans.isEmpty()) {
            return true;
        }
        List<String> own = g.program(minion).traits().clans();
        return !own.isEmpty() && clans.contains(own.getFirst());
    }

    static boolean limited(Ir.CardProgram program, Ir.ModeProgram mode) {
        return program.tags().contains("limited") || mode.tags().contains("limited");
    }

    static int bloodCost(Ir.CardProgram program) {
        return cost(program.traits().bloodCost());
    }

    /** The card's pool cost, changed by cost changes for these targets (Statics.costChange). */
    static int poolCost(Game g, Ir.CardProgram program, int seat, Map<String, Object> env) {
        List<Integer> targets = new ArrayList<>();
        for (Object v : env.values()) {
            if (v instanceof Eval.CardRef c) {
                targets.add(c.iid());
            }
        }
        return poolCost(program) + Statics.costChange(g, program.name(), seat, targets);
    }

    static boolean affordable(Game g, Ir.CardProgram program, int seat, Map<String, Object> env) {
        return poolCost(g, program, seat, env) <= g.player(seat).pool;
    }

    static int poolCost(Ir.CardProgram program) {
        return cost(program.traits().poolCost());
    }

    private static int cost(String c) {
        if (c == null) {
            return 0;
        }
        try {
            return Integer.parseInt(c);
        } catch (NumberFormatException e) {
            throw new Unsupported("cost " + c);
        }
    }

    /** you, self, this (the minion playing it), action. */
    static Map<String, Object> env(Game g, int seat, Play p) {
        Map<String, Object> env = new HashMap<>();
        if (p.minion >= 0) {
            env.put("this", new Eval.CardRef(p.minion));
        }
        env.put("you", new Eval.Meth(seat));
        env.put("self", new Eval.CardRef(p.card));
        if (g.action != null) {
            env.put("action", new Eval.ActionRef());
        }
        if (g.referendum != null) {
            env.put("referendum", new Eval.ReferendumRef());
        }
        if (g.combat != null && p.minion >= 0 && g.combat.side(p.minion) >= 0) {
            env.put("opponent", new Eval.CardRef(g.combat.opponent(p.minion)));
        }
        return env;
    }
}
