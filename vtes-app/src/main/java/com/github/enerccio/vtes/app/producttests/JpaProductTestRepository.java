package com.github.enerccio.vtes.app.producttests;

import com.github.enerccio.llm.commons.domain.repository.impl.JpaOwnedRepository;

import java.util.List;

public class JpaProductTestRepository extends JpaOwnedRepository<StoredProductTest> implements ProductTestRepository {

    private static final String ALL = "SELECT t FROM StoredProductTest t JOIN FETCH t.owner o WHERE t.deleted = false AND o.deleted = false AND t.state = :state ";

    @Override
    protected Class<StoredProductTest> getEntityClass() {
        return StoredProductTest.class;
    }

    @Override
    public List<StoredProductTest> findRunning() throws Exception {
        return getEntityManager().createQuery(ALL + "ORDER BY t.id", StoredProductTest.class).setParameter("state", StoredProductTest.State.RUNNING).getResultList();
    }

    @Override
    public List<StoredProductTest> findFinished(Long user) throws Exception {
        return getEntityManager().createQuery(ALL + "AND o.id = :user ORDER BY t.ended DESC, t.id DESC", StoredProductTest.class)
                .setParameter("state", StoredProductTest.State.FINISHED).setParameter("user", user).getResultList();
    }

    @Override
    public List<String> uuids() throws Exception {
        return getEntityManager().createQuery("SELECT t.uuid FROM StoredProductTest t", String.class).getResultList();
    }
}
