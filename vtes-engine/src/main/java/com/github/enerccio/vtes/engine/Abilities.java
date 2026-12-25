package com.github.enerccio.vtes.engine;

import com.github.enerccio.vtes.cards.CardType;
import com.github.enerccio.vtes.dsl.ir.Ir;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

/**
 * Abilities of cards in play ({@code ability} blocks): which ones a Methuselah may use now. An ability is used in its
 * {@code when} window (a phase, as an action is announced, during an action), or is an action of its own
 * ({@code act}). Its costs must be payable ("Lock X to do Y" needs X unlocked, Rulebook p. 16), its limits not used
 * up, and its targets must exist. "During X, do Y" allows one Y per X with that card (p. 16): scripts write it as a
 * {@code limit}.
 */
final class Abilities {

    /** Where an ability is offered. PHASE: the turn player's current phase; the rest as {@link CardPlays.Window}. */
    enum Window { PHASE, ANNOUNCED, ACTING, BLOCKS_DECLINED, STEALTH, INTERCEPT, REACT, REACT_DECLINED, POLLING, BEFORE_VOTES, BEFORE_REFERENDUM, AFTER, AFTER_COMBAT, PREVENT,
        ENTERS, PAYING,
        /** The window before a successful block resolves (a slave taking its master's combat, Rulebook p. 41). */
        BLOCKED,
        /** A step of combat (before range, maneuvers, before strikes, the end of the round): an ability timed for it. */
        COMBAT,
        /** Another card's "as played" window: cancels only (Bleeding the Vine). */
        AS_PLAYED,
        /** The bleed would be successful: the acting Methuselah alone (Dis Pater). */
        WOULD_SUCCEED,
        /** During an action a vampire would gain blood: its replacements (Azrael; {@link GainWindow}). */
        WOULD_GAIN,
        /** A minion would be burned: its replacements (Charigger, The Axe). */
        WOULD_BURN,
        /** A passed blood hunt would burn a vampire: its controller's replacements (Count Zaroff). */
        BLOOD_HUNT_BURNS }

    /** @param minion the acting minion of an ability that is an action, else -1 */
    record Use(int card, int index, int minion) {
        String id() {
            return "use:" + card + ":" + index + ":" + minion;
        }

        static Use parse(String id) {
            String[] p = id.split(":");
            return new Use(Integer.parseInt(p[1]), Integer.parseInt(p[2]), Integer.parseInt(p[3]));
        }
    }

    private Abilities() {
    }

    /** The index of an ability granted by a lasting effect ({@code grant}): GRANT + the lasting effect's id. */
    static final int GRANT = 1_000_000;
    /** An ability any Methuselah may use ({@code by anyone()}), bound as user. */
    static final int ANYONE = -7;

    static Ir.Ability ability(Game g, int card, int index) {
        if (index >= GRANT) {
            return grants(lastingOf(g, index).body()).getFirst();
        }
        return mode(g, card).abilities().get(index);
    }

    private static Game.LastingEffect lastingOf(Game g, int index) {
        for (Game.LastingEffect l : g.lasting) {
            if (l.id() == index - GRANT) {
                return l;
            }
        }
        throw new IllegalStateException("no lasting effect " + (index - GRANT));
    }

    /** The abilities a lasting body grants. */
    private static List<Ir.Ability> grants(Ir.Effect e) {
        List<Ir.Ability> out = new ArrayList<>();
        switch (e) {
            case Ir.Grant gr -> out.add(gr.ability());
            case Ir.Seq s -> s.steps().forEach(x -> out.addAll(grants(x)));
            case Ir.Together t -> t.parts().forEach(x -> out.addAll(grants(x)));
            case null, default -> {
            }
        }
        return out;
    }

    /** The bindings of a use: a granted ability's are those of the effect that granted it. */
    static Map<String, Object> env(Game g, Use u) {
        if (u.index() < GRANT) {
            return env(g, u.card(), u.minion());
        }
        Map<String, Object> env = new HashMap<>(lastingOf(g, u.index()).env());
        env.remove("action");
        current(g, env);
        return env;
    }

