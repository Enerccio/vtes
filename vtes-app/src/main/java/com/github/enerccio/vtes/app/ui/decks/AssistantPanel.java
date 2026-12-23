package com.github.enerccio.vtes.app.ui.decks;

import com.github.enerccio.llm.commons.domain.security.model.User;
import com.github.enerccio.llm.commons.ui.UIUpdateThrottle;
import com.github.enerccio.vtes.app.assistant.Assistant;
import com.github.enerccio.vtes.app.assistant.Assistant.Choice;
import com.github.enerccio.vtes.app.assistant.Assistant.Work;
import com.github.enerccio.vtes.app.assistant.StoredTalk;
import com.github.enerccio.vtes.app.assistant.StoredTalk.Kind;
import com.github.enerccio.vtes.app.assistant.Talk;
import com.github.enerccio.vtes.app.assistant.TalkService;
import com.github.enerccio.vtes.app.decks.Cards;
import com.github.enerccio.vtes.app.play.ClaudeAccess;
import com.github.enerccio.vtes.app.replay.ReplayService;
import com.github.enerccio.vtes.app.trials.Trials;
import com.github.enerccio.vtes.app.ui.AiPicker;
import com.github.enerccio.vtes.app.ui.SafeMarkdown;
import com.github.enerccio.vtes.app.ui.decks.SuggestionPanel.Shown;
import com.github.enerccio.vtes.bots.DeckTrial;
import com.github.enerccio.vtes.dsl.ir.Ir;
import com.github.enerccio.vtes.engine.CardRegistry;
import com.vaadin.flow.component.AttachEvent;
import com.vaadin.flow.component.DetachEvent;
import com.vaadin.flow.component.Key;
import com.vaadin.flow.component.KeyModifier;
import com.vaadin.flow.component.Shortcuts;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.html.Anchor;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.NativeDetails;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.notification.Notification;
import com.vaadin.flow.component.select.Select;
import com.vaadin.flow.component.textfield.TextArea;
import com.vaadin.flow.data.value.ValueChangeMode;
import com.vaadin.flow.server.streams.DownloadHandler;
import com.vaadin.flow.server.streams.DownloadResponse;
import com.vaadin.flow.shared.Registration;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

/**
 * A conversation with a model about the deck beside it ({@link Assistant}), and the full reviews of the deck. The model sees the deck
 * as it is; what it proposes stands in the conversation with Apply and Discard. It goes on working when the page is left.
 */
@Configurable(preConstruction = true)
class AssistantPanel extends Div {

    private static final Logger log = LoggerFactory.getLogger(AssistantPanel.class);

    /** What people ask first: a short name, and the question. */
    private static final Map<String, String> READY = new java.util.LinkedHashMap<>();

    static {
        READY.put("What is this deck's plan?", "What is this deck's plan? How does it win, and how does it survive until then?");
        READY.put("What should I cut?", "What should I cut from this deck, and why?");
        READY.put("Only cards I own", "What would you change about this deck, using only cards I own and have free?");
        READY.put("Why does it lose?", "Why does this deck lose? Look at how the bots do with it.");
    }

    @Autowired
    private Assistant assistant;

    @Autowired
    private TalkService talks;

    @Autowired
    private Trials trials;

    @Autowired
    private ReplayService replays;

    @Autowired
    private User user;

