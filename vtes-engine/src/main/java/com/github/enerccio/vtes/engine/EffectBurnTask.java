package com.github.enerccio.vtes.engine;

/**
 * A vampire an effect burns (Sacrificial Lamb, a card's "burn this vampire"): it would be burned, so its controller may
 * first play a card or use an ability "if this vampire would be burned" (Byzar: "instead, put 1 burn counter on him and
 * move him to torpor"; Reform Body). Averted, the vampire goes to torpor, or stays there, and is not burned; effects that
 * follow the burn find it still in play (LSJ 20100423, LSJ 20091217).
 */
final class EffectBurnTask extends Task {
    private final int vampire;
    private boolean asked;

    EffectBurnTask(int vampire) {
        this.vampire = vampire;
    }

    /** Whether to open the window: a vampire in play whose controller has something to use, no other burn pending. */
    static boolean wanted(Game g, int vampire) {
        return g.wouldBurn < 0 && g.isVampire(vampire) && g.combat == null && ContestBurnTask.mayAvert(g, vampire);
    }

    @Override
    protected Step step(Game g) {
        if (!asked) {
            asked = true;
            g.wouldBurn = vampire;
            g.wouldBurnBy = -1;
            g.burnAverted = false;
            g.push(new SoloWindow(g.controller(vampire), CardPlays.Window.WOULD_BURN));
            return AGAIN;
        }
        g.wouldBurn = -1;
        if (g.burnAverted) {
            g.burnAverted = false;
            if (g.card(vampire).zone == Zone.READY) {
                g.sendToTorpor(vampire);
            }
            return DONE;
        }
        if (Game.inPlay(g.card(vampire).zone)) {
            g.burn(vampire);
        }
        return DONE;
    }
}
