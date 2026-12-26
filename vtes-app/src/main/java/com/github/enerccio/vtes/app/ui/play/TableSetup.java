package com.github.enerccio.vtes.app.ui.play;

import com.github.enerccio.vtes.app.decks.DeckShelf;
import com.github.enerccio.vtes.app.replay.CardLibrary.DeckOption;
import com.github.enerccio.vtes.app.tables.Tables;
import com.github.enerccio.vtes.app.tables.Tables.Chair;
import com.github.enerccio.vtes.app.tables.Tables.Gathering;
import com.github.enerccio.vtes.app.ui.InviteLink;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.checkbox.Checkbox;
import com.vaadin.flow.component.combobox.ComboBox;
import com.vaadin.flow.component.html.Anchor;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.H2;
import com.vaadin.flow.component.html.H3;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.orderedlayout.FlexComponent;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;

/** A table of several people before its game begins: who sits where, the user's deck, and for the host the order of the seats, the link and the beginning. */
class TableSetup extends Div {

    private final Tables tables;
    private final DeckShelf shelf;
    private final InviteLink link;
    private Gathering shown;

    TableSetup(Tables tables, DeckShelf shelf) {
        this.tables = tables;
        link = new InviteLink("tables/join/", fresh -> TablesWork.run("changed", () -> tables.link(shown.uuid(), fresh)));
        this.shelf = shelf;
        addClassNames("draft-table", "tournament-page", "table-setup");
    }

    /** @param token of the link it was opened with, null for who sits there already */
    void show(Gathering t, String token) {
        if (t.equals(shown)) {
            return;
        }
        shown = t;
        removeAll();
        H2 title = new H2(t.name());
        title.addClassName("deck-name");
        Div facts = new Div((t.yours() ? "Your table" : "A table of " + t.host()) + " \u00b7 " + t.chairs().size() + " seats \u00b7 " + TimeFields.words(t.times()) + (t.effects() ? " \u00b7 draft effects" : ""));
        facts.addClassName("deck-facts");
        add(title, facts, new H3("Seats"));
        Div seats = new Div();
        seats.addClassName("draft-seats");
        for (int i = 0; i < t.chairs().size(); i++) {
            seats.add(chair(t, i));
        }
        add(seats);
        if (t.yours()) {
            Checkbox drawn = new Checkbox("Draw the order of the seats when the game begins", t.drawn());
            drawn.addValueChangeListener(e -> TablesWork.run("changed", () -> tables.drawn(t.uuid(), e.getValue())));
            add(drawn);
        } else {
            add(new Div(less(t.drawn() ? "The order of the seats is drawn when the game begins." : "The first one goes first.")));
        }
        if (t.sits()) {
            add(deck(t));
        }
        HorizontalLayout buttons = new HorizontalLayout();
        buttons.setWrap(true);
        buttons.setDefaultVerticalComponentAlignment(FlexComponent.Alignment.CENTER);
        if (t.yours()) {
            add(link);
            link.show(t.token());
            Button begin = new Button("Begin the game", VaadinIcon.PLAY_CIRCLE.create(), e -> TablesWork.run("begun", () -> tables.begin(t.uuid())));
            begin.addThemeVariants(ButtonVariant.PRIMARY);
            begin.setTooltipText("Nobody can sit down any more then");
            Button away = new Button("Clear the table", VaadinIcon.TRASH.create(), e -> TablesWork.run("closed", () -> {
                tables.close(t.uuid());
                UI.getCurrent().navigate("tables");
            }));
            away.addThemeVariants(ButtonVariant.TERTIARY);
            buttons.add(begin, away);
        } else if (t.sits()) {
            Button leave = new Button("Leave", VaadinIcon.EXIT.create(), e -> TablesWork.run("left", () -> {
                tables.leave(t.uuid());
                UI.getCurrent().navigate("tables");
            }));
            buttons.add(less("The game begins when " + t.host() + " begins it; this page shows it."), leave);
        } else if (t.free()) {
            Button sit = new Button("Take a seat", VaadinIcon.CHECK.create(), e -> TablesWork.run("joined", () -> UI.getCurrent().navigate("tables/" + tables.join(token))));
            sit.addThemeVariants(ButtonVariant.PRIMARY);
            buttons.add(sit, less("The others see your login."));
        } else {
            buttons.add(less("All seats are taken."));
        }
        Anchor all = new Anchor("tables", "All tables");
        all.getElement().setAttribute("router-link", true);
        buttons.add(all);
        add(buttons);
    }

