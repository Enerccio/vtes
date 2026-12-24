package com.github.enerccio.vtes.app.statistics;

import com.github.enerccio.vtes.app.statistics.GameFacts.End;
import com.github.enerccio.vtes.app.statistics.GameFacts.State;
import com.github.enerccio.vtes.app.statistics.GameFacts.Use;
import com.github.enerccio.vtes.bots.TrialReport;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Function;

/**
 * How a deck did in saved games: plain numbers, each with how many games it is of. Only results that are known count ({@link Sitting#counts});
 * a deck that sat twice in a game has two.
 *
 * @param games     the saved games it sat in, whatever became of them
 * @param counted   the results that the numbers are of
 * @param left      games of a person that were left when they were ousted, this deck being a bot's: how it would have done is not known
 * @param unfinished games saved in the middle
 * @param stopped   games a card's text stopped
 * @param lost      games that can't be played through any more
 * @param twice     games saved twice, seed, decks and every decision the same: they count once
 * @param vp        victory points a game
 * @param spread    how many results there are of each number of victory points
 * @param average   the victory points of an average seat in those of the games that were played to the end, {@code averageOf} of them
 * @param wins      how many it won, of the {@code winsOf} where that is known
 * @param made      Methuselahs it ousted, over all games
 * @param endings   how the games ended for it
 * @param length    the rounds they took it
 * @param players   by who played it
 * @param positions by the place in the turn order, the first turn first
 * @param opponents the decks it met, the most often met first
 * @param rounds    its pool and ousts by round, as in a test of the deck
 */
