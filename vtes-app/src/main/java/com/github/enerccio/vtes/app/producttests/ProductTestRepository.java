package com.github.enerccio.vtes.app.producttests;

import com.github.enerccio.llm.commons.domain.repository.OwnedRepository;

import java.util.List;

/** The repository of the tests of products. */
public interface ProductTestRepository extends OwnedRepository<StoredProductTest> {

    /** The running ones of all users with their owners, the oldest first. */
    List<StoredProductTest> findRunning() throws Exception;

    /** The finished ones of a user, the last one first. */
    List<StoredProductTest> findFinished(Long user) throws Exception;

    /** The uuids of all there are. */
    List<String> uuids() throws Exception;
}
