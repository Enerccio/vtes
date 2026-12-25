package com.github.enerccio.vtes.app.ui.decks;

import com.github.enerccio.vtes.app.cards.CustomSetService.Rated;
import com.github.enerccio.vtes.app.decks.Cards;
import com.github.enerccio.vtes.app.decks.DeckService;
import com.github.enerccio.vtes.app.decks.DeckShelf;
import com.github.enerccio.vtes.app.decks.Known;
import com.github.enerccio.vtes.app.products.Contents;
import com.github.enerccio.vtes.app.products.Products;
import com.github.enerccio.vtes.app.replay.CardLibrary.DeckOption;
import com.github.enerccio.vtes.app.replay.ReplayService;
import com.github.enerccio.vtes.app.ui.cards.Rarities;
import com.github.enerccio.vtes.dsl.ir.Ir;
import com.github.enerccio.vtes.engine.CardNames;
import com.github.enerccio.vtes.engine.CardRegistry;
import com.github.enerccio.vtes.engine.CardSets;
import com.github.enerccio.vtes.engine.DeckList;
import com.github.enerccio.vtes.engine.Rarity;
import com.github.enerccio.vtes.engine.draft.CardStock;
import com.github.enerccio.vtes.engine.draft.ProductPlan;
import com.github.enerccio.vtes.engine.draft.ProductPlan.Kind;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.combobox.ComboBox;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.grid.GridVariant;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.notification.Notification;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.splitlayout.SplitLayout;
import com.vaadin.flow.component.textfield.IntegerField;
import com.vaadin.flow.component.textfield.TextField;
import com.vaadin.flow.data.value.ValueChangeMode;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.function.Consumer;
import java.util.stream.Collectors;

/**
 * The cards of a product. Its maker finds cards beside them, pastes lists, takes whole sets and decks, and changes copies and, for boosters, rarities, of one card
 * or of all that are selected.
 */
@Configurable(preConstruction = true)
class ProductCards extends VerticalLayout implements CardFinder.Host {

    /**
     * @param copies  among the product's own cards, 0 for a card that is only in a set of its slots
     * @param rarity  as it is here, or null
     * @param changed it is another one than in its sets
     */
    private record Row(int id, Ir.CardProgram card, String name, String facts, int copies, Rarity rarity, boolean changed) {
        boolean crypt() {
            return card != null ? card.traits().crypt() : CardSets.card(id) != null && CardSets.card(id).crypt();
        }
    }

    @Autowired
    private DeckService decks;

    @Autowired
    private DeckShelf shelf;

    @Autowired
    private ReplayService replays;

    private final Products products;
    private final Consumer<Contents> change;
    private final Grid<Row> grid = new Grid<>();
    private final Div chosen = new Div();
    private final TextField search = new TextField();
    private final CardPanel card = new CardPanel();
    private final Parts parts;
    private CardFinder finder;
    private Grid.Column<Row> rarity;
    /** Of who only looks at it. */
    private Grid.Column<Row> copies;
    private Contents contents;
    private CardStock stock;
    private List<Row> rows = List.of();
    private Row focused;

    /** @param change told the changed product, null for who can't change it */
    ProductCards(Products products, Consumer<Contents> change) {
        this.products = products;
        this.change = change;
        setSizeFull();
        setPadding(false);
        setSpacing(false);
        addClassNames("product-cards");
        parts = new Parts(this);
        card.setSizeFull();
        chosen.addClassName("set-chosen");
        grid();
        search.setPlaceholder("Find among these");
        search.setClearButtonVisible(true);
        search.setPrefixComponent(VaadinIcon.SEARCH.create());
        search.setValueChangeMode(ValueChangeMode.LAZY);
        search.addValueChangeListener(e -> filter());
        HorizontalLayout top = new HorizontalLayout(search);
        top.setWrap(true);
        if (change != null) {
            Button paste = new Button("Paste a list", VaadinIcon.CLIPBOARD_TEXT.create(), e -> paste().open());
            paste.addThemeVariants(ButtonVariant.PRIMARY);
            Button from = new Button("Add a set or deck", VaadinIcon.PLUS.create(), e -> from());
            top.add(paste, from);
        }
        VerticalLayout list = new VerticalLayout(top, chosen, grid);
        list.setSizeFull();
        list.setPadding(false);
        list.setSpacing(false);
        list.addClassName("product-list-part");
        list.expand(grid);
        if (change == null) {
            SplitLayout split = new SplitLayout(parts.part(Parts.Part.DECK, "Its cards", list), parts.part(Parts.Part.BESIDE, "Card", card));
            split.setSizeFull();
            split.setSplitterPosition(70);
            add(parts, split);
            expand(split);
            return;
        }
        finder = new CardFinder(shelf.search(), "Copies", p -> contents == null ? 0 : contents.plan().cards().getOrDefault(p.id(), 0), this);
        finder.all(n -> "Add all " + n, this::addAll);
        SplitLayout right = new SplitLayout(parts.part(Parts.Part.DECK, "Its cards", list), parts.part(Parts.Part.BESIDE, "Card", card));
        right.setSizeFull();
        right.setSplitterPosition(70);
        SplitLayout split = new SplitLayout(parts.part(Parts.Part.FIND, "Find cards", finder), right);
        split.setSizeFull();
        split.setSplitterPosition(32);
        add(parts, split);
        expand(split);
        parts.show(Parts.Part.DECK);
    }

