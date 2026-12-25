package com.github.enerccio.vtes.app.drafts;

import com.github.enerccio.llm.commons.domain.repository.impl.JpaOwnedRepository;

public class JpaDraftRepository extends JpaOwnedRepository<StoredDraft> implements DraftRepository {

    @Override
    protected Class<StoredDraft> getEntityClass() {
        return StoredDraft.class;
    }
}
