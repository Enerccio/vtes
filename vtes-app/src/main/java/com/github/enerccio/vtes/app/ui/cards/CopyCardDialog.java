package com.github.enerccio.vtes.app.ui.cards;

import com.github.enerccio.vtes.app.cards.CustomCardImages;
import com.github.enerccio.vtes.dsl.ir.Ir;
import com.github.enerccio.vtes.engine.CardNames;
import com.github.enerccio.vtes.engine.CardRegistry;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.combobox.ComboBox;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Image;

import java.util.Comparator;

/** Makes a card that begins as a copy of an official one: its traits, its text and its script. */
class CopyCardDialog extends Dialog {

    CopyCardDialog(CustomCardImages images, CardRegistry registry) {
        setHeaderTitle("Copy an official card");
        setWidth("min(30em, 95vw)");
        ComboBox<Ir.CardProgram> card = new ComboBox<>("Card");
        card.setItems((p, typed) -> typed.isBlank() || CardNames.key(p.name()).contains(CardNames.key(typed)),
                registry.cards().stream().filter(p -> !CardRegistry.custom(p.id())).sorted(Comparator.comparing(Ir.CardProgram::name, String.CASE_INSENSITIVE_ORDER)).toList());
        card.setItemLabelGenerator(CopyCardDialog::label);
        card.setPlaceholder("Type a part of its name");
        card.setWidthFull();
        card.focus();
        Div picture = new Div();
        picture.addClassName("copy-picture");
        Button copy = new Button("Copy", e -> CardEditView.run("copied", () -> {
            String uuid = images.copy(card.getValue().id()).card().getUuid();
            close();
            getUI().ifPresent(ui -> ui.navigate("cards/" + uuid));
        }));
        copy.addThemeVariants(ButtonVariant.PRIMARY);
        NewCardDialog.once(copy);
        copy.setEnabled(false);
        card.addValueChangeListener(e -> {
            picture.removeAll();
            copy.setEnabled(e.getValue() != null);
            if (e.getValue() != null) {
                Image i = new Image("card-image/" + e.getValue().id() + ".jpg", e.getValue().traits().text());
                i.addClassName("card-image");
                picture.add(i);
            }
        });
        Div what = new Div("Its text and script are copied, not its picture: that belongs to its artist. The copy is a card of its own, with another name.");
        what.addClassName("deck-facts");
        add(card, what, picture);
        getFooter().add(new Button("Cancel", e -> close()), copy);
    }

    private static String label(Ir.CardProgram p) {
        return p.name() + (p.traits().advanced() ? " (ADV)" : "") + (p.traits().group() == null ? "" : " (group " + p.traits().group() + ")");
    }
}
