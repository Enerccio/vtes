package com.github.enerccio.vtes.bots.draft;

import com.github.enerccio.vtes.bots.event.Event;
import com.github.enerccio.vtes.cards.Discipline;
import com.github.enerccio.vtes.cards.DisciplineLevel;
import com.github.enerccio.vtes.dsl.ir.Ir;
import com.github.enerccio.vtes.engine.DeckList;
import com.github.enerccio.vtes.engine.draft.Draft;
import com.github.enerccio.vtes.engine.draft.LimitedRules;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.ToDoubleFunction;
import java.util.stream.IntStream;

/**
 * What the runs of a product's test say (docs/draft.md, Testing a product).
 * <p>
 * <b>The score</b> of a player is the victory points a game in the rounds before the final; everybody together gets 1 a game at most. It is taken against the average of the players of the
 * same kind, those who pick by judgement or by fancy, or a card that only the latter take would look bad because of who has it.
 * <p>
 * <b>Uncertainty.</b> The players of a run share their points, so the runs are what is independent: every error here is worked out from the runs' shares of a difference
 * ({@link #difference}). With hundreds of cards some look good or bad by chance alone. So a difference is only called {@link Verdict#BETTER} or {@link Verdict#WORSE} when it stands up
 * among all that were looked at with it: by the procedure of Benjamini and Hochberg, about one in twenty of those so called is chance.
 *
 * @param cards       the cards that were opened, by their number
 * @param clans       by how many decks have them
 * @param disciplines so too
 * @param tested      how many cards had games enough to be judged
 */
public record ProductReport(int runs, List<CardLine> cards, List<Group> clans, List<Group> disciplines, Whole whole, int tested) {

    /** With fewer players who have a card, or saw it and don't have it, nothing is said of it; the same for clans and Disciplines. */
    public static final int LEAST = 12;
    /** Nor with fewer runs that they come from. */
    static final int LEAST_RUNS = 8;
    /** About so many of the differences called clear are chance. */
    static final double CHANCE = 0.05;
    /** A Discipline that has less than this part of the library behind it finds too few cards. */
    static final double FEW = 0.1;

    public enum Verdict { BETTER, WORSE, UNCLEAR,
        /** Too few games. */
        UNKNOWN }

    /**
     * A difference between two groups of players in points a game.
     *
     * @param error  its standard error
     * @param margin what may be added or taken away: with 19 in 20 the true one is in between
     */
    public record Difference(double value, double error, double margin, int with, int without, Verdict verdict) {
        public double low() {
            return value - margin;
        }

        public double high() {
            return value + margin;
        }

        private Difference verdict(Verdict v) {
            return new Difference(value, error, margin, with, without, v);
        }
    }

    /**
     * @param opened copies opened, {@code decked} of them that got into a deck
     * @param place  as which card of its booster it was taken on average, 1 for the first
     * @param played in which part of their games those who had it in the deck played it, or had it come out
     * @param score  of the decks with it, against those of players who saw it and don't have it in theirs
     */
    public record CardLine(int card, int opened, double place, int decked, double played, Difference score) {
    }

    /**
     * A clan or a Discipline. A deck has a clan when a third of its crypt is of it, a Discipline when half of its crypt has it.
     *
     * @param decks how many decks have it, {@code part} of all
     * @param cards how many library cards of these decks ask for it and can be played
     * @param few   these are too few
     * @param score of these decks against the others
     */
    public record Group(String name, int decks, double part, double cards, boolean few, Difference score) {
    }

    /** Something that each run has a number for: its average, and how far it may be off. {@code of}: the runs' own, by their numbers in order. */
    public record Average(double value, double margin, List<Double> of) {
        public Average {
            of = List.copyOf(of);
        }

        static Average of(List<Double> of) {
            int n = of.size();
            double mean = of.stream().mapToDouble(x -> x).average().orElse(0);
            double squares = of.stream().mapToDouble(x -> (x - mean) * (x - mean)).sum();
            return new Average(mean, n < 2 ? 0 : critical(n - 1) * Math.sqrt(squares / (n - 1) / n), of);
        }
    }

