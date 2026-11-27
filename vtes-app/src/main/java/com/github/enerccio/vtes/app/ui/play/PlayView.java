package com.github.enerccio.vtes.app.ui.play;

import com.github.enerccio.vtes.app.play.LiveGame;
import com.github.enerccio.vtes.app.replay.Bot;
import com.github.enerccio.vtes.app.replay.CardLibrary.DeckOption;
import com.github.enerccio.vtes.app.replay.ReplayService;
import com.github.enerccio.vtes.app.replay.SavedGame;
import com.github.enerccio.vtes.app.replay.SavedGames;
import com.github.enerccio.vtes.app.ui.replay.TableCanvas;
import com.github.enerccio.vtes.engine.Deck;
import com.vaadin.flow.component.DetachEvent;
import com.vaadin.flow.component.Key;
import com.vaadin.flow.component.Shortcuts;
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
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Play a game against bots: choose the number of seats, a deck for each and which seat is yours (the others are bots),
 * type a seed, press Start. The table is the one of the replay ({@link TableCanvas}), but the other Methuselahs' hands and
 * uncontrolled regions are face down, and what the game asks you is written on the cards ({@link LiveGame}): click a
 * highlighted card for its options, or drag a card from your hand onto the table to play it. Only what has to be
 * decided stops the game; optional plays flash lightly and pass by themselves after a few seconds. The game can be
 * saved, to be replayed in {@code /replay}; it is saved when it ends and when you leave the page. An unfinished saved game
 * can be carried on (Resume), from the question you were looking at when it was saved.
 */
@Configurable(preConstruction = true)
public class PlayView extends VerticalLayout {

    private static final Logger log = LoggerFactory.getLogger(PlayView.class);

    static final int MAX_SEATS = 5;

    /** Who plays a seat. */
    enum Role {
        YOU("You", null), RULES("Rule bot", Bot.RULES), SEARCH("Search bot", Bot.SEARCH), LOOKAHEAD("Lookahead bot", Bot.LOOKAHEAD);

        final String label;
        final Bot bot;

        Role(String label, Bot bot) {
            this.label = label;
            this.bot = bot;
        }
    }

    /** How long an optional play waits before the table passes for you. */
    private record Grace(String label, int ms) {
    }

    @Autowired
    private ReplayService replays;

    @Autowired
    private SavedGames saves;

    private final Select<Integer> players = new Select<>();
    private final List<Select<DeckOption>> decks = new ArrayList<>();
    private final List<Select<Role>> roles = new ArrayList<>();
    private final HorizontalLayout seatRow = new HorizontalLayout();
    private final TextField seed = new TextField("Seed");
    private final Select<Grace> grace = new Select<>();
    private final Button save = new Button("Save", VaadinIcon.DOWNLOAD.create(), e -> save(true));
    private final Span status = new Span();
    private final Select<SavedGame> resumable = new Select<>();

    private final TableCanvas table = new TableCanvas();
    private final Div logPanel = new Div();
    private int logShown;
    private final List<Div> logLines = new ArrayList<>();

    private LiveGame live;
    private String saveId;
    private String saveTitle;
    private boolean savedAtEnd;

