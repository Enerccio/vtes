package com.github.enerccio.vtes.app.ui.main;

import com.github.enerccio.vtes.app.ui.decks.NewDraftView;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.router.BeforeEnterEvent;
import com.vaadin.flow.router.BeforeEnterObserver;
import com.vaadin.flow.router.Route;
import org.springframework.beans.factory.annotation.Configurable;

/** {@code /drafts/new}: begins a draft; {@code ?product=<id>} has one chosen. */
@Route("drafts/new")
@Configurable(preConstruction = true)
public class NewDraftPage extends VtesPage implements BeforeEnterObserver {

    private String product;
    private NewDraftView view;

    @Override
    protected Component content() {
        view = new NewDraftView();
        view.choose(product);
        return view;
    }

    @Override
    public void beforeEnter(BeforeEnterEvent event) {
        product = event.getLocation().getQueryParameters().getSingleParameter("product").orElse(null);
        if (view != null) {
            view.choose(product);
        }
    }
}
