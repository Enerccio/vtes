package com.github.enerccio.vtes.app.ui.replay;

import com.github.enerccio.vtes.app.replay.Bot;
import com.github.enerccio.vtes.app.replay.CardLibrary.DeckOption;
import com.github.enerccio.vtes.app.replay.Replay;
import com.github.enerccio.vtes.app.replay.ReplayService;
import com.vaadin.flow.component.AttachEvent;
import com.vaadin.flow.component.DetachEvent;
import com.vaadin.flow.component.Key;
import com.vaadin.flow.component.Shortcuts;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.notification.Notification;
import com.vaadin.flow.component.notification.NotificationVariant;
import com.vaadin.flow.component.orderedlayout.FlexComponent;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.select.Select;
import com.vaadin.flow.component.splitlayout.SplitLayout;
import com.vaadin.flow.component.textfield.TextField;
import com.vaadin.flow.shared.Registration;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Watch a bot game: choose a deck and a bot for each of the two seats, type a seed, press Play. The game is played to
 * the end at once ({@link ReplayService}); then the buttons (or the arrow keys) step through it, the table drawn on a
 * canvas and the log beside it, lines of the current step marked and later lines hidden.
 */
@Configurable(preConstruction = true)
public class ReplayView extends VerticalLayout {

    static final int AUTOPLAY_MS = 600;

    @Autowired
    private ReplayService replays;

    private final Select<DeckOption> deck0 = deckSelect("Seat 1 (goes first)");
    private final Select<DeckOption> deck1 = deckSelect("Seat 2");
    private final Select<Bot> bot0 = botSelect();
    private final Select<Bot> bot1 = botSelect();
    private final TextField seed = new TextField("Seed");
    private final Span result = new Span();

    private final TableCanvas table = new TableCanvas();
    private final Div logPanel = new Div();
    private final List<Div> lines = new ArrayList<>();

    private final Button first = new Button(VaadinIcon.FAST_BACKWARD.create(), e -> go(0));
    private final Button back = new Button(VaadinIcon.STEP_BACKWARD.create(), e -> go(this.step - 1));
    private final Button play = new Button(VaadinIcon.PLAY.create(), e -> toggleAutoplay());
    private final Button forward = new Button(VaadinIcon.STEP_FORWARD.create(), e -> go(this.step + 1));
    private final Button last = new Button(VaadinIcon.FAST_FORWARD.create(), e -> go(Integer.MAX_VALUE));
    private final Span position = new Span();

    private Replay replay;
    private int step;
    /** The log lines shown: {@code [0, shownTo)}; the current step's are {@code [currentFrom, shownTo)}. */
    private int shownTo;
    private int currentFrom;
    private Registration poll;

    public ReplayView(Runnable logout) {
        setSizeFull();
        setPadding(true);
        setSpacing(true);

        List<DeckOption> decks = replays.library().decks();
        deck0.setItems(decks);
        deck1.setItems(decks);
        List<DeckOption> playable = decks.stream().filter(DeckOption::playable).toList();
        if (!playable.isEmpty()) {
            deck0.setValue(playable.getFirst());
            deck1.setValue(playable.size() > 1 ? playable.get(1) : playable.getFirst());
        }
        seed.setValue("1");
        seed.setPattern("-?\\d{1,18}");
        seed.setWidth("9em");
        Button random = new Button(VaadinIcon.RANDOM.create(),
                e -> seed.setValue(String.valueOf(ThreadLocalRandom.current().nextInt(1, 1_000_000))));
        random.setTooltipText("A random seed");
        Button start = new Button("Play", VaadinIcon.PLAY_CIRCLE.create(), e -> start());
        start.addThemeVariants(ButtonVariant.PRIMARY);
        Button exit = new Button("Log out", VaadinIcon.SIGN_OUT.create(), e -> logout.run());
        exit.addThemeVariants(ButtonVariant.TERTIARY);

        HorizontalLayout setup = new HorizontalLayout(deck0, bot0, new Span("vs"), deck1, bot1, seed, random, start);
        setup.setDefaultVerticalComponentAlignment(FlexComponent.Alignment.BASELINE);
        setup.setWrap(true);
        HorizontalLayout header = new HorizontalLayout(setup, exit);
        header.setWidthFull();
        header.expand(setup);
        header.setDefaultVerticalComponentAlignment(FlexComponent.Alignment.CENTER);

        table.setSizeFull();
        logPanel.addClassName("replay-log");
        logPanel.setSizeFull();
        SplitLayout split = new SplitLayout(table, logPanel);
        split.setSizeFull();
        split.setSplitterPosition(72);

        first.setTooltipText("To the start");
        back.setTooltipText("Step back (←)");
        play.setTooltipText("Play / pause (space)");
        forward.setTooltipText("Step forward (→)");
        last.setTooltipText("To the end");
        HorizontalLayout controls = new HorizontalLayout(first, back, play, forward, last, position);
        controls.setDefaultVerticalComponentAlignment(FlexComponent.Alignment.CENTER);
        HorizontalLayout footer = new HorizontalLayout(controls, result);
        footer.setWidthFull();
        footer.expand(controls);
        footer.setDefaultVerticalComponentAlignment(FlexComponent.Alignment.CENTER);

        add(header, split, footer);
        expand(split);

        Shortcuts.addShortcutListener(this, () -> go(step - 1), Key.ARROW_LEFT).listenOn(this);
        Shortcuts.addShortcutListener(this, () -> go(step + 1), Key.ARROW_RIGHT).listenOn(this);
        Shortcuts.addShortcutListener(this, this::toggleAutoplay, Key.SPACE).listenOn(this);
        update();
    }