public record DeckRecord(int games, List<Sitting> counted, int left, int unfinished, int stopped, List<Sitting> lost, int twice,
                         TrialReport.Mean vp, Map<Double, Integer> spread, double average, int averageOf, int wins, int winsOf, int made, Map<End, Integer> endings,
                         Length length, List<Group> players, List<Group> positions, List<Opponent> opponents, List<TrialReport.Round> rounds,
                         List<CardUse> crypt, List<CardUse> library, double drawn, double played, double kept) {

    /** The rounds of the games. */
    public record Length(double mean, int least, int most) {
    }

    /** Some of the results. */
    public record Group(String name, int results, double vp, int wins, int winsOf) {
    }

    /**
     * A deck it met, counted for each seat that deck had.
     *
     * @param prey     as its first prey, with the mean of this deck's victory points then
     * @param predator as its first predator, likewise
     * @param ousted   how often this deck ousted it, {@code by} how often it was ousted by it
     */
    public record Opponent(String name, int met, double vp, int prey, double preyVp, int predator, double predatorVp, int ousted, int by) {
    }

    /**
     * What became of a card over all games.
     *
     * @param copies   in the deck, over all games
     * @param drawn    that were drawn
     * @param expected how many would have been drawn by chance: of the cards drawn in each game, the card's part of the deck
     * @param games    the games it was drawn in at least once
     * @param kept     still in the hand at the end, or uncontrolled
     */
    public record CardUse(int card, int copies, int drawn, double expected, int games, int played, int lost, int kept) {
    }

    public static DeckRecord of(List<Sitting> all) {
        Set<Object> known = new HashSet<>();
        Set<String> copies = new HashSet<>();
        Map<String, Integer> states = new TreeMap<>();
        List<Sitting> counted = new ArrayList<>();
        List<Sitting> lost = new ArrayList<>();
        Set<String> games = new HashSet<>();
        for (Sitting s : all) {
            boolean first = games.add(s.game());
            if (copies.contains(s.game())) {
                continue;
            }
            if (first && s.facts().state() != State.LOST && s.facts().state() != State.UNFINISHED && !known.add(List.of(s.facts().seats(), s.facts().turns()))) {
                copies.add(s.game()); // the same to the last card: nobody plays so twice
                continue;
            }
            if (s.facts().state() == State.LOST) {
                if (first) {
                    lost.add(s);
                }
            } else if (s.counts()) {
                counted.add(s);
            } else if (first) {
                states.merge(s.facts().state().name(), 1, Integer::sum);
            }
        }
        List<Sitting> whole = counted.stream().filter(s -> s.facts().state().whole()).toList();
        Map<Double, Integer> spread = new TreeMap<>();
        Map<End, Integer> endings = new TreeMap<>();
        int made = 0;
        for (Sitting s : counted) {
            spread.merge(s.vp(s.seat()), 1, Integer::sum);
            endings.merge(s.own().end(), 1, Integer::sum);
            made += (int) s.facts().seats().stream().filter(o -> o.end() == End.OUSTED && o.by() == s.seat()).count();
        }
        double average = whole.stream().mapToDouble(s -> {
            double sum = 0;
            for (int i = 0; i < s.facts().seats().size(); i++) {
                sum += s.vp(i);
            }
            return sum / s.facts().seats().size();
        }).average().orElse(0);
        Group total = group("", counted);
        return new DeckRecord(games.size(), List.copyOf(counted), states.getOrDefault(State.LEFT.name(), 0), states.getOrDefault(State.UNFINISHED.name(), 0),
                states.getOrDefault(State.STOPPED.name(), 0), lost, copies.size(), mean(counted.stream().mapToDouble(s -> s.vp(s.seat())).toArray()), spread, average, whole.size(),
                total.wins, total.winsOf, made, endings,
                new Length(counted.stream().mapToInt(Sitting::rounds).average().orElse(0), counted.stream().mapToInt(Sitting::rounds).min().orElse(0),
                        counted.stream().mapToInt(Sitting::rounds).max().orElse(0)),
                players(counted),
                groups(counted, s -> String.valueOf(s.seat() + 1), Comparator.comparing(Group::name)), opponents(counted), rounds(counted),
                uses(counted, true), uses(counted, false), perGame(counted, Use::drawn), perGame(counted, Use::played), perGame(counted, Use::kept));
    }

    private static TrialReport.Mean mean(double[] of) {
        int n = of.length;
        double m = java.util.Arrays.stream(of).average().orElse(0);
        double v = n < 2 ? 0 : java.util.Arrays.stream(of).map(x -> (x - m) * (x - m)).sum() / (n - 1);
        return new TrialReport.Mean(m, n == 0 ? 0 : Math.sqrt(v / n));
    }

    private static Group group(String name, List<Sitting> of) {
        List<Boolean> won = of.stream().map(Sitting::won).filter(java.util.Objects::nonNull).toList();
        return new Group(name, of.size(), of.stream().mapToDouble(s -> s.vp(s.seat())).average().orElse(0), Collections.frequency(won, true), won.size());
    }

    /** By player; one that was renamed has the name of its last game. */
    private static List<Group> players(List<Sitting> of) {
        Map<String, Sitting> last = new LinkedHashMap<>();
        of.forEach(s -> last.merge(s.playerKey(), s, (a, b) -> b.saved().isAfter(a.saved()) ? b : a));
        return groups(of, Sitting::playerKey, Comparator.comparingInt(Group::results).reversed()).stream()
                .map(g -> new Group(last.get(g.name()).player(), g.results(), g.vp(), g.wins(), g.winsOf())).toList();
    }

    private static List<Group> groups(List<Sitting> of, Function<Sitting, String> by, Comparator<Group> order) {
        Map<String, List<Sitting>> parts = new LinkedHashMap<>();
        of.forEach(s -> parts.computeIfAbsent(by.apply(s), k -> new ArrayList<>()).add(s));
        return parts.entrySet().stream().map(e -> group(e.getKey(), e.getValue())).sorted(order).toList();
    }

    private static List<Opponent> opponents(List<Sitting> of) {
        // over the seats of a deck: met, prey, predator, ousted, by; and the victory points in the first three
        class Sum {
            final int[] n = new int[5];
            final double[] vp = new double[3];
        }
        Map<String, Sum> sums = new TreeMap<>();
        for (Sitting s : of) {
            int size = s.facts().seats().size();
            for (int o = 0; o < size; o++) {
                if (o == s.seat()) {
                    continue;
                }
                Sum x = sums.computeIfAbsent(s.decks().get(o), k -> new Sum());
                boolean[] is = {true, o == (s.seat() + 1) % size, s.seat() == (o + 1) % size};
                for (int i = 0; i < is.length; i++) {
                    if (is[i]) {
                        x.n[i]++;
                        x.vp[i] += s.vp(s.seat());
                    }
                }
                GameFacts.Seat other = s.facts().seats().get(o);
                x.n[3] += other.end() == End.OUSTED && other.by() == s.seat() ? 1 : 0;
                x.n[4] += s.own().end() == End.OUSTED && s.own().by() == o ? 1 : 0;
            }
        }
        return sums.entrySet().stream().map(e -> {
            Sum x = e.getValue();
            return new Opponent(e.getKey(), x.n[0], x.vp[0] / x.n[0], x.n[1], x.n[1] == 0 ? 0 : x.vp[1] / x.n[1], x.n[2], x.n[2] == 0 ? 0 : x.vp[2] / x.n[2], x.n[3], x.n[4]);
        }).sorted(Comparator.comparingInt(Opponent::met).reversed().thenComparing(Opponent::name)).toList();
    }

    private static List<TrialReport.Round> rounds(List<Sitting> of) {
        int last = of.stream().mapToInt(Sitting::rounds).max().orElse(0);
        List<TrialReport.Round> out = new ArrayList<>();
        for (int r = 1; r <= last; r++) {
            int round = r;
            List<Integer> pool = of.stream().filter(s -> s.own().pool().size() >= round).map(s -> s.own().pool().get(round - 1)).sorted().toList();
            double others = of.stream().filter(s -> s.own().pool().size() >= round).mapToDouble(s -> java.util.stream.IntStream.range(0, s.facts().seats().size())
                    .filter(o -> o != s.seat() && s.facts().seats().get(o).pool().size() >= round).map(o -> s.facts().seats().get(o).pool().get(round - 1)).average().orElse(0)).average().orElse(0);
            int made = (int) of.stream().mapToLong(s -> s.facts().seats().stream().filter(o -> o.end() == End.OUSTED && o.by() == s.seat() && o.out() == round).count()).sum();
            int ousted = (int) of.stream().filter(s -> s.own().end() == End.OUSTED && s.own().out() == round).count();
            int n = pool.size();
            out.add(new TrialReport.Round(r, n, made, ousted, pool.stream().mapToInt(x -> x).average().orElse(0), n == 0 ? 0 : pool.get(n / 4), n == 0 ? 0 : pool.get(n - 1 - n / 4), others));
        }
        return out;
    }

    private static List<CardUse> uses(List<Sitting> of, boolean crypt) {
        Map<Integer, double[]> sums = new TreeMap<>(); // copies, drawn, expected, games, played, lost, kept
        for (Sitting s : of) {
            Map<Integer, Integer> deck = crypt ? s.cards().crypt() : s.cards().library();
            List<Use> uses = crypt ? s.own().crypt() : s.own().library();
            int size = deck.values().stream().mapToInt(n -> n).sum();
            int seen = uses.stream().mapToInt(Use::drawn).sum();
            deck.forEach((card, n) -> {
                double[] x = sums.computeIfAbsent(card, k -> new double[7]);
                x[0] += n;
                x[2] += (double) n * Math.min(seen, size) / size;
            });
            for (Use u : uses) {
                double[] x = sums.computeIfAbsent(u.card(), k -> new double[7]);
                x[1] += u.drawn();
                x[3]++;
                x[4] += u.played();
                x[5] += u.lost();
                x[6] += u.kept();
            }
        }
        return sums.entrySet().stream().map(e -> {
            double[] x = e.getValue();
            return new CardUse(e.getKey(), (int) x[0], (int) x[1], x[2], (int) x[3], (int) x[4], (int) x[5], (int) x[6]);
        }).sorted(Comparator.comparingInt(CardUse::drawn).reversed().thenComparing(Comparator.comparingInt(CardUse::copies).reversed()).thenComparing(CardUse::card)).toList();
    }

    private static double perGame(List<Sitting> of, java.util.function.ToIntFunction<Use> what) {
        return of.stream().mapToInt(s -> s.own().library().stream().mapToInt(what).sum()).average().orElse(0);
    }
}
