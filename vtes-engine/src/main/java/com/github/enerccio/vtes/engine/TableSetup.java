package com.github.enerccio.vtes.engine;

import com.github.enerccio.vtes.dsl.ir.Ir;

import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Lays a table by hand: cards where one wants them, and a turn begun at any phase, for trying a card and for the scenario tests. Cards are given
 * by their ids; what a method returns or takes otherwise is the card's number in this game ({@link CardInstance#iid}).
 */
public final class TableSetup {

    private final Game g;

    /** An empty table, the players' prey sitting next in the list. */
    public TableSetup(CardRegistry registry, List<String> names, long seed) {
        this(Game.table(registry, names, seed));
    }

    /** Changes a table that is there already, which must not be in the middle of anything. */
    public TableSetup(Game game) {
        this.g = game;
    }

    public Game game() {
        return g;
    }

    /** A card in one of the player's own zones; in a library and a crypt the cards lie as they are given, the top first. */
    public int card(int id, int seat, Zone zone) {
        return g.newCard(id, seat, zone);
    }

    /** A minion with so much blood or life, ready, in torpor or in the uncontrolled region. */
    public int minion(int id, int seat, Zone zone, int counters) {
        int iid = g.newCard(id, seat, zone);
        g.card(iid).counters = counters;
        return iid;
    }

    /** A card the player put on {@code host}: equipment, a retainer, a master card played on a minion. */
    public int on(int id, int seat, int host) {
        int iid = g.newCard(id, seat, Zone.SET_ASIDE);
        g.putOn(iid, host);
        return iid;
    }

    /** Blood on a vampire, life on an ally or retainer, counters on another card. */
    public TableSetup counters(int iid, int counters) {
        g.card(iid).counters = counters;
        return this;
    }

    public TableSetup lock(int iid, boolean locked) {
        g.card(iid).locked = locked;
        return this;
    }

    public TableSetup pool(int seat, int pool) {
        g.player(seat).pool = pool;
        return this;
    }

    /** Who has the Edge. */
    public TableSetup edge(int seat) {
        g.edge = seat;
        return this;
    }

    /** Takes a card out of the game, as if it had never been there. */
    public TableSetup remove(int iid) {
        g.removeFromGame(iid);
        return this;
    }

    /** Begins the player's turn at the phase, as the game's turn {@code number}; the game stops at the end of it. */
    public TableSetup turn(int seat, Phase phase, int number) {
        g.turnNumber = number;
        g.turnLimit(number);
        g.beginTurn(seat, phase);
        return this;
    }

    /** Gives a minion an optional maneuver and an optional press in the combat it is in; false when it is in none. */
    public boolean ready(int minion) {
        CombatState c = g.combat;
        if (c == null || c.minions[0] != minion && c.minions[1] != minion) {
            return false;
        }
        int side = c.minions[0] == minion ? 0 : 1;
        c.optionalManeuvers[side]++;
        c.optionalPresses[side]++;
        return true;
    }

    /** The primitives that cards in play give now, by the number of the card they come from. */
    public Map<Integer, List<String>> statics() {
        Map<Integer, List<String>> out = new java.util.TreeMap<>();
        for (Statics.Effect e : Statics.all(g)) {
            List<String> of = out.computeIfAbsent(e.source(), k -> new java.util.ArrayList<>());
            if (!of.contains(e.primitive())) {
                of.add(e.primitive());
            }
        }
        return out;
    }

    /** What of a card the engine can't run, so that it is not offered in a game; empty when it runs all of it. */
    public static Optional<String> unsupported(Ir.CardProgram program) {
        try {
            CardPlays.checkMembers(program);
            for (Ir.ModeProgram m : program.modes()) {
                if (m.play() != null && !CardPlays.empty(m.play().effect())) {
                    CardPlays.checkRunnable(program.as(m), m.play()); // a draft mode with its own requirement
                }
            }
            return Optional.empty();
        } catch (Unsupported e) {
            return Optional.of(e.getMessage());
        }
    }
}
