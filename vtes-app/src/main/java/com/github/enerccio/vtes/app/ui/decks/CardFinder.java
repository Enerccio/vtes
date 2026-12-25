package com.github.enerccio.vtes.app.ui.decks;

import com.github.enerccio.vtes.cards.CardType;
import com.github.enerccio.vtes.cards.Discipline;
import com.github.enerccio.vtes.dsl.ir.Ir;
import com.github.enerccio.vtes.engine.CardRegistry;
import com.github.enerccio.vtes.engine.CardSearch;
import com.github.enerccio.vtes.engine.CardSets;
import com.github.enerccio.vtes.engine.DeckList;
import com.github.enerccio.vtes.engine.Rarity;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.HasValue;
import com.vaadin.flow.component.Key;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.checkbox.Checkbox;
import com.vaadin.flow.component.combobox.MultiSelectComboBox;
import com.vaadin.flow.component.details.Details;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.grid.GridVariant;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.select.Select;
import com.vaadin.flow.component.textfield.IntegerField;
import com.vaadin.flow.component.textfield.TextField;
import com.vaadin.flow.data.value.ValueChangeMode;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.IntConsumer;
import java.util.function.Predicate;
import java.util.function.ToIntFunction;

/** Every card with a search and filters; a row says how many there are and has the buttons to change that. */
class CardFinder extends VerticalLayout {

    /** What the finder is used for. */
    interface Host {
        /** A card is pointed at. */
        void point(Ir.CardProgram card);

        /** A card is clicked. */
        default void open(Ir.CardProgram card) {
            point(card);
        }

        /** One more of a card ({@code by} 1), or one less. */
        void change(Ir.CardProgram card, int by);
    }

    /** Whether the custom cards are among those found. */
    private enum Custom {
        WITH("Official and custom cards", null), ONLY("Custom cards", true), WITHOUT("Official cards", false);

        final String label;
        final Boolean asked;

        Custom(String label, Boolean asked) {
            this.label = label;
            this.asked = asked;
        }
    }

    private final CardSearch search;
    private final Host host;
    private final Grid<Ir.CardProgram> grid = new Grid<>();
    private final Span found = new Span();
    private final Map<Checkbox, Predicate<Ir.CardProgram>> conditions = new LinkedHashMap<>();

    private final TextField name = new TextField();
    private final Select<String> kind = new Select<>();
    private final TextField text = new TextField("Text");
    private final MultiSelectComboBox<CardType> types;
    private final MultiSelectComboBox<String> clans;
    private final MultiSelectComboBox<Discipline> disciplines;
    private final Checkbox superior = new Checkbox("At superior");
    private final MultiSelectComboBox<String> groups;
    private final MultiSelectComboBox<String> titles;
    private final IntegerField capacityFrom = number("Capacity from");
    private final IntegerField capacityTo = number("Capacity to");
    private final IntegerField poolTo = number("Pool cost up to");
    private final IntegerField bloodTo = number("Blood cost up to");
    private final MultiSelectComboBox<CardSets.CardSet> sets;
    private final MultiSelectComboBox<Rarity> rarities = several("Rarity", List.of(Rarity.values()), Rarity::word);
    private final MultiSelectComboBox<String> tags;
    private final Checkbox legal = new Checkbox("No banned cards");
    private final Select<Custom> custom = new Select<>();
    private final Div filters = new Div();
    private List<Ir.CardProgram> shown = List.of();
    /** Told how many cards are found. */
    private IntConsumer everything = n -> {
    };

