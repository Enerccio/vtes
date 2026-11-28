package com.github.enerccio.vtes.bots;

import com.github.enerccio.vtes.cards.CardType;
import com.github.enerccio.vtes.cards.DisciplineLevel;
import com.github.enerccio.vtes.dsl.ir.Ir;
import com.github.enerccio.vtes.engine.Agent;
import com.github.enerccio.vtes.engine.CardInstance;
import com.github.enerccio.vtes.engine.PlayerView;
import com.github.enerccio.vtes.engine.Question;
import com.github.enerccio.vtes.engine.Zone;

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

    /** Remembers the choice, whoever made it (the search bot records its own choices here too). */
    void record(PlayerView v, Question q, Question.Option chosen) {
        if (chosen.id().startsWith("use:")) {
            uses.merge(chosen.id(), 1, Integer::sum);
        }
        if (q.kind().equals("action.block") && !chosen.pass() && v.action() != null) {
            attempts.add(v.action().acting() + ":" + chosen.id());
        }
    }

    private double score(PlayerView v, Question q, Question.Option o) {
        double s = rules(v, q, o);
        return plan == null ? s : planned(v, q, o, s);
    }

    private double rules(PlayerView v, Question q, Question.Option o) {
        return switch (q.kind()) {
            case "minion.action" -> minionAction(v, o);
            case "master" -> master(v, o);
            case "influence" -> influence(v, o);
            case "unlock" -> o.pass() ? 0 : o.id().startsWith("trigger:") ? 30 : 40; // its own effects first
            case "unlock.contest" -> o.id().startsWith("contest:pay") ? 10 : 0; // keep a title while blood lasts
            // a contested card: 1 pool each turn while the pool is well clear of the reserve's half
            case "unlock.contest_card" -> o.id().startsWith("contestcard:pay") == v.pool(v.seat()) > params.reserve() / 2 + 1 ? 10 : 0;
            case "discard" -> discard(v, o);
            case "action.block" -> block(v, o);
            case "action.after" -> o.pass() ? 0 : o.id().startsWith("after:") ? 5 : 20; // cards before the damage
            case "action.announced", "action.modifiers", "action.reactions", "action.blocked",
                 "block.stealth", "block.intercept", "combat.prevent" -> o.pass() ? 0 : params.modifier();
            case "referendum.polling" -> polling(v, q, o);
            case "effect.allocate" -> allocate(v, q, o);
            case "effect.choose", "play.target", "ability.target", "action.target" -> target(v, q, o);
            case "effect.may", "torpor.diablerie", "diablerie.equipment" -> o.pass() ? 0 : 10;
            case "effect.either" -> -q.options().indexOf(o);
            case "combat.strike" -> strike(v, q, o);
            case "combat.maneuver", "combat.press" -> o.pass() ? 0 : -1;
            case "rescue.cost" -> rescueCost(v, q, o);
            case "minion.take_action" -> o.pass() ? 0 : minionAction(v, o); // the Enkil Cog: take the action
            // a cancel of another Methuselah's card as it is played (Bollix, Direct Intervention), a card as a block is
            // attempted, a cost reduction (The Shard), an "as enters play" ability, phase abilities of the others
            // an action in another Methuselah's minion phase (Madness Network) is scored as one in its own: a full
            // vampire doesn't hunt there, locking itself for nothing
            case "minion.others" -> o.pass() ? 0 : o.id().startsWith("use:") ? 15 : minionAction(v, o);
            case "card.as_played", "block.attempt", "play.cost", "enters_play", "phase.others" ->
                    o.pass() ? 0 : 15;
            case "play.reduce" -> o.id().equals("pool") ? 1 : 0; // blood is a minion's life; pool is the bot's
            case "replace.extra" -> o.pass() ? 0 : 10; // Learjet: more cards to choose from
            case "replace" -> o.id().startsWith("from:") ? 10 : o.id().equals("own") ? 5 : 1; // Agaitas: the prey's
            case "hand.discard" -> -keep(v, num(o.id().split(":")[1]));
            default -> o.pass() ? 1 : 0; // a question it doesn't know: decline, so it never loops on one
        };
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

    private double minionAction(PlayerView v, Question.Option o) {
        double s = minionAction0(v, o);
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
                return controller(v, num(p[2])) == v.seat() ? 80 : -1;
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
                        : c.traits().types().contains(CardType.POLITICAL_ACTION) ? params.political() : params.actionCard();
            }
            case "useact" -> {
                return controller(v, num(p[1])) == v.seat() ? -1 : 45; // burn an opponent's card
            }
            case "equipfrom" -> {
                return -1; // moving equipment between its own minions: no rule of thumb says when it helps
            }
            default -> {
                return 0;
            }
        }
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
        if (o.id().startsWith("discard:")) {
            return keep(v, num(o.id().split(":")[1])) == 0 ? params.discardDead() : 0;
        }
        return o.id().startsWith("play:") ? 30 : o.id().startsWith("use:") ? 20 : 0;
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
        return 1 + (types.contains(CardType.REACTION) || types.contains(CardType.COMBAT) ? 0.3 : 0)
                + (types.contains(CardType.MASTER) && v.pool(v.seat()) <= params.reserve() ? -0.5 : 0)
                + 0.01 * random.nextDouble();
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
            case "leave_torpor", "rescue" -> params.blockTorpor() + blood;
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
        String about = q.prompt().substring(q.prompt().indexOf(": ") + 2);
        boolean want;
        if (about.startsWith("blood hunt on ")) {
            want = !ownsNamed(v, about.substring("blood hunt on ".length()));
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

    /** "1 point to X": to its prey on a card that burns pool (Kine Resources Contested), else to itself (Parity Shift). */
    private double allocate(PlayerView v, Question q, Question.Option o) {
        int seat = num(o.id().split(":")[1]);
        Ir.CardProgram source = source(v, q);
        boolean hurts = source != null && source.traits().text().toLowerCase().contains("burn");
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
                if (seat == v.seat()) {
                    return -1;
                }
                DeckPlan.Targeting t = plan == null ? DeckPlan.Targeting.PREY : plan.targeting();
                return switch (t) {
                    case PREY -> (seat == v.prey(v.seat()) ? 30 : 20) + v.pool(seat) / 100.0;
                    case WEAKEST -> 30 - v.pool(seat) / 10.0;
                    case STRONGEST -> 20 + v.pool(seat) / 10.0;
                };
            }
            case "card" -> {
                int c = num(p[1]);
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
