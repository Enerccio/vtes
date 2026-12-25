package com.github.enerccio.vtes.engine;

import java.util.ArrayList;
import java.util.List;

/**
 * One discard phase action (Rulebook p. 37): discard a card from your hand and draw to replace it, or put an event card
 * in play (p. 13: each event only once in a game, at most one each discard phase). Abilities used during your discard
 * phase (Carlton Van Wyk) take no discard phase action. In limited play a recursion is one ({@link Game#recursions}).
 */
final class DiscardPhase extends Task {

    /** The option's id. */
    static final String RECURSION = "recursion";

    private boolean started;
    private boolean finished;

    @Override
    protected Step step(Game g) {
        int seat = g.turnPlayer;
        if (!started) {
            started = true;
            g.discardActionUsed = false; // the phase's one discard phase action (p. 37), also spent by The Uncoiling
            g.extraDiscardActions = 0;
            // "winner pays 1 pool toward his or her debt during his or her discard phase until the debt is repaid"
            // (Temptation of Greater Power)
            if (g.player(seat).debt > 0) {
                g.player(seat).debt--;
                g.burnPool(seat, 1, "debt, " + g.player(seat).debt + " left to repay");
            }
        }
        if (finished) {
            return end(g);
        }
        List<Integer> hand = g.player(seat).zone(Zone.HAND);
        List<Question.Option> options = new ArrayList<>();
        int surcharge = Statics.playerTotal(g, "discard_action_cost", seat); // Camarilla Threat
        if (!g.discardActionUsed && g.player(seat).pool >= surcharge) {
            for (int c : hand) {
                options.add(Question.Option.of("discard:" + c, "discard " + g.name(c)));
            }
            options.addAll(CardPlays.options(g, CardPlays.legal(g, seat, CardPlays.Window.DISCARD)));
        }
        if (!g.discardActionUsed && g.player(seat).recursions > 0 && !spent(g, seat).isEmpty()) {
            options.add(Question.Option.of(RECURSION, "recursion: shuffle the " + spent(g, seat).size() + " library cards of your ash heap into your library ("
                    + g.player(seat).recursions + " left)"));
        }
        options.addAll(Abilities.options(g, Abilities.legal(g, seat, Abilities.Window.PHASE)));
        if (options.isEmpty()) {
            return end(g);
        }
        options.add(Question.Option.pass("end the discard phase"));
        return ask(new Question(seat, "discard", "Discard phase", options, true));
    }

    @Override
    protected void answer(Game g, Question q, Question.Option chosen) {
        if (chosen.pass()) {
            finished = true;
            return;
        }
        if (chosen.id().startsWith("use:")) {
            g.push(new AbilityTask(g, q.seat(), Abilities.Use.parse(chosen.id())));
            return;
        }
        g.spendDiscardAction();
        if (chosen.id().startsWith("play:")) {
            g.push(new PlayTask(g, q.seat(), CardPlays.Play.parse(chosen.id())));
            return;
        }
        if (chosen.id().equals(RECURSION)) {
            recursion(g, q.seat());
            return;
        }
        int c = Integer.parseInt(chosen.id().split(":")[1]);
        int surcharge = Statics.playerTotal(g, "discard_action_cost", q.seat());
        if (surcharge > 0) {
            g.payPool(q.seat(), surcharge, "discarding a card");
        }
        g.move(c, Zone.ASH_HEAP, g.card(c).owner);
        g.card(c).discardedTurn = g.turnNumber; // Rachel Brandywine
        g.log(g.seatName(q.seat()) + " discards " + g.name(c));
        if (!Statics.of(g, "discard_action_replaced_at_unlock").isEmpty()) {
            // "doesn't draw to replace that card until his or her next unlock phase" (Port Authority)
            g.delayed.add(new Game.Delayed(q.seat(), "unlock_begins", q.seat(), c, -1));
            g.log(g.name(c) + " is not replaced until " + g.seatName(q.seat()) + "'s next unlock phase");
            return;
        }
        g.replace(q.seat(), c, -1, null, java.util.Map.of());
    }

    /** The library cards in a Methuselah's ash heap. */
    private static List<Integer> spent(Game g, int seat) {
        return g.player(seat).zone(Zone.ASH_HEAP).stream().filter(c -> !g.program(c).traits().crypt()).toList();
    }

    /**
     * "A discard phase action to shuffle all the library cards in his or her ash heap back into his or her library", with cards left in the library
     * and hand or without (VEKN tournament rules 7.2.2). A hand that an empty library had left short is drawn up again (Rulebook, Drawing Cards).
     */
    private static void recursion(Game g, int seat) {
        List<Integer> cards = spent(g, seat);
        for (int c : cards) {
            g.move(c, Zone.LIBRARY, seat);
        }
        g.rng.shuffle(g.player(seat).zone(Zone.LIBRARY));
        g.player(seat).recursions--;
        g.handsDirty = true;
        g.log(g.seatName(seat) + " uses a recursion: " + cards.size() + (cards.size() == 1 ? " card" : " cards") + " of the ash heap shuffled into the library, "
                + g.player(seat).recursions + " left");
    }

    private boolean others;

    /** The turn player is done: the others may use the phase's effects (OthersInPhase), then the phase ends. */
    private Step end(Game g) {
        if (!others) {
            others = true;
            g.push(new OthersInPhase());
            return AGAIN;
        }
        return DONE;
    }
}
