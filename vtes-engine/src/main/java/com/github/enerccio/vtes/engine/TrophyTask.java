package com.github.enerccio.vtes.engine;

import java.util.ArrayList;
import java.util.List;

/**
 * Trophies for a vampire that burned a Red List minion in combat or as a directed action, diablerie included (Rulebook
 * p. 41): its controller may search their library, ash heap and hand for a master trophy card to put on it (the library
 * shuffled, a card from hand replaced); then each trophy in play that has not been awarded may be moved to it, as its
 * controller wishes. Once on a vampire a trophy is controlled by that vampire's controller and is not awarded again (p. 9).
 */
final class TrophyTask extends Task {

    private final int vampire;
    private boolean searched;
    private List<Integer> asked = List.of();

    TrophyTask(int vampire) {
        this.vampire = vampire;
    }

    static boolean trophy(Game g, int card) {
        return g.program(card).tags().contains("trophy");
    }

    @Override
    protected Step step(Game g) {
        if (g.card(vampire).zone != Zone.READY) {
            return DONE;
        }
        int seat = g.controller(vampire);
        if (!searched) {
            List<Question.Option> options = new ArrayList<>();
            PlayerState p = g.player(seat);
            for (Zone z : List.of(Zone.HAND, Zone.LIBRARY, Zone.ASH_HEAP)) {
                for (int c : p.zone(z)) {
                    if (trophy(g, c) && options.stream().noneMatch(o -> o.label().startsWith(g.name(c) + " from " + where(z)))) {
                        options.add(Question.Option.of("trophy:" + c, g.name(c) + " from " + where(z) + " on " + g.name(vampire)));
                    }
                }
            }
            if (options.isEmpty()) {
                searched = true;
            } else {
                options.add(Question.Option.pass("take no trophy"));
                return ask(new Question(seat, "trophy.search", g.name(vampire) + " burned a Red List minion: a trophy",
                        options, false));
            }
        }
        for (int s : g.alive()) {
            for (int c : g.player(s).zone(Zone.IN_PLAY)) {
                if (trophy(g, c) && !asked.contains(c)) {
                    return ask(new Question(s, "trophy.move", "Move " + g.name(c) + " to " + g.name(vampire) + "?",
                            List.of(Question.Option.of("move:" + c, "move " + g.name(c) + " to " + g.name(vampire)),
                                    Question.Option.pass("leave " + g.name(c))), false));
                }
            }
        }
        return DONE;
    }

    private static String where(Zone z) {
        return z == Zone.HAND ? "hand" : z == Zone.LIBRARY ? "library" : "ash heap";
    }

    @Override
    protected void answer(Game g, Question q, Question.Option chosen) {
        if (q.kind().equals("trophy.search")) {
            searched = true;
            int seat = q.seat();
            boolean looked = q.options().stream().anyMatch(o -> o.label().contains(" from library "));
            if (!chosen.pass()) {
                int c = Integer.parseInt(chosen.id().substring("trophy:".length()));
                Zone from = g.card(c).zone;
                award(g, c, vampire);
                if (from == Zone.HAND) {
                    g.draw(seat); // "draw back up to their hand size"
                }
            }
            if (looked) {
                g.rng.shuffle(g.player(seat).zone(Zone.LIBRARY));
            }
            return;
        }
        int c = Integer.parseInt(q.options().getFirst().id().substring("move:".length()));
        List<Integer> a = new ArrayList<>(asked);
        a.add(c);
        asked = List.copyOf(a);
        if (!chosen.pass()) {
            award(g, c, vampire);
        }
    }

    /** A trophy goes on the vampire, controlled with it, and its "when placed on a vampire" trigger runs. */
    static void award(Game g, int trophy, int vampire) {
        g.putOn(trophy, vampire);
        g.log(g.name(trophy) + " is awarded to " + g.name(vampire));
        g.raise("awarded", -1, trophy, java.util.Map.of("minion", new Eval.CardRef(vampire)));
    }
}
