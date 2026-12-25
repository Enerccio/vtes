package com.github.enerccio.vtes.app.ui.main;

import com.github.enerccio.vtes.app.ui.tournaments.TournamentView;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.router.BeforeEnterEvent;
import com.vaadin.flow.router.BeforeEnterObserver;
import com.vaadin.flow.router.Route;
import org.springframework.beans.factory.annotation.Configurable;

/** {@code /tournaments/<uuid>}: a tournament, its standings, rounds and games. */
@Route("tournaments/:tournament")
@Configurable(preConstruction = true)
public class TournamentPage extends VtesPage implements BeforeEnterObserver {

    private TournamentView view;
    private String id;

    @Override
    protected Component content() {
        view = new TournamentView();
        if (id != null) {
            view.show(id);
        }
        return view;
    }

    @Override
    public void beforeEnter(BeforeEnterEvent event) {
        id = event.getRouteParameters().get("tournament").orElse(null);
        if (view != null && id != null) {
            view.show(id);
        }
    }
}
