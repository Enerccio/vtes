package com.github.enerccio.vtes.app.decks;

import com.github.enerccio.llm.commons.domain.repository.impl.JpaOwnedRepository;

public class JpaCollectionRepository extends JpaOwnedRepository<StoredCollection> implements CollectionRepository {

    @Override
    protected Class<StoredCollection> getEntityClass() {
        return StoredCollection.class;
    }
}
