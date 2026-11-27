package com.github.enerccio.vtes.app.replay;

import com.github.enerccio.vtes.engine.Deck;

import java.time.Instant;
import java.util.List;

/**
 * A game saved to be replayed: the decks, the seed and every answer given, by option id, which replay it exactly (the
 * engine is deterministic). {@code version} is the card scripts' version when it was played; a replay under other
 * scripts may stop matching.
 *
 * @param id     the file's name (without its extension), unique
 * @param human  the seat that was played by a person, -1 for a game of bots
 * @param result how it ended, null when it was saved in the middle
 */
public record SavedGame(String id, String title, Instant saved, String version, long seed, int human, List<Deck> decks,
                        List<String> answers, String result) {

    public SavedGame {
        decks = List.copyOf(decks);
        answers = List.copyOf(answers);
    }
}
