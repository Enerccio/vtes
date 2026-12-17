package com.github.enerccio.vtes.engine;

import com.github.enerccio.vtes.cards.CardType;
import com.github.enerccio.vtes.dsl.ir.Ir;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The hunters of Nights of Reckoning (the VEKN imbued appendix): imbued are mortal allies from the crypt, with life
 * instead of blood, creeds and virtues; conviction cards go on them from hand or ash heap in their controller's unlock
 * phase and pay conviction costs; at 0 life they go to the incapacitated region instead of being burned, and leave it
 * by burning 3 conviction in their controller's unlock phase.
 */
final class Imbued {

    static final String CONVICTION = "conviction:";
    static final String RECOVER = "recover:";

    private Imbued() {
    }

    /** The imbued of the seat: ready ones first, then the incapacitated. */
    static List<Integer> of(Game g, int seat, boolean incapacitatedToo) {
        List<Integer> out = new ArrayList<>();
        for (int m : g.player(seat).zone(Zone.READY)) {
            if (g.isImbued(m)) {
                out.add(m);
            }
        }
        if (incapacitatedToo) {
            for (int m : g.player(seat).zone(Zone.INCAPACITATED)) {
                if (g.isImbued(m)) {
                    out.add(m);
                }
            }
        }
        return out;
    }

    /** The conviction cards of the seat's hand and ash heap, one of each name and zone (copies are alike). */
    private static List<Integer> sources(Game g, int seat, List<Zone> zones) {
        List<Integer> out = new ArrayList<>();
        for (Zone z : zones) {
            Set<String> seen = new HashSet<>();
            for (int c : g.player(seat).zone(z)) {
                if (CardRegistry.is(g.program(c), CardType.CONVICTION) && seen.add(g.name(c))) {
                    out.add(c);
                }
            }
        }
        return out;
    }

    private static String where(Game g, int c) {
        return switch (g.card(c).zone) {
            case HAND -> "your hand";
            case ASH_HEAP -> "your ash heap";
            case LIBRARY -> "your library";
            default -> String.valueOf(g.card(c).zone);
        };
    }

    /**
     * The unlock phase's imbued options: "play 1 conviction on each of your imbued", from hand or ash heap, and an
     * incapacitated imbued burning 3 conviction to leave the region.
     */
    static List<Question.Option> unlockOptions(Game g, int seat) {
        List<Question.Option> options = new ArrayList<>();
        List<Integer> convictions = sources(g, seat, List.of(Zone.HAND, Zone.ASH_HEAP));
        for (int m : of(g, seat, true)) {
            if (g.card(m).convictionTurn != g.turnNumber) {
                for (int c : convictions) {
                    options.add(Question.Option.of(CONVICTION + c + ":" + m,
                            "put " + g.name(c) + " from " + where(g, c) + " on " + g.name(m)));
                }
            }
            if (g.card(m).zone == Zone.INCAPACITATED && g.conviction(m) >= 3) {
                options.add(Question.Option.of(RECOVER + m, g.name(m) + " burns 3 conviction to leave the incapacitated region"));
            }
        }
        return options;
    }

    static boolean answer(Game g, int seat, String id) {
        if (id.startsWith(CONVICTION)) {
            String[] p = id.substring(CONVICTION.length()).split(":");
            int c = Integer.parseInt(p[0]);
            int m = Integer.parseInt(p[1]);
            g.card(m).convictionTurn = g.turnNumber;
            boolean fromHand = g.card(c).zone == Zone.HAND;
            g.addConviction(c, m);
            if (fromHand) {
                g.replace(seat, c, -1, null, Map.of());
            }
            return true;
        }
        if (id.startsWith(RECOVER)) {
            int m = Integer.parseInt(id.substring(RECOVER.length()));
            g.burnConviction(m, 3);
            recover(g, m);
            return true;
        }
        return false;
    }

    /** An imbued leaving the incapacitated region: to the ready region with 1 more life, not above its starting life. */
    static void recover(Game g, int m) {
        CardInstance c = g.card(m);
        g.move(m, Zone.READY, c.zoneSeat);
        c.counters = Math.min(Rearrange.startingLife(g, m), c.counters + 1);
        g.log(g.name(m) + " leaves the incapacitated region with " + c.counters + " life");
    }

    /**
     * "An imbued that enters play with no conviction may gain 1 conviction from your library, hand or ash heap" (the
     * appendix): asked after its "as enters play" window. Liz Thornton doesn't (tag {@code no_entry_conviction}).
     */
    static final class EntryConviction extends GainConviction {
        EntryConviction(int imbued) {
            super(imbued, List.of(Zone.HAND, Zone.ASH_HEAP, Zone.LIBRARY));
        }

        @Override
        boolean applies(Game g) {
            return applies(g, imbued);
        }

        static boolean applies(Game g, int m) {
            return g.isImbued(m) && g.card(m).zone == Zone.READY && g.conviction(m) == 0
                    && !g.program(m).tags().contains("no_entry_conviction");
        }
    }

    /** The imbued may gain a conviction card from the zones (Leaf "Potter116" Pankowski, Abjure): its controller's choice. */
    static class GainConviction extends Task {
        final int imbued;
        private final List<Zone> zones;
        private boolean done;

        GainConviction(int imbued, List<Zone> zones) {
            this.imbued = imbued;
            this.zones = zones;
        }

        boolean applies(Game g) {
            return Game.inPlay(g.card(imbued).zone);
        }

