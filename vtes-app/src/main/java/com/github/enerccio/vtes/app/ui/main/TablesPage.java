package com.github.enerccio.vtes.app.ui.main;

import com.github.enerccio.vtes.app.ui.play.TablesView;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.router.Route;
import org.springframework.beans.factory.annotation.Configurable;

/** {@code /tables}: the tables at which the user plays with other people. */
@Route("tables")
@Configurable(preConstruction = true)
public class TablesPage extends VtesPage {

    @Override
    protected Component content() {
        return new TablesView();
    }
}
