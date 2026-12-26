package com.github.enerccio.vtes.app.tables;

import com.github.enerccio.llm.commons.domain.model.impl.AI;
import com.github.enerccio.llm.commons.domain.security.model.User;
import com.github.enerccio.llm.commons.domain.service.AIService;
import com.github.enerccio.llm.commons.domain.service.InferenceServices;
import com.github.enerccio.vtes.app.cards.CustomCardImages;
import com.github.enerccio.vtes.app.cards.CustomCards;
import com.github.enerccio.vtes.app.decks.DeckShelf;
import com.github.enerccio.vtes.app.decks.Tokens;
import com.github.enerccio.vtes.app.play.ClaudeAccess;
import com.github.enerccio.vtes.app.play.LiveGame;
import com.github.enerccio.vtes.app.play.Models;
import com.github.enerccio.vtes.app.play.PlatformModels;
import com.github.enerccio.vtes.app.play.SharedGame;
import com.github.enerccio.vtes.app.play.SharedGame.Skip;
import com.github.enerccio.vtes.app.play.SharedGame.Times;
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
import com.github.enerccio.vtes.app.replay.ReplayService;
import com.github.enerccio.vtes.app.replay.SavedGame;
import com.github.enerccio.vtes.app.replay.SavedGames;
import com.github.enerccio.vtes.app.replay.TableSnapshot;
import com.github.enerccio.vtes.app.tables.StoredTable.State;
import com.github.enerccio.vtes.app.tables.TableSheet.Hand;
import com.github.enerccio.vtes.app.tables.TableSheet.Place;
import com.github.enerccio.vtes.engine.Deck;
import com.vaadin.flow.shared.Registration;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.DisposableBean;
import org.springframework.beans.factory.InitializingBean;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.TimeUnit;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

/**
 * The tables at which several people play a game together, each at a page of their own (docs/shared-table.md). The host sets one up ({@link #open}) and gives the others the link to it; they sit
 * down ({@link #join}), each chooses a deck ({@link #choose}), and the host begins ({@link #begin}). The game is held here and played by {@link SharedGame}; every answer is kept before anybody is
 * shown what came of it, so it goes on where it was after all pages or the server were closed.
 * <p>
 * Every method asks whether the current user sits at the table, and for the host's part whether they are the host. A page gets {@link At} of its user's seat and nothing of the others'.
 * <p>
 * <b>Leaving.</b> Who {@linkplain #leave leaves} the game is gone for good, and a rule bot plays on; closing the page is not leaving. When the host leaves or was deleted the next person is the
 * host. With the last person the game ends. Once it is over all who ever sat in it can replay it ({@link #game}), and nobody else.
 * <p>
 * <b>Games of something else</b> (a tournament's) are {@linkplain #hold held} the same way, without a link. What they belong to ({@link Owner}) has them go on and stand still; they begin without
 * those who don't come within {@link #GRACE}, and their clocks run whether anybody looks or not. Nobody can pause or close them, and once no person plays in one any more the rest is the owner's.
 */
public class Tables implements InitializingBean, DisposableBean {

    private static final Logger log = LoggerFactory.getLogger(Tables.class);

    static final String GONE = "The table is not there any more, or you don\u2019t sit at it.";
    static final String NO_LINK = "The link is not good any more: it was withdrawn, or the game has begun.";
    static final String HOSTS = "Only the host of the table can do that.";
    static final String BEGUN = "The game has begun.";
    /** How long somebody the host has warned has to answer before a bot takes their seat. */
    static final long WARNED = TimeUnit.MINUTES.toMillis(2);
    /** How long the game of something else waits for its people to open it, before it begins without them. */
    static final long GRACE = TimeUnit.MINUTES.toMillis(5);
    static final String OWNED = "This game belongs to a tournament: it can\u2019t be paused, ended or removed by itself.";
    /** The most tables of a host that are not over. */
    static final int MOST_OPEN = 10;
    public static final int LEAST = 2;
    public static final int MOST = 5;
    private static final int LINES = 100;
    private static final int LINE = 300;
    /** A table no page has open is forgotten here after a while; it is read again when somebody asks for it. */
    private static final long IDLE_NANOS = TimeUnit.MINUTES.toNanos(10);

    /** Can be shorter in tests. */
    long warned = WARNED;
    long grace = GRACE;
    /** Where the games are played; another one in tests. */
    Supplier<SharedGame.Stage> stages = SharedGame.Stage::real;

    /**
     * A seat of a new table: the user's, for another person, or a computer player's.
     *
     * @param named the uuid of a computer player, or null
     * @param deck  the id of a deck the host may use, null while a person has not chosen
     */
    public record Entry(boolean you, boolean person, Bot bot, String named, String deck) {
        public static Entry mine(String deck) {
            return new Entry(true, true, null, null, deck);
        }

        public static Entry free() {
            return new Entry(false, true, null, null, null);
        }

        public static Entry bot(Bot bot, String deck) {
            return new Entry(false, false, bot, null, deck);
        }

        public static Entry named(String player, String deck) {
            return new Entry(false, false, null, player, deck);
        }
    }

    /** @param drawn the order of the seats is drawn when the game begins, else it is that of {@code seats} */
    public record Request(String name, List<Entry> seats, boolean drawn, boolean effects, Times times) {
    }

    /**
     * A seat before the game begins.
     *
     * @param name   who sits there, null for nobody yet
     * @param user   for the host to take them off; null for a computer player
     * @param chosen there is a deck for it
     * @param deck   its name, when it is the user's to know: their own, and for the host those of the computer players
     */
    public record Chair(String name, boolean person, Long user, boolean you, boolean host, boolean chosen, String deck) {
    }

    /**
     * A table before its game begins.
     *
     * @param host  the login of the host
     * @param yours the current user is it
     * @param sits  the current user has a seat
     * @param token of the link, for the host alone; null when there is none
     */
    public record Gathering(String uuid, String name, String host, boolean yours, boolean sits, List<Chair> chairs, boolean drawn, boolean effects, Times times, String token) {
        public boolean free() {
            return chairs.stream().anyMatch(c -> c.person && c.name == null);
        }
    }

    /**
     * A person at the table.
     *
     * @param here   they have the page open
     * @param left   they have left, and a bot plays on
     * @param warned the milliseconds until a bot takes their seat, -1 when they were not warned
     */
    public record Person(int seat, String name, boolean you, boolean host, boolean here, boolean left, long warned) {
    }

    /** Something somebody said. */
    public record Line(String name, String text) {
    }

