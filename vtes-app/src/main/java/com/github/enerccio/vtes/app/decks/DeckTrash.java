package com.github.enerccio.vtes.app.decks;

import com.github.enerccio.llm.commons.domain.service.TrashPolicy;
import com.github.enerccio.vtes.app.assistant.StoredTalk;
import com.github.enerccio.vtes.app.cards.CustomCard;
import com.github.enerccio.vtes.app.cards.CustomCardVersion;
import com.github.enerccio.vtes.app.cards.CustomSet;
import com.github.enerccio.vtes.app.players.ComputerPlayer;
import com.github.enerccio.vtes.app.players.PlayerMemory;
import com.github.enerccio.vtes.app.products.StoredProduct;
import com.github.enerccio.vtes.app.trials.StoredTrial;

import java.util.List;
import java.util.Set;

/**
 * What the platform's trash may delete for good: decks, with their versions, links and everybody's trials and conversations about them, and
 * custom cards with their versions (their numbers stay taken, and their pictures go with them: {@code cards.CustomCardImages}), sets of these without their cards, computer
 * players with everything they remember, and products for drafts.
 */
public class DeckTrash implements TrashPolicy {

    @Override
    public List<Class<?>> permanentlyDeletable() {
        return List.of(StoredDeck.class, CustomCard.class, CustomSet.class, ComputerPlayer.class, StoredProduct.class);
    }

    @Override
    public Set<Class<?>> ownedOnDelete() {
        return Set.of(StoredDeckVersion.class, StoredLink.class, StoredTrial.class, StoredTalk.class, CustomCardVersion.class, PlayerMemory.class);
    }
}
