package com.github.enerccio.vtes.bots;

import com.github.enerccio.vtes.engine.Agent;
import com.github.enerccio.vtes.engine.CardInstance;
import com.github.enerccio.vtes.engine.CardRegistry;
import com.github.enerccio.vtes.engine.Deck;
import com.github.enerccio.vtes.engine.Game;
import com.github.enerccio.vtes.engine.PlayerState;
import com.github.enerccio.vtes.engine.Question;
import com.github.enerccio.vtes.engine.Zone;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.SplittableRandom;
import java.util.TreeMap;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.IntStream;

/**
 * Plays a deck, or two versions of it, against a field of decks (docs/design.md, Bots: deck trials): five seats and twelve
 * rounds, scored as a tournament round ({@link Tournament.Scoring#TOURNAMENT}). The deck goes round the seats, the four others are
 * drawn from the field for each game, never two decks with the same unique vampire ({@link Tournament#shareUnique}) while the
 * field allows it.
 * <p>
 * <b>Two versions</b> play every game at the same table: the same seat, opponents and bots' seeds, every opponent's deck in the
 * same order, and the two versions in the same order but for the cards that differ, so the difference between them varies less
 * than each result does.
 * <p>
 * Every game has a seed of its own, made from the trial's: the report is the same for the same {@link Setup}, however many
 * threads play it. A trial is started on an executor it shares with others and gives its thread back after every game, so
 * trials on one executor take turns.
 */
public final class DeckTrial {

    public static final int SEATS = 5;
    public static final int ROUNDS = 12;
    private static final int MAX_QUESTIONS = 200_000;
    /** The errors a report names. */
    private static final int ERRORS = 5;

    /** Who plays the seats, all of them the same. */
    public enum Bot {
        /** The rule bot. */
        RULES,
        /** The rule bot that looks ahead to the end of each action. */
        LOOKAHEAD;

        public Agent make(long seed, DeckPlan.Library plans) {
            return this == RULES ? new RuleBot(seed, RuleBot.Params.DEFAULT, plans)
                    : new SearchBot(seed, SearchBot.Config.lookahead(2, SearchBot.ACTION).with(plans));
        }
    }

    /** A deck with the bots' plan for it, or null: they play by their rules alone. */
    public record Entrant(Deck deck, DeckPlan plan) {
        public Entrant(Deck deck) {
            this(deck, null);
        }
    }

    /**
     * @param tested the deck
     * @param other  another version of it to compare with, or null
     * @param field  the decks the others play
     * @param games  how many games, with two versions how many for each
     */
    public record Setup(Entrant tested, Entrant other, List<Entrant> field, int games, long seed, Bot bot) {
        public Setup {
            field = List.copyOf(field);
            if (field.isEmpty() || games < 1) {
                throw new IllegalArgumentException("a trial needs decks to play against and at least one game");
            }
        }
    }

    /** A deck as it is dealt: {@code cryptSlots} and {@code librarySlots} say by which chance each card finds its place in the pile. */
    private record Dealt(Deck deck, DeckPlan plan, int[] cryptSlots, int[] librarySlots) {

        /** The deck in an order of its own, so that how its list is written changes nothing. */
        static Dealt of(Entrant e) {
            Deck d = new Deck(e.deck.name(), e.deck.crypt().stream().sorted().toList(), e.deck.library().stream().sorted().toList());
            return new Dealt(d, e.plan, IntStream.range(0, d.crypt().size()).toArray(), IntStream.range(0, d.library().size()).toArray());
        }

        /** The version of {@code first} that lies in the same places: a card that came in takes the place of one that went out. */
        static Dealt version(Dealt first, Entrant e) {
            List<Integer> crypt = new ArrayList<>();
            List<Integer> library = new ArrayList<>();
            int[] cryptSlots = slots(first.deck.crypt(), e.deck.crypt(), crypt);
            int[] librarySlots = slots(first.deck.library(), e.deck.library(), library);
            return new Dealt(new Deck(first.deck.name(), crypt, library), e.plan, cryptSlots, librarySlots);
        }