    /** The action, referendum and damage in progress. */
    private static void current(Game g, Map<String, Object> env) {
        // whose turn it is: "during each Methuselah's unlock phase, that Methuselah can ..." (Week of Nightmares)
        env.putIfAbsent("turn_player", new Eval.Meth(g.turnPlayer));
        if (g.action != null) {
            env.put("action", new Eval.ActionRef());
            if (g.action.blocker >= 0) {
                env.put("blocker", new Eval.CardRef(g.action.blocker)); // block_attempted
            }
        }
        if (g.referendum != null) {
            env.put("referendum", new Eval.ReferendumRef());
        }
        if (g.combat != null) {
            env.put("combat", new Eval.CombatRef());
        }
        if (g.wouldGain >= 0) {
            env.putIfAbsent("gainer", new Eval.CardRef(g.wouldGain)); // blood_would_gain
            env.putIfAbsent("gained", g.wouldGainAmount);
        }
        if (g.wouldBurn >= 0) {
            env.putIfAbsent("vampire", new Eval.CardRef(g.wouldBurn)); // would_burn
        }
        if (g.bloodHuntBurning >= 0) {
            env.putIfAbsent("vampire", new Eval.CardRef(g.bloodHuntBurning)); // blood_hunt_burns
        }
        if (g.combat != null && g.combat.preventing >= 0) {
            env.put("damage", new Eval.DamageRef(g.combat.preventing));
        }
        if (g.paying >= 0) {
            env.put("played", new Eval.CardRef(g.paying));
        } else if (!g.asPlayed.isEmpty()) {
            env.put("played", new Eval.CardRef(g.asPlayed.getLast().card()));
        }
    }

    static Ir.ModeProgram mode(Game g, int card) {
        Ir.CardProgram program = g.program(card);
        return program.modes().get(Math.min(g.card(card).mode, program.modes().size() - 1));
    }

    /** Every card in play, and the cards on them. */
    static List<Integer> inPlay(Game g) {
        List<Integer> out = new ArrayList<>();
        for (PlayerState p : g.players) {
            for (Zone z : List.of(Zone.READY, Zone.TORPOR, Zone.IN_PLAY, Zone.INCAPACITATED)) {
                for (int iid : p.zone(z)) {
                    out.add(iid);
                    for (int on : g.card(iid).attached) {
                        out.add(on);
                        out.addAll(g.card(on).attached);
                    }
                }
            }
            // a master card that "remains in play" on a card in an uncontrolled region (Brainwash, tag stays_in_play)
            for (int iid : p.zone(Zone.UNCONTROLLED)) {
                for (int on : g.card(iid).attached) {
                    if (g.find(on).map(x -> x.tags().contains("stays_in_play")).orElse(false)) {
                        out.add(on);
                    }
                }
            }
        }
        g.work(out.size());
        return out;
    }

    /** you (the card's controller), self, bearer, this (the minion using it), action, and the card's play bindings. */
    static Map<String, Object> env(Game g, int card, int minion) {
        CardInstance c = g.card(card);
        g.reading = card;
        Map<String, Object> env = new HashMap<>(c.bindings);
        env.put("you", new Eval.Meth(g.controller(card)));
        env.put("self", new Eval.CardRef(card));
        if (c.zone == Zone.ON_CARD) {
            env.put("bearer", new Eval.CardRef(c.host));
        }
        Ir.CardProgram program = g.program(card);
        if (program != null && CardRegistry.is(program, CardType.ALLY) && CardPlays.xCost(program)) {
            env.put("X", Math.max(0, c.costX)); // zero when it was put in play without its cost (G00110)
        }
        if (minion >= 0) {
            env.put("this", new Eval.CardRef(minion));
        } else if (g.isMinion(card)) {
            env.put("this", new Eval.CardRef(card));
        }
        current(g, env);
        return env;
    }

    /** Who may use it: {@code by}, else the card's controller (for a granted ability, who granted it). */
    static int user(Game g, Ir.Ability a, Map<String, Object> env, int card, int index) {
        if (a.by() != null) {
            return Prims.seatArg(g, a.by(), env);
        }
        return index >= GRANT ? lastingOf(g, index).seat() : g.controller(card);
    }

    static List<Question.Option> options(Game g, List<Use> uses) {
        List<Question.Option> out = new ArrayList<>();
        for (Use u : uses) {
            out.add(Question.Option.of(u.id(), label(g, u)));
        }
        return out;
    }

    static String label(Game g, Use u) {
        Ir.Ability a = ability(g, u.card, u.index);
        return "use " + g.name(u.card) + (a.label() == null ? "" : " \"" + a.label() + "\"");
    }

    /** The abilities (not actions) {@code seat} may use now. */
    static List<Use> legal(Game g, int seat, Window w) {
        List<Use> out = new ArrayList<>();
        for (int card : inPlay(g)) {
            Ir.CardProgram program = g.find(card).orElse(null);
            if (program == null || program.modes().isEmpty() || Statics.silenced(g, card)) {
                continue;
            }
            if (program.tags().contains("title") && g.card(card).zone == Zone.ON_CARD && g.isVampire(g.card(card).host)
                    && !g.holdsTitleFrom(card)) {
                continue; // a contested title card is face down, out of play: its action can't be used (LSJ 20070808-2)
            }
            List<Ir.Ability> abilities = mode(g, card).abilities();
            for (int i = 0; i < abilities.size(); i++) {
                Ir.Ability a = abilities.get(i);
                try {
                    if (a.play().act() == null && usable(g, seat, w, card, i, a)) {
                        out.add(new Use(card, i, -1));
                    }
                } catch (RuntimeException e) {
                    g.leaveOut(e, card); // not offered
                }
            }
        }
        for (Game.LastingEffect l : g.lastingAlive()) {
            if (!grants(l.body()).isEmpty()) {
                Ir.Ability a = grants(l.body()).getFirst();
                try {
                    if (usable(g, seat, w, l.source(), GRANT + l.id(), a)) {
                        out.add(new Use(l.source(), GRANT + l.id(), -1));
                    }
                } catch (RuntimeException e) {
                    g.leaveOut(e, l.source()); // not offered
                }
            }
        }
        return out;
    }

