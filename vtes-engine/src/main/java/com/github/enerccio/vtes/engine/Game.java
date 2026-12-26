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
    /** The card whose effect ran last (an {@link EffectTask}'s source): the action's own effects tell from it. */
    int effectSource = -1;
    int turnPlayer;
    /** 1 for the first turn of the game; the first three turns get fewer transfers (Rulebook p. 35). */
    int turnNumber = 1;
    /** Ready titled vampires that have just been burned or sent to torpor: vampire, controller, votes, to torpor. */
    ArrayList<int[]> titledLeft = new ArrayList<>();
    /** The vampire of an open Leadership Vacuum window, its controller and votes as it left (-1: none). */
    int titledLeaving = -1;
    int titledLeavingSeat = -1;
    int titledLeavingVotes;
    /** Actions announced in actionsTurn (Gharston Roland). */
    private int actionsTurn = -1;
    private int actionsCount;

    int actionsThisTurn() {
        return actionsTurn == turnNumber ? actionsCount : 0;
    }

    void actionsThisTurn(int n) {
        actionsTurn = turnNumber;
        actionsCount = n;
    }
    Phase phase = Phase.UNLOCK;
    /** The seat that has the Edge, -1 while it is uncontrolled (Rulebook p. 14). */
    int edge = -1;
    /** The Edge's holder at the last step boundary, to raise edge_lost when it changes (Sennadurek). */
    int lastEdge = -1;
    /**
     * Methuselahs at 0 pool or less whose oust waits for the "being ousted" window (Life Boon: "a Methuselah with no
     * pool"), opened at the next step boundary ({@link OustWindow}); empty when nobody holds a card for it.
     */
    List<Integer> oustPending = new ArrayList<>();
    /** The Methuselah the "being ousted" window is open for, -1 for none. */
    int beingOusted = -1;
    /** The window has been offered for the pending ousts: the next check ousts them. */
    boolean oustWindowDone;
    ActionState action;
    int nextActionId = 1;
    /** The next referendum's id (ReferendumState.id). */
    int nextReferendumId = 1;
    ArrayList<Modifier> modifiers = new ArrayList<>();
    Rng rng;
    ArrayList<String> log = new ArrayList<>();
    /** The lines that not every Methuselah reads alike, by their place in the log. */
    java.util.Map<Integer, Secret> secrets = java.util.Map.of();

    /** A line that names a card some can't see: {@code seats} read it as it is, the others {@code instead}. */
    record Secret(java.util.Set<Integer> seats, String instead) {
    }
    ArrayList<String> answers = new ArrayList<>();
    ArrayDeque<Task> stack = new ArrayDeque<>();
    /** The direction of play is reversed (Reversal of Fortunes): the next turn is the predator's. Prey and predator stay. */
    boolean reversed;
    /** The next referendum called by any vampire passes automatically (Charming Lobby). */
    boolean autoPassNext;
    /** The votes each vampire cast in the most recent referendum, and its turn (Tribunal Judgment). */
    Map<Integer, Integer> lastVotesCast = Map.of();
    int lastReferendumTurn = -1;
    /**
     * The seating order around the table, clockwise (to the left); null while it is the seats' own order. Dramatic
     * Upheaval and Kindred Restructure change it, so prey, predator and "clockwise" are read through it ({@link #around}).
     */
    List<Integer> seating;
    /** The pool the next predator earns for ousting their prey instead of 6 (Political Flux), -1 for the usual. */
    int oustReward = -1;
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
    /** Bargains are asked for (a game option, off by default: older saved games replay as they were). */
    boolean bargains;
    /** Rescues are asked for across the table (a game option of its own, off by default for the same reason). */
    boolean pleas;
    /** The recursions each Methuselah began with (limited play), 0 for none. */
    int recursions;
    /** The promises made at the table, kept and broken alike (public: they are made aloud). Records, so a copy is shallow. */
    List<Bargains.Promise> promises = List.of();
    /**
     * Hidden cards a Methuselah has looked at (Courier, Patterns in the Chaos): "seat:iid" to the zone it was seen in. The
     * card stays known to them while it stays in that zone. Records of strings, so a copy is shallow.
     */
    java.util.Map<String, Zone> known = java.util.Map.of();
    /**
     * Cards played through "as if he or she were a prince" (Will of the Council): card iid to "minion:title". That
     * card's own requirements see the minion with the title, its fizzle check too; nothing else does.
     */
    java.util.Map<Integer, String> titleGrants = java.util.Map.of();
    /**
     * The clans and sects a vampire has met "only once each game" by its grant (Vidal Jarbeaux): "minion|clan|X" or
     * "minion|sect|X" to the card that used it, whose own requirements keep seeing it.
     */
    java.util.Map<String, Integer> asIfUsed = java.util.Map.of();
    /**
     * A vampire trait met "as if" for one card (Vidal Jarbeaux): the card's id to "minion|trait|value" (red_list,
     * black_hand, seraph, flight), read by that card's own requirements and effects only.
     */
    java.util.Map<Integer, String> traitGrants = java.util.Map.of();
    /** The trait being tried as a card's requirements are checked, "minion|trait|value", or null. */
    String traitProbe;
    /** Red List minions marked this turn (Rulebook p. 41), as "seat:minion:turn". */
    java.util.Set<String> redMarks = java.util.Set.of();
    /** A played card and the minion it has no effect on (Resilient Mind: "that card has no effect on them"). */
    java.util.Map<Integer, Integer> noEffect = java.util.Map.of();
    /** Last Stand: the seat that takes the next turn once the current action is over, -1 for none. */
    int lastStandNext = -1;
    /** "minion:title" while a play's requirements are checked through such a grant; null otherwise. */
    String titleProbe;
    /** "minion|sect|clan" while a play's requirements are checked as if of that sect and clan (Mata Hari); null otherwise. */
    String clanSectProbe;
    /** Set while a card in play asks whether a minion meets a card's requirements (Piper): no "as if" grants then. */
    boolean noAsIf;
    /** The vampire just moved to the ready region in the influence phase, while its window is open (Proxy Kissed). */
    int influenced = -1;

    /**
     * Hidden cards that a Methuselah was shown, for their person only: where the cards were then, and which they were.
     *
     * @param turn  the turn it was on
     * @param where "Bob's hand"
     * @param cards the ids of the cards (not the iids: a card can be somewhere else by now), in the order they lay
     */
    public record Look(int seat, int turn, String where, List<Integer> cards) {
        public Look {
            cards = List.copyOf(cards);
        }
    }

    /** What the Methuselahs have looked at so far; a copy without the game's history has none. */
    private ArrayList<Look> looks = new ArrayList<>();
    /** This is no copy without the game's history. */
    private boolean history = true;

    /** The Methuselah is shown cards that lie in one place, and knows them while they stay there. */
    void look(int seat, List<Integer> iids) {
        iids.forEach(i -> look(seat, i));
        if (history && !iids.isEmpty()) {
            looks.add(new Look(seat, turnNumber, where(card(iids.getFirst())), iids.stream().map(i -> card(i).cardId).toList()));
        }
    }

    /**
     * The top cards of the others' libraries and crypts that the Methuselah may look at in this phase only (Tiberius: the prey's library in the unlock phase), which may
     * pass without a question: their person is shown them as the phase comes to its effects.
     */
    void lookAtTops(int seat) {
        if (!history) {
            return;
        }
        PlayerView v = view(seat);
        for (PlayerState p : players) {
            for (Zone z : List.of(Zone.LIBRARY, Zone.CRYPT)) {
                int top = p.seat == seat ? -1 : v.seenTop(p.seat, z);
                if (top >= 0) {
                    looks.add(new Look(seat, turnNumber, where(card(top)), List.of(card(top).cardId)));
                }
            }
        }
    }

    private String where(CardInstance c) {
        String of = seatName(areaSeat(c)) + "'s ";
        return switch (c.zone) {
            case HAND -> of + "hand";
            case LIBRARY -> of + "library";
            case CRYPT -> of + "crypt";
            case UNCONTROLLED -> of + "uncontrolled region";
            default -> of + "cards";
        };
    }

    /** What the Methuselahs have looked at from {@code from} on, each for the seat it names alone: not in a save, a replay makes it again. */
    public List<Look> looks(int from) {
        return List.copyOf(looks.subList(Math.min(from, looks.size()), looks.size()));
    }

    /** Records that the Methuselah has looked at a hidden card. */
    void look(int seat, int iid) {
        java.util.Map<String, Zone> k = new java.util.HashMap<>(known);
        k.put(seat + ":" + iid, card(iid).zone);
        known = java.util.Map.copyOf(k);
    }

    /** Whether the Methuselah has looked at the card and it is still where they saw it. */
    boolean knows(int seat, int iid) {
        return known.get(seat + ":" + iid) == card(iid).zone;
    }
    /** The turn player's ready minions that were unlocked as their turn began (Dr. Jest), read in the unlock phase. */
    java.util.Set<Integer> unlockedAtTurnStart = new java.util.HashSet<>();
    /** The combat in progress, null if none. */
    CombatState combat;
    int nextCombatId;
    /** The damage_taken_bonus of the combat that has just ended, while its end is resolved (Catatonic Fear's damage). */
    Map<Integer, Integer> endingBonus;
    /** The bindings an {@link EffectTask} ended with, read by the task under it (the referendum's terms). */
    Map<String, Object> effectEnv = Map.of();
    /** Delayed triggers ({@code on} inside an effect): alive while the action they were made in is (catalog: on). */
    ArrayList<Trigger> triggers = new ArrayList<>();
    /** Lasting effects ({@code lasting} blocks), each alive until its scope ends ({@link LastingEffect#alive}). */
    ArrayList<LastingEffect> lasting = new ArrayList<>();
    int nextLastingId;
    /** Optional maneuvers granted for the resulting combat of an action (Spirit's Touch): {minion, count, action id}. */
    ArrayList<int[]> pendingManeuvers = new ArrayList<>();
    /** Combats begun by an effect during a combat (Blissful Agony [VAL]), run once that combat is over: {first, second}. */
    ArrayList<int[]> combatsAfter = new ArrayList<>();

    /** Replacements waiting ("do not replace until"): {@code seat} draws when {@code timing} of {@code whose} comes. */
    ArrayList<Delayed> delayed = new ArrayList<>();
    /** Names of the events played this game: each event only once per game, across all players (Rulebook p. 13). */
    List<String> eventsPlayed = List.of();
    /** Actions announced in the current minion phase (Channel 10: "not usable during the first action"). */
    int actionsThisPhase;
    /** Set by {@code instead()} in a "would" trigger: the event it caught does not happen (Visit from the Capuchin). */
    boolean insteadDone;
    /** Something happened since the last state check ({@code on state_check}: Maleficia's "burn this card if ..."). */
    boolean stateDirty;
    /** Master phase actions gained during the current master phase (The Parthenon). */
    int extraMasterActions;
    /**
     * A range set for the first round of the action's resulting combat before that combat begins ("if blocked, range in
     * the first round ... is set to long": Squirrel Balance, Asanbonsam Ghoul): -1 none, 0 close, 1 long; the first wins.
     */
    int presetRange = -1;
    /** The turn player's discard phase action is used (DiscardPhase, and The Uncoiling's cost). */
    boolean discardActionUsed;
    /** The vampire a passed blood hunt would burn, while its Lay Low window is open (SoloWindow); else -1. */
    int bloodHuntBurning = -1;
    /**
     * A combat card in an ash heap that a minion may play now as if from its controller's hand (Reality Mirror), for
     * the rest of the combat step it was made playable in.
     */
    record Mirror(int card, int minion, int combat, int round, String step, boolean own) {
    }

    Mirror mirror;
    /** The vampire that would be burned, in the would_burn window (Reform Body), or -1. */
    int wouldBurn = -1;
    /** The vampire that would gain blood, in the blood_would_gain window (Final Loosening), or -1; and how much. */
    int wouldGain = -1;
    int wouldGainAmount;
    /** How much of that gain is replaced so far (replace_gain). */
    int gainCut;
    /** The replaced part of the last gain whose window has closed, for the kernel step that gains it next. */
    int gainCutFor = -1;
    int gainCutAmount;
    /** Tajdid: "Until the end of the game, the Blood Curse no longer prevents Assamites from committing diablerie". */
    boolean bloodCurseLifted;
    /** The diablerist of the diablerie in its would-be-burned window (Crimson Fury), -1 otherwise. */
    int wouldBurnBy = -1;
    /** "Instead, this vampire goes to torpor" was played in the would_burn window. */
    boolean burnAverted;
    /** The passed blood hunt was cancelled before its burn (Absolution of the Diabolist). */
    boolean bloodHuntCancelled;
    /** The turn player skips this turn (First Tradition: The Masquerade), decided as the turn begins. */
    boolean skipTurn;
    /** The diablerie just committed, while its window before the blood hunt is open: diablerist, victim, victim's blood. */
    int[] diablerieDone;
    /** A vampire that has just burned another by diablerie, and the burned one, while that window is open (Soul Stealing). */
    int[] burnedBy;
    /** Discard phase actions gained this discard phase, beyond the one (Powerbase: Los Angeles). */
    int extraDiscardActions;
    /** The turn player's master phase actions left, during their master phase (Tension in the Ranks spends one). */
    int masterActionsLeft;
    /** The card whose cost is being paid (the "paying_cost" window: The Shard), else -1; and the reduction gained. */
    int paying = -1;
    /** The minion playing the card being paid for (the paying_cost window's {@code played_by}), -1 for none. */
    int payingMinion = -1;
    int costReduction;
    /** The cost a {@link CostWindow} settled for its card: how much less pool and blood is paid. */
    int reducedPool;
    int reducedBlood;
    /**
     * The "as played" windows open, innermost last (docs/design.md, "As played" window): only cancels go into them. A
     * cancel can itself be cancelled, so they stack.
     */
    ArrayList<AsPlayed> asPlayed = new ArrayList<>();
    /** The window that closed last, read by the task that opened it. */
    AsPlayed lastAsPlayed;
    /** Action cards cancelled as played so far (Enkil Cog: the minion may then take an action again, LSJ 20081213-1). */
    int cancelledActions;
    /** The combat that ended last: "after the combat ends" effects still read it (FBI Special Affairs Division). */
    CombatState lastCombat;
    /** The action that ended last, for triggers drained after it ("a combat card Henry played during that action"). */
    ActionState lastAction;
    /** A vampire's gain of blood, by combat and action (Slake the Thirst); cleared as each turn begins. */
    record BloodGain(int minion, int amount, int combat, int action, int source) {}
    List<BloodGain> bloodGains = new ArrayList<>();

    /** A card in its "as played" window: who plays it (with which minion, -1 for none), and whether it was cancelled. */
    /** @param targets the cards and minions the card is played on, as it is played ("a frenzy card played on this vampire") */
    record AsPlayed(int card, int minion, int seat, boolean cancelled, boolean costPaid, List<Integer> targets) {
    }

    /**
     * A replacement waiting ("do not replace until X"): {@code seat} draws when {@code timing} comes: of Methuselah
     * {@code whose} for a phase, of card {@code card} for leaves_play, any for diablerie, successful_hunt and
     * leaves_torpor. {@code minion} played the card as the acting minion (Learjet's extra draw comes with the delayed
     * replacement, PIB 20110718), else -1.
     */
    record Delayed(int seat, String timing, int whose, int card, int minion) {
        boolean releasedBy(String t, int w, int subject) {
            if (timing.equals("locks_or_turn_ends")) {
                // Hagar Stone: until he locks (whose: his card) or the turn ends
                return t.equals("turn_ends") || t.equals("card_locks") && subject == whose;
            }
            if (!timing.equals(t)) {
                return false;
            }
            return switch (t) {
                case "leaves_play", "card_resolved" -> card == subject;
                // "until your prey is ousted" (The Rising): that Methuselah's ousting, any with none named (whose: -1)
                case "methuselah_ousted" -> whose < 0 || whose == w;
                case "diablerie", "successful_hunt", "leaves_torpor", "combat_ends", "titled_to_torpor",
                     "becomes_liaison", "turn_ends" -> true; // "until after the current turn" (Sonar)
                // Blood Weakens: the end of that action (whose: the action id), or a hand emptied (w: -1)
                case "end_of_action" -> w < 0 || whose == w;
                // "Do not replace until after the action" (Arson): only the end of that action
                case "after_action" -> whose == w;
                default -> whose == w;
            };
        }
    }

    /** A trigger of a card in play, due to run: its body with the bindings of the event (catalog: on). */
    record Firing(int card, Ir.Effect body, Map<String, Object> env, int seat, String timing, int action) {
        Firing(int card, Ir.Effect body, Map<String, Object> env, int seat) {
            this(card, body, env, seat, null, -1);
        }
    }

    /** Triggers raised by events, run at the next step boundary (before the task under them goes on). */
    ArrayList<Firing> queued = new ArrayList<>();
    /** Delayed replacements released, drawn at the next step boundary, before any other effect (LSJ 20100527). */
    ArrayList<Delayed> released = new ArrayList<>();
    /** The hand rule of p. 16 (draw up or discard down) is applied: on for a dealt game, off on a scenario table. */
    boolean handRule;
    /** A hand or a hand size may have changed since the hand rule was last checked. */
    boolean handsDirty;
    /** Statics are being read: values read meanwhile see none (Statics.all). Never set between steps. */
    boolean readingStatics;
    /** What the bodies of lasting effects give, by the body itself ({@link Statics}). */
    final Map<Ir.Effect, java.util.Set<String>> lastingGives = new java.util.IdentityHashMap<>();

    /**
     * An event happened: the triggers of cards in play on {@code timing} are queued, with {@code bound} (and
     * {@code turn_player}, for a phase: {@code whose}), and the delayed replacements it releases are drawn first.
     * {@code subject} is the card the event is about (enters_play, leaves_play), else -1.
     */
    /** The card whose "as it enters play" abilities are being offered (Abilities.Window.ENTERS), else -1. */
    int entering = -1;
    /** Cards that entered play and have "as it enters play" abilities to offer, at the next step boundary. */
    ArrayList<Integer> entered = new ArrayList<>();

    void raise(String timing, int whose, int subject, Map<String, Object> bound) {
        stateDirty = true;
        if (timing.equals("enters_play") && subject >= 0 && (hasEntersAbility(subject) || contestable(subject))) {
            entered.add(subject);
        }
        for (Delayed d : List.copyOf(delayed)) {
            if (d.releasedBy(timing, whose, subject)) {
                delayed.remove(d);
                released.add(d);
            }
        }
        queued.addAll(Triggers.matching(this, timing, whose, subject, bound));
        if (TURN_TRIGGERS.contains(timing) || triggers.stream().anyMatch(t -> t.action() < 0 && t.timing().equals(timing))) {
            // the turn's delayed triggers, once each; those of an earlier turn are gone
            for (Trigger t : List.copyOf(triggers)) {
                if (t.action() >= 0 || t.action() == UNTIL_FIRED && !t.timing().equals(timing)) {
                    continue;
                }
                if (t.action() != UNTIL_FIRED && -1 - t.action() != turnNumber) {
                    triggers.remove(t);
                } else if (t.timing().equals(timing)) {
                    // once, when its condition holds (Chain of Command: when one of them bleeds successfully)
                    Map<String, Object> env = new HashMap<>(t.env());
                    env.putAll(bound);
                    if (holds(t, env)) {
                        triggers.remove(t);
                        queued.add(new Firing(t.source(), t.body(), env, t.seat(), t.timing(), t.action()));
                    }
                }
            }
        }
    }

    /** Delayed triggers that belong to the turn they were made in, not to an action. */
    static final java.util.Set<String> TURN_TRIGGERS = java.util.Set.of("discard_phase", "turn_ends", "minion_phase_ends",
            "pool_lost");
    /**
     * Delayed triggers that wait, past the turn they were made in, until they fire once (Summon Spirit Beast [SPI]: "after
     * the end of your next minion phase", an {@code on turn_begins} that sets an {@code on minion_phase_ends} of that turn).
     */
    static final java.util.Set<String> UNTIL_FIRED_TRIGGERS = java.util.Set.of("turn_begins");
    /** The action of a trigger that waits until it fires ({@link #UNTIL_FIRED_TRIGGERS}). */
    static final int UNTIL_FIRED = Integer.MIN_VALUE;

    /**
     * A unique card that contests by its name as it enters play (Rulebook p. 17). A title card is not: its title is
     * contested instead, with blood (p. 18; the glossary, "Title").
     */
    boolean contestable(int iid) {
        return find(iid).isPresent() && unique(iid) && !program(iid).tags().contains("title")
                && !card(iid).noContest;
    }

    /** In play: in a controlled region or among the master cards in play, or on such a card (not on a contested one). */
    /** "While the bearer is ready, this equipment cannot be moved or stolen" (Eye of Hazimel, tag unmovable_while_ready). */
    boolean unmovable(int iid) {
        CardInstance c = card(iid);
        // "cannot be moved or stolen" at all (Vial of Zapathasura's Vitae, tag unmovable)
        return c.zone == Zone.ON_CARD && c.host >= 0 && (program(iid).tags().contains("unmovable")
                || card(c.host).zone == Zone.READY && program(iid).tags().contains("unmovable_while_ready"));
    }

    boolean inPlayNow(int iid) {
        CardInstance c = card(iid);
        return c.zone == Zone.ON_CARD ? inPlayNow(c.host) : inPlay(c.zone);
    }

    /** The other copies of a unique card, by name, in play or contested: what it contests as it enters play. */
    List<Integer> contestRivals(int iid) {
        List<Integer> out = new ArrayList<>();
        // Political Seizure contests its location as if it were the same card
        int seized = card(iid).seizes;
        if (seized >= 0) {
            CardInstance s = card(seized);
            if (s.zone == Zone.CONTESTED || inPlayNow(seized)) {
                out.add(seized);
            }
            return out;
        }
        for (CardInstance o : cards) {
            if (o.seizes == iid && o.zone == Zone.CONTESTED) {
                out.add(o.iid);
            }
        }
        if (!contestable(iid)) {
            return out;
        }
        String n = name(iid);
        for (CardInstance o : cards) {
            if (o.iid != iid && (o.zone == Zone.CONTESTED || inPlayNow(o.iid)) && contestable(o.iid) && name(o.iid).equals(n)) {
                out.add(o.iid);
            }
        }
        return out;
    }

    /**
     * The contest check, after the card's "as it enters play" window (docs/design.md, the entering-play pipeline): a
     * unique card brought into play while another copy is in play or contested is contested, every copy in play turned
     * face down and out of play (Rulebook p. 17). A copy its controller already has is burned instead: you cannot
     * contest your own card (p. 17). Nobody gets the impulse in between (RBK 2-card-types: Dreams of the Sphinx).
     */
    /**
     * "If the attached vampire's blood is reduced to 0 in combat" (Anathema): a combatant vampire with blood at the last
     * check and none now, whatever took it (RTR 19980623); one that entered combat with none has lost nothing.
     */
    void checkBloodZero() {
        CombatState c = combat;
        if (c == null) {
            return;
        }
        for (int side = 0; side < 2; side++) {
            int m = c.minions[side];
            int blood = card(m).counters;
            if (c.lastBlood[side] > 0 && blood == 0 && isVampire(m) && inPlay(card(m).zone) && !c.burningNow.contains(m)) {
                raise("blood_reduced_to_zero", -1, m, Map.of("minion", new Eval.CardRef(m),
                        "opponent", new Eval.CardRef(c.minions[1 - side])));
            }
            c.lastBlood[side] = blood;
        }
    }

    void checkContest(int iid) {
        if (!inPlayNow(iid) || !contestable(iid)) {
            return;
        }
        List<Integer> rivals = contestRivals(iid);
        if (rivals.isEmpty()) {
            return;
        }
        if (Statics.has(this, "burned_instead_of_contest", iid)) {
            // "Jimmy Dunn cannot be contested; if a second Jimmy would enter play, burn the first Jimmy in play instead"
            // its controller may first play a card "usable if this vampire would be burned" (Reform Body, LSJ 19990719)
            for (int r : rivals) {
                if (ContestBurnTask.mayAvert(this, r)) {
                    push(new ContestBurnTask(r));
                } else {
                    log(name(r) + " is burned instead of contesting the new copy");
                    burn(r);
                }
            }
            return;
        }
        int seat = controller(iid);
        if (rivals.stream().anyMatch(r -> controller(r) == seat)) {
            log(name(iid) + " would contest " + seatName(seat) + "'s own copy and is burned");
            burn(iid);
            return;
        }
        for (int r : rivals) {
            if ((card(r).zone == Zone.READY || card(r).zone == Zone.TORPOR) && program(r).tags().contains("removed_on_leaving")) {
                // "if Sonja leaves play, remove her from the game": the copy in play leaves it for the contest, and the
                // new copy stays face down until its controller's next unlock phase (LSJ 20070829-2)
                log(name(r) + " leaves play for the contest and is removed from the game");
                move(r, Zone.REMOVED, controller(r));
            } else if (card(r).zone != Zone.CONTESTED) {
                toContest(r);
            }
        }
        toContest(iid);
        log(name(iid) + " is contested: every copy is turned face down, out of play");
    }

    /** Political Seizure: the card contests the location as if it were the same card (both face down). */
    void seize(int card, int location) {
        if (!inPlayNow(location) && card(location).zone != Zone.CONTESTED) {
            return;
        }
        card(card).seizes = location;
        if (card(location).zone != Zone.CONTESTED) {
            toContest(location);
        }
        if (card(card).zone != Zone.CONTESTED) {
            toContest(card);
        }
        log(name(card) + " contests " + name(location) + ": both are turned face down, out of play");
    }

    /** Turns a card face down, out of play, with what is on it (no leaving-play events: it waits, ENGINE-CONV-007). */
    void toContest(int iid) {
        CardInstance c = card(iid);
        int seat = controller(iid);
        c.contestFrom = c.zone;
        c.contestHost = c.zone == Zone.ON_CARD ? c.host : -1;
        detach(c);
        c.zone = Zone.CONTESTED;
        c.wasContested = true;
        c.zoneSeat = seat;
        players.get(seat).zone(Zone.CONTESTED).add(iid);
        handsDirty = true;
    }

    /**
     * The others yielded: the card is unlocked and turned face up (Rulebook p. 17), where it was. A card that was on a
     * minion goes back on it, or is burned if that minion is no longer in play under its controller (ENGINE-CONV-028).
     */
    void endContest(int iid) {
        CardInstance c = card(iid);
        int seat = c.zoneSeat;
        Zone to = c.contestFrom == null ? Zone.IN_PLAY : c.contestFrom;
        int host = c.contestHost;
        c.contestFrom = null;
        c.contestHost = -1;
        c.locked = false;
        if (to == Zone.ON_CARD) {
            if (host < 0 || !inPlayNow(host) || controller(host) != seat || !isMinion(rootOf(host))) {
                log(name(iid) + " wins its contest, but its minion is gone: it is burned");
                burn(iid);
                return;
            }
            detach(c);
            c.zone = Zone.ON_CARD;
            c.host = host;
            card(host).attached.add(iid);
        } else {
            detach(c);
            c.zone = to;
            c.zoneSeat = seat;
            players.get(seat).zone(to).add(iid);
        }
        handsDirty = true;
        log(name(iid) + " wins its contest and is turned face up");
    }

    private int rootOf(int iid) {
        CardInstance c = card(iid);
        return c.zone == Zone.ON_CARD ? rootOf(c.host) : iid;
    }

    private boolean hasEntersAbility(int iid) {
        Ir.CardProgram p = find(iid).orElse(null);
        return p != null && p.modes().stream().anyMatch(m -> m.abilities().stream()
                .anyMatch(a -> a.play().when() != null && a.play().when().timing().name().equals("enters_play")));
    }

    void release(String timing, int whose) {
        raise(timing, whose, -1, Map.of());
    }

    /** A delayed trigger: when {@code timing} happens during action {@code action}, run {@code body} if the condition holds. */
    record Trigger(String timing, Ir.Expr condition, Ir.Effect body, Map<String, Object> env, int seat, int source, int action) {
    }

    /**
     * Whether the current action's own "after resolution" trigger will start a combat (Siren's Lure [mel]): a combat
     * waiting, so no other effect may queue one until it begins (LSJ 20021121).
     */
    boolean combatAfterAction() {
        return action != null && triggers.stream().anyMatch(t -> t.action() == action.id
                && (t.timing().equals("action_resolved") || t.timing().equals("combat_ends")) && invokes(t.body(), "enter_combat"));
    }


    /**
     * A lasting effect. Its body holds modifiers read like statics ({@code cannot_repeat_action}) or a {@code grant}ed
     * ability. Scopes: {@code turn} (key: the turn number), {@code action} (the action id), {@code combat} and
     * {@code first_round} (the combat id: the current combat, or the action's resulting combat while none has started),
     * {@code next_unlock} (through the next unlock phase of {@code seat}: the count of unlock phases it waits for).
     */
    record LastingEffect(int id, String scope, int key, int action, Ir.Effect body, Map<String, Object> env, int seat, int source) {
        /** A round's key: its combat id times this, plus the round. */
        static final int ROUNDS = 1000;

        boolean alive(Game g) {
            return switch (scope) {
                case "turn" -> key == g.turnNumber;
                case "action" -> g.action != null && g.action.id == key;
                case "combat", "first_round" -> g.combat != null
                        ? g.combat.id == key && (scope.equals("combat") || g.combat.round == 1)
                        : g.nextCombatId == key && g.action != null && g.action.id == action;
                case "next_unlock" -> g.player(seat).unlocks < key;
                case "game" -> true;
                // "as long as he or she remains in torpor" (Wooden Stake): dropped as the minion leaves torpor
                case "torpor" -> g.card(key).zone == Zone.TORPOR;
                // "this round": the combat and round it was made in
                case "round" -> g.combat != null && g.combat.id * ROUNDS + g.combat.round == key;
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
        List<Trigger> due = due(timing);
        // pushed in reverse, so they run in the order they were made
        for (int i = due.size() - 1; i >= 0; i--) {
            run(due.get(i), bindings);
        }
    }

    /** The current action's delayed triggers for {@code timing}, in the order they were made. */
    List<Trigger> due(String timing) {
        List<Trigger> due = new ArrayList<>();
        for (Trigger t : triggers) {
            if (t.timing().equals(timing) && action != null && t.action() == action.id) {
                due.add(t);
            }
        }
        return due;
    }

    /** Runs a delayed trigger if its condition holds. */
    void run(Trigger t, Map<String, Object> bindings) {
        Map<String, Object> env = new HashMap<>(t.env());
        env.putAll(bindings);
        if (holds(t, env)) {
            push(new EffectTask(t.body(), env, t.seat(), t.source()));
        }
    }

    /** Whether a delayed trigger's condition holds; one naming something that doesn't exist does not. */
    boolean holds(Trigger t, Map<String, Object> env) {
        if (t.condition() == null) {
            return true;
        }
        try {
            return Eval.bool(this, t.condition(), env);
        } catch (Unbound e) {
            return false;
        } catch (RuntimeException e) {
            if (e instanceof GameStopped || t.source() < 0 || !CardRegistry.custom(card(t.source()).cardId)) {
                throw e;
            }
            leaveOut(e, t.source());
            return false;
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
        return start(registry, decks, seed, null);
    }

    /** How a deck lies on the table: places in its crypt and library lists, the top card first. */
    public record Order(List<Integer> crypt, List<Integer> library) {
    }

    /** As {@link #start(CardRegistry, List, long)}, each seat's deck lying in the order given instead of being shuffled. */
    public static Game start(CardRegistry registry, List<Deck> decks, long seed, List<Order> orders) {
        Game g = table(registry, decks.stream().map(Deck::name).toList(), seed);
        for (int s = 0; s < decks.size(); s++) {
            Deck d = decks.get(s);
            for (int id : d.crypt()) {
                g.newCard(id, s, Zone.CRYPT);
            }
            for (int id : d.library()) {
                g.newCard(id, s, Zone.LIBRARY);
            }
            List<Integer> crypt = g.players.get(s).zone(Zone.CRYPT);
            List<Integer> library = g.players.get(s).zone(Zone.LIBRARY);
            if (orders == null) {
                g.rng.shuffle(crypt);
                g.rng.shuffle(library);
            } else {
                lay(crypt, orders.get(s).crypt());
                lay(library, orders.get(s).library());
            }
            for (int i = 0; i < 7; i++) {
                g.draw(s);
            }
            for (int i = 0; i < 4; i++) {
                g.drawCrypt(s);
            }
        }
        g.handRule = true;
        g.beginTurn(0, Phase.UNLOCK);
        return g;
    }

    private static void lay(List<Integer> pile, List<Integer> order) {
        if (order.size() != pile.size() || order.stream().distinct().count() != order.size()) {
            throw new IllegalArgumentException("an order of " + order.size() + " places for " + pile.size() + " cards");
        }
        List<Integer> cards = List.copyOf(pile);
        for (int i = 0; i < cards.size(); i++) {
            pile.set(i, cards.get(order.get(i)));
        }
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
        g.effectSource = effectSource;
        g.turnNumber = turnNumber;
        g.actionsTurn = actionsTurn;
        for (int[] t : titledLeft) {
            g.titledLeft.add(t.clone());
        }
        g.titledLeaving = titledLeaving;
        g.titledLeavingSeat = titledLeavingSeat;
        g.titledLeavingVotes = titledLeavingVotes;
        g.actionsCount = actionsCount;
        g.phase = phase;
        g.edge = edge;
        g.lastEdge = lastEdge;
        g.reversed = reversed;
        g.autoPassNext = autoPassNext;
        g.lastVotesCast = lastVotesCast;
        g.lastReferendumTurn = lastReferendumTurn;
        g.seating = seating;
        g.oustReward = oustReward;
        g.oustPending = new ArrayList<>(oustPending);
        g.beingOusted = beingOusted;
        g.oustWindowDone = oustWindowDone;
        g.action = action == null ? null : action.copy();
        g.nextActionId = nextActionId;
        g.nextReferendumId = nextReferendumId;
        g.modifiers = new ArrayList<>(modifiers);
        g.rng = rng.copy();
        if (history) {
            g.log = new ArrayList<>(log);
            g.secrets = secrets;
            g.answers = new ArrayList<>(answers);
            g.looks = new ArrayList<>(looks);
        }
        g.history = this.history && history;
        for (Iterator<Task> it = stack.descendingIterator(); it.hasNext(); ) {
            g.stack.push(it.next().copy());
        }
        g.pending = pending;
        g.over = over;
        g.turnLimit = turnLimit;
        g.batch = batch;
        g.uses = new ArrayList<>(uses);
        g.referendum = referendum == null ? null : referendum.copy();
        g.bargains = bargains;
        g.pleas = pleas;
        g.recursions = recursions;
        g.promises = promises;
        g.known = known;
        g.titleGrants = titleGrants;
        g.asIfUsed = asIfUsed;
        g.traitGrants = traitGrants;
        g.redMarks = redMarks;
        g.noEffect = noEffect;
        g.lastStandNext = lastStandNext;
        g.unlockedAtTurnStart = new java.util.HashSet<>(unlockedAtTurnStart);
        g.effectEnv = effectEnv;
        g.combat = combat == null ? null : combat.copy();
        g.nextCombatId = nextCombatId;
        g.endingBonus = endingBonus == null ? null : new java.util.HashMap<>(endingBonus);
        g.triggers = new ArrayList<>(triggers);
        g.delayed = new ArrayList<>(delayed);
        g.repeatDue = new ArrayList<>(repeatDue);
        g.repeats = new ArrayList<>();
        for (int[] r : repeats) {
            g.repeats.add(r.clone());
        }
        g.queued = new ArrayList<>(queued);
        g.entered = new ArrayList<>(entered);
        g.entering = entering;
        g.influenced = influenced;
        g.released = new ArrayList<>(released);
        g.handRule = handRule;
        g.handsDirty = handsDirty;
        g.eventsPlayed = eventsPlayed;
        g.actionsThisPhase = actionsThisPhase;
        g.insteadDone = insteadDone;
        g.stateDirty = stateDirty;
        g.extraMasterActions = extraMasterActions;
        g.presetRange = presetRange;
        g.discardActionUsed = discardActionUsed;
        g.extraDiscardActions = extraDiscardActions;
        g.bloodHuntBurning = bloodHuntBurning;
        g.mirror = mirror;
        g.wouldBurn = wouldBurn;
        g.wouldGain = wouldGain;
        g.wouldGainAmount = wouldGainAmount;
        g.gainCut = gainCut;
        g.gainCutFor = gainCutFor;
        g.gainCutAmount = gainCutAmount;
        g.bloodCurseLifted = bloodCurseLifted;
        g.wouldBurnBy = wouldBurnBy;
        g.burnAverted = burnAverted;
        g.bloodHuntCancelled = bloodHuntCancelled;
        g.skipTurn = skipTurn;
        g.diablerieDone = diablerieDone;
        g.burnedBy = burnedBy;
        g.masterActionsLeft = masterActionsLeft;
        g.paying = paying;
        g.payingMinion = payingMinion;
        g.costReduction = costReduction;
        g.reducedPool = reducedPool;
        g.reducedBlood = reducedBlood;
        g.asPlayed = new ArrayList<>(asPlayed);
        g.lastAsPlayed = lastAsPlayed;
        g.cancelledActions = cancelledActions;
        g.lastCombat = lastCombat == null ? null : lastCombat.copy();
        g.lastAction = lastAction == null ? null : lastAction.copy();
        g.bloodGains = new ArrayList<>(bloodGains);
        g.lasting = new ArrayList<>(lasting);
        g.nextLastingId = nextLastingId;
        // a copy goes on from the same count, so that a search can't take more than the game may
        g.work = work;
        g.workBefore = workBefore;
        g.reading = reading;
        g.broken = broken;
        g.skipped = skipped;
        for (int[] m : combatsAfter) {
            g.combatsAfter.add(m.clone());
        }
        for (int[] m : pendingManeuvers) {
            g.pendingManeuvers.add(m.clone());
        }
        return g;
    }

    /**
     * A copy as {@code seat} could imagine it (docs/design.md, Bots: search with hidden cards sampled): what that
     * Methuselah can't see is dealt again at random, so a search on the copy learns nothing hidden. Its own library and
     * crypt are reshuffled; each other Methuselah's hand and library are pooled and dealt back (the hand keeping its
     * size), and their uncontrolled region and crypt likewise, the blood and the cards on uncontrolled vampires (Brainwash) staying where they are.
     * The copy's own random draws are reseeded. Not yet: the known-facts log (cards revealed to {@code seat}) is not
     * kept, so a revealed card may be dealt elsewhere. The copy has no log or answers of the game so far.
     */
    public Game sample(int seat, long seed) {
        Game g = copy(false);
        g.rng = new Rng(seed);
        // the cards are dealt again, so what was looked at is no longer where it was (the known-facts log is not built)
        g.known = java.util.Map.of();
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

    /** Pools two hidden zones and deals them back at random, the first keeping its size and what lies on its cards. */
    private void redeal(PlayerState p, Zone first, Zone second) {
        List<Integer> a = p.zone(first);
        List<Integer> b = p.zone(second);
        List<Integer> counters = new ArrayList<>();
        List<ArrayList<Integer>> attached = new ArrayList<>();
        for (int iid : a) {
            counters.add(card(iid).counters);
            attached.add(card(iid).attached);
            card(iid).attached = new ArrayList<>();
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
            if (i < n) {
                c.attached = attached.get(i);
                c.attached.forEach(x -> card(x).host = c.iid);
            }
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

    /**
     * What the cards may ask for between two questions (ENGINE-CONV-043), in evaluations of expressions and the like: about ten
     * times the most that the official cards took in the random decks' games (docs/custom-cards.md, The work limit).
     */
    static final long WORK_LIMIT = 10_000_000;
    /** And in the whole game. */
    static final long GAME_WORK_LIMIT = 400_000_000L;
    /** A line of the log counts as this much. */
    private static final int LINE_WORK = 20;
    /** A part of a card that fails counts as this much. */
    private static final int FAILURE_WORK = 50;
    /** Lines a game's log may have. */
    static final int LOG_LIMIT = 20_000;
    /** While a question is open: what is read then (by a view, a bot) is no part of the game, and doesn't count. */
    private static final long IDLE = Long.MIN_VALUE / 2;
    /** The work since the last answer, {@link #IDLE} while a question is open. */
    long work = IDLE;
    /** The work up to the last question. */
    private long workBefore;
    /** The card whose script is being read, the card itself (not its id); -1 for none. For the message of {@link GameStopped}. */
    int reading = -1;
    /** Why the game broke off, null while it runs. */
    private GameStopped broken;
    /** The parts of custom cards that could not be run. */
    private List<Skipped> skipped = List.of();

    /** A part of a custom card that could not be run, and why (ENGINE-CONV-044). */
    public record Skipped(int card, String why) {
    }

    /** Counts work done: about one for each value read. */
    void work(long n) {
        if ((work += n) > WORK_LIMIT) {
            throw stopped("it takes too much work");
        }
    }

    /** What the game's cards took so far (ENGINE-CONV-043). */
    public long workDone() {
        return workBefore + Math.max(0, work);
    }

    private GameStopped stopped(String why) {
        return stopped(why, null);
    }

    private GameStopped stopped(String why, Throwable cause) {
        int card = blamed();
        return new GameStopped(card, (card < 0 ? "the game stops: " : registry.get(card).name() + " stops the game: ") + why, cause);
    }

    /** The id of the card that is at work: a custom one if the script read, the effect or a task on the stack has one, else any; -1 for none. */
    private int blamed() {
        List<Integer> suspects = new ArrayList<>();
        suspects.add(reading);
        suspects.add(effectSource);
        stack.stream().limit(100).forEach(t -> suspects.add(t instanceof EffectTask e ? e.source() : t instanceof PlayTask p ? p.card() : -1));
        int any = -1;
        for (int iid : suspects) {
            if (iid >= 0 && iid < cards.size()) {
                int id = card(iid).cardId;
                if (CardRegistry.custom(id)) {
                    return id;
                }
                any = any < 0 ? id : any;
            }
        }
        return any;
    }

    /**
     * A part of a card failed. A custom card's is left out and noted; what the kernel can't run yet is left out for every card;
     * anything else is a fault of the engine and goes on.
     */
    void leaveOut(RuntimeException e, int card) {
        if (e instanceof GameStopped) {
            throw e;
        }
        work(FAILURE_WORK);
        boolean custom = card >= 0 && CardRegistry.custom(card(card).cardId);
        if (custom && !(e instanceof Unbound)) {
            skip(card, e);
        } else if (!(e instanceof Unsupported)) {
            throw e;
        }
    }

    /** Notes a part of a custom card that could not be run. @return why, in words */
    String skip(int card, RuntimeException e) {
        String why = misfit(e);
        Skipped s = new Skipped(card(card).cardId, why);
        if (skipped.size() < 100 && !skipped.contains(s)) {
            List<Skipped> all = new ArrayList<>(skipped);
            all.add(s);
            skipped = List.copyOf(all);
        }
        return why;
    }

    private static String misfit(Throwable e) {
        return e instanceof Unsupported ? e.getMessage() : "it does not fit the game here (" + e.getClass().getSimpleName() + ")";
    }

    /** The parts of custom cards that could not be run so far, each once. */
    public List<Skipped> skipped() {
        return skipped;
    }

    /**
     * The game can't go on from here: what to throw, now and whenever it is asked to. A fault of the engine is thrown as it is,
     * unless the game has custom cards: then one of them is the likely reason, named or not.
     */
    private RuntimeException ended(Throwable e) {
        if (e instanceof NotPossible p && !history) {
            broken = null; // the sample is of no use, and nothing is wrong with a card
        } else if (e instanceof GameStopped s) {
            broken = s;
        } else if (e instanceof StackOverflowError) {
            broken = stopped("it goes on inside itself", e);
        } else if (!registry.extra().isEmpty()) {
            int card = blamed();
            broken = card >= 0 && CardRegistry.custom(card) ? stopped(misfit(e), e) : new GameStopped(-1, "the game stops: " + misfit(e), e);
        }
        pending = null;
        settle();
        return broken != null ? broken : (RuntimeException) e;
    }

    /** The work since the last question is done: what is read from now on doesn't count. */
    private void settle() {
        if (work > 0) {
            workBefore += work;
        }
        work = IDLE;
    }

    /** Runs until the next question; null when the game is over or nothing is left to run. */
    public Question next() {
        if (pending != null) {
            return pending;
        }
        if (broken != null) {
            throw broken;
        }
        work = Math.max(0, work);
        reading = -1;
        try {
            Question q = advance();
            settle();
            if (workBefore > GAME_WORK_LIMIT) {
                throw stopped("the game has taken too much work");
            }
            return q;
        } catch (RuntimeException | StackOverflowError e) {
            throw ended(e);
        }
    }

    private Question advance() {
        long steps = 0;
        while (!over && !stack.isEmpty()) {
            // a task that runs on and on without asking anything is a kernel bug: fail with where it is, rather than
            // hang a game (the fuzzer then reports its seed)
            if (++steps > 2_000_000 || stack.size() > 10_000) {
                int card = blamed();
                if (card >= 0 && CardRegistry.custom(card)) {
                    throw stopped("it goes on and on");
                }
                throw new IllegalStateException("no question after " + steps + " steps (" + stack.size() + " tasks): "
                        + stack.stream().limit(20).map(x -> x.getClass().getSimpleName()).toList() + "; last log: "
                        + log.subList(Math.max(0, log.size() - 15), log.size()));
            }
            if (drain()) {
                continue;
            }
            Task t = stack.peek();
            Task.Step s = t.step(this);
            work(1); // also when a limit passed was taken for a value that can't be read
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
                    work(pending.options().size());
                    return pending;
                }
            }
        }
        if (over) {
            stack.clear();
        }
        return null;
    }

    /**
     * At a step boundary: released replacements are drawn first, then queued triggers run (pushed in reverse, so in
     * the order raised), then the hand rule (p. 16) at a quiet point, never while a card or an effect is resolving.
     */
    private boolean drain() {
        Task top = stack.peek();
        if (top instanceof EffectTask || top instanceof PlayTask || top instanceof ReplaceTask || top instanceof AbilityTask
                || top instanceof AsPlayedTask || top instanceof CostWindow) {
            // a card or an effect is resolving, or a card is being played (its "as played" window: even drawing to
            // replace comes after it, p. 16): its events wait until it is done
            return false;
        }
        if (!repeatDue.isEmpty() && action == null) {
            push(repeatDue.removeFirst()); // Massassi's Honor: the same action again
            return true;
        }
        // one window at a time: a card played into it may still be running (Extremis Boon's auction)
        if (!oustPending.isEmpty() && stack.stream().noneMatch(t -> t instanceof OustWindow)) {
            push(new OustWindow(List.copyOf(oustPending)));
            return true;
        }
        // Blood Weakens: "until the end of that action or until a Methuselah's hand is empty"
        if (delayed.stream().anyMatch(d -> d.timing().equals("end_of_action"))
                && players.stream().anyMatch(p -> !p.ousted && p.zone(Zone.HAND).isEmpty())) {
            release("end_of_action", -1);
        }
        checkBloodZero();
        checkWithdrawals();
        if (edge != lastEdge) {
            // the Edge changed hands or was burned since the last step boundary: its holder lost it (Sennadurek)
            int lost = lastEdge;
            lastEdge = edge;
            if (lost >= 0) {
                raise("edge_lost", -1, -1, Map.of("loser", new Eval.Meth(lost)));
            }
        }
        if (stateDirty) {
            // "burn this card if ..." (Maleficia): checked once anything has happened, at a step boundary
            stateDirty = false;
            queued.addAll(Triggers.matching(this, "state_check", -1, -1, Map.of()));
            // "if Victor's title would be contested, he immediately yields instead of contesting"
            List<Statics.Effect> all = Statics.all(this);
            for (Statics.Effect e : all) {
                // so does a vampire that has lost the benefit of its title (No Confidence, LSJ 20080602)
                if ((e.primitive().equals("title_yields_contest") || e.primitive().equals("loses_title_benefit"))
                        && e.minion() >= 0 && card(e.minion()).zone == Zone.READY) {
                    Held h = held(all, e.minion());
                    String key = h == null ? null : uniqueKey(h, e.minion());
                    if (key != null && !rivals(all, e.minion(), key).isEmpty()) {
                        log(name(e.minion()) + "'s title would be contested: it is yielded at once");
                        yieldTitle(e.minion());
                    }
                }
            }
        }
        if (!queued.isEmpty() || !released.isEmpty()) {
            List<Firing> due = List.copyOf(queued);
            queued.clear();
            // triggers of one card set off together during an action, ordered by the acting Methuselah (Tension in the
            // Ranks, LSJ 20090208-2)
            if (action != null) {
                Map<Integer, List<Firing>> byCard = new LinkedHashMap<>();
                for (Firing f : due) {
                    if (f.card() >= 0 && program(f.card()).tags().contains("ordered_by_acting")) {
                        byCard.computeIfAbsent(f.card(), k -> new ArrayList<>()).add(f);
                    }
                }
                // "if blocked" effects, before block resolution: ordered by the acting Methuselah before any other card
                // or effect (G00105, ANK 20220116)
                List<Firing> blocked = due.stream().filter(f -> "blocked".equals(f.timing()) && f.card() >= 0).toList();
                if (blocked.size() >= 2) {
                    byCard.put(-1, blocked);
                }
                List<Firing> rest = new ArrayList<>(due);
                for (List<Firing> group : byCard.values()) {
                    if (group.size() >= 2) {
                        rest.removeAll(group);
                        push(new FiringOrderTask(action.actingSeat, group));
                    }
                }
                due = List.copyOf(rest);
            }
            for (int i = due.size() - 1; i >= 0; i--) {
                Firing f = due.get(i);
                EffectTask t = new EffectTask(f.body(), f.env(), f.seat(), f.card());
                if ("combat_ends".equals(f.timing()) && f.action() >= 0
                        && !(f.card() >= 0 && program(f.card()).tags().contains("kept_after_new_combat"))) {
                    t.afterCombatOf = f.action();
                    t.unlocks = Prims.contains(f.body(), "unlock");
                }
                push(t);
            }
            List<Delayed> draws = List.copyOf(released);
            released.clear();
            for (int i = draws.size() - 1; i >= 0; i--) {
                Delayed d = draws.get(i);
                if (players.get(d.seat()).ousted) {
                    continue;
                }
                if (phase == Phase.MINION && !d.timing().equals("minion_phase_ends")
                        && Statics.playerTotal(this, "no_replacement_in_minion_phase", d.seat()) > 0) {
                    // released in a minion phase under The Meddling of Semsith: the longer delay wins (LSJ 20070320-1)
                    delayed.add(new Delayed(d.seat(), "minion_phase_ends", turnPlayer, d.card(), d.minion()));
                    log(d.card() >= 0 ? name(d.card()) + " is not replaced until the minion phase ends"
                            : seatName(d.seat()) + " does not replace until the minion phase ends");
                    continue;
                }
                int hagar = d.timing().equals("locks_or_turn_ends") || turnPlayer != d.seat() ? -1 : heldBy(d.seat());
                if (hagar >= 0) {
                    // released in your turn while Hagar Stone is unlocked: his delay is the longer one (LSJ 20070320-1)
                    delayed.add(new Delayed(d.seat(), "locks_or_turn_ends", hagar, d.card(), d.minion()));
                    log(d.card() >= 0 ? name(d.card()) + " is not replaced until " + name(hagar) + " locks or the turn ends"
                            : seatName(d.seat()) + " does not replace until " + name(hagar) + " locks or the turn ends");
                    continue;
                }
                ReplaceTask r = new ReplaceTask(d.seat(), -1, d.minion(), false);
                r.delayedCard = d.card();
                push(r);
            }
            return true;
        }
        // then the "as it enters play" window and the contest check, after the "when it enters play" triggers
        // (docs/design.md, the entering-play pipeline: Erlik distributes his blood before he is contested, LSJ 20080526)
        if (!entered.isEmpty()) {
            int iid = entered.removeFirst();
            if (inPlay(card(iid).zone)) {
                if (Imbued.EntryConviction.applies(this, iid)) {
                    push(new Imbued.EntryConviction(iid)); // after its "as enters play" window and the contest
                }
                push(new EntersPlay(iid));
            }
            return true;
        }
        // "only usable when a ready titled vampire controlled by another Methuselah is burned or sent to torpor"
        // (Leadership Vacuum): a window of the other Methuselahs' out-of-turn master cards
        if (!titledLeft.isEmpty()) {
            int[] t = titledLeft.removeFirst();
            push(new TitledLeft(t[0], t[1], t[2]));
            return true;
        }
        if (handRule && handsDirty && !(top instanceof HandTask)) {
            handsDirty = false;
            // every Methuselah whose hand rule has something to do: a short hand with an empty library has nothing, and
            // must not keep another Methuselah's long hand from being checked
            boolean pushed = false;
            for (int i = players.size() - 1; i >= 0; i--) {
                PlayerState p = players.get(i);
                int size = p.zone(Zone.HAND).size();
                int want = Math.max(0, handWanted(p.seat));
                if (!p.ousted && (size > want || size < want && !p.zone(Zone.LIBRARY).isEmpty())) {
                    push(new HandTask(p.seat));
                    pushed = true;
                }
            }
            if (pushed) {
                return true;
            }
        }
        return false;
    }

    public void answer(String optionId) {
        if (pending == null) {
            throw new IllegalStateException("no question is pending");
        }
        Question q = pending;
        Question.Option o = q.option(optionId);
        pending = null;
        answers.add(optionId);
        work = 0;
        reading = -1;
        try {
            stack.peek().answer(this, q, o);
        } catch (RuntimeException | StackOverflowError e) {
            throw ended(e);
        }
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

    /** The last turn of the game, 0 for none: a tournament round's time limit, or a search's horizon. */
    public int turnLimit() {
        return turnLimit;
    }

    void push(Task t) {
        stack.push(t);
    }

    void log(String line) {
        log.add(line);
        work(LINE_WORK);
        if (log.size() > LOG_LIMIT) {
            throw stopped("the log is too long");
        }
    }

    /** A line about a card that only these seats see. */
    void log(java.util.Set<Integer> seats, String line, String instead) {
        if (seats.size() < players.size()) {
            java.util.Map<Integer, Secret> s = new java.util.HashMap<>(secrets);
            s.put(log.size(), new Secret(java.util.Set.copyOf(seats), instead));
            secrets = java.util.Map.copyOf(s);
        }
        log(line);
    }

    /** The seats that see a card where it is now. */
    java.util.Set<Integer> seeing(int iid) {
        java.util.Set<Integer> out = new java.util.HashSet<>();
        for (PlayerState p : players) {
            if (new PlayerView(this, p.seat).sees(iid)) {
                out.add(p.seat);
            }
        }
        return out;
    }

    // ---- reading ------------------------------------------------------------------------------------------------

    /** Every card of the game, wherever it is. */
    public List<CardInstance> cards() {
        return java.util.Collections.unmodifiableList(cards);
    }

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

    /** Every line as it is, the names of cards that some of the Methuselahs didn't see among them: for a replay, never for a player ({@link #log(int, int)}). */
    public List<String> log() {
        return List.copyOf(log);
    }

    /** The lines from {@code from} on as the Methuselah at {@code seat} reads them; as they are for seat -1. */
    public List<String> log(int seat, int from) {
        List<String> out = new ArrayList<>(log.subList(Math.min(Math.max(0, from), log.size()), log.size()));
        int first = log.size() - out.size();
        if (seat >= 0) {
            secrets.forEach((line, s) -> {
                if (line >= first && !s.seats().contains(seat)) {
                    out.set(line - first, s.instead());
                }
            });
        }
        return out;
    }

    public List<String> answers() {
        return List.copyOf(answers);
    }

    public ActionState action() {
        return action;
    }

    /** The combat in progress, null outside combat. */
    public CombatState combat() {
        return combat;
    }

    public CardRegistry registry() {
        return registry;
    }

    /** Whether the cards' draft effects can be used in this game ({@link CardRegistry#withDraft}). */
    public boolean draftEffects() {
        return registry.draftEffects();
    }

    Ir.CardProgram program(int iid) {
        CardInstance c = card(iid);
        Ir.CardProgram p = registry.get(c.cardId);
        if (c.placeholder) {
            return PLACEHOLDERS.get(p, k -> new Ir.CardProgram(p.id(), p.name(), p.file(), p.version(),
                    p.traits(), List.of(), List.of(), null, List.of()));
        }
        if (c.merged < 0) {
            // played or in play in a draft mode, it has that mode's requirement and costs
            return p.drafted() && c.zone != Zone.HAND && c.zone != Zone.LIBRARY ? p.as(c.mode) : p;
        }
        Ir.CardProgram o = registry.get(card(c.merged).cardId);
        Ir.CardProgram adv = p.traits().advanced() ? p : o;
        Ir.CardProgram base = adv == p ? o : p;
        return ProgramCache.get(MERGED, adv, base, Game::merge);
    }

    /** The card's program, the merged one for a merged vampire; empty for a card with no script. */
    java.util.Optional<Ir.CardProgram> find(int iid) {
        return registry.find(card(iid).cardId).map(p -> card(iid).merged < 0 && !card(iid).placeholder && !p.drafted() ? p : program(iid));
    }

    /** The programs of merged vampires. */
    private static final ProgramCache<Ir.CardProgram> MERGED = new ProgramCache<>();
    /** Textless programs of placeholder allies. */
    private static final ProgramCache<Ir.CardProgram> PLACEHOLDERS = new ProgramCache<>();

    /**
     * A merged vampire (Rulebook p. 36): the advanced card applies in full, its [MERGED] text with it (members guarded by
     * {@code self.merged}); of the base card only its text applies: its statics, triggers, abilities and strikes.
     */
    static Ir.CardProgram merge(Ir.CardProgram adv, Ir.CardProgram base) {
        if (base.modes().isEmpty()) {
            return adv;
        }
        Ir.ModeProgram b = base.modes().getFirst();
        List<Ir.ModeProgram> modes = new ArrayList<>();
        for (Ir.ModeProgram m : adv.modes()) {
            modes.add(new Ir.ModeProgram(m.selector(), m.tags(), m.play(), cat(m.statics(), b.statics()),
                    cat(m.triggers(), b.triggers()), cat(m.abilities(), b.abilities()), cat(m.strikes(), b.strikes()),
                    m.holdingLimit()));
        }
        if (modes.isEmpty()) {
            modes.add(new Ir.ModeProgram(b.selector(), List.of(), null, b.statics(), b.triggers(), b.abilities(), b.strikes(),
                    b.holdingLimit()));
        }
        // the base card's text applies, the vampire traits it names with it ("Black Hand. Seraph.": merged Yazid Tamari,
        // ANK 20180524)
        List<String> tags = new ArrayList<>(adv.tags());
        for (String t : base.tags()) {
            if (MERGED_TRAITS.contains(t) && !tags.contains(t)) {
                tags.add(t);
            }
        }
        return new Ir.CardProgram(adv.id(), adv.name(), adv.file(), adv.version(), adv.traits(), List.copyOf(tags),
                List.copyOf(modes), adv.nativeId(), adv.rulings());
    }

    /** The tags of a base card that are vampire traits of its text, kept by the merged vampire. */
    private static final java.util.Set<String> MERGED_TRAITS = java.util.Set.of("black_hand", "seraph", "red_list", "infernal");

    private static <T> List<T> cat(List<T> a, List<T> b) {
        if (b.isEmpty()) {
            return a;
        }
        List<T> out = new ArrayList<>(a);
        out.addAll(b);
        return List.copyOf(out);
    }

    /** The other version of the vampire, advanced or base, for a merge (Rulebook p. 36), by name. */
    boolean mergesWith(int vampire, int other) {
        if (vampire == other || !isVampire(vampire) || card(vampire).merged >= 0) {
            return false;
        }
        Ir.CardProgram a = registry.get(card(vampire).cardId);
        Ir.CardProgram b = registry.get(card(other).cardId);
        return a.name().equals(b.name()) && a.traits().advanced() != b.traits().advanced()
                && b.traits().types().contains(CardType.VAMPIRE);
    }

    /**
     * Merges {@code incoming} into {@code vampire} (Rulebook p. 36): the counters and cards on the incoming card are
     * burned, and it is put with the vampire, the pair a single vampire until it is burned; excess blood drains.
     */
    void merge(int vampire, int incoming) {
        CardInstance in = card(incoming);
        for (int x : List.copyOf(in.attached)) {
            burn(x);
        }
        in.counters = 0;
        in.kinds.clear();
        store(incoming, vampire);
        card(vampire).merged = incoming;
        // the advanced card wins conflicts, its sect too (Rulebook p. 36): a sect set on the one in play ends with
        // the merge, as an anarch token is burned (Marcus Vitel, ANK 20180524)
        card(vampire).sect = null;
        log(name(vampire) + " is merged with its other version");
        gainBlood(vampire, 0);
    }

    /** "Search your crypt for an advancement card of that vampire (or the base vampire)" (Gift of Experience). */
    void mergeFromCrypt(int vampire) {
        mergeFromCrypt(vampire, false);
    }

    /** anywhere: the crypt, the uncontrolled region or the ash heap (Epiphany), the crypt shuffled afterward. */
    void mergeFromCrypt(int vampire, boolean anywhere) {
        int seat = controller(vampire);
        if (anywhere) {
            for (Zone z : List.of(Zone.UNCONTROLLED, Zone.ASH_HEAP)) {
                for (int c : List.copyOf(player(seat).zone(z))) {
                    if (mergesWith(vampire, c)) {
                        merge(vampire, c);
                        rng.shuffle(player(seat).zone(Zone.CRYPT));
                        return;
                    }
                }
            }
        }
        for (int c : List.copyOf(player(seat).zone(Zone.CRYPT))) {
            if (mergesWith(vampire, c)) {
                merge(vampire, c);
                rng.shuffle(player(seat).zone(Zone.CRYPT));
                return;
            }
        }
        log(seatName(seat) + " finds no other version of " + name(vampire) + " in the crypt");
        rng.shuffle(player(seat).zone(Zone.CRYPT));
    }

    public String name(int iid) {
        return program(iid).name();
    }

    public String seatName(int seat) {
        return players.get(seat).name;
    }

    /** Whose area the card is in (for a card on a minion, its host's). */
    int areaSeat(CardInstance c) {
        return c.zone == Zone.ON_CARD || c.zone == Zone.STORED ? areaSeat(card(c.host)) : c.zoneSeat;
    }

    /**
     * Derived on read (docs/design.md, Ownership vs control). No control-changing effects exist yet, so it is whose
     * area the card is in.
     */
    public int controller(int iid) {
        CardInstance c = card(iid);
        // a master card in play is controlled by the Methuselah who played it, even on another's card (Rulebook p. 9)
        // and a card that says "you still control this card" (Puppet Master [DOM], tag still_controlled)
        // "controlled by the controller of the vampire who used it" (Shackles of Enkidu, RTR 19960708, tag
        // controlled_by_user): the vampire the card marked as it was used, while it is in play
        if (c.zone == Zone.ON_CARD && c.marked >= 0 && c.marked != iid && inPlay(card(c.marked).zone)
                && registry.find(c.cardId).map(p -> p.tags().contains("controlled_by_user")).orElse(false)) {
            return controller(c.marked);
        }
        // a trophy on a vampire is controlled by that vampire's controller (Rulebook p. 9)
        if (c.zone == Zone.ON_CARD && c.host >= 0 && registry.find(c.cardId).map(p -> p.tags().contains("trophy")).orElse(false)) {
            return controller(c.host);
        }
        if (c.zone == Zone.ON_CARD && registry.find(c.cardId).map(p -> CardRegistry.is(p, CardType.MASTER)
                || p.tags().contains("still_controlled")).orElse(false)) {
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

    /** The seat i places clockwise of the seat (negative: counter-clockwise), by the seating order, ousted ones included. */
    public int around(int seat, int i) {
        int n = players.size();
        if (seating == null) {
            return Math.floorMod(seat + i, n);
        }
        return seating.get(Math.floorMod(seating.indexOf(seat) + i, n));
    }

    /** The seats in seating order, clockwise. */
    public List<Integer> seating() {
        if (seating != null) {
            return seating;
        }
        List<Integer> out = new ArrayList<>();
        for (int s = 0; s < players.size(); s++) {
            out.add(s);
        }
        return out;
    }

    /** The next Methuselah still in the game to the left; -1 if none. */
    public int prey(int seat) {
        int n = players.size();
        for (int i = 1; i < n; i++) {
            int s = around(seat, i);
            if (!players.get(s).ousted) {
                return s;
            }
        }
        return -1;
    }

    public int predator(int seat) {
        int n = players.size();
        for (int i = 1; i < n; i++) {
            int s = around(seat, -i);
            if (!players.get(s).ousted) {
                return s;
            }
        }
        return -1;
    }

    /** A vampire treated as a mortal ally for the current action (The Grandest Trick, ENGINE-CONV-010). */
    boolean asAlly(int iid) {
        int a = card(iid).asAllyAction;
        return a >= 0 && action != null && action.id == a;
    }

    boolean isVampire(int iid) {
        if (asAlly(iid)) {
            return false;
        }
        return card(iid).minted != null || CardRegistry.is(program(iid), CardType.VAMPIRE);
    }

    /** The vampire's clans: printed, or the one a card that became a vampire was given (ENGINE-CONV-013). */
    List<String> clans(int iid) {
        if (card(iid).placeholder && card(iid).mintedAlly != null) {
            return List.of(); // a crypt card standing for a textless ally has no clan or creed (LSJ 20100211)
        }
        CardInstance.Minted m = card(iid).minted;
        if (m != null) {
            return m.clan() == null ? List.of() : List.of(m.clan());
        }
        // "considered the same clan and sect as this acting vampire" (Derange), set as it was played (LSJ 20070707)
        String clan = imprinted(iid, true);
        if (clan != null) {
            return List.of(clan);
        }
        return program(iid).traits().clans();
    }

    /**
     * The clan (or sect) a card on the vampire gives it (Derange's clan and sect, Clan Impersonation's clan, Writ of
     * Acceptance's sect): the latest such card wins (LSJ 20021209), or null.
     */
    private String imprinted(int iid, boolean clan) {
        // a vampire's own clan changed (Qadir ul-Ghani: "change his clan to any other clan"; Theron's derangement), under
        // any card on it
        String out = clan ? card(iid).imprintClan : card(iid).imprintSect;
        for (int on : card(iid).attached) {
            CardInstance c = card(on);
            String v = clan ? c.imprintClan : c.imprintSect;
            if (v != null) {
                out = v;
            }
        }
        return out;
    }

    /**
     * Master: Discipline cards on a vampire, each "+1 level of X and +1 capacity": its {@code master_discipline} static,
     * with the Discipline it gives.
     */
    List<Statics.Effect> masterDisciplines(int iid) {
        List<Statics.Effect> out = new ArrayList<>();
        for (Statics.Effect e : Statics.of(this, "master_discipline")) {
            if (e.minion() == iid) {
                out.add(e);
            }
        }
        return out;
    }

    /** A Master: Discipline card: one whose statics give {@code master_discipline}. */
    /** The Discipline a Master: Discipline card gives (its master_discipline static), at the basic level. */
    static DisciplineLevel masterDisciplineOf(Ir.CardProgram p) {
        for (Ir.ModeProgram m : p.modes()) {
            for (Ir.StaticEffect st : m.statics()) {
                DisciplineLevel d = masterDisciplineIn(st.body());
                if (d != null) {
                    return new DisciplineLevel(d.discipline(), false);
                }
            }
        }
        return null;
    }

    private static DisciplineLevel masterDisciplineIn(Ir.Effect e) {
        return switch (e) {
            case Ir.Invoke i when i.primitive().name().equals("master_discipline") && i.args().size() > 1
                    && i.args().get(1) instanceof Ir.Const c -> switch (c.value()) {
                        case DisciplineLevel d -> d;
                        case List<?> l when !l.isEmpty() && l.getFirst() instanceof DisciplineLevel d -> d;
                        default -> null;
                    };
            case Ir.Seq s -> s.steps().stream().map(Game::masterDisciplineIn).filter(java.util.Objects::nonNull).findFirst().orElse(null);
            case Ir.Together t -> t.parts().stream().map(Game::masterDisciplineIn).filter(java.util.Objects::nonNull).findFirst().orElse(null);
            case null, default -> null;
        };
    }

    static boolean isMasterDiscipline(Ir.CardProgram p) {
        // a Master: Discipline card that gives no fixed Discipline (Agent of Power: "Master: Discipline. Trifle.")
        if (p.traits().text() != null && p.traits().text().startsWith("Master: Discipline")) {
            return true;
        }
        for (Ir.ModeProgram m : p.modes()) {
            for (Ir.StaticEffect st : m.statics()) {
                if (invokes(st.body(), "master_discipline")) {
                    return true;
                }
            }
        }
        return false;
    }

    private static boolean invokes(Ir.Effect e, String primitive) {
        return switch (e) {
            case Ir.Seq s -> s.steps().stream().anyMatch(x -> invokes(x, primitive));
            case Ir.Together t -> t.parts().stream().anyMatch(x -> invokes(x, primitive));
            case Ir.If i -> invokes(i.then(), primitive) || (i.otherwise() != null && invokes(i.otherwise(), primitive));
            case Ir.Invoke inv -> inv.primitive().name().equals(primitive);
            case null, default -> false;
        };
    }

    boolean isAlly(int iid) {
        // an imbued "counts as a mortal ally, not a vampire" (the VEKN imbued appendix)
        return asAlly(iid) || card(iid).mintedAlly != null || CardRegistry.is(program(iid), CardType.ALLY) || isImbued(iid);
    }

    /** An imbued crypt card (Nights of Reckoning's hunters): a mortal ally with life, creeds and virtues. */
    boolean isImbued(int iid) {
        // an imbued brought back as a zombie ally (Pressing Flesh) is no imbued any more (LSJ 20100211)
        return card(iid).mintedAlly == null && CardRegistry.is(program(iid), CardType.IMBUED);
    }

    /**
     * An ally at 0 life is burned (Rulebook p. 11), but an imbued goes to the incapacitated region instead, keeping its
     * cards (the VEKN imbued appendix): every "no life left" path comes here. "Burn" effects still burn an imbued.
     */
    void burnAtNoLife(int iid) {
        if (isImbued(iid) && card(iid).zone == Zone.READY) {
            incapacitate(iid);
        } else {
            log(name(iid) + " is burned");
            burn(iid);
        }
    }

    /** The conviction cards on an imbued (the VEKN imbued appendix): the conviction it can burn for costs. */
    int conviction(int iid) {
        int n = 0;
        for (int on : card(iid).attached) {
            if (CardRegistry.is(program(on), CardType.CONVICTION)) {
                n++;
            }
        }
        return n;
    }

    /** Burns n of the imbued's conviction cards (to its owner's ash heap), as many as it has. */
    void burnConviction(int iid, int n) {
        int burned = 0;
        // the ones named as the action was announced first (Travis, RTR 20111202)
        List<Integer> order = new ArrayList<>(card(iid).attached);
        if (action != null && !action.convictionNamed.isEmpty()) {
            order.removeAll(action.convictionNamed);
            order.addAll(0, action.convictionNamed.stream().filter(card(iid).attached::contains).toList());
        }
        for (int on : order) {
            if (burned < n && CardRegistry.is(program(on), CardType.CONVICTION)) {
                burn(on);
                burned++;
            }
        }
        if (burned > 0) {
            log(name(iid) + " burns " + burned + " conviction, " + conviction(iid) + " left");
        }
    }

    /** A conviction card goes on an imbued; "any conviction gained beyond five is burned instead" (the appendix). */
    void addConviction(int card, int iid) {
        if (conviction(iid) >= 5) {
            log(name(card) + " is burned: " + name(iid) + " has 5 conviction already");
            burn(card);
            return;
        }
        putOn(card, iid);
        log(name(iid) + " gains a conviction (" + name(card) + "), now " + conviction(iid));
    }

    void incapacitate(int iid) {
        CardInstance c = card(iid);
        c.counters = 0;
        c.locked = false;
        log(name(iid) + " is incapacitated");
        move(iid, Zone.INCAPACITATED, c.zoneSeat);
    }

    boolean isMinion(int iid) {
        return isVampire(iid) || isAlly(iid);
    }

    /**
     * Capacity: printed, capped by a capacity cap in play (Wormwood: "including effects that have changed it",
     * LSJ 20051205; minimum 1). Only vampires in play and in an uncontrolled region are capped.
     */
    int capacity(int iid) {
        CardInstance self = card(iid);
        if (self.lastCapacity >= 0 && (self.zone == Zone.ASH_HEAP || self.zone == Zone.REMOVED)) {
            return self.lastCapacity;
        }
        CardInstance.Minted minted = card(iid).minted;
        if (minted != null && minted.capacity() == 0 && self.zone == Zone.UNCONTROLLED) {
            return 1; // The Becoming in the uncontrolled region is a 1-capacity vampire (LSJ 20090625)
        }
        Integer c = minted != null ? Integer.valueOf(minted.capacity()) : program(iid).traits().capacity();
        // "Discipline cards do not affect his capacity" (Seterpenre)
        int cap = (c == null ? 0 : c) + (isVampire(iid) && Statics.of(this, "discipline_cards_no_capacity").stream()
                .noneMatch(e -> e.minion() == iid) ? masterDisciplines(iid).size() : 0);
        int base = cap;
        if (isVampire(iid)) {
            List<Statics.Effect> all = Statics.all(this);
            for (Statics.Effect e : all) {
                // a capacity from a title card only while its bearer holds that title (G00038, TOM 19960210)
                if (e.primitive().equals("capacity") && e.minion() == iid
                        && (e.source() < 0 || !program(e.source()).tags().contains("title") || holdsTitleFrom(all, iid, e.source()))) {
                    cap += e.amount();
                }
            }
            for (Statics.Effect e : all) {
                if (e.primitive().equals("capacity_cap")) {
                    cap = Math.min(cap, Math.max(1, e.amount()));
                }
            }
            // "reduce his or her capacity by 1 (capacity cannot be reduced below 1)" (Elixir of Distillation)
            int reduced = self.kinds.getOrDefault("capacity_reduction", 0);
            if (reduced > 0) {
                cap = Math.max(Math.min(cap, 1), cap - reduced);
            }
            if (base >= 1 && cap < 1) {
                cap = 1; // "a vampire's capacity can never be reduced below one" (RTR 19990712: Dual Form [PRO])
            }
        }
        return cap;
    }

    /** The sect: one set by an effect, else printed, then global rewrites (Fall of the Camarilla). */
    /** The path the vampire follows: one it took, else the one printed on it; null for none. */
    String path(int iid) {
        CardInstance c = card(iid);
        if (c.path != null) {
            return c.path;
        }
        return c.minted != null || !isVampire(iid) ? null : program(iid).traits().path();
    }

    /**
     * Whether the vampire follows the path and receives its benefits: only a Sabbat vampire does (VEKN rulebook 1.1,
     * 6 Vampire Sects: "A vampire must be Sabbat to receive the benefits of the above Paths").
     */
    boolean follows(int iid, String path) {
        return path.equals(path(iid)) && "Sabbat".equals(sect(iid));
    }

    String sect(int iid) {
        CardInstance c = card(iid);
        String s = c.sect != null ? c.sect : java.util.Objects.requireNonNullElse(program(iid).traits().sect(), "");
        // "[MERGED] Independent" (Tariq, Petaniqua): the merged vampire's sect, until an effect sets another
        if (c.sect == null && c.merged >= 0) {
            for (Statics.Effect e : Statics.of(this, "merged_sect")) {
                if (e.minion() == iid) {
                    s = e.cardName();
                }
            }
        }
        String imprintedSect = imprinted(iid, false);
        if (imprintedSect != null) {
            s = imprintedSect;
        }
        // "any Assamite with any allegiance counters is considered Camarilla" (Tegyrius), over an underlying sect changed
        // since (ANK 20180626-2)
        for (Statics.Effect e : Statics.of(this, "counter_sect")) {
            String kind = e.cardName();
            if (c.kinds.entrySet().stream().anyMatch(k -> (k.getKey().equals(kind) || k.getKey().startsWith(kind + "@")) && k.getValue() > 0)
                    && clans(iid).contains(e.by())) {
                s = e.except();
            }
        }
        List<Statics.Effect> all = Statics.all(this);
        // "Gehenna events do not affect her" (Karen Suadela keeps her title under Fall of the Camarilla, LSJ 20081120-2)
        boolean noGehenna = all.stream().anyMatch(e -> e.primitive().equals("immune_to_gehenna") && e.minion() == iid);
        for (Statics.Effect e : all) {
            if (e.primitive().equals("sect_rewrite") && e.cardName().equals(s)
                    && !(noGehenna && e.source() >= 0 && program(e.source()).tags().contains("gehenna"))) {
                s = e.except();
            }
        }
        return s;
    }

    /** The Methuselah controls another card in play with the same name. */
    boolean controlsCopy(int seat, int iid) {
        for (int other : Abilities.inPlay(this)) {
            if (other != iid && controller(other) == seat && name(other).equals(name(iid))) {
                return true;
            }
        }
        for (int other : players.get(seat).zone(Zone.CONTESTED)) { // a contested copy is still yours (p. 17)
            if (other != iid && name(other).equals(name(iid))) {
                return true;
            }
        }
        return false;
    }

    /**
     * An infernal minion (Rulebook p. 41): its card's tag, unless an effect says it is not ({@code not_infernal}).
     */
    /**
     * Black Hand (Rulebook p. 41, a trait): printed (the tag black_hand), kept whatever its sect (G00012); given by a card
     * (Blooding, Cadet) only while the vampire is Sabbat (LSJ 20070322).
     */
    /**
     * The vampire receives the unique Independent title of Liaison (Rise of the Nephtali), losing the title it had (p. 39);
     * "if this title would be contested with a younger vampire, the younger vampire immediately yields instead".
     */
    void makeLiaison(int v) {
        if (!isVampire(v) || !inPlay(card(v).zone)) {
            return;
        }
        for (CardInstance o : cards) {
            if (o.iid == v || !o.liaison || !inPlay(o.zone) || !isVampire(o.iid)) {
                continue;
            }
            if (capacity(v) < capacity(o.iid)) {
                log(name(v) + " is younger than the liaison " + name(o.iid) + " and yields the title at once");
                return;
            }
            if (capacity(o.iid) < capacity(v)) {
                o.liaison = false;
                log(name(o.iid) + " is younger and yields the title of liaison at once");
            }
        }
        if (title(v) != null) {
            yieldTitle(v);
        }
        card(v).liaison = true;
        log(name(v) + " becomes a liaison");
        raise("becomes_liaison", -1, v, Map.of("vampire", new Eval.CardRef(v)));
    }

    /** The card gives that title if its referendum passes (a Praxis Seizure, a prince: Jezebelle). */
    boolean declaresTitle(int card, String title) {
        for (Ir.ModeProgram md : program(card).modes()) {
            for (Ir.StaticEffect st : md.statics()) {
                for (Ir.Invoke inv : Prims.invokes(st.body(), "title")) {
                    if (inv.args().size() > 1 && inv.args().get(1) instanceof Ir.Const k && title.equals(String.valueOf(k.value()))) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    boolean blackHand(int iid) {
        if (!isMinion(iid)) {
            return false;
        }
        return program(iid).tags().contains("black_hand") || "Sabbat".equals(sect(iid)) && Statics.has(this, "gains_black_hand", iid);
    }

    /**
     * A Red List minion (Rulebook p. 41): printed (the tag red_list) or made so by a card (Red List, Trumped-Up Charges),
     * unless a card says it no longer is (Priority Shift).
     */
    boolean redList(int iid) {
        return isMinion(iid) && (program(iid).tags().contains("red_list") || Statics.has(this, "becomes_red_list", iid))
                && !Statics.has(this, "not_red_list", iid);
    }

    /** The seat marked the Red List minion this turn (Rulebook p. 41). */
    boolean redMarked(int seat, int iid) {
        return redMarks.contains(seat + ":" + iid + ":" + turnNumber);
    }

    void markRedList(int seat, int iid) {
        java.util.Set<String> s = new java.util.HashSet<>(redMarks);
        s.removeIf(x -> !x.endsWith(":" + turnNumber));
        s.add(seat + ":" + iid + ":" + turnNumber);
        redMarks = java.util.Set.copyOf(s);
        log(seatName(seat) + " marks " + name(iid) + " (Red List)");
    }

    /** A Seraph (a Black Hand trait): printed (the tag seraph) or given by a card (Seraph). */
    boolean seraph(int iid) {
        return isMinion(iid) && (program(iid).tags().contains("seraph") || Statics.has(this, "gains_seraph", iid));
    }

    boolean infernal(int iid) {
        // "the minion becomes infernal" (Barbaro Lucchese's taint counters)
        return isMinion(iid) && (program(iid).tags().contains("infernal") || Statics.has(this, "gains_infernal", iid))
                && !Statics.has(this, "not_infernal", iid);
    }

    /** Unique: crypt cards (unless "Non-unique"), library cards tagged unique (Rulebook p. 17). */
    boolean unique(int iid) {
        Ir.CardProgram p = program(iid);
        if (card(iid).minted != null) {
            return card(iid).minted.unique();
        }
        if (card(iid).mintedAlly != null) {
            return card(iid).mintedAlly.unique();
        }
        if (p.traits().crypt()) {
            // "Non-unique", "Hermanas are not unique" (Hermana Hambrienta), "Tupdogs are not unique"
            return !p.traits().text().contains("Non-unique") && !p.traits().text().contains("are not unique");
        }
        return p.tags().contains("unique");
    }

    /** Hand size: 7 plus modifiers of cards in play (Rulebook p. 16). */
    int handSize(int seat) {
        int n = 7;
        for (Statics.Effect e : Statics.all(this)) {
            if (e.primitive().equals("hand_size") && e.target() >= 0 && (combat == null || combat.round <= e.target())) {
                continue; // "if another round of combat starts" (Relentless Pursuit [POT]): not yet
            }
            if (e.primitive().equals("hand_size") && e.player() == seat || e.primitive().equals("every_hand_size")) {
                n += e.amount();
            }
            // "+X hand size, where X is the number of ready vampires with capacity above 7 he or she controls" (Servius)
            if (e.primitive().equals("hand_size_by_capacity")) {
                n += (int) player(seat).zone(Zone.READY).stream().filter(v -> isVampire(v) && capacity(v) > e.amount()).count();
            }
        }
        return Math.max(0, n);
    }

    /**
     * Cards the Methuselah is owed but not yet drawn: delayed replacements (Rulebook p. 16: "cards that are replaced
     * later reduce your hand size").
     */
    int owed(int seat) {
        int n = 0;
        for (Delayed d : delayed) {
            if (d.seat() == seat) {
                n++;
            }
        }
        for (Delayed d : released) {
            if (d.seat() == seat) {
                n++;
            }
        }
        for (Task t : stack) {
            // a replacement to draw, or a card played from hand that is replaced once its "as played" window (and, for
            // a card that isn't an action card, its cost) is over (G00058): the hand rule must not draw for it too
            if (t instanceof ReplaceTask r && r.owes(seat) || t instanceof ActionTask a && a.replacementOwed(seat)
                    || t instanceof PlayTask p && p.replacementOwed(seat) || t instanceof CombatTask c && c.replacementOwed(this, seat)) {
                n++;
            }
        }
        return n;
    }

    /** Gehenna events in play (the events' requirements, Wormwood's counters). */
    int gehennaEvents() {
        int n = 0;
        for (PlayerState p : players) {
            for (int iid : p.zone(Zone.IN_PLAY)) {
                if (program(iid).tags().contains("gehenna")) {
                    n++;
                }
            }
        }
        return n;
    }

    /** How many cards the hand should hold now (p. 16): the hand size, less the replacements still owed. */
    int handWanted(int seat) {
        return handSize(seat) - owed(seat);
    }

    /** Has the discipline at that level ([aus]: any level, [AUS]: superior). */
    boolean has(int iid, DisciplineLevel level) {
        if (!isMinion(iid) || asAlly(iid)) {
            return false; // treated as an ally: no Disciplines of its own (ENGINE-CONV-010); "as if" grants still apply
        }
        if (card(iid).placeholder && card(iid).mintedAlly != null) {
            return false; // a crypt card standing for a textless ally: no Disciplines or virtues of its own (LSJ 20100211)
        }
        // "each Follower of Set is considered to have a level of Thaumaturgy equal to their level of Serpentis" (Treaty of
        // Laibach): the level is set, lower too (LSJ 20080205), read from the layer below every link (ENGINE-CONV-004)
        if (!linking) {
            for (Statics.Effect e : Statics.of(this, "linked_discipline")) {
                if (e.value() instanceof List<?> l && l.get(1) instanceof DisciplineLevel to && to.discipline() == level.discipline()
                        && l.get(0) instanceof DisciplineLevel from && clans(iid).contains(e.cardName())) {
                    linking = true;
                    try {
                        int lv = has(iid, new DisciplineLevel(from.discipline(), true)) ? 2
                                : has(iid, new DisciplineLevel(from.discipline(), false)) ? 1 : 0;
                        return lv >= (level.superior() ? 2 : 1);
                    } finally {
                        linking = false;
                    }
                }
            }
        }
        // printed levels (none for a card that became a vampire), then +1 level for each Master: Discipline card on it
        int levels = 0;
        // an ally's card lists what recruiting it requires, not Disciplines of its own (Infernal Servitor's [dai])
        List<List<DisciplineLevel>> groups = card(iid).minted != null || !program(iid).traits().crypt() ? List.of()
                : program(iid).traits().disciplines();
        if (!groups.isEmpty()) {
            for (DisciplineLevel d : groups.getFirst()) {
                if (d.discipline() == level.discipline()) {
                    levels = d.superior() ? 2 : 1;
                }
            }
        }
        // Disciplines copied from another vampire as it became one (Dual Form [PRO], read once: LSJ 20071005-1)
        levels = Math.max(levels, card(iid).copiedDisciplines.getOrDefault(level.discipline().name(), 0));
        // a Master: Discipline card standing for a vampire (Shock Troops): the basic level of its Discipline
        CardInstance.Minted mint = card(iid).minted;
        if (mint != null && mint.discipline() != null && mint.discipline().discipline() == level.discipline()) {
            levels = 1;
        }
        // +1 level until the controller's next master phase (Camarilla Vitae Slave), which stays if the retainer goes
        // (LSJ 19970224)
        for (CardInstance.Raised r : card(iid).raised) {
            if (r.discipline() == level.discipline()
                    && (r.byUnlocks() ? player(controller(iid)).unlocks : player(controller(iid)).masters) < r.until()) {
                levels++;
            }
        }
        // the Disciplines chosen for the card, at the superior level (Call the Great Beast)
        for (Statics.Effect e : Statics.of(this, "chosen_disciplines_superior")) {
            if (e.minion() == iid && e.target() >= 0 && card(e.target()).chosenDisciplines.contains(level.discipline().name())) {
                levels = 2;
            }
        }
        // "this vampire gains 1 level of the chosen Discipline" (Spontaneous Power)
        for (Statics.Effect e : Statics.of(this, "chosen_discipline_level")) {
            if (e.minion() == iid && e.value() instanceof Integer card && card(card).chosenDisciplines.contains(level.discipline().name())) {
                levels++;
            }
        }
        // "Giovanni get superior Necromancy" (Khazar's Diary)
        for (Statics.Effect e : Statics.of(this, "clan_discipline")) {
            if (e.value() instanceof DisciplineLevel d && d.discipline() == level.discipline() && clans(iid).contains(e.cardName())) {
                levels = Math.max(levels, d.superior() ? 2 : 1);
            }
        }
        // a Discipline a card in play gives (Hand of Conrad: superior Potence)
        for (Statics.Effect e : Statics.of(this, "discipline")) {
            if (e.minion() == iid && e.value() instanceof DisciplineLevel d && d.discipline() == level.discipline()) {
                levels = Math.max(levels, d.superior() ? 2 : 1);
            }
        }
        // "+1 level of Potence" from a card that is no Master: Discipline card (Proxy Kissed)
        for (Statics.Effect e : Statics.of(this, "discipline_level")) {
            if (e.minion() == iid && e.value() instanceof DisciplineLevel d && d.discipline() == level.discipline()) {
                levels++;
            }
        }
        if (isVampire(iid)) {
            // "each Master: Discipline card placed on him gives him the superior level of that Discipline" (Ian Forestal)
            boolean superior = Statics.has(this, "master_discipline_superior", iid);
            for (Statics.Effect e : masterDisciplines(iid)) {
                if (e.value() instanceof DisciplineLevel d && d.discipline() == level.discipline()) {
                    levels = superior ? Math.max(levels + 1, 2) : levels + 1;
                }
            }
        }
        return levels >= (level.superior() ? 2 : 1);
    }

    /** Strength: 1 for a vampire; an ally's from its traits (Rulebook glossary p. 44: the damage of a hand strike). */
    int strength(int iid) {
        CardInstance.MintedAlly ally = card(iid).mintedAlly;
        Integer s = ally != null ? Integer.valueOf(ally.strength()) : program(iid).traits().strength();
        if (s == null) {
            s = printed(iid, 1);
        }
        // "gets a strength of 2": sets the base strength, lower too, and +X strength adds to it (Torn Signpost,
        // PIB 20130303, LSJ 20100813); the latest one wins
        for (Statics.Effect e : Statics.of(this, "set_strength")) {
            if (e.minion() == iid) {
                s = e.amount();
            }
        }
        return (s == null ? 1 : s) + Statics.minionTotal(this, "strength", iid);
    }

    /** An ally's or retainer's "N strength, M bleed" as its text prints it, when its script has no such trait. */
    private static final java.util.regex.Pattern PRINTED = java.util.regex.Pattern.compile(
            "(\\d+) strength, (-?\\d+) bleed");

    /** Group 1 (strength) or 2 (bleed) of {@link #PRINTED} in a non-vampire minion's text, else null. */
    Integer printed(int iid, int group) {
        if (isVampire(iid)) {
            return null;
        }
        var m = PRINTED.matcher(program(iid).traits().text());
        return m.find() ? Integer.valueOf(m.group(group)) : null;
    }

    /**
     * The minions that may play reactions and attempt to block now: ready and unlocked (Rulebook pp. 12, 25), or locked
     * but woken this action (glossary p. 44).
     */
    List<Integer> mayReact(int seat) {
        List<Integer> out = new ArrayList<>();
        for (int iid : players.get(seat).zone(Zone.READY)) {
            if (isMinion(iid) && (!card(iid).locked || action != null && action.woken.contains(iid))
                    && !Statics.has(this, "cannot_play_reactions", iid)
                    // "while the first chosen vampire is acting, the other cannot block or play reaction cards" (Blind Spot)
                    && !(action != null && Statics.of(this, "cannot_react_to").stream()
                            .anyMatch(e -> e.minion() == iid && e.target() == action.acting()))) {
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
            if (m.stat() == stat && m.minion() == minion && m.applies(this)) {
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
                && (List.of("hunt", "equip", "political", "leave_torpor", "recruit", "employ", "redlist", "anarch").contains(action.kind)
                || List.of("rescue", "diablerise").contains(action.kind) && !action.directed())
                // an action card says its own stealth ("+3 stealth equip action": Anonymous Freight, Magic of the Smith)
                && !(action.card >= 0 && !action.fromAbility && CardRegistry.is(program(action.card), CardType.ACTION)) ? 1 : 0;
        if (action != null && action.acting == minion && card(minion).nextStealthOn == action.id
                && card(minion).nextStealthTurn == turnNumber) {
            base += card(minion).nextStealth;
        }
        if (action != null && action.acting == minion && action.veiled) {
            base += 1;
        }
        // "all of your vampires' actions are at +1 stealth this turn" (Psychic Veil)
        if (action != null && action.acting == minion) {
            for (Statics.Effect e : Statics.of(this, "actions_stealth")) {
                if (e.player() == controller(minion) && (e.by() == null || isVampire(minion))) {
                    base += e.amount();
                }
            }
        }
        // "+1 stealth when bleeding the Methuselah with that link counter" (Hexaped)
        if (action != null && action.acting == minion && action.kind.equals("bleed")) {
            for (Statics.Effect e : Statics.of(this, "bleed_bonus_vs")) {
                if (e.minion() == minion && e.player() == action.target) {
                    base += e.target();
                }
            }
        }
        // "hunt actions are at +1 stealth" (Sunset Strip, Hollywood); "the action to equip with this card" (Unlicensed Taxicab)
        if (action != null && action.acting == minion && action.kind.equals("hunt")) {
            for (Statics.Effect e : Statics.of(this, "hunt_stealth")) {
                base += e.amount();
            }
        }
        if (action != null && action.acting == minion && action.kind.equals("equip")) {
            for (Statics.Effect e : Statics.of(this, "equip_stealth")) {
                // equipping it from another minion of yours too (the victim of that action: LSJ 20060222)
                if (action.aims().stream().anyMatch(x -> x.card() == e.minion()) || action.card == e.minion()
                        || action.victim == e.minion()) {
                    base += e.amount();
                }
            }
        }
        // "Minions get -1 stealth on directed actions" (National Guard Support)
        if (action != null && action.acting == minion && action.directed()) {
            for (Statics.Effect e : Statics.of(this, "directed_stealth")) {
                base += e.amount();
            }
        }
        return base + sum(Modifier.Stat.STEALTH, minion) + Statics.sum(this, Modifier.Stat.STEALTH, minion);
    }

    int intercept(int minion) {
        int asVampire = 0;
        if (!isMinion(minion)) {
            // "considered a 9-capacity infernal vampire with +2 intercept during that attempt" (Unleash Hell's Fury)
            for (Statics.Effect e : Statics.of(this, "blocks_as_vampire")) {
                if (e.minion() == minion) {
                    asVampire += e.target();
                }
            }
        }
        // "Giovanni get +1 intercept against him" (Paolo Sardenzo)
        for (Statics.Effect e : Statics.of(this, "clan_intercept")) {
            if (action != null && action.acting == e.minion() && isVampire(minion) && clans(minion).contains(e.cardName())) {
                asVampire += e.amount();
            }
        }
        // "Camarilla vampires get -1 intercept" while the employer is bleeding (Priestess of Sekhmet)
        for (Statics.Effect e : Statics.of(this, "sect_intercept")) {
            if (isVampire(minion) && e.cardName().equals(sect(minion))) {
                asVampire += e.amount();
            }
        }
        return asVampire + sum(Modifier.Stat.INTERCEPT, minion) + Statics.sum(this, Modifier.Stat.INTERCEPT, minion);
    }

    /** A card in play that blocks as a vampire (Unleash Hell's Fury): its capacity, else -1. */
    int blocksAsVampire(int card) {
        for (Statics.Effect e : Statics.of(this, "blocks_as_vampire")) {
            if (e.minion() == card) {
                return e.amount();
            }
        }
        return -1;
    }

    /** A title a vampire claims: the title, its city (a prince's or baron's), and the title card (-1: printed). */
    record Held(String title, String city, int source) {
    }

    /**
     * The title the vampire claims: one gained from a title card replaces the printed one, and a later one an earlier one
     * ("a vampire cannot have more than one title", Rulebook p. 39); null if none.
     */
    Held held(List<Statics.Effect> all, int minion) {
        Held h = null;
        // "Lena cannot receive any title": a title card gives her nothing
        boolean noTitle = all.stream().anyMatch(e -> e.primitive().equals("cannot_gain_title") && e.minion() == minion
                && e.amount() == 0);
        // "this vampire cannot gain a non-Anarch title" (Persona Non Grata): a baron's title still comes
        boolean anarchOnly = all.stream().anyMatch(e -> e.primitive().equals("cannot_gain_title") && e.minion() == minion
                && e.amount() == 1);
        for (Statics.Effect e : all) {
            if (!noTitle && e.primitive().equals("title") && e.minion() == minion
                    && !(anarchOnly && e.source() != minion && !"baron".equalsIgnoreCase(e.cardName()))) {
                h = new Held(e.cardName(), e.by(), e.source());
            }
        }
        if (h == null && card(minion).liaison) {
            h = new Held("liaison", null, -1); // Rise of the Nephtali
        }
        if (h == null && program(minion).traits().title() != null && !card(minion).printedTitleLost) {
            h = new Held(program(minion).traits().title(), program(minion).traits().city(), -1);
        }
        return h;
    }

    /**
     * What makes a title unique (p. 18, p. 39): a prince's or baron's city (any title to the same city contests it), a
     * clan's justicar and Inner Circle titles; null for a title that is not unique (primogen).
     */
    String uniqueKey(Held h, int minion) {
        if (h.city() != null) {
            return "city:" + h.city();
        }
        return switch (h.title()) {
            case "justicar", "inner_circle" -> h.title() + ":" + String.join("/", titleClans(h, minion));
            case "regent" -> "regent"; // "the title of regent is unique" (p. 40)
            case "liaison" -> "liaison"; // "the unique Independent title of Liaison"
            case "imperator" -> "imperator"; // "the unique Camarilla title of Imperator"
            case "guiding_wisdom" -> "guiding_wisdom"; // Saulot's Guiding Wisdom: "a unique Independent title"
            default -> null;
        };
    }

    /** Another vampire in play claims the same unique title: both are treated as having no title (p. 18). */
    boolean titleContested(List<Statics.Effect> all, int minion, Held h) {
        String key = uniqueKey(h, minion);
        if (key == null) {
            return false;
        }
        return key.equals(card(minion).titleWaits) || !rivals(all, minion, key).isEmpty();
    }

    /** The other vampires in play (ready or in torpor) claiming the unique title {@code key}. */
    List<Integer> rivals(List<Statics.Effect> all, int minion, String key) {
        List<Integer> out = new ArrayList<>();
        for (PlayerState p : players) {
            for (Zone z : List.of(Zone.READY, Zone.TORPOR)) {
                for (int v : p.zone(z)) {
                    if (v != minion && isVampire(v) && !card(v).noContest && !card(minion).noContest) {
                        Held o = held(all, v);
                        if (o != null && key.equals(uniqueKey(o, v))) {
                            out.add(v);
                        }
                    }
                }
            }
        }
        return out;
    }

    /**
     * The vampire yields its title (Rulebook p. 18): a title card is burned (glossary, "Title"), a printed title is lost
     * for the rest of the game. A rival left alone by the yield acquires the title in its controller's next unlock phase.
     */
    void yieldTitle(int minion) {
        List<Statics.Effect> all = Statics.all(this);
        Held h = held(all, minion);
        if (h == null) {
            return;
        }
        String key = uniqueKey(h, minion);
        List<Integer> rivals = key == null ? List.of() : rivals(all, minion, key);
        log(name(minion) + " yields the title");
        if (h.source() >= 0) {
            burn(h.source());
        } else {
            card(minion).printedTitleLost = true;
        }
        for (int r : rivals) {
            card(r).titleWaits = key;
        }
    }

    /**
     * The cost reduction the Methuselah could use on the card now, in its paying_cost window (The Shard: 2 if it is
     * unlocked and they have the Edge): what lets them play a card they could not otherwise afford (LSJ 20090705).
     */
    int reductionFor(int seat, int card, int minion) {
        int was = paying;
        int wasMinion = payingMinion;
        payingMinion = minion;
        int wasReduction = costReduction;
        paying = card;
        costReduction = 0;
        try {
            int r = 0;
            for (Abilities.Use u : Abilities.legal(this, seat, Abilities.Window.PAYING)) {
                r += Abilities.reductionOf(this, u);
            }
            return r;
        } finally {
            paying = was;
            payingMinion = wasMinion;
            costReduction = wasReduction;
        }
    }

    /** A reduction a card in play gives must be chosen as the action is announced (tag {@code announced_cost}). */
    boolean announcedReduction(int seat, int card, int minion) {
        int was = paying;
        int wasMinion = payingMinion;
        int wasReduction = costReduction;
        paying = card;
        payingMinion = minion;
        try {
            for (Abilities.Use u : Abilities.legal(this, seat, Abilities.Window.PAYING)) {
                if (program(u.card()).tags().contains("announced_cost") && Abilities.reductionOf(this, u) > 0) {
                    return true;
                }
            }
            return false;
        } finally {
            paying = was;
            payingMinion = wasMinion;
            costReduction = wasReduction;
        }
    }

    /** A cost of blood (paid by the minion, -1 for none) and pool the Methuselah can pay, with a reduction if need be. */
    boolean canPay(int seat, int card, int minion, int blood, int pool) {
        int shortBlood = Math.max(0, blood - (minion >= 0 ? card(minion).counters : 0));
        int shortPool = Math.max(0, pool - player(seat).pool);
        if (shortBlood + shortPool == 0) {
            return true;
        }
        // a reduction comes off one kind (The Shard: "2 pool or blood")
        return (shortBlood == 0 || shortPool == 0) && reductionFor(seat, card, minion) >= shortBlood + shortPool;
    }

    /** The vampire the title card is on holds the title the card gives: not contested, not replaced. */
    boolean holdsTitleFrom(int card) {
        return holdsTitleFrom(Statics.all(this), card(card).host, card);
    }

    /** The vampire holds the title the card gives it: claimed, not replaced by a later one, not contested. */
    /** Reading a Discipline below the links of Treaty of Laibach (ENGINE-CONV-004); never copied. */
    private boolean linking;

    private boolean holdsTitleFrom(List<Statics.Effect> all, int minion, int card) {
        Held h = held(all, minion);
        return h != null && h.source() == card && !titleContested(all, minion, h);
    }

    /** The vampire's title: claimed (see {@link #held}) and not contested; null if none. */
    String title(int minion) {
        List<Statics.Effect> all = Statics.all(this);
        Held h = held(all, minion);
        return h == null || titleContested(all, minion, h) ? null : h.title();
    }

    /** The votes of a title (Rulebook pp. 28, 40), 0 for none and for a priscus, who has a ballot instead. */
    public static int titleVotes(String title) {
        return title == null ? 0 : switch (title) {
            case "primogen", "bishop", "one_vote" -> 1;
            case "prince", "baron", "archbishop", "magaji", "kholo", "two_votes", "guiding_wisdom" -> 2;
            case "justicar", "cardinal", "imperator", "three_votes" -> 3;
            case "inner_circle", "regent", "liaison" -> 4;
            default -> 0;
        };
    }

    /**
     * Votes a ready vampire brings to a referendum: its title's (Rulebook pp. 28, 40) plus votes it gets from cards. A
     * priscus gives a ballot in the prisci sub-referendum instead ({@link #ballots}).
     */
    int votes(int minion) {
        if (card(minion).zone != Zone.READY) {
            return 0; // a minion's votes can be used only when it is ready (p. 28)
        }
        String t = title(minion);
        if (t != null && (!titleFitsSect(t, sect(minion)) || !titleFitsClan(minion))) {
            // a title inappropriate for the vampire's sect or clan gives no benefit until it fits again (LSJ 20060904,
            // RTR 20201130: Clan Impersonation)
            t = null;
        }
        if (t != null && Statics.has(this, "loses_title_benefit", minion)) {
            t = null; // "a vampire with two No Confidence cards loses the benefit of his or her title"
        }
        int base = titleVotes(t);
        // votes a card in play gives it in every referendum (Legendary Vampire), counted like a title's
        // "primogen get +1 vote" in a referendum (Maldavis)
        int extra = 0;
        if (t != null) {
            for (Statics.Effect e : Statics.of(this, "title_votes")) {
                if (e.cardName().equals(t)) {
                    extra += e.amount();
                }
            }
        }
        // votes bought with blood in this referendum (Blood Siege)
        int bought = referendum == null ? 0 : referendum.bloodVotes.getOrDefault(minion, 0);
        // votes against gained (Loyalist): not counted while the vampire is made to vote for (LSJ 20031115)
        if (referendum != null && !Boolean.TRUE.equals(referendum.cast.get("minion:" + minion))) {
            bought += referendum.loyal.getOrDefault(minion, 0);
        }
        return base + extra + bought + sum(Modifier.Stat.VOTES, minion) + Statics.minionTotal(this, "standing_votes", minion);
    }

    /**
     * The sect a title belongs to (Rulebook pp. 39-40): Camarilla primogen, prince, justicar and Inner Circle; Sabbat
     * bishop, archbishop, priscus, cardinal and regent; the Anarch baron; the Laibon magaji and kholo. Others (an
     * Independent's votes) fit any sect.
     */
    /**
     * A clan's title (justicar, Inner Circle, primogen) fits only a vampire of that clan: the printed clan for a printed
     * title, the clan a title card requires for one from a card. A vampire whose clan changed (Clan Impersonation,
     * Derange) keeps the title but has none of its benefit until its clan fits again (RTR 20201130).
     */
    boolean titleFitsClan(int minion) {
        Held h = held(Statics.all(this), minion);
        if (h == null || !List.of("justicar", "inner_circle", "primogen").contains(h.title())) {
            return true;
        }
        List<String> of = h.source() < 0 ? program(minion).traits().clans() : program(h.source()).traits().clans();
        if (of == null || of.isEmpty()) {
            return true;
        }
        if (h.source() < 0 && card(minion).minted != null) {
            return true;
        }
        List<String> now = clans(minion);
        return of.stream().anyMatch(now::contains);
    }

    /**
     * The clan a clan's title belongs to: the printed clan for a printed title, the clan a title card requires; the
     * vampire's own clan when neither says.
     */
    List<String> titleClans(Held h, int minion) {
        if (card(minion).minted == null) {
            List<String> of = h.source() < 0 ? program(minion).traits().clans() : program(h.source()).traits().clans();
            if (of != null && !of.isEmpty()) {
                return of;
            }
        }
        return clans(minion);
    }

    static boolean titleFitsSect(String title, String sect) {
        String needs = switch (title) {
            case "primogen", "prince", "justicar", "inner_circle", "imperator" -> "Camarilla";
            case "bishop", "archbishop", "priscus", "cardinal", "regent" -> "Sabbat";
            case "baron" -> "Anarch";
            case "magaji", "kholo" -> "Laibon";
            case "liaison", "guiding_wisdom" -> "Independent";
            default -> null;
        };
        return needs == null || needs.equals(sect);
    }

    /**
     * Ballots a ready vampire brings to the prisci sub-referendum (Rulebook p. 40): 1 for a priscus, plus ballots from
     * cards (Gratiano: "+1 ballot").
     */
    int ballots(int minion) {
        if (card(minion).zone != Zone.READY) {
            return 0;
        }
        boolean priscus = "priscus".equals(title(minion)) && titleFitsSect("priscus", sect(minion));
        return (priscus ? 1 : 0) + Statics.minionTotal(this, "ballots", minion);
    }

    /** By default all minions bleed for 1 (Rulebook p. 20). */
    int bleedAmount(int minion) {
        CardInstance.MintedAlly ally = card(minion).mintedAlly;
        Integer b = ally != null ? Integer.valueOf(ally.bleed()) : program(minion).traits().bleed();
        if (b == null) {
            b = printed(minion, 2);
        }
        int player = 0;
        for (Statics.Effect e : Statics.of(this, "player_bleed")) {
            if (e.player() == controller(minion)) {
                player += e.amount(); // "each of your minions gets +1 bleed" (Dream World [PRE])
            }
        }
        return (b == null ? 1 : b) + sum(Modifier.Stat.BLEED, minion) + Statics.sum(this, Modifier.Stat.BLEED, minion)
                + bleedAgainst(minion) + player;
    }

    /** "For non-Orun cards played by Methuselahs other than this Laibon's controller, ... 2 additional capacity" (Orun). */
    int capacityForOthers(int iid) {
        int extra = 0;
        for (Statics.Effect e : Statics.of(this, "capacity_for_others")) {
            if (e.minion() == iid) {
                extra += e.amount();
            }
        }
        return extra;
    }

    /** "Vampires with capacity 4 or less get -1 bleed against you" (Aranthebes): read against the bleed's target, live. */
    private int bleedAgainst(int minion) {
        if (action == null || action.acting != minion || !isVampire(minion) || action.target < 0) {
            return 0;
        }
        int total = 0;
        if (action.kind.equals("bleed")) {
            for (Statics.Effect e : Statics.of(this, "bleed_bonus_vs")) {
                if (e.minion() == minion && e.player() == action.target) {
                    total += e.amount(); // Hexaped's link counter
                }
            }
        }
        for (Statics.Effect e : Statics.of(this, "bleed_against")) {
            // Orun's "considered to have 2 additional capacity" for the cards of other Methuselahs (LSJ 20051110)
            int cap = capacity(minion) + (e.player() != controller(minion) ? capacityForOthers(minion) : 0);
            if (e.player() == action.target && cap <= e.target() && (e.value() == null || clans(minion).contains(e.value()))
                    && (!"titled".equals(e.cardName()) || title(minion) != null)) {
                total += e.amount();
            }
        }
        return total;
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
        if (to == Zone.ON_CARD) {
            throw new IllegalArgumentException("use putOn");
        }
        boolean wasInPlay = inPlay(c.zone);
        Zone from = c.zone;
        if (from == Zone.READY && to != Zone.READY) {
            // "burn this card if this vampire is about to leave the ready region" (Righteous Aura): before it goes, however
            // it goes, so not with it to an uncontrolled region (Banishment, ANK 20180511-1)
            for (int on : List.copyOf(c.attached)) {
                if (card(on).zone == Zone.ON_CARD && program(on).tags().contains("burns_leaving_ready")) {
                    log(name(on) + " is burned as " + name(iid) + " leaves the ready region");
                    burn(on);
                }
            }
        }
        if (from == Zone.SET_ASIDE && to == Zone.ASH_HEAP && program(iid).tags().contains("removed_after_play")) {
            // "remove this card from the game, even if the action or the referendum fails or is canceled" (Reinforcements)
            to = Zone.REMOVED;
            log(name(iid) + " is removed from the game");
        }
        if (from != to && (from == Zone.ASH_HEAP || from == Zone.REMOVED || from == Zone.LIBRARY || from == Zone.HAND
                || from == Zone.CRYPT)) {
            c.incarnation++;
        }
        if (to == Zone.READY && !wasInPlay && from != Zone.CONTESTED) {
            c.fromUncontrolled = from == Zone.UNCONTROLLED;
            c.enteredTurn = turnNumber;
            c.wasContested = false;
        }
        if (!inPlay(to)) {
            c.noContest = false; // out of play, it is a card like any other again
        }
        if (from == Zone.STORED && to == Zone.SET_ASIDE && c.host >= 0 && program(c.host).tags().contains("inscription")) {
            // "burn this equipment to use the Thaumaturgy ability of that card": the card is used from the Inscription,
            // which burns once the card is through
            c.inscribedBy = c.host;
            card(c.host).inscriptionUsed = iid;
        }
        if (from == Zone.SET_ASIDE && to != Zone.SET_ASIDE && c.inscribedBy >= 0) {
            int ins = c.inscribedBy;
            c.inscribedBy = -1;
            card(ins).inscriptionUsed = -1;
            if (inPlay(card(ins).zone) || card(ins).zone == Zone.ON_CARD) {
                log(name(ins) + " is burned, " + name(iid) + " used");
                burn(ins);
            }
        }
        if (from == Zone.STORED && to == Zone.SET_ASIDE && c.playableBy >= 0) {
            // played by the vampire it is stored on (Echo of Harmonies [MEL]): not replaced, then to the ash heap
            c.fromStore = true;
            c.mirrored = true;
        }
        if (from == Zone.STORED && to == Zone.SET_ASIDE && c.storedForSeat >= 0) {
            // played from a Persistent Echo: not replaced, to the ash heap after; the Echo is burned to play it
            c.fromStore = true;
            c.mirrored = true;
            int echo = c.host;
            if (echo >= 0 && inPlay(card(echo).zone)) {
                card(echo).stored.remove(Integer.valueOf(iid)); // not burned with it
                log(name(echo) + " is burned to play " + name(iid));
                burn(echo);
            }
        }
        if (from == Zone.STORED && to != Zone.STORED && to != Zone.SET_ASIDE) {
            c.playableBy = -1;
            c.freePlay = false;
        }
        if (from == Zone.SET_ASIDE && to != Zone.SET_ASIDE) {
            c.playableBy = -1;
            c.freePlay = false;
        }
        if (from == Zone.STORED && to != Zone.STORED && to != Zone.SET_ASIDE || from == Zone.SET_ASIDE && to != Zone.SET_ASIDE) {
            c.storedForSeat = -1; // the Persistent Echo's [mel] holds while the card is played, to its resolution
            c.storedAsIf = null;
        }
        if (from == Zone.STORED && to == Zone.SET_ASIDE && program(c.host).tags().contains("play_stored")) {
            c.fromStore = true; // played from The Erciyes Fragments "as if playing it from your hand"
        }
        if (from == Zone.STORED && to == Zone.SET_ASIDE && program(c.host).tags().contains("play_stored_combat")) {
            // Shadow Court Satyr uses the ability of the card on him, once each combat; the card stays on him
            c.fromStore = true;
            c.keepOn = c.host;
            card(c.host).storeUsedCombat = combat == null ? -1 : combat.id;
        }
        if (from == Zone.STORED && to == Zone.SET_ASIDE && program(c.host).tags().contains("play_stored_magazine")) {
            // the ammo on a Magazine is used as if from hand, and stays on the Magazine
            c.fromStore = true;
            c.keepOn = c.host;
        }
        if (from == Zone.ASH_HEAP && to == Zone.SET_ASIDE && !(mirror != null && mirror.card() == iid)
                && Statics.of(this, "play_from_ash_heaps").stream().anyMatch(e -> e.minion() >= 0 && controller(e.minion()) != c.zoneSeat
                && typeIs(iid, e.value()))) {
            // played from another Methuselah's ash heap (Vestgeir): not replaced, and removed from the game when burned
            c.fromStore = true;
        } else if (from == Zone.ASH_HEAP && to == Zone.SET_ASIDE && !(mirror != null && mirror.card() == iid)) {
            // played from an ash heap (Imperator's Blood Hunt): not from the hand, so not replaced; back to the ash heap after
            c.fromStore = true;
            c.mirrored = true;
        }
        if (from == Zone.ASH_HEAP && to == Zone.SET_ASIDE && mirror != null && mirror.card() == iid && mirror.own()) {
            // played through Spiritual Guidance: not replaced, and removed from the game when it would be burned
            c.fromStore = true;
            mirror = null;
        } else if (from == Zone.ASH_HEAP && to == Zone.SET_ASIDE && mirror != null && mirror.card() == iid) {
            // played through Reality Mirror: not from the hand, so not replaced; back to its owner's ash heap after
            c.fromStore = true;
            c.mirrored = true;
            mirror = null;
        }
        if (c.mirrored && to != Zone.SET_ASIDE) {
            c.mirrored = false;
            c.fromStore = false;
        }
        if (c.keepOn >= 0 && (to == Zone.ASH_HEAP || to == Zone.REMOVED)) {
            int holder = c.keepOn;
            c.keepOn = -1;
            c.fromStore = false;
            if (inPlay(card(holder).zone)) {
                store(iid, holder);
                return;
            }
            to = Zone.ASH_HEAP; // the Satyr is gone: the card goes to the ash heap
        }
        if (c.removedOnLeaving && (to == Zone.ASH_HEAP || !inPlay(to) && to != Zone.CONTESTED)) {
            to = Zone.REMOVED; // "after that ally is burned, remove it from the game" (Absimiliard's Army)
            log(name(iid) + " is removed from the game");
        }
        if ((from == Zone.READY || from == Zone.TORPOR) && !inPlay(to) && to != Zone.CONTESTED
                && program(iid).tags().contains("removed_on_leaving")) {
            to = Zone.REMOVED; // "If Sonja leaves play, remove her from the game"
            log(name(iid) + " is removed from the game");
        }
        if (c.fromStore && to == Zone.ASH_HEAP) {
            to = Zone.REMOVED; // "when that card is burned, remove it from the game instead"
            log(name(iid) + " is removed from the game");
        }
        if (to == Zone.REMOVED || to == Zone.LIBRARY || to == Zone.HAND || to == Zone.CRYPT) {
            c.fromStore = false;
        }
        // a ready titled vampire burned or sent to torpor (Leadership Vacuum, The New Inquisition): its title and votes
        // as it leaves
        if (from == Zone.READY && (to == Zone.TORPOR || to == Zone.ASH_HEAP || to == Zone.REMOVED) && isVampire(iid)
                && title(iid) != null) {
            titledLeft.add(new int[]{iid, controller(iid), votes(iid), to == Zone.TORPOR ? 1 : 0});
        }
        detach(c);
        if (c.minted != null && to != Zone.READY && to != Zone.TORPOR && to != Zone.UNCONTROLLED && to != Zone.IN_PLAY) {
            c.minted = null; // a card that became a vampire is not one outside play (G00054, LSJ 20020115)
        }
        if (to != Zone.READY && to != Zone.TORPOR && to != Zone.CONTESTED) {
            // burned while standing for something else, it is no valid target for Pressing Flesh (LSJ 20100325-2)
            c.wasPlaceholder = c.placeholder && to == Zone.ASH_HEAP;
            c.mintedAlly = null; // not an ally outside play (LSJ 20071014)
            c.placeholder = false;
            c.removedOnLeaving = false;
        }
        if (to != Zone.READY && to != Zone.TORPOR && to != Zone.CONTESTED && to != Zone.IN_PLAY) {
            c.kinds.clear(); // counters stay with a card only in play (set aside in play as its bearer burns: Political Struggle)
        }
        if (to != Zone.READY && to != Zone.TORPOR && to != Zone.UNCONTROLLED && to != Zone.CONTESTED) {
            c.path = null; // a path taken is the vampire's while it is in play or waits out of it (ENGINE-CONV-007)
        }
        if (to == Zone.ASH_HEAP || to == Zone.REMOVED || to == Zone.LIBRARY || to == Zone.CRYPT || to == Zone.HAND) {
            // effects on a card end once it leaves for the ash heap (ENGINE-CONV-007): a vampire brought back (Possession,
            // LSJ 20040726) has its sect and printed title again
            c.printedTitleLost = false;
            c.merged = -1;
            c.titleWaits = null;
            c.sect = null;
            c.mustBleedPrey = false;
        }
        if (!to.controlled() && to != Zone.IN_PLAY) {
            c.locked = false;
        }
        if (to != Zone.HAND) {
            c.faceUp = false;
        }
        c.zone = to;
        c.zoneSeat = seat;
        players.get(seat).zone(to).add(iid);
        handsDirty = true;
        events(iid, from, wasInPlay);
    }

    static boolean inPlay(Zone z) {
        return z == Zone.READY || z == Zone.TORPOR || z == Zone.IN_PLAY || z == Zone.ON_CARD || z == Zone.INCAPACITATED;
    }

    /** The events of a card changing zone: entering or leaving play, going to or leaving torpor. */
    private void events(int iid, Zone from, boolean wasInPlay) {
        CardInstance c = card(iid);
        boolean now = inPlay(c.zone);
        if (now && !wasInPlay) {
            raise("enters_play", -1, iid, Map.of("entering", new Eval.CardRef(iid)));
        } else if (!now && wasInPlay) {
            c.costX = -1;
            // the cards stored on it are burned (G00028, LSJ 20021128)
            for (int s : List.copyOf(c.stored)) {
                if (s == c.merged && c.zone == Zone.UNCONTROLLED) {
                    continue; // merged, a single vampire until it is burned, even in the uncontrolled region (p. 36)
                }
                burn(s);
            }
            raise("leaves_play", -1, iid, Map.of());
        }
        if (c.zone == Zone.TORPOR && from != Zone.TORPOR && isVampire(iid)) {
            raise("goes_to_torpor", -1, iid, Map.of("vampire", new Eval.CardRef(iid)));
            if (!titledLeft.isEmpty() && titledLeft.getLast()[0] == iid) {
                raise("titled_to_torpor", -1, iid, Map.of("vampire", new Eval.CardRef(iid)));
            }
        } else if (from == Zone.TORPOR && c.zone != Zone.TORPOR) {
            lasting.removeIf(l -> l.scope().equals("torpor") && l.key() == iid);
        }
        if (from == Zone.TORPOR && c.zone == Zone.READY) {
            raise("leaves_torpor", -1, iid, Map.of("vampire", new Eval.CardRef(iid)));
        }
    }

    /** "This card counts as an Aye or an Orun, even when not in play" (419 Operation's draft effect): the name is the card's, or one it counts as. */
    boolean goesBy(int iid, String name) {
        if (name(iid).equals(name)) {
            return true;
        }
        if (!Statics.gives(this, iid, "counts_as")) {
            return false;
        }
        List<Ir.ModeProgram> modes = program(iid).modes();
        return inPlayNow(iid) ? countsAs(modes.get(Math.min(card(iid).mode, modes.size() - 1)), name) : modes.stream().anyMatch(m -> countsAs(m, name));
    }

    /** Another card found it as one of those (Nkishi) and puts it in play: it is there in the mode that counts as one. */
    void asCounted(int iid) {
        CardInstance c = card(iid);
        if (!inPlay(c.zone) && Statics.gives(this, iid, "counts_as")) {
            List<Ir.ModeProgram> modes = program(iid).modes();
            c.mode = java.util.stream.IntStream.range(0, modes.size()).filter(i -> modes.get(i).statics().stream()
                    .anyMatch(s -> !Prims.invokes(s.body(), "counts_as").isEmpty())).findFirst().orElse(c.mode);
        }
    }

    private static boolean countsAs(Ir.ModeProgram mode, String name) {
        return mode.statics().stream().flatMap(s -> Prims.invokes(s.body(), "counts_as").stream())
                .anyMatch(i -> i.args().getFirst() instanceof Ir.Const k && name.equals(k.value()));
    }

    void putOn(int iid, int host) {
        CardInstance c = card(iid);
        if (unmovable(iid) && c.host != host) {
            log(name(iid) + " cannot be moved while its bearer is ready");
            return;
        }
        for (int on = host; on >= 0; on = card(on).zone == Zone.ON_CARD ? card(on).host : -1) {
            if (on == iid) {
                throw new Unsupported("a card can't be put on itself");
            }
        }
        boolean wasInPlay = inPlay(c.zone);
        Zone from = c.zone;
        int oldHost = c.zone == Zone.ON_CARD ? c.host : -1;
        detach(c);
        c.zone = Zone.ON_CARD;
        c.host = host;
        c.faceUp = false;
        boolean title = program(iid).tags().contains("title") && isVampire(host);
        if (title) {
            losesTitle(host);
        }
        card(host).attached.add(iid);
        handsDirty = true;
        events(iid, from, wasInPlay);
        if (oldHost >= 0 && oldHost != host && wasInPlay) {
            raise("card_moved", -1, iid, Map.of("card", new Eval.CardRef(iid)));
        }
    }

    /**
     * A vampire gaining a title loses the one it had, even a contested one, which it yields (Rulebook p. 39): the printed
     * title is lost, and an earlier title card is burned (glossary, "Title"). Rivals of a contested title it held acquire
     * it in their next unlock phase, as after a yield.
     */
    private void losesTitle(int host) {
        CardInstance v = card(host);
        List<Statics.Effect> all = Statics.all(this);
        Held h = held(all, host);
        if (h != null) {
            String key = uniqueKey(h, host);
            if (key != null) {
                for (int r : rivals(all, host, key)) {
                    card(r).titleWaits = key;
                }
            }
        }
        for (int other : List.copyOf(v.attached)) {
            if (program(other).tags().contains("title")) {
                log(name(host) + " gives up the title of " + name(other));
                burn(other);
            }
        }
        if (program(host).traits().title() != null) {
            v.printedTitleLost = true;
        }
    }

    /**
     * The cards the Methuselah may play as from their hand: the hand, and the cards stored on a card they control that
     * lets them be played (The Erciyes Fragments: "as if playing it from your hand").
     */
    /**
     * The Inscription on the minion holding (or using) a card of that id, -1 for none: the minion uses it as if it had
     * the Thaumaturgy of the Inscription's level, and its cost was paid as the card was inscribed (LSJ 20031116).
     */
    int inscribedFor(int minion, int cardId) {
        if (minion < 0) {
            return -1;
        }
        for (int on : card(minion).attached) {
            if (!program(on).tags().contains("inscription")) {
                continue;
            }
            CardInstance ins = card(on);
            if (ins.stored.stream().anyMatch(s -> card(s).cardId == cardId)
                    || ins.inscriptionUsed >= 0 && card(ins.inscriptionUsed).cardId == cardId) {
                return on;
            }
        }
        return -1;
    }

    /** The minion holding the Inscription a stored card is on, -1 if the card is on none. */
    int inscriptionBearer(int card) {
        CardInstance c = card(card);
        if (c.zone != Zone.STORED || c.host < 0 || !program(c.host).tags().contains("inscription")) {
            return -1;
        }
        CardInstance h = card(c.host);
        return h.zone == Zone.ON_CARD ? h.host : -1;
    }

    List<Integer> playable(int seat) {
        List<Integer> hand = players.get(seat).zone(Zone.HAND);
        List<Integer> out = null;
        for (int h : players.get(seat).zone(Zone.IN_PLAY)) {
            CardInstance hc = card(h);
            if (!hc.stored.isEmpty() && program(h).tags().contains("play_stored")) {
                if (out == null) {
                    out = new ArrayList<>(hand);
                }
                out.addAll(hc.stored);
            }
        }
        // a card stored on an Inscription the vampire has (Black Hand): its bearer uses it
        for (int h : players.get(seat).zone(Zone.READY)) {
            for (int on : card(h).attached) {
                if (program(on).tags().contains("inscription")) {
                    for (int s : card(on).stored) {
                        if (out == null) {
                            out = new ArrayList<>(hand);
                        }
                        out.add(s);
                    }
                }
            }
        }
        // a card stored on a Persistent Echo of the Methuselah's, any vampire of theirs playing it
        for (int h : players.get(seat).zone(Zone.IN_PLAY)) {
            for (int s : card(h).stored) {
                if (card(s).storedForSeat == seat) {
                    if (out == null) {
                        out = new ArrayList<>(hand);
                    }
                    out.add(s);
                }
            }
        }
        // a card stored on a minion that it may play as if from hand (Echo of Harmonies [MEL])
        for (int h : players.get(seat).zone(Zone.READY)) {
            for (int s : card(h).stored) {
                if (card(s).playableBy == h) {
                    if (out == null) {
                        out = new ArrayList<>(hand);
                    }
                    out.add(s);
                }
            }
        }
        // Shadow Court Satyr: "once each combat, the Satyr can use the ability of that card as if played from your hand"
        if (combat != null) {
            for (int h : players.get(seat).zone(Zone.READY)) {
                CardInstance hc = card(h);
                if (!hc.stored.isEmpty() && program(h).tags().contains("play_stored_combat") && combat.side(h) >= 0
                        && hc.storeUsedCombat != combat.id) {
                    if (out == null) {
                        out = new ArrayList<>(hand);
                    }
                    out.addAll(hc.stored);
                }
            }
        }
        // Magazine: "when using this gun, you may use the effect of the ammo card as if it were played from your hand"
        if (combat != null) {
            for (int h : players.get(seat).zone(Zone.READY)) {
                if (combat.side(h) < 0) {
                    continue;
                }
                for (int mag : card(h).attached) {
                    if (!card(mag).stored.isEmpty() && program(mag).tags().contains("play_stored_magazine")) {
                        if (out == null) {
                            out = new ArrayList<>(hand);
                        }
                        out.addAll(card(mag).stored);
                    }
                }
            }
        }
        // Imperator: "this vampire may play a Blood Hunt card from your hand or ash heap as a prince"
        for (Statics.Effect e : Statics.of(this, "play_as_title")) {
            if ("ash".equals(e.by()) && e.cardName() != null && e.minion() >= 0 && controller(e.minion()) == seat
                    && card(e.minion()).zone == Zone.READY) {
                for (int a : players.get(seat).zone(Zone.ASH_HEAP)) {
                    if (name(a).equals(e.cardName())) {
                        if (out == null) {
                            out = new ArrayList<>(hand);
                        }
                        if (!out.contains(a)) {
                            out.add(a);
                        }
                    }
                }
            }
        }
        // Vestgeir: "can play a political action card from another Methuselah's ash heap as if it were in your hand"
        for (Statics.Effect e : Statics.of(this, "play_from_ash_heaps")) {
            if (e.minion() >= 0 && controller(e.minion()) == seat && card(e.minion()).zone == Zone.READY) {
                for (int s : alive()) {
                    if (s == seat) {
                        continue;
                    }
                    for (int a : players.get(s).zone(Zone.ASH_HEAP)) {
                        if (typeIs(a, e.value())) {
                            if (out == null) {
                                out = new ArrayList<>(hand);
                            }
                            if (!out.contains(a)) {
                                out.add(a);
                            }
                        }
                    }
                }
            }
        }
        // Reality Mirror: "play a combat card from the opposing minion's controller's ash heap as if from your hand"
        if (mirrorOpen() && controller(mirror.minion()) == seat) {
            if (out == null) {
                out = new ArrayList<>(hand);
            }
            out.add(mirror.card());
        }
        return out == null ? hand : out;
    }

    /** The minion may play a card of that name from its controller's ash heap (Imperator). */
    boolean ashHeapGrant(int minion, String cardName) {
        return Statics.of(this, "play_as_title").stream().anyMatch(e -> "ash".equals(e.by()) && e.minion() == minion
                && cardName.equals(e.cardName()));
    }

    /** The card has the type, given as a card type constant or its name. */
    boolean typeIs(int card, Object type) {
        return program(card).traits().types().stream().anyMatch(t -> t == type || t.name().equalsIgnoreCase(String.valueOf(type))
                || t.toString().equalsIgnoreCase(String.valueOf(type)));
    }

    /**
     * The card, in another Methuselah's ash heap, may be played by the minion as if from its controller's hand
     * (Vestgeir: "a political action card from another Methuselah's ash heap").
     */
    boolean othersAshHeapGrant(int minion, int card) {
        CardInstance c = card(card);
        return c.zone == Zone.ASH_HEAP && c.zoneSeat != controller(minion) && Statics.of(this, "play_from_ash_heaps").stream()
                .anyMatch(e -> e.minion() == minion && typeIs(card, e.value()));
    }

    /** Reality Mirror's card is still there to play, in the same step of the same round. */
    boolean mirrorOpen() {
        // Spiritual Guidance's card is played "as if from your hand" for the rest of the combat; Reality Mirror's for the step
        return mirror != null && combat != null && combat.id == mirror.combat()
                && (mirror.own() || combat.round == mirror.round() && combat.step.equals(mirror.step()))
                && card(mirror.card()).zone == Zone.ASH_HEAP;
    }

    /** Stores the card face down and out of play on the holder (Shilmulo Tarot). */
    void store(int iid, int holder) {
        CardInstance c = card(iid);
        boolean minion = c.zone == Zone.READY || c.zone == Zone.TORPOR;
        detach(c);
        c.zone = Zone.STORED;
        c.host = holder;
        c.locked = false;
        c.faceUp = false;
        card(holder).stored.add(iid);
        handsDirty = true;
        if (minion) {
            // a contested card that was on the vampire goes out of the contest with it, until it comes back
            // (Descent into Darkness, LSJ 20080816)
            for (PlayerState p : players) {
                for (int x : List.copyOf(p.zone(Zone.CONTESTED))) {
                    CardInstance k = card(x);
                    if (k.contestHost == iid) {
                        detach(k);
                        k.contestFrom = null;
                        k.contestHost = -1;
                        k.zone = Zone.ON_CARD;
                        k.host = iid;
                        c.attached.add(x);
                        log(name(x) + " leaves its contest with " + name(iid));
                    }
                }
            }
        }
    }

    /** The events in play, every Methuselah's. */
    List<Integer> events() {
        List<Integer> out = new ArrayList<>();
        for (PlayerState p : players) {
            for (int iid : p.zone(Zone.IN_PLAY)) {
                if (program(iid).traits().types().contains(CardType.EVENT)) {
                    out.add(iid);
                }
            }
        }
        return out;
    }

    private void detach(CardInstance c) {
        if (c.zone == Zone.ON_CARD) {
            card(c.host).attached.remove(Integer.valueOf(c.iid));
            c.lastHost = c.host;
            c.host = -1;
        } else if (c.zone == Zone.STORED) {
            card(c.host).stored.remove(Integer.valueOf(c.iid));
            c.host = -1;
        } else {
            players.get(c.zoneSeat).zone(c.zone).remove(Integer.valueOf(c.iid));
        }
    }

    /**
     * Replaces a card played from hand (Rulebook p. 16): now, or later when the card says "do not replace until X"
     * ({@code until}, read with the card's bindings). {@code minion}: the acting minion that played it, else -1.
     */
    /** An unlocked ready minion of the seat that holds its replacements back in its turn (Hagar Stone), or -1. */
    private int heldBy(int seat) {
        for (Statics.Effect e : Statics.of(this, "no_replacement_while_unlocked")) {
            if (e.minion() >= 0 && controller(e.minion()) == seat && card(e.minion()).zone == Zone.READY
                    && !card(e.minion()).locked) {
                return e.minion();
            }
        }
        return -1;
    }

    void replace(int seat, int card, int minion, Ir.TimingUse until, Map<String, Object> env) {
        if (card >= 0 && card(card).fromStore) {
            return; // it didn't leave the hand: nothing to replace
        }
        if (until == null && phase == Phase.MINION && Statics.playerTotal(this, "no_replacement_in_minion_phase", seat) > 0) {
            // "does not replace cards during any Methuselah's minion phase" (The Meddling of Semsith)
            delayed.add(new Delayed(seat, "minion_phase_ends", turnPlayer, card, minion));
            log(name(card) + " is not replaced until the minion phase ends");
            return;
        }
        if (until == null && card >= 0 && minion >= 0 && action != null && action.acting == minion) {
            // "doesn't replace cards played by this minion until the end of the action" (Minor Curse, Skidmark); "until
            // the discard phase of that turn" ([MAL])
            int held = -1;
            for (Statics.Effect e : Statics.of(this, "no_replacement_while_acting")) {
                if (e.minion() == minion) {
                    held = Math.max(held, e.amount());
                }
            }
            if (held == 1) {
                delayed.add(new Delayed(seat, "discard_phase", turnPlayer, card, minion));
                log(name(card) + " is not replaced until the discard phase");
                return;
            }
            if (held == 0) {
                delayed.add(new Delayed(seat, "after_action", action.id, card, minion));
                log(name(card) + " is not replaced until the action ends");
                return;
            }
        }
        if (until == null && turnPlayer == seat && card >= 0 && heldBy(seat) >= 0) {
            // "while he is unlocked, you do not replace cards you play during your turn until he locks or your turn
            // ends" (Hagar Stone)
            int hagar = heldBy(seat);
            delayed.add(new Delayed(seat, "locks_or_turn_ends", hagar, card, minion));
            log(name(card) + " is not replaced until " + name(hagar) + " locks or the turn ends");
            return;
        }
        if (until == null) {
            ReplaceTask t = new ReplaceTask(seat, card, minion, true, replacingPlayedBy);
            t.cancelled = replacingCancelled;
            push(t);
            return;
        }
        String t = until.timing().name();
        if (t.equals("action_resolved") && action != null) {
            // "Do not replace until after the action" (Arson): the end of this action, blocked, ended or cancelled alike
            delayed.add(new Delayed(seat, "after_action", action.id, card, minion));
            return;
        }
        Ir.Expr arg = until.args().isEmpty() ? null : until.args().getFirst();
        int whose = t.equals("methuselah_ousted") && arg == null ? -1 : seat;
        int on = card;
        if (t.equals("leaves_play")) {
            on = arg == null ? card : Prims.cardArg(this, arg, env);
        } else if (arg != null) {
            // "your next unlock phase" read for the replacing Methuselah when the caller binds nothing (a strike card)
            Map<String, Object> e = env.containsKey("you") ? env : new HashMap<>(env);
            if (e != env) {
                e.put("you", new Eval.Meth(seat));
            }
            whose = Prims.seatArg(this, arg, e);
        }
        delayed.add(new Delayed(seat, t, whose, on, minion));
    }

    /**
     * Replaces a card a minion ({@code minion}, -1 for none) played, unless Blood Weakens delays it: during an action,
     * a card requiring a Discipline that such a minion plays is not replaced until the end of that action or until a
     * Methuselah's hand is empty (ANK 20201015: during any action, action cards included).
     */
    void replacePlayed(int seat, int card, int minion, Ir.TimingUse until, Map<String, Object> env) {
        if (until == null && action != null && minion >= 0 && requiresDiscipline(card)
                && Statics.has(this, "delayed_discipline_replacement", minion)) {
            delayed.add(new Delayed(seat, "end_of_action", action.id, card, actingIf(minion)));
            log(name(card) + " is not replaced until the end of the action");
            return;
        }
        if (until == null && action != null && card >= 0 && seat != action.actingSeat
                && CardRegistry.is(program(card), com.github.enerccio.vtes.cards.CardType.REACTION)
                && Statics.has(this, "reactions_not_replaced", action.acting)) {
            // "reaction cards ... are not replaced until the end of the action" (Consign to Oblivion [OBL])
            delayed.add(new Delayed(seat, "after_action", action.id, card, minion));
            log(name(card) + " is not replaced until the end of the action");
            return;
        }
        if (until == null && minion >= 0 && card >= 0 && Statics.has(this, "combat_cards_replaced_at_unlock", minion)
                && CardRegistry.is(program(card), com.github.enerccio.vtes.cards.CardType.COMBAT)) {
            // "combat cards Nedal plays are not replaced until your next unlock phase"
            delayed.add(new Delayed(seat, "unlock_phase", seat, card, minion));
            log(name(card) + " is not replaced until " + seatName(seat) + "'s next unlock phase");
            return;
        }
        replacingPlayedBy = minion;
        try {
            replace(seat, card, actingIf(minion), until, env);
        } finally {
            replacingPlayedBy = -1;
        }
    }

    /** The card being replaced was cancelled as it was played, while {@link PlayTask} replaces it (Roll). */
    transient boolean replacingCancelled;

    /** The minion that played the card being replaced, in any role (Ira Rivers), while {@link #replacePlayed} runs. */
    transient int replacingPlayedBy = -1;

    /**
     * The card, in the mode it is played, requires a Discipline: a real one, so not Maleficia or Striga ("[mal] is not a
     * Discipline", Discipline.Kind), nor a virtue.
     */
    /** The card, in the mode it is played, requires that Discipline (by its name). */
    boolean requiresDiscipline(int card, String discipline) {
        Ir.CardProgram p = program(card);
        if (!p.modes().isEmpty()) {
            var sel = p.modes().get(Math.min(Math.max(card(card).mode, 0), p.modes().size() - 1)).selector().disciplines();
            if (!sel.isEmpty()) {
                return sel.stream().anyMatch(d -> d.discipline().name().equals(discipline));
            }
        }
        return p.traits().disciplines().stream().flatMap(List::stream).anyMatch(d -> d.discipline().name().equals(discipline));
    }

    boolean requiresDiscipline(int card) {
        Ir.CardProgram p = program(card);
        if (!p.modes().isEmpty()) {
            var sel = p.modes().get(Math.min(card(card).mode, p.modes().size() - 1)).selector().disciplines();
            if (!sel.isEmpty()) {
                return sel.stream().anyMatch(d -> d.discipline().kind() == com.github.enerccio.vtes.cards.Discipline.Kind.DISCIPLINE);
            }
        }
        return p.traits().disciplines().stream().flatMap(List::stream)
                .anyMatch(d -> d.discipline().kind() == com.github.enerccio.vtes.cards.Discipline.Kind.DISCIPLINE);
    }

    /** The acting minion, if it is the one playing: Learjet counts the cards a minion plays as an acting minion. */
    int actingIf(int minion) {
        return action != null && minion >= 0 && action.acting == minion ? minion : -1;
    }

    /** Draws the top library card; an empty library draws nothing and does not oust (Rulebook p. 16). */
    void draw(int seat) {
        List<Integer> lib = players.get(seat).zone(Zone.LIBRARY);
        if (!lib.isEmpty()) {
            int top = lib.getFirst();
            move(top, Zone.HAND, seat);
            raise("card_drawn", -1, top, Map.of("drawer", new Eval.Meth(seat), "drawn", new Eval.CardRef(top))); // Blackhorse Tanner
        }
    }

    void drawCrypt(int seat) {
        List<Integer> crypt = players.get(seat).zone(Zone.CRYPT);
        if (!crypt.isEmpty()) {
            move(crypt.getFirst(), Zone.UNCONTROLLED, seat);
        }
    }

    /**
     * The part of the vampire's coming gain that its blood_would_gain window replaced (Final Loosening), taken once: the
     * kernel step that opened the window ({@link GainWindow}) gains the rest.
     */
    int takeGainCut(int iid) {
        if (gainCutFor != iid) {
            return 0;
        }
        int cut = gainCutAmount;
        gainCutFor = -1;
        gainCutAmount = 0;
        return cut;
    }

    /** Gains blood from the bank; a vampire's excess over capacity drains at once (Rulebook p. 21). */
    void gainBlood(int iid, int amount) {
        CardInstance c = card(iid);
        if (!inPlay(c.zone) && c.zone != Zone.UNCONTROLLED) {
            return; // burned on its way into play (a Soul Gem's second copy): nothing to gain blood
        }
        if (inPlay(c.zone) && Statics.has(this, "cannot_gain_blood", iid)) {
            // "cannot gain blood (instead, any blood they would gain goes to the blood bank)" (Blood Clots, Ex Nihilo)
            log(name(iid) + " cannot gain blood");
            return;
        }
        c.counters = Math.min(Prims.MOST, c.counters + amount);
        if (isVampire(iid) && c.zone.controlled() && c.counters > capacity(iid)) {
            c.counters = capacity(iid);
        }
        if (amount > 0 && inPlay(c.zone) && isVampire(iid)) {
            bloodGains.add(new BloodGain(iid, amount, combat == null ? -1 : combat.id, action == null ? -1 : action.id, -1));
        }
    }

    /**
     * Blood moved onto a vampire by one effect one at a time (Redistribution): the moves to it make one gain
     * ({@code source}: the effect's card).
     */
    void movedBlood(int iid, int source) {
        int cid = combat == null ? -1 : combat.id;
        int aid = action == null ? -1 : action.id;
        for (int i = bloodGains.size() - 1; i >= 0; i--) {
            BloodGain b = bloodGains.get(i);
            if (b.minion() == iid && b.source() == source && b.combat() == cid && b.action() == aid) {
                bloodGains.set(i, new BloodGain(iid, b.amount() + 1, cid, aid, source));
                return;
            }
        }
        bloodGains.add(new BloodGain(iid, 1, cid, aid, source));
    }

    /** The vampire's gains of blood in the current combat, or the current action. */
    /** The replaced part of a gain made of moves ({@link #movedBlood}) was not gained (GainWindow). */
    void cutMovedBlood(int iid, int source, int cut) {
        for (int i = bloodGains.size() - 1; i >= 0 && cut > 0; i--) {
            BloodGain b = bloodGains.get(i);
            if (b.minion() == iid && b.source() == source && action != null && b.action() == action.id) {
                if (b.amount() <= cut) {
                    bloodGains.remove(i);
                } else {
                    bloodGains.set(i, new BloodGain(iid, b.amount() - cut, b.combat(), b.action(), source));
                }
                return;
            }
        }
    }

    List<BloodGain> bloodGainsOf(int iid, boolean inCombat) {
        int id = inCombat ? (combat == null ? -2 : combat.id) : (action == null ? -2 : action.id);
        return bloodGains.stream().filter(b -> b.minion() == iid && (inCombat ? b.combat() : b.action()) == id).toList();
    }

    void gainPool(int seat, int amount) {
        // "a Methuselah cannot gain pool during their own turn unless they have the Edge or at least 1 victory point
        // (instead, any pool they would gain goes to the blood bank)" (The Rising); the action's own pool (Kindred
        // Spirits) needs them before the action, the Edge its bleed gives coming too late (LSJ 20100206-2)
        boolean ownAction = action != null && action.card >= 0 && effectSource == action.card && action.actingSeat == seat;
        boolean entitled = (edge == seat || players.get(seat).vp.compareTo(Vp.ONE) >= 0)
                && (!ownAction || action.edgeOrVpAtStart);
        if (amount > 0 && seat == turnPlayer && !entitled && !Statics.of(this, "no_pool_gain_own_turn").isEmpty()) {
            log(seatName(seat) + "'s " + amount + " pool goes to the blood bank (The Rising)");
            return;
        }
        players.get(seat).pool = Math.min(Prims.MOST, players.get(seat).pool + amount);
        if (amount > 0) {
            raise("pool_gained", -1, -1, Map.of("gainer", new Eval.Meth(seat))); // The Realm of the Black Sun
        }
    }

    /** Gains pool and logs it with what caused it ("gains 1 pool (the Edge), now 8"). */
    void gainPool(int seat, int amount, String cause) {
        if (amount <= 0) {
            return;
        }
        gainPool(seat, amount);
        log(seatName(seat) + " gains " + amount + " pool" + because(cause) + ", now " + players.get(seat).pool);
    }

    /** Burns pool and logs it with what caused it ("burns 1 pool (Anarch Revolt), 0 left"). */
    void burnPool(int seat, int amount, String cause) {
        if (amount <= 0) {
            return;
        }
        log(seatName(seat) + " burns " + amount + " pool" + because(cause) + ", "
                + (players.get(seat).pool - amount) + " left");
        burnPool(seat, amount);
    }

    /** Pays a cost in pool and logs it ("pays 2 pool for Ashur Tablets, 6 left"). */
    void payPool(int seat, int amount, String what) {
        if (amount <= 0) {
            return;
        }
        log(seatName(seat) + " pays " + amount + " pool for " + what + ", " + (players.get(seat).pool - amount) + " left");
        burnPool(seat, amount);
    }

    private static String because(String cause) {
        return cause == null ? "" : " (" + cause + ")";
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
            if (e.getValue() > 0 && action != null) {
                action.poolBurned.merge(e.getKey(), e.getValue(), Integer::sum);
            }
            if (e.getValue() > 0) {
                failWithdrawal(e.getKey(), "lost pool"); // even if it is made up later (Rulebook p. 38)
                // "each time your prey loses pool" (Conniver), "each pool you lose" (Poison Pill)
                raise("pool_lost", e.getKey(), -1, Map.of("loser", new Eval.Meth(e.getKey()), "amount", e.getValue(),
                        "turn_player", new Eval.Meth(turnPlayer)));
            }
        }
        if (batch == 0) {
            checkOusts();
        }
    }

    /**
     * A withdrawal fails as soon as one of the Methuselah's vampires loses blood or the Methuselah loses pool, even if
     * it is made up later (Rulebook p. 38): checked at every step boundary against the amounts last seen.
     */
    void checkWithdrawals() {
        for (PlayerState p : players) {
            if (p.ousted || !p.withdrawing || p.withdrawFailed) {
                continue;
            }
            boolean lost = p.pool < p.withdrawPool;
            Map<Integer, Integer> blood = new LinkedHashMap<>();
            for (Zone z : List.of(Zone.READY, Zone.TORPOR)) {
                for (int iid : p.zone(z)) {
                    if (isVampire(iid)) {
                        int b = card(iid).counters;
                        lost |= b < p.withdrawBlood.getOrDefault(iid, b);
                        blood.put(iid, b);
                    }
                }
            }
            if (lost) {
                failWithdrawal(p.seat, "lost blood or pool");
            } else {
                p.withdrawPool = p.pool;
                p.withdrawBlood = Map.copyOf(blood);
            }
        }
    }

    void failWithdrawal(int seat, String why) {
        PlayerState p = players.get(seat);
        if (p.withdrawing && !p.withdrawFailed) {
            p.withdrawFailed = true;
            log(p.name + "'s withdrawal fails (" + why + ")");
        }
    }

    /** Announces the intent to withdraw (Rulebook p. 38), in the Methuselah's unlock phase. */
    void startWithdrawal(int seat, boolean forced) {
        PlayerState p = players.get(seat);
        p.withdrawing = true;
        p.withdrawFailed = false;
        p.withdrawForced = forced;
        p.withdrawPool = p.pool;
        p.withdrawBlood = Map.of();
        checkWithdrawals();
        log(p.name + " announces the intent to withdraw" + (forced ? " (Brinksmanship)" : ""));
    }

    /**
     * As the withdrawing Methuselah's unlock phase starts: a withdrawal still good succeeds, 1 victory point and out of
     * the game, their predator gaining nothing (Rulebook p. 38); then each Brinksmanship's player is ousted. A failed one
     * made by Brinksmanship ousts the Methuselah. Returns whether they left the game.
     */
    boolean resolveWithdrawal(int seat) {
        PlayerState p = players.get(seat);
        if (!p.withdrawing) {
            return false;
        }
        checkWithdrawals();
        p.withdrawing = false;
        if (p.withdrawFailed) {
            if (p.withdrawForced) {
                log(p.name + " failed to withdraw and is ousted (Brinksmanship)");
                p.mustOust = true;
                checkOusts();
            }
            return p.ousted;
        }
        awardVp(seat, List.of());
        log(p.name + " withdraws from the game with 1 victory point");
        // "if you are ousted, your predator gains an additional victory point" (Gambit Accepted): its controller
        // withdrawing gives it too (RTR 20040501)
        int pred = predator(seat);
        for (Statics.Effect e : Statics.of(this, "gambit")) {
            if (e.player() == seat && pred >= 0) {
                awardVp(pred, List.of());
                log(players.get(pred).name + " gains an additional victory point (Gambit Accepted)");
            }
        }
        List<Integer> brinks = new ArrayList<>();
        for (Statics.Effect e : Statics.of(this, "forces_withdrawal")) {
            if (e.player() >= 0 && e.player() != seat && !brinks.contains(e.player())) {
                brinks.add(e.player());
            }
        }
        p.withdrawn = true;
        p.ousted = true;
        for (Zone z : List.of(Zone.READY, Zone.TORPOR, Zone.INCAPACITATED, Zone.IN_PLAY, Zone.CONTESTED)) {
            for (int iid : List.copyOf(p.zone(z))) {
                for (int on : List.copyOf(card(iid).attached)) {
                    removeFromGame(on);
                }
                removeFromGame(iid);
            }
        }
        if (edge == seat) {
            edge = -1;
        }
        for (int b : brinks) {
            if (!players.get(b).ousted) {
                log(players.get(b).name + " is ousted: a Methuselah withdrew (Brinksmanship)");
                players.get(b).mustOust = true;
            }
        }
        checkOusts();
        List<Integer> alive = alive();
        if (!over && alive.size() <= 1) {
            if (alive.size() == 1) {
                awardVp(alive.getFirst(), List.of());
            }
            over = true;
            log("the game is over");
        }
        return true;
    }

    void endBatch() {
        if (--batch == 0) {
            checkOusts();
        }
    }

    /** The successful bleed's controller gets the Edge, taking it from whoever has it (Rulebook p. 20). */
    void giveEdge(int seat) {
        // "you cannot gain the Edge this action. If you would get the Edge, it is burned instead" (Leverage)
        if (Statics.all(this).stream().anyMatch(e -> e.primitive().equals("cannot_gain_edge") && e.player() == seat)) {
            if (edge != -1) {
                edge = -1;
            }
            log("the Edge is burned instead (" + seatName(seat) + " cannot gain it)");
            return;
        }
        if (edge != seat) {
            edge = seat;
            log(seatName(seat) + " gains the Edge");
            raise("edge_gained", -1, -1, Map.of("gainer", new Eval.Meth(seat))); // "gets the Edge anew"
        }
    }

    void lock(int iid) {
        if (!card(iid).locked) {
            card(iid).locked = true;
            raise("card_locks", -1, iid, Map.of("locked", new Eval.CardRef(iid)));
        }
    }

    void unlock(int iid) {
        if (card(iid).locked && Statics.has(this, "cannot_unlock", iid)) {
            log(name(iid) + " cannot unlock");
            return;
        }
        if (card(iid).locked) {
            card(iid).locked = false;
            // "each time a vampire with a disease counter unlocks" (Vampiric Disease): only a locked one unlocks
            // (ANK 20170227)
            raise("card_unlocks", -1, iid, Map.of("unlocked", new Eval.CardRef(iid)));
        }
    }

    /**
     * Burns a card to its owner's ash heap, with every card on it (Rulebook p. 15), except a card that acts on its
     * bearer's burning (Soul Gem of Etrius, {@code on bearer_burned}): that one is kept aside in play, in its
     * controller's area, and its trigger decides where it goes.
     */
    /** The minions whose cards are being burned with them, so a card burned with its bearer is not saved by it (Ilomba). */
    private final java.util.Set<Integer> burningHosts = new java.util.HashSet<>();

    /**
     * "If Ilomba would burn a life (or would otherwise be burned), this minion burns a blood or life instead. If he or she
     * cannot, he or she is burned" (Ilomba): true if the bearer took the loss in the retainer's place, one point each.
     */
    boolean lifeFromBearer(int retainer, int points) {
        CardInstance r = card(retainer);
        if (!Statics.has(this, "life_from_bearer", retainer) || r.host < 0 || burningHosts.contains(r.host)
                || !(card(r.host).zone == Zone.READY || card(r.host).zone == Zone.TORPOR)) {
            return false;
        }
        int bearer = r.host;
        for (int i = 0; i < points; i++) {
            if (card(bearer).counters > 0) {
                card(bearer).counters--;
                log(name(bearer) + " burns 1 " + (isVampire(bearer) ? "blood" : "life") + " in " + name(retainer) + "'s place");
            } else {
                log(name(bearer) + " cannot burn 1 blood or life for " + name(retainer) + " and is burned");
                burn(bearer);
                return true;
            }
        }
        return true;
    }

    /** The minion whose card or ability is burning a card now (the burn primitive sets it), else -1. */
    int burnBy = -1;

    void burn(int iid) {
        if (lifeFromBearer(iid, 1)) {
            return;
        }
        CardInstance c = card(iid);
        boolean topLevel = burningHosts.isEmpty();
        boolean wasInPlay = inPlay(c.zone) || c.zone == Zone.ON_CARD;
        boolean combatant = combat != null && combat.side(iid) >= 0 && c.zone == Zone.READY && isMinion(iid);
        boolean minionInPlay = isMinion(iid) && (c.zone == Zone.READY || c.zone == Zone.TORPOR);
        boolean wasReady = c.zone == Zone.READY;
        int formerController = minionInPlay ? controller(iid) : -1;
        // a retainer on a minion: "after a zombie (ally or retainer) you control is burned" (Cursed Abattoir)
        int retainerController = c.zone == Zone.ON_CARD && c.host >= 0 && CardRegistry.is(program(iid),
                com.github.enerccio.vtes.cards.CardType.RETAINER) ? controller(c.host) : -1;
        c.burnedRedList = minionInPlay && redList(iid); // read before the cards on it go (Trumped-Up Charges)
        if (isVampire(iid) && inPlay(c.zone)) {
            c.lastCapacity = capacity(iid); // as it burns, the title card still on it (ENGINE-CONV-017)
        }
        java.util.Set<String> tags = new java.util.HashSet<>();
        for (int on : c.attached) {
            tags.addAll(program(on).tags());
        }
        c.burnedWithTags = java.util.Set.copyOf(tags);
        burningHosts.add(iid);
        for (int on : List.copyOf(c.attached)) {
            if (Triggers.has(this, on, "bearer_burned") && isMinion(iid)) {
                int seat = controller(on);
                move(on, Zone.IN_PLAY, seat);
                raise("bearer_burned", -1, on, Map.of("minion", new Eval.CardRef(iid)));
                continue;
            }
            burn(on);
        }
        burningHosts.remove(iid);
        c.counters = 0;
        // "burned from play since your last turn" (Compel the Spirit); burned from an uncontrolled region or a contest
        // is not from play (Blessed Resilience, ANK 20210813)
        c.burnedTurn = inPlay(c.zone) ? turnNumber : -1;
        // who burned it: its opponent in combat, else the acting minion of a directed action (a diablerie included) (Rubicon)
        int burner = combatant ? combat.opponent(iid) : action != null && action.directed() && action.acting != iid ? action.acting : -1;
        if (minionInPlay && isVampire(iid) && burner >= 0 && burner != iid) {
            java.util.List<int[]> list = new java.util.ArrayList<>(card(burner).burnedVampires);
            list.add(new int[] {formerController, turnNumber, c.burnedRedList ? 1 : 0});
            card(burner).burnedVampires = java.util.List.copyOf(list);
        }
        move(iid, Zone.ASH_HEAP, c.owner);
        if (combatant) {
            raise("burned_in_combat", -1, iid, Map.of("minion", new Eval.CardRef(iid), "combat", new Eval.CombatRef()));
        }
        // "if a vampire burns a Red List minion ... as a directed action": its trophies (Rulebook p. 41; diablerie and
        // combat have their own place, Torpor.Diablerie and CombatTask)
        if (minionInPlay && !combatant && action != null && action.directed() && action.acting != iid) {
            java.util.List<int[]> b = new java.util.ArrayList<>(action.burned);
            b.add(new int[] {iid, formerController});
            action.burned = java.util.List.copyOf(b);
        }
        if (c.burnedRedList && !combatant && action != null && action.directed() && !"diablerise".equals(action.kind)
                && action.acting != iid && isVampire(action.acting) && card(action.acting).zone == Zone.READY) {
            push(new TrophyTask(action.acting));
        }
        // "if this Laibon burns a minion, equipment, or location in play" (Aye): the minion whose effect burned it
        int by = combatant ? combat.opponent(iid) : burnBy >= 0 ? burnBy : burner;
        if (topLevel && wasInPlay && by >= 0 && by != iid) {
            raise("card_burned", -1, iid, Map.of("card", new Eval.CardRef(iid), "burner", new Eval.CardRef(by),
                    "was_ready", wasReady && isMinion(iid)));
        }
        if (retainerController >= 0) {
            raise("retainer_burned", -1, iid, Map.of("retainer", new Eval.CardRef(iid),
                    "former_controller", new Eval.Meth(retainerController)));
        }
        if (minionInPlay) { // Tension in the Ranks: "each time a ready minion is burned"
            raise("minion_burned", -1, iid, Map.of("minion", new Eval.CardRef(iid), "was_ready", wasReady,
                    "former_controller", new Eval.Meth(formerController)));
        }
    }

    /**
     * Damage resolved by itself, outside combat ("after the combat ends", FBI Special Affairs Division): the mend step of
     * p. 31 with no prevention, which only unpreventable damage may skip (the caller checks).
     */
    void damage(int iid, int normal, int aggravated) {
        CombatTask.mend(this, iid, normal, aggravated);
    }

    void sendToTorpor(int iid) {
        CardInstance c = card(iid);
        move(iid, Zone.TORPOR, c.zoneSeat);
    }

    /** A minion entering the ready region is a new minion for per-turn records (docs/design.md, Soul Gem). */
    void enterReady(int iid, int seat) {
        CardInstance c = card(iid);
        c.lastCapacity = -1;
        if (c.zone != Zone.UNCONTROLLED) {
            // from the crypt or the ash heap, a new vampire; one coming back from the uncontrolled region (Lay Low,
            // Banishment) remembers what was done to it, its lost or gained titles too (RTR 20000501; ENGINE-CONV-007)
            c.printedTitleLost = false;
            c.titleWaits = null;
            c.liaison = false;
        }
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
            if (!p.ousted && (p.pool <= 0 || p.mustOust)) {
                out.add(p.seat);
            }
        }
        if (out.isEmpty()) {
            return;
        }
        if (!oustWindowDone) {
            // "would be ousted": a card for that moment (Life Boon) is offered first, at the next step boundary
            if (!oustPending.isEmpty()) {
                return; // the window is coming: these ousts wait with the others, all at once
            }
            if (out.stream().anyMatch(s -> OustWindow.anyone(this, s))) {
                oustPending.addAll(out);
                return;
            }
        }
        Map<Integer, Integer> predators = new LinkedHashMap<>();
        for (int s : out) {
            predators.put(s, predator(s));
        }
        // "the amount of pool the next predator will earn for ousting his or her prey" (Political Flux): every
        // beneficiary of simultaneous ousts gets it (LSJ 20100116)
        int reward = oustReward >= 0 ? oustReward : 6;
        // "if you are ousted, your predator gains an additional victory point" (Gambit Accepted), read before its cards go
        Map<Integer, Integer> gambits = new LinkedHashMap<>();
        for (Statics.Effect e : Statics.of(this, "gambit")) {
            gambits.merge(e.player(), 1, Integer::sum);
        }
        for (int s : out) {
            int pred = predators.get(s);
            if (pred >= 0) {
                PlayerState p = players.get(pred);
                awardVp(pred, out);
                for (int k = 0; k < gambits.getOrDefault(s, 0); k++) {
                    awardVp(pred, out);
                    log(p.name() + " gains an additional victory point (Gambit Accepted)");
                }
                if (!out.contains(pred)) {
                    // the predator takes the victory point before the pool, as it would choose under The Rising
                    // (LSJ 20100208), so the pool is gained when the point is
                    if (pred == turnPlayer && edge != pred && p.vp.compareTo(Vp.ONE) < 0
                            && !Statics.of(this, "no_pool_gain_own_turn").isEmpty()) {
                        log(p.name() + "'s " + reward + " pool goes to the blood bank (The Rising)");
                    } else {
                        p.pool += reward; // the pool stays with the predator, the point may not (LSJ 20021029)
                        log(p.name() + " gains " + reward + " pool (ousting " + players.get(s).name() + "), now " + p.pool);
                    }
                    oustReward = -1;
                }
            }
        }
        // each minion leaves the ready region too (The Black Throne's contract), heard while it and the cards on it are
        // still in play (Priority Contract: ANK 20180129-2)
        for (int s : out) {
            for (Zone z : List.of(Zone.READY, Zone.TORPOR)) {
                for (int iid : List.copyOf(players.get(s).zone(z))) {
                    if (isMinion(iid)) {
                        java.util.Set<String> had = new java.util.HashSet<>();
                        for (int on : card(iid).attached) {
                            had.addAll(program(on).tags());
                        }
                        card(iid).burnedWithTags = java.util.Set.copyOf(had); // its contract (The Black Throne)
                        raise("minion_removed", -1, iid, Map.of("minion", new Eval.CardRef(iid), "was_ready", z == Zone.READY));
                    }
                }
            }
        }
        for (int s : out) {
            PlayerState p = players.get(s);
            p.ousted = true;
            for (Zone z : List.of(Zone.READY, Zone.TORPOR, Zone.INCAPACITATED, Zone.IN_PLAY, Zone.CONTESTED)) {
                for (int iid : List.copyOf(p.zone(z))) {
                    // a card whose counters on other Methuselahs stay active (Shatter the Gate, LSJ 20100206-2)
                    if (z == Zone.IN_PLAY && program(iid).tags().contains("outlasts_oust")) {
                        continue;
                    }
                    java.util.Set<String> tags = new java.util.HashSet<>();
                    // the cards on them go too, another Methuselah's included (Charnas the Imp, ANK 20180408)
                    for (int on : List.copyOf(card(iid).attached)) {
                        tags.addAll(program(on).tags());
                        removeFromGame(on);
                    }
                    card(iid).burnedWithTags = java.util.Set.copyOf(tags);
                    removeFromGame(iid);
                }
            }
            // another Methuselah's vampire controlled for good in their uncontrolled region (Lay Low) goes with them
            // (ANK 20200408-2)
            for (int iid : List.copyOf(p.zone(Zone.UNCONTROLLED))) {
                if (card(iid).owner != s) {
                    removeFromGame(iid);
                }
            }
            // ENGINE-CONV-019: the rulebook does not say; the Edge returns to the central area, uncontrolled
            if (edge == s) {
                edge = -1;
            }
            log(p.name + " is ousted");
            raise("methuselah_ousted", s, -1, Map.of("ousted", new Eval.Meth(s)));
        }
        // "when any other Methuselah is ousted, the current turn ends (after the current action is concluded, if any),
        // and this card is burned. The predator of the ousted Methuselah (if more than one was ousted, go clockwise from
        // the left of the Methuselah whose turn just ended) takes the next turn" (Last Stand)
        for (Statics.Effect e : Statics.of(this, "last_stand")) {
            if (e.player() < 0 || players.get(e.player()).ousted || e.source() < 0 || card(e.source()).zone != Zone.IN_PLAY
                    || out.stream().allMatch(s -> s == e.player())) {
                continue;
            }
            for (int i = 1; i <= players.size(); i++) {
                int s = around(turnPlayer, i);
                Integer pred = predators.get(s);
                if (out.contains(s) && pred != null && pred >= 0 && !players.get(pred).ousted) {
                    lastStandNext = pred;
                    break;
                }
            }
            log(name(e.source()) + ": the turn ends after the current action, " + seatName(lastStandNext) + " takes the next one");
            burn(e.source());
            break;
        }
        List<Integer> alive = alive();
        if (alive.size() <= 1) {
            if (alive.size() == 1) {
                awardVp(alive.getFirst(), out);
                // "at the end of the game, if you have not been ousted, you gain an additional victory point"
                for (int k = 0; k < gambits.getOrDefault(alive.getFirst(), 0); k++) {
                    awardVp(alive.getFirst(), out);
                    log(players.get(alive.getFirst()).name() + " gains an additional victory point (Gambit Accepted)");
                }
            }
            over = true;
            log("the game is over");
        }
    }

    /**
     * A victory point for the Methuselah, or for whoever takes it instead: Life Boon's "you gain any victory point gained
     * by that Methuselah instead of them, until you are being ousted or until you have gained 1 victory point from this
     * card", the earliest Life Boon first when there are several (RTR 19951017). A booner ousted at the same moment is
     * "being ousted", so a Life Boon on your predator gives you nothing when they oust you (RTR 20000501).
     */
    private void awardVp(int seat, List<Integer> beingOusted) {
        for (Statics.Effect e : Statics.of(this, "redirect_victory_points")) {
            if (e.player() == seat && e.target() >= 0 && !players.get(e.target()).ousted && !beingOusted.contains(e.target())) {
                PlayerState to = players.get(e.target());
                to.vp = to.vp.plus(Vp.ONE);
                to.vpTurn = turnNumber;
                if (action != null) {
                    action.vpGained.add(e.target());
                }
                log(to.name + " gains the victory point " + players.get(seat).name + " would gain (" + name(e.source()) + ")");
                if (e.source() >= 0) {
                    burn(e.source()); // "burn this card after you have gained 1 victory point from this card"
                }
                return;
            }
        }
        PlayerState p = players.get(seat);
        p.vp = p.vp.plus(Vp.ONE);
        p.vpTurn = turnNumber;
        if (action != null) {
            action.vpGained.add(seat);
        }
    }

    /**
     * As a turn ends, temporary control "until the end of your turn" ends (Puppet Master [DOM]): the minion goes back to
     * its previous controller, in torpor too (LSJ 20010119), or is removed from the game if that Methuselah has been
     * ousted (ANK 20181110). A card that left play meanwhile is no longer under it.
     */
    void endTemporaryControl() {
        endTemporaryControl(CardInstance.END_OF_TURN, -1);
    }

    /**
     * Ends the temporary control of that kind: END_OF_TURN as a turn ends; NEXT_UNLOCK at the start of the taker's
     * unlock phase, before the unlocking (Malkavian Dementia, ANK 20200629-2: not one of the phase's ordered effects);
     * END_OF_NEXT_ACTION as an action ends that began after the control was taken (Spirit Marionette; after the action's
     * "after resolution" effects, LSJ 20030219). seat: the taker for NEXT_UNLOCK, the ended action's id otherwise.
     */
    void endTemporaryControl(int kind, int arg) {
        for (CardInstance c : cards) {
            boolean unlockOf = c.controlUntil == CardInstance.UNLOCK_OF;
            if (c.controlReturnsTo < 0 || c.controlUntil != kind && kind != CardInstance.END_OF_TURN
                    && !(unlockOf && kind == CardInstance.NEXT_UNLOCK)) {
                continue;
            }
            // "until your next unlock phase" (Parmenides): that Methuselah's, not the taker's
            if (unlockOf && (kind != CardInstance.NEXT_UNLOCK || c.controlActionFrom != arg)) {
                continue;
            }
            if (!unlockOf && kind == CardInstance.NEXT_UNLOCK && c.zoneSeat != arg
                    || kind == CardInstance.END_OF_NEXT_ACTION && arg < c.controlActionFrom) {
                continue;
            }
            if (kind == CardInstance.END_OF_TURN && c.controlUntil == CardInstance.NEXT_UNLOCK) {
                continue; // lasts past the turn, to the taker's next unlock phase
            }
            if (kind == CardInstance.END_OF_TURN && c.controlUntil == CardInstance.END_OF_NEXT_TURN
                    && (turnNumber <= c.controlActionFrom || turnPlayer != c.zoneSeat)) {
                continue; // "until the end of your next turn" (Ayelea): the end of a later turn of the taker
            }
            int back = c.controlReturnsTo;
            c.controlReturnsTo = -1;
            c.mustBleedPrey = false;
            if (c.zone != Zone.READY && c.zone != Zone.TORPOR) {
                continue;
            }
            if (players.get(back).ousted) {
                log(name(c.iid) + " is removed from the game: its controller has been ousted");
                removeFromGame(c.iid);
                continue;
            }
            player(c.zoneSeat).zone(c.zone).remove(Integer.valueOf(c.iid));
            player(back).zone(c.zone).add(c.iid);
            c.zoneSeat = back;
            log(seatName(back) + " takes back control of " + name(c.iid));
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
        if (!key.startsWith("basic:") && c.actedTurn == turnNumber && c.actedKeys.contains(key) && !repeatable(minion, key)) {
            return false;
        }
        return !Statics.cannotRepeat(this, minion, key);
    }

    /**
     * "This vampire can perform this action again this turn, with the cost increased by 1 blood (cumulative)" (Nocturn
     * [OBT]): a card mode tagged repeatable_costlier, for a minion with its Discipline.
     */
    boolean repeatable(int minion, String key) {
        return repeatableMode(minion, key) != null;
    }

    private Ir.ModeProgram repeatableMode(int minion, String key) {
        if (!key.startsWith("card:")) {
            return null;
        }
        Ir.CardProgram p = registry.find(Integer.parseInt(key.substring(5))).orElse(null);
        if (p == null) {
            return null;
        }
        for (Ir.ModeProgram m : p.modes()) {
            if (m.tags().contains("repeatable_costlier") && m.selector().disciplines().stream().allMatch(l -> has(minion, l))) {
                return m;
            }
        }
        return null;
    }

    /** The extra blood a repeated action costs (Nocturn [OBT]: +1 for each time already taken this turn). */
    int repeatCost(int minion, int cardId) {
        CardInstance c = card(minion);
        String key = "card:" + cardId;
        if (c.actedTurn != turnNumber || repeatableMode(minion, key) == null) {
            return 0;
        }
        int taken = (int) c.actedKeys.stream().filter(key::equals).count();
        // the action being paid for is already recorded as taken
        return Math.max(0, taken - (action != null && action.acting == minion && key.equals(action.key) ? 1 : 0));
    }

    /** Records an action taken, for {@link #mayTake}. */
    void taken(int minion, String key) {
        CardInstance c = card(minion);
        List<String> keys = new ArrayList<>(c.actedTurn == turnNumber ? c.actedKeys : List.of());
        keys.add(key);
        c.actedKeys = List.copyOf(keys);
        c.actedTurn = turnNumber;
    }

    /** Spends one of the turn player's discard phase actions: a gained one first. */
    void spendDiscardAction() {
        if (extraDiscardActions > 0) {
            extraDiscardActions--;
        } else {
            discardActionUsed = true;
        }
    }

    /** Turns bargains between Methuselahs on (off by default; docs/design.md, Bots → Bargains). */
    public Game bargains(boolean on) {
        bargains = on;
        return this;
    }

    /**
     * Limited play: how often each Methuselah may use a discard phase action to shuffle the library cards of their ash heap into their library (VEKN tournament rules
     * 7.2.2); 0, the default, for a game without. Who has one left has not exhausted their library and can't withdraw. Said before the game begins.
     */
    public Game recursions(int each) {
        recursions = each;
        players.forEach(p -> p.recursions = each);
        return this;
    }

    /** What each began with. */
    public int recursions() {
        return recursions;
    }

    /** Turns pleas for rescues across the table on (off by default; docs/design.md, Bots → Bargains). */
    public Game pleas(boolean on) {
        pleas = on;
        return this;
    }

    /** Actions to be repeated by another minion as they end (Massassi's Honor): {action id, minion, card}. */
    List<int[]> repeats = new ArrayList<>();
    /** Their tasks, due at the next step boundary. */
    List<RepeatTask> repeatDue = new ArrayList<>();

    ActionState startAction(int acting, String kind, int target) {
        action = new ActionState(nextActionId++, acting, controller(acting), kind, target);
        action.actingReady = card(acting).zone == Zone.READY;
        action.edgeOrVpAtStart = edge == action.actingSeat || players.get(action.actingSeat).vp.compareTo(Vp.ONE) >= 0;
        if (kind.equals("bleed") && target >= 0) {
            Bargains.breach(this, action.actingSeat, Bargains.NO_BLEED, target);
        }
        return action;
    }

    /** Modifiers of the action expire with it (Rulebook p. 26). */
    void endAction() {
        gainCutFor = -1; // a replaced gain left unread ends with the action
        gainCutAmount = 0;
        int id = action.id;
        presetRange = -1;
        // "after this action, the chosen Osebo must attempt the same action" (Massassi's Honor)
        for (int[] r : List.copyOf(repeats)) {
            if (r[0] == id) {
                repeats.remove(r);
                repeatDue.add(new RepeatTask(r[1], r[2], action.key)); // pushed at the next step boundary
            }
        }
        release("end_of_action", id);
        release("after_action", id);
        modifiers.removeIf(m -> m.action() == id);
        uses.removeIf(k -> k.startsWith("action:" + id + ":"));
        triggers.removeIf(t -> t.action() == id);
        pendingManeuvers.removeIf(m -> m[2] == id);
        lastAction = action;
        action = null;
        referendum = null;
        if (lasting.removeIf(l -> !l.alive(this))) {
            handsDirty = true;
        }
        endTemporaryControl(CardInstance.END_OF_NEXT_ACTION, id); // "until the end of the next action" (Spirit Marionette)
    }
}
