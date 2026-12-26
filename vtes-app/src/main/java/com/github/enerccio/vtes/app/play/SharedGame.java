package com.github.enerccio.vtes.app.play;

import com.github.enerccio.vtes.app.play.Prompt.Mode;
import com.github.enerccio.vtes.app.replay.Bot;
import com.github.enerccio.vtes.engine.Phase;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.IntConsumer;

/**
 * Plays a {@link LiveGame} of several people, each at a page of their own, with the times of the table on the server's clock (docs/shared-table.md). Who may do what is not asked here: the caller
 * knows whose seat it is ({@link com.github.enerccio.vtes.app.tables.Tables}). A page is shown the {@link View} of its seat and nothing else.
 * <p>
 * <b>The rest.</b> When something has happened that everybody sees (a card, an action, a block, the outcome) the table rests for a fixed time. All who could play a card then choose at the same
 * time ({@link LiveGame#settle}), and nobody is shown that somebody else has a choice, nor what comes next, before the rest is over. It takes as long when nobody could do anything. It is
 * shorter only when all people say <i>go on</i>, and longer only when somebody says <i>wait</i>: both can be said by anybody, with a card to play or without. When it is over the windows
 * pass by themselves until something happens again.
 * <p>
 * <b>Questions everybody knows of</b> (one's own phases, what has to be decided, a block, a vote) wait for their person, who has the time for a decision and then their reserve for the game. When
 * that is used up they pass, or the rule bot chooses what can't be passed.
 * <p>
 * <b>Time</b> stands still while the table is paused or nobody has it open. <b>Threads</b>: everything happens on the one of the {@link Stage}, one after the other; the methods can be called from any.
 */
public final class SharedGame implements AutoCloseable {

    private static final Logger log = LoggerFactory.getLogger(SharedGame.class);

    /** The shortest rest, also when all have said at once that they need none: from it nobody can read who had said so before. */
    static final long SHORTEST = 700;
    /** Whose time was up so often in a row is not there: they are not waited for so long. */
    static final int ABSENT = 2;
    static final long ABSENT_MS = 8_000;
    /** How long somebody can have a table without a clock wait after a rest: nobody is told who does. */
    static final long LONGEST_HOLD = 120_000;

    /**
     * The times of a table, in milliseconds.
     *
     * @param rest     of the table when something has happened
     * @param decision for each decision, 0 for as long as one likes
     * @param reserve  for the game, taken when a decision needs longer
     */
    public record Times(long rest, long decision, long reserve) {
    }

    /** What the people don't want to be asked about, for the moment. */
    public enum Skip {
        NOTHING, ACTION, TURN
    }

    /**
     * The table as the person at one seat may see it. Times are those of {@link Stage#now}.
     *
     * @param frame    without a question that is not to be seen yet
     * @param resting  the table rests: all may choose, and what comes next is not told
     * @param ends     when the rest is over, or the time of who is waited for; -1 for no limit, or while the clock stands
     * @param reserve  when also their reserve is used up, -1 as {@code ends}
     * @param held     somebody has asked for more time than the rest
     * @param waiting  the person has: the table does not go on before they say so
     * @param ready    the person has said go on
     * @param chosen   what they have chosen for when the table goes on, or null
     * @param skip     what they are not asked about
     * @param muted    the ids of the cards they are not asked about in windows
     * @param reserves what is left of the reserve of each person in the game, by seat; empty without a clock
     * @param thinking a model decides: who, or "Somebody"; else null
     * @param failure  why it can't go on, or null
     */
    public record View(LiveGame.Frame frame, boolean resting, long ends, long reserve, boolean held, boolean waiting, boolean ready, String chosen, Skip skip, Set<Integer> muted,
                       Map<Integer, Long> reserves, boolean paused, String thinking, String failure) {
    }

    /** Where a game is played: a clock and one thread. */
    public interface Stage extends AutoCloseable {
        long now();

        void run(Runnable task);

        /** @return takes it back */
        Runnable later(long millis, Runnable task);

        @Override
        void close();

