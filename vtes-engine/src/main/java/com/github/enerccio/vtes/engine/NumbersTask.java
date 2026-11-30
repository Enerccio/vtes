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

    enum Kind { GAME, PRANK }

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

    NumbersTask(Game g, Kind kind, int you, int source, int youMax, int othersMax) {
        this.kind = kind;
        this.you = you;
        this.source = source;
        this.youMax = youMax;
        this.othersMax = othersMax;
        this.others = AuctionTask.clockwise(g, g.prey(you), you);
    }

    @Override
    protected Step step(Game g) {
        if (done) {
            return DONE;
        }
        for (int m : others) {
            if (!chosen.containsKey(m)) {
                return ask(choice(g, m, othersMax, "choose a number in secret"));
            }
        }
        if (kind == Kind.GAME && !chosen.containsKey(you)) {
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
        resolve(g);
        done = true;
        return DONE;
    }

    private Question choice(Game g, int seat, int max, String what) {
        List<Question.Option> options = new ArrayList<>();
        for (int n = 1; n <= max; n++) {
            options.add(Question.Option.of("number:" + n, String.valueOf(n)));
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
