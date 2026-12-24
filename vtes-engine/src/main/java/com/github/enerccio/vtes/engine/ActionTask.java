package com.github.enerccio.vtes.engine;

import com.github.enerccio.vtes.cards.CardType;
import com.github.enerccio.vtes.cards.DisciplineLevel;
import com.github.enerccio.vtes.dsl.ir.Ir;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * An action (Rulebook pp. 25-26). Announce: choose the action card's targets, lock the acting minion, set the card
 * aside and replace it. Then the block states: A (no block attempt: cards under sequencing, then each eligible
 * Methuselah declares a block or passes, a pass being final for the action unless the target changes), B (a block
 * attempt: stealth against intercept, each side adding only when needed), C (blocks declined by all: cards under
 * sequencing). Then resolution: the action card's cost is paid and its effect runs; or, if blocked, the card is burned,
 * the blocker locks and combat begins.
 * <p>
 * Sequencing (p. 8): the acting Methuselah first; then the target of a directed action, or the prey then the predator
 * of an undirected one; then the others clockwise; any card played gives the impulse back to the acting Methuselah.
 * Directed actions can be blocked only by the target; undirected ones by the prey, then the predator (p. 25). A bleed
 * burns the target's pool by the bleed amount; 1 or more is a successful bleed, giving the Edge (p. 20). Hunt (+1
 * stealth, +1 blood, p. 21) and equip (+1 stealth, the card goes on the minion, p. 21).
 */
final class ActionTask extends Task {

    private enum State {
        TARGETS, ANNOUNCE, AS_PLAYED, ANNOUNCED, A_IMPULSE, A_BLOCKERS, B, C_IMPULSE, WOULD_SUCCEED, RESOLVE, RESOLVED, AFTER, BLOCKED_TRIGGERS,
        BLOCKED_WINDOW, BLOCKED, AFTER_COMBAT_WINDOW, AFTER_COMBAT, END
    }

    /** Not final: the acting minion may change (Mask of a Thousand Faces, take_over_action); read from the state. */
    private int acting;
    private final String kind;
    private final int target;
    /** The action card, -1 for a basic action; for an ability that is an action, the card in play that has it. */
    private final int card;
    /** The action card's mode, or the ability's index. */
    private final int mode;
    /** An ability of a card in play (Pentex(TM) Subversion's burn action), not an action card. */
    private final boolean ability;
    /** The ability is of equipment that the acting minion bore as the action was announced: not when another minion acts to steal it (Shaal Fragment). */
    private boolean fromBorne;
    /** The vampire in torpor of a rescue or diablerise action, -1 for none. */
    private final int victim;
    /** An action ended as failed goes on to its after-resolution window (G00157). */
    private boolean failedOpen;
    private State state;
    private Map<String, Object> env = Map.of();
    /** The cost reduction settled as the action was announced (a card affordable only with it), for the payment. */
    private boolean preReduced;
    private boolean capture;
    private int preBlood;
    private int prePool;
    private int targetIndex;
    /** Index into the sequencing order of who has the impulse. */
    private int impulse;
    /** The action's own "after resolution" effects not resolved yet (immutable: tasks are copied shallowly). */
    private List<Game.Trigger> afterEffects = List.of();
    /** The acting minion's bleed and political action records before this action, restored if it is cancelled. */
    private int prevBled;
    private int prevPolitical;
    /** The paying_cost window of the action card has been offered. */
    private boolean costAsked;
    /** The basic hunt's blood_would_gain window was opened (GainWindow). */
    private boolean gainAsked;
    /** In state B, the side the block attempt already favours has passed on its "as a block is attempted" cards. */
    private boolean attemptPassed;
    /**
     * State B under sequencing (Rulebook p. 26): once the acting Methuselah has passed with the block about to succeed,
     * the blocker's Methuselah may still play reactions (a minion locking itself fails its attempt, G00136).
     */
    private boolean stealthPassed;
    private boolean bReactPassed;
    /** The blocker, if it was already locked as it attempted the block (a card that lets a locked minion block). */
    private int lockedAtAttempt = -1;
    /** The acting Methuselah passed in the "bleed would be successful" window. */
    private boolean wouldPassed;
    /** The bled Methuselah has passed on the reactions usable as the bleed is about to succeed (Strix [STR]). */
    private boolean wouldReactPassed;
    /** The X of an action card with a cost of X (Chain of Command), chosen as it is announced; -1 for none. */
    private int x = -1;

    /** The same action, with its X chosen. */
    ActionTask withX(int x) {
        this.x = x;
        return this;
    }

    /** The same action of an ability, whose card is asked now whether the acting minion bears it. */
    ActionTask ofBorne(Game g) {
        fromBorne = ability && g.card(card).zone == Zone.ON_CARD && g.card(card).host == acting;
        return this;
    }

    /** A basic action: bleed (target: the prey), hunt or leave torpor. */
    ActionTask(int acting, String kind, int target) {
        this(acting, kind, target, -1, 0, false, -1);
    }

    /** A basic action aimed at a vampire in torpor: rescue or diablerise, directed at its controller if not yours. */
    static ActionTask atVictim(Game g, int acting, String kind, int victim) {
        return new ActionTask(acting, kind, victimTarget(g, acting, victim), -1, 0, false, victim);
    }

    /**
     * The equip action from another minion you control (Rulebook p. 21): no cost, undirected, +1 stealth; the
     * equipment, named as the action is announced, moves to the acting minion only if the action succeeds.
     */
    static ActionTask equipFrom(int acting, int equipment) {
        return new ActionTask(acting, "equip", -1, -1, 0, false, equipment);
    }

    /** Directed at the vampire's controller when it is another Methuselah's (Rulebook p. 23), else undirected. */
    static int victimTarget(Game g, int acting, int victim) {
        int seat = g.controller(victim);
        return seat == g.controller(acting) ? -1 : seat;
    }

    /** What counts as the same basic action (p. 24, RTR 19950509): its kind and its target. */
    static String basicKey(String kind, int target, int victim) {
        return "basic:" + kind + ":" + target + (victim >= 0 ? ":" + victim : "");
    }

    ActionTask(int acting, String kind, int target, int card, int mode) {
        this(acting, kind, target, card, mode, false, -1);
    }

    ActionTask(int acting, String kind, int target, int card, int mode, boolean ability) {
        this(acting, kind, target, card, mode, ability, -1);
    }

    private ActionTask(int acting, String kind, int target, int card, int mode, boolean ability, int victim) {
        this.victim = victim;
        this.acting = acting;
        this.kind = kind;
        this.target = target;
        this.card = card;
        this.mode = mode;
        this.ability = ability;
        this.state = card >= 0 ? State.TARGETS : State.ANNOUNCE;
    }

    /** Which mode of the card this action is: its Discipline level and what it does (Deep Song: bleed or enter combat). */
    /**
     * The action begins to resolve, successful or blocked: after the last window of reactions, before its effects or
     * the block's lock and combat ("before action resolution", Forced Awakening, LSJ 19990421). Only the action's own
     * delayed triggers hear it.
     */
    private static void resolving(Game g) {
        g.fire("action_resolving", Map.of("action", new Eval.ActionRef()));
    }

    private String modeNote(Game g) {
        Ir.ModeProgram m = g.program(card).modes().get(mode);
        String sel = String.join("", m.selector().disciplines().stream().map(DisciplineLevel::toString).toList());
        Ir.Act act = m.play() == null ? null : m.play().act();
        String does = act == null ? "" : act.kind().equals("other")
                ? (m.play().effect() == null ? "" : EffectTask.describe(m.play().effect())) : act.kind();
        return (sel.isEmpty() ? "" : " " + sel) + (does.isEmpty() ? "" : " (" + does + ")");
    }

    /** The action card's replacement is still to be drawn (after its "as played" window): the hand rule waits for it. */
    /** Who played the action card now in its "as played" window. */
    private int owedSeat = -1;

    boolean replacementOwed(int s) {
        return state == State.AS_PLAYED && s == owedSeat;
    }

    /** What the table shows of the action: the card it is played with and its targets (a Methuselah, a minion, a card). */
    private void recordAims(Game g, ActionState a, int at) {
        if (card >= 0) {
            a.play(new ActionState.Played(card, g.controller(acting), acting, ability ? "ability" : "action"));
            if (!ability) {
                a.useDisciplines(acting, g.program(card), mode);
            }
        }
        if (at >= 0) {
            a.aim(new ActionState.Aim("seat", at, -1));
        }
        if (victim >= 0) {
            a.aim(new ActionState.Aim("card", -1, victim));
        }
        if (card >= 0 && play(g) != null) {
            for (Ir.Target t : targets(g)) {
                Object o = env.get(t.name());
                if (o instanceof Eval.CardRef r) {
                    a.aim(new ActionState.Aim("card", -1, r.iid()));
                } else if (o instanceof Eval.Meth m && m.seat() != at) {
                    a.aim(new ActionState.Aim("seat", m.seat(), -1));
                } else if (o instanceof String clan && t.type() == com.github.enerccio.vtes.dsl.catalog.Type.CLAN) {
                    a.namedClan = clan; // "choose a clan" as the action is announced (Condemn the Sins of the Father)
                }
            }
        }
    }

    private Ir.Play play(Game g) {
        return ability ? Abilities.ability(g, card, mode).play() : g.program(card).modes().get(mode).play();
    }

    /** "Directed at m" (Kindred Spirits), then the action card's targets. */
    private List<Ir.Target> targets(Game g) {
        Ir.Play p = play(g);
        if (p == null) {
            return List.of();
        }
        // the target Methuselah first, so the card's targets may be chosen among theirs (Distraction [CEL])
        List<Ir.Target> out = new ArrayList<>();
        if (p.act() != null && p.act().at() != null) {
            out.add(p.act().at());
        }
        out.addAll(p.targets());
        return out;
    }

