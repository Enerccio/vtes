package com.github.enerccio.vtes.bots.llm;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.github.enerccio.vtes.cards.CardType;
import com.github.enerccio.vtes.dsl.ir.Ir;
import com.github.enerccio.vtes.engine.Bargains;
import com.github.enerccio.vtes.engine.CardRegistry;
import com.github.enerccio.vtes.engine.CardInstance;
import com.github.enerccio.vtes.engine.PlayerView;
import com.github.enerccio.vtes.engine.Question;
import com.github.enerccio.vtes.engine.Zone;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.Collectors;

/**
 * The tools of one LLM seat (docs/llm-player-prompt.md): everything it may read, all of it through the seat's own
 * {@link PlayerView}, and {@code answer}, the only one that decides anything. The same tools serve every model; a
 * {@link LlmClient} only carries the calls. One question is open at a time ({@link #open}); the seat's notepad stays.
 */
public final class PlayerTools implements Toolbox {

    /** The model's answer: the option, its reason, the options it wants next, and whether it is done with this action. */
    public record Answer(String optionId, String reason, List<String> then, boolean passAction) {
    }

    private static final ObjectMapper JSON = new ObjectMapper();
    private static final int MAX_NOTES = 12;
    private static final String DONE = "Your answer is in and the game goes on. End your message now, without another tool call: the next "
            + "question comes as the next message.";

    private final String plan;
    private final List<String> notes = new ArrayList<>();
    private final List<Chat.Lookup> lookups = new ArrayList<>();
    private PlayerView view;
    private Question question;
    private Answer answer;
    private boolean fresh;
    private int refused;
    private final Map<String, Integer> calls = new TreeMap<>();

    /** @param plan the deck's plan as written, or null */
    public PlayerTools(String plan) {
        this.plan = plan;
    }

    /** Puts a question to the model: the tools read the table as this view sees it now. */
    public synchronized void open(PlayerView view, Question question) {
        this.view = view;
        this.question = question;
        this.answer = null;
        this.fresh = false;
        this.refused = 0;
        this.lookups.clear();
    }

    /** Takes the question away: a late call of the model finds nothing to answer. */
    public synchronized Answer close() {
        Answer a = answer;
        view = null;
        question = null;
        answer = null;
        return a;
    }

    @Override
    public List<Tool> tools() {
        return TOOLS;
    }

    @Override
    public synchronized boolean answered() {
        return answer != null;
    }

    @Override
    public synchronized boolean takeFresh() {
        boolean f = fresh;
        fresh = false;
        return f;
    }

    /** Answers refused since the question was put. */
    public synchronized int refused() {
        return refused;
    }

    public synchronized List<String> notes() {
        return List.copyOf(notes);
    }

    /** How often each tool was called. */
    public synchronized Map<String, Integer> calls() {
        return new TreeMap<>(calls);
    }

    // ---- the tools ----------------------------------------------------------------------------------------------

    /** A tool as a model is told about it; {@code schema} is the JSON schema of its input. */
    public record Tool(String name, String description, ObjectNode schema) {
    }

    /** An input of a tool; the type {@code strings} is a list of texts. */
    public record Arg(String name, String type, String description, boolean required) {
    }

    public static Tool tool(String name, String description, Arg... args) {
        ObjectNode s = JSON.createObjectNode().put("type", "object");
        ObjectNode props = s.putObject("properties");
        ArrayNode required = s.putArray("required");
        for (Arg a : args) {
            ObjectNode p = props.putObject(a.name());
            if (a.type().equals("strings")) {
                p.put("type", "array").putObject("items").put("type", "string");
            } else {
                p.put("type", a.type());
            }
            p.put("description", a.description());
            if (a.required()) {
                required.add(a.name());
            }
        }
        s.put("additionalProperties", false);
        return new Tool(name, description, s);
    }

    public static Arg opt(String name, String type, String description) {
        return new Arg(name, type, description, false);
    }

    public static Arg req(String name, String type, String description) {
        return new Arg(name, type, description, true);
    }

