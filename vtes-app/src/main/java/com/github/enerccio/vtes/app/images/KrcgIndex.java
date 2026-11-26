package com.github.enerccio.vtes.app.images;

import com.fasterxml.jackson.core.JsonFactory;
import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.core.JsonToken;

import java.io.IOException;
import java.io.InputStream;
import java.util.HashMap;
import java.util.Map;

/**
 * Reads the image URL of each card from KRCG's card data ({@code vtes.json}: an array of card objects with {@code id}
 * and {@code url}). Streamed, keeping only those two fields: the file is about 10 MB, mostly translations and rulings.
 */
public final class KrcgIndex {

    private KrcgIndex() {
    }

    /** Card id → image URL, for every card that has one. */
    public static Map<Integer, String> imageUrls(InputStream json) throws IOException {
        Map<Integer, String> out = new HashMap<>();
        try (JsonParser p = new JsonFactory().createParser(json)) {
            if (p.nextToken() != JsonToken.START_ARRAY) {
                throw new IOException("KRCG card data is not an array");
            }
            while (p.nextToken() == JsonToken.START_OBJECT) {
                Integer id = null;
                String url = null;
                while (p.nextToken() == JsonToken.FIELD_NAME) {
                    String field = p.currentName();
                    JsonToken value = p.nextToken();
                    if ("id".equals(field) && value == JsonToken.VALUE_NUMBER_INT) {
                        id = p.getIntValue();
                    } else if ("url".equals(field) && value == JsonToken.VALUE_STRING) {
                        url = p.getText();
                    } else {
                        p.skipChildren();
                    }
                }
                if (id != null && url != null && !url.isBlank()) {
                    out.put(id, url);
                }
            }
        }
        return out;
    }
}
