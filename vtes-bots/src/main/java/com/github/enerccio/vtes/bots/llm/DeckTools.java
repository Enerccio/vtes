package com.github.enerccio.vtes.bots.llm;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.github.enerccio.vtes.cards.CardType;
import com.github.enerccio.vtes.cards.DisciplineLevel;
import com.github.enerccio.vtes.dsl.ir.Ir;
import com.github.enerccio.vtes.engine.CardRegistry;
import com.github.enerccio.vtes.engine.Deck;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.function.Consumer;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import static com.github.enerccio.vtes.bots.llm.PlayerTools.opt;
import static com.github.enerccio.vtes.bots.llm.PlayerTools.req;
import static com.github.enerccio.vtes.bots.llm.PlayerTools.tool;

/**
 * The tools of a model that works out how to play a deck ({@link DeckStudy}), with no game going on: the deck counted, any
 * card as the engine plays it, who in the crypt can play what, exact chances to draw cards together, and openings dealt from
 * the deck. It hands the strategy in with {@code submit_strategy}, which checks what can be checked: a combination of cards
 * the deck doesn't hold, or that nobody named can play, comes back to be put right.
 */
public final class DeckTools implements Toolbox {

    /** Longer than this it is not read in a game. */
    static final int MAX_WORDS = 900;
    /** A strategy says what a card with this many copies is for. */
    private static final int MANY = 4;
    private static final int HAND = 7;
    private static final int CRYPT_DRAW = 4;
    private static final ObjectMapper JSON = new ObjectMapper();

    public static final List<PlayerTools.Tool> TOOLS = List.of(
            tool("list_cards", "The deck counted: copies of each card, and the chance to have at least one in the opening hand (7 cards) or, "
                            + "for the crypt, among the first 4 vampires.",
                    opt("filter", "string", "Only these: part of a name, a type (master, reaction), a Discipline (dom) or a clan"),
                    opt("crypt", "boolean", "The crypt instead of the library (default false)")),
            tool("get_card", "Any card's exact text and how the engine plays it, in the deck or not.",
                    req("name", "string", "The card's name, or part of it"),
                    opt("rulings", "boolean", "Also its official rulings (default false)")),
            tool("who_can_play", "Which vampires of the crypt can play a card of the deck, and in which of its modes (inferior or superior "
                            + "Discipline), with the clan, title or other requirement it has.",
                    req("card", "string", "The card's name")),
            tool("draw_chances", "The exact chance that cards come together: that among a number of cards drawn there is at least one of each "
                            + "you name. A hand is 7 cards and every card played is replaced, so after playing 8 cards you have seen 15.",
                    req("cards", "strings", "Card names, each one needed; \"A | B\" means either of them; a type or Discipline works too"),
                    req("draws", "integer", "How many cards have been drawn"),
                    opt("crypt", "boolean", "From the crypt instead of the library (default false)")),
            tool("deal_openings", "Deals opening hands from the shuffled deck: 7 library cards and 4 vampires each, to see what a normal start looks like.",
                    opt("count", "integer", "How many, 1 to 8 (default 4)")),
            submit());

    private static PlayerTools.Tool submit() {
        PlayerTools.Tool t = tool("submit_strategy", "Hands in the finished strategy and ends the work. It is checked first; what is wrong comes back to "
                        + "be corrected. All parts together at most 700 words, in short plain sentences.",
                req("how_it_wins", "string", "The way the deck ousts its prey, in two or three sentences"),
                req("crypt", "string", "Whom to bring out first, second and third with a normal draw, whom to leave, how low the pool may go for it"),
                req("turn_by_turn", "string", "A good first, middle and late game"),
                req("key_cards", "string", "What to hold and for which moment, what to play at once, what to discard and when"),
                req("missing_piece", "string", "For each piece the plan hangs on: what does its job when it doesn't come, how to dig for it and from which "
                        + "turn, what the deck does meanwhile, and which pieces are never discarded"),
                req("defence", "string", "How it survives its predator, and what it can't stop"),
                req("table", "string", "What to offer and ask for in deals, which opposing cards or decks to fear"));
        ObjectNode combos = ((ObjectNode) t.schema().path("properties")).putObject("combos");
        combos.put("type", "array").put("description", "Cards that work together, best first (at most 6)");
        ObjectNode item = combos.putObject("items").put("type", "object");
        ObjectNode p = item.putObject("properties");
        p.putObject("name").put("type", "string").put("description", "A short name");
        p.putObject("cards").put("type", "array").put("description", "Cards of the deck, by exact name, in the order they are used")
                .putObject("items").put("type", "string");
        p.putObject("by").put("type", "array").put("description", "The vampires of the crypt who can play all of it")
                .putObject("items").put("type", "string");
        p.putObject("how").put("type", "string").put("description", "When each is played and what comes of it, with numbers");
        item.putArray("required").add("name").add("cards").add("by").add("how");
        ((com.fasterxml.jackson.databind.node.ArrayNode) t.schema().path("required")).add("combos");
        return t;
    }

