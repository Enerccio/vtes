package com.github.enerccio.vtes.app.ui.main;

import com.github.enerccio.vtes.app.ui.decks.DraftView;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.router.BeforeEnterEvent;
import com.vaadin.flow.router.BeforeEnterObserver;
import com.vaadin.flow.router.Route;
import org.springframework.beans.factory.annotation.Configurable;

/** {@code /drafts/<uuid>}: a draft of the user, its deck and games. */
@Route("drafts/:draft")
@Configurable(preConstruction = true)
public class DraftPage extends VtesPage implements BeforeEnterObserver {

    private DraftView view;
    private String id;

    @Override
    protected Component content() {
        view = new DraftView();
        if (id != null) {
            view.show(id);
        }
        return view;
    }

    @Override
    public void beforeEnter(BeforeEnterEvent event) {
        id = event.getRouteParameters().get("draft").orElse(null);
        if (view != null && id != null) {
            view.show(id);
        }
    }
}
