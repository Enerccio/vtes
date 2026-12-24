package com.github.enerccio.vtes.engine;

import com.github.enerccio.vtes.cards.CardType;
import com.github.enerccio.vtes.dsl.ir.Ir;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Continuous effects of cards in play ({@code static} blocks), read whenever a value is read, never written into the
 * state (docs/design.md, Event pipeline). So far: stealth, intercept and bleed on a minion, cannot_block,
 * cannot_be_blocked, does_not_unlock and cost_change. Other statics are not applied yet; their cards still play.
 */
final class Statics {

    /** Where a card's statics are read. */
    private static final List<Zone> ZONES = List.of(Zone.READY, Zone.TORPOR, Zone.IN_PLAY, Zone.INCAPACITATED);

    /** One static contribution, already evaluated. */
    record Effect(String primitive, int minion, int amount, String cardName, int player, int target, String except, String by,
                  int source, Object value) {
        Effect(String primitive, int minion, int amount, String cardName, int player, int target, String except, String by,
               int source) {
            this(primitive, minion, amount, cardName, player, target, except, by, source, null);
        }

        Effect(String primitive, int minion, int amount, String cardName, int player, int target, String except, String by) {
            this(primitive, minion, amount, cardName, player, target, except, by, -1);
        }

        Effect(String primitive, int minion, int amount, String cardName, int player, int target) {
            this(primitive, minion, amount, cardName, player, target, null, null, -1);
        }

        Effect from(int card) {
            return new Effect(primitive, minion, amount, cardName, player, target, except, by, card, value);
        }

        Effect with(Object v) {
            return new Effect(primitive, minion, amount, cardName, player, target, except, by, source, v);
        }

        Effect withExcept(String e) {
            return new Effect(primitive, minion, amount, cardName, player, target, e, by, source, value);
        }
    }

    /** The statics the kernel applies; a card with another one is not offered ({@link CardPlays#checkMembers}). */
    static final java.util.Set<String> APPLIED = java.util.Set.of("title_wins_contest", "own_title_contest_cost",
            "location_burn_cost", "immune_to_gehenna", "immune_to_weapons", "retainer_damage", "master_disciplines_trifles", "mend_aggravated",
            "tag_targeting_cost", "younger_reaction_cost", "double_votes_of",
            "hand_size_by_capacity", "no_uncontrolled_transfers", "contest_in_blood", "discipline_basic_for", "strikes_only_dodge_or_end", "play_as_vampire_from_card", "capacity_for_others", "chosen_discipline_level", "double_votes", "ignore_votes_for_title", "extra_striker", "discards_to_library", "press_step_burn", "cannot_use_weapons", "press_to_continue_cost", "no_replacement_while_acting", "burn_instead_of_torpor", "held_in_torpor", "gun_additional_strike", "weapon_cost", "must_bleed", "untargetable_without", "weapon_damage_by_range", "stealth", "bleed", "intercept", "cannot_block", "aggravated_hand_strikes",
            "does_not_unlock", "title", "cannot_be_blocked", "cannot_repeat_action", "cost_change", "hand_size", "capacity_cap",
            "sect_rewrite", "counter_sect", "merged_sect", "replacement_source", "extra_replacement_draw", "no_action_lock", "no_replacement_in_minion_phase", "no_replacement_while_unlocked", "kind_cost", "no_more", "no_blood_hunt",
            "cannot_hunt", "mends_two_per_blood", "cannot_enter_combat_with", "retainer_damage_reduction", "kind_instead", "sterile", "any_circle", "counts_as", "double_blood_costs", "immune_to_tag", "every_methuselah_votes", "no_equipment_intercept", "no_pool_gain_own_turn", "coin_dodge", "last_stand", "circle", "damage_reduction", "discipline_card_cost", "action_cost", "announce_cost", "cannot_use_melee_weapons", "cannot_use_ranged_strikes", "aggravated_melee_strikes", "rescue_cost",
            "untargetable", "targeting_cost", "delayed_discipline_replacement", "reactions_not_replaced", "capacity", "diablerist_cannot_take",
            "strength", "transfers", "standing_votes", "cannot_be_blocked_by_capacity", "half_blood_cost", "blood_cost_change",
            "discipline", "redirect_victory_points", "starting_life", "retainers_lose_abilities", "optional_additional_strike",
            "additional_strike_each_round",
            "cannot_use_combat_ends", "no_votes_against", "block_library_cost", "no_votes_against_blood_hunt", "no_votes_for_blood_hunt", "votes_against_cost", "cannot_diablerise", "immune_to_normal_damage", "immune_to_aggravated_damage", "immune_to_melee_weapons",
            "cannot_play_action_cards", "cannot_play_reactions", "cannot_react_to", "tag_pool_cost", "tag_blood_cost", "not_infernal", "gains_infernal", "becomes_red_list", "not_red_list", "acting_reaction_cost", "kind_starting_life", "vampire_action_cost", "discard_action_replaced_at_unlock", "gains_black_hand", "gains_seraph", "play_as_vampire", "combat_cards_as_superior", "strikes_from", "cannot_have_tagged", "cannot_have_ranged_weapons", "cannot_recruit", "cannot_employ", "cannot_have_equipment", "cannot_act", "cannot_enter_combat", "cannot_vote",
            "only_hand_strikes", "strike_damage", "strike_cost", "cannot_use_equipment", "opposing_discipline_cost",
            "retarget_cost", "plain_equipment_cost", "become_anarch_cost", "play_from_ash_heaps", "sect_requirement_cost", "clan_requirement_cost", "blood_hunt_votes_on", "damage_taken_bonus", "edge_votes", "card_votes", "combat_acting_swapped", "blocks_as_vampire", "damage_at_strike_resolution", "immune_to_damage_from",
            "no_more_named", "cannot_play_strike_cards", "cannot_strike", "clan_intercept", "cannot_be_blocked_by_counters", "discipline_cards_no_capacity", "immune_to_named", "unlock_cost_off_turn", "player_bleed", "clan_discipline", "cannot_block_player", "cannot_play_named", "no_cards_requiring_title", "life_from_bearer", "cannot_block_older", "cannot_cancel_frenzy", "life_steal_backlash", "damage_cap", "stored_names_as_superior", "spent_blood_to_card", "blood_hunt_votes_against", "cannot_play_cards", "maneuvers_presses_only", "no_equipment_bleed", "immune_to_retainers", "no_additional_strikes", "undodgeable_strikes", "cannot_take_directed_actions", "every_hand_size", "no_votes_against_with_counters", "cannot_gain_blood", "inflicts_no_damage", "cannot_play_superior", "no_target_change", "edge_from_bleed", "directed_stealth", "sect_intercept", "clan_blood_cost_change", "only_card_actions", "cannot_block_vampires", "cannot_be_blocked_by_younger", "block_cost", "blocker_cost", "cannot_block_clan", "cannot_be_blocked_by_clan",
            "long_range_each_round", "cannot_gain_edge", "damage_reduction_from_clan", "immune_to_damage_from_kind", "torpor_instead_of_blood_hunt", "bleed_against", "title_votes",
            "clan_and_sect_from", "off_turn_actions", "may_block_actions_on", "open_hand", "sees_hands", "block_any_seat", "sees_top",
            "votes_with", "contest_cost", "no_block_lock", "edge_pool_to", "master_discipline", "discipline_level", "bleed_bonus_vs", "must_hunt", "weapon_damage", "hunt_bonus", "first_strike", "torpor_instead_of_hunt", "influence_surcharge", "set_strength", "cannot_bleed",
            "no_hunt_blood", "cannot_end_by_press", "cannot_maneuver_to_long", "damage_before_range", "press_step_damage", "aggravated_combat_damage",
            "actions_stealth", "close_range_each_round", "aggravated_as_normal", "burn_after_strike", "damage_once_each_round", "draw_extra_on_replace",
            "cannot_block_minion", "unlock_blood_cost", "bleed_burn_cap", "loses_abilities", "burned_over_combat_damage", "torpor_over_combat_damage", "title_contest_cost",
            "ballots", "cannot_take_political_actions", "cannot_maneuver_to_close", "cannot_press_to_continue", "cannot_press", "loses_title_benefit", "breaking_oath", "linked_discipline", "master_cost", "cannot_unlock", "cannot_play_discipline_cards", "discard_action_cost", "guards_locations", "reflect_damage", "discipline_as_superior", "chosen_disciplines_superior", "disciplines_of", "prevention_bonus", "press_cost", "forces_withdrawal", "play_as_title", "play_as_clan", "play_as_sect", "cannot_take_undirected_actions", "must_diablerise", "only_diablerie", "blocks_as_ally", "steals_burning_allies", "cannot_play_tagged", "recruit_as_if", "as_any_clan_and_sect", "contest_paid_by", "first_round_strikes", "cannot_gain_title", "any_discipline_basic", "aim_from_library", "master_discipline_superior",
            "burned_instead_of_contest", "directed_action_cost", "strike_tax", "expiate", "title_yields_contest", "unmet_power", "requirement_cost", "drain_at_strike_resolution",
            "combat_disciplines_superior", "must_take_card_action", "cannot_dodge", "votes_for_blood", "no_action_modifiers",
            "immune_to_reactions", "reflect_hand_damage", "torpor_on_hand_damage", "optional_press_each_round", "random_discard_each_round", "sets_range", "unusable_equipment", "face_down", "damage_on_strike", "cancel_maneuvers", "may_decline_strike",
            "steal_bonus", "cannot_rescue", "combat_cards_replaced_at_unlock", "hold_cost", "not_mortal", "gambit", "hunt_only",
            "must_strike_with", "equip_stealth", "hunt_stealth");
    /** The windows a {@code static during} is read in: while a combat, or an action, is under way. */
    static final java.util.Set<String> DURING = java.util.Set.of("combat", "during_action", "polling");

    private Statics() {
    }

    /** A static of a card in play, its window included. */
    static void check(Ir.StaticEffect s) {
        if (s.during() != null && !DURING.contains(s.during().timing().name())) {
            throw new Unsupported("static during " + s.during().timing().name());
        }
        Prims.checkExpr(s.condition());
        check(s.body());
    }

    static void check(Ir.Effect e) {
        switch (e) {
            case null -> {
            }
            case Ir.Seq s -> s.steps().forEach(Statics::check);
            case Ir.Together t -> t.parts().forEach(Statics::check);
            case Ir.ForEach f -> {
                Prims.checkExpr(f.zone());
                Prims.checkExpr(f.where());
                check(f.body());
            }
            case Ir.If i -> {
                Prims.checkExpr(i.condition());
                check(i.then());
                check(i.otherwise());
            }
            case Ir.Invoke inv -> {
                if (!APPLIED.contains(inv.primitive().name())) {
                    throw new Unsupported("static " + inv.primitive().name());
                }
                inv.args().forEach(Prims::checkExpr);
            }
            default -> throw new Unsupported("static " + e.getClass().getSimpleName());
        }
    }

    /**
     * Every static contribution now. A static's own conditions and amounts are read without statics ("for each vampire
     * with capacity above this card's counters" under Wormwood's cap): the layer below, as for linked attributes
     * (ENGINE-CONV-004), so statics never read each other and never loop.
     */
    static List<Effect> all(Game g) {
        if (g.readingStatics) {
            return List.of();
        }
        g.readingStatics = true;
        try {
            return collectAll(g);
        } finally {
            g.readingStatics = false;
        }
    }

    /**
     * Whether a card in play or a lasting effect could give an effect of that primitive, whatever its conditions: without one
     * there is nothing to evaluate, which is so for most of what the engine asks at every step.
     */
    private static boolean possible(Game g, String primitive) {
        g.work(20 + 2L * g.lasting.size());
        for (PlayerState p : g.players) {
            for (Zone z : ZONES) {
                for (int iid : p.zone(z)) {
                    if (gives(g, iid, primitive)) {
                        return true;
                    }
                    for (int on : g.card(iid).attached) {
                        if (gives(g, on, primitive)) {
                            return true;
                        }
                        // a card on a weapon the minion has (Forger's Hammer)
                        if (!g.card(on).attached.isEmpty() && g.card(on).attached.stream().anyMatch(x -> gives(g, x, primitive))) {
                            return true;
                        }
                    }
                }
            }
        }
        for (Game.LastingEffect l : g.lasting) {
            if (g.lastingGives.computeIfAbsent(l.body(), Statics::givenBy).contains(primitive)) {
                return true;
            }
        }
        return false;
    }

    /** Whether a mode of the card has a static with that primitive. */
    static boolean gives(Game g, int iid, String primitive) {
        CardInstance c = g.card(iid);
        if (c.gives == null || c.givesMerged != c.merged || c.givesPlaceholder != c.placeholder) {
            Set<String> gives = new HashSet<>();
            g.find(iid).ifPresent(p -> p.modes().forEach(m -> m.statics().forEach(s -> gives(s.body(), gives))));
            c.gives = Set.copyOf(gives);
            c.givesMerged = c.merged;
            c.givesPlaceholder = c.placeholder;
        }
        return !c.gives.isEmpty() && c.gives.contains(primitive);
    }