    /**
     * A game as the current user may see it.
     *
     * @param seat     theirs
     * @param view     what the game shows them, null when it can't be played (any more)
     * @param now      the time by the clock of the {@code view}
     * @param waited   the seat of the person all can see is waited for, -1 for none
     * @param drafts   the draft effects of the cards in sight, by number
     * @param pictures the addresses of the pictures of the custom cards in sight, by number
     * @param players  the names of the computer players, by seat, null for a seat without one
     * @param pausedBy who has paused it, or null
     * @param rounds   the most rounds it has, 0 for as long as it takes
     * @param result   how it ended, or null
     * @param problem  why it can't go on, or null
     * @param of       what the game belongs to ({@link TableSheet#of}), or null
     * @param stopped  what it belongs to was stopped
     * @param begins   the milliseconds until it begins without those who are not there yet, -1 when it has begun
     */
    public record At(String uuid, String name, int seat, boolean host, List<Person> people, SharedGame.View view, long now, int waited, Times times, Map<Integer, String> drafts, Map<Integer, String> pictures,
                     List<String> players, List<Line> said, String pausedBy, int rounds, String result, String problem, String of, boolean stopped, long begins) {
    }

    /** What the {@linkplain #hold held} games of a kind belong to. It is told on another thread, with nothing locked; after a restart it has to look itself ({@link #state}). */
    public interface Owner {
        /**
         * A game is over; or no person plays in it any more, then it has no result and is the owner's to finish.
         *
         * @param of as in {@link TableSheet#of}
         */
        void over(String of);

        /** Somebody has left their game for good, or was deleted. */
        void left(String of, Long user);
    }

    /**
     * A table in the list of them.
     *
     * @param host   the login of the host, null when it is the current user
     * @param people the logins of the people
     * @param sits   the current user has not left
     */
    public record Listed(StoredTable stored, String host, List<String> people, int seats, boolean sits) {
    }

    private record Warning(long ends, ScheduledFuture<?> alarm) {
    }

    private record Page(Long user, Runnable told) {
    }

    /** A table that is being looked at. All of it is used with its own lock held, but its game has a thread of its own. */
    private final class Live {
        private final String uuid;
        private String name;
        private State state;
        private Long host;
        private String token;
        private TableSheet sheet;
        private Set<Long> people;
        private String result;
        private boolean gone;
        private volatile SharedGame game;
        private LiveGame of;
        private String problem;
        private Map<Integer, Long> reserves;
        private String pausedBy;
        private final Map<Integer, Warning> warnings = new HashMap<>();
        private final List<Line> said = new ArrayList<>();
        /** Of those who sit there. */
        private final List<Page> pages = new CopyOnWriteArrayList<>();
        /** Of those who look at the link. */
        private final List<Runnable> callers = new CopyOnWriteArrayList<>();
        private volatile long used = System.nanoTime();
        /** For the game of something else: it is to go on. */
        private volatile boolean awake;
        /** All its people were there, or it waited long enough. */
        private boolean going;
        private long waits;
        private ScheduledFuture<?> late;
        /** How many answers it had when it could not go on. */
        private int failed = -1;

        private Live(StoredTable t) {
            uuid = t.getUuid();
            load(t);
        }

        private void load(StoredTable t) {
            name = t.getName();
            state = t.getState();
            host = t.getOwner().getId();
            token = t.getToken();
            sheet = t.sheet();
            people = new HashSet<>(t.people());
            result = t.getResult();
            reserves = t.reserves();
        }

        private void store(StoredTable t) {
            t.sheet(sheet);
            t.setToken(token);
            t.people(people);
            if (state == State.PLAYING) {
                t.setState(state);
            }
        }

        private void calm(int seat) {
            Warning w = warnings.remove(seat);
            if (w != null) {
                w.alarm.cancel(false);
            }
        }

        /** Not to go on, for now or for good. */
        private void still() {
            awake = false;
            going = false;
            if (late != null) {
                late.cancel(false);
                late = null;
            }
        }

        private void close() {
            warnings.keySet().stream().toList().forEach(this::calm);
            if (game != null) {
                game.close();
                game = null;
            }
        }
    }

    private final CardLibrary library;
    private final SavedGames saves;
    private final TableService service;
    private final Map<String, Live> lives = new HashMap<>();
    private final Map<String, Owner> owners = new ConcurrentHashMap<>();
    private final ScheduledExecutorService alarms = Executors.newSingleThreadScheduledExecutor(Thread.ofPlatform().daemon().name("vtes-tables").factory());

    @Autowired
    private DeckShelf shelf;

    @Autowired
    private CustomCards customs;

    @Autowired
    private CustomCardImages images;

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

    public Tables(CardLibrary library, SavedGames saves, TableService service) {
        this.library = library;
        this.saves = saves;
        this.service = service;
    }

    @Override
    public void afterPropertiesSet() throws Exception {
        Set<String> there = service.uuids();
        for (String of : saves.tables()) {
            if (!there.contains(of)) {
                saves.clear(of);
            }
        }
        alarms.scheduleWithFixedDelay(this::sweep, 1, 60, TimeUnit.SECONDS);
    }

    /** Now and then: whose user was deleted has no seat any more. */
    void sweep() {
        try {
            Set<String> all = new HashSet<>(service.orphans());
            synchronized (lives) {
                lives.values().stream().filter(l -> !l.pages.isEmpty() || l.awake).forEach(l -> all.add(l.uuid));
            }
            for (String uuid : all) {
                StoredTable t = service.any(uuid);
                if (t != null) {
                    Live l = live(t);
                    synchronized (l) {
                        settle(l);
                    }
                }
            }
        } catch (Exception e) {
            log.error("The people of the tables could not be looked through", e);
        }
    }

    @Override
    public void destroy() {
        alarms.shutdownNow();
        List<Live> all;
        synchronized (lives) {
            all = List.copyOf(lives.values());
        }
        for (Live l : all) {
            SharedGame g = l.game;
            if (g != null) {
                g.close();
            }
        }
    }

    // ---- which there are --------------------------------------------------------------------------------------------

    /** The tables the current user sits or sat at, the last one first; not those they have left whose game goes on, nor the finished ones of something else, which shows them itself. */
    public List<Listed> own() throws Exception {
        List<Listed> out = new ArrayList<>();
        for (StoredTable t : service.sitting()) {
            TableSheet s = t.sheet();
            boolean sits = s.seat(user.getId()) >= 0;
            if (t.getState() == State.OVER ? !s.held() : sits) {
                out.add(new Listed(t, t.getOwner().getId().equals(user.getId()) ? null : t.getOwner().getLogin(), s.places().stream().filter(p -> p.user() != null).map(Place::name).toList(), s.places().size(), sits));
            }
        }
        return out;
    }

