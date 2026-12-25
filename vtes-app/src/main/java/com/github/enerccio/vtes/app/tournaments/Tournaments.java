package com.github.enerccio.vtes.app.tournaments;

import com.github.enerccio.llm.commons.domain.model.impl.AI;
import com.github.enerccio.llm.commons.domain.security.model.User;
import com.github.enerccio.llm.commons.domain.service.AIService;
import com.github.enerccio.llm.commons.domain.service.InferenceServices;
import com.github.enerccio.llm.commons.domain.service.run.Runs;
import com.github.enerccio.vtes.app.cards.CustomCards;
import com.github.enerccio.vtes.app.decks.DeckShelf;
import com.github.enerccio.vtes.app.play.ClaudeAccess;
import com.github.enerccio.vtes.app.play.LiveGame;
import com.github.enerccio.vtes.app.play.Models;
import com.github.enerccio.vtes.app.play.PlatformModels;
import com.github.enerccio.vtes.app.players.ComputerPlayer;
import com.github.enerccio.vtes.app.players.Learning;
import com.github.enerccio.vtes.app.players.PlayerService;
import com.github.enerccio.vtes.app.players.Seated;
import com.github.enerccio.vtes.app.replay.Bot;
import com.github.enerccio.vtes.app.replay.CardLibrary;
import com.github.enerccio.vtes.app.replay.CardLibrary.DeckOption;
import com.github.enerccio.vtes.app.replay.GameCards;
import com.github.enerccio.vtes.app.replay.NoLongerReplays;
import com.github.enerccio.vtes.app.replay.SavedGame;
import com.github.enerccio.vtes.app.replay.SavedGames;
import com.github.enerccio.vtes.app.tournaments.StoredTournament.State;
import com.github.enerccio.vtes.app.trials.Trials;
import com.github.enerccio.vtes.bots.event.Event;
import com.github.enerccio.vtes.bots.event.EventRun;
import com.github.enerccio.vtes.bots.event.Scores;
import com.github.enerccio.vtes.engine.Deck;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.shared.Registration;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.DisposableBean;
import org.springframework.beans.factory.InitializingBean;
import org.springframework.beans.factory.annotation.Autowired;

import java.io.IOException;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executor;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.BooleanSupplier;

/**
 * Plays the users' tournaments ({@link Event}) in the background, whether their page is open or not. One is played at a time on the server, the others wait in the order they came; its
 * games are played on the threads of the {@link Trials}, several at once, but those with a model at the table one after the other on a thread of their own. How far it is is kept
 * after each game, and every game is saved ({@link SavedGames}), so a tournament goes on after a restart of the app where it was; one with models then waits for its user, whose
 * allowance it uses.
 * <p>
 * <b>A person's game</b> is played in the play page ({@link #seat}). A tournament that only waits for it leaves its turn to the others. Once the person is out the game counts on
 * without them: on their page, or here when they leave it.
 */
public class Tournaments implements InitializingBean, DisposableBean {

    private static final Logger log = LoggerFactory.getLogger(Tournaments.class);

    /** The id of the runs of the platform that are tournaments. */
    public static final String RUN = "tournament";
    /** The most tournaments of a user that are not finished or stopped. */
    static final int MOST_OPEN = 5;
    /** Of how many finished tournaments of a user the games are kept, the last ones; the results of the others stay. */
    public static final int KEPT = 20;
    public static final int LEAST_LIMIT = 3;
    public static final int MOST_LIMIT = 30;
    private static final long SIGN_NANOS = TimeUnit.SECONDS.toNanos(20);

    /**
     * Who takes part.
     *
     * @param deck  the deck's id, as in {@link DeckShelf}
     * @param bot   who plays it, null for the person; for a player with a name it is not looked at
     * @param named the uuid of a computer player, or null
     */
    public record Entry(String deck, Bot bot, String named) {
    }

    /** What a new tournament is. */
    public record Request(String name, List<Entry> players, int rounds, int limit, boolean draft, long seed) {
    }

    /** What a tournament does just now. */
    public enum Stage {
        PLAYING,
        /** Waiting for another tournament. */
        WAITING,
        /** The person's game is to be played, and no other game of the round is left. */
        PERSON,
        STOPPED,
        FINISHED
    }