    private static boolean usable(Game g, int seat, Window w, int card, int index, Ir.Ability a) {
        Ir.Play play = a.play();
        if (play.when() == null) {
            return false;
        }
        checkRunnable(play);
        Map<String, Object> env = env(g, new Use(card, index, -1));
        env.put("user", new Eval.Meth(seat));
        int u = user(g, a, env, card, index);
        if (u != seat && u != ANYONE || !inWindow(g, w, play.when(), env)) {
            return false;
        }
        Object bearer = env.get("bearer");
        // a card on a location (Salt of Thoth, Ensconced) is on no minion
        int minion = bearer instanceof Eval.CardRef b && g.isMinion(b.iid()) ? b.iid() : -1;
        if (!List.of(Window.PHASE, Window.ANNOUNCED, Window.POLLING, Window.BEFORE_VOTES, Window.BEFORE_REFERENDUM, Window.AFTER, Window.AFTER_COMBAT, Window.PREVENT, Window.ENTERS, Window.PAYING,
                Window.COMBAT, Window.AS_PLAYED, Window.BLOCKED, Window.WOULD_BURN, Window.BLOOD_HUNT_BURNS, Window.WOULD_GAIN).contains(w)
                && !actionMinionOk(g, seat, w, minion, play, card)) {
            return false;
        }
        if (play.condition() != null && !Eval.bool(g, play.condition(), env)
                || play.requires() != null && !Eval.bool(g, play.requires(), env)
                // the cost is checked with the targets bound: it may name one ("lock another copy of this ally":
                // Bone Shambler; "discard a card requiring Oblivion": Roger de Camden)
                || !exists(g, play.targets(), 0, env, e -> payable(g, play.cost(), e) && limitsOk(g, play.limits(), e, card, index, seat))) {
            return false;
        }
        // "lock this card to take an action" (Enkil Cog): only if the minion could take one now
        if (Prims.contains(play.effect(), "take_action") && (minion < 0 || TakeActionTask.choices(g, minion).options().isEmpty())) {
            return false;
        }
        Prims.Shape shape = Prims.shape(g, play.effect(), env);
        if ((w == Window.REACT || w == Window.REACT_DECLINED) && Prims.contains(play.effect(), "attempt_block")) {
            return true; // its intercept is for the block it declares (Guard Duty), so it is needed
        }
        if (play.when().timing().name().equals("block_attempted")) {
            return true; // "as a minion attempts to block": during the attempt, whoever it helps (as cards)
        }
        return switch (w) {
            case PHASE, ANNOUNCED, POLLING, BEFORE_VOTES, BEFORE_REFERENDUM, AFTER, AFTER_COMBAT, PREVENT, ENTERS, PAYING, COMBAT, AS_PLAYED, BLOCKED, WOULD_SUCCEED, WOULD_BURN, BLOOD_HUNT_BURNS, WOULD_GAIN -> true;
            // stealth when it is needed; or taking the blocker away (Puppet Master, LSJ 20080326)
            case STEALTH -> shape.stealth() > 0 || Prims.contains(play.effect(), "take_control")
                    && g.action != null && g.action.blocker >= 0
                    && env.get("self") instanceof Eval.CardRef self && g.card(self.iid()).host == g.action.blocker;
            case INTERCEPT -> shape.intercept() > 0;
            default -> shape.anyTime();
        };
    }

