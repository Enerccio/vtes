package com.github.enerccio.vtes.app.trials;

import com.github.enerccio.llm.commons.domain.security.model.User;
import com.github.enerccio.llm.commons.domain.service.run.Runs;
import com.github.enerccio.vtes.app.cards.CustomCards;
import com.github.enerccio.vtes.app.decks.Cards;
import com.github.enerccio.vtes.app.decks.DeckService;
import com.github.enerccio.vtes.app.decks.DeckShelf;
import com.github.enerccio.vtes.app.decks.Known;
import com.github.enerccio.vtes.app.decks.StoredDeck;
import com.github.enerccio.vtes.app.decks.StoredDeckVersion;
import com.github.enerccio.vtes.app.replay.CardLibrary;
import com.github.enerccio.vtes.app.replay.CardLibrary.DeckOption;
import com.github.enerccio.vtes.bots.DeckPlan;
import com.github.enerccio.vtes.bots.DeckTrial;
import com.github.enerccio.vtes.bots.TrialReport;
import com.github.enerccio.vtes.engine.CardRegistry;
import com.github.enerccio.vtes.engine.Deck;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.shared.Registration;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.DisposableBean;
import org.springframework.beans.factory.InitializingBean;
import org.springframework.beans.factory.annotation.Autowired;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executor;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import java.util.stream.Stream;

/**
 * Plays the users' trials of decks ({@link DeckTrial}) in the background, whether their page is open or not. All of them share a
 * few threads, a game each in turn; a user's trials go one after the other. What a trial found is kept by {@link TrialService}.
 * While it is open a trial is a run of the platform ({@link Runs}): every page of its user shows it with Stop, and deleting the
 * deck stops it.
 */
public class Trials implements InitializingBean, DisposableBean {

    private static final Logger log = LoggerFactory.getLogger(Trials.class);

    /** The id of the runs of the platform that are trials. */
    public static final String RUN = "deck-trial";
    /** The most games of a trial; a comparison plays them with both versions. */
    public static final int MOST_GAMES = 5000;
    /** The most trials of a user that are open at a time. */
    static final int MOST_OPEN = 5;
    /** What is kept of the words for a change. */
    private static final int MOST_WORDS = 2000;
    private static final long TELL_NANOS = TimeUnit.MILLISECONDS.toNanos(700);
    private static final long RELABEL_NANOS = TimeUnit.SECONDS.toNanos(3);

    /** The decks to play against. */
    public enum Field {
        PRECONS("Preconstructed decks"),
        TOURNAMENT("Tournament decks"),
        OWN("My decks");

        private final String label;

        Field(String label) {
            this.label = label;
        }

        public String label() {
            return label;
        }
    }

    /**
     * What to play.
     *
     * @param deck    the deck's id, as in {@link DeckShelf}
     * @param version the version of it, null for the last one
     * @param against the version to compare it with, or null
     * @param proposed the version's cards with a change nobody has saved, to be compared with the version as it is; or null
     */
    public record Request(String deck, Integer version, Integer against, Cards proposed, Set<Field> field, int games, DeckTrial.Bot bot) {

        public Request {
            if (against != null && proposed != null) {
                throw new IllegalArgumentException("a change is compared with the version it is of");
            }
        }

        public Request(String deck, Integer version, Integer against, Set<Field> field, int games, DeckTrial.Bot bot) {
            this(deck, version, against, null, field, games, bot);
        }
    }

    /** A trial that is not over. */
    public final class Job {
        private final StoredTrial stored;
        private final String deckId;
        private final String title;
        private final Long user;
        private final DeckTrial trial;
        private final CompletableFuture<Void> over = new CompletableFuture<>();
        private final AtomicLong told = new AtomicLong();
        private final AtomicLong relabelled = new AtomicLong();
        private Runs.Run run;
        private volatile long started;
        private volatile boolean stopped;

        private Job(StoredTrial stored, String deckId, String title, Long user, DeckTrial trial) {
            this.stored = stored;
            this.deckId = deckId;
            this.title = title;
            this.user = user;
            this.trial = trial;
        }

        /** What is known of it already: the deck's version, the field and so on. */
        public StoredTrial stored() {
            return stored;
        }

        /** Whether it is being played, not waiting for another trial of its user. */
        public boolean playing() {
            return started != 0;
        }

        public boolean stopping() {
            return stopped;
        }

        public int finished() {
            return trial.finished();
        }

        /** What it has found so far. */
        public TrialReport report() {
            return trial.report();
        }

        /** The seconds it will still take at the pace so far, -1 while that isn't known. */
        public long secondsLeft() {
            int done = finished();
            return done < 5 || started == 0 ? -1 : Math.round((System.nanoTime() - started) / 1e9 / done * (stored.getGames() - done));
        }

