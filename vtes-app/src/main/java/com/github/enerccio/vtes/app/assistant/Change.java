package com.github.enerccio.vtes.app.assistant;

import com.github.enerccio.vtes.app.decks.Cards;
import com.github.enerccio.vtes.app.decks.Known;
import com.github.enerccio.vtes.bots.llm.DeckWords;
import com.github.enerccio.vtes.dsl.ir.Ir;
import com.github.enerccio.vtes.engine.CardRegistry;
import com.github.enerccio.vtes.engine.DeckRules;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/** A change of a deck, as somebody proposes it: the copies of cards (by id) that come in and that go out. It changes nothing by itself. */
public record Change(Map<Integer, Integer> in, Map<Integer, Integer> out) {

    /** "2x Villein", "2 Villein", "all Villein", "Villein". */
    private static final Pattern LINE = Pattern.compile("(?i)^\\s*[-+]?\\s*(?:(\\d{1,3})\\s*[x×]?\\s+|(all)\\s+)?(\\S.*?)\\s*$");
    private static final int MOST_COPIES = 90;

    public Change {
        in = Collections.unmodifiableMap(new TreeMap<>(in));
        out = Collections.unmodifiableMap(new TreeMap<>(out));
    }

    /**
     * Reads the cards as a person or a model writes them.
     *
     * @param deck what the change is of: it has to hold the copies that go out
     * @throws IllegalArgumentException saying which line is wrong, with the nearest names where there is no such card
     */
    static Change read(List<String> in, List<String> out, Cards deck, CardRegistry registry) {
        Map<Integer, Integer> change = new TreeMap<>();
        out.forEach(line -> read(line, deck, true, registry).forEach((card, n) -> change.merge(card, -n, Integer::sum)));
        in.forEach(line -> read(line, deck, false, registry).forEach((card, n) -> change.merge(card, n, Integer::sum)));
        Map<Integer, Integer> more = new TreeMap<>();
        Map<Integer, Integer> less = new TreeMap<>();
        change.forEach((card, n) -> {
            if (n != 0) {
                (n > 0 ? more : less).put(card, Math.abs(n));
            }
        });
        if (more.isEmpty() && less.isEmpty()) {
            throw new IllegalArgumentException("the change changes nothing: name cards in \"in\", in \"out\", or in both");
        }
        Change c = new Change(more, less);
        c.on(deck, Known.official(registry));
        return c;
    }

    private static Map<Integer, Integer> read(String line, Cards deck, boolean goes, CardRegistry registry) {
        Matcher m = LINE.matcher(line);
        if (!m.matches()) {
            throw new IllegalArgumentException("\"" + line + "\" names no card");
        }
        Ir.CardProgram card = card(m.group(3), goes ? deck : null, registry);
        int n = m.group(2) != null ? deck.count(card.id()) : m.group(1) == null ? 1 : Integer.parseInt(m.group(1));
        if (m.group(2) != null && !goes) {
            throw new IllegalArgumentException("say how many copies of " + DeckWords.name(card) + " come in");
        }
        if (goes && deck.count(card.id()) == 0) {
            throw new IllegalArgumentException("the deck has no " + DeckWords.name(card) + " to take out");
        }
        if (n < 1 || n > MOST_COPIES) {
            throw new IllegalArgumentException("\"" + line + "\" asks for " + n + " copies");
        }
        return Map.of(card.id(), n);
    }

    /** The one card of that name. @param among a deck to look in first, or null */
    static Ir.CardProgram card(String name, Cards among, CardRegistry registry) {
        List<Ir.CardProgram> found = Stream.of(false, true).flatMap(crypt -> registry.names().find(name, null, crypt).stream()).toList();
        if (among != null && found.size() > 1) {
            List<Ir.CardProgram> here = found.stream().filter(p -> among.count(p.id()) > 0).toList();
            found = here.isEmpty() ? found : here;
        }
        if (found.size() == 1) {
            return found.getFirst();
        }
        if (found.size() > 1) {
            throw new IllegalArgumentException("several cards are named \"" + name + "\": say which of " + names(found));
        }
        List<Ir.CardProgram> near = new ArrayList<>(registry.names().near(name, false, 4));
        near.addAll(registry.names().near(name, true, 4));
        throw new IllegalArgumentException("there is no card \"" + name + "\"" + (near.isEmpty() ? "" : "; similar names: " + names(near)));
    }

    private static String names(List<Ir.CardProgram> cards) {
        return cards.stream().map(DeckWords::name).collect(Collectors.joining(", "));
    }

    /**
     * The deck with the change in it.
     *
     * @throws IllegalArgumentException when the deck has not the copies that go out (any more)
     */
    public Cards on(Cards deck, Known known) {
        Cards c = deck;
        for (Map.Entry<Integer, Integer> e : out.entrySet()) {
            int has = deck.count(e.getKey());
            if (has < e.getValue()) {
                throw new IllegalArgumentException("the deck has " + (has == 0 ? "no" : "only " + has) + " " + name(e.getKey(), known) + ", not the " + e.getValue() + " that would go out");
            }
            c = c.with(e.getKey(), -e.getValue());
        }
        for (Map.Entry<Integer, Integer> e : in.entrySet()) {
            Known.Lost lost = known.lost().get(e.getKey());
            c = c.with(known.registry().find(e.getKey()).orElseThrow(() -> new IllegalArgumentException(lost == null ? name(e.getKey(), known) + " can't be used any more" : lost.why())), e.getValue());
        }
        return c;
    }

    /** What would be illegal about the deck with the change. */
    public List<String> problems(Cards deck, Known known) {
        return DeckRules.check(on(deck, known).whole(""), known.registry()).stream().map(DeckRules.Problem::text).toList();
    }

    /** "+2 Villein, -2 Blood Doll"; crypt cards with their group. */
    public String words(Known known) {
        return Stream.concat(in.entrySet().stream().map(e -> "+" + e.getValue() + " " + name(e.getKey(), known)),
                out.entrySet().stream().map(e -> "\u2212" + e.getValue() + " " + name(e.getKey(), known))).collect(Collectors.joining(", "));
    }

    private static String name(int card, Known known) {
        return known.registry().find(card).map(DeckWords::name).orElseGet(() -> known.name(card));
    }
}