    /**
     * @param library   the library cards a deck needs, {@code recursions} what comes with it
     * @param few       the part of the decks that has fewer library cards someone in it can play
     * @param unusable  library cards of a deck that nobody in it can play
     * @param vampires  the part of the decks with a crypt that is too small
     * @param rounds    how long a game is
     * @param time      the part of the games that the time limit ended
     * @param broken    games that an error stopped
     */
    public record Whole(int crypt, int library, int recursions, int games, Average few, Average unusable, Average vampires, Average rounds, Average ousts, Average time, int broken) {
    }

    // ---- made of the runs -------------------------------------------------------------------------------------------

    /** A player of a run with their points. */
    private record Seat(int run, ProductRuns.Player player, double score, Set<Integer> deck, Set<Integer> seen) {
    }

    private static final class Tally {
        int opened;
        int places;
        int decked;
        double played;
        int decks;
    }

    /** @param runs any of the test's, each once */
    public static ProductReport of(ProductRuns test, Collection<ProductRuns.Run> runs) {
        List<ProductRuns.Run> all = runs.stream().sorted(Comparator.comparingInt(ProductRuns.Run::number)).toList();
        CardFit fit = test.fit();
        Map<Integer, Tally> tallies = new TreeMap<>();
        List<Seat> seats = new ArrayList<>();
        int rounds = test.setup().rounds();
        for (ProductRuns.Run r : all) {
            Event event = test.event(r.number(), r.results());
            List<Set<Integer>> seen = seen(test, r, tallies);
            double[] vp = new double[r.players().size()];
            event.standings().forEach(s -> vp[s.player()] = s.vp() / rounds);
            int[] games = new int[vp.length];
            for (int round = 1; round <= event.round(); round++) {
                event.tables(round).forEach(t -> t.seats().forEach(p -> games[p]++));
            }
            for (int p = 0; p < vp.length; p++) {
                ProductRuns.Player player = r.players().get(p);
                Set<Integer> deck = new HashSet<>(player.crypt());
                deck.addAll(player.library());
                player.crypt().forEach(c -> tallies.get(c).decked++);
                player.library().forEach(c -> tallies.get(c).decked++);
                for (int c : deck) {
                    Tally t = tallies.get(c);
                    t.decks++;
                    t.played += (double) player.played().getOrDefault(c, 0) / games[p];
                }
                seats.add(new Seat(r.number(), player, vp[p], deck, seen.get(p)));
            }
        }
        seats = against(seats);
        List<Seat> players = seats;
        List<CardLine> cards = new ArrayList<>();
        tallies.forEach((c, t) -> cards.add(new CardLine(c, t.opened, (double) t.places / t.opened, t.decked, t.decks == 0 ? 0 : t.played / t.decks,
                difference(players.stream().filter(s -> s.deck.contains(c) || s.seen.contains(c)).toList(), s -> s.deck.contains(c)))));
        List<CardLine> judged = judge(cards, CardLine::score, (c, d) -> new CardLine(c.card, c.opened, c.place, c.decked, c.played, d));
        return new ProductReport(all.size(), judged, groups(fit, players, true), groups(fit, players, false), whole(test, all),
                (int) judged.stream().filter(c -> c.score.verdict != Verdict.UNKNOWN).count());
    }

    /** What each seat of a run saw, and in which place each card was taken. */
    private static List<Set<Integer>> seen(ProductRuns test, ProductRuns.Run r, Map<Integer, Tally> tallies) {
        Draft d = test.draft(r.number(), r.players().stream().map(p -> List.<Integer>of()).toList());
        List<Set<Integer>> seen = new ArrayList<>();
        r.players().forEach(p -> seen.add(new HashSet<>()));
        Map<Integer, Map<Integer, Integer>> place = new TreeMap<>(); // by seat and booster, the cards taken
        while (!d.over()) {
            for (int s = 0; s < seen.size(); s++) {
                if (!d.pack(s).isEmpty()) {
                    int card = r.players().get(s).picks().get(d.picks(s).size());
                    seen.get(s).addAll(d.pack(s));
                    Tally t = tallies.computeIfAbsent(card, k -> new Tally());
                    t.opened++;
                    t.places += place.computeIfAbsent(s, k -> new TreeMap<>()).merge(d.round(s), 1, Integer::sum);
                    d.pick(s, card);
                }
            }
        }
        return seen;
    }

