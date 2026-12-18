package com.github.enerccio.vtes.engine;

import com.github.enerccio.vtes.dsl.ir.Ir;
import java.util.ArrayList;
import java.util.List;

/**
 * The "as played" window of a card (Rulebook p. 16; docs/design.md, "As played" window): only effects that cancel the
 * card as it is played go into it (Bollix [pre], Direct Intervention). It is offered under sequencing: the acting
 * Methuselah first (the turn player when there is no action), then in impulse order, the impulse going back to the
 * first after any card; it closes when all pass in a row, or at once when the card is cancelled. A cancel played into
 * it opens its own window, so they stack ({@link Game#asPlayed}). The task that opened it reads
 * {@link Game#lastAsPlayed} once it is done. Wakes are offered too, during an action
 * outside combat (ANK 20210817).
 */
final class AsPlayedTask extends Task {

    private final int card;
    private final int minion;
    private final int seat;
    private final List<Integer> targets;
    private boolean started;
    private int impulse;
    private int passes;

    AsPlayedTask(int card, int minion, int seat) {
        this(card, minion, seat, List.of());
    }

    AsPlayedTask(int card, int minion, int seat, List<Integer> targets) {
        this.card = card;
        this.minion = minion;
        this.seat = seat;
        this.targets = List.copyOf(targets);
    }

    private static List<Integer> order(Game g) {
        return g.action != null ? ActionTask.order(g, g.action) : ActionTask.order(g, g.turnPlayer, -1);
    }

    private Game.AsPlayed frame(Game g) {
        for (Game.AsPlayed f : g.asPlayed) {
            if (f.card() == card) {
                return f;
            }
        }
        throw new IllegalStateException("no as-played window for " + g.name(card));
    }

    @Override
    protected Step step(Game g) {
        if (!started) {
            started = true;
            g.asPlayed.add(new Game.AsPlayed(card, minion, seat, false, true, targets));
            g.card(card).playedBy = minion;
            g.card(card).playedSeat = seat;
            if (seat >= 0) {
                g.player(seat).playedNames.add(g.name(card) + "@" + g.turnNumber);
            }
            if (g.combat != null) {
                g.combat.cardsPlayed++; // "if three rounds of combat pass with no cards played" (Undead Persistence)
            }
            // "as Andrew plays a card ... (before replacing the card)": its triggers resolve now, before anyone may
            // cancel it (a raise would wait until the play is over)
            List<Game.Firing> due = Triggers.matching(g, "card_being_played", -1, card,
                    java.util.Map.of("played", new Eval.CardRef(card)));
            for (int i = due.size() - 1; i >= 0; i--) {
                Game.Firing f = due.get(i);
                g.push(new EffectTask(f.body(), f.env(), f.seat(), f.card()));
            }
            return AGAIN;
        }
        List<Integer> order = order(g);
        // the card on Shadow Court Satyr is used "as if played from your hand", not played from it: only cards played from
        // hand in the normal way can be cancelled (RTR 20001020)
        while (g.card(card).keepOn < 0 && !frame(g).cancelled() && passes < order.size()) {
            int s = order.get(impulse % order.size());
            List<Question.Option> options = new ArrayList<>(CardPlays.options(g, CardPlays.legal(g, s, CardPlays.Window.AS_PLAYED)));
            // abilities of cards in play that cancel as the card is played (Bleeding the Vine)
            options.addAll(Abilities.options(g, Abilities.legal(g, s, Abilities.Window.AS_PLAYED)));
            options.addAll(discardTwo(g, s));
            // "any Methuselah can cancel this card as it is played by burning 2 pool (the cost of this card is not paid
            // in that case)" (Poison Pill's like, tag cancelable_for_pool)
            if (g.program(card).tags().contains("cancelable_for_pool") && s != frame(g).seat() && g.player(s).pool >= 2) {
                options.add(Question.Option.of("poolcancel", "burn 2 pool to cancel " + g.name(card)));
            }
            // "the blocking minion's controller can burn 1 pool to cancel this card as it is played" (True Love's Face
            // [OBF][PRE], played as a minion attempts to block)
            if (g.program(card).tags().contains("cancelable_by_blocker") && g.action != null && g.action.blocker >= 0
                    && !g.action.blocked && !g.action.resolved && g.controller(g.action.blocker) == s && s != frame(g).seat() && g.player(s).pool >= 1) {
                options.add(Question.Option.of("blockercancel", "burn 1 pool to cancel " + g.name(card)));
            }
            options.addAll(wakes(g, s));
            if (!options.isEmpty()) {
                options.add(Question.Option.pass("pass"));
                return ask(new Question(s, "card.as_played", g.name(card) + " is played", options, false));
            }
            passes++;
            impulse++;
        }
        Game.AsPlayed f = frame(g);
        g.asPlayed.remove(f);
        g.lastAsPlayed = f;
        return DONE;
    }

