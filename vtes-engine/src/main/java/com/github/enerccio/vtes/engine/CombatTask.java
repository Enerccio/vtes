package com.github.enerccio.vtes.engine;

import com.github.enerccio.vtes.cards.CardType;
import com.github.enerccio.vtes.cards.DisciplineLevel;
import com.github.enerccio.vtes.dsl.ir.Ir;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * A combat (Rulebook pp. 28-34). Each round: before range (cards so marked), determine range (maneuvers, alternating,
 * no two in a row by the same minion, p. 29), choose strikes (the acting minion first, p. 30), resolve them, damage
 * resolution (prevent, then mend, p. 31), press (alternating like maneuvers, p. 32). The acting minion always gets the
 * first opportunity (p. 29). If a combatant is no longer ready, the round and the combat end at once (p. 30).
 * <p>
 * Strike resolution order: combat-ends strikes first, before everything, and they end combat before other strikes
 * resolve (p. 33); then strikes with first strike, with their own damage resolution, so a minion sent to torpor or
 * burned by one does not strike (p. 34); then the rest, simultaneously. A dodge protects from the effects of the
 * opposing strike, but not from a combat-ends strike (p. 33), nor from "combat ends after this strike's resolution"
 * (Anesthetic Touch, LSJ 20011210-2). A strike is effective only at close range unless it is ranged, or a dodge or
 * combat-ends strike (p. 30), or it says "only usable at close range" ({@code range close}), which holds even for a
 * dodge. Steal blood moves counters before the mend step (p. 33). Aggravated damage cannot be mended and burns a
 * wounded vampire who cannot burn 1 blood per point (p. 32); allies treat it as normal damage.
 * <p>
 * Using a maneuver that comes with a strike (.44 Magnum) commits the minion to that strike as its initial strike of
 * the round; if it then cannot be used, the minion does not strike (pp. 29-30, FAQ p. 47).
 * <p>
 * Additional strikes (p. 31): after the first pair of strikes is resolved, the acting minion then the opposing one may
 * play cards that give additional strikes (alternating until both pass); then another choose strike and resolve strike
 * step, in which only the minions with additional strikes strike, at the same range, repeated as long as any are left.
 * One limited source of additional strikes per minion each round. A strike card is played as the strike is chosen,
 * with its "as played" window: a cancelled one is not used, and the minion chooses another strike (p. 16).
 * <p>
 * Ending: the combat ends (combat-ends strike, no press to continue, a combatant gone), its strike cards go to the
 * ash heap, then "after the combat ends" delayed triggers run (FBI Special Affairs Division). The "would end" window
 * (Telepathic Tracking's new round, Psyche!'s queued combat, which begins after this one ends). Not yet: retainers, the
 * paying_cost window for strike cards (docs/design.md, Combat).
 */
final class CombatTask extends Task {

    private enum State { BEFORE_RANGE, RANGE, BEFORE_STRIKES, CHOOSE, AFTER_STRIKES, STRIKE_DECLARED, COMBAT_ENDS, CHECK_COMBAT_ENDS, GROUP, STOLEN, STRIKE_DAMAGE,
        PREVENT, BURNING, MEND, TORPOR, ADDITIONAL, ROUND_ENDS, WOULD_END, PRESS, END, AFTER_END }

    /** This round's strikes have been resolved, so its end comes even if a minion left (Taste of Vitae after a torpor). */
    /** The round's end window (Taste of Vitae, Disarm) has been run: after the presses, or as the combat ended early. */
    private boolean roundEnded;
    /** Resolving damage dealt in the end-of-round window (Pulled Fangs), then back to that window. */
    /** The side whose strike resolves first, chosen by the acting Methuselah (-1: the usual order). */
    /** The Ghoul Retainers' weapons chosen for this round's initial strike resolution ("ghoul=desc;..."), null before asking. */
    private String ghoulChoices;
    private String ghoulAsked;
    private String ghoulChosen;
    private int pendingGhoul = -1;
    private int resolveFirst = -1;
    private boolean lateDamage;
    /** The damage being resolved was dealt before range (Weather Control): range comes after it. */
    private boolean preRange;
    /** The vampires wounded at this mend step, each still to go to torpor after the torpor_replacement window. */
    private List<Integer> wounded = List.of();

    private int first;
    private int second;
    /** The combat this task runs, once begun (its combatants may be swapped: Free Fight, Ohoyo Hopoksia). */
    private int combatId = -1;
    private State state = State.BEFORE_RANGE;
    private boolean started;
    /** Whose turn it is in an alternating step, and how many passed in a row. */
    private int turn;
    private int passes;
    private String strike0;
    private String strike1;
    /** Strike groups: 0 = the first strikers (if only one side has first strike), 1 = the rest. */
    private int group;
    private int preventSide;
    /** The strikes being chosen are additional strikes (p. 31): only minions with additional strikes left strike. */
    private boolean additionalPair;
    /** The opposing combatant's Methuselah has had the would-burn window for the minion now burning. */
    /** The window after a vampire burned in this combat (Draught of the Soul) is open: its burner is in g.burnedBy. */
    private boolean burnedWindow;
    private boolean opposingBurnWindow;
    /** A strike card chosen and in its "as played" window, waiting to be used or cancelled; null if none. */
    private String pendingStrike;
    /**
     * A strike card played in the maneuver step for its maneuver (Rulebook p. 29), in its "as played" window: the side,
     * then its strike ("card:id:mode:strike") and the ability's index; null if none.
     */
    private String pendingManeuver;
    /** The Methuselah who played the strike card waiting on its "as played" window (pendingStrike, pendingManeuver). */
    private int pendingSeat = -1;
    /** How many Methuselahs have been asked in the strike-declared window since the last card played there. */
    private int outOfTurn;
    /** The strike-declared window after the first strike only has been run this round (Rötschreck "before or after the
     *  opponent's strike is announced", LSJ 19990217). */
    private boolean firstDeclared;
    /** Where the strike-declared window goes on to. */
    private State afterDeclared = State.COMBAT_ENDS;
    /** The side whose strike was just chosen, offered aims "as this minion chooses a strike" (Target Vitals); -1. */
    private int aiming = -1;
    /** The aim taken from the library for the aiming minion (Mikael Birkholm), -1 for none. */
    private int libraryAim = -1;
    /** A combat was queued (Psyche!): it begins once this one has ended. */
    private boolean queuedNext;

    CombatTask(int first, int second) {
        this(first, second, false);
    }

    /** fromBlock: the combat resulting from the second minion's block (Sniper Rifle's "resulting combat"). */
    CombatTask(int first, int second, boolean fromBlock) {
        this.first = first;
        this.second = second;
        this.fromBlock = fromBlock;
    }

    private final boolean fromBlock;

    private int minion(int side) {
        return side == 0 ? first : second;
    }

    /** The side choosing at this turn of the choose-strike step: the other way round after Rapid Thought [CEL]. */
    private int chooser(Game g, int t) {
        return t < 2 && g.combat != null && g.combat.strikeOrderSwapped && !additionalPair ? 1 - t : t;
    }

    /** Nar-Sheptha read again at a new round: gone (burned), the acting minion is back (ANK 20211022). */
    private void reswap(Game g, CombatState c) {
        if (c.natural < 0) {
            return;
        }
        boolean want = Statics.has(g, "combat_acting_swapped", c.natural);
        if (want != (c.minions[0] != c.natural)) {
            c.swapSides();
            first = c.minions[0];
            second = c.minions[1];
            g.log(g.name(first) + " is the acting minion in this combat now");
        }
    }

    private String strike(int side) {
        return side == 0 ? strike0 : strike1;
    }

