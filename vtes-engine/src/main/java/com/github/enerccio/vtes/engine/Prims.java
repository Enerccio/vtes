package com.github.enerccio.vtes.engine;

import com.github.enerccio.vtes.dsl.catalog.Type;
import com.github.enerccio.vtes.dsl.ir.Ir;

import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The catalog primitives the kernel runs, and the check that a card's program uses only those (so a card the kernel
 * can't run is never offered: docs/design.md, Engine kernel).
 */
final class Prims {

    static final Set<String> EFFECTS = Set.of("lock", "unlock", "burn_blood", "burn_pool", "gain_blood", "add_blood",
            "gain_pool", "move_pool", "blood_to_pool", "pool_to_blood", "burn", "put_on", "put_in_play", "remove_from_game",
            "move_to_ready", "send_to_torpor", "draw_crypt", "shuffle", "equip", "change_target", "move_blood_to_card",
            "move_counters", "spend_transfers", "abstain", "damage", "steal_blood", "end_combat", "dodge", "hand_strike",
            "maneuver", "press", "grant_optional_press", "prevent", "end_action", "grant_optional_maneuver",
            "wake", "attempt_block");
    /** Modifiers a {@code lasting} block may hold (read like statics while it lasts). */
    static final Set<String> LASTING_MODIFIERS = Set.of("cannot_repeat_action", "does_not_unlock");
    /** Delayed trigger timings the kernel fires ({@code on} inside an effect). */
    static final Set<String> TRIGGERS = Set.of("blocked", "blocked_before_resolution");
    /** Lasting scopes the kernel runs, besides "referendum" (catalog: LASTING_SCOPES). */
    static final Set<String> LASTING = Set.of("turn", "action", "combat", "first_round", "next_unlock");
    static final Set<String> ACTION_MODIFIERS = Set.of("bleed", "stealth", "intercept", "votes");
    static final Set<Type> CHOOSABLE = Set.of(Type.METHUSELAH, Type.CLAN, Type.INT, Type.CARD, Type.MINION, Type.VAMPIRE);

    /** Queries {@link Eval} evaluates (allocate and limit_allocation are run as terms). */
    static final Set<String> QUERIES = Set.of("uncontrolled", "library", "torpor", "allocate", "limit_allocation");
    /** Properties {@link Eval} evaluates, of any owner type. */
    static final Set<String> PROPERTIES = Set.of(
            "pool", "prey", "predator", "vampire_count",
            "name", "controller", "owner", "locked", "blood", "ready", "in_torpor", "in_combat", "is_vampire", "is_ally",
            "capacity", "clan", "sect", "has", "younger_than", "card_type", "has_tag", "titled", "title",
            "passed", "political", "margin", "has_cast",
            "kind", "acting", "target", "directed", "undirected", "blocked", "bleed_successful", "directed_at",
            "amount", "from_strike", "weapon_has", "of");

    private Prims() {
    }

    /**
     * Throws {@link Unsupported} if the expression uses a query or property the kernel doesn't evaluate. Checked before
     * a card is offered, so a card is never left half-resolved when its effect reaches one (Liquidation's top_cards).
     */
    static void checkExpr(Ir.Expr e) {
        switch (e) {
            case null -> {
            }
            case Ir.Query q -> {
                if (!QUERIES.contains(q.primitive().name())) {
                    throw new Unsupported("query " + q.primitive().name());
                }
                q.args().forEach(Prims::checkExpr);
            }
            case Ir.Prop p -> {
                if (!PROPERTIES.contains(p.property().name())) {
                    throw new Unsupported("property " + p.property().name());
                }
                checkExpr(p.target());
                if (p.args() != null) {
                    p.args().forEach(Prims::checkExpr);
                }
            }
            case Ir.Unary u -> checkExpr(u.operand());
            case Ir.Binary b -> {
                checkExpr(b.left());
                checkExpr(b.right());
            }
            case Ir.In in -> {
                checkExpr(in.value());
                in.options().forEach(Prims::checkExpr);
            }
            default -> {
            }
        }
    }

