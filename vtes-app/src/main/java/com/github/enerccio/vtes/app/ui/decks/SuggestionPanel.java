package com.github.enerccio.vtes.app.ui.decks;

import com.github.enerccio.vtes.app.decks.Cards;
import com.github.enerccio.vtes.app.decks.Holdings;
import com.github.enerccio.vtes.app.decks.Known;
import com.github.enerccio.vtes.app.suggestions.WinningDeckArchive;
import com.github.enerccio.vtes.app.trials.StoredTrial;
import com.github.enerccio.vtes.app.trials.TrialService;
import com.github.enerccio.vtes.app.trials.Trials;
import com.github.enerccio.vtes.app.trials.Trials.Job;
import com.github.enerccio.vtes.app.ui.home.AdminPanel;
import com.github.enerccio.vtes.bots.DeckTrial;
import com.github.enerccio.vtes.bots.Suggestions;
import com.github.enerccio.vtes.bots.Suggestions.Add;
import com.github.enerccio.vtes.bots.Suggestions.Against;
import com.github.enerccio.vtes.bots.Suggestions.Compared;
import com.github.enerccio.vtes.bots.TrialReport;
import com.github.enerccio.vtes.bots.WinningDecks;
import com.github.enerccio.vtes.dsl.ir.Ir;
import com.github.enerccio.vtes.engine.CardRegistry;
import com.github.enerccio.vtes.engine.Deck;
import com.github.enerccio.vtes.engine.DeckList;
import com.vaadin.flow.component.AttachEvent;
import com.vaadin.flow.component.DetachEvent;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.UIDetachedException;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.checkbox.Checkbox;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.H4;
import com.vaadin.flow.component.html.NativeDetails;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.notification.Notification;
import com.vaadin.flow.component.select.Select;
import com.vaadin.flow.component.textfield.IntegerField;
import com.vaadin.flow.shared.Registration;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.function.Consumer;

/**
 * Cards for the deck beside it ({@link Suggestions}), each with its reason, and what can be done with one: put it in for another card, or
 * have the bots play the deck with and without that swap. Only such a test says whether a swap is better.
 */
@Configurable(preConstruction = true)
class SuggestionPanel extends Div {

    private static final Logger log = LoggerFactory.getLogger(SuggestionPanel.class);

    /** The tests of swaps shown before the rest is left to the Test tab. */
    private static final int TESTS = 5;
    private static final int CLOSEST = 12;

    /**
     * The deck as the page shows it.
     *
     * @param id         its id, as in {@link com.github.enerccio.vtes.app.decks.DeckShelf}
     * @param version    the version shown when it is not the last one, else null
     * @param known      what the user knows of its cards
     * @param changeable whether the user may put cards in it here
     */
    record Shown(String id, Integer version, Cards cards, Known known, Holdings holdings, boolean changeable) {
    }

    @Autowired
    private WinningDeckArchive archive;

    @Autowired
    private Trials trials;

    @Autowired
    private TrialService kept;

    private final CardFinder.Host host;
    private final Consumer<Cards> apply;
    private final Consumer<String> details;
    private final Checkbox onlyFree = new Checkbox("Only cards I have free");
    private final Div tests = new Div();
    /** The buttons of the tests being played: each stays the same one while its test goes on, so that no click on it is lost. */
    private final Map<Job, Button> stops = new WeakHashMap<>();
    private final Div found = new Div();

    private Shown shown;
    private Registration listening;
    /** How many games the last test asked for, for the next one. */
    private int games = 500;
    /** The open form of a swap, null for none. */
    private Div form;
    private Button formButton;

    /**
     * @param apply   puts these cards in the deck's place
     * @param details shows the test with this id
     */
    SuggestionPanel(CardFinder.Host host, Consumer<Cards> apply, Consumer<String> details) {
        this.host = host;
        this.apply = apply;
        this.details = details;
        addClassNames("analysis", "suggestions");
        onlyFree.addValueChangeListener(e -> {
            if (shown != null) {
                fill();
            }
        });
        add(onlyFree, tests, found);
    }

    private CardRegistry registry() {
        return shown.known.registry();
    }

    void show(Shown deck) {
        shown = deck;
        onlyFree.setVisible(deck.holdings.kept());
        tests();
        fill();
    }

    // ---- what is suggested ------------------------------------------------------------------------------------------