    @Override
    protected Step step(Game g) {
        if (capture) {
            capture = false;
            preBlood = g.reducedBlood;
            prePool = g.reducedPool;
            g.reducedBlood = 0;
            g.reducedPool = 0;
        }
        ActionState a = g.action;
        if (a != null && a.acting != acting && a.acting >= 0) {
            acting = a.acting; // taken over (Mask of a Thousand Faces)
        }
        if (a != null && a.endAfterCombat && !a.ended && g.combat == null) {
            a.ended = true; // the combat Ensconced started is over: the action ends, failed
            g.log("the action ends");
        }
        if (a != null && a.retargeted) {
            a.retargeted = false;
            a.aims = a.aims.stream().filter(x -> !x.kind().equals("seat")).toList(); // a target change: aimed elsewhere now
            if (a.target >= 0) {
                a.aim(new ActionState.Aim("seat", a.target, -1));
            }
            a.passed = List.of();
            impulse = 0;
            state = State.A_IMPULSE;
        }
        if (a != null && a.blockFailed) {
            a.blockFailed = false;
            if (!a.ended && a.blocked) {
                // a successful block made to fail before its resolution (Psychomachia [dai]): no lock, no combat; the
                // burned action card comes back to be set aside again, as for Form of Mist
                if (cardBack(g)) {
                    g.log(g.name(a.blocker) + "'s block fails");
                    a.blocked = false;
                    blockFailed(g, a);
                    a.blocker = -1;
                    impulse = 0;
                    state = State.A_IMPULSE;
                } else {
                    g.log(g.name(acting) + "'s action card is no longer in the ash heap: the block stands");
                }
            } else if (!a.ended) {
                g.log(g.name(a.blocker) + "'s block attempt fails");
                blockFailed(g, a);
                a.blocker = -1;
                impulse = 0;
                state = State.A_IMPULSE;
            }
        }
        if (a != null && a.blockDeclared && !a.ended) {
            a.blockDeclared = false; // a card declared the block attempt (Second Tradition): state B
            g.log(g.name(a.blocker) + " attempts to block");
            state = State.B;
            attemptPassed = false;
            stealthPassed = false;
            bReactPassed = false;
            lockedAtAttempt = g.isMinion(a.blocker) && g.card(a.blocker).locked ? a.blocker : -1;
        }
        if (a != null && !a.ended && (g.over || g.players.get(a.actingSeat).ousted)) {
            // the acting Methuselah is ousted (their minion removed with their cards, p. 37): nothing more of the
            // action happens, so no "after resolution" cards (Voter Captivation, RTR 19951110)
            a.ended = true;
        }
        if (a != null && !a.ended && a.blocked && a.actingReady && g.card(a.acting).zone != Zone.READY
                && (state == State.BLOCKED_WINDOW || state == State.BLOCKED)) {
            // the acting minion left the ready region before block resolution (Frozen Object [tem]'s damage sent it
            // to torpor): the action ends at once, and the blocker doesn't lock (RBK resolve-the-action)
            a.ended = true;
            g.log(g.name(a.acting) + " has left the ready region: the action ends");
        }
        if (a != null && a.ended && a.failed && !a.resolved && !failedOpen && state != State.END && !g.over
                && !g.players.get(a.actingSeat).ousted) {
            // an action that fails reached resolution: its after-resolution window still opens (G00157,
            // ANK 20221205: Malkavian Derangement: Alternate Personality)
            failedOpen = true;
            state = State.RESOLVED;
        }
        if (a != null && a.ended && state != State.END && !(failedOpen && (state == State.RESOLVED || state == State.AFTER))) {
            state = State.END; // ended by an effect: no resolution, and no block consequences (p. 26)
            if (!a.resolved && !a.blocked && !a.failed && a.key != null && a.blocks.isEmpty()) {
                // (not once it was blocked and continued: Form of Mist [PRO], ANK 20210124)
                // ended before resolution without a successful block (The Kiss of Ra): effectively cancelled, so the
                // minion may take the same action again (ANK 20211015); it still took an action (ANK 20210124)
                List<String> keys = new ArrayList<>(g.card(acting).actedKeys);
                keys.remove(a.key);
                g.card(acting).actedKeys = List.copyOf(keys);
                g.card(acting).bledTurn = prevBled;
                g.card(acting).politicalTurn = prevPolitical;
            }
        }
        switch (state) {
            case TARGETS -> {
                List<Ir.Target> ts = targets(g);
                if (targetIndex >= ts.size()) {
                    state = State.ANNOUNCE;
                    return AGAIN;
                }
                if (targetIndex == 0) {
                    env = Map.copyOf(baseEnv(g));
                }
                Ir.Target t = ts.get(targetIndex);
                List<Question.Option> options = new ArrayList<>();
                int seat = g.controller(acting);
                for (Object o : Choices.targetCandidates(g, t, env, seat)) {
                    Map<String, Object> e = new HashMap<>(env);
                    e.put(t.name(), o);
                    if (Choices.targetsExist(g, ts, targetIndex + 1, e, seat)) {
                        options.add(Question.Option.of(Choices.id(o), Choices.label(g, o, g.controller(acting))));
                    }
                }
                if (options.isEmpty()) {
                    // the target is gone by the time it is chosen (it was there when the action was offered): the
                    // action is not taken, nothing announced or paid yet
                    g.log(g.name(acting) + ": " + g.name(card) + " has no target any more, no action");
                    return DONE;
                }
                return ask(new Question(g.controller(acting), "action.target", g.name(card) + ": choose " + t.name(),
                        options, false));
            }
            case ANNOUNCE -> {
                int seat = g.controller(acting);
                int at = target;
                if (card >= 0 && play(g) != null && play(g).act() != null && play(g).act().at() != null) {
                    at = ((Eval.Meth) env.get(play(g).act().at().name())).seat();
                    // directed at yourself (Temptation on your own vampire): undirected, blocked by your prey and
                    // predator (Rulebook p. 24, LSJ 20010828)
                    if (at == seat) {
                        at = -1;
                    }
                } else if (card >= 0 && (!ability || target < 0) && play(g) != null && play(g).act() != null
                        && play(g).act().directed() && !kind.equals("bleed")) {
                    // an ability action too (Succubus's steal: directed at the controller of the minion it targets)
                    at = directedAt(g, seat);
                }
                a = g.startAction(acting, kind, at);
                a.card = card;
                a.cardMode = mode;
                a.fromAbility = ability;
                g.actionsThisPhase++;
                a.victim = victim;
                a.key = ability ? "ability:" + card + ":" + mode : card >= 0 ? "card:" + g.card(card).cardId : basicKey(kind, at, victim);
                g.taken(acting, a.key);
                // a basic bleed the minion had to take (Elen Kamjian), read before it locks for the action
                boolean forced = card < 0 && kind.equals("bleed") && MinionPhase.basicBleedOnly(g, acting);
                prevBled = g.card(acting).bledTurn;
                prevPolitical = g.card(acting).politicalTurn;
                if ((ability || card < 0) && !noLock(g, acting, kind)) {
                    g.lock(acting); // an action card locks the minion once it is not cancelled as played
                }
                if (ability && play(g) != null && !play(g).limits().isEmpty()) {
                    // an ability action's "once each turn" is used as it is attempted, blocked or not (Black Forest
                    // Base, LSJ 20091224)
                    Abilities.recordUse(g, play(g).limits(), env, card, -1, seat);
                }
                if (kind.equals("recruit")) {
                    g.card(acting).recruitTurn = g.turnNumber; // Marlena: one recruit ally action each turn
                }
                if (kind.equals("bleed")) {
                    g.card(acting).bledTurn = g.turnNumber;
                    if (forced) {
                        g.card(acting).forcedBledTurn = g.turnNumber;
                    }
                } else if (kind.equals("political")) {
                    g.card(acting).politicalTurn = g.turnNumber;
                    // "only one can be played or called in a game": counted as it is played
                    if (card >= 0 && !ability && play(g) != null && !play(g).limits().isEmpty()) {
                        Abilities.recordUse(g, play(g).limits(), env, -g.program(card).id(), mode, seat);
                    }
                } else if (kind.equals("hunt")) {
                    // it has hunted, successful or not (Thirst, LSJ 20050727)
                    g.card(acting).huntedTurn = g.turnNumber;
                }
                state = State.ANNOUNCED;
                recordAims(g, a, at);
                // "burns 1 additional blood when attempting an action" (Seeds of Corruption): paid as it is announced, an
                // action card's once its "as played" window is over ("if it is not canceled as played": Tainted Vitae)
                if (ability || card < 0) {
                    payAnnounced(g, a);
                }
                // "the card is locked if used to enter combat, even if that action fails" (Mobile HQ, ANK 20221102): its
                // lock is paid as the action is announced
                if (ability && g.program(card).tags().contains("announced_lock") && !g.card(card).locked) {
                    g.lock(card);
                }
                if (ability && play(g) != null && Prims.contains(play(g).cost(), "burn_conviction")) {
                    // "must announce which conviction he burns as part of the terms of the action" (Travis, RTR 20111202)
                    g.push(new NameConviction(acting));
                }
                // "each time the Malkavian takes an action" (Alternate Personality): before anything is played in it
                CardInstance actor = g.card(acting);
                if (actor.actionsTurn != g.turnNumber) {
                    actor.actionsTurn = g.turnNumber;
                    actor.actionsCount = 0;
                }
                actor.actionsCount++;
                // "this vampire gets +1 stealth during their next action this turn" (Tangle Atropos' Hand [TEM])
                if (actor.nextStealthTurn == g.turnNumber && actor.nextStealthOn < 0 && a.id > actor.nextStealthAfter) {
                    actor.nextStealthOn = a.id;
                }
                PlayerState veil = g.player(a.actingSeat);
                if (veil.veilTurn == g.turnNumber && veil.veilActions > 0 && a.id > veil.veilAfter) {
                    veil.veilActions--;
                    a.veiled = true;
                }
                g.actionsThisTurn(g.actionsThisTurn() + 1);
                if (ability || card < 0) {
                    // an action card's, once it is not cancelled as it is played (Waiting Game, ANK 20210124)
                    g.raise("action_taken", a.actingSeat, acting, Map.of("action", new Eval.ActionRef()));
                }
                if (ability) {
                    g.log(g.name(acting) + " takes an action: " + kind + " " + g.name(card) + (at >= 0 ? " (" + g.seatName(at) + ")" : ""));
                    if (env.isEmpty()) {
                        env = Map.copyOf(baseEnv(g));
                    }
                    Map<String, Object> e = new HashMap<>(env);
                    e.put("action", new Eval.ActionRef());
                    env = Map.copyOf(e);
                    if (!CardPlays.empty(play(g).act().modifiers())) {
                        g.push(new EffectTask(play(g).act().modifiers(), env, seat, card));
                    }
                } else if (card >= 0) {
                    // played face up and set aside until the action resolves (p. 25); hidden targets stay unnamed
                    g.log(g.name(acting) + " takes an action with " + g.name(card) + modeNote(g) + (at >= 0 ? " at " + g.seatName(at) : ""));
                    g.card(card).mode = mode;
                    g.move(card, Zone.SET_ASIDE, seat);
                    owedSeat = seat;
                    state = State.AS_PLAYED;
                    // the card's targets, so a card can ask what it is played on (Resilient Mind: played.targets)
                    List<Integer> named = new ArrayList<>();
                    for (Ir.Target t : play(g).targets()) {
                        if (env.get(t.name()) instanceof Eval.CardRef r && r.iid() != acting) {
                            named.add(r.iid());
                        }
                    }
                    g.push(new AsPlayedTask(card, acting, seat, named));
                } else {
                    if (kind.equals("rescue")) {
                        Bargains.rescueTried(g, seat, victim);
                    }
                    g.log(g.name(acting) + switch (kind) {
                        case "bleed" -> " bleeds " + g.seatName(at);
                        case "leave_torpor" -> " tries to leave torpor";
                        case "rescue" -> " tries to rescue " + g.name(victim);
                        case "diablerise" -> " tries to diablerise " + g.name(victim);
                        case "redlist" -> " tries to enter combat with " + g.name(victim) + " (Red List)";
                        case "anarch" -> " tries to become Anarch";
                        case "burnimbued" -> " tries to burn the incapacitated " + g.name(victim);
                        case "equip" -> " tries to take " + g.name(victim) + " from " + g.name(g.card(victim).host);
                        default -> " " + kind + "s";
                    });
                }
                return AGAIN;
            }
            case AS_PLAYED -> {
                int seat = a.actingSeat;
                Game.AsPlayed f = g.lastAsPlayed;
                if (f != null && f.card() == card && f.cancelled()) {
                    // a cancelled action card: the minion does not lock, pays nothing, and may play it again (p. 16)
                    List<String> keys = new ArrayList<>(g.card(acting).actedKeys);
                    keys.remove(a.key);
                    g.card(acting).actedKeys = List.copyOf(keys);
                    g.card(acting).bledTurn = prevBled;
                    g.card(acting).politicalTurn = prevPolitical;
                    g.actionsThisPhase--;
                    g.cancelledActions++;
                    if (a.veiled) {
                        // not one of Veil the Legions' next X actions (LSJ 20070526: not after Direct Intervention)
                        g.player(seat).veilActions++;
                        a.veiled = false;
                    }
                    g.move(card, Zone.ASH_HEAP, g.card(card).owner);
                    g.replace(seat, card, -1, null, env);
                    g.raise("card_played", -1, card, Map.of("played", new Eval.CardRef(card)));
                    a.ended = true;
                    state = State.END;
                    return AGAIN;
                }
                if (!noLock(g, acting, kind)) {
                    g.lock(acting);
                }
                g.raise("action_taken", a.actingSeat, acting, Map.of("action", new Eval.ActionRef()));
                payAnnounced(g, a);
                state = State.ANNOUNCED;
                if (env.isEmpty()) {
                    env = Map.copyOf(baseEnv(g));
                }
                Map<String, Object> e = new HashMap<>(env);
                e.put("action", new Eval.ActionRef());
                env = Map.copyOf(e);
                Ir.Act act = play(g) == null ? null : play(g).act();
                if (act != null && !CardPlays.empty(act.modifiers())) {
                    g.push(new EffectTask(act.modifiers(), env, seat, card));
                }
                g.raise("card_played", -1, card, Map.of("played", new Eval.CardRef(card)));
                Ir.TimingUse until = play(g) == null ? null : play(g).replaceUntil();
                if (until == null) {
                    g.replacePlayed(seat, card, acting, null, env);
                } else {
                    g.replace(seat, card, acting, until, env);
                }
                int[] owed = cost(g);
                if (owed[0] > g.card(acting).counters || owed[1] > g.player(seat).pool
                        || owed[0] + owed[1] > 0 && g.announcedReduction(seat, card, acting)) {
                    // played only thanks to a cost reduction (The Shard): it is used now, as the action is announced
                    // (LSJ 20090705), and its result kept for the payment (not if the card is cancelled as played)
                    preReduced = true;
                    capture = true;
                    g.reducedPool = 0;
                    g.reducedBlood = 0;
                    g.push(new CostWindow(seat, card, owed[0], owed[1], acting));
                }
                return AGAIN;
            }
            case BLOCKED_TRIGGERS -> {
                // "if this action is blocked" (Mirror Walk) and "if they block" (Spirit's Touch), before block resolution
                state = State.BLOCKED_WINDOW;
                impulse = 0;
                Map<String, Object> b = Map.of("blocker", new Eval.CardRef(a.blocker), "action", new Eval.ActionRef());
                g.fire("blocked_before_resolution", b);
                g.fire("blocked", b);
                // and the cards in play that hear a block (Spleen: "if blocked by an older vampire ... before block resolution")
                g.raise("blocked", -1, a.acting, b);
                if ("bleed".equals(a.kind)) {
                    g.player(a.actingSeat).bleedsBlocked++;
                }
                return AGAIN;
            }
            case ANNOUNCED, A_IMPULSE, C_IMPULSE, AFTER, BLOCKED_WINDOW, AFTER_COMBAT_WINDOW -> {
                // still so after resolution of an unblocked action ("after blocks are declined": Ophidian Gaze [PRE][SER]
                // on Voter Captivation, ANK 20180909)
                a.blocksDeclined = state == State.C_IMPULSE || state == State.AFTER && a.blocker < 0;
                // cards and effects used "as the action is announced" come before the others (Rulebook p. 24)
                List<Integer> order = order(g, a);
                while (impulse < order.size()) {
                    int seat = order.get(impulse);
                    CardPlays.Window w = switch (state) {
                        case ANNOUNCED -> impulse == 0 ? CardPlays.Window.ANNOUNCED : CardPlays.Window.ANNOUNCED_REACT;
                        case A_IMPULSE -> impulse == 0 ? CardPlays.Window.ACTING : CardPlays.Window.REACT;
                        case AFTER -> CardPlays.Window.AFTER;
                        case AFTER_COMBAT_WINDOW -> CardPlays.Window.AFTER_COMBAT;
                        case BLOCKED_WINDOW -> impulse == 0 ? CardPlays.Window.BLOCKED : CardPlays.Window.BLOCKED_REACT;
                        default -> impulse == 0 ? CardPlays.Window.BLOCKS_DECLINED : CardPlays.Window.REACT_DECLINED;
                    };
                    List<Question.Option> options = options(g, seat, w);
                    if (state == State.AFTER && impulse == 0 && afterEffects.size() == 1 && options.isEmpty()) {
                        // nothing for the acting Methuselah to play now: its one effect resolves first
                        fireAfter(g);
                        return AGAIN;
                    }
                    if (state == State.AFTER && impulse == 0 && (!options.isEmpty() || afterEffects.size() > 1)) {
                        // the acting Methuselah orders the effects after resolution, against cards and against each other
                        // (Day Operation and Force of Will, LSJ 20040120-2)
                        for (int i = 0; i < afterEffects.size(); i++) {
                            Game.Trigger t = afterEffects.get(i);
                            options.add(Question.Option.of("after:" + i, "resolve the effect of " + g.name(t.source())));
                        }
                    }
                    if (!options.isEmpty()) {
                        options.add(Question.Option.pass("pass"));
                        String kindName = state == State.ANNOUNCED ? "action.announced"
                                : state == State.AFTER ? "action.after"
                                : state == State.BLOCKED_WINDOW ? "action.blocked"
                                : state == State.AFTER_COMBAT_WINDOW ? "action.after_combat"
                                : impulse == 0 ? "action.modifiers" : "action.reactions";
                        return ask(new Question(seat, kindName, "Play cards during the action", options, false));
                    }
                    impulse++;
                }
                impulse = 0;
                if (state == State.AFTER && !afterEffects.isEmpty()) {
                    fireAfter(g); // the acting Methuselah left them for after the cards
                    state = State.END;
                    return AGAIN;
                }
                state = switch (state) {
                    case ANNOUNCED -> State.A_IMPULSE;
                    case A_IMPULSE -> State.A_BLOCKERS;
                    case AFTER -> State.END;
                    case BLOCKED_WINDOW -> State.BLOCKED;
                    case AFTER_COMBAT_WINDOW -> State.AFTER_COMBAT;
                    default -> kind.equals("bleed") ? State.WOULD_SUCCEED : State.RESOLVE;
                };
                if (state == State.RESOLVE || state == State.BLOCKED) {
                    resolving(g);
                }
                return AGAIN;
            }
            case WOULD_SUCCEED -> {
                // "only usable if a bleed would be successful": once the others have declined to block and to play
                // reactions, for the acting Methuselah (Spying Mission [OBF], FAQ p. 50); then "about to be successful"
                // (its +2 on the next bleed); nothing else is played before resolution (LSJ 19980105)
                boolean succeeds = !a.bleedFailed && g.bleedAmount(acting) >= 1;
                if (succeeds && !wouldPassed) {
                    List<Question.Option> options = options(g, a.actingSeat, CardPlays.Window.BLEED_WOULD_SUCCEED);
                    if (!options.isEmpty()) {
                        options.add(Question.Option.pass("pass"));
                        return ask(new Question(a.actingSeat, "action.would_succeed", "The bleed would be successful",
                                options, false));
                    }
                }
                // then the bled Methuselah's reactions "when a bleed against you is about to be successful" (Strix [STR])
                if (succeeds && !wouldReactPassed && a.target >= 0 && a.target < g.players.size() && a.target != a.actingSeat
                        && !g.player(a.target).ousted()) {
                    List<Question.Option> options = options(g, a.target, CardPlays.Window.BLEED_WOULD_SUCCEED);
                    if (!options.isEmpty()) {
                        options.add(Question.Option.pass("pass"));
                        return ask(new Question(a.target, "action.would_succeed_react", "The bleed would be successful",
                                options, false));
                    }
                }
                state = State.RESOLVE;
                resolving(g);
                if (succeeds) {
                    g.raise("bleed_about_to_succeed", -1, acting, Map.of("action", new Eval.ActionRef()));
                }
                return AGAIN;
            }
            case A_BLOCKERS -> {
                List<Integer> normal = eligible(g, a);
                for (int m : blockerSeats(g, a)) {
                    if (a.passed.contains(m)) {
                        continue;
                    }
                    List<Question.Option> options = new ArrayList<>();
                    for (int b : g.mayReact(m)) {
                        // beside the normal blockers, only the minions a card lets block (Madness Network's Malkavians)
                        if (!normal.contains(m) && !extraBlocker(g, a, b)) {
                            continue;
                        }
                        if (!Statics.cannotBlock(g, b) && !Statics.cannotBeBlocked(g, acting, kind, b)) {
                            options.add(Question.Option.of("block:" + b, g.name(b) + " blocks"));
                        }
                    }
                    // a card in play that blocks as a vampire an action directed at its controller, locked or not
                    // (Unleash Hell's Fury, LSJ 20100210)
                    if (a.target == m) {
                        for (Statics.Effect e : Statics.of(g, "blocks_as_vampire")) {
                            int b = e.minion();
                            // the same minion for every attempt, so Elder Impersonation's "cannot attempt to block
                            // this action again" holds it too (LSJ 20100210)
                            if (g.controller(b) == m && g.inPlayNow(b) && !Statics.cannotBlock(g, b)
                                    && !Statics.cannotBeBlocked(g, acting, kind, b)) {
                                options.add(Question.Option.of("block:" + b, g.name(b) + " blocks"));
                            }
                        }
                    }
                    if (options.isEmpty()) {
                        a.passed = append(a.passed, m);
                        continue;
                    }
                    options.add(Question.Option.pass("no block"));
                    return ask(new Question(m, "action.block", g.name(acting) + (kind.equals("other") ? " acts"
                            : " " + kind.replace('_', ' ') + "s"), options, false));
                }
                state = State.C_IMPULSE;
                impulse = 0;
                return AGAIN;
            }
            case B -> {
                if (g.controller(a.blocker) == a.actingSeat) {
                    // the blocker taken by the acting Methuselah (Puppet Master): the attempt is no longer legal and
                    // fails (G00108, LSJ 20080326)
                    resolveBlock(g, a, false);
                    return AGAIN;
                }
                // a block cost made after the attempt was declared (Tenebrous Form [OBT]): the blocker pays it or
                // resigns its attempt, paying nothing (G00088, LSJ 20031121-2)
                if (g.isMinion(a.blocker) && Statics.blockCost(g, acting, a.blocker) > a.blockCostPaid) {
                    int more = Statics.blockCost(g, acting, a.blocker) - a.blockCostPaid;
                    List<Question.Option> opts = new ArrayList<>();
                    if (g.card(a.blocker).counters >= more) {
                        opts.add(Question.Option.of("blockcost:pay", g.name(a.blocker) + " burns " + more
                                + (g.isVampire(a.blocker) ? " blood" : " life") + " to go on blocking"));
                    }
                    opts.add(Question.Option.of("blockcost:resign", g.name(a.blocker) + " resigns the block attempt"));
                    return ask(new Question(g.controller(a.blocker), "block.cost", "A block cost was added", opts, false));
                }
                boolean wouldBlock = g.intercept(a.blocker) >= g.stealth(acting);
                if (!attemptPassed) {
                    // cards "only usable when a minion attempts to block" (The Kiss of Ra) for the side the attempt
                    // already favours: it needs no stealth or intercept, but may still use them (Rulebook p. 34: a
                    // vampire leaving torpor plays action modifiers during its action)
                    int other = wouldBlock ? g.controller(a.blocker) : a.actingSeat;
                    List<Question.Option> attempt = options(g, other, CardPlays.Window.ATTEMPT);
                    if (!attempt.isEmpty()) {
                        attempt.add(Question.Option.pass("pass"));
                        return ask(new Question(other, "block.attempt", g.name(a.blocker) + " attempts to block "
                                + g.name(acting), attempt, false));
                    }
                    attemptPassed = true;
                }
                int seat = wouldBlock ? a.actingSeat : g.controller(a.blocker);
                List<Question.Option> options = wouldBlock && stealthPassed ? new ArrayList<>() : options(g, seat,
                        wouldBlock ? CardPlays.Window.STEALTH : CardPlays.Window.INTERCEPT);
                if (options.isEmpty() && wouldBlock && !bReactPassed) {
                    // the acting Methuselah is done: the blocker's Methuselah has the impulse (p. 8) and may play a
                    // reaction other than a target change, which state B forbids (p. 26)
                    int bseat = g.controller(a.blocker);
                    List<Question.Option> react = new ArrayList<>();
                    for (CardPlays.Play p : CardPlays.legal(g, bseat, CardPlays.Window.REACT)) {
                        if (CardRegistry.is(g.program(p.card()), CardType.REACTION)
                                && !Prims.contains(g.program(p.card()).modes().get(p.mode()).play().effect(), "change_target")
                                && !Prims.contains(g.program(p.card()).modes().get(p.mode()).play().effect(), "intercept")) {
                            react.addAll(CardPlays.options(g, List.of(p)));
                        }
                    }
                    bReactPassed = true;
                    if (!react.isEmpty()) {
                        react.add(Question.Option.pass("pass"));
                        return ask(new Question(bseat, "block.react", g.name(a.blocker) + " attempts to block "
                                + g.name(acting), react, false));
                    }
                }
                if (options.isEmpty()) {
                    resolveBlock(g, a, wouldBlock);
                    return AGAIN;
                }
                options.add(Question.Option.pass("pass"));
                String prompt = g.name(a.blocker) + " blocks " + g.name(acting) + ": stealth " + g.stealth(acting)
                        + ", intercept " + g.intercept(a.blocker);
                return ask(new Question(seat, wouldBlock ? "block.stealth" : "block.intercept", prompt, options, false));
            }
            case RESOLVE -> {
                if (card >= 0 && !ability && !costAsked) {
                    // its cost is paid now (p. 25): the paying_cost window first (The Shard)
                    costAsked = true;
                    int[] cost = cost(g);
                    g.reducedPool = 0;
                    g.reducedBlood = 0;
                    if (preReduced) {
                        g.reducedBlood = preBlood; // settled as the action was announced
                        g.reducedPool = prePool;
                    } else if (cost[0] + cost[1] > 0) {
                        g.push(new CostWindow(a.actingSeat, card, cost[0], cost[1], acting));
                        return AGAIN;
                    }
                }
                if (card < 0 && kind.equals("hunt") && !gainAsked) {
                    // the basic hunt would gain blood: its replacements first (Final Loosening [aus])
                    gainAsked = true;
                    int gain = 1 + Statics.minionTotal(g, "hunt_bonus", acting);
                    if (!Statics.has(g, "no_hunt_blood", acting) && GainWindow.applies(g, acting, gain)) {
                        g.push(new GainWindow(acting, gain, false));
                        return AGAIN;
                    }
                }
                state = State.RESOLVED;
                // "actions directed at him cost 1 additional pool" (Ambrosio Luis Monçada): another Methuselah's directed
                // action naming the minion among its targets, paid with the action's cost (LSJ 20030214-2)
                int surcharge = 0;
                int bloodSurcharge = 0; // in blood, paid by the acting minion (Étienne Fauberge)
                if (a.directed()) {
                    for (Statics.Effect e : Statics.of(g, "directed_action_cost")) {
                        if (e.value() != null && g.isVampire(a.acting) && g.clans(a.acting).contains(String.valueOf(e.value()))) {
                            continue; // "unless the acting vampire is a Nosferatu" (except_clan)
                        }
                        if (g.controller(e.minion()) != a.actingSeat && a.targetsMinionOf(g, g.controller(e.minion()), -1)
                                && a.aims().stream().anyMatch(x -> x.card() == e.minion())) {
                            if ("monster_life".equals(e.by()) && !Eval.monster(g, a.acting)) {
                                continue; // "cost monsters an additional blood or life" (Lock)
                            }
                            if ("younger_allies".equals(e.cardName()) && !(g.isAlly(a.acting)
                                    || g.isVampire(a.acting) && g.capacity(a.acting) < g.capacity(e.minion()))) {
                                continue; // "allies and younger vampires must burn 1 blood or life" (Transcendent Laibon)
                            }
                            if (e.by() != null) {
                                bloodSurcharge += e.amount();
                            } else {
                                surcharge += e.amount();
                            }
                        }
                    }
                }
                if (surcharge > 0) {
                    g.burnPool(a.actingSeat, surcharge, "action directed at a minion that costs more");
                }
                if (bloodSurcharge > 0) {
                    CardInstance m = g.card(a.acting);
                    int paid = Math.min(bloodSurcharge, m.counters);
                    m.counters -= paid;
                    g.log(g.name(a.acting) + " pays " + paid + (g.isVampire(a.acting) ? " blood" : " life")
                            + ": the action is directed at a minion that costs more");
                    if (!g.isVampire(a.acting) && m.counters <= 0) {
                        g.burnAtNoLife(a.acting);
                    }
                }
                // "bleed actions cost Marciana 1 additional blood", paid as the action succeeds (Rulebook p. 25)
                int extra = Torpor.kindCost(g, a.acting, a.kind) + (a.directed() ? Torpor.kindCost(g, a.acting, "directed") : 0)
                        // "Other non-hunt actions cost her an additional blood" (Black Annis): not her own ability's action
                        + (a.kind.equals("hunt") || a.card == a.acting ? 0 : Torpor.kindCost(g, a.acting, "non_hunt"));
                // "costs an additional blood or life" for any action (Blood Cult Awareness Network; Torpid Blood's actions
                // of vampires in torpor): leave torpor pays it with its own 2 blood
                if (!a.kind.equals("leave_torpor")) {
                    extra += Torpor.actionCost(g, a.acting);
                }
                // "actions to burn a location you control cost 1 additional blood" (Hiram "Hide" DeVries)
                for (Statics.Effect e : Statics.of(g, "location_burn_cost")) {
                    if (a.aims().stream().anyMatch(x -> x.card() >= 0 && g.inPlayNow(x.card())
                            && g.program(x.card()).tags().contains("location") && g.controller(x.card()) == e.player())) {
                        extra += e.amount();
                    }
                }
                int extraPool = a.kind.equals("hunt") ? 0 : Torpor.kindCost(g, a.acting, "non_hunt_pool");
                if (extraPool > 0) {
                    g.burnPool(a.actingSeat, extraPool, g.name(a.acting) + "'s non-hunt action");
                }
                if (extra > 0) {
                    CardInstance m = g.card(a.acting);
                    int paid = Math.min(extra, m.counters);
                    m.counters -= paid;
                    g.log(g.name(a.acting) + " pays " + paid + " blood for the " + a.kind + " action");
                }
                resolve(g, a);
                return AGAIN;
            }
            case RESOLVED -> {
                if (a == null) {
                    return DONE; // the action ended as it resolved (its acting Methuselah ousted, RTR 19951110)
                }
                // after resolution (of a successful action, its referendum included; of a blocked one, after its
                // combat): "after action resolution" triggers (Forced March [CEL]), then the window for cards usable
                // "after resolution" (Voter Captivation, Freak Drive)
                // The action's own "after resolution" effects (Force of Will's damage) wait in that window: the acting
                // Methuselah may resolve them before or after the cards (LSJ 20010715), and in any order
                // (LSJ 20040120-2); whatever is left resolves as the window closes.
                a.resolved = true;
                if (!a.blocked && !a.ended) {
                    g.card(a.acting).successTurn = g.turnNumber;
                }
                // the action card is set aside "until the action resolves" (Rulebook p. 25): in the ash heap for the
                // window after resolution (Echo of Harmonies [MEL] takes it from there, LSJ 20050804)
                if (card >= 0 && !ability && g.card(card).zone == Zone.SET_ASIDE) {
                    g.move(card, Zone.ASH_HEAP, g.card(card).owner);
                }
                state = State.AFTER;
                impulse = 0;
                List<Game.Trigger> after = new ArrayList<>(g.due("action_resolved"));
                // cards in play that answer it (Infernal Servitor: "after it performs a successful action"), ordered by
                // the acting Methuselah with the action's own (The Damned, ANK 20180206)
                int queued = g.queued.size();
                g.raise("action_resolved", -1, a.acting, Map.of("action", new Eval.ActionRef()));
                List<Game.Firing> raised = new ArrayList<>(g.queued.subList(queued, g.queued.size()));
                g.queued.subList(queued, g.queued.size()).clear();
                for (Game.Firing f : raised) {
                    after.add(new Game.Trigger("action_resolved", null, f.body(), f.env(), f.seat(), f.card(), a.id));
                }
                afterEffects = List.copyOf(after);
                return AGAIN;
            }
            case BLOCKED -> {
                // the block resolves: the blocker locks and enters combat, both at once (p. 26)
                state = State.RESOLVED;
                a.beforeBlockResolution = false;
                if (!g.isMinion(a.blocker)) {
                    // a card blocking as a vampire (Unleash Hell's Fury): no lock, no combat; its "if successful" has
                    // burned it already
                    g.log(g.name(acting) + "'s action is blocked, with no combat");
                    return AGAIN;
                }
                // "does not lock when she successfully blocks a vampire with a capacity below 4" (Justine)
                if (!Statics.has(g, "no_block_lock", a.blocker)) {
                    g.lock(a.blocker);
                }
                if (a.noCombat && (kind.equals("leave_torpor") || a.torporBlock)) {
                    // the block resolved instead (Blood Brother Ambush by a vampire leaving torpor): no diablerie
                    // chance for the blocker (RTR 20010711)
                    g.log(g.name(acting) + "'s action is blocked, with no diablerie");
                    if (a.blockCombat != null) {
                        int[] pair = a.blockCombat;
                        a.blockCombat = null;
                        state = State.AFTER_COMBAT_WINDOW;
                        impulse = 0;
                        if (g.card(pair[0]).zone == Zone.READY && g.card(pair[1]).zone == Zone.READY) {
                            g.push(new CombatTask(pair[0], pair[1]));
                        }
                    }
                } else if (kind.equals("leave_torpor") || a.torporBlock) {
                    // no combat with a vampire in torpor; a blocking vampire may diablerise it instead, else the
                    // action fails and no cost is paid (p. 23). The lock stays (ENGINE-CONV-021).
                    if (g.isVampire(a.blocker) && !Statics.has(g, "cannot_diablerise", a.blocker)) {
                        g.push(new Torpor.OfferDiablerie(a.blocker, acting));
                    } else {
                        g.log(g.name(acting) + " stays in torpor");
                    }
                } else if (a.noCombat && a.blockCombat != null) {
                    // the combat that replaced the block's (a slave's), a new combat (ANK 20200115)
                    int[] pair = a.blockCombat;
                    a.blockCombat = null;
                    state = State.AFTER_COMBAT_WINDOW;
                    impulse = 0;
                    if (g.card(pair[0]).zone == Zone.READY && g.card(pair[1]).zone == Zone.READY) {
                        g.push(new CombatTask(pair[0], pair[1]));
                    }
                } else if (a.noCombat) {
                    g.log(g.name(acting) + "'s action is blocked, with no combat");
                } else {
                    state = State.AFTER_COMBAT_WINDOW;
                    impulse = 0;
                    g.push(new CombatTask(acting, a.blocker, true));
                }
                return AGAIN;
            }
            case AFTER_COMBAT -> {
                // "continue the action with +1 stealth as if unblocked" (Form of Mist [PRO]): back to state A, no
                // block on it now; the Methuselahs who declined to block still may not (p. 26), the blocker is locked
                if (a.continueUnblocked && g.card(acting).zone == Zone.READY && !g.over && !cardBack(g)) {
                    a.continueUnblocked = false;
                    g.log(g.name(acting) + "'s action card is no longer in the ash heap: the action can't continue");
                }
                if (a.continueUnblocked && g.card(acting).zone == Zone.READY && !g.over) {
                    a.continueUnblocked = false;
                    a.blocked = false;
                    a.blocker = -1;
                    impulse = 0;
                    state = State.A_IMPULSE;
                    g.log(g.name(acting) + "'s action continues as if unblocked");
                    return AGAIN;
                }
                state = State.RESOLVED;
                return AGAIN;
            }
            case END -> {
                if (a.blocked && !a.resolved) {
                    // blocked, then ended before block resolution (Mirror Walk, Change of Target): the action still
                    // reached resolution, so its "after resolution" damage comes (Force of Will, ANK 20220331)
                    a.resolved = true;
                    g.fire("action_resolved", Map.of("action", new Eval.ActionRef()));
                    g.raise("action_resolved", -1, a.acting, Map.of("action", new Eval.ActionRef()));
                    return AGAIN;
                }
                if ("bleed".equals(a.kind) && !a.bleedSuccessful) {
                    // "has attempted an unsuccessful bleeding action since your last turn" (Donatien)
                    g.player(a.actingSeat).failedBleedTurn = g.turnNumber;
                }
                if (card >= 0 && !ability && g.card(card).zone == Zone.SET_ASIDE) {
                    g.move(card, Zone.ASH_HEAP, g.card(card).owner);
                }
                g.endAction();
                return DONE;
            }
        }
        throw new IllegalStateException(state.toString());
    }