    private static Set<String> givenBy(Ir.Effect body) {
        Set<String> gives = new HashSet<>();
        gives(body, gives);
        return gives;
    }

    /** The primitives of the effects that {@link #walk} can make of a body. */
    private static void gives(Ir.Effect e, Set<String> out) {
        switch (e) {
            case Ir.Seq s -> s.steps().forEach(x -> gives(x, out));
            case Ir.Together t -> t.parts().forEach(x -> gives(x, out));
            case Ir.If i -> {
                gives(i.then(), out);
                gives(i.otherwise(), out);
            }
            case Ir.ForEach f -> gives(f.body(), out);
            case Ir.Invoke inv -> {
                String name = inv.primitive().name();
                out.add(name);
                // those that invoke() turns into effects of another name
                switch (name) {
                    case "additional_strike_each_round" -> out.add("optional_additional_strike");
                    case "face_down" -> out.add("unusable_equipment");
                    case "tag_targeting_cost" -> out.add("targeting_cost");
                    case "tag_pool_cost" -> out.add("tag_blood_cost");
                    default -> {
                    }
                }
            }
            default -> {
            }
        }
    }

    private static List<Effect> collectAll(Game g) {
        List<Effect> out = new ArrayList<>();
        g.work(50 + g.lasting.size());
        for (PlayerState p : g.players) {
            for (Zone z : ZONES) {
                for (int iid : p.zone(z)) {
                    collect(g, iid, out);
                    for (int on : g.card(iid).attached) {
                        collect(g, on, out);
                        if (!g.card(on).attached.isEmpty()) {
                            g.card(on).attached.forEach(x -> collect(g, x, out)); // on an equipment (Forger's Hammer)
                        }
                    }
                }
            }
        }
        // "retainers employed by minions opposing Stanislava in combat lose their abilities": theirs are dropped
        java.util.Set<Integer> silenced = new java.util.HashSet<>();
        java.util.Set<Integer> animalsSilenced = new java.util.HashSet<>(); // animal retainers only (Midget)
        for (Effect e : out) {
            if (e.primitive().equals("retainers_lose_abilities")) {
                (e.amount() == 1 ? animalsSilenced : silenced).add(e.minion());
            }
        }
        if (!silenced.isEmpty() || !animalsSilenced.isEmpty()) {
            out.removeIf(e -> e.source() >= 0 && (retainerOf(g, e.source(), silenced)
                    || retainerOf(g, e.source(), animalsSilenced) && Eval.ofKind(g, e.source(), "animal")));
        }
        // "may cancel the effects of one of your prey's hunting grounds" (Klaus van der Veken)
        java.util.Set<Integer> cancelled = new java.util.HashSet<>();
        for (Effect e : out) {
            if (e.primitive().equals("loses_abilities")) {
                cancelled.add(e.minion());
            }
        }
        if (!cancelled.isEmpty()) {
            out.removeIf(e -> cancelled.contains(e.source()));
        }
        // lasting effects hold modifiers too, with the bindings they were made with
        for (Game.LastingEffect l : g.lastingAlive()) {
            try {
                g.reading = l.source();
                walk(g, l.body(), l.env(), out, l.source());
            } catch (RuntimeException e) {
                g.leaveOut(e, l.source());
            }
        }
        // equipment its bearer cannot use gives nothing (Hand of Conrad's Potence under Form of the Bat, RTR 20010711)
        java.util.Set<Integer> noEquipment = new java.util.HashSet<>();
        for (Effect e : out) {
            if (e.primitive().equals("cannot_use_equipment")) {
                noEquipment.add(e.minion());
            }
        }
        // "Gehenna events do not affect her" (Karen Suadela): a Gehenna event's statics naming her are not read
        java.util.Set<Integer> noGehenna = new java.util.HashSet<>();
        for (Effect e : out) {
            if (e.primitive().equals("immune_to_gehenna")) {
                noGehenna.add(e.minion());
            }
        }
        if (!noGehenna.isEmpty()) {
            out.removeIf(e -> e.source() >= 0 && noGehenna.contains(e.minion()) && g.program(e.source()).tags().contains("gehenna"));
        }
        if (!noEquipment.isEmpty()) {
            out.removeIf(e -> e.source() >= 0 && g.card(e.source()).zone == Zone.ON_CARD
                    && !g.program(e.source()).tags().contains("not_equipment_in_play")
                    && noEquipment.contains(g.card(e.source()).host)
                    && CardRegistry.is(g.program(e.source()), CardType.EQUIPMENT)
                    && !g.program(e.source()).tags().contains("not_equipment_in_play")); // a location (Living Manse)
        }
        g.work(out.size());
        return out;
    }

    private static void collect(Game g, int iid, List<Effect> out) {
        Ir.CardProgram program = g.find(iid).orElse(null);
        if (program == null || program.modes().isEmpty()) {
            return;
        }
        CardInstance c = g.card(iid);
        if (c.minted != null && c.minted.discipline() != null) {
            return; // a placeholder doesn't apply its own text (G00113)
        }
        Ir.ModeProgram mode = program.modes().get(Math.min(c.mode, program.modes().size() - 1));
        if (mode.statics().isEmpty()) {
            return;
        }
        g.work(5);
        int before = g.reading;
        g.reading = iid;
        Map<String, Object> env = new HashMap<>(c.bindings);
        env.put("self", new Eval.CardRef(iid));
        env.put("you", new Eval.Meth(g.controller(iid)));
        if (c.zone == Zone.ON_CARD) {
            env.put("bearer", new Eval.CardRef(c.host));
        }
        if (g.isMinion(iid)) {
            env.put("this", new Eval.CardRef(iid));
        }
        for (Ir.StaticEffect s : mode.statics()) {
            try {
                Map<String, Object> e = env;
                if (s.during() != null) {
                    // "static during combat": while a combat is under way, with it bound; "during_action" likewise
                    e = new HashMap<>(env);
                    switch (s.during().timing().name()) {
                        case "combat" -> {
                            if (g.combat == null) {
                                continue;
                            }
                            e.put("combat", new Eval.CombatRef());
                        }
                        case "during_action" -> {
                            if (g.action == null) {
                                continue;
                            }
                            e.put("action", new Eval.ActionRef());
                        }
                        case "polling" -> {
                            // while a referendum is polled (Maldavis: "in referendums called by Maldavis")
                            if (g.referendum == null || g.referendum.resolved) {
                                continue;
                            }
                            e.put("referendum", new Eval.ReferendumRef());
                        }
                        default -> {
                            continue;
                        }
                    }
                }
                if (s.condition() != null && !Eval.bool(g, s.condition(), e)) {
                    continue;
                }
                walk(g, s.body(), e, out, iid);
            } catch (RuntimeException e) {
                g.leaveOut(e, iid);
            }
        }
        g.reading = before;
    }

    private static void walk(Game g, Ir.Effect e, Map<String, Object> env, List<Effect> out, int source) {
        switch (e) {
            case Ir.Seq s -> s.steps().forEach(x -> walk(g, x, env, out, source));
            case Ir.Together t -> t.parts().forEach(x -> walk(g, x, env, out, source));
            case Ir.If i -> walk(g, Eval.bool(g, i.condition(), env) ? i.then() : i.otherwise(), env, out, source);
            case Ir.ForEach f -> {
                // "for each vampire with capacity above X": the matches now, each with the modifier
                Map<String, Object> e2 = new HashMap<>(env);
                for (Object o : Choices.candidates(g, f.name(), f.type(), f.zone(), f.where(), env)) {
                    e2.put(f.name(), o);
                    walk(g, f.body(), Map.copyOf(e2), out, source);
                }
            }
            case Ir.Invoke inv -> {
                int before = out.size();
                invoke(g, inv, env, out);
                for (int i = before; i < out.size(); i++) {
                    out.set(i, out.get(i).from(source));
                }
            }
            default -> {
            }
        }
    }

