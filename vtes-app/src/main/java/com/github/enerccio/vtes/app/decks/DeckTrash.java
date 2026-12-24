package com.github.enerccio.vtes.app.decks;

import com.github.enerccio.llm.commons.domain.service.TrashPolicy;
import com.github.enerccio.vtes.app.assistant.StoredTalk;
import com.github.enerccio.vtes.app.cards.CustomCard;
import com.github.enerccio.vtes.app.cards.CustomCardVersion;
import com.github.enerccio.vtes.app.trials.StoredTrial;

import java.util.List;
import java.util.Set;

/**
 * What the platform's trash may delete for good: decks, with their versions, links and everybody's trials and conversations about them, and
 * custom cards with their versions (their numbers stay taken, and their pictures go with them: {@code cards.CustomCardImages}).
 */
public class DeckTrash implements TrashPolicy {

    @Override
    public List<Class<?>> permanentlyDeletable() {
        return List.of(StoredDeck.class, CustomCard.class);
    }

    @Override
    public Set<Class<?>> ownedOnDelete() {
        return Set.of(StoredDeckVersion.class, StoredLink.class, StoredTrial.class, StoredTalk.class, CustomCardVersion.class);
    }
}
