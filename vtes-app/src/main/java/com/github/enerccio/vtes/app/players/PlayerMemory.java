package com.github.enerccio.vtes.app.players;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.github.enerccio.llm.commons.domain.model.OwnedEntity;
import com.github.enerccio.llm.commons.domain.traits.CleanupReference;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Lob;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

/**
 * What a computer player remembers of its games with one user, who is the owner of the row and the only one it is shown to and used for: whoever made the
 * player doesn't see what it noted at another user's table.
 */
@Entity
@Table(name = "player_memories")
public class PlayerMemory extends OwnedEntity {

    private static final ObjectMapper JSON = new ObjectMapper().configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);

    /** Null only while the platform's cleanup removes both. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "playerId")
    @CleanupReference(CleanupReference.Policy.OWNED_BY)
    private ComputerPlayer player;

    /** It writes down what it learned after each game. */
    @Column(nullable = false)
    private boolean learning = true;

    /** The {@link Memory} as JSON. */
    @Lob
    private String content;

    public ComputerPlayer getPlayer() {
        return player;
    }

    void setPlayer(ComputerPlayer player) {
        this.player = player;
    }

    public boolean isLearning() {
        return learning;
    }

    void setLearning(boolean learning) {
        this.learning = learning;
    }

    public Memory memory() {
        try {
            return content == null ? Memory.EMPTY : JSON.readValue(content, Memory.class);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("The memory " + getUuid() + " can't be read"); // the cause would quote it
        }
    }

    void memory(Memory memory) {
        try {
            content = JSON.writeValueAsString(memory);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("The memory " + getUuid() + " can't be written");
        }
    }
}