    /** The scores against the average of the players of the same kind. */
    private static List<Seat> against(List<Seat> seats) {
        double steady = seats.stream().filter(s -> !s.player.fancy()).mapToDouble(Seat::score).average().orElse(0);
        double fancy = seats.stream().filter(s -> s.player.fancy()).mapToDouble(Seat::score).average().orElse(0);
        return seats.stream().map(s -> new Seat(s.run, s.player, s.score - (s.player.fancy() ? fancy : steady), s.deck, s.seen)).toList();
    }

    /**
     * The difference between the average score of those who have something and of the others. Each run has a part in it, which is as far from none as the run's players are from their
     * group's average; the squares of these parts give the error.
     */
    private static Difference difference(List<Seat> seats, Predicate<Seat> has) {
        List<Seat> with = seats.stream().filter(has).toList();
        List<Seat> without = seats.stream().filter(has.negate()).toList();
        if (with.isEmpty() || without.isEmpty()) {
            return new Difference(0, 0, 0, with.size(), without.size(), Verdict.UNKNOWN);
        }
        double a = with.stream().mapToDouble(Seat::score).average().orElseThrow();
        double b = without.stream().mapToDouble(Seat::score).average().orElseThrow();
        Map<Integer, Double> parts = new TreeMap<>();
        with.forEach(s -> parts.merge(s.run, (s.score - a) / with.size(), Double::sum));
        without.forEach(s -> parts.merge(s.run, -(s.score - b) / without.size(), Double::sum));
        int n = parts.size();
        double error = n < 2 ? 0 : Math.sqrt(parts.values().stream().mapToDouble(x -> x * x).sum() * n / (n - 1));
        long runsWith = Math.min(with.stream().mapToInt(Seat::run).distinct().count(), without.stream().mapToInt(Seat::run).distinct().count());
        boolean enough = with.size() >= LEAST && without.size() >= LEAST && runsWith >= LEAST_RUNS && error > 0;
        return new Difference(a - b, error, n < 2 ? 0 : critical(n - 1) * error, with.size(), without.size(), enough ? Verdict.UNCLEAR : Verdict.UNKNOWN);
    }

    // ---- what is chance ---------------------------------------------------------------------------------------------

    /** How many errors to either side hold 19 of 20 cases, for a number that rests on so many others (Student's distribution). */
    static double critical(int freedom) {
        double z = 1.959964;
        double n = Math.max(1, freedom);
        return freedom == 1 ? 12.706 : freedom == 2 ? 4.303 : z + (z * z * z + z) / (4 * n) + (5 * Math.pow(z, 5) + 16 * z * z * z + 3 * z) / (96 * n * n);
    }

    /** The chance to be as far off as that by luck, to either side. */
    static double chance(double errors, int freedom) {
        double t = Math.abs(errors);
        double z = t * (1 - 1.0 / (4 * freedom)) / Math.sqrt(1 + t * t / (2 * freedom));
        // Abramowitz and Stegun 26.2.17
        double k = 1 / (1 + 0.2316419 * z);
        double tail = Math.exp(-z * z / 2) / Math.sqrt(2 * Math.PI) * k * (0.319381530 + k * (-0.356563782 + k * (1.781477937 + k * (-1.821255978 + k * 1.330274429))));
        return Math.min(1, 2 * tail);
    }

    /** Which of these stand up among all: those up to the last one, by their chances, whose chance is no more than its place among them times {@link #CHANCE} (Benjamini and Hochberg 1995). */
    static boolean[] clear(double[] chances) {
        Integer[] order = IntStream.range(0, chances.length).boxed().sorted(Comparator.comparingDouble(i -> chances[i])).toArray(Integer[]::new);
        int last = -1;
        for (int i = 0; i < order.length; i++) {
            if (chances[order[i]] <= CHANCE * (i + 1) / order.length) {
                last = i;
            }
        }
        boolean[] out = new boolean[chances.length];
        for (int i = 0; i <= last; i++) {
            out[order[i]] = true;
        }
        return out;
    }

    private interface With<T> {
        T with(T of, Difference d);
    }

