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

import com.github.enerccio.vtes.dsl.catalog.Primitive.Place;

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
            "referendum", "game", "next_unlock", "torpor");
    /** What a {@code limit} counts over. {@code unlock_cycle}: between two of the subject's unlock phases. */
    public static final Set<String> LIMIT_SCOPES = Set.of("action", "combat", "round", "turn", "game", "unlock_cycle", "referendum");
    /**
     * Who a {@code limit} counts for; the default is the card (rulings such as .44 Magnum's count per card). {@code name}:
     * every copy of the card, whoever plays it ("Only one Ashur Tablets can be played each turn"); inside a mode, uses
     * of that mode ("Only one Hell-for-Leather can be played at a given Discipline each combat").
     */
    public static final Set<String> LIMIT_SUBJECTS = Set.of("card", "minion", "player", "name", "mode");
    /** The windows a {@code static during} can name. */
    public static final Set<String> DURING = Set.of("combat", "during_action", "polling");
    /** The events an {@code on} inside an effect can wait for. */
    public static final Set<String> AWAITED = Set.of("action_resolved", "action_resolving", "block_failed", "blocked", "blocked_before_resolution", "combat_ends",
            "damage_inflicted", "discard_phase", "minion_phase_ends", "pool_lost", "press_step", "referendum_resolved",
            "round_ends", "state_check", "successful_bleed", "turn_begins", "turn_ends");
    /** The events that only an {@code on} inside an effect can name, not one that stands on the card. */
    public static final Set<String> ONLY_AWAITED = Set.of("action_resolving", "blocked_before_resolution");
    /** The events a {@code replace until} can name. */
    public static final Set<String> RELEASES = Set.of("action_resolved", "becomes_liaison", "card_resolved", "combat_ends", "diablerie", "discard_phase",
            "influence_phase", "leaves_play", "leaves_torpor", "master_phase", "methuselah_ousted", "minion_phase",
            "minion_phase_ends", "successful_hunt", "titled_to_torpor", "turn_ends", "unlock_phase");
    public static final Set<String> RANGES = Set.of("close", "ranged", "long", "any");
    /**
     * The four Sabbat Paths of Enlightenment (VEKN rulebook 1.1, 6 Vampire Sects), as the CSV names them: printed on some
     * vampires, taken by others for 1 blood in the influence phase, required by some library cards.
     */
    public static final List<String> PATHS = List.of("Caine", "Cathari", "Death and the Soul", "Power and the Inner Voice");
    public static final Set<String> ACTION_KINDS = Set.of("bleed", "hunt", "political", "equip", "recruit", "employ",
            "burn", "other", "leave_torpor");
    public static final Set<String> DIRECTIONS = Set.of("directed", "undirected");
    /** Kinds of minion, as restrictions name them ("Vampires cannot block this minion"); the engine reads them in one place, {@code Statics.is}. */
    private static final Values MINION_KIND_WORDS = Values.only("a kind of minion",
            "vampires", "", "allies", "",
            "titled_vampires", "vampires with a title",
            "untitled", "minions without a title, allies too",
            "infernal", "infernal minions",
            "monsters", "vampires, and allies that are neither mortal nor animal",
            "non_mortal_allies", "allies that are not mortal",
            "non_zombie_allies", "allies that are not zombies",
            "small_monsters", "vampires with capacity 6 or less, and monsters among the allies that cost 3 pool or less",
            "small_noninfernal", "vampires with capacity 5 or less that are not infernal");
    public static final Set<String> MINION_KINDS = MINION_KIND_WORDS.names();
    /** What an action can be; the last three are not written as {@code act}: the rulebook's torpor actions (p. 23). */
    private static final Values ACTION_KIND_WORDS = Values.only("a kind of action",
            "bleed", "", "hunt", "", "political", "a political action", "equip", "", "recruit", "recruiting an ally", "employ", "employing a retainer",
            "burn", "an action that burns a card in play, as its text gives it", "other", "every action that has no name of its own",
            "leave_torpor", "a vampire in torpor leaves it", "rescue", "rescuing a vampire from torpor", "diablerise", "diablerie of a vampire in torpor");
    private static final Values RANGE_WORDS = Values.only("a range of combat", "close_range", "", "long_range", "");
    private static final Values PHASE = Values.only("a phase of the turn", "unlock", "", "master", "", "minion", "", "influence", "", "discard", "");
    private static final Values TOP_OF = Values.only("a pile of cards", "library", "", "crypt", "");
    private static final Values COST = Values.only("one of the costs", "pool", "", "blood", "");
    private static final Values PATH = Values.only("a Sabbat Path", PATHS.stream().flatMap(p -> java.util.stream.Stream.of(p, "")).toArray(String[]::new));
    private static final Values PATH_OR_NONE = PATH.and("", "none");
    /** The engine looks for the word in the first sentence of the card's text ("Wraith with 2 life"), so a card can name a kind of its own. */
    private static final Values KINDS = Values.usually("a kind of ally or retainer, as the first sentence of its text names it", "animal", "", "changeling", "", "demon", "", "dhampir", "",
            "gargoyle creature", "", "ghoul", "", "mage", "", "mortal", "", "mummy", "", "werewolf", "", "wraith", "", "zombie", "");
    private static final Values CIRCLES = Values.usually("the city of a Blood Brother circle", "Budapest", "", "Chicago", "", "Kiev", "", "Mexico City", "", "Torrance", "");
    private static final Values COUNTERS = Values.free("the name of the counters: any word, the same wherever the card speaks of them");
    private static final Values CARD_NAME = Values.free("the name of a card, exactly as it is printed");
    private static final Values CITY = Values.free("the name of a city");
    /** The tags that stand for a word printed on cards, with what they mean in the game. */
    private static final Values PRINTED_TAGS = Values.only("a word printed on the card",
            "unique", "Unique: while two copies are in play, they are contested.",
            "location", "A location. A master card with it stays in play by itself.",
            "hunting_ground", "A hunting ground. With \"limit 1 per turn per minion shared hunting_ground\" a vampire gains blood from only one of them each turn.",
            "trifle", "A trifle: it gives back the master phase action it took, once each master phase.",
            "out_of_turn", "An out-of-turn master card: it is played outside your own turn, at the time its \"when\" says.",
            "limited", "What the text calls (limited): only one bleed modifier, or one additional strike, of that sort for an action or a round.",
            "title", "The card gives its bearer a title.",
            "boon", "A boon.",
            "investment", "An investment.",
            "archetype", "An archetype.",
            "trophy", "A trophy: it does nothing until it is put on a vampire that burned a Red List minion.",
            "contract", "A contract. The Assamite it names is found with contract_for.",
            "watchtower", "A watchtower.",
            "path", "A Path card.",
            "government", "A Government event.",
            "gehenna", "A Gehenna event.",
            "inconnu", "An Inconnu event.",
            "inquisition", "An Inquisition event.",
            "hunter_list", "A hunter-list of the imbued.",
            "weapon", "A weapon. Its strike stands in a \"strike\" block.",
            "gun", "A gun (a weapon too: tag both). Ammo and aims look for it.",
            "melee", "A melee weapon (a weapon too: tag both).",
            "ammo", "Ammo, put on a gun.",
            "vehicle", "A vehicle.",
            "electronic", "An electronic equipment.",
            "haven", "A haven.",
            "aim", "An aim: played as the minion chooses a strike.",
            "grapple", "A grapple.",
            "frenzy", "A frenzy card, which other cards cancel or are immune to.",
            "skin", "A Skin card.",
            "condemnation", "A Condemnation.",
            "derivative", "A derivative hunting ground, which the others of its sort don't count.",
            "operation_antigen", "A card of Operation Antigen.",
            "infernal", "An infernal minion: it doesn't unlock as normal; its controller burns 1 pool to unlock it.",
            "black_hand", "A Black Hand vampire.",
            "seraph", "A Seraph of the Black Hand (tag black_hand too).",
            "red_list", "A Red List minion.",
            "scarce", "A scarce clan: to influence the vampire out costs 3 pool for each vampire of the clan you already control.",
            "slave", "A slave. Which clan it serves is read from its text.",
            "bahari", "A Bahari.",
            "mithraic", "A member or a card of the Mithraic Mysteries.",
            "demon", "A demon. What counts for \"a demon\" is the first sentence of the text.",
            "mage", "A mage. What counts for \"a mage\" is the first sentence of the text.",
            "ghoul", "A ghoul. What counts for \"a ghoul\" is the first sentence of the text.");
    /** The tags that say how a card is played or what is special about it, which its text says in a sentence. */
    private static final Values OTHER_TAGS = Values.only("something special about the card",
            "wake", "A reaction that wakes a locked minion; it may answer a card being played as one that is unlocked would.",
            "cancel_as_played", "The card cancels another one as that is played, so the minion may play it at that moment.",
            "first_strike", "On a mode or card with a strike: the strike has first strike.",
            "undodgeable", "The strike can't be dodged.",
            "usable_locked", "A locked minion can play or use it too. \"Only usable by a locked minion\" is \"requires this.locked\" instead.",
            "from_torpor", "A vampire in torpor can play it in combat.",
            "any_turn", "An out-of-turn master card that may be played in your own turn too.",
            "own_minion_phase", "An out-of-turn master card that may be played in your own minion phase too.",
            "no_action", "On a mode of a reaction: usable as a card is played even though there is no action.",
            "acts_off_turn", "The minion can take its action in another Methuselah's minion phase.",
            "acts_when_recruited", "The ally can act in the turn it is recruited.",
            "bystander", "A combat card that a minion outside the combat can play.",
            "outsider", "A combat card that any Methuselah can play, also without a minion in the combat.",
            "combine_modes", "More than one Discipline can be used to play the card: every set of its modes is a way to play it. At most 4 modes.",
            "announced_count", "An action card for which a number is chosen as it is played. The number is X.",
            "announced_cost", "A lower cost that the card offers is chosen as the action is announced, not as the cost is paid.",
            "announced_lock", "The card is locked as its action is announced, and stays locked when the action fails.",
            "one_blood_less", "On a mode: \"as above, but this card costs 1 less blood\".",
            "setite_discount", "On a mode: it costs the Ministry 1 less blood.",
            "cancelable_for_pool", "Any other Methuselah can cancel the card as it is played by burning 2 pool; its cost isn't paid then.",
            "cancelable_by_blocker", "The blocking minion's Methuselah can cancel the card as it is played by burning 1 pool.",
            "discard_one_combat_to_cancel", "The opposing Methuselah can discard a combat card to cancel the card as it is played.",
            "discard_two_combat_to_cancel", "The opposing Methuselah can discard two combat cards to cancel the card as it is played.",
            "directed_all", "The action is directed at every Methuselah it does something to, not at one.",
            "directed_ally_controllers", "The action is directed at everybody who controls an ally.",
            "directed_clan_controllers", "The action is directed at everybody who controls a vampire of the clan that was chosen.",
            "directed_discipline_controllers", "The action is directed at everybody who controls a card that requires the Discipline.",
            "directed_bishop_controllers", "The action is directed at the controllers of the bishops that were chosen.",
            "directed_predator_prey", "The action is directed at your predator and your prey, as far as their minions are chosen.",
            "blockable_any_seat", "Every vampire at the table may try to block the action.",
            "fizzles_if_all_targets", "An action with \"up to two\" targets has no effect only when all of them are gone.",
            "forced_action", "The minion the card is on must take the card's action when it can (must_take_card_action).",
            "repeatable_costlier", "On a mode: a minion may take the action again in the same turn, for 1 more blood each time.",
            "hunt_burns_target", "A hunt that takes its blood from a target: \"+1 hunt\" comes from the blood bank all the same.",
            "bleed_or_vote", "For \"limit … shared\": one limit for \"to get +1 bleed or an additional vote\".",
            "either_ability", "For \"limit … shared\": one limit for several abilities of the card, \"once each turn … or …\".",
            "thin_air", "For \"limit … shared\": Into Thin Air and Lost in Crowds, of which a minion plays one in an action.",
            "bleed_intercept", "For \"limit … shared\": Elder Intervention and Pack Tactics, of which a minion plays one in an action.",
            "split_the_veil", "For \"limit … shared\": Split the Veil.",
            "two_lands", "For \"limit … shared\".",
            "father_anthony", "For \"limit … shared\".",
            "web_of_knives_recruit", "For \"limit … shared\".",
            "not_additional", "For strikes that can't be used as an additional strike. What keeps them from it is \"requires not combat.additional\".",
            "dream_world_superior", "For \"limit … shared\": Dream World at superior.",
            "grant_once_each_turn", "What the card lets its bearer play as if it had a Discipline is played once each turn.",
            "keeps_control", "Offered as control of a vampire of yours is about to change.",
            "still_controlled", "Put on another Methuselah's minion, the card stays yours. Without it a card on a minion belongs to the minion's controller, but for master cards.",
            "controlled_by_user", "Put on a minion, the card stays under the control of who used it.",
            "stays_in_play", "Put on an uncontrolled vampire, the card stays there and works.",
            "outlasts_oust", "The card in play stays when its player is ousted.",
            "unmovable", "The equipment can't be moved or stolen.",
            "unmovable_while_ready", "The equipment can't be moved or stolen while its bearer is ready.",
            "burns_leaving_ready", "The card is burned as its vampire is about to leave the ready region.",
            "removed_after_play", "The card is removed from the game once it is played.",
            "removed_on_leaving", "The card is removed from the game as it leaves play.",
            "kept_after_new_combat", "What it does at the end of combat waits when another combat follows.",
            "end_of_combat", "What the card does \"at the end of combat\" can be done before or after other cards that are played then.",
            "also_before_strikes", "A combat card played before strikes resolve that may be played before they are chosen too.",
            "when_choosing_strike", "On a mode: it is played as strikes are chosen.",
            "represents_equipment", "A combat card that lies on the minion as an equipment.",
            "strike_from_hand", "With represents_equipment: the card is played as a strike and lies on the minion after it.",
            "not_equipment_in_play", "An equipment in the hand that is something else in play, a location for example.",
            "no_ammo", "A gun that takes no ammo.",
            "restricts_equipment", "A frenzy card that keeps a minion from using equipment: cards that cancel such a one look for the tag.",
            "restricts_strikes", "A card that keeps a minion from some strikes: cards that cancel such a one look for the tag.",
            "affects_opponent", "The card works on the opposing minion, so one that is immune to such cards is spared.",
            "burns_if_prevented", "The weapon is burned when all of its damage is prevented.",
            "fortitude_burns", "The weapon is burned when all of its damage is prevented with Fortitude.",
            "double_mend", "A vampire burns twice as much blood to mend the weapon's damage.",
            "dodged_backlash", "The strike hurts the striking minion when it is dodged.",
            "ghoul_weapon", "A retainer that may use a weapon of its employer.",
            "beretta", "Beretta 9mm: two of them on one minion.",
            "play_stored", "Cards that lie on this one (store) are played from there as from the hand.",
            "play_stored_combat", "The combat card that lies on this one is used from there once each combat.",
            "play_stored_magazine", "The ammo that lies on this card is used from there.",
            "inscription", "The card that lies on this one is used from there, its cost already paid.",
            "hold", "One of the Holds: cards with the name of the one that lies on it cost more.",
            "no_transfers", "No transfers move blood to or from the vampire the card is on.",
            "ordered_by_acting", "What the card does at the same time as others is put in order by the acting Methuselah.",
            "no_entry_conviction", "The imbued gains no conviction as it enters play.");
    /** Known card tags. Unknown tags are a warning, so a new keyword is noticed and added here on purpose. */
    public static final Set<String> TAGS = java.util.stream.Stream.of(PRINTED_TAGS, OTHER_TAGS).flatMap(v -> v.names().stream()).collect(java.util.stream.Collectors.toUnmodifiableSet());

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

    /** Each tag with what it means: those that are words printed on cards, or the others. */
    public static Map<String, String> tags(boolean printed) {
        return (printed ? PRINTED_TAGS : OTHER_TAGS).words();
    }

    /** What a tag means, null when there is no such tag. */
    public static String tag(String name) {
        return PRINTED_TAGS.words().getOrDefault(name, OTHER_TAGS.words().get(name));
    }

    /** What fits a parameter when that is one of certain words: the words themselves, or null when any value of its type does. */
    public static Values values(Param p) {
        return p.words() != null ? p.words() : values(p.type());
    }

    /** The words of a type that is nothing but certain words, null for the others. */
    public static Values values(Type type) {
        return switch (type) {
            case MINION_KIND -> MINION_KIND_WORDS;
            case ACTION_KIND -> ACTION_KIND_WORDS;
            case RANGE -> RANGE_WORDS;
            default -> null;
        };
    }

    /** The words a property can be, null when it can be anything of its type. */
    public static Values values(Property p) {
        return p.owner() == CARD && p.name().equals("path") ? PATH_OR_NONE : p.result() == STRING ? null : values(p.result());
    }

    // ---- primitives ---------------------------------------------------------------------------------------------

    private static void prim(String name, Primitive.Kind kind, Type result, boolean costable, String doc, Set<Primitive.Place> places, Param... params) {
        PRIMITIVES.put(name, new Primitive(name, kind, result, List.of(params), costable, doc, places));
    }

    private static void effect(String name, String doc, Param... params) {
        prim(name, EFFECT, VOID, false, doc, Set.of(Place.EFFECT), params);
    }

    private static void cost(String name, String doc, Param... params) {
        prim(name, EFFECT, VOID, true, doc, Set.of(Place.EFFECT), params);
    }

    /** A modifier that works in every place. */
    private static void modifier(String name, String doc, Param... params) {
        prim(name, MODIFIER, VOID, false, doc, Set.of(Place.values()), params);
    }

    /** A modifier that is read from a card in play only: it stands in {@code static}. */
    private static void standing(String name, String doc, Param... params) {
        prim(name, MODIFIER, VOID, false, doc, Set.of(Place.STATIC), params);
    }

    /** A modifier that an effect gives, for the action or for as long as a {@code lasting} says; not in {@code static}. */
    private static void passing(String name, String doc, Param... params) {
        prim(name, MODIFIER, VOID, false, doc, Set.of(Place.LASTING, Place.EFFECT), params);
    }

    /** A modifier of what is under way, given in an effect; neither {@code static} nor {@code lasting}. */
    private static void once(String name, String doc, Param... params) {
        prim(name, MODIFIER, VOID, false, doc, Set.of(Place.EFFECT), params);
    }

    private static void query(String name, Type result, String doc, Param... params) {
        prim(name, QUERY, result, false, doc, Set.of(), params);
    }

    private static void initPrimitives() {
        // counters, pool, locking
        cost("lock", "Lock a minion or a card.", req("card", CARD));
        effect("unlock", "Unlock a minion or a card.", req("card", CARD));
        effect("wake", "The minion wakes: it ignores the requirement to be unlocked for reactions and blocks until the end of the action. "
                + "reactions: only reaction cards requiring that Discipline (Helena: \"attempt to block and/or play reaction cards that "
                + "require Auspex as if unlocked\"). blocks_only: block attempts only, no reaction card (No Secrets From the Magaji: \"may "
                + "attempt to block ... as if unlocked\" is not a wake, LSJ 20070208).", req("minion", MINION), opt("reactions", DISCIPLINE),
                opt("blocks_only", BOOL));
        cost("burn_blood", "Burn blood (or life, for an ally) from a minion.", req("minion", MINION), req("amount", INT));
        cost("burn_conviction", "Burn conviction cards from an imbued ([1 CONVICTION]: the VEKN imbued appendix); as a cost, "
                + "payable only with that many.", req("minion", MINION), req("amount", INT));
        effect("gain_conviction", "The imbued may gain a conviction card from the zones named (its controller's hand, ash heap "
                + "or library, the library shuffled afterwards): an optional choice of its controller. Beyond five it is "
                + "burned instead.", req("minion", MINION), opt("hand", BOOL), opt("ash_heap", BOOL), opt("library", BOOL));
        effect("recover", "An incapacitated imbued moves to its controller's ready region and gains 1 life, not above its "
                + "starting life (Bond, Jennie \"Cassie247\" Orne).", req("minion", MINION));
        effect("incapacitate", "The imbued goes to the incapacitated region.", req("minion", MINION));
        cost("burn_pool", "A Methuselah burns pool.", req("player", METHUSELAH), req("amount", INT));
        cost("borrow_strike", "Play a strike card from hand as part of this strike card (Blood of the Cobra [QUI]: \"play a "
                + "non-ranged strike that requires Quietus from your hand\"): its mode requiring the Discipline that the minion "
                + "can play (superior first), its blood cost paid, set aside with the round's strike cards and replaced. Its "
                + "strike is then used by use_borrowed_strike.", req("card", CARD), req("minion", MINION), req("discipline", DISCIPLINE));
        effect("use_borrowed_strike", "In a strike: resolve the strike of the card played by borrow_strike as if it were "
                + "ranged; a hand or melee weapon portion stays close range only (RTR 20010711).");
        cost("spend_transfers", "Use transfers of the current influence phase.", req("amount", INT));
        effect("gain_blood", "The minion gains blood from the blood bank.", req("minion", MINION), req("amount", INT));
        effect("slake", "The vampire gains the amount of blood another one gained, from one gain of the current combat "
                + "(in_combat) or action: its player chooses which when there are several (Slake the Thirst, LSJ 20100203); the "
                + "same gain may be answered again (LSJ 20100206-2).", req("vampire", MINION), req("from", MINION),
                opt("in_combat", BOOL));
        effect("add_blood", "Add blood from the bank to a vampire in an uncontrolled region (or counters to an imbued there: "
                + "Travis \"Traveler72\" Miller).", req("vampire", MINION), req("amount", INT));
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
        cost("burn", "Burn a card (to its owner's ash heap). A cost in \"burn X to do Y\" (Carlton Van Wyk).", req("card", CARD));
        effect("put_on", "Put a card on a minion, or on another card (Forger's Hammer on a weapon).", req("card", CARD),
                req("minion", CARD));
        effect("put_in_play", "Put a card in play in its controller's area. controller: under the control of that Methuselah "
                + "(the Holds of Anarchs: \"give this card to\").", req("card", CARD), opt("controller", METHUSELAH));
        cost("remove_from_game", "Remove a card from the game. A cost in \"remove X from the game to do Y\" (Anarch Convert, Emerald Legionnaire).", req("card", CARD));
        effect("move_to_ready", "Move a minion to its controller's ready region: from torpor, or from an ash heap (Emerald Legionnaire), "
                + "through the entering-play pipeline when it was not in play. no_contest: it contests no minion or title "
                + "in play and is a vampire of its own, whatever its name (Illusions of the Kindred).", req("minion", MINION),
                opt("no_contest", BOOL));
        effect("send_to_torpor", "Send a vampire to torpor.", req("vampire", VAMPIRE));
        effect("equip", "Equip the minion with the equipment card (requirements and cost apply as normal). "
                + "ignore_requirements: its requirements don't apply; half_cost: its pool cost is halved, rounded down "
                + "(Alastor). free: no cost is paid; no_contest: it does not contest any card in play (Horrid Reality).",
                req("minion", MINION), req("equipment", CARD), opt("ignore_requirements", BOOL),
                opt("half_cost", BOOL), opt("free", BOOL), opt("no_contest", BOOL), opt("cost_change", INT));
        effect("shuffle", "Shuffle a library or crypt.", req("zone", ZONE));
        effect("not_burned", "The ally that would be burned in combat is not burned, with 1 life if it has none (Left for Dead).");
        effect("lift_blood_curse", "Until the end of the game, the Blood Curse no longer prevents Assamites from committing "
                + "diablerie (Tajdid).");
        effect("swap_blocker", "The current block is made with this minion as the blocking minion instead (Shilmulo Deception).",
                req("minion", MINION));
        effect("return_action_card", "The action card of the current action returns to its owner's hand (Red Herring).");
        effect("arrange_top", "The Methuselah looks at the top cards of a library and puts them back in an order of their "
                + "choosing (Maris Streck: \"look at and rearrange the top 5 cards of your library\").", req("zone", ZONE), req("count", INT));
        effect("free_slave", "The slave is a slave no more (Virstania: \"remove his or her slave status\"): read as minion.freed, "
                + "which the slaves' own rules check.", req("minion", MINION));
        effect("shuffle_top", "Shuffle the top cards of a library or crypt among themselves (Anatole: \"shuffle the top 5 "
                + "cards of your library\").", req("zone", ZONE), req("amount", INT));
        effect("cut_library", "The Methuselah may cut their library once: the number of cards they choose (none for no cut) "
                + "goes from the top to the bottom (Unity: \"you can cut however you want\", LSJ 20060413).", req("player", METHUSELAH));
        effect("draw_crypt", "Draw cards from the crypt to the uncontrolled region.", req("player", METHUSELAH), req("amount", INT));

        // hands, libraries, ash heaps
        effect("draw", "A Methuselah draws cards from their library (not a replacement: no replacement effects apply).",
                req("player", METHUSELAH), req("amount", INT));
        effect("draw_up", "A Methuselah draws up to their hand size.", req("player", METHUSELAH));
        effect("discard_down", "A Methuselah discards (not replaced) down to their hand size, choosing the cards.",
                req("player", METHUSELAH));
        cost("discard", "Discard a card from hand to its owner's ash heap. It is replaced (Rulebook p. 16) unless replace is "
                        + "false; replace_later: not replaced until the discarding Methuselah's next master phase (Nightmares "
                        + "upon Nightmares).",
                req("card", CARD), opt("replace", BOOL), opt("replace_later", BOOL));
        effect("burn_random", "Burn cards at random from a zone (a hand).", req("zone", ZONE), req("amount", INT));
        effect("move_to_hand", "Move a card to its owner's hand (from a library or an ash heap; returning a played card); "
                + "to: another Methuselah's hand (Storage Annex's card to its controller, PIB 20150224).",
                req("card", CARD), opt("to", METHUSELAH));
        effect("move_to_library", "Move a card into its owner's library: on top, or at the bottom when bottom is true; "
                + "shuffle afterwards with shuffle() when the card says so.", req("card", CARD), opt("bottom", BOOL));
        effect("lose_title", "The vampire loses its title (Command of the Harpies, Wrath of the Inner Circle): as a yield, a "
                + "title card burned, a printed title lost for the rest of the game.", req("minion", MINION));
        effect("move_to_crypt", "Move a crypt card to the top of its owner's crypt (Gaspare Giovanni); bottom: to the bottom "
                + "(Memory's Fading Glimpse).", req("card", CARD), opt("bottom", BOOL));
        effect("move_to_ash_heap", "Move a card to its owner's ash heap without burning or discarding it (an exchange with "
                + "the ash heap: Garibaldi-Meucci Museum).", req("card", CARD));
        effect("reveal", "Show the card to all players (it goes into every player's known facts).", req("card", CARD));

        // counters, control, cards in play
        cost("add_counters", "Put counters on a card (not blood: a card's own counters). kind: counters of a kind of their "
                + "own, read by counters_of, on a minion too (Week of Nightmares' nightmare counters). owner: the Methuselah whose "
                + "counters they are (\"your corruption counters\": The Platinum Protocol).", req("card", CARD),
                req("amount", INT), opt("kind", COUNTERS), opt("owner", METHUSELAH));
        cost("remove_counters", "Burn counters from a card (of the kind, and the owner, if given).", req("card", CARD),
                req("amount", INT), opt("kind", COUNTERS), opt("owner", METHUSELAH));
        effect("store", "Move the card face down and out of play onto the holder (group G00028: Shilmulo Tarot); its "
                + "controller can look at it. Burned with the holder. With playable_by, that minion can play it as if from your "
                + "hand, not replaced (Echo of Harmonies [MEL]).", req("card", CARD), req("holder", CARD),
                opt("playable_by", CARD), opt("by_any_of", METHUSELAH), opt("as_if", DISCIPLINE));
        effect("become_ally", "The card becomes a mortal ally (Jake Washington) with that life, strength and bleed, in the "
                + "ready region; unique if unique is true. Not an ally outside play (LSJ 20071014).", req("card", CARD),
                req("life", INT), req("strength", INT), req("bleed", INT), opt("unique", BOOL), opt("placeholder", BOOL),
                opt("removed", BOOL), opt("controller", METHUSELAH));
        effect("release_replacement", "Any \"do not replace until\" of the card is ended, its controller drawing the "
                + "replacement owed (Black Hand Ritual).", req("card", CARD));
        effect("decline_block", "The Methuselah cannot attempt to block the current action again (Crocodile's Tongue).",
                req("player", METHUSELAH));
        effect("return_from_storage", "A vampire stored on a card goes back into play, in the region it left, locked if locked "
                + "is true (Descent into Darkness).", req("card", CARD), opt("locked", BOOL));
        effect("rearrange_equipment", "Beginning with the player and going clockwise, each Methuselah may move equipment "
                + "between their ready minions, one card at a time (Nod).", req("player", METHUSELAH));
        effect("make_liaison", "The vampire receives the unique Independent title of Liaison, 4 votes; a younger vampire "
                + "contesting it yields at once (Rise of the Nephtali).", req("minion", MINION));
        effect("move_blood", "Move blood from a minion to another minion (as much as it has, up to the amount); excess "
                + "over capacity drains.", req("from", MINION), req("to", MINION), req("amount", INT));
        effect("distribute_blood", "Move up to max blood from the minion, point by point, onto vampires in the zone (of the "
                        + "clan, if given), the controller choosing each point (Erlik as he enters play).",
                req("from", MINION), req("max", INT), req("zone", ZONE), opt("clan", CLAN));
        effect("burn_controlled_blood", "The Methuselah burns that much blood from vampires they control, choosing the "
                + "vampire for each point (\"for each counter, burn 1 blood from a vampire they control\").",
                req("player", METHUSELAH), req("amount", INT));
        cost("burn_edge", "The Methuselah burns the Edge (it returns to the central area, uncontrolled). As a cost, only "
                + "the Methuselah holding the Edge can pay it.", req("player", METHUSELAH));
        effect("take_control", "The Methuselah takes control of the card (a location stolen as an action, an event passed on: "
                + "Scourge of the Enochians). until_end_of_turn: temporary control (G00001), back to the previous "
                + "controller at the end of the turn (Puppet Master). until_unlock_of: until that Methuselah's next unlock phase, "
                + "ended before unlocking (Parmenides: \"your predator takes control of him until your next unlock phase\").", req("card", CARD), req("player", METHUSELAH),
                opt("until_end_of_turn", BOOL), opt("until_next_unlock", BOOL), opt("until_end_of_next_action", BOOL),
                opt("must_bleed_prey", BOOL), opt("until_end_of_next_turn", BOOL), opt("until_unlock_of", METHUSELAH),
                opt("until_end_of_minion_phase", BOOL));
        cost("spend_discard_phase_action", "Use the discard phase action of this discard phase (The Uncoiling: \"other "
                + "Methuselahs can use a discard phase action ... to burn this card\").", req("player", METHUSELAH));
        cost("spend_master_phase_action", "Use a master phase action (Tension in the Ranks: \"use a master phase action ... "
                + "to burn this card\").", req("player", METHUSELAH));
        effect("put_ally_in_play", "Put an ally (or retainer) card into play with life equal to its starting life, under "
                        + "the controller of the effect; its cost is paid as normal unless pay_cost is false. minion: a "
                        + "retainer goes on that minion (Compel the Spirit [NEC]). chooser: the Methuselah who makes the "
                        + "choices of its \"after it enters play\" trigger (Set's Call: the acting vampire's controller, "
                        + "LSJ 20030701-2). cost_change: a retainer's blood and pool costs changed by that much, each it has "
                        + "(Children of Stone [VIS]: -1).",
                req("card", CARD), opt("pay_cost", BOOL), opt("minion", MINION), opt("chooser", METHUSELAH), opt("cost_change", INT));
        effect("set_sect", "The vampire's sect becomes the sect (a set-layer effect, docs/design.md, Events and global rule "
                + "changes): permanent, unless in a lasting block.", req("vampire", MINION), req("sect", SECT));
        effect("become_vampire", "The card becomes a vampire (group G00054, docs/design.md: Cards that become vampires): its "
                        + "type layer becomes vampire, with the capacity and sect given and the clan of clan_of, read once as "
                        + "the effect resolves (ENGINE-CONV-013). Non-unique unless unique is true. Use minion(card) to name it "
                        + "afterwards. placeholder: a Master: Discipline card standing for a vampire (Shock Troops, G00113), with the "
                        + "basic level of the card's Discipline and none of its own text.",
                req("card", CARD), req("capacity", INT), req("sect", SECT), opt("clan_of", MINION), opt("unique", BOOL),
                opt("placeholder", BOOL), opt("clan", CLAN));
        effect("set_city", "Sets a city on the card, read by card.city (Blood Siege: the archbishop's city, taken from the prince "
                + "before the prince loses the title).", req("card", CARD), req("city", CITY));
        effect("choose_circle", "The vampire's controller chooses a circle (New Blood: Blood Brothers' circles, any name); "
                + "the vampire belongs to it. The engine offers the circles of the Blood Brothers in play and a new one of its own. "
                + "A card that names a circle (Achilles' Heel: \"choose a circle\") holds it the same way, read by same_circle. "
                + "like: no choice, but the circle of that Blood Brother; a choice only when it counts as of any circle (Thicker than Blood's draft effect).",
                req("vampire", CARD), opt("like", MINION));
        effect("exempt", "The Methuselah ignores the card's effects for the rest of the game (Recalled to the Founder).",
                req("player", METHUSELAH), req("card", CARD));
        effect("reverse_turn_order", "The direction of play is reversed: the next turn is the predator's; prey and predator, "
                + "and \"clockwise\", stay (Reversal of Fortunes, ENGINE-CONV-006).");
        effect("set_oust_reward", "The next predator to oust their prey earns this much pool instead of 6, every one of "
                + "simultaneous ousts (Political Flux, LSJ 20100116).", req("amount", INT));
        effect("pass_next_referendum_any", "The next referendum called by any vampire passes automatically, with no polling "
                + "(Charming Lobby; PIB 20110719: another Methuselah's vampire too; not a blood hunt, TOM 19950921).");
        effect("no_effect_on", "The card being played has no effect on the minion: each step of it that names the minion does "
                + "nothing (Resilient Mind; a Form of Corruption is not put on it, LSJ 20031223).", req("card", CARD),
                req("minion", MINION));
        effect("pass_control_counterclockwise", "Control of the card passes counter-clockwise, from its controller's predator "
                + "round, to the first Methuselah who controls a ready vampire of the sect, or the card is burned if none does "
                + "(The Admonitions).", req("card", CARD), req("sect", SECT));
        effect("pass_next_referendum", "The next referendum a vampire of the Methuselah calls this turn passes automatically, "
                + "with no polling (Cryptic Rider, LSJ 19980107). any_turn: the next one, whenever it is called (Malkavian "
                + "Rider Clause). sect: the first one a vampire of that sect calls (Día de los Muertos). until_next_turn: the next one before "
                + "the end of the Methuselah's next turn (Cryptic Rider's draft effect).", req("player", METHUSELAH),
                opt("any_turn", BOOL), opt("sect", SECT), opt("until_next_turn", BOOL));
        effect("gain_master_phase_action", "The Methuselah gets more master phase actions this master phase.",
                req("player", METHUSELAH), req("amount", INT));
        effect("reduce_cost", "The card being played costs less pool or blood (the player chooses which, within its cost): "
                + "The Shard.", req("card", CARD), req("amount", INT));

        // playing cards, cancels, replacements
        effect("cancel", "Cancel a card as it is played (docs/design.md, Cancel effects): it has no effect but still counts as "
                        + "played. Its cost is paid as normal unless cost_paid is false. A cancelled action card: the acting "
                        + "minion does not lock; a cancelled strike card: the minion chooses another strike (Rulebook p. 16).",
                req("card", CARD), opt("cost_paid", BOOL));
        effect("instead", "In a trigger on a 'would' event (replacing): the event does not happen; the rest of the trigger "
                + "replaces it. When several replacements apply, the player affected chooses which (ANK 20200905).");
        effect("cancel_referendum", "The current referendum is cancelled: no votes are counted, it neither passes nor fails.");
        effect("cancel_blood_hunt", "The passed blood hunt that would burn a vampire is cancelled: the vampire is not burned "
                + "(Absolution of the Diabolist, in the blood_hunt_burns window).");
        effect("choose_clan", "The card's controller chooses a clan (any but Caitiff and the imbued creeds), imprinted on the "
                + "card as the clan of the minion it is on, the sect left as it is (Clan Impersonation). clan: that clan, "
                + "with no choice (Unacceptable Appearance: \"considered a Pander\"). named: the clan is only named on the card, "
                + "read as card.chosen_clan, not given to its bearer (Trophy: Clan Respect).", req("card", CARD), opt("clan", CLAN),
                opt("named", BOOL));
        effect("take_action", "The minion takes an action now, out of the normal turn: its controller is the acting "
                + "Methuselah, the turn player stays who it is (ENGINE-CONV-005). bleed_prey: only the basic bleed of its prey "
                + "(The Portrait), none if it has bled this turn.", req("minion", MINION), opt("bleed_prey", BOOL));

        // actions, blocks, referendums
        effect("end_action", "The current action ends; unsuccessful unless stated. fails: \"the action fails\", which reached "
                + "resolution, so the same action can't be taken again (Alternate Personality, G00157); otherwise an action ended "
                + "before resolution with no successful block is effectively cancelled (ANK 20211015). after_combat: the action goes on "
                + "until the combat it starts is over, the same acting minion and the effects applied during it still holding, "
                + "and then ends (Ensconced, LSJ 20070217).", opt("successful", BOOL), opt("fails", BOOL), opt("after_combat", BOOL));
        effect("call_blood_hunt", "A blood hunt referendum is called on the vampire at once, as after a diablerie but with no "
                + "diablerie (Abactor: \"independent of the action, just as if they had committed diablerie\").",
                req("vampire", MINION));
        effect("change_target", "Change the target Methuselah of the current directed action (back to state A, docs/design.md).",
                req("action", ACTION), req("player", METHUSELAH));
        effect("attempt_block", "The minion attempts to block the current action. any_seat: ignoring the prey, predator and "
                + "target restrictions on who may block, and only those (Eagle's Sight [AUS], RTR 19950413).", req("minion", MINION),
                opt("any_seat", BOOL));
        effect("block_fails", "The current block attempt fails (or is cancelled): the action goes on as if this minion had "
                + "not attempted to block.");
        effect("abstain", "The vampire abstains: its cast votes and ballots are cancelled.", req("minion", MINION));
        effect("coerce_votes", "In a referendum, the minion's controller picks that many ready vampires with votes, none older "
                + "than the minion, one at a time; each abstains, its cast votes and ballots cancelled. change: they may instead "
                + "make its votes go a way of their choice: cast ones are changed, and one that hasn't cast may only cast them "
                + "that way or abstain (Kindred Coercion [DOM], RTR 19991001). younger: only vampires younger than the minion "
                + "(Kindred Manipulation). sect: only vampires of that sect (Queen Anne). title: only vampires with that title, of any age (Ellison Humboldt: \"force a ready prince "
                + "to cast votes and ballots as Ellison's controller wishes\"). only: that vampire alone (Mustafa, forced by an "
                + "older Toreador's controller).", req("minion", MINION), req("count", INT),
                opt("change", BOOL), opt("younger", BOOL), opt("title", TITLE), opt("any_age", BOOL), opt("not_acting", BOOL),
                opt("sect", SECT), opt("only", MINION));

        // combat
        effect("damage", "Inflict damage (a strike's damage when used in a strike). unpreventable: no prevention step; "
                        + "environmental: not inflicted by a minion (glossary): it can't be dodged and isn't reduced by effects "
                        + "keyed on the opposing minion (Nephandus, PIB 20111017). Outside combat the target may be a retainer "
                        + "(Cryptic Mission). never_aggravated: a strike's damage no effect makes aggravated (Psychic Assault).",
                req("target", MINION), req("amount", INT),
                opt("aggravated", BOOL), opt("unpreventable", BOOL), opt("environmental", BOOL),
                opt("only_preventable_by", DISCIPLINE), opt("or_by", DISCIPLINE), opt("never_aggravated", BOOL));
        effect("strike_at_retainer", "The minion's strike this round targets that retainer of the opposing minion instead of "
                + "the minion (Target Retainer).", req("minion", MINION), req("retainer", CARD));
        effect("damage_retainer", "Inflict damage on a retainer: it loses that much life (aggravated damage is normal damage to "
                + "it, Rulebook glossary) and is burned at 0 life. Resolved at once, with no prevention (Body of Sun).",
                req("retainer", CARD), req("amount", INT), opt("aggravated", BOOL));
        effect("trade", "You may trade with a Methuselah who agrees: pool, cards from hand (one for one, so no hand ends "
                + "below its size) and cards you control, the offer built item by item and accepted or declined whole "
                + "(Succubus Club).");
        effect("pool_for_votes", "In a referendum: each Methuselah, from you clockwise, may burn pool for votes, per votes "
                + "for each pool (you: you_per), a vote source of their own named after the card (Business Pressure).",
                req("per", INT), req("you_per", INT));
        effect("prevent", "Prevent damage of a pending damage event.", req("damage", DAMAGE), req("amount", INT));
        standing("prevention_bonus", "When the equipment prevents damage in combat, it prevents that many more points (Blood "
                + "Tempering: \"it can prevent 1 additional point\").", req("equipment", CARD), req("amount", INT));
        effect("end_combat", "Combat ends. In a strike it is a combat-ends strike: it resolves before all others and at any range "
                + "(Rulebook p. 33). abort: pending strikes are dropped (Rötschreck). after_resolution: combat ends right after this "
                + "strike's resolution instead; the strike is not a combat-ends strike, its damage is prevented and mended as normal, and "
                + "a dodge does not stop combat from ending (Anesthetic Touch, LSJ 20011210). replaceable: an abort that a \"combat would end\" "
                + "effect may still replace, or a queued combat follow (Rötschreck, RTR 20020501). unless_dodged: with after_resolution, "
                + "a dodged strike does not end combat (Autonomic Mastery [DOM]).", opt("abort", BOOL), opt("after_resolution", BOOL),
                opt("replaceable", BOOL), opt("unless_dodged", BOOL));
        effect("hand_strike", "Strike: a hand strike, damage equal to the minion's strength, at close range (Rulebook p. 33). "
                        + "bonus: at +X damage. unpreventable_by: its damage can't be prevented by cards requiring that "
                        + "discipline (Bollix [tha]: Fortitude). aggravated: its damage is aggravated (Donnybrook [pro]).",
                opt("bonus", INT), opt("unpreventable_by", DISCIPLINE), opt("aggravated", BOOL));
        effect("additional_strike", "The minion gets additional strikes this round (Rulebook p. 31). limited: it counts "
                        + "against the one source of additional strikes per round (docs/design.md, Limited effects); a limited one when the limit "
                        + "is used already gives none (a weapon struck with again). weapon: only usable to strike with that weapon "
                        + "(Kpist m/45).",
                req("minion", MINION), req("amount", INT), opt("limited", BOOL), opt("dodge_only", BOOL), opt("hand_only", BOOL),
                opt("weapon", CARD));
        effect("press", "A press. continue_only: only usable to continue combat; end_only: only usable to end combat, against "
                + "the opposing minion's press to continue (Open Grate). minion: the combatant who gets it, when the card giving it is "
                + "not that minion's (Police Department, a location: \"give a press to a minion you control\").",
                opt("continue_only", BOOL), opt("end_only", BOOL), opt("minion", MINION));
        effect("maneuver", "A maneuver. close_only: only usable to get to close range (Dance with the Devil); long_only: only to long range (Amria).",
                opt("close_only", BOOL), opt("long_only", BOOL));
        effect("weapon_strike", "Strike: use a weapon strike of a weapon the minion has (melee: a melee weapon, not a gun), "
                + "at +X damage (Decapitate); ranged: a ranged weapon's ranged strike, the gun it maneuvered with if it did "
                + "(Projectile).", opt("bonus", INT), opt("melee", BOOL), opt("ranged", BOOL));
        effect("prevent_only_by_equipment", "This round, the minion's damage can be prevented only by equipment (Strike at "
                + "the True Flesh: \"non-aggravated damage from this weapon's strikes cannot be prevented except by equipment\").",
                req("minion", MINION));
        effect("set_next_range", "Set the range of the next round of the current combat, if one comes (Target Head: \"you may "
                + "set the range for the next round\").", req("range", RANGE));
        effect("set_range", "Set the range of the current round (G00127): the determine range step is skipped. The first effect "
                        + "to set a round's range wins, and once it is set no other effect can be used to reset it (a card or "
                        + "ability whose use would set it is unusable), though other pre-range effects still can (RTR 19970630, "
                        + "ANK 20180720, PIB 20120214). Order: docs/design.md, Setting the range.",
                req("range", RANGE));
        effect("dodge", "Strike: dodge.");
        effect("grant_optional_maneuver", "The minion gets optional maneuvers for the current or resulting combat. next_round: "
                + "only during the next round, if there is one (Circle). long_only: only usable to get to long range "
                + "(Repulsion [pre]); close_only: only usable to get to close range, this round (Angel's Gift).",
                req("minion", MINION), req("count", INT), opt("next_round", BOOL), opt("this_round", BOOL), opt("long_only", BOOL),
                opt("close_only", BOOL));
        effect("mend_for", "Blood burned elsewhere mends that much of the damage at the mend step (Brother's Blood: \"burn his "
                + "own blood to heal or prevent destruction from damage taken by a member of this circle\"): the damage is "
                + "still inflicted, and the victim's own blood is used only for the rest.", req("damage", DAMAGE), req("amount", INT));
        effect("grant_optional_press", "The minion gets optional presses for the current combat. continue_only: only usable "
                + "to continue combat (Mighty Grapple [POT]).", req("minion", MINION), req("count", INT), opt("continue_only", BOOL), opt("end_only", BOOL));

        // modifiers
        modifier("bleed", "+X bleed (default: this minion).", opt("minion", MINION), req("amount", INT));
        modifier("stealth", "+X stealth (default: this minion).", opt("minion", MINION), req("amount", INT),
                opt("even_if_not_needed", BOOL));
        modifier("intercept", "+X intercept (default: this minion). against: only against acting minions of that kind "
                        + "(Carlton Van Wyk, The Unmasking: against vampires; Illuminate: against monsters).", opt("minion", MINION), req("amount", INT),
                opt("even_if_not_needed", BOOL), opt("against", MINION_KIND));
        once("votes", "The vampire gets votes in the current referendum.", opt("minion", MINION), req("amount", INT));
        modifier("cannot_block", "The minion cannot block.", req("minion", MINION));
        standing("cannot_block_vampires", "The minion cannot block a vampire's action (Mylan Horseed).", req("minion", MINION));
        standing("cannot_block_older", "The vampire cannot block older vampires (Kuta).", req("minion", MINION));
        modifier("cannot_cancel_frenzy", "The minion cannot cancel frenzy cards: no card it plays and no ability of a card on "
                + "it cancels a frenzy card as it is played (Taming the Beast).", req("minion", MINION));
        standing("no_cards_requiring_title", "Cards that require a title of another sect than except_sect cannot be played on the "
                + "minion nor while it is acting (Hiding in the Open: \"cards which require a non-Laibon title\").",
                req("minion", MINION), opt("except_sect", SECT));
        standing("life_from_bearer", "A retainer that would lose life or be burned: its bearer burns a blood or life instead, "
                + "and the retainer is burned only if the bearer can't (Ilomba).", req("retainer", CARD));
        standing("damage_cap", "Damage from any one effect to the minion above the amount is ignored (Remnant of the Endless "
                + "Storm: \"if any effect does more than 2 damage ... ignore the excess\").", req("minion", MINION), req("amount", INT));
        standing("life_steal_backlash", "A vampire that steals life from the minion takes 1 damage for each point stolen "
                + "(Tunnel Runner).", req("minion", MINION));
        standing("stored_names_as_superior", "The minion plays cards named as the cards stored on the holder as if it had the "
                + "Disciplines they require at the superior level (Inceptor).", req("minion", MINION), req("holder", CARD));
        modifier("cannot_be_blocked_by_younger", "Vampires younger than the minion cannot block its action (Neutral Guard [OBE]).",
                req("minion", MINION));
        modifier("blocker_cost", "The minion burns that much more blood to attempt to block any action (Giovanni "
                + "Discrimination); one that can't pay can't attempt. older_only: only against an acting vampire older than the "
                + "minion (Angela Preston). vampires_only: only to block a vampire (Muhandis).", req("minion", MINION), req("blood", INT), opt("older_only", BOOL),
                opt("vampires_only", BOOL));
        modifier("block_cost", "Vampires must burn that much blood to attempt to block the minion's action (Neutral Guard [for]); "
                + "younger_only: only vampires younger than the minion (Ferox). what_they_can: a vampire with too little blood "
                + "still attempts, burning what it has (Archon, Camarilla Exemplary: \"vampires attempting to block burn 1 "
                + "blood\", LSJ 19970707); otherwise one that can't pay can't attempt. sect: only vampires of the sect (Hafsa, The Watcher: "
                + "\"Camarilla vampires must burn 1 blood to attempt to block Hafsa\"). without: minions with that Discipline pay "
                + "nothing, and an ally without it can't attempt (Tenebrous Form [OBT]). corrupted_by: only minions with that Methuselah's "
                + "corruption counters, allies paying in life (Sergio Bueno).", req("minion", MINION), req("blood", INT),
                opt("younger_only", BOOL), opt("what_they_can", BOOL), opt("without", DISCIPLINE), opt("below_capacity", INT), opt("sect", SECT),
                opt("allies_too", BOOL), opt("corrupted_by", METHUSELAH));
        modifier("long_range_each_round", "While the minion is in combat, each round is at long range: the determine range step "
                + "is skipped (Neutral Guard [obe], G00127).", req("minion", MINION));
        modifier("cannot_gain_edge", "The Methuselah cannot gain the Edge: if they would, it is burned instead (Leverage).",
                req("player", METHUSELAH));
        modifier("cannot_block_clan", "The minion cannot block the actions of vampires of the clan (Destructive Secrets: "
                + "\"cannot block Nosferatu until the end of the turn\").", req("minion", MINION), req("clan", CLAN));
        modifier("cannot_be_blocked_by_clan", "Vampires of the clan cannot block the minion's actions (Clan Loyalty: \"no "
                + "vampires of that clan may block the acting vampire for the remainder of the turn\"). younger_only: only the younger ones "
                + "(Aisling Sturbridge: \"younger Tremere cannot block Aisling\").", req("minion", MINION), req("clan", CLAN),
                opt("younger_only", BOOL));
        modifier("cannot_take_directed_actions", "The minion cannot take directed actions (Aabbt Kindred, unless Nefertiti is ready).",
                req("minion", MINION));
        standing("every_hand_size", "Every Methuselah's hand size changes (Jan Pieterzoon: \"every Methuselah's hand size is "
                + "reduced by 1\").", req("amount", INT));
        standing("no_votes_against_with_counters", "In the current referendum, vampires with any counters of the kind cannot "
                + "cast votes or ballots against it (Khay'tall: corruption counters).", req("kind", COUNTERS));
        standing("damage_reduction_from_clan", "Damage minions of the clan inflict on the minion is reduced to 0 (Saulot: Baali).",
                req("minion", MINION), req("clan", CLAN));
        modifier("torpor_instead_of_blood_hunt", "A blood hunt that passes on the vampire sends it to torpor instead of "
                + "burning it, before any card could be played as it would burn (Genina: no Lay Low, ANK 20220810).",
                req("minion", MINION));
        modifier("immune_to_damage_from_kind", "Damage from minions of that kind is not inflicted on the minion, unpreventable "
                + "or outside combat too (Helena [MERGED]: demons; LSJ 20010627).", req("minion", MINION), req("kind", KINDS.and("ally", "any ally", "retainer", "any retainer")));
        modifier("bleed_bonus_vs", "The minion gets that much bleed and stealth when bleeding the Methuselah (Hexaped: \"+1 "
                + "bleed and +1 stealth when bleeding the Methuselah with that link counter\").", req("minion", MINION),
                req("player", METHUSELAH), req("bleed", INT), req("stealth", INT));
        standing("bleed_against", "Vampires with capacity at most capacity_at_most get amount bleed against the Methuselah "
                + "(Aranthebes). clan: only vampires of the clan (Hektor: \"Baali get +1 bleed against you\").", req("player", METHUSELAH),
                req("capacity_at_most", INT), req("amount", INT), opt("clan", CLAN), opt("titled", BOOL));
        standing("title_votes", "Vampires with the title get amount votes in the current referendum (Maldavis: primogen).",
                req("title", TITLE), req("amount", INT));
        standing("off_turn_actions", "Unlocked minions of the clan may take actions in any Methuselah's minion phase, ready or "
                + "not (Madness Network, RTR 19950509; docs/design.md, Madness Network).", req("clan", CLAN));
        standing("may_block_actions_on", "Unlocked minions of the clan may attempt to block an action aimed at the card, beside "
                + "the normal blockers (Madness Network's burn action).", req("card", CARD), req("clan", CLAN));
        standing("clan_and_sect_from", "The minion has the clan and sect imprinted on the card (Derange; ENGINE-CONV-013).",
                req("minion", MINION), req("card", CARD));
        modifier("cannot_be_blocked", "The minion's actions cannot be blocked (except: actions of that kind can; "
                        + "by: only minions of that kind cannot block, others still can; small_monsters: vampires with capacity less than 7 "
                        + "and monster allies who cost less than 4 pool, Project; non_zombie_allies: allies but zombies, Force of Personality [PRE]; titled_vampires: Propaganda; small_noninfernal: non-infernal vampires with "
                        + "capacity less than 6, Notorious Brutality).",
                req("minion", MINION), opt("except", ACTION_KIND), opt("by", MINION_KIND));
        once("treated_as_ally", "The vampire is a mortal ally for the scope (The Grandest Trick): its blood is its life, "
                        + "it cannot spend or burn blood or use Disciplines, aggravated damage is normal damage, at 0 life it "
                        + "burns. It has no starting life (LSJ 20011214-1). 'As if' requirement grants still work, as for an "
                        + "ally playing a card as a vampire (LSJ 20070301). Attributes that only vampires have are paused "
                        + "(ENGINE-CONV-010). No effect on a minion that is not a vampire.",
                req("minion", MINION));
        modifier("strikes_from", "The minion can use the strikes the card's mode gives (written as the mode's strike), for the "
                + "scope, wherever the card is (Veiled Sight [CHI]: \"this blocking vampire can strike: ...\").",
                req("minion", MINION), req("card", CARD));
        standing("combat_cards_as_superior", "Vampires with the basic level of the discipline can play combat cards requiring "
                + "it as if they had it at superior (Tremere Convocation).", req("discipline", DISCIPLINE));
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
                opt("exclusive", BOOL), opt("card_type", CARD_TYPE), opt("not_card_type", CARD_TYPE), opt("once_each_combat", BOOL), opt("once_each_turn", BOOL));
        modifier("strike_cost", "The minion's strikes cost more blood (life, for an ally), paid when the strike is chosen. against: "
                        + "only its strikes against that minion, not those aimed at cards on it (Lucian, LSJ 20090528-2). A minion "
                        + "committed to a strike that it cannot pay for gets no strike (ENGINE-CONV-012).",
                req("minion", MINION), req("amount", INT), opt("against", MINION), opt("cards_only", BOOL));
        modifier("immune_to_tag", "Cards with the tag cannot choose the minion as a target (Sire's Index Finger: \"immune to "
                + "frenzy cards\").", req("minion", MINION), req("tag", TAG));
        modifier("immune_to_named", "Cards of that name cannot choose the minion as a target (Johann Matheson: \"cards named "
                + "Ecstasy ... cannot target Johann\").", req("minion", MINION), req("name", CARD_NAME));
        modifier("last_stand", "When any Methuselah other than the player is ousted, the current turn ends once the current "
                + "action is over, with no discard phase, the card is burned, and the ousted Methuselah's predator takes the next "
                + "turn (if several were ousted, the first clockwise from the turn player's left) (Last Stand, LSJ 20090731).",
                req("player", METHUSELAH));
        modifier("coin_dodge", "For each strike made against the minion a coin is flipped: tails, the strike has no effect "
                + "on it (as a dodge would); once heads comes up, no more (Gemini's Mirror [OBF], LSJ 20031118).",
                req("minion", MINION));
        modifier("every_methuselah_votes", "Each Methuselah gets that many votes in each referendum, a source of their own "
                + "named after the card (Vox Senis).", req("amount", INT));
        modifier("double_blood_costs", "Cards that cost blood cost the minion twice as much, before additions and "
                + "subtractions (Thin-Blooded Seer, PIB 20150917).", req("minion", MINION));
        modifier("acting_reaction_cost", "Reaction cards requiring the discipline cost more blood while the minion is acting "
                + "(Orb of Ulain); several of one card add it once. With no discipline, every reaction card (Nergal); intercept_only: "
                + "only reactions that grant intercept (Din of the Damned).",
                req("minion", MINION), req("blood", INT), opt("discipline", DISCIPLINE), opt("intercept_only", BOOL));
        modifier("no_equipment_intercept", "Equipment cannot grant intercept: their intercept is lost while this holds (Din of "
                + "the Damned, for the action).");
        standing("no_pool_gain_own_turn", "A Methuselah cannot gain pool during their own turn unless they have the Edge or at "
                + "least 1 victory point; the pool goes to the blood bank instead (The Rising).");
        standing("kind_starting_life", "Allies and retainers of the kind come into play with more life (Carmine Giovanni: "
                + "\"Wraiths come into play with 1 additional life\"). player: only those that Methuselah controls (Ashur-uballit: "
                + "\"zombies ... you recruit or employ\").", req("kind", KINDS), req("amount", INT), opt("player", METHUSELAH));
        standing("vampire_action_cost", "Action cards that put a vampire in play (become_vampire: The Embrace) cost the minion "
                + "more or less blood (Azaneal: -1), never below 0.", req("minion", MINION), req("amount", INT));
        modifier("becomes_red_list", "The minion is Red List (Red List, Trumped-Up Charges), in a lasting game block or "
                + "a static of a card on it.", req("minion", MINION));
        modifier("not_red_list", "The minion is no longer Red List (Priority Shift; Valerius Maior merged).", req("minion", MINION));
        modifier("gains_infernal", "The minion is infernal (Barbaro Lucchese's taint counters: \"the minion becomes "
                + "infernal\"), in a lasting block.", req("minion", MINION));
        standing("discard_action_replaced_at_unlock", "A card discarded as a discard phase action is replaced only as its "
                + "Methuselah's next unlock phase begins, before anything unlocks (Port Authority, ANK 20200629-2).");
        modifier("immune_to_reactions", "Reaction cards requiring the Discipline do not affect the minion (Perfect Clarity "
                + "[tha]): during its action they are not played, but for those that only give intercept to a blocker; a "
                + "bleed redirection is stopped too (LSJ 20010621).", req("minion", MINION), req("discipline", DISCIPLINE));
        modifier("reflect_hand_damage", "If the opposing minion's hand strike deals damage this round, even if it is "
                + "prevented, the opposing minion takes as much environmental damage at the same strike resolution (King of "
                + "the Mountain [FOR], RTR 19970630).", req("minion", MINION));
        modifier("torpor_on_hand_damage", "If any damage from the minion's hand strikes is successfully inflicted this round, "
                + "the opposing vampire burns that much blood and goes to torpor, or the opposing ally is burned (Basilisk's Touch), "
                + "at the mend step.", req("minion", MINION), req("blood", INT));
        modifier("optional_press_each_round", "While the minion is in combat, it gets 1 optional press each round (Fear of the "
                + "Void Below); end_only: only usable to end combat.", req("minion", MINION), opt("end_only", BOOL));
        modifier("random_discard_each_round", "While the minion is in combat, its controller discards 1 card at random at each "
                + "round's normal strike resolution (Fear of the Void Below [DAI]).", req("minion", MINION));
        modifier("sets_range", "The minion's controller chooses the range of the round, before range is determined (Internal "
                + "Recursion [tem], in a lasting first_round): a range setter as in G00127.", req("minion", MINION));
        modifier("unusable_equipment", "The equipment cannot be used (Gift of Bellona [VAL]: its strike is not offered; Lucian's stolen equipment: nor its "
                + "abilities).",
                req("equipment", CARD));
        modifier("face_down", "The card is turned face down, out of play, for the scope (Dagger's and Kerrie's ranged strike: "
                + "until the end of the action): it can't be used, and an effect that burns it at the end of a round or action "
                + "leaves it (Baal's Bloody Talons, Cleave: LSJ 20100211-2).", req("card", CARD));
        modifier("damage_on_strike", "The minion takes that much unpreventable damage when it strikes in combat (Putrefaction "
                + "[THN]), at the strike's resolution.", req("minion", MINION), req("amount", INT));
        modifier("cancel_maneuvers", "Once each round, the minion's controller may cancel a maneuver used by the minion opposing "
                + "it in combat (Rigor Mortis [THN]).", req("minion", MINION));
        modifier("may_decline_strike", "The minion may choose not to strike (a decision when strikes are chosen). It releases a "
                        + "minion committed to a strike only if it came into effect after the commitment (LSJ 20071017, "
                        + "LSJ 20090528-2-2; ENGINE-CONV-012).",
                req("minion", MINION));
        modifier("does_not_unlock", "The minion (or card: Corporal Reservoir) does not unlock as normal.", req("minion", CARD));
        modifier("cannot_repeat_action", "The minion cannot perform the same action again.", req("minion", MINION), req("action", ACTION));
        modifier("title", "The vampire has the title (a card representing a title; city: a prince's or baron's city). A vampire "
                + "holds one title: one gained replaces the one it had (Rulebook p. 39). Two vampires in play claiming the same "
                + "city, or the same unique title, contest it and are treated as having no title (p. 18).",
                req("minion", MINION), req("title", TITLE), opt("city", CITY));
        modifier("capacity", "The vampire's capacity changes. From a card representing a title, only while the bearer holds "
                + "that title: none while it is contested or replaced (G00038, TOM 19960210).", req("minion", MINION),
                req("amount", INT));
        standing("diablerist_cannot_take", "A vampire diablerizing the bearer cannot take this card (Soul Gem of Etrius).",
                req("card", CARD));
        standing("cost_change", "Cards named card_name cost more or less pool to play (for player, or on target).",
                req("card_name", CARD_NAME), req("pool", INT), opt("player", METHUSELAH), opt("target", MINION), opt("blood", INT));

        modifier("hand_size", "The Methuselah's hand size changes (Rulebook p. 16: unreplaced cards count against it). "
                + "after_round: only once the combat is past that round (Relentless Pursuit [POT]: \"if another round of "
                + "combat starts\").", req("player", METHUSELAH), req("amount", INT), opt("after_round", INT));
        modifier("bleed_burn_cap", "\"If you would burn more than 2 pool to a bleed, you burn 2 pool instead\" (Protected Resources): "
                + "the Methuselah burns at most that much for a bleed; the bleed amount is unchanged (LSJ 20030211), so the "
                + "bleed is still successful and gives the Edge, and the cap applies after every bleed modifier (TOM 19960413).",
                req("player", METHUSELAH), req("amount", INT));
        standing("cannot_hunt", "The vampire cannot take the hunt action (Restricted Vitae: unless it must hunt).",
                req("minion", MINION));
        modifier("cannot_take_political_actions", "The vampire cannot take political actions (Gillian Krader).",
                req("minion", MINION));
        standing("burned_instead_of_contest", "The card cannot be contested: if a second copy would enter play, the first "
                + "copy in play is burned instead (Jimmy Dunn, San Nicol\u00e1s de los Servitas).", req("card", CARD));
        standing("directed_action_cost", "Another Methuselah's directed actions that name the minion among their targets cost "
                + "that much more pool, paid with the action's cost as it succeeds (Ambrosio Luis Mon\u00e7ada; an action of "
                + "the minion's own controller is not directed at it, LSJ 20030214-2). blood: the cost is in blood, paid by the "
                + "acting minion (\u00c9tienne Fauberge). except_clan: not for an acting vampire of that clan (Hazimel). or_life: blood "
                + "or life, so an ally pays life (Fran\u00e7ois \"Warden\" Loehr); monsters_only: only an acting monster pays (Lock). "
                + "younger_and_allies: only an acting younger vampire or ally pays (Transcendent Laibon).",
                req("minion", MINION), req("pool", INT), opt("blood", BOOL), opt("except_clan", CLAN), opt("or_life", BOOL),
                opt("monsters_only", BOOL), opt("younger_and_allies", BOOL));
        standing("requirement_cost", "Allies and retainers requiring the clan or the Discipline cost the minion that much more "
                + "or fewer blood or pool, off each cost the card has (Little Tailor of Prague, ENGINE-CONV-027). clan_only: the "
                + "clan alone, the Discipline left out; allies_only: allies, not retainers (Inyanga: \"allies requiring a Gangrel\").",
                req("minion", MINION), req("clan", CLAN), req("discipline", DISCIPLINE), req("amount", INT),
                opt("clan_only", BOOL), opt("allies_only", BOOL));
        modifier("drain_at_strike_resolution", "At the normal strike resolution of each round, even at long range, 1 blood or "
                + "life (that much) moves from the minion to the card (Darkness Within); none if combat ends first.",
                req("minion", MINION), req("card", CARD), req("amount", INT));
        effect("mirror", "The minion may play the combat card, in an ash heap, as if from its controller's hand, for the rest "
                + "of the current combat step: not replaced, back to the ash heap after; it meets a card's Discipline "
                + "requirement with the basic level of one Discipline it lacks (Reality Mirror). Other requirements stand "
                + "(LSJ 20020426). own: from the minion's controller's own ash heap, with its requirements as they are, and removed "
                + "from the game when it would be burned (Spiritual Guidance).", req("card", CARD), req("minion", MINION),
                opt("own", BOOL));
        effect("move_blood_from_card", "Move that much blood from a card to a vampire (Darkness Within's blood after combat); "
                + "excess drains.", req("card", CARD), req("minion", MINION), req("amount", INT));
        standing("combat_disciplines_superior", "The vampire plays combat cards as if it had the superior level of each "
                + "Discipline it has (Haven Affinity).", req("minion", MINION));
        standing("must_take_card_action", "In its controller's minion phase the minion must take the action of the ability named \"forced\" "
                + "of a card tagged forced_action on it, unless it must hunt (Lunatic Eruption); once it has taken one this turn, or "
                + "with none it can take, it is free (LSJ 20090226).", req("minion", MINION));
        modifier("no_additional_strikes", "The minion cannot use any additional strikes (Rigor Mortis); the ones it gained are "
                + "lost.", req("minion", MINION));
        modifier("undodgeable_strikes", "The minion's strikes cannot be dodged (Shadow Feint [CEL][OBF]); melee_only: only its "
                + "strikes with melee weapons (Elihu).", req("minion", MINION), opt("melee_only", BOOL));
        modifier("cannot_dodge", "The minion cannot use a dodge (Skin Trap).", req("minion", MINION));
        modifier("cannot_gain_blood", "The minion cannot gain blood or life: what it would gain goes to the blood bank (Blood "
                + "Clots, Ex Nihilo).", req("minion", MINION));
        standing("inflicts_no_damage", "The minion's strikes inflict no damage in combat (Ex Nihilo).", req("minion", MINION));
        standing("cannot_play_superior", "The minion cannot play cards at the superior level of a Discipline (Fata Amria).",
                req("minion", MINION));
        modifier("no_target_change", "Minion cards that would change the target of the current bleed are not playable: \"cancel "
                + "a minion card that would change the target of the bleed as it is played (no cost is paid)\" (Contingency "
                + "Planning), which comes to the same.");
        standing("edge_from_bleed", "If the Methuselah's predator would get the Edge for successfully bleeding them, they get it "
                + "instead (Edge Vitiation [SER]).", req("player", METHUSELAH));
        modifier("votes_for_blood", "In this referendum any ready vampire may burn blood for votes, 1 vote for each blood "
                + "(Blood Siege), a source of its own cast with the vampire's votes. clan, sect: only those vampires (Tegyrius, "
                + "Vizier; Rant!); min_capacity: only vampires with at least that capacity, and double_above: 2 votes for each "
                + "blood above that capacity (Mob Rule).", opt("clan", CLAN), opt("sect", SECT), opt("min_capacity", INT),
                opt("double_above", INT));
        standing("cannot_gain_title", "The vampire cannot receive any title (Lena Rowe): a title card can't be put on it, "
                + "and a title card's title gives it nothing. except_anarch: Anarch titles still come (Persona Non Grata).",
                req("minion", MINION), opt("except_anarch", BOOL));
        modifier("ballots", "+X ballots in the prisci sub-referendum (Rulebook p. 40: each ready priscus has 1; Gratiano: "
                + "\"+1 ballot\"), cast with the vampire's votes.", req("minion", MINION), req("amount", INT));
        standing("any_discipline_basic", "The vampire may play cards that require a Discipline as though it had the basic "
                + "level of that Discipline (Ian Forestal); not Maleficia or Striga, which are not Disciplines.",
                req("minion", MINION));
        standing("aim_from_library", "As the minion chooses a gun strike, the first aim card from the top of its controller's "
                + "library is offered with the aims in hand, at no cost, its requirements the minion's to meet; the library is "
                + "shuffled after (Mikael Birkholm, LSJ 20100511).", req("minion", MINION));
        standing("master_discipline_superior", "Each Master: Discipline card on the vampire gives it the superior level of its "
                + "Discipline (Ian Forestal).", req("minion", MINION));
        standing("unlock_blood_cost", "The minion burns that much blood to unlock in its controller's unlock phase; one that "
                + "can't stays locked (Whispers of the Nictuku: \"every Nosferatu burns 1 additional blood to unlock\").",
                req("minion", MINION), req("blood", INT));
        modifier("must_hunt", "The vampire must hunt if it can: it takes no other action until it has (Rulebook p. 20).",
                req("minion", MINION));
        modifier("sterile", "The vampire is sterile: it cannot take actions to put vampires into play (LSJ 20060815).",
                req("minion", MINION));
        standing("any_circle", "Blood Brothers play cards that require Sanguinus as if the minion were a member of any "
                + "circle (Angelo): same_circle holds between it and any minion.", req("minion", MINION));
        query("oldest_untitled_capacity", INT, "The capacity of the oldest ready untitled Laibon of the clan, 0 if there is "
                + "none (the kholo titles: \"not usable if there are any older ready untitled Laibon\").", req("clan", CLAN));
        pred(MINION, "count_named_on", INT, "Cards of that name on the minion, those that count as one too (counts_as); unlocked: only unlocked ones (Aye, "
                + "Orun). or_named: cards of that other name too, one that is both only once.",
                req("name", CARD_NAME), opt("unlocked", BOOL), opt("or_named", CARD_NAME));
        pred(CARD, "goes_by", BOOL, "The card has that name, or counts as a card of that name (counts_as): \"search your library for an Aye\".", req("name", CARD_NAME));
        pred(ACTION, "targets_card_on", BOOL, "The action targets a card on the minion (Bind the Night-Walker).", req("minion", MINION));
        pred(ACTION, "targets_card_of", BOOL, "The action targets a card the Methuselah controls (Peacemaker, Scry the "
                + "Hearthstone: \"directed at you (or a card you control)\").", req("player", METHUSELAH));
        prop(METHUSELAH, "used_discard_action", BOOL, "It is the Methuselah's turn and they have used a discard phase action "
                + "this discard phase (Count Jocalo).");
        prop(ACTION, "blocks_declined", BOOL, "Every Methuselah who may block has declined to (state C, Rulebook p. 26): \"after "
                + "blocks are declined\" (Ophidian Gaze [PRE][SER]).");
        pred(ACTION, "corruption_burned_by", BOOL, "Corruption counters owned by the Methuselah were burned during the action "
                + "(Rise of the Fallen).", req("player", METHUSELAH));
        prop(MINION, "has_superior_discipline", BOOL, "The vampire has some Discipline at the superior level (Field Training).");
        prop(ACTION, "targets_location_or_equipment", BOOL, "The action targets a location or an equipment in play (Bulscu: "
                + "\"during actions directed at a location or an equipment\").");
        prop(ACTION, "targets_non_mortal", BOOL, "The action targets a minion that is not mortal (Orun).");
        prop(METHUSELAH, "action_modifiers_in_hand", INT, "Action modifier cards in the Methuselah's hand (Glare of Lies [AUS][OBE]).");
        prop(MINION, "scarce_paid", INT, "The pool burned for the scarce penalty as the vampire was influenced (The Path of Tears).");
        prop(MINION, "bled_this_turn", BOOL, "The minion bled successfully this turn (Song of Pan).");
        prop(CARD, "first_named_on_bearer", BOOL, "The card is the earliest card of its name on its bearer: an effect counted "
                + "once for all copies (Orun's votes and burn).");
        pred(REFERENDUM, "chose", BOOL, "The terms chose the card (Promise of 1528: \"in the terms of which this Giovanni is "
                + "chosen\").", req("card", CARD));
        pred(REFERENDUM, "chose_minion_of", BOOL, "The terms chose a minion the Methuselah controls; clan: of that clan (Yoruba "
                + "Shrine).", req("player", METHUSELAH), opt("clan", CLAN));
        pred(METHUSELAH, "played_named_last_turn", BOOL, "The Methuselah played a card of that name during their previous turn "
                + "(Hanging Fermata).", req("name", CARD_NAME));
        modifier("press_step_burn", "The minion burns that much blood in the press step of each round of combat (Battle Frenzy).",
                req("minion", MINION), req("amount", INT));
        standing("play_as_vampire_from_card", "The ally plays cards requiring the basic level of the Discipline of each Master: "
                + "Discipline card on it as a vampire (Bima, LSJ 20071006).", req("minion", MINION));
        modifier("double_votes", "The vampire's votes are doubled when the referendum is tallied (Hall of Hades' Court [TEM]).",
                req("minion", MINION));
        modifier("ignore_votes_for_title", "Votes and ballots cast in favour by vampires with the title are ignored (Overseer).",
                req("title", TITLE));
        standing("capacity_for_others", "For cards played by other Methuselahs, the vampire has that much more capacity (Orun).",
                req("minion", MINION), req("amount", INT));
        standing("chosen_discipline_level", "The vampire has one more level of the Discipline chosen on the card (Spontaneous "
                + "Power).", req("minion", MINION), req("card", CARD));
        effect("coalition_votes", "In this referendum each Brujah antitribu that casts votes gets +1 vote, none of them "
                + "counted if the vampire abstains or any Brujah antitribu casts votes against it (Unexpected Coalition).",
                req("vampire", MINION));
        effect("next_actions_stealth", "The next X actions minions the Methuselah controls perform this turn, after the "
                + "current one, get +1 stealth (Veil the Legions [OBF]).", req("player", METHUSELAH), req("amount", INT));
        effect("next_action_stealth", "The minion's next action this turn gets that much stealth (Tangle Atropos' Hand [TEM]).",
                req("minion", MINION), req("amount", INT));
        modifier("extra_striker", "The minion strikes the opposing minion with a hand strike during normal strike resolution, as "
                + "if at close range; a dodge avoids it (Winged Second).", req("minion", MINION), req("opponent", MINION));
        modifier("discards_to_library", "Cards the Methuselah discards may go on top of the library instead of the ash heap "
                + "(Pandora's Whisper [MYT]).", req("player", METHUSELAH));
        cost("lock_named_on", "Lock that many unlocked cards of that name on the minion (Aye).", req("minion", MINION),
                req("name", CARD_NAME), req("count", INT));
        effect("swap_combatant", "The second minion becomes the combatant in place of the first, and combat continues (Ohoyo "
                + "Hopoksia, Free Fight).", req("old", MINION), req("new", MINION));
        effect("igoli", "Igoli's Loyalty: from the prey clockwise, each Methuselah with a ready titled vampire is offered pool to "
                + "cast all their votes and ballots in favour; each decline raises the offer by 1, the Ishtarri burning 1 blood, "
                + "until one accepts or the Ishtarri can't pay.", req("minion", MINION));
        effect("repeat_action", "After this action, the minion must attempt the same action, with the same target (Massassi's "
                + "Honor); the card is burned once that action is over, or at once if the action is not possible.", req("minion", MINION),
                req("card", CARD));
        effect("redistribute_circle", "Move blood and equipment among the Blood Brothers of the minion's circle, as its "
                + "controller wishes (Redistribution).", req("minion", MINION));
        standing("contest_in_blood", "The Methuselah may pay a vampire's contest with blood from the contested vampire or from "
                + "the minion, 1 blood for each pool (Olugbenga).", req("player", METHUSELAH), req("minion", MINION));
        standing("discipline_basic_for", "The Methuselah's vampires may play cards requiring the Discipline at the basic level "
                + "as though they had it, the card costing them extra blood more (Phagian); minion: only that vampire (Amulet of "
                + "Temporal Perception: \"this vampire can burn 1 blood to play a card requiring Temporis as if they had basic "
                + "Temporis\").", req("player", METHUSELAH),
                req("discipline", DISCIPLINE), req("extra", INT), opt("minion", MINION));
        standing("strikes_only_dodge_or_end", "The minion cannot strike except to dodge or end combat (Tanginé against a Salubri).",
                req("minion", MINION));
        standing("counts_as", "The card counts as a card of that name too, wherever it is, for cards that look for the name (goes_by, count_named_on, "
                + "count_name, lock_named_on). In play only in the mode the static stands in; an effect of another card that puts it in play from "
                + "elsewhere puts it there in that mode (419 Operation's draft effect: \"counts as an Aye or an Orun, even when not in play\").",
                req("name", CARD_NAME));
        standing("circle", "The minion belongs to that Blood Brother circle (Rulebook p. 41: \"Chicago Circle:\" on the card).",
                req("minion", MINION), req("name", CIRCLES));
        standing("untargetable", "The minion cannot be the target of other Methuselahs' actions (Secure Haven). capacity: only "
                + "of actions by allies and by vampires with that capacity or less (Veneficti: \"a directed action performed by an "
                + "ally or a vampire with capacity 6 or less\"). requiring: only of action cards requiring that Discipline "
                + "(True Faith: \"directed actions requiring Dominate or Presence\"); requiring_clan: cards requiring that clan "
                + "(Martinelli's Ring); master_cards: only other Methuselahs' master cards (Mimir).", req("minion", MINION), opt("capacity", INT),
                opt("requiring", DISCIPLINE), opt("requiring_clan", CLAN), opt("master_cards", BOOL));
        standing("targeting_cost", "Cards of the type that target the minion cost more pool (Secure Haven: master cards, "
                + "+1; the bleeding vampire counts, LSJ 20010817); player: only the cards that Methuselah plays (Walker Grimes: "
                + "\"cost you 1 additional pool\", LSJ 20081124-1).", req("minion", MINION), req("card_type", CARD_TYPE),
                req("pool", INT), opt("player", METHUSELAH));
        standing("tag_targeting_cost", "Cards with the tag played on the minion cost more pool (Lord Aaron Wesley Wilkshire: "
                + "\"frenzy cards played on Aaron cost +1 blood or pool\"; the pool is always offered).", req("minion", MINION),
                req("tag", TAG), req("pool", INT));
        standing("younger_reaction_cost", "Reaction cards cost vampires younger than the minion more blood while the minion "
                + "is acting (Conrad Adoula).", req("minion", MINION), req("blood", INT));
        standing("double_votes_of", "The votes of the Methuselah's vampires are doubled when the referendum is tallied "
                + "(Orlando Oriundus).", req("player", METHUSELAH));
        standing("hand_size_by_capacity", "Each Methuselah gets +1 hand size for each ready vampire with capacity above "
                + "that they control (Servius Marius Pustula).", req("capacity", INT));
        standing("no_uncontrolled_transfers", "The Methuselah cannot use transfers to move counters to or from their "
                + "uncontrolled minions (King's Rising).", req("player", METHUSELAH));
        modifier("cannot_use_weapons", "The minion cannot use weapons: their strikes, maneuvers and presses are not offered "
                + "(Count Germaine's opponents).", req("minion", MINION));
        standing("press_cost", "The minion's presses, to continue or to end combat, cost it that much blood or life more "
                + "(Decompose [THN]); it cannot press without it.", req("minion", MINION), req("amount", INT));
        standing("press_to_continue_cost", "A vampire burns that much blood after using a press to continue combat with the "
                + "minion (Petra).", req("minion", MINION), req("blood", INT));
        standing("no_replacement_while_acting", "While the minion is acting, the cards it plays are not replaced until the end "
                + "of the action (Skidmark, Minor Curse [mal]); until_discard_phase: until the discard phase of that turn "
                + "(Minor Curse [MAL]).", req("minion", MINION), opt("until_discard_phase", BOOL));
        modifier("burn_instead_of_torpor", "If the vampire would go to torpor in combat, it is burned instead (Ahriman's "
                + "Demesne [OBT], Hector Trelane).", req("minion", MINION));
        standing("unmet_power", "Each imbued can have and use one power card whose requirements it doesn't meet (Edge "
                + "Explosion).");
        standing("title_yields_contest", "The vampire's title, if it would be contested, is yielded at once (Victor "
                + "Pelletier).", req("minion", MINION));
        standing("title_wins_contest", "Any vampire contesting the vampire's title yields it in its unlock phase instead of "
                + "paying (Hardestadt, Rafael de Corazon: \"any vampire contesting his title must yield during their unlock "
                + "phase\").", req("minion", MINION));
        standing("own_title_contest_cost", "Contesting a title costs the vampire that much more blood (Vasily: \"+1 blood "
                + "unless you have the Edge\").", req("minion", MINION), req("amount", INT));
        standing("location_burn_cost", "Actions aimed at a location the Methuselah controls cost that much more blood, paid "
                + "as the action succeeds (Hiram \"Hide\" DeVries: \"actions to burn a location you control cost 1 additional "
                + "blood\").", req("player", METHUSELAH), req("blood", INT));
        standing("immune_to_gehenna", "Gehenna events in play do not affect the vampire: the statics of a card tagged gehenna "
                + "naming it are not read (Karen Suadela).", req("minion", MINION));
        standing("immune_to_weapons", "Damage from weapons, ranged or melee, does nothing to the minion (Mictlantecuhtli).",
                req("minion", MINION));
        standing("master_disciplines_trifles", "Master: Discipline cards the Methuselah plays are trifles (Reiner Stoschka).",
                req("player", METHUSELAH));
        standing("mend_aggravated", "In combat, at the mend step, the vampire may burn that much blood to mend each point of "
                + "aggravated damage (Repair the Undead Flesh: 3, or 2 with [FOR]).", req("minion", MINION), req("blood", INT));
        standing("held_in_torpor", "The vampire cannot be moved to the ready region or be diablerised (Carver's Meat Packing "
                + "and Storage's hostage counters).", req("minion", MINION));
        modifier("gun_additional_strike", "Once each round when the bearer strikes with this gun, it gets an optional "
                + "additional strike (limited), only usable to strike with this gun (Caseless Rounds).", req("weapon", CARD));
        standing("weapon_cost", "Weapons cost that much more pool (Centralized Background Check).", req("amount", INT));
        modifier("must_bleed", "The minion's only action is a bleed, while it can take one (Chain of Command); basic: only "
                + "the basic bleed, and a minion that bled before it applied is stuck that turn (Elen Kamjian).",
                req("minion", MINION), opt("basic", BOOL));
        modifier("untargetable_without", "Minions without the Discipline at that level cannot take actions directed at the "
                + "minion (Sleep Unseen).", req("minion", MINION), req("discipline", DISCIPLINE));
        modifier("weapon_damage_by_range", "The weapon's strikes inflict close more damage at close range and long more at "
                + "long range (Scattershot: +2, -2).", req("weapon", CARD), req("close", INT), req("long", INT));
        standing("tag_pool_cost", "Cards with the tag cost every Methuselah that much more pool to play (Guarded Rubrics: "
                + "Gehenna cards cost an additional pool while its bearer is ready). player: only that Methuselah (Therbold Realty: \"locations "
                + "cost you 1 less blood or pool\"). blood: the blood cost changes too, each cost never below 0 (Therbold Realty on Palatial "
                + "Estate, LSJ 20080107; ENGINE-CONV-027).", req("tag", TAG), req("amount", INT), opt("player", METHUSELAH), opt("blood", BOOL));
        modifier("unlock_cost_off_turn", "While it is not its controller's turn, an effect that unlocks the minion or lets it "
                + "block as if unlocked costs its user that much more pool (Burden the Mind).", req("minion", MINION), req("pool", INT));
        modifier("no_equipment_bleed", "Equipment other than the action's card adds no bleed to the minion's current action "
                + "(Camera Phone: \"no other equipment can increase the bleed amount of this action\").", req("minion", MINION));
        modifier("player_bleed", "Each minion the Methuselah controls gets that much bleed (Dream World [PRE]; "
                + "\"until a bleed action is blocked\": guarded by bleeds_blocked).", req("player", METHUSELAH),
                req("amount", INT));
        modifier("immune_to_retainers", "Strikes and damage from retainers have no effect on the minion (Eyes of Blades "
                + "[AUS][CEL]).", req("minion", MINION));
        modifier("cannot_play_cards", "The minion cannot play cards (Fantasy World).", req("minion", MINION));
        modifier("clan_discipline", "Vampires of the clan have the Discipline at that level (Khazar's Diary: \"Giovanni get "
                + "superior Necromancy\").", req("clan", CLAN), req("discipline", DISCIPLINE));
        modifier("cannot_block_player", "The minion cannot block the actions of the Methuselah's minions (Lesser Boon).",
                req("minion", MINION), req("player", METHUSELAH));
        modifier("cannot_play_named", "The minion cannot play cards of that name (Preternatural Strength: Torn Signpost).",
                req("minion", MINION), req("name", CARD_NAME));
        modifier("no_more_named", "No minion can play cards of that name (Veles' Hunt: \"no more Veles' Hunts can be played this "
                + "game\").", req("name", CARD_NAME));
        modifier("spent_blood_to_card", "Blood the minion spends to play cards requiring either Discipline goes onto the card "
                + "instead of the blood bank (Retain the Quick Blood).", req("minion", MINION), req("card", CARD),
                req("discipline", DISCIPLINE), opt("or", DISCIPLINE));
        modifier("maneuvers_presses_only", "The minion may use maneuvers and presses only from cards requiring Obfuscate, "
                + "Thaumaturgy or flight (Target Leg).", req("minion", MINION));
        modifier("blood_hunt_votes_against", "Blood hunt referendums get that many votes against (Urban Jungle); with "
                + "minion, only when that vampire casts its votes against (Jason \"Son\" Newberry).", req("amount", INT),
                opt("minion", MINION));
        standing("kind_cost", "Allies and retainers of the kind (\"wraith\", \"mage\") cost the minion more or less blood "
                + "or pool (Erebus: -1, \"blood or pool\": off each of the two costs the card has, ENGINE-CONV-027); of: \"pool\" or \"blood\" when the "
                + "card names one (Grimgroth: \"2 fewer pool\", so a blood cost stays); actions_only: only on a recruit or "
                + "employ action, not on an ally or retainer put in play outside an action (Charisma, Erichtho: G00131); "
                + "any_of_yours: every minion of the minion's controller (Winterlich: \"changelings cost you 1 fewer pool\").",
                req("minion", MINION), req("kind", KINDS.and("ally", "any ally", "retainer", "any retainer", "equipment", "any equipment", "weapon", "equipment that is a weapon")), req("amount", INT), opt("of", COST), opt("except_tag", TAG),
                opt("actions_only", BOOL), opt("any_of_yours", BOOL));
        standing("discipline_card_cost", "Cards requiring a Discipline that the minion plays cost more blood; superior_only: "
                        + "only cards requiring a Discipline at the superior level (The Slow Withering).",
                req("minion", MINION), req("blood", INT), opt("superior_only", BOOL));
        standing("action_cost", "The minion's actions cost more blood (Torpid Blood: vampires in torpor). kind: only "
                + "actions of that kind (Marciana Giovanni: \"bleed actions cost Marciana 1 additional blood\"); directed: only its "
                + "directed actions (Kaymakli Barrier, Talons of the Dead); non_hunt: every action but a hunt (Black Annis), "
                + "with pool: paid in pool instead (Lorrie Dunsirn). Paid as the action succeeds.",
                req("minion", MINION), req("blood", INT), opt("kind", ACTION_KIND), opt("directed", BOOL), opt("non_hunt", BOOL),
                opt("pool", BOOL));
        standing("rescue_cost", "Rescuing a vampire from torpor costs more blood; older_only: only rescuing a vampire older "
                + "than the rescuer (Torpid Blood); rescuer: only for that rescuer (Frondator: 1 fewer, group G00075); "
                + "rescued: only rescuing that vampire (Mitchell, The Headhunter); non_tremere: only rescuing a non-Tremere "
                + "vampire (Saulot's Healing Touch).",
                req("blood", INT), opt("older_only", BOOL), opt("rescuer", MINION), opt("rescued", MINION), opt("non_tremere", BOOL));
        modifier("reactions_not_replaced", "In a lasting action: reaction cards played during the minion's action are not "
                + "replaced until the end of the action (Consign to Oblivion [OBL]).", req("minion", MINION));
        standing("delayed_discipline_replacement", "Cards requiring a Discipline that the minion plays during an action are "
                + "not replaced until the end of that action or until a Methuselah's hand is empty, whichever comes first "
                + "(Blood Weakens).", req("minion", MINION));
        modifier("no_blood_hunt", "No blood hunt is called when the vampire commits diablerie; younger_victim_only: only when "
                + "its victim is younger (Fueled by Heart's Blood).", req("minion", MINION), opt("younger_victim_only", BOOL));
        standing("no_more", "No more cards with the tag can be put in play (Blood Trade: boons).", req("tag", TAG));
        standing("sect_rewrite", "A global rewrite of the sect layer (docs/design.md, Fall of the Camarilla): vampires whose "
                + "sect is from are considered to be of sect to, applied after the set-sect effects whatever their time, and "
                + "title benefits need the sect to match.", req("from", SECT), req("to", SECT));
        modifier("counter_sect", "A vampire of the clan with any counters of that kind is considered of the sect, whatever "
                + "its underlying sect becomes (Tegyrius, Vizier's allegiance counters, ANK 20180626-2).", req("kind", COUNTERS),
                req("clan", CLAN), req("sect", SECT));
        modifier("merged_sect", "The merged vampire is of the sect, until an effect sets another (\"[MERGED] Independent\": "
                + "Tariq, Petaniqua; an anarch token is burned as it merges, ANK 20180523).", req("minion", MINION), req("sect", SECT));
        standing("capacity_cap", "Vampires with capacity greater than the amount (minimum 1) are considered to have that "
                + "capacity, including changes from other effects (Wormwood, LSJ 20051205); excess blood drains.",
                req("amount", INT));
        standing("mends_two_per_blood", "At the mend step the vampire heals 2 non-aggravated damage for each blood it burns "
                + "(Regenerative Blood), unpreventable damage too.", req("minion", MINION));
        standing("kind_instead", "The ally is of that kind instead of what it used to be (Pressing Flesh: \"This ally is a "
                + "zombie instead of what it used to be\"): of_kind reads it.", req("minion", MINION), req("kind", KINDS));
        modifier("retainer_damage_reduction", "Damage to the retainer is reduced by that much, each time it is damaged (Infection "
                + "[thn]: \"prevent all damage to a ghoul (ally or retainer) in combat\"; Martyr's Resilience: \"a minion or retainer "
                + "in combat\").", req("retainer", CARD), req("amount", INT));
        modifier("damage_reduction", "Each strike or damaging effect made by the opposing minion against the minion in "
                        + "combat inflicts that much less damage: once per strike, unpreventable damage included, environmental "
                        + "damage not (Nephandus; docs/design.md, Damage pipeline and provenance).",
                req("minion", MINION), req("amount", INT));
        passing("weapon_strikes_no_damage", "The minion's strikes with weapons inflict no damage (Bollix [tha]).",
                req("minion", MINION));
        passing("player_cannot_repeat_action", "Minions the Methuselah controls cannot perform the same action again "
                + "(Delaying Tactics).", req("player", METHUSELAH), req("action", ACTION));
        standing("replacement_source", "The player may draw the replacement of a card they play from another Methuselah's "
                        + "library (Agaitas): only the replacement as the card is played, not a delayed one (LSJ 20020718) or "
                        + "an additional draw (LSJ 20011202). face_up: the card drawn stays face up in their hand; it goes to its "
                        + "owner's zones (RTR 19970425).",
                req("player", METHUSELAH), req("library_of", METHUSELAH), opt("face_up", BOOL));
        standing("extra_replacement_draw", "Each time the minion's controller draws to replace a card the minion played as an "
                        + "acting minion, they may draw an additional card (discard afterward), after seeing the replacement "
                        + "(Learjet, LSJ 20050224-4); with a delayed replacement, when it is drawn (PIB 20110718). discipline: only for "
                        + "cards requiring it, and played by the minion in any role (Ira Rivers: \"when Ira plays a card that requires "
                        + "Auspex\").",
                req("minion", MINION), opt("discipline", DISCIPLINE), opt("card_type", CARD_TYPE));

        // Milestone 5 (the 25th Anniversary and Gangrel Anarch Toolbox decks)
        modifier("strength", "+X strength (Rulebook p. 4: a vampire's strength is 1 unless a card says otherwise).",
                req("minion", MINION), req("amount", INT));
        modifier("transfers", "The Methuselah gets more (or fewer) transfers in their influence phase (Information Highway).",
                req("player", METHUSELAH), req("amount", INT));
        modifier("retainers_lose_abilities", "Retainers employed by the minion lose their abilities (Stanislava, against her "
                + "opponents in combat). animal_only: only animal retainers (Midget, Trainer [ANI]).", req("minion", MINION),
                opt("animal_only", BOOL));
        modifier("blood_cost_change", "Cards the minion plays cost more or less blood: only cards of card_type, and only "
                        + "cards requiring the discipline, if given (Una: combat cards requiring Fortitude, -1); strike: only strike cards (Antoinette DuChamp: \"strike cards that require Celerity\"); maneuver_press: only cards providing maneuvers or presses (Wave of Lethargy). An increase applies to a card costing nothing too. costing_blood: only cards that cost blood (Jenna Cross).",
                req("minion", MINION), req("amount", INT), opt("card_type", CARD_TYPE), opt("discipline", DISCIPLINE),
                opt("strike", BOOL), opt("maneuver_press", BOOL), opt("without", DISCIPLINE), opt("any_discipline", BOOL),
                opt("costing_blood", BOOL));
        standing("clan_blood_cost_change", "Cards requiring the Discipline cost vampires of the clan more or less blood (The Path of "
                + "Bone: \"cards requiring Necromancy cost Giovanni 1 fewer blood\"); player: only those that Methuselah controls "
                + "(Angelique: \"Harbingers of Skulls you control\").", req("clan", CLAN), req("amount", INT),
                opt("discipline", DISCIPLINE), opt("player", METHUSELAH));
        standing("directed_stealth", "Minions get that much stealth on directed actions (National Guard Support: -1).",
                req("amount", INT));
        standing("sect_intercept", "Vampires of the sect get that much intercept (Priestess of Sekhmet: \"while the employer is "
                + "bleeding, Camarilla vampires get -1 intercept\").", req("sect", SECT), req("amount", INT));
        modifier("clan_intercept", "Vampires of the clan get that much intercept against the minion's actions (Paolo Sardenzo: "
                + "\"Giovanni get +1 intercept against him\").", req("minion", MINION), req("clan", CLAN), req("amount", INT));
        modifier("cannot_be_blocked_by_counters", "Minions with counters of the kind owned by the Methuselah cannot block the "
                + "minion (Nakhthorheb: \"minions with any of your corruption counters cannot block him\").", req("minion", MINION),
                req("kind", COUNTERS), req("owner", METHUSELAH));
        modifier("discipline_cards_no_capacity", "Master: Discipline cards on the vampire give it no capacity, only their "
                + "Discipline (Seterpenre: \"Discipline cards do not affect his capacity\").", req("minion", MINION));
        standing("only_card_actions", "The minion cannot take actions but those the card gives (Reality [chi]: \"cannot perform "
                + "actions except to burn this card\").", req("minion", MINION), req("card", CARD));
        standing("half_blood_cost", "Cards costing blood that the minion plays cost half as much blood, rounded down, applied "
                        + "before other cost changes (The Ankara Citadel, RTR 20070707); not cards of except_card_type.",
                req("minion", MINION), opt("except_card_type", CARD_TYPE));
        modifier("optional_additional_strike", "Each round the minion may take additional strikes (Black Metamorphosis); "
                + "limited: it counts against the one source of additional strikes per round (Rulebook p. 31); hand_only: those "
                + "strikes can only be hand strikes (Fractura [str]); discipline: only strikes from cards requiring it (Valerius "
                + "Maior: \"only usable to strike with a strike that requires Thaumaturgy\").",
                req("minion", MINION), req("amount", INT), opt("limited", BOOL), opt("hand_only", BOOL), opt("discipline", DISCIPLINE));
        modifier("additional_strike_each_round", "Each round the minion gets additional strikes, with no choice (Abomination, "
                + "High Top: G00134, the additional strike is mandatory); limited as optional_additional_strike.",
                req("minion", MINION), req("amount", INT), opt("limited", BOOL));
        modifier("aggravated_melee_strikes", "Damage from the minion's melee weapon strikes is aggravated (Blood Agony).",
                req("minion", MINION));
        modifier("cannot_use_ranged_strikes", "The minion cannot use ranged strikes: they are not offered (Shadowed Eyes).",
                req("minion", MINION));
        modifier("cannot_use_melee_weapons", "The minion cannot use melee weapons: their strikes are not offered (Erosion).",
                req("minion", MINION));
        standing("announce_cost", "The minion burns that much blood as it announces an action (\"burns 1 additional blood when "
                + "attempting an action\": Seeds of Corruption), paid even if the action is blocked, and can't announce one without "
                + "it; kind: only actions of that kind; against: only directed at that Methuselah (Tainted Vitae); "
                + "except_hunt_and_combat: not for hunts and actions to enter combat (Enrage [PRE]).",
                req("minion", MINION), req("blood", INT), opt("kind", ACTION_KIND), opt("against", METHUSELAH),
                opt("except_hunt_and_combat", BOOL));
        modifier("aggravated_hand_strikes", "Damage from the minion's hand strikes is aggravated (Claws of the Dead).",
                req("minion", MINION));
        modifier("disciplines_of", "The minion plays cards as if it had every Discipline of the other vampire, at its level "
                + "(Gestalt [SAN]: \"as if he or she possessed all of the chosen Blood Brothers' Disciplines\"), in a lasting block.",
                req("minion", MINION), req("from", MINION));
        modifier("discipline", "The minion has the discipline at that level (equipment: Hand of Conrad's [POT]); unusable "
                + "while the minion cannot use the card that gives it (RTR 20010711).", req("minion", MINION),
                req("discipline", DISCIPLINE));
        modifier("discipline_level", "The vampire has one more level of the discipline than it would (none to basic, basic "
                + "to superior), without being a Master: Discipline card (Proxy Kissed: \"+1 level of Potence\").",
                req("minion", MINION), req("discipline", DISCIPLINE));
        modifier("master_discipline", "A Master: Discipline card on the vampire: +1 level of the discipline (a basic level "
                + "for the first, superior with a second or over a basic printed one) and +1 capacity.", req("minion", MINION),
                req("discipline", DISCIPLINE));
        standing("starting_life", "The ally or retainer's starting life is the amount (Homunculus [PRO]).", req("card", CARD),
                req("amount", INT));
        modifier("standing_votes", "The vampire has votes in every referendum while it is ready (Legendary Vampire), as a "
                + "title's votes (Rulebook p. 28).", req("minion", MINION), req("amount", INT));
        standing("redirect_victory_points", "Victory points the from Methuselah would gain go to the to Methuselah instead, "
                        + "half points included, until to has gained amount from this card, which is then burned; not while to "
                        + "is being ousted (Life Boon, RTR 19991206, RTR 19951017).",
                req("from", METHUSELAH), req("to", METHUSELAH), req("amount", INT));
        modifier("cannot_be_blocked_by_capacity", "Vampires with that capacity or more cannot attempt to block the minion "
                + "(The Signet of King Saul); below: vampires with less than that capacity instead (Predator's Mastery [ABO]).",
                req("minion", MINION), req("capacity", INT), opt("below", BOOL));
        modifier("cannot_use_equipment", "The minion cannot use equipment (Form of the Bat).", req("minion", MINION));
        standing("cannot_have_ranged_weapons", "The minion cannot have a weapon with a ranged strike (LSJ 20060825), but the "
                + "one named (Anachronism: \"except the Ivory Bow\").", req("minion", MINION), opt("except", CARD_NAME));
        standing("cannot_have_tagged", "No card with the tag can be put on the minion (Iliana: \"contracts cannot be placed on "
                + "Iliana\"): may_hold is false for it.", req("minion", MINION), req("tag", TAG));
        standing("cannot_have_equipment", "The minion cannot have equipment: none is offered to it, from hand or another minion "
                + "(Beast, The Leatherface of Detroit; Ponticulus).", req("minion", MINION));
        standing("cannot_play_action_cards", "The minion cannot play action cards (Beast, The Leatherface of Detroit); basic "
                + "actions and actions from cards in play stay open.", req("minion", MINION));
        modifier("no_action_modifiers", "No action modifier cards can be played (Blood Siege: \"no action modifiers can be "
                + "played during or after this referendum\", in a lasting action made with the terms).");
        standing("cannot_recruit", "The minion cannot recruit allies (Depravity).", req("minion", MINION));
        standing("no_replacement_while_unlocked", "While the minion is unlocked, its controller does not replace the cards "
                + "they play during their own turn until it locks or the turn ends (Hagar Stone).", req("minion", MINION));
        standing("no_replacement_in_minion_phase", "The Methuselah does not replace cards during any Methuselah's minion phase "
                + "(The Meddling of Semsith): a card to replace then is replaced as that minion phase ends. A card's own \"do not "
                + "replace until\" stands as it is (LSJ 20070320-1: the longest wins).", req("player", METHUSELAH));
        standing("no_action_lock", "The minion does not lock when it takes an action of that kind (Marlena: \"does not lock when "
                + "performing a recruit ally action\").", req("minion", MINION), req("kind", ACTION_KIND));
        modifier("cannot_react_to", "The minion cannot block or play reaction cards while the other minion is acting (Blind "
                + "Spot).", req("minion", MINION), req("acting", MINION));
        modifier("cannot_play_reactions", "The minion cannot play reaction cards, nor use the reaction abilities of cards in "
                + "play (Psalm of the Damned [mal]: \"cannot play reaction cards (including [REACTION] abilities of power "
                + "cards) this action\").", req("minion", MINION));
        modifier("gains_black_hand", "The vampire is Black Hand while it is Sabbat (Blooding, Cadet: LSJ 20070322).",
                req("minion", MINION));
        standing("gains_seraph", "The vampire is a Seraph (Seraph).", req("minion", MINION));
        modifier("not_infernal", "The minion is not infernal (Rulebook p. 41: it unlocks as normal, and cards that need an "
                + "infernal vampire don't see it). No printed card does this yet; Maleficia's \"burn this card if this vampire "
                + "is not infernal\" is tested with a card made for the test.", req("minion", MINION));
        standing("cannot_employ", "The minion cannot employ retainers (Depravity; Beast: \"cannot have ... retainers\").",
                req("minion", MINION));
        modifier("cannot_act", "The minion cannot take actions (Ponticulus).", req("minion", MINION));
        standing("cannot_enter_combat_with", "The minion cannot enter combat with the other one (The Oath: \"cannot block or "
                + "enter combat with this vampire\"): no effect starts one between them.", req("minion", MINION), req("other", MINION));
        modifier("cannot_enter_combat", "The minion cannot enter or be involved in combat (Heaven's Gate): no effect starts "
                + "one with it, and cards that would (Psyche!, Telepathic Tracking) are not played (ANK 20220429).",
                req("minion", MINION));
        modifier("actions_stealth", "The Methuselah's minions' actions are at +X stealth (Psychic Veil); vampires_only: only "
                + "their vampires' ([obf]).", req("player", METHUSELAH), req("amount", INT), opt("vampires_only", BOOL));
        modifier("close_range_each_round", "Each round of the minion's combats is at close range, the determine range step "
                + "skipped (Storm Sewers); the first effect to set the range wins (PIB 20120214).", req("minion", MINION));
        modifier("burn_after_strike", "The weapon is burned after the resolution of a strike made with it (Dragon's Breath "
                + "Rounds, in a lasting combat); not if combat ends before the strike resolves (LSJ 19981006).", req("weapon", CARD));
        modifier("damage_once_each_round", "Once a damage is inflicted on the minion in a round, any more that round is "
                + "prevented (Flesh of Marble, in a lasting combat). aggravated: aggravated damage too ([PRO]), the vampire keeping a "
                + "normal point rather than an aggravated one; else aggravated damage is never prevented this way.",
                req("minion", MINION), opt("aggravated", BOOL));
        modifier("draw_extra_on_replace", "Each time the Methuselah replaces a card, they draw an additional card and discard "
                + "down to their hand size (Infernal Pursuit [CEL], in a lasting combat); copies add up (TOM 19950921-2).",
                req("player", METHUSELAH));
        modifier("aggravated_as_normal", "The minion treats aggravated damage as normal damage (Skin of Night, in a lasting "
                + "round).", req("minion", MINION));
        modifier("cannot_end_by_press", "The minion cannot use presses to end combat (Frenzy, Drawing Out the Beast).",
                req("minion", MINION));
        modifier("cannot_maneuver_to_close", "The minion cannot use maneuvers to maneuver to close range (Terror Frenzy [ani]).",
                req("minion", MINION));
        modifier("cannot_press", "The minion cannot press (Shoulder Drop: \"the opposing minion cannot press this round\").",
                req("minion", MINION));
        modifier("cannot_press_to_continue", "The minion cannot use presses to continue combat (Terror Frenzy [ani]).",
                req("minion", MINION));
        modifier("cannot_unlock", "The minion cannot unlock, by any effect (The Sleeping Mind [DOM]: \"during this action, minions "
                + "cannot unlock\"); a wake is not an unlock.", req("minion", MINION));
        modifier("cannot_play_discipline_cards", "The minion cannot play cards requiring a Discipline (Mind of a Child), or only "
                + "cards requiring that one (Blessing of Chaos), or only of that card type.", req("minion", MINION),
                opt("discipline", DISCIPLINE), opt("card_type", CARD_TYPE));
        standing("discipline_as_superior", "The minion plays cards requiring the Discipline as though it had the superior "
                + "level (Infernal Pact), whether it has the Discipline or not.", req("minion", MINION), req("discipline", DISCIPLINE));
        standing("as_any_clan_and_sect", "The vampire, and its controller, play cards requiring a sect and/or clan as if it were "
                + "of that sect and clan (Mata Hari): only the requirements of the card being played see it so. "
                + "once_each_game: each clan and sect only once each game (Vidal Jarbeaux), counted as the card is played, "
                + "a cancelled one too (ANK 20200710). traits: also a title (as a member of its sect), Red List, Black Hand, "
                + "Seraph or flight, or the lack of one, each once each game the same way (Vidal Jarbeaux, LSJ 20050128, "
                + "LSJ 20081120-1); the card's own effects see it. titles_and_sects: a title (as a member of its sect) and a sect, "
                + "never a clan (Vlad Tepes).", req("minion", MINION), opt("once_each_game", BOOL),
                opt("traits", BOOL), opt("titles_and_sects", BOOL));
        standing("play_as_title", "The minion may play a card that requires the title as if it had it, burning the card named "
                + "to do so (Will of the Council: \"burn this card to play a card that requires a prince as if he or she were a "
                + "prince\"). Only that card's requirements see the title. With no card nothing is burned (Kemintiri [MERGED]: "
                + "\"as if she met a justicar title\"). named: only cards of that name; from_ash_heap: they may be played from "
                + "its controller's ash heap too (Imperator, Karsh: \"cards named Blood Hunt from your hand or ash heap as a "
                + "prince\"). blood: the minion burns that much blood more to do so, action_only: only for action cards "
                + "(Matteus: \"may burn 1 additional blood to play an action card that requires an archbishop or cardinal\").",
                req("minion", MINION), req("title", TITLE),
                opt("card", CARD), opt("named", CARD_NAME), opt("from_ash_heap", BOOL), opt("blood", INT), opt("action_only", BOOL));
        standing("cannot_take_undirected_actions", "The minion takes no undirected action but a hunt (Pariah).",
                req("minion", MINION));
        standing("must_diablerise", "While an older vampire it may diablerise is in torpor, the vampire's diablerie actions "
                + "are mandatory, unless it must hunt (Phillipe Rigaud).", req("minion", MINION));
        standing("only_diablerie", "While a vampire in torpor the minion can diablerise is there, its only actions are "
                + "diableries, none of them mandatory; if it must hunt, it may diablerise instead (Undying Thirst).",
                req("minion", MINION));
        modifier("immune_to_aggravated_damage", "Aggravated damage does nothing to the minion (Ignore the Searing Flames [DAI]).",
                req("minion", MINION));
        modifier("cannot_play_tagged", "The minion cannot play cards with the tag (Immense Size: grapple cards).",
                req("minion", MINION), req("tag", TAG));
        effect("copy_disciplines", "The card, a vampire now, has the Disciplines the other vampire has, at the levels it has them, "
                + "read once (Dual Form [PRO], LSJ 20071005-1).", req("card", CARD), req("from", MINION));
        prop(CARD, "requires_title", BOOL, "The card's text requires a titled vampire or a title (Confusion of the Eye [OBF]).");
        pred(METHUSELAH, "others_control_kind", BOOL, "Another Methuselah controls a minion of the kind (Glass Walker Pact: a "
                + "werewolf).", req("kind", KINDS));
        pred(COMBAT, "damage_dealt_by", INT, "The damage the combatant dealt the other this round, before prevention, "
                + "environmental damage aside (Revelation of Wrath).", req("minion", MINION));
        pred(COMBAT, "used_discipline", BOOL, "The combatant played a card requiring the Discipline in the action the combat "
                + "is part of, a cancelled one too (Ossian).", req("minion", MINION), req("discipline", DISCIPLINE));
        pred(COMBAT, "mend_blood_of", INT, "The blood the combatant burned this round to mend damage or to prevent its "
                + "destruction (Ossian).", req("minion", MINION));
        pred(COMBAT, "aggravated_dealt_by", INT, "The aggravated damage the combatant dealt the other this round, before prevention.",
                req("minion", MINION));
        pred(ACTION, "used_discipline", BOOL, "The minion played a card requiring the Discipline in this action, a cancelled "
                + "one included (Ossian).", req("minion", MINION), req("discipline", DISCIPLINE));
        effect("remove_named_everywhere", "The card and every vampire with its name in any crypt, uncontrolled region or ash "
                + "heap are removed from the game, then every crypt is shuffled (The Name Forgotten).", req("card", CARD));
        query("count_name", INT, "The cards in the zone with that name (Static Virtue: the Aye and Orun in hand or library).",
                req("zone", ZONE), req("name", CARD_NAME));
        query("red_list_count", INT, "The Red List minions in play (Trumped-Up Charges).");
        query("count_named", INT, "The cards in the zone with the same name as the card (Victim of Habit).",
                req("zone", ZONE), req("card", CARD));
        effect("remove_named", "Remove that many cards with the card's name from the zone from the game (Victim of Habit: "
                + "three copies, chosen by the effect's controller).", req("zone", ZONE), req("card", CARD), req("amount", INT));
        modifier("steals_burning_allies", "An ally opposing the vampire in combat that would be burned is stolen and locked "
                + "instead, with 1 life if it has none (The Book of Going Forth by Night).", req("minion", MINION));
        standing("blocks_as_ally", "The vampire may block as an ally (Sonja Blue): \"cannot be blocked by vampires\" and the "
                + "other restrictions on vampires blocking don't stop it.", req("minion", MINION));
        standing("recruit_as_if", "The minion may recruit allies of the kind as if it met their requirements (Petaniqua "
                + "[ADV]: a werewolf).", req("minion", MINION), req("kind", KINDS));
        standing("play_as_clan", "The minion plays cards requiring the clan as if it were of it (Tatiana Stepanova: \"as if she "
                + "were of that required clan\"): only the requirements of the card being played see it so.",
                req("minion", MINION), req("clan", CLAN));
        standing("play_as_sect", "The minion plays cards requiring the sect as if it were of it (Kemintiri [MERGED]: \"a Camarilla "
                + "vampire\"); with play_as_clan, any combination of them.", req("minion", MINION), req("sect", SECT));
        standing("forces_withdrawal", "Brinksmanship: any Methuselah who has exhausted their library and begins their unlock "
                + "phase with less than a full hand must attempt to withdraw (Rulebook p. 38); a failed withdrawal ousts them "
                + "at their next unlock phase, and a successful one ousts the player named.", req("player", METHUSELAH));
        standing("chosen_disciplines_superior", "The minion has the superior level of each Discipline chosen for the card "
                + "(choose_discipline with count: Call the Great Beast).", req("minion", MINION), req("card", CARD));
        standing("contest_paid_by", "The cost of going on contesting the card is paid by that Methuselah, its controller still "
                + "deciding whether to yield (Thanks for the Donation).", req("card", CARD), req("player", METHUSELAH));
        modifier("first_round_strikes", "The minion may play strikes that are not usable in the first round of combat during it "
                + "(Shotgun Ritual), read as minion.first_round_strikes; discipline: only cards requiring it (Al-Ashrad).",
                req("minion", MINION), opt("discipline", DISCIPLINE));
        modifier("reflect_damage", "The damage the opposing minion's strike successfully inflicts on the minion this round, "
                + "environmental damage aside, is inflicted on the opposing minion too, as environmental damage, after the strikes' "
                + "damage prevention, with a prevention of its own, all applied at once (Blood of Acid, ANK 20170427, "
                + "ANK 20200517-2). inflict: the damage the opposing minion's hand strikes and melee weapon strikes inflict on it, even if "
                + "prevented, inflicted on the striking minion too (Inflict; not yet a retainer's damage).", req("minion", MINION),
                opt("aggravated", BOOL), opt("inflict", BOOL));
        modifier("strike_tax", "The minion's strikes other than strikes to end combat cost it that much more blood or life, paid "
                + "as the strike is chosen; a strike it can't pay for is not usable (Imprison).", req("minion", MINION),
                req("amount", INT));
        modifier("expiate", "If two consecutive rounds of combat occur at close range and the imbued is still ready, it burns 5 "
                + "conviction in the press step of the second round to burn itself and the opposing monster; otherwise it burns 1 "
                + "conviction when combat ends (Expiate).", req("minion", MINION));
        standing("guards_locations", "If a card played or controlled by another Methuselah would burn a location the minion's "
                + "controller controls, they can burn the minion instead (Guardian Ghoul).", req("minion", MINION));
        standing("discard_action_cost", "The Methuselah pays that much pool to discard a card as a discard phase action "
                + "(Camarilla Threat).", req("player", METHUSELAH), req("amount", INT));
        modifier("cannot_maneuver_to_long", "The minion cannot use maneuvers to maneuver to long range (Drawing Out the Beast).",
                req("minion", MINION));
        modifier("damage_before_range", "Both combatants take that much unpreventable environmental damage before range is "
                + "determined each round of the combat, the round it is made in too (Weather Control); increasing: 1 more each "
                + "round after the first ([THA]). Resolved at once, mend and torpor (RTR 19970630: environmental). opposing: "
                + "a static of a minion, only the minion in combat with it takes the damage, preventable (Petaniqua); "
                + "after_first: from the second round.",
                req("amount", INT), opt("increasing", BOOL), opt("opposing", MINION), opt("after_first", BOOL));
        modifier("press_step_damage", "The minion takes that much unpreventable environmental damage during the press step of "
                + "each round (Drawing Out the Beast [ANI], RTR 19970630); none if combat ended before it (G00114).",
                req("minion", MINION), req("amount", INT));
        modifier("aggravated_combat_damage", "All damage inflicted on vampires in the combat is aggravated, environmental and "
                + "retainer damage too (Dawn Operation, PIB 20150603-1); not damage after combat (LSJ 20020314). minion: only "
                + "the damage inflicted on that vampire by the opposing minion, environmental damage aside (Selena: \"damage "
                + "inflicted on Selena by a werewolf\"; Tunnel Runner's stealing damage is environmental, RTR 19970630).",
                opt("minion", MINION));
        modifier("cannot_bleed", "The minion cannot bleed the Methuselah, nor have a bleed redirected to them (Minor Boon: "
                + "\"this vampire cannot bleed you\", PIB 20130711); with no Methuselah, it cannot bleed at all (Caiaphas Smith).",
                req("minion", MINION), opt("player", METHUSELAH));
        standing("cannot_diablerise", "The vampire cannot commit diablerie: no diablerise action, no diablerie as the blocker "
                + "of a leave torpor action (Alastor).", req("minion", MINION));
        modifier("cannot_use_combat_ends", "The minion cannot choose a strike: combat ends (Dr. John Dee: \"Ventrue in combat "
                + "with John cannot strike: combat ends\").", req("minion", MINION));
        modifier("set_strength", "The minion's base strength is this (\"gets a strength of 2\"), lower too; +X strength adds "
                + "to it (Torn Signpost: PIB 20130303, LSJ 20100813).", req("minion", MINION), req("amount", INT));
        standing("torpor_instead_of_hunt", "The vampire, when it must hunt, goes to torpor instead (Pulled Fangs: \"cannot hunt; if "
                + "they must hunt, they go to torpor instead\").", req("minion", MINION));
        standing("influence_surcharge", "Moving a vampire from the uncontrolled region to the ready region costs that much more "
                + "pool, burned as it moves (Masquerade Enforcement).", req("amount", INT));
        modifier("first_strike", "Every strike of the minion has first strike (Muddled Vampire Hunter: \"strikes with first "
                + "strike\"), hand strikes too (Rulebook p. 33). hand_melee: only hand strikes and melee weapon strikes (Veil "
                + "of Silence); gun_only: only strikes with a gun (Ruth McGinley).", req("minion", MINION), opt("hand_melee", BOOL),
                opt("gun_only", BOOL));
        modifier("hunt_bonus", "\"+1 hunt\": the minion's basic hunt gains that much more blood (Aaron's Feeding Razor), and a hunt "
                + "from a card that gains blood takes that much more from its target (Amadeo).",
                req("minion", MINION), req("amount", INT));
        modifier("weapon_damage", "Each strike made with the weapon inflicts that much more damage (aggravated: as aggravated "
                + "damage), in a lasting block for the rest of the combat: ammo (Manstopper Rounds, Dragon's Breath Rounds).",
                req("weapon", CARD), req("amount", INT), opt("aggravated", BOOL));
        modifier("strike_damage", "The minion's strikes inflict more (or less) damage; at_long_range: only in a round at long "
                + "range (Mateusz Gryzbowsky); requires: only strikes from cards requiring the Discipline (Increased Strength); hand_only: "
                + "hand strikes only (Skin of the Adder [SER]); melee_only: melee weapon strikes only (Wendell Delburton); ranged_only: "
                + "ranged strikes only, at close range too (Casino Reeds); gun_only: strikes with a gun only (Joaquin Murietta); "
                + "weapon_only: strikes with any weapon (Janni). "
                + "A damage never goes below 0.", req("minion", MINION), req("amount", INT),
                opt("at_long_range", BOOL), opt("discipline", DISCIPLINE), opt("hand_only", BOOL), opt("melee_only", BOOL),
                opt("ranged_only", BOOL), opt("gun_only", BOOL), opt("weapon_only", BOOL));
        standing("votes_against_cost", "Vampires burn that much blood to cast votes and ballots against referendums the "
                + "minion calls; one without the blood cannot vote against (De Sade). younger_only: only vampires younger than the "
                + "minion (Mithras).", req("minion", MINION), req("blood", INT), opt("younger_only", BOOL));
        modifier("no_votes_for_blood_hunt", "The vampire cannot cast votes or ballots in favor of blood hunt referendums "
                + "(Warding the Beast [VAL], for the action).", req("minion", MINION));
        standing("no_votes_against", "The vampire cannot cast votes or ballots against a referendum called by a vampire "
                + "with that title (Samira: a prince).", req("minion", MINION), req("caller_title", TITLE));
        standing("block_library_cost", "Minions must burn the top card of their Methuselah's library to attempt to block the "
                + "minion; one whose library is empty cannot (Parijat, the Dark Oracle).", req("minion", MINION));
        standing("no_votes_against_blood_hunt", "The vampire cannot cast votes or ballots against blood hunt referendums "
                + "(Troius).", req("minion", MINION));
        modifier("cannot_vote", "The vampire cannot cast votes or ballots in the current referendum (Closed Session).",
                req("minion", MINION));
        modifier("immune_to_normal_damage", "Damage that isn't aggravated does nothing to the minion (Ponticulus: \"immune to "
                + "non-aggravated damage\").", req("minion", MINION));
        effect("close_range_next_round", "If another round of this combat occurs, it is at close range: the determine "
                + "range step is skipped (Immortal Grapple [POT]).");
        modifier("only_hand_strikes", "Strikes that are not hand strikes cannot be used this round, by either combatant "
                + "(Immortal Grapple).");
        once("conditional_bleed", "+X bleed (default: this minion) while the action's target has that much pool or less, "
                        + "read live: it counts against the limit only while it applies (Foreshadowing Destruction [DOM], "
                        + "PIB 20110817, ANK 20211019-2; ENGINE-CONV-014).",
                req("amount", INT), req("target_pool_at_most", INT), opt("minion", MINION));
        effect("raise_inferior_discipline", "The minion's controller chooses a Discipline it has at inferior; it has it at "
                + "superior until its controller's next master phase (Camarilla Vitae Slave).", req("minion", MINION));
        effect("gain_superior_discipline_of", "The minion's controller chooses a Discipline another ready vampire the "
                + "Methuselah controls has at superior; the minion gets +1 level of it for the rest of the game (Nickolai, "
                + "The Survivor).", req("minion", MINION), req("player", METHUSELAH));
        effect("gain_discipline_of_victim", "The vampire's controller chooses a Discipline the victim has, read now, before a "
                + "diablerie burns it; the vampire gets +1 level of it for the rest of the game (Cloak of Blood).",
                req("minion", MINION), req("victim", MINION));
        effect("gain_discipline_level", "The minion's controller chooses a Discipline it doesn't have at superior; it gets +1 "
                + "level of it (basic if it had none) until its controller's next unlock phase (Vial of Elder Vitae).",
                req("minion", MINION));
        effect("enter_combat", "The minion enters combat with the other. acting: that minion is considered the acting minion "
                + "during that combat (Deep Song [ANI]).", req("minion", MINION), req("other", MINION), opt("acting", MINION));
        effect("next_influence_transfers", "The Methuselah gets that many more transfers at the start of their next influence "
                + "phase (The Capuchin).", req("player", METHUSELAH), req("amount", INT));
        effect("move_to_uncontrolled", "Move a vampire to its last permanent controller's uncontrolled region, breaking "
                        + "temporary control (Banishment; from an ash heap: Hand of Conrad). Cards and counters on it stay, "
                        + "out of play, their effects paused (ENGINE-CONV-007, PIB 20140122).",
                req("card", CARD));
        effect("continue_as_unblocked", "After combat, the action continues as if unblocked, the minion with +stealth even if "
                + "not yet needed (Form of Mist [PRO]); a combat queued after it (Psyche!) cancels it.",
                req("minion", MINION), req("stealth", INT));
        effect("rearrange", "Move blood, equipment and retainers between two minions, the controller choosing each; a card "
                + "only where it may be held, excess blood to the bank (Heidelberg Castle).", req("a", MINION), req("b", MINION));
        effect("take_over_action", "The acting minion unlocks and the minion locks and becomes the acting minion; the action "
                + "goes on, the same action with its modifiers (Mask of a Thousand Faces, RTR 19951110).", req("minion", MINION));
        effect("mark_targets", "The card refers to the Methuselahs the current action is directed at from now on: its "
                + "target, or each of the set it is directed at (Wave of Insanity [DEM]); read by "
                + "action.directed_at_marked (Marked Path).", req("card", CARD));
        effect("mark_player", "The card refers to the Methuselah from now on (Major Boon's \"that Methuselah\"); read as "
                + "card.marked_player.", req("card", CARD), req("player", METHUSELAH));
        effect("bleed_payer", "The player burns the pool for the current bleed instead of its target, and the bleed is still "
                + "successful (Major Boon); with card: that card is burned if the bleed burns no pool.", req("player", METHUSELAH),
                opt("card", CARD));
        effect("mark", "The card refers to the minion (or card) from now on (The Rack's chosen vampire); read as card.marked "
                + "(card.marked_card for a card that is not a minion: Klaus van der Veken's hunting ground).",
                req("card", CARD), req("minion", CARD));
        effect("look_at", "The Methuselah looks at the card (Harrod: a card in the prey's uncontrolled region; Darius Styx): "
                + "information only, logged for that Methuselah.", req("viewer", METHUSELAH), req("card", CARD));
        standing("loses_abilities", "The card has no effects: its abilities are not offered and its statics not read (Klaus "
                + "van der Veken: \"may cancel the effects of one of your prey's hunting grounds\").", req("card", CARD));
        standing("burned_over_combat_damage", "The minion is burned, without going to torpor, once it has taken more than that "
                + "much damage in one combat (Franciscus), counted after prevention as each damage resolution's mend step comes.",
                req("minion", MINION), req("amount", INT));
        modifier("torpor_over_combat_damage", "The vampire goes to torpor once it has taken more than that much damage in one "
                + "combat (Kraken's Kiss: \"4 or more\"), counted after prevention as each mend step comes.",
                req("minion", MINION), req("amount", INT));
        standing("title_contest_cost", "Vampires contesting the minion's title pay that much more blood each unlock phase "
                + "(Wilhelm Waldburg).", req("minion", MINION), req("amount", INT));
        effect("imprint", "Copies the minion's clan and sect onto the card, once (Derange: set as it is played, LSJ 20070707). "
                + "clan_only: the clan alone, the bearer keeping its sect (Revelation of the Sire).",
                req("card", CARD), req("minion", MINION), opt("clan_only", BOOL));
        effect("replace_after_combat", "The card, burned or discarded from hand, is replaced only once the combat ends, its "
                + "owner's hand short until then (The Death of My Conscience: \"do not replace these cards until after "
                + "combat\").", req("card", CARD));
        effect("imprint_sect", "The card gives its bearer the sect while it is on it (Writ of Acceptance: \"considered a "
                + "Camarilla vampire\"); the bearer's clan stays its own.", req("card", CARD), req("sect", SECT));
        effect("use_shared_this_turn", "The minion uses a card of that shared limit this turn, as an ability with \"limit 1 per "
                + "turn per minion shared <tag>\" would (Poacher's Hunting Ground: each chosen anarch).", req("minion", MINION),
                req("tag", TAG));
        effect("look_at_hand", "The first Methuselah looks at the second's hand (Nkechi): the cards go into their known facts.",
                req("viewer", METHUSELAH), req("player", METHUSELAH));
        effect("link", "The card refers to the Methuselah from now on (a boon's other party); read as card.linked.",
                req("card", CARD), req("player", METHUSELAH));
        effect("forced_press", "The minion gets 1 press that it must use, only to continue combat, in the first round "
                + "(Talbot's Chainsaw).", req("minion", MINION));
        query("edge_uncontrolled", BOOL, "The Edge is in the central area, controlled by no Methuselah.");
        query("in_directed_action", BOOL, "A directed action is under way (Code of Samiel: \"sends a vampire to torpor ... as a "
                + "(D) action\"; acting_minion() is its acting minion).");
        query("in_action", BOOL, "An action is under way (until it is over: its after-resolution damage and blood hunt "
                + "included, ANK 20171124, LSJ 20090722-2).");
        query("pick_methuselahs", ALLOCATION, "The player chooses one or more Methuselahs (at least min); of(m) is 1 for a "
                + "chosen one, else 0 (Neonate Breach). not_marked_by: not a Methuselah chosen for another copy of that card in "
                + "play (Year of Fortune).", req("min", INT), opt("not_marked_by", CARD));

        // Milestone 8 (Unnamed with snakes, Taste of the bitter rose)
        standing("opposing_discipline_cost", "Cards requiring the discipline (or or_discipline) cost other minions more blood "
                        + "(life, for an ally) while the minion is acting, attempting to block or in combat (Libertas); not once its "
                        + "block attempt has failed (LSJ 20080818).", req("minion", MINION), req("blood", INT),
                req("discipline", DISCIPLINE), opt("or_discipline", DISCIPLINE));
        once("lock_failed_blockers", "For the rest of the action, minions whose block attempt fails become locked as the "
                + "action resolves, unless it is blocked after all (Faceless Night [OBF], ANK 20190509, ANK 20171017).");
        standing("retarget_cost", "Minion cards that change the target of a bleed action cost more blood (life, for an ally): "
                + "Narrow Minds; bleed_modifiers: action modifiers that increase the bleed too (its draft effect).", req("blood", INT), opt("bleed_modifiers", BOOL));
        effect("gain_discard_phase_action", "The Methuselah gets more discard phase actions this discard phase (Powerbase: Los "
                + "Angeles).", req("player", METHUSELAH), req("amount", INT));
        effect("bleed_fails", "\"Instead, the bleed burns no pool, is unsuccessful\": the current bleed action succeeds but its "
                + "bleed does not (no pool burned, no Edge, not a successful bleed): Spying Mission [OBF].");
        effect("block_without_combat", "The block of the current action resolves with no combat: the blocker still locks (unless "
                + "something says otherwise), and the action is blocked (Ghoul Escort: \"burn this retainer and unlock instead of "
                + "entering combat\").");
        once("torpor_block", "In an act block: if the action is blocked there is no combat, and a blocking vampire that "
                + "can commit diablerie may diablerise the acting vampire, as for the leave torpor action (Rapid Healing, "
                + "Movement of the Slow Body; Rulebook p. 23).");
        standing("immune_to_melee_weapons", "Damage from melee weapons (a weapon whose strike isn't ranged) does nothing to "
                + "the minion (Werewolf Pack: \"not affected by damage from melee weapons\").", req("minion", MINION));
        standing("immune_to_damage_from", "The retainer takes no damage from that minion (Charnas the Imp: \"immune to damage from "
                + "the employer\"; it doesn't stop the employer's effects, RTR 19941109).", req("retainer", CARD), req("minion", MINION));
        standing("cannot_block_minion", "The minion cannot block the actions of the other minion (Blood Bond: \"cannot block "
                + "this acting vampire\").", req("minion", MINION), req("acting", MINION));
        once("bleed_cap", "\"If more than N pool is bled with this action, ignore the excess\": the current bleed burns at most "
                + "that much pool, whatever its bleed amount (Cat Burglary, Night Moves). Written in the act block.",
                req("amount", INT));
        modifier("damage_at_strike_resolution", "The minion takes that much more damage, environmental, at the normal (not "
                        + "first strike) strike resolution of the round, even against a dodge; none if combat ends first or a "
                        + "combatant went to torpor from a first strike (Thoughts Betrayed [dom], RTR 19970630, RTR 19941109). "
                        + "close_only: only in a round at close range (Blissful Agony [val], Stone Dog). or_burn_weapon: the "
                        + "controller of the card giving it may burn a weapon the minion has instead (Duma Rafiki).",
                req("minion", MINION), req("amount", INT), opt("close_only", BOOL), opt("or_burn_weapon", BOOL));
        modifier("retainer_damage", "The retainer's damage at strike resolution is that much more, with the properties "
                + "of its own damage: environmental, at close range only if its own is (Tainted Spring, TOM 19960225).",
                req("retainer", CARD), req("amount", INT));
        modifier("cannot_play_strike_cards", "The minion cannot play strike cards (a card whose effect is a strike, its "
                + "maneuver included); a weapon's strike is still usable (Thoughts Betrayed [DOM], ANK 20210928-2).",
                req("minion", MINION));
        standing("blocks_as_vampire", "The card in play can attempt to block an action directed at its controller (or a card "
                        + "they control), locked or not, as a vampire of that capacity with that intercept and 0 blood during the "
                        + "attempt; it does not lock, and a successful block has no combat (Unleash Hell's Fury, LSJ 20100210).",
                req("card", CARD), req("capacity", INT), req("intercept", INT));
        standing("play_from_ash_heaps", "The minion may play a card of the type from another Methuselah's ash heap as if it were "
                + "in its controller's hand: not replaced, and removed from the game when it would be burned (Vestgeir).",
                req("minion", MINION), req("card_type", CARD_TYPE));
        standing("clan_requirement_cost", "Cards requiring the clan cost the minion that much more or fewer blood or pool, off "
                + "each cost the card has (Chalcedony: \"cards requiring a Gargoyle cost Chalcedony 1 fewer blood or pool\", ENGINE-CONV-027). or_discipline: "
                + "cards requiring the clan or that Discipline, once for both; blood_only: the blood cost only (Roger de Camden: "
                + "\"cards requiring Hecata and/or Oblivion cost Roger -1 blood\").",
                req("minion", MINION), req("clan", CLAN), req("amount", INT), opt("or_discipline", DISCIPLINE),
                opt("blood_only", BOOL));
        standing("sect_requirement_cost", "Cards requiring the sect cost the Methuselah, and the vampires of that sect they "
                + "control, that much more or fewer blood or pool, off each cost the card has (Salvador Garcia, ENGINE-CONV-027).",
                req("player", METHUSELAH), req("sect", SECT), req("amount", INT));
        standing("blood_hunt_votes_on", "A blood hunt referendum on the vampire gets that many votes in favor (Styles Margs).",
                req("minion", MINION), req("amount", INT));
        modifier("damage_taken_bonus", "Each strike or damaging effect made against the minion in combat inflicts that much more "
                + "damage, environmental damage and damage dealt after combat included (Dam the Heart's River [qui]: ANK 20181128, ANK 20170111).", req("minion", MINION), req("amount", INT));
        modifier("edge_votes", "In the referendum, burning the Edge is worth that many more votes (Eat the Rich); with "
                + "player, only that Methuselah's (Fiorenza Savona).", req("amount", INT), opt("player", METHUSELAH));
        modifier("card_votes", "A political action card the Methuselah discards for a vote is worth that many more votes "
                + "(Fiorenza Savona).", req("player", METHUSELAH), req("amount", INT));
        once("bleed_reduce_cost", "In an act block: during the action, minion cards that reduce the bleed or change its target cost that "
                + "much more blood or life (Suspension of Disbelief [CHI]).", req("amount", INT));
        standing("combat_acting_swapped", "While the minion is in combat, the opposing minion is considered the acting minion "
                + "(Nar-Sheptha): it chooses first and is side 0 for the order of the steps.", req("minion", MINION));
        standing("become_anarch_cost", "The action to become Anarch costs the Methuselah's vampires that much blood (Brunhilde: "
                + "0), in place of the rulebook's 2, or 1 with another ready Anarch.", req("player", METHUSELAH), req("amount", INT));
        standing("plain_equipment_cost", "Non-electronic, non-vehicle, non-weapon equipment cards (by their type in hand, a "
                + "location too: ANK 20220824) cost the Methuselah's minions that much more or less blood or pool to equip, "
                + "never below 0 (The British Museum, London).", req("player", METHUSELAH), req("amount", INT));
        modifier("cannot_strike", "The minion cannot strike: no strike, not the maneuver or press that comes with one (G00093), "
                + "though it may still gain additional strikes (One With the Land [PRO]).", req("minion", MINION));
        effect("fail_referendum", "The current referendum fails, whatever the votes (Fakir al Sidi: \"to have the referendum "
                + "fail\"): polling stops and it is resolved as failed.");
        effect("gain_votes", "The Methuselah gets that many votes in the current referendum, a source of their own (this "
                + "card's), cast like the Edge's (Ventrue Headquarters). against: cast against the referendum at once (Loyalist).",
                req("player", METHUSELAH), req("amount", INT), opt("against", BOOL));
        effect("loyal_votes", "The vampire gains that many votes against the current referendum (Loyalist): its votes are "
                + "now cast against, and must stay so (LSJ 20031119); the votes gained count only while its votes are not "
                + "cast for, so a later change of its votes to for leaves them out (LSJ 20031115).",
                req("vampire", MINION), req("amount", INT));
        effect("round_press", "\"This round has a press, only usable to continue combat\" (Frenzy): a press to continue made "
                + "by no minion, applied before any other press (G00101, ANK 20200525-1); either combatant may press to end "
                + "combat against it, and no other press to continue can be used while it stands.");
        effect("lock_voters", "In the current referendum, each vampire is locked as it casts its votes (Disarming Presence; "
                + "locking is not a cost, so a locked vampire still votes: RTR 19941109, RTR 19970425); except: not that "
                + "Methuselah's vampires ([PRE]).", opt("except", METHUSELAH));
        effect("torpor_at_mend", "Ashes to Ashes [thn]: the vampire goes to torpor at this round's mend step, as a wounded "
                + "vampire does, so the torpor_replacement window opens first (Decapitate [POT], Amaranth, Undead Persistence: "
                + "LSJ 20011214-4, LSJ 20021122), and combat ends with it. Only in combat.", req("vampire", MINION));
        effect("prevent_torpor", "Minor Boon: the vampire, about to go to torpor, doesn't, and stays ready (wounded); combat "
                + "still ends (RTR 19950509-2: played as the combat ends). Only in the torpor_replacement window.",
                req("vampire", MINION));
        effect("persist_until_combat_ends", "Undead Persistence [for]: the vampire, about to go to torpor, doesn't until "
                + "combat ends; it stays wounded (aggravated damage can burn it, Rulebook p. 32); combat ends after three "
                + "rounds in a row with no card played; it goes to torpor once combat is over, if still ready.",
                req("vampire", MINION));
        effect("about_to_end", "Marks that an effect usable when combat is about to end was used (Hunting the Quarry [cel]): "
                + "no effect that starts a new round as combat would end can follow it (ANK 20191219). queue_combat marks it too.");
        effect("queue_combat", "Queue a combat with the opposing minion, after this one ends (Psyche! [CEL]; only in "
                + "combat_would_end). It is a new combat of the same action; the effects that end combat and then do something "
                + "after it are lost, unlocks excepted (LSJ 19980109, RTR 20020501).");
        effect("new_round", "Instead of ending, combat goes on with a new round (Telepathic Tracking [AUS]; only in "
                + "combat_would_end).");
        effect("aim", "Aim (Target Vitals): if any damage of the minion's strike this round is inflicted on the opposing "
                + "minion, it takes amount more damage of the same type (RTR 19970630), and it cannot press this round.",
                req("minion", MINION), req("amount", INT));
        effect("auction", "An auction for control of the card (Malkavian Time Auction, Hostile Takeover, Temptation of Greater "
                + "Power; ENGINE-CONV-003): open ascending bids in seating order from first, clockwise, the high bidder skipped, "
                + "closed when all the others have passed in a row; a bid must be payable (LSJ 19990825). The winner takes "
                + "control. seller: does not bid (LSJ 20030604); pays_to: collects the bids (else the blood bank); "
                + "top_two_pay: the second highest bidder pays their bid too; credit: up to that much owed, 1 pool paid back "
                + "each discard phase; half_to_bank: the Methuselah collecting, if they win, burns half the bid rounded up "
                + "and may bid up to twice their pool; extremis: the bids keep pays_to in the game (the lowest bid must, "
                + "ANK 20190827), the winner gets no control: the card goes into play under pays_to's control, marking the "
                + "winner (Extremis Boon).", req("card", CARD), req("first", METHUSELAH), opt("seller", METHUSELAH),
                opt("pays_to", METHUSELAH), opt("top_two_pay", BOOL), opt("credit", INT), opt("half_to_bank", BOOL),
                opt("extremis", BOOL));
        effect("numbers_game", "Each other Methuselah chooses a number from 1 to others_max in secret, you one from 1 to "
                + "you_max; revealed at once, each gains that much pool, unless another chose exactly 1 less, and then burns "
                + "that much instead (Game of Malkav).", req("you_max", INT), req("others_max", INT));
        effect("rock_paper_scissors", "You and the Methuselah play Rock-Paper-Scissors, each choosing in secret; the winner "
                + "steals stakes pool from the loser, and each tie plays again for 1 more (Malkavian Game). discards: a tie "
                + "makes each discard 1 card at random, otherwise the loser discards their hand (Cracking the Wall).",
                req("player", METHUSELAH), req("stakes", INT), opt("discards", BOOL));
        effect("swap_strike_order", "In this round's choose-strike step the opposing minion chooses first (Rapid Thought "
                + "[CEL]).");
        effect("rechoose_strike", "The minion's strike is cancelled and it chooses a new one (Primal Instincts [AUS]); a strike "
                + "card played for it stays played.", req("minion", MINION));
        effect("no_fortitude_prevention", "This round's damage to the minion cannot be prevented by cards requiring Fortitude "
                + "(Soul Burn); equipment: nor by equipment (Personal Scourge).", req("minion", MINION), opt("equipment", BOOL));
        effect("seize", "The card contests the location as if it were the same card, unique or not; both are turned face down "
                + "(Political Seizure). If the location's last copy would be yielded, the card is burned instead and its "
                + "controller takes control of the location, face up; if the card is yielded, the location stays its "
                + "controller's (LSJ 19980223).", req("card", CARD), req("location", CARD));
        effect("torpor_instead_of_burn", "The vampire that would be burned goes to torpor instead (Reform Body); a diablerie "
                + "is then unsuccessful: nothing is taken and no blood hunt is called (LSJ 19970224).");
        effect("choose_discipline", "The card's controller chooses a Discipline (Infernal Pact), read as card.chosen_discipline; "
                + "with count, that many different ones (Call the Great Beast's three), read by chosen_disciplines_superior; "
                + "superior_of: one that minion has at the superior level (Field Training); not_superior_on: not one that "
                + "minion has at the superior level (Sanguine Instruction).",
                req("card", CARD), opt("count", INT), opt("superior_of", MINION), opt("not_superior_on", MINION));
        effect("guess_numbers", "Each other Methuselah holds 1 to max counters in secret; you guess each number. Right: you "
                + "take that much pool from them; wrong: they gain that much from the blood bank (Malkavian Prank).",
                req("max", INT));
        effect("skip_turn", "The turn player skips their entire turn (First Tradition: The Masquerade): decided as the turn "
                + "begins, before the unlock phase (ANK 20210110); the turn ends at once.");
        effect("swap_seats", "The two Methuselahs switch places in the seating order (Dramatic Upheaval): prey, predator, "
                + "turn order and \"clockwise\" follow the new order.", req("a", METHUSELAH), req("b", METHUSELAH));
        effect("set_seating", "Each Methuselah takes the seat the order gives (Kindred Restructure; the order from "
                + "pick_seating).", req("order", ALLOCATION));
        effect("win_contest", "The Methuselah's contested card of that name, if no other copy contests it any more, is turned "
                + "face up and unlocked where it was (Clio's Kiss [TEM]).", req("player", METHUSELAH), req("name", CARD_NAME));
        effect("yield_contests", "Each of the cards still contested is yielded: burned (Praxis Solomon).", req("cards", ZONE));
        modifier("no_hunt_blood", "The minion cannot gain blood by hunting (Vampiric Disease): a hunt gains none, so it is not "
                + "a successful hunt, though the action succeeds.", req("minion", MINION));
        cost("set_counters", "The card has exactly that many of its own counters (Conquer the Beast: \"reset the number "
                + "of counters on this card to 3\"). kind: counters of that kind. Allowed in a cost to record a value as the "
                + "card is played (Machine Blitz: the chosen weapon's damage, set as the strike is announced).", req("card", CARD), req("count", INT), opt("kind", COUNTERS));
        effect("mandatory_press", "The minion gets 1 press it must use to continue combat this round, if combat would not "
                + "go on otherwise (Conquer the Beast [ani]).", req("minion", MINION));
        standing("votes_with", "When the results are tallied, every ready vampire of the clan that cast votes casts them "
                + "the way the minion did, if it cast its own (Astrid Thomas: \"any Tremere who are not abstaining cast votes and "
                + "ballots with Astrid (unless Astrid abstains)\").", req("minion", MINION), req("clan", CLAN));
        standing("contest_cost", "A Methuselah contesting a card with the player pays that much more pool each unlock phase "
                + "to go on contesting it (Democritus: 1 extra).", req("player", METHUSELAH), req("amount", INT));
        standing("loses_title_benefit", "The vampire keeps its title but has none of its benefits: no title votes, and it counts "
                + "as untitled for cards (No Confidence: \"a vampire with two No Confidence cards loses the benefit of his or her "
                + "title\").", req("minion", MINION));
        standing("breaking_oath", "An action to steal the minion that is successful burns it instead, and the acting minion takes "
                + "1 unpreventable damage (Sound of a Breaking Oath).", req("minion", MINION));
        standing("linked_discipline", "Each vampire of the clan is considered to have the second Discipline at the level it has the "
                + "first, read from the layer below every link (Treaty of Laibach; ENGINE-CONV-004).", req("clan", CLAN),
                req("from", DISCIPLINE), req("to", DISCIPLINE));
        standing("master_cost", "Master cards cost the Methuselah more pool to play (Walks-With-Might).", req("player", METHUSELAH),
                req("amount", INT));
        effect("reduce_capacity", "The vampire's capacity is 1 lower, never below 1, until its controller uses a master phase "
                + "action to lock it (Elixir of Distillation); several add up.", req("vampire", MINION));
        query("tagged_in_play", INT, "Cards with the tag in play, unique ones only if unique is true (Santaleous: \"+1 bleed "
                + "for each unique hunting ground in play\").", req("tag", TAG), opt("unique", BOOL));
        query("referendum_under_way", BOOL, "A referendum is being conducted, its polling not yet over (Slag).");
        query("others_tagged", INT, "Cards with the tag in play controlled by Methuselahs other than you, leaving out those with "
                + "the except tag (Poacher's Hunting Ground: non-derivative hunting grounds).", req("tag", TAG), opt("except", TAG));
        modifier("no_block_lock", "The minion does not lock when its block succeeds (Justine, against a vampire with "
                + "capacity below 4); combat begins as usual.", req("minion", MINION));
        standing("edge_pool_to", "The minion's controller, gaining pool from the Edge, may move it to the minion as 1 blood "
                + "instead (Heather Florent).", req("minion", MINION));
        effect("replace_gain", "In the blood_would_gain window, the gain is replaced: the vampire gains that much less, all of it "
                + "with no amount (Final Loosening [aus]: \"Instead, the acting vampire and this reacting Anarch each gain 1 "
                + "blood\"; Azrael: \"move 1 of the blood he would gain from a hunt to another vampire you control instead\"). "
                + "Blood a steal would take is still taken from its source.", opt("amount", INT));
        effect("cancel_tagged_effects", "End the lasting effects of cards with the tag that were used on the minion (Tranquility "
                + "Shield: \"cancel the effects of frenzy cards that have already been used on this vampire this combat\"): those "
                + "naming it as a target or as the opposing minion, not played by it.", req("minion", MINION), req("tag", TAG));
        effect("remove_random_from_game", "Remove that many cards of a zone from the game at random; library_only: library "
                + "cards only (The Gate of Acheron: \"remove a library card at random in their ash heap from the game\").",
                req("zone", ZONE), req("amount", INT), opt("library_only", BOOL));
        effect("discard_random", "Discard cards at random from a zone (a hand), each replaced as a discard is (Dr. Jest: "
                + "\"and draw back up to his or her hand size afterward\"). replace_after_action: not replaced until the action is "
                + "over (Truth of Blood). no_replacement: not replaced; the effect draws its own (Lady Constancia).", req("zone", ZONE),
                req("amount", INT), opt("replace_after_action", BOOL), opt("no_replacement", BOOL));
        effect("treat_as_normal", "Up to the amount of the damage's aggravated damage is treated as normal (Merrill "
                + "Molitor).", req("damage", DAMAGE), req("amount", INT));
        modifier("block_any_seat", "The minion may attempt to block a vampire controlled by another Methuselah, ignoring the "
                + "normal prey, predator or target restrictions (Anneke); every other restriction holds (as Eagle's Sight: RTR 19950413).",
                req("minion", MINION));
        standing("sees_top", "The viewer may look at the top card of the owner's \"library\" or \"crypt\" (Tusk, Grendel; "
                + "Tiberius: the prey's library in your unlock phase). Information only.", req("viewer", METHUSELAH),
                req("owner", METHUSELAH), req("zone", TOP_OF));
        effect("gain_edge", "The Methuselah takes the Edge (Jazz Wentworth: from the central area).", req("player", METHUSELAH));
        modifier("sees_hands", "The Methuselah sees every Methuselah's hand while it lasts (Pulse of the Canaille [aus]: \"For "
                + "the remainder of this turn, you may look at all Methuselahs' hands\").", req("player", METHUSELAH));
        modifier("open_hand", "The Methuselah plays with an open hand: every Methuselah sees the cards in their hand (Owl "
                + "Companion).", req("player", METHUSELAH));
        effect("diablerize", "The vampire playing the card commits diablerie on the vampire (Rulebook p. 34), with the blood "
                + "hunt after it, instead of the victim going to torpor (Amaranth).", req("victim", MINION));

        // queries
        query("allocate", ALLOCATION, "The player allocates points among Methuselahs (exclude: not to that one); vampires: among "
                + "ready vampires instead (points.of_card); minions: among ready minions (Will-o'-the-Wisp).",
                req("points", INT), opt("min_recipients", INT), opt("exclude", METHUSELAH), opt("locations_equipment", BOOL),
                opt("vampires", BOOL), opt("minions", BOOL));
        query("limit_allocation", ALLOCATION, "The allocation, if it totals at most max points; otherwise the player keeps "
                        + "max of its points, choosing them one at a time, each Methuselah getting no more than allocated "
                        + "(\"within the bounds of the terms\": Parity Shift against a target with less pool, LSJ 20010606). "
                        + "A max of 0 or less keeps none.",
                req("allocation", ALLOCATION), req("max", INT));
        query("uncontrolled", ZONE, "A Methuselah's uncontrolled region.", req("player", METHUSELAH));
        query("torpor", ZONE, "Every torpor region at the table.");
        query("ready_region", ZONE, "A Methuselah's ready region (Sermon of Caine).", req("player", METHUSELAH));
        query("in_combat", BOOL, "A combat is under way (War Ghoul: \"except during combat\").");
        query("library", ZONE, "A Methuselah's library (searching it is a choice from a hidden zone).", req("player", METHUSELAH));
        query("hand", ZONE, "A Methuselah's hand.", req("player", METHUSELAH));
        query("crypt", ZONE, "A Methuselah's crypt (hidden; its top card is drawn by top).", req("player", METHUSELAH));
        query("ash_heap", ZONE, "A Methuselah's ash heap.", req("player", METHUSELAH));
        query("ready_regions", ZONE, "Every Methuselah's ready region, to choose several minions in play (Command the Legion: "
                + "\"lock X-1 allies or younger vampires\", with select).");
        query("ash_heaps", ZONE, "Every Methuselah's ash heap, for a target there (Grasp the Ghostly: \"from another "
                + "Methuselah's ash heap\"; a target is otherwise chosen among cards in play).");
        query("top", CARD, "The top card of a zone (a library).", req("zone", ZONE));
        query("bottom", CARD, "The bottom card of a zone (a crypt: Illusions of the Kindred).", req("zone", ZONE));
        query("random_monster", MINION, "A ready monster the Methuselah controls, at random (Muse of Flame); none if they control "
                + "none.", req("methuselah", METHUSELAH));
        query("random_card", CARD, "A card of the zone at random (Darius Styx: \"1 random card from another Methuselah's "
                + "hand\"); none if the zone is empty.", req("zone", ZONE));
        query("first_of_type", CARD, "The first card of that type in a zone, working down from the top (Vast Wealth: \"the "
                + "first equipment you find in your library\"); none if there is no such card. tag: only cards with the tag "
                + "(Horrid Reality: \"the first weapon\").", req("zone", ZONE),
                req("card_type", CARD_TYPE), opt("tag", TAG));
        query("top_cards", ZONE, "The top cards of a zone (as many as there are, up to the amount).", req("zone", ZONE),
                req("amount", INT));
        query("select", ZONE, "Cards chosen from a zone, up to max (exact: exactly max, or all if fewer), by the controller "
                + "or by; library_only: true offers only library cards, not crypt cards (Ashur Tablets).", req("zone", ZONE), req("max", INT), opt("by", METHUSELAH), opt("exact", BOOL),
                opt("library_only", BOOL));
        query("named_in_play", BOOL, "A card of that name is in play, at any seat (The Mausoleum: \"if the card named "
                + "Ventrue Headquarters is not in play\").", req("name", CARD_NAME));
        query("count", INT, "How many cards a zone holds; crypt_only: only vampire crypt cards, not imbued (Mark of the Damned: \"the number of "
                + "vampires in his or her prey's ash heap\"); named: only cards of that name (Botched Move); requiring: only cards "
                + "requiring that Discipline (Gift of Proteus); master: only master cards (Angelica, The Canonicus).", req("zone", ZONE),
                opt("crypt_only", BOOL), opt("named", CARD_NAME), opt("requiring", DISCIPLINE), opt("master", BOOL));
        query("count_vampires", INT, "How many vampires in play match: ready, titled, with that title (Anastasz di Zagreb: \"any other justicars\"), not controlled by other_than "
                + "(Gerald Windham: \"each ready titled vampire controlled by other Methuselahs\").",
                opt("other_than", METHUSELAH), opt("ready", BOOL), opt("titled", BOOL), opt("title", TITLE),
                opt("black_hand", BOOL));
        query("anyone", METHUSELAH, "For an ability's by: any Methuselah may use it, bound as user (Carver's Meat Packing "
                + "and Storage, Mustafa, The Heir).");
        query("actions_this_turn", INT, "How many actions minions have announced this turn (Gharston Roland).");
        query("gehenna_cards", INT, "How many Gehenna cards are in play, controlled by of if given, or by others than "
                + "other_than (Becoming of Ennoia).", opt("of", METHUSELAH), opt("other_than", METHUSELAH));
        query("count_with_counters", INT, "How many vampires have counters of that kind (Carver's Meat Packing and Storage).",
                req("kind", COUNTERS));
        query("gehenna_events", INT, "How many Gehenna events are in play.");
        query("oldest_ready_capacity", INT, "The highest capacity among the ready vampires of the clan in play (Haqim's Law: "
                + "Leadership: \"the oldest ready Assamites\"); 0 with none.", req("clan", CLAN));
        query("contested", ZONE, "The contested cards, every Methuselah's (face down, out of play, Rulebook p. 17).");
        query("pick_seating", ALLOCATION, "The player chooses a new seating order, one seat at a time to the left of the "
                + "last; of(m) is m's place, 0 for the player (Kindred Restructure).");
        query("pick_yields", ZONE, "The player chooses, for each card contested by two or more copies, the copy that yields "
                + "(Praxis Solomon).");
        query("events", ZONE, "The events in play, every Methuselah's (other_than: leaving that one out).",
                opt("other_than", CARD));
        query("stored", ZONE, "The cards stored on a card (store).", req("holder", CARD));
        query("diablerist", MINION, "The diablerist of the diablerie whose victim would be burned (the would_burn window); none "
                + "for a burn by damage (Crimson Fury: \"only usable when this vampire is being diablerized\").");
        query("ready_named", BOOL, "A ready vampire of that name is in play, whoever controls it (Aabbt Kindred: \"unless "
                + "Nefertiti is ready\").", req("name", CARD_NAME));
        query("methuselah_count", INT, "How many Methuselahs are left in the game.");
        query("edge_holder", METHUSELAH, "The Methuselah who has the Edge (none while it is in the central area): \"a Methuselah "
                + "can burn the Edge to ...\" is an ability `by edge_holder()` (Tragic Love Affair).");
        query("minion", MINION, "The card as a minion: a card that has become one (become_vampire), or a crypt card out of play (the top card of a crypt: Soul Gem of Etrius).", req("card", CARD));
        query("die_roll", INT, "A die with that many sides rolled with the game's seeded random, logged: 1 to sides (J. Oswald "
                + "\"Ozzy\" Hyde-White: \"roll a 6-sided die\").", req("sides", INT));
        query("coin_flip", BOOL, "A coin flipped with the game's seeded random: true for heads (Malkavian Derangement: "
                + "Alternate Personality).");
        query("vampire", VAMPIRE, "The card as a vampire, for a card a condition has already shown to be one (Nosferatu "
                + "Performance Art: a target that is a Toreador or a location).", req("card", CARD));
        query("in_phase", BOOL, "It is that phase (unlock, master, minion, influence, discard) of the Methuselah's turn.",
                req("phase", PHASE), req("player", METHUSELAH));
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
        prop(CARD, "combat_uses", INT, "How many times the weapon has been used for a strike in the current combat, the strike "
                + "just declared included (Glaser Rounds: \"not usable the first time the gun is used in a given combat\").");
        prop(CARD, "combat_damage", INT, "The damage the weapon has inflicted in the current combat, after prevention, "
                + "environmental damage aside (Wooden Stake: \"if more than 1 damage is inflicted ... by this weapon in a given combat\").");
        prop(CARD, "locked", BOOL, "The card or minion is locked.");
        prop(CARD, "held_locked", BOOL, "The minion does not unlock as normal (Rötschreck, Sensory Deprivation): Fata Amria "
                + "can't be burned then (LSJ 20020109).");
        prop(CARD, "unlocked_at_turn_start", BOOL, "The minion was ready and unlocked as its controller's turn began, "
                + "before the unlock phase unlocked anything (Dr. Jest). Read in that turn.");
        prop(CARD, "card_type", CARD_TYPE, "Its type: Equipment, Ally, Action_Modifier.");
        pred(CARD, "has_tag", BOOL, "It has that tag: has_tag(#location).", req("tag", TAG));
        pred(CARD, "had_tagged", BOOL, "The card had a card with the tag on it as it was last burned (Husamettin: \"a vampire "
                + "with a contract on them\").", req("tag", TAG));
        pred(CARD, "contract_for", BOOL, "The minion has a contract on it for which the vampire was chosen (The Khabar: "
                + "Honor: \"this Assamite has been chosen for a contract on the opposing minion\").", req("assassin", MINION));
        prop(CARD, "first_of_name_in_play", BOOL, "The card is the earliest copy of its name in play (Illuminate: \"not cumulative "
                + "with any other Illuminate in play\").");
        prop(CARD, "requires_imbued", BOOL, "The card requires an imbued, a creed or a virtue (Unity).");
        prop(CARD, "takes_control", BOOL, "The card's effect takes control of a minion (React with Conviction).");
        pred(CARD, "targets", BOOL, "The card, as it is played, has the minion or card among its targets (\"a frenzy card "
                + "played on this vampire\": Devil-Channel: Hands, Invoking the Beast).", req("card", CARD));
        pred(CARD, "targets_tagged_of", BOOL, "The card, as it is played, has a card the Methuselah controls with that tag "
                + "among its targets (Mobile HQ, Operation Antigen).", req("player", METHUSELAH), req("tag", TAG));
        pred(CARD, "targets_card_of", BOOL, "The card, as it is played, has a card the Methuselah controls among its "
                + "targets (Esprit de Corps: \"that would target you (or a card you control)\").", req("player", METHUSELAH));
        pred(CARD, "directed_at", BOOL, "The action card, as it is played, is directed at the Methuselah (Esprit de Corps).",
                req("player", METHUSELAH));
        prop(CARD, "path", STRING, "The Sabbat Path the library card requires, \"\" for none (Sakura: \"an action requiring the Path of Death and the Soul\").");
        prop(CARD, "strike_card", BOOL, "The card, in the mode played, is a strike card: it has a strike (Evil Eye: \"a "
                + "strike card played by the opposing minion\").");
        pred(CARD, "printed_level", INT, "The crypt card's printed level of the Discipline: 0, 1 basic, 2 superior (Soul Scan: "
                + "\"a younger vampire without Obfuscate\").", req("discipline", DISCIPLINE));
        pred(CARD, "requires_discipline", BOOL, "The card requires the Discipline, at any level (Dr. John Dee: \"a card "
                + "requiring Thaumaturgy\").", req("discipline", DISCIPLINE));
        pred(CARD, "played_requiring", BOOL, "The card, in the mode it is played in, requires the Discipline: Anesthetic "
                + "Touch played with Obeah does not, though another mode does (Hide the Mind, PIB 20130704).",
                req("discipline", DISCIPLINE));
        prop(CARD, "counters", INT, "The card's own counters (not blood on a minion).");
        prop(CARD, "became_ally", BOOL, "The library card has become an ally (become_ally: Set's Curse).");
        prop(CARD, "became_vampire", BOOL, "The library card has become a vampire (become_vampire: Call the Great Beast).");
        prop(CARD, "in_play", BOOL, "In play (a ready, torpor or uncontrolled region excluded for crypt cards: see minions).");
        prop(MINION, "recruited_by", MINION, "The minion whose recruit action put the ally in play (Hexaped: \"the Tremere "
                + "antitribu who recruited it\"); unbound for one put in play otherwise (test with recruited).");
        prop(MINION, "recruited", BOOL, "A minion's recruit action put the ally in play, and that minion is still in play.");
        prop(CARD, "attached", BOOL, "The card is on another card (Frozen Object [tem] on its vampire, [TEM] in play on its own).");
        prop(CARD, "in_ash_heap", BOOL, "In its owner's ash heap: an ability of such a card is offered only if its condition "
                + "checks this (Emerald Legionnaire).");
        pred(COMBAT, "damage_last_round", INT, "The damage the combatant took in the previous round of this combat, after "
                + "prevention (Ecstatic Agony).", req("minion", MINION));
        pred(COMBAT, "damage_this_round", INT, "The damage the combatant has taken in this round, after prevention (Ecstatic Agony).",
                req("minion", MINION));
        pred(ACTION, "targets_card", BOOL, "The action targets that card (Guard Duty, Haunt: an action directed at a location).",
                req("card", CARD));
        prop(CARD, "mummy", BOOL, "An ally card whose text names it a mummy (Sutekh: \"recruit a mummy ally\").");
        prop(CARD, "unique", BOOL, "The card is unique (an attribute: docs/design.md, Unique cards and contests).");
        prop(CARD, "library_card", BOOL, "A library card, not a crypt card.");
        prop(CARD, "minion_card", BOOL, "A library card played by a minion (action, modifier, reaction, combat, political "
                + "action, equipment, ally, retainer).");
        prop(CARD, "chosen_clan", CLAN, "The clan named on the card (choose_clan with named: Trophy: Clan Respect).");
        prop(CARD, "chosen_discipline", DISCIPLINE, "The Discipline chosen for the card (choose_discipline: Infernal Pact).");
        prop(MINION, "first_round_strikes", BOOL, "The minion may play strikes not usable in the first round (Shotgun Ritual).");
        pred(MINION, "lacks_discipline_for", BOOL, "The card requires a Discipline level the minion does not have of its own "
                + "(Infernal Familiar: \"a card that requires a Discipline he or she does not have\").", req("card", CARD));
        prop(CARD, "bleeds", BOOL, "An action card that can be used to bleed: one of its modes is a bleed (Scrying of Secrets [AUS]).");
        prop(CARD, "cost_reduced", INT, "How much the card's cost is reduced so far as it is paid (reduce_cost in its paying_cost "
                + "window; Alan Sovereign: \"some or all of the pool cost\").");
        prop(CARD, "master_discipline", BOOL, "A Master: Discipline card (\"+1 level of X and +1 capacity\"): its statics give "
                + "master_discipline.");
        prop(CARD, "paid_blood_cost", INT, "The blood cost of a card being played as its minion pays it, with the cost "
                + "changes of cards in play (Dragos: none for combat cards; Watenda pays what the opposing minion would, LSJ 20091124).");
        prop(CARD, "blood_cost", INT, "The card's printed blood cost, 0 if none or X (Tara: \"gains blood equal to the cost of "
                + "the equipment\").");
        prop(CARD, "pool_cost", INT, "The card's pool cost, after cost changes not limited to cards played (LSJ 20040701).");
        prop(CARD, "strike_damage", INT, "A weapon's damage with a regular strike against a generic opponent: for a weapon "
                + "on a minion, as its bearer would strike with it (strength+N, the weapon's bonuses in this combat: Illegal "
                + "Search and Seizure, RTR 19980623); for one not in play, without strength or other bonuses (Concealed "
                + "Weapon, LSJ 20020821).");
        prop(CARD, "strike_aggravated", BOOL, "A weapon's regular strike inflicts aggravated damage, unconditional effects only "
                + "(LSJ 20020729).");
        prop(CARD, "played_by", MINION, "The minion playing the card, as it is played.");
        pred(CARD, "played_in_action_by", BOOL, "The card was played by the minion during the current action (Henry Taylor, The "
                + "Art of Memory).", req("minion", MINION));
        pred(CARD, "played_as_combat_in_action_by", BOOL, "The card was played by the minion as a combat card during the current "
                + "action: a strike card, or a card of two types played in combat, not as an action modifier (Henry Taylor, "
                + "LSJ 20031221).", req("minion", MINION));
        pred(MINION, "follows", BOOL, "The vampire follows the Sabbat Path (\"Cathari\", \"Death and the Soul\", ...): a Sabbat "
                + "vampire with that path printed or taken (Forward Momentum).", req("path", PATH));
        pred(CARD, "of_kind", BOOL, "An ally or retainer of that kind (\"mage\", \"wraith\", \"mortal\"): the first words of "
                + "its text.", req("kind", KINDS));
        pred(CARD, "requires_clan", BOOL, "A library card requiring the clan (its clan trait: Nosferatu Performance Art's \"a "
                + "location that requires a Toreador\"); with no clan, any clan: Al-Ashrad's \"a location requiring a clan\").", opt("clan", CLAN));
        pred(CARD, "requires_sect", BOOL, "The card requires a minion of that sect (\"requiring an Anarch\").",
                req("sect", SECT));

        prop(MINION, "blood", INT, "Blood, or life for an ally.");
        prop(CARD, "played_by_player", METHUSELAH, "The Methuselah who played the card (Shadow of Taint: \"a card played by "
                + "another Methuselah\").");
        prop(CARD, "printed_life", INT, "The starting life printed on an ally or retainer card, wherever it is (Ghost-Eater).");
        prop(MINION, "starting_life", INT, "An ally's or retainer's starting life (Vagabond Mystic: \"fewer life than its "
                + "starting life\").");
        prop(MINION, "ready", BOOL, "In the ready region.");
        prop(MINION, "in_torpor", BOOL, "In the torpor region.");
        prop(MINION, "in_combat", BOOL, "In a combat that is under way.");
        prop(MINION, "going_to_torpor", BOOL, "Going to torpor at the end of this round of combat (\"not usable by a vampire "
                + "going to torpor\").");
        prop(MINION, "being_diablerized", BOOL, "The vampire would be burned by a diablerie (Consume the Dead: \"by any means "
                + "except diablerie\").");
        prop(MINION, "being_burned", BOOL, "Being burned at the end of this round of combat.");
        prop(MINION, "is_ally", BOOL, "An ally.");
        prop(MINION, "is_vampire", BOOL, "A vampire.");
        prop(MINION, "equipped", BOOL, "The minion has an equipment card on it (Canine Horde [ANI]: no equipment, no strike).");
        prop(MINION, "titled", BOOL, "Has an active title.");
        prop(MINION, "title", TITLE, "The title of the vampire.");
        prop(MINION, "clan", CLAN, "Layered attribute.");
        prop(MINION, "sect", SECT, "Layered attribute (Fall of the Camarilla rewrites it).");
        prop(MINION, "capacity", INT, "Zone-dependent (docs/design.md, Capacity outside play).");
        pred(MINION, "has", BOOL, "Has the discipline at least at that level ([aus]: any level, [AUS]: superior).",
                req("discipline", DISCIPLINE));
        prop(CARD, "copies_in_play", INT, "Copies of the card by name in play, whoever controls them, this one included.");
        pred(CARD, "counters_of", INT, "The card's counters of a kind (add_counters with kind), only the owner's if given.",
                req("kind", COUNTERS), opt("owner", METHUSELAH));
        pred(MINION, "may_hold", BOOL, "The minion may have the card on it: not a second copy of a unique card, nor more than "
                + "its holding limit (Lucian's steal: LSJ 19980206).", req("card", CARD));
        pred(MINION, "younger_than", BOOL, "A vampire younger than the other (an imbued by its starting life, as blind crypt effects read it); false for allies.", req("other", MINION));
        prop(MINION, "sterile", BOOL, "The vampire is sterile.");
        prop(MINION, "mortal", BOOL, "A mortal ally or retainer; an imbued counts as a mortal ally.");
        prop(MINION, "is_imbued", BOOL, "An imbued (Nights of Reckoning's hunters).");
        prop(MINION, "monster", BOOL, "\"Any vampire or non-mortal, non-animal ally or retainer\" (the VEKN imbued appendix).");
        prop(MINION, "conviction", INT, "The conviction cards on an imbued.");
        prop(MINION, "incapacitated", BOOL, "An imbued in the incapacitated region.");
        prop(MINION, "must_hunt", BOOL, "The vampire must hunt this turn (Rulebook p. 20: a vampire with no blood, or a card).");
        prop(MINION, "gained_blood_in_combat", BOOL, "The vampire gained blood in the current combat (Slake the Thirst).");
        prop(MINION, "gained_blood_in_action", BOOL, "The vampire gained blood during the current action, after its "
                + "resolution included (Slake the Thirst [SAN], LSJ 20100325).");
        prop(MINION, "hunted_successfully_this_turn", BOOL, "The vampire took a successful hunt action this turn (The Ankou).");
        prop(MINION, "title_contested", BOOL, "The vampire holds a title another vampire in play claims (Ephor).");
        prop(MINION, "hunted_this_phase", BOOL, "The vampire took a hunt action during the current (or just ended) minion phase.");
        prop(MINION, "diablerist_since_gehenna", BOOL, "The vampire committed diablerie since the last Gehenna event was played "
                + "(Blood Weakens, The Slow Withering: such vampires ignore the card).");
        pred(MINION, "diablerized_clan_since_turn_of", BOOL, "The vampire diablerised a vampire of the other minion's clan "
                + "since the Methuselah's last turn (Community Justice).", req("other", MINION), req("player", METHUSELAH));
        pred(MINION, "burned_vampire_of_since", BOOL, "The minion burned a non-Red List vampire of the Methuselah since that "
                + "Methuselah's last turn, in combat, by diablerie or by a directed action (Rubicon).", req("player", METHUSELAH));
        pred(MINION, "diablerized_since_turn_of", BOOL, "The vampire committed diablerie since the Methuselah's last turn.",
                req("player", METHUSELAH));
        pred(MINION, "votes_cast_since_turn_of", INT, "The votes the vampire cast in the most recent referendum, if it was "
                + "since that Methuselah's last turn, else 0 (Tribunal Judgment).", req("player", METHUSELAH));
        pred(MINION, "bled_since_turn_of", BOOL, "The minion has successfully bled the Methuselah since that Methuselah's "
                + "last turn (The Treatment; G00010). more_than: for more than that many pool (Retribution).",
                req("player", METHUSELAH), opt("more_than", INT));
        pred(CARD, "burned_since_turn_of", BOOL, "The card was burned from play since the Methuselah's last turn and is in an "
                + "ash heap (Compel the Spirit; G00010, RTR 19980928).", req("player", METHUSELAH));
        pred(MINION, "meets_requirements", BOOL, "The minion could play the card (its requirements and costs).",
                req("card", CARD));

        prop(METHUSELAH, "pool", INT, "The Methuselah's pool.");
        prop(METHUSELAH, "prey", METHUSELAH, "The Methuselah's prey.");
        prop(METHUSELAH, "predator", METHUSELAH, "The Methuselah's predator.");
        prop(METHUSELAH, "torpor_vampires", INT, "Vampires in torpor the Methuselah controls (Dragonbound, Augury of Doom).");
        pred(METHUSELAH, "oldest_capacity", INT, "The highest capacity among the ready vampires the Methuselah controls (of the "
                + "clan, if given); 0 with none (Brujah Debate: \"one of the oldest Brujah they control\").", opt("clan", CLAN));
        pred(METHUSELAH, "controls_prince_of", BOOL, "The Methuselah controls the prince of the city, a ready vampire holding "
                + "that title uncontested (The Louvre, Paris: \"if you control the Prince of Paris\").", req("city", CITY));
        pred(MINION, "same_circle", BOOL, "Both minions belong to the same Blood Brother circle (Rulebook p. 41: a vampire "
                + "with no circle is its own circle, so it shares one with nobody but itself).", req("other", MINION));
        pred(METHUSELAH, "controls_named", BOOL, "The Methuselah controls a vampire of that name, ready or in torpor (Betrayer); "
                + "ready: in the ready region only (Edith Blount: \"if Enid Blount is in your ready region\").",
                req("name", CARD_NAME), opt("ready", BOOL));
        pred(METHUSELAH, "vampire_count", INT, "Vampires the Methuselah controls, ready or in torpor (of the clan, if given; not "
                + "of the sect not_sect: Judgment: Camarilla Segregation's \"a non-Camarilla vampire\").", opt("clan", CLAN), opt("not_sect", SECT));
        prop(METHUSELAH, "infernal_vampires", INT, "Infernal vampires the Methuselah controls, ready or in torpor (Infernal "
                + "Servitor: \"if you control no infernal vampires\").");
        pred(METHUSELAH, "ready_vampires", INT, "Ready vampires the Methuselah controls, of the clan, sect and title if given, "
                + "unique ones only if unique is true (\"Requires a ready Anarch\"); titled: only titled ones (Vasantasena: "
                + "\"controlling no ready titled vampire\"); younger_than: only vampires younger than that one (Stravinsky); black_hand, seraph: only those (Black Hand cards); min_capacity: only those of that capacity or more (Leadership Vacuum); infernal: only infernal ones (Xeper); path: only Sabbat vampires following that Path (Privileged Position); torpor: those in torpor too (Marijava Thuggee: \"the number of Black Hand vampires you control\").",
                opt("clan", CLAN), opt("sect", SECT), opt("title", TITLE), opt("unique", BOOL), opt("titled", BOOL),
                opt("younger_than", MINION), opt("black_hand", BOOL), opt("seraph", BOOL), opt("min_capacity", INT),
                opt("unlocked", BOOL), opt("infernal", BOOL), opt("path", PATH), opt("torpor", BOOL));
        prop(METHUSELAH, "played_master_from_hand", BOOL, "The Methuselah played a master card from hand in their master "
                + "phase this turn (Winchester Mansion).");
        pred(METHUSELAH, "contests_with", BOOL, "The Methuselah is contesting a card with the other: each has a contested "
                + "copy of the same card (Clio's Kiss: \"a Methuselah who is contesting a card with you\"). vampire: a vampire.",
                req("other", METHUSELAH), opt("vampire", BOOL));
        pred(METHUSELAH, "marked_by_named", BOOL, "A card of that name in play has the Methuselah marked (mark_player): \"a "
                + "Methuselah may be chosen for only one Hand Intervention at a time\".", req("name", CARD_NAME));
        pred(METHUSELAH, "failed_bleed_since_turn_of", BOOL, "A minion the Methuselah controlled attempted a bleed action that "
                + "was not a successful bleed (blocked, ended, or for 0) since the other Methuselah's last turn (Donatien).",
                req("player", METHUSELAH));
        pred(METHUSELAH, "vp_since_turn_of", BOOL, "The Methuselah gained a victory point since the other's last turn "
                + "(Lextalionis: \"since your last turn\"): from the end of that one's previous turn to now.",
                req("methuselah", METHUSELAH));
        pred(METHUSELAH, "copies_controlled", INT, "Copies of the card (by name) the Methuselah controls in play.",
                req("card", CARD));
        pred(METHUSELAH, "exempt_from", BOOL, "The Methuselah ignores the card's effects (exempt).", req("card", CARD));
        prop(METHUSELAH, "has_edge", BOOL, "The Methuselah has the Edge.");
        prop(METHUSELAH, "hand_size", INT, "Hand size with every modifier.");

        prop(ACTION, "kind", ACTION_KIND, "What kind of action it is: bleed, hunt, political.");
        prop(ACTION, "acting", MINION, "The acting minion.");
        prop(ACTION, "target", METHUSELAH, "The Methuselah a directed action is directed at.");
        prop(ACTION, "directed", BOOL, "It is a directed action, (D).");
        prop(ACTION, "undirected", BOOL, "It is no directed action.");
        prop(ACTION, "blocked", BOOL, "The action was blocked.");
        prop(ACTION, "blocker", MINION, "The minion that blocked it, if any; while a block is attempted, the minion attempting it.");
        prop(ACTION, "attempting", BOOL, "A block attempt is under way (state B, Rulebook p. 26), not yet resolved.");
        prop(ACTION, "diablerie", BOOL, "A diablerise action (Depravity: \"during diablerie actions\").");
        prop(ACTION, "hunt_gain", INT, "The blood the hunt gained (Masquerade Endangered: \"does not gain any blood from the hunt\").");
        prop(ACTION, "hunt_successful", BOOL, "A hunt that gained the hunter blood: the basic hunt's 1, or what a card's hunt "
                + "action gave (Restricted Vitae's steal); one that gained none is a successful action but not a successful "
                + "hunt (LSJ 20050720-2).");
        prop(ACTION, "bleed_successful", BOOL, "A bleed whose amount was 1 or more on success (Rulebook p. 20, FAQ p. 46); "
                + "an action card's effect runs after the bleed itself resolved.");
        prop(ACTION, "costs_blood", BOOL, "The action's cost, as announced, includes blood (its card's or the basic action's: "
                + "rescue from torpor).");
        prop(ACTION, "requires_vampire", BOOL, "Only a vampire can take it: hunt, political action, rescue, diablerie "
                + "(Rulebook pp. 20-23), or a card that requires a vampire.");
        prop(ACTION, "requires_clan", BOOL, "The action's card requires a clan.");
        prop(ACTION, "equips_from_hand", BOOL, "An equip action with equipment played from hand, not moved from another "
                + "minion (Forger's Hammer).");
        prop(ACTION, "requires_discipline", BOOL, "The action's card requires a Discipline: a real one (Discipline.Kind), "
                + "not Maleficia or Striga, which say \"(not a Discipline)\", nor a virtue or Flight.");
        prop(ACTION, "successful", BOOL, "The action succeeded (read after resolution), a fizzled one included.");
        prop(ACTION, "reactions_played", BOOL, "A reaction card was played in the action, a cancelled one too (Perfectionist: "
                + "\"a successful action during which no reaction cards were played\", LSJ 20070330).");
        prop(ACTION, "fizzled", BOOL, "The action resolved unblocked but had no effect: a requirement or a target no longer "
                + "met, or its cost not payable in full (G00077, G00078, G00139; ENGINE-CONV-025). It still counts as "
                + "successful.");
        prop(ACTION, "ended", BOOL, "An effect ended the action before resolution (Change of Target, Kiss of Ra).");
        pred(ACTION, "can_take", BOOL, "The minion could take this action itself: a vampire for the actions only vampires take, "
                + "the action card's requirements for its mode; never an action a card in play gives (Mask of a Thousand Faces, "
                + "LSJ 20020926).", req("minion", MINION));
        prop(ACTION, "bleed_payer", METHUSELAH, "Who burns the pool for the bleed: its target, unless a card says otherwise "
                + "(Major Boon).");
        prop(ACTION, "stealth", INT, "The acting minion's stealth as it stands now (Forest of Shadows).");
        prop(ACTION, "intercept", INT, "The intercept of the minion attempting to block, as it stands now; 0 with no block attempt "
                + "(Forest of Shadows: \"only increase your stealth to 1 greater than the blocking minion's current intercept\").");
        prop(ACTION, "bleed_amount", INT, "The bleed amount as it stands now, with every modifier.");
        prop(ACTION, "basic", BOOL, "The rulebook's own action (Rulebook pp. 20-23), not one an action card or a card in play "
                + "gives (Igo the Hungry: \"the default rulebook hunt action\", PIB 20150820-2).");
        prop(ACTION, "first_in_phase", BOOL, "The first action of the current minion phase (Channel 10).");
        pred(ACTION, "woken", BOOL, "The minion was woken this action: it blocks and plays reactions as though unlocked "
                + "(glossary; Touch of Clarity after Eyes of Argus).", req("minion", MINION));
        pred(ACTION, "targets_minion", BOOL, "The action names the minion among its targets (Chanjelin Ward: any one of "
                + "its targets is enough, LSJ 20080809-2).", req("minion", MINION));
        pred(ACTION, "targets_marked", BOOL, "The action names a card of that name, or one with the tag or bearing a card "
                + "with the tag (Mithraic Cultist: \"actions directed at Mithras or a Mithraic Mysteries card or member\").",
                req("name", CARD_NAME), req("tag", TAG));
        pred(ACTION, "burned_minion_of", BOOL, "The directed action burned a minion the Methuselah controlled, outside "
                + "combat (Predator's Transformation [ABO]: a (D) action that burns an ally counts, ANK 20220507).",
                req("player", METHUSELAH));
        pred(ACTION, "directed_at_without", BOOL, "The action is directed at a Methuselah, or at a set of them (Wave of "
                + "Insanity [DEM]), one or more of whom control no ready vampire of the sect (Kestrelle Hayes, PIB 20150526).",
                req("sect", SECT));
        pred(ACTION, "targets_minion_of", BOOL, "The action names a minion the Methuselah controls among its targets "
                + "(Talley, The Hound: any one is enough, RTR 20080808); except: not that one; sect: a vampire of that sect "
                + "(Communal Haven: Temple); ally: an ally (Ahrimane Protectorate: \"directed at an ally or location you "
                + "control\").", req("player", METHUSELAH),
                opt("except", MINION), opt("sect", SECT), opt("clan", CLAN), opt("ally", BOOL));
        pred(ACTION, "blocked_by", BOOL, "The minion's block of this action succeeded, counting only blocks after the "
                + "first `since` (an action continued as if unblocked may be blocked again: Forced Awakening, ANK 20230319).",
                req("minion", MINION), opt("since", INT));
        prop(ACTION, "hunt_would_gain", INT, "The blood the hunt would gain if it resolved now: the basic hunt's 1 with "
                + "its bonuses (Foul Blood's -1), 0 for a vampire that can't gain blood by hunting; 1 for a card's hunt. A hunt "
                + "that gains none is not about to succeed (Succulent Vitae, LSJ 20050720-2).");
        prop(ACTION, "block_count", INT, "How many successful blocks this action has had so far (Forced Awakening).");
        pred(ACTION, "attempted_block_by", BOOL, "The minion is the blocker or has attempted to block this action, whether "
                + "the attempt failed or not (Blessing of Chaos, LSJ 20080818).", req("minion", MINION));
        prop(ACTION, "card", CARD, "The action card (the ally of a recruit action: Lobotomy); none for a basic action.");
        pred(ACTION, "directed_at_marked", BOOL, "Directed at the same Methuselah, or the same set of Methuselahs, as the "
                + "action the card marked with mark_targets; the controller of the card's bearer is not part of the marked set "
                + "(Marked Path, LSJ 20100527).", req("card", CARD));
        pred(ACTION, "directed_at", BOOL, "Directed at the Methuselah or a card they control.", req("player", METHUSELAH));
        pred(ACTION, "blood_lost_by", INT, "The blood the minion lost to damage in this action's combats (Momentary Delay: \"this "
                + "vampire has lost 3 or more blood\").", req("minion", MINION));
        pred(ACTION, "combat_ended_by", BOOL, "The minion ended a combat of this action with an effect of its own, before the "
                + "press step (Momentary Delay: \"or ended combat before the press step\").", req("minion", MINION));
        pred(ACTION, "reactions_unplayable", BOOL, "The minion played a reaction card this action that the other could not "
                + "play, by its Disciplines, clan or other requirements (Shilmulo Deception: \"Not usable if the blocking minion "
                + "played any reaction cards that this vampire could not play\").", req("minion", MINION), req("other", MINION));
        pred(ACTION, "targets_clan", BOOL, "The action names a vampire of the clan among its targets (Saulot's Avenging Fist: "
                + "\"if that vampire is Tremere, this is a +1 stealth action\").", req("clan", CLAN));
        pred(ACTION, "block_decided", BOOL, "The Methuselah has declined to block the action or has a block attempt under way or made "
                + "(Netwar [aus]: the target declares first, LSJ 20100507).", req("player", METHUSELAH));

        prop(REFERENDUM, "passed", BOOL, "The referendum has passed.");
        prop(REFERENDUM, "auto_pass", BOOL, "The referendum passes automatically, with no polling (Vox Domini: \"not usable on "
                + "a referendum that is automatically passing\").");
        prop(REFERENDUM, "political", BOOL, "Called by a political action, not by a blood hunt (\"only usable during the polling "
                + "step of a political action\").");
        prop(REFERENDUM, "blood_hunt_on", VAMPIRE, "The diablerist a blood hunt is called on (The Hunt Club); unbound in a "
                + "political action's referendum.");
        prop(REFERENDUM, "margin", INT, "Votes for minus votes against.");
        prop(REFERENDUM, "card", CARD, "The political action card that called the referendum.");
        prop(REFERENDUM, "called_by_card", BOOL, "A political action card was played to call it (not a basic political "
                + "action or a blood hunt).");
        pred(REFERENDUM, "has_cast", BOOL, "The vampire has cast votes or ballots in it.", req("minion", MINION));

        pred(COMBAT, "involves", BOOL, "The minion is one of the two in the combat.", req("minion", MINION));
        pred(COMBAT, "played_named", INT, "How many cards of that name were played in this combat so far, by either "
                + "combatant (Groaning Corpse: \"X is the number of Groaning Corpses already played this combat\"); by: only "
                + "those that minion played this round (The Oath: \"a vampire gains blood from a Taste of Vitae\").",
                req("name", CARD_NAME), opt("by", MINION));
        pred(COMBAT, "damage_inflicted_by", INT, "The damage the minion's strikes inflicted this round, after prevention "
                + "(Disarm: \"successfully inflicted more damage\").", req("minion", MINION));
        pred(COMBAT, "inflicted_in_combat_by", INT, "The damage the minion's strikes inflicted in this combat so far, after "
                + "prevention, environmental damage aside (Transfusion [THN], ANK 20200517).", req("minion", MINION));
        pred(COMBAT, "damage_taken_by", INT, "The damage the minion took in this combat so far, after prevention (Transfusion "
                + "[THN]: \"successfully inflicted any damage on the opposing minion during that combat\").", req("minion", MINION));
        prop(CARD, "redirects", BOOL, "The card changes the target of a bleed (Terra Incognita: \"a card that would retarget a bleed\").");
        pred(COMBAT, "blood_lost_to_damage", INT, "The blood (life, for an ally) the minion lost to damage this round "
                + "(Taste of Vitae).", req("minion", MINION));
        pred(COMBAT, "opponent_of", MINION, "The other minion in the combat.", req("minion", MINION));
        pred(COMBAT, "stole_from", BOOL, "This round, the thief stole blood or life from the victim with a strike (The "
                + "Oath).", req("thief", MINION), req("victim", MINION));
        pred(COMBAT, "burned", BOOL, "The minion was burned in this combat: its opponent burned it (Soul Stealing [NEC], "
                + "LSJ 20090922).", req("minion", MINION));
        pred(COMBAT, "strike_of", STRIKE, "The minion's pending (declared) strike this round.", req("minion", MINION));
        prop(COMBAT, "round", INT, "Which round it is, 1 for the first.");
        prop(COMBAT, "queued", BOOL, "A combat is queued after this one (Psyche! [CEL]): no other can be (RTR 20020501), and no "
                + "\"would end\" replacement can be played after it (ANK 20191219).");
        prop(COMBAT, "pending_combat", BOOL, "A combat begun by an effect in this one waits for it to end (Blissful Agony [VAL]): no "
                + "other combat can be queued (LSJ 19971003), though the combat may still go on (Telepathic Tracking, RTR 20020501).");
        prop(COMBAT, "acting", MINION, "The acting minion of the action the combat is part of.");
        prop(COMBAT, "range", RANGE, "The range of the current round: close_range or long_range.");
        prop(COMBAT, "range_set", BOOL, "An effect has set the current round's range (G00127).");
        pred(COMBAT, "ready_at_end", BOOL, "The minion was ready as the combat ended, before what follows its end (Yawp "
                + "Court with Rötschreck: combat ends, then the acting vampire goes to torpor, LSJ 20080821).", req("minion", MINION));
        pred(COMBAT, "from_block_by", BOOL, "The combat began because the minion blocked: the combat of that block only, not a "
                + "later one (Psyche!, LSJ 20010814), and not when another minion entered combat in its place (Slave, ANK 20200115).",
                req("minion", MINION));
        pred(COMBAT, "from_bleed_against", BOOL, "The combat is part of a bleed action directed at that Methuselah (The Spawning "
                + "Pool: \"if a minion you control blocks a bleed against you\").", req("player", METHUSELAH));
        pred(COMBAT, "inflicting", INT, "The damage the minion's strike is inflicting on its opponent, as it resolves, before "
                + "prevention (Twisting the Knife: \"if this vampire inflicts 3 or more damage\").", req("minion", MINION));
        pred(COMBAT, "aim_of", INT, "The damage an aim played on the minion's strike adds (Target Vitals: 2), 0 with none: a "
                + "strike whose damage comes after combat adds it there (Riposte, ANK 20170111).", req("minion", MINION));
        prop(COMBAT, "from_directed_action", BOOL, "The combat is part of a directed action (Corpse Balloon).");
        pred(COMBAT, "from_action", BOOL, "The combat is part of an action of that kind (Shadow Body [OBT]: \"blocked while "
                + "performing a non-bleed non-political action\").", req("kind", ACTION_KIND));
        pred(COMBAT, "blocker_had", BOOL, "The card was on the blocker when it blocked (not equipped afterwards, LSJ 20021028).",
                req("card", CARD));

        prop(STRIKE, "ranged", BOOL, "The strike declared is a ranged strike (Abyssal Hunter).");
        pred(STRIKE, "requires_discipline", BOOL, "The strike declared comes from a card requiring the Discipline (Valerius "
                + "Maior: \"a strike that requires Thaumaturgy\").", req("discipline", DISCIPLINE));
        prop(STRIKE, "dodge", BOOL, "The strike declared is a dodge (Creep Show).");
        prop(STRIKE, "ends_combat", BOOL, "The strike declared is a combat-ends strike (Creep Show).");
        prop(STRIKE, "declared_aggravated", BOOL, "The strike as declared inflicts aggravated damage (before any change).");
        prop(STRIKE, "hand", BOOL, "A hand strike (Rulebook p. 30), the default strike or a card's: Violet Tremain's "
                + "\"with a hand strike\".");
        prop(STRIKE, "melee", BOOL, "The strike is made with a melee weapon (Twisting the Knife).");
        prop(STRIKE, "effective_at_range", BOOL, "The strike's damage is effective at the current range.");
        prop(STRIKE, "weapon", CARD, "The weapon the strike is made with (none for a hand strike or a strike card): ammo is "
                + "usable only on a gun's strike (`combat.strike_of(this).weapon.has_tag(#gun)`).");

        prop(DAMAGE, "target", MINION, "The minion that takes the damage.");
        prop(DAMAGE, "amount", INT, "How much damage it is.");
        prop(DAMAGE, "from_strike", BOOL, "Provenance: inflicted as a strike.");
        prop(DAMAGE, "initial", BOOL, "Inflicted by the round's initial strike, not an additional one (Superior Mettle [FOR]).");
        prop(DAMAGE, "aggravated", INT, "How much of the damage is aggravated.");
        pred(DAMAGE, "weapon_has", BOOL, "The strike was made with a weapon carrying the tag.", req("tag", TAG));

        prop(ACTION, "pool_lost", INT, "The pool the bleed's target lost (Alamut).");
        prop(REFERENDUM, "caller", MINION, "The vampire that called the referendum, if any.");
        pred(REFERENDUM, "voted_for", BOOL, "The Methuselah cast votes or ballots for it, through any source (their vampires, "
                + "the calling card, the Edge, a political action card): Bribes, Scorn of Adonis.", req("methuselah", METHUSELAH));
        pred(REFERENDUM, "voted_against", BOOL, "The Methuselah cast votes or ballots against it, through any source.",
                req("methuselah", METHUSELAH));
        pred(REFERENDUM, "cast_against", BOOL, "The vampire cast votes or ballots against it.", req("minion", MINION));
        pred(REFERENDUM, "cast_for", BOOL, "The vampire cast votes or ballots for it (Madrigal [MEL]).", req("minion", MINION));
        prop(METHUSELAH, "minion_count", INT, "Minions the Methuselah controls.");
        prop(METHUSELAH, "allies_and_retainers", INT, "Allies and retainers the Methuselah controls (War Ghoul).");
        pred(METHUSELAH, "vampires_with", INT, "Vampires the Methuselah controls with capacity at least min_capacity and at "
                + "most max_capacity, ready ones only if ready_only.", opt("min_capacity", INT), opt("max_capacity", INT),
                opt("ready_only", BOOL), opt("sect", SECT));
        prop(MINION, "strength", INT, "The minion's strength, with every modifier.");
        prop(MINION, "votes", INT, "The votes the vampire has now: its title's and those from cards (Island of Yiaros: \"a "
                + "prince gets +2 strength\").");
        prop(MINION, "bleed", INT, "The minion's current bleed amount, with the modifiers in effect now: its bleed as it would "
                + "attempt to bleed its prey (Justicar Retribution, RTR 19980623).");
        prop(MINION, "capacity_or_cost", INT, "A vampire's capacity, else the card's cost as paid (an ally's X as recruited, "
                + "ANK 20170716).");
        prop(MINION, "entered_ready_last_influence", BOOL, "The vampire entered its controller's ready region during their "
                + "last influence phase (not by merging, LSJ 20030519-2).");
        prop(CARD, "bearer", MINION, "The minion the card is on, if any.");
        prop(METHUSELAH, "bleeds_blocked", INT, "How many bleed actions of the Methuselah's minions have been blocked this "
                + "game (Dream World [PRE]: \"until a bleed action is blocked\", compared with the count as it was played).");
        pred(METHUSELAH, "controls_type", INT, "Cards of the type in play that the Methuselah controls (Can't Take it with "
                + "You: equipment, retainers).", req("type", CARD_TYPE));
        pred(METHUSELAH, "controls_tagged", INT, "Cards with the tag in play that the Methuselah controls (\"while you "
                + "control no locations\": Neserian).", req("tag", TAG));
        prop(METHUSELAH, "ousted", BOOL, "The Methuselah has been ousted.");
        prop(MINION, "can_diablerise", BOOL, "The vampire can commit diablerie: a vampire not under cannot_diablerise, not an "
                + "ally playing as a vampire (G00011): Amaranth.");
        prop(MINION, "intercept", INT, "The minion's intercept now, its cards and effects counted (Legwork: \"not usable by a "
                + "vampire with more than 0 intercept\").");
        prop(MINION, "black_hand", BOOL, "A Black Hand minion (Rulebook p. 41, a trait: the tag black_hand, or a card's "
                + "gains_black_hand while the vampire is Sabbat, LSJ 20070322).");
        prop(MINION, "seraph", BOOL, "A Seraph (the tag seraph, or a card's gains_seraph).");
        prop(MINION, "red_list", BOOL, "A Red List minion (Rulebook p. 41): the tag red_list on its card, or becomes_red_list, "
                + "and no not_red_list.");
        prop(MINION, "infernal", BOOL, "An infernal minion (Rulebook p. 41: the tag infernal on its card).");
        prop(MINION, "has_retainer", BOOL, "The minion has a retainer.");
        pred(ACTION, "made_anarch", BOOL, "The action made the vampire Anarch (CrimethInc.: \"an action ... making this vampire "
                + "Anarch\").", req("vampire", MINION));
        pred(ACTION, "requires_sect", BOOL, "The action requires a minion of the sect: its card does, or the card in play "
                + "that provides it (G00138); a baron's counts as an Anarch's (LSJ 20080603).", req("sect", SECT));
        prop(ACTION, "recruits_ally", BOOL, "The action card's mode has its minion recruit an ally (The Summoning [PRE]: "
                + "Jibade's +1 stealth when recruiting, LSJ 20091207).");
        prop(ACTION, "targets_imbued", BOOL, "The action names an imbued among its targets (Champion).");
        prop(ACTION, "brings_vampire", BOOL, "The action puts a vampire or ghoul in play or adds counters to an uncontrolled "
                + "vampire (Blood Cult Awareness Network): an action card that makes or moves a vampire or adds blood, or a recruit "
                + "of a ghoul.");
        prop(ACTION, "puts_vampire_in_play", BOOL, "The action card puts a vampire in play: it makes one (become_vampire) or "
                + "moves one to the ready region (Jibade el-Bahrawi).");
        prop(ACTION, "block_combat_cancelled", BOOL, "The block's combat is cancelled (a slave took it, Ghoul Escort): "
                + "the acting minion is no longer about to enter combat with the blocker (Obedience, ANK 20171212).");
        prop(ACTION, "enters_combat", BOOL, "The action is one to enter combat: the action card's effect, or the effect of an "
                + "action given by the card in play, enters combat (Lithrac).");
        pred(MINION, "put_in_play_since_turn_of", BOOL, "The minion entered the ready region from outside play since that "
                + "Methuselah's last turn (Toy Chest Test).", req("methuselah", METHUSELAH));
        prop(CARD, "city", STRING, "A city set on the card (set_city), else the city of the title the minion claims (a prince's or "
                + "baron's, printed or from a card); null if none.");
        prop(MINION, "any_circle", BOOL, "The vampire counts as a member of any circle (Angelo), so it chooses one where a "
                + "card needs a circle (Unwholesome Bond [SAN], ANK 20211113).");
        prop(MINION, "gehenna_immune", BOOL, "Gehenna events do not affect it (Karen Suadela, `immune_to_gehenna`): a Gehenna "
                + "event's trigger leaves it out (Veil of Darkness).");
        prop(MINION, "as_any_clan", BOOL, "Its controller may play cards as if it were of any clan and sect (Mata Hari), so a "
                + "card choosing a vampire of a clan as it is played may choose it (LSJ 20070708).");
        pred(MINION, "enslaved_to", BOOL, "The Gargoyle is a slave of the clan (its text: \"Tremere slave\", \"Tremere "
                + "antitribu slave\"), not freed (Potio Martyrium: \"a Gargoyle enslaved to this vampire's clan\").", req("clan", CLAN));
        prop(MINION, "freed", BOOL, "The slave was freed (free_slave, Virstania): it is no longer a slave.");
        prop(MINION, "successful_recruits_this_turn", INT, "The successful recruit ally actions the minion has taken this turn, "
                + "this one included once its ally is in play (Nocturn: \"their first successful recruit ally action this turn\").");
        prop(MINION, "recruited_this_turn", BOOL, "The minion has taken a recruit ally action this turn (Marlena: \"only 1 "
                + "recruit ally action each turn\").");
        prop(CARD, "discarded_this_phase", BOOL, "The card was discarded as a discard phase action in this turn's discard "
                + "phase and is still in the ash heap (Rachel Brandywine).");

        // Anarchs
        standing("steal_bonus", "When the minion steals blood with a strike from a card requiring the discipline, it steals that "
                + "much more (Ardan Lane); ranged_only: with ranged strikes only (The Dracon).", req("minion", MINION), req("amount", INT),
                opt("discipline", DISCIPLINE), opt("ranged_only", BOOL));
        standing("cannot_rescue", "The vampire cannot rescue other vampires from torpor (Boss Callihan).", req("minion", MINION));
        standing("combat_cards_replaced_at_unlock", "Combat cards the minion plays are not replaced until its controller's next "
                + "unlock phase (Nedal, The Careless).", req("minion", MINION));
        standing("hold_cost", "The cards with the name of a card stored on this card cost its controller's vampires 1 more blood "
                + "(Chiram's Hold, Cold Amber's Hold, Elder Michaelis's Hold, Regarhagan's Hold).", req("card", CARD));
        standing("not_mortal", "The ally is not mortal (Ghouled: \"considered a ghoul and not a mortal\").", req("minion", MINION));
        standing("gambit", "If the Methuselah is ousted, the predator gains 1 more victory point; at the end of the game, if not "
                + "ousted, the Methuselah gains 1 victory point (Gambit Accepted).", req("player", METHUSELAH));
        standing("hunt_only", "The minion can take no action but hunting (Nosferatu Bestial).", req("minion", MINION));
        modifier("must_strike_with", "Each strike the minion makes at close range must be with that weapon if it can be (Sword of "
                + "Troile).", req("minion", MINION), req("weapon", CARD));
        standing("equip_stealth", "The action to equip with this card is at +X stealth (Unlicensed Taxicab).", req("card", CARD),
                req("amount", INT));
        modifier("hunt_stealth", "Every vampire's hunt actions are at +X stealth (Sunset Strip, Hollywood).", req("amount", INT));
        effect("change_votes", "In a referendum, the votes and ballots of the vampire go the way its user chooses, cast already "
                + "or not (Michael Luther); cast_only: only votes and ballots it has cast (Distant Friend [dom][pre], where the "
                + "superior version forces it to cast them).", req("vampire", MINION), opt("cast_only", BOOL));
        effect("lose_victory_point", "The Methuselah loses 1 victory point (Gambit Accepted).", req("player", METHUSELAH));
        effect("merge_from_crypt", "Search the controller's crypt for the other version of the vampire (advanced or base) and merge "
                + "it with the vampire (Gift of Experience; Rulebook p. 36); anywhere: the uncontrolled region and the ash heap "
                + "too (Epiphany).", req("vampire", MINION), opt("anywhere", BOOL));
        effect("crypt_showdown", "Each Methuselah reveals the top card of their crypt: a tie for the highest or the lowest cost "
                + "and every Methuselah burns 1 pool, else the highest steals that much pool from the lowest; every crypt is "
                + "shuffled afterward (Petra Resonance).", req("amount", INT));
        query("empty_crypts", INT, "How many Methuselahs still in the game have an empty crypt (Petra Resonance).");
        query("whose_turn", METHUSELAH, "The Methuselah whose turn it is (Insurance Scam: \"during your turn\").");
        query("equip_action_with", BOOL, "An equip action with that card is under way, not an equipping by an effect "
                + "(Baseball Bat: \"if the action to equip with the Baseball Bat is successful\"; Concealed Weapon's doesn't count, "
                + "LSJ 20080702-2).", req("card", CARD));
        query("acting_minion", MINION, "The acting minion of the action under way (bound only during an action).");
        prop(MINION, "advanced", BOOL, "The vampire's card is an advanced vampire (Epiphany: \"requires an unmerged base vampire\").");
        prop(MINION, "merged", BOOL, "The advanced vampire is merged with its base version (Rulebook p. 36): its [MERGED] text "
                + "applies.");
        pred(ACTION, "pool_burned_by", INT, "Pool the Methuselah burned or paid during this action, by any effect, a bleed or "
                + "a referendum's terms (Věnceslava, The Implacable).", req("methuselah", METHUSELAH));
        pred(ACTION, "vp_gained_by", BOOL, "The Methuselah gained a victory point during this action (Edge of the World).",
                req("player", METHUSELAH));
        pred(ACTION, "targets_location_of", BOOL, "The action targets a location the Methuselah controls (General Perfidio D\u00edos).",
                req("player", METHUSELAH));
        pred(CARD, "can_borrow_strike", BOOL, "The minion's controller holds a card with a borrowable_strike for it.",
                req("discipline", DISCIPLINE));
        pred(CARD, "borrowable_strike", BOOL, "The card has a non-ranged strike in a mode requiring the Discipline that the "
                + "minion can play (Blood of the Cobra [QUI]).", req("minion", MINION), req("discipline", DISCIPLINE));
        pred(CARD, "holds_copy_of", BOOL, "A card stored on this card has the name of that card (the Holds).", req("card", CARD));
        prop(CARD, "last_bearer", MINION, "The minion the card was last on (Eye of Hazimel: \"if this equipment is burned\").");
        pred(MINION, "has_equipment_tagged", BOOL, "The minion has an equipment card with the tag (Car Bomb: a vehicle).",
                req("tag", TAG));
        pred(MINION, "may_steal_tagged", BOOL, "The other minion has an equipment card with the tag that this minion may have "
                + "(Fast Hands: no strike to steal a weapon that Helen Fairchild, who cannot have equipment, could not take).",
                req("from", MINION), req("tag", TAG));
        prop(METHUSELAH, "ready_minions", INT, "Ready minions the Methuselah controls (Shahid).");
        prop(METHUSELAH, "ready_unlocked_minions", INT, "Ready unlocked minions the Methuselah controls (Codex of the Edenic "
                + "Groundskeepers).");
        prop(METHUSELAH, "locked_minions", INT, "Locked minions the Methuselah controls, ready or in torpor (Elen Kamjian).");
        prop(METHUSELAH, "ready_imbued", INT, "Ready imbued the Methuselah controls (\"Requires a ready imbued\").");
        prop(METHUSELAH, "imbued_in_play", INT, "1 if any Methuselah controls a ready imbued, else 0 (Blood Cult Awareness Network: "
                + "\"requires a ready imbued in play\"); the same for every Methuselah.");
        prop(METHUSELAH, "ready_clans", INT, "The number of clans the Methuselah's ready vampires belong to (Diversity).");
        prop(METHUSELAH, "actions_this_turn", INT, "Actions the Methuselah's minions announced this turn (Loner).");
        pred(METHUSELAH, "hunted_since_turn_of", BOOL, "A vampire the Methuselah controls hunted successfully since that "
                + "Methuselah's last turn (Songs of the Distant Vitae [QUI]).", req("player", METHUSELAH));
        pred(METHUSELAH, "vampires_with_counters", INT, "The Methuselah's vampires with counters of that kind (The Path of "
                + "Lilith).", req("kind", COUNTERS));
        pred(MINION, "has_named", BOOL, "A card of that name is on the minion (Aura of Invincibility: only one).",
                req("name", CARD_NAME));
        pred(CARD, "marked_by_named", BOOL, "A card of that name in play refers to the card (mark): \"a location can have "
                + "only one Haunt\".", req("name", CARD_NAME));
        pred(MINION, "used_shared_this_turn", BOOL, "The minion has used a card of that shared limit this turn (\"A vampire can "
                + "gain blood from only one hunting ground card each turn\": limit 1 per turn per minion shared hunting_ground).",
                req("tag", TAG));
        pred(MINION, "has_tagged", BOOL, "A card with the tag is on the minion (an archetype).", req("tag", TAG));
        prop(MINION, "succeeded_this_turn", BOOL, "The minion took a successful action this turn (Loner).");
        prop(MINION, "actions_this_turn", INT, "Actions the minion announced this turn (Loner).");
        prop(MINION, "combat_opponent", MINION, "The minion's opponent in the current combat (The Path of Lilith).");
        prop(COMBAT, "previous_range", RANGE, "The range of the previous round (Seren Sukardi).");
        pred(COMBAT, "minion_of", MINION, "The combatant the Methuselah controls (The Diamond Thunderbolt).",
                req("player", METHUSELAH));
        pred(REFERENDUM, "declares_title", BOOL, "The referendum gives that title if it passes (a Praxis Seizure declares a "
                + "prince: Jezebelle).", req("title", TITLE));
        prop(CARD, "puts_itself_in_play", BOOL, "The card's effect puts it in play, where it may act on a vampire later (Form of "
                + "Corruption: Resilient Mind is played as it is, LSJ 20031223).");
        prop(MINION, "has_card_requiring_discipline", BOOL, "A card requiring a Discipline is on the minion (Aniel).");
        prop(CARD, "requires_any_discipline", BOOL, "The card requires a Discipline, any (Veil of Darkness).");
        prop(CARD, "in_uncontrolled", BOOL, "The card is in an uncontrolled region.");
        prop(CARD, "burned_from_play", BOOL, "The card is in an ash heap, burned from play (a controlled region or a card "
                + "in play), not from an uncontrolled region or a contest (Blessed Resilience, ANK 20210813).");
        prop(CARD, "face_down", BOOL, "The card is turned face down, out of play, by a face_down modifier.");
        prop(CARD, "was_placeholder", BOOL, "The card is in an ash heap, burned while it stood for something else (Khazar's "
                + "Diary's wraith): no ally for Pressing Flesh (LSJ 20100325-2).");
        prop(CARD, "from_uncontrolled", BOOL, "The card last entered play from an uncontrolled region (\"when you put a vampire in "
                + "play from your uncontrolled region\": Jack Drake, Twilight Camp).");
        prop(CARD, "targetable", BOOL, "The current action may target the minion (Secure Haven, Veneficti): an action that "
                + "acts on several has no effect on the ones it cannot target (Jaroslav Pascek, RTR 20080808).");
        prop(CARD, "crypt_capacity", INT, "A crypt card's capacity, wherever it is (its printed one; Bear-Baiting: \"compare the "
                + "costs of the top cards of your crypt\").");
        prop(MINION, "was_contested", BOOL, "The minion has been contested since it entered play (Toy Chest Test).");
        prop(COMBAT, "additional", BOOL, "The strikes being chosen are additional strikes (Stutter-Step [CEL]: \"not usable as "
                + "an additional strike\").");
        pred(ACTION, "card_requires", BOOL, "The action card, or the card in play giving the action, requires the "
                + "Discipline (\"actions requiring Necromancy\"); a basic action requires none.", req("discipline", DISCIPLINE));
        pred(ACTION, "modifier_requiring", BOOL, "A vampire played an action modifier card requiring the Discipline in this "
                + "action (Phased Motion Detector).", req("discipline", DISCIPLINE));
        pred(ACTION, "disciplines_used_by", INT, "How many Disciplines the minion used to play cards during this action, the "
                + "cancelled ones included (Dabbler, ANK 20220411).", req("minion", MINION));
        prop(CARD, "linked", METHUSELAH, "The Methuselah the card refers to (link).");
        prop(CARD, "marked_player", METHUSELAH, "The Methuselah the card refers to (mark_player).");
        prop(CARD, "marked", MINION, "The minion the card refers to (mark).");
        prop(CARD, "marked_card", CARD, "The card the card refers to (mark), a minion or not.");
        prop(METHUSELAH, "victory_points", INT, "The Methuselah's whole victory points.");
        pred(MINION, "copies_on", INT, "Copies of the card (by name) on the minion.", req("card", CARD));
        prop(CARD, "first_copy", BOOL, "The earliest of the copies of this card its controller has in play: \"you can burn "
                + "only 1 pool each turn with Army of Rats cards\" is the first copy's trigger alone.");
        pred(ALLOCATION, "of_card", INT, "Points allocated to a location or equipment (allocate(..., locations_equipment: "
                + "true): Revolutionary Council).", req("card", CARD));
        pred(ALLOCATION, "of", INT, "Points allocated to the Methuselah.", req("player", METHUSELAH));
    }

    // ---- timings ------------------------------------------------------------------------------------------------

    private static void timing(String name, Timing.Kind kind, String doc, Map<String, Type> bindings, Param... params) {
        TIMINGS.put(name, new Timing(name, kind, List.of(params), Collections.unmodifiableMap(new LinkedHashMap<>(bindings)), doc));
    }

    private static void initTimings() {
        Map<String, Type> act = Map.of("action", ACTION);
        timing("any_time", Timing.Kind.WINDOW, "No timing given: whenever the controller has the impulse, in any phase, "
                + "action or combat, but never in an \"as played\" window (docs/design.md, Effects with no timing).", Map.of());
        timing("as_played", Timing.Kind.WINDOW, "As a card is played: only cancels and wakes (docs/design.md, \"As played\" "
                + "window).", Map.of("played", CARD));
        timing("paying_cost", Timing.Kind.WINDOW, "As a card's cost is paid (cost reductions: The Shard).", Map.of("played", CARD));
        timing("card_resolved", Timing.Kind.EVENT, "A card's effect has resolved (Deal with the Devil: \"Do not replace this "
                + "card until after you discard your hand\", replace until card_resolved).", Map.of("played", CARD));
        timing("card_played", Timing.Kind.EVENT, "A card has been played (after its as-played window): \"after another "
                + "Gehenna event is played\".", Map.of("played", CARD));
        timing("replacing", Timing.Kind.EVENT, "The Methuselah (default: you) would draw to replace a card; with instead() a "
                + "trigger replaces the draw (Visit from the Capuchin).", Map.of("replaced", CARD), opt("player", METHUSELAH));
        timing("card_locks", Timing.Kind.EVENT, "A card or minion becomes locked.", Map.of("locked", CARD));
        timing("card_unlocks", Timing.Kind.EVENT, "A locked card or minion unlocks, by any effect (Vampiric Disease: \"each "
                + "time a vampire ... unlocks\", ANK 20221210-2); an unlocked one unlocking does not (ANK 20170227).",
                Map.of("unlocked", CARD));
        timing("turn_begins", Timing.Kind.EVENT, "A Methuselah's turn begins, before the unlock phase (default: yours; any: "
                + "every Methuselah's). Binds turn_player.", Map.of("turn_player", METHUSELAH), opt("player", METHUSELAH),
                opt("any", BOOL));
        timing("turn_ends", Timing.Kind.EVENT, "A Methuselah's turn ends, after the discard phase (default: yours; any: every "
                + "Methuselah's: Carrion Coffin). Binds turn_player.", Map.of("turn_player", METHUSELAH), opt("player", METHUSELAH),
                opt("any", BOOL));
        timing("damage_dealt", Timing.Kind.EVENT, "A strike of the opposing minion deals damage to a minion in combat, before "
                + "prevention (Improvised Flamethrower: \"inflicts any damage on this minion at long range (even if it is "
                + "prevented)\"): the minion, the amount, whether the round is at long range and whether any of it is aggravated.",
                ordered("minion", MINION, "amount", INT, "long_range", BOOL, "aggravated", BOOL, "combat", COMBAT));
        timing("damage_inflicted", Timing.Kind.EVENT, "Damage was successfully inflicted on a minion in combat, after "
                + "prevention, at the mend step (Masochism): the minion and the amount.", ordered("minion", MINION, "amount", INT));
        timing("weapon_inflicted", Timing.Kind.EVENT, "A strike made with a weapon has inflicted damage, after prevention, at "
                + "the mend step (Wooden Stake): the weapon and the minion it damaged.",
                ordered("weapon", CARD, "victim", MINION, "combat", COMBAT));
        timing("range_determined", Timing.Kind.EVENT, "The range of a round is determined, before strikes are chosen "
                + "(Vampiric Disease, ANK 20210422).", Map.of("combat", COMBAT));
        timing("enters_play", Timing.Kind.WINDOW_AND_EVENT, "As the card enters play (default: this card): as a window, the "
                + "\"as enters play\" step of the entering-play pipeline, before the contest check (docs/design.md, Unique "
                + "cards and contests); as an event, once it is in play (any: every card entering play, bound as entering: Giovanni Acceptance's \"as any "
                + "Giovanni enters play\").", Map.of("entering", CARD), opt("card", CARD), opt("any", BOOL));
        timing("leaves_play", Timing.Kind.EVENT, "The card (default: this card) leaves play: burned, removed, contested or its "
                + "controller ousted.", Map.of(), opt("card", CARD));
        timing("block_failed", Timing.Kind.EVENT, "A block attempt failed (Rigby: \"if Rigby attempts to block ... and "
                + "fails\").", ordered("action", ACTION, "blocker", MINION));
        timing("block_attempted", Timing.Kind.WINDOW, "A minion has declared a block attempt (state B, Rulebook p. 26).",
                ordered("action", ACTION, "blocker", MINION));
        timing("action_resolving", Timing.Kind.EVENT, "The action begins to resolve, successful or blocked: after the last "
                + "reactions, before its effects, or before the block's lock and combat (\"before action resolution\": "
                + "Forced Awakening, LSJ 19990421). Only for an `on` inside the action's own effects.", act);
        timing("action_resolved", Timing.Kind.EVENT, "The action has resolved (\"after action resolution, if the action was "
                + "successful\").", act);
        timing("state_check", Timing.Kind.EVENT, "A check of the table's state, made at the next step boundary after "
                + "anything happened (an event raised, a lasting effect made): for \"burn this card if ...\" "
                + "(Maleficia: `on state_check if not bearer.infernal { burn(self) }`). It fires again while its condition "
                + "holds, so its body must end the condition.", Map.of());
        timing("action_taken", Timing.Kind.EVENT, "A minion has announced an action, before anything is played in it (Malkavian "
                + "Derangement: Alternate Personality's \"each time the Malkavian takes an action\"; Triole's Revenge's \"hunts "
                + "while at full capacity\").", act);
        timing("successful_hunt", Timing.Kind.EVENT, "A vampire has successfully hunted.", act);
        timing("diablerie", Timing.Kind.EVENT, "A vampire has committed diablerie.", ordered("diablerist", VAMPIRE, "victim", VAMPIRE));
        timing("leaves_torpor", Timing.Kind.EVENT, "A vampire moves from torpor to the ready region (any way).",
                Map.of("vampire", VAMPIRE));
        timing("goes_to_torpor", Timing.Kind.EVENT, "A vampire goes to torpor.", Map.of("vampire", VAMPIRE));
        timing("awarded", Timing.Kind.EVENT, "This trophy is placed on a vampire (Rulebook p. 41: awarded for burning a Red "
                + "List minion); binds the vampire as minion.", Map.of("minion", MINION));
        timing("bearer_burned", Timing.Kind.EVENT, "The minion this card is on is burned (not removed from the game). The card "
                + "is not burned with it: it is kept aside, in play, until this trigger has run, which must then put it "
                + "somewhere (Soul Gem of Etrius).", Map.of("minion", MINION));
        timing("blood_reduced_to_zero", Timing.Kind.EVENT, "A vampire in combat has lost its last blood, from any source, "
                + "checked at the step boundaries of the combat and as it ends; not one that entered combat with none (Anathema, "
                + "RTR 19980623). opponent: the opposing minion.", ordered("minion", MINION, "opponent", MINION));
        timing("burned_in_combat", Timing.Kind.EVENT, "A minion is burned during combat.", ordered("minion", MINION, "combat", COMBAT));
        timing("during_action", Timing.Kind.WINDOW, "Any time during an action (action modifiers, reactions).", act);
        timing("after_combat", Timing.Kind.WINDOW, "After the combat resulting from a block, before the action ends or "
                + "continues (Cats' Guidance [ani], Shadow Boxing [OBF][POT]): the acting minion's action modifiers, the "
                + "others' reactions, under sequencing; combat is the combat just ended.", new java.util.TreeMap<>(Map.of("action", ACTION, "combat", COMBAT)));
        timing("action_announced", Timing.Kind.WINDOW, "As the action is announced.", act);
        timing("blocks_declined", Timing.Kind.WINDOW, "State C of the action: blocks declined by all (Rulebook p. 26).", act);
        timing("blocked_before_resolution", Timing.Kind.WINDOW_AND_EVENT, "The action is blocked, before block resolution.",
                ordered("action", ACTION, "blocker", MINION));
        timing("before_referendum", Timing.Kind.WINDOW, "A political action is successful, before its referendum (Yawp "
                + "Court); if the acting vampire is not ready after it, there is no referendum.", Map.of("action", ACTION));
        timing("polling", Timing.Kind.WINDOW, "The polling step of a referendum.", ordered("action", ACTION, "referendum", REFERENDUM));
        timing("after_resolution", Timing.Kind.WINDOW, "After resolution of the action.", ordered("action", ACTION, "referendum", REFERENDUM));
        timing("combat", Timing.Kind.WINDOW, "During combat: a combat card with it is usable at any time in combat, in every step but those for maneuvers, presses and additional strikes (Apparition, LSJ 20010315).", ordered("combat", COMBAT, "opponent", MINION));
        timing("strike_declared", Timing.Kind.WINDOW, "After a strike is declared, before strike resolution.", Map.of("combat", COMBAT));
        timing("before_range", Timing.Kind.WINDOW, "Before range is determined (Rulebook p. 29, step 1): sequencing as in "
                + "combat, the acting minion first. It opens after the range-setting effects that hold for the round already "
                + "applied (docs/design.md, Setting the range).", Map.of("combat", COMBAT));
        timing("press", Timing.Kind.WINDOW, "The press step of a round (Rulebook p. 32), for abilities: Marty Lechtansi's "
                + "press \"can only be used during the press step\" (PIB 20150121).", Map.of("combat", COMBAT));
        timing("maneuver", Timing.Kind.WINDOW, "When maneuvers can be played (the range step).", Map.of("combat", COMBAT));
        timing("damage_prevention", Timing.Kind.WINDOW, "Damage resolution, prevent step (Rulebook p. 31).",
                ordered("damage", DAMAGE, "combat", COMBAT));
        for (String phase : List.of("unlock_phase", "master_phase", "minion_phase", "influence_phase", "discard_phase")) {
            timing(phase, Timing.Kind.WINDOW_AND_EVENT, "A Methuselah's phase (default: yours; any: every Methuselah's, "
                    + "\"during each Methuselah's unlock phase\"); as an event, its start. Binds turn_player, whose phase it "
                    + "is.", Map.of("turn_player", METHUSELAH), opt("player", METHUSELAH), opt("any", BOOL));
        }
        timing("master_phase_ends", Timing.Kind.EVENT, "A Methuselah's master phase has ended, after every Methuselah "
                + "was done with it (default: yours; any: every Methuselah's): \"at the end of the master phase\" (Pere "
                + "Lachaise). Binds turn_player.", Map.of("turn_player", METHUSELAH), opt("player", METHUSELAH), opt("any", BOOL));
        timing("influence_phase_ends", Timing.Kind.EVENT, "A Methuselah's influence phase has ended, after every Methuselah "
                + "was done with it (default: yours): \"burn this card during your influence phase\" (Choir, so that Hanging "
                + "Fermata comes first; ENGINE-CONV-037). Binds turn_player.", Map.of("turn_player", METHUSELAH),
                opt("player", METHUSELAH), opt("any", BOOL));
        timing("discard_phase_ends", Timing.Kind.EVENT, "A Methuselah's discard phase has ended (default: yours). Binds turn_player.",
                Map.of("turn_player", METHUSELAH), opt("player", METHUSELAH), opt("any", BOOL));
        timing("minion_phase_ends", Timing.Kind.EVENT, "A Methuselah's minion phase has ended (default: yours; any: every "
                + "Methuselah's). Binds turn_player.", Map.of("turn_player", METHUSELAH), opt("player", METHUSELAH), opt("any", BOOL));
        timing("referendum_resolved", Timing.Kind.EVENT, "The referendum's results are tallied (\"once results are tallied\": "
                + "Hartmut Stover).", ordered("action", ACTION, "referendum", REFERENDUM));
        timing("unlock_phase_ends", Timing.Kind.EVENT, "A Methuselah's unlock phase has ended (default: yours; any: every "
                + "Methuselah's): \"by the end of the unlock phase\" (Anarch Revolt, LSJ 20080106). Binds turn_player.",
                Map.of("turn_player", METHUSELAH), opt("player", METHUSELAH), opt("any", BOOL));
        timing("edge_burned_for_vote", Timing.Kind.EVENT, "A Methuselah burns the Edge for a vote in a referendum (Melissa "
                + "Barton).", Map.of("player", METHUSELAH));
        timing("methuselah_ousted", Timing.Kind.EVENT, "A Methuselah has been ousted (Absimiliard's Army). player: in \"replace "
                + "until\", only that Methuselah's ousting (The Rising: \"until your prey is ousted\").",
                Map.of("ousted", METHUSELAH), opt("player", METHUSELAH));
        timing("titled_to_torpor", Timing.Kind.EVENT, "A titled vampire goes to torpor (The New Inquisition).",
                Map.of("vampire", VAMPIRE));
        timing("becomes_anarch", Timing.Kind.EVENT, "A vampire becomes Anarch: by the action to become Anarch, or an "
                + "effect that sets its sect (Hackerspace).", Map.of("vampire", VAMPIRE));
        timing("employed_by_effect", Timing.Kind.EVENT, "A minion recruits an ally or employs a retainer other than by an "
                + "action (Pack Alpha, Piper): the minion and the card (Baba Yaga, PIB 20150105-2).",
                ordered("minion", MINION, "card", CARD));
        timing("becomes_liaison", Timing.Kind.EVENT, "A vampire becomes a liaison (Rise of the Nephtali).",
                Map.of("vampire", VAMPIRE));
        timing("pool_lost", Timing.Kind.EVENT, "A Methuselah loses pool, burned or paid (Conniver, Poison Pill).",
                ordered("loser", METHUSELAH, "amount", INT, "turn_player", METHUSELAH));
        timing("titled_leaves_ready", Timing.Kind.WINDOW, "A ready titled vampire has just been burned or sent to torpor: "
                + "out-of-turn master cards of the other Methuselahs (Leadership Vacuum).", Map.of("leaving", MINION));
        timing("equipped_from_hand", Timing.Kind.EVENT, "A minion is equipped with an equipment card from a hand other than by an "
                + "equip action of its own (Concealed Weapon), at no reduced price (Topaz, PIB 20150105-2).",
                ordered("equipper", CARD, "equipment", CARD));
        timing("card_drawn", Timing.Kind.EVENT, "A Methuselah draws a card from their library (Blackhorse Tanner).",
                ordered("drawer", METHUSELAH, "drawn", CARD));
        timing("infernal_unlock_paid", Timing.Kind.EVENT, "A Methuselah burned 1 pool to unlock an infernal minion in their unlock "
                + "phase (Rulebook p. 41; Ruins of Charizel).", Map.of("payer", METHUSELAH));
        timing("pool_gained", Timing.Kind.EVENT, "A Methuselah gains pool, from any effect (The Realm of the Black Sun).",
                Map.of("gainer", METHUSELAH));
        timing("edge_lost", Timing.Kind.EVENT, "A Methuselah lost the Edge: another gained it, or it was burned (Sennadurek); "
                + "raised at the next step boundary.", Map.of("loser", METHUSELAH));
        timing("edge_gained", Timing.Kind.EVENT, "A Methuselah gains the Edge anew (from another or the central area).",
                Map.of("gainer", METHUSELAH));
        timing("being_ousted", Timing.Kind.WINDOW, "A Methuselah is about to be ousted (docs/design.md, Boons and ousting): "
                + "out-of-turn cards that keep them in the game (Life Boon).", Map.of("ousted", METHUSELAH));
        timing("blocked", Timing.Kind.EVENT, "A block attempt succeeded.", ordered("action", ACTION, "blocker", MINION));
        timing("combat_begins", Timing.Kind.EVENT, "A combat has begun, before range is determined in its first round.", Map.of("combat", COMBAT));
        timing("combat_ends", Timing.Kind.EVENT, "A combat has ended.", Map.of("combat", COMBAT));
        timing("round_ends", Timing.Kind.WINDOW_AND_EVENT, "The end of a round of combat, after damage resolution (Taste of "
                + "Vitae, Disarm), before presses; as an event, raised as it begins (Violet Tremain).", Map.of("combat", COMBAT));
        timing("influenced", Timing.Kind.WINDOW, "Right after you move a vampire from your uncontrolled region to your ready "
                + "region in your influence phase (Proxy Kissed), for out-of-turn master cards tagged any_turn. Binds vampire.",
                Map.of("vampire", VAMPIRE));
        timing("blood_would_gain", Timing.Kind.WINDOW, "During an action, a vampire would gain blood: from a hunt, a diablerie, "
                + "a steal, or any card's effect, outside combat, before the gain (ENGINE-CONV-042). Every Methuselah in sequencing order may play a card "
                + "that replaces the gain (Final Loosening [aus]: \"Only usable if the acting vampire would gain 1 or more blood. "
                + "Instead, ...\"), the acting one action modifiers, the others reactions; abilities too (Azrael). Binds "
                + "gainer and gained (the blood it would gain), and the action.", ordered("gainer", VAMPIRE, "gained", INT, "action", ACTION));
        timing("would_burn", Timing.Kind.WINDOW, "A controlled vampire would be burned: by aggravated damage in combat, or "
                + "by a diablerie, before the diablerist takes its blood (Reform Body); its controller may play cards. Binds "
                + "vampire. Not for a blood hunt (LSJ 20010814-4).", Map.of("vampire", VAMPIRE));
        timing("strike_damage", Timing.Kind.WINDOW, "As the strikes' damage is resolved, before prevention, alternating from the "
                + "acting minion (Twisting the Knife: \"only usable as damage from a hand or melee weapon strike is resolved\").",
                Map.of("combat", COMBAT));
        timing("blood_gained", Timing.Kind.WINDOW, "Any time cards of the card's type are played in combat (but the "
                + "maneuver, press and additional strike steps) or in an action, after its resolution and a diablerie "
                + "included: the condition says whose blood gain it answers (Slake the Thirst).", Map.of());
        timing("strike_resolved", Timing.Kind.WINDOW, "After a pair of strikes has resolved and its damage been inflicted, "
                + "before any additional strike and the press step (Shoulder Drop, ANK 20171225).", Map.of("combat", COMBAT));
        timing("after_strikes", Timing.Kind.WINDOW, "After both combatants have chosen their strikes, before they resolve "
                + "(Island of Yiaros: \"usable after both combatants have chosen their strike\"); cards with no timing of "
                + "their own in combat are played here too.", Map.of("combat", COMBAT));
        timing("before_strikes", Timing.Kind.WINDOW, "After range is determined, before strikes are chosen (Immortal "
                + "Grapple).", Map.of("combat", COMBAT));
        timing("torpor_replacement", Timing.Kind.WINDOW, "A vampire is about to go to torpor at the mend step: cards that do "
                + "something instead (Decapitate [POT]: burned, so it doesn't go).", ordered("vampire", VAMPIRE, "combat", COMBAT));
        timing("before_votes_cast", Timing.Kind.WINDOW, "The polling step, before any vote or ballot is cast (Rulebook p. 28: "
                + "cards usable \"before votes and ballots are cast\"; Closed Session).", ordered("action", ACTION, "referendum", REFERENDUM));
        timing("card_moved", Timing.Kind.EVENT, "A card on a minion was moved onto another card, in play all along (Journal "
                + "of Hrorsh: \"burn these counters if this card is moved\"; equipment taken or stolen).",
                Map.of("card", CARD));
        timing("card_burned", Timing.Kind.EVENT, "A card in play was burned by a minion: its opponent in combat, the minion "
                + "whose card or ability burned it, or the acting minion of a directed action (Aye: \"if this Laibon burns a "
                + "minion, equipment, or location in play\"). Not raised for the cards burned along with it. was_ready: the card "
                + "was a ready minion (Code of Samiel: \"burns a ready vampire\").",
                ordered("card", CARD, "burner", MINION, "was_ready", BOOL));
        timing("retainer_burned", Timing.Kind.EVENT, "A retainer employed by a minion was burned (Cursed Abattoir: \"a zombie "
                + "(ally or retainer) you control\"); former_controller: who controlled its employer.",
                ordered("retainer", CARD, "former_controller", METHUSELAH));
        timing("referendum_cancelled", Timing.Kind.EVENT, "A referendum was cancelled (Johannes Castelein: \"a referendum he "
                + "calls is canceled\"); caller: the vampire that called it; canceller: the Methuselah whose effect cancelled it.",
                ordered("caller", MINION, "canceller", METHUSELAH));
        timing("minion_burned", Timing.Kind.EVENT, "A minion was burned from play (Tension in the Ranks). was_ready: it was "
                + "in the ready region; former_controller: who controlled it.",
                ordered("minion", MINION, "was_ready", BOOL, "former_controller", METHUSELAH));
        timing("minion_removed", Timing.Kind.EVENT, "A minion in play was removed from the game as its Methuselah was "
                + "ousted (The Black Throne, ANK 20180129-2); the cards it had are read with had_tagged.",
                ordered("minion", MINION, "was_ready", BOOL));
        timing("successful_bleed", Timing.Kind.EVENT, "A bleed was successful, for 1 or more.", act);
        timing("bleed_would_succeed", Timing.Kind.WINDOW, "A bleed would be successful (for 1 or more): after action "
                + "modifiers, once the other Methuselahs have declined to block and to play reactions, for the acting "
                + "Methuselah (Spying Mission [OBF], FAQ p. 50); nothing else is played until the action resolves "
                + "(LSJ 19980105).", act);
        timing("bleed_about_to_succeed", Timing.Kind.EVENT, "The bleed is about to be successful, just before it resolves: "
                + "triggers here may still change its amount (Spying Mission's +2).", act);
        timing("blood_hunt_burns", Timing.Kind.WINDOW, "A blood hunt referendum has passed and would burn the vampire (Lay "
                + "Low): played instead of the burn, by the vampire's controller; the other Methuselahs then play out-of-turn master cards "
                + "there (Absolution of the Diabolist).", Map.of("vampire", VAMPIRE));
        timing("combat_would_end", Timing.Kind.WINDOW, "Combat would end at the end of a round with both combatants "
                + "still ready (no press to continue): cards that start a new round instead (Telepathic Tracking [AUS], group "
                + "G00142), alternating from the acting minion.", Map.of("combat", COMBAT));
        timing("strike_chosen", Timing.Kind.WINDOW, "A minion has chosen its strike for the round: aims are played by it "
                + "(Target Vitals: \"only usable as this minion chooses a strike\"; LSJ 20080409).", Map.of("combat", COMBAT));
        timing("press_step", Timing.Kind.EVENT, "The press step of a round of combat begins (Conquer the Beast).",
                Map.of("combat", COMBAT));
        timing("card_cancelled", Timing.Kind.EVENT, "A card has been cancelled as it was played; canceller is the Methuselah "
                + "who played the cancelling card (Johannes Castelein, Victor Donaldson).", ordered("played", CARD, "canceller", METHUSELAH));
        timing("card_being_played", Timing.Kind.EVENT, "A card is being played: its as-played window opens, and triggers "
                + "here resolve before anyone may cancel it (Andrew Stuart, LSJ 20100728).", Map.of("played", CARD));
        timing("vampire_burned", Timing.Kind.WINDOW, "A vampire has just burned another by diablerie, before the blood hunt, "
                + "for the burner's controller (Soul Stealing [nec], RTR 19991206).", ordered("burner", VAMPIRE, "burned", VAMPIRE));
        timing("diablerie_begins", Timing.Kind.WINDOW, "As a vampire is diablerised, before the diablerist takes its blood, "
                + "for the diablerist's controller (Ritual of the Bitter Rose: the victim's blood is still on it, ENGINE-CONV-031).",
                ordered("diablerist", VAMPIRE, "victim", VAMPIRE));
    }

    private static Map<String, Type> ordered(String k1, Type v1, String k2, Type v2, String k3, Type v3, String k4, Type v4,
                                             String k5, Type v5) {
        Map<String, Type> m = ordered(k1, v1, k2, v2, k3, v3, k4, v4);
        m.put(k5, v5);
        return m;
    }

    private static Map<String, Type> ordered(String k1, Type v1, String k2, Type v2, String k3, Type v3, String k4, Type v4) {
        Map<String, Type> m = ordered(k1, v1, k2, v2, k3, v3);
        m.put(k4, v4);
        return m;
    }

    private static Map<String, Type> ordered(String k1, Type v1, String k2, Type v2, String k3, Type v3) {
        Map<String, Type> m = ordered(k1, v1, k2, v2);
        m.put(k3, v3);
        return m;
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
        for (String title : List.of("primogen", "prince", "justicar", "inner_circle", "baron", "bishop", "archbishop", "liaison",
                "priscus", "cardinal", "regent", "magaji", "kholo", "imperator", "guiding_wisdom", "one_vote", "two_votes", "three_votes")) {
            constant(title, TITLE, title);
        }
        for (String kind : ACTION_KINDS) {
            constant(kind, ACTION_KIND, kind);
        }
        // the rulebook's torpor actions, read as action.kind (not written as `act` kinds: they are basic actions)
        for (String kind : List.of("rescue", "leave_torpor", "diablerise")) {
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
