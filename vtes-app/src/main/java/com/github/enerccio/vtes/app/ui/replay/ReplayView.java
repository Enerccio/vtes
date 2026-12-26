package com.github.enerccio.vtes.app.ui.replay;

import com.github.enerccio.llm.commons.domain.security.model.User;
import com.github.enerccio.vtes.bots.llm.Chat;
import com.github.enerccio.vtes.app.cards.CardTries;
import com.github.enerccio.vtes.app.cards.CustomCardImages;
import com.github.enerccio.vtes.app.cards.CustomCards;
import com.github.enerccio.vtes.app.replay.Bot;
import com.github.enerccio.vtes.app.decks.DeckShelf;
import com.github.enerccio.vtes.app.replay.CardLibrary.DeckOption;
import com.github.enerccio.vtes.app.replay.GameCards;
import com.github.enerccio.vtes.app.replay.Replay;
import com.github.enerccio.vtes.app.replay.ReplayService;
import com.github.enerccio.vtes.app.replay.SavedGame;
import com.github.enerccio.vtes.app.replay.SavedGames;
import com.github.enerccio.vtes.app.producttests.ProductTests;
import com.github.enerccio.vtes.app.tournaments.Tournaments;
import com.github.enerccio.vtes.app.ui.Panels;
import com.vaadin.flow.component.AttachEvent;
import com.vaadin.flow.component.DetachEvent;
import com.vaadin.flow.component.Key;
import com.vaadin.flow.component.Shortcuts;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.checkbox.Checkbox;
import com.vaadin.flow.component.html.Anchor;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Input;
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
import com.vaadin.flow.data.value.ValueChangeMode;
import com.vaadin.flow.shared.Registration;
import com.github.enerccio.vtes.dsl.ir.Ir;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Watch a bot game: choose the number of seats (2 to 5) and a deck and a bot for each, type a seed, press Play. The game is played to
 * the end at once ({@link ReplayService}); then the buttons (or the arrow keys) step through it, the table drawn on a
 * canvas and the log beside it, lines of the current step marked and later lines hidden. On a small window the table has the page, with the
 * controls under it (a slider and the turns too), and the choice of a game, the look of the table and the log open over it ({@link Panels}).
 */
@Configurable(preConstruction = true)
public class ReplayView extends VerticalLayout {

    private static final Logger log = LoggerFactory.getLogger(ReplayView.class);

    /** How long a step stays when the replay plays by itself; a wide window has the normal speed only. */
    private enum Speed {
        NORMAL("1\u00d7", 600), FAST("2\u00d7", 300), SLOW("\u00bd\u00d7", 1200);

        final String label;
        final int ms;

        Speed(String label, int ms) {
            this.label = label;
            this.ms = ms;
        }

        Speed next() {
            return values()[(ordinal() + 1) % values().length];
        }
    }

    @Autowired
    private ReplayService replays;

    @Autowired
    private DeckShelf shelf;

    @Autowired
    private SavedGames saves;

    @Autowired
    private CardTries tries;

    @Autowired
    private Tournaments tournaments;

    @Autowired
    private com.github.enerccio.vtes.app.tables.Tables tables;

    @Autowired
    private ProductTests tests;

    @Autowired
    private CustomCards customs;

    @Autowired
    private CustomCardImages images;

    @Autowired
    private User user;

    static final int MAX_SEATS = 5;

    private final Select<Integer> players = new Select<>();
    /** One deck and one bot per possible seat; the first {@code players} are shown. */
    private final List<Select<DeckOption>> decks = new ArrayList<>();
    private final List<Select<Bot>> bots = new ArrayList<>();
    private final Select<Integer> camera = new Select<>();
    /** The draft effects of the game about to be shown, when it has them. */
    private java.util.Map<Integer, String> drafts = java.util.Map.of();
    private final Checkbox follow = new Checkbox("Follow turn", true);
    private final Checkbox upright = new Checkbox("Upright layout", false);
    private final Checkbox flip = new Checkbox("Flip cards", false);
    private final Checkbox seatBySeat = Panels.small(new Checkbox("Seat by seat", true));
    private final HorizontalLayout seatRow = new HorizontalLayout();
    private final TextField seed = new TextField("Seed");
    private final Select<SavedGame> saved = new Select<>();
    private final Span result = new Span();
    /** Who played the seats of a saved game. */
    private final Span playedBy = new Span();

