package com.github.enerccio.vtes.app.cards;

import com.github.enerccio.vtes.app.cards.ScriptHelp.Kind;
import com.github.enerccio.vtes.app.cards.ScriptHelp.Word;
import com.github.enerccio.vtes.app.replay.CardLibrary;
import com.github.enerccio.vtes.dsl.assist.Signature;
import com.github.enerccio.vtes.dsl.catalog.Catalog;
import com.github.enerccio.vtes.dsl.catalog.Primitive;
import com.github.enerccio.vtes.dsl.catalog.Property;
import com.github.enerccio.vtes.dsl.catalog.Timing;
import com.github.enerccio.vtes.dsl.catalog.Type;
import com.github.enerccio.vtes.dsl.ir.Ir;

import java.lang.reflect.RecordComponent;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Predicate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * The pages of the manual's reference ({@code manual/reference}): every word of the language with what it means, how it is written and the official cards
 * that use it, made from {@link Catalog} and the card scripts. {@link ManualTest} fails while the pages in the repository are others, and writes them.
 */
final class ManualReference {

    private static final String REPOSITORY = "https://github.com/Enerccio/vtes/blob/master/";
    /** A longer example is only named. */
    private static final int LINES = 14;
    private static final int WIDTH = 160;

    /** A page of effects, modifiers and values on one subject. The first page whose pattern or names fit a word has it. */
    private record Topic(String file, String title, String about, String pattern, Set<String> names) {
    }

    private static Topic topic(String file, String title, String about, String pattern, String names) {
        return new Topic(file, title, about, pattern, Set.of(names.split(" ")));
    }

    private static final List<Topic> TOPICS = List.of(
            topic("costs", "Costs", "What makes cards, actions, strikes and blocks cost more or less.",
                    "cost|surcharge|_tax$|^double_blood_costs$|_trifles$", "reduce_cost"),
            topic("referendums-and-titles", "Referendums, titles and contests", "Votes and ballots, what happens to a referendum, blood hunts, titles, and contested cards.",
                    "vote|ballot|referendum|blood_hunt|title|liaison|abstain|coalition|igoli|yields|contest|oath|seize", "set_city"),
            topic("cards", "Cards and where they are", "Hand, library, crypt and ash heap; putting cards in play or on others; counters, names and tags; what may be played.",
                    "hand$|hand_size$|hands$|library|crypt|draw|discard|shuffle|replac|reveal|look_at|top|bottom|store|counters|put_on$|put_in_play|put_ally|remove_|^remove"
                            + "|return_|ash_heap|events|named|name$|mark|link|^count$|^select$|random_card|first_of_type|cancel$|instead$|card$|cards$|equip$|cut_|release_|gehenna_|no_more|tagged"
                            + "|face_down|abilities|exempt|rearrange_equipment|tag$", "burn no_effect_on cannot_cancel_frenzy burn_random use_shared_this_turn cancel_tagged_effects"),
            topic("combat", "Combat", "Range, strikes, damage and its prevention, presses, and what a minion can't do in combat.",
                    "strike|damage|press|maneuver|range|combat|dodge|prevent|aim|weapon|gun|mend|combatant|round|persist|about_to_end|strength|mirror|fortitude|melee|not_burned|backlash",
                    "steal_bonus steals_burning_allies aggravated_as_normal treat_as_normal burn_instead_of_torpor immune_to_retainers torpor_at_mend"),
            topic("blood-and-pool", "Blood, pool and the Edge", "Gaining, burning and moving blood and pool; hunting, transfers, victory points, conviction.",
                    "blood|pool|edge|transfers|hunt|conviction|victory|gambit|slake|expiate", "replace_gain"),
            topic("actions-and-blocks", "Actions, bleeds and blocks", "Stealth and intercept, bleeding, who may act, block and react, locking and unlocking.",
                    "block|action|stealth|intercept|bleed|act$|acting|target|unlock|wake|react|recruit|employ|rescue|modifier|_as_ally$|locations$|^only_diablerie$", "lock"),
            topic("minions", "Vampires and other minions", "Disciplines, capacity, clan and sect, torpor and diablerie, control, allies and retainers.",
                    "capacity|disciplin|clan|sect|circle|torpor|diabler|control|ally|vampire|minion|sterile|infernal|red_list|seraph|black_hand|mortal|kind|life|slave|recover|incapac"
                            + "|ready_region|monster|equipment|_as_|superior|power|gehenna|rearrange|retainer", "imprint imprint_sect"),
            topic("players-turns-and-chance", "Players, turns and chance", "Phases, seats, choosing and allocating among players, auctions, coins and dice.", "", "none"));

