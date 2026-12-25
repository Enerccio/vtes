package com.github.enerccio.vtes.bots;

import com.github.enerccio.vtes.cards.CardType;
import com.github.enerccio.vtes.cards.DisciplineLevel;
import com.github.enerccio.vtes.dsl.ir.Ir;
import com.github.enerccio.vtes.engine.Agent;
import com.github.enerccio.vtes.engine.Bargains;
import com.github.enerccio.vtes.engine.CardInstance;
import com.github.enerccio.vtes.engine.PlayerView;
import com.github.enerccio.vtes.engine.Question;
import com.github.enerccio.vtes.engine.Zone;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

/**
 * The first scripted bot (docs/design.md, Bots, layer 1 without its search yet): it scores each legal option with
 * fixed rules of thumb and picks the best, ties broken by its own seeded random, so a game between such bots is
 * deterministic. It sees only its player's view.
 * <p>
 * The rules, in short: leave and rescue torpor first, hunt when low, then bleed and play action cards; block bleeds and
 * political actions aimed at it; play every modifier and reaction the engine offers (stealth and intercept are offered
 * only when needed); vote for its own referendums and against the others', and for a blood hunt unless the
 * diablerist is its own; influence the vampire nearest to its capacity while pool lasts; put events in play in the
 * discard phase; never press or maneuver. It knows a few cards by name (whose targets are hostile) and reads "burn" in
 * a card's text as an allocation that hurts.
 * <p>
 * Since the first version (kept as {@code RuleBotV1} in the tests, the tournaments' baseline): whether a card hurts its
 * target is read from its script ({@link CardSense}), not from a list of names; it answers the questions the first
 * version declined by default (cancels as a card is played, Learjet's extra draw, the Enkil Cog's action, The Shard's
 * reduction, drawing from the prey's library with Agaitas, the "as enters play" and others' phase abilities); it
 * discards the cards it can't play (no vampire of its own has their Discipline or clan) in the discard phase and when
 * discarding down; and its numbers are a {@link Params} record, so a tournament can compare and tune them.
 */
public final class RuleBot implements Agent {

    /**
     * The rule bot's numbers: the scores it gives each kind of option, and the pool it keeps.
     *
     * @param reserve      pool kept out of reach of master cards and transfers
     * @param maxMinions   minions (ready and in torpor) above which it stops transferring
     * @param huntLow      a minion with this much blood or less hunts first
     * @param bleed        a bleed (plus the minion's bleed)
     * @param actionCard   an action card
     * @param equip        equipping
     * @param political    a political action
     * @param diablerise   diablerising another Methuselah's vampire
     * @param discardDead  discarding a card it can't play, as the discard phase action
     * @param blockBleed   blocking a bleed at it, plus the blocker's blood (against 0 for not blocking)
     * @param blockPolitical blocking a political action, plus the blocker's blood
     * @param blockTorpor  blocking a leave torpor or a rescue, plus the blocker's blood
     * @param master       playing a master card it can afford (against 0 for passing)
     * @param modifier     playing an action modifier, reaction or prevention it is offered (against 0)
     * @param cryptMargin  pool above the reserve it needs to draw a crypt card when its uncontrolled region is empty
     */
    public record Params(int reserve, int maxMinions, int huntLow, double bleed, double actionCard, double equip,
                         double political, double diablerise, double discardDead, double blockBleed,
                         double blockPolitical, double blockTorpor, double master, double modifier, int cryptMargin) {

        /** The first version's numbers, and no dead-card discard. */
        public static final Params V1 = new Params(5, 5, 1, 50, 55, 60, 45, 40, 0, 60, 40, 50, 30, 20, 4);
        /**
         * The numbers tuned by hand against the first version (2026-11-26: 8 pool kept, transfers stopped at 3 minions,
         * hunting only at 0 blood; 60% at 2 seats, 32% at 4), the hunt, bleed and block numbers as they were then.
         */
        public static final Params HAND = new Params(8, 3, 0, 50, 55, 60, 45, 40, 25, 60, 40, 50, 30, 20, 4);
        /**
         * Tuned by CMA-ES against {@link #HAND} at 5 seats (TuneTest, 150 evaluations of 500 games, 2026-11-26) and
         * rounded: hunt at 2 blood or less, bleed and play action cards before equipping, block bleeds eagerly and a
         * torpor action only with 2 blood or more, draw crypt cards only with 9 pool to spare. Checked on unseen seeds against HAND: 22.8%
         * at 5 seats (1000 games, equal 20%) and 29.8% at 4 (equal 25%); with a time limit of 10 rounds, scored as a
         * tournament round, 18.9% against 16.0%.
         */
        public static final Params DEFAULT = new Params(8, 3, 2, 70, 74, 29, 37, 68, 15, 87, 40, -1, 43, 23, 9);

        /** These numbers with one changed, by its component name (an int one truncated). */
        public static Params with(Params p, String name, double value) {
            var comps = Params.class.getRecordComponents();
            Object[] args = new Object[comps.length];
            Class<?>[] types = new Class<?>[comps.length];
            boolean found = false;
            try {
                for (int i = 0; i < comps.length; i++) {
                    types[i] = comps[i].getType();
                    args[i] = comps[i].getAccessor().invoke(p);
                    if (comps[i].getName().equals(name)) {
                        args[i] = types[i] == int.class ? (Object) (int) value : (Object) value;
                        found = true;
                    }
                }
                if (!found) {
                    throw new IllegalArgumentException("no parameter " + name);
                }
                return Params.class.getDeclaredConstructor(types).newInstance(args);
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException(e);
            }
        }
    }

    /** A step of the plan's combos played now: above every other option. */
    static final double STEP = 200;

    /** About what is drawn between two discard phases: with no more left in the library a recursion is due. */
    private static final int LAST_DRAWS = 6;

    /** The bot's own numbers; once its deck is known, with its plan's applied ({@link #params}). */
    private final Params base;
    private Params params;
    private final DeckPlan.Library plans;
    /** The plan for the deck it plays, once the first question has told it which (null: none). */
    private DeckPlan plan;
    private boolean bound;
    private final Random random;
    /** Abilities used this turn, so a repeatable one can't loop: option id → count. */
    private final Map<String, Integer> uses = new HashMap<>();
    private int usesTurn = -1;
    /**
     * Block attempts made this turn, "acting minion:blocker". A minion may attempt to block as often as its Methuselah
     * wishes (Rulebook p. 25), so declining is the agent's part: the bot attempts once per minion and action, since
     * nothing it does would make a failed attempt succeed the next time.
     */
    private final java.util.Set<String> attempts = new java.util.HashSet<>();

    public RuleBot(long seed) {
        this(seed, Params.DEFAULT);
    }

    public RuleBot(long seed, Params params) {
        this(seed, params, DeckPlan.Library.NONE);
    }

    /** A rule bot that plays its deck to its plan, if {@code plans} has one for it (docs/design.md, Deck plans). */
    public RuleBot(long seed, Params params, DeckPlan.Library plans) {
        this.random = new Random(seed);
        this.base = params;
        this.params = params;
        this.plans = plans;
    }

    /** The plan it plays to, or null; known once it has been asked a question. */
    public DeckPlan plan() {
        return plan;
    }

    @Override
    public String choose(PlayerView v, Question q) {
        observe(v);
        Question.Option best = null;
        double bestScore = Double.NEGATIVE_INFINITY;
        for (Question.Option o : q.options()) {
            double s = (excluded(v, q, o) ? -1 : score(v, q, o)) + random.nextDouble() * 0.01;
            if (s > bestScore) {
                best = o;
                bestScore = s;
            }
        }
        record(v, q, best);
        return best.id();
    }

    /** Starts a new turn's memory when the turn changes. */
    void observe(PlayerView v) {
        if (!bound) { // a Methuselah is named after their deck
            bound = true;
            plan = plans.forDeck(v.name(v.seat()));
            params = plan == null ? base : plan.params(base);
        }
        if (v.turnNumber() != usesTurn) {
            uses.clear();
            attempts.clear();
            usesTurn = v.turnNumber();
        }
    }

    /** An option the bot won't take again: a block it already attempted this action, an ability used twice this turn. */
    boolean excluded(PlayerView v, Question q, Question.Option o) {
        if (o.id().startsWith("use:") && uses.getOrDefault(o.id(), 0) >= 2) {
            return true;
        }
        return q.kind().equals("action.block") && !o.pass() && v.action() != null
                && attempts.contains(v.action().acting() + ":" + o.id());
    }

    /** The biggest bleed against the bot it has seen from its predator's minions. */
    private int predatorBleed;