    private final CardRegistry registry;
    private final Map<Ir.CardProgram, Integer> crypt = new LinkedHashMap<>();
    private final Map<Ir.CardProgram, Integer> library = new LinkedHashMap<>();
    private final Consumer<String> progress;
    private final Random random = new Random(7);
    private final Map<String, Integer> calls = new java.util.TreeMap<>();
    private String strategy;
    private boolean fresh;
    /** The cards from outside the deck it has been asked about: the second time they are meant. */
    private final Set<String> strangers = new LinkedHashSet<>();
    /** It has been told once which cards it left out. */
    private boolean reminded;

    /** @param progress told in words what the model does, as it does it */
    public DeckTools(CardRegistry registry, Deck deck, Consumer<String> progress) {
        this.registry = registry;
        this.progress = progress;
        deck.crypt().forEach(c -> crypt.merge(registry.get(c), 1, Integer::sum));
        deck.library().forEach(c -> library.merge(registry.get(c), 1, Integer::sum));
    }

    /** The strategy as handed in, in Markdown; null before that. */
    public synchronized String strategy() {
        return strategy;
    }

    /** How often each tool was called. */
    public synchronized Map<String, Integer> calls() {
        return new java.util.TreeMap<>(calls);
    }

    @Override
    public List<PlayerTools.Tool> tools() {
        return TOOLS;
    }

    @Override
    public synchronized boolean answered() {
        return strategy != null;
    }

    @Override
    public synchronized boolean takeFresh() {
        boolean f = fresh;
        fresh = false;
        return f;
    }

    @Override
    public int rounds() {
        return 60;
    }

    @Override
    public synchronized String call(String name, JsonNode in) {
        if (strategy != null) {
            return "The strategy is handed in. End your message now, without another tool call.";
        }
        calls.merge(name, 1, Integer::sum);
        progress.accept(told(name, in));
        try {
            return switch (name) {
                case "list_cards" -> list(in.path("crypt").asBoolean(false), in.path("filter").asText(""));
                case "get_card" -> PlayerTools.named(registry, in);
                case "who_can_play" -> who(in.path("card").asText(in.path("name").asText("")));
                case "draw_chances" -> chances(strings(in.path("cards")), in.path("draws").asInt(HAND), in.path("crypt").asBoolean(false));
                case "deal_openings" -> openings(Math.clamp(in.path("count").asInt(4), 1, 8));
                case "submit_strategy" -> submit(in);
                default -> "There is no tool " + name + ".";
            };
        } catch (IllegalArgumentException e) {
            return "That didn't work: " + e.getMessage();
        }
    }

    private static String told(String name, JsonNode in) {
        return switch (name) {
            case "list_cards" -> "Counts " + (in.path("crypt").asBoolean(false) ? "the crypt" : "the library")
                    + (in.path("filter").asText("").isBlank() ? "" : ": " + in.path("filter").asText());
            case "get_card" -> "Reads " + in.path("name").asText();
            case "who_can_play" -> "Who can play " + in.path("card").asText() + "?";
            case "draw_chances" -> "Chance to draw " + String.join(" + ", strings(in.path("cards"))) + " in " + in.path("draws").asInt(HAND) + " cards";
            case "deal_openings" -> "Deals openings";
            case "submit_strategy" -> "Hands the strategy in";
            default -> name;
        };
    }

