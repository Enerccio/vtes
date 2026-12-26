package com.github.enerccio.vtes.app.drafts;

import com.github.enerccio.llm.commons.domain.security.model.User;
import com.github.enerccio.vtes.app.cards.CustomCardImages;
import com.github.enerccio.vtes.app.cards.CustomCards;
import com.github.enerccio.vtes.app.decks.Tokens;
import com.github.enerccio.vtes.app.drafts.DraftSheet.Seat;
import com.github.enerccio.vtes.app.drafts.StoredDraft.State;
import com.github.enerccio.vtes.app.play.SharedGame.Times;
import com.github.enerccio.vtes.app.players.ComputerPlayer;
import com.github.enerccio.vtes.app.players.PlayerService;
import com.github.enerccio.vtes.app.products.Products;
import com.github.enerccio.vtes.app.replay.Bot;
import com.github.enerccio.vtes.app.tournaments.Sheet;
import com.github.enerccio.vtes.app.tournaments.Signups;
import com.github.enerccio.vtes.app.tournaments.StoredTournament;
import com.github.enerccio.vtes.app.tournaments.TournamentService;
import com.github.enerccio.vtes.app.tournaments.Tournaments;
import com.github.enerccio.vtes.bots.draft.DraftBots;
import com.github.enerccio.vtes.bots.event.Event;
import com.github.enerccio.vtes.bots.event.Seatings;
import com.github.enerccio.vtes.engine.CardRegistry;
import com.github.enerccio.vtes.engine.Deck;
import com.github.enerccio.vtes.engine.draft.Draft;
import com.github.enerccio.vtes.engine.draft.LimitedRules;
import com.github.enerccio.vtes.engine.draft.Product;
import com.vaadin.flow.shared.Registration;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.DisposableBean;
import org.springframework.beans.factory.InitializingBean;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

/**
 * The drafts of the users ({@link Draft}): people and computer players pick, the computer players answer at once, and every pick is kept before it is seen, so a draft goes on where it
 * was after the browser or the server was closed. When all cards are taken the computer players have their decks, the people build theirs of the cards they took, and each person has the
 * decks play single games or tournaments ({@link Tournaments}) of their own, as often as they like, with bots on the seats of the others.
 * <p>
 * <b>Several people</b>: the host leaves seats open and gives others the link to them ({@link #gather}, {@link #join}); the boosters are opened when the host begins ({@link #begin}). All that
 * happens in a draft happens with its lock held, and is kept before any page is told. Every method asks whether the current user sits in the draft, and for the host's part whether they are
 * the host. A seat can go to a bot for good: its person gives it up, was deleted, or did not answer the host's {@linkplain #warn warning} in time. When it was the host's the next person is it.
 * <p>
 * <b>What a page is told</b> ({@link Seen}) is what the user at their seat knows: their cards, the pack in front of them, how many packs lie with whom, who is waited for. What the others took is
 * told only when the first games are over, or when the host asks for it once all decks are there ({@link #everybody}).
 * <p>
 * <b>The games</b> are those of each person against bots with the others' decks ({@link #play(String, int, int)}), and those the host begins for all to play together
 * ({@link #play(String, int, int, Times)}).
 * <p>
 * <b>The decks of several people</b> are declared {@linkplain #ready ready}. Games can be begun when all are, and from the first game until everybody's picks are shown no deck can be changed: who
 * plays sees the others' decks at the table, and could else build against them.
 * <p>
 * <b>The time for a pick</b> runs while the draft is open on anybody's page, also for those who are not there, and stands still when nobody is. When it is up the card that was chosen is taken,
 * or the one a computer player would take.
 */
public class Drafts implements InitializingBean, DisposableBean {

    private static final Logger log = LoggerFactory.getLogger(Drafts.class);

    static final String GONE = "The draft is not there any more, or you don\u2019t sit in it.";
    static final String NO_LINK = "The link is not good any more: it was withdrawn, or the draft has begun.";
    static final String FIXED = "The games have begun: the decks stay as they are until everybody\u2019s picks are shown.";
    static final String HOSTS = "Only the host of the draft can do that.";
    /** How long somebody the host has warned has for a pick, and for their deck, before a bot takes their seat. */
    static final long WARNED_PICK = TimeUnit.MINUTES.toMillis(2);
    static final long WARNED_DECK = TimeUnit.MINUTES.toMillis(10);
    /** The most drafts of a user in which cards are still being picked. */
    static final int MOST_OPEN = 10;
    public static final int MOST_BOOSTERS = 30;
    private static final int LEAST_SECONDS = 5;
    private static final int MOST_SECONDS = 600;
    /** A draft no page has open is forgotten here after a while; it is read again when it is asked for. */
    private static final long IDLE_NANOS = TimeUnit.MINUTES.toNanos(10);

    /** Can be shorter in tests. */
    long warnedPick = WARNED_PICK;
    long warnedDeck = WARNED_DECK;

    /**
     * What a new draft is; the current user takes part.
     *
     * @param product its id ({@link Products})
     * @param others  the other players
     * @param each    how many boosters each of them opens
     * @param seconds for a pick, 0 for as long as one likes
     * @param seed    the same one opens the same boosters of the same product
     */
    public record Request(String name, String product, List<Entry> others, int each, int seconds, boolean effects, long seed) {
    }

    /**
     * A computer player.
     *
     * @param bot   who plays it; for a player with a name it is not looked at
     * @param named the uuid of a computer player, or null
     */
    public record Entry(Bot bot, String named) {
    }

    /**
     * A card that was taken.
     *
     * @param booster 1 for the first
     * @param pack    what it was taken from, itself among them
     */
    public record Taken(int card, int booster, List<Integer> pack) {
    }

    /**
     * A person in a draft of several.
     *
     * @param seat   as {@link #warn} takes it
     * @param waited the others wait for them: to pick, or to be ready with their deck
     * @param ready  their deck is ready
     * @param warned the milliseconds until a bot takes their seat, -1 when they were not warned
     */
    public record Person(int seat, String name, boolean you, boolean host, boolean waited, boolean ready, long warned) {
    }

    /** Somebody who has sat down in a draft that has not begun. */
    public record Sitter(Long user, String name, boolean you, boolean host) {
    }

    /**
     * A draft of several people before it begins.
     *
     * @param opened the name of the product
     * @param host   who has made it
     * @param yours  the current user is the host
     * @param sits   the current user has a seat
     * @param places the seats for people, the host's among them
     * @param others the computer players that take part
     * @param token  of the link to it, for the host alone; null when there is none
     */
    public record Table(String uuid, String name, String opened, String host, boolean yours, boolean sits, int players, int each, int seconds, boolean effects, int places, List<Sitter> people,
                        List<String> others, String token) {
    }

