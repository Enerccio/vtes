package com.github.enerccio.vtes.app.ui.main;

import com.github.enerccio.vtes.app.ui.decks.JoinDraftView;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.router.BeforeEnterEvent;
import com.vaadin.flow.router.BeforeEnterObserver;
import com.vaadin.flow.router.Route;
import org.springframework.beans.factory.annotation.Configurable;

/** {@code /drafts/join/<token>}: the link to a draft of several people, for logged-in users. */
@Route("drafts/join/:token")
@Configurable(preConstruction = true)
public class JoinDraftPage extends VtesPage implements BeforeEnterObserver {

    private JoinDraftView view;
    private String token;

    @Override
    protected Component content() {
        view = new JoinDraftView();
        if (token != null) {
            view.show(token);
        }
        return view;
    }

    @Override
    public void beforeEnter(BeforeEnterEvent event) {
        token = event.getRouteParameters().get("token").orElse(null);
        if (view != null && token != null) {
            view.show(token);
        }
    }
}
