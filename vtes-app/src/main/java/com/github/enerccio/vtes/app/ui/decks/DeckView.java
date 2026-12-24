package com.github.enerccio.vtes.app.ui.decks;

import com.github.enerccio.llm.commons.ui.JavascriptLibrary;
import com.github.enerccio.llm.commons.ui.navigation.PageHistory;
import com.github.enerccio.llm.commons.ui.navigation.PageHistory.Change;
import com.github.enerccio.vtes.app.decks.Cards;
import com.github.enerccio.vtes.app.decks.CollectionService;
import com.github.enerccio.vtes.app.decks.DeckService;
import com.github.enerccio.vtes.app.decks.DeckShelf;
import com.github.enerccio.vtes.app.decks.Holdings;
import com.github.enerccio.vtes.app.decks.Known;
import com.github.enerccio.vtes.app.decks.LinkService;
import com.github.enerccio.vtes.app.decks.StoredDeckVersion;
import com.github.enerccio.vtes.app.replay.CardLibrary.DeckOption;
import com.github.enerccio.vtes.app.replay.ReplayService;
import com.github.enerccio.vtes.dsl.ir.Ir;
import com.github.enerccio.vtes.engine.CardRegistry;
import com.github.enerccio.vtes.engine.CardSets;
import com.github.enerccio.vtes.engine.Deck;
import com.github.enerccio.vtes.engine.DeckList;
import com.github.enerccio.vtes.engine.DeckRules;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.checkbox.Checkbox;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.html.Anchor;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.H2;
import com.vaadin.flow.component.html.H3;
import com.vaadin.flow.component.html.Image;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.notification.Notification;
import com.vaadin.flow.component.orderedlayout.FlexComponent;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.select.Select;
import com.vaadin.flow.component.splitlayout.SplitLayout;
import com.vaadin.flow.component.tabs.Tab;
import com.vaadin.flow.component.textfield.TextArea;
import com.vaadin.flow.component.textfield.TextField;
import com.vaadin.flow.server.streams.DownloadHandler;
import com.vaadin.flow.server.streams.DownloadResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;

import java.io.ByteArrayInputStream;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.IntConsumer;
import java.util.function.Predicate;
import java.util.function.UnaryOperator;

/**
 * One deck: its cards as a list or as images, the card pointed at, whether it is legal, and what can be done with it. The edit
 * ({@code ?edit}) and an older version ({@code ?version=2}) are places of the page that the browser's Back leaves.
 */
@Configurable(preConstruction = true)
public class DeckView extends VerticalLayout implements CardFinder.Host, PageHistory.View {

    private static final Logger log = LoggerFactory.getLogger(DeckView.class);

    @Autowired
    private transient LinkService links;

    @Autowired
    private ReplayService replays;

    @Autowired
    private DeckService decks;

    @Autowired
    private DeckShelf shelf;

    @Autowired
    private CollectionService collection;

    private final CardPanel card = new CardPanel();
    /** What stands beside the deck; the tab in front stays there when the deck is loaded again. */
    private final DeckTabs tabs = new DeckTabs();
    private final Tab cardTab = tabs.add("Card", card, null);
    private Tab testTab;
    private final Div cards = new Div();

    private String id;
    /** The stored deck, null for a bundled one. */
    private DeckService.Shelved stored;
    /** The version shown, the last one at first; null for a bundled deck. */
    private StoredDeckVersion version;
    /** Whether a newer version than the one shown exists. */
    private boolean older;
    private boolean images;

    // ---- the edit, while there is one
    private boolean editing;
    /** The cards as they are now. */
    private Cards current = Cards.NONE;
    private Holdings holdings = Holdings.NONE;
    /** What the service gave for the next step of the edit. */
    private Integer open;
    private final Deque<Cards> past = new ArrayDeque<>();
    private final Deque<Cards> future = new ArrayDeque<>();
    private final Div problems = new Div();
    private final Span state = new Span();
    private final Button undo = new Button("Undo", VaadinIcon.ARROW_BACKWARD.create(), e -> step(past, future));
    private final Button redo = new Button("Redo", VaadinIcon.ARROW_FORWARD.create(), e -> step(future, past));
    private CardFinder finder;
    private Parts parts;
    /** What the user knows of the cards of the deck shown and its versions. */
    private Known known;

