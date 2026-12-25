package com.github.enerccio.vtes.app.drafts;

import com.github.enerccio.llm.commons.domain.service.impl.OwnedServiceImpl;
import com.github.enerccio.llm.commons.domain.traits.CommonTx;
import com.github.enerccio.llm.commons.domain.traits.CommonTxReadOnly;

import java.util.Comparator;
import java.util.Date;
import java.util.List;

public class DraftServiceImpl extends OwnedServiceImpl<StoredDraft, DraftRepository> implements DraftService {

    @Override
    @CommonTxReadOnly
    public List<StoredDraft> own() throws Exception {
        return getRepository().findAll(currentUser).stream().sorted(Comparator.comparing(StoredDraft::getId).reversed()).toList();
    }

    @Override
    @CommonTxReadOnly
    public StoredDraft own(String uuid) throws Exception {
        return uuid == null ? null : findForUser(uuid);
    }

    @Override
    @CommonTx
    public StoredDraft create(String name, DraftSheet sheet, DraftProgress progress) throws Exception {
        String n = name == null ? "" : name.replaceAll("\\s+", " ").strip();
        if (n.isEmpty()) {
            throw new IllegalArgumentException("It needs a name.");
        }
        if (n.length() > NAME) {
            throw new IllegalArgumentException("The name is too long: at most " + NAME + " characters.");
        }
        StoredDraft d = new StoredDraft();
        d.setName(n);
        d.sheet(sheet);
        d.progress(progress);
        return save(d);
    }

    @Override
    @CommonTx
    public void remove(String uuid) throws Exception {
        StoredDraft d = own(uuid);
        if (d == null) {
            throw new IllegalArgumentException(Drafts.GONE);
        }
        delete(d, true);
    }

    @Override
    @CommonTx
    public boolean keep(String uuid, StoredDraft.State state, DraftProgress progress) throws Exception {
        Long id = getRepository().find(uuid);
        StoredDraft d = id == null ? null : getRepository().find(id);
        if (d == null) {
            return false;
        }
        d.setState(state);
        d.progress(progress);
        if (state == StoredDraft.State.DRAFTED && d.getEnded() == null) {
            d.setEnded(new Date());
        }
        getRepository().save(d);
        return true;
    }
}
