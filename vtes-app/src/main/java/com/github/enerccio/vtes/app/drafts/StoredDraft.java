package com.github.enerccio.vtes.app.drafts;

import com.github.enerccio.llm.commons.domain.model.OwnedEntity;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Lob;
import jakarta.persistence.Table;

import java.util.Date;
import java.util.HashSet;
import java.util.Set;

/** A draft. Its owner is its host, one of the people who sit in it. */
@Entity
@Table(name = "drafts")
public class StoredDraft extends OwnedEntity {

    public enum State {
        /** People are sitting down, and no booster is opened yet. */
        GATHERING,
        /** Cards are being picked. */
        PICKING,
        /** All cards are taken: decks are built and played. */
        DRAFTED
    }

    @Column(nullable = false)
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private State state = State.PICKING;

    /** When the last card was taken, null before. */
    @Column
    private Date ended;

    /** The hard to guess part of the link with which others sit down, null for none. */
    @Column
    private String token;

    /** The ids of the users who sit in it. */
    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "draft_people", joinColumns = @JoinColumn(name = "draftId"))
    @Column(name = "userId", nullable = false)
    private Set<Long> people = new HashSet<>();

    /** A {@link DraftPlan} until it begins, a {@link DraftSheet} from then on. */
    @Lob
    @Column(nullable = false)
    private String sheet;

    @Lob
    @Column(nullable = false)
    private String progress;

    public String getName() {
        return name;
    }

    void setName(String name) {
        this.name = name;
    }

    public State getState() {
        return state;
    }

    void setState(State state) {
        this.state = state;
    }

    public Date getEnded() {
        return ended;
    }

    void setEnded(Date ended) {
        this.ended = ended;
    }

    public String getToken() {
        return token;
    }

    void setToken(String token) {
        this.token = token;
    }

    public Set<Long> people() {
        return Set.copyOf(people);
    }

    void people(Set<Long> of) {
        if (!people.equals(of)) {
            people.retainAll(of);
            people.addAll(of);
        }
    }

    DraftPlan plan() {
        return DraftSheet.read(sheet, DraftPlan.class);
    }

    void plan(DraftPlan of) {
        this.sheet = DraftSheet.write(of);
    }

    DraftSheet sheet() {
        return DraftSheet.read(sheet, DraftSheet.class);
    }

    void sheet(DraftSheet of) {
        this.sheet = DraftSheet.write(of);
    }

    DraftProgress progress() {
        return DraftSheet.read(progress, DraftProgress.class);
    }

    void progress(DraftProgress of) {
        this.progress = DraftSheet.write(of);
    }
}