    /** The finished games of the tables the current user sat at, the last one first; not those of something else. */
    public List<SavedGame> games() throws Exception {
        return service.sitting().stream().filter(t -> t.getState() == State.OVER && !t.sheet().held()).map(t -> saves.ofTournament(SavedGames.ofTable(t.getUuid()))).filter(Objects::nonNull).toList();
    }

    /**
     * The finished game of a table, for who sat there.
     *
     * @param id as {@link SavedGames#ofTable} makes it
     * @throws IllegalArgumentException when it is not for them, or not over
     */
    public SavedGame game(String id) throws Exception {
        StoredTable t = service.sitting(id.substring(0, id.indexOf('/')));
        if (t == null) {
            throw new IllegalArgumentException("The game is not there any more, or you did not play in it.");
        }
        SavedGame g = t.getState() == State.OVER ? saves.ofTournament(SavedGames.ofTable(t.getUuid())) : null;
        if (g == null || g.result() == null) {
            throw new IllegalArgumentException(t.getState() == State.OVER && g == null ? "The game was not kept." : "This game goes on. It can be replayed when it is over.");
        }
        return g;
    }

    // ---- people sit down --------------------------------------------------------------------------------------------

    /**
     * Sets up a table with the current user as its host.
     *
     * @throws IllegalArgumentException saying why it can't be played
     */
    public String open(Request r) throws Exception {
        if (service.sitting().stream().filter(t -> t.getState() != State.OVER && t.getOwner().getId().equals(user.getId()) && !t.sheet().held()).count() >= MOST_OPEN) {
            throw new IllegalArgumentException("You have " + MOST_OPEN + " tables whose games are not over: finish or close one first.");
        }
        if (r.seats.size() < LEAST || r.seats.size() > MOST) {
            throw new IllegalArgumentException("A table has " + LEAST + " to " + MOST + " seats.");
        }
        if (r.seats.stream().filter(e -> e.you).count() != 1) {
            throw new IllegalArgumentException("One of the seats is yours.");
        }
        if (r.seats.stream().filter(e -> e.person).count() < 2) {
            throw new IllegalArgumentException("Leave a seat to another person. Against computer players alone you play on the page Play.");
        }
        Times t = r.times;
        if (t.rest() < 1000 || t.rest() > 20_000 || t.decision() != 0 && (t.decision() < 10_000 || t.decision() > 600_000) || t.reserve() < 0 || t.reserve() > 7_200_000) {
            throw new IllegalArgumentException("These times can\u2019t be used.");
        }
        List<DeckOption> decks = shelf.options();
        List<Place> places = new ArrayList<>();
        Set<String> sitting = new HashSet<>();
        for (Entry e : r.seats) {
            if (e.you) {
                places.add(Place.of(user.getLogin(), user.getId(), e.deck == null ? null : Hand.of(shelf, decks, e.deck)));
            } else if (e.person) {
                places.add(Place.free());
            } else {
                ComputerPlayer p = e.named == null ? null : players.visible(e.named);
                if (e.named != null && p == null) {
                    throw new IllegalArgumentException("A computer player is not there any more, or not shared with you.");
                }
                if (p != null && !sitting.add(p.getUuid())) {
                    throw new IllegalArgumentException(p.getName() + " can sit at the table once only.");
                }
                if (p == null && (e.bot == null || e.bot.model())) {
                    throw new IllegalArgumentException("A model plays as a computer player with a name.");
                }
                if (e.deck == null) {
                    throw new IllegalArgumentException("Choose a deck for every computer player.");
                }
                places.add(new Place(p == null ? e.bot.label() : p.getName(), false, null, false, p == null ? e.bot : p.getBot(), p == null ? null : p.getUuid(), null, Hand.of(shelf, decks, e.deck)));
            }
        }
        models(places);
        TableSheet sheet = new TableSheet(places, r.drawn, r.effects, t, Set.of(), 0, null, null, 0, 0, null);
        return service.create(r.name, x -> {
            x.sheet(sheet);
            x.setToken(Tokens.make());
        }).getUuid();
    }

    private Gathering gathering(Live l) {
        Long me = user.getId();
        boolean yours = l.host.equals(me);
        List<Chair> chairs = l.sheet.places().stream().map(p -> new Chair(p.name(), p.person(), p.user(), p.user() != null && p.user().equals(me), l.host.equals(p.user()), p.deck() != null,
                p.deck() != null && (p.user() != null ? p.user().equals(me) : yours) ? p.deck().name() : null)).toList();
        return new Gathering(l.uuid, l.name, l.sheet.places().stream().filter(p -> l.host.equals(p.user())).map(Place::name).findFirst().orElse(""), yours, l.sheet.seat(me) >= 0, chairs, l.sheet.drawn(),
                l.sheet.effects(), l.sheet.times(), yours ? l.token : null);
    }

    /** A table the current user sits at, before the game begins; null when it has, or is not there. */
    public Gathering gathering(String uuid) throws Exception {
        StoredTable t = service.sitting(uuid);
        if (t == null || t.getState() != State.GATHERING) {
            return null;
        }
        Live l = live(t);
        synchronized (l) {
            settle(l);
            return l.gone || l.state != State.GATHERING || l.sheet.seat(user.getId()) < 0 ? null : gathering(l);
        }
    }

    /** The table a link leads to; null when the link is no good, or the game has begun without the current user. */
    private Live linked(String token) throws Exception {
        StoredTable t = service.linked(token);
        return t == null ? null : live(t);
    }

    /** What a link leads to; null when it is no good, or the game has begun. */
    public Gathering invited(String token) throws Exception {
        Live l = linked(token);
        if (l == null) {
            return null;
        }
        synchronized (l) {
            settle(l);
            return !l.gone && l.state == State.GATHERING && token.equals(l.token) ? gathering(l) : null;
        }
    }

    /**
     * The current user takes the first free seat; with one already they keep it.
     *
     * @return the uuid of the table
     * @throws IllegalArgumentException saying why they can't
     */
    public String join(String token) throws Exception {
        Live l = linked(token);
        if (l == null) {
            throw new IllegalArgumentException(NO_LINK);
        }
        synchronized (l) {
            if (l.gone || !token.equals(l.token) || l.state != State.GATHERING) {
                throw new IllegalArgumentException(NO_LINK);
            }
            if (l.sheet.seat(user.getId()) >= 0) {
                return l.uuid;
            }
            settle(l);
            if (l.sheet.away().contains(user.getId())) {
                throw new IllegalArgumentException("The host has given your seat away. Ask them for a new link.");
            }
            int free = l.sheet.free();
            if (free < 0) {
                throw new IllegalArgumentException("All seats are taken.");
            }
            l.sheet = l.sheet.with(free, Place.of(user.getLogin(), user.getId(), null));
            l.people.add(user.getId());
            keep(l);
            tell(l);
            return l.uuid;
        }
    }

