package com.github.enerccio.vtes.app.ui.players;

import com.github.enerccio.vtes.app.players.ComputerPlayer;
import com.github.enerccio.vtes.app.players.PlayerService;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.confirmdialog.ConfirmDialog;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.notification.Notification;

import java.util.List;

/** The user's deleted computer players: each can be brought back, or deleted for good. */
class PlayerTrashDialog extends Dialog {

    private final PlayerService players;
    /** Told when a player has come back. */
    private final Runnable restored;
    private final Div list = new Div();

    PlayerTrashDialog(PlayerService players, Runnable restored) {
        this.players = players;
        this.restored = restored;
        setHeaderTitle("Deleted players");
        setWidth("min(44em, 95vw)");
        add(list);
        getFooter().add(new Button("Close", e -> close()));
        load();
    }

    private void load() {
        list.removeAll();
        PlayersView.run("read", () -> {
            List<ComputerPlayer> thrown = players.thrown();
            if (thrown.isEmpty()) {
                list.add(new Span("There are none. A player you delete stays here, with its memory, until you delete it for good."));
            }
            thrown.forEach(p -> list.add(row(p)));
        });
    }

    private Div row(ComputerPlayer p) {
        Span facts = new Span("deleted " + PlayersView.time(p.getModification().toInstant()));
        facts.addClassName("deck-facts");
        Div what = new Div(new Span(p.getName()), facts);
        what.addClassNames("finder-card", "trash-deck");
        Button restore = new Button("Restore", VaadinIcon.ROTATE_LEFT.create(), e -> {
            if (PlayersView.run("brought back", () -> players.trash(p.getUuid(), false))) {
                restored.run();
                load();
                Notification.show(p.getName() + " is among your players again.");
            }
        });
        Button remove = new Button("Delete for good", VaadinIcon.TRASH.create(), e -> {
            ConfirmDialog d = new ConfirmDialog("Delete " + p.getName() + " for good?", "The player and everything it remembers, of its games with anybody, are removed. Saved games keep its name."
                    + " This can't be undone.", "Delete for good", x -> {
                PlayersView.run("deleted", () -> players.remove(p.getUuid()));
                load();
            });
            d.setCancelable(true);
            d.setConfirmButtonTheme("error primary");
            d.open();
        });
        remove.addThemeVariants(ButtonVariant.TERTIARY, ButtonVariant.ERROR);
        Div row = new Div(what, restore, remove);
        row.addClassName("trash-row");
        return row;
    }
}
