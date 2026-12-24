package com.github.enerccio.vtes.app.ui.cards;

import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.HtmlContainer;
import com.vaadin.flow.component.Tag;
import com.vaadin.flow.component.dependency.JsModule;

/** A part of a page that is moved about and scrolls by itself; it is where it was when it is back on the screen ({@code vtes-part.js}). */
@Tag("vtes-part")
@JsModule("./vtes-part.js")
class Part extends HtmlContainer {

    Part(Component... content) {
        super(content);
        addClassName("card-part");
    }

    /** What its place is remembered under. */
    void keep(String key) {
        getElement().setProperty("keep", key);
    }

    /** The part that holds the component shows another thing now, with a place of its own. */
    static void turn(Component in, String page) {
        for (Component c = in; c != null; c = c.getParent().orElse(null)) {
            if (c instanceof Part p) {
                p.getElement().setProperty("page", page);
                return;
            }
        }
    }

    /** Whether the component is on the screen: a tab sheet disables what stands behind the tab in front. */
    static boolean shown(Component c) {
        return c.isAttached() && c.getElement().isEnabled();
    }
}
