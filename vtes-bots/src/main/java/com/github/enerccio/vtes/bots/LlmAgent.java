package com.github.enerccio.vtes.bots;

import com.github.enerccio.vtes.bots.llm.DeckCount;
import com.github.enerccio.vtes.bots.llm.LlmClient;
import com.github.enerccio.vtes.bots.llm.Chat;
import com.github.enerccio.vtes.bots.llm.PlayerMind;
import com.github.enerccio.vtes.bots.llm.PlayerTools;
import com.github.enerccio.vtes.bots.llm.Story;
import com.github.enerccio.vtes.dsl.ir.Ir;
import com.github.enerccio.vtes.engine.Agent;
import com.github.enerccio.vtes.engine.PlayerView;
import com.github.enerccio.vtes.engine.Question;
import com.github.enerccio.vtes.engine.Zone;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.BiFunction;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * A seat played by a language model (docs/llm-player-prompt.md). The model gets each question with the table and the log
 * since the last one, reads more through its {@link PlayerTools}, and answers with an option's id; the engine offers only
 * legal options, so whatever it answers is a legal game.
 * <p>
 * A {@link RuleBot} sits behind it: it answers the few routine questions, and any question the model fails (no answer after
 * {@value #TRIES} tries, a client that is gone or out of its allowance, more than {@link Config#perTurn} questions in one
 * turn), so a game always goes on. The conversation starts anew each turn; what the model wants to keep it notes.
 */
public final class LlmAgent implements Agent, AutoCloseable {

    static final int TRIES = 3;
    private static final int LOG_LINES = 60;

    /**
     * @param routine question kinds the rule bot answers
     * @param perTurn questions a turn put to the model at most, against a model that goes round in circles
     * @param story   every question is a conversation of its own that tells the {@link Story} so far; else a turn's questions
     *                are one conversation, and only notes go from turn to turn
     */
    public record Config(Set<String> routine, int perTurn, boolean story, boolean traitor) {
        public static final Config DEFAULT = new Config(Set.of("play.reduce", "replace", "replace.extra", "rescue.cost",
                "trophy.search", "trophy.move", "diablerie.equipment"), 60, false, false);
        public static final Config STORY = new Config(DEFAULT.routine(), DEFAULT.perTurn(), true, false);

        /** The same for a seat that may break its promises (its prompt says when that is worth it), or may not. */
        public Config traitor(boolean on) {
            return new Config(routine, perTurn, story, on);
        }
    }

    /** One decision, for the record: who made it ("model", "rules", "then", "pass", "only") and why. */
    public record Decision(int turn, String kind, String option, String by, String reason) {
    }

    /** What the seat did over the game. */
    public record Stats(Map<String, Integer> by, Map<String, Integer> asked, Map<String, Integer> tools, int refused, int failures,
                        String lastFailure, LlmClient.Usage usage) {
    }

    private final Config config;
    private final BiFunction<String, PlayerTools, LlmClient> clients;
    private final Function<String, String> plans;
    private final RuleBot rules;
    private Consumer<Decision> listener = d -> { };

    private PlayerTools tools;
    private LlmClient client;
    private Set<Integer> deck = Set.of();

    private int turn = -1;
    private int askedThisTurn;
    private int logged;
    private String lastTable = "";
    private final Set<Integer> explained = new HashSet<>();
    private final Deque<String> then = new ArrayDeque<>();
    private final Declined declined = new Declined();
    private final Story story = new Story();
    private Consumer<Chat.Entry> recorder = e -> { };
    private com.github.enerccio.vtes.bots.llm.DeckNotes.Writer summaries;
    private PlayerMind.Self self;
    /** The model can't be asked any more: why, or null. */
    private String gone;

    private final Map<String, Integer> by = new TreeMap<>();
    private final Map<String, Integer> asked = new TreeMap<>();
    private int refused;
    private int failures;
    private String lastFailure;

    /**
     * @param clients makes the model's client from the system prompt and the seat's tools
     * @param plans   the text of a deck's plan by the deck's name, or null
     * @param rules   the bot behind the model
     */
    public LlmAgent(Config config, BiFunction<String, PlayerTools, LlmClient> clients, Function<String, String> plans, RuleBot rules) {
        this.config = config;
        this.clients = clients;
        this.plans = plans;
        this.rules = rules;
    }

    /** Writes the summary of each cycle for the {@link Story} (without one, the seat's last decisions stand for it). */
    public LlmAgent summaries(com.github.enerccio.vtes.bots.llm.DeckNotes.Writer writer) {
        this.summaries = writer;
        return this;
    }

    /** Who the model is, for a computer player with a name: the end of its system prompt, after what every seat with the deck is told. */
    public LlmAgent self(PlayerMind.Self self) {
        this.self = self;
        return this;
    }

    /** Told of everything the model is sent and answers, but for what {@link PlayerMind.Self#shown} leaves out. */
    public LlmAgent recorder(Consumer<Chat.Entry> recorder) {
        this.recorder = recorder;
        return this;
    }

    private void record(Chat.Kind kind, PlayerView v, String question, String sent, List<Chat.Lookup> lookups, String reply, String reason, long begun) {
        recorder.accept(new Chat.Entry(kind, v.seat(), v.turnNumber(), -1, question, sent, lookups, reply, reason,
                (System.nanoTime() - begun) / 1_000_000));
    }

    /** What the seat remembers of the game, with {@link Config#story}. */
    public Story story() {
        return story;
    }

    /** Told of every decision with more than one option as it is made. */
    public LlmAgent listener(Consumer<Decision> listener) {
        this.listener = listener;
        return this;
    }

    @Override
    public String choose(PlayerView v, Question q) {
        rules.observe(v);
        if (q.options().size() == 1) {
            return q.options().getFirst().id();
        }
        if (v.turnNumber() != turn) {
            turn = v.turnNumber();
            askedThisTurn = 0;
            if (!config.story()) {
                fresh();
            } else if (v.turnPlayer() == v.seat() && gone == null) {
                nextCycle(v, summaries == null ? null : (system, message) -> {
                    long begun = System.nanoTime();
                    String text = summaries.write(system, message);
                    record(Chat.Kind.SUMMARY, v, "", system + "\n\n" + message, List.of(), text, "", begun);
                    return text;
                });
            }
        }
        String next = then.poll();
        if (next != null) {
            if (offered(q, next)) {
                return decide(v, q, next, "then", "");
            }
            then.clear();
        }
        String pass = idle(v, q) ? q.options().stream().filter(Question.Option::pass).map(Question.Option::id).findFirst().orElse(null)
                : pass(v, q);
        if (pass != null) {
            return decide(v, q, pass, "pass", "");
        }
        if (routine(v, q) || gone != null || askedThisTurn >= config.perTurn()) {
            return byRules(v, q);
        }
        PlayerTools.Answer a = ask(v, q);
        if (a == null) {
            return byRules(v, q);
        }
        then.addAll(a.then());
        boolean passed = q.option(a.optionId()).pass();
        if (v.actionId() >= 0 && (a.passAction() || passed && bystander(v) && !q.kind().startsWith("referendum."))) {
            declined.add(v.actionId(), v.action() == null ? -1 : v.action().target(), q);
        }
        return decide(v, q, a.optionId(), "model", a.reason());
    }

    /** The action is neither the seat's own nor at it: what it declined once there, it is not asked again. */
    private static boolean bystander(PlayerView v) {
        PlayerView.ActionInfo a = v.action();
        return a != null && a.actingSeat() != v.seat() && a.target() != v.seat();
    }

    private void nextCycle(PlayerView v, com.github.enerccio.vtes.bots.llm.DeckNotes.Writer writer) {
        tell(v);
        if (story.told()) {
            story.nextCycle(v.turnNumber(), writer, SUMMARY + "\nYou play " + v.name(v.seat()) + ", your prey is " + v.name(v.prey(v.seat()))
                    + ", your predator " + v.name(v.predator(v.seat())) + ".\n");
        }
    }

    /**
     * Sees a question that was answered before (a saved game played again), without asking the model; the story is told again
     * from the reasons and summaries kept.
     *
     * @param id      the answer it was given
     * @param reason  the reason kept with it, or empty
     * @param summary the summary kept from a turn, or null
     */
    public void skip(PlayerView v, Question q, String id, String reason, java.util.function.IntFunction<String> summary) {
        rules.choose(v, q);
        if (!config.story()) {
            return;
        }
        if (v.turnNumber() != turn) {
            turn = v.turnNumber();
            if (v.turnPlayer() == v.seat()) {
                String kept = summary.apply(turn);
                nextCycle(v, kept == null ? null : (system, message) -> kept);
            }
        }
        if (q.options().size() > 1) {
            tell(v);
            story.decision(q.kind(), q.option(id).label(), q.option(id).pass(), reason);
        }
    }

    /** What was declined in the action under way. Bounced to somebody else, the action is another matter: nothing holds. */
    static final class Declined {
        private int action = -1;
        private int target;
        private final Set<String> ids = new HashSet<>();

        void add(int action, int target, Question q) {
            if (action != this.action || target != this.target) {
                ids.clear();
            }
            this.action = action;
            this.target = target;
            q.options().forEach(o -> ids.add(o.id()));
        }

        /** Whether the question offers nothing that wasn't declined. */
        boolean all(int action, int target, Question q) {
            return action >= 0 && action == this.action && target == this.target
                    && q.options().stream().allMatch(o -> o.pass() || ids.contains(o.id()));
        }
    }

    /** A question whose answer makes no difference, so that it is a pass. */
    private static boolean idle(PlayerView v, Question q) {
        if (truce(q)) { // no bleed against no block, when the prey has nobody to block with
            return v.publicZone(v.prey(v.turnPlayer()), Zone.READY).stream().allMatch(m -> v.card(m).locked());
        }
        // waking once the action has resolved, with no card in hand that is played then
        if (q.kind().equals("action.after") || q.kind().equals("action.after_combat")) {
            return q.options().stream().allMatch(o -> o.pass() || wakes(v, o)) && v.hand().stream().noneMatch(i -> late(v.program(i)));
        }
        // waking for an action the seat may not block; if it is bounced to the seat, it is asked then
        PlayerView.ActionInfo a = v.action();
        if (a == null || !q.kind().equals("action.reactions") && !q.kind().equals("card.as_played") || a.kind().equals("political")
                || v.combat() != null || !bystander(v) || a.target() < 0 && (v.prey(a.actingSeat()) == v.seat() || v.predator(a.actingSeat()) == v.seat())) {
            return false;
        }
        return q.options().stream().allMatch(o -> o.pass() || wakes(v, o));
    }

    private static final Set<String> LATE = Set.of("after_resolution", "after_combat", "any_time", "blood_gained");

    /** Whether a card, or one of its modes, may be played after an action has resolved (Fast Reaction, for which a minion may wake then). */
    static boolean late(Ir.CardProgram p) {
        return p.modes().stream().map(Ir.ModeProgram::play).anyMatch(x -> x != null && x.when() != null && LATE.contains(x.when().timing().name()));
    }

    private static boolean truce(Question q) {
        return q.kind().equals("bargain.offer") || q.kind().equals("bargain.answer");
    }

    private static boolean wakes(PlayerView v, Question.Option o) {
        String[] id = o.id().split(":");
        if (id.length < 3 || !id[0].equals("play") || !id[1].matches("\\d{1,6}") || !id[2].matches("\\d{1,3}")) {
            return false;
        }
        Ir.CardProgram p = v.program(Integer.parseInt(id[1])); // play:<card>:<mode>:<minion>
        return p.tags().contains("wake") || p.modes().get(Integer.parseInt(id[2])).tags().contains("wake");
    }

    private static boolean offered(Question q, String id) {
        return q.options().stream().anyMatch(o -> o.id().equals(id));
    }

    /** The pass of a question that offers nothing but what the model declined for the rest of this action, or null. */
    private String pass(PlayerView v, Question q) {
        if (!declined.all(v.actionId(), v.action() == null ? -1 : v.action().target(), q)) {
            return null;
        }
        return q.options().stream().filter(Question.Option::pass).map(Question.Option::id).findFirst().orElse(null);
    }

    private boolean routine(PlayerView v, Question q) {
        // the unlock phase with nothing but the Edge and what triggers by itself
        boolean unlock = q.kind().equals("unlock") && q.options().stream()
                .allMatch(o -> o.pass() || o.id().equals("edge") || o.id().startsWith("trigger:"));
        // a truce about bleeds and blocks when it has no minion to do either
        boolean truce = truce(q) && v.publicZone(v.seat(), Zone.READY).isEmpty();
        return unlock || truce || config.routine().contains(q.kind());
    }

    private String byRules(PlayerView v, Question q) {
        String id = rules.choose(v, q);
        tell(v, q, id, "rules", "");
        return id;
    }

    private String decide(PlayerView v, Question q, String id, String who, String reason) {
        rules.record(v, q, q.option(id));
        tell(v, q, id, who, reason);
        return id;
    }

    /** Brings the story up to the log. */
    private void tell(PlayerView v) {
        List<String> log = v.log(logged);
        logged += log.size();
        story.log(log);
    }

    private void tell(PlayerView v, Question q, String id, String who, String reason) {
        if (config.story()) {
            tell(v);
            story.decision(q.kind(), q.option(id).label(), q.option(id).pass(), reason);
        }
        by.merge(who, 1, Integer::sum);
        listener.accept(new Decision(v.turnNumber(), q.kind(), q.option(id).label(), who, reason));
    }

    // ---- asking -------------------------------------------------------------------------------------------------

    private PlayerTools.Answer ask(PlayerView v, Question q) {
        askedThisTurn++;
        asked.merge(q.kind(), 1, Integer::sum);
        try {
            if (client == null) {
                String plan = plans.apply(v.name(v.seat()));
                tools = new PlayerTools(plan);
                deck = v.deck().keySet();
                String system = (system(v, plan) + (v.limited() ? LIMITED : "")).replace(MEMORY, config.story() ? BY_STORY : BY_NOTES)
                        .replace(WORD, config.traitor() ? TRAITOR : HONEST);
                client = clients.apply(self == null ? system : system + self.prompt(), tools);
                record(Chat.Kind.SYSTEM, v, "", self == null ? system : system + self.shown(), List.of(), "", "", System.nanoTime());
            }
        } catch (RuntimeException e) {
            fail(e.getMessage(), true);
            return null;
        }
        tools.open(v, q);
        String message = message(v, q);
        long begun = System.nanoTime();
        try {
            for (int i = 0; i < TRIES; i++) {
                try {
                    client.ask(message);
                } catch (LlmClient.LlmException e) {
                    if (tools.answered()) { // it answered before it broke off
                        fresh();
                        return close(v, q, message, begun);
                    }
                    fail(e.getMessage(), e.lasting());
                    record(Chat.Kind.FAILURE, v, q.kind(), message, tools.lookups(), e.getMessage(), "", begun);
                    if (e.lasting()) {
                        return null;
                    }
                    fresh(); // the conversation is gone: tell it everything again
                    message = message(v, q);
                    continue;
                }
                if (tools.answered()) {
                    if (config.story()) {
                        fresh();
                    }
                    return close(v, q, message, begun);
                }
                message = "You have not answered. Call the tool answer with one of these ids:\n" + tools.question();
            }
            fail("no answer to " + q.kind() + " after " + TRIES + " tries", false);
            return null;
        } finally {
            refused += tools.refused();
            tools.close();
        }
    }

    /** Takes the answer, and tells the recorder of it. */
    private PlayerTools.Answer close(PlayerView v, Question q, String message, long begun) {
        List<Chat.Lookup> lookups = tools.lookups();
        PlayerTools.Answer a = tools.close();
        record(Chat.Kind.QUESTION, v, q.kind(), message, lookups, q.option(a.optionId()).label()
                + (a.then().isEmpty() ? "" : ", then " + String.join(", ", a.then())) + (a.passAction() ? " (and nothing more in this action)" : ""),
                a.reason(), begun);
        return a;
    }

    private void fail(String why, boolean lasting) {
        failures++;
        lastFailure = why;
        if (lasting) {
            gone = why;
        }
    }

    /** Starts a new conversation with the next question. */
    private void fresh() {
        if (client != null) {
            client.reset();
        }
        lastTable = "";
        explained.clear();
    }

    private String message(PlayerView v, Question q) {
        StringBuilder b = new StringBuilder();
        boolean first = lastTable.isEmpty();
        // the story only grows from question to question: it comes first, so that a prompt cache holds it
        if (config.story()) {
            tell(v);
            b.append(story.text()).append("\n\n");
        }
        if (first && !tools.notes().isEmpty()) {
            b.append("YOUR NOTES\n").append(String.join("\n", tools.notes())).append("\n\n");
        }
        if (first) {
            b.append("LEFT TO DRAW (get_deck has the chances)\nLibrary ").append(DeckCount.of(v, false).brief())
                    .append("\nCrypt ").append(DeckCount.of(v, true).brief()).append("\n\n");
        }
        List<String> log = config.story() ? List.of() : v.log(logged);
        if (!log.isEmpty()) {
            b.append("SINCE THE LAST QUESTION\n");
            if (log.size() > LOG_LINES) {
                b.append("(").append(log.size() - LOG_LINES).append(" earlier lines: get_log)\n");
            }
            b.append(String.join("\n", log.subList(Math.max(0, log.size() - LOG_LINES), log.size()))).append("\n\n");
        }
        logged += log.size();
        String table = tools.table();
        if (table.equals(lastTable)) {
            b.append("TABLE: as before.\n\n");
        } else {
            b.append("TABLE\n").append(table).append("\n\n");
        }
        lastTable = table;
        if (v.action() != null || v.combat() != null || v.referendum() != null) {
            b.append("NOW\n").append(tools.action()).append("\n\n");
        }
        if (q.kind().equals("discard") || q.kind().equals("hand.discard")) {
            b.append("LEFT IN YOUR LIBRARY of the cards in your hand\n").append(left(v)).append("\n\n");
        }
        List<String> cards = unexplained(v, q);
        if (!cards.isEmpty()) {
            b.append("CARDS\n").append(String.join("\n", cards)).append("\n\n");
        }
        return b.append("QUESTION ").append(tools.question()).toString();
    }

    private static String left(PlayerView v) {
        DeckCount count = DeckCount.of(v, false);
        List<String> out = new ArrayList<>();
        new java.util.TreeSet<>(v.hand().stream().map(v::cardName).toList()).forEach(n -> {
            int k = count.copies(l -> l.name().equals(n));
            out.add(n + ": " + k + " of " + count.left() + (k == 0 ? "" : ", " + String.format(java.util.Locale.ROOT, "%.0f%%",
                    100 * DeckCount.chance(count.left(), k, 5)) + " to draw one within 5"));
        });
        return String.join("\n", out);
    }

    /** The cards the question is about that the model has not been told of yet: its own deck's are in its prompt. */
    private List<String> unexplained(PlayerView v, Question q) {
        List<String> out = new ArrayList<>();
        List<Ir.CardProgram> cards = new ArrayList<>();
        v.played().forEach(p -> cards.add(v.registry().get(p.cardId())));
        tools.cardsInOptions().forEach(i -> cards.add(v.program(i)));
        for (int iid = 0; iid < v.cards(); iid++) { // the card whose effect asks: "<card>: choose n"
            if (v.sees(iid) && q.prompt().startsWith(v.cardName(iid) + ":")) {
                cards.add(v.program(iid));
            }
        }
        PlayerView.ActionInfo a = v.action();
        if (a != null) {
            cards.add(v.program(a.acting()));
        }
        for (Ir.CardProgram p : cards) {
            if (!deck.contains(p.id()) && explained.add(p.id())) {
                out.add(PlayerTools.brief(p));
            }
        }
        return out;
    }

    // ---- the system prompt --------------------------------------------------------------------------------------

    /** The prompt, the seat's own deck with every card explained, and its plan: the same for every question of a game. */
    static String system(PlayerView v, String plan) {
        return system(v.registry(), v.deck(), plan);
    }

    /** The same for a deck outside a game (its strategy, the lessons of its games). */
    public static String system(com.github.enerccio.vtes.engine.CardRegistry registry, com.github.enerccio.vtes.engine.Deck deck, String plan) {
        Map<Integer, Integer> cards = new java.util.LinkedHashMap<>();
        deck.crypt().forEach(c -> cards.merge(c, 1, Integer::sum));
        deck.library().forEach(c -> cards.merge(c, 1, Integer::sum));
        return system(registry, cards, plan).replace(MEMORY, "").replace(WORD, HONEST);
    }

    private static String system(com.github.enerccio.vtes.engine.CardRegistry registry, Map<Integer, Integer> deck, String plan) {
        StringBuilder b = new StringBuilder(PROMPT).append("""

                =====================================================================
                YOUR DECK
                =====================================================================
                "engine" lines say how this game plays the card.
                """);
        for (boolean crypt : new boolean[]{true, false}) {
            b.append(crypt ? "\nCRYPT\n" : "\nLIBRARY\n");
            for (Map.Entry<Integer, Integer> e : deck.entrySet()) {
                Ir.CardProgram p = registry.get(e.getKey());
                if (p.traits().crypt() == crypt) {
                    b.append(e.getValue()).append("x ").append(PlayerTools.brief(p)).append('\n');
                }
            }
        }
        if (plan != null) {
            b.append("\nYOUR DECK'S PLAN\n").append(plan);
        }
        return b.toString();
    }

    /** Stands in the prompt for what the model remembers between questions. */
    private static final String MEMORY = "{{MEMORY}}";
    /** Stands in the prompt for what the seat makes of its promises ({@link Config#traitor}). */
    private static final String WORD = "{{WORD}}";
    private static final String BY_NOTES = "The conversation starts afresh each turn, so what you don't note is forgotten.";
    private static final String BY_STORY = "Every question is a conversation of its own. It begins with your summaries of earlier rounds and the story"
            + " since your\nlast turn began, with your decisions and reasons in it, so write reasons that will tell you later what you were after.";

    /** Told only in a game with recursions. */
    private static final String LIMITED = """

            LIMITED PLAY
            This game is played with small decks of drafted cards. Each Methuselah has a few RECURSIONS: as a discard phase action, instead of discarding a card or playing
            an event, you may shuffle all the library cards of your ash heap into your library. The table says how many each has left. Use one before your library and hand
            run out, once your ash heap has cards worth drawing again. Who has a recursion left has not exhausted their library, so they can't withdraw.
            """;

    private static final String PROMPT = prompt("player-prompt.md");
    private static final String SUMMARY = prompt("summary-prompt.md");
    private static final String HONEST = prompt("honest-prompt.md").strip();
    private static final String TRAITOR = prompt("traitor-prompt.md").strip();

    private static String prompt(String name) {
        try (InputStream in = LlmAgent.class.getResourceAsStream("/llm/" + name)) {
            if (in == null) {
                throw new IllegalStateException("llm/" + name + " is missing");
            }
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new IllegalStateException("llm/" + name + " can't be read", e);
        }
    }

    public Stats stats() {
        return new Stats(new TreeMap<>(by), new TreeMap<>(asked), tools == null ? Map.of() : tools.calls(), refused, failures, lastFailure,
                client == null ? LlmClient.Usage.NONE : client.usage());
    }

    /** What the model noted during the game. */
    public List<String> notes() {
        return tools == null ? List.of() : tools.notes();
    }

    /** Why the model is no longer asked and the rule bot plays on, or null. */
    public String gone() {
        return gone;
    }

    @Override
    public void close() {
        if (client != null) {
            client.close();
        }
    }
}
