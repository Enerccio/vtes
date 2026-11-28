package com.github.enerccio.vtes.engine;

import java.util.ArrayList;
import java.util.List;

/**
 * Bargains between Methuselahs (docs/design.md, Bots → Bargains): promises made at the table, which the rules don't
 * enforce. The engine only asks the questions, keeps the promises on public record and notes when one is broken; each
 * agent decides whether to keep its word (at a real table a deal is kept because the same people play again). A game
 * has them only if {@link Game#bargains(boolean)} turns them on, so older saved games replay as they were.
 */
public final class Bargains {

    private Bargains() {
    }

    /** "Don't bleed" ({@code by} doesn't bleed {@code other}). */
    public static final String NO_BLEED = "no_bleed";
    /** "Don't block" ({@code by} doesn't attempt to block actions of {@code other}'s minions). */
    public static final String NO_BLOCK = "no_block";

    /**
     * A promise: {@code by} won't do {@code kind} to {@code other} until the end of turn {@code turn}. Broken once an
     * action of {@code by} went against it; it stays on record (a grudge).
     */
    public record Promise(int by, String kind, int other, int turn, boolean broken) {
        public boolean active(int turnNumber) {
            return !broken && turn >= turnNumber;
        }
    }

    static boolean active(Game g, int by, String kind, int other) {
        for (Promise p : g.promises) {
            if (p.by() == by && p.kind().equals(kind) && p.other() == other && p.active(g.turnNumber)) {
                return true;
            }
        }
        return false;
    }

    /** {@code by} did {@code kind} to {@code other}: an active promise not to is broken, and logged. */
    static void breach(Game g, int by, String kind, int other) {
        if (g.promises.isEmpty()) {
            return;
        }
        List<Promise> out = new ArrayList<>();
        for (Promise p : g.promises) {
            if (p.by() == by && p.kind().equals(kind) && p.other() == other && p.active(g.turnNumber)) {
                g.log(g.seatName(by) + " breaks the bargain with " + g.seatName(other) + " (" + label(p.kind()) + ")");
                out.add(new Promise(p.by(), p.kind(), p.other(), p.turn(), true));
            } else {
                out.add(p);
            }
        }
        g.promises = new ArrayList<>(out);
    }

    static String label(String kind) {
        return switch (kind) {
            case NO_BLEED -> "no bleed";
            case NO_BLOCK -> "no block";
            default -> kind;
        };
    }

    /**
     * The bargaining at the start of the turn player's minion phase: a truce with their prey for this turn, the turn
     * player not bleeding the prey and the prey not blocking the turn player's actions. The turn player may offer it;
     * if they don't, the prey may. The other side accepts or declines.
     */
    static final class TruceTask extends Task {

        private enum State { OFFER_T, ANSWER_P, OFFER_P, ANSWER_T, END }

        private State state = State.OFFER_T;

        @Override
        protected Step step(Game g) {
            int t = g.turnPlayer;
            int p = g.prey(t);
            if (state == State.END || p < 0 || p == t || g.player(p).ousted) {
                return DONE;
            }
            String terms = g.seatName(t) + " doesn't bleed " + g.seatName(p) + " this turn, " + g.seatName(p)
                    + " doesn't block " + g.seatName(t) + "'s actions this turn";
            return switch (state) {
                case OFFER_T -> ask(new Question(t, "bargain.offer", "Offer a truce to " + g.seatName(p),
                        List.of(Question.Option.of("truce:" + p, "offer: " + terms), Question.Option.pass("no offer")), false));
                case ANSWER_P -> ask(new Question(p, "bargain.answer", g.seatName(t) + " offers: " + terms,
                        List.of(Question.Option.of("accept", "accept"), Question.Option.pass("decline")), false));
                case OFFER_P -> ask(new Question(p, "bargain.offer", "Offer a truce to " + g.seatName(t),
                        List.of(Question.Option.of("truce:" + t, "offer: " + terms), Question.Option.pass("no offer")), false));
                case ANSWER_T -> ask(new Question(t, "bargain.answer", g.seatName(p) + " offers: " + terms,
                        List.of(Question.Option.of("accept", "accept"), Question.Option.pass("decline")), false));
                case END -> DONE;
            };
        }

        @Override
        protected void answer(Game g, Question q, Question.Option chosen) {
            int t = g.turnPlayer;
            int p = g.prey(t);
            switch (state) {
                case OFFER_T -> state = chosen.pass() ? State.OFFER_P : State.ANSWER_P;
                case OFFER_P -> state = chosen.pass() ? State.END : State.ANSWER_T;
                case ANSWER_P, ANSWER_T -> {
                    // one offer a turn: a declined truce isn't offered back (the terms would be the same)
                    state = State.END;
                    if (chosen.pass()) {
                        g.log(g.seatName(q.seat()) + " declines the truce");
                        return;
                    }
                    List<Promise> ps = new ArrayList<>(g.promises);
                    ps.add(new Promise(t, NO_BLEED, p, g.turnNumber, false));
                    ps.add(new Promise(p, NO_BLOCK, t, g.turnNumber, false));
                    g.promises = ps;
                    g.log(g.seatName(t) + " and " + g.seatName(p) + " strike a truce: " + g.seatName(t)
                            + " doesn't bleed " + g.seatName(p) + ", " + g.seatName(p) + " doesn't block "
                            + g.seatName(t) + " this turn");
                }
                case END -> throw new IllegalStateException("nothing asked");
            }
        }
    }
}
