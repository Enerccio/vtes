package com.github.enerccio.vtes.bots.event;

import com.github.enerccio.vtes.engine.Rng;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.stream.IntStream;

/**
 * Who sits where in the rounds before the final, as archon does it (github.com/vtes-biased/archon, MIT; its notice is in {@code event/optimal-seatings.txt}):
 * the players are shuffled for the first round, the second and third are read from the table of optimal seatings, and further ones are searched for by simulated
 * annealing, judged by its nine rules ({@link #issues}), an earlier one weighing more than all later ones. Players are the numbers from 0 on; a table is a list of them from
 * the first seat to the last. The same seed gives the same seating on every machine.
 */
public final class Seatings {

    public static final int LEAST = 5;
    public static final int MOST = 20;
    /** The rules, for people, in their order. */
    public static final List<String> RULES = List.of("the same predator or prey twice", "opponents in every round", "victory points to be had spread unevenly", "opponents twice",
            "fifth seat twice", "the same relation twice", "the same seat twice", "first transfers spread unevenly", "neighbours or non-neighbours twice");

    private static final int TRIES = 4;
    private static final int STEPS = 3000;

    // what is counted of a pair of players
    private static final int OPPONENT = 0;
    private static final int PREDATOR = 2;
    private static final int CROSS_TABLE = 5;
    private static final int COUNTS = 8;
    // what is counted of a player alone
    private static final int PLAYED = 0;
    private static final int POINTS = 1;
    private static final int TRANSFERS = 2;
    private static final int FIRST_SEAT = 3;
    private static final int FIFTH_SEAT = 7;

    /** By the distance to the other player, clockwise: opponent, prey, predator, grand-prey, grand-predator, across the table of four, neighbour, non-neighbour. */
    private static final Map<Integer, int[][]> RELATIONS = Map.of(
            4, new int[][]{{}, {1, 1, 0, 0, 0, 0, 1, 0}, {1, 0, 0, 0, 0, 1, 0, 1}, {1, 0, 1, 0, 0, 0, 1, 0}},
            5, new int[][]{{}, {1, 1, 0, 0, 0, 0, 1, 0}, {1, 0, 0, 1, 0, 0, 0, 1}, {1, 0, 0, 0, 1, 0, 0, 1}, {1, 0, 1, 0, 0, 0, 1, 0}});

    private static final Map<Integer, List<List<List<Integer>>>> OPTIMAL = read();

    private Seatings() {
    }