    @Override
    protected Step step(Game g) {
        if (started && g.combat != null && g.combat.id == combatId) {
            first = g.combat.minions[0];
            second = g.combat.minions[1];
        }
        if (!started) {
            started = true;
            g.combat = new CombatState(g.nextCombatId++, first, second);
            combatId = g.combat.id;
            g.handsDirty = true; // a hand size during combat (Raptor [ANI]) starts to apply
            if (fromBlock) {
                g.combat.blockedBy = second;
                g.combat.blockerCards = List.copyOf(g.card(second).attached);
            }
            g.combat.natural = first;
            if (Statics.has(g, "combat_acting_swapped", first)) {
                // "the opposing minion is considered the acting minion" (Nar-Sheptha): it is side 0 for the steps
                int t = first;
                first = second;
                second = t;
                g.combat.minions[0] = first;
                g.combat.minions[1] = second;
            }
            g.log("combat: " + g.name(first) + " and " + g.name(second));
            // "none of your minions enter combat until your next unlock phase" (withdrawing, Rulebook p. 38)
            for (int m : List.of(first, second)) {
                g.failWithdrawal(g.controller(m), g.name(m) + " enters combat");
            }
            g.combat.lastBlood = new int[]{g.card(first).counters, g.card(second).counters};
            g.raise("combat_begins", -1, -1, java.util.Map.of("combat", new Eval.CombatRef()));
            // optional maneuvers granted for the action's resulting combat; not carried to a later combat (LSJ 20010819-2)
            if (g.action != null) {
                int id = g.action.id;
                for (int[] pm : g.pendingManeuvers) {
                    int side = g.combat.side(pm[0]);
                    if (pm[2] == id && side >= 0) {
                        if (pm.length > 4) {
                            g.combat.optionalManeuvers[side] += pm[1]; // only to get to long range (Repulsion)
                            g.combat.longOnlyManeuvers[side] += pm[1];
                        } else if (pm.length > 3) {
                            g.combat.optionalPresses[side] += pm[1]; // an optional press (Fast Reaction [AUS])
                        } else {
                            g.combat.optionalManeuvers[side] += pm[1];
                        }
                    }
                }
                g.pendingManeuvers.removeIf(pm -> pm[2] == id);
            }
        }
        if (state == State.AFTER_END) {
            // the queued combat (Psyche! [CEL]), with the same minions, if both are still ready; still part of the action
            // (LSJ 20021213)
            if (queuedNext) {
                queuedNext = false;
                if (ready(g, first) && ready(g, second)) {
                    g.log("the queued combat begins");
                    g.push(new CombatTask(first, second));
                    return AGAIN;
                }
            }
            while (!g.combatsAfter.isEmpty()) {
                int[] pair = g.combatsAfter.remove(0);
                if (ready(g, pair[0]) && ready(g, pair[1])) {
                    g.push(new CombatTask(pair[0], pair[1]));
                    return AGAIN;
                }
            }
            return DONE;
        }
        CombatState c = g.combat;
        boolean over = c.ended || !ready(g, first) || !ready(g, second);
        if (over && !lateDamage && state == State.BEFORE_RANGE && !c.aborted && preRangePending(c)) {
            // the damage dealt before range still resolves when the combat is ended then (Weather Control and
            // Elysium: The Arboretum, LSJ 19971110)
            return resolvePreRange(g, c);
        }
        if (over && !lateDamage && !c.aborted && !roundEnded && (state == State.RANGE || state == State.BEFORE_STRIKES
                || state == State.CHOOSE || state == State.AFTER_STRIKES) && c.normal[0] + c.normal[1] + c.aggravated[0]
                + c.aggravated[1] > 0) {
            // damage an effect dealt after range, then ending combat ("takes damage equal to their strength, then combat
            // ends": Shame) is resolved at the round's end, prevention, mend and torpor, as Pulled Fangs' is
            c.damageAtRoundEnd = true;
        }
        if (over && !lateDamage && state != State.END && state != State.ROUND_ENDS && state != State.TORPOR
                && state != State.WOULD_END) {
            // a round that ends early still has its end: Taste of Vitae and Disarm "can be played if the round ends
            // prematurely" (RTR 20030519), the opponent burned too (LSJ 20031201-2); not after an abort (Rötschreck)
            if (!roundEnded && !c.aborted) {
                endRound(g);
            } else if (!roundEnded && c.aborted && c.abortReplaceable && ready(g, first) && ready(g, second)) {
                // an abort that a "combat would end" effect may still replace (Rötschreck, RTR 20020501): no round
                // end, the strikes dropped, but Telepathic Tracking or Psyche! may still follow
                roundEnded = true;
                for (int card : c.strikeCards) {
                    if (g.card(card).zone == Zone.SET_ASIDE) {
                        g.move(card, Zone.ASH_HEAP, g.card(card).owner);
                    }
                }
                c.strikeCards = new ArrayList<>();
                beginAlternating(State.WOULD_END);
            } else {
                state = State.END;
            }
        }
        switch (state) {
            case BEFORE_RANGE -> {
                if (c.eachRoundGranted != c.round) {
                    // "this vampire gets 1 optional press each round, only usable to end combat" (Fear of the Void Below)
                    c.eachRoundGranted = c.round;
                    for (Statics.Effect e : Statics.of(g, "optional_press_each_round")) {
                        int side = c.side(e.minion());
                        if (side >= 0) {
                            c.optionalPresses[side]++;
                            if (e.amount() > 0) {
                                c.optionalEndOnly[side]++;
                            }
                        }
                    }
                }
                if (c.round > 1 && c.nextRange >= 0) {
                    // "you may set the range for the next round" (Target Head)
                    if (!c.rangeSet) {
                        c.longRange = c.nextRange == 1;
                        c.rangeSet = true;
                        g.log("the round is at " + (c.longRange ? "long" : "close") + " range");
                    }
                    c.nextRange = -1;
                }
                if (c.round == 1 && g.presetRange >= 0) {
                    // a range set for the first round before the combat began (Squirrel Balance, Asanbonsam Ghoul),
                    // ahead of the each-round setters (PIB 20120214)
                    if (!c.rangeSet) {
                        c.longRange = g.presetRange == 1;
                        c.rangeSet = true;
                        g.log("the round is at " + (c.longRange ? "long" : "close") + " range");
                    }
                    g.presetRange = -1;
                }
                if (!c.rangeSet && c.rangeChosen != c.round) {
                    // "this blocking vampire sets the range for the first round" (Internal Recursion [tem]): a range
                    // fixed before combat, so before the each-round setters (G00127, PIB 20120214)
                    for (int side = 0; side < 2; side++) {
                        if (Statics.has(g, "sets_range", minion(side))) {
                            c.rangeChosen = c.round;
                            return ask(new Question(g.controller(minion(side)), "combat.set_range",
                                    g.name(minion(side)) + " sets the range", List.of(
                                    Question.Option.of("range:close", "close range"),
                                    Question.Option.of("range:long", "long range")), false));
                        }
                    }
                }
                // "each round is at long range (skip the determine range step for each round)" (Neutral Guard [obe]),
                // after the range fixed before combat, the first setter winning: it has priority over Immortal Grapple's
                // next round at close range (PIB 20120214, G00127)
                if (!c.rangeSet && (Statics.has(g, "close_range_each_round", first)
                        || Statics.has(g, "close_range_each_round", second))) {
                    // "the range of each round of the resulting combat is automatically close" (Storm Sewers)
                    c.longRange = false;
                    c.rangeSet = true;
                    g.log("the round is at close range");
                }
                if (!c.rangeSet && (Statics.has(g, "long_range_each_round", first)
                        || Statics.has(g, "long_range_each_round", second))) {
                    c.longRange = true;
                    c.rangeSet = true;
                    g.log("the round is at long range");
                }
                if (c.closeNextRound == c.round && !c.rangeSet) {
                    // "if another round of combat occurs, that round is at close range" (Immortal Grapple [POT])
                    c.longRange = false;
                    c.rangeSet = true;
                    c.closeNextRound = -1;
                }
                c.step = "before_range";
                // "both combatants take 1 unpreventable environmental damage before range is determined each round"
                // (Weather Control, RTR 19970630): it waits while both minions play their pre-range effects, then is
                // prevented and mended with any other damage dealt before range (ANK 20170930)
                for (Statics.Effect e : Statics.of(g, "damage_before_range")) {
                    if (e.minion() >= 0 && (e.minion() != first && e.minion() != second
                            || "after_first".equals(e.except()) && c.round == 1)) {
                        continue;
                    }
                    if (!c.roundDamageDone.contains(e.source()) && ready(g, first) && ready(g, second)) {
                        c.roundDamageDone.add(e.source());
                        int amount = e.amount() + ("increasing".equals(e.by()) ? c.round - 1 : 0);
                        if (e.minion() >= 0) {
                            // "minions in combat with Petaniqua take 2 damage before range is determined": not unpreventable
                            int side = e.minion() == first ? 1 : 0;
                            g.log(g.name(minion(side)) + " takes " + amount + " damage (" + g.name(e.source()) + ")");
                            c.normal[side] += amount;
                            c.environmental[side] += amount;
                            continue;
                        }
                        for (int side = 0; side < 2; side++) {
                            g.log(g.name(minion(side)) + " takes " + amount + " unpreventable environmental damage (" + g.name(e.source()) + ")");
                            c.normal[side] += amount;
                            c.environmental[side] += amount;
                            c.unpreventable[side] += amount;
                        }
                        // "and each retainer on them"
                        for (int m : List.of(first, second)) {
                            for (int r : g.card(m).attached()) {
                                if (CardRegistry.is(g.program(r), com.github.enerccio.vtes.cards.CardType.RETAINER)) {
                                    Prims.damageRetainer(g, r, amount, false, -1);
                                }
                            }
                        }
                    }
                }
                Step s = alternate(g, c, "combat.before_range");
                if (s != null) {
                    return s;
                }
                if (preRangePending(c)) {
                    return resolvePreRange(g, c);
                }
                if (!ready(g, first) || !ready(g, second)) {
                    return AGAIN; // an ability's damage ended the combat (The Spawning Pool)
                }
                beginAlternating(State.RANGE);
                c.step = "maneuver";
                return AGAIN;
            }
            case RANGE -> {
                c.step = "maneuver";
                if (pendingManeuver != null) {
                    maneuverCardPlayed(g, c);
                    return AGAIN;
                }
                Step s = c.rangeSet ? null : alternate(g, c, "combat.maneuver");
                if (s != null) {
                    return s;
                }
                g.log("range: " + (c.longRange ? "long" : "close"));
                // the step after range is determined, before strikes are chosen (Vampiric Disease, ANK 20210422)
                g.raise("range_determined", -1, -1, java.util.Map.of("combat", new Eval.CombatRef()));
                beginAlternating(State.BEFORE_STRIKES);
                return AGAIN;
            }
            case BEFORE_STRIKES -> {
                // after range, before strikes are chosen (Immortal Grapple)
                c.step = "before_strikes";
                Step s = alternate(g, c, "combat.before_strikes");
                if (s != null) {
                    return s;
                }
                state = State.CHOOSE;
                turn = 0;
                strike0 = null;
                strike1 = null;
                firstDeclared = false;
                c.step = "strike";
                return AGAIN;
            }
            case CHOOSE -> {
                if (pendingStrike != null) {
                    chosen(g, c);
                    return AGAIN; // its replacement first
                }
                if (aiming >= 0) {
                    // "only usable as this minion chooses a strike": an aim on the strike just chosen (Target Vitals)
                    libraryAim(g, aiming);
                    c.step = "strike_chosen";
                    List<Question.Option> aims = new ArrayList<>(CardPlays.options(g, plays(g, aiming, "strike_chosen")));
                    c.step = "strike";
                    if (!aims.isEmpty() && ready(g, minion(aiming))) {
                        aims.add(Question.Option.pass("no aim"));
                        c.step = "strike_chosen";
                        return ask(new Question(g.controller(minion(aiming)), "combat.strike_chosen",
                                g.name(minion(aiming)) + " chooses a strike", aims, false));
                    }
                    returnLibraryAim(g);
                    aiming = -1;
                }
                while (turn < 2) {
                    if (turn == 1 && strike(chooser(g, 0)) != null && !firstDeclared) {
                        // the first strike is declared: out-of-turn cards may come before the second (LSJ 19990217)
                        firstDeclared = true;
                        c.declared = chooser(g, 0) == 0 ? new String[]{strike0, null} : new String[]{null, strike1};
                        afterDeclared = State.CHOOSE;
                        state = State.STRIKE_DECLARED;
                        outOfTurn = 0;
                        return AGAIN;
                    }
                    if (additionalPair && c.additional[turn] <= 0) {
                        turn++; // no additional strike for this minion
                        continue;
                    }
                    int sd = chooser(g, turn);
                    List<Question.Option> options = strikeOptions(g, c, sd);
                    if (!additionalPair && !rechoosing && !options.isEmpty() && c.committed[sd] == null) {
                        c.step = "choosing_strike";
                        List<Question.Option> cards = CardPlays.options(g, plays(g, sd, "choosing_strike"));
                        c.step = "strike";
                        if (!cards.isEmpty()) {
                            options = new ArrayList<>(options);
                            options.addAll(0, cards);
                            return ask(new Question(g.controller(minion(sd)), "combat.strike",
                                    g.name(minion(sd)) + ": choose a strike", options, false));
                        }
                    }
                    if (options.size() == 1 && options.getFirst().pass()) {
                        answer(g, new Question(g.controller(minion(sd)), "combat.strike", "", options, false), options.getFirst());
                        return AGAIN; // an aim may come "as this minion chooses a strike"
                    }
                    if (!options.isEmpty()) {
                        return ask(new Question(g.controller(minion(sd)), "combat.strike",
                                g.name(minion(sd)) + ": choose a strike", options, false));
                    }
                    g.log(g.name(minion(sd)) + " has no strike");
                    if (additionalPair) {
                        // an additional strike the minion can't use is spent all the same (Wind Dance [THA]'s dodge
                        // with no dodge to make), or the round would come back to it forever (found by the fuzzer)
                        c.additional[sd] = 0;
                    }
                    turn = rechoosing ? 2 : turn + 1;
                }
                rechoosing = false;
                c.strikeOrderSwapped = false;
                c.declared = new String[]{strike0, strike1};
                for (int side = 0; side < 2; side++) {
                    int w = strikeWeapon(g, c, side);
                    if (w >= 0) {
                        c.weaponUses.add(w); // a use of the gun in this combat (Glaser Rounds)
                    }
                }
                beginAlternating(State.AFTER_STRIKES);
                return AGAIN;
            }
            case AFTER_STRIKES -> {
                if (c.rechoose >= 0) {
                    // "cancel this acting vampire's strike and choose a new one" (Primal Instincts [AUS])
                    int side = c.rechoose;
                    c.rechoose = -1;
                    g.log(g.name(minion(side)) + "'s strike is cancelled: a new one is chosen");
                    if (side == 0) {
                        strike0 = null;
                    } else {
                        strike1 = null;
                    }
                    turn = side;
                    rechoosing = true;
                    c.step = "strike";
                    state = State.CHOOSE;
                    return AGAIN;
                }
                // after both strikes are chosen, before they resolve: the combat cards that name no step still may
                // be played (Claws of the Dead [pro], RTR 19960112), the acting minion first
                c.step = "after_strikes";
                // the strikes are declared: cards played here read them (ammo on a gun's strike: Manstopper Rounds)
                c.declared = new String[]{strike0, strike1};
                Step s = alternate(g, c, "combat.after_strikes");
                if (s != null) {
                    return s;
                }
                c.step = "strike";
                c.declared = new String[]{strike0, strike1};
                afterDeclared = State.COMBAT_ENDS;
                state = State.STRIKE_DECLARED;
                outOfTurn = 0;
                return AGAIN;
            }
            case STRIKE_DECLARED -> {
                // "after declaration of a strike, before resolution" (Rötschreck, LSJ 19990217): out-of-turn master cards,
                // any Methuselah but the turn player, clockwise from the turn player; a card played gives the impulse
                // back to the start (p. 8)
                int n = g.players.size();
                while (outOfTurn < n) {
                    int seat = g.around(g.turnPlayer, 1 + outOfTurn);
                    outOfTurn++;
                    if (g.player(seat).ousted || seat == g.turnPlayer) {
                        continue;
                    }
                    List<Question.Option> options = new ArrayList<>(CardPlays.options(g,
                            CardPlays.legal(g, seat, CardPlays.Window.STRIKE_DECLARED)));
                    if (!options.isEmpty()) {
                        options.add(Question.Option.pass("pass"));
                        return ask(new Question(seat, "combat.strike_declared", "strikes declared", options, false));
                    }
                }
                state = afterDeclared;
                return AGAIN;
            }
            case COMBAT_ENDS -> {
                // two strikes that would each begin a combat (both combatants' Blissful Agony [VAL]): only one can, and
                // the acting Methuselah decides which resolves first (PIB 20120225, LSJ 20011215)
                if (resolveFirst < 0 && startsCombat(g, 0) && startsCombat(g, 1)) {
                    return ask(new Question(g.controller(minion(0)), "combat.resolve_order", "which strike resolves first?",
                            List.of(Question.Option.of("first:0", g.name(minion(0)) + "'s strike first"),
                                    Question.Option.of("first:1", g.name(minion(1)) + "'s strike first")), false));
                }
                // combat-ends strikes resolve before all others (p. 33), the acting minion's first (pushed last)
                state = State.CHECK_COMBAT_ENDS;
                int[] order = resolveFirst == 1 ? new int[]{0, 1} : new int[]{1, 0};
                resolveFirst = -1;
                for (int side : order) {
                    String s = strike(side);
                    if (s != null && !s.equals("hand") && combatEnds(strikeOf(g, s).play().effect())) {
                        if (Statics.has(g, "cannot_use_combat_ends", minion(side))) {
                            // declared before the minion was barred from it (Dog Pack put on after a Majesty, ANK
                            // 20190412): the strike has no effect
                            g.log(g.name(minion(side)) + "'s strike has no effect");
                            continue;
                        }
                        EffectTask t = strikeTask(g, side, s);
                        if (dodges(g, strike(1 - side)) && !strikeTagged(g, s, "undodgeable")
                                && !undodgeable(g, side) || mirrorTails(g, g.combat, minion(1 - side))) {
                            // a dodge doesn't stop combat from ending (p. 33), but the strike's other effects are
                            // dodged: Catatonic Fear [PRE]'s damage after combat (LSJ 19980526)
                            Ir.Effect end = Prims.invokes(strikeOf(g, s).play().effect(), "end_combat").getFirst();
                            // a weapon "burned after use" still burns (Flash Grenade, RTR 20041202, LSJ 20060808)
                            List<Ir.Effect> steps = new ArrayList<>(List.of(end));
                            Prims.invokes(strikeOf(g, s).play().effect(), "burn").stream()
                                    .filter(i -> i.args().getFirst() instanceof Ir.Var v && v.name().equals("self"))
                                    .forEach(steps::add);
                            t = strikeTask(g, side, s, new Ir.Seq(steps));
                        }
                        g.push(t);
                    }
                }
                return AGAIN;
            }
            case CHECK_COMBAT_ENDS -> {
                boolean firstStrike0 = firstStrike(g, 0);
                boolean firstStrike1 = firstStrike(g, 1);
                group = firstStrike0 == firstStrike1 ? 1 : 0;
                state = State.GROUP;
                return AGAIN;
            }
            case GROUP -> {
                // a Ghoul Retainer may use a weapon of its employer's not used by it this round instead of its 1 damage
                // (LSJ 20080210): its employer's controller chooses before the initial strike resolution
                if (group == 1 && ghoulChoices == null) {
                    Question q = ghoulQuestion(g);
                    if (q != null) {
                        return ask(q);
                    }
                    ghoulChoices = "";
                }
                c.resolvingStrikes = true;
                c.normal = new int[2];
                c.aggravated = new int[2];
                c.fromStrike = new boolean[2];
                c.neverAggravated = new boolean[2];
                c.weapon = new int[]{-1, -1};
                c.stolen = new int[2];
                c.struckWith = new ArrayList<>();
                c.beforePrevention = null;
                state = State.STOLEN;
                preventSide = 0;
                // the strikes resolve together; the effects are pushed so the acting minion's runs first, unless the
                // other's makes weapon strikes inflict no damage this round (Soul Burn): that one first, so it reaches
                // the weapon strike resolving with it
                int last = nullifiesWeapons(g, 1) && !nullifiesWeapons(g, 0) ? 1 : 0;
                for (int side : new int[]{1 - last, last}) {
                    if (inGroup(g, side) && weaponGone(g, side)) {
                        // "striking with a weapon that is stolen or destroyed with first strike ... loses their strike
                        // altogether" (Rulebook p. 34)
                        g.log(g.name(minion(side)) + " loses the strike: the weapon is gone");
                    } else if (inGroup(g, side)) {
                        resolveStrike(g, c, side);
                    }
                }
                // "this minion takes 1 unpreventable damage when he or she strikes in combat" (Putrefaction [THN]):
                // resolved at once, as other unpreventable damage in combat (RTR 19970630)
                for (int side = 0; side < 2; side++) {
                    int m = minion(side);
                    int n = Statics.minionTotal(g, "damage_on_strike", m);
                    if (n > 0 && inGroup(g, side) && strike(side) != null && ready(g, m)) {
                        g.log(g.name(m) + " takes " + n + " unpreventable damage for striking");
                        g.damage(m, n, 0);
                    }
                }
                if (group == 1) {
                    // the Ghoul Retainer's weapon: used as if making the strike, its side effects on its bearer, the
                    // employer (LSJ 20080210, TOM 19951114); not a strike
                    String chosen = ghoulChoices == null ? "" : ghoulChoices;
                    ghoulChoices = null;
                    java.util.Set<Integer> usedWeapon = new java.util.HashSet<>();
                    for (String part : chosen.split(";")) {
                        if (part.isEmpty()) {
                            continue;
                        }
                        String[] f = part.split("=");
                        int ghoul = Integer.parseInt(f[0]);
                        String desc = f[1];
                        if (desc.startsWith("burn:")) {
                            // Duma Rafiki: a weapon of the opposing minion burned instead of its 1 damage
                            int w = Integer.parseInt(desc.substring(5));
                            usedWeapon.add(ghoul);
                            if (Game.inPlay(g.card(w).zone)) {
                                g.log(g.name(ghoul) + " burns " + g.name(w));
                                g.burn(w);
                            }
                            continue;
                        }
                        int employer = g.card(ghoul).host;
                        int side = c.side(employer);
                        if (side >= 0 && ready(g, employer) && Game.inPlay(g.card(sourceCard(desc)).zone)) {
                            usedWeapon.add(ghoul);
                            g.log(g.name(ghoul) + " uses " + g.name(sourceCard(desc)));
                            g.push(strikeTask(g, side, desc, strikeOf(g, desc).play().effect(), false, true));
                        }
                    }
                    // "takes 1 damage at strike resolution": environmental, at the normal strike resolution, even
                    // against a dodge (Thoughts Betrayed [dom], RTR 19970630)
                    for (Statics.Effect e : Statics.of(g, "damage_at_strike_resolution")) {
                        int side = c.side(e.minion());
                        if (usedWeapon.contains(e.source())) {
                            continue;
                        }
                        if (side >= 0 && ready(g, e.minion()) && (e.except() == null || !c.longRange)) {
                            // "inflicts +1 damage" on a damage-dealing retainer (Tainted Spring): the same damage, more
                            // Dam the Heart's River: environmental damage on the opposing minion too (ANK 20181128)
                            int amount = e.amount() + Prims.damageTakenBonus(g, e.minion());
                            for (Statics.Effect r : Statics.of(g, "retainer_damage")) {
                                if (e.source() >= 0 && r.minion() == e.source()) {
                                    amount += r.amount();
                                }
                            }
                            c.normal[side] += amount;
                            c.environmental[side] += amount;
                            g.log(g.name(e.minion()) + " takes " + amount + " damage at strike resolution");
                        }
                    }
                    // "this minion may make a hand ... strike on the opposing minion during normal strike resolution (as
                    // if at close range). Dodge will avoid this strike" (Winged Second): a hand strike of its strength
                    for (Statics.Effect e : Statics.of(g, "extra_striker")) {
                        int fs = c.side(e.target());
                        if (fs >= 0 && ready(g, e.target()) && Game.inPlay(g.card(e.minion()).zone) && !dodges(g, strike(fs))) {
                            int n = g.strength(e.minion());
                            c.normal[fs] += n;
                            c.fromStrike[fs] = true;
                            g.log(g.name(e.minion()) + " strikes " + g.name(e.target()) + " for " + n);
                        }
                    }
                    // "the opposing minion's controller discards 1 card at random each round during normal strike
                    // resolution" (Fear of the Void Below [DAI])
                    for (Statics.Effect e : Statics.of(g, "random_discard_each_round")) {
                        if (c.side(e.minion()) >= 0 && ready(g, e.minion())) {
                            int seat = g.controller(e.minion());
                            List<Integer> hand = new ArrayList<>(g.player(seat).zone(Zone.HAND));
                            if (!hand.isEmpty()) {
                                int card = hand.get(g.rng.nextInt(hand.size()));
                                g.log(g.seatName(seat) + " discards " + g.name(card) + " at random");
                                g.move(card, Zone.ASH_HEAP, g.card(card).owner);
                                g.replace(seat, card, -1, null, new java.util.HashMap<>());
                            }
                        }
                    }
                    // "move 1 blood or life from the opposing minion to this card even at long range each round ...
                    // during normal strike resolution" (Darkness Within): before the mend (LSJ 20051123), moved with the
                    // steals below
                    drainPending = !Statics.of(g, "drain_at_strike_resolution").isEmpty();
                }
                return AGAIN;
            }
            case STOLEN -> {
                c.resolvingStrikes = false;
                // Darkness Within's drain is ordered against the strikes' steals by the acting minion's controller
                // (LSJ 20020301), asked only when the order matters: the drained minion can't give both
                if (drainPending && drainOrder == 0) {
                    boolean conflict = false;
                    for (Statics.Effect e : Statics.of(g, "drain_at_strike_resolution")) {
                        int side = c.side(e.minion());
                        if (side >= 0 && c.stolen[side] < 0 && g.card(e.minion()).counters < e.amount() - c.stolen[side]) {
                            conflict = true;
                        }
                    }
                    if (conflict) {
                        return ask(new Question(g.controller(minion(0)), "combat.drain_order", "order the drain and the steal",
                                List.of(Question.Option.of("drain:first", "Darkness Within's drain first"),
                                        Question.Option.of("drain:after", "the steal first")), false));
                    }
                }
                if (drainPending && drainOrder != 2) {
                    drain(g, c);
                }
                // an aim: "if any damage from this strike is successfully inflicted ..., they take +2 damage from this
                // strike" (Target Vitals): added to the strike's damage as it resolves, before prevention (Design,
                // Damage pipeline: per-strike bonuses come before prevention)
                for (int side = 0; side < 2; side++) {
                    if (c.aim[side] > 0 && c.fromStrike[1 - side] && c.normal[1 - side] + c.aggravated[1 - side] > 0
                            && inGroup(g, side)) {
                        if (c.aggravated[1 - side] > 0) {
                            c.aggravated[1 - side] += c.aim[side];
                        } else {
                            c.normal[1 - side] += c.aim[side];
                        }
                        g.log(g.name(minion(side)) + "'s aim: +" + c.aim[side] + " damage");
                    }
                }
                // the strikes' steals move their counters together, before damage resolution (p. 33)
                int[] stolen = c.stolen;
                c.stolen = null;
                for (int side = 0; side < 2; side++) {
                    int m = minion(side);
                    if (stolen[side] > 0) {
                        g.gainBlood(m, stolen[side]);
                    } else if (stolen[side] < 0) {
                        g.card(m).counters += stolen[side];
                        if (!g.isVampire(m) && g.card(m).counters <= 0 && g.card(m).zone == Zone.READY) {
                            g.burnAtNoLife(m);
                        }
                    }
                }
                if (drainPending) {
                    drain(g, c);
                }
                drainOrder = 0;
                // "as damage from a hand or melee weapon strike is resolved" (Twisting the Knife)
                beginAlternating(State.STRIKE_DAMAGE);
                return AGAIN;
            }
            case STRIKE_DAMAGE -> {
                c.step = "strike_damage";
                Step s = alternate(g, c, "combat.strike_damage");
                if (s != null) {
                    return s;
                }
                c.step = "strike";
                acid = false;
                state = State.PREVENT;
                if (!lateDamage) {
                    // "if the opposing minion inflicts damage with a hand strike this round (even if the damage is
                    // prevented), he or she takes an equal amount of damage during strike resolution as well" (King of
                    // the Mountain [FOR]): environmental (RTR 19970630), prevented as any other damage of this resolution
                    for (int side = 0; side < 2; side++) {
                        int dealt = c.fromStrike[side] ? Math.max(0, c.normal[side] + c.aggravated[side] - c.environmental[side]) : 0;
                        if (dealt > 0 && handStrike(g, c, 1 - side) && Statics.has(g, "reflect_hand_damage", minion(side))) {
                            c.normal[1 - side] += dealt;
                            c.environmental[1 - side] += dealt;
                            g.log(g.name(minion(1 - side)) + " takes " + dealt + " damage back (" + g.name(minion(side)) + ")");
                        }
                    }
                    c.forPrevented = new int[2];
                    c.otherPrevented = new int[2];
                    c.mendCredit = new int[2];
                    for (int side = 0; side < 2; side++) {
                        c.dealtBefore[side] = c.fromStrike[side]
                                ? Math.max(0, c.normal[side] + c.aggravated[side] - c.environmental[side]) : 0;
                        c.roundDealtTo[side] += Math.max(0, c.normal[side] + c.aggravated[side] - c.environmental[side]);
                        c.roundAggTo[side] += c.aggravated[side];
                        if (c.dealtBefore[side] > 0) {
                            // "if the opposing minion inflicts any damage on this minion at long range (even if it is
                            // prevented)" (Improvised Flamethrower): before prevention
                            g.raise("damage_dealt", -1, minion(side), Map.of("minion", new Eval.CardRef(minion(side)),
                                    "amount", c.dealtBefore[side], "long_range", c.longRange, "aggravated", c.aggravated[side] > 0,
                                    "combat", new Eval.CombatRef()));
                        }
                    }
                }
                return AGAIN;
            }
            case PREVENT -> {
                c.step = "damage_prevention";
                if (c.beforePrevention == null && c.fromStrike != null) {
                    c.beforePrevention = new int[2];
                    for (int side = 0; side < 2; side++) {
                        if (c.fromStrike[side] && handOrMelee(g, c.declared[1 - side])) {
                            c.beforePrevention[side] = Math.max(0, c.normal[side] + c.aggravated[side] - c.environmental[side]);
                        }
                    }
                }
                while (preventSide < 2) {
                    int m = minion(preventSide);
                    if (c.normal[preventSide] + c.aggravated[preventSide] - c.unpreventable[preventSide] > 0 && ready(g, m)) {
                        c.preventing = preventSide;
                        int seat = g.controller(m);
                        List<Abilities.Use> uses = Abilities.legal(g, seat, Abilities.Window.PREVENT);
                        if (c.onlyEquipmentPrevention[preventSide]) {
                            // "cannot be prevented except by equipment" (Strike at the True Flesh)
                            uses = uses.stream().filter(u -> CardRegistry.is(g.program(u.card()), CardType.EQUIPMENT)).toList();
                        }
                        if (c.noEquipmentPrevention[preventSide]) {
                            // "cannot be prevented by equipment" (Personal Scourge)
                            uses = uses.stream().filter(u -> !CardRegistry.is(g.program(u.card()), CardType.EQUIPMENT)).toList();
                        }
                        if (c.noFortitude[preventSide]) {
                            // nor by a card in play that requires Fortitude (Ablative Skin, LSJ 19990216)
                            uses = uses.stream().filter(u -> g.program(u.card()).traits().crypt() || !requiresFortitude(g.program(u.card()),
                                    Math.min(g.card(u.card()).mode, Math.max(0, g.program(u.card()).modes().size() - 1)))).toList();
                        }
                        String only = c.onlyPreventableBy[preventSide];
                        if (only != null) {
                            uses = uses.stream().filter(u -> !g.program(u.card()).traits().crypt() && requiresAny(g.program(u.card()),
                                    Math.min(g.card(u.card()).mode, Math.max(0, g.program(u.card()).modes().size() - 1)), only)).toList();
                        }
                        List<Question.Option> options = new ArrayList<>(Abilities.options(g, uses));
                        List<CardPlays.Play> prevent = plays(g, preventSide, "damage_prevention");
                        if (only != null) {
                            prevent = prevent.stream().filter(pl -> requiresAny(g.program(pl.card()), pl.mode(), only)).toList();
                        }
                        if (c.onlyEquipmentPrevention[preventSide]) {
                            prevent = List.of();
                        }
                        if (c.noFortitude[preventSide]) {
                            // "this damage cannot be prevented by cards requiring Fortitude" (Soul Burn)
                            prevent = prevent.stream().filter(pl -> !requiresFortitude(g.program(pl.card()), pl.mode())).toList();
                        }
                        options.addAll(CardPlays.options(g, prevent));
                        if (!options.isEmpty()) {
                            options.add(Question.Option.pass("take the damage"));
                            return ask(new Question(seat, "combat.prevent", g.name(m) + " takes "
                                    + (c.normal[preventSide] + c.aggravated[preventSide]) + " damage", options, false));
                        }
                    }
                    preventSide++;
                }
                c.preventing = -1;
                if (!acid && !lateDamage) {
                    // Blood of Acid: the damage the strikes inflict on its vampire, after their prevention, on the
                    // opposing minion too, with a prevention of its own, then all of it applied at once (ANK 20170427)
                    acid = true;
                    int[] reflected = new int[2];
                    boolean[] agg = new boolean[2];
                    String[] from = new String[2];
                    for (Statics.Effect e : Statics.of(g, "reflect_damage")) {
                        if (c.side(e.minion()) >= 0) {
                            from[1 - c.side(e.minion())] = e.source() >= 0 ? g.name(e.source()) : "reflected";
                        }
                        int side = c.side(e.minion());
                        if (side >= 0 && "inflict".equals(e.value())) {
                            // Inflict: what the hand or melee weapon strike inflicted, even if prevented
                            if (c.beforePrevention != null && c.beforePrevention[side] > 0) {
                                reflected[1 - side] += c.beforePrevention[side];
                            }
                        } else if (side >= 0 && c.fromStrike[side]) {
                            reflected[1 - side] = Math.max(0, c.normal[side] + c.aggravated[side] - c.environmental[side]);
                            agg[1 - side] = e.amount() > 0;
                        }
                    }
                    if (reflected[0] + reflected[1] > 0) {
                        held = new int[][]{c.normal.clone(), c.aggravated.clone(), c.environmental.clone()};
                        c.normal = new int[2];
                        c.aggravated = new int[2];
                        c.environmental = new int[2];
                        for (int side = 0; side < 2; side++) {
                            if (agg[side]) {
                                c.aggravated[side] = reflected[side];
                            } else {
                                c.normal[side] = reflected[side];
                            }
                            c.environmental[side] = reflected[side];
                            if (reflected[side] > 0) {
                                g.log(g.name(minion(side)) + " takes " + reflected[side] + " damage from " + from[side]);
                            }
                        }
                        preventSide = 0;
                        return AGAIN;
                    }
                }
                if (held != null) {
                    for (int side = 0; side < 2; side++) {
                        c.normal[side] += held[0][side];
                        c.aggravated[side] += held[1][side];
                        c.environmental[side] += held[2][side];
                    }
                    held = null;
                }
                state = State.MEND;
                return AGAIN;
            }
            case MEND -> {
                for (int side = 0; side < 2; side++) {
                    if (c.aim[side] > 0 && c.normal[1 - side] + c.aggravated[1 - side] > 0) {
                        c.noPress[1 - side] = true; // "and they cannot press this round"
                    }
                }
                List<Integer> w = new ArrayList<>();
                c.deferBurns = new ArrayList<>();
                for (int side = 0; side < 2; side++) {
                    int m = minion(side);
                    int before = g.card(m).counters;
                    boolean wasReady = ready(g, m);
                    capRound(g, c, side, m);
                    // environmental damage is inflicted by no minion (Disarm doesn't count it, LSJ 20010812)
                    int byStrike = Math.max(0, c.normal[side] + c.aggravated[side] - c.environmental[side]);
                    c.inflicted[1 - side] += byStrike;
                    if (byStrike > 0) {
                        c.inflictedBy.merge(minion(1 - side), byStrike, Integer::sum);
                    }
                    if (byStrike > 0 && handStrike(g, c, 1 - side)) {
                        c.handInflicted[1 - side] += byStrike;
                    }
                    int dealt = c.normal[side] + c.aggravated[side];
                    // "if all of the damage done by this strike is prevented by cards that require Fortitude, burn this
                    // weapon after strike resolution" (Poker)
                    int foe = c.weapon[side]; // the weapon whose damage this side took
                    if (foe >= 0 && g.program(foe).tags().contains("fortitude_burns") && c.dealtBefore[side] > 0 && byStrike == 0
                            && c.forPrevented[side] > 0 && c.otherPrevented[side] == 0 && g.inPlayNow(foe)) {
                        g.log(g.name(foe) + "'s damage was all prevented by Fortitude: it is burned");
                        g.burn(foe);
                    } else if (foe >= 0 && g.program(foe).tags().contains("burns_if_prevented")
                            && c.forPrevented[side] + c.otherPrevented[side] > 0 && g.inPlayNow(foe)) {
                        // "burn this weapon if any damage from it is prevented" (Dagger); not when out of play (LSJ 20100211-2)
                        g.log("damage from " + g.name(foe) + " was prevented: it is burned");
                        g.burn(foe);
                    }
                    c.roundTaken[side] += dealt;
                    if (dealt > 0) {
                        // "whenever damage is successfully inflicted on this vampire" (Masochism)
                        g.raise("damage_inflicted", -1, m, Map.of("minion", new Eval.CardRef(m), "amount", dealt,
                                "combat", new Eval.CombatRef()));
                        // an effect's own "if any damage from this strike is successfully inflicted" (Target Head)
                        Map<String, Object> hit = Map.of("minion", new Eval.CardRef(m), "amount", dealt,
                                "combat", new Eval.CombatRef());
                        for (Game.Trigger t : g.due("damage_inflicted")) {
                            Map<String, Object> te = new java.util.HashMap<>(t.env());
                            te.putAll(hit);
                            if (t.condition() == null || Eval.bool(g, t.condition(), te)) {
                                g.triggers.remove(t);
                                g.run(t, hit);
                            }
                        }
                    }
                    int byWeapon = Math.max(0, dealt - c.environmental[side]);
                    int taken = dealt > 0 ? c.damageTaken.merge(m, dealt, Integer::sum) : c.damageTaken.getOrDefault(m, 0);
                    int burnOver = Statics.minionTotal(g, "burned_over_combat_damage", m);
                    // "takes 4 or more damage this combat" counts from the damage resolution after the card was played
                    // (Kraken's Kiss, LSJ 20010610)
                    int torporOver = Statics.minionTotal(g, "torpor_over_combat_damage", m);
                    if (torporOver > 0) {
                        c.torporBase.putIfAbsent(m, taken - dealt);
                    }
                    if (dealt > 0 && burnOver > 0 && taken > burnOver && Game.inPlay(g.card(m).zone)) {
                        // "burned (without going into torpor) if he takes more than 3 damage during a single combat"
                        g.log(g.name(m) + " has taken " + taken + " damage this combat and is burned");
                        burnedInCombat(g, m);
                    } else if (mendDoubled(g, c, side, m, c.weapon[side])) {
                        w.add(m);
                    } else if (dealt > 0 && g.isVampire(m) && g.card(m).zone == Zone.READY
                            && torporOver > 0 && taken - c.torporBase.getOrDefault(m, 0) > torporOver) {
                        // "if this striking minion takes 4 or more damage this combat, they go to torpor" (Kraken's Kiss)
                        g.log(g.name(m) + " has taken " + (taken - c.torporBase.getOrDefault(m, 0))
                                + " damage this combat since the card was played");
                        w.add(m);
                    }
                    // "if more than 1 damage is inflicted on an opposing vampire by this weapon in a given combat"
                    // (Wooden Stake): counted after prevention, per weapon and combat
                    if (c.weapon[side] >= 0 && byWeapon > 0) {
                        int weapon = c.weapon[side];
                        c.weaponDamage.merge(weapon, byWeapon, Integer::sum);
                        g.raise("weapon_inflicted", -1, weapon, Map.of("weapon", new Eval.CardRef(weapon),
                                "victim", new Eval.CardRef(m), "combat", new Eval.CombatRef()));
                    }
                    if (wasReady && g.card(m).zone == Zone.READY || g.card(m).zone == Zone.ASH_HEAP) {
                        c.bloodLost[side] += Math.max(0, before - Math.max(0, g.card(m).counters));
                        if (g.action != null) {
                            g.action.bloodLostTo.merge(m, Math.max(0, before - Math.max(0, g.card(m).counters)), Integer::sum);
                        }
                    }
                    // "if any damage is successfully inflicted from this vampire's hand strikes this round, send the
                    // opposing vampire to torpor or burn the opposing ally" (Basilisk's Touch), [MYT] burning 1 blood first
                    int striker = minion(1 - side);
                    if (byStrike > 0 && handStrike(g, c, 1 - side) && Statics.has(g, "torpor_on_hand_damage", striker)
                            && g.card(m).zone == Zone.READY) {
                        if (g.isVampire(m)) {
                            int b = Math.min(g.card(m).counters, Statics.minionTotal(g, "torpor_on_hand_damage", striker));
                            if (b > 0) {
                                g.card(m).counters -= b;
                                g.log(g.name(m) + " burns " + b + " blood (" + g.name(striker) + "'s hand strike)");
                            }
                            if (!w.contains(m)) {
                                g.log(g.name(m) + " is sent to torpor by " + g.name(striker) + "'s hand strike");
                                w.add(m);
                            }
                        } else {
                            g.log(g.name(m) + " is burned by " + g.name(striker) + "'s hand strike");
                            burnedInCombat(g, m);
                        }
                    }
                }
                c.normal = new int[2];
                c.aggravated = new int[2];
                c.environmental = new int[2];
                c.unpreventable = new int[2];
                for (int[] l : c.lifeAfterDamage) {
                    if (Game.inPlay(g.card(l[0]).zone)) {
                        g.lifeFromBearer(l[0], l[1]); // after the bearer's damage resolution, as its controller chose
                    }
                }
                c.lifeAfterDamage = new ArrayList<>();
                for (int v : c.forcedTorpor) {
                    if (g.card(v).zone == Zone.READY && !w.contains(v) && !c.deferBurns.contains(v)) {
                        g.log(g.name(v) + " is to go to torpor");
                        w.add(v);
                    }
                }
                c.forcedTorpor = new ArrayList<>();
                w.removeAll(c.deferBurns);
                wounded = List.copyOf(w);
                burning = List.copyOf(c.deferBurns);
                c.burningNow = burning;
                c.deferBurns = null;
                state = State.BURNING;
                return AGAIN;
            }
            case BURNING -> {
                if (burnedWindow) {
                    burnedWindow = false;
                    g.burnedBy = null;
                }
                // "only usable if this vampire would be burned" (Reform Body): its controller may save it, then it burns
                while (!burning.isEmpty()) {
                    int v = burning.getFirst();
                    if (!burnWindow && Game.inPlay(g.card(v).zone)) {
                        burnWindow = true;
                        g.wouldBurn = v;
                        g.burnAverted = false;
                        if (SoloWindow.any(g, g.controller(v), CardPlays.Window.WOULD_BURN)) {
                            g.push(new SoloWindow(g.controller(v), CardPlays.Window.WOULD_BURN));
                            return AGAIN;
                        }
                    }
                    // then the opposing combatant's Methuselah, if it is still to burn (Orgy of Blood)
                    if (!opposingBurnWindow && !g.burnAverted && Game.inPlay(g.card(v).zone) && c.side(v) >= 0) {
                        opposingBurnWindow = true;
                        int o = g.controller(c.opponent(v));
                        if (o != g.controller(v) && SoloWindow.any(g, o, CardPlays.Window.WOULD_BURN)) {
                            g.push(new SoloWindow(o, CardPlays.Window.WOULD_BURN));
                            return AGAIN;
                        }
                    }
                    opposingBurnWindow = false;
                    burning = List.copyOf(burning.subList(1, burning.size()));
                    c.burningNow = burning;
                    burnWindow = false;
                    boolean averted = g.wouldBurn == v && g.burnAverted;
                    g.wouldBurn = -1;
                    g.burnAverted = false;
                    if (!Game.inPlay(g.card(v).zone)) {
                        continue;
                    }
                    if (averted && !g.isVampire(v)) {
                        // "that ally is not burned. Put 1 life on the ally from the blood bank if he or she has no life"
                        g.log(g.name(v) + " is not burned");
                        g.card(v).counters = Math.max(1, g.card(v).counters);
                    } else if (averted) {
                        g.log(g.name(v) + " goes to torpor instead of being burned");
                        if (g.card(v).zone == Zone.READY) {
                            c.toTorpor.add(v);
                            g.sendToTorpor(v);
                        }
                    } else if (!g.isVampire(v) && c.side(v) >= 0 && g.card(v).zone == Zone.READY
                            && Statics.has(g, "steals_burning_allies", c.opponent(v))
                            && g.controller(c.opponent(v)) != g.controller(v)) {
                        // "if an ally opposing this vampire in combat would be burned, instead steal and lock the ally;
                        // if the ally has lost their last life, they gain 1 life" (The Book of Going Forth by Night)
                        int taker = g.controller(c.opponent(v));
                        CardInstance ci = g.card(v);
                        g.player(ci.zoneSeat).zone(ci.zone).remove(Integer.valueOf(v));
                        g.player(taker).zone(ci.zone).add(v);
                        ci.zoneSeat = taker;
                        ci.counters = Math.max(1, ci.counters);
                        g.lock(v);
                        g.log(g.seatName(taker) + " steals " + g.name(v) + " instead of burning it");
                    } else {
                        int opp = c.side(v) >= 0 ? c.opponent(v) : -1;
                        burnedInCombat(g, v);
                        // "after this acting vampire burns another vampire" (Draught of the Soul), "when this vampire
                        // burns a minion" (Taking the Skin: Minion): a minion burned in combat was burned by its
                        // opponent (LSJ 20090922); the cards say which burned minions they answer
                        if (opp >= 0 && g.isVampire(opp) && g.card(opp).zone == Zone.READY && !Game.inPlay(g.card(v).zone)) {
                            g.burnedBy = new int[]{opp, v};
                            if (SoloWindow.any(g, g.controller(opp), CardPlays.Window.VAMPIRE_BURNED)) {
                                burnedWindow = true;
                                g.push(new SoloWindow(g.controller(opp), CardPlays.Window.VAMPIRE_BURNED));
                                return AGAIN;
                            }
                            g.burnedBy = null;
                        }
                    }
                }
                beginAlternating(State.TORPOR);
                return AGAIN;
            }
            case TORPOR -> {
                // "should go into torpor": cards that do something instead (Decapitate [POT]) come first
                if (c.torporAgain >= 0) {
                    List<Integer> again = new ArrayList<>();
                    again.add(c.torporAgain);
                    again.addAll(wounded);
                    wounded = List.copyOf(again);
                    c.torporAgain = -1;
                }
                while (!wounded.isEmpty()) {
                    int v = wounded.getFirst();
                    if (g.card(v).zone != Zone.READY) {
                        wounded = wounded.subList(1, wounded.size());
                        beginAlternating(State.TORPOR);
                        continue;
                    }
                    c.torporCandidate = v;
                    c.step = "torpor_replacement";
                    // once Undead Persistence has stopped it, the vampire no longer goes to torpor, so nothing that
                    // needs that can follow (Decapitate [POT], RTR 20010711; a second Undead Persistence, LSJ 20030214)
                    // nor for a vampire burned instead of going to torpor (Ahriman's Demesne [OBT], Hector Trelane: no
                    // Undead Persistence, LSJ 20040608)
                    Step s = c.persisting.contains(v) || c.spared.contains(v) || Statics.has(g, "burn_instead_of_torpor", v)
                            ? null : alternate(g, c, "combat.torpor_replacement");
                    if (s != null) {
                        return s;
                    }
                    c.torporCandidate = -1;
                    wounded = wounded.subList(1, wounded.size());
                    beginAlternating(State.TORPOR);
                    if (c.diablerist >= 0) {
                        // "diablerize the opposing vampire instead" (Amaranth): the diablerie, then its blood hunt
                        int d = c.diablerist;
                        c.diablerist = -1;
                        if (g.card(v).zone == Zone.READY && g.card(d).zone == Zone.READY) {
                            g.push(new Torpor.Diablerie(d, v));
                            return AGAIN;
                        }
                    }
                    if (g.card(v).zone == Zone.READY && c.spared.remove((Integer) v)) {
                        g.log(g.name(v) + " is wounded, but doesn't go to torpor; combat ends");
                    } else if (g.card(v).zone == Zone.READY && c.persisting.contains(v)) {
                        g.log(g.name(v) + " is wounded, but doesn't go to torpor until combat ends");
                    } else if (g.card(v).zone == Zone.READY && Statics.has(g, "burn_instead_of_torpor", v)) {
                        // "if Hector is sent to torpor in combat, he is burned" (Hector Trelane, Ahriman's Demesne [OBT])
                        g.log(g.name(v) + " is wounded and is burned instead of going to torpor");
                        burnedInCombat(g, v);
                    } else if (g.card(v).zone == Zone.READY) {
                        g.log(g.name(v) + " is wounded and goes to torpor");
                        c.toTorpor.add(v);
                        g.sendToTorpor(v);
                    }
                }
                wounded = List.of();
                c.torporCandidate = -1;
                // "burn the gun after strike resolution" (Dragon's Breath Rounds), not if combat ended before the
                // strike resolved (LSJ 19981006): only a weapon that struck in this resolution
                for (int weapon : c.struckWith) {
                    boolean burns = Statics.of(g, "burn_after_strike").stream().anyMatch(e -> e.minion() == weapon);
                    if (burns && Game.inPlay(g.card(weapon).zone)) {
                        g.log(g.name(weapon) + " is burned after its strike");
                        g.burn(weapon);
                    }
                }
                c.struckWith = new ArrayList<>();
                if (lateDamage) {
                    lateDamage = false;
                    if (preRange) {
                        preRange = false;
                        if (ready(g, first) && ready(g, second) && !c.ended) {
                            beginAlternating(State.RANGE);
                            c.step = "maneuver";
                        } else {
                            state = State.BEFORE_RANGE; // the combat is over: its end comes next
                        }
                        return AGAIN;
                    }
                    endRound(g);
                    return AGAIN;
                }
                c.step = "strike";
                if (c.endAfterResolution) {
                    c.ended = true;
                }
                if (group == 0 && ready(g, first) && ready(g, second) && !c.ended) {
                    group = 1;
                    state = State.GROUP;
                    return AGAIN;
                }
                // "gets an additional strike each round" with no choice (G00134: the additional strike is mandatory)
                for (int sd = 0; sd < 2; sd++) {
                    int mm = minion(sd);
                    if (c.optionalAdditionalUsed[sd] || mm < 0) {
                        continue;
                    }
                    for (Statics.Effect e : Statics.of(g, "optional_additional_strike")) {
                        if (e.minion() == mm && Boolean.TRUE.equals(e.value()) && !(e.by() != null && c.limitedAdditional[sd])) {
                            c.optionalAdditionalUsed[sd] = true;
                            c.additional[sd] += e.amount();
                            c.handOnly[sd] |= "hand".equals(e.cardName());
                            if (e.cardName() != null && e.cardName().startsWith("disc:")) {
                                c.disciplineOnly[sd] = e.cardName().substring(5);
                            }
                            if (e.by() != null) {
                                c.limitedAdditional[sd] = true;
                            }
                            g.log(g.name(mm) + " gets " + e.amount() + " additional strike(s) from " + g.name(e.source()));
                            break;
                        }
                    }
                }
                beginAlternating(State.ADDITIONAL);
                c.step = "additional";
                return AGAIN;
            }
            case ADDITIONAL -> {
                // additional strikes are announced after the pair is completed, the acting minion first (p. 31)
                c.step = "additional";
                Step s = alternate(g, c, "combat.additional");
                if (s != null) {
                    return s;
                }
                // "the opposing minion cannot use any additional strikes this round" (Rigor Mortis)
                for (int sd = 0; sd < 2; sd++) {
                    if (Statics.has(g, "no_additional_strikes", minion(sd))) {
                        c.additional[sd] = 0;
                    }
                }
                if (c.additional[0] > 0 || c.additional[1] > 0) {
                    additionalPair = true;
                    if (g.combat != null) {
                        g.combat.additionalPair = true;
                    }
                    state = State.CHOOSE;
                    turn = 0;
                    strike0 = null;
                    strike1 = null;
                    c.step = "strike";
                    return AGAIN;
                }
                additionalPair = false;
                    if (g.combat != null) {
                        g.combat.additionalPair = false;
                    }
                beginAlternating(State.PRESS);
                c.step = "press";
                if (c.autoPress) {
                    // "this round has a press, only usable to continue combat" (Frenzy), before any other press (G00101)
                    c.pressContinue = true;
                    c.lastPress = -1;
                    g.log("the round has a press to continue combat");
                }
                // "the opposing vampire takes 1 unpreventable damage during the press step each round" (Drawing Out the
                // Beast [ANI]: environmental, RTR 19970630)
                for (Statics.Effect e : Statics.of(g, "press_step_damage")) {
                    if (c.side(e.minion()) >= 0 && ready(g, e.minion())) {
                        // Dam the Heart's River adds to it (PIB 20150520)
                        int amount = e.amount() + Prims.damageTakenBonus(g, e.minion());
                        g.log(g.name(e.minion()) + " takes " + amount + " unpreventable environmental damage (" + g.name(e.source()) + ")");
                        g.damage(e.minion(), amount, 0);
                    }
                }
                // "during the press step each round this combat, that Osebo burns 1 blood" (Battle Frenzy)
                for (Statics.Effect e : Statics.of(g, "press_step_burn")) {
                    if (c.side(e.minion()) >= 0 && ready(g, e.minion()) && g.card(e.minion()).counters > 0) {
                        int n = Math.min(e.amount(), g.card(e.minion()).counters);
                        g.card(e.minion()).counters -= n;
                        g.log(g.name(e.minion()) + " burns " + n + " blood (" + g.name(e.source()) + "), "
                                + g.card(e.minion()).counters + " left");
                    }
                }
                // "if two consecutive rounds of combat occur at close range and this imbued remains ready, this imbued
                // burns 5 conviction during the press step of that second round to burn himself or herself and the
                // opposing monster" (Expiate)
                for (Statics.Effect e : Statics.of(g, "expiate")) {
                    int m = e.minion();
                    int side = c.side(m);
                    if (side >= 0 && ready(g, m) && c.round >= 2 && !c.longRange && !c.prevLongRange && g.conviction(m) >= 5
                            && !c.expiated.contains(m)) {
                        int o = minion(1 - side);
                        c.expiated.add(m);
                        g.burnConviction(m, 5);
                        g.log(g.name(m) + " burns himself or herself and " + g.name(o) + " (Expiate)");
                        g.burn(m);
                        if (Eval.monster(g, o) && Game.inPlay(g.card(o).zone)) {
                            g.burn(o);
                        }
                    }
                }
                // "during the press step of each round" (Conquer the Beast)
                g.raise("press_step", -1, -1, Map.of("combat", new Eval.CombatRef()));
                runDue(g, "press_step"); // an effect's "this round" press (Backstep, Haymaker)
                // "1 press (mandatory), only usable to continue combat during the first round" (Talbot's Chainsaw)
                for (int side = 0; side < 2; side++) {
                    if (c.round == 1 && c.forcedPress[side] && !c.pressContinue) {
                        Prims.press(g, side);
                    }
                }
                return AGAIN;
            }
            case PRESS -> {
                c.step = "press";
                Step s = alternate(g, c, "combat.press");
                if (s != null) {
                    return s;
                }
                // the end of the round comes after the presses are handled (Disarm, Taste of Vitae: RTR 20030519)
                endRound(g);
                return AGAIN;
            }
            case ROUND_ENDS -> {
                // damage a card dealt at the end of the round (Pulled Fangs) is resolved at once, prevention, mend and
                // torpor, before the impulse goes on
                if (c.damageAtRoundEnd) {
                    c.damageAtRoundEnd = false;
                    lateDamage = true;
                    preventSide = 0;
                    state = State.PREVENT;
                    return AGAIN;
                }
                // "at the end of a round" (Taste of Vitae, Disarm)
                c.step = "round_ends";
                Step s = alternate(g, c, "combat.round_ends");
                if (s != null) {
                    return s;
                }
                roundEnded = true;
                if (!c.persisting.isEmpty()) {
                    // "if three rounds of combat pass with no cards played, combat ends" (Undead Persistence)
                    c.quietRounds = c.cardsPlayed == 0 ? c.quietRounds + 1 : 0;
                    if (c.quietRounds >= 3 && !c.ended) {
                        g.log("three rounds pass with no cards played: combat ends");
                        c.ended = true;
                    }
                }
                // the round's strike cards go to the ash heap as it ends
                for (int card : c.strikeCards) {
                    if (g.card(card).zone == Zone.SET_ASIDE) {
                        g.move(card, Zone.ASH_HEAP, g.card(card).owner);
                    }
                }
                c.strikeCards = new ArrayList<>();
                if (c.aborted && !c.abortReplaceable || !ready(g, first) || !ready(g, second)) {
                    state = State.END;
                } else if (c.pressContinue && !c.ended) {
                    additionalPair = false;
                    if (g.combat != null) {
                        g.combat.additionalPair = false;
                    }
                    roundEnded = false;
                    c.nextRound();
                    reswap(g, c);
                    g.log("round " + c.round);
                    beginAlternating(State.BEFORE_RANGE);
                } else {
                    // combat would end with both still ready: cards that start a new round instead (Telepathic
                    // Tracking [AUS], G00142), alternating from the acting minion; after the presses, and also when the
                    // round ended early, a strike or card having ended combat (RTR 20030519), but not after an abort
                    beginAlternating(State.WOULD_END);
                }
                return AGAIN;
            }
            case WOULD_END -> {
                // damage dealt by an end-of-round card played here (Pulled Fangs after Telepathic Tracking) is resolved
                // at once, as in the round's end
                if (c.damageAtRoundEnd) {
                    c.damageAtRoundEnd = false;
                    lateDamage = true;
                    preventSide = 0;
                    state = State.PREVENT;
                    return AGAIN;
                }
                // once a new round is to start instead (Telepathic Tracking), the combat no longer would end, but the
                // round's end cards may still follow it (LSJ 20021113)
                c.step = c.newRound ? "round_ends" : "combat_would_end";
                if (ready(g, first) && ready(g, second) && (!c.aborted || c.abortReplaceable)) {
                    Step s = alternate(g, c, "combat.would_end");
                    if (s != null) {
                        return s;
                    }
                }
                if (c.newRound && ready(g, first) && ready(g, second) && (!c.aborted || c.abortReplaceable)) {
                    c.newRound = false;
                    c.aborted = false;
                    c.abortReplaceable = false;
                    c.ended = false;
                    c.endAfterResolution = false;
                    dropAfterCombat(g);
                    additionalPair = false;
                    if (g.combat != null) {
                        g.combat.additionalPair = false;
                    }
                    roundEnded = false;
                    c.nextRound();
                    reswap(g, c);
                    g.log("round " + c.round + " instead of the end of combat");
                    beginAlternating(State.BEFORE_RANGE);
                } else {
                    c.ended = true;
                    state = State.END;
                }
                return AGAIN;
            }
            case END -> {
                for (int card : c.strikeCards) {
                    if (g.card(card).zone == Zone.SET_ASIDE) {
                        g.move(card, Zone.ASH_HEAP, g.card(card).owner);
                    }
                }
                if (c.queued && ready(g, first) && ready(g, second)) {
                    dropAfterCombat(g);
                    queuedNext = true;
                }
                g.checkBloodZero(); // a loss in the combat's last step still counts (Anathema)
                if (c.readyAtEnd.isEmpty()) {
                    for (int m : c.minions) {
                        if (g.card(m).zone == Zone.READY) {
                            c.readyAtEnd.add(m);
                        }
                    }
                }
                // damage dealt as the combat ends keeps the combat's damage_taken_bonus (Dam the Heart's River with
                // Catatonic Fear [PRE] and Mariel: ANK 20170111)
                g.endingBonus = new java.util.HashMap<>();
                for (Statics.Effect e : Statics.of(g, "damage_taken_bonus")) {
                    g.endingBonus.merge(e.minion(), e.amount(), Integer::sum);
                }
                g.lastCombat = c;
                g.combat = null;
                g.handsDirty = true; // and stops
                g.log("combat ends");
                state = State.AFTER_END;
                // "this vampire is sent into torpor after combat" (Undead Persistence)
                for (int v : c.persisting) {
                    if (g.card(v).zone == Zone.READY) {
                        g.log(g.name(v) + " goes to torpor after combat");
                        c.toTorpor.add(v);
                        g.sendToTorpor(v);
                    }
                }
                // "otherwise, this imbued burns 1 conviction when combat ends" (Expiate)
                for (Statics.Effect e : Statics.of(g, "expiate")) {
                    if (c.side(e.minion()) >= 0 && !c.expiated.contains(e.minion()) && Game.inPlay(g.card(e.minion()).zone)) {
                        g.burnConviction(e.minion(), 1);
                    }
                }
                g.raise("combat_ends", -1, -1, Map.of("combat", new Eval.CombatRef()));
                if (g.action != null) {
                    List<Game.Trigger> due = g.due("combat_ends");
                    // "after the combat ends": the acting Methuselah orders them (LSJ 20071116: Save Face)
                    g.push(new OrderTask(g.action.actingSeat, due, Map.of("combat", new Eval.CombatRef())));
                    // once: "after combat ends" is that combat's end, not a later combat's of the same action (Form of
                    // Mist [PRO] after Hidden Lurker's combat)
                    g.triggers.removeAll(due);
                }
                return AGAIN;
            }
            case AFTER_END -> {
                g.endingBonus = null;
                return DONE;
            }
        }
        throw new IllegalStateException(state.toString());
    }

