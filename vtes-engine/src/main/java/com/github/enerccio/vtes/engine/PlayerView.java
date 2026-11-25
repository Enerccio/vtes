package com.github.enerccio.vtes.engine;

import java.util.List;

/**
 * What one Methuselah can see: public state plus their own hand and uncontrolled region (Rulebook p. 14: "You can
 * look at the cards in your hand and in your uncontrolled region at any time"). Other players' hands, libraries and
 * crypts show only their sizes.
 */
public final class PlayerView {

    private final Game game;
    private final int seat;

    PlayerView(Game game, int seat) {
        this.game = game;
        this.seat = seat;
    }

    public int seat() {
        return seat;
    }

    public int players() {
        return game.players.size();
    }

    public String name(int seat) {
        return game.players.get(seat).name;
    }

    public int pool(int seat) {
        return game.players.get(seat).pool;
    }

    public Vp vp(int seat) {
        return game.players.get(seat).vp;
    }

    public boolean ousted(int seat) {
        return game.players.get(seat).ousted;
    }

    public int edge() {
        return game.edge;
    }

    public int turnPlayer() {
        return game.turnPlayer;
    }

    public Phase phase() {
        return game.phase;
    }

    public List<Integer> hand() {
        return game.players.get(seat).cards(Zone.HAND);
    }

    public List<Integer> uncontrolled() {
        return game.players.get(seat).cards(Zone.UNCONTROLLED);
    }

    public int count(int seat, Zone zone) {
        return game.players.get(seat).zone(zone).size();
    }

    /** Cards in a public zone (ready, torpor, in play, ash heap, removed) of any player. */
    public List<Integer> publicZone(int seat, Zone zone) {
        if (zone == Zone.HAND || zone == Zone.LIBRARY || zone == Zone.CRYPT || zone == Zone.UNCONTROLLED) {
            throw new IllegalArgumentException(zone + " is hidden");
        }
        return game.players.get(seat).cards(zone);
    }

    /** A card the player may see: in a public zone, or in their own hand or uncontrolled region. */
    public CardInstance card(int iid) {
        CardInstance c = game.card(iid);
        boolean own = game.areaSeat(c) == seat && (c.zone == Zone.HAND || c.zone == Zone.UNCONTROLLED);
        boolean hidden = c.zone == Zone.HAND || c.zone == Zone.LIBRARY || c.zone == Zone.CRYPT || c.zone == Zone.UNCONTROLLED;
        if (hidden && !own) {
            throw new IllegalArgumentException("card " + iid + " is hidden from seat " + seat);
        }
        return c.copy();
    }

    public String cardName(int iid) {
        card(iid);
        return game.name(iid);
    }
}
