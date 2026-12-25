package com.github.enerccio.vtes.app.ui.main;

import com.github.enerccio.vtes.app.ui.decks.ProductsView;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.router.Route;
import org.springframework.beans.factory.annotation.Configurable;

/** {@code /products}: the cubes and boosters one can draft. */
@Route("products")
@Configurable(preConstruction = true)
public class ProductsPage extends VtesPage {

    @Override
    protected Component content() {
        return new ProductsView();
    }
}
