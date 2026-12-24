package com.github.enerccio.vtes.dsl.catalog;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/**
 * The words that a parameter takes, as the engine knows them.
 *
 * @param what   what such a word is, for people: "a phase", "a counter's name, of your choice"
 * @param words  each word with what it means, which is empty where the word says it
 * @param closed nothing but these words works; otherwise they are the usual ones, or, when there are none, the text is free
 */
public record Values(String what, Map<String, String> words, boolean closed) {

    /** Only these, given as word and meaning in turn. */
    static Values only(String what, String... words) {
        return new Values(what, map(words), true);
    }

    /** These are the usual ones, and others work too. */
    static Values usually(String what, String... words) {
        return new Values(what, map(words), false);
    }

    /** Whatever one likes. */
    static Values free(String what) {
        return new Values(what, Map.of(), false);
    }

    /** These and more of the same sort. */
    Values and(String... more) {
        Map<String, String> all = new LinkedHashMap<>(words);
        all.putAll(map(more));
        return new Values(what, Collections.unmodifiableMap(all), closed);
    }

    public Set<String> names() {
        return words.keySet();
    }

    private static Map<String, String> map(String... words) {
        Map<String, String> out = new LinkedHashMap<>();
        for (int i = 0; i < words.length; i += 2) {
            out.put(words[i], words[i + 1]);
        }
        return Collections.unmodifiableMap(out);
    }
}
