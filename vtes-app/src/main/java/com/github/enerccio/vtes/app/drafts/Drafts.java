package com.github.enerccio.vtes.app.drafts;

import com.github.enerccio.llm.commons.domain.security.model.User;
import com.github.enerccio.vtes.app.cards.CustomCards;
import com.github.enerccio.vtes.app.drafts.DraftSheet.Seat;
import com.github.enerccio.vtes.app.drafts.StoredDraft.State;
import com.github.enerccio.vtes.app.players.ComputerPlayer;
import com.github.enerccio.vtes.app.players.PlayerService;
import com.github.enerccio.vtes.app.products.Products;
import com.github.enerccio.vtes.app.replay.Bot;
import com.github.enerccio.vtes.app.tournaments.Sheet;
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
import org.springframework.beans.factory.annotation.Autowired;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.TimeUnit;
import java.util.stream.IntStream;

/**
 * The drafts of the users with computer players ({@link Draft}): the user picks, the computer players answer at once, and every pick is kept before it is seen, so a draft goes on where it
 * was after the browser or the server was closed. When all cards are taken the computer players have their decks, the user builds theirs of the cards they took, and the decks play a single
 * game or a tournament ({@link Tournaments}), as often as the user likes.
 * <p>
 * <b>What a page is told</b> ({@link Seen}) is what the user at their seat knows: their cards, the pack in front of them, how many packs lie with whom. What the others took is told
 * only when the first games are over, or when the user asks for it once the draft is ({@link #everybody}).
 * <p>
 * <b>The time for a pick</b> runs while the draft is open on a page, and stands still when it isn't. When it is up the card that was chosen is taken, or the one a computer player would take.
 */
public class Drafts implements DisposableBean {

    private static final Logger log = LoggerFactory.getLogger(Drafts.class);

    static final String GONE = "The draft is not there any more, or it is not yours.";
    /** The most drafts of a user in which cards are still being picked. */
    static final int MOST_OPEN = 10;
    public static final int MOST_BOOSTERS = 30;
    private static final int LEAST_SECONDS = 5;
    private static final int MOST_SECONDS = 600;
    /** A draft no page has open is forgotten here after a while; it is read again when it is asked for. */
    private static final long IDLE_NANOS = TimeUnit.MINUTES.toNanos(10);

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
     * @param registry the cards, with their draft effects when these are used
     */
    public record Seen(String uuid, String name, String product, String opened, int players, List<Neighbour> pod, int booster, int boosters, boolean left, List<Integer> pack, int waiting,
                       List<Taken> picks, int cards, int chosen, long millis, int seconds, boolean effects, LimitedRules rules, Deck deck, List<String> problems, boolean open, boolean played, CardRegistry registry) {

        public boolean over() {
            return deck != null;
        }

        /** The ids of the cards taken. */
        public List<Integer> pool() {
            return picks.stream().map(Taken::card).toList();
        }
    }

    /** What a player drafted and built. */
    public record Player(String name, boolean you, List<Taken> picks, Deck deck) {
    }

    /** A draft in the list of them. */
    public record Listed(StoredDraft stored, String opened, int players, int picked, int cards) {
    }

    /** The time of a person's pick. */
    private static final class Clock {
        private int pages;
        private long ends;
        private long left;
        private ScheduledFuture<?> alarm;
        private int chosen;
    }

    /** A draft that is being looked at. All of it is used with its own lock held. */
    private final class Live {
        private final String uuid;
        private final String name;
        private final DraftSheet sheet;
        private final CardRegistry registry;
        private final Draft draft;
        private final DraftBots bots;
        private final List<Deck> decks;
        private final List<String> games;
        private boolean open;
        private final Map<Integer, Clock> clocks = new HashMap<>();
        private final List<Runnable> pages = new CopyOnWriteArrayList<>();
        private volatile long used = System.nanoTime();

        private Live(StoredDraft d) {
            uuid = d.getUuid();
            name = d.getName();
            sheet = d.sheet();
            registry = customs.game(sheet.cards()).withDraft(sheet.effects()).registry();
            DraftProgress p = d.progress();
            draft = new Draft(sheet.boosters(), sheet.pods(), p.picks());
            bots = new DraftBots(registry, sheet.expected(), sheet.each(), sheet.seed());
            decks = new ArrayList<>(p.decks());
            games = new ArrayList<>(p.games());
            open = p.open();
        }

        private boolean bot(int seat) {
            return sheet.seats().get(seat).user() == null;
        }

