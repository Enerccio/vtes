package com.github.enerccio.vtes.app.ui.main;

import com.github.enerccio.vtes.app.ui.play.PlayView;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.router.BeforeEnterEvent;
import com.vaadin.flow.router.BeforeEnterObserver;
import com.vaadin.flow.router.Route;
import org.springframework.beans.factory.annotation.Configurable;

/**
 * {@code /play}: a game against bots, one seat played by the person at the table; {@code /play?resume=<id>} carries on
 * that saved game. The content may be made before the navigation is entered (a session already logged in) or after (the
 * login), so the saved game goes to whichever comes second.
 */
@Route("play")
@Configurable(preConstruction = true)
public class PlayPage extends VtesPage implements BeforeEnterObserver {

    private PlayView view;
    private String resume;
    private String deck;
    private String card;
    private String tournament;

    @Override
    protected Component content() {
        view = new PlayView();
        begin();
        return view;
    }

    @Override
    public void beforeEnter(BeforeEnterEvent event) {
        var asked = event.getLocation().getQueryParameters();
        resume = asked.getSingleParameter("resume").orElse(null);
        deck = asked.getSingleParameter("deck").orElse(null);
        card = asked.getSingleParameter("card").orElse(null);
        tournament = asked.getSingleParameter("tournament").orElse(null);
        if (view != null) {
            begin();
        }
    }

    /** What the address asks for, once. */
    private void begin() {
        if (card != null) {
            view.tryCard(card);
        } else if (tournament != null) {
            view.tournament(tournament);
        } else if (resume != null) {
            view.resume(resume);
        } else if (deck != null) {
            view.choose(deck);
        }
        card = resume = deck = tournament = null;
    }
}
