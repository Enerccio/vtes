package com.github.enerccio.vtes.dsl.catalog;

import com.github.enerccio.vtes.cards.CardType;
import com.github.enerccio.vtes.cards.Clans;

import java.util.Collections;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static com.github.enerccio.vtes.dsl.catalog.Param.opt;
import static com.github.enerccio.vtes.dsl.catalog.Param.req;
import static com.github.enerccio.vtes.dsl.catalog.Primitive.Kind.EFFECT;
import static com.github.enerccio.vtes.dsl.catalog.Primitive.Kind.MODIFIER;
import static com.github.enerccio.vtes.dsl.catalog.Primitive.Kind.QUERY;
import static com.github.enerccio.vtes.dsl.catalog.Type.*;

/**
 * Everything a script can name: primitives, properties, timings, constants and the fixed word lists (scopes, ranges,
 * action kinds, tags). This is the language's vocabulary; it grows as cards need it (docs/design.md: let the primitives
 * emerge from real cards). Each entry is something the engine has to implement once.
 */
public final class Catalog {

    /** How long a {@code lasting} block holds. {@code next_unlock}: through the affected minion's next unlock phase. */
    public static final Set<String> LASTING_SCOPES = Set.of("action", "combat", "round", "first_round", "turn",
            "referendum", "game", "next_unlock");
    /** What a {@code limit} counts over. {@code unlock_cycle}: between two of the subject's unlock phases. */
    public static final Set<String> LIMIT_SCOPES = Set.of("action", "combat", "round", "turn", "game", "unlock_cycle");
    /** Who a {@code limit} counts for; the default is the card (rulings such as .44 Magnum's count per card). */
    public static final Set<String> LIMIT_SUBJECTS = Set.of("card", "minion", "player");
    public static final Set<String> RANGES = Set.of("close", "ranged");
    public static final Set<String> ACTION_KINDS = Set.of("bleed", "hunt", "political", "equip", "recruit", "employ",
            "burn", "other");
    public static final Set<String> DIRECTIONS = Set.of("directed", "undirected");
    /** Kinds of minion, as restrictions name them ("Vampires cannot block this minion"). */
    public static final Set<String> MINION_KINDS = Set.of("vampires", "allies");
    /** Known card tags. Unknown tags are a warning, so a new keyword is noticed and added here on purpose. */
    public static final Set<String> TAGS = Set.of("unique", "location", "hunting_ground", "trifle", "boon", "title",
            "weapon", "gun", "melee", "vehicle", "limited", "wake", "cancel_as_played", "frenzy", "out_of_turn",
            "gehenna", "first_strike");

    public record Const(String name, Type type, Object value) {
    }

    private static final Map<String, Primitive> PRIMITIVES = new LinkedHashMap<>();
    private static final Map<Type, Map<String, Property>> PROPERTIES = new EnumMap<>(Type.class);
    private static final Map<String, Timing> TIMINGS = new LinkedHashMap<>();
    private static final Map<String, Const> CONSTANTS = new LinkedHashMap<>();

    static {
        initPrimitives();
        initProperties();
        initTimings();
        initConstants();
    }

    private Catalog() {
    }

    // ---- lookups ------------------------------------------------------------------------------------------------

    public static Optional<Primitive> primitive(String name) {
        return Optional.ofNullable(PRIMITIVES.get(name));
    }

    /** Looks through the owner type and its parents. */
    public static Optional<Property> property(Type owner, String name) {
        for (Type t = owner; t != null; t = t.parent()) {
            Property p = PROPERTIES.getOrDefault(t, Map.of()).get(name);
            if (p != null) {
                return Optional.of(p);
            }
        }
        return Optional.empty();
    }

    public static Optional<Timing> timing(String name) {
        return Optional.ofNullable(TIMINGS.get(name));
    }

    public static Optional<Const> constant(String name) {
        return Optional.ofNullable(CONSTANTS.get(name));
    }

    public static Map<String, Primitive> primitives() {
        return Collections.unmodifiableMap(PRIMITIVES);
    }

    public static Map<String, Timing> timings() {
        return Collections.unmodifiableMap(TIMINGS);
    }

    /** Every property and predicate of every type, for tooling (the IDE plugin's catalog export). */
    public static List<Property> properties() {
        return PROPERTIES.values().stream().flatMap(m -> m.values().stream()).toList();
    }