    /** Another player of the user's pod. {@code packs}: how many lie in front of them. */
    public record Neighbour(String name, boolean you, int packs) {
    }

    /**
     * What the user knows of a draft.
     *
     * @param opened   the name of the product
     * @param players  how many take part
     * @param pod      who drafts with the user, in the order they sit: each passes to the next one first
     * @param booster  the one that is being drafted, 1 for the first
     * @param boosters how many each opens
     * @param left     whether it is passed to the left, to the next one in {@code pod}
     * @param pack     what the user picks from now; empty when all cards are taken
     * @param waiting  how many packs wait behind it
     * @param picks    what the user has taken, the first card first
     * @param cards    how many they will have
     * @param chosen   the card they have chosen but not taken, 0 for none
     * @param millis   the time that is left for this pick, -1 for no limit
     * @param deck     the user's deck, null while the draft goes on
     * @param problems why the deck can't be played, for people
     * @param open     everybody's picks may be looked at
     * @param played   some games were begun
     * @param people   those who draft together, in the order of their seats; empty in a draft of one person
     * @param host     the user may change and delete the draft
     * @param ready    the user's deck, as it is, was declared ready, or there is nobody to declare it to
     * @param fixed    the decks can't be changed now
     * @param pictures the addresses of the pictures of the custom cards the user has seen, by number
     * @param registry the cards, with their draft effects when these are used
     */
    public record Seen(String uuid, String name, String product, String opened, int players, List<Neighbour> pod, int booster, int boosters, boolean left, List<Integer> pack, int waiting,
                       List<Taken> picks, int cards, int chosen, long millis, int seconds, boolean effects, LimitedRules rules, Deck deck, List<String> problems, boolean open, boolean played, List<Person> people,
                       boolean host, boolean ready, boolean fixed, Map<Integer, String> pictures, CardRegistry registry) {

        public boolean over() {
            return deck != null;
        }

        /** The others who are waited for. */
        public List<String> waited() {
            return people.stream().filter(p -> p.waited && !p.you).map(Person::name).toList();
        }

        /** The ids of the cards taken. */
        public List<Integer> pool() {
            return picks.stream().map(Taken::card).toList();
        }
    }

    /** What a player drafted and built. */
    public record Player(String name, boolean you, List<Taken> picks, Deck deck) {
    }

    /**
     * What all players drafted and built, by the pods they sat in.
     *
     * @param pictures the addresses of the pictures of the custom cards, by number
     */
    public record Everybody(List<List<Player>> pods, Map<Integer, String> pictures) {
    }

    /**
     * A draft in the list of them.
     *
     * @param people how many of the players are people
     * @param host   the host's login, null when it is the current user
     */
    public record Listed(StoredDraft stored, String opened, int players, int people, String host, int picked, int cards) {
    }

    /** The time of a person's pick. */
    private static final class Clock {
        private long ends;
        private long left;
        private ScheduledFuture<?> alarm;
        private int chosen;
    }

    /** The host has asked somebody to go on. */
    private record Warning(long ends, ScheduledFuture<?> alarm) {
    }

    /** A draft that is being looked at. All of it is used with its own lock held. */
    private final class Live {
        private final String uuid;
        private String name;
        private Long host;
        private String token;
        /** Null once it has begun. */
        private DraftPlan plan;
        private DraftSheet sheet;
        private CardRegistry registry;
        private Draft draft;
        private DraftBots bots;
        private List<Deck> decks;
        private List<Deck> ready;
        private List<String> games;
        private boolean open;
        /** The sheet is to be kept too: it began, or somebody else has a seat. */
        private boolean changed;
        private boolean gone;
        private final Map<Integer, Clock> clocks = new HashMap<>();
        private final Map<Integer, Warning> warnings = new HashMap<>();
        /** Of those who sit in it. */
        private final List<Runnable> pages = new CopyOnWriteArrayList<>();
        /** Of those who look at the link to it. */
        private final List<Runnable> callers = new CopyOnWriteArrayList<>();
        private volatile long used = System.nanoTime();

        private Live(StoredDraft d) {
            uuid = d.getUuid();
            load(d);
        }

        /** As it was kept. */
        private void load(StoredDraft d) {
            name = d.getName();
            host = d.getOwner().getId();
            token = d.getToken();
            changed = false;
            if (d.getState() == State.GATHERING) {
                plan = d.plan();
            } else {
                begin(d.sheet(), d.progress());
            }
        }

        private void begin(DraftSheet of, DraftProgress p) {
            plan = null;
            sheet = of;
            registry = customs.game(of.cards()).withDraft(of.effects()).registry();
            draft = new Draft(of.boosters(), of.pods(), p.picks());
            bots = new DraftBots(registry, of.expected(), of.each(), of.seed());
            decks = new ArrayList<>(p.decks());
            ready = new ArrayList<>(p.ready());
            games = new ArrayList<>(p.games());
            open = p.open();
        }

        private void store(StoredDraft d) {
            d.setToken(token);
            d.people(people());
            if (plan != null) {
                d.plan(plan);
                return;
            }
            if (changed) {
                d.sheet(sheet);
            }
            d.setState(draft.over() ? State.DRAFTED : State.PICKING);
            if (draft.over() && d.getEnded() == null) {
                d.setEnded(new Date());
            }
            d.progress(new DraftProgress(draft.picks(), decks, ready, open, games));
        }

        private Set<Long> people() {
            return (plan != null ? plan.people() : sheet.seats()).stream().map(Seat::user).filter(Objects::nonNull).collect(Collectors.toSet());
        }

        /** The seats with people. */
        private List<Integer> persons() {
            return IntStream.range(0, sheet.seats().size()).filter(s -> !bot(s)).boxed().toList();
        }

        private boolean bot(int seat) {
            return sheet.seats().get(seat).user() == null;
        }

        /** The others wait for this person. */
        private boolean waited(int seat) {
            return !bot(seat) && (draft.over() ? sheet.shared() && ready.get(seat) == null : !draft.pack(seat).isEmpty());
        }

        private boolean ready() {
            return !sheet.shared() || persons().stream().noneMatch(s -> ready.get(s) == null);
        }

        /** Somebody may have seen the others' decks, and not everybody has. */
        private boolean fixed() {
            return sheet.shared() && !games.isEmpty() && !open;
        }

        private Clock clock(int seat) {
            return clocks.computeIfAbsent(seat, s -> {
                Clock c = new Clock();
                c.left = TimeUnit.SECONDS.toMillis(sheet.seconds());
                return c;
            });
        }