    /** An ability of a card on a minion, used during an action, is that minion's: acting, blocking, or reacting. */
    private static boolean actionMinionOk(Game g, int seat, Window w, int minion, Ir.Play play, int card) {
        ActionState act = g.action;
        if (act == null) {
            return false;
        }
        if (minion >= 0 && CardPlays.otherMinion(play.requires())) {
            // "give another acting minion +1 bleed" (The Horde): the acting Methuselah's other minion, ready or in torpor
            // (G00027)
            return switch (w) {
                case ACTING, BLOCKS_DECLINED, STEALTH -> act.actingSeat == seat && minion != act.acting;
                default -> false;
            };
        }
        if (minion < 0 || g.controller(minion) != seat) {
            // a card on no minion (a location: Anarch Railroad; a granted ability: Enchanting Gaze), or on another
            // Methuselah's minion and used by its own controller (Melange's +1 bleed for the vampire that blocked): its
            // user's side of the action, the acting Methuselah's in their windows, the others' in theirs
            return switch (w) {
                case ACTING, BLOCKS_DECLINED, STEALTH, WOULD_SUCCEED -> act.actingSeat == seat;
                case INTERCEPT -> act.blocker >= 0 && g.controller(act.blocker) == seat;
                case REACT, REACT_DECLINED -> act.actingSeat != seat;
                default -> false;
            };
        }
        return switch (w) {
            case ACTING, BLOCKS_DECLINED, STEALTH, WOULD_SUCCEED -> act.actingSeat == seat && minion == act.acting;
            // or a reaction of another ready unlocked minion that gives the blocker intercept (Donate [REACTION]: "give
            // another mortal you control +1 intercept"), only as reactions can be used (LSJ 20070403)
            case INTERCEPT -> minion == act.blocker || act.blocker >= 0 && !play.targets().isEmpty()
                    && g.controller(act.blocker) == seat && g.mayReact(seat).contains(minion);
            // an ability that is not a reaction card may be used locked when its card says so (Maris Streck, ANK 20220705;
            // Helena "if locked"): tag usable_locked
            case REACT, REACT_DECLINED -> act.actingSeat != seat && (g.mayReact(seat).contains(minion)
                    || g.program(card).tags().contains("usable_locked") && g.readyMinions(seat).contains(minion)
                    // "unlock and attempt to block" (Guard Duty): a locked bearer, if it may block the action
                    // (Daring the Dawn, LSJ 20010714-2)
                    || Prims.contains(play.effect(), "unlock") && g.readyMinions(seat).contains(minion)
                    // a wake is for a locked minion ("lock three of his or her Aye to be able to play reaction cards and
                    // block as if unlocked": Aye)
                    || Prims.contains(play.effect(), "wake") && g.readyMinions(seat).contains(minion))
                    && (!Prims.contains(play.effect(), "attempt_block") || CardPlays.mayBlockWith(g, seat, minion));
            default -> false;
        };
    }

    private static boolean inWindow(Game g, Window w, Ir.TimingUse when, Map<String, Object> env) {
        String t = when.timing().name();
        return switch (w) {
            case PHASE -> {
                if (t.equals("any_time")) {
                    yield true; // no timing given: whenever its controller has the impulse (here: in the phases)
                }
                if (!t.equals(g.phase.name().toLowerCase(java.util.Locale.ROOT) + "_phase")) {
                    yield false;
                }
                if (when.args().size() > 1 && when.args().get(1) != null && Eval.bool(g, when.args().get(1), env)) {
                    yield true; // any Methuselah's phase
                }
                Ir.Expr player = when.args().isEmpty() ? null : when.args().getFirst();
                int whose = player == null ? ((Eval.Meth) env.get("you")).seat() : Prims.seatArg(g, player, env);
                yield whose == g.turnPlayer;
            }
            case ANNOUNCED -> t.equals("action_announced");
            case POLLING -> t.equals("polling") && g.referendum != null && !g.referendum.resolved;
            case BEFORE_VOTES -> t.equals("before_votes_cast") && g.referendum != null && !g.referendum.resolved;
            case BEFORE_REFERENDUM -> (t.equals("before_referendum") || t.equals("any_time")) && g.action != null;
            case AFTER -> t.equals("after_resolution");
            case WOULD_SUCCEED -> t.equals("bleed_would_succeed");
            case WOULD_BURN -> t.equals("would_burn") && g.wouldBurn >= 0 && !g.burnAverted;
            case WOULD_GAIN -> t.equals("blood_would_gain") && g.wouldGain >= 0;
            case BLOOD_HUNT_BURNS -> t.equals("blood_hunt_burns") && g.bloodHuntBurning >= 0 && !g.bloodHuntCancelled;
            // "after a combat involving this vampire ends" (Monster): the after-combat window of a blocked action
            case AFTER_COMBAT -> t.equals("after_combat");
            case BLOCKED -> t.equals("blocked_before_resolution") && g.action != null && g.action.blocker >= 0;
            case ENTERS -> t.equals("enters_play") && env.get("self") instanceof Eval.CardRef c && c.iid() == g.entering;
            // damage resolution is a stage where its Methuselah has the impulse, so an ability with no timing is usable
            // there too, before the damage is mended (The Coven, PIB 20121031)
            case PREVENT -> (t.equals("damage_prevention") || t.equals("any_time")) && g.combat != null && g.combat.preventing >= 0;
            case PAYING -> t.equals("paying_cost") && g.paying >= 0;
            // "you can lock this location before range is determined to end a combat" (Garibaldi-Meucci Museum)
            case COMBAT -> g.combat != null && (t.equals(g.combat.step) || t.equals("combat") // "when combat": any step
                    // "during your minion phase" (Puppet Master): in combat too (G00108, LSJ 20020618)
                    || t.equals("minion_phase") && g.phase == Phase.MINION && ownMinionPhase(g, when, env));
            case AS_PLAYED -> t.equals("as_played") && !g.asPlayed.isEmpty() && !g.asPlayed.getLast().cancelled();
            // an ability with no timing is usable whenever its controller has the impulse, during an action too (War
            // Ghoul against Entrancement, PIB 20121031; Alexandra, TOM 19960214): in the acting and reacting windows
            case BLOCKS_DECLINED, REACT_DECLINED -> t.equals("during_action") || t.equals("blocks_declined") || t.equals("any_time");
            case STEALTH, INTERCEPT -> t.equals("during_action") || t.equals("block_attempted") && g.action != null
                    && g.action.blocker >= 0
                    // Puppet Master on the minion attempting to block (G00108, LSJ 20080326)
                    || w == Window.STEALTH && t.equals("minion_phase") && g.phase == Phase.MINION && ownMinionPhase(g, when, env);
            case ACTING, REACT -> t.equals("during_action") || t.equals("any_time")
                    // "during your next minion phase" (Puppet Master): at any point of it, during an action too (G00108,
                    // LSJ 20001201), on the acting Methuselah's side, or on the reacting side when another Methuselah
                    // acts in the turn player's minion phase (Madness Network; PIB 20150501)
                    || t.equals("minion_phase") && g.phase == Phase.MINION && ownMinionPhase(g, when, env);
            default -> t.equals("during_action");
        };
    }