    private static void invoke(Game g, Ir.Invoke inv, Map<String, Object> env, List<Effect> out) {
        {
            {
                List<Ir.Expr> a = inv.args();
                g.work(2);
                switch (inv.primitive().name()) {
                    case "stealth", "bleed" -> out.add(new Effect(inv.primitive().name(),
                            a.get(0) == null ? -1 : Prims.cardArg(g, a.get(0), env), Prims.intArg(g, a.get(1), env), null, -1, -1));
                    // against: only against acting minions of that kind (Carlton Van Wyk: vampires)
                    case "intercept" -> out.add(new Effect("intercept", a.get(0) == null ? -1 : Prims.cardArg(g, a.get(0), env),
                            Prims.intArg(g, a.get(1), env), null, -1, -1, null,
                            a.size() > 3 && a.get(3) != null ? (String) Eval.expr(g, a.get(3), env) : null));
                    // the round after which a hand size counts rides in target (Relentless Pursuit [POT])
                    case "hand_size", "transfers", "bleed_burn_cap" -> out.add(new Effect(inv.primitive().name(), -1, Prims.intArg(g, a.get(1), env),
                            null, Prims.seatArg(g, a.get(0), env), a.size() > 2 && a.get(2) != null ? Prims.intArg(g, a.get(2), env) : -1));
                    case "immune_to_reactions" -> out.add(new Effect("immune_to_reactions", Prims.cardArg(g, a.get(0), env), 0,
                            Eval.expr(g, a.get(1), env) instanceof com.github.enerccio.vtes.cards.DisciplineLevel l ? l.discipline().name() : null, -1, -1));
                    case "reflect_hand_damage" -> out.add(new Effect("reflect_hand_damage", Prims.cardArg(g, a.get(0), env), 0, null, -1, -1));
                    case "set_strength" -> out.add(new Effect("set_strength", Prims.cardArg(g, a.get(0), env),
                            Prims.intArg(g, a.get(1), env), null, -1, -1));
                    case "torpor_instead_of_hunt" -> out.add(new Effect("torpor_instead_of_hunt", Prims.cardArg(g, a.get(0), env), 1,
                            null, -1, -1));
                    case "influence_surcharge" -> out.add(new Effect("influence_surcharge", -1, Prims.intArg(g, a.get(0), env),
                            null, -1, -1));
                    case "title_wins_contest", "immune_to_gehenna", "immune_to_weapons" -> out.add(new Effect(inv.primitive().name(),
                            Prims.cardArg(g, a.get(0), env), 0, null, -1, -1));
                    case "own_title_contest_cost", "mend_aggravated" -> out.add(new Effect(inv.primitive().name(),
                            Prims.cardArg(g, a.get(0), env), Prims.intArg(g, a.get(1), env), null, -1, -1));
                    case "location_burn_cost" -> out.add(new Effect("location_burn_cost", -1, Prims.intArg(g, a.get(1), env), null,
                            Prims.seatArg(g, a.get(0), env), -1));
                    case "master_disciplines_trifles" -> out.add(new Effect("master_disciplines_trifles", -1, 0, null,
                            Prims.seatArg(g, a.get(0), env), -1));
                    // "cannot gain a non-Anarch title" (Persona Non Grata): amount 1
                    case "cannot_gain_title" -> out.add(new Effect("cannot_gain_title", Prims.cardArg(g, a.get(0), env),
                            a.size() > 1 && a.get(1) != null && Eval.bool(g, a.get(1), env) ? 1 : 0, null, -1, -1));
                    case "cannot_take_political_actions", "any_discipline_basic", "aim_from_library", "master_discipline_superior",
                         "burned_instead_of_contest", "combat_disciplines_superior", "must_take_card_action", "cannot_dodge" -> out.add(new Effect(inv.primitive().name(), Prims.cardArg(g, a.get(0), env), 0,
                            null, -1, -1));
                    case "loses_abilities" -> out.add(new Effect("loses_abilities", Prims.cardArg(g, a.get(0), env), 0, null, -1, -1));
                    case "first_strike" -> out.add(new Effect("first_strike", Prims.cardArg(g, a.get(0), env), 1, null, -1, -1,
                            a.size() > 1 && a.get(1) != null && Eval.bool(g, a.get(1), env) ? "hand_melee"
                                    : a.size() > 2 && a.get(2) != null && Eval.bool(g, a.get(2), env) ? "gun" : null, null));
                    // "vampires with capacity less than 5" (Predator's Mastery [ABO]): below rides in target
                    case "cannot_be_blocked_by_capacity" -> out.add(new Effect(inv.primitive().name(), Prims.cardArg(g, a.get(0), env),
                            Prims.intArg(g, a.get(1), env), null, -1, a.size() > 2 && a.get(2) != null && Eval.bool(g, a.get(2), env) ? 1 : 0));
                    case "strength", "standing_votes", "hunt_bonus", "burned_over_combat_damage", "torpor_over_combat_damage",
                         "title_contest_cost", "ballots" -> out.add(new Effect(
                            inv.primitive().name(), Prims.cardArg(g, a.get(0), env), Prims.intArg(g, a.get(1), env), null, -1, -1));
                    // blood rides in "by"
                    // younger_and_allies rides in cardName (Transcendent Laibon)
                    case "directed_action_cost" -> out.add(new Effect("directed_action_cost", Prims.cardArg(g, a.get(0), env),
                            Prims.intArg(g, a.get(1), env),
                            a.size() > 6 && a.get(6) != null && Eval.bool(g, a.get(6), env) ? "younger_allies" : null, -1, -1, null,
                            a.size() > 2 && a.get(2) != null && Eval.bool(g, a.get(2), env)
                                    ? a.size() > 5 && a.get(5) != null && Eval.bool(g, a.get(5), env) ? "monster_life"
                                    : a.size() > 4 && a.get(4) != null && Eval.bool(g, a.get(4), env) ? "life" : "blood" : null)
                            .with(a.size() > 3 && a.get(3) != null ? Eval.expr(g, a.get(3), env) : null));
                    // the card type rides in except
                    case "half_blood_cost" -> out.add(new Effect("half_blood_cost", Prims.cardArg(g, a.get(0), env), 0, null,
                            -1, -1, a.size() > 1 && a.get(1) != null ? String.valueOf(Eval.expr(g, a.get(1), env)) : null, null));
                    // "that do not require Fortitude" (Rosemarie: without) or "that require any Disciplines" (High Orun) ride in cardName
                    case "blood_cost_change" -> out.add(new Effect("blood_cost_change", Prims.cardArg(g, a.get(0), env),
                            Prims.intArg(g, a.get(1), env),
                            a.size() > 6 && a.get(6) != null ? "without:" + ((com.github.enerccio.vtes.cards.DisciplineLevel) Eval.expr(g, a.get(6), env)).discipline().name()
                                    : a.size() > 7 && a.get(7) != null && Eval.bool(g, a.get(7), env) ? "any_discipline" : null, -1,
                            a.size() > 8 && a.get(8) != null && Eval.bool(g, a.get(8), env) ? 1 : -1,
                            a.size() > 2 && a.get(2) != null ? String.valueOf(Eval.expr(g, a.get(2), env)) : null,
                            a.size() > 4 && a.get(4) != null && Eval.bool(g, a.get(4), env) ? "strike"
                                    : a.size() > 5 && a.get(5) != null && Eval.bool(g, a.get(5), env) ? "maneuver_press" : null)
                            .with(a.size() > 3 && a.get(3) != null ? Eval.expr(g, a.get(3), env) : null));
                    case "discipline", "master_discipline", "discipline_level" -> out.add(new Effect(inv.primitive().name(), Prims.cardArg(g, a.get(0), env), 0, null, -1, -1)
                            .with(Eval.expr(g, a.get(1), env)));
                    case "cannot_have_tagged" -> out.add(new Effect("cannot_have_tagged", Prims.cardArg(g, a.get(0), env), 0, null, -1, -1)
                            .with(String.valueOf(Eval.expr(g, a.get(1), env))));
                    case "cannot_have_ranged_weapons" -> out.add(new Effect("cannot_have_ranged_weapons", Prims.cardArg(g, a.get(0), env), 0,
                            null, -1, -1).with(a.size() > 1 && a.get(1) != null ? String.valueOf(Eval.expr(g, a.get(1), env)) : ""));
                    case "strikes_from" -> out.add(new Effect("strikes_from", Prims.cardArg(g, a.get(0), env), 0, null, -1, -1)
                            .with(Prims.cardArg(g, a.get(1), env)));
                    // the clan rides in cardName, the Discipline in value
                    case "requirement_cost" -> out.add(new Effect("requirement_cost", Prims.cardArg(g, a.get(0), env),
                            Prims.intArg(g, a.get(3), env), String.valueOf(Eval.expr(g, a.get(1), env)), -1, -1)
                            .with(a.size() > 4 && a.get(4) != null && Boolean.TRUE.equals(Eval.expr(g, a.get(4), env)) ? null : Eval.expr(g, a.get(2), env))
                            .withExcept(a.size() > 5 && a.get(5) != null && Boolean.TRUE.equals(Eval.expr(g, a.get(5), env)) ? "allies_only" : null));
                    case "drain_at_strike_resolution" -> out.add(new Effect("drain_at_strike_resolution", Prims.cardArg(g, a.get(0), env),
                            Prims.intArg(g, a.get(2), env), null, -1, Prims.cardArg(g, a.get(1), env)));
                    // the clan rides in cardName, the sect in except, the least capacity in amount, double_above in target
                    case "votes_for_blood" -> out.add(new Effect("votes_for_blood", -1,
                            a.size() > 2 && a.get(2) != null ? Prims.intArg(g, a.get(2), env) : 0,
                            a.size() > 0 && a.get(0) != null ? String.valueOf(Eval.expr(g, a.get(0), env)) : null, -1,
                            a.size() > 3 && a.get(3) != null ? Prims.intArg(g, a.get(3), env) : -1,
                            a.size() > 1 && a.get(1) != null ? String.valueOf(Eval.expr(g, a.get(1), env)) : null, null));
                    case "combat_cards_as_superior" -> out.add(new Effect("combat_cards_as_superior", -1, 0, null, -1, -1)
                            .with(Eval.expr(g, a.get(0), env)));
                    // once each combat rides in "by" (Ghouled)
                    case "play_as_vampire" -> out.add(new Effect("play_as_vampire", Prims.cardArg(g, a.get(0), env),
                            // exclusive ("Celerity or Potence"): only for cards requiring that Discipline alone (ENGINE-CONV-016)
                            a.size() > 4 && a.get(4) != null && Eval.bool(g, a.get(4), env) ? 1 : 0, null, -1, -1,
                            null, a.size() > 7 && a.get(7) != null && Eval.bool(g, a.get(7), env) ? "once_combat"
                                    : a.size() > 8 && a.get(8) != null && Eval.bool(g, a.get(8), env) ? "once_turn" : null)
                            .with(Eval.expr(g, a.get(1), env)));
                    case "redirect_victory_points" -> out.add(new Effect("redirect_victory_points", -1, Prims.intArg(g, a.get(2), env),
                            null, Prims.seatArg(g, a.get(0), env), Prims.seatArg(g, a.get(1), env)));
                    // limited rides in "by"
                    case "optional_additional_strike" -> out.add(new Effect("optional_additional_strike", Prims.cardArg(g, a.get(0), env),
                            Prims.intArg(g, a.get(1), env), a.size() > 3 && a.get(3) != null && Eval.bool(g, a.get(3), env) ? "hand"
                            : a.size() > 4 && a.get(4) != null ? "disc:" + ((com.github.enerccio.vtes.cards.DisciplineLevel) Eval.expr(g, a.get(4), env))
                            .discipline().name() : null, -1, -1, null,
                            a.size() > 2 && a.get(2) != null && Eval.bool(g, a.get(2), env) ? "limited" : null));
                    // the same strikes, taken without a choice as each round's strikes are done (G00134)
                    case "additional_strike_each_round" -> out.add(new Effect("optional_additional_strike", Prims.cardArg(g, a.get(0), env),
                            Prims.intArg(g, a.get(1), env), null, -1, -1, null,
                            a.size() > 2 && a.get(2) != null && Eval.bool(g, a.get(2), env) ? "limited" : null).with(Boolean.TRUE));
                    case "cannot_enter_combat_with" -> out.add(new Effect("cannot_enter_combat_with", Prims.cardArg(g, a.get(0), env), 0,
                            null, -1, Prims.cardArg(g, a.get(1), env)));
                    case "mends_two_per_blood" -> out.add(new Effect("mends_two_per_blood", Prims.cardArg(g, a.get(0), env), 0, null, -1, -1));
                    case "kind_instead" -> out.add(new Effect("kind_instead", Prims.cardArg(g, a.get(0), env), 0,
                            String.valueOf(Eval.expr(g, a.get(1), env)), -1, -1));
                    case "retainers_lose_abilities" -> out.add(new Effect(inv.primitive().name(), Prims.cardArg(g, a.get(0), env),
                            a.size() > 1 && a.get(1) != null && Eval.bool(g, a.get(1), env) ? 1 : 0, null, -1, -1));
                    case "starting_life" -> out.add(new Effect(inv.primitive().name(),
                            Prims.cardArg(g, a.get(0), env), a.size() > 1 && a.get(1) != null ? Prims.intArg(g, a.get(1), env) : 0,
                            null, -1, -1));
                    case "counts_as" -> {
                        // read from the program, wherever the card is (Game.goesBy)
                    }
                    case "circle" -> out.add(new Effect("circle", Prims.cardArg(g, a.get(0), env), 0,
                            String.valueOf(Eval.expr(g, a.get(1), env)), -1, -1));
                    case "counter_sect" -> out.add(new Effect("counter_sect", -1, 0, String.valueOf(Eval.expr(g, a.get(0), env)),
                            -1, -1, String.valueOf(Eval.expr(g, a.get(2), env)), String.valueOf(Eval.expr(g, a.get(1), env))));
                    case "merged_sect" -> out.add(new Effect("merged_sect", Prims.cardArg(g, a.get(0), env), 0,
                            String.valueOf(Eval.expr(g, a.get(1), env)), -1, -1));
                    case "capacity_cap" -> out.add(new Effect("capacity_cap", -1, Prims.intArg(g, a.get(0), env), null, -1, -1));
                    case "sect_rewrite" -> out.add(new Effect("sect_rewrite", -1, 0, (String) Eval.expr(g, a.get(0), env),
                            -1, -1, (String) Eval.expr(g, a.get(1), env), null));
                    case "replacement_source" -> out.add(new Effect("replacement_source", -1,
                            a.size() > 2 && a.get(2) != null && Eval.bool(g, a.get(2), env) ? 1 : 0, null,
                            Prims.seatArg(g, a.get(0), env), Prims.seatArg(g, a.get(1), env)));
                    // "cannot be the target of directed actions requiring Dominate or Presence" (True Faith): the Discipline
                    // rides in cardName
                    case "no_action_modifiers" -> out.add(new Effect("no_action_modifiers", -1, 0, null, -1, -1));
                    case "untargetable" -> out.add(new Effect("untargetable", Prims.cardArg(g, a.get(0), env),
                            a.size() > 1 && a.get(1) != null ? Prims.intArg(g, a.get(1), env) : 0,
                            a.size() > 2 && a.get(2) != null && Eval.expr(g, a.get(2), env) instanceof com.github.enerccio.vtes.cards.DisciplineLevel l
                                    ? l.discipline().name() : a.size() > 3 && a.get(3) != null ? "clan:" + Eval.expr(g, a.get(3), env)
                                    : a.size() > 4 && a.get(4) != null && Eval.bool(g, a.get(4), env) ? "type:MASTER" : null, -1, -1));
                    case "optional_press_each_round" -> out.add(new Effect("optional_press_each_round", Prims.cardArg(g, a.get(0), env),
                            a.size() > 1 && a.get(1) != null && Eval.bool(g, a.get(1), env) ? 1 : 0, null, -1, -1));
                    case "torpor_on_hand_damage", "damage_on_strike", "press_cost" -> out.add(new Effect(inv.primitive().name(),
                            Prims.cardArg(g, a.get(0), env), Prims.intArg(g, a.get(1), env), null, -1, -1));
                    case "random_discard_each_round", "sets_range", "unusable_equipment", "cancel_maneuvers", "may_decline_strike" ->
                            out.add(new Effect(inv.primitive().name(), Prims.cardArg(g, a.get(0), env), 0, null, -1, -1));
                    case "face_down" -> {
                        // out of play until the scope ends (Dagger's and Kerrie's ranged strike): it can't be used either
                        int c = Prims.cardArg(g, a.get(0), env);
                        out.add(new Effect("face_down", c, 0, null, -1, -1));
                        out.add(new Effect("unusable_equipment", c, 0, null, -1, -1));
                    }
                    case "extra_replacement_draw" -> out.add(new Effect("extra_replacement_draw", Prims.cardArg(g, a.get(0), env), 0,
                            null, -1, -1).with(a.size() > 1 && a.get(1) != null ? Eval.expr(g, a.get(1), env)
                            : a.size() > 2 && a.get(2) != null ? Eval.expr(g, a.get(2), env) : null));
                    case "tag_targeting_cost" -> out.add(new Effect("targeting_cost", Prims.cardArg(g, a.get(0), env),
                            Prims.intArg(g, a.get(2), env), null, -1, -1).with(String.valueOf(Eval.expr(g, a.get(1), env)).replace("#", "")));
                    case "younger_reaction_cost" -> out.add(new Effect("younger_reaction_cost", Prims.cardArg(g, a.get(0), env),
                            Prims.intArg(g, a.get(1), env), null, -1, -1));
                    case "double_votes_of", "no_uncontrolled_transfers" -> out.add(new Effect(inv.primitive().name(), -1, 0, null,
                            Prims.seatArg(g, a.get(0), env), -1));
                    case "hand_size_by_capacity" -> out.add(new Effect("hand_size_by_capacity", -1, Prims.intArg(g, a.get(0), env),
                            null, -1, -1));
                    case "last_stand" -> out.add(new Effect("last_stand", -1, 0, null, Prims.seatArg(g, a.get(0), env), -1));
                    case "kind_starting_life" -> out.add(new Effect("kind_starting_life", -1, Prims.intArg(g, a.get(1), env), null,
                            a.size() > 2 && a.get(2) != null ? Prims.seatArg(g, a.get(2), env) : -1, -1).with(Eval.expr(g, a.get(0), env)));
                    case "vampire_action_cost" -> out.add(new Effect("vampire_action_cost", Prims.cardArg(g, a.get(0), env),
                            Prims.intArg(g, a.get(1), env), null, -1, -1));
                    case "discard_action_replaced_at_unlock" -> out.add(new Effect("discard_action_replaced_at_unlock", -1, 0, null, -1, -1));
                    case "votes_against_cost" -> out.add(new Effect("votes_against_cost", Prims.cardArg(g, a.get(0), env),
                            Prims.intArg(g, a.get(1), env), a.size() > 2 && a.get(2) != null && Eval.bool(g, a.get(2), env) ? "younger" : null, -1, -1));
                    case "no_equipment_intercept", "no_pool_gain_own_turn" -> out.add(new Effect(inv.primitive().name(), -1, 0, null, -1, -1));
                    case "every_methuselah_votes" -> out.add(new Effect("every_methuselah_votes", -1, Prims.intArg(g, a.get(0), env),
                            null, -1, -1));
                    case "immune_to_tag" -> out.add(new Effect("immune_to_tag", Prims.cardArg(g, a.get(0), env), 0, null, -1, -1)
                            .with(String.valueOf(Eval.expr(g, a.get(1), env))));
                    case "immune_to_named" -> out.add(new Effect("immune_to_named", Prims.cardArg(g, a.get(0), env), 0,
                            String.valueOf(Eval.expr(g, a.get(1), env)), -1, -1));
                    case "clan_intercept" -> out.add(new Effect("clan_intercept", Prims.cardArg(g, a.get(0), env),
                            Prims.intArg(g, a.get(2), env), String.valueOf(Eval.expr(g, a.get(1), env)), -1, -1));
                    case "cannot_be_blocked_by_counters" -> out.add(new Effect("cannot_be_blocked_by_counters",
                            Prims.cardArg(g, a.get(0), env), 0, String.valueOf(Eval.expr(g, a.get(1), env)),
                            Prims.seatArg(g, a.get(2), env), -1));
                    case "discipline_cards_no_capacity" -> out.add(new Effect("discipline_cards_no_capacity",
                            Prims.cardArg(g, a.get(0), env), 0, null, -1, -1));
                    case "sterile", "any_circle", "torpor_instead_of_blood_hunt", "double_blood_costs", "coin_dodge", "must_hunt", "cannot_hunt", "damage_reduction",
                         "retainer_damage_reduction", "delayed_discipline_replacement", "reactions_not_replaced" -> out.add(new Effect(inv.primitive().name(),
                            Prims.cardArg(g, a.get(0), env), a.size() > 1 && a.get(1) != null
                            && List.of("damage_reduction", "retainer_damage_reduction").contains(inv.primitive().name())
                            ? Prims.intArg(g, a.get(1), env) : 0, null, -1, -1));
                    case "discipline_card_cost" -> out.add(new Effect("discipline_card_cost", Prims.cardArg(g, a.get(0), env),
                            Prims.intArg(g, a.get(1), env), null, -1, -1, null,
                            a.size() > 2 && a.get(2) != null && Eval.bool(g, a.get(2), env) ? "superior_only" : null));
                    // kind rides in except
                    // the kind rides in except, the Methuselah it is against in player
                    case "announce_cost" -> out.add(new Effect("announce_cost", Prims.cardArg(g, a.get(0), env),
                            Prims.intArg(g, a.get(1), env), null,
                            a.size() > 3 && a.get(3) != null ? Prims.seatArg(g, a.get(3), env) : -1, -1,
                            a.size() > 2 && a.get(2) != null ? String.valueOf(Eval.expr(g, a.get(2), env)) : null,
                            a.size() > 4 && a.get(4) != null && Eval.bool(g, a.get(4), env) ? "not_hunt_or_combat" : null));
                    case "action_cost" -> out.add(new Effect("action_cost", Prims.cardArg(g, a.get(0), env),
                            Prims.intArg(g, a.get(1), env), null, -1, -1,
                            a.size() > 3 && a.get(3) != null && Eval.bool(g, a.get(3), env) ? "directed"
                                    // "other non-hunt actions cost her an additional blood" (Black Annis), "pool" (Lorrie)
                                    : a.size() > 4 && a.get(4) != null && Eval.bool(g, a.get(4), env)
                                    ? (a.size() > 5 && a.get(5) != null && Eval.bool(g, a.get(5), env) ? "non_hunt_pool" : "non_hunt")
                                    : a.size() > 2 && a.get(2) != null ? String.valueOf(Eval.expr(g, a.get(2), env)) : null, null));
                    case "rescue_cost" -> out.add(new Effect("rescue_cost",
                            a.size() > 2 && a.get(2) != null ? Prims.cardArg(g, a.get(2), env) : -1,
                            Prims.intArg(g, a.get(0), env), null, -1,
                            a.size() > 3 && a.get(3) != null ? Prims.cardArg(g, a.get(3), env) : -1,
                            null, a.size() > 1 && a.get(1) != null && Eval.bool(g, a.get(1), env) ? "older_only"
                            : a.size() > 4 && a.get(4) != null && Eval.bool(g, a.get(4), env) ? "non_tremere" : null));
                    case "no_more" -> out.add(new Effect("no_more", -1, 0, String.valueOf(Eval.expr(g, a.get(0), env)), -1, -1));
                    case "no_blood_hunt" -> out.add(new Effect("no_blood_hunt", Prims.cardArg(g, a.get(0), env), 0, null, -1, -1,
                            null, a.size() > 1 && a.get(1) != null && Eval.bool(g, a.get(1), env) ? "younger_victim_only" : null));
                    case "kind_cost" -> out.add(new Effect("kind_cost", Prims.cardArg(g, a.get(0), env), Prims.intArg(g, a.get(2), env),
                            (String) Eval.expr(g, a.get(1), env), -1,
                            a.size() > 6 && a.get(6) != null && Eval.bool(g, a.get(6), env) ? 1 : -1,
                            a.size() > 5 && a.get(5) != null && Eval.bool(g, a.get(5), env) ? "actions_only" : null,
                            a.size() > 4 && a.get(4) != null ? String.valueOf(Eval.expr(g, a.get(4), env)).replace("#", "") : null, -1,
                            a.size() > 3 && a.get(3) != null ? (String) Eval.expr(g, a.get(3), env) : null));
                    case "targeting_cost" -> out.add(new Effect("targeting_cost", Prims.cardArg(g, a.get(0), env),
                            Prims.intArg(g, a.get(2), env), String.valueOf(Eval.expr(g, a.get(1), env)),
                            a.size() > 3 && a.get(3) != null ? Prims.seatArg(g, a.get(3), env) : -1, -1));
                    // the Disciplines ride in value
                    case "opposing_discipline_cost" -> out.add(new Effect("opposing_discipline_cost", Prims.cardArg(g, a.get(0), env),
                            Prims.intArg(g, a.get(1), env), null, -1, -1).with(a.size() > 3 && a.get(3) != null
                            ? List.of(Eval.expr(g, a.get(2), env), Eval.expr(g, a.get(3), env)) : List.of(Eval.expr(g, a.get(2), env))));
                    case "retarget_cost" -> out.add(new Effect("retarget_cost", -1, Prims.intArg(g, a.get(0), env), null, -1,
                            a.size() > 1 && a.get(1) != null && Eval.bool(g, a.get(1), env) ? 1 : -1));
                    case "plain_equipment_cost" -> out.add(new Effect("plain_equipment_cost", -1, Prims.intArg(g, a.get(1), env),
                            null, Prims.seatArg(g, a.get(0), env), -1));
                    case "play_from_ash_heaps" -> out.add(new Effect("play_from_ash_heaps", Prims.cardArg(g, a.get(0), env), 0, null,
                            -1, -1).with(Eval.expr(g, a.get(1), env)));
                    case "clan_requirement_cost" -> out.add(new Effect("clan_requirement_cost", Prims.cardArg(g, a.get(0), env),
                            Prims.intArg(g, a.get(2), env), String.valueOf(Eval.expr(g, a.get(1), env)), -1, -1, null,
                            a.size() > 4 && a.get(4) != null && Eval.bool(g, a.get(4), env) ? "blood_only" : null, -1,
                            a.size() > 3 && a.get(3) != null ? Eval.expr(g, a.get(3), env) : null));
                    case "sect_requirement_cost" -> out.add(new Effect("sect_requirement_cost", -1, Prims.intArg(g, a.get(2), env),
                            String.valueOf(Eval.expr(g, a.get(1), env)), Prims.seatArg(g, a.get(0), env), -1));
                    case "blood_hunt_votes_on" -> out.add(new Effect("blood_hunt_votes_on", Prims.cardArg(g, a.get(0), env),
                            Prims.intArg(g, a.get(1), env), null, -1, -1));
                    case "damage_taken_bonus" -> out.add(new Effect("damage_taken_bonus", Prims.cardArg(g, a.get(0), env),
                            Prims.intArg(g, a.get(1), env), null, -1, -1));
                    case "edge_votes" -> out.add(new Effect(inv.primitive().name(), -1, Prims.intArg(g, a.get(0), env),
                            null, a.size() > 1 && a.get(1) != null ? ((Eval.Meth) Eval.expr(g, a.get(1), env)).seat() : -1, -1));
                    case "card_votes" -> out.add(new Effect("card_votes", -1, Prims.intArg(g, a.get(1), env), null,
                            ((Eval.Meth) Eval.expr(g, a.get(0), env)).seat(), -1));
                    case "combat_acting_swapped" -> out.add(new Effect("combat_acting_swapped", Prims.cardArg(g, a.get(0), env), 0,
                            null, -1, -1));
                    case "become_anarch_cost" -> out.add(new Effect("become_anarch_cost", -1, Prims.intArg(g, a.get(1), env),
                            null, Prims.seatArg(g, a.get(0), env), -1));
                    // the capacity rides in amount, the intercept in target
                    case "blocks_as_vampire" -> out.add(new Effect("blocks_as_vampire", Prims.cardArg(g, a.get(0), env),
                            Prims.intArg(g, a.get(1), env), null, -1, Prims.intArg(g, a.get(2), env)));
                    case "retainer_damage" -> out.add(new Effect("retainer_damage", Prims.cardArg(g, a.get(0), env),
                            Prims.intArg(g, a.get(1), env), null, -1, -1));
                    case "damage_at_strike_resolution" -> out.add(new Effect("damage_at_strike_resolution",
                            Prims.cardArg(g, a.get(0), env), Prims.intArg(g, a.get(1), env), null, -1, -1,
                            a.size() > 2 && a.get(2) != null && Eval.bool(g, a.get(2), env) ? "close" : null,
                            a.size() > 3 && a.get(3) != null && Eval.bool(g, a.get(3), env) ? "burn_weapon" : null,
                            env.get("self") instanceof Eval.CardRef self ? self.iid() : -1));
                    // "his strikes with melee weapons cannot be dodged" (Elihu): melee_only rides in except
                    case "undodgeable_strikes" -> out.add(new Effect("undodgeable_strikes", Prims.cardArg(g, a.get(0), env), 0,
                            null, -1, -1, a.size() > 1 && a.get(1) != null && Eval.bool(g, a.get(1), env) ? "melee" : null, null));
                    // the tag rides in except
                    case "cannot_play_tagged" -> out.add(new Effect("cannot_play_tagged", Prims.cardArg(g, a.get(0), env), 0,
                            null, -1, -1, String.valueOf(Eval.expr(g, a.get(1), env)).replace("#", ""), null));
                    case "cannot_play_strike_cards", "cannot_strike", "no_additional_strikes" -> out.add(new Effect(inv.primitive().name(),
                            Prims.cardArg(g, a.get(0), env), 0, null, -1, -1));
                    case "only_hand_strikes" -> out.add(new Effect("only_hand_strikes", -1, 0, null, -1, -1));
                    case "cannot_block_vampires", "cannot_be_blocked_by_younger", "long_range_each_round" -> out.add(new Effect(
                            inv.primitive().name(), Prims.cardArg(g, a.get(0), env), 0, null, -1, -1));
                    // the age restriction rides in except
                    // vampires_only rides in value
                    case "blocker_cost" -> out.add(new Effect("blocker_cost", Prims.cardArg(g, a.get(0), env),
                            Prims.intArg(g, a.get(1), env), null, -1, -1,
                            a.size() > 2 && a.get(2) != null && Eval.bool(g, a.get(2), env) ? "age" : null, null)
                            .with(a.size() > 3 && a.get(3) != null && Eval.bool(g, a.get(3), env) ? "vampires" : null));
                    // "vampires with capacity less than 7" (Redcap Wilder) rides in target
                    // allies_too rides in cardName (Transcendent Laibon: "allies and younger vampires must burn 1 blood or life")
                    case "block_cost" -> out.add(new Effect(inv.primitive().name(), Prims.cardArg(g, a.get(0), env),
                            Prims.intArg(g, a.get(1), env),
                            a.size() > 7 && a.get(7) != null && Eval.bool(g, a.get(7), env) ? "allies" : null,
                            a.size() > 8 && a.get(8) != null ? Prims.seatArg(g, a.get(8), env) : -1, a.size() > 5 && a.get(5) != null ? Prims.intArg(g, a.get(5), env) : -1,
                            a.size() > 2 && a.get(2) != null && Eval.bool(g, a.get(2), env) ? "age"
                                    : a.size() > 3 && a.get(3) != null && Eval.bool(g, a.get(3), env) ? "partial" : null,
                            a.size() > 6 && a.get(6) != null ? String.valueOf(Eval.expr(g, a.get(6), env)) : null)
                            .with(a.size() > 4 && a.get(4) != null ? Eval.expr(g, a.get(4), env) : null));
                    // "any vampire you control may play cards that require Necromancy at the basic level, with the cost
                    // increased by 1 blood" (Phagian)
                    case "discipline_basic_for" -> out.add(new Effect("discipline_basic_for",
                            a.size() > 3 && a.get(3) != null ? Prims.cardArg(g, a.get(3), env) : -1, Prims.intArg(g, a.get(2), env), null,
                            Prims.seatArg(g, a.get(0), env), -1).with(Eval.expr(g, a.get(1), env)));
                    case "double_votes", "play_as_vampire_from_card", "strikes_only_dodge_or_end" -> out.add(new Effect(inv.primitive().name(),
                            Prims.cardArg(g, a.get(0), env), 0, null, -1, -1));
                    case "ignore_votes_for_title" -> out.add(new Effect("ignore_votes_for_title", -1, 0,
                            String.valueOf(Eval.expr(g, a.get(0), env)), -1, -1));
                    case "capacity_for_others" -> out.add(new Effect("capacity_for_others", Prims.cardArg(g, a.get(0), env),
                            Prims.intArg(g, a.get(1), env), null, -1, -1));
                    case "chosen_discipline_level" -> out.add(new Effect("chosen_discipline_level", Prims.cardArg(g, a.get(0), env), 0,
                            null, -1, -1).with(Prims.cardArg(g, a.get(1), env)));
                    case "extra_striker" -> out.add(new Effect("extra_striker", Prims.cardArg(g, a.get(0), env), 0, null, -1,
                            Prims.cardArg(g, a.get(1), env)));
                    case "discards_to_library" -> out.add(new Effect("discards_to_library", -1, 0, null, Prims.seatArg(g, a.get(0), env), -1));
                    case "contest_in_blood" -> out.add(new Effect("contest_in_blood", Prims.cardArg(g, a.get(1), env), 0, null,
                            Prims.seatArg(g, a.get(0), env), -1));
                    case "open_hand" -> out.add(new Effect("open_hand", -1, 0, null, Prims.seatArg(g, a.get(0), env), -1));
                    case "sees_hands" -> out.add(new Effect("sees_hands", -1, 0, null, Prims.seatArg(g, a.get(0), env), -1));
                    case "votes_with" -> out.add(new Effect("votes_with", Prims.cardArg(g, a.get(0), env), 0,
                            String.valueOf(Eval.expr(g, a.get(1), env)), -1, -1));
                    case "contest_cost" -> out.add(new Effect("contest_cost", -1, Prims.intArg(g, a.get(1), env), null,
                            Prims.seatArg(g, a.get(0), env), -1));
                    case "block_any_seat" -> out.add(new Effect("block_any_seat", Prims.cardArg(g, a.get(0), env), 0, null, -1, -1));
                    // the viewer, whose zone, and which ("library" or "crypt")
                    case "sees_top" -> out.add(new Effect("sees_top", -1, 0, (String) Eval.expr(g, a.get(2), env),
                            Prims.seatArg(g, a.get(0), env), Prims.seatArg(g, a.get(1), env)));
                    case "cannot_gain_edge" -> out.add(new Effect("cannot_gain_edge", -1, 0, null, Prims.seatArg(g, a.get(0), env), -1));
                    // the clan rides in cardName
                    case "cannot_block_clan" -> out.add(new Effect("cannot_block_clan", Prims.cardArg(g, a.get(0), env),
                            0, String.valueOf(Eval.expr(g, a.get(1), env)), -1, -1));
                    // younger_only rides in amount
                    case "cannot_be_blocked_by_clan" -> out.add(new Effect("cannot_be_blocked_by_clan", Prims.cardArg(g, a.get(0), env),
                            a.size() > 2 && a.get(2) != null && Eval.bool(g, a.get(2), env) ? 1 : 0,
                            String.valueOf(Eval.expr(g, a.get(1), env)), -1, -1));
                    case "directed_stealth" -> out.add(new Effect("directed_stealth", -1, Prims.intArg(g, a.get(0), env), null, -1, -1));
                    case "sect_intercept" -> out.add(new Effect("sect_intercept", -1, Prims.intArg(g, a.get(1), env),
                            String.valueOf(Eval.expr(g, a.get(0), env)), -1, -1));
                    case "clan_blood_cost_change" -> out.add(new Effect("clan_blood_cost_change", -1, Prims.intArg(g, a.get(1), env),
                            String.valueOf(Eval.expr(g, a.get(0), env)),
                            a.size() > 3 && a.get(3) != null ? Prims.seatArg(g, a.get(3), env) : -1, -1, null, null, -1,
                            a.size() > 2 && a.get(2) != null ? Eval.expr(g, a.get(2), env) : null));
                    case "only_card_actions" -> out.add(new Effect("only_card_actions", Prims.cardArg(g, a.get(0), env), 0, null, -1,
                            Prims.cardArg(g, a.get(1), env)));
                    case "no_target_change" -> out.add(new Effect("no_target_change", -1, 0, null, -1, -1));
                    case "edge_from_bleed" -> out.add(new Effect("edge_from_bleed", -1, 0, null, Prims.seatArg(g, a.get(0), env), -1));
                    case "every_hand_size" -> out.add(new Effect("every_hand_size", -1, Prims.intArg(g, a.get(0), env), null, -1, -1));
                    case "no_votes_against_with_counters" -> out.add(new Effect("no_votes_against_with_counters", -1, 0,
                            String.valueOf(Eval.expr(g, a.get(0), env)), -1, -1));
                    case "damage_reduction_from_clan" -> out.add(new Effect("damage_reduction_from_clan", Prims.cardArg(g, a.get(0), env),
                            0, String.valueOf(Eval.expr(g, a.get(1), env)), -1, -1));
                    case "immune_to_damage_from_kind" -> out.add(new Effect("immune_to_damage_from_kind", Prims.cardArg(g, a.get(0), env),
                            0, String.valueOf(Eval.expr(g, a.get(1), env)), -1, -1));
                    // the capacity rides in target
                    // "titled vampires get +1 bleed against you" (Freddy Gage): titled rides in cardName
                    // the stealth rides in target
                    case "bleed_bonus_vs" -> out.add(new Effect("bleed_bonus_vs", Prims.cardArg(g, a.get(0), env),
                            Prims.intArg(g, a.get(2), env), null, Prims.seatArg(g, a.get(1), env), Prims.intArg(g, a.get(3), env)));
                    case "bleed_against" -> out.add(new Effect("bleed_against", -1, Prims.intArg(g, a.get(2), env),
                            a.size() > 4 && a.get(4) != null && Eval.bool(g, a.get(4), env) ? "titled" : null,
                            Prims.seatArg(g, a.get(0), env), Prims.intArg(g, a.get(1), env))
                            .with(a.size() > 3 && a.get(3) != null ? Eval.expr(g, a.get(3), env) : null));
                    // the title rides in cardName
                    case "title_votes" -> out.add(new Effect("title_votes", -1, Prims.intArg(g, a.get(1), env),
                            String.valueOf(Eval.expr(g, a.get(0), env)), -1, -1));
                    // the clan rides in cardName
                    case "off_turn_actions" -> out.add(new Effect("off_turn_actions", -1, 0,
                            String.valueOf(Eval.expr(g, a.get(0), env)), -1, -1));
                    case "no_action_lock" -> out.add(new Effect("no_action_lock", Prims.cardArg(g, a.get(0), env), 0, null, -1, -1,
                            String.valueOf(Eval.expr(g, a.get(1), env)), null));
                    case "may_block_actions_on" -> out.add(new Effect("may_block_actions_on", Prims.cardArg(g, a.get(0), env), 0,
                            String.valueOf(Eval.expr(g, a.get(1), env)), -1, -1));
                    // the card rides in target
                    case "clan_and_sect_from" -> out.add(new Effect("clan_and_sect_from", Prims.cardArg(g, a.get(0), env), 0, null,
                            -1, Prims.cardArg(g, a.get(1), env)));
                    // at_long_range rides in "by"
                    case "strike_damage" -> out.add(new Effect("strike_damage", Prims.cardArg(g, a.get(0), env),
                            Prims.intArg(g, a.get(1), env), null, -1, -1,
                            a.size() > 4 && a.get(4) != null && Eval.bool(g, a.get(4), env) ? "hand"
                                    : a.size() > 5 && a.get(5) != null && Eval.bool(g, a.get(5), env) ? "melee"
                                    : a.size() > 6 && a.get(6) != null && Eval.bool(g, a.get(6), env) ? "ranged"
                                    : a.size() > 7 && a.get(7) != null && Eval.bool(g, a.get(7), env) ? "gun"
                                    : a.size() > 8 && a.get(8) != null && Eval.bool(g, a.get(8), env) ? "weapon" : null,
                            a.size() > 2 && a.get(2) != null && Eval.bool(g, a.get(2), env) ? "long" : null)
                            .with(a.size() > 3 && a.get(3) != null ? Eval.expr(g, a.get(3), env) : null));
                    // aggravated rides in "by"
                    case "weapon_damage" -> out.add(new Effect("weapon_damage", Prims.cardArg(g, a.get(0), env),
                            Prims.intArg(g, a.get(1), env), null, -1, -1, null,
                            a.size() > 2 && a.get(2) != null && Eval.bool(g, a.get(2), env) ? "aggravated" : null));
                    case "no_replacement_while_unlocked" -> out.add(new Effect("no_replacement_while_unlocked",
                            Prims.cardArg(g, a.get(0), env), 1, null, -1, -1));
                    case "no_replacement_in_minion_phase" -> out.add(new Effect("no_replacement_in_minion_phase", -1, 1, null,
                            Prims.seatArg(g, a.get(0), env), -1));
                    case "draw_extra_on_replace" -> out.add(new Effect("draw_extra_on_replace", -1, 1, null,
                            Prims.seatArg(g, a.get(0), env), -1));
                    case "burn_after_strike" -> out.add(new Effect("burn_after_strike", Prims.cardArg(g, a.get(0), env), 0, null, -1, -1));
                    // aggravated rides in "by"
                    case "damage_once_each_round" -> out.add(new Effect("damage_once_each_round", Prims.cardArg(g, a.get(0), env),
                            0, null, -1, -1, null,
                            a.size() > 1 && a.get(1) != null && Eval.bool(g, a.get(1), env) ? "aggravated" : null));
                    // increasing rides in "by"
                    // opposing: only the minion in combat with it, after_first: from the second round (Petaniqua)
                    case "damage_before_range" -> out.add(new Effect("damage_before_range",
                            a.size() > 2 && a.get(2) != null ? Prims.cardArg(g, a.get(2), env) : -1, Prims.intArg(g, a.get(0), env), null,
                            -1, -1, a.size() > 3 && a.get(3) != null && Eval.bool(g, a.get(3), env) ? "after_first" : null,
                            a.size() > 1 && a.get(1) != null && Eval.bool(g, a.get(1), env) ? "increasing" : null));
                    case "press_step_damage", "press_step_burn" -> out.add(new Effect(inv.primitive().name(), Prims.cardArg(g, a.get(0), env),
                            Prims.intArg(g, a.get(1), env), null, -1, -1));
                    // with a minion: only the damage inflicted on that vampire by its opponent, environmental damage aside (Selena)
                    case "aggravated_combat_damage" -> out.add(new Effect("aggravated_combat_damage",
                            !a.isEmpty() && a.get(0) != null ? Prims.cardArg(g, a.get(0), env) : -1, 0, null, -1, -1));
                    // vampires_only rides in "by"
                    case "actions_stealth" -> out.add(new Effect("actions_stealth", -1, Prims.intArg(g, a.get(1), env), null,
                            Prims.seatArg(g, a.get(0), env), -1, null,
                            a.size() > 2 && a.get(2) != null && Eval.bool(g, a.get(2), env) ? "vampires" : null));
                    case "immune_to_damage_from" -> out.add(new Effect("immune_to_damage_from", Prims.cardArg(g, a.get(0), env), 0,
                            null, -1, Prims.cardArg(g, a.get(1), env)));
                    case "unlock_blood_cost" -> out.add(new Effect("unlock_blood_cost", Prims.cardArg(g, a.get(0), env),
                            Prims.intArg(g, a.get(1), env), null, -1, -1));
                    case "tag_pool_cost" -> {
                        Effect e = new Effect("tag_pool_cost", -1, Prims.intArg(g, a.get(1), env),
                                String.valueOf(Eval.expr(g, a.get(0), env)).replace("#", ""),
                                a.size() > 2 && a.get(2) != null ? Prims.seatArg(g, a.get(2), env) : -1, -1);
                        out.add(e);
                        if (a.size() > 3 && a.get(3) != null && Eval.bool(g, a.get(3), env)) {
                            // "1 less blood or pool": the blood cost too (Therbold Realty, LSJ 20080107)
                            out.add(new Effect("tag_blood_cost", -1, e.amount(), e.cardName(), e.player(), -1));
                        }
                    }
                    case "unlock_cost_off_turn" -> out.add(new Effect("unlock_cost_off_turn", Prims.cardArg(g, a.get(0), env),
                            Prims.intArg(g, a.get(1), env), null, -1, -1));
                    case "player_bleed" -> out.add(new Effect("player_bleed", -1, Prims.intArg(g, a.get(1), env), null,
                            Prims.seatArg(g, a.get(0), env), -1));
                    case "clan_discipline" -> out.add(new Effect("clan_discipline", -1, 0, String.valueOf(Eval.expr(g, a.get(0), env)),
                            -1, -1).with(Eval.expr(g, a.get(1), env)));
                    case "cannot_block_player" -> out.add(new Effect("cannot_block_player", Prims.cardArg(g, a.get(0), env), 0, null,
                            Prims.seatArg(g, a.get(1), env), -1));
                    case "no_cards_requiring_title" -> out.add(new Effect("no_cards_requiring_title", Prims.cardArg(g, a.get(0), env), 0,
                            a.size() > 1 && a.get(1) != null ? String.valueOf(Eval.expr(g, a.get(1), env)) : null, -1, -1));
                    case "no_more_named" -> out.add(new Effect("no_more_named", -1, 0, String.valueOf(Eval.expr(g, a.get(0), env)), -1, -1));
                    case "cannot_play_named" -> out.add(new Effect("cannot_play_named", Prims.cardArg(g, a.get(0), env), 0,
                            String.valueOf(Eval.expr(g, a.get(1), env)), -1, -1));
                    case "spent_blood_to_card" -> out.add(new Effect("spent_blood_to_card", Prims.cardArg(g, a.get(0), env), 0, null, -1,
                            Prims.cardArg(g, a.get(1), env)).with(java.util.Arrays.asList(Eval.expr(g, a.get(2), env),
                            a.size() > 3 && a.get(3) != null ? Eval.expr(g, a.get(3), env) : null)));
                    case "blood_hunt_votes_against" -> out.add(new Effect("blood_hunt_votes_against",
                            a.size() > 1 && a.get(1) != null ? Prims.cardArg(g, a.get(1), env) : -1, Prims.intArg(g, a.get(0), env),
                            null, -1, -1));
                    case "cannot_react_to" -> out.add(new Effect("cannot_react_to", Prims.cardArg(g, a.get(0), env), 0, null, -1,
                            Prims.cardArg(g, a.get(1), env)));
                    case "cannot_block_minion" -> out.add(new Effect("cannot_block_minion", Prims.cardArg(g, a.get(0), env), 0,
                            null, -1, Prims.cardArg(g, a.get(1), env)));
                    // no Methuselah named: it cannot bleed at all (Caiaphas Smith)
                    case "cannot_bleed" -> out.add(new Effect("cannot_bleed", Prims.cardArg(g, a.get(0), env), 0, null,
                            a.size() > 1 && a.get(1) != null ? Prims.seatArg(g, a.get(1), env) : ANY_SEAT, -1));
                    case "acting_reaction_cost" -> out.add(new Effect("acting_reaction_cost", Prims.cardArg(g, a.get(0), env),
                            Prims.intArg(g, a.get(1), env),
                            a.size() > 3 && a.get(3) != null && Eval.bool(g, a.get(3), env) ? "intercept" : null, -1, -1).with(a.size() > 2 && a.get(2) != null ? Eval.expr(g, a.get(2), env) : null));
                    case "linked_discipline" -> out.add(new Effect("linked_discipline", -1, 0, String.valueOf(Eval.expr(g, a.get(0), env)),
                            -1, -1).with(java.util.Arrays.asList(Eval.expr(g, a.get(1), env), Eval.expr(g, a.get(2), env))));
                    case "master_cost" -> out.add(new Effect("master_cost", -1, Prims.intArg(g, a.get(1), env), null,
                            Prims.seatArg(g, a.get(0), env), -1));
                    // the Discipline in value, the card type in except
                    case "cannot_play_discipline_cards" -> out.add(new Effect("cannot_play_discipline_cards", Prims.cardArg(g, a.get(0), env),
                            0, null, -1, -1, a.size() > 2 && a.get(2) != null ? String.valueOf(Eval.expr(g, a.get(2), env)) : null, null, -1,
                            a.size() > 1 && a.get(1) != null ? Eval.expr(g, a.get(1), env) : null));
                    case "discipline_as_superior" -> out.add(new Effect("discipline_as_superior", Prims.cardArg(g, a.get(0), env), 0,
                            null, -1, -1, null, null, -1, Eval.expr(g, a.get(1), env)));
                    case "as_any_clan_and_sect" -> out.add(new Effect("as_any_clan_and_sect", Prims.cardArg(g, a.get(0), env),
                            a.size() > 1 && a.get(1) != null && Eval.bool(g, a.get(1), env) ? 1 : 0, null, -1, -1, null, null, -1,
                            a.size() > 2 && a.get(2) != null && Eval.bool(g, a.get(2), env) ? "traits"
                                    : a.size() > 3 && a.get(3) != null && Eval.bool(g, a.get(3), env) ? "titles" : null));
                    // named rides in cardName, from_ash_heap in by (Imperator)
                    case "play_as_title" -> out.add(new Effect("play_as_title", Prims.cardArg(g, a.get(0), env),
                            a.size() > 5 && a.get(5) != null ? Prims.intArg(g, a.get(5), env) : 0,
                            a.size() > 3 && a.get(3) != null ? String.valueOf(Eval.expr(g, a.get(3), env)) : null, -1,
                            a.size() > 2 && a.get(2) != null ? Prims.cardArg(g, a.get(2), env) : -1,
                            a.size() > 6 && a.get(6) != null && Eval.bool(g, a.get(6), env) ? "action_only" : null,
                            a.size() > 4 && a.get(4) != null && Eval.bool(g, a.get(4), env) ? "ash" : null, -1,
                            String.valueOf(Eval.expr(g, a.get(1), env))));
                    case "recruit_as_if" -> out.add(new Effect("recruit_as_if", Prims.cardArg(g, a.get(0), env), 0, null, -1, -1)
                            .with(Eval.expr(g, a.get(1), env)));
                    case "cannot_take_undirected_actions", "must_diablerise", "only_diablerie", "blocks_as_ally", "steals_burning_allies" -> out.add(new Effect(
                            inv.primitive().name(), Prims.cardArg(g, a.get(0), env), 0, null, -1, -1));
                    case "play_as_clan", "play_as_sect" -> out.add(new Effect(inv.primitive().name(), Prims.cardArg(g, a.get(0), env), 0,
                            null, -1, -1, null, null, -1, String.valueOf(Eval.expr(g, a.get(1), env))));
                    case "forces_withdrawal" -> out.add(new Effect("forces_withdrawal", -1, 0, null, Prims.seatArg(g, a.get(0), env), -1));
                    case "prevention_bonus" -> out.add(new Effect("prevention_bonus", Prims.cardArg(g, a.get(0), env),
                            Prims.intArg(g, a.get(1), env), null, -1, -1));
                    case "disciplines_of" -> out.add(new Effect("disciplines_of", Prims.cardArg(g, a.get(0), env),
                            0, null, -1, Prims.cardArg(g, a.get(1), env)));
                    case "chosen_disciplines_superior" -> out.add(new Effect("chosen_disciplines_superior", Prims.cardArg(g, a.get(0), env),
                            0, null, -1, Prims.cardArg(g, a.get(1), env)));
                    case "contest_paid_by" -> out.add(new Effect("contest_paid_by", -1, 0, null, Prims.seatArg(g, a.get(1), env),
                            Prims.cardArg(g, a.get(0), env)));
                    case "reflect_damage" -> out.add(new Effect("reflect_damage", Prims.cardArg(g, a.get(0), env),
                            a.size() > 1 && a.get(1) != null && Eval.bool(g, a.get(1), env) ? 1 : 0, null, -1, -1)
                            .with(a.size() > 2 && a.get(2) != null && Eval.bool(g, a.get(2), env) ? "inflict" : null));
                    case "strike_tax" -> out.add(new Effect("strike_tax", Prims.cardArg(g, a.get(0), env),
                            Prims.intArg(g, a.get(1), env), null, -1, -1));
                    case "expiate", "title_yields_contest" -> out.add(new Effect(inv.primitive().name(), Prims.cardArg(g, a.get(0), env),
                            0, null, -1, -1));
                    case "unmet_power" -> out.add(new Effect("unmet_power", -1, 0, null, -1, -1));
                    case "discard_action_cost" -> out.add(new Effect("discard_action_cost", -1, Prims.intArg(g, a.get(1), env), null,
                            Prims.seatArg(g, a.get(0), env), -1));
                    // against: only strikes against that minion (Lucian, the Perfect), kept as target
                    case "strike_cost" -> out.add(new Effect("strike_cost", Prims.cardArg(g, a.get(0), env),
                            Prims.intArg(g, a.get(1), env), null, -1,
                            a.size() > 2 && a.get(2) != null ? Prims.cardArg(g, a.get(2), env) : -1));
                    case "no_votes_against" -> out.add(new Effect("no_votes_against", Prims.cardArg(g, a.get(0), env), 0,
                            String.valueOf(Eval.expr(g, a.get(1), env)), -1, -1));
                    case "block_library_cost" -> out.add(new Effect("block_library_cost", Prims.cardArg(g, a.get(0), env), 0, null,
                            -1, -1));
                    case "life_from_bearer", "cannot_block_older", "cannot_cancel_frenzy", "life_steal_backlash" -> out.add(new Effect(
                            inv.primitive().name(), Prims.cardArg(g, a.get(0), env), 0, null, -1, -1));
                    case "damage_cap" -> out.add(new Effect("damage_cap", Prims.cardArg(g, a.get(0), env),
                            Prims.intArg(g, a.get(1), env), null, -1, -1));
                    // the holder's stored cards' names: copies of them are played with their Disciplines superior (Inceptor)
                    case "stored_names_as_superior" -> out.add(new Effect("stored_names_as_superior", Prims.cardArg(g, a.get(0), env), 0,
                            null, -1, Prims.cardArg(g, a.get(1), env)));
                    case "no_replacement_while_acting" -> out.add(new Effect("no_replacement_while_acting", Prims.cardArg(g, a.get(0), env),
                            a.size() > 1 && a.get(1) != null && Eval.bool(g, a.get(1), env) ? 1 : 0, null, -1, -1));
                    case "cannot_use_weapons", "burn_instead_of_torpor", "held_in_torpor",
                         "gun_additional_strike" -> out.add(new Effect(inv.primitive().name(),
                            Prims.cardArg(g, a.get(0), env), 0, null, -1, -1));
                    // basic: only the basic bleed meets it (Elen Kamjian, ANK 20211009-2)
                    case "must_bleed" -> out.add(new Effect("must_bleed", Prims.cardArg(g, a.get(0), env),
                            a.size() > 1 && Boolean.TRUE.equals(a.get(1) == null ? null : Eval.expr(g, a.get(1), env)) ? 1 : 0, null, -1, -1));
                    case "press_to_continue_cost" -> out.add(new Effect("press_to_continue_cost", Prims.cardArg(g, a.get(0), env),
                            Prims.intArg(g, a.get(1), env), null, -1, -1));
                    case "weapon_cost" -> out.add(new Effect("weapon_cost", -1, Prims.intArg(g, a.get(0), env), null, -1, -1));
                    // the Discipline rides in value
                    case "untargetable_without" -> out.add(new Effect("untargetable_without", Prims.cardArg(g, a.get(0), env), 0,
                            null, -1, -1).with(Eval.expr(g, a.get(1), env)));
                    // close in amount, long in target
                    case "weapon_damage_by_range" -> out.add(new Effect("weapon_damage_by_range", Prims.cardArg(g, a.get(0), env),
                            Prims.intArg(g, a.get(1), env), null, -1, Prims.intArg(g, a.get(2), env)));
                    case "cannot_block", "does_not_unlock", "weapon_strikes_no_damage", "aggravated_hand_strikes",
                         "cannot_use_combat_ends", "no_votes_against_blood_hunt", "no_votes_for_blood_hunt", "cannot_diablerise", "immune_to_normal_damage", "immune_to_aggravated_damage", "immune_to_melee_weapons",
                         "cannot_play_action_cards", "cannot_play_reactions", "not_infernal", "gains_infernal", "becomes_red_list", "not_red_list", "gains_black_hand", "gains_seraph", "cannot_recruit", "cannot_employ",
                         "cannot_have_equipment", "cannot_act", "cannot_enter_combat", "no_hunt_blood", "cannot_end_by_press", "cannot_maneuver_to_long",
                         "cannot_maneuver_to_close", "cannot_press_to_continue", "cannot_press", "loses_title_benefit", "breaking_oath", "cannot_unlock", "guards_locations", "close_range_each_round", "aggravated_as_normal",
                         "cannot_vote", "no_block_lock", "edge_pool_to", "cannot_take_directed_actions", "cannot_gain_blood", "inflicts_no_damage", "cannot_play_superior",
                         "cannot_use_equipment", "cannot_use_melee_weapons", "cannot_use_ranged_strikes", "aggravated_melee_strikes", "cannot_play_cards", "maneuvers_presses_only",
                         "no_equipment_bleed", "immune_to_retainers" -> out.add(new Effect(inv.primitive().name(),
                            Prims.cardArg(g, a.get(0), env), 0, null, -1, -1));
                    // the city rides in "by" (Game.held)
                    case "title" -> out.add(new Effect("title", Prims.cardArg(g, a.get(0), env), 0,
                            String.valueOf(Eval.expr(g, a.get(1), env)), -1, -1, null,
                            a.size() > 2 && a.get(2) != null ? (String) Eval.expr(g, a.get(2), env) : null));
                    case "capacity" -> out.add(new Effect("capacity", Prims.cardArg(g, a.get(0), env),
                            Prims.intArg(g, a.get(1), env), null, -1, -1));
                    case "diablerist_cannot_take" -> out.add(new Effect("diablerist_cannot_take", -1, 0, null, -1,
                            Prims.cardArg(g, a.get(0), env)));
                    case "cannot_be_blocked" -> out.add(new Effect("cannot_be_blocked", Prims.cardArg(g, a.get(0), env), 0,
                            null, -1, -1, a.get(1) == null ? null : (String) Eval.expr(g, a.get(1), env),
                            a.get(2) == null ? null : (String) Eval.expr(g, a.get(2), env)));
                    case "player_cannot_repeat_action" -> out.add(new Effect("player_cannot_repeat_action", -1, 0,
                            ((Eval.ActionKey) Eval.expr(g, a.get(1), env)).key(), Prims.seatArg(g, a.get(0), env), -1));
                    case "cannot_repeat_action" -> out.add(new Effect("cannot_repeat_action", Prims.cardArg(g, a.get(0), env),
                            0, ((Eval.ActionKey) Eval.expr(g, a.get(1), env)).key(), -1, -1));
                    // Anarchs: the Discipline rides in value
                    case "first_round_strikes" -> out.add(new Effect("first_round_strikes", Prims.cardArg(g, a.get(0), env), 0, null, -1, -1)
                            .with(a.size() > 1 && a.get(1) != null ? Eval.expr(g, a.get(1), env) : null));
                    case "steal_bonus" -> out.add(new Effect("steal_bonus", Prims.cardArg(g, a.get(0), env), Prims.intArg(g, a.get(1), env),
                            null, -1, -1).with(a.size() > 2 && a.get(2) != null ? Eval.expr(g, a.get(2), env) : null)
                            .withExcept(a.size() > 3 && a.get(3) != null && Eval.bool(g, a.get(3), env) ? "ranged" : null));
                    case "cannot_rescue", "combat_cards_replaced_at_unlock", "hold_cost", "not_mortal", "hunt_only" -> out.add(new Effect(
                            inv.primitive().name(), Prims.cardArg(g, a.get(0), env), 0, null, -1, -1));
                    case "gambit" -> out.add(new Effect("gambit", -1, 0, null, Prims.seatArg(g, a.get(0), env), -1));
                    case "must_strike_with" -> out.add(new Effect("must_strike_with", Prims.cardArg(g, a.get(0), env), 0, null, -1,
                            Prims.cardArg(g, a.get(1), env)));
                    case "equip_stealth" -> out.add(new Effect("equip_stealth", Prims.cardArg(g, a.get(0), env), Prims.intArg(g, a.get(1), env),
                            null, -1, -1));
                    case "hunt_stealth" -> out.add(new Effect("hunt_stealth", -1, Prims.intArg(g, a.get(0), env), null, -1, -1));
                    case "cost_change" -> out.add(new Effect("cost_change", -1, Prims.intArg(g, a.get(1), env),
                            (String) Eval.expr(g, a.get(0), env),
                            a.get(2) == null ? -1 : Prims.seatArg(g, a.get(2), env),
                            a.get(3) == null ? -1 : Prims.cardArg(g, a.get(3), env))
                            .with(a.size() > 4 && a.get(4) != null ? Prims.intArg(g, a.get(4), env) : null));
                    default -> {
                    }
                }
            }
        }
    }

