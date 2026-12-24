package com.github.enerccio.vtes.app.decks;

import com.github.enerccio.llm.commons.domain.service.OwnedService;

import java.util.List;
import java.util.Map;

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

    /**
     * Changes what is written about a deck of the current user; its name gets a number as in {@link #create}.
     *
     * @throws IllegalArgumentException when it is to be shared and has a custom card that isn't
     */
    StoredDeck describe(String uuid, String name, String author, String description, String tags, boolean shared) throws Exception;

    /**
     * Saves the cards of a deck of the current user as its next version; the last one is returned when nothing changed.
     *
     * @throws IllegalArgumentException when a custom card comes into a shared deck that isn't shared itself
     */
    StoredDeckVersion addVersion(String uuid, Cards cards, String label) throws Exception;

    /**
     * Saves a step of an edit. The first step of an edit begins a version, the next ones change it, so an edit is one version
     * however many cards it touches; an edit that ends where it began leaves none. Refused as in {@link #addVersion}.
     *
     * @param open the number of the version the edit began ({@link Edit#open} of its last step), null when it has none
     */
    Edit edit(String uuid, Integer open, Cards cards) throws Exception;

    /** @param open what to give {@link #edit} next */
    record Edit(StoredDeckVersion version, Integer open) {
    }

    /** Says whether a deck of the current user lies built with cards of their collection. */
    void built(String uuid, boolean built) throws Exception;

    /** The versions of a deck the current user may see, the last one first. */
    List<StoredDeckVersion> versions(String uuid) throws Exception;

    /** Gives a version of a deck of the current user a label, or takes it away. */
    void label(String uuid, int number, String label) throws Exception;

    /**
     * The decks that hold a custom card.
     *
     * @param own    the names of the current user's, by name
     * @param shared of these, how many are shared
     * @param others how many other users have in theirs
     */
    record Holding(List<String> own, int shared, int others) {
    }

    /** Which decks hold a custom card of the current user, those in the trash left out. */
    Holding holding(int card) throws Exception;

    /** Puts a deck of the current user in the trash, or takes it out again. */
    void trash(String uuid, boolean trashed) throws Exception;

    /** @param versions how many versions it has */
    record Thrown(StoredDeck deck, int versions) {
    }

    /** The decks of the current user that are in the trash, the last deleted first. */
    List<Thrown> thrown() throws Exception;

    /** Removes a deck of the current user that is in the trash for good, with its versions and all trials and conversations about it. */
    void remove(String uuid) throws Exception;

    /** The deck with that playing name ({@link StoredDeck#playingName}), whoever's it is, for what the models are told; null for none. */
    StoredDeck named(String playingName);

    /** The other decks of a deck's owner, those in the trash too, by {@link StoredDeck#playingName} with the cards of every version. */
    Map<String, List<Cards>> others(StoredDeck deck);

    /** The cards of every version of a deck, whoever's it is, for the bots' plan of it. */
    List<Cards> lists(StoredDeck deck);
}