    /** "During your minion phase": the user's own (a timing for any Methuselah's phase, Enkil Cog's, is not this one). */
    private static boolean ownMinionPhase(Game g, Ir.TimingUse when, Map<String, Object> env) {
        if (when.args().size() > 1 && when.args().get(1) != null) {
            return false;
        }
        Ir.Expr player = when.args().isEmpty() ? null : when.args().getFirst();
        int whose = player == null ? ((Eval.Meth) env.get("you")).seat() : Prims.seatArg(g, player, env);
        return whose == g.turnPlayer;
    }

    static void checkRunnable(Ir.Play play) {
        boolean political = play.act() != null && play.act().kind().equals("political");
        if (!political && (!CardPlays.empty(play.terms()) || !CardPlays.empty(play.passes())) || play.replaceUntil() != null) {
            throw new Unsupported("not runnable yet");
        }
        if (political) {
            Prims.check(play.terms());
            Prims.check(play.passes());
        }
        for (Ir.Limit l : play.limits()) {
            if (!CardPlays.SCOPES.contains(l.scope())) {
                throw new Unsupported("limit per " + l.scope());
            }
        }
        Prims.checkTargets(play.targets());
        if (play.condition() != null) {
            Prims.checkExpr(play.condition());
        }
        if (play.requires() != null) {
            Prims.checkExpr(play.requires());
        }
        Prims.check(play.cost());
        Prims.check(play.effect());
        if (play.act() != null) {
            Prims.check(play.act().modifiers());
        }
    }

    // ---- actions ------------------------------------------------------------------------------------------------