    /** The cards and abilities {@code seat} may use in window {@code w}. */
    private static List<Question.Option> options(Game g, int seat, CardPlays.Window w) {
        List<CardPlays.Play> plays = CardPlays.legal(g, seat, w);
        if ((w == CardPlays.Window.BLOCKS_DECLINED || w == CardPlays.Window.REACT_DECLINED) && g.action != null && g.action.boon) {
            // after a Major Boon only the cards usable "when the bleed would be successful" (LSJ 20090205): no other
            // action modifier or reaction
            plays = plays.stream().filter(p -> !CardRegistry.is(g.program(p.card()), CardType.ACTION_MODIFIER)
                    && !CardRegistry.is(g.program(p.card()), CardType.REACTION)).toList();
        }
        List<Question.Option> out = new ArrayList<>(CardPlays.options(g, plays));
        Abilities.Window aw = switch (w) {
            case ANNOUNCED, ANNOUNCED_REACT -> Abilities.Window.ANNOUNCED;
            case ACTING -> Abilities.Window.ACTING;
            case BLOCKS_DECLINED -> Abilities.Window.BLOCKS_DECLINED;
            case STEALTH -> Abilities.Window.STEALTH;
            case INTERCEPT -> Abilities.Window.INTERCEPT;
            case REACT -> Abilities.Window.REACT;
            case REACT_DECLINED -> Abilities.Window.REACT_DECLINED;
            case POLLING -> Abilities.Window.POLLING;
            case AFTER -> Abilities.Window.AFTER;
            case AFTER_COMBAT -> Abilities.Window.AFTER_COMBAT;
            case BLOCKED, BLOCKED_REACT -> Abilities.Window.BLOCKED;
            case MASTER, DISCARD, AS_PLAYED, ATTEMPT, OUSTING, BEFORE_VOTES, MINION_PHASE,
                 BLOOD_HUNT_BURNS, DIABLERIE_BEGINS, WOULD_BURN, INFLUENCED, VAMPIRE_BURNED, DIABLERIZED, TITLED_LEFT, STRIKE_DECLARED, COMBAT_STEP, COMBAT_REACT, INFLUENCE -> null;
            case BLEED_WOULD_SUCCEED -> Abilities.Window.WOULD_SUCCEED;
            case BLOOD_WOULD_GAIN -> Abilities.Window.WOULD_GAIN;
        };
        if (aw != null) {
            out.addAll(Abilities.options(g, Abilities.legal(g, seat, aw)));
        }
        return out;
    }

