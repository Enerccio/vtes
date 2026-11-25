package com.github.enerccio.vtes.engine;

import java.util.HashSet;
import java.util.Set;

/** The action in progress (Rulebook pp. 25-26). */
public final class ActionState {

    final int id;
    final int acting;
    final int actingSeat;
    final String kind;
    /** The Methuselah a directed action is directed at; -1 for an undirected action. */
    int target;
    int blocker = -1;
    boolean blocked;
    boolean resolved;
    boolean bleedSuccessful;
    /** Set by a target change; the action goes back to state A with the block passes cleared (Rulebook p. 26). */
    boolean retargeted;
    /** An effect ended the action (Change of Target, Mirror Walk): no resolution, no block consequences (p. 26). */
    boolean ended;
    /**
     * What counts as "the same action" (Rulebook p. 24; Change of Target rulings): the action card or the card in play
     * providing it, else the basic action with its target.
     */
    String key = "";
    /** "minion:cardId" of every action modifier and reaction played: each minion plays a card once per action (p. 25). */
    Set<String> played = new HashSet<>();

    ActionState(int id, int acting, int actingSeat, String kind, int target) {
        this.id = id;
        this.acting = acting;
        this.actingSeat = actingSeat;
        this.kind = kind;
        this.target = target;
    }

    ActionState copy() {
        ActionState a = new ActionState(id, acting, actingSeat, kind, target);
        a.blocker = blocker;
        a.blocked = blocked;
        a.resolved = resolved;
        a.bleedSuccessful = bleedSuccessful;
        a.retargeted = retargeted;
        a.ended = ended;
        a.key = key;
        a.played = new HashSet<>(played);
        return a;
    }

    public boolean directed() {
        return target >= 0;
    }

    public String kind() {
        return kind;
    }

    public int acting() {
        return acting;
    }

    public int target() {
        return target;
    }
}
