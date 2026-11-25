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

    /** The action that called it. */
    final int action;
    /** Source → true for, false against, in casting order. */
    LinkedHashMap<String, Boolean> cast = new LinkedHashMap<>();
    /** Vampires that abstained (Scalpel Tongue): their votes are cancelled and they cast no more. */
    Set<Integer> abstained = new HashSet<>();
    boolean resolved;
    boolean passed;
    int votesFor;
    int votesAgainst;

    ReferendumState(int action) {
        this.action = action;
    }

    ReferendumState copy() {
        ReferendumState r = new ReferendumState(action);
        r.cast = new LinkedHashMap<>(cast);
        r.abstained = new HashSet<>(abstained);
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
