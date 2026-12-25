package com.github.enerccio.vtes.app.drafts;

import com.github.enerccio.llm.commons.domain.security.model.User;
import com.github.enerccio.llm.commons.domain.service.impl.OwnedServiceImpl;
import com.github.enerccio.llm.commons.domain.traits.CommonTx;
import com.github.enerccio.llm.commons.domain.traits.CommonTxReadOnly;
import com.github.enerccio.vtes.app.decks.Tokens;

import java.util.Collection;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Consumer;

public class DraftServiceImpl extends OwnedServiceImpl<StoredDraft, DraftRepository> implements DraftService {

    @Override
    @CommonTxReadOnly
    public List<StoredDraft> sitting() throws Exception {
        return getRepository().sitting(currentUser.getId());
    }

    @Override
    @CommonTxReadOnly
    public StoredDraft sitting(String uuid) throws Exception {
        StoredDraft d = any(uuid);
        return d == null || currentUser.getId() == null || !d.people().contains(currentUser.getId()) ? null : d;
    }

    @Override
    @CommonTxReadOnly
    public StoredDraft own(String uuid) throws Exception {
        return uuid == null ? null : findForUser(uuid);
    }

    @Override
    @CommonTxReadOnly
    public StoredDraft linked(String token) throws Exception {
        StoredDraft d = currentUser.getId() == null || !Tokens.is(token) ? null : getRepository().linked(token);
        return d == null || d.getState() != StoredDraft.State.GATHERING && !d.people().contains(currentUser.getId()) ? null : d;
    }

    @Override
    @CommonTx
    public StoredDraft create(String name, Consumer<StoredDraft> fill) throws Exception {
        String n = name == null ? "" : name.replaceAll("\\s+", " ").strip();
        if (n.isEmpty()) {
            throw new IllegalArgumentException("It needs a name.");
        }
        if (n.length() > NAME) {
            throw new IllegalArgumentException("The name is too long: at most " + NAME + " characters.");
        }
        StoredDraft d = new StoredDraft();
        d.setName(n);
        d.people(Set.of(currentUser.getId()));
        fill.accept(d);
        return save(d);
    }

    @Override
    @CommonTx
    public void remove(String uuid) throws Exception {
        StoredDraft d = own(uuid);
        if (d == null) {
            throw new IllegalArgumentException(Drafts.HOSTS);
        }
        delete(d, true);
    }

    @Override
    @CommonTxReadOnly
    public StoredDraft any(String uuid) throws Exception {
        Long id = uuid == null ? null : getRepository().find(uuid);
        StoredDraft d = id == null ? null : getRepository().find(id);
        return d == null || d.isDeleted() ? null : d;
    }

    @Override
    @CommonTx
    public boolean keep(String uuid, Consumer<StoredDraft> change) throws Exception {
        StoredDraft d = any(uuid);
        if (d == null) {
            return false;
        }
        change.accept(d);
        getRepository().save(d);
        return true;
    }

    @Override
    @CommonTxReadOnly
    public Set<Long> present(Collection<Long> users) throws Exception {
        Set<Long> out = new TreeSet<>();
        for (Long id : users) {
            User u = userService.find(id);
            if (u != null && !u.isDeleted()) {
                out.add(id);
            }
        }
        return out;
    }

    @Override
    @CommonTxReadOnly
    public User user(Long id) throws Exception {
        return userService.find(id);
    }

    @Override
    @CommonTxReadOnly
    public List<String> orphans() throws Exception {
        return getRepository().orphans();
    }
}
