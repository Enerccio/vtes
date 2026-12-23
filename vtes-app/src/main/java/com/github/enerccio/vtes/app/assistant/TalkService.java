package com.github.enerccio.vtes.app.assistant;

import com.github.enerccio.llm.commons.domain.service.OwnedService;

import java.util.List;
import java.util.function.UnaryOperator;

/**
 * What is kept of the conversations with the assistant and of the reviews. A user sees and changes their own only, of decks they may
 * see. {@link Assistant} carries them on.
 */
public interface TalkService extends OwnedService<StoredTalk, TalkRepository> {

    /**
     * The current user's conversations and reviews of a deck, the last one first; none when they may not see the deck (any more).
     *
     * @param deck the deck's id, as in {@link com.github.enerccio.vtes.app.decks.DeckShelf}
     */
    List<StoredTalk> of(String deck) throws Exception;

    /** One of the current user's about that deck, null when it isn't one. */
    StoredTalk of(String deck, String uuid) throws Exception;

    /**
     * Begins an empty conversation about a deck.
     *
     * @throws IllegalArgumentException when the user may not see the deck
     */
    StoredTalk begin(String deck) throws Exception;

    /** Changes a conversation of the current user as it is now; null when it is gone. */
    StoredTalk change(String uuid, UnaryOperator<Talk> change) throws Exception;

    /** Keeps a review of a deck. */
    StoredTalk review(String deck, int version, String cards, String model, String report, Talk tests) throws Exception;

    /** Forgets a conversation or a review of the current user. */
    void forget(String uuid) throws Exception;
}