    /** Words whose names would put them on another page. */
    private static final Map<String, String> ELSEWHERE = Map.ofEntries(Map.entry("block_any_seat", "actions-and-blocks"), Map.entry("play_as_title", "minions"),
            Map.entry("gains_black_hand", "minions"), Map.entry("linked_discipline", "minions"), Map.entry("kind_instead", "minions"), Map.entry("retainers_lose_abilities", "minions"),
            Map.entry("cannot_be_blocked_by_counters", "actions-and-blocks"), Map.entry("play_as_vampire_from_card", "minions"), Map.entry("merge_from_crypt", "minions"),
            Map.entry("imprint_sect", "minions"), Map.entry("move_blood_from_card", "blood-and-pool"), Map.entry("move_blood_to_card", "blood-and-pool"),
            Map.entry("spent_blood_to_card", "blood-and-pool"), Map.entry("crypt_showdown", "players-turns-and-chance"), Map.entry("block_without_combat", "actions-and-blocks"),
            Map.entry("oldest_untitled_capacity", "minions"), Map.entry("gain_discard_phase_action", "players-turns-and-chance"), Map.entry("spend_discard_phase_action", "players-turns-and-chance"),
            Map.entry("gain_master_phase_action", "players-turns-and-chance"), Map.entry("spend_master_phase_action", "players-turns-and-chance"),
            Map.entry("treat_as_normal", "combat"), Map.entry("replace_gain", "blood-and-pool"), Map.entry("cannot_play_strike_cards", "combat"),
            Map.entry("combat_disciplines_superior", "minions"), Map.entry("combat_cards_as_superior", "minions"), Map.entry("chosen_discipline_level", "minions"));

    private static final Map<Type, String> THINGS = new LinkedHashMap<>();

    static {
        THINGS.put(Type.CARD, "Every card, a minion too: \"self\", or a name you gave it.");
        THINGS.put(Type.MINION, "Vampires, allies and imbued: \"this\", \"bearer\", \"opponent\", \"action.acting\". A minion also has everything that a card has.");
        THINGS.put(Type.METHUSELAH, "A player: \"you\", \"you.prey\", \"v.controller\".");
        THINGS.put(Type.ACTION, "The action under way: \"action\".");
        THINGS.put(Type.COMBAT, "The combat under way: \"combat\".");
        THINGS.put(Type.STRIKE, "A strike that was chosen: \"combat.strike_of(this)\".");
        THINGS.put(Type.DAMAGE, "Damage that is about to be inflicted, while it can be prevented: \"damage\".");
        THINGS.put(Type.REFERENDUM, "The referendum under way: \"referendum\".");
        THINGS.put(Type.ALLOCATION, "Points that a player gave to others with \"allocate\".");
    }

    private static final Map<String, String> LASTING = words("action", "until the action under way is over", "combat", "until the combat is over", "round", "until the round of combat is over",
            "first_round", "during the first round of the next combat", "turn", "until the turn ends", "referendum", "until the referendum is over", "game", "for the rest of the game",
            "next_unlock", "through the minion's next unlock phase", "torpor", "as long as the minion stays in torpor");
    private static final Map<String, String> LIMITS = words("action", "each action", "combat", "each combat", "round", "each round of combat", "turn", "each turn, whoever's it is", "game", "once in the game",
            "unlock_cycle", "between two unlock phases of the player", "referendum", "each referendum");
    private static final Map<String, String> SUBJECTS = words("card", "counts for this one card (so it is without a word here)", "minion", "counts for the minion that uses it: \"a vampire can play only one ... each action\"",
            "player", "counts for the player who uses it", "name", "counts every copy of the card, whoever plays it: \"only one ... can be played each turn\"",
            "mode", "counts every mode of the card by itself: \"only one ... can be played at a given Discipline each combat\"");
    private static final Map<String, String> RANGES = words("close", "usable at close range only", "ranged", "usable at close and at long range, a ranged strike", "long", "usable at long range only",
            "any", "usable at both ranges, and no ranged strike");
    private static final Map<String, String> DIRECTIONS = words("directed", "the text has (D)", "undirected", "the text has no (D)");

