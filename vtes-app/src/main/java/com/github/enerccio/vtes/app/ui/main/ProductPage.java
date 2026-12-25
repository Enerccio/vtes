package com.github.enerccio.vtes.app.ui.main;

import com.github.enerccio.vtes.app.ui.decks.ProductView;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.router.BeforeEnterEvent;
import com.vaadin.flow.router.BeforeEnterObserver;
import com.vaadin.flow.router.Route;
import org.springframework.beans.factory.annotation.Configurable;

import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;

/** {@code /products/<id>}: a cube, or boosters ({@link com.github.enerccio.vtes.app.products.Products} says what its id is). */
@Route("products/:product")
@Configurable(preConstruction = true)
public class ProductPage extends VtesPage implements BeforeEnterObserver {

    private ProductView view;
    private String id;

    @Override
    protected Component content() {
        view = new ProductView();
        if (id != null) {
            view.show(id);
        }
        return view;
    }

    @Override
    public void beforeEnter(BeforeEnterEvent event) {
        id = event.getRouteParameters().get("product").map(s -> s.contains("%") ? URLDecoder.decode(s, StandardCharsets.UTF_8) : s).orElse(null);
        if (view != null && id != null) {
            view.show(id);
        }
    }
}
