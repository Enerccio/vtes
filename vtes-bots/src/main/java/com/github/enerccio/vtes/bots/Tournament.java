package com.github.enerccio.vtes.bots;

import com.github.enerccio.vtes.engine.Agent;
import com.github.enerccio.vtes.engine.CardRegistry;
import com.github.enerccio.vtes.engine.Deck;
import com.github.enerccio.vtes.engine.Game;
import com.github.enerccio.vtes.engine.PlayerState;
import com.github.enerccio.vtes.engine.Vp;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.LongFunction;
import java.util.stream.IntStream;

/**
 * Measures one bot against another (docs/design.md, Bots: the tournament harness). Each game seats the candidate in one
 * seat and the baseline in all the others; the candidate's seat and the decks' seats rotate from game to game, so every
 * deck is played by both bots from every seat. A game is won by the Methuselah with the most victory points, even if
 * ousted, and a tie has no winner (Rulebook p. 37); a game stopped by the turn limit is scored the same way, on the
 * victory points so far. The candidate's score counts a win as 1 and a tie of k Methuselahs as 1/k, so with one
 * candidate among {@code players} seats a bot as strong as the baseline scores 1/{@code players} of the games. It also
 * counts the candidate's decisions by question kind, to show which rules are used at all.
 * <p>
 * {@link Scoring#TOURNAMENT} scores as a VEKN tournament round does instead (Tournament Rules 3.1.1, 3.7): the turn
 * limit stands for the round's time limit, each Methuselah not ousted when it is reached gets 1/2 victory point, and
 * only a game win counts: at least 2 victory points and more than anyone else, so a timed-out game often has no winner.
 * <p>
 * Games are independent and seeded, so they run in parallel and the result is the same for the same arguments.
 */
public final class Tournament {

    static final boolean BARGAINS = Boolean.getBoolean("tournament.bargains");
    static final boolean PLEAS = Boolean.getBoolean("tournament.pleas");

    /** A bot and how to make one for a game from a seed. */
    public record Entry(String name, LongFunction<Agent> make) {
    }

    /** How a game is scored. */
    public enum Scoring {
        /** The rulebook's: the most victory points wins, even with one, and a tie of k shares the win (p. 37). */
        RULEBOOK,
        /**
         * A VEKN tournament round's: at the time limit (the turn limit here) each Methuselah still in the game gets
         * 1/2 victory point (Tournament Rules 3.7.2), and a game win needs at least 2 victory points and more than
         * any other Methuselah; a tie is no win for anyone (3.7.1).
         */
        TOURNAMENT
    }

    /** One game's outcome for the candidate; {@code decided} if anyone won it. */
    record Game1(int seat, String deck, boolean won, boolean tie, double share, double vp, double othersVp, int turns,
                 boolean over, boolean stuck, boolean decided, Map<String, Integer> kinds, String error) {
    }

    /** The candidate's record over the games. */
    public record Result(String candidate, String baseline, int players, int games, int wins, int ties, int losses,
                         double share, double meanVp, double baselineMeanVp, double meanTurns, int unfinished, int stuck,
                         long millis, List<String> perDeck, Map<String, Integer> kinds, List<String> errors,
                         Scoring scoring, int decided) {

        /** The share of games won, a tie of k counting 1/k: an equal bot scores 1/{@code players}. */
        public double winRate() {
            return games == 0 ? 0 : share / games;
        }

        /**
         * What an equal bot wins: one seat in {@code players}, of the games anyone won under {@link Scoring#TOURNAMENT}
         * (a rulebook tie still shares the win).
         */
        public double expected() {
            return scoring == Scoring.RULEBOOK || games == 0 ? 1.0 / players : (double) decided / games / players;
        }

        /** The Wilson 95% interval of the win rate. */
        public double[] interval() {
            double z = 1.96;
            double n = games;
            double p = winRate();
            double centre = (p + z * z / (2 * n)) / (1 + z * z / n);
            double half = z * Math.sqrt(p * (1 - p) / n + z * z / (4 * n * n)) / (1 + z * z / n);
            return new double[]{centre - half, centre + half};
        }

        @Override
        public String toString() {
            double[] ci = interval();
            StringBuilder b = new StringBuilder(String.format(Locale.ROOT,
                    "%s vs %s, %d players, %d games%s: %d won, %d tied, %d lost; score %.1f%% (95%% %.1f-%.1f%%, "
                            + "equal %.1f%%); VP %.2f vs %.2f a seat; %.1f turns; %d at the turn limit, %d stuck; %d ms",
                    candidate, baseline, players, games,
                    scoring == Scoring.TOURNAMENT ? " (tournament scoring, " + decided + " won by anyone)" : "", wins, ties, losses, 100 * winRate(), 100 * ci[0], 100 * ci[1],
                    100 * expected(), meanVp, baselineMeanVp, meanTurns, unfinished, stuck, millis));
            for (String d : perDeck) {
                b.append("\n  ").append(d);
            }
            for (String e : errors) {
                b.append("\n  ERROR ").append(e);
            }
            b.append("\n  the candidate's decisions (2 or more options): ").append(kinds);
            return b.toString();
        }
    }

