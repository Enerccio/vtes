package com.github.enerccio.vtes.engine;

import com.github.enerccio.vtes.cards.CardType;
import com.github.enerccio.vtes.dsl.catalog.Type;
import com.github.enerccio.vtes.cards.DisciplineLevel;
import com.github.enerccio.vtes.dsl.ir.Ir;

import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The catalog primitives the kernel runs, and the check that a card's program uses only those (so a card the kernel
 * can't run is never offered: docs/design.md, Engine kernel).
 */
final class Prims {

    static final Set<String> EFFECTS = Set.of("replace_gain", "cancel_tagged_effects", "remove_random_from_game", "win_contest", "use_shared_this_turn", "call_blood_hunt", "strike_at_retainer", "reduce_capacity", "burn_conviction", "gain_conviction", "recover", "incapacitate", "next_action_stealth", "swap_combatant", "igoli", "repeat_action", "next_actions_stealth", "gain_discipline_of_victim", "coalition_votes", "redistribute_circle", "lock_named_on", "lock", "unlock", "burn_blood", "burn_pool", "gain_blood", "slake", "add_blood",
            "gain_pool", "move_pool", "blood_to_pool", "pool_to_blood", "burn", "put_on", "put_in_play", "remove_from_game",
            "move_to_ready", "send_to_torpor", "draw_crypt", "shuffle", "shuffle_top", "not_burned", "lift_blood_curse", "swap_blocker", "return_action_card", "equip", "change_target", "move_blood_to_card",
            "move_counters", "spend_transfers", "abstain", "coerce_votes", "damage", "damage_retainer", "borrow_strike", "use_borrowed_strike", "steal_blood", "end_combat", "dodge", "hand_strike",
            "maneuver", "press", "grant_optional_press", "prevent", "end_action", "grant_optional_maneuver",
            "close_range_next_round", "weapon_strike", "spend_master_phase_action", "spend_discard_phase_action", "store",
            "become_ally", "treated_as_ally",
            "wake", "attempt_block", "arrange_top", "cut_library", "gain_superior_discipline_of", "free_slave",
            "draw", "draw_up", "discard_down", "discard", "burn_random", "move_to_hand", "move_to_library", "move_to_ash_heap",
            "reveal", "add_counters", "remove_counters", "move_blood", "distribute_blood", "burn_controlled_blood", "burn_edge",
            "set_sect", "exempt", "take_control", "instead", "block_fails", "choose_circle", "set_city", "gain_master_phase_action", "reverse_turn_order", "no_effect_on", "set_oust_reward", "pass_next_referendum", "pass_control_counterclockwise",
            "put_ally_in_play", "copy_disciplines", "remove_named_everywhere", "remove_named", "cancel_referendum", "fail_referendum", "reduce_cost", "cancel", "additional_strike", "take_action",
            "become_vampire", "conditional_bleed", "transfers", "forced_press", "enter_combat", "move_to_uncontrolled",
            "link", "raise_inferior_discipline", "gain_discipline_level", "rearrange", "continue_as_unblocked", "gain_discard_phase_action", "bleed_fails", "bleed_cap", "bleed_reduce_cost", "next_influence_transfers", "torpor_block", "block_without_combat",
            "lock_failed_blockers", "diablerize", "mark", "imprint", "imprint_sect", "replace_after_combat", "choose_clan", "cancel_blood_hunt", "look_at_hand", "gain_edge", "discard_random", "treat_as_normal", "aim", "new_round", "queue_combat", "about_to_end", "set_range", "set_next_range", "prevent_only_by_equipment",
            "persist_until_combat_ends", "prevent_torpor", "torpor_at_mend", "round_press", "lock_voters", "gain_votes", "set_counters", "mandatory_press", "auction", "trade", "pass_next_referendum_any", "pool_for_votes", "bleed_payer", "take_over_action", "mark_player", "mark_targets", "numbers_game", "guess_numbers", "rock_paper_scissors", "seize", "torpor_instead_of_burn", "swap_strike_order", "rechoose_strike", "no_fortitude_prevention", "choose_discipline",
            "skip_turn", "move_blood_from_card", "mirror", "swap_seats", "set_seating", "yield_contests", "look_at", "move_to_crypt", "lose_title", "mend_for",
            "change_votes", "lose_victory_point", "merge_from_crypt", "crypt_showdown",
            "release_replacement", "decline_block", "return_from_storage", "rearrange_equipment", "make_liaison", "loyal_votes");
    /** Modifiers a {@code lasting} block may hold (read like statics while it lasts). */
    static final Set<String> LASTING_MODIFIERS = Set.of("retainer_damage_reduction", "must_strike_with", "ballots", "damage_taken_bonus", "edge_votes", "card_votes", "reactions_not_replaced", "gains_black_hand", "retainers_lose_abilities", "bleed_burn_cap", "block_any_seat", "no_equipment_intercept", "no_votes_for_blood_hunt", "acting_reaction_cost", "play_as_vampire", "strike_tax", "expiate", "cannot_gain_blood", "cannot_use_weapons", "cannot_be_blocked_by_capacity", "press_step_burn", "double_votes", "ignore_votes_for_title", "extra_striker", "discards_to_library", "sterile", "cannot_take_directed_actions", "burn_instead_of_torpor", "gun_additional_strike", "must_bleed", "weapon_damage_by_range", "untargetable_without", "title", "torpor_over_combat_damage", "bleed", "no_action_modifiers", "cannot_repeat_action", "cannot_play_reactions", "cannot_react_to", "not_infernal", "does_not_unlock", "hand_size", "cannot_block",
            "player_cannot_repeat_action", "immune_to_normal_damage", "immune_to_aggravated_damage", "cannot_play_tagged", "steals_burning_allies", "cannot_use_combat_ends", "no_blood_hunt", "cannot_dodge", "drain_at_strike_resolution", "votes_for_blood", "cannot_bleed", "gains_infernal", "becomes_red_list", "not_red_list", "cannot_take_political_actions", "must_hunt", "cannot_be_blocked", "weapon_strikes_no_damage", "aggravated_hand_strikes", "aggravated_melee_strikes", "cannot_use_melee_weapons", "cannot_use_ranged_strikes",
            "cannot_use_equipment", "no_more_named", "cannot_vote", "clan_intercept", "cannot_be_blocked_by_counters", "discipline_cards_no_capacity", "immune_to_named", "unlock_cost_off_turn", "player_bleed", "clan_discipline", "cannot_block_player", "cannot_play_named", "cannot_cancel_frenzy", "spent_blood_to_card", "blood_hunt_votes_against", "cannot_play_cards", "maneuvers_presses_only", "no_equipment_bleed", "immune_to_retainers", "double_blood_costs", "immune_to_tag", "every_methuselah_votes", "coin_dodge", "last_stand", "immune_to_reactions", "reflect_hand_damage", "torpor_on_hand_damage", "optional_press_each_round", "random_discard_each_round", "sets_range", "unusable_equipment", "face_down", "damage_on_strike", "cancel_maneuvers", "may_decline_strike",  "only_hand_strikes", "strike_cost", "strength", "cannot_strike", "no_additional_strikes", "undodgeable_strikes", "damage_reduction", "immune_to_damage_from_kind", "torpor_instead_of_blood_hunt", "no_block_lock",
            "damage_at_strike_resolution", "retainer_damage", "cannot_play_strike_cards", "discipline", "discipline_level", "bleed_bonus_vs", "master_discipline", "cannot_gain_edge", "block_cost", "blocker_cost",
            "long_range_each_round", "cannot_be_blocked_by_younger", "weapon_damage", "open_hand", "sees_hands", "cannot_act", "cannot_enter_combat", "set_strength",
            "no_hunt_blood", "cannot_end_by_press", "cannot_maneuver_to_long", "cannot_maneuver_to_close", "cannot_press_to_continue", "cannot_press", "cannot_unlock", "cannot_play_discipline_cards", "damage_before_range", "press_step_damage", "aggravated_combat_damage",
            "actions_stealth", "close_range_each_round", "aggravated_as_normal", "burn_after_strike", "damage_once_each_round", "draw_extra_on_replace", "transfers", "stealth", "cannot_block_clan",
            "cannot_be_blocked_by_clan", "optional_additional_strike", "additional_strike_each_round", "strikes_from", "first_strike", "hunt_bonus", "strike_damage",
            "capacity", "standing_votes", "intercept", "disciplines_of", "blood_cost_change", "counter_sect", "merged_sect", "first_round_strikes", "reflect_damage", "no_target_change", "hunt_stealth");

    /** A modifier written in an effect, outside a lasting block, that lasts the current action (Seduction, Daring the Dawn). */
    static boolean impliedLasting(Ir.Invoke inv) {
        return inv.primitive().kind() == com.github.enerccio.vtes.dsl.catalog.Primitive.Kind.MODIFIER
                && !ACTION_MODIFIERS.contains(inv.primitive().name()) && LASTING_MODIFIERS.contains(inv.primitive().name());
    }
    /** Delayed trigger timings the kernel fires ({@code on} inside an effect). */
    static final Set<String> TRIGGERS = Set.of("turn_begins", "blocked", "blocked_before_resolution", "action_resolving", "action_resolved", "state_check", "combat_ends",
            "successful_bleed", "referendum_resolved", "discard_phase", "turn_ends", "minion_phase_ends", "pool_lost", "press_step",
            "round_ends", "damage_inflicted", "block_failed");
    /** Lasting scopes the kernel runs, besides "referendum" (catalog: LASTING_SCOPES). */
    static final Set<String> LASTING = Set.of("turn", "action", "combat", "first_round", "next_unlock", "round", "game", "torpor");
    static final Set<String> ACTION_MODIFIERS = Set.of("bleed", "stealth", "intercept", "votes");
    static final Set<Type> CHOOSABLE = Set.of(Type.METHUSELAH, Type.CLAN, Type.INT, Type.CARD, Type.MINION, Type.VAMPIRE);

