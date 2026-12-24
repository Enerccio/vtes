package com.github.enerccio.vtes.app.ui.cards;

import com.github.enerccio.vtes.app.cards.CardLookup;
import com.github.enerccio.vtes.app.cards.CardLookup.Found;
import com.github.enerccio.vtes.app.cards.CardLookup.Shown;
import com.github.enerccio.vtes.app.cards.ScriptHelp;
import com.github.enerccio.vtes.cards.CardType;
import com.github.enerccio.vtes.cards.Discipline;
import com.github.enerccio.vtes.dsl.ir.Ir;
import com.github.enerccio.vtes.engine.CardSearch;
import com.github.enerccio.vtes.engine.CardSets;
import com.github.enerccio.vtes.engine.DeckList;
import com.github.enerccio.vtes.engine.Rarity;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.HasValue;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.combobox.MultiSelectComboBox;
import com.vaadin.flow.component.details.Details;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.H4;
import com.vaadin.flow.component.html.Image;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.notification.Notification;
import com.vaadin.flow.component.textfield.TextField;
import com.vaadin.flow.data.value.ValueChangeMode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;

import java.util.Collection;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Function;

/** Looks up a card beside the script one writes ({@link CardLookup}): its picture and its script, to read, copy, and take rules from. */
@Configurable(preConstruction = true)
class LookupPanel extends Div {

    private static final Logger log = LoggerFactory.getLogger(LookupPanel.class);

    @Autowired
    private CardLookup lookup;

    @Autowired
    private ScriptHelp help;

    /** Puts text into the user's own script. */
    private final Consumer<String> insert;
    private final TextField name = new TextField();
    private final TextField text = new TextField("Text");
    private final MultiSelectComboBox<CardType> types = several("Type", List.of(CardType.values()), CardType::csvName);
    private final MultiSelectComboBox<Discipline> disciplines = several("Discipline", List.of(Discipline.values()), d -> d.names().getLast());
    private final MultiSelectComboBox<String> clans;
    private final MultiSelectComboBox<CardSets.CardSet> sets = several("Set", CardSets.all().reversed(), s -> s.name() + (s.year().isEmpty() ? "" : " (" + s.year() + ")"));
    private final MultiSelectComboBox<Rarity> rarities = several("Rarity", List.of(Rarity.values()), Rarity::word);
    private final Div search = new Div();
    private final Div found = new Div();
    private final Div card = new Div();
    private final ScriptField script = new ScriptField(typed -> {
    });

    LookupPanel(Consumer<String> insert) {
        this.insert = insert;
        addClassName("lookup-panel");
        clans = several("Clan", lookup.clans(), c -> c);
        name.setPlaceholder("Card name");
        name.setAriaLabel("Card name");
        name.setPrefixComponent(VaadinIcon.SEARCH.create());
        name.setClearButtonVisible(true);
        name.setWidthFull();
        name.setValueChangeMode(ValueChangeMode.LAZY);
        text.setPlaceholder("words of its text");
        text.setClearButtonVisible(true);
        text.setValueChangeMode(ValueChangeMode.LAZY);
        Div filters = new Div(text, types, disciplines, clans, sets, rarities);
        rarities.setTooltipText("In the sets chosen; without any, in some set");
        filters.addClassName("trait-fields");
        for (HasValue<?, ?> f : List.<HasValue<?, ?>>of(name, text, types, disciplines, clans, sets, rarities)) {
            f.addValueChangeListener(e -> find());
        }
        Details more = new Details("Filters", filters);
        more.setWidthFull();
        search.add(name, more, found);
        script.readonly(true);
        script.getElement().setAttribute("whole", true);
        script.onCopied(all -> Notification.show(all ? "The script is copied." : "What is selected is copied."));
        card.setVisible(false);
        add(search, card);
    }

