package com.github.enerccio.vtes.engine;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/** The sets the cards were printed in, and the preconstructed decks ({@code sets.txt}, which scripts/sets.py writes from the CSVs). */
public final class CardSets {

    /** @param year of its release, empty for what has none (promos, print on demand) */
    public record CardSet(String code, String name, String year) {
    }

    /** A preconstructed deck: every card of the box with its count. */
    public record Precon(CardSet set, String name, Map<Integer, Integer> cards) {
        public String label() {
            return set.name() + ": " + name;
        }
    }

    private static final CardSets ALL = new CardSets();

    private final Map<String, CardSet> sets = new LinkedHashMap<>();
    private final List<Precon> precons = new ArrayList<>();
    private final Map<Integer, List<String>> of = new TreeMap<>();

    private CardSets() {
        try (InputStream in = CardSets.class.getResourceAsStream("/sets.txt")) {
            if (in == null) {
                throw new IllegalStateException("sets.txt is missing");
            }
            for (String line : new String(in.readAllBytes(), StandardCharsets.UTF_8).lines().toList()) {
                String[] f = line.split("\t", -1);
                switch (f[0]) {
                    case "S" -> sets.put(f[1], new CardSet(f[1], f[2], f[3]));
                    case "P" -> precons.add(new Precon(sets.get(f[1]), f[2], counts(f[3])));
                    case "C" -> of.put(Integer.valueOf(f[1]), f[2].isEmpty() ? List.of() : List.of(f[2].split(",")));
                    default -> { // the remark at the top
                    }
                }
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static Map<Integer, Integer> counts(String text) {
        Map<Integer, Integer> out = new TreeMap<>();
        for (String s : text.split(",")) {
            String[] f = s.split(":");
            out.put(Integer.valueOf(f[0]), Integer.valueOf(f[1]));
        }
        return out;
    }

    /** Every set, the oldest first. */
    public static List<CardSet> all() {
        return List.copyOf(ALL.sets.values());
    }

    /** Every preconstructed deck, by set. */
    public static List<Precon> precons() {
        return List.copyOf(ALL.precons);
    }

    /** The codes of the sets a card is in. */
    public static List<String> of(int card) {
        return ALL.of.getOrDefault(card, List.of());
    }

    /** The names of the sets a card is in. */
    public static List<String> names(int card) {
        return of(card).stream().map(c -> ALL.sets.get(c).name()).toList();
    }
}
