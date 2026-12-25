package com.github.enerccio.vtes.app.products;

import com.github.enerccio.llm.commons.domain.repository.OwnedRepository;
import com.github.enerccio.llm.commons.domain.security.model.User;

import java.util.List;

/** The repository of the users' products for drafts. */
public interface ProductRepository extends OwnedRepository<StoredProduct> {

    /** The products users share, not deleted; with their owners. */
    List<StoredProduct> findShared() throws Exception;

    /** The products of the user that are in the trash, the last deleted first. */
    List<StoredProduct> findDeleted(User user) throws Exception;
}