    /** @param count how many there are, for the column with the buttons, called {@code title} */
    CardFinder(CardSearch search, String title, ToIntFunction<Ir.CardProgram> count, Host host) {
        this.search = search;
        this.host = host;
        setSizeFull();
        setPadding(false);
        setSpacing(false);
        addClassName("card-finder");

        name.setPlaceholder("Card name");
        name.setPrefixComponent(VaadinIcon.SEARCH.create());
        name.setClearButtonVisible(true);
        name.setValueChangeMode(ValueChangeMode.EAGER);
        name.setHelperText("Enter adds the first card of the list");
        name.setWidthFull();
        name.addValueChangeListener(e -> find());
        name.addKeyPressListener(Key.ENTER, e -> {
            if (!name.isEmpty() && !shown.isEmpty()) {
                host.point(shown.getFirst());
                host.change(shown.getFirst(), 1);
                name.getElement().executeJs("this.inputElement.select()"); // the next name replaces it, another Enter adds one more
            }
        });
        kind.setItems("Crypt and library", "Crypt", "Library");
        kind.setValue("Crypt and library");
        kind.setWidthFull();

        custom.setItems(Custom.values());
        custom.setItemLabelGenerator(c -> c.label);
        custom.setValue(Custom.WITH);
        custom.setWidthFull();
        custom.setAriaLabel("Official or custom cards");
        custom.setVisible(search.custom());
        custom.addValueChangeListener(e -> find());

        types = several("Type", List.of(CardType.values()), CardType::csvName);
        clans = several("Clan", search.clans(), c -> c);
        disciplines = several("Discipline", List.of(Discipline.values()), d -> d.names().getLast());
        groups = several("Group", search.groups(), g -> g);
        titles = several("Title", search.titles(), t -> t);
        sets = several("Set", CardSets.all().reversed(), s -> s.name() + (s.year().isEmpty() ? "" : " (" + s.year() + ")"));
        tags = several("Keyword", search.tags(), t -> t.replace('_', ' '));
        text.setValueChangeMode(ValueChangeMode.LAZY);
        text.setPlaceholder("words of its text");
        text.setClearButtonVisible(true);
        filters.addClassName("card-filters");
        filters.add(text, types, clans, disciplines, superior, groups, titles, capacityFrom, capacityTo, poolTo, bloodTo, sets, rarities, tags, legal);
        rarities.setTooltipText("In the sets chosen; without any, in some set");
        Button clear = new Button("Clear the filters", e -> clear());
        clear.addThemeVariants(ButtonVariant.TERTIARY, ButtonVariant.SMALL);
        filters.add(clear);
        for (HasValue<?, ?> f : List.<HasValue<?, ?>>of(kind, text, types, clans, disciplines, superior, groups, titles, capacityFrom, capacityTo,
                poolTo, bloodTo, sets, rarities, tags, legal)) {
            f.addValueChangeListener(e -> find());
        }
        Details more = new Details("Filters", filters);
        more.setWidthFull();

        grid.addThemeVariants(GridVariant.LUMO_COMPACT, GridVariant.NO_BORDER, GridVariant.NO_ROW_BORDERS);
        grid.addComponentColumn(this::card).setHeader("Card").setFlexGrow(1).setWidth("8em");
        grid.addComponentColumn(p -> buttons(p, count.applyAsInt(p), host)).setHeader(title).setFlexGrow(0).setWidth("8em");
        grid.addItemClickListener(e -> host.open(e.getItem()));
        grid.setSizeFull();
        found.addClassName("card-found");
        add(name, kind, custom, more, found, grid);
        expand(grid);
        find();
    }

    /** One more column with a number, empty for none. */
    void column(String title, Function<Ir.CardProgram, String> value) {
        grid.addColumn(value::apply).setHeader(title).setFlexGrow(0).setWidth("4.5em");
    }

    /** A filter of the page's own. */
    void condition(String label, Predicate<Ir.CardProgram> fits) {
        Checkbox c = new Checkbox(label);
        c.addValueChangeListener(e -> find());
        conditions.put(c, fits);
        addComponentAtIndex(2, c);
    }

    /** The counts have changed. */
    void refresh() {
        if (conditions.keySet().stream().anyMatch(Checkbox::getValue)) {
            find();
        } else {
            grid.getDataProvider().refreshAll();
        }
    }

    /** A button that takes every card found. */
    void all(Function<Integer, String> label, Consumer<List<Ir.CardProgram>> todo) {
        Button b = new Button("", e -> todo.accept(shown));
        b.addThemeVariants(ButtonVariant.TERTIARY, ButtonVariant.SMALL);
        everything = n -> {
            b.setText(label.apply(n));
            b.setEnabled(n > 0);
        };
        everything.accept(shown.size());
        Div line = new Div(found, b);
        line.addClassName("found-line");
        addComponentAtIndex(indexOf(grid), line);
    }

