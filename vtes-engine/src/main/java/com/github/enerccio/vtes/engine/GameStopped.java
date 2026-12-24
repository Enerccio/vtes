package com.github.enerccio.vtes.engine;

/**
 * The game can't go on because of a card: its cards ask for more than a game may take (ENGINE-CONV-043), or a custom card does
 * what the engine can't follow (ENGINE-CONV-044). The game stays where it is; its answers so far lead to the same place again.
 */
public final class GameStopped extends RuntimeException {

    private final int card;

    GameStopped(int card, String message, Throwable cause) {
        super(message, cause, false, false);
        this.card = card;
    }

    /** The id of the card whose text it was, a custom one when one has a part in it; -1 when none is known. */
    public int card() {
        return card;
    }
}
