package com.github.enerccio.vtes.engine;

import com.github.enerccio.vtes.dsl.ir.Ir;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Runs a card's effect, step by step, asking its controller when the script has a decision ({@code choose},
 * {@code may}, {@code either}). The remaining work and the bindings are immutable values, so the task copies with the
 * game. Separate statements run in order (ENGINE-CONV-002); {@code together} and {@code for each} are one batch, so
 * ousts they cause are simultaneous (ENGINE-CONV-008).
 */
final class EffectTask extends Task {

    private sealed interface Work permits Run, Bind, BeginBatch, EndBatch, MayEnd, Allocate, Select, Pick, Seating {
    }

    /** Choosing cards one at a time ({@code select}): the cards left to choose from, those chosen, how many more. */
    private record Select(String name, List<Integer> pool, List<Integer> chosen, int left, boolean exact, int by,
                          boolean onePerName) implements Work {
        Select(String name, List<Integer> pool, List<Integer> chosen, int left, boolean exact, int by) {
            this(name, pool, chosen, left, exact, by, false);
        }
    }

    /** Choosing a seating order one seat at a time ({@code pick_seating}): the seats so far, clockwise from the chooser. */
    private record Seating(String name, List<Integer> order) implements Work {
    }

    /** Allocating points one at a time ({@code allocate}): what is given so far, by seat. */
    private record Allocate(String name, List<Integer> points, int left, int minRecipients, int exclude,
                            List<Integer> within, boolean toCards, Map<Integer, Integer> cardPoints, boolean toVampires,
                            boolean toMinions)
            implements Work {
        Allocate(String name, List<Integer> points, int left, int minRecipients, int exclude, List<Integer> within) {
            this(name, points, left, minRecipients, exclude, within, false, Map.of(), false, false);
        }

        Allocate(String name, List<Integer> points, int left, int minRecipients, int exclude, List<Integer> within,
                 boolean toCards, Map<Integer, Integer> cardPoints) {
            this(name, points, left, minRecipients, exclude, within, toCards, cardPoints, false, false);
        }
    }

    /** Choosing Methuselahs one at a time ({@code pick_methuselahs}): 1 by seat for each chosen, at least min. */
    private record Pick(String name, List<Integer> chosen, int min) implements Work {
    }

    private record Run(Ir.Effect effect) implements Work {
    }

    private record Bind(String name, Object value) implements Work {
    }

    private record BeginBatch() implements Work {
    }

    private record EndBatch() implements Work {
    }

    /** The end of an accepted {@code may}: a {@code choose} inside it may be declined, which drops the work up to here. */
    private record MayEnd() implements Work {
    }

    private final int seat;
    private final int source;
    /** Running a cost: only the payable options of an {@code either} or {@code choose} are offered. */
    private final boolean cost;
    private List<Work> work;
    private Map<String, Object> env;
    /** The decision asked, while waiting for its answer. */
    private Ir.Effect asking;
    private Allocate allocating;
    private Pick picking;
    private Seating seating;
    private Select selecting;
    private int nextTemp;
    /** An accepted {@code may} has done nothing yet: a {@code choose} in it may still be declined ("never mind"). */
    private boolean mayUntouched;

    /** @param env binds you, self, this and the play's targets */
    EffectTask(Ir.Effect effect, Map<String, Object> env, int seat, int source) {
        this(effect, env, seat, source, false);
    }

    /** The action whose "after combat ends" effect this is, still to run (Form of Mist [PRO]'s continuation), else -1. */
    int afterCombatOf = -1;
    /** Whether that effect unlocks (an unlock is not lost to a new combat: RTR 20020501). */
    boolean unlocks;

    EffectTask(Ir.Effect effect, Map<String, Object> env, int seat, int source, boolean cost) {
        this.seat = seat;
        this.source = source;
        this.cost = cost;
        this.work = List.of(new Run(effect));
        this.env = Map.copyOf(env);
    }

