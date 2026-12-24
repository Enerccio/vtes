package com.github.enerccio.vtes.app.decks;

import com.github.enerccio.vtes.dsl.ir.Ir;
import com.github.enerccio.vtes.engine.CardNames;
import com.github.enerccio.vtes.engine.CardRegistry;
import com.github.enerccio.vtes.engine.CardSets;
import com.github.enerccio.vtes.engine.Deck;
import com.github.enerccio.vtes.engine.DeckList;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * The cards of a deck: VEKN card ids with their counts, also of official cards that have no script yet, and the numbers of custom cards.
 *
 * @param missing lines of the list that name no card there is, as written ("2x Name"); a deck with one can't be played
 */
public record Cards(Map<Integer, Integer> crypt, Map<Integer, Integer> library, List<String> missing) {

    private static final Pattern LINE = Pattern.compile("(\\d{1,4})x (.+)");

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
        Cards out = of(list.deck(), list.lines().stream().filter(DeckList.Line::unknown).map(l -> l.count() + "x " + l.written()).toList());
        for (DeckList.Line l : list.lines()) {
            if (l.unscripted() != null) {
                out = out.with(l.unscripted(), l.count());
            }
        }
        return out;
    }

    /** As a deck to play, of the cards that have a script; {@link #problem} says whether that is all of them. */
    public Deck deck(String name, CardRegistry registry) {
        return new Deck(name, all(crypt, registry), all(library, registry));
    }

    /** With the cards that have no script too, as they count for the rules of decks. */
    public Deck whole(String name) {
        return new Deck(name, copies(crypt), copies(library));
    }

    private static List<Integer> copies(Map<Integer, Integer> cards) {
        return cards.entrySet().stream().flatMap(e -> Collections.nCopies(e.getValue(), e.getKey()).stream()).toList();
    }

    /** The cards that have no script yet, with their counts. */
    public Map<CardSets.Official, Integer> unscripted(CardRegistry registry) {
        Map<CardSets.Official, Integer> out = new LinkedHashMap<>();
        all().forEach((id, n) -> {
            if (registry.find(id).isEmpty() && CardSets.card(id) != null) {
                out.put(CardSets.card(id), n);
            }
        });
        return out;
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
        return with(card.id(), card.traits().crypt(), by);
    }

    /** The same by the id of an official card, or of any card the deck has already; another one changes nothing. */
    public Cards with(int card, int by) {
        CardSets.Official o = CardSets.card(card);
        return o == null && count(card) == 0 ? this : with(card, o == null ? crypt.containsKey(card) : o.crypt(), by);
    }

    private Cards with(int card, boolean inCrypt, int by) {
        Map<Integer, Integer> of = new TreeMap<>(inCrypt ? crypt : library);
        int n = Math.max(0, of.getOrDefault(card, 0) + by);
        if (n == 0) {
            of.remove(card);
        } else {
            of.put(card, n);
        }
        return inCrypt ? new Cards(of, library, missing) : new Cards(crypt, of, missing);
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

    /** The numbers of the custom cards in it. */
    public Set<Integer> custom() {
        return Stream.concat(crypt.keySet().stream(), library.keySet().stream()).filter(CardRegistry::custom).collect(Collectors.toCollection(TreeSet::new));
    }

    public List<String> since(Cards before, CardRegistry registry) {
        return since(before, Known.official(registry));
    }

    /** What changed since an earlier version, card by card ("+2 Villein"); what came in first. */
    public List<String> since(Cards before, Known known) {
        Map<Integer, Integer> change = new TreeMap<>(all());
        before.all().forEach((card, n) -> change.merge(card, -n, Integer::sum));
        List<String> in = new ArrayList<>();
        List<String> out = new ArrayList<>();
        change.forEach((card, n) -> {
            if (n != 0) {
                (n > 0 ? in : out).add((n > 0 ? "+" : "\u2212") + Math.abs(n) + " " + known.name(card));
            }
        });
        in.addAll(out);
        return in;
    }

    public String text(String name, String author, String description, CardRegistry registry) {
        return text(name, author, description, Known.official(registry));
    }

    /** As text that VDB reads, but for the lines of custom cards; the unknown cards stand at its end, as they were written. */
    public String text(String name, String author, String description, Known known) {
        String text = DeckList.write(whole(name), author, description, known.registry(), id -> known.lost().containsKey(id) ? known.lost().get(id).name() : null);
        return missing.isEmpty() ? text : text + "\n" + String.join("\n", missing) + "\n";
    }

    /**
     * The same for the same cards only: by it something known of a deck is told from what was known before a change. A custom card is the
     * same as long as its script is.
     */
    public String fingerprint(CardRegistry registry) {
        String scripts = custom().stream().map(id -> "|" + id + ":" + registry.find(id).map(Ir.CardProgram::version).orElse("")).collect(Collectors.joining());
        try {
            byte[] hash = java.security.MessageDigest.getInstance("SHA-256")
                    .digest((text(crypt) + "|" + text(library) + scripts).getBytes(java.nio.charset.StandardCharsets.UTF_8));
            return java.util.HexFormat.of().formatHex(hash, 0, 16);
        } catch (java.security.NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    public String problem(CardRegistry registry) {
        return problem(Known.official(registry));
    }

    /** Why the deck can't be played, or null when it can. */
    public String problem(Known known) {
        CardRegistry registry = known.registry();
        int unscripted = unscripted(registry).size();
        List<String> lost = custom().stream().map(known.lost()::get).filter(Objects::nonNull).map(l -> l.why().replaceFirst("\\.$", "")).toList();
        long unknown = all().keySet().stream().filter(id -> registry.find(id).isEmpty()).count() - unscripted - lost.size() + missing.size();
        List<String> out = new ArrayList<>();
        if (!lost.isEmpty()) {
            out.add(lost.getFirst() + (lost.size() == 1 ? "" : lost.size() == 2 ? " (and another custom card)" : " (and " + (lost.size() - 1) + " more custom cards)"));
        }
        if (unknown > 0) {
            out.add(unknown == 1 ? "a card is not known" : unknown + " cards are not known");
        }
        if (unscripted > 0) {
            out.add(unscripted == 1 ? "a card has no script yet" : unscripted + " cards have no script yet");
        }
        if (!out.isEmpty()) {
            return String.join(", ", out);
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
        Cards out = new Cards(read(crypt), read(library), List.of());
        List<String> unknown = new ArrayList<>();
        for (String line : missing == null ? List.<String>of() : missing.lines().toList()) {
            // a line kept as it was written: a card may have come out since
            Matcher m = LINE.matcher(line);
            CardSets.Official o = m.matches() ? CardNames.official(m.group(2)) : null;
            if (o == null) {
                unknown.add(line);
            } else {
                out = out.with(o.id(), Integer.parseInt(m.group(1)));
            }
        }
        return new Cards(out.crypt, out.library, unknown);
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
