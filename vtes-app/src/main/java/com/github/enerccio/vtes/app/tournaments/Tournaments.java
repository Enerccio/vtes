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
import com.github.enerccio.vtes.app.replay.BotPlan;
import com.github.enerccio.vtes.app.replay.CardLibrary;
import com.github.enerccio.vtes.app.replay.CardLibrary.DeckOption;
import com.github.enerccio.vtes.app.replay.GameCards;
import com.github.enerccio.vtes.app.replay.NoLongerReplays;
import com.github.enerccio.vtes.app.replay.SavedGame;
import com.github.enerccio.vtes.app.replay.SavedGames;
import com.github.enerccio.vtes.app.tables.StoredTable;
import com.github.enerccio.vtes.app.tables.TableService;
import com.github.enerccio.vtes.app.tables.TableSheet;
import com.github.enerccio.vtes.app.tables.Tables;
import com.github.enerccio.vtes.app.tournaments.StoredTournament.State;
import com.github.enerccio.vtes.app.trials.Trials;
import com.github.enerccio.vtes.bots.event.Event;
import com.github.enerccio.vtes.bots.event.EventRun;
import com.github.enerccio.vtes.bots.event.Scores;
import com.github.enerccio.vtes.bots.event.Seatings;
import com.github.enerccio.vtes.engine.Deck;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.shared.Registration;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.DisposableBean;
import org.springframework.beans.factory.InitializingBean;
import org.springframework.beans.factory.annotation.Autowired;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentSkipListSet;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executor;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.BooleanSupplier;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import java.util.stream.Stream;

