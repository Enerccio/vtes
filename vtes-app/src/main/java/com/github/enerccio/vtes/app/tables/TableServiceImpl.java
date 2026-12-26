package com.github.enerccio.vtes.app.tables;

import com.github.enerccio.llm.commons.domain.security.model.User;
import com.github.enerccio.llm.commons.domain.service.impl.OwnedServiceImpl;
import com.github.enerccio.llm.commons.domain.traits.CommonTx;
import com.github.enerccio.llm.commons.domain.traits.CommonTxReadOnly;
import com.github.enerccio.vtes.app.decks.Tokens;

import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Consumer;

public class TableServiceImpl extends OwnedServiceImpl<StoredTable, TableRepository> implements TableService {

    @Override
    @CommonTxReadOnly
    public List<StoredTable> sitting() throws Exception {
        return currentUser.getId() == null ? List.of() : getRepository().sitting(currentUser.getId());
    }

    @Override
    @CommonTxReadOnly
    public StoredTable sitting(String uuid) throws Exception {
        StoredTable t = any(uuid);
        return t == null || currentUser.getId() == null || !t.people().contains(currentUser.getId()) ? null : t;
    }

    @Override
    @CommonTxReadOnly
    public StoredTable linked(String token) throws Exception {
        StoredTable t = currentUser.getId() == null || !Tokens.is(token) ? null : getRepository().linked(token);
        return t == null || t.getState() != StoredTable.State.GATHERING && !t.people().contains(currentUser.getId()) ? null : t;
    }

    @Override
    @CommonTx
    public StoredTable create(String name, Consumer<StoredTable> fill) throws Exception {
        String n = name == null ? "" : name.replaceAll("\\s+", " ").strip();
        if (n.isEmpty()) {
            throw new IllegalArgumentException("It needs a name.");
        }
        if (n.length() > NAME) {
            throw new IllegalArgumentException("The name is too long: at most " + NAME + " characters.");
        }
        StoredTable t = new StoredTable();
        t.setName(n);
        t.people(Set.of(currentUser.getId()));
        fill.accept(t);
        return save(t);
    }

    @Override
    @CommonTx
    public void hold(String uuid, String name, Long host, Consumer<StoredTable> fill) throws Exception {
        StoredTable t = new StoredTable();
        t.setUuid(uuid);
        t.setName(name.length() <= 255 ? name : name.substring(0, 255));
        t.setOwner(userService.find(host));
        fill.accept(t);
        getRepository().save(t);
    }

    @Override
    @CommonTxReadOnly
    public StoredTable any(String uuid) throws Exception {
        Long id = uuid == null ? null : getRepository().find(uuid);
        StoredTable t = id == null ? null : getRepository().find(id);
        return t == null || t.isDeleted() ? null : t;
    }

    @Override
    @CommonTx
    public boolean keep(String uuid, Consumer<StoredTable> change) throws Exception {
        StoredTable t = any(uuid);
        if (t == null) {
            return false;
        }
        change.accept(t);
        getRepository().save(t);
        return true;
    }

    @Override
    @CommonTx
    public void drop(String uuid) throws Exception {
        StoredTable t = any(uuid);
        if (t != null) {
            getRepository().delete(t, true);
        }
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

    @Override
    @CommonTxReadOnly
    public Set<String> uuids() throws Exception {
        return new HashSet<>(getRepository().uuids());
    }
}