    public PlayView() {
        setSizeFull();
        setPadding(true);
        setSpacing(true);

        List<DeckOption> options = replays.library().decks();
        List<DeckOption> playable = options.stream().filter(DeckOption::playable).toList();
        for (int i = 0; i < MAX_SEATS; i++) {
            Select<DeckOption> d = new Select<>();
            d.setLabel(i == 0 ? "Seat 1 (goes first)" : "Seat " + (i + 1));
            d.setItems(options);
            d.setItemLabelGenerator(o -> o.playable() ? o.name() : o.name() + " (" + o.problem() + ")");
            d.setItemEnabledProvider(DeckOption::playable);
            d.setWidth("18em");
            if (!playable.isEmpty()) {
                d.setValue(playable.get(i % playable.size()));
            }
            decks.add(d);
            Select<Role> r = new Select<>();
            r.setLabel("Played by");
            r.setItems(Role.values());
            r.setItemLabelGenerator(x -> x.label);
            r.setValue(i == 0 ? Role.YOU : Role.RULES);
            r.setWidth("10em");
            int seat = i;
            r.addValueChangeListener(e -> {
                if (e.getValue() == Role.YOU) { // exactly one seat is yours
                    for (int k = 0; k < MAX_SEATS; k++) {
                        if (k != seat && roles.get(k).getValue() == Role.YOU) {
                            roles.get(k).setValue(Role.RULES);
                        }
                    }
                }
            });
            roles.add(r);
        }
        players.setLabel("Players");
        players.setItems(2, 3, 4, 5);
        players.setValue(5);
        players.setWidth("6em");
        players.addValueChangeListener(e -> showSeats());
        seed.setValue(String.valueOf(ThreadLocalRandom.current().nextInt(1, 1_000_000)));
        seed.setPattern("-?\\d{1,18}");
        seed.setWidth("9em");
        Button random = new Button(VaadinIcon.RANDOM.create(),
                e -> seed.setValue(String.valueOf(ThreadLocalRandom.current().nextInt(1, 1_000_000))));
        random.setTooltipText("A random seed");
        Button start = new Button("Start", VaadinIcon.PLAY_CIRCLE.create(), e -> start());
        start.addThemeVariants(ButtonVariant.PRIMARY);
        grace.setLabel("Optional plays");
        grace.setItems(new Grace("pass after 3 s", 3000), new Grace("pass after 5 s", 5000),
                new Grace("pass after 10 s", 10000), new Grace("wait for me", 0));
        grace.setItemLabelGenerator(Grace::label);
        grace.setValue(grace.getListDataView().getItem(1));
        grace.setWidth("11em");
        grace.setTooltipText("Optional plays (a reaction, the Edge) flash lightly and are passed for you after this time");
        grace.addValueChangeListener(e -> {
            if (live != null) {
                live.graceMs(e.getValue().ms());
                refresh();
            }
        });
        save.setEnabled(false);
        save.setTooltipText("Save the game to replay it in the replay page");

        seatRow.setDefaultVerticalComponentAlignment(FlexComponent.Alignment.BASELINE);
        seatRow.setWrap(true);
        seatRow.setWidthFull();
        showSeats();
        Button setupToggle = new Button("Setup", VaadinIcon.COG.create(), e -> seatRow.setVisible(!seatRow.isVisible()));
        setupToggle.setTooltipText("Show or hide the decks and who plays each seat");
        resumable.setLabel("Unfinished games");
        resumable.setWidth("26em");
        resumable.setEmptySelectionAllowed(false);
        resumable.setItemLabelGenerator(g -> g.title() + " · " + g.saved().atZone(java.time.ZoneId.systemDefault())
                .format(java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")));
        refreshResumable();
        Button resume = new Button("Resume", VaadinIcon.FORWARD.create(), e -> {
            if (resumable.getValue() == null) {
                error("Choose a saved game to carry on.");
            } else {
                resume(resumable.getValue());
            }
        });
        resume.setTooltipText("Carry on a saved game from where it was saved");
        HorizontalLayout top = new HorizontalLayout(players, seed, random, start, grace, save, setupToggle, resumable, resume);
        top.setWrap(true);
        top.setDefaultVerticalComponentAlignment(FlexComponent.Alignment.BASELINE);
        VerticalLayout setup = new VerticalLayout(top, seatRow);
        setup.setPadding(false);
        setup.setSpacing(false);
        setup.setWidthFull();

        table.setSizeFull();
        table.upright(false);
        table.onAnswer((seq, id) -> {
            if (live != null) {
                live.answer(seq, id);
                refresh();
            }
        });
        logPanel.addClassName("replay-log");
        logPanel.setSizeFull();
        SplitLayout split = new SplitLayout(table, logPanel);
        split.setSizeFull();
        split.setSplitterPosition(78);

        add(setup, split, status);
        expand(split);
        Shortcuts.addShortcutListener(this, table::pass, Key.KEY_N).listenOn(this);
        refresh();
    }

    /** Carries on the saved game with that id ({@code /play?resume=<id>}). */
    public void resume(String id) {
        saves.list().stream().filter(g -> g.id().equals(id)).findFirst().ifPresentOrElse(this::resume,
                () -> error("There is no saved game " + id + "."));
    }

    private void refreshResumable() {
        List<SavedGame> list = saves.list().stream().filter(SavedGame::resumable).toList();
        resumable.setItems(list);
        resumable.setEnabled(!list.isEmpty());
    }

    /** Carries on a saved game, saving to the same file. */
    private void resume(SavedGame save) {
        if (!save.resumable()) {
            error("That game is over: it can only be replayed.");
            return;
        }
        if (live != null && !savedAtEnd) {
            save(false); // the game left behind is kept
        }
        LiveGame resumed;
        try {
            resumed = LiveGame.resume(replays.library(), save);
        } catch (RuntimeException e) {
            log.warn("The saved game {} can't be resumed", save.id(), e);
            String changed = replays.library().registry().version().equals(save.version()) ? ""
                    : " (the card scripts changed since it was saved)";
            error("The game can't be carried on" + changed + ": " + e.getMessage());
            return;
        }
        seed.setValue(String.valueOf(save.seed()));
        begin(resumed, save.id(), save.title());
        if (live.prompt() != null) {
            Notification.show("Carried on from turn " + live.game().turnNumber() + ".", 3000, Notification.Position.BOTTOM_START);
        }
    }

    private void showSeats() {
        seatRow.removeAll();
        for (int i = 0; i < players.getValue(); i++) {
            seatRow.add(decks.get(i), roles.get(i));
        }
    }

    private void start() {
        long s;
        try {
            s = Long.parseLong(seed.getValue().trim());
        } catch (NumberFormatException e) {
            error("The seed must be a whole number.");
            return;
        }
        int n = players.getValue();
        List<Deck> chosen = new ArrayList<>();
        List<Bot> bots = new ArrayList<>();
        int human = -1;
        for (int i = 0; i < n; i++) {
            if (decks.get(i).getValue() == null) {
                error("Choose a deck for every seat.");
                return;
            }
            chosen.add(decks.get(i).getValue().deck());
            Role r = roles.get(i).getValue();
            bots.add(r.bot);
            if (r == Role.YOU) {
                human = i;
            }
        }
        if (human < 0) {
            error("Choose the seat you play.");
            return;
        }
        if (live != null && !savedAtEnd) {
            save(false); // the game left behind is kept
        }
        LiveGame started;
        try {
            started = LiveGame.start(replays.library(), chosen, bots, human, s);
        } catch (RuntimeException e) {
            log.error("The game failed to start", e);
            error("The game failed: " + e.getMessage());
            return;
        }
        begin(started, saves.newId(), String.join(" vs ", chosen.stream().map(Deck::name).toList()) + " (you: "
                + chosen.get(human).name() + ", seed " + s + ")");
    }

    private void begin(LiveGame game, String id, String title) {
        live = game;
        live.graceMs(grace.getValue().ms());
        saveId = id;
        saveTitle = title;
        savedAtEnd = false;
        logPanel.removeAll();
        logLines.clear();
        logShown = 0;
        save.setEnabled(true);
        seatRow.setVisible(false); // the table needs the room
        refresh();
    }

    /** Draws the table, the question and the log lines written since. */
    private void refresh() {
        if (live == null) {
            table.show(null);
            table.prompt(null);
            status.setText("");
            return;
        }
        try {
            table.viewSeat(live.human());
            table.show(live.table());
            table.notice(live.notice());
            table.prompt(live.prompt());
        } catch (RuntimeException e) {
            log.error("The game failed", e);
            error("The game failed: " + e.getMessage());
            return;
        }
        showLog();
        String result = live.result();
        if (live.over()) {
            status.setText(result == null ? "The game is over." : result);
            if (!savedAtEnd) {
                savedAtEnd = true;
                save(false);
            }
        } else {
            status.setText("");
        }
    }

    private void showLog() {
        List<String> lines = live.log();
        for (Div d : logLines) {
            d.removeClassName("current");
        }
        for (int i = logShown; i < lines.size(); i++) {
            Div d = new Div(lines.get(i));
            d.addClassNames("log-line", "current");
            if (lines.get(i).startsWith("turn ")) {
                d.addClassName("log-turn");
            }
            logLines.add(d);
            logPanel.add(d);
        }
        logShown = lines.size();
        if (!logLines.isEmpty()) {
            logLines.getLast().scrollIntoView();
        }
    }

    /** Saves the game as it stands (to the same file as before); {@code tell}: say where it went. */
    private void save(boolean tell) {
        if (live == null) {
            return;
        }
        try {
            saves.save(live.toSave(saveId, saveTitle, replays.library().registry().version()));
            refreshResumable();
            if (tell) {
                Notification n = Notification.show("Saved: it can be replayed in the replay page.", 4000, Notification.Position.BOTTOM_START);
                n.addThemeVariants(NotificationVariant.SUCCESS);
            }
        } catch (IOException | RuntimeException e) {
            log.error("The game could not be saved", e);
            if (tell) {
                error("Could not save the game: " + e.getMessage());
            }
        }
    }

    private static void error(String message) {
        Notification n = Notification.show(message, 5000, Notification.Position.MIDDLE);
        n.addThemeVariants(NotificationVariant.ERROR);
    }

    @Override
    protected void onDetach(DetachEvent detachEvent) {
        if (live != null) {
            save(false); // leaving the page keeps the game
        }
        super.onDetach(detachEvent);
    }
}
