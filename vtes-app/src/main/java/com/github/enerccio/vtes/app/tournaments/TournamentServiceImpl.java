package com.github.enerccio.vtes.app.tournaments;

import com.github.enerccio.llm.commons.domain.service.impl.OwnedServiceImpl;
import com.github.enerccio.llm.commons.domain.traits.CommonTx;
import com.github.enerccio.llm.commons.domain.traits.CommonTxReadOnly;
import com.github.enerccio.vtes.app.cards.CustomCardService;
import com.github.enerccio.vtes.app.decks.Tokens;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.Collection;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.function.Consumer;
import java.util.stream.Collectors;

public class TournamentServiceImpl extends OwnedServiceImpl<StoredTournament, TournamentRepository> implements TournamentService {

    @Autowired
    private CustomCardService customs;

    @Override
    @CommonTxReadOnly
    public List<StoredTournament> own() throws Exception {
        return currentUser.getId() == null ? List.of() : getRepository().findSitting(currentUser.getId());
    }

    @Override
    @CommonTxReadOnly
    public List<StoredTournament> shared() throws Exception {
        return getRepository().findShared().stream().filter(t -> !isMine(t) && !sits(t)).toList();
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
        if (t == null || t.isDeleted() || t.getOwner() == null || !sits(t) && (t.getOwner().isDeleted() || !isMine(t) && !t.isShared())) {
            return null;
        }
        t.getOwner().getLogin(); // read while there is a session
        return t;
    }

    @Override
    @CommonTx
    public StoredTournament create(String name, Sheet sheet) throws Exception {
        StoredTournament t = named(name);
        t.sheet(sheet);
        t.progress(Progress.NONE);
        Set<Long> people = sheet.players().stream().map(Sheet.Player::user).filter(Objects::nonNull).collect(Collectors.toSet());
        people.add(currentUser.getId());
        t.people(people);
        return save(t);
    }

    private static StoredTournament named(String name) {
        String n = name == null ? "" : name.replaceAll("\\s+", " ").strip();
        if (n.isEmpty()) {
            throw new IllegalArgumentException("It needs a name.");
        }
        if (n.length() > NAME) {
            throw new IllegalArgumentException("The name is too long: at most " + NAME + " characters.");
        }
        StoredTournament t = new StoredTournament();
        t.setName(n);
        return t;
    }

    @Override
    @CommonTx
    public StoredTournament gather(String name, Signup signup, String token) throws Exception {
        StoredTournament t = named(name);
        t.setState(StoredTournament.State.GATHERING);
        t.signup(signup);
        t.progress(Progress.NONE);
        t.setToken(token);
        t.people(Set.of(currentUser.getId()));
        return save(t);
    }

    @Override
    @CommonTxReadOnly
    public StoredTournament linked(String token) throws Exception {
        StoredTournament t = currentUser.getId() == null || !Tokens.is(token) ? null : getRepository().linked(token);
        return t == null || t.getState() != StoredTournament.State.GATHERING && !sits(t) ? null : t;
    }

    @Override
    @CommonTx
    public void forget(String uuid) throws Exception {
        StoredTournament t = visible(uuid);
        if (t == null || !sits(t)) {
            throw new IllegalArgumentException("The tournament is not there any more, or you don\u2019t take part in it.");
        }
        if (isMine(t)) {
            throw new IllegalArgumentException("It is your tournament: delete it instead.");
        }
        Set<Long> rest = new HashSet<>(t.people());
        rest.remove(currentUser.getId());
        t.people(rest);
        getRepository().save(t);
    }

    @Override
    @CommonTx
    public StoredTournament share(String uuid, boolean shared) throws Exception {
        StoredTournament t = mine(uuid);
        if (t.getState() == StoredTournament.State.GATHERING) {
            throw new IllegalArgumentException("It has not begun yet.");
        }
        if (shared && (t.sheet().drafted() != null || t.sheet().several())) {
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
        return change(uuid, t -> {
            t.setState(state);
            t.progress(progress);
            if (state == StoredTournament.State.FINISHED && t.getEnded() == null) {
                t.setEnded(new Date());
            }
        });
    }

    @Override
    @CommonTx
    public boolean change(String uuid, Consumer<StoredTournament> how) throws Exception {
        StoredTournament t = any(uuid);
        if (t == null) {
            return false;
        }
        how.accept(t);
        getRepository().save(t);
        return true;
    }

    @Override
    @CommonTxReadOnly
    public StoredTournament any(String uuid) throws Exception {
        Long id = uuid == null ? null : getRepository().find(uuid);
        StoredTournament t = id == null ? null : getRepository().find(id);
        return t == null || t.isDeleted() ? null : t;
    }

    @Override
    @CommonTxReadOnly
    public List<StoredTournament> orphans() throws Exception {
        return getRepository().orphans();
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

    private boolean sits(StoredTournament t) {
        return currentUser.getId() != null && t.people().contains(currentUser.getId());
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