    /** A list, also when a model wrote it as one text. */
    private static List<String> strings(JsonNode n) {
        List<String> out = new ArrayList<>();
        if (n.isArray()) {
            n.forEach(x -> out.add(x.asText("").strip()));
        } else if (n.isTextual()) {
            String s = n.asText().strip();
            try {
                if (s.startsWith("[")) {
                    return strings(JSON.readTree(s));
                }
            } catch (java.io.IOException e) {
                // a name that begins so
            }
            out.add(s);
        }
        out.removeIf(String::isEmpty);
        return out;
    }

    // ---- the deck -----------------------------------------------------------------------------------------------

    private static String name(Ir.CardProgram p) {
        return p.name() + (p.traits().advanced() ? " (advanced)" : "");
    }

    private static int size(Map<Ir.CardProgram, Integer> pile) {
        return pile.values().stream().mapToInt(Integer::intValue).sum();
    }

    /** Matches an exact name first, then a part of one, then a type, a Discipline or a clan. */
    private static List<Ir.CardProgram> find(Map<Ir.CardProgram, Integer> pile, String text) {
        String f = text.strip().toLowerCase(Locale.ROOT).replaceAll("[\\[\\]]", "");
        String article = f.startsWith("the ") ? f.substring(4) + ", the" : f; // "The Rack" is "Rack, The"
        List<Ir.CardProgram> hits = pile.keySet().stream().filter(p -> name(p).equalsIgnoreCase(f) || p.name().equalsIgnoreCase(f) || p.name().equalsIgnoreCase(article))
                .toList();
        if (hits.isEmpty()) {
            hits = pile.keySet().stream().filter(p -> DeckCount.kinds(p).contains(f)).toList();
        }
        if (hits.isEmpty()) {
            hits = pile.keySet().stream().filter(p -> p.name().toLowerCase(Locale.ROOT).contains(f)
                    || p.name().toLowerCase(Locale.ROOT).contains(article)).toList();
        }
        return hits;
    }

    private String list(boolean fromCrypt, String filter) {
        Map<Ir.CardProgram, Integer> pile = fromCrypt ? crypt : library;
        int n = size(pile);
        int seen = fromCrypt ? CRYPT_DRAW : HAND;
        List<Ir.CardProgram> shown = filter.isBlank() ? List.copyOf(pile.keySet()) : find(pile, filter);
        int copies = shown.stream().mapToInt(pile::get).sum();
        StringBuilder b = new StringBuilder(fromCrypt ? "Crypt: " : "Library: ").append(n).append(" cards");
        if (!filter.isBlank()) {
            b.append("; \"").append(filter.strip()).append("\": ").append(copies).append(", at least one in the first ").append(seen).append(": ")
                    .append(DeckCount.percent(DeckCount.chance(n, copies, seen)));
        }
        shown.stream().sorted((x, y) -> pile.get(y) - pile.get(x)).forEach(p -> b.append("\n").append(pile.get(p)).append("x ").append(name(p))
                .append(" (").append(String.join(", ", DeckCount.kinds(p))).append("): ")
                .append(DeckCount.percent(DeckCount.chance(n, pile.get(p), seen))));
        return b.toString();
    }

    // ---- who plays what -----------------------------------------------------------------------------------------

    private static boolean has(Ir.CardProgram vampire, DisciplineLevel wanted) {
        return vampire.traits().disciplines().stream().flatMap(List::stream)
                .anyMatch(d -> d.discipline() == wanted.discipline() && (d.superior() || !wanted.superior()));
    }