    private void fill() {
        found.removeAll();
        form = null;
        Deck deck = shown.cards.deck("", registry());
        if (deck.crypt().isEmpty()) {
            line(found, "Choose some crypt cards first: what is suggested depends on them.");
            return;
        }
        boolean free = shown.holdings.kept() && onlyFree.getValue();
        Suggestions s = archive.advisor().suggest(deck, free ? shown.holdings::free : null, registry());
        compared(s.compared());
        Set<Integer> seen = new HashSet<>();
        if (!s.gaps().isEmpty()) {
            title(found, "Little or much beside them", "What the deck has much less or much more of than most of these decks");
        }
        for (Suggestions.Gap g : s.gaps()) {
            Div d = new Div();
            d.addClassName("suggestion-gap");
            Span what = new Span(g.what());
            what.addClassName("suggestion-what");
            d.add(new Div(what, new Span(" " + g.reason())));
            List<String> above = new ArrayList<>();
            for (Add a : g.cards()) {
                if (seen.add(a.card().id()) || g.kind() == Suggestions.Kind.UNPLAYABLE) {
                    row(d, a, free);
                } else {
                    above.add(CardPanel.name(a.card()));
                }
            }
            if (!above.isEmpty()) {
                line(d, "From above: " + String.join(", ", above) + ".").addClassName("analysis-less");
            }
            if (g.cards().isEmpty() && g.kind() != Suggestions.Kind.UNPLAYABLE && g.has() < g.low()) {
                line(d, free ? "None of your free cards for it is one they play and the crypt can play." : "None of the cards they play for it is one the crypt can play.")
                        .addClassName("analysis-less");
            }
            if (g.out() != null && shown.changeable) {
                Button out = small(new Button("Take it out", VaadinIcon.MINUS.create(), e -> apply.accept(shown.cards.with(g.out(), -g.has()))));
                d.add(out);
            }
            found.add(d);
        }
        List<Add> rest = s.together().stream().filter(a -> !seen.contains(a.card().id())).toList();
        if (!rest.isEmpty()) {
            title(found, "They often play, this deck doesn't", "Beside the cards above; the most played first");
            rest.forEach(a -> row(found, a, free));
        }
        if (!s.cuts().isEmpty()) {
            title(found, "Only this deck plays", "Candidates to go out, or what makes the deck its own: the numbers don't say which");
            s.cuts().forEach(this::cut);
        }
        if (s.gaps().isEmpty() && s.together().isEmpty() && s.cuts().isEmpty()) {
            line(found, "Nothing stands out beside these decks.");
        }
        if (archive.advisor().archive()) {
            found.add(AdminPanel.credit());
        }
    }

    private void compared(Compared c) {
        String years = c.from() == 0 ? "" : c.from() == c.to() ? " of " + c.from() : ", " + c.from() + " to " + c.to();
        line(found, "Compared with " + c.decks() + " " + c.against().text() + years + ". This says what others play, not what is better: test a swap to see what it does.");
        if (c.against() == Against.BUNDLED) {
            line(found, "There is no archive of winning decks here. An administrator can download it on the home page; then the deck is compared with those that won with a crypt like it.")
                    .addClassName("analysis-less");
        } else if (c.against() == Against.WINNERS) {
            line(found, "Too few decks won with a crypt like this one to say what is played with it.").addClassName("analysis-less");
        }
        if (c.unlike()) {
            line(found, "Their libraries have only " + AnalysisPanel.percent(c.library()) + " in common with this one: it plays the crypt in another way, and what they play may not fit it.")
                    .addClassName("trial-stale");
        }
        if (!c.closest().isEmpty()) {
            Div list = new Div();
            list.addClassName("suggestion-decks");
            c.closest().stream().limit(CLOSEST).forEach(s -> {
                WinningDecks.Won w = s.deck();
                Div d = new Div(new Span(w.name().isBlank() ? "Without a name" : w.name()), less(String.join(", ", java.util.stream.Stream.of(w.event(), w.date())
                        .filter(x -> !x.isBlank()).toList())), less("the same crypt cards " + AnalysisPanel.percent(s.likeness().cards()) + ", clans " + AnalysisPanel.percent(s.likeness().clans())
                        + ", Disciplines " + AnalysisPanel.percent(s.likeness().disciplines()) + "; library " + AnalysisPanel.percent(s.library())));
                list.add(d);
            });
            NativeDetails d = new NativeDetails(c.closest().size() > CLOSEST ? "The " + CLOSEST + " most alike of them" : "Which decks", list);
            d.addClassName("suggestion-which");
            found.add(d);
        }
    }

    private static Span less(String text) {
        Span s = new Span(text);
        s.addClassName("analysis-less");
        return s;
    }