/**
 * Plays the users' tournaments ({@link Event}) in the background, whether their page is open or not. One is played at a time on the server, the others wait in the order they came; its
 * games are played on the threads of the {@link Trials}, several at once, but those with a model at the table one after the other on a thread of their own. How far it is is kept
 * after each game, and every game is saved ({@link SavedGames}), so a tournament goes on after a restart of the app where it was; one with models then waits for its user, whose
 * allowance it uses.
 * <p>
 * <b>A person's game</b> is played in the play page ({@link #seat}). A tournament that only waits for it leaves its turn to the others. Once the person is out the game counts on
 * without them: on their page, or here when they leave it.
 * <p>
 * <b>Several people</b> ({@link Sheet#several}; they come together in {@link Signups}) play at tables that are {@linkplain Tables#hold held} for them, a person alone among bots too. Such a tournament
 * waits for no other one: its bots' games are played as soon as a round is seated. What is to be done next is found by {@link #advance}, from what is kept alone, so it can be asked at any time and does
 * nothing twice. A bot plays on for who {@linkplain #leave leaves}, in their game and in the rest of the tournament; when it is the host the next person becomes the host.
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
    /** What the held tables of tournaments belong to: "tournament:<uuid>/r<round>-t<table>". */
    public static final String KIND = "tournament";
    /** How long one of several people has to choose their place in the final. */
    static final long PLACING = TimeUnit.MINUTES.toMillis(2);
    static final String NOT_THERE = "The tournament is not there any more, or you don\u2019t take part in it.";

    /** Can be shorter in tests. */
    long placing = PLACING;
    /** After the start of the app, before the tables of several people are taken up again. */
    long rest = 2000;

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
        /** The person's game is to be played, and no other game of the round is left. Of several people: some play, or choose their place in the final. */
        PERSON,
        STOPPED,
        FINISHED
    }

    /**
     * A tournament to look at.
     *
     * @param mine  the user may change it
     * @param sheet for one of several people: while it goes on it doesn't say which decks the others have
     * @param yours the person's game that is to be played, null when there is none now, or it is another user's
     * @param you   the number of the current user, -1 when they don't take part; also of who has left
     * @param table the uuid of the table at which their game is played with others, null for none, or when the bots finish it
     * @param left  the milliseconds in which the {@link Event#chooser} has to choose a place, -1 for no limit
     */
    public record Shown(StoredTournament stored, boolean mine, Sheet sheet, Event event, Progress progress, Stage stage, Event.Table yours, int you, String table, long left) {

        /** The current user takes part, and a bot does not play for them. */
        public boolean plays() {
            return you >= 0 && !progress.gone().contains(you);
        }
    }

    /** Somebody has to choose a place in the final. */
    private record Placing(int player, long ends, ScheduledFuture<?> alarm) {
    }

    /** A tournament that is running, or whose last games are just being given up. */
    private final class Job {
        private final String uuid;
        private final String name;
        private volatile Long user;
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

        // ---- of several people; {@code step} is held for what changes them, and nobody is told of anything meanwhile
        private final Object step = new Object();
        /** The players for whom a bot plays. */
        private final Set<Integer> left = new ConcurrentSkipListSet<>();
        private final Set<Integer> drawn = new ConcurrentSkipListSet<>();
        /** The games that are being played here. */
        private final Set<Event.Table> given = ConcurrentHashMap.newKeySet();
        /** Those that people play at their table. */
        private final Set<Event.Table> laid = ConcurrentHashMap.newKeySet();
        /** Those that were at a table for people, which is over; and of these the ones that were played to their end there. */
        private final Set<Event.Table> taken = ConcurrentHashMap.newKeySet();
        private final Set<Event.Table> whole = ConcurrentHashMap.newKeySet();
        private volatile Placing placing;
        /** The id of the AI of its local model, or null. */
        private Long ai;
        /** For its games with models. */
        private ExecutorService own;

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
            stopped = t.getState() == State.STOPPED;
            left.addAll(p.gone());
            drawn.addAll(p.drawn());
            cards = customs.game(sheet.cards());
            seated = sheet.players().stream().map(x -> x.named() == null ? null : new Seated(x.named(), x.name(), null, null, null, 0, "")).toList();
        }

        private Progress progress() {
            return sheet.several() ? new Progress(event.results(), -1, 0, problem, false, left, event.afters(), drawn) : new Progress(event.results(), event.after(), out, problem, false);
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
    private final ScheduledExecutorService clock = Executors.newSingleThreadScheduledExecutor(Thread.ofPlatform().daemon().name("vtes-tournament-clock").factory());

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
    private Tables tables;

    @Autowired
    private TableService people;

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
        tables.owned(KIND, new Tables.Owner() {
            @Override
            public void over(String of) {
                Job j = job(of);
                if (j != null) {
                    advance(j);
                    tell();
                }
            }

            @Override
            public void left(String of, Long user) {
                Job j = job(of);
                if (j != null) {
                    leave(j, user);
                }
            }
        });
        orphans();
        for (StoredTournament t : service.running()) {
            try {
                if (models(t.sheet(), t.progress().gone())) {
                    service.keep(t.getUuid(), State.STOPPED, t.progress().stopped("The server was started again. Carry it on when its models may play."));
                } else {
                    Job j = new Job(t);
                    if (j.sheet.several()) {
                        synchronized (this) {
                            jobs.put(j.uuid, j);
                        }
                        clock.schedule(() -> sweep(j), rest, TimeUnit.MILLISECONDS);
                    } else {
                        open(j);
                    }
                }
            } catch (Exception e) {
                log.error("The tournament {} can't go on", t.getUuid(), e);
                service.keep(t.getUuid(), State.STOPPED, t.progress().stopped("It could not go on after the server was started again: " + e.getMessage()));
            }
        }
        clock.scheduleWithFixedDelay(this::sweep, 60, 60, TimeUnit.SECONDS);
    }

    private static boolean models(Sheet sheet, Set<Integer> gone) {
        return IntStream.range(0, sheet.players().size()).anyMatch(p -> sheet.players().get(p).model() && !gone.contains(p));
    }

    @Override
    public void destroy() {
        closed = true;
        clock.shutdownNow();
        CompletableFuture<Void> last;
        synchronized (this) {
            last = over;
            jobs.values().stream().map(j -> j.own).filter(Objects::nonNull).forEach(ExecutorService::shutdownNow);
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

    void tell() {
        for (Runnable l : listeners) {
            try {
                l.run();
            } catch (RuntimeException e) {
                log.debug("A page was not told of a tournament: {}", e.toString());
            }
        }
    }

    /** A tournament the current user may see, null for any other, and before it has begun. */
    public Shown look(String uuid) throws Exception {
        StoredTournament t = service.visible(uuid);
        return t == null || t.getState() == State.GATHERING ? null : shown(t);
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
        if (sheet.several()) {
            return shown(t, j, mine, sheet);
        }
        Progress p = j == null ? t.progress() : j.progress();
        Event event = j == null ? StoredTournament.event(sheet, p) : j.event;
        Event.Table yours = j == null || !mine ? null : event.open().stream().filter(x -> x.seats().contains(sheet.person())).findFirst().orElse(null);
        return new Shown(t, mine, sheet, event, p, stage, yours, mine ? sheet.person() : -1, null, -1);
    }

    private Shown shown(StoredTournament t, Job j, boolean mine, Sheet sheet) {
        Progress p = j == null ? t.progress() : j.progress();
        Event event = j == null ? StoredTournament.event(sheet, p) : j.event;
        int you = sheet.player(user.getId());
        List<Event.Table> open = event.open();
        Placing now = j == null ? null : j.placing;
        boolean over = t.getState() == State.FINISHED;
        boolean waits = event.chooser() >= 0 || open.stream().anyMatch(x -> people(sheet, p.gone(), x) && (j == null || !j.taken.contains(x)));
        Stage stage = over ? Stage.FINISHED : j == null || j.stopped ? Stage.STOPPED : waits ? Stage.PERSON : Stage.PLAYING;
        Event.Table yours = you < 0 || p.gone().contains(you) || over ? null : open.stream().filter(x -> x.seats().contains(you)).findFirst().orElse(null);
        return new Shown(t, mine, over ? sheet : sheet.masked(you), event, p, stage, yours, you, yours == null || j == null || !j.laid.contains(yours) ? null : held(t.getUuid(), yours.round(), yours.table()),
                now == null || now.player != event.chooser() ? -1 : Math.max(0, now.ends - System.currentTimeMillis()));
    }

    /** Whether people sit at that table for whom no bot plays. */
    private static boolean people(Sheet sheet, Set<Integer> gone, Event.Table t) {
        return t.seats().stream().anyMatch(p -> sheet.players().get(p).user() != null && !gone.contains(p));
    }

    /** A game of a tournament the current user may see. */
    public SavedGame game(String id) throws Exception {
        StoredTournament t = service.visible(id.substring(0, Math.max(0, id.indexOf('/'))));
        SavedGame g = t == null || t.getState() == State.GATHERING ? null : saves.ofTournament(id);
        if (g != null && t.sheet().several() && shown(t).event().results().stream().noneMatch(r -> id(t.getUuid(), r.round(), r.table()).equals(id))) {
            throw new IllegalArgumentException("This game goes on. It can be replayed when it is over.");
        }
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
        if (sheet.several() && sheet.player(user.getId()) < 0) {
            throw new IllegalArgumentException("You don\u2019t take part in it.");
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
        AI[] ai = new AI[1];
        Map<Bot, Models> models = models(sheet, Set.of(), ai);
        StoredTournament t = service.visible(service.create(name, sheet).getUuid());
        begin(t, models, ai[0]);
        return t;
    }

    private void begin(StoredTournament t, Map<Bot, Models> models, AI ai) throws Exception {
        Job j = new Job(t);
        j.ai = ai == null ? null : ai.getId();
        sit(j, models);
        open(j);
    }

    /** One of several people whose people have come together begins; the current user is its host. */
    void gathered(String uuid, Sheet sheet) throws Exception {
        room();
        AI[] ai = new AI[1];
        Map<Bot, Models> models = models(sheet, Set.of(), ai);
        service.change(uuid, t -> {
            t.setState(State.RUNNING);
            t.setToken(null);
            t.sheet(sheet);
        });
        begin(service.visible(uuid), models, ai[0]);
    }

    void room() {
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

    /**
     * Asks for the models of the current user that the players need.
     *
     * @param gone  the players that need none any more
     * @param local gets the AI of the local model
     */
    Map<Bot, Models> models(Sheet sheet, Set<Integer> gone, AI[] local) throws Exception {
        Map<Bot, Models> out = new EnumMap<>(Bot.class);
        AI ai = null;
        for (int i = 0; i < sheet.players().size(); i++) {
            Sheet.Player p = sheet.players().get(i);
            if (gone.contains(i)) {
                continue;
            }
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
        local[0] = ai;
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
            all.add(p.model() && !j.left.contains(i) ? players.seat(p.named()) : j.seated.get(i));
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
        if (j.sheet.several()) {
            synchronized (j.step) {
                placed(j);
                if (j.own != null) {
                    j.own.shutdown();
                }
                for (Event.Table t : j.event.open()) {
                    try {
                        tables.still(held(uuid, t.round(), t.table()));
                    } catch (Exception e) {
                        log.error("A table of the tournament {} could not be stopped", uuid, e);
                    }
                }
                keep(j);
            }
        } else {
            keep(j);
        }
        tell();
    }

    /** Carries on a stopped tournament of the current user. */
    public void carryOn(String uuid) throws Exception {
        StoredTournament t = mine(uuid);
        if (t.getState() != State.STOPPED) {
            return;
        }
        room();
        AI[] ai = new AI[1];
        Map<Bot, Models> models = models(t.sheet(), t.progress().gone(), ai);
        Job j;
        synchronized (this) {
            j = jobs.get(uuid);
        }
        if (j == null) {
            j = new Job(t);
        }
        j.ai = ai[0] == null ? null : ai[0].getId();
        sit(j, models);
        j.problem = null;
        j.stopped = false;
        keep(j);
        open(j);
    }

    /** Removes a tournament of the current user with its games, for all who take part in it. */
    public void remove(String uuid) throws Exception {
        StoredTournament t = mine(uuid);
        synchronized (this) {
            Job j = jobs.get(uuid);
            if (j != null) {
                j.gone = true;
            }
        }
        halt(uuid, null);
        service.remove(uuid);
        clear(t);
        tell();
    }

    /** Removes the games. */
    private void clear(StoredTournament t) throws Exception {
        saves.clear(t.getUuid());
        if (t.getState() != State.GATHERING && t.sheet().several()) {
            Event.Plan plan = t.sheet().plan();
            for (int r = 1; r <= plan.rounds() + 1; r++) {
                for (int n = 1; n <= Seatings.tables(plan.players()).size(); n++) {
                    tables.drop(held(t.getUuid(), r, n));
                }
            }
        }
    }

    private StoredTournament mine(String uuid) throws Exception {
        StoredTournament t = service.own(uuid);
        if (t == null) {
            throw new IllegalArgumentException("The tournament is not there any more, or it is not yours.");
        }
        return t;
    }

    /** The person takes their place in the final, after that player ({@link Event#sit}); of several the one whose turn it is. */
    public void choose(String uuid, int after) throws Exception {
        Job j;
        synchronized (this) {
            j = jobs.get(uuid);
        }
        if (j != null && j.sheet.several()) {
            int p = j.sheet.player(user.getId());
            synchronized (j.step) {
                if (p < 0 || j.stopped || j.gone || j.event.chooser() != p) {
                    throw new IllegalArgumentException("It is not for you to choose a place now.");
                }
                j.event.sit(after);
                keep(j);
            }
            advance(j);
            tell();
            return;
        }
        mine(uuid);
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
        if (t.getState() == State.GATHERING || t.sheet().several()) {
            throw new IllegalArgumentException("Your games in this tournament are played at tables with the others.");
        }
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
        return t.seats().stream().anyMatch(p -> j.sheet.players().get(p).model() && !j.left.contains(p));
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

    /** The deck as it is called at a table: that of one of several people like its player, else its name would tell what is in it. */
    private static Deck deck(Sheet.Player p) {
        return p.user() == null ? p.deck() : new Deck(p.name(), p.deck().crypt(), p.deck().library());
    }

    private LiveGame begun(Job j, Event.Table t) {
        List<Sheet.Player> at = t.seats().stream().map(j.sheet.players()::get).toList();
        if (j.sheet.several()) { // no person plays
            return LiveGame.timed(library, j.cards.withDraft(j.sheet.draft()), at.stream().map(Tournaments::deck).toList(), t.seats().stream().map(p -> bot(j, p)).toList(), Map.of(), t.seed(), j.models,
                    at.stream().map(Sheet.Player::plan).toList(), t.seats().stream().map(p -> j.left.contains(p) ? null : j.seated.get(p)).toList(), j.sheet.plan().turns(at.size()), j.sheet.recursions());
        }
        return LiveGame.timed(library, j.cards.withDraft(j.sheet.draft()), at.stream().map(Sheet.Player::deck).toList(), at.stream().map(Sheet.Player::bot).toList(), human(j, t), t.seed(),
                j.models, at.stream().map(Sheet.Player::plan).toList(), seated(j, t), j.login, j.sheet.plan().turns(at.size()), j.sheet.recursions());
    }

    /** The game as it was saved, null when it wasn't or can't be carried on. */
    private LiveGame restored(Job j, Event.Table t) {
        String id = id(j.uuid, t.round(), t.table());
        SavedGame s = saves.ofTournament(id);
        try {
            if (s != null && j.sheet.several()) {
                Map<Integer, String> names = IntStream.range(0, t.seats().size()).boxed().collect(Collectors.toMap(i -> i, i -> j.sheet.name(t.seats().get(i))));
                return LiveGame.restore(library, j.cards, s, names, saves.chat(id), j.models, seated(j, t));
            }
            return s == null ? null : LiveGame.restore(library, j.cards, s, saves.chat(id), j.models, seated(j, t), j.login);
        } catch (NoLongerReplays e) {
            log.info("The game {} begins again: {}", id, e.getMessage());
            return null;
        }
    }

    private static String title(Job j, Event.Table t) {
        return j.sheet.single() ? j.name : j.name + ", " + (j.event.last(t.round()) ? "final" : "round " + t.round() + ", table " + t.table());
    }

    private void save(Job j, Event.Table t, LiveGame g) throws IOException {
        String id = id(j.uuid, t.round(), t.table());
        saves.save(g.toSave(id, title(j, t), library.registry().version()).of(t.seats().stream().map(p -> j.sheet.players().get(p).origin()).toList()));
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
        if (j.sheet.several()) { // who left while their table was not there to be told
            for (int s : g.people()) {
                g.leave(s, Bot.RULES);
            }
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
            if (g.warning() != null) {
                j.problem = "Round " + t.round() + ", table " + t.table() + ": " + g.warning();
            }
            save(j, t, g);
            if (!over) {
                return null;
            }
            if (model && !broken && !j.whole.contains(t)) {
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

    // ---- several people ---------------------------------------------------------------------------------------------

    /** The uuid of the table at which people play a game: always the same for the same game, so that none is ever held twice. */
    static String held(String tournament, int round, int table) {
        return UUID.nameUUIDFromBytes(id(tournament, round, table).getBytes(StandardCharsets.UTF_8)).toString();
    }

    private Job job(String of) {
        String uuid = of.substring(of.indexOf(':') + 1, of.indexOf('/'));
        synchronized (this) {
            return jobs.get(uuid);
        }
    }

    /** Who plays for a player when no person does. */
    private static Bot bot(Job j, int p) {
        Sheet.Player of = j.sheet.players().get(p);
        return of.bot() == null || j.left.contains(p) ? Bot.RULES : of.bot();
    }

    /** What a table for people is made of. */
    private TableSheet sheet(Job j, Event.Table t) {
        List<TableSheet.Place> places = new ArrayList<>();
        for (int i : t.seats()) {
            Sheet.Player p = j.sheet.players().get(i);
            Deck d = deck(p);
            Set<Integer> used = new HashSet<>();
            Stream.concat(Stream.of(d), Stream.ofNullable(p.plan()).map(BotPlan::cards)).forEach(x -> {
                used.addAll(x.crypt());
                used.addAll(x.library());
            });
            Map<Integer, String> scripts = new HashMap<>(j.sheet.cards());
            scripts.keySet().retainAll(used);
            TableSheet.Hand hand = new TableSheet.Hand(d.name(), d.crypt(), d.library(), p.origin(), scripts, p.plan());
            if (p.user() != null && !j.left.contains(i)) {
                places.add(TableSheet.Place.of(p.name(), p.user(), hand));
            } else {
                boolean named = p.named() != null && !j.left.contains(i);
                places.add(new TableSheet.Place(j.sheet.name(i), false, null, false, bot(j, i), named ? p.named() : null, named ? j.seated.get(i) : null, hand));
            }
        }
        return new TableSheet(places, false, j.sheet.draft(), j.sheet.together(), Set.of(), t.seed(), j.user, j.ai, j.sheet.plan().turns(places.size()), j.sheet.recursions(),
                KIND + ":" + id(j.uuid, t.round(), t.table()));
    }

    /**
     * Sees to it that what is to be done next in a tournament of several people is being done: tables for the people's games, the bots' games, somebody's choice of a place in the final, the end. All of
     * it is found anew each time, so it makes no difference how often it is called, or what was told before the server went down.
     */
    private void advance(Job j) {
        try {
            synchronized (j.step) {
                if (closed || j.stopped || j.gone) {
                    return;
                }
                if (!j.event.over()) {
                    placing(j);
                    for (Event.Table t : j.event.open()) {
                        if (!j.given.contains(t) && !seated(j, t, held(j.uuid, t.round(), t.table()))) {
                            j.given.add(t);
                            Executor on = model(j, t) ? j.own == null ? j.own = Executors.newSingleThreadExecutor(Thread.ofVirtual().name("vtes-tournament-own-", 0).factory()) : j.own : bots;
                            on.execute(() -> playOut(j, t));
                        }
                    }
                    return;
                }
                synchronized (this) {
                    if (!jobs.remove(j.uuid, j)) {
                        return;
                    }
                }
            }
            if (j.own != null) {
                j.own.shutdown();
            }
            finish(j);
        } catch (Exception e) {
            log.error("The tournament {} could not go on", j.uuid, e);
        }
    }

    /** Whether people play that game at their table, now that this has been asked; else the game, or what is left of it, is for the bots. */
    private boolean seated(Job j, Event.Table t, String at) throws Exception {
        StoredTable.State state = tables.state(at);
        if (state == null && people(j.sheet, j.left, t)) {
            Long host = t.seats().stream().filter(p -> !j.left.contains(p)).map(p -> j.sheet.players().get(p).user()).filter(Objects::nonNull).min(Comparator.comparing(u -> !u.equals(j.user))).orElseThrow();
            tables.hold(at, title(j, t), sheet(j, t), host);
            state = StoredTable.State.PLAYING;
        }
        if (state == StoredTable.State.PLAYING) {
            for (Long who : tables.left(at)) { // it was not told before the server went down
                bots(j, who);
            }
            for (int p : t.seats()) {
                if (j.left.contains(p) && j.sheet.players().get(p).user() != null) {
                    tables.giveUp(at, j.sheet.players().get(p).user());
                }
            }
            tables.wake(at);
            j.laid.add(t);
            return true;
        }
        SavedGame g = state == null ? null : saves.ofTournament(SavedGames.ofTable(at));
        if (g != null) {
            String id = id(j.uuid, t.round(), t.table());
            saves.save(g.as(id, title(j, t)));
            saves.saveChat(id, saves.chat(g.id()));
            if (g.result() != null) {
                j.whole.add(t);
            }
        }
        j.taken.add(t);
        j.laid.remove(t);
        return false;
    }

    /** Bots play a game, or the rest of one; or it is only looked at how it ended. */
    private void playOut(Job j, Event.Table t) {
        try {
            Event.Result r = j.stopped || closed ? null : play(j, t);
            synchronized (j.step) {
                if (r == null || j.stopped || j.gone) {
                    j.given.remove(t);
                    return;
                }
                if (j.event.played(r)) {
                    keep(j);
                }
            }
            advance(j);
            tell();
        } catch (Exception e) {
            if (!closed && !j.gone) {
                log.error("The tournament {} broke off", j.uuid, e);
                halt(j.uuid, "It broke off: " + e.getMessage());
            }
        }
    }

    /** Whoever has to choose a place in the final now has a while for it, then it is drawn. */
    private void placing(Job j) {
        int p = j.event.chooser();
        Placing now = j.placing;
        if (now != null && now.player == p) {
            return;
        }
        placed(j);
        if (p >= 0) {
            j.placing = new Placing(p, System.currentTimeMillis() + placing, clock.schedule(() -> {
                synchronized (j.step) {
                    if (j.stopped || j.gone || j.event.chooser() != p) {
                        return;
                    }
                    j.drawn.add(p);
                    j.event.drawn(p);
                    keep(j);
                }
                advance(j);
                tell();
            }, placing, TimeUnit.MILLISECONDS));
        }
    }

    private static void placed(Job j) {
        if (j.placing != null) {
            j.placing.alarm.cancel(false);
            j.placing = null;
        }
    }

    /** The current user leaves a tournament of several people for good: a bot plays for them, now and in the rounds to come. They see it on. */
    public void leave(String uuid) throws Exception {
        StoredTournament t = service.visible(uuid);
        if (t == null || t.getState() == State.GATHERING || t.getState() == State.FINISHED || !t.sheet().several() || !shown(t).plays()) {
            throw new IllegalArgumentException(NOT_THERE);
        }
        Job j;
        synchronized (this) {
            j = jobs.get(uuid);
        }
        leave(j == null ? new Job(t) : j, user.getId());
    }

    /** The current user doesn't want to see a tournament any more that is over for them. */
    public void forget(String uuid) throws Exception {
        Shown s = look(uuid);
        if (s != null && s.plays() && s.stage != Stage.FINISHED) {
            throw new IllegalArgumentException("You take part in it: leave it first.");
        }
        service.forget(uuid);
        tell();
    }

    /** Somebody has left, or was deleted. */
    private void leave(Job j, Long who) {
        try {
            synchronized (j.step) {
                if (j.gone || j.event.over() || !bots(j, who)) {
                    return;
                }
                for (Event.Table t : j.event.open()) {
                    tables.giveUp(held(j.uuid, t.round(), t.table()), who);
                }
            }
            advance(j);
            tell();
        } catch (Exception e) {
            log.error("Somebody could not leave the tournament {}", j.uuid, e);
        }
    }

    /** Bots play for somebody from now on; if they were the host, the next one is, and rule bots play for the models they had. False when it was so already. */
    private boolean bots(Job j, Long who) throws Exception {
        int p = j.sheet.player(who);
        boolean fresh = p >= 0 && j.left.add(p);
        if (fresh) {
            j.event.drawn(p);
        }
        User heir = who.equals(j.user) ? heir(j.sheet.players().stream().map(Sheet.Player::user), j.left, j.sheet) : null;
        if (heir != null) {
            j.user = heir.getId();
            for (int i = 0; i < j.sheet.players().size(); i++) {
                if (j.sheet.players().get(i).model()) {
                    j.left.add(i);
                }
            }
            service.change(j.uuid, t -> t.setOwner(heir));
        }
        if (fresh || heir != null) {
            keep(j);
        }
        return fresh || heir != null;
    }

    /** The first who still takes part, or null. */
    private User heir(Stream<Long> of, Set<Integer> left, Sheet sheet) throws Exception {
        List<Long> all = of.filter(u -> u != null && (sheet == null || !left.contains(sheet.player(u)))).toList();
        Set<Long> there = people.present(all);
        Long next = all.stream().filter(there::contains).findFirst().orElse(null);
        return next == null ? null : people.user(next);
    }

    /** Those whose host was deleted get another one. */
    private void orphans() throws Exception {
        for (StoredTournament t : service.orphans()) {
            Long was = t.getOwner().getId();
            Job j;
            synchronized (this) {
                j = jobs.get(t.getUuid());
            }
            if (j != null) {
                leave(j, was);
                if (!was.equals(j.user)) {
                    continue;
                }
            } else if (t.getState() == State.STOPPED || t.getState() == State.RUNNING) {
                bots(new Job(t), was);
            }
            StoredTournament now = service.any(t.getUuid());
            if (now != null && now.getOwner().getId().equals(was)) { // nobody plays any more: who looks at it
                User heir = heir(now.people().stream(), Set.of(), null);
                if (heir != null) {
                    service.change(t.getUuid(), x -> x.setOwner(heir));
                    if (j != null) {
                        j.user = heir.getId();
                    }
                }
            }
        }
    }

    /** Now and then: bots play for users that were deleted, and nothing stands still that was not told of. */
    void sweep() {
        try {
            orphans();
        } catch (Exception e) {
            log.error("The people of the tournaments could not be looked through", e);
        }
        List<Job> all;
        synchronized (this) {
            all = jobs.values().stream().filter(j -> j.sheet.several() && !j.stopped).toList();
        }
        all.forEach(this::sweep);
    }

    private void sweep(Job j) {
        try {
            Set<Long> all = j.sheet.players().stream().map(Sheet.Player::user).filter(u -> u != null && !j.left.contains(j.sheet.player(u))).collect(Collectors.toSet());
            Set<Long> there = people.present(all);
            all.stream().filter(u -> !there.contains(u)).forEach(u -> leave(j, u));
            advance(j);
        } catch (Exception e) {
            log.error("The people of the tournament {} could not be looked through", j.uuid, e);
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
        if (j.sheet.several()) {
            advance(j);
        } else {
            queue(j);
        }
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
                clear(old);
                service.keep(old.getUuid(), State.FINISHED, old.progress().withoutGames());
            }
        } catch (Exception e) {
            log.error("The end of the tournament {} could not be kept", j.uuid, e);
        }
        tell();
    }
}
