package com.github.enerccio.vtes.app.cards;

import com.github.enerccio.llm.commons.domain.repository.OwnedRepository;
import com.github.enerccio.llm.commons.domain.security.model.User;

import java.util.List;

/** The repository of the users' sets of cards. */
public interface CustomSetRepository extends OwnedRepository<CustomSet> {

    /** The sets that users share, not deleted; with their owners. */
    List<CustomSet> findShared() throws Exception;

    /** The sets of the user that are in the trash, the last deleted first. */
    List<CustomSet> findDeleted(User user) throws Exception;

    /** The cards of a set that are not in the trash, in their order. */
    List<CustomCard> cards(CustomSet set) throws Exception;

    /** Whether a set, or what a published card shows, still has this symbol. */
    boolean uses(String symbol) throws Exception;
}
