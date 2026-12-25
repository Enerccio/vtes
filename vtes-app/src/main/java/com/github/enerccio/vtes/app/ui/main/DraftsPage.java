package com.github.enerccio.vtes.app.ui.main;

import com.github.enerccio.vtes.app.ui.decks.DraftsView;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.router.Route;
import org.springframework.beans.factory.annotation.Configurable;

/** {@code /drafts}: the user's drafts. */
@Route("drafts")
@Configurable(preConstruction = true)
public class DraftsPage extends VtesPage {

    @Override
    protected Component content() {
        return new DraftsView();
    }
}
