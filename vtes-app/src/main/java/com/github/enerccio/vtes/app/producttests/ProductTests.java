package com.github.enerccio.vtes.app.producttests;

import com.github.enerccio.llm.commons.domain.security.model.User;
import com.github.enerccio.llm.commons.domain.service.run.Runs;
import com.github.enerccio.vtes.app.cards.CustomCards;
import com.github.enerccio.vtes.app.producttests.StoredProductTest.State;
import com.github.enerccio.vtes.app.products.Products;
import com.github.enerccio.vtes.app.replay.Bot;
import com.github.enerccio.vtes.app.replay.CardLibrary;
import com.github.enerccio.vtes.app.replay.SavedGame;
import com.github.enerccio.vtes.app.trials.Trials;
import com.github.enerccio.vtes.bots.DeckTrial;
import com.github.enerccio.vtes.bots.draft.ProductReport;
import com.github.enerccio.vtes.bots.draft.ProductRuns;
import com.github.enerccio.vtes.bots.draft.ProductRuns.Run;
import com.github.enerccio.vtes.bots.event.Event;
import com.github.enerccio.vtes.bots.event.EventGame;
import com.github.enerccio.vtes.engine.CardRegistry;
import com.github.enerccio.vtes.engine.Deck;
import com.github.enerccio.vtes.engine.draft.Product;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.shared.Registration;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.DisposableBean;
import org.springframework.beans.factory.InitializingBean;
import org.springframework.beans.factory.annotation.Autowired;

import java.io.IOException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executor;
import java.util.concurrent.TimeUnit;
import java.util.stream.IntStream;

/**
 * Plays the users' tests of products ({@link ProductRuns}) in the background, whether their page is open or not: one test at a time on the server, the others wait in the order they came;
 * its runs are played on the threads of the {@link Trials}, one on each. Each run is kept as soon as it is over ({@link RunFiles}), so a test goes on where it was after it was
 * stopped, and by itself after a restart of the app.
 */
public class ProductTests implements InitializingBean, DisposableBean {

    private static final Logger log = LoggerFactory.getLogger(ProductTests.class);

    /** The id of the runs of the platform that are tests of products. */
    public static final String RUN = "product-test";
    public static final int MOST_RUNS = 500;
    /** The most tests of a user that are running or waiting. */
    static final int MOST_OPEN = 3;
    /** Of how many finished tests of a user the runs are kept, the last ones; of the others the report stays. */
    public static final int KEPT = 20;
    /** A game on one thread, as measured on a laptop. */
    private static final double RULES_SECONDS = 0.3;
    private static final double LOOKAHEAD_SECONDS = 2.5;
    private static final long REPORT_NANOS = TimeUnit.SECONDS.toNanos(4);

    /** What to test: a product by its id ({@link Products}). */
    public record Request(String product, int runs, ProductRuns.Setup setup) {
    }

    /**
     * A test to look at.
     *
     * @param done    how many runs there are
     * @param report  of the runs so far, null while there are none
     * @param waiting it waits for another test; {@code playing} it is being played
     */
    public record Shown(StoredProductTest stored, int done, ProductReport report, boolean playing, boolean waiting) {
    }

    private final class Job {
        private final String uuid;
        private final String name;
        private final Long user;
        private final int wanted;
        private final TestSheet sheet;
        private final ProductRuns test;
        private final Map<Integer, Run> runs;
        private final Set<Integer> given;
        private volatile ProductReport report;
        private volatile boolean stopped;
        private volatile boolean gone;
        private String problem;
        private int playing;
        private long reported;
        private Runs.Run run;

        private Job(StoredProductTest t) throws IOException {
            uuid = t.getUuid();
            name = t.getName();
            user = t.getOwner().getId();
            wanted = t.getRuns();
            sheet = t.sheet();
            test = test(sheet);
            runs = files.open(uuid);
            given = new HashSet<>(runs.keySet());
            report = t.report();
        }

        private synchronized int done() {
            return runs.size();
        }

        private String label() {
            boolean waits;
            synchronized (ProductTests.this) {
                waits = waiting.contains(this);
            }
            return "Test of " + name + (waits ? ", waiting for another test" : ": " + done() + " of " + wanted + " drafts");
        }

        /** The next run to be played, 0 for none. */
        private synchronized int next() {
            if (stopped || closed) {
                return 0;
            }
            int n = IntStream.rangeClosed(1, wanted).filter(i -> !given.contains(i)).findFirst().orElse(0);
            if (n > 0) {
                given.add(n);
                playing++;
            }
            return n;
        }