        private DraftProgress progress() {
            return new DraftProgress(draft.picks(), decks, open, games);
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
            }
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
    private User user;

    public Drafts(DraftService service) {
        this.service = service;
    }

    @Override
    public void destroy() {
        alarms.shutdownNow();
    }

    /** The numbers of players a draft can have. */
    public static List<Integer> players() {
        return IntStream.rangeClosed(DraftBots.LEAST, Seatings.MOST).filter(n -> n == DraftBots.LEAST || Seatings.players(n) == n).boxed().toList();
    }

    // ---- which there are --------------------------------------------------------------------------------------------

    /** The current user's drafts, the last one first. */
    public List<Listed> own() throws Exception {
        List<Listed> out = new ArrayList<>();
        for (StoredDraft d : service.own()) {
            DraftSheet s = d.sheet();
            out.add(new Listed(d, s.opened(), s.seats().size(), d.progress().picks().get(s.seat(user.getId())).size(), s.each()));
        }
        return out;
    }

    /**
     * Begins a draft for the current user, with a product they can open.
     *
     * @throws IllegalArgumentException saying why it can't be drafted
     */
    public StoredDraft start(Request r) throws Exception {
        int n = r.others.size() + 1;
        if (!players().contains(n)) {
            throw new IllegalArgumentException(n + " players can\u2019t be seated at tables of five and four.");
        }
        if (r.each < 1 || r.each > MOST_BOOSTERS) {
            throw new IllegalArgumentException("Each player opens 1 to " + MOST_BOOSTERS + " boosters.");
        }
        if (r.seconds != 0 && (r.seconds < LEAST_SECONDS || r.seconds > MOST_SECONDS)) {
            throw new IllegalArgumentException("A pick has " + LEAST_SECONDS + " to " + MOST_SECONDS + " seconds.");
        }
        if (service.own().stream().filter(d -> d.getState() == State.PICKING).count() >= MOST_OPEN) {
            throw new IllegalArgumentException("You have " + MOST_OPEN + " drafts that are not over: finish or delete one first.");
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
        if ((long) n * r.each > product.most()) {
            throw new IllegalArgumentException("There are cards for " + product.most() + " boosters; " + n + " players with " + r.each + " each need " + n * r.each + ".");
        }
        Map<Integer, Double> expected = product.expected(n * r.each);
        CardRegistry stock = products.stock().registry();
        long crypt = expected.keySet().stream().filter(c -> stock.get(c).traits().crypt()).count();
        if (crypt == 0 || crypt == expected.size()) {
            throw new IllegalArgumentException("Nobody could build a deck: the boosters need crypt cards and library cards.");
        }
        List<Seat> seats = new ArrayList<>();
        seats.add(new Seat(user.getLogin(), user.getId(), null, null));
        Set<String> sitting = new HashSet<>();
        for (Entry e : r.others) {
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
            seats.add(new Seat(p == null ? e.bot.label() + " " + (seats.size() + 1) : p.getName(), null, p == null ? e.bot : p.getBot(), p == null ? null : p.getUuid()));
        }
        Map<Integer, String> scripts = customs.game(user, List.of(new Deck("", List.copyOf(expected.keySet()), List.of()))).scripts();
        DraftSheet sheet = new DraftSheet(of.id(), of.name(), expected, product.table(n, r.each, r.seed), DraftBots.pods(n, r.seed), seats, r.seconds, r.effects, r.seed, scripts);
        return service.create(r.name, sheet, DraftProgress.none(n));
    }

    /** Removes a draft of the current user with its games. */
    public void remove(String uuid) throws Exception {
        Live l = live(uuid);
        synchronized (l) {
            for (String game : l.games) {
                if (tournamentService.own(game) != null) {
                    tournaments.remove(game);
                }
            }
            service.remove(uuid);
            l.clocks.values().forEach(this::still);
            forget(uuid);
        }
    }

    // ---- a draft that goes on ---------------------------------------------------------------------------------------

    /** The current user's draft. */
    private Live live(String uuid) throws Exception {
        StoredDraft d = service.own(uuid);
        if (d == null) {
            throw new IllegalArgumentException(GONE);
        }
        synchronized (lives) {
            long now = System.nanoTime();
            lives.values().removeIf(l -> l.pages.isEmpty() && now - l.used > IDLE_NANOS);
            Live l = lives.get(uuid);
            if (l == null) {
                l = new Live(service.own(uuid));
                lives.put(uuid, l);
            }
            l.used = now;
            return l;
        }
    }

    private void forget(String uuid) {
        synchronized (lives) {
            lives.remove(uuid);
        }
    }

    private int seat(Live l) {
        return l.sheet.seat(user.getId());
    }

    /** What the current user knows of a draft of theirs, null when it is not theirs or not there. */
    public Seen look(String uuid) throws Exception {
        if (service.own(uuid) == null) {
            return null;
        }
        Live l = live(uuid);
        synchronized (l) {
            int seat = seat(l);
            if (IntStream.range(0, l.draft.seats()).anyMatch(s -> l.bot(s) && !l.draft.pack(s).isEmpty())) { // the draft has just begun
                l.bots();
                keep(l);
            }
            if (!l.open && over(l)) {
                l.open = true;
                keep(l);
            }
            return seen(l, seat);
        }
    }

    private boolean over(Live l) throws Exception {
        for (String game : l.games) {
            StoredTournament t = tournamentService.own(game);
            if (t != null && t.getState() == StoredTournament.State.FINISHED) {
                return true;
            }
        }
        return false;
    }

    private Seen seen(Live l, int seat) {
        Draft d = l.draft;
        Clock c = l.clock(seat);
        List<Integer> pod = l.sheet.pods().stream().filter(p -> p.contains(seat)).findFirst().orElseThrow();
        Deck deck = d.over() ? l.decks.get(seat) : null;
        long millis = l.sheet.seconds() == 0 || d.over() ? -1 : c.alarm == null ? c.left : Math.max(0, c.ends - now());
        return new Seen(l.uuid, l.name, l.sheet.product(), l.sheet.opened(), l.sheet.seats().size(),
                pod.stream().map(s -> new Neighbour(l.sheet.seats().get(s).name(), s == seat, d.waiting(s))).toList(), d.round(seat), d.rounds(), d.round(seat) % 2 == 1,
                List.copyOf(d.pack(seat)), Math.max(0, d.waiting(seat) - 1), l.history().get(seat), d.cards(seat), d.pack(seat).contains(c.chosen) ? c.chosen : 0, millis, l.sheet.seconds(),
                l.sheet.effects(), l.bots.rules(), deck, deck == null ? List.of() : problems(l, deck, d.picks(seat)), l.open, !l.games.isEmpty(), l.registry);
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
        try {
            if (service.keep(l.uuid, l.draft.over() ? State.DRAFTED : State.PICKING, l.progress())) {
                return;
            }
        } catch (Exception e) {
            forget(l.uuid); // it is read again as it was kept last
            throw new IllegalStateException("how far the draft is could not be kept", e);
        }
        forget(l.uuid);
        throw new IllegalArgumentException(GONE);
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
        run(l, seat);
    }

    // ---- the time for a pick ----------------------------------------------------------------------------------------

    private static long now() {
        return TimeUnit.NANOSECONDS.toMillis(System.nanoTime());
    }

    /** Has a page follow a draft of the current user, whose time runs while there is one. {@code told} is called on any thread when a card was taken. */
    public Registration follow(String uuid, Runnable told) throws Exception {
        Live l = live(uuid);
        int seat = seat(l);
        synchronized (l) {
            l.pages.add(told);
            l.clock(seat).pages++;
            run(l, seat);
        }
        return Registration.once(() -> {
            synchronized (l) {
                l.pages.remove(told);
                Clock c = l.clock(seat);
                if (--c.pages == 0) {
                    still(c);
                }
            }
        });
    }

    private void tell(Live l) {
        for (Runnable page : l.pages) {
            try {
                page.run();
            } catch (RuntimeException e) {
                log.debug("A page was not told of a draft: {}", e.toString());
            }
        }
    }

    private void run(Live l, int seat) {
        Clock c = l.clock(seat);
        if (l.sheet.seconds() == 0 || c.pages == 0 || c.alarm != null || l.draft.pack(seat).isEmpty() || alarms.isShutdown()) {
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
        try {
            synchronized (l) {
                Clock c = l.clock(seat);
                if (c.pages > 0 && l.draft.picks(seat).size() == number && !l.draft.pack(seat).isEmpty()) {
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
            if (!l.draft.over()) {
                throw new IllegalArgumentException("Not all cards are taken yet.");
            }
        }
        return l;
    }

    /**
     * Keeps the deck of the current user as it is now, legal or not.
     *
     * @throws IllegalArgumentException when it has a card they didn't draft
     */
    public Seen deck(String uuid, List<Integer> crypt, List<Integer> library) throws Exception {
        Live l = drafted(uuid);
        synchronized (l) {
            int seat = seat(l);
            List<Integer> left = new ArrayList<>(l.draft.picks(seat));
            for (List<Integer> of : List.of(crypt, library)) {
                for (int card : of) {
                    if (l.registry.get(card).traits().crypt() != (of == crypt) || !left.remove((Integer) card)) {
                        throw new IllegalArgumentException("There are not so many of that card among those you drafted.");
                    }
                }
            }
            l.decks.set(seat, new Deck(l.decks.get(seat).name(), crypt, library));
            keep(l);
            return seen(l, seat);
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

    /** The computer players with a name in it that are played by a model now, whose games count against its user's allowance. */
    public List<String> models(String uuid) throws Exception {
        List<String> out = new ArrayList<>();
        for (Seat s : live(uuid).sheet.seats()) {
            ComputerPlayer p = s.named() == null ? null : players.visible(s.named());
            if (p != null && p.getBot().model()) {
                out.add(p.getName());
            }
        }
        return out;
    }

    /**
     * Has the drafters play: one round at a single table is a game by itself, anything else a tournament. At the first time the tables of the first round are those they drafted at (7.5.1).
     *
     * @param limit the time limit of a game, in rounds of its table
     * @throws IllegalArgumentException saying why it can't be played
     */
    public StoredTournament play(String uuid, int rounds, int limit) throws Exception {
        Live l = drafted(uuid);
        synchronized (l) {
            int seat = seat(l);
            List<String> problems = problems(l, l.decks.get(seat), l.draft.picks(seat));
            if (!problems.isEmpty()) {
                throw new IllegalArgumentException("Your deck is not ready. " + String.join(" ", problems));
            }
            List<Sheet.Player> all = new ArrayList<>();
            for (int s = 0; s < l.sheet.seats().size(); s++) {
                Seat of = l.sheet.seats().get(s);
                ComputerPlayer p = of.named() == null ? null : players.visible(of.named());
                all.add(new Sheet.Player(of.name(), l.decks.get(s), null, null, p == null ? of.bot() : p.getBot(), of.named()));
            }
            int n = l.sheet.seats().size();
            if (rounds < 1 || rounds > Event.MOST_ROUNDS || rounds == 1 && n > Event.FINALISTS || rounds > 1 && n < Seatings.LEAST) {
                throw new IllegalArgumentException(n < Seatings.LEAST ? "Four players play a single game." : "A tournament has " + Event.LEAST_ROUNDS + " to " + Event.MOST_ROUNDS + " rounds.");
            }
            long seed = l.games.isEmpty() ? l.sheet.seed() : ThreadLocalRandom.current().nextLong(1, 1_000_000_000);
            Sheet sheet = new Sheet(new Event.Plan(n, rounds, limit, seed), l.sheet.effects(), all, l.sheet.cards(), l.bots.rules().recursions(), uuid);
            StoredTournament t = tournaments.start(l.name + (sheet.single() ? ", game " : ", tournament ") + (l.games.size() + 1), sheet);
            l.games.add(t.getUuid());
            keep(l);
            return t;
        }
    }

    /** What its decks have played, the last one first; what was deleted is left out. */
    public List<Tournaments.Shown> games(String uuid) throws Exception {
        List<String> all;
        Live l = live(uuid);
        synchronized (l) {
            all = new ArrayList<>(l.games);
        }
        Collections.reverse(all);
        List<Tournaments.Shown> out = new ArrayList<>();
        for (String game : all) {
            Tournaments.Shown s = tournaments.look(game);
            if (s != null) {
                out.add(s);
            }
        }
        return out;
    }

    /** The user wants to see everybody's picks before the games are over. */
    public void open(String uuid) throws Exception {
        Live l = drafted(uuid);
        synchronized (l) {
            l.open = true;
            keep(l);
        }
    }

    /**
     * What every player took and built, by the pods they sat in.
     *
     * @throws IllegalArgumentException while that is not to be known
     */
    public List<List<Player>> everybody(String uuid) throws Exception {
        Live l = drafted(uuid);
        synchronized (l) {
            if (!l.open) {
                throw new IllegalArgumentException("What the others took is shown when the first games are over.");
            }
            int seat = seat(l);
            List<List<Taken>> picks = l.history();
            return l.sheet.pods().stream().map(p -> p.stream().map(s -> new Player(l.sheet.seats().get(s).name(), s == seat, picks.get(s), l.decks.get(s))).toList()).toList();
        }
    }
}