    /**
     * "Effects that end combat and then do something else after combat (include continuing the action as if unblocked)
     * will be lost, except for unlock effects" (RTR 20020501, LSJ 19980109): a new round instead of the end (Telepathic
     * Tracking), or a queued combat after it (Psyche!).
     */
    static void dropAfterCombat(Game g) {
        if (g.action != null && g.action.continueUnblocked) {
            g.action.continueUnblocked = false;
            g.log("the action will no longer continue as if unblocked");
        }
        // the "after combat ends" effects of this action (Form of Mist [PRO]'s continuation) go too
        int action = g.action == null ? -1 : g.action.id;
        // a card tagged kept_after_new_combat (Yawp Court) didn't end the combat: its effect comes when the combat
        // does end, between two combats (ANK 20180910-1, LSJ 20060903)
        if (g.triggers.removeIf(t -> t.timing().equals("combat_ends") && t.action() == action
                && !Prims.contains(t.body(), "unlock")
                && !(t.source() >= 0 && g.program(t.source()).tags().contains("kept_after_new_combat")))
                // or set off by the same end of combat and not yet run (Haven Hunting's new combat beside Form of Mist)
                | g.queued.removeIf(f -> "combat_ends".equals(f.timing()) && f.action() == action && action >= 0
                && !Prims.contains(f.body(), "unlock")
                && !(f.card() >= 0 && g.program(f.card()).tags().contains("kept_after_new_combat")))
                | dropPending(g, action)) {
            g.log("the effects waiting for the end of combat are lost");
        }
    }

