package com.github.enerccio.vtes.engine;

import java.util.ArrayList;
import java.util.List;

/**
 * The "as played" window of a card (Rulebook p. 16; docs/design.md, "As played" window): only effects that cancel the
 * card as it is played go into it (Bollix [pre], Direct Intervention). It is offered under sequencing: the acting
 * Methuselah first (the turn player when there is no action), then in impulse order, the impulse going back to the
 * first after any card; it closes when all pass in a row, or at once when the card is cancelled. A cancel played into
 * it opens its own window, so they stack ({@link Game#asPlayed}). The task that opened it reads
 * {@link Game#lastAsPlayed} once it is done. Not yet: wakes in the window (no deck needs them: ANK 20210817 leaves
 * none in combat, and the Milestone 2 and 3 cancels are a combat card and a master card).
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
     * "They can discard two combat cards to cancel this card as it is played" (Target Vitals): the opposing minion's
     * controller, one option for each pair of combat cards in hand (one copy of a name).
     */
    private List<Question.Option> discardTwo(Game g, int s) {
        List<Question.Option> out = new ArrayList<>();
        CombatState c = g.combat;
        if (c == null || minion < 0 || c.side(minion) < 0 || g.controller(c.opponent(minion)) != s
                || !g.program(card).tags().contains("discard_two_combat_to_cancel")) {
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