    public DeckView() {
        setSizeFull();
        addClassName("page-fill");
        problems.addClassName("deck-problems");
        cards.addClassName("deck-cards");
        cards.setSizeFull();
        AnalysisPanel analysis = new AnalysisPanel(this);
        tabs.add("Analysis", analysis, analysis::show);
        TrialPanel trial = new TrialPanel(this);
        SuggestionPanel suggestions = new SuggestionPanel(this, this::apply, test -> {
            tabs.setSelectedTab(testTab);
            trial.choose(test);
        });
        tabs.add("Suggestions", suggestions, (deck, registry) -> run("shown", () -> suggestions.show(beside())));
        AssistantPanel assistant = new AssistantPanel(this, this::apply);
        testTab = tabs.add("Test", trial, (deck, registry) -> run("shown", () -> {
            List<StoredDeckVersion> versions = stored == null ? List.of() : decks.versions(id);
            trial.show(new TrialPanel.Shown(id, stored == null ? 0 : older ? version.getNumber() : versions.getFirst().getNumber(), current, known, versions));
        }));
        GamesPanel games = new GamesPanel(this);
        tabs.add("Games", games, (deck, registry) -> run("shown", () -> games.show(id, known, stored == null ? List.of() : decks.versions(id))));
        tabs.add("Assistant", assistant, (deck, registry) -> run("shown", () -> assistant.show(beside())));
    }

    /** The deck for a tab that can change it. */
    private SuggestionPanel.Shown beside() {
        return new SuggestionPanel.Shown(id, older ? version.getNumber() : null, current, known, holdings, stored != null && !older && decks.mine(stored.deck()));
    }

    private CardRegistry registry() {
        return known.registry();
    }

    /** @param place where in the page, {@link #location}; an edit begins only when the deck is the user's */
    public void show(String id, Map<String, String> place) {
        this.id = id;
        show(place);
    }

    @Override
    public Map<String, String> location() {
        return editing ? Map.of("edit", "") : older ? Map.of("version", String.valueOf(version.getNumber())) : Map.of();
    }

    @Override
    public void show(Map<String, String> place) {
        editing(place.containsKey("edit"));
        version = null;
        if (!editing && place.containsKey("version")) {
            run("shown", () -> version = decks.versions(id).stream()
                    .filter(v -> String.valueOf(v.getNumber()).equals(place.get("version"))).findFirst().orElse(null));
        }
        load();
    }

    private void editing(boolean on) {
        editing = on;
        open = null;
        past.clear();
        future.clear();
        state.setText("Every change is saved");
    }

    private void load() {
        removeAll();
        finder = null;
        older = false;
        PageHistory.changed(Change.OPEN);
        try {
            DeckOption bundled = shelf.bundled(id);
            stored = bundled != null ? null : decks.visible(id);
            if (bundled == null && stored == null) {
                add(new H2("There is no such deck"), new Span("It was deleted, or it isn't shared with you."), new Anchor("decks", "All decks"));
                return;
            }
            if (bundled != null) {
                String author = replays.library().author(bundled.name());
                String about = replays.library().comments(bundled.name());
                known = Known.official(replays.library().registry());
                if (bundled.playable()) {
                    show(bundled.name(), author, about, "", Cards.of(bundled.deck(), List.of()));
                } else {
                    add(new H2(bundled.name()), new Span("This list can't be shown: " + bundled.problem()));
                }
                return;
            }
            List<StoredDeckVersion> versions = decks.versions(id);
            if (version == null) {
                version = versions.getFirst();
            }
            older = version.getNumber() != versions.getFirst().getNumber();
            known = shelf.known(versions.stream().map(StoredDeckVersion::cards).toList());
            show(stored.deck().getName(), stored.deck().getAuthor(), stored.deck().getDescription(), stored.deck().getTags(), version.cards());
        } catch (Exception e) {
            log.error("The deck {} could not be shown", id, e);
            add(new Span("The deck could not be read: " + e.getMessage()));
        }
    }