    private final CardLibrary library = new CardLibrary(null);
    private final ScriptHelp help = new ScriptHelp(library);
    /** By what a card uses: a {@link Primitive}, {@link Property}, {@link Timing}, or "#tag" and "name" as text. */
    private final Map<Object, List<Ir.CardProgram>> uses = new HashMap<>();
    private final Map<Ir.CardProgram, String> rules = new HashMap<>();
    /** Where each word stands: its name, what it is, and page and heading. */
    private final List<Entry> index = new ArrayList<>();
    private final Map<String, String> pages = new TreeMap<>();
    /** The words that are shown as code when an explanation names them. */
    private final Set<String> known = new HashSet<>();

    private record Entry(String name, String kind, String link) {
    }

    private static Map<String, String> words(String... w) {
        Map<String, String> out = new LinkedHashMap<>();
        for (int i = 0; i < w.length; i += 2) {
            out.put(w[i], w[i + 1]);
        }
        return out;
    }

    /** Every page by its place under {@code manual/reference}. */
    static Map<String, String> pages() {
        return new ManualReference().write();
    }

    private Map<String, String> write() {
        same(LASTING, Catalog.LASTING_SCOPES);
        same(LIMITS, Catalog.LIMIT_SCOPES);
        same(SUBJECTS, Catalog.LIMIT_SUBJECTS);
        same(RANGES, Catalog.RANGES);
        same(DIRECTIONS, Catalog.DIRECTIONS);
        for (Ir.CardProgram p : library.registry().cards()) {
            rules.put(p, ScriptText.rules(ScriptText.printed(p)));
            Set<Object> in = new HashSet<>(p.tags().stream().map(t -> "#" + t).toList());
            p.modes().forEach(m -> look(m, in));
            in.forEach(o -> uses.computeIfAbsent(o, x -> new ArrayList<>()).add(p));
        }
        uses.replaceAll((o, cards) -> cards.stream().sorted(Comparator.comparing((Ir.CardProgram p) -> rules.get(p).length()).thenComparing(Ir.CardProgram::id)).toList());
        help.all().stream().map(Word::name).filter(n -> n.contains("_")).forEach(known::add);
        parts();
        int order = 80;
        for (Topic t : TOPICS) {
            topic(t, order--);
        }
        things(order--);
        moments(order--);
        tags(order--);
        names(order--);
        index();
        start();
        return pages;
    }

    private static void same(Map<String, String> explained, Set<String> of) {
        if (!explained.keySet().equals(of)) {
            throw new IllegalStateException("explained are " + explained.keySet() + ", known are " + of);
        }
    }

    /** What a part of a compiled card names: words of the catalog, constants and tags. */
    private static void look(Object at, Set<Object> into) {
        switch (at) {
            case Collection<?> all -> all.forEach(x -> look(x, into));
            case Primitive p -> into.add(p);
            case Property p -> into.add(p);
            case Timing t -> into.add(t);
            case Ir.Limit l when l.sharedTag() != null -> into.add("#" + l.sharedTag());
            case Ir.Const c -> into.add(c.type() == Type.TAG ? "#" + c.value() : String.valueOf(c.value()));
            case Record r when r.getClass().getName().startsWith(Ir.class.getName()) -> {
                if (r instanceof Ir.ModeProgram m) {
                    m.tags().forEach(t -> into.add("#" + t));
                }
                for (RecordComponent c : r.getClass().getRecordComponents()) {
                    try {
                        look(c.getAccessor().invoke(r), into);
                    } catch (ReflectiveOperationException e) {
                        throw new IllegalStateException(e);
                    }
                }
            }
            case null, default -> {
            }
        }
    }

    // ---- pages ----------------------------------------------------------------------------------------------------

    private static StringBuilder page(String label, String icon, int order, String title, String about) {
        return new StringBuilder("---\nlabel: ").append(label).append(icon == null ? "" : "\nicon: " + icon).append("\norder: ").append(order).append("\n---\n\n<!-- Made by ManualReference (vtes-app, tests): change the Catalog or that class, not this page. -->\n\n# ")
                .append(title).append("\n\n").append(about).append('\n');
    }

