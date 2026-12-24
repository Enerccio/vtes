package com.github.enerccio.vtes.app.assistant;

import com.github.enerccio.llm.commons.bound.ThreadCopyRequestAttributes;
import com.github.enerccio.llm.commons.domain.model.impl.AI;
import com.github.enerccio.llm.commons.domain.security.model.User;
import com.github.enerccio.llm.commons.domain.service.AIService;
import com.github.enerccio.llm.commons.domain.service.InferenceException;
import com.github.enerccio.llm.commons.domain.service.InferenceServices;
import com.github.enerccio.llm.commons.domain.service.run.Runs;
import com.github.enerccio.vtes.app.cards.CustomCards;
import com.github.enerccio.vtes.app.decks.Cards;
import com.github.enerccio.vtes.app.decks.CollectionService;
import com.github.enerccio.vtes.app.decks.DeckService;
import com.github.enerccio.vtes.app.decks.DeckShelf;
import com.github.enerccio.vtes.app.decks.StoredDeckVersion;
import com.github.enerccio.vtes.app.play.ClaudeAccess;
import com.github.enerccio.vtes.app.play.Models;
import com.github.enerccio.vtes.app.play.PlatformModels;
import com.github.enerccio.vtes.app.replay.CardLibrary;
import com.github.enerccio.vtes.app.replay.CardLibrary.DeckOption;
import com.github.enerccio.vtes.app.suggestions.WinningDeckArchive;
import com.github.enerccio.vtes.app.trials.Trials;
import com.github.enerccio.vtes.bots.llm.LlmClient;
import com.github.enerccio.vtes.bots.llm.LlmClient.LlmException;
import com.github.enerccio.vtes.bots.llm.Prompts;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.shared.Registration;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.DisposableBean;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.context.request.RequestAttributes;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import java.util.function.Supplier;
import java.util.stream.Stream;

/**
 * The assistant of the deck pages: answers a user's questions about a deck and writes full reviews of one, in the background, whether
 * the page is open or not. The model works with {@link AssistantTools}: it can propose a change, never make one. What is said is kept
 * by {@link TalkService}. While it works it is a run of the platform ({@link Runs}): every page of its user shows it with Stop, and
 * deleting the deck stops it.
 */
public class Assistant implements DisposableBean {

    private static final Logger log = LoggerFactory.getLogger(Assistant.class);

    /** The id of the runs of the platform that are the assistant's. */
    public static final String RUN = "deck-assistant";
    /** The games the bots may play for a conversation, both sides of a pair counted. */
    public static final int TALK_GAMES = 4_000;
    /** The games for a review. */
    public static final int REVIEW_GAMES = 10_000;
    /** The longest question. */
    public static final int QUESTION = 4_000;
    private static final int TALK_CALLS = 30;
    private static final int REVIEW_CALLS = 90;
    /** What a user may have it work on at a time. */
    static final int MOST_OPEN = 3;
    private static final int ANSWER = 20_000;
    private static final int TRIES = 3;

    /** Who answers: an AI of the platform by its id, or Claude through the program on the server, on the login of whoever runs it. */
    public record Choice(String ai) {
        public static final Choice CLAUDE = new Choice(null);

        boolean claude() {
            return ai == null;
        }
    }

    /** Makes a thread the user's while it is open. */
    interface Scope {
        AutoCloseable enter();
    }

    /** A question that is being answered, or a review being written. */
    public final class Work implements AssistantTools.Host, LlmClient.Listener {
        private final StoredTalk.Kind kind;
        private final String deckId;
        private final Long user;
        private final Scope scope;
        private final Integer version;
        private final String title;
        private final String question;
        private final String model;
        /** The conversation it belongs to; null for a review. */
        private final String talk;
        private final int turn;
        private final List<String> steps = new CopyOnWriteArrayList<>();
        private final StringBuilder text = new StringBuilder();
        private final CompletableFuture<StoredTalk> over = new CompletableFuture<>();
        private final long began = System.nanoTime();
        private volatile Talk now;
        private volatile Trials.Job testing;
        private volatile LlmClient client;
        private volatile boolean stopped;
        private volatile String report;
        private volatile String failure;
        private Runs.Run run;