    /** The current user sits at it; the host, when they must be. Called with its lock held. */
    private int sits(Live l, boolean host) {
        int seat = l.gone ? -1 : l.sheet.seat(user.getId());
        if (seat < 0) {
            throw new IllegalArgumentException(GONE);
        }
        if (host && !l.host.equals(user.getId())) {
            throw new IllegalArgumentException(HOSTS);
        }
        return seat;
    }

    private void waiting(Live l) {
        if (l.state != State.GATHERING) {
            throw new IllegalArgumentException(BEGUN);
        }
    }

    /** Changes a table whose game has not begun. */
    private void change(String uuid, boolean host, Consumer<Live> how) throws Exception {
        Live l = live(uuid);
        synchronized (l) {
            sits(l, host);
            waiting(l);
            how.accept(l);
            keep(l);
            tell(l);
        }
    }

    /** The current user plays that deck; the others are told only that they have chosen one. */
    public void choose(String uuid, String deck) throws Exception {
        Hand h = Hand.of(shelf, shelf.options(), deck);
        change(uuid, false, l -> {
            int seat = l.sheet.seat(user.getId());
            l.sheet = l.sheet.with(seat, l.sheet.places().get(seat).with(h));
        });
    }

    /** The host takes somebody off their seat. */
    public void takeOff(String uuid, Long who) throws Exception {
        change(uuid, true, l -> {
            int seat = l.sheet.seat(who);
            if (l.host.equals(who) || seat < 0) {
                throw new IllegalArgumentException("They don\u2019t sit there any more.");
            }
            Set<Long> away = new HashSet<>(l.sheet.away());
            away.add(who);
            l.sheet = l.sheet.with(seat, Place.free()).away(away);
            l.people.remove(who);
        });
    }

    /** The host moves a seat, by one place up or down in the order of play. */
    public void move(String uuid, int seat, int by) throws Exception {
        change(uuid, true, l -> {
            List<Place> all = new ArrayList<>(l.sheet.places());
            if (Math.abs(by) == 1 && seat >= 0 && seat < all.size() && seat + by >= 0 && seat + by < all.size()) {
                Collections.swap(all, seat, seat + by);
                l.sheet = l.sheet.with(all);
            }
        });
    }

    /** The host has the order drawn, or sets it. */
    public void drawn(String uuid, boolean on) throws Exception {
        change(uuid, true, l -> l.sheet = l.sheet.drawn(on));
    }

    /** The host withdraws the link, or makes a new one in its place; who sits stays. */
    public void link(String uuid, boolean fresh) throws Exception {
        change(uuid, true, l -> {
            l.token = fresh ? Tokens.make() : null;
            if (fresh) {
                l.sheet = l.sheet.away(Set.of());
            }
        });
    }

    /**
     * The host begins: rule bots with bundled decks get the seats that are free.
     *
     * @throws IllegalArgumentException saying why it can't be played
     */
    public void begin(String uuid) throws Exception {
        Live l = live(uuid);
        synchronized (l) {
            sits(l, true);
            waiting(l);
            settle(l);
            if (l.sheet.taken().size() < 2) {
                throw new IllegalArgumentException("Nobody else has sat down. Send them the link, or play against computer players on the page Play.");
            }
            List<String> late = l.sheet.taken().stream().map(i -> l.sheet.places().get(i)).filter(p -> p.deck() == null).map(Place::name).toList();
            if (!late.isEmpty()) {
                throw new IllegalArgumentException("No deck chosen yet: " + String.join(", ", late) + ".");
            }
            List<DeckOption> bundled = library.decks().stream().filter(DeckOption::playable).toList();
            List<Place> places = new ArrayList<>();
            for (Place p : l.sheet.places()) {
                if (p.person() && p.user() == null) {
                    DeckOption d = bundled.get(ThreadLocalRandom.current().nextInt(bundled.size()));
                    places.add(new Place(Bot.RULES.label(), false, null, false, Bot.RULES, null, null, new Hand(d.name(), d.deck().crypt(), d.deck().library(), shelf.origin(d), Map.of(), null)));
                } else {
                    places.add(p.named() == null ? p : new Place(p.name(), false, null, false, p.bot(), p.named(), players.seat(p.named()), p.deck()));
                }
            }
            if (l.sheet.drawn()) {
                Collections.shuffle(places, new java.security.SecureRandom());
            }
            AI ai = models(places);
            TableSheet was = l.sheet;
            try {
                l.sheet = planned(l.sheet.with(places)).begin(ThreadLocalRandom.current().nextLong(1, 1_000_000_000), user.getId(), ai == null ? null : ai.getId());
                l.reserves = Map.of();
                play(l, null);
            } catch (RuntimeException e) {
                l.sheet = was;
                throw e;
            }
            l.state = State.PLAYING;
            l.token = null;
            keep(l);
            go(l);
            tell(l);
        }
    }

    /** The plans the bots play their decks to, as they are now. */
    private TableSheet planned(TableSheet s) {
        GameCards cards = cards(s);
        return s.with(s.places().stream().map(p -> {
            Hand h = p.deck();
            BotPlan plan = p.person() || p.bot().model() ? null : library.botPlan(h.deck(), cards.registry());
            return p.with(new Hand(h.name(), h.crypt(), h.library(), h.origin(), h.cards(), plan));
        }).toList());
    }

    /** Checks that the current user may have the models play that sit there; returns the AI of the local ones, or null. */
    private AI models(List<Place> places) throws Exception {
        AI ai = null;
        for (Place p : places) {
            if (p.bot() == Bot.CLAUDE) {
                claude.models();
            } else if (p.bot() == Bot.LOCAL) {
                ComputerPlayer c = players.visible(p.named());
                AI of = c == null ? null : ais.findAllForUser().stream().filter(a -> a.getUuid().equals(c.getAi())).findFirst().orElse(null);
                if (of == null) {
                    throw new IllegalArgumentException("The AI that plays " + p.name() + " is not there for you.");
                }
                if (ai != null && !ai.getUuid().equals(of.getUuid())) {
                    throw new IllegalArgumentException(ai.getName() + " and " + of.getName() + " would play here: a game has one local model for all its seats.");
                }
                ai = of;
            }
        }
        return ai;
    }

    // ---- who sits there -----------------------------------------------------------------------------------------------