    @Override
    protected Step step(Game g) {
        g.effectSource = source;
        g.reading = source;
        while (!work.isEmpty()) {
            Work w = work.getFirst();
            work = work.subList(1, work.size());
            switch (w) {
                case Bind b -> bind(b.name(), b.value());
                case BeginBatch b -> g.batch++;
                case EndBatch b -> g.endBatch();
                case MayEnd b -> {
                }
                case Allocate a -> {
                    return allocate(g, a);
                }
                case Pick p -> {
                    return pick(g, p);
                }
                case Seating st -> {
                    List<Integer> left = new ArrayList<>();
                    for (int s : g.alive()) {
                        if (!st.order().contains(s)) {
                            left.add(s);
                        }
                    }
                    if (left.size() <= 1) {
                        List<Integer> order = new ArrayList<>(st.order());
                        order.addAll(left);
                        List<Integer> points = new ArrayList<>();
                        g.players.forEach(pl -> points.add(g.players.size())); // the ousted go last: no one sits by them
                        for (int i = 0; i < order.size(); i++) {
                            points.set(order.get(i), i);
                        }
                        bind(st.name(), new Eval.Alloc(List.copyOf(points)));
                        continue;
                    }
                    seating = st;
                    List<Question.Option> options = new ArrayList<>();
                    for (int s : left) {
                        options.add(Question.Option.of("seat:" + s, g.seatName(s)));
                    }
                    return ask(new Question(seat, "effect.seating", about(g) + "who sits to the left of "
                            + g.seatName(st.order().getLast()) + "?", options, false));
                }
                case Select x -> {
                    if (x.left() <= 0 || x.pool().isEmpty()) {
                        bind(x.name(), new Eval.Cards(x.chosen()));
                        continue;
                    }
                    List<Question.Option> options = new ArrayList<>();
                    for (int c : x.pool()) {
                        options.add(Question.Option.of("card:" + c, x.onePerName()
                                ? g.seatName(g.controller(c)) + "'s " + g.name(c) : g.name(c)));
                    }
                    if (!x.exact()) {
                        options.add(Question.Option.pass("done"));
                    }
                    selecting = x;
                    return ask(new Question(x.by(), "effect.select", about(g) + "choose " + x.left() + " more card(s)", options, false));
                }
                case Run r -> {
                    if (r.effect() instanceof Ir.Invoke i && i.primitive().name().equals("enter_combat")) {
                        // "Enter combat with a minion. At the end of that combat ..." (Abuse of Power): what waits for it is there as it begins
                        while (!work.isEmpty() && work.getFirst() instanceof Run(Ir.On on)) {
                            work = work.subList(1, work.size());
                            run(g, on);
                        }
                    }
                    Step s;
                    try {
                        s = run(g, r.effect());
                    } catch (Unbound u) {
                        g.log(about(g) + "nothing to do (" + u.getMessage() + ")");
                        s = null;
                    } catch (GameStopped x) {
                        throw x;
                    } catch (RuntimeException x) {
                        // a custom card's statement that can't be run is left out, the rest goes on (ENGINE-CONV-044)
                        if (source < 0 || !CardRegistry.custom(g.card(source).cardId)) {
                            throw x;
                        }
                        g.log(about(g) + "this part could not be run (" + g.skip(source, x) + ")");
                        s = null;
                    }
                    if (s != null) {
                        return s;
                    }
                    if (g.stack.peek() != this) {
                        return AGAIN; // a primitive pushed a task (discard down, a point-by-point choice)
                    }
                }
            }
            if (g.over) {
                return DONE;
            }
        }
        g.effectEnv = env; // the bindings, for a task that needs them afterwards (the referendum's terms)
        return DONE;
    }

    int source() {
        return source;
    }

