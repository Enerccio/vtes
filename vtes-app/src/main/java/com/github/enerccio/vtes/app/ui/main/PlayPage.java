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

    @Override
    protected Component content() {
        view = new PlayView();
        if (resume != null) {
            view.resume(resume);
            resume = null;
        }
        return view;
    }

    @Override
    public void beforeEnter(BeforeEnterEvent event) {
        String id = event.getLocation().getQueryParameters().getSingleParameter("resume").orElse(null);
        if (id == null) {
            return;
        }
        if (view != null) {
            view.resume(id);
        } else {
            resume = id;
        }
    }
}
