package com.github.enerccio.vtes.app.ui.decks;

import com.github.enerccio.vtes.app.decks.DeckService;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.notification.Notification;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;

/** The user's deleted decks: each can be brought back, or deleted for good. */
class TrashDialog extends Dialog {

    private static final Logger log = LoggerFactory.getLogger(TrashDialog.class);

    private final DeckService decks;
    /** Told when a deck has come back. */
    private final Runnable restored;
    private final Div list = new Div();

    TrashDialog(DeckService decks, Runnable restored) {
        this.decks = decks;
        this.restored = restored;
        setHeaderTitle("Deleted decks");
        setWidth("min(44em, 95vw)");
        add(list);
        getFooter().add(new Button("Close", e -> close()));
        load();
    }

    private void load() {
        list.removeAll();
        List<DeckService.Thrown> thrown;
        try {
            thrown = decks.thrown();
        } catch (Exception e) {
            log.error("The deleted decks could not be read", e);
            list.add(new Span("The deleted decks could not be read: " + e.getMessage()));
            return;
        }
        if (thrown.isEmpty()) {
            list.add(new Span("There are none. A deck you delete stays here until you delete it for good."));
            return;
        }
        thrown.forEach(t -> list.add(row(t)));
    }

    private Div row(DeckService.Thrown t) {
        String id = t.deck().getUuid();
        String name = t.deck().getName();
        Span facts = new Span("deleted " + DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm").withZone(ZoneId.systemDefault()).format(t.deck().getModification().toInstant())
                + " \u00b7 " + versions(t));
        facts.addClassName("deck-facts");
        Div what = new Div(new Span(name), facts);
        what.addClassNames("finder-card", "trash-deck");
        Button restore = new Button("Restore", VaadinIcon.ROTATE_LEFT.create(), e -> act("brought back", () -> {
            decks.trash(id, false);
            restored.run();
            Notification.show(name + " is among your decks again.");
        }));
        Button remove = new Button("Delete for good", VaadinIcon.TRASH.create(), e -> ask(t));
        remove.addThemeVariants(ButtonVariant.TERTIARY, ButtonVariant.ERROR);
        Div row = new Div(what, restore, remove);
        row.addClassName("trash-row");
        return row;
    }

    private static String versions(DeckService.Thrown t) {
        return t.versions() == 1 ? "1 version" : t.versions() + " versions";
    }

    private void ask(DeckService.Thrown t) {
        Dialog d = new Dialog();
        d.setHeaderTitle("Delete " + t.deck().getName() + " for good?");
        d.setWidth("min(32em, 95vw)");
        d.add(new Span("The deck, its " + versions(t) + ", the links to it, and the tests and conversations about it are removed. This can't be undone."));
        Button yes = new Button("Delete for good", e -> {
            d.close();
            act("deleted", () -> decks.remove(t.deck().getUuid()));
        });
        yes.addThemeVariants(ButtonVariant.PRIMARY, ButtonVariant.ERROR);
        d.getFooter().add(new Button("Cancel", e -> d.close()), yes);
        d.open();
    }

    private interface Work {
        void run() throws Exception;
    }

    private void act(String what, Work work) {
        try {
            work.run();
        } catch (Exception e) {
            log.error("A deck of the trash could not be {}", what, e);
            Notification.show("The deck could not be " + what + ": " + e.getMessage());
        }
        load();
    }
}
