package com.github.enerccio.vtes.app.decks;

import com.github.enerccio.vtes.dsl.ir.Ir;
import com.github.enerccio.vtes.engine.CardRegistry;
import com.github.enerccio.vtes.engine.Deck;
import com.github.enerccio.vtes.engine.DeckList;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * The cards of a deck: VEKN card ids with their counts.
 *
 * @param missing lines of the list that name no card the app knows, as written ("2x Name"); a deck with one can't be played
 */
public record Cards(Map<Integer, Integer> crypt, Map<Integer, Integer> library, List<String> missing) {

    public static final Cards NONE = new Cards(Map.of(), Map.of(), List.of());

    public Cards {
        crypt = Collections.unmodifiableMap(new TreeMap<>(crypt));
        library = Collections.unmodifiableMap(new TreeMap<>(library));
        missing = List.copyOf(missing);
    }

    public static Cards of(Deck deck, List<String> missing) {
        return new Cards(counts(deck.crypt()), counts(deck.library()), missing);
    }

    /** The cards of a list; the lines that name none are kept as missing. */
    public static Cards of(DeckList list) {
        return of(list.deck(), list.lines().stream().filter(l -> l.card() == null).map(l -> l.count() + "x " + l.written()).toList());
    }

    /** As a deck to play, of the cards that have a script; {@link #problem} says whether that is all of them. */
    public Deck deck(String name, CardRegistry registry) {
        return new Deck(name, all(crypt, registry), all(library, registry));
    }

    /** Every known card with its count. */
    public Map<Integer, Integer> all() {
        Map<Integer, Integer> out = new TreeMap<>(crypt);
        out.putAll(library);
        return out;
    }

    /** How many copies of a card there are. */
    public int count(int card) {
        return crypt.getOrDefault(card, library.getOrDefault(card, 0));
    }

    /** How many known cards there are, copies counted. */
    public int size() {
        return all().values().stream().mapToInt(n -> n).sum();
    }

    /** With {@code by} more copies of a card, or fewer; never less than none. */
    public Cards with(Ir.CardProgram card, int by) {
        Map<Integer, Integer> of = new TreeMap<>(card.traits().crypt() ? crypt : library);
        int n = Math.max(0, of.getOrDefault(card.id(), 0) + by);
        if (n == 0) {
            of.remove(card.id());
        } else {
            of.put(card.id(), n);
        }
        return card.traits().crypt() ? new Cards(of, library, missing) : new Cards(crypt, of, missing);
    }

    /** Without the first unknown line that reads so. */
    public Cards without(String line) {
        List<String> left = new ArrayList<>(missing);
        left.remove(line);
        return new Cards(crypt, library, left);
    }

    /** Both together. */
    public Cards plus(Cards other) {
        List<String> lines = new ArrayList<>(missing);
        lines.addAll(other.missing);
        return new Cards(sum(crypt, other.crypt), sum(library, other.library), lines);
    }

    private static Map<Integer, Integer> sum(Map<Integer, Integer> a, Map<Integer, Integer> b) {
        Map<Integer, Integer> out = new TreeMap<>(a);
        b.forEach((card, n) -> out.merge(card, n, Integer::sum));
        return out;
    }

    /** What changed since an earlier version, card by card ("+2 Villein"); what came in first. */
    public List<String> since(Cards before, CardRegistry registry) {
        Map<Integer, Integer> change = new TreeMap<>(all());
        before.all().forEach((card, n) -> change.merge(card, -n, Integer::sum));
        List<String> in = new ArrayList<>();
        List<String> out = new ArrayList<>();
        change.forEach((card, n) -> {
            String name = registry.find(card).map(p -> p.name() + (p.traits().advanced() ? " (ADV)" : "")).orElse("card " + card);
            if (n != 0) {
                (n > 0 ? in : out).add((n > 0 ? "+" : "\u2212") + Math.abs(n) + " " + name);
            }
        });
        in.addAll(out);
        return in;
    }

    /** As text that VDB reads; the unknown cards stand at its end, as they were written. */
    public String text(String name, String author, String description, CardRegistry registry) {
        String text = DeckList.write(deck(name, registry), author, description, registry);
        return missing.isEmpty() ? text : text + "\n" + String.join("\n", missing) + "\n";
    }

    /** The same for the same cards only: by it something known of a deck is told from what was known before a change. */
    public String fingerprint() {
        try {
            byte[] hash = java.security.MessageDigest.getInstance("SHA-256")
                    .digest((text(crypt) + "|" + text(library)).getBytes(java.nio.charset.StandardCharsets.UTF_8));
            return java.util.HexFormat.of().formatHex(hash, 0, 16);
        } catch (java.security.NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Why the deck can't be played, or null when it can. */
    public String problem(CardRegistry registry) {
        long unscripted = java.util.stream.Stream.concat(crypt.keySet().stream(), library.keySet().stream())
                .filter(id -> registry.find(id).isEmpty()).count() + missing.size();
        if (unscripted > 0) {
            return unscripted == 1 ? "a card is not known" : unscripted + " cards are not known";
        }
        return crypt.isEmpty() ? "no crypt" : library.isEmpty() ? "no library" : null;
    }

    private static List<Integer> all(Map<Integer, Integer> cards, CardRegistry registry) {
        List<Integer> out = new ArrayList<>();
        cards.forEach((id, n) -> {
            if (registry.find(id).isPresent()) {
                out.addAll(Collections.nCopies(n, id));
            }
        });
        return out;
    }

    private static Map<Integer, Integer> counts(List<Integer> cards) {
        Map<Integer, Integer> n = new TreeMap<>();
        cards.forEach(c -> n.merge(c, 1, Integer::sum));
        return n;
    }

    /** As kept in the database: {@code id:count} separated by commas. */
    static String text(Map<Integer, Integer> cards) {
        return String.join(",", cards.entrySet().stream().map(e -> e.getKey() + ":" + e.getValue()).toList());
    }

    static Cards of(String crypt, String library, String missing) {
        return new Cards(read(crypt), read(library), missing == null || missing.isEmpty() ? List.of() : missing.lines().toList());
    }

    private static Map<Integer, Integer> read(String text) {
        Map<Integer, Integer> out = new TreeMap<>();
        if (text != null && !text.isEmpty()) {
            for (String s : text.split(",")) {
                String[] f = s.split(":");
                out.put(Integer.valueOf(f[0]), Integer.valueOf(f[1]));
            }
        }
        return out;
    }
}