    private Step run(Game g, Ir.Effect e) {
        g.work(1);
        switch (e) {
            case null -> {
            }
            case Ir.Seq s -> prepend(s.steps().stream().map(x -> (Work) new Run(x)).toList());
            case Ir.Together t -> {
                List<Work> w = new ArrayList<>();
                w.add(new BeginBatch());
                t.parts().forEach(x -> w.add(new Run(x)));
                w.add(new EndBatch());
                prepend(w);
            }
            case Ir.If i -> prepend(List.of(new Run(Eval.bool(g, i.condition(), env) ? i.then() : i.otherwise())));
            case Ir.Let l when l.value() instanceof Ir.Query q && q.primitive().name().equals("allocate") -> {
                List<Ir.Expr> a = q.args();
                List<Integer> zero = new ArrayList<>();
                g.players.forEach(p -> zero.add(0));
                int total = Prims.intArg(g, a.get(0), env);
                if (total <= 0) {
                    prepend(List.of(new Bind(l.name(), new Eval.Alloc(List.copyOf(zero)))));
                    break;
                }
                prepend(List.of(new Allocate(l.name(), List.copyOf(zero), total,
                        a.size() > 1 && a.get(1) != null ? Prims.intArg(g, a.get(1), env) : 1,
                        a.size() > 2 && a.get(2) != null ? Prims.seatArg(g, a.get(2), env) : -1, null,
                        // "among one or more Methuselahs, locations, and equipment" (Revolutionary Council)
                        a.size() > 3 && a.get(3) != null && Eval.bool(g, a.get(3), env), Map.of(),
                        // "among one or more ready vampires" (Dmitra Ilyanova); "among one or more minions" (Will-o'-the-Wisp)
                        a.size() > 4 && a.get(4) != null && Eval.bool(g, a.get(4), env)
                                || a.size() > 5 && a.get(5) != null && Eval.bool(g, a.get(5), env),
                        a.size() > 5 && a.get(5) != null && Eval.bool(g, a.get(5), env))));
            }
            case Ir.Let l when l.value() instanceof Ir.Query q && q.primitive().name().equals("pick_methuselahs") -> {
                List<Integer> none = new ArrayList<>();
                g.players.forEach(p -> none.add(0));
                if (q.args().size() > 1 && q.args().get(1) != null) {
                    // "who are not chosen for any other Year of Fortune in play": -1, never offered, of no count
                    int card = Prims.cardArg(g, q.args().get(1), env);
                    for (int o = 0; o < g.cards.size(); o++) {
                        if (o != card && Game.inPlay(g.card(o).zone) && g.name(o).equals(g.name(card))) {
                            for (Map.Entry<String, Integer> k : g.card(o).kinds.entrySet()) {
                                int at = k.getKey().indexOf('@');
                                if (at >= 0 && k.getValue() > 0) {
                                    none.set(Integer.parseInt(k.getKey().substring(at + 1)), -1);
                                }
                            }
                        }
                    }
                }
                prepend(List.of(new Pick(l.name(), List.copyOf(none), Prims.intArg(g, q.args().getFirst(), env))));
            }
            case Ir.Let l when l.value() instanceof Ir.Query q && q.primitive().name().equals("limit_allocation") -> {
                // within the bounds of the terms (LSJ 20010606): asked only when the allocation is over the limit
                Eval.Alloc alloc = (Eval.Alloc) Eval.expr(g, q.args().get(0), env);
                int max = Prims.intArg(g, q.args().get(1), env);
                int total = alloc.points().stream().mapToInt(Integer::intValue).sum();
                List<Integer> zero = new ArrayList<>();
                g.players.forEach(p -> zero.add(0));
                if (total <= max) {
                    bind(l.name(), alloc);
                } else if (max <= 0) {
                    bind(l.name(), new Eval.Alloc(List.copyOf(zero)));
                } else {
                    prepend(List.of(new Allocate(l.name(), List.copyOf(zero), max, 0, -1, alloc.points())));
                }
            }
            case Ir.Let l when l.value() instanceof Ir.Query q && q.primitive().name().equals("pick_seating") ->
                    prepend(List.of(new Seating(l.name(), List.of(seat))));
            case Ir.Let l when l.value() instanceof Ir.Query q && q.primitive().name().equals("pick_yields") -> {
                // "for each contested card, choose which Methuselah should yield" (Praxis Solomon): one copy of each name
                // contested by two or more
                List<Integer> pool = new ArrayList<>();
                java.util.Set<String> names = new java.util.HashSet<>();
                for (int c : Choices.zoneCards(g, new Choices.ZoneRef(-1, Zone.CONTESTED))) {
                    long copies = Choices.zoneCards(g, new Choices.ZoneRef(-1, Zone.CONTESTED)).stream()
                            .filter(o -> g.name(o).equals(g.name(c))).count();
                    if (copies >= 2) {
                        pool.add(c);
                        names.add(g.name(c));
                    }
                }
                prepend(List.of(new Select(l.name(), List.copyOf(pool), List.of(), names.size(), true, seat, true)));
            }
            case Ir.Let l when l.value() instanceof Ir.Query q && q.primitive().name().equals("select") ->
                    prepend(List.of(select(g, l.name(), q, null, null)));
            case Ir.Let l -> bind(l.name(), Eval.expr(g, l.value(), env));
            case Ir.Lasting l when l.scope().equals("referendum") ->
                    prepend(List.of(new Run(l.body()))); // "in this referendum": applied now, ends with it
            case Ir.Lasting l -> {
                mayUntouched = false;
                // the action is remembered as it is now, not read again later (cannot_repeat_action)
                Map<String, Object> frozen = new HashMap<>(env);
                if (g.action != null) {
                    frozen.put("action", new Eval.ActionKey(g.action.key, g.action.acting, g.action.id));
                }
                int key = switch (l.scope()) {
                    case "turn" -> g.turnNumber;
                    case "action" -> g.action.id;
                    case "next_unlock" -> g.player(seat).unlocks + 1; // through their next unlock phase
                    case "round" -> g.combat.id * Game.LastingEffect.ROUNDS + g.combat.round;
                    case "game" -> 0; // "for the remainder of the game" (Camarilla Exemplary)
                    // "as long as he or she remains in torpor" (Wooden Stake): the minion of its first modifier, the
                    // effect dropped as that minion leaves torpor
                    case "torpor" -> Prims.cardArg(g, firstInvoke(l.body()).args().getFirst(), env);
                    default -> g.combat != null ? g.combat.id : g.nextCombatId; // combat, first_round: the resulting one
                };
                g.stateDirty = true; // a lasting effect may change what a state check reads
                g.handsDirty = true; // a lasting hand size (Relentless Pursuit [POT])
                g.lasting.add(new Game.LastingEffect(g.nextLastingId++, l.scope(), key, g.action == null ? -1 : g.action.id,
                        l.body(), Map.copyOf(frozen), seat, source));
            }
            // "unlock this vampire during the next discard phase", "at the end of the turn" (Engling Fury, Muricia's Call):
            // a trigger of the turn, not of the action (Game.TURN_TRIGGERS)
            // made outside an action (a master card: Danse Macabre's "once this turn, when ..."): a trigger of the turn too
            case Ir.On o when Game.UNTIL_FIRED_TRIGGERS.contains(o.timing().timing().name()) -> g.triggers.add(new Game.Trigger(
                    o.timing().timing().name(), o.condition(), o.body(), env, seat, source, Game.UNTIL_FIRED));
            case Ir.On o when Game.TURN_TRIGGERS.contains(o.timing().timing().name()) || g.action == null -> g.triggers.add(new Game.Trigger(
                    o.timing().timing().name(), o.condition(), o.body(), env, seat, source, -1 - g.turnNumber));
            case Ir.On o -> g.triggers.add(new Game.Trigger(o.timing().timing().name(), o.condition(), o.body(), env, seat,
                    source, g.action.id));
            case Ir.ForEach f when f.zone() instanceof Ir.Query q && q.primitive().name().equals("select") -> {
                // "for each of N cards chosen from Z where W": the choice first (among the cards meeting W), then each
                String tmp = "$select" + nextTemp++;
                prepend(List.of(select(g, tmp, q, f.name(), f.where()),
                        new Run(new Ir.ForEach(f.name(), f.type(), new Ir.Var(tmp, com.github.enerccio.vtes.dsl.catalog.Type.ZONE),
                                f.where(), f.body()))));
            }
            case Ir.ForEach f -> {
                List<Work> w = new ArrayList<>();
                w.add(new BeginBatch());
                for (Object o : Choices.candidates(g, f.name(), f.type(), f.zone(), f.where(), env)) {
                    w.add(new Bind(f.name(), o));
                    w.add(new Run(f.body()));
                }
                w.add(new EndBatch());
                prepend(w);
            }
            case Ir.Choose c -> {
                List<Object> found = new ArrayList<>(Choices.candidates(g, c.name(), c.type(), c.zone(), c.where(), env));
                if (cost) {
                    found.removeIf(o -> {
                        Map<String, Object> e2 = new HashMap<>(env);
                        e2.put(c.name(), o);
                        return !Abilities.payable(g, c.body(), e2);
                    });
                }
                Prims.onlyBlocker(g, source, c.body(), c.name(), found);
                if (found.isEmpty()) {
                    return null; // nothing to choose: the rest of the sentence does nothing
                }
                int by = c.by() == null ? seat : Prims.seatArg(g, c.by(), env);
                List<Question.Option> options = new ArrayList<>();
                for (Object o : found) {
                    options.add(Question.Option.of(Choices.id(o), Choices.label(g, o, by)));
                }
                if (!cost && mayUntouched && work.stream().anyMatch(x -> x instanceof MayEnd)) {
                    options.add(Question.Option.pass("never mind")); // inside an optional effect already accepted: back out
                }
                asking = e;
                return ask(new Question(by, "effect.choose", about(g) + "choose " + c.name(), options, false));
            }
            case Ir.May m -> {
                asking = e;
                return ask(new Question(m.by() == null ? seat : Prims.seatArg(g, m.by(), env), "effect.may", about(g) + "optional effect",
                        List.of(Question.Option.of("yes", "yes"), Question.Option.pass("no")), false));
            }
            case Ir.Either x -> {
                List<Question.Option> options = new ArrayList<>();
                for (int i = 0; i < x.options().size(); i++) {
                    if (cost && !Abilities.payable(g, x.options().get(i), env) || !Prims.optionUsable(g, x.options().get(i), env)) {
                        continue;
                    }
                    options.add(Question.Option.of("option:" + i, describe(x.options().get(i))));
                }
                if (options.isEmpty()) {
                    return null; // no option can be done now
                }
                asking = e;
                return ask(new Question(x.by() == null ? seat : Prims.seatArg(g, x.by(), env), "effect.either",
                        about(g) + "choose one", options, false));
            }
            // a modifier in an effect other than the action's own numbers ("the chosen vampire cannot block this
            // action", Seduction) lasts the current action: a lasting action block (catalog: effect)
            case Ir.Invoke inv when Prims.impliedLasting(inv) && g.action != null ->
                    run(g, new Ir.Lasting("action", inv));
            case Ir.Invoke inv -> {
                mayUntouched = false; // something happened: backing out of the optional effect could no longer undo it
                Prims.exec(g, inv, env, source);
            }
            default -> throw new Unsupported(e.getClass().getSimpleName());
        }
        return null;
    }