    private Map<String, Object> baseEnv(Game g) {
        if (ability) {
            Map<String, Object> e = Abilities.env(g, card, acting);
            e.remove("action");
            e.put("you", new Eval.Meth(g.controller(acting)));
            return e;
        }
        Map<String, Object> e = new HashMap<>();
        e.put("this", new Eval.CardRef(acting));
        e.put("you", new Eval.Meth(g.controller(acting)));
        e.put("self", new Eval.CardRef(card));
        if (x >= 0) {
            e.put("X", x);
        }
        return e;
    }

    @Override
    protected void answer(Game g, Question q, Question.Option chosen) {
        ActionState a = g.action;
        if (state == State.TARGETS) {
            Map<String, Object> e = new HashMap<>(env);
            e.put(targets(g).get(targetIndex).name(), Choices.parse(chosen.id()));
            env = Map.copyOf(e);
            targetIndex++;
            return;
        }
        if (chosen.id().startsWith("play:")) {
            impulse = 0; // a card played gives the impulse back to the acting Methuselah (p. 8)
            g.push(new PlayTask(g, q.seat(), CardPlays.Play.parse(chosen.id())));
            return;
        }
        if (chosen.id().startsWith("after:")) {
            impulse = 0;
            int i = Integer.parseInt(chosen.id().substring("after:".length()));
            Game.Trigger t = afterEffects.get(i);
            List<Game.Trigger> left = new ArrayList<>(afterEffects);
            left.remove(i);
            afterEffects = List.copyOf(left);
            g.run(t, Map.of("action", new Eval.ActionRef()));
            return;
        }
        if (chosen.id().startsWith("use:")) {
            impulse = 0; // so does an effect used
            g.push(new AbilityTask(g, q.seat(), Abilities.Use.parse(chosen.id())));
            return;
        }
        switch (state) {
            case ANNOUNCED, A_IMPULSE, C_IMPULSE, AFTER, BLOCKED_WINDOW, AFTER_COMBAT_WINDOW -> impulse++;
            case WOULD_SUCCEED -> {
                if (q.seat() == a.actingSeat) {
                    wouldPassed = true;
                } else {
                    wouldReactPassed = true;
                }
            }
            case A_BLOCKERS -> {
                if (chosen.pass()) {
                    a.passed = append(a.passed, q.seat());
                } else {
                    a.blocker = Integer.parseInt(chosen.id().split(":")[1]);
                    g.log(g.name(a.blocker) + " attempts to block");
                    Bargains.breach(g, q.seat(), Bargains.NO_BLOCK, a.actingSeat);
                    payBlockCost(g, a);
                    state = State.B;
                    attemptPassed = false;
                    stealthPassed = false;
                    bReactPassed = false;
                    lockedAtAttempt = g.isMinion(a.blocker) && g.card(a.blocker).locked ? a.blocker : -1;
                }
            }
            case B -> {
                if (q.kind().equals("block.cost")) {
                    int more = Statics.blockCost(g, acting, a.blocker) - a.blockCostPaid;
                    if (chosen.id().equals("blockcost:pay")) {
                        g.card(a.blocker).counters -= more;
                        a.blockCostPaid += more;
                        g.log(g.name(a.blocker) + " burns " + more + (g.isVampire(a.blocker) ? " blood" : " life")
                                + " to go on blocking");
                    } else {
                        g.log(g.name(a.blocker) + " resigns the block attempt");
                        a.blockCostPaid = Integer.MAX_VALUE;
                        resolveBlock(g, a, false);
                    }
                } else if (q.kind().equals("block.attempt")) {
                    attemptPassed = true;
                } else if (q.kind().equals("block.react")) {
                    bReactPassed = true; // passed: back to the acting Methuselah, who has passed already
                } else if (q.kind().equals("block.stealth")) {
                    stealthPassed = true;
                } else {
                    resolveBlock(g, a, q.kind().equals("block.stealth"));
                }
            }
            default -> throw new IllegalStateException(state.toString());
        }
    }

