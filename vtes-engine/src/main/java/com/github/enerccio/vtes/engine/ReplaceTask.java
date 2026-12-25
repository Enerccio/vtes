package com.github.enerccio.vtes.engine;

import com.github.enerccio.vtes.dsl.ir.Ir;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Drawing to replace a card (Rulebook p. 16), with what can change the draw (docs/design.md, Replacement obligations,
 * Drawing from another library):
 * <ul>
 * <li>a replacement that comes "instead" ({@code on replacing} with {@code instead()}: Visit from the Capuchin). When
 * one applies, the draw from your own library is not an option; the player chooses among the alternatives
 * (ANK 20200905).</li>
 * <li>another library as the source ({@code replacement_source}: Agaitas): only for the replacement as the card is
 * played, never a delayed one (LSJ 20020718), and only while the card that gives it is in play (LSJ 20100304). The card
 * drawn stays face up in the hand and keeps its owner (RTR 19970425).</li>
 * <li>an additional draw after it ({@code extra_replacement_draw}: Learjet), optional and decided after seeing the
 * replacement (LSJ 20050224-4), from your own library even with Agaitas (LSJ 20011202), and with a delayed replacement
 * when that one is drawn (PIB 20110718). The discard afterward is the hand rule's discard down ({@link HandTask}).</li>
 * </ul>
 */
final class ReplaceTask extends Task {

    private enum State { SOURCE, EXTRA, END }

    private final int seat;
    /** The card being replaced (Capuchin: "a card other than this card"), -1 for a delayed replacement released. */
    private final int card;
    /** The acting minion that played it (Learjet), else -1. */
    private final int minion;
    private final boolean immediate;
    private State state = State.SOURCE;
    private boolean drawn;
    private List<Game.Firing> insteads = List.of();

    /** The minion that played it in any role (Ira Rivers: "when Ira plays a card that requires Auspex"), else -1. */
    private final int playedBy;

    ReplaceTask(int seat, int card, int minion, boolean immediate) {
        this(seat, card, minion, immediate, -1);
    }

    /** The card a delayed replacement is for, for the log ("do not replace until ..."); -1 otherwise. */
    int delayedCard = -1;

    /** The card was cancelled as it was played: its own replacing clause is cancelled with it (Roll, LSJ 20080630). */
    boolean cancelled;

    ReplaceTask(int seat, int card, int minion, boolean immediate, int playedBy) {
        this.playedBy = playedBy;
        this.seat = seat;
        this.card = card;
        this.minion = minion;
        this.immediate = immediate;
    }

    /** Still owes the Methuselah a card (the hand rule waits for it). */
    boolean owes(int s) {
        return s == seat && !drawn;
    }

    @Override
    protected Step step(Game g) {
        switch (state) {
            case SOURCE -> {
                List<Question.Option> options = new ArrayList<>();
                int subject = card >= 0 ? card : delayedCard; // a delayed replacement's card (Roll)
                insteads = Triggers.matching(g, "replacing", seat, subject,
                        Map.of("replaced", new Eval.CardRef(Math.max(subject, 0)))).stream()
                        .filter(f -> !(cancelled && f.card() == subject)).toList();
                for (int i = 0; i < insteads.size(); i++) {
                    options.add(Question.Option.of("instead:" + i, "instead: " + g.name(insteads.get(i).card())));
                }
                if (immediate) {
                    for (Statics.Effect e : Statics.of(g, "replacement_source")) {
                        int from = e.target();
                        if (e.player() == seat && from != seat && from >= 0 && !g.player(from).ousted
                                && !g.player(from).zone(Zone.LIBRARY).isEmpty()) {
                            options.add(Question.Option.of("from:" + from + ":" + e.amount(),
                                    "draw from " + g.seatName(from) + "'s library (" + g.name(e.source()) + ")"));
                        }
                    }
                }
                // an "instead" that is a "may" (Shilmulo Tarot) leaves the normal draw open; a mandatory one (Capuchin) does not
                if (insteads.isEmpty() || insteads.stream().allMatch(f -> optional(f.body()))) {
                    options.addFirst(Question.Option.of("own", "draw from your library"));
                }
                if (options.size() == 1) {
                    choose(g, options.getFirst().id());
                    return AGAIN;
                }
                return ask(new Question(seat, "replace", "Replace a card", options, false));
            }
            case END -> {
                return DONE;
            }
            case EXTRA -> {
                if (!extraDraw(g) || g.player(seat).zone(Zone.LIBRARY).isEmpty()) {
                    return DONE;
                }
                return ask(new Question(seat, "replace.extra", "Draw an additional card (discard afterward)",
                        List.of(Question.Option.of("yes", "draw an additional card"), Question.Option.pass("no")), false));
            }
        }
        throw new IllegalStateException(state.toString());
    }