    /** The seats of users that were deleted are free again, or a bot's. Called with the lock held. */
    private void settle(Live l) throws Exception {
        if (l.gone) {
            return;
        }
        Set<Long> away = new HashSet<>(l.people);
        away.removeAll(service.present(away));
        if (away.isEmpty() || away.size() == l.people.size() && !l.sheet.held()) {
            return;
        }
        for (Long id : away) {
            int seat = l.sheet.seat(id);
            if (seat >= 0 && l.state != State.OVER) {
                out(l, seat);
            }
            l.people.remove(id);
        }
        moved(l);
    }

    /** Somebody gives up their seat for good: another can take it, or in the game a bot does. */
    private void out(Live l, int seat) {
        l.calm(seat);
        if (l.state == State.GATHERING) {
            l.people.remove(l.sheet.places().get(seat).user());
            l.sheet = l.sheet.with(seat, Place.free());
        } else {
            Long who = l.sheet.places().get(seat).user();
            l.sheet = l.sheet.with(seat, l.sheet.places().get(seat).gone());
            gone(l, seat);
            owner(l, o -> o.left(l.sheet.of(), who));
        }
    }

    /** Tells the game that a person has left it. */
    private static void gone(Live l, int seat) {
        SharedGame g = l.game;
        if (g != null) { // a game of something else is its owner's when the last one has gone
            g.leave(seat, Bot.RULES, l.sheet.held() ? () -> { } : () -> g.end(ReplayService.UNFINISHED + "the last person has left the table"));
        }
    }

    /** Has what the game belongs to be told something, soon. */
    private void owner(Live l, Consumer<Owner> what) {
        Owner o = l.sheet.held() ? owners.get(l.sheet.of().replaceFirst(":.*", "")) : null;
        if (o != null) {
            Thread.ofVirtual().name("vtes-table-owner").start(() -> {
                try {
                    what.accept(o);
                } catch (RuntimeException e) {
                    log.error("{} could not be told of its table", l.sheet.of(), e);
                }
            });
        }
    }

    /** Keeps who sits there now, with somebody else as the host when theirs has gone. */
    private void moved(Live l) throws Exception {
        if (l.state == State.PLAYING && l.game == null && l.sheet.taken().isEmpty()) { // nobody is left who could put it on the table again
            if (l.sheet.held()) {
                deserted(l);
            } else {
                finish(l, ReplayService.UNFINISHED + "the last person has left the table");
            }
        }
        List<Long> there = l.state == State.OVER ? List.copyOf(l.people) : l.sheet.taken().stream().map(i -> l.sheet.places().get(i).user()).toList();
        if (!there.contains(l.host) && !there.isEmpty()) {
            User next = service.user(there.getFirst());
            l.host = next.getId();
            keep(l, t -> t.setOwner(next));
        } else {
            keep(l);
        }
        tell(l);
    }

    /** The current user leaves: before the game begins their seat is free again, in the game a bot plays on for good. The host's table goes to the next person. */
    public void leave(String uuid) throws Exception {
        Live l = live(uuid);
        synchronized (l) {
            int seat = sits(l, false);
            if (l.state == State.OVER) {
                return;
            }
            if (l.state == State.GATHERING && l.sheet.taken().size() == 1) {
                service.drop(uuid);
                lost(l);
                return;
            }
            out(l, seat);
            moved(l);
        }
    }

    /**
     * The host gives up the table: before the game begins it is gone, after that the game ends where it stands.
     */
    public void close(String uuid) throws Exception {
        Live l = live(uuid);
        synchronized (l) {
            sits(l, true);
            alone(l);
            if (l.state == State.GATHERING) {
                service.drop(uuid);
                lost(l);
                tell(l);
            } else if (l.state == State.PLAYING) {
                String how = ReplayService.UNFINISHED + "the host has closed the table";
                if (l.game != null) {
                    l.game.end(how);
                } else {
                    finish(l, how);
                }
            }
        }
    }

    /** Ends a game that nobody plays now, where it was kept last. */
    private void finish(Live l, String how) throws Exception {
        SavedGame g = saves.ofTournament(SavedGames.ofTable(l.uuid));
        if (g != null) {
            saves.save(g.ended(how));
        }
        over(l, how);
    }

    /** The current user does not want to see a finished game any more; with the last one it is gone. */
    public void forget(String uuid) throws Exception {
        Live l = live(uuid);
        synchronized (l) {
            if (l.state != State.OVER || !l.people.contains(user.getId())) {
                throw new IllegalArgumentException(GONE);
            }
            alone(l);
            if (l.people.size() == 1) {
                service.drop(uuid);
                saves.clear(uuid);
                lost(l);
                return;
            }
            l.people.remove(user.getId());
            moved(l);
        }
    }

    /** It is a table by itself, not one of something else. */
    private static void alone(Live l) {
        if (l.sheet.held()) {
            throw new IllegalArgumentException(OWNED);
        }
    }

    /** The host asks somebody the table waits for to go on. When they don't within the time a bot takes their seat for good. */
    public void warn(String uuid, int seat) throws Exception {
        Live l = live(uuid);
        synchronized (l) {
            if (sits(l, true) == seat) {
                throw new IllegalArgumentException(HOSTS);
            }
            alone(l);
            if (l.game == null || l.game.waited() != seat) {
                throw new IllegalArgumentException("Nobody is waiting for them now.");
            }
            if (!l.warnings.containsKey(seat)) {
                l.warnings.put(seat, new Warning(clock() + warned, alarms.schedule(() -> late(l, seat), warned, TimeUnit.MILLISECONDS)));
                tell(l);
            }
        }
    }

    private void late(Live l, int seat) {
        try {
            synchronized (l) {
                Warning w = l.warnings.get(seat);
                if (l.gone || w == null || w.ends > clock() + 50) { // answered, perhaps warned anew
                    return;
                }
                l.calm(seat);
                if (l.game != null && l.game.waited() == seat && l.sheet.places().get(seat).taken()) {
                    out(l, seat);
                    moved(l);
                } else {
                    tell(l);
                }
            }
        } catch (Exception e) {
            log.error("A bot could not take a seat at the table {}", l.uuid, e);
        }
    }

    private void lost(Live l) {
        l.gone = true;
        l.still();
        l.close();
        synchronized (lives) {
            lives.remove(l.uuid, l);
        }
    }

    // ---- the game ---------------------------------------------------------------------------------------------------

    private static long clock() {
        return TimeUnit.NANOSECONDS.toMillis(System.nanoTime());
    }

    private Live live(String uuid) throws Exception {
        StoredTable t = service.sitting(uuid);
        if (t == null) {
            throw new IllegalArgumentException(GONE);
        }
        return live(t);
    }

