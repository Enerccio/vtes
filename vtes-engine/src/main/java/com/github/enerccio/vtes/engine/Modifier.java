package com.github.enerccio.vtes.engine;

/**
 * A modifier that lasts the current action: +stealth, +bleed, +intercept, +votes in its referendum (Rulebook p. 25: action modifiers and
 * reactions last for the duration of the action). Read on demand, never written into the minion.
 *
 * @param limited counts against the bleed limit (Rulebook p. 20), only while it actually increases the amount
 */
public record Modifier(Stat stat, int minion, int amount, int action, int source, boolean limited, int maxTargetPool) {

    public Modifier(Stat stat, int minion, int amount, int action, int source, boolean limited) {
        this(stat, minion, amount, action, source, limited, -1);
    }

    /**
     * Whether it applies now: a bleed bonus "if the target Methuselah has 9 or fewer pool" reads the current target live
     * (Foreshadowing Destruction [DOM]; ENGINE-CONV-014), and counts against the limit only while it applies.
     */
    boolean applies(Game g) {
        return maxTargetPool < 0 || g.action != null && g.action.id == action && g.action.target >= 0
                && g.player(g.action.target).pool <= maxTargetPool;
    }

    public enum Stat { STEALTH, INTERCEPT, BLEED, VOTES }
}
