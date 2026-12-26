package com.github.enerccio.vtes.app.tables;

import com.github.enerccio.llm.commons.domain.security.model.User;
import com.github.enerccio.llm.commons.domain.service.OwnedService;

import java.util.Collection;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;

/** What is kept of the tables of several people; a user sees those they sit or sat at. {@link Tables} is what goes on at them. */
public interface TableService extends OwnedService<StoredTable, TableRepository> {

    int NAME = 60;

    /** Those the current user sits or sat at, the last one first. */
    List<StoredTable> sitting() throws Exception;

    /** The table with that uuid, null when the current user was never at it, or it is not there. */
    StoredTable sitting(String uuid) throws Exception;

    /** The table a link leads to, for the current user: before the game begins, or when they sit there; else null. */
    StoredTable linked(String token) throws Exception;

    /**
     * Keeps a new table, whose host the current user is.
     *
     * @param fill puts in what it is
     * @throws IllegalArgumentException when the name is not right, for people
     */
    StoredTable create(String name, Consumer<StoredTable> fill) throws Exception;

    /**
     * Keeps a table of something else, whose host that user is.
     *
     * @param uuid its own
     * @param name of any length
     */
    void hold(String uuid, String name, Long host, Consumer<StoredTable> fill) throws Exception;

    // ---- for what goes on at them, whoever is at the page, on any thread: the caller has asked who may ------------------

    /** Null when it is not there any more. */
    StoredTable any(String uuid) throws Exception;

    /** Changes a table and keeps it; false when it is not there any more. */
    boolean keep(String uuid, Consumer<StoredTable> change) throws Exception;

    /** Removes a table for good. */
    void drop(String uuid) throws Exception;

    /** Those of these users that were not deleted. */
    Set<Long> present(Collection<Long> users) throws Exception;

    User user(Long id) throws Exception;

    /** The uuids of the tables whose host was deleted and at which others sit. */
    List<String> orphans() throws Exception;

    /** The uuids of all there are. */
    Set<String> uuids() throws Exception;
}
