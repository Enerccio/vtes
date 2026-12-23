package com.github.enerccio.vtes.app.assistant;

import com.github.enerccio.llm.commons.domain.service.impl.OwnedServiceImpl;
import com.github.enerccio.llm.commons.domain.traits.CommonTx;
import com.github.enerccio.llm.commons.domain.traits.CommonTxReadOnly;
import com.github.enerccio.vtes.app.decks.DeckService;
import com.github.enerccio.vtes.app.decks.DeckShelf;
import com.github.enerccio.vtes.app.replay.CardLibrary.DeckOption;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.List;
import java.util.function.UnaryOperator;

public class TalkServiceImpl extends OwnedServiceImpl<StoredTalk, TalkRepository> implements TalkService {

    @Autowired
    private DeckService decks;

    @Autowired
    private DeckShelf shelf;

    @Override
    @CommonTxReadOnly
    public List<StoredTalk> of(String deck) throws Exception {
        DeckOption bundled = shelf.bundled(deck);
        if (bundled != null) {
            return getRepository().of(bundled.name(), currentUser);
        }
        DeckService.Shelved s = decks.visible(deck);
        return s == null ? List.of() : getRepository().of(s.deck(), currentUser);
    }

    @Override
    @CommonTxReadOnly
    public StoredTalk of(String deck, String uuid) throws Exception {
        return of(deck).stream().filter(t -> t.getUuid().equals(uuid)).findFirst().orElse(null);
    }

    @Override
    @CommonTx
    public StoredTalk begin(String deck) throws Exception {
        return save(about(deck));
    }

    private StoredTalk about(String deck) throws Exception {
        StoredTalk t = new StoredTalk();
        DeckOption bundled = shelf.bundled(deck);
        if (bundled != null) {
            t.setBundled(bundled.name());
        } else {
            DeckService.Shelved s = decks.visible(deck);
            if (s == null) {
                throw new IllegalArgumentException("the deck is not there any more, or it is not shared with you");
            }
            t.setDeck(s.deck());
        }
        t.talk(Talk.EMPTY);
        return t;
    }

    @Override
    @CommonTx
    public StoredTalk change(String uuid, UnaryOperator<Talk> change) throws Exception {
        StoredTalk t = findForUser(uuid);
        if (t == null) {
            return null;
        }
        t.talk(change.apply(t.talk()));
        return save(t);
    }

    @Override
    @CommonTx
    public StoredTalk review(String deck, int version, String cards, String model, String report, Talk tests) throws Exception {
        StoredTalk t = about(deck);
        t.setKind(StoredTalk.Kind.REVIEW);
        t.setVersion(version);
        t.setCards(cards);
        t.setModel(model);
        t.setReport(report);
        t.talk(tests);
        return save(t);
    }

    @Override
    @CommonTx
    public void forget(String uuid) throws Exception {
        StoredTalk t = findForUser(uuid);
        if (t != null) {
            delete(t, true);
        }
    }
}
