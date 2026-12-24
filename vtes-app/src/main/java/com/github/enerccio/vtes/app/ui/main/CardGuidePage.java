package com.github.enerccio.vtes.app.ui.main;

import com.github.enerccio.vtes.app.ui.cards.CardGuideView;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.router.Route;
import org.springframework.beans.factory.annotation.Configurable;

/** {@code /card-guide}: how cards are written, for people who design them. */
@Route("card-guide")
@Configurable(preConstruction = true)
public class CardGuidePage extends VtesPage {

    @Override
    protected Component content() {
        return new CardGuideView();
    }
}