    /**
     * The "after combat ends" effects of the action that came due with the one now running and wait their turn: a new
     * combat begun as the combat ends (Haven Hunting) loses them (LSJ 19980109), unlocks excepted.
     */
    static void dropPendingAfterCombat(Game g) {
        if (g.action != null && dropPending(g, g.action.id)) {
            g.log("the effects waiting for the end of combat are lost");
        }
    }

    private static boolean dropPending(Game g, int action) {
        if (action < 0) {
            return false;
        }
        Task running = g.stack.peek();
        boolean dropped = g.stack.removeIf(t -> t != running && t instanceof EffectTask e && e.afterCombatOf == action && !e.unlocks);
        for (Task t : g.stack) {
            if (t instanceof OrderTask o) {
                dropped |= o.drop(g, action);
            }
        }
        return dropped;
    }

    private void beginAlternating(State next) {
        state = next;
        turn = 0;
        passes = 0;
        others = 0;
    }

    /**
     * The next Methuselah outside the combat to ask in an alternating step, once both combatants have passed: in combat
     * the impulse goes to the defending Methuselah and then to every other Methuselah clockwise (Rulebook p. 8). Only
     * abilities are offered there (Mariel, Lady Thunder: "before range is chosen in a combat that does not involve
     * Mariel"); the combat cards of others need a minion in the combat anyway.
     */
    private int others;
    private boolean askingOther;

    private static boolean ready(Game g, int minion) {
        return g.card(minion).zone == Zone.READY;
    }

    // ---- alternating steps: before range, maneuvers, presses --------------------------------------------------------

    /** The next question of an alternating step, or null when both sides have passed in a row. */
    private Step alternate(Game g, CombatState c, String kind) {
        while (passes < 2) {
            List<Question.Option> options = alternatingOptions(g, c, turn);
            if (!options.isEmpty()) {
                options.add(Question.Option.pass("pass"));
                return ask(new Question(g.controller(minion(turn)), kind, g.name(minion(turn)) + ": " + c.step, options, false));
            }
            passes++;
            turn = 1 - turn;
        }
        int a = g.controller(minion(0));
        int b = g.controller(minion(1));
        List<Integer> rest = ActionTask.order(g, a, b).stream().filter(x -> x != a && x != b && !g.player(x).ousted).toList();
        while (others < rest.size()) {
            int seat = rest.get(others);
            List<Question.Option> options = new ArrayList<>(Abilities.options(g, Abilities.legal(g, seat, Abilities.Window.COMBAT)));
            options.addAll(CardPlays.options(g, CardPlays.legal(g, seat, CardPlays.Window.COMBAT_STEP)));
            if (!options.isEmpty()) {
                options.add(Question.Option.pass("pass"));
                askingOther = true;
                return ask(new Question(seat, kind, g.seatName(seat) + ": " + c.step, options, false));
            }
            others++;
        }
        return null;
    }

    /**
     * "At the end of combat" effects (tag end_of_combat: Conquer the Beast, Trap, Molotov Cocktail, Horrid Reality,
     * Escaped Mental Patient) may be resolved in the "combat would end" window, so that Telepathic Tracking or Psyche!
     * can come before or after them (G00142, LSJ 20021113): each is offered to its controller, a card's trigger and a
     * delayed trigger alike. Left there, they resolve as the combat ends.
     */
    private static boolean preRangePending(CombatState c) {
        return c.normal[0] + c.aggravated[0] + c.normal[1] + c.aggravated[1] > 0;
    }

    /**
     * The damage dealt before range (Weather Control's, Outside the Hourglass [TEM]'s) is prevented and mended together
     * once both minions are done with their pre-range effects (ANK 20170930), then range is determined. Damage a minion
     * dealt is "inflicted" for cards that count it, at long range when the range is set to long already (Improvised
     * Flamethrower, LSJ 20100709).
     */
    private Step resolvePreRange(Game g, CombatState c) {
        for (int side = 0; side < 2; side++) {
            int dealt = Math.max(0, c.normal[side] + c.aggravated[side] - c.environmental[side]);
            if (dealt > 0) {
                g.raise("damage_dealt", -1, minion(side), Map.of("minion", new Eval.CardRef(minion(side)),
                        "amount", dealt, "long_range", c.rangeSet && c.longRange, "aggravated", c.aggravated[side] > 0,
                        "combat", new Eval.CombatRef()));
            }
        }
        lateDamage = true;
        preRange = true;
        preventSide = 0;
        c.forPrevented = new int[2];
        c.otherPrevented = new int[2];
        c.mendCredit = new int[2];
        state = State.PREVENT;
        return AGAIN;
    }

    private static List<Question.Option> endOfCombat(Game g, int seat) {
        List<Question.Option> out = new ArrayList<>();
        Map<String, Object> bound = Map.of("combat", new Eval.CombatRef());
        for (Game.Firing f : Triggers.matching(g, "combat_ends", -1, -1, bound)) {
            if (f.seat() == seat && f.card() >= 0 && g.program(f.card()).tags().contains("end_of_combat")) {
                out.add(Question.Option.of("eoc:card:" + f.card(), "resolve " + g.name(f.card()) + "'s end of combat now"));
            }
        }
        List<Game.Trigger> due = g.due("combat_ends");
        for (int i = 0; i < due.size(); i++) {
            Game.Trigger t = due.get(i);
            if (t.seat() == seat && t.source() >= 0 && g.program(t.source()).tags().contains("end_of_combat")) {
                out.add(Question.Option.of("eoc:delayed:" + i, "resolve " + g.name(t.source()) + "'s end of combat now"));
            }
        }
        return out;
    }

    private static void resolveEndOfCombat(Game g, String id) {
        Map<String, Object> bound = Map.of("combat", new Eval.CombatRef());
        String[] f = id.split(":");
        int n = Integer.parseInt(f[2]);
        if (f[1].equals("card")) {
            for (Game.Firing x : Triggers.matching(g, "combat_ends", -1, -1, bound)) {
                if (x.card() == n) {
                    g.log(g.name(n) + "'s end of combat resolves now");
                    Map<String, Object> env = new java.util.HashMap<>(x.env());
                    g.push(new EffectTask(x.body(), env, x.seat(), x.card()));
                    return;
                }
            }
        } else {
            Game.Trigger t = g.due("combat_ends").get(n);
            g.triggers.remove(t);
            g.log(g.name(t.source()) + "'s end of combat resolves now");
            g.run(t, bound);
        }
    }

