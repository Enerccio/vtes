package com.github.enerccio.vtes.engine.draft;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Deque;
import java.util.List;
import java.util.stream.IntStream;

/**
 * A booster draft (VEKN tournament rules 7.6): everybody in a pod opens a booster, takes one card and passes the rest to the left, until all cards are taken; then the next boosters
 * are opened and go to the right, and so on in turn. A booster is opened when all cards of the ones before are taken in its pod; within one, who is slow has packs waiting, each in
 * the order it came, so in what order the seats pick changes nothing for anybody.
 * <p>
 * The boosters, the pods and the {@linkplain #picks picks} of each seat are all there is to a draft: a new one with these stands where the old one stood. Not for several threads.
 */
public final class Draft {

    /** The seats of a pod, each passing to the next one first, by the boosters they open, one list for each seat. */
    private final List<List<List<Integer>>> boosters;
    private final List<List<Integer>> pods;
    private final List<List<Integer>> picks = new ArrayList<>();
    /** The packs in front of each seat, the first of which it picks from. */
    private final List<Deque<List<Integer>>> packs = new ArrayList<>();
    /** By seat, its pod and its place there. */
    private final int[] pod;
    private final int[] place;
    /** The booster each pod is at. */
    private final int[] at;

    /**
     * @param boosters by seat, those it opens, the first one first ({@link Product#table})
     * @param pods     who drafts together, each in the order they sit, everybody's left neighbour behind them; every seat is in one
     */
    public Draft(List<List<List<Integer>>> boosters, List<List<Integer>> pods) {
        this.boosters = boosters.stream().map(b -> b.stream().map(List::copyOf).toList()).toList();
        this.pods = pods.stream().map(List::copyOf).toList();
        int seats = boosters.size();
        List<Integer> all = this.pods.stream().flatMap(List::stream).sorted().toList();
        if (!all.equals(IntStream.range(0, seats).boxed().toList())) {
            throw new IllegalArgumentException("every seat drafts in one pod: " + pods + " for " + seats);
        }
        if (this.boosters.stream().map(List::size).distinct().count() > 1) {
            throw new IllegalArgumentException("everybody opens as many boosters");
        }
        pod = new int[seats];
        place = new int[seats];
        at = new int[this.pods.size()];
        for (int p = 0; p < this.pods.size(); p++) {
            for (int i = 0; i < this.pods.get(p).size(); i++) {
                pod[this.pods.get(p).get(i)] = p;
                place[this.pods.get(p).get(i)] = i;
            }
        }
        for (int s = 0; s < seats; s++) {
            picks.add(new ArrayList<>());
            packs.add(new ArrayDeque<>());
        }
        for (int p = 0; p < at.length; p++) {
            at[p] = -1;
            open(p);
        }
    }

    /** One that was begun, with the picks of each seat so far. */
    public Draft(List<List<List<Integer>>> boosters, List<List<Integer>> pods, List<? extends Collection<Integer>> picks) {
        this(boosters, pods);
        List<Deque<Integer>> left = new ArrayList<>();
        picks.forEach(p -> left.add(new ArrayDeque<>(p)));
        if (left.size() != boosters.size()) {
            throw new IllegalArgumentException("picks of " + left.size() + " seats for " + boosters.size());
        }
        boolean more = true;
        while (more) {
            more = false;
            for (int s = 0; s < left.size(); s++) {
                while (!left.get(s).isEmpty() && !pack(s).isEmpty()) {
                    pick(s, left.get(s).removeFirst());
                    more = true;
                }
            }
        }
        if (left.stream().anyMatch(p -> !p.isEmpty())) {
            throw new IllegalArgumentException("there are more picks than cards");
        }
    }

    /** The pod opens its next boosters, unless they were the last. */
    private void open(int p) {
        while (at[p] < rounds() && pods.get(p).stream().allMatch(s -> packs.get(s).isEmpty())) {
            at[p]++;
            if (at[p] < rounds()) {
                for (int s : pods.get(p)) {
                    List<Integer> b = boosters.get(s).get(at[p]);
                    if (!b.isEmpty()) {
                        packs.get(s).add(new ArrayList<>(b));
                    }
                }
            }
        }
    }

    public int seats() {
        return boosters.size();
    }

    /** How many boosters everybody opens. */
    public int rounds() {
        return boosters.isEmpty() ? 0 : boosters.getFirst().size();
    }

    /** The booster a seat is at, 1 for the first, the last one when all is over. */
    public int round(int seat) {
        return Math.min(at[pod[seat]] + 1, rounds());
    }

    /** What the seat picks from now; empty while it waits for its neighbour, and at the end. */
    public List<Integer> pack(int seat) {
        List<Integer> first = packs.get(seat).peek();
        return first == null ? List.of() : Collections.unmodifiableList(first);
    }

    /** How many packs lie in front of a seat. */
    public int waiting(int seat) {
        return packs.get(seat).size();
    }

    /** To whom a seat passes the booster it is at. */
    public int next(int seat) {
        List<Integer> in = pods.get(pod[seat]);
        return in.get(Math.floorMod(place[seat] + (at[pod[seat]] % 2 == 0 ? 1 : -1), in.size()));
    }

    /** The seat takes a card of its {@link #pack} and passes the rest on. */
    public void pick(int seat, int card) {
        List<Integer> pack = packs.get(seat).peek();
        if (pack == null || !pack.remove((Integer) card)) {
            throw new IllegalArgumentException("card " + card + " is not in the pack of seat " + seat);
        }
        packs.get(seat).removeFirst();
        picks.get(seat).add(card);
        if (!pack.isEmpty()) {
            packs.get(next(seat)).add(pack);
        }
        open(pod[seat]);
    }

    /** The cards a seat has taken, the first one first. */
    public List<Integer> picks(int seat) {
        return Collections.unmodifiableList(picks.get(seat));
    }

    /** The cards of all seats' picks. */
    public List<List<Integer>> picks() {
        return picks.stream().map(List::copyOf).toList();
    }

    /** How many cards a seat gets in all, when it is known: that is the same for everybody as long as the boosters are of one size. */
    public int cards(int seat) {
        return boosters.get(seat).stream().mapToInt(List::size).sum();
    }

    public boolean over() {
        return packs.stream().allMatch(Deque::isEmpty);
    }
}