    private void parts() {
        StringBuilder b = page("Parts and statements", null, 90, "Parts and statements", """
                A card is made of **parts**: what is printed, how it can be played, what it does. Inside an `effect`, and wherever else something happens, stand
                **statements**. How they go together is told in [How a script is built](../cards/script.md).""");
        for (Kind k : List.of(Kind.PART, Kind.STATEMENT)) {
            b.append("\n## ").append(k == Kind.PART ? "Parts of a card" : "Statements").append('\n');
            Set<String> seen = new HashSet<>();
            for (Word w : help.all()) {
                if (w.kind() == k && seen.add(w.sign())) {
                    // "for" and "each" are one statement
                    String name = w.name().equals("for") ? "for each" : w.name();
                    b.append("\n### ").append(name).append("\n\n").append(prose(w.doc())).append("\n\n```kotlin\n").append(w.sign()).append("\n```\n");
                    index.add(new Entry(name, k == Kind.PART ? "part of a card" : "statement", "parts.md#" + slug(name)));
                }
            }
        }
        b.append("\n### by\n\nIn an `ability`: who may use it, when that isn't the controller of the card. `by anyone()` is every player; the one who uses it is called `user` then.\n\n```kotlin\nby bearer.controller\n```\n");
        index.add(new Entry("by", "part of a card", "parts.md#by"));
        b.append("\n## Words for how long, how often and how far\n");
        table(b, "After `lasting`", LASTING);
        table(b, "After `limit 1 per`", LIMITS);
        table(b, "After that, for whom it counts: `limit 1 per turn per`", SUBJECTS);
        table(b, "After `range`, in a `strike`", RANGES);
        b.append("\n### Kinds of action\n\nAfter `act`: `").append(Catalog.ACTION_KINDS.stream().sorted().collect(Collectors.joining("`, `"))).append("`. An action of no kind of its own is `other`.\n");
        table(b, "After the kind of action", DIRECTIONS);
        pages.put("parts.md", b.toString());
    }

    private static void table(StringBuilder b, String title, Map<String, String> words) {
        b.append("\n### ").append(title).append("\n\n| Word | Means |\n|---|---|\n");
        words.forEach((w, m) -> b.append("| `").append(w).append("` | ").append(m).append(" |\n"));
    }

    private void topic(Topic topic, int order) {
        StringBuilder b = page(topic.title(), null, order, topic.title(), topic.about());
        List<Primitive> mine = Catalog.primitives().values().stream().filter(p -> of(p) == topic).sorted(Comparator.comparing(Primitive::name)).toList();
        String often = mine.stream().filter(p -> uses.containsKey(p)).sorted(Comparator.comparing((Primitive p) -> -uses.get(p).size()).thenComparing(Primitive::name)).limit(10)
                .map(p -> "[" + p.name() + "](#" + slug(p.name()) + ")").collect(Collectors.joining(", "));
        b.append("\nUsed most: ").append(often).append(".\n");
        for (Primitive.Kind k : Primitive.Kind.values()) {
            List<Primitive> of = mine.stream().filter(p -> p.kind() == k).toList();
            if (of.isEmpty()) {
                continue;
            }
            b.append("\n## ").append(switch (k) {
                case EFFECT -> "Effects";
                case MODIFIER -> "Modifiers";
                case QUERY -> "Values";
            }).append("\n\n").append(switch (k) {
                case EFFECT -> "Something happens, once.";
                case MODIFIER -> "Something is different for as long as it holds: in `static` while the card is in play, in `lasting` for a while, in an `effect` for the action under way. One that works only in some of these places says so.";
                case QUERY -> "For conditions and numbers: they change nothing.";
            }).append('\n');
            for (Primitive p : of) {
                entry(b, "###", p.name(), p.name() + brackets(p.params()), p.result(), k == Primitive.Kind.QUERY, p.doc() + (p.costable() ? " It can be a cost." : "") + (p.where().isEmpty() ? "" : " " + p.where().replaceAll("\\b(static|lasting|act)\\b", "`$1`")), Signature.of(p).params(), p, topic.file() + ".md");
                index.add(new Entry(p.name(), switch (k) {
                    case EFFECT -> "effect";
                    case MODIFIER -> "modifier";
                    case QUERY -> "value";
                }, topic.file() + ".md#" + slug(p.name())));
            }
        }
        pages.put(topic.file() + ".md", b.toString());
    }