    public static final List<Tool> TOOLS = List.of(
            tool("get_table", "The whole table as you see it: turn, phase, seating from you clockwise, pool, victory points, the Edge, "
                    + "every minion with its blood, Disciplines and cards on it, and your hand and uncontrolled region."),
            tool("get_card", "A card's exact text and how the engine plays it. Give name or iid.",
                    opt("name", "string", "The card's name, or part of it"),
                    opt("iid", "integer", "The number of a card you can see (iid)"),
                    opt("rulings", "boolean", "Also its rulings (default false)")),
            tool("get_action", "The action under way: who acts, on whom, stealth, intercepts, bleed, the cards played in it, and "
                    + "the combat or the referendum in it."),
            tool("get_deck", "What is left of your deck, counted: copies of every card still to draw, with the chance that it is the "
                    + "next card and that you draw at least one within a number of draws.",
                    opt("filter", "string", "Only these: part of a card's name, a type (master, reaction), a Discipline (dom) or a clan"),
                    opt("draws", "integer", "How many draws to work the chances out for (default 1)"),
                    opt("crypt", "boolean", "Your crypt instead of your library (default false)")),
            tool("get_ash_heap", "The burned and used cards in a Methuselah's ash heap, counted: what they have already spent.",
                    req("seat", "integer", "The seat")),
            tool("get_log", "The latest lines of the game's log.", opt("lines", "integer", "How many (default 30)")),
            tool("get_plan", "Your deck's plan: who acts, the combos, what to hold."),
            tool("note", "Writes a line to your notepad. You see it with every later question of the game.",
                    req("text", "string", "One short line")),
            tool("answer", "Answers the question, the only way to act. Its result is your next question, to be answered the same way, or "
                    + "word that there is none for now.",
                    req("option_id", "string", "The id of one option, copied exactly"),
                    req("reason", "string", "One line on why, for the log"),
                    opt("then", "strings", "Ids of options to take next, in order, if they are offered right after this "
                            + "(for example the rest of your transfers). Dropped as soon as one is not offered."),
                    opt("pass_action", "boolean", "true: also pass on everything offered to you now for the rest of this action. "
                            + "You are asked again only if something new is offered.")));

    /** Runs a tool. A mistake of the model comes back as text it can act on, never as a failure of the game. */
    @Override
    public synchronized String call(String name, JsonNode in) {
        String out = run(name, in);
        if (view != null && !(name.equals("answer") && answer != null)) {
            lookups.add(new Chat.Lookup(name, in.toString(), out));
        }
        return out;
    }

    /** The tools called for the question so far, but for the answer that was taken. */
    public synchronized List<Chat.Lookup> lookups() {
        return List.copyOf(lookups);
    }

    private String run(String name, JsonNode in) {
        calls.merge(name, 1, Integer::sum);
        if (view == null || answer != null) {
            return DONE;
        }
        try {
            return switch (name) {
                case "get_table" -> table();
                case "get_card" -> card(in);
                case "get_action" -> action();
                case "get_deck" -> DeckCount.of(view, in.path("crypt").asBoolean(false)).text(
                        in.path("crypt").asBoolean(false) ? "crypt" : "library", in.path("filter").asText(""), in.path("draws").asInt(1));
                case "get_ash_heap" -> ashHeap(in.path("seat").asInt(-1));
                case "get_log" -> {
                    List<String> log = view.log(0);
                    yield String.join("\n", log.subList(Math.max(0, log.size() - Math.clamp(in.path("lines").asInt(30), 1, 200)), log.size()));
                }
                case "get_plan" -> plan == null ? "Your deck has no plan. Play to its cards." : plan;
                case "note" -> note(in.path("text").asText(""));
                case "answer" -> answer(in);
                default -> "There is no tool " + name + ".";
            };
        } catch (IllegalArgumentException e) {
            return "That didn't work: " + e.getMessage();
        }
    }

    private String note(String text) {
        if (text.isBlank()) {
            return "The note is empty.";
        }
        notes.add("turn " + view.turnNumber() + ": " + (text.length() > 300 ? text.substring(0, 300) : text).strip().replace('\n', ' '));
        if (notes.size() > MAX_NOTES) {
            notes.removeFirst();
        }
        return "Noted.";
    }

