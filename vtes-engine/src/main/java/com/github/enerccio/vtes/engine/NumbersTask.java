package com.github.enerccio.vtes.engine;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Numbers chosen in secret and revealed at once. The engine asks one Methuselah at a time, but a choice is kept in this
 * task, out of every view, until all are made, so it is the same game as hands held out and opened together.
 * <ul>
 * <li>{@link Kind#GAME} (Game of Malkav): each other Methuselah chooses 1 to {@code othersMax}, the player 1 to
 * {@code youMax}; each gains the pool they chose, unless another chose exactly 1 less, and then burns that much
 * instead. All of it at once (ENGINE-CONV-008).</li>
 * <li>{@link Kind#PRANK} (Malkavian Prank): each other Methuselah holds 1 to {@code othersMax}; the player then guesses
 * each one's number. A right guess takes that much pool from that Methuselah, a wrong one gives them that much from
 * the blood bank.</li>
 * </ul>
 */
final class NumbersTask extends Task {

    enum Kind { GAME, PRANK, RPS }

    private final Kind kind;
    private final int you;
    private final int source;
    private final int youMax;
    private final int othersMax;
    private final List<Integer> others;
    /** The numbers chosen so far (immutable, reassigned). */
    private Map<Integer, Integer> chosen = Map.of();
    /** Prank: the guesses made so far. */
    private Map<Integer, Integer> guessed = Map.of();
    private boolean done;
    /** Rock-Paper-Scissors: the pool at stake, 1 more after each tie. */
    private int stakes;
    /** "If you tie, you each discard 1 card at random. Otherwise, the loser discards their hand" (Cracking the Wall). */
    private boolean discards;
    private boolean finished;

    /**
     * Rock-Paper-Scissors (Malkavian Game): the player and one other Methuselah each choose in secret; the winner steals
     * the stakes from the loser; a tie plays again for 1 more.
     */
    NumbersTask(Game g, int you, int source, int opponent, int stakes) {
        this.kind = Kind.RPS;
        this.you = you;
        this.source = source;
        this.youMax = 3;
        this.othersMax = 3;
        this.others = List.of(opponent);
        this.stakes = stakes;
    }

    NumbersTask(Game g, int you, int source, int opponent, int stakes, boolean discards) {
        this(g, you, source, opponent, stakes);
        this.discards = discards;
    }

    /** Discard cards of a hand, each replaced (Cracking the Wall). */
    private static void discard(Game g, int seat, int n, boolean random) {
        java.util.List<Integer> hand = new ArrayList<>(g.player(seat).zone(Zone.HAND));
        for (int i = 0; i < n && !hand.isEmpty(); i++) {
            int c = random ? hand.remove(g.rng.nextInt(hand.size())) : hand.removeFirst();
            g.log(g.seatName(seat) + " discards " + g.name(c) + (random ? " at random" : ""));
            g.move(c, Zone.ASH_HEAP, g.card(c).owner);
            g.replace(seat, c, -1, null, java.util.Map.of());
        }
    }

    private static final String[] RPS = {"rock", "paper", "scissors"};

    NumbersTask(Game g, Kind kind, int you, int source, int youMax, int othersMax) {
        if (othersMax < 1 || kind == Kind.GAME && youMax < 1) {
            throw new Unsupported("no number to choose from");
        }
        this.kind = kind;
        this.you = you;
        this.source = source;
        this.youMax = youMax;
        this.othersMax = othersMax;
        this.others = AuctionTask.clockwise(g, g.prey(you), you);
    }

    @Override
    protected Step step(Game g) {
        if (finished) {
            return DONE; // the discards' replacements ran (Cracking the Wall)
        }
        if (done) {
            return DONE;
        }
        for (int m : others) {
            if (!chosen.containsKey(m)) {
                return ask(choice(g, m, othersMax, "choose a number in secret"));
            }
        }
        if ((kind == Kind.GAME || kind == Kind.RPS) && !chosen.containsKey(you)) {
            return ask(choice(g, you, youMax, "choose a number in secret"));
        }
        if (kind == Kind.PRANK) {
            for (int m : others) {
                if (!guessed.containsKey(m)) {
                    List<Question.Option> options = new ArrayList<>();
                    for (int n = 1; n <= othersMax; n++) {
                        options.add(Question.Option.of("guess:" + m + ":" + n, "guess " + n + " for " + g.seatName(m)));
                    }
                    return ask(new Question(you, "numbers.guess", g.name(source) + ": guess " + g.seatName(m) + "'s number",
                            options, false));
                }
            }
        }
        done = true;
        resolve(g);
        return done ? DONE : AGAIN;
    }

    private Question choice(Game g, int seat, int max, String what) {
        List<Question.Option> options = new ArrayList<>();
        for (int n = 1; n <= max; n++) {
            options.add(Question.Option.of("number:" + n, kind == Kind.RPS ? RPS[n - 1] : String.valueOf(n)));
        }
        return new Question(seat, "numbers.choose", g.name(source) + ": " + what, options, false);
    }

    @Override
    protected void answer(Game g, Question q, Question.Option chosenOption) {
        String[] parts = chosenOption.id().split(":");
        if (parts[0].equals("guess")) {
            Map<Integer, Integer> m = new HashMap<>(guessed);
            m.put(Integer.parseInt(parts[1]), Integer.parseInt(parts[2]));
            guessed = Map.copyOf(m);
            g.log(g.seatName(you) + " guesses " + parts[2] + " for " + g.seatName(Integer.parseInt(parts[1])));
        } else {
            Map<Integer, Integer> m = new HashMap<>(chosen);
            m.put(q.seat(), Integer.parseInt(parts[1]));
            chosen = Map.copyOf(m);
            g.log(g.seatName(q.seat()) + " chooses a number");
        }
    }

    private void resolve(Game g) {
        String what = g.name(source);
        if (kind == Kind.RPS) {
            int other = others.getFirst();
            int a = chosen.get(you);
            int b = chosen.get(other);
            g.log("revealed: " + g.seatName(you) + " " + RPS[a - 1] + ", " + g.seatName(other) + " " + RPS[b - 1]);
            if (a == b && discards) {
                g.log("a tie: each discards 1 card at random");
                discard(g, you, 1, true);
                discard(g, other, 1, true);
                finished = true;
                done = false;
                return;
            }
            if (a == b) {
                stakes++;
                chosen = Map.of();
                done = false;
                g.log("a tie: again, for " + stakes);
                return;
            }
            // paper (2) beats rock (1), scissors (3) beat paper, rock beats scissors
            boolean youWin = a == b % 3 + 1;
            int winner = youWin ? you : other;
            int loser = youWin ? other : you;
            if (discards) {
                g.log(g.seatName(loser) + " loses and discards their hand");
                discard(g, loser, g.player(loser).zone(Zone.HAND).size(), false);
                finished = true;
                done = false;
                return;
            }
            int n = Math.min(stakes, Math.max(0, g.player(loser).pool()));
            g.batch++;
            g.burnPool(loser, stakes, what);
            g.gainPool(winner, n, what);
            g.endBatch();
            return;
        }
        List<Integer> all = new ArrayList<>(others);
        if (kind == Kind.GAME) {
            all.add(you);
        }
        StringBuilder shown = new StringBuilder("revealed:");
        for (int m : all) {
            shown.append(' ').append(g.seatName(m)).append(' ').append(chosen.get(m));
        }
        g.log(shown.toString());
        g.batch++;
        for (int m : all) {
            int n = chosen.get(m);
            if (kind == Kind.GAME) {
                boolean undercut = all.stream().anyMatch(o -> o != m && chosen.get(o) == n - 1);
                if (undercut) {
                    g.burnPool(m, n, what);
                } else {
                    g.gainPool(m, n, what);
                }
            } else if (guessed.get(m) == n) {
                g.burnPool(m, n, what);
                g.gainPool(you, n, what);
            } else {
                g.gainPool(m, n, what);
            }
        }
        g.endBatch();
    }
}