        private static int[] slots(List<Integer> first, List<Integer> second, List<Integer> out) {
            List<Integer> in = new ArrayList<>(second);
            in.sort(null);
            List<Integer> kept = new ArrayList<>(); // of the first list, null where a card went out
            for (Integer c : first) {
                kept.add(in.remove(c) ? c : null);
            }
            List<Integer> slots = new ArrayList<>();
            for (int i = 0; i < kept.size() || !in.isEmpty(); i++) {
                Integer c = i < kept.size() ? kept.get(i) : null;
                if (c == null && !in.isEmpty()) {
                    c = in.removeFirst();
                }
                if (c != null) {
                    out.add(c);
                    slots.add(i);
                }
            }
            return slots.stream().mapToInt(x -> x).toArray();
        }

        Game.Order order(long seed) {
            return new Game.Order(order(cryptSlots, seed), order(librarySlots, seed + 1));
        }

        /** The places of the pile by the random number of each card's slot: a slot has the same one whatever else is in the deck. */
        private static List<Integer> order(int[] slots, long seed) {
            SplittableRandom random = new SplittableRandom(seed);
            long[] key = new long[slots.length == 0 ? 0 : slots[slots.length - 1] + 1];
            for (int i = 0; i < key.length; i++) {
                key[i] = random.nextLong();
            }
            return IntStream.range(0, slots.length).boxed().sorted(Comparator.comparingLong(i -> key[slots[i]])).toList();
        }
    }

    /**
     * One game as the tested deck saw it. The arrays by round begin with the first one; the pool is -1 once it is out.
     *
     * @param library a row for each card: its id, the copies drawn, played, lost, kept, and the turns they were held
     */
    private record Played(Tournament.Score score, int seat, Ending ending, int[] pool, double[] others, int[] made, int oustedIn,
                          Map<Integer, Integer> cryptDrawn, Map<Integer, Integer> cryptPlayed, int[][] library, String error) {

        /** Whether two versions' games were the same. */
        boolean same(Played o) {
            return Arrays.equals(score.vps(), o.score.vps()) && ending == o.ending && oustedIn == o.oustedIn && Arrays.equals(pool, o.pool)
                    && Arrays.equals(others, o.others);
        }

        static Played failed(String error) {
            return new Played(null, 0, null, null, null, null, 0, null, null, null, error);
        }
    }

    private enum Ending { LAST, TIME, OUSTED, WITHDRAWN, STUCK }

    private static final int DRAWN = 0;
    private static final int PLAYED = 1;
    private static final int LOST = 2;
    private static final int KEPT = 3;

    private final CardRegistry registry;
    private final Setup setup;
    private final Dealt tested;
    private final Dealt other;
    private final List<Dealt> field;
    /** The decks of the field that share a unique vampire with the tested deck or its other version. */
    private final boolean[] clashes;
    private final boolean[][] apart;
    /** The games by number, one for each version; null while not finished. */
    private final Played[][] games;
    private final AtomicInteger next = new AtomicInteger();
    private final AtomicInteger finished = new AtomicInteger();
    private final AtomicInteger working = new AtomicInteger();
    private final CompletableFuture<TrialReport> end = new CompletableFuture<>();
    private volatile boolean stopped;

    public DeckTrial(CardRegistry registry, Setup setup) {
        this.registry = registry;
        this.setup = setup;
        this.tested = Dealt.of(setup.tested);
        this.other = setup.other == null ? null : Dealt.version(tested, setup.other);
        this.field = setup.field.stream().map(Dealt::of).toList();
        int n = field.size();
        clashes = new boolean[n];
        apart = new boolean[n][n];
        for (int i = 0; i < n; i++) {
            Deck d = field.get(i).deck;
            clashes[i] = Tournament.shareUnique(registry, d, tested.deck) || other != null && Tournament.shareUnique(registry, d, other.deck);
            for (int j = 0; j < i; j++) {
                apart[i][j] = apart[j][i] = !Tournament.shareUnique(registry, d, field.get(j).deck);
            }
        }
        games = new Played[setup.games][];
    }

    /**
     * Plays the games on {@code executor}, at most {@code width} at a time.
     *
     * @param progress called on a playing thread after every game
     * @return the report once every game is played or the trial has stopped
     */
    public CompletableFuture<TrialReport> start(Executor executor, int width, Runnable progress) {
        int n = Math.max(1, Math.min(width, setup.games));
        working.set(n);
        for (int i = 0; i < n; i++) {
            submit(executor, progress);
        }
        return end;
    }

