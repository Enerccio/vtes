package com.github.enerccio.vtes.app.ui;

import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.icon.VaadinIcon;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * The parts of a page that stand around its main part on a wide window, and on a small one open over it, one at a time, with buttons that
 * only a small window has. Everything is always there: the page is marked with the panel that is open, and the style sheet
 * (shared-styles.css, "compact pages") decides what that means, so turning a phone loses nothing.
 */
public final class Panels {

    private record Panel(Button button, Runnable shown) {
    }

    private final Component page;
    private final Map<String, Panel> panels = new LinkedHashMap<>();
    private String open;

    /** @param page what the panels are on */
    public Panels(Component page) {
        this.page = page;
        page.addClassName("compact-page");
    }

    /**
     * The button that opens a panel, and closes it again.
     *
     * @param name  as the style sheet knows it
     * @param shown run when it has opened
     */
    public Button button(String name, String text, VaadinIcon icon, Runnable shown) {
        Button b = small(new Button(text, icon.create(), e -> {
            if (name.equals(open)) {
                close();
            } else {
                open(name);
            }
        }));
        b.getElement().setAttribute("aria-expanded", "false");
        panels.put(name, new Panel(b, shown));
        return b;
    }

    /** Marks something as being there on a small window only. */
    public static <C extends Component> C small(C part) {
        part.addClassName("compact-only");
        return part;
    }

    public void open(String name) {
        mark(name);
        panels.get(name).shown().run();
    }

    /** The main part alone. */
    public void close() {
        mark(null);
    }

    private void mark(String name) {
        open = name;
        if (name == null) {
            page.getElement().removeAttribute("panel-open");
        } else {
            page.getElement().setAttribute("panel-open", name);
        }
        panels.forEach((n, p) -> {
            boolean on = n.equals(name);
            p.button().getElement().setAttribute("aria-expanded", String.valueOf(on));
            p.button().getElement().getThemeList().set(ButtonVariant.PRIMARY.getVariantName(), on);
        });
    }
}