        private void reported() {
            List<Run> all;
            synchronized (this) {
                all = List.copyOf(runs.values());
                reported = System.nanoTime();
            }
            report = all.isEmpty() ? null : ProductReport.of(test, all);
        }
    }

    private final CardLibrary library;
    private final ProductTestService service;
    private final RunFiles files;
    private final Executor bots;
    private final int threads;
    private final Map<String, Job> jobs = new LinkedHashMap<>();
    private final List<Job> waiting = new ArrayList<>();
    private Job playing;
    private CompletableFuture<Void> over = CompletableFuture.completedFuture(null);
    private volatile boolean closed;
    private final List<Runnable> listeners = new CopyOnWriteArrayList<>();

    @Autowired
    private Products products;

    @Autowired
    private CustomCards customs;

    @Autowired
    private User user;

    public ProductTests(CardLibrary library, ProductTestService service, RunFiles files, Trials trials) {
        this.library = library;
        this.service = service;
        this.files = files;
        this.bots = trials.games();
        this.threads = trials.threads();
    }

    /** What was running when the app went down goes on. */
    @Override
    public void afterPropertiesSet() throws Exception {
        Set<String> there = new HashSet<>(service.uuids());
        for (String of : files.tests()) {
            if (!there.contains(of)) {
                files.clear(of);
            }
        }
        for (StoredProductTest t : service.running()) {
            try {
                open(new Job(t));
            } catch (Exception e) {
                log.error("The test {} can't go on", t.getUuid(), e);
                service.keep(t.getUuid(), State.STOPPED, t.getDone(), null, "It could not go on after the server was started again: " + e.getMessage());
            }
        }
    }

    @Override
    public void destroy() {
        CompletableFuture<Void> last;
        synchronized (this) {
            closed = true;
            last = over;
        }
        try {
            last.get(20, TimeUnit.SECONDS);
        } catch (Exception e) {
            log.warn("The test being played did not end in time: {}", e.toString());
        }
    }

    private ProductRuns test(TestSheet sheet) {
        return new ProductRuns(sheet.product(), customs.game(sheet.cards()).registry(), sheet.setup());
    }

    // ---- asked on a page --------------------------------------------------------------------------------------------

    /** About how long so many games take when nothing else is played. */
    public double seconds(int games, DeckTrial.Bot bot) {
        return games * (bot == DeckTrial.Bot.RULES ? RULES_SECONDS : LOOKAHEAD_SECONDS) / threads;
    }

    /** @param listener called on any thread when a test goes on, waits or ends */
    public Registration listen(Runnable listener) {
        listeners.add(listener);
        return () -> listeners.remove(listener);
    }

    private void tell() {
        for (Runnable l : listeners) {
            try {
                l.run();
            } catch (RuntimeException e) {
                log.debug("A page was not told of a test: {}", e.toString());
            }
        }
    }

    /** A test of the current user, null for any other. */
    public Shown look(String uuid) throws Exception {
        StoredProductTest t = service.own(uuid);
        return t == null ? null : shown(t);
    }

    /** The current user's tests of a product, the last one first; of all products for null. */
    public List<Shown> of(String product) throws Exception {
        return service.own().stream().filter(t -> product == null || t.getProduct().equals(product)).map(this::shown).toList();
    }

    private Shown shown(StoredProductTest t) {
        Job j;
        boolean now;
        boolean waits;
        synchronized (this) {
            j = jobs.get(t.getUuid());
            now = j != null && j == playing && !j.stopped;
            waits = j != null && waiting.contains(j);
        }
        return new Shown(t, j == null ? t.getDone() : j.done(), j == null ? t.report() : j.report, now, waits);
    }

    /**
     * Tests a product the current user can open, with the cards they may use.
     *
     * @throws IllegalArgumentException saying why it can't be tested
     */
    public StoredProductTest start(Request r) throws Exception {
        if (r.runs < 1 || r.runs > MOST_RUNS) {
            throw new IllegalArgumentException("A test has 1 to " + MOST_RUNS + " drafts.");
        }
        ProductRuns.Setup s = r.setup;
        if (s.each() < 1 || s.each() > 30) {
            throw new IllegalArgumentException("Each player opens 1 to 30 boosters.");
        }
        room();
        Products.Shown of = products.find(r.product);
        if (of == null) {
            throw new IllegalArgumentException("The product is not there any more, or it isn't shared with you.");
        }
        List<String> problems = of.contents().plan().problems(products.stock());
        if (!problems.isEmpty()) {
            throw new IllegalArgumentException(String.join(" ", problems));
        }
        Product product = products.product(r.product);
        if ((long) s.players() * s.each() > product.most()) {
            throw new IllegalArgumentException("There are cards for " + product.most() + " boosters; " + s.players() + " players with " + s.each() + " each need " + s.players() * s.each() + ".");
        }
        List<Integer> cards = List.copyOf(product.expected(s.players() * s.each()).keySet());
        CardRegistry registry = products.stock().registry();
        if (cards.stream().noneMatch(c -> registry.get(c).traits().crypt()) || cards.stream().allMatch(c -> registry.get(c).traits().crypt())) {
            throw new IllegalArgumentException("Nobody could build a deck: the boosters need crypt cards and library cards.");
        }
        Map<Integer, String> scripts = customs.game(user, List.of(new Deck("", cards, List.of()))).scripts();
        TestSheet sheet = TestSheet.of(s, product, scripts);
        test(sheet); // refuses what is no test
        StoredProductTest t = service.own(service.create(of.id(), of.name(), r.runs, sheet).getUuid());
        open(new Job(t));
        return t;
    }

