package com.github.enerccio.vtes.engine;

import com.github.enerccio.vtes.dsl.ir.Ir;

import java.util.ArrayList;
import java.util.List;

/**
 * Master phase actions (Rulebook pp. 9, 18): one by default, each can play a master card. The first trifle played
 * successfully in the phase gives one more master phase action; later trifles act like regular master cards (p. 9).
 * Unused actions are lost. Not yet: the action lost to an out-of-turn master played since the last turn.
 */
final class MasterPhase extends Task {

    private boolean started;
    private boolean finished;
    private int actions;
    private boolean trifleBonus;
    /** A trifle just played whose bonus action is decided when the play is through, -1 for none. */
    private int trifle = -1;

    @Override
    protected Step step(Game g) {
        int seat = g.turnPlayer;
        if (!started) {
            started = true;
            // an out-of-turn master card played since your last turn used one of this phase's actions (p. 9)
            PlayerState p = g.player(seat);
            actions = Math.max(0, 1 - p.masterDebt);
            p.masterDebt = 0;
            // kept: the phase's own triggers may have given actions already, as it began (Anson, Cybele); every step
            // reads and clears the count, so nothing is left from another phase
        }
        if (trifle >= 0) {
            // the first trifle played successfully gives its action; a cancelled one gives none (LSJ 20090626)
            Game.AsPlayed f = g.lastAsPlayed;
            if (f == null || f.card() != trifle || !f.cancelled()) {
                trifleBonus = true;
                actions++;
            }
            trifle = -1;
        }
        actions += g.extraMasterActions; // gained during the phase (The Parthenon), or spent (Tension in the Ranks)
        actions = Math.max(0, actions);
        g.extraMasterActions = 0;
        g.masterActionsLeft = actions;
        if (finished) {
            return end(g);
        }
        // abilities of cards in play used during the master phase (Chantry) take no master phase action
        List<CardPlays.Play> plays = actions > 0 ? CardPlays.legal(g, seat, CardPlays.Window.MASTER) : List.of();
        List<Question.Option> options = new ArrayList<>(CardPlays.options(g, plays));
        options.addAll(Abilities.options(g, Abilities.legal(g, seat, Abilities.Window.PHASE)));
        // a master phase action marks a Red List minion for the turn (Rulebook p. 41)
        if (actions > 0) {
            for (int s : g.alive()) {
                for (int m : g.player(s).zone(Zone.READY)) {
                    if (g.redList(m) && !g.redMarked(seat, m)) {
                        options.add(Question.Option.of("redmark:" + m, "mark " + g.name(m) + " (Red List)"));
                    }
                }
            }
        }
        // "that reduction lasts until that vampire's controller uses a master phase action to lock that vampire" (Elixir of
        // Distillation)
        if (actions > 0) {
            for (int v : g.player(seat).zone(Zone.READY)) {
                if (g.card(v).kinds.getOrDefault("capacity_reduction", 0) > 0) {
                    options.add(Question.Option.of("relock:" + v, "lock " + g.name(v) + " to end its capacity reduction"));
                }
            }
        }
        if (options.isEmpty()) {
            return end(g);
        }
        options.add(Question.Option.pass("end the master phase"));
        return ask(new Question(seat, "master", "Master phase: " + actions + " master phase action(s)", options, true));
    }

    @Override
    protected void answer(Game g, Question q, Question.Option chosen) {
        if (chosen.pass()) {
            finished = true;
            return;
        }
        if (chosen.id().startsWith("redmark:")) {
            actions--;
            g.markRedList(q.seat(), Integer.parseInt(chosen.id().substring("redmark:".length())));
            return;
        }
        if (chosen.id().startsWith("relock:")) {
            actions--;
            int v = Integer.parseInt(chosen.id().substring("relock:".length()));
            g.lock(v);
            g.card(v).kinds.remove("capacity_reduction");
            g.log(g.name(v) + " is locked: its capacity is no longer reduced, now " + g.capacity(v));
            return;
        }
        if (chosen.id().startsWith("use:")) {
            g.push(new AbilityTask(g, q.seat(), Abilities.Use.parse(chosen.id())));
            return;
        }
        CardPlays.Play p = CardPlays.Play.parse(chosen.id());
        Ir.CardProgram program = g.program(p.card());
        actions--;
        // "Master: Discipline cards you play are trifles" (Reiner Stoschka)
        boolean trifleByStatic = Game.isMasterDiscipline(program) && Statics.of(g, "master_disciplines_trifles").stream()
                .anyMatch(e -> e.player() == q.seat());
        if ((program.tags().contains("trifle") || trifleByStatic) && !trifleBonus) {
            trifle = p.card(); // its action is gained once the play is through (not if it is cancelled)
        }
        g.push(new PlayTask(g, q.seat(), p));
    }

    private boolean others;

    /** The turn player is done: the others may use the phase's effects (OthersInPhase), then the phase ends. */
    private Step end(Game g) {
        g.masterActionsLeft = 0;
        if (!others) {
            others = true;
            g.push(new OthersInPhase());
            return AGAIN;
        }
        // "at the end of the master phase" (Pere Lachaise): once every Methuselah is done with it
        g.raise("master_phase_ends", g.turnPlayer, -1, java.util.Map.of());
        return DONE;
    }
}
