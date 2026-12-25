package com.github.enerccio.vtes.engine.draft;

import com.github.enerccio.vtes.engine.Deck;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;
import java.util.stream.IntStream;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The passing of boosters. */
class DraftTest {

    /** Boosters whose cards say where they are from: seat, booster and card, each two digits. */
    private static List<List<List<Integer>>> boosters(int seats, int each, int size) {
        return IntStream.range(0, seats).mapToObj(s -> IntStream.range(0, each).mapToObj(b -> IntStream.range(0, size).mapToObj(c -> s * 10_000 + b * 100 + c).toList()).toList()).toList();
    }

    @Test
    void leftThenRight() {
        Draft d = new Draft(boosters(4, 2, 3), List.of(List.of(0, 1, 2, 3)));
        assertEquals(1, d.next(0));
        assertEquals(0, d.next(3));
        assertThrows(IllegalArgumentException.class, () -> d.pick(0, 10_000));
        for (int s = 0; s < 4; s++) {
            d.pick(s, s * 10_000);
        }
        assertEquals(List.of(30_001, 30_002), d.pack(0), "the pack of the right neighbour");
        for (int c = 1; c < 3; c++) {
            for (int s = 0; s < 4; s++) {
                d.pick(s, d.pack(s).getFirst());
            }
        }
        assertEquals(List.of(0, 30_001, 20_002), d.picks(0));
        assertEquals(2, d.round(0));
        assertEquals(3, d.next(0), "the direction turns");
        for (int c = 0; c < 3; c++) {
            for (int s = 0; s < 4; s++) {
                d.pick(s, d.pack(s).getFirst());
            }
        }
        assertEquals(List.of(100, 10_101, 20_102), d.picks(0).subList(3, 6));
        assertTrue(d.over());
        assertEquals(List.of(), d.pack(0));
    }

    /** Two pods, boosters of unlike sizes, seats that pick in any order: every card is taken once, and the order makes no difference. */
    @Test
    void anyOrderAndEveryCardOnce() {
        List<List<List<Integer>>> boosters = new ArrayList<>(boosters(9, 3, 7));
        List<List<Integer>> odd = new ArrayList<>(boosters.get(2));
        odd.set(1, odd.get(1).subList(0, 5));
        odd.set(2, List.of());
        boosters.set(2, odd);
        List<List<Integer>> pods = List.of(List.of(3, 1, 4, 8, 5), List.of(0, 2, 6, 7));
        List<List<Integer>> first = null;
        for (int seed = 0; seed < 20; seed++) {
            Random random = new Random(seed);
            Draft d = new Draft(boosters, pods);
            while (!d.over()) {
                int s = random.nextInt(9);
                if (!d.pack(s).isEmpty()) {
                    d.pick(s, Collections.max(d.pack(s), java.util.Comparator.comparing(c -> c * 7919 % 1009)));
                }
                if (random.nextInt(10) == 0) {
                    d = new Draft(boosters, pods, d.picks()); // carried on from what is kept
                }
            }
            first = first == null ? d.picks() : first;
            assertEquals(first, d.picks());
        }
        assertEquals(boosters.stream().flatMap(List::stream).flatMap(List::stream).sorted().toList(), first.stream().flatMap(List::stream).sorted().toList());
        for (int s : pods.get(1)) {
            assertTrue(first.get(s).stream().allMatch(c -> pods.get(1).contains(c / 10_000)), "a card stays in its pod");
        }
    }

    @Test
    void whatIsKeptMustFit() {
        List<List<List<Integer>>> b = boosters(4, 1, 2);
        assertThrows(IllegalArgumentException.class, () -> new Draft(b, List.of(List.of(0, 1, 2))));
        assertThrows(IllegalArgumentException.class, () -> new Draft(b, List.of(List.of(0, 1, 2, 3)), List.of(List.of(0, 0), List.of(), List.of(), List.of())));
    }

    /** VEKN tournament rules 7.2.1: the sizes of a deck, and only what was drafted. */
    @Test
    void decksOfLimitedPlay() {
        LimitedRules r = LimitedRules.of(77);
        assertEquals(new LimitedRules(7, 7, 35, 1), r);
        List<Integer> crypt = IntStream.range(0, 7).boxed().toList();
        List<Integer> library = IntStream.range(100, 135).boxed().toList();
        List<Integer> pool = Stream.concat(crypt.stream(), library.stream()).toList();
        assertEquals(List.of(), r.check(new Deck("", crypt, library), pool));
        assertEquals(1, r.check(new Deck("", crypt.subList(1, 7), library), pool).size());
        assertEquals(1, r.check(new Deck("", crypt, library.subList(1, 35)), pool).size());
        List<Integer> twice = new ArrayList<>(library);
        twice.set(0, 101);
        assertEquals(List.of("1 card is not among those drafted."), r.check(new Deck("", crypt, twice), pool));
    }
}