    private Live live(StoredTable t) throws Exception {
        synchronized (lives) {
            long now = System.nanoTime();
            lives.values().removeIf(l -> {
                if (l.pages.isEmpty() && l.callers.isEmpty() && l.warnings.isEmpty() && !l.awake && now - l.used > IDLE_NANOS) {
                    SharedGame g = l.game;
                    if (g != null) {
                        g.close();
                    }
                    return true;
                }
                return false;
            });
            Live l = lives.get(t.getUuid());
            if (l == null) {
                StoredTable is = service.any(t.getUuid()); // as it is now that nobody else can read it here
                if (is == null) {
                    throw new IllegalArgumentException(GONE);
                }
                l = new Live(is);
                lives.put(l.uuid, l);
            }
            l.used = now;
            return l;
        }
    }

    private GameCards cards(TableSheet s) {
        Map<Integer, String> scripts = new TreeMap<>();
        s.places().stream().map(Place::deck).filter(Objects::nonNull).forEach(h -> scripts.putAll(h.cards()));
        return (scripts.isEmpty() ? GameCards.official(library.registry()) : customs.game(scripts)).withDraft(s.effects());
    }

    /** Puts the game on the table: a new one, or that of a save. It does not go on before {@link #go}. */
    private void play(Live l, SavedGame save) {
        TableSheet s = l.sheet;
        GameCards cards = cards(s);
        List<Deck> decks = new ArrayList<>();
        List<Bot> bots = new ArrayList<>();
        List<BotPlan> plans = new ArrayList<>();
        Map<Integer, String> logins = new TreeMap<>();
        for (int i = 0; i < s.places().size(); i++) {
            Place p = s.places().get(i);
            // a person's deck has their name at the table: what it is called would tell what is in it
            decks.add(new Deck(p.person() ? p.name() : p.deck().name(), p.deck().crypt(), p.deck().library()));
            bots.add(p.person() ? null : p.bot());
            plans.add(p.deck().plan());
            if (p.person()) {
                logins.put(i, p.name());
            }
        }
        List<Seated> seated = s.places().stream().map(Place::mind).toList();
        Map<Bot, Models> models = new EnumMap<>(Bot.class);
        if (bots.contains(Bot.CLAUDE)) {
            models.put(Bot.CLAUDE, claude.models(s.begun()));
        }
        if (bots.contains(Bot.LOCAL)) {
            AI ai;
            try {
                ai = ais.find(s.ai());
            } catch (Exception e) {
                throw new IllegalStateException("The AI of the local model could not be read", e);
            }
            if (ai == null || ai.isDeleted()) {
                throw new IllegalArgumentException("The AI of the local model is not there any more.");
            }
            models.put(Bot.LOCAL, new PlatformModels(inference, ai));
        }
        l.of = save == null ? LiveGame.timed(library, cards, decks, bots, logins, s.seed(), models, plans, seated, s.turns(), s.recursions())
                : LiveGame.restore(library, cards, save, logins, saves.chat(save.id()), models, seated);
    }

    /** The game is played from here on, while somebody has it open. */
    private void go(Live l) {
        LiveGame of = l.of;
        SharedGame.Stage stage = stages.get();
        SharedGame.Keeper keeper = new SharedGame.Keeper() {
            private Map<Integer, Long> kept = l.reserves;

            @Override
            public void keep(LiveGame g) throws Exception {
                saves.save(saved(l, g));
                saves.saveChat(SavedGames.ofTable(l.uuid), g.chat());
                Map<Integer, Long> now = l.game == null ? kept : l.game.reserves();
                if (!now.equals(kept) && service.keep(l.uuid, t -> t.reserves(now))) {
                    kept = now;
                }
                if (l.sheet.held() && g.deserted()) {
                    alarms.execute(() -> deserted(l, g));
                }
            }

            @Override
            public void failed(LiveGame g) {
                if (l.sheet.held()) {
                    alarms.execute(() -> failing(l, g));
                }
            }

            @Override
            public void over(LiveGame g) {
                alarms.execute(() -> ended(l, g)); // whoever holds the table's lock may wait for the game
            }
        };
        l.game = new SharedGame(of, l.sheet.times(), l.reserves, stage, keeper, seat -> tell(l, seat));
        l.game.present(goes(l));
        // who left while the game was not there to be told
        for (int seat : of.people()) {
            if (!l.sheet.places().get(seat).taken()) {
                gone(l, seat);
            }
        }
        l.game.start();
    }

    private SavedGame saved(Live l, LiveGame g) {
        return g.toSave(SavedGames.ofTable(l.uuid), l.name, library.registry().version()).of(l.sheet.places().stream().map(p -> p.deck().origin()).toList());
    }

    private void ended(Live l, LiveGame g) {
        try {
            synchronized (l) {
                if (l.state != State.PLAYING || l.gone || l.of != g) {
                    return;
                }
                over(l, g.result() == null ? "The game is over." : g.result());
            }
            g.remember(learning, SavedGames.ofTable(l.uuid), l.name, (p, o) -> { });
            Thread.ofVirtual().name("vtes-lessons").start(() -> {
                try {
                    g.learn(library);
                } catch (RuntimeException e) {
                    log.warn("The models drew no lessons from the game: {}", e.toString());
                }
            });
        } catch (Exception e) {
            log.error("The end of the game of the table {} could not be kept", l.uuid, e);
        }
    }

    private void over(Live l, String result) throws Exception {
        l.state = State.OVER;
        l.result = result;
        l.still();
        l.warnings.keySet().stream().toList().forEach(l::calm);
        keep(l, t -> t.over(result));
        tell(l);
        owner(l, o -> o.over(l.sheet.of()));
    }

    /** No person plays in a game of something else any more: the rest is its owner's. */
    private void deserted(Live l) throws Exception {
        l.close();
        over(l, "The bots play it to its end.");
    }

    private void deserted(Live l, LiveGame g) {
        try {
            synchronized (l) {
                if (l.state == State.PLAYING && !l.gone && l.of == g && l.game != null && !g.over()) {
                    deserted(l);
                }
            }
        } catch (Exception e) {
            log.error("The game of the table {} could not be given to its bots", l.uuid, e);
        }
    }

    /** The game of something else can't go on. It is tried once more from where it was kept; then it is its owner's as it stands. */
    private void failing(Live l, LiveGame g) {
        try {
            synchronized (l) {
                if (l.state != State.PLAYING || l.gone || l.of != g) {
                    return;
                }
                boolean again = l.failed != g.answers().size();
                l.failed = g.answers().size();
                l.close();
                if (again) {
                    ready(l);
                    tell(l);
                } else {
                    over(l, "The game broke off.");
                }
            }
        } catch (Exception e) {
            log.error("The game of the table {} can't go on, and its end could not be kept", l.uuid, e);
        }
    }

