package com.github.enerccio.vtes.app.ui.cards;

import com.github.enerccio.vtes.app.cards.CustomCard;
import com.github.enerccio.vtes.app.cards.CustomCardService;
import com.github.enerccio.vtes.app.decks.DeckService;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.confirmdialog.ConfirmDialog;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.notification.Notification;

import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;

/** The user's deleted cards: each can be brought back, or deleted for good. */
class CardTrashDialog extends Dialog {

    private final CustomCardService service;
    private final DeckService decks;
    /** Told when a card has come back. */
    private final Runnable restored;
    private final Div list = new Div();

    CardTrashDialog(CustomCardService service, DeckService decks, Runnable restored) {
        this.service = service;
        this.decks = decks;
        this.restored = restored;
        setHeaderTitle("Deleted cards");
        setWidth("min(44em, 95vw)");
        add(list);
        getFooter().add(new Button("Close", e -> close()));
        load();
    }

    private void load() {
        list.removeAll();
        CardEditView.run("read", () -> {
            List<CustomCard> thrown = service.thrown();
            if (thrown.isEmpty()) {
                list.add(new Span("There are none. A card you delete stays here until you delete it for good."));
            }
            thrown.forEach(c -> list.add(row(c)));
        });
    }

    private Div row(CustomCard c) {
        Span facts = new Span("deleted " + DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm").withZone(ZoneId.systemDefault()).format(c.getModification().toInstant()));
        facts.addClassName("deck-facts");
        Div what = new Div(new Span(c.getName()), facts);
        what.addClassNames("finder-card", "trash-deck");
        Button restore = new Button("Restore", VaadinIcon.ROTATE_LEFT.create(), e -> CardEditView.run("brought back", () -> {
            service.trash(c.getUuid(), false);
            restored.run();
            load();
            Notification.show(c.getName() + " is among your cards again.");
        }));
        Button remove = new Button("Delete for good", VaadinIcon.TRASH.create(), e -> ask(c));
        remove.addThemeVariants(ButtonVariant.TERTIARY, ButtonVariant.ERROR);
        Div row = new Div(what, restore, remove);
        row.addClassName("trash-row");
        return row;
    }

    private void ask(CustomCard c) {
        CardEditView.run("deleted", () -> {
            ConfirmDialog d = new ConfirmDialog("Delete " + c.getName() + " for good?", "The card, its versions, its picture and its notes are removed."
                    + CardEditView.held(decks.holding(c.getNumber())) + " This can't be undone.", "Delete for good", e -> CardEditView.run("deleted", () -> {
                service.remove(c.getUuid());
                load();
            }));
            d.setCancelable(true);
            d.setConfirmButtonTheme("error primary");
            d.open();
        });
    }
}