    /** The targets' zones and conditions, likewise. */
    static void checkTargets(List<Ir.Target> targets) {
        for (Ir.Target t : targets) {
            checkExpr(t.zone());
            checkExpr(t.where());
        }
    }

    /** Throws {@link Unsupported} if the kernel cannot run the effect. */
    static void check(Ir.Effect e) {
        switch (e) {
            case null -> {
            }
            case Ir.Seq s -> s.steps().forEach(Prims::check);
            case Ir.Together t -> t.parts().forEach(Prims::check);
            case Ir.If i -> {
                checkExpr(i.condition());
                check(i.then());
                check(i.otherwise());
            }
            case Ir.Choose c -> {
                if (!CHOOSABLE.contains(c.type())) {
                    throw new Unsupported("choose " + c.type());
                }
                checkExpr(c.zone());
                checkExpr(c.where());
                checkExpr(c.by());
                check(c.body());
            }
            case Ir.ForEach f -> {
                if (!CHOOSABLE.contains(f.type())) {
                    throw new Unsupported("for each " + f.type());
                }
                checkExpr(f.zone());
                checkExpr(f.where());
                check(f.body());
            }
            case Ir.May m -> {
                if (m.by() != null) {
                    throw new Unsupported("may by another Methuselah");
                }
                check(m.body());
            }
            case Ir.Either x -> {
                if (x.by() != null) {
                    throw new Unsupported("either by another Methuselah");
                }
                x.options().forEach(Prims::check);
            }
            case Ir.Let l -> {
                if (l.value() instanceof Ir.Query q && !List.of("allocate", "limit_allocation").contains(q.primitive().name())) {
                    throw new Unsupported("let of a query");
                }
                checkExpr(l.value());
            }
            case Ir.Lasting l when l.scope().equals("referendum") -> check(l.body()); // applied as the terms are chosen
            case Ir.Lasting l -> {
                if (!LASTING.contains(l.scope())) {
                    throw new Unsupported("lasting " + l.scope());
                }
                checkLasting(l.body());
            }
            case Ir.On o -> {
                if (!TRIGGERS.contains(o.timing().timing().name())) {
                    throw new Unsupported("on " + o.timing().timing().name());
                }
                check(o.body());
            }
            case Ir.Invoke inv -> {
                String n = inv.primitive().name();
                if (!EFFECTS.contains(n) && !ACTION_MODIFIERS.contains(n)) {
                    throw new Unsupported("primitive " + n);
                }
                inv.args().forEach(Prims::checkExpr);
            }
            default -> throw new Unsupported(e.getClass().getSimpleName());
        }
    }

    /** A lasting body: modifiers read like statics, and granted abilities. */
    private static void checkLasting(Ir.Effect e) {
        switch (e) {
            case null -> {
            }
            case Ir.Seq s -> s.steps().forEach(Prims::checkLasting);
            case Ir.Together t -> t.parts().forEach(Prims::checkLasting);
            case Ir.Grant gr -> {
                if (gr.ability().play().act() != null) {
                    throw new Unsupported("granted action");
                }
                Abilities.checkRunnable(gr.ability().play());
            }
            case Ir.Invoke inv -> {
                if (!LASTING_MODIFIERS.contains(inv.primitive().name())) {
                    throw new Unsupported("lasting " + inv.primitive().name());
                }
            }
            default -> throw new Unsupported("lasting " + e.getClass().getSimpleName());
        }
    }

    /** What an effect does to an action, read before playing it (stealth and intercept only when needed, p. 26). */
    record Shape(int stealth, int intercept, boolean bleed, boolean other, boolean evenIfNotNeeded) {
        Shape plus(Shape o) {
            return new Shape(stealth + o.stealth, intercept + o.intercept, bleed || o.bleed, other || o.other,
                    evenIfNotNeeded || o.evenIfNotNeeded);
        }

