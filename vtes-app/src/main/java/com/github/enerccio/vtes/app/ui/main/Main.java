package com.github.enerccio.vtes.app.ui.main;

import com.github.enerccio.vtes.app.ui.home.HomeView;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.router.Route;
import org.springframework.beans.factory.annotation.Configurable;

/** The home page: what the app has, and the administration. */
@Route("/")
@Configurable(preConstruction = true)
public class Main extends VtesPage {

    @Override
    protected Component content() {
        return new HomeView();
    }
}