    /**
     * A tournament to look at.
     *
     * @param mine  the user may change it
     * @param yours the person's game that is to be played, null when there is none now, or it is another user's
     */
    public record Shown(StoredTournament stored, boolean mine, Sheet sheet, Event event, Progress progress, Stage stage, Event.Table yours) {
    }

    /** A tournament that is running, or whose last games are just being given up. */
    private final class Job {
        private final String uuid;
        private final String name;
        private final Long user;
        private final String login;
        private final Sheet sheet;
        private final Event event;
        private final GameCards cards;
        private Map<Bot, Models> models = Map.of();
        /** The computer players with a name, by number; null for the others. */
        private List<Seated> seated;
        private volatile boolean stopped;
        private volatile boolean gone;
        /** The round whose game the person is out of, 0 for none. */
        private volatile int out;
        private volatile String problem;
        /** How many pages the person's game is open on. */
        private int pages;
        private Runs.Run run;
        private final AtomicLong sign = new AtomicLong(System.nanoTime());

        private Job(StoredTournament t) {
            uuid = t.getUuid();
            name = t.getName();
            user = t.getOwner().getId();
            login = t.getOwner().getLogin();
            sheet = t.sheet();
            Progress p = t.progress();
            event = StoredTournament.event(sheet, p);
            out = p.out();
            problem = p.problem();
            cards = customs.game(sheet.cards());
            seated = sheet.players().stream().map(x -> x.named() == null ? null : new Seated(x.named(), x.name(), null, null, null, 0, "")).toList();
        }

        private Progress progress() {
            return new Progress(event.results(), event.after(), out, problem, false);
        }

        private String label() {
            boolean waits;
            synchronized (Tournaments.this) {
                waits = waiting.contains(this);
            }
            return name + (waits ? ", waiting for another tournament" : ": " + event.results().size() + " of " + sheet.plan().games() + " games");
        }

        /** Whether there is a game to play here. */
        private boolean ready() {
            return !stopped && !gone && event.open().stream().anyMatch(t -> where(this, t) != null);
        }
    }

    private final CardLibrary library;
    private final SavedGames saves;
    private final TournamentService service;
    private final Executor bots;
    /** For the games with models. */
    private final ExecutorService slow = Executors.newSingleThreadExecutor(Thread.ofVirtual().name("vtes-tournament-", 0).factory());
    private final Map<String, Job> jobs = new LinkedHashMap<>();
    private final List<Job> waiting = new ArrayList<>();
    private volatile Job playing;
    private CompletableFuture<Void> over = CompletableFuture.completedFuture(null);
    private volatile boolean closed;
    private final List<Runnable> listeners = new CopyOnWriteArrayList<>();

    @Autowired
    private CustomCards customs;

    @Autowired
    private DeckShelf shelf;

    @Autowired
    private PlayerService players;

    @Autowired
    private Learning learning;

    @Autowired
    private ClaudeAccess claude;

    @Autowired
    private AIService ais;

    @Autowired
    private InferenceServices inference;

    @Autowired
    private User user;

    public Tournaments(CardLibrary library, SavedGames saves, TournamentService service, Trials trials) {
        this.library = library;
        this.saves = saves;
        this.service = service;
        this.bots = trials.games();
    }

    /** What was running when the app went down goes on. */
    @Override
    public void afterPropertiesSet() throws Exception {
        Set<String> there = new HashSet<>(service.uuids());
        for (String of : saves.tournaments()) {
            if (!there.contains(of)) {
                saves.clear(of);
            }
        }
        for (StoredTournament t : service.running()) {
            try {
                if (t.sheet().players().stream().anyMatch(Sheet.Player::model)) {
                    service.keep(t.getUuid(), State.STOPPED, t.progress().stopped("The server was started again. Carry it on when its models may play."));
                } else {
                    open(new Job(t));
                }
            } catch (Exception e) {
                log.error("The tournament {} can't go on", t.getUuid(), e);
                service.keep(t.getUuid(), State.STOPPED, t.progress().stopped("It could not go on after the server was started again: " + e.getMessage()));
            }
        }
    }

    @Override
    public void destroy() {
        closed = true;
        CompletableFuture<Void> last;
        synchronized (this) {
            last = over;
        }
        slow.shutdownNow();
        try {
            last.get(10, TimeUnit.SECONDS);
        } catch (Exception e) {
            log.warn("The tournament being played did not end in time: {}", e.toString());
        }
    }

    // ---- asked on a page --------------------------------------------------------------------------------------------

