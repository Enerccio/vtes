package com.github.enerccio.vtes.app.drafts;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.github.enerccio.vtes.app.replay.Bot;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;
import java.util.stream.IntStream;

/**
 * What a draft is made of, as it was when it began: nothing in it changes with the product or its cards afterwards.
 *
 * @param product  the id of the product it was opened from ({@link com.github.enerccio.vtes.app.products.Products})
 * @param opened   what the product was called
 * @param expected the cards of the product by how many of them were to be expected
 * @param boosters by seat, those it opens
 * @param pods     who drafts together, in the order they sit
 * @param seconds  for a pick, 0 for as long as one likes
 * @param effects  draft effects can be used
 * @param cards    the scripts of the custom cards in the product, by number
 * @param shared   several people began it together, however many of them are left
 */
public record DraftSheet(String product, String opened, Map<Integer, Double> expected, List<List<List<Integer>>> boosters, List<List<Integer>> pods, List<Seat> seats, int seconds, boolean effects,
                         long seed, Map<Integer, String> cards, boolean shared) {

    static final ObjectMapper JSON = new ObjectMapper().configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);

    /**
     * Who drafts.
     *
     * @param user  the id of the user who sits there, null for a computer player
     * @param bot   who plays the computer player's games, null for a user
     * @param named the uuid of the computer player with that name, or null
     */
    public record Seat(String name, Long user, Bot bot, String named) {
    }

    public DraftSheet {
        expected = new TreeMap<>(expected);
        boosters = List.copyOf(boosters);
        pods = List.copyOf(pods);
        seats = List.copyOf(seats);
        cards = Map.copyOf(cards);
    }

    /** The same draft with somebody else on a seat. */
    DraftSheet with(int seat, Seat of) {
        List<Seat> all = new ArrayList<>(seats);
        all.set(seat, of);
        return new DraftSheet(product, opened, expected, boosters, pods, all, seconds, effects, seed, cards, shared);
    }

    /** Where a user sits, -1 for nowhere. */
    public int seat(Long user) {
        return IntStream.range(0, seats.size()).filter(s -> seats.get(s).user != null && Objects.equals(seats.get(s).user, user)).findFirst().orElse(-1);
    }

    /** How many cards each gets. */
    public int each() {
        return boosters.getFirst().stream().mapToInt(List::size).sum();
    }

    static String write(Object of) {
        try {
            return JSON.writeValueAsString(of);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException(e);
        }
    }

    static <T> T read(String json, Class<T> type) {
        try {
            return JSON.readValue(json, type);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("the draft can't be read: " + e.getOriginalMessage(), e);
        }
    }
}