    private String answer(JsonNode in) {
        if (answer != null) {
            return DONE;
        }
        String id = in.path("option_id").asText("").strip();
        if (question.options().stream().noneMatch(o -> o.id().equals(id))) {
            refused++;
            // a label instead of an id is taken when it can only mean one option
            List<Question.Option> named = question.options().stream().filter(o -> o.label().equalsIgnoreCase(id)).toList();
            if (named.size() != 1) {
                return "\"" + id + "\" is not one of the options. Answer with one of these ids:\n" + options();
            }
            answer = new Answer(named.getFirst().id(), in.path("reason").asText(""), List.of(), false);
            fresh = true;
            return DONE;
        }
        List<String> then = new ArrayList<>();
        in.path("then").forEach(x -> then.add(x.asText()));
        answer = new Answer(id, in.path("reason").asText(""), List.copyOf(then), in.path("pass_action").asBoolean(false));
        fresh = true;
        return DONE;
    }

    // ---- what they say ------------------------------------------------------------------------------------------

    public synchronized String question() {
        String owed = question.kind().equals("referendum.polling") && view.owesVote()
                ? "\n(You promised your votes for this referendum.)" : "";
        return question.kind() + ": " + question.prompt() + owed + word() + "\n" + options();
    }

    /** The seat's own promises that an answer to the question could break. */
    private String word() {
        int me = view.seat();
        StringBuilder b = new StringBuilder();
        if (question.kind().equals("action.block") && view.action() != null
                && view.promised(me, Bargains.NO_BLOCK, view.action().actingSeat())) {
            b.append("\n(You promised ").append(view.name(view.action().actingSeat())).append(" not to block this turn: a block breaks it.)");
        }
        if (question.kind().equals("minion.action") || question.kind().equals("minion.take_action")) {
            int prey = view.prey(me);
            if (view.promised(me, Bargains.NO_BLEED, prey)) {
                b.append("\n(You promised ").append(view.name(prey)).append(" not to bleed them this turn: a bleed of them breaks it.)");
            }
            if (view.promised(me, Bargains.NO_POOL, prey)) {
                b.append("\n(You promised ").append(view.name(prey)).append(" no political action that costs them pool this turn: one breaks it.)");
            }
        }
        return b.toString();
    }

    private String options() {
        return question.options().stream().map(o -> "- " + o.id() + " = " + o.label() + (o.pass() ? " (pass)" : reach(o)))
                .collect(Collectors.joining("\n"));
    }

    /** Whether a blocker's intercept is enough as things stand. */
    private String reach(Question.Option o) {
        if (!question.kind().equals("action.block") || !o.id().matches("block:\\d{1,6}")) {
            return "";
        }
        int intercept = view.intercept(Integer.parseInt(o.id().substring(6)));
        int stealth = view.stealth();
        return " (intercept " + intercept + " against stealth " + stealth + (intercept >= stealth ? ": enough" : ": too little without more") + ")";
    }

    private String who(int seat) {
        return seat == view.seat() ? "you" : view.name(seat) + " (seat " + seat + ")";
    }

    private String role(int seat) {
        boolean prey = view.prey(view.seat()) == seat;
        boolean predator = view.predator(view.seat()) == seat;
        return seat == view.seat() ? "YOU" : prey && predator ? "YOUR PREY AND PREDATOR" : prey ? "YOUR PREY"
                : predator ? "YOUR PREDATOR" : "cross-table";
    }