    private static <T> List<T> judge(List<T> of, Function<T, Difference> which, With<T> with) {
        List<T> known = of.stream().filter(x -> which.apply(x).verdict != Verdict.UNKNOWN).toList();
        double[] chances = known.stream().mapToDouble(x -> {
            Difference d = which.apply(x);
            return chance(d.value / d.error, Math.min(d.with, d.without) - 1);
        }).toArray();
        boolean[] clear = clear(chances);
        List<T> out = new ArrayList<>(of);
        for (int i = 0; i < clear.length; i++) {
            if (clear[i]) {
                Difference d = which.apply(known.get(i));
                out.set(out.indexOf(known.get(i)), with.with(known.get(i), d.verdict(d.value > 0 ? Verdict.BETTER : Verdict.WORSE)));
            }
        }
        return List.copyOf(out);
    }

    // ---- clans, Disciplines and the whole ---------------------------------------------------------------------------

    private static Set<Discipline> disciplines(Ir.CardProgram p) {
        Set<Discipline> out = EnumSet.noneOf(Discipline.class);
        p.traits().disciplines().forEach(g -> g.forEach(d -> out.add(d.discipline())));
        if (!p.traits().crypt()) {
            p.modes().forEach(m -> m.selector().disciplines().stream().map(DisciplineLevel::discipline).forEach(out::add));
        }
        return out;
    }

    private static Set<String> names(Ir.CardProgram p, boolean clans) {
        Set<String> out = new HashSet<>();
        if (clans) {
            if (!p.traits().clans().isEmpty()) {
                out.addAll(Arrays.asList(DeckList.clan(p).split("/")));
            }
        } else {
            disciplines(p).forEach(d -> out.add(d.names().getLast()));
        }
        return out;
    }

    private static List<Group> groups(CardFit fit, List<Seat> seats, boolean clans) {
        Map<Integer, Set<String>> of = new java.util.HashMap<>();
        Function<Integer, Set<String>> names = c -> of.computeIfAbsent(c, k -> names(fit.card(k), clans));
        Map<Seat, Set<String>> decks = new java.util.IdentityHashMap<>();
        Set<String> all = new java.util.TreeSet<>();
        for (Seat s : seats) {
            Map<String, Integer> count = new TreeMap<>();
            s.player.crypt().forEach(c -> names.apply(c).forEach(n -> count.merge(n, 1, Integer::sum)));
            count.values().removeIf(n -> n * (clans ? 3 : 2) < s.player.crypt().size());
            decks.put(s, count.keySet());
            all.addAll(count.keySet());
        }
        List<Group> out = new ArrayList<>();
        for (String name : all) {
            List<Seat> having = seats.stream().filter(s -> decks.get(s).contains(name)).toList();
            double cards = having.stream().mapToLong(s -> s.player.library().stream().filter(c -> names.apply(c).contains(name) && playable(fit, s.player, c)).count()).average().orElse(0);
            double size = having.stream().mapToInt(s -> s.player.library().size()).average().orElse(1);
            out.add(new Group(name, having.size(), (double) having.size() / seats.size(), cards, !clans && cards < FEW * size, difference(seats, s -> decks.get(s).contains(name))));
        }
        return judge(out, Group::score, (g, d) -> new Group(g.name, g.decks, g.part, g.cards, g.few, d)).stream()
                .sorted(Comparator.comparingInt(Group::decks).reversed().thenComparing(Group::name)).toList();
    }

    private static boolean playable(CardFit fit, ProductRuns.Player p, int library) {
        return p.crypt().stream().anyMatch(v -> fit.use(v, library) > 0);
    }