    private final CardFinder.Host host;
    private final Predicate<Cards> apply;
    private final Select<Boolean> claude = new Select<>();
    private final AiPicker ai = new AiPicker("AI");
    private final NativeDetails models = new NativeDetails();
    /** The conversations and reviews of the deck; the first one is null, a conversation not begun yet. */
    private final Select<StoredTalk> which = new Select<>();
    private final Button fresh = small(new Button(VaadinIcon.PLUS.create(), e -> open(null)));
    private final Button review = small(new Button("Review", VaadinIcon.CLIPBOARD_TEXT.create(), e -> review()));
    private final Button forget = small(new Button(VaadinIcon.TRASH.create(), e -> forget()));
    /** The review being written: its words are changed in place, its button stays, so that no click on it is lost. */
    private final Div reviewed = new Div();
    private final Button endReview = small(new Button("Stop", VaadinIcon.STOP.create(), e -> {
        Work w = working(Kind.REVIEW);
        if (w != null) {
            w.stop();
        }
    }));
    private final Div reviewing = new Div(reviewed, endReview);
    private final Div said = new Div();
    private final Div now = new Div();
    private final Div lines = new Div(said, now);
    private final Div ready = new Div();
    private final TextArea question = new TextArea();
    private final Button send = new Button("Ask", VaadinIcon.PAPERPLANE.create(), e -> ask(question.getValue()));
    private final Button stop = new Button("Stop", VaadinIcon.STOP.create(), e -> stop());
    private final Span games = less("");
    private final Div asking = new Div();

    private Shown shown;
    /** The conversation or review in front, null for a new conversation. */
    private StoredTalk talk;
    /** The number of the change the person has just decided on, else 0. */
    private int settled;
    private boolean filling;
    private Registration listening;

    // ---- the answer being written: its parts are changed in place
    private Work live;
    private final Div liveSteps = new Div();
    private final Div liveTest = new Div();
    private final SafeMarkdown liveText = new SafeMarkdown();
    private final Div liveProposals = new Div();

    /** @param apply puts these cards in the deck's place; false when they could not be saved */
    AssistantPanel(CardFinder.Host host, Predicate<Cards> apply) {
        this.host = host;
        this.apply = apply;
        addClassName("assistant");
        boolean admin = assistant.mayUseClaude();
        claude.setLabel("Who");
        claude.setItems(admin ? List.of(false, true) : List.of(false));
        claude.setItemLabelGenerator(c -> c ? "Claude Sonnet" : "One of my AIs");
        claude.setValue(false);
        claude.setWidth("10em");
        claude.setVisible(admin);
        claude.addValueChangeListener(e -> {
            ai.needed(!e.getValue());
            answers();
        });
        ai.onChange(this::answers);
        claude.setTooltipText(ClaudeAccess.WHY);
        ai.needed(true);
        ai.setWrap(true);
        Div who = new Div(claude, ai);
        who.addClassName("trial-form");
        models.setContent(who);
        answers();
        models.setOpen(ai.value() == null);
        models.addClassName("trial-setup");

        which.setItemLabelGenerator(AssistantPanel::label);
        which.setEmptySelectionAllowed(true);
        which.setEmptySelectionCaption("New conversation");
        which.setAriaLabel("Conversations and reviews of this deck");
        which.addClassName("trial-earlier");
        which.addValueChangeListener(e -> {
            if (!filling) {
                open(e.getValue());
            }
        });
        fresh.setAriaLabel("New conversation");
        fresh.setTooltipText("Begin a new conversation; this one is kept");
        review.setTooltipText("Full review, a longer work: every card read, changes tested, a written report");
        forget.addThemeVariants(ButtonVariant.TERTIARY);
        Div bar = new Div(which, fresh, review, forget);
        bar.addClassName("trial-form");

        said.addClassName("assistant-said");
        now.addClassName("assistant-turn");
        lines.addClassName("assistant-log");
        liveSteps.addClassNames("assistant-steps", "analysis-less");
        ready.addClassName("assistant-ready");
        READY.forEach((name, text) -> {
            Button b = small(new Button(name, e -> ask(text)));
            b.addThemeVariants(ButtonVariant.TERTIARY);
            ready.add(b);
        });
        question.setPlaceholder("Ask about this deck");
        question.setAriaLabel("Your question");
        question.setWidthFull();
        question.setMaxHeight("9em");
        question.setMaxLength(Assistant.QUESTION);
        question.setValueChangeMode(ValueChangeMode.LAZY);
        question.addValueChangeListener(e -> buttons());
        send.addThemeVariants(ButtonVariant.PRIMARY);
        Shortcuts.addShortcutListener(question, () -> {
            if (send.isEnabled() && send.isVisible()) {
                ask(question.getValue());
            }
        }, Key.ENTER, KeyModifier.CONTROL).listenOn(question);
        send.setTooltipText("Ctrl+Enter");
        Div line = new Div(games, new Div(stop, send));
        line.addClassName("trial-progress");
        asking.add(ready, question, line);
        reviewing.addClassNames("trial-progress", "assistant-reviewing");
        endReview.setTooltipText("Nothing is kept of a review that is stopped");
        add(models, bar, reviewing, lines, asking);
    }