    public synchronized String table() {
        StringBuilder b = new StringBuilder("Turn ").append(view.turnNumber()).append(", ")
                .append(view.phase().name().toLowerCase(Locale.ROOT)).append(" phase of ").append(who(view.turnPlayer())).append(". Edge: ")
                .append(view.edge() < 0 ? "nobody" : who(view.edge())).append('.');
        for (int i = 0; i < view.players(); i++) {
            int s = (view.seat() + i) % view.players();
            if (view.ousted(s)) {
                b.append("\n\nSeat ").append(s).append(", ").append(view.name(s)).append(": ousted, VP ").append(view.vp(s));
                continue;
            }
            b.append("\n\nSeat ").append(s).append(", ").append(view.name(s)).append(", ").append(role(s)).append(": pool ")
                    .append(view.pool(s)).append(", VP ").append(view.vp(s)).append(", hand ").append(view.count(s, Zone.HAND))
                    .append(", library ").append(view.count(s, Zone.LIBRARY)).append(view.limited() ? " (recursions left: " + view.recursions(s) + ")" : "").append(", crypt ").append(view.count(s, Zone.CRYPT))
                    .append(", votes ").append(view.visibleVotes(s));
            minions(b, "ready", view.publicZone(s, Zone.READY));
            minions(b, "torpor", view.publicZone(s, Zone.TORPOR));
            minions(b, "incapacitated", view.publicZone(s, Zone.INCAPACITATED));
            List<Integer> inPlay = view.publicZone(s, Zone.IN_PLAY);
            if (!inPlay.isEmpty()) {
                b.append("\n  in play: ").append(inPlay.stream().map(this::other).collect(Collectors.joining(", ")));
            }
            if (s == view.seat()) {
                b.append("\n  your uncontrolled region: ").append(view.uncontrolled().isEmpty() ? "empty"
                        : view.uncontrolled().stream().map(this::uncontrolled).collect(Collectors.joining(", ")));
                b.append("\n  your hand: ").append(view.hand().isEmpty() ? "empty"
                        : view.hand().stream().map(c -> view.cardName(c) + " #" + c).collect(Collectors.joining(", ")));
            } else {
                List<Integer> blood = view.uncontrolledBlood(s);
                b.append("\n  uncontrolled: ").append(blood.isEmpty() ? "none" : blood.size() + " face down, blood on them " + blood);
                List<Integer> open = view.handOf(s);
                if (open != null) {
                    b.append("\n  open hand: ").append(open.stream().map(view::cardName).collect(Collectors.joining(", ")));
                }
            }
        }
        if (view.bargains()) {
            var promises = view.promises();
            if (!promises.isEmpty()) {
                b.append("\n\nPromises made:");
                // the last ones, and every broken one: a grudge isn't forgotten
                for (int i = 0; i < promises.size(); i++) {
                    if (i >= promises.size() - 6 || promises.get(i).broken()) {
                        b.append("\n- ").append(view.promiseText(promises.get(i))).append(promises.get(i).broken()
                                ? " (turn " + promises.get(i).turn() + ")" : "");
                    }
                }
            }
        }
        return b.toString();
    }

    private void minions(StringBuilder b, String region, List<Integer> iids) {
        for (int m : iids) {
            b.append("\n  ").append(region).append(": ").append(minion(m));
        }
    }

    private String minion(int iid) {
        CardInstance c = view.card(iid);
        PlayerView.MinionInfo m = view.minion(iid);
        StringBuilder b = new StringBuilder(view.cardName(iid)).append(" #").append(iid).append(" (");
        if (m.vampire()) {
            b.append("blood ").append(c.counters()).append('/').append(m.capacity());
        } else {
            b.append("ally, life ").append(c.counters());
        }
        b.append(c.locked() ? ", LOCKED" : ", unlocked");
        if (!m.clans().isEmpty()) {
            b.append(", ").append(String.join("/", m.clans()));
        }
        if (m.sect() != null) {
            b.append(", ").append(m.sect());
        }
        if (m.title() != null) {
            b.append(", ").append(m.title());
        }
        if (m.votes() > 0) {
            b.append(", ").append(m.votes()).append(m.votes() == 1 ? " vote" : " votes");
        }
        if (!m.disciplines().isEmpty()) {
            b.append(", ").append(m.disciplines().stream().map(Object::toString).collect(Collectors.joining()));
        }
        if (m.bleed() != 1) {
            b.append(", bleed ").append(m.bleed());
        }
        if (m.strength() != 1) {
            b.append(", strength ").append(m.strength());
        }
        b.append(')');
        attached(b, c);
        return b.toString();
    }

    private void attached(StringBuilder b, CardInstance c) {
        List<Integer> on = c.attached().stream().filter(view::sees).toList();
        if (!on.isEmpty()) {
            b.append(" with ").append(on.stream().map(this::other).collect(Collectors.joining(", ")));
        }
    }

