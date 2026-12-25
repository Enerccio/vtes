package com.github.enerccio.vtes.app.drafts;

import com.github.enerccio.llm.commons.domain.repository.OwnedRepository;

import java.util.List;

/** The repository of the users' drafts. */
public interface DraftRepository extends OwnedRepository<StoredDraft> {

    /** Those a user sits in, the last one first. */
    List<StoredDraft> sitting(Long user) throws Exception;

    /** The one with that link, or null. */
    StoredDraft linked(String token) throws Exception;

    /** The uuids of those whose host was deleted and that others sit in. */
    List<String> orphans() throws Exception;
}
