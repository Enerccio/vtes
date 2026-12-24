package com.github.enerccio.vtes.app.cards;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;

/**
 * What a card's picture shows of its set, as far as the card's look asks for it. A published version keeps its own, so a set can be changed and
 * renumbered without changing a published picture.
 *
 * @param number the card's number as it is printed, or null
 * @param symbol the set's symbol ({@link CustomCardImages#symbol}), or null
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record Printed(String number, String symbol) {

    public static final Printed NONE = new Printed(null, null);
    private static final ObjectMapper JSON = new ObjectMapper();

    /** What a card with this look shows at this place of a set, null for no set. */
    static Printed of(Look look, Place place) {
        Look.Print p = look.print();
        return place == null || p == null ? NONE : new Printed(p.shows(p.number()) ? place.printed() : null, p.shows(p.symbol()) ? place.symbol() : null);
    }

    /** As kept in the database, null for nothing. */
    String json() {
        try {
            return equals(NONE) ? null : JSON.writeValueAsString(this);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException(e);
        }
    }

    static Printed of(String json) {
        try {
            return json == null || json.isBlank() ? NONE : JSON.readValue(json, Printed.class);
        } catch (JsonProcessingException e) {
            return NONE;
        }
    }
}
