package com.github.enerccio.vtes.app.players;

import com.github.enerccio.llm.commons.domain.service.OwnedService;
import com.github.enerccio.vtes.app.replay.Bot;
import com.github.enerccio.vtes.app.replay.SavedGame;

import java.util.List;

/**
 * The computer players. A user changes their own only, and may play with those others share. What a player remembers is kept apart for each user it plays
 * with: every method about a memory is about the current user's.
 */
public interface PlayerService extends OwnedService<ComputerPlayer, PlayerRepository> {

    int NAME = 40;
    int MANNER = 300;

    /**
     * What a player is made of.
     *
     * @param ai     the uuid of the AI that plays it, for {@link Bot#LOCAL} only
     * @param manner how it likes to play, or null; for a model only
     */
    record Sheet(String name, Bot bot, String ai, String manner, boolean shared) {
    }

    /** The players of the current user, by name. */
    List<ComputerPlayer> own() throws Exception;

    /** The players other users share, by name. */
    List<ComputerPlayer> shared() throws Exception;

    /** A player the current user may play with: theirs or a shared one; null for any other. */
    ComputerPlayer visible(String uuid) throws Exception;

    boolean mine(ComputerPlayer player);

    /** @throws IllegalArgumentException when the sheet is not right, for people */
    ComputerPlayer create(Sheet sheet) throws Exception;

    /** Changes a player of the current user. What it remembers stays, also while a bot plays it that doesn't use it. */
    ComputerPlayer change(String uuid, Sheet sheet) throws Exception;

    /** Puts a player of the current user in the trash, or takes it out again. */
    void trash(String uuid, boolean trashed) throws Exception;

    List<ComputerPlayer> thrown() throws Exception;

    /** Removes a player of the current user that is in the trash for good, with what it remembers of anybody. */
    void remove(String uuid) throws Exception;

    /**
     * What a player remembers of its games with the current user.
     *
     * @param learning it writes down what it learned after each game
     */
    record Remembered(boolean learning, Memory memory) {
    }

    Remembered memory(String player) throws Exception;

    /** Turns the learning on or off, for the games of the current user. */
    void learning(String player, boolean on) throws Exception;

    /**
     * Keeps a text as the next version of the memory, blank to clear it.
     *
     * @param base the number of the version it was written from
     * @throws IllegalStateException when there is a later one by now, for people
     */
    Memory write(String player, int base, String text) throws Exception;

    /** Removes the memory with all its versions. */
    void forget(String player) throws Exception;

    /**
     * Seats a player at a new game of the current user, with what it remembers now.
     *
     * @throws IllegalArgumentException when the user can't play with it
     */
    Seated seat(String player) throws Exception;

    /**
     * Seats the player of a saved game again, with what it remembered when the game began. For another user than the one who began it, or when the player is gone,
     * it has its name and nothing more.
     */
    Seated seat(SavedGame.Player saved) throws Exception;

    /** What a player that has just finished a game may learn from: null when it is not to learn (any more), or knows the game already. */
    Memory toLearn(Seated player, String game) throws Exception;

    /**
     * Keeps what a player wrote after a game, for the user of the game, whoever is at the page now.
     *
     * @return false when the memory is another one than {@code base} by now, or it is not to learn: nothing is changed
     */
    boolean learned(Seated player, int base, String game, String about, String text) throws Exception;
}
