package com.github.enerccio.vtes.app.decks;

import com.github.enerccio.llm.commons.domain.repository.OwnedRepository;
import com.github.enerccio.llm.commons.domain.security.model.User;

import java.util.Collection;
import java.util.List;

/** The repository of the users' decks and their versions. */
public interface DeckRepository extends OwnedRepository<StoredDeck> {

    /** The decks other users share, not deleted. */
    List<StoredDeck> findShared(User except) throws Exception;

    /** A deck by its uuid that the user owns or somebody shares, not deleted; null when there is none. */
    StoredDeck findVisible(String uuid, User user) throws Exception;

    /** The deck of the user with that login and name, null when there is none. */
    StoredDeck findByLogin(String login, String name) throws Exception;

    /** The decks of the user that are in the trash, the last deleted first. */
    List<StoredDeck> findDeleted(User user) throws Exception;

    /** The versions of a deck, the last one first. */
    List<StoredDeckVersion> versions(StoredDeck deck) throws Exception;

    /** The last version of each of the decks. */
    List<StoredDeckVersion> current(Collection<StoredDeck> decks) throws Exception;

    /** The decks of all users, not deleted, whose last version holds the card. */
    List<StoredDeck> holding(int card) throws Exception;

    StoredDeckVersion saveVersion(StoredDeckVersion version) throws Exception;

    /** Whether anyone has tested the version ({@code trials.StoredTrial}): then its cards stay as they were played. */
    boolean tested(StoredDeckVersion version) throws Exception;

    void removeVersion(StoredDeckVersion version) throws Exception;

    /** The links to a deck, the newest first. */
    List<StoredLink> links(StoredDeck deck) throws Exception;

    /** The link with that token, with its deck and the owner, null when there is none or the deck or its owner is deleted. */
    StoredLink link(String token) throws Exception;

    StoredLink saveLink(StoredLink link) throws Exception;

    void removeLink(StoredLink link) throws Exception;
}