    private Div chair(Gathering t, int i) {
        Chair c = t.chairs().get(i);
        Div seat = new Div(less((t.drawn() ? "" : i + 1 + ".")));
        if (c.name() == null) {
            seat.add(less("free: a rule bot gets it if nobody comes"));
        } else {
            Span name = new Span(c.name() + (c.you() ? " (you)" : ""));
            name.addClassName(c.you() ? "tournament-you" : "test-player");
            seat.add(name);
            if (c.host()) {
                seat.add(less("host"));
            }
            seat.add(less(c.deck() != null ? c.deck() : c.chosen() ? c.person() ? "has chosen a deck" : "computer player" : "no deck yet"));
        }
        if (t.yours()) {
            if (!t.drawn()) {
                seat.add(move(t, i, -1, VaadinIcon.ARROW_UP, i > 0), move(t, i, 1, VaadinIcon.ARROW_DOWN, i < t.chairs().size() - 1));
            }
            if (c.person() && c.name() != null && !c.host()) {
                Button off = new Button("Take off", e -> TablesWork.run("changed", () -> tables.takeOff(t.uuid(), c.user())));
                off.addThemeVariants(ButtonVariant.LUMO_TERTIARY_INLINE, ButtonVariant.SMALL);
                off.setAriaLabel("Take " + c.name() + " off their seat");
                off.setTooltipText("They can sit down again with a new link only");
                seat.add(off);
            }
        }
        return seat;
    }

    private Button move(Gathering t, int seat, int by, VaadinIcon icon, boolean can) {
        Button b = new Button(icon.create(), e -> TablesWork.run("changed", () -> tables.move(t.uuid(), seat, by)));
        b.addThemeVariants(ButtonVariant.LUMO_TERTIARY_INLINE, ButtonVariant.SMALL);
        b.setAriaLabel("Seat " + (seat + 1) + (by < 0 ? " earlier" : " later"));
        b.setEnabled(can);
        return b;
    }

    private Div deck(Gathering t) {
        ComboBox<DeckOption> deck = decks(shelf);
        deck.setLabel("Your deck");
        String mine = t.chairs().stream().filter(Chair::you).findFirst().orElseThrow().deck();
        deck.setHelperText("The others see only that you have chosen one. Custom cards in it are lent to this table only.");
        if (mine != null) {
            deck.getListDataView().getItems().filter(d -> d.name().equals(mine)).findFirst().ifPresent(deck::setValue);
        }
        deck.addValueChangeListener(e -> {
            if (e.isFromClient() && e.getValue() != null) {
                TablesWork.run("changed", () -> tables.choose(t.uuid(), id(e.getValue())));
            }
        });
        return new Div(deck);
    }

    /** The decks the user can play. */
    static ComboBox<DeckOption> decks(DeckShelf shelf) {
        ComboBox<DeckOption> deck = new ComboBox<>();
        deck.setItemLabelGenerator(DeckOption::name);
        deck.setItems(shelf.options().stream().filter(DeckOption::playable).toList());
        deck.setWidth("22em");
        deck.setMaxWidth("100%");
        return deck;
    }

    static String id(DeckOption d) {
        return d.source().matches("\\p{XDigit}{8}(-\\p{XDigit}{4}){3}-\\p{XDigit}{12}") ? d.source() : DeckShelf.id(d);
    }

    private static Span less(String text) {
        Span s = new Span(text);
        s.addClassName("deck-facts");
        return s;
    }
}
