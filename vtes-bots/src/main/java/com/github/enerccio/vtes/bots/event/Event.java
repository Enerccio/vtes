package com.github.enerccio.vtes.bots.event;

import com.github.enerccio.vtes.engine.Rng;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.IntStream;

/**
 * A tournament by the VEKN rules in a simple form (docs/draft.md, Tournaments): rounds in tables of five and four ({@link Seatings}), then, with eight players or more, a final of the
 * five best. It knows who sits where and who stands where, not who the players are or how their games are played: {@link #open} says which games are to be played now, and
 * {@link #played} takes their results. Everything else follows from the {@link Plan} and the results, so these are all there is to keep, and the same results give the same
 * tournament in whatever order they come. Safe for several threads.
 */
public final class Event {

    /** The least number of players for a final; with fewer the rounds decide (3.1.6). */
    public static final int FINAL_FROM = 8;
    public static final int FINALISTS = 5;
    public static final int ROUNDS = 3;
    public static final int LEAST_ROUNDS = 2;
    public static final int MOST_ROUNDS = 8;
    /** The time limit of a game, in rounds of its table. */
    public static final int LIMIT = 12;

    /**
     * @param players how many, as {@link Seatings#players} allows
     * @param rounds  before the final; one is a game by itself, for a single table of five or four
     * @param limit   the rounds of the table after which a game ends
     */
    public record Plan(int players, int rounds, int limit, long seed) {
        public Plan {
            Seatings.tables(players);
            boolean game = rounds == 1 && players <= FINALISTS;
            if (!game && players < Seatings.LEAST || players > Seatings.MOST) {
                throw new IllegalArgumentException("a tournament has " + Seatings.LEAST + " to " + Seatings.MOST + " players");
            }
            if (!game && rounds < LEAST_ROUNDS || rounds > MOST_ROUNDS) {
                throw new IllegalArgumentException("a tournament has " + LEAST_ROUNDS + " to " + MOST_ROUNDS + " rounds");
            }
            if (limit < 1) {
                throw new IllegalArgumentException("a game needs a time limit");
            }
        }

        public boolean hasFinal() {
            return players >= FINAL_FROM;
        }

        /** The games of the tournament. */
        public int games() {
            return rounds * Seatings.tables(players).size() + (hasFinal() ? 1 : 0);
        }

        /** The last turn of a game at a table of that size: every seat's turn counts, those of the ousted too. */
        public int turns(int seats) {
            return limit * seats;
        }
    }

    /**
     * A game to be played.
     *
     * @param round 1 for the first; the final is the one after the last
     * @param table 1 for the first
     * @param seats the players, from the first seat to the last
     * @param seed  of the game, its own
     */
    public record Table(int round, int table, List<Integer> seats, long seed) {
    }

    /** How a game ended. */
    public enum End {
        /** One was left, or the last ones withdrew. */
        OVER,
        /** At the time limit. */
        TIME,
        /** An error of the engine or of a card's text stopped it: it counts as it stood then, as if at the time limit. */
        BROKEN
    }

    /** @param vps the victory points by seat ({@link Scores#points}) */
    public record Result(int round, int table, List<Double> vps, End end, int turns) {
        public Result {
            vps = List.copyOf(vps);
        }
    }

    /**
     * Where a player stands.
     *
     * @param rank    the place; behind the winner of a final the other finalists share the second (3.7.5)
     * @param before  the place before the final, each once
     * @param drawn   a lot decided between the player and one next to them (3.1)
     * @param last    the victory points in the final, null for who isn't in it or before it is played
     */
    public record Standing(int player, int rank, int before, int wins, double vp, int points, boolean drawn, Double last) {
    }

    private final Plan plan;
    /** The players who choose their place in the final themselves; the others' is drawn. */
    private final Set<Integer> choosers = new HashSet<>();
    /** The seating of the rounds so far. */
    private final List<List<List<Integer>>> rounds = new ArrayList<>();
    private final Map<Integer, Map<Integer, Result>> results = new TreeMap<>();
    /** After whom each chooser sits down in the final, for those who have said it. */
    private final Map<Integer, Integer> after = new TreeMap<>();

    /** @param chooser the player who chooses a place in the final themself, -1 when all places are drawn */
    public Event(Plan plan, int chooser) {
        this.plan = plan;
        if (chooser >= 0) {
            choosers.add(chooser);
        }
    }

