package com.github.enerccio.vtes.app.cards;

import com.github.enerccio.llm.commons.domain.model.OwnedEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Lob;
import jakarta.persistence.Table;

/**
 * A card a user made: the draft they work on. What decks and other users have is its last published version ({@link CustomCardVersion}); only
 * the owner is given this object, as the draft is theirs alone.
 */
@Entity
@Table(name = "custom_cards")
public class CustomCard extends OwnedEntity {

    /** The card's id in scripts, decks and games, from {@code CustomChecks.FIRST_ID} up; never the row's id. */
    @Column(nullable = false, unique = true)
    private int number;

    /** The name in the draft. */
    @Column(nullable = false)
    private String name;

    /** Which part of a deck it belongs to; fixed once a version is published. */
    @Column(nullable = false)
    private boolean crypt;

    /** Every user may see, copy and use its published version. */
    @Column(nullable = false)
    private boolean shared;

    /** The script being written, whatever state it is in. */
    @Lob
    private String draft;

    /** The look that goes with it ({@link Look#json}). */
    @Lob
    private String draftLook;

    /** The art that goes with it ({@link CustomCardImages}), or null. */
    @Column
    private String draftArt;

    /** The designer's own words. */
    @Lob
    private String notes;

    /** The number of the card it began as a copy of, official or custom, or null. */
    @Column
    private Integer copiedFrom;

    public int getNumber() {
        return number;
    }

    void setNumber(int number) {
        this.number = number;
    }

    public String getName() {
        return name;
    }

    void setName(String name) {
        this.name = name;
    }

    public boolean isCrypt() {
        return crypt;
    }

    void setCrypt(boolean crypt) {
        this.crypt = crypt;
    }

    public boolean isShared() {
        return shared;
    }

    void setShared(boolean shared) {
        this.shared = shared;
    }

    public String getDraft() {
        return draft;
    }

    void setDraft(String draft) {
        this.draft = draft;
    }

    public Look look() {
        return Look.of(draftLook);
    }

    void look(Look look) {
        draftLook = look.json();
    }

    public String getDraftArt() {
        return draftArt;
    }

    void setDraftArt(String draftArt) {
        this.draftArt = draftArt;
    }

    public String getNotes() {
        return notes;
    }

    void setNotes(String notes) {
        this.notes = notes;
    }

    public Integer getCopiedFrom() {
        return copiedFrom;
    }

    void setCopiedFrom(Integer copiedFrom) {
        this.copiedFrom = copiedFrom;
    }
}
