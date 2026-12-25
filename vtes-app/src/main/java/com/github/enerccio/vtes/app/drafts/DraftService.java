package com.github.enerccio.vtes.app.drafts;

import com.github.enerccio.llm.commons.domain.security.model.User;
import com.github.enerccio.llm.commons.domain.service.OwnedService;

import java.util.Collection;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;

/** What is kept of the drafts; a user sees those they sit in, and their host alone deletes them. {@link Drafts} is what goes on in them. */
public interface DraftService extends OwnedService<StoredDraft, DraftRepository> {

    int NAME = 60;

    /** Those the current user sits in, the last one first. */
    List<StoredDraft> sitting() throws Exception;

    /** The draft with that uuid, null when the current user doesn't sit in it or it is not there. */
    StoredDraft sitting(String uuid) throws Exception;

    /** The current user is the host of the draft with that uuid; null when they aren't, or it is not there. */
    StoredDraft own(String uuid) throws Exception;

    /** The draft a link leads to, for the current user: before it begins, or when they sit in it; else null. */
    StoredDraft linked(String token) throws Exception;

    /**
     * Keeps a new draft of the current user, who sits in it.
     *
     * @param fill puts in what it is
     * @throws IllegalArgumentException when the name is not right, for people
     */
    StoredDraft create(String name, Consumer<StoredDraft> fill) throws Exception;

    /** Removes a draft whose host the current user is, for good. */
    void remove(String uuid) throws Exception;

    // ---- for what goes on in them, whoever is at the page, on any thread: the caller has asked who may ------------------

    /** Null when it is not there any more. */
    StoredDraft any(String uuid) throws Exception;

    /** Changes a draft and keeps it; false when it is not there any more. */
    boolean keep(String uuid, Consumer<StoredDraft> change) throws Exception;

    /** Those of these users that were not deleted. */
    Set<Long> present(Collection<Long> users) throws Exception;

    User user(Long id) throws Exception;

    /** The uuids of the drafts whose host was deleted and that others sit in. */
    List<String> orphans() throws Exception;
}