    /** @param listener called on any thread when a tournament goes on, waits or ends */
    public Registration listen(Runnable listener) {
        listeners.add(listener);
        return () -> listeners.remove(listener);
    }

    private void tell() {
        for (Runnable l : listeners) {
            try {
                l.run();
            } catch (RuntimeException e) {
                log.debug("A page was not told of a tournament: {}", e.toString());
            }
        }
    }

    /** A tournament the current user may see, null for any other. */
    public Shown look(String uuid) throws Exception {
        StoredTournament t = service.visible(uuid);
        return t == null ? null : shown(t);
    }

    /** What is to be seen of a stored one. */
    public Shown shown(StoredTournament t) {
        boolean mine = t.getOwner().getId().equals(user.getId());
        Job j;
        Stage stage;
        synchronized (this) {
            j = t.getState() == State.RUNNING ? jobs.get(t.getUuid()) : null;
            stage = t.getState() == State.FINISHED ? Stage.FINISHED : j == null ? Stage.STOPPED : j == playing ? Stage.PLAYING : waiting.contains(j) ? Stage.WAITING : Stage.PERSON;
        }
        Sheet sheet = j == null ? t.sheet() : j.sheet;
        Progress p = j == null ? t.progress() : j.progress();
        Event event = j == null ? StoredTournament.event(sheet, p) : j.event;
        Event.Table yours = j == null || !mine ? null : event.open().stream().filter(x -> x.seats().contains(sheet.person())).findFirst().orElse(null);
        return new Shown(t, mine, sheet, event, p, stage, yours);
    }

    /** A game of a tournament the current user may see. */
    public SavedGame game(String id) throws Exception {
        String of = id.substring(0, Math.max(0, id.indexOf('/')));
        SavedGame g = service.visible(of) == null ? null : saves.ofTournament(id);
        if (g == null) {
            throw new IllegalArgumentException("That game of a tournament is not there, or the tournament is not shared with you.");
        }
        return g;
    }

    public static String id(String tournament, int round, int table) {
        return tournament + "/r" + round + "-t" + table;
    }

    /**
     * Starts a tournament for the current user, with decks they may see and players they may play with.
     *
     * @throws IllegalArgumentException saying why it can't be played
     * @throws SecurityException        when the user may not use a model
     */
    public StoredTournament start(Request r) throws Exception {
        if (r.limit < LEAST_LIMIT || r.limit > MOST_LIMIT) {
            throw new IllegalArgumentException("A game ends after " + LEAST_LIMIT + " to " + MOST_LIMIT + " rounds of its table.");
        }
        room();
        Event.Plan plan = new Event.Plan(r.players.size(), r.rounds, r.limit, r.seed);
        List<DeckOption> options = shelf.options();
        List<DeckOption> chosen = new ArrayList<>();
        List<ComputerPlayer> named = new ArrayList<>();
        Set<String> sitting = new HashSet<>();
        boolean person = false;
        for (Entry e : r.players) {
            DeckOption d = e.deck == null ? null : DeckShelf.find(options, e.deck);
            if (d == null || !d.playable()) {
                throw new IllegalArgumentException("Player " + (chosen.size() + 1) + " needs a deck that can be played" + (d == null ? "." : ": " + d.name() + " has " + d.problem() + "."));
            }
            chosen.add(d);
            ComputerPlayer p = e.named == null ? null : players.visible(e.named);
            if (e.named != null && p == null) {
                throw new IllegalArgumentException("A computer player is not there any more, or not shared with you.");
            }
            named.add(p);
            if (p != null && !sitting.add(p.getUuid())) {
                throw new IllegalArgumentException(p.getName() + " can take part once only.");
            }
            if (p == null && e.bot != null && e.bot.model()) {
                throw new IllegalArgumentException("A model takes part as a computer player with a name.");
            }
            if (p == null && e.bot == null) {
                if (person) {
                    throw new IllegalArgumentException("Only one player can be you.");
                }
                person = true;
            }
        }
        List<Deck> decks = chosen.stream().map(DeckOption::deck).toList();
        GameCards cards = shelf.game(decks);
        List<Sheet.Player> all = new ArrayList<>();
        for (int i = 0; i < decks.size(); i++) {
            ComputerPlayer p = named.get(i);
            Bot bot = p == null ? r.players.get(i).bot : p.getBot();
            all.add(new Sheet.Player(p != null ? p.getName() : bot == null ? user.getLogin() : null, decks.get(i), shelf.origin(chosen.get(i)),
                    bot == null || bot.model() ? null : library.botPlan(decks.get(i), cards.registry()), bot, p == null ? null : p.getUuid()));
        }
        return begin(r.name, new Sheet(plan, r.draft, all, cards.scripts()));
    }

