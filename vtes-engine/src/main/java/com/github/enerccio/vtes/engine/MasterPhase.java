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

    @Override
    protected Step step(Game g) {
        int seat = g.turnPlayer;
        if (!started) {
            started = true;
            actions = 1;
        }
        if (finished) {
            return DONE;
        }
        // abilities of cards in play used during the master phase (Chantry) take no master phase action
        List<CardPlays.Play> plays = actions > 0 ? CardPlays.legal(g, seat, CardPlays.Window.MASTER) : List.of();
        List<Question.Option> options = new ArrayList<>(CardPlays.options(g, plays));
        options.addAll(Abilities.options(g, Abilities.legal(g, seat, Abilities.Window.PHASE)));
        if (options.isEmpty()) {
            return DONE;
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
        if (chosen.id().startsWith("use:")) {
            g.push(new AbilityTask(g, q.seat(), Abilities.Use.parse(chosen.id())));
            return;
        }
        CardPlays.Play p = CardPlays.Play.parse(chosen.id());
        Ir.CardProgram program = g.program(p.card());
        actions--;
        if (program.tags().contains("trifle") && !trifleBonus) {
            trifleBonus = true;
            actions++;
        }
        g.push(new PlayTask(g, q.seat(), p));
    }
}