    /** Remembers the choice, whoever made it (the search bot records its own choices here too). */
    void record(PlayerView v, Question q, Question.Option chosen) {
        PlayerView.ActionInfo a = v.action();
        if (a != null && "bleed".equals(a.kind()) && a.target() == v.seat() && a.actingSeat() == v.predator(v.seat())) {
            predatorBleed = Math.max(predatorBleed, v.bleedAmount());
        }
        if (chosen.id().startsWith("use:")) {
            uses.merge(chosen.id(), 1, Integer::sum);
        }
        if (q.kind().equals("action.block") && !chosen.pass() && v.action() != null) {
            attempts.add(v.action().acting() + ":" + chosen.id());
        }
    }

    private double score(PlayerView v, Question q, Question.Option o) {
        if (tactics.contains(Tactic.BARGAIN) && breaks(v, q, o)) {
            return -1000; // its word is kept: the option the promise rules out is the last resort
        }
        double s = rules(v, q, o);
        return plan == null ? s : planned(v, q, o, s);
    }

    private double rules(PlayerView v, Question q, Question.Option o) {
        if (bruise()) {
            Double b = bruise(v, q, o);
            if (b != null) {
                return b;
            }
        }
        return switch (q.kind()) {
            case "minion.action" -> minionAction(v, o);
            case "master" -> master(v, o);
            case "influence" -> influence(v, o);
            case "unlock" -> o.pass() ? 0 : o.id().equals("withdraw") ? -1 : o.id().startsWith("trigger:") ? 30 : 40; // its own effects first; never withdraws
            case "unlock.contest" -> o.id().startsWith("contest:pay") ? 10 : 0; // keep a title while blood lasts
            // a contested card: 1 pool each turn while the pool is well clear of the reserve's half
            case "unlock.contest_card" -> o.id().startsWith("contestcard:pay") == v.pool(v.seat()) > params.reserve() / 2 + 1 ? 10 : 0;
            case "discard" -> discard(v, o);
            case "action.block" -> block(v, o);
            case "action.after" -> o.pass() ? 0 : o.id().startsWith("after:") ? 5 : 20; // cards before the damage
            case "action.modifiers" -> o.pass() ? 0 : modifier(v, o);
            case "action.announced", "action.reactions", "action.blocked",
                 "block.stealth", "block.intercept", "combat.prevent", "action.would_gain" -> o.pass() ? 0 : params.modifier();
            case "referendum.polling" -> polling(v, q, o);
            case "effect.allocate" -> allocate(v, q, o);
            case "effect.choose", "play.target", "ability.target", "action.target" -> target(v, q, o);
            case "effect.may", "torpor.diablerie", "diablerie.equipment" -> o.pass() ? 0 : 10;
            case "effect.either" -> -q.options().indexOf(o);
            case "combat.strike" -> strike(v, q, o);
            case "combat.maneuver", "combat.press" -> o.pass() ? 0 : -1;
            case "rescue.cost" -> rescueCost(v, q, o);
            case "bargain.offer", "bargain.answer" -> o.pass() ? 0 : !truce(v) ? -1 : o.id().equals("accept:" + Bargains.NO_POOL)
                    && v.seat() == v.turnPlayer() && v.hand().stream().anyMatch(h -> poolVote(v, h)) ? -1
                    : o.id().endsWith(":" + Bargains.NO_POOL) && !o.id().startsWith("accept") ? 5 : 10;
            case "bargain.plea" -> o.pass() ? 0 : plea(v, o);
            case "bargain.plea_answer" -> o.pass() ? 0 : pleaAnswer(v, q, o);
            case "bargain.counter" -> o.pass() ? 0 : o.id().equals(Bargains.VOTE_SAFE) ? 10 : 5;
            case "minion.take_action" -> o.pass() ? 0 : offTurn(v, o); // the Enkil Cog: take the action
            // a cancel of another Methuselah's card as it is played (Bollix, Direct Intervention), a card as a block is
            // attempted, a cost reduction (The Shard), an "as enters play" ability, phase abilities of the others
            // an action in another Methuselah's minion phase (Madness Network) is scored as one in its own: a full
            // vampire doesn't hunt there, locking itself for nothing
            case "minion.others" -> o.pass() ? 0 : o.id().startsWith("use:") ? offTurnUse(v, o) : offTurn(v, o);
            case "card.as_played", "block.attempt", "play.cost", "enters_play", "phase.others" ->
                    o.pass() ? 0 : 15;
            case "play.reduce" -> o.id().equals("pool") ? 1 : 0; // blood is a minion's life; pool is the bot's
            case "replace.extra" -> o.pass() ? 0 : 10; // Learjet: more cards to choose from
            // trophies for burning a Red List minion: one for its vampire; its own unawarded ones only to its own vampire
            case "trophy.search" -> o.pass() ? 0 : 10;
            case "trophy.move" -> o.pass() ? 0 : q.prompt().contains(" to ") && ownVampireNamed(v, q.prompt()) ? 10 : -1;
            case "replace" -> o.id().startsWith("from:") ? 10 : o.id().equals("own") ? 5 : 1; // Agaitas: the prey's
            case "hand.discard" -> -keep(v, num(o.id().split(":")[1]));
            // an auction (Malkavian Time Auction, Hostile Takeover): the lowest bid, up to 3 pool, while the pool stays
            // above the reserve; the secret numbers (Game of Malkav) are its random tie-break
            case "auction.bid" -> {
                if (o.pass()) {
                    yield 0;
                }
                int bid = num(o.id().split(":")[1]);
                yield bid <= 3 && v.pool(v.seat()) - bid >= params.reserve() ? 5 - bid : -1;
            }
            default -> o.pass() ? 1 : 0; // a question it doesn't know: decline, so it never loops on one
        };
    }

    // ---- the bruise style (DeckPlan.Style.BRUISE) ---------------------------------------------------------------------

    private boolean bruise() {
        return plan != null && plan.style() == DeckPlan.Style.BRUISE;
    }

    /** Methuselahs still in the game. */
    private static int left(PlayerView v) {
        int n = 0;
        for (int s = 0; s < v.players(); s++) {
            if (!v.ousted(s)) {
                n++;
            }
        }
        return n;
    }

    /**
     * The bruise style's answer, or null to leave it to the rules: combat cards in every combat window, every block
     * it may make, and presses to continue and rush actions (Abuse of Power) only once the table is down to three.
     */
    private Double bruise(PlayerView v, Question q, Question.Option o) {
        switch (q.kind()) {
            case "combat.before_strikes", "combat.round_ends", "action.after_combat", "combat.maneuver" -> {
                return o.pass() ? 0.0 : params.modifier();
            }
            case "combat.press" -> {
                if (o.pass()) {
                    return 0.0;
                }
                return pressOn(v) ? params.modifier() : -1.0;
            }
            case "action.block" -> {
                if (o.pass() || v.action() == null) {
                    return null;
                }
                int blocker = num(o.id().split(":")[1]);
                return v.card(blocker).counters() == 0 ? -1.0 : params.blockBleed() + v.card(blocker).counters();
            }
            case "minion.action" -> {
                // no rush actions while four or more are left: a beaten neighbour stops playing for the table
                return left(v) > 3 && rush(v, o) ? -1.0 : null;
            }
            default -> {
                return null;
            }
        }
    }

    /** A minion action that enters combat (Abuse of Power, Pillars Fall: "enter combat with a minion"). */
    private static boolean rush(PlayerView v, Question.Option o) {
        String[] p = o.id().split(":");
        if (!p[0].equals("act") || p.length < 2 || !visible(v, num(p[1]))) {
            return false;
        }
        return CardSense.calls(v.program(num(p[1]))).contains("enter_combat");
    }

    /**
     * Whether to press on in this combat: only once three or fewer are left, both opponents then neighbours. Before that
     * the combat is won, not pressed: a beaten neighbour stops playing for the table, and a cross-table minion (an ally
     * of the moment that blocked) has no reason to be sent to torpor.
     */
    private static boolean pressOn(PlayerView v) {
        return left(v) <= 3;
    }

    // ---- the plan ---------------------------------------------------------------------------------------------------

    private static final java.util.regex.Pattern SUPERIOR = java.util.regex.Pattern.compile("\\[[A-Z]{3}]");
    private static final java.util.regex.Pattern INFERIOR = java.util.regex.Pattern.compile("\\[[a-z]{3}]");

