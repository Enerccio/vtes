package com.github.enerccio.vtes.app.ui.decks;

import com.github.enerccio.vtes.app.decks.Cards;
import com.github.enerccio.vtes.app.decks.Known;
import com.github.enerccio.vtes.app.decks.StoredDeckVersion;
import com.github.enerccio.vtes.app.trials.StoredTrial;
import com.github.enerccio.vtes.app.trials.TrialService;
import com.github.enerccio.vtes.app.trials.Trials;
import com.github.enerccio.vtes.app.trials.Trials.Field;
import com.github.enerccio.vtes.app.trials.Trials.Job;
import com.github.enerccio.vtes.bots.DeckTrial;
import com.vaadin.flow.component.AttachEvent;
import com.vaadin.flow.component.DetachEvent;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.UIDetachedException;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.checkbox.CheckboxGroup;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.NativeDetails;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.notification.Notification;
import com.vaadin.flow.component.progressbar.ProgressBar;
import com.vaadin.flow.component.select.Select;
import com.vaadin.flow.shared.Registration;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;

import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/** Tests a deck: the bots play it against a field of decks ({@link Trials}). What earlier tests found is chosen from a list. */
@Configurable(preConstruction = true)
class TrialPanel extends Div {

    private static final Logger log = LoggerFactory.getLogger(TrialPanel.class);

    /** How much the victory points of a deck vary from game to game: about 1.2 for a middling deck, 1.9 for a strong one. */
    private static final double DEVIATION = 1.5;

    /**
     * The deck as the page shows it.
     *
     * @param id       its id, as in {@link com.github.enerccio.vtes.app.decks.DeckShelf}
     * @param version  the version shown, 0 for a bundled deck
     * @param known    what the user knows of its cards
     * @param versions all of them, the last one first
     */
    record Shown(String id, int version, Cards cards, Known known, List<StoredDeckVersion> versions) {
    }

    /** An item of the list of tests: an open one or one that is over. */
    private record Test(StoredTrial stored, Job job) {
        String id() {
            return stored.getUuid();
        }
    }

    @Autowired
    private Trials trials;

    @Autowired
    private TrialService kept;

    private final CheckboxGroup<Field> field = new CheckboxGroup<>("Against");
    private final Select<Integer> games = new Select<>();
    private final Select<DeckTrial.Bot> bot = new Select<>();
    /** The version to compare with, 0 for none. */
    private final Select<Integer> against = new Select<>();
    private final Button run = new Button("Test", VaadinIcon.PLAY.create(), e -> start());
    private final Span cost = new Span();
    private final Select<Test> earlier = new Select<>();
    private final Button forget = new Button(VaadinIcon.TRASH.create(), e -> forget());
    private final Div state = new Div();
    /** The test being played: changed in place, so that no click on its button is lost. */
    private final Div running = new Div();
    private final ProgressBar bar = new ProgressBar();
    private final Span how = new Span();
    private final Button stop = new Button("Stop", VaadinIcon.STOP.create(), e -> {
        Test t = earlier.getValue();
        if (t != null && t.job() != null) {
            t.job().stop();
        }
    });
    /** Where a test is set up; folded away once there is one to look at. */
    private final NativeDetails setup = new NativeDetails("New test");
    private final TrialResult result;

    private Shown shown;
    private Map<Field, Integer> sizes = new EnumMap<>(Field.class);
    private Registration listening;
    /** The open tests at the last look; when one has ended the list is read again. */
    private List<String> open = List.of();
    private boolean filling;

