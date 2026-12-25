package com.github.enerccio.vtes.app.ui.decks;

import com.github.enerccio.vtes.app.products.ProductService;
import com.github.enerccio.vtes.app.products.StoredProduct;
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

/** The user's deleted cubes and boosters: each can be brought back, or deleted for good. */
class ProductTrashDialog extends Dialog {

    private final ProductService service;
    /** Told when one has come back. */
    private final Runnable restored;
    private final Div list = new Div();

    ProductTrashDialog(ProductService service, Runnable restored) {
        this.service = service;
        this.restored = restored;
        setHeaderTitle("Deleted cubes and boosters");
        setWidth("min(44em, 95vw)");
        add(list);
        getFooter().add(new Button("Close", e -> close()));
        load();
    }

    private void load() {
        list.removeAll();
        ProductsView.run("read", () -> {
            List<StoredProduct> thrown = service.thrown();
            if (thrown.isEmpty()) {
                list.add(new Span("There are none. What you delete stays here until you delete it for good."));
            }
            thrown.forEach(p -> list.add(row(p)));
        });
    }

    private Div row(StoredProduct p) {
        Span facts = new Span("deleted " + DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm").withZone(ZoneId.systemDefault()).format(p.getModification().toInstant()));
        facts.addClassName("deck-facts");
        Div what = new Div(new Span(p.getName()), facts);
        what.addClassNames("finder-card", "trash-deck");
        Button restore = new Button("Restore", VaadinIcon.ROTATE_LEFT.create(), e -> ProductsView.run("brought back", () -> {
            service.trash(p.getUuid(), false);
            restored.run();
            load();
            Notification.show(p.getName() + " is there again.");
        }));
        Button remove = new Button("Delete for good", VaadinIcon.TRASH.create(), e -> {
            ConfirmDialog d = new ConfirmDialog("Delete " + p.getName() + " for good?", "This can't be undone.", "Delete for good", x -> ProductsView.run("deleted", () -> {
                service.remove(p.getUuid());
                load();
            }));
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
