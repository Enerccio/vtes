package com.github.enerccio.vtes.engine.draft;

import java.util.List;
import java.util.Map;

/**
 * What is opened for a draft, ready to be opened: the ids of cards and nothing else. The same seed gives the same boosters on every machine, and a
 * booster doesn't depend on how many are opened after it. {@link ProductPlan} makes one.
 */
public sealed interface Product permits Cube, Boosters {

    String name();

    /** The most cards a booster has. */
    int size();

    /** The most boosters that can be opened at once. */
    int most();

    /**
     * Opens boosters.
     *
     * @return the ids of the cards of each, in the order they are opened
     * @throws IllegalArgumentException when there are not cards enough, with the reason for people
     */
    List<List<Integer>> open(int boosters, long seed);

    /** How many copies of each card are to be expected in so many boosters. */
    Map<Integer, Double> expected(int boosters);

    /** Boosters for a table, by seat: the first {@code each} opened are the first seat's. */
    default List<List<List<Integer>>> table(int seats, int each, long seed) {
        List<List<Integer>> all = open(Math.multiplyExact(seats, each), seed);
        return java.util.stream.IntStream.range(0, seats).mapToObj(s -> all.subList(s * each, (s + 1) * each)).toList();
    }
}
