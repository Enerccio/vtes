package com.github.enerccio.vtes.engine;

import java.util.ArrayList;
import java.util.List;

/**
 * The hand rule (Rulebook p. 16): "Whenever an effect changes your hand size or adds or removes cards from your hand,
 * immediately discard down to or draw up to match your hand size", less the replacements still owed. Draws up at once;
 * discarding down is the Methuselah's choice of cards, not replaced. Learjet's "discard afterward" is this discard.
 */
final class HandTask extends Task {

    private final int seat;

    HandTask(int seat) {
        this.seat = seat;
    }

    @Override
    protected Step step(Game g) {
        PlayerState p = g.player(seat);
        List<Integer> hand = p.zone(Zone.HAND);
        int want = Math.max(0, g.handWanted(seat));
        // "each time you replace a card, draw an additional card and discard down" (Infernal Pursuit [CEL]): each card
        // drawn up replaces one, so it is followed by the additional cards and the discard down before the next is
        // drawn, one replacement at a time (ANK 20180925-1)
        int extra = (int) Statics.of(g, "draw_extra_on_replace").stream().filter(e -> e.player() == seat).count();
        while (!p.ousted && hand.size() < want && !p.zone(Zone.LIBRARY).isEmpty()) {
            g.draw(seat);
            if (extra > 0) {
                for (int i = 0; i < extra && !p.zone(Zone.LIBRARY).isEmpty(); i++) {
                    g.draw(seat);
                    g.log(g.seatName(seat) + " draws an additional card");
                }
                break;
            }
        }
        if (p.ousted || hand.size() == want || hand.size() < want && p.zone(Zone.LIBRARY).isEmpty()) {
            return DONE;
        }
        if (hand.size() < want) {
            return AGAIN; // the next card drawn up, after this one's additional card
        }
        List<Question.Option> options = new ArrayList<>();
        // "you can put any of the cards you discard on the top of your library instead" (Pandora's Whisper [MYT])
        boolean toLibrary = Statics.of(g, "discards_to_library").stream().anyMatch(e -> e.player() == seat);
        for (int c : hand) {
            options.add(Question.Option.of("discard:" + c, "discard " + g.name(c)));
            if (toLibrary) {
                options.add(Question.Option.of("top:" + c, "put " + g.name(c) + " on top of your library"));
            }
        }
        return ask(new Question(seat, "hand.discard", "Discard down to your hand size (" + want + ")", options, false));
    }

    @Override
    protected void answer(Game g, Question q, Question.Option chosen) {
        int c = Integer.parseInt(chosen.id().split(":")[1]);
        if (chosen.id().startsWith("top:")) {
            g.log(g.seatName(seat) + " puts a card on top of their library, down to hand size");
            g.move(c, Zone.LIBRARY, g.card(c).owner);
            List<Integer> lib = g.player(g.card(c).owner).zone(Zone.LIBRARY);
            lib.remove(Integer.valueOf(c));
            lib.addFirst(c);
            return;
        }
        g.log(g.seatName(seat) + " discards " + g.name(c) + " down to hand size");
        g.move(c, Zone.ASH_HEAP, g.card(c).owner);
    }
}
