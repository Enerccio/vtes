package com.github.enerccio.vtes.app.tournaments;

import com.github.enerccio.llm.commons.domain.repository.impl.JpaOwnedRepository;

import java.util.List;

public class JpaTournamentRepository extends JpaOwnedRepository<StoredTournament> implements TournamentRepository {

    private static final String ALL = "SELECT t FROM StoredTournament t JOIN FETCH t.owner o WHERE t.deleted = false AND o.deleted = false AND ";

    @Override
    protected Class<StoredTournament> getEntityClass() {
        return StoredTournament.class;
    }

    @Override
    public List<StoredTournament> findShared() throws Exception {
        return getEntityManager().createQuery(ALL + "t.shared = true ORDER BY t.id DESC", StoredTournament.class).getResultList();
    }

    @Override
    public List<StoredTournament> findRunning() throws Exception {
        return getEntityManager().createQuery(ALL + "t.state = :state ORDER BY t.id", StoredTournament.class).setParameter("state", StoredTournament.State.RUNNING).getResultList();
    }

    @Override
    public List<StoredTournament> findSitting(Long user) throws Exception {
        return getEntityManager().createQuery("SELECT t FROM StoredTournament t JOIN FETCH t.owner WHERE t.deleted = false AND :user MEMBER OF t.people ORDER BY t.id DESC", StoredTournament.class)
                .setParameter("user", user).getResultList();
    }

    @Override
    public StoredTournament linked(String token) throws Exception {
        return getEntityManager().createQuery("SELECT t FROM StoredTournament t JOIN FETCH t.owner WHERE t.deleted = false AND t.token = :token", StoredTournament.class)
                .setParameter("token", token).getResultList().stream().findFirst().orElse(null);
    }

    @Override
    public List<StoredTournament> orphans() throws Exception {
        return getEntityManager().createQuery("SELECT t FROM StoredTournament t JOIN FETCH t.owner o WHERE t.deleted = false AND o.deleted = true AND SIZE(t.people) > 1", StoredTournament.class).getResultList();
    }

    @Override
    public List<StoredTournament> findFinished(Long user) throws Exception {
        return getEntityManager().createQuery(ALL + "t.state = :state AND o.id = :user ORDER BY t.ended DESC, t.id DESC", StoredTournament.class)
                .setParameter("state", StoredTournament.State.FINISHED).setParameter("user", user).getResultList();
    }

    @Override
    public List<String> uuids() throws Exception {
        return getEntityManager().createQuery("SELECT t.uuid FROM StoredTournament t", String.class).getResultList();
    }
}