        private Work(StoredTalk.Kind kind, String deckId, Integer version, Seen deck, String question, String model, StoredTalk stored) {
            this.kind = kind;
            this.deckId = deckId;
            this.version = version;
            this.user = Assistant.this.user.getId();
            this.scope = scope();
            this.title = deck.name();
            this.question = question;
            this.model = model;
            this.talk = stored == null ? null : stored.getUuid();
            this.now = stored == null ? Talk.EMPTY : stored.talk();
            this.turn = now.turns().size();
        }

        public StoredTalk.Kind kind() {
            return kind;
        }

        /** Whether it is that user's, about that deck. */
        public boolean about(Long user, String deck) {
            return this.user.equals(user) && deckId.equals(deck);
        }

        public String question() {
            return question;
        }

        /** The id of the conversation, null for a review. */
        public String talk() {
            return talk;
        }

        /** What was looked up so far, in words. */
        public List<String> steps() {
            return List.copyOf(steps);
        }

        /** The answer as far as it is written. */
        public String text() {
            synchronized (text) {
                return clean(text.toString());
            }
        }

        /** The proposals and tests until now; of a conversation with those of the questions before. */
        public Talk now() {
            return now;
        }

        /** The test being played for it, or null. */
        public Trials.Job job() {
            return testing;
        }

        public boolean stopping() {
            return stopped;
        }

        public long seconds() {
            return (System.nanoTime() - began) / 1_000_000_000L;
        }

        /** Why there is no answer or report, once it is over; null otherwise. */
        public String failure() {
            return failure;
        }

        /** Done when what came of it is kept: the conversation, or the review; null when nothing was. */
        public CompletableFuture<StoredTalk> over() {
            return over;
        }

        /** Ends it with what there is. */
        public void stop() {
            stopped = true;
            Trials.Job j = testing;
            if (j != null) {
                j.stop();
            }
            LlmClient c = client;
            if (c != null) {
                c.close();
            }
            tell(this);
        }

        // ---- what the tools do

        @Override
        public Seen deck() throws Exception {
            return look(deckId, version);
        }

        @Override
        public AutoCloseable asUser() {
            return scope.enter();
        }

        @Override
        public boolean stopped() {
            return stopped;
        }

        @Override
        public void giveUp() {
            failure = "The model went round in circles, looking things up without coming to an end.";
            LlmClient c = client;
            if (c != null) {
                c.close();
            }
        }

        @Override
        public void step(String what) {
            steps.add(what);
            run.relabel();
            tell(this);
        }

        @Override
        public void testing(Trials.Job job) {
            testing = job;
            if (job != null && stopped) {
                job.stop();
            }
            tell(this);
        }

        @Override
        public void tested(Talk.Tested t) throws Exception {
            change(x -> x.with(new Talk.Tested(turn, t.what(), t.change(), t.games(), t.verdict(), t.result(), t.before(), t.after())));
        }

        @Override
        public int games() {
            return Math.max(0, (kind == StoredTalk.Kind.TALK ? TALK_GAMES : REVIEW_GAMES) - now.played());
        }

        @Override
        public int propose(Change change, String reason, List<String> problems) throws Exception {
            int[] number = new int[1];
            change(x -> {
                number[0] = x.proposals().size() + 1;
                return x.with(new Talk.Proposal(number[0], turn, change, reason, problems, Talk.State.OPEN));
            });
            return number[0];
        }

        @Override
        public void report(String markdown) {
            report = markdown;
        }

        private void change(java.util.function.UnaryOperator<Talk> change) throws Exception {
            if (talk == null) {
                now = change.apply(now);
            } else {
                StoredTalk t = talks.change(talk, change);
                if (t == null) {
                    throw new IllegalArgumentException("the conversation is not there any more");
                }
                now = t.talk();
            }
            tell(this);
        }

        // ---- what the model writes

        @Override
        public void begins() {
            synchronized (text) {
                if (!text.isEmpty()) {
                    text.append("\n\n");
                }
            }
        }