    private List<Question.Option> alternatingOptions(Game g, CombatState c, int side) {
        if (!ready(g, minion(side)) && !(c.step.equals("round_ends") && g.card(minion(side)).zone == Zone.TORPOR)) {
            // burned this round: out of the combat's last steps; one sent to torpor still plays the cards of the
            // round's end (Revelation of Wrath, ANK 20201122)
            return new ArrayList<>();
        }
        List<Question.Option> out = new ArrayList<>(CardPlays.options(g, plays(g, side, c.step)));
        int m = minion(side);
        if (c.step.equals("combat_would_end")) {
            out.addAll(endOfCombat(g, g.controller(m)));
        }
        out.addAll(Abilities.options(g, Abilities.legal(g, g.controller(m), Abilities.Window.COMBAT)));
        if (side == 0 || g.controller(m) != g.controller(minion(0))) {
            out.addAll(CardPlays.options(g, CardPlays.legal(g, g.controller(m), CardPlays.Window.COMBAT_STEP)));
            out.addAll(CardPlays.options(g, CardPlays.legal(g, g.controller(m), CardPlays.Window.COMBAT_REACT)));
        }
        if (c.step.equals("maneuver") && c.lastManeuver != side || c.step.equals("before_range") && !c.rangeSet) {
            // maneuvers that come with a strike: weapons (.44 Magnum), committing the minion to that strike; before
            // range, a weapon that sets the range (Sniper Rifle: "their initial strike that round must be with this
            // weapon", RTR 20020501)
            for (int src : strikeSources(g, m)) {
                List<Ir.Strike> strikes = strikes(g, src);
                for (int j = 0; j < strikes.size(); j++) {
                    Ir.Strike s = strikes.get(j);
                    for (int k = 0; k < s.abilities().size(); k++) {
                        Ir.Ability a = s.abilities().get(k);
                        try {
                            if (strikeAbilityUsable(g, c, m, src, j, k, s, a)) {
                                out.add(Question.Option.of("sability:" + src + ":" + j + ":" + k,
                                        "use " + g.name(src) + " \"" + (a.label() == null ? "maneuver" : a.label()) + "\""));
                            }
                        } catch (RuntimeException e) {
                            g.leaveOut(e, src); // not offered
                        }
                    }
                }
            }
        }
        if (c.step.equals("maneuver") && c.lastManeuver != side && c.committed[side] == null
                && !Statics.has(g, "cannot_strike", m)) {
            // "To use a maneuver from a strike card, the minion plays the strike card during this step instead of during
            // the choose strike step" (p. 29): it is then the minion's strike for the round
            Set<String> seen = new HashSet<>();
            for (int card : g.playable(g.controller(m))) {
                Ir.CardProgram program = g.find(card).orElse(null);
                // a card that represents equipment once in play (Zip Gun) strikes only from there, never from hand
                if (program == null || !CardRegistry.is(program, CardType.COMBAT) || fromPlayOnly(program)) {
                    continue;
                }
                for (int i = 0; i < program.modes().size(); i++) {
                    List<Ir.Strike> strikes = program.modes().get(i).strikes();
                    for (int j = 0; j < strikes.size(); j++) {
                        String desc = "card:" + card + ":" + i + ":" + j;
                        for (int k = 0; k < strikes.get(j).abilities().size(); k++) {
                            Ir.Ability a = strikes.get(j).abilities().get(k);
                            try {
                                if (seen.add(program.id() + ":" + i + ":" + j + ":" + k)
                                        && cardManeuverUsable(g, c, m, card, desc, a)) {
                                    out.add(Question.Option.of("hmaneuver:" + card + ":" + i + ":" + j + ":" + k,
                                            label(g, desc).replaceFirst("^strike with", "play") + " for its maneuver"));
                                }
                            } catch (RuntimeException e) {
                                g.leaveOut(e, card); // not offered
                            }
                        }
                    }
                }
            }
        }
        if (c.step.equals("maneuver") && c.lastManeuver != side
                && c.optionalManeuvers[side] + c.roundManeuvers[side]
                        - (c.longRange ? c.longOnlyManeuvers[side] : c.closeOnlyManeuvers[side]) > 0
                && Prims.maneuverAllowed(g, side) && !Statics.has(g, "maneuvers_presses_only", minion(side))) {
            out.add(Question.Option.of("optional_maneuver", "use an optional maneuver"));
        }
        if (c.step.equals("additional")) {
            List<Question.Option> add = new ArrayList<>(CardPlays.options(g, plays(g, side, "additional")));
            // "gets 1 optional additional strike (limited) each round" (Black Metamorphosis): a source like a card's
            // "once each round when the bearer strikes with this gun, the bearer gets an optional additional strike
            // (limited), only usable to strike with this gun" (Caseless Rounds)
            if (!c.gunAdditionalUsed[side] && !c.limitedAdditional[side]) {
                for (Statics.Effect e : Statics.of(g, "gun_additional_strike")) {
                    int w = e.minion();
                    if (g.card(w).zone == Zone.ON_CARD && g.card(w).host == m && c.declared[side] != null
                            && c.declared[side].startsWith("on:" + w + ":")) {
                        add.add(Question.Option.of("gun_additional:" + w, "use the additional strike with " + g.name(w)));
                        break;
                    }
                }
            }
            if (!c.optionalAdditionalUsed[side]) {
                for (Statics.Effect e : Statics.of(g, "optional_additional_strike")) {
                    if (e.minion() == m && !(e.by() != null && c.limitedAdditional[side])) {
                        add.add(Question.Option.of("optional_additional", "use the additional strike from " + g.name(e.source())));
                        break;
                    }
                }
            }
            return add;
        }
        // a press to continue needs one that is not "only usable to end combat", a press to end one that is not "only
        // usable to continue combat"
        if (c.step.equals("press") && c.optionalPresses[side] > 0
                && (c.pressContinue ? c.optionalPresses[side] > c.optionalContinueOnly[side]
                        : c.optionalPresses[side] > c.optionalEndOnly[side])
                && Prims.pressUsable(g, side, false) && !Statics.has(g, "maneuvers_presses_only", minion(side))) {
            out.add(Question.Option.of("optional_press", "use an optional press"));
        }
        // an out-of-turn master card is found both as a combat step play and as a play of the step's window (Frenzy):
        // offered once
        java.util.Set<String> ids = new HashSet<>();
        out.removeIf(o -> !o.pass() && !ids.add(o.id()));
        return out;
    }

    private boolean strikeAbilityUsable(Game g, CombatState c, int m, int src, int j, int k, Ir.Strike s, Ir.Ability a) {
        Ir.Play play = a.play();
        if (play.when() == null || !play.when().timing().name().equals(c.step) || c.committed[c.side(m)] != null
                || Statics.has(g, "cannot_strike", m)) {
            return false; // a minion that cannot strike cannot use the maneuver that comes with one (G00093)
        }
        Abilities.checkRunnable(play);
        Map<String, Object> env = strikeEnv(g, m, src);
        // unusable when the strike could not be used this round, the range aside (G00024)
        return (play.condition() == null || Eval.bool(g, play.condition(), env))
                && Abilities.limitsOk(g, play.limits(), env, src, 2000 + j * 10 + k, g.controller(m))
                && (!c.step.equals("maneuver") || Prims.can(g, play.effect(), "maneuver", env));
    }

    /** A strike card's maneuver, played from the hand: the strike usable this round, the range aside (G00024). */
    private boolean cardManeuverUsable(Game g, CombatState c, int m, int card, String desc, Ir.Ability a) {
        Ir.Play play = a.play();
        if (play.when() == null || !play.when().timing().name().equals("maneuver")) {
            return false;
        }
        Abilities.checkRunnable(play);
        boolean longRange = c.longRange;
        c.longRange = false;
        try {
            if (!strikeUsable(g, c, m, desc)) {
                return false;
            }
        } finally {
            c.longRange = longRange;
        }
        Map<String, Object> env = strikeEnv(g, m, card);
        return (play.condition() == null || Eval.bool(g, play.condition(), env))
                && Prims.can(g, play.effect(), "maneuver", env);
    }

    /**
     * A strike card played for its maneuver is through its "as played" window: cancelled, it goes to the ash heap and is
     * replaced, and the minion may still choose any strike; else its cost is paid, it is replaced, it is set aside with
     * the round's strike cards, the minion is committed to its strike, and the maneuver is used.
     */
    private void maneuverCardPlayed(Game g, CombatState c) {
        String[] f = pendingManeuver.split(":");
        pendingManeuver = null;
        int side = Integer.parseInt(f[0]);
        int card = Integer.parseInt(f[1]);
        int mode = Integer.parseInt(f[2]);
        int j = Integer.parseInt(f[3]);
        int k = Integer.parseInt(f[4]);
        int m = minion(side);
        int seat = g.controller(m);
        int blood = CardPlays.bloodCost(g, g.program(card), mode, m, strikeX(g.program(card)));
        Ir.TimingUse until = g.program(card).modes().get(mode).play().replaceUntil();
        strikeCardPlayed(g, seat, m, card, mode);
        Game.AsPlayed played = g.lastAsPlayed;
        if (played != null && played.card() == card && played.cancelled()) {
            if (played.costPaid()) {
                g.card(m).counters -= Math.min(g.card(m).counters, blood);
                Imbued.pay(g, g.program(card), m, -1);
            }
            g.move(card, Zone.ASH_HEAP, g.card(card).owner);
            g.replace(seat, card, -1, null, Map.of());
            return;
        }
        g.card(m).counters -= Math.min(g.card(m).counters, blood + strikeCardCost(g, m));
        Imbued.pay(g, g.program(card), m, -1);
        g.replacePlayed(seat, card, m, until, Map.of());
        c.strikeCards.add(card);
        c.committed[side] = "card:" + card + ":" + mode + ":" + j;
        c.committedLasting[side] = g.nextLastingId;
        Ir.Ability a = g.program(card).modes().get(mode).strikes().get(j).abilities().get(k);
        g.push(new EffectTask(a.play().effect(), strikeEnv(g, m, card), seat, card));
    }

    /** Combat cards the side's minion may play in this step (not strikes: those are chosen in the strike step). */
    /**
     * "As Mikael chooses a gun strike, he can use the first aim card you find in your library (shuffle afterward)": the
     * first aim from the top (LSJ 20100511) is put on him, offered with the aims in hand, played at no cost, its
     * requirements his to meet.
     */
    private void libraryAim(Game g, int side) {
        libraryAim = -1;
        int m = minion(side);
        String s = strike(side);
        if (!Statics.has(g, "aim_from_library", m) || s == null || !s.startsWith("on:")) {
            return;
        }
        int weapon = Integer.parseInt(s.split(":")[1]);
        if (!g.program(weapon).tags().contains("gun")) {
            return;
        }
        int seat = g.controller(m);
        List<Integer> library = g.player(seat).zone(Zone.LIBRARY);
        for (int card : List.copyOf(library)) { // from the top down
            if (g.program(card).tags().contains("aim")) {
                g.store(card, m);
                g.card(card).playableBy = m;
                g.card(card).freePlay = true;
                libraryAim = card;
                g.log(g.name(m) + " finds " + g.name(card) + " in the library");
                return;
            }
        }
    }

    /** The library aim not used goes back, and the library is shuffled. */
    private void returnLibraryAim(Game g) {
        if (libraryAim < 0) {
            return;
        }
        int card = libraryAim;
        libraryAim = -1;
        int seat = g.card(card).owner;
        if (g.card(card).zone == Zone.STORED) {
            g.move(card, Zone.LIBRARY, seat);
        }
        g.rng.shuffle(g.player(seat).zone(Zone.LIBRARY));
        g.log(g.seatName(seat) + " shuffles their library");
    }

    private List<CardPlays.Play> plays(Game g, int side, String step) {
        int m = minion(side);
        int seat = g.controller(m);
        List<CardPlays.Play> out = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (int card : g.playable(seat)) {
            Ir.CardProgram program = g.find(card).orElse(null);
            if (program == null || !CardRegistry.is(program, CardType.COMBAT)) {
                continue;
            }
            for (int i = 0; i < program.modes().size(); i++) {
                Ir.ModeProgram mode = program.modes().get(i);
                // a strike card is played as the strike is chosen; one that represents equipment once in play (Zip Gun)
                // is played as a card, and strikes from play
                if (!mode.strikes().isEmpty() && !fromPlayOnly(program) && !givesStrike(mode)
                        || !seen.add(program.id() + ":" + i)) {
                    continue;
                }
                // a cost of X (Hidden Strength): each X the minion can pay is a play of its own
                int maxX = CardPlays.xCost(program) && "X".equals(program.traits().bloodCost()) ? g.card(m).counters : -1;
                for (int x = maxX >= 0 ? 0 : -1; x <= maxX; x++) {
                    CardPlays.Play p = new CardPlays.Play(card, i, m, x);
                    try {
                        if (playable(g, seat, program, mode, p, step)) {
                            out.add(p);
                        }
                    } catch (RuntimeException e) {
                        g.leaveOut(e, card); // not offered
                    }
                }
            }
        }
        return out;
    }

    private static boolean playable(Game g, int seat, Ir.CardProgram card, Ir.ModeProgram mode, CardPlays.Play p, String step) {
        Ir.CardProgram program = card.as(mode);
        Ir.Play play = mode.play();
        if (mode.selector().type() != null && mode.selector().type() != CardType.COMBAT) {
            return false;
        }
        CardPlays.checkRunnable(program, play);
        // affordable, if need be with a cost reduction (Inner Essence)
        if (!CardPlays.meetsRequirements(g, seat, program, mode, p.minion())
                || !g.canPay(seat, p.card(), p.minion(), CardPlays.bloodCost(g, program, p.mode(), p.minion(), p.x()),
                        CardPlays.poolCost(program)) || !Imbued.canPay(g, program, p.minion(), p.x())) {
            return false;
        }
        Map<String, Object> env = CardPlays.env(g, seat, p);
        if (g.combat != null && (Prims.contains(play.effect(), "queue_combat") || Prims.contains(play.effect(), "new_round"))
                && Statics.cannotFight(g, g.combat.minions[0], g.combat.minions[1])) {
            return false; // no new combat or round with a minion that cannot be in combat (Heaven's Gate, ANK 20220429)
        }
        // "combat would end ... instead, start a new round" can't follow an "about to end" effect (ANK 20191219)
        if (g.combat != null && g.combat.aboutToEnd && Prims.contains(play.effect(), "new_round")) {
            return false;
        }
        if (g.combat != null && g.combat.rangeSet && Prims.contains(play.effect(), "set_range")) {
            return false; // once the round's range is set, no other effect can reset it (G00127, RTR 19970630: High Ground)
        }
        String when = play.when() == null ? null : play.when().timing().name();
        boolean timing = switch (step) {
            case "maneuver" -> (when == null || when.equals("maneuver")) && Prims.can(g, play.effect(), "maneuver", env);
            // a card timed for the press step itself (Lessons in the Steel: "this vampire gets an optional press this round")
            case "press" -> when == null && Prims.can(g, play.effect(), "press", env) || step.equals(when);
            case "additional" -> when == null && Prims.contains(play.effect(), "additional_strike") && additionalOk(g, play.effect(), p.minion())
                    // after the strikes resolved, before another pair and the press step (Shoulder Drop, ANK 20171225)
                    || "strike_resolved".equals(when);
            // a combat card that is no maneuver, press, strike or prevention and names no step (Claws of the Dead [pro]:
            // "damage from this vampire's hand strikes is aggravated this round"): before range, the round's first step
            case "before_range" -> step.equals(when) || when == null && untimed(play.effect());
            case "after_strikes" -> step.equals(when) || when == null && untimed(play.effect());
            // cards played at the end of the round may come before or after those played "when the combat would end"
            // (LSJ 20021113: Disarm, Taste of Vitae, Pulled Fangs after Telepathic Tracking)
            case "combat_would_end" -> step.equals(when) || "round_ends".equals(when);
            // "after range is chosen, before or after strikes are chosen" (Blood to Water, ANK 20200703): tag
            // also_before_strikes
            case "before_strikes" -> step.equals(when) || "after_strikes".equals(when) && program.tags().contains("also_before_strikes");
            // "usable when choosing a strike" (Disguised Weapon [OBF]): offered with the minion's strikes, mode tag
            // when_choosing_strike
            case "choosing_strike" -> mode.tags().contains("when_choosing_strike");
            default -> step.equals(when);
        };
        // "can be played at any time in combat" (Apparition, LSJ 20010315): in every step where cards are played but
        // the maneuver, press and additional strike steps, which are for those cards alone
        if (("combat".equals(when) || "blood_gained".equals(when)) && !List.of("maneuver", "press", "additional").contains(step)) {
            timing = true;
        }
        return timing && allows(g, seat, program, p.mode(), env)
                && Choices.targetsExist(g, play.targets(), 0, env);
    }

    /**
     * What the card asks for in that mode beside its Disciplines and its cost, for a strike card and any other combat card:
     * the condition of its window, its requirements ("Requires an Anarch", "Only usable at long range") and its limits ("a
     * vampire can play only one Taste of Vitae each round").
     */
    static boolean allows(Game g, int seat, Ir.CardProgram program, int mode, Map<String, Object> env) {
        Ir.Play play = program.modes().get(mode).play();
        return (play.condition() == null || Eval.bool(g, play.condition(), env))
                && (play.requires() == null || Eval.bool(g, play.requires(), env))
                && Abilities.limitsOk(g, play.limits(), env, -program.id(), mode, seat);
    }

    /** The X of a strike card whose cost is X: 0 ("X is 0. Strike: dodge", Fractura [cel]); -1 for one with a fixed cost. */
    private static int strikeX(Ir.CardProgram program) {
        return CardPlays.xCost(program) ? 0 : -1;
    }

    /** The names a strike card's own conditions read: its strike's, and its X. */
    static Map<String, Object> strikeCardEnv(Game g, int m, int card) {
        Map<String, Object> env = strikeEnv(g, m, card);
        if (strikeX(g.program(card)) >= 0) {
            env.put("X", strikeX(g.program(card)));
        }
        return env;
    }

    /** A strike card is played: it counts for the limits of its mode and among the action's cards, cancelled or not (p. 16, G00058). */
    private static void strikeCardPlayed(Game g, int seat, int m, int card, int mode) {
        Ir.CardProgram program = g.program(card);
        Abilities.recordUse(g, program.modes().get(mode).play().limits(), strikeCardEnv(g, m, card), -program.id(), mode, seat);
        if (g.action != null) {
            g.action.strike(new ActionState.Played(card, seat, m, "combat"));
        }
    }

    private static boolean untimed(Ir.Effect e) {
        for (String p : List.of("maneuver", "press", "additional_strike", "prevent", "dodge", "end_combat")) {
            if (Prims.contains(e, p)) {
                return false;
            }
        }
        return true;
    }

    // ---- strikes ----------------------------------------------------------------------------------------------------

    /** The minion and the cards on it, which may provide strikes (Flávio's dodge, a weapon). */
    /**
     * "If a damage is successfully inflicted on this vampire in a given round, any additional damage inflicted on this
     * vampire in the same round is automatically prevented" (Flesh of Marble): the first point of the round gets
     * through, the rest is prevented; [pro] cannot prevent aggravated damage (LSJ 20040812-2), [PRO] can, and the
     * vampire keeps a normal point rather than an aggravated one (its choice, LSJ 20021001).
     */
    private static void capRound(Game g, CombatState c, int side, int m) {
        Statics.Effect cap = null;
        for (Statics.Effect e : Statics.of(g, "damage_once_each_round")) {
            if (e.minion() == m && (cap == null || e.by() != null)) {
                cap = e;
            }
        }
        if (cap == null || c.normal[side] + c.aggravated[side] == 0) {
            return;
        }
        boolean aggravatedToo = cap.by() != null;
        int n = c.normal[side];
        int a = c.aggravated[side];
        int env = c.environmental[side];
        if (aggravatedToo) {
            boolean first = c.roundTaken[side] == 0;
            c.normal[side] = first ? Math.min(n, 1) : 0;
            c.aggravated[side] = first && n == 0 ? Math.min(a, 1) : 0;
        } else {
            c.normal[side] = c.roundTaken[side] == 0 && a == 0 ? Math.min(n, 1) : 0;
        }
        int prevented = n + a - c.normal[side] - c.aggravated[side];
        if (prevented > 0) {
            c.environmental[side] = Math.min(env, c.normal[side] + c.aggravated[side]);
            g.log(g.name(m) + ": " + prevented + " damage prevented (" + g.name(cap.source()) + ")");
        }
    }

    private static List<Integer> strikeSources(Game g, int m) {
        List<Integer> out = new ArrayList<>();
        out.add(m);
        boolean noEquipment = Statics.has(g, "cannot_use_equipment", m); // Form of the Bat
        boolean noMelee = Statics.has(g, "cannot_use_melee_weapons", m); // Erosion
        boolean noWeapons = Statics.has(g, "cannot_use_weapons", m); // Count Germaine
        for (int on : g.card(m).attached) {
            if (Statics.has(g, "unusable_equipment", on) || noMelee && g.program(on).tags().contains("melee")
                    || noWeapons && g.program(on).tags().contains("weapon")) {
                continue; // "during the first round of this combat, that weapon cannot be used" (Gift of Bellona [VAL])
            }
            if (!noEquipment || !CardRegistry.is(g.program(on), CardType.EQUIPMENT)
                    && !g.program(on).tags().contains("represents_equipment")) {
                out.add(on);
            }
        }
        // "this blocking vampire can strike: ..." for the combat (Veiled Sight [CHI]): the card's own strike
        for (Statics.Effect e : Statics.of(g, "strikes_from")) {
            if (e.minion() == m && e.value() instanceof Integer card && !out.contains(card)) {
                out.add(card);
            }
        }
        return out;
    }

    private static List<Ir.Strike> strikes(Game g, int src) {
        Ir.CardProgram p = g.find(src).orElse(null);
        if (p == null || p.modes().isEmpty()) {
            return List.of();
        }
        return p.modes().get(Math.min(g.card(src).mode, p.modes().size() - 1)).strikes();
    }

    static Ir.Strike strikeOf(Game g, String desc) {
        String[] f = desc.split(":");
        if (f[0].equals("card")) {
            return g.program(Integer.parseInt(f[1])).modes().get(Integer.parseInt(f[2])).strikes().get(Integer.parseInt(f[3]));
        }
        return strikes(g, Integer.parseInt(f[1])).get(Integer.parseInt(f[2]));
    }

    /**
     * A strike card played from hand that is still in its "as played" window: it is replaced (or held by its "do not
     * replace until") once the window is over, so the hand rule must not draw for it meanwhile.
     */
    boolean replacementOwed(Game g, int seat) {
        String desc = pendingStrike != null ? pendingStrike : pendingManeuver;
        if (desc == null || pendingSeat != seat) {
            return false;
        }
        int card = pendingStrike != null ? sourceCard(desc) : Integer.parseInt(desc.split(":")[1]);
        return !g.card(card).fromStore;
    }

    static int sourceCard(String desc) {
        return Integer.parseInt(desc.split(":")[1]);
    }

