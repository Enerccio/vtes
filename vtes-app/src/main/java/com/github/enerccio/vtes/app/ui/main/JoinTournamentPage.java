package com.github.enerccio.vtes.app.ui.main;

import com.github.enerccio.vtes.app.ui.tournaments.JoinTournamentView;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.router.BeforeEnterEvent;
import com.vaadin.flow.router.BeforeEnterObserver;
import com.vaadin.flow.router.Route;
import org.springframework.beans.factory.annotation.Configurable;

/** {@code /tournaments/join/<token>}: the link to a tournament of several people, for logged-in users. */
@Route("tournaments/join/:token")
@Configurable(preConstruction = true)
public class JoinTournamentPage extends VtesPage implements BeforeEnterObserver {

    private JoinTournamentView view;
    private String asked;

    @Override
    protected Component content() {
        view = new JoinTournamentView();
        if (asked != null) {
            view.show(asked);
        }
        return view;
    }

    @Override
    public void beforeEnter(BeforeEnterEvent event) {
        asked = event.getRouteParameters().get("token").orElse(null);
        if (view != null && asked != null) {
            view.show(asked);
        }
    }
}
