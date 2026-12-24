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
    record ActionKey(String key, int acting, int id) {
    }

    /** Damage waiting for damage resolution in combat, on the minion of that side. */
    record DamageRef(int side) {
    }

    /** The referendum in progress. */
    /** The combat in progress. */
    /** A side's declared strike this round ({@code combat.strike_of(m)}). */
    record StrikeRef(int side) {
    }

    record CombatRef() {
    }

    record ReferendumRef() {
    }

    /** Some cards, as a zone to choose from: the top cards of a library, the cards selected from a zone. */
    record Cards(List<Integer> iids) {
        Cards {
            iids = List.copyOf(iids);
        }
    }

    /** Points allocated among Methuselahs ({@code allocate}), by seat. */
    record Alloc(List<Integer> points, java.util.Map<Integer, Integer> cards) {
        Alloc(List<Integer> points) {
            this(points, java.util.Map.of());
        }

        int of(int seat) {
            return points.get(seat);
        }
    }

    private Eval() {
    }

    static Object expr(Game g, Ir.Expr e, Map<String, Object> env) {
        g.work(1);
        return switch (e) {
            case Ir.Const c -> c.value();
            case Ir.Var v -> {
                Object val = env.get(v.name());
                if (val == null) {
                    throw new Unbound("name " + v.name() + " is not bound here");
                }
                yield val;
            }
            case Ir.Prop p -> prop(g, expr(g, p.target(), env), p, env);
            case Ir.Query q -> switch (q.primitive().name()) {
                case "uncontrolled" -> new Choices.ZoneRef(((Meth) expr(g, q.args().getFirst(), env)).seat(), Zone.UNCONTROLLED);
                case "library" -> new Choices.ZoneRef(((Meth) expr(g, q.args().getFirst(), env)).seat(), Zone.LIBRARY);
                case "crypt" -> new Choices.ZoneRef(((Meth) expr(g, q.args().getFirst(), env)).seat(), Zone.CRYPT);
                case "torpor" -> new Choices.ZoneRef(-1, Zone.TORPOR);
                case "random_monster" -> {
                    int seat = ((Meth) expr(g, q.args().getFirst(), env)).seat();
                    List<Integer> z = g.player(seat).zone(Zone.READY).stream().filter(m -> g.isMinion(m) && monster(g, m)).toList();
                    if (z.isEmpty()) {
                        throw new Unbound("no monster");
                    }
                    yield new CardRef(z.get(g.rng.nextInt(z.size())));
                }
                case "ready_region" -> new Choices.ZoneRef(((Meth) expr(g, q.args().getFirst(), env)).seat(), Zone.READY);
                case "in_combat" -> g.combat != null;
                // until the action is over: its after-resolution effects and its blood hunt are part of it (ANK 20171124)
                case "in_action" -> g.action != null;
                case "in_directed_action" -> g.action != null && g.action.directed();
                case "edge_uncontrolled" -> g.edge == -1;
                case "contested" -> new Choices.ZoneRef(-1, Zone.CONTESTED);
                case "hand" -> new Choices.ZoneRef(((Meth) expr(g, q.args().getFirst(), env)).seat(), Zone.HAND);
                case "ash_heap" -> new Choices.ZoneRef(((Meth) expr(g, q.args().getFirst(), env)).seat(), Zone.ASH_HEAP);
                case "ash_heaps" -> new Choices.ZoneRef(-1, Zone.ASH_HEAP);
                case "ready_regions" -> new Choices.ZoneRef(-1, Zone.READY);
                case "bottom" -> {
                    List<Integer> z = Choices.zoneCards(g, expr(g, q.args().getFirst(), env));
                    if (z.isEmpty()) {
                        throw new Unbound("the bottom card of an empty zone");
                    }
                    yield new CardRef(z.getLast());
                }
                case "top" -> {
                    List<Integer> z = Choices.zoneCards(g, expr(g, q.args().getFirst(), env));
                    if (z.isEmpty()) {
                        throw new Unbound("the top card of an empty zone"); // nothing there: the statement does nothing
                    }
                    yield new CardRef(z.getFirst());
                }
                case "random_card" -> {
                    List<Integer> z = Choices.zoneCards(g, expr(g, q.args().getFirst(), env));
                    if (z.isEmpty()) {
                        throw new Unbound("no card in the zone");
                    }
                    yield new CardRef(z.get(g.rng.nextInt(z.size())));
                }
                case "first_of_type" -> {
                    Object type = expr(g, q.args().get(1), env);
                    String tag = q.args().size() > 2 && q.args().get(2) != null ? String.valueOf(expr(g, q.args().get(2), env)) : null;
                    for (int c : Choices.zoneCards(g, expr(g, q.args().getFirst(), env))) {
                        if (tag != null && !g.program(c).tags().contains(tag)) {
                            continue;
                        }
                        if (g.program(c).traits().types().contains(type) || String.valueOf(g.program(c).traits().types().getFirst()).equals(String.valueOf(type))) {
                            yield new CardRef(c);
                        }
                    }
                    throw new Unbound("no card of that type in the zone");
                }
                case "top_cards" -> {
                    List<Integer> z = Choices.zoneCards(g, expr(g, q.args().getFirst(), env));
                    yield new Cards(z.subList(0, Math.min(z.size(), integer(g, q.args().get(1), env))));
                }
                case "count" -> q.args().size() > 4 && q.args().get(4) != null && bool(g, q.args().get(4), env)
                        ? (int) Choices.zoneCards(g, expr(g, q.args().getFirst(), env)).stream()
                                .filter(i -> CardRegistry.is(g.program(i), com.github.enerccio.vtes.cards.CardType.MASTER)).count()
                        : q.args().size() > 3 && q.args().get(3) != null
                        ? (int) Choices.zoneCards(g, expr(g, q.args().getFirst(), env)).stream()
                                .filter(i -> requiresDiscipline(g, i, expr(g, q.args().get(3), env))).count()
                        : q.args().size() > 2 && q.args().get(2) != null
                        ? (int) Choices.zoneCards(g, expr(g, q.args().getFirst(), env)).stream()
                                .filter(i -> g.name(i).equals(String.valueOf(expr(g, q.args().get(2), env)))).count()
                        : q.args().size() > 1 && q.args().get(1) != null && bool(g, q.args().get(1), env)
                        ? (int) Choices.zoneCards(g, expr(g, q.args().getFirst(), env)).stream()
                                .filter(i -> g.program(i).traits().crypt() && !CardRegistry.is(g.program(i),
                                        com.github.enerccio.vtes.cards.CardType.IMBUED)).count()
                        : Choices.zoneCards(g, expr(g, q.args().getFirst(), env)).size();
                case "diablerist" -> {
                    if (g.wouldBurnBy < 0) {
                        throw new Unbound("no diablerie");
                    }
                    yield new CardRef(g.wouldBurnBy);
                }
                case "ready_named" -> {
                    String want = String.valueOf(expr(g, q.args().getFirst(), env));
                    boolean found = false;
                    for (CardInstance c : g.cards) {
                        found |= c.zone == Zone.READY && g.isVampire(c.iid) && g.name(c.iid).equals(want);
                    }
                    yield found;
                }
                // "not usable if there are any older ready untitled Laibon" (the kholo titles): of that clan
                case "oldest_untitled_capacity" -> {
                    String clan = String.valueOf(expr(g, q.args().getFirst(), env));
                    int best = 0;
                    for (PlayerState p : g.players()) {
                        for (int iid : p.zone(Zone.READY)) {
                            if (g.isVampire(iid) && g.title(iid) == null && "Laibon".equals(g.sect(iid)) && g.clans(iid).contains(clan)) {
                                best = Math.max(best, g.capacity(iid));
                            }
                        }
                    }
                    yield best;
                }
                case "named_in_play" -> {
                    String want = String.valueOf(expr(g, q.args().getFirst(), env));
                    boolean found = false;
                    for (CardInstance c : g.cards) {
                        found |= Game.inPlay(c.zone) && g.name(c.iid).equals(want);
                    }
                    yield found;
                }
                case "count_vampires" -> {
                    Object other = q.args().size() > 0 && q.args().get(0) != null ? expr(g, q.args().get(0), env) : null;
                    boolean ready = q.args().size() > 1 && q.args().get(1) != null && bool(g, q.args().get(1), env);
                    boolean titled = q.args().size() > 2 && q.args().get(2) != null && bool(g, q.args().get(2), env);
                    Object title = q.args().size() > 3 && q.args().get(3) != null ? expr(g, q.args().get(3), env) : null;
                    boolean blackHand = q.args().size() > 4 && q.args().get(4) != null && bool(g, q.args().get(4), env);
                    int n = 0;
                    for (int seat : g.alive()) {
                        if (other instanceof Meth m && m.seat() == seat) {
                            continue;
                        }
                        for (Zone z : ready ? List.of(Zone.READY) : List.of(Zone.READY, Zone.TORPOR)) {
                            for (int v : g.player(seat).zone(z)) {
                                if (g.isVampire(v) && (!titled || g.title(v) != null) && (!blackHand || g.blackHand(v))
                                        && (title == null || title.toString().equalsIgnoreCase(String.valueOf(g.title(v))))) {
                                    n++;
                                }
                            }
                        }
                    }
                    yield n;
                }
                case "gehenna_events" -> g.gehennaEvents();
                case "oldest_ready_capacity" -> {
                    String clan = String.valueOf(expr(g, q.args().getFirst(), env));
                    int best = 0;
                    for (int iid : Abilities.inPlay(g)) {
                        if (g.card(iid).zone == Zone.READY && g.isVampire(iid) && g.clans(iid).contains(clan)) {
                            best = Math.max(best, g.capacity(iid));
                        }
                    }
                    yield best;
                }
                case "anyone" -> new Meth(Abilities.ANYONE);
                case "actions_this_turn" -> g.actionsThisTurn();
                case "gehenna_cards" -> {
                    int of = q.args().size() > 0 && q.args().get(0) != null ? ((Meth) expr(g, q.args().get(0), env)).seat() : -1;
                    int other = q.args().size() > 1 && q.args().get(1) != null ? ((Meth) expr(g, q.args().get(1), env)).seat() : -1;
                    int n = 0;
                    for (CardInstance c : g.cards) {
                        if (Game.inPlay(c.zone) && g.program(c.iid).tags().contains("gehenna")) {
                            int ctl = g.controller(c.iid);
                            if ((of < 0 || ctl == of) && (other < 0 || ctl != other)) {
                                n++;
                            }
                        }
                    }
                    yield n;
                }
                // "non-derivative hunting grounds controlled by other Methuselahs" (Poacher's Hunting Ground)
                // "+1 bleed for each unique hunting ground in play" (Santaleous)
                case "tagged_in_play" -> {
                    String tag = String.valueOf(expr(g, q.args().getFirst(), env)).replace("#", "");
                    boolean unique = q.args().size() > 1 && q.args().get(1) != null && bool(g, q.args().get(1), env);
                    int n = 0;
                    for (int iid : Abilities.inPlay(g)) {
                        Ir.CardProgram p = g.program(iid);
                        if (p.tags().contains(tag) && (!unique || p.tags().contains("unique"))) {
                            n++;
                        }
                    }
                    yield n;
                }
                case "referendum_under_way" -> g.referendum != null && !g.referendum.resolved;
                case "others_tagged" -> {
                    String tag = String.valueOf(expr(g, q.args().getFirst(), env)).replace("#", "");
                    String except = q.args().size() > 1 && q.args().get(1) != null
                            ? String.valueOf(expr(g, q.args().get(1), env)).replace("#", "") : null;
                    int you = ((Meth) env.get("you")).seat();
                    int n = 0;
                    for (int iid : Abilities.inPlay(g)) {
                        Ir.CardProgram p = g.program(iid);
                        if (g.controller(iid) != you && p.tags().contains(tag) && (except == null || !p.tags().contains(except))) {
                            n++;
                        }
                    }
                    yield n;
                }
                case "count_with_counters" -> {
                    String kind = String.valueOf(expr(g, q.args().getFirst(), env));
                    yield (int) g.cards.stream().filter(c -> g.isVampire(c.iid) && Game.inPlay(c.zone)
                            && c.kinds.getOrDefault(kind, 0) > 0).count();
                }
                case "events" -> {
                    List<Integer> ev = new java.util.ArrayList<>(g.events());
                    if (!q.args().isEmpty() && q.args().getFirst() != null) {
                        ev.remove(Integer.valueOf(((CardRef) expr(g, q.args().getFirst(), env)).iid()));
                    }
                    yield new Cards(ev);
                }
                case "stored" -> new Cards(List.copyOf(g.card(((CardRef) expr(g, q.args().getFirst(), env)).iid()).stored));
                case "methuselah_count" -> g.alive().size();
                // -1 while the Edge is in the central area: no seat, so an ability "by" it is offered to nobody
                case "edge_holder" -> new Meth(g.edge);
                case "in_phase" -> g.phase.name().equalsIgnoreCase(String.valueOf(expr(g, q.args().get(0), env)))
                        && g.turnPlayer == ((Meth) expr(g, q.args().get(1), env)).seat();
                case "minion", "vampire" -> expr(g, q.args().getFirst(), env);
                case "equip_action_with" -> g.action != null && g.action.kind.equals("equip")
                        && g.action.card == ((CardRef) expr(g, q.args().getFirst(), env)).iid();
                case "whose_turn" -> {
                    yield new Meth(g.turnPlayer);
                }
                case "red_list_count" -> {
                    int n = 0;
                    for (int s = 0; s < g.players.size(); s++) {
                        for (Zone z : List.of(Zone.READY, Zone.TORPOR)) {
                            for (int iid : g.player(s).zone(z)) {
                                n += g.isMinion(iid) && g.redList(iid) ? 1 : 0;
                            }
                        }
                    }
                    yield n;
                }
                case "count_name" -> {
                    Choices.ZoneRef z = (Choices.ZoneRef) expr(g, q.args().getFirst(), env);
                    String nm = String.valueOf(expr(g, q.args().get(1), env));
                    yield (int) g.player(z.seat()).zone(z.zone()).stream().filter(i -> g.name(i).equals(nm)).count();
                }
                case "count_named" -> {
                    Choices.ZoneRef z = (Choices.ZoneRef) expr(g, q.args().getFirst(), env);
                    String nm = g.name(((CardRef) expr(g, q.args().get(1), env)).iid());
                    yield (int) g.player(z.seat()).zone(z.zone()).stream().filter(i -> g.name(i).equals(nm)).count();
                }
                case "acting_minion" -> {
                    if (g.action == null) {
                        throw new Unbound("no action is under way");
                    }
                    yield new CardRef(g.action.acting);
                }
                case "empty_crypts" -> (int) g.alive().stream().filter(s -> g.player(s).zone(Zone.CRYPT).isEmpty()).count();
                case "die_roll" -> {
                    int sides = Math.max(1, ((Number) expr(g, q.args().getFirst(), env)).intValue());
                    int roll = 1 + g.rng.nextInt(sides);
                    g.log("the die rolls " + roll);
                    yield roll;
                }
                case "coin_flip" -> {
                    boolean heads = g.rng.nextInt(2) == 0;
                    g.log("the coin comes up " + (heads ? "heads" : "tails"));
                    yield heads;
                }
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

    /** The card's requirement names the sect, or a title of it (a baron is an Anarch title). */
    static boolean requiresSect(Ir.CardProgram program, String s) {
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("Requires (an? [^.]*)\\.").matcher(program.traits().text());
        boolean found = false;
        while (m.find()) {
            String req = m.group(1);
            // "Requires an anarch" (Blade Clot) as "Requires an Anarch"
            found |= req.toLowerCase(java.util.Locale.ROOT).contains(s.toLowerCase(java.util.Locale.ROOT))
                    || s.equals("Anarch") && req.matches(".*\\bbarons?\\b.*");
        }
        return found;
    }

    static boolean bool(Game g, Ir.Expr e, Map<String, Object> env) {
        return (Boolean) expr(g, e, env);
    }

    static int integer(Game g, Ir.Expr e, Map<String, Object> env) {
        return (Integer) expr(g, e, env);
    }

    /** Numbers go up to this, and as far below zero (ENGINE-CONV-043). */
    static final int MOST = 1_000_000;

    private static int within(long n) {
        return (int) Math.max(-MOST, Math.min(MOST, n));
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
            case "+" -> within((long) l + r);
            case "-" -> within((long) l - r);
            case "*" -> within((long) l * r);
            case "/" -> {
                if (r == 0) {
                    throw new Unsupported("division by zero");
                }
                yield within((long) l / r);
            }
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
        if (target instanceof Meth m && m.seat() < 0) {
            // a Methuselah who isn't there (the prey of the last one left): nothing to read
            return switch (p.property().result()) {
                case INT -> 0;
                case BOOL -> false;
                case METHUSELAH -> new Meth(-1);
                default -> throw new Unbound(name + " of no Methuselah");
            };
        }
        return switch (target) {
            case Meth m -> switch (name) {
                case "pool" -> g.player(m.seat()).pool;
                case "bleeds_blocked" -> g.player(m.seat()).bleedsBlocked;
                case "prey" -> new Meth(g.prey(m.seat()));
                case "predator" -> new Meth(g.predator(m.seat()));
                case "oldest_capacity" -> {
                    Object clan = args.isEmpty() || args.getFirst() == null ? null : expr(g, args.getFirst(), env);
                    int best = 0;
                    for (int iid : g.player(m.seat()).zone(Zone.READY)) {
                        if (g.isVampire(iid) && (clan == null || g.clans(iid).contains(clan))) {
                            best = Math.max(best, g.capacity(iid));
                        }
                    }
                    yield best;
                }
                case "controls_prince_of" -> {
                    String city = String.valueOf(expr(g, args.getFirst(), env));
                    List<Statics.Effect> all = Statics.all(g);
                    boolean found = false;
                    for (int iid : g.player(m.seat()).zone(Zone.READY)) {
                        Game.Held h = g.isVampire(iid) ? g.held(all, iid) : null;
                        found |= h != null && "prince".equals(g.title(iid)) && city.equals(h.city());
                    }
                    yield found;
                }
                case "controls_named" -> {
                    // a vampire of that name the Methuselah controls, ready or in torpor (Betrayer)
                    String wanted = String.valueOf(expr(g, args.getFirst(), env));
                    boolean found = false;
                    boolean readyOnly = args.size() > 1 && args.get(1) != null && bool(g, args.get(1), env);
                    for (Zone z : readyOnly ? List.of(Zone.READY) : List.of(Zone.READY, Zone.TORPOR)) {
                        for (int iid : g.player(m.seat()).zone(z)) {
                            found |= g.isVampire(iid) && g.name(iid).equals(wanted);
                        }
                    }
                    yield found;
                }
                case "vampire_count" -> {
                    Ir.Expr clan = args.isEmpty() ? null : args.getFirst();
                    Object c = clan == null ? null : expr(g, clan, env);
                    Object notSect = args.size() > 1 && args.get(1) != null ? expr(g, args.get(1), env) : null;
                    int n = 0;
                    for (Zone z : List.of(Zone.READY, Zone.TORPOR)) {
                        for (int iid : g.player(m.seat()).zone(z)) {
                            List<String> clans = g.clans(iid);
                            if (g.isVampire(iid) && (c == null || clans.contains(c))
                                    && (notSect == null || !notSect.equals(g.sect(iid)))) {
                                n++;
                            }
                        }
                    }
                    yield n;
                }
                case "torpor_vampires" -> (int) g.player(m.seat()).zone(Zone.TORPOR).stream().filter(g::isVampire).count();
                case "has_edge" -> g.edge == m.seat();
                case "used_discard_action" -> g.turnPlayer == m.seat() && g.discardActionUsed;
                case "victory_points" -> g.player(m.seat()).vp.whole();
                case "ready_minions" -> (int) g.player(m.seat()).zone(Zone.READY).stream().filter(g::isMinion).count();
                case "ready_unlocked_minions" -> (int) g.player(m.seat()).zone(Zone.READY).stream()
                        .filter(x -> g.isMinion(x) && !g.card(x).locked).count();
                // "if you control a locked minion" (Elen Kamjian): in the ready region or torpor
                case "locked_minions" -> (int) java.util.stream.Stream.of(Zone.READY, Zone.TORPOR)
                        .flatMap(z -> g.player(m.seat()).zone(z).stream()).filter(x -> g.isMinion(x) && g.card(x).locked).count();
                case "imbued_in_play" -> java.util.stream.IntStream.range(0, g.players.size()).anyMatch(s -> !g.player(s).ousted
                        && g.player(s).zone(Zone.READY).stream().anyMatch(g::isImbued)) ? 1 : 0;
                case "ready_imbued" -> (int) g.player(m.seat()).zone(Zone.READY).stream().filter(g::isImbued).count();
                case "ready_clans" -> (int) g.player(m.seat()).zone(Zone.READY).stream().filter(g::isVampire)
                        .flatMap(v -> g.clans(v).stream()).distinct().count();
                // only the minions controlled now: one burned or stolen since doesn't count (Loner, LSJ 20060616-1)
                case "actions_this_turn" -> g.cards.stream().filter(c -> c.actionsTurn == g.turnNumber && Game.inPlay(c.zone)
                                && g.controller(c.iid) == m.seat())
                        .mapToInt(c -> c.actionsCount).sum();
                case "hunted_since_turn_of" -> {
                    int previous = g.player(((Meth) expr(g, args.getFirst(), env)).seat()).previousTurn;
                    yield g.cards.stream().anyMatch(c -> c.huntSuccessTurn > previous && c.huntSuccessTurn >= 0
                            && Game.inPlay(c.zone) && g.controller(c.iid) == m.seat());
                }
                case "vampires_with_counters" -> {
                    String kind = String.valueOf(expr(g, args.getFirst(), env));
                    yield (int) java.util.stream.Stream.of(Zone.READY, Zone.TORPOR).flatMap(z -> g.player(m.seat()).zone(z).stream())
                            .filter(v -> g.isVampire(v) && g.card(v).kinds.getOrDefault(kind, 0) > 0).count();
                }
                case "hand_size" -> g.handSize(m.seat());
                case "infernal_vampires" -> (int) java.util.stream.Stream.of(Zone.READY, Zone.TORPOR)
                        .flatMap(z -> g.player(m.seat()).zone(z).stream())
                        .filter(i -> g.isVampire(i) && g.infernal(i)).count();
                case "ready_vampires" -> {
                    Object clan = args.size() > 0 && args.get(0) != null ? expr(g, args.get(0), env) : null;
                    Object sect = args.size() > 1 && args.get(1) != null ? expr(g, args.get(1), env) : null;
                    Object title = args.size() > 2 && args.get(2) != null ? expr(g, args.get(2), env) : null;
                    boolean unique = args.size() > 3 && args.get(3) != null && bool(g, args.get(3), env);
                    boolean titled = args.size() > 4 && args.get(4) != null && bool(g, args.get(4), env);
                    int older = args.size() > 5 && args.get(5) != null ? ((CardRef) expr(g, args.get(5), env)).iid() : -1;
                    boolean bh = args.size() > 6 && args.get(6) != null && bool(g, args.get(6), env);
                    boolean seraph = args.size() > 7 && args.get(7) != null && bool(g, args.get(7), env);
                    int minCap = args.size() > 8 && args.get(8) != null ? integer(g, args.get(8), env) : 0;
                    boolean unlocked = args.size() > 9 && args.get(9) != null && bool(g, args.get(9), env);
                    boolean infernal = args.size() > 10 && args.get(10) != null && bool(g, args.get(10), env);
                    // path: only Sabbat vampires following it (Privileged Position)
                    String path = args.size() > 11 && args.get(11) != null ? String.valueOf(expr(g, args.get(11), env)) : null;
                    boolean torpor = args.size() > 12 && args.get(12) != null && bool(g, args.get(12), env);
                    List<Integer> region = new java.util.ArrayList<>(g.player(m.seat()).zone(Zone.READY));
                    if (torpor) {
                        region.addAll(g.player(m.seat()).zone(Zone.TORPOR));
                    }
                    int n = 0;
                    for (int iid : region) {
                        if (g.isVampire(iid) && (clan == null || g.clans(iid).contains(clan)) && (!bh || g.blackHand(iid)) && (!seraph || g.seraph(iid))
                                && (sect == null || sect.equals(g.sect(iid)))
                                && (title == null || title.equals(g.title(iid)))
                                && (!titled || g.title(iid) != null)
                                && (older < 0 || g.capacity(iid) < g.capacity(older))
                                && g.capacity(iid) >= minCap && (!unlocked || !g.card(iid).locked)
                                && (!infernal || g.infernal(iid)) && (path == null || g.follows(iid, path))
                                && (!unique || g.unique(iid))) {
                            n++;
                        }
                    }
                    yield n;
                }
                // "a Methuselah who has received a victory point since your last turn" (Lextalionis): from the end of
                // that Methuselah's previous turn to now, as diablerized_since_turn_of
                // "who has attempted an unsuccessful bleeding action since your last turn" (Donatien)
                case "failed_bleed_since_turn_of" -> g.player(m.seat()).failedBleedTurn >= 0
                        && g.player(m.seat()).failedBleedTurn > g.player(((Meth) expr(g, args.getFirst(), env)).seat()).previousTurn;
                case "vp_since_turn_of" -> g.player(m.seat()).vpTurn >= 0
                        && g.player(m.seat()).vpTurn > g.player(((Meth) expr(g, args.getFirst(), env)).seat()).previousTurn;
                case "action_modifiers_in_hand" -> (int) g.player(m.seat()).zone(Zone.HAND).stream()
                        .filter(x -> CardRegistry.is(g.program(x), CardType.ACTION_MODIFIER)).count();
                // "if you played a Hanging Fermata during your previous turn"
                case "played_named_last_turn" -> g.player(m.seat()).previousTurn >= 0 && g.player(m.seat()).playedNames
                        .contains(expr(g, args.getFirst(), env) + "@" + g.player(m.seat()).previousTurn);
                case "copies_controlled" -> {
                    String n = g.name(((CardRef) expr(g, args.getFirst(), env)).iid());
                    int count = 0;
                    for (int iid : Abilities.inPlay(g)) {
                        if (g.controller(iid) == m.seat() && g.name(iid).equals(n)) {
                            count++;
                        }
                    }
                    yield count;
                }
                case "exempt_from" -> g.player(m.seat()).exempt.contains(((CardRef) expr(g, args.getFirst(), env)).iid());
                // minions: vampires and allies, ready or in torpor (retainers are not minions)
                case "allies_and_retainers" -> {
                    int n = 0;
                    for (int iid : Abilities.inPlay(g)) {
                        if (g.controller(iid) == m.seat() && (g.isAlly(iid)
                                || CardRegistry.is(g.program(iid), CardType.RETAINER))) {
                            n++;
                        }
                    }
                    yield n;
                }
                case "others_control_kind" -> {
                    String kind = String.valueOf(expr(g, args.getFirst(), env)).toLowerCase(java.util.Locale.ROOT);
                    boolean found = false;
                    for (int s = 0; s < g.players.size(); s++) {
                        if (s == m.seat()) {
                            continue;
                        }
                        for (Zone z : List.of(Zone.READY, Zone.TORPOR)) {
                            for (int iid : g.player(s).zone(z)) {
                                found |= g.isMinion(iid) && firstSentence(g, iid).contains(kind);
                            }
                        }
                    }
                    yield found;
                }
                case "minion_count" -> {
                    int n = 0;
                    for (Zone z : List.of(Zone.READY, Zone.TORPOR)) {
                        for (int iid : g.player(m.seat()).zone(z)) {
                            if (g.isMinion(iid)) {
                                n++;
                            }
                        }
                    }
                    yield n;
                }
                case "vampires_with" -> {
                    Integer min = args.size() > 0 && args.get(0) != null ? integer(g, args.get(0), env) : null;
                    Integer max = args.size() > 1 && args.get(1) != null ? integer(g, args.get(1), env) : null;
                    boolean readyOnly = args.size() > 2 && args.get(2) != null && bool(g, args.get(2), env);
                    String sect = args.size() > 3 && args.get(3) != null ? String.valueOf(expr(g, args.get(3), env)) : null;
                    int n = 0;
                    for (Zone z : readyOnly ? List.of(Zone.READY) : List.of(Zone.READY, Zone.TORPOR)) {
                        for (int iid : g.player(m.seat()).zone(z)) {
                            int cap = g.isVampire(iid) ? g.capacity(iid) : -1;
                            if (cap >= 0 && (min == null || cap >= min) && (max == null || cap <= max)
                                    && (sect == null || sect.equals(g.sect(iid)))) {
                                n++;
                            }
                        }
                    }
                    yield n;
                }
                // cards with the tag in play that the Methuselah controls ("while you control no locations": Neserian)
                case "controls_type" -> {
                    String type = String.valueOf(expr(g, args.getFirst(), env));
                    int n = 0;
                    for (int iid : Abilities.inPlay(g)) {
                        if (g.controller(iid) == m.seat() && g.program(iid).traits().types().stream()
                                .anyMatch(t -> t.name().equalsIgnoreCase(type) || String.valueOf(t).equalsIgnoreCase(type))) {
                            n++;
                        }
                    }
                    yield n;
                }
                case "controls_tagged" -> {
                    String tag = String.valueOf(expr(g, args.getFirst(), env)).replace("#", "");
                    int n = 0;
                    for (int iid : Abilities.inPlay(g)) {
                        if (g.controller(iid) == m.seat() && g.program(iid).tags().contains(tag)) {
                            n++;
                        }
                    }
                    yield n;
                }
                case "ousted" -> g.player(m.seat()).ousted;
                case "played_master_from_hand" -> g.player(m.seat()).masterFromHandTurn == g.turnNumber;
                case "contests_with" -> {
                    int other = ((Meth) expr(g, args.getFirst(), env)).seat();
                    boolean vampire = args.size() > 1 && args.get(1) != null && bool(g, args.get(1), env);
                    boolean found = false;
                    for (int x : g.player(m.seat()).zone(Zone.CONTESTED)) {
                        for (int y : g.player(other).zone(Zone.CONTESTED)) {
                            found |= other != m.seat() && g.name(x).equals(g.name(y)) && (!vampire || g.isVampire(x));
                        }
                    }
                    yield found;
                }
                case "marked_by_named" -> {
                    String named = String.valueOf(expr(g, args.getFirst(), env));
                    boolean found = false;
                    for (int other : Abilities.inPlay(g)) {
                        found |= g.name(other).equals(named) && g.card(other).markedSeat == m.seat();
                    }
                    yield found;
                }
                default -> throw new Unsupported("methuselah." + name);
            };
            case CardRef c -> card(g, c.iid(), name, args, env);
            // while that action runs, its acting minion as it is now (Mask of a Thousand Faces: Ministry, ANK 20190416)
            case ActionKey k when name.equals("acting") -> new CardRef(g.action != null && g.action.id == k.id() ? g.action.acting
                    : k.acting());
            case ActionRef a -> action(g, name, args, env);
            case ReferendumRef r -> referendum(g, name, args, env);
            case CombatRef r -> {
                // a combat just ended is still read by its "after the combat ends" effects
                CombatState c = g.combat != null ? g.combat : g.lastCombat;
                if (c == null) {
                    throw new Unsupported("combat outside combat");
                }
                yield switch (name) {
                    case "involves" -> c.side(((CardRef) expr(g, args.getFirst(), env)).iid()) >= 0;
                    case "opponent_of" -> {
                        int m = ((CardRef) expr(g, args.getFirst(), env)).iid();
                        if (c.side(m) < 0) {
                            throw new Unbound(g.name(m) + " is not in the combat"); // no opponent: names nothing
                        }
                        yield new CardRef(c.opponent(m));
                    }
                    case "acting" -> new CardRef(c.minions[0]);
                    case "range" -> c.longRange ? "long" : "close";
                    case "round" -> c.round;
                    case "range_set" -> c.rangeSet;
                    case "queued" -> c.queued;
                    case "previous_range" -> c.prevLongRange ? "long" : "close";
                    case "minion_of" -> {
                        int seat = ((Meth) expr(g, args.getFirst(), env)).seat();
                        for (int mm : c.minions) {
                            if (g.controller(mm) == seat) {
                                yield new CardRef(mm);
                            }
                        }
                        throw new Unbound("no combatant of that Methuselah");
                    }
                    case "pending_combat" -> !g.combatsAfter.isEmpty() || g.combatAfterAction();
                    case "ready_at_end" -> c.readyAtEnd.contains(((CardRef) expr(g, args.getFirst(), env)).iid());
                    case "from_block_by" -> c.blockedBy >= 0 && c.blockedBy == ((CardRef) expr(g, args.getFirst(), env)).iid();
                    case "from_bleed_against" -> g.action != null && g.action.kind().equals("bleed")
                            && g.action.target() == ((Meth) expr(g, args.getFirst(), env)).seat();
                    case "aim_of" -> {
                        int side = c.side(((CardRef) expr(g, args.getFirst(), env)).iid());
                        yield side < 0 ? 0 : c.aim[side];
                    }
                    case "inflicting" -> {
                        int side = c.side(((CardRef) expr(g, args.getFirst(), env)).iid());
                        yield side < 0 || !c.fromStrike[1 - side] ? 0 : Math.max(0, c.normal[1 - side] + c.aggravated[1 - side]
                                - c.environmental[1 - side]);
                    }
                    case "from_directed_action" -> g.action != null && g.action.directed();
                    case "from_action" -> g.action != null && g.action.kind().equals(String.valueOf(expr(g, args.getFirst(), env)));
                    case "blocker_had" -> c.blockerCards.contains(((CardRef) expr(g, args.getFirst(), env)).iid());
                    case "strike_of" -> {
                        int side = c.side(((CardRef) expr(g, args.getFirst(), env)).iid());
                        if (side < 0 || c.declared[side] == null) {
                            throw new Unbound("no declared strike");
                        }
                        yield new StrikeRef(side);
                    }
                    case "damage_last_round" -> {
                        int sd = c.side(((CardRef) expr(g, args.getFirst(), env)).iid());
                        yield sd < 0 ? 0 : c.lastRoundTaken[sd];
                    }
                    // the damage the minion dealt the other this round, before prevention (Revelation of Wrath)
                    case "damage_dealt_by", "aggravated_dealt_by" -> {
                        int sd = c.side(((CardRef) expr(g, args.getFirst(), env)).iid());
                        yield sd < 0 ? 0 : name.equals("damage_dealt_by") ? c.roundDealtTo[1 - sd] : c.roundAggTo[1 - sd];
                    }
                    // the combatant played a card requiring the Discipline in the current action (Ossian: whatever the action)
                    case "played_named" -> {
                        String named = String.valueOf(expr(g, args.getFirst(), env));
                        if (args.size() > 1 && args.get(1) != null) {
                            String key = named + "#" + ((CardRef) expr(g, args.get(1), env)).iid() + "#" + c.round;
                            yield (int) c.playedNames.stream().filter(key::equals).count();
                        }
                        yield (int) c.playedNames.stream().filter(named::equals).count();
                    }
                    case "used_discipline" -> g.action != null && g.action.disciplines.contains(
                            ((CardRef) expr(g, args.getFirst(), env)).iid() + ":" + ((DisciplineLevel) expr(g, args.get(1), env)).discipline().name());
                    // the blood the minion burned this round to mend damage or prevent destruction (Ossian)
                    case "mend_blood_of" -> {
                        int sd = c.side(((CardRef) expr(g, args.getFirst(), env)).iid());
                        yield sd < 0 ? 0 : c.roundMendBlood[sd];
                    }
                    case "damage_this_round" -> {
                        int sd = c.side(((CardRef) expr(g, args.getFirst(), env)).iid());
                        yield sd < 0 ? 0 : c.roundTaken[sd];
                    }
                    // a minion not in this combat has inflicted and lost nothing in it
                    case "additional" -> c.additionalPair;
                    case "damage_inflicted_by" -> {
                        int sd = c.side(((CardRef) expr(g, args.getFirst(), env)).iid());
                        yield sd < 0 ? 0 : c.inflicted[sd];
                    }
                    case "inflicted_in_combat_by" -> c.inflictedBy.getOrDefault(((CardRef) expr(g, args.getFirst(), env)).iid(), 0);
                    case "damage_taken_by" -> c.damageTaken.getOrDefault(((CardRef) expr(g, args.getFirst(), env)).iid(), 0);
                    case "blood_lost_to_damage" -> {
                        int sd = c.side(((CardRef) expr(g, args.getFirst(), env)).iid());
                        yield sd < 0 ? 0 : c.bloodLost[sd];
                    }
                    case "stole_from" -> {
                        int sd = c.side(((CardRef) expr(g, args.getFirst(), env)).iid());
                        int vs = c.side(((CardRef) expr(g, args.get(1), env)).iid());
                        yield sd >= 0 && vs >= 0 && sd != vs && c.roundStole[sd] > 0;
                    }
                    case "burned" -> c.burned.contains(((CardRef) expr(g, args.getFirst(), env)).iid());
                    default -> throw new Unsupported("combat." + name);
                };
            }
            case StrikeRef s -> {
                CombatState c = g.combat;
                if (c == null) {
                    throw new Unbound("no combat");
                }
                yield switch (name) {
                    case "declared_aggravated" -> CombatTask.declaredAggravated(g, c, s.side());
                    case "effective_at_range" -> CombatTask.rangeOk(g, c, c.declared[s.side()]);
                    case "hand" -> CombatTask.handStrike(g, c, s.side());
                    case "ranged" -> c.declared[s.side()] != null && !c.declared[s.side()].equals("hand")
                            && CombatTask.ranged(CombatTask.strikeOf(g, c.declared[s.side()]).range());
                    case "dodge" -> c.declared[s.side()] != null && !c.declared[s.side()].equals("hand")
                            && Prims.contains(CombatTask.strikeOf(g, c.declared[s.side()]).play().effect(), "dodge");
                    case "ends_combat" -> c.declared[s.side()] != null && !c.declared[s.side()].equals("hand")
                            && CombatTask.combatEnds(CombatTask.strikeOf(g, c.declared[s.side()]).play().effect());
                    case "melee" -> {
                        int w = CombatTask.strikeWeapon(g, c, s.side());
                        yield w >= 0 && g.program(w).tags().contains("melee");
                    }
                    // the declared strike comes from a card requiring the Discipline (Valerius Maior: "a strike that
                    // requires Thaumaturgy")
                    case "requires_discipline" -> {
                        String d = c.declared[s.side()];
                        if (d == null || d.equals("hand")) {
                            yield false;
                        }
                        int src = CombatTask.sourceCard(d);
                        Ir.CardProgram sp = g.program(src);
                        String want = ((DisciplineLevel) expr(g, args.getFirst(), env)).discipline().name();
                        yield !sp.modes().isEmpty() && sp.modes().get(Math.min(Math.max(g.card(src).mode, 0), sp.modes().size() - 1))
                                .selector().disciplines().stream().anyMatch(l -> l.discipline().name().equals(want));
                    }
                    case "weapon" -> {
                        int w = CombatTask.strikeWeapon(g, c, s.side());
                        if (w < 0) {
                            throw new Unbound("no weapon");
                        }
                        yield new CardRef(w);
                    }
                    default -> throw new Unsupported("strike." + name);
                };
            }
            case DamageRef d -> {
                CombatState c = g.combat;
                yield switch (name) {
                    case "target" -> new CardRef(c.minions[d.side()]);
                    case "amount" -> c.normal[d.side()] + c.aggravated[d.side()];
                    case "aggravated" -> c.aggravated[d.side()];
                    case "from_strike" -> c.fromStrike[d.side()];
                    // the round's initial strike, not an additional one (Superior Mettle [FOR])
                    case "initial" -> c.fromStrike[d.side()] && !c.additionalPair;
                    case "weapon_has" -> c.weapon[d.side()] >= 0
                            && g.program(c.weapon[d.side()]).tags().contains(String.valueOf(expr(g, args.getFirst(), env)));
                    default -> throw new Unsupported("damage." + name);
                };
            }
            case Alloc a when name.equals("of") -> a.of(((Meth) expr(g, args.getFirst(), env)).seat());
            case Alloc a when name.equals("of_card") -> a.cards().getOrDefault(((CardRef) expr(g, args.getFirst(), env)).iid(), 0);
            default -> throw new Unsupported(name + " of " + target);
        };
    }

    /** A card's property with no arguments (for tests and tools). */
    static Object cardProperty(Game g, int iid, String name) {
        return card(g, iid, name, List.of(), new java.util.HashMap<>());
    }

    private static Object card(Game g, int iid, String name, List<Ir.Expr> args, Map<String, Object> env) {
        if (iid < 0) {
            // a card named by something that names none (a mark never set): nothing, as any other unbound name
            throw new Unbound("no card for ." + name);
        }
        CardInstance c = g.card(iid);
        return switch (name) {
            case "name" -> g.name(iid);
            case "controller" -> new Meth(g.controller(iid));
            case "owner" -> new Meth(c.owner);
            case "locked" -> c.locked;
            case "blood" -> c.counters;
            case "starting_life" -> Rearrange.startingLife(g, iid);
            case "became_vampire" -> c.minted != null;
            case "became_ally" -> c.mintedAlly != null;
            case "ready" -> c.zone == Zone.READY;
            case "unlocked_at_turn_start" -> g.unlockedAtTurnStart.contains(iid);
            case "held_locked" -> Statics.doesNotUnlock(g, iid);
            case "in_torpor" -> c.zone == Zone.TORPOR;
            // a combat that has ended (Rötschreck's "Combat ends.") holds no one, though its task is still winding up
            case "in_combat" -> g.combat != null && !g.combat.ended && g.combat.side(iid) >= 0;
            case "equipped" -> g.card(iid).attached.stream()
                    .anyMatch(e -> (CardRegistry.is(g.program(e), com.github.enerccio.vtes.cards.CardType.EQUIPMENT)
                            || g.program(e).tags().contains("represents_equipment"))
                            && !g.program(e).tags().contains("not_equipment_in_play"));
            case "going_to_torpor" -> g.combat != null && (g.combat.toTorpor.contains(iid) || g.combat.torporCandidate == iid);
            case "being_burned" -> g.combat != null && g.combat.burned.contains(iid);
            // a card attempting to block as a vampire (Unleash Hell's Fury) is one during that attempt (LSJ 19970707)
            case "is_vampire" -> g.isVampire(iid)
                    || g.action != null && g.action.blocker == iid && !g.isMinion(iid) && g.blocksAsVampire(iid) >= 0;
            case "is_ally" -> g.isAlly(iid);
            case "is_imbued" -> g.isImbued(iid);
            case "monster" -> monster(g, iid);
            case "conviction" -> g.conviction(iid);
            case "incapacitated" -> c.zone == Zone.INCAPACITATED;
            case "capacity" -> capacityFor(g, iid, env);
            case "clan" -> {
                if (g.clanSectProbe != null && g.clanSectProbe.startsWith(iid + "|")) {
                    yield g.clanSectProbe.split("\\|")[2]; // as if of the required clan (Mata Hari)
                }
                List<String> clans = g.clans(iid);
                yield clans.isEmpty() ? "" : clans.getFirst();
            }
            case "sect" -> {
                if (g.clanSectProbe != null && g.clanSectProbe.startsWith(iid + "|")) {
                    yield g.clanSectProbe.split("\\|")[1];
                }
                // a card played meeting a title "as if" (Vlad Tepes): of that title's sect for its effects (LSJ 20050128)
                if (env.get("self") instanceof CardRef self && g.titleGrants.getOrDefault(self.iid(), "").startsWith(iid + ":")) {
                    String sect = CardPlays.titleSect(g.titleGrants.get(self.iid()).substring((iid + ":").length()));
                    if (sect != null) {
                        yield sect;
                    }
                }
                yield g.sect(iid);
            }
            case "has" -> {
                DisciplineLevel l = (DisciplineLevel) expr(g, args.getFirst(), env);
                Boolean asIf = l.discipline() == com.github.enerccio.vtes.cards.Discipline.FLIGHT ? asIfTrait(g, iid, "flight", env) : null;
                yield asIf != null ? asIf : g.has(iid, l);
            }
            case "may_hold" -> Rearrange.mayHold(g, ((CardRef) expr(g, args.getFirst(), env)).iid(), iid);
            case "younger_than" -> {
                int other = ((CardRef) expr(g, args.getFirst(), env)).iid();
                // an imbued's starting life read as its capacity, for blind crypt effects (the imbued appendix; Soul Gem, LSJ 20060323)
                yield (g.isVampire(iid) || g.isImbued(iid)) && g.isVampire(other) && capacityFor(g, iid, env) < capacityFor(g, other, env);
            }
            case "card_type" -> {
                if (Game.inPlay(c.zone) && g.program(iid).tags().contains("not_equipment_in_play")) {
                    yield "Location"; // "while in play, this card does not count as equipment" (Living Manse)
                }
                List<CardType> types = g.program(iid).traits().types();
                yield types.getFirst();
            }
            case "enslaved_to" -> {
                String clan = String.valueOf(expr(g, args.getFirst(), env)).replace('_', ' ');
                String text = g.program(iid).traits().text();
                yield !g.card(iid).freed && text != null && java.util.regex.Pattern.compile("(?i)(^|[\\s:.])"
                        + java.util.regex.Pattern.quote(clan) + " slave\\b").matcher(text).find();
            }
            case "marked_by_named" -> {
                String named = String.valueOf(expr(g, args.getFirst(), env));
                boolean found = false;
                for (int other : Abilities.inPlay(g)) {
                    found |= other != iid && g.name(other).equals(named) && g.card(other).marked == iid;
                }
                yield found;
            }
            case "used_shared_this_turn" -> g.uses.contains(Abilities.sharedTurnKey(g, iid, String.valueOf(expr(g, args.getFirst(), env))));
            case "has_tag" -> {
                String t = String.valueOf(expr(g, args.getFirst(), env));
                Ir.CardProgram p = g.program(iid);
                // a card being played has the tags of the mode played too (Thoughts Betrayed [DOM] for Groundfighting)
                yield p.tags().contains(t) || g.asPlayed.stream().anyMatch(f -> f.card() == iid) && c.mode >= 0
                        && c.mode < p.modes().size() && p.modes().get(c.mode).tags().contains(t);
            }
            case "had_tagged" -> c.burnedWithTags.contains(String.valueOf(expr(g, args.getFirst(), env)));
            case "contract_for" -> {
                // "this Assamite has been chosen for a contract on the opposing minion" (The Khabar: Honor)
                int who = expr(g, args.getFirst(), env) instanceof CardRef r ? r.iid() : -1;
                boolean on = false;
                for (int x : c.attached) {
                    on |= g.program(x).tags().contains("contract") && g.card(x).marked == who;
                }
                yield on;
            }
            case "targets_card_of" -> {
                int seat = ((Meth) expr(g, args.getFirst(), env)).seat();
                boolean on = false;
                for (Game.AsPlayed f : g.asPlayed) {
                    on |= f.card() == iid && f.targets().stream().anyMatch(t -> g.controller(t) == seat);
                }
                yield on;
            }
            case "targets_tagged_of" -> {
                // a card the Methuselah controls with that tag among its targets as it is played (Mobile HQ: "an action
                // card that targets an Operation Antigen card you control")
                int seat = ((Meth) expr(g, args.getFirst(), env)).seat();
                String tag = String.valueOf(expr(g, args.get(1), env));
                boolean on = false;
                for (Game.AsPlayed f : g.asPlayed) {
                    on |= f.card() == iid && f.targets().stream().anyMatch(t -> g.controller(t) == seat && g.program(t).tags().contains(tag));
                }
                yield on;
            }
            case "directed_at" -> g.action != null && g.action.card == iid && g.action.directed()
                    && g.action.target == ((Meth) expr(g, args.getFirst(), env)).seat();
            case "targets" -> {
                // the card as it is played, played on that card or minion
                int t = ((CardRef) expr(g, args.getFirst(), env)).iid();
                boolean on = false;
                for (Game.AsPlayed f : g.asPlayed) {
                    on |= f.card() == iid && f.targets().contains(t);
                }
                yield on;
            }
            // "a younger vampire without Obfuscate" in a crypt (Soul Scan): the crypt card's printed level, 0 to 2
            case "printed_level" -> {
                Object d = expr(g, args.getFirst(), env);
                String want = d instanceof com.github.enerccio.vtes.cards.DisciplineLevel l ? l.discipline().name() : String.valueOf(d);
                int lv = 0;
                if (g.program(iid).traits().crypt() && !g.program(iid).traits().disciplines().isEmpty()) {
                    for (com.github.enerccio.vtes.cards.DisciplineLevel l : g.program(iid).traits().disciplines().getFirst()) {
                        if (l.discipline().name().equals(want)) {
                            lv = l.superior() ? 2 : 1;
                        }
                    }
                }
                yield lv;
            }
            case "requires_discipline" -> {
                yield requiresDiscipline(g, iid, expr(g, args.getFirst(), env));
            }
            // a vampire that lost the benefit of its title is not considered titled (No Confidence, LSJ 20080602)
            case "titled" -> g.title(iid) != null && !Statics.has(g, "loses_title_benefit", iid)
                    || g.titleProbe != null && g.titleProbe.startsWith(iid + ":")
                    || env.get("self") instanceof CardRef self && g.titleGrants.getOrDefault(self.iid(), "").startsWith(iid + ":");
            case "title" -> {
                // "play a card that requires a prince as if he or she were a prince" (Will of the Council): that card's
                // requirements see the title, nothing else does
                String granted = null;
                if (g.titleProbe != null && g.titleProbe.startsWith(iid + ":")) {
                    granted = g.titleProbe.substring((iid + ":").length());
                } else if (env.get("self") instanceof CardRef self && g.titleGrants.containsKey(self.iid())
                        && g.titleGrants.get(self.iid()).startsWith(iid + ":")) {
                    granted = g.titleGrants.get(self.iid()).substring((iid + ":").length());
                }
                yield granted != null ? granted : Objects.requireNonNullElse(g.title(iid), "");
            }
            case "counters" -> c.counters;
            // "your corruption counters": the kind and its owner (The Platinum Protocol)
            case "counters_of" -> {
                String kind = String.valueOf(expr(g, args.getFirst(), env));
                if (args.size() > 1 && args.get(1) != null) {
                    yield c.kinds.getOrDefault(kind + "@" + ((Meth) expr(g, args.get(1), env)).seat(), 0);
                }
                // no owner named: every Methuselah's (Sense the Sin: "any corruption counters")
                yield c.kinds.entrySet().stream().filter(e -> e.getKey().equals(kind) || e.getKey().startsWith(kind + "@"))
                        .mapToInt(Map.Entry::getValue).sum();
            }
            // a vampire that may commit diablerie (Amaranth): not under "cannot commit diablerie", not an ally (G00011)
            case "can_diablerise" -> g.isVampire(iid) && !Statics.has(g, "cannot_diablerise", iid);
            case "infernal" -> g.infernal(iid);
            case "intercept" -> g.intercept(iid);
            case "black_hand" -> Objects.requireNonNullElse(asIfTrait(g, iid, "black_hand", env), g.blackHand(iid));
            case "seraph" -> Objects.requireNonNullElse(asIfTrait(g, iid, "seraph", env), g.seraph(iid));
            case "red_list" -> Objects.requireNonNullElse(asIfTrait(g, iid, "red_list", env), g.redList(iid));
            case "has_retainer" -> c.attached.stream().anyMatch(e -> CardRegistry.is(g.program(e), CardType.RETAINER));
            case "in_play" -> g.inPlayNow(iid);
            case "attached" -> g.card(iid).zone == Zone.ON_CARD;
            case "recruited" -> g.card(iid).recruitedBy >= 0 && g.inPlayNow(g.card(iid).recruitedBy);
            case "recruited_by" -> {
                int r = g.card(iid).recruitedBy;
                if (r < 0) {
                    throw new Unbound("an ally no minion recruited");
                }
                yield new CardRef(r);
            }
            case "copies_in_play" -> {
                // every copy by name in play, whoever controls it, this one included
                int count = 0;
                for (int other : Abilities.inPlay(g)) {
                    if (g.name(other).equals(g.name(iid))) {
                        count++;
                    }
                }
                yield count;
            }
            case "in_ash_heap" -> c.zone == Zone.ASH_HEAP;
            case "unique" -> g.unique(iid);
            // "Unique mummy with 3 life" (Sutekh's "mummy ally"): the ally's text names it a mummy
            case "mummy" -> g.program(iid).traits().types().contains(CardType.ALLY)
                    && g.program(iid).traits().text().toLowerCase().contains(" mummy");
            case "library_card" -> !g.program(iid).traits().crypt();
            case "minion_card" -> g.program(iid).traits().types().stream().anyMatch(CardType::playedByMinion);
            case "cost_reduced" -> g.paying == iid ? g.costReduction : 0;
            // "While in play, this card counts as a master: Discipline card" (Spontaneous Power)
            case "master_discipline" -> Game.isMasterDiscipline(g.program(iid)) || Game.inPlay(c.zone)
                    && g.program(iid).traits().text().contains("counts as a master: Discipline card");
            case "chosen_clan" -> g.card(iid).chosenClan == null ? "" : g.card(iid).chosenClan;
            case "chosen_discipline" -> g.card(iid).chosenDiscipline == null ? null : new com.github.enerccio.vtes.cards.DisciplineLevel(
                    com.github.enerccio.vtes.cards.Discipline.valueOf(g.card(iid).chosenDiscipline), true);
            // "can use strikes requiring Thaumaturgy that are not usable during the first round" (Al-Ashrad): only the
            // card being played that requires it
            case "first_round_strikes" -> Statics.of(g, "first_round_strikes").stream().anyMatch(e -> e.minion() == iid
                    && (!(e.value() instanceof com.github.enerccio.vtes.cards.DisciplineLevel d)
                    || env.get("self") instanceof CardRef self && g.requiresDiscipline(self.iid(), d.discipline().name())));
            case "bleeds" -> g.program(iid) != null && g.program(iid).modes().stream()
                    .anyMatch(m -> m.play() != null && m.play().act() != null && "bleed".equals(m.play().act().kind()));
            case "pool_cost" -> {
                // equipment's cost for the minion it is on or would go on, with the cost changes that are not limited to
                // cards played (Black Cat's 1 less pool: Concealed Weapon, Illegal Search and Seizure; LSJ 20040701,
                // ANK 20181215)
                Ir.CardProgram p = g.program(iid);
                int minion = c.zone == Zone.ON_CARD ? c.host : env.get("this") instanceof CardRef t && g.isMinion(t.iid()) ? t.iid() : -1;
                yield "X".equals(p.traits().poolCost()) ? 0
                        : minion >= 0 && CardRegistry.is(p, CardType.EQUIPMENT) ? CardPlays.equipCost(g, p, minion)[1] : CardPlays.poolCost(p);
            }
            // a cost of X is 0 outside its play (Summon History fetching Reanimated Corpse, PIB 20111101)
            case "blood_cost" -> "X".equals(g.program(iid).traits().bloodCost()) ? 0 : CardPlays.bloodCost(g.program(iid));
            case "paid_blood_cost" -> {
                // the blood cost as the minion playing it pays it, with the cost changes of cards in play (Watenda:
                // LSJ 20091124)
                int by = c.playedBy;
                for (Game.AsPlayed f : g.asPlayed) {
                    if (f.card() == iid && f.minion() >= 0) {
                        by = f.minion();
                    }
                }
                yield Math.max(0, CardPlays.bloodCost(g, g.program(iid), Math.max(0, c.mode), by));
            }
            // Ghouled: "considered a ghoul and not a mortal"
            case "mortal" -> mortal(g, iid);
            case "requires_title" -> java.util.regex.Pattern.compile("Requires an? [^.]*\\b(titled|princes?|justicars?|primogen|barons?"
                    + "|bishops?|archbishops?|cardinals?|prisci|priscus|regents?|Inner Circle|magaji|kholo)\\b")
                    .matcher(g.program(iid).traits().text()).find();
            // "a vampire who follows the Path of Cathari" (Sabbat V5): a Sabbat vampire's path (Game.follows)
            case "follows" -> g.isVampire(iid) && g.follows(iid, String.valueOf(expr(g, args.getFirst(), env)));
            case "of_kind" -> {
                String kind = String.valueOf(expr(g, args.getFirst(), env)).toLowerCase(java.util.Locale.ROOT);
                // "this ally is considered a ghoul and not a mortal" (Ghouled)
                yield firstSentence(g, iid).contains(kind) && !(kind.equals("mortal") && Statics.has(g, "not_mortal", iid));
            }
            case "requires_clan" -> g.program(iid).traits().clans() != null && (args.isEmpty() || args.getFirst() == null
                    ? !g.program(iid).traits().clans().isEmpty()
                    : g.program(iid).traits().clans().contains(String.valueOf(expr(g, args.getFirst(), env))));
            case "requires_sect" -> {
                // the card's requirement names the sect, or a title of it: a baron is an Anarch title (Rulebook
                // p. 40), so "requires a non-sterile baron" counts as requiring an Anarch (LSJ 20080603, ANK 20250320)
                yield requiresSect(g.program(iid), String.valueOf(expr(g, args.getFirst(), env)));
            }
            case "must_hunt" -> g.isVampire(iid) && (c.counters == 0 || Statics.has(g, "must_hunt", iid) && c.huntedTurn != g.turnNumber);
            case "played_in_action_by" -> {
                int m = ((CardRef) expr(g, args.getFirst(), env)).iid();
                ActionState in = g.action != null ? g.action : g.lastAction;
                yield in != null && (in.stack.stream().anyMatch(p -> p.card() == iid && p.minion() == m)
                        || in.struck.stream().anyMatch(p -> p.card() == iid && p.minion() == m));
            }
            case "played_as_combat_in_action_by" -> {
                int m = ((CardRef) expr(g, args.getFirst(), env)).iid();
                ActionState in = g.action != null ? g.action : g.lastAction;
                yield in != null && (in.stack.stream().anyMatch(p -> p.card() == iid && p.minion() == m && p.role().equals("combat"))
                        || in.struck.stream().anyMatch(p -> p.card() == iid && p.minion() == m));
            }
            case "played_by" -> {
                // the minion playing it, as it is played (its "as played" window)
                for (Game.AsPlayed f : g.asPlayed) {
                    if (f.card() == iid && f.minion() >= 0) {
                        yield new CardRef(f.minion());
                    }
                }
                if (g.paying == iid && g.payingMinion >= 0) {
                    yield new CardRef(g.payingMinion); // its cost is being paid (Ravnos Carnival)
                }
                if (c.playedBy >= 0) {
                    yield new CardRef(c.playedBy); // once played: a trigger on card_played (Infernal Familiar)
                }
                throw new Unbound("no minion is playing " + g.name(iid));
            }
            case "hunted_this_phase" -> c.huntedTurn == g.turnNumber;
            case "hunted_successfully_this_turn" -> c.huntSuccessTurn == g.turnNumber;
            case "gained_blood_in_combat" -> !g.bloodGainsOf(iid, true).isEmpty();
            case "gained_blood_in_action" -> !g.bloodGainsOf(iid, false).isEmpty();
            case "title_contested" -> {
                java.util.List<Statics.Effect> all = Statics.all(g);
                Game.Held h = g.held(all, c.iid);
                String key = h == null ? null : g.uniqueKey(h, c.iid);
                yield key != null && !g.rivals(all, c.iid, key).isEmpty();
            }
            case "marked_player" -> {
                if (c.markedSeat < 0) {
                    throw new Unbound(g.name(iid) + " marks no Methuselah");
                }
                yield new Meth(c.markedSeat);
            }
            case "marked_card" -> {
                if (c.marked < 0) {
                    throw new Unbound(g.name(iid) + " marks no card");
                }
                yield new CardRef(c.marked);
            }
            case "marked" -> {
                // a marked card that left play and came back is a new card (ENGINE-CONV-007, LSJ 20040726)
                if (c.marked < 0 || g.card(c.marked).incarnation != c.markedIncarnation) {
                    throw new Unbound(g.name(iid) + " marks no minion");
                }
                yield new CardRef(c.marked);
            }
            case "same_circle" -> {
                int other = ((CardRef) expr(g, args.getFirst(), env)).iid();
                String mine = Statics.circle(g, iid);
                // Angelo: "as if Angelo were a member of any circle"
                yield other == iid || (mine != null && mine.equals(Statics.circle(g, other)))
                        || Statics.has(g, "any_circle", iid) || Statics.has(g, "any_circle", other);
            }
            case "has_superior_discipline" -> java.util.Arrays.stream(com.github.enerccio.vtes.cards.Discipline.values())
                    .anyMatch(d -> d.kind() == com.github.enerccio.vtes.cards.Discipline.Kind.DISCIPLINE
                            && g.has(iid, new com.github.enerccio.vtes.cards.DisciplineLevel(d, true)));
            case "copies_on" -> {
                int other = ((CardRef) expr(g, args.getFirst(), env)).iid();
                String copy = g.name(other);
                yield (int) c.attached.stream().filter(a -> g.name(a).equals(copy)).count();
            }
            case "linked" -> {
                if (c.linked < 0) {
                    throw new Unbound(g.name(iid) + " is linked to no Methuselah");
                }
                yield new Meth(c.linked);
            }
            case "strength" -> g.strength(iid);
            case "votes" -> iid == g.titledLeaving ? g.titledLeavingVotes : g.votes(iid);
            case "bleed" -> g.bleedAmount(iid);
            // the earliest copy of the card its controller has in play ("only 1 pool each turn with Army of Rats cards")
            case "first_copy" -> {
                for (int other : Abilities.inPlay(g)) {
                    if (other < iid && g.controller(other) == g.controller(iid) && g.name(other).equals(g.name(iid))) {
                        yield false;
                    }
                }
                yield true;
            }
            // entered its controller's ready region by influence during their last influence phase (not by merging,
            // LSJ 20030519-2): their previous turn, as the card is played in a master phase
            // "put into play since your last turn (not usable on a vampire that has been contested)" (Toy Chest Test)
            case "put_in_play_since_turn_of" -> {
                int seat = ((Meth) expr(g, args.getFirst(), env)).seat();
                yield c.enteredTurn > g.player(seat).previousTurn && c.enteredTurn > 0;
            }
            case "was_contested" -> c.wasContested;
            case "count_named_on" -> {
                String n = String.valueOf(expr(g, args.getFirst(), env));
                boolean unlocked = args.size() > 1 && args.get(1) != null && (boolean) expr(g, args.get(1), env);
                yield (int) c.attached.stream().filter(x -> g.name(x).equals(n) && !(unlocked && g.card(x).locked)).count();
            }
            // the earliest card of its name on its bearer: an effect counted once for all copies (Orun's votes)
            case "first_named_on_bearer" -> {
                int host = c.host();
                if (host < 0) {
                    yield false;
                }
                String n = g.name(iid);
                yield g.card(host).attached.stream().filter(x -> g.name(x).equals(n)).findFirst().orElse(-1) == iid;
            }
            case "scarce_paid" -> c.scarcePaid;
            case "bled_this_turn" -> c.bledTurns.containsValue(g.turnNumber);
            case "printed_life" -> Rearrange.startingLife(g, iid);
            case "played_by_player" -> {
                if (c.playedSeat < 0) {
                    throw new Unbound(g.name(iid) + " was not played");
                }
                yield new Meth(c.playedSeat);
            }
            case "redirects" -> g.program(iid).modes().stream()
                    .anyMatch(md -> md.play() != null && Prims.contains(md.play().effect(), "change_target"));
            case "being_diablerized" -> g.wouldBurnBy >= 0 && g.wouldBurn == iid;
            case "freed" -> c.freed;
            case "as_any_clan" -> Statics.has(g, "as_any_clan_and_sect", iid);
            case "gehenna_immune" -> Statics.has(g, "immune_to_gehenna", iid);
            case "any_circle" -> Statics.has(g, "any_circle", iid);
            case "merged" -> c.merged >= 0;
            case "advanced" -> g.registry.get(c.cardId).traits().advanced();
            case "in_uncontrolled" -> c.zone == Zone.UNCONTROLLED;
            case "burned_from_play" -> c.zone == Zone.ASH_HEAP && c.burnedTurn >= 0;
            case "was_placeholder" -> c.zone == Zone.ASH_HEAP && c.wasPlaceholder;
            case "face_down" -> Statics.has(g, "face_down", iid);
            case "from_uncontrolled" -> c.fromUncontrolled;
            case "targetable" -> g.action == null || !g.isMinion(iid)
                    || !Statics.untargetable(g, iid, g.action.actingSeat, g.action.acting, g.action.card);
            case "crypt_capacity" -> g.program(iid).traits().capacity() == null ? 0 : g.program(iid).traits().capacity();
            case "last_bearer" -> {
                if (c.lastHost < 0) {
                    throw new Unbound(g.name(iid) + " was on no minion");
                }
                yield new CardRef(c.lastHost);
            }
            case "can_borrow_strike" -> {
                DisciplineLevel d = (DisciplineLevel) expr(g, args.getFirst(), env);
                yield g.player(g.controller(iid)).zone(Zone.HAND).stream().anyMatch(x -> Prims.borrowMode(g, x, iid, d) >= 0);
            }
            case "borrowable_strike" -> Prims.borrowMode(g, iid, ((CardRef) expr(g, args.get(0), env)).iid(),
                    (DisciplineLevel) expr(g, args.get(1), env)) >= 0;
            case "holds_copy_of" -> {
                String n = g.name(((CardRef) expr(g, args.getFirst(), env)).iid());
                yield c.stored.stream().anyMatch(x -> g.name(x).equals(n));
            }
            case "has_named" -> {
                String n = String.valueOf(expr(g, args.getFirst(), env));
                yield c.attached.stream().anyMatch(x -> g.name(x).equals(n));
            }
            case "has_tagged" -> {
                String tag = String.valueOf(expr(g, args.getFirst(), env)).replace("#", "");
                yield c.attached.stream().anyMatch(x -> g.program(x).tags().contains(tag));
            }
            case "succeeded_this_turn" -> c.successTurn == g.turnNumber;
            case "actions_this_turn" -> c.actionsTurn == g.turnNumber ? c.actionsCount : 0;
            case "combat_opponent" -> {
                if (g.combat == null || g.combat.side(iid) < 0) {
                    throw new Unbound("not in combat");
                }
                yield new CardRef(g.combat.opponent(iid));
            }
            case "requires_any_discipline" -> g.requiresDiscipline(iid);
            // "a card requiring a Discipline from another ready minion" (Aniel)
            case "has_card_requiring_discipline" -> c.attached.stream().anyMatch(g::requiresDiscipline);
            case "puts_itself_in_play" -> g.program(iid).modes().stream()
                    .anyMatch(m -> m.play() != null && Prims.contains(m.play().effect(), "put_in_play"));
            case "may_steal_tagged" -> {
                Object from = expr(g, args.getFirst(), env);
                String tag = String.valueOf(expr(g, args.get(1), env)).replace("#", "");
                yield from instanceof CardRef f && g.card(f.iid()).attached.stream()
                        .anyMatch(x -> g.program(x).tags().contains(tag) && Rearrange.mayHold(g, x, iid));
            }
            case "has_equipment_tagged" -> {
                String tag = String.valueOf(expr(g, args.getFirst(), env)).replace("#", "");
                yield c.attached.stream().anyMatch(x -> g.program(x).tags().contains(tag));
            }
            case "successful_recruits_this_turn" -> c.recruitSuccessTurn == g.turnNumber ? c.recruitSuccesses : 0;
            case "recruited_this_turn" -> c.recruitTurn == g.turnNumber;
            case "discarded_this_phase" -> c.discardedTurn == g.turnNumber && c.zone == Zone.ASH_HEAP;
            // a city set on the card (Blood Siege), else the city of the title the minion claims (a prince's, a baron's)
            case "city" -> {
                if (c.city != null) {
                    yield c.city;
                }
                Game.Held h = g.isMinion(iid) ? g.held(Statics.all(g), iid) : null;
                if ((h == null || h.city() == null) && env.get("self") instanceof CardRef self
                        && g.titleGrants.getOrDefault(self.iid(), "").startsWith(iid + ":")
                        && List.of("prince", "archbishop", "baron").contains(g.titleGrants.get(self.iid()).substring((iid + ":").length()))) {
                    // a city title met "as if" (Vlad Tepes): a city of his own, "even a made-up one" (PIB 20150306)
                    yield g.name(iid) + "'s city";
                }
                yield h == null ? null : h.city();
            }
            case "entered_ready_last_influence" -> c.influencedTurn >= 0
                    && (c.influencedTurn == g.player(g.controller(iid)).previousTurn
                    || g.turnPlayer != g.controller(iid) && c.influencedTurn == g.player(g.controller(iid)).lastTurn);
            case "bearer" -> {
                if (c.zone != Zone.ON_CARD) {
                    throw new Unbound(g.name(iid) + " is on no minion");
                }
                yield new CardRef(c.host);
            }
            // a vampire's capacity, else what the card cost (Khobar Towers); an action card that became an ally has a cost
            // of zero, whatever the action cost (Set's Curse: LSJ 20080804)
            case "capacity_or_cost" -> g.isVampire(iid) ? g.capacity(iid) : c.costX >= 0 ? c.costX
                    : CardPlays.poolCost(g.program(iid)) + (CardRegistry.is(g.program(iid), CardType.ALLY)
                    && !"X".equals(g.program(iid).traits().bloodCost()) ? CardPlays.bloodCost(g.program(iid)) : 0);
            case "diablerist_since_gehenna" -> c.diablerieSinceGehenna;
            case "sterile" -> Statics.has(g, "sterile", iid);
            case "strike_damage" -> strikeDamage(g, iid, false);
            case "strike_aggravated" -> strikeDamage(g, iid, true) > 0;
            case "combat_damage" -> g.combat == null ? 0 : g.combat.weaponDamage.getOrDefault(iid, 0);
            case "combat_uses" -> g.combat == null ? 0 : (int) g.combat.weaponUses.stream().filter(w -> w == iid).count();
            case "first_of_name_in_play" -> {
                // the earliest copy of its name in play ("not cumulative with any other Illuminate in play")
                String own = g.name(iid);
                int first = iid;
                for (CardInstance o : g.cards) {
                    if (o.iid < first && (Game.inPlay(o.zone) || o.zone == Zone.ON_CARD) && g.name(o.iid).equals(own)) {
                        first = o.iid;
                    }
                }
                yield first == iid;
            }
            case "requires_imbued" -> {
                // Unity: "cards that require an imbued (or a creed or a virtue)"
                Ir.Traits t = g.program(iid).traits();
                boolean virtue = t.disciplines().stream().flatMap(List::stream)
                        .anyMatch(d -> d.discipline().kind() == com.github.enerccio.vtes.cards.Discipline.Kind.VIRTUE);
                boolean creed = t.clans().stream().anyMatch(cl -> java.util.Set.of("Avenger", "Defender", "Innocent", "Judge", "Martyr",
                        "Redeemer", "Visionary").contains(cl));
                String first = t.text() == null ? "" : t.text().split("\n")[0];
                yield virtue || creed || first.matches("(?i).*requires (a |an )?(ready )?imbued.*")
                        || t.types().contains(com.github.enerccio.vtes.cards.CardType.POWER)
                        || t.types().contains(com.github.enerccio.vtes.cards.CardType.CONVICTION);
            }
            case "takes_control" -> {
                // "an effect that would change control of this imbued" (React with Conviction)
                Ir.CardProgram p = g.program(iid);
                boolean any = false;
                for (Ir.ModeProgram mp : p.modes()) {
                    any |= mp.play() != null && Prims.contains(mp.play().effect(), "take_control");
                }
                yield any;
            }
            case "played_requiring" -> {
                // the mode it is played in (PIB 20130704: Anesthetic Touch played with Obeah requires no Auspex)
                String want = ((com.github.enerccio.vtes.cards.DisciplineLevel) expr(g, args.getFirst(), env)).discipline().name();
                List<Ir.ModeProgram> modes = g.program(iid).modes();
                yield !modes.isEmpty() && modes.get(Math.max(0, Math.min(c.mode, modes.size() - 1))).selector().disciplines()
                        .stream().anyMatch(l -> l.discipline().name().equals(want));
            }
            // "a successful action requiring the Path of Death and the Soul" (Sakura): the card's path requirement
            case "path" -> java.util.Objects.requireNonNullElse(g.program(iid).traits().path(), "");
            case "strike_card" -> {
                List<Ir.ModeProgram> modes = g.program(iid).modes();
                yield !modes.isEmpty() && !modes.get(Math.min(c.mode, modes.size() - 1)).strikes().isEmpty();
            }
            case "lacks_discipline_for" -> {
                // the card's requirement is not met by the minion's own Disciplines (Infernal Familiar)
                int card = ((CardRef) expr(g, args.getFirst(), env)).iid();
                Ir.CardProgram p = g.program(card);
                int mode = Math.max(0, Math.min(g.card(card).mode, p.modes().size() - 1));
                List<DisciplineLevel> sel = p.modes().isEmpty() ? List.of() : p.modes().get(mode).selector().disciplines();
                boolean own = sel.isEmpty() ? p.traits().disciplines().isEmpty() || p.traits().disciplines().stream()
                        .anyMatch(gr -> gr.stream().allMatch(d -> g.has(iid, d))) : sel.stream().allMatch(d -> g.has(iid, d));
                // another effect that lets it play the card (Ian Forestal, a second Familiar): no counter (RTR 20020501)
                if (!own && Statics.of(g, "any_discipline_basic").stream().filter(e -> e.minion() == iid).count() > 1) {
                    yield false;
                }
                yield !own;
            }
            case "meets_requirements" -> {
                // this minion could play the card: its disciplines and clan (Antonio d'Erlette's mages)
                int card = ((CardRef) expr(g, args.getFirst(), env)).iid();
                Ir.CardProgram p = g.program(card);
                // her own grant is for cards she plays, not for another card's check (Mata Hari and Piper, LSJ 20050119)
                boolean saved = g.noAsIf;
                g.noAsIf = true;
                try {
                    if (p.modes().isEmpty() || !CardPlays.meetsRequirements(g, g.controller(iid), p, p.modes().getFirst(), iid)) {
                        yield false;
                    }
                } finally {
                    g.noAsIf = saved;
                }
                // and its own requirement on the minion ("requires a prince or justicar": Archon through Charming Lobby,
                // LSJ 20100819), read with this minion as its player
                var play = p.modes().getFirst().play();
                if (play != null && play.requires() != null) {
                    Map<String, Object> e2 = new java.util.HashMap<>();
                    e2.put("this", new CardRef(iid));
                    e2.put("you", new Meth(g.controller(iid)));
                    try {
                        yield bool(g, play.requires(), e2);
                    } catch (RuntimeException unbound) {
                        yield true; // a requirement on something only the card's play binds
                    }
                }
                yield true;
            }
            case "diablerized_clan_since_turn_of" -> {
                // "diablerized a vampire of the same clan as this acting vampire since your last turn" (Community Justice)
                List<String> clans = g.clans(((CardRef) expr(g, args.getFirst(), env)).iid());
                int previous = g.player(((Meth) expr(g, args.get(1), env)).seat()).previousTurn;
                yield c.diablerizedClans.stream().anyMatch(s -> Integer.parseInt(s.substring(0, s.indexOf('|'))) > previous
                        && clans.contains(s.substring(s.indexOf('|') + 1)));
            }
            // "who has burned one of your non-Red List vampires since your last turn" (Rubicon)
            case "burned_vampire_of_since" -> {
                int seat = ((Meth) expr(g, args.getFirst(), env)).seat();
                int previous = g.player(seat).previousTurn;
                yield c.burnedVampires.stream().anyMatch(b -> b[0] == seat && b[1] > previous && b[2] == 0);
            }
            case "diablerized_since_turn_of" -> {
                // "since your last turn": from the end of their previous turn to now, the current turn included
                // (LSJ 20020429)
                int previous = g.player(((Meth) expr(g, args.getFirst(), env)).seat()).previousTurn;
                yield c.diablerieTurn >= 0 && c.diablerieTurn > previous;
            }
            case "votes_cast_since_turn_of" -> {
                // "a vampire who cast any votes in the most recent referendum (must be since your last turn)": the
                // votes it cast there (Tribunal Judgment)
                int seat = ((Meth) expr(g, args.getFirst(), env)).seat();
                yield g.lastReferendumTurn > g.player(seat).previousTurn ? g.lastVotesCast.getOrDefault(iid, 0) : 0;
            }
            case "bled_since_turn_of" -> {
                // "who has successfully bled you since your last turn" (The Treatment; G00010, LSJ 20020429)
                int seat = ((Meth) expr(g, args.getFirst(), env)).seat();
                if (args.size() > 1 && args.get(1) != null) {
                    // "who successfully bled you for more than 1 pool since your last turn" (Retribution)
                    int more = ((Number) expr(g, args.get(1), env)).intValue();
                    yield c.bledAmounts.entrySet().stream().anyMatch(e -> e.getKey().startsWith(seat + ":")
                            && Integer.parseInt(e.getKey().substring(e.getKey().indexOf(':') + 1)) > g.player(seat).previousTurn
                            && e.getValue() > more);
                }
                Integer t = c.bledTurns.get(seat);
                yield t != null && t > g.player(seat).previousTurn;
            }
            case "burned_since_turn_of" -> {
                // "burned from play since your last turn" (Compel the Spirit), and still in the ash heap (RTR 19980928)
                int previous = g.player(((Meth) expr(g, args.getFirst(), env)).seat()).previousTurn;
                yield c.burnedTurn >= 0 && c.burnedTurn > previous && c.zone == Zone.ASH_HEAP;
            }
            default -> throw new Unsupported("card." + name);
        };
    }

    /**
     * The damage of a card's strikes (a weapon's): the most any of its strikes inflicts, or of its aggravated strikes
     * (Concealed Weapon: "a weapon that does not inflict aggravated damage and inflicts less than 4 damage").
     */
    private static int strikeDamage(Game g, int iid, boolean aggravatedOnly) {
        int most = 0;
        for (Ir.ModeProgram m : g.program(iid).modes()) {
            for (Ir.Strike s : m.strikes()) {
                for (Ir.Invoke inv : Prims.invokes(s.play().effect(), "damage")) {
                    boolean agg = inv.args().size() > 2 && inv.args().get(2) instanceof Ir.Const k && Boolean.TRUE.equals(k.value());
                    if (aggravatedOnly && !agg) {
                        continue;
                    }
                    if (inv.args().get(1) instanceof Ir.Const k && k.value() instanceof Number n) {
                        most = Math.max(most, n.intValue());
                    } else if (g.card(iid).zone == Zone.ON_CARD) {
                        // "current damage": what it would inflict struck by its bearer (RTR 19980623), strength+N included
                        Map<String, Object> env = new java.util.HashMap<>(g.card(iid).bindings);
                        env.put("self", new CardRef(iid));
                        env.put("bearer", new CardRef(g.card(iid).host));
                        env.put("you", new Meth(g.controller(iid)));
                        try {
                            if (expr(g, inv.args().get(1), env) instanceof Number n) {
                                most = Math.max(most, n.intValue());
                            }
                        } catch (Unsupported e) {
                            // depends on the opponent or the combat: not a current damage
                        }
                    }
                }
            }
        }
        if (most > 0 && !aggravatedOnly && g.combat != null) {
            most += g.combat.weaponDamage.getOrDefault(iid, 0);
        }
        return most;
    }

    /** An ally's or retainer's first sentence, lowercased: "wraith with 2 life", "unique mortal with 2 life". */
    /** The card's first sentence names the kind ("Demon with 4 life": of_kind("demon")). */
    static boolean ofKind(Game g, int iid, String kind) {
        String k = kind.toLowerCase(java.util.Locale.ROOT);
        // "This ally is a zombie instead of what it used to be" (Pressing Flesh)
        CardInstance ci = g.card(iid);
        if ((ci.zone == Zone.READY || ci.zone == Zone.TORPOR) && !ci.attached.isEmpty() && !g.isVampire(iid)) {
            for (Statics.Effect e : Statics.of(g, "kind_instead")) {
                if (e.minion() == iid) {
                    return e.cardName().toLowerCase(java.util.Locale.ROOT).equals(k);
                }
            }
        }
        return firstSentence(g, iid).contains(k) && !(k.equals("mortal") && Statics.has(g, "not_mortal", iid));
    }

    private static String firstSentence(Game g, int iid) {
        String t = g.program(iid).traits().text();
        int dot = t.indexOf('.');
        return (dot < 0 ? t : t.substring(0, dot)).toLowerCase(java.util.Locale.ROOT);
    }

    /**
     * The capacity a card's script reads: "for non-Orun cards played by Methuselahs other than this Laibon's controller,
     * this Laibon is considered to have 2 additional capacity" (Orun), read by the card's own script.
     */
    static int capacityFor(Game g, int iid, Map<String, Object> env) {
        int cap = g.capacity(iid);
        if (env.get("self") instanceof CardRef self && env.get("you") instanceof Meth you && you.seat() != g.controller(iid)
                && !g.name(self.iid()).equals("Orun")) {
            for (Statics.Effect e : Statics.of(g, "capacity_for_others")) {
                if (e.minion() == iid) {
                    cap += e.amount();
                }
            }
        }
        return cap;
    }

    /** A mortal ally or retainer: its text says so, and no effect says otherwise (Ghouled). */
    /** "Any vampire or non-mortal, non-animal ally or retainer" (the VEKN imbued appendix). */
    static boolean monster(Game g, int iid) {
        if (g.isVampire(iid)) {
            return true;
        }
        return (g.isAlly(iid) || CardRegistry.is(g.program(iid), CardType.RETAINER)) && !mortal(g, iid)
                && !firstSentence(g, iid).contains("animal");
    }

    static boolean mortal(Game g, int iid) {
        if (g.isImbued(iid)) {
            return true; // "an imbued counts as a mortal ally" (the appendix)
        }
        return (g.isAlly(iid) || CardRegistry.is(g.program(iid), CardType.RETAINER))
                && firstSentence(g, iid).contains("mortal") && !Statics.has(g, "not_mortal", iid);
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
            case "blood_hunt_on" -> {
                if (r.huntOn < 0) {
                    throw new Unbound("not a blood hunt");
                }
                yield new CardRef(r.huntOn);
            }
            case "auto_pass" -> r.autoPass;
            // "chosen by the acting Methuselah in the terms of a referendum" (Yoruba Shrine)
            case "chose" -> r.chosenCards.contains(((CardRef) expr(g, args.getFirst(), env)).iid());
            case "chose_minion_of" -> {
                int seat = ((Meth) expr(g, args.getFirst(), env)).seat();
                String clan = args.size() > 1 && args.get(1) != null ? String.valueOf(expr(g, args.get(1), env)) : null;
                yield r.chosenCards.stream().anyMatch(x -> g.isMinion(x) && g.controller(x) == seat
                        && (clan == null || g.clans(x).contains(clan)));
            }
            case "declares_title" -> r.card >= 0 && g.declaresTitle(r.card, String.valueOf(expr(g, args.getFirst(), env)));
            case "has_cast" -> r.hasCast(((CardRef) expr(g, args.getFirst(), env)).iid());
            case "voted_for" -> r.castBy(g, ((Meth) expr(g, args.getFirst(), env)).seat(), true);
            case "voted_against" -> r.castBy(g, ((Meth) expr(g, args.getFirst(), env)).seat(), false);
            case "cast_against" -> Boolean.FALSE.equals(r.cast.get("minion:" + ((CardRef) expr(g, args.getFirst(), env)).iid()));
            case "cast_for" -> Boolean.TRUE.equals(r.cast.get("minion:" + ((CardRef) expr(g, args.getFirst(), env)).iid()));
            case "caller" -> {
                if (r.caller < 0) {
                    throw new Unbound("no vampire called the referendum");
                }
                yield new CardRef(r.caller);
            }
            case "called_by_card" -> r.card >= 0;
            case "card" -> new CardRef(r.card);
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
            case "card" -> {
                if (a.card < 0 && a.kind.equals("equip") && a.victim >= 0) {
                    yield new CardRef(a.victim); // equipping from another minion: the equipment taken (Gift of Bellona, ANK 20170326)
                }
                if (a.card < 0) {
                    throw new Unbound("a basic action has no card");
                }
                yield new CardRef(a.card);
            }
            case "acting" -> new CardRef(a.acting);
            // what the action needs (The Grandest Trick: "only usable on an action that doesn't cost blood or require a
            // vampire, clan or Discipline"); the basic hunt, political action, rescue, diablerie and leave torpor need a
            // vampire (Rulebook pp. 20-23), rescue and leave torpor cost blood
            case "costs_blood" -> a.card >= 0
                    ? CardPlays.bloodCost(g, g.program(a.card), Math.min(a.cardMode, Math.max(0, g.program(a.card).modes().size() - 1)), a.acting) > 0
                    : List.of("rescue", "leave_torpor").contains(a.kind);
            case "requires_vampire" -> a.card >= 0
                    ? g.program(a.card).modes().stream().anyMatch(md -> String.valueOf(md.play()).contains("is_vampire"))
                    : List.of("political", "rescue", "diablerise", "hunt", "leave_torpor").contains(a.kind);
            case "requires_clan" -> a.card >= 0 && g.program(a.card).traits().clans() != null && !g.program(a.card).traits().clans().isEmpty();
            case "requires_discipline" -> a.card >= 0 && g.program(a.card).modes().stream().anyMatch(md -> md.selector().disciplines()
                    .stream().anyMatch(l -> l.discipline().kind() == com.github.enerccio.vtes.cards.Discipline.Kind.DISCIPLINE));
            case "target" -> new Meth(a.target);
            // an action directed at a set of Methuselahs is directed too (G00165)
            case "directed" -> a.directed() || ActionTask.setDirected(g, a);
            case "undirected" -> !a.directed() && !ActionTask.setDirected(g, a);
            case "blocked" -> a.blocked;
            case "blocker" -> {
                if (a.blocker < 0) {
                    throw new Unbound("action.blocker with no blocker"); // names nothing: a condition on it does not hold
                }
                yield new CardRef(a.blocker);
            }
            case "attempting" -> a.blocker >= 0 && !a.blocked && !a.resolved;
            case "block_combat_cancelled" -> a.noCombat;
            case "diablerie" -> "diablerise".equals(a.kind);
            case "bleed_successful" -> a.bleedSuccessful;
            case "hunt_successful" -> a.huntSuccessful;
            case "hunt_gain" -> a.huntGain;
            case "block_count" -> a.blocks.size();
            // the blood the basic hunt would gain now (a card's hunt gains what its effect says: counted as 1)
            case "hunt_would_gain" -> !"hunt".equals(a.kind) ? 0 : a.card >= 0 ? 1
                    : Statics.has(g, "no_hunt_blood", a.acting) ? 0
                    : Math.max(0, 1 + Statics.minionTotal(g, "hunt_bonus", a.acting));
            case "successful" -> a.resolved && !a.blocked && !a.ended;
            case "ended" -> a.ended;
            case "fizzled" -> a.fizzled;
            case "reactions_played" -> a.stack().stream().anyMatch(x -> x.role().equals("reaction"));
            case "bleed_amount" -> Math.max(0, g.bleedAmount(a.acting));
            case "stealth" -> g.stealth(a.acting);
            case "intercept" -> a.blocker >= 0 && !a.blocked && !a.resolved ? g.intercept(a.blocker) : 0;
            case "bleed_payer" -> new Meth(a.bleedPayer >= 0 ? a.bleedPayer : a.target);
            case "first_in_phase" -> g.actionsThisPhase <= 1;
            case "can_take" -> {
                // the minion could take this action itself (Mask of a Thousand Faces): a vampire for an action only
                // vampires take, the action card's requirements for its mode; never an action a card in play gives
                // (LSJ 20020926)
                int m = ((CardRef) expr(g, args.getFirst(), env)).iid();
                if (a.fromAbility) {
                    yield false;
                }
                if (a.actingSeat != g.turnPlayer && Statics.of(g, "off_turn_actions").stream()
                        .noneMatch(e -> g.clans(m).contains(e.cardName()))) {
                    yield false; // an action on another Methuselah's turn only a Malkavian may take (Madness Network, LSJ 19981007)
                }
                // nor if the acting minion's own effects were used that it has not: its inherent stealth, a card on it
                // (Aching Beauty) (RTR 19980623)
                if (a.inherentStealthUsed > ActionTask.inherentStealth(g, m)) {
                    yield false;
                }
                for (String used : a.ownCardsUsed) {
                    if (g.card(m).attached().stream().noneMatch(x -> g.name(x).equals(used))) {
                        yield false;
                    }
                }
                // nor if an action modifier played by the acting minion could not have been played by it (RTR 19980623)
                for (ActionState.Played pl : a.stack()) {
                    if (pl.minion() == a.acting && pl.role().equals("modifier") && pl.card() != a.card) {
                        Ir.CardProgram q = g.program(pl.card());
                        if (!q.modes().isEmpty() && !CardPlays.meetsRequirements(g, g.controller(m), q,
                                q.modes().get(Math.min(g.card(pl.card()).mode, q.modes().size() - 1)), m)) {
                            yield false;
                        }
                    }
                }
                if (a.card >= 0 && g.program(a.card).modes().isEmpty()) {
                    yield true;
                }
                if (a.card < 0) {
                    yield g.isVampire(m) || !List.of("political", "rescue", "diablerise", "hunt", "leave_torpor").contains(a.kind);
                }
                Ir.CardProgram p = g.program(a.card);
                if (!CardPlays.meetsRequirements(g, g.controller(m), p, p.modes().get(Math.min(a.cardMode, p.modes().size() - 1)), m)) {
                    yield false;
                }
                yield true;
            }
            case "basic" -> a.card < 0; // the rulebook's action: no action card, no card in play giving it
            case "pool_lost" -> a.poolLost;
            case "used_discipline" -> a.disciplines.contains(((CardRef) expr(g, args.getFirst(), env)).iid() + ":"
                    + ((DisciplineLevel) expr(g, args.get(1), env)).discipline().name());
            case "modifier_requiring" -> a.modifierDisciplines.contains(
                    ((DisciplineLevel) expr(g, args.getFirst(), env)).discipline().name());
            case "disciplines_used_by" -> a.disciplinesUsedBy(((CardRef) expr(g, args.getFirst(), env)).iid());
            // the action card requires the sect (CrimethInc.: "an action requiring an Anarch"), or the card in play that
            // gives the action does (G00138); a basic action requires none
            case "requires_sect" -> a.card >= 0 && (boolean) card(g, a.card, "requires_sect", args, env);
            case "made_anarch" -> a.madeAnarch.contains(((CardRef) expr(g, args.getFirst(), env)).iid());
            case "card_requires" -> a.card >= 0 && (boolean) card(g, a.card, "requires_discipline", args, env);
            // "an action to enter combat with another minion" (Lithrac): the action card's effect, or an action of the
            // card in play giving it, enters combat
            // an action to put a vampire in play (Jibade el-Bahrawi): its card makes or moves in a vampire
            case "equips_from_hand" -> a.kind.equals("equip") && a.card >= 0 && !a.fromAbility;
            case "recruits_ally" -> {
                if (a.card < 0 || a.fromAbility) {
                    yield false;
                }
                var p = g.program(a.card);
                var mode = p.modes().get(Math.min(Math.max(a.cardMode, 0), p.modes().size() - 1));
                yield mode.play() != null && Prims.contains(mode.play().effect(), "put_ally_in_play");
            }
            case "targets_imbued" -> a.aims.stream().anyMatch(x -> x.card() >= 0 && g.isImbued(x.card()));
            case "brings_vampire" -> {
                // Blood Cult Awareness Network: "any action to put a vampire or ghoul in play or to add counters to an
                // uncontrolled vampire"
                if (a.card < 0) {
                    yield false;
                }
                var p = g.program(a.card);
                if ("recruit".equals(a.kind)) {
                    yield p.traits().text() != null && p.traits().text().toLowerCase(java.util.Locale.ROOT).contains("ghoul");
                }
                if (a.fromAbility) {
                    // the action that puts the 11th ritual counter on Call the Great Beast puts a vampire into play
                    // (LSJ 20060815)
                    // and an ability action that turns the card into a vampire (Raw Recruit, LSJ 20011212)
                    yield g.card(a.card).kinds.getOrDefault("ritual", 0) >= 10
                            && p.modes().stream().anyMatch(mp -> mp.triggers().stream().anyMatch(t -> Prims.contains(t.body(), "become_vampire")))
                            || p.modes().stream().anyMatch(mp -> mp.abilities().stream().anyMatch(ab -> ab.play() != null
                            && ab.play().effect() != null && Prims.containsDeep(ab.play().effect(), "become_vampire")));
                }
                if (p.modes().isEmpty()) {
                    yield false;
                }
                var mode = p.modes().get(Math.min(Math.max(a.cardMode, 0), p.modes().size() - 1));
                // adding counters to an uncontrolled vampire: blood added or moved to a vampire the action names in an
                // uncontrolled region (Undue Influence, G00076)
                boolean uncontrolled = a.aims.stream().anyMatch(x -> x.card() >= 0 && g.card(x.card()).zone == Zone.UNCONTROLLED);
                yield mode.play() != null && (Prims.contains(mode.play().effect(), "become_vampire")
                        || Prims.contains(mode.play().effect(), "move_to_ready")
                        || uncontrolled && (Prims.containsDeep(mode.play().effect(), "add_blood")
                        || Prims.containsDeep(mode.play().effect(), "move_blood")));
            }
            case "puts_vampire_in_play" -> {
                if (a.card < 0 || a.fromAbility) {
                    yield false;
                }
                var p = g.program(a.card);
                var mode = p.modes().get(Math.min(Math.max(a.cardMode, 0), p.modes().size() - 1));
                yield mode.play() != null && (Prims.contains(mode.play().effect(), "become_vampire")
                        || Prims.contains(mode.play().effect(), "move_to_ready"));
            }
            case "enters_combat" -> entersCombat(g, a);
            // the action names one of the Methuselah's minions among its targets (Talley, RTR 20080808)
            case "pool_burned_by" -> a.poolBurned.getOrDefault(((Meth) expr(g, args.getFirst(), env)).seat(), 0);
            case "vp_gained_by" -> a.vpGained.contains(((Meth) expr(g, args.getFirst(), env)).seat());
            case "blocks_declined" -> a.blocksDeclined;
            case "corruption_burned_by" -> a.corruptionBurned.contains(((Meth) expr(g, args.getFirst(), env)).seat());
            case "targets_location_or_equipment" -> a.aims().stream().anyMatch(x -> x.card() >= 0 && Game.inPlay(g.card(x.card()).zone)
                    && (g.program(x.card()).tags().contains("location") || CardRegistry.is(g.program(x.card()), CardType.EQUIPMENT)));
            case "targets_location_of" -> {
                int seat = ((Meth) expr(g, args.getFirst(), env)).seat();
                yield a.aims().stream().anyMatch(x -> x.card() >= 0 && g.program(x.card()).tags().contains("location")
                        && g.controller(x.card()) == seat);
            }
            case "targets_card" -> {
                int t = ((CardRef) expr(g, args.getFirst(), env)).iid();
                yield a.aims().stream().anyMatch(x -> x.card() == t);
            }
            case "woken" -> a.woken.contains(((CardRef) expr(g, args.getFirst(), env)).iid());
            case "targets_minion" -> {
                int m = ((CardRef) expr(g, args.getFirst(), env)).iid();
                yield a.aims.stream().anyMatch(x -> x.card() == m);
            }
            case "targets_marked" -> {
                // a target named so, carrying the tag, or bearing a card named so or with the tag (Mithraic Cultist:
                // "actions directed at Mithras or a Mithraic Mysteries card or member")
                String nm = String.valueOf(expr(g, args.getFirst(), env));
                String tag = String.valueOf(expr(g, args.get(1), env));
                yield a.aims.stream().anyMatch(x -> x.card() >= 0 && (nm.equals(g.name(x.card())) || g.program(x.card()).tags().contains(tag)
                        || g.card(x.card()).attached.stream().anyMatch(c -> g.program(c).tags().contains(tag))));
            }
            case "burned_minion_of" -> {
                int seat = ((Meth) expr(g, args.getFirst(), env)).seat();
                yield a.burned.stream().anyMatch(b -> b[1] == seat);
            }
            case "targets_minion_of" -> {
                int seat = ((Meth) expr(g, args.getFirst(), env)).seat();
                int except = args.size() > 1 && args.get(1) != null ? ((CardRef) expr(g, args.get(1), env)).iid() : -1;
                String sect = args.size() > 2 && args.get(2) != null ? String.valueOf(expr(g, args.get(2), env)) : null;
                String clan = args.size() > 3 && args.get(3) != null ? String.valueOf(expr(g, args.get(3), env)) : null;
                boolean ally = args.size() > 4 && args.get(4) != null && bool(g, args.get(4), env);
                yield a.targetsMinionOf(g, seat, except, sect, clan, ally);
            }
            // "a card on this minion" (Bind the Night-Walker)
            case "targets_card_on" -> {
                int m = ((CardRef) expr(g, args.getFirst(), env)).iid();
                yield a.aims().stream().anyMatch(x -> x.card() >= 0 && g.card(x.card()).host() == m);
            }
            // "directed at you (or a card you control)": a card of the Methuselah's among its targets
            case "targets_card_of" -> {
                int seat = ((Meth) expr(g, args.getFirst(), env)).seat();
                yield a.aims().stream().anyMatch(x -> x.card() >= 0 && g.controller(x.card()) == seat);
            }
            case "targets_non_mortal" -> a.aims().stream().anyMatch(x -> x.card() >= 0 && g.isMinion(x.card())
                    && !mortal(g, x.card()));
            // no card targets yet: a directed action is directed at its target Methuselah only
            case "blocked_by" -> {
                int m = ((CardRef) expr(g, args.getFirst(), env)).iid();
                int since = args.size() > 1 && args.get(1) != null ? ((Number) expr(g, args.get(1), env)).intValue() : 0;
                yield a.blocks.subList(Math.min(since, a.blocks.size()), a.blocks.size()).contains(m);
            }
            case "attempted_block_by" -> {
                int m = ((CardRef) expr(g, args.getFirst(), env)).iid();
                yield a.blocker == m || a.attempted.contains(m);
            }
            case "directed_at_marked" -> {
                int card = ((CardRef) expr(g, args.getFirst(), env)).iid();
                // "the same Methuselah (or same set of Methuselahs)"; the controller of the vampire the card is on is
                // not part of the marked set (Marked Path, LSJ 20100527)
                int bearer = g.card(card).host();
                int owner = bearer >= 0 ? g.controller(bearer) : g.controller(card);
                java.util.Set<Integer> marked = new java.util.HashSet<>(g.card(card).markedSeats);
                marked.remove(owner);
                java.util.Set<Integer> now = new java.util.HashSet<>(ActionTask.directedSeats(g, a));
                yield !marked.isEmpty() && marked.equals(now);
            }
            case "directed_at_without" -> {
                Object sect = expr(g, args.getFirst(), env);
                yield ActionTask.directedSeats(g, a).stream().anyMatch(seat -> g.player(seat).zone(Zone.READY).stream()
                        .noneMatch(v -> g.isVampire(v) && sect.equals(g.sect(v))));
            }
            case "directed_at" -> a.directed() && a.target == ((Meth) expr(g, args.getFirst(), env)).seat();
            case "blood_lost_by" -> a.bloodLostTo.getOrDefault(((CardRef) expr(g, args.getFirst(), env)).iid(), 0);
            case "combat_ended_by" -> a.combatEnders.contains(((CardRef) expr(g, args.getFirst(), env)).iid());
            case "reactions_unplayable" -> {
                int m = ((CardRef) expr(g, args.getFirst(), env)).iid();
                int other = ((CardRef) expr(g, args.get(1), env)).iid();
                yield a.stack.stream().anyMatch(p -> p.minion() == m && p.card() >= 0
                        && CardRegistry.is(g.program(p.card()), CardType.REACTION) && !CardPlays.meetsRequirements(g,
                        g.controller(other), g.program(p.card()), g.program(p.card()).modes().get(Math.min(Math.max(g.card(p.card()).mode, 0),
                        g.program(p.card()).modes().size() - 1)), other));
            }
            case "targets_clan" -> {
                Object clan = expr(g, args.getFirst(), env);
                yield a.aims.stream().anyMatch(x -> x.card() >= 0 && g.isVampire(x.card()) && g.clans(x.card()).contains(clan));
            }
            case "block_decided" -> {
                int seat = ((Meth) expr(g, args.getFirst(), env)).seat();
                yield a.passed.contains(seat) || a.blocker >= 0 && g.controller(a.blocker) == seat;
            }
            default -> throw new Unsupported("action." + name);
        };
    }

    /** The action is one to enter combat: its card's (or card ability's) effect enters combat (Lithrac, Enrage [PRE]). */
    static boolean entersCombat(Game g, ActionState a) {
        if (a.card < 0) {
            return false;
        }
        var p = g.program(a.card);
        boolean found = false;
        if (!a.fromAbility) {
            var mode = p.modes().get(Math.min(Math.max(a.cardMode, 0), p.modes().size() - 1));
            found = mode.play() != null && Prims.contains(mode.play().effect(), "enter_combat");
        } else {
            for (var mode : p.modes()) {
                for (var ab : mode.abilities()) {
                    found |= ab.play().act() != null && Prims.contains(ab.play().effect(), "enter_combat");
                }
            }
        }
        return found || a.kind.equals("redlist");
    }


    /**
     * A vampire trait met "as if" (Vidal Jarbeaux): the value tried while a card's requirements are checked, or the one
     * the card was played with, for that card only; null when neither names the minion.
     */
    static Boolean asIfTrait(Game g, int iid, String trait, Map<String, Object> env) {
        String key = iid + "|" + trait + "|";
        if (g.traitProbe != null && g.traitProbe.startsWith(key)) {
            return Boolean.parseBoolean(g.traitProbe.substring(key.length()));
        }
        if (env.get("self") instanceof CardRef self && g.traitGrants.getOrDefault(self.iid(), "").startsWith(key)) {
            return Boolean.parseBoolean(g.traitGrants.get(self.iid()).substring(key.length()));
        }
        return null;
    }

    /** The card requires the Discipline in one of its modes, or (a card whose modes name none: a power) in its traits. */
    static boolean requiresDiscipline(Game g, int iid, Object d) {
        String want = d instanceof com.github.enerccio.vtes.cards.DisciplineLevel l ? l.discipline().name() : String.valueOf(d);
        boolean found = false;
        for (Ir.ModeProgram mode : g.program(iid).modes()) {
            for (com.github.enerccio.vtes.cards.DisciplineLevel l : mode.selector().disciplines()) {
                found |= l.discipline().name().equals(want);
            }
        }
        // a card whose modes name no Discipline (a power: "a power that requires innocence") reads its traits
        boolean noneInModes = g.program(iid).modes().stream().allMatch(md -> md.selector().disciplines().isEmpty());
        for (var alt : g.program(iid).traits().disciplines()) {
            for (com.github.enerccio.vtes.cards.DisciplineLevel l : alt) {
                found |= noneInModes && l.discipline().name().equals(want);
            }
        }
        return found;
    }

}