    private static Whole whole(ProductRuns test, List<ProductRuns.Run> runs) {
        LimitedRules rules = test.rules();
        CardFit fit = test.fit();
        ToDoubleFunction<ProductRuns.Player> unusable = p -> p.library().stream().filter(c -> !playable(fit, p, c)).count();
        return new Whole(rules.crypt(), rules.library(), rules.recursions(), runs.stream().mapToInt(r -> r.results().size()).sum(),
                players(runs, p -> p.library().size() - unusable.applyAsDouble(p) < rules.library() ? 1 : 0),
                players(runs, unusable),
                players(runs, p -> p.crypt().size() < rules.crypt() ? 1 : 0),
                average(runs, r -> r.results().stream().mapToDouble(g -> (double) g.turns() / g.vps().size()).average().orElse(0)),
                average(runs, r -> r.ousts().stream().mapToInt(x -> x).average().orElse(0)),
                average(runs, r -> r.results().stream().mapToInt(g -> g.end() == Event.End.TIME ? 1 : 0).average().orElse(0)),
                (int) runs.stream().flatMap(r -> r.results().stream()).filter(g -> g.end() == Event.End.BROKEN).count());
    }

    private static Average players(List<ProductRuns.Run> runs, ToDoubleFunction<ProductRuns.Player> of) {
        return average(runs, r -> r.players().stream().mapToDouble(of).average().orElse(0));
    }

    private static Average average(List<ProductRuns.Run> runs, ToDoubleFunction<ProductRuns.Run> of) {
        return Average.of(runs.stream().map(of::applyAsDouble).toList());
    }

    // ---- two tests --------------------------------------------------------------------------------------------------

    /** A number of two tests. {@code change} of the second against the first with its margin; {@code clear}: more than chance. */
    public record Change(double before, double after, double change, double margin, boolean clear) {
    }

    /** A card in two tests; its line is null where it was not opened. {@code score}: the change of its score, null when one of them doesn't know it. */
    public record CardChange(int card, CardLine before, CardLine after, Change score) {
    }

    /**
     * Two versions of a product.
     *
     * @param paired the tests have the same setup and so the same seeds, and were compared run by run
     */
    public record Comparison(boolean paired, Change few, Change unusable, Change rounds, Change ousts, Change time, List<CardChange> cards) {
    }

    /** @param same the tests have the same setup: their runs are compared one by one */
    public static Comparison compare(ProductReport before, ProductReport after, boolean same) {
        boolean paired = same && before.runs == after.runs;
        Function<Function<Whole, Average>, Change> of = f -> change(f.apply(before.whole), f.apply(after.whole), paired);
        Map<Integer, CardLine> a = new TreeMap<>();
        Map<Integer, CardLine> b = new TreeMap<>();
        before.cards.forEach(c -> a.put(c.card, c));
        after.cards.forEach(c -> b.put(c.card, c));
        List<Integer> all = java.util.stream.Stream.concat(a.keySet().stream(), b.keySet().stream()).distinct().sorted().toList();
        List<Integer> known = all.stream().filter(c -> known(a.get(c)) && known(b.get(c))).toList();
        boolean[] clear = clear(known.stream().mapToDouble(c -> chance((b.get(c).score.value - a.get(c).score.value) / error(a.get(c), b.get(c)), freedom(a.get(c), b.get(c)))).toArray());
        List<CardChange> cards = new ArrayList<>();
        for (int c : all) {
            int i = known.indexOf(c);
            CardLine x = a.get(c);
            CardLine y = b.get(c);
            cards.add(new CardChange(c, x, y, i < 0 ? null
                    : new Change(x.score.value, y.score.value, y.score.value - x.score.value, critical(freedom(x, y)) * error(x, y), clear[i])));
        }
        return new Comparison(paired, of.apply(Whole::few), of.apply(Whole::unusable), of.apply(Whole::rounds), of.apply(Whole::ousts), of.apply(Whole::time), List.copyOf(cards));
    }

    private static boolean known(CardLine c) {
        return c != null && c.score.verdict != Verdict.UNKNOWN;
    }

    private static double error(CardLine a, CardLine b) {
        return Math.hypot(a.score.error, b.score.error);
    }

    private static int freedom(CardLine a, CardLine b) {
        return Math.min(Math.min(a.score.with, a.score.without), Math.min(b.score.with, b.score.without)) - 1;
    }

    private static Change change(Average a, Average b, boolean paired) {
        double margin = paired ? Average.of(IntStream.range(0, a.of.size()).mapToObj(i -> b.of.get(i) - a.of.get(i)).toList()).margin : Math.hypot(a.margin, b.margin);
        double by = b.value - a.value;
        return new Change(a.value, b.value, by, margin, Math.abs(by) > margin && margin > 0);
    }
}
