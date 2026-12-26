package com.github.enerccio.vtes.engine;

import java.util.ArrayList;
import java.util.List;

/**
 * "Look at and rearrange the top N cards of your library" (Maris Streck): the Methuselah sees the cards and puts them
 * back one at a time, the first chosen on top. A task holds only immutable values, so the lists are replaced, never
 * changed.
 */
final class ArrangeTask extends Task {

    private final int seat;
    private final int owner;
    private final Zone zone;
    private final int n;
    private List<Integer> left;
    private List<Integer> order = List.of();

    ArrangeTask(int seat, int owner, Zone zone, int n) {
        this.seat = seat;
        this.owner = owner;
        this.zone = zone;
        this.n = n;
    }

    @Override
    protected Step step(Game g) {
        List<Integer> cards = g.player(owner).zone(zone);
        if (left == null) {
            left = List.copyOf(cards.subList(0, Math.min(n, cards.size())));
            g.look(seat, left);
            String line = g.seatName(seat) + " looks at the top " + left.size() + " cards of " + g.seatName(owner) + "'s " + zone.name().toLowerCase(java.util.Locale.ROOT);
            g.log(java.util.Set.of(seat), left.isEmpty() ? line : line + ": " + String.join(", ", left.stream().map(g::name).toList()), line);
        }
        if (left.size() > 1) {
            List<Question.Option> options = new ArrayList<>();
            for (int c : left) {
                options.add(Question.Option.of("top:" + c, g.name(c)));
            }
            return ask(new Question(seat, "effect.arrange", "Put the next card from the top", options, false));
        }
        List<Integer> all = new ArrayList<>(order);
        all.addAll(left);
        // the cards are still the top ones: nothing else moved them while the player chose
        for (int i = 0; i < all.size() && i < cards.size(); i++) {
            cards.set(i, all.get(i));
        }
        g.log(g.seatName(seat) + " rearranges them");
        return DONE;
    }

    @Override
    protected void answer(Game g, Question q, Question.Option chosen) {
        int c = Integer.parseInt(chosen.id().substring("top:".length()));
        List<Integer> o = new ArrayList<>(order);
        o.add(c);
        order = List.copyOf(o);
        List<Integer> l = new ArrayList<>(left);
        l.remove(Integer.valueOf(c));
        left = List.copyOf(l);
    }
}