        /**
         * Playable when no stealth or intercept is needed: it does something else and adds neither, or it says "even if
         * not needed" (ENGINE-CONV-018).
         */
        boolean anyTime() {
            return evenIfNotNeeded || (bleed || other) && stealth <= 0 && intercept <= 0;
        }
    }

    static final Shape NOTHING = new Shape(0, 0, false, false, false);

    static Shape shape(Game g, Ir.Effect e, Map<String, Object> env) {
        return switch (e) {
            case null -> NOTHING;
            case Ir.Seq s -> s.steps().stream().map(x -> shape(g, x, env)).reduce(NOTHING, Shape::plus);
            case Ir.Together t -> t.parts().stream().map(x -> shape(g, x, env)).reduce(NOTHING, Shape::plus);
            case Ir.If i -> shape(g, Eval.bool(g, i.condition(), env) ? i.then() : i.otherwise(), env);
            case Ir.Invoke inv -> switch (inv.primitive().name()) {
                case "stealth", "intercept" -> {
                    int amount = Eval.integer(g, inv.args().get(1), env);
                    boolean always = inv.args().size() > 2 && inv.args().get(2) != null && Eval.bool(g, inv.args().get(2), env);
                    boolean s = inv.primitive().name().equals("stealth");
                    yield new Shape(s ? amount : 0, s ? 0 : amount, false, false, always);
                }
                case "bleed" -> new Shape(0, 0, true, false, false);
                default -> new Shape(0, 0, false, true, false);
            };
            // a trigger or lasting effect rides with the rest of the card ("as above, and if blocked ..."): it alone
            // doesn't make stealth or intercept needed
            case Ir.On o -> NOTHING;
            case Ir.Lasting l -> NOTHING;
            default -> new Shape(0, 0, false, true, false);
        };
    }

    // ---- combat ------------------------------------------------------------------------------------------------------

    /** The calls to {@code name} anywhere in the effect. */
    static List<Ir.Invoke> invokes(Ir.Effect e, String name) {
        List<Ir.Invoke> out = new java.util.ArrayList<>();
        collect(e, name, out);
        return out;
    }

    private static void collect(Ir.Effect e, String name, List<Ir.Invoke> out) {
        switch (e) {
            case null -> {
            }
            case Ir.Seq s -> s.steps().forEach(x -> collect(x, name, out));
            case Ir.Together t -> t.parts().forEach(x -> collect(x, name, out));
            case Ir.If i -> {
                collect(i.then(), name, out);
                collect(i.otherwise(), name, out);
            }
            case Ir.Either x -> x.options().forEach(o -> collect(o, name, out));
            case Ir.May m -> collect(m.body(), name, out);
            case Ir.Choose c -> collect(c.body(), name, out);
            case Ir.ForEach f -> collect(f.body(), name, out);
            case Ir.Lasting l -> collect(l.body(), name, out);
            case Ir.Invoke inv -> {
                if (inv.primitive().name().equals(name)) {
                    out.add(inv);
                }
            }
            default -> {
            }
        }
    }

    static boolean contains(Ir.Effect e, String name) {
        return !invokes(e, name).isEmpty();
    }

    /** Whether the effect can make a maneuver or a press now (some path of it, an {@code either} option say). */
    static boolean can(Game g, Ir.Effect e, String name, Map<String, Object> env) {
        return invokes(e, name).stream().anyMatch(inv -> usable(g, inv, env));
    }

    /**
     * A maneuver in the range step, not two in a row by the same minion (p. 29); a press in the press step, likewise,
     * a "continue only" press only when no press to continue is pending (p. 32). Other primitives are always usable.
     */
    static boolean usable(Game g, Ir.Invoke inv, Map<String, Object> env) {
        CombatState c = g.combat;
        return switch (inv.primitive().name()) {
            case "maneuver" -> c != null && c.step.equals("maneuver") && c.lastManeuver != c.side(thisMinion(env));
            case "press" -> c != null && pressUsable(g, c.side(thisMinion(env)),
                    inv.args().size() > 0 && inv.args().get(0) != null && Eval.bool(g, inv.args().get(0), env));
            default -> true;
        };
    }