    /** A {@code select(zone, max, by:, exact:)}: the pool is the zone's cards meeting {@code where} (as {@code name}). */
    private Select select(Game g, String bindAs, Ir.Query q, String name, Ir.Expr where) {
        List<Ir.Expr> a = q.args();
        List<Integer> pool = new ArrayList<>();
        Map<String, Object> e = new HashMap<>(env);
        boolean libraryOnly = a.size() > 4 && a.get(4) != null && Eval.bool(g, a.get(4), env);
        for (int c : Choices.zoneCards(g, Eval.expr(g, a.get(0), env))) {
            if (libraryOnly && g.program(c).traits().crypt()) {
                continue;
            }
            if (where != null) {
                e.put(name, new Eval.CardRef(c));
                if (!Eval.bool(g, where, e)) {
                    continue;
                }
            }
            pool.add(c);
        }
        int max = Prims.intArg(g, a.get(1), env);
        int by = a.size() > 2 && a.get(2) != null ? Prims.seatArg(g, a.get(2), env) : seat;
        boolean exact = a.size() > 3 && a.get(3) != null && Eval.bool(g, a.get(3), env);
        // exactly max, or all if fewer: then nothing is left to choose
        if (exact && pool.size() <= max) {
            return new Select(bindAs, List.of(), List.copyOf(pool), 0, true, by);
        }
        return new Select(bindAs, List.copyOf(pool), List.of(), max, exact, by);
    }