    TrialPanel(CardFinder.Host host) {
        result = new TrialResult(host);
        addClassNames("analysis", "trial");
        Div about = new Div("How the bots do with the deck: five seats, twelve rounds, scored as a tournament round, four other decks drawn for each game. "
                + "They make no deals and don't talk, and a combo they don't know makes a deck look worse than it is.");
        about.addClassNames("analysis-line", "analysis-less");

        field.setItems(Field.values());
        field.setItemLabelGenerator(f -> f.label() + " (" + sizes.getOrDefault(f, 0) + ")");
        field.setValue(Set.of(Field.PRECONS));
        field.addValueChangeListener(e -> costs());
        games.setLabel("Games");
        games.setItems(100, 200, 500, 1000, 2000);
        games.setValue(200);
        games.setWidth("6.5em");
        games.addValueChangeListener(e -> costs());
        bot.setLabel("Played by");
        bot.setItems(DeckTrial.Bot.values());
        bot.setItemLabelGenerator(TrialPanel::name);
        bot.setValue(DeckTrial.Bot.RULES);
        bot.setWidth("11em");
        bot.setTooltipText("All five seats. The lookahead bot plays better and takes many times as long");
        bot.addValueChangeListener(e -> costs());
        against.setLabel("Compare with");
        against.setWidth("11em");
        against.setTooltipText("Both versions play every game at the same table, with the same opponents and the same luck, so a small change shows in fewer games");
        against.addValueChangeListener(e -> costs());
        run.addThemeVariants(ButtonVariant.PRIMARY);
        Div form = new Div(against, games, bot, run);
        form.addClassName("trial-form");
        cost.addClassName("analysis-less");

        earlier.setLabel("Tests of this deck");
        earlier.setItemLabelGenerator(TrialPanel::label);
        earlier.addValueChangeListener(e -> {
            if (!filling) {
                fill();
            }
        });
        forget.setTooltipText("Forget this test");
        forget.setAriaLabel("Forget this test");
        forget.addThemeVariants(ButtonVariant.TERTIARY);
        Div list = new Div(earlier, forget);
        list.addClassName("trial-form");
        earlier.addClassName("trial-earlier");
        state.addClassName("trial-state");
        setup.addClassName("trial-setup");
        setup.setContent(new Div(field, form, cost));
        stop.addThemeVariants(ButtonVariant.SMALL);
        stop.setTooltipText("The games played until now count");
        Div line = new Div(how, stop);
        line.addClassName("trial-progress");
        running.add(bar, line);
        running.addClassName("trial-state");
        add(about, setup, list, running, state, result);
    }

    static String name(DeckTrial.Bot b) {
        return b == DeckTrial.Bot.RULES ? "Rule bot" : "Lookahead bot";
    }

    private static String label(Test t) {
        StoredTrial s = t.stored();
        return (s.getVersion() == 0 ? "" : "Version " + s.getVersion() + (s.getAgainst() == null ? "" : " against " + s.getAgainst()) + " · ")
                + (s.getProposal() == null ? "" : s.getProposal() + " · ")
                + DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm").withZone(ZoneId.systemDefault()).format(s.getCreation().toInstant())
                + (t.job() != null ? " · open" : "");
    }

    void show(Shown deck) {
        boolean other = shown == null || !shown.id.equals(deck.id);
        shown = deck;
        try {
            sizes = trials.sizes(deck.id);
        } catch (Exception e) {
            log.error("The decks to play against could not be counted", e);
        }
        field.setItemLabelGenerator(f -> f.label() + " (" + sizes.getOrDefault(f, 0) + ")");
        field.setItemEnabledProvider(f -> sizes.getOrDefault(f, 0) > 0);
        Integer with = other ? null : against.getValue();
        List<Integer> versions = new java.util.ArrayList<>(List.of(0));
        deck.versions.stream().map(StoredDeckVersion::getNumber).filter(n -> n != deck.version).forEach(versions::add);
        against.setItems(versions);
        against.setItemLabelGenerator(n -> n == 0 ? "no other version" : "version " + n);
        against.setValue(with != null && versions.contains(with) ? with : 0);
        against.setVisible(versions.size() > 1);
        list(other ? null : earlier.getValue());
        if (other) {
            setup.setOpen(earlier.getValue() == null);
        }
        costs();
    }

    /** Reads the tests again and shows the one that was shown; the newest one when it is gone or null. */
    private void list(Test was) {
        try {
            List<Test> all = new java.util.ArrayList<>(trials.open(shown.id).reversed().stream().map(j -> new Test(j.stored(), j)).toList());
            open = all.stream().map(Test::id).toList();
            kept.ended(shown.id).stream().filter(s -> !open.contains(s.getUuid())).forEach(s -> all.add(new Test(s, null)));
            filling = true;
            earlier.setItems(all);
            earlier.setValue(all.stream().filter(t -> was != null && t.id().equals(was.id())).findFirst().orElse(all.isEmpty() ? null : all.getFirst()));
            earlier.getParent().orElseThrow().setVisible(!all.isEmpty());
        } catch (Exception e) {
            log.error("The tests of the deck {} could not be read", shown.id, e);
        } finally {
            filling = false;
        }
        fill();
    }