    /** Whether every maneuver and press in an {@code either} option is usable now. */
    static boolean optionUsable(Game g, Ir.Effect option, Map<String, Object> env) {
        return invokes(option, "maneuver").stream().allMatch(inv -> usable(g, inv, env))
                && invokes(option, "press").stream().allMatch(inv -> usable(g, inv, env));
    }

    /** A maneuver: close to long range or back (p. 29). */
    static void maneuver(Game g, int side) {
        CombatState c = g.combat;
        c.longRange = !c.longRange;
        c.lastManeuver = side;
        g.log(g.name(c.minions[side]) + " maneuvers to " + (c.longRange ? "long" : "close") + " range");
    }

    static boolean pressUsable(Game g, int side, boolean continueOnly) {
        CombatState c = g.combat;
        return c != null && side >= 0 && c.step.equals("press") && c.lastPress != side && (!continueOnly || !c.pressContinue);
    }

    /** A press: to continue combat, or, against a pending press to continue, to cancel it and end combat (p. 32). */
    static void press(Game g, int side) {
        CombatState c = g.combat;
        c.pressContinue = !c.pressContinue;
        c.lastPress = side;
        g.log(g.name(c.minions[side]) + (c.pressContinue ? " presses to continue" : " presses to end combat"));
    }

    private static int thisMinion(Map<String, Object> env) {
        return ((Eval.CardRef) env.get("this")).iid();
    }

    static int cardArg(Game g, Ir.Expr e, Map<String, Object> env) {
        return ((Eval.CardRef) Eval.expr(g, e, env)).iid();
    }

    static int seatArg(Game g, Ir.Expr e, Map<String, Object> env) {
        return ((Eval.Meth) Eval.expr(g, e, env)).seat();
    }

    static int intArg(Game g, Ir.Expr e, Map<String, Object> env) {
        return Eval.integer(g, e, env);
    }