    private CardRegistry registry() {
        return replays.library().registry();
    }

    void show(Shown deck) {
        boolean other = shown == null || !shown.id().equals(deck.id());
        shown = deck;
        ready.getChildren().filter(c -> c instanceof Button b && b.getText().equals("Only cards I own")).forEach(c -> c.setVisible(deck.holdings().kept()));
        List<StoredTalk> all = read();
        if (other) {
            Work w = working(Kind.TALK);
            talk = w != null ? all.stream().filter(t -> t.getUuid().equals(w.talk())).findFirst().orElse(null)
                    : all.stream().filter(t -> t.getKind() == Kind.TALK).findFirst().orElse(null);
        }
        fill(all);
    }

    private List<StoredTalk> read() {
        try {
            return talks.of(shown.id());
        } catch (Exception e) {
            log.error("The conversations about the deck {} could not be read", shown.id(), e);
            Notification.show("The conversations could not be read: " + e.getMessage());
            return List.of();
        }
    }

    private void open(StoredTalk t) {
        talk = t;
        fill(read());
        if (t == null) {
            question.focus();
        }
    }

    private Work working(Kind kind) {
        return assistant.open(shown.id()).stream().filter(w -> w.kind() == kind).findFirst().orElse(null);
    }

    /** Shows what is in front, as it is kept now, and what is being worked on. */
    private void fill(List<StoredTalk> all) {
        talk = talk == null ? null : all.stream().filter(t -> t.getUuid().equals(talk.getUuid())).findFirst().orElse(null);
        filling = true;
        which.setItems(all);
        which.setValue(talk);
        filling = false;
        said.removeAll();
        boolean report = talk != null && talk.getKind() == Kind.REVIEW;
        asking.setVisible(!report);
        forget.setVisible(talk != null);
        forget.setTooltipText(report ? "Forget this review" : "Forget this conversation");
        forget.setAriaLabel(report ? "Forget this review" : "Forget this conversation");
        if (report) {
            report();
        } else {
            conversation();
        }
        Work w = working(Kind.TALK);
        live = w != null && talk != null && talk.getUuid().equals(w.talk()) ? w : null;
        now.removeAll();
        if (live != null) {
            Div asked = new Div(live.question());
            asked.addClassName("assistant-question");
            now.add(asked, liveSteps, liveTest, liveText, liveProposals);
            live();
        }
        reviewing();
        buttons();
        bottom();
    }

    private void buttons() {
        boolean busy = shown != null && working(Kind.TALK) != null;
        stop.setVisible(busy);
        send.setVisible(!busy);
        send.setEnabled(!question.getValue().isBlank());
        ready.getChildren().forEach(c -> ((Button) c).setEnabled(!busy));
        int played = live != null ? live.now().played() : talk == null || talk.getKind() == Kind.REVIEW ? 0 : talk.talk().played();
        games.setText("Test games: " + played + " of " + Assistant.TALK_GAMES + " used");
        games.getElement().setAttribute("title", "The assistant may have the bots play this many games in a conversation");
        forget.setEnabled(live == null);
    }

    /** Down to the newest words, unless the person has scrolled up to read. */
    private void bottom() {
        lines.getElement().executeJs("const e = this; requestAnimationFrame(() => { e.scrollTop = e.scrollHeight; })");
    }