        @Override
        public void writes(String piece) {
            synchronized (text) {
                if (text.length() < 2 * ANSWER) {
                    text.append(piece);
                }
            }
            tell(this);
        }

        private String label() {
            List<String> done = steps;
            return (kind == StoredTalk.Kind.TALK ? "Assistant, " : "Review of ") + title + (done.isEmpty() ? "" : ": " + Seen.cut(done.getLast(), 80));
        }
    }

    private final CardLibrary library;
    private final List<Work> works = new ArrayList<>();
    private final List<Consumer<Work>> listeners = new CopyOnWriteArrayList<>();
    private Supplier<Scope> scopes = () -> {
        RequestAttributes page = ThreadCopyRequestAttributes.create();
        return () -> new ThreadCopyRequestAttributes.InRequestScope(page);
    };
    /** What stands for Claude in a test, else null. */
    private Models claude;

    @Autowired
    private DeckService decks;

    @Autowired
    private DeckShelf shelf;

    @Autowired
    private CustomCards customs;

    @Autowired
    private CollectionService collection;

    @Autowired
    private TalkService talks;

    @Autowired
    private Trials trials;

    @Autowired
    private WinningDeckArchive archive;

    @Autowired
    private AIService ais;

    @Autowired
    private InferenceServices inference;

    @Autowired
    private ClaudeAccess access;

    @Autowired
    private User user;

    public Assistant(CardLibrary library) {
        this.library = library;
    }

    /** For tests: who answers instead, and how a thread becomes the user's. */
    void with(Models claude, InferenceServices inference, Supplier<Scope> scopes) {
        this.claude = claude;
        this.inference = inference;
        this.scopes = scopes;
    }

    @Override
    public void destroy() {
        List<Work> open;
        synchronized (works) {
            open = List.copyOf(works);
        }
        open.forEach(Work::stop);
        try {
            CompletableFuture.allOf(open.stream().map(Work::over).toArray(CompletableFuture[]::new)).get(10, TimeUnit.SECONDS);
        } catch (Exception e) {
            log.warn("The assistant's work did not end in time: {}", e.toString());
        }
    }

    // ---- asked on a page ------------------------------------------------------------------------------------------------

    /** The first of a conversation's questions that the model still sees; the ones before it are only shown. */
    public static int remembered(Talk talk) {
        return Briefing.from(talk);
    }

    /** Whether the current user may have Claude answer. */
    public boolean mayUseClaude() {
        return access.allowed();
    }

    /** What the current user has it work on for a deck. */
    public List<Work> open(String deck) {
        synchronized (works) {
            return works.stream().filter(w -> w.user.equals(user.getId()) && w.deckId.equals(deck)).toList();
        }
    }

    /** @param listener called on any thread when a work goes on, starts or ends */
    public Registration listen(Consumer<Work> listener) {
        listeners.add(listener);
        return () -> listeners.remove(listener);
    }

    private void tell(Work w) {
        for (Consumer<Work> l : listeners) {
            try {
                l.accept(w);
            } catch (RuntimeException e) {
                log.debug("A page was not told of the assistant: {}", e.toString());
            }
        }
    }

    /**
     * Asks a question about a deck.
     *
     * @param version the version it is about when that is not the last one, else null
     * @param talk    the conversation it goes on, null to begin one
     * @throws IllegalArgumentException saying why it can't be asked
     * @throws SecurityException        when the user may not use that model
     */
    public Work ask(String deck, Integer version, String talk, Choice who, String question) throws Exception {
        String q = question == null ? "" : question.strip();
        if (q.isEmpty() || q.length() > QUESTION) {
            throw new IllegalArgumentException(q.isEmpty() ? "there is no question" : "the question is longer than " + QUESTION + " characters");
        }
        Models models = models(who);
        Seen seen = look(deck, version);
        StoredTalk stored = talk == null ? null : talks.of(deck, talk);
        if (talk != null && (stored == null || stored.getKind() != StoredTalk.Kind.TALK)) {
            throw new IllegalArgumentException("the conversation is not there any more");
        }
        Work w;
        synchronized (works) {
            free(deck, StoredTalk.Kind.TALK);
            if (stored == null) {
                stored = talks.begin(deck);
            }
            w = new Work(StoredTalk.Kind.TALK, deck, version, seen, q, name(who), stored);
            works.add(w);
        }
        start(w, seen, models);
        return w;
    }