    /** A tournament with what is known of it. */
    public Event(Plan plan, int chooser, Collection<Result> results, int after) {
        this(plan, chooser < 0 ? Set.of() : Set.of(chooser), results, after < 0 ? Map.of() : Map.of(chooser, after));
    }

    /**
     * A tournament in which several choose their places, with what is known of it.
     *
     * @param after what {@link #afters} said
     */
    public Event(Plan plan, Set<Integer> choosers, Collection<Result> results, Map<Integer, Integer> after) {
        this.plan = plan;
        this.choosers.addAll(choosers);
        this.after.putAll(after);
        results.stream().sorted(Comparator.comparing(Result::round).thenComparing(Result::table)).forEach(this::played);
    }

    public Plan plan() {
        return plan;
    }

    // ---- the games --------------------------------------------------------------------------------------------------

    /** The round being played, or the last one when the tournament is over. */
    public synchronized int round() {
        int last = plan.rounds + (plan.hasFinal() ? 1 : 0);
        int r = 1;
        while (r < last && whole(r)) {
            r++;
        }
        return r;
    }

    public boolean last(int round) {
        return round > plan.rounds;
    }

    private boolean whole(int round) {
        return results.getOrDefault(round, Map.of()).size() == (last(round) ? 1 : Seatings.tables(plan.players).size());
    }

    public synchronized boolean over() {
        return whole(round());
    }

    /** The tables of a round; empty while it can't be seated yet. */
    public synchronized List<Table> tables(int round) {
        if (round < 1 || round > round()) {
            return List.of();
        }
        List<List<Integer>> seated;
        if (last(round)) {
            List<Integer> row = row();
            if (row.size() < FINALISTS) {
                return List.of();
            }
            seated = List.of(row);
        } else {
            while (rounds.size() < round) {
                rounds.add(Seatings.next(plan.players, List.copyOf(rounds), plan.seed));
            }
            seated = rounds.get(round - 1);
        }
        return IntStream.range(0, seated.size()).mapToObj(t -> new Table(round, t + 1, seated.get(t), seed(round, t + 1))).toList();
    }

    /** The seed of a game, or of a draw. */
    private long seed(int round, int table) {
        return new Rng(plan.seed * 1_000_003 + round * 101L + table).nextLong() >>> 24;
    }

    /** The games of the round being played that have no result yet. */
    public synchronized List<Table> open() {
        int r = round();
        return tables(r).stream().filter(t -> !results.getOrDefault(r, Map.of()).containsKey(t.table)).toList();
    }

    /** @return false when the game has a result already, which stays */
    public synchronized boolean played(Result r) {
        Table t = tables(r.round).stream().filter(x -> x.table == r.table).findFirst().orElse(null);
        if (t == null) {
            throw new IllegalArgumentException("there is no table " + r.table + " in round " + r.round);
        }
        if (t.seats.size() != r.vps.size()) {
            throw new IllegalArgumentException("table " + r.table + " of round " + r.round + " has other seats");
        }
        return results.computeIfAbsent(r.round, k -> new TreeMap<>()).putIfAbsent(r.table, r) == null;
    }

    public synchronized Result result(int round, int table) {
        return results.getOrDefault(round, Map.of()).get(table);
    }

    /** All results, by round and table. */
    public synchronized List<Result> results() {
        return results.values().stream().flatMap(m -> m.values().stream()).toList();
    }

    // ---- the final --------------------------------------------------------------------------------------------------

    /** The five best of the rounds, the best first; empty before the rounds are over, or when there is no final. */
    public synchronized List<Integer> finalists() {
        return !plan.hasFinal() || !last(round()) ? List.of() : preliminary().stream().limit(FINALISTS).map(Standing::player).toList();
    }

    /**
     * The final's seats, from the first to the last. From the fifth to the first each of the finalists has placed themself in the row (3.1.3), at random but for the chooser; then
     * the first player is drawn. While one of the choosers hasn't said where, the row as it is before them.
     */
    private List<Integer> row() {
        List<Integer> row = new ArrayList<>();
        Rng rng = new Rng(seed(plan.rounds + 1, 0));
        for (int p : finalists().reversed()) {
            int at = row.isEmpty() ? 0 : rng.nextInt(row.size()); // the ends of the row are the same place
            if (choosers.contains(p) && !row.isEmpty()) {
                if (!row.contains(after.getOrDefault(p, -1))) {
                    return row;
                }
                at = row.indexOf(after.get(p));
            }
            row.add(row.isEmpty() ? 0 : at + 1, p);
        }
        Collections.rotate(row, rng.nextInt(FINALISTS));
        return row;
    }

