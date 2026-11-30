package com.github.enerccio.vtes.engine;

import com.github.enerccio.vtes.cards.CardType;

import java.util.ArrayList;
import java.util.List;

/**
 * A trade between two Methuselahs (Succubus Club: "trade with a Methuselah who agrees to trade. You may trade pool and
 * cards from your hand and cards you control. The trade cannot result in either Methuselah having fewer cards in hand than
 * his or her hand size"). The player names a partner and builds the offer, what they give and what they ask, item by
 * item; the partner accepts or declines it as a whole. Cards from the partner's hand are asked by number, the partner
 * choosing which as they accept. A hand keeps its size only if the cards from hands go one for one, so the offer can be
 * made only when the numbers match. Cards in play change controller for good; a card on a minion goes on a minion of
 * its new controller (as an auction's, LSJ 20030606), or is burned if none may hold it (ENGINE-CONV-032). "Additional
 * terms ... none are enforced by the rules": the engine has none.
 */
final class TradeTask extends Task {

    private enum State { PARTNER, BUILD, ANSWER, PICK, PLACE, DONE }

    private final int you;
    private final int source;
    private State state = State.PARTNER;
    private int partner = -1;
    private int poolGiven;
    private int poolAsked;
    private int handAsked;
    /** The cards offered and asked (immutable, reassigned). */
    private List<Integer> given = List.of();
    private List<Integer> asked = List.of();
    private List<Integer> picked = List.of();
    /** Cards on a minion waiting for their new controller to place them: card, new controller. */
    private List<int[]> toPlace = List.of();

    TradeTask(int you, int source) {
        this.you = you;
        this.source = source;
    }

    @Override
    protected Step step(Game g) {
        return switch (state) {
            case PARTNER -> {
                List<Question.Option> options = new ArrayList<>();
                for (int s : g.seating()) {
                    if (s != you && !g.player(s).ousted) {
                        options.add(Question.Option.of("partner:" + s, "trade with " + g.seatName(s)));
                    }
                }
                options.add(Question.Option.pass("no trade"));
                yield ask(new Question(you, "trade.partner", g.name(source) + ": trade with whom?", options, false));
            }
            case BUILD -> ask(new Question(you, "trade.offer", g.name(source) + ": the offer to " + g.seatName(partner)
                    + " (" + describe(g) + ")", buildOptions(g), false));
            case ANSWER -> ask(new Question(partner, "trade.answer", g.seatName(you) + " offers a trade: " + describe(g),
                    List.of(Question.Option.of("accept", "accept the trade"), Question.Option.pass("decline")), false));
            case PICK -> {
                List<Question.Option> options = new ArrayList<>();
                for (int c : g.player(partner).zone(Zone.HAND)) {
                    if (!picked.contains(c)) {
                        options.add(Question.Option.of("pick:" + c, "give " + g.name(c)));
                    }
                }
                yield ask(new Question(partner, "trade.pick", "Which card from your hand goes to " + g.seatName(you) + "?",
                        options, false));
            }
            case PLACE -> {
                if (toPlace.isEmpty()) {
                    yield DONE;
                }
                int[] p = toPlace.getFirst();
                List<Question.Option> options = new ArrayList<>();
                for (int m : g.readyMinions(p[1])) {
                    if (m != p[0] && Rearrange.mayHold(g, p[0], m)) {
                        options.add(Question.Option.of("on:" + m, "put " + g.name(p[0]) + " on " + g.name(m)));
                    }
                }
                if (options.isEmpty()) {
                    toPlace = toPlace.subList(1, toPlace.size());
                    g.log(g.seatName(p[1]) + " has no minion to hold " + g.name(p[0]) + ": it is burned");
                    g.burn(p[0]);
                    yield AGAIN;
                }
                yield ask(new Question(p[1], "trade.place", "Where does " + g.name(p[0]) + " go?", options, false));
            }
            case DONE -> DONE;
        };
    }

    private List<Question.Option> buildOptions(Game g) {
        List<Question.Option> options = new ArrayList<>();
        int handGiven = (int) given.stream().filter(c -> g.card(c).zone == Zone.HAND).count();
        if (handGiven == handAsked) {
            options.add(Question.Option.of("offer", "make the offer"));
        }
        if (poolGiven < g.player(you).pool - 1) {
            options.add(Question.Option.of("givepool", "give 1 pool"));
        }
        if (poolAsked < g.player(partner).pool - 1) {
            options.add(Question.Option.of("askpool", "ask 1 pool"));
        }
        if (handAsked < g.player(partner).zone(Zone.HAND).size()) {
            options.add(Question.Option.of("askhand", "ask a card from their hand"));
        }
        for (int c : g.player(you).zone(Zone.HAND)) {
            if (!given.contains(c)) {
                options.add(Question.Option.of("give:" + c, "give " + g.name(c) + " from your hand"));
            }
        }
        for (int c : controlled(g, you)) {
            if (!given.contains(c)) {
                options.add(Question.Option.of("give:" + c, "give " + g.name(c)));
            }
        }
        for (int c : controlled(g, partner)) {
            if (!asked.contains(c)) {
                options.add(Question.Option.of("ask:" + c, "ask " + g.name(c)));
            }
        }
        options.add(Question.Option.pass("no trade"));
        return options;
    }