        /** The computer players pick, and build their decks when all cards are taken. */
        private void bots() {
            bots.pick(draft, this::bot);
            if (draft.over()) {
                for (int s = 0; s < sheet.seats().size(); s++) {
                    if (decks.get(s) == null) {
                        String deck = sheet.seats().get(s).name(); // at the table a seat is called by its deck
                        decks.set(s, bot(s) ? bots.deck(deck, draft.picks(s)) : new Deck(deck, List.of(), List.of()));
                    }
                }
                warnings.keySet().stream().toList().forEach(this::calm); // they were for a pick
            }
        }

        private void calm(int seat) {
            Warning w = warnings.remove(seat);
            if (w != null) {
                w.alarm.cancel(false);
            }
        }

        private void quiet() {
            clocks.values().forEach(Drafts.this::still);
            warnings.keySet().stream().toList().forEach(this::calm);
        }

        private List<List<Taken>> history() {
            return Drafts.history(sheet, draft.picks());
        }
    }

    private final DraftService service;
    private final Map<String, Live> lives = new HashMap<>();
    private final ScheduledExecutorService alarms = Executors.newSingleThreadScheduledExecutor(Thread.ofPlatform().daemon().name("vtes-draft-clock").factory());

    @Autowired
    private Products products;

    @Autowired
    private CustomCards customs;

    @Autowired
    private PlayerService players;

    @Autowired
    private Tournaments tournaments;

    @Autowired
    private TournamentService tournamentService;

    @Autowired
    private CustomCardImages images;

    @Autowired
    private User user;

    public Drafts(DraftService service) {
        this.service = service;
    }

    /** Now and then: whose user was deleted has no seat any more. */
    @Override
    public void afterPropertiesSet() {
        alarms.scheduleWithFixedDelay(this::sweep, 1, 60, TimeUnit.SECONDS);
    }

    void sweep() {
        try {
            Set<String> all = new HashSet<>(service.orphans());
            synchronized (lives) {
                lives.values().stream().filter(l -> !l.pages.isEmpty()).forEach(l -> all.add(l.uuid));
            }
            for (String uuid : all) {
                StoredDraft d = service.any(uuid);
                if (d != null) {
                    Live l = live(d);
                    synchronized (l) {
                        settle(l);
                    }
                }
            }
        } catch (Exception e) {
            log.error("The people of the drafts could not be looked through", e);
        }
    }

