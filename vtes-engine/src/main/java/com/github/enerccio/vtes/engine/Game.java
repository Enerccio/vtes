package com.github.enerccio.vtes.engine;

import com.github.enerccio.vtes.cards.CardType;
import com.github.enerccio.vtes.cards.DisciplineLevel;
import com.github.enerccio.vtes.dsl.ir.Ir;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.IntFunction;

/**
 * A game: the state, the task stack that runs it, and the log of answers. The engine is deterministic: the seed and
 * the answers replay the game. {@link #copy()} is a deep copy at any question, for bot search.
 * <p>
 * Seats are in seating order: your prey is the next seat to your left (index + 1), your predator the previous one
 * (Rulebook p. 14), and "clockwise" in the rules is the same direction (ENGINE-CONV-006).
 */
public final class Game {

    final CardRegistry registry;
    final List<PlayerState> players = new ArrayList<>();
    final List<CardInstance> cards = new ArrayList<>();
    int turnPlayer;
    /** 1 for the first turn of the game; the first three turns get fewer transfers (Rulebook p. 35). */
    int turnNumber = 1;
    Phase phase = Phase.UNLOCK;
    /** The seat that has the Edge, -1 while it is uncontrolled (Rulebook p. 14). */
    int edge = -1;
    ActionState action;
    int nextActionId = 1;
    ArrayList<Modifier> modifiers = new ArrayList<>();
    Rng rng;
    ArrayList<String> log = new ArrayList<>();
    ArrayList<String> answers = new ArrayList<>();
    ArrayDeque<Task> stack = new ArrayDeque<>();
    Question pending;
    boolean over;
    /** Open {@code together} / {@code for each} batches: ousts wait until the outermost one ends. */
    int batch;
    /** Stop after this turn number, 0 for no limit (scenarios and simulations bound a game). */
    int turnLimit;
    /** Uses of limited abilities ("limit 1 per turn"), one key per use; keys of a past turn or action are dropped. */
    ArrayList<String> uses = new ArrayList<>();
    /** The referendum of the political action in progress, null if none. */
    ReferendumState referendum;
    /** The combat in progress, null if none. */
    CombatState combat;
    int nextCombatId;
    /** The bindings an {@link EffectTask} ended with, read by the task under it (the referendum's terms). */
    Map<String, Object> effectEnv = Map.of();
    /** Delayed triggers ({@code on} inside an effect): alive while the action they were made in is (catalog: on). */
    ArrayList<Trigger> triggers = new ArrayList<>();
    /** Lasting effects ({@code lasting} blocks), each alive until its scope ends ({@link LastingEffect#alive}). */
    ArrayList<LastingEffect> lasting = new ArrayList<>();
    int nextLastingId;
    /** Optional maneuvers granted for the resulting combat of an action (Spirit's Touch): {minion, count, action id}. */
    ArrayList<int[]> pendingManeuvers = new ArrayList<>();

    /** Replacements waiting ("do not replace until"): {@code seat} draws when {@code timing} of {@code whose} comes. */
    ArrayList<Delayed> delayed = new ArrayList<>();

    record Delayed(int seat, String timing, int whose) {
    }

    /**
     * Draws the replacements released by the start of {@code whose}'s {@code timing}: before any other effect of that
     * moment (docs/design.md, Replacement obligations).
     */
    void release(String timing, int whose) {
        for (Delayed d : List.copyOf(delayed)) {
            if (d.timing().equals(timing) && d.whose() == whose) {
                delayed.remove(d);
                draw(d.seat());
                log(seatName(d.seat()) + " replaces a card");
            }
        }
    }

    /** A delayed trigger: when {@code timing} happens during action {@code action}, run {@code body} if the condition holds. */
    record Trigger(String timing, Ir.Expr condition, Ir.Effect body, Map<String, Object> env, int seat, int source, int action) {
    }