        static Stage real() {
            ScheduledExecutorService thread = Executors.newSingleThreadScheduledExecutor(Thread.ofVirtual().name("vtes-table-", 0).factory());
            return new Stage() {
                @Override
                public long now() {
                    return TimeUnit.NANOSECONDS.toMillis(System.nanoTime());
                }

                @Override
                public void run(Runnable task) {
                    if (!thread.isShutdown()) {
                        thread.execute(task);
                    }
                }

                @Override
                public Runnable later(long millis, Runnable task) {
                    if (thread.isShutdown()) {
                        return () -> { };
                    }
                    ScheduledFuture<?> f = thread.schedule(task, millis, TimeUnit.MILLISECONDS);
                    return () -> f.cancel(false);
                }

                @Override
                public void close() {
                    thread.shutdownNow();
                }
            };
        }
    }

    /** Who keeps the game and is told of it. All is called on the game's thread. */
    public interface Keeper {
        /** Keeps the game as it stands, before anybody is shown it. */
        void keep(LiveGame game) throws Exception;

        /** The game is over, and kept. */
        void over(LiveGame game);

        /** The game can't go on: an error of the engine, or it could not be kept. */
        default void failed(LiveGame game) {
        }
    }

    private static final class Person {
        final int seat;
        long reserve;
        boolean waiting;
        boolean ready;
        /** Since when the table waits for them, in the time of the table; -1 while it doesn't. */
        long since = -1;
        /** Their time was up, in a row. */
        int late;
        Skip skip = Skip.NOTHING;

        Person(int seat, long reserve) {
            this.seat = seat;
            this.reserve = reserve;
        }
    }

    private final LiveGame live;
    private final Times times;
    private final Keeper keeper;
    /** Told the seat whose view is another one. */
    private final IntConsumer tell;
    private final Stage stage;
    private final Map<Integer, Person> people = new TreeMap<>();
    private volatile Map<Integer, View> views = Map.of();
    private volatile boolean closed;
    private volatile int waited = -1;

    private boolean paused;
    private boolean present = true;
    /** The clock of the table is that of the stage without the time it stood still. */
    private long stood;
    private long stands = -1;

    private boolean resting;
    private long restEnds;
    private long restBegan;
    /** The windows of what has happened last were there for all: they pass until something happens. */
    private boolean covered;
    /** The table rests though nothing was written: a question all know of was answered in the middle of something, and what comes next may be hidden; or the game has just been put on it. */
    private boolean stir = true;
    private int turn = -1;
    private int kept = -1;
    private String thinking;
    private String failure;
    private volatile boolean over;
    private Runnable alarm = () -> { };
    /** Rests that began for a window nobody could foresee: the only ones that tell something. For tests. */
    int lone;
    int rests;

    /** @param reserves what is left of the reserve by seat, for a game that is carried on; else empty */
    public SharedGame(LiveGame live, Times times, Map<Integer, Long> reserves, Stage stage, Keeper keeper, IntConsumer tell) {
        this.live = live;
        this.times = times;
        this.stage = stage;
        this.keeper = keeper;
        this.tell = tell;
        live.people().forEach(s -> people.put(s, new Person(s, reserves.getOrDefault(s, times.reserve()))));
        live.together();
        live.watched();
        show(false);
    }

    /** Begins to play, or goes on. */
    public void start() {
        stage.run(this::go);
    }

    /** The game as the person who sat down at that seat may see it. */
    public View view(int seat) {
        View v = views.get(seat);
        if (v == null) {
            throw new IllegalArgumentException("no person sits at seat " + seat);
        }
        return v;
    }

    /** The clock that the times of a {@link View} are of. */
    public long now() {
        return stage.now();
    }

    // ---- what the people do ---------------------------------------------------------------------------------------------

    /** @param optionId of the question with that number; anything that is no answer to their own question of now changes nothing */
    public void answer(int seat, int seq, String optionId) {
        deed(seat, p -> {
            if (!live.choose(seat, seq, optionId)) {
                return;
            }
            release(p);
            if (!live.offered(seat)) { // no more to decide until the table goes on
                p.ready = true;
            }
        });
    }