    /** The card the effect comes from, opening the prompt ("Kine Resources Contested: allocate 3 point(s)"). */
    private String about(Game g) {
        return source >= 0 ? g.name(source) + ": " : "";
    }

    /** Asks for the next point; once fewer points are left than recipients still needed, only new ones are offered. */
    private Step allocate(Game g, Allocate a) {
        long given = a.points().stream().filter(x -> x > 0).count() + a.cardPoints().size();
        boolean forceNew = a.minRecipients() - given >= a.left();
        List<Question.Option> options = new ArrayList<>();
        for (int seat : g.alive()) {
            if (a.toVampires()) {
                break;
            }
            if (seat != a.exclude() && (!forceNew || a.points().get(seat) == 0)
                    && (a.within() == null || a.points().get(seat) < a.within().get(seat))) {
                options.add(Question.Option.of("methuselah:" + seat, "1 point to " + g.seatName(seat)));
            }
        }
        if (a.toCards()) {
            for (int c : Abilities.inPlay(g)) {
                Ir.CardProgram p = g.program(c);
                if ((p.tags().contains("location") || CardRegistry.is(p, com.github.enerccio.vtes.cards.CardType.EQUIPMENT)) && (!forceNew || !a.cardPoints().containsKey(c))) {
                    options.add(Question.Option.of("allotcard:" + c, "1 point to " + g.name(c)));
                }
            }
        }
        if (a.toVampires()) {
            for (PlayerState ps : g.players) {
                for (int v : ps.zone(Zone.READY)) {
                    if ((a.toMinions() ? g.isMinion(v) : g.isVampire(v)) && (!forceNew || !a.cardPoints().containsKey(v))) {
                        options.add(Question.Option.of("allotcard:" + v, "1 point to " + g.name(v)));
                    }
                }
            }
        }
        allocating = a;
        if (g.referendum != null && !g.referendum.resolved) {
            g.referendum.allocation = a.points(); // the terms as chosen so far: public as they are announced
        }
        return ask(new Question(seat, "effect.allocate", about(g) + "allocate " + a.left() + " point(s)", options, false));
    }