    /** A card that could come in; its button opens the swap under it. */
    private void row(Div to, Add a, boolean free) {
        Div row = new Div();
        row.addClassName("suggestion");
        Span why = less(a.reason());
        Button swap = new Button(VaadinIcon.EXCHANGE.create());
        swap.setAriaLabel("Swap in " + CardPanel.name(a.card()));
        swap.setTooltipText("Put it in for another card, or test that");
        swap.addThemeVariants(ButtonVariant.TERTIARY, ButtonVariant.SMALL, ButtonVariant.LUMO_ICON);
        swap.addClickListener(e -> form(row, swap, a, free));
        row.add(new Div(card(a.card()), why), swap);
        to.add(row);
    }

    private void cut(Suggestions.Cut c) {
        Div row = new Div();
        row.addClassName("suggestion");
        row.add(new Div(new Span(c.copies() + "x "), card(c.card()), less(c.reason())));
        if (shown.changeable) {
            Button out = new Button(VaadinIcon.MINUS.create(), e -> apply.accept(shown.cards.with(c.card(), -c.copies())));
            out.setAriaLabel("Take out " + CardPanel.name(c.card()));
            out.setTooltipText("Take it out");
            out.addThemeVariants(ButtonVariant.TERTIARY, ButtonVariant.SMALL, ButtonVariant.LUMO_ICON);
            row.add(out);
        }
        found.add(row);
    }

    // ---- a swap -----------------------------------------------------------------------------------------------------

    /** A choice of the card to go out; {@code card} null for none. */
    private record Out(Ir.CardProgram card, int copies) {
    }

    private void form(Div row, Button button, Add a, boolean free) {
        boolean again = formButton == button && form != null;
        if (form != null) {
            form.removeFromParent();
            form = null;
        }
        if (again) {
            return;
        }
        int most = Math.max(a.copies(), free ? Math.min(a.usual() - a.has(), shown.holdings.free(a.card().id()) - a.has()) : a.usual() - a.has());
        IntegerField copies = new IntegerField("Copies");
        copies.setStepButtonsVisible(true);
        copies.setMin(1);
        copies.setWidth("7em");
        Select<Out> out = new Select<>();
        out.setLabel("In place of");
        List<Out> outs = new ArrayList<>(List.of(new Out(null, 0)));
        Deck deck = shown.cards.deck("", registry());
        (a.card().traits().crypt() ? List.of(DeckList.crypt(deck, registry())) : DeckList.library(deck, registry()).values())
                .forEach(of -> of.forEach((p, n) -> {
                    if (p != a.card()) {
                        outs.add(new Out(p, n));
                    }
                }));
        out.setItems(outs);
        out.setItemLabelGenerator(o -> o.card == null ? "nothing" : o.copies + "x " + CardPanel.name(o.card));
        out.setWidth("14em");
        Button put = small(new Button("Apply", VaadinIcon.CHECK.create(), e -> apply.accept(changed(a, copies, out))));
        put.setTooltipText("Changes the deck; Undo takes it back");
        put.setVisible(shown.changeable);
        Select<Integer> play = new Select<>();
        play.setLabel("Games");
        play.setItems(200, 500, 1000, 2000);
        play.setValue(games);
        play.setWidth("6em");
        Span cost = less("");
        Button test = small(new Button("Test this swap", VaadinIcon.PLAY.create(), e -> test(changed(a, copies, out), play.getValue())));
        test.setTooltipText("The bots play the deck with and without the swap at the same tables, against the preconstructed decks");
        Runnable costs = () -> {
            games = play.getValue();
            cost.setText("The test takes about " + TrialPanel.time(Math.round(trials.seconds(2 * games, DeckTrial.Bot.RULES))) + ".");
        };
        out.addValueChangeListener(e -> {
            int limit = e.getValue() == null || e.getValue().card == null ? most : Math.min(most, e.getValue().copies);
            copies.setMax(limit);
            copies.setValue(limit);
        });
        copies.addValueChangeListener(e -> {
            boolean good = e.getValue() != null && e.getValue() >= 1 && e.getValue() <= copies.getMax();
            put.setEnabled(good);
            test.setEnabled(good && shown.cards.problem(registry()) == null);
        });
        play.addValueChangeListener(e -> costs.run());
        out.setValue(outs.stream().filter(o -> o.card == a.out()).findFirst().orElse(outs.getFirst()));
        copies.setMax(Math.max(copies.getMax(), a.copies()));
        copies.setValue(a.copies());
        costs.run();
        Div choice = new Div(copies, out, put);
        choice.addClassName("trial-form");
        Div testing = new Div(play, test);
        testing.addClassName("trial-form");
        form = new Div(choice, testing, cost);
        form.addClassName("suggestion-form");
        formButton = button;
        row.getElement().getParent().insertChild(row.getElement().getParent().indexOfChild(row.getElement()) + 1, form.getElement());
    }