    /** Has a deck reviewed in full; the review is kept with the version it is of. */
    public Work review(String deck, Integer version, Choice who) throws Exception {
        Models models = models(who);
        Seen seen = look(deck, version);
        String problem = seen.cards().problem(seen.known());
        if (problem != null) {
            throw new IllegalArgumentException("the deck can't be played, so it can't be tested: " + problem);
        }
        Work w;
        synchronized (works) {
            free(deck, StoredTalk.Kind.REVIEW);
            // the version is named: the review is of these cards, also when the person goes on editing
            w = new Work(StoredTalk.Kind.REVIEW, deck, seen.number() == 0 ? null : seen.number(), seen, "Full review", name(who), null);
            works.add(w);
        }
        start(w, seen, models);
        return w;
    }

    private void free(String deck, StoredTalk.Kind kind) {
        List<Work> mine = works.stream().filter(w -> w.user.equals(user.getId())).toList();
        if (mine.stream().anyMatch(w -> w.deckId.equals(deck) && w.kind == kind)) {
            throw new IllegalArgumentException(kind == StoredTalk.Kind.TALK ? "it is still answering your last question" : "a review of this deck is being written already");
        }
        if (mine.size() >= MOST_OPEN) {
            throw new IllegalArgumentException("it is working on " + MOST_OPEN + " things for you already");
        }
    }

    /**
     * Puts a proposed change in the deck, as far as this goes without the page: gives the cards with it, for the page to save as a step of
     * its edit.
     *
     * @throws IllegalArgumentException when it doesn't fit the deck any more
     */
    public Cards changed(String deck, String talk, int number) throws Exception {
        Seen seen = look(deck, null);
        if (!seen.mine()) {
            throw new IllegalArgumentException("the deck is not yours");
        }
        return proposal(deck, talk, number).change().on(seen.cards(), seen.known());
    }

    private Talk.Proposal proposal(String deck, String talk, int number) throws Exception {
        StoredTalk t = talks.of(deck, talk);
        Talk.Proposal p = t == null ? null : t.talk().proposals().stream().filter(x -> x.number() == number).findFirst().orElse(null);
        if (p == null) {
            throw new IllegalArgumentException("the change is not there any more");
        }
        if (p.state() != Talk.State.OPEN) {
            throw new IllegalArgumentException("it was " + p.state().name().toLowerCase(Locale.ROOT) + " already");
        }
        return p;
    }

    /** Keeps what the person did with a proposed change; the model learns it with the next question. */
    public void decided(String deck, String talk, int number, boolean applied) throws Exception {
        proposal(deck, talk, number);
        StoredTalk t = talks.change(talk, x -> x.with(number, p -> p.as(applied ? Talk.State.APPLIED : Talk.State.DISCARDED)));
        open(deck).stream().filter(w -> talk.equals(w.talk)).forEach(w -> {
            w.now = t.talk();
            tell(w);
        });
    }

    // ---- the parts --------------------------------------------------------------------------------------------------------

    private AI ai(String uuid) throws Exception {
        return ais.findAllForUser().stream().filter(a -> a.getUuid().equals(uuid)).findFirst()
                .orElseThrow(() -> new IllegalArgumentException("that AI is not there any more, or it is not shared with you"));
    }

    /** Who answers, for the current user. */
    Models models(Choice who) throws Exception {
        if (who == null) {
            throw new IllegalArgumentException("choose who answers");
        }
        if (who.claude()) {
            Models its = access.models();
            return claude == null ? its : claude;
        }
        return new PlatformModels(inference, ai(who.ai()));
    }

    /** What the one who answers is called. */
    String name(Choice who) throws Exception {
        return who.claude() ? "Claude Sonnet" : ai(who.ai()).getName();
    }

    /** What makes a thread the current user's. */
    Scope scope() {
        return scopes.get();
    }