    /**
     * A lasting effect. Its body holds modifiers read like statics ({@code cannot_repeat_action}) or a {@code grant}ed
     * ability. Scopes: {@code turn} (key: the turn number), {@code action} (the action id), {@code combat} and
     * {@code first_round} (the combat id: the current combat, or the action's resulting combat while none has started),
     * {@code next_unlock} (through the next unlock phase of {@code seat}: the count of unlock phases it waits for).
     */
    record LastingEffect(int id, String scope, int key, int action, Ir.Effect body, Map<String, Object> env, int seat, int source) {
        boolean alive(Game g) {
            return switch (scope) {
                case "turn" -> key == g.turnNumber;
                case "action" -> g.action != null && g.action.id == key;
                case "combat", "first_round" -> g.combat != null
                        ? g.combat.id == key && (scope.equals("combat") || g.combat.round == 1)
                        : g.nextCombatId == key && g.action != null && g.action.id == action;
                case "next_unlock" -> g.player(seat).unlocks < key;
                default -> false;
            };
        }
    }

    /** The lasting effects alive now. */
    List<LastingEffect> lastingAlive() {
        List<LastingEffect> out = new ArrayList<>();
        for (LastingEffect l : lasting) {
            if (l.alive(this)) {
                out.add(l);
            }
        }
        return out;
    }

    /** Runs the delayed triggers of {@code timing} (pushed, so they run before the caller's next step). */
    void fire(String timing, Map<String, Object> bindings) {
        List<Trigger> due = new ArrayList<>();
        for (Trigger t : triggers) {
            if (t.timing().equals(timing) && action != null && t.action() == action.id) {
                due.add(t);
            }
        }
        // pushed in reverse, so they run in the order they were made
        for (int i = due.size() - 1; i >= 0; i--) {
            Trigger t = due.get(i);
            Map<String, Object> env = new HashMap<>(t.env());
            env.putAll(bindings);
            if (t.condition() == null || Eval.bool(this, t.condition(), env)) {
                push(new EffectTask(t.body(), env, t.seat(), t.source()));
            }
        }
    }

    private Game(CardRegistry registry, long seed) {
        this.registry = registry;
        this.rng = new Rng(seed);
    }

    /** An empty table: 30 pool each, no cards, nothing running (scenarios build their state on it). */
    public static Game table(CardRegistry registry, List<String> names, long seed) {
        Game g = new Game(registry, seed);
        for (String n : names) {
            g.players.add(new PlayerState(g.players.size(), n));
        }
        return g;
    }

    /**
     * Game setup (Rulebook p. 14): 30 pool, shuffled decks, 7 library cards in hand, 4 crypt cards in the
     * uncontrolled region. Seat 0 takes the first turn; the caller chooses the seating and the first Methuselah.
     */
    public static Game start(CardRegistry registry, List<Deck> decks, long seed) {
        Game g = table(registry, decks.stream().map(Deck::name).toList(), seed);
        for (int s = 0; s < decks.size(); s++) {
            Deck d = decks.get(s);
            for (int id : d.crypt()) {
                g.newCard(id, s, Zone.CRYPT);
            }
            for (int id : d.library()) {
                g.newCard(id, s, Zone.LIBRARY);
            }
            g.rng.shuffle(g.players.get(s).zone(Zone.CRYPT));
            g.rng.shuffle(g.players.get(s).zone(Zone.LIBRARY));
            for (int i = 0; i < 7; i++) {
                g.draw(s);
            }
            for (int i = 0; i < 4; i++) {
                g.drawCrypt(s);
            }
        }
        g.beginTurn(0, Phase.UNLOCK);
        return g;
    }

    public Game copy() {
        return copy(true);
    }

