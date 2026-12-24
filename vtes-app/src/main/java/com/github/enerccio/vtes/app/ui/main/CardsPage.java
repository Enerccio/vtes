package com.github.enerccio.vtes.app.ui.main;

import com.github.enerccio.vtes.app.ui.cards.CardsView;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.router.Route;
import org.springframework.beans.factory.annotation.Configurable;

/** {@code /cards}: the card designer, the cards the users made. The cards one owns are {@link CollectionPage}. */
@Route("cards")
@Configurable(preConstruction = true)
public class CardsPage extends VtesPage {

    @Override
    protected Component content() {
        return new CardsView();
    }
}
