package com.github.enerccio.vtes.app.producttests;

import com.github.enerccio.llm.commons.domain.service.OwnedService;
import com.github.enerccio.vtes.bots.draft.ProductReport;

import java.util.List;

/** What is kept of the tests of products. Each user sees their own only. {@link ProductTests} plays them. */
public interface ProductTestService extends OwnedService<StoredProductTest, ProductTestRepository> {

    /** The current user's, the last one first. */
    List<StoredProductTest> own() throws Exception;

    /** One of the current user's, null for any other. */
    StoredProductTest own(String uuid) throws Exception;

    StoredProductTest create(String product, String name, int runs, TestSheet sheet) throws Exception;

    /** Asks for more runs of one of the current user's. */
    void more(String uuid, int runs) throws Exception;

    void remove(String uuid) throws Exception;

    // ---- for its runs, whoever is at the page, on any thread ----------------------------------------------------------

    /**
     * Keeps how far it is.
     *
     * @param report of the runs so far, null to leave the one there is
     */
    void keep(String uuid, StoredProductTest.State state, int done, ProductReport report, String problem) throws Exception;

    /** The running ones of all users, the oldest first. */
    List<StoredProductTest> running() throws Exception;

    /** The finished ones of a user but for the last {@code kept}. */
    List<String> old(Long user, int kept) throws Exception;

    /** The uuids of all there are. */
    List<String> uuids() throws Exception;
}
