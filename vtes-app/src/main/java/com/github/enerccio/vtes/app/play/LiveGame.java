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
 * A game in which some seats, one, several or none, are played by people and the others by bots. The engine asks one seat at a time and runs on until
 * that is a person's; the {@linkplain Frame#prompt() prompt} of that seat's frame is the question, {@link #answer(int, int, String)} the answer, after which
 * the bots play on to the next question for a person. Only the seat that is asked can answer, and only the question it was asked: anything else changes nothing.
 * What is said here of the person holds for each of them.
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
 * <b>Several people</b> (docs/design.md, Several people in one game): each has a {@link Frame} of their own with what their seat may know, and nothing else of the game may be
 * sent to them ({@link #log}, {@link #answers}, {@link #game} and a save are the server's). It goes on when one of them is ousted, who may watch it from their
 * seat, and ends when all are; a bot takes the seat of one who {@linkplain #leave leaves}.
 * <p>
 * <b>Automatic games</b>: with no seat for a person every seat is played by a bot, all cards are shown,
 * and the reasons a model gives for its decisions stand in the log.
 * <p>
 * <b>Threads</b>: one thread at a time plays the game ({@link #step}, {@link #accept}, {@link #leave}, {@link #graceMs(int, int)}); what a page shows is the last
 * {@link Frame}, which never changes, so it can be read from any thread while a model thinks ({@link GameRunner}).
 */
public final class LiveGame {

    /** The phase-level questions of a turn: the ones a play of a later phase passes. */
    private static final Set<String> TURN_KINDS = Set.of("unlock", "master", "minion.action", "influence", "discard");

    /** Questions with a decline the game waits for: nothing is decided if the person doesn't answer. */
    private static final Set<String> DECISIONS = Set.of("action.block", "referendum.polling", "combat.strike", "torpor.diablerie",
            "bargain.answer", "bargain.plea", "bargain.plea_answer", "bargain.counter");

    static final int MAX_QUESTIONS = 1_000_000;

    /** In the place of a card: the bargains a person could offer ({@link SharedGame#mute}). */
    public static final int DEALS = -1;

    /** Phase and option id of a play the person chose that waits for its phase. */
    private record Intent(String optionId, Phase phase) {
    }

    /** A person at the table, and what they are about. */
    private static final class Person {
        final int seat;
        int graceMs = 5000;
        /** The number of their last question: their own, a common one would tell how often the others were asked. */
        int seq;
        Intent intent;
        String notice;
        /** With several pages ({@link #together}): the question they will get if nobody does anything before, what it is about, and what they have chosen for it already. */
        Prompt ahead;
        String about;
        String chosen;
        /** They pass every window until something happens. */
        boolean passing;
        /** What they don't want to be asked in: an action by its number, a turn. */
        int skippedAction = -1;
        int skippedTurn = -1;
        /** The cards, by their ids, whose options are not offered to them in windows. */
        final Set<Integer> muted = new java.util.TreeSet<>();
        /** The windows they passed since something happened. */
        final Set<String> passed = new java.util.HashSet<>();

        Person(int seat) {
            this.seat = seat;
        }

        /** What was offered to them before something happened means nothing now. */
        void forget() {
            ahead = null;
            about = null;
            chosen = null;
            passing = false;
            passed.clear();
        }
    }

    /**
     * The game as it stood when the last question came up, as one seat may see it. In an automatic game: as anybody may, all cards shown.
     *
     * @param prompt   the question for this seat, null when it is not the one that is asked
     * @param out      the seat's Methuselah is ousted: its person only watches
     * @param thinking who a model is deciding for now, null when none is; with several people at the table only when {@link Waiting} may name them
     * @param warning  a model that can't be asked any more, and why (the rule bot plays on for it), or null
     * @param waiting  whom the game waits for, null when for this seat or for nobody
     * @param looks    the hidden cards this seat was shown so far, the last ones last
     * @param sights   the hidden cards it may look at now, whenever it likes: the top of a library, cards face down on its own
     */
    public record Frame(TableSnapshot table, Prompt prompt, String notice, List<String> log, String result,
                        boolean over, boolean out, int turn, String thinking, String warning, Waiting waiting, List<Look> looks, List<Look> sights) {
    }

    /**
     * Hidden cards that a seat may see, for its person only.
     *
     * @param turn  the turn they were shown on
     * @param where "Bob's hand"
     */
    public record Look(int turn, String where, List<Shown> cards) {
    }

    public record Shown(int card, String name) {
    }

    /**
     * The game waits for another seat's decision, a person's or a model's. Who that is, is told only when everybody at the table can see that it is theirs to decide. A
     * Methuselah who could play a card from the hand in somebody else's action or phase is asked because of that card, so nobody is told that it is they who are asked.
     *
     * @param seat -1 when it can't be told
     */
    public record Waiting(int seat) {
    }

    /** The game at one moment, for other threads: what the server keeps of it, and the frame of each seat a person sat down at (of -1 when there is none). */
    private record Moment(List<String> log, List<String> answers, List<SavedGame.Left> left, String result, boolean over, int turn, boolean thinking, String warning, int asked, Map<Integer, Frame> frames) {
    }

    /** Starts a log line with a model's reason. */
    public static final String REASON = "\u00bb ";

    private final Game g;
    /** The seats people sat down at. */
    private final List<Integer> humans;
    /** Those who play one now, by seat; replaced as a whole when one leaves. */
    private volatile Map<Integer, Person> people;
    /** The logins of the people, by seat, null for one that is not known. */
    private final Map<Integer, String> logins;
    private final List<SavedGame.Left> left = new ArrayList<>();
    private final CardLibrary library;
    private final Agent[] agents;
    private final List<Deck> decks;
    private final List<Bot> bots;
    private final long seed;
    private boolean bargains;
    private boolean pleas;
    private boolean traitors;
    /** The last turn of a game of a tournament, 0 for any other. */
    private int turns;

    private Question question;
    private Prompt prompt;
    private boolean ended;
    /** Why a card's text stopped the game, null when none did. */
    private String stopped;
    /** Shown as it goes: every step makes a frame, not only the ones the game stops at. */
    private boolean watched;
    /** Several people play it, each at a page of their own ({@link SharedGame}). */
    private boolean together;
    /** The lines of the log at the last {@link #settle}. */
    private int settled;
    /** Who did something last, a play and no pass. */
    private int mover = -1;
    private volatile Moment moment;
    /**
     * The log as each person reads it, by seat, and as it is (-1): the engine's lines and between them what the engine doesn't know, in an automatic game the models' reasons.
     */
    private final Map<Integer, List<String>> shown = new java.util.HashMap<>();
    private int logged;
    /** What each person was shown of hidden cards, by seat. */
    private final Map<Integer, List<Look>> looks = new java.util.HashMap<>();
    private int looked;
    /** The hands that lay open to a person at the last question, "seat:whose". */
    private Set<String> open = Set.of();
    /** What the seats of models get theirs from, by the kind of the seat's bot. */
    private Map<Bot, Models> models;
    /** The plan each seat's bot plays its deck to, null for none. */
    private volatile List<BotPlan> plans = List.of();
    /** The computer player with a name at each seat, null for none. */
    private List<Seated> players = List.of();
    private GameCards cards;
    /** What tells the game from others, for the models' caches: made of its seed and decks, so it is the same when carried on. */
    private String key;
    /** What passed between the game and its models, in order; added to on the game's thread, read by the page that saves. */
    private final List<Chat.Entry> chat = java.util.Collections.synchronizedList(new ArrayList<>());
    /** What each model decided and why, by seat, for the lessons of the game. */
    private final java.util.Map<Integer, List<String>> decisions = new java.util.HashMap<>();

    private LiveGame(CardLibrary library, Game g, Map<Integer, String> people, Agent[] agents, List<Deck> decks, List<Bot> bots, long seed) {
        this.decks = List.copyOf(decks);
        this.bots = java.util.Collections.unmodifiableList(new ArrayList<>(bots));
        this.seed = seed;
        this.g = g;
        this.library = library;
        this.logins = java.util.Collections.unmodifiableMap(new java.util.TreeMap<>(people));
        this.humans = List.copyOf(logins.keySet());
        Map<Integer, Person> at = new java.util.TreeMap<>();
        humans.forEach(i -> at.put(i, new Person(i)));
        this.people = at;
        shown.put(-1, new ArrayList<>());
        humans.forEach(i -> {
            shown.put(i, new ArrayList<>());
            looks.put(i, new ArrayList<>());
        });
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
        return prepare(library, cards, decks, bots, only(human, login), seed, models, traitors, players);
    }

    /** One person, or none (-1), as {@code people}. */
    private static Map<Integer, String> only(int human, String login) {
        return human < 0 ? Map.of() : java.util.Collections.singletonMap(human, login);
    }

    /**
     * @param people the people at the table: the login of each, or null, by seat; empty for an automatic game
     * @param bots   one per deck; that of a person's seat doesn't matter
     */
    public static LiveGame prepare(CardLibrary library, GameCards cards, List<Deck> decks, List<Bot> bots, Map<Integer, String> people, long seed, Map<Bot, Models> models,
                                   boolean traitors, List<Seated> players) {
        List<BotPlan> plans = new ArrayList<>();
        for (int i = 0; i < decks.size(); i++) {
            plans.add(people.containsKey(i) || bots.get(i) == null || bots.get(i).model() ? null : library.botPlan(decks.get(i), cards.registry()));
        }
        LiveGame live = create(library, cards, decks, bots, people, List.of(), seed, true, true, traitors, models, plans, players, 0, 0); // new games strike bargains
        live.publish(false);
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
        return timed(library, cards, decks, bots, only(human, login), seed, models, plans, players, turns, recursions);
    }

    /**
     * @param people as in {@link #prepare(CardLibrary, GameCards, List, List, Map, long, Map, boolean, List)}
     * @param turns  0 for a game without a time limit
     */
    public static LiveGame timed(CardLibrary library, GameCards cards, List<Deck> decks, List<Bot> bots, Map<Integer, String> people, long seed, Map<Bot, Models> models, List<BotPlan> plans,
                                 List<Seated> players, int turns, int recursions) {
        LiveGame live = create(library, cards, decks, bots, people, List.of(), seed, true, true, false, models, plans, players, turns, recursions);
        live.publish(false);
        return live;
    }

    private static LiveGame create(CardLibrary library, GameCards cards, List<Deck> decks, List<Bot> bots, Map<Integer, String> people, List<SavedGame.Left> left, long seed,
                                   boolean bargains, boolean pleas, boolean traitors, Map<Bot, Models> models,
                                   List<BotPlan> plans, List<Seated> players, int turns, int recursions) {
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
        if (turns > 0 || people.isEmpty()) {
            g.turnLimit(turns > 0 ? turns : ReplayService.TURN_LIMIT); // bots alone may never finish
        }
        Agent[] agents = new Agent[decks.size()];
        List<Bot> seats = new ArrayList<>();
        for (int i = 0; i < agents.length; i++) {
            Bot b = people.containsKey(i) ? null : bots.get(i);
            Deck deck = decks.get(i);
            seats.add(b);
            Models from = b == null ? null : models.get(b);
            Models.Seat seat = new Models.Seat(game, i, hash(deck));
            agents[i] = b == null ? null : b.create(seed * 31 + i * 7 + 1,
                    name -> library.modelPlan(deck, registry, from.notes(), (system, tools) -> from.strategist(seat, system, tools)),
                    (system, tools) -> from.client(seat, system, tools), traitors,
                    library.plans(deck, i < plans.size() ? plans.get(i) : null, registry));
        }
        LiveGame live = new LiveGame(library, g, people, agents, decks, seats, seed);
        live.models = models;
        live.plans = plans;
        live.cards = cards;
        live.key = game;
        for (SavedGame.Left l : left) { // it follows the game from its beginning
            agents[l.seat()] = live.successor(l.seat(), l.bot(), l.seat() < plans.size() ? plans.get(l.seat()) : null);
        }
        live.players = java.util.Collections.unmodifiableList(new ArrayList<>(players));
        for (int i = 0; i < agents.length; i++) {
            if (agents[i] instanceof LlmAgent a) {
                String name = live.named(i);
                if (live.player(i) != null) {
                    a.self(PlayerMind.self(live.player(i).name(), live.player(i).manner(), live.neighbours(i), live.player(i).text()));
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
                    if (people.isEmpty()) { // a person playing must not read what the others think
                        live.collectLog();
                        live.show(REASON + name + ": " + d.option() + " \u2013 " + d.reason());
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

    /** The bot that plays on for a person: the one the seat would have had from the start. */
    private Agent successor(int seat, Bot bot, BotPlan plan) {
        if (bot.model()) {
            throw new IllegalArgumentException("Only a scripted bot can take a seat in the middle of a game.");
        }
        return bot.create(seed * 31 + seat * 7 + 1, null, null, false, library.plans(decks.get(seat), plan, cards.registry()));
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
    private List<PlayerMind.Neighbour> neighbours(int seat) {
        List<PlayerMind.Neighbour> out = new ArrayList<>();
        for (int i = 0; i < decks.size(); i++) {
            Bot b = bots.get(i);
            if (i != seat) {
                String login = logins.get(i);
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
        Map<Integer, String> logins = new java.util.HashMap<>();
        save.humans().forEach(i -> logins.put(i, login));
        return restore(library, cards, save, logins, chat, models, players);
    }

    /** @param logins the logins of the people of the save, by seat */
    public static LiveGame restore(CardLibrary library, GameCards cards, SavedGame save, Map<Integer, String> logins, List<Chat.Entry> chat, Map<Bot, Models> models, List<Seated> players) {
        Map<Integer, String> people = new java.util.HashMap<>();
        for (int i : save.humans()) {
            if (i < 0 || i >= save.decks().size()) {
                throw new IllegalArgumentException("The saved game has no seat " + i + ".");
            }
            people.put(i, logins.get(i));
        }
        List<Bot> bots = new ArrayList<>();
        for (int i = 0; i < save.decks().size(); i++) {
            bots.add(people.containsKey(i) ? null : save.bot(i));
        }
        LiveGame live = create(library, cards.withDraft(save.draft()), save.decks(), bots, people, save.left(), save.seed(), save.bargains(), save.pleas(),
                save.traitors(), models, java.util.stream.IntStream.range(0, save.decks().size()).mapToObj(save::plan).toList(), players, save.turns(), save.recursions());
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
        live.publish(false);
        return live;
    }

    /** Plays the answers of a save, each bot seeing its questions. */
    private void again(SavedGame save, String scripts, Map<Integer, String> reasons, Map<List<Integer>, String> summaries) {
        ReplayService.Answers answers = new ReplayService.Answers(save, g, scripts);
        for (int n = 0; ; n++) {
            boolean last = n == save.answers().size();
            int now = n;
            List<SavedGame.Left> gone = save.left().stream().filter(l -> l.answer() == now).toList();
            if (last && gone.isEmpty()) {
                return;
            }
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
            glance();
            gone.forEach(this::gone);
            if (last) {
                return;
            }
            String id = answers.next(q);
            Agent a = agents[q.seat()]; // null for a person
            if (a != null) { // it keeps its memory, that of a bot that takes the seat later too; the saved answer stands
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
     * The game so far as a save: decks, seed and every answer (the people's and the bots'), which replay it exactly. The
     * question a person is looking at is not answered yet, so a replay stops there.
     */
    public SavedGame toSave(String id, String title, String scripts) {
        Moment now = moment;
        return new SavedGame(id, title, java.time.Instant.now(), scripts, seed, -1, decks, bots, now.answers(), now.result(),
                bargains, pleas, traitors, plans, scripts()).people(humans, now.left()).draft(cards.registry().draftEffects()).turns(turns).recursions(g.recursions()).with(players.stream().map(p -> p == null ? null : p.saved()).toList());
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

    /** The seat of the only person there ever was at the table, -1 for none. */
    public int human() {
        if (humans.size() > 1) {
            throw new IllegalStateException("several people play this game");
        }
        return humans.isEmpty() ? -1 : humans.getFirst();
    }

    /** The seats people sat down at, those who left among them. */
    public List<Integer> seats() {
        return humans;
    }

    /** The seats that people play now: not those who left; an ousted one is among them. */
    public List<Integer> people() {
        return List.copyOf(people.keySet());
    }

    public List<Deck> decks() {
        return decks;
    }

    /** No person plays: the bots play the whole game by themselves. */
    public boolean automatic() {
        return humans.isEmpty();
    }

    /** Whether a model plays that seat. */
    boolean model(int seat) {
        return agents[seat] instanceof LlmAgent;
    }

    /** Whether a seat is played by a model, which takes its time over a decision. */
    public boolean slow() {
        return bots.stream().anyMatch(b -> b != null && b.model());
    }

    /** The game as it stands, for a page of its only person to show, or for anybody in an automatic game. */
    public Frame frame() {
        return moment.frames().get(human());
    }

    /** The game as it stands for the person who sat down at that seat, also when they are ousted or have left. Never what another seat sees. */
    public Frame frame(int seat) {
        Frame f = humans.contains(seat) ? moment.frames().get(seat) : null;
        if (f == null) {
            throw new IllegalArgumentException("no person sits at seat " + seat);
        }
        return f;
    }

    /** Every answer given so far, those of the hidden decisions among them: for the server only. */
    public List<String> answers() {
        return moment.answers();
    }

    /** What went wrong at the table, whoever may know it, or null: for the server. {@link Frame#warning} is for a seat. */
    public String warning() {
        return moment.warning();
    }

    /** Whether a model is deciding. */
    boolean thinking() {
        return moment.thinking();
    }

    public Game game() {
        return g;
    }

    /** How long a {@link Mode#WINDOW} waits for the only person before the table passes; 0: it waits. */
    public void graceMs(int ms) {
        graceMs(human(), ms);
    }

    /** The same for the person at a seat, nothing if there is none. */
    public void graceMs(int seat, int ms) {
        Person p = people.get(seat);
        if (p == null) {
            return;
        }
        p.graceMs = Math.max(0, ms);
        if (prompt != null && question.seat() == seat && prompt.mode() == Mode.WINDOW) {
            prompt = new Prompt(prompt.seq(), prompt.mode(), prompt.text(), prompt.passId(), prompt.passLabel(), p.graceMs,
                    prompt.choices());
            publish(false);
        }
    }

    /** The log as it is, also what only some have seen: for the server, a person reads that of their {@link Frame}. */
    public List<String> log() {
        return moment.log();
    }

    /** The question for a person now, whoever they are ({@link #asked}), null when the game is over (or its people are out of it). */
    public Prompt prompt() {
        return prompt;
    }

    /** The seat of the person who is asked now, -1 when none is. */
    public int asked() {
        return moment.asked();
    }

    public boolean over() {
        return ended;
    }

    public TableSnapshot table() {
        return TableSnapshot.of(g, human());
    }

    public String result() {
        if (stopped != null) {
            return stopped;
        }
        return ReplayService.ending(g, turns == 0 && out(), humans.size() > 1, ended);
    }

    // ---- running ------------------------------------------------------------------------------------------------

    /** Answers the question of the only person with {@code optionId} (an option of the prompt, or a later play), then plays on. */
    public void answer(int seq, String optionId) {
        answer(human(), seq, optionId);
    }

    /** The same for the person at a seat. An answer from a seat that isn't asked, or to a question that is gone, changes nothing. */
    public void answer(int seat, int seq, String optionId) {
        if (accept(seat, seq, optionId)) {
            advance();
        }
    }

    boolean accept(int seq, String optionId) {
        return accept(human(), seq, optionId);
    }

    /** Takes the answer of a person without playing on; false when it answers nothing (another seat's question, a late one, an unknown option). */
    boolean accept(int seat, int seq, String optionId) {
        try {
            return accepted(seat, seq, optionId);
        } catch (GameStopped e) {
            stop(e);
            return false;
        }
    }

    private boolean accepted(int seat, int seq, String optionId) {
        Person p = people.get(seat);
        if (p == null || prompt == null || seat != question.seat() || seq != prompt.seq()) {
            return false; // a late answer to a question that is gone, or not theirs to answer
        }
        Choice later = prompt.choices().stream().filter(c -> c.id().equals(optionId) && c.later()).findFirst().orElse(null);
        if (later != null) {
            p.intent = new Intent(optionId, Phase.valueOf(later.phase().toUpperCase()));
            mover = seat;
            if (!applyIntent(p, question)) {
                publish(false);
                return false;
            }
        } else {
            Question.Option taken = question.options().stream().filter(o -> shownId(question, o).equals(optionId)).findFirst().orElse(null);
            if (taken == null) {
                return false;
            }
            if (!taken.pass()) {
                mover = seat;
            }
            g.answer(taken.id());
        }
        p.notice = null;
        prompt = null;
        question = null;
        publish(false);
        return true;
    }

    /** Whether no person plays any more: all have left or are ousted. */
    public boolean deserted() {
        return people.keySet().stream().allMatch(i -> g.player(i).ousted());
    }

    /** Whether the person is out of the game; of several: all who have not left. */
    public boolean out() {
        return !humans.isEmpty() && people.keySet().stream().allMatch(i -> g.player(i).ousted());
    }

    /**
     * The person at a seat leaves the game for good, whatever it is in the middle of: from here on a bot plays the seat. It has seen the game so far as if it had always sat there, so this
     * takes as long as its decisions until now (nothing for the rule bot). The game does not go on by itself.
     *
     * @param bot a scripted one
     * @return false when nothing changes: no person plays the seat, they are ousted, the game is over, or nobody else would be left to play it for (but a game of a tournament goes on)
     */
    public boolean leave(int seat, Bot bot) {
        if (bot.model()) {
            throw new IllegalArgumentException("Only a scripted bot can take a seat in the middle of a game.");
        }
        if (ended || g.over() || !people.containsKey(seat) || g.player(seat).ousted() || turns == 0 && people.keySet().stream().allMatch(i -> i == seat || g.player(i).ousted())) {
            return false;
        }
        BotPlan plan = library.botPlan(decks.get(seat), cards.registry());
        Agent a = successor(seat, bot, plan);
        Game again = Game.start(cards.registry(), decks, seed);
        again.bargains(bargains).pleas(pleas).recursions(g.recursions());
        again.turnLimit(g.turnLimit());
        for (String id : g.answers()) {
            Question q = again.next();
            if (q.seat() == seat) {
                a.choose(again.view(seat), q);
            }
            again.answer(id);
        }
        agents[seat] = a;
        List<BotPlan> with = new ArrayList<>(plans);
        while (with.size() < decks.size()) {
            with.add(null);
        }
        with.set(seat, plan);
        plans = java.util.Collections.unmodifiableList(with);
        gone(new SavedGame.Left(seat, g.answers().size(), bot));
        if (question != null && question.seat() == seat) {
            question = null;
            prompt = null;
        }
        publish(false);
        return true;
    }

    /** A person is gone, and the table is told. */
    private void gone(SavedGame.Left l) {
        Map<Integer, Person> rest = new java.util.TreeMap<>(people);
        rest.remove(l.seat());
        people = rest;
        left.add(l);
        collectLog();
        show(REASON + g.seatName(l.seat()) + ": the person has left the game, the " + l.bot().label().toLowerCase() + " plays on");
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
            publish(false);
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
        if (prompt != null) {
            return false; // somebody is asked
        }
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
        publish(false);
    }

    private boolean stepped(java.util.function.BooleanSupplier wanted) {
        // the rest of the game after its people are ousted is the bots' and of no use to them, but in a tournament
        Question q = turns == 0 && out() ? null : g.next();
        glance();
        if (q == null) {
            ended = true;
            publish(false);
            return false;
        }
        Person p = people.get(q.seat());
        if (p != null && g.player(p.seat).ousted()) { // whatever an ousted Methuselah may still be asked
            g.answer(hasPass(q) ? passId(q) : q.options().getFirst().id());
            return true;
        }
        if (p != null) {
            if (p.intent != null && applyIntent(p, q)) {
                return true;
            }
            p.intent = null;
            question = q;
            prompt = p.ahead != null && p.about.equals(about(q)) ? p.ahead : prompt(g, p, q);
            publish(false);
            return false;
        }
        Agent a = agents[q.seat()];
        if (watched) {
            question = q;
            publish(a instanceof LlmAgent && q.options().size() > 1);
            question = null;
        }
        String id = a.choose(g.view(q.seat()), q);
        if (!wanted.getAsBoolean()) {
            return false;
        }
        if (!q.option(id).pass()) {
            mover = q.seat();
        }
        g.answer(id);
        return true;
    }

    /** Notes what the people were shown since the last question: what an effect let them look at, and a hand that lies open now. */
    private void glance() {
        List<Game.Look> all = g.looks(looked);
        looked += all.size();
        for (Game.Look l : all) {
            shown(l.seat(), l.where(), l.cards(), l == all.getFirst());
        }
        Set<String> now = new java.util.HashSet<>();
        for (int seat : humans) {
            PlayerView v = g.view(seat);
            for (PlayerState p : g.players()) {
                if (p.seat() != seat && !p.ousted() && v.openHand(p.seat()) && now.add(seat + ":" + p.seat()) && !open.contains(seat + ":" + p.seat())) {
                    shown(seat, p.name() + "'s hand", p.cards(com.github.enerccio.vtes.engine.Zone.HAND).stream().map(i -> g.card(i).cardId()).toList(), true);
                }
            }
        }
        open = now;
    }

    /** @param first the cards don't belong to those shown before them */
    private void shown(int seat, String where, List<Integer> cards, boolean first) {
        List<Look> all = looks.get(seat);
        if (all == null || cards.isEmpty()) {
            return;
        }
        List<Shown> is = new ArrayList<>(cards.stream().map(this::shown).toList());
        if (!first && !all.isEmpty() && all.getLast().turn() == g.turnNumber() && all.getLast().where().equals(where)) { // the top three cards, looked at one by one
            is.addAll(0, all.removeLast().cards());
        }
        all.add(new Look(g.turnNumber(), where, List.copyOf(is)));
    }

    private Shown shown(int card) {
        return new Shown(card, g.registry().get(card).name());
    }

    /** The hidden cards a seat may look at as long as things stand as they do. */
    private List<Look> sights(int seat) {
        List<Look> out = new ArrayList<>();
        PlayerView v = g.view(seat);
        for (PlayerState p : g.players()) {
            for (var zone : List.of(com.github.enerccio.vtes.engine.Zone.LIBRARY, com.github.enerccio.vtes.engine.Zone.CRYPT)) {
                int top = p.ousted() ? -1 : v.seenTop(p.seat(), zone);
                if (top >= 0) {
                    out.add(new Look(g.turnNumber(), "The top of " + (p.seat() == seat ? "your " : p.name() + "'s ") + zone.name().toLowerCase(), List.of(shown(g.card(top).cardId()))));
                }
            }
        }
        Map<Integer, List<Shown>> stored = new java.util.TreeMap<>();
        for (var c : g.cards()) {
            if (c.zone() == com.github.enerccio.vtes.engine.Zone.STORED && c.host() >= 0 && v.sees(c.iid())) {
                stored.computeIfAbsent(c.host(), x -> new ArrayList<>()).add(shown(c.cardId()));
            }
        }
        stored.forEach((host, cards) -> out.add(new Look(g.turnNumber(), "Out of play on " + g.name(host), List.copyOf(cards))));
        return List.copyOf(out);
    }

    private void collectLog() {
        shown.forEach((seat, lines) -> lines.addAll(g.log(seat, logged)));
        logged = g.log().size();
    }

    /** A line for everybody that is not the engine's. */
    private void show(String line) {
        shown.values().forEach(lines -> lines.add(line));
    }

    /** @param thinking a model is deciding {@link #question} */
    private void publish(boolean thinking) {
        collectLog();
        String result = result();
        boolean several = humans.size() > 1;
        // a person alone with bots is told whom a model decides for; people are told no more of each other than they would see
        String thinker = thinking && (!several || open(question)) ? named(question.seat()) : null;
        Waiting waiting = prompt != null || thinking ? new Waiting(open(question) ? question.seat() : -1) : null;
        Map<Integer, Frame> frames = new java.util.HashMap<>();
        for (int seat : humans.isEmpty() ? List.of(-1) : humans) {
            Person p = people.get(seat);
            boolean asked = prompt != null && question.seat() == seat;
            Prompt to = asked ? prompt : p == null ? null : p.ahead;
            frames.put(seat, new Frame(TableSnapshot.of(g, seat), p != null && p.chosen != null ? null : to, p == null ? null : p.notice, List.copyOf(shown.get(seat)), result, ended, seat >= 0 && g.player(seat).ousted(), g.turnNumber(),
                    thinker, warning(several ? seat : -1), asked ? null : waiting, List.copyOf(looks.getOrDefault(seat, List.of())), seat < 0 ? List.of() : sights(seat)));
        }
        moment = new Moment(List.copyOf(shown.get(-1)), g.answers(), List.copyOf(left), result, ended, g.turnNumber(), thinking, warning(-1), prompt == null ? -1 : question.seat(), Map.copyOf(frames));
    }

    /** What went wrong, for a seat that is told only of cards it has in sight; for -1 of all. */
    private String warning(int seat) {
        String warning = null;
        for (int i = 0; i < agents.length; i++) {
            if (agents[i] instanceof LlmAgent a && a.gone() != null) {
                warning = named(i) + ": the model can't be asked (" + a.gone() + "); the rule bot plays on";
            }
        }
        if (!g.skipped().isEmpty()) {
            PlayerView v = seat < 0 ? null : g.view(seat);
            warning = (warning == null ? "" : warning + " \u00b7 ") + "left out of the game: " + g.skipped().stream()
                    .map(s -> v == null || g.cards().stream().anyMatch(c -> c.cardId() == s.card() && v.sees(c.iid())) ? ReplayService.left(g.registry(), s) : "a part of a card").distinct()
                    .collect(java.util.stream.Collectors.joining("; "));
        }
        return warning;
    }

    /**
     * Whether everybody at the table can see that this question is for its seat to decide: it has to be answered, it is about the seat's own phase, or the block, the votes or the strike are
     * asked for because of cards on the table. Not when it is there only for a card in the hand.
     */
    private boolean open(Question q) {
        return switch (classify(q)) {
            case MANDATORY, TURN -> true;
            case WINDOW -> false;
            case DECISION -> q.options().stream().anyMatch(o -> !o.pass() && !fromHand(q, o));
        };
    }

    private boolean fromHand(Question q, Question.Option o) {
        return refs(q, o).stream().anyMatch(i -> g.card(i).zone() == com.github.enerccio.vtes.engine.Zone.HAND || g.card(i).zone() == com.github.enerccio.vtes.engine.Zone.STORED);
    }

    void watched() {
        watched = true;
    }

    // ---- several pages at one table (SharedGame) --------------------------------------------------------------------

    /**
     * What the game stands at.
     *
     * @param seat   whose question it is, -1 when it is over
     * @param person a person sits there
     * @param mode   of the question
     * @param hidden the others can't know that it is asked
     * @param own    it is part of what its seat is doing itself, with nothing of its hand: how it uses the card it has just played
     * @param grew   something was written to the log since the last time
     * @param busy   an action, a combat or a referendum goes on
     */
    record Stop(int seat, boolean person, Mode mode, boolean hidden, boolean own, boolean grew, boolean busy, int turn, Phase phase) {
        boolean over() {
            return seat < 0;
        }
    }

    /** From now on {@link SharedGame} plays it: the people's windows are shown to all of them at once, before the game comes to them one after the other. */
    void together() {
        together = true;
        people.values().forEach(p -> p.graceMs = 0); // the pages don't pass by themselves
        settled = g.log().size();
    }

    /** Runs the game on to its next question, and does with it what its person has said already: they pass, or are not to be asked. Nothing is decided for a bot. */
    Stop settle() {
        Question q;
        while (true) {
            if (ended) {
                return new Stop(-1, false, null, false, false, grew(), false, g.turnNumber(), g.phase());
            }
            try {
                q = turns == 0 && out() ? null : g.next();
                if (turns == 0 && out()) {
                    q = null; // the last of them was ousted just now
                }
                glance();
                if (g.log().size() > settled) {
                    people.values().forEach(Person::forget);
                }
                if (q == null) {
                    ended = true;
                    prompt = null;
                    question = null;
                    publish(false);
                    continue;
                }
                Person p = people.get(q.seat());
                if (p == null || prompt != null && question == q) {
                    break;
                }
                if (g.player(p.seat).ousted()) {
                    g.answer(hasPass(q) ? passId(q) : q.options().getFirst().id());
                    continue;
                }
                if (p.intent != null && applyIntent(p, q)) {
                    continue;
                }
                p.intent = null;
                question = q;
                prompt = p.ahead != null && p.about.equals(about(q)) ? p.ahead : prompt(g, p, q);
                if (!prompt.equals(p.ahead)) {
                    p.chosen = null;
                }
                p.ahead = null;
                if (prompt.mode() == Mode.WINDOW) {
                    if (p.passing || skips(p) || prompt.choices().isEmpty() || p.passed.contains(about(q))) {
                        given(p, passId(q));
                        continue;
                    }
                    if (p.chosen != null) {
                        String id = p.chosen;
                        p.chosen = null;
                        accepted(p.seat, prompt.seq(), id);
                        continue;
                    }
                }
                break;
            } catch (GameStopped e) {
                stop(e);
            }
        }
        boolean grew = grew();
        ahead();
        publish(false);
        Person p = people.get(q.seat());
        return new Stop(q.seat(), p != null, mode(q), !open(q), own(q), grew, g.action() != null || g.combat() != null || g.view(0).referendum() != null, g.turnNumber(), g.phase());
    }

    private boolean own(Question q) {
        return mover == q.seat() && q.kind().matches("(effect|play|ability)\\..*") && q.options().stream().noneMatch(o -> !o.pass() && fromHand(q, o));
    }

    private boolean grew() {
        int now = g.log().size();
        boolean grew = now > settled;
        settled = now;
        return grew;
    }

    private void given(Person p, String optionId) {
        g.answer(optionId);
        p.notice = null;
        prompt = null;
        question = null;
    }

    /**
     * What the others will be asked if all pass from here on, found on a copy of the game: each sees it now and can choose at the same time as the others, and nobody learns from their own
     * questions whether somebody before them had one. It ends where something would happen.
     */
    private void ahead() {
        Map<Integer, Prompt> before = new java.util.HashMap<>();
        for (Person p : people.values()) {
            if (p.ahead != null) {
                before.put(p.seat, p.ahead);
            }
            p.ahead = null;
        }
        Map<Integer, String> was = new java.util.HashMap<>();
        people.values().forEach(p -> was.put(p.seat, p.about));
        Set<Integer> done = new java.util.HashSet<>();
        try {
            Game c = g.copy();
            int lines = c.log().size();
            for (int hop = 0; hop < 60; hop++) {
                Question n = c.next();
                if (n == null || c.log().size() > lines) {
                    break;
                }
                Person p = people.get(n.seat());
                Mode m = mode(n);
                if (p != null && !g.player(p.seat).ousted() && !(prompt != null && question.seat() == p.seat) && !done.contains(p.seat)) {
                    String about = about(n);
                    boolean passes = m == Mode.WINDOW && (p.passing || skips(p) || p.passed.contains(about));
                    if (!passes) {
                        Prompt shown = before.containsKey(p.seat) && about.equals(was.get(p.seat)) ? before.get(p.seat) : prompt(c, p, n);
                        if (m != Mode.WINDOW || !shown.choices().isEmpty()) {
                            done.add(p.seat);
                            p.ahead = shown;
                            p.about = about;
                            if (!shown.equals(before.get(p.seat))) {
                                p.chosen = null;
                            }
                        }
                    }
                }
                if (!hasPass(n) || m == Mode.TURN && hop > 0) {
                    break;
                }
                c.answer(passId(n));
            }
        } catch (RuntimeException e) {
            // a card's text stopped the copy: the game itself will say so when it comes there
        }
        for (Person p : people.values()) {
            if (p.ahead == null && !(prompt != null && question.seat() == p.seat)) {
                p.chosen = null;
            }
        }
    }

    /** What tells one question from another as long as nothing happens. */
    private static String about(Question q) {
        return q.kind() + q.options().stream().map(Question.Option::id).toList();
    }

    private boolean skips(Person p) {
        return g.turnPlayer() != p.seat && p.skippedTurn == g.turnNumber() || g.action() != null && p.skippedAction == g.action().id();
    }

    /** Whether the person who is asked is so because of a card in their hand. */
    boolean secret() {
        return prompt != null && question.options().stream().anyMatch(o -> !o.pass() && fromHand(question, o));
    }

    /** Whether the person at a seat does not want to be asked now. */
    boolean skipping(int seat) {
        Person p = people.get(seat);
        return p != null && skips(p);
    }

    /** Whether the person has something to look at: a question of their own, or one that would come. */
    boolean offered(int seat) {
        Person p = people.get(seat);
        return p != null && p.chosen == null && (p.ahead != null || prompt != null && question.seat() == seat);
    }

    /** What the person has chosen for a question the game has not come to, or that waits: as it reads, or null. */
    String chosen(int seat) {
        Person p = people.get(seat);
        if (p == null || p.chosen == null) {
            return null;
        }
        Prompt of = p.ahead != null ? p.ahead : prompt;
        return p.chosen.equals(of.passId()) ? of.passLabel() : of.choices().stream().filter(c -> c.id().equals(p.chosen)).map(Choice::label).findFirst().orElse(null);
    }

    /**
     * A person chooses for the question they see, whether the game has come to it or not. It counts when it does ({@link #settle}, {@link #take}); until then they can choose again.
     *
     * @param optionId null takes back what they chose
     * @return false when that is not their question, or no option of it
     */
    boolean choose(int seat, int seq, String optionId) {
        Person p = people.get(seat);
        Prompt of = p == null ? null : prompt != null && question.seat() == seat ? prompt : p.ahead;
        if (of == null || of.seq() != seq || optionId != null && !optionId.equals(of.passId()) && of.choices().stream().noneMatch(c -> c.id().equals(optionId))) {
            return false;
        }
        if (of.mode() == Mode.WINDOW && optionId != null && of != p.ahead) { // the game is there
            if (optionId.equals(of.passId())) {
                p.passed.add(about(question));
            }
            accept(seat, seq, optionId);
        } else if (of.mode() == Mode.WINDOW && optionId != null && optionId.equals(of.passId())) {
            p.passed.add(p.about);
            p.ahead = null;
        } else {
            p.chosen = optionId;
        }
        return true;
    }

    /** Has what the person who is asked chose count; false when they have chosen nothing, or it can't be done. */
    boolean take() {
        Person p = prompt == null ? null : people.get(question.seat());
        if (p == null || p.chosen == null) {
            return false;
        }
        String id = p.chosen;
        p.chosen = null;
        return accept(p.seat, prompt.seq(), id);
    }

    /** Decides for the person who is asked: passes, or what the rule bot would do where that can't be. */
    void decide() {
        Person p = people.get(question.seat());
        p.chosen = null;
        p.intent = null;
        try {
            given(p, hasPass(question) ? passId(question) : new com.github.enerccio.vtes.bots.RuleBot(seed * 31 + p.seat).choose(g.view(p.seat), question));
        } catch (GameStopped e) {
            stop(e);
        }
    }

    /** The person passes every window until something happens. */
    void passing(int seat) {
        Person p = people.get(seat);
        if (p != null) {
            p.passing = true;
        }
    }

    /** The person is not to be asked in the action that goes on, in this turn, or both no more. Nobody else is told. */
    void skip(int seat, boolean action, boolean turn) {
        Person p = people.get(seat);
        if (p != null) {
            p.skippedAction = action && g.action() != null ? g.action().id() : -1;
            p.skippedTurn = turn ? g.turnNumber() : -1;
        }
    }

    /** The person is not to be offered that card in windows, or is again. */
    void mute(int seat, int card, boolean on) {
        Person p = people.get(seat);
        if (p == null || !(on ? p.muted.add(card) : p.muted.remove(card))) {
            return;
        }
        p.ahead = null; // it is made again, without the card or with it
        p.about = null;
        if (prompt != null && question.seat() == seat && prompt.mode() == Mode.WINDOW) {
            prompt = prompt(g, p, question);
        }
    }

    Set<Integer> muted(int seat) {
        Person p = people.get(seat);
        return p == null ? Set.of() : Set.copyOf(p.muted);
    }

    /** Ends the game where it stands, and says so. */
    void end(String how) {
        stopped = how;
        ended = true;
        prompt = null;
        question = null;
        publish(false);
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
        List<PlayerMind.Neighbour> others = neighbours(seat);
        for (PlayerState p : g.players()) {
            b.append(p.name()).append(": ").append(p.seat() == seat ? "you" : others.get(p.seat() < seat ? p.seat() : p.seat() - 1).who())
                    .append(p.ousted() ? ", ousted" : ", still in, pool " + p.pool()).append(", VP ").append(p.vp()).append('\n');
        }
        boolean left = turns == 0 && out() && !g.over();
        b.append("\nRESULT\n").append(left ? "The game was left on turn " + g.turnNumber() + ", when the " + (humans.size() > 1 ? "last " : "") + "person was ousted: nobody knows how it would have ended." : String.valueOf(result()))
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
    private boolean applyIntent(Person p, Question q) {
        Intent in = p.intent;
        if (q.options().stream().anyMatch(o -> o.id().equals(in.optionId()))) {
            p.intent = null;
            g.answer(in.optionId());
            return true;
        }
        if (turnLevel(q) && g.phase().ordinal() < in.phase().ordinal()) {
            g.answer(passId(q));
            return true;
        }
        p.intent = null;
        p.notice = "That can't be played any more.";
        return false;
    }

    // ---- the prompt ---------------------------------------------------------------------------------------------

    /** @param at the game that asks: this one, or a copy of it that ran ahead without anything happening */
    private Prompt prompt(Game at, Person p, Question q) {
        Set<Integer> shown = TableSnapshot.of(g, p.seat).iids();
        Mode mode = mode(q);
        List<Choice> choices = new ArrayList<>();
        Set<String> have = new LinkedHashSet<>();
        String passId = null;
        String passLabel = null;
        for (Question.Option o : q.options()) {
            if (o.pass()) {
                passId = o.id();
                passLabel = o.label();
            } else {
                have.add(o.id());
                if (at != g && unseen(g.view(p.seat), q, o) || muted(p, q, o)) {
                    continue; // nothing is told of what is still to be drawn
                }
                choices.add(choice(q, o, shown, false, null));
            }
        }
        if (turnLevel(q)) {
            try {
                choices.addAll(later(at, q, shown, have));
            } catch (GameStopped e) {
                // a card's text stopped the copy, not this game: the later phases show when they come
            }
        }
        String text = q.prompt() == null || q.prompt().isBlank() ? q.kind() : q.prompt();
        return new Prompt(++p.seq, mode, text, passId, passLabel, mode == Mode.WINDOW ? p.graceMs : 0, choices);
    }

    /** A window's option that is mainly about a card its person doesn't want to be asked about. */
    private boolean muted(Person p, Question q, Question.Option o) {
        if (p.muted.isEmpty() || mode(q) != Mode.WINDOW) {
            return false;
        }
        if (q.kind().equals("bargain.offer")) {
            return p.muted.contains(DEALS);
        }
        List<Integer> of = refs(q, o);
        return !of.isEmpty() && p.muted.contains(g.card(of.getFirst()).cardId());
    }

    private static boolean hasPass(Question q) {
        return q.options().stream().anyMatch(Question.Option::pass);
    }

    private static String passId(Question q) {
        return q.options().stream().filter(Question.Option::pass).findFirst().orElseThrow().id();
    }

    /** One of the seat's own phases, which can be left by passing. */
    private boolean turnLevel(Question q) {
        return g.turnPlayer() == q.seat() && TURN_KINDS.contains(q.kind()) && hasPass(q);
    }

    /** At a table of several pages a block or a strike that somebody is asked for only because of a card in their hand is a window like any other: else the wait for it would tell. */
    private Mode mode(Question q) {
        Mode m = classify(q);
        return together && m == Mode.DECISION && !open(q) ? Mode.WINDOW : m;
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
    private List<Choice> later(Game at, Question q, Set<Integer> shown, Set<String> have) {
        int human = q.seat();
        PlayerView v = g.view(human);
        List<Choice> out = new ArrayList<>();
        Game c = at.copy();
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
                if (!o.pass() && !unseen(v, cq, o) && have.add(o.id())) {
                    out.add(choice(cq, o, shown, true, c.phase().name().toLowerCase()));
                }
            }
        }
        return out;
    }

    /** The id of an option as the person gets it: one that has the number of a card they can't see ("card 2 of an uncontrolled region") goes by its place. */
    private String shownId(Question q, Question.Option o) {
        return unseen(g.view(q.seat()), q, o) ? "hidden:" + q.options().indexOf(o) : o.id();
    }

    /** Whether an option is about a card that the seat can't see. A play of a later phase with one would tell it what it draws. */
    private boolean unseen(PlayerView v, Question q, Question.Option o) {
        return refs(q, o).stream().anyMatch(i -> i < v.cards() && !v.sees(i));
    }

    // ---- options and the cards they are about -------------------------------------------------------------------

    private Choice choice(Question q, Question.Option o, Set<Integer> shown, boolean later, String phase) {
        String id = later ? o.id() : shownId(q, o);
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
