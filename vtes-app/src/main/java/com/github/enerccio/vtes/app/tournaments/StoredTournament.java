package com.github.enerccio.vtes.app.tournaments;

import com.github.enerccio.llm.commons.domain.model.OwnedEntity;
import com.github.enerccio.vtes.bots.event.Event;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Lob;
import jakarta.persistence.Table;

import java.util.Date;

/** A user's tournament. */
@Entity
@Table(name = "tournaments")
public class StoredTournament extends OwnedEntity {

    public enum State {
        /** Being played, waiting for its turn, or for the person's game. */
        RUNNING,
        /** Stopped by its user or by an error; it can be carried on. */
        STOPPED,
        FINISHED
    }

    @Column(nullable = false)
    private String name;

    /** Every user may look at it and replay its games. */
    @Column(nullable = false)
    private boolean shared;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private State state = State.RUNNING;

    /** When its last game ended, null before. */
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

    public boolean isShared() {
        return shared;
    }

    void setShared(boolean shared) {
        this.shared = shared;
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

    public Sheet sheet() {
        return Sheet.of(sheet);
    }

    void sheet(Sheet of) {
        this.sheet = of.json();
    }

    public Progress progress() {
        return Sheet.read(progress, Progress.class);
    }

    void progress(Progress of) {
        this.progress = Sheet.write(of);
    }

    /** The tournament as far as it is. */
    public Event event() {
        return event(sheet(), progress());
    }

    static Event event(Sheet s, Progress p) {
        return new Event(s.plan(), s.person(), p.results(), p.after());
    }
}
