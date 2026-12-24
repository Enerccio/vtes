package com.github.enerccio.vtes.app.ui.main;

import com.github.enerccio.vtes.app.ui.cards.CardSetView;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.router.BeforeEnterEvent;
import com.vaadin.flow.router.BeforeEnterObserver;
import com.vaadin.flow.router.Route;
import org.springframework.beans.factory.annotation.Configurable;

/** {@code /card-sets/<uuid>}: a set of custom cards, to be put in order by its designer or looked at by others. */
@Route("card-sets/:set")
@Configurable(preConstruction = true)
public class CardSetPage extends VtesPage implements BeforeEnterObserver {

    private CardSetView view;
    private String id;

    @Override
    protected Component content() {
        view = new CardSetView();
        if (id != null) {
            view.show(id);
        }
        return view;
    }

    @Override
    public void beforeEnter(BeforeEnterEvent event) {
        id = event.getRouteParameters().get("set").orElse(null);
        if (view != null && id != null) {
            view.show(id);
        }
    }
}