    /** @param history copy the log and the answers too (a sample for search starts with none: it is never replayed) */
    private Game copy(boolean history) {
        Game g = new Game(registry, 0);
        for (PlayerState p : players) {
            g.players.add(p.copy());
        }
        for (CardInstance c : cards) {
            g.cards.add(c.copy());
        }
        g.turnPlayer = turnPlayer;
        g.turnNumber = turnNumber;
        g.phase = phase;
        g.edge = edge;
        g.action = action == null ? null : action.copy();
        g.nextActionId = nextActionId;
        g.modifiers = new ArrayList<>(modifiers);
        g.rng = rng.copy();
        if (history) {
            g.log = new ArrayList<>(log);
            g.answers = new ArrayList<>(answers);
        }
        for (Iterator<Task> it = stack.descendingIterator(); it.hasNext(); ) {
            g.stack.push(it.next().copy());
        }
        g.pending = pending;
        g.over = over;
        g.turnLimit = turnLimit;
        g.batch = batch;
        g.uses = new ArrayList<>(uses);
        g.referendum = referendum == null ? null : referendum.copy();
        g.effectEnv = effectEnv;
        g.combat = combat == null ? null : combat.copy();
        g.nextCombatId = nextCombatId;
        g.triggers = new ArrayList<>(triggers);
        g.delayed = new ArrayList<>(delayed);
        g.lasting = new ArrayList<>(lasting);
        g.nextLastingId = nextLastingId;
        for (int[] m : pendingManeuvers) {
            g.pendingManeuvers.add(m.clone());
        }
        return g;
    }

    /**
     * A copy as {@code seat} could imagine it (docs/design.md, Bots: search with hidden cards sampled): what that
     * Methuselah can't see is dealt again at random, so a search on the copy learns nothing hidden. Its own library and
     * crypt are reshuffled; each other Methuselah's hand and library are pooled and dealt back (the hand keeping its
     * size), and their uncontrolled region and crypt likewise, the blood on uncontrolled vampires staying where it is.
     * The copy's own random draws are reseeded. Not yet: the known-facts log (cards revealed to {@code seat}) is not
     * kept, so a revealed card may be dealt elsewhere. The copy has no log or answers of the game so far.
     */
    public Game sample(int seat, long seed) {
        Game g = copy(false);
        g.rng = new Rng(seed);
        for (PlayerState p : g.players) {
            if (p.seat == seat) {
                g.rng.shuffle(p.zone(Zone.LIBRARY));
                g.rng.shuffle(p.zone(Zone.CRYPT));
            } else {
                g.redeal(p, Zone.HAND, Zone.LIBRARY);
                g.redeal(p, Zone.UNCONTROLLED, Zone.CRYPT);
            }
        }
        return g;
    }

    /** Pools two hidden zones and deals them back at random, the first keeping its size and its cards' counters. */
    private void redeal(PlayerState p, Zone first, Zone second) {
        List<Integer> a = p.zone(first);
        List<Integer> b = p.zone(second);
        List<Integer> counters = new ArrayList<>();
        for (int iid : a) {
            counters.add(card(iid).counters);
        }
        List<Integer> all = new ArrayList<>(a);
        all.addAll(b);
        rng.shuffle(all);
        int n = a.size();
        a.clear();
        b.clear();
        for (int i = 0; i < all.size(); i++) {
            CardInstance c = card(all.get(i));
            c.zone = i < n ? first : second;
            c.counters = i < n ? counters.get(i) : 0;
            c.locked = false;
            (i < n ? a : b).add(c.iid);
        }
    }

    // ---- running ------------------------------------------------------------------------------------------------

    /** Starts the turn of {@code seat} at {@code phase} (a scenario may start mid-turn). */
    public void beginTurn(int seat, Phase phase) {
        turnPlayer = seat;
        this.phase = phase;
        stack.clear();
        pending = null;
        push(new TurnTask(phase));
    }

    /** Runs until the next question; null when the game is over or nothing is left to run. */
    public Question next() {
        if (pending != null) {
            return pending;
        }
        while (!over && !stack.isEmpty()) {
            Task t = stack.peek();
            Task.Step s = t.step(this);
            if (over) {
                break;
            }
            switch (s) {
                case Task.Done d -> {
                    if (stack.peek() != t) {
                        throw new IllegalStateException(t.getClass().getSimpleName() + " pushed a task and returned DONE");
                    }
                    stack.pop();
                }
                case Task.Again a -> {
                }
                case Task.Ask a -> {
                    if (stack.peek() != t) {
                        throw new IllegalStateException(t.getClass().getSimpleName() + " pushed a task and asked");
                    }
                    pending = a.question();
                    return pending;
                }
            }
        }
        if (over) {
            stack.clear();
        }
        return null;
    }

