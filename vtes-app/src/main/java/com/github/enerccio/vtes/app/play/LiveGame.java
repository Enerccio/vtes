package com.github.enerccio.vtes.app.play;

import com.github.enerccio.vtes.bots.llm.Chat;
import com.github.enerccio.vtes.bots.llm.DeckNotes;
import com.github.enerccio.vtes.app.play.Prompt.Choice;
import com.github.enerccio.vtes.app.play.Prompt.Mode;
import com.github.enerccio.vtes.app.players.Learning;
import com.github.enerccio.vtes.app.players.Seated;
import com.github.enerccio.vtes.app.replay.Bot;
import com.github.enerccio.vtes.app.replay.BotPlan;
import com.github.enerccio.vtes.app.replay.CardLibrary;
import com.github.enerccio.vtes.app.replay.GameCards;
import com.github.enerccio.vtes.app.replay.ReplayService;
import com.github.enerccio.vtes.app.replay.SavedGame;
import com.github.enerccio.vtes.app.replay.TableSnapshot;
import com.github.enerccio.vtes.bots.LlmAgent;
import com.github.enerccio.vtes.bots.llm.PlayerMind;
import com.github.enerccio.vtes.engine.Agent;
import com.github.enerccio.vtes.engine.CardRegistry;
import com.github.enerccio.vtes.engine.Deck;
import com.github.enerccio.vtes.engine.Game;
import com.github.enerccio.vtes.engine.GameStopped;
import com.github.enerccio.vtes.engine.Phase;
import com.github.enerccio.vtes.engine.PlayerState;
import com.github.enerccio.vtes.engine.PlayerView;
import com.github.enerccio.vtes.engine.Question;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * A game in which one seat, or none, is played by a person and the others by bots. The engine runs on until it asks the person
 * something; {@link #prompt()} is that question, {@link #answer} the answer, after which the bots play on to the next
 * question for the person.
 * <p>
 * The game waits only where the person has to decide (docs/design.md, Playing a game): a question that can't be declined
 * is {@linkplain Mode#MANDATORY mandatory}; the person's own phases wait but are optional ({@code TURN}); a block or a
 * vote waits for its explicit decline ({@code DECISION}); everything else, optional plays in the windows of other
 * Methuselahs' actions and phases and the Edge of the unlock phase, is a {@code WINDOW}: the table shows it and passes for
 * the person when it is not used in a few seconds.
 * <p>
 * <b>Acting implies passing</b>: in the person's own turn the options of the phases still to come are offered too
 * ({@link Choice#later()}), found by playing the phases on a copy of the game. Choosing one passes the phases between
 * (dropping a master card in the unlock phase skips the rest of it), and if the play is no longer there when its phase
 * arrives, the person gets the question as it is, with a notice.
 * <p>
 * <b>Games of a tournament</b> ({@link #timed}) end with a turn, their time limit, and go on to it when the person is out: what the others make of the game counts.
 * <p>
 * <b>Automatic games</b>: with no seat for a person ({@code human} -1) every seat is played by a bot, all cards are shown,
 * and the reasons a model gives for its decisions stand in the log.
 * <p>
 * <b>Threads</b>: one thread at a time plays the game ({@link #step}, {@link #accept}); what a page shows is the last
 * {@link Frame}, which never changes, so it can be read from any thread while a model thinks ({@link GameRunner}).
 */
public final class LiveGame {

    /** The phase-level questions of a turn: the ones a play of a later phase passes. */
    private static final Set<String> TURN_KINDS = Set.of("unlock", "master", "minion.action", "influence", "discard");

    /** Questions with a decline the game waits for: nothing is decided if the person doesn't answer. */
    private static final Set<String> DECISIONS = Set.of("action.block", "referendum.polling", "combat.strike", "torpor.diablerie",
            "bargain.answer", "bargain.plea", "bargain.plea_answer", "bargain.counter");

    static final int MAX_QUESTIONS = 1_000_000;

    /** Phase and option id of a play the person chose that waits for its phase. */
    private record Intent(String optionId, Phase phase) {
    }

    /**
     * The game as it stood when the last question came up.
     *
     * @param thinking who a model is deciding for now, null when none is
     * @param warning  a model that can't be asked any more, and why (the rule bot plays on for it), or null
     */
    public record Frame(TableSnapshot table, Prompt prompt, String notice, List<String> log, List<String> answers, String result,
                        boolean over, int turn, String thinking, String warning) {
    }

    /** Starts a log line with a model's reason. */
    public static final String REASON = "\u00bb ";

    private final Game g;
    private final int human;
    private final Agent[] agents;
    private final List<Deck> decks;
    private final List<Bot> bots;
    private final long seed;
    private int graceMs = 5000;
    private boolean bargains;
    private boolean pleas;
    private boolean traitors;
    /** The last turn of a game of a tournament, 0 for any other. */
    private int turns;

    private Question question;
    private Prompt prompt;
    private int seq;
    private Intent intent;
    private String notice;
    private boolean ended;
    /** Why a card's text stopped the game, null when none did. */
    private String stopped;
    /** Shown as it goes: every step makes a frame, not only the ones the game stops at. */
    private boolean watched;
    private volatile Frame frame;
    /** The log as shown: the engine's lines and, in an automatic game, the models' reasons between them. */
    private final List<String> shown = new ArrayList<>();
    private int logged;
    /** What the seats of models get theirs from, by the kind of the seat's bot. */
    private Map<Bot, Models> models;
    /** The plan each seat's bot plays its deck to, null for none. */
    private List<BotPlan> plans = List.of();
    /** The computer player with a name at each seat, null for none. */
    private List<Seated> players = List.of();
    /** The login of the person, for these players. */
    private String login;
    private GameCards cards;
    /** What tells the game from others, for the models' caches: made of its seed and decks, so it is the same when carried on. */
    private String key;
    /** What passed between the game and its models, in order; added to on the game's thread, read by the page that saves. */
    private final List<Chat.Entry> chat = java.util.Collections.synchronizedList(new ArrayList<>());
    /** What each model decided and why, by seat, for the lessons of the game. */
    private final java.util.Map<Integer, List<String>> decisions = new java.util.HashMap<>();

    private LiveGame(Game g, int human, Agent[] agents, List<Deck> decks, List<Bot> bots, long seed) {
        this.decks = List.copyOf(decks);
        this.bots = java.util.Collections.unmodifiableList(new ArrayList<>(bots));
        this.seed = seed;
        this.g = g;
        this.human = human;
        this.agents = agents;
    }

    /**
     * @param bots one per deck, null for the seat the person plays
     * @param human the person's seat
     */
    public static LiveGame start(CardLibrary library, List<Deck> decks, List<Bot> bots, int human, long seed) {
        return start(library, GameCards.official(library.registry()), decks, bots, human, seed);
    }

    /** @param cards the cards of the game: the official ones and perhaps some of the users' */
    public static LiveGame start(CardLibrary library, GameCards cards, List<Deck> decks, List<Bot> bots, int human, long seed) {
        LiveGame live = prepare(library, cards, decks, bots, human, seed, Map.of(), false);
        live.advance();
        return live;
    }

    /** A game that has not begun: its steps are for a {@link GameRunner} to play. {@code human} is -1 for an automatic game. */
    public static LiveGame prepare(CardLibrary library, List<Deck> decks, List<Bot> bots, int human, long seed) {
        return prepare(library, decks, bots, human, seed, Map.of());
    }

    /** @param models where the seats of {@link Bot#CLAUDE} and {@link Bot#LOCAL} get theirs; a game with such a seat needs its */
    public static LiveGame prepare(CardLibrary library, List<Deck> decks, List<Bot> bots, int human, long seed, Map<Bot, Models> models) {
        return prepare(library, decks, bots, human, seed, models, false);
    }

    public static LiveGame prepare(CardLibrary library, List<Deck> decks, List<Bot> bots, int human, long seed, Map<Bot, Models> models,
                                   boolean traitors) {
        return prepare(library, GameCards.official(library.registry()), decks, bots, human, seed, models, traitors);
    }

    /**
     * @param cards    the cards of the game: the official ones and perhaps some of the users'
     * @param traitors the models' seats may break their promises
     */
    public static LiveGame prepare(CardLibrary library, GameCards cards, List<Deck> decks, List<Bot> bots, int human, long seed, Map<Bot, Models> models,
                                   boolean traitors) {
        return prepare(library, cards, decks, bots, human, seed, models, traitors, List.of(), null);
    }

    /**
     * @param players the computer player with a name at each seat, null for none; empty for none at all
     * @param login   the login of the person, whom these players may know, or null
     */
    public static LiveGame prepare(CardLibrary library, GameCards cards, List<Deck> decks, List<Bot> bots, int human, long seed, Map<Bot, Models> models,
                                   boolean traitors, List<Seated> players, String login) {
        List<BotPlan> plans = new ArrayList<>();
        for (int i = 0; i < decks.size(); i++) {
            plans.add(i == human || bots.get(i) == null || bots.get(i).model() ? null : library.botPlan(decks.get(i), cards.registry()));
        }
        LiveGame live = create(library, cards, decks, bots, human, seed, true, true, traitors, models, plans, players, login, 0, 0); // new games strike bargains
        live.publish(null);
        return live;
    }

    /**
     * A game of a tournament, not begun.
     *
     * @param plans what each seat's bot plays its deck to, null for none
     * @param turns the last turn of the game
     * @param recursions of limited play, 0 for a game with decks of any other kind
     */
    public static LiveGame timed(CardLibrary library, GameCards cards, List<Deck> decks, List<Bot> bots, int human, long seed, Map<Bot, Models> models, List<BotPlan> plans,
                                 List<Seated> players, String login, int turns, int recursions) {
        LiveGame live = create(library, cards, decks, bots, human, seed, true, true, false, models, plans, players, login, turns, recursions);
        live.publish(null);
        return live;
    }

    private static LiveGame create(CardLibrary library, GameCards cards, List<Deck> decks, List<Bot> bots, int human, long seed,
                                   boolean bargains, boolean pleas, boolean traitors, Map<Bot, Models> models,
                                   List<BotPlan> plans, List<Seated> players, String login, int turns, int recursions) {
        if (bots.contains(Bot.LOCAL) && !models.containsKey(Bot.LOCAL)) {
            throw new IllegalArgumentException("Choose the AI the local model's seats are played by.");
        }
        if (bots.contains(Bot.CLAUDE) && !models.containsKey(Bot.CLAUDE)) {
            throw new IllegalArgumentException("Claude plays a seat of the game, and it is not there to be asked.");
        }
        CardRegistry registry = cards.registry();
        String game = hash(seed + decks.stream().map(LiveGame::hash).toList().toString());
        Game g = Game.start(registry, decks, seed);
        g.bargains(bargains).pleas(pleas).recursions(recursions);
        if (turns > 0 || human < 0) {
            g.turnLimit(turns > 0 ? turns : ReplayService.TURN_LIMIT); // bots alone may never finish
        }
        Agent[] agents = new Agent[decks.size()];
        List<Bot> seats = new ArrayList<>();
        for (int i = 0; i < agents.length; i++) {
            Bot b = i == human ? null : bots.get(i);
            Deck deck = decks.get(i);
            seats.add(b);
            Models from = b == null ? null : models.get(b);
            Models.Seat seat = new Models.Seat(game, i, hash(deck));
            agents[i] = b == null ? null : b.create(seed * 31 + i * 7 + 1,
                    name -> library.modelPlan(deck, registry, from.notes(), (system, tools) -> from.strategist(seat, system, tools)),
                    (system, tools) -> from.client(seat, system, tools), traitors,
                    library.plans(deck, i < plans.size() ? plans.get(i) : null, registry));
        }
        LiveGame live = new LiveGame(g, human, agents, decks, seats, seed);
        live.models = models;
        live.plans = plans;
        live.cards = cards;
        live.key = game;
        live.login = login;
        live.players = java.util.Collections.unmodifiableList(new ArrayList<>(players));
        for (int i = 0; i < agents.length; i++) {
            if (agents[i] instanceof LlmAgent a) {
                String name = live.named(i);
                if (live.player(i) != null) {
                    a.self(PlayerMind.self(live.player(i).name(), live.player(i).manner(), live.neighbours(i, login), live.player(i).text()));
                }
                a.recorder(e -> live.chat.add(e.at(g.answers().size())));
                int seat = i;
                a.summaries((system, message) -> live.models(seat).write(live.seat(seat), false, system, message));
                List<String> said = live.decisions.computeIfAbsent(i, x -> new ArrayList<>());
                a.listener(d -> {
                    if (d.reason().isBlank()) {
                        return;
                    }
                    said.add("turn " + d.turn() + ": " + d.option() + ": " + d.reason());
                    if (human < 0) { // a person playing must not read what the others think
                        live.collectLog();
                        live.shown.add(REASON + name + ": " + d.option() + " \u2013 " + d.reason());
                    }
                });
            }
        }
        live.bargains = bargains;
        live.pleas = pleas;
        live.traitors = traitors;
        live.turns = turns;
        return live;
    }

    /** The computer player with a name at a seat, or null. */
    public Seated player(int seat) {
        return seat < players.size() ? players.get(seat) : null;
    }

    /** The name of a seat, with that of its player. */
    private String named(int seat) {
        return g.seatName(seat) + (player(seat) == null ? "" : " (" + player(seat).name() + ")");
    }

    /** Who plays the other seats, as a player sitting down is told. */
    private List<PlayerMind.Neighbour> neighbours(int seat, String login) {
        List<PlayerMind.Neighbour> out = new ArrayList<>();
        for (int i = 0; i < decks.size(); i++) {
            Bot b = bots.get(i);
            if (i != seat) {
                String kind = b == null ? null : b.model() ? "a language model" : "a scripted bot";
                out.add(new PlayerMind.Neighbour(g.seatName(i), b == null ? login == null ? "whose name you don't know" : login
                        : player(i) == null ? kind : player(i).name() + ", " + kind, b == null));
            }
        }
        return out;
    }

    private Models models(int seat) {
        return models.get(bots.get(seat));
    }

    private Models.Seat seat(int seat) {
        return new Models.Seat(key, seat, hash(decks.get(seat)));
    }

    static String hash(Deck d) {
        return hash(d.crypt() + "/" + d.library());
    }

    private static String hash(String s) {
        try {
            return java.util.HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256")
                    .digest(s.getBytes(java.nio.charset.StandardCharsets.UTF_8)), 0, 8);
        } catch (java.security.NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    /**
     * A saved game carried on from where it was saved: the game is played again from its answers (the engine is
     * deterministic), the bots seeing each of their questions again so that what they remember (a block already tried,
     * their random numbers) is as it was, though the saved answer is the one given. Then it goes on to the person's next
     * question, the one they were looking at. Fails with {@link com.github.enerccio.vtes.app.replay.NoLongerReplays} when an answer is no longer
     * one of the options.
     */
    public static LiveGame resume(CardLibrary library, SavedGame save) {
        return resume(library, save, List.of());
    }

    /** @param chat the models' chat kept with the save, as in {@link #restore(CardLibrary, SavedGame, List)} */
    public static LiveGame resume(CardLibrary library, SavedGame save, List<Chat.Entry> chat) {
        return resume(library, GameCards.official(library.registry()), save, chat);
    }

    /** @param cards the official cards with those of the save ({@link SavedGame#cards}) */
    public static LiveGame resume(CardLibrary library, GameCards cards, SavedGame save, List<Chat.Entry> chat) {
        LiveGame live = restore(library, cards, save, chat, Map.of());
        if (live.ended) {
            return live;
        }
        live.advance();
        return live;
    }

    /** As {@link #resume}, stopping where it was saved: the steps from there are for a {@link GameRunner} to play. */
    public static LiveGame restore(CardLibrary library, SavedGame save) {
        return restore(library, save, List.of());
    }

    /** @param chat the models' chat kept with the save: they remember from it what they were after */
    public static LiveGame restore(CardLibrary library, SavedGame save, List<Chat.Entry> chat) {
        return restore(library, save, chat, Map.of());
    }

    /** @param models as in {@link #prepare(CardLibrary, List, List, int, long, Map)} */
    public static LiveGame restore(CardLibrary library, SavedGame save, List<Chat.Entry> chat, Map<Bot, Models> models) {
        return restore(library, GameCards.official(library.registry()), save, chat, models);
    }

    /** @param cards the official cards with those of the save ({@link SavedGame#cards}) */
    public static LiveGame restore(CardLibrary library, GameCards cards, SavedGame save, List<Chat.Entry> chat, Map<Bot, Models> models) {
        return restore(library, cards, save, chat, models, List.of(), null);
    }

    /** @param players the players of the save, seated again; {@code login} as in {@link #prepare} */
    public static LiveGame restore(CardLibrary library, GameCards cards, SavedGame save, List<Chat.Entry> chat, Map<Bot, Models> models, List<Seated> players, String login) {
        if (save.human() >= save.decks().size()) {
            throw new IllegalArgumentException("The saved game has no seat " + save.human() + ".");
        }
        List<Bot> bots = new ArrayList<>();
        for (int i = 0; i < save.decks().size(); i++) {
            bots.add(i == save.human() ? null : save.bot(i));
        }
        LiveGame live = create(library, cards.withDraft(save.draft()), save.decks(), bots, save.human(), save.seed(), save.bargains(), save.pleas(),
                save.traitors(), models, java.util.stream.IntStream.range(0, save.decks().size()).mapToObj(save::plan).toList(), players, login, save.turns(), save.recursions());
        live.chat.addAll(chat);
        java.util.Map<Integer, String> reasons = new java.util.HashMap<>();
        java.util.Map<List<Integer>, String> summaries = new java.util.HashMap<>();
        for (Chat.Entry e : chat) {
            if (e.kind() == Chat.Kind.QUESTION) {
                reasons.put(e.answer(), e.reason());
            } else if (e.kind() == Chat.Kind.SUMMARY) {
                summaries.put(List.of(e.seat(), e.turn()), e.reply());
            }
        }
        try {
            live.again(save, library.registry().version(), reasons, summaries);
        } catch (GameStopped e) {
            live.stop(e);
            return live;
        }
        live.publish(null);
        return live;
    }

    /** Plays the answers of a save, each bot seeing its questions. */
    private void again(SavedGame save, String scripts, Map<Integer, String> reasons, Map<List<Integer>, String> summaries) {
        ReplayService.Answers answers = new ReplayService.Answers(save, g, scripts);
        for (int n = 0; n < save.answers().size(); n++) {
            Question q;
            try {
                q = g.next();
            } catch (GameStopped e) {
                throw e;
            } catch (RuntimeException e) {
                throw answers.misfit("the game breaks off with an error", e);
            }
            if (q == null) {
                throw answers.misfit("the game is over", null);
            }
            String id = answers.next(q);
            if (q.seat() != human) {
                Agent a = agents[q.seat()]; // keeps the bot's memory; the saved answer stands
                if (a instanceof LlmAgent llm) {
                    int seat = q.seat();
                    llm.skip(g.view(seat), q, id, reasons.getOrDefault(n, ""), turn -> summaries.get(List.of(seat, turn)));
                } else {
                    a.choose(g.view(q.seat()), q);
                }
            }
            try {
                g.answer(id);
            } catch (GameStopped e) {
                throw e;
            } catch (RuntimeException e) {
                throw answers.misfit("the game breaks off with an error", e);
            }
        }
    }

    /**
     * The game so far as a save: decks, seed and every answer (the person's and the bots'), which replay it exactly. The
     * question the person is looking at is not answered yet, so a replay stops there.
     */
    public SavedGame toSave(String id, String title, String scripts) {
        return new SavedGame(id, title, java.time.Instant.now(), scripts, seed, human, decks, bots, frame.answers(), frame.result(),
                bargains, pleas, traitors, plans, scripts()).draft(cards.registry().draftEffects()).turns(turns).recursions(g.recursions()).with(players.stream().map(p -> p == null ? null : p.saved()).toList());
    }

    /** The scripts of the custom cards that a replay needs: those in the decks, and those a plan may name. */
    private Map<Integer, String> scripts() {
        Set<Integer> used = new java.util.HashSet<>();
        java.util.stream.Stream.concat(decks.stream(), plans.stream().filter(java.util.Objects::nonNull).map(BotPlan::cards)).forEach(d -> {
            used.addAll(d.crypt());
            used.addAll(d.library());
        });
        Map<Integer, String> out = new java.util.TreeMap<>(cards.scripts());
        out.keySet().retainAll(used);
        return out;
    }

    /** What passed between the game and its models so far. */
    public List<Chat.Entry> chat() {
        synchronized (chat) {
            return List.copyOf(chat);
        }
    }

    public int human() {
        return human;
    }

    public List<Deck> decks() {
        return decks;
    }

    /** No person plays: the bots play the whole game by themselves. */
    public boolean automatic() {
        return human < 0;
    }

    /** Whether a seat is played by a model, which takes its time over a decision. */
    public boolean slow() {
        return bots.stream().anyMatch(b -> b != null && b.model());
    }

    /** The game as it stands, for a page to show. */
    public Frame frame() {
        return frame;
    }

    public Game game() {
        return g;
    }

    /** How long a {@link Mode#WINDOW} waits for the person before the table passes; 0: it waits. */
    public void graceMs(int ms) {
        this.graceMs = Math.max(0, ms);
        if (prompt != null && prompt.mode() == Mode.WINDOW) {
            prompt = new Prompt(prompt.seq(), prompt.mode(), prompt.text(), prompt.passId(), prompt.passLabel(), this.graceMs,
                    prompt.choices());
            publish(null);
        }
    }

    public List<String> log() {
        return frame.log();
    }

    /** The question for the person now, null when the game is over (or the person is out of it). */
    public Prompt prompt() {
        return prompt;
    }

    /** A line for the person about what just happened to what they asked (a play that was no longer possible). */
    public String notice() {
        return notice;
    }

    public boolean over() {
        return ended;
    }

    public TableSnapshot table() {
        return TableSnapshot.of(g, human);
    }

    public String result() {
        if (stopped != null) {
            return stopped;
        }
        return ReplayService.ending(g, turns > 0 ? -1 : human, ended);
    }

    // ---- running ------------------------------------------------------------------------------------------------

    /** Answers the question with {@code optionId} (an option of the prompt, or a later play), then plays on. */
    public void answer(int seq, String optionId) {
        if (accept(seq, optionId)) {
            advance();
        }
    }

    /** Takes the person's answer without playing on; false when it answers nothing (a late one, an unknown option). */
    boolean accept(int seq, String optionId) {
        try {
            return accepted(seq, optionId);
        } catch (GameStopped e) {
            stop(e);
            return false;
        }
    }

    private boolean accepted(int seq, String optionId) {
        if (prompt == null || seq != prompt.seq()) {
            return false; // a late answer to a question that is gone
        }
        Choice later = prompt.choices().stream().filter(c -> c.id().equals(optionId) && c.later()).findFirst().orElse(null);
        if (later != null) {
            intent = new Intent(optionId, Phase.valueOf(later.phase().toUpperCase()));
            if (!applyIntent(question)) {
                publish(null);
                return false;
            }
        } else {
            boolean known = question.options().stream().anyMatch(o -> o.id().equals(optionId));
            if (!known) {
                return false;
            }
            g.answer(optionId);
        }
        notice = null;
        prompt = null;
        question = null;
        publish(null);
        return true;
    }

    /** Whether the person is out of the game. */
    public boolean out() {
        return human >= 0 && g.player(human).ousted();
    }

    /** The last turn of a game of a tournament, 0 for any other game. */
    public int turns() {
        return turns;
    }

    /** Whether an error of a card's text ended the game. */
    public boolean broken() {
        return stopped != null;
    }

    /**
     * Plays the game to its end, or to the person's next question.
     *
     * @param on asked before and after every decision; false gives it up where it stands
     */
    public void playOn(java.util.function.BooleanSupplier on) {
        try {
            for (int n = 0; on.getAsBoolean() && step(on); n++) {
                if (n == MAX_QUESTIONS) {
                    throw new IllegalStateException("the game does not stop asking");
                }
            }
        } finally {
            publish(null);
        }
    }

    /** Plays on to the person's next question, or to the end: for a game that no {@link GameRunner} plays. */
    public LiveGame playOn() {
        if (!ended) {
            advance();
        }
        return this;
    }

    private void advance() {
        for (int n = 0; n < MAX_QUESTIONS; n++) {
            if (!step(() -> true)) {
                return;
            }
        }
        throw new IllegalStateException("the game does not stop asking");
    }

    /**
     * Plays on by one decision of a bot. False when there is none to play: the person is asked, or the game is over.
     *
     * @param wanted asked once the bot has decided, which may take a model minutes: false drops the decision (the game
     *               was left meanwhile)
     */
    boolean step(java.util.function.BooleanSupplier wanted) {
        try {
            return stepped(wanted);
        } catch (GameStopped e) {
            stop(e);
            return false;
        }
    }

    /** A card's text broke the game off: it is over here, and says why. */
    private void stop(GameStopped e) {
        stopped = ReplayService.stopped(e);
        ended = true;
        prompt = null;
        question = null;
        publish(null);
    }

    private boolean stepped(java.util.function.BooleanSupplier wanted) {
        // the rest of the game after the person is ousted is the bots' and of no use to them, but in a tournament
        Question q = turns == 0 && out() ? null : g.next();
        if (q == null) {
            ended = true;
            publish(null);
            return false;
        }
        if (q.seat() == human && out()) { // whatever an ousted Methuselah may still be asked
            g.answer(hasPass(q) ? passId(q) : q.options().getFirst().id());
            return true;
        }
        if (q.seat() == human) {
            if (intent != null && applyIntent(q)) {
                return true;
            }
            intent = null;
            question = q;
            prompt = prompt(q);
            publish(null);
            return false;
        }
        Agent a = agents[q.seat()];
        if (watched) {
            publish(a instanceof LlmAgent && q.options().size() > 1 ? named(q.seat()) : null);
        }
        String id = a.choose(g.view(q.seat()), q);
        if (!wanted.getAsBoolean()) {
            return false;
        }
        g.answer(id);
        return true;
    }

    private void collectLog() {
        List<String> log = g.log();
        shown.addAll(log.subList(logged, log.size()));
        logged = log.size();
    }

    private void publish(String thinking) {
        collectLog();
        String warning = null;
        for (int i = 0; i < agents.length; i++) {
            if (agents[i] instanceof LlmAgent a && a.gone() != null) {
                warning = named(i) + ": the model can't be asked (" + a.gone() + "); the rule bot plays on";
            }
        }
        if (!g.skipped().isEmpty()) {
            warning = (warning == null ? "" : warning + " \u00b7 ") + "left out of the game: " + g.skipped().stream().map(s -> ReplayService.left(g.registry(), s)).distinct()
                    .collect(java.util.stream.Collectors.joining("; "));
        }
        frame = new Frame(TableSnapshot.of(g, human), prompt, notice, List.copyOf(shown), g.answers(), result(), ended, g.turnNumber(),
                thinking, warning);
    }

    void watched() {
        watched = true;
    }

    /** Has each model draw its lessons from the finished game for its next ones with the deck, one after the other. */
    public void learn(CardLibrary library) {
        if (!ended || library.notes("") == null) {
            return;
        }
        StringBuilder result = new StringBuilder(String.valueOf(result())).append('\n');
        for (PlayerState p : g.players()) {
            result.append(p.name()).append(": ").append(p.ousted() ? "ousted" : "pool " + p.pool()).append(", VP ").append(p.vp()).append('\n');
        }
        for (int i = 0; i < agents.length; i++) {
            if (agents[i] instanceof LlmAgent a && a.gone() == null && !decisions.get(i).isEmpty()) {
                Deck deck = decks.get(i);
                int seat = i;
                library.notes(models(seat).notes()).learn(g.registry(), deck, DeckNotes.game(deck.name(), result.toString(), a.notes(), decisions.get(i), g.log()),
                        (system, message) -> {
                            long begun = System.nanoTime();
                            String text = models(seat).write(seat(seat), true, system, message);
                            chat.add(new Chat.Entry(Chat.Kind.LESSONS, seat, g.turnNumber(), g.answers().size(), "", message, List.of(),
                                    text, "", (System.nanoTime() - begun) / 1_000_000));
                            return text;
                        });
            }
        }
    }

    /**
     * Has the players with a name write down what they learned, once the game is over: played to its end, or left because the person is out of it. A game a card's
     * text stopped teaches nothing.
     *
     * @param id    the game's id as it is saved
     * @param about the game, for people
     * @param done  told how it went for each of them
     */
    public void remember(Learning learning, String id, String about, java.util.function.BiConsumer<Seated, Learning.Outcome> done) {
        if (!ended || stopped != null) {
            return;
        }
        for (int i = 0; i < agents.length; i++) {
            Seated p = player(i);
            if (p != null && agents[i] instanceof LlmAgent a && a.gone() == null && !decisions.get(i).isEmpty()) {
                int seat = i;
                learning.learn(p, id, about, told(seat, a), (system, message) -> models(seat).write(seat(seat), true, system, message), o -> done.accept(p, o));
            }
        }
    }

    /** The game as the player of a seat saw it: nothing that was hidden from it. */
    String told(int seat, LlmAgent a) {
        PlayerView v = g.view(seat);
        StringBuilder b = new StringBuilder("SEATS, in the order of play\n");
        List<PlayerMind.Neighbour> others = neighbours(seat, login);
        for (PlayerState p : g.players()) {
            b.append(p.name()).append(": ").append(p.seat() == seat ? "you" : others.get(p.seat() < seat ? p.seat() : p.seat() - 1).who())
                    .append(p.ousted() ? ", ousted" : ", still in, pool " + p.pool()).append(", VP ").append(p.vp()).append('\n');
        }
        boolean left = turns == 0 && out() && !g.over();
        b.append("\nRESULT\n").append(left ? "The game was left on turn " + g.turnNumber() + ", when the person was ousted: nobody knows how it would have ended." : String.valueOf(result()))
                .append("\n\nCARDS YOU SAW OF THE OTHER DECKS\n");
        for (PlayerState p : g.players()) {
            if (p.seat() != seat) {
                Set<String> names = new java.util.TreeSet<>();
                for (int iid = 0; iid < v.cards(); iid++) {
                    if (v.sees(iid) && g.card(iid).owner() == p.seat()) {
                        names.add(v.cardName(iid));
                    }
                }
                b.append(p.name()).append(": ").append(names.isEmpty() ? "none" : String.join(", ", names)).append('\n');
            }
        }
        List<String> said = decisions.get(seat);
        List<String> log = v.log(0);
        return b.append("\nYOUR NOTES\n").append(String.join("\n", a.notes())).append("\n\nYOUR DECISIONS\n").append(String.join("\n", last(said, 200, 24_000)))
                .append("\n\nTHE END OF THE LOG\n").append(String.join("\n", last(log, 1000, 20_000))).toString();
    }

    /** The last lines, at most {@code n} and so many characters. */
    private static List<String> last(List<String> lines, int n, int characters) {
        int from = lines.size();
        for (int left = characters; from > 0 && lines.size() - from < n; from--) {
            left -= lines.get(from - 1).length() + 1;
            if (left < 0) {
                break;
            }
        }
        return lines.subList(from, lines.size());
    }

    /** Ends the models' processes; the game can't be played on. */
    public void close() {
        for (Agent a : agents) {
            if (a instanceof LlmAgent llm) {
                llm.close();
            }
        }
    }

    /**
     * The person chose a play of a later phase. Answers {@code q} with a pass while its phase is before it, or with the
     * play itself once there. False (and the intent dropped, with a notice) when the play is not there to be made.
     */
    private boolean applyIntent(Question q) {
        Intent in = intent;
        if (q.options().stream().anyMatch(o -> o.id().equals(in.optionId()))) {
            intent = null;
            g.answer(in.optionId());
            return true;
        }
        if (turnLevel(q) && g.phase().ordinal() < in.phase().ordinal()) {
            g.answer(passId(q));
            return true;
        }
        intent = null;
        notice = "That can't be played any more.";
        return false;
    }

    // ---- the prompt ---------------------------------------------------------------------------------------------

    private Prompt prompt(Question q) {
        Set<Integer> shown = TableSnapshot.of(g, human).iids();
        Mode mode = classify(q);
        List<Choice> choices = new ArrayList<>();
        Set<String> have = new LinkedHashSet<>();
        String passId = null;
        String passLabel = null;
        for (Question.Option o : q.options()) {
            if (o.pass()) {
                passId = o.id();
                passLabel = o.label();
            } else {
                choices.add(choice(q, o, shown, false, null));
                have.add(o.id());
            }
        }
        if (turnLevel(q)) {
            try {
                choices.addAll(later(q, shown, have));
            } catch (GameStopped e) {
                // a card's text stopped the copy, not this game: the later phases show when they come
            }
        }
        String text = q.prompt() == null || q.prompt().isBlank() ? q.kind() : q.prompt();
        return new Prompt(++seq, mode, text, passId, passLabel, mode == Mode.WINDOW ? graceMs : 0, choices);
    }

    private static boolean hasPass(Question q) {
        return q.options().stream().anyMatch(Question.Option::pass);
    }

    private static String passId(Question q) {
        return q.options().stream().filter(Question.Option::pass).findFirst().orElseThrow().id();
    }

    /** One of the person's own phases, which can be left by passing. */
    private boolean turnLevel(Question q) {
        return q.seat() == human && g.turnPlayer() == human && TURN_KINDS.contains(q.kind()) && hasPass(q);
    }

    private Mode classify(Question q) {
        if (!hasPass(q)) {
            return Mode.MANDATORY;
        }
        if (turnLevel(q)) {
            // the unlock phase with only the Edge, abilities and triggers to use: nothing is waiting on the person
            boolean ambient = q.kind().equals("unlock") && q.options().stream().filter(o -> !o.pass())
                    .allMatch(o -> o.id().equals("edge") || o.id().startsWith("use:") || o.id().startsWith("trigger:"));
            return ambient ? Mode.WINDOW : Mode.TURN;
        }
        return DECISIONS.contains(q.kind()) ? Mode.DECISION : Mode.WINDOW;
    }

    /**
     * The options of the phases after this one of the person's turn: each phase's question on a copy of the game, as it
     * would be asked after passing the ones before.
     */
    private List<Choice> later(Question q, Set<Integer> shown, Set<String> have) {
        List<Choice> out = new ArrayList<>();
        Game c = g.copy();
        Question cq = c.next();
        Phase last = c.phase();
        for (int hop = 0; hop < TURN_KINDS.size(); hop++) {
            if (cq == null || cq.seat() != human || !TURN_KINDS.contains(cq.kind()) || !hasPass(cq)) {
                break;
            }
            c.answer(passId(cq));
            cq = null;
            for (int guard = 0; guard < 500; guard++) {
                Question n = c.next();
                if (n == null || n.seat() == human) {
                    cq = n;
                    break;
                }
                c.answer(hasPass(n) ? passId(n) : n.options().getFirst().id()); // the others, who pass where they can
            }
            if (cq == null || c.turnPlayer() != human || c.phase().ordinal() <= last.ordinal()
                    || !TURN_KINDS.contains(cq.kind())) {
                break;
            }
            last = c.phase();
            for (Question.Option o : cq.options()) {
                if (!o.pass() && have.add(o.id())) {
                    out.add(choice(cq, o, shown, true, c.phase().name().toLowerCase()));
                }
            }
        }
        return out;
    }

    // ---- options and the cards they are about -------------------------------------------------------------------

    private Choice choice(Question q, Question.Option o, Set<Integer> shown, boolean later, String phase) {
        String id = o.id();
        boolean edge = id.equals("edge") || id.startsWith("vote:edge:");
        List<Integer> cards = new ArrayList<>();
        for (int iid : refs(q, o)) {
            if (shown.contains(iid) && !cards.contains(iid)) {
                cards.add(iid);
            }
        }
        if (id.startsWith("play:") && !cards.isEmpty()) {
            // the engine offers one play for the copies of a card in hand: put it on every copy, any of them plays it
            var first = g.card(cards.getFirst());
            for (int iid : shown) {
                var c = g.card(iid);
                if (!cards.contains(iid) && c.zone() == first.zone() && c.cardId() == first.cardId()
                        && first.zone() == com.github.enerccio.vtes.engine.Zone.HAND) {
                    cards.add(iid);
                }
            }
        }
        Map<Integer, String> texts = new LinkedHashMap<>();
        for (int i = 0; i < cards.size(); i++) {
            texts.put(cards.get(i), text(o.label(), i == 0 ? g.name(cards.get(i)) : null));
        }
        return new Choice(id, capitalize(o.label()), later, phase, edge ? "edge" : null, cards, texts);
    }

    /**
     * What an option is called on its card: its label without the card's name when the name is its subject ("Anna hunts"
     * on Anna is "Hunt"); the whole label otherwise ("move 1 pool to Anna").
     */
    static String text(String label, String name) {
        String t = label;
        if (name != null && !name.isEmpty() && label.startsWith(name + " ")) {
            t = label.substring(name.length()).strip();
            t = t.replaceFirst("^(hunt|bleed|block|rescue|diablerise)s\\b", "$1").replaceFirst("^leaves\\b", "leave");
        }
        return capitalize(t);
    }

    private static String capitalize(String s) {
        return s.isEmpty() ? s : Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }

    /** The iids in an option's id, the card it is mainly about first (the engine's id formats are in the phase tasks). */
    private static List<Integer> refs(Question q, Question.Option o) {
        String[] p = o.id().split(":");
        List<Integer> out = new ArrayList<>();
        switch (p[0]) {
            case "hunt", "bleed", "leave_torpor", "transfer", "withdraw", "ready", "take", "discard", "block", "diablerie",
                 "blood", "card", "sability" -> ints(p, 1, p[0].equals("sability") ? 2 : p.length, out);
            case "rescue", "diablerise" -> {
                if (!q.kind().equals("rescue.cost")) {
                    ints(p, 1, 3, out);
                }
            }
            case "act", "useact" -> {
                ints(p, 1, 2, out);
                ints(p, 3, 4, out);
            }
            case "use", "play" -> {
                ints(p, 1, 2, out);
                ints(p, 3, 4, out); // -1 for no minion: dropped below
            }
            case "vote" -> {
                if (p.length > 2 && p[1].equals("minion")) {
                    ints(p, 2, 3, out);
                } else if (p.length > 3 && p[1].equals("card")) {
                    ints(p, 3, 4, out);
                }
            }
            case "strike" -> {
                if (p.length > 2 && (p[1].equals("card") || p[1].equals("on"))) {
                    ints(p, 2, 3, out);
                }
            }
            default -> {
            }
        }
        out.removeIf(i -> i < 0);
        return out;
    }

    private static void ints(String[] p, int from, int to, List<Integer> out) {
        for (int i = from; i < Math.min(to, p.length); i++) {
            try {
                out.add(Integer.parseInt(p[i]));
            } catch (NumberFormatException e) {
                // a name or a word, not a card
            }
        }
    }
}
