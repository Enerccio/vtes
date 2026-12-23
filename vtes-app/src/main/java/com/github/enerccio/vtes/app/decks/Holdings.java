package com.github.enerccio.vtes.app.decks;

import java.util.Map;
import java.util.TreeMap;

/**
 * The cards a deck can be built from.
 *
 * @param owned     every card of the collection
 * @param elsewhere the copies that are in other decks, which are built
 */
public record Holdings(Cards owned, Cards elsewhere) {

    public static final Holdings NONE = new Holdings(Cards.NONE, Cards.NONE);

    /** Whether there is a collection: without one nothing is said about it. */
    public boolean kept() {
        return owned.size() > 0;
    }

    /** How many copies are free for the deck. */
    public int free(int card) {
        return Math.max(0, owned.count(card) - elsewhere.count(card));
    }

    /** The cards of a deck there are too few copies of, with how many are missing. */
    public Map<Integer, Integer> missing(Cards deck) {
        Map<Integer, Integer> out = new TreeMap<>();
        deck.all().forEach((card, n) -> {
            if (n > free(card)) {
                out.put(card, n - free(card));
            }
        });
        return out;
    }
}
