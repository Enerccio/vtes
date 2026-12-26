package com.github.enerccio.vtes.app.ui.tournaments;

import com.github.enerccio.vtes.app.decks.DeckShelf;
import com.github.enerccio.vtes.app.replay.CardLibrary.DeckOption;
import com.github.enerccio.vtes.app.tournaments.Signups;
import com.github.enerccio.vtes.app.tournaments.Signups.Gathering;
import com.github.enerccio.vtes.app.tournaments.Signups.Person;
import com.github.enerccio.vtes.app.ui.InviteLink;
import com.github.enerccio.vtes.app.ui.play.TimeFields;
import com.github.enerccio.vtes.bots.event.Event;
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
import com.vaadin.flow.component.notification.Notification;
import com.vaadin.flow.component.orderedlayout.FlexComponent;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.component.select.Select;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/** A tournament of several people before it begins: what is played, who takes part, the user's deck, and for the host the link and the beginning. */
class SignupPanel extends Div {

    private final Signups signups;
    private final DeckShelf shelf;
    private final InviteLink link;
    private Gathering shown;

    SignupPanel(Signups signups, DeckShelf shelf) {
        this.signups = signups;
        this.shelf = shelf;
        link = new InviteLink("tournaments/join/", fresh -> TournamentsView.run("changed", () -> signups.link(shown.uuid(), fresh)));
        addClassNames("draft-table", "tournament-page");
    }

    /**
     * @param token  of the link it was opened with, null for who takes part already
     * @param delete asks whether it is to go
     */
    void show(Gathering t, String token, Runnable delete) {
        if (t.equals(shown)) {
            return;
        }
        shown = t;
        removeAll();
        H2 title = new H2(t.name());
        title.addClassName("deck-name");
        Div facts = new Div((t.yours() ? "Your tournament" : "A tournament of " + t.host()) + " \u00b7 " + t.rounds() + " rounds, and a final with " + Event.FINAL_FROM + " players or more \u00b7 a game ends after "
                + t.limit() + " rounds of its table \u00b7 " + TimeFields.words(t.times()) + (t.draft() ? " \u00b7 draft effects" : ""));
        facts.addClassName("deck-facts");
        add(title, facts, new H3("People: " + t.people().size() + " of " + t.places() + " seats"));
        Div seats = new Div();
        seats.addClassName("draft-seats");
        t.people().forEach(p -> seats.add(seat(t, p)));
        if (t.free()) {
            int free = t.places() - t.people().size();
            seats.add(new Div(less((free == 1 ? "1 seat is" : free + " seats are") + " free: rule bots with bundled decks get what nobody takes")));
        }
        add(seats);
        if (!t.others().isEmpty()) {
            add(new Div(less("Computer players: " + counted(t.others()))));
        }
        if (t.sits()) {
            add(deck(t));
        }
        HorizontalLayout buttons = new HorizontalLayout();
        buttons.setWrap(true);
        buttons.setDefaultVerticalComponentAlignment(FlexComponent.Alignment.BASELINE);
        if (t.yours()) {
            add(link);
            link.show(t.token());
            host(t, buttons, delete);
        } else if (t.sits()) {
            Button leave = new Button("Leave", VaadinIcon.EXIT.create(), e -> TournamentsView.run("left", () -> {
                signups.leave(t.uuid());
                UI.getCurrent().navigate("tournaments");
            }));
            buttons.add(less("It begins when " + t.host() + " begins it; this page shows it, and your table. Your table waits five minutes for you, then its clocks run."), leave);
        } else if (t.free()) {
            Button sit = new Button("Take part", VaadinIcon.CHECK.create(), e -> TournamentsView.run("joined", () -> UI.getCurrent().navigate("tournaments/" + signups.join(token))));
            sit.addThemeVariants(ButtonVariant.PRIMARY);
            buttons.add(sit, less("The others see your login."));
        } else {
            buttons.add(less("All seats are taken."));
        }
        Anchor all = new Anchor("tournaments", "All tournaments");
        all.getElement().setAttribute("router-link", true);
        buttons.add(all);
        add(buttons);
    }