    private static Topic of(Primitive p) {
        String page = ELSEWHERE.get(p.name());
        return page != null ? TOPICS.stream().filter(t -> t.file().equals(page)).findFirst().orElseThrow()
                : TOPICS.stream().filter(t -> t.names().contains(p.name())).findFirst().orElseGet(() -> TOPICS.stream().filter(t -> Pattern.compile(t.pattern()).matcher(p.name()).find()).findFirst().orElseThrow());
    }

    private void things(int order) {
        StringBuilder all = page("What things have", null, order, "What things have", """
                Behind a dot stands what is asked of something: `v.blood`, `you.prey`, `action.kind`. It is read at the moment it is needed, with everything that
                changes it then. What has brackets takes something in them: `v.has([aus])`. What is true or false is a condition of its own: `v.ready`, `not v.locked`.""");
        all.append("\n| Of | What that is |\n|---|---|\n");
        for (Map.Entry<Type, String> t : THINGS.entrySet()) {
            String file = "of-" + t.getKey().dslName() + ".md";
            String title = "Of " + t.getKey().words();
            StringBuilder b = page(title, null, 100 - new ArrayList<>(THINGS.keySet()).indexOf(t.getKey()), title, quoted(t.getValue()));
            all.append("| [").append(title.substring(3)).append("](").append(file).append(") | ").append(quoted(t.getValue())).append(" |\n");
            Catalog.properties().stream().filter(p -> p.owner() == t.getKey()).sorted(Comparator.comparing(Property::name)).forEach(p -> {
                entry(b, "##", p.name(), example(p.owner()) + "." + p.name() + (p.callable() ? brackets(p.params()) : ""), p.result(), true, p.doc(), Signature.of(p).params(), p, "things/" + file);
                index.add(new Entry(p.name(), "of " + p.owner().words(), "things/" + file + "#" + slug(p.name())));
            });
            pages.put("things/" + file, b.toString());
        }
        if (Catalog.properties().stream().anyMatch(p -> !THINGS.containsKey(p.owner()))) {
            throw new IllegalStateException("a type with properties has no page");
        }
        pages.put("things/index.md", all.toString());
    }

    /** A name such a thing often has in scripts. */
    private static String example(Type t) {
        return switch (t) {
            case CARD -> "self";
            case MINION -> "this";
            case METHUSELAH -> "you";
            case ALLOCATION -> "points";
            default -> t.dslName();
        };
    }

    private void moments(int order) {
        StringBuilder b = page("Moments", null, order, "Moments", """
                `when` says when a card or an ability can be used, `on` says after what something happens by itself, `replace until` how long a card is not
                replaced. Behind them stands a moment. "Knows" are the names that can be used from there on: `on blocked if blocker == self`.

                What is true or false at any time (it is a phase, an action is under way) is no moment but a condition, behind `if`:
                [in_phase](players-turns-and-chance.md#in_phase), [in_action](actions-and-blocks.md#in_action), [in_combat](combat.md#in_combat).""");
        Map<String, Predicate<Timing>> groups = new LinkedHashMap<>();
        groups.put("Turns and phases", t -> t.name().contains("_phase") || t.name().startsWith("turn_") || t.name().equals("influenced"));
        groups.put("Playing cards", t -> t.name().contains("card") || Set.of("as_played", "paying_cost", "replacing", "any_time", "enters_play", "leaves_play", "state_check").contains(t.name()));
        groups.put("Combat", t -> t.bindings().containsKey("combat") || Set.of("torpor_replacement", "blood_gained", "blood_reduced_to_zero", "damage_inflicted").contains(t.name()));
        groups.put("Actions, blocks and referendums", t -> t.bindings().containsKey("action") || t.name().startsWith("referendum"));
        groups.put("What happens to minions, blood and pool", t -> true);
        Set<Timing> done = new HashSet<>();
        groups.forEach((title, fits) -> {
            b.append("\n## ").append(title).append('\n');
            Catalog.timings().values().stream().filter(t -> !done.contains(t) && fits.test(t)).sorted(Comparator.comparing(Timing::name)).toList().forEach(t -> {
                done.add(t);
                String word = t.usableAsWindow() ? t.usableAsEvent() ? "when, on" : "when" : "on";
                String sign = Stream.of("when", "on").filter(w -> w.equals("when") ? t.usableAsWindow() : t.usableAsEvent()).map(w -> w + " " + t.name() + (t.params().isEmpty() ? "" : brackets(t.params())))
                        .collect(Collectors.joining("\n"));
                String knows = t.bindings().isEmpty() ? "" : "\nKnows: " + t.bindings().entrySet().stream().map(e -> "`" + e.getKey() + "` (" + e.getValue().words() + ")").collect(Collectors.joining(", ")) + ".\n";
                entry(b, "###", t.name(), sign, null, false, t.doc(), Signature.of(t).params(), t, "moments.md", knows);
                index.add(new Entry(t.name(), "moment, after " + word.replace(", ", " or "), "moments.md#" + slug(t.name())));
            });
        });
        pages.put("moments.md", b.toString());
    }