    public static Map<String, Const> constants() {
        return Collections.unmodifiableMap(CONSTANTS);
    }

    // ---- primitives ---------------------------------------------------------------------------------------------

    private static void prim(String name, Primitive.Kind kind, Type result, boolean costable, String doc, Param... params) {
        PRIMITIVES.put(name, new Primitive(name, kind, result, List.of(params), costable, doc));
    }

    private static void effect(String name, String doc, Param... params) {
        prim(name, EFFECT, VOID, false, doc, params);
    }

    private static void cost(String name, String doc, Param... params) {
        prim(name, EFFECT, VOID, true, doc, params);
    }

    private static void modifier(String name, String doc, Param... params) {
        prim(name, MODIFIER, VOID, false, doc, params);
    }

    private static void query(String name, Type result, String doc, Param... params) {
        prim(name, QUERY, result, false, doc, params);
    }

    private static void initPrimitives() {
        // counters, pool, locking
        cost("lock", "Lock a minion or a card.", req("card", CARD));
        effect("unlock", "Unlock a minion or a card.", req("card", CARD));
        effect("wake", "The minion wakes: it ignores the requirement to be unlocked for reactions and blocks until the end of the action.",
                req("minion", MINION));
        cost("burn_blood", "Burn blood (or life, for an ally) from a minion.", req("minion", MINION), req("amount", INT));
        cost("burn_pool", "A Methuselah burns pool.", req("player", METHUSELAH), req("amount", INT));
        cost("spend_transfers", "Use transfers of the current influence phase.", req("amount", INT));
        effect("gain_blood", "The minion gains blood from the blood bank.", req("minion", MINION), req("amount", INT));
        effect("add_blood", "Add blood from the bank to a vampire in an uncontrolled region.", req("vampire", VAMPIRE), req("amount", INT));
        effect("gain_pool", "A Methuselah gains pool.", req("player", METHUSELAH), req("amount", INT));
        effect("move_pool", "Move pool between Methuselahs.", req("from", METHUSELAH), req("to", METHUSELAH), req("amount", INT));
        effect("blood_to_pool", "Move blood from a minion to a pool (default: its controller's); as much as it has, up to the amount.",
                req("minion", MINION), req("amount", INT), opt("to", METHUSELAH));
        effect("pool_to_blood", "Move pool to a minion (default: from its controller's pool).",
                req("minion", MINION), req("amount", INT), opt("from", METHUSELAH));
        effect("move_blood_to_card", "Move blood from a minion onto a card as counters.", req("from", MINION), req("to", CARD), req("amount", INT));
        effect("move_counters", "Move all counters from a card to another.", req("from", CARD), req("to", CARD));
        effect("steal_blood", "Steal blood, or life from an ally (becoming blood). Moves counters; it is not damage.",
                req("from", MINION), req("to", MINION), req("amount", INT));

        // zones and cards
        effect("burn", "Burn a card (to its owner's ash heap).", req("card", CARD));
        effect("put_on", "Put a card on a minion.", req("card", CARD), req("minion", MINION));
        effect("put_in_play", "Put a card in play in its controller's area.", req("card", CARD));
        effect("remove_from_game", "Remove a card from the game.", req("card", CARD));
        effect("move_to_ready", "Move a minion from torpor to its controller's ready region.", req("minion", MINION));
        effect("send_to_torpor", "Send a vampire to torpor.", req("vampire", VAMPIRE));
        effect("equip", "Equip the minion with the equipment card (requirements and cost apply as normal).",
                req("minion", MINION), req("equipment", CARD));
        effect("shuffle", "Shuffle a library or crypt.", req("zone", ZONE));
        effect("draw_crypt", "Draw cards from the crypt to the uncontrolled region.", req("player", METHUSELAH), req("amount", INT));

        // actions, blocks, referendums
        effect("end_action", "The current action ends; unsuccessful unless stated.", opt("successful", BOOL));
        effect("change_target", "Change the target Methuselah of the current directed action (back to state A, docs/design.md).",
                req("action", ACTION), req("player", METHUSELAH));
        effect("attempt_block", "The minion attempts to block the current action.", req("minion", MINION));
        effect("abstain", "The vampire abstains: its cast votes and ballots are cancelled.", req("minion", MINION));

        // combat
        effect("damage", "Inflict damage (a strike's damage when used in a strike).", req("target", MINION), req("amount", INT),
                opt("aggravated", BOOL));
        effect("prevent", "Prevent damage of a pending damage event.", req("damage", DAMAGE), req("amount", INT));
        effect("end_combat", "Combat ends. In a strike it is a combat-ends strike: it resolves before all others and at any range "
                + "(Rulebook p. 33). abort: pending strikes are dropped (Rötschreck). after_resolution: combat ends right after this "
                + "strike's resolution instead; the strike is not a combat-ends strike, its damage is prevented and mended as normal, and "
                + "a dodge does not stop combat from ending (Anesthetic Touch, LSJ 20011210).", opt("abort", BOOL), opt("after_resolution", BOOL));
        effect("hand_strike", "Strike: a hand strike, damage equal to the minion's strength, at close range (Rulebook p. 33).");
        effect("press", "A press. continue_only: only usable to continue combat.", opt("continue_only", BOOL));
        effect("maneuver", "A maneuver.");
        effect("set_range", "Set the range of the current round (G00127): the determine range step is skipped. The first effect "
                        + "to set a round's range wins, and once it is set no other effect can be used to reset it (a card or "
                        + "ability whose use would set it is unusable), though other pre-range effects still can (RTR 19970630, "
                        + "ANK 20180720, PIB 20120214). Order: docs/design.md, Setting the range.",
                req("range", RANGE));
        effect("dodge", "Strike: dodge.");
        effect("grant_optional_maneuver", "The minion gets optional maneuvers for the current or resulting combat.",
                req("minion", MINION), req("count", INT));
        effect("grant_optional_press", "The minion gets optional presses for the current combat.", req("minion", MINION), req("count", INT));

        // modifiers
        modifier("bleed", "+X bleed (default: this minion).", opt("minion", MINION), req("amount", INT));
        modifier("stealth", "+X stealth (default: this minion).", opt("minion", MINION), req("amount", INT),
                opt("even_if_not_needed", BOOL));
        modifier("intercept", "+X intercept (default: this minion).", opt("minion", MINION), req("amount", INT),
                opt("even_if_not_needed", BOOL));
        modifier("votes", "The vampire gets votes in the current referendum.", opt("minion", MINION), req("amount", INT));
        modifier("cannot_block", "The minion cannot block.", req("minion", MINION));
        modifier("cannot_be_blocked", "The minion's actions cannot be blocked (except: actions of that kind can; "
                        + "by: only minions of that kind cannot block, others still can).",
                req("minion", MINION), opt("except", ACTION_KIND), opt("by", MINION_KIND));
        modifier("treated_as_ally", "The vampire is a mortal ally for the scope (The Grandest Trick): its blood is its life, "
                        + "it cannot spend or burn blood or use Disciplines, aggravated damage is normal damage, at 0 life it "
                        + "burns. It has no starting life (LSJ 20011214-1). 'As if' requirement grants still work, as for an "
                        + "ally playing a card as a vampire (LSJ 20070301). Attributes that only vampires have are paused "
                        + "(ENGINE-CONV-010). No effect on a minion that is not a vampire.",
                req("minion", MINION));
        modifier("play_as_vampire", "The ally can play cards requiring the basic level of the discipline 'as a vampire' "
                        + "(Rulebook p. 11, group G00011). It is a vampire only for the effects generated by playing that card, "
                        + "lasting ones included, never for effects of cards in play ('the vampire with this card'), and "
                        + "not otherwise: an ally playing 'as an Anarch vampire' is not Anarch for An Anarch Manifesto "
                        + "(ANK 20230417). Its life is its blood; capacity (default 1) is used where the card asks for an "
                        + "older vampire or a capacity; sect (default Independent, G00111) is the sect it plays as. "
                        + "Gained life does not drain; aggravated damage burns life; torpor burns it instead; it cannot "
                        + "commit diablerie (G00011). Several play_as_vampire on one card combine ('and/or'): a card "
                        + "requiring two of their disciplines can be played. exclusive: this grant only covers cards whose "
                        + "discipline requirement is this discipline alone ('Celerity or Potence', Grey Thorne, "
                        + "ANK 20180731-1; ENGINE-CONV-016). card_type / not_card_type: only cards of that type "
                        + "(Reanimated Corpse: combat cards) or not of it (Nocturn: non-ally, Spectral Servitor: non-action).",
                req("minion", MINION), req("discipline", DISCIPLINE), opt("capacity", INT), opt("sect", SECT),
                opt("exclusive", BOOL), opt("card_type", CARD_TYPE), opt("not_card_type", CARD_TYPE));
        modifier("strike_cost", "The minion's strikes cost more blood (life, for an ally), paid when the strike is chosen. against: "
                        + "only its strikes against that minion, not those aimed at cards on it (Lucian, LSJ 20090528-2). A minion "
                        + "committed to a strike that it cannot pay for gets no strike (ENGINE-CONV-012).",
                req("minion", MINION), req("amount", INT), opt("against", MINION));
        modifier("may_decline_strike", "The minion may choose not to strike (a decision when strikes are chosen). It releases a "
                        + "minion committed to a strike only if it came into effect after the commitment (LSJ 20071017, "
                        + "LSJ 20090528-2-2; ENGINE-CONV-012).",
                req("minion", MINION));
        modifier("does_not_unlock", "The minion does not unlock as normal.", req("minion", MINION));
        modifier("cannot_repeat_action", "The minion cannot perform the same action again.", req("minion", MINION), req("action", ACTION));
        modifier("title", "The vampire has the title (a card representing a title).", req("minion", MINION), req("title", TITLE));
        modifier("cost_change", "Cards named card_name cost more or less pool to play (for player, or on target).",
                req("card_name", STRING), req("pool", INT), opt("player", METHUSELAH), opt("target", MINION));

        // queries
        query("allocate", ALLOCATION, "The player allocates points among Methuselahs (exclude: not to that one).",
                req("points", INT), opt("min_recipients", INT), opt("exclude", METHUSELAH));
        query("limit_allocation", ALLOCATION, "The allocation, if it totals at most max points; otherwise the player keeps "
                        + "max of its points, choosing them one at a time, each Methuselah getting no more than allocated "
                        + "(\"within the bounds of the terms\": Parity Shift against a target with less pool, LSJ 20010606). "
                        + "A max of 0 or less keeps none.",
                req("allocation", ALLOCATION), req("max", INT));
        query("uncontrolled", ZONE, "A Methuselah's uncontrolled region.", req("player", METHUSELAH));
        query("torpor", ZONE, "Every torpor region at the table.");
        query("library", ZONE, "A Methuselah's library (searching it is a choice from a hidden zone).", req("player", METHUSELAH));
    }

