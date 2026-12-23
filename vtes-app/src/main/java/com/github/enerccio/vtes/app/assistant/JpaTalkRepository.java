package com.github.enerccio.vtes.app.assistant;

import com.github.enerccio.llm.commons.domain.repository.impl.JpaOwnedRepository;
import com.github.enerccio.llm.commons.domain.security.model.User;
import com.github.enerccio.vtes.app.decks.StoredDeck;

import java.util.List;

public class JpaTalkRepository extends JpaOwnedRepository<StoredTalk> implements TalkRepository {

    @Override
    protected Class<StoredTalk> getEntityClass() {
        return StoredTalk.class;
    }

    @Override
    public List<StoredTalk> of(StoredDeck deck, User user) throws Exception {
        return of("t.deck.id = :deck", deck.getId(), user);
    }

    @Override
    public List<StoredTalk> of(String bundled, User user) throws Exception {
        return of("t.bundled = :deck", bundled, user);
    }

    private List<StoredTalk> of(String which, Object deck, User user) {
        return getEntityManager().createQuery("SELECT t FROM StoredTalk t WHERE t.deleted = false AND t.owner.id = :user AND " + which + " ORDER BY t.id DESC",
                StoredTalk.class).setParameter("user", user.getId()).setParameter("deck", deck).getResultList();
    }
}
