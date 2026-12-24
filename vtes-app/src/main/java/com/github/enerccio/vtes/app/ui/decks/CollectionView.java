package com.github.enerccio.vtes.app.ui.decks;

import com.github.enerccio.vtes.app.decks.Cards;
import com.github.enerccio.vtes.app.decks.CollectionService;
import com.github.enerccio.vtes.app.decks.DeckService;
import com.github.enerccio.vtes.app.decks.DeckShelf;
import com.github.enerccio.vtes.app.replay.CardLibrary.DeckOption;
import com.github.enerccio.vtes.app.replay.ReplayService;
import com.github.enerccio.vtes.dsl.ir.Ir;
import com.github.enerccio.vtes.engine.CardSets;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.combobox.ComboBox;
import com.vaadin.flow.component.details.Details;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.html.Anchor;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.H2;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.notification.Notification;
import com.vaadin.flow.component.orderedlayout.FlexComponent;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.splitlayout.SplitLayout;
import com.vaadin.flow.component.textfield.IntegerField;
import com.vaadin.flow.server.streams.DownloadHandler;
import com.vaadin.flow.server.streams.DownloadResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Map;

/** The cards the user owns: counted card by card, imported, or added a deck at a time. */
@Configurable(preConstruction = true)
public class CollectionView extends VerticalLayout implements CardFinder.Host {

    private static final Logger log = LoggerFactory.getLogger(CollectionView.class);

    @Autowired
    private ReplayService replays;

    @Autowired
    private CollectionService collection;

    @Autowired
    private DeckService decks;

    private Parts parts;
    private final Span summary = new Span();
    private final Div unknown = new Div();
    private final CardPanel card = new CardPanel();
    private final Button undo = new Button("Undo", VaadinIcon.ARROW_BACKWARD.create(), e -> undo());
    private final Deque<Cards> past = new ArrayDeque<>();
    private CardFinder finder;
    /** Whether the cards without a script are listed. */
    private boolean open;
    private Cards cards = Cards.NONE;

    public CollectionView() {
        setSizeFull();
        addClassName("page-fill");
        try {
            cards = collection.cards();
        } catch (Exception e) {
            log.error("The collection could not be read", e);
            add(new Span("The collection could not be read: " + e.getMessage()));
            return;
        }
        H2 title = new H2("My collection");
        title.addClassName("deck-name");
        Button add = new Button("Import", VaadinIcon.UPLOAD.create(), e -> {
            ImportDialog[] d = new ImportDialog[1];
            d[0] = new ImportDialog(replays.library().registry(), ImportDialog.For.COLLECTION, lists -> {
                Cards read = lists.stream().map(Cards::of).reduce(Cards.NONE, Cards::plus);
                set(d[0].replaces() ? read : cards.plus(read));
            });
            d[0].open();
        });
        add.addThemeVariants(ButtonVariant.PRIMARY);
        Anchor export = new Anchor(DownloadHandler.fromInputStream(e -> new DownloadResponse(new ByteArrayInputStream(
                cards.text("My collection", "", "", replays.library().registry()).getBytes(StandardCharsets.UTF_8)), "My collection.txt", "text/plain", -1)), "");
        export.add(new Button("Export", VaadinIcon.DOWNLOAD.create()));
        Button remove = new Button("Remove all", VaadinIcon.TRASH.create(), e -> set(Cards.NONE));
        HorizontalLayout buttons = new HorizontalLayout(add, new Button("Add a deck or precon", VaadinIcon.PLUS.create(), e -> addDeck()), export, undo, remove);
        buttons.setWrap(true);
        buttons.addClassNames("deck-buttons", "deck-actions");
        HorizontalLayout head = new HorizontalLayout(title, summary);
        head.setWrap(true);
        head.setDefaultVerticalComponentAlignment(FlexComponent.Alignment.BASELINE);
        finder = new CardFinder(replays.library().search(), "Owned", p -> cards.count(p.id()), this);
        finder.condition("Only cards I own", p -> cards.count(p.id()) > 0);
        card.setSizeFull();
        parts = new Parts(this);
        SplitLayout split = new SplitLayout(parts.part(Parts.Part.FIND, "Cards", finder), parts.part(Parts.Part.BESIDE, "Card", card));
        split.setSizeFull();
        split.setSplitterPosition(66);
        unknown.addClassName("deck-actions");
        add(head, parts, buttons, unknown, split);
        expand(split);
        tell();
    }

