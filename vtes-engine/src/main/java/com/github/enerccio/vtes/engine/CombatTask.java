package com.github.enerccio.vtes.engine;

/**
 * Combat, so far only its default: one round at close range, each minion strikes with its hands (damage equal to its
 * strength), strikes resolve at the same time, no presses (Rulebook pp. 29-32). A vampire mends each point of damage
 * by burning 1 blood; damage it cannot mend leaves it wounded, and a wounded vampire goes to torpor after all the
 * damage is handled. An ally burns 1 life per point and is burned at 0 life (p. 32).
 * <p>
 * Not yet: combat cards, weapons, maneuvers and range, presses, additional strikes, prevention, aggravated damage.
 */
final class CombatTask extends Task {

    private final int first;
    private final int second;

    CombatTask(int first, int second) {
        this.first = first;
        this.second = second;
    }

    @Override
    protected Step step(Game g) {
        g.log("combat: " + g.name(first) + " and " + g.name(second));
        int toFirst = g.strength(second);
        int toSecond = g.strength(first);
        damage(g, first, toFirst);
        damage(g, second, toSecond);
        g.log("combat ends");
        return DONE;
    }

    private static void damage(Game g, int minion, int amount) {
        CardInstance c = g.card(minion);
        if (amount <= 0 || c.zone != Zone.READY) {
            return;
        }
        if (g.isVampire(minion)) {
            int mended = Math.min(c.counters, amount);
            c.counters -= mended;
            if (mended < amount) {
                g.log(g.name(minion) + " is wounded and goes to torpor");
                g.sendToTorpor(minion);
            }
        } else {
            c.counters -= amount;
            if (c.counters <= 0) {
                g.log(g.name(minion) + " is burned");
                g.burn(minion);
            }
        }
    }
}