    static int sum(Game g, Modifier.Stat stat, int minion) {
        String name = stat.name().toLowerCase(java.util.Locale.ROOT);
        int total = 0;
        for (Effect e : all(g)) {
            if (e.by() != null && name.equals("intercept") && e.primitive().equals(name) && e.minion() == minion
                    && (g.action == null || !is(g, e.by(), g.action.acting))) {
                continue; // intercept against a kind of acting minion only
            }
            if (e.primitive().equals(name) && e.minion() == minion) {
                if (name.equals("intercept") && e.source() >= 0 && g.action != null && !of(g, "no_equipment_intercept").isEmpty()
                        && CardRegistry.is(g.program(e.source()), com.github.enerccio.vtes.cards.CardType.EQUIPMENT)) {
                    continue; // "equipment cannot grant intercept this action" (Din of the Damned)
                }
                if (name.equals("bleed") && e.source() >= 0 && g.action != null && g.action.acting == minion
                        && e.source() != g.action.card && has(g, "no_equipment_bleed", minion)
                        && CardRegistry.is(g.program(e.source()), com.github.enerccio.vtes.cards.CardType.EQUIPMENT)) {
                    continue; // "no other equipment can increase the bleed amount of this action" (Camera Phone)
                }
                total += e.amount();
            }
        }
        return total;
    }

