package com.github.enerccio.vtes.app.decks;

import com.github.enerccio.llm.commons.domain.service.OwnedService;

/** The cards the current user owns. */
public interface CollectionService extends OwnedService<StoredCollection, CollectionRepository> {

    /** What the user owns; no cards at all when they keep no collection. */
    Cards cards() throws Exception;

    /** Replaces the collection. */
    void set(Cards cards) throws Exception;

    /**
     * What of the collection a deck can use: the cards owned, less those in the user's other decks that are built
     * ({@link StoredDeck#isBuilt}).
     *
     * @param deck the uuid of the deck, null for none
     */
    Holdings holdings(String deck) throws Exception;
}