    private void follow() {
        lines.getElement().executeJs("if (this.scrollHeight - this.scrollTop - this.clientHeight < 160) { this.scrollTop = this.scrollHeight; }");
    }

    // ---- what was said ------------------------------------------------------------------------------------------------

    private void conversation() {
        Talk t = talk == null ? Talk.EMPTY : talk.talk();
        if (t.turns().isEmpty() && working(Kind.TALK) == null) {
            Div about = new Div("It reads the deck, looks cards and rulings up, counts, and can have the bots test a change. It proposes changes; only you make them. "
                    + "What it says can be wrong: under each answer stands what it looked up.");
            about.addClassName("analysis-less");
            said.add(about);
        }
        int from = Assistant.remembered(t);
        for (int i = 0; i < t.turns().size(); i++) {
            if (i == from && i > 0) {
                Div line = new Div("The assistant no longer sees what is above, but for the proposals and the tests");
                line.addClassNames("assistant-line", "analysis-less");
                said.add(line);
            }
            said.add(turn(t, i));
        }
    }

    private Div turn(Talk t, int i) {
        Talk.Turn turn = t.turns().get(i);
        Div d = new Div();
        d.addClassName("assistant-turn");
        Div asked = new Div(turn.question());
        asked.addClassName("assistant-question");
        d.add(asked);
        if (!turn.answer().isEmpty()) {
            d.add(new SafeMarkdown(turn.answer()));
        }
        if (turn.failure() != null) {
            Div wrong = new Div(turn.failure());
            wrong.addClassName("analysis-wrong");
            d.add(wrong);
        }
        t.proposals().stream().filter(p -> p.turn() == i).forEach(p -> d.add(proposal(t, p, talk.getUuid())));
        d.add(looked(t, i, turn));
        return d;
    }

    private Div looked(Talk t, int i, Talk.Turn turn) {
        String who = turn.model() + (turn.version() == 0 ? "" : ", about version " + turn.version());
        List<Talk.Tested> tests = t.tests().stream().filter(x -> x.turn() == i).toList();
        Div d = new Div();
        d.addClassNames("assistant-looked", "analysis-less");
        if (turn.steps().isEmpty()) {
            d.add(new Span("Nothing was looked up for this answer. " + who));
            return d;
        }
        Div steps = new Div();
        turn.steps().forEach(s -> steps.add(new Div(s)));
        tests.forEach(x -> steps.add(new Div("Found: " + x.what() + ": " + x.result() + " (" + x.games() + " games)")));
        NativeDetails details = new NativeDetails((turn.steps().size() == 1 ? "1 thing" : turn.steps().size() + " things") + " looked up. " + who, steps);
        details.getElement().setAttribute("title", turn.tokens() + " tokens read and written");
        d.add(details);
        return d;
    }

    // ---- a change it proposes ---------------------------------------------------------------------------------------------

    private Div proposal(Talk t, Talk.Proposal p, String of) {
        Div d = new Div();
        d.addClassName("assistant-proposal");
        Div cards = new Div();
        p.change().in().forEach((card, n) -> cards.add(row("+" + n, card, "assistant-in")));
        p.change().out().forEach((card, n) -> cards.add(row("\u2212" + n, card, "assistant-out")));
        d.add(cards, new Div(p.reason()));
        Talk.Tested tested = t.tests().stream().filter(x -> p.change().equals(x.change())).reduce((a, b) -> b).orElse(null);
        d.add(less(tested == null ? "Not tested." : "Tested by bots: " + tested.result() + " (" + tested.games() / 2 + " pairs of games)."));
        if (p.number() == settled) { // the person goes on reading there, not at the end
            d.getElement().executeJs("const e = this; requestAnimationFrame(() => requestAnimationFrame(() => e.scrollIntoView({block: 'nearest'})))");
        }
        if (p.state() != Talk.State.OPEN) {
            Span state = new Span(p.state() == Talk.State.APPLIED ? "Applied" : "Discarded");
            state.addClassName("suggestion-what");
            d.add(new Div(state));
            return d;
        }
        List<String> problems = new ArrayList<>(p.problems());
        boolean fits = true;
        try {
            p.change().problems(shown.cards(), registry()).stream().filter(x -> !problems.contains(x)).forEach(problems::add);
        } catch (IllegalArgumentException e) {
            fits = false;
            problems.add("It doesn't fit the deck any more: " + e.getMessage() + ".");
        }
        problems.forEach(x -> {
            Div wrong = new Div(x);
            wrong.addClassName("analysis-wrong");
            d.add(wrong);
        });
        Button yes = small(new Button("Apply", VaadinIcon.CHECK.create(), e -> apply(of, p)));
        yes.setTooltipText(shown.changeable() ? "Changes the deck; Undo takes it back" : "Only the last version of a deck of yours can be changed");
        yes.setEnabled(fits && shown.changeable());
        Button no = small(new Button("Discard", VaadinIcon.CLOSE_SMALL.create(), e -> decide(of, p, false)));
        Div choice = new Div(yes, no);
        choice.addClassName("trial-form");
        d.add(choice);
        return d;
    }

