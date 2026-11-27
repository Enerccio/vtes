package com.github.enerccio.vtes.engine;

/**
 * An effect equips a minion with a card from hand (Concealed Weapon, Magic of the Smith): the equipment's cost applies
 * as normal, paid after its paying_cost window ({@link CostWindow}), where reductions that don't refer to an action
 * may be used (The Shard: G00130, G00131, ANK 20230824). Equipping this way is not an action (G00131).
 */
final class EquipTask extends Task {

    private final int minion;
    private final int equipment;
    private boolean windowed;

    EquipTask(int minion, int equipment) {
        this.minion = minion;
        this.equipment = equipment;
    }

    @Override
    protected Step step(Game g) {
        var program = g.program(equipment);
        int blood = CardPlays.bloodCost(program);
        int pool = CardPlays.poolCost(program);
        if (!windowed) {
            windowed = true;
            g.reducedPool = 0;
            g.reducedBlood = 0;
            if (blood + pool > 0) {
                g.push(new CostWindow(g.controller(minion), equipment, blood, pool, minion));
                return AGAIN;
            }
        }
        g.card(minion).counters -= Math.min(g.card(minion).counters, Math.max(0, blood - g.reducedBlood));
        int paid = Math.max(0, pool - g.reducedPool);
        g.reducedPool = 0;
        g.reducedBlood = 0;
        g.putOn(equipment, minion);
        if (paid > 0) {
            g.burnPool(g.controller(minion), paid);
        }
        return DONE;
    }
}