    // ---- properties ---------------------------------------------------------------------------------------------

    private static void prop(Type owner, String name, Type result, String doc) {
        PROPERTIES.computeIfAbsent(owner, k -> new LinkedHashMap<>()).put(name, new Property(owner, name, result, null, doc));
    }

    private static void pred(Type owner, String name, Type result, String doc, Param... params) {
        PROPERTIES.computeIfAbsent(owner, k -> new LinkedHashMap<>()).put(name, new Property(owner, name, result, List.of(params), doc));
    }

    private static void initProperties() {
        prop(CARD, "name", STRING, "The card's name.");
        prop(CARD, "controller", METHUSELAH, "Derived on read (docs/design.md, Ownership vs control).");
        prop(CARD, "owner", METHUSELAH, "Fixed at deck load.");
        prop(CARD, "locked", BOOL, "");
        prop(CARD, "card_type", CARD_TYPE, "");
        pred(CARD, "has_tag", BOOL, "", req("tag", TAG));

        prop(MINION, "blood", INT, "Blood, or life for an ally.");
        prop(MINION, "ready", BOOL, "In the ready region.");
        prop(MINION, "in_torpor", BOOL, "");
        prop(MINION, "in_combat", BOOL, "");
        prop(MINION, "is_ally", BOOL, "");
        prop(MINION, "is_vampire", BOOL, "");
        prop(MINION, "titled", BOOL, "Has an active title.");
        prop(MINION, "title", TITLE, "");
        prop(MINION, "clan", CLAN, "Layered attribute.");
        prop(MINION, "sect", SECT, "Layered attribute (Fall of the Camarilla rewrites it).");
        prop(MINION, "capacity", INT, "Zone-dependent (docs/design.md, Capacity outside play).");
        pred(MINION, "has", BOOL, "Has the discipline at least at that level ([aus]: any level, [AUS]: superior).",
                req("discipline", DISCIPLINE));
        pred(MINION, "younger_than", BOOL, "A vampire younger than the other; false for allies.", req("other", MINION));

        prop(METHUSELAH, "pool", INT, "");
        prop(METHUSELAH, "prey", METHUSELAH, "");
        prop(METHUSELAH, "predator", METHUSELAH, "");
        pred(METHUSELAH, "vampire_count", INT, "Vampires the Methuselah controls (of the clan, if given).", opt("clan", CLAN));

        prop(ACTION, "kind", ACTION_KIND, "");
        prop(ACTION, "acting", MINION, "");
        prop(ACTION, "target", METHUSELAH, "The Methuselah a directed action is directed at.");
        prop(ACTION, "directed", BOOL, "");
        prop(ACTION, "undirected", BOOL, "");
        prop(ACTION, "blocked", BOOL, "");
        prop(ACTION, "bleed_successful", BOOL, "A bleed whose amount was 1 or more on success (Rulebook p. 20, FAQ p. 46); "
                + "an action card's effect runs after the bleed itself resolved.");
        prop(ACTION, "costs_blood", BOOL, "The action's cost, as announced, includes blood (its card's or the basic action's: "
                + "rescue from torpor).");
        prop(ACTION, "requires_vampire", BOOL, "Only a vampire can take it: hunt, political action, rescue, diablerie "
                + "(Rulebook pp. 20-23), or a card that requires a vampire.");
        prop(ACTION, "requires_clan", BOOL, "The action's card requires a clan.");
        prop(ACTION, "requires_discipline", BOOL, "The action's card requires a Discipline: a real one (Discipline.Kind), "
                + "not Maleficia or Striga, which say \"(not a Discipline)\", nor a virtue or Flight.");
        pred(ACTION, "directed_at", BOOL, "Directed at the Methuselah or a card they control.", req("player", METHUSELAH));

        prop(REFERENDUM, "passed", BOOL, "");
        prop(REFERENDUM, "political", BOOL, "Called by a political action, not by a blood hunt (\"only usable during the polling "
                + "step of a political action\").");
        prop(REFERENDUM, "margin", INT, "Votes for minus votes against.");
        pred(REFERENDUM, "has_cast", BOOL, "The vampire has cast votes or ballots in it.", req("minion", MINION));

        pred(COMBAT, "involves", BOOL, "", req("minion", MINION));
        pred(COMBAT, "opponent_of", MINION, "", req("minion", MINION));
        pred(COMBAT, "strike_of", STRIKE, "The minion's pending (declared) strike this round.", req("minion", MINION));
        prop(COMBAT, "round", INT, "");
        prop(COMBAT, "range", RANGE, "The range of the current round: close_range or long_range.");
        prop(COMBAT, "range_set", BOOL, "An effect has set the current round's range (G00127).");
        pred(COMBAT, "from_block_by", BOOL, "The combat began because the minion blocked: the combat of that block only, not a "
                + "later one (Psyche!, LSJ 20010814), and not when another minion entered combat in its place (Slave, ANK 20200115).",
                req("minion", MINION));
        pred(COMBAT, "blocker_had", BOOL, "The card was on the blocker when it blocked (not equipped afterwards, LSJ 20021028).",
                req("card", CARD));

        prop(STRIKE, "declared_aggravated", BOOL, "The strike as declared inflicts aggravated damage (before any change).");
        prop(STRIKE, "effective_at_range", BOOL, "The strike's damage is effective at the current range.");

        prop(DAMAGE, "target", MINION, "");
        prop(DAMAGE, "amount", INT, "");
        prop(DAMAGE, "from_strike", BOOL, "Provenance: inflicted as a strike.");
        pred(DAMAGE, "weapon_has", BOOL, "The strike was made with a weapon carrying the tag.", req("tag", TAG));

        pred(ALLOCATION, "of", INT, "Points allocated to the Methuselah.", req("player", METHUSELAH));
    }