    /** Looks for what is asked for now; all cards when that is nothing. */
    private void find() {
        CardSearch.Query q = new CardSearch.Query();
        q.name = name.getValue();
        q.text = text.getValue();
        q.types = types.getValue();
        q.disciplines = disciplines.getValue();
        q.clans = clans.getValue();
        q.sets = sets.getValue().stream().map(CardSets.CardSet::code).collect(java.util.stream.Collectors.toSet());
        q.rarities = rarities.getValue();
        found.removeAll();
        try {
            List<Found> all = lookup.find(q);
            Div count = new Div(all.isEmpty() ? "No card is called so or fits that." : all.size() == 1 ? "1 card" : all.size() + " cards");
            count.addClassName("help-line");
            found.add(count, new LongList<>(all, this::row));
        } catch (Exception e) {
            log.error("The cards could not be looked up", e);
            found.add(new Div("The cards could not be read: " + e.getMessage()));
        }
    }

    @Override
    protected void onAttach(com.vaadin.flow.component.AttachEvent event) {
        super.onAttach(event);
        if (found.getComponentCount() == 0) {
            find();
        }
    }

    private Component row(Found f) {
        Button open = new Button(f.name(), e -> open(f));
        open.addThemeVariants(ButtonVariant.TERTIARY, ButtonVariant.SMALL);
        Div d = new Div(open, by(f), facts(f));
        d.addClassName("lookup-row");
        return d;
    }

    /** Whose card it is, nothing for an official one. */
    private static Span by(Found f) {
        Span s = new Span(f.mine() ? "yours" : f.by() == null ? "" : "by " + f.by());
        s.addClassName("card-custom");
        s.setVisible(f.by() != null);
        return s;
    }

    private static Span facts(Found f) {
        Ir.CardProgram p = f.card();
        Span s = new Span(p == null ? "with errors" : p.traits().crypt()
                ? (p.traits().capacity() != null ? p.traits().capacity() : p.traits().life()) + " " + DeckList.disciplines(p) + " " + DeckList.clan(p) + ":" + p.traits().group()
                : DeckList.type(p));
        s.addClassName("deck-facts");
        return s;
    }

    /** Shows an official card. */
    void open(Ir.CardProgram official) {
        open(CardLookup.official(official));
    }

    private void open(Found f) {
        Shown s;
        try {
            s = lookup.show(f);
        } catch (Exception e) {
            log.error("The card {} could not be shown", f.number(), e);
            Notification.show("The card could not be read: " + e.getMessage());
            return;
        }
        if (s == null) {
            Notification.show(f.name() + " is not shared any more, or it was deleted.");
            find();
            return;
        }
        Button back = small("All cards", VaadinIcon.ARROW_LEFT);
        back.addClickListener(e -> list());
        Image picture = new Image(s.picture(), s.card().name());
        picture.addClassName("card-image");
        Button copy = small("Copy", VaadinIcon.COPY);
        copy.setTooltipText("What is selected in the script, or all of it");
        script.copiesWith(copy);
        Button in = small("Insert its rules", VaadinIcon.PLUS);
        in.setTooltipText("What it does, without its traits, at the caret in your script");
        in.addClickListener(e -> {
            String rules = help.rules(s.script());
            if (rules.isBlank()) {
                Notification.show("It has no rules that could be inserted.");
            } else {
                insert.accept(rules);
            }
        });
        Div tools = new Div(copy, in);
        Div head = new Div(new H4(s.card().name()), by(s.card()), facts(s.card()));
        head.addClassName("lookup-head");
        script.keep("read " + f.number());
        script.value(s.script());
        card.removeAll();
        Div printed = new Div(CardSets.printed(f.number()));
        printed.addClassName("card-printed");
        card.add(back, head, picture, printed, tools, script);
        search.setVisible(false);
        card.setVisible(true);
        Part.turn(this, "card " + f.number());
    }

    /** Back to what was found, where it was. */
    private void list() {
        card.setVisible(false);
        search.setVisible(true);
        Part.turn(this, "");
    }

    private static Button small(String text, VaadinIcon icon) {
        Button b = new Button(text, icon.create());
        b.addThemeVariants(ButtonVariant.TERTIARY, ButtonVariant.SMALL);
        return b;
    }

    private static <T> MultiSelectComboBox<T> several(String label, Collection<T> items, Function<T, String> name) {
        MultiSelectComboBox<T> b = new MultiSelectComboBox<>(label);
        b.setItemLabelGenerator(name::apply);
        b.setItems(items);
        b.setClearButtonVisible(true);
        return b;
    }
}