    private Div row(String count, int card, String style) {
        Ir.CardProgram p = registry().find(card).orElse(null);
        Span n = new Span(count + " ");
        n.addClassName(style);
        Span name = new Span(p == null ? "card " + card : CardPanel.name(p));
        if (p != null) {
            name.addClassName("analysis-card");
            name.getElement().addEventListener("mouseenter", e -> host.point(p));
            name.getElement().addEventListener("click", e -> host.open(p));
        }
        return new Div(n, name);
    }

    private void apply(String of, Talk.Proposal p) {
        try {
            Cards changed = assistant.changed(shown.id(), of, p.number());
            if (apply.test(changed)) {
                decide(of, p, true);
            }
        } catch (IllegalArgumentException e) {
            Notification.show("It was not applied: " + e.getMessage() + ".");
            fill(read());
        } catch (Exception e) {
            log.error("The change could not be applied to {}", shown.id(), e);
            Notification.show("It could not be applied: " + e.getMessage());
        }
    }

    private void decide(String of, Talk.Proposal p, boolean applied) {
        try {
            assistant.decided(shown.id(), of, p.number(), applied);
        } catch (IllegalArgumentException e) {
            Notification.show("That is settled: " + e.getMessage() + ".");
        } catch (Exception e) {
            log.error("What became of a change of {} could not be kept", shown.id(), e);
            Notification.show("It could not be kept: " + e.getMessage());
        }
        settled = p.number();
        fill(read());
        settled = 0;
    }

    // ---- asking -------------------------------------------------------------------------------------------------------------

    private void answers() {
        boolean its = Boolean.TRUE.equals(claude.getValue());
        models.setSummaryText("Answered by: " + (its ? "Claude Sonnet" : ai.value() == null ? "no AI yet" : ai.value().getName()));
    }

    private Choice who() {
        if (claude.isVisible() && Boolean.TRUE.equals(claude.getValue())) {
            return Choice.CLAUDE;
        }
        if (ai.value() == null) {
            Notification.show("Choose the AI that answers, or add one.");
            return null;
        }
        return new Choice(ai.value().getUuid());
    }

    private void ask(String text) {
        Choice who = who();
        if (who == null) {
            return;
        }
        try {
            Work w = assistant.ask(shown.id(), shown.version(), talk == null ? null : talk.getUuid(), who, text);
            if (text.equals(question.getValue())) {
                question.clear();
            }
            List<StoredTalk> all = read();
            talk = all.stream().filter(t -> t.getUuid().equals(w.talk())).findFirst().orElse(null);
            fill(all);
        } catch (IllegalArgumentException | SecurityException e) {
            Notification.show("That can't be asked: " + e.getMessage() + ".");
        } catch (Exception e) {
            log.error("The assistant could not be asked about {}", shown.id(), e);
            Notification.show("The assistant could not be asked: " + e.getMessage());
        }
    }