    private String other(int iid) {
        CardInstance c = view.card(iid);
        StringBuilder b = new StringBuilder(view.cardName(iid)).append(" #").append(iid);
        if (c.counters() > 0) {
            b.append(" [").append(c.counters()).append(view.program(iid).traits().types().contains(CardType.RETAINER) ? " life]" : " counters]");
        }
        if (c.locked()) {
            b.append(" [locked]");
        }
        attached(b, c);
        return b.toString();
    }

    private String uncontrolled(int iid) {
        CardInstance c = view.card(iid);
        Ir.Traits t = view.program(iid).traits();
        return view.cardName(iid) + " #" + iid + " (blood " + c.counters() + " of " + (t.capacity() != null ? t.capacity() : t.life()) + ")"
                + contest(iid);
    }

    /** A warning on a unique vampire that is in play already: bringing it out would contest it (Rulebook p. 17). */
    private String contest(int iid) {
        if (view.program(iid).traits().text().contains("Non-unique")) {
            return "";
        }
        for (int s = 0; s < view.players(); s++) {
            for (Zone z : List.of(Zone.READY, Zone.TORPOR)) {
                if (view.publicZone(s, z).stream().anyMatch(m -> view.cardName(m).equals(view.cardName(iid)))) {
                    return " [UNIQUE and already in play" + (s == view.seat() ? "" : " with " + who(s)) + ": it would be contested]";
                }
            }
        }
        return "";
    }

    public synchronized String action() {
        StringBuilder b = new StringBuilder();
        PlayerView.ActionInfo a = view.action();
        if (a != null) {
            b.append(view.cardName(a.acting())).append(" #").append(a.acting()).append(" of ").append(who(a.actingSeat())).append(": ")
                    .append(a.kind().replace('_', ' ')).append(a.target() < 0 ? " (undirected)" : " at " + who(a.target()));
            if (a.victim() >= 0 && view.sees(a.victim())) {
                b.append(", on ").append(view.cardName(a.victim())).append(" #").append(a.victim());
            }
            b.append(". Stealth ").append(view.stealth());
            if (a.kind().equals("bleed")) {
                b.append(", bleed ").append(view.bleedAmount());
            }
            if (a.blocker() >= 0) {
                b.append(". ").append(a.blocked() ? "Blocked by " : "Block attempted by ").append(view.cardName(a.blocker()))
                        .append(" with intercept ").append(view.intercept(a.blocker()));
            }
            b.append('.');
            if (!view.played().isEmpty()) {
                b.append("\nPlayed: ").append(view.played().stream().map(p -> p.card() + " by " + (p.minion() >= 0 ? view.cardName(p.minion()) + " of " : "")
                        + who(p.seat())).collect(Collectors.joining(", ")));
            }
        }
        PlayerView.CombatInfo c = view.combat();
        if (c != null) {
            b.append(b.isEmpty() ? "" : "\n").append("Combat, ").append(view.combatStep()).append(": ").append(minion(c.acting()))
                    .append(" against ").append(minion(c.opposing()));
        }
        PlayerView.ReferendumInfo r = view.referendum();
        if (r != null) {
            b.append(b.isEmpty() ? "" : "\n").append("Referendum: ").append(r.card() < 0 ? "a blood hunt or an ability's"
                            : view.sees(r.card()) ? view.cardName(r.card()) : "cancelled, its card is back in hand")
                    .append(r.callerSeat() < 0 ? "" : ", called by " + who(r.callerSeat())).append("; ").append(r.votesFor()).append(" for, ")
                    .append(r.votesAgainst()).append(" against so far");
            if (r.allocation() != null) {
                b.append("; allocated: ");
                for (int s = 0; s < view.players(); s++) {
                    if (r.points(s) != 0) {
                        b.append(who(s)).append(' ').append(r.points(s)).append(' ');
                    }
                }
            }
            if (!r.chosen().isEmpty()) {
                b.append("; chosen: ").append(r.chosen().stream().map(this::who).collect(Collectors.joining(", ")));
            }
        }
        return b.isEmpty() ? "No action, combat or referendum is under way." : b.toString();
    }

