package com.github.enerccio.vtes.app.cards;

import com.github.enerccio.llm.commons.domain.model.BaseEntity;
import com.github.enerccio.llm.commons.domain.repository.impl.JpaOwnedRepository;
import com.github.enerccio.llm.commons.domain.security.model.User;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;

public class JpaCustomCardRepository extends JpaOwnedRepository<CustomCard> implements CustomCardRepository {

    private static final String USABLE = "SELECT v FROM CustomCardVersion v JOIN FETCH v.card c JOIN FETCH c.owner o WHERE c.deleted = false AND o.deleted = false"
            + " AND (o.id = :user OR c.shared = true) AND v.number = (SELECT MAX(w.number) FROM CustomCardVersion w WHERE w.card.id = c.id)";

    @Override
    protected Class<CustomCard> getEntityClass() {
        return CustomCard.class;
    }

    @Override
    public List<CustomCardVersion> usable(User user) throws Exception {
        return getEntityManager().createQuery(USABLE, CustomCardVersion.class).setParameter("user", user.getId()).getResultList();
    }

    @Override
    public List<CustomCardVersion> usable(User user, Collection<Integer> numbers) throws Exception {
        List<CustomCardVersion> out = new ArrayList<>();
        List<Integer> all = numbers.stream().distinct().toList();
        for (int i = 0; i < all.size(); i += 500) {
            out.addAll(getEntityManager().createQuery(USABLE + " AND c.number IN :numbers", CustomCardVersion.class).setParameter("user", user.getId())
                    .setParameter("numbers", all.subList(i, Math.min(all.size(), i + 500))).getResultList());
        }
        return out;
    }

    @Override
    public List<CustomCard> findDeleted(User user) throws Exception {
        return getEntityManager().createQuery("SELECT c FROM CustomCard c WHERE c.deleted = true AND c.owner.id = :user ORDER BY c.modification DESC, c.id DESC",
                CustomCard.class).setParameter("user", user.getId()).getResultList();
    }

    @Override
    public List<CustomCardVersion> versions(CustomCard card) throws Exception {
        return getEntityManager().createQuery("SELECT v FROM CustomCardVersion v WHERE v.card.id = :card ORDER BY v.number DESC",
                CustomCardVersion.class).setParameter("card", card.getId()).getResultList();
    }

    @Override
    public CustomCardVersion saveVersion(CustomCardVersion version) throws Exception {
        return keep(version);
    }

    @Override
    public CustomCardNumber number(int number) throws Exception {
        List<CustomCardNumber> found = getEntityManager().createQuery("SELECT n FROM CustomCardNumber n WHERE n.number = :number", CustomCardNumber.class)
                .setParameter("number", number).getResultList();
        return found.isEmpty() ? null : found.getFirst();
    }

    @Override
    public Integer lastNumber() throws Exception {
        return getEntityManager().createQuery("SELECT MAX(n.number) FROM CustomCardNumber n", Integer.class).getSingleResult();
    }

    @Override
    public CustomCardNumber saveNumber(CustomCardNumber number) throws Exception {
        return keep(number);
    }

    @Override
    public List<Long> order(Long set) throws Exception {
        return getEntityManager().createQuery("SELECT c.id FROM CustomCard c WHERE c.set.id = :set AND c.deleted = false ORDER BY c.position, c.number", Long.class)
                .setParameter("set", set).getResultList();
    }

    @Override
    public List<Integer> allNumbers(User user) throws Exception {
        return getEntityManager().createQuery("SELECT c.number FROM CustomCard c WHERE c.owner.id = :user", Integer.class).setParameter("user", user.getId()).getResultList();
    }

    @Override
    public Map<Integer, String> publishedNames(User user) throws Exception {
        Map<Integer, String> out = new TreeMap<>();
        getEntityManager().createQuery("SELECT c.number, v.name FROM CustomCardVersion v JOIN v.card c WHERE c.deleted = false AND c.owner.id = :user"
                        + " AND v.number = (SELECT MAX(w.number) FROM CustomCardVersion w WHERE w.card.id = c.id)", Object[].class).setParameter("user", user.getId())
                .getResultList().forEach(r -> out.put((Integer) r[0], (String) r[1]));
        return out;
    }

    @Override
    public List<Integer> playedDifferently(Collection<Integer> numbers, Date time) throws Exception {
        Map<Integer, String> then = new HashMap<>();
        Map<Integer, String> now = new HashMap<>();
        for (List<Integer> some : chunks(numbers)) {
            for (Object[] r : getEntityManager().createQuery("SELECT v.card.number, v.hash, v.creation FROM CustomCardVersion v WHERE v.card.number IN :numbers ORDER BY v.number", Object[].class)
                    .setParameter("numbers", some).getResultList()) {
                now.put((Integer) r[0], (String) r[1]);
                if (!((Date) r[2]).after(time)) {
                    then.put((Integer) r[0], (String) r[1]);
                }
            }
        }
        return then.keySet().stream().filter(n -> !then.get(n).equals(now.get(n))).toList();
    }

    @Override
    public List<Integer> numbers(Collection<Long> ids) throws Exception {
        List<Integer> out = new ArrayList<>();
        for (List<Long> some : chunks(List.copyOf(ids))) {
            out.addAll(getEntityManager().createQuery("SELECT c.number FROM CustomCard c WHERE c.id IN :ids", Integer.class).setParameter("ids", some).getResultList());
        }
        return out;
    }

    private <E extends BaseEntity> E keep(E e) {
        if (e.getId() != null) {
            return getEntityManager().merge(e);
        }
        e.setUuid(UUID.randomUUID().toString());
        e.setCreation(new Date());
        e.setModification(e.getCreation());
        getEntityManager().persist(e);
        return e;
    }
}
