package com.github.enerccio.vtes.app.ui.main;

import com.github.enerccio.vtes.app.ui.tournaments.NewTournamentView;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.router.Route;
import org.springframework.beans.factory.annotation.Configurable;

/** {@code /tournaments/new}: who takes part in a tournament, and with which decks. */
@Route("tournaments/new")
@Configurable(preConstruction = true)
public class NewTournamentPage extends VtesPage {

    @Override
    protected Component content() {
        return new NewTournamentView();
    }
}
