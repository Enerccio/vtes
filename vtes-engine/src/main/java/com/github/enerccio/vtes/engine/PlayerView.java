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

    /** Whether the Methuselah plays with an open hand (Owl Companion): every Methuselah sees the cards in it. */
    public boolean openHand(int seat) {
        return seat == this.seat || Statics.of(game, "open_hand").stream().anyMatch(e -> e.player() == seat)
                || Statics.of(game, "sees_hands").stream().anyMatch(e -> e.player() == this.seat); // Pulse of the Canaille
    }

    /** The cards in another Methuselah's hand, if it is open to this one ({@link #openHand}), else null. */
    public List<Integer> handOf(int seat) {
        return openHand(seat) ? game.players.get(seat).cards(Zone.HAND) : null;
    }

    /**
     * The top card of a Methuselah's library or crypt, if a card lets this one look at it ("While Tusk is ready, you may
     * look at the top card in your library"; Tiberius: the prey's, in your unlock phase), else -1.
     */
    public int seenTop(int owner, Zone zone) {
        List<Integer> cards = game.players.get(owner).cards(zone);
        return !cards.isEmpty() && seesTop(owner, zone) ? cards.getFirst() : -1;
    }

    private boolean seesTop(int owner, Zone zone) {
        String kind = zone == Zone.CRYPT ? "crypt" : zone == Zone.LIBRARY ? "library" : null;
        return kind != null && Statics.of(game, "sees_top").stream()
                .anyMatch(e -> e.player() == seat && e.target() == owner && kind.equals(e.cardName()));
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
        // a card stored on The Erciyes Fragments is seen by all (ANK 20200523), the Shilmulo Tarot's are face down
        boolean hidden = c.zone == Zone.HAND || c.zone == Zone.LIBRARY || c.zone == Zone.CRYPT || c.zone == Zone.UNCONTROLLED
                || c.zone == Zone.STORED && !(c.host >= 0 && game.program(c.host).tags().contains("play_stored"));
        boolean top = (c.zone == Zone.LIBRARY || c.zone == Zone.CRYPT) && seenTop(game.areaSeat(c), c.zone) == iid;
        if (hidden && !own && !top && !game.knows(seat, iid) && !(c.zone == Zone.HAND && openHand(game.areaSeat(c)))) {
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

    /** Every promise made at the table, kept and broken alike (public: bargains are struck aloud). */
    public List<Bargains.Promise> promises() {
        return game.promises;
    }

    /** Whether {@code by} has an active promise not to do {@code kind} ({@link Bargains#NO_BLEED}, ...) to {@code other}. */
    public boolean promised(int by, String kind, int other) {
        return Bargains.active(game, by, kind, other);
    }

    public boolean bargains() {
        return game.bargains;
    }

    /** The referendum in progress as the table sees it (its card, caller, terms and the votes cast), or null. */
    public ReferendumInfo referendum() {
        ReferendumState r = game.referendum;
        if (r == null) {
            return null;
        }
        int pro = 0;
        int con = 0;
        for (var c : r.cast.entrySet()) {
            int n = c.getKey().startsWith("minion:") ? Math.max(0, game.votes(Integer.parseInt(c.getKey().substring(7)))) : 1;
            if (c.getValue()) {
                pro += n;
            } else {
                con += n;
            }
        }
        int callerSeat = r.caller < 0 ? -1 : game.controller(r.caller);
        return new ReferendumInfo(r.card, r.caller, callerSeat, r.political, r.allocation, r.chosen, pro, con,
                java.util.Set.copyOf(r.cast.keySet()));
    }

    /**
     * @param card       the political action card that called it, -1 for none (a blood hunt, an ability)
     * @param caller     the vampire that called it, -1 for a blood hunt
     * @param allocation points by seat in its terms (so far, while they are chosen), null if none
     * @param chosen     the Methuselahs its terms chose, by seat
     * @param cast       the vote sources already cast ("minion:iid", "caller", "edge:seat", "card:seat")
     */
    public record ReferendumInfo(int card, int caller, int callerSeat, boolean political, List<Integer> allocation,
                                 List<Integer> chosen, int votesFor, int votesAgainst, java.util.Set<String> cast) {
        public int points(int seat) {
            return allocation == null || seat >= allocation.size() ? 0 : allocation.get(seat);
        }
    }

    /** The votes a ready minion brings to a referendum (titles and cards in play: public), 0 if it isn't ready. */
    public int votes(int minion) {
        card(minion);
        return Math.max(0, game.votes(minion));
    }

    /**
     * The votes a Methuselah can be seen to have: their ready vampires' and the Edge's. Political action cards in hand
     * (1 vote each Methuselah) are hidden.
     */
    public int visibleVotes(int seat) {
        int n = 0;
        for (int m : game.players.get(seat).zone(Zone.READY)) {
            n += Math.max(0, game.votes(m));
        }
        return n + (game.edge == seat ? 1 : 0);
    }

    /** @param target the Methuselah a directed action is directed at, -1 if undirected */
    public record ActionInfo(int acting, int actingSeat, String kind, int target, int victim, int blocker, boolean blocked) {
    }
}
