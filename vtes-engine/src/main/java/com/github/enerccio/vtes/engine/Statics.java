package com.github.enerccio.vtes.engine;

import com.github.enerccio.vtes.dsl.ir.Ir;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Continuous effects of cards in play ({@code static} blocks), read whenever a value is read, never written into the
 * state (docs/design.md, Event pipeline). So far: stealth, intercept and bleed on a minion, cannot_block,
 * cannot_be_blocked, does_not_unlock and cost_change. Other statics are not applied yet; their cards still play.
 */
final class Statics {

    /** One static contribution, already evaluated. */
    record Effect(String primitive, int minion, int amount, String cardName, int player, int target, String except, String by) {
        Effect(String primitive, int minion, int amount, String cardName, int player, int target) {
            this(primitive, minion, amount, cardName, player, target, null, null);
        }
    }

    private Statics() {
    }

    static List<Effect> all(Game g) {
        List<Effect> out = new ArrayList<>();
        for (PlayerState p : g.players) {
            for (Zone z : List.of(Zone.READY, Zone.TORPOR, Zone.IN_PLAY)) {
                for (int iid : p.zone(z)) {
                    collect(g, iid, out);
                    for (int on : g.card(iid).attached) {
                        collect(g, on, out);
                    }
                }
            }
        }
        // lasting effects hold modifiers too, with the bindings they were made with
        for (Game.LastingEffect l : g.lastingAlive()) {
            try {
                walk(g, l.body(), l.env(), out);
            } catch (Unsupported e) {
                // not applied yet
            }
        }
        return out;
    }

    private static void collect(Game g, int iid, List<Effect> out) {
        Ir.CardProgram program = g.registry.find(g.card(iid).cardId).orElse(null);
        if (program == null || program.modes().isEmpty()) {
            return;
        }
        CardInstance c = g.card(iid);
        Ir.ModeProgram mode = program.modes().get(Math.min(c.mode, program.modes().size() - 1));
        if (mode.statics().isEmpty()) {
            return;
        }
        Map<String, Object> env = new HashMap<>(c.bindings);
        env.put("self", new Eval.CardRef(iid));
        env.put("you", new Eval.Meth(g.controller(iid)));
        if (c.zone == Zone.ON_CARD) {
            env.put("bearer", new Eval.CardRef(c.host));
        }
        if (g.isMinion(iid)) {
            env.put("this", new Eval.CardRef(iid));
        }
        for (Ir.StaticEffect s : mode.statics()) {
            try {
                if (s.during() != null || s.condition() != null && !Eval.bool(g, s.condition(), env)) {
                    continue;
                }
                walk(g, s.body(), env, out);
            } catch (Unsupported e) {
                // not applied yet
            }
        }
    }

    private static void walk(Game g, Ir.Effect e, Map<String, Object> env, List<Effect> out) {
        switch (e) {
            case Ir.Seq s -> s.steps().forEach(x -> walk(g, x, env, out));
            case Ir.Together t -> t.parts().forEach(x -> walk(g, x, env, out));
            case Ir.Invoke inv -> {
                List<Ir.Expr> a = inv.args();
                switch (inv.primitive().name()) {
                    case "stealth", "intercept", "bleed" -> out.add(new Effect(inv.primitive().name(),
                            a.get(0) == null ? -1 : Prims.cardArg(g, a.get(0), env), Prims.intArg(g, a.get(1), env), null, -1, -1));
                    case "cannot_block", "does_not_unlock" -> out.add(new Effect(inv.primitive().name(),
                            Prims.cardArg(g, a.get(0), env), 0, null, -1, -1));
                    case "title" -> out.add(new Effect("title", Prims.cardArg(g, a.get(0), env), 0,
                            String.valueOf(Eval.expr(g, a.get(1), env)), -1, -1));
                    case "cannot_be_blocked" -> out.add(new Effect("cannot_be_blocked", Prims.cardArg(g, a.get(0), env), 0,
                            null, -1, -1, a.get(1) == null ? null : (String) Eval.expr(g, a.get(1), env),
                            a.get(2) == null ? null : (String) Eval.expr(g, a.get(2), env)));
                    case "cannot_repeat_action" -> out.add(new Effect("cannot_repeat_action", Prims.cardArg(g, a.get(0), env),
                            0, ((Eval.ActionKey) Eval.expr(g, a.get(1), env)).key(), -1, -1));
                    case "cost_change" -> out.add(new Effect("cost_change", -1, Prims.intArg(g, a.get(1), env),
                            (String) Eval.expr(g, a.get(0), env),
                            a.get(2) == null ? -1 : Prims.seatArg(g, a.get(2), env),
                            a.get(3) == null ? -1 : Prims.cardArg(g, a.get(3), env)));
                    default -> {
                    }
                }
            }
            default -> {
            }
        }
    }

    static int sum(Game g, Modifier.Stat stat, int minion) {
        String name = stat.name().toLowerCase(java.util.Locale.ROOT);
        int total = 0;
        for (Effect e : all(g)) {
            if (e.primitive().equals(name) && e.minion() == minion) {
                total += e.amount();
            }
        }
        return total;
    }

    static boolean cannotBlock(Game g, int minion) {
        return all(g).stream().anyMatch(e -> e.primitive().equals("cannot_block") && e.minion() == minion);
    }

    static boolean doesNotUnlock(Game g, int minion) {
        return all(g).stream().anyMatch(e -> e.primitive().equals("does_not_unlock") && e.minion() == minion);
    }

    /** A lasting "cannot perform the same action again" on the minion (Change of Target). */
    static boolean cannotRepeat(Game g, int minion, String key) {
        return all(g).stream().anyMatch(e -> e.primitive().equals("cannot_repeat_action") && e.minion() == minion
                && e.cardName().equals(key));
    }

    /** Whether {@code blocker} cannot block {@code minion}'s action of this kind (except: that kind can; by: only those). */
    static boolean cannotBeBlocked(Game g, int minion, String kind, int blocker) {
        return all(g).stream().anyMatch(e -> e.primitive().equals("cannot_be_blocked") && e.minion() == minion
                && (e.except() == null || !e.except().equals(kind))
                && (e.by() == null || e.by().equals("vampires") == g.isVampire(blocker)));
    }

    /** Extra pool to play a card named {@code name} for {@code player}, on any of {@code targets}. */
    static int costChange(Game g, String name, int player, List<Integer> targets) {
        int total = 0;
        for (Effect e : all(g)) {
            if (e.primitive().equals("cost_change") && e.cardName().equals(name)
                    && (e.player() < 0 || e.player() == player) && (e.target() < 0 || targets.contains(e.target()))) {
                total += e.amount();
            }
        }
        return total;
    }
}