    private Tournament() {
    }

    /**
     * Plays {@code games} games of {@code players} seats, the decks dealt to the seats in rotation from {@code decks}.
     *
     * @param turnLimit the last turn of a game
     */
    public static Result run(CardRegistry registry, List<Deck> decks, Entry candidate, Entry baseline, int players,
                             int games, long seed, int turnLimit) {
        return run(registry, decks, candidate, baseline, players, games, seed, turnLimit, Scoring.RULEBOOK);
    }

    /** As {@link #run(CardRegistry, List, Entry, Entry, int, int, long, int)}, scored by {@code scoring}. */
    public static Result run(CardRegistry registry, List<Deck> decks, Entry candidate, Entry baseline, int players,
                             int games, long seed, int turnLimit, Scoring scoring) {
        return run(registry, decks, candidate, baseline, players, games, seed, turnLimit, scoring, null);
    }

    /**
     * As above, the candidate always playing {@code candidateDeck} (null: the decks rotate for it too), the other seats'
     * decks rotating as before: how a bot plays one deck (a deck plan, docs/design.md) against the same tables.
     */
    public static Result run(CardRegistry registry, List<Deck> decks, Entry candidate, Entry baseline, int players,
                             int games, long seed, int turnLimit, Scoring scoring, Deck candidateDeck) {
        long start = System.nanoTime();
        List<Game1> all = IntStream.range(0, games).parallel()
                .mapToObj(i -> one(registry, decks, candidate, baseline, players, i, seed, turnLimit, scoring,
                        candidateDeck))
                .toList();
        // a game the engine failed in is reported, not scored
        List<String> errors = all.stream().filter(r -> r.error != null).map(Game1::error).toList();
        List<Game1> results = all.stream().filter(r -> r.error == null).toList();
        games = results.size();
        int wins = 0;
        int ties = 0;
        int unfinished = 0;
        int stuck = 0;
        int decided = 0;
        double vp = 0;
        double others = 0;
        double turns = 0;
        double share = 0;
        Map<String, Integer> kinds = new TreeMap<>();
        for (Game1 r : results) {
            share += r.share;
            r.kinds.forEach((k, n) -> kinds.merge(k, n, Integer::sum));
            if (r.won) {
                wins++;
            } else if (r.tie) {
                ties++;
            }
            vp += r.vp;
            others += r.othersVp;
            turns += r.turns;
            if (!r.over) {
                unfinished++;
            }
            if (r.stuck) {
                stuck++;
            }
            if (r.decided) {
                decided++;
            }
        }
        List<String> perDeck = new ArrayList<>();
        for (String d : results.stream().map(Game1::deck).distinct().sorted().toList()) {
            List<Game1> rs = results.stream().filter(r -> r.deck.equals(d)).toList();
            double w = rs.stream().mapToDouble(Game1::share).sum();
            perDeck.add(String.format(Locale.ROOT, "as %s: %.1f of %d", d, w, rs.size()));
        }
        int n = Math.max(1, games);
        return new Result(candidate.name(), baseline.name(), players, games, wins, ties, games - wins - ties, share,
                vp / n, others / n, turns / n, unfinished, stuck, (System.nanoTime() - start) / 1_000_000, perDeck, kinds,
                errors, scoring, decided);
    }

    /**
     * Two decks with the same unique vampire (The unnamed in "unnamed" and "Unnamed with snakes") would contest it
     * whenever both drew it (Rulebook p. 17), a game neither deck is built for: a seat whose deck shares a unique crypt
     * card with a deck seated before it (the candidate's fixed deck first) gets the next deck in the list that shares
     * none and isn't seated already, if there is one.
     */
    static void apart(CardRegistry registry, List<Deck> table, List<Deck> decks, int fixedSeat, boolean fixed) {
        List<Integer> order = new ArrayList<>();
        if (fixed) {
            order.add(fixedSeat);
        }
        for (int s = 0; s < table.size(); s++) {
            if (!fixed || s != fixedSeat) {
                order.add(s);
            }
        }
        List<Deck> seated = new ArrayList<>();
        for (int s : order) {
            Deck d = table.get(s);
            Deck first = d;
            if (seated.stream().anyMatch(o -> shareUnique(registry, o, first))) {
                int at = decks.indexOf(first);
                for (int k = 1; k < decks.size(); k++) {
                    Deck other = decks.get((at + k) % decks.size());
                    if (seated.stream().noneMatch(o -> o == other || shareUnique(registry, o, other))) {
                        d = other;
                        table.set(s, d);
                        break;
                    }
                }
            }
            seated.add(d);
        }
    }