    private List<Question.Option> strikeOptions(Game g, CombatState c, int side) {
        int m = minion(side);
        int seat = g.controller(m);
        List<Question.Option> out = new ArrayList<>();
        if (Statics.has(g, "cannot_strike", m)) {
            return out; // no strike at all, not even a hand strike (One With the Land [PRO])
        }
        String committed = additionalPair ? null : c.committed[side]; // any strike for an additional one (p. 30)
        if (committed != null) {
            // a maneuver from a strike chose the strike; if it cannot be used now, no strike at all (FAQ p. 47)
            if (strikeUsable(g, c, m, committed)) {
                out.add(Question.Option.of("strike:" + committed, label(g, committed)));
            }
            // committed to a gun by its maneuver, the minion may shoot it with a card that uses a ranged weapon strike
            // (Projectile, LSJ 20050304); to a melee weapon, with a card that uses a melee weapon strike (Blessed Blade
            // after Blade of Bellona's maneuver, ANK 20180704)
            boolean gun = committed.startsWith("on:") && Prims.rangedStrike(g, sourceCard(committed)) != null;
            boolean melee = committed.startsWith("on:") && Prims.meleeStrike(g, sourceCard(committed)) != null;
            if (gun || melee) {
                for (int card : g.playable(seat)) {
                    Ir.CardProgram program = g.find(card).orElse(null);
                    if (program == null || !CardRegistry.is(program, CardType.COMBAT)) {
                        continue;
                    }
                    for (int i = 0; i < program.modes().size(); i++) {
                        List<Ir.Strike> ss = program.modes().get(i).strikes();
                        for (int j = 0; j < ss.size(); j++) {
                            String desc = "card:" + card + ":" + i + ":" + j;
                            if (Prims.invokes(ss.get(j).play().effect(), "weapon_strike").stream().anyMatch(inv -> inv.args().size() > 2
                                    && inv.args().get(2) != null ? gun : melee) && strikeUsable(g, c, m, desc)) {
                                out.add(Question.Option.of("strike:" + desc, label(g, desc)));
                            }
                        }
                    }
                }
            }
            // an effect that lets it not strike, or adds a cost to its strike (Imprison, Dam the Heart's River [QUI]),
            // arriving after the commitment releases it: it may choose not to strike (LSJ 20071017, ENGINE-CONV-012)
            int since = c.committedLasting[side];
            if (since >= 0 && (Statics.has(g, "strike_tax", m) || Statics.has(g, "may_decline_strike", m))
                    && g.lastingAlive().stream().anyMatch(l -> l.id() >= since && (Prims.contains(l.body(), "strike_tax")
                    || Prims.contains(l.body(), "may_decline_strike")))) {
                out.add(Question.Option.of("nostrike", "no strike"));
            }
            // the committed strike, a gun's, may still be aimed at a retainer (Bestial Vengeance's Raven Spy)
            atRetainers(g, c, m, out);
            return out;
        }
        Set<String> seen = new HashSet<>();
        for (int card : g.playable(seat)) {
            Ir.CardProgram program = g.find(card).orElse(null);
            if (program == null || !CardRegistry.is(program, CardType.COMBAT) || fromPlayOnly(program)) {
                continue;
            }
            for (int i = 0; i < program.modes().size(); i++) {
                Ir.ModeProgram mode = program.modes().get(i);
                if (givesStrike(mode)) {
                    continue;
                }
                for (int j = 0; j < mode.strikes().size(); j++) {
                    String desc = "card:" + card + ":" + i + ":" + j;
                    if (seen.add(program.id() + ":" + i + ":" + j) && strikeUsable(g, c, m, desc)) {
                        out.add(Question.Option.of("strike:" + desc, label(g, desc)));
                    }
                }
            }
        }
        for (int src : strikeSources(g, m)) {
            List<Ir.Strike> strikes = strikes(g, src);
            for (int j = 0; j < strikes.size(); j++) {
                String desc = "on:" + src + ":" + j;
                if (strikeUsable(g, c, m, desc)) {
                    out.add(Question.Option.of("strike:" + desc, label(g, desc)));
                }
            }
        }
        // at long range a ranged strike may target a retainer of the opposing minion instead, announced as the strike
        // is (Rulebook p. 33)
        atRetainers(g, c, m, out);
        // the hand strike is the default (p. 30): the pass option, so with nothing else nothing is asked
        if (Statics.has(g, "strikes_only_dodge_or_end", m)) {
            // "cannot strike except to dodge or end combat" (Tangine): no hand strike, and she need not strike
            if (!out.isEmpty()) {
                out.add(Question.Option.of("nostrike", "no strike"));
            }
        } else {
            out.add(Question.Option.pass("hand strike"));
        }
        if (Statics.has(g, "may_decline_strike", m) && !Statics.has(g, "strikes_only_dodge_or_end", m)) {
            // "may choose not to strike during the Choose Strike step" (Putrefaction [THN]); not for a minion committed
            // to a strike before, which returned above (ENGINE-CONV-012)
            out.add(Question.Option.of("nostrike", "no strike"));
        }
        // "each strike the bearer makes at close range must be with this weapon if possible" (Sword of Troile)
        if (!c.longRange) {
            for (Statics.Effect e : Statics.of(g, "must_strike_with")) {
                if (e.minion() != m) {
                    continue;
                }
                String w = "on:" + e.target() + ":";
                if (out.stream().anyMatch(o -> o.id().startsWith("strike:" + w))) {
                    out.removeIf(o -> !o.id().startsWith("strike:" + w));
                }
            }
        }
        if (additionalPair && c.gunOnly[side] >= 0) {
            String w = "strike:on:" + c.gunOnly[side] + ":";
            out.removeIf(o -> !o.id().startsWith(w)); // only usable to strike with this gun (Caseless Rounds)
        }
        if (additionalPair && c.dodgeOnly[side]) {
            // "1 additional strike: dodge" (Wind Dance [THA]): only a dodge
            out.removeIf(o -> !o.id().startsWith("strike:") || !Prims.contains(strikeOf(g, o.id().substring(7)).play().effect(), "dodge"));
        }
        if (additionalPair && c.disciplineOnly[side] != null) {
            // "only usable to strike with a strike that requires Thaumaturgy" (Valerius Maior)
            String want = c.disciplineOnly[side];
            out.removeIf(o -> !o.pass() && (!o.id().startsWith("strike:card:") || !strikeRequires(g, o.id().substring(7), want)));
        }
        if (additionalPair && c.handOnly[side]) {
            // "an additional strike this round, only usable to make a hand strike" (Devil-Channel: Back)
            out.removeIf(o -> !o.pass() && (!o.id().startsWith("strike:")
                    || !Prims.contains(strikeOf(g, o.id().substring(7)).play().effect(), "hand_strike")));
        }
        return out;
    }

    /** The strike card's mode requires the Discipline. */
    private static boolean strikeRequires(Game g, String desc, String discipline) {
        String[] f = desc.split(":");
        Ir.CardProgram p = g.program(Integer.parseInt(f[1]));
        int mode = Integer.parseInt(f[2]);
        return mode < p.modes().size() && p.modes().get(mode).selector().disciplines().stream()
                .anyMatch(l -> l.discipline().name().equals(discipline));
    }

    /** A hand strike or a melee weapon's strike (Inflict). */
    private boolean handOrMelee(Game g, String desc) {
        if (desc == null) {
            return false;
        }
        if (desc.equals("hand")) {
            return true;
        }
        if (desc.startsWith("on:")) {
            int w = sourceCard(desc);
            Ir.CardProgram p = g.program(w);
            return p.tags().contains("melee") || p.tags().contains("weapon") && Prims.rangedStrike(g, w) == null;
        }
        try {
            return Prims.contains(strikeOf(g, desc).play().effect(), "hand_strike");
        } catch (RuntimeException ex) {
            return false;
        }
    }

    /** The extra blood or life a strike costs the minion (Imprison: all but strikes to end combat). */
    /** The strikes of {@code out} that may instead be aimed at a retainer of the opposing minion, at long range (p. 33). */
    private void atRetainers(Game g, CombatState c, int m, List<Question.Option> out) {
        if (!c.longRange) {
            return;
        }
        int foe = g.combat.opponent(m);
        List<Question.Option> atRetainers = new ArrayList<>();
        for (int r : g.card(foe).attached) {
            if (!CardRegistry.is(g.program(r), CardType.RETAINER)) {
                continue;
            }
            for (Question.Option o : out) {
                if (!o.id().startsWith("strike:")) {
                    continue;
                }
                String desc = o.id().substring("strike:".length());
                Ir.Strike s = strikeOf(g, desc);
                if (!CombatTask.ranged(s.range()) || Prims.contains(s.play().effect(), "dodge") || combatEnds(s.play().effect())) {
                    continue;
                }
                int was = c.strikeAt[c.side(m)];
                c.strikeAt[c.side(m)] = r;
                try {
                    if (strikeUsable(g, c, m, desc)) {
                        atRetainers.add(Question.Option.of(o.id() + "@" + r, o.label() + " at " + g.name(r)));
                    }
                } finally {
                    c.strikeAt[c.side(m)] = was;
                }
            }
        }
        out.addAll(atRetainers);
    }

    private int strikeTax(Game g, int m, String desc) {
        if (desc.startsWith("card:")) {
            return 0; // a strike card's: part of its cost (CardPlays.bloodCost)
        }
        int tax = 0;
        // "strikes against Lucian cost an additional blood or life", a strike to end combat too (LSJ 20031118), not one
        // aimed at a retainer on him (LSJ 20090528-2)
        if (!desc.contains("@") && g.combat != null) {
            for (Statics.Effect e : Statics.of(g, "strike_cost")) {
                if (e.minion() == m && e.target() >= 0 && g.combat.opponent(m) == e.target()) {
                    tax += e.amount();
                }
            }
        }
        int imprison = 0;
        for (Statics.Effect e : Statics.of(g, "strike_tax")) {
            if (e.minion() == m) {
                imprison += e.amount();
            }
        }
        if (imprison > 0 && !desc.equals("hand")) {
            String plain = desc.contains("@") ? desc.substring(0, desc.indexOf('@')) : desc;
            try {
                if (combatEnds(strikeOf(g, plain).play().effect())) {
                    return tax;
                }
            } catch (RuntimeException ex) {
                return tax + imprison;
            }
        }
        return tax + imprison;
    }

    private boolean strikeUsable(Game g, CombatState c, int m, String desc) {
        // "cannot strike except to dodge or end combat" (Tangine against a Salubri)
        boolean onlyDodgeOrEnd = Statics.has(g, "strikes_only_dodge_or_end", m);
        if (strikeTax(g, m, desc) > g.card(m).counters) {
            return false; // Imprison's extra blood or life can't be paid
        }
        if (desc.equals("hand")) {
            return !onlyDodgeOrEnd;
        }
        try {
            Ir.Strike s = strikeOf(g, desc);
            Prims.check(s.play().effect());
            if (!rangeOk(g, c, desc)) {
                return false;
            }
            // "cannot strike: combat ends" (Dr. John Dee); "strikes that are not hand strikes cannot be used" (Immortal
            // Grapple): a strike that is a hand strike (Soulgrinder, Decapitate's hand strike) still can, but not one
            // that is a dodge too (Stutter-Step [CEL], LSJ 20010919)
            if (onlyDodgeOrEnd && !Prims.contains(s.play().effect(), "dodge") && !combatEnds(s.play().effect())) {
                return false;
            }
            if (ranged(s.range()) && Statics.has(g, "cannot_use_ranged_strikes", m)) {
                return false; // "cannot ... use ranged strikes" (Shadowed Eyes)
            }
            if (Prims.contains(s.play().effect(), "dodge") && Statics.has(g, "cannot_dodge", m)) {
                return false; // "the opposing minion cannot dodge this round" (Skin Trap)
            }
            if (combatEnds(s.play().effect()) && Statics.has(g, "cannot_use_combat_ends", m)
                    || !Statics.of(g, "only_hand_strikes").isEmpty() && (!Prims.contains(s.play().effect(), "hand_strike")
                            || Prims.contains(s.play().effect(), "dodge"))) {
                return false;
            }
            int src = sourceCard(desc);
            int seat = g.controller(m);
            if (desc.startsWith("card:") && Statics.has(g, "cannot_play_strike_cards", m)) {
                return false; // "cannot play strike cards" (Thoughts Betrayed [DOM]): a weapon's strike is still usable
            }
            if (desc.startsWith("on:") && !CardPlays.empty(s.play().cost())) {
                // a strike that costs something (the unnamed: "can burn 1 blood to strike"): payable
                Prims.check(s.play().cost());
                if (!Abilities.payable(g, s.play().cost(), strikeEnv(g, m, src))) {
                    return false;
                }
            }
            if (desc.startsWith("card:") && !c.strikeCards.contains(src)) {
                int index = Integer.parseInt(desc.split(":")[2]);
                Ir.CardProgram program = g.program(src).as(index);
                Ir.ModeProgram mode = program.modes().get(index);
                if (mode.selector().type() != null && mode.selector().type() != CardType.COMBAT
                        || !CardPlays.meetsRequirements(g, seat, program, mode, m)
                        || CardPlays.bloodCost(g, program, index, m, strikeX(program), strikeCardCost(g, m))
                        > g.card(m).counters
                        || !Imbued.canPay(g, program, m, -1)
                        || program.traits().requirement() != null && mode.play().requires() == null
                        || !allows(g, seat, program, index, strikeCardEnv(g, m, src))) {
                    return false;
                }
            }
            Map<String, Object> env = strikeEnv(g, m, src);
            // a card's limited additional strike keeps the card from being played (Dust Up, ANK 20220204); a weapon may
            // still strike again, its additional strike simply not given (Kpist m/45)
            if (desc.startsWith("card:") && !additionalOk(g, s.play().effect(), m)) {
                return false;
            }
            // a strike with a target needs one: no "steal equipment as a strike" with nothing to steal (RTR 19980928)
            if (!s.play().targets().isEmpty() && !Choices.targetsExist(g, s.play().targets(), 0, env)) {
                return false;
            }
            return (s.play().condition() == null || Eval.bool(g, s.play().condition(), env))
                    && (s.play().requires() == null || Eval.bool(g, s.play().requires(), env))
                    && Abilities.limitsOk(g, s.play().limits(), env, src, 1000 + Integer.parseInt(desc.split(":")[desc.startsWith("card:") ? 3 : 2]), seat);
        } catch (RuntimeException e) {
            g.leaveOut(e, sourceCard(desc));
            return false;
        }
    }

    /**
     * Ranged strikes, dodges and combat-ends strikes work at any range; the rest only at close range (p. 30). A strike
     * that says it is only usable at close range ({@code range close}) is close range only, a dodge too.
     */
    /** A ranged strike: "R" damage, usable at either range, or a ranged strike only usable at long range. */
    static boolean ranged(String range) {
        return "ranged".equals(range) || "long".equals(range);
    }

    static boolean rangeOk(Game g, CombatState c, String desc) {
        if (!c.longRange) {
            // "only usable at long range" (Death of the Drum, Spike-Thrower: range long)
            return desc.equals("hand") || !"long".equals(strikeOf(g, desc).range());
        }
        if (desc.equals("hand")) {
            return false;
        }
        Ir.Strike s = strikeOf(g, desc);
        if ("any".equals(s.range())) {
            return true; // usable at either range, not a ranged strike (Nightstick's prevention, ANK 20260522)
        }
        if (s.range() != null) {
            return ranged(s.range());
        }
        return combatEnds(s.play().effect()) || Prims.contains(s.play().effect(), "dodge");
    }

    /**
     * The side's declared strike inflicts aggravated damage as declared (Rötschreck reads it before anything changes it:
     * a dodge, a combat-ends strike, aggravated damage treated as normal; LSJ 20011005, ANK 20200130-1).
     */
    /** The side's strike cannot be dodged by a static (Shadow Feint; Elihu's melee weapon strikes). */
    static boolean undodgeable(Game g, int side) {
        int m = g.combat.minions[side];
        for (Statics.Effect e : Statics.of(g, "undodgeable_strikes")) {
            if (e.minion() == m) {
                if (e.except() == null) {
                    return true;
                }
                int w = strikeWeapon(g, g.combat, side);
                if (w >= 0 && Prims.meleeStrike(g, w) != null) {
                    return true;
                }
            }
        }
        return false;
    }

    /** The weapon the minion's declared strike is made with, or -1 (a hand strike, a strike card, the minion's own). */
    static int strikeWeapon(Game g, CombatState c, int side) {
        String d = c.declared[side];
        if (d == null || d.equals("hand")) {
            return -1;
        }
        int src = sourceCard(d);
        CardInstance s = g.card(src);
        return s.zone == Zone.ON_CARD && s.host == c.minions[side] && g.program(src).tags().contains("weapon") ? src : -1;
    }

    /** The declared strike is a hand strike: the default one, or a strike whose effect is a hand strike (Violet Tremain). */
    static boolean handStrike(Game g, CombatState c, int side) {
        String d = c.declared[side];
        return d != null && (d.equals("hand") || !Prims.invokes(strikeOf(g, d).play().effect(), "hand_strike").isEmpty());
    }

    static boolean declaredAggravated(Game g, CombatState c, int side) {
        String d = c.declared[side];
        int m = c.minions[side];
        if (d == null) {
            return false;
        }
        if (d.equals("hand")) {
            return Statics.has(g, "aggravated_hand_strikes", m);
        }
        Ir.Effect e = strikeOf(g, d).play().effect();
        return Prims.invokes(e, "damage").stream().anyMatch(inv -> inv.args().size() > 2
                && inv.args().get(2) instanceof Ir.Const k && Boolean.TRUE.equals(k.value()))
                || !Prims.invokes(e, "hand_strike").isEmpty() && Statics.has(g, "aggravated_hand_strikes", m);
    }

    private static String label(Game g, String desc) {
        if (desc.equals("hand")) {
            return "hand strike";
        }
        Ir.Strike s = strikeOf(g, desc);
        int src = sourceCard(desc);
        if (desc.startsWith("card:")) {
            Ir.ModeProgram mode = g.program(src).modes().get(Integer.parseInt(desc.split(":")[2]));
            // a draft effect is named, as the card can have a strike of its own (Quick Jab)
            String sel = mode.traits() != null ? CardPlays.selector(mode) : String.join("", mode.selector().disciplines().stream().map(DisciplineLevel::toString).toList());
            return "strike with " + g.name(src) + (sel.isEmpty() ? "" : " " + sel);
        }
        return g.name(src) + ": " + (s.label() == null ? "strike" : s.label());
    }

    /**
     * A card whose effect includes a limited additional strike can't be played once the minion has used its limited
     * source this round, even for its other parts (p. 31; Dust Up, ANK 20220204).
     */
    private static boolean additionalOk(Game g, Ir.Effect e, int minion) {
        if (minion >= 0 && Statics.has(g, "no_additional_strikes", minion) && Prims.contains(e, "additional_strike")) {
            return false; // "cannot use any additional strikes": not even for the card's other effect (G00137, LSJ 20011214-5)
        }
        CombatState c = g.combat;
        int side = c == null ? -1 : c.side(minion);
        if (side >= 0 && c.declared[side] != null && !c.declared[side].equals("hand") && Prims.contains(e, "additional_strike")
                && Prims.contains(strikeOf(g, c.declared[side]).play().effect(), "no_additional_strikes")) {
            return false; // the strike chosen says so, from its choice (Stutter-Step [CEL])
        }
        return side < 0 || !c.limitedAdditional[side] || Prims.invokes(e, "additional_strike").stream()
                .noneMatch(inv -> inv.args().size() > 2 && inv.args().get(2) instanceof Ir.Const k && Boolean.TRUE.equals(k.value()));
    }

    /** A combat-ends strike: it ends combat as it resolves, not "after the resolution" (Anesthetic Touch). */
    static boolean combatEnds(Ir.Effect e) {
        return Prims.invokes(e, "end_combat").stream().anyMatch(inv -> !afterResolution(inv));
    }

    static boolean afterResolution(Ir.Invoke inv) {
        return inv.args().size() > 1 && inv.args().get(1) instanceof Ir.Const k && Boolean.TRUE.equals(k.value());
    }

    /** "Combat ends immediately after this strike resolves, unless it is dodged" (Autonomic Mastery [DOM]). */
    static boolean unlessDodged(Ir.Invoke inv) {
        return inv.args().size() > 3 && inv.args().get(3) instanceof Ir.Const k && Boolean.TRUE.equals(k.value());
    }