    /**
     * The plan's say on an option the rules scored {@code s}: a card play ({@code play:card:mode:minion[:X]},
     * {@code act:card:mode:minion}) that is a step of a combo whose conditions hold for that minion scores above
     * everything else (an earlier step, then the superior mode unless the step names one, first; with X, the X the
     * step asks for); a card the
     * plan reserves is not played otherwise while the hand holds no more than the reserve; a card with a score of its
     * own in the plan gets it, unless the rules turn it down.
     */
    private double planned(PlayerView v, Question q, Question.Option o, double s) {
        String[] p = o.id().split(":");
        if (!(p[0].equals("play") || p[0].equals("act")) || p.length < 4 || !visible(v, num(p[1]))) {
            return s;
        }
        int cardId = v.card(num(p[1])).cardId();
        int minion = num(p[3]);
        int x = p[0].equals("play") && p.length > 4 ? num(p[4]) : -1;
        if (minion >= 0 && visible(v, minion)) {
            int actor = v.card(minion).cardId();
            double best = Double.NEGATIVE_INFINITY;
            for (DeckPlan.Combo c : plan.combos()) {
                if (!plan.by(c, actor) || !DeckPlan.all(c.when(), v, minion)) {
                    continue;
                }
                for (int i = 0; i < c.steps().size(); i++) {
                    DeckPlan.Step step = c.steps().get(i);
                    if (!step.cards().contains(cardId) || !DeckPlan.all(step.when(), v, minion)) {
                        continue;
                    }
                    boolean superior = SUPERIOR.matcher(o.label()).find();
                    boolean inferior = !superior && INFERIOR.matcher(o.label()).find();
                    if (step.mode() == DeckPlan.Mode.SUPERIOR && inferior || step.mode() == DeckPlan.Mode.INFERIOR && superior) {
                        continue;
                    }
                    double score = STEP - i + (superior ? 0.5 : 0);
                    if (step.x() != null && x >= 0) {
                        score -= 5 * Math.abs(x - step.x().of(v.card(minion).counters()));
                    }
                    best = Math.max(best, score);
                }
            }
            if (best > Double.NEGATIVE_INFINITY) {
                return best;
            }
        }
        Map.Entry<Set<Integer>, Integer> r = plan.reserveOf(cardId);
        if (r != null && DeckPlan.inHand(v, r.getKey()) <= r.getValue()) {
            return -1;
        }
        Double own = plan.cards().get(cardId);
        return own == null || s < 0 ? s : own;
    }

    // ---- the turn's own phases ------------------------------------------------------------------------------------

    // ---- bleeding with the table in mind --------------------------------------------------------------------------
    //
    // A Methuselah cannot play an out-of-turn master card on their own turn (Rulebook p. 9), so a bleed against the prey
    // in the prey's own minion phase, once the prey has passed and the impulse comes round (Madness Network, the Enkil
    // Cog), cannot be answered with Archon Investigation ("bleed amount is 4 or more"), and the prey's minions have
    // mostly acted by then. A bounce (Deflection) sends a big bleed to whoever its player likes, so the bleed is kept
    // below the pool of any other Methuselah it would oust.

    /** The bleeding tactics; all on by default, each can be turned off to measure it. */
    public enum Tactic {
        /** A minion that may act in the prey's minion phase holds its action for it (Madness Network, Enkil Cog). */
        HOLD,
        /** Bleed modifiers stop below 4 against a Methuselah who may answer with Archon Investigation. */
        ARCHON,
        /** Bleed modifiers stop below the pool of a Methuselah a bounce could oust. */
        BOUNCE,
        /** No Archon caution for a minion whose burning brings the next one (Soul Gem of Etrius): it only loses the bleed. */
        GEM,
        /** A bleed that may pick its target (Kindred Spirits) avoids Methuselahs with a ready unlocked intercept minion. */
        WALLS,
        /** Votes on another Methuselah's referendum by its terms (Kine points on its prey, none on itself), not always against. */
        VOTES,
        /**
         * Allocates a referendum's burn points to buy a vote lock: with one, all but 1 to the prey and 1 to the predator;
         * without, 1 to the prey of the cross-table Methuselah whose votes give it one.
         */
        DEAL,
        /**
         * A referendum that burns pool (Kine Resources Contested) is called above a bleed when the bot has, or can buy, a
         * vote lock and neither its prey nor its predator (both may block it) has a ready unlocked intercept minion.
         */
        POLITICS,
        /**
         * Strikes a truce for the turn with its prey or its predator (no bleed against no block) when it suits it, keeps
         * every promise it made, and deals with nobody who broke one to it (docs/design.md, Bots → Bargains).
         */
        BARGAIN,
        /** As the prey, offers and accepts the truce too (giving up blocks of the turn player's actions for a turn). */
        TRUCE_AS_PREY,
        /**
         * No truce with the table's threat: the Methuselah with the most ready minions, or the most victory points (the
         * user's advice: a swarm like Clown Car has to be killed early at any cost).
         */
        THREAT,
        /** Asks for rescues across the table, grants them when it has a minion to spare, and pays with its votes. */
        PLEA
    }

    private java.util.EnumSet<Tactic> tactics = java.util.EnumSet.allOf(Tactic.class);

    /** This bot with only these tactics. */
    public RuleBot tactics(java.util.Collection<Tactic> on) {
        tactics = on.isEmpty() ? java.util.EnumSet.noneOf(Tactic.class) : java.util.EnumSet.copyOf(on);
        return this;
    }

    /** Whether a minion of the bot's may take an action in another Methuselah's minion phase. */
    private static boolean actsOffTurn(PlayerView v, int m) {
        if (!visible(v, m) || v.card(m).locked()) {
            return false;
        }
        for (int a : v.card(m).attached()) {
            if (visible(v, a) && !v.card(a).locked() && abilityCalls(v.program(a), "take_action")) {
                return true; // an Enkil Cog: lock it to take an action
            }
        }
        List<String> clans = v.program(m).traits().clans();
        for (int s = 0; s < v.players(); s++) {
            for (int c : v.publicZone(s, Zone.IN_PLAY)) {
                for (Ir.ModeProgram mode : v.program(c).modes()) {
                    for (Ir.StaticEffect st : mode.statics()) {
                        for (Ir.Invoke inv : invokes(st.body())) {
                            if (inv.primitive().name().equals("off_turn_actions") && inv.args().stream()
                                    .anyMatch(x -> x instanceof Ir.Const k && clans.contains(String.valueOf(k.value())))) {
                                return true; // Madness Network: unlocked Malkavians act in any minion phase
                            }
                        }
                    }
                }
            }
        }
        return false;
    }

    /** Whether a minion can unlock itself in an unlock phase (Homunculus), so it may act now and again later. */
    private static boolean unlocksItself(PlayerView v, int m) {
        for (int a : v.card(m).attached()) {
            if (visible(v, a) && abilityCalls(v.program(a), "unlock")) {
                return true;
            }
        }
        return false;
    }

    private static boolean abilityCalls(Ir.CardProgram p, String primitive) {
        int n = p.modes().stream().mapToInt(x -> x.abilities().size()).max().orElse(0);
        for (int i = 0; i < n; i++) {
            if (CardSense.abilityCalls(p, i).contains(primitive)) {
                return true;
            }
        }
        return false;
    }

    /** Every call in an effect, whatever it is nested in. */
    private static List<Ir.Invoke> invokes(Ir.Effect e) {
        List<Ir.Invoke> out = new ArrayList<>();
        invokes(e, out);
        return out;
    }

    private static void invokes(Ir.Effect e, List<Ir.Invoke> out) {
        switch (e) {
            case null -> {
            }
            case Ir.Invoke inv -> out.add(inv);
            case Ir.Seq s -> s.steps().forEach(x -> invokes(x, out));
            case Ir.Together g -> g.parts().forEach(x -> invokes(x, out));
            case Ir.If i -> {
                invokes(i.then(), out);
                invokes(i.otherwise(), out);
            }
            case Ir.Either x -> x.options().forEach(o -> invokes(o, out));
            case Ir.May m -> invokes(m.body(), out);
            case Ir.Choose c -> invokes(c.body(), out);
            case Ir.ForEach f -> invokes(f.body(), out);
            case Ir.Lasting l -> invokes(l.body(), out);
            case Ir.On o -> invokes(o.body(), out);
            default -> {
            }
        }
    }

    /** The bleed a card's mode adds ({@code bleed(this, +N)}), 0 if none. */
    private static int bleedBonus(Ir.CardProgram p, int mode) {
        if (mode < 0 || mode >= p.modes().size() || p.modes().get(mode).play() == null) {
            return 0;
        }
        int total = 0;
        for (Ir.Invoke inv : invokes(p.modes().get(mode).play().effect())) {
            if (inv.primitive().name().equals("bleed")) {
                for (Ir.Expr x : inv.args()) {
                    if (x instanceof Ir.Const k && k.value() instanceof Number n && n.intValue() > 0) {
                        total += n.intValue();
                    }
                }
            }
        }
        return total;
    }

