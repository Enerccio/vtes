package com.github.enerccio.vtes.app.tournaments;

import com.github.enerccio.llm.commons.domain.service.impl.OwnedServiceImpl;
import com.github.enerccio.llm.commons.domain.traits.CommonTx;
import com.github.enerccio.llm.commons.domain.traits.CommonTxReadOnly;
import com.github.enerccio.vtes.app.cards.CustomCardService;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.Collection;
import java.util.Comparator;
import java.util.Date;
import java.util.List;
import java.util.Objects;
import java.util.Set;

public class TournamentServiceImpl extends OwnedServiceImpl<StoredTournament, TournamentRepository> implements TournamentService {

    @Autowired
    private CustomCardService customs;

    @Override
    @CommonTxReadOnly
    public List<StoredTournament> own() throws Exception {
        return getRepository().findAll(currentUser).stream().sorted(Comparator.comparing(StoredTournament::getId).reversed()).toList();
    }

    @Override
    @CommonTxReadOnly
    public List<StoredTournament> shared() throws Exception {
        return getRepository().findShared().stream().filter(t -> !isMine(t)).toList();
    }

    @Override
    @CommonTxReadOnly
    public StoredTournament own(String uuid) throws Exception {
        return uuid == null ? null : findForUser(uuid);
    }

    @Override
    @CommonTxReadOnly
    public StoredTournament visible(String uuid) throws Exception {
        StoredTournament t = uuid == null ? null : find(find(uuid));
        if (t == null || t.isDeleted() || t.getOwner() == null || t.getOwner().isDeleted() || !isMine(t) && !t.isShared()) {
            return null;
        }
        t.getOwner().getLogin(); // read while there is a session
        return t;
    }

    @Override
    @CommonTx
    public StoredTournament create(String name, Sheet sheet) throws Exception {
        String n = name == null ? "" : name.replaceAll("\\s+", " ").strip();
        if (n.isEmpty()) {
            throw new IllegalArgumentException("It needs a name.");
        }
        if (n.length() > NAME) {
            throw new IllegalArgumentException("The name is too long: at most " + NAME + " characters.");
        }
        StoredTournament t = new StoredTournament();
        t.setName(n);
        t.sheet(sheet);
        t.progress(Progress.NONE);
        return save(t);
    }

    @Override
    @CommonTx
    public StoredTournament share(String uuid, boolean shared) throws Exception {
        StoredTournament t = mine(uuid);
        if (shared && t.sheet().drafted() != null) {
            Set<Integer> cards = t.sheet().cards().keySet();
            if (cards.size() > customs.usable(currentUser, cards).size()) {
                throw new IllegalArgumentException("There are custom cards of another user in its decks that you may not show to others.");
            }
        }
        t.setShared(shared);
        return save(t);
    }

    @Override
    @CommonTx
    public void remove(String uuid) throws Exception {
        delete(mine(uuid), true);
    }

    @Override
    @CommonTx
    public boolean keep(String uuid, StoredTournament.State state, Progress progress) throws Exception {
        Long id = getRepository().find(uuid);
        StoredTournament t = id == null ? null : getRepository().find(id);
        if (t == null) {
            return false;
        }
        t.setState(state);
        t.progress(progress);
        if (state == StoredTournament.State.FINISHED && t.getEnded() == null) {
            t.setEnded(new Date());
        }
        getRepository().save(t);
        return true;
    }

    @Override
    @CommonTxReadOnly
    public List<StoredTournament> running() throws Exception {
        return getRepository().findRunning();
    }

    @Override
    @CommonTxReadOnly
    public List<StoredTournament> old(Long user, int kept) throws Exception {
        return getRepository().findFinished(user).stream().skip(kept).filter(t -> !t.progress().cleared()).toList();
    }

    @Override
    @CommonTxReadOnly
    public boolean finished(Collection<String> uuids) throws Exception {
        for (String uuid : uuids) {
            StoredTournament t = find(find(uuid));
            if (t != null && !t.isDeleted() && t.getState() == StoredTournament.State.FINISHED) {
                return true;
            }
        }
        return false;
    }

    @Override
    @CommonTxReadOnly
    public List<String> uuids() throws Exception {
        return getRepository().uuids();
    }

    private boolean isMine(StoredTournament t) {
        return t.getOwner() != null && Objects.equals(t.getOwner().getId(), currentUser.getId());
    }

    private StoredTournament mine(String uuid) throws Exception {
        StoredTournament t = own(uuid);
        if (t == null) {
            throw new IllegalArgumentException("The tournament is not there any more, or it is not yours.");
        }
        return t;
    }
}
