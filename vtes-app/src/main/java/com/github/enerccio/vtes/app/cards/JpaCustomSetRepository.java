package com.github.enerccio.vtes.app.cards;

import com.github.enerccio.llm.commons.domain.repository.impl.JpaOwnedRepository;
import com.github.enerccio.llm.commons.domain.security.model.User;

import java.util.List;

public class JpaCustomSetRepository extends JpaOwnedRepository<CustomSet> implements CustomSetRepository {

    @Override
    protected Class<CustomSet> getEntityClass() {
        return CustomSet.class;
    }

    @Override
    public List<CustomSet> findShared() throws Exception {
        return getEntityManager().createQuery("SELECT s FROM CustomSet s JOIN FETCH s.owner o WHERE s.shared = true AND s.deleted = false AND o.deleted = false", CustomSet.class).getResultList();
    }

    @Override
    public List<CustomSet> findDeleted(User user) throws Exception {
        return getEntityManager().createQuery("SELECT s FROM CustomSet s WHERE s.deleted = true AND s.owner.id = :user ORDER BY s.modification DESC, s.id DESC", CustomSet.class)
                .setParameter("user", user.getId()).getResultList();
    }

    @Override
    public List<CustomCard> cards(CustomSet set) throws Exception {
        return getEntityManager().createQuery("SELECT c FROM CustomCard c WHERE c.set.id = :set AND c.deleted = false ORDER BY c.position, c.number", CustomCard.class)
                .setParameter("set", set.getId()).getResultList();
    }

    @Override
    public boolean uses(String symbol) throws Exception {
        return getEntityManager().createQuery("SELECT COUNT(s) FROM CustomSet s WHERE s.symbol = :symbol", Long.class).setParameter("symbol", symbol).getSingleResult() > 0
                || getEntityManager().createQuery("SELECT COUNT(v) FROM CustomCardVersion v WHERE v.printed LIKE :symbol", Long.class).setParameter("symbol", "%" + symbol + "%")
                .getSingleResult() > 0;
    }
}