    /** The action's own "after resolution" effects left, in the order they were made. */
    private void fireAfter(Game g) {
        List<Game.Trigger> left = afterEffects;
        afterEffects = List.of();
        for (int i = left.size() - 1; i >= 0; i--) { // pushed in reverse, so they run in order
            g.run(left.get(i), Map.of("action", new Eval.ActionRef()));
        }
    }

    /** The stealth a minion has of its own: from its card and the cards on it. */
    static int inherentStealth(Game g, int minion) {
        int n = 0;
        for (Statics.Effect e : Statics.of(g, "stealth")) {
            if (e.minion() == minion && (e.source() == minion || g.card(minion).attached().contains(e.source()))) {
                n += e.amount();
            }
        }
        return n;
    }

    /** Everyone passed in state B: blocked if the blocker's intercept is at least the stealth (p. 26). */
    private void resolveBlock(Game g, ActionState a, boolean blocked) {
        // an effect played during the attempt that this blocker can't block (Daring the Dawn after the attempt): the
        // attempt fails (No Secrets From the Magaji burns, LSJ 20090810)
        if (blocked && g.isMinion(a.blocker) && Statics.cannotBeBlocked(g, acting, a.kind, a.blocker)) {
            blocked = false;
        }
        // a blocker locked during its attempt fails, unless woken earlier in the action (G00136, LSJ 20010702); a card
        // that blocks as a vampire is never locked (Unleash Hell's Fury)
        if (blocked && g.isMinion(a.blocker) && g.card(a.blocker).locked && !a.woken.contains(a.blocker)
                && lockedAtAttempt != a.blocker) {
            g.log(g.name(a.blocker) + " is locked: the block fails");
            blocked = false;
        }
        if (blocked) {
            a.blocked = true;
            java.util.List<Integer> blocks = new java.util.ArrayList<>(a.blocks);
            blocks.add(a.blocker);
            a.blocks = java.util.List.copyOf(blocks);
            g.log(g.name(acting) + " is blocked by " + g.name(a.blocker));
            // a card on the acting minion with an effect on its being blocked (Aching Beauty) is used on the action
            for (int on : g.card(acting).attached()) {
                if (Triggers.has(g, on, "blocked")) {
                    java.util.List<String> used = new java.util.ArrayList<>(a.ownCardsUsed);
                    used.add(g.name(on));
                    a.ownCardsUsed = java.util.List.copyOf(used);
                }
            }
            if (card >= 0 && !ability) {
                g.burn(card); // a blocked action's card is burned (p. 26)
            }
            state = State.BLOCKED_TRIGGERS;
            a.beforeBlockResolution = true;
        } else {
            g.log(g.name(a.blocker) + " fails to block");
            // the acting minion's inherent stealth, if any, was used (Mask of a Thousand Faces, RTR 19980623)
            a.inherentStealthUsed = Math.max(a.inherentStealthUsed, inherentStealth(g, acting));
            blockFailed(g, a);
            a.blocker = -1;
            impulse = 0;
            state = State.A_IMPULSE;
        }
    }

    /**
     * The Methuselahs asked to block: the eligible ones, then any other with a minion that "can attempt to block" an
     * action aimed at a card ("any unlocked Malkavian (in addition to the normally eligible blockers)": Madness Network).
     */
    static List<Integer> blockerSeats(Game g, ActionState a) {
        List<Integer> out = new ArrayList<>(eligible(g, a));
        for (int s : order(g, a)) {
            if (s != a.actingSeat && !out.contains(s) && g.mayReact(s).stream().anyMatch(b -> extraBlocker(g, a, b))) {
                out.add(s);
            }
        }
        return out;
    }

    /** A minion a card lets attempt to block this action beside the normal blockers (may_block_actions_on). */
    static boolean extraBlocker(Game g, ActionState a, int b) {
        // "may attempt to block a vampire controlled by another Methuselah, ignoring the normal prey, predator or target
        // restrictions" (Anneke): only the seating is lifted, as by Eagle's Sight [AUS] (RTR 19950413)
        for (Statics.Effect e : Statics.of(g, "block_any_seat")) {
            if (e.minion() == b && g.controller(b) != a.actingSeat && g.isVampire(a.acting)) {
                return true;
            }
        }
        if (a.card < 0) {
            return false;
        }
        // "vampires can ignore the normal prey, predator or target restrictions for blocking this action" (Lord of
        // Serenity [for]): only the seating, for every vampire
        var p = g.program(a.card);
        if (!a.fromAbility && a.cardMode >= 0 && a.cardMode < p.modes().size()
                && p.modes().get(a.cardMode).tags().contains("blockable_any_seat") && g.isVampire(b) && g.controller(b) != a.actingSeat) {
            return true;
        }
        for (Statics.Effect e : Statics.of(g, "may_block_actions_on")) {
            if (e.minion() == a.card && g.isVampire(b) && g.clans(b).contains(e.cardName())) {
                return true;
            }
        }
        return false;
    }

