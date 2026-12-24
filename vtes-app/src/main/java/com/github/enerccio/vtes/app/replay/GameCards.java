package com.github.enerccio.vtes.app.replay;

import com.github.enerccio.vtes.dsl.ir.Ir;
import com.github.enerccio.vtes.engine.CardRegistry;
import com.github.enerccio.vtes.engine.Deck;

import java.util.List;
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

    /** The same cards in a game with draft effects (docs/draft.md), or without. */
    public GameCards withDraft(boolean draft) {
        return draft == registry.draftEffects() ? this : draft ? new GameCards(registry.withDraft(), scripts) : this;
    }

    /** The draft effects of the decks' cards, by number, for a game that has them; empty for one that doesn't. */
    public static Map<Integer, String> draftTexts(CardRegistry registry, List<Deck> decks) {
        Map<Integer, String> out = new TreeMap<>();
        if (registry.draftEffects()) {
            decks.stream().flatMap(d -> d.library().stream()).distinct().map(registry::get).filter(Ir.CardProgram::drafted).forEach(p -> out.put(p.id(), p.draftText()));
        }
        return out;
    }
}
