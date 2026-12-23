package com.github.enerccio.vtes.app.trials;

import com.github.enerccio.llm.commons.domain.repository.OwnedRepository;
import com.github.enerccio.llm.commons.domain.security.model.User;
import com.github.enerccio.vtes.app.decks.StoredDeck;

import java.util.List;

/** The repository of the trials. */
public interface TrialRepository extends OwnedRepository<StoredTrial> {

    /** The user's ended trials of a deck, the last one first. */
    List<StoredTrial> ended(StoredDeck deck, User user) throws Exception;

    /** The same of a bundled deck. */
    List<StoredTrial> ended(String bundled, User user) throws Exception;

    /** The trials that have no end. */
    List<StoredTrial> open() throws Exception;
}
