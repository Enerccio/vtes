package com.github.enerccio.vtes.app.players;

import com.github.enerccio.llm.commons.domain.model.OwnedEntity;
import com.github.enerccio.vtes.app.replay.Bot;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;

/** A computer player with a name, made by a user. One played by a model remembers its games ({@link PlayerMemory}). */
@Entity
@Table(name = "computer_players")
public class ComputerPlayer extends OwnedEntity {

    @Column(nullable = false)
    private String name;

    /** Who decides for it. */
    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Bot bot = Bot.RULES;

    /** The uuid of the AI that plays it, for {@link Bot#LOCAL}. The AI may be gone, or not be there for another user. */
    @Column
    private String ai;

    /** How it likes to play, in its owner's words, or null. */
    @Column
    private String manner;

    /** Every user may play with it; only the owner changes it. */
    @Column(nullable = false)
    private boolean shared;

    public String getName() {
        return name;
    }

    void setName(String name) {
        this.name = name;
    }

    public Bot getBot() {
        return bot;
    }

    void setBot(Bot bot) {
        this.bot = bot;
    }

    public String getAi() {
        return ai;
    }

    void setAi(String ai) {
        this.ai = ai;
    }

    public String getManner() {
        return manner;
    }

    void setManner(String manner) {
        this.manner = manner;
    }

    public boolean isShared() {
        return shared;
    }

    void setShared(boolean shared) {
        this.shared = shared;
    }
}