    void show(Contents contents, CardStock stock) {
        this.contents = contents;
        this.stock = stock;
        ProductPlan plan = contents.plan();
        Set<Integer> ids = new TreeSet<>(contents.plan().cards().keySet());
        Set<Integer> opened = plan.all(stock);
        if (plan.kind() == Kind.BOOSTERS) {
            ids.addAll(opened);
            ids.addAll(plan.rarities().keySet());
        }
        Known known = products.known(ids);
        rows = ids.stream().map(id -> {
            Ir.CardProgram p = stock.registry().find(id).orElse(null);
            String facts = p == null ? "can't be opened" : p.traits().crypt() ? (p.traits().capacity() != null ? p.traits().capacity() : p.traits().life()) + " " + DeckList.disciplines(p) + " "
                    + DeckList.clan(p) + ":" + p.traits().group() : DeckList.type(p) + (p.traits().disciplines().isEmpty() && p.traits().clans().isEmpty() ? "" : " \u00b7 " + asks(p));
            if (p != null && !opened.contains(id)) {
                facts += " \u00b7 in no slot";
            }
            return new Row(id, p, known.name(id), facts, plan.cards().getOrDefault(id, 0), plan.rarity(id, stock), plan.rarities().containsKey(id));
        }).sorted(Comparator.comparing((Row r) -> !r.crypt()).thenComparing(r -> CardNames.key(r.name())).thenComparing(Row::id)).toList();
        if (copies != null) {
            copies.setVisible(!plan.cards().isEmpty());
        }
        rarity.setVisible(plan.kind() == Kind.BOOSTERS);
        Set<Integer> selected = grid.getSelectedItems().stream().map(Row::id).collect(Collectors.toSet());
        filter();
        if (change != null) {
            grid.asMultiSelect().setValue(rows.stream().filter(r -> selected.contains(r.id())).collect(Collectors.toSet()));
            finder.refresh();
        }
        focused = focused == null ? null : rows.stream().filter(r -> r.id() == focused.id()).findFirst().orElse(null);
        chosen();
    }

    private static String asks(Ir.CardProgram p) {
        String disciplines = DeckList.disciplines(p);
        return p.traits().clans().isEmpty() ? disciplines : (DeckList.clan(p) + " " + disciplines).strip();
    }

    private void filter() {
        String q = CardNames.key(search.getValue());
        grid.setItems(rows.stream().filter(r -> CardNames.key(r.name() + " " + r.facts()).contains(q)).toList());
    }