    /** The most bleed a minion of the bot's could reach: its own and the best bleed modifier in hand. */
    private static int reachable(PlayerView v, int m) {
        Integer b = v.program(m).traits().bleed();
        int base = b == null ? 1 : b;
        for (int a : v.card(m).attached()) {
            if (visible(v, a) && v.program(a).modes().stream().flatMap(x -> x.statics().stream())
                    .anyMatch(st -> invokes(st.body()).stream().anyMatch(i -> i.primitive().name().equals("bleed")))) {
                base++; // the Enkil Cog's +1 bleed
            }
        }
        int best = 0;
        for (int h : v.hand()) {
            Ir.CardProgram c = v.program(h);
            if (c.traits().types().contains(CardType.ACTION_MODIFIER)) {
                for (int i = 0; i < c.modes().size(); i++) {
                    best = Math.max(best, bleedBonus(c, i));
                }
            }
        }
        return base + best;
    }

    /** The minion an action option is for, -1 if none ({@code bleed:m}, {@code act:card:mode:m}, ...). */
    private static int actor(String[] p) {
        if (p.length < 2 || p[0].equals("pass") || p[0].equals("use")) {
            return -1;
        }
        return num((p[0].equals("act") || p[0].equals("useact")) && p.length > 3 ? p[3] : p[1]);
    }

    /** Whether an action option is a bleed: the basic one, or an action card's bleed. */
    private static boolean bleeds(PlayerView v, String[] p) {
        if (p[0].equals("bleed")) {
            return true;
        }
        if (!p[0].equals("act") || p.length < 4) {
            return false;
        }
        List<Ir.ModeProgram> modes = v.program(num(p[1])).modes();
        int mode = num(p[2]);
        Ir.Play play = mode < modes.size() ? modes.get(mode).play() : null;
        return play != null && play.act() != null && "bleed".equals(play.act().kind());
    }

    /**
     * In its own minion phase, whether a minion holds its action for the prey's: it may act there, can't unlock itself
     * to act twice (Homunculus), and can't reach the prey's pool now.
     */
    private boolean holds(PlayerView v, String[] p) {
        int m = actor(p);
        if (!tactics.contains(Tactic.HOLD) || v.turnPlayer() != v.seat() || m < 0 || !visible(v, m)
                || p[0].equals("leave_torpor") || p[0].equals("rescue") || !actsOffTurn(v, m) || unlocksItself(v, m)) {
            return false;
        }
        int prey = v.prey(v.seat());
        return prey == v.seat() || reachable(v, m) < v.pool(prey);
    }

    /** A minion's action in another Methuselah's minion phase: its bleeds there in the prey's above all. */
    private double offTurn(PlayerView v, Question.Option o) {
        double s = minionAction(v, o);
        String[] p = o.id().split(":");
        if (s < 0 || !tactics.contains(Tactic.HOLD) || !bleeds(v, p)) {
            return s;
        }
        return v.turnPlayer() == v.prey(v.seat()) ? s + 20 : -1;
    }

    /** A phase ability in another Methuselah's minion phase; the Enkil Cog's action only in the prey's. */
    private double offTurnUse(PlayerView v, Question.Option o) {
        String[] p = o.id().split(":");
        if (tactics.contains(Tactic.HOLD) && p.length > 2 && visible(v, num(p[1]))
                && CardSense.abilityCalls(v.program(num(p[1])), num(p[2])).contains("take_action")) {
            return v.turnPlayer() == v.prey(v.seat()) ? 15 : -1;
        }
        return 15;
    }

    /**
     * An action modifier of the bot's own bleed: one that adds bleed stops below 4 against a Methuselah who may play
     * Archon Investigation now (not on their own turn; across the table only against a leading bot), and below the pool
     * of anyone else a bounce could oust, unless the bleed ousts its target and no bounce is in sight.
     */
    private double modifier(PlayerView v, Question.Option o) {
        double s = params.modifier();
        PlayerView.ActionInfo a = v.action();
        String[] p = o.id().split(":");
        if (a == null || !"bleed".equals(a.kind()) || a.actingSeat() != v.seat() || a.target() < 0
                || !p[0].equals("play") || p.length < 3 || !visible(v, num(p[1]))) {
            return s;
        }
        int bonus = bleedBonus(v.program(num(p[1])), num(p[2]));
        if (bonus <= 0) {
            return s;
        }
        int t = a.target();
        int after = v.bleedAmount() + bonus;
        if (tactics.contains(Tactic.BOUNCE) && bounces(v, t)) {
            for (int x = 0; x < v.players(); x++) {
                if (x != v.seat() && x != t && !v.ousted(x) && v.pool(x) <= after) {
                    return -1; // bounced there, it ousts someone and the point goes to someone else
                }
            }
        }
        if (after >= v.pool(t)) {
            return s; // it ousts the target: worth an Archon Investigation
        }
        if (tactics.contains(Tactic.ARCHON) && after >= 4 && v.turnPlayer() != t
                && (t == v.prey(v.seat()) || leading(v)) && !(tactics.contains(Tactic.GEM) && burnsFree(v, a.acting()))) {
            return -1;
        }
        return s;
    }

    /** Whether a minion carries a card that acts when it is burned (Soul Gem of Etrius: the next vampire comes in). */
    private static boolean burnsFree(PlayerView v, int m) {
        return visible(v, m) && v.card(m).attached().stream().anyMatch(c -> visible(v, c) && v.program(c).modes().stream()
                .flatMap(x -> x.triggers().stream()).anyMatch(tr -> tr.on() != null
                        && tr.on().timing().name().equals("bearer_burned")));
    }

    /** A Methuselah's ready unlocked minions with intercept from their own card or a card on them. */
    private static int walls(PlayerView v, int seat) {
        int n = 0;
        for (int m : v.publicZone(seat, Zone.READY)) {
            if (!visible(v, m) || v.card(m).locked()) {
                continue;
            }
            List<Integer> cards = new ArrayList<>(v.card(m).attached());
            cards.add(m);
            if (cards.stream().anyMatch(c -> visible(v, c) && v.program(c).modes().stream()
                    .flatMap(x -> x.statics().stream())
                    .anyMatch(st -> invokes(st.body()).stream().anyMatch(i -> i.primitive().name().equals("intercept"))))) {
                n++;
            }
        }
        return n;
    }

    /** Whether a Methuselah has a ready unlocked vampire with a Discipline a bounce needs (Dominate, Auspex). */
    private static boolean bounces(PlayerView v, int seat) {
        for (int m : v.publicZone(seat, Zone.READY)) {
            if (!visible(v, m) || v.card(m).locked() || !v.program(m).traits().crypt()
                    || v.program(m).traits().disciplines().isEmpty()) {
                continue;
            }
            for (DisciplineLevel d : v.program(m).traits().disciplines().getFirst()) {
                String code = d.toString().toLowerCase(java.util.Locale.ROOT);
                if (code.contains("dom") || code.contains("aus")) {
                    return true;
                }
            }
        }
        return false;
    }

    /** Whether the bot leads the table: the most victory points, and at least as much pool as anyone. */
    private static boolean leading(PlayerView v) {
        for (int x = 0; x < v.players(); x++) {
            if (x != v.seat() && !v.ousted(x)
                    && (v.vp(x).compareTo(v.vp(v.seat())) > 0 || v.pool(x) > v.pool(v.seat()))) {
                return false;
            }
        }
        return true;
    }

    private double minionAction(PlayerView v, Question.Option o) {
        double s = minionAction0(v, o);
        String[] q = o.id().split(":");
        if (tactics.contains(Tactic.HOLD) && q[0].equals("use") && q.length > 2 && visible(v, num(q[1]))
                && CardSense.abilityCalls(v.program(num(q[1])), num(q[2])).contains("take_action")) {
            return v.turnPlayer() == v.seat() ? -1 : s; // the Enkil Cog on its own turn: the vampire acts anyway
        }
        if (s > 0 && holds(v, q)) {
            return -1; // held for the prey's minion phase
        }
        String[] p = o.id().split(":");
        if (plan == null || s < 0 || p.length < 2 || p[0].equals("pass")) {
            return s;
        }
        // the minion is the second part (hunt:m, bleed:m) or, for a card, the fourth (act:card:mode:m)
        int m = num(p[0].equals("act") && p.length > 3 ? p[3] : p[1]);
        if (!visible(v, m) || p[0].equals("hunt") || p[0].equals("leave_torpor")) {
            return s;
        }
        Set<DeckPlan.Role> roles = plan.rolesOf(v.card(m).cardId());
        if (roles.contains(DeckPlan.Role.SUPPORT)) {
            return -1;
        }
        return s + (roles.contains(DeckPlan.Role.ACTS) ? 10 : 0) - (roles.contains(DeckPlan.Role.BLOCKER) ? 40 : 0);
    }