    /** Plays the games on threads of its own and waits for them. */
    public TrialReport run(int threads) {
        try (ExecutorService pool = Executors.newFixedThreadPool(threads)) {
            return start(pool, threads, () -> { }).join();
        }
    }

    private void submit(Executor executor, Runnable progress) {
        try {
            executor.execute(() -> work(executor, progress));
        } catch (RuntimeException e) { // the executor was shut down
            stopped = true;
            leave();
        }
    }

    private void work(Executor executor, Runnable progress) {
        int i = stopped ? setup.games : next.getAndIncrement();
        if (i >= setup.games) {
            leave();
            return;
        }
        try {
            Played[] pair = play(i);
            if (pair != null) {
                synchronized (games) {
                    games[i] = pair;
                }
                finished.incrementAndGet();
                progress.run();
            }
        } catch (Throwable t) {
            stopped = true;
            end.completeExceptionally(t);
        }
        submit(executor, progress);
    }

    private void leave() {
        if (working.decrementAndGet() == 0 && !end.isDone()) {
            end.complete(report());
        }
    }

    /** Ends the trial: a game being played is given up, the finished ones count. */
    public void stop() {
        stopped = true;
    }

    public Setup setup() {
        return setup;
    }

    /** How many games are finished; with two versions a game is played by both. */
    public int finished() {
        return finished.get();
    }

    // ---- a game ---------------------------------------------------------------------------------------------------

    /** The tested deck's seat in the game with that number: each in turn. */
    private static int seat(int i) {
        return i % SEATS;
    }

    /** The decks at the table of the game with that number, by seat; null for the tested one. */
    List<Deck> table(int i) {
        return table(new Random(mix(setup.seed * 1_000_003L + i)), seat(i)).stream().map(d -> d == null ? null : d.deck).toList();
    }

    /** The game with that number, for each version; null when the trial was stopped meanwhile. */
    private Played[] play(int i) {
        long seed = mix(setup.seed * 1_000_003L + i);
        int seat = seat(i);
        List<Dealt> table = table(new Random(seed), seat);
        Played first = play(i, seed, seat, table, tested);
        if (other == null || first == null) {
            return first == null ? null : new Played[]{first};
        }
        Played second = play(i, seed, seat, table, other);
        return second == null ? null : new Played[]{first, second};
    }

    /**
     * Four decks of the field for the other seats, null at the deck's own. A deck that would contest a unique vampire with one
     * seated already is passed over, one seated already too; when the field has too few others, first copies
     * are seated, then anything.
     */
    private List<Dealt> table(Random random, int seat) {
        List<Integer> order = new ArrayList<>(IntStream.range(0, field.size()).boxed().toList());
        List<Integer> seated = new ArrayList<>();
        int leniency = 0;
        while (seated.size() < SEATS - 1) {
            int before = seated.size();
            Collections.shuffle(order, random);
            for (int d : order) {
                int l = leniency;
                if (seated.size() < SEATS - 1 && (l == 2 || !clashes[d] && seated.stream().allMatch(o -> l == 1 && o == d || apart[d][o]))) {
                    seated.add(d);
                }
            }
            if (seated.size() == before) {
                leniency++;
            }
        }
        List<Dealt> table = new ArrayList<>(seated.stream().map(field::get).toList());
        table.add(seat, null);
        return table;
    }

    private Played play(int number, long seed, int seat, List<Dealt> others, Dealt mine) {
        List<Dealt> table = new ArrayList<>(others);
        table.set(seat, mine);
        Game g = null;
        try {
            List<Game.Order> orders = new ArrayList<>();
            Agent[] bots = new Agent[SEATS];
            for (int s = 0; s < SEATS; s++) {
                Dealt d = table.get(s);
                orders.add(d.order(mix(seed + 17 * (s + 1))));
                bots[s] = setup.bot.make(seed * 31 + s, d.plan == null ? DeckPlan.Library.NONE : new DeckPlan.Library(Map.of(plain(d.deck.name()), d.plan)));
            }
            g = Game.start(registry, table.stream().map(Dealt::deck).toList(), seed, orders);
            g.turnLimit(ROUNDS * SEATS);
            Watch watch = new Watch(g, seat);
            boolean done = false;
            for (int n = 0; n < MAX_QUESTIONS; n++) {
                Question q = g.next();
                watch.look();
                if (q == null) {
                    done = true;
                    break;
                }
                if (stopped) {
                    return null;
                }
                g.answer(bots[q.seat()].choose(g.view(q.seat()), q));
            }
            return watch.end(done);
        } catch (RuntimeException | StackOverflowError | AssertionError e) {
            return Played.failed("game " + number + " (seed " + setup.seed + ", seat " + seat + ", decks " + table.stream().map(d -> d.deck.name()).toList()
                    + (g == null ? "" : ", turn " + g.turnNumber()) + "): " + e);
        }
    }