    private String ashHeap(int seat) {
        if (seat < 0 || seat >= view.players()) {
            throw new IllegalArgumentException("seats are 0 to " + (view.players() - 1));
        }
        Map<String, Integer> n = new LinkedHashMap<>();
        view.publicZone(seat, Zone.ASH_HEAP).stream().map(view::cardName).sorted().forEach(c -> n.merge(c, 1, Integer::sum));
        return n.isEmpty() ? "Empty." : n.entrySet().stream().sorted(Map.Entry.<String, Integer>comparingByValue(Comparator.reverseOrder()))
                .map(e -> e.getValue() + "x " + e.getKey()).collect(Collectors.joining(", "));
    }

    private String card(JsonNode in) {
        if (in.path("iid").canConvertToInt()) {
            int iid = in.path("iid").asInt();
            if (iid < 0 || iid >= view.cards()) {
                throw new IllegalArgumentException("there is no card #" + iid);
            }
            return whole(view.program(iid), in.path("rulings").asBoolean(false));
        }
        return named(view.registry(), in);
    }

    /** The card a model asks for by name (or part of it), whole, and with its rulings when it wants them. */
    /** {@link #brief} of the card named in {@code name}, with the meaning of the engine's calls and, when asked, its rulings. */
    static String named(CardRegistry registry, JsonNode in) {
        String name = in.path("name").asText("").strip();
        if (name.isEmpty()) {
            throw new IllegalArgumentException("give the card's name");
        }
        List<Ir.CardProgram> all = registry.cards();
        String article = name.toLowerCase(Locale.ROOT).startsWith("the ") ? name.substring(4) + ", The" : name; // "The Rack" is "Rack, The"
        List<Ir.CardProgram> hits = all.stream().filter(c -> c.name().equalsIgnoreCase(name) || c.name().equalsIgnoreCase(article)).toList();
        if (hits.isEmpty()) {
            hits = all.stream().filter(c -> c.name().toLowerCase(Locale.ROOT).contains(name.toLowerCase(Locale.ROOT))).toList();
        }
        if (hits.isEmpty()) {
            throw new IllegalArgumentException("no card is named \"" + name + "\"");
        }
        if (hits.size() > 1) {
            return "Several cards match: " + hits.stream().limit(15).map(c -> c.name() + (c.traits().crypt() ? " (group "
                    + c.traits().group() + (c.traits().advanced() ? ", advanced" : "") + ")" : "")).collect(Collectors.joining(", "))
                    + ".\n" + CardRules.card(hits.getFirst());
        }
        return whole(hits.getFirst(), in.path("rulings").asBoolean(false));
    }

    /** {@link #brief}, with the meaning of the engine's calls and, when asked, the rulings. */
    public static String whole(Ir.CardProgram p, boolean rulings) {
        StringBuilder b = new StringBuilder(brief(p));
        CardRules.glossary(p).forEach((k, d) -> b.append("\n  (").append(k).append(": ").append(d).append(')'));
        if (rulings) {
            p.rulings().forEach(r -> b.append("\nruling: ").append(r.note() == null ? "" : r.note()).append(" [").append(r.reference()).append(']'));
        }
        return b.toString();
    }

    /** The card's text and the engine's lines, without the glossary: what goes along with a question. */
    public static String brief(Ir.CardProgram p) {
        StringBuilder b = new StringBuilder(CardRules.card(p));
        CardRules.engine(p).forEach(l -> b.append("\n  engine: ").append(l));
        return b.toString();
    }

    /** The cards the question is about: those its options name by number, and the ones in hand they play. */
    public synchronized Set<Integer> cardsInOptions() {
        Set<Integer> out = new LinkedHashSet<>();
        for (Question.Option o : question.options()) {
            for (String part : o.id().split(":")) {
                if (part.matches("\\d{1,6}")) {
                    int iid = Integer.parseInt(part);
                    // an id also holds numbers that are no cards: only a card its label names counts
                    if (iid < view.cards() && view.sees(iid) && o.label().contains(view.cardName(iid))) {
                        out.add(iid);
                    }
                }
            }
        }
        return out;
    }
}
