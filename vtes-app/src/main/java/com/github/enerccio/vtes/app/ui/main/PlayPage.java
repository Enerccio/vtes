package com.github.enerccio.vtes.app.ui.main;

import com.github.enerccio.vtes.app.ui.replay.ReplayView;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.router.Route;
import org.springframework.beans.factory.annotation.Configurable;

/** {@code /play}: a bot game, replayed step by step on the table. */
@Route("play")
@Configurable(preConstruction = true)
public class PlayPage extends VtesPage {

    @Override
    protected Component content() {
        return new ReplayView();
    }
}
