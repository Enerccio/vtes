package com.github.enerccio.vtes.engine;

import com.github.enerccio.vtes.cards.CardType;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * An auction for control of a card (Malkavian Time Auction, Hostile Takeover, Temptation of Greater Power), run as
 * ENGINE-CONV-003: open ascending bids, asked in seating order from the first bidder clockwise, the high bidder skipped;
 * the auction closes when every other bidder has passed in a row since the last bid (LSJ 20030604: "bidding continues
 * until noone wants to bid"; LSJ 19990104: "an open format, similar to a referendum"). A pass is not final: a Methuselah
 * who passed may bid again when asked again. A bid must be payable (LSJ 19990825): at most the bidder's pool, plus the
 * credit the card allows (Temptation: 5), or twice the pool for the controller who pays only half (Hostile Takeover).
 * The winner takes control of the card; what is paid and to whom is the card's.
 */
final class AuctionTask extends Task {

    private final int card;
    private final int source;
    /** The seats that may bid, in the order asked. */
    private final List<Integer> bidders;
    /** Who collects the bids, -1 for the blood bank. */
    private final int payTo;
    /** The two highest bidders both pay (Malkavian Time Auction). */
    private final boolean topTwo;
    /** Up to this much of the winning bid may be owed, paid back 1 pool each discard phase (Temptation). */
    private final int credit;
    /** If the Methuselah who collects wins, they burn half the bid, rounded up (Hostile Takeover). */
    private final boolean halfToBank;
    /** Each bidder's highest bid (immutable, reassigned: Task copies are shallow). */
    private Map<Integer, Integer> best = Map.of();
    private int high;
    private int highBidder = -1;
    private int next;
    private int passes;
    private boolean closed;
    /**
     * Extremis Boon: the bids keep the Methuselah who collects them in the game. The lowest bid must do so
     * (ANK 20190827), the losers pay nothing (LSJ 20031121), and the winner gets no control: the card goes into play
     * under its player's control, marking the high bidder.
     */
    private final boolean extremis;
    /** Waiting for the winner to choose a minion for a card that was on another's minion (LSJ 20030606). */
    private boolean placing;

    AuctionTask(int card, int source, List<Integer> bidders, int payTo, boolean topTwo, int credit, boolean halfToBank) {
        this(card, source, bidders, payTo, topTwo, credit, halfToBank, false);
    }

    AuctionTask(int card, int source, List<Integer> bidders, int payTo, boolean topTwo, int credit, boolean halfToBank,
                boolean extremis) {
        this.extremis = extremis;
        this.card = card;
        this.source = source;
        this.bidders = List.copyOf(bidders);
        this.payTo = payTo;
        this.topTwo = topTwo;
        this.credit = credit;
        this.halfToBank = halfToBank;
    }

    /** The highest bid the Methuselah can pay. */
    private int max(Game g, int seat) {
        int pool = g.player(seat).pool;
        if (halfToBank && seat == payTo) {
            return 2 * pool;
        }
        return pool + credit;
    }

    /** The lowest bid allowed now: above the high bid, and for Extremis Boon enough to keep its player in the game. */
    private int lowest(Game g) {
        return extremis && highBidder < 0 ? Math.max(high + 1, 1 - g.player(payTo).pool) : high + 1;
    }

    @Override
    protected Step step(Game g) {
        if (placing) {
            return placeQuestion(g);
        }
        if (closed) {
            return DONE;
        }
        // asked in turn: skip the high bidder and those who left the game
        int asked = 0;
        while (asked < bidders.size()) {
            int seat = bidders.get(next % bidders.size());
            if (seat != highBidder && !g.player(seat).ousted && max(g, seat) >= lowest(g)) {
                break;
            }
            if (seat != highBidder) {
                passes++; // can't bid any higher: the same as passing
            }
            next++;
            asked++;
            if (finished(g)) {
                return resolve(g);
            }
        }
        if (asked == bidders.size()) {
            return resolve(g);
        }
        int seat = bidders.get(next % bidders.size());
        List<Question.Option> options = new ArrayList<>();
        for (int b = lowest(g); b <= max(g, seat); b++) {
            options.add(Question.Option.of("bid:" + b, "bid " + b + " pool"));
        }
        options.add(Question.Option.pass("pass"));
        String prompt = g.name(source) + ": auction for " + g.name(card)
                + (highBidder < 0 ? ", no bid yet" : ", " + g.seatName(highBidder) + " bids " + high);
        return ask(new Question(seat, "auction.bid", prompt, options, false));
    }

    private boolean finished(Game g) {
        long others = bidders.stream().filter(s -> s != highBidder && !g.player(s).ousted).count();
        return passes >= others;
    }

    @Override
    protected void answer(Game g, Question q, Question.Option chosen) {
        if (placing) {
            placing = false;
            closed = true;
            int minion = Integer.parseInt(chosen.id().substring("on:".length()));
            g.putOn(card, minion);
            g.log(g.name(card) + " goes on " + g.name(minion));
            return;
        }
        int seat = q.seat();
        next++;
        if (chosen.pass()) {
            passes++;
            g.log(g.seatName(seat) + " passes");
        } else {
            high = Integer.parseInt(chosen.id().substring("bid:".length()));
            highBidder = seat;
            Map<Integer, Integer> b = new HashMap<>(best);
            b.put(seat, high);
            best = Map.copyOf(b);
            passes = 0;
            g.log(g.seatName(seat) + " bids " + high + " pool");
        }
        if (finished(g)) {
            closed = true;
            resolve(g);
        }
    }

    private Step resolve(Game g) {
        closed = true;
        if (highBidder < 0) {
            g.log("nobody bids for " + g.name(card));
            return DONE;
        }
        int w = highBidder;
        String what = g.name(source);
        g.log(g.seatName(w) + " wins " + g.name(card) + " for " + high + " pool");
        boolean inPlay = Game.inPlay(g.card(card).zone);
        int before = inPlay ? g.controller(card) : -1;
        g.batch++;
        if (halfToBank && w == payTo) {
            g.burnPool(w, (high + 1) / 2, what);
        } else {
            int owed = Math.min(credit, high);
            pay(g, w, high - owed, what);
            if (owed > 0) {
                g.player(w).debt += owed;
                g.log(g.seatName(w) + " owes " + owed + " pool, paid 1 each discard phase (" + what + ")");
            }
            if (topTwo) {
                int second = -1;
                for (Map.Entry<Integer, Integer> e : best.entrySet()) {
                    if (e.getKey() != w && (second < 0 || e.getValue() > best.get(second))) {
                        second = e.getKey();
                    }
                }
                if (second >= 0) {
                    pay(g, second, best.get(second), what);
                }
            }
        }
        g.endBatch();
        if (extremis) {
            // "if one does, put this card in play": its player's, marking the high bidder
            g.move(card, Zone.IN_PLAY, payTo);
            g.card(card).markedSeat = w;
            g.log(g.name(card) + " is put in play: " + g.seatName(w) + " is the high bidder");
            return DONE;
        }
        if (!inPlay || g.player(w).ousted || before == w || !Game.inPlay(g.card(card).zone)) {
            return DONE;
        }
        CardInstance ci = g.card(card);
        boolean master = g.registry().find(ci.cardId).map(p -> CardRegistry.is(p, CardType.MASTER)).orElse(false);
        if (ci.zone == Zone.ON_CARD && !master) {
            // equipment, a retainer or a location on a minion: the new controller puts it on a minion of theirs
            // (LSJ 20030606); with none that may hold it, it is burned (ENGINE-CONV-032)
            g.log(g.seatName(w) + " takes control of " + g.name(card));
            placing = true;
            closed = false;
            return AGAIN;
        }
        if (ci.zone != Zone.ON_CARD) {
            g.player(ci.zoneSeat).zone(ci.zone).remove(Integer.valueOf(card));
            g.player(w).zone(ci.zone).add(card);
        }
        ci.zoneSeat = w;
        ci.controlReturnsTo = -1;
        g.log(g.seatName(w) + " takes control of " + g.name(card));
        return DONE;
    }

    private Step placeQuestion(Game g) {
        int w = highBidder;
        List<Question.Option> options = new ArrayList<>();
        for (int m : g.readyMinions(w)) {
            if (m != card && Rearrange.mayHold(g, card, m)) {
                options.add(Question.Option.of("on:" + m, "put " + g.name(card) + " on " + g.name(m)));
            }
        }
        if (options.isEmpty()) {
            placing = false;
            closed = true;
            g.log(g.seatName(w) + " has no minion to hold " + g.name(card) + ": it is burned");
            g.burn(card);
            return DONE;
        }
        return ask(new Question(w, "auction.place", "Where does " + g.name(card) + " go?", options, false));
    }

    private void pay(Game g, int seat, int amount, String what) {
        if (amount <= 0) {
            return;
        }
        g.burnPool(seat, amount, what);
        if (payTo >= 0 && payTo != seat) {
            g.gainPool(payTo, amount, what);
        }
    }

    /** The other Methuselahs in the game in seating order, starting with {@code first} (clockwise: to the left). */
    static List<Integer> clockwise(Game g, int first, int exclude) {
        List<Integer> out = new ArrayList<>();
        int s = first;
        for (int i = 0; i < g.players().size() && s >= 0; i++) {
            if (s != exclude && !out.contains(s) && !g.player(s).ousted) {
                out.add(s);
            }
            s = g.prey(s);
        }
        return out;
    }
}
