package com.github.enerccio.vtes.app.replay;

import com.github.enerccio.vtes.engine.CardRegistry;

import java.util.Map;
import java.util.TreeMap;

/**
 * The cards of a game: the official ones, and the custom ones its decks hold with their scripts, by number, which a saved game keeps.
 */
public record GameCards(CardRegistry registry, Map<Integer, String> scripts) {

    public GameCards {
        scripts = java.util.Collections.unmodifiableMap(new TreeMap<>(scripts));
    }

    public static GameCards official(CardRegistry registry) {
        return new GameCards(registry, Map.of());
    }
}