    /** The game of a table that is being played, from where it was kept. Called with the lock held. */
    private void ready(Live l) {
        if (l.state != State.PLAYING || l.game != null || l.gone) {
            return;
        }
        l.problem = null;
        try {
            SavedGame save = saves.ofTournament(SavedGames.ofTable(l.uuid));
            try {
                play(l, save);
            } catch (NoLongerReplays e) {
                if (!l.sheet.held()) {
                    throw e;
                }
                log.info("The game of the table {} begins again: {}", l.uuid, e.getMessage()); // what it belongs to can't do without its result
                l.reserves = Map.of();
                play(l, null);
                l.said.add(new Line("", "The game begins again: with the cards as they are now it can\u2019t be carried on."));
            }
            go(l);
        } catch (RuntimeException e) {
            log.warn("The game of the table {} can't go on: {}", l.uuid, e.toString());
            l.problem = String.valueOf(e.getMessage());
        }
    }

    /** The game as the current user may see it; null when they have no seat in it, or it has not begun. */
    public At look(String uuid) throws Exception {
        StoredTable t = service.sitting(uuid);
        if (t == null || t.getState() == State.GATHERING) {
            return null;
        }
        Live l = live(t);
        synchronized (l) {
            settle(l);
            int seat = l.gone ? -1 : l.sheet.seat(user.getId());
            if (seat < 0 && l.state != State.OVER || l.state == State.GATHERING || l.gone) {
                return null;
            }
            ready(l);
            SharedGame.View v = l.game == null || seat < 0 ? null : l.game.view(seat);
            Set<Long> here = l.pages.stream().map(Page::user).collect(Collectors.toSet());
            List<Person> people = IntStream.range(0, l.sheet.places().size()).filter(i -> l.sheet.places().get(i).person()).mapToObj(i -> {
                Place p = l.sheet.places().get(i);
                return new Person(i, p.name(), i == seat, l.host.equals(p.user()), here.contains(p.user()), p.left(), l.warnings.containsKey(i) ? Math.max(0, l.warnings.get(i).ends - clock()) : -1);
            }).toList();
            Map<Integer, String> drafts = Map.of();
            Map<Integer, String> pictures = Map.of();
            if (v != null) {
                Set<Integer> sight = sight(v.frame());
                sight.addAll(l.sheet.places().get(seat).deck().library());
                sight.addAll(l.sheet.places().get(seat).deck().crypt());
                var registry = l.of.game().registry();
                drafts = GameCards.draftTexts(registry, List.of(new Deck("", List.of(), sight.stream().filter(c -> !registry.get(c).traits().crypt()).toList())));
                Map<Integer, String> scripts = new TreeMap<>();
                l.sheet.places().forEach(p -> scripts.putAll(p.deck().cards()));
                scripts.keySet().retainAll(sight);
                pictures = scripts.isEmpty() ? Map.of() : images.played(user, scripts);
            }
            return new At(l.uuid, l.name, seat, l.host.equals(user.getId()), people, v, l.game == null ? 0 : l.game.now(), l.game == null ? -1 : l.game.waited(), l.sheet.times(), drafts, pictures,
                    l.sheet.places().stream().map(p -> p.named() == null ? null : p.name()).toList(), List.copyOf(l.said), l.pausedBy, l.sheet.turns() / l.sheet.places().size(), l.result, l.problem, l.sheet.of(),
                    l.sheet.held() && !l.awake && l.state == State.PLAYING, l.awake && !l.going ? Math.max(0, l.waits - clock()) : -1);
        }
    }

    /** The numbers of all cards somebody can see in a frame. */
    private static Set<Integer> sight(LiveGame.Frame f) {
        Set<Integer> out = f.table().cards();
        f.looks().forEach(k -> k.cards().forEach(c -> out.add(c.card())));
        f.sights().forEach(k -> k.cards().forEach(c -> out.add(c.card())));
        return out;
    }

    /** What the current user does at their seat; nothing when the game is over. */
    private void act(String uuid, BiConsumer<SharedGame, Integer> what) throws Exception {
        Live l = live(uuid);
        synchronized (l) {
            int seat = sits(l, false);
            ready(l);
            if (l.game != null && l.state == State.PLAYING) {
                if (l.warnings.containsKey(seat)) {
                    l.calm(seat);
                    tell(l);
                }
                what.accept(l.game, seat);
            }
        }
    }

    /** @param seq the number of the question, so that a late or a second click changes nothing */
    public void answer(String uuid, int seq, String option) throws Exception {
        act(uuid, (g, s) -> g.answer(s, seq, option));
    }

    public void takeBack(String uuid, int seq) throws Exception {
        act(uuid, (g, s) -> g.takeBack(s, seq));
    }

    public void goOn(String uuid) throws Exception {
        act(uuid, SharedGame::goOn);
    }

    public void hold(String uuid) throws Exception {
        act(uuid, SharedGame::hold);
    }

    public void skip(String uuid, Skip skip) throws Exception {
        act(uuid, (g, s) -> g.skip(s, skip));
    }

    /** @param card by its number: it is not to be offered in windows any more, or is again */
    public void mute(String uuid, int card, boolean on) throws Exception {
        act(uuid, (g, s) -> g.mute(s, card, on));
    }

    /** The current user is there: the host's warning is over. */
    public void here(String uuid) throws Exception {
        act(uuid, SharedGame::here);
    }

    /** Everybody who sits there can stop the clock and have it go on. */
    public void pause(String uuid, boolean on) throws Exception {
        Live l = live(uuid);
        synchronized (l) {
            sits(l, false);
            alone(l);
            if (l.game != null && l.state == State.PLAYING && on != (l.pausedBy != null)) {
                l.pausedBy = on ? user.getLogin() : null;
                l.game.pause(on);
                tell(l);
            }
        }
    }

    /** The current user says something to the others; it is not kept with the game. */
    public void say(String uuid, String text) throws Exception {
        String line = text == null ? "" : text.replaceAll("\\s+", " ").strip();
        if (line.isEmpty()) {
            return;
        }
        Live l = live(uuid);
        synchronized (l) {
            sits(l, false);
            l.said.add(new Line(user.getLogin(), line.length() > LINE ? line.substring(0, LINE) : line));
            while (l.said.size() > LINES) {
                l.said.removeFirst();
            }
            tell(l);
        }
    }

    // ---- games of something else ------------------------------------------------------------------------------------

