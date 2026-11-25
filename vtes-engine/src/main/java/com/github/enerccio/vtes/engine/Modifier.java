package com.github.enerccio.vtes.engine;

/**
 * A modifier that lasts the current action: +stealth, +bleed, +intercept, +votes in its referendum (Rulebook p. 25: action modifiers and
 * reactions last for the duration of the action). Read on demand, never written into the minion.
 *
 * @param limited counts against the bleed limit (Rulebook p. 20), only while it actually increases the amount
 */
public record Modifier(Stat stat, int minion, int amount, int action, int source, boolean limited) {

    public enum Stat { STEALTH, INTERCEPT, BLEED, VOTES }
}