    /** The side's strike has first strike: from its card, or every strike of the minion (Muddled Vampire Hunter). */
    private boolean firstStrike(Game g, int side) {
        String desc = strike(side);
        if (desc != null && g.combat != null) {
            for (Statics.Effect e : Statics.of(g, "first_strike")) {
                if (e.minion() != g.combat.minions[side]) {
                    continue;
                }
                // "first strike with hand and melee weapon strikes" (Veil of Silence)
                int w = strikeWeapon(g, g.combat, side);
                if (e.except() == null || "gun".equals(e.except()) && w >= 0 && g.program(w).tags().contains("gun")
                        || "hand_melee".equals(e.except()) && (handStrike(g, g.combat, side)
                        || w >= 0 && g.program(w).tags().contains("melee"))) {
                    return true;
                }
            }
        }
        return firstStrike(g, desc);
    }

    private static boolean firstStrike(Game g, String desc) {
        return strikeTagged(g, desc, "first_strike");
    }

    /** The strike's card, or its mode, has the tag (first_strike; undodgeable: Scorpion Sting [ANI]). */
    private static boolean strikeTagged(Game g, String desc, String tag) {
        if (desc == null || desc.equals("hand")) {
            return false;
        }
        int src = sourceCard(desc);
        Ir.CardProgram p = g.program(src);
        if (p.tags().contains(tag)) {
            return true;
        }
        // one strike of several labelled "... with first strike" (Talith: "strike: burn weapon with first strike")
        if (tag.equals("first_strike") && (!desc.startsWith("card:") || desc.split(":").length > 3)) {
            Ir.Strike st = strikeOf(g, desc);
            if (st.label() != null && st.label().endsWith("with first strike")) {
                return true;
            }
        }
        int mode = desc.startsWith("card:") ? Integer.parseInt(desc.split(":")[2]) : Math.min(g.card(src).mode, p.modes().size() - 1);
        return p.modes().get(mode).tags().contains(tag);
    }

    /** The side's strike is a strike of a card on the minion that is no longer on it (Rulebook p. 34). */
    private boolean weaponGone(Game g, int side) {
        String desc = strike(side);
        if (desc == null || !desc.startsWith("on:")) {
            return false;
        }
        int src = sourceCard(desc);
        if (src == minion(side)) {
            return false; // the minion's own strike (Moise Kasavubu)
        }
        CardInstance w = g.card(src);
        // equipment only: a strike card held on the minion for its round (Improvised Tactics, Veiled Sight) is no weapon
        // one borrowed from the opposing minion (Meat Hook, Kaymakli Fragment: strikes_from) stays on its bearer
        boolean borrowed = Statics.of(g, "strikes_from").stream().anyMatch(e -> e.minion() == minion(side)
                && e.value() instanceof Integer card && card == src);
        return CardRegistry.is(g.program(src), CardType.EQUIPMENT) && (w.zone != Zone.ON_CARD || w.host != minion(side) && !borrowed);
    }

    private boolean inGroup(Game g, int side) {
        String s = strike(side);
        if (s == null || !s.equals("hand") && combatEnds(strikeOf(g, s).play().effect())) {
            return false;
        }
        boolean alone = firstStrike(g, side) && !firstStrike(g, 1 - side);
        if (group == 1 && !alone && !dodges(g, s) && Statics.has(g, "cannot_strike", minion(side))) {
            // a first strike made the minion unable to strike this round (Pounce): its strike chosen already
            // doesn't resolve, a dodge excepted (LSJ 20011214, LSJ 20020624)
            return false;
        }
        return group == 0 ? alone : !alone;
    }

    private static boolean dodges(Game g, String desc) {
        return desc != null && !desc.equals("hand") && Prims.contains(strikeOf(g, desc).play().effect(), "dodge");
    }

    /**
     * The Ghoul Retainers on a combatant whose employer holds a weapon it did not strike with this round, usable at the
     * range: their employer's controller chooses its 1 damage or that weapon (LSJ 20080210). One question at a time,
     * the answers kept in {@link #ghoulChoices}.
     */
    private Question ghoulQuestion(Game g) {
        CombatState c = g.combat;
        String done = ghoulAsked == null ? "" : ghoulAsked;
        for (int side = 0; side < 2; side++) {
            int employer = minion(side);
            if (!ready(g, employer)) {
                continue;
            }
            for (int ghoul : g.card(employer).attached()) {
                if (!g.program(ghoul).tags().contains("ghoul_weapon") || (";" + done).contains(";" + ghoul + ";")) {
                    continue;
                }
                List<Question.Option> options = new ArrayList<>();
                for (int w : g.card(employer).attached()) {
                    if (!g.program(w).tags().contains("weapon") || strikes(g, w).isEmpty()) {
                        continue;
                    }
                    String desc = "on:" + w + ":0";
                    String own = strike(side);
                    if (own != null && own.startsWith("on:" + w + ":") || !rangeOk(g, c, desc)) {
                        continue;
                    }
                    options.add(Question.Option.of("ghoul:" + ghoul + ":" + desc, g.name(ghoul) + " uses " + g.name(w)));
                }
                if (!options.isEmpty()) {
                    pendingGhoul = ghoul;
                    options.add(Question.Option.pass(g.name(ghoul) + " inflicts 1 damage"));
                    return new Question(g.controller(employer), "combat.ghoul", g.name(ghoul) + " at strike resolution", options, false);
                }
            }
        }
        // "this retainer burns a weapon controlled by the opposing minion or inflicts 1 damage" (Duma Rafiki): its
        // employer's controller chooses
        for (Statics.Effect e : Statics.of(g, "damage_at_strike_resolution")) {
            if (!"burn_weapon".equals(e.by()) || e.source() < 0 || (";" + done).contains(";" + e.source() + ";")
                    || c.side(e.minion()) < 0 || !ready(g, e.minion())) {
                continue;
            }
            List<Question.Option> options = new ArrayList<>();
            for (int w : g.card(e.minion()).attached()) {
                if (g.program(w).tags().contains("weapon")) {
                    options.add(Question.Option.of("ghoul:" + e.source() + ":burn:" + w, g.name(e.source()) + " burns " + g.name(w)));
                }
            }
            if (!options.isEmpty()) {
                pendingGhoul = e.source();
                options.add(Question.Option.pass(g.name(e.source()) + " inflicts " + e.amount() + " damage"));
                return new Question(g.controller(e.source()), "combat.ghoul", g.name(e.source()) + " at strike resolution", options, false);
            }
        }
        return null;
    }

    /** The side's strike begins a new combat (Blissful Agony [VAL]). */
    private boolean startsCombat(Game g, int side) {
        String s = strike(side);
        if (s == null || s.equals("hand")) {
            return false;
        }
        try {
            Ir.Effect e = strikeOf(g, s).play().effect();
            return combatEnds(e) && Prims.contains(e, "enter_combat");
        } catch (RuntimeException e) {
            return false;
        }
    }

    private boolean nullifiesWeapons(Game g, int side) {
        String s = strike(side);
        if (s == null || s.equals("hand") || !s.startsWith("card:")) {
            return false;
        }
        try {
            return !Prims.invokes(strikeOf(g, s).play().effect(), "weapon_strikes_no_damage").isEmpty();
        } catch (RuntimeException e) {
            return false;
        }
    }

    /**
     * "For each strike made against this vampire, flip a coin. If it's tails, the strike has no effect on this vampire.
     * This lasts until heads is flipped or combat ends" (Gemini's Mirror [OBF]): a tails protects as a dodge would, the
     * vampire only (LSJ 20031118). Flipped once for each strike against it.
     */
    private static boolean mirrorTails(Game g, CombatState c, int target) {
        if (c.mirrorOff.contains(target) || !Statics.has(g, "coin_dodge", target)) {
            return false;
        }
        boolean heads = g.rng.nextInt(2) == 0;
        g.log("Gemini's Mirror: the coin comes up " + (heads ? "heads" : "tails"));
        if (heads) {
            c.mirrorOff.add(target);
        }
        return !heads;
    }

    private void resolveStrike(Game g, CombatState c, int side) {
        String s = strike(side);
        int m = minion(side);
        if (s != null && mirrorTails(g, c, minion(1 - side))) {
            if (!s.equals("hand") && Prims.invokes(strikeOf(g, s).play().effect(), "end_combat").stream().anyMatch(CombatTask::afterResolution)) {
                c.endAfterResolution = true;
            }
            g.log(g.name(m) + "'s strike has no effect on " + g.name(minion(1 - side)));
            return;
        }
        // a dodge protects from the effects of the opposing strike, but combat still ends after its resolution (LSJ 20011210-2)
        // "this strike cannot be dodged" (Scorpion Sting [ANI])
        // "this vampire's strikes cannot be dodged this round" (Shadow Feint [CEL][OBF])
        if (dodges(g, strike(1 - side)) && !strikeTagged(g, s, "undodgeable") && !undodgeable(g, side)
                && c.strikeAt[side] < 0) { // a strike at a retainer is not at the dodging minion
            if (!s.equals("hand") && Prims.invokes(strikeOf(g, s).play().effect(), "end_combat").stream()
                    .anyMatch(inv -> afterResolution(inv) && !unlessDodged(inv))) {
                c.endAfterResolution = true;
            }
            g.log(g.name(minion(1 - side)) + " dodges " + g.name(m) + "'s strike");
            if (strikeTagged(g, s, "dodged_backlash")) {
                // "if this strike is dodged, this striking minion takes 1 damage during strike resolution and the
                // opposing minion gets an optional press" (Pounce): environmental damage (LSJ 19970801)
                c.normal[side] += 1;
                c.environmental[side] += 1;
                c.optionalPresses[1 - side] += 1;
                g.log(g.name(m) + " takes 1 damage, its strike dodged");
            }
            // the strike's environmental damage to its own striker still comes (Breath of the Dragon at close range,
            // LSJ 19970801): the dodge protects the dodging minion only; the rest of the strike does nothing
            if (!s.equals("hand") && (Prims.invokes(strikeOf(g, s).play().effect(), "damage").stream()
                    .anyMatch(i -> i.args().size() > 4 && i.args().get(4) != null)
                    || !Prims.invokes(strikeOf(g, s).play().effect(), "burn").isEmpty())) {
                g.push(strikeTask(g, side, s, strikeOf(g, s).play().effect(), true));
            }
            return;
        }
        if (s.equals("hand")) {
            int at = c.strikeAt[side];
            if (!c.longRange && at >= 0 && g.card(at).zone == Zone.ON_CARD && g.card(at).host == minion(1 - side)) {
                // a hand strike aimed at a retainer of the opposing minion (Target Retainer)
                Prims.damageRetainer(g, at, g.strength(m), Statics.has(g, "aggravated_hand_strikes", m), m);
                return;
            }
            if (!c.longRange) {
                int amount = Prims.capDamage(g, c.minions[1 - side], Math.max(0, g.strength(m) + Prims.strikeBonus(g, c, m, Map.of(), true)
                        - Prims.reduction(g, c, 1 - side, Map.of("this", new Eval.CardRef(m)))));
                if (Statics.has(g, "aggravated_hand_strikes", m)) {
                    c.aggravated[1 - side] += amount; // "damage from this vampire's hand strikes is aggravated"
                } else {
                    c.normal[1 - side] += amount;
                }
                c.fromStrike[1 - side] = true;
            }
            return;
        }
        g.push(strikeTask(g, side, s));
    }

    private EffectTask strikeTask(Game g, int side, String s) {
        return strikeTask(g, side, s, strikeOf(g, s).play().effect());
    }

    private EffectTask strikeTask(Game g, int side, String s, Ir.Effect effect) {
        return strikeTask(g, side, s, effect, false);
    }

    private EffectTask strikeTask(Game g, int side, String s, Ir.Effect effect, boolean dodged) {
        return strikeTask(g, side, s, effect, dodged, false);
    }

    private EffectTask strikeTask(Game g, int side, String s, Ir.Effect effect, boolean dodged, boolean ghoul) {
        int m = minion(side);
        int src = sourceCard(s);
        Map<String, Object> env = strikeEnv(g, m, src);
        Ir.CardProgram p = g.program(src);
        env.put("$weapon", s.startsWith("on:") && p.tags().contains("weapon") ? src : -1);
        env.put("$strike", true);
        env.put("$ranged", CombatTask.ranged(strikeOf(g, s).range()));
        if (dodged) {
            env.put("$dodged", true);
        }
        if (ghoul) {
            env.put("$ghoul", true); // a Ghoul Retainer's use of the weapon: no strike (LSJ 20080210)
        }
        return new EffectTask(effect, env, g.controller(m), src);
    }

    static Map<String, Object> strikeEnv(Game g, int m, int src) {
        Map<String, Object> env = new HashMap<>(g.card(src).bindings);
        env.put("this", new Eval.CardRef(m));
        env.put("you", new Eval.Meth(g.controller(m)));
        env.put("self", new Eval.CardRef(src));
        if (g.card(src).zone == Zone.ON_CARD) {
            env.put("bearer", new Eval.CardRef(g.card(src).host));
        }
        if (g.combat != null) {
            env.put("combat", new Eval.CombatRef());
        }
        if (g.combat != null && g.combat.side(m) >= 0) {
            int at = g.combat.strikeAt[g.combat.side(m)];
            // a ranged strike at a retainer of the opposing minion is aimed at it (Rulebook p. 33)
            env.put("opponent", new Eval.CardRef(at >= 0 && g.card(at).zone == Zone.ON_CARD
                    && g.card(at).host == g.combat.opponent(m) ? at : g.combat.opponent(m)));
        }
        if (g.action != null) {
            env.put("action", new Eval.ActionRef());
        }
        return env;
    }

    // ---- damage resolution ------------------------------------------------------------------------------------------

    /**
     * Mend step (p. 31): a vampire burns 1 blood per point of normal damage, and is wounded by what it cannot mend.
     * Aggravated damage cannot be mended: it wounds, and each point on a wounded vampire costs 1 blood or it is
     * burned (p. 32). A wounded vampire goes to torpor after all the damage. Allies burn 1 life per point, aggravated
     * or not, and are burned at 0 life.
     */
    static void mend(Game g, int m, int normal, int aggravated) {
        if (wounds(g, m, normal, aggravated)) {
            g.log(g.name(m) + " is wounded and goes to torpor");
            g.sendToTorpor(m);
        }
    }

    /**
     * Damage resolution's mend step for one minion: true if the vampire is wounded and goes to torpor, which the caller
     * does (in combat, after the torpor_replacement window: Decapitate [POT]). A minion burned here is recorded on the
     * combat ("being burned").
     */
    /**
     * The mend step with blood burned elsewhere for it (Brother's Blood): that blood is used first, as if it were the
     * victim's, then the victim's own; whatever of it is not needed is lost.
     */
    /**
     * "Vampires must spend twice the normal amount of blood to heal the damage from this weapon's strikes" (Sword of
     * Nuln, tag double_mend): the weapon's normal damage counts twice at the mend step.
     */
    private static boolean mendDoubled(Game g, CombatState c, int side, int m, int foe) {
        boolean doubled = foe >= 0 && g.isVampire(m) && g.inPlayNow(foe) && g.program(foe).tags().contains("double_mend");
        // aggravated damage is not mended by default, so not doubled; a vampire that can heal it pays twice (Repair the
        // Undead Flesh, LSJ 20031219), the weapon's damage made aggravated too (Dawn Operation)
        boolean aggravatedAll = g.combat != null && Statics.has(g, "aggravated_combat_damage", -1);
        int extra = doubled && !aggravatedAll ? Math.max(0, c.normal[side] - c.environmental[side]) : 0;
        // "can heal 2 non-aggravated damage for each blood counter he or she burns" (Regenerative Blood)
        if (g.isVampire(m) && Statics.has(g, "mends_two_per_blood", m)) {
            extra -= (c.normal[side] + extra) / 2;
        }
        c.normal[side] += extra;
        c.aggravatedMendFactor = doubled ? 2 : 1;
        try {
            return mendWithCredit(g, c, side, m);
        } finally {
            c.normal[side] -= extra;
            c.aggravatedMendFactor = 1;
        }
    }

    private static boolean mendWithCredit(Game g, CombatState c, int side, int m) {
        int credit = c.mendCredit[side];
        if (credit <= 0 || !g.isVampire(m)) {
            return wounds(g, m, c.normal[side], c.aggravated[side]);
        }
        CardInstance v = g.card(m);
        int before = v.counters;
        v.counters += credit;
        boolean wounded = wounds(g, m, c.normal[side], c.aggravated[side]);
        int consumed = before + credit - v.counters;
        int fromCredit = Math.min(credit, consumed);
        if (Game.inPlay(v.zone)) {
            v.counters = before - (consumed - fromCredit);
        }
        if (fromCredit > 0) {
            g.log(fromCredit + " damage to " + g.name(m) + " is mended with another's blood");
        }
        return wounded;
    }

    static boolean wounds(Game g, int m, int normal, int aggravated) {
        if (Statics.has(g, "immune_to_aggravated_damage", m)) {
            aggravated = 0; // Ignore the Searing Flames [DAI]: "immune to aggravated damage this round"
        }
        if (Statics.has(g, "immune_to_normal_damage", m)) {
            normal = 0; // Ponticulus: "immune to non-aggravated damage"; again below, after aggravated damage treated as normal
        }
        // the strike's damage that stays normal whatever would make it aggravated (Psychic Assault): environmental damage
        // of the same resolution aside
        int kept = g.combat != null && g.combat.side(m) >= 0 && g.combat.neverAggravated[g.combat.side(m)]
                ? Math.max(0, normal - g.combat.environmental[g.combat.side(m)]) : 0;
        normal -= kept;
        if (g.combat != null && normal > 0 && g.isVampire(m) && Statics.has(g, "aggravated_combat_damage", -1)) {
            // "all damage inflicted on vampires during the resulting combat is aggravated" (Dawn Operation)
            aggravated += normal;
            normal = 0;
        }
        if (g.combat != null && normal > 0 && g.isVampire(m) && Statics.has(g, "aggravated_combat_damage", m)
                && g.combat.side(m) >= 0 && kept == 0) {
            // "damage inflicted on Selena by a werewolf is aggravated": the opponent's, not environmental damage (Tunnel
            // Runner's for stealing from him, RTR 19970630)
            int inflicted = Math.max(0, normal - g.combat.environmental[g.combat.side(m)]);
            aggravated += inflicted;
            normal -= inflicted;
        }
        normal += kept;
        if (aggravated > 0 && Statics.has(g, "aggravated_as_normal", m)) {
            // "treats aggravated damage as normal damage for the remainder of this round" (Skin of Night)
            normal += aggravated;
            aggravated = 0;
            if (Statics.has(g, "immune_to_normal_damage", m)) {
                normal = 0; // Ex Nihilo: aggravated damage treated as normal is normal damage (LSJ 20040120)
            }
        }
        CardInstance c = g.card(m);
        boolean persisting = g.combat != null && g.combat.persisting.contains(m) && c.zone == Zone.READY;
        if ((c.zone == Zone.TORPOR || persisting) && g.isVampire(m)) {
            // a vampire in torpor is wounded already: each point of aggravated damage burns 1 blood or burns it
            // (Rulebook p. 31; Force of Will and Daring the Dawn after its combat, two damages one after the other)
            for (int i = 0; i < aggravated; i++) {
                if (c.counters > 0) {
                    c.counters--;
                    mendBlood(g, m, 1);
                } else {
                    g.log(g.name(m) + " is burned by aggravated damage");
                    burnedInCombat(g, m);
                    return false;
                }
            }
            return false;
        }
        if (normal + aggravated <= 0 || c.zone != Zone.READY) {
            return false;
        }
        if (!g.isVampire(m)) {
            // an imbued treats aggravated damage as normal (an ally, p. 11) and is incapacitated at 0 life
            c.counters -= normal + aggravated;
            if (c.counters <= 0 && g.isImbued(m)) {
                g.incapacitate(m);
            } else if (c.counters <= 0) {
                g.log(g.name(m) + " is burned");
                burnedInCombat(g, m);
            }
            return false;
        }
        // "in combat, this vampire may heal aggravated damage by burning 3 blood per point healed" (Repair the Undead Flesh)
        int perPoint = g.combat == null ? 0 : Statics.of(g, "mend_aggravated").stream().filter(e -> e.minion() == m)
                .mapToInt(Statics.Effect::amount).min().orElse(0) * g.combat.aggravatedMendFactor;
        while (perPoint > 0 && aggravated > 0 && c.counters >= normal + perPoint) {
            c.counters -= perPoint;
            mendBlood(g, m, perPoint);
            aggravated--;
            g.log(g.name(m) + " burns " + perPoint + " blood to heal 1 aggravated damage");
        }
        int mended = Math.min(c.counters, normal);
        c.counters -= mended;
        mendBlood(g, m, mended);
        boolean wounded = mended < normal;
        for (int i = 0; i < aggravated; i++) {
            if (!wounded) {
                wounded = true;
            } else if (c.counters > 0) {
                c.counters--;
                mendBlood(g, m, 1);
            } else {
                g.log(g.name(m) + " is burned by aggravated damage");
                burnedInCombat(g, m);
                return false;
            }
        }
        return wounded;
    }