    public void answer(String optionId) {
        if (pending == null) {
            throw new IllegalStateException("no question is pending");
        }
        Question q = pending;
        Question.Option o = q.option(optionId);
        pending = null;
        answers.add(optionId);
        stack.peek().answer(this, q, o);
    }

    /** What the Methuselah in {@code seat} can see now: the view an agent is given with each question. */
    public PlayerView view(int seat) {
        return new PlayerView(this, seat);
    }

    /** Plays until the game ends or {@code maxQuestions} were answered; returns false if it stopped early. */
    public boolean play(IntFunction<Agent> agents, int maxQuestions) {
        for (int i = 0; i < maxQuestions; i++) {
            Question q = next();
            if (q == null) {
                return true;
            }
            answer(agents.apply(q.seat()).choose(view(q.seat()), q));
        }
        return next() == null;
    }

    public void turnLimit(int lastTurn) {
        this.turnLimit = lastTurn;
    }

    void push(Task t) {
        stack.push(t);
    }

    void log(String line) {
        log.add(line);
    }

    // ---- reading ------------------------------------------------------------------------------------------------

    public CardInstance card(int iid) {
        return cards.get(iid);
    }

    public PlayerState player(int seat) {
        return players.get(seat);
    }

    public List<PlayerState> players() {
        return List.copyOf(players);
    }

    public int edge() {
        return edge;
    }

    public int turnPlayer() {
        return turnPlayer;
    }

    public int turnNumber() {
        return turnNumber;
    }

    public Phase phase() {
        return phase;
    }

    public boolean over() {
        return over;
    }

    public List<String> log() {
        return List.copyOf(log);
    }

    public List<String> answers() {
        return List.copyOf(answers);
    }

    public ActionState action() {
        return action;
    }

    public CardRegistry registry() {
        return registry;
    }

    Ir.CardProgram program(int iid) {
        return registry.get(card(iid).cardId);
    }

    public String name(int iid) {
        return program(iid).name();
    }

    public String seatName(int seat) {
        return players.get(seat).name;
    }

    /** Whose area the card is in (for a card on a minion, its host's). */
    int areaSeat(CardInstance c) {
        return c.zone == Zone.ON_CARD ? areaSeat(card(c.host)) : c.zoneSeat;
    }

    /**
     * Derived on read (docs/design.md, Ownership vs control). No control-changing effects exist yet, so it is whose
     * area the card is in.
     */
    public int controller(int iid) {
        CardInstance c = card(iid);
        // a master card in play is controlled by the Methuselah who played it, even on another's card (Rulebook p. 9)
        if (c.zone == Zone.ON_CARD && registry.find(c.cardId).map(p -> CardRegistry.is(p, CardType.MASTER)).orElse(false)) {
            return c.zoneSeat;
        }
        return areaSeat(c);
    }

    public List<Integer> alive() {
        List<Integer> out = new ArrayList<>();
        for (PlayerState p : players) {
            if (!p.ousted) {
                out.add(p.seat);
            }
        }
        return out;
    }

    /** The next Methuselah still in the game to the left; -1 if none. */
    public int prey(int seat) {
        int n = players.size();
        for (int i = 1; i < n; i++) {
            int s = (seat + i) % n;
            if (!players.get(s).ousted) {
                return s;
            }
        }
        return -1;
    }

    public int predator(int seat) {
        int n = players.size();
        for (int i = 1; i < n; i++) {
            int s = Math.floorMod(seat - i, n);
            if (!players.get(s).ousted) {
                return s;
            }
        }
        return -1;
    }

    boolean isVampire(int iid) {
        return CardRegistry.is(program(iid), CardType.VAMPIRE);
    }

    boolean isAlly(int iid) {
        return CardRegistry.is(program(iid), CardType.ALLY);
    }

    boolean isMinion(int iid) {
        return isVampire(iid) || isAlly(iid);
    }

    int capacity(int iid) {
        Integer c = program(iid).traits().capacity();
        return c == null ? 0 : c;
    }

