package com.github.enerccio.vtes.engine;

import com.github.enerccio.vtes.dsl.ir.Ir;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * The burn option (Rulebook p. 17): "a Methuselah who does not control a minion who meets the requirements of this card
 * and who does not control a minion who meets the requirements of this card or who is a legal target for it, may discard
 * it during ANY Methuselah's unlock phase and replace it. Each Methuselah is limited to one such discard each unlock
 * phase." Offered with the unlock phase's effects: to the turn player in {@link UnlockPhase}, to the others in
 * {@link OthersInPhase}. Ready minions count, and for an action modifier those in torpor too (a vampire in torpor plays
 * them in its own action, p. 34); otherwise the burn option is usable when all your infernal vampires are in torpor
 * (LSJ 20091203). Being unique has no bearing on it (LSJ 20100203-2). A master card put on a minion counts a minion
 * that is a legal target for it.
 */
final class BurnOption {

    private BurnOption() {
    }

    static final String PREFIX = "burnopt:";

    /** The burn option discards the seat may make now: none if it has used its one this unlock phase. */
    static List<Question.Option> options(Game g, int seat) {
        List<Question.Option> out = new ArrayList<>();
        if (g.phase != Phase.UNLOCK || g.player(seat).burnOptionTurn == g.turnNumber) {
            return out;
        }
        List<Integer> seen = new ArrayList<>();
        for (int c : g.player(seat).zone(Zone.HAND)) {
            Ir.CardProgram p = g.program(c);
            if (!p.traits().burnOption() || seen.contains(p.id()) || anyMeets(g, seat, c, p)) {
                continue;
            }
            seen.add(p.id()); // one option for each card name, the copies are alike
            out.add(Question.Option.of(PREFIX + c, "burn option: discard " + g.name(c) + " and replace it"));
        }
        return out;
    }

    static void answer(Game g, int seat, String id) {
        int c = Integer.parseInt(id.substring(PREFIX.length()));
        g.player(seat).burnOptionTurn = g.turnNumber;
        g.move(c, Zone.ASH_HEAP, g.card(c).owner);
        g.log(g.seatName(seat) + " discards " + g.name(c) + " (burn option)");
        g.replace(seat, c, -1, null, Map.of());
    }

    /**
     * Whether a ready minion of the seat meets the card's requirements in some mode: its Disciplines, clan and path, and
     * its `requires` (Unleash Hell's Fury: an infernal vampire). Costs and timing are not requirements.
     */
    private static boolean anyMeets(Game g, int seat, int c, Ir.CardProgram p) {
        // a vampire in torpor plays action modifiers during its own action (Rulebook p. 34), so it counts for those:
        // Council of Seraphim with all your Seraphs in torpor (LSJ 20091204), not Deep Cover Agent (LSJ 20091203)
        List<Integer> minions = new ArrayList<>(g.player(seat).zone(Zone.READY));
        if (CardRegistry.is(p, com.github.enerccio.vtes.cards.CardType.ACTION_MODIFIER)) {
            minions.addAll(g.player(seat).zone(Zone.TORPOR));
        }
        for (int m : minions) {
            if (!g.isMinion(m)) {
                continue;
            }
            for (int i = 0; i < p.modes().size(); i++) {
                Ir.ModeProgram mode = p.modes().get(i);
                if (!CardPlays.meetsRequirements(g, seat, p, mode, m)) {
                    continue;
                }
                Ir.Play play = mode.play();
                Map<String, Object> env = CardPlays.env(g, seat, new CardPlays.Play(c, i, m, -1));
                env.remove("action");
                // a master card put on a minion asks of it only what its target says: the minion counts if it is a
                // legal target (Transcendent Laibon: a Laibon with three Aye and three Orun, LSJ 20110611-2)
                if (CardRegistry.is(p, com.github.enerccio.vtes.cards.CardType.MASTER) && play != null && !play.targets().isEmpty()) {
                    Ir.Target t = play.targets().getFirst();
                    if (t.type() == com.github.enerccio.vtes.dsl.catalog.Type.VAMPIRE || t.type() == com.github.enerccio.vtes.dsl.catalog.Type.MINION) {
                        try {
                            if (Choices.targetCandidates(g, t, env, seat).stream()
                                    .anyMatch(o -> o instanceof Eval.CardRef r && r.iid() == m)) {
                                return true;
                            }
                        } catch (RuntimeException e) {
                            return true;
                        }
                        continue;
                    }
                }
                if (play == null || play.requires() == null) {
                    return true;
                }
                try {
                    if (Eval.bool(g, play.requires(), env)) {
                        return true;
                    }
                } catch (RuntimeException e) {
                    return true; // a requirement the engine can't read here: the card is not offered for burning
                }
            }
        }
        return false;
    }
}
