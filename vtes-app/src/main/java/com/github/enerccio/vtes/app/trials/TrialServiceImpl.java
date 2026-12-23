package com.github.enerccio.vtes.app.trials;

import com.github.enerccio.llm.commons.domain.service.impl.OwnedServiceImpl;
import com.github.enerccio.llm.commons.domain.traits.CommonTx;
import com.github.enerccio.llm.commons.domain.traits.CommonTxReadOnly;
import com.github.enerccio.vtes.app.decks.DeckService;
import com.github.enerccio.vtes.app.decks.DeckShelf;
import com.github.enerccio.vtes.bots.TrialReport;
import com.github.enerccio.vtes.app.replay.CardLibrary.DeckOption;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.List;

public class TrialServiceImpl extends OwnedServiceImpl<StoredTrial, TrialRepository> implements TrialService {

    @Autowired
    private DeckService decks;

    @Autowired
    private DeckShelf shelf;

    @Override
    @CommonTxReadOnly
    public List<StoredTrial> ended(String deck) throws Exception {
        DeckOption bundled = shelf.bundled(deck);
        if (bundled != null) {
            return getRepository().ended(bundled.name(), currentUser);
        }
        DeckService.Shelved s = decks.visible(deck);
        return s == null ? List.of() : getRepository().ended(s.deck(), currentUser);
    }

    @Override
    @CommonTx
    public void forget(String uuid) throws Exception {
        StoredTrial t = findForUser(uuid);
        if (t != null) {
            delete(t, true);
        }
    }

    @Override
    @CommonTx
    public void end(String uuid, StoredTrial.State state, TrialReport report) throws Exception {
        Long id = getRepository().find(uuid);
        StoredTrial t = id == null ? null : getRepository().find(id);
        if (t != null) {
            t.end(state, report);
            getRepository().save(t);
        }
    }

    @Override
    @CommonTx
    public void drop(String uuid) throws Exception {
        for (StoredTrial t : getRepository().open()) {
            if (uuid == null || t.getUuid().equals(uuid)) {
                getRepository().delete(t, true);
            }
        }
    }
}
