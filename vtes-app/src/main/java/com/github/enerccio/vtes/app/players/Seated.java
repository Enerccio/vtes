package com.github.enerccio.vtes.app.players;

import com.github.enerccio.vtes.app.replay.SavedGame;

/**
 * A computer player at the table of a game. All of it stays as it was when the game began.
 *
 * @param player  its uuid
 * @param manner  how it likes to play, or null
 * @param user    the id of the user whose game it is, null when it neither remembers nor learns here
 * @param memory  the uuid of what it remembers of that user, null for none
 * @param version the version of it
 * @param text    what it remembers, empty for nothing
 */
public record Seated(String player, String name, String manner, Long user, String memory, int version, String text) {

    /** Only a name. */
    static Seated named(String player, String name) {
        return new Seated(player, name, null, null, null, 0, "");
    }

    /** What a saved game has of it: not what it remembers, which others could read there. */
    public SavedGame.Player saved() {
        return new SavedGame.Player(player, name, memory, version);
    }

    @Override
    public String toString() {
        return "Seated[" + player + "]"; // never in a log
    }
}