    /** Has the discipline at that level ([aus]: any level, [AUS]: superior). */
    boolean has(int iid, DisciplineLevel level) {
        List<List<DisciplineLevel>> groups = program(iid).traits().disciplines();
        if (groups.isEmpty() || !isMinion(iid)) {
            return false;
        }
        for (DisciplineLevel d : groups.getFirst()) {
            if (d.discipline() == level.discipline() && (d.superior() || !level.superior())) {
                return true;
            }
        }
        return false;
    }

    /** Strength: 1 for a vampire; an ally's from its traits (Rulebook glossary p. 44: the damage of a hand strike). */
    int strength(int iid) {
        Integer s = program(iid).traits().strength();
        return s == null ? 1 : s;
    }

    /**
     * The minions that may play reactions and attempt to block now: ready and unlocked (Rulebook pp. 12, 25), or locked
     * but woken this action (glossary p. 44).
     */
    List<Integer> mayReact(int seat) {
        List<Integer> out = new ArrayList<>();
        for (int iid : players.get(seat).zone(Zone.READY)) {
            if (isMinion(iid) && (!card(iid).locked || action != null && action.woken.contains(iid))) {
                out.add(iid);
            }
        }
        return out;
    }

    /** Ready minions the Methuselah controls, locked or not (for cards "only usable by a locked minion"). */
    List<Integer> readyMinions(int seat) {
        List<Integer> out = new ArrayList<>();
        for (int iid : players.get(seat).zone(Zone.READY)) {
            if (isMinion(iid)) {
                out.add(iid);
            }
        }
        return out;
    }

    /** Ready, unlocked minions the Methuselah controls. */
    List<Integer> readyUnlocked(int seat) {
        List<Integer> out = new ArrayList<>();
        for (int iid : players.get(seat).zone(Zone.READY)) {
            if (!card(iid).locked && isMinion(iid)) {
                out.add(iid);
            }
        }
        return out;
    }

    int sum(Modifier.Stat stat, int minion) {
        int total = 0;
        for (Modifier m : modifiers) {
            if (m.stat() == stat && m.minion() == minion) {
                total += m.amount();
            }
        }
        return total;
    }

    /** The acting minion's stealth: the action's inherent stealth (hunt and equip +1, pp. 21) plus modifiers (p. 26). */
    int stealth(int minion) {
        // hunt, equip, political and leave torpor actions have +1 stealth by default (Rulebook pp. 21-23); rescue and
        // diablerise +1 when the vampire in torpor is the acting Methuselah's own (undirected), 0 otherwise (p. 23)
        int base = action != null && action.acting == minion
                && (List.of("hunt", "equip", "political", "leave_torpor").contains(action.kind)
                || List.of("rescue", "diablerise").contains(action.kind) && !action.directed()) ? 1 : 0;
        return base + sum(Modifier.Stat.STEALTH, minion) + Statics.sum(this, Modifier.Stat.STEALTH, minion);
    }

    int intercept(int minion) {
        return sum(Modifier.Stat.INTERCEPT, minion) + Statics.sum(this, Modifier.Stat.INTERCEPT, minion);
    }

    /** The vampire's title: from a title card on it (Toreador Justicar), else printed; null if none. */
    String title(int minion) {
        for (Statics.Effect e : Statics.all(this)) {
            if (e.primitive().equals("title") && e.minion() == minion) {
                return e.cardName();
            }
        }
        return program(minion).traits().title();
    }

    /**
     * Votes a ready vampire brings to a referendum: its title's (Rulebook pp. 28, 40) plus votes it gets from cards. A
     * priscus gives a ballot in the prisci sub-referendum, not votes: not supported yet.
     */
    int votes(int minion) {
        if (card(minion).zone != Zone.READY) {
            return 0; // a minion's votes can be used only when it is ready (p. 28)
        }
        String t = title(minion);
        int base = t == null ? 0 : switch (t) {
            case "primogen", "bishop", "one_vote" -> 1;
            case "prince", "baron", "archbishop", "magaji", "kholo", "two_votes" -> 2;
            case "justicar", "cardinal" -> 3;
            case "inner_circle", "regent" -> 4;
            default -> 0;
        };
        return base + sum(Modifier.Stat.VOTES, minion);
    }

