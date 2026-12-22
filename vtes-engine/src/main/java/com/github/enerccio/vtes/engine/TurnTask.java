package com.github.enerccio.vtes.engine;

/** A turn: the five phases in order (Rulebook p. 17), then the next Methuselah's turn, until the game ends. */
final class TurnTask extends Task {

    private Phase next;
    private boolean ended;
    /** The turn's beginning has been raised (before the unlock phase: First Tradition's choice to skip, ANK 20210110). */
    private boolean begun;

    TurnTask(Phase start) {
        this.next = start;
    }

    @Override
    protected Step step(Game g) {
        if (g.lastStandNext >= 0 && !ended) {
            // Last Stand: the turn ends now, with no discard phase; a minion phase under way ends (LSJ 20090731)
            ended = true;
            if (g.phase == Phase.MINION) {
                g.raise("minion_phase_ends", g.turnPlayer, -1, java.util.Map.of());
                g.endTemporaryControl(CardInstance.END_OF_MINION_PHASE, -1);
                return AGAIN;
            }
        }
        if (g.player(g.turnPlayer).ousted || ended) {
            return endTurn(g);
        }
        if (next == Phase.UNLOCK && !begun) {
            begun = true;
            g.bloodGains.clear();
            g.raise("turn_begins", g.turnPlayer, -1, java.util.Map.of());
            return AGAIN;
        }
        if (g.skipTurn) {
            g.skipTurn = false;
            g.log(g.seatName(g.turnPlayer) + " skips the turn");
            ended = true; // the turn is over once "turn_ends" has run
            return endTurn(g);
        }
        g.phase = next;
        switch (next) {
            case UNLOCK -> {
                next = Phase.MASTER;
                g.push(new UnlockPhase());
            }
            case MASTER -> {
                next = Phase.MINION;
                g.player(g.turnPlayer).masters++;
                g.push(new MasterPhase());
            }
            case MINION -> {
                next = Phase.INFLUENCE;
                g.actionsThisPhase = 0;
                g.push(new MinionPhase());
                if (g.pleas) {
                    g.push(new Bargains.PleaTask()); // after the truce: vampires in torpor to be rescued across the table
                }
                if (g.bargains) {
                    g.push(new Bargains.TruceTask()); // before the first action: a truce for the turn
                }
            }
            case INFLUENCE -> {
                next = Phase.DISCARD;
                Bargains.minionPhaseEnds(g);
                g.raise("minion_phase_ends", g.turnPlayer, -1, java.util.Map.of());
                g.endTemporaryControl(CardInstance.END_OF_MINION_PHASE, -1);
                // the transfers are set as the phase starts, before its triggers run ("if Ingrid is ready at the start
                // of your influence phase, you get +2 transfers"): the first three turns get fewer (Rulebook p. 35)
                PlayerState p = g.player(g.turnPlayer);
                p.transfers = Math.max(0, Math.min(g.turnNumber, 4) + Statics.playerTotal(g, "transfers", g.turnPlayer) + p.transferBonus);
                p.transferBonus = 0;
                g.push(new InfluencePhase());
            }
            case DISCARD -> {
                ended = true;
                g.push(new DiscardPhase());
            }
        }
        // the phase's start: its delayed replacements first, then "during your X phase" triggers (the unlock phase
        // raises its own, after unlocking)
        if (g.phase != Phase.UNLOCK) {
            g.raise(g.phase.name().toLowerCase(java.util.Locale.ROOT) + "_phase", g.turnPlayer, -1, java.util.Map.of());
        }
        return AGAIN;
    }

    /** The next turn goes to the next Methuselah still in the game, to the left (ENGINE-CONV-006: by seating). */
    private boolean endRaised;

    private Step endTurn(Game g) {
        // "at the end of the turn" (Leather Jacket, Carrion Coffin): raised once, its triggers run before the turn passes
        if (!endRaised && !g.player(g.turnPlayer).ousted) {
            endRaised = true;
            g.raise("discard_phase_ends", g.turnPlayer, -1, java.util.Map.of()); // Rachel Brandywine, before the turn's end
            g.raise("turn_ends", g.turnPlayer, -1, java.util.Map.of());
            return AGAIN;
        }
        endRaised = false;
        g.endTemporaryControl(); // "until the end of your turn" (Puppet Master)
        // the direction of play (Reversal of Fortunes, ENGINE-CONV-006): only the next turn follows it
        int nextSeat = g.reversed ? g.predator(g.turnPlayer) : g.prey(g.turnPlayer);
        if (g.lastStandNext >= 0) {
            nextSeat = g.player(g.lastStandNext).ousted ? nextSeat : g.lastStandNext; // Last Stand
            g.lastStandNext = -1;
        }
        if (nextSeat < 0 || (g.turnLimit > 0 && g.turnNumber >= g.turnLimit)) {
            return DONE;
        }
        g.turnPlayer = nextSeat;
        g.player(nextSeat).outOfTurnPlayed = false;
        g.uses.removeIf(k -> k.startsWith("turn:" + g.turnNumber + ":"));
        g.turnNumber++;
        if (g.lasting.removeIf(l -> !l.alive(g))) {
            g.handsDirty = true;
        }
        g.player(nextSeat).previousTurn = g.player(nextSeat).lastTurn;
        g.player(nextSeat).lastTurn = g.turnNumber;
        g.log("turn " + g.turnNumber + ": " + g.seatName(nextSeat));
        next = Phase.UNLOCK;
        ended = false;
        begun = false;
        return AGAIN;
    }
}
