package com.github.enerccio.vtes.engine;

import java.util.ArrayList;
import java.util.List;

/**
 * One physical card in a game. The owner is fixed at deck load; the controller is derived on read
 * ({@link Game#controller}). A card keeps its identity when it changes zone (ENGINE-CONV-007), but per-turn records
 * such as {@link #bledTurn} belong to the minion in play and are reset when it enters play anew.
 */
public final class CardInstance {

    final int iid;
    final int cardId;
    final int owner;
    Zone zone;
    /** Whose area the zone is in; for {@link Zone#ON_CARD}, the host's controller is used instead. */
    int zoneSeat;
    int host = -1;
    boolean locked;
    /** Blood on a vampire, life on an ally, other counters on other cards. */
    int counters;
    /** The turn number this minion last took a bleed action, -1 for never (one bleed each turn, Rulebook p. 20). */
    int bledTurn = -1;
    /** The turn it last took a political action: one each turn (Rulebook p. 22). */
    int politicalTurn = -1;
    /** The actions taken this turn ({@link ActionState#key}), and the turn they belong to (Rulebook p. 24). */
    List<String> actedKeys = List.of();
    int actedTurn = -1;
    ArrayList<Integer> attached = new ArrayList<>();
    /** The mode it was played in, and its play's bindings (targets): its statics read them (Toreador Grand Ball). */
    int mode;
    java.util.Map<String, Object> bindings = java.util.Map.of();

    CardInstance(int iid, int cardId, int owner, Zone zone, int zoneSeat) {
        this.iid = iid;
        this.cardId = cardId;
        this.owner = owner;
        this.zone = zone;
        this.zoneSeat = zoneSeat;
    }

    CardInstance copy() {
        CardInstance c = new CardInstance(iid, cardId, owner, zone, zoneSeat);
        c.host = host;
        c.locked = locked;
        c.counters = counters;
        c.bledTurn = bledTurn;
        c.politicalTurn = politicalTurn;
        c.actedKeys = actedKeys;
        c.actedTurn = actedTurn;
        c.attached = new ArrayList<>(attached);
        c.mode = mode;
        c.bindings = bindings;
        return c;
    }

    public int iid() {
        return iid;
    }

    public int cardId() {
        return cardId;
    }

    public int owner() {
        return owner;
    }

    public Zone zone() {
        return zone;
    }

    public boolean locked() {
        return locked;
    }

    public int counters() {
        return counters;
    }

    public int host() {
        return host;
    }

    public List<Integer> attached() {
        return List.copyOf(attached);
    }
}
