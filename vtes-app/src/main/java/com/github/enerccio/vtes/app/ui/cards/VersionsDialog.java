package com.github.enerccio.vtes.app.ui.cards;

import com.github.enerccio.vtes.app.cards.CustomCardService;
import com.github.enerccio.vtes.app.cards.CustomCardVersion;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.details.Details;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Pre;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.notification.Notification;
import com.vaadin.flow.component.textfield.TextField;

import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;

/** The published versions of a card: their labels, their scripts, and a way back to each. */
class VersionsDialog extends Dialog {

    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm").withZone(ZoneId.systemDefault());

    VersionsDialog(CustomCardService service, String uuid, Runnable restored) {
        setHeaderTitle("Versions");
        setWidth("min(48em, 95vw)");
        getFooter().add(new Button("Close", e -> close()));
        CardEditView.run("shown", () -> {
            List<CustomCardVersion> all = service.versions(uuid);
            if (all.isEmpty()) {
                add(new Span("There are none yet. Publish makes the card as it is now version 1; you can then change it without changing what is used."));
            }
            for (CustomCardVersion v : all) {
                Div row = new Div();
                row.addClassName("version-row");
                TextField label = new TextField();
                label.setAriaLabel("Label of version " + v.getNumber());
                label.setPlaceholder("no label");
                label.setMaxLength(255);
                label.setValue(v.getLabel() == null ? "" : v.getLabel());
                label.addValueChangeListener(e -> CardEditView.run("labelled", () -> service.label(uuid, v.getNumber(), e.getValue())));
                Button back = new Button("Go back to it", e -> CardEditView.run("brought back", () -> {
                    service.restore(uuid, v.getNumber());
                    close();
                    restored.run();
                    Notification.show("The card is as in version " + v.getNumber() + " again. Publish it to use it so.");
                }));
                back.addThemeVariants(ButtonVariant.TERTIARY);
                back.setTooltipText("What you have written since is replaced by this version");
                Pre script = new Pre(v.getScript());
                script.addClassName("card-script");
                Details d = new Details("Script", script);
                d.addClassName("version-script");
                row.add(new Span("Version " + v.getNumber() + ": " + v.getName() + ", " + DATE.format(v.getCreation().toInstant())), label, back, d);
                add(row);
            }
        });
    }
}
