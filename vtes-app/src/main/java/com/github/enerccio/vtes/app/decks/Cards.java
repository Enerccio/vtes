package com.github.enerccio.vtes.app.decks;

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

    /** As text that VDB reads; the unknown cards stand at its end, as they were written. */
    public String text(String name, String author, String description, CardRegistry registry) {
        String text = DeckList.write(deck(name, registry), author, description, registry);
        return missing.isEmpty() ? text : text + "\n" + String.join("\n", missing) + "\n";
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