    private double minionAction0(PlayerView v, Question.Option o) {
        String[] p = o.id().split(":");
        switch (p[0]) {
            case "pass" -> {
                return 0;
            }
            case "leave_torpor" -> {
                return 90;
            }
            case "rescue" -> {
                if (controller(v, num(p[2])) == v.seat()) {
                    return 80;
                }
                // a promised one, by the minion that bleeds for the least
                return promisedRescue(v, num(p[2])) ? 100 - reachable(v, num(p[1])) : -1; // its word comes first
            }
            case "diablerise" -> {
                return controller(v, num(p[2])) == v.seat() ? -1 : params.diablerise();
            }
            case "hunt" -> {
                int m = num(p[1]);
                int blood = v.card(m).counters();
                int capacity = capacity(v, m);
                return blood <= params.huntLow() ? 70 : blood < capacity ? 20 : -1;
            }
            case "bleed" -> {
                Integer b = v.program(num(p[1])).traits().bleed();
                return params.bleed() + (b == null ? 1 : b);
            }
            case "act" -> {
                Ir.CardProgram c = v.program(num(p[1]));
                return c.traits().types().contains(CardType.EQUIPMENT) ? params.equip()
                        : c.traits().types().contains(CardType.POLITICAL_ACTION) ? political(v, c) : params.actionCard();
            }
            case "useact" -> {
                int card = num(p[1]);
                if (controller(v, card) == v.seat()) {
                    // a tutor of its own (Mistress Fanchon's search): below a bleed, above a hunt that isn't needed
                    return CardSense.abilityCalls(v.program(card), num(p[2])).contains("move_to_hand") ? TUTOR : -1;
                }
                return 45; // burn an opponent's card
            }
            case "equipfrom", "redlist" -> {
                return -1; // moving equipment between its own minions, hunting a Red List minion: no rule of thumb yet
            }
            default -> {
                return 0;
            }
        }
    }

    /**
     * The score of an ability action of its own that brings a library card to hand (Mistress Fanchon's search): taken
     * when nothing better is on offer. Measured above a bleed when the hand lacks what the deck needs, it lost (Magebabes
     * 16.0% to 11.1-15.0%, 1000 games each): the search costs her +3 bleed.
     */
    static final double TUTOR = 40;

    /** The question names, after " to ", a ready vampire of its own (a trophy moved to it). */
    private static boolean ownVampireNamed(PlayerView v, String title) {
        String name = title.substring(title.lastIndexOf(" to ") + 4).replaceAll("[?]$", "");
        for (int m : v.publicZone(v.seat(), Zone.READY)) {
            if (visible(v, m) && v.program(m).name().equals(name)) {
                return true;
            }
        }
        return false;
    }

    /** Its own cards in hand, in play (on its minions too) or used (ash heap), by card id. */
    private static java.util.Set<Integer> found(PlayerView v) {
        java.util.Set<Integer> out = new java.util.HashSet<>();
        for (int h : v.hand()) {
            out.add(v.program(h).id());
        }
        for (Zone z : List.of(Zone.READY, Zone.IN_PLAY, Zone.ASH_HEAP)) {
            for (int m : v.publicZone(v.seat(), z)) {
                if (visible(v, m)) {
                    out.add(v.program(m).id());
                    for (int x : v.card(m).attached()) {
                        if (visible(v, x)) {
                            out.add(v.program(x).id());
                        }
                    }
                }
            }
        }
        return out;
    }

    private static boolean hiddenFrom(PlayerView v, int c) {
        try {
            v.card(c);
            return false;
        } catch (IllegalArgumentException e) {
            return true;
        }
    }

    /**
     * How much it wants a card searched out of its library: the plan's {@code search} list first; otherwise what the
     * hand lacks (a reaction, an action modifier), equipment, or a referendum that burns pool when it can buy a vote lock;
     * less for a card it already holds.
     */
    private double wanted(PlayerView v, String name) {
        Ir.CardProgram c;
        try {
            c = v.registry().byName(name);
        } catch (IllegalArgumentException e) {
            return 20;
        }
        java.util.Set<String> held = new java.util.HashSet<>();
        java.util.Set<CardType> types = java.util.EnumSet.noneOf(CardType.class);
        for (int h : v.hand()) {
            Ir.CardProgram hp = v.program(h);
            held.add(hp.name());
            types.addAll(hp.traits().types());
        }
        if (plan != null && !plan.search().isEmpty()) {
            List<java.util.Set<Integer>> search = plan.search();
            java.util.Set<Integer> found = found(v);
            for (int i = 0; i < search.size(); i++) {
                if (search.get(i).contains(c.id())) {
                    return found.contains(c.id()) ? 30 - i : 100 - i; // one in hand, in play or used: later
                }
            }
            return 20;
        }
        double score = held.contains(name) ? 15 : 20;
        List<CardType> t = c.traits().types();
        if (t.contains(CardType.REACTION) && !types.contains(CardType.REACTION)) {
            score += 15;
        }
        if (t.contains(CardType.ACTION_MODIFIER) && !types.contains(CardType.ACTION_MODIFIER)) {
            score += 10;
        }
        if (t.contains(CardType.EQUIPMENT)) {
            score += 8;
        }
        String text = c.traits().text().toLowerCase();
        if (t.contains(CardType.POLITICAL_ACTION) && text.contains("allocate") && text.contains("burn") && canLock(v)) {
            score += 12;
        }
        return score;
    }

    /** Whether an option goes against a promise it made: a bleed of a Methuselah, or a block of one's actions. */
    private static boolean breaks(PlayerView v, Question q, Question.Option o) {
        if (o.pass() || v.promises().isEmpty()) {
            return false;
        }
        int me = v.seat();
        if (q.kind().equals("action.block") && v.action() != null) {
            return v.promised(me, Bargains.NO_BLOCK, v.action().actingSeat());
        }
        if (q.kind().equals("minion.action") || q.kind().equals("minion.take_action")) {
            int prey = v.prey(me);
            String[] p = o.id().split(":");
            if (p[0].equals("act") && v.promised(me, Bargains.NO_POOL, prey) && poolVote(v, num(p[1]))) {
                return true;
            }
            if (!v.promised(me, Bargains.NO_BLEED, prey)) {
                return false;
            }
            if (p[0].equals("bleed")) {
                return true;
            }
            if (p[0].equals("act") && p.length > 2) {
                Ir.ModeProgram m = v.program(num(p[1])).modes().get(num(p[2]));
                return m.play() != null && m.play().act() != null && "bleed".equals(m.play().act().kind());
            }
        }
        return false;
    }

    /**
     * Whether a truce for this turn (the turn player doesn't bleed its prey, the prey doesn't block the turn player's
     * actions) suits it. As the turn player: it holds undirected plays (political actions, equipment, allies, retainers,
     * undirected action cards), its prey has a minion to block them, and its bleed couldn't oust the prey anyway. As
     * the prey: the turn player's ready unlocked minions bleed for 2 or more. Never with someone who broke a promise to it.
     */
    private boolean truce(PlayerView v) {
        if (!tactics.contains(Tactic.BARGAIN)) {
            return false;
        }
        int me = v.seat();
        int t = v.turnPlayer();
        int other = me == t ? v.prey(t) : t;
        if (grudge(v, other)) {
            return false;
        }
        if (me != t && !tactics.contains(Tactic.TRUCE_AS_PREY)) {
            return false;
        }
        if (tactics.contains(Tactic.THREAT) && threat(v) == other) {
            return false; // the table's threat (a swarm like Clown Car) is fought, not given a quiet turn
        }
        if (me == t) {
            int undirected = 0;
            for (int h : v.hand()) {
                Ir.CardProgram c = v.program(h);
                List<CardType> types = c.traits().types();
                if (types.contains(CardType.POLITICAL_ACTION) || types.contains(CardType.EQUIPMENT)
                        || types.contains(CardType.ALLY) || types.contains(CardType.RETAINER)) {
                    undirected++;
                } else if (types.contains(CardType.ACTION) && c.modes().stream().anyMatch(m -> m.play() != null
                        && m.play().act() != null && !"bleed".equals(m.play().act().kind()) && !m.play().act().directed())) {
                    undirected++;
                }
            }
            int bleed = 0;
            for (int m : v.publicZone(me, Zone.READY)) {
                if (visible(v, m) && !v.card(m).locked()) {
                    bleed += reachable(v, m);
                }
            }
            return undirected > 0 && unlockedMinions(v, other) > 0 && bleed < v.pool(other);
        }
        int threat = 0;
        for (int m : v.publicZone(t, Zone.READY)) {
            if (visible(v, m) && !v.card(m).locked()) {
                Integer b = v.program(m).traits().bleed();
                threat += b == null ? 1 : b;
            }
        }
        return threat >= 2;
    }

