package com.github.enerccio.vtes.engine;

import com.github.enerccio.vtes.dsl.ir.Ir;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/** What makes a deck legal (Rulebook p. 3, and the VEKN's banned cards). */
public final class DeckRules {

    /** Rulebook p. 3: "at least 12 cards in their crypt and between 60 and 90 cards in their library". */
    public static final int CRYPT = 12;
    public static final int LIBRARY_LEAST = 60;
    public static final int LIBRARY_MOST = 90;

    private static final Set<Integer> BANNED = banned();

    /** Why a deck is not legal; {@code card} is the card at fault, null when it is the deck as a whole. */
    public record Problem(String text, Integer card) {
    }

    private DeckRules() {
    }

    public static boolean banned(int card) {
        return BANNED.contains(card);
    }

    /** Everything that makes the deck illegal; empty for a legal one. A card without a script counts like any other. */
    public static List<Problem> check(Deck deck, CardRegistry registry) {
        List<Problem> out = new ArrayList<>();
        if (deck.crypt().size() < CRYPT) {
            out.add(new Problem("The crypt has " + cards(deck.crypt().size()) + ", it needs at least " + CRYPT + ".", null));
        }
        int library = deck.library().size();
        if (library < LIBRARY_LEAST || library > LIBRARY_MOST) {
            out.add(new Problem("The library has " + cards(library) + ", it needs " + LIBRARY_LEAST + " to " + LIBRARY_MOST + ".", null));
        }
        // "a single group or two consecutive groups"; a vampire of group ANY goes with every group
        TreeSet<Integer> groups = deck.crypt().stream().map(id -> registry.find(id).map(p -> p.traits().group()).orElseGet(() -> CardSets.card(id) == null ? null : CardSets.card(id).group()))
                .filter(g -> g != null && g.matches("\\d+")).map(Integer::valueOf).collect(Collectors.toCollection(TreeSet::new));
        if (!groups.isEmpty() && groups.last() - groups.first() > 1) {
            out.add(new Problem("The crypt mixes groups " + groups.stream().map(String::valueOf).collect(Collectors.joining(", "))
                    + ": it may have one group or two consecutive ones.", null));
        }
        Set<Integer> cards = new LinkedHashSet<>(deck.crypt());
        cards.addAll(deck.library());
        for (int id : cards) {
            if (banned(id)) {
                String name = registry.find(id).map(Ir.CardProgram::name).orElseGet(() -> CardSets.card(id) == null ? "Card " + id : CardSets.card(id).name());
                out.add(new Problem(name + " is banned.", id));
            }
        }
        return out;
    }

    /** What a tournament has against the deck though it can be played here: its custom cards. Null when there are none. */
    public static String note(Deck deck) {
        long n = Stream.concat(deck.crypt().stream(), deck.library().stream()).filter(CardRegistry::custom).distinct().count();
        return n == 0 ? null : "Not legal in tournaments: " + (n == 1 ? "1 custom card." : n + " custom cards.");
    }

    private static String cards(int n) {
        return n == 1 ? "1 card" : n + " cards";
    }

    private static Set<Integer> banned() {
        try (InputStream in = DeckRules.class.getResourceAsStream("/banned.txt")) {
            if (in == null) {
                throw new IllegalStateException("banned.txt is missing");
            }
            return new String(in.readAllBytes(), StandardCharsets.UTF_8).lines().filter(l -> l.matches("\\d+\\b.*"))
                    .map(l -> Integer.valueOf(l.split("\\s", 2)[0])).collect(Collectors.toUnmodifiableSet());
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