    private static Map<Integer, List<List<List<Integer>>>> read() {
        Map<Integer, List<List<List<Integer>>>> out = new TreeMap<>();
        try (InputStream in = Seatings.class.getResourceAsStream("/event/optimal-seatings.txt")) {
            for (String line : new String(in.readAllBytes(), StandardCharsets.UTF_8).lines().filter(l -> !l.startsWith("#") && !l.isBlank()).toList()) {
                String[] parts = line.split("\\|");
                out.put(Integer.valueOf(parts[0].strip()), Arrays.stream(parts).skip(1)
                        .map(r -> Arrays.stream(r.split(",")).map(t -> Arrays.stream(t.strip().split(" ")).map(p -> Integer.parseInt(p) - 1).toList()).toList()).toList());
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return out;
    }

    /**
     * The nearest number of players that divides into tables of five and four (Tournament Rules 3.1.2), up when two are as near: 5 for 6, 8 for 7, 12 for 11.
     */
    public static int players(int wanted) {
        int n = Math.clamp(wanted, LEAST, MOST);
        return n == 6 ? 5 : n == 7 ? 8 : n == 11 ? 12 : n;
    }

    /** The sizes of the tables, as many of five as possible, those first (3.1.2); a single table can have four players. */
    public static List<Integer> tables(int players) {
        if (players != 4 && players != players(players)) {
            throw new IllegalArgumentException(players + " players don't divide into tables of five and four");
        }
        int fours = (5 - players % 5) % 5;
        return IntStream.range(0, (players + fours) / 5).mapToObj(t -> t < (players - 4 * fours) / 5 ? 5 : 4).toList();
    }

    private static List<List<Integer>> deal(List<Integer> players) {
        List<List<Integer>> out = new ArrayList<>();
        int at = 0;
        for (int size : tables(players.size())) {
            out.add(List.copyOf(players.subList(at, at += size)));
        }
        return out;
    }

    /** The tables of the round after {@code before}. */
    public static List<List<Integer>> next(int players, List<List<List<Integer>>> before, long seed) {
        Rng rng = new Rng(seed * 1_000_003 + before.size());
        List<Integer> all = new ArrayList<>(IntStream.range(0, players).boxed().toList());
        if (before.isEmpty()) {
            rng.shuffle(all);
            return deal(all);
        }
        List<List<List<Integer>>> known = OPTIMAL.get(players);
        if (before.size() < known.size()) {
            List<Integer> first = before.getFirst().stream().flatMap(List::stream).toList(); // the table's numbers are the seats of the first round
            return known.get(before.size()).stream().map(t -> t.stream().map(first::get).toList()).toList();
        }
        return search(players, before, rng);
    }

    /** A seating while it is searched for: the players table after table, and what is wrong with it. */
    private record Found(List<Integer> seats, int[] issues, List<int[]> who) {
    }

    private static List<List<Integer>> search(int players, List<List<List<Integer>>> before, Rng rng) {
        int[][][] base = new int[players][players][COUNTS];
        before.forEach(r -> count(base, r));
        int most = players / 2;
        Found best = null;
        for (int i = 0; i < TRIES; i++) {
            List<Integer> start = new ArrayList<>(IntStream.range(0, players).boxed().toList());
            rng.shuffle(start);
            Found now = found(base, start);
            for (int step = 0; step < STEPS; step++) {
                // hot (1) at first and cooling down to 0: from many swaps at once to one or two
                double heat = 1 - Math.log(step + 1) / Math.log(STEPS);
                int swaps = 1 + (int) Math.round((most - 1) * heat);
                if (swaps < 2 && rng.nextInt(2) == 0) {
                    swaps++;
                }
                Set<Integer> moved = new TreeSet<>();
                for (int[] w : now.who) { // those the worst issues are about; one of a pair is enough
                    if (moved.size() >= swaps) {
                        break;
                    }
                    moved.add(w[w.length == 1 ? 0 : rng.nextInt(2)]);
                }
                while (moved.size() < swaps) {
                    moved.add(rng.nextInt(players));
                }
                List<Integer> seats = new ArrayList<>(now.seats);
                for (int p : moved) {
                    int a = seats.indexOf(p);
                    int b = (a + 1 + rng.nextInt(players - 1)) % players;
                    seats.set(a, seats.get(b));
                    seats.set(b, p);
                }
                Found then = found(base, seats);
                if (Arrays.compare(then.issues, now.issues) <= 0) {
                    now = then;
                }
            }
            if (best == null || Arrays.compare(now.issues, best.issues) < 0) {
                best = now;
            }
        }
        return deal(best.seats);
    }

    private static Found found(int[][][] base, List<Integer> seats) {
        int[][][] all = new int[base.length][base.length][];
        for (int i = 0; i < base.length; i++) {
            for (int j = 0; j < base.length; j++) {
                all[i][j] = base[i][j].clone();
            }
        }
        count(all, deal(seats));
        List<int[]> who = new ArrayList<>();
        return new Found(seats, issues(all, who), who);
    }

    /** Adds a round: for a pair what the one with the higher number is to the other, for a player alone the seat. */
    private static void count(int[][][] of, List<List<Integer>> round) {
        for (List<Integer> table : round) {
            int n = table.size();
            for (int s = 0; s < n; s++) {
                int p = table.get(s);
                int[] own = of[p][p];
                own[PLAYED]++;
                own[POINTS] += n;
                own[TRANSFERS] += Math.min(s + 1, 4);
                own[FIRST_SEAT + s]++;
                for (int d = 1; d < n; d++) {
                    int o = table.get((s + d) % n);
                    if (o < p) {
                        int[] r = RELATIONS.get(n)[d];
                        for (int k = 0; k < COUNTS; k++) {
                            of[p][o][k] += r[k];
                        }
                    }
                }
            }
        }
    }

    /**
     * How often each of the nine rules is broken by these rounds, in the order of {@link #RULES}: archon's measure of a seating.
     */
    public static int[] issues(int players, List<List<List<Integer>>> rounds) {
        int[][][] of = new int[players][players][COUNTS];
        rounds.forEach(r -> count(of, r));
        return issues(of, new ArrayList<>());
    }

    /** @param who gets the players of every issue, those of an earlier rule first */
    private static int[] issues(int[][][] of, List<int[]> who) {
        int players = of.length;
        int rounds = of[0][0][PLAYED];
        double points = IntStream.range(0, players).mapToDouble(p -> (double) of[p][p][POINTS] / rounds).average().orElse(0);
        double transfers = IntStream.range(0, players).mapToDouble(p -> (double) of[p][p][TRANSFERS] / rounds).average().orElse(0);
        List<List<int[]>> found = IntStream.range(0, RULES.size()).<List<int[]>>mapToObj(r -> new ArrayList<>()).toList();
        for (int p = 0; p < players; p++) {
            int[] own = of[p][p];
            if (Math.abs(points - (double) own[POINTS] / rounds) > 1.0 / rounds) {
                found.get(2).add(new int[]{p});
            }
            if (Math.abs(transfers - (double) own[TRANSFERS] / rounds) > 2.0 / rounds) {
                found.get(7).add(new int[]{p});
            }
            for (int s = FIRST_SEAT; s <= FIFTH_SEAT; s++) {
                if (own[s] > 1) {
                    found.get(6).add(new int[]{p});
                    if (s == FIFTH_SEAT) {
                        found.get(4).add(new int[]{p});
                    }
                }
            }
            for (int o = 0; o < p; o++) {
                for (int k = 0; k < COUNTS; k++) {
                    if (of[p][o][k] < 2) {
                        continue;
                    }
                    int[] pair = {p, o};
                    if (k == OPPONENT) {
                        found.get(3).add(pair);
                        if (of[p][o][k] >= rounds) {
                            found.get(1).add(pair);
                        }
                    } else if (k <= CROSS_TABLE) {
                        found.get(5).add(pair);
                        if (k <= PREDATOR) {
                            found.get(0).add(pair);
                        }
                    } else {
                        found.get(8).add(pair);
                    }
                }
            }
        }
        found.forEach(who::addAll);
        return found.stream().mapToInt(List::size).toArray();
    }
}
