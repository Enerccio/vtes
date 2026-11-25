package com.github.enerccio.vtes.engine;

import com.github.enerccio.vtes.cards.CardType;
import com.github.enerccio.vtes.cards.DisciplineLevel;
import com.github.enerccio.vtes.dsl.ir.Ir;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Action modifiers and reactions played during an action: which plays are legal in a window, and playing one. Only
 * cards whose effect is a set of stealth, intercept and bleed modifiers run so far; anything else in a card's program
 * makes it unplayable here ({@link Unsupported}), never guessed.
 */
final class CardPlays {

    /**
     * Where in the action the play happens. ACTING: the acting Methuselah with no block attempt in progress (state A);
     * BLOCKS_DECLINED: the same in state C; STEALTH: the acting Methuselah during a block attempt; INTERCEPT: the
     * blocking minion during a block attempt (Rulebook p. 26).
     */
    enum Window { ACTING, BLOCKS_DECLINED, STEALTH, INTERCEPT }

    record Play(int card, int mode, int minion) {
        String id() {
            return "play:" + card + ":" + mode + ":" + minion;
        }

        static Play parse(String id) {
            String[] p = id.split(":");
            return new Play(Integer.parseInt(p[1]), Integer.parseInt(p[2]), Integer.parseInt(p[3]));
        }
    }

    /** @param evenIfNotNeeded stealth or intercept usable even when not needed (the card says so) */
    private record Mod(Modifier.Stat stat, int minion, int amount, boolean evenIfNotNeeded) {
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
        return "play " + g.name(p.card) + (sel.isEmpty() ? "" : " " + sel) + " with " + g.name(p.minion);
    }

    static List<Play> legal(Game g, int seat, Window w) {
        ActionState a = g.action;
        List<Play> out = new ArrayList<>();
        if (a == null) {
            return out;
        }
        int minion;
        CardType type;
        if (w == Window.INTERCEPT) {
            if (a.blocker < 0 || g.controller(a.blocker) != seat) {
                return out;
            }
            minion = a.blocker;
            type = CardType.REACTION;
        } else {
            if (a.actingSeat != seat) {
                return out;
            }
            minion = a.acting;
            type = CardType.ACTION_MODIFIER;
        }
        Set<Integer> seen = new java.util.HashSet<>();
        for (int c : g.player(seat).zone(Zone.HAND)) {
            Ir.CardProgram program = g.registry.find(g.card(c).cardId).orElse(null);
            // copies of a card in hand are the same play: offer one
            if (program == null || !program.traits().types().contains(type) || !seen.add(program.id())) {
                continue;
            }
            for (int i = 0; i < program.modes().size(); i++) {
                Play p = new Play(c, i, minion);
                try {
                    if (legal(g, seat, w, type, program, p)) {
                        out.add(p);
                    }
                } catch (Unsupported e) {
                    // the kernel cannot run this mode yet: not offered
                }
            }
        }
        return out;
    }

    private static boolean legal(Game g, int seat, Window w, CardType type, Ir.CardProgram program, Play p) {
        ActionState a = g.action;
        Ir.ModeProgram mode = program.modes().get(p.mode);
        Ir.Play play = mode.play();
        if (play == null || play.act() != null || !play.targets().isEmpty() || !empty(play.cost())
                || !empty(play.terms()) || !empty(play.passes()) || play.replaceUntil() != null || !play.limits().isEmpty()
                || program.traits().requirement() != null) {
            throw new Unsupported("not a plain modifier");
        }
        if (mode.selector().type() != null && mode.selector().type() != type) {
            return false;
        }
        if (!meetsDisciplines(g, program, mode, p.minion) || !meetsClan(g, program, p.minion)) {
            return false;
        }
        Set<String> windows = w == Window.BLOCKS_DECLINED ? Set.of("during_action", "blocks_declined") : Set.of("during_action");
        if (play.when() != null && !windows.contains(play.when().timing().name())) {
            return false;
        }
        Map<String, Object> env = env(seat, p);
        if (play.condition() != null && !Eval.bool(g, play.condition(), env)) {
            return false;
        }
        if (play.requires() != null && !Eval.bool(g, play.requires(), env)) {
            return false;
        }
        // the same minion cannot play the same card more than once each action (Rulebook p. 25)
        if (a.played.contains(p.minion + ":" + program.id())) {
            return false;
        }
        if (bloodCost(program) > g.card(p.minion).counters || poolCost(program) > g.player(seat).pool) {
            return false;
        }
        List<Mod> mods = mods(g, play.effect(), env);
        if (limited(program, mode) && mods.stream().anyMatch(m -> m.stat == Modifier.Stat.BLEED && m.amount > 0)
                && g.modifiers.stream().anyMatch(m -> m.action() == a.id && m.limited() && m.amount() > 0)) {
            return false; // Rulebook p. 20: the bleed is already increased by a card counting against the limit
        }
        boolean stealth = mods.stream().anyMatch(m -> m.stat == Modifier.Stat.STEALTH && m.amount > 0);
        boolean intercept = mods.stream().anyMatch(m -> m.stat == Modifier.Stat.INTERCEPT && m.amount > 0);
        boolean other = mods.stream().anyMatch(m -> m.stat == Modifier.Stat.BLEED || m.evenIfNotNeeded);
        return switch (w) {
            // stealth and intercept only when needed (Rulebook p. 26); a card that also does something else can be
            // played for that, and all of it applies (ENGINE-CONV-018)
            case STEALTH -> stealth;
            case INTERCEPT -> intercept;
            case ACTING, BLOCKS_DECLINED -> other;
        };
    }

