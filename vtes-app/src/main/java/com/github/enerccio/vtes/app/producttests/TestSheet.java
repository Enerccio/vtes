package com.github.enerccio.vtes.app.producttests;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.github.enerccio.vtes.bots.draft.ProductRuns;
import com.github.enerccio.vtes.engine.draft.Boosters;
import com.github.enerccio.vtes.engine.draft.Cube;
import com.github.enerccio.vtes.engine.draft.Product;

import java.util.Map;

/**
 * What a test of a product is played with, as it was when it was made: the product and its cards may change afterwards.
 *
 * @param cube     the product when it is a cube, else null
 * @param boosters the product when it is boosters, else null
 * @param cards    the scripts of the custom cards in it, by number
 */
public record TestSheet(ProductRuns.Setup setup, Cube cube, Boosters boosters, Map<Integer, String> cards) {

    private static final ObjectMapper JSON = new ObjectMapper().configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);

    public TestSheet {
        cards = Map.copyOf(cards);
    }

    static TestSheet of(ProductRuns.Setup setup, Product product, Map<Integer, String> cards) {
        return switch (product) {
            case Cube c -> new TestSheet(setup, c, null, cards);
            case Boosters b -> new TestSheet(setup, null, b, cards);
        };
    }

    public Product product() {
        return cube == null ? boosters : cube;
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
            throw new IllegalStateException("the test can't be read: " + e.getOriginalMessage(), e);
        }
    }
}
