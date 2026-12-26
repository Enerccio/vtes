package com.github.enerccio.vtes.app.tournaments;

import com.github.enerccio.llm.commons.domain.model.OwnedEntity;
import com.github.enerccio.vtes.bots.event.Event;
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

/** A user's tournament. */
@Entity
@Table(name = "tournaments")
public class StoredTournament extends OwnedEntity {

    public enum State {
        /** Of several people, who are sitting down: it has a {@link Signup} and no sheet yet. */
        GATHERING,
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

    /** The hard to guess part of the link with which others take part, null for none. */
    @Column
    private String token;

    /** The ids of the users who take part in it, or have; its owner is always among them. */
    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "tournament_people", joinColumns = @JoinColumn(name = "tournamentId"))
    @Column(name = "userId", nullable = false)
    private Set<Long> people = new HashSet<>();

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
        people.retainAll(of);
        people.addAll(of);
    }

    /** Who has sat down, before it begins. */
    Signup signup() {
        return Sheet.read(sheet, Signup.class);
    }

    void signup(Signup of) {
        this.sheet = Sheet.write(of);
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
        if (s.several()) {
            Set<Integer> choosers = s.people();
            choosers.removeIf(x -> !p.afters().containsKey(x) && (p.gone().contains(x) || p.drawn().contains(x)));
            return new Event(s.plan(), choosers, p.results(), p.afters());
        }
        return new Event(s.plan(), s.person(), p.results(), p.after());
    }
}
