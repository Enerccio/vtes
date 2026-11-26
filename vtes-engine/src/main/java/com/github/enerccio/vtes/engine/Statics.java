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
    record Effect(String primitive, int minion, int amount, String cardName, int player, int target, String except, String by,
                  int source) {
        Effect(String primitive, int minion, int amount, String cardName, int player, int target, String except, String by) {
            this(primitive, minion, amount, cardName, player, target, except, by, -1);
        }

        Effect(String primitive, int minion, int amount, String cardName, int player, int target) {
            this(primitive, minion, amount, cardName, player, target, null, null, -1);
        }

        Effect from(int card) {
            return new Effect(primitive, minion, amount, cardName, player, target, except, by, card);
        }
    }

    /** The statics the kernel applies; a card with another one is not offered ({@link CardPlays#checkMembers}). */
    static final java.util.Set<String> APPLIED = java.util.Set.of("stealth", "bleed", "intercept", "cannot_block",
            "does_not_unlock", "title", "cannot_be_blocked", "cannot_repeat_action", "cost_change", "hand_size", "capacity_cap",
            "sect_rewrite", "replacement_source", "extra_replacement_draw", "kind_cost", "no_more", "no_blood_hunt",
            "cannot_hunt", "sterile", "damage_reduction", "discipline_card_cost", "action_cost", "rescue_cost",
            "untargetable", "targeting_cost", "delayed_discipline_replacement", "capacity", "diablerist_cannot_take");

    private Statics() {
    }

    static void check(Ir.Effect e) {
        switch (e) {
            case null -> {
            }
            case Ir.Seq s -> s.steps().forEach(Statics::check);
            case Ir.Together t -> t.parts().forEach(Statics::check);
            case Ir.ForEach f -> {
                Prims.checkExpr(f.zone());
                Prims.checkExpr(f.where());
                check(f.body());
            }
            case Ir.If i -> {
                Prims.checkExpr(i.condition());
                check(i.then());
                check(i.otherwise());
            }
            case Ir.Invoke inv -> {
                if (!APPLIED.contains(inv.primitive().name())) {
                    throw new Unsupported("static " + inv.primitive().name());
                }
                inv.args().forEach(Prims::checkExpr);
            }
            default -> throw new Unsupported("static " + e.getClass().getSimpleName());
        }
    }

    /**
     * Every static contribution now. A static's own conditions and amounts are read without statics ("for each vampire
     * with capacity above this card's counters" under Wormwood's cap): the layer below, as for linked attributes
     * (ENGINE-CONV-004), so statics never read each other and never loop.
     */
    static List<Effect> all(Game g) {
        if (g.readingStatics) {
            return List.of();
        }
        g.readingStatics = true;
        try {
            return collectAll(g);
        } finally {
            g.readingStatics = false;
        }
    }

    private static List<Effect> collectAll(Game g) {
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
                walk(g, l.body(), l.env(), out, l.source());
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
                walk(g, s.body(), env, out, iid);
            } catch (Unsupported e) {
                // not applied yet
            }
        }
    }

    private static void walk(Game g, Ir.Effect e, Map<String, Object> env, List<Effect> out, int source) {
        switch (e) {
            case Ir.Seq s -> s.steps().forEach(x -> walk(g, x, env, out, source));
            case Ir.Together t -> t.parts().forEach(x -> walk(g, x, env, out, source));
            case Ir.If i -> walk(g, Eval.bool(g, i.condition(), env) ? i.then() : i.otherwise(), env, out, source);
            case Ir.ForEach f -> {
                // "for each vampire with capacity above X": the matches now, each with the modifier
                Map<String, Object> e2 = new HashMap<>(env);
                for (Object o : Choices.candidates(g, f.name(), f.type(), f.zone(), f.where(), env)) {
                    e2.put(f.name(), o);
                    walk(g, f.body(), Map.copyOf(e2), out, source);
                }
            }
            case Ir.Invoke inv -> {
                int before = out.size();
                invoke(g, inv, env, out);
                for (int i = before; i < out.size(); i++) {
                    out.set(i, out.get(i).from(source));
                }
            }
            default -> {
            }
        }
    }

    private static void invoke(Game g, Ir.Invoke inv, Map<String, Object> env, List<Effect> out) {
        {
            {
                List<Ir.Expr> a = inv.args();
                switch (inv.primitive().name()) {
                    case "stealth", "bleed" -> out.add(new Effect(inv.primitive().name(),
                            a.get(0) == null ? -1 : Prims.cardArg(g, a.get(0), env), Prims.intArg(g, a.get(1), env), null, -1, -1));
                    // against: only against acting minions of that kind (Carlton Van Wyk: vampires)
                    case "intercept" -> out.add(new Effect("intercept", a.get(0) == null ? -1 : Prims.cardArg(g, a.get(0), env),
                            Prims.intArg(g, a.get(1), env), null, -1, -1, null,
                            a.size() > 3 && a.get(3) != null ? (String) Eval.expr(g, a.get(3), env) : null));
                    case "hand_size" -> out.add(new Effect("hand_size", -1, Prims.intArg(g, a.get(1), env), null,
                            Prims.seatArg(g, a.get(0), env), -1));
                    case "capacity_cap" -> out.add(new Effect("capacity_cap", -1, Prims.intArg(g, a.get(0), env), null, -1, -1));
                    case "sect_rewrite" -> out.add(new Effect("sect_rewrite", -1, 0, (String) Eval.expr(g, a.get(0), env),
                            -1, -1, (String) Eval.expr(g, a.get(1), env), null));
                    case "replacement_source" -> out.add(new Effect("replacement_source", -1,
                            a.size() > 2 && a.get(2) != null && Eval.bool(g, a.get(2), env) ? 1 : 0, null,
                            Prims.seatArg(g, a.get(0), env), Prims.seatArg(g, a.get(1), env)));
                    case "extra_replacement_draw", "sterile", "must_hunt", "cannot_hunt", "untargetable", "damage_reduction",
                         "delayed_discipline_replacement" -> out.add(new Effect(inv.primitive().name(),
                            Prims.cardArg(g, a.get(0), env), a.size() > 1 && a.get(1) != null && inv.primitive().name().equals("damage_reduction")
                            ? Prims.intArg(g, a.get(1), env) : 0, null, -1, -1));
                    case "discipline_card_cost" -> out.add(new Effect("discipline_card_cost", Prims.cardArg(g, a.get(0), env),
                            Prims.intArg(g, a.get(1), env), null, -1, -1, null,
                            a.size() > 2 && a.get(2) != null && Eval.bool(g, a.get(2), env) ? "superior_only" : null));
                    case "action_cost" -> out.add(new Effect("action_cost", Prims.cardArg(g, a.get(0), env),
                            Prims.intArg(g, a.get(1), env), null, -1, -1));
                    case "rescue_cost" -> out.add(new Effect("rescue_cost", -1, Prims.intArg(g, a.get(0), env), null, -1, -1,
                            null, a.size() > 1 && a.get(1) != null && Eval.bool(g, a.get(1), env) ? "older_only" : null));
                    case "no_more" -> out.add(new Effect("no_more", -1, 0, String.valueOf(Eval.expr(g, a.get(0), env)), -1, -1));
                    case "no_blood_hunt" -> out.add(new Effect("no_blood_hunt", Prims.cardArg(g, a.get(0), env), 0, null, -1, -1,
                            null, a.size() > 1 && a.get(1) != null && Eval.bool(g, a.get(1), env) ? "younger_victim_only" : null));
                    case "kind_cost" -> out.add(new Effect("kind_cost", Prims.cardArg(g, a.get(0), env), Prims.intArg(g, a.get(2), env),
                            (String) Eval.expr(g, a.get(1), env), -1, -1));
                    case "targeting_cost" -> out.add(new Effect("targeting_cost", Prims.cardArg(g, a.get(0), env),
                            Prims.intArg(g, a.get(2), env), String.valueOf(Eval.expr(g, a.get(1), env)), -1, -1));
                    case "cannot_block", "does_not_unlock" -> out.add(new Effect(inv.primitive().name(),
                            Prims.cardArg(g, a.get(0), env), 0, null, -1, -1));
                    // the city rides in "by" (Game.held)
                    case "title" -> out.add(new Effect("title", Prims.cardArg(g, a.get(0), env), 0,
                            String.valueOf(Eval.expr(g, a.get(1), env)), -1, -1, null,
                            a.size() > 2 && a.get(2) != null ? (String) Eval.expr(g, a.get(2), env) : null));
                    case "capacity" -> out.add(new Effect("capacity", Prims.cardArg(g, a.get(0), env),
                            Prims.intArg(g, a.get(1), env), null, -1, -1));
                    case "diablerist_cannot_take" -> out.add(new Effect("diablerist_cannot_take", -1, 0, null, -1,
                            Prims.cardArg(g, a.get(0), env)));
                    case "cannot_be_blocked" -> out.add(new Effect("cannot_be_blocked", Prims.cardArg(g, a.get(0), env), 0,
                            null, -1, -1, a.get(1) == null ? null : (String) Eval.expr(g, a.get(1), env),
                            a.get(2) == null ? null : (String) Eval.expr(g, a.get(2), env)));
                    case "player_cannot_repeat_action" -> out.add(new Effect("player_cannot_repeat_action", -1, 0,
                            ((Eval.ActionKey) Eval.expr(g, a.get(1), env)).key(), Prims.seatArg(g, a.get(0), env), -1));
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
        }
    }

    static int sum(Game g, Modifier.Stat stat, int minion) {
        String name = stat.name().toLowerCase(java.util.Locale.ROOT);
        int total = 0;
        for (Effect e : all(g)) {
            if (e.by() != null && name.equals("intercept")
                    && (g.action == null || e.by().equals("vampires") != g.isVampire(g.action.acting))) {
                continue; // intercept against vampires only
            }
            if (e.primitive().equals(name) && e.minion() == minion) {
                total += e.amount();
            }
        }
        return total;
    }

    /** Whether a static of that primitive applies to the minion (sterile, must_hunt, cannot_hunt, untargetable...). */
    static boolean has(Game g, String primitive, int minion) {
        return all(g).stream().anyMatch(e -> e.primitive().equals(primitive) && e.minion() == minion);
    }

    /** The statics of that primitive. */
    static List<Effect> of(Game g, String primitive) {
        return all(g).stream().filter(e -> e.primitive().equals(primitive)).toList();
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
                && e.cardName().equals(key)
                || e.primitive().equals("player_cannot_repeat_action") && e.player() == g.controller(minion)
                && e.cardName().equals(key));
    }

    /** Whether {@code blocker} cannot block {@code minion}'s action of this kind (except: that kind can; by: only those). */
    static boolean cannotBeBlocked(Game g, int minion, String kind, int blocker) {
        return all(g).stream().anyMatch(e -> e.primitive().equals("cannot_be_blocked") && e.minion() == minion
                && (e.except() == null || !e.except().equals(kind))
                && (e.by() == null || e.by().equals("vampires") == g.isVampire(blocker)));
    }

    /**
     * Whether {@code seat}'s actions may not target the minion (Secure Haven: "cannot be the target of other
     * Methuselahs' actions"; choosing is targeting, LSJ 20031010).
     */
    static boolean untargetable(Game g, int minion, int seat) {
        return g.controller(minion) != seat && has(g, "untargetable", minion);
    }

    /**
     * Extra pool for a card of that program targeting any of {@code targets} (Secure Haven: master cards on the minion
     * cost 1 more pool, for every Methuselah, its controller included: TOM 19951208-1).
     */
    static int targetingCost(Game g, com.github.enerccio.vtes.dsl.ir.Ir.CardProgram program, List<Integer> targets) {
        int total = 0;
        for (Effect e : all(g)) {
            if (e.primitive().equals("targeting_cost") && targets.contains(e.minion())
                    && program.traits().types().stream().anyMatch(t -> String.valueOf(t).equals(e.cardName()))) {
                total += e.amount();
            }
        }
        return total;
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