    private final TableCanvas table = new TableCanvas();
    private final Div logPanel = new Div();
    private final List<Div> lines = new ArrayList<>();
    private final ChatPanel chat = new ChatPanel(this::showAnswer);
    private final com.vaadin.flow.component.tabs.TabSheet side = new com.vaadin.flow.component.tabs.TabSheet();
    private com.vaadin.flow.component.tabs.Tab chatTab;

    private final Button first = new Button(VaadinIcon.FAST_BACKWARD.create(), e -> go(0));
    private final Button back = new Button(VaadinIcon.STEP_BACKWARD.create(), e -> go(this.step - 1));
    private final Button play = new Button(VaadinIcon.PLAY.create(), e -> toggleAutoplay());
    private final Button forward = new Button(VaadinIcon.STEP_FORWARD.create(), e -> go(this.step + 1));
    private final Button last = new Button(VaadinIcon.FAST_FORWARD.create(), e -> go(Integer.MAX_VALUE));
    private final Span position = new Span();
    private Speed pace = Speed.NORMAL;
    private final Button speed = Panels.small(new Button(pace.label, e -> speed(this.pace.next())));
    /** The first step of each turn. */
    private final Select<Integer> turns = new Select<>();
    private List<Integer> turnSteps = List.of();
    private final Input slider = new Input();
    private final Panels panels = new Panels(this);
    private final Button chooseGame = panels.button("game", "Game", VaadinIcon.COG, () -> {
    });
    private final Button look = panels.button("look", "View", VaadinIcon.EYE, () -> {
    });
    private final Button besides = panels.button("side", "Log", VaadinIcon.LINES, this::revealLog);

    private VerticalLayout setup;
    /** Instead of the setup while a card is tried: which card, and what is to know of the game. */
    private final HorizontalLayout tryBar = new HorizontalLayout();
    /** Counts the games of tried cards: only the last one asked for is shown. */
    private volatile int trying;

    private Replay replay;
    private int step;
    /** The log lines shown: {@code [0, shownTo)}; the current step's are {@code [currentFrom, shownTo)}. */
    private int shownTo;
    private int currentFrom;
    private Registration poll;

