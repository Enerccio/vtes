package com.github.enerccio.vtes.bots.draft;

import com.github.enerccio.vtes.bots.DeckTrial;
import com.github.enerccio.vtes.bots.event.Event;
import com.github.enerccio.vtes.bots.event.EventGame;
import com.github.enerccio.vtes.engine.CardInstance;
import com.github.enerccio.vtes.engine.CardRegistry;
import com.github.enerccio.vtes.engine.Deck;
import com.github.enerccio.vtes.engine.Game;
import com.github.enerccio.vtes.engine.Rng;
import com.github.enerccio.vtes.engine.Zone;
import com.github.enerccio.vtes.engine.draft.Draft;
import com.github.enerccio.vtes.engine.draft.LimitedRules;
import com.github.enerccio.vtes.engine.draft.Product;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.BooleanSupplier;
import java.util.stream.IntStream;

/**
 * The test of a product for drafts by bots (docs/draft.md, Testing a product). It is many runs, each a tournament of its own seed: its players draft at the tables of the first round
 * ({@link Drafter}), build decks ({@link DeckMaker}) and play them. A run follows from the setup and its number alone, so it can be played on any thread, or again.
 * <p>
 * Every fifth player or so picks more by fancy than by judgement, so that cards the others never take are in decks too; the report compares each player with those of their kind.
 */
public final class ProductRuns {

    /** One player in so many picks by fancy, one a run at least. */
    private static final int FANCY = 5;
    static final double STEADY_NOISE = 0.12;
    static final double FANCY_NOISE = 0.9;

    /**
     * @param players 5 to 20, as a tournament has them
     * @param each    the boosters each of them opens
     * @param rounds  of the tournament, before its final
     * @param limit   the time limit of a game in rounds of its table
     * @param draft   draft effects can be used
     * @param seed    the runs of two tests with the same one open the same boosters of the same product
     */
    public record Setup(int players, int each, int rounds, int limit, boolean draft, DeckTrial.Bot bot, long seed) {
    }

    /** What a player drafted and played. {@code fancy}: they picked more by fancy. {@code library} of the deck; the rest of the picks stayed out. */
    public record Player(boolean fancy, List<Integer> picks, List<Integer> crypt, List<Integer> library, Map<Integer, Integer> played) {
        public Player {
            picks = List.copyOf(picks);
            crypt = List.copyOf(crypt);
            library = List.copyOf(library);
            played = new TreeMap<>(played);
        }

        public Deck deck(int number) {
            return new Deck(name(number), crypt, library);
        }
    }

    /**
     * One run, all of it: with the setup and the product its games can be played again.
     *
     * @param number  1 for the first
     * @param players by their numbers in the tournament; {@code played} counts for each card of the deck the games in which it was played, or came out of the crypt
     * @param ousts   how many were ousted in each of the games of the results
     */
    public record Run(int number, List<Player> players, List<Event.Result> results, List<Integer> ousts) {
        public Run {
            players = List.copyOf(players);
            results = List.copyOf(results);
            ousts = List.copyOf(ousts);
        }
    }

    private final Product product;
    private final Setup setup;
    private final CardRegistry registry;
    private final LimitedRules rules;
    private final CardFit fit;
    private final Drafter drafter;
    private final DeckMaker maker;

    /** @param registry the cards; whether their draft effects count is said by the setup */
    public ProductRuns(Product product, CardRegistry registry, Setup setup) {
        this.product = product;
        this.setup = setup;
        this.registry = setup.draft ? registry.withDraft() : registry;
        this.rules = rules(product, setup);
        int needed = setup.players * setup.each;
        if (needed > product.most()) {
            throw new IllegalArgumentException("There are cards for " + product.most() + " boosters; " + setup.players + " players with " + setup.each + " each need " + needed + ".");
        }
        new Event.Plan(setup.players, setup.rounds, setup.limit, 0); // refuses what is no tournament
        this.fit = new CardFit(this.registry);
        this.drafter = new Drafter(fit, product.expected(needed), setup.each * product.size());
        this.maker = new DeckMaker(fit);
    }

    static LimitedRules rules(Product product, Setup setup) {
        return LimitedRules.of(setup.each * product.size());
    }

    public Setup setup() {
        return setup;
    }

    public Product product() {
        return product;
    }

    public LimitedRules rules() {
        return rules;
    }

    CardFit fit() {
        return fit;
    }

    /** What a player of a run is called. */
    public static String name(int player) {
        return "Player " + (player + 1);
    }

    private long seed(int run) {
        return new Rng(setup.seed * 1_000_003 + run).nextLong() >>> 16;
    }