    // ---- timings ------------------------------------------------------------------------------------------------

    private static void timing(String name, Timing.Kind kind, String doc, Map<String, Type> bindings, Param... params) {
        TIMINGS.put(name, new Timing(name, kind, List.of(params), Collections.unmodifiableMap(new LinkedHashMap<>(bindings)), doc));
    }

    private static void initTimings() {
        Map<String, Type> act = Map.of("action", ACTION);
        timing("during_action", Timing.Kind.WINDOW, "Any time during an action (action modifiers, reactions).", act);
        timing("action_announced", Timing.Kind.WINDOW, "As the action is announced.", act);
        timing("blocks_declined", Timing.Kind.WINDOW, "State C of the action: blocks declined by all (Rulebook p. 26).", act);
        timing("blocked_before_resolution", Timing.Kind.WINDOW_AND_EVENT, "The action is blocked, before block resolution.",
                ordered("action", ACTION, "blocker", MINION));
        timing("polling", Timing.Kind.WINDOW, "The polling step of a referendum.", ordered("action", ACTION, "referendum", REFERENDUM));
        timing("after_resolution", Timing.Kind.WINDOW, "After resolution of the action.", ordered("action", ACTION, "referendum", REFERENDUM));
        timing("combat", Timing.Kind.WINDOW, "During combat.", ordered("combat", COMBAT, "opponent", MINION));
        timing("strike_declared", Timing.Kind.WINDOW, "After a strike is declared, before strike resolution.", Map.of("combat", COMBAT));
        timing("before_range", Timing.Kind.WINDOW, "Before range is determined (Rulebook p. 29, step 1): sequencing as in "
                + "combat, the acting minion first. It opens after the range-setting effects that hold for the round already "
                + "applied (docs/design.md, Setting the range).", Map.of("combat", COMBAT));
        timing("maneuver", Timing.Kind.WINDOW, "When maneuvers can be played (the range step).", Map.of("combat", COMBAT));
        timing("damage_prevention", Timing.Kind.WINDOW, "Damage resolution, prevent step (Rulebook p. 31).",
                ordered("damage", DAMAGE, "combat", COMBAT));
        for (String phase : List.of("unlock_phase", "master_phase", "minion_phase", "influence_phase", "discard_phase")) {
            timing(phase, Timing.Kind.WINDOW_AND_EVENT, "A Methuselah's phase (default: yours); as an event, its start.", Map.of(),
                    opt("player", METHUSELAH));
        }
        timing("blocked", Timing.Kind.EVENT, "A block attempt succeeded.", ordered("action", ACTION, "blocker", MINION));
        timing("combat_begins", Timing.Kind.EVENT, "", Map.of("combat", COMBAT));
        timing("combat_ends", Timing.Kind.EVENT, "", Map.of("combat", COMBAT));
        timing("successful_bleed", Timing.Kind.EVENT, "", act);
    }

