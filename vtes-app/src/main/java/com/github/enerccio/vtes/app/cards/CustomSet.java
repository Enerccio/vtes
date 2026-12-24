package com.github.enerccio.vtes.app.cards;

import com.github.enerccio.llm.commons.domain.model.OwnedEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

/**
 * A set of a user's own cards. Which cards are in it, in which order and how rare, stands with the cards ({@link CustomCard#getSet}). A set in the
 * trash is as if its cards were in none; they are in it again when it comes back.
 */
@Entity
@Table(name = "custom_card_sets")
public class CustomSet extends OwnedEntity {

    /** How a number is written when the set has no format of its own. */
    public static final String FORMAT = "{position}/{total}";

    @Column(nullable = false)
    private String name;

    /** A few letters for lists, or null. */
    @Column
    private String abbreviation;

    /** With {@code {position}} and {@code {total}}, null for {@link #FORMAT}. */
    @Column
    private String format;

    /** Its symbol ({@link CustomCardImages#symbol}), or null. */
    @Column
    private String symbol;

    /** Every user may see the set, with those of its cards that they may see. */
    @Column(nullable = false)
    private boolean shared;

    public String getName() {
        return name;
    }

    void setName(String name) {
        this.name = name;
    }

    public String getAbbreviation() {
        return abbreviation;
    }

    void setAbbreviation(String abbreviation) {
        this.abbreviation = abbreviation;
    }

    public String getFormat() {
        return format;
    }

    void setFormat(String format) {
        this.format = format;
    }

    public String getSymbol() {
        return symbol;
    }

    void setSymbol(String symbol) {
        this.symbol = symbol;
    }

    public boolean isShared() {
        return shared;
    }

    void setShared(boolean shared) {
        this.shared = shared;
    }

    /** The number of a card as it is printed. */
    public String number(int position, int total) {
        return (format == null ? FORMAT : format).replace("{position}", String.valueOf(position)).replace("{total}", String.valueOf(total));
    }
}
