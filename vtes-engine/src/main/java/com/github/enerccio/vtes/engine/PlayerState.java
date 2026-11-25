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
    /** Unlock phases this Methuselah has had: "between their unlock phases" limits and "next unlock phase" effects. */
    int unlocks;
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
        p.unlocks = unlocks;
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

    public List<Integer> cards(Zone z) {
        return List.copyOf(zones.get(z));
    }
}
