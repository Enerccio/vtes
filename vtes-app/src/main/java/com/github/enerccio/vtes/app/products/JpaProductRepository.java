package com.github.enerccio.vtes.app.products;

import com.github.enerccio.llm.commons.domain.repository.impl.JpaOwnedRepository;
import com.github.enerccio.llm.commons.domain.security.model.User;

import java.util.List;

public class JpaProductRepository extends JpaOwnedRepository<StoredProduct> implements ProductRepository {

    @Override
    protected Class<StoredProduct> getEntityClass() {
        return StoredProduct.class;
    }

    @Override
    public List<StoredProduct> findShared() throws Exception {
        return getEntityManager().createQuery("SELECT p FROM StoredProduct p JOIN FETCH p.owner o WHERE p.shared = true AND p.deleted = false AND o.deleted = false",
                StoredProduct.class).getResultList();
    }

    @Override
    public List<StoredProduct> findDeleted(User user) throws Exception {
        return getEntityManager().createQuery("SELECT p FROM StoredProduct p WHERE p.deleted = true AND p.owner.id = :user ORDER BY p.modification DESC, p.id DESC",
                StoredProduct.class).setParameter("user", user.getId()).getResultList();
    }
}
