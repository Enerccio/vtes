package com.github.enerccio.vtes.engine;

/**
 * A ready titled vampire has just been burned or sent to torpor: each other Methuselah, clockwise from the turn player,
 * may play an out-of-turn master card usable then (Leadership Vacuum), which binds it as {@code leaving}.
 */
final class TitledLeft extends Task {

    private final int vampire;
    private final int seat;
    private final int votes;
    private int next;

    TitledLeft(int vampire, int seat, int votes) {
        this.vampire = vampire;
        this.seat = seat;
        this.votes = votes;
    }

    @Override
    protected Step step(Game g) {
        int n = g.players.size();
        while (next < n) {
            int s = g.around(g.turnPlayer, next++);
            if (s == seat || g.player(s).ousted()) {
                continue;
            }
            open(g);
            if (SoloWindow.any(g, s, CardPlays.Window.TITLED_LEFT)) {
                // the window stays open while that Methuselah plays; reopened for the next seat as this task steps again
                g.push(new SoloWindow(s, CardPlays.Window.TITLED_LEFT));
                return AGAIN;
            }
        }
        g.titledLeaving = -1;
        g.titledLeavingSeat = -1;
        return DONE;
    }

    private void open(Game g) {
        g.titledLeaving = vampire;
        g.titledLeavingSeat = seat;
        g.titledLeavingVotes = votes;
    }
}
