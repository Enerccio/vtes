package com.github.enerccio.vtes.app.drafts;

import com.github.enerccio.llm.commons.domain.service.OwnedService;

import java.util.List;

/** What is kept of the drafts; a user sees and changes their own only. {@link Drafts} is what goes on in them. */
public interface DraftService extends OwnedService<StoredDraft, DraftRepository> {

    int NAME = 60;

    /** The current user's, the last one first. */
    List<StoredDraft> own() throws Exception;

    /** The current user's draft with that uuid, null when it is not theirs or not there. */
    StoredDraft own(String uuid) throws Exception;

    /** @throws IllegalArgumentException when the name is not right, for people */
    StoredDraft create(String name, DraftSheet sheet, DraftProgress progress) throws Exception;

    /** Removes a draft of the current user for good. */
    void remove(String uuid) throws Exception;

    /** Keeps how far it is, whoever is at the page, on any thread; false when it is not there any more. */
    boolean keep(String uuid, StoredDraft.State state, DraftProgress progress) throws Exception;
}