    private Cards changed(Add a, IntegerField copies, Select<Out> out) {
        Cards c = shown.cards.with(a.card(), copies.getValue());
        return out.getValue() == null || out.getValue().card == null ? c : c.with(out.getValue().card, -copies.getValue());
    }

    private void test(Cards changed, int games) {
        try {
            trials.start(new Trials.Request(shown.id, shown.version, null, changed, Set.of(Trials.Field.PRECONS), games, DeckTrial.Bot.RULES));
            tests();
            tests.scrollIntoView();
        } catch (IllegalArgumentException e) {
            Notification.show("The test was not started: " + e.getMessage() + ".");
        } catch (Exception e) {
            log.error("The swap in {} could not be tested", shown.id, e);
            Notification.show("The test could not be started: " + e.getMessage());
        }
    }

    // ---- the tests of swaps -----------------------------------------------------------------------------------------

    private void tests() {
        tests.removeAll();
        try {
            List<Job> open = trials.open(shown.id).reversed().stream().filter(j -> j.stored().getProposal() != null).toList();
            Set<String> ids = new HashSet<>(open.stream().map(j -> j.stored().getUuid()).toList());
            List<StoredTrial> ended = kept.ended(shown.id).stream().filter(t -> t.getProposal() != null && !ids.contains(t.getUuid())).toList();
            if (open.isEmpty() && ended.isEmpty()) {
                return;
            }
            title(tests, "Tested swaps", "The change in victory points a game, played by the bots with and without the swap; the true value lies within the ± in 19 of 20 tests");
            open.forEach(j -> test(j.stored(), j));
            ended.stream().limit(Math.max(0, TESTS - open.size())).forEach(t -> test(t, null));
        } catch (Exception e) {
            log.error("The tests of the deck {} could not be read", shown.id, e);
        }
    }

    private void test(StoredTrial t, Job j) {
        Div d = new Div();
        d.addClassName("suggestion-gap");
        d.add(new Div(t.getProposal()));
        TrialReport r = j == null ? t.report() : j.report();
        if (r != null && r.difference() != null && r.games() > 0) {
            Span points = new Span(TrialResult.points(r.difference()));
            points.addClassName("suggestion-what");
            d.add(new Div(points, new Span(" victory points a game. " + (j == null ? "" : "So far: ") + TrialResult.verdict(r.difference(), "The changed deck"))));
        }
        Div line = new Div(less(j == null ? r.games() + " games" + (t.getCards().equals(shown.cards.fingerprint(registry())) ? "" : ", of the deck before a later change")
                : j.stopping() ? "Stopping" : !j.playing() ? "Waits for your other test to end" : j.finished() + " of " + t.getGames() + " games"
                + (j.secondsLeft() < 0 ? "" : ", about " + TrialPanel.time(j.secondsLeft()) + " left")));
        if (j != null) {
            Button stop = stops.computeIfAbsent(j, x -> small(new Button("Stop", e -> x.stop())));
            stop.setEnabled(!j.stopping());
            line.add(stop);
        }
        line.add(small(new Button("Details", e -> details.accept(t.getUuid()))));
        line.addClassName("trial-progress");
        d.add(line);
        tests.add(d);
    }

    @Override
    protected void onAttach(AttachEvent event) {
        super.onAttach(event);
        UI ui = event.getUI();
        listening = trials.listen(() -> {
            try {
                ui.access(() -> {
                    if (shown != null) {
                        tests();
                    }
                });
            } catch (UIDetachedException e) {
                // the page is gone
            }
        });
    }

    @Override
    protected void onDetach(DetachEvent event) {
        listening.remove();
        super.onDetach(event);
    }

    // ---- the parts --------------------------------------------------------------------------------------------------

    private Span card(Ir.CardProgram p) {
        Span s = new Span(CardPanel.name(p));
        s.addClassName("analysis-card");
        s.getElement().addEventListener("mouseenter", e -> host.point(p));
        s.getElement().addEventListener("click", e -> host.open(p));
        return s;
    }

    private static Button small(Button b) {
        b.addThemeVariants(ButtonVariant.SMALL);
        return b;
    }

    private static void title(Div to, String text, String about) {
        H4 h = new H4(text);
        h.getElement().setAttribute("title", about);
        to.add(h);
    }

    private static Div line(Div to, String text) {
        Div d = new Div(text);
        d.addClassName("analysis-line");
        to.add(d);
        return d;
    }
}