    private void show(String name, String author, String about, String tags, Cards c) throws Exception {
        Deck deck = c.deck(name, registry());
        boolean mine = stored != null && decks.mine(stored.deck());
        editing &= mine;
        current = c;
        holdings = collection.holdings(mine ? id : null);

        H2 title = new H2(name);
        title.addClassName("deck-name");
        Span by = new Span((author == null || author.isBlank() ? "" : "by " + author)
                + (stored == null ? "  (bundled)" : mine ? (stored.deck().isShared() ? "  (shared with everybody)" : "") : "  (shared by " + stored.deck().getOwner().getLogin() + ")"));
        Span marks = new Span(tags == null ? "" : tags);
        marks.addClassName("deck-tags");
        HorizontalLayout head = new HorizontalLayout(title, by, marks);
        head.setWrap(true);
        head.setDefaultVerticalComponentAlignment(FlexComponent.Alignment.BASELINE);
        add(head);
        if (!editing && about != null && !about.isBlank()) {
            Div text = new Div(about.strip());
            text.addClassName("deck-about");
            add(text);
        }
        add(editing ? editButtons() : buttons(deck, author, about, c, mine));

        add(problems);
        card.show(DeckList.crypt(deck, registry()).keySet().stream().findFirst().orElse(null));
        fill();
        Parts.Part front = parts == null ? Parts.Part.DECK : parts.shown();
        parts = new Parts(this);
        if (editing) {
            finder = finder();
            parts.part(Parts.Part.FIND, "Find cards", finder);
        }
        SplitLayout split = new SplitLayout(parts.part(Parts.Part.DECK, "Deck", cards), parts.part(Parts.Part.BESIDE, "Card, analysis, ...", tabs));
        parts.show(front == Parts.Part.FIND && !editing ? Parts.Part.DECK : front);
        split.setSizeFull();
        split.setSplitterPosition(editing ? 55 : 66);
        if (editing) {
            split = new SplitLayout(finder, split);
            split.setSizeFull();
            split.setSplitterPosition(36);
            finder.focusName();
        }
        addComponentAtIndex(1, parts); // under the name
        add(split);
        expand(split);
    }

    private CardFinder finder() {
        CardFinder f = new CardFinder(shelf.search(), "In the deck", p -> current.count(p.id()), this);
        if (holdings.kept()) {
            f.column("Free", p -> CardRegistry.custom(p.id()) || holdings.free(p.id()) == 0 ? "" : String.valueOf(holdings.free(p.id())));
            f.condition("Missing for this deck", p -> current.count(p.id()) > holdings.free(p.id()));
            f.condition("Only cards I have free", p -> holdings.free(p.id()) > 0);
        }
        return f;
    }

    /** The Card tab, with the card {@code show} puts there. */
    private void open(Runnable show) {
        show.run();
        tabs.setSelectedTab(cardTab);
        parts.show(Parts.Part.BESIDE);
    }

    /** The cards and what is wrong with them, as they are now. */
    private void fill() {
        Deck deck = current.deck("", registry());
        problems.removeAll();
        String unplayable = current.problem(known);
        if (unplayable != null && !editing) {
            problems.add(problem("The deck can't be played here: " + unplayable + "."));
        }
        current.missing().forEach(m -> problems.add(editing ? unknown(m, () -> change(current.without(m))) : problem("Not known: " + m)));
        List<DeckRules.Problem> rules = DeckRules.check(current.whole(""), registry());
        rules.forEach(p -> problems.add(problem(p.text())));
        if (rules.isEmpty() && current.missing().isEmpty() && current.custom().stream().allMatch(n -> registry().find(n).isPresent())) {
            Span legal = new Span(current.custom().isEmpty() ? "Legal" : "It follows the rules for decks");
            legal.addClassName("deck-legal");
            problems.add(legal);
        }
        String note = DeckRules.note(current.whole(""));
        if (note != null) {
            Div custom = new Div(note);
            custom.addClassName("deck-owned");
            problems.add(custom);
        }
        List<String> republished = editing || stored == null ? List.of() : shelf.republished(version);
        if (!republished.isEmpty()) {
            Div since = new Div((republished.size() == 1 ? "1 card" : republished.size() + " cards") + " changed since this version was saved: " + String.join(", ", republished)
                    + ". The deck is played with the cards as they are now.");
            since.addClassName("deck-owned");
            problems.add(since);
        }
        Map<Integer, Integer> lacking = holdings.kept() ? holdings.missing(current) : Map.of();
        if (holdings.kept()) {
            int n = lacking.values().stream().mapToInt(x -> x).sum();
            Div own = new Div(n == 0 ? "Your collection has every " + (current.custom().isEmpty() ? "card" : "official card") + " of it." : n + (n == 1 ? " card of it is" : " cards of it are")
                    + " not in your collection, or in decks you have built.");
            own.addClassName("deck-owned");
            problems.add(own);
        }
        cards.removeAll();
        Map<CardSets.Official, Integer> unscripted = current.unscripted(registry());
        section("Crypt", DeckList.crypt(deck, registry()), unscripted, CardSets.Official::crypt, rules, lacking);
        Map<String, Map<Ir.CardProgram, Integer>> library = DeckList.library(deck, registry());
        for (String type : DeckList.types(current.whole(""), registry())) {
            section(type, library.getOrDefault(type, Map.of()), unscripted, o -> o.type().equals(type), rules, lacking);
        }
        lost();
        tabs.show(deck, registry());
        undo.setEnabled(!past.isEmpty());
        redo.setEnabled(!future.isEmpty());
    }

