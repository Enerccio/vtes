package com.github.enerccio.vtes.app.ui.main;

import com.github.enerccio.vtes.app.ui.play.TableView;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.router.BeforeEnterEvent;
import com.vaadin.flow.router.BeforeEnterObserver;
import com.vaadin.flow.router.Route;
import org.springframework.beans.factory.annotation.Configurable;

/** {@code /tables/join/<token>}: the link to a table of several people, for logged-in users. */
@Route("tables/join/:token")
@Configurable(preConstruction = true)
public class JoinTablePage extends VtesPage implements BeforeEnterObserver {

    private TableView view;
    private String asked;

    @Override
    protected Component content() {
        view = new TableView();
        if (asked != null) {
            view.invited(asked);
        }
        return view;
    }

    @Override
    public void beforeEnter(BeforeEnterEvent event) {
        asked = event.getRouteParameters().get("token").orElse(null);
        if (view != null && asked != null) {
            view.invited(asked);
        }
    }
}
