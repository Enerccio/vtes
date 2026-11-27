package com.github.enerccio.vtes.engine;

import java.util.ArrayList;
import java.util.List;

/**
 * The combat in progress (Rulebook pp. 28-34), read by effects and by card legality. Side 0 is the acting minion (it
 * always gets the first opportunity, p. 29), side 1 the opposing one.
 */
public final class CombatState {

    final int id;
    final int[] minions;
    int round = 1;
    /** The step of the round, for what may be played now: before_range, maneuver, before_strikes, strike, damage_prevention, press, end_of_round. */
    String step = "before_range";
    boolean longRange;
    /** The side that made the last maneuver (no two in a row, p. 29), -1 for none this round. */
    int lastManeuver = -1;
    /** An uncancelled press to continue is pending (p. 32). */
    boolean pressContinue;
    int lastPress = -1;
    int[] optionalPresses = new int[2];
    /** A press the side must use to continue combat in the first round (Talbot's Chainsaw), by side. */
    boolean[] forcedPress = new boolean[2];
    /** Optional maneuvers for the whole combat (Spirit's Touch: "during the resulting combat"), by side. */
    int[] optionalManeuvers = new int[2];
    /** The strike a side committed to by using a maneuver that comes with it (pp. 29-30), null if none. */
    String[] committed = new String[2];
    /** Damage waiting for damage resolution, by side. */
    int[] normal = new int[2];
    int[] aggravated = new int[2];
    /** Provenance of the pending damage: inflicted as a strike, and with which weapon (-1 none). */
    boolean[] fromStrike = new boolean[2];
    int[] weapon = {-1, -1};
    /**
     * Blood or life stolen by the strikes resolving together, net by side, moved once they have all resolved, so two
     * Thefts of Vitae net out and nothing drains in between (ANK 20200123, LSJ 20041027); null outside strike resolution.
     */
    int[] stolen;
    /** The side whose damage is being prevented, -1 outside the prevent step. */
    int preventing = -1;
    /** Combat ends: a combat-ends strike resolved, or a combatant is no longer ready. */
    boolean ended;
    /** Combat ends right after this strike resolution (Anesthetic Touch's "immediately after the resolution", LSJ 20011210). */
    boolean endAfterResolution;
    /** Additional strikes still to make this round, by side (Rulebook p. 31). */
    int[] additional = new int[2];
    /** A limited source of additional strikes was used this round, by side: one only (p. 31, "(limited)"). */
    boolean[] limitedAdditional = new boolean[2];
    /** An optional additional strike from a card in play was taken this round, by side (Black Metamorphosis: 1 each round). */
    boolean[] optionalAdditionalUsed = new boolean[2];
    /** Strike cards played this round, to the ash heap once the round is over. */
    List<Integer> strikeCards = new ArrayList<>();

    CombatState(int id, int acting, int opposing) {
        this.id = id;
        this.minions = new int[]{acting, opposing};
    }

    CombatState copy() {
        CombatState c = new CombatState(id, minions[0], minions[1]);
        c.round = round;
        c.step = step;
        c.longRange = longRange;
        c.lastManeuver = lastManeuver;
        c.pressContinue = pressContinue;
        c.lastPress = lastPress;
        c.optionalPresses = optionalPresses.clone();
        c.forcedPress = forcedPress.clone();
        c.optionalManeuvers = optionalManeuvers.clone();
        c.committed = committed.clone();
        c.normal = normal.clone();
        c.aggravated = aggravated.clone();
        c.fromStrike = fromStrike.clone();
        c.weapon = weapon.clone();
        c.stolen = stolen == null ? null : stolen.clone();
        c.preventing = preventing;
        c.ended = ended;
        c.endAfterResolution = endAfterResolution;
        c.strikeCards = new ArrayList<>(strikeCards);
        c.additional = additional.clone();
        c.limitedAdditional = limitedAdditional.clone();
        c.optionalAdditionalUsed = optionalAdditionalUsed.clone();
        return c;
    }

    /** The side of a combatant, -1 if it is not in this combat. */
    int side(int minion) {
        return minions[0] == minion ? 0 : minions[1] == minion ? 1 : -1;
    }

    int opponent(int minion) {
        return minions[1 - side(minion)];
    }

    /** Starts the next round: close range again, no maneuvers, presses or commitments (p. 29). */
    void nextRound() {
        round++;
        step = "before_range";
        longRange = false;
        lastManeuver = -1;
        pressContinue = false;
        lastPress = -1;
        committed = new String[2];
        optionalPresses = new int[2]; // an optional press is usable only during the current round (G00096)
        additional = new int[2];
        limitedAdditional = new boolean[2];
        optionalAdditionalUsed = new boolean[2];
    }

    public boolean longRange() {
        return longRange;
    }

    public int round() {
        return round;
    }

    /** The acting minion (side 0) and the opposing one (side 1). */
    public int acting() {
        return minions[0];
    }

    public int opposing() {
        return minions[1];
    }

    public String step() {
        return step;
    }

    /** The strike cards played this round, set aside until it is over. */
    public List<Integer> strikeCards() {
        return List.copyOf(strikeCards);
    }
}