    /** Asks for one more Methuselah ("choose one or more Methuselahs"); done once there are enough. */
    private Step pick(Game g, Pick p) {
        List<Question.Option> options = new ArrayList<>();
        long n = p.chosen().stream().filter(x -> x > 0).count();
        for (int s : g.alive()) {
            if (p.chosen().get(s) == 0) {
                options.add(Question.Option.of("methuselah:" + s, "choose " + g.seatName(s)));
            }
        }
        if (n >= p.min() || options.isEmpty()) {
            if (options.isEmpty()) {
                bind(p.name(), new Eval.Alloc(p.chosen()));
                return AGAIN;
            }
            options.add(Question.Option.pass("done choosing"));
        }
        picking = p;
        return ask(new Question(seat, "effect.pick", about(g) + "choose Methuselahs", options, false));
    }

    @Override
    protected void answer(Game g, Question q, Question.Option chosen) {
        if (picking != null) {
            Pick p = picking;
            picking = null;
            if (chosen.pass()) {
                bind(p.name(), new Eval.Alloc(p.chosen()));
                return;
            }
            List<Integer> c = new ArrayList<>(p.chosen());
            c.set(((Eval.Meth) Choices.parse(chosen.id())).seat(), 1);
            prepend(List.of(new Pick(p.name(), List.copyOf(c), p.min())));
            return;
        }
        if (seating != null) {
            Seating st = seating;
            seating = null;
            List<Integer> order = new ArrayList<>(st.order());
            order.add(Integer.parseInt(chosen.id().substring("seat:".length())));
            prepend(List.of(new Seating(st.name(), List.copyOf(order))));
            return;
        }
        if (selecting != null) {
            Select x = selecting;
            selecting = null;
            if (chosen.pass()) {
                bind(x.name(), new Eval.Cards(x.chosen()));
                return;
            }
            int c = Integer.parseInt(chosen.id().substring("card:".length()));
            List<Integer> pool = new ArrayList<>(x.pool());
            pool.remove(Integer.valueOf(c));
            if (x.onePerName()) {
                pool.removeIf(o -> g.name(o).equals(g.name(c)));
            }
            List<Integer> picked = new ArrayList<>(x.chosen());
            picked.add(c);
            prepend(List.of(new Select(x.name(), List.copyOf(pool), List.copyOf(picked), x.left() - 1, x.exact(), x.by(),
                    x.onePerName())));
            return;
        }
        if (allocating != null) {
            Allocate a = allocating;
            allocating = null;
            List<Integer> points = new ArrayList<>(a.points());
            Map<Integer, Integer> cards = new java.util.HashMap<>(a.cardPoints());
            if (chosen.id().startsWith("allotcard:")) {
                cards.merge(Integer.parseInt(chosen.id().substring("allotcard:".length())), 1, Integer::sum);
            } else {
                int to = ((Eval.Meth) Choices.parse(chosen.id())).seat();
                points.set(to, points.get(to) + 1);
            }
            prepend(List.of(a.left() > 1
                    ? new Allocate(a.name(), List.copyOf(points), a.left() - 1, a.minRecipients(), a.exclude(), a.within(),
                    a.toCards(), Map.copyOf(cards), a.toVampires(), a.toMinions())
                    : new Bind(a.name(), new Eval.Alloc(List.copyOf(points), Map.copyOf(cards)))));
            return;
        }
        Ir.Effect e = asking;
        asking = null;
        switch (e) {
            case Ir.Choose c -> {
                if (chosen.pass()) {
                    // back out of the optional effect: drop its work, closing any batch it had opened ("and" groups)
                    int end = 0;
                    while (!(work.get(end) instanceof MayEnd)) {
                        if (work.get(end) instanceof EndBatch) {
                            g.endBatch();
                        }
                        end++;
                    }
                    work = work.subList(end + 1, work.size());
                    mayUntouched = false;
                    return;
                }
                mayUntouched = false;
                bind(c.name(), Choices.parse(chosen.id()));
                if (c.body() != null) {
                    prepend(List.of(new Run(c.body())));
                }
            }
            case Ir.May m -> {
                if (!chosen.pass()) {
                    mayUntouched = true;
                    prepend(List.of(new Run(m.body()), new MayEnd()));
                }
            }
            case Ir.Either x -> prepend(List.of(new Run(x.options().get(Integer.parseInt(chosen.id().substring(7))))));
            default -> throw new IllegalStateException(String.valueOf(e));
        }
    }