    /** Who is told of the held games of a kind. */
    public void owned(String kind, Owner by) {
        owners.put(kind, by);
    }

    /**
     * Holds the game of something else: all its seats have somebody and their deck, its named players bring their minds. Who asks for it has seen to it that all of them may play. It begins with
     * {@link #wake}. Does nothing when that table is there already.
     *
     * @param uuid  its own, always the same for the same game
     * @param sheet with what it belongs to in {@link TableSheet#of}, "kind:id"
     * @param host  one of its people
     */
    public void hold(String uuid, String name, TableSheet sheet, Long host) throws Exception {
        if (!sheet.held() || sheet.seat(host) < 0 || sheet.places().stream().anyMatch(p -> p.deck() == null || p.named() != null && p.mind() == null)) {
            throw new IllegalArgumentException("Every seat needs somebody and their deck.");
        }
        if (service.any(uuid) != null) {
            return;
        }
        saves.clear(uuid);
        service.hold(uuid, name, host, t -> {
            t.setState(State.PLAYING);
            t.sheet(sheet);
            t.people(sheet.places().stream().map(Place::user).filter(Objects::nonNull).collect(Collectors.toSet()));
        });
    }

    /** How far a held game is, null when there is none (any more). */
    public State state(String uuid) throws Exception {
        StoredTable t = service.any(uuid);
        return t == null ? null : t.getState();
    }

    /** The people who have left a held game, by their ids. */
    public Set<Long> left(String uuid) throws Exception {
        StoredTable t = service.any(uuid);
        return t == null ? Set.of() : t.sheet().places().stream().filter(p -> p.person() && p.left()).map(Place::user).collect(Collectors.toSet());
    }

    /** A held game is to be played, whether anybody has it open or not. */
    public void wake(String uuid) throws Exception {
        StoredTable t = service.any(uuid);
        if (t == null) {
            return;
        }
        Live l = live(t);
        synchronized (l) {
            if (l.awake || l.gone || l.state != State.PLAYING) {
                return;
            }
            l.awake = true;
            l.waits = clock() + grace;
            l.late = alarms.schedule(() -> {
                synchronized (l) {
                    if (l.awake && !l.going) {
                        l.going = true;
                        present(l);
                    }
                }
            }, grace, TimeUnit.MILLISECONDS);
            settle(l);
            ready(l);
            if (l.game != null) {
                present(l);
            } else if (l.state == State.PLAYING) { // its owner can't wait for a game that nobody can put on a table
                over(l, "The game broke off.");
            }
        }
    }

    /** A held game stands still until {@link #wake}. */
    public void still(String uuid) throws Exception {
        StoredTable t = service.any(uuid);
        if (t != null) {
            Live l = live(t);
            synchronized (l) {
                l.still();
                present(l);
            }
        }
    }

    /** Somebody leaves what a held game belongs to, and so the game; nothing when they have already. */
    public void giveUp(String uuid, Long user) throws Exception {
        StoredTable t = service.any(uuid);
        if (t != null) {
            Live l = live(t);
            synchronized (l) {
                int seat = l.gone || l.state != State.PLAYING ? -1 : l.sheet.seat(user);
                if (seat >= 0) {
                    out(l, seat);
                    moved(l);
                }
            }
        }
    }

    /** Removes a held game: what it belongs to doesn't need it any more. */
    public void drop(String uuid) throws Exception {
        StoredTable t = service.any(uuid);
        if (t != null) {
            Live l = live(t);
            synchronized (l) {
                service.drop(uuid);
                lost(l);
                saves.clear(uuid);
                tell(l);
            }
        }
    }

    // ---- pages ------------------------------------------------------------------------------------------------------

    /** Has a page follow a table the current user sits at; its game goes on while there is one. {@code told} is called on any thread when they see something else. */
    public Registration follow(String uuid, Runnable told) throws Exception {
        Live l = live(uuid);
        Page page = new Page(user.getId(), told);
        synchronized (l) {
            if (l.gone || !l.people.contains(user.getId())) {
                throw new IllegalArgumentException(GONE);
            }
            l.pages.add(page);
            ready(l);
            present(l);
        }
        return Registration.once(() -> {
            synchronized (l) {
                l.pages.remove(page);
                l.used = System.nanoTime();
                present(l);
            }
        });
    }

    private void present(Live l) {
        if (l.game != null) {
            l.game.present(goes(l));
        }
        tell(l);
    }

    /** Whether its clock runs: somebody has it open; for the game of something else: from when all were there, or it waited long enough. */
    private boolean goes(Live l) {
        if (!l.sheet.held()) {
            return !l.pages.isEmpty();
        }
        if (l.awake && !l.going) {
            Set<Long> here = l.pages.stream().map(Page::user).collect(Collectors.toSet());
            Set<Long> play = l.sheet.taken().stream().filter(i -> !l.of.game().player(i).ousted()).map(i -> l.sheet.places().get(i).user()).collect(Collectors.toSet());
            l.going = here.containsAll(play);
            if (l.going && l.late != null) {
                l.late.cancel(false);
            }
        }
        return l.awake && l.going;
    }

    /** Has a page follow the table a link leads to, before the game begins; does nothing when the link is no good. */
    public Registration call(String token, Runnable told) throws Exception {
        Live l = linked(token);
        if (l == null) {
            return () -> { };
        }
        l.callers.add(told);
        return Registration.once(() -> l.callers.remove(told));
    }

    private void tell(Live l) {
        l.pages.forEach(p -> tell(p.told));
        l.callers.forEach(Tables::tell);
    }

    /** Only who sits there has something new to see. */
    private void tell(Live l, int seat) {
        Long who = l.sheet.places().get(seat).user();
        l.pages.stream().filter(p -> p.user.equals(who)).forEach(p -> tell(p.told));
    }

    private static void tell(Runnable page) {
        try {
            page.run();
        } catch (RuntimeException e) {
            log.debug("A page was not told of a table: {}", e.toString());
        }
    }

    private void keep(Live l) {
        keep(l, t -> { });
    }

    /** Before anybody is told of it. When that fails the table stands as it was kept last. */
    private void keep(Live l, Consumer<StoredTable> more) {
        boolean there;
        try {
            there = service.keep(l.uuid, t -> {
                l.store(t);
                more.accept(t);
            });
        } catch (Exception e) {
            l.close();
            try {
                l.load(service.any(l.uuid));
            } catch (Exception again) {
                log.error("The table {} could not be read again", l.uuid, again);
                lost(l);
            }
            throw new IllegalStateException("the table could not be kept", e);
        }
        if (!there) {
            lost(l);
            throw new IllegalArgumentException(GONE);
        }
    }
}
