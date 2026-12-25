package com.github.enerccio.vtes.app.ui.main;

import com.github.enerccio.vtes.app.ui.tournaments.TournamentsView;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.router.Route;
import org.springframework.beans.factory.annotation.Configurable;

/** {@code /tournaments}: the user's tournaments and those others share. */
@Route("tournaments")
@Configurable(preConstruction = true)
public class TournamentsPage extends VtesPage {

    @Override
    protected Component content() {
        return new TournamentsView();
    }
}
