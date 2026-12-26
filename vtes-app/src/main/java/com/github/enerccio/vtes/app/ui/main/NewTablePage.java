package com.github.enerccio.vtes.app.ui.main;

import com.github.enerccio.vtes.app.ui.play.NewTableView;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.router.Route;
import org.springframework.beans.factory.annotation.Configurable;

/** {@code /tables/new}: a table for a game with other people is set up. */
@Route("tables/new")
@Configurable(preConstruction = true)
public class NewTablePage extends VtesPage {

    @Override
    protected Component content() {
        return new NewTableView();
    }
}