    /**
     * Starts the games of a draft for the current user, with the decks that were drafted: a tournament, or with one round at a single table one game.
     *
     * @param sheet its person is the current user
     * @throws IllegalArgumentException saying why it can't be played
     * @throws SecurityException        when the user may not use a model
     */
    public StoredTournament start(String name, Sheet sheet) throws Exception {
        if (sheet.plan().limit() < LEAST_LIMIT || sheet.plan().limit() > MOST_LIMIT) {
            throw new IllegalArgumentException("A game ends after " + LEAST_LIMIT + " to " + MOST_LIMIT + " rounds of its table.");
        }
        room();
        for (Sheet.Player p : sheet.players()) {
            if (p.named() != null && players.visible(p.named()) == null) {
                throw new IllegalArgumentException("The computer player " + p.name() + " is not there any more, or not shared with you.");
            }
        }
        return begin(name, sheet);
    }

    private StoredTournament begin(String name, Sheet sheet) throws Exception {
        Map<Bot, Models> models = models(sheet);
        StoredTournament t = service.visible(service.create(name, sheet).getUuid());
        Job j = new Job(t);
        sit(j, models);
        open(j);
        return t;
    }

    private void room() {
        synchronized (this) {
            if (jobs.values().stream().filter(j -> j.user.equals(user.getId()) && !j.stopped).count() >= MOST_OPEN) {
                throw new IllegalArgumentException("You have " + MOST_OPEN + " tournaments running already: finish or stop one first.");
            }
        }
    }

    /** The custom cards of a tournament that other users can't use, though they see them in a shared one. */
    public List<String> unshared(Sheet sheet) {
        return shelf.unshared(sheet.players().stream().map(Sheet.Player::deck).toList());
    }

    /** Asks for the models of the current user that the players need. */
    private Map<Bot, Models> models(Sheet sheet) throws Exception {
        Map<Bot, Models> out = new EnumMap<>(Bot.class);
        AI ai = null;
        for (Sheet.Player p : sheet.players()) {
            if (p.bot() == Bot.CLAUDE) {
                out.put(Bot.CLAUDE, claude.models());
            } else if (p.bot() == Bot.LOCAL) {
                ComputerPlayer c = players.visible(p.named());
                AI of = c == null ? null : ais.findAllForUser().stream().filter(a -> a.getUuid().equals(c.getAi())).findFirst().orElse(null);
                if (of == null) {
                    throw new IllegalArgumentException("The AI that plays " + p.name() + " is not there for you.");
                }
                if (ai != null && !ai.getUuid().equals(of.getUuid())) {
                    throw new IllegalArgumentException(ai.getName() + " and " + of.getName() + " play here: a tournament has one local model for all its players, because swapping them takes longer than the answers.");
                }
                ai = of;
            }
        }
        if (ai != null) {
            out.put(Bot.LOCAL, new PlatformModels(inference, ai));
        }
        return out;
    }

    /** The players of models sit down with what they remember now. */
    private void sit(Job j, Map<Bot, Models> models) throws Exception {
        if (models.isEmpty()) {
            return;
        }
        List<Seated> all = new ArrayList<>();
        for (int i = 0; i < j.sheet.players().size(); i++) {
            Sheet.Player p = j.sheet.players().get(i);
            all.add(p.model() ? players.seat(p.named()) : j.seated.get(i));
        }
        j.models = models;
        j.seated = java.util.Collections.unmodifiableList(all);
    }

    /** Stops a tournament of the current user: the games being played are given up, those that are over stay. */
    public void stop(String uuid) throws Exception {
        mine(uuid);
        halt(uuid, null);
    }

    private void halt(String uuid, String problem) {
        Job j;
        Runs.Run ended = null;
        synchronized (this) {
            j = jobs.get(uuid);
            if (j == null || j.stopped) {
                return;
            }
            j.problem = problem;
            j.stopped = true;
            waiting.remove(j);
            if (j != playing) {
                jobs.remove(uuid);
                ended = j.run;
                j.run = null;
            }
        }
        if (ended != null) {
            ended.end(Runs.Outcome.STOPPED);
        }
        keep(j);
        tell();
    }