    /** The deck as the current user sees it at this moment. */
    private Seen look(String id, Integer version) throws Exception {
        DeckOption bundled = shelf.bundled(id);
        if (bundled != null) {
            if (!bundled.playable()) {
                throw new IllegalArgumentException("the list can't be read: " + bundled.problem());
            }
            return new Seen(bundled.name(), bundled.name(), library.comments(bundled.name()), null, false, 0, false, Cards.of(bundled.deck(), List.of()),
                    collection.holdings(null), List.of(), customs.known(user, List.of()));
        }
        DeckService.Shelved s = decks.visible(id);
        if (s == null) {
            throw new IllegalArgumentException("the deck is not there any more, or it is not shared with you");
        }
        boolean mine = decks.mine(s.deck());
        List<StoredDeckVersion> versions = mine ? decks.versions(id) : List.of(s.version());
        StoredDeckVersion v = version == null ? s.version() : (mine ? versions : decks.versions(id)).stream().filter(x -> x.getNumber() == version).findFirst()
                .orElseThrow(() -> new IllegalArgumentException("the deck has no version " + version + " any more"));
        return new Seen(s.deck().getName(), s.deck().playingName(), s.deck().getDescription(), s.deck(), mine, v.getNumber(), v.getNumber() != s.version().getNumber(),
                v.cards(), collection.holdings(mine ? id : null), versions,
                customs.known(user, Stream.concat(Stream.of(v), versions.stream()).map(StoredDeckVersion::cards).toList()));
    }

    private void start(Work w, Seen seen, Models models) {
        w.run = Runs.run(RUN, w::label).owner(w.user).currentPage().quiet().hold(seen.stored(), Runs.Mode.READ).onStop(w::stop).start();
        w.run.setOnOpen(() -> UI.getCurrent().navigate("decks/" + URLEncoder.encode(w.deckId, StandardCharsets.UTF_8).replace("+", "%20")));
        tell(w);
        Thread.ofVirtual().name("vtes-assistant").start(() -> {
            try (AutoCloseable _ = w.scope.enter()) {
                work(w, seen, models);
            } catch (Exception e) {
                log.error("The work of the assistant on {} was lost", w.title, e);
                w.failure = "Something went wrong on the server.";
                end(w, null);
            }
        });
    }

    private void work(Work w, Seen seen, Models models) throws Exception {
        boolean review = w.kind == StoredTalk.Kind.REVIEW;
        AssistantTools tools = new AssistantTools(w, review, w.deckId, seen, library, customs, archive, trials, review ? REVIEW_CALLS : TALK_CALLS);
        LlmClient.Usage usage = LlmClient.Usage.NONE;
        try (LlmClient client = models.assistant(Models.Seat.talk(review ? "review" : w.talk), review, review ? Prompts.review() : Prompts.assistant(), tools)) {
            w.client = client;
            if (!review) {
                client.listen(w);
            }
            String message = review ? Briefing.review(seen) : Briefing.question(w.now, seen, w.question);
            log.debug("asked: {}", message);
            try {
                for (int i = 0; i < TRIES && !w.stopped && w.failure == null && (review ? w.report == null : w.text().isEmpty()); i++) {
                    client.ask(message);
                    message = review ? "No report was handed in. Finish it and call submit_report." : "You wrote no answer. Answer the person's question now, in words.";
                }
            } finally {
                usage = client.usage();
            }
        } catch (LlmException e) {
            if (!w.stopped && w.failure == null) {
                log.warn("The assistant broke off on {}: {}", w.title, e.toString());
                w.failure = words(e);
            }
        } catch (RuntimeException e) {
            log.error("The assistant failed on {}", w.title, e);
            w.failure = "Something went wrong on the server.";
        }
        w.client = null;
        tools.end();
        if (w.stopped) {
            w.failure = "Stopped.";
        } else if (w.failure == null && (review ? w.report == null : w.text().isEmpty())) {
            w.failure = review ? "The model handed in no review." : "The model gave no answer.";
        }
        log.debug("answered: {} {} {}", w.failure, review ? w.report : w.text(), usage);
        end(w, review ? keepReview(w, seen) : keepTurn(w, usage));
    }

