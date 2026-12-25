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

    /** How often that Methuselah may still shuffle their ash heap into their library (limited play); 0 in any other game. */
    public int recursions(int seat) {
        return game.players.get(seat).recursions;
    }

    /** Whether the Methuselahs began with recursions. */
    public boolean limited() {
        return game.recursions > 0;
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
        if (!sees(iid)) {
            throw new IllegalArgumentException("card " + iid + " is hidden from seat " + seat);
        }
        return game.card(iid).copy();
    }

    /** Whether the player may see the card ({@link #card}). */
    public boolean sees(int iid) {
        CardInstance c = game.card(iid);
        boolean own = game.areaSeat(c) == seat && (c.zone == Zone.HAND || c.zone == Zone.UNCONTROLLED || c.zone == Zone.STORED);
        // a card stored on The Erciyes Fragments is seen by all (ANK 20200523), the Shilmulo Tarot's are face down
        boolean hidden = c.zone == Zone.HAND || c.zone == Zone.LIBRARY || c.zone == Zone.CRYPT || c.zone == Zone.UNCONTROLLED
                || c.zone == Zone.STORED && !(c.host >= 0 && game.program(c.host).tags().contains("play_stored"));
        boolean top = (c.zone == Zone.LIBRARY || c.zone == Zone.CRYPT) && seenTop(game.areaSeat(c), c.zone) == iid;
        return !hidden || own || top || game.knows(seat, iid) || c.zone == Zone.HAND && openHand(game.areaSeat(c));
    }

    public int cards() {
        return game.cards.size();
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
        return game.bargains || game.pleas;
    }

    /** What a promise says, and how it stands. */
    public String promiseText(Bargains.Promise p) {
        return Bargains.text(game, p);
    }

    /** Whether the player promised their votes for the referendum in progress, its terms being as they are. */
    public boolean owesVote() {
        return Bargains.voteDue(game, seat) != null;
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

    /**
     * The player's own cards they can't see now, by card id: what is left of the deck. A player knows their deck list, so
     * they know this by counting; the order is hidden. All of them are in the {@code pile} unless a few lie face down
     * elsewhere (stolen, stored), which can't be told apart: the next card is any of {@code cards()} alike.
     *
     * @param counts copies left by card id
     * @param pile   the cards in the library (or crypt) itself
     * @param top    the card id of the next card when the player may look at it, else -1
     */
    public record Unseen(java.util.Map<Integer, Integer> counts, int pile, int top) {
        public int cards() {
            return counts.values().stream().mapToInt(Integer::intValue).sum();
        }
    }

    /** The player's own deck as it was at the start, by card id: they know their list. */
    public java.util.Map<Integer, Integer> deck() {
        java.util.TreeMap<Integer, Integer> counts = new java.util.TreeMap<>();
        game.cards.stream().filter(c -> c.owner == seat).forEach(c -> counts.merge(c.cardId, 1, Integer::sum));
        return java.util.Collections.unmodifiableMap(counts);
    }

    /** What is left of the player's library, or crypt. */
    public Unseen unseen(boolean crypt) {
        Zone zone = crypt ? Zone.CRYPT : Zone.LIBRARY;
        java.util.TreeMap<Integer, Integer> counts = new java.util.TreeMap<>();
        for (CardInstance c : game.cards) {
            boolean in = c.zone == zone && c.zoneSeat == seat;
            if (c.owner == seat && (in || !sees(c.iid)) && game.registry.get(c.cardId).traits().crypt() == crypt) {
                counts.merge(c.cardId, 1, Integer::sum);
            }
        }
        int top = seenTop(seat, zone);
        return new Unseen(java.util.Collections.unmodifiableMap(counts), count(seat, zone), top < 0 ? -1 : game.card(top).cardId);
    }

    /** A visible minion as it is now, every effect in play counted. */
    public record MinionInfo(boolean vampire, int capacity, String title, String sect, List<String> clans,
                             List<com.github.enerccio.vtes.cards.DisciplineLevel> disciplines, int strength, int bleed, int votes) {
    }

    public MinionInfo minion(int iid) {
        card(iid);
        boolean vampire = game.isVampire(iid);
        List<com.github.enerccio.vtes.cards.DisciplineLevel> has = new java.util.ArrayList<>();
        for (var d : com.github.enerccio.vtes.cards.Discipline.values()) {
            for (boolean superior : new boolean[]{true, false}) {
                var level = new com.github.enerccio.vtes.cards.DisciplineLevel(d, superior);
                if (game.has(iid, level)) {
                    has.add(level);
                    break;
                }
            }
        }
        return new MinionInfo(vampire, vampire ? game.capacity(iid) : 0, game.title(iid), vampire ? game.sect(iid) : null,
                game.clans(iid), List.copyOf(has), game.strength(iid), game.bleedAmount(iid), Math.max(0, game.votes(iid)));
    }

    /** The blood on each card of a Methuselah's uncontrolled region (the counters are public, the cards are not). */
    public List<Integer> uncontrolledBlood(int seat) {
        return game.players.get(seat).zone(Zone.UNCONTROLLED).stream().map(i -> game.card(i).counters).toList();
    }

    /** The log from line {@code from} on, as the table saw it. */
    public List<String> log(int from) {
        return List.copyOf(game.log.subList(Math.min(Math.max(0, from), game.log.size()), game.log.size()));
    }

    /** The number of the action in progress, different for each action of a game, or -1. */
    public int actionId() {
        return game.action == null ? -1 : game.action.id;
    }

    /** The acting minion's stealth in the action in progress. */
    public int stealth() {
        return game.action == null ? 0 : game.stealth(game.action.acting);
    }

    /** A minion's intercept in the action in progress. */
    public int intercept(int minion) {
        card(minion);
        return game.action == null ? 0 : game.intercept(minion);
    }

    /** The cards played in the action in progress, as the table sees them: name, player and minion (-1 for none). */
    public record PlayedInfo(String card, int cardId, int seat, int minion) {
    }

    public List<PlayedInfo> played() {
        return game.action == null ? List.of() : game.action.stack().stream().filter(p -> sees(p.card()))
                .map(p -> new PlayedInfo(game.name(p.card()), game.card(p.card()).cardId, p.seat(), p.minion())).toList();
    }

    /** The combat's range and step (public), or null: "round 2, long range, press". */
    public String combatStep() {
        CombatState c = game.combat;
        return c == null ? null : "round " + c.round + ", " + (c.longRange ? "long" : "close") + " range, step: "
                + c.step.replace('_', ' ');
    }

    /** @param target the Methuselah a directed action is directed at, -1 if undirected */
    public record ActionInfo(int acting, int actingSeat, String kind, int target, int victim, int blocker, boolean blocked) {
    }
}