    private void tags(int order) {
        StringBuilder b = page("Tags", null, order, "Tags", """
                `tags unique, location` says what a card is in the words of the rules. The keywords of a card's first line have to be tags, or a message asks for them.
                In a condition a tag is written with `#`: `c.has_tag(#location)`. A tag can stand in a `mode` too, and is that mode's alone.""");
        for (boolean printed : new boolean[]{true, false}) {
            b.append(printed ? "\n## Words printed on cards\n" : "\n## How a card is played, and what is special about it\n\nMost of these belong to a few cards. You need one when its explanation is what your card says.\n");
            b.append("\n| Tag | What it says | A card with it |\n|---|---|---|\n");
            new TreeMap<>(Catalog.tags(printed)).forEach((t, doc) -> {
                b.append("| `").append(t).append("` | ").append(cell(prose(doc))).append(" | ").append(uses.getOrDefault("#" + t, List.of()).stream().limit(1).map(ManualReference::link).collect(Collectors.joining(", "))).append(" |\n");
                index.add(new Entry(t, "tag", "tags.md"));
            });
        }
        pages.put("tags.md", b.toString());
    }

    private void names(int order) {
        StringBuilder b = page("Names", null, order, "Names", """
                The names that the language knows, and what each kind of value is. They are written without quotes: `v.clan == Toreador`, `this.title == prince`,
                `e.card_type == Equipment`. A name of two words has a line between them.""");
        b.append("\n## Kinds of value\n\nWhat stands behind the colon in `amount: int`, and behind `target`, `choose` and `for each`.\n\n| Kind | What it is | Can be chosen |\n|---|---|---|\n");
        for (Type t : Type.values()) {
            if (t != Type.VOID && t != Type.ANY) {
                b.append("| `").append(t.dslName()).append("` | ").append(t.words()).append(t.parent() != null && t.parent() != Type.ANY ? "; it fits where " + t.parent().words() + " is asked for" : "").append(" | ").append(t.choosable() ? "yes" : "")
                        .append(" |\n");
            }
        }
        Map<Type, String> titles = new LinkedHashMap<>();
        titles.put(Type.CLAN, "Clans and creeds");
        titles.put(Type.SECT, "Sects");
        titles.put(Type.TITLE, "Titles");
        titles.put(Type.CARD_TYPE, "Card types");
        titles.put(Type.ACTION_KIND, "Kinds of action");
        titles.put(Type.MINION_KIND, "Kinds of minion");
        titles.put(Type.RANGE, "Ranges");
        for (Type t : Catalog.constants().values().stream().map(Catalog.Const::type).distinct().toList()) {
            if (!titles.containsKey(t)) {
                throw new IllegalStateException("names of the type " + t + " have no heading");
            }
        }
        titles.forEach((t, title) -> {
            b.append("\n## ").append(title).append('\n');
            List<String> all = Catalog.constants().values().stream().filter(c -> c.type() == t).map(Catalog.Const::name).sorted().toList();
            if (Catalog.values(t) == null) {
                b.append("\n`").append(String.join("`, `", all)).append("`\n");
                all.forEach(n -> index.add(new Entry(n, "name of " + t.words(), "names.md#" + slug(title))));
            } else {
                if (t == Type.MINION_KIND) {
                    b.append("\nFor the words that take one: `cannot_be_blocked(this, by: allies)`, `intercept(self, +1, against: vampires)`.\n");
                }
                b.append("\n| Word | Means |\n|---|---|\n");
                Catalog.values(t).words().forEach((w, m) -> {
                    b.append("| `").append(w).append("` | ").append(m.isEmpty() ? w.replace('_', ' ') : m).append(" |\n");
                    index.add(new Entry(w, "name of " + t.words(), "names.md#" + slug(title)));
                });
            }
        });
        pages.put("names.md", b.toString());
    }