    /** The person chooses again. */
    public void takeBack(int seat, int seq) {
        deed(seat, p -> {
            if (live.choose(seat, seq, null)) {
                p.ready = false;
            }
        });
    }

    /** The person needs no more time: their windows pass until something happens. */
    public void goOn(int seat) {
        deed(seat, p -> {
            release(p);
            p.ready = true;
            live.passing(seat);
        });
    }

    /** They ask for no more time; what they used of it counts, but not twice when it is their question that all wait for. */
    private void release(Person p) {
        if (p.waiting) {
            p.waiting = false;
            if (resting || live.asked() != p.seat || live.prompt().mode() == Mode.WINDOW) {
                idle(p);
            }
        }
    }

    /** The person asks for time: the table does not go on from its rest, this one or the next, before they answer or say go on, or their time is used up. */
    public void hold(int seat) {
        deed(seat, p -> {
            p.waiting = true;
            p.ready = false;
        });
    }

    public void skip(int seat, Skip skip) {
        deed(seat, p -> {
            p.skip = skip;
            live.skip(seat, skip == Skip.ACTION, skip == Skip.TURN);
        });
    }

    /** @param on that card, or {@link LiveGame#DEALS}, is not to be offered to the person in windows any more */
    public void mute(int seat, int card, boolean on) {
        deed(seat, p -> live.mute(seat, card, on));
    }

    /** The person is there. */
    public void here(int seat) {
        deed(seat, p -> { });
    }

    /**
     * The person leaves for good, and a bot plays on.
     *
     * @param last done instead when nobody is left to play it for
     */
    public void leave(int seat, Bot bot, Runnable last) {
        act(() -> {
            if (over || !people.containsKey(seat)) {
                return;
            }
            boolean out = live.frame(seat).out();
            if (out || live.leave(seat, bot)) {
                people.remove(seat);
                kept = -1; // who left is in the save
            } else {
                last.run();
            }
        });
    }

    /** Ends it where it stands. */
    public void end(String how) {
        act(() -> {
            if (!over) {
                failure = null;
                live.end(how);
            }
        });
    }

    public void pause(boolean on) {
        act(() -> {
            paused = on;
            clock();
        });
    }

    /** Whether anybody has the table open: else its clock stands and nothing is played. */
    public void present(boolean on) {
        act(() -> {
            present = on;
            clock();
        });
    }

    /** The seat of the person all can see is waited for, -1 for none. */
    public int waited() {
        return waited;
    }

    public boolean over() {
        return over;
    }

    /** What is left of everybody's reserve. */
    public Map<Integer, Long> reserves() {
        return views.values().stream().findFirst().map(View::reserves).orElse(Map.of());
    }

    @Override
    public void close() {
        closed = true;
        stage.close();
        live.close();
    }

    private void deed(int seat, java.util.function.Consumer<Person> what) {
        act(() -> {
            Person p = people.get(seat);
            if (p != null && !over) {
                p.late = 0;
                what.accept(p);
            }
        });
    }

    private void act(Runnable what) {
        stage.run(() -> {
            if (closed) {
                return;
            }
            try {
                what.run();
            } catch (RuntimeException e) {
                failed(e);
            }
            go();
        });
    }

    // ---- the game goes on -----------------------------------------------------------------------------------------------

    private long time() {
        return (stands >= 0 ? stands : stage.now()) - stood;
    }

    /** Stops the clock, or has it go on. */
    private void clock() {
        boolean still = paused || !present;
        if (still && stands < 0) {
            stands = stage.now();
        } else if (!still && stands >= 0) {
            stood += stage.now() - stands;
            stands = -1;
        }
    }

    /** Plays as far as it goes without somebody, or the time. */
    private void go() {
        if (closed) {
            return;
        }
        alarm.run();
        alarm = () -> { };
        try {
            while (!closed && !over && failure == null && (stands < 0 || live.over()) && played()) {
                // on
            }
            if (!closed) {
                keep();
                show(true);
                arm();
            }
        } catch (Exception e) {
            failed(e);
        }
    }