    /** Carries on a stopped tournament of the current user. */
    public void carryOn(String uuid) throws Exception {
        StoredTournament t = mine(uuid);
        if (t.getState() != State.STOPPED) {
            return;
        }
        room();
        Map<Bot, Models> models = models(t.sheet());
        Job j;
        synchronized (this) {
            j = jobs.get(uuid);
        }
        if (j == null) {
            j = new Job(t);
        }
        sit(j, models);
        j.problem = null;
        j.stopped = false;
        keep(j);
        open(j);
    }

    /** Removes a tournament of the current user with its games. */
    public void remove(String uuid) throws Exception {
        mine(uuid);
        synchronized (this) {
            Job j = jobs.get(uuid);
            if (j != null) {
                j.gone = true;
            }
        }
        halt(uuid, null);
        service.remove(uuid);
        saves.clear(uuid);
        tell();
    }

    private StoredTournament mine(String uuid) throws Exception {
        StoredTournament t = service.own(uuid);
        if (t == null) {
            throw new IllegalArgumentException("The tournament is not there any more, or it is not yours.");
        }
        return t;
    }

    /** The person takes their place in the final, after that player ({@link Event#sit}). */
    public void choose(String uuid, int after) throws Exception {
        mine(uuid);
        Job j;
        synchronized (this) {
            j = jobs.get(uuid);
        }
        if (j == null) {
            throw new IllegalArgumentException("The tournament is not running.");
        }
        j.event.sit(after);
        keep(j);
        queue(j);
        tell();
    }

    // ---- the person's game ------------------------------------------------------------------------------------------

    /** The person's place at a table of a tournament, while the game is open on a page. */
    public final class Seat {
        private final Job job;
        private final Event.Table table;
        private final LiveGame game;
        private final boolean again;
        private boolean left;

        private Seat(Job job, Event.Table table, LiveGame game, boolean again) {
            this.job = job;
            this.table = table;
            this.game = game;
            this.again = again;
        }

        public LiveGame game() {
            return game;
        }

        /** The game had begun, but can't be carried on with today's cards, so it begins again. */
        public boolean again() {
            return again;
        }

        public String tournament() {
            return job.uuid;
        }

        /** The draft whose single game it is, or null. */
        public String draft() {
            return job.sheet.single() ? job.sheet.drafted() : null;
        }

        public String name() {
            return job.sheet.single() ? job.name : job.name + ", " + (job.event.last(table.round()) ? "the final" : "round " + table.round());
        }

        public String id() {
            return Tournaments.id(job.uuid, table.round(), table.table());
        }

        public Map<Integer, String> cards() {
            return job.sheet.cards();
        }

        /** Keeps the game as it stands; tells the tournament when the person is out, or the game is over. */
        public void save() throws IOException {
            if (job.gone) {
                return;
            }
            Tournaments.this.save(job, table, game);
            if (game.over()) {
                record(job, table, game, false);
            } else if (game.out() && job.out != table.round()) {
                job.out = table.round();
                keep(job);
            }
        }

        /** The game failed: it counts as it stands. */
        public void broken() {
            record(job, table, game, true);
        }

        /** The page is left. */
        public void leave() {
            synchronized (Tournaments.this) {
                if (left) {
                    return;
                }
                left = true;
                job.pages--;
            }
            queue(job); // for the rest of the game when the person is out of it
        }
    }

    /**
     * The current user's game in a tournament of theirs, begun or as they left it.
     *
     * @throws IllegalArgumentException saying why there is none now
     */
    public Seat seat(String uuid) throws Exception {
        StoredTournament t = mine(uuid);
        Shown s = shown(t);
        Job j;
        synchronized (this) {
            j = jobs.get(uuid);
        }
        if (j == null || j.stopped) {
            throw new IllegalArgumentException(s.stage == Stage.FINISHED ? "The tournament is over." : "The tournament is stopped: carry it on first.");
        }
        if (s.yours == null) {
            throw new IllegalArgumentException(j.event.places().isEmpty() ? "You have no game to play in this tournament now." : "Choose your place in the final first.");
        }
        LiveGame game = restored(j, s.yours);
        boolean again = game == null && saves.ofTournament(id(uuid, s.yours.round(), s.yours.table())) != null;
        if (again && j.out == s.yours.round()) {
            j.out = 0;
            keep(j);
        }
        synchronized (this) {
            j.pages++;
        }
        return new Seat(j, s.yours, game == null ? begun(j, s.yours) : game, again);
    }