    /** Queries {@link Eval} evaluates (allocate and limit_allocation are run as terms). */
    static final Set<String> QUERIES = Set.of("tagged_in_play", "referendum_under_way", "oldest_untitled_capacity", "uncontrolled", "library", "crypt", "torpor", "ready_region", "in_combat", "allocate", "limit_allocation",
            "hand", "ash_heap", "ash_heaps", "ready_regions", "top", "bottom", "first_of_type", "random_card", "random_monster", "named_in_play", "ready_named", "diablerist", "vampire", "coin_flip", "die_roll", "top_cards", "select", "count", "count_name", "count_vampires", "gehenna_events", "oldest_ready_capacity", "methuselah_count", "edge_holder", "in_phase", "minion",
            "pick_methuselahs", "in_action", "in_directed_action", "equip_action_with", "events", "stored", "edge_uncontrolled",
            "contested", "pick_seating", "pick_yields", "empty_crypts", "whose_turn", "acting_minion",
            "anyone", "actions_this_turn", "gehenna_cards", "count_with_counters", "count_named", "red_list_count", "others_tagged");
    /** Properties {@link Eval} evaluates, of any owner type. */
    static final Set<String> PROPERTIES = Set.of("goes_by", "fizzled", "may_steal_tagged", "blood_lost_by", "combat_ended_by", "reactions_unplayable", "cost_reduced", "targets_clan", "enslaved_to", "chose", "recruited", "recruited_by", "contests_with", "played_named", "used_shared_this_turn", "attached", "ready_unlocked_minions", "made_anarch", "follows", "path", "has_card_requiring_discipline", "printed_level", "targets_marked", "targets_tagged_of", "hunted_successfully_this_turn", "gained_blood_in_combat", "gained_blood_in_action", "title_contested", "stole_from", "requires_imbued", "targets_imbued", "brings_vampire", "first_of_name_in_play", "takes_control", "is_imbued", "monster", "conviction", "incapacitated", "count_named_on", "first_named_on_bearer", "scarce_paid", "bled_this_turn", "printed_life", "played_by_player", "redirects", "targets_card_on", "targets_card_of", "targets_non_mortal", "action_modifiers_in_hand", "played_named_last_turn", "being_diablerized", "chose_minion_of", "damage_taken_by", "inflicted_in_combat_by",
            "ready_minions", "locked_minions", "ready_imbued", "imbued_in_play", "ready_clans", "hunted_since_turn_of", "vampires_with_counters", "has_named", "has_tagged",
            "succeeded_this_turn", "actions_this_turn", "combat_opponent", "previous_range", "minion_of", "declares_title", "requires_any_discipline", "puts_itself_in_play",
            "pool", "prey", "predator", "vampire_count", "torpor_vampires", "bleeds", "chosen_discipline", "chosen_clan", "modifier_requiring", "requires_title", "others_control_kind", "damage_dealt_by", "aggravated_dealt_by", "used_discipline", "remove_named_everywhere", "red_list_count", "count_named", "remove_named", "first_round_strikes", "lacks_discipline_for",
            "name", "controller", "owner", "locked", "blood", "ready", "in_torpor", "in_combat", "is_vampire", "is_ally",
            "capacity", "clan", "sect", "votes", "has", "younger_than", "card_type", "has_tag", "had_tagged", "contract_for", "targets", "titled", "title",
            "passed", "political", "margin", "has_cast", "auto_pass",
            "hunt_gain", "burned_minion_of", "copies_in_play", "kind", "acting", "target", "directed", "undirected", "blocked", "attempting", "block_combat_cancelled", "bleed_successful", "hunt_successful", "directed_at", "block_decided", "directed_at_without", "targets_minion_of", "targets_minion", "directed_at_marked", "became_vampire", "costs_blood", "requires_vampire", "pending_combat", "attempted_block_by", "blocked_by", "block_count", "hunt_would_gain", "targets_card", "starting_life",
            "amount", "from_strike", "initial", "weapon_has", "of", "aggravated", "basic", "may_hold", "unlocked_at_turn_start", "held_locked",
            "has_edge", "used_discard_action", "hand_size", "ready_vampires", "copies_controlled", "vp_since_turn_of", "exempt_from",
            "counters", "counters_of", "mummy", "in_play", "in_ash_heap", "unique", "library_card", "minion_card", "master_discipline", "pool_cost",
            "mortal", "of_kind", "requires_clan", "requires_sect", "must_hunt", "hunted_this_phase", "diablerist_since_gehenna",
            "diablerized_since_turn_of", "bled_since_turn_of", "burned_since_turn_of", "successful", "ended", "bleed_amount", "stealth", "intercept", "bleed_payer", "can_take", "controls_named", "controls_prince_of", "oldest_capacity", "blood_cost", "paid_blood_cost", "blood_hunt_on", "card_requires", "first_in_phase", "called_by_card", "card",
            "sterile", "same_circle", "meets_requirements", "strike_card", "played_requiring", "reactions_played", "infernal_vampires", "involves", "opponent_of", "strike_damage", "strike_aggravated", "combat_uses", "combat_damage", "queued", "from_block_by", "from_bleed_against", "from_action", "from_directed_action", "inflicting", "aim_of", "melee", "blocker_had", "played_by", "played_in_action_by", "played_as_combat_in_action_by",
            "minion_count", "allies_and_retainers", "vampires_with", "cast_against", "cast_for", "voted_for", "voted_against", "caller", "strength", "bleed", "marked_card", "bearer", "capacity_or_cost", "pool_lost",
            "first_copy", "entered_ready_last_influence", "enters_combat", "puts_vampire_in_play", "recruits_ally", "equips_from_hand", "put_in_play_since_turn_of", "was_contested", "freed", "as_any_clan", "gehenna_immune", "any_circle", "recruited_this_turn", "successful_recruits_this_turn", "advanced", "votes_cast_since_turn_of", "discarded_this_phase", "city", "additional", "linked", "blocker", "diablerie", "range",
            "damage_inflicted_by", "damage_last_round", "damage_this_round", "mend_blood_of", "blood_lost_to_damage", "burned", "going_to_torpor", "being_burned", "equipped", "requires_discipline",
            "controls_tagged", "controls_type", "diablerized_clan_since_turn_of", "bleeds_blocked", "became_ally", "ousted", "can_diablerise", "infernal", "red_list", "black_hand", "seraph", "marked_by_named", "played_master_from_hand", "has_retainer", "disciplines_used_by", "round",
            "strike_of", "declared_aggravated", "ranged", "dodge", "ends_combat", "effective_at_range", "weapon", "marked", "marked_player", "copies_on", "victory_points",
            "range_set", "hand", "failed_bleed_since_turn_of",
            "merged", "vp_gained_by", "pool_burned_by", "burned_vampire_of_since", "targets_location_or_equipment", "blocks_declined", "corruption_burned_by", "has_superior_discipline", "targets_location_of", "holds_copy_of", "last_bearer", "has_equipment_tagged", "borrowable_strike", "can_borrow_strike", "woken", "in_uncontrolled", "burned_from_play", "was_placeholder", "face_down", "crypt_capacity", "targetable",
            "ready_at_end", "from_uncontrolled", "of_card");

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
                checkExpr(m.by());
                check(m.body());
            }
            case Ir.Either x -> {
                checkExpr(x.by());
                x.options().forEach(Prims::check);
            }
            case Ir.Let l -> checkExpr(l.value());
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
                if (!EFFECTS.contains(n) && !ACTION_MODIFIERS.contains(n) && !impliedLasting(inv)) {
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
            // "for each titled vampire": the matches read live, as a static's (Propaganda, Speed of Thought)
            case Ir.ForEach f -> {
                checkExpr(f.zone());
                checkExpr(f.where());
                checkLasting(f.body());
            }
            // a condition read live, as a static's (Blood Agony [qui]: only the round's initial strike)
            case Ir.If i -> {
                checkExpr(i.condition());
                checkLasting(i.then());
                checkLasting(i.otherwise());
            }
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
            case Ir.Seq s -> {
                // a let binds for the steps after it ("let x = ...; lasting turn { stealth(m, x) }": Forest of Shadows)
                Map<String, Object> bound = env;
                Shape out = NOTHING;
                for (Ir.Effect x : s.steps()) {
                    if (x instanceof Ir.Let l) {
                        try {
                            Object v = Eval.expr(g, l.value(), bound);
                            bound = new java.util.HashMap<>(bound);
                            bound.put(l.name(), v);
                        } catch (RuntimeException ex) {
                            // a value only known as it resolves (a choice): the steps after it read what they can
                        }
                        continue;
                    }
                    out = out.plus(shape(g, x, bound));
                }
                yield out;
            }
            case Ir.Together t -> t.parts().stream().map(x -> shape(g, x, env)).reduce(NOTHING, Shape::plus);
            case Ir.If i -> {
                boolean holds;
                try {
                    holds = Eval.bool(g, i.condition(), env);
                } catch (Unbound ex) {
                    holds = false; // a condition naming something that doesn't exist does not hold (a basic action's card)
                }
                yield shape(g, holds ? i.then() : i.otherwise(), env);
            }
            // "Edith may burn a blood to give Enid +1 stealth" (Enid Blount): the stealth inside a choice still counts
            case Ir.Choose c -> {
                try {
                    Shape b = shape(g, c.body(), env);
                    yield b.stealth() > 0 || b.intercept() > 0 ? b : new Shape(0, 0, false, true, false);
                } catch (RuntimeException ex) {
                    yield new Shape(0, 0, false, true, false);
                }
            }
            case Ir.Invoke inv -> switch (inv.primitive().name()) {
                case "stealth", "intercept" -> {
                    int amount = Eval.integer(g, inv.args().get(1), env);
                    boolean always = inv.args().size() > 2 && inv.args().get(2) != null && Eval.bool(g, inv.args().get(2), env);
                    boolean s = inv.primitive().name().equals("stealth");
                    if (amount < 0) {
                        // lowering the other side's stealth or intercept adds none: usable at any time before
                        // resolution (Perfect Paragon, LSJ 20020612; Aranthebes, G00104), and when the other side needs
                        // it, as the matching gain would be
                        yield new Shape(s ? 0 : -amount, s ? -amount : 0, false, true, true);
                    }
                    yield new Shape(s ? amount : 0, s ? 0 : amount, false, false, always);
                }
                case "bleed" -> new Shape(0, 0, true, false, false);
                // a bonus that doesn't apply now increases nothing, so the limit doesn't stop it (PIB 20110817)
                case "conditional_bleed" -> g.action != null && g.action.target >= 0
                        && g.player(g.action.target).pool <= Eval.integer(g, inv.args().get(1), env)
                        ? new Shape(0, 0, true, false, false) : new Shape(0, 0, false, true, false);
                default -> new Shape(0, 0, false, true, false);
            };
            // a trigger or lasting effect rides with the rest of the card ("as above, and if blocked ..."): it doesn't
            // make stealth or intercept needed, but it does something, so a card that is only that is playable when
            // nothing is needed (Closed Session's "during this referendum")
            case Ir.On o -> new Shape(0, 0, false, true, false);
            // "discard X master cards to get +X intercept" (Angelica, The Canonicus, an either over X): stealth or
            // intercept in any option counts, the most any gives; an option usable at any time makes the card usable at
            // any time ("+1 bleed, or +1 stealth and +1 bleed": Revelation of the Serpent)
            case Ir.Either ei -> {
                Shape out = NOTHING;
                boolean anyTime = false;
                for (Ir.Effect x : ei.options()) {
                    Shape b;
                    try {
                        b = shape(g, x, env);
                    } catch (RuntimeException ex) {
                        b = new Shape(0, 0, false, true, false);
                    }
                    anyTime |= b.anyTime();
                    out = new Shape(Math.max(out.stealth(), b.stealth()), Math.max(out.intercept(), b.intercept()),
                            out.bleed() || b.bleed(), out.other() || b.other(), out.evenIfNotNeeded() || b.evenIfNotNeeded());
                }
                if (out.stealth() <= 0 && out.intercept() <= 0) {
                    yield out;
                }
                yield new Shape(out.stealth(), out.intercept(), out.bleed(), false, out.evenIfNotNeeded() || anyTime);
            }
            // stealth or intercept "until the end of the turn" adds it now too (Forest of Shadows): it counts as such
            case Ir.Lasting l -> {
                try {
                    Shape b = shape(g, l.body(), env);
                    yield b.stealth() > 0 || b.intercept() > 0 ? b : new Shape(0, 0, false, true, false);
                } catch (RuntimeException ex) {
                    yield new Shape(0, 0, false, true, false);
                }
            }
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

    /** The calls of the primitive, its delayed triggers' included. */
    static List<Ir.Invoke> invokesDeep(Ir.Effect e, String name) {
        List<Ir.Invoke> out = new java.util.ArrayList<>();
        collect(e, name, out, true);
        return out;
    }

    /** Whether the effect calls the primitive, its delayed triggers ({@code on ...}) included. */
    static boolean containsDeep(Ir.Effect e, String name) {
        List<Ir.Invoke> out = new java.util.ArrayList<>();
        collect(e, name, out, true);
        return !out.isEmpty();
    }

    private static void collect(Ir.Effect e, String name, List<Ir.Invoke> out) {
        collect(e, name, out, false);
    }

    private static void collect(Ir.Effect e, String name, List<Ir.Invoke> out, boolean deep) {
        if (deep && e instanceof Ir.On on) {
            collect(on.body(), name, out, true);
            return;
        }
        switch (e) {
            case null -> {
            }
            case Ir.Seq s -> s.steps().forEach(x -> collect(x, name, out, deep));
            case Ir.Together t -> t.parts().forEach(x -> collect(x, name, out, deep));
            case Ir.If i -> {
                collect(i.then(), name, out, deep);
                collect(i.otherwise(), name, out, deep);
            }
            case Ir.Either x -> x.options().forEach(o -> collect(o, name, out, deep));
            case Ir.May m -> collect(m.body(), name, out, deep);
            case Ir.Choose c -> collect(c.body(), name, out, deep);
            case Ir.ForEach f -> collect(f.body(), name, out, deep);
            case Ir.Lasting l -> collect(l.body(), name, out, deep);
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
            // close_only: only usable to get to close range, so only at long range (Dance with the Devil)
            case "maneuver" -> c != null && c.step.equals("maneuver") && c.side(thisMinion(env)) >= 0 && c.lastManeuver != c.side(thisMinion(env))
                    && maneuverAllowed(g, c.side(thisMinion(env))) && restrictedSourceOk(g, thisMinion(env), env)
                    && !(inv.args().size() > 0 && inv.args().get(0) != null && Eval.bool(g, inv.args().get(0), env) && !c.longRange)
                    // long_only: only usable to get to long range, so only at close range (Amria [chi])
                    && !(inv.args().size() > 1 && inv.args().get(1) != null && Eval.bool(g, inv.args().get(1), env) && c.longRange);
            case "weapon_strike" -> c != null && (rangedArg(g, inv.args(), env) ? rangedWeaponOf(g, thisMinion(env)) : meleeWeapon(g, thisMinion(env))) >= 0;
            // end_only: only against a pending press to continue, which it cancels (Open Grate)
            case "press" -> c != null && restrictedSourceOk(g, pressMinion(g, inv, env), env) && pressUsable(g, c.side(pressMinion(g, inv, env)),
                    inv.args().size() > 0 && inv.args().get(0) != null && Eval.bool(g, inv.args().get(0), env))
                    && (inv.args().size() < 2 || inv.args().get(1) == null || !Eval.bool(g, inv.args().get(1), env)
                    || c.pressContinue);
            default -> true;
        };
    }

    /**
     * Whether a card played during a block attempt gives the blocker intercept: the blocker playing it for itself, or a card that
     * gives it to a minion it targets or chooses, which may be the blocker.
     */
    static boolean interceptFor(Game g, Ir.Play play, int blocker, int minion, Map<String, Object> env) {
        List<Ir.Choose> chosen = new java.util.ArrayList<>();
        for (Ir.Target t : play.targets()) {
            chosen.add(new Ir.Choose(t.name(), t.type(), t.zone(), t.where(), null, play.effect()));
        }
        chooses(play.effect(), chosen);
        chosen.removeIf(c -> !givesIntercept(c.body(), c.name()));
        List<String> names = chosen.stream().map(Ir.Choose::name).toList();
        if (minion == blocker && invokes(play.effect(), "intercept").stream()
                .anyMatch(inv -> !(inv.args().get(0) instanceof Ir.Var v && names.contains(v.name())))) {
            return true;
        }
        return chosen.stream().anyMatch(c -> Choices.candidates(g, c.name(), c.type(), c.zone(), c.where(), env)
                .contains(new Eval.CardRef(blocker)));
    }

    /** Whether the effect gives intercept to the minion bound to the name, outside a block attempt of its own. */
    static boolean givesIntercept(Ir.Effect e, String name) {
        return !contains(e, "attempt_block") && invokes(e, "intercept").stream()
                .anyMatch(inv -> inv.args().get(0) instanceof Ir.Var v && v.name().equals(name));
    }

    /**
     * During a block attempt intercept is given only to the blocker (only when needed, p. 26): the other candidates of a reaction card
     * go. A card in play may still name another minion (WMRH Talk Radio, which costs pool if the minion doesn't block).
     */
    static void onlyBlocker(Game g, int card, Ir.Effect body, String name, List<Object> candidates) {
        ActionState a = g.action;
        if (a == null || a.blocker < 0 || a.blocked || a.resolved || card < 0
                || !CardRegistry.is(g.program(card), CardType.REACTION) || !givesIntercept(body, name)) {
            return;
        }
        Object blocker = new Eval.CardRef(a.blocker);
        if (candidates.contains(blocker) && g.intercept(a.blocker) < g.stealth(a.acting)) {
            candidates.removeIf(o -> !o.equals(blocker));
        }
    }

    /** Whether one of the effect's alternatives gives intercept without attempting to block (Organized Resistance). */
    static boolean interceptWithoutBlock(Ir.Effect e) {
        return switch (e) {
            case Ir.Either x -> x.options().stream().anyMatch(o -> contains(o, "intercept") && !contains(o, "attempt_block"));
            case Ir.Seq s -> s.steps().size() == 1 && interceptWithoutBlock(s.steps().getFirst());
            case null, default -> false;
        };
    }

    private static void chooses(Ir.Effect e, List<Ir.Choose> out) {
        switch (e) {
            case Ir.Choose c -> {
                out.add(c);
                chooses(c.body(), out);
            }
            case Ir.Either x -> x.options().forEach(o -> chooses(o, out));
            case Ir.Seq s -> s.steps().forEach(o -> chooses(o, out));
            case Ir.Together t -> t.parts().forEach(o -> chooses(o, out));
            case Ir.May m -> chooses(m.body(), out);
            case null, default -> {
            }
        }
    }

    /** Whether every maneuver and press in an {@code either} option is usable now, and it declares no second block. */
    static boolean optionUsable(Game g, Ir.Effect option, Map<String, Object> env) {
        return !(g.action != null && g.action.blocker >= 0 && contains(option, "attempt_block")) && invokes(option, "maneuver").stream().allMatch(inv -> usable(g, inv, env))
                && invokes(option, "press").stream().allMatch(inv -> usable(g, inv, env))
                && invokes(option, "weapon_strike").stream().allMatch(inv -> usable(g, inv, env));
    }

    /** The minion's first weapon with a strike that isn't ranged (a melee weapon: not a gun), or -1. */
    /** PlayerState.autoPassTurn for "the next referendum", whatever the turn (Malkavian Rider Clause). */
    static final int ANY_TURN = -2;

    static int meleeWeapon(Game g, int m) {
        for (int w : g.card(m).attached) {
            if (g.program(w).tags().contains("weapon") && meleeStrike(g, w) != null && !Statics.has(g, "cannot_use_equipment", m)) {
                return w;
            }
        }
        return -1;
    }

    private static boolean rangedArg(Game g, List<Ir.Expr> a, Map<String, Object> env) {
        return a.size() > 2 && a.get(2) != null && Eval.bool(g, a.get(2), env);
    }

    /** The minion's ranged weapon to strike with (a weapon whose strike is ranged, LSJ 20050224-3), or -1. */
    static int rangedWeaponOf(Game g, int m) {
        if (Statics.has(g, "cannot_use_equipment", m)) {
            return -1;
        }
        if (g.combat != null && g.combat.committed[g.combat.side(m)] instanceof String d && d.startsWith("on:")) {
            int w = Integer.parseInt(d.split(":")[1]);
            if (g.card(m).attached.contains(w) && rangedStrike(g, w) != null) {
                return w; // the gun it maneuvered with (LSJ 20050304)
            }
        }
        for (int w : g.card(m).attached) {
            if (g.program(w).tags().contains("weapon") && rangedStrike(g, w) != null) {
                return w;
            }
        }
        return -1;
    }

    static Ir.Strike rangedStrike(Game g, int w) {
        Ir.CardProgram p = g.program(w);
        if (p.modes().isEmpty()) {
            return null;
        }
        for (Ir.Strike s : p.modes().get(Math.min(g.card(w).mode, p.modes().size() - 1)).strikes()) {
            if (CombatTask.ranged(s.range())) {
                return s;
            }
        }
        return null;
    }

    /** A weapon with a ranged strike, in any of its modes: a "ranged weapon" (LSJ 20060825). */
    static boolean rangedWeapon(Game g, int w) {
        Ir.CardProgram p = g.program(w);
        if (!p.tags().contains("weapon")) {
            return false;
        }
        for (Ir.ModeProgram m : p.modes()) {
            for (Ir.Strike s : m.strikes()) {
                if (CombatTask.ranged(s.range())) {
                    return true;
                }
            }
        }
        return false;
    }

    static Ir.Strike meleeStrike(Game g, int w) {
        Ir.CardProgram p = g.program(w);
        if (p.modes().isEmpty()) {
            return null;
        }
        for (Ir.Strike s : p.modes().get(Math.min(g.card(w).mode, p.modes().size() - 1)).strikes()) {
            if (!CombatTask.ranged(s.range())) {
                return s;
            }
        }
        return null;
    }

    /** A strike's damage changed by statics (Mateusz Gryzbowsky: 1 less at long range), and a strike card's bonus. */
    /** "Each strike or damaging effect made against the minion inflicts +1 damage" (Dam the Heart's River). */
    static int damageTakenBonus(Game g, int target) {
        if (g.combat == null && g.endingBonus != null) {
            return g.endingBonus.getOrDefault(target, 0);
        }
        int bonus = 0;
        for (Statics.Effect e : Statics.of(g, "damage_taken_bonus")) {
            if (e.minion() == target) {
                bonus += e.amount();
            }
        }
        return bonus;
    }

    static int strikeBonus(Game g, CombatState c, int m, Map<String, Object> env) {
        return strikeBonus(g, c, m, env, false);
    }

    static int strikeBonus(Game g, CombatState c, int m, Map<String, Object> env, boolean hand) {
        int bonus = env.get("$bonus") instanceof Integer b ? b : 0;
        boolean melee = env.get("$weapon") instanceof Integer w && w >= 0 && meleeStrike(g, w) != null;
        boolean gun = env.get("$weapon") instanceof Integer gw && gw >= 0 && g.program(gw).tags().contains("gun");
        boolean ranged = Boolean.TRUE.equals(env.get("$ranged"));
        boolean weapon = env.get("$weapon") instanceof Integer ww && ww >= 0;
        // "each strike or damaging effect made against the opposing minion inflicts +1 damage" (Dam the Heart's River)
        int target = c.side(m) >= 0 ? c.minions[1 - c.side(m)] : -1;
        bonus += damageTakenBonus(g, target);
        for (Statics.Effect e : Statics.of(g, "strike_damage")) {
            if (e.minion() == m && (e.by() == null || c.longRange) && (e.value() == null || strikeRequires(g, env, e.value()))
                    && (e.except() == null || e.except().equals("hand") && hand || e.except().equals("melee") && melee
                    || e.except().equals("ranged") && ranged || e.except().equals("gun") && gun
                    || e.except().equals("weapon") && weapon)) {
                bonus += e.amount();
            }
        }
        return bonus;
    }

    /** The strike comes from a card that requires the Discipline (Increased Strength: "strikes that require Potence"). */
    private static boolean strikeRequires(Game g, Map<String, Object> env, Object discipline) {
        if (!(env.get("self") instanceof Eval.CardRef r) || r.iid() < 0) {
            return false;
        }
        String want = discipline instanceof com.github.enerccio.vtes.cards.DisciplineLevel l ? l.discipline().name()
                : String.valueOf(discipline);
        Ir.ModeProgram mode = g.program(r.iid()).modes().get(Math.min(Math.max(g.card(r.iid()).mode, 0),
                g.program(r.iid()).modes().size() - 1));
        return mode.selector().disciplines().stream().anyMatch(l -> l.discipline().name().equals(want));
    }

    /** A maneuver: close to long range or back (p. 29). */
    static void maneuver(Game g, int side) {
        CombatState c = g.combat;
        int opposing = c.minions[1 - side];
        if (c.maneuverCancelRound != c.round && Statics.has(g, "cancel_maneuvers", opposing)) {
            // "once each round this combat, you may cancel a maneuver used by the opposing minion" (Rigor Mortis [THN])
            c.lastManeuver = side;
            g.push(new Rearrange.CancelManeuver(side, c.optionalPresses[side], c.optionalContinueOnly[side]));
            return;
        }
        c.longRange = !c.longRange;
        c.lastManeuver = side;
        g.log(g.name(c.minions[side]) + " maneuvers to " + (c.longRange ? "long" : "close") + " range");
    }

    /** Cancels a card in its "as played" window (Rulebook p. 16): it still counts as played. */
    static void cancelPlayed(Game g, int card, boolean costPaid) {
        for (int i = g.asPlayed.size() - 1; i >= 0; i--) {
            Game.AsPlayed f = g.asPlayed.get(i);
            if (f.card() == card && !f.cancelled()) {
                g.asPlayed.set(i, new Game.AsPlayed(f.card(), f.minion(), f.seat(), true, costPaid, f.targets()));
                g.log(g.name(card) + " is cancelled" + (costPaid ? "" : ", its cost not paid"));
                break;
            }
        }
    }

    static boolean pressUsable(Game g, int side, boolean continueOnly) {
        CombatState c = g.combat;
        return c != null && side >= 0 && c.step.equals("press") && c.lastPress != side && (!continueOnly || !c.pressContinue)
                && !c.noPress[side] // "they cannot press this round" (Target Vitals)
                && !Statics.has(g, "cannot_press", c.minions[side]) // (Shoulder Drop)
                // "presses cost the attached minion 1 additional blood or life to use" (Decompose [THN])
                && g.card(c.minions[side]).counters >= Statics.minionTotal(g, "press_cost", c.minions[side])
                // "cannot use presses to end combat" (Frenzy): no press against a pending press to continue
                && !(c.pressContinue && Statics.has(g, "cannot_end_by_press", c.minions[side]))
                // "cannot press to continue combat" (Terror Frenzy [ani])
                && !(!c.pressContinue && Statics.has(g, "cannot_press_to_continue", c.minions[side]));
    }

    /** "Cannot use maneuvers to maneuver to long range" (Drawing Out the Beast): no maneuver at close range. */
    /**
     * "He or she may use maneuvers or presses only if they require Obfuscate, Thaumaturgy or Flight" (Target Leg): the
     * card giving it must require one of them.
     */
    static boolean restrictedSourceOk(Game g, int minion, Map<String, Object> env) {
        if (minion < 0 || !Statics.has(g, "maneuvers_presses_only", minion)) {
            return true;
        }
        if (!(env.get("self") instanceof Eval.CardRef s)) {
            return false;
        }
        Ir.CardProgram p = g.program(s.iid());
        for (Ir.ModeProgram m : p.modes()) {
            for (var d : m.selector().disciplines()) {
                com.github.enerccio.vtes.cards.Discipline n = d.discipline();
                if (n == com.github.enerccio.vtes.cards.Discipline.OBFUSCATE || n == com.github.enerccio.vtes.cards.Discipline.THAUMATURGY
                        || n == com.github.enerccio.vtes.cards.Discipline.FLIGHT) {
                    return true;
                }
            }
        }
        return false;
    }

    static boolean maneuverAllowed(Game g, int side) {
        CombatState c = g.combat;
        // and "cannot maneuver to close range" (Terror Frenzy [ani]): no maneuver at long range
        return side < 0 || (c.longRange ? !Statics.has(g, "cannot_maneuver_to_close", c.minions[side])
                : !Statics.has(g, "cannot_maneuver_to_long", c.minions[side]));
    }

    /** A press: to continue combat, or, against a pending press to continue, to cancel it and end combat (p. 32). */
    static void press(Game g, int side) {
        CombatState c = g.combat;
        c.pressContinue = !c.pressContinue;
        c.lastPress = side;
        g.log(g.name(c.minions[side]) + (c.pressContinue ? " presses to continue" : " presses to end combat"));
        int presser = c.minions[side];
        int cost = Statics.minionTotal(g, "press_cost", presser);
        if (cost > 0) {
            g.card(presser).counters -= Math.min(cost, g.card(presser).counters);
            g.log(g.name(presser) + " pays " + cost + " for the press, " + g.card(presser).counters + " left");
        }
        // "a vampire burns 1 blood after using a press to continue combat with her" (Petra)
        if (c.pressContinue && g.isVampire(presser)) {
            for (Statics.Effect e : Statics.of(g, "press_to_continue_cost")) {
                if (e.minion() == c.minions[1 - side] && g.card(presser).counters > 0) {
                    int n = Math.min(e.amount(), g.card(presser).counters);
                    g.card(presser).counters -= n;
                    g.log(g.name(presser) + " burns " + n + " blood (" + g.name(e.minion()) + "), " + g.card(presser).counters + " left");
                }
            }
        }
    }

    /** The minion a press is for: its {@code minion} argument (a location's press: Police Department), else {@code this}. */
    private static int pressMinion(Game g, Ir.Invoke inv, Map<String, Object> env) {
        return inv.args().size() > 2 && inv.args().get(2) != null ? cardArg(g, inv.args().get(2), env) : thisMinion(env);
    }

    /** The minion that does it: {@code this}, or for an ability of a card on a minion, which has none, the bearer; -1 when there is neither. */
    private static int thisMinion(Map<String, Object> env) {
        return env.getOrDefault("this", env.get("bearer")) instanceof Eval.CardRef r ? r.iid() : -1;
    }

    /** "If any effect does more than 2 damage to the Remnant, ignore the excess" (Remnant of the Endless Storm). */
    static int capDamage(Game g, int target, int amount) {
        for (Statics.Effect e : Statics.of(g, "damage_cap")) {
            if (e.minion() == target && amount > e.amount()) {
                g.log(g.name(target) + " ignores " + (amount - e.amount()) + " damage over " + e.amount());
                amount = e.amount();
            }
        }
        return amount;
    }

    /**
     * Damage made by the opposing minion against the minion on {@code side} is reduced (Nephandus: 1 less, once per
     * strike or damaging effect, unpreventable damage included; not environmental damage, PIB 20111017, LSJ 20010626).
     */
    static int reduction(Game g, CombatState c, int side, Map<String, Object> env) {
        if (!(env.get("this") instanceof Eval.CardRef by) || by.iid() != c.minions[1 - side]) {
            return 0;
        }
        int r = 0;
        for (Statics.Effect e : Statics.of(g, "damage_reduction")) {
            if (e.minion() == c.minions[side]) {
                r += e.amount();
            }
        }
        if (immuneFrom(g, c.minions[side], by.iid())) {
            r += 1000;
        }
        // "damage Baali inflict on Saulot is reduced to 0"
        for (Statics.Effect e : Statics.of(g, "damage_reduction_from_clan")) {
            if (e.minion() == c.minions[side] && g.isVampire(by.iid()) && g.clans(by.iid()).contains(e.cardName())) {
                r += 1000;
            }
        }
        return r;
    }

    /** The minion is immune to damage from that source by its kind ("immune to damage from demons": Helena [MERGED]). */
    /**
     * "While it is not this minion's turn, using an effect to unlock this minion or to allow this minion to block as if
     * unlocked costs an additional pool" (Burden the Mind): paid by the effect's player, else the effect does nothing.
     */
    static boolean offTurnUnlockPaid(Game g, int minion, Map<String, Object> env) {
        int cost = 0;
        for (Statics.Effect e : Statics.of(g, "unlock_cost_off_turn")) {
            if (e.minion() == minion && g.turnPlayer != g.controller(minion)) {
                cost += e.amount();
            }
        }
        if (cost == 0) {
            return true;
        }
        int payer = env.get("you") instanceof Eval.Meth m ? m.seat() : g.controller(minion);
        if (g.player(payer).pool < cost) {
            g.log(g.name(minion) + " is not unlocked: Burden the Mind costs " + cost + " pool");
            return false;
        }
        g.burnPool(payer, cost, "Burden the Mind");
        return true;
    }

    static boolean immuneFrom(Game g, int target, int source) {
        // "strikes and damage from retainers have no effect on this vampire" (Eyes of Blades [AUS][CEL])
        if (source >= 0 && Statics.has(g, "immune_to_retainers", target)
                && CardRegistry.is(g.program(source), com.github.enerccio.vtes.cards.CardType.RETAINER)) {
            return true;
        }
        for (Statics.Effect e : Statics.of(g, "immune_to_damage_from_kind")) {
            if (e.minion() == target && source >= 0 && (Eval.ofKind(g, source, e.cardName()) || ofType(g, source, e.cardName()))) {
                return true;
            }
        }
        return false;
    }

    /** "Allies" and "retainers" by the card type too: a demon ally's text says "Demon with 4 life" (Abyssal Hunter). */
    private static boolean ofType(Game g, int iid, String kind) {
        return switch (kind.toLowerCase(java.util.Locale.ROOT)) {
            case "ally" -> g.isAlly(iid);
            case "retainer" -> CardRegistry.is(g.program(iid), com.github.enerccio.vtes.cards.CardType.RETAINER);
            default -> false;
        };
    }

    /** The key of counters of a kind (args 2), with their owner if given (args 3): "corruption@2". */
    static String kindKey(Game g, List<Ir.Expr> a, Map<String, Object> env) {
        String kind = String.valueOf(Eval.expr(g, a.get(2), env));
        return a.size() > 3 && a.get(3) != null ? kind + "@" + seatArg(g, a.get(3), env) : kind;
    }

    static int cardArg(Game g, Ir.Expr e, Map<String, Object> env) {
        return ((Eval.CardRef) Eval.expr(g, e, env)).iid();
    }

    static int seatArg(Game g, Ir.Expr e, Map<String, Object> env) {
        return ((Eval.Meth) Eval.expr(g, e, env)).seat();
    }

    /** The most of anything one effect gives, burns, draws or asks for, and the most pool or counters one can have (ENGINE-CONV-043). */
    static final int MOST = 10_000;

    static int intArg(Game g, Ir.Expr e, Map<String, Object> env) {
        return Math.max(-MOST, Math.min(MOST, Eval.integer(g, e, env)));
    }

    /** How much an effect gains, burns, moves, deals or prevents: less than nothing is nothing. */
    static int amount(Game g, Ir.Expr e, Map<String, Object> env) {
        return Math.max(0, intArg(g, e, env));
    }

    /** What a primitive's pool change is logged with: the card whose effect it is. */
    private static String cause(Game g, int source) {
        return source >= 0 ? g.name(source) : null;
    }

    /**
     * Damage to a retainer: its life is its counters; aggravated damage is normal to it (glossary), and no card prevents
     * damage to a retainer yet, so it is resolved at once. {@code from} is the minion dealing it, or -1.
     */
    /**
     * A card's effect gives a vampire blood: during an action, first the blood_would_gain window (Final Loosening), which
     * then gains what is not replaced; the effect goes on after it (EffectTask runs a pushed task first).
     */
    static void gain(Game g, int m, int amount) {
        if (GainWindow.applies(g, m, amount)) {
            g.push(new GainWindow(m, amount, true));
        } else {
            g.gainBlood(m, amount);
        }
    }

    static void damageRetainer(Game g, int r, int amount, boolean aggravated, int from) {
        CardInstance rc = g.card(r);
        if (!Game.inPlay(rc.zone) || amount <= 0) {
            return;
        }
        for (Statics.Effect e : Statics.of(g, "immune_to_damage_from")) {
            if (e.minion() == r && e.target() == from) {
                g.log(g.name(r) + " is immune to damage from " + g.name(from));
                return;
            }
        }
        // "immune to non-aggravated damage" (Spiritual Protector)
        if (!aggravated && Statics.has(g, "immune_to_normal_damage", r)) {
            g.log(g.name(r) + " is immune to non-aggravated damage");
            return;
        }
        // damage to Ilomba and its bearer at once: its controller chooses which resolves first (LSJ 20090617-2)
        CombatState c = g.combat;
        if (c != null && c.resolvingStrikes && rc.host >= 0 && c.side(rc.host) >= 0
                && c.normal[c.side(rc.host)] + c.aggravated[c.side(rc.host)] > 0 && Statics.has(g, "life_from_bearer", r)) {
            g.push(new IlombaOrderTask(g.controller(rc.host), r, amount));
            return;
        }
        // "prevent all damage to a ghoul (ally or retainer) in combat" (Infection [thn])
        int reduced = 0;
        for (Statics.Effect e : Statics.of(g, "retainer_damage_reduction")) {
            if (e.minion() == r) {
                reduced += e.amount();
            }
        }
        if (reduced > 0) {
            int prevented = Math.min(reduced, amount);
            amount -= prevented;
            g.log(prevented + " damage to " + g.name(r) + " is prevented");
            if (amount <= 0) {
                return;
            }
        }
        if (g.lifeFromBearer(r, amount)) {
            return;
        }
        rc.counters = Math.max(0, rc.counters - amount);
        g.log(g.name(r) + " takes " + amount + " damage, " + rc.counters + " life left");
        if (rc.counters == 0) {
            g.burn(r);
        }
    }

    /**
     * The mode of a card in hand whose strike the minion may play through another strike card (Blood of the Cobra [QUI]):
     * one requiring that Discipline, with a strike that is not ranged, whose requirements the minion meets, the superior
     * mode first; -1 if none.
     */
    static int borrowMode(Game g, int card, int minion, DisciplineLevel d) {
        Ir.CardProgram p = g.find(card).orElse(null);
        if (p == null) {
            return -1;
        }
        for (int i = p.ownModes() - 1; i >= 0; i--) {
            Ir.ModeProgram mode = p.modes().get(i);
            if (mode.strikes().isEmpty() || mode.strikes().stream().anyMatch(st -> CombatTask.ranged(st.range()))
                    || mode.selector().disciplines().stream().noneMatch(x -> x.discipline() == d.discipline())
                    || !CardPlays.meetsRequirements(g, g.controller(minion), p, mode, minion)
                    || !CombatTask.allows(g, g.controller(minion), p, i, CombatTask.strikeCardEnv(g, minion, card))
                    || CardPlays.bloodCost(g, p, i, minion) > g.card(minion).counters) {
                continue;
            }
            return i;
        }
        return -1;
    }

    /** Runs one primitive. {@code env} binds you, self, this and the script's names. */
    static void exec(Game g, Ir.Invoke inv, Map<String, Object> env, int source) {
        List<Ir.Expr> a = inv.args();
        int you = ((Eval.Meth) env.get("you")).seat();
        if (Boolean.TRUE.equals(env.get("$dodged")) && !(inv.primitive().name().equals("damage") && a.size() > 4 && a.get(4) != null
                && Eval.bool(g, a.get(4), env) && env.get("this") instanceof Eval.CardRef by && by.iid() == cardArg(g, a.get(0), env))) {
            // a dodged strike: only its environmental damage to its own striker (Breath of the Dragon), and a weapon
            // "burned after use" still burns (Flash Grenade, RTR 20041202)
            if (!(inv.primitive().name().equals("burn") && env.get("self") instanceof Eval.CardRef w
                    && w.iid() == cardArg(g, a.get(0), env))) {
                return;
            }
        }
        if (Boolean.TRUE.equals(env.get("$ghoul")) && List.of("maneuver", "grant_optional_maneuver", "press", "grant_optional_press",
                "additional_strike").contains(inv.primitive().name())) {
            return; // a Ghoul Retainer's use of a weapon is no strike: no maneuver, press or additional strike (LSJ 20080210)
        }
        // "that card has no effect on them" (Resilient Mind): a step of the card that names the vampire does nothing
        if (!g.noEffect.isEmpty() && env.get("self") instanceof Eval.CardRef sc && g.noEffect.containsKey(sc.iid())) {
            int shielded = g.noEffect.get(sc.iid());
            for (Ir.Expr e : a) {
                if (e instanceof Ir.Var && Eval.expr(g, e, env) instanceof Eval.CardRef r && r.iid() == shielded) {
                    g.log(g.name(sc.iid()) + " has no effect on " + g.name(shielded));
                    return;
                }
            }
        }
        switch (inv.primitive().name()) {
            case "no_effect_on" -> {
                java.util.Map<Integer, Integer> m = new java.util.HashMap<>(g.noEffect);
                m.put(cardArg(g, a.get(0), env), cardArg(g, a.get(1), env));
                g.noEffect = java.util.Map.copyOf(m);
            }
            case "lock" -> g.lock(cardArg(g, a.get(0), env));
            // "reduce his or her capacity by 1 ... until that vampire's controller uses a master phase action to lock that
            // vampire" (Elixir of Distillation): a counter of its own, read by Game.capacity, cleared by MasterPhase
            case "reduce_capacity" -> {
                int v = cardArg(g, a.get(0), env);
                g.card(v).kinds.merge("capacity_reduction", 1, Integer::sum);
                g.log(g.name(v) + "'s capacity is reduced by 1, now " + g.capacity(v));
                if (g.card(v).zone.controlled() && g.card(v).counters > g.capacity(v)) {
                    g.card(v).counters = g.capacity(v); // the excess drains (Rulebook p. 21)
                }
            }
            case "unlock" -> {
                int u = cardArg(g, a.get(0), env);
                if (offTurnUnlockPaid(g, u, env)) {
                    g.unlock(u);
                }
            }
            case "burn_blood" -> {
                int m = cardArg(g, a.get(0), env);
                CardInstance c = g.card(m);
                int amount = Math.min(c.counters, amount(g, a.get(1), env));
                if (amount > 0) {
                    String cause = cause(g, source);
                    String what = " burns " + amount + (g.isVampire(m) ? " blood" : g.isMinion(m) ? " life" : " counters")
                            + (cause == null ? "" : " (" + cause + ")") + ", " + (c.counters - amount) + " left";
                    g.log(g.seeing(m), g.name(m) + what, "a card of " + g.seatName(g.areaSeat(c)) + "'s uncontrolled region" + what); // also one in there (Brainwash)
                }
                c.counters -= amount;
                if (amount > 0 && g.isMinion(m) && !g.isVampire(m) && c.counters <= 0
                        && (c.zone == Zone.READY || c.zone == Zone.TORPOR)) {
                    // an ally with no life left is burned (Rulebook p. 11): Jar the Soul [NEC]'s life
                    g.burnAtNoLife(m);
                }
            }
            case "burn_pool" -> g.burnPool(seatArg(g, a.get(0), env), amount(g, a.get(1), env), cause(g, source));
            case "gain_blood" -> gain(g, cardArg(g, a.get(0), env), amount(g, a.get(1), env));
            case "slake" -> {
                int to = cardArg(g, a.get(0), env);
                int from = cardArg(g, a.get(1), env);
                boolean inCombat = a.size() > 2 && a.get(2) != null && Eval.bool(g, a.get(2), env);
                List<Integer> amounts = g.bloodGainsOf(from, inCombat).stream().map(Game.BloodGain::amount).toList();
                if (amounts.size() == 1 || amounts.stream().distinct().count() == 1) {
                    gain(g, to, amounts.getFirst());
                } else if (!amounts.isEmpty()) {
                    g.push(new SlakeTask(g.controller(to), to, amounts));
                }
            }
            case "add_blood" -> {
                int m = cardArg(g, a.get(0), env);
                int n = amount(g, a.get(1), env);
                if (GainWindow.applies(g, m, n)) {
                    g.push(new GainWindow(m, n, true)); // onto a vampire in play it is a gain like another
                } else {
                    g.card(m).counters = Math.min(MOST, g.card(m).counters + n);
                }
            }
            case "burn_conviction" -> g.burnConviction(cardArg(g, a.get(0), env), amount(g, a.get(1), env));
            case "gain_conviction" -> {
                int m = cardArg(g, a.get(0), env);
                List<Zone> zones = new java.util.ArrayList<>();
                if (a.size() > 1 && a.get(1) != null && Eval.bool(g, a.get(1), env)) {
                    zones.add(Zone.HAND);
                }
                if (a.size() > 2 && a.get(2) != null && Eval.bool(g, a.get(2), env)) {
                    zones.add(Zone.ASH_HEAP);
                }
                if (a.size() > 3 && a.get(3) != null && Eval.bool(g, a.get(3), env)) {
                    zones.add(Zone.LIBRARY);
                }
                if (g.isImbued(m) && Game.inPlay(g.card(m).zone)) {
                    g.push(new Imbued.GainConviction(m, zones));
                }
            }
            case "recover" -> {
                int m = cardArg(g, a.get(0), env);
                if (g.card(m).zone == Zone.INCAPACITATED) {
                    Imbued.recover(g, m);
                }
            }
            case "incapacitate" -> {
                int m = cardArg(g, a.get(0), env);
                if (g.isImbued(m) && g.card(m).zone == Zone.READY) {
                    g.incapacitate(m);
                }
            }
            case "gain_pool" -> g.gainPool(seatArg(g, a.get(0), env), amount(g, a.get(1), env), cause(g, source));
            case "move_pool" -> {
                int from = seatArg(g, a.get(0), env);
                int amount = amount(g, a.get(2), env);
                g.burnPool(from, amount, cause(g, source));
                g.gainPool(seatArg(g, a.get(1), env), amount, cause(g, source));
            }
            case "blood_to_pool" -> {
                int m = cardArg(g, a.get(0), env);
                int to = a.get(2) == null ? g.controller(m) : seatArg(g, a.get(2), env);
                int amount = Math.min(g.card(m).counters, amount(g, a.get(1), env));
                g.card(m).counters -= amount;
                g.gainPool(to, amount, cause(g, source));
            }
            case "pool_to_blood" -> {
                int m = cardArg(g, a.get(0), env);
                int from = a.get(2) == null ? g.controller(m) : seatArg(g, a.get(2), env);
                int amount = amount(g, a.get(1), env);
                g.burnPool(from, amount, cause(g, source));
                gain(g, m, amount);
            }
            case "burn" -> {
                int t = cardArg(g, a.get(0), env);
                if (GuardTask.guarded(g, t, you)) {
                    g.push(new GuardTask(t)); // Guardian Ghoul may be burned instead
                } else if (EffectBurnTask.wanted(g, t)) {
                    g.push(new EffectBurnTask(t)); // "if this vampire would be burned" (Byzar, Reform Body)
                } else {
                    int before = g.burnBy;
                    g.burnBy = env.get("this") instanceof Eval.CardRef r && g.isMinion(r.iid()) ? r.iid() : -1;
                    try {
                        g.burn(t);
                    } finally {
                        g.burnBy = before;
                    }
                }
            }
            case "put_on" -> {
                int card = cardArg(g, a.get(0), env);
                int host = cardArg(g, a.get(1), env);
                if (!(env.get("self") instanceof Eval.CardRef self && self.iid() == card)) {
                    g.asCounted(card);
                }
                if (CardRegistry.is(g.program(card), CardType.EQUIPMENT) && g.inPlay(g.card(card).zone)
                        && g.card(card).host != host && !Rearrange.mayHold(g, card, host)) {
                    // equipment moved to a minion that may not have it is burned (Wooden Stake, Rowan Ring: LSJ 19980831)
                    g.log(g.name(card) + " can't go on " + g.name(host) + " and is burned");
                    g.burn(card);
                } else {
                    g.putOn(card, host);
                }
            }
            case "put_in_play" -> {
                // "give this card to another Methuselah" (the Holds): in play under that Methuselah's control
                int c = cardArg(g, a.get(0), env);
                int to = a.size() > 1 && a.get(1) != null ? seatArg(g, a.get(1), env) : you;
                g.move(c, Zone.IN_PLAY, to);
                if (to != you) {
                    g.log(g.name(c) + " is given to " + g.seatName(to));
                }
            }
            case "remove_from_game" -> g.removeFromGame(cardArg(g, a.get(0), env));
            case "move_to_ready" -> {
                int m = cardArg(g, a.get(0), env);
                CardInstance c = g.card(m);
                if (c.zone == Zone.TORPOR && Statics.has(g, "held_in_torpor", m)) {
                    g.log(g.name(m) + " is held in torpor (a hostage) and stays there");
                    return;
                }
                int seat = g.controller(m);
                boolean noContest = a.size() > 1 && a.get(1) != null && Eval.bool(g, a.get(1), env);
                if (noContest && !Game.inPlay(c.zone)) {
                    c.noContest = true; // "that minion does not contest any other minions or titles" (Illusions of the Kindred)
                    g.enterReady(m, seat);
                } else if (Game.inPlay(c.zone)) {
                    g.move(m, Zone.READY, seat); // from torpor
                } else if (g.unique(m) && g.controlsCopy(seat, m)) {
                    // you cannot contest your own card: an effect that would make you burns the incoming copy (p. 17)
                    g.log(g.name(m) + " would contest " + g.seatName(seat) + "'s own copy and is burned");
                    g.burn(m);
                } else {
                    g.enterReady(m, seat); // a new minion (docs/design.md, Soul Gem)
                }
            }
            // Abactor: "a blood hunt is called on this vampire, independent of the action, just as if they had committed
            // diablerie", after the rest of the effect (pushed now, it runs once the effect is through)
            case "call_blood_hunt" -> {
                int v = cardArg(g, a.get(0), env);
                if (g.action != null && "hunt".equals(g.action.kind) && Statics.has(g, "no_hunt_blood", v)) {
                    break; // its hunt gains no blood, so it is no successful resolution (Abactor, LSJ 20090411)
                }
                g.log("a blood hunt is called on " + g.name(v));
                g.push(new Torpor.BloodHuntCall(v, -1));
            }
            case "send_to_torpor" -> {
                int v = cardArg(g, a.get(0), env);
                CombatState c = g.combat;
                if (c != null && c.resolvingStrikes && c.side(v) >= 0 && g.card(v).zone == Zone.READY && g.isVampire(v)) {
                    // a strike that sends the opposing vampire to torpor wounds it: it goes at the mend step, through the
                    // window for "should go to torpor" (Entombment and Undying Tenacity, LSJ 20090622-2)
                    if (!c.forcedTorpor.contains(v)) {
                        c.forcedTorpor.add(v);
                    }
                } else {
                    g.sendToTorpor(v);
                }
            }
            case "draw_crypt" -> {
                int p = seatArg(g, a.get(0), env);
                for (int i = intArg(g, a.get(1), env); i > 0 && !g.player(p).zone(Zone.CRYPT).isEmpty(); i--) {
                    g.drawCrypt(p);
                }
            }
            case "shuffle" -> {
                Choices.ZoneRef z = (Choices.ZoneRef) Eval.expr(g, a.get(0), env);
                g.rng.shuffle(g.player(z.seat()).zone(z.zone()));
                g.log(g.seatName(z.seat()) + " shuffles their " + z.zone().name().toLowerCase(java.util.Locale.ROOT));
            }
            case "arrange_top" -> {
                Choices.ZoneRef z = (Choices.ZoneRef) Eval.expr(g, a.get(0), env);
                g.push(new ArrangeTask(((Eval.Meth) env.get("you")).seat(), z.seat(), z.zone(), intArg(g, a.get(1), env)));
            }
            case "cut_library" -> g.push(new CutTask(((Eval.Meth) Eval.expr(g, a.get(0), env)).seat()));
            case "free_slave" -> {
                int m = cardArg(g, a.get(0), env);
                g.card(m).freed = true;
                g.log(g.name(m) + " is no longer a slave");
            }
            case "shuffle_top" -> {
                Choices.ZoneRef z = (Choices.ZoneRef) Eval.expr(g, a.get(0), env);
                List<Integer> zone = g.player(z.seat()).zone(z.zone());
                int n = Math.min(intArg(g, a.get(1), env), zone.size());
                List<Integer> top = new java.util.ArrayList<>(zone.subList(0, n));
                g.rng.shuffle(top);
                for (int i = 0; i < n; i++) {
                    zone.set(i, top.get(i));
                }
            }
            // the equipment's own cost applies as normal (catalog: equip), with its paying_cost window: cost reductions
            // that don't refer to an action apply (The Shard on Concealed Weapon's weapon: G00130, G00131, ANK 20230824)
            // ignore_requirements: the requirements of equipment put on by an effect aren't checked anyway (G00131)
            case "equip" -> {
                int eq = cardArg(g, a.get(1), env);
                if (a.size() > 5 && a.get(5) != null && Eval.bool(g, a.get(5), env)) {
                    g.card(eq).noContest = true; // "this weapon does not contest any card in play" (Horrid Reality)
                }
                int holder = cardArg(g, a.get(0), env);
                if (eq >= 0 && holder >= 0 && g.card(eq).zone() != Zone.ON_CARD && !Rearrange.mayHold(g, eq, holder)) {
                    // one it may not have (a second vehicle, a second Laptop Computer) is burned without cost (Vast
                    // Wealth, TOM 19950407)
                    g.log(g.name(eq) + " can't be placed on " + g.name(holder) + " and is burned");
                    g.burn(eq);
                    return;
                }
                g.push(new EquipTask(cardArg(g, a.get(0), env), eq,
                        a.size() > 3 && a.get(3) != null && Eval.bool(g, a.get(3), env),
                        a.size() > 2 && a.get(2) != null && Eval.bool(g, a.get(2), env),
                        a.size() > 4 && a.get(4) != null && Eval.bool(g, a.get(4), env),
                        a.size() > 6 && a.get(6) != null ? intArg(g, a.get(6), env) : 0));
            }
            case "close_range_next_round" -> g.combat.closeNextRound = g.combat.round + 1;
            case "set_next_range" -> {
                // "you may set the range for the next round" (Target Head): applied as that round begins
                if (g.combat != null) {
                    g.combat.nextRange = String.valueOf(Eval.expr(g, a.getFirst(), env)).contains("long") ? 1 : 0;
                }
            }
            case "prevent_only_by_equipment" -> {
                // "non-aggravated damage from this weapon's strikes cannot be prevented except by equipment" (Strike at
                // the True Flesh): the opposing minion's prevention this round
                int side = g.combat == null ? -1 : g.combat.side(cardArg(g, a.get(0), env));
                if (side >= 0) {
                    g.combat.onlyEquipmentPrevention[side] = true;
                }
            }
            case "set_range" -> {
                // the first effect to set the range wins, and the determine range step is skipped (G00127, PIB 20120214)
                CombatState c = g.combat;
                if (c != null && !c.rangeSet) {
                    c.longRange = String.valueOf(Eval.expr(g, a.getFirst(), env)).contains("long");
                    c.rangeSet = true;
                    g.log("the round is at " + (c.longRange ? "long" : "close") + " range");
                } else if (c == null && g.action != null && g.presetRange < 0) {
                    // made as the block happens, before the combat begins: kept for its first round
                    g.presetRange = String.valueOf(Eval.expr(g, a.getFirst(), env)).contains("long") ? 1 : 0;
                }
            }
            case "spend_master_phase_action" -> {
                g.extraMasterActions--;
                g.masterActionsLeft--;
            }
            case "weapon_strike" -> {
                // "use a melee weapon strike" at +X (Decapitate): the minion's first melee weapon's strike; "use a ranged
                // weapon strike" (Projectile): its ranged weapon's, the one it maneuvered with first (LSJ 20050304)
                int m = thisMinion(env);
                boolean ranged = rangedArg(g, a, env);
                int w = ranged ? rangedWeaponOf(g, m) : meleeWeapon(g, m);
                if (!ranged && g.combat != null && g.combat.side(m) >= 0) {
                    // committed to a melee weapon by its maneuver: that weapon (Blessed Blade after Blade of Bellona)
                    String committed = g.combat.committed[g.combat.side(m)];
                    if (committed != null && committed.startsWith("on:")) {
                        int src = CombatTask.sourceCard(committed);
                        if (g.card(src).host == m && meleeStrike(g, src) != null) {
                            w = src;
                        }
                    }
                }
                if (w < 0) {
                    break; // no such weapon left: nothing (Unbound)
                }
                Map<String, Object> e = new java.util.HashMap<>(g.card(w).bindings);
                e.put("this", new Eval.CardRef(m));
                e.put("you", new Eval.Meth(g.controller(m)));
                e.put("self", new Eval.CardRef(w));
                e.put("bearer", new Eval.CardRef(m));
                e.put("combat", new Eval.CombatRef());
                e.put("opponent", new Eval.CardRef(g.combat.opponent(m)));
                e.put("$weapon", w);
                e.put("$strike", true);
                e.put("$bonus", a.size() > 0 && a.get(0) != null ? intArg(g, a.get(0), env) : 0);
                g.push(new EffectTask((ranged ? rangedStrike(g, w) : meleeStrike(g, w)).play().effect(), e, g.controller(m), w));
            }
            case "move_blood_to_card" -> {
                CardInstance from = g.card(cardArg(g, a.get(0), env));
                int amount = Math.min(from.counters, amount(g, a.get(2), env));
                from.counters -= amount;
                CardInstance onto = g.card(cardArg(g, a.get(1), env));
                onto.counters = Math.min(MOST, onto.counters + amount);
            }
            case "move_counters" -> {
                CardInstance from = g.card(cardArg(g, a.get(0), env));
                g.card(cardArg(g, a.get(1), env)).counters += from.counters;
                from.counters = 0;
            }
            case "spend_transfers" -> {
                PlayerState p = g.player(g.turnPlayer); // the turn player's, in their influence phase
                p.transfers -= Math.min(p.transfers, amount(g, a.get(0), env));
            }
            case "damage" -> {
                CombatState c = g.combat;
                if (c == null) {
                    // outside combat ("after the combat ends"): resolved at once, with no prevention step, so only
                    // unpreventable damage is run
                    // Preventable damage outside combat is resolved the same way: no card the engine runs prevents
                    // damage outside combat (ENGINE-CONV-035; Charnas the Imp's 1 damage in the unlock phase)
                    boolean unpreventable = a.size() >= 4 && a.get(3) != null && Eval.bool(g, a.get(3), env);
                    int target = cardArg(g, a.get(0), env);
                    if (CardRegistry.is(g.program(target), CardType.RETAINER) && !g.isMinion(target)) {
                        // "do 1 unpreventable damage to any ally or retainer" (Cryptic Mission)
                        int from = env.get("this") instanceof Eval.CardRef by && g.isMinion(by.iid()) ? by.iid() : -1;
                        damageRetainer(g, target, amount(g, a.get(1), env), a.size() > 2 && a.get(2) != null && Eval.bool(g, a.get(2), env), from);
                        break;
                    }
                    if (g.card(target).zone != Zone.READY && g.card(target).zone != Zone.TORPOR) {
                        break; // a minion out of play takes none (Descent into Darkness after Daring the Dawn, LSJ 20040616)
                    }
                    int amount = amount(g, a.get(1), env);
                    boolean agg = a.size() > 2 && a.get(2) != null && Eval.bool(g, a.get(2), env);
                    if (Boolean.TRUE.equals(env.get("$strike")) && env.get("this") instanceof Eval.CardRef by && by.iid() != target) {
                        // damage after combat from a strike is still the striking minion's: Nephandus reduces it
                        // (Catatonic Fear [PRE], LSJ 20080630, RTR 19970630)
                        int r = 0;
                        for (Statics.Effect e : Statics.of(g, "damage_reduction")) {
                            if (e.minion() == target) {
                                r += e.amount();
                            }
                        }
                        amount = Math.max(0, amount - r);
                    }
                    // the damage's source: the acting card, else the card whose trigger it is (Abyssal Hunter's unlock damage)
                    Object srcRef = env.get("this") instanceof Eval.CardRef ? env.get("this") : env.get("self");
                    if (srcRef instanceof Eval.CardRef src && src.iid() >= 0 && immuneFrom(g, target, src.iid())) {
                        g.log(g.name(target) + " is immune to damage from " + g.name(src.iid()));
                        return;
                    }
                    // a weapon's own damage outside combat is weapon damage (Talbot's Chainsaw, LSJ 20090304-1), so
                    // a vampire immune to damage from weapons takes none (Mictlantecuhtli)
                    if (env.get("self") instanceof Eval.CardRef w && w.iid() >= 0 && g.program(w.iid()).tags().contains("weapon")
                            && Statics.has(g, "immune_to_weapons", target)) {
                        g.log(g.name(target) + " is not affected by damage from " + g.name(w.iid()));
                        return;
                    }
                    // made in the combat that has just ended, it keeps that combat's damage_taken_bonus (Dam the Heart's
                    // River with Catatonic Fear [PRE]: ANK 20170111)
                    amount += damageTakenBonus(g, target);
                    amount = capDamage(g, target, amount);
                    g.log(g.name(target) + " takes " + amount + (unpreventable ? " unpreventable" : "") + " damage");
                    g.damage(target, agg ? 0 : amount, agg ? amount : 0);
                    return;
                }
                int side = c.side(cardArg(g, a.get(0), env));
                if (side < 0 && Boolean.TRUE.equals(env.get("$strike"))
                        && CardRegistry.is(g.program(cardArg(g, a.get(0), env)), com.github.enerccio.vtes.cards.CardType.RETAINER)) {
                    // a ranged strike at a retainer (Rulebook p. 33): its life lost at once
                    int r = cardArg(g, a.get(0), env);
                    int amount = Math.max(0, intArg(g, a.get(1), env) + strikeBonus(g, c, thisMinion(env), env));
                    damageRetainer(g, r, amount, a.size() > 2 && a.get(2) != null && Eval.bool(g, a.get(2), env), -1);
                    return;
                }
                if (side >= 0 && !Boolean.TRUE.equals(env.get("$strike")) && a.size() > 3 && a.get(3) != null
                        && Eval.bool(g, a.get(3), env)) {
                    // unpreventable damage from an effect, not a strike: resolved at once, mend and torpor, as Weather
                    // Control's (RTR 19970630; The Spawning Pool)
                    int target = cardArg(g, a.get(0), env);
                    int amount = amount(g, a.get(1), env);
                    boolean agg = a.size() > 2 && a.get(2) != null && Eval.bool(g, a.get(2), env);
                    g.log(g.name(target) + " takes " + amount + " unpreventable damage");
                    g.damage(target, agg ? 0 : amount, agg ? amount : 0);
                    return;
                }
                // a strike's damage to its own striker (Bomb, Grenade, Burst of Sunlight) is environmental: inflicted by
                // no minion's strike, so no strike bonus and no "weapons inflict no damage" (LSJ 19970801, LSJ 19980216)
                boolean selfInflicted = side >= 0 && Boolean.TRUE.equals(env.get("$strike"))
                        && env.get("this") instanceof Eval.CardRef st && cardArg(g, a.get(0), env) == st.iid();
                if (side >= 0 && (selfInflicted || a.size() > 4 && a.get(4) != null && Eval.bool(g, a.get(4), env))) {
                    // environmental: inflicted by no minion, so no bonus, reduction or provenance (Zip Gun's kick on its
                    // bearer, LSJ 19970801)
                    int amount = amount(g, a.get(1), env);
                    if (a.size() > 2 && a.get(2) != null && Eval.bool(g, a.get(2), env)) {
                        c.aggravated[side] += amount;
                    } else {
                        c.normal[side] += amount;
                    }
                    c.environmental[side] += amount;
                    return;
                }
                if (side >= 0) {
                    // "only preventable by cards requiring Fortitude or Visceratika" (Death of the Drum [mel])
                    if (a.size() > 5 && a.get(5) != null) {
                        StringBuilder by = new StringBuilder(((DisciplineLevel) Eval.expr(g, a.get(5), env)).discipline().name());
                        if (a.size() > 6 && a.get(6) != null) {
                            by.append(",").append(((DisciplineLevel) Eval.expr(g, a.get(6), env)).discipline().name());
                        }
                        c.onlyPreventableBy[side] = by.toString();
                    }
                    if (Boolean.TRUE.equals(env.get("$strike")) && env.get("$weapon") instanceof Integer sw && sw >= 0) {
                        c.struckWith.add(sw);
                    }
                    int bonus = Boolean.TRUE.equals(env.get("$strike")) ? strikeBonus(g, c, thisMinion(env), env) : 0;
                    if (!Boolean.TRUE.equals(env.get("$strike"))) {
                        for (Statics.Effect e : Statics.of(g, "damage_taken_bonus")) {
                            if (e.minion() == c.minions[side]) {
                                bonus += e.amount(); // a damaging effect against it (Dam the Heart's River)
                            }
                        }
                    }
                    int ammo = 0;
                    int ammoAggravated = 0;
                    if (Boolean.TRUE.equals(env.get("$strike")) && env.get("$weapon") instanceof Integer w && w >= 0) {
                        // ammo: "this gun inflicts +1 damage each strike for the remainder of this combat"
                        // "+2 damage at close range, -2 at long range" (Scattershot)
                        for (Statics.Effect e : Statics.of(g, "weapon_damage_by_range")) {
                            if (e.minion() == w) {
                                ammo += c.longRange ? e.target() : e.amount();
                            }
                        }
                        for (Statics.Effect e : Statics.of(g, "weapon_damage")) {
                            if (e.minion() == w) {
                                if (e.by() != null) {
                                    ammoAggravated += e.amount();
                                } else {
                                    ammo += e.amount();
                                }
                            }
                        }
                    }
                    int amount = capDamage(g, c.minions[side], Math.max(0, intArg(g, a.get(1), env) + bonus + ammo - reduction(g, c, side, env)));
                    // "strikes with weapons inflict no damage" this round (Bollix [tha])
                    if (env.get("$weapon") instanceof Integer w && w >= 0 && env.get("this") instanceof Eval.CardRef t
                            && Statics.has(g, "weapon_strikes_no_damage", t.iid())) {
                        amount = 0;
                    }
                    // "inflicts no damage in combat" (Ex Nihilo)
                    if (env.get("this") instanceof Eval.CardRef nd && nd.iid() != c.minions[side] && Statics.has(g, "inflicts_no_damage", nd.iid())) {
                        amount = 0;
                    }
                    // "not affected by damage from melee weapons" (Werewolf Pack): a weapon whose strike isn't ranged
                    if (env.get("$weapon") instanceof Integer mw && mw >= 0 && (meleeStrike(g, mw) != null
                            && Statics.has(g, "immune_to_melee_weapons", c.minions[side])
                            || Statics.has(g, "immune_to_weapons", c.minions[side]))) {
                        g.log(g.name(c.minions[side]) + " is not affected by damage from " + g.name(mw));
                        amount = 0;
                        ammoAggravated = 0;
                    }
                    // "damage from this vampire's ... melee weapon strikes is aggravated" (Blood Agony)
                    boolean meleeAggravated = Boolean.TRUE.equals(env.get("$strike")) && env.get("$weapon") instanceof Integer aw
                            && aw >= 0 && g.program(aw).tags().contains("melee") && env.get("this") instanceof Eval.CardRef at
                            && Statics.has(g, "aggravated_melee_strikes", at.iid());
                    boolean never = a.size() > 7 && a.get(7) != null && Eval.bool(g, a.get(7), env);
                    if (never) {
                        c.neverAggravated[side] = true; // "any effect which would make it aggravated leaves it normal"
                        c.normal[side] += amount;
                    } else if (meleeAggravated || a.size() > 2 && a.get(2) != null && Eval.bool(g, a.get(2), env)) {
                        c.aggravated[side] += amount;
                    } else {
                        c.normal[side] += amount;
                    }
                    if (never) {
                        ammoAggravated = 0;
                    }
                    if (ammoAggravated > 0 && !(env.get("$weapon") instanceof Integer w2 && w2 >= 0 && env.get("this") instanceof Eval.CardRef t2
                            && Statics.has(g, "weapon_strikes_no_damage", t2.iid()))) {
                        c.aggravated[side] += ammoAggravated; // Dragon's Breath Rounds
                    }
                    c.fromStrike[side] = Boolean.TRUE.equals(env.get("$strike"));
                    // dealt at the end of the round, or once the round's damage was resolved, by a trigger of a minion
                    // going to torpor (Potio Martyrium): resolved at the round's end, before its cards
                    if ("round_ends".equals(c.step) || "combat_would_end".equals(c.step) || !Boolean.TRUE.equals(env.get("$strike")) && List.of("torpor_replacement", "additional", "press").contains(c.step)) {
                        c.damageAtRoundEnd = true;
                    }
                    c.weapon[side] = env.get("$weapon") instanceof Integer w ? w : -1;
                }
            }
            case "damage_retainer" -> {
                boolean aggravated = a.size() > 2 && a.get(2) != null && Eval.bool(g, a.get(2), env);
                damageRetainer(g, cardArg(g, a.get(0), env), amount(g, a.get(1), env), aggravated,
                        env.get("this") instanceof Eval.CardRef t ? t.iid() : -1);
            }
            case "borrow_strike" -> {
                int card = cardArg(g, a.get(0), env);
                int m = cardArg(g, a.get(1), env);
                int mode = borrowMode(g, card, m, (DisciplineLevel) Eval.expr(g, a.get(2), env));
                if (mode < 0 || g.card(card).zone != Zone.HAND || g.combat == null) {
                    return;
                }
                int seat = g.controller(m);
                CardInstance bc = g.card(card);
                bc.mode = mode;
                int blood = CardPlays.bloodCost(g, g.program(card), mode, m);
                g.card(m).counters -= Math.min(g.card(m).counters, blood);
                g.log(g.name(m) + " plays " + g.name(card) + " with " + g.name(source));
                g.move(card, Zone.SET_ASIDE, seat);
                g.combat.strikeCards.add(card);
                Map<String, Object> nb = new java.util.HashMap<>(g.card(source).bindings);
                nb.put("$borrowed", new Eval.CardRef(card));
                g.card(source).bindings = Map.copyOf(nb);
                g.replacePlayed(seat, card, m, g.program(card).modes().get(mode).play().replaceUntil(), Map.of());
            }
            case "use_borrowed_strike" -> {
                if (!(g.card(source).bindings.get("$borrowed") instanceof Eval.CardRef b) || g.card(b.iid()).zone != Zone.SET_ASIDE) {
                    return;
                }
                CardInstance bc = g.card(b.iid());
                Ir.Strike st = g.program(b.iid()).modes().get(bc.mode).strikes().getFirst();
                Map<String, Object> e = new java.util.HashMap<>(env);
                e.put("self", new Eval.CardRef(b.iid()));
                e.put("$ranged", true);
                g.push(new EffectTask(st.play().effect(), e, you, b.iid()));
            }
            case "hand_strike" -> {
                CombatState c = g.combat;
                int m = thisMinion(env);
                if (!c.longRange) {
                    int side = 1 - c.side(m);
                    int bonus = (a.size() > 0 && a.get(0) != null ? intArg(g, a.get(0), env) : 0) + strikeBonus(g, c, m, env, true);
                    int amount = capDamage(g, c.minions[side], Math.max(0, g.strength(m) + bonus - reduction(g, c, side, env)));
                    if (Statics.has(g, "inflicts_no_damage", m)) {
                        amount = 0; // Ex Nihilo: "inflicts no damage in combat"
                    }
                    if (Statics.has(g, "aggravated_hand_strikes", m)
                            || a.size() > 2 && a.get(2) != null && Eval.bool(g, a.get(2), env)) {
                        c.aggravated[side] += amount; // Claws of the Dead
                    } else {
                        c.normal[side] += amount;
                    }
                    c.fromStrike[side] = true;
                    // a weapon's hand strike (Bundi) is a hand strike and a melee weapon strike (LSJ 20071020)
                    c.weapon[side] = env.get("$weapon") instanceof Integer hw ? hw : -1;
                    if (a.size() > 1 && a.get(1) != null) {
                        // "damage from this strike cannot be prevented by cards requiring Fortitude" (Blood Rage, Bollix
                        // [tha]): the bonus too, as it inherits the strike's properties (TOM 19960225)
                        c.noFortitude[side] = true;
                    }
                }
            }
            case "steal_blood" -> {
                // moves counters, not damage: before the mend step, excess over capacity drains (p. 33)
                int from = cardArg(g, a.get(0), env);
                int to = cardArg(g, a.get(1), env);
                CardInstance f = g.card(from);
                int want = intArg(g, a.get(2), env);
                // "when stealing blood with a strike that requires Thaumaturgy, Ardan steals an additional blood"
                if (g.combat != null && env.get("self") instanceof Eval.CardRef sr) {
                    int src = sr.iid();
                    for (Statics.Effect e : Statics.of(g, "steal_bonus")) {
                        if (e.minion() == to && (!(e.value() instanceof com.github.enerccio.vtes.cards.DisciplineLevel d)
                                || src != to && g.requiresDiscipline(src, d.discipline().name()))
                                && (!"ranged".equals(e.except()) || Boolean.TRUE.equals(env.get("$ranged")))) {
                            want += e.amount();
                        }
                    }
                }
                int amount = Math.max(0, Math.min(f.counters, want));
                g.log(g.name(to) + " steals " + amount + " from " + g.name(from));
                CombatState c = g.combat;
                // "a vampire stealing life from the Runner takes 1 damage for each point stolen" (Tunnel Runner): environmental,
                // with the strikes' damage, one prevention covering both (ANK 20200517)
                if (amount > 0 && g.isVampire(to) && Statics.has(g, "life_steal_backlash", from)) {
                    g.log(g.name(to) + " takes " + amount + " damage for stealing from " + g.name(from));
                    if (c != null && c.side(to) >= 0) {
                        c.normal[c.side(to)] += amount;
                        c.environmental[c.side(to)] += amount;
                    } else {
                        g.damage(to, amount, 0);
                    }
                }
                if (c != null && c.side(from) >= 0 && c.side(to) >= 0 && amount > 0) {
                    c.roundStole[c.side(to)] += amount;
                }
                if (c != null && c.stolen != null && c.side(from) >= 0 && c.side(to) >= 0) {
                    c.stolen[c.side(from)] -= amount; // moved with the other strike's steal (CombatTask STOLEN)
                    c.stolen[c.side(to)] += amount;
                } else {
                    f.counters -= amount;
                    gain(g, to, amount);
                    if (!g.isVampire(from) && f.counters <= 0 && f.zone == Zone.READY) {
                        g.burnAtNoLife(from);
                    }
                }
            }
            case "end_combat" -> {
                CombatState c = g.combat;
                if (c != null && g.action != null && env.get("this") instanceof Eval.CardRef ender && c.side(ender.iid()) >= 0) {
                    g.action.combatEnders.add(ender.iid()); // a strike ending combat, before the press step (Momentary Delay)
                }
                if (c != null) {
                    if (CombatTask.afterResolution(inv)) {
                        if (!(CombatTask.unlessDodged(inv) && Boolean.TRUE.equals(env.get("$dodged")))) {
                            c.endAfterResolution = true;
                        }
                    } else {
                        if (!c.ended) {
                            c.readyAtEnd.clear();
                            for (int m : c.minions) {
                                if (g.card(m).zone == Zone.READY) {
                                    c.readyAtEnd.add(m);
                                }
                            }
                        }
                        c.ended = true;
                        boolean abort = inv.args().size() > 0 && inv.args().get(0) != null && Eval.bool(g, inv.args().get(0), env);
                        c.aborted |= abort;
                        if (abort) {
                            c.abortReplaceable = inv.args().size() > 2 && inv.args().get(2) != null && Eval.bool(g, inv.args().get(2), env);
                        }
                    }
                }
            }
            case "dodge" -> {
                // resolved by the combat: the opposing strike's effects are not applied
            }
            case "maneuver" -> {
                g.combat.maneuverCard = env.get("self") instanceof Eval.CardRef r ? r.iid() : -1;
                int side = g.combat == null ? -1 : g.combat.side(thisMinion(env));
                if (side >= 0) {
                    maneuver(g, side);
                }
            }
            case "grant_optional_maneuver" -> {
                int m = cardArg(g, a.get(0), env);
                int n = intArg(g, a.get(1), env);
                CombatState c = g.combat;
                boolean nextRound = a.size() > 2 && a.get(2) != null && Eval.bool(g, a.get(2), env);
                boolean thisRound = a.size() > 3 && a.get(3) != null && Eval.bool(g, a.get(3), env);
                boolean longOnly = a.size() > 4 && a.get(4) != null && Eval.bool(g, a.get(4), env);
                boolean closeOnly = a.size() > 5 && a.get(5) != null && Eval.bool(g, a.get(5), env);
                if (closeOnly && c != null && c.side(m) >= 0) {
                    c.roundManeuvers[c.side(m)] += n; // this round, only to get to close range (Angel's Gift)
                    c.closeOnlyManeuvers[c.side(m)] += n;
                } else if (longOnly && c != null && c.side(m) >= 0) {
                    c.optionalManeuvers[c.side(m)] += n;
                    c.longOnlyManeuvers[c.side(m)] += n;
                } else if (longOnly && g.action != null) {
                    g.pendingManeuvers.add(new int[]{m, n, g.action.id, 0, 1}); // only to get to long range
                } else if (c != null && c.side(m) >= 0 && thisRound) {
                    // "1 optional maneuver during the first round of combat" (Antón de Concepción): this round only
                    c.roundManeuvers[c.side(m)] += n;
                } else if (c != null && c.side(m) >= 0 && nextRound) {
                    // "if another round of combat occurs, this minion gets an optional maneuver during that round" (Circle)
                    c.nextRoundManeuvers[c.side(m)] += n;
                } else if (c != null && c.side(m) >= 0) {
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
                    if (a.size() > 2 && a.get(2) != null && Eval.bool(g, a.get(2), env)) {
                        g.action.wakeOnly.put(m, ""); // no Discipline matches: blocks only
                    } else if (a.size() > 1 && a.get(1) != null) {
                        Object d = Eval.expr(g, a.get(1), env);
                        g.action.wakeOnly.put(m, d instanceof com.github.enerccio.vtes.cards.DisciplineLevel l
                                ? l.discipline().name() : String.valueOf(d));
                    }
                }
            }
            case "attempt_block" -> {
                ActionState action = g.action;
                int blocker = cardArg(g, a.get(0), env);
                // only ready minions attempt to block (Rulebook p. 25): a vampire in torpor "cannot block or play
                // reaction cards" (p. 34), unless a card says it may (none scripted yet)
                if (action != null && action.blocker < 0 && !action.ended && g.card(blocker).zone == Zone.READY) {
                    action.blocker = blocker;
                    action.blockDeclared = true;
                    ActionTask.payBlockCost(g, action);
                }
            }
            case "end_action" -> {
                if (g.action != null && !g.action.ended) {
                    g.action.failed = a.size() > 1 && a.get(1) != null && Eval.bool(g, a.get(1), env);
                    if (a.size() > 2 && a.get(2) != null && Eval.bool(g, a.get(2), env)) {
                        g.action.endAfterCombat = true; // ended by ActionTask once the combat is over
                    } else {
                        g.action.ended = true;
                        g.log("the action ends");
                    }
                }
            }
            case "press" -> press(g, g.combat.side(pressMinion(g, inv, env)));
            case "aim" -> {
                // the aim of the minion's strike this round (Target Vitals): its bonus comes if the strike deals damage
                CombatState c = g.combat;
                int m = cardArg(g, a.get(0), env);
                if (c != null && c.side(m) >= 0) {
                    c.aim[c.side(m)] += intArg(g, a.get(1), env);
                }
            }
            case "queue_combat" -> {
                // "queue a combat with the opposing minion" (Psyche! [CEL]): it begins after this one ends
                if (g.combat != null && (!g.combat.aborted || g.combat.abortReplaceable) && !g.combat.queued) {
                    g.combat.queued = true;
                    g.combat.aboutToEnd = true;
                    g.log("a combat is queued");
                }
            }
            case "about_to_end" -> {
                // "only usable if combat is about to end" (Hunting the Quarry [cel]): no "would end" effect after it
                if (g.combat != null) {
                    g.combat.aboutToEnd = true;
                }
            }
            case "new_round" -> {
                // "combat would end. Instead, start a new round" (Telepathic Tracking [AUS])
                if (g.combat != null && (!g.combat.aborted || g.combat.abortReplaceable)) {
                    g.combat.newRound = true;
                    g.combatsAfter.clear(); // a combat begun as this one ended doesn't happen (Blissful Agony [VAL], RTR 20020501)
                }
            }
            case "gain_votes" -> {
                // a vote source of the Methuselah's, named after the card that gives it (Ventrue Headquarters)
                if (g.referendum != null) {
                    int seat = seatArg(g, a.get(0), env);
                    g.referendum.extra.merge("extra:" + seat + ":" + source, intArg(g, a.get(1), env), Integer::sum);
                    if (a.size() > 2 && a.get(2) != null && Eval.bool(g, a.get(2), env)) {
                        g.referendum.cast.put("extra:" + seat + ":" + source, false); // "3 votes against" (Loyalist)
                    }
                }
            }
            case "loyal_votes" -> {
                // "this vampire gains 3 votes against the referendum" (Loyalist): its own votes, which it must now cast
                // against, at once if it hasn't cast them (LSJ 20031119)
                ReferendumState r = g.referendum;
                if (r != null) {
                    int v = cardArg(g, a.get(0), env);
                    r.loyal.merge(v, intArg(g, a.get(1), env), Integer::sum);
                    r.forced.put(v, false);
                    if (!r.abstained.contains(v)) {
                        r.cast.put("minion:" + v, false);
                    }
                    g.log(g.name(v) + " gains " + intArg(g, a.get(1), env) + " votes against, cast against");
                }
            }
            case "round_press" -> {
                if (g.combat != null && g.combat.step.equals("press")) {
                    // made during the press step itself (Trap's counter, burned as the step begins): the press is there now
                    if (!g.combat.pressContinue) {
                        g.combat.pressContinue = true;
                        g.combat.lastPress = -1;
                        g.log("the round has a press to continue combat");
                    }
                } else if (g.combat != null) {
                    g.combat.autoPress = true;
                }
            }
            case "lock_voters" -> {
                if (g.referendum != null) {
                    g.referendum.lockVoters = true;
                    g.referendum.lockExcept = a.size() > 0 && a.get(0) != null ? seatArg(g, a.get(0), env) : -1;
                }
            }
            case "torpor_at_mend" -> {
                if (g.combat != null) {
                    g.combat.forcedTorpor.add(cardArg(g, a.get(0), env));
                }
            }
            case "prevent_torpor" -> {
                // "to prevent that vampire from going to torpor (combat still ends, if any)" (Minor Boon)
                CombatState c = g.combat;
                int v = cardArg(g, a.get(0), env);
                if (c != null && c.torporCandidate == v && !c.spared.contains(v)) {
                    c.spared.add(v);
                    c.ended = true;
                }
            }
            case "persist_until_combat_ends" -> {
                // "will not go to torpor until combat ends but is still considered wounded" (Undead Persistence [for])
                CombatState c = g.combat;
                int v = cardArg(g, a.get(0), env);
                if (c != null && c.side(v) >= 0 && !c.persisting.contains(v)) {
                    c.persisting.add(v);
                    c.quietRounds = 0;
                    g.log(g.name(v) + " will not go to torpor until combat ends");
                }
            }
            case "set_counters" -> {
                int card = cardArg(g, a.get(0), env);
                if (a.size() > 2 && a.get(2) != null) {
                    g.card(card).kinds.put(String.valueOf(Eval.expr(g, a.get(2), env)), Math.max(0, intArg(g, a.get(1), env)));
                } else {
                    g.card(card).counters = Math.max(0, intArg(g, a.get(1), env));
                }
            }
            case "mandatory_press" -> {
                // "1 mandatory press to continue combat": used now, unless combat goes on anyway (Conquer the Beast [ani])
                CombatState c = g.combat;
                int m = cardArg(g, a.get(0), env);
                int side = c == null ? -1 : c.side(m);
                if (side >= 0 && !c.pressContinue && !c.noPress[side] && g.card(m).zone == Zone.READY) {
                    press(g, side);
                }
            }
            case "forced_press" -> {
                CombatState c = g.combat;
                int m = cardArg(g, a.get(0), env);
                if (c != null && c.side(m) >= 0) {
                    c.forcedPress[c.side(m)] = true;
                }
            }
            case "enter_combat" -> {
                // "enter combat with X" (Deep Song [ANI]: the target is the acting minion in that combat, so it goes first)
                int m = cardArg(g, a.get(0), env);
                int other = cardArg(g, a.get(1), env);
                int acting = a.size() > 2 && a.get(2) != null ? cardArg(g, a.get(2), env) : m;
                if (Statics.cannotFight(g, m, other)) {
                    return; // Heaven's Gate (ANK 20220429)
                }
                if (g.card(m).zone == Zone.READY && g.card(other).zone == Zone.READY) {
                    if (g.combat == null && g.action != null && g.action.continueUnblocked) {
                        // a new combat after the block's (Fast Reaction): continuing as if unblocked is lost (LSJ 19980109)
                        CombatTask.dropAfterCombat(g);
                    } else if (g.combat == null && g.action != null) {
                        // begun as a combat ends (Haven Hunting): the other effects due then are lost too
                        CombatTask.dropPendingAfterCombat(g);
                    }
                    int[] pair = acting == other ? new int[] {other, m} : new int[] {m, other};
                    if (g.combat == null && g.action != null && g.action.beforeBlockResolution && g.action.noCombat) {
                        // in place of the block's combat (a slave's): it begins as the block resolves
                        g.action.blockCombat = pair;
                    } else if (g.combat != null) {
                        // begun during a combat (Blissful Agony [VAL]: "combat ends ... enters combat with that minion"):
                        // it starts once that combat is over
                        g.combatsAfter.add(pair);
                    } else {
                        g.push(new CombatTask(pair[0], pair[1]));
                    }
                }
            }
            case "next_influence_transfers" -> {
                int p = seatArg(g, a.get(0), env);
                g.player(p).transferBonus += intArg(g, a.get(1), env);
            }
            case "move_to_uncontrolled" -> {
                // to the last permanent controller's uncontrolled region (Banishment, ANK 20200408-2), an ash heap's
                // card to its owner's; its cards and counters stay, out of play, their effects paused (PIB 20140122)
                int v = cardArg(g, a.get(0), env);
                CardInstance c = g.card(v);
                // "breaking any temporary control effects" (Lay Low, RTR 20000501): under temporary control, the seat
                // it would go back to
                int to = c.zone == Zone.ASH_HEAP ? c.owner : c.controlReturnsTo >= 0 ? c.controlReturnsTo : g.controller(v);
                c.controlReturnsTo = -1;
                java.util.Set<Integer> saw = g.seeing(v);
                g.move(v, Zone.UNCONTROLLED, to);
                saw.addAll(g.seeing(v));
                String where = " goes to " + g.seatName(to) + "'s uncontrolled region";
                g.log(saw, g.name(v) + where, "a card" + where);
            }
            case "continue_as_unblocked" -> {
                if (g.action != null && g.action.blocked) {
                    int m = cardArg(g, a.get(0), env);
                    g.action.continueUnblocked = true;
                    // the stealth applies even if not yet needed: it is part of the action now
                    g.modifiers.add(new Modifier(Modifier.Stat.STEALTH, m, intArg(g, a.get(1), env), g.action.id, source, false));
                }
            }
            case "link" -> g.card(cardArg(g, a.get(0), env)).linked = seatArg(g, a.get(1), env);
            case "take_over_action" -> {
                // "unlock the acting minion and lock this vampire instead. The action continues with this vampire as the
                // acting minion": the same action, its modifiers kept (RTR 19951110)
                if (g.action != null) {
                    int old = g.action.acting;
                    int m = cardArg(g, a.get(0), env);
                    g.unlock(old);
                    g.lock(m);
                    g.action.acting = m;
                    // the modifiers played on the action go with it, the masked vampire's own bonuses don't (they are
                    // its statics)
                    int id = g.action.id;
                    g.modifiers.replaceAll(x -> x.action() == id && x.minion() == old
                            ? new Modifier(x.stat(), m, x.amount(), x.action(), x.source(), x.limited(), x.maxTargetPool()) : x);
                    g.log(g.name(m) + " takes over the action from " + g.name(old));
                }
            }
            case "treated_as_ally" -> {
                // "treated as a mortal ally for the duration of the action": its blood is its life (ENGINE-CONV-010)
                if (g.action != null) {
                    int m = cardArg(g, a.get(0), env);
                    g.card(m).asAllyAction = g.action.id;
                    g.log(g.name(m) + " is treated as a mortal ally for the action");
                }
            }
            case "mark_player" -> g.card(cardArg(g, a.get(0), env)).markedSeat = seatArg(g, a.get(1), env);
            case "mark_targets" -> {
                if (g.action != null) {
                    g.card(cardArg(g, a.get(0), env)).markedSeats = ActionTask.directedSeats(g, g.action);
                }
            }
            case "bleed_payer" -> {
                if (g.action != null) {
                    g.action.bleedPayer = seatArg(g, a.get(0), env);
                    g.action.bleedPayerCard = a.size() > 1 && a.get(1) != null ? cardArg(g, a.get(1), env) : -1;
                    g.action.boon = true;
                }
            }
            case "mark" -> {
                CardInstance c = g.card(cardArg(g, a.get(0), env));
                c.marked = cardArg(g, a.get(1), env);
                c.markedIncarnation = g.card(c.marked).incarnation;
            }
            case "use_shared_this_turn" -> g.uses.add(Abilities.sharedTurnKey(g, cardArg(g, a.get(0), env),
                    String.valueOf(Eval.expr(g, a.get(1), env))));
            case "look_at" -> {
                // the card is known to that Methuselah while it stays where it was seen (PlayerView.card)
                int c = cardArg(g, a.get(1), env);
                int seat = seatArg(g, a.get(0), env);
                g.look(seat, List.of(c));
                g.log(java.util.Set.of(seat), g.seatName(seat) + " looks at a card (" + g.name(c) + ")", g.seatName(seat) + " looks at a card");
            }
            case "imprint" -> {
                // the clan and sect as they are now, copied once (LSJ 20070707; ENGINE-CONV-013)
                int card = cardArg(g, a.get(0), env);
                int m = cardArg(g, a.get(1), env);
                List<String> clans = g.clans(m);
                g.card(card).imprintClan = clans.isEmpty() ? null : clans.getFirst();
                if (!(a.size() > 2 && a.get(2) != null && Eval.bool(g, a.get(2), env))) {
                    g.card(card).imprintSect = g.sect(m);
                }
            }
            case "replace_after_combat" -> {
                int c = cardArg(g, a.get(0), env);
                g.delayed.add(new Game.Delayed(g.card(c).owner, "combat_ends", g.card(c).owner, c, -1));
            }
            case "imprint_sect" -> g.card(cardArg(g, a.get(0), env)).imprintSect = String.valueOf(Eval.expr(g, a.get(1), env));
            case "choose_clan" -> {
                if (a.size() > 1 && a.get(1) != null && g.isVampire(cardArg(g, a.get(0), env))) {
                    int v = cardArg(g, a.get(0), env);
                    g.card(v).imprintClan = String.valueOf(Eval.expr(g, a.get(1), env));
                    g.log(g.name(v) + " is now " + g.card(v).imprintClan);
                } else if (a.size() > 1 && a.get(1) != null) {
                    int card = cardArg(g, a.get(0), env);
                    g.card(card).imprintClan = String.valueOf(Eval.expr(g, a.get(1), env));
                    g.log(g.name(card) + ": " + g.card(card).imprintClan);
                } else {
                    g.push(new Rearrange.ChooseClan(cardArg(g, a.get(0), env),
                            a.size() > 2 && a.get(2) != null && Eval.bool(g, a.get(2), env)));
                }
            }
            case "cancel_blood_hunt" -> g.bloodHuntCancelled = true;
            case "gain_edge" -> g.giveEdge(seatArg(g, a.get(0), env));
            case "look_at_hand" -> {
                int seat = seatArg(g, a.get(0), env);
                int other = seatArg(g, a.get(1), env);
                List<Integer> hand = g.players.get(other).cards(Zone.HAND);
                g.look(seat, hand);
                String line = g.seatName(seat) + " looks at " + g.seatName(other) + "'s hand";
                g.log(java.util.Set.of(seat), line + ": " + (hand.isEmpty() ? "no cards" : String.join(", ", hand.stream().map(g::name).toList())), line);
            }
            case "raise_inferior_discipline" -> g.push(new Rearrange.Raise(cardArg(g, a.get(0), env)));
            case "gain_discipline_level" -> g.push(new Rearrange.Raise(cardArg(g, a.get(0), env), true));
            case "gain_discipline_of_victim" -> {
                // "this vampire may gain one level of a Discipline the victim had" (Cloak of Blood): read now, before
                // the diablerie burns the victim
                int victim = cardArg(g, a.get(1), env);
                java.util.Set<com.github.enerccio.vtes.cards.Discipline> had = new java.util.HashSet<>();
                for (com.github.enerccio.vtes.cards.Discipline d : com.github.enerccio.vtes.cards.Discipline.values()) {
                    if (g.has(victim, new DisciplineLevel(d, false))) {
                        had.add(d);
                    }
                }
                g.push(new Rearrange.Raise(cardArg(g, a.get(0), env), had));
            }
            case "gain_superior_discipline_of" -> g.push(new Rearrange.Raise(cardArg(g, a.get(0), env), seatArg(g, a.get(1), env)));
            case "rearrange" -> g.push(new Rearrange(cardArg(g, a.get(0), env), cardArg(g, a.get(1), env)));
            case "grant_optional_press" -> {
                CombatState c = g.combat;
                int m = cardArg(g, a.get(0), env);
                if (c == null && g.action != null) {
                    // before a combat the effect starts (Fast Reaction [AUS]: "with an optional press"): for the
                    // action's next combat, its first round (an optional press lasts its round, G00096)
                    g.pendingManeuvers.add(new int[]{m, intArg(g, a.get(1), env), g.action.id, 1});
                    break;
                }
                if (c == null || c.side(m) < 0) {
                    break; // the combat it was granted for is over already (it ended as it began): nothing to grant
                }
                if (c.cancelledManeuverCard >= 0 && env.get("self") instanceof Eval.CardRef sr2 && sr2.iid() == c.cancelledManeuverCard
                        && c.maneuverCancelRound == c.round) {
                    break; // "maneuver with 1 optional press", the maneuver cancelled: no press (Rigor Mortis [THN], ANK 20230114)
                }
                c.optionalPresses[c.side(m)] += intArg(g, a.get(1), env);
                if (a.size() > 2 && a.get(2) != null && Eval.bool(g, a.get(2), env)) {
                    c.optionalContinueOnly[c.side(m)] += intArg(g, a.get(1), env); // "only usable to continue combat"
                }
                if (a.size() > 3 && a.get(3) != null && Eval.bool(g, a.get(3), env)) {
                    c.optionalEndOnly[c.side(m)] += intArg(g, a.get(1), env); // "only usable to end combat"
                }
            }
            case "prevent" -> {
                CombatState c = g.combat;
                int side = ((Eval.DamageRef) Eval.expr(g, a.get(0), env)).side();
                int asked = amount(g, a.get(1), env);
                // "if this equipment prevents damage in combat, it can prevent 1 additional point" (Blood Tempering)
                if (env.get("self") instanceof Eval.CardRef eq && eq.iid() >= 0 && CardRegistry.is(g.program(eq.iid()), CardType.EQUIPMENT)) {
                    for (Statics.Effect e : Statics.of(g, "prevention_bonus")) {
                        if (e.minion() == eq.iid()) {
                            asked += e.amount();
                        }
                    }
                }
                // what no card can prevent stays (Weather Control's)
                int amount = Math.min(asked,
                        Math.max(0, c.normal[side] + c.aggravated[side] - c.unpreventable[side]));
                // prevention may take the aggravated damage before the normal (p. 32)
                int agg = Math.min(c.aggravated[side], amount);
                c.aggravated[side] -= agg;
                int norm = Math.min(c.normal[side], amount - agg);
                c.normal[side] -= norm;
                // what prevented it: a card requiring Fortitude, or anything else (Poker)
                if (env.get("self") instanceof Eval.CardRef src && src.iid() >= 0 && !g.isMinion(src.iid())
                        && CombatTask.requiresFortitude(g.program(src.iid()), Math.max(0, g.card(src.iid()).mode))) {
                    c.forPrevented[side] += agg + norm;
                } else {
                    c.otherPrevented[side] += agg + norm;
                }
                g.log(g.name(c.minions[side]) + " prevents " + amount + " damage");
            }
            case "mend_for" -> {
                CombatState c = g.combat;
                int side = ((Eval.DamageRef) Eval.expr(g, a.get(0), env)).side();
                c.mendCredit[side] += amount(g, a.get(1), env);
            }
            case "coerce_votes" -> g.push(new Rearrange.Coerce(cardArg(g, a.get(0), env), amount(g, a.get(1), env),
                    a.size() > 2 && a.get(2) != null && Eval.bool(g, a.get(2), env),
                    a.size() > 3 && a.get(3) != null && Eval.bool(g, a.get(3), env),
                    a.size() > 4 && a.get(4) != null ? String.valueOf(Eval.expr(g, a.get(4), env)) : null,
                    a.size() > 5 && a.get(5) != null && Eval.bool(g, a.get(5), env),
                    a.size() > 6 && a.get(6) != null && Eval.bool(g, a.get(6), env),
                    a.size() > 7 && a.get(7) != null ? String.valueOf(Eval.expr(g, a.get(7), env)) : null)
                    .only(a.size() > 8 && a.get(8) != null ? cardArg(g, a.get(8), env) : -1));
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
            case "conditional_bleed" -> {
                if (g.action == null) {
                    throw new IllegalStateException("conditional_bleed outside an action");
                }
                Ir.Expr who = a.size() > 2 ? a.get(2) : null;
                // with no minion named: the acting minion's bleed
                int minion = who != null ? cardArg(g, who, env) : g.action.acting;
                boolean limited = Boolean.TRUE.equals(env.get("$limited"));
                g.modifiers.add(new Modifier(Modifier.Stat.BLEED, minion, intArg(g, a.get(0), env), g.action.id, source,
                        limited, intArg(g, a.get(1), env)));
            }
            case "transfers" -> {
                // "+1 transfer" from an effect: for the influence phase under way (Ennoia's Theater)
                PlayerState p = g.player(seatArg(g, a.get(0), env));
                p.transfers = Math.max(0, p.transfers + intArg(g, a.get(1), env));
            }
            case "bleed", "stealth", "intercept", "votes" -> {
                if (g.action == null) {
                    throw new IllegalStateException(inv.primitive().name() + " outside an action");
                }
                Modifier.Stat stat = Modifier.Stat.valueOf(inv.primitive().name().toUpperCase(java.util.Locale.ROOT));
                Ir.Expr who = a.get(0);
                // with no minion named: the one that plays it, else (a location's ability) the acting minion; a bleed is
                // always the acting minion's, so a reaction's "reduce the bleed by 1" (Folderol, Ecstasy) changes it
                int minion = who != null ? cardArg(g, who, env)
                        : stat != Modifier.Stat.BLEED && env.get("this") instanceof Eval.CardRef t ? t.iid() : g.action.acting;
                boolean limited = stat == Modifier.Stat.BLEED && Boolean.TRUE.equals(env.get("$limited"));
                g.modifiers.add(new Modifier(stat, minion, intArg(g, a.get(1), env), g.action.id, source, limited));
            }
            case "draw" -> {
                int p = seatArg(g, a.get(0), env);
                for (int i = intArg(g, a.get(1), env); i > 0 && !g.player(p).zone(Zone.LIBRARY).isEmpty(); i--) {
                    g.draw(p);
                }
            }
            case "draw_up" -> {
                int p = seatArg(g, a.get(0), env);
                // each card drawn up replaces one, so Infernal Pursuit [CEL] adds its card to each (Nicomedes, ANK 20180925-1)
                if (Statics.of(g, "draw_extra_on_replace").stream().anyMatch(e -> e.player() == p)) {
                    g.push(new HandTask(p));
                    return;
                }
                while (g.player(p).zone(Zone.HAND).size() < g.handWanted(p) && !g.player(p).zone(Zone.LIBRARY).isEmpty()) {
                    g.draw(p);
                }
            }
            case "discard_down" -> g.push(new HandTask(seatArg(g, a.get(0), env)));
            case "discard" -> {
                int c = cardArg(g, a.get(0), env);
                int holder = g.card(c).zoneSeat;
                boolean replace = a.size() < 2 || a.get(1) == null || Eval.bool(g, a.get(1), env);
                boolean later = a.size() > 2 && a.get(2) != null && Eval.bool(g, a.get(2), env);
                g.log(g.seatName(holder) + " discards " + g.name(c));
                g.move(c, Zone.ASH_HEAP, g.card(c).owner);
                if (later) {
                    // "not replaced until the discarding Methuselah's next master phase" (Nightmares upon Nightmares)
                    g.delayed.add(new Game.Delayed(holder, "master_phase", holder, c, -1));
                } else if (replace) {
                    g.replace(holder, c, -1, null, env);
                }
            }
            case "replace_gain" -> {
                if (g.wouldGain >= 0) {
                    int n = a.size() > 0 && a.get(0) != null ? intArg(g, a.get(0), env) : g.wouldGainAmount;
                    g.gainCut = Math.min(g.wouldGainAmount, g.gainCut + Math.max(0, n));
                    g.log(g.name(g.wouldGain) + "'s gain of " + g.wouldGainAmount + " blood is replaced" + (g.gainCut < g.wouldGainAmount
                            ? " in part (" + g.gainCut + ")" : ""));
                }
            }
            case "cancel_tagged_effects" -> {
                int m = cardArg(g, a.get(0), env);
                String tag = String.valueOf(Eval.expr(g, a.get(1), env)).replace("#", "");
                Eval.CardRef ref = new Eval.CardRef(m);
                boolean removed = g.lasting.removeIf(l -> l.source() >= 0 && g.program(l.source()).tags().contains(tag)
                        && !ref.equals(l.env().get("this")) && l.env().entrySet().stream()
                        .anyMatch(en -> !en.getKey().equals("this") && !en.getKey().equals("self") && ref.equals(en.getValue())));
                if (removed) {
                    g.log("the effects of " + tag + " cards on " + g.name(m) + " are cancelled");
                }
            }
            case "remove_random_from_game" -> {
                List<Integer> cards = new java.util.ArrayList<>(Choices.zoneCards(g, Eval.expr(g, a.get(0), env)));
                if (a.size() > 2 && a.get(2) != null && Eval.bool(g, a.get(2), env)) {
                    cards.removeIf(c -> g.program(c).traits().crypt());
                }
                for (int i = intArg(g, a.get(1), env); i > 0 && !cards.isEmpty(); i--) {
                    int c = cards.remove(g.rng.nextInt(cards.size()));
                    g.log(g.name(c) + " is removed from the game at random");
                    g.removeFromGame(c);
                }
            }
            case "discard_random" -> {
                // "discard one card at random from his or her hand (and draw back up to his or her hand size afterward)"
                List<Integer> cards = new java.util.ArrayList<>(Choices.zoneCards(g, Eval.expr(g, a.get(0), env)));
                // "those cards are not replaced until after this action" (Truth of Blood)
                boolean afterAction = a.size() > 2 && a.get(2) != null && Eval.bool(g, a.get(2), env) && g.action != null;
                // "discard 1 card at random and draw its replacement from ..." (Lady Constancia): the effect draws it
                boolean noReplacement = a.size() > 3 && a.get(3) != null && Eval.bool(g, a.get(3), env);
                for (int i = intArg(g, a.get(1), env); i > 0 && !cards.isEmpty(); i--) {
                    int c = cards.remove(g.rng.nextInt(cards.size()));
                    int holder = g.areaSeat(g.card(c));
                    g.log(g.seatName(holder) + " discards " + g.name(c) + " at random");
                    g.move(c, Zone.ASH_HEAP, g.card(c).owner);
                    if (noReplacement) {
                        continue;
                    }
                    if (afterAction) {
                        g.delayed.add(new Game.Delayed(holder, "after_action", g.action.id, c, -1));
                    } else {
                        g.replace(holder, c, -1, null, env);
                    }
                }
            }
            case "treat_as_normal" -> {
                // "treat 1 aggravated damage inflicted on him as normal damage" (Merrill Molitor)
                CombatState c = g.combat;
                int side = ((Eval.DamageRef) Eval.expr(g, a.get(0), env)).side();
                int n = Math.min(c.aggravated[side], amount(g, a.get(1), env));
                c.aggravated[side] -= n;
                c.normal[side] += n;
                g.log(g.name(c.minions[side]) + " treats " + n + " aggravated damage as normal");
            }
            case "burn_random" -> {
                List<Integer> cards = new java.util.ArrayList<>(Choices.zoneCards(g, Eval.expr(g, a.get(0), env)));
                for (int i = intArg(g, a.get(1), env); i > 0 && !cards.isEmpty(); i--) {
                    int c = cards.remove(g.rng.nextInt(cards.size()));
                    g.log(g.name(c) + " is burned at random");
                    g.burn(c);
                }
            }
            case "move_to_hand" -> {
                int c = cardArg(g, a.get(0), env);
                int to = a.size() > 1 && a.get(1) != null ? ((Eval.Meth) Eval.expr(g, a.get(1), env)).seat() : g.card(c).owner;
                g.move(c, Zone.HAND, to);
            }
            case "move_to_library" -> {
                // the owner's library (RTR 19970425, LSJ 20060921): on top, or at the bottom
                int c = cardArg(g, a.get(0), env);
                int owner = g.card(c).owner;
                g.move(c, Zone.LIBRARY, owner);
                if (a.size() < 2 || a.get(1) == null || !Eval.bool(g, a.get(1), env)) {
                    List<Integer> lib = g.player(owner).zone(Zone.LIBRARY);
                    lib.remove(Integer.valueOf(c));
                    lib.addFirst(c);
                }
            }
            case "change_votes" -> g.push(new Rearrange.ChangeVotes(you, cardArg(g, a.get(0), env),
                    a.size() > 1 && a.get(1) != null && Eval.bool(g, a.get(1), env)));
            case "lose_victory_point" -> {
                PlayerState p = g.player(seatArg(g, a.get(0), env));
                p.vp = p.vp.plus(new Vp(-1, 1));
                g.log(p.name() + " loses 1 victory point, now " + p.vp);
            }
            case "crypt_showdown" -> {
                // "each Methuselah reveals the top card of his or her crypt" (Petra Resonance)
                Map<Integer, Integer> cost = new java.util.LinkedHashMap<>();
                for (int s : g.alive()) {
                    List<Integer> crypt = g.player(s).zone(Zone.CRYPT);
                    if (!crypt.isEmpty()) {
                        int top = crypt.getFirst();
                        Integer cap = g.program(top).traits().capacity();
                        cost.put(s, cap == null ? 0 : cap);
                        g.log(g.seatName(s) + " reveals " + g.name(top) + " (" + cost.get(s) + ")");
                    }
                }
                if (!cost.isEmpty()) {
                    int hi = java.util.Collections.max(cost.values());
                    int lo = java.util.Collections.min(cost.values());
                    long his = cost.values().stream().filter(x -> x == hi).count();
                    long los = cost.values().stream().filter(x -> x == lo).count();
                    if (his > 1 || los > 1) {
                        Map<Integer, Integer> burns = new java.util.LinkedHashMap<>();
                        g.alive().forEach(s -> burns.put(s, 1));
                        g.log("a tie: every Methuselah burns 1 pool");
                        g.burnPool(burns);
                    } else {
                        int high = cost.entrySet().stream().filter(x -> x.getValue() == hi).findFirst().orElseThrow().getKey();
                        int low = cost.entrySet().stream().filter(x -> x.getValue() == lo).findFirst().orElseThrow().getKey();
                        int amount = Math.min(amount(g, a.get(0), env), Math.max(0, g.player(low).pool));
                        g.burnPool(low, amount, cause(g, source));
                        g.gainPool(high, amount, cause(g, source));
                    }
                }
                for (int s : g.alive()) {
                    g.rng.shuffle(g.player(s).zone(Zone.CRYPT));
                }
            }
            case "merge_from_crypt" -> g.mergeFromCrypt(cardArg(g, a.get(0), env), a.size() > 1 && a.get(1) != null && Eval.bool(g, a.get(1), env));
            case "lose_title" -> g.yieldTitle(cardArg(g, a.get(0), env));
            case "move_to_crypt" -> {
                // the top of its owner's crypt (Gaspare Giovanni: a vampire from the ash heap)
                int c = cardArg(g, a.get(0), env);
                int owner = g.card(c).owner;
                if (!g.program(c).traits().crypt()) {
                    // a library card that became a vampire is burned instead (G00054, LSJ 20041201-2; G00002)
                    g.log(g.name(c) + " is a library card: it is burned instead of going to the crypt");
                    g.burn(c);
                    break;
                }
                // the cards on it are burned (Memory's Fading Glimpse, SFC 19960919)
                int other = g.card(c).merged;
                for (int on : List.copyOf(g.card(c).attached)) {
                    if (on != other) {
                        g.burn(on);
                    }
                }
                // a merged vampire: both cards go, separate vampire cards again, the advanced one nearer the bottom
                // (LSJ 20030422)
                java.util.Set<Integer> saw = g.seeing(c);
                List<Integer> cards = new java.util.ArrayList<>(List.of(c));
                if (other >= 0) {
                    cards.add(other);
                    cards.sort(java.util.Comparator.comparing(x -> g.registry.get(g.card(x).cardId).traits().advanced()));
                }
                boolean bottom = a.size() > 1 && a.get(1) != null && Eval.bool(g, a.get(1), env);
                for (int x : bottom ? cards : cards.reversed()) {
                    int o = g.card(x).owner;
                    g.move(x, Zone.CRYPT, o);
                    List<Integer> crypt = g.player(o).zone(Zone.CRYPT);
                    crypt.remove(Integer.valueOf(x));
                    if (bottom) {
                        crypt.addLast(x); // Memory's Fading Glimpse: "to the bottom of his or her crypt"
                    } else {
                        crypt.addFirst(x);
                    }
                    String where = " goes to the " + (bottom ? "bottom" : "top") + " of " + g.seatName(o) + "'s crypt";
                    g.log(saw, g.name(x) + where, "a card" + where);
                }
            }
            case "move_to_ash_heap" -> {
                int c = cardArg(g, a.get(0), env);
                g.move(c, Zone.ASH_HEAP, g.card(c).owner);
            }
            case "reveal" -> {
                // every Methuselah knows the card while it stays where it was shown (Maabara's stored card, ANK 20200523)
                int c = cardArg(g, a.get(0), env);
                for (int seat = 0; seat < g.players().size(); seat++) {
                    g.look(seat, c);
                }
                g.log(g.seatName(you) + " reveals " + g.name(c));
            }
            case "add_counters" -> {
                CardInstance c = g.card(cardArg(g, a.get(0), env));
                int n = amount(g, a.get(1), env);
                if (a.size() > 2 && a.get(2) != null) {
                    String kind = String.valueOf(Eval.expr(g, a.get(2), env));
                    c.kinds.merge(kindKey(g, a, env), n, (x, y) -> Math.min(MOST, x + y));
                    g.log(g.name(c.iid) + " gets " + n + " " + kind + " counter" + (n == 1 ? "" : "s")
                            + (a.size() > 3 && a.get(3) != null ? " of " + g.seatName(seatArg(g, a.get(3), env)) : ""));
                } else {
                    c.counters = Math.min(MOST, c.counters + n);
                }
                g.handsDirty = true;
            }
            case "remove_counters" -> {
                CardInstance c = g.card(cardArg(g, a.get(0), env));
                int n = amount(g, a.get(1), env);
                if (a.size() > 2 && a.get(2) != null) {
                    String kind = kindKey(g, a, env);
                    if (kind.startsWith("corruption@") && g.action != null && c.kinds.getOrDefault(kind, 0) > 0) {
                        g.action.corruptionBurned.add(Integer.parseInt(kind.substring(11))); // Rise of the Fallen
                    }
                    int left = c.kinds.getOrDefault(kind, 0) - n;
                    if (left > 0) {
                        c.kinds.put(kind, left);
                    } else {
                        c.kinds.remove(kind);
                    }
                } else {
                    c.counters -= Math.min(c.counters, n);
                }
                g.handsDirty = true;
            }
            case "store" -> {
                int c = cardArg(g, a.get(0), env);
                int holder = cardArg(g, a.get(1), env);
                if (g.isMinion(c) && (g.card(c).zone == Zone.READY || g.card(c).zone == Zone.TORPOR)) {
                    g.card(c).storedFrom = g.card(c).zone; // a minion put out of play on a card (Descent into Darkness)
                    // "breaking any temporary control effects": the vampire and the card go to its permanent controller
                    // (LSJ 20040526)
                    CardInstance ci = g.card(c);
                    if (ci.controlReturnsTo >= 0) {
                        int perm = ci.controlReturnsTo;
                        ci.controlReturnsTo = -1;
                        CardInstance h = g.card(holder);
                        if (h.zone == Zone.IN_PLAY && h.zoneSeat != perm) {
                            g.player(h.zoneSeat).zone(Zone.IN_PLAY).remove(Integer.valueOf(holder));
                            g.player(perm).zone(Zone.IN_PLAY).add(holder);
                            h.zoneSeat = perm;
                        }
                        g.player(ci.zoneSeat).zone(ci.zone).remove(Integer.valueOf(c));
                        g.player(perm).zone(ci.zone).add(c);
                        ci.zoneSeat = perm;
                        g.log("temporary control of " + g.name(c) + " ends");
                    }
                }
                g.store(c, holder);
                if (a.size() > 2 && a.get(2) != null) {
                    g.card(c).playableBy = cardArg(g, a.get(2), env); // "this vampire can play it as if from your hand"
                }
                if (a.size() > 3 && a.get(3) != null) {
                    // "a vampire you control can burn this card to play the card on it as if from your hand and as if
                    // they had basic Melpominee" (Persistent Echo)
                    g.card(c).storedForSeat = seatArg(g, a.get(3), env);
                    g.card(c).storedAsIf = a.size() > 4 && a.get(4) != null ? (DisciplineLevel) Eval.expr(g, a.get(4), env) : null;
                }
                g.log(g.seatName(g.areaSeat(g.card(holder))) + " stores a card face down on " + g.name(holder));
            }
            case "spend_discard_phase_action" -> g.spendDiscardAction();
            case "release_replacement" -> {
                // "any 'Do not replace until' directive on that card is ended" (Black Hand Ritual)
                int c = cardArg(g, a.get(0), env);
                for (Game.Delayed d : List.copyOf(g.delayed)) {
                    if (d.card() == c) {
                        g.delayed.remove(d);
                        g.released.add(d);
                        g.log(g.name(c) + "'s delayed replacement is released");
                    }
                }
            }
            case "decline_block" -> {
                // "cannot attempt to block this action again" (Crocodile's Tongue)
                int p = seatArg(g, a.get(0), env);
                if (g.action != null && !g.action.passed.contains(p)) {
                    List<Integer> passed = new java.util.ArrayList<>(g.action.passed);
                    passed.add(p);
                    g.action.passed = List.copyOf(passed);
                }
            }
            case "return_from_storage" -> {
                int c = cardArg(g, a.get(0), env);
                CardInstance ci = g.card(c);
                if (ci.zone != Zone.STORED || ci.host < 0) {
                    break;
                }
                int holder = ci.host;
                int seat = g.controller(holder);
                ci.faceUp = true;
                Zone to = ci.storedFrom == null ? Zone.READY : ci.storedFrom;
                ci.storedFrom = null;
                // the same vampire, remembering what was applied to it, as a contested one (RTR 20000501, LSJ 20060908)
                g.move(c, to, seat);
                ci.locked = a.size() > 1 && a.get(1) != null && Eval.bool(g, a.get(1), env);
                for (int on : ci.attached) {
                    g.card(on).locked = false; // "all cards on the vampire come back unlocked" (LSJ 20060908)
                }
                g.log(g.name(c) + " returns to play" + (ci.locked ? ", locked" : ""));
                for (int on : List.copyOf(ci.attached)) {
                    g.checkContest(on); // back into a contest it left (LSJ 20080816)
                }
            }
            case "rearrange_equipment" -> {
                // "beginning with you and going clockwise once around the table" (Nod): pushed in reverse
                int p = seatArg(g, a.get(0), env);
                int n = g.players.size();
                for (int i = n - 1; i >= 0; i--) {
                    int s = g.around(p, i);
                    if (!g.player(s).ousted()) {
                        g.push(new Rearrange.Equipment(s));
                    }
                }
            }
            case "make_liaison" -> g.makeLiaison(cardArg(g, a.get(0), env));
            case "gain_discard_phase_action" -> {
                // more discard phase actions this discard phase (Powerbase: Los Angeles), only in the Methuselah's own
                int n = intArg(g, a.get(1), env);
                if (g.phase == Phase.DISCARD && g.turnPlayer == seatArg(g, a.get(0), env) && n > 0) {
                    if (g.discardActionUsed) {
                        g.discardActionUsed = false;
                        n--;
                    }
                    g.extraDiscardActions += n;
                }
            }
            case "bleed_fails" -> {
                // "the bleed burns no pool, is unsuccessful": the action still succeeds (Spying Mission [OBF])
                if (g.action != null) {
                    g.action.bleedFailed = true;
                    g.log("the bleed will be unsuccessful");
                }
            }
            case "block_without_combat" -> {
                if (g.action != null) {
                    g.action.noCombat = true;
                }
            }
            case "torpor_block" -> {
                if (g.action != null) {
                    g.action.torporBlock = true;
                }
            }
            case "bleed_reduce_cost" -> {
                // "minion cards that reduce the bleed or change its target cost 1 additional blood or life" (Suspension
                // of Disbelief [CHI]), for this action
                if (g.action != null) {
                    g.action.bleedReduceCost += intArg(g, a.get(0), env);
                }
            }
            case "bleed_cap" -> {
                // "if more than 1 pool is bled with this action, ignore the excess" (Cat Burglary, Night Moves)
                if (g.action != null) {
                    g.action.bleedCap = Math.min(g.action.bleedCap, intArg(g, a.get(0), env));
                }
            }
            case "lock_failed_blockers" -> {
                // only the attempts that fail after it is played (Faceless Night [OBF], ANK 20190509)
                if (g.action != null && !g.action.lockFailedBlockers) {
                    g.action.failedBlockers.clear();
                    g.action.lockFailedBlockers = true;
                }
            }
            case "diablerize" -> {
                // instead of going to torpor in combat, the victim is diablerized (Amaranth): the combat's torpor
                // candidate is taken by the diablerie at the mend step (CombatTask)
                CombatState c = g.combat;
                int victim = cardArg(g, a.get(0), env);
                if (c != null && c.torporCandidate == victim) {
                    c.diablerist = thisMinion(env);
                } else if (g.card(victim).zone == Zone.TORPOR && thisMinion(env) >= 0
                        && g.card(thisMinion(env)).zone == Zone.READY) {
                    // an action card's diablerie (Cloak of Blood, Warding the Beast [VAL]): a ready vampire on a vampire
                    // still in torpor (p. 34)
                    g.push(new Torpor.Diablerie(thisMinion(env), victim));
                }
            }
            case "become_ally" -> {
                // a master card that becomes a mortal ally in the ready region (Jake Washington), its life as counters
                int c = cardArg(g, a.get(0), env);
                CardInstance ci = g.card(c);
                boolean unique = a.size() > 4 && a.get(4) != null && Eval.bool(g, a.get(4), env);
                ci.mintedAlly = new CardInstance.MintedAlly(intArg(g, a.get(2), env), intArg(g, a.get(3), env), unique);
                // "a nameless, textless ghoul ally" (Absimiliard's Army): the card's own text doesn't apply
                ci.placeholder = a.size() > 5 && a.get(5) != null && Eval.bool(g, a.get(5), env);
                // "after that ally is burned, remove it from the game" (Absimiliard's Army); a mummy's or a wraith's card
                // goes to the ash heap (LSJ 20071014, PIB 20130128-2)
                ci.removedOnLeaving = a.size() > 6 && a.get(6) != null && Eval.bool(g, a.get(6), env);
                ci.counters = intArg(g, a.get(1), env);
                if (ci.zone != Zone.READY) {
                    // a card from another Methuselah's ash heap comes in under whoever brings it (Khazar's Diary)
                    g.enterReady(c, a.size() > 7 && a.get(7) != null ? seatArg(g, a.get(7), env) : g.controller(c));
                }
                g.log(g.name(c) + " becomes a mortal ally with " + ci.counters + " life");
            }
            case "move_blood" -> {
                CardInstance from = g.card(cardArg(g, a.get(0), env));
                int amount = Math.min(from.counters, amount(g, a.get(2), env));
                from.counters -= amount;
                gain(g, cardArg(g, a.get(1), env), amount);
            }
            case "distribute_blood" -> {
                int from = cardArg(g, a.get(0), env);
                Choices.ZoneRef z = (Choices.ZoneRef) Eval.expr(g, a.get(2), env);
                String clan = a.size() > 3 && a.get(3) != null ? (String) Eval.expr(g, a.get(3), env) : null;
                g.push(PointTask.distribute(you, from, amount(g, a.get(1), env), z, clan));
            }
            case "burn_controlled_blood" -> {
                int p = seatArg(g, a.get(0), env);
                int n = amount(g, a.get(1), env);
                if (n > 0) {
                    g.push(PointTask.burnControlled(p, n));
                }
            }
            case "burn_edge" -> {
                if (g.edge == seatArg(g, a.get(0), env)) {
                    g.edge = -1;
                    g.log("the Edge is burned");
                }
            }
            case "set_sect" -> {
                int v = cardArg(g, a.get(0), env);
                boolean was = "Anarch".equals(g.sect(v));
                g.card(v).sect = (String) Eval.expr(g, a.get(1), env);
                g.log(g.name(v) + " becomes " + g.card(v).sect);
                if (!was && "Anarch".equals(g.sect(v))) {
                    if (g.action != null) {
                        g.action.madeAnarch.add(v);
                    }
                    g.raise("becomes_anarch", -1, v, java.util.Map.of("vampire", new Eval.CardRef(v)));
                }
            }
            case "exempt" -> {
                PlayerState p = g.player(seatArg(g, a.get(0), env));
                List<Integer> ex = new java.util.ArrayList<>(p.exempt);
                ex.add(cardArg(g, a.get(1), env));
                p.exempt = List.copyOf(ex);
            }
            case "pass_control_counterclockwise" -> {
                // "control passes counter-clockwise until it is controlled by a Methuselah who controls a ready Sabbat
                // vampire (or is burned if there are none)" (The Admonitions): from the predator round to its controller
                int c = cardArg(g, a.get(0), env);
                String sect = String.valueOf(Eval.expr(g, a.get(1), env));
                CardInstance ci = g.card(c);
                int from = g.controller(c);
                int to = -1;
                for (int s = g.predator(from), n = 0; s >= 0 && n < g.players().size(); s = g.predator(s), n++) {
                    if (g.player(s).zone(Zone.READY).stream().anyMatch(v -> g.isVampire(v) && sect.equals(g.sect(v)))) {
                        to = s;
                        break;
                    }
                    if (s == from) {
                        break;
                    }
                }
                if (to < 0) {
                    g.burn(c);
                } else if (to != from && ci.zone != Zone.ON_CARD) {
                    g.player(ci.zoneSeat).zone(ci.zone).remove(Integer.valueOf(c));
                    g.player(to).zone(ci.zone).add(c);
                    ci.zoneSeat = to;
                    g.log(g.name(c) + " passes to " + g.seatName(to));
                }
            }
            case "take_control" -> {
                int c = cardArg(g, a.get(0), env);
                int p = seatArg(g, a.get(1), env);
                CardInstance ci = g.card(c);
                int keeper = g.controller(c);
                // "if an action to steal the minion with this card is successful, this minion is burned instead and the
                // acting minion takes 1 unpreventable damage" (Sound of a Breaking Oath)
                if (g.action != null && keeper != p && g.controller(g.action.acting) == p && Statics.has(g, "breaking_oath", c)) {
                    int acting = g.action.acting;
                    g.log(g.name(c) + " would be stolen: burned instead (Sound of a Breaking Oath)");
                    g.burn(c);
                    g.damage(acting, 1, 0);
                    break;
                }
                // "only usable when control of a vampire you control is about to change" (The Diamond Thunderbolt), and
                // "play when an action to steal a minion you control is successful" (Sound of a Breaking Oath [AUS][DOM])
                if (!env.containsKey("$keep_asked") && keeper != p && g.action != null && g.controller(g.action.acting) == p
                        && !KeepControl.oaths(g, keeper, c).isEmpty()) {
                    java.util.Map<String, Object> again = new java.util.HashMap<>(env);
                    again.put("$keep_asked", Boolean.TRUE);
                    g.push(new KeepControl(keeper, c, inv, java.util.Map.copyOf(again), source));
                    break;
                }
                if (!env.containsKey("$keep_asked") && keeper != p && g.isVampire(c) && KeepControl.card(g, keeper) >= 0) {
                    java.util.Map<String, Object> again = new java.util.HashMap<>(env);
                    again.put("$keep_asked", Boolean.TRUE);
                    g.push(new KeepControl(keeper, c, inv, java.util.Map.copyOf(again), source));
                    break;
                }
                // control of a card in play changes: it moves to that Methuselah's area, still in play
                if (ci.zone != Zone.ON_CARD) {
                    g.player(ci.zoneSeat).zone(ci.zone).remove(Integer.valueOf(c));
                    g.player(p).zone(ci.zone).add(c);
                }
                // temporary control (G00001): back to the previous controller as the turn ends (Puppet Master), at the
                // taker's next unlock phase (Malkavian Dementia), or at the end of the next action (Spirit Marionette)
                int until = -1;
                for (int k = 2; k <= 4; k++) {
                    if (a.size() > k && a.get(k) != null && Eval.bool(g, a.get(k), env)) {
                        until = k - 2;
                    }
                }
                // "until the end of your next turn" (Ayelea): the taker's next turn, not this one
                boolean nextTurn = a.size() > 6 && a.get(6) != null && Eval.bool(g, a.get(6), env);
                if (nextTurn) {
                    until = CardInstance.END_OF_NEXT_TURN;
                }
                // "until your next unlock phase" (Parmenides): that Methuselah's next unlock phase
                int unlockOf = a.size() > 7 && a.get(7) != null ? seatArg(g, a.get(7), env) : -1;
                if (unlockOf >= 0) {
                    until = CardInstance.UNLOCK_OF;
                }
                // "until the end of the minion phase" (Miguel Cordovera)
                if (a.size() > 8 && a.get(8) != null && Eval.bool(g, a.get(8), env)) {
                    until = CardInstance.END_OF_MINION_PHASE;
                }
                if (until >= 0 && ci.controlReturnsTo < 0) {
                    ci.controlReturnsTo = ci.zoneSeat;
                    ci.controlUntil = until;
                    ci.controlActionFrom = unlockOf >= 0 ? unlockOf : nextTurn ? g.turnNumber : g.nextActionId;
                    ci.mustBleedPrey = a.size() > 5 && a.get(5) != null && Eval.bool(g, a.get(5), env);
                }
                boolean moves = ci.zone == Zone.ON_CARD && until < 0 && g.controller(c) != p
                        && !g.registry().find(ci.cardId).map(q -> CardRegistry.is(q, CardType.MASTER)).orElse(false)
                        && !g.program(c).tags().contains("still_controlled");
                // a combatant taken by the opposing combatant's Methuselah: combat ends (G00108, LSJ 20020618)
                boolean endsCombat = g.combat != null && g.combat.side(c) >= 0
                        && g.controller(g.combat.opponent(c)) == p;
                ci.zoneSeat = p;
                g.log(g.seatName(p) + " takes control of " + g.name(c));
                if (endsCombat && !g.combat.ended) {
                    g.combat.ended = true;
                    g.log("combat ends: " + g.name(c) + " changed sides");
                }
                if (moves) {
                    // equipment, a retainer or a location on another Methuselah's minion: its new controller puts it on
                    // a minion of theirs (RTR 19960112); taken by its own controller it stays where it is (LSJ 19971002)
                    g.push(new PlaceTask(c, p));
                }
            }
            case "auction" -> {
                // an auction for control of the card (ENGINE-CONV-003), bidders from the first, clockwise
                int c = cardArg(g, a.get(0), env);
                int seller = a.size() > 2 && a.get(2) != null ? seatArg(g, a.get(2), env) : -1;
                int payTo = a.size() > 3 && a.get(3) != null ? seatArg(g, a.get(3), env) : -1;
                boolean topTwo = a.size() > 4 && a.get(4) != null && Eval.bool(g, a.get(4), env);
                int credit = a.size() > 5 && a.get(5) != null ? intArg(g, a.get(5), env) : 0;
                boolean half = a.size() > 6 && a.get(6) != null && Eval.bool(g, a.get(6), env);
                boolean extremis = a.size() > 7 && a.get(7) != null && Eval.bool(g, a.get(7), env);
                g.push(new AuctionTask(c, source, AuctionTask.clockwise(g, seatArg(g, a.get(1), env), seller), payTo, topTwo,
                        credit, half, extremis));
            }
            case "trade" -> g.push(new TradeTask(you, source));
            case "pool_for_votes" -> g.push(new PoolForVotesTask(g, you, source, intArg(g, a.get(0), env), intArg(g, a.get(1), env)));
            case "numbers_game" -> g.push(new NumbersTask(g, NumbersTask.Kind.GAME, you, source, intArg(g, a.get(0), env),
                    intArg(g, a.get(1), env)));
            case "rock_paper_scissors" -> g.push(new NumbersTask(g, you, source, seatArg(g, a.get(0), env), intArg(g, a.get(1), env),
                    a.size() > 2 && a.get(2) != null && Eval.bool(g, a.get(2), env)));
            case "swap_strike_order" -> g.combat.strikeOrderSwapped = true;
            case "rechoose_strike" -> g.combat.rechoose = g.combat.side(cardArg(g, a.get(0), env));
            case "mirror" -> {
                // Reality Mirror: the card chosen is playable now, in this step, as if from the hand
                CombatState cs = g.combat;
                if (cs != null) {
                    int m = cardArg(g, a.get(1), env);
                    g.mirror = new Game.Mirror(cardArg(g, a.get(0), env), m, cs.id, cs.round, cs.step,
                            a.size() > 2 && a.get(2) != null && Eval.bool(g, a.get(2), env));
                    g.log(g.name(m) + " may play " + g.name(cardArg(g, a.get(0), env)) + " from the ash heap");
                }
            }
            case "move_blood_from_card" -> {
                CardInstance from = g.card(cardArg(g, a.get(0), env));
                int n = Math.min(from.counters, amount(g, a.get(2), env));
                if (n > 0) {
                    from.counters -= n;
                    gain(g, cardArg(g, a.get(1), env), n);
                }
            }
            case "no_fortitude_prevention" -> {
                int side = g.combat.side(cardArg(g, a.get(0), env));
                if (side >= 0) {
                    g.combat.noFortitude[side] = true;
                    if (a.size() > 1 && a.get(1) != null && Eval.bool(g, a.get(1), env)) {
                        g.combat.noEquipmentPrevention[side] = true; // "nor by equipment" (Personal Scourge)
                    }
                }
            }
            case "torpor_instead_of_burn", "not_burned" -> g.burnAverted = true;
            case "lift_blood_curse" -> {
                g.bloodCurseLifted = true;
                g.log("the Blood Curse no longer prevents Assamites from committing diablerie");
            }
            // "This action is blocked with this vampire as the blocking minion instead" (Shilmulo Deception)
            case "swap_blocker" -> {
                int m = cardArg(g, a.get(0), env);
                g.log(g.name(m) + " is the blocking minion instead of " + g.name(g.action.blocker));
                g.action.blocker = m;
                if (!g.action.blocks.contains(m)) {
                    // it has blocked the action, and so has the one it replaced (Coterie Tactics, LSJ 20090309)
                    java.util.List<Integer> blocks = new java.util.ArrayList<>(g.action.blocks);
                    blocks.add(m);
                    g.action.blocks = java.util.List.copyOf(blocks);
                }
            }
            // "If an action card was used to perform the action, return it to its owner's hand" (Red Herring)
            case "return_action_card" -> {
                if (g.action != null && g.action.card >= 0) {
                    int c = g.action.card;
                    if (g.card(c).zone == Zone.ASH_HEAP || g.card(c).zone == Zone.SET_ASIDE) {
                        g.move(c, Zone.HAND, g.card(c).owner);
                        g.log(g.name(c) + " returns to its owner's hand");
                    }
                }
            }
            case "seize" -> g.seize(cardArg(g, a.get(0), env), cardArg(g, a.get(1), env));
            case "choose_discipline" -> g.push(new Rearrange.ChooseDiscipline(cardArg(g, a.get(0), env),
                    a.size() > 1 && a.get(1) != null ? intArg(g, a.get(1), env) : 1,
                    a.size() > 2 && a.get(2) != null ? cardArg(g, a.get(2), env) : -1,
                    a.size() > 3 && a.get(3) != null ? cardArg(g, a.get(3), env) : -1));
            case "guess_numbers" -> g.push(new NumbersTask(g, NumbersTask.Kind.PRANK, you, source, 0, intArg(g, a.get(0), env)));
            case "skip_turn" -> g.skipTurn = true;
            case "swap_seats" -> {
                // "you switch places with that Methuselah" (Dramatic Upheaval): their places in the seating order
                List<Integer> order = new java.util.ArrayList<>(g.seating());
                int x = seatArg(g, a.get(0), env);
                int y = seatArg(g, a.get(1), env);
                int i = order.indexOf(x);
                int j = order.indexOf(y);
                order.set(i, y);
                order.set(j, x);
                g.seating = List.copyOf(order);
                g.log(g.seatName(x) + " and " + g.seatName(y) + " switch places");
            }
            case "set_seating" -> {
                // "each Methuselah takes his or her new seat" (Kindred Restructure): by the positions chosen
                Eval.Alloc order = (Eval.Alloc) Eval.expr(g, a.get(0), env);
                List<Integer> seats = new java.util.ArrayList<>(g.seating());
                seats.sort(java.util.Comparator.comparingInt(s -> order.points().get(s)));
                g.seating = List.copyOf(seats);
                StringBuilder b = new StringBuilder("the new seating:");
                seats.forEach(s -> b.append(' ').append(g.seatName(s)));
                g.log(b.toString());
            }
            case "win_contest" -> {
                int seat = seatArg(g, a.get(0), env);
                String named = String.valueOf(Eval.expr(g, a.get(1), env));
                for (int x : List.copyOf(g.player(seat).zone(Zone.CONTESTED))) {
                    if (!g.name(x).equals(named)) {
                        continue;
                    }
                    boolean others = false;
                    for (int s = 0; s < g.players.size(); s++) {
                        for (int y : g.player(s).zone(Zone.CONTESTED)) {
                            others |= y != x && g.name(y).equals(named);
                        }
                    }
                    if (!others) {
                        g.endContest(x);
                    }
                }
            }
            case "yield_contests" -> {
                // "the chosen Methuselahs yield" (Praxis Solomon): each chosen copy still contested is burned
                for (int c : Choices.zoneCards(g, Eval.expr(g, a.get(0), env))) {
                    if (g.card(c).zone == Zone.CONTESTED) {
                        g.log(g.seatName(g.controller(c)) + " yields " + g.name(c));
                        g.burn(c);
                    }
                }
            }
            case "instead" -> g.insteadDone = true;
            case "fail_referendum" -> {
                // "to have the referendum fail" (Fakir al Sidi): polling stops, and it is resolved as failed
                if (g.referendum != null && !g.referendum.resolved) {
                    g.referendum.failed = true;
                    g.log("the referendum will fail");
                }
            }
            case "cancel_referendum" -> {
                // no votes are counted: it neither passes nor fails
                if (g.referendum != null && !g.referendum.resolved) {
                    g.referendum.cancelled = true;
                    g.log("the referendum is cancelled");
                    if (g.referendum.caller >= 0 && env.get("you") instanceof Eval.Meth canceller) {
                        g.raise("referendum_cancelled", -1, g.referendum.caller, Map.of("caller",
                                new Eval.CardRef(g.referendum.caller), "canceller", canceller));
                    }
                }
            }
            case "block_fails" -> {
                // the current block attempt fails: the action goes on as if it had not been attempted (back to state A)
                ActionState action = g.action;
                // or, before block resolution, the successful block itself (Psychomachia [dai]): the action continues
                if (action != null && action.blocker >= 0 && !action.resolved) {
                    action.blockFailed = true;
                }
            }
            case "choose_circle" -> {
                String circle = a.size() > 1 && a.get(1) != null ? Statics.circle(g, cardArg(g, a.get(1), env)) : null;
                if (circle != null) {
                    g.card(cardArg(g, a.get(0), env)).circle = circle;
                } else {
                    g.push(new Rearrange.ChooseCircle(cardArg(g, a.get(0), env)));
                }
            }
            case "set_city" -> g.card(cardArg(g, a.get(0), env)).city = (String) Eval.expr(g, a.get(1), env);
            case "reverse_turn_order" -> {
                g.reversed = !g.reversed;
                g.log("the direction of play is reversed");
            }
            case "set_oust_reward" -> {
                g.oustReward = intArg(g, a.get(0), env);
                g.log("the next predator to oust their prey earns " + g.oustReward + " pool");
            }
            case "pass_next_referendum_any" -> g.autoPassNext = true;
            case "pass_next_referendum" -> {
                PlayerState p = g.player(seatArg(g, a.get(0), env));
                p.autoPassTurn = a.size() > 1 && a.get(1) != null && Eval.bool(g, a.get(1), env) ? ANY_TURN : g.turnNumber;
                p.autoPassSect = a.size() > 2 && a.get(2) != null ? String.valueOf(Eval.expr(g, a.get(2), env)) : null;
                p.autoPassNextTurn = a.size() > 3 && a.get(3) != null && Eval.bool(g, a.get(3), env);
            }
            case "gain_master_phase_action" -> {
                int seat = seatArg(g, a.get(0), env);
                int n = intArg(g, a.get(1), env);
                if (g.phase == Phase.MASTER && g.turnPlayer == seat) {
                    g.extraMasterActions += n;
                } else {
                    // not in their master phase (Wash on an out-of-turn master card): at their next one (Rulebook p. 9)
                    g.player(seat).masterDebt -= n;
                }
            }
            case "remove_named" -> {
                Choices.ZoneRef z = (Choices.ZoneRef) Eval.expr(g, a.get(0), env);
                String name = g.name(cardArg(g, a.get(1), env));
                int n = amount(g, a.get(2), env);
                for (int iid : List.copyOf(g.player(z.seat()).zone(z.zone()))) {
                    if (n > 0 && g.name(iid).equals(name)) {
                        n--;
                        g.move(iid, Zone.REMOVED, g.card(iid).owner);
                        g.log(g.name(iid) + " is removed from the game");
                    }
                }
            }
            case "remove_named_everywhere" -> {
                // "all Methuselahs remove all other vampires with the same name in their crypts, uncontrolled regions and
                // ash heaps from the game as well (shuffle all crypts afterward)" (The Name Forgotten)
                int c0 = cardArg(g, a.get(0), env);
                String name = g.name(c0);
                for (int s = 0; s < g.players.size(); s++) {
                    for (Zone z : List.of(Zone.CRYPT, Zone.UNCONTROLLED, Zone.ASH_HEAP)) {
                        for (int iid : List.copyOf(g.player(s).zone(z))) {
                            if (g.name(iid).equals(name) && g.isVampire(iid) || iid == c0) {
                                g.move(iid, Zone.REMOVED, g.card(iid).owner);
                                g.log(g.name(iid) + " is removed from the game");
                            }
                        }
                    }
                    g.rng.shuffle(g.player(s).zone(Zone.CRYPT));
                }
            }
            case "copy_disciplines" -> {
                // "with the same ... Disciplines as the acting vampire": read once, granted ones included (ANK 20170226)
                int to = cardArg(g, a.get(0), env);
                int from = cardArg(g, a.get(1), env);
                java.util.Map<String, Integer> levels = new java.util.HashMap<>();
                for (com.github.enerccio.vtes.cards.Discipline d : com.github.enerccio.vtes.cards.Discipline.values()) {
                    if (d.kind() != com.github.enerccio.vtes.cards.Discipline.Kind.DISCIPLINE) {
                        continue;
                    }
                    if (g.has(from, new com.github.enerccio.vtes.cards.DisciplineLevel(d, true))) {
                        levels.put(d.name(), 2);
                    } else if (g.has(from, new com.github.enerccio.vtes.cards.DisciplineLevel(d, false))) {
                        levels.put(d.name(), 1);
                    }
                }
                g.card(to).copiedDisciplines = java.util.Map.copyOf(levels);
                g.log(g.name(to) + " has the Disciplines of " + g.name(from));
            }
            case "put_ally_in_play" -> {
                // in the effect's controller's ready region with its life; its cost paid unless pay_cost is false; put
                // into play other than by recruiting, so it can act this turn (Rulebook p. 22)
                int c = cardArg(g, a.get(0), env);
                var program = g.program(c);
                boolean pays = a.size() < 2 || a.get(1) == null || Eval.bool(g, a.get(1), env);
                int chooser = a.size() >= 4 && a.get(3) != null ? seatArg(g, a.get(3), env) : -1;
                g.card(c).entryChooser = chooser;
                if (a.size() >= 3 && a.get(2) != null && program.traits().types().contains(CardType.RETAINER)) {
                    int m = cardArg(g, a.get(2), env);
                    // employed by that vampire: the mode its Disciplines allow, the highest (LSJ 20080803: Trophy:
                    // Retainers), its cost paid as normal after its paying_cost window (Pack Alpha, RTR 20070707)
                    for (int k = program.ownModes() - 1; k > 0; k--) {
                        if (CardPlays.meetsRequirements(g, you, program, program.modes().get(k), m)) {
                            g.card(c).mode = k;
                            break;
                        }
                    }
                    // the employer's cost reductions apply, not those of an action (Piper: Kuyén, G00131)
                    int[] cost = CardPlays.allyCost(g, program, m, true);
                    int blood = pays ? cost[0] + CardPlays.bloodCost(g, program, g.card(c).mode, m) - CardPlays.bloodCost(program) : 0;
                    int pool = pays ? cost[1] : 0;
                    // "reduce its cost by 1 blood or pool" (Children of Stone [VIS]): off each cost (ENGINE-CONV-027)
                    int change = a.size() >= 5 && a.get(4) != null ? intArg(g, a.get(4), env) : 0;
                    if (change != 0) {
                        blood = blood > 0 ? blood + change : blood;
                        pool = pool > 0 ? Math.max(0, pool + change) : pool;
                    }
                    g.push(new EmployTask(you, c, m, Math.max(0, blood), pool));
                    return;
                }
                if (a.size() >= 3 && a.get(2) != null && pays) {
                    // an ally recruited by a minion outside an action (Piper): its mode by the minion's Disciplines
                    // (LSJ 20080803), its cost with the minion's reductions (Kuyén, Sébastien Goulet: ANK 20210913)
                    int m = cardArg(g, a.get(2), env);
                    for (int k = program.ownModes() - 1; k > 0; k--) {
                        if (CardPlays.meetsRequirements(g, you, program, program.modes().get(k), m)) {
                            g.card(c).mode = k;
                            break;
                        }
                    }
                    int[] cost = CardPlays.allyCost(g, program, m, true);
                    g.push(new EmployTask(you, c, m, cost[0], cost[1], true));
                    return;
                }
                if (pays) {
                    int pool = CardPlays.poolCost(program);
                    if (pool > 0) {
                        // its cost after its paying_cost window: cost reductions apply (Powerbase: Tshwane, LSJ
                        // 20090920-2)
                        g.push(new EmployTask(you, c, -1, 0, pool));
                        return;
                    }
                }
                g.enterReady(c, you);
                g.card(c).entryChooser = -1;
                Integer life = program.traits().life();
                g.card(c).counters = life == null ? 1 : life;
                g.log(g.name(c) + " is put into play");
            }
            case "reduce_cost" -> {
                // during the paying_cost window of that card (CostWindow)
                if (g.paying == cardArg(g, a.get(0), env)) {
                    g.costReduction += intArg(g, a.get(1), env);
                }
            }
            // "you can target a retainer on the opposing minion with this strike" (Target Retainer)
            case "strike_at_retainer" -> {
                CombatState c = g.combat;
                int m = cardArg(g, a.get(0), env);
                int r = cardArg(g, a.get(1), env);
                if (c != null && c.side(m) >= 0 && g.card(r).host == c.opponent(m)) {
                    c.strikeAt[c.side(m)] = r;
                    g.log(g.name(m) + "'s strike targets " + g.name(r));
                    // a strike aimed at a card on Lucian is not a strike against him: the tax paid as it was chosen
                    // comes back (Target Retainer, LSJ 20090528-2)
                    int refund = 0;
                    for (Statics.Effect e : Statics.of(g, "strike_cost")) {
                        if (e.minion() == m && e.target() >= 0 && e.target() == c.opponent(m)) {
                            refund += e.amount();
                        }
                    }
                    if (refund > 0) {
                        g.card(m).counters += refund;
                        g.log(g.name(m) + " gets back the " + refund + (g.isVampire(m) ? " blood" : " life")
                                + " paid to strike " + g.name(c.opponent(m)));
                    }
                }
            }
            case "cancel" -> {
                int cancelled = cardArg(g, a.get(0), env);
                cancelPlayed(g, cancelled, a.size() < 2 || a.get(1) == null || Eval.bool(g, a.get(1), env));
                // "if a political action card Johannes plays ... is canceled, the Methuselah canceling it burns 2 pool"
                if (env.get("you") instanceof Eval.Meth canceller) {
                    g.raise("card_cancelled", -1, cancelled, Map.of("played", new Eval.CardRef(cancelled), "canceller", canceller));
                }
            }
            // "lock three of his or her Aye": the others besides the card itself
            case "lock_named_on" -> {
                List<Integer> named = namedOn(g, cardArg(g, a.get(0), env), String.valueOf(Eval.expr(g, a.get(1), env)), env);
                for (int i = 0; i < Math.min(named.size(), intArg(g, a.get(2), env)); i++) {
                    g.lock(named.get(i));
                }
            }
            // "becomes the combatant instead (and combat continues)" (Free Fight; Ohoyo Hopoksia)
            case "swap_combatant" -> {
                int old = cardArg(g, a.get(0), env);
                int nw = cardArg(g, a.get(1), env);
                CombatState c = g.combat;
                if (c != null && c.side(old) >= 0 && c.side(nw) < 0 && (g.card(nw).zone == Zone.READY)) {
                    c.minions[c.side(old)] = nw;
                    g.log(g.name(nw) + " becomes the combatant instead of " + g.name(old));
                }
            }
            case "repeat_action" -> {
                if (g.action != null) {
                    g.repeats.add(new int[]{g.action.id, cardArg(g, a.get(0), env), cardArg(g, a.get(1), env)});
                }
            }
            case "igoli" -> {
                if (g.referendum != null) {
                    g.referendum.igoli = true; // "each vampire casting votes or ballots against this referendum burns 2 blood"
                    g.push(new IgoliTask(g, cardArg(g, a.get(0), env)));
                }
            }
            case "redistribute_circle" -> g.push(new Rearrange.Circle(cardArg(g, a.get(0), env)));
            case "coalition_votes" -> {
                if (g.referendum != null) {
                    java.util.List<Integer> l = new java.util.ArrayList<>(g.referendum.coalition);
                    l.add(cardArg(g, a.get(0), env));
                    g.referendum.coalition = java.util.List.copyOf(l);
                }
            }
            case "next_actions_stealth" -> {
                PlayerState p = g.player(seatArg(g, a.get(0), env));
                if (p.veilTurn != g.turnNumber) {
                    p.veilActions = 0;
                }
                p.veilActions += intArg(g, a.get(1), env);
                p.veilTurn = g.turnNumber;
                p.veilAfter = g.action != null ? g.action.id : -1;
            }
            case "next_action_stealth" -> {
                CardInstance c = g.card(cardArg(g, a.get(0), env));
                c.nextStealth = intArg(g, a.get(1), env);
                c.nextStealthTurn = g.turnNumber;
                c.nextStealthAfter = g.action != null ? g.action.id : -1;
                c.nextStealthOn = -1;
            }
            case "additional_strike" -> {
                CombatState c = g.combat;
                int m = cardArg(g, a.get(0), env);
                if (c != null && c.side(m) >= 0) {
                    int side = c.side(m);
                    boolean limited = a.size() > 2 && a.get(2) != null && Eval.bool(g, a.get(2), env);
                    if (limited && c.limitedAdditional[side]) {
                        // a weapon struck with again in the round (Kpist m/45): its limited source is used already
                        g.log(g.name(m) + " gets no more additional strikes from a limited source this round");
                        return;
                    }
                    c.additional[side] += amount(g, a.get(1), env);
                    if (limited) {
                        c.limitedAdditional[side] = true; // one limited source of additional strikes each round (p. 31)
                    }
                    if (a.size() > 5 && a.get(5) != null) {
                        c.gunOnly[side] = cardArg(g, a.get(5), env); // "only usable to strike with this gun" (Kpist m/45)
                    }
                    if (a.size() > 3 && a.get(3) != null && Eval.bool(g, a.get(3), env)) {
                        c.dodgeOnly[side] = true;
                    }
                    if (a.size() > 4 && a.get(4) != null && Eval.bool(g, a.get(4), env)) {
                        c.handOnly[side] = true;
                    }
                    g.log(g.name(m) + " gets " + amount(g, a.get(1), env) + " additional strike(s)");
                }
            }
            case "take_action" -> g.push(new TakeActionTask(cardArg(g, a.get(0), env),
                    a.size() > 1 && a.get(1) != null && Eval.bool(g, a.get(1), env)));
            case "become_vampire" -> {
                // the card's type layer becomes vampire, with traits read once now (ENGINE-CONV-013), in the ready region
                int c = cardArg(g, a.get(0), env);
                String clan = null;
                if (a.size() > 3 && a.get(3) != null) {
                    List<String> clans = g.clans(cardArg(g, a.get(3), env));
                    clan = clans.isEmpty() ? null : clans.getFirst();
                }
                // a clan named outright (Create Gargoyle: "a slave Gargoyle")
                if (a.size() > 6 && a.get(6) != null) {
                    clan = String.valueOf(Eval.expr(g, a.get(6), env));
                }
                boolean unique = a.size() > 4 && a.get(4) != null && Eval.bool(g, a.get(4), env);
                CardInstance ci = g.card(c);
                // a Master: Discipline card standing for a vampire (Shock Troops): the basic level of its Discipline
                com.github.enerccio.vtes.cards.DisciplineLevel disc = null;
                if (a.size() > 5 && a.get(5) != null && Eval.bool(g, a.get(5), env)) {
                    disc = Game.masterDisciplineOf(g.program(c));
                    ci.placeholder = true; // its own text doesn't apply (G00113: an Agent of Power chooses nothing)
                }
                ci.minted = new CardInstance.Minted(intArg(g, a.get(1), env), clan, unique, disc);
                ci.sect = String.valueOf(Eval.expr(g, a.get(2), env));
                ci.counters = 0;
                if (ci.zone != Zone.READY) {
                    g.enterReady(c, g.controller(c));
                }
                g.log(g.name(c) + " becomes a " + ci.minted.capacity() + "-capacity " + ci.sect + " vampire"
                        + (clan == null ? "" : " of clan " + clan));
            }
            default -> throw new Unsupported("primitive " + inv.primitive().name());
        }
    }

    /** The unlocked cards of that name on the minion, the card using them ({@code self}) left out. */
    static List<Integer> namedOn(Game g, int minion, String name, Map<String, Object> env) {
        int self = env.get("self") instanceof Eval.CardRef r ? r.iid() : -1;
        List<Integer> out = new java.util.ArrayList<>();
        for (int c : g.card(minion).attached) {
            if (c != self && g.goesBy(c, name) && !g.card(c).locked) {
                out.add(c);
            }
        }
        return out;
    }

}