    /** Whether the card is a political action whose terms may cost somebody pool. */
    private static boolean poolVote(PlayerView v, int card) {
        var traits = v.program(card).traits();
        return traits.types().contains(CardType.POLITICAL_ACTION) && Bargains.burnsPool(traits.text());
    }

    /** Whether the other Methuselah broke a promise to it. */
    private static boolean grudge(PlayerView v, int other) {
        return v.promises().stream().anyMatch(p -> p.broken() && p.by() == other && p.other() == v.seat());
    }

    /** Asks for the vampire of the highest capacity, first of all for its votes with the pool clause, else for nothing. */
    private double plea(PlayerView v, Question.Option o) {
        if (!tactics.contains(Tactic.PLEA)) {
            return -1;
        }
        String[] p = o.id().split(":");
        return 10 + capacity(v, num(p[1])) + (p.length < 3 ? 0 : p[2].equals(Bargains.VOTE_SAFE) ? 0.5 : -0.5);
    }

    /**
     * Grants a rescue when a minion can be spared (two ready unlocked ones, or one and votes in return while it holds a
     * political action), never to the table's threat or to someone who broke a promise to it. Asks for the votes when
     * they aren't offered and it holds a political action.
     */
    private double pleaAnswer(PlayerView v, Question q, Question.Option o) {
        int other = controller(v, num(o.id().split(":")[1]));
        if (!tactics.contains(Tactic.PLEA) || grudge(v, other) || threat(v) == other) {
            return -1;
        }
        boolean politics = v.hand().stream().anyMatch(h -> v.program(h).traits().types().contains(CardType.POLITICAL_ACTION));
        boolean paid = q.prompt().contains("political action");
        if (unlockedMinions(v, v.seat()) < (politics ? 1 : 2)) {
            return -1;
        }
        if (o.id().startsWith("ask:")) {
            return politics && !paid ? 20 : -1;
        }
        return politics || unlockedMinions(v, v.seat()) >= 2 ? 10 : -1;
    }

    private static boolean promisedRescue(PlayerView v, int vampire) {
        return v.promises().stream().anyMatch(p -> p.kind().equals(Bargains.RESCUE) && p.by() == v.seat() && p.card() == vampire
                && p.active(v.turnNumber()));
    }

    /** The Methuselah other than itself with the most victory points, then the most ready minions; -1 if none stands out. */
    private static int threat(PlayerView v) {
        int best = -1;
        double bestVp = -1;
        int bestMinions = -1;
        boolean tie = false;
        for (int s = 0; s < v.players(); s++) {
            if (s == v.seat() || v.ousted(s)) {
                continue;
            }
            double vp = (double) v.vp(s).num() / v.vp(s).den();
            int minions = v.publicZone(s, Zone.READY).size();
            if (vp > bestVp || vp == bestVp && minions > bestMinions) {
                best = s;
                bestVp = vp;
                bestMinions = minions;
                tie = false;
            } else if (vp == bestVp && minions == bestMinions) {
                tie = true;
            }
        }
        return tie ? -1 : best;
    }

    private static int unlockedMinions(PlayerView v, int seat) {
        int n = 0;
        for (int m : v.publicZone(seat, Zone.READY)) {
            if (visible(v, m) && !v.card(m).locked()) {
                n++;
            }
        }
        return n;
    }

    /** A political action card's score; see {@link Tactic#POLITICS}. */
    private double political(PlayerView v, Ir.CardProgram c) {
        String text = c.traits().text().toLowerCase();
        if (!tactics.contains(Tactic.POLITICS) || !text.contains("allocate") || !text.contains("burn")) {
            return params.political();
        }
        int me = v.seat();
        boolean walls = walls(v, v.prey(me)) + walls(v, v.predator(me)) > 0;
        return canLock(v) && !walls ? params.bleed() + 10 : params.political();
    }

    private double master(PlayerView v, Question.Option o) {
        if (o.pass()) {
            return 0;
        }
        if (o.id().startsWith("use:")) {
            // blood stored on a card (Wasserschloss Anif) is worth it only if an uncontrolled vampire can take it later,
            // while the bot still brings minions in
            String[] u = o.id().split(":");
            if (CardSense.abilityCalls(v.program(num(u[1])), num(u[2])).contains("move_blood_to_card")) {
                return building(v) && !v.uncontrolled().isEmpty() ? 20 : -1;
            }
        }
        if (o.id().startsWith("redmark:")) {
            return -1; // marking a Red List minion: no rule of thumb yet says when hunting it pays
        }
        if (!o.id().startsWith("play:")) {
            return 20;
        }
        Ir.CardProgram c = v.program(num(o.id().split(":")[1]));
        int cost = cost(c.traits().poolCost());
        return v.pool(v.seat()) - cost < params.reserve() ? -1 : params.master() + (c.tags().contains("trifle") ? 5 : 0);
    }

    private double influence(PlayerView v, Question.Option o) {
        String[] p = o.id().split(":");
        int pool = v.pool(v.seat());
        switch (p[0]) {
            case "ready" -> {
                return 100;
            }
            case "transfer" -> {
                if (pool <= params.reserve() || readyMinions(v) >= params.maxMinions()) {
                    return -1;
                }
                int m = num(p[1]);
                int capacity = Math.max(1, capacity(v, m));
                double first = 0;
                if (plan != null) {
                    // the plan's combo pieces, then those who act, get their transfers first; but a copy of a vampire
                    // already in play can't come in (no self-contest), so it gets them last, as a spare
                    Set<DeckPlan.Role> roles = plan.rolesOf(v.card(m).cardId());
                    first = ownsNamed(v, v.cardName(m)) ? -15
                            : roles.contains(DeckPlan.Role.COMBO) ? 20 : roles.contains(DeckPlan.Role.ACTS) ? 10 : 0;
                }
                return 40 + first + 10.0 * v.card(m).counters() / capacity;
            }
            case "use" -> {
                // blood for an uncontrolled vampire (Arcane Library, Wasserschloss Anif's release) is free, so before the
                // transfers, but only while the bot still brings minions in: otherwise it stays there
                Set<String> calls = CardSense.abilityCalls(v.program(num(p[1])), num(p[2]));
                if (calls.contains("add_blood") || calls.contains("move_counters")) {
                    return building(v) ? 60 : -1;
                }
                // an ally for transfers (Antonio d'Erlette's mages): a minion in play at once, before any transfer
                if (calls.contains("put_ally_in_play")) {
                    return 70;
                }
                return 0;
            }
            case "crypt" -> {
                return v.uncontrolled().isEmpty() && pool > params.reserve() + params.cryptMargin() ? 30 : -1;
            }
            case "path" -> {
                // a Sabbat Path costs a blood: take one only for the cards in hand that need it, the one most of them need
                String path = com.github.enerccio.vtes.dsl.catalog.Catalog.PATHS.get(num(p[2]));
                Map<String, Integer> needed = new HashMap<>();
                for (int c : v.hand()) {
                    String req = v.program(c).traits().path();
                    if (req != null) {
                        needed.merge(req, 1, Integer::sum);
                    }
                }
                int most = needed.values().stream().max(Integer::compare).orElse(0);
                return most > 0 && needed.getOrDefault(path, 0) == most ? 45 : -1;
            }
            case "withdraw" -> {
                return -1;
            }
            default -> {
                return 0;
            }
        }
    }

    /**
     * The discard phase: put an event in play whenever one is offered (the engine offers only those it can run, each once
     * a game), use the phase's abilities, and otherwise keep the hand rather than cycle a card.
     */
    private double discard(PlayerView v, Question.Option o) {
        if (o.pass()) {
            return 1;
        }
        if (o.id().equals("recursion")) {
            return recursion(v);
        }
        if (o.id().startsWith("discard:")) {
            return keep(v, num(o.id().split(":")[1])) == 0 ? params.discardDead() : 0;
        }
        return o.id().startsWith("play:") ? 30 : o.id().startsWith("use:") ? 20 : 0;
    }

    /** Shuffling the ash heap into the library: as late as can be, but before the hand runs short, and only for cards that are worth a new draw. */
    private double recursion(PlayerView v) {
        long useful = v.publicZone(v.seat(), Zone.ASH_HEAP).stream().map(v::program).filter(c -> !c.traits().crypt() && playable(v, c)).count();
        int left = v.count(v.seat(), Zone.LIBRARY);
        return left <= LAST_DRAWS && useful > left ? 25 : 0;
    }

