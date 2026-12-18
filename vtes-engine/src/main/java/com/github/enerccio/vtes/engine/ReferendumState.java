package com.github.enerccio.vtes.engine;

import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/**
 * The referendum in progress (Rulebook pp. 27-28): which vote sources have been cast and how, who abstained, and the
 * result once resolved. A source is a vampire ("minion:iid"), the card that called the referendum ("caller"), the
 * Edge burned for a vote ("edge:seat"), or a political action card discarded for a vote ("card:seat"). All votes of one
 * source are cast together, so a vampire's votes are counted as it has them when the referendum is resolved.
 */
public final class ReferendumState {

    /** The action that called it, -1 for none (a blood hunt, Rulebook p. 35). */
    final int action;
    /**
     * Called by a political action. Cards "only usable during the polling step of a political action" check it
     * ({@code referendum.political}); a blood hunt's referendum is not one.
     */
    final boolean political;
    /** The card that called it (a political action card), -1 for none. */
    int card = -1;
    /** The vampire that called it (the acting minion of its political action), -1 for none (a blood hunt). */
    int caller = -1;
    /** The diablerist a blood hunt is called on; -1 for a political action's referendum. */
    int huntOn = -1;
    /** Cancelled (Delaying Tactics): polling stops, no votes are counted, it neither passes nor fails. */
    boolean cancelled;
    /** An effect made it fail, whatever the votes (Fakir al Sidi). */
    boolean failed;
    /** It passes automatically (Cryptic Rider): no polling, nothing played during it (LSJ 19980107). */
    boolean autoPass;
    /** Vampires are locked as they cast their votes (Disarming Presence), but not lockExcept's (-1: none spared). */
    boolean lockVoters;
    /** Vote sources of a Methuselah's from a card ("extra:seat:card" to votes: Ventrue Headquarters). */
    Map<String, Integer> extra = new LinkedHashMap<>();
    /** Votes a vampire bought with blood in this referendum (Blood Siege), counted with its own. */
    Map<Integer, Integer> bloodVotes = new LinkedHashMap<>();
    /** Votes against a vampire gained (Loyalist), counted only while its votes are not cast for (LSJ 20031115). */
    Map<Integer, Integer> loyal = new LinkedHashMap<>();
    int lockExcept = -1;
    /** Source → true for, false against, in casting order. */
    LinkedHashMap<String, Boolean> cast = new LinkedHashMap<>();
    /** Vampires that abstained (Scalpel Tongue): their votes are cancelled and they cast no more. */
    Set<Integer> abstained = new HashSet<>();
    /** Vampires whose votes may only go one way, true for (Kindred Coercion [DOM]): they may still abstain. */
    Map<Integer, Boolean> forced = new LinkedHashMap<>();
    /**
     * The points allocated in its terms (Kine Resources Contested, Parity Shift) by seat, so far while they are being
     * chosen, null for terms without an allocation. Terms are public: they are announced (Rulebook p. 27).
     */
    java.util.List<Integer> allocation;
    /** The Methuselahs its terms chose (Parity Shift's "a Methuselah who has more pool than you do"), by seat. */
    java.util.List<Integer> chosen = java.util.List.of();
    /** The cards its terms chose (Yoruba Shrine: "chosen ... in the terms of a referendum"). */
    java.util.List<Integer> chosenCards = java.util.List.of();
    /** Igoli's Loyalty: each vampire casting against burns 2 blood as the results are tallied. */
    boolean igoli;
    /** The Brujah antitribu who played Unexpected Coalition: each Brujah antitribu gets +1 vote unless it abstains or one votes against it. */
    java.util.List<Integer> coalition = java.util.List.of();
    /** Counted from 1 in each game, for "once each referendum" limits (Michael Luther). */
    int id;
    boolean resolved;
    boolean passed;
    int votesFor;
    int votesAgainst;

    ReferendumState(int action, boolean political) {
        this.action = action;
        this.political = political;
    }

    ReferendumState copy() {
        ReferendumState r = new ReferendumState(action, political);
        r.id = id;
        r.card = card;
        r.caller = caller;
        r.huntOn = huntOn;
        r.cancelled = cancelled;
        r.failed = failed;
        r.autoPass = autoPass;
        r.lockVoters = lockVoters;
        r.extra = new LinkedHashMap<>(extra);
        r.bloodVotes = new LinkedHashMap<>(bloodVotes);
        r.loyal = new LinkedHashMap<>(loyal);
        r.lockExcept = lockExcept;
        r.cast = new LinkedHashMap<>(cast);
        r.abstained = new HashSet<>(abstained);
        r.forced = new LinkedHashMap<>(forced);
        r.allocation = allocation;
        r.chosen = chosen;
        r.chosenCards = chosenCards;
        r.igoli = igoli;
        r.coalition = coalition;
        r.resolved = resolved;
        r.passed = passed;
        r.votesFor = votesFor;
        r.votesAgainst = votesAgainst;
        return r;
    }

    public boolean passed() {
        return passed;
    }

    public int votesFor() {
        return votesFor;
    }

    public int votesAgainst() {
        return votesAgainst;
    }

    /**
     * Whether {@code seat} cast votes or ballots {@code way} (for or against), through any source it controls: its
     * vampires, its calling card, the Edge, a discarded political action card (Scorn of Adonis, Bribes).
     */
    boolean castBy(Game g, int seat, boolean way) {
        for (var c : cast.entrySet()) {
            if (c.getValue() != way) {
                continue;
            }
            String k = c.getKey();
            int who;
            if (k.startsWith("minion:")) {
                who = g.controller(Integer.parseInt(k.substring(7)));
            } else if (k.equals("caller")) {
                who = caller >= 0 ? g.controller(caller) : -1;
            } else {
                who = Integer.parseInt(k.split(":")[1]);
            }
            if (who == seat) {
                return true;
            }
        }
        return false;
    }

    boolean hasCast(int minion) {
        return cast.containsKey("minion:" + minion);
    }
}