    private StoredTalk keepTurn(Work w, LlmClient.Usage usage) throws Exception {
        Cards cards = null;
        int number = 0;
        try {
            Seen now = w.deck();
            cards = now.cards();
            number = now.number();
        } catch (IllegalArgumentException e) {
            // the deck is gone, its conversation with it
        }
        Cards seen = cards;
        Talk.Turn turn = new Talk.Turn(w.question, number, w.steps(), Seen.cut(w.text(), ANSWER), w.failure, w.model,
                usage.input() + usage.written() + usage.cached() + usage.output(), System.currentTimeMillis());
        return talks.change(w.talk, t -> t.with(turn, seen == null ? t.seen() : seen));
    }

    private StoredTalk keepReview(Work w, Seen seen) throws Exception {
        return w.report == null ? null : talks.review(w.deckId, seen.number(), seen.cards().fingerprint(seen.registry()), w.model, w.report + played(w.now), w.now);
    }

    /** What was played for a review, as it was measured: written here, not by the model. */
    private static String played(Talk t) {
        StringBuilder b = new StringBuilder("\n\n## Tests played for this review\nWritten by the app, not by the model. Five bots at a table, twelve rounds; what lies within the \u00b1 is no more than chance makes.\n");
        t.tests().forEach(x -> b.append("\n- ").append(x.what()).append(" (").append(x.change() == null ? x.games() + " games" : x.games() / 2 + " pairs of games").append("): ").append(x.result()));
        return t.tests().isEmpty() ? b + "\nNone." : b.toString();
    }

    private void end(Work w, StoredTalk kept) {
        synchronized (works) {
            works.remove(w);
        }
        w.run.end(w.stopped ? Runs.Outcome.STOPPED : w.failure != null ? Runs.Outcome.FAILED : Runs.Outcome.FINISHED);
        w.over.complete(kept);
        tell(w);
    }

    /** What some models write of their thinking is no answer. */
    static String clean(String text) {
        String t = text.replaceAll("(?is)<think(?:ing)?>.*?(</think(?:ing)?>|\\z)", "");
        return t.replaceAll("[\\p{Cntrl}&&[^\\n\\t]]", "").strip();
    }

    /** Why there is no answer, for people. */
    static String words(LlmException e) {
        for (Throwable t = e; t != null; t = t.getCause()) {
            if (t instanceof InferenceException i) {
                String said = i.getProviderMessage() == null ? "" : " It says: " + Seen.cut(i.getProviderMessage(), 300);
                return switch (i.getType()) {
                    case AUTHENTICATION -> "The AI's server doesn't accept the key. Check the key in the AI's settings.";
                    case PERMISSION -> "The AI's server doesn't allow this." + said;
                    case MODEL_NOT_FOUND -> "The AI's server doesn't know the model. Check its name in the AI's settings.";
                    case NOT_FOUND -> "There is no AI at that address. Check it in the AI's settings.";
                    case CONTEXT_OVERFLOW -> "The deck and the conversation don't fit the model's context. Begin a new conversation, or choose a model with more context.";
                    case RATE_LIMIT -> "The AI has no room for more requests now. Try again later." + said;
                    case SERVER -> "The AI's server failed." + said;
                    case TIMEOUT -> "The AI's server didn't answer in time.";
                    case CONNECTION -> "The AI's server can't be reached. It may be off, or its address wrong.";
                    case NOT_AVAILABLE, LIMIT_REACHED -> "This AI isn't available to you now, or you have used up what an administrator allows.";
                    case EXTENSION_UNAVAILABLE -> "The extension this AI needs is not loaded.";
                    case BAD_REQUEST, UNKNOWN -> i.getProviderMessage() != null && i.getProviderMessage().toLowerCase(Locale.ROOT).matches("(?s).*\\b(tools?|functions?)\\b.*")
                            ? "This model can't use tools, which the assistant can't do without. Choose another one." + said : "The AI refused the request." + said;
                };
            }
        }
        String why = String.valueOf(e.getMessage());
        if (why.contains("does not start") || why.contains("does not run")) {
            return "Claude is not installed on the server.";
        }
        return "The model broke off: " + Seen.cut(why, 300);
    }
}