    /** By default all minions bleed for 1 (Rulebook p. 20). */
    int bleedAmount(int minion) {
        Integer b = program(minion).traits().bleed();
        return (b == null ? 1 : b) + sum(Modifier.Stat.BLEED, minion) + Statics.sum(this, Modifier.Stat.BLEED, minion);
    }

    // ---- changing -----------------------------------------------------------------------------------------------

    int newCard(int cardId, int owner, Zone zone) {
        registry.get(cardId);
        CardInstance c = new CardInstance(cards.size(), cardId, owner, zone, owner);
        cards.add(c);
        players.get(owner).zone(zone).add(c.iid);
        return c.iid;
    }

    /** Moves a card to the bottom (end) of a zone in a Methuselah's area. */
    void move(int iid, Zone to, int seat) {
        CardInstance c = card(iid);
        detach(c);
        if (to == Zone.ON_CARD) {
            throw new IllegalArgumentException("use putOn");
        }
        if (!to.controlled() && to != Zone.IN_PLAY) {
            c.locked = false;
        }
        c.zone = to;
        c.zoneSeat = seat;
        players.get(seat).zone(to).add(iid);
    }

    void putOn(int iid, int host) {
        CardInstance c = card(iid);
        detach(c);
        c.zone = Zone.ON_CARD;
        c.host = host;
        card(host).attached.add(iid);
    }

    private void detach(CardInstance c) {
        if (c.zone == Zone.ON_CARD) {
            card(c.host).attached.remove(Integer.valueOf(c.iid));
            c.host = -1;
        } else {
            players.get(c.zoneSeat).zone(c.zone).remove(Integer.valueOf(c.iid));
        }
    }

    /** Draws the top library card; an empty library draws nothing and does not oust (Rulebook p. 16). */
    void draw(int seat) {
        List<Integer> lib = players.get(seat).zone(Zone.LIBRARY);
        if (!lib.isEmpty()) {
            int top = lib.getFirst();
            move(top, Zone.HAND, seat);
        }
    }

    void drawCrypt(int seat) {
        List<Integer> crypt = players.get(seat).zone(Zone.CRYPT);
        if (!crypt.isEmpty()) {
            move(crypt.getFirst(), Zone.UNCONTROLLED, seat);
        }
    }

    /** Gains blood from the bank; a vampire's excess over capacity drains at once (Rulebook p. 21). */
    void gainBlood(int iid, int amount) {
        CardInstance c = card(iid);
        c.counters += amount;
        if (isVampire(iid) && c.zone.controlled() && c.counters > capacity(iid)) {
            c.counters = capacity(iid);
        }
    }

    void gainPool(int seat, int amount) {
        players.get(seat).pool += amount;
    }

    void burnPool(int seat, int amount) {
        Map<Integer, Integer> one = new LinkedHashMap<>();
        one.put(seat, amount);
        burnPool(one);
    }

    /** Several Methuselahs burn pool at once ("each Methuselah burns", ENGINE-CONV-008); ousts are simultaneous. */
    public void burnPool(Map<Integer, Integer> amounts) {
        for (Map.Entry<Integer, Integer> e : amounts.entrySet()) {
            players.get(e.getKey()).pool -= e.getValue();
        }
        if (batch == 0) {
            checkOusts();
        }
    }

    void endBatch() {
        if (--batch == 0) {
            checkOusts();
        }
    }

    /** The successful bleed's controller gets the Edge, taking it from whoever has it (Rulebook p. 20). */
    void giveEdge(int seat) {
        edge = seat;
    }

    void lock(int iid) {
        card(iid).locked = true;
    }

    void unlock(int iid) {
        card(iid).locked = false;
    }

    /** Burns a card to its owner's ash heap, with every card on it (Rulebook p. 15). */
    void burn(int iid) {
        CardInstance c = card(iid);
        for (int on : List.copyOf(c.attached)) {
            burn(on);
        }
        c.counters = 0;
        move(iid, Zone.ASH_HEAP, c.owner);
    }

    void sendToTorpor(int iid) {
        CardInstance c = card(iid);
        move(iid, Zone.TORPOR, c.zoneSeat);
    }

