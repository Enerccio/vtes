package com.github.enerccio.vtes.engine;

import com.github.enerccio.vtes.dsl.ir.Ir;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Triggers of cards in play ({@code on} as a card member): which ones an event sets off. A trigger whose body the kernel
 * can't run is left out and logged, never half run. The phase timings take a player (default: the card's controller)
 * or {@code any: true}, and bind {@code turn_player}; enters_play and leaves_play take a card (default: this card).
 */
final class Triggers {

    private static final Set<String> PHASES = Set.of("unlock_phase", "master_phase", "minion_phase", "influence_phase",
            "discard_phase", "discard_phase_ends", "minion_phase_ends", "master_phase_ends", "influence_phase_ends", "unlock_phase_ends", "turn_begins", "turn_ends");

    /** The events the kernel raises ({@link Game#raise}). */
    static final Set<String> RAISED = Set.of("card_cancelled", "retainer_burned", "referendum_cancelled", "unlock_phase", "master_phase", "minion_phase", "influence_phase", "discard_phase", "discard_phase_ends",
            "minion_phase_ends", "master_phase_ends", "influence_phase_ends", "enters_play", "leaves_play", "goes_to_torpor", "leaves_torpor", "card_locks", "card_played",
            "replacing", "combat_begins", "burned_in_combat", "card_burned", "card_moved", "card_resolved", "bearer_burned", "unlock_phase_ends", "referendum_resolved",
            "successful_bleed", "blood_reduced_to_zero", "edge_gained", "edge_lost", "pool_gained", "card_drawn", "equipped_from_hand", "edge_burned_for_vote", "card_being_played", "combat_ends", "press_step", "weapon_inflicted", "minion_burned", "minion_removed", "blocked", "bleed_about_to_succeed", "diablerie", "successful_hunt", "action_resolved", "state_check",
            "turn_begins", "awarded", "infernal_unlock_paid", "methuselah_ousted", "titled_to_torpor", "becomes_liaison", "becomes_anarch", "employed_by_effect", "pool_lost", "card_unlocks", "range_determined", "action_taken", "block_failed", "round_ends", "turn_ends", "damage_inflicted", "damage_dealt");

    /** The card has a trigger on that timing (in its current mode). */
    static boolean has(Game g, int card, String timing) {
        Ir.CardProgram program = g.find(card).orElse(null);
        if (program == null || program.modes().isEmpty()) {
            return false;
        }
        Ir.ModeProgram mode = program.modes().get(Math.min(g.card(card).mode, program.modes().size() - 1));
        return mode.triggers().stream().anyMatch(t -> t.on().timing().name().equals(timing));
    }

    private Triggers() {
    }

    static List<Game.Firing> matching(Game g, String timing, int whose, int subject, Map<String, Object> bound) {
        List<Integer> cards = new ArrayList<>(Abilities.inPlay(g));
        // a card leaving play still hears its own leaving ("after this card leaves play")
        // and a minion burned hears its own burning ("if Nakova is burned in combat")
        if (subject >= 0 && !cards.contains(subject)
                && (timing.equals("leaves_play") || timing.equals("burned_in_combat") || timing.equals("minion_burned"))) {
            cards.add(subject);
        }
        // a card in the ash heap hears its own replacement ("you may move this card from your ash heap to your hand
        // instead": Roll, G00089)
        if (subject >= 0 && !cards.contains(subject) && timing.equals("replacing") && g.card(subject).zone == Zone.ASH_HEAP) {
            cards.add(subject);
        }
        List<Game.Firing> out = new ArrayList<>();
        for (int card : cards) {
            Ir.CardProgram program = g.find(card).orElse(null);
            if (program == null || program.modes().isEmpty()) {
                continue;
            }
            Ir.ModeProgram mode = program.modes().get(Math.min(g.card(card).mode, program.modes().size() - 1));
            for (Ir.Trigger t : mode.triggers()) {
                if (!t.on().timing().name().equals(timing)) {
                    continue;
                }
                try {
                    Map<String, Object> env = new HashMap<>(Abilities.env(g, card, -1));
                    env.putAll(bound);
                    if (PHASES.contains(timing) && whose >= 0) {
                        env.put("turn_player", new Eval.Meth(whose));
                    }
                    if (!argsMatch(g, timing, t.on(), env, whose, subject, card)
                            || t.condition() != null && !Eval.bool(g, t.condition(), env)) {
                        continue;
                    }
                    Prims.check(t.body());
                    int seat = g.controller(card);
                    if (timing.equals("enters_play") && g.card(card).entryChooser >= 0) {
                        seat = g.card(card).entryChooser; // Set's Call: the acting vampire's controller chooses
                        env.put("you", new Eval.Meth(seat));
                    }
                    out.add(new Game.Firing(card, t.body(), Map.copyOf(env), seat, timing, -1));
                } catch (Unbound e) {
                    // a condition naming something that doesn't exist does not hold (High Museum marking no Methuselah)
                } catch (Unsupported e) {
                    g.log(g.name(card) + ": its " + timing + " trigger is not run yet (" + e.getMessage() + ")");
                } catch (RuntimeException e) {
                    g.leaveOut(e, card);
                }
            }
        }
        return out;
    }

    private static boolean argsMatch(Game g, String timing, Ir.TimingUse on, Map<String, Object> env, int whose, int subject,
                                     int card) {
        List<Ir.Expr> args = on.args();
        Ir.Expr first = args.isEmpty() ? null : args.getFirst();
        if (PHASES.contains(timing) || timing.equals("replacing")) {
            if (args.size() > 1 && args.get(1) != null && Eval.bool(g, args.get(1), env)) {
                return true; // any: every Methuselah's
            }
            int seat = first == null ? g.controller(card) : Prims.seatArg(g, first, env);
            return seat == whose;
        }
        if (timing.equals("bearer_burned") || timing.equals("awarded")) {
            return card == subject; // the card on the burned minion, nothing else
        }
        if (timing.equals("enters_play") || timing.equals("leaves_play")) {
            if (args.size() > 1 && args.get(1) != null && Eval.bool(g, args.get(1), env)) {
                return true; // any card's
            }
            int c = first == null ? card : Prims.cardArg(g, first, env);
            return c == subject;
        }
        return true;
    }
}