    /** The compiler writes a left-out block as an empty sequence. */
    private static boolean empty(Ir.Effect e) {
        return e == null || e instanceof Ir.Seq seq && seq.steps().isEmpty();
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

    private static boolean limited(Ir.CardProgram program, Ir.ModeProgram mode) {
        return program.tags().contains("limited") || mode.tags().contains("limited");
    }

    private static int bloodCost(Ir.CardProgram program) {
        return cost(program.traits().bloodCost());
    }

    private static int poolCost(Ir.CardProgram program) {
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

    private static Map<String, Object> env(int seat, Play p) {
        Map<String, Object> env = new HashMap<>();
        env.put("this", new Eval.CardRef(p.minion));
        env.put("you", new Eval.Meth(seat));
        env.put("self", new Eval.CardRef(p.card));
        env.put("action", new Eval.ActionRef());
        return env;
    }

    private static List<Mod> mods(Game g, Ir.Effect e, Map<String, Object> env) {
        List<Mod> out = new ArrayList<>();
        collect(g, e, env, out);
        return out;
    }

    private static void collect(Game g, Ir.Effect e, Map<String, Object> env, List<Mod> out) {
        switch (e) {
            case null -> {
            }
            case Ir.Seq s -> s.steps().forEach(x -> collect(g, x, env, out));
            case Ir.Together t -> t.parts().forEach(x -> collect(g, x, env, out));
            case Ir.If i -> collect(g, Eval.bool(g, i.condition(), env) ? i.then() : i.otherwise(), env, out);
            case Ir.Invoke inv -> {
                Modifier.Stat stat = switch (inv.primitive().name()) {
                    case "bleed" -> Modifier.Stat.BLEED;
                    case "stealth" -> Modifier.Stat.STEALTH;
                    case "intercept" -> Modifier.Stat.INTERCEPT;
                    default -> throw new Unsupported("primitive " + inv.primitive().name());
                };
                Ir.Expr who = inv.args().get(0);
                int minion = ((Eval.CardRef) (who == null ? env.get("this") : Eval.expr(g, who, env))).iid();
                Ir.Expr always = inv.args().size() > 2 ? inv.args().get(2) : null;
                out.add(new Mod(stat, minion, Eval.integer(g, inv.args().get(1), env),
                        always != null && Eval.bool(g, always, env)));
            }
            default -> throw new Unsupported(e.getClass().getSimpleName());
        }
    }

    /** Pays the costs, puts the card in the ash heap, draws its replacement, applies its modifiers. */
    static void execute(Game g, int seat, Play p) {
        ActionState a = g.action;
        Ir.CardProgram program = g.program(p.card);
        Ir.ModeProgram mode = program.modes().get(p.mode);
        Map<String, Object> env = env(seat, p);
        List<Mod> mods = mods(g, mode.play().effect(), env);
        g.log(g.seatName(seat) + ": " + label(g, p));
        g.card(p.minion).counters -= bloodCost(program);
        g.move(p.card, Zone.ASH_HEAP, g.card(p.card).owner);
        g.draw(seat);
        a.played.add(p.minion + ":" + program.id());
        boolean limited = limited(program, mode);
        for (Mod m : mods) {
            g.modifiers.add(new Modifier(m.stat, m.minion, m.amount, a.id, p.card, limited && m.stat == Modifier.Stat.BLEED));
        }
        int pool = poolCost(program);
        if (pool > 0) {
            g.burnPool(seat, pool);
        }
    }
}