    // ---- the games --------------------------------------------------------------------------------------------------

    private static int human(Job j, Event.Table t) {
        return t.seats().indexOf(j.sheet.person());
    }

    private static boolean model(Job j, Event.Table t) {
        return t.seats().stream().anyMatch(p -> j.sheet.players().get(p).model());
    }

    /** The threads for a game, null when it is the person's to play. */
    private Executor where(Job j, Event.Table t) {
        boolean theirs = human(j, t) >= 0;
        synchronized (this) {
            if (theirs && (j.out != t.round() || j.pages > 0)) {
                return null;
            }
        }
        return model(j, t) ? slow : bots;
    }

    private List<Seated> seated(Job j, Event.Table t) {
        return t.seats().stream().map(j.seated::get).toList();
    }

    private LiveGame begun(Job j, Event.Table t) {
        List<Sheet.Player> at = t.seats().stream().map(j.sheet.players()::get).toList();
        return LiveGame.timed(library, j.cards.withDraft(j.sheet.draft()), at.stream().map(Sheet.Player::deck).toList(), at.stream().map(Sheet.Player::bot).toList(), human(j, t), t.seed(),
                j.models, at.stream().map(Sheet.Player::plan).toList(), seated(j, t), j.login, j.sheet.plan().turns(at.size()), j.sheet.recursions());
    }

    /** The game as it was saved, null when it wasn't or can't be carried on. */
    private LiveGame restored(Job j, Event.Table t) {
        String id = id(j.uuid, t.round(), t.table());
        SavedGame s = saves.ofTournament(id);
        try {
            return s == null ? null : LiveGame.restore(library, j.cards, s, saves.chat(id), j.models, seated(j, t), j.login);
        } catch (NoLongerReplays e) {
            log.info("The game {} begins again: {}", id, e.getMessage());
            return null;
        }
    }

    private void save(Job j, Event.Table t, LiveGame g) throws IOException {
        String title = j.sheet.single() ? j.name : j.name + ", " + (j.event.last(t.round()) ? "final" : "round " + t.round() + ", table " + t.table());
        String id = id(j.uuid, t.round(), t.table());
        saves.save(g.toSave(id, title, library.registry().version()).of(t.seats().stream().map(p -> j.sheet.players().get(p).origin()).toList()));
        saves.saveChat(id, g.chat());
    }

    private static Event.Result result(Event.Table t, LiveGame g, boolean broken) {
        return new Event.Result(t.round(), t.table(), Scores.points(g.game()), broken || g.broken() ? Event.End.BROKEN : g.game().over() ? Event.End.OVER : Event.End.TIME, g.game().turnNumber());
    }

    /** Plays a game of a round, or the rest of it. */
    private Event.Result play(Job j, Event.Table t) throws Exception {
        BooleanSupplier on = () -> {
            sign(j);
            return !closed && !j.stopped;
        };
        LiveGame g = restored(j, t);
        if (g == null && human(j, t) >= 0) { // the person was out of it, but it can't be carried on any more: they play it again
            j.out = 0;
            keep(j);
            return null;
        }
        if (g == null) {
            g = begun(j, t);
        }
        boolean model = model(j, t);
        try {
            boolean broken = false;
            try {
                g.playOn(on);
            } catch (RuntimeException e) {
                if (!on.getAsBoolean()) {
                    return null;
                }
                log.error("Table {} of round {} of the tournament {} broke off", t.table(), t.round(), j.uuid, e);
                broken = true;
            }
            boolean over = g.over() || broken;
            if (j.gone || !over && !model) {
                return null; // it is played again from the start, the same way
            }
            if (g.frame().warning() != null) {
                j.problem = "Round " + t.round() + ", table " + t.table() + ": " + g.frame().warning();
            }
            save(j, t, g);
            if (!over) {
                return null;
            }
            if (model && !broken) {
                g.remember(learning, id(j.uuid, t.round(), t.table()), j.name + ", round " + t.round(), (p, o) -> { });
                try {
                    g.learn(library);
                    saves.saveChat(id(j.uuid, t.round(), t.table()), g.chat());
                } catch (RuntimeException e) {
                    log.warn("The models drew no lessons from the game: {}", e.toString()); // the game itself is over and fine
                }
            }
            return result(t, g, broken);
        } finally {
            g.close();
        }
    }