    /** The cards in play a Methuselah controls: minions, cards in play, cards on minions (not this card). */
    private List<Integer> controlled(Game g, int seat) {
        List<Integer> out = new ArrayList<>();
        for (int c : Abilities.inPlay(g)) {
            if (c != source && g.controller(c) == seat && (g.card(c).zone != Zone.ON_CARD || g.controller(g.card(c).host) == seat
                    || isMaster(g, c))) {
                out.add(c);
            }
        }
        for (Zone z : List.of(Zone.READY, Zone.TORPOR)) {
            for (int c : g.player(seat).zone(z)) {
                if (!out.contains(c)) {
                    out.add(c);
                }
            }
        }
        return out;
    }

    private static boolean isMaster(Game g, int c) {
        return g.registry().find(g.card(c).cardId).map(p -> CardRegistry.is(p, CardType.MASTER)).orElse(false);
    }

    private String describe(Game g) {
        List<String> give = new ArrayList<>();
        if (poolGiven > 0) {
            give.add(poolGiven + " pool");
        }
        for (int c : given) {
            give.add(g.card(c).zone == Zone.HAND ? "a card from hand" : g.name(c));
        }
        List<String> get = new ArrayList<>();
        if (poolAsked > 0) {
            get.add(poolAsked + " pool");
        }
        if (handAsked > 0) {
            get.add(handAsked + " card(s) from hand");
        }
        for (int c : asked) {
            get.add(g.name(c));
        }
        return "gives " + (give.isEmpty() ? "nothing" : String.join(", ", give)) + "; asks "
                + (get.isEmpty() ? "nothing" : String.join(", ", get));
    }

    @Override
    protected void answer(Game g, Question q, Question.Option chosen) {
        String id = chosen.id();
        switch (state) {
            case PARTNER -> {
                if (chosen.pass()) {
                    state = State.DONE;
                    return;
                }
                partner = Integer.parseInt(id.substring("partner:".length()));
                state = State.BUILD;
            }
            case BUILD -> {
                if (chosen.pass()) {
                    g.log(g.seatName(you) + " makes no trade");
                    state = State.DONE;
                } else if (id.equals("offer")) {
                    g.log(g.seatName(you) + " offers " + g.seatName(partner) + " a trade: " + describe(g));
                    state = State.ANSWER;
                } else if (id.equals("givepool")) {
                    poolGiven++;
                } else if (id.equals("askpool")) {
                    poolAsked++;
                } else if (id.equals("askhand")) {
                    handAsked++;
                } else if (id.startsWith("give:")) {
                    given = append(given, Integer.parseInt(id.substring(5)));
                } else if (id.startsWith("ask:")) {
                    asked = append(asked, Integer.parseInt(id.substring(4)));
                }
            }
            case ANSWER -> {
                if (chosen.pass()) {
                    g.log(g.seatName(partner) + " declines the trade");
                    state = State.DONE;
                } else {
                    g.log(g.seatName(partner) + " accepts the trade");
                    state = handAsked > 0 ? State.PICK : State.PLACE;
                    if (handAsked == 0) {
                        execute(g);
                    }
                }
            }
            case PICK -> {
                picked = append(picked, Integer.parseInt(id.substring(5)));
                if (picked.size() >= handAsked) {
                    state = State.PLACE;
                    execute(g);
                }
            }
            case PLACE -> {
                int[] p = toPlace.getFirst();
                toPlace = toPlace.subList(1, toPlace.size());
                int minion = Integer.parseInt(id.substring(3));
                g.putOn(p[0], minion);
                g.log(g.name(p[0]) + " goes on " + g.name(minion));
            }
            default -> { }
        }
    }

    private static List<Integer> append(List<Integer> list, int x) {
        List<Integer> l = new ArrayList<>(list);
        l.add(x);
        return List.copyOf(l);
    }

    private void execute(Game g) {
        String what = g.name(source);
        g.batch++;
        if (poolGiven > 0) {
            g.payPool(you, poolGiven, what);
            g.gainPool(partner, poolGiven, what);
        }
        if (poolAsked > 0) {
            g.payPool(partner, poolAsked, what);
            g.gainPool(you, poolAsked, what);
        }
        g.endBatch();
        List<int[]> place = new ArrayList<>();
        for (int c : given) {
            hand(g, c, you, partner, place);
        }
        for (int c : asked) {
            hand(g, c, partner, you, place);
        }
        for (int c : picked) {
            hand(g, c, partner, you, place);
        }
        toPlace = List.copyOf(place);
    }

    /** Moves a traded card from one Methuselah to the other: from hand to hand, or its control in play. */
    private static void hand(Game g, int c, int from, int to, List<int[]> place) {
        CardInstance ci = g.card(c);
        if (ci.zone == Zone.HAND) {
            g.player(from).zone(Zone.HAND).remove(Integer.valueOf(c));
            g.player(to).zone(Zone.HAND).add(c);
            ci.zoneSeat = to;
            g.log(g.seatName(from) + " gives " + g.seatName(to) + " a card from hand");
            return;
        }
        if (!Game.inPlay(ci.zone)) {
            return;
        }
        g.log(g.seatName(to) + " takes control of " + g.name(c));
        if (ci.zone == Zone.ON_CARD && !isMaster(g, c)) {
            place.add(new int[]{c, to});
            return;
        }
        if (ci.zone != Zone.ON_CARD) {
            g.player(ci.zoneSeat).zone(ci.zone).remove(Integer.valueOf(c));
            g.player(to).zone(ci.zone).add(c);
        }
        ci.zoneSeat = to;
        ci.controlReturnsTo = -1;
    }
}