    /** Whether the two decks' crypts have a unique vampire in common (by name: a card's other printings contest it). */
    static boolean shareUnique(CardRegistry registry, Deck a, Deck b) {
        if (a == b) {
            return false; // the same deck at two seats: a table of copies, as the precons are played
        }
        java.util.Set<String> names = new java.util.HashSet<>();
        for (int id : a.crypt()) {
            registry.find(id).filter(p -> !p.traits().text().contains("Non-unique")).ifPresent(p -> names.add(p.name()));
        }
        for (int id : b.crypt()) {
            if (registry.find(id).filter(p -> !p.traits().text().contains("Non-unique") && names.contains(p.name())).isPresent()) {
                return true;
            }
        }
        return false;
    }

    /** The victory points of the seats at the end of a game, the most of them, how many have that many, and whether anyone won. */
    public record Score(double[] vps, double best, long top, boolean decided) {
        public boolean won(int seat) {
            return decided && top == 1 && vps[seat] == best;
        }
    }

    /** @param done the game came to its end or its turn limit, it didn't get stuck */
    public static Score score(Game g, boolean done, Scoring scoring) {
        double[] vps = new double[g.players().size()];
        for (PlayerState p : g.players()) {
            Vp v = p.vp();
            vps[p.seat()] = (double) v.num() / v.den();
            if (scoring == Scoring.TOURNAMENT && done && !g.over() && !p.ousted()) {
                vps[p.seat()] += 0.5; // 3.7.2: 1/2 victory point to each Methuselah still in the game at the time limit
            }
            if (scoring == Scoring.TOURNAMENT && p.withdrawn()) {
                vps[p.seat()] -= 0.5; // 3.7.2: only half a victory point for withdrawing, where the rulebook gives a full one
            }
        }
        double best = Arrays.stream(vps).max().orElse(0);
        long top = Arrays.stream(vps).filter(v -> v == best).count();
        // 3.7.1: a game win needs at least 2 victory points and more than anyone else
        return new Score(vps, best, top, scoring == Scoring.RULEBOOK || top == 1 && best >= 2);
    }

    private static Game1 one(CardRegistry registry, List<Deck> decks, Entry candidate, Entry baseline, int players,
                             int i, long seed, int turnLimit, Scoring scoring, Deck candidateDeck) {
        int seat = i % players;
        int rotation = i / players;
        List<Deck> table = new ArrayList<>();
        int n = decks.size();
        // the seats' decks are spaced by a step that grows each time the rotation has gone round all the decks, so over
        // n * (n - 1) rotations every pair of decks meets
        int step = n < 2 ? 0 : 1 + (rotation / n) % (n - 1);
        for (int s = 0; s < players; s++) {
            table.add(decks.get((rotation + s * step) % n));
        }
        if (candidateDeck != null) {
            table.set(seat, candidateDeck);
        }
        apart(registry, table, decks, seat, candidateDeck != null);
        long gameSeed = seed * 1_000_003L + i;
        Game g = Game.start(registry, table, gameSeed);
        g.turnLimit(turnLimit);
        g.bargains(BARGAINS).pleas(PLEAS); // -Dtournament.bargains=true: the table may strike bargains (docs/design.md, Bots → Bargains)
        Agent[] bots = new Agent[players];
        Map<String, Integer> kinds = new TreeMap<>();
        for (int s = 0; s < players; s++) {
            long botSeed = gameSeed * 31 + s;
            if (s == seat) {
                Agent a = candidate.make().apply(botSeed);
                bots[s] = (v, q) -> {
                    if (q.options().size() > 1) {
                        kinds.merge(q.kind(), 1, Integer::sum);
                    }
                    return a.choose(v, q);
                };
            } else {
                bots[s] = baseline.make().apply(botSeed);
            }
        }
        boolean done;
        try {
            done = g.play(x -> bots[x], 200_000);
        } catch (RuntimeException e) {
            return new Game1(seat, table.get(seat).name(), false, false, 0, 0, 0, g.turnNumber(), false, false, false,
                    kinds,
                    "game " + i + " (seed " + gameSeed + ", candidate in seat " + seat + ", decks "
                            + table.stream().map(Deck::name).toList() + ", turn " + g.turnNumber() + "): " + e);
        }
        Score score = score(g, done, scoring);
        double[] vps = score.vps;
        double best = score.best;
        long top = score.top;
        boolean decided = score.decided;
        boolean won = vps[seat] == best && top == 1 && decided;
        boolean tie = vps[seat] == best && top > 1;
        double othersVp = players < 2 ? 0
                : (IntStream.range(0, players).mapToDouble(s -> vps[s]).sum() - vps[seat]) / (players - 1);
        double share = scoring == Scoring.RULEBOOK ? (vps[seat] == best ? 1.0 / top : 0) : (won ? 1 : 0);
        return new Game1(seat, table.get(seat).name(), won, tie, share, vps[seat], othersVp, g.turnNumber(), g.over(),
                !done, decided, kinds, null);
    }
}
