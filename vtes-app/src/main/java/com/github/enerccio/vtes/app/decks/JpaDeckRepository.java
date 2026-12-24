package com.github.enerccio.vtes.app.decks;

import com.github.enerccio.llm.commons.domain.repository.impl.JpaOwnedRepository;
import com.github.enerccio.llm.commons.domain.security.model.User;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Date;
import java.util.List;
import java.util.UUID;

public class JpaDeckRepository extends JpaOwnedRepository<StoredDeck> implements DeckRepository {

    @Override
    protected Class<StoredDeck> getEntityClass() {
        return StoredDeck.class;
    }

    @Override
    public List<StoredDeck> findShared(User except) throws Exception {
        return getEntityManager().createQuery("SELECT d FROM StoredDeck d WHERE d.deleted = false AND d.shared = true AND d.owner.deleted = false"
                + " AND d.owner.id <> :user", StoredDeck.class).setParameter("user", except.getId()).getResultList();
    }

    @Override
    public StoredDeck findVisible(String uuid, User user) throws Exception {
        return first(getEntityManager().createQuery("SELECT d FROM StoredDeck d WHERE d.uuid = :uuid AND d.deleted = false AND d.owner.deleted = false"
                + " AND (d.owner.id = :user OR d.shared = true)", StoredDeck.class).setParameter("uuid", uuid).setParameter("user", user.getId())
                .setMaxResults(1).getResultList());
    }

    @Override
    public StoredDeck findByLogin(String login, String name) throws Exception {
        return first(getEntityManager().createQuery("SELECT d FROM StoredDeck d WHERE d.deleted = false AND d.owner.login = :login AND d.name = :name",
                StoredDeck.class).setParameter("login", login).setParameter("name", name).setMaxResults(1).getResultList());
    }

    @Override
    public List<StoredDeck> findDeleted(User user) throws Exception {
        return getEntityManager().createQuery("SELECT d FROM StoredDeck d WHERE d.deleted = true AND d.owner.id = :user ORDER BY d.modification DESC, d.id DESC",
                StoredDeck.class).setParameter("user", user.getId()).getResultList();
    }

    @Override
    public List<StoredDeckVersion> versions(StoredDeck deck) throws Exception {
        return getEntityManager().createQuery("SELECT v FROM StoredDeckVersion v WHERE v.deck.id = :deck ORDER BY v.number DESC",
                StoredDeckVersion.class).setParameter("deck", deck.getId()).getResultList();
    }

    @Override
    public List<StoredDeckVersion> current(Collection<StoredDeck> decks) throws Exception {
        List<StoredDeckVersion> out = new ArrayList<>();
        for (List<Long> ids : chunks(decks.stream().map(StoredDeck::getId).toList())) {
            out.addAll(getEntityManager().createQuery("SELECT v FROM StoredDeckVersion v WHERE v.deck.id IN :decks AND v.number ="
                    + " (SELECT MAX(w.number) FROM StoredDeckVersion w WHERE w.deck.id = v.deck.id)", StoredDeckVersion.class)
                    .setParameter("decks", ids).getResultList());
        }
        return out;
    }

    @Override
    public List<StoredDeck> holding(int card) throws Exception {
        // the cards are kept as "id:count,...": no number ends as another one does
        return getEntityManager().createQuery("SELECT v FROM StoredDeckVersion v JOIN FETCH v.deck d JOIN FETCH d.owner WHERE d.deleted = false AND d.owner.deleted = false"
                + " AND (CAST(v.crypt AS string) LIKE :card OR CAST(v.library AS string) LIKE :card) AND v.number = (SELECT MAX(w.number) FROM StoredDeckVersion w WHERE w.deck.id = d.id)",
                StoredDeckVersion.class).setParameter("card", "%" + card + ":%").getResultList().stream().map(StoredDeckVersion::getDeck).toList();
    }

    @Override
    public StoredDeckVersion saveVersion(StoredDeckVersion version) throws Exception {
        if (version.getId() == null) {
            version.setUuid(UUID.randomUUID().toString());
            version.setCreation(new Date());
            version.setModification(version.getCreation());
            getEntityManager().persist(version);
            return version;
        }
        return getEntityManager().merge(version);
    }

    @Override
    public boolean tested(StoredDeckVersion version) throws Exception {
        return getEntityManager().createQuery("SELECT COUNT(t) FROM StoredTrial t WHERE t.deck.id = :deck AND (t.version = :number OR t.against = :number)", Long.class)
                .setParameter("deck", version.getDeck().getId()).setParameter("number", version.getNumber()).getSingleResult() > 0;
    }

    @Override
    public void removeVersion(StoredDeckVersion version) throws Exception {
        getEntityManager().remove(getEntityManager().contains(version) ? version : getEntityManager().merge(version));
        getEntityManager().flush();
    }

    @Override
    public List<StoredLink> links(StoredDeck deck) throws Exception {
        return getEntityManager().createQuery("SELECT l FROM StoredLink l WHERE l.deck.id = :deck ORDER BY l.id DESC", StoredLink.class)
                .setParameter("deck", deck.getId()).getResultList();
    }

    @Override
    public StoredLink link(String token) throws Exception {
        return first(getEntityManager().createQuery("SELECT l FROM StoredLink l JOIN FETCH l.deck d JOIN FETCH d.owner o WHERE l.token = :token AND l.deleted = false"
                + " AND d.deleted = false AND o.deleted = false", StoredLink.class).setParameter("token", token).setMaxResults(1).getResultList());
    }

    @Override
    public StoredLink saveLink(StoredLink link) throws Exception {
        link.setUuid(UUID.randomUUID().toString());
        link.setCreation(new Date());
        link.setModification(link.getCreation());
        getEntityManager().persist(link);
        return link;
    }

    @Override
    public void removeLink(StoredLink link) throws Exception {
        getEntityManager().remove(getEntityManager().contains(link) ? link : getEntityManager().merge(link));
    }

    private static <E> E first(List<E> found) {
        return found.isEmpty() ? null : found.getFirst();
    }
}
