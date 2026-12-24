package com.github.enerccio.vtes.app.assistant;

import com.github.enerccio.llm.commons.domain.security.model.User;
import com.github.enerccio.llm.commons.domain.service.run.Runs;
import com.github.enerccio.vtes.app.assistant.Assistant.Choice;
import com.github.enerccio.vtes.app.cards.CardGuide;
import com.github.enerccio.vtes.app.cards.CardTries;
import com.github.enerccio.vtes.app.cards.CustomCard;
import com.github.enerccio.vtes.app.cards.CustomCardService;
import com.github.enerccio.vtes.app.cards.ScriptHelp;
import com.github.enerccio.vtes.app.cards.ScriptHelp.Kind;
import com.github.enerccio.vtes.app.play.Models;
import com.github.enerccio.vtes.app.replay.CardLibrary;
import com.github.enerccio.vtes.bots.CardCheck;
import com.github.enerccio.vtes.bots.llm.LlmClient;
import com.github.enerccio.vtes.bots.llm.LlmClient.LlmException;
import com.github.enerccio.vtes.dsl.CardScripts;
import com.github.enerccio.vtes.dsl.Diagnostic;
import com.github.enerccio.vtes.dsl.catalog.Catalog;
import com.github.enerccio.vtes.dsl.catalog.Primitive;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.shared.Registration;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.DisposableBean;
import org.springframework.beans.factory.annotation.Autowired;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import java.util.stream.Collectors;

/**
 * Has a model write or repair the script of a custom card, in the background, one at a time for a user. The model works with {@link CardWriterTools} and
 * changes nothing: what comes of it ({@link Written}) is shown on the card's page, where the designer takes it or not. The last few of each card are kept in
 * memory, until the app ends.
 */
public class CardWriter implements DisposableBean {

    private static final Logger log = LoggerFactory.getLogger(CardWriter.class);

    /** The id of these runs of the platform. */
    public static final String RUN = "card-writer";
    /** The longest request. */
    public static final int REQUEST = 4_000;
    private static final int KEPT = 4;
    private static final int KEPT_CARDS = 200;
    private static final int ANSWER = 8_000;
    /** How much of an earlier answer the model sees. */
    private static final int EARLIER = 1_200;
    private static final int TRIES = 3;

    /**
     * What came of a request.
     *
     * @param request what the designer asked for
     * @param from    the script it was about
     * @param answer  the model's words
     * @param script  what it proposes, null when it only answered
     * @param missing what the script doesn't do, as the model says
     * @param report  what the test table made of the script, null when it was not tested
     * @param steps   what was looked up and tried, in words
     * @param failure why there is no answer, else null
     */
    public record Written(String request, String from, String answer, String script, List<String> missing, List<Diagnostic> warnings, CardCheck.Report report, List<String> steps,
                          String failure, String model, long tokens) {
    }

    /** A request being worked on. */
    public final class Work implements CardWriterTools.Host, LlmClient.Listener {
        private final Long user;
        private final String card;
        private final String name;
        private final String request;
        private final String from;
        private final String model;
        private final List<String> steps = new CopyOnWriteArrayList<>();
        private final StringBuilder text = new StringBuilder();
        private final CompletableFuture<Written> over = new CompletableFuture<>();
        private volatile LlmClient client;
        private volatile CardWriterTools.Handed handed;
        private volatile boolean stopped;
        private volatile String failure;
        private Runs.Run run;

        private Work(CustomCard card, String request, String model) {
            this.user = CardWriter.this.user.getId();
            this.card = card.getUuid();
            this.name = card.getName();
            this.from = card.getDraft();
            this.request = request;
            this.model = model;
        }

        /** Whether it is that user's, about that card. */
        public boolean about(Long user, String card) {
            return this.user.equals(user) && this.card.equals(card);
        }

        public String request() {
            return request;
        }

        public List<String> steps() {
            return List.copyOf(steps);
        }

        /** What the model has written in words so far. */
        public String text() {
            synchronized (text) {
                return Assistant.clean(text.toString());
            }
        }

        public boolean stopping() {
            return stopped;
        }

        public CompletableFuture<Written> over() {
            return over;
        }

        public void stop() {
            stopped = true;
            close();
            tell(this);
        }

        private void close() {
            LlmClient c = client;
            if (c != null) {
                c.close();
            }
        }

        @Override
        public boolean stopped() {
            return stopped;
        }

        @Override
        public void giveUp() {
            failure = "The model went round in circles without coming to a script.";
            close();
        }

        @Override
        public void step(String what) {
            steps.add(what);
            run.relabel();
            tell(this);
        }

        @Override
        public void handOver(CardWriterTools.Handed script) {
            handed = script;
        }

        @Override
        public void begins() {
            synchronized (text) {
                text.setLength(0); // what it said between its calls is no answer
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
            return "Script of " + name + (steps.isEmpty() ? "" : ": " + Seen.cut(steps.getLast(), 80));
        }
    }