    /** The Methuselahs who may block, in order (p. 25). */
    static List<Integer> eligible(Game g, ActionState a) {
        if (a.directed()) {
            return List.of(a.target);
        }
        List<Integer> out = new ArrayList<>();
        if (directedAtAll(g, a)) {
            // "a directed action against all other Methuselahs" (Petra Resonance, G00165): each may block, clockwise
            for (int i = 1; i < g.players.size(); i++) {
                int s = g.around(a.actingSeat, i);
                if (!g.players.get(s).ousted) {
                    out.add(s);
                }
            }
            return out;
        }
        if (a.card >= 0 && g.program(a.card).tags().contains("directed_ally_controllers")) {
            // "directed at all Methuselahs controlling an ally" (Wave of Insanity [DEM], LSJ 20080809-1, RTR 20081119)
            for (int i = 1; i < g.players.size(); i++) {
                int s = g.around(a.actingSeat, i);
                if (!g.players.get(s).ousted && g.player(s).zone(Zone.READY).stream().anyMatch(g::isAlly)) {
                    out.add(s);
                }
            }
            return out;
        }
        if (a.card >= 0 && g.program(a.card).tags().contains("directed_predator_prey")) {
            // "allies or younger vampires controlled by your predator and/or prey" (Blessed Audience): each of them
            // controlling such a minion
            for (int s : new java.util.LinkedHashSet<>(List.of(g.prey(a.actingSeat), g.predator(a.actingSeat)))) {
                if (s != a.actingSeat && !g.players.get(s).ousted && g.player(s).zone(Zone.READY).stream()
                        .anyMatch(v -> g.isAlly(v) || g.isVampire(v) && g.capacity(v) < g.capacity(a.acting))) {
                    out.add(s);
                }
            }
            return out;
        }
        if (a.card >= 0 && g.program(a.card).tags().contains("directed_bishop_controllers")) {
            // "Choose one or more bishops ... The controllers of the chosen bishops may attempt to block" (Inquisition):
            // every other Methuselah controlling a ready bishop (ENGINE-CONV-041)
            for (int i = 1; i < g.players.size(); i++) {
                int s = g.around(a.actingSeat, i);
                if (!g.players.get(s).ousted && g.player(s).zone(Zone.READY).stream()
                        .anyMatch(v -> g.isVampire(v) && "bishop".equals(g.title(v)))) {
                    out.add(s);
                }
            }
            return out;
        }
        if (a.card >= 0 && g.program(a.card).tags().contains("directed_clan_controllers")) {
            // "directed at all Methuselahs controlling one of the chosen targets" (Condemn the Sins of the Father,
            // RTR 20081119): the younger ready vampires of the clan named as the action was announced
            for (int i = 1; i < g.players.size(); i++) {
                int s = g.around(a.actingSeat, i);
                if (!g.players.get(s).ousted && a.namedClan != null && g.player(s).zone(Zone.READY).stream()
                        .anyMatch(v -> g.isVampire(v) && g.clans(v).contains(a.namedClan)
                                && g.capacity(v) < g.capacity(a.acting))) {
                    out.add(s);
                }
            }
            return out;
        }
        if (a.card >= 0 && g.program(a.card).tags().contains("directed_discipline_controllers")) {
            // "directed at all Methuselahs controlling a card requiring Animalism" (Shepherd's Innocence [ANI],
            // RBK who-may-attempt-to-block): the Discipline of the mode played; each may block, clockwise
            java.util.Set<String> want = new java.util.HashSet<>();
            for (com.github.enerccio.vtes.cards.DisciplineLevel l : g.program(a.card).modes().get(a.cardMode).selector().disciplines()) {
                want.add(l.discipline().name());
            }
            for (int i = 1; i < g.players.size(); i++) {
                int s = g.around(a.actingSeat, i);
                if (!g.players.get(s).ousted && g.cards.stream().anyMatch(c -> Game.inPlay(c.zone) && g.controller(c.iid) == s
                        && g.program(c.iid).modes().stream().anyMatch(m -> m.selector().disciplines().stream()
                        .anyMatch(l -> want.contains(l.discipline().name()))))) {
                    out.add(s);
                }
            }
            return out;
        }
        int prey = g.prey(a.actingSeat);
        int predator = g.predator(a.actingSeat);
        if (prey >= 0) {
            out.add(prey);
        }
        if (predator >= 0 && predator != prey) {
            out.add(predator);
        }
        return out;
    }

    /**
     * "(D)" with no Methuselah named: an action card directed at what it targets is directed at that card's controller,
     * or at the Methuselah it names (Rulebook p. 24); at your own card it is blocked as an undirected one, by your prey
     * and predator (-1).
     */
    private int directedAt(Game g, int seat) {
        for (Ir.Target t : play(g).targets()) {
            Object o = env == null ? null : env.get(t.name());
            int who = o instanceof Eval.CardRef c ? g.controller(c.iid()) : o instanceof Eval.Meth m ? m.seat() : -1;
            if (who >= 0) {
                return who == seat ? -1 : who;
            }
        }
        return -1;
    }

    /** The action card is directed at every other Methuselah (tag {@code directed_all}: Petra Resonance, G00165). */
    /** An action directed at a set of Methuselahs (Petra Resonance, Wave of Insanity [DEM]): (D), though no one target. */
    static boolean setDirected(Game g, ActionState a) {
        if (a.card < 0) {
            return false;
        }
        List<String> tags = cardTags(g, a);
        return tags.contains("directed_all") || tags.contains("directed_ally_controllers")
                || tags.contains("directed_predator_prey") || tags.contains("directed_bishop_controllers")
                || tags.contains("directed_discipline_controllers") || tags.contains("directed_clan_controllers");
    }

    /** The action card's tags with those of the mode played (Poison the Well of Life [QUI]: directed at all). */
    static List<String> cardTags(Game g, ActionState a) {
        Ir.CardProgram p = g.program(a.card);
        if (a.cardMode < 0 || a.cardMode >= p.modes().size() || p.modes().get(a.cardMode).tags().isEmpty()) {
            return p.tags();
        }
        List<String> out = new java.util.ArrayList<>(p.tags());
        out.addAll(p.modes().get(a.cardMode).tags());
        return out;
    }

    /** The Methuselahs a directed action is directed at, in seating order: its target, or the set (none if undirected). */
    static List<Integer> directedSeats(Game g, ActionState a) {
        if (a.directed()) {
            return List.of(a.target);
        }
        return setDirected(g, a) ? List.copyOf(eligible(g, a)) : List.of();
    }

    static boolean directedAtAll(Game g, ActionState a) {
        return a.card >= 0 && cardTags(g, a).contains("directed_all");
    }

    /** Sequencing order (p. 8): acting, then the target or prey and predator, then the rest clockwise. */
    static List<Integer> order(Game g, ActionState a) {
        return order(g, a.actingSeat, a.target);
    }

    /** The sequencing order of an action by {@code seat} directed at {@code target} (-1: undirected). */
    static List<Integer> order(Game g, int seat, int target) {
        List<Integer> out = new ArrayList<>();
        out.add(seat);
        List<Integer> eligible = target >= 0 ? List.of(target) : List.of(g.prey(seat), g.predator(seat));
        for (int s : eligible) {
            if (s >= 0 && !out.contains(s)) {
                out.add(s);
            }
        }
        int n = g.players.size();
        for (int i = 1; i < n; i++) {
            int s = g.around(seat, i);
            if (!g.players.get(s).ousted && !out.contains(s)) {
                out.add(s);
            }
        }
        return out;
    }