    /**
     * How much the bot wants to keep a card in hand: 0 for one it can't play (a Discipline or clan none of its
     * vampires, ready, in torpor or uncontrolled, has), else 1, a little more for the cheap and the defensive.
     */
    private double keep(PlayerView v, int card) {
        Ir.CardProgram c = v.program(card);
        if (plan != null) {
            Map.Entry<Set<Integer>, Integer> r = plan.reserveOf(v.card(card).cardId());
            if (r != null && DeckPlan.inHand(v, r.getKey()) <= r.getValue()) {
                return 5; // held for a combo
            }
        }
        if (!playable(v, c)) {
            return 0;
        }
        List<CardType> types = c.traits().types();
        if (answersBleeds(c) && predatorBleed >= 3) {
            return 3; // Archon Investigation against a predator that bleeds hard
        }
        return 1 + (types.contains(CardType.REACTION) || types.contains(CardType.COMBAT) ? 0.3 : 0)
                + (types.contains(CardType.MASTER) && v.pool(v.seat()) <= params.reserve() ? -0.5 : 0)
                + 0.01 * random.nextDouble();
    }

    /** An out-of-turn card that answers a bleed against its player (Archon Investigation). */
    private static boolean answersBleeds(Ir.CardProgram c) {
        if (!c.tags().contains("out_of_turn")) {
            return false;
        }
        for (Ir.ModeProgram m : c.modes()) {
            Ir.Play p = m.play();
            if (p != null && p.when() != null && p.when().timing().name().equals("blocks_declined")) {
                return true;
            }
        }
        return false;
    }

    /** Whether some vampire of the bot's could meet the card's Discipline and clan requirements. */
    private static boolean playable(PlayerView v, Ir.CardProgram c) {
        List<List<DisciplineLevel>> groups = c.traits().disciplines();
        List<String> clans = c.traits().clans();
        if (groups.isEmpty() && clans.isEmpty()) {
            return true;
        }
        java.util.List<Integer> mine = new java.util.ArrayList<>(v.uncontrolled());
        mine.addAll(v.publicZone(v.seat(), Zone.READY));
        mine.addAll(v.publicZone(v.seat(), Zone.TORPOR));
        for (int m : mine) {
            Ir.CardProgram vamp = v.program(m);
            if (!vamp.traits().crypt()) {
                continue;
            }
            if (!clans.isEmpty() && vamp.traits().clans().stream().noneMatch(clans::contains)) {
                continue;
            }
            if (groups.isEmpty()) {
                return true;
            }
            List<DisciplineLevel> has = vamp.traits().disciplines().isEmpty() ? List.of() : vamp.traits().disciplines().getFirst();
            for (List<DisciplineLevel> need : groups) {
                if (need.stream().allMatch(d -> has.stream().anyMatch(h -> h.discipline() == d.discipline()
                        && (h.superior() || !d.superior())))) {
                    return true;
                }
            }
        }
        // no vampire seen yet (an empty uncontrolled region at the start): keep it
        return mine.stream().noneMatch(m -> v.program(m).traits().crypt());
    }

    // ---- responses ------------------------------------------------------------------------------------------------

    private double block(PlayerView v, Question.Option o) {
        PlayerView.ActionInfo a = v.action();
        if (o.pass() || a == null) {
            return 0;
        }
        int blocker = num(o.id().split(":")[1]);
        int blood = v.card(blocker).counters();
        if (blood == 0) {
            return -1;
        }
        if (tactics.contains(Tactic.HOLD) && v.turnPlayer() == v.prey(v.seat()) && !"diablerise".equals(a.kind())
                && actsOffTurn(v, blocker)) {
            return -1; // held for its own action once the prey passes: a block would lock it first
        }
        if (plan != null) {
            Set<DeckPlan.Role> roles = plan.rolesOf(v.card(blocker).cardId());
            if (roles.contains(DeckPlan.Role.COMBO) || roles.contains(DeckPlan.Role.SUPPORT)) {
                return -1; // kept out of combat
            }
            if (roles.contains(DeckPlan.Role.BLOCKER)) {
                blood += 20;
            }
        }
        return switch (a.kind()) {
            case "bleed" -> a.target() == v.seat() ? params.blockBleed() + blood : -1;
            case "political" -> params.blockPolitical() + blood;
            case "leave_torpor" -> params.blockTorpor() + blood;
            // somebody else's vampire rescuing one of ours is a gift
            case "rescue" -> controller(v, a.victim()) == v.seat() ? -1 : params.blockTorpor() + blood;
            case "diablerise" -> controller(v, a.victim()) == v.seat() ? 70 + blood : -1;
            default -> -1;
        };
    }

    private double polling(PlayerView v, Question q, Question.Option o) {
        if (o.pass()) {
            return 0;
        }
        String[] p = o.id().split(":");
        if (!p[0].equals("vote")) {
            return 15; // a card or an effect (Elysium, Scalpel Tongue): its targets decide whom it helps
        }
        boolean inFavour = o.id().endsWith(":for");
        if (v.owesVote()) { // votes sold for a rescue
            return !inFavour ? -1 : p[1].equals("minion") ? 30 : -1;
        }
        String about = q.prompt().substring(q.prompt().indexOf(": ") + 2);
        boolean want;
        PlayerView.ReferendumInfo r = v.referendum();
        if (about.startsWith("blood hunt on ")) {
            want = !ownsNamed(v, about.substring("blood hunt on ".length()));
        } else if (tactics.contains(Tactic.VOTES) && r != null && r.callerSeat() != v.seat()
                && (r.allocation() != null || !r.chosen().isEmpty()) && r.card() >= 0) {
            want = termsValue(v, r) > 0;
        } else {
            want = v.action() != null && v.action().actingSeat() == v.seat();
        }
        if (inFavour != want) {
            return -1;
        }
        return switch (p[1]) {
            case "edge" -> -1; // the Edge is worth more than a vote here
            case "card" -> about.startsWith("blood hunt on ") && !want ? 10 : -1;
            default -> 30;
        };
    }

    /**
     * What a referendum's terms are worth to this seat if it passes: burn points (Kine Resources Contested) on itself
     * cost it, on its prey help it, on its predator a little; pool moved (Parity Shift) to it helps, from it costs.
     */
    private static double termsValue(PlayerView v, PlayerView.ReferendumInfo r) {
        String text = v.program(r.card()).traits().text().toLowerCase();
        int me = v.seat();
        int prey = v.prey(me);
        int pred = v.predator(me);
        double value = 0;
        if (text.contains("burn")) {
            for (int s = 0; s < v.players(); s++) {
                int n = r.points(s);
                value += s == me ? -2.0 * n : s == prey ? n : s == pred && pred != prey ? 0.5 * n : 0;
            }
            for (int m : r.chosen()) {
                value += m == me && text.contains("chosen methuselah gains") ? 1 : 0; // Camarilla's Iron Fist
            }
        } else {
            value += r.points(me);
            for (int m : r.chosen()) {
                value += m == me ? -3 : m == prey ? 1 : 0;
            }
        }
        return value;
    }

    /**
     * The burn allocation that buys a vote lock (the user's table practice): with more visible votes than everyone else
     * together, all but 1 point to the prey and 1 to the predator; without, the 1 goes to the prey of the cross-table
     * Methuselah (not the prey) whose votes would give it one, so they vote for. Political action cards in hand are hidden
     * and not counted.
     */
    private static int[] deal(PlayerView v, PlayerView.ReferendumInfo r, int total) {
        int me = v.seat();
        int prey = v.prey(me);
        int pred = v.predator(me);
        int ally = lockAlly(v, r);
        int second = ally >= 0 ? v.prey(ally) : pred == prey ? me : pred;
        int[] want = new int[v.players()];
        want[prey] += total - 1;
        want[second == prey ? me : second] += 1;
        return want;
    }

    /** Whether its visible votes, with the calling card's and those of the ally {@link #lockAlly} finds, beat everyone else's. */
    private static boolean canLock(PlayerView v) {
        int me = v.seat();
        int mine = v.visibleVotes(me) + 1;
        int others = 0;
        for (int s = 0; s < v.players(); s++) {
            if (s != me && !v.ousted(s)) {
                others += v.visibleVotes(s);
            }
        }
        int ally = lockAlly(v, true);
        int n = ally >= 0 ? v.visibleVotes(ally) : 0;
        return mine + n > others - n;
    }

    /**
     * The cross-table Methuselah (not its prey) whose votes, added to its own, beat everyone else's: the fewest such
     * votes, else the most votes if none is enough; -1 when it has a vote lock already or nobody has votes.
     */
    private static int lockAlly(PlayerView v, PlayerView.ReferendumInfo r) {
        return lockAlly(v, r.card() >= 0);
    }