    /** As {@link DeckPlan.Library#forDeck} looks a deck up. */
    private static String plain(String name) {
        return name.endsWith(".txt") ? name.substring(0, name.length() - 4) : name;
    }

    /** Seeds next to each other give numbers far apart. */
    private static long mix(long x) {
        return new SplittableRandom(x).nextLong();
    }

    /** Follows the tested deck through a game, looking at the table at every question. */
    private static final class Watch {
        final Game g;
        final int seat;
        final PlayerState me;
        final int[] pool = new int[ROUNDS];
        final double[] others = new double[ROUNDS];
        final int[] made = new int[ROUNDS];
        int oustedIn;
        int turn = 1;
        List<Integer> alive;
        /** The seat this one's oust gives its victory point to, by the seating before the oust. */
        int[] predators = new int[SEATS];
        /** The turn each library card came to the hand, by its number in the game; those in the hand now. */
        final Map<Integer, Integer> since = new TreeMap<>();
        final Set<Integer> hand = new HashSet<>();
        final Map<Integer, Integer> held = new HashMap<>();
        final Map<Integer, Integer> cryptDrawn = new TreeMap<>();
        final Map<Integer, Integer> cryptPlayed = new TreeMap<>();
        final Map<Integer, int[]> library = new TreeMap<>();
        List<Integer> lastHand = List.of();

        Watch(Game g, int seat) {
            this.g = g;
            this.seat = seat;
            this.me = g.player(seat);
            Arrays.fill(pool, -1);
            alive = g.alive();
            seating();
        }

        private void seating() {
            for (int s : alive) {
                predators[s] = g.predator(s);
            }
        }

        private int round(int turn) {
            return Math.min(ROUNDS, (turn - 1) / SEATS + 1);
        }

        void look() {
            int now = g.turnNumber();
            if (now != turn) {
                ousts(round(turn));
                for (int r = round(turn); r < round(now); r++) {
                    close(r);
                }
                crypt();
                turn = now;
            } else {
                ousts(round(now));
            }
            hand();
        }

        private void ousts(int round) {
            List<Integer> left = g.alive();
            if (left.size() == alive.size()) {
                return;
            }
            for (int s : alive) {
                if (!left.contains(s) && !g.player(s).withdrawn()) {
                    if (s == seat) {
                        oustedIn = round;
                    } else if (predators[s] == seat) {
                        made[round - 1]++;
                    }
                }
            }
            alive = left;
            seating();
        }

        private void close(int round) {
            if (me.ousted() || g.over()) {
                return;
            }
            pool[round - 1] = me.pool();
            others[round - 1] = alive.stream().filter(s -> s != seat).mapToInt(s -> g.player(s).pool()).average().orElse(0);
        }

        /** The crypt cards that came out since the last turn. */
        private void crypt() {
            for (int iid : me.cards(Zone.UNCONTROLLED)) {
                own(iid, cryptDrawn);
            }
            for (Zone z : List.of(Zone.READY, Zone.TORPOR, Zone.INCAPACITATED)) {
                for (int iid : me.cards(z)) {
                    own(iid, cryptDrawn);
                    own(iid, cryptPlayed);
                }
            }
        }

        private void own(int iid, Map<Integer, Integer> in) {
            CardInstance c = g.card(iid);
            if (c.owner() == seat && g.registry().get(c.cardId()).traits().crypt()) {
                in.putIfAbsent(c.cardId(), round(turn));
            }
        }

