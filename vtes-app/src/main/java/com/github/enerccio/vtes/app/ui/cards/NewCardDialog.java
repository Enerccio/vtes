package com.github.enerccio.vtes.app.ui.cards;

import com.github.enerccio.vtes.app.cards.CustomCardService;
import com.github.enerccio.vtes.app.cards.Skeleton;
import com.vaadin.flow.component.Key;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.radiobutton.RadioButtonGroup;
import com.vaadin.flow.component.textfield.TextField;
import com.vaadin.flow.data.renderer.ComponentRenderer;

/** A new card: its name, and the small working card it begins as. */
class NewCardDialog extends Dialog {

    NewCardDialog(CustomCardService service) {
        setHeaderTitle("New card");
        setWidth("min(40em, 95vw)");
        TextField name = new TextField("Name");
        name.setMaxLength(60);
        name.setWidthFull();
        name.focus();
        RadioButtonGroup<Skeleton> as = new RadioButtonGroup<>("What it begins as");
        as.setItems(Skeleton.values());
        as.setValue(Skeleton.ACTION);
        as.addClassName("skeletons");
        as.setHelperText("Each of these works already: change its text, its numbers and its effect into your own.");
        as.setRenderer(new ComponentRenderer<>(k -> {
            Span about = new Span(k.about());
            about.addClassName("deck-facts");
            Div d = new Div(new Span(k.title()), about);
            d.addClassName("finder-card");
            return d;
        }));
        Button create = new Button("Create", e -> CardEditView.run("made", () -> {
            if (name.isEmpty()) {
                name.setInvalid(true);
                name.setErrorMessage("Give it a name; you can change it later");
                name.focus();
                return;
            }
            String uuid = service.create(name.getValue(), as.getValue()).card().getUuid();
            close();
            getUI().ifPresent(ui -> ui.navigate("cards/" + uuid));
        }));
        create.addThemeVariants(ButtonVariant.PRIMARY);
        once(create);
        create.addClickShortcut(Key.ENTER).listenOn(name);
        add(name, as);
        getFooter().add(new Button("Cancel", e -> close()), create);
    }

    /** A double click makes one card: the button is off while the first click is worked on. */
    static void once(Button b) {
        b.setDisableOnClick(true);
        b.addClickListener(e -> b.setEnabled(true));
    }
}
