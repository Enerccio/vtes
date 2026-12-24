package com.github.enerccio.vtes.app.ui.decks;

import com.github.enerccio.vtes.app.decks.Cards;
import com.github.enerccio.vtes.app.decks.DeckService;
import com.github.enerccio.vtes.app.decks.DeckShelf;
import com.github.enerccio.vtes.app.decks.Known;
import com.github.enerccio.vtes.app.replay.CardLibrary.DeckOption;
import com.github.enerccio.vtes.app.replay.ReplayService;
import com.github.enerccio.vtes.app.ui.PageWidth;
import com.github.enerccio.vtes.engine.CardRegistry;
import com.github.enerccio.vtes.engine.Deck;
import com.github.enerccio.vtes.engine.DeckList;
import com.github.enerccio.vtes.engine.DeckRules;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.notification.Notification;
import com.vaadin.flow.component.orderedlayout.FlexComponent;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.select.Select;
import com.vaadin.flow.component.textfield.TextField;
import com.vaadin.flow.data.value.ValueChangeMode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;

import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/** Every deck there is: the user's, the shared ones and the bundled ones, to look at, import and play. */
@Configurable(preConstruction = true)
public class DecksView extends VerticalLayout {

    private static final Logger log = LoggerFactory.getLogger(DecksView.class);

    enum Whose {
        ALL("All decks"), MINE("My decks"), SHARED("Shared with me"), BUNDLED("Bundled");

        final String label;

        Whose(String label) {
            this.label = label;
        }
    }

    /** A row; {@code changed} is empty for a bundled deck. */
    record Row(String id, Whose whose, String name, String author, String tags, int crypt, int library, String state, String changed) {
        boolean matches(String words) {
            String all = String.join(" ", name, author, tags).toLowerCase(Locale.ROOT);
            return Stream.of(words.toLowerCase(Locale.ROOT).split("\\s+")).allMatch(all::contains);
        }
    }

    @Autowired
    private ReplayService replays;

    @Autowired
    private DeckService decks;

    @Autowired
    private DeckShelf shelf;

    private final TextField search = new TextField();
    private final Select<Whose> whose = new Select<>();
    private final Grid<Row> grid = new Grid<>();
    private List<Row> rows = List.of();

    public DecksView() {
        setSizeFull();
        search.setPlaceholder("Name, author or tag");
        search.setClearButtonVisible(true);
        search.setPrefixComponent(VaadinIcon.SEARCH.create());
        search.setValueChangeMode(ValueChangeMode.LAZY);
        search.setWidth("20em");
        search.addValueChangeListener(e -> filter());
        whose.setItems(Whose.values());
        whose.setItemLabelGenerator(w -> w.label);
        whose.setValue(Whose.ALL);
        whose.addValueChangeListener(e -> filter());
        Button add = new Button("Import decks", VaadinIcon.UPLOAD.create(), e -> new ImportDialog(shelf.known(List.of()).registry(), ImportDialog.For.DECKS, this::keep).open());
        add.addThemeVariants(ButtonVariant.PRIMARY);
        Button create = new Button("New deck", VaadinIcon.PLUS.create(), e -> create());
        Button trash = new Button("Trash", VaadinIcon.TRASH.create(), e -> new TrashDialog(decks, this::load).open());
        trash.addThemeVariants(ButtonVariant.TERTIARY);
        trash.setTooltipText("Your deleted decks: bring them back, or delete them for good");
        HorizontalLayout top = new HorizontalLayout(search, whose, add, create, trash);
        top.setWrap(true);
        top.setDefaultVerticalComponentAlignment(FlexComponent.Alignment.BASELINE);

        grid.addComponentColumn(DecksView::name).setHeader("Deck").setComparator(Row::name).setFlexGrow(3).setWidth("16em");
        Grid.Column<Row> mine = grid.addColumn(r -> r.whose() == Whose.MINE ? "mine" : r.whose() == Whose.SHARED ? "shared" : "bundled").setHeader("Whose").setSortable(true).setFlexGrow(0).setWidth("7em");
        Grid.Column<Row> author = grid.addColumn(Row::author).setHeader("Author").setSortable(true).setWidth("8em");
        Grid.Column<Row> tags = grid.addColumn(Row::tags).setHeader("Tags").setSortable(true).setWidth("6em");
        Grid.Column<Row> cards = grid.addColumn(r -> r.crypt() == 0 && r.library() == 0 ? "" : r.crypt() + " + " + r.library()).setHeader("Cards").setFlexGrow(0).setWidth("7em");
        Grid.Column<Row> state = grid.addColumn(Row::state).setHeader("State").setSortable(true).setTooltipGenerator(Row::state).setFlexGrow(2).setWidth("9em");
        Grid.Column<Row> changed = grid.addColumn(Row::changed).setHeader("Changed").setSortable(true).setFlexGrow(0).setWidth("12em");
        PageWidth.follow(grid, width -> {
            List.of(mine, cards, state).forEach(c -> c.setVisible(width > PageWidth.PHONE)); // a phone's name column says them
            List.of(author, tags, changed).forEach(c -> c.setVisible(width > 1100));
        });
        grid.setSizeFull();
        grid.addItemClickListener(e -> open(e.getItem().id()));
        grid.addClassName("deck-grid");
        add(top, grid);
        expand(grid);
        load();
    }