    /** The players the chooser may sit down after, in the order they sit: each would be the chooser's predator, the next one the prey. Empty when nobody is asked. */
    public synchronized List<Integer> places() {
        List<Integer> row = finalists().isEmpty() ? List.of() : row();
        return row.size() == FINALISTS ? List.of() : List.copyOf(row);
    }

    /** Who has to choose one of the {@link #places} now, -1 for nobody. */
    public synchronized int chooser() {
        int there = places().size();
        return there == 0 ? -1 : finalists().get(FINALISTS - 1 - there);
    }

    /** The {@link #chooser} sits down after that player, one of {@link #places}. */
    public synchronized void sit(int after) {
        if (!places().contains(after)) {
            throw new IllegalArgumentException("that place is not there");
        }
        this.after.put(chooser(), after);
    }

    /** That player's place in the final is drawn, when they haven't chosen it: they are not there. */
    public synchronized void drawn(int player) {
        if (!after.containsKey(player)) {
            choosers.remove(player);
        }
    }

    /** Whose place in the final is not drawn. */
    public synchronized Set<Integer> choosers() {
        return Set.copyOf(choosers);
    }

    /** What {@link #sit} was told, by player. */
    public synchronized Map<Integer, Integer> afters() {
        return Map.copyOf(after);
    }

    /** What {@link #sit} was told by the only chooser, -1 for nothing yet. */
    public synchronized int after() {
        return after.values().stream().findFirst().orElse(-1);
    }

    // ---- the standings ----------------------------------------------------------------------------------------------

    /** By game wins, victory points, tournament points and a lot, of the games before the final (3.1). */
    private List<Standing> preliminary() {
        int n = plan.players;
        int[] wins = new int[n];
        double[] vp = new double[n];
        int[] points = new int[n];
        for (Result r : results()) {
            if (!last(r.round)) {
                List<Integer> seats = tables(r.round).get(r.table - 1).seats;
                List<Scores.Score> scores = Scores.of(r.vps);
                for (int s = 0; s < seats.size(); s++) {
                    int p = seats.get(s);
                    wins[p] += scores.get(s).win() ? 1 : 0;
                    vp[p] += scores.get(s).vp();
                    points[p] += scores.get(s).points();
                }
            }
        }
        List<Integer> lots = new ArrayList<>(IntStream.range(0, n).boxed().toList());
        new Rng(seed(0, 0)).shuffle(lots);
        Comparator<Integer> better = Comparator.<Integer>comparingInt(p -> -wins[p]).thenComparingDouble(p -> -vp[p]).thenComparingInt(p -> -points[p]);
        List<Integer> order = IntStream.range(0, n).boxed().sorted(better.thenComparing(lots::indexOf)).toList();
        List<Standing> out = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            int p = order.get(i);
            boolean drawn = !results.isEmpty() && (i > 0 && better.compare(order.get(i - 1), p) == 0 || i < n - 1 && better.compare(p, order.get(i + 1)) == 0);
            out.add(new Standing(p, i + 1, i + 1, wins[p], vp[p], points[p], drawn, null));
        }
        return out;
    }

    /** Where everybody stands now, the best first. The final's most victory points win it, for a tie the better place before (3.7.5). */
    public synchronized List<Standing> standings() {
        List<Standing> before = preliminary();
        Result last = result(plan.rounds + 1, 1);
        if (last == null) {
            return before;
        }
        Map<Integer, Double> vps = new HashMap<>();
        List<Integer> seats = tables(plan.rounds + 1).getFirst().seats;
        for (int s = 0; s < seats.size(); s++) {
            vps.put(seats.get(s), last.vps.get(s));
        }
        double most = Collections.max(vps.values());
        int winner = before.stream().map(Standing::player).filter(p -> vps.getOrDefault(p, -1.0) == most).findFirst().orElseThrow();
        return before.stream().map(s -> new Standing(s.player, s.player == winner ? 1 : vps.containsKey(s.player) ? 2 : s.rank, s.before, s.wins, s.vp, s.points, s.drawn, vps.get(s.player)))
                .sorted(Comparator.comparingInt(Standing::rank).thenComparingInt(Standing::before)).toList();
    }
}