    private static boolean retainerOf(Game g, int card, java.util.Set<Integer> minions) {
        CardInstance c = g.card(card);
        return c.zone == Zone.ON_CARD && minions.contains(c.host)
                && CardRegistry.is(g.program(card), com.github.enerccio.vtes.cards.CardType.RETAINER);
    }

    /** A retainer that has lost its abilities (Stanislava): its abilities are not offered, its statics not read. */
    static boolean silenced(Game g, int card) {
        CardInstance c = g.card(card);
        if (of(g, "loses_abilities").stream().anyMatch(e -> e.minion() == card)) {
            return true;
        }
        if (has(g, "unusable_equipment", card)) {
            return true; // equipment that cannot be used yet (Gift of Bellona, Lucian's stolen equipment): no abilities
        }
        return c.zone == Zone.ON_CARD && retainerOf(g, card, java.util.Set.of(c.host)) && of(g, "retainers_lose_abilities").stream()
                .anyMatch(e -> e.minion() == c.host && (e.amount() == 0 || Eval.ofKind(g, card, "animal")));
    }

    /** Whether a static of that primitive applies to the minion (sterile, must_hunt, cannot_hunt, untargetable...). */
    static boolean has(Game g, String primitive, int minion) {
        // "Until the end of the game, the Blood Curse no longer prevents Assamites from committing diablerie" (Tajdid)
        if (primitive.equals("cannot_diablerise") && g.bloodCurseLifted && g.clans(minion).contains("Assamite")) {
            return false;
        }
        return possible(g, primitive) && all(g).stream().anyMatch(e -> e.primitive().equals(primitive) && e.minion() == minion);
    }

