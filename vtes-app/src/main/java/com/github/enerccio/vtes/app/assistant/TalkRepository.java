package com.github.enerccio.vtes.app.assistant;

import com.github.enerccio.llm.commons.domain.repository.OwnedRepository;
import com.github.enerccio.llm.commons.domain.security.model.User;
import com.github.enerccio.vtes.app.decks.StoredDeck;

import java.util.List;

/** The repository of the conversations and reviews. */
public interface TalkRepository extends OwnedRepository<StoredTalk> {

    /** Those of a user about a deck, the last one first. */
    List<StoredTalk> of(StoredDeck deck, User user) throws Exception;

    /** The same of a bundled deck. */
    List<StoredTalk> of(String bundled, User user) throws Exception;
}
