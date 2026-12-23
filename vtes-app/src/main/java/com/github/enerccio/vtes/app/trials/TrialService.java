package com.github.enerccio.vtes.app.trials;

import com.github.enerccio.llm.commons.domain.service.OwnedService;
import com.github.enerccio.vtes.bots.TrialReport;

import java.util.List;

/** What is kept of the trials. A user sees their own only, of decks they may see. {@link Trials} plays them. */
public interface TrialService extends OwnedService<StoredTrial, TrialRepository> {

    /**
     * The current user's ended trials of a deck, the last one first; none when they may not see the deck (any more).
     *
     * @param deck the deck's id, as in {@link com.github.enerccio.vtes.app.decks.DeckShelf}
     */
    List<StoredTrial> ended(String deck) throws Exception;

    /** Forgets a trial of the current user. */
    void forget(String uuid) throws Exception;

    /** Keeps what a trial found, for its owner, on whichever thread it ended; nothing happens when it is gone. */
    void end(String uuid, StoredTrial.State state, TrialReport report) throws Exception;

    /** Forgets a trial that found nothing, or, with null, all that an earlier run of the app left open. */
    void drop(String uuid) throws Exception;
}