    /** The modes of a card a vampire has the Disciplines and the clan for; a title or another requirement is not looked at. */
    static List<String> modes(Ir.CardProgram card, Ir.CardProgram vampire) {
        Ir.Traits t = card.traits();
        if (!t.clans().isEmpty() && t.clans().stream().noneMatch(vampire.traits().clans()::contains)) {
            return List.of();
        }
        List<List<DisciplineLevel>> ways = new ArrayList<>();
        card.modes().forEach(m -> {
            if (!m.selector().disciplines().isEmpty()) {
                ways.add(m.selector().disciplines());
            }
        });
        boolean basic = card.modes().isEmpty() || card.modes().stream().anyMatch(m -> m.selector().disciplines().isEmpty());
        Set<String> out = new LinkedHashSet<>();
        if (basic && (t.disciplines().isEmpty() || t.disciplines().stream().anyMatch(g -> g.stream().allMatch(d -> has(vampire, d))))) {
            out.add("basic");
        }
        ways.stream().filter(w -> w.stream().allMatch(d -> has(vampire, d)))
                .forEach(w -> out.add(w.stream().map(Object::toString).collect(Collectors.joining())));
        return List.copyOf(out);
    }

    /** Played by the Methuselah, with no minion needed. */
    private static boolean masterOnly(Ir.CardProgram p) {
        return p.traits().types().stream().allMatch(x -> x == CardType.MASTER || x == CardType.EVENT)
                && p.traits().disciplines().isEmpty() && p.traits().clans().isEmpty();
    }

    private static String needs(Ir.CardProgram p) {
        Ir.Traits t = p.traits();
        List<String> out = new ArrayList<>();
        if (!t.clans().isEmpty()) {
            out.add("clan " + String.join(" or ", t.clans()));
        }
        if (t.requirement() != null && !t.requirement().isBlank()) {
            out.add(t.requirement());
        }
        if (t.path() != null) {
            out.add("Path " + t.path());
        }
        return String.join("; ", out);
    }

    private String who(String card) {
        List<Ir.CardProgram> hits = find(library, card);
        if (hits.isEmpty()) {
            throw new IllegalArgumentException("the library has no \"" + card + "\"");
        }
        return hits.stream().limit(6).map(this::whoPlays).collect(Collectors.joining("\n\n"));
    }

    private String whoPlays(Ir.CardProgram p) {
        StringBuilder b = new StringBuilder(name(p));
        String needs = needs(p);
        if (!needs.isEmpty()) {
            b.append(" (requires ").append(needs).append(')');
        }
        if (masterOnly(p)) {
            return b.append(": played by you, no vampire needed").append(needs.isEmpty() ? "." : ", but for what it requires.").toString();
        }
        boolean any = false;
        for (Ir.CardProgram v : crypt.keySet()) {
            List<String> m = modes(p, v);
            if (!m.isEmpty()) {
                any = true;
                b.append("\n- ").append(crypt.get(v)).append("x ").append(name(v)).append(" (capacity ").append(v.traits().capacity());
                if (v.traits().title() != null) {
                    b.append(", ").append(v.traits().title());
                }
                b.append("): ").append(String.join(", ", m));
            }
        }
        if (!any) {
            b.append(": nobody in the crypt has the Disciplines or the clan by themselves; look for a card that gives them, or discard it.");
        }
        return b.toString();
    }

    // ---- chances ------------------------------------------------------------------------------------------------

    private String chances(List<String> wanted, int draws, boolean fromCrypt) {
        Map<Ir.CardProgram, Integer> pile = fromCrypt ? crypt : library;
        if (wanted.isEmpty() || wanted.size() > 6) {
            throw new IllegalArgumentException("name 1 to 6 cards");
        }
        int n = size(pile);
        int d = Math.clamp(draws, 1, n);
        List<Set<Ir.CardProgram>> groups = new ArrayList<>();
        StringBuilder b = new StringBuilder("Drawing ").append(d).append(" of ").append(n).append(" cards:");
        for (String w : wanted) {
            Set<Ir.CardProgram> g = new LinkedHashSet<>();
            for (String part : w.split("\\|")) {
                List<Ir.CardProgram> hits = find(pile, part);
                if (hits.isEmpty()) {
                    throw new IllegalArgumentException("the " + (fromCrypt ? "crypt" : "library") + " has no \"" + part.strip() + "\"");
                }
                g.addAll(hits);
            }
            groups.add(g);
            int copies = copies(pile, g);
            b.append("\n- ").append(w).append(" (").append(copies).append(copies == 1 ? " copy): " : " copies): ")
                    .append(DeckCount.percent(DeckCount.chance(n, copies, d)));
        }
        if (groups.size() > 1) {
            b.append("\nAt least one of each: ").append(DeckCount.percent(together(pile, groups, d)));
        }
        return b.toString();
    }

