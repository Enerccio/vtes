package com.github.enerccio.vtes.app.players;

import com.github.enerccio.llm.commons.domain.repository.impl.JpaOwnedRepository;
import com.github.enerccio.llm.commons.domain.security.model.User;

import java.util.Date;
import java.util.List;
import java.util.UUID;

public class JpaPlayerRepository extends JpaOwnedRepository<ComputerPlayer> implements PlayerRepository {

    @Override
    protected Class<ComputerPlayer> getEntityClass() {
        return ComputerPlayer.class;
    }

    @Override
    public List<ComputerPlayer> findShared(Long except) throws Exception {
        return getEntityManager().createQuery("SELECT p FROM ComputerPlayer p WHERE p.deleted = false AND p.shared = true AND p.owner.deleted = false"
                + " AND p.owner.id <> :user", ComputerPlayer.class).setParameter("user", except).getResultList();
    }

    @Override
    public ComputerPlayer findVisible(String uuid, Long user) throws Exception {
        return first(getEntityManager().createQuery("SELECT p FROM ComputerPlayer p WHERE p.uuid = :uuid AND p.deleted = false AND p.owner.deleted = false"
                + " AND (p.owner.id = :user OR p.shared = true)", ComputerPlayer.class).setParameter("uuid", uuid).setParameter("user", user)
                .setMaxResults(1).getResultList());
    }

    @Override
    public List<ComputerPlayer> findDeleted(User user) throws Exception {
        return getEntityManager().createQuery("SELECT p FROM ComputerPlayer p WHERE p.deleted = true AND p.owner.id = :user ORDER BY p.modification DESC, p.id DESC",
                ComputerPlayer.class).setParameter("user", user.getId()).getResultList();
    }

    @Override
    public PlayerMemory memory(ComputerPlayer player, Long user) throws Exception {
        return first(getEntityManager().createQuery("SELECT m FROM PlayerMemory m WHERE m.deleted = false AND m.player.id = :player AND m.owner.id = :user AND m.owner.deleted = false",
                PlayerMemory.class).setParameter("player", player.getId()).setParameter("user", user).setMaxResults(1).getResultList());
    }

    @Override
    public PlayerMemory saveMemory(PlayerMemory memory) throws Exception {
        memory.setModification(new Date());
        if (memory.getId() == null) {
            memory.setUuid(UUID.randomUUID().toString());
            memory.setCreation(memory.getModification());
            getEntityManager().persist(memory);
            return memory;
        }
        return getEntityManager().merge(memory);
    }

    @Override
    public void removeMemory(PlayerMemory memory) throws Exception {
        getEntityManager().remove(getEntityManager().contains(memory) ? memory : getEntityManager().merge(memory));
    }

    private static <E> E first(List<E> found) {
        return found.isEmpty() ? null : found.getFirst();
    }
}
