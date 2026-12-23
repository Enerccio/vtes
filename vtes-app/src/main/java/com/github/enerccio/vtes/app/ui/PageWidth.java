package com.github.enerccio.vtes.app.ui;

import com.vaadin.flow.component.Component;
import com.vaadin.flow.shared.Registration;

import java.util.function.IntConsumer;

/** Tells a component how wide the window is, for what style sheets can't do (which columns a grid has). */
public final class PageWidth {

    /** Up to this many pixels a page is a phone's; the style sheet (shared-styles.css) has the same number. */
    public static final int PHONE = 640;

    private PageWidth() {
    }

    /** @param width given the width when the component is shown and whenever the window changes */
    public static void follow(Component component, IntConsumer width) {
        component.addAttachListener(e -> {
            component.getElement().executeJs("return window.innerWidth").then(Integer.class, width::accept);
            Registration r = e.getUI().getPage().addBrowserWindowResizeListener(x -> width.accept(x.getWidth()));
            component.addDetachListener(d -> {
                r.remove();
                d.unregisterListener();
            });
        });
    }
}