    /** The tournament of a run, with these results. */
    public Event event(int run, List<Event.Result> results) {
        return new Event(new Event.Plan(setup.players, setup.rounds, setup.limit, seed(run)), -1, results, -1);
    }

    /** The draft of a run, with these picks: the pods are the tables of the first round (VEKN tournament rules 7.5.1). */
    public Draft draft(int run, List<List<Integer>> picks) {
        List<List<Integer>> pods = event(run, List.of()).tables(1).stream().map(Event.Table::seats).toList();
        return new Draft(product.table(setup.players, setup.each, seed(run)), pods, picks);
    }

    private boolean fancy(int run, int player) {
        int n = Math.max(1, setup.players / FANCY);
        return Math.floorMod(player - run, setup.players) < n; // everybody's turn comes, so no seat of the first table is always one
    }

    /** The draft of a run as the bots make it. */
    Draft draft(int number) {
        Draft draft = draft(number, IntStream.range(0, setup.players).mapToObj(p -> List.<Integer>of()).toList());
        while (!draft.over()) {
            for (int s = 0; s < setup.players; s++) {
                List<Integer> pack = draft.pack(s);
                if (!pack.isEmpty()) {
                    draft.pick(s, drafter.pick(draft.picks(s), pack, fancy(number, s) ? FANCY_NOISE : STEADY_NOISE, seed(number) * 31 + s));
                }
            }
        }
        return draft;
    }

    Deck deck(int run, int player, List<Integer> picks) {
        return fancy(run, player) ? maker.build(name(player), picks, rules, c -> drafter.fancied(c, FANCY_NOISE, seed(run) * 31 + player)) : maker.build(name(player), picks, rules);
    }

    /** Plays a run; null when it was given up. */
    public Run run(int number, BooleanSupplier on) {
        Draft draft = draft(number);
        return play(number, draft.picks(), IntStream.range(0, setup.players).mapToObj(p -> deck(number, p, draft.picks(p))).toList(), on);
    }

    Run play(int number, List<List<Integer>> picks, List<Deck> decks, BooleanSupplier on) {
        Event event = event(number, List.of());
        List<Map<Integer, Integer>> played = new ArrayList<>();
        decks.forEach(d -> played.add(new TreeMap<>()));
        List<Integer> ousts = new ArrayList<>();
        while (!event.over()) { // round after round, a round's tables in their order: as the event has its results
            for (Event.Table t : event.open()) {
                if (!on.getAsBoolean()) {
                    return null;
                }
                EventGame.Played g = game(event.plan(), decks, t);
                event.played(g.result());
                ousts.add((int) IntStream.range(0, t.seats().size()).filter(s -> g.game().player(s).ousted() && !g.game().player(s).withdrawn()).count());
                for (int s = 0; s < t.seats().size(); s++) {
                    Map<Integer, Integer> of = played.get(t.seats().get(s));
                    used(g.game(), s).forEach(c -> of.merge(c, 1, Integer::sum));
                }
            }
        }
        return new Run(number, IntStream.range(0, decks.size()).mapToObj(p -> new Player(fancy(number, p), picks.get(p), decks.get(p).crypt(), decks.get(p).library(), played.get(p))).toList(),
                event.results(), ousts);
    }

    /** A game of a run, played again as it was, with its result; {@code run} as it was kept. */
    public EventGame.Played again(Run run, int round, int table) {
        Event event = event(run.number, run.results);
        Event.Table t = event.tables(round).stream().filter(x -> x.table() == table).findFirst().orElseThrow(() -> new IllegalArgumentException("there is no such game"));
        return game(event.plan(), IntStream.range(0, run.players.size()).mapToObj(p -> run.players.get(p).deck(p)).toList(), t);
    }

    private EventGame.Played game(Event.Plan plan, List<Deck> decks, Event.Table t) {
        return EventGame.play(registry, plan, decks.stream().map(DeckTrial.Entrant::new).toList(), setup.bot, t, rules.recursions());
    }

    /** The cards of a seat's deck that were of use in a game: library cards it played, crypt cards that came out. */
    private static Set<Integer> used(Game g, int seat) {
        Set<Integer> out = new HashSet<>();
        for (CardInstance c : g.cards()) {
            if (c.owner() == seat && (g.registry().get(c.cardId()).traits().crypt() ? c.zone() != Zone.CRYPT && c.zone() != Zone.UNCONTROLLED : c.playedSeat() == seat)) {
                out.add(c.cardId());
            }
        }
        return out;
    }
}
