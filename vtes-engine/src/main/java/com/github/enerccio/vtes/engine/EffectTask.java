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

    private sealed interface Work permits Run, Bind, BeginBatch, EndBatch, Allocate {
    }

    /** Allocating points one at a time ({@code allocate}): what is given so far, by seat. */
    private record Allocate(String name, List<Integer> points, int left, int minRecipients, int exclude,
                            List<Integer> within) implements Work {
    }

    private record Run(Ir.Effect effect) implements Work {
    }

    private record Bind(String name, Object value) implements Work {
    }

    private record BeginBatch() implements Work {
    }

    private record EndBatch() implements Work {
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

    /** @param env binds you, self, this and the play's targets */
    EffectTask(Ir.Effect effect, Map<String, Object> env, int seat, int source) {
        this(effect, env, seat, source, false);
    }

    EffectTask(Ir.Effect effect, Map<String, Object> env, int seat, int source, boolean cost) {
        this.seat = seat;
        this.source = source;
        this.cost = cost;
        this.work = List.of(new Run(effect));
        this.env = Map.copyOf(env);
    }

    @Override
    protected Step step(Game g) {
        while (!work.isEmpty()) {
            Work w = work.getFirst();
            work = work.subList(1, work.size());
            switch (w) {
                case Bind b -> bind(b.name(), b.value());
                case BeginBatch b -> g.batch++;
                case EndBatch b -> g.endBatch();
                case Allocate a -> {
                    return allocate(g, a);
                }
                case Run r -> {
                    Step s = run(g, r.effect());
                    if (s != null) {
                        return s;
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

    private Step run(Game g, Ir.Effect e) {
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
                prepend(List.of(new Allocate(l.name(), List.copyOf(zero), Prims.intArg(g, a.get(0), env),
                        a.size() > 1 && a.get(1) != null ? Prims.intArg(g, a.get(1), env) : 1,
                        a.size() > 2 && a.get(2) != null ? Prims.seatArg(g, a.get(2), env) : -1, null)));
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
            case Ir.Let l -> bind(l.name(), Eval.expr(g, l.value(), env));
            case Ir.Lasting l when l.scope().equals("referendum") ->
                    prepend(List.of(new Run(l.body()))); // "in this referendum": applied now, ends with it
            case Ir.Lasting l -> {
                // the action is remembered as it is now, not read again later (cannot_repeat_action)
                Map<String, Object> frozen = new HashMap<>(env);
                if (g.action != null) {
                    frozen.put("action", new Eval.ActionKey(g.action.key));
                }
                int key = switch (l.scope()) {
                    case "turn" -> g.turnNumber;
                    case "action" -> g.action.id;
                    case "next_unlock" -> g.player(seat).unlocks + 1; // through their next unlock phase
                    default -> g.combat != null ? g.combat.id : g.nextCombatId; // combat, first_round: the resulting one
                };
                g.lasting.add(new Game.LastingEffect(g.nextLastingId++, l.scope(), key, g.action == null ? -1 : g.action.id,
                        l.body(), Map.copyOf(frozen), seat, source));
            }
            case Ir.On o -> g.triggers.add(new Game.Trigger(o.timing().timing().name(), o.condition(), o.body(), env, seat,
                    source, g.action.id));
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
                if (found.isEmpty()) {
                    return null; // nothing to choose: the rest of the sentence does nothing
                }
                int by = c.by() == null ? seat : Prims.seatArg(g, c.by(), env);
                List<Question.Option> options = new ArrayList<>();
                for (Object o : found) {
                    options.add(Question.Option.of(Choices.id(o), Choices.label(g, o)));
                }
                asking = e;
                return ask(new Question(by, "effect.choose", about(g) + "choose " + c.name(), options, false));
            }
            case Ir.May m -> {
                asking = e;
                return ask(new Question(seat, "effect.may", about(g) + "optional effect",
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
                asking = e;
                return ask(new Question(seat, "effect.either", about(g) + "choose one", options, false));
            }
            case Ir.Invoke inv -> Prims.exec(g, inv, env, source);
            default -> throw new Unsupported(e.getClass().getSimpleName());
        }
        return null;
    }

    /** The card the effect comes from, opening the prompt ("Kine Resources Contested: allocate 3 point(s)"). */
    private String about(Game g) {
        return source >= 0 ? g.name(source) + ": " : "";
    }

    /** Asks for the next point; once fewer points are left than recipients still needed, only new ones are offered. */
    private Step allocate(Game g, Allocate a) {
        long given = a.points().stream().filter(x -> x > 0).count();
        boolean forceNew = a.minRecipients() - given >= a.left();
        List<Question.Option> options = new ArrayList<>();
        for (int seat : g.alive()) {
            if (seat != a.exclude() && (!forceNew || a.points().get(seat) == 0)
                    && (a.within() == null || a.points().get(seat) < a.within().get(seat))) {
                options.add(Question.Option.of("methuselah:" + seat, "1 point to " + g.seatName(seat)));
            }
        }
        allocating = a;
        return ask(new Question(seat, "effect.allocate", about(g) + "allocate " + a.left() + " point(s)", options, false));
    }

    @Override
    protected void answer(Game g, Question q, Question.Option chosen) {
        if (allocating != null) {
            Allocate a = allocating;
            allocating = null;
            List<Integer> points = new ArrayList<>(a.points());
            int to = ((Eval.Meth) Choices.parse(chosen.id())).seat();
            points.set(to, points.get(to) + 1);
            prepend(List.of(a.left() > 1
                    ? new Allocate(a.name(), List.copyOf(points), a.left() - 1, a.minRecipients(), a.exclude(), a.within())
                    : new Bind(a.name(), new Eval.Alloc(List.copyOf(points)))));
            return;
        }
        Ir.Effect e = asking;
        asking = null;
        switch (e) {
            case Ir.Choose c -> {
                bind(c.name(), Choices.parse(chosen.id()));
                if (c.body() != null) {
                    prepend(List.of(new Run(c.body())));
                }
            }
            case Ir.May m -> {
                if (!chosen.pass()) {
                    prepend(List.of(new Run(m.body())));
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
    private static String describe(Ir.Effect e) {
        return switch (e) {
            case Ir.Invoke inv -> inv.primitive().name();
            case Ir.Seq s -> String.join(", ", s.steps().stream().map(EffectTask::describe).toList());
            case Ir.Together t -> String.join(" and ", t.parts().stream().map(EffectTask::describe).toList());
            case Ir.Choose c -> describe(c.body());
            default -> e.getClass().getSimpleName().toLowerCase();
        };
    }
}
