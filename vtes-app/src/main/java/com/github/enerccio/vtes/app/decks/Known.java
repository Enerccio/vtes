package com.github.enerccio.vtes.app.decks;

import com.github.enerccio.vtes.engine.CardRegistry;
import com.github.enerccio.vtes.engine.CardSets;

import java.util.Map;

/**
 * What a user knows of the cards of decks: those they can play, and why they can't play the other custom cards in them.
 *
 * @param lost the custom cards of the decks that are not in the registry, by number
 */
public record Known(CardRegistry registry, Map<Integer, Lost> lost) {

    /**
     * A custom card that can't be played.
     *
     * @param name what it is called, null when the user may not know
     * @param why  the reason, a sentence that names it as far as the user may know
     */
    public record Lost(String name, String why) {
    }

    /** The official cards alone. */
    public static Known official(CardRegistry registry) {
        return new Known(registry, Map.of());
    }

    /** What the user may call a card: its name, or a custom one's number. */
    public String name(int card) {
        return registry.find(card).map(p -> p.name() + (p.traits().advanced() ? " (ADV)" : "")).orElseGet(() -> {
            CardSets.Official o = CardSets.card(card);
            Lost l = lost.get(card);
            return o != null ? o.name() : l != null && l.name() != null ? l.name() : CardRegistry.custom(card) ? "custom card " + card : "card " + card;
        });
    }
}
