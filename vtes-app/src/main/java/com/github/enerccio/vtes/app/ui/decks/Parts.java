package com.github.enerccio.vtes.app.ui.decks;

import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.tabs.Tab;
import com.vaadin.flow.component.tabs.Tabs;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * The parts of a page that stand side by side on a wide window and are tabs on a narrow one. All of them are always there; the style sheet
 * (shared-styles.css, "parts") hides this bar on a wide window and the parts behind on a narrow one.
 */
class Parts extends Tabs {

    enum Part {
        FIND, DECK, BESIDE
    }

    private final Component page;
    private final Map<Part, Tab> tabs = new LinkedHashMap<>();

    /** @param page what the parts are on */
    Parts(Component page) {
        this.page = page;
        page.addClassName("parts");
        addClassName("parts-bar");
        setWidthFull();
        addSelectedChangeListener(e -> tell());
    }

    /** @return the content, marked as the part */
    <C extends Component> C part(Part part, String name, C content) {
        Tab tab = new Tab(name);
        tabs.put(part, tab);
        content.addClassName("part-" + part.name().toLowerCase(java.util.Locale.ROOT));
        add(tab);
        tell();
        return content;
    }

    /** The part in front on a narrow window. */
    void show(Part part) {
        if (tabs.containsKey(part)) {
            setSelectedTab(tabs.get(part));
        }
    }

    Part shown() {
        return tabs.entrySet().stream().filter(t -> t.getValue() == getSelectedTab()).map(Map.Entry::getKey).findFirst().orElse(null);
    }

    private void tell() {
        if (shown() != null) {
            page.getElement().setAttribute("part-shown", shown().name().toLowerCase(java.util.Locale.ROOT));
        }
    }
}