        private void hand() {
            List<Integer> now = me.cards(Zone.HAND);
            if (now.equals(lastHand)) {
                return;
            }
            lastHand = now;
            for (int iid : List.copyOf(hand)) {
                if (!now.contains(iid)) {
                    hand.remove(iid);
                    gone(iid);
                }
            }
            for (int iid : now) {
                CardInstance c = g.card(iid);
                if (c.owner() == seat && hand.add(iid)) {
                    since.put(iid, g.turnNumber());
                    count(c, DRAWN);
                }
            }
        }

        private void gone(int iid) {
            CardInstance c = g.card(iid);
            boolean out = c.zone() == Zone.ASH_HEAP || c.zone() == Zone.REMOVED || c.zone() == Zone.LIBRARY || c.zone() == Zone.HAND;
            count(c, c.playedSeat() == seat || !out ? PLAYED : LOST);
            held.merge(c.cardId(), g.turnNumber() - since.get(iid), Integer::sum);
        }

        private void count(CardInstance c, int what) {
            library.computeIfAbsent(c.cardId(), k -> new int[KEPT + 1])[what]++;
        }

        Played end(boolean done) {
            crypt();
            if (!me.ousted() && !g.over()) {
                close(round(turn)); // at the time limit
            }
            for (int iid : hand) {
                count(g.card(iid), KEPT);
                held.merge(g.card(iid).cardId(), g.turnNumber() - since.get(iid), Integer::sum);
            }
            Ending ending = me.withdrawn() ? Ending.WITHDRAWN : me.ousted() ? Ending.OUSTED : g.over() ? Ending.LAST : done ? Ending.TIME : Ending.STUCK;
            int[][] cards = library.entrySet().stream().map(e -> {
                int[] n = e.getValue();
                return new int[]{e.getKey(), n[DRAWN], n[PLAYED], n[LOST], n[KEPT], held.getOrDefault(e.getKey(), 0)};
            }).toArray(int[][]::new);
            return new Played(Tournament.score(g, done, Tournament.Scoring.TOURNAMENT), seat, ending, pool, others, made, oustedIn, cryptDrawn, cryptPlayed,
                    cards, null);
        }
    }

    // ---- the report -----------------------------------------------------------------------------------------------

    /** The numbers so far, of the games up to the first one that isn't finished. */
    public TrialReport report() {
        List<Played[]> all = new ArrayList<>();
        synchronized (games) {
            for (Played[] g : games) {
                if (g == null) {
                    break;
                }
                all.add(g);
            }
        }
        List<String> errors = all.stream().flatMap(Arrays::stream).map(Played::error).filter(e -> e != null).toList();
        List<Played[]> good = all.stream().filter(g -> Arrays.stream(g).allMatch(p -> p.error == null)).toList();
        Folded a = new Folded(good.stream().map(g -> g[0]).toList(), tested.deck);
        Folded b = other == null ? null : new Folded(good.stream().map(g -> g[1]).toList(), other.deck);
        return new TrialReport(setup.games, good.size(), all.size() - good.size(), errors.stream().limit(ERRORS).toList(), a.result(),
                b == null ? null : b.result(), b == null ? null : difference(a.of, b.of));
    }

    private static TrialReport.Difference difference(List<Played> a, List<Played> b) {
        int n = a.size();
        TrialReport.Mean vp = mean(IntStream.range(0, n).mapToDouble(i -> vp(a.get(i)) - vp(b.get(i))).toArray());
        TrialReport.Mean wins = mean(IntStream.range(0, n).mapToDouble(i -> win(a.get(i)) - win(b.get(i))).toArray());
        double unpaired = Math.hypot(mean(a.stream().mapToDouble(DeckTrial::vp).toArray()).error(), mean(b.stream().mapToDouble(DeckTrial::vp).toArray()).error());
        return new TrialReport.Difference(vp, wins, unpaired, (int) IntStream.range(0, n).filter(i -> a.get(i).same(b.get(i))).count(), n);
    }

    private static double vp(Played p) {
        return p.score.vps()[p.seat];
    }

    private static double win(Played p) {
        return p.score.won(p.seat) ? 1 : 0;
    }

    private static TrialReport.Mean mean(double[] of) {
        int n = of.length;
        double mean = Arrays.stream(of).sum() / Math.max(1, n);
        double squares = Arrays.stream(of).map(x -> (x - mean) * (x - mean)).sum();
        return new TrialReport.Mean(mean, n < 2 ? 0 : Math.sqrt(squares / (n - 1) / n));
    }

