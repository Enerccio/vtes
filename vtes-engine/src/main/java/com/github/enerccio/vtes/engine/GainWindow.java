package com.github.enerccio.vtes.engine;

import com.github.enerccio.vtes.dsl.ir.Ir;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * During an action a vampire would gain blood (a hunt, a diablerie, a steal, a card's effect): before the blood moves,
 * every Methuselah in sequencing order (Rulebook p. 8) may play a card or use an ability that replaces the gain
 * ({@code blood_would_gain}: Final Loosening [aus], Azrael). The acting Methuselah plays action modifiers, the others
 * reactions. Never in combat: "the only minion cards that can be played during combat are combat cards" (p. 29), so a
 * strike's steal opens none (ENGINE-CONV-042). While it is open {@link Game#wouldGain} names the vampire, and {@code replace_gain} adds to
 * {@link Game#gainCut}; a gain made while it is open (the replacing card's own) opens no window.
 * <p>
 * {@code apply}: the window gains what is not replaced itself (a card's effect, {@link Prims#gain}); otherwise the kernel
 * step that opened it gains the rest, reading the replaced part with {@link Game#takeGainCut}.
 */
final class GainWindow extends Task {

    private final int minion;
    private final int amount;
    private final boolean apply;
    private List<Integer> order;
    private int index;

    GainWindow(int minion, int amount, boolean apply) {
        this.minion = minion;
        this.amount = amount;
        this.apply = apply;
    }

    /** Whether a gain of that blood by the vampire opens the window now: during an action, with something to play in it. */
    static boolean applies(Game g, int m, int amount) {
        if (amount <= 0 || g.action == null || g.combat != null || g.wouldGain >= 0 || !g.isVampire(m)
                || !Game.inPlay(g.card(m).zone) || Statics.has(g, "cannot_gain_blood", m)
                // "cannot gain blood by hunting": a hunt, a card's too, would give it none
                || m == g.action.acting && g.action.kind.equals("hunt") && Statics.has(g, "no_hunt_blood", m)
                || !anyCard(g)) {
            return false;
        }
        g.wouldGain = m;
        g.wouldGainAmount = amount;
        try {
            for (int seat : ActionTask.order(g, g.action)) {
                if (!g.player(seat).ousted() && !options(g, seat).isEmpty()) {
                    return true;
                }
            }
            return false;
        } finally {
            g.wouldGain = -1;
            g.wouldGainAmount = 0;
        }
    }

    /** A card in a hand or in play that has a blood_would_gain play or ability: the window is not worth asking otherwise. */
    private static boolean anyCard(Game g) {
        for (PlayerState p : g.players) {
            if (p.ousted) {
                continue;
            }
            for (Zone z : List.of(Zone.HAND, Zone.READY, Zone.IN_PLAY)) {
                for (int iid : p.zone(z)) {
                    if (timed(g, iid)) {
                        return true;
                    }
                    for (int on : g.card(iid).attached) {
                        if (timed(g, on)) {
                            return true;
                        }
                    }
                }
            }
        }
        return false;
    }

    private static final Map<Integer, Boolean> TIMED = new java.util.concurrent.ConcurrentHashMap<>();

    private static boolean timed(Game g, int iid) {
        Ir.CardProgram p = g.find(iid).orElse(null);
        return p != null && TIMED.computeIfAbsent(p.id(), k -> {
            for (Ir.ModeProgram m : p.modes()) {
                if (timed(m.play())) {
                    return true;
                }
                for (Ir.Ability ab : m.abilities()) {
                    if (timed(ab.play())) {
                        return true;
                    }
                }
            }
            return false;
        });
    }

    private static boolean timed(Ir.Play play) {
        return play != null && play.when() != null && play.when().timing().name().equals("blood_would_gain");
    }

    private static List<Question.Option> options(Game g, int seat) {
        List<Question.Option> out = new ArrayList<>(CardPlays.options(g, CardPlays.legal(g, seat, CardPlays.Window.BLOOD_WOULD_GAIN)));
        out.addAll(Abilities.options(g, Abilities.legal(g, seat, Abilities.Window.WOULD_GAIN)));
        return out;
    }

    @Override
    protected Step step(Game g) {
        if (order == null) {
            order = g.action == null ? List.of() : List.copyOf(ActionTask.order(g, g.action));
            g.gainCut = 0;
        }
        g.wouldGain = minion;
        g.wouldGainAmount = amount;
        while (index < order.size() && g.gainCut < amount && Game.inPlay(g.card(minion).zone)) {
            int seat = order.get(index);
            List<Question.Option> options = g.player(seat).ousted() ? List.of() : options(g, seat);
            if (options.isEmpty()) {
                index++;
                continue;
            }
            options.add(Question.Option.pass("pass"));
            return ask(new Question(seat, "action.would_gain", g.name(minion) + " would gain " + amount + " blood",
                    options, false));
        }
        int cut = Math.min(g.gainCut, amount);
        if (cut > 0 && g.action != null) {
            java.util.Set<Integer> replaced = new java.util.HashSet<>(g.action.gainReplaced);
            replaced.add(minion);
            g.action.gainReplaced = java.util.Set.copyOf(replaced);
        }
        g.wouldGain = -1;
        g.wouldGainAmount = 0;
        g.gainCut = 0;
        if (apply) {
            if (amount - cut > 0) {
                g.gainBlood(minion, amount - cut);
            }
        } else {
            g.gainCutFor = minion;
            g.gainCutAmount = cut;
        }
        return DONE;
    }

    @Override
    protected void answer(Game g, Question q, Question.Option chosen) {
        if (chosen.pass()) {
            index++;
        } else if (chosen.id().startsWith("use:")) {
            g.push(new AbilityTask(g, q.seat(), Abilities.Use.parse(chosen.id())));
        } else {
            g.push(new PlayTask(g, q.seat(), CardPlays.Play.parse(chosen.id())));
        }
    }
}
