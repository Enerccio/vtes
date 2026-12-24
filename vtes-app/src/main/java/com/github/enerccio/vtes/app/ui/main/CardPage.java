package com.github.enerccio.vtes.app.ui.main;

import com.github.enerccio.vtes.app.ui.cards.CardEditView;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.router.BeforeEnterEvent;
import com.vaadin.flow.router.BeforeEnterObserver;
import com.vaadin.flow.router.Route;
import org.springframework.beans.factory.annotation.Configurable;

/** {@code /cards/<uuid>}: one custom card, to be written by its designer or looked at by others. */
@Route("cards/:card")
@Configurable(preConstruction = true)
public class CardPage extends VtesPage implements BeforeEnterObserver {

    private CardEditView view;
    private String id;

    @Override
    protected Component content() {
        view = new CardEditView();
        if (id != null) {
            view.show(id);
        }
        return view;
    }

    @Override
    public void beforeEnter(BeforeEnterEvent event) {
        id = event.getRouteParameters().get("card").orElse(null);
        if (view != null && id != null) {
            view.show(id);
        }
    }
}
