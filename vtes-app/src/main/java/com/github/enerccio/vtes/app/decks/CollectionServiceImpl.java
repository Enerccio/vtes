package com.github.enerccio.vtes.app.decks;

import com.github.enerccio.llm.commons.domain.service.impl.OwnedServiceImpl;
import com.github.enerccio.llm.commons.domain.traits.CommonTx;
import com.github.enerccio.llm.commons.domain.traits.CommonTxReadOnly;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.List;

public class CollectionServiceImpl extends OwnedServiceImpl<StoredCollection, CollectionRepository> implements CollectionService {

    @Autowired
    private DeckService decks;

    @Override
    @CommonTxReadOnly
    public Cards cards() throws Exception {
        List<StoredCollection> all = getRepository().findAll(currentUser);
        return all.isEmpty() ? Cards.NONE : all.getFirst().cards();
    }

    @Override
    @CommonTx
    public void set(Cards cards) throws Exception {
        List<StoredCollection> all = getRepository().findAll(currentUser);
        StoredCollection c = all.isEmpty() ? new StoredCollection() : all.getFirst();
        Cards real = cards;
        for (int custom : cards.custom()) {
            real = real.with(custom, -cards.count(custom)); // nobody owns a card that was never printed
        }
        c.cards(real);
        save(c);
    }

    @Override
    @CommonTxReadOnly
    public Holdings holdings(String deck) throws Exception {
        Cards owned = cards();
        if (owned.size() == 0) {
            return Holdings.NONE;
        }
        Cards elsewhere = Cards.NONE;
        for (DeckService.Shelved s : decks.own()) {
            if (s.deck().isBuilt() && !s.deck().getUuid().equals(deck)) {
                elsewhere = elsewhere.plus(s.cards());
            }
        }
        return new Holdings(owned, elsewhere);
    }
}