    /** The result of a game that a page has played. */
    private void record(Job j, Event.Table t, LiveGame g, boolean broken) {
        if (j.event.played(result(t, g, broken))) {
            keep(j);
            if (j.event.over()) {
                synchronized (this) {
                    if (j == playing) {
                        return; // it ends there
                    }
                }
                finish(j);
            } else {
                queue(j);
            }
            tell();
        }
    }

    /** Every now and then: the runs of the platform show that there is life in them, and how far they are. */
    private void sign(Job j) {
        long now = System.nanoTime();
        long last = j.sign.get();
        if (now - last > SIGN_NANOS && j.sign.compareAndSet(last, now)) {
            List<Runs.Run> all;
            synchronized (this) {
                all = jobs.values().stream().map(x -> x.run).filter(java.util.Objects::nonNull).toList();
            }
            all.forEach(Runs.Run::touch);
        }
    }

    /** Keeps how far a tournament is. */
    private void keep(Job j) {
        if (j.gone) {
            return;
        }
        try {
            service.keep(j.uuid, j.event.over() ? State.FINISHED : j.stopped ? State.STOPPED : State.RUNNING, j.progress());
        } catch (Exception e) {
            throw new IllegalStateException("how far the tournament is could not be kept", e);
        }
    }

    // ---- one after the other ----------------------------------------------------------------------------------------

    private void open(Job j) {
        synchronized (this) {
            jobs.put(j.uuid, j);
        }
        queue(j);
        tell();
    }

    /** Lets a tournament wait for its turn, when there is something to play. */
    private void queue(Job j) {
        if (!j.ready()) {
            return;
        }
        synchronized (this) {
            if (closed || j == playing || waiting.contains(j)) {
                return;
            }
            waiting.add(j);
            if (j.run == null) {
                j.run = Runs.run(RUN, j::label).owner(j.user).currentPage().quiet().onStop(() -> halt(j.uuid, null)).start();
                j.run.setOnOpen(() -> UI.getCurrent().navigate("tournaments/" + j.uuid));
            }
        }
        next();
    }

    private void next() {
        Job j;
        CompletableFuture<Void> mine = new CompletableFuture<>();
        synchronized (this) {
            if (closed || playing != null || waiting.isEmpty()) {
                return;
            }
            j = waiting.removeFirst();
            playing = j;
            over = mine;
        }
        tell();
        EventRun.start(j.event, t -> where(j, t), t -> play(j, t), () -> !closed && !j.stopped, r -> {
            keep(j);
            j.run.relabel();
            tell();
        }).whenComplete((x, failure) -> {
            try {
                end(j, failure);
            } finally {
                mine.complete(null);
            }
        });
    }

    private void end(Job j, Throwable failure) {
        if (failure != null && !closed && !j.gone) {
            log.error("The tournament {} broke off", j.uuid, failure);
            halt(j.uuid, "It broke off: " + failure.getMessage());
        }
        boolean finished = j.event.over();
        Runs.Run run;
        synchronized (this) {
            playing = null;
            run = j.run;
            j.run = null;
            if (j.stopped || j.gone) {
                jobs.remove(j.uuid);
            }
        }
        if (run != null) {
            run.end(failure != null ? Runs.Outcome.FAILED : finished ? Runs.Outcome.FINISHED : j.stopped ? Runs.Outcome.STOPPED : Runs.Outcome.FINISHED);
            if (failure == null && !finished) {
                run.dismiss(); // it waits for the person, or they have stopped it: nothing to be told of
            }
        }
        if (finished && !j.gone) {
            finish(j);
        } else if (!closed) {
            queue(j); // a result or a game may have come while it was ending
        }
        next();
        tell();
    }

    /** The last game is over: the games of the user's old tournaments make room. */
    private void finish(Job j) {
        synchronized (this) {
            jobs.remove(j.uuid);
        }
        try {
            keep(j);
            for (StoredTournament old : service.old(j.user, KEPT)) {
                saves.clear(old.getUuid());
                service.keep(old.getUuid(), State.FINISHED, old.progress().withoutGames());
            }
        } catch (Exception e) {
            log.error("The end of the tournament {} could not be kept", j.uuid, e);
        }
        tell();
    }
}
