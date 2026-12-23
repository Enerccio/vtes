package com.github.enerccio.vtes.app.ui.decks;

import com.github.enerccio.vtes.engine.CardRegistry;
import com.github.enerccio.vtes.engine.Deck;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.tabs.Tab;
import com.vaadin.flow.component.tabs.TabSheet;
import com.vaadin.flow.component.tabs.TabSheetVariant;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.function.BiConsumer;

/**
 * The tabs beside a deck. A tab that is about the deck is told of it when it is in front, so the deck can change on every click
 * without work for the tabs behind.
 */
class DeckTabs extends TabSheet {

    private final Map<Tab, BiConsumer<Deck, CardRegistry>> about = new HashMap<>();
    /** The tabs that were shown the deck as it is now. */
    private final Set<Tab> told = new HashSet<>();
    private Deck deck;
    private CardRegistry registry;

    DeckTabs() {
        addClassName("deck-tabs");
        addThemeVariants(TabSheetVariant.TABS_SMALL, TabSheetVariant.NO_PADDING);
        setSizeFull();
        addSelectedChangeListener(e -> tell());
    }

    /** @param show given the deck when the tab is in front and the deck has changed; null for a tab that isn't about the deck */
    Tab add(String name, Component content, BiConsumer<Deck, CardRegistry> show) {
        Tab tab = new Tab(name);
        if (show != null) {
            about.put(tab, show);
        }
        return add(tab, content);
    }

    /** The deck as it is now. */
    void show(Deck deck, CardRegistry registry) {
        this.deck = deck;
        this.registry = registry;
        told.clear();
        tell();
    }

    private void tell() {
        Tab tab = getSelectedTab();
        if (deck != null && about.containsKey(tab) && told.add(tab)) {
            about.get(tab).accept(deck, registry);
        }
    }
}