    /** The custom cards that can't be used, each with the reason. */
    private void lost() {
        List<Integer> gone = current.custom().stream().filter(n -> registry().find(n).isEmpty()).toList();
        if (gone.isEmpty()) {
            return;
        }
        H3 h = new H3("Custom cards that can't be used (" + gone.stream().mapToInt(current::count).sum() + ")");
        h.addClassName("deck-section");
        Div rows = new Div();
        rows.addClassName("deck-rows");
        for (int card : gone) {
            Known.Lost l = known.lost().get(card);
            Span why = new Span(l == null ? "it is not there any more" : l.why());
            why.addClassName("deck-lacking");
            Div row = new Div(count(known.name(card), current.count(card), by -> {
                if (by < 0) {
                    change(current.with(card, by));
                } else {
                    Notification.show("This card can't be used now.");
                }
            }), new Span(known.name(card)), why);
            row.addClassNames("deck-row", "deck-problem");
            rows.add(row);
        }
        cards.add(h, rows);
    }

    /** A line that names no card, with a button to take it out. */
    static Div unknown(String line, Runnable remove) {
        Button out = new Button(VaadinIcon.CLOSE_SMALL.create(), e -> remove.run());
        out.addThemeVariants(ButtonVariant.TERTIARY, ButtonVariant.SMALL, ButtonVariant.LUMO_ICON);
        out.setAriaLabel("Remove " + line);
        Div d = problem("Not known: " + line);
        d.add(out);
        return d;
    }

    // ---- editing ------------------------------------------------------------------------------------------------

    private HorizontalLayout editButtons() {
        Button done = new Button("Done", VaadinIcon.CHECK.create(), e -> {
            editing(false);
            version = null;
            load();
            PageHistory.changed(Change.BACK);
        });
        done.addThemeVariants(ButtonVariant.PRIMARY);
        state.addClassName("deck-tags");
        HorizontalLayout b = new HorizontalLayout(done, undo, redo, state);
        b.addClassName("deck-buttons");
        b.setWrap(true);
        b.setDefaultVerticalComponentAlignment(FlexComponent.Alignment.CENTER);
        return b;
    }

    @Override
    public void point(Ir.CardProgram p) {
        card.show(p);
    }

    @Override
    public void open(Ir.CardProgram p) {
        open(() -> card.show(p));
    }

    @Override
    public void change(Ir.CardProgram p, int by) {
        change(current.with(p, by));
    }

    /** A change the page proposed: in the deck at once, as a step of the edit, which it begins when there is none. Whether it could be saved. */
    private boolean apply(Cards now) {
        if (!editing) {
            editing(true);
            load(); // the tab the change was made on stays in front
        }
        if (editing) {
            change(now);
        }
        return current.equals(now);
    }

    private void change(Cards now) {
        Cards before = current;
        if (!now.equals(before) && keep(now)) {
            past.push(before);
            future.clear();
            fill();
        }
    }

    /** Undo and redo: the last of {@code from} becomes the deck, and the deck goes on {@code to}. */
    private void step(Deque<Cards> from, Deque<Cards> to) {
        Cards before = current;
        if (!from.isEmpty() && keep(from.peek())) {
            from.pop();
            to.push(before);
            fill();
        }
    }