        /** Ends it with the games played until now. */
        public void stop() {
            stopped = true;
            trial.stop();
            if (!playing()) {
                Trials.this.stopWaiting(this);
            }
            tell();
        }

        /** Done when its result is kept. */
        public CompletableFuture<Void> over() {
            return over;
        }

        private String label() {
            return "Testing " + title + (playing() ? ": " + finished() + " of " + stored.getGames() + " games" : ", waiting for your other test");
        }

        private void progress() {
            long now = System.nanoTime();
            long last = told.get();
            if (now - last > TELL_NANOS && told.compareAndSet(last, now)) {
                tell();
            }
            last = relabelled.get();
            if (now - last > RELABEL_NANOS && relabelled.compareAndSet(last, now)) {
                run.relabel();
                synchronized (jobs) {
                    jobs.forEach(j -> j.run.touch()); // the waiting ones too: a run without a sign of life is taken for a dead one
                }
            }
        }
    }

    private final CardLibrary library;
    private final int threads;
    private final ExecutorService pool;
    /** The open trials of all users, the oldest first. */
    private final List<Job> jobs = new ArrayList<>();
    private final List<Runnable> listeners = new CopyOnWriteArrayList<>();
    /** The games a second all threads together play, by the trials so far (until there is one: as measured on a laptop). */
    private final Map<DeckTrial.Bot, Double> speed = new EnumMap<>(DeckTrial.Bot.class);

    @Autowired
    private DeckService decks;

    @Autowired
    private DeckShelf shelf;

    @Autowired
    private CustomCards customs;

    @Autowired
    private TrialService trials;

    @Autowired
    private User user;

    /** @param threads how many games are played at a time, for all users; blank for half of the machine's cores */
    public Trials(CardLibrary library, String threads) {
        this.library = library;
        this.threads = threads == null || threads.isBlank() ? Math.max(1, Runtime.getRuntime().availableProcessors() / 2)
                : Math.max(1, Integer.parseInt(threads.strip()));
        this.pool = Executors.newFixedThreadPool(this.threads, Thread.ofPlatform().name("vtes-trial-", 0).daemon(true).priority(Thread.MIN_PRIORITY).factory());
        speed.put(DeckTrial.Bot.RULES, 3.4 * this.threads);
        speed.put(DeckTrial.Bot.LOOKAHEAD, 0.4 * this.threads);
    }

    /** How many threads {@link #games} has. */
    public int threads() {
        return threads;
    }

    /** The threads of the bots' games in the background, for others that play some: together they leave the rest of the machine to the pages. */
    public Executor games() {
        return pool;
    }

    @Override
    public void afterPropertiesSet() throws Exception {
        trials.drop(null);
    }

    /** The open trials keep what they have found. */
    @Override
    public void destroy() {
        List<Job> open;
        synchronized (jobs) {
            open = List.copyOf(jobs);
        }
        open.forEach(Job::stop);
        try {
            CompletableFuture.allOf(open.stream().map(Job::over).toArray(CompletableFuture[]::new)).get(10, TimeUnit.SECONDS);
        } catch (Exception e) {
            log.warn("The open trials did not end in time: {}", e.toString());
        }
        pool.shutdownNow();
    }

    // ---- asked on a page --------------------------------------------------------------------------------------------

    /** How many decks of each kind a deck would be played against. */
    public Map<Field, Integer> sizes(String deck) throws Exception {
        Map<Field, Integer> out = new EnumMap<>(Field.class);
        for (Field f : Field.values()) {
            out.put(f, field(f, deck, customs.of(user)).size());
        }
        return out;
    }

    /** About how many seconds that many games take, when no other trial is played. */
    public double seconds(int games, DeckTrial.Bot bot) {
        synchronized (speed) {
            return games / speed.get(bot);
        }
    }

    /** The open trials of the current user for a deck. */
    public List<Job> open(String deck) {
        synchronized (jobs) {
            return jobs.stream().filter(j -> j.user.equals(user.getId()) && j.deckId.equals(deck)).toList();
        }
    }

    /** @param listener called on any thread when an open trial goes on, starts or ends */
    public Registration listen(Runnable listener) {
        listeners.add(listener);
        return () -> listeners.remove(listener);
    }

    private void tell() {
        for (Runnable l : listeners) {
            try {
                l.run();
            } catch (RuntimeException e) {
                log.debug("A page was not told of a trial: {}", e.toString());
            }
        }
    }