    /** Each once, with how many there are of it. */
    private static String counted(List<String> names) {
        Map<String, Long> all = names.stream().collect(Collectors.groupingBy(n -> n, LinkedHashMap::new, Collectors.counting()));
        return all.entrySet().stream().map(e -> e.getValue() == 1 ? e.getKey() : e.getValue() + " \u00d7 " + e.getKey()).collect(Collectors.joining(", "));
    }

    private void host(Gathering t, HorizontalLayout buttons, Runnable delete) {
        Select<Integer> count = new Select<>();
        count.setLabel("Players");
        count.setItems(t.sizes());
        if (!t.sizes().isEmpty()) {
            count.setValue(t.sizes().getLast());
        }
        count.setWidth("6em");
        count.setTooltipText("Tables have five or four seats. With fewer players fewer bots take part");
        Checkbox agreed = new Checkbox(String.join(", ", t.models()) + (t.models().size() == 1 ? " is" : " are") + " played by a language model: about 200 questions a game, against your allowance");
        agreed.setVisible(!t.models().isEmpty());
        Button begin = new Button("Begin the tournament", VaadinIcon.PLAY_CIRCLE.create(), e -> {
            if (agreed.isVisible() && !agreed.getValue()) {
                Notification.show("A model takes part: tick the box first.", 6000, Notification.Position.MIDDLE);
            } else if (count.getValue() != null) {
                TournamentsView.run("begun", () -> signups.begin(t.uuid(), count.getValue()));
            }
        });
        begin.addThemeVariants(ButtonVariant.PRIMARY);
        begin.setTooltipText("Nobody can take part any more then");
        Button away = new Button("Delete", VaadinIcon.TRASH.create(), e -> delete.run());
        away.addThemeVariants(ButtonVariant.TERTIARY);
        buttons.add(count, agreed, begin, away);
    }

    private Div seat(Gathering t, Person p) {
        Span name = new Span(p.name() + (p.you() ? " (you)" : ""));
        name.addClassName(p.you() ? "tournament-you" : "test-player");
        Div seat = new Div(name);
        if (p.host()) {
            seat.add(less("host"));
        }
        seat.add(less(p.you() && t.deck() != null ? t.deck() : p.chosen() ? "has chosen a deck" : "no deck yet"));
        if (t.yours() && !p.host()) {
            Button off = new Button("Take off", e -> TournamentsView.run("changed", () -> signups.takeOff(t.uuid(), p.user())));
            off.addThemeVariants(ButtonVariant.LUMO_TERTIARY_INLINE, ButtonVariant.SMALL);
            off.setAriaLabel("Take " + p.name() + " off their seat");
            off.setTooltipText("They can take part again with a new link only");
            seat.add(off);
        }
        return seat;
    }

    private Div deck(Gathering t) {
        ComboBox<DeckOption> deck = new ComboBox<>("Your deck");
        deck.setItemLabelGenerator(DeckOption::name);
        deck.setItems(shelf.options().stream().filter(DeckOption::playable).toList());
        deck.setWidth("22em");
        deck.setMaxWidth("100%");
        deck.setHelperText("As it is now, for all rounds. The others see only that you have chosen one, and which one when the tournament is over. Custom cards in it are lent to this tournament only.");
        if (t.deck() != null) {
            deck.getListDataView().getItems().filter(d -> d.name().equals(t.deck())).findFirst().ifPresent(deck::setValue);
        }
        deck.addValueChangeListener(e -> {
            if (e.isFromClient() && e.getValue() != null) {
                TournamentsView.run("changed", () -> signups.choose(t.uuid(), shelf.origin(e.getValue()).deck()));
            }
        });
        return new Div(deck);
    }

    private static Span less(String text) {
        Span s = new Span(text);
        s.addClassName("deck-facts");
        return s;
    }
}