    private void prepend(List<Work> front) {
        List<Work> w = new ArrayList<>(front);
        w.addAll(work);
        work = List.copyOf(w);
    }

    private void bind(String name, Object value) {
        Map<String, Object> e = new HashMap<>(env);
        e.put(name, value);
        env = Map.copyOf(e);
    }

    /** A short label for an {@code either} option: the primitives it calls. */
    static String describe(Ir.Effect e) {
        return switch (e) {
            case Ir.Invoke inv -> inv.primitive().name();
            case Ir.Seq s -> String.join(", ", s.steps().stream().map(EffectTask::describe).toList());
            case Ir.Together t -> String.join(" and ", t.parts().stream().map(EffectTask::describe).toList());
            case Ir.Choose c -> c.zone() instanceof Ir.Query q
                    ? "from " + q.primitive().name() + ": " + describe(c.body()) // "from library: put_ally_in_play"
                    : describe(c.body());
            default -> e.getClass().getSimpleName().toLowerCase();
        };
    }

    /** The first primitive a lasting block calls (the subject of a "torpor" scope). */
    static Ir.Invoke firstInvoke(Ir.Effect e) {
        if (e instanceof Ir.Invoke i) {
            return i;
        }
        if (e instanceof Ir.Seq s) {
            for (Ir.Effect step : s.steps()) {
                Ir.Invoke i = firstInvoke(step);
                if (i != null) {
                    return i;
                }
            }
        }
        return null;
    }
}
