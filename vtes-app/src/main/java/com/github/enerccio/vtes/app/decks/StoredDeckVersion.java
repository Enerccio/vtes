package com.github.enerccio.vtes.app.decks;

import com.github.enerccio.llm.commons.domain.model.BaseEntity;
import com.github.enerccio.llm.commons.domain.traits.CleanupReference;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Lob;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

/** The cards of a deck at one save, numbered from 1. A version
 * changes only while the edit that began it goes on ({@link DeckService#edit}), but for its label; one that was tested never does. */
@Entity
@Table(name = "deck_versions")
public class StoredDeckVersion extends BaseEntity {

    /** Null only while the platform's cleanup removes both. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "deckId")
    @CleanupReference(CleanupReference.Policy.OWNED_BY)
    private StoredDeck deck;

    @Column(nullable = false)
    private int number;

    /** What the user calls it, or null. */
    @Column
    private String label;

    /** The cards, as {@link Cards} writes them. */
    @Lob
    private String crypt;

    @Lob
    private String library;

    @Lob
    private String missing;

    public StoredDeck getDeck() {
        return deck;
    }

    public void setDeck(StoredDeck deck) {
        this.deck = deck;
    }

    public int getNumber() {
        return number;
    }

    public void setNumber(int number) {
        this.number = number;
    }

    public String getLabel() {
        return label;
    }

    public void setLabel(String label) {
        this.label = label;
    }

    public Cards cards() {
        return Cards.of(crypt, library, missing);
    }

    void cards(Cards cards) {
        crypt = Cards.text(cards.crypt());
        library = Cards.text(cards.library());
        missing = String.join("\n", cards.missing());
    }
}
