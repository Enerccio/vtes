package com.github.enerccio.vtes.app.drafts;

import com.github.enerccio.llm.commons.domain.model.OwnedEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Lob;
import jakarta.persistence.Table;

import java.util.Date;

/** A draft, of the user who began it. */
@Entity
@Table(name = "drafts")
public class StoredDraft extends OwnedEntity {

    public enum State {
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