    void focusName() {
        name.focus();
    }

    private Component card(Ir.CardProgram p) {
        Span what = new Span(p.traits().crypt() ? (p.traits().capacity() != null ? p.traits().capacity() : p.traits().life()) + " " + DeckList.disciplines(p)
                + " " + DeckList.clan(p) + ":" + p.traits().group() : DeckList.type(p));
        what.addClassName("deck-facts");
        Div d = new Div(new Span(CardPanel.name(p)), what);
        d.addClassName("finder-card");
        if (CardRegistry.custom(p.id())) {
            d.addComponentAtIndex(1, CardPanel.custom());
        }
        d.getElement().addEventListener("mouseenter", e -> host.point(p));
        return d;
    }

    /** "− 2 +": the buttons to change a count. */
    static Component buttons(Ir.CardProgram p, int count, Host host) {
        return buttons(CardPanel.name(p), count, by -> host.change(p, by));
    }

    /** @param change takes 1 for one more, -1 for one less */
    static Component buttons(String name, int count, IntConsumer change) {
        Button less = new Button(VaadinIcon.MINUS.create(), e -> change.accept(-1));
        less.setEnabled(count > 0);
        less.setAriaLabel("One " + name + " less");
        Button more = new Button(VaadinIcon.PLUS.create(), e -> change.accept(1));
        more.setAriaLabel("One " + name + " more");
        for (Button b : List.of(less, more)) {
            b.addThemeVariants(ButtonVariant.TERTIARY, ButtonVariant.SMALL, ButtonVariant.LUMO_ICON);
        }
        Span n = new Span(String.valueOf(count));
        n.addClassName(count > 0 ? "count-some" : "count-none");
        Div d = new Div(less, n, more);
        d.addClassName("count-buttons");
        return d;
    }

    private void find() {
        CardSearch.Query q = new CardSearch.Query();
        q.name = name.getValue();
        q.text = text.getValue();
        q.crypt = kind.getValue() == null || kind.getValue().startsWith("Crypt and") ? null : kind.getValue().equals("Crypt");
        q.types = types.getValue();
        q.clans = clans.getValue();
        q.disciplines = disciplines.getValue();
        q.superior = superior.getValue();
        q.groups = groups.getValue();
        q.titles = titles.getValue();
        q.capacityFrom = capacityFrom.getValue();
        q.capacityTo = capacityTo.getValue();
        q.poolTo = poolTo.getValue();
        q.bloodTo = bloodTo.getValue();
        q.sets = sets.getValue().stream().map(CardSets.CardSet::code).collect(java.util.stream.Collectors.toSet());
        q.rarities = rarities.getValue();
        q.tags = tags.getValue();
        q.legal = legal.getValue();
        q.custom = custom.getValue().asked;
        List<Predicate<Ir.CardProgram>> also = conditions.entrySet().stream().filter(e -> e.getKey().getValue()).map(Map.Entry::getValue).toList();
        shown = search.find(q).stream().filter(p -> also.stream().allMatch(a -> a.test(p))).toList();
        grid.setItems(new ArrayList<>(shown));
        everything.accept(shown.size());
        found.setText(shown.size() == 1 ? "1 card" : shown.size() + " cards");
    }

    private void clear() {
        filters.getChildren().filter(HasValue.class::isInstance).forEach(c -> ((HasValue<?, ?>) c).clear());
    }

    private static <T> MultiSelectComboBox<T> several(String label, Collection<T> items, Function<T, String> name) {
        MultiSelectComboBox<T> b = new MultiSelectComboBox<>(label);
        b.setItemLabelGenerator(name::apply);
        b.setItems(items);
        b.setClearButtonVisible(true);
        return b;
    }

    private static IntegerField number(String label) {
        IntegerField f = new IntegerField(label);
        f.setMin(0);
        f.setMax(20);
        f.setStepButtonsVisible(true);
        return f;
    }
}
