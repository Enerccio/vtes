package com.github.enerccio.vtes.app.ui.main;

import com.github.enerccio.vtes.app.ui.strategy.StrategyView;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.router.Route;
import org.springframework.beans.factory.annotation.Configurable;

/** {@code /strategy}: the strategies the models play the decks by, worked out, read and changed. */
@Route("strategy")
@Configurable(preConstruction = true)
public class StrategyPage extends VtesPage {

    @Override
    protected Component content() {
        return new StrategyView();
    }
}
