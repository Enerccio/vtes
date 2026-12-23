package com.github.enerccio.vtes.app.decks;

import com.github.enerccio.llm.commons.domain.model.OwnedEntity;
import jakarta.persistence.Entity;
import jakarta.persistence.Lob;
import jakarta.persistence.Table;

/** The cards a user owns, with their counts; a user has one at most. */
@Entity
@Table(name = "collections")
public class StoredCollection extends OwnedEntity {

    /** The cards, as {@link Cards} writes them. */
    @Lob
    private String crypt;

    @Lob
    private String library;

    @Lob
    private String missing;

    public Cards cards() {
        return Cards.of(crypt, library, missing);
    }

    void cards(Cards cards) {
        crypt = Cards.text(cards.crypt());
        library = Cards.text(cards.library());
        missing = String.join("\n", cards.missing());
    }
}