    private static Select<DeckOption> deckSelect(String label) {
        Select<DeckOption> s = new Select<>();
        s.setLabel(label);
        s.setItemLabelGenerator(d -> d.playable() ? d.name() : d.name() + " (" + d.problem() + ")");
        s.setItemEnabledProvider(DeckOption::playable);
        s.setWidth("18em");
        return s;
    }

    private static Select<Bot> botSelect() {
        Select<Bot> s = new Select<>();
        s.setLabel("Played by");
        s.setItems(Bot.values());
        s.setItemLabelGenerator(Bot::label);
        s.setValue(Bot.RULES);
        s.setWidth("10em");
        return s;
    }

    private void start() {
        long s;
        try {
            s = Long.parseLong(seed.getValue().trim());
        } catch (NumberFormatException e) {
            error("The seed must be a whole number.");
            return;
        }
        if (deck0.getValue() == null || deck1.getValue() == null) {
            error("Choose a deck for both seats.");
            return;
        }
        stopAutoplay();
        try {
            replay = replays.play(List.of(deck0.getValue().deck(), deck1.getValue().deck()),
                    List.of(bot0.getValue(), bot1.getValue()), s);
        } catch (RuntimeException e) {
            error("The game failed: " + e.getMessage());
            return;
        }
        logPanel.removeAll();
        lines.clear();
        for (String line : replay.log()) {
            Div d = new Div(line);
            d.addClassNames("log-line", "future");
            if (line.startsWith("turn ")) {
                d.addClassName("log-turn");
            }
            lines.add(d);
        }
        logPanel.add(lines.toArray(Div[]::new));
        shownTo = 0;
        currentFrom = 0;
        result.setText(replay.result() + " · " + (replay.steps().size() - 1) + " steps, " + replay.answers().size()
                + " decisions");
        step = -1;
        go(0);
    }

    private void go(int target) {
        if (replay == null) {
            return;
        }
        int n = replay.steps().size();
        int to = Math.max(0, Math.min(n - 1, target));
        if (to == step) {
            if (to == n - 1) {
                stopAutoplay();
            }
            return;
        }
        step = to;
        Replay.Step s = replay.steps().get(step);
        showLog(s.logFrom(), s.logTo());
        table.show(s.table());
        if (step == n - 1) {
            stopAutoplay();
        }
        update();
    }

    /** Shows lines {@code [0, to)}, marking {@code [from, to)}; only the lines that change are touched. */
    private void showLog(int from, int to) {
        for (int i = Math.min(to, shownTo); i < Math.max(to, shownTo); i++) {
            lines.get(i).setClassName("future", i >= to);
        }
        for (int i = currentFrom; i < shownTo; i++) {
            lines.get(i).removeClassName("current");
        }
        for (int i = from; i < to; i++) {
            lines.get(i).addClassName("current");
        }
        shownTo = to;
        currentFrom = from;
        if (to > 0) {
            lines.get(to - 1).scrollIntoView();
        }
    }

    private void update() {
        boolean loaded = replay != null;
        int n = loaded ? replay.steps().size() : 0;
        first.setEnabled(loaded && step > 0);
        back.setEnabled(loaded && step > 0);
        forward.setEnabled(loaded && step < n - 1);
        last.setEnabled(loaded && step < n - 1);
        play.setEnabled(loaded && step < n - 1);
        play.setIcon(poll == null ? VaadinIcon.PLAY.create() : VaadinIcon.PAUSE.create());
        if (!loaded) {
            position.setText("No game yet");
            return;
        }
        Replay.Step s = replay.steps().get(step);
        position.setText("Step " + step + " / " + (n - 1) + " · turn " + s.table().turn()
                + (s.decision() == null ? "" : " · " + s.decision()));
    }

    private void toggleAutoplay() {
        if (poll != null) {
            stopAutoplay();
        } else if (replay != null && step < replay.steps().size() - 1) {
            UI ui = UI.getCurrent();
            ui.setPollInterval(AUTOPLAY_MS);
            poll = ui.addPollListener(e -> go(this.step + 1));
            update();
        }
    }

    private void stopAutoplay() {
        if (poll != null) {
            poll.remove();
            poll = null;
            getUI().ifPresent(ui -> ui.setPollInterval(-1));
            update();
        }
    }

    private static void error(String message) {
        Notification n = Notification.show(message, 5000, Notification.Position.MIDDLE);
        n.addThemeVariants(NotificationVariant.ERROR);
    }

    @Override
    protected void onDetach(DetachEvent detachEvent) {
        stopAutoplay();
        super.onDetach(detachEvent);
    }

    @Override
    protected void onAttach(AttachEvent attachEvent) {
        super.onAttach(attachEvent);
        table.show(replay == null ? null : replay.steps().get(step).table());
    }
}