    /** Abilities that are actions (Pentex's "burn this card as a (D) action"), for the minions given. */
    static List<CardPlays.ActionPlay> actions(Game g, int seat, List<Integer> minions) {
        List<CardPlays.ActionPlay> out = new ArrayList<>();
        for (int card : inPlay(g)) {
            Ir.CardProgram program = g.find(card).orElse(null);
            if (program == null || program.modes().isEmpty() || Statics.silenced(g, card)) {
                continue;
            }
            if (program.tags().contains("title") && g.card(card).zone == Zone.ON_CARD && g.isVampire(g.card(card).host)
                    && !g.holdsTitleFrom(card)) {
                continue; // a contested title card is face down, out of play: its action can't be used (LSJ 20070808-2)
            }
            List<Ir.Ability> abilities = mode(g, card).abilities();
            for (int i = 0; i < abilities.size(); i++) {
                Ir.Ability a = abilities.get(i);
                Ir.Play play = a.play();
                if (play.act() == null) {
                    continue;
                }
                for (int m : minions) {
                    if (program.tags().contains("gehenna") && Statics.has(g, "immune_to_gehenna", m)) {
                        continue; // she can't take actions a Gehenna event provides (Karen Suadela, LSJ 20081124)
                    }
                    try {
                        checkRunnable(play);
                        Map<String, Object> env = env(g, card, m);
                        env.remove("action");
                        env.put("you", new Eval.Meth(seat));
                        env.put("user", new Eval.Meth(seat));
                        // a political action: a ready vampire, one each turn (Rulebook p. 22)
                        if (play.act().kind().equals("political")
                                && (!g.isVampire(m) || g.card(m).politicalTurn == g.turnNumber
                                || Statics.has(g, "cannot_take_political_actions", m))) {
                            continue;
                        }
                        // "any minion can ...": the ability belongs to whoever acts, unless it names who may use it
                        if (!g.mayTake(m, "ability:" + card + ":" + i)
                                || play.act().directed() && Statics.has(g, "cannot_take_directed_actions", m)
                                || !play.act().directed() && !"hunt".equals(play.act().kind())
                                && Statics.has(g, "cannot_take_undirected_actions", m)
                                || a.by() != null && Prims.seatArg(g, a.by(), env) != seat && Prims.seatArg(g, a.by(), env) != ANYONE
                                || play.condition() != null && !Eval.bool(g, play.condition(), env)
                                || play.requires() != null && !Eval.bool(g, play.requires(), env)
                                || !payable(g, play.cost(), env)
                                || stealsFromItself(g, play, card, seat)
                                || play.act().kind().equals("political") && !CardPlays.termsPossibleFor(g, play.terms(), env, m, seat)
                                || !exists(g, actionTargets(play), 0, env, e -> limitsOk(g, play.limits(), e, card, -1, seat))
                                || !Choices.targetsExist(g, actionTargets(play), 0, env, seat)) {
                            continue;
                        }
                        // an action directed at a card is directed at its controller; at your own card, it is
                        // blocked as an undirected one, by your prey and predator (Rulebook p. 24)
                        int target = -1;
                        // "directed at m" (Talbot's Chainsaw's "enter combat with a minion as a (D) action"): the
                        // Methuselah chosen as the action is announced, as for action cards (ActionTask)
                        if (play.act().directed() && play.act().at() == null) {
                            int owner = g.controller(card);
                            target = owner == seat ? -1 : owner;
                        }
                        String kind = play.act().kind();
                        // one bleed action each turn; a bleed is directed at the prey by default (Rulebook p. 20)
                        if (kind.equals("bleed")) {
                            target = play.act().at() == null ? g.prey(seat) : -1;
                            if (g.card(m).bledTurn == g.turnNumber || play.act().at() == null && (target < 0 || Statics.cannotBleed(g, m, target))) {
                                continue;
                            }
                        }
                        out.add(new CardPlays.ActionPlay(card, i, m, kind, target, kind.equals("political")
                                ? g.name(m) + " calls a referendum on " + g.name(card)
                                : m == card && a.label() != null && !a.label().isEmpty()
                                ? g.name(m) + " action: " + a.label() // its own action (Nephandus "burn a vampire in torpor")
                                : kind.equals("other") // what it does is the ability's name: "uses Creeping Sabotage "burn""
                                ? g.name(m) + " uses " + g.name(card) + (a.label() == null || a.label().isEmpty() ? "" : " \"" + a.label() + "\"")
                                : g.name(m) + " " + kind + "s " + g.name(card)));
                    } catch (RuntimeException e) {
                        g.leaveOut(e, card); // not offered
                    }
                }
            }
        }
        return out;
    }

    /**
     * "You cannot steal a card from yourself" (Rulebook p. 44, Steal): an action, or a referendum, that hands the card to
     * whoever controls it already is not offered (Powerbase: Tshwane, Powerbase: Berlin). Only what it does whatever
     * happens counts, not what stands behind a condition or a choice.
     */
    private static boolean stealsFromItself(Game g, Ir.Play play, int card, int seat) {
        return g.controller(card) == seat && (takesItself(play.effect()) || takesItself(play.passes()));
    }

    private static boolean takesItself(Ir.Effect e) {
        return switch (e) {
            case Ir.Seq s -> s.steps().stream().anyMatch(Abilities::takesItself);
            case Ir.Together t -> t.parts().stream().anyMatch(Abilities::takesItself);
            case Ir.Invoke i -> i.primitive().name().equals("take_control") && i.args().get(0) instanceof Ir.Var v && v.name().equals("self")
                    && actors(i.args().get(1));
            case null, default -> false;
        };
    }

    /** The Methuselah whose minion acts: {@code you}, {@code this.controller}, {@code action.acting.controller}. */
    private static boolean actors(Ir.Expr e) {
        return e instanceof Ir.Var v && (v.name().equals("you") || v.name().equals("user"))
                || e instanceof Ir.Prop p && p.property().name().equals("controller")
                && (p.target() instanceof Ir.Var v && v.name().equals("this")
                || p.target() instanceof Ir.Prop a && a.property().name().equals("acting") && a.target() instanceof Ir.Var x && x.name().equals("action"));
    }

    /**
     * An ability action's targets as {@code ActionTask} chooses them: the target Methuselah first, then the card's, each
     * without the minions the actor's actions can't target (Secure Haven). Checked as the action is offered, so a hunt
     * with no younger vampire to steal from but one under Secure Haven (Restricted Vitae) is not offered.
     */
    private static List<Ir.Target> actionTargets(Ir.Play play) {
        List<Ir.Target> out = new ArrayList<>();
        if (play.act().at() != null) {
            out.add(play.act().at());
        }
        out.addAll(play.targets());
        return out;
    }