    @Override
    public void destroy() {
        alarms.shutdownNow();
        try {
            alarms.awaitTermination(5, TimeUnit.SECONDS); // a pick that is being kept, before the database goes
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    /** The numbers of players a draft can have. */
    public static List<Integer> players() {
        return IntStream.rangeClosed(DraftBots.LEAST, Seatings.MOST).filter(n -> n == DraftBots.LEAST || Seatings.players(n) == n).boxed().toList();
    }

    // ---- which there are --------------------------------------------------------------------------------------------

    /** The drafts the current user sits in, the last one first. */
    public List<Listed> own() throws Exception {
        List<Listed> out = new ArrayList<>();
        for (StoredDraft d : service.sitting()) {
            String host = d.getOwner().getId().equals(user.getId()) ? null : d.getOwner().getLogin();
            if (d.getState() == State.GATHERING) {
                DraftPlan p = d.plan();
                out.add(new Listed(d, p.opened(), p.players(), p.people().size(), host, 0, 0));
            } else {
                DraftSheet s = d.sheet();
                out.add(new Listed(d, s.opened(), s.seats().size(), d.people().size(), host, d.progress().picks().get(s.seat(user.getId())).size(), s.each()));
            }
        }
        return out;
    }

    /**
     * Begins a draft for the current user, with a product they can open.
     *
     * @throws IllegalArgumentException saying why it can't be drafted
     */
    public StoredDraft start(Request r) throws Exception {
        room();
        DraftSheet sheet = sheet(r, List.of(new Seat(user.getLogin(), user.getId(), null, null)), false);
        return service.create(r.name, d -> {
            d.sheet(sheet);
            d.progress(DraftProgress.none(sheet.seats().size()));
        });
    }

    private void room() throws Exception {
        if (service.sitting().stream().filter(d -> d.getState() != State.DRAFTED && d.getOwner().getId().equals(user.getId())).count() >= MOST_OPEN) {
            throw new IllegalArgumentException("You have " + MOST_OPEN + " drafts that are not over: finish or delete one first.");
        }
    }

    /** What is to be opened, when the current user may and there is enough of it. */
    private Products.Shown opened(Request r, int players) throws Exception {
        if (!players().contains(players)) {
            throw new IllegalArgumentException(players + " players can\u2019t be seated at tables of five and four.");
        }
        if (r.each < 1 || r.each > MOST_BOOSTERS) {
            throw new IllegalArgumentException("Each player opens 1 to " + MOST_BOOSTERS + " boosters.");
        }
        if (r.seconds != 0 && (r.seconds < LEAST_SECONDS || r.seconds > MOST_SECONDS)) {
            throw new IllegalArgumentException("A pick has " + LEAST_SECONDS + " to " + MOST_SECONDS + " seconds.");
        }
        Products.Shown of = products.find(r.product);
        if (of == null) {
            throw new IllegalArgumentException("The product is not there any more, or it isn\u2019t shared with you.");
        }
        List<String> problems = of.contents().plan().problems(products.stock());
        if (!problems.isEmpty()) {
            throw new IllegalArgumentException(String.join(" ", problems));
        }
        Product product = products.product(r.product);
        if ((long) players * r.each > product.most()) {
            throw new IllegalArgumentException("There are cards for " + product.most() + " boosters; " + players + " players with " + r.each + " each need " + players * r.each + ".");
        }
        CardRegistry stock = products.stock().registry();
        Set<Integer> cards = product.expected(players * r.each).keySet();
        long crypt = cards.stream().filter(c -> stock.get(c).traits().crypt()).count();
        if (crypt == 0 || crypt == cards.size()) {
            throw new IllegalArgumentException("Nobody could build a deck: the boosters need crypt cards and library cards.");
        }
        return of;
    }

    /** The computer players, on the seats behind the people. */
    private List<Seat> computers(List<Entry> others, int people) throws Exception {
        List<Seat> out = new ArrayList<>();
        Set<String> sitting = new HashSet<>();
        for (Entry e : others) {
            ComputerPlayer p = e.named == null ? null : players.visible(e.named);
            if (e.named != null && p == null) {
                throw new IllegalArgumentException("A computer player is not there any more, or not shared with you.");
            }
            if (p != null && !sitting.add(p.getUuid())) {
                throw new IllegalArgumentException(p.getName() + " can take part once only.");
            }
            if (p == null && (e.bot == null || e.bot.model())) {
                throw new IllegalArgumentException(e.bot == null ? "Only one player can be you." : "A model takes part as a computer player with a name.");
            }
            out.add(new Seat(p == null ? e.bot.label() + " " + (people + out.size() + 1) : p.getName(), null, p == null ? e.bot : p.getBot(), p == null ? null : p.getUuid()));
        }
        return out;
    }

    /** Opens the boosters. */
    private DraftSheet sheet(Request r, List<Seat> people, boolean shared) throws Exception {
        int n = people.size() + r.others.size();
        Products.Shown of = opened(r, n);
        Product product = products.product(r.product);
        Map<Integer, Double> expected = product.expected(n * r.each);
        List<Seat> seats = new ArrayList<>(people);
        seats.addAll(computers(r.others, people.size()));
        Map<Integer, String> scripts = customs.game(user, List.of(new Deck("", List.copyOf(expected.keySet()), List.of()))).scripts();
        return new DraftSheet(of.id(), of.name(), expected, product.table(n, r.each, r.seed), DraftBots.pods(n, r.seed), seats, r.seconds, r.effects, r.seed, scripts, shared);
    }

    // ---- people sit down --------------------------------------------------------------------------------------------

    /**
     * Makes a draft of several people, whose host is the current user, with a link for the others. Its boosters are opened when it begins, from a number nobody chooses, so {@code r.seed} is
     * not looked at.
     *
     * @param r      its others are the computer players
     * @param places the seats for people, the host's among them
     * @param rest   who gets those that are still free when it begins
     * @throws IllegalArgumentException saying why it can't be drafted
     */
    public StoredDraft gather(Request r, int places, Bot rest) throws Exception {
        room();
        if (places < 2) {
            throw new IllegalArgumentException("There is no seat for another person.");
        }
        if (rest == null || rest.model()) {
            throw new IllegalArgumentException("A bot gets the seats that stay free.");
        }
        Products.Shown of = opened(r, places + r.others.size());
        DraftPlan plan = new DraftPlan(of.id(), of.name(), r.each, r.seconds, r.effects, places, List.of(new Seat(user.getLogin(), user.getId(), null, null)), computers(r.others, places), rest, Set.of());
        return service.create(r.name, d -> {
            d.setState(State.GATHERING);
            d.plan(plan);
            d.progress(DraftProgress.none(0));
            d.setToken(Tokens.make());
        });
    }

    private Table table(Live l) {
        DraftPlan p = l.plan;
        boolean yours = l.host.equals(user.getId());
        return new Table(l.uuid, l.name, p.opened(), p.people().stream().filter(s -> s.user().equals(l.host)).map(Seat::name).findFirst().orElse(""), yours, p.sits(user.getId()), p.players(),
                p.each(), p.seconds(), p.effects(), p.places(), p.people().stream().map(s -> new Sitter(s.user(), s.name(), s.user().equals(user.getId()), s.user().equals(l.host))).toList(),
                p.others().stream().map(Seat::name).toList(), yours ? l.token : null);
    }

    /** A draft the current user sits in, before it begins; null when it has, or is not there. */
    public Table table(String uuid) throws Exception {
        StoredDraft d = service.sitting(uuid);
        if (d == null) {
            return null;
        }
        Live l = live(d);
        synchronized (l) {
            settle(l);
            return l.gone || l.plan == null || !l.plan.sits(user.getId()) ? null : table(l);
        }
    }

    /** The draft a link leads to, for the current user, who need not sit in it; null when the link is no good, or the draft has begun without them. */
    private Live linked(String token) throws Exception {
        StoredDraft d = service.linked(token);
        return d == null ? null : live(d);
    }

    private static boolean linked(Live l, String token) {
        return !l.gone && l.plan != null && token.equals(l.token);
    }

    /** What a link leads to; null when it is no good, or the draft has begun. */
    public Table invited(String token) throws Exception {
        Live l = linked(token);
        if (l == null) {
            return null;
        }
        synchronized (l) {
            settle(l);
            return linked(l, token) ? table(l) : null;
        }
    }

    /**
     * The current user takes a seat; with one already they keep it.
     *
     * @return the uuid of the draft
     * @throws IllegalArgumentException saying why they can't
     */
    public String join(String token) throws Exception {
        Live l = linked(token);
        if (l == null) {
            throw new IllegalArgumentException(NO_LINK);
        }
        synchronized (l) {
            if (l.gone || !token.equals(l.token)) {
                throw new IllegalArgumentException(NO_LINK);
            }
            if (l.people().contains(user.getId())) {
                return l.uuid;
            }
            if (l.plan == null) {
                throw new IllegalArgumentException(NO_LINK);
            }
            settle(l);
            if (l.plan.away().contains(user.getId())) {
                throw new IllegalArgumentException("The host has given your seat away. Ask them for a new link.");
            }
            if (l.plan.people().size() >= l.plan.places()) {
                throw new IllegalArgumentException("All seats are taken.");
            }
            l.plan = l.plan.with(user.getLogin(), user.getId());
            keep(l);
            tell(l);
            return l.uuid;
        }
    }

    /** The current user sits in it; the host, when they must be. Called with its lock held. */
    private void sits(Live l, boolean host) {
        if (l.gone || !l.people().contains(user.getId())) {
            throw new IllegalArgumentException(GONE);
        }
        if (host && !l.host.equals(user.getId())) {
            throw new IllegalArgumentException(HOSTS);
        }
    }

    private void waiting(Live l) {
        if (l.plan == null) {
            throw new IllegalArgumentException("The draft has begun.");
        }
    }

    /** The current user leaves their seat before the draft begins; not the host, who can delete it. */
    public void leave(String uuid) throws Exception {
        Live l = live(uuid);
        synchronized (l) {
            sits(l, false);
            waiting(l);
            if (l.host.equals(user.getId())) {
                throw new IllegalArgumentException("It is your draft: delete it instead.");
            }
            l.plan = l.plan.without(user.getId(), false);
            keep(l);
            tell(l);
        }
    }

    /** The host takes somebody off their seat before the draft begins. */
    public void takeOff(String uuid, Long who) throws Exception {
        Live l = live(uuid);
        synchronized (l) {
            sits(l, true);
            waiting(l);
            if (l.host.equals(who)) {
                throw new IllegalArgumentException("It is your draft: delete it instead.");
            }
            l.plan = l.plan.without(who, true);
            keep(l);
            tell(l);
        }
    }

    /** The host withdraws the link, or makes a new one in its place; who sits stays. */
    public void link(String uuid, boolean fresh) throws Exception {
        Live l = live(uuid);
        synchronized (l) {
            sits(l, true);
            waiting(l);
            l.token = fresh ? Tokens.make() : null;
            if (fresh) {
                l.plan = l.plan.forgiven();
            }
            keep(l);
            tell(l);
        }
    }

    /**
     * The host begins: bots get the seats that are free, and the boosters are opened.
     *
     * @throws IllegalArgumentException saying why it can't be drafted
     */
    public void begin(String uuid) throws Exception {
        Live l = live(uuid);
        synchronized (l) {
            sits(l, true);
            waiting(l);
            settle(l);
            DraftPlan p = l.plan;
            List<Entry> others = new ArrayList<>();
            p.others().forEach(s -> others.add(s.named() == null ? new Entry(s.bot(), null) : new Entry(null, s.named())));
            for (int i = p.people().size(); i < p.places(); i++) {
                others.add(new Entry(p.rest(), null));
            }
            DraftSheet sheet = sheet(new Request(l.name, p.product(), others, p.each(), p.seconds(), p.effects(), ThreadLocalRandom.current().nextLong(1, 1_000_000_000)), p.people(), p.people().size() > 1);
            l.begin(sheet, DraftProgress.none(sheet.seats().size()));
            l.changed = true;
            l.bots();
            keep(l);
            run(l);
            tell(l);
        }
    }

    // ---- who has a seat -----------------------------------------------------------------------------------------------

    /** The seats of users that were deleted are free again, or a bot's. Called with the lock held. */
    private void settle(Live l) throws Exception {
        if (l.gone || l.plan == null && !l.sheet.shared()) {
            return;
        }
        Set<Long> away = new HashSet<>(l.people());
        away.removeAll(service.present(away));
        if (away.isEmpty() || away.size() == l.people().size()) {
            return;
        }
        for (Long id : away) {
            if (l.plan != null) {
                l.plan = l.plan.without(id, false);
            } else {
                give(l, l.sheet.seat(id));
            }
        }
        moved(l);
    }

    /** A bot takes a seat for good: it picks from now on, and plays the deck that was ready, or one it builds of the cards. */
    private void give(Live l, int seat) {
        Clock c = l.clocks.remove(seat);
        if (c != null) {
            still(c);
        }
        l.calm(seat);
        String name = l.sheet.seats().get(seat).name() + " (bot)";
        l.sheet = l.sheet.with(seat, new Seat(name, null, Bot.RULES, null));
        l.changed = true;
        if (l.draft.over()) {
            Deck of = l.ready.get(seat);
            l.decks.set(seat, of == null ? l.bots.deck(name, l.draft.picks(seat)) : new Deck(name, of.crypt(), of.library()));
            l.ready.set(seat, null);
        } else {
            l.bots();
        }
    }

    /** Keeps who sits in it now, with somebody else as the host when theirs is not among them any more. */
    private void moved(Live l) throws Exception {
        List<Long> people = (l.plan != null ? l.plan.people() : l.sheet.seats()).stream().map(Seat::user).filter(Objects::nonNull).toList();
        if (!people.contains(l.host)) {
            User next = service.user(people.getFirst());
            l.host = next.getId();
            keep(l, d -> d.setOwner(next));
        } else {
            keep(l);
        }
        if (l.plan == null) {
            run(l);
        }
        tell(l);
    }

    /** The current user gives their seat to a bot, for good. They don't see the draft any more; the games they have begun stay theirs. */
    public void giveUp(String uuid) throws Exception {
        Live l = live(uuid);
        synchronized (l) {
            int seat = seat(l);
            if (l.persons().size() < 2) {
                throw new IllegalArgumentException("There is nobody else in the draft: delete it instead.");
            }
            give(l, seat);
            moved(l);
        }
    }

    /** The host asks somebody who is waited for to go on. When they don't within the time a bot takes their seat for good. */
    public void warn(String uuid, int seat) throws Exception {
        Live l = live(uuid);
        synchronized (l) {
            if (seat(l) == seat || !l.host.equals(user.getId())) {
                throw new IllegalArgumentException(HOSTS);
            }
            if (seat < 0 || seat >= l.sheet.seats().size() || !l.waited(seat)) {
                throw new IllegalArgumentException("Nobody is waiting for them now.");
            }
            if (l.warnings.containsKey(seat)) {
                return;
            }
            long in = l.draft.over() ? warnedDeck : warnedPick;
            l.warnings.put(seat, new Warning(now() + in, alarms.schedule(() -> late(l, seat), in, TimeUnit.MILLISECONDS)));
            tell(l);
        }
    }

    private void late(Live l, int seat) {
        try {
            synchronized (l) {
                Warning w = l.warnings.get(seat);
                if (l.gone || w == null || w.ends > now() + 50) { // answered, perhaps warned anew
                    return;
                }
                l.calm(seat);
                if (l.waited(seat)) {
                    give(l, seat);
                    moved(l);
                } else {
                    tell(l);
                }
            }
        } catch (Exception e) {
            log.error("A bot could not take a seat of the draft {}", l.uuid, e);
        }
    }

    /** The current user is there: the host's warning is over. */
    public void here(String uuid) throws Exception {
        Live l = live(uuid);
        synchronized (l) {
            l.calm(seat(l));
            tell(l);
        }
    }

    /** The host removes a draft with their games of it. The games that others have begun stay theirs. */
    public void remove(String uuid) throws Exception {
        Live l = live(uuid);
        synchronized (l) {
            sits(l, true);
            if (l.plan == null) {
                for (String game : l.games) {
                    if (tournamentService.own(game) != null) {
                        tournaments.remove(game);
                    }
                }
            }
            service.remove(uuid);
            lost(l);
            tell(l);
        }
    }

    /** It is not there any more. */
    private void lost(Live l) {
        l.gone = true;
        l.quiet();
        synchronized (lives) {
            lives.remove(l.uuid, l);
        }
    }

    // ---- a draft that goes on ---------------------------------------------------------------------------------------

    /** A draft the current user sits in. */
    private Live live(String uuid) throws Exception {
        StoredDraft d = service.sitting(uuid);
        if (d == null) {
            throw new IllegalArgumentException(GONE);
        }
        return live(d);
    }

    private Live live(StoredDraft d) throws Exception {
        synchronized (lives) {
            long now = System.nanoTime();
            lives.values().removeIf(l -> l.pages.isEmpty() && l.callers.isEmpty() && l.warnings.isEmpty() && now - l.used > IDLE_NANOS);
            Live l = lives.get(d.getUuid());
            if (l == null) {
                StoredDraft is = service.any(d.getUuid()); // as it is now that nobody else can read it here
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

    /** Where the current user sits in a draft that has begun. Called with its lock held, as everything that asks who may. */
    private int seat(Live l) {
        sits(l, false);
        if (l.plan != null) {
            throw new IllegalArgumentException("The draft has not begun yet.");
        }
        return l.sheet.seat(user.getId());
    }

    /** What the current user knows of a draft they sit in; null when they don't, when it is not there, or has not begun. */
    public Seen look(String uuid) throws Exception {
        StoredDraft d = service.sitting(uuid);
        if (d == null) {
            return null;
        }
        Live l = live(d);
        synchronized (l) {
            settle(l);
            if (l.gone || l.plan != null || !l.people().contains(user.getId())) {
                return null;
            }
            if (IntStream.range(0, l.draft.seats()).anyMatch(s -> l.bot(s) && !l.draft.pack(s).isEmpty())) { // the draft has just begun
                l.bots();
                keep(l);
            }
            if (!l.open && over(l)) {
                l.open = true;
                keep(l);
                tell(l);
            }
            return seen(l, seat(l));
        }
    }

    private boolean over(Live l) throws Exception {
        return tournamentService.finished(l.games);
    }

    private Seen seen(Live l, int seat) throws Exception {
        Draft d = l.draft;
        Clock c = l.clock(seat);
        List<Integer> pod = l.sheet.pods().stream().filter(p -> p.contains(seat)).findFirst().orElseThrow();
        Deck deck = d.over() ? l.decks.get(seat) : null;
        long millis = l.sheet.seconds() == 0 || d.pack(seat).isEmpty() ? -1 : c.alarm == null ? c.left : Math.max(0, c.ends - now());
        List<Taken> picks = l.history().get(seat);
        List<Person> people = !l.sheet.shared() ? List.of() : l.persons().stream().map(s -> new Person(s, l.sheet.seats().get(s).name(), s == seat, l.sheet.seats().get(s).user().equals(l.host),
                l.waited(s), l.ready.get(s) != null, l.warnings.containsKey(s) ? Math.max(0, l.warnings.get(s).ends - now()) : -1)).toList();
        Set<Integer> cards = new HashSet<>(d.pack(seat));
        picks.forEach(t -> cards.addAll(t.pack()));
        return new Seen(l.uuid, l.name, l.sheet.product(), l.sheet.opened(), l.sheet.seats().size(),
                pod.stream().map(s -> new Neighbour(l.sheet.seats().get(s).name(), s == seat, d.waiting(s))).toList(), d.round(seat), d.rounds(), d.round(seat) % 2 == 1,
                List.copyOf(d.pack(seat)), Math.max(0, d.waiting(seat) - 1), picks, d.cards(seat), d.pack(seat).contains(c.chosen) ? c.chosen : 0, millis, l.sheet.seconds(),
                l.sheet.effects(), l.bots.rules(), deck, deck == null ? List.of() : problems(l, deck, d.picks(seat)), l.open, !l.games.isEmpty(), people,
                l.host.equals(user.getId()), !l.sheet.shared() || l.ready.get(seat) != null && l.ready.get(seat).equals(l.decks.get(seat)), l.fixed(), pictures(l, cards), l.registry);
    }

    /** The addresses of the pictures of the custom cards among these, as the user may see them. */
    private Map<Integer, String> pictures(Live l, Set<Integer> cards) throws Exception {
        Map<Integer, String> scripts = new LinkedHashMap<>(l.sheet.cards());
        scripts.keySet().retainAll(cards);
        return images.played(user, scripts);
    }

    /** What each seat took, and from what. */
    private static List<List<Taken>> history(DraftSheet sheet, List<List<Integer>> picks) {
        Draft d = new Draft(sheet.boosters(), sheet.pods());
        List<List<Taken>> out = new ArrayList<>();
        picks.forEach(p -> out.add(new ArrayList<>()));
        boolean more = true;
        while (more) {
            more = false;
            for (int s = 0; s < picks.size(); s++) {
                int at = out.get(s).size();
                if (at < picks.get(s).size() && !d.pack(s).isEmpty()) {
                    int card = picks.get(s).get(at);
                    out.get(s).add(new Taken(card, d.round(s), List.copyOf(d.pack(s))));
                    d.pick(s, card);
                    more = true;
                }
            }
        }
        return out;
    }

    private void keep(Live l) {
        keep(l, d -> { });
    }

    /** Before anybody is told of it. When that fails the draft stands as it was kept last. */
    private void keep(Live l, Consumer<StoredDraft> more) {
        try {
            if (service.keep(l.uuid, d -> {
                l.store(d);
                more.accept(d);
            })) {
                l.changed = false;
                return;
            }
        } catch (Exception e) {
            again(l);
            throw new IllegalStateException("how far the draft is could not be kept", e);
        }
        lost(l);
        throw new IllegalArgumentException(GONE);
    }

    private void again(Live l) {
        l.quiet();
        l.clocks.clear();
        try {
            l.load(service.any(l.uuid));
            if (l.plan == null) {
                run(l);
            }
        } catch (Exception e) {
            log.error("The draft {} could not be read again", l.uuid, e);
            lost(l);
        }
    }

    /** The current user has their eye on a card of their pack: it is taken when their time is up. 0 for none. */
    public void choose(String uuid, int card) throws Exception {
        Live l = live(uuid);
        synchronized (l) {
            l.clock(seat(l)).chosen = card;
        }
    }

    /**
     * The current user takes a card, and the computer players take theirs.
     *
     * @param number how many cards they had before, so that a click that comes twice takes one card
     */
    public Seen pick(String uuid, int number, int card) throws Exception {
        Live l = live(uuid);
        synchronized (l) {
            int seat = seat(l);
            if (l.draft.picks(seat).size() == number && l.draft.pack(seat).contains(card)) {
                l.calm(seat);
                pick(l, seat, card);
                tell(l);
            }
            return seen(l, seat);
        }
    }

    private void pick(Live l, int seat, int card) {
        Clock c = l.clock(seat);
        still(c);
        c.chosen = 0;
        c.left = TimeUnit.SECONDS.toMillis(l.sheet.seconds());
        l.draft.pick(seat, card);
        l.bots();
        keep(l);
        run(l);
    }

    // ---- the time for a pick ----------------------------------------------------------------------------------------

    private static long now() {
        return TimeUnit.NANOSECONDS.toMillis(System.nanoTime());
    }

    /** Has a page follow a draft the current user sits in; the times run while there is one. {@code told} is called on any thread when something has changed. */
    public Registration follow(String uuid, Runnable told) throws Exception {
        Live l = live(uuid);
        synchronized (l) {
            sits(l, false);
            l.pages.add(told);
            if (l.plan == null) {
                run(l);
            }
        }
        return Registration.once(() -> {
            synchronized (l) {
                l.pages.remove(told);
                if (l.pages.isEmpty()) {
                    l.clocks.values().forEach(this::still);
                }
            }
        });
    }

    /** Has a page follow the draft a link leads to, before it begins; does nothing when the link is no good. */
    public Registration call(String token, Runnable told) throws Exception {
        Live l = linked(token);
        if (l == null) {
            return () -> { };
        }
        l.callers.add(told);
        return Registration.once(() -> l.callers.remove(told));
    }

    private void tell(Live l) {
        for (List<Runnable> all : List.of(l.pages, l.callers)) {
            for (Runnable page : all) {
                try {
                    page.run();
                } catch (RuntimeException e) {
                    log.debug("A page was not told of a draft: {}", e.toString());
                }
            }
        }
    }

    /** The time runs for all people with a pack in front of them. */
    private void run(Live l) {
        l.persons().forEach(s -> run(l, s));
    }

    private void run(Live l, int seat) {
        Clock c = l.clock(seat);
        if (l.sheet.seconds() == 0 || l.pages.isEmpty() || c.alarm != null || l.draft.pack(seat).isEmpty() || alarms.isShutdown()) {
            return;
        }
        c.ends = now() + c.left;
        int number = l.draft.picks(seat).size();
        c.alarm = alarms.schedule(() -> up(l, seat, number), c.left, TimeUnit.MILLISECONDS);
    }

    private void still(Clock c) {
        if (c.alarm != null) {
            c.alarm.cancel(false);
            c.alarm = null;
            c.left = Math.max(0, c.ends - now());
        }
    }

    /** The time is up. */
    private void up(Live l, int seat, int number) {
        if (alarms.isShutdown()) {
            return;
        }
        try {
            synchronized (l) {
                Clock c = l.clock(seat);
                if (!l.gone && l.plan == null && !l.bot(seat) && !l.pages.isEmpty() && l.draft.picks(seat).size() == number && !l.draft.pack(seat).isEmpty()) {
                    pick(l, seat, l.draft.pack(seat).contains(c.chosen) ? c.chosen : l.bots.pick(l.draft, seat));
                    tell(l);
                }
            }
        } catch (RuntimeException e) {
            log.error("A card of the draft {} could not be taken when the time was up", l.uuid, e);
        }
    }

    // ---- the deck ---------------------------------------------------------------------------------------------------

    /** Why a deck of these cards can't be played, by the rules of limited play; who has too few cards of a kind plays all of them. */
    private static List<String> problems(Live l, Deck deck, List<Integer> pool) {
        LimitedRules r = l.bots.rules();
        int crypt = (int) pool.stream().filter(c -> l.registry.get(c).traits().crypt()).count();
        List<String> out = new ArrayList<>(new LimitedRules(r.boosters(), Math.min(r.crypt(), crypt), Math.min(r.library(), pool.size() - crypt), r.recursions()).check(deck, pool));
        if (crypt == 0) {
            out.add("You have no crypt card, and a deck needs one.");
        }
        return out;
    }

    private Live drafted(String uuid) throws Exception {
        Live l = live(uuid);
        synchronized (l) {
            seat(l);
            if (!l.draft.over()) {
                throw new IllegalArgumentException("Not all cards are taken yet.");
            }
        }
        return l;
    }

    /**
     * Keeps the deck of the current user as it is now, legal or not.
     *
     * @throws IllegalArgumentException when it has a card they didn't draft, or the decks can't be changed now
     */
    public Seen deck(String uuid, List<Integer> crypt, List<Integer> library) throws Exception {
        Live l = drafted(uuid);
        synchronized (l) {
            int seat = seat(l);
            if (l.fixed()) {
                throw new IllegalArgumentException(FIXED);
            }
            List<Integer> left = new ArrayList<>(l.draft.picks(seat));
            for (List<Integer> of : List.of(crypt, library)) {
                for (int card : of) {
                    if (l.registry.get(card).traits().crypt() != (of == crypt) || !left.remove((Integer) card)) {
                        throw new IllegalArgumentException("There are not so many of that card among those you drafted.");
                    }
                }
            }
            l.decks.set(seat, new Deck(l.decks.get(seat).name(), crypt, library));
            boolean was = !l.open && l.ready.set(seat, null) != null; // once all is known the others play against the last one that was ready
            keep(l);
            if (was) {
                tell(l);
            }
            return seen(l, seat);
        }
    }

    /**
     * The current user's deck is ready to be played, or is not after all.
     *
     * @throws IllegalArgumentException saying why it can't be
     */
    public Seen ready(String uuid, boolean yes) throws Exception {
        Live l = drafted(uuid);
        synchronized (l) {
            int seat = seat(l);
            if (l.sheet.shared()) {
                if (l.fixed()) {
                    throw new IllegalArgumentException(FIXED);
                }
                if (yes) {
                    ready(l, seat);
                } else if (l.open) {
                    throw new IllegalArgumentException("The others play against your deck now. Change it, and say that it is ready again.");
                }
                l.ready.set(seat, yes ? l.decks.get(seat) : null);
                l.calm(seat);
                keep(l);
                tell(l);
            }
            return seen(l, seat);
        }
    }

    /** @throws IllegalArgumentException when the deck of that seat can't be played */
    private static void ready(Live l, int seat) {
        List<String> problems = problems(l, l.decks.get(seat), l.draft.picks(seat));
        if (!problems.isEmpty()) {
            throw new IllegalArgumentException("Your deck is not ready. " + String.join(" ", problems));
        }
    }

    /** The deck a computer player would build of the current user's cards. */
    public Deck suggestion(String uuid) throws Exception {
        Live l = drafted(uuid);
        synchronized (l) {
            int seat = seat(l);
            return l.bots.deck(l.decks.get(seat).name(), l.draft.picks(seat));
        }
    }

    // ---- the games --------------------------------------------------------------------------------------------------

    /** The computer players with a name in it that are played by a model when the current user begins a game, whose games count against its user's allowance. */
    public List<String> models(String uuid) throws Exception {
        List<String> out = new ArrayList<>();
        Live l = live(uuid);
        List<Seat> seats;
        synchronized (l) {
            seat(l);
            seats = l.host.equals(user.getId()) ? l.sheet.seats() : List.of();
        }
        for (Seat s : seats) {
            ComputerPlayer p = s.named() == null ? null : players.visible(s.named());
            if (p != null && p.getBot().model()) {
                out.add(p.getName());
            }
        }
        return out;
    }

    /**
     * Has the drafters play for the current user, with rule bots on the seats of the other people. The computer players of the host with a name play only in the host's games as they are, while they
     * are there; in the others' a bot plays for them, a rule bot for a model. The games belong to who begins them.
     * <p>
     * One round at a single table is a game by itself, anything else a tournament. At the first time the tables of the first round are those they drafted at (7.5.1).
     *
     * @param limit the time limit of a game, in rounds of its table
     * @throws IllegalArgumentException saying why it can't be played
     */
    public StoredTournament play(String uuid, int rounds, int limit) throws Exception {
        return play(uuid, rounds, limit, null);
    }

    /**
     * The host has the people of the draft play with each other, each with their own deck, at tables that are held for them; the computer players play as they are. It is a game or a tournament of
     * all of them, whose host is who begins it.
     *
     * @param together the times at these tables; null for games of the current user alone, as {@link #play(String, int, int)} has them
     * @throws IllegalArgumentException saying why it can't be played
     */
    public StoredTournament play(String uuid, int rounds, int limit, Times together) throws Exception {
        Live l = drafted(uuid);
        synchronized (l) {
            int seat = seat(l);
            if (!l.sheet.shared()) {
                ready(l, seat);
            } else if (!l.ready()) {
                throw new IllegalArgumentException("The games can begin when everybody\u2019s deck is ready. Not ready yet: "
                        + l.persons().stream().filter(s -> l.ready.get(s) == null).map(s -> l.sheet.seats().get(s).name()).collect(Collectors.joining(", ")) + ".");
            }
            boolean host = l.host.equals(user.getId());
            if (together != null) {
                if (!host) {
                    throw new IllegalArgumentException(HOSTS);
                }
                if (l.persons().size() < 2) {
                    throw new IllegalArgumentException("There is nobody else in the draft to play with.");
                }
                Signups.times(together);
            }
            List<Sheet.Player> all = new ArrayList<>();
            for (int s = 0; s < l.sheet.seats().size(); s++) {
                Seat of = l.sheet.seats().get(s);
                Deck deck = l.ready.get(s) == null ? l.decks.get(s) : l.ready.get(s);
                ComputerPlayer p = of.named() == null || !host ? null : players.visible(of.named());
                Bot bot = p != null ? p.getBot() : of.user() != null ? s == seat ? null : Bot.RULES : l.sheet.shared() && of.bot().model() ? Bot.RULES : of.bot();
                String named = p != null || !l.sheet.shared() ? of.named() : null;
                all.add(together != null && of.user() != null ? new Sheet.Player(of.name(), deck, null, null, null, null, of.user()) : new Sheet.Player(of.name(), deck, null, null, bot, named));
            }
            int n = l.sheet.seats().size();
            if (rounds < 1 || rounds > Event.MOST_ROUNDS || rounds == 1 && n > Event.FINALISTS || rounds > 1 && n < Seatings.LEAST) {
                throw new IllegalArgumentException(n < Seatings.LEAST ? "Four players play a single game." : "A tournament has " + Event.LEAST_ROUNDS + " to " + Event.MOST_ROUNDS + " rounds.");
            }
            List<String> mine = new ArrayList<>();
            for (String game : l.games) { // those of the same kind
                StoredTournament t = l.sheet.shared() ? tournamentService.any(game) : null;
                if (!l.sheet.shared() || t != null && (together != null ? t.sheet().several() : t.getOwner().getId().equals(user.getId()) && !t.sheet().several())) {
                    mine.add(game);
                }
            }
            long seed = mine.isEmpty() ? l.sheet.seed() : ThreadLocalRandom.current().nextLong(1, 1_000_000_000);
            Sheet sheet = new Sheet(new Event.Plan(n, rounds, limit, seed), l.sheet.effects(), all, l.sheet.cards(), l.bots.rules().recursions(), uuid, together);
            StoredTournament t = tournaments.start(shorter(l.name) + (together != null ? sheet.single() ? ", game together " : ", tournament together " : sheet.single() ? ", game " : ", tournament ") + (mine.size() + 1), sheet);
            l.games.add(t.getUuid());
            keep(l);
            if (l.sheet.shared()) {
                tell(l);
            }
            return t;
        }
    }

    /** So that what is played has room behind it. */
    private static String shorter(String name) {
        return name.length() <= TournamentService.NAME - 25 ? name : name.substring(0, TournamentService.NAME - 25).strip();
    }

    /** What its decks have played for the current user or with them, the last one first; what was deleted is left out. */
    public List<Tournaments.Shown> games(String uuid) throws Exception {
        List<String> all;
        Live l = live(uuid);
        synchronized (l) {
            seat(l);
            all = new ArrayList<>(l.games);
        }
        Collections.reverse(all);
        List<Tournaments.Shown> out = new ArrayList<>();
        for (String game : all) {
            Tournaments.Shown s = tournaments.look(game);
            if (s != null && (s.you() >= 0 || s.mine())) {
                out.add(s);
            }
        }
        return out;
    }

    /** The host shows everybody's picks to all before the games are over, once all decks are ready. */
    public void open(String uuid) throws Exception {
        Live l = drafted(uuid);
        synchronized (l) {
            sits(l, true);
            if (!l.ready()) {
                throw new IllegalArgumentException("Everybody\u2019s picks can be shown when all decks are ready.");
            }
            l.open = true;
            keep(l);
            tell(l);
        }
    }

    /**
     * What every player took and built.
     *
     * @throws IllegalArgumentException while that is not to be known
     */
    public Everybody everybody(String uuid) throws Exception {
        Live l = drafted(uuid);
        synchronized (l) {
            if (!l.open) {
                throw new IllegalArgumentException("What the others took is shown when the first games are over.");
            }
            int seat = seat(l);
            List<List<Taken>> picks = l.history();
            Set<Integer> cards = picks.stream().flatMap(List::stream).flatMap(t -> t.pack().stream()).collect(Collectors.toSet());
            return new Everybody(l.sheet.pods().stream().map(p -> p.stream().map(s -> new Player(l.sheet.seats().get(s).name(), s == seat, picks.get(s), l.ready.get(s) == null ? l.decks.get(s) : l.ready.get(s))).toList()).toList(),
                    pictures(l, cards));
        }
    }
}
