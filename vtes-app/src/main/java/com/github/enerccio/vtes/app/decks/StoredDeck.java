package com.github.enerccio.vtes.app.decks;

import com.github.enerccio.llm.commons.domain.model.OwnedEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Lob;
import jakarta.persistence.Table;

/** A deck of a user. Its cards are in its versions ({@link StoredDeckVersion}), the last of which is the deck as it is. */
@Entity
@Table(name = "decks")
public class StoredDeck extends OwnedEntity {

    static final int LENGTH = 255;

    @Column(nullable = false)
    private String name;

    /** Who made the deck, as the list says; not the user who keeps it. */
    @Column
    private String author;

    @Lob
    private String description;

    /** Words to find it by, separated by commas. */
    @Column
    private String tags;

    /** Every user may see, copy and play it; only the owner changes it. */
    @Column(nullable = false)
    private boolean shared;

    /** It lies built with cards of the owner's collection, which other decks then can't use. */
    @Column(nullable = false)
    private boolean built;

    /** The bots' plan for it (YAML, as in data/decks/plans), or null: a copy of a bundled deck has that deck's. */
    @Lob
    private String plan;

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getAuthor() {
        return author;
    }

    public void setAuthor(String author) {
        this.author = author;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public String getTags() {
        return tags;
    }

    public void setTags(String tags) {
        this.tags = tags;
    }

    public boolean isShared() {
        return shared;
    }

    public void setShared(boolean shared) {
        this.shared = shared;
    }

    public boolean isBuilt() {
        return built;
    }

    public void setBuilt(boolean built) {
        this.built = built;
    }

    public String getPlan() {
        return plan;
    }

    public void setPlan(String plan) {
        this.plan = plan;
    }

    /**
     * What the deck is called at the table and in the models' notes: its name with its owner's login, so that it is no other user's
     * and no bundled deck.
     */
    public String playingName() {
        return name + " (" + getOwner().getLogin() + ")";
    }
}