    private void index() {
        StringBuilder b = page("All words, A to Z", null, 95, "All words, A to Z", "Every word of the language. A word that means several things stands here once for each.");
        String letter = "";
        for (Entry e : index.stream().sorted(Comparator.comparing((Entry e) -> e.name().toLowerCase(java.util.Locale.ROOT)).thenComparing(Entry::kind).thenComparing(Entry::link)).toList()) {
            String first = e.name().substring(0, 1).toUpperCase(java.util.Locale.ROOT);
            if (!first.equals(letter)) {
                b.append("\n## ").append(first).append("\n\n| Word | What it is |\n|---|---|\n");
                letter = first;
            }
            b.append("| [").append(e.name()).append("](").append(e.link()).append(") | ").append(e.kind()).append(" |\n");
        }
        pages.put("all-words.md", b.toString());
    }

    private void start() {
        StringBuilder b = page("Reference", "book", 700, "Reference", """
                Every word of the card language, with what it means, what stands in its brackets, and an official card that uses it. To learn the language, start with
                [Cards of your own](../cards/index.md); to find a word for a sentence of a card, with [Wordings](../cards/wordings/index.md).""");
        b.append("\n| Page | What is there |\n|---|---|\n| [Parts and statements](parts.md) | `traits`, `mode`, `when`, `effect`, `if`, `may` and the others that hold a script together |\n| [All words, A to Z](all-words.md) | the index |\n");
        TOPICS.forEach(t -> b.append("| [").append(t.title()).append("](").append(t.file()).append(".md) | ").append(t.about()).append(" |\n"));
        b.append("""
                | [What things have](things/index.md) | what can be asked of a card, a minion, a player, an action, a combat: `v.blood`, `you.prey` |
                | [Moments](moments.md) | what stands after `when` and `on` |
                | [Tags](tags.md) | keywords, and what is special about a card |
                | [Names](names.md) | clans, sects, titles, card types, kinds of minion and of value |

                ## How to read an entry

                ```kotlin
                damage(target: minion, amount: int, aggravated: bool?)
                ```

                In the brackets stand the parts, in this order, each with its name and what kind of value it is ([the kinds](names.md#kinds-of-value)). A question mark means that
                the part can be left out. What must be there is given in order, `damage(opponent, 1)`; what can be left out is best given by its name, `damage(opponent, 1, aggravated: true)`.

                `-> a number` behind a word is what it gives.

                Card names in an explanation are the cards the word was made for. Letters and a date (LSJ 20020612, ANK 20171225, PIB, RTR) name an official ruling, and
                ENGINE-CONV a decision of the simulator where the rules leave something open; those are listed in the
                [design notes](""").append(REPOSITORY).append("docs/design.md).\n");
        pages.put("index.md", b.toString());
    }

    // ---- an entry ---------------------------------------------------------------------------------------------------

