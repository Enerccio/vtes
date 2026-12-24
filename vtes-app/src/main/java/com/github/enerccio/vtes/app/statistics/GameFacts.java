package com.github.enerccio.vtes.app.statistics;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.util.List;

/**
 * What a saved game tells of each of its seats, found by playing it through once more ({@link GameFactsReader}). A round is as many turns as the game
 * had seats at its beginning.
 *
 * @param key     by which it is known whether this is still of the same save, cards and engine
 * @param why     why it could not be played through, or what stopped it; null otherwise
 * @param turns   the turn it ended on
 * @param scripts it was saved with the card scripts of today
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record GameFacts(String key, State state, String why, int turns, boolean scripts, List<Seat> seats) {

    public enum State {
        /** Played to its end. */
        ENDED,
        /** Played to its last turn with more than one still in. */
        LIMIT,
        /** The person was ousted, and the rest of it was not played. */
        LEFT,
        /** Saved in the middle. */
        UNFINISHED,
        /** A card's text stopped it. */
        STOPPED,
        /** Its answers don't fit the cards and rules of today. */
        LOST;

        /** Whether the result of every seat is known. */
        public boolean whole() {
            return this == ENDED || this == LIMIT;
        }
    }

    public enum End {
        /** The last one in. */
        LAST,
        /** Still in when the game ended or was left. */
        IN,
        OUSTED,
        WITHDREW
    }

    /**
     * @param vp      its victory points, without the half point for being in at the time limit
     * @param out     the round it was ousted or withdrew in, 0 when it was not
     * @param by      the seat that was its predator when it was ousted, -1 for none
     * @param pool    its pool at the end of each round it was still in
     * @param crypt   its own crypt cards that were drawn; {@code played} is how many came into play
     * @param library its own library cards that came to its hand
     */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Seat(double vp, End end, int out, int by, List<Integer> pool, List<Use> crypt, List<Use> library) {
    }

    /**
     * What became of the copies of a card.
     *
     * @param lost discarded, or lost from the hand some other way
     * @param kept still in the hand at the end, or among the uncontrolled
     */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Use(int card, int drawn, int played, int lost, int kept) {
    }
}