    /** A minion entering the ready region is a new minion for per-turn records (docs/design.md, Soul Gem). */
    void enterReady(int iid, int seat) {
        CardInstance c = card(iid);
        move(iid, Zone.READY, seat);
        c.locked = false;
        c.bledTurn = -1;
        c.politicalTurn = -1;
        c.actedTurn = -1;
    }

    /**
     * Ousts every Methuselah at 0 pool or less, all at once (Rulebook p. 37): the cards they control are removed from
     * the game, and each one's predator gets 1 victory point and 6 pool, except a predator ousted at the same time,
     * who gets the point but not the pool (p. 38). The last Methuselah left gets 1 more victory point (p. 37).
     */
    void checkOusts() {
        List<Integer> out = new ArrayList<>();
        for (PlayerState p : players) {
            if (!p.ousted && p.pool <= 0) {
                out.add(p.seat);
            }
        }
        if (out.isEmpty()) {
            return;
        }
        Map<Integer, Integer> predators = new LinkedHashMap<>();
        for (int s : out) {
            predators.put(s, predator(s));
        }
        for (int s : out) {
            int pred = predators.get(s);
            if (pred >= 0) {
                PlayerState p = players.get(pred);
                p.vp = p.vp.plus(Vp.ONE);
                if (!out.contains(pred)) {
                    p.pool += 6;
                }
            }
        }
        for (int s : out) {
            PlayerState p = players.get(s);
            p.ousted = true;
            for (Zone z : List.of(Zone.READY, Zone.TORPOR, Zone.IN_PLAY)) {
                for (int iid : List.copyOf(p.zone(z))) {
                    removeFromGame(iid);
                }
            }
            // ENGINE-CONV-019: the rulebook does not say; the Edge returns to the central area, uncontrolled
            if (edge == s) {
                edge = -1;
            }
            log(p.name + " is ousted");
        }
        List<Integer> alive = alive();
        if (alive.size() <= 1) {
            if (alive.size() == 1) {
                PlayerState last = players.get(alive.getFirst());
                last.vp = last.vp.plus(Vp.ONE);
            }
            over = true;
            log("the game is over");
        }
    }

    /** Removed from the game, not burned: no "when burned" effects; cards on it are burned (Rulebook p. 15). */
    void removeFromGame(int iid) {
        CardInstance c = card(iid);
        for (int on : List.copyOf(c.attached)) {
            burn(on);
        }
        c.counters = 0;
        move(iid, Zone.REMOVED, c.owner);
    }

    /**
     * Whether the minion may take this action now. A minion can't take an action with the same action card, or the
     * same card in play, more than once each turn, even if it unlocks (Rulebook p. 24); basic actions may be repeated
     * unless an effect says otherwise ("cannot perform the same action again this turn", Change of Target), and then
     * only with the same target (Change of Target rulings, RTR 19950509).
     */
    boolean mayTake(int minion, String key) {
        CardInstance c = card(minion);
        if (!key.startsWith("basic:") && c.actedTurn == turnNumber && c.actedKeys.contains(key)) {
            return false;
        }
        return !Statics.cannotRepeat(this, minion, key);
    }

    /** Records an action taken, for {@link #mayTake}. */
    void taken(int minion, String key) {
        CardInstance c = card(minion);
        List<String> keys = new ArrayList<>(c.actedTurn == turnNumber ? c.actedKeys : List.of());
        keys.add(key);
        c.actedKeys = List.copyOf(keys);
        c.actedTurn = turnNumber;
    }

    ActionState startAction(int acting, String kind, int target) {
        action = new ActionState(nextActionId++, acting, controller(acting), kind, target);
        return action;
    }

    /** Modifiers of the action expire with it (Rulebook p. 26). */
    void endAction() {
        int id = action.id;
        modifiers.removeIf(m -> m.action() == id);
        uses.removeIf(k -> k.startsWith("action:" + id + ":"));
        triggers.removeIf(t -> t.action() == id);
        pendingManeuvers.removeIf(m -> m[2] == id);
        action = null;
        referendum = null;
        lasting.removeIf(l -> !l.alive(this));
    }
}
