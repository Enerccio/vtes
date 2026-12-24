package com.github.enerccio.vtes.app.ui.cards;

import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.HtmlContainer;
import com.vaadin.flow.component.Tag;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.dependency.JsModule;
import com.vaadin.flow.component.html.Div;

import java.util.Iterator;
import java.util.List;
import java.util.function.Function;

/** A list of any length in a {@link Part}: its first items, and more of them whenever one scrolls near its end. */
class LongList<T> extends Div {

    /** How many come at a time. */
    static final int STEP = 20;

    /** The end of the list, which the browser watches; the button is for who doesn't scroll. */
    @Tag("vtes-more")
    @JsModule("./vtes-part.js")
    private static final class More extends HtmlContainer {
    }

    private final Iterator<T> rest;
    private final Function<T, Component> row;
    private final More more = new More();

    LongList(List<T> items, Function<T, Component> row) {
        this.rest = items.iterator();
        this.row = row;
        addClassName("long-list");
        Button b = new Button("Show more", e -> more());
        b.addThemeVariants(ButtonVariant.TERTIARY, ButtonVariant.SMALL);
        more.add(b);
        more.getElement().addEventListener("more", e -> more());
        add(more);
        more();
    }

    /** The next items. */
    void more() {
        for (int i = 0; i < STEP && rest.hasNext(); i++) {
            addComponentAtIndex(getComponentCount() - 1, row.apply(rest.next()));
        }
        if (rest.hasNext()) {
            more.getElement().callJsFunction("again");
        } else {
            remove(more);
        }
    }
}