    private static Map<String, Type> ordered(String k1, Type v1, String k2, Type v2) {
        Map<String, Type> m = new LinkedHashMap<>();
        m.put(k1, v1);
        m.put(k2, v2);
        return m;
    }

    // ---- constants ----------------------------------------------------------------------------------------------

    private static void constant(String name, Type type, Object value) {
        CONSTANTS.put(name, new Const(name, type, value));
    }

    private static void initConstants() {
        for (String clan : Clans.ALL) {
            constant(clan.replace(' ', '_'), CLAN, clan);
        }
        constant("Follower_of_Set", CLAN, "Ministry");
        for (String sect : List.of("Camarilla", "Sabbat", "Anarch", "Independent", "Laibon")) {
            constant(sect, SECT, sect);
        }
        for (String title : List.of("primogen", "prince", "justicar", "inner_circle", "baron", "bishop", "archbishop",
                "priscus", "cardinal", "regent", "magaji", "one_vote", "two_votes")) {
            constant(title, TITLE, title);
        }
        for (String kind : ACTION_KINDS) {
            constant(kind, ACTION_KIND, kind);
        }
        constant("close_range", RANGE, "close");
        constant("long_range", RANGE, "long");
        for (String kind : MINION_KINDS) {
            constant(kind, MINION_KIND, kind);
        }
        for (CardType t : CardType.values()) {
            String name = t.csvName().replace(' ', '_');
            constant(name, CARD_TYPE, t);
        }
    }
}
