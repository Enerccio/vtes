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
        boolean own = game.areaSeat(c) == seat && (c.zone == Zone.HAND || c.zone == Zone.UNCONTROLLED || c.zone == Zone.STORED);
        boolean hidden = c.zone == Zone.HAND || c.zone == Zone.LIBRARY || c.zone == Zone.CRYPT || c.zone == Zone.UNCONTROLLED
                || c.zone == Zone.STORED;
        if (hidden && !own) {
            throw new IllegalArgumentException("card " + iid + " is hidden from seat " + seat);
        }
        return c.copy();
    }

    public String cardName(int iid) {
        card(iid);
        return game.name(iid);
    }

    /** A copy of the game as this Methuselah could imagine it: everything hidden from them dealt again at random. */
    public Game sample(long seed) {
        return game.sample(seat, seed);
    }

    /** A visible card's program: its traits and text are public knowledge. */
    public com.github.enerccio.vtes.dsl.ir.Ir.CardProgram program(int iid) {
        card(iid);
        return game.program(iid);
    }

    /** Every card's script: card texts are public. */
    public CardRegistry registry() {
        return game.registry;
    }

    /** Whose turn it is, prey and predator: seating is public. */
    public int prey(int seat) {
        return game.prey(seat);
    }

    public int predator(int seat) {
        return game.predator(seat);
    }

    public int turnNumber() {
        return game.turnNumber;
    }

    /** The action in progress as everyone at the table sees it, or null. A hidden target (Enchant Kindred) is not in it. */
    public ActionInfo action() {
        ActionState a = game.action;
        return a == null ? null : new ActionInfo(a.acting, a.actingSeat, a.kind, a.target, a.victim, a.blocker, a.blocked);
    }

    /** The combat in progress (its two minions and round: public), or null. */
    public CombatInfo combat() {
        CombatState c = game.combat;
        return c == null ? null : new CombatInfo(c.acting(), c.opposing(), c.round());
    }

    public record CombatInfo(int acting, int opposing, int round) {
        /** The other minion of the combat, or -1 if {@code m} isn't in it. */
        public int opponentOf(int m) {
            return m == acting ? opposing : m == opposing ? acting : -1;
        }
    }

    /** The bleed amount of the bleed in progress as it stands now (public: every modifier is played face up), or 0. */
    public int bleedAmount() {
        ActionState a = game.action;
        return a == null || !"bleed".equals(a.kind) ? 0 : game.bleedAmount(a.acting);
    }

    /** @param target the Methuselah a directed action is directed at, -1 if undirected */
    public record ActionInfo(int acting, int actingSeat, String kind, int target, int victim, int blocker, boolean blocked) {
    }
}
