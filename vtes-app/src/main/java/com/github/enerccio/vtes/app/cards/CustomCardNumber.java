package com.github.enerccio.vtes.app.cards;

import com.github.enerccio.llm.commons.domain.model.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

/** A number that was given to a custom card. The row stays when the card is gone: the number is never given again, and decks can name the card. */
@Entity
@Table(name = "custom_card_numbers")
public class CustomCardNumber extends BaseEntity {

    @Column(nullable = false, unique = true)
    private int number;

    /** The card's last name. */
    @Column(nullable = false)
    private String name;

    @Column(nullable = false)
    private boolean crypt;

    /** The id of the user who made the card. */
    @Column
    private Long madeBy;

    /** Whether it was ever published and shared: then its name is no secret. */
    @Column(nullable = false)
    private boolean seen;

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

    public Long getMadeBy() {
        return madeBy;
    }

    void setMadeBy(Long madeBy) {
        this.madeBy = madeBy;
    }

    public boolean isSeen() {
        return seen;
    }

    void setSeen(boolean seen) {
        this.seen = seen;
    }
}