    /** Runs one primitive. {@code env} binds you, self, this and the script's names. */
    static void exec(Game g, Ir.Invoke inv, Map<String, Object> env, int source) {
        List<Ir.Expr> a = inv.args();
        int you = ((Eval.Meth) env.get("you")).seat();
        switch (inv.primitive().name()) {
            case "lock" -> g.lock(cardArg(g, a.get(0), env));
            case "unlock" -> g.unlock(cardArg(g, a.get(0), env));
            case "burn_blood" -> {
                CardInstance c = g.card(cardArg(g, a.get(0), env));
                c.counters -= Math.min(c.counters, intArg(g, a.get(1), env));
            }
            case "burn_pool" -> g.burnPool(seatArg(g, a.get(0), env), intArg(g, a.get(1), env));
            case "gain_blood" -> g.gainBlood(cardArg(g, a.get(0), env), intArg(g, a.get(1), env));
            case "add_blood" -> g.card(cardArg(g, a.get(0), env)).counters += intArg(g, a.get(1), env);
            case "gain_pool" -> g.gainPool(seatArg(g, a.get(0), env), intArg(g, a.get(1), env));
            case "move_pool" -> {
                int from = seatArg(g, a.get(0), env);
                int amount = intArg(g, a.get(2), env);
                g.gainPool(seatArg(g, a.get(1), env), amount);
                g.burnPool(from, amount);
            }
            case "blood_to_pool" -> {
                int m = cardArg(g, a.get(0), env);
                int to = a.get(2) == null ? g.controller(m) : seatArg(g, a.get(2), env);
                int amount = Math.min(g.card(m).counters, intArg(g, a.get(1), env));
                g.card(m).counters -= amount;
                g.gainPool(to, amount);
            }
            case "pool_to_blood" -> {
                int m = cardArg(g, a.get(0), env);
                int from = a.get(2) == null ? g.controller(m) : seatArg(g, a.get(2), env);
                int amount = intArg(g, a.get(1), env);
                g.gainBlood(m, amount);
                g.burnPool(from, amount);
            }
            case "burn" -> g.burn(cardArg(g, a.get(0), env));
            case "put_on" -> g.putOn(cardArg(g, a.get(0), env), cardArg(g, a.get(1), env));
            case "put_in_play" -> g.move(cardArg(g, a.get(0), env), Zone.IN_PLAY, you);
            case "remove_from_game" -> g.removeFromGame(cardArg(g, a.get(0), env));
            case "move_to_ready" -> {
                int m = cardArg(g, a.get(0), env);
                g.move(m, Zone.READY, g.controller(m));
            }
            case "send_to_torpor" -> g.sendToTorpor(cardArg(g, a.get(0), env));
            case "draw_crypt" -> {
                int p = seatArg(g, a.get(0), env);
                for (int i = intArg(g, a.get(1), env); i > 0; i--) {
                    g.drawCrypt(p);
                }
            }
            case "shuffle" -> {
                Choices.ZoneRef z = (Choices.ZoneRef) Eval.expr(g, a.get(0), env);
                g.rng.shuffle(g.player(z.seat()).zone(z.zone()));
            }
            case "equip" -> {
                // the equipment's own cost applies as normal (catalog: equip)
                int minion = cardArg(g, a.get(0), env);
                int equipment = cardArg(g, a.get(1), env);
                var program = g.program(equipment);
                g.card(minion).counters -= Math.min(g.card(minion).counters, CardPlays.bloodCost(program));
                g.putOn(equipment, minion);
                int pool = CardPlays.poolCost(program);
                if (pool > 0) {
                    g.burnPool(g.controller(minion), pool);
                }
            }
            case "move_blood_to_card" -> {
                CardInstance from = g.card(cardArg(g, a.get(0), env));
                int amount = Math.min(from.counters, intArg(g, a.get(2), env));
                from.counters -= amount;
                g.card(cardArg(g, a.get(1), env)).counters += amount;
            }
            case "move_counters" -> {
                CardInstance from = g.card(cardArg(g, a.get(0), env));
                g.card(cardArg(g, a.get(1), env)).counters += from.counters;
                from.counters = 0;
            }
            case "spend_transfers" -> {
                PlayerState p = g.player(you);
                p.transfers -= Math.min(p.transfers, intArg(g, a.get(0), env));
            }
            case "damage" -> {
                CombatState c = g.combat;
                if (c == null) {
                    throw new Unsupported("damage outside combat");
                }
                int side = c.side(cardArg(g, a.get(0), env));
                if (side >= 0) {
                    int amount = intArg(g, a.get(1), env);
                    if (a.size() > 2 && a.get(2) != null && Eval.bool(g, a.get(2), env)) {
                        c.aggravated[side] += amount;
                    } else {
                        c.normal[side] += amount;
                    }
                    c.fromStrike[side] = Boolean.TRUE.equals(env.get("$strike"));
                    c.weapon[side] = env.get("$weapon") instanceof Integer w ? w : -1;
                }
            }
            case "hand_strike" -> {
                CombatState c = g.combat;
                int m = thisMinion(env);
                if (!c.longRange) {
                    int side = 1 - c.side(m);
                    c.normal[side] += g.strength(m);
                    c.fromStrike[side] = true;
                }
            }
            case "steal_blood" -> {
                // moves counters, not damage: before the mend step, excess over capacity drains (p. 33)
                int from = cardArg(g, a.get(0), env);
                int to = cardArg(g, a.get(1), env);
                CardInstance f = g.card(from);
                int amount = Math.min(f.counters, intArg(g, a.get(2), env));
                g.log(g.name(to) + " steals " + amount + " from " + g.name(from));
                CombatState c = g.combat;
                if (c != null && c.stolen != null && c.side(from) >= 0 && c.side(to) >= 0) {
                    c.stolen[c.side(from)] -= amount; // moved with the other strike's steal (CombatTask STOLEN)
                    c.stolen[c.side(to)] += amount;
                } else {
                    f.counters -= amount;
                    g.gainBlood(to, amount);
                    if (!g.isVampire(from) && f.counters <= 0 && f.zone == Zone.READY) {
                        g.log(g.name(from) + " is burned");
                        g.burn(from);
                    }
                }
            }
            case "end_combat" -> {
                CombatState c = g.combat;
                if (c != null) {
                    if (CombatTask.afterResolution(inv)) {
                        c.endAfterResolution = true;
                    } else {
                        c.ended = true;
                    }
                }
            }
            case "dodge" -> {
                // resolved by the combat: the opposing strike's effects are not applied
            }
            case "maneuver" -> maneuver(g, g.combat.side(thisMinion(env)));
            case "grant_optional_maneuver" -> {
                int m = cardArg(g, a.get(0), env);
                int n = intArg(g, a.get(1), env);
                CombatState c = g.combat;
                if (c != null && c.side(m) >= 0) {
                    c.optionalManeuvers[c.side(m)] += n;
                } else if (g.action != null) {
                    g.pendingManeuvers.add(new int[]{m, n, g.action.id}); // for the resulting combat
                }
            }
            case "wake" -> {
                // as though unlocked for reactions and block attempts until the end of the action (glossary p. 44)
                int m = cardArg(g, a.get(0), env);
                if (g.action != null && g.card(m).locked && g.action.woken.add(m)) {
                    g.log(g.name(m) + " wakes");
                }
            }
            case "attempt_block" -> {
                ActionState action = g.action;
                if (action != null && action.blocker < 0 && !action.ended) {
                    action.blocker = cardArg(g, a.get(0), env);
                    action.blockDeclared = true;
                }
            }
            case "end_action" -> {
                if (g.action != null && !g.action.ended) {
                    g.action.ended = true;
                    g.log("the action ends");
                }
            }
            case "press" -> press(g, g.combat.side(thisMinion(env)));
            case "grant_optional_press" -> {
                CombatState c = g.combat;
                c.optionalPresses[c.side(cardArg(g, a.get(0), env))] += intArg(g, a.get(1), env);
            }
            case "prevent" -> {
                CombatState c = g.combat;
                int side = ((Eval.DamageRef) Eval.expr(g, a.get(0), env)).side();
                int amount = intArg(g, a.get(1), env);
                // prevention may take the aggravated damage before the normal (p. 32)
                int agg = Math.min(c.aggravated[side], amount);
                c.aggravated[side] -= agg;
                c.normal[side] -= Math.min(c.normal[side], amount - agg);
                g.log(g.name(c.minions[side]) + " prevents " + amount + " damage");
            }
            case "abstain" -> {
                ReferendumState r = g.referendum;
                int v = cardArg(g, a.get(0), env);
                r.cast.remove("minion:" + v);
                r.abstained.add(v);
                g.log(g.name(v) + " abstains");
            }
            case "change_target" -> {
                ActionState action = g.action;
                action.target = seatArg(g, a.get(1), env);
                action.retargeted = true;
                g.log("the action now targets " + g.seatName(action.target));
            }
            case "bleed", "stealth", "intercept", "votes" -> {
                if (g.action == null) {
                    throw new IllegalStateException(inv.primitive().name() + " outside an action");
                }
                Modifier.Stat stat = Modifier.Stat.valueOf(inv.primitive().name().toUpperCase(java.util.Locale.ROOT));
                Ir.Expr who = a.get(0);
                int minion = who == null ? ((Eval.CardRef) env.get("this")).iid() : cardArg(g, who, env);
                boolean limited = stat == Modifier.Stat.BLEED && Boolean.TRUE.equals(env.get("$limited"));
                g.modifiers.add(new Modifier(stat, minion, intArg(g, a.get(1), env), g.action.id, source, limited));
            }
            default -> throw new Unsupported("primitive " + inv.primitive().name());
        }
    }
}
