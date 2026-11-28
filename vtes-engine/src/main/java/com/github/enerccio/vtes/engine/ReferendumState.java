package com.github.enerccio.vtes.engine;

import java.util.HashSet;
import java.util.LinkedHashMap;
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
    /** Cancelled (Delaying Tactics): polling stops, no votes are counted, it neither passes nor fails. */
    boolean cancelled;
    /** An effect made it fail, whatever the votes (Fakir al Sidi). */
    boolean failed;
    /** Source → true for, false against, in casting order. */
    LinkedHashMap<String, Boolean> cast = new LinkedHashMap<>();
    /** Vampires that abstained (Scalpel Tongue): their votes are cancelled and they cast no more. */
    Set<Integer> abstained = new HashSet<>();
    /**
     * The points allocated in its terms (Kine Resources Contested, Parity Shift) by seat, so far while they are being
     * chosen, null for terms without an allocation. Terms are public: they are announced (Rulebook p. 27).
     */
    java.util.List<Integer> allocation;
    /** The Methuselahs its terms chose (Parity Shift's "a Methuselah who has more pool than you do"), by seat. */
    java.util.List<Integer> chosen = java.util.List.of();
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
        r.card = card;
        r.caller = caller;
        r.cancelled = cancelled;
        r.failed = failed;
        r.cast = new LinkedHashMap<>(cast);
        r.abstained = new HashSet<>(abstained);
        r.allocation = allocation;
        r.chosen = chosen;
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

    boolean hasCast(int minion) {
        return cast.containsKey("minion:" + minion);
    }
}