    /** How much a paying_cost ability takes off: the amount of its {@code reduce_cost}, 0 if none. */
    static int reductionOf(Game g, Use u) {
        Ir.Ability a = ability(g, u.card(), u.index());
        Map<String, Object> env = env(g, u);
        int[] r = {0};
        find(a.play().effect(), inv -> {
            if (inv.primitive().name().equals("reduce_cost") && inv.args().size() > 1) {
                r[0] += Eval.integer(g, inv.args().get(1), env);
            }
        });
        if (r[0] > 0 && a.play().limits().isEmpty()) {
            // paid with a counter each use and with no limit (Ravnos Carnival): usable once per counter
            int[] each = {0};
            find(a.play().cost(), inv -> {
                if (inv.primitive().name().equals("remove_counters") && inv.args().size() > 1
                        && (inv.args().size() < 3 || inv.args().get(2) == null)) {
                    each[0] += Eval.integer(g, inv.args().get(1), env);
                }
            });
            if (each[0] > 0) {
                r[0] *= g.card(u.card()).counters / each[0];
            }
        }
        return r[0];
    }

    private static void find(Ir.Effect e, java.util.function.Consumer<Ir.Invoke> f) {
        switch (e) {
            case null -> {
            }
            case Ir.Seq s -> s.steps().forEach(x -> find(x, f));
            case Ir.Together t -> t.parts().forEach(x -> find(x, f));
            case Ir.Invoke inv -> f.accept(inv);
            default -> {
            }
        }
    }

    static String actionId(CardPlays.ActionPlay a) {
        return "useact:" + a.card() + ":" + a.mode() + ":" + a.minion();
    }

    // ---- costs and limits ---------------------------------------------------------------------------------------

    /** Whether a cost can be paid: "Lock X to do Y" needs X unlocked (p. 16); pool, blood and transfers must be there. */
    static boolean payable(Game g, Ir.Effect e, Map<String, Object> env) {
        return switch (e) {
            case null -> true;
            case Ir.Seq s -> s.steps().stream().allMatch(x -> payable(g, x, env));
            case Ir.Together t -> t.parts().stream().allMatch(x -> payable(g, x, env));
            case Ir.Either x -> x.options().stream().anyMatch(o -> payable(g, o, env));
            case Ir.If i -> payable(g, Eval.bool(g, i.condition(), env) ? i.then() : i.otherwise(), env);
            case Ir.Choose c -> Choices.candidates(g, c.name(), c.type(), c.zone(), c.where(), env).stream().anyMatch(o -> {
                Map<String, Object> e2 = new HashMap<>(env);
                e2.put(c.name(), o);
                return payable(g, c.body(), e2);
            });
            case Ir.Invoke inv -> {
                List<Ir.Expr> a = inv.args();
                yield switch (inv.primitive().name()) {
                    case "lock" -> !g.card(Prims.cardArg(g, a.get(0), env)).locked;
                    case "lock_named_on" -> Prims.namedOn(g, Prims.cardArg(g, a.get(0), env), String.valueOf(Eval.expr(g, a.get(1), env)),
                            env).size() >= Prims.intArg(g, a.get(2), env);
                    case "burn_pool" -> g.player(Prims.seatArg(g, a.get(0), env)).pool >= Prims.intArg(g, a.get(1), env);
                    case "burn_blood" -> g.card(Prims.cardArg(g, a.get(0), env)).counters >= Prims.intArg(g, a.get(1), env);
                    case "burn_conviction" -> g.conviction(Prims.cardArg(g, a.get(0), env)) >= Prims.intArg(g, a.get(1), env);
                    // transfers are the turn player's, in their influence phase (Whispers of the Nictuku: "any Methuselah ... during
                    // his or her influence phase")
                    case "spend_transfers" -> g.player(g.turnPlayer).transfers >= Prims.intArg(g, a.get(0), env);
                    // a master phase action of the Methuselah's own master phase
                    case "spend_master_phase_action" -> g.phase == Phase.MASTER && g.turnPlayer == Prims.seatArg(g, a.get(0), env)
                            && g.masterActionsLeft > 0;
                    // the discard phase action of the Methuselah's own discard phase, not used yet (The Uncoiling)
                    case "spend_discard_phase_action" -> g.phase == Phase.DISCARD
                            && g.turnPlayer == Prims.seatArg(g, a.get(0), env) && !g.discardActionUsed;
                    case "remove_counters" -> {
                        CardInstance c = g.card(Prims.cardArg(g, a.get(0), env));
                        int n = Prims.intArg(g, a.get(1), env);
                        yield a.size() > 2 && a.get(2) != null ? c.kinds.getOrDefault(Prims.kindKey(g, a, env), 0) >= n
                                : c.counters >= n;
                    }
                    default -> true;
                };
            }
            default -> true;
        };
    }