    private static int copies(Map<Ir.CardProgram, Integer> pile, Set<Ir.CardProgram> cards) {
        return cards.stream().mapToInt(pile::get).sum();
    }

    /** The chance of at least one card of every group in {@code draws}: inclusion and exclusion over the groups that stay out. */
    static double together(Map<Ir.CardProgram, Integer> pile, List<Set<Ir.CardProgram>> groups, int draws) {
        double p = 0;
        for (int s = 0; s < 1 << groups.size(); s++) {
            Set<Ir.CardProgram> out = new LinkedHashSet<>();
            for (int i = 0; i < groups.size(); i++) {
                if ((s >> i & 1) == 1) {
                    out.addAll(groups.get(i));
                }
            }
            double none = 1 - DeckCount.chance(size(pile), copies(pile, out), draws);
            p += Integer.bitCount(s) % 2 == 0 ? none : -none;
        }
        return Math.clamp(p, 0, 1);
    }

    private String openings(int count) {
        List<String> out = new ArrayList<>();
        for (int i = 1; i <= count; i++) {
            out.add("Opening " + i + "\n  crypt: " + deal(crypt, CRYPT_DRAW) + "\n  hand: " + deal(library, HAND));
        }
        return String.join("\n", out);
    }

    private String deal(Map<Ir.CardProgram, Integer> pile, int n) {
        List<String> all = new ArrayList<>();
        pile.forEach((p, c) -> all.addAll(Collections.nCopies(c, name(p) + (p.traits().crypt() ? " (" + p.traits().capacity() + ")" : ""))));
        Collections.shuffle(all, random);
        return String.join(", ", all.subList(0, Math.min(n, all.size())));
    }

    // ---- handing in ---------------------------------------------------------------------------------------------

    private static final List<String[]> PARTS = List.of(new String[]{"how_it_wins", "How it wins"}, new String[]{"crypt", "Crypt"},
            new String[]{"turn_by_turn", "Turn by turn"}, new String[]{"key_cards", "Key cards"}, new String[]{"combos", "Combinations"},
            new String[]{"missing_piece", "When a piece is missing"},
            new String[]{"defence", "Defence"}, new String[]{"table", "The table"});

    private String submit(JsonNode in) {
        List<String> wrong = new ArrayList<>();
        StringBuilder b = new StringBuilder();
        StringBuilder own = new StringBuilder(); // what is said of the deck itself: opposing cards belong in "table"
        for (String[] part : PARTS) {
            String text = part[0].equals("combos") ? combos(in.path("combos"), wrong) : in.path(part[0]).asText("").strip();
            if (text.isEmpty()) {
                if (!part[0].equals("combos")) {
                    wrong.add("\"" + part[0] + "\" is empty.");
                }
                continue;
            }
            if (!part[0].equals("table") && !part[0].equals("defence")) {
                own.append(text).append('\n');
            }
            b.append(b.isEmpty() ? "" : "\n\n").append("### ").append(part[1]).append('\n').append(text);
        }
        int words = b.toString().split("\\s+").length;
        if (words > MAX_WORDS) {
            wrong.add("It has " + words + " words; it is read before every decision of a game, so keep it under 700.");
        }
        List<String> foreign = foreign(own.toString());
        if (!strangers.containsAll(foreign)) {
            strangers.addAll(foreign);
            wrong.add("These cards are not in the deck: " + String.join(", ", foreign)
                    + ". If you meant opposing cards, name them in \"defence\" or \"table\" only.");
        }
        List<String> unused = library.entrySet().stream().filter(e -> e.getValue() >= MANY && !mentions(b.toString(), e.getKey().name()))
                .map(e -> e.getValue() + "x " + e.getKey().name()).toList();
        if (!unused.isEmpty() && !reminded) {
            reminded = true;
            wrong.add("You say nothing of " + String.join(", ", unused) + ". The deck holds that many for a reason: find it, or say in a word what they are for.");
        }
        if (!wrong.isEmpty()) {
            progress.accept("Not taken: " + String.join(" ", wrong));
            return "Not taken yet. Correct this and hand it in again, whole:\n- " + String.join("\n- ", wrong);
        }
        strategy = b.toString();
        fresh = true;
        return "Taken. End your message now, without another tool call.";
    }