        @Override
        protected Step step(Game g) {
            if (done || !applies(g)) {
                return DONE;
            }
            int seat = g.controller(imbued);
            List<Question.Option> options = new ArrayList<>();
            for (int c : sources(g, seat, zones)) {
                options.add(Question.Option.of("entry:" + c, "put " + g.name(c) + " from " + where(g, c) + " on " + g.name(imbued)));
            }
            if (options.isEmpty()) {
                return DONE;
            }
            options.add(Question.Option.pass("no conviction"));
            return ask(new Question(seat, "gain_conviction", g.name(imbued) + " may gain a conviction", options, false));
        }

        @Override
        protected void answer(Game g, Question q, Question.Option chosen) {
            if (chosen.pass()) {
                finish();
                return;
            }
            int c = Integer.parseInt(chosen.id().substring("entry:".length()));
            Zone from = g.card(c).zone;
            g.addConviction(c, imbued);
            if (from == Zone.HAND) {
                g.replace(q.seat(), c, -1, null, Map.of());
            } else if (from == Zone.LIBRARY) {
                g.rng.shuffle(g.player(q.seat()).zone(Zone.LIBRARY));
                g.log(g.seatName(q.seat()) + " shuffles their library");
            }
            finish();
        }

        private void finish() {
            done = true;
        }
    }

    /**
     * The imbued meets the power's requirements (its virtue: "requires innocence"), or holds no power it lacks the
     * requirements for while Edge Explosion lets each imbued have one.
     */
    static boolean meetsPower(Game g, int seat, Ir.CardProgram program, int m) {
        if (program.modes().isEmpty() || CardPlays.meetsRequirements(g, seat, program, program.modes().getFirst(), m)) {
            return program.modes().isEmpty() ? meetsTraits(g, program, m) : true;
        }
        return false;
    }

    /** A power with no mode: its virtue from its traits. */
    private static boolean meetsTraits(Game g, Ir.CardProgram program, int m) {
        for (var alt : program.traits().disciplines()) {
            if (alt.stream().anyMatch(l -> g.has(m, l))) {
                return true;
            }
        }
        return program.traits().disciplines().isEmpty()
                || !Statics.of(g, "unmet_power").isEmpty() && g.card(m).attached.stream().noneMatch(on ->
                CardRegistry.is(g.program(on), CardType.POWER) && !meetsTraits0(g, g.program(on), m));
    }

    private static boolean meetsTraits0(Game g, Ir.CardProgram program, int m) {
        for (var alt : program.traits().disciplines()) {
            if (alt.stream().anyMatch(l -> g.has(m, l))) {
                return true;
            }
        }
        return program.traits().disciplines().isEmpty();
    }

    /** The program's conviction cost ("[1 CONVICTION]" cards: Augur, Smite), X read as {@code x}. */
    static int cost(Ir.CardProgram program, int x) {
        String c = program.traits().convictionCost();
        if (c == null || c.isBlank()) {
            return 0;
        }
        if ("X".equals(c)) {
            return Math.max(0, x);
        }
        try {
            return Integer.parseInt(c.trim());
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    /**
     * Whether the minion can pay the card's conviction cost: only an imbued has conviction (an ally playing it as a
     * vampire can't).
     */
    static boolean canPay(Game g, Ir.CardProgram program, int minion, int x) {
        int cost = cost(program, x);
        return cost == 0 || minion >= 0 && g.conviction(minion) >= cost;
    }

    static void pay(Game g, Ir.CardProgram program, int minion, int x) {
        int cost = cost(program, x);
        if (cost > 0 && minion >= 0) {
            g.burnConviction(minion, cost);
        }
    }

    /**
     * After an incapacitated imbued is burned by an action, "each ready imbued may burn 1 conviction to inflict 1
     * unpreventable damage on the acting minion" (the appendix): each Methuselah from the acting one clockwise, each of
     * their ready imbued once.
     */
    static final class Retribution extends Task {
        private final int acting;
        private final Set<Integer> used = new HashSet<>();
        private int asked;

        Retribution(int acting) {
            this.acting = acting;
        }

        @Override
        protected Step step(Game g) {
            List<Integer> seats = new ArrayList<>();
            int first = g.controller(acting);
            for (int i = 0; i < g.players.size(); i++) {
                int s = g.around(first, i);
                if (!g.player(s).ousted) {
                    seats.add(s);
                }
            }
            while (asked < seats.size()) {
                int seat = seats.get(asked);
                List<Question.Option> options = new ArrayList<>();
                for (int m : of(g, seat, false)) {
                    if (!used.contains(m) && g.conviction(m) >= 1 && !g.card(acting).zone.equals(Zone.ASH_HEAP)
                            && Game.inPlay(g.card(acting).zone)) {
                        options.add(Question.Option.of("retribution:" + m, g.name(m) + " burns 1 conviction: 1 damage to " + g.name(acting)));
                    }
                }
                if (!options.isEmpty()) {
                    options.add(Question.Option.pass("no"));
                    return ask(new Question(seat, "retribution", g.name(acting) + " burned an incapacitated imbued", options, false));
                }
                asked++;
            }
            return DONE;
        }

        @Override
        protected void answer(Game g, Question q, Question.Option chosen) {
            if (chosen.pass()) {
                asked++;
                return;
            }
            int m = Integer.parseInt(chosen.id().substring("retribution:".length()));
            used.add(m);
            g.burnConviction(m, 1);
            g.log(g.name(m) + " inflicts 1 unpreventable damage on " + g.name(acting));
            g.damage(acting, 1, 0);
        }
    }
}