    /** Whether the targets can be chosen so that {@code leaf} holds (a later target's {@code where} may name an earlier one). */
    static boolean exists(Game g, List<Ir.Target> targets, int index, Map<String, Object> env, Predicate<Map<String, Object>> leaf) {
        if (index == targets.size()) {
            return leaf.test(env);
        }
        Ir.Target t = targets.get(index);
        for (Object o : Choices.targetCandidates(g, t, env, -1)) {
            Map<String, Object> e = new HashMap<>(env);
            e.put(t.name(), o);
            if (exists(g, targets, index + 1, e, leaf)) {
                return true;
            }
        }
        return false;
    }

    static boolean limitsOk(Game g, List<Ir.Limit> limits, Map<String, Object> env, int card, int index, int user) {
        for (Ir.Limit l : limits) {
            String key = key(g, l, env, card, index, user);
            if (g.uses.stream().filter(key::equals).count() >= l.count()) {
                return false;
            }
        }
        return true;
    }

    static void recordUse(Game g, List<Ir.Limit> limits, Map<String, Object> env, int card, int index, int user) {
        for (Ir.Limit l : limits) {
            g.uses.add(key(g, l, env, card, index, user));
        }
    }

    /**
     * One use of a limit: its scope instance (this turn, this action), its subject (the card, the minion, the
     * player) and what it counts (this ability, or every card with the shared tag: "only one hunting ground").
     */
    private static String key(Game g, Ir.Limit l, Map<String, Object> env, int card, int index, int user) {
        String scope = switch (l.scope()) {
            case "turn" -> "turn:" + g.turnNumber;
            case "action" -> {
                if (g.action == null && g.combat != null) {
                    yield "combat:" + g.combat.id; // a combat outside an action
                }
                if (g.action == null) {
                    throw new Unsupported("limit per action outside an action");
                }
                yield "action:" + g.action.id;
            }
            case "combat" -> {
                if (g.combat == null) {
                    throw new Unsupported("limit per combat outside combat");
                }
                yield "combat:" + g.combat.id;
            }
            case "round" -> {
                if (g.combat == null) {
                    throw new Unsupported("limit per round outside combat");
                }
                yield "combat:" + g.combat.id + ":round:" + g.combat.round;
            }
            case "game" -> "game";
            case "referendum" -> {
                if (g.referendum == null) {
                    throw new Unsupported("limit per referendum outside a referendum");
                }
                yield "referendum:" + g.referendum.id;
            }
            case "unlock_cycle" -> {
                // "between their unlock phases": the minion's controller's unlock phases
                int seat = g.controller(minionOf(g, env));
                yield "cycle:" + seat + ":" + g.player(seat).unlocks;
            }
            default -> throw new Unsupported("limit per " + l.scope());
        };
        String subject = switch (l.subject() == null ? "card" : l.subject()) {
            case "minion" -> "minion:" + minionOf(g, env);
            case "player" -> "player:" + user;
            default -> "card:" + card;
        };
        // "per name" counts every copy and every mode of the card ("only one Immortal Grapple each round"); a card played
        // from hand (card < 0: its id) counts every mode too, so "a vampire can play only one Quickness each round"
        // (per minion) holds for [cel] and [CEL] together
        // "per mode": each mode by itself ("only one Hell-for-Leather can be played at a given Discipline each combat")
        String what = l.sharedTag() != null ? "tag:" + l.sharedTag() : "mode".equals(l.subject()) ? "mode:" + card + ":" + index
                : "name".equals(l.subject()) || card < 0 ? "name:" + card : "ability:" + card + ":" + index;
        return scope + ":" + subject + ":" + what;
    }

    /** The key of "limit 1 per turn per minion shared <tag>" for that minion (Poacher's Hunting Ground). */
    static String sharedTurnKey(Game g, int minion, String tag) {
        return "turn:" + g.turnNumber + ":minion:" + minion + ":tag:" + tag;
    }

    /** The minion a "per minion" limit counts: the one using it, else the minion it targets. */
    private static int minionOf(Game g, Map<String, Object> env) {
        if (env.get("this") instanceof Eval.CardRef c) {
            return c.iid();
        }
        for (Map.Entry<String, Object> e : new java.util.TreeMap<>(env).entrySet()) {
            if (e.getValue() instanceof Eval.CardRef c && g.isMinion(c.iid())
                    && !List.of("self", "bearer").contains(e.getKey())) {
                return c.iid();
            }
        }
        // a location's ability used for the acting minion: "a minion can unlock only once this way each turn" (The British
        // Museum, London)
        if (env.get("action") instanceof Eval.ActionRef && g.action != null) {
            return g.action.acting;
        }
        throw new Unsupported("limit per minion without a minion");
    }
}

