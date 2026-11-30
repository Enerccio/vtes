package com.github.enerccio.vtes.engine;

import com.github.enerccio.vtes.cards.CardType;
import com.github.enerccio.vtes.cards.Discipline;
import com.github.enerccio.vtes.cards.DisciplineLevel;

import java.util.ArrayList;
import java.util.List;

/**
 * "Move blood, equipment and/or retainers between any two ready vampires you control" (Heidelberg Castle): the
 * controller moves one blood or one card at a time, either way, until done. Blood above the receiving vampire's
 * capacity goes to the blood bank (ANK 20170804). A card goes only where it may be held: a unique equipment its
 * controller already has on the other vampire is not moved twice, and a holding limit is kept (LSJ 19980831).
 */
final class Rearrange extends Task {

    private final int a;
    private final int b;
    private boolean done;

    Rearrange(int a, int b) {
        this.a = a;
        this.b = b;
    }

    /**
     * A retainer's (or ally's) starting life: its card's "with N life", or what a static of the card says in its mode
     * (Homunculus [PRO]: 2).
     */
    static int startingLife(Game g, int card) {
        for (Statics.Effect e : Statics.of(g, "starting_life")) {
            if (e.minion() == card) {
                return e.amount();
            }
        }
        Integer life = g.program(card).traits().life();
        if (life != null) {
            return life;
        }
        var m = java.util.regex.Pattern.compile("with (\\d+) life").matcher(g.program(card).traits().text());
        return m.find() ? Integer.parseInt(m.group(1)) : 1;
    }

    /** The minion may hold the card: not a second copy of a unique card, and no more than the card's holding limit. */
    static boolean mayHold(Game g, int card, int minion) {
        var program = g.program(card);
        long copies = g.card(minion).attached.stream().filter(x -> g.name(x).equals(g.name(card))).count();
        if (program.tags().contains("unique") && copies > 0) {
            return false;
        }
        var mode = program.modes().isEmpty() ? null : program.modes().get(Math.min(g.card(card).mode, program.modes().size() - 1));
        if (mode == null || mode.holdingLimit() == null) {
            return true;
        }
        String tag = mode.holdingLimit().tag();
        if (tag != null) {
            // "a minion may have only 1 vehicle": cards with the tag, whatever their name (Hawg, Helicopter)
            copies = g.card(minion).attached.stream().filter(x -> x != card && g.program(x).tags().contains(tag)).count();
        }
        return copies < mode.holdingLimit().count();
    }

    @Override
    protected Step step(Game g) {
        if (done || !g.isMinion(a) || !g.isMinion(b) || g.card(a).zone != Zone.READY || g.card(b).zone != Zone.READY) {
            return DONE;
        }
        List<Question.Option> options = new ArrayList<>();
        for (int[] p : new int[][]{{a, b}, {b, a}}) {
            if (g.card(p[0]).counters > 0) {
                options.add(Question.Option.of("blood:" + p[0], "move 1 blood from " + g.name(p[0]) + " to " + g.name(p[1])));
            }
            for (int on : g.card(p[0]).attached) {
                var program = g.program(on);
                boolean movable = CardRegistry.is(program, CardType.EQUIPMENT) || CardRegistry.is(program, CardType.RETAINER);
                if (movable && mayHold(g, on, p[1])) {
                    options.add(Question.Option.of("card:" + on + ":" + p[1], "move " + g.name(on) + " to " + g.name(p[1])));
                }
            }
        }
        if (options.isEmpty()) {
            return DONE;
        }
        options.add(Question.Option.pass("done"));
        return ask(new Question(g.controller(a), "effect.rearrange", "move blood and cards between " + g.name(a) + " and "
                + g.name(b), options, false));
    }

    @Override
    protected void answer(Game g, Question q, Question.Option chosen) {
        if (chosen.pass()) {
            done = true;
            return;
        }
        String[] p = chosen.id().split(":");
        if (p[0].equals("blood")) {
            int from = Integer.parseInt(p[1]);
            int to = from == a ? b : a;
            g.card(from).counters--;
            if (g.card(to).counters < g.capacity(to)) {
                g.card(to).counters++;
            }
        } else {
            int card = Integer.parseInt(p[1]);
            int to = Integer.parseInt(p[2]);
            g.putOn(card, to);
            g.log(g.name(card) + " moves to " + g.name(to));
        }
    }

    /**
     * "Choose a Discipline they have at inferior and get +1 level of the chosen Discipline until their next master
     * phase" (Camarilla Vitae Slave): the minion's controller chooses; the level is the vampire's, so it stays if the
     * retainer is burned or stolen (LSJ 19970224).
     */
    static final class Raise extends Task {
        private final int minion;
        private boolean done;

        Raise(int minion) {
            this.minion = minion;
        }

        @Override
        protected Step step(Game g) {
            List<Question.Option> options = new ArrayList<>();
            for (Discipline d : Discipline.values()) {
                if (d.kind() == Discipline.Kind.DISCIPLINE && g.has(minion, new DisciplineLevel(d, false))
                        && !g.has(minion, new DisciplineLevel(d, true))) {
                    options.add(Question.Option.of("discipline:" + d.name(), d.abbreviation().toUpperCase()));
                }
            }
            if (done || options.isEmpty() || !g.isMinion(minion)) {
                return DONE;
            }
            return ask(new Question(g.controller(minion), "effect.discipline", g.name(minion) + ": choose a Discipline",
                    options, false));
        }

        @Override
        protected void answer(Game g, Question q, Question.Option chosen) {
            Discipline d = Discipline.valueOf(chosen.id().substring("discipline:".length()));
            CardInstance c = g.card(minion);
            List<CardInstance.Raised> r = new ArrayList<>(c.raised);
            r.add(new CardInstance.Raised(d, g.player(g.controller(minion)).masters + 1));
            c.raised = List.copyOf(r);
            g.log(g.name(minion) + " gets +1 level of " + d.abbreviation() + " until the next master phase");
            done = true;
        }
    }
}