    private boolean keep(Cards now) {
        try {
            DeckService.Edit e = decks.edit(id, open, now);
            open = e.open();
            current = now;
            state.setText("Saved as version " + e.version().getNumber());
        } catch (Exception e) {
            log.error("The deck {} could not be saved", id, e);
            Notification.show("The change could not be saved: " + e.getMessage(), 6000, Notification.Position.MIDDLE);
            return false;
        }
        finder.refresh();
        return true;
    }

    private static Div problem(String text) {
        Div d = new Div(text);
        d.addClassName("deck-problem");
        return d;
    }

    /** @param also the cards without a script that {@code fit} the section stand at its end */
    private void section(String title, Map<Ir.CardProgram, Integer> of, Map<CardSets.Official, Integer> also, Predicate<CardSets.Official> fit,
                         List<DeckRules.Problem> rules, Map<Integer, Integer> lacking) {
        Map<CardSets.Official, Integer> others = new LinkedHashMap<>(also);
        others.keySet().removeIf(fit.negate());
        H3 h = new H3(title + " (" + (sum(of) + sum(others)) + ")");
        h.addClassName("deck-section");
        Div rows = new Div();
        rows.addClassName(images && !editing ? "deck-images" : "deck-rows");
        of.forEach((p, n) -> {
            Div c = images && !editing ? picture(CardPanel.image(p), n) : row(p, n);
            c.getElement().addEventListener("mouseenter", e -> card.show(p));
            c.getElement().addEventListener("click", e -> open(p)).setFilter("!event.target.closest('vaadin-button')"); // not + and -
            rows.add(marked(c, p.id(), rules, lacking));
        });
        others.forEach((o, n) -> {
            Div c = images && !editing ? picture(CardPanel.image(o.id(), o.name()), n)
                    : new Div(count(o.name(), n, by -> change(current.with(o.id(), by))), new Span(o.name()));
            c.addClassName(images && !editing ? "deck-picture" : "deck-row");
            Span why = new Span(images && !editing ? "no script yet" : CardPanel.NO_SCRIPT);
            why.addClassName("deck-lacking");
            c.add(why);
            c.getElement().addEventListener("mouseenter", e -> card.show(o));
            c.getElement().addEventListener("click", e -> open(() -> card.show(o))).setFilter("!event.target.closest('vaadin-button')");
            rows.add(marked(c, o.id(), rules, lacking));
        });
        cards.add(h, rows);
    }

    private static int sum(Map<?, Integer> of) {
        return of.values().stream().mapToInt(n -> n).sum();
    }

    /** A card's row with what is wrong with it: against the rules, or too few owned. */
    private static Div marked(Div c, int id, List<DeckRules.Problem> rules, Map<Integer, Integer> lacking) {
        if (lacking.containsKey(id)) {
            Span less = new Span(lacking.get(id) + " missing");
            less.addClassName("deck-lacking");
            c.add(less);
        }
        if (rules.stream().anyMatch(r -> r.card() != null && r.card() == id)) {
            c.addClassName("deck-problem");
        }
        return c;
    }

    /** How many copies there are; in an edit with the buttons to change that. */
    private Component count(String name, int n, IntConsumer change) {
        if (editing) {
            return CardFinder.buttons(name, n, change);
        }
        Span count = new Span(n + "x");
        count.addClassName("deck-count");
        return count;
    }

    private Div row(Ir.CardProgram p, int n) {
        Div row = new Div(count(CardPanel.name(p), n, by -> change(p, by)), new Span(CardPanel.name(p)));
        row.addClassName("deck-row");
        if (CardRegistry.custom(p.id())) {
            row.add(CardPanel.custom());
        }
        if (p.traits().crypt()) {
            Span facts = new Span((p.traits().capacity() != null ? p.traits().capacity() : p.traits().life()) + "  " + DeckList.disciplines(p)
                    + "  " + DeckList.clan(p) + ":" + p.traits().group());
            facts.addClassName("deck-facts");
            row.add(facts);
        }
        return row;
    }

    private static Div picture(Image image, int n) {
        Span count = new Span(n + "x");
        count.addClassName("deck-count");
        Div d = new Div(image, count);
        d.addClassName("deck-picture");
        return d;
    }

    // ---- what can be done ----------------------------------------------------------------------------------------

