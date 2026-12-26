package com.github.enerccio.vtes.app.ui.main;

import com.github.enerccio.vtes.app.ui.play.TableView;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.router.BeforeEnterEvent;
import com.vaadin.flow.router.BeforeEnterObserver;
import com.vaadin.flow.router.Route;
import org.springframework.beans.factory.annotation.Configurable;

/** {@code /tables/<uuid>}: a table of several people, for who sits there. */
@Route("tables/:table")
@Configurable(preConstruction = true)
public class TablePage extends VtesPage implements BeforeEnterObserver {

    private TableView view;
    private String asked;

    @Override
    protected Component content() {
        view = new TableView();
        if (asked != null) {
            view.show(asked);
        }
        return view;
    }

    @Override
    public void beforeEnter(BeforeEnterEvent event) {
        asked = event.getRouteParameters().get("table").orElse(null);
        if (view != null && asked != null) {
            view.show(asked);
        }
    }
}
