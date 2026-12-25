package com.github.enerccio.vtes.engine.draft;

import com.github.enerccio.vtes.engine.Rng;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * Cards with their numbers of copies, dealt without replacement: a copy is in one booster only.
 *
 * @param cryptEach how many cards of the crypt each booster has, 0 for as they come
 * @param crypt     the cards of the crypt with their copies
 */
public record Cube(String name, int size, int cryptEach, Map<Integer, Integer> crypt, Map<Integer, Integer> library) implements Product {

    public Cube {
        crypt = Collections.unmodifiableMap(new TreeMap<>(crypt));
        library = Collections.unmodifiableMap(new TreeMap<>(library));
        if (size < 1 || cryptEach < 0 || cryptEach > size) {
            throw new IllegalArgumentException("a booster of " + size + " cards can't have " + cryptEach + " of the crypt");
        }
    }

    /** How many cards there are, copies counted. */
    public int cards() {
        return count(crypt) + count(library);
    }

    private static int count(Map<Integer, Integer> cards) {
        return cards.values().stream().mapToInt(n -> n).sum();
    }

    @Override
    public int most() {
        if (cryptEach == 0) {
            return cards() / size;
        }
        return Math.min(count(crypt) / cryptEach, size == cryptEach ? Integer.MAX_VALUE : count(library) / (size - cryptEach));
    }

    @Override
    public List<List<Integer>> open(int boosters, long seed) {
        if (boosters > most()) {
            throw new IllegalArgumentException(name + " has cards for " + most() + " boosters of " + size + ", not for " + boosters + ".");
        }
        Rng rng = new Rng(seed);
        List<Integer> first = copies(crypt);
        List<Integer> second = copies(library);
        if (cryptEach == 0) {
            first.addAll(second);
            second = List.of();
        }
        rng.shuffle(first);
        rng.shuffle(second);
        int ofFirst = cryptEach == 0 ? size : cryptEach;
        int ofSecond = size - ofFirst;
        List<List<Integer>> out = new ArrayList<>();
        for (int i = 0; i < boosters; i++) {
            List<Integer> b = new ArrayList<>(first.subList(i * ofFirst, (i + 1) * ofFirst));
            b.addAll(second.subList(i * ofSecond, (i + 1) * ofSecond));
            out.add(List.copyOf(b));
        }
        return List.copyOf(out);
    }

    private static List<Integer> copies(Map<Integer, Integer> cards) {
        List<Integer> out = new ArrayList<>();
        cards.forEach((card, n) -> out.addAll(Collections.nCopies(n, card)));
        return out;
    }

    @Override
    public Map<Integer, Double> expected(int boosters) {
        Map<Integer, Double> out = new TreeMap<>();
        double all = (double) boosters * size / Math.max(1, cards());
        double ofCrypt = cryptEach == 0 ? all : (double) boosters * cryptEach / Math.max(1, count(crypt));
        double ofLibrary = cryptEach == 0 ? all : (double) boosters * (size - cryptEach) / Math.max(1, count(library));
        crypt.forEach((card, n) -> out.put(card, n * Math.min(1, ofCrypt)));
        library.forEach((card, n) -> out.put(card, n * Math.min(1, ofLibrary)));
        return out;
    }
}