    private void resolve(Game g, ActionState a) {
        a.resolved = true;
        int seat = a.actingSeat;
        if (a.lockFailedBlockers) {
            // "minions who attempt to block this action and fail become locked as the action resolves" (Faceless Night)
            for (int b : a.failedBlockers) {
                if (g.card(b).zone == Zone.READY && !g.card(b).locked) {
                    g.log(g.name(b) + " failed to block and is locked");
                    g.lock(b);
                }
            }
        }
        renamed(g);
        String fizzle = fizzle(g);
        if (fizzle != null) {
            // successful, with no effect (G00077); the cost is paid unless it is what can't be paid (ENGINE-CONV-025)
            a.fizzled = true;
            g.log(g.name(acting) + "'s action fizzles: " + fizzle);
            if (!fizzle.equals(UNPAYABLE) && card >= 0 && !ability) {
                payCost(g, seat);
                if (!g.program(card).modes().isEmpty() && textCostPayable(g, play(g), env, 0, 0)) {
                    payTextCost(g, seat);
                }
            }
            g.reducedPool = 0;
            g.reducedBlood = 0;
            return;
        }
        if (card >= 0 && !ability) {
            payCost(g, seat); // the action's cost is paid when it succeeds (p. 25)
            g.reducedPool = 0;
            g.reducedBlood = 0;
        }
        switch (kind) {
            case "bleed" -> {
                int amount = Math.min(a.bleedCap, Math.max(0, g.bleedAmount(acting)));
                if (a.bleedFailed) {
                    // the bleed burns no pool and is unsuccessful; the action succeeds (Spying Mission [OBF])
                    g.log(g.name(acting) + "'s bleed of " + g.seatName(a.target) + " burns no pool");
                    break;
                }
                g.log(g.name(acting) + " bleeds " + g.seatName(a.target) + " for " + amount);
                // "you burn pool for this bleed instead of the target Methuselah (and the bleed is still successful)"
                // (Major Boon)
                int payer = a.bleedPayer >= 0 ? a.bleedPayer : a.target;
                // "if you would burn more than 2 pool to a bleed, you burn 2 pool instead" (Protected Resources): the
                // bleed amount stays, so it is still successful (LSJ 20030211)
                int burned = amount;
                for (Statics.Effect e : Statics.of(g, "bleed_burn_cap")) {
                    if (e.player() == payer && burned > e.amount()) {
                        burned = e.amount();
                        g.log(g.seatName(payer) + " burns only " + burned + " (" + (e.source() >= 0 ? g.name(e.source()) : "a card") + ")");
                    }
                }
                a.poolLost = Math.min(burned, Math.max(0, g.player(payer).pool));
                if (amount >= 1) {
                    a.bleedSuccessful = true;
                    java.util.Map<Integer, Integer> bled = new java.util.HashMap<>(g.card(acting).bledTurns);
                    bled.put(a.target, g.turnNumber);
                    g.card(acting).bledTurns = java.util.Map.copyOf(bled);
                    java.util.Map<String, Integer> amounts = new java.util.HashMap<>(g.card(acting).bledAmounts);
                    amounts.merge(a.target + ":" + g.turnNumber, amount, Math::max);
                    g.card(acting).bledAmounts = java.util.Map.copyOf(amounts);
                    // "If your predator would get the Edge for successfully bleeding you, instead you get the Edge" (Edge
                    // Vitiation [SER])
                    int edgeTo = seat;
                    for (Statics.Effect e : Statics.of(g, "edge_from_bleed")) {
                        if (e.player() == a.target && seat == g.predator(a.target)) {
                            edgeTo = a.target;
                        }
                    }
                    g.giveEdge(edgeTo);
                }
                if (payer != a.target) {
                    g.log(g.seatName(payer) + " burns the pool instead");
                    if (amount < 1 && a.bleedPayerCard >= 0 && Game.inPlay(g.card(a.bleedPayerCard).zone)) {
                        g.burn(a.bleedPayerCard); // "or this card if you don't burn at least 1 pool"
                    }
                }
                g.burnPool(payer, burned, "bled by " + g.name(acting));
                if (a.bleedSuccessful) {
                    g.raise("successful_bleed", -1, acting, Map.of("action", new Eval.ActionRef()));
                    g.fire("successful_bleed", Map.of("action", new Eval.ActionRef())); // the action's own (Revelation)
                }
            }
            case "hunt" -> {
                g.card(acting).huntedTurn = g.turnNumber;
                if (card < 0 && Statics.has(g, "no_hunt_blood", acting)) {
                    // "cannot gain blood by hunting" (Vampiric Disease): the action succeeds, the hunt doesn't
                    g.log(g.name(acting) + " hunts, but gains no blood: not a successful hunt");
                } else if (card < 0) {
                    // "+1 hunt" (Aaron's Feeding Razor): the basic hunt gains more
                    int before = g.card(acting).counters;
                    int gain = 1 + Statics.minionTotal(g, "hunt_bonus", acting);
                    // the part replaced in its blood_would_gain window is not gained (Final Loosening [aus])
                    int cut = g.takeGainCut(acting);
                    if (gain - cut > 0) {
                        g.gainBlood(acting, gain - cut);
                    }
                    a.huntGain = Math.max(0, g.card(acting).counters - before);
                    if (gain > 0) {
                        g.log(g.name(acting) + " hunts");
                        a.huntSuccessful = true;
                        g.card(acting).huntSuccessTurn = g.turnNumber;
                        g.raise("successful_hunt", -1, acting, Map.of("action", new Eval.ActionRef()));
                    } else {
                        // "-1 hunt" (Foul Blood): no blood gained, so not a successful hunt, though the action succeeds
                        // (LSJ 20050720-2)
                        g.log(g.name(acting) + " hunts, but gains no blood: not a successful hunt");
                    }
                } else if (!g.over) {
                    // a hunt from a card (Restricted Vitae's steal): the blood is what its effect gives, all of it from
                    // the target (RTR 20180511); with none gained the hunt is unsuccessful, though the action succeeds
                    // (LSJ 20050720-2). Checked once the effect, pushed below, has run.
                    g.push(new HuntResult(acting, g.card(acting).counters));
                }
            }
            case "political" -> {
                int lobbied = lobbied(g);
                if (lobbied >= 0 && g.card(lobbied).zone == Zone.ASH_HEAP) {
                    // the referendum listed on a political action card in an ash heap (Bujo): the card is removed from
                    // the game, its cost not paid; it is still the calling card
                    g.move(lobbied, Zone.REMOVED, g.card(lobbied).owner);
                    g.log(g.name(acting) + " calls the referendum of " + g.name(lobbied) + " from an ash heap");
                    g.push(ReferendumTask.fromAshHeap(lobbied, env, play(g).terms()));
                } else if (lobbied >= 0) {
                    // an action card calling the referendum of a political action card in hand (Charming Lobby): that
                    // card is played now, as the action succeeds (ANK 20220704), and replaced
                    g.move(lobbied, Zone.ASH_HEAP, g.card(lobbied).owner);
                    g.log(g.name(acting) + " calls the referendum of " + g.name(lobbied));
                    // its own cost is paid by the acting vampire and its Methuselah, but it is not a cost of the
                    // action: no paying_cost window, so Ravnos Carnival can't pay it (LSJ 20091021)
                    int blood = Math.min(CardPlays.bloodCost(g.program(lobbied)), g.card(acting).counters);
                    if (blood > 0) {
                        g.card(acting).counters -= blood;
                        g.log(g.name(acting) + " burns " + blood + " blood for " + g.name(lobbied));
                    }
                    int pool = CardPlays.poolCost(g.program(lobbied));
                    if (pool > 0) {
                        g.payPool(seat, pool, g.name(lobbied));
                    }
                    g.replace(seat, lobbied, acting, null, env);
                    g.push(ReferendumTask.lobby(lobbied, env, play(g).terms()));
                } else {
                    g.push(ability ? ReferendumTask.ofAbility(card, play(g), env) : new ReferendumTask(card, mode, env));
                }
            }
            case "equip" -> {
                if (card >= 0 && (ability || CardRegistry.is(g.program(card), CardType.ACTION))) {
                    // an equip action given by a card in play (Vast Wealth), or an action card's (Magic of the Smith,
                    // Anonymous Freight, TOM 19960130): its own effect does the equipping
                } else if (card >= 0 && CardRegistry.is(g.program(card), CardType.POWER)) {
                    // a power: on the imbued, which unlocks (the VEKN imbued appendix)
                    g.putOn(card, acting);
                    g.log(g.name(acting) + " gains the power " + g.name(card));
                    if (g.card(acting).locked) {
                        g.unlock(acting);
                    }
                } else if (card >= 0) {
                    g.putOn(card, acting);
                    g.log(g.name(acting) + " equips with " + g.name(card));
                    // its own effect as it is equipped (Shilmulo Tarot's cards, the Helicopter locked)
                    var em = g.program(card).modes().isEmpty() ? null : g.program(card).modes().get(mode);
                    if (em != null && em.play() != null && !CardPlays.empty(em.play().effect())) {
                        g.push(new EffectTask(em.play().effect(), CardPlays.env(g, seat, new CardPlays.Play(card, mode, acting)),
                                seat, card));
                    }
                } else if (g.card(victim).zone == Zone.ON_CARD && g.card(victim).host != acting
                        && g.isMinion(g.card(victim).host) && g.controller(g.card(victim).host) == g.controller(acting)) {
                    // from another minion: still where it was, on a minion the acting Methuselah controls
                    g.putOn(victim, acting);
                    g.log(g.name(acting) + " takes " + g.name(victim));
                }
            }
            case "recruit" -> {
                // in your ready region with its life; it cannot act this turn (p. 22)
                CardInstance rec = g.card(acting);
                if (rec.recruitSuccessTurn != g.turnNumber) {
                    rec.recruitSuccessTurn = g.turnNumber;
                    rec.recruitSuccesses = 0;
                }
                rec.recruitSuccesses++;
                CardInstance ally = g.card(card);
                ally.costX = x; // read as it enters play (Reanimated Corpse)
                g.enterReady(card, seat);
                ally.mode = mode; // Shambling Hordes [NEC]: 4 life, read by its mode's static
                ally.counters = Rearrange.startingLife(g, card);
                ally.recruitedTurn = g.turnNumber;
                ally.recruitedBy = acting;
                g.log(g.name(acting) + " recruits " + g.name(card));
            }
            case "employ" -> {
                if (placesItself(g)) {
                    // "put it on a minion" (Charnas the Imp): its own effect places it, below; still an employ action, also
                    // as a (D) action on another Methuselah's minion (ANK 20230408)
                    break;
                }
                // on the acting minion, with its life as counters from the blood bank (p. 22)
                g.putOn(card, acting);
                CardInstance r = g.card(card);
                r.mode = mode;
                r.counters = Rearrange.startingLife(g, card);
                g.log(g.name(acting) + " employs " + g.name(card));
            }
            case "leave_torpor" -> {
                // 2 blood, paid on success; moves to the ready region, no longer wounded (p. 23)
                CardInstance m = g.card(acting);
                m.counters -= Math.min(Math.max(0, 2 + Torpor.actionCost(g, acting) + Torpor.kindCost(g, acting, "leave_torpor")), m.counters);
                g.move(acting, Zone.READY, m.zoneSeat);
                g.log(g.name(acting) + " leaves torpor");
            }
            case "anarch" -> {
                // 2 blood, or 1 with another ready Anarch, paid on success; the vampire is now of the Anarch sect
                CardInstance m = g.card(acting);
                m.counters -= Math.min(Math.max(0, MinionPhase.anarchCost(g, g.controller(acting), acting) + Torpor.kindCost(g, acting, "anarch")), m.counters);
                if (m.zone == Zone.READY) {
                    g.card(acting).sect = "Anarch";
                    g.log(g.name(acting) + " becomes Anarch");
                    a.madeAnarch.add(acting);
                    g.raise("becomes_anarch", -1, acting, java.util.Map.of("vampire", new Eval.CardRef(acting)));
                }
            }
            case "redlist" -> {
                // 1 blood, paid on success, then combat with the marked minion (Rulebook p. 41)
                CardInstance m = g.card(acting);
                m.counters -= Math.min(1, m.counters);
                if (g.card(victim).zone == Zone.READY && m.zone == Zone.READY) {
                    g.log(g.name(acting) + " enters combat with " + g.name(victim));
                    g.push(new CombatTask(acting, victim));
                }
            }
            case "burnimbued" -> {
                if (g.card(victim).zone == Zone.INCAPACITATED) {
                    // its equipment to the acting minion, then burned; each ready imbued may then burn 1 conviction for
                    // 1 unpreventable damage to the acting minion (the imbued appendix)
                    for (int on : List.copyOf(g.card(victim).attached)) {
                        if (CardRegistry.is(g.program(on), CardType.EQUIPMENT) && Rearrange.mayHold(g, on, acting)) {
                            g.putOn(on, acting);
                            g.log(g.name(acting) + " takes " + g.name(on));
                        }
                    }
                    g.log(g.name(acting) + " burns " + g.name(victim));
                    g.burn(victim);
                    g.push(new Imbued.Retribution(acting));
                }
            }
            case "rescue" -> {
                if (g.card(victim).zone == Zone.TORPOR) {
                    g.push(new Torpor.Rescue(acting, victim));
                }
            }
            case "diablerise" -> {
                // only ready vampires commit diablerie (p. 34), on a vampire still in torpor
                if (g.card(victim).zone == Zone.TORPOR && g.card(acting).zone == Zone.READY) {
                    g.push(new Torpor.Diablerie(acting, victim));
                }
            }
            default -> g.log(g.name(acting) + "'s action" + (card >= 0 ? " with " + g.name(card) : "") + " succeeds");
        }
        if (ability && !g.over) {
            g.push(new EffectTask(play(g).effect(), env, seat, card));
        } else if (card >= 0 && !g.over && !CardRegistry.is(g.program(card), CardType.EQUIPMENT)
                && !kind.equals("recruit") && (!kind.equals("employ") || placesItself(g))) {
            Ir.Play p = play(g);
            if (p != null && !CardPlays.empty(p.effect())) {
                g.push(new EffectTask(p.effect(), env, seat, card));
            }
        }
        payTextCost(g, seat);
    }

    /** What the ability or the card says is burned or locked "to" do it: paid when the action succeeds (p. 25), before its effect. */
    private void payTextCost(Game g, int seat) {
        Ir.Play paid = card >= 0 && !g.over ? play(g) : null;
        if (paid != null && !CardPlays.empty(paid.cost())) {
            g.push(new EffectTask(paid.cost(), env, seat, card, true));
        }
    }

    /** An employ action of the retainer's own, whose effect places it on the minion chosen (Charnas the Imp). */
    private boolean placesItself(Game g) {
        Ir.Play p = card >= 0 && !ability ? play(g) : null;
        return p != null && p.act() != null && !CardPlays.empty(p.effect());
    }

    /** The political action card in hand an action card names as its referendum (Charming Lobby), -1 if none. */
    private int lobbied(Game g) {
        if (ability || card < 0 || CardRegistry.is(g.program(card), CardType.POLITICAL_ACTION) || play(g) == null) {
            return -1;
        }
        for (Ir.Target t : play(g).targets()) {
            if (env.get(t.name()) instanceof Eval.CardRef r
                    && (g.card(r.iid()).zone == Zone.HAND || g.card(r.iid()).zone == Zone.ASH_HEAP)
                    && CardRegistry.is(g.program(r.iid()), CardType.POLITICAL_ACTION)) {
                return r.iid();
            }
        }
        return -1;
    }

    private static final String UNPAYABLE = "its cost can't be paid in full";

    /** After a card's hunt action resolved: a successful hunt if it gained the hunter blood. */
    static final class HuntResult extends Task {
        private final int hunter;
        private final int before;
        /** The hunt bonus's blood_would_gain window was opened. */
        private boolean gainAsked;

