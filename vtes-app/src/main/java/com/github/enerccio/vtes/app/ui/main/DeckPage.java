package com.github.enerccio.vtes.app.ui.main;

import com.github.enerccio.llm.commons.ui.navigation.PageHistory;
import com.github.enerccio.vtes.app.ui.decks.DeckView;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.router.BeforeEnterEvent;
import com.vaadin.flow.router.BeforeEnterObserver;
import com.vaadin.flow.router.Route;
import org.springframework.beans.factory.annotation.Configurable;

import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

/** {@code /decks/<id>}: one deck ({@link com.github.enerccio.vtes.app.decks.DeckShelf} says what its id is). */
@Route("decks/:deck")
@Configurable(preConstruction = true)
public class DeckPage extends VtesPage implements BeforeEnterObserver {

    private DeckView view;
    private String id;
    private Map<String, String> place = Map.of();

    @Override
    protected Component content() {
        view = new DeckView();
        if (id != null) {
            view.show(id, place);
        }
        return view;
    }

    @Override
    public void beforeEnter(BeforeEnterEvent event) {
        id = event.getRouteParameters().get("deck").map(DeckPage::decoded).orElse(null);
        place = new HashMap<>();
        event.getLocation().getQueryParameters().getParameters().forEach((k, v) -> place.put(k, v.isEmpty() ? "" : v.getFirst()));
        if (view != null && id != null) {
            view.show(id, place);
            PageHistory.of(event.getUI()).start(view, view); // another deck has another address
        }
    }

    /** The router hands the parameter on as it stands in the address or decoded, by the way the page was reached. */
    private static String decoded(String s) {
        try {
            return s.contains("%") ? URLDecoder.decode(s.replace("+", "%2B"), StandardCharsets.UTF_8) : s;
        } catch (IllegalArgumentException e) {
            return s;
        }
    }
}
