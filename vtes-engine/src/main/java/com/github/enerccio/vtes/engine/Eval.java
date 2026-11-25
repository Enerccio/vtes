package com.github.enerccio.vtes.engine;

import com.github.enerccio.vtes.cards.CardType;
import com.github.enerccio.vtes.cards.DisciplineLevel;
import com.github.enerccio.vtes.dsl.ir.Ir;

import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Evaluates IR expressions against the game. Values: Integer, Boolean, String (names and constants), {@link Meth},
 * {@link CardRef}, {@link ActionRef}, plus constant values (DisciplineLevel, CardType). Anything the kernel does not
 * know yet throws {@link Unsupported}.
 */
final class Eval {

    record Meth(int seat) {
    }

    record CardRef(int iid) {
    }

    /** The action in progress. */
    record ActionRef() {
    }

    /** An action as a lasting effect remembers it ("cannot perform the same action again"): its identity, see ActionState#key. */
    record ActionKey(String key) {
    }

    /** Damage waiting for damage resolution in combat, on the minion of that side. */
    record DamageRef(int side) {
    }

    /** The referendum in progress. */
    record ReferendumRef() {
    }

    /** Points allocated among Methuselahs ({@code allocate}), by seat. */
    record Alloc(List<Integer> points) {
        int of(int seat) {
            return points.get(seat);
        }
    }

    private Eval() {
    }

    static Object expr(Game g, Ir.Expr e, Map<String, Object> env) {
        return switch (e) {
            case Ir.Const c -> c.value();
            case Ir.Var v -> {
                Object val = env.get(v.name());
                if (val == null) {
                    throw new Unsupported("name " + v.name() + " is not bound here");
                }
                yield val;
            }
            case Ir.Prop p -> prop(g, expr(g, p.target(), env), p, env);
            case Ir.Query q -> switch (q.primitive().name()) {
                case "uncontrolled" -> new Choices.ZoneRef(((Meth) expr(g, q.args().getFirst(), env)).seat(), Zone.UNCONTROLLED);
                case "library" -> new Choices.ZoneRef(((Meth) expr(g, q.args().getFirst(), env)).seat(), Zone.LIBRARY);
                case "torpor" -> new Choices.ZoneRef(-1, Zone.TORPOR);
                default -> throw new Unsupported("query " + q.primitive().name());
            };
            case Ir.Unary u -> u.op().equals("not") ? !bool(g, u.operand(), env) : -integer(g, u.operand(), env);
            case Ir.Binary b -> binary(g, b, env);
            case Ir.In in -> {
                Object v = expr(g, in.value(), env);
                boolean found = false;
                for (Ir.Expr o : in.options()) {
                    found |= Objects.equals(v, expr(g, o, env));
                }
                yield found;
            }
        };
    }

    static boolean bool(Game g, Ir.Expr e, Map<String, Object> env) {
        return (Boolean) expr(g, e, env);
    }

    static int integer(Game g, Ir.Expr e, Map<String, Object> env) {
        return (Integer) expr(g, e, env);
    }

    private static Object binary(Game g, Ir.Binary b, Map<String, Object> env) {
        switch (b.op()) {
            case "and" -> {
                return bool(g, b.left(), env) && bool(g, b.right(), env);
            }
            case "or" -> {
                return bool(g, b.left(), env) || bool(g, b.right(), env);
            }
            case "==" -> {
                return Objects.equals(expr(g, b.left(), env), expr(g, b.right(), env));
            }
            case "!=" -> {
                return !Objects.equals(expr(g, b.left(), env), expr(g, b.right(), env));
            }
            default -> {
            }
        }
        int l = integer(g, b.left(), env);
        int r = integer(g, b.right(), env);
        return switch (b.op()) {
            case "+" -> l + r;
            case "-" -> l - r;
            case "*" -> l * r;
            case "/" -> l / r;
            case "<" -> l < r;
            case "<=" -> l <= r;
            case ">" -> l > r;
            case ">=" -> l >= r;
            default -> throw new Unsupported("operator " + b.op());
        };
    }

