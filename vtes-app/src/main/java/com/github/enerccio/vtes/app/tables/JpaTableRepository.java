package com.github.enerccio.vtes.app.tables;

import com.github.enerccio.llm.commons.domain.repository.impl.JpaOwnedRepository;

import java.util.List;

public class JpaTableRepository extends JpaOwnedRepository<StoredTable> implements TableRepository {

    @Override
    protected Class<StoredTable> getEntityClass() {
        return StoredTable.class;
    }

    @Override
    public List<StoredTable> sitting(Long user) throws Exception {
        return entityManager.createQuery("SELECT e FROM StoredTable e WHERE e.deleted = false AND :user MEMBER OF e.people ORDER BY e.id DESC", StoredTable.class)
                .setParameter("user", user).getResultList();
    }

    @Override
    public StoredTable linked(String token) throws Exception {
        return entityManager.createQuery("SELECT e FROM StoredTable e WHERE e.deleted = false AND e.token = :token", StoredTable.class)
                .setParameter("token", token).getResultList().stream().findFirst().orElse(null);
    }

    @Override
    public List<String> orphans() throws Exception {
        return entityManager.createQuery("SELECT e.uuid FROM StoredTable e WHERE e.deleted = false AND e.owner.deleted = true AND SIZE(e.people) > 1", String.class).getResultList();
    }

    @Override
    public List<String> uuids() throws Exception {
        return entityManager.createQuery("SELECT e.uuid FROM StoredTable e", String.class).getResultList();
    }
}
