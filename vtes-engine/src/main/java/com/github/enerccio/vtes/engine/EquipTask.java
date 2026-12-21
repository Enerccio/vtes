package com.github.enerccio.vtes.engine;

/**
 * An effect equips a minion with a card from hand (Concealed Weapon, Magic of the Smith): the equipment's cost applies
 * as normal, paid after its paying_cost window ({@link CostWindow}), where reductions that don't refer to an action
 * may be used (The Shard: G00130, G00131, ANK 20230824). Equipping this way is not an action (G00131).
 */
final class EquipTask extends Task {

    private final int minion;
    private final int equipment;
    /** "pay half the cost rounded down of the equipment" (Alastor). */
    private final boolean half;
    /**
     * Put on the minion, requirements ignored (Alastor, group G00110), rather than equipped: the equipment's own "when
     * equipped" effect doesn't apply (the Helicopter is not locked, LSJ 20090415), where an effect that equips does
     * apply it (Magic of the Smith: LSJ 20100119).
     */
    private final boolean put;
    /** "Do not pay the cost for this weapon" (Horrid Reality). */
    private final boolean free;
    /** "costs 1 additional pool", or "1 less pool or blood" (Filchware's Pawn Shop): pool first, then blood. */
    private final int costChange;
    private boolean windowed;
    private boolean equipped;
    /** The equipment was in a hand as the equipping began (Topaz: "when Topaz successfully equips from your hand"). */
    private boolean fromHand;

    EquipTask(int minion, int equipment) {
        this(minion, equipment, false, false);
    }

    EquipTask(int minion, int equipment, boolean half, boolean put) {
        this(minion, equipment, half, put, false);
    }

    EquipTask(int minion, int equipment, boolean half, boolean put, boolean free) {
        this(minion, equipment, half, put, free, 0);
    }

    EquipTask(int minion, int equipment, boolean half, boolean put, boolean free, int costChange) {
        this.costChange = costChange;
        this.minion = minion;
        this.equipment = equipment;
        this.half = half;
        this.put = put;
        this.free = free;
    }

    @Override
    protected Step step(Game g) {
        var program = g.program(equipment);
        int[] cost = CardPlays.equipCost(g, program, minion);
        int blood = cost[0];
        int pool = cost[1];
        if (half) {
            blood /= 2;
            pool /= 2;
        }
        if (free) {
            blood = 0;
            pool = 0;
        }
        if (costChange > 0) {
            pool += costChange;
        } else if (costChange < 0) {
            int off = -costChange;
            int fromPool = Math.min(off, pool);
            pool -= fromPool;
            blood = Math.max(0, blood - (off - fromPool));
        }
        if (equipped) {
            return DONE; // its effect has run
        }
        if (!windowed) {
            windowed = true;
            fromHand = g.card(equipment).zone() == Zone.HAND;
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
        g.log(g.name(minion) + (put ? " gets " : " is equipped with ") + g.name(equipment));
        int seat = g.controller(minion);
        if (paid > 0) {
            g.payPool(seat, paid, g.name(equipment));
        }
        // equipped from hand other than by an equip action of its own (Concealed Weapon: Topaz, PIB 20150105-2)
        if (fromHand && !free && !put && !(g.action != null && g.action.kind.equals("equip") && g.action.acting == minion)) {
            g.raise("equipped_from_hand", -1, minion, java.util.Map.of("equipper", new Eval.CardRef(minion),
                    "equipment", new Eval.CardRef(equipment)));
        }
        // equipment with Discipline modes, equipped by an effect (Magic of the Smith): the vampire uses it at its own
        // level, the highest mode it meets, as when equipping normally (G00132, LSJ 20080803)
        // put on with its requirements ignored (Alastor, Bauble): the inferior version (G00110), and no "when equipped"
        // effect (LSJ 20090415)
        int mi = 0;
        for (int i = program.modes().size() - 1; i > 0 && !put; i--) {
            if (CardPlays.meetsRequirements(g, seat, program, program.modes().get(i), minion)) {
                mi = i;
                break;
            }
        }
        var mode = program.modes().isEmpty() ? null : program.modes().get(mi);
        if (!put && mode != null && mode.play() != null && !CardPlays.empty(mode.play().effect())) {
            equipped = true;
            g.card(equipment).mode = mi;
            g.push(new EffectTask(mode.play().effect(), CardPlays.env(g, seat, new CardPlays.Play(equipment, mi, minion)),
                    seat, equipment));
            return AGAIN;
        }
        return DONE;
    }
}