    /**
     * Starts a trial for the current user, of a deck they may see.
     *
     * @throws IllegalArgumentException saying why it can't be played
     */
    public Job start(Request r) throws Exception {
        synchronized (jobs) {
            if (jobs.stream().filter(j -> j.user.equals(user.getId())).count() >= MOST_OPEN) {
                throw new IllegalArgumentException("you have " + MOST_OPEN + " tests waiting already");
            }
        }
        if (r.games() < 1 || r.games() > MOST_GAMES) {
            throw new IllegalArgumentException("a test has 1 to " + MOST_GAMES + " games");
        }
        StoredTrial t = new StoredTrial();
        DeckOption bundled = shelf.bundled(r.deck());
        String name;
        StoredDeck held = null;
        DeckTrial.Entrant tested;
        DeckTrial.Entrant other = null;
        CardRegistry registry;
        if (bundled != null) {
            if (!bundled.playable()) {
                throw new IllegalArgumentException("the deck can't be played: " + bundled.problem());
            }
            name = bundled.name();
            t.setBundled(name);
            Cards cards = Cards.of(bundled.deck(), List.of());
            Known known = known(List.of(cards), r);
            registry = registry(List.of(cards), r);
            t.setCards(cards.fingerprint(registry));
            Deck changed = r.proposed() == null ? null : proposed(t, cards, r.proposed(), name, known);
            DeckPlan plan = plan(library.plan(name), changed == null ? List.of(bundled.deck()) : List.of(bundled.deck(), changed), registry);
            tested = new DeckTrial.Entrant(bundled.deck(), plan);
            if (changed != null) {
                other = tested;
                tested = new DeckTrial.Entrant(changed, plan);
            }
        } else {
            DeckService.Shelved s = decks.visible(r.deck());
            if (s == null) {
                throw new IllegalArgumentException("the deck is not there any more, or it is not shared with you");
            }
            held = s.deck();
            name = held.getName();
            List<StoredDeckVersion> versions = decks.versions(r.deck());
            StoredDeckVersion v = version(versions, r.version() == null ? versions.getFirst().getNumber() : r.version());
            StoredDeckVersion w = r.against() == null ? null : version(versions, r.against());
            // the plan knows the cards of every version, so it goes on after an edit and serves both sides of a comparison
            List<Cards> all = versions.stream().map(StoredDeckVersion::cards).toList();
            Known known = known(all, r);
            registry = registry(all, r);
            List<Deck> lists = new ArrayList<>(all.stream().map(x -> x.deck(held(s), known.registry())).toList());
            Deck changed = r.proposed() == null ? null : proposed(t, v.cards(), r.proposed(), held(s), known);
            if (changed != null) {
                lists.add(changed);
            }
            DeckPlan plan = plan(held.getPlan(), lists, registry);
            t.setDeck(held);
            t.setVersion(v.getNumber());
            t.setAgainst(w == null ? null : w.getNumber());
            t.setCards(v.cards().fingerprint(registry));
            tested = new DeckTrial.Entrant(playable(v, held(s), known), plan);
            other = w == null ? null : new DeckTrial.Entrant(playable(w, held(s), known), plan);
            if (changed != null) {
                other = tested;
                tested = new DeckTrial.Entrant(changed, plan);
            }
        }
        List<DeckTrial.Entrant> field = new ArrayList<>();
        for (Field f : Field.values()) {
            if (r.field().contains(f)) {
                field.addAll(field(f, r.deck(), registry));
            }
        }
        if (field.isEmpty()) {
            throw new IllegalArgumentException("there is no deck to play against");
        }
        t.setField(String.join(", ", java.util.Arrays.stream(Field.values()).filter(r.field()::contains).map(Field::label).toList()));
        t.setBot(r.bot());
        t.setGames(r.games());
        t.setSeed(ThreadLocalRandom.current().nextLong(1, 1_000_000_000));
        DeckTrial trial = new DeckTrial(registry, new DeckTrial.Setup(tested, other, field, r.games(), t.getSeed(), r.bot()));
        t = trials.save(t);
        Job job = new Job(t, r.deck(), name, user.getId(), trial);
        job.run = Runs.run(RUN, job::label).owner(job.user).currentPage().quiet().hold(held, Runs.Mode.READ).onStop(job::stop).start();
        job.run.setOnOpen(() -> UI.getCurrent().navigate("decks/" + URLEncoder.encode(r.deck(), StandardCharsets.UTF_8).replace("+", "%20")));
        synchronized (jobs) {
            jobs.add(job);
        }
        if (job.stopped) { // while it was not among the jobs yet
            stopWaiting(job);
        }
        next();
        return job;
    }

    /** What the user knows of the cards of a trial. */
    private Known known(List<Cards> decks, Request r) {
        return customs.known(user, r.proposed() == null ? decks : Stream.concat(decks.stream(), Stream.of(r.proposed())).toList());
    }

    /** The cards of a trial: the official ones and the custom ones that are in it. */
    private CardRegistry registry(List<Cards> decks, Request r) throws Exception {
        List<Cards> all = new ArrayList<>(decks);
        if (r.proposed() != null) {
            all.add(r.proposed());
        }
        if (r.field().contains(Field.OWN)) {
            this.decks.own().forEach(s -> all.add(s.cards()));
        }
        return customs.of(user, all);
    }