    private HorizontalLayout buttons(Deck deck, String author, String about, Cards c, boolean mine) throws Exception {
        HorizontalLayout b = new HorizontalLayout();
        b.addClassNames("deck-buttons", "deck-actions");
        b.setWrap(true);
        b.setDefaultVerticalComponentAlignment(FlexComponent.Alignment.BASELINE);
        Button play = new Button("Play this deck", VaadinIcon.PLAY_CIRCLE.create(),
                e -> UI.getCurrent().getPage().setLocation("play?deck=" + URLEncoder.encode(id, StandardCharsets.UTF_8)));
        play.addThemeVariants(ButtonVariant.PRIMARY);
        play.setEnabled(!older && c.problem(known) == null);
        play.setTooltipText(older ? "Only the last version is played: restore this one first" : "You play it, against the bots");
        Button look = new Button(images ? "As a list" : "As images", (images ? VaadinIcon.LIST : VaadinIcon.PICTURE).create(), e -> {
            images = !images;
            load();
        });
        String text = c.text(deck.name(), author, about, known);
        Anchor export = new Anchor(DownloadHandler.fromInputStream(e -> new DownloadResponse(new ByteArrayInputStream(text.getBytes(StandardCharsets.UTF_8)),
                deck.name().replaceAll("[^\\p{L}\\p{N} .,&()'_-]", "_") + ".txt", "text/plain", -1)), "");
        export.add(new Button("Export", VaadinIcon.DOWNLOAD.create()));
        Button copyText = new Button("Copy as text", VaadinIcon.COPY.create(), e -> {
            JavascriptLibrary.copyToClipboard(UI.getCurrent().getPage(), text);
            Notification.show("The list is in the clipboard.");
        });
        copyText.setTooltipText("In VDB's text format, which VDB and Amaranth read" + (c.custom().isEmpty() ? "" : ", but for the lines of custom cards: only this app knows those"));
        b.add(play, look, export, copyText);
        if (!mine) {
            b.add(new Button("Copy to my decks", VaadinIcon.PLUS.create(), e -> run("copied", () -> DecksView.open(shelf.copy(id).deck().getUuid()))));
            return b;
        }
        if (!older) {
            b.add(new Button("Edit the cards", VaadinIcon.GRID_SMALL.create(), e -> {
                editing(true);
                load();
                parts.show(Parts.Part.FIND);
            }));
        }
        b.add(new Button("Edit details", VaadinIcon.EDIT.create(), e -> details()));
        Button link = new Button("Links", VaadinIcon.LINK.create(), e -> new LinksDialog(links, id, stored.deck().getOwner().getLogin(), known, List.copyOf(current.custom())).open());
        link.setTooltipText("Show the deck to someone without a login");
        b.add(link);
        b.add(new Button("New version from a list", VaadinIcon.UPLOAD.create(), e -> new ImportDialog(registry(), ImportDialog.For.VERSION, lists -> run("saved", () -> {
            decks.addVersion(id, Cards.of(lists.getFirst()), null);
            version = null;
            load();
        })).open()));
        List<StoredDeckVersion> versions = decks.versions(id);
        if (versions.size() > 1) {
            Select<StoredDeckVersion> which = new Select<>();
            which.setItems(versions);
            which.setItemLabelGenerator(DeckView::label);
            which.setValue(versions.stream().filter(v -> v.getNumber() == version.getNumber()).findFirst().orElseThrow());
            which.setWidth("20em");
            which.addValueChangeListener(e -> {
                version = e.getValue();
                load();
            });
            b.add(which);
            b.add(new Button("Name this version", e -> name()));
            int at = versions.indexOf(which.getValue());
            if (at + 1 < versions.size()) {
                List<String> changes = c.since(versions.get(at + 1).cards(), known);
                Span since = new Span(changes.isEmpty() ? "The same cards as the version before" : "Since the version before: " + String.join(", ", changes));
                since.addClassName("deck-changes");
                since.getElement().setAttribute("title", String.join("\n", changes));
                b.add(since);
            }
        }
        if (older) {
            Button restore = new Button("Restore this version", VaadinIcon.ROTATE_LEFT.create(), e -> run("restored", () -> {
                decks.addVersion(id, version.cards(), "version " + version.getNumber() + " again");
                version = null;
                load();
            }));
            restore.setTooltipText("Its cards become the newest version; nothing is lost");
            b.add(restore);
        }
        if (holdings.kept()) {
            Checkbox built = new Checkbox("Built with cards of my collection", stored.deck().isBuilt());
            built.setTooltipText("Its cards are in use: other decks can't count on them");
            built.addValueChangeListener(e -> run("changed", () -> {
                decks.built(id, e.getValue());
                load();
            }));
            b.add(built);
        }
        b.add(new Button("Delete", VaadinIcon.TRASH.create(), e -> delete()));
        return b;
    }