    /**
     * Wakes may be played in the window, so that a locked minion can then cancel the card (LSJ 20021011), during an
     * action and not in combat (ANK 20210817; PIB 20120808: a cancel usable with no action brings no wake with it). Only
     * a wake: a reaction to "unlock and attempt to block" is not one.
     */
    private List<Question.Option> wakes(Game g, int s) {
        if (g.action == null || g.combat != null) {
            return List.of();
        }
        List<CardPlays.Play> plays = new ArrayList<>();
        for (CardPlays.Play p : CardPlays.legal(g, s, CardPlays.Window.REACT)) {
            Ir.CardProgram program = g.program(p.card());
            if (p.card() != card && (program.tags().contains("wake") || program.modes().get(p.mode()).tags().contains("wake"))) {
                plays.add(p);
            }
        }
        return CardPlays.options(g, plays);
    }

    /**
     * "They can discard two combat cards to cancel this card as it is played" (Target Vitals): the opposing minion's
     * controller, one option for each pair of combat cards in hand (one copy of a name).
     */
    private List<Question.Option> discardTwo(Game g, int s) {
        List<Question.Option> out = new ArrayList<>();
        CombatState c = g.combat;
        if (c == null || minion < 0 || c.side(minion) < 0 || g.controller(c.opponent(minion)) != s
                || !g.program(card).tags().contains("discard_two_combat_to_cancel")
                && !g.program(card).tags().contains("discard_one_combat_to_cancel")) {
            return out;
        }
        if (g.program(card).tags().contains("discard_one_combat_to_cancel")) {
            // "the opposing minion may discard a combat card to cancel this card" (Target Head)
            java.util.Set<String> one = new java.util.HashSet<>();
            for (int h : g.player(s).zone(Zone.HAND)) {
                if (CardRegistry.is(g.program(h), com.github.enerccio.vtes.cards.CardType.COMBAT) && one.add(g.name(h))) {
                    out.add(Question.Option.of("discard1:" + h, "discard " + g.name(h) + " to cancel " + g.name(card)));
                }
            }
            return out;
        }
        List<Integer> combat = new ArrayList<>();
        java.util.Set<String> names = new java.util.HashSet<>();
        for (int h : g.player(s).zone(Zone.HAND)) {
            if (CardRegistry.is(g.program(h), com.github.enerccio.vtes.cards.CardType.COMBAT)) {
                combat.add(h);
            }
        }
        for (int i = 0; i < combat.size(); i++) {
            for (int j = i + 1; j < combat.size(); j++) {
                int x = combat.get(i);
                int y = combat.get(j);
                String a = g.name(x);
                String b = g.name(y);
                if (names.add(a.compareTo(b) <= 0 ? a + "|" + b : b + "|" + a)) {
                    out.add(Question.Option.of("discard2:" + x + ":" + y,
                            "discard " + a + " and " + b + " to cancel " + g.name(card)));
                }
            }
        }
        return out;
    }

    @Override
    protected void answer(Game g, Question q, Question.Option chosen) {
        if (!chosen.pass() && chosen.id().equals("blockercancel")) {
            g.burnPool(q.seat(), 1, "to cancel " + g.name(card));
            Prims.cancelPlayed(g, card, false);
            return;
        }
        if (!chosen.pass() && chosen.id().equals("poolcancel")) {
            g.burnPool(q.seat(), 2, "to cancel " + g.name(card));
            Prims.cancelPlayed(g, card, false);
            return;
        }
        if (!chosen.pass() && chosen.id().startsWith("discard1:")) {
            int d = Integer.parseInt(chosen.id().split(":")[1]);
            g.log(g.seatName(q.seat()) + " discards " + g.name(d));
            g.move(d, Zone.ASH_HEAP, g.card(d).owner);
            g.replace(q.seat(), d, -1, null, java.util.Map.of());
            Prims.cancelPlayed(g, card, true);
            return;
        }
        if (!chosen.pass() && chosen.id().startsWith("discard2:")) {
            String[] p = chosen.id().split(":");
            for (int k = 1; k <= 2; k++) {
                int d = Integer.parseInt(p[k]);
                g.log(g.seatName(q.seat()) + " discards " + g.name(d));
                g.move(d, Zone.ASH_HEAP, g.card(d).owner);
                g.replace(q.seat(), d, -1, null, java.util.Map.of());
            }
            Prims.cancelPlayed(g, card, true);
            return;
        }
        if (chosen.pass()) {
            passes++;
            impulse++;
        } else {
            impulse = 0; // the impulse goes back to the first (p. 8)
            passes = 0;
            if (chosen.id().startsWith("use:")) {
                g.push(new AbilityTask(g, q.seat(), Abilities.Use.parse(chosen.id())));
            } else {
                g.push(new PlayTask(g, q.seat(), CardPlays.Play.parse(chosen.id())));
            }
        }
    }
}