    private void grid() {
        grid.addThemeVariants(GridVariant.LUMO_COMPACT);
        grid.setSizeFull();
        if (change != null) {
            grid.setSelectionMode(Grid.SelectionMode.MULTI);
            grid.addComponentColumn(r -> CardFinder.buttons(r.name(), r.copies(), by -> set(Map.of(r.id(), r.copies() + by)))).setHeader("Copies").setWidth("7.5em").setFlexGrow(0);
        } else {
            grid.setSelectionMode(Grid.SelectionMode.NONE);
            copies = grid.addColumn(r -> r.copies() == 0 ? "" : r.copies()).setHeader("Copies").setWidth("5em").setFlexGrow(0);
        }
        grid.addComponentColumn(r -> {
            Span facts = new Span(r.facts());
            facts.addClassName(r.card() == null ? "deck-problem" : "deck-facts");
            Div d = new Div(new Span(r.name()), facts);
            if (CardRegistry.custom(r.id())) {
                d.addComponentAtIndex(1, CardPanel.custom());
            }
            d.addClassName("finder-card");
            return d;
        }).setHeader("Card").setFlexGrow(1).setWidth("8em").setComparator(Comparator.comparing(r -> CardNames.key(r.name())));
        rarity = change == null ? grid.addColumn(r -> r.rarity() == null ? "" : r.rarity().word()).setHeader("Rarity").setWidth("8em").setFlexGrow(0).setSortable(true)
                : grid.addComponentColumn(r -> {
            Rarities all = new Rarities(r.rarity(), true, x -> rarity(List.of(r), x));
            all.getElement().setAttribute("title", r.changed() ? "Another rarity than in its sets" : "The rarity of its set");
            if (r.changed()) {
                all.addClassName("rarity-changed");
            }
            return all;
        }).setHeader("Rarity").setWidth("13em").setFlexGrow(0).setComparator(Comparator.comparing(r -> r.rarity() == null ? 9 : r.rarity().ordinal()));
        grid.addItemClickListener(e -> {
            point(e.getItem());
            parts.show(Parts.Part.BESIDE);
        });
        grid.addCellFocusListener(e -> {
            focused = e.getItem().orElse(null);
            if (focused != null) {
                point(focused);
            }
        });
        if (change != null) {
            grid.getElement().addEventListener("keydown", e -> key(e.getEventData().get("event.key").asString()))
                    .setFilter("!event.ctrlKey && !event.metaKey && !event.altKey && !['input', 'vaadin-integer-field'].includes(event.composedPath()[0].localName)"
                            + " && ['c', 'u', 'r', 'v', 'n'].includes(event.key.toLowerCase()) && (event.preventDefault() || true)").addEventData("event.key");
            grid.addSelectionListener(e -> chosen());
        }
    }

    private void point(Row r) {
        if (r.card() != null) {
            card.show(r.card());
        } else if (CardSets.card(r.id()) != null) {
            card.show(CardSets.card(r.id()));
        }
    }

    /** What can be done with the selected cards, or how to do without. */
    private void chosen() {
        chosen.removeAll();
        boolean boosters = contents != null && contents.plan().kind() == Kind.BOOSTERS;
        chosen.setVisible(change != null);
        if (change == null) {
            return;
        }
        Set<Row> which = grid.getSelectedItems();
        if (which.isEmpty()) {
            Span hint = new Span(rows.isEmpty() ? "Nothing is in it yet: paste a list, take a whole set or deck, or add cards one by one."
                    : boosters ? "In the table the keys C, U, R, V and N give a card its rarity. Copies are the cards of the slots that are filled from \u201cthe cards of these boosters\u201d."
                    : "Select cards to change many at once.");
            hint.addClassName("deck-facts");
            chosen.add(hint);
            return;
        }
        chosen.add(new Span(which.size() + " selected:"));
        if (boosters) {
            chosen.add(new Rarities(null, false, r -> rarity(grid.getSelectedItems(), r)));
        }
        IntegerField n = new IntegerField();
        n.setPlaceholder("Copies");
        n.setAriaLabel("Copies of each");
        n.setMin(0);
        n.setMax(ProductPlan.MOST);
        n.addClassName("set-number");
        Button give = new Button("Set copies", e -> {
            if (n.getValue() != null && !n.isInvalid()) {
                set(grid.getSelectedItems().stream().collect(Collectors.toMap(Row::id, r -> n.getValue())));
            }
        });
        Button out = new Button("Take out", e -> set(grid.getSelectedItems().stream().collect(Collectors.toMap(Row::id, r -> 0))));
        chosen.add(n, give, out);
    }

    private void key(String key) {
        if (focused != null && contents.plan().kind() == Kind.BOOSTERS) {
            rarity(grid.getSelectedItems().contains(focused) ? grid.getSelectedItems() : List.of(focused), Rarities.of(key));
        }
    }

    /** Gives cards a rarity; one that is as in the card's sets is no change of this product. */
    private void rarity(Collection<Row> which, Rarity r) {
        Map<Integer, Optional<Rarity>> now = new TreeMap<>(contents.plan().rarities());
        which.forEach(row -> {
            if (stock.rarity(row.id()) == r) {
                now.remove(row.id());
            } else {
                now.put(row.id(), Optional.ofNullable(r));
            }
        });
        change.accept(contents.with(contents.plan().withRarities(now)));
    }

    /** Sets the numbers of copies; 0 takes a card out. */
    private void set(Map<Integer, Integer> copies) {
        Map<Integer, Integer> now = new TreeMap<>(contents.plan().cards());
        copies.forEach((card, n) -> {
            if (n > 0) {
                now.put(card, Math.min(ProductPlan.MOST, n));
            } else {
                now.remove(card);
            }
        });
        change.accept(contents.with(contents.plan().withCards(now)));
    }

    // ---- the finder ---------------------------------------------------------------------------------------------

    @Override
    public void point(Ir.CardProgram p) {
        card.show(p);
    }

