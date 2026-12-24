package com.github.enerccio.vtes.engine;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/** Every official card by name, also those without a script, the sets the cards were printed in with their rarity there, and the preconstructed decks ({@code sets.txt}, which scripts/sets.py writes from the CSVs). */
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

    /**
     * A card there is, whether it has a script or not.
     *
     * @param type  as the CSV writes it ("Political Action", "Action Modifier/Combat", "Vampire")
     * @param group of a crypt card, else empty
     * @param name  as the lists write it, with "(ADV)" behind an advanced vampire's
     */
    public record Official(int id, String type, String group, String name) {
        public boolean crypt() {
            return type.equals("Vampire") || type.equals("Imbued");
        }
    }

    /**
     * A card on the sheets of a set's boosters.
     *
     * @param times how often it is on its sheet as the set's list writes it ("2", "½"), empty for once or not said
     */
    public record Sheet(Rarity rarity, String times) {
        @Override
        public String toString() {
            return rarity.word() + (times.isEmpty() ? "" : ", " + times + " on the sheet");
        }
    }

    private static final CardSets ALL = new CardSets();

    private final Map<String, CardSet> sets = new LinkedHashMap<>();
    private final List<Precon> precons = new ArrayList<>();
    /** The sets of each card, and the sheets it is on there. */
    private final Map<Integer, Map<String, List<Sheet>>> of = new TreeMap<>();
    private final Map<Integer, Official> cards = new TreeMap<>();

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
                    case "C" -> {
                        int id = Integer.parseInt(f[1]);
                        of.put(id, printed(f[2]));
                        cards.put(id, new Official(id, f[3], f[4], f[5]));
                    }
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

    private static Map<String, List<Sheet>> printed(String text) {
        Map<String, List<Sheet>> out = new LinkedHashMap<>();
        for (String s : text.isEmpty() ? new String[0] : text.split(",")) {
            String[] f = s.split(":");
            out.put(f[0], f.length == 1 ? List.of() : List.of(f[1].split("/")).stream()
                    .map(r -> new Sheet(Rarity.of(r.charAt(0)).orElseThrow(), r.substring(1))).toList());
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

    /** Every official card. */
    public static Collection<Official> cards() {
        return Collections.unmodifiableCollection(ALL.cards.values());
    }

    /** The official card of an id, null when there is none. */
    public static Official card(int id) {
        return ALL.cards.get(id);
    }

    /** The codes of the sets a card is in. */
    public static List<String> of(int card) {
        return List.copyOf(ALL.of.getOrDefault(card, Map.of()).keySet());
    }

    /** On which sheets of a set a card is, nearly always one; none for a card that wasn't in its boosters, or not in the set. */
    public static List<Sheet> sheets(int card, String set) {
        return ALL.of.getOrDefault(card, Map.of()).getOrDefault(set, List.of());
    }

    /** The names of the sets a card is in. */
    public static List<String> names(int card) {
        return of(card).stream().map(c -> ALL.sets.get(c).name()).toList();
    }

    /** Where a card was printed and how rare it was there, for people: "Jyhad (rare, 2 on the sheet), Fifth Edition". Empty for a custom card. */
    public static String printed(int card) {
        return String.join(", ", of(card).stream().map(c -> {
            List<Sheet> sheets = sheets(card, c);
            return ALL.sets.get(c).name() + (sheets.isEmpty() ? "" : " (" + String.join("; ", sheets.stream().map(Sheet::toString).toList()) + ")");
        }).toList());
    }
}
