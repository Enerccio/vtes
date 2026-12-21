package com.github.enerccio.vtes.engine;

import java.util.ArrayList;
import java.util.List;

/**
 * The combat in progress (Rulebook pp. 28-34), read by effects and by card legality. Side 0 is the acting minion (it
 * always gets the first opportunity, p. 29), side 1 the opposing one.
 */
public final class CombatState {
    /** The blood each point of aggravated damage costs to heal is multiplied by this (Sword of Nuln: 2), at the mend step. */
    int aggravatedMendFactor = 1;


    final int id;
    final int[] minions;
    int round = 1;
    /** The step of the round, for what may be played now: before_range, maneuver, before_strikes, strike, damage_prevention, press, end_of_round. */
    String step = "before_range";
    boolean longRange;
    /** The previous round's range (Seren Sukardi). */
    boolean prevLongRange;
    /** The side that made the last maneuver (no two in a row, p. 29), -1 for none this round. */
    int lastManeuver = -1;
    /** An uncancelled press to continue is pending (p. 32). */
    boolean pressContinue;
    int lastPress = -1;
    int[] optionalPresses = new int[2];
    /** How many of those are only usable to continue combat (Mighty Grapple [POT]). */
    int[] optionalContinueOnly = new int[2];
    /** Optional presses "only usable to end combat" (Bloodform [VIC]), among optionalPresses. */
    int[] optionalEndOnly = new int[2];
    /** A press the side must use to continue combat in the first round (Talbot's Chainsaw), by side. */
    boolean[] forcedPress = new boolean[2];
    /** Optional maneuvers for the whole combat (Spirit's Touch: "during the resulting combat"), by side. */
    int[] optionalManeuvers = new int[2];
    /** How many of the optional maneuvers are only usable to get to long range (Repulsion [pre]). */
    int[] longOnlyManeuvers = new int[2];
    /** How many of this round's maneuvers are only usable to get to close range (Angel's Gift). */
    int[] closeOnlyManeuvers = new int[2];
    /** The strike a side committed to by using a maneuver that comes with it (pp. 29-30), null if none. */
    String[] committed = new String[2];
    /** The first lasting effect id made after each side committed to its strike (ENGINE-CONV-012). */
    int[] committedLasting = {-1, -1};
    /** The retainer each side's strike targets this round instead of the opposing minion, or -1 (Rulebook p. 33). */
    int[] strikeAt = {-1, -1};
    /** The round's strikes as chosen ("declared", for Rötschreck), by side: a strike descriptor, "hand", or null for none. */
    String[] declared = new String[2];
    /** Damage waiting for damage resolution, by side. */
    int[] normal = new int[2];
    /** Damage was dealt in the end-of-round window (Pulled Fangs): resolved before the window goes on. */
    boolean damageAtRoundEnd;
    int[] aggravated = new int[2];
    /** Provenance of the pending damage: inflicted as a strike, and with which weapon (-1 none). */
    boolean[] fromStrike = new boolean[2];
    /** The side's damage from the strike this round stays normal whatever would make it aggravated (Psychic Assault). */
    boolean[] neverAggravated = new boolean[2];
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
    /** Ended by an abort (Rötschreck: "the combat scope closes"): no end of the round either. */
    boolean aborted;
    /** An abort a "combat would end" effect may still replace (Rötschreck: Telepathic Tracking, Psyche!, RTR 20020501). */
    boolean abortReplaceable;
    /** Combat ends right after this strike resolution (Anesthetic Touch's "immediately after the resolution", LSJ 20011210). */
    boolean endAfterResolution;
    /** Additional strikes still to make this round, by side (Rulebook p. 31). */
    int[] additional = new int[2];
    /** A limited source of additional strikes was used this round, by side: one only (p. 31, "(limited)"). */
    boolean[] limitedAdditional = new boolean[2];
    /** The additional strikes may only be dodges (Wind Dance [THA]: "1 additional strike: dodge"). */
    boolean[] dodgeOnly = new boolean[2];
    /** The additional strikes may only be hand strikes (Devil-Channel: Back). */
    boolean[] handOnly = new boolean[2];
    /** The additional strikes only of cards requiring this Discipline (Valerius Maior), or null. */
    String[] disciplineOnly = new String[2];
    /** The gun the minion's next additional strike must use (Caseless Rounds), -1 for none; used once each round. */
    int[] gunOnly = {-1, -1};
    boolean[] gunAdditionalUsed = new boolean[2];
    /** An optional additional strike from a card in play was taken this round, by side (Black Metamorphosis: 1 each round). */
    boolean[] optionalAdditionalUsed = new boolean[2];
    /** The names of the cards played in this combat, one entry for each (Groaning Corpse: "already played this combat"). */
    List<String> playedNames = new ArrayList<>();
    /** Strike cards played this round, to the ash heap once the round is over. */
    List<Integer> strikeCards = new ArrayList<>();
    /** The damage each side's strikes inflicted this round after prevention (Disarm), and the blood each side lost to damage (Taste of Vitae). */
    int[] inflicted = new int[2];
    int[] bloodLost = new int[2];
    /** Minions sent to torpor or burned at this round's damage resolution ("going to torpor", "being burned"). */
    List<Integer> toTorpor = new ArrayList<>();
    List<Integer> burned = new ArrayList<>();
    /** The vampire about to go to torpor while the torpor_replacement window is open (Decapitate [POT]); -1 if none. */
    int torporCandidate = -1;
    /** The vampire that diablerizes the torpor candidate instead (Amaranth), set in the torpor_replacement window; -1. */
    int diablerist = -1;
    /**
     * The vampire a diablerie in combat (Amaranth) failed to burn: it goes to torpor again, through the torpor_replacement
     * window, so another Amaranth may be played (Byzar, ANK 20210424); -1 if none.
     */
    int torporAgain = -1;
    /** The range was set for this round: the determine range step is skipped (Immortal Grapple [POT]'s next round). */
    boolean rangeSet;
    /** The round that is at close range with no determine range step (Immortal Grapple [POT]); -1 if none. */
    int closeNextRound = -1;
    /** The aim on each side's strike this round (Target Vitals: +2 damage), 0 if none. */
    int[] aim = new int[2];
    /** The environmental damage each side takes at this strike resolution (Carrion Crows), not inflicted by a minion. */
    int[] environmental = new int[2];
    /** Of the damage waiting to be resolved, how much no card can prevent (Weather Control's, before range). */
    int[] unpreventable = new int[2];
    /** The minion cannot press this round (Target Vitals: "they cannot press this round"). */
    boolean[] noPress = new boolean[2];
    /** "This damage cannot be prevented by cards requiring Fortitude" (Soul Burn), this round. */
    boolean[] noFortitude = new boolean[2];
    /** The damage is only preventable by cards requiring these Disciplines (Death of the Drum [mel]), null: any. */
    String[] onlyPreventableBy = new String[2];
    /** "This damage cannot be prevented by equipment" (Personal Scourge): this round. */
    boolean[] noEquipmentPrevention = new boolean[2];
    /** This round, only equipment prevents the minion's damage (Strike at the True Flesh). */
    boolean[] onlyEquipmentPrevention = new boolean[2];
    /** The range set for the next round (Target Head): 1 long, 0 close, -1 none. */
    int nextRange = -1;
    /** This round's choose-strike step goes the other way (Rapid Thought [CEL]). */
    boolean strikeOrderSwapped;
    /** The side whose strike is cancelled, to choose a new one (Primal Instincts [AUS]); -1 for none. */
    int rechoose = -1;
    /** During the mend step: the vampires to burn after the would_burn window (Reform Body); null otherwise. */
    List<Integer> deferBurns;
    /** The vampires whose burn at the mend step waits for its would_burn window: not "reduced to zero" (Anathema). */
    List<Integer> burningNow = List.of();
    /** An effect in the combat_would_end window starts a new round instead (Telepathic Tracking [AUS]). */
    boolean newRound;
    /** Vampires that will not go to torpor until combat ends, still wounded (Undead Persistence [for]). */
    List<Integer> persisting = new ArrayList<>();
    /** The combatants ready as the combat ended (an abort records them before the effect goes on: Rötschreck). */
    List<Integer> readyAtEnd = new ArrayList<>();
    /** Imbued whose Expiate burned them and the opposing monster this combat. */
    List<Integer> expiated = new ArrayList<>();
    /** The damage on each side before this resolution's prevention, from a hand or melee weapon strike (Inflict). */
    int[] beforePrevention;
    /** Vampires kept from going to torpor at this mend step, staying ready (Minor Boon); combat ends. */
    List<Integer> spared = new ArrayList<>();
    /** Vampires an effect sends to torpor at this round's mend step (Ashes to Ashes [thn]). */
    /** The strikes' effects are resolving: a strike that sends a combatant to torpor does it at the mend step. */
    boolean resolvingStrikes;
    /** Ilomba's losses its controller put after its bearer's damage resolution, as {retainer, points} (LSJ 20090617-2). */
    List<int[]> lifeAfterDamage = new ArrayList<>();
    List<Integer> forcedTorpor = new ArrayList<>();
    /** The round has a press to continue made by no minion (Frenzy), applied as its press step begins. */
    boolean autoPress;
    /** A combat with the opposing minion is queued, to begin after this one ends (Psyche! [CEL]); only one (RTR 20020501). */
    boolean queued;
    /** An "about to end" effect was used as the combat would end (Psyche!, Hunting the Quarry [cel]): no "would end"
     *  effect that starts a new round can follow it (ANK 20191219). */
    boolean aboutToEnd;
    /** The minion whose block began this combat, -1 for any other combat (a queued one, Deep Song's); and the cards on it
     *  as it began (Sniper Rifle: "the resulting combat" of the bearer's block, LSJ 20010814, LSJ 20021028). */
    int blockedBy = -1;
    List<Integer> blockerCards = List.of();
    /** The sources whose "each round" damage has been dealt this round (Weather Control). */
    List<Integer> roundDamageDone = new ArrayList<>();
    /** One entry for each strike declared with a weapon in this combat (Glaser Rounds). */
    List<Integer> weaponUses = new ArrayList<>();
    /** The damage each weapon has inflicted in this combat, after prevention (Wooden Stake). */
    java.util.Map<Integer, Integer> weaponDamage = new java.util.HashMap<>();
    /** The damage each minion has taken in this combat, after prevention (Franciscus). */
    java.util.Map<Integer, Integer> damageTaken = new java.util.HashMap<>();
    /** The damage each minion's strikes have inflicted in this combat, after prevention, environmental aside (Transfusion). */
    java.util.Map<Integer, Integer> inflictedBy = new java.util.HashMap<>();
    /**
     * The damage a minion had taken in this combat when a "takes N or more damage this combat" effect first applied to
     * it (Kraken's Kiss): only what comes after counts (LSJ 20010610).
     */
    java.util.Map<Integer, Integer> torporBase = new java.util.HashMap<>();
    /** Minions whose Gemini's Mirror [OBF] came up heads: it no longer protects them this combat. */
    java.util.Set<Integer> mirrorOff = new java.util.HashSet<>();
    /** The weapons the strikes of this resolution were made with (Dragon's Breath Rounds burns its gun after it). */
    List<Integer> struckWith = new ArrayList<>();
    /** Damage inflicted on each side this round so far, after prevention (Flesh of Marble). */
    int[] roundTaken = new int[2];
    /** Damage dealt to each side this round before prevention, and how much of it aggravated (Revelation of Wrath). */
    int[] roundDealtTo = new int[2];
    int[] roundAggTo = new int[2];
    /** The blood each side burned this round to mend damage or to prevent its destruction (Ossian). */
    int[] roundMendBlood = new int[2];
    /** Blood or life each side stole with a strike this round (The Oath). */
    int[] roundStole = new int[2];
    /** The damage each side took in the previous round, after prevention (Ecstatic Agony). */
    int[] lastRoundTaken = new int[2];
    /** Cards played in this round of combat, and the rounds in a row with none since a vampire persists. */
    int cardsPlayed;
    int quietRounds;
    /** Damage each side's hand strikes inflicted this round, after prevention (Basilisk's Touch). */
    int[] handInflicted = new int[2];
    /** Optional maneuvers for this round only, and for the next one (Circle). */
    int[] roundManeuvers = new int[2];
    int[] nextRoundManeuvers = new int[2];
    /** This strike resolution, by side: the damage before prevention, and how much was prevented by cards requiring
     *  Fortitude and by anything else (Poker); blood burned elsewhere to mend it (Brother's Blood). */
    int[] dealtBefore = new int[2];
    int[] forPrevented = new int[2];
    int[] otherPrevented = new int[2];
    int[] mendCredit = new int[2];
    /** The round in which a maneuver was cancelled (Rigor Mortis [THN]: once each round), -1 for none. */
    int maneuverCancelRound = -1;
    /** The card whose maneuver was cancelled this round (Rigor Mortis [THN]): its press goes too (ANK 20230114). */
    int cancelledManeuverCard = -1;
    /** The card whose maneuver is being made. */
    int maneuverCard = -1;
    /** The strikes being chosen are additional ones (Stutter-Step [CEL]: "not usable as an additional strike"). */
    boolean additionalPair;
    /** The last round whose "each round" grants were given (Fear of the Void Below), and whose range a setter chose. */
    int eachRoundGranted;
    int rangeChosen;
    /** Each side's blood at the last check, for "blood is reduced to 0 in combat" (Anathema). */
    int[] lastBlood = {-1, -1};

