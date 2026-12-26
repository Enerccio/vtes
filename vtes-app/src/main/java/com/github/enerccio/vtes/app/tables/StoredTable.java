package com.github.enerccio.vtes.app.tables;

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
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/** A table of several people. Its owner is its host. The game itself is a saved one ({@link com.github.enerccio.vtes.app.replay.SavedGames#ofTable}). */
@Entity
@Table(name = "game_tables")
public class StoredTable extends OwnedEntity {

    public enum State {
        /** People are sitting down. */
        GATHERING,
        PLAYING,
        /** Played to its end, or closed. */
        OVER
    }

    @Column(nullable = false)
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private State state = State.GATHERING;

    @Column
    private Date ended;

    /** How the game ended, null before. */
    @Column
    private String result;

    /** The hard to guess part of the link with which others sit down, null for none. */
    @Column
    private String token;

    /** The ids of the users who sit at it, or have sat there since the game began. */
    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "table_people", joinColumns = @JoinColumn(name = "tableId"))
    @Column(name = "userId", nullable = false)
    private Set<Long> people = new HashSet<>();

    @Lob
    @Column(nullable = false)
    private String sheet;

    /** What is left of the people's reserves, by seat. */
    @Lob
    @Column(nullable = false)
    private String reserves = "{}";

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

    public String getResult() {
        return result;
    }

    void over(String result) {
        state = State.OVER;
        ended = new Date();
        this.result = result == null || result.length() <= 255 ? result : result.substring(0, 254) + "\u2026";
        token = null;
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

    TableSheet sheet() {
        return TableSheet.read(sheet, TableSheet.class);
    }

    void sheet(TableSheet of) {
        this.sheet = TableSheet.write(of);
    }

    Map<Integer, Long> reserves() {
        Map<Integer, Long> out = new TreeMap<>();
        TableSheet.read(reserves, Map.class).forEach((k, v) -> out.put(Integer.valueOf(String.valueOf(k)), ((Number) v).longValue()));
        return out;
    }

    void reserves(Map<Integer, Long> of) {
        this.reserves = TableSheet.write(of);
    }
}
