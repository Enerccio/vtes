package com.github.enerccio.vtes.app.trials;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.github.enerccio.llm.commons.domain.model.OwnedEntity;
import com.github.enerccio.llm.commons.domain.traits.CleanupReference;
import com.github.enerccio.vtes.app.decks.StoredDeck;
import com.github.enerccio.vtes.bots.DeckTrial;
import com.github.enerccio.vtes.bots.TrialReport;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Lob;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

/** A trial a user asked for, and its report once it is over. It belongs to the user who ran it and goes with the deck. */
@Entity
@Table(name = "deck_trials")
public class StoredTrial extends OwnedEntity {

    private static final ObjectMapper JSON = new ObjectMapper().configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);

    public enum State {
        /** Waiting or being played. */
        OPEN,
        FINISHED,
        /** Stopped before its last game; its report is of the games until then. */
        STOPPED
    }

    /** The deck, null for a bundled one. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "deckId")
    @CleanupReference(CleanupReference.Policy.OWNED_BY)
    private StoredDeck deck;

    /** The name of the bundled deck, null for a user's. */
    @Column
    private String bundled;

    /** The version of the deck, 0 for a bundled one. */
    @Column(nullable = false)
    private int version;

    /** The version it was compared with, or null. */
    @Column
    private Integer against;

    /** Of a trial of a change nobody has saved: what it changes in the version, for people; its first deck has the change, its other hasn't. */
    @Column(length = 2000)
    private String proposal;

    /** {@link com.github.enerccio.vtes.app.decks.Cards#fingerprint} of the version's cards. */
    @Column(nullable = false)
    private String cards;

    /** The decks it played against, for people. */
    @Column(nullable = false)
    private String field;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private DeckTrial.Bot bot;

    /** How many games were asked for. */
    @Column(nullable = false)
    private int games;

    @Column(nullable = false)
    private long seed;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private State state = State.OPEN;

    /** The {@link TrialReport} as JSON. */
    @Lob
    private String report;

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

    public int getVersion() {
        return version;
    }

    public void setVersion(int version) {
        this.version = version;
    }

    public Integer getAgainst() {
        return against;
    }

    public void setAgainst(Integer against) {
        this.against = against;
    }

    public String getProposal() {
        return proposal;
    }

    public void setProposal(String proposal) {
        this.proposal = proposal;
    }

    /** Whether two lists were played against each other. */
    public boolean pairs() {
        return against != null || proposal != null;
    }

    public String getCards() {
        return cards;
    }

    public void setCards(String cards) {
        this.cards = cards;
    }

    public String getField() {
        return field;
    }

    public void setField(String field) {
        this.field = field;
    }

    public DeckTrial.Bot getBot() {
        return bot;
    }

    public void setBot(DeckTrial.Bot bot) {
        this.bot = bot;
    }

    public int getGames() {
        return games;
    }

    public void setGames(int games) {
        this.games = games;
    }

    public long getSeed() {
        return seed;
    }

    public void setSeed(long seed) {
        this.seed = seed;
    }

    public State getState() {
        return state;
    }

    /** What it found; null while it is open. */
    public TrialReport report() {
        try {
            return report == null ? null : JSON.readValue(report, TrialReport.class);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("the report of the trial can't be read: " + e.getOriginalMessage(), e);
        }
    }

    void end(State state, TrialReport report) {
        try {
            this.state = state;
            this.report = JSON.writeValueAsString(report);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException(e);
        }
    }
}