    private void failed(Exception e) {
        if (!closed) {
            log.error("The game of a table can't go on", e);
            failure = String.valueOf(e.getMessage());
            show(true);
            keeper.failed(live);
        }
    }

    /** One step; false when there is somebody or something to wait for. */
    private boolean played() throws Exception {
        LiveGame.Stop at = live.settle();
        if (at.over()) {
            over = true;
            resting = false;
            kept = -1; // with how it ended
            keep();
            show(true);
            keeper.over(live);
            return false;
        }
        if (at.grew()) {
            covered = false;
            people.values().forEach(p -> p.ready = false);
            // transfers, discards and the like are nobody's else to answer: they are not waited for
            if (at.busy() || at.turn() != turn || at.phase() == Phase.MASTER || at.phase() == Phase.MINION) {
                rest();
            }
            people.values().forEach(this::unskip);
        } else if (stir) {
            rest();
        }
        turn = at.turn();
        stir = false;
        refuse();
        if (resting) {
            if (!rested()) {
                return false;
            }
            resting = false;
            covered = true;
        }
        if (!at.person()) {
            if (live.model(at.seat())) {
                thinking = at.hidden() ? "Somebody" : live.game().seatName(at.seat());
                keep();
                show(true);
            }
            live.step(() -> !closed);
            thinking = null;
            return true;
        }
        Person p = people.get(at.seat());
        if (at.mode() == Mode.WINDOW && !at.own()) {
            if (p.waiting && left(p) > 0) {
                since(p);
                return false;
            }
            if (covered) {
                pass(p);
                return true;
            }
            if (at.hidden() && live.secret()) {
                lone++;
            }
            rest();
            return !live.offered(at.seat()) || rested();
        }
        since(p);
        if (live.take()) {
            answered(p, at.busy());
            return true;
        }
        if (left(p) <= 0) {
            p.late++;
            live.decide();
            answered(p, at.busy());
            return true;
        }
        return false;
    }

    private void pass(Person p) {
        idle(p);
        live.decide();
    }

    private void answered(Person p, boolean busy) {
        idle(p);
        covered = false;
        stir = busy || people.values().stream().anyMatch(x -> x.waiting);
    }

    private void rest() {
        rests++;
        resting = true;
        covered = false;
        restBegan = time();
        restEnds = restBegan + times.rest();
        people.values().forEach(p -> p.ready = false);
    }

    /** Who does not want to be asked declines what is asked of all to see, too. */
    private void refuse() {
        for (Person p : people.values()) {
            if (live.skipping(p.seat)) {
                Prompt q = live.frame(p.seat).prompt();
                if (q != null && q.passId() != null && q.mode() != Mode.TURN) {
                    live.choose(p.seat, q.seq(), q.passId());
                }
            }
        }
    }

    private void unskip(Person p) {
        if (p.skip != Skip.NOTHING && !live.skipping(p.seat)) {
            p.skip = Skip.NOTHING;
        }
    }

    /** The people who play, not those who only watch. */
    private List<Person> playing() {
        return people.values().stream().filter(p -> !live.game().player(p.seat).ousted()).toList();
    }

    private boolean rested() {
        long now = time();
        List<Person> all = playing();
        boolean held = false;
        for (Person p : all) {
            if (p.waiting && now >= restEnds) {
                since(p);
                if (left(p) <= 0) {
                    p.waiting = false;
                    p.late++;
                    idle(p);
                } else {
                    held = true;
                }
            } else if (p.waiting) {
                held = true;
            }
        }
        if (held) {
            return false;
        }
        boolean ready = !all.isEmpty() && all.stream().allMatch(p -> p.ready || live.skipping(p.seat) && !live.offered(p.seat));
        return now >= restEnds || ready && now >= Math.min(restEnds, restBegan + SHORTEST);
    }

    /** The table waits for them from now on, if it doesn't yet. */
    private void since(Person p) {
        if (p.since < 0) {
            p.since = time();
        }
    }