    /** The Blood Brother circle of a minion, chosen (New Blood) or printed; null when it has none (its own circle, p. 41). */
    static String circle(Game g, int minion) {
        CardInstance c = g.card(minion);
        if (c.circle != null) {
            return c.circle;
        }
        for (Effect e : of(g, "circle")) {
            if (e.minion() == minion) {
                return e.cardName();
            }
        }
        if (c.zone == Zone.UNCONTROLLED || g.readingStatics) {
            // a Blood Brother in the uncontrolled region is still of its printed circle (Unwholesome Bond [SAN]), and
            // so is one read by another static's condition, which sees no statics (Achilles' Heel, ENGINE-CONV-022)
            Ir.CardProgram p = g.find(minion).orElse(null);
            if (p != null && !p.modes().isEmpty()) {
                for (Ir.StaticEffect st : p.modes().getFirst().statics()) {
                    for (Ir.Invoke inv : Prims.invokes(st.body(), "circle")) {
                        if (inv.args().size() > 1 && inv.args().get(1) instanceof Ir.Const k && k.value() instanceof String name) {
                            return name;
                        }
                    }
                }
            }
        }
        return null;
    }

    /** The statics of that primitive. */
    static List<Effect> of(Game g, String primitive) {
        return possible(g, primitive) ? all(g).stream().filter(e -> e.primitive().equals(primitive)).toList() : List.of();
    }