    @Override
    public void open(Ir.CardProgram p) {
        card.show(p);
        parts.show(Parts.Part.BESIDE);
    }

    @Override
    public void change(Ir.CardProgram p, int by) {
        set(Map.of(p.id(), contents.plan().cards().getOrDefault(p.id(), 0) + by));
    }

    private void addAll(List<Ir.CardProgram> found) {
        add(found.stream().map(Ir.CardProgram::id).toList(), 1);
    }

    /** One copy, or so many, more of each. */
    private void add(Collection<Integer> which, int copies) {
        Map<Integer, Integer> now = new TreeMap<>(contents.plan().cards());
        which.forEach(id -> now.merge(id, copies, (a, b) -> Math.min(ProductPlan.MOST, a + b)));
        change.accept(contents.with(contents.plan().withCards(now)));
        Notification.show(ProductsView.cards(which.size()) + " added" + (copies > 1 ? ", " + copies + " copies of each" : "") + ". \u201cUndo\u201d takes them out again.");
    }

    // ---- many at once -------------------------------------------------------------------------------------------

    /** The dialog that takes a list. */
    ImportDialog paste() {
        ImportDialog[] d = new ImportDialog[1];
        d[0] = new ImportDialog(stock.registry(), ImportDialog.For.PRODUCT,
                lists -> change.accept(contents.plus(lists.stream().map(Cards::of).reduce(Cards.NONE, Cards::plus), d[0].replaces())));
        return d[0];
    }

    /** @param cards with their copies, as a deck has them; a set has one of each */
    private record Box(String label, Cards cards) {
    }

    private void from() {
        ProductsView.run("read", () -> {
            List<Box> boxes = new ArrayList<>();
            for (Rated s : products.sets()) {
                boxes.add(new Box("Set: " + s.name() + (s.owner() == null ? "" : " (by " + s.owner() + ")"),
                        new Cards(Map.of(), s.cards().keySet().stream().filter(stock::scripted).collect(Collectors.toMap(c -> c, c -> 1)), List.of())));
            }
            for (DeckService.Shelved s : decks.own()) {
                boxes.add(new Box("Deck: " + s.deck().getName(), s.cards()));
            }
            for (DeckService.Shelved s : decks.shared()) {
                boxes.add(new Box("Deck: " + s.deck().getName() + " (by " + s.deck().getOwner().getLogin() + ")", s.cards()));
            }
            for (CardSets.CardSet s : CardSets.all().reversed()) {
                boxes.add(new Box("Set: " + s.name() + (s.year().isEmpty() ? "" : " (" + s.year() + ")"),
                        new Cards(Map.of(), stock.set(s.code()).keySet().stream().collect(Collectors.toMap(c -> c, c -> 1)), List.of())));
            }
            for (CardSets.Precon p : CardSets.precons().reversed()) {
                boxes.add(new Box("Precon: " + p.label(), new Cards(Map.of(), p.cards(), List.of())));
            }
            for (DeckOption d : replays.library().decks()) {
                if (d.playable()) {
                    boxes.add(new Box("Deck: " + d.name() + " (bundled)", Cards.of(d.deck(), List.of())));
                }
            }
            ask(boxes);
        });
    }

    private void ask(List<Box> boxes) {
        ComboBox<Box> which = new ComboBox<>("Set or deck");
        which.setItems(boxes);
        which.setItemLabelGenerator(Box::label);
        which.setWidthFull();
        which.setHelperText("One of each card of a set, and the copies a deck has. Part of a set is found with the filters of \u201cFind cards\u201d, which can add all it finds.");
        IntegerField times = new IntegerField("How many of it");
        times.setValue(1);
        times.setMin(1);
        times.setMax(20);
        times.setStepButtonsVisible(true);
        VerticalLayout in = new VerticalLayout(which, times);
        in.setPadding(false);
        Dialog d = new Dialog("Add a set or deck");
        d.setWidth("min(34em, 95vw)");
        d.add(in);
        Button ok = new Button("Add", e -> {
            if (which.isEmpty() || times.isEmpty() || times.isInvalid()) {
                which.setInvalid(which.isEmpty());
                return;
            }
            d.close();
            Cards box = which.getValue().cards();
            Map<Integer, Integer> all = new TreeMap<>();
            box.all().forEach((card, n) -> all.put(card, Math.min(ProductPlan.MOST, n * times.getValue())));
            change.accept(contents.plus(new Cards(Map.of(), all, box.missing()), false));
            Notification.show(which.getValue().label() + " added.");
        });
        ok.addThemeVariants(ButtonVariant.PRIMARY);
        d.getFooter().add(new Button("Cancel", e -> d.close()), ok);
        d.open();
    }
}