    private static int lockAlly(PlayerView v, boolean byCard) {
        int me = v.seat();
        int prey = v.prey(me);
        int mine = v.visibleVotes(me) + (byCard ? 1 : 0);
        int others = 0;
        for (int s = 0; s < v.players(); s++) {
            if (s != me && !v.ousted(s)) {
                others += v.visibleVotes(s);
            }
        }
        if (mine > others) {
            return -1;
        }
        int best = -1;
        for (int a = 0; a < v.players(); a++) {
            if (a == me || a == prey || v.ousted(a)) {
                continue;
            }
            int n = v.visibleVotes(a);
            if (n == 0) {
                continue;
            }
            boolean locks = mine + n > others - n;
            int bn = best < 0 ? 0 : v.visibleVotes(best);
            boolean bestLocks = best >= 0 && mine + bn > others - bn;
            if (best < 0 || (locks && (!bestLocks || n < bn)) || (!locks && !bestLocks && n > bn)) {
                best = a;
            }
        }
        return best;
    }

    /** "1 point to X": to its prey on a card that burns pool (Kine Resources Contested), else to itself (Parity Shift). */
    private double allocate(PlayerView v, Question q, Question.Option o) {
        int seat = num(o.id().split(":")[1]);
        Ir.CardProgram source = source(v, q);
        boolean hurts = source != null && source.traits().text().toLowerCase().contains("burn");
        PlayerView.ReferendumInfo r = v.referendum();
        if (hurts && tactics.contains(Tactic.DEAL) && r != null && r.allocation() != null && r.callerSeat() == v.seat()) {
            int given = r.allocation().stream().mapToInt(Integer::intValue).sum();
            int left = num(q.prompt().replaceAll(".*allocate (\\d+) point.*", "$1"));
            int[] want = deal(v, r, given + left);
            int short_ = want[seat] - r.points(seat);
            return short_ > 0 ? 30 + short_ : seat == v.seat() ? -1 : 0;
        }
        if (hurts) {
            return seat == v.seat() ? -1 : seat == v.prey(v.seat()) ? 30 : 20;
        }
        return seat == v.seat() ? 30 : 0;
    }

    /** Targets: Methuselahs are opponents (its prey first); cards are its own, unless the card hurts its target. */
    private double target(PlayerView v, Question q, Question.Option o) {
        if (o.pass()) {
            return -1000; // backing out of an accepted optional effect: never
        }
        String[] p = o.id().split(":", 2);
        Ir.CardProgram source = source(v, q);
        switch (p[0]) {
            case "methuselah" -> {
                int seat = num(p[1]);
                PlayerView.ReferendumInfo r = v.referendum();
                if (tactics.contains(Tactic.DEAL) && r != null && r.callerSeat() == v.seat() && r.allocation() == null
                        && source != null && source.traits().text().toLowerCase().contains("chosen methuselah gains")) {
                    // the pool gain of the terms (Camarilla's Iron Fist) goes to the ally whose votes it needs, else to itself
                    int ally = lockAlly(v, r);
                    return seat == (ally >= 0 ? ally : v.seat()) ? 40 : 0;
                }
                if (seat == v.seat()) {
                    return -1;
                }
                DeckPlan.Targeting t = plan == null ? DeckPlan.Targeting.PREY : plan.targeting();
                double score = switch (t) {
                    case PREY -> (seat == v.prey(v.seat()) ? 30 : 20) + v.pool(seat) / 100.0;
                    case WEAKEST -> 30 - v.pool(seat) / 10.0;
                    case STRONGEST -> 20 + v.pool(seat) / 10.0;
                };
                if (tactics.contains(Tactic.WALLS) && source != null && source.modes().stream()
                        .anyMatch(m -> m.play() != null && m.play().act() != null && "bleed".equals(m.play().act().kind()))) {
                    score -= 15 * walls(v, seat); // a blocker with intercept of its own stops a stealth bleeder
                }
                return score;
            }
            case "card" -> {
                int c = num(p[1]);
                if (q.kind().equals("effect.choose") && hiddenFrom(v, c)) {
                    return wanted(v, o.label()); // a card searched out of its library (Mistress Fanchon)
                }
                int owner = controller(v, c);
                boolean mine = owner < 0 || owner == v.seat();
                boolean hostile = source != null && CardSense.hostile(source);
                double blood = visible(v, c) ? v.card(c).counters() / 10.0 : 0;
                return mine != hostile ? 20 + blood : -1;
            }
            case "value" -> {
                // a clan (Consanguineous Boon): the one it has most ready vampires of
                long n = v.publicZone(v.seat(), Zone.READY).stream()
                        .filter(m -> v.program(m).traits().clans().contains(p[1])).count();
                return n;
            }
            case "int" -> {
                return num(p[1]);
            }
            default -> {
                return 0;
            }
        }
    }

    private double strike(PlayerView v, Question q, Question.Option o) {
        if (o.pass()) {
            return 10; // the hand strike
        }
        if (o.label().contains("dodge")) {
            Integer mine = combatant(v, q);
            return mine != null && v.card(mine).counters() <= 1 ? 30 : 5;
        }
        return 20;
    }

    /** Splits the rescue's 2 blood so both vampires keep about the same. */
    private double rescueCost(PlayerView v, Question q, Question.Option o) {
        PlayerView.ActionInfo a = v.action();
        int k = num(o.id().split(":")[1]);
        if (controller(v, a.victim()) != v.seat()) {
            return -k; // somebody else's vampire pays for itself as far as it can
        }
        int acting = v.card(a.acting()).counters() - k;
        int rescued = v.card(a.victim()).counters() - (2 - k);
        return -Math.abs(acting - rescued);
    }

    // ---- reading the view -----------------------------------------------------------------------------------------

    /** The card named at the start of the prompt ("Kine Resources Contested: allocate 3 point(s)"), or null. */
    private static Ir.CardProgram source(PlayerView v, Question q) {
        int colon = q.prompt().indexOf(": ");
        if (colon < 0) {
            return null;
        }
        try {
            return v.registry().byName(q.prompt().substring(0, colon));
        } catch (RuntimeException e) {
            return null;
        }
    }

    /** The bot's own minion in the combat a strike question is about, from the prompt's name; null if unknown. */
    private static Integer combatant(PlayerView v, Question q) {
        for (int m : v.publicZone(v.seat(), Zone.READY)) {
            if (q.prompt().startsWith(v.cardName(m))) {
                return m;
            }
        }
        return null;
    }

    /** Who controls a card in a public zone or the bot's own hidden ones; -1 if it can't tell. */
    private static int controller(PlayerView v, int iid) {
        if (v.hand().contains(iid) || v.uncontrolled().contains(iid)) {
            return v.seat();
        }
        if (!visible(v, iid)) {
            return -1;
        }
        CardInstance c = v.card(iid);
        while (c.zone() == Zone.ON_CARD) {
            if (!visible(v, c.host())) {
                return -1; // on a card in a hidden region (Brainwash on an uncontrolled vampire)
            }
            c = v.card(c.host());
        }
        for (int s = 0; s < v.players(); s++) {
            for (Zone z : List.of(Zone.READY, Zone.TORPOR, Zone.IN_PLAY)) {
                if (v.publicZone(s, z).contains(c.iid())) {
                    // a master card in play on a minion is controlled by who played it (Rulebook p. 9): not seen here
                    return s;
                }
            }
        }
        return -1;
    }

    private static boolean visible(PlayerView v, int iid) {
        try {
            v.card(iid);
            return true;
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    private static boolean ownsNamed(PlayerView v, String name) {
        for (Zone z : List.of(Zone.READY, Zone.TORPOR)) {
            for (int m : v.publicZone(v.seat(), z)) {
                if (v.cardName(m).equals(name)) {
                    return true;
                }
            }
        }
        return false;
    }

    /** Whether the bot still brings minions in: the transfers' rule (pool aside), its minions below the limit. */
    private boolean building(PlayerView v) {
        return readyMinions(v) < params.maxMinions();
    }

    private static int readyMinions(PlayerView v) {
        return v.publicZone(v.seat(), Zone.READY).size() + v.publicZone(v.seat(), Zone.TORPOR).size();
    }

    private static int capacity(PlayerView v, int iid) {
        Integer c = v.program(iid).traits().capacity();
        return c == null ? 0 : c;
    }

    private static int cost(String c) {
        try {
            return c == null ? 0 : Integer.parseInt(c);
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    private static int num(String s) {
        return Integer.parseInt(s);
    }
}
