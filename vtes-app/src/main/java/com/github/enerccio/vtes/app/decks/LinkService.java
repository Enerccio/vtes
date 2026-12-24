package com.github.enerccio.vtes.app.decks;

import java.util.Collection;
import java.util.Date;
import java.util.List;

/** The links that show a deck to anyone who has them ({@link StoredLink}). Only the deck's owner makes, sees and revokes them. */
public interface LinkService {

    /** The most links of a deck. */
    int MOST = 20;

    /**
     * What a link shows.
     *
     * @param author the owner's login, null when they don't want it told
     * @param about  the description, null likewise
     * @param known  the official cards and those custom ones the owner shows; it names no other
     */
    record Linked(String name, String author, String about, Cards cards, Known known) {
    }

    /** What the owner allows a link to tell besides the cards. */
    record Tells(boolean login, boolean about, Collection<Integer> cards) {
    }

    /** The links of a deck of the current user, the newest first, the expired ones too. */
    List<StoredLink> of(String deck) throws Exception;

    /** The custom cards of a deck of the current user that are their own, which a link can show; those of others it never does. */
    List<Integer> ownCards(String deck) throws Exception;

    /**
     * Makes a link to a deck of the current user.
     *
     * @param expires null for never
     * @throws IllegalArgumentException when the deck is not theirs, has too many links, or the time is over already
     */
    StoredLink create(String deck, Date expires, Tells tells) throws Exception;

    /** Takes a link of a deck of the current user back: from then on it shows nothing. */
    void revoke(String deck, String uuid) throws Exception;

    /**
     * The deck of a link, for anybody. Null for a wrong token, a revoked or expired link, and a deck that is deleted: nobody is told which.
     */
    Linked open(String token) throws Exception;

    /** Copies the deck of a link to the current user's own, with what the link shows of it; null where {@link #open} gives null. */
    DeckService.Shelved copy(String token) throws Exception;
}