    /** It does no more; what they needed beyond the time for a decision is taken from their reserve. */
    private void idle(Person p) {
        if (p.since >= 0 && times.decision() > 0) {
            p.reserve = Math.max(0, p.reserve - Math.max(0, time() - p.since - decision(p)));
        }
        p.since = -1;
    }

    private long decision(Person p) {
        return p.late >= ABSENT ? Math.min(ABSENT_MS, times.decision()) : times.decision();
    }

    /** What they have left, now that they are waited for. */
    private long left(Person p) {
        if (times.decision() == 0) {
            return p.waiting ? LONGEST_HOLD - (p.since < 0 ? 0 : time() - p.since) : Long.MAX_VALUE;
        }
        return decision(p) + (p.late >= ABSENT ? 0 : p.reserve) - (p.since < 0 ? 0 : time() - p.since);
    }

    private void keep() throws Exception {
        int now = live.answers().size();
        if (now != kept) {
            keeper.keep(live);
            kept = now;
        }
    }

    /** Looks again when the next time is up. */
    private void arm() {
        if (over || failure != null || stands >= 0) {
            return;
        }
        long next = Long.MAX_VALUE;
        if (resting) {
            long now = time();
            boolean held = people.values().stream().anyMatch(p -> p.waiting);
            if (now < restEnds) {
                next = restEnds - now;
                if (!held && now < restBegan + SHORTEST) {
                    next = Math.min(next, restBegan + SHORTEST - now);
                }
            }
        }
        for (Person p : people.values()) {
            if (p.since >= 0 && (times.decision() > 0 || p.waiting)) {
                next = Math.min(next, left(p));
            }
        }
        if (next != Long.MAX_VALUE) {
            alarm = stage.later(Math.max(1, next), this::go);
        }
    }

    // ---- what the people are shown ---------------------------------------------------------------------------------------

    private void show(boolean told) {
        Map<Integer, View> now = new HashMap<>();
        List<Integer> changed = new ArrayList<>();
        boolean clock = times.decision() > 0;
        Map<Integer, Long> reserves = new TreeMap<>();
        if (clock) {
            people.values().forEach(p -> reserves.put(p.seat, p.reserve));
        }
        // whose time runs for everybody to see
        int asked = resting || over ? -1 : live.asked();
        waited = asked < 0 || live.prompt() == null || live.prompt().mode() == Mode.WINDOW ? -1 : asked;
        for (int seat : live.seats()) {
            LiveGame.Frame f = live.frame(seat);
            Person p = people.get(seat);
            long ends = -1, reserve = -1;
            Person who = asked < 0 ? null : people.get(asked);
            if (stands < 0 && resting) {
                ends = restEnds + stood;
                if (p != null && p.waiting) {
                    ends = Math.max(restEnds, p.since) + stood + (clock ? decision(p) : LONGEST_HOLD);
                    reserve = !clock ? -1 : ends + (p.late >= ABSENT ? 0 : p.reserve);
                }
            } else if (stands < 0 && clock && who != null && who.since >= 0 && (asked == seat || f.waiting() != null && f.waiting().seat() == asked)) {
                ends = who.since + stood + decision(who);
                reserve = ends + (who.late >= ABSENT ? 0 : who.reserve);
            }
            boolean held = resting && people.values().stream().anyMatch(x -> x.waiting) && time() >= restEnds;
            Prompt q = f.prompt();
            boolean quiet = p != null && q != null && p.ready && q.mode() == Mode.WINDOW;
            View v = new View(new LiveGame.Frame(f.table(), quiet ? null : q, f.notice(), f.log(), f.result(), f.over(), f.out(), f.turn(), null, f.warning(), resting ? null : f.waiting(), f.looks(), f.sights()),
                    resting, ends, reserve, held, p != null && p.waiting, p != null && resting && p.ready, p == null ? null : live.chosen(seat), p == null ? Skip.NOTHING : p.skip, live.muted(seat), reserves, paused, thinking, failure);
            now.put(seat, v);
            if (!v.equals(views.get(seat))) {
                changed.add(seat);
            }
        }
        views = Map.copyOf(now);
        if (told) {
            changed.forEach(tell::accept);
        }
    }
}
