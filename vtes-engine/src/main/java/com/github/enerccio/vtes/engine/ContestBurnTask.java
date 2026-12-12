package com.github.enerccio.vtes.engine;

/**
 * A copy burned because another enters play and it cannot be contested (Jimmy Dunn): it would be burned, so its controller
 * may play a card "usable if this vampire would be burned" first (Reform Body). Such a card sends it to torpor, but it is
 * burned all the same, since it cannot be contested (LSJ 19990719, RTR 19991001).
 */
final class ContestBurnTask extends Task {
    private final int vampire;
    private boolean asked;

    ContestBurnTask(int vampire) {
        this.vampire = vampire;
    }

    /** Whether the vampire's controller has a card to play as it would be burned. */
    static boolean mayAvert(Game g, int vampire) {
        Zone z = g.card(vampire).zone;
        if (z != Zone.READY && z != Zone.TORPOR) {
            return false;
        }
        int before = g.wouldBurn;
        g.wouldBurn = vampire;
        try {
            return SoloWindow.any(g, g.controller(vampire), CardPlays.Window.WOULD_BURN);
        } finally {
            g.wouldBurn = before;
        }
    }

    @Override
    protected Step step(Game g) {
        if (!asked) {
            asked = true;
            if (mayAvert(g, vampire)) {
                g.wouldBurn = vampire;
                g.wouldBurnBy = -1;
                g.burnAverted = false;
                g.push(new SoloWindow(g.controller(vampire), CardPlays.Window.WOULD_BURN));
                return AGAIN;
            }
        }
        if (g.wouldBurn == vampire) {
            g.wouldBurn = -1;
            if (g.burnAverted) {
                g.burnAverted = false;
                if (g.card(vampire).zone == Zone.READY) {
                    g.sendToTorpor(vampire);
                }
            }
        }
        if (Game.inPlay(g.card(vampire).zone)) {
            g.log(g.name(vampire) + " is burned instead of contesting the new copy");
            g.burn(vampire);
        }
        return DONE;
    }
}