    /** Learjet's additional draw for a card its minion played as the acting minion, or Ira Rivers' for his Auspex cards. */
    private boolean extraDraw(Game g) {
        for (Statics.Effect e : Statics.of(g, "extra_replacement_draw")) {
            if (e.value() instanceof com.github.enerccio.vtes.cards.CardType ct) {
                // "after you replace a combat card Vladimir played" (Count Vladimir Rustovitch)
                if (e.minion() == playedBy && playedBy >= 0 && card >= 0 && Game.inPlay(g.card(playedBy).zone)
                        && CardRegistry.is(g.program(card), ct)) {
                    return true;
                }
            } else if (e.value() == null) {
                if (e.minion() == minion && minion >= 0 && Game.inPlay(g.card(minion).zone)) {
                    return true;
                }
            } else if (e.minion() == playedBy && playedBy >= 0 && card >= 0 && Game.inPlay(g.card(playedBy).zone)
                    && g.requiresDiscipline(card, String.valueOf(e.value() instanceof com.github.enerccio.vtes.cards.DisciplineLevel l
                    ? l.discipline().name() : e.value()))) {
                return true;
            }
        }
        return false;
    }

    @Override
    protected void answer(Game g, Question q, Question.Option chosen) {
        if (state == State.SOURCE) {
            choose(g, chosen.id());
            return;
        }
        if (!chosen.pass()) {
            g.draw(seat);
            g.log(g.seatName(seat) + " draws an additional card");
        }
        state = State.END;
        drawn = true;
    }

    /**
     * The trigger is one optional effect of the drawing player ({@code may} with no {@code by}): they may draw as normal
     * instead, and choosing it is the "may". Another Methuselah's {@code may} is theirs to decide, so it isn't.
     */
    private static boolean optional(Ir.Effect body) {
        return unwrap(body) instanceof Ir.May m && m.by() == null;
    }

    private static Ir.Effect unwrap(Ir.Effect body) {
        while (body instanceof Ir.Seq seq && seq.steps().size() == 1) {
            body = seq.steps().getFirst();
        }
        return body;
    }

    private void choose(Game g, String id) {
        drawn = true;
        if (id.startsWith("instead:")) {
            Game.Firing f = insteads.get(Integer.parseInt(id.substring("instead:".length())));
            state = State.END;
            // an optional one: choosing it was the "may", so what is inside it runs
            Ir.Effect body = f.body();
            g.push(new EffectTask(optional(body) ? ((Ir.May) unwrap(body)).body() : body, f.env(), f.seat(), f.card()));
            return;
        }
        if (id.startsWith("from:")) {
            String[] p = id.split(":");
            int from = Integer.parseInt(p[1]);
            List<Integer> lib = g.player(from).zone(Zone.LIBRARY);
            int top = lib.getFirst();
            g.move(top, Zone.HAND, seat);
            g.card(top).faceUp = p[2].equals("1");
            String what = g.seatName(seat) + " replaces from " + g.seatName(from) + "'s library";
            java.util.Set<Integer> see = new java.util.HashSet<>(java.util.Set.of(seat));
            if (g.card(top).faceUp) {
                g.players().forEach(x -> see.add(x.seat()));
            }
            g.log(see, what + ": " + g.name(top), what);
        } else {
            g.draw(seat);
            if (delayedCard >= 0) {
                g.log(g.seatName(seat) + " replaces " + g.name(delayedCard)); // a delayed replacement, now released
            }
        }
        // "each time you replace a card, draw an additional card and discard down to your hand size" (Infernal Pursuit
        // [CEL]): one card for each copy in effect, all at once (TOM 19950921-2); the discard is the hand rule's
        int extra = (int) Statics.of(g, "draw_extra_on_replace").stream().filter(e -> e.player() == seat).count();
        for (int i = 0; i < extra && !g.player(seat).zone(Zone.LIBRARY).isEmpty(); i++) {
            g.draw(seat);
            g.log(g.seatName(seat) + " draws an additional card");
        }
        state = State.EXTRA;
    }
}
