package com.github.enerccio.vtes.app.ui.cards;

import com.github.enerccio.vtes.app.cards.CardTries;
import com.github.enerccio.vtes.app.cards.CustomCardService;
import com.github.enerccio.vtes.app.cards.CustomCardService.Own;
import com.github.enerccio.vtes.dsl.ir.Ir;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.textfield.TextField;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;

import java.util.List;
import java.util.function.IntConsumer;

/** Publishes the draft: what is in the way, or the result of a test and a label for the version. A card the test finds fault with can be published all the same. */
@Configurable(preConstruction = true)
class PublishDialog extends Dialog {

    @Autowired
    private CustomCardService service;

    @Autowired
    private CardTries tries;

    PublishDialog(String uuid, Own own, IntConsumer published) {
        setHeaderTitle("Publish " + own.card().getName());
        setWidth("min(40em, 95vw)");
        Button close = new Button("Cancel", e -> close());
        getFooter().add(close);
        CardEditView.run("published", () -> {
            List<String> obstacles = service.obstacles(uuid);
            if (!obstacles.isEmpty()) {
                add(new Span("The card can't be published yet:"));
                obstacles.forEach(o -> {
                    Div d = new Div(o);
                    d.addClassName("try-missing");
                    add(d);
                });
                close.setText("Close");
                return;
            }
            if (!own.changed() && !own.renumbered()) {
                add(new Span("Nothing has changed since version " + own.published().getNumber() + "."));
                close.setText("Close");
                return;
            }
            Ir.CardProgram card = tries.draft(uuid);
            TextField label = new TextField("What is new in it (you need not say)");
            label.setWidthFull();
            label.setMaxLength(255);
            Button publish = new Button("Publish", e -> CardEditView.run("published", () -> {
                int version = service.publish(uuid, label.getValue()).getNumber();
                close();
                published.accept(version);
            }));
            publish.addThemeVariants(ButtonVariant.PRIMARY);
            publish.setEnabled(false);
            Div result = new Div(new Span("Testing the card\u2026"));
            result.addClassName("try-result");
            add(new Div(own.card().isShared() ? "This becomes the version everybody sees." : "This becomes the version that is used. Only you see it, unless you share the card."), label, result);
            getFooter().add(publish);
            TryPanel.inBackground(tries, card, UI.getCurrent(), r -> {
                result.removeAll();
                publish.setEnabled(true);
                if (r == null) {
                    result.add(new Span("The card could not be tested."));
                } else {
                    TryPanel.fill(result, r, card.traits().crypt());
                }
                if (r == null || !r.passed()) {
                    publish.setText("Publish anyway");
                }
            });
        });
    }
}