    /** The games of one version, folded. */
    private record Folded(List<Played> of, Deck deck) {

        TrialReport.Result result() {
            int n = Math.max(1, of.size());
            double[] vp = of.stream().mapToDouble(DeckTrial::vp).toArray();
            double[] wins = of.stream().mapToDouble(DeckTrial::win).toArray();
            double averageVp = of.stream().mapToDouble(p -> Arrays.stream(p.score.vps()).sum() / SEATS).sum() / n;
            double averageWins = (double) of.stream().filter(p -> p.score.decided()).count() / SEATS / n;
            List<TrialReport.LibraryUse> library = library();
            return new TrialReport.Result(mean(vp), mean(wins), averageVp, averageWins, IntStream.rangeClosed(1, ROUNDS).mapToObj(this::round).toList(),
                    new TrialReport.Endings(ended(Ending.LAST), ended(Ending.TIME), ended(Ending.OUSTED), ended(Ending.WITHDRAWN), ended(Ending.STUCK)),
                    crypt(), library,
                    of.stream().filter(p -> !p.cryptPlayed.isEmpty()).mapToInt(p -> Collections.min(p.cryptPlayed.values())).average().orElse(0),
                    (double) library.stream().mapToInt(TrialReport.LibraryUse::drawn).sum() / n,
                    (double) library.stream().mapToInt(TrialReport.LibraryUse::played).sum() / n);
        }

        private int ended(Ending e) {
            return (int) of.stream().filter(p -> p.ending == e).count();
        }

        private TrialReport.Round round(int r) {
            int[] pools = of.stream().mapToInt(p -> p.pool[r - 1]).filter(x -> x >= 0).sorted().toArray();
            int n = pools.length;
            return new TrialReport.Round(r, n, of.stream().mapToInt(p -> p.made[r - 1]).sum(), (int) of.stream().filter(p -> p.oustedIn == r).count(),
                    Arrays.stream(pools).average().orElse(0), n == 0 ? 0 : pools[(n - 1) / 4], n == 0 ? 0 : pools[n - 1 - (n - 1) / 4],
                    of.stream().filter(p -> p.pool[r - 1] >= 0).mapToDouble(p -> p.others[r - 1]).average().orElse(0));
        }

        private List<TrialReport.CryptUse> crypt() {
            Map<Integer, Integer> copies = copies(deck.crypt());
            return copies.entrySet().stream().map(e -> {
                int c = e.getKey();
                return new TrialReport.CryptUse(c, e.getValue(), (int) of.stream().filter(p -> p.cryptDrawn.containsKey(c)).count(),
                        (int) of.stream().filter(p -> p.cryptPlayed.containsKey(c)).count(),
                        of.stream().filter(p -> p.cryptPlayed.containsKey(c)).mapToInt(p -> p.cryptPlayed.get(c)).average().orElse(0));
            }).sorted(Comparator.comparing(TrialReport.CryptUse::played).reversed().thenComparing(TrialReport.CryptUse::card)).toList();
        }

        private List<TrialReport.LibraryUse> library() {
            Map<Integer, Integer> copies = copies(deck.library());
            Map<Integer, int[]> sums = new HashMap<>();
            for (Played p : of) {
                for (int[] card : p.library) {
                    int[] sum = sums.computeIfAbsent(card[0], k -> new int[card.length]);
                    for (int i = 1; i < card.length; i++) {
                        sum[i] += card[i];
                    }
                }
            }
            return copies.entrySet().stream().map(e -> {
                int[] s = sums.getOrDefault(e.getKey(), new int[6]);
                return new TrialReport.LibraryUse(e.getKey(), e.getValue(), s[1], s[2], s[3], s[4], s[1] == 0 ? 0 : (double) s[5] / s[1] / SEATS);
            }).sorted(Comparator.comparing(TrialReport.LibraryUse::unplayed).reversed().thenComparing(TrialReport.LibraryUse::card)).toList();
        }

        private static Map<Integer, Integer> copies(List<Integer> cards) {
            Map<Integer, Integer> out = new TreeMap<>();
            cards.forEach(c -> out.merge(c, 1, Integer::sum));
            return out;
        }
    }
}
