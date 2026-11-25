package com.github.enerccio.vtes.engine;

/** A turn: the five phases in order (Rulebook p. 17), then the next Methuselah's turn, until the game ends. */
final class TurnTask extends Task {

    private Phase next;
    private boolean ended;

    TurnTask(Phase start) {
        this.next = start;
    }

    @Override
    protected Step step(Game g) {
        if (g.player(g.turnPlayer).ousted || ended) {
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
                g.push(new MasterPhase());
            }
            case MINION -> {
                next = Phase.INFLUENCE;
                g.push(new MinionPhase());
            }
            case INFLUENCE -> {
                next = Phase.DISCARD;
                g.push(new InfluencePhase());
            }
            case DISCARD -> {
                ended = true;
                g.release("discard_phase", g.turnPlayer);
                g.push(new DiscardPhase());
            }
        }
        return AGAIN;
    }

    /** The next turn goes to the next Methuselah still in the game, to the left (ENGINE-CONV-006: by seating). */
    private Step endTurn(Game g) {
        int nextSeat = g.prey(g.turnPlayer);
        if (nextSeat < 0 || (g.turnLimit > 0 && g.turnNumber >= g.turnLimit)) {
            return DONE;
        }
        g.turnPlayer = nextSeat;
        g.uses.removeIf(k -> k.startsWith("turn:" + g.turnNumber + ":"));
        g.turnNumber++;
        g.lasting.removeIf(l -> !l.alive(g));
        g.log("turn " + g.turnNumber + ": " + g.seatName(nextSeat));
        next = Phase.UNLOCK;
        ended = false;
        return AGAIN;
    }
}