    private static String held(DeckService.Shelved s) {
        return s.deck().playingName();
    }

    private static StoredDeckVersion version(List<StoredDeckVersion> of, int number) {
        return of.stream().filter(v -> v.getNumber() == number).findFirst()
                .orElseThrow(() -> new IllegalArgumentException("the deck has no version " + number));
    }

    /** The changed list as a deck; what it changes is kept with the trial. */
    private Deck proposed(StoredTrial t, Cards before, Cards after, String name, Known known) {
        String problem = after.problem(known);
        if (problem != null) {
            throw new IllegalArgumentException("the change can't be played: " + problem);
        }
        List<String> change = after.since(before, known);
        if (change.isEmpty()) {
            throw new IllegalArgumentException("the change changes nothing");
        }
        String text = String.join(", ", change);
        t.setProposal(text.length() <= MOST_WORDS ? text : text.substring(0, MOST_WORDS));
        return after.deck(name, known.registry());
    }

    private Deck playable(StoredDeckVersion v, String name, Known known) {
        String problem = v.cards().problem(known);
        if (problem != null) {
            throw new IllegalArgumentException("version " + v.getNumber() + " can't be played: " + problem);
        }
        return v.cards().deck(name, known.registry());
    }

    private DeckPlan plan(String text, List<Deck> versions, CardRegistry registry) {
        try {
            return text == null || text.isBlank() ? null : DeckPlan.parse(text, versions.getFirst().name(), registry, versions);
        } catch (IllegalArgumentException e) {
            log.warn("The bots play {} without its plan: {}", versions.getFirst().name(), e.getMessage());
            return null;
        }
    }

    private List<DeckTrial.Entrant> field(Field f, String but, CardRegistry registry) throws Exception {
        List<DeckTrial.Entrant> out = new ArrayList<>();
        if (f == Field.OWN) {
            for (DeckService.Shelved s : decks.own()) {
                if (!s.deck().getUuid().equals(but) && s.cards().problem(registry) == null) {
                    Deck d = s.cards().deck(held(s), registry);
                    out.add(new DeckTrial.Entrant(d, plan(s.deck().getPlan(), List.of(d), registry)));
                }
            }
            return out;
        }
        for (DeckOption d : library.decks()) {
            if (d.playable() && CardLibrary.precon(d.name()) == (f == Field.PRECONS) && !DeckShelf.id(d).equals(but)) {
                out.add(new DeckTrial.Entrant(d.deck(), plan(library.plan(d.name()), List.of(d.deck()), registry)));
            }
        }
        return out;
    }

    // ---- played in the background -----------------------------------------------------------------------------------

    /** Starts the first waiting trial of every user who has none being played. */
    private void next() {
        List<Job> starting = new ArrayList<>();
        synchronized (jobs) {
            for (Job j : jobs) {
                if (!j.playing() && !j.stopped && jobs.stream().noneMatch(o -> o.playing() && o.user.equals(j.user))) {
                    j.started = System.nanoTime();
                    starting.add(j);
                }
            }
        }
        for (Job j : starting) {
            j.run.relabel();
            j.trial.start(pool, threads, j::progress).whenComplete((report, failure) -> end(j, report, failure));
        }
        tell();
    }

    private void stopWaiting(Job j) {
        synchronized (jobs) {
            if (j.playing() || !jobs.contains(j)) {
                return;
            }
            j.started = System.nanoTime(); // nobody starts it any more
        }
        end(j, null, null);
    }

    private void end(Job j, TrialReport report, Throwable failure) {
        try {
            if (failure != null) {
                log.error("The trial of {} failed", j.title, failure);
            }
            if (report == null || report.games() + report.failed() == 0) {
                trials.drop(j.stored.getUuid());
            } else {
                boolean all = report.games() + report.failed() == report.asked();
                trials.end(j.stored.getUuid(), all ? StoredTrial.State.FINISHED : StoredTrial.State.STOPPED, report);
                if (report.failed() > 0) {
                    log.warn("{} games of the trial of {} broke off: {}", report.failed(), j.title, report.errors());
                }
                int games = j.finished() * (j.trial.setup().other() == null ? 1 : 2);
                if (games >= 50) {
                    double now = games / ((System.nanoTime() - j.started) / 1e9);
                    synchronized (speed) {
                        speed.merge(j.stored.getBot(), now, (a, b) -> (a + b) / 2);
                    }
                }
            }
        } catch (Exception e) {
            log.error("What the trial of {} found could not be kept", j.title, e);
        } finally {
            synchronized (jobs) {
                jobs.remove(j);
            }
            j.run.end(failure != null ? Runs.Outcome.FAILED : j.stopped ? Runs.Outcome.STOPPED : Runs.Outcome.FINISHED);
            j.over.complete(null);
            next();
        }
    }
}