    private static Object prop(Game g, Object target, Ir.Prop p, Map<String, Object> env) {
        String name = p.property().name();
        List<Ir.Expr> args = p.args() == null ? List.of() : p.args();
        return switch (target) {
            case Meth m -> switch (name) {
                case "pool" -> g.player(m.seat()).pool;
                case "prey" -> new Meth(g.prey(m.seat()));
                case "predator" -> new Meth(g.predator(m.seat()));
                case "vampire_count" -> {
                    Ir.Expr clan = args.isEmpty() ? null : args.getFirst();
                    Object c = clan == null ? null : expr(g, clan, env);
                    int n = 0;
                    for (Zone z : List.of(Zone.READY, Zone.TORPOR)) {
                        for (int iid : g.player(m.seat()).zone(z)) {
                            List<String> clans = g.program(iid).traits().clans();
                            if (g.isVampire(iid) && (c == null || clans.contains(c))) {
                                n++;
                            }
                        }
                    }
                    yield n;
                }
                default -> throw new Unsupported("methuselah." + name);
            };
            case CardRef c -> card(g, c.iid(), name, args, env);
            case ActionRef a -> action(g, name, args, env);
            case ReferendumRef r -> referendum(g, name, args, env);
            case DamageRef d -> {
                CombatState c = g.combat;
                yield switch (name) {
                    case "target" -> new CardRef(c.minions[d.side()]);
                    case "amount" -> c.normal[d.side()] + c.aggravated[d.side()];
                    case "from_strike" -> c.fromStrike[d.side()];
                    case "weapon_has" -> c.weapon[d.side()] >= 0
                            && g.program(c.weapon[d.side()]).tags().contains(String.valueOf(expr(g, args.getFirst(), env)));
                    default -> throw new Unsupported("damage." + name);
                };
            }
            case Alloc a when name.equals("of") -> a.of(((Meth) expr(g, args.getFirst(), env)).seat());
            default -> throw new Unsupported(name + " of " + target);
        };
    }

    private static Object card(Game g, int iid, String name, List<Ir.Expr> args, Map<String, Object> env) {
        CardInstance c = g.card(iid);
        return switch (name) {
            case "name" -> g.name(iid);
            case "controller" -> new Meth(g.controller(iid));
            case "owner" -> new Meth(c.owner);
            case "locked" -> c.locked;
            case "blood" -> c.counters;
            case "ready" -> c.zone == Zone.READY;
            case "in_torpor" -> c.zone == Zone.TORPOR;
            case "in_combat" -> g.combat != null && g.combat.side(iid) >= 0;
            case "is_vampire" -> g.isVampire(iid);
            case "is_ally" -> g.isAlly(iid);
            case "capacity" -> g.capacity(iid);
            case "clan" -> {
                List<String> clans = g.program(iid).traits().clans();
                yield clans.isEmpty() ? "" : clans.getFirst();
            }
            case "sect" -> Objects.requireNonNullElse(g.program(iid).traits().sect(), "");
            case "has" -> g.has(iid, (DisciplineLevel) expr(g, args.getFirst(), env));
            case "younger_than" -> {
                int other = ((CardRef) expr(g, args.getFirst(), env)).iid();
                yield g.isVampire(iid) && g.isVampire(other) && g.capacity(iid) < g.capacity(other);
            }
            case "card_type" -> {
                List<CardType> types = g.program(iid).traits().types();
                yield types.getFirst();
            }
            case "has_tag" -> g.program(iid).tags().contains(String.valueOf(expr(g, args.getFirst(), env)));
            case "titled" -> g.title(iid) != null;
            case "title" -> Objects.requireNonNullElse(g.title(iid), "");
            default -> throw new Unsupported("card." + name);
        };
    }

    private static Object referendum(Game g, String name, List<Ir.Expr> args, Map<String, Object> env) {
        ReferendumState r = g.referendum;
        if (r == null) {
            throw new Unsupported("no referendum in progress");
        }
        return switch (name) {
            case "passed" -> r.passed;
            case "political" -> r.political;
            case "margin" -> r.votesFor - r.votesAgainst;
            case "has_cast" -> r.hasCast(((CardRef) expr(g, args.getFirst(), env)).iid());
            default -> throw new Unsupported("referendum." + name);
        };
    }

    private static Object action(Game g, String name, List<Ir.Expr> args, Map<String, Object> env) {
        ActionState a = g.action;
        if (a == null) {
            throw new Unsupported("no action in progress");
        }
        return switch (name) {
            case "kind" -> a.kind;
            case "acting" -> new CardRef(a.acting);
            case "target" -> new Meth(a.target);
            case "directed" -> a.directed();
            case "undirected" -> !a.directed();
            case "blocked" -> a.blocked;
            case "bleed_successful" -> a.bleedSuccessful;
            // no card targets yet: a directed action is directed at its target Methuselah only
            case "directed_at" -> a.directed() && a.target == ((Meth) expr(g, args.getFirst(), env)).seat();
            default -> throw new Unsupported("action." + name);
        };
    }
}