    private final CardLibrary library;
    private final ScriptHelp help;
    private final CardTries tries;
    private final List<Work> works = new ArrayList<>();
    private final List<Consumer<Work>> listeners = new CopyOnWriteArrayList<>();
    /** What came of the last requests, by user and card. */
    private final Map<String, List<Written>> kept = Collections.synchronizedMap(new LinkedHashMap<>(16, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, List<Written>> eldest) {
            return size() > KEPT_CARDS;
        }
    });
    private Set<Integer> hidden = Set.of();
    private String prompt;

    @Autowired
    private Assistant assistant;

    @Autowired
    private CustomCardService cards;

    @Autowired
    private User user;

    public CardWriter(CardLibrary library, ScriptHelp help, CardTries tries) {
        this.library = library;
        this.help = help;
        this.tries = tries;
    }

    /** For measuring: official cards that the model can't find. */
    void hide(Set<Integer> cards) {
        hidden = Set.copyOf(cards);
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
            log.warn("The card writer's work did not end in time: {}", e.toString());
        }
    }

    /** What the current user has it work on for a card, null for nothing. */
    public Work open(String card) {
        synchronized (works) {
            return works.stream().filter(w -> w.about(user.getId(), card)).findFirst().orElse(null);
        }
    }

    /** What came of the current user's last requests for a card, the last one last. */
    public List<Written> written(String card) {
        return kept.getOrDefault(key(user.getId(), card), List.of());
    }

    private static String key(Long user, String card) {
        return user + " " + card;
    }

    /** Forgets the requests about a card. */
    public void forget(String card) {
        kept.remove(key(user.getId(), card));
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
                log.debug("A page was not told of the card writer: {}", e.toString());
            }
        }
    }

    /**
     * Has the draft of a card written or changed.
     *
     * @throws IllegalArgumentException saying why it can't be
     * @throws SecurityException        when the user may not use that model
     */
    public Work ask(String card, Choice who, String request) throws Exception {
        String q = request == null ? "" : request.strip();
        if (q.isEmpty() || q.length() > REQUEST) {
            throw new IllegalArgumentException(q.isEmpty() ? "there is no request" : "the request is longer than " + REQUEST + " characters");
        }
        Models models = assistant.models(who);
        CustomCardService.Own own = cards.own(card);
        if (own == null) {
            throw new IllegalArgumentException("the card is not there any more, or it is not yours");
        }
        CustomCard c = own.card();
        Boolean crypt = own.published() == null ? null : c.isCrypt();
        String message = message(c.getName(), crypt, c.getDraft(), CardScripts.compileCustom(c.getNumber(), c.getDraft(), crypt).diagnostics(), written(card), q);
        Work w = new Work(c, q, assistant.name(who));
        CardWriterTools tools = new CardWriterTools(w, help, tries, library.registry(), c.getNumber(), c.getName(), crypt, hidden);
        Assistant.Scope scope = assistant.scope();
        synchronized (works) {
            works.stream().filter(x -> x.user.equals(w.user)).findFirst().ifPresent(x -> {
                throw new IllegalArgumentException(x.card.equals(card) ? "it is still at work on this card" : "it is still at work on your card " + x.name);
            });
            w.run = Runs.run(RUN, w::label).owner(w.user).currentPage().quiet().hold(c, Runs.Mode.READ).onStop(w::stop).start();
            works.add(w);
        }
        w.run.setOnOpen(() -> UI.getCurrent().navigate("cards/" + card));
        tell(w);
        Thread.ofVirtual().name("vtes-card-writer").start(() -> {
            LlmClient.Usage usage = LlmClient.Usage.NONE;
            try (AutoCloseable _ = scope.enter()) {
                usage = work(w, models, tools, message);
            } catch (Exception e) {
                log.error("The card writer failed on {}", w.name, e);
                w.failure = "Something went wrong on the server.";
            } finally {
                end(w, usage);
            }
        });
        return w;
    }

    private LlmClient.Usage work(Work w, Models models, CardWriterTools tools, String first) {
        try (LlmClient client = models.assistant(Models.Seat.talk(RUN), false, prompt(), tools)) {
            w.client = client;
            client.listen(w);
            log.debug("asked: {}", first);
            String message = first;
            try {
                for (int i = 0; i < TRIES && !w.stopped && w.failure == null && w.handed == null && w.text().isEmpty(); i++) {
                    client.ask(message);
                    message = "You handed nothing over and wrote no answer. Call hand_over with a script that compiles, or tell the person in words why there is none.";
                }
            } catch (LlmException e) {
                if (!w.stopped && w.failure == null && w.handed == null) {
                    log.warn("The card writer broke off on {}: {}", w.name, e.toString());
                    w.failure = Assistant.words(e);
                }
            }
            return client.usage();
        }
    }

    private void end(Work w, LlmClient.Usage usage) {
        w.client = null;
        CardWriterTools.Handed h = w.handed;
        String said = h != null ? h.summary() : Seen.cut(w.text(), ANSWER);
        String failure = h != null ? null : w.stopped ? "Stopped." : w.failure != null ? w.failure : said.isEmpty() ? "The model gave no answer." : null;
        Written done = new Written(w.request, w.from, said, h == null ? null : h.script(), h == null ? List.of() : h.missing(), h == null ? List.of() : h.warnings(), h == null ? null : h.report(),
                w.steps(), failure, w.model, usage.input() + usage.written() + usage.cached() + usage.output());
        log.debug("answered: {} {}", done, usage);
        kept.compute(key(w.user, w.card), (k, v) -> {
            List<Written> all = new ArrayList<>(v == null ? List.of() : v);
            all.add(done);
            return List.copyOf(all.subList(Math.max(0, all.size() - KEPT), all.size()));
        });
        synchronized (works) {
            works.remove(w);
        }
        w.run.end(w.stopped ? Runs.Outcome.STOPPED : failure != null ? Runs.Outcome.FAILED : Runs.Outcome.FINISHED);
        w.over.complete(done);
        tell(w);
    }

    // ---- what the model is told ---------------------------------------------------------------------------------------

    /** The same for every card and user, so that a server's cache holds it: how to work, the guide to the language, and its words that are used most. */
    synchronized String prompt() {
        if (prompt == null) {
            StringBuilder b = new StringBuilder(resource("/help/card-writer-prompt.md")).append("\n\n# HOW CARDS ARE WRITTEN\n\n");
            boolean on = false;
            for (CardGuide.Part p : CardGuide.parts()) { // what is for the pages stands before the first card and from "Finding the right word" on
                String text = p.text();
                if (p.script()) {
                    b.append("```\n").append(text).append("```\n");
                    continue;
                }
                int from = on ? 0 : Math.max(0, text.indexOf("## "));
                int to = text.indexOf("## Finding the right word");
                b.append(text, from, to < 0 ? text.length() : to);
                on = true;
                if (to >= 0) {
                    break;
                }
            }
            b.append("\n# THE PARTS AND STATEMENTS\n");
            help.all().stream().filter(w -> w.kind() == Kind.PART || w.kind() == Kind.STATEMENT)
                    .map(w -> "- `" + w.sign() + "`: " + w.doc() + "\n").distinct().forEach(b::append);
            b.append("\n# THE WORDS USED MOST\nThere are many more: find_words knows them all. `x: int?` may be left out.\n");
            words(b, "Effects", Kind.EFFECT, 45);
            words(b, "Modifiers (in act, static, lasting, or an effect: then for the action; some only in static)", Kind.MODIFIER, 30);
            words(b, "Values", Kind.QUERY, 20);
            words(b, "Properties", Kind.PROPERTY, 50);
            words(b, "Times (for when and on)", Kind.TIMING, 40);
            prompt = b.toString();
        }
        return prompt;
    }

    private void words(StringBuilder b, String title, Kind kind, int most) {
        b.append("\n").append(title).append(": ").append(help.common(kind, most).stream().map(w -> "`" + w.sign() + "`" + (kind == Kind.MODIFIER ? Catalog.primitive(w.name()).filter(p -> !p.where().isEmpty()).map(p -> p.places().contains(Primitive.Place.STATIC) ? " (only in static)" : " (not in static)").orElse("") : "")).collect(Collectors.joining(", "))).append('\n');
    }

    private static String resource(String name) {
        try (InputStream in = CardWriter.class.getResourceAsStream(name)) {
            if (in == null) {
                throw new IllegalStateException(name + " is missing");
            }
            return new String(in.readAllBytes(), StandardCharsets.UTF_8).strip();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    static String message(String name, Boolean crypt, String script, List<Diagnostic> says, List<Written> before, String request) {
        StringBuilder b = new StringBuilder();
        List<Written> known = before.stream().filter(w -> w.failure() == null).toList();
        if (!known.isEmpty()) {
            b.append("EARLIER REQUESTS FOR THIS CARD\n");
            for (Written w : known) {
                b.append("The person asked:\n").append(Seen.quoted(Seen.cut(w.request(), EARLIER))).append("\nYou ").append(w.script() == null ? "answered" : "handed a script over").append(":\n")
                        .append(Seen.quoted(Seen.cut(w.answer(), EARLIER))).append('\n');
                if (w.script() != null) {
                    b.append(w.script().strip().equals(script.strip()) ? "It is the script as it stands now.\n" : "The script is another one now.\n");
                }
            }
            b.append('\n');
        }
        b.append("THE CARD\n| ").append(name).append('\n');
        if (crypt != null) {
            b.append("It has been published as a ").append(crypt ? "crypt" : "library").append(" card and has to stay one.\n");
        }
        b.append("\nITS SCRIPT NOW\n").append(Seen.quoted(script)).append("\n\nWHAT THE COMPILER SAYS OF IT\n").append(says.isEmpty() ? "Nothing: it compiles." : CardWriterTools.messages(says, script));
        return b.append("\n\nTHE PERSON'S REQUEST\n").append(request).toString();
    }
}
