package com.github.enerccio.vtes.app.ui.main;

import com.github.enerccio.vtes.app.ui.cards.CardImportView;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.router.Route;
import org.springframework.beans.factory.annotation.Configurable;

/** {@code /card-import}: brings cards and sets into the card designer from a file. */
@Route("card-import")
@Configurable(preConstruction = true)
public class CardImportPage extends VtesPage {

    @Override
    protected Component content() {
        return new CardImportView();
    }
}
