package com.github.enerccio.vtes.engine;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * A Methuselah. An ousted player keeps their state: they can still win on victory points (Rulebook p. 37).
 */
public final class PlayerState {

    final int seat;
    final String name;
    int pool = 30;
    Vp vp = Vp.ZERO;
    boolean ousted;
    /** Transfers left in the current influence phase. */
    int transfers;
    /** Transfers added at the start of the next influence phase (The Capuchin: "+3 transfers"). */
    int transferBonus;
    /** Unlock phases this Methuselah has had: "between their unlock phases" limits and "next unlock phase" effects. */
    int unlocks;
    /** Master phases begun: "until their next master phase" (Camarilla Vitae Slave). */
    int masters;
    /** Cards whose effects this Methuselah ignores for the rest of the game (Recalled to the Founder): card iids. */
    List<Integer> exempt = List.of();
    /** An out-of-turn master card played since this Methuselah's last turn (Rulebook p. 9): one at most. */
    boolean outOfTurnPlayed;
    /** Master phase actions this Methuselah loses in their next master phase (out-of-turn masters, p. 9). */
    int masterDebt;
    /** "The next X actions minions you control perform this turn get +1 stealth" (Veil the Legions [OBF]). */
    int veilActions;
    int veilTurn = -1;
    int veilAfter = -1;
    /** Pool owed on credit (Temptation of Greater Power), 1 paid in each of this Methuselah's discard phases. */
    int debt;
    /** The turn number of this Methuselah's last turn, -1 before their first. */
    int lastTurn = -1;
    /** The turn number of this Methuselah's turn before {@link #lastTurn}, -1 if none. */
    int previousTurn = -1;

    /** Whether the next referendum a vampire of this Methuselah calls in that turn passes automatically. */
    boolean autoPasses(int turn) {
        return autoPassTurn == turn || autoPassTurn == Prims.ANY_TURN
                || autoPassNextTurn && autoPassTurn >= 0 && (lastTurn <= autoPassTurn || previousTurn <= autoPassTurn && turn == lastTurn);
    }

    /** Bleed actions of this Methuselah's minions that were blocked (Dream World [PRE]: "until a bleed action is blocked"). */
    int bleedsBlocked;
    /** The cards this Methuselah played, as "name@turn" (Hanging Fermata: "during your previous turn"). */
    java.util.Set<String> playedNames = new java.util.HashSet<>();
    /** The turn number in which this Methuselah last gained a victory point (Lextalionis), -1 if never. */
    int vpTurn = -1;
    /** The last turn a minion of the Methuselah's attempted a bleed that was not a successful bleed (Donatien). */
    int failedBleedTurn = -1;
    /** The turn in which the next referendum a vampire of this Methuselah calls passes automatically (Cryptic Rider). */
    int autoPassTurn = -1;
    /** It passes until the end of this Methuselah's next turn after {@link #autoPassTurn} (Cryptic Rider's draft effect). */
    boolean autoPassNextTurn;
    /** The turn this Methuselah last played a master card from hand in their master phase (Winchester Mansion). */
    int masterFromHandTurn = -1;
    /** Only a referendum called by a vampire of this sect passes (Día de los Muertos); null: any. */
    String autoPassSect;
    /** The turn whose unlock phase this Methuselah used a burn option in (one each unlock phase, p. 17), -1 if none. */
    int burnOptionTurn = -1;
    /**
     * Withdrawing from the game (Rulebook p. 38): announced in an unlock phase, it succeeds as the next one starts if
     * no minion of theirs entered combat and no blood or pool was lost (or spent) meanwhile. The pool and each vampire's
     * blood as last seen, so a loss shows even when it is made up again later.
     */
    boolean withdrawing;
    boolean withdrawFailed;
    /** Made to attempt it (Brinksmanship): a failed withdrawal ousts. */
    boolean withdrawForced;
    /** How often this Methuselah may still shuffle their ash heap into their library ({@link Game#recursions}). */
    int recursions;
    /** Has withdrawn from the game (also {@link #ousted}: out of the game, but not ousted for victory points). */
    boolean withdrawn;
    /** Ousted at the next check, whatever the pool (Brinksmanship). */
    boolean mustOust;
    int withdrawPool;
    java.util.Map<Integer, Integer> withdrawBlood = java.util.Map.of();
    final EnumMap<Zone, ArrayList<Integer>> zones = new EnumMap<>(Zone.class);

    PlayerState(int seat, String name) {
        this.seat = seat;
        this.name = name;
        for (Zone z : Zone.values()) {
            if (z != Zone.ON_CARD) {
                zones.put(z, new ArrayList<>());
            }
        }
    }

    PlayerState copy() {
        PlayerState p = new PlayerState(seat, name);
        p.pool = pool;
        p.vp = vp;
        p.ousted = ousted;
        p.transfers = transfers;
        p.transferBonus = transferBonus;
        p.unlocks = unlocks;
        p.masters = masters;
        p.exempt = exempt;
        p.outOfTurnPlayed = outOfTurnPlayed;
        p.masterDebt = masterDebt;
        p.veilActions = veilActions;
        p.veilTurn = veilTurn;
        p.veilAfter = veilAfter;
        p.debt = debt;
        p.lastTurn = lastTurn;
        p.previousTurn = previousTurn;
        p.bleedsBlocked = bleedsBlocked;
        p.playedNames = new java.util.HashSet<>(playedNames);
        p.vpTurn = vpTurn;
        p.failedBleedTurn = failedBleedTurn;
        p.autoPassTurn = autoPassTurn;
        p.autoPassNextTurn = autoPassNextTurn;
        p.masterFromHandTurn = masterFromHandTurn;
        p.autoPassSect = autoPassSect;
        p.burnOptionTurn = burnOptionTurn;
        p.withdrawing = withdrawing;
        p.withdrawFailed = withdrawFailed;
        p.withdrawForced = withdrawForced;
        p.withdrawn = withdrawn;
        p.recursions = recursions;
        p.mustOust = mustOust;
        p.withdrawPool = withdrawPool;
        p.withdrawBlood = withdrawBlood;
        for (Map.Entry<Zone, ArrayList<Integer>> e : zones.entrySet()) {
            p.zones.put(e.getKey(), new ArrayList<>(e.getValue()));
        }
        return p;
    }

    List<Integer> zone(Zone z) {
        return zones.get(z);
    }

    public int seat() {
        return seat;
    }

    public String name() {
        return name;
    }

    public int pool() {
        return pool;
    }

    public Vp vp() {
        return vp;
    }

    public boolean ousted() {
        return ousted;
    }

    /** Has withdrawn from the game: {@link #ousted} too, but by no one. */
    public boolean withdrawn() {
        return withdrawn;
    }

    public List<Integer> cards(Zone z) {
        return List.copyOf(zones.get(z));
    }
}
