package com.github.enerccio.vtes.app.ui.main;

import com.github.enerccio.vtes.app.ui.decks.DecksView;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.router.Route;
import org.springframework.beans.factory.annotation.Configurable;

/** {@code /decks}: the decks there are. */
@Route("decks")
@Configurable(preConstruction = true)
public class DecksPage extends VtesPage {

    @Override
    protected Component content() {
        return new DecksView();
    }
}
