package com.github.enerccio.vtes.app.ui.main;

import com.github.enerccio.vtes.app.ui.replay.ReplayView;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.router.BeforeEnterEvent;
import com.vaadin.flow.router.BeforeEnterObserver;
import com.vaadin.flow.router.Route;
import org.springframework.beans.factory.annotation.Configurable;

/**
 * {@code /replay}: a bot game, replayed step by step on the table; {@code ?card=<uuid>} is one with a custom card of the user's, {@code ?game=<id>}
 * a saved game.
 */
@Route("replay")
@Configurable(preConstruction = true)
public class ReplayPage extends VtesPage implements BeforeEnterObserver {

    private ReplayView view;
    private String card;
    private String game;

    @Override
    protected Component content() {
        view = new ReplayView();
        begin();
        return view;
    }

    @Override
    public void beforeEnter(BeforeEnterEvent event) {
        card = event.getLocation().getQueryParameters().getSingleParameter("card").orElse(null);
        game = event.getLocation().getQueryParameters().getSingleParameter("game").orElse(null);
        if (view != null) {
            begin();
        }
    }

    private void begin() {
        if (card != null) {
            view.tryCard(card);
            card = null;
        }
        if (game != null) {
            view.open(game);
            game = null;
        }
    }
}
