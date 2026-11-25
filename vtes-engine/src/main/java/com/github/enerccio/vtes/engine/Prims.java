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
            "move_counters", "spend_transfers", "abstain");
    static final Set<String> ACTION_MODIFIERS = Set.of("bleed", "stealth", "intercept", "votes");
    static final Set<Type> CHOOSABLE = Set.of(Type.METHUSELAH, Type.CLAN, Type.INT, Type.CARD, Type.MINION, Type.VAMPIRE);

    private Prims() {
    }

    /** Throws {@link Unsupported} if the kernel cannot run the effect. */
    static void check(Ir.Effect e) {
        switch (e) {
            case null -> {
            }
            case Ir.Seq s -> s.steps().forEach(Prims::check);
            case Ir.Together t -> t.parts().forEach(Prims::check);
            case Ir.If i -> {
                check(i.then());
                check(i.otherwise());
            }
            case Ir.Choose c -> {
                if (!CHOOSABLE.contains(c.type())) {
                    throw new Unsupported("choose " + c.type());
                }
                check(c.body());
            }
            case Ir.ForEach f -> {
                if (!CHOOSABLE.contains(f.type())) {
                    throw new Unsupported("for each " + f.type());
                }
                check(f.body());
            }
            case Ir.May m -> check(m.body());
            case Ir.Either x -> x.options().forEach(Prims::check);
            case Ir.Let l -> {
                if (l.value() instanceof Ir.Query q && !q.primitive().name().equals("allocate")) {
                    throw new Unsupported("let of a query");
                }
            }
            case Ir.Lasting l -> {
                // "in this referendum": the political action's referendum, applied as the terms are chosen
                if (!l.scope().equals("referendum")) {
                    throw new Unsupported("lasting " + l.scope());
                }
                check(l.body());
            }
            case Ir.Invoke inv -> {
                String n = inv.primitive().name();
                if (!EFFECTS.contains(n) && !ACTION_MODIFIERS.contains(n)) {
                    throw new Unsupported("primitive " + n);
                }
            }
            default -> throw new Unsupported(e.getClass().getSimpleName());
        }
    }

    /** What an effect does to an action, read before playing it (stealth and intercept only when needed, p. 26). */
    record Shape(int stealth, int intercept, boolean bleed, boolean other, boolean evenIfNotNeeded) {
        Shape plus(Shape o) {
            return new Shape(stealth + o.stealth, intercept + o.intercept, bleed || o.bleed, other || o.other,
                    evenIfNotNeeded || o.evenIfNotNeeded);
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
            default -> new Shape(0, 0, false, true, false);
        };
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
