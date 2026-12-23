package com.github.enerccio.vtes.app.trials;

import com.github.enerccio.llm.commons.domain.repository.impl.JpaOwnedRepository;
import com.github.enerccio.llm.commons.domain.security.model.User;
import com.github.enerccio.vtes.app.decks.StoredDeck;

import java.util.List;

public class JpaTrialRepository extends JpaOwnedRepository<StoredTrial> implements TrialRepository {

    private static final String ENDED = "SELECT t FROM StoredTrial t WHERE t.deleted = false AND t.owner.id = :user AND t.state <> :open AND ";

    @Override
    protected Class<StoredTrial> getEntityClass() {
        return StoredTrial.class;
    }

    @Override
    public List<StoredTrial> ended(StoredDeck deck, User user) throws Exception {
        return ended("t.deck.id = :deck", deck.getId(), user);
    }

    @Override
    public List<StoredTrial> ended(String bundled, User user) throws Exception {
        return ended("t.bundled = :deck", bundled, user);
    }

    private List<StoredTrial> ended(String which, Object deck, User user) {
        return getEntityManager().createQuery(ENDED + which + " ORDER BY t.id DESC", StoredTrial.class).setParameter("user", user.getId())
                .setParameter("open", StoredTrial.State.OPEN).setParameter("deck", deck).getResultList();
    }

    @Override
    public List<StoredTrial> open() throws Exception {
        return getEntityManager().createQuery("SELECT t FROM StoredTrial t WHERE t.state = :open", StoredTrial.class)
                .setParameter("open", StoredTrial.State.OPEN).getResultList();
    }
}