    private void stop() {
        Work w = working(Kind.TALK);
        if (w != null) {
            w.stop();
        }
    }

    private void forget() {
        String text = talk.getKind() == Kind.REVIEW ? "This review is deleted for good." : "This conversation is deleted for good.";
        Dialog d = new Dialog(new Div(text));
        d.setHeaderTitle(talk.getKind() == Kind.REVIEW ? "Forget this review?" : "Forget this conversation?");
        Button yes = new Button("Delete", e -> {
            d.close();
            try {
                talks.forget(talk.getUuid());
            } catch (Exception x) {
                log.error("A conversation about {} could not be deleted", shown.id(), x);
                Notification.show("It could not be deleted: " + x.getMessage());
            }
            open(null);
        });
        yes.addThemeVariants(ButtonVariant.ERROR, ButtonVariant.PRIMARY);
        d.getFooter().add(new Button("Cancel", e -> d.close()), yes);
        d.open();
    }

    // ---- while it works -------------------------------------------------------------------------------------------------------

    /** The answer as far as it is, in place. */
    private void live() {
        List<String> steps = live.steps();
        liveSteps.setText(live.stopping() ? "Stopping" : steps.isEmpty() ? "Thinking" : (steps.size() > 1 ? steps.size() + " things looked up, the last: " : "") + steps.getLast());
        test(liveTest, live);
        liveText.setMarkdown(live.text());
        liveProposals.removeAll();
        Talk t = live.now();
        t.proposals().stream().filter(p -> p.turn() == t.turns().size()).forEach(p -> liveProposals.add(proposal(t, p, live.talk())));
        buttons();
        follow();
    }

    private static void test(Div to, Work w) {
        to.removeAll();
        Trials.Job j = w.job();
        if (j != null) {
            to.add(less((j.playing() ? "The bots play: " + j.finished() + " of " + j.stored().getGames() + (j.stored().pairs() ? " pairs of games" : " games") : "Waits for your other test")
                    + (j.secondsLeft() < 0 ? "" : ", about " + TrialPanel.time(j.secondsLeft()) + " left")));
        }
    }

    private void reviewing() {
        Work w = working(Kind.REVIEW);
        review.setEnabled(w == null);
        reviewing.setVisible(w != null);
        if (w == null) {
            return;
        }
        List<String> steps = w.steps();
        reviewed.removeAll();
        reviewed.add(new Div(w.stopping() ? "Stopping the review" : "The review is being written, " + TrialPanel.time(w.seconds()) + " so far: "
                + (steps.isEmpty() ? "it begins" : steps.getLast())));
        Div test = new Div();
        test(test, w);
        reviewed.add(test, less(w.now().played() + " of " + Assistant.REVIEW_GAMES + " test games used"));
        endReview.setEnabled(!w.stopping());
    }

    private void told(Work w) {
        if (shown == null) {
            return;
        }
        if (w.over().isDone()) {
            StoredTalk kept = w.over().getNow(null);
            if (w.kind() == Kind.REVIEW) {
                if (kept != null) {
                    Notification.show("The review is written.");
                    if (working(Kind.TALK) == null && question.isEmpty()) {
                        talk = kept;
                    }
                } else if (w.failure() != null) {
                    Notification.show("No review: " + w.failure());
                }
            }
            fill(read());
        } else if (w == live) {
            live();
        } else if (w.kind() == Kind.REVIEW) {
            reviewing();
        } else {
            fill(read());
        }
    }

    @Override
    protected void onAttach(AttachEvent event) {
        super.onAttach(event);
        UIUpdateThrottle throttle = new UIUpdateThrottle(event.getUI(), 200);
        Long me = user.getId();
        listening = Registration.combine(assistant.listen(w -> {
            if (shown != null && w.about(me, shown.id())) {
                throttle.update(w, () -> told(w));
            }
        }), trials.listen(() -> throttle.update("tests", () -> {
            if (live != null && live.job() != null) {
                test(liveTest, live);
            }
            if (shown != null && working(Kind.REVIEW) != null) {
                reviewing();
            }
        })));
    }

