package com.github.enerccio.vtes.app.ui.play;

import com.github.enerccio.llm.commons.domain.model.impl.AI;
import com.github.enerccio.llm.commons.domain.service.AIService;
import com.github.enerccio.llm.commons.domain.service.InferenceServices;
import com.github.enerccio.llm.commons.ui.dialogs.AIDialog;
import com.github.enerccio.vtes.app.play.Models;
import com.github.enerccio.vtes.app.play.PlatformModels;
import com.github.enerccio.vtes.app.play.GameRunner;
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
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Play a game against bots: choose the number of seats, a deck for each and which seat is yours (the others are bots),
 * type a seed, press Start. The table is the one of the replay ({@link TableCanvas}), but the other Methuselahs' hands and
 * uncontrolled regions are face down, and what the game asks you is written on the cards ({@link LiveGame}): click a
 * highlighted card for its options, or drag a card from your hand onto the table to play it. Only what has to be
 * decided stops the game; optional plays flash lightly and pass by themselves after a few seconds. The game can be
 * saved, to be replayed in {@code /replay}; it is saved when it ends and when you leave the page. An unfinished saved game
 * can be carried on (Resume), from the question you were looking at when it was saved.
 * <p>
 * With no seat yours the game is automatic: the bots play it by themselves while you watch, all cards face up, at the
 * speed you choose; it can be paused, saved and carried on like any other. A game with a model at the table (Claude, or an AI of the app) is
 * played in the background too, so the page stays usable while it thinks.
 */
@Configurable(preConstruction = true)
public class PlayView extends VerticalLayout {

    private static final Logger log = LoggerFactory.getLogger(PlayView.class);

    static final int MAX_SEATS = 5;

    /** Who plays a seat. */
    enum Role {
        YOU("You", null), RULES("Rule bot", Bot.RULES), SEARCH("Search bot", Bot.SEARCH), LOOKAHEAD("Lookahead bot", Bot.LOOKAHEAD),
        CLAUDE(Bot.CLAUDE.label(), Bot.CLAUDE), LOCAL(Bot.LOCAL.label(), Bot.LOCAL);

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

    /** How long each step of an automatic game stays on the table. */
    private record Pace(String label, int ms) {
    }

    @Autowired
    private ReplayService replays;

    @Autowired
    private SavedGames saves;

    @Autowired
    private AIService ais;

    @Autowired
    private InferenceServices inference;

    private final Select<Integer> players = new Select<>();
    private final List<Select<DeckOption>> decks = new ArrayList<>();
    private final List<Select<Role>> roles = new ArrayList<>();
    private final Select<AI> model = new Select<>();
    private final Button editModel = new Button("Edit", VaadinIcon.EDIT.create(), e -> editModel(this.model.getValue()));
    private final HorizontalLayout modelRow = new HorizontalLayout();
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

    private final Select<Pace> pace = new Select<>();
    private final Button pause = new Button("Pause", VaadinIcon.PAUSE.create(), e -> togglePause());

    private LiveGame live;
    /** Plays the game in the background, null when it is played as the person answers. */
    private GameRunner runner;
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
                showModel();
                if (e.getValue() == Role.YOU) { // one seat at most is yours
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
        players.addValueChangeListener(e -> {
            showSeats();
            showModel();
        });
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
            if (live != null && runner == null) { // a game in the background takes it with its next question
                live.graceMs(e.getValue().ms());
                refresh();
            }
        });
        pace.setLabel("Speed");
        pace.setItems(new Pace("slow", 2500), new Pace("normal", 1000), new Pace("fast", 250), new Pace("no waiting", 0));
        pace.setItemLabelGenerator(Pace::label);
        pace.setValue(pace.getListDataView().getItem(1));
        pace.setWidth("9em");
        pace.setTooltipText("How long each step of an automatic game stays on the table");
        pace.addValueChangeListener(e -> {
            if (runner != null && live.automatic()) {
                runner.pace(e.getValue().ms());
            }
        });
        pace.setVisible(false);
        pause.setVisible(false);
        save.setEnabled(false);
        save.setTooltipText("Save the game to replay it in the replay page");