    /** The deck's name, on a phone with the other columns under it. */
    private static Div name(Row r) {
        Span facts = new Span(Stream.of(r.whose() == Whose.MINE ? "mine" : r.whose() == Whose.SHARED ? "shared" : "bundled",
                r.crypt() == 0 && r.library() == 0 ? "" : r.crypt() + " + " + r.library(), r.state()).filter(x -> !x.isEmpty()).collect(Collectors.joining(" \u00b7 ")));
        facts.addClassNames("deck-facts", "phone-only");
        Div d = new Div(new Span(r.name()), facts);
        d.addClassName("finder-card");
        return d;
    }

    static void open(String id) {
        com.vaadin.flow.component.UI.getCurrent().navigate("decks/" + java.net.URLEncoder.encode(id, java.nio.charset.StandardCharsets.UTF_8).replace("+", "%20"));
    }

    /** An empty deck, open in the editor. */
    private void create() {
        try {
            com.vaadin.flow.component.UI.getCurrent().navigate("decks/" + decks.create("New deck", null, null, Cards.NONE).deck().getUuid(),
                    com.vaadin.flow.router.QueryParameters.of("edit", ""));
        } catch (Exception e) {
            log.error("A deck could not be made", e);
            Notification.show("The deck could not be made: " + e.getMessage());
        }
    }

    private void load() {
        CardRegistry registry = replays.library().registry();
        List<Row> out = new ArrayList<>();
        try {
            List<DeckService.Shelved> own = decks.own();
            List<DeckService.Shelved> shared = decks.shared();
            Known known = shelf.known(Stream.concat(own.stream(), shared.stream()).map(DeckService.Shelved::cards).toList());
            own.forEach(s -> out.add(row(s, Whose.MINE, known)));
            shared.forEach(s -> out.add(row(s, Whose.SHARED, known)));
        } catch (Exception e) {
            log.error("The stored decks could not be read", e);
            Notification.show("The stored decks could not be read: " + e.getMessage());
        }
        for (DeckOption d : replays.library().decks()) {
            String author = replays.library().author(d.name());
            out.add(new Row(DeckShelf.id(d), Whose.BUNDLED, d.name(), author == null ? "" : author, "", d.playable() ? d.deck().crypt().size() : 0,
                    d.playable() ? d.deck().library().size() : 0, d.playable() ? state(d.deck(), registry) : d.problem(), ""));
        }
        rows = out;
        filter();
    }

    private static Row row(DeckService.Shelved s, Whose whose, Known known) {
        Cards c = s.cards();
        Deck d = c.whole(s.deck().getName());
        String problem = c.problem(known);
        String author = s.deck().getAuthor() == null ? "" : s.deck().getAuthor();
        return new Row(s.deck().getUuid(), whose, s.deck().getName(), whose == Whose.SHARED && author.isEmpty() ? s.deck().getOwner().getLogin() : author,
                s.deck().getTags() == null ? "" : s.deck().getTags(), d.crypt().size(), d.library().size(), problem != null ? "Can't be played: " + problem : state(d, known.registry()),
                DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm").withZone(ZoneId.systemDefault()).format(s.deck().getModification().toInstant()));
    }

    private static String state(Deck d, CardRegistry registry) {
        List<DeckRules.Problem> p = DeckRules.check(d, registry);
        String note = DeckRules.note(d);
        return p.isEmpty() ? note == null ? "Legal" : note.replaceFirst("\\.$", "") : "Not legal: " + p.getFirst().text();
    }

    private void filter() {
        grid.setItems(rows.stream().filter(r -> whose.getValue() == Whose.ALL || r.whose() == whose.getValue()).filter(r -> r.matches(search.getValue())).toList());
    }

    private void keep(List<DeckList> lists) {
        int kept = 0;
        String last = null;
        try {
            for (DeckList l : lists) {
                last = decks.create(l.name(), l.author(), l.description(), Cards.of(l)).deck().getUuid();
                kept++;
            }
        } catch (Exception e) {
            log.error("A deck could not be imported", e);
            Notification.show(kept + " of " + lists.size() + " decks were imported, then: " + e.getMessage());
            load();
            return;
        }
        if (kept == 1) {
            open(last);
            return;
        }
        Notification.show(kept + " decks imported.");
        whose.setValue(Whose.MINE);
        load();
    }
}
