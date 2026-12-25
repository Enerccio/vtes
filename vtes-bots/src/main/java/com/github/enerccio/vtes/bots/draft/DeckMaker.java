package com.github.enerccio.vtes.bots.draft;

import com.github.enerccio.vtes.cards.Discipline;
import com.github.enerccio.vtes.cards.DisciplineLevel;
import com.github.enerccio.vtes.engine.Deck;
import com.github.enerccio.vtes.engine.draft.LimitedRules;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.IntToDoubleFunction;
import java.util.stream.IntStream;

/**
 * Builds a deck of drafted cards by the rules of limited play: as small as allowed, because the best cards are drawn the more often. Beginning with every Discipline and clan of the
 * vampires in turn it looks for the vampires and library cards that suit each other best, and takes the best of these decks. The same cards give the same deck.
 */
public final class DeckMaker {

    /** What a library card counts for that the crypt can't use, so that such cards come last and the better ones first. */
    private static final double UNUSABLE = 0.02;
    private static final int TURNS = 6;

    private final CardFit fit;

    public DeckMaker(CardFit fit) {
        this.fit = fit;
    }

    /** The chance that a card is of use, by the part of the crypt that can use it: some of the crypt come out, and one of them is enough. */
    static double played(double part) {
        return 1 - (1 - part) * (1 - part);
    }

    /** How many master cards such a library takes: one can be played each turn. */
    static int masters(int library) {
        return Math.max(1, library / 5);
    }

    public Deck build(String name, Collection<Integer> pool, LimitedRules rules) {
        return build(name, pool, rules, fit::worth);
    }

    /** @param worth what this player thinks of a card */
    Deck build(String name, Collection<Integer> pool, LimitedRules rules, IntToDoubleFunction worth) {
        List<Integer> crypt = pool.stream().filter(fit::crypt).sorted().toList();
        List<Integer> library = pool.stream().filter(c -> !fit.crypt(c)).sorted().toList();
        int vampires = Math.min(rules.crypt(), crypt.size());
        int cards = Math.min(rules.library(), library.size());
        if (vampires == 0 || cards == 0) {
            return new Deck(name, crypt.subList(0, vampires), library.subList(0, cards));
        }
        List<Integer> bestCrypt = null;
        List<Integer> bestLibrary = null;
        double most = Double.NEGATIVE_INFINITY;
        for (Set<Integer> start : starts(crypt)) {
            double[] weight = crypt.stream().mapToDouble(v -> start.contains(v) ? 1 : 0.15).toArray();
            Set<List<Integer>> been = new HashSet<>();
            for (int turn = 0; turn < TURNS; turn++) {
                double[] value = library(library, crypt, weight, worth);
                List<Integer> chosen = take(library, value, cards);
                double[] suits = crypt(crypt, library, chosen, value, worth);
                List<Integer> with = best(crypt.size(), i -> suits[i], crypt, vampires, 0.6);
                double[] now = new double[crypt.size()];
                with.forEach(i -> now[i] = 1);
                double[] then = library(library, crypt, now, worth);
                List<Integer> last = take(library, then, cards);
                double score = last.stream().mapToDouble(i -> then[i]).average().orElse(0) + 0.6 * with.stream().mapToDouble(i -> worth.applyAsDouble(crypt.get(i))).average().orElse(0);
                if (score > most + 1e-9) {
                    most = score;
                    bestCrypt = with.stream().map(crypt::get).toList();
                    bestLibrary = last.stream().map(library::get).toList();
                }
                if (!been.add(with)) {
                    break;
                }
                weight = now;
            }
        }
        return new Deck(name, bestCrypt.stream().sorted().toList(), bestLibrary.stream().sorted().toList());
    }

    /** All vampires, and those of each Discipline and clan. */
    private List<Set<Integer>> starts(List<Integer> crypt) {
        Map<Object, Set<Integer>> by = new java.util.LinkedHashMap<>();
        by.put("", new HashSet<>(crypt));
        for (Discipline d : Discipline.values()) {
            for (int v : crypt) {
                if (fit.card(v).traits().disciplines().stream().flatMap(List::stream).map(DisciplineLevel::discipline).anyMatch(d::equals)) {
                    by.computeIfAbsent(d, k -> new HashSet<>()).add(v);
                }
            }
        }
        for (int v : crypt) {
            fit.card(v).traits().clans().forEach(c -> by.computeIfAbsent(c, k -> new HashSet<>()).add(v));
        }
        return by.values().stream().distinct().toList();
    }

    private double[] library(List<Integer> library, List<Integer> crypt, double[] weight, IntToDoubleFunction worth) {
        double all = 0;
        for (double w : weight) {
            all += w;
        }
        double[] out = new double[library.size()];
        for (int i = 0; i < out.length; i++) {
            double use = 0;
            for (int v = 0; v < weight.length; v++) {
                use += weight[v] == 0 ? 0 : weight[v] * fit.use(crypt.get(v), library.get(i));
            }
            out[i] = worth.applyAsDouble(library.get(i)) * Math.max(UNUSABLE, played(use / all));
        }
        return out;
    }

    /** What each vampire is worth with these library cards. */
    private double[] crypt(List<Integer> crypt, List<Integer> library, List<Integer> chosen, double[] value, IntToDoubleFunction worth) {
        double all = chosen.stream().mapToDouble(i -> value[i]).sum();
        return crypt.stream().mapToDouble(v -> worth.applyAsDouble(v) * (0.3 + chosen.stream().mapToDouble(i -> value[i] * fit.use(v, library.get(i))).sum() / Math.max(1e-9, all))).toArray();
    }

    /** The best of the library with no more master cards than there are turns for. */
    private List<Integer> take(List<Integer> library, double[] value, int n) {
        List<Integer> order = best(library.size(), i -> value[i], library, library.size(), 0.9);
        int masters = masters(n);
        List<Integer> out = new ArrayList<>();
        List<Integer> later = new ArrayList<>();
        for (int i : order) {
            if (fit.master(library.get(i)) && masters-- <= 0) {
                later.add(i);
            } else if (out.size() < n) {
                out.add(i);
            }
        }
        // rather too many masters than cards nobody can use
        for (int i : later) {
            int worst = out.isEmpty() ? -1 : out.getLast();
            if (out.size() < n) {
                out.add(i);
            } else if (value[i] * 0.4 > value[worst]) {
                out.removeLast();
                out.add(0, i);
            }
        }
        Collections.sort(out);
        return out;
    }

    /** The places of the best cards, a further copy of a card worth less each time. */
    private static List<Integer> best(int size, IntToDoubleFunction value, List<Integer> cards, int n, double again) {
        Map<Integer, Integer> copies = new HashMap<>();
        double[] worth = new double[size];
        for (int i = 0; i < size; i++) {
            worth[i] = value.applyAsDouble(i) * Math.pow(again, copies.merge(cards.get(i), 1, Integer::sum) - 1);
        }
        return IntStream.range(0, size).boxed().sorted(Comparator.<Integer>comparingDouble(i -> -worth[i]).thenComparing(i -> i)).limit(n).toList();
    }
}
