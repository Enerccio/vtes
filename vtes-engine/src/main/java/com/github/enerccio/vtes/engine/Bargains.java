package com.github.enerccio.vtes.engine;

import com.github.enerccio.vtes.dsl.ir.Ir;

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

    /** "No pool damage by votes" ({@code by} calls no political action whose terms cost {@code other} pool). */
    public static final String NO_POOL = "no_pool";

    /** "I'll rescue that vampire this turn" ({@code by} rescues {@code other}'s vampire {@code card}). */
    public static final String RESCUE = "rescue";
    /** "I'll vote for your next political action" ({@code by} casts its votes for {@code other}'s referendum). */
    public static final String VOTE = "vote";
    /** The same, unless its terms cost {@code by} pool. */
    public static final String VOTE_SAFE = "vote_safe";

    /**
     * A promise: {@code by} won't do {@code kind} to {@code other} (or will, for a rescue or a vote) until the end of turn
     * {@code turn}. Broken once {@code by} went against it; it stays on record (a grudge).
     *
     * @param kept  done as promised, nothing more is owed
     * @param card  the vampire a rescue is for, -1 for the other kinds
     * @param price what {@code other} gives for it once it is done ({@link #VOTE}, {@link #VOTE_SAFE}), null for nothing
     */
    public record Promise(int by, String kind, int other, int turn, boolean broken, boolean kept, int card, String price) {
        Promise(int by, String kind, int other, int turn) {
            this(by, kind, other, turn, false, false, -1, null);
        }

        public boolean active(int turnNumber) {
            return !broken && !kept && turn >= turnNumber;
        }

        Promise ended(boolean broken) {
            return new Promise(by, kind, other, turn, broken, !broken, card, price);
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

    /**
     * {@code by} did {@code kind} to {@code other}: an active promise not to is broken, and logged. A broken truce frees the
     * other side of what it promised in it.
     */
    static void breach(Game g, int by, String kind, int other) {
        if (g.promises.isEmpty()) {
            return;
        }
        List<Promise> out = new ArrayList<>();
        for (Promise p : g.promises) {
            if (p.by() == by && p.kind().equals(kind) && p.other() == other && p.active(g.turnNumber)) {
                logBroken(g, p);
                out.add(p.ended(true));
            } else {
                out.add(p);
            }
        }
        if (!out.equals(g.promises)) {
            out.replaceAll(p -> p.by() == other && p.other() == by && p.active(g.turnNumber)
                    && List.of(NO_BLEED, NO_BLOCK, NO_POOL).contains(p.kind()) ? p.ended(false) : p);
        }
        g.promises = out;
    }

    /** The terms of a political action's referendum are known: one that costs a Methuselah pool breaks the promise of none. */
    static void termsKnown(Game g) {
        ReferendumState r = g.referendum;
        if (g.promises.isEmpty() || r == null || !r.political || g.action == null) {
            return;
        }
        for (Promise p : List.copyOf(g.promises)) {
            if (p.kind().equals(NO_POOL) && p.by() == g.action.actingSeat && p.active(g.turnNumber) && costsPool(g, r, p.other())) {
                breach(g, p.by(), NO_POOL, p.other());
            }
        }
    }

    /** Whether a card's text has somebody burn or lose pool, or takes it from them (Parity Shift, Transfer of Power). */
    public static boolean burnsPool(String text) {
        return BURNS_POOL.matcher(text.toLowerCase(java.util.Locale.ROOT)).find();
    }

    private static final java.util.regex.Pattern BURNS_POOL = java.util.regex.Pattern.compile("(burns?|loses?) [^.]*\\bpool|\\bsteals? \\d+ pool|\\b\\d+ of (their|his or her) pool");

    private static void logBroken(Game g, Promise p) {
        g.log(g.seatName(p.by()) + " breaks the bargain with " + g.seatName(p.other()) + " (" + label(p.kind()) + ")");
    }

    private static void add(Game g, Promise p) {
        List<Promise> ps = new ArrayList<>(g.promises);
        ps.add(p);
        g.promises = ps;
    }

    private static void end(Game g, Promise p, boolean broken) {
        List<Promise> ps = new ArrayList<>(g.promises);
        ps.set(ps.indexOf(p), p.ended(broken));
        g.promises = ps;
        if (broken) {
            logBroken(g, p);
        }
    }

    /** What a promise says, for a player to read. */
    static String text(Game g, Promise p) {
        String by = g.seatName(p.by());
        String other = g.seatName(p.other());
        String what = switch (p.kind()) {
            case NO_BLEED -> by + " doesn't bleed " + other;
            case NO_BLOCK -> by + " doesn't block " + other;
            case NO_POOL -> by + " calls no political action that costs " + other + " pool";
            case RESCUE -> by + " rescues " + other + "'s " + g.name(p.card()) + price(other, by, p.price());
            case VOTE -> by + " votes for the next political action of " + other;
            case VOTE_SAFE -> by + " votes for the next political action of " + other + " unless it costs " + by + " pool";
            default -> p.kind();
        };
        return what + (p.broken() ? ": BROKEN" : p.kept() ? ": kept" : p.turn() < g.turnNumber ? ": over"
                : ", until the end of turn " + p.turn());
    }

    private static String price(String payer, String to, String price) {
        return price == null ? "" : ", for which " + payer + " votes for " + to + "'s next political action"
                + (price.equals(VOTE_SAFE) ? " unless it costs " + payer + " pool" : "");
    }

    // ---- rescues ------------------------------------------------------------------------------------------------

    /** A rescue is tried: whoever promised it kept their word, blocked or not. */
    static void rescueTried(Game g, int by, int vampire) {
        for (Promise p : g.promises) {
            if (p.kind().equals(RESCUE) && p.by() == by && p.card() == vampire && p.active(g.turnNumber)) {
                end(g, p, false);
                return;
            }
        }
    }

    /** A rescue succeeded: what was promised for it is owed from now, to the end of the rescuer's next turn. */
    static void rescued(Game g, int by, int vampire) {
        for (int i = g.promises.size() - 1; i >= 0; i--) {
            Promise p = g.promises.get(i);
            if (p.kind().equals(RESCUE) && p.by() == by && p.card() == vampire && p.kept() && p.turn() == g.turnNumber) {
                if (p.price() != null && !active(g, p.other(), p.price(), by)) {
                    add(g, new Promise(p.other(), p.price(), by, g.turnNumber + g.alive().size()));
                }
                return;
            }
        }
    }

    /** The end of the minion phase: a rescue promised, still needed and still possible wasn't tried. */
    static void minionPhaseEnds(Game g) {
        for (Promise p : List.copyOf(g.promises)) {
            if (p.kind().equals(RESCUE) && p.active(g.turnNumber) && g.card(p.card()).zone == Zone.TORPOR
                    && rescuers(g, p.by(), p.card(), false)) {
                end(g, p, true);
            }
        }
    }

    /** Whether the seat has a ready vampire that could pay for the rescue (with the vampire in torpor). */
    private static boolean rescuers(Game g, int seat, int vampire, boolean unlocked) {
        return g.player(seat).zone(Zone.READY).stream().anyMatch(m -> g.isVampire(m) && !(unlocked && g.card(m).locked)
                && !Torpor.rescueSplits(g, m, vampire).isEmpty() && !Statics.has(g, "cannot_rescue", m));
    }

    // ---- votes --------------------------------------------------------------------------------------------------

    /**
     * The promise that has the seat vote for the referendum in progress, or null. A blood hunt is no political action;
     * {@link #VOTE_SAFE} doesn't hold for terms that cost the seat pool.
     */
    static Promise voteDue(Game g, int seat) {
        ReferendumState r = g.referendum;
        if (r == null || !r.political || g.action == null) {
            return null;
        }
        for (Promise p : g.promises) {
            if (p.by() == seat && p.other() == g.action.actingSeat && p.active(g.turnNumber)
                    && (p.kind().equals(VOTE) || p.kind().equals(VOTE_SAFE) && !costsPool(g, r, seat))) {
                return p;
            }
        }
        return null;
    }

    /**
     * Whether a referendum's terms cost the seat pool, as a player at the table reads them: burn points on it, being the
     * Methuselah chosen to lose pool, or, with nobody singled out, a card that burns pool.
     */
    static boolean costsPool(Game g, ReferendumState r, int seat) {
        Ir.CardProgram c = r.card < 0 ? null : g.find(r.card).orElse(null);
        String text = c == null ? "" : c.traits().text().toLowerCase(java.util.Locale.ROOT);
        if (r.allocation != null && text.contains("burn")) {
            return seat < r.allocation.size() && r.allocation.get(seat) > 0;
        }
        if (!r.chosen.isEmpty()) {
            return r.chosen.contains(seat) && !text.contains("chosen methuselah gains");
        }
        return r.allocation == null && burnsPool(text);
    }

    /**
     * Polling is over: a vote promised for this referendum was cast, or the promise is broken (votes against, or votes held
     * back). Who has no votes to cast still owes them; terms that cost pool end a promise that excepted them.
     */
    static void votesCast(Game g) {
        ReferendumState r = g.referendum;
        if (g.promises.isEmpty() || r == null || !r.political || g.action == null || r.autoPass || r.cancelled) {
            return;
        }
        for (Promise p : List.copyOf(g.promises)) {
            if (p.other() != g.action.actingSeat || !p.active(g.turnNumber) || !p.kind().equals(VOTE) && !p.kind().equals(VOTE_SAFE)) {
                continue;
            }
            int seat = p.by();
            if (p.kind().equals(VOTE_SAFE) && costsPool(g, r, seat)) {
                end(g, p, false);
                g.log(g.seatName(seat) + " owes no vote: the terms cost them pool");
            } else if (r.castBy(g, seat, false)) {
                end(g, p, true);
            } else if (r.castBy(g, seat, true)) {
                end(g, p, false);
            } else if (g.player(seat).zone(Zone.READY).stream().anyMatch(m -> g.votes(m) > 0 && !r.abstained.contains(m)
                    && !Boolean.FALSE.equals(r.forced.get(m)))) {
                end(g, p, true);
            }
        }
    }

    static String label(String kind) {
        return switch (kind) {
            case RESCUE -> "the rescue";
            case VOTE, VOTE_SAFE -> "the vote";
            case NO_BLEED -> "no bleed";
            case NO_BLOCK -> "no block";
            case NO_POOL -> "no pool damage by votes";
            default -> kind;
        };
    }

    /**
     * The bargaining at the start of the turn player's minion phase: a truce with their prey for this turn, the turn
     * player not bleeding the prey and the prey not blocking the turn player's actions. The turn player may offer it;
     * if they don't, the prey may. The other side accepts or declines. Either may offer it with the clause that the turn
     * player calls no political action that costs the prey pool, and a prey offered it without may accept only with it.
     */
    static final class TruceTask extends Task {

        private enum State { OFFER_T, ANSWER_P, COUNTER_T, OFFER_P, ANSWER_T, END }

        private State state = State.OFFER_T;
        /** With the clause: no political action that costs the prey pool. */
        private boolean noPool;

        @Override
        protected Step step(Game g) {
            int t = g.turnPlayer;
            int p = g.prey(t);
            if (state == State.END || p < 0 || p == t || g.player(p).ousted) {
                return DONE;
            }
            String plain = terms(g, t, p, false);
            String wide = terms(g, t, p, true);
            String terms = noPool ? wide : plain;
            Question.Option accept = Question.Option.of(noPool ? "accept:" + NO_POOL : "accept", "accept");
            return switch (state) {
                case OFFER_T -> ask(new Question(t, "bargain.offer", "Offer a truce to " + g.seatName(p),
                        offers(p, plain, wide), false));
                case ANSWER_P -> ask(new Question(p, "bargain.answer", g.seatName(t) + " offers: " + terms,
                        noPool ? List.of(accept, Question.Option.pass("decline"))
                                : List.of(accept, Question.Option.of("counter:" + NO_POOL, "only if " + g.seatName(t)
                                + " also calls no political action that costs me pool this turn"), Question.Option.pass("decline")), false));
                case COUNTER_T -> ask(new Question(t, "bargain.answer", g.seatName(p) + " accepts only this: " + terms,
                        List.of(accept, Question.Option.pass("decline")), false));
                case OFFER_P -> ask(new Question(p, "bargain.offer", "Offer a truce to " + g.seatName(t),
                        offers(t, plain, wide), false));
                case ANSWER_T -> ask(new Question(t, "bargain.answer", g.seatName(p) + " offers: " + terms,
                        List.of(accept, Question.Option.pass("decline")), false));
                case END -> DONE;
            };
        }

        private static String terms(Game g, int t, int p, boolean noPool) {
            return g.seatName(t) + " doesn't bleed " + g.seatName(p) + (noPool ? " and calls no political action that costs "
                    + g.seatName(p) + " pool" : "") + " this turn, " + g.seatName(p) + " doesn't block " + g.seatName(t) + "'s actions this turn";
        }

        private static List<Question.Option> offers(int to, String plain, String wide) {
            return List.of(Question.Option.of("truce:" + to, "offer: " + plain),
                    Question.Option.of("truce:" + to + ":" + NO_POOL, "offer with the pool clause: " + wide), Question.Option.pass("no offer"));
        }

        @Override
        protected void answer(Game g, Question q, Question.Option chosen) {
            int t = g.turnPlayer;
            int p = g.prey(t);
            noPool |= !chosen.pass() && chosen.id().endsWith(":" + NO_POOL);
            switch (state) {
                case OFFER_T -> state = chosen.pass() ? State.OFFER_P : State.ANSWER_P;
                case OFFER_P -> state = chosen.pass() ? State.END : State.ANSWER_T;
                case ANSWER_P, COUNTER_T, ANSWER_T -> {
                    if (chosen.id().startsWith("counter:")) {
                        g.log(g.seatName(p) + " wants no pool damage by votes either");
                        state = State.COUNTER_T;
                        return;
                    }
                    // one offer a turn: a declined truce isn't offered back (the terms would be the same)
                    state = State.END;
                    if (chosen.pass()) {
                        g.log(g.seatName(q.seat()) + " declines the truce");
                        return;
                    }
                    List<Promise> ps = new ArrayList<>(g.promises);
                    ps.add(new Promise(t, NO_BLEED, p, g.turnNumber));
                    if (noPool) {
                        ps.add(new Promise(t, NO_POOL, p, g.turnNumber));
                    }
                    ps.add(new Promise(p, NO_BLOCK, t, g.turnNumber));
                    g.promises = ps;
                    g.log(g.seatName(t) + " and " + g.seatName(p) + " strike a truce: " + g.seatName(t)
                            + " doesn't bleed " + g.seatName(p) + (noPool ? " and calls no political action that costs them pool" : "")
                            + ", " + g.seatName(p) + " doesn't block "
                            + g.seatName(t) + " this turn");
                }
                case END -> throw new IllegalStateException("nothing asked");
            }
        }
    }

    /**
     * Pleas at the start of the turn player's minion phase: each cross-table Methuselah (neither the turn player's prey nor
     * their predator) with a vampire in torpor that the turn player could rescue may ask for it, for nothing or for their
     * votes on the turn player's next political action, whatever it turns out to be. The turn player agrees, asks for the
     * votes, or declines; asked for them, the other side agrees, agrees unless the terms cost them pool, or refuses.
     */
    static final class PleaTask extends Task {

        private enum State { PLEA, ANSWER, COUNTER, LAST }

        private State state = State.PLEA;
        private int next = 1;
        private int seat = -1;
        private int vampire = -1;
        private String price;

        @Override
        protected Step step(Game g) {
            int t = g.turnPlayer;
            int n = g.players().size();
            if (state == State.PLEA) {
                for (; next < n; next++) {
                    seat = (t + next) % n;
                    if (g.player(seat).ousted || seat == g.prey(t) || g.prey(seat) == t) {
                        continue;
                    }
                    List<Question.Option> options = pleas(g, t);
                    if (!options.isEmpty()) {
                        options.add(Question.Option.pass("ask for nothing"));
                        return ask(new Question(seat, "bargain.plea", "Ask " + g.seatName(t) + " for a rescue", options, false));
                    }
                }
                return DONE;
            }
            String me = g.seatName(t);
            String they = g.seatName(seat);
            List<Question.Option> options = new ArrayList<>();
            return switch (state) {
                case ANSWER -> {
                    options.add(Question.Option.of("accept:" + vampire, "agree to rescue " + g.name(vampire)));
                    if (!VOTE.equals(price) && canVote(g, seat, vampire)) {
                        options.add(Question.Option.of("ask:" + vampire, "only for " + they + "'s votes on my next political action"));
                    }
                    options.add(Question.Option.pass("decline"));
                    yield ask(new Question(t, "bargain.plea_answer", they + " asks: rescue " + g.name(vampire)
                            + (price == null ? ", for nothing" : price(they, me, price)), options, false));
                }
                case COUNTER -> {
                    options.add(Question.Option.of(VOTE, "agree: my votes, whatever it is"));
                    if (price == null) {
                        options.add(Question.Option.of(VOTE_SAFE, "only unless it costs me pool"));
                    }
                    options.add(Question.Option.pass("refuse"));
                    yield ask(new Question(seat, "bargain.counter", me + " rescues " + g.name(vampire) + " only for " + they
                            + "'s votes on their next political action", options, false));
                }
                case LAST -> ask(new Question(t, "bargain.plea_answer", they + " offers for rescuing " + g.name(vampire)
                        + " its votes on your next political action, unless it costs " + they + " pool",
                        List.of(Question.Option.of("accept:" + vampire, "agree to rescue " + g.name(vampire)), Question.Option.pass("decline")), false));
                case PLEA -> throw new IllegalStateException();
            };
        }

        private List<Question.Option> pleas(Game g, int t) {
            List<Question.Option> out = new ArrayList<>();
            for (int v : g.player(seat).zone(Zone.TORPOR)) {
                if (!g.isVampire(v) || Statics.has(g, "held_in_torpor", v) || !rescuers(g, t, v, true)) {
                    continue;
                }
                String ask = "beg " + g.seatName(t) + " to rescue " + g.name(v);
                out.add(Question.Option.of("plea:" + v, ask + ", for nothing"));
                if (canVote(g, seat, v)) {
                    out.add(Question.Option.of("plea:" + v + ":" + VOTE_SAFE, ask
                            + ", for my votes on their next political action unless it costs me pool"));
                    out.add(Question.Option.of("plea:" + v + ":" + VOTE, ask + ", for my votes on their next political action"));
                }
            }
            return out;
        }

        /** Whether the seat has votes to sell: a ready minion's, or the title of the vampire to be rescued. */
        private static boolean canVote(Game g, int seat, int vampire) {
            return g.title(vampire) != null || g.player(seat).zone(Zone.READY).stream().anyMatch(m -> g.votes(m) > 0);
        }

        @Override
        protected void answer(Game g, Question q, Question.Option chosen) {
            int t = g.turnPlayer;
            if (state == State.PLEA) {
                if (chosen.pass()) {
                    next++;
                    return;
                }
                String[] id = chosen.id().split(":");
                vampire = Integer.parseInt(id[1]);
                price = id.length > 2 ? id[2] : null;
                state = State.ANSWER;
                g.log(g.seatName(seat) + " asks " + g.seatName(t) + " to rescue " + g.name(vampire)
                        + price(g.seatName(seat), g.seatName(t), price));
                return;
            }
            if (chosen.pass()) {
                g.log(g.seatName(q.seat()) + (state == State.COUNTER ? " refuses the price" : " declines"));
                over();
            } else if (chosen.id().startsWith("ask:")) {
                g.log(g.seatName(t) + " wants the votes of " + g.seatName(seat) + " for it");
                state = State.COUNTER;
            } else if (state == State.COUNTER && chosen.id().equals(VOTE_SAFE)) {
                price = VOTE_SAFE;
                state = State.LAST;
            } else {
                if (state == State.COUNTER) {
                    price = VOTE;
                }
                Promise p = new Promise(t, RESCUE, seat, g.turnNumber, false, false, vampire, price);
                add(g, p);
                g.log("a bargain: " + text(g, p));
                over();
            }
        }

        private void over() {
            state = State.PLEA;
            next++; // one plea a turn from each
        }
    }
}
