package com.github.enerccio.vtes.app.ui.main;

import com.github.enerccio.vtes.app.ui.players.PlayersView;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.router.Route;
import org.springframework.beans.factory.annotation.Configurable;

/** {@code /computer-players}: the computer players with a name. */
@Route("computer-players")
@Configurable(preConstruction = true)
public class PlayersPage extends VtesPage {

    @Override
    protected Component content() {
        return new PlayersView();
    }
}
