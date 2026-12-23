package com.github.enerccio.vtes.app.assistant;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.github.enerccio.llm.commons.domain.model.OwnedEntity;
import com.github.enerccio.llm.commons.domain.traits.CleanupReference;
import com.github.enerccio.vtes.app.decks.StoredDeck;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Lob;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

/** A user's conversation with the assistant about a deck, or a full review of a version of it. It is the user's alone, and goes with the deck. */
@Entity
@Table(name = "deck_talks")
public class StoredTalk extends OwnedEntity {

    private static final ObjectMapper JSON = new ObjectMapper().configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);

    public enum Kind { TALK, REVIEW }

    /** The deck, null for a bundled one. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "deckId")
    @CleanupReference(CleanupReference.Policy.OWNED_BY)
    private StoredDeck deck;

    /** The name of the bundled deck, null for a user's. */
    @Column
    private String bundled;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Kind kind = Kind.TALK;

    /** Of a review: the version of the deck, 0 for a bundled one. */
    @Column(nullable = false)
    private int version;

    /** Of a review: {@link com.github.enerccio.vtes.app.decks.Cards#fingerprint} of the cards. */
    @Column
    private String cards;

    /** Of a review: who wrote it, for people. */
    @Column
    private String model;

    /** Of a review: its text in Markdown, once it is handed in. */
    @Lob
    private String report;

    /** The {@link Talk} as JSON. */
    @Lob
    private String content;

    public StoredDeck getDeck() {
        return deck;
    }

    public void setDeck(StoredDeck deck) {
        this.deck = deck;
    }

    public String getBundled() {
        return bundled;
    }

    public void setBundled(String bundled) {
        this.bundled = bundled;
    }

    public Kind getKind() {
        return kind;
    }

    public void setKind(Kind kind) {
        this.kind = kind;
    }

    public int getVersion() {
        return version;
    }

    public void setVersion(int version) {
        this.version = version;
    }

    public String getCards() {
        return cards;
    }

    public void setCards(String cards) {
        this.cards = cards;
    }

    public String getModel() {
        return model;
    }

    public void setModel(String model) {
        this.model = model;
    }

    public String getReport() {
        return report;
    }

    public void setReport(String report) {
        this.report = report;
    }

    public Talk talk() {
        try {
            return content == null ? Talk.EMPTY : JSON.readValue(content, Talk.class);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("the conversation can't be read: " + e.getOriginalMessage(), e);
        }
    }

    void talk(Talk talk) {
        try {
            content = JSON.writeValueAsString(talk);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException(e);
        }
    }
}