    CombatState(int id, int acting, int opposing) {
        this.id = id;
        this.minions = new int[]{acting, opposing};
    }

    CombatState copy() {
        CombatState c = new CombatState(id, minions[0], minions[1]);
        c.round = round;
        c.playedNames = new ArrayList<>(playedNames);
        c.natural = natural;
        c.step = step;
        c.damageAtRoundEnd = damageAtRoundEnd;
        c.longRange = longRange;
        c.prevLongRange = prevLongRange;
        c.lastManeuver = lastManeuver;
        c.pressContinue = pressContinue;
        c.lastPress = lastPress;
        c.optionalPresses = optionalPresses.clone();
        c.optionalContinueOnly = optionalContinueOnly.clone();
        c.optionalEndOnly = optionalEndOnly.clone();
        c.forcedPress = forcedPress.clone();
        c.optionalManeuvers = optionalManeuvers.clone();
        c.longOnlyManeuvers = longOnlyManeuvers.clone();
        c.closeOnlyManeuvers = closeOnlyManeuvers.clone();
        c.handInflicted = handInflicted.clone();
        c.roundManeuvers = roundManeuvers.clone();
        c.nextRoundManeuvers = nextRoundManeuvers.clone();
        c.dealtBefore = dealtBefore.clone();
        c.forPrevented = forPrevented.clone();
        c.otherPrevented = otherPrevented.clone();
        c.mendCredit = mendCredit.clone();
        c.maneuverCancelRound = maneuverCancelRound;
        c.cancelledManeuverCard = cancelledManeuverCard;
        c.maneuverCard = maneuverCard;
        c.additionalPair = additionalPair;
        c.eachRoundGranted = eachRoundGranted;
        c.rangeChosen = rangeChosen;
        c.committed = committed.clone();
        c.committedLasting = committedLasting.clone();
        c.strikeAt = strikeAt.clone();
        c.declared = declared.clone();
        c.normal = normal.clone();
        c.aggravated = aggravated.clone();
        c.fromStrike = fromStrike.clone();
        c.neverAggravated = neverAggravated.clone();
        c.weapon = weapon.clone();
        c.stolen = stolen == null ? null : stolen.clone();
        c.preventing = preventing;
        c.ended = ended;
        c.aborted = aborted;
        c.abortReplaceable = abortReplaceable;
        c.endAfterResolution = endAfterResolution;
        c.strikeCards = new ArrayList<>(strikeCards);
        c.additional = additional.clone();
        c.limitedAdditional = limitedAdditional.clone();
        c.dodgeOnly = dodgeOnly.clone();
        c.handOnly = handOnly.clone();
        c.disciplineOnly = disciplineOnly.clone();
        c.gunOnly = gunOnly.clone();
        c.gunAdditionalUsed = gunAdditionalUsed.clone();
        c.optionalAdditionalUsed = optionalAdditionalUsed.clone();
        c.inflicted = inflicted.clone();
        c.bloodLost = bloodLost.clone();
        c.toTorpor = new ArrayList<>(toTorpor);
        c.burned = new ArrayList<>(burned);
        c.torporCandidate = torporCandidate;
        c.torporAgain = torporAgain;
        c.diablerist = diablerist;
        c.rangeSet = rangeSet;
        c.closeNextRound = closeNextRound;
        c.aim = aim.clone();
        c.environmental = environmental.clone();
        c.unpreventable = unpreventable.clone();
        c.noPress = noPress.clone();
        c.noFortitude = noFortitude.clone();
        c.onlyPreventableBy = onlyPreventableBy.clone();
        c.noEquipmentPrevention = noEquipmentPrevention.clone();
        c.onlyEquipmentPrevention = onlyEquipmentPrevention.clone();
        c.nextRange = nextRange;
        c.strikeOrderSwapped = strikeOrderSwapped;
        c.rechoose = rechoose;
        c.deferBurns = deferBurns == null ? null : new ArrayList<>(deferBurns);
        c.burningNow = burningNow;
        c.newRound = newRound;
        c.persisting = new ArrayList<>(persisting);
        c.readyAtEnd = new ArrayList<>(readyAtEnd);
        c.expiated = new ArrayList<>(expiated);
        c.beforePrevention = beforePrevention == null ? null : beforePrevention.clone();
        c.spared = new ArrayList<>(spared);
        c.forcedTorpor = new ArrayList<>(forcedTorpor);
        c.resolvingStrikes = resolvingStrikes;
        c.lifeAfterDamage = new ArrayList<>(lifeAfterDamage);
        c.autoPress = autoPress;
        c.lastBlood = lastBlood.clone();
        c.queued = queued;
        c.aboutToEnd = aboutToEnd;
        c.blockedBy = blockedBy;
        c.blockerCards = blockerCards;
        c.roundDamageDone = new ArrayList<>(roundDamageDone);
        c.weaponUses = new ArrayList<>(weaponUses);
        c.weaponDamage = new java.util.HashMap<>(weaponDamage);
        c.damageTaken = new java.util.HashMap<>(damageTaken);
        c.inflictedBy = new java.util.HashMap<>(inflictedBy);
        c.torporBase = new java.util.HashMap<>(torporBase);
        c.mirrorOff = new java.util.HashSet<>(mirrorOff);
        c.struckWith = new ArrayList<>(struckWith);
        c.roundTaken = roundTaken.clone();
        c.roundDealtTo = roundDealtTo.clone();
        c.roundAggTo = roundAggTo.clone();
        c.roundMendBlood = roundMendBlood.clone();
        c.roundStole = roundStole.clone();
        c.lastRoundTaken = lastRoundTaken.clone();
        c.cardsPlayed = cardsPlayed;
        c.quietRounds = quietRounds;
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
    /** The minion acting in this combat without Nar-Sheptha's swap (side 0 unless she swaps it). */
    int natural = -1;

    /**
     * Swaps the two sides, every per-side value with them: Nar-Sheptha's "the opposing minion is considered the acting
     * minion" read again at a new round, so it ends once she is gone (ANK 20211022).
     */
    void swapSides() {
        for (java.lang.reflect.Field f : CombatState.class.getDeclaredFields()) {
            if (java.lang.reflect.Modifier.isStatic(f.getModifiers()) || !f.getType().isArray()) {
                continue;
            }
            try {
                Object arr = f.get(this);
                if (arr != null && java.lang.reflect.Array.getLength(arr) == 2) {
                    Object a0 = java.lang.reflect.Array.get(arr, 0);
                    java.lang.reflect.Array.set(arr, 0, java.lang.reflect.Array.get(arr, 1));
                    java.lang.reflect.Array.set(arr, 1, a0);
                }
            } catch (IllegalAccessException e) {
                throw new IllegalStateException(e);
            }
        }
    }

    void nextRound() {
        round++;
        prevLongRange = longRange;
        step = "before_range";
        longRange = false;
        lastManeuver = -1;
        pressContinue = false;
        lastPress = -1;
        autoPress = false;
        roundDamageDone = new ArrayList<>();
        committed = new String[2];
        committedLasting = new int[]{-1, -1};
        strikeAt = new int[]{-1, -1};
        declared = new String[2];
        optionalPresses = new int[2]; // an optional press is usable only during the current round (G00096)
        optionalContinueOnly = new int[2];
        optionalEndOnly = new int[2];
        additional = new int[2];
        limitedAdditional = new boolean[2];
        dodgeOnly = new boolean[2];
        handOnly = new boolean[2];
        disciplineOnly = new String[2];
        gunOnly = new int[]{-1, -1};
        gunAdditionalUsed = new boolean[2];
        optionalAdditionalUsed = new boolean[2];
        inflicted = new int[2];
        handInflicted = new int[2];
        roundManeuvers = nextRoundManeuvers;
        closeOnlyManeuvers = new int[2];
        nextRoundManeuvers = new int[2];
        lastRoundTaken = roundTaken;
        roundTaken = new int[2];
        roundDealtTo = new int[2];
        roundAggTo = new int[2];
        roundMendBlood = new int[2];
        roundStole = new int[2];
        bloodLost = new int[2];
        toTorpor = new ArrayList<>();
        burned = new ArrayList<>();
        rangeSet = false;
        aim = new int[2];
        noPress = new boolean[2];
        noFortitude = new boolean[2];
        onlyPreventableBy = new String[2];
        noEquipmentPrevention = new boolean[2];
        onlyEquipmentPrevention = new boolean[2];
        strikeOrderSwapped = false;
        rechoose = -1;
        cardsPlayed = 0;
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