        HuntResult(int hunter, int before) {
            this.hunter = hunter;
            this.before = before;
        }

        @Override
        protected Step step(Game g) {
            ActionState a = g.action;
            if (g.card(hunter).counters > before && a != null && Statics.has(g, "no_hunt_blood", hunter)) {
                g.card(hunter).counters = before;
                g.log(g.name(hunter) + " cannot gain blood by hunting: not a successful hunt");
            } else if (a != null && (g.card(hunter).counters > before || a.gainReplaced.contains(hunter))) {
                // "+1 hunt" (Amadeo) applies to a hunt from a card too, the blood from the hunt's target (RTR 20030519)
                int bonus = Statics.minionTotal(g, "hunt_bonus", hunter);
                if (bonus > 0 && !gainAsked) {
                    // the bonus would be gained: its replacements first (Final Loosening [aus])
                    gainAsked = true;
                    if (GainWindow.applies(g, hunter, bonus)) {
                        g.push(new GainWindow(hunter, bonus, false));
                        return AGAIN;
                    }
                }
                bonus -= g.takeGainCut(hunter);
                if (bonus > 0 && a.card >= 0 && g.program(a.card).tags().contains("hunt_burns_target")) {
                    // the target's blood is burned, not taken: the bonus is the bank's (Loki's Gift [PRO], ANK 20220809)
                    g.gainBlood(hunter, bonus);
                    g.log(g.name(hunter) + " gains " + bonus + " more (+" + bonus + " hunt)");
                } else if (bonus > 0) {
                    for (ActionState.Aim x : a.aims) {
                        if (x.card() >= 0 && x.card() != hunter && g.isVampire(x.card())) {
                            int amount = Math.min(bonus, g.card(x.card()).counters);
                            if (amount > 0) {
                                g.card(x.card()).counters -= amount;
                                g.gainBlood(hunter, amount);
                                g.log(g.name(hunter) + " takes " + amount + " more from " + g.name(x.card()) + " (+" + bonus + " hunt)");
                            }
                            break;
                        }
                    }
                }
                a.huntGain = Math.max(0, g.card(hunter).counters - before);
                a.huntSuccessful = true;
                g.card(hunter).huntSuccessTurn = g.turnNumber;
                g.raise("successful_hunt", -1, hunter, Map.of("action", new Eval.ActionRef()));
            } else {
                g.log(g.name(hunter) + "'s hunt gains no blood: not a successful hunt");
            }
            return DONE;
        }
    }

    /**
     * "Continue the action as if unblocked" (Form of Mist [PRO]) with an action card: the card, burned when the action
     * was blocked, goes back from the ash heap to where it waits for resolution; if it is no longer there, the action
     * can't be continued (LSJ 20070808-1). Nothing to move for a basic action or an ability's.
     */
    private boolean cardBack(Game g) {
        if (card < 0 || ability) {
            return true;
        }
        CardInstance c = g.card(card);
        if (c.zone != Zone.ASH_HEAP) {
            return false;
        }
        g.move(card, Zone.SET_ASIDE, g.controller(acting));
        return true;
    }

    /**
     * A card chosen in a zone (the ash heap: The Sargon Fragment's "move a library card from your ash heap") is named,
     * not pointed at: if that copy is gone at resolution, any copy of the named card still there is taken
     * (LSJ 20010627, LSJ 20050228).
     */
    private void renamed(Game g) {
        if (card < 0) {
            return;
        }
        Ir.Play p = play(g);
        if (p == null) {
            return;
        }
        int seat = g.controller(acting);
        Map<String, Object> e = new java.util.HashMap<>(env);
        boolean changed = false;
        for (Ir.Target t : p.targets()) {
            if (t.zone() == null || !(e.get(t.name()) instanceof Eval.CardRef chosen)) {
                continue;
            }
            List<Object> now = Choices.targetCandidates(g, t, e, seat);
            if (now.contains(chosen)) {
                continue;
            }
            String name = g.name(chosen.iid());
            for (Object o : now) {
                if (o instanceof Eval.CardRef other && g.name(other.iid()).equals(name)) {
                    e.put(t.name(), other);
                    changed = true;
                    break;
                }
            }
        }
        if (changed) {
            env = Map.copyOf(e);
        }
    }

    /**
     * Why the action fizzles as it resolves unblocked, or null (G00077): the action card's requirements (its
     * Discipline, clan, {@code requires}: G00079's "a vampire in torpor", Force of Will's "a locked vampire") or a
     * chosen target's condition no longer met (G00078, G00080), its cost not payable in full, or the card in play
     * providing it gone from the acting minion (G00139). The windows a card was played in (its {@code when}) are not
     * checked again: they decided only when it could be played. A basic action has nothing of the kind.
     */
    private String fizzle(Game g) {
        if (card < 0) {
            return null;
        }
        if (ability) {
            CardInstance c = g.card(card);
            boolean equipmentMoved = fromBorne && CardRegistry.is(g.program(card), CardType.EQUIPMENT)
                    && !(c.zone == Zone.ON_CARD && c.host == acting);
            if (!Game.inPlay(c.zone) || equipmentMoved) {
                return g.name(card) + " no longer provides it";
            }
            // a card locked as the action was announced is paid for already (Mobile HQ)
            return g.program(card).tags().contains("announced_lock") || Abilities.payable(g, play(g).cost(), env) ? null : UNPAYABLE;
        }
        Ir.CardProgram program = g.program(card);
        Ir.ModeProgram m = program.modes().isEmpty() ? null : program.modes().get(mode);
        int seat = g.controller(acting);
        if (m != null && !CardPlays.meetsRequirements(g, seat, program, m, acting)) {
            return g.name(acting) + " no longer meets the card's requirements";
        }
        Ir.Play p = m == null ? null : play(g);
        Map<String, Object> e = env;
        if (!e.containsKey("this")) {
            // the acting minion, read now (a card of combined modes, Mask of a Thousand Faces)
            e = new java.util.HashMap<>(env);
            e.put("this", new Eval.CardRef(acting));
        }
        if (p != null && !CardPlays.requiresMet(g, p, e, acting)) {
            return g.name(acting) + " no longer meets the card's requirements";
        }
        List<Ir.Target> ts = targets(g);
        // "up to two vampires": it fizzles only when every target is gone (Lord of Serenity [for], G00080)
        var prog = g.program(card);
        boolean all = mode >= 0 && mode < prog.modes().size() && prog.modes().get(mode).tags().contains("fizzles_if_all_targets");
        String gone = null;
        int left = 0;
        for (int i = 0; i < ts.size(); i++) {
            Ir.Target t = ts.get(i);
            Object chosen = env.get(t.name());
            if (chosen != null && !Choices.targetCandidates(g, t, env, seat).contains(chosen)) {
                if (!all) {
                    return Choices.label(g, chosen) + " is no longer a target it can have";
                }
                gone = Choices.label(g, chosen) + " is no longer a target it can have";
            } else if (chosen != null) {
                left++;
            }
        }
        if (all && gone != null && left == 0) {
            return gone;
        }
        int[] cost = cost(g);
        int blood = Math.max(0, cost[0] - g.reducedBlood);
        int pool = Math.max(0, cost[1] - g.reducedPool);
        if (blood > g.card(acting).counters || pool > g.player(seat).pool || !textCostPayable(g, p, e, blood, pool)) {
            return UNPAYABLE;
        }
        return null;
    }

    /** Whether the cost in the card's own text can be paid beside its blood and pool cost. */
    private boolean textCostPayable(Game g, Ir.Play p, Map<String, Object> e, int blood, int pool) {
        if (p == null || CardPlays.empty(p.cost())) {
            return true;
        }
        CardInstance m = g.card(acting);
        PlayerState payer = g.player(g.controller(acting));
        m.counters -= blood;
        payer.pool -= pool;
        try {
            return Abilities.payable(g, p.cost(), e);
        } finally {
            m.counters += blood;
            payer.pool += pool;
        }
    }

    /** The action card's cost, as reduced in its paying_cost window, paid as it succeeds (p. 25). */
    private void payCost(Game g, int seat) {
        CardInstance m = g.card(acting);
        int[] cost = cost(g);
        m.counters -= Math.min(m.counters, Math.max(0, cost[0] - g.reducedBlood));
        if (card >= 0 && !ability) {
            Imbued.pay(g, g.program(card), acting, x); // conviction, as the blood (Augur)
        }
        int pool = Math.max(0, cost[1] - g.reducedPool);
        if (pool > 0) {
            g.payPool(seat, pool, card >= 0 ? g.name(card) : "the action");
        }
    }

    /** The action card's cost: blood, pool. */
    private int[] cost(Game g) {
        Ir.CardProgram program = ability ? g.program(card) : g.program(card).as(mode);
        return kind.equals("recruit") || kind.equals("employ") ? CardPlays.allyCost(g, program, acting, x, false)
                : kind.equals("equip") ? CardPlays.equipCost(g, program, acting) : new int[]{CardPlays.bloodCost(g, program, mode, acting, x), CardPlays.poolCost(program, x)};
    }

    private static List<Integer> append(List<Integer> list, int x) {
        List<Integer> out = new ArrayList<>(list);
        out.add(x);
        return List.copyOf(out);
    }

    /** "Vampires must burn 1 blood to attempt to block this action" (Neutral Guard [for]), paid as the attempt is declared. */
    static void payBlockCost(Game g, ActionState a) {
        a.attempted.add(a.blocker);
        if (g.isMinion(a.blocker) && Statics.of(g, "block_library_cost").stream().anyMatch(e -> e.minion() == a.acting)) {
            // Parijat: the top card of the blocker's Methuselah's library is burned as the attempt is declared
            List<Integer> lib = g.player(g.controller(a.blocker)).zone(Zone.LIBRARY);
            if (!lib.isEmpty()) {
                int top = lib.getFirst();
                g.log(g.name(a.blocker) + " burns " + g.name(top) + " from the top of the library to attempt to block");
                g.burn(top);
            }
        }
        int cost = g.isMinion(a.blocker) ? Statics.blockCost(g, a.acting, a.blocker) : 0;
        a.blockCostPaid = cost;
        if (cost > 0) {
            // what it can: a "burn what they can" cost may be more than the blood left (Archon, LSJ 19970707)
            int paid = Math.min(cost, g.card(a.blocker).counters);
            g.card(a.blocker).counters -= paid;
            g.log(g.name(a.blocker) + " burns " + paid + (g.isVampire(a.blocker) ? " blood" : " life") + " to attempt to block");
        }
    }

    /** Burns the blood the acting vampire owes for announcing the action (Seeds of Corruption, Tainted Vitae). */
    private void payAnnounced(Game g, ActionState a) {
        int announce = Torpor.announceCost(g, acting, kind, a.target, Eval.entersCombat(g, a));
        if (announce > 0 && g.isVampire(acting)) {
            int paid = Math.min(announce, g.card(acting).counters);
            g.card(acting).counters -= paid;
            g.log(g.name(acting) + " burns " + paid + " blood to attempt the action");
        }
    }

    /** "Does not lock when performing a recruit ally action" (Marlena). */
    static boolean noLock(Game g, int acting, String kind) {
        for (Statics.Effect e : Statics.of(g, "no_action_lock")) {
            if (e.minion() == acting && kind.equals(e.except())) {
                return true;
            }
        }
        return false;
    }

    /** A block attempt failed: the blocker is recorded (Faceless Night) and the event raised (Rigby). */
    private static void blockFailed(Game g, ActionState a) {
        a.failedBlockers.add(a.blocker);
        g.fire("block_failed", Map.of("action", new Eval.ActionRef(), "blocker", new Eval.CardRef(a.blocker)));
        g.raise("block_failed", -1, a.blocker, Map.of("action", new Eval.ActionRef(), "blocker", new Eval.CardRef(a.blocker)));
    }
}