    /** Blood burned at the mend step, to mend damage or prevent destruction, counted for the round (Ossian). */
    private static void mendBlood(Game g, int m, int blood) {
        if (blood > 0 && g.combat != null && g.combat.side(m) >= 0) {
            g.combat.roundMendBlood[g.combat.side(m)] += blood;
        }
    }

    private static void burnedInCombat(Game g, int m) {
        if (g.combat != null && g.combat.deferBurns != null && g.combat.side(m) >= 0 && (g.isVampire(m) || g.isAlly(m))) {
            // a vampire burned at the mend step waits for the would_burn window (Reform Body), an ally too (Left for Dead)
            if (!g.combat.deferBurns.contains(m)) {
                g.combat.deferBurns.add(m);
            }
            return;
        }
        int opp = g.combat != null && g.combat.side(m) >= 0 ? g.combat.opponent(m) : -1;
        if (g.combat != null && g.combat.side(m) >= 0) {
            g.combat.burned.add(m);
        }
        g.burn(m);
        // a Red List minion burned in combat by a vampire: its trophies (Rulebook p. 41)
        if (g.card(m).burnedRedList && !Game.inPlay(g.card(m).zone) && opp >= 0 && g.isVampire(opp)
                && g.card(opp).zone == Zone.READY) {
            g.push(new TrophyTask(opp));
        }
    }

    /**
     * A strike card's "as played" window is over: cancelled, it goes to the ash heap (its cost paid unless the cancel
     * says otherwise) and is replaced, and the minion chooses another strike (p. 16); else its cost is paid, it is
     * replaced, and it is the strike.
     */
    private void chosen(Game g, CombatState c) {
        String desc = pendingStrike;
        pendingStrike = null;
        int m = minion(chooser(g, turn));
        int seat = g.controller(m);
        int card = sourceCard(desc);
        // the strike's extra blood is part of the card's cost as it is chosen as the strike, its reductions applying to it
        // (Jann Berger against Lucian, LSJ 20090529); played for its maneuver, the card's own cost was reduced alone
        int blood = CardPlays.bloodCost(g, g.program(card), Integer.parseInt(desc.split(":")[2]), m, strikeX(g.program(card)), strikeCardCost(g, m));
        if (g.action != null) {
            g.action.useDisciplines(m, g.program(card), Integer.parseInt(desc.split(":")[2])); // cancelled or not
        }
        strikeCardPlayed(g, seat, m, card, Integer.parseInt(desc.split(":")[2]));
        g.combat.playedNames.add(g.program(card).name());
        if (!g.isVampire(m) && desc.startsWith("card:")) {
            g.card(m).asVampireCombat = c.id; // an ally's card played as a vampire, once each combat (Ghouled)
            if (!g.program(card).traits().disciplines().isEmpty()) {
                g.card(m).asVampireTurn = g.turnNumber; // once each turn (Ananasi Vampirephile)
            }
        }
        Game.AsPlayed f = g.lastAsPlayed;
        // a mode's own cost ("[CEL] this vampire burns 1 blood to end combat": Preternatural Evasion), paid as the card is
        // played, even if the strike never resolves (ANK 20200703-2)
        Ir.Effect modeCost = g.program(card).modes().get(Integer.parseInt(desc.split(":")[2])).play().cost();
        if (f != null && f.card() == card && f.cancelled()) {
            if (f.costPaid()) {
                g.card(m).counters -= Math.min(g.card(m).counters, blood);
                Imbued.pay(g, g.program(card), m, -1);
                if (!CardPlays.empty(modeCost)) {
                    g.push(new EffectTask(modeCost, strikeEnv(g, m, card), seat, card));
                }
            }
            g.move(card, Zone.ASH_HEAP, g.card(card).owner);
            g.replace(seat, card, -1, null, Map.of());
            return;
        }
        g.card(m).counters -= Math.min(g.card(m).counters, blood);
        Imbued.pay(g, g.program(card), m, -1);
        if (!CardPlays.empty(modeCost)) {
            g.push(new EffectTask(modeCost, strikeEnv(g, m, card), seat, card));
        }
        // "Do not replace until after combat" (Dodge)
        g.replacePlayed(seat, card, m, g.program(card).modes().get(Integer.parseInt(desc.split(":")[2])).play().replaceUntil(),
                Map.of());
        c.strikeCards.add(card);
        strikeChosen(c, desc);
    }

    /** "Strike cards cost the acting minion +1 blood or life" (Ensnare a Beast [ANI]). */
    private static int strikeCardCost(Game g, int m) {
        int extra = 0;
        for (Statics.Effect e : Statics.of(g, "strike_cost")) {
            if (e.minion() == m && (e.target() < 0 || g.combat != null && g.combat.opponent(m) == e.target())) {
                extra += e.amount();
            }
        }
        return extra;
    }

    private void strikeChosen(CombatState c, String desc) {
        int sd = c.strikeOrderSwapped && !additionalPair && turn < 2 ? 1 - turn : turn;
        if (additionalPair) {
            c.additional[sd]--;
        }
        aiming = sd;
        if (sd == 0) {
            strike0 = desc;
        } else {
            strike1 = desc;
        }
        turn = rechoosing ? 2 : turn + 1; // a new strike chosen alone (Primal Instincts [AUS])
    }

    /** The vampires burned at this mend step, each after its would_burn window (Reform Body). */
    private List<Integer> burning = List.of();
    private boolean burnWindow;
    /** Darkness Within's drain still to move this strike resolution, and its order against the steals (1 first, 2 after). */
    private boolean drainPending;
    private int drainOrder;

    /** "Move 1 blood or life from the opposing minion to this card" (Darkness Within). */
    private void drain(Game g, CombatState c) {
        drainPending = false;
        for (Statics.Effect e : Statics.of(g, "drain_at_strike_resolution")) {
            int side = c.side(e.minion());
            if (side >= 0 && ready(g, e.minion()) && g.inPlayNow(e.target())) {
                int n = Math.min(e.amount(), g.card(e.minion()).counters);
                if (n > 0) {
                    g.card(e.minion()).counters -= n;
                    g.card(e.target()).counters += n;
                    g.log(n + " blood moves from " + g.name(e.minion()) + " to " + g.name(e.target()));
                }
            }
        }
    }

    /** Blood of Acid's pass of prevention has been run for this resolution. */
    private boolean acid;
    /** The strikes' damage after its prevention, held while Blood of Acid's is prevented (never changed in place). */
    private int[][] held;

    /** Choosing a new strike for one side only, after its first was cancelled (Primal Instincts [AUS]). */
    private boolean rechoosing;

    // ---- answers ----------------------------------------------------------------------------------------------------

    @Override
    protected void answer(Game g, Question q, Question.Option chosen) {
        CombatState c = g.combat;
        String id = chosen.id();
        if (q.kind().equals("combat.ghoul")) {
            ghoulAsked = (ghoulAsked == null ? "" : ghoulAsked) + pendingGhoul + ";";
            if (!chosen.pass()) {
                String desc = id.substring(id.indexOf(':', "ghoul:".length()) + 1);
                ghoulChosen = (ghoulChosen == null ? "" : ghoulChosen) + pendingGhoul + "=" + desc + ";";
            }
            Question next = ghoulQuestion(g);
            if (next == null) {
                ghoulChoices = ghoulChosen == null ? "" : ghoulChosen;
                ghoulAsked = null;
                ghoulChosen = null;
            }
            return;
        }
        if (q.kind().equals("combat.resolve_order")) {
            resolveFirst = id.equals("first:1") ? 1 : 0;
            return;
        }
        if (q.kind().equals("combat.drain_order")) {
            drainOrder = id.equals("drain:after") ? 2 : 1;
            return;
        }
        if (q.kind().equals("combat.set_range")) {
            c.longRange = id.equals("range:long");
            c.rangeSet = true;
            g.log("the range is set: " + (c.longRange ? "long" : "close"));
            return;
        }
        switch (state) {
            case STRIKE_DECLARED -> {
                if (!chosen.pass()) {
                    outOfTurn = 0; // the impulse goes back round (p. 8)
                    g.push(new PlayTask(g, q.seat(), CardPlays.Play.parse(id)));
                }
            }
            case BEFORE_RANGE, RANGE, BEFORE_STRIKES, AFTER_STRIKES, STRIKE_DAMAGE, TORPOR, PRESS, ROUND_ENDS, WOULD_END, ADDITIONAL -> {
                if (askingOther) {
                    askingOther = false;
                    if (chosen.pass()) {
                        others++;
                    } else {
                        // anything used gives the impulse back to the acting minion's Methuselah (p. 8)
                        passes = 0;
                        others = 0;
                        turn = 0;
                        if (id.startsWith("play:")) {
                            g.push(new PlayTask(g, q.seat(), CardPlays.Play.parse(id)));
                        } else {
                            g.push(new AbilityTask(g, q.seat(), Abilities.Use.parse(id)));
                        }
                    }
                    return;
                }
                if (chosen.pass()) {
                    passes++;
                } else {
                    passes = 0;
                    others = 0;
                    if (id.startsWith("eoc:")) {
                        resolveEndOfCombat(g, id);
                    } else if (id.startsWith("play:")) {
                        g.push(new PlayTask(g, q.seat(), CardPlays.Play.parse(id)));
                    } else if (id.startsWith("use:")) {
                        g.push(new AbilityTask(g, q.seat(), Abilities.Use.parse(id)));
                    } else if (id.startsWith("sability:")) {
                        String[] f = id.split(":");
                        int src = Integer.parseInt(f[1]);
                        int j = Integer.parseInt(f[2]);
                        int k = Integer.parseInt(f[3]);
                        int m = minion(turn);
                        Ir.Ability a = strikes(g, src).get(j).abilities().get(k);
                        Map<String, Object> env = strikeEnv(g, m, src);
                        Abilities.recordUse(g, a.play().limits(), env, src, 2000 + j * 10 + k, q.seat());
                        c.committed[turn] = "on:" + src + ":" + j;
                        c.committedLasting[turn] = g.nextLastingId;
                        g.log(g.name(m) + " uses " + g.name(src) + "'s " + (a.label() == null ? "maneuver" : a.label()));
                        g.push(new EffectTask(a.play().effect(), env, q.seat(), src));
                    } else if (id.startsWith("hmaneuver:")) {
                        String[] f = id.split(":");
                        int card = Integer.parseInt(f[1]);
                        int m = minion(turn);
                        g.card(card).mode = Integer.parseInt(f[2]);
                        g.log(g.name(m) + " plays " + g.name(card) + " for its maneuver");
                        g.move(card, Zone.SET_ASIDE, q.seat());
                        pendingManeuver = turn + ":" + card + ":" + f[2] + ":" + f[3] + ":" + f[4];
                        pendingSeat = q.seat();
                        g.push(new AsPlayedTask(card, m, q.seat()));
                    } else if (id.equals("optional_maneuver")) {
                        if (!c.longRange && c.longOnlyManeuvers[turn] > 0) {
                            c.longOnlyManeuvers[turn]--; // to long range: a long-range-only one first (Repulsion)
                            c.optionalManeuvers[turn]--;
                        } else if (c.longRange && c.closeOnlyManeuvers[turn] > 0) {
                            c.closeOnlyManeuvers[turn]--; // to close range: a close-range-only one first (Angel's Gift)
                            c.roundManeuvers[turn]--;
                        } else if (c.roundManeuvers[turn] - (c.longRange ? 0 : c.closeOnlyManeuvers[turn]) > 0) {
                            c.roundManeuvers[turn]--; // one for this round only goes first (Circle)
                        } else {
                            c.optionalManeuvers[turn]--;
                        }
                        Prims.maneuver(g, turn);
                    } else if (id.equals("optional_press")) {
                        c.optionalPresses[turn]--;
                        if (!c.pressContinue && c.optionalContinueOnly[turn] > 0) {
                            c.optionalContinueOnly[turn]--; // a press to continue uses a continue-only one first
                        } else if (c.pressContinue && c.optionalEndOnly[turn] > 0) {
                            c.optionalEndOnly[turn]--; // and a press to end an end-only one
                        }
                        Prims.press(g, turn);
                    } else if (id.startsWith("gun_additional:")) {
                        int w = Integer.parseInt(id.substring("gun_additional:".length()));
                        c.gunAdditionalUsed[turn] = true;
                        c.limitedAdditional[turn] = true;
                        c.additional[turn]++;
                        c.gunOnly[turn] = w;
                        g.log(g.name(minion(turn)) + " gets an additional strike with " + g.name(w));
                    } else if (id.equals("optional_additional")) {
                        int m = minion(turn);
                        for (Statics.Effect e : Statics.of(g, "optional_additional_strike")) {
                            if (e.minion() == m) {
                                c.optionalAdditionalUsed[turn] = true;
                                c.additional[turn] += e.amount();
                                c.handOnly[turn] |= "hand".equals(e.cardName()); // "can only be hand strikes" (Fractura)
                                if (e.cardName() != null && e.cardName().startsWith("disc:")) {
                                    c.disciplineOnly[turn] = e.cardName().substring(5); // Valerius Maior
                                }
                                if (e.by() != null) {
                                    c.limitedAdditional[turn] = true; // its source counts against the limit (p. 31)
                                }
                                g.log(g.name(m) + " gets " + e.amount() + " additional strike(s) from " + g.name(e.source()));
                                break;
                            }
                        }
                    }
                }
                turn = 1 - turn;
            }
            case CHOOSE -> {
                if (q.kind().equals("combat.strike_chosen")) {
                    aiming = -1; // one aim each strike
                    c.step = "strike";
                    if (!chosen.pass()) {
                        g.push(new PlayTask(g, q.seat(), CardPlays.Play.parse(id)));
                    }
                    returnLibraryAim(g);
                    return;
                }
                if (id.startsWith("play:")) {
                    // a card played as the strike is chosen (Disguised Weapon [OBF]); the strike is chosen after it
                    g.push(new PlayTask(g, q.seat(), CardPlays.Play.parse(id)));
                    return;
                }
                if (id.equals("nostrike")) {
                    g.log(g.name(minion(chooser(g, turn))) + " chooses not to strike");
                    strikeChosen(c, null);
                    aiming = -1;
                    return;
                }
                String desc = chosen.pass() ? "hand" : id.substring("strike:".length());
                int m = minion(chooser(g, turn));
                // "strikes other than strikes to end combat cost the opposing monster an additional blood or life" (Imprison)
                int tax = strikeTax(g, m, desc);
                if (tax > 0) {
                    g.card(m).counters -= Math.min(tax, g.card(m).counters);
                    g.log(g.name(m) + " burns " + tax + (g.isVampire(m) ? " blood" : " life") + " to strike");
                }
                if (desc.contains("@")) {
                    // aimed at a retainer (Rulebook p. 33): for this round's strike
                    c.strikeAt[c.side(m)] = Integer.parseInt(desc.substring(desc.indexOf('@') + 1));
                    desc = desc.substring(0, desc.indexOf('@'));
                }
                if (desc.startsWith("card:") && c.strikeCards.contains(sourceCard(desc))) {
                    // played already, for its maneuver (p. 29): it is the strike
                    g.log(g.name(m) + " strikes: " + chosen.label());
                    strikeChosen(c, desc);
                    return;
                }
                if (desc.startsWith("card:")) {
                    // a strike card is played as the strike is chosen: set aside, then its "as played" window (p. 16)
                    int card = sourceCard(desc);
                    g.card(card).mode = Integer.parseInt(desc.split(":")[2]);
                    g.log(g.name(m) + " strikes: " + chosen.label());
                    g.move(card, Zone.SET_ASIDE, q.seat());
                    pendingStrike = desc;
                    pendingSeat = q.seat();
                    g.push(new AsPlayedTask(card, m, q.seat()));
                    return;
                }
                if (desc.startsWith("on:")) {
                    Ir.Strike s = strikeOf(g, desc);
                    Abilities.recordUse(g, s.play().limits(), strikeEnv(g, m, sourceCard(desc)), sourceCard(desc),
                            1000 + Integer.parseInt(desc.split(":")[2]), q.seat());
                    if (!CardPlays.empty(s.play().cost())) {
                        g.push(new EffectTask(s.play().cost(), strikeEnv(g, m, sourceCard(desc)), q.seat(), sourceCard(desc)));
                    }
                }
                g.log(g.name(m) + " strikes: " + (chosen.pass() ? "hand strike" : chosen.label()));
                strikeChosen(c, desc);
            }
            case PREVENT -> {
                if (chosen.pass()) {
                    preventSide++;
                } else if (id.startsWith("use:")) {
                    g.push(new AbilityTask(g, q.seat(), Abilities.Use.parse(id)));
                } else {
                    g.push(new PlayTask(g, q.seat(), CardPlays.Play.parse(id)));
                }
            }
            default -> throw new IllegalStateException(state.toString());
        }
    }

    /** The card, in that mode, requires one of the Disciplines named (comma separated). */
    static boolean requiresAny(Ir.CardProgram p, int mode, String names) {
        java.util.List<DisciplineLevel> req = new ArrayList<>();
        if (mode >= 0 && mode < p.modes().size()) {
            req.addAll(p.modes().get(mode).selector().disciplines());
        }
        p.traits().disciplines().forEach(req::addAll);
        java.util.List<String> n = java.util.List.of(names.split(","));
        return req.stream().anyMatch(d -> n.contains(d.discipline().name()));
    }

    static boolean requiresFortitude(Ir.CardProgram p, int mode) {
        java.util.List<DisciplineLevel> req = new ArrayList<>();
        if (mode >= 0 && mode < p.modes().size()) {
            req.addAll(p.modes().get(mode).selector().disciplines());
        }
        p.traits().disciplines().forEach(req::addAll);
        return req.stream().anyMatch(d -> d.discipline() == com.github.enerccio.vtes.cards.Discipline.FORTITUDE);
    }

    /** The round's end begins: its window, and the event for cards in play (Violet Tremain). */
    private void endRound(Game g) {
        beginAlternating(State.ROUND_ENDS);
        g.raise("round_ends", -1, -1, Map.of("combat", new Eval.CombatRef()));
        runDue(g, "round_ends"); // an effect's "at the end of this round" (Baal's Bloody Talons)
    }

    /** An action's delayed triggers on a step of this round: run once, now. */
    private static void runDue(Game g, String timing) {
        if (g.action == null) {
            return;
        }
        List<Game.Trigger> due = g.due(timing);
        g.triggers.removeAll(due);
        for (int i = due.size() - 1; i >= 0; i--) {
            g.run(due.get(i), Map.of("combat", new Eval.CombatRef()));
        }
    }

    /**
     * A card that represents equipment once in play (Zip Gun) strikes only from there, never from hand; one whose own
     * strike puts it in play (Molotov Cocktail's throw, tag {@code strike_from_hand}) is played as that strike.
     */
    static boolean fromPlayOnly(Ir.CardProgram program) {
        return program.tags().contains("represents_equipment") && !program.tags().contains("strike_from_hand");
    }


    /**
     * A mode played before range that gives the minion its strike for the combat (Improvised Tactics [pot]: "at long
     * range, each round, this minion may strike for 2R damage"): played as a card, its strike then used from it.
     */
    static boolean givesStrike(Ir.ModeProgram mode) {
        Ir.Play play = mode.play();
        return play != null && play.when() != null && play.when().timing().name().equals("before_range")
                && Prims.contains(play.effect(), "strikes_from");
    }

}
