package com.github.enerccio.vtes.bots;

import com.github.enerccio.vtes.dsl.ir.Ir;

import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;

/**
 * What a bot reads from a card's script rather than its name: the primitives its effects call. A card whose effects
 * lock, burn, damage, abstain or forbid ("cannot block") hurts what it targets, so its target is an opponent's
 * (Pentex(TM) Subversion, Scalpel Tongue, Rötschreck); one that adds blood, unlocks or equips helps it. Cached per card.
 */
final class CardSense {

    /** Primitives and modifiers that hurt the card or minion they act on. */
    static final Set<String> HURTS = Set.of("lock", "burn", "burn_blood", "burn_pool", "abstain", "send_to_torpor",
            "damage", "steal_blood", "remove_from_game", "burn_random", "burn_controlled_blood", "cannot_block",
            "cannot_act", "does_not_unlock", "cannot_be_blocked_by", "cannot_hunt", "must_hunt", "cancel",
            "end_action", "take_control", "move_to_library", "move_to_ash_heap", "cannot_repeat_action");
    /** Primitives that help what they act on. */
    static final Set<String> HELPS = Set.of("unlock", "gain_blood", "add_blood", "gain_pool", "move_to_ready", "equip",
            "wake", "prevent", "stealth", "bleed", "strength", "intercept", "votes", "move_blood", "distribute_blood",
            "add_counters", "draw", "draw_crypt", "become_vampire", "capacity", "title");

    private static final Map<Integer, Set<String>> CALLS = new ConcurrentHashMap<>();

    private CardSense() {
    }

    /** Every primitive the card's effects, costs, statics, triggers, abilities and strikes call. */
    static Set<String> calls(Ir.CardProgram p) {
        return CALLS.computeIfAbsent(p.id(), id -> {
            Set<String> out = new HashSet<>();
            for (Ir.ModeProgram m : p.modes()) {
                play(m.play(), out);
                m.statics().forEach(s -> effect(s.body(), out));
                // a trigger that burns the card itself ("burn this card if ...": Maleficia, Secure Haven, Repulsion,
                // Rötschreck) is the card's own upkeep, not aimed at a target
                m.triggers().forEach(t -> effect(t.body(), out, true));
                for (Ir.Ability a : m.abilities()) {
                    play(a.play(), out);
                    a.statics().forEach(s -> effect(s.body(), out));
                }
                m.strikes().forEach(s -> play(s.play(), out));
            }
            return Set.copyOf(out);
        });
    }

    /** The primitives one ability calls ({@code use:card:index:minion}): the first mode with that many abilities. */
    static Set<String> abilityCalls(Ir.CardProgram p, int index) {
        Set<String> out = new HashSet<>();
        for (Ir.ModeProgram m : p.modes()) {
            if (index < m.abilities().size()) {
                play(m.abilities().get(index).play(), out);
                break;
            }
        }
        return out;
    }

    /**
     * Whether the card hurts its target: more hurting calls than helping ones in its effects, the cost left out (a
     * "lock this vampire" cost is the player's own).
     */
    static boolean hostile(Ir.CardProgram p) {
        Set<String> c = calls(p);
        long hurts = c.stream().filter(HURTS::contains).count();
        long helps = c.stream().filter(HELPS::contains).count();
        return hurts > helps;
    }

    /**
     * Every primitive the card may call, with its arguments, granted abilities included: what it does, not its costs nor what an
     * act block gives its own action.
     */
    static void invokes(Ir.CardProgram p, Consumer<Ir.Invoke> out) {
        for (Ir.ModeProgram m : p.modes()) {
            invokes(m.play(), out);
            m.statics().forEach(s -> invokes(s.body(), out));
            m.triggers().forEach(t -> invokes(t.body(), out));
            m.abilities().forEach(a -> invokes(a, out));
            m.strikes().forEach(s -> {
                invokes(s.play(), out);
                s.abilities().forEach(a -> invokes(a, out));
            });
        }
    }

    private static void invokes(Ir.Ability a, Consumer<Ir.Invoke> out) {
        invokes(a.play(), out);
        a.statics().forEach(s -> invokes(s.body(), out));
    }

    private static void invokes(Ir.Play p, Consumer<Ir.Invoke> out) {
        if (p != null) {
            invokes(p.effect(), out);
            invokes(p.terms(), out);
            invokes(p.passes(), out);
        }
    }

    private static void invokes(Ir.Effect e, Consumer<Ir.Invoke> out) {
        switch (e) {
            case Ir.Seq s -> s.steps().forEach(x -> invokes(x, out));
            case Ir.Together t -> t.parts().forEach(x -> invokes(x, out));
            case Ir.If i -> {
                invokes(i.then(), out);
                invokes(i.otherwise(), out);
            }
            case Ir.Either x -> x.options().forEach(o -> invokes(o, out));
            case Ir.May m -> invokes(m.body(), out);
            case Ir.Choose c -> invokes(c.body(), out);
            case Ir.ForEach f -> invokes(f.body(), out);
            case Ir.Lasting l -> invokes(l.body(), out);
            case Ir.On o -> invokes(o.body(), out);
            case Ir.Grant g -> invokes(g.ability(), out);
            case Ir.Invoke i -> out.accept(i);
            case Ir.Let l -> {
            }
            case null -> {
            }
        }
    }

    private static void play(Ir.Play p, Set<String> out) {
        if (p == null) {
            return;
        }
        effect(p.effect(), out);
        effect(p.terms(), out);
        effect(p.passes(), out);
    }

    private static void effect(Ir.Effect e, Set<String> out) {
        effect(e, out, false);
    }

    private static void effect(Ir.Effect e, Set<String> out, boolean skipSelf) {
        switch (e) {
            case null -> {
            }
            case Ir.Seq s -> s.steps().forEach(x -> effect(x, out, skipSelf));
            case Ir.Together t -> t.parts().forEach(x -> effect(x, out, skipSelf));
            case Ir.If i -> {
                effect(i.then(), out, skipSelf);
                effect(i.otherwise(), out, skipSelf);
            }
            case Ir.Either x -> x.options().forEach(o -> effect(o, out, skipSelf));
            case Ir.May m -> effect(m.body(), out, skipSelf);
            case Ir.Choose c -> effect(c.body(), out, skipSelf);
            case Ir.ForEach f -> effect(f.body(), out, skipSelf);
            case Ir.Lasting l -> effect(l.body(), out, skipSelf);
            case Ir.On o -> effect(o.body(), out, skipSelf);
            case Ir.Invoke inv -> {
                boolean self = !inv.args().isEmpty() && inv.args().getFirst() instanceof Ir.Var v && v.name().equals("self");
                if (!(skipSelf && self && inv.primitive().name().equals("burn"))) {
                    out.add(inv.primitive().name());
                }
            }
            default -> {
            }
        }
    }
}