        seatRow.setDefaultVerticalComponentAlignment(FlexComponent.Alignment.BASELINE);
        seatRow.setWrap(true);
        seatRow.setWidthFull();
        showSeats();
        Button setupToggle = new Button("Setup", VaadinIcon.COG.create(), e -> {
            seatRow.setVisible(!seatRow.isVisible());
            modelRow.setVisible(false);
            if (seatRow.isVisible()) {
                showModel();
            }
        });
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
        HorizontalLayout top = new HorizontalLayout(players, seed, random, start, grace, pace, pause, save, setupToggle, resumable, resume);
        top.setWrap(true);
        top.setDefaultVerticalComponentAlignment(FlexComponent.Alignment.BASELINE);
        model.setLabel("AI of the local model's seats");
        model.setWidth("22em");
        model.setItemLabelGenerator(AI::getName);
        model.setPlaceholder("Add one first");
        Button addModel = new Button("New AI", VaadinIcon.PLUS.create(), e -> editModel(null));
        modelRow.add(model, editModel, addModel);
        modelRow.setDefaultVerticalComponentAlignment(FlexComponent.Alignment.BASELINE);
        modelRow.setVisible(false);
        VerticalLayout setup = new VerticalLayout(top, seatRow);
        setup.addComponentAtIndex(2, modelRow);
        setup.setPadding(false);
        setup.setSpacing(false);
        setup.setWidthFull();

