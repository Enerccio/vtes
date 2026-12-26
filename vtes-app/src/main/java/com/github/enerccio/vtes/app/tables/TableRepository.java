package com.github.enerccio.vtes.app.tables;

import com.github.enerccio.llm.commons.domain.repository.OwnedRepository;

import java.util.List;

/** The repository of the tables of several people. */
public interface TableRepository extends OwnedRepository<StoredTable> {

    /** Those a user sits or sat at, the last one first. */
    List<StoredTable> sitting(Long user) throws Exception;

    /** The one with that link, or null. */
    StoredTable linked(String token) throws Exception;

    /** The uuids of those whose host was deleted. */
    List<String> orphans() throws Exception;

    List<String> uuids() throws Exception;
}