    private String combos(JsonNode list, List<String> wrong) {
        StringBuilder b = new StringBuilder();
        int n = 0;
        for (JsonNode c : list) {
            String title = c.path("name").asText("").strip();
            String at = "Combination \"" + title + "\": ";
            List<String> cards = strings(c.path("cards"));
            List<Ir.CardProgram> by = new ArrayList<>();
            for (String v : strings(c.path("by"))) {
                List<Ir.CardProgram> hits = find(crypt, v);
                if (hits.isEmpty()) {
                    wrong.add(at + "the crypt has no \"" + v + "\".");
                }
                by.addAll(hits);
            }
            for (String card : cards) {
                List<Ir.CardProgram> hits = new ArrayList<>(find(library, card));
                if (hits.isEmpty() && !find(crypt, card).isEmpty()) {
                    continue; // a vampire's own ability is a piece of it
                }
                if (hits.isEmpty()) {
                    wrong.add(at + "the deck has no \"" + card + "\".");
                    continue;
                }
                for (Ir.CardProgram p : hits) {
                    if (masterOnly(p)) {
                        continue;
                    }
                    List<Ir.CardProgram> can = by.stream().filter(v -> !modes(p, v).isEmpty()).toList();
                    if (!by.isEmpty() && can.isEmpty()) {
                        wrong.add(at + by.stream().map(DeckTools::name).collect(Collectors.joining(" and ")) + " can't play " + name(p)
                                + " with their own Disciplines and clan (see who_can_play).");
                    }
                }
            }
            if (cards.isEmpty() || c.path("how").asText("").isBlank()) {
                wrong.add(at + "name its cards and how it goes.");
            }
            b.append(b.isEmpty() ? "" : "\n").append("- **").append(title).append("** (").append(String.join(" + ", cards));
            if (!by.isEmpty()) {
                b.append("; ").append(by.stream().map(DeckTools::name).distinct().collect(Collectors.joining(", ")));
            }
            b.append("): ").append(c.path("how").asText("").strip());
            if (++n == 6) {
                break;
            }
        }
        return b.toString();
    }

    /** The card is named, whole or by its first words ("Force of Will", "Soul Gem" for Soul Gem of Etrius). */
    private static boolean mentions(String text, String card) {
        String t = text.toLowerCase(Locale.ROOT);
        String[] words = card.toLowerCase(Locale.ROOT).replaceFirst(", the$", "").split("[ :]+");
        return t.contains(words[0] + (words.length > 1 && words[0].length() < 6 ? " " + words[1] : ""));
    }

    /** Cards named in the text that the deck doesn't hold. Only names of two words and more: "Awe" or "Forgery" may be just a word. */
    private List<String> foreign(String text) {
        Set<String> mine = new LinkedHashSet<>();
        crypt.keySet().forEach(p -> mine.add(p.name()));
        library.keySet().forEach(p -> mine.add(p.name()));
        List<String> out = new ArrayList<>();
        for (Ir.CardProgram p : registry.cards()) {
            String n = p.name();
            if (n.indexOf(' ') > 0 && text.contains(n) && !mine.contains(n) && mine.stream().noneMatch(m -> m.contains(n))
                    && Pattern.compile("(?<![\\p{L}])" + Pattern.quote(n) + "(?![\\p{L}])").matcher(text).find()) {
                out.add(n);
            }
        }
        return out.stream().distinct().toList();
    }
}