    public ReplayView() {
        setSizeFull();
        addClassNames("page-fill", "replay-page");
        setPadding(true);
        setSpacing(true);

        List<DeckOption> options = shelf.options();
        List<DeckOption> playable = replays.library().decks().stream().filter(DeckOption::playable).toList(); // to begin with, the bundled ones
        for (int i = 0; i < MAX_SEATS; i++) {
            Select<DeckOption> d = deckSelect(i == 0 ? "Seat 1 (goes first)" : "Seat " + (i + 1));
            d.setItems(options);
            if (!playable.isEmpty()) {
                d.setValue(playable.get(i % playable.size()));
            }
            decks.add(d);
            bots.add(botSelect());
        }
        players.setLabel("Players");
        players.setItems(2, 3, 4, 5);
        players.setValue(2);
        players.setWidth("6em");
        players.addValueChangeListener(e -> showSeats());
        seed.setValue("1");
        seed.setPattern("-?\\d{1,18}");
        seed.setWidth("9em");
        Button random = new Button(VaadinIcon.RANDOM.create(),
                e -> seed.setValue(String.valueOf(ThreadLocalRandom.current().nextInt(1, 1_000_000))));
        random.setTooltipText("A random seed");
        Button start = new Button("Play", VaadinIcon.PLAY_CIRCLE.create(), e -> start());
        start.addThemeVariants(ButtonVariant.PRIMARY);

        seatRow.setDefaultVerticalComponentAlignment(FlexComponent.Alignment.BASELINE);
        seatRow.setWrap(true);
        seatRow.setWidthFull();
        showSeats();
        camera.setLabel("Camera");
        camera.setWidth("14em");
        camera.setEnabled(false);
        camera.addValueChangeListener(e -> {
            if (e.getValue() != null) {
                table.viewSeat(e.getValue());
            }
        });
        follow.setTooltipText("Turn the table so the Methuselah whose turn it is faces you");
        HorizontalLayout options2 = new HorizontalLayout(new Div(players, seed, random, start), new Div(camera, follow, seatBySeat, upright, flip));
        options2.getComponentAt(0).addClassNames("setup-part", "setup-game");
        options2.getComponentAt(1).addClassNames("setup-part", "setup-look");
        seatBySeat.addValueChangeListener(e -> table.seatBySeat(e.getValue()));
        upright.setTooltipText("Lay every seat out upright, facing you, keeping its place around the table");
        upright.addValueChangeListener(e -> {
            table.upright(e.getValue());
            flip.setEnabled(!e.getValue());
        });
        flip.setTooltipText("In the turned layout, draw the cards of the seats facing away from you upside down, so they read straight");
        flip.addValueChangeListener(e -> table.flip(e.getValue()));
        options2.setWrap(true);
        options2.setDefaultVerticalComponentAlignment(FlexComponent.Alignment.BASELINE);
        saved.setLabel("Saved games");
        saved.setWidth("32em");
        saved.setItemLabelGenerator(g -> g.title() + " · " + g.saved().atZone(java.time.ZoneId.systemDefault())
                .format(java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")) + (g.result() == null ? " · unfinished" : ""));
        Button load = new Button("Replay it", VaadinIcon.FOLDER_OPEN.create(), e -> loadSaved());
        Button carryOn = new Button("Carry on playing", VaadinIcon.FORWARD.create(), e -> {
            SavedGame g = saved.getValue();
            if (g == null || !g.resumable()) {
                error("Choose an unfinished game you played.");
            } else {
                getUI().ifPresent(ui -> ui.navigate("play", com.vaadin.flow.router.QueryParameters.of("resume", g.id())));
            }
        });
        carryOn.setTooltipText("Carry on an unfinished game in the play page, from where it was saved");
        Button reload = new Button(VaadinIcon.REFRESH.create(), e -> refreshSaved());
        reload.setTooltipText("Look for saved games again");
        refreshSaved();
        HorizontalLayout savedRow = new HorizontalLayout(saved, load, carryOn, reload);
        savedRow.setWrap(true);
        savedRow.setDefaultVerticalComponentAlignment(FlexComponent.Alignment.BASELINE);
        setup = new VerticalLayout(options2, seatRow, savedRow);
        setup.addClassName("replay-setup");
        seatRow.addClassNames("setup-game", "replay-seats");
        savedRow.addClassNames("setup-game", "replay-seats");
        setup.setPadding(false);
        setup.setSpacing(false);
        setup.setWidthFull();

        table.setSizeFull();
        table.fills(true);
        logPanel.addClassName("replay-log");
        logPanel.setSizeFull();
        side.add("Log", logPanel);
        chatTab = side.add("Model chat", chat);
        chatTab.setVisible(false);
        side.setSizeFull();
        side.addClassName("panel-side");
        SplitLayout split = new SplitLayout(table, side);
        split.setSizeFull();
        split.addClassName("compact-split");
        split.setSplitterPosition(72);

        first.setTooltipText("To the start");
        back.setTooltipText("Step back (←)");
        play.setTooltipText("Play / pause (space)");
        forward.setTooltipText("Step forward (→)");
        last.setTooltipText("To the end");
        HorizontalLayout controls = new HorizontalLayout(first, back, play, forward, last, speed, position);
        controls.addClassName("replay-controls");
        speed.setTooltipText("Speed");
        position.addClassName("replay-position");
        turns.setAriaLabel("Turn");
        turns.addValueChangeListener(e -> {
            if (e.isFromClient() && e.getValue() != null) {
                stopAutoplay();
                go(e.getValue());
            }
        });
        slider.setType("range");
        slider.setAriaLabel("Step");
        slider.getElement().setAttribute("min", "0");
        slider.setValueChangeMode(ValueChangeMode.TIMEOUT);
        slider.setValueChangeTimeout(150);
        slider.addValueChangeListener(e -> {
            if (e.isFromClient() && e.getValue() != null && e.getValue().matches("\\d{1,9}")) {
                stopAutoplay();
                go(Integer.parseInt(e.getValue()));
            }
        });
        Div jump = Panels.small(new Div(turns, slider));
        jump.addClassName("replay-jump");
        Div bar = Panels.small(new Div(chooseGame, look, besides));
        bar.addClassName("compact-bar");
        controls.setWrap(true);
        controls.setDefaultVerticalComponentAlignment(FlexComponent.Alignment.CENTER);
        HorizontalLayout footer = new HorizontalLayout(controls, jump, bar, result);
        footer.addClassName("replay-foot");
        result.addClassName("replay-result");
        footer.setWidthFull();
        footer.expand(controls);
        footer.setDefaultVerticalComponentAlignment(FlexComponent.Alignment.CENTER);

        tryBar.setVisible(false);
        tryBar.setWrap(true);
        tryBar.setDefaultVerticalComponentAlignment(FlexComponent.Alignment.CENTER);
        add(tryBar, setup, playedBy, split, footer);
        playedBy.addClassName("deck-facts");
        playedBy.setVisible(false);
        expand(split);

        Shortcuts.addShortcutListener(this, () -> go(step - 1), Key.ARROW_LEFT).listenOn(this);
        Shortcuts.addShortcutListener(this, () -> go(step + 1), Key.ARROW_RIGHT).listenOn(this);
        Shortcuts.addShortcutListener(this, this::toggleAutoplay, Key.SPACE).listenOn(this);
        update();
        panels.open("game");
    }

    /** A game of bots with the draft of a card of the user's ({@code /replay?card=<uuid>}), open where the card is used. */
    public void tryCard(String uuid) {
        tryCard(uuid, 1);
    }

    private void tryCard(String uuid, long from) {
        setup.setVisible(false);
        chooseGame.setVisible(false);
        look.setVisible(false);
        panels.close();
        tryBar.setVisible(true);
        tryBar.removeAll();
        Anchor back = new Anchor("cards/" + uuid, "Back to the card");
        Ir.CardProgram card;
        try {
            card = tries.draft(uuid);
        } catch (Exception e) {
            tryBar.add(new Span("The card can't be tried: " + e.getMessage()), back);
            return;
        }
        tryBar.add(new Span("The bots play games with " + card.name() + " in the first hand\u2026"), back);
        int mine = ++trying;
        UI ui = UI.getCurrent();
        Thread.ofVirtual().name("card game").start(() -> {
            CardTries.Shown[] shown = new CardTries.Shown[1];
            String[] failed = new String[1];
            try {
                shown[0] = tries.watch(card, from, () -> trying != mine);
            } catch (RuntimeException e) {
                log.error("The game with {} failed", card.name(), e);
                failed[0] = String.valueOf(e.getMessage());
            }
            ui.access(() -> {
                if (trying != mine) {
                    return;
                }
                tryBar.removeAll();
                if (shown[0] == null) {
                    tryBar.add(new Span("The game failed: " + failed[0]), back);
                    return;
                }
                CardTries.Shown s = shown[0];
                Button again = new Button("Another game", VaadinIcon.RANDOM.create(), e -> tryCard(uuid, s.table().seed() + 1));
                Button play = new Button("Play it yourself", VaadinIcon.PLAY_CIRCLE.create(), e -> getUI().ifPresent(u -> u.navigate("play", com.vaadin.flow.router.QueryParameters.of("card", uuid))));
                Span what = new Span(s.replay().result().startsWith(ReplayService.STOPPED) ? s.replay().result()
                        : s.used() ? "This is where " + card.name() + " is used first." : s.note());
                tryBar.add(what, again, play, back);
                if (s.used() && s.note() != null) {
                    tryBar.add(new Span(s.note()));
                }
                stopAutoplay();
                replay = s.replay();
                table.pictures(java.util.Map.of(card.id(), "card-image/draft/" + uuid + ".jpg?t=" + System.currentTimeMillis()));
                show(s.table().decks().size(), List.of(), List.of());
                go(s.step());
            });
        });
    }

    /** The deck and bot selects of the chosen number of seats, in seat order. */
    private void showSeats() {
        seatRow.removeAll();
        for (int i = 0; i < players.getValue(); i++) {
            seatRow.add(decks.get(i), bots.get(i));
        }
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
        s.setItems(java.util.Arrays.stream(Bot.values()).filter(Bot::quick).toList()); // a model's game is watched in the play page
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
        int n = players.getValue();
        List<com.github.enerccio.vtes.engine.Deck> chosen = new ArrayList<>();
        List<Bot> chosenBots = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            if (decks.get(i).getValue() == null) {
                error("Choose a deck for every seat.");
                return;
            }
            chosen.add(decks.get(i).getValue().deck());
            chosenBots.add(bots.get(i).getValue());
        }
        stopAutoplay();
        try {
            GameCards cards = shelf.game(chosen);
            replay = replays.play(cards.registry(), chosen, chosenBots, s, ReplayService.TURN_LIMIT);
            pictures(cards.scripts());
        } catch (RuntimeException e) {
            error("The game failed: " + e.getMessage());
            return;
        }
        show(n, List.of(), List.of());
    }

    /** The pictures of the custom cards as the game has them. */
    private void pictures(java.util.Map<Integer, String> scripts) {
        try {
            table.pictures(images.played(user, scripts));
        } catch (Exception e) {
            log.warn("The custom cards of a game have no pictures", e);
            table.pictures(java.util.Map.of());
        }
    }

    private void refreshSaved() {
        List<SavedGame> together;
        try {
            together = tables.games();
        } catch (Exception e) {
            log.error("The games of the user's tables could not be read", e);
            together = List.of();
        }
        saved.setItems(java.util.stream.Stream.concat(saves.list().stream().filter(g -> !g.withheld()), together.stream()).sorted(java.util.Comparator.comparing(SavedGame::saved).reversed()).toList());
    }

    /** Replays the saved game with that id ({@code /replay?game=<id>}). */
    public void open(String id) {
        if (SavedGames.packed(id)) {
            try {
                replay(SavedGames.isTable(id) ? tables.game(id) : ProductTests.isGame(id) ? tests.game(id) : tournaments.game(id));
            } catch (IllegalArgumentException e) {
                error(e.getMessage());
            } catch (Exception e) {
                log.error("The game {} of a tournament could not be read", id, e);
                error("The game could not be read: " + e.getMessage());
            }
            return;
        }
        saved.getListDataView().getItems().filter(g -> g.id().equals(id)).findFirst().ifPresentOrElse(g -> {
            saved.setValue(g);
            loadSaved();
        }, () -> error(saves.list().stream().anyMatch(g -> g.id().equals(id) && g.withheld())
                ? "Several people are still playing this game. It can be replayed when it is over." : "There is no saved game " + id + "."));
    }

    /** A game saved in the play page, replayed from its answers. */
    private void loadSaved() {
        SavedGame g = saved.getValue();
        if (g == null) {
            error("Choose a saved game.");
            return;
        }
        replay(g);
    }

    private void replay(SavedGame g) {
        stopAutoplay();
        try {
            replay = replays.replay(g, customs.of(g.cards()));
            drafts = GameCards.draftTexts(g.registry(customs.of(g.cards())), g.decks());
            pictures(g.cards());
        } catch (RuntimeException e) {
            error(e.getMessage());
            return;
        }
        show(g.decks().size(), saves.chat(g.id()), java.util.stream.IntStream.range(0, g.decks().size()).mapToObj(g::player).map(p -> p == null ? null : p.name()).toList());
        playedBy.setText("Played by: " + String.join(", ", java.util.stream.IntStream.range(0, g.decks().size()).mapToObj(i -> "seat " + (i + 1) + " " + g.who(i)).toList()));
        playedBy.setVisible(true);
    }

    /** Goes to the step an answer led to. */
    private void showAnswer(int answer) {
        stopAutoplay();
        int i = 0;
        while (replay != null && i < replay.steps().size() - 1 && replay.steps().get(i).answered() <= answer) {
            i++;
        }
        go(i);
    }

    /**
     * Shows the replay just made, from its first step.
     *
     * @param players the names of its computer players by seat, null for a seat without one
     */
    private void show(int n, List<Chat.Entry> said, List<String> players) {
        List<String> names = java.util.stream.IntStream.range(0, n).mapToObj(i -> replay.deckNames().get(i) + (i < players.size() && players.get(i) != null ? " \u00b7 " + players.get(i) : "")).toList();
        table.players(players);
        table.drafts(drafts);
        drafts = java.util.Map.of();
        playedBy.setVisible(false);
        camera.setItems(java.util.stream.IntStream.range(0, n).boxed().toList());
        camera.setItemLabelGenerator(i -> "Seat " + (i + 1) + ": " + names.get(i));
        camera.setValue(0);
        camera.setEnabled(true);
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
        chatTab.setVisible(!said.isEmpty());
        if (said.isEmpty()) {
            side.setSelectedIndex(0);
        }
        chat.show(said, names);
        turnSteps = new ArrayList<>();
        for (int i = 0; i < replay.steps().size(); i++) {
            if (i == 0 || replay.steps().get(i).table().turn() != replay.steps().get(i - 1).table().turn()) {
                turnSteps.add(i);
            }
        }
        Replay shown = replay;
        turns.setItemLabelGenerator(i -> "Turn " + shown.steps().get(i).table().turn() + " \u00b7 " + names.get(shown.steps().get(i).table().turnPlayer()));
        turns.setItems(turnSteps);
        slider.getElement().setAttribute("max", String.valueOf(replay.steps().size() - 1));
        panels.close();
        step = -1;
        go(0);
    }

    private void speed(Speed to) {
        pace = to;
        speed.setText(to.label);
        if (poll != null) {
            getUI().ifPresent(ui -> ui.setPollInterval(to.ms));
        }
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
        chat.step(step == 0 ? 0 : replay.steps().get(step - 1).answered(),
                step == n - 1 ? Integer.MAX_VALUE : s.answered());
        if (follow.getValue()) {
            camera.setValue(s.table().turnPlayer());
        }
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
        revealLog();
    }

    private void revealLog() {
        if (shownTo > 0) {
            lines.get(shownTo - 1).scrollIntoView();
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
        turns.setEnabled(loaded);
        slider.setEnabled(loaded);
        speed.setEnabled(loaded);
        look.setEnabled(loaded);
        besides.setEnabled(loaded);
        getElement().setAttribute("loaded", loaded);
        getElement().setAttribute("at-end", loaded && step == n - 1);
        play.setIcon(poll == null ? VaadinIcon.PLAY.create() : VaadinIcon.PAUSE.create());
        if (!loaded) {
            position.setText("No game yet");
            return;
        }
        slider.setValue(String.valueOf(step));
        turns.setValue(turnSteps.stream().filter(i -> i <= step).reduce((a, b) -> b).orElse(null));
        Replay.Step s = replay.steps().get(step);
        position.setText("Step " + step + " / " + (n - 1) + " · turn " + s.table().turn()
                + (s.decision() == null ? "" : " · " + s.decision()));
    }

    private void toggleAutoplay() {
        if (poll != null) {
            stopAutoplay();
        } else if (replay != null && step < replay.steps().size() - 1) {
            UI ui = UI.getCurrent();
            ui.setPollInterval(pace.ms);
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
        Notification n = Notification.show(message, Math.max(5000, 60 * message.length()), Notification.Position.MIDDLE);
        n.addThemeVariants(NotificationVariant.ERROR);
    }

    @Override
    protected void onDetach(DetachEvent detachEvent) {
        trying++; // a game being looked for is of no use any more
        stopAutoplay();
        super.onDetach(detachEvent);
    }

    @Override
    protected void onAttach(AttachEvent attachEvent) {
        super.onAttach(attachEvent);
        table.upright(upright.getValue());
        table.flip(flip.getValue());
        table.viewSeat(camera.getValue() == null ? 0 : camera.getValue());
        table.show(replay == null ? null : replay.steps().get(step).table());
    }
}