    private void room() {
        synchronized (this) {
            if (jobs.values().stream().filter(j -> j.user.equals(user.getId()) && !j.stopped).count() >= MOST_OPEN) {
                throw new IllegalArgumentException("You have " + MOST_OPEN + " tests running or waiting already: stop one first.");
            }
        }
    }

    /** Stops a test of the current user: the drafts being played are given up, those that are over stay. */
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
        keep(j, State.STOPPED);
        tell();
    }

    /** Carries on a stopped test of the current user, or plays more of a finished one. */
    public void carryOn(String uuid, int runs) throws Exception {
        StoredProductTest t = mine(uuid);
        synchronized (this) {
            if (jobs.containsKey(uuid)) {
                throw new IllegalArgumentException("The test is just being stopped: try again in a moment.");
            }
        }
        if (runs > MOST_RUNS) {
            throw new IllegalArgumentException("A test has 1 to " + MOST_RUNS + " drafts.");
        }
        if (t.getDone() > 0 && !files.there(uuid)) {
            throw new IllegalArgumentException("The drafts of this test are not kept any more: start a new one.");
        }
        room();
        if (runs > t.getRuns()) {
            service.more(uuid, runs);
        }
        Job j = new Job(service.own(uuid));
        keep(j, State.RUNNING);
        open(j);
    }

    /** Removes a test of the current user with its runs. */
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
        files.clear(uuid);
        tell();
    }

    private StoredProductTest mine(String uuid) throws Exception {
        StoredProductTest t = service.own(uuid);
        if (t == null) {
            throw new IllegalArgumentException("The test is not there any more, or it is not yours.");
        }
        return t;
    }

    // ---- its runs ---------------------------------------------------------------------------------------------------

    /**
     * The runs of a test of the current user to be looked at.
     *
     * @param runs by their numbers; empty when they are not kept any more
     */
    public record Kept(StoredProductTest stored, ProductRuns test, Map<Integer, Run> runs) {
    }

    public Kept runs(String uuid) throws Exception {
        StoredProductTest t = mine(uuid);
        Job j;
        synchronized (this) {
            j = jobs.get(uuid);
        }
        if (j != null) {
            synchronized (j) {
                return new Kept(t, j.test, new TreeMap<>(j.runs));
            }
        }
        return new Kept(t, test(t.sheet()), files.read(uuid));
    }

    public static String id(String test, int run, int round, int table) {
        return test + "/d" + run + "-r" + round + "-t" + table;
    }

    /** Whether an id is that of a game of a test. */
    public static boolean isGame(String id) {
        return id.matches("[\\w-]+/d\\d{1,4}-r\\d-t\\d");
    }

    /**
     * A game of a run, played again by the same bots with the same decks: it is not kept.
     *
     * @param id as {@link #id} makes it
     * @throws IllegalArgumentException when there is none, or it would be another game now
     */
    public SavedGame game(String id) throws Exception {
        String[] f = id.split("/d|-r|-t");
        if (!isGame(id)) {
            throw new IllegalArgumentException("There is no such game.");
        }
        Kept k = runs(f[0]);
        Run r = k.runs.get(Integer.parseInt(f[1]));
        if (r == null) {
            throw new IllegalArgumentException("That draft is not kept any more.");
        }
        int round = Integer.parseInt(f[2]);
        int table = Integer.parseInt(f[3]);
        Event event = k.test.event(r.number(), r.results());
        EventGame.Played g = k.test.again(r, round, table);
        if (!g.result().equals(event.result(round, table))) {
            throw new IllegalArgumentException("The cards or the bots have changed since this test was played: the game would be another one now.");
        }
        Event.Table t = event.tables(round).stream().filter(x -> x.table() == table).findFirst().orElseThrow();
        List<Deck> decks = t.seats().stream().map(p -> r.players().get(p).deck(p)).toList();
        ProductRuns.Setup s = k.test.setup();
        List<Bot> all = java.util.Collections.nCopies(decks.size(), s.bot() == DeckTrial.Bot.RULES ? Bot.RULES : Bot.LOOKAHEAD);
        return new SavedGame(id, k.stored.getName() + ", draft " + r.number() + ", " + (event.last(round) ? "final" : "round " + round + ", table " + table), Instant.now(), library.registry().version(),
                t.seed(), -1, decks, all, g.game().answers(), null, true, true, false, List.of(), k.stored.sheet().cards())
                .draft(s.draft()).turns(event.plan().turns(decks.size())).recursions(k.test.rules().recursions());
    }

    // ---- one after the other ----------------------------------------------------------------------------------------

    private void open(Job j) {
        synchronized (this) {
            if (closed) {
                return;
            }
            jobs.put(j.uuid, j);
            waiting.add(j);
            j.run = Runs.run(RUN, j::label).owner(j.user).currentPage().quiet().onStop(() -> halt(j.uuid, null)).start();
            j.run.setOnOpen(() -> UI.getCurrent().navigate("product-tests/" + j.uuid));
        }
        turn();
        tell();
    }

    /** The next test begins, when none is being played. */
    private void turn() {
        Job j;
        synchronized (this) {
            if (closed || playing != null || waiting.isEmpty()) {
                return;
            }
            j = waiting.removeFirst();
            playing = j;
            over = new CompletableFuture<>();
        }
        fill(j);
    }

    /** Gives the threads what they can take, and ends the test when nothing is left to play. */
    private void fill(Job j) {
        while (true) {
            int n;
            synchronized (j) {
                n = j.playing < threads ? j.next() : 0;
                if (n == 0 && j.playing > 0) {
                    return;
                }
            }
            if (n == 0) {
                end(j);
                return;
            }
            try {
                bots.execute(() -> play(j, n));
            } catch (RuntimeException e) { // the threads are gone
                synchronized (j) {
                    j.playing--;
                    j.stopped = true;
                }
            }
        }
    }

    private void play(Job j, int number) {
        boolean kept = false;
        try {
            Run r = j.test.run(number, () -> !closed && !j.stopped);
            if (r != null && !j.gone) {
                files.add(j.uuid, r);
                synchronized (j) {
                    j.runs.put(number, r);
                    kept = j.runs.size() == 1 || System.nanoTime() - j.reported > REPORT_NANOS;
                    if (kept) {
                        j.reported = System.nanoTime(); // nobody else begins to count
                    }
                }
            }
        } catch (Throwable e) {
            log.error("Draft {} of the test {} broke off", number, j.uuid, e);
            synchronized (this) {
                j.problem = "Draft " + number + " broke off: " + e.getMessage();
                j.stopped = true;
            }
        }
        if (kept && !j.stopped) {
            try {
                j.reported();
                keep(j, State.RUNNING);
                Runs.Run run = j.run;
                if (run != null) {
                    run.relabel();
                    run.touch();
                }
                tell();
            } catch (RuntimeException e) {
                log.warn("How far the test {} is could not be kept: {}", j.uuid, e.toString());
            }
        }
        synchronized (j) {
            j.playing--;
        }
        fill(j);
    }

    private void keep(Job j, State state) {
        if (j.gone) {
            return;
        }
        try {
            service.keep(j.uuid, state, j.done(), j.report, j.problem);
        } catch (Exception e) {
            throw new IllegalStateException("how far the test is could not be kept", e);
        }
    }

    /** Nothing of it is being played any more. */
    private void end(Job j) {
        CompletableFuture<Void> last;
        Runs.Run run;
        synchronized (this) {
            if (playing != j) {
                return; // another thread was first
            }
            playing = null;
            last = over;
            run = j.run;
            j.run = null;
        }
        boolean finished = j.done() >= j.wanted;
        try {
            if (!j.gone) {
                j.reported();
                keep(j, finished ? State.FINISHED : closed && !j.stopped ? State.RUNNING : State.STOPPED);
                if (finished) {
                    for (String old : service.old(j.user, KEPT)) {
                        files.clear(old);
                    }
                }
            }
        } catch (Exception e) {
            log.error("The end of the test {} could not be kept", j.uuid, e);
        } finally {
            synchronized (this) {
                jobs.remove(j.uuid);
            }
            if (run != null) {
                run.end(finished ? Runs.Outcome.FINISHED : j.problem != null ? Runs.Outcome.FAILED : Runs.Outcome.STOPPED);
            }
            last.complete(null);
        }
        turn();
        tell();
    }
}