    @Override
    protected void onDetach(DetachEvent event) {
        listening.remove();
        super.onDetach(event);
    }

    // ---- the reviews ---------------------------------------------------------------------------------------------------------------

    private void review() {
        Choice who = who();
        if (who == null) {
            return;
        }
        Dialog d = new Dialog(new Div("The model reads every card of the deck, has the bots test it and some changes of it, and writes a report that is kept with this version. "
                + "It takes ten minutes or more: up to " + Assistant.REVIEW_GAMES + " test games (about " + TrialPanel.time(Math.round(trials.seconds(Assistant.REVIEW_GAMES, DeckTrial.Bot.RULES)))
                + " of them) and many requests to the model. You can go on meanwhile, also on other pages."));
        d.setHeaderTitle("Full review");
        d.setWidth("min(32em, 95vw)");
        Button go = new Button("Begin", e -> {
            d.close();
            try {
                assistant.review(shown.id(), shown.version(), who);
                reviewing();
            } catch (IllegalArgumentException | SecurityException x) {
                Notification.show("The review can't be written: " + x.getMessage() + ".");
            } catch (Exception x) {
                log.error("The review of {} could not be begun", shown.id(), x);
                Notification.show("The review could not be begun: " + x.getMessage());
            }
        });
        go.addThemeVariants(ButtonVariant.PRIMARY);
        d.getFooter().add(new Button("Cancel", e -> d.close()), go);
        d.open();
    }

    private void report() {
        StoredTalk r = talk;
        Div about = new Div((r.getVersion() == 0 ? "" : "Version " + r.getVersion() + ", ") + "reviewed by " + r.getModel() + " on " + date(r) + ".");
        about.addClassName("analysis-less");
        said.add(about);
        if (!shown.cards().fingerprint().equals(r.getCards())) {
            Div stale = new Div("The deck shown here has other cards than the one reviewed.");
            stale.addClassName("trial-stale");
            said.add(stale);
        }
        byte[] text = ("# Review" + (r.getVersion() == 0 ? "" : " of version " + r.getVersion()) + "\n\n" + r.getReport() + "\n").getBytes(StandardCharsets.UTF_8);
        Anchor export = new Anchor(DownloadHandler.fromInputStream(e -> new DownloadResponse(new ByteArrayInputStream(text),
                "review-" + DateTimeFormatter.ofPattern("yyyy-MM-dd").withZone(ZoneId.systemDefault()).format(r.getCreation().toInstant()) + ".md", "text/markdown", -1)), "");
        export.add(small(new Button("Export", VaadinIcon.DOWNLOAD.create())));
        said.add(export, new SafeMarkdown(r.getReport()));
        said.getElement().executeJs("const e = this.parentElement; requestAnimationFrame(() => requestAnimationFrame(() => { e.scrollTop = 0; }))");
    }

    private static String label(StoredTalk t) {
        if (t == null) {
            return "New conversation";
        }
        if (t.getKind() == Kind.REVIEW) {
            return "Review" + (t.getVersion() == 0 ? "" : " of version " + t.getVersion()) + " · " + date(t);
        }
        List<Talk.Turn> turns = t.talk().turns();
        String first = turns.isEmpty() ? "Conversation" : turns.getFirst().question();
        return (first.length() > 60 ? first.substring(0, 60) + "..." : first) + " · " + date(t);
    }

    private static String date(StoredTalk t) {
        return DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm").withZone(ZoneId.systemDefault()).format(t.getCreation().toInstant());
    }

    // ---- the parts -------------------------------------------------------------------------------------------------------------------

    private static Span less(String text) {
        Span s = new Span(text);
        s.addClassName("analysis-less");
        return s;
    }

    private static Button small(Button b) {
        b.addThemeVariants(ButtonVariant.SMALL);
        return b;
    }
}
