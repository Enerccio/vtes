package com.github.enerccio.vtes.app.drafts;

import com.github.enerccio.llm.commons.domain.repository.impl.JpaOwnedRepository;

import java.util.List;

public class JpaDraftRepository extends JpaOwnedRepository<StoredDraft> implements DraftRepository {

    @Override
    protected Class<StoredDraft> getEntityClass() {
        return StoredDraft.class;
    }

    @Override
    public List<StoredDraft> sitting(Long user) throws Exception {
        return entityManager.createQuery("SELECT e FROM StoredDraft e WHERE e.deleted = false AND :user MEMBER OF e.people ORDER BY e.id DESC", StoredDraft.class)
                .setParameter("user", user).getResultList();
    }

    @Override
    public StoredDraft linked(String token) throws Exception {
        return entityManager.createQuery("SELECT e FROM StoredDraft e WHERE e.deleted = false AND e.token = :token", StoredDraft.class)
                .setParameter("token", token).getResultList().stream().findFirst().orElse(null);
    }

    @Override
    public List<String> orphans() throws Exception {
        return entityManager.createQuery("SELECT e.uuid FROM StoredDraft e WHERE e.deleted = false AND e.owner.deleted = true AND SIZE(e.people) > 1", String.class).getResultList();
    }
}
