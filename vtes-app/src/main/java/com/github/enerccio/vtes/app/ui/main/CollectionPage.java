package com.github.enerccio.vtes.app.ui.main;

import com.github.enerccio.vtes.app.ui.decks.CollectionView;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.router.Route;
import org.springframework.beans.factory.annotation.Configurable;

/** {@code /collection}: the cards the user owns. */
@Route("collection")
@Configurable(preConstruction = true)
public class CollectionPage extends VtesPage {

    @Override
    protected Component content() {
        return new CollectionView();
    }
}
