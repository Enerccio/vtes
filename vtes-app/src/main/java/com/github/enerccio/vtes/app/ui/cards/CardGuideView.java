package com.github.enerccio.vtes.app.ui.cards;

import com.github.enerccio.vtes.app.cards.CardGuide;
import com.github.enerccio.vtes.app.cards.CustomCardService;
import com.github.enerccio.vtes.app.cards.CustomCardService.Own;
import com.github.enerccio.vtes.app.cards.Look;
import com.github.enerccio.vtes.app.ui.SafeMarkdown;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Pre;
import com.vaadin.flow.component.icon.VaadinIcon;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;

/** "How cards are written": the language for people who design cards; each example can be made a card of one's own ({@link CardGuide}). */
@Configurable(preConstruction = true)
public class CardGuideView extends Div {

    @Autowired
    private CustomCardService service;

    public CardGuideView() {
        addClassName("card-guide");
        for (CardGuide.Part p : CardGuide.parts()) {
            add(p.script() ? example(p.text()) : new SafeMarkdown(p.text()));
        }
    }

    private Div example(String script) {
        Pre text = new Pre(script);
        text.addClassName("card-script");
        Button make = new Button("Make a card of it", VaadinIcon.PLUS.create(), e -> CardEditView.run("made", () -> {
            Own made = service.read(script, Look.DEFAULT);
            getUI().ifPresent(ui -> ui.navigate("cards/" + made.card().getUuid()));
        }));
        make.addThemeVariants(ButtonVariant.TERTIARY, ButtonVariant.SMALL);
        make.setTooltipText("A new card of yours that begins as this one, not published yet");
        Div d = new Div(text, make);
        d.addClassName("guide-example");
        return d;
    }
}