    /** "This vampire cannot bleed you" (Minor Boon): no bleed of that Methuselah, nor one redirected to them (PIB 20130711). */
    /** A cannot_bleed with no Methuselah named: every Methuselah. */
    static final int ANY_SEAT = -2;

    static boolean cannotBleed(Game g, int minion, int seat) {
        return of(g, "cannot_bleed").stream().anyMatch(e -> e.minion() == minion && (e.player() == seat || e.player() == ANY_SEAT));
    }

    /** The two minions cannot be in combat together (Heaven's Gate on either; The Oath between them). */
    static boolean cannotFight(Game g, int a, int b) {
        return has(g, "cannot_enter_combat", a) || has(g, "cannot_enter_combat", b) || of(g, "cannot_enter_combat_with").stream()
                .anyMatch(e -> e.minion() == a && e.target() == b || e.minion() == b && e.target() == a);
    }

    static boolean cannotBlock(Game g, int minion) {
        return possible(g, "cannot_block") && all(g).stream().anyMatch(e -> e.primitive().equals("cannot_block") && e.minion() == minion);
    }

    /** Blood the minion burns to unlock (Whispers of the Nictuku), copies adding up. */
    static int unlockBloodCost(Game g, int minion) {
        return all(g).stream().filter(e -> e.primitive().equals("unlock_blood_cost") && e.minion() == minion)
                .mapToInt(Effect::amount).sum();
    }

    static boolean doesNotUnlock(Game g, int minion) {
        return possible(g, "does_not_unlock") && all(g).stream().anyMatch(e -> e.primitive().equals("does_not_unlock") && e.minion() == minion);
    }

    /** A lasting "cannot perform the same action again" on the minion (Change of Target). */
    static boolean cannotRepeat(Game g, int minion, String key) {
        return all(g).stream().anyMatch(e -> e.primitive().equals("cannot_repeat_action") && e.minion() == minion
                && e.cardName().equals(key)
                || e.primitive().equals("player_cannot_repeat_action") && e.player() == g.controller(minion)
                && e.cardName().equals(key));
    }

    /** Whether the minion is of the kind that a restriction names ({@code Catalog.MINION_KINDS}). */
    static boolean is(Game g, String kind, int minion) {
        boolean vampire = g.isVampire(minion);
        return is(g, kind, minion, vampire, vampire ? g.capacity(minion) : -1);
    }

    /** @param vampire  whether it counts as a vampire, with that capacity: a card may block as one, a vampire as an ally */
    private static boolean is(Game g, String kind, int minion, boolean vampire, int capacity) {
        return switch (kind) {
            case "vampires" -> vampire;
            case "allies" -> g.isAlly(minion);
            case "infernal" -> g.isMinion(minion) && g.infernal(minion);
            case "untitled" -> g.isMinion(minion) && g.title(minion) == null;
            case "titled_vampires" -> g.isVampire(minion) && g.title(minion) != null;
            case "non_mortal_allies" -> g.isAlly(minion) && !Eval.mortal(g, minion);
            case "non_zombie_allies" -> g.isAlly(minion) && !Eval.ofKind(g, minion, "zombie");
            case "monsters" -> g.isMinion(minion) && Eval.monster(g, minion);
            // "non-infernal vampires with capacity less than 6" (Notorious Brutality)
            case "small_noninfernal" -> vampire && capacity < 6 && !g.infernal(minion);
            case "small_monsters" -> vampire && capacity < 7 || g.isAlly(minion) && Eval.monster(g, minion) && CardPlays.poolCost(g.program(minion)) < 4;
            default -> throw new IllegalArgumentException("no kind of minion: " + kind);
        };
    }

