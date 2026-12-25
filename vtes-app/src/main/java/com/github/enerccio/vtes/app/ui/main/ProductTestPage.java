package com.github.enerccio.vtes.app.ui.main;

import com.github.enerccio.vtes.app.ui.decks.ProductTestView;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.router.BeforeEnterEvent;
import com.vaadin.flow.router.BeforeEnterObserver;
import com.vaadin.flow.router.Route;
import org.springframework.beans.factory.annotation.Configurable;

/** {@code /product-tests/<uuid>}: a test of a cube or of boosters by bots, and its report. */
@Route("product-tests/:test")
@Configurable(preConstruction = true)
public class ProductTestPage extends VtesPage implements BeforeEnterObserver {

    private ProductTestView view;
    private String id;

    @Override
    protected Component content() {
        view = new ProductTestView();
        if (id != null) {
            view.show(id);
        }
        return view;
    }

    @Override
    public void beforeEnter(BeforeEnterEvent event) {
        id = event.getRouteParameters().get("test").orElse(null);
        if (view != null && id != null) {
            view.show(id);
        }
    }
}
