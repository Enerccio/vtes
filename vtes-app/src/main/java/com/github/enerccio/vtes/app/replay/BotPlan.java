package com.github.enerccio.vtes.app.replay;

import com.github.enerccio.vtes.bots.DeckPlan;
import com.github.enerccio.vtes.engine.CardRegistry;
import com.github.enerccio.vtes.engine.Deck;

import java.util.Map;

/**
 * The plan a bot plays its deck to ({@link DeckPlan}), as it was when the game began: a saved game has it, so that the bot decides as
 * before when the game is carried on.
 *
 * @param text  the plan as written (YAML)
 * @param cards the cards it may name: of every version of the deck, so that it goes on when the deck has changed since it was written
 */
public record BotPlan(String text, Deck cards) {

    /** @throws IllegalArgumentException when the plan names other cards, or can't be read */
    public DeckPlan.Library of(Deck deck, CardRegistry registry) {
        String name = deck.name().replaceFirst("\\.txt$", "");
        return new DeckPlan.Library(Map.of(name, DeckPlan.parse(text, name, registry, java.util.List.of(cards))));
    }
}