    /** What the chosen test found, or how far it is. */
    private void fill() {
        state.removeAll();
        Test t = earlier.getValue();
        forget.setVisible(t != null && t.job() == null);
        if (t == null) {
            result.clear();
            running.setVisible(false);
            return;
        }
        StoredTrial s = t.stored();
        Job j = t.job();
        boolean pairs = s.pairs();
        running.setVisible(j != null);
        if (j != null) {
            bar.setMax(s.getGames());
            bar.setValue(Math.min(j.finished(), s.getGames()));
            long left = j.secondsLeft();
            how.setText(j.stopping() ? "Stopping" : !j.playing() ? "Waits for your other test to end"
                    : j.finished() + " of " + s.getGames() + (pairs ? " pairs of games" : " games") + (left < 0 ? "" : ", about " + time(left) + " left"));
            stop.setEnabled(!j.stopping());
        }
        try {
            if (s.getVersion() != shown.version || !s.getCards().equals(shown.cards.fingerprint(shown.known.registry()))) {
                Div stale = new Div(s.getVersion() == 0 ? "The deck has changed since this test." : s.getCards().equals(shown.cards.fingerprint(shown.known.registry()))
                        ? "Of version " + s.getVersion() + ", which has the same cards." : "Of version " + s.getVersion() + ", not of the cards shown here.");
                stale.addClassName("trial-stale");
                state.add(stale);
            }
            var report = j == null ? s.report() : j.report();
            if (j == null && s.getState() == StoredTrial.State.STOPPED) {
                state.add(new Div("Stopped after " + report.games() + " of " + report.asked() + (pairs ? " pairs of games." : " games.")));
            }
            result.show(shown.known, s, report, j != null);
        } catch (RuntimeException e) {
            log.error("The test {} could not be shown", s.getUuid(), e);
            result.clear();
            state.add(new Div("This test can't be shown."));
        }
    }

    /** Shows the test with that id, when it is still there. */
    void choose(String id) {
        earlier.getListDataView().getItems().filter(t -> t.id().equals(id)).findFirst().ifPresent(earlier::setValue);
        setup.setOpen(false);
    }

    private int perGame() {
        return against.getValue() == null || against.getValue() == 0 ? 1 : 2;
    }

    private void costs() {
        if (shown == null || games.getValue() == null || bot.getValue() == null) {
            return;
        }
        String problem = shown.cards.problem(shown.known);
        int decks = field.getValue().stream().mapToInt(f -> sizes.getOrDefault(f, 0)).sum();
        run.setEnabled(problem == null && decks > 0);
        if (problem != null || decks == 0) {
            cost.setText(problem != null ? "The deck can't be played: " + problem + "." : "Choose decks to play against.");
            return;
        }
        int n = games.getValue();
        double seconds = trials.seconds(n * perGame(), bot.getValue());
        cost.setText("About " + time(Math.round(seconds)) + ". " + (perGame() == 2
                ? "Each version plays " + n + " games. A few cards changed show with a few hundred games, when they are worth about 0.2 victory points a game."
                : "The victory points will be known to about ±" + TrialResult.number(1.96 * DEVIATION / Math.sqrt(n), 2) + ".")
                + (decks < 4 ? " With so few decks the same one sits at the table more than once." : ""));
    }

    static String time(long seconds) {
        return seconds < 90 ? Math.max(1, seconds) + " s" : seconds < 5400 ? Math.round(seconds / 60.0) + " min" : TrialResult.number(seconds / 3600.0, 1) + " hours";
    }

    private void start() {
        try {
            Job j = trials.start(new Trials.Request(shown.id, shown.version == 0 ? null : shown.version, perGame() == 1 ? null : against.getValue(),
                    field.getValue(), games.getValue(), bot.getValue()));
            list(new Test(j.stored(), j));
            setup.setOpen(false);
        } catch (IllegalArgumentException e) {
            Notification.show("The test was not started: " + e.getMessage() + ".");
        } catch (Exception e) {
            log.error("The test of {} could not be started", shown.id, e);
            Notification.show("The test could not be started: " + e.getMessage());
        }
    }

    private void forget() {
        try {
            kept.forget(earlier.getValue().id());
        } catch (Exception e) {
            log.error("The test could not be forgotten", e);
            Notification.show("The test could not be forgotten: " + e.getMessage());
        }
        list(null);
    }

    // ---- while a test goes on ----------------------------------------------------------------------------------------

    @Override
    protected void onAttach(AttachEvent event) {
        super.onAttach(event);
        UI ui = event.getUI();
        listening = trials.listen(() -> {
            try {
                ui.access(this::again);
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

    private void again() {
        if (shown == null) {
            return;
        }
        List<String> now = trials.open(shown.id).reversed().stream().map(j -> j.stored().getUuid()).toList();
        if (!now.equals(open)) {
            list(earlier.getValue());
        } else if (earlier.getValue() != null && Objects.nonNull(earlier.getValue().job())) {
            fill();
        }
    }
}