    private void entry(StringBuilder b, String level, String name, String sign, Type result, boolean gives, String doc, List<Signature.Parameter> params, Object word, String page, String... more) {
        b.append('\n').append(level).append(' ').append(name).append("\n\n");
        if (!doc.isBlank()) {
            b.append(prose(doc)).append("\n\n");
        }
        b.append("```kotlin\n").append(sign).append(gives ? " -> " + result.words() : "").append("\n```\n");
        if (!params.isEmpty()) {
            b.append('\n');
            for (Signature.Parameter p : params) {
                b.append("- `").append(p.name()).append("`: ").append(prose(p.means())).append(p.optional() ? ", can be left out" : "");
                if (!p.values().isEmpty()) {
                    b.append(p.only() ? ", one of " : ", such as ").append(p.values().stream().filter(v -> !v.text().equals("\"\"")).map(v -> "`" + v.text() + "`" + (v.doc().isEmpty() ? "" : " (" + v.doc() + ")")).collect(Collectors.joining(", ")));
                }
                b.append('\n');
            }
        }
        for (String m : more) {
            b.append(m);
        }
        List<Ir.CardProgram> cards = uses.getOrDefault(word, List.of());
        if (cards.isEmpty()) {
            b.append("\nNo official card uses it.\n");
            return;
        }
        Ir.CardProgram first = cards.getFirst();
        String example = excerpt(rules.get(first), name);
        b.append("\nAs in ").append(cards.stream().limit(2).map(ManualReference::link).collect(Collectors.joining(" and "))).append(":\n\n```kotlin\n").append(example).append("\n```\n");
    }

    /** The rules of a card, or the lines of a long one that have the word. */
    private static String excerpt(String rules, String word) {
        List<String> lines = rules.lines().filter(l -> !l.isBlank() && !l.strip().startsWith("//")).toList();
        if (lines.size() <= LINES) {
            return String.join("\n", lines);
        }
        Pattern p = Pattern.compile("\\b" + Pattern.quote(word) + "\\b");
        String of = lines.stream().filter(l -> p.matcher(l).find()).limit(3).map(String::strip).collect(Collectors.joining("\n"));
        return of.isEmpty() ? String.join("\n", lines.subList(0, LINES)) : of;
    }

    private static String link(Ir.CardProgram p) {
        String name = p.name().replaceFirst("^(.*), (The|An?)$", "$2 $1").replace("\\", "").replace("[", "\\[").replace("]", "\\]");
        return "[" + name + "](" + REPOSITORY + "vtes-scripts/src/main/resources/cards/" + p.file() + ")";
    }

    private static String brackets(List<com.github.enerccio.vtes.dsl.catalog.Param> of) {
        String all = of.stream().map(p -> p.name() + ": " + p.type().dslName() + (p.optional() ? "?" : "")).collect(Collectors.joining(", ", "(", ")"));
        return all.length() <= WIDTH ? all : of.stream().map(p -> "    " + p.name() + ": " + p.type().dslName() + (p.optional() ? "?" : "")).collect(Collectors.joining(",\n", "(\n", ")"));
    }

    private static final Pattern CODE = Pattern.compile("`[^`]*`|(?<![\\w/.-])[a-z]+(?:_[a-z]+)*(?:\\([^()\\s]*\\)|\\([a-z]+, [^()]*\\))|(?<![\\w/.-])[a-z]+(?:_[a-z]+)+\\b|docs/design\\.md");

    /** An explanation as Markdown: words of the language as code, and nothing in it that Markdown would take for a mark. */
    private String prose(String doc) {
        StringBuilder out = new StringBuilder();
        Matcher m = CODE.matcher(doc);
        int at = 0;
        while (m.find()) {
            String s = m.group();
            String word = s.replaceFirst("\\(.*", "");
            boolean code = s.startsWith("`") || known.contains(word) || s.contains("(") && Catalog.primitive(word).isPresent() || s.contains("_") && !s.contains("(");
            out.append(plain(doc.substring(at, m.start())));
            out.append(s.equals("docs/design.md") ? "[design notes](" + REPOSITORY + "docs/design.md)" : s.startsWith("`") ? s : code ? "`" + s + "`" : plain(s));
            at = m.end();
        }
        return out.append(plain(doc.substring(at))).toString();
    }

    private static String plain(String s) {
        return s.replaceAll("([\\\\*{}<>\\[\\]|~^])", "\\\\$1");
    }

    /** What stands in quotes in the texts of this class, as code. */
    private static String quoted(String s) {
        return s.replaceAll("\"([^\"]*)\"", "`$1`");
    }

    private static String cell(String s) {
        return s.replaceAll("(?<!\\\\)\\|", "\\\\|");
    }

    /** The place of a heading on its page. */
    static String slug(String heading) {
        return heading.toLowerCase(java.util.Locale.ROOT).replaceAll("[^a-z0-9_ -]", "").strip().replace(' ', '-');
    }
}