    private static String label(StoredDeckVersion v) {
        return "Version " + v.getNumber() + (v.getLabel() == null ? "" : ": " + v.getLabel()) + " · "
                + DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm").withZone(ZoneId.systemDefault()).format(v.getCreation().toInstant());
    }

    private interface Work {
        void run() throws Exception;
    }

    private void run(String what, Work work) {
        try {
            work.run();
        } catch (Exception e) {
            log.error("The deck {} could not be {}", id, what, e);
            Notification.show("The deck could not be " + what + ": " + e.getMessage());
        }
    }

    private void change(UnaryOperator<DeckShelf.Details> change) {
        run("changed", () -> {
            shelf.describe(stored.deck(), change);
            load();
        });
    }

    private void details() {
        TextField name = new TextField("Name", stored.deck().getName(), "");
        name.setWidthFull();
        name.setRequired(true);
        TextField author = new TextField("Author", nothing(stored.deck().getAuthor()), "");
        author.setWidthFull();
        TextField tags = new TextField("Tags", nothing(stored.deck().getTags()), "stealth, votes");
        tags.setWidthFull();
        TextArea about = new TextArea("Description", nothing(stored.deck().getDescription()), "");
        about.setWidthFull();
        about.setMinHeight("8em");
        about.setHelperText("The models read it when they work out how to play the deck");
        Checkbox shared = new Checkbox("Share with every user: they can look at it, copy it and play it", stored.deck().isShared());
        if (!current.custom().isEmpty()) {
            shared.setHelperText("Its custom cards have to be shared too");
        }
        Dialog d = dialog("Edit details", new VerticalLayout(name, author, tags, about, shared));
        Button ok = new Button("Save", e -> {
            if (name.isEmpty()) {
                name.setInvalid(true);
                return;
            }
            d.close();
            change(x -> new DeckShelf.Details(name.getValue(), author.getValue(), about.getValue(), tags.getValue(), shared.getValue()));
        });
        ok.addThemeVariants(ButtonVariant.PRIMARY);
        d.getFooter().add(new Button("Cancel", e -> d.close()), ok);
        d.open();
    }

    private void name() {
        TextField label = new TextField("Name of version " + version.getNumber(), nothing(version.getLabel()), "for the tournament");
        label.setWidthFull();
        label.setMaxLength(200);
        Dialog d = dialog("Name this version", new VerticalLayout(label));
        Button ok = new Button("Save", e -> {
            d.close();
            run("changed", () -> {
                decks.label(id, version.getNumber(), label.getValue());
                int n = version.getNumber();
                version = decks.versions(id).stream().filter(v -> v.getNumber() == n).findFirst().orElse(null);
                load();
            });
        });
        ok.addThemeVariants(ButtonVariant.PRIMARY);
        d.getFooter().add(new Button("Cancel", e -> d.close()), ok);
        d.open();
    }

    private static Dialog dialog(String title, VerticalLayout content) {
        content.setPadding(false);
        Dialog d = new Dialog();
        d.setHeaderTitle(title);
        d.setWidth("min(36em, 95vw)");
        d.add(content);
        return d;
    }

    private static String nothing(String s) {
        return s == null ? "" : s;
    }

    /** Deletes at once and offers to undo it. */
    private void delete() {
        String gone = id;
        String name = stored.deck().getName();
        run("deleted", () -> {
            decks.trash(gone, true);
            Notification n = new Notification();
            n.setDuration(15_000);
            Button undo = new Button("Undo", e -> {
                n.close();
                run("brought back", () -> {
                    decks.trash(gone, false);
                    DecksView.open(gone);
                });
            });
            n.add(new HorizontalLayout(FlexComponent.Alignment.CENTER, new Span(name + " is deleted."), undo));
            n.open();
            removeAll();
            add(new H2(name + " is deleted"), new Anchor("decks", "All decks"));
        });
    }
}