        table.setSizeFull();
        table.upright(false);
        table.onAnswer((seq, id) -> {
            if (runner != null) {
                runner.answer(seq, id);
            } else if (live != null) {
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
            resumed = background(save.human(), save.bots()) ? LiveGame.restore(replays.library(), save, saves.chat(save.id()), models(save.bots()))
                    : LiveGame.resume(replays.library(), save, saves.chat(save.id()));
        } catch (RuntimeException e) {
            log.warn("The saved game {} can't be resumed", save.id(), e);
            String changed = replays.library().registry().version().equals(save.version()) ? ""
                    : " (the card scripts changed since it was saved)";
            error("The game can't be carried on" + changed + ": " + e.getMessage());
            return;
        }
        seed.setValue(String.valueOf(save.seed()));
        begin(resumed, save.id(), save.title());
        if (!live.frame().over()) {
            Notification.show("Carried on from turn " + live.frame().turn() + ".", 3000, Notification.Position.BOTTOM_START);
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
        if (live != null && !savedAtEnd) {
            save(false); // the game left behind is kept
        }
        LiveGame started;
        try {
            started = background(human, bots) ? LiveGame.prepare(replays.library(), chosen, bots, human, s, models(bots))
                    : LiveGame.start(replays.library(), chosen, bots, human, s);
        } catch (RuntimeException e) {
            log.error("The game failed to start", e);
            error("The game failed: " + e.getMessage());
            return;
        }
        begin(started, saves.newId(), String.join(" vs ", chosen.stream().map(Deck::name).toList()) + " ("
                + (human < 0 ? "automatic" : "you: " + chosen.get(human).name()) + ", seed " + s + ")");
    }

    /** A game nobody plays, or with a model at the table, runs in the background. */
    private static boolean background(int human, List<Bot> bots) {
        return human < 0 || bots.stream().anyMatch(b -> b != null && b.model());
    }

    /** What plays the seats of the local model, null when there is none; made here for the user of the page. */
    private Models models(List<Bot> bots) {
        if (!bots.contains(Bot.LOCAL)) {
            return null;
        }
        if (model.getValue() == null) {
            modelRow.setVisible(true);
            throw new IllegalArgumentException("choose the AI that plays the local model's seats");
        }
        return new PlatformModels(inference, model.getValue());
    }

    /** The choice of the AI is there when a seat needs it. */
    private void showModel() {
        boolean needed = roles.stream().limit(players.getValue() == null ? 0 : players.getValue()).anyMatch(r -> r.getValue() == Role.LOCAL);
        if (needed && !modelRow.isVisible()) {
            refreshModels(null);
        }
        modelRow.setVisible(needed);
    }

    /** @param chosen the uuid of the AI to select, null to keep the choice */
    private void refreshModels(String chosen) {
        String keep = chosen != null ? chosen : model.getValue() == null ? null : model.getValue().getUuid();
        List<AI> all;
        try {
            all = ais.findAllForUser();
        } catch (Exception e) {
            log.error("The AIs could not be read", e);
            error("The AIs could not be read: " + e.getMessage());
            return;
        }
        model.setItems(all);
        all.stream().filter(a -> a.getUuid().equals(keep)).findFirst().or(() -> all.stream().findFirst()).ifPresent(model::setValue);
        editModel.setEnabled(!all.isEmpty());
    }

    private void editModel(AI ai) {
        AIDialog d = new AIDialog(ai);
        d.setOnSave(() -> refreshModels(ai == null ? null : ai.getUuid()));
        d.create();
        if (!d.isOpened()) {
            d.open();
        }
    }

    private void begin(LiveGame game, String id, String title) {
        stop();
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
        modelRow.setVisible(false);
        boolean automatic = live.automatic();
        grace.setVisible(!automatic);
        pace.setVisible(automatic);
        pause.setVisible(automatic || live.slow());
        showPause(false);
        refresh();
        if (automatic || live.slow()) {
            UI ui = UI.getCurrent();
            GameRunner[] mine = new GameRunner[1];
            AtomicBoolean waiting = new AtomicBoolean();
            mine[0] = new GameRunner(live, replays.library(), () -> {
                if (waiting.compareAndSet(false, true)) { // a page behind draws only the latest
                    ui.access(() -> {
                        waiting.set(false);
                        if (runner == mine[0]) {
                            refresh();
                        }
                    });
                }
            });
            runner = mine[0];
            runner.pace(automatic ? pace.getValue().ms() : 0);
            runner.start();
        }
    }

    private void stop() {
        if (runner != null) {
            runner.close();
            runner = null;
        }
    }

    private void togglePause() {
        if (runner != null) {
            runner.pause(!runner.paused());
            showPause(runner.paused());
            refresh();
        }
    }

    private void showPause(boolean paused) {
        pause.setText(paused ? "Continue" : "Pause");
        pause.setIcon((paused ? VaadinIcon.PLAY : VaadinIcon.PAUSE).create());
    }

    /** Draws the table, the question and the log lines written since. */
    private void refresh() {
        if (live == null) {
            table.show(null);
            table.prompt(null);
            status.setText("");
            return;
        }
        LiveGame.Frame f = live.frame();
        try {
            table.viewSeat(Math.max(0, live.human()));
            table.show(f.table());
            table.notice(f.notice());
            table.prompt(f.prompt());
        } catch (RuntimeException e) {
            log.error("The game failed", e);
            error("The game failed: " + e.getMessage());
            return;
        }
        showLog(f.log());
        if (f.over()) {
            pause.setVisible(false);
            status.setText(f.result() == null ? "The game is over." : f.result());
            if (!savedAtEnd) {
                savedAtEnd = true;
                save(false);
            }
        } else if (runner != null && runner.failure() != null) {
            status.setText("The game failed: " + runner.failure());
        } else {
            boolean paused = runner != null && runner.paused();
            status.setText((paused ? "Paused. " : f.thinking() == null ? "" : f.thinking() + " is thinking\u2026 ") + (f.warning() == null ? "" : f.warning()));
        }
    }

    private void showLog(List<String> lines) {
        for (Div d : logLines) {
            d.removeClassName("current");
        }
        for (int i = logShown; i < lines.size(); i++) {
            Div d = new Div(lines.get(i));
            d.addClassNames("log-line", "current");
            if (lines.get(i).startsWith(LiveGame.REASON)) {
                d.addClassName("log-reason");
            }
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
            saves.saveChat(saveId, live.chat());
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
            stop();
        }
        super.onDetach(detachEvent);
    }
}
