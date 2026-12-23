package com.github.enerccio.vtes.app.decks;

import com.github.enerccio.llm.commons.domain.service.OwnedService;

import java.util.List;

/** The decks of the users. A user changes their own only; the decks others share can be read and copied. */
public interface DeckService extends OwnedService<StoredDeck, DeckRepository> {

    /** A deck with its cards as they are. */
    record Shelved(StoredDeck deck, StoredDeckVersion version) {
        public Cards cards() {
            return version.cards();
        }
    }

    /** The decks of the current user, by name. */
    List<Shelved> own() throws Exception;

    /** The decks other users share, by name. */
    List<Shelved> shared() throws Exception;

    /** A deck the current user may see: theirs or a shared one; null for any other. */
    Shelved visible(String uuid) throws Exception;

    /** Whether the deck is the current user's. */
    boolean mine(StoredDeck deck);

    /** Keeps a new deck of the current user, with a number behind its name when they have one of that name already. */
    Shelved create(String name, String author, String description, Cards cards) throws Exception;

    /** @param plan the bots' plan for the deck, or null */
    Shelved create(String name, String author, String description, Cards cards, String plan) throws Exception;

    /** Changes what is written about a deck of the current user; its name gets a number as in {@link #create}. */
    StoredDeck describe(String uuid, String name, String author, String description, String tags, boolean shared) throws Exception;

    /** Saves the cards of a deck of the current user as its next version; the last one is returned when nothing changed. */
    StoredDeckVersion addVersion(String uuid, Cards cards, String label) throws Exception;

    /** The versions of a deck the current user may see, the last one first. */
    List<StoredDeckVersion> versions(String uuid) throws Exception;

    /** Gives a version of a deck of the current user a label, or takes it away. */
    void label(String uuid, int number, String label) throws Exception;

    /** Puts a deck of the current user in the trash, or takes it out again. */
    void trash(String uuid, boolean trashed) throws Exception;

    /** The deck with that playing name ({@link StoredDeck#playingName}), whoever's it is, for what the models are told; null for none. */
    StoredDeck named(String playingName);
}