    /** Whether {@code blocker} cannot block {@code minion}'s action of this kind (except: that kind can; by: only those). */
    static boolean cannotBeBlocked(Game g, int minion, String kind, int blocker) {
        // "the vampire with this card cannot block this acting vampire" (Blood Bond)
        if (of(g, "cannot_block_minion").stream().anyMatch(e -> e.minion() == blocker && e.target() == minion)) {
            return true;
        }
        // "this minion cannot block your minions" (Lesser Boon)
        if (of(g, "cannot_block_player").stream().anyMatch(e -> e.minion() == blocker && e.player() == g.controller(minion))) {
            return true;
        }
        // "the chosen minion cannot block Nosferatu until the end of the turn" (Destructive Secrets)
        if (g.isVampire(minion) && of(g, "cannot_block_clan").stream()
                .anyMatch(e -> e.minion() == blocker && g.clans(minion).contains(e.cardName()))) {
            return true;
        }
        // "no vampires of that clan may block the acting vampire for the remainder of the turn" (Clan Loyalty)
        if (g.isVampire(blocker) && of(g, "cannot_be_blocked_by_clan").stream()
                .anyMatch(e -> e.minion() == minion && g.clans(blocker).contains(e.cardName())
                        && (e.amount() == 0 || g.isVampire(minion) && g.capacity(blocker) < g.capacity(minion)))) {
            return true;
        }
        // a card blocking as a vampire counts as one, of its capacity (Unleash Hell's Fury)
        int asVampire = g.isMinion(blocker) ? -1 : g.blocksAsVampire(blocker);
        // "She may block as an ally" (Sonja Blue): vampires' block restrictions don't hold her back
        boolean vampire = g.isVampire(blocker) && !has(g, "blocks_as_ally", blocker) || asVampire >= 0;
        int capacity = asVampire >= 0 ? asVampire : vampire ? g.capacity(blocker) : -1;
        // "minions with any of your corruption counters cannot block him" (Nakhthorheb)
        for (Effect e : all(g)) {
            if (e.primitive().equals("cannot_be_blocked_by_counters") && e.minion() == minion && g.isMinion(blocker)
                    && g.card(blocker).kinds.getOrDefault(e.cardName() + "@" + e.player(), 0) > 0) {
                return true;
            }
        }
        return all(g).stream().anyMatch(e -> e.primitive().equals("cannot_be_blocked") && e.minion() == minion
                && (e.except() == null || !e.except().equals(kind))
                && (e.by() == null || is(g, e.by(), blocker, vampire, capacity))
                // "vampires with capacity 8 or more cannot attempt to block the bearer" (The Signet of King Saul)
                || e.primitive().equals("cannot_be_blocked_by_capacity") && e.minion() == minion && vampire
                && (e.target() == 1 ? capacity < e.amount() : capacity >= e.amount())
                // "younger vampires cannot block this action" (Neutral Guard [OBE])
                || e.primitive().equals("cannot_be_blocked_by_younger") && e.minion() == minion && vampire
                && g.isVampire(minion) && capacity < g.capacity(minion)
                // "Mylan cannot block vampires"
                || e.primitive().equals("cannot_block_vampires") && e.minion() == blocker && g.isVampire(minion)
                // "this vampire cannot block older vampires" (Kuta)
                || e.primitive().equals("cannot_block_older") && e.minion() == blocker && g.isVampire(minion)
                && g.capacity(minion) > g.capacity(blocker)
                // "vampires must burn 1 blood to attempt to block this action" (Neutral Guard [for]): one who can't pay can't
                // "minions without Obtenebration must burn 1 blood to attempt to block (allies cannot burn blood)" (Tenebrous
                // Form [OBT]): an ally without it can't attempt
                || e.primitive().equals("block_cost") && e.minion() == minion && !g.isVampire(blocker)
                && e.value() instanceof com.github.enerccio.vtes.cards.DisciplineLevel l && !g.has(blocker, l)
                || e.primitive().equals("block_cost") && e.minion() == minion && (g.isVampire(blocker) || g.isAlly(blocker))
                && strictBlockCost(g, minion, blocker) > 0 && g.card(blocker).counters < strictBlockCost(g, minion, blocker)
                // "minions must burn the top card of their library to attempt to block" (Parijat): not with an empty one
                || e.primitive().equals("block_library_cost") && e.minion() == minion && g.isMinion(blocker)
                && g.player(g.controller(blocker)).zone(Zone.LIBRARY).isEmpty()
                // "any Giovanni burns 1 additional blood when attempting to block" (Giovanni Discrimination)
                || e.primitive().equals("blocker_cost") && e.minion() == blocker
                && blockCost(g, minion, blocker) > 0 && g.card(blocker).counters < blockCost(g, minion, blocker));
    }

    /**
     * The blood the blocker burns to attempt to block the minion's action: the action's (Neutral Guard [for], vampires
     * only) and the blocker's own (Giovanni Discrimination).
     */
    static int blockCost(Game g, int minion, int blocker) {
        return blockCost(g, minion, blocker, false);
    }

    /** The block costs a vampire must pay in full to attempt: all but the "burn what they can" ones (Archon, LSJ 19970707). */
    static int strictBlockCost(Game g, int minion, int blocker) {
        return blockCost(g, minion, blocker, true);
    }

    private static int blockCost(Game g, int minion, int blocker, boolean strict) {
        int total = 0;
        for (Effect e : all(g)) {
            if (strict && "partial".equals(e.except())) {
                continue;
            }
            if (e.value() instanceof com.github.enerccio.vtes.cards.DisciplineLevel l && g.has(blocker, l)
                    && e.primitive().equals("block_cost")) {
                continue; // Tenebrous Form [OBT]: not for a blocker with Obtenebration
            }
            // younger_only (Ferox): only a blocker younger than the minion; older_only (Angela Preston): only against an
            // acting vampire older than the blocker
            // corrupted_by (Sergio Bueno): only a blocker with that Methuselah's corruption counters, an ally paying in life
            boolean corrupted = e.primitive().equals("block_cost") && e.player() >= 0;
            if (corrupted && g.card(blocker).kinds.getOrDefault("corruption@" + e.player(), 0) <= 0) {
                continue;
            }
            boolean ally = ("allies".equals(e.cardName()) || corrupted) && g.isAlly(blocker);
            if (e.primitive().equals("block_cost") && e.minion() == minion && (g.isVampire(blocker) || ally)
                    && (ally || e.by() == null || e.by().equals(g.sect(blocker)))
                    && (ally || e.target() < 0 || g.capacity(blocker) < e.target())
                    && (ally || e.except() == null || "partial".equals(e.except())
                    || g.isVampire(minion) && g.capacity(blocker) < g.capacity(minion))
                    || e.primitive().equals("blocker_cost") && e.minion() == blocker
                    && (!"vampires".equals(e.value()) || g.isVampire(minion))
                    && (e.except() == null || g.isVampire(minion) && g.capacity(minion) > g.capacity(blocker))) {
                total += e.amount();
            }
        }
        return total;
    }

    /** The total of a static that applies to a minion (strength, standing votes). */
    static int minionTotal(Game g, String primitive, int minion) {
        int total = 0;
        for (Effect e : all(g)) {
            if (e.primitive().equals(primitive) && e.minion() == minion) {
                total += e.amount();
            }
        }
        return total;
    }

    /** The total of a static that applies to a Methuselah (transfers). */
    static int playerTotal(Game g, String primitive, int seat) {
        int total = 0;
        for (Effect e : all(g)) {
            if (e.primitive().equals(primitive) && e.player() == seat) {
                total += e.amount();
            }
        }
        return total;
    }

    /**
     * Whether {@code seat}'s actions may not target the minion (Secure Haven: "cannot be the target of other
     * Methuselahs' actions"; choosing is targeting, LSJ 20031010).
     */
    static boolean untargetable(Game g, int minion, int seat) {
        return untargetable(g, minion, seat, -1);
    }

    /**
     * The same for an action by {@code actor}: "cannot be the target of a directed action performed by an ally or a vampire
     * with capacity 6 or less" (Veneficti: {@code untargetable(self, 6)}) holds only against such an actor.
     */
    static boolean untargetable(Game g, int minion, int seat, int actor) {
        return untargetable(g, minion, seat, actor, -1);
    }

    /** The same for an action played with {@code card} (True Faith: only actions requiring Dominate or Presence). */
    static boolean untargetable(Game g, int minion, int seat, int actor, int card) {
        if (g.controller(minion) == seat) {
            return false;
        }
        if (untargetableWithout(g, minion, actor)) {
            return true;
        }
        for (Effect e : of(g, "untargetable")) {
            if (e.minion() != minion) {
                continue;
            }
            if (e.cardName() != null && e.cardName().startsWith("type:")) {
                // "other Methuselahs cannot play master cards targeting Mimir"
                if (card >= 0 && CardRegistry.is(g.program(card), com.github.enerccio.vtes.cards.CardType.MASTER)) {
                    return true;
                }
                continue;
            }
            if (e.cardName() != null) {
                if (card >= 0 && requires(g, card, e.cardName())) {
                    return true;
                }
                continue;
            }
            if (e.amount() <= 0 || actor >= 0 && (!g.isVampire(actor) || g.capacity(actor) <= e.amount())) {
                return true;
            }
        }
        // "directed actions against him cost 1 blood" (Étienne Fauberge): an ally has no blood to pay, unless it acts
        // as a vampire with a card that requires a Discipline (LSJ 20030815)
        if (actor >= 0 && !g.isVampire(actor) && !(card >= 0 && g.requiresDiscipline(card))) {
            for (Effect e : of(g, "directed_action_cost")) {
                if (e.minion() == minion && "blood".equals(e.by())) {
                    return true;
                }
            }
        }
        return false;
    }

    /**
     * Extra pool for a card of that program targeting any of {@code targets} (Secure Haven: master cards on the minion
     * cost 1 more pool, for every Methuselah, its controller included: TOM 19951208-1).
     */
    static int targetingCost(Game g, com.github.enerccio.vtes.dsl.ir.Ir.CardProgram program, List<Integer> targets, int seat) {
        int total = 0;
        for (Effect e : all(g)) {
            if (e.primitive().equals("targeting_cost") && targets.contains(e.minion()) && (e.player() < 0 || e.player() == seat)
                    && (e.value() instanceof String tag ? program.tags().contains(tag)
                    : program.traits().types().stream().anyMatch(t -> String.valueOf(t).equals(e.cardName())))) {
                total += e.amount();
            }
        }
        return total;
    }

    /**
     * The part of {@link #targetingCost} by tag, "+1 blood or pool" (Lord Aaron Wesley Wilkshire): the Methuselah playing
     * a minion card may pay it in the minion's blood instead (LSJ 20060831).
     */
    static int tagTargetingCost(Game g, com.github.enerccio.vtes.dsl.ir.Ir.CardProgram program, List<Integer> targets) {
        int total = 0;
        for (Effect e : all(g)) {
            if (e.primitive().equals("targeting_cost") && targets.contains(e.minion())
                    && e.value() instanceof String tag && program.tags().contains(tag)) {
                total += e.amount();
            }
        }
        return total;
    }

    /** Extra pool to play a card named {@code name} for {@code player}, on any of {@code targets}. */
    static int costChange(Game g, String name, int player, List<Integer> targets) {
        int total = 0;
        for (Effect e : all(g)) {
            if (e.primitive().equals("cost_change") && e.cardName().equals(name)
                    && (e.player() < 0 || e.player() == player) && (e.target() < 0 || targets.contains(e.target()))) {
                total += e.amount();
            }
        }
        return total;
    }

    /** Extra blood to play a card named {@code name} (Black Sunrise: Earth Meld costs 2 more blood). */
    static int bloodCostChange(Game g, String name, int minion) {
        int total = 0;
        for (Effect e : all(g)) {
            if (e.primitive().equals("cost_change") && e.cardName().equals(name) && e.value() instanceof Integer b
                    && (e.player() < 0 || minion >= 0 && e.player() == g.controller(minion))) {
                total += b;
            }
        }
        return total;
    }

    /** Minions without the Discipline at that level cannot take directed actions at the minion (Sleep Unseen). */
    static boolean untargetableWithout(Game g, int minion, int actor) {
        if (actor < 0 || g.controller(minion) == g.controller(actor)) {
            return false;
        }
        for (Effect e : of(g, "untargetable_without")) {
            if (e.minion() == minion && e.value() instanceof com.github.enerccio.vtes.cards.DisciplineLevel l && !g.has(actor, l)) {
                return true;
            }
        }
        return false;
    }

    /** The card, in the mode it is played (or any mode before one is chosen), requires the Discipline. */
    static boolean requires(Game g, int card, String discipline) {
        var program = g.program(card);
        if (discipline.startsWith("clan:")) {
            // a card requiring the clan (Martinelli's Ring: "cards requiring Malkavian")
            String clan = discipline.substring(5);
            return program.traits().clans().stream().anyMatch(c -> c.equals(clan));
        }
        int mode = g.card(card).mode;
        for (int i = 0; i < program.modes().size(); i++) {
            if (mode >= 0 && mode < program.modes().size() && i != mode) {
                continue;
            }
            if (program.modes().get(i).selector().disciplines().stream().anyMatch(l -> l.discipline().name().equals(discipline))) {
                return true;
            }
        }
        return false;
    }
}