    private void tell() {
        summary.setText(cards.size() == 0 ? "No cards yet: import a list, add a precon, or count them here"
                : cards.size() + " cards, " + cards.all().size() + " different");
        undo.setEnabled(!past.isEmpty());
        unknown.removeAll();
        for (String line : cards.missing()) {
            unknown.add(DeckView.unknown(line, () -> set(cards.without(line))));
        }
        Map<CardSets.Official, Integer> others = cards.unscripted(replays.library().registry());
        if (others.isEmpty()) {
            return;
        }
        Details unscripted = new Details(others.size() == 1 ? "1 card has no script yet: it can't be played" : others.size() + " cards have no script yet: they can't be played");
        unscripted.setWidthFull();
        unscripted.setOpened(open);
        unscripted.addOpenedChangeListener(e -> open = e.isOpened());
        unknown.add(unscripted);
        others.forEach((o, n) -> {
            Div row = new Div(CardFinder.buttons(o.name(), n, by -> set(cards.with(o.id(), by))), new Span(o.name()));
            row.addClassName("deck-row");
            row.addClickListener(e -> {
                card.show(o);
                parts.show(Parts.Part.BESIDE);
            });
            unscripted.add(row);
        });
    }

    private void set(Cards now) {
        if (now.equals(cards)) {
            return;
        }
        past.push(cards);
        while (past.size() > 200) {
            past.removeLast();
        }
        keep(now);
    }

    private void undo() {
        if (!past.isEmpty()) {
            keep(past.pop());
        }
    }

    private void keep(Cards now) {
        try {
            collection.set(now);
            cards = now;
        } catch (Exception e) {
            log.error("The collection could not be saved", e);
            Notification.show("The collection could not be saved: " + e.getMessage());
        }
        tell();
        finder.refresh();
    }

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
        set(cards.with(p, by));
    }

    private record Box(String label, Cards cards) {
    }

    private void addDeck() {
        List<Box> boxes = new ArrayList<>();
        for (CardSets.Precon p : CardSets.precons().reversed()) {
            Cards c = Cards.NONE;
            for (var e : p.cards().entrySet()) {
                c = c.with(e.getKey(), e.getValue());
            }
            boxes.add(new Box("Precon: " + p.label(), c));
        }
        try {
            for (DeckService.Shelved s : decks.own()) {
                boxes.add(new Box(s.deck().getName(), s.cards()));
            }
        } catch (Exception e) {
            log.error("The decks could not be read", e);
        }
        for (DeckOption d : replays.library().decks()) {
            if (d.playable()) {
                boxes.add(new Box(d.name() + " (bundled)", Cards.of(d.deck(), List.of())));
            }
        }
        ComboBox<Box> which = new ComboBox<>("Deck or precon");
        which.setItems(boxes);
        which.setItemLabelGenerator(Box::label);
        which.setWidthFull();
        IntegerField times = new IntegerField("How many of it");
        times.setValue(1);
        times.setMin(1);
        times.setMax(20);
        times.setStepButtonsVisible(true);
        VerticalLayout content = new VerticalLayout(which, times);
        content.setPadding(false);
        Dialog d = new Dialog();
        d.setHeaderTitle("Add a deck or precon");
        d.setWidth("min(32em, 95vw)");
        d.add(content);
        Button ok = new Button("Add", e -> {
            if (which.isEmpty() || times.isInvalid() || times.isEmpty()) {
                which.setInvalid(which.isEmpty());
                return;
            }
            d.close();
            Cards now = cards;
            for (int i = 0; i < times.getValue(); i++) {
                now = now.plus(which.getValue().cards());
            }
            set(now);
            Notification.show(which.getValue().label() + " added.");
        });
        ok.addThemeVariants(ButtonVariant.PRIMARY);
        d.getFooter().add(new Button("Cancel", e -> d.close()), ok);
        d.open();
    }
}
