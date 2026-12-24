package com.github.enerccio.vtes.engine;

import com.github.enerccio.vtes.cards.CardType;
import com.github.enerccio.vtes.cards.DisciplineLevel;
import com.github.enerccio.vtes.dsl.ir.Ir;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Which cards a Methuselah may play now, and in which mode with which minion. A card's whole program must be runnable
 * by the kernel ({@link Prims#check}); otherwise it is left out, never guessed.
 */
final class CardPlays {

    /**
     * Where the play happens (Rulebook pp. 25-26). ACTING / BLOCKS_DECLINED: the acting Methuselah's action modifiers in
     * state A / C; STEALTH: theirs during a block attempt; INTERCEPT: the blocker's reactions during a block attempt;
     * REACT / REACT_DECLINED: other Methuselahs' reactions in state A / C; MASTER: a master phase action; ANNOUNCED /
     * ANNOUNCED_REACT: cards played "as the action is announced", before any other (p. 24); POLLING: the polling step of
     * the referendum (p. 27); AFTER: after the action's resolution. In POLLING and AFTER the acting Methuselah plays
     * action modifiers with the acting minion and the others reactions (p. 28). AS_PLAYED: another card's "as played"
     * window, for cancels only (p. 16): combat cards by the Methuselah's combatant, out-of-turn master cards.
     */
    enum Window { ANNOUNCED, ANNOUNCED_REACT, ACTING, BLOCKS_DECLINED, STEALTH, INTERCEPT, REACT, REACT_DECLINED, POLLING, AFTER,
        /** The sub-step of polling before votes and ballots are cast (Rulebook p. 27; Closed Session). */
        BEFORE_VOTES,
        /** After the combat resulting from a block, during the action (Cats' Guidance, Shadow Boxing). */
        AFTER_COMBAT,
        BLOCKED, BLOCKED_REACT, MASTER, DISCARD, AS_PLAYED,
        /**
         * The turn player's minion phase, between actions: an out-of-turn master card whose text lets it be played then
         * (Emergency Preparations: "you may play this card during your minion phase"; ENGINE-CONV-030).
         */
        MINION_PHASE,
        /** A Methuselah would be ousted ({@link Game#beingOusted}): only out-of-turn master cards for that moment (Life Boon). */
        OUSTING,
        /** A block attempt, for the side it already favours: only cards usable as a minion attempts to block. */
        ATTEMPT,
        /** A passed blood hunt would burn the controller's vampire: cards played instead (Lay Low), whatever their type. */
        BLOOD_HUNT_BURNS,
        /** After a diablerie, before its blood hunt: the diablerist's cards (Ritual of the Bitter Rose). */
        DIABLERIE_BEGINS,
        /** A vampire would be burned (Reform Body): its controller, with that vampire, in or out of combat. */
        WOULD_BURN,
        /** The turn player has just moved a vampire from the uncontrolled region in the influence phase (Proxy Kissed). */
        INFLUENCED,
        /** A vampire has burned another by diablerie, before the blood hunt: the burner's cards (Soul Stealing). */
        VAMPIRE_BURNED,
        /** After a diablerie, before its blood hunt: out-of-turn master cards of any Methuselah (Subdued by the Blood). */
        DIABLERIZED,
        TITLED_LEFT,
        /** A bleed would be successful: the acting Methuselah's action modifiers (Spying Mission [OBF], FAQ p. 50). */
        BLEED_WOULD_SUCCEED,
        /** During an action a vampire would gain blood: replacements of the gain (Final Loosening [aus]; {@link GainWindow}). */
        BLOOD_WOULD_GAIN,
        /** A combat's strikes are declared, before they resolve: out-of-turn master cards (Rötschreck, LSJ 19990217). */
        STRIKE_DECLARED,
        /**
         * A step of combat that alternates (before range, the torpor window...): out-of-turn master cards timed for that
         * step (Frenzy before range, Minor Boon as a vampire goes to torpor), by any Methuselah but the turn player.
         */
        COMBAT_STEP,
        /**
         * A step of combat: reactions by a Methuselah's ready minions outside the combat, timed for that step (Legacy of
         * Power: "only usable when another vampire you control enters combat", played during combat, ANK 20200109).
         */
        COMBAT_REACT,
        /** The turn player's influence phase: out-of-turn master cards usable then (Hanging Fermata). */
        INFLUENCE }

    /** @param minion the minion playing it, -1 for a master card */
    record Play(int card, int mode, int minion, int x) {
        /** A card with a fixed cost. */
        Play(int card, int mode, int minion) {
            this(card, mode, minion, -1);
        }

        String id() {
            return "play:" + card + ":" + mode + ":" + minion + (x >= 0 ? ":" + x : "");
        }

        static Play parse(String id) {
            String[] p = id.split(":");
            return new Play(Integer.parseInt(p[1]), Integer.parseInt(p[2]), Integer.parseInt(p[3]),
                    p.length > 4 ? Integer.parseInt(p[4]) : -1);
        }
    }

    /** The card's blood or pool cost is X, chosen as it is played (Awe, Monkey Wrench; G00032: 0 or more). */
    static boolean xCost(Ir.CardProgram program) {
        return "X".equals(program.traits().bloodCost()) || "X".equals(program.traits().poolCost());
    }

    private CardPlays() {
    }

    static List<Question.Option> options(Game g, List<Play> plays) {
        List<Question.Option> out = new ArrayList<>();
        for (Play p : plays) {
            out.add(Question.Option.of(p.id(), label(g, p)));
        }
        return out;
    }

    /** A mode's markers as labels show them: its Disciplines, then its name in quotes (Charnas the Imp "another's"). */
    static String selector(Ir.ModeProgram mode) {
        String sel = String.join("", mode.selector().disciplines().stream().map(DisciplineLevel::toString).toList());
        if (mode.selector().label() != null) {
            sel = (sel.isEmpty() ? "" : sel + " ") + "\"" + mode.selector().label() + "\"";
        }
        return sel;
    }

    static String label(Game g, Play p) {
        Ir.ModeProgram mode = g.program(p.card).modes().get(p.mode);
        String sel = selector(mode);
        return "play " + g.name(p.card) + (sel.isEmpty() ? "" : " " + sel) + (p.minion < 0 ? "" : " with " + g.name(p.minion))
                + (p.x >= 0 ? " (X = " + p.x + ")" : "")
                + (g.inscriptionBearer(p.card) >= 0 ? " from " + g.name(g.card(p.card).host) : "");
    }

    static List<Play> legal(Game g, int seat, Window w) {
        ActionState a = g.action;
        List<Play> out = new ArrayList<>();
        List<Integer> minions = new ArrayList<>();
        CardType type;
        switch (w) {
            case POLLING, BEFORE_VOTES, AFTER, AFTER_COMBAT -> {
                ReferendumState r = g.referendum;
                if (a == null || (w == Window.AFTER_COMBAT ? !a.blocked
                        : w != Window.AFTER ? r == null || r.resolved : !a.resolved)) {
                    return out;
                }
                if (w != Window.AFTER && w != Window.AFTER_COMBAT && !r.political) {
                    return out; // a blood hunt is not an action: no action modifiers or reactions (Rulebook p. 35)
                }
                if (a.actingSeat == seat) {
                    minions.add(a.acting);
                    {
                        // "only usable by a ready unlocked vampire other than the acting minion" (Hidden Lurker), "usable
                        // by a ready vampire other than the acting minion" in polling (Echo of Harmonies [mel], locked
                        // too: LSJ 19980210); only modes that say so (below)
                        for (int m : g.readyMinions(seat)) {
                            if (m != a.acting) {
                                minions.add(m);
                            }
                        }
                    }
                    type = CardType.ACTION_MODIFIER;
                } else {
                    minions.addAll(g.readyMinions(seat)); // the locked ones only for wakes and locked-only cards
                    type = CardType.REACTION;
                }
            }
            case ANNOUNCED, ACTING, BLOCKS_DECLINED, STEALTH, BLOCKED -> {
                if (a == null || a.actingSeat != seat) {
                    return out;
                }
                minions.add(a.acting);
                // "only usable by a ready vampire other than the acting minion" (Cloak the Gathering [OBF]): the acting
                // Methuselah's other ready vampires, locked ones too (LSJ 19990425, RTR 19941109); only such modes
                for (int m : g.readyMinions(seat)) {
                    if (m != a.acting) {
                        minions.add(m);
                    }
                }
                type = CardType.ACTION_MODIFIER;
            }
            case INTERCEPT -> {
                // a card blocking as a vampire (Unleash Hell's Fury) plays no cards
                if (a == null || a.blocker < 0 || g.controller(a.blocker) != seat || !g.isMinion(a.blocker)) {
                    return out;
                }
                minions.add(a.blocker);
                // "give another minion +1 intercept", "an Anarch you control gets +1 intercept" (Organized Resistance): the
                // blocker's Methuselah's other minions, for such cards only (the example of p. 26: Ayelech)
                for (int m : g.readyMinions(seat)) {
                    if (m != a.blocker) {
                        minions.add(m);
                    }
                }
                type = CardType.REACTION;
            }
            case ATTEMPT -> {
                if (a == null || a.blocker < 0) {
                    return out;
                }
                boolean acting = a.actingSeat == seat;
                if (!acting && !g.isMinion(a.blocker)) {
                    return out;
                }
                minions.add(acting ? a.acting : a.blocker);
                type = acting ? CardType.ACTION_MODIFIER : CardType.REACTION;
            }
            case ANNOUNCED_REACT, REACT, REACT_DECLINED, BLOCKED_REACT -> {
                // reactions: other Methuselahs' ready unlocked minions (Rulebook p. 25); woken ones as though
                // unlocked (glossary p. 44); locked ones for cards "only usable by a locked minion"
                if (a == null || a.actingSeat == seat) {
                    return out;
                }
                minions.addAll(g.readyMinions(seat));
                type = CardType.REACTION;
            }
            case MASTER -> {
                minions.add(-1);
                type = CardType.MASTER;
            }
            case DISCARD -> {
                minions.add(-1);
                type = CardType.EVENT;
            }
            case MINION_PHASE -> {
                // still an out-of-turn master card: the one allowed before your next master phase (Rulebook p. 9)
                if (seat != g.turnPlayer || g.action != null || g.player(seat).outOfTurnPlayed) {
                    return out;
                }
                minions.add(-1);
                type = CardType.MASTER;
            }
            case OUSTING, STRIKE_DECLARED -> type = CardType.MASTER; // out-of-turn master cards only, below
            case INFLUENCED -> {
                if (g.influenced < 0 || seat != g.turnPlayer) {
                    return out;
                }
                type = CardType.MASTER;
            }
            case INFLUENCE -> {
                if (seat != g.turnPlayer || g.action != null || g.phase != Phase.INFLUENCE) {
                    return out;
                }
                type = CardType.MASTER;
            }
            case COMBAT_REACT -> {
                CombatState c = g.combat;
                if (c == null) {
                    return out;
                }
                for (int m : g.readyMinions(seat)) {
                    if (c.side(m) < 0) {
                        minions.add(m);
                    }
                }
                type = CardType.REACTION;
            }
            case COMBAT_STEP -> {
                // out-of-turn master cards (below), and combat cards that "may be played even if you are not involved
                // in the current combat" (Nosferatu Putrescence, tag outsider) by a Methuselah with no minion in it
                type = CardType.COMBAT;
                CombatState c = g.combat;
                if (c != null && g.controller(c.minions[0]) != seat && g.controller(c.minions[1]) != seat) {
                    minions.add(-1);
                }
                // combat cards "usable by a vampire not involved in the combat" (tag bystander: Octopod, Martyr's
                // Resilience, Coordinate Attacks): the Methuselah's ready minions outside the combat, combatant or not
                if (c != null) {
                    for (int m : g.readyMinions(seat)) {
                        if (c.side(m) < 0) {
                            minions.add(m);
                        }
                    }
                    // "can be used by a vampire in torpor" (Martyr's Resilience, LSJ 20020416; tag from_torpor)
                    for (int m : g.players.get(seat).cards(Zone.TORPOR)) {
                        minions.add(m);
                    }
                }
            }
            case BLOOD_HUNT_BURNS -> {
                // a card usable "when a blood hunt referendum passes and would burn this anarch" (Lay Low), an action
                // modifier though there is no action: played by the vampire itself
                if (g.bloodHuntBurning < 0) {
                    return out;
                }
                if (g.controller(g.bloodHuntBurning) == seat) {
                    minions.add(g.bloodHuntBurning);
                    type = CardType.ACTION_MODIFIER;
                } else {
                    type = CardType.MASTER; // out-of-turn master cards only, below (Absolution of the Diabolist)
                }
            }
            case WOULD_BURN -> {
                // "only usable if this vampire would be burned. Usable by a vampire in torpor. Usable by a locked vampire"
                if (g.wouldBurn < 0) {
                    return out;
                }
                if (g.controller(g.wouldBurn) != seat) {
                    // the opposing combatant: "only usable if the opposing ally is being burned" (Orgy of Blood)
                    CombatState c = g.combat;
                    if (c == null || c.side(g.wouldBurn) < 0 || g.controller(c.opponent(g.wouldBurn)) != seat) {
                        return out;
                    }
                    minions.add(c.opponent(g.wouldBurn));
                    type = CardType.COMBAT;
                } else if (!g.isVampire(g.wouldBurn)) {
                    // "only usable when an ally would be burned in combat" (Left for Dead): out-of-turn master cards
                    type = CardType.MASTER;
                } else {
                    minions.add(g.wouldBurn);
                    type = g.combat != null ? CardType.COMBAT : CardType.REACTION;
                }
            }
            case DIABLERIE_BEGINS -> {
                if (g.diablerieDone == null || g.controller(g.diablerieDone[0]) != seat) {
                    return out;
                }
                minions.add(g.diablerieDone[0]);
                type = g.combat != null ? CardType.COMBAT : CardType.ACTION_MODIFIER;
            }
            case DIABLERIZED -> {
                if (g.burnedBy == null || g.combat != null) {
                    return out;
                }
                type = CardType.MASTER;
            }
            case TITLED_LEFT -> {
                if (g.titledLeaving < 0 || g.titledLeavingSeat == seat) {
                    return out;
                }
                type = CardType.MASTER;
            }
            case VAMPIRE_BURNED -> {
                if (g.burnedBy == null || g.controller(g.burnedBy[0]) != seat) {
                    return out;
                }
                minions.add(g.burnedBy[0]);
                type = g.combat != null ? CardType.COMBAT : CardType.ACTION_MODIFIER;
            }
            case BLOOD_WOULD_GAIN -> {
                if (a == null || g.wouldGain < 0) {
                    return out;
                }
                if (a.actingSeat == seat) {
                    minions.add(a.acting);
                    type = CardType.ACTION_MODIFIER;
                } else {
                    minions.addAll(g.mayReact(seat));
                    type = CardType.REACTION;
                }
            }
            case BLEED_WOULD_SUCCEED -> {
                if (a == null) {
                    return out;
                }
                if (a.actingSeat == seat) {
                    minions.add(a.acting);
                    type = CardType.ACTION_MODIFIER;
                } else if (a.target == seat) {
                    minions.addAll(g.mayReact(seat)); // the bled Methuselah's reactions (Strix [STR])
                    type = CardType.REACTION;
                } else {
                    return out;
                }
            }
            case AS_PLAYED -> {
                // combat cards with the Methuselah's combatant; out-of-turn master cards below
                CombatState c = g.combat;
                if (c != null) {
                    for (int m : c.minions) {
                        if (g.controller(m) == seat) {
                            minions.add(m);
                        }
                    }
                    // and a minion outside the combat, for a card that says so (tag bystander: Bliss, ANK 20181101),
                    // one in torpor too (tag from_torpor, LSJ 20020416)
                    for (int m : g.readyMinions(seat)) {
                        if (!minions.contains(m)) {
                            minions.add(m);
                        }
                    }
                    minions.addAll(g.player(seat).zone(Zone.TORPOR));
                    type = CardType.COMBAT;
                } else if (a != null) {
                    // during an action: cancels "as it is played" by a ready minion, an action modifier for the acting
                    // Methuselah's (Touch of Clarity by a vampire other than the acting minion, LSJ 20090425), a reaction
                    // for the others'
                    minions.addAll(g.readyMinions(seat));
                    type = a.actingSeat == seat ? CardType.ACTION_MODIFIER : CardType.REACTION;
                } else {
                    // no action and no combat: a reaction "usable even though there is no action" (Rewind Time [TEM]),
                    // by a ready unlocked vampire; no wake to play it (PIB 20120808)
                    minions.addAll(g.mayReact(seat));
                    type = CardType.REACTION;
                }
            }
            default -> throw new IllegalStateException(w.toString());
        }
        Set<String> seen = new HashSet<>();
        for (int c : g.playable(seat)) {
            Ir.CardProgram card = g.find(c).orElse(null);
            if (card == null || !card.traits().types().contains(type)) {
                continue;
            }
            for (int i = 0; i < card.modes().size(); i++) {
                Ir.CardProgram program = card.as(i);
                if (w == Window.COMBAT_STEP && !program.tags().contains("outsider") && !program.tags().contains("bystander")) {
                    continue;
                }
                for (int m : minions) {
                    if (w == Window.COMBAT_STEP && (m < 0 ? !program.tags().contains("outsider") : !program.tags().contains("bystander"))) {
                        continue;
                    }
                    if (w == Window.COMBAT_STEP && m >= 0 && g.card(m).zone == Zone.TORPOR && !program.tags().contains("from_torpor")) {
                        continue;
                    }
                    if (w == Window.AS_PLAYED && g.combat != null && m >= 0 && g.combat.side(m) < 0
                            && (!program.tags().contains("bystander")
                            || g.card(m).zone == Zone.TORPOR && !program.tags().contains("from_torpor"))) {
                        continue;
                    }
                    if (a != null && m >= 0 && m != a.acting && type == CardType.ACTION_MODIFIER && w != Window.AS_PLAYED
                            && (program.modes().get(i).play() == null || !otherMinion(program.modes().get(i).play().requires()))) {
                        continue; // the acting minion's card, unless the mode is for another minion
                    }
                    // copies of a card in hand are the same play: offer one; a copy on an Inscription is another play
                    // (ANK 20180627-1)
                    if (!seen.add(program.id() + ":" + i + ":" + m + (g.inscriptionBearer(c) >= 0 ? ":ins" : ""))) {
                        continue;
                    }
                    // a cost of X: each X the cost can be paid with is a play of its own
                    int maxX = !xCost(program) ? -1 : "X".equals(program.traits().bloodCost())
                            ? (m < 0 ? -1 : g.card(m).counters) : g.player(seat).pool;
                    if (maxX >= 0 && m >= 0 && "X".equals(program.traits().bloodCost())) {
                        // a cost the minion doesn't pay in full: any X its blood still covers (Helena and Kindred
                        // Coercion, LSJ 20051117), up to the number of minions in play
                        int cap = g.card(m).counters + g.players.stream().mapToInt(p -> p.zone(Zone.READY).size()).sum();
                        while (maxX < cap && bloodCost(g, program, i, m, maxX + 1) <= g.card(m).counters) {
                            maxX++;
                        }
                    }
                    for (int x = xCost(program) ? 0 : -1; x <= maxX; x++) {
                        Play p = new Play(c, i, m, x);
                        try {
                            if (legal(g, seat, w, type, program, p)) {
                                out.add(p);
                            }
                        } catch (RuntimeException e) {
                            g.leaveOut(e, c); // the kernel cannot run this mode yet: not offered
                        }
                    }
                }
            }
        }
        // an ally of yours that would be burned in combat: combat cards of your ready minions outside the combat
        // (Heaven's Gate, tag bystander: "only usable by a ready unlocked vampire not involved in the combat")
        if (w == Window.WOULD_BURN && type == CardType.MASTER && g.combat != null && g.wouldBurn >= 0
                && g.controller(g.wouldBurn) == seat) {
            for (int c : g.playable(seat)) {
                Ir.CardProgram card = g.find(c).orElse(null);
                if (card == null || !card.traits().types().contains(CardType.COMBAT)) {
                    continue;
                }
                for (int i = 0; i < card.modes().size(); i++) {
                    Ir.CardProgram program = card.as(i);
                    if (!program.tags().contains("bystander")) {
                        continue;
                    }
                    for (int m : g.readyMinions(seat)) {
                        if (g.combat.side(m) >= 0 || !seen.add(program.id() + ":" + i + ":" + m)) {
                            continue;
                        }
                        Play p = new Play(c, i, m);
                        try {
                            if (legal(g, seat, w, CardType.COMBAT, program, p)) {
                                out.add(p);
                            }
                        } catch (RuntimeException e) {
                            g.leaveOut(e, c); // not offered
                        }
                    }
                }
            }
        }
        // out-of-turn master cards, in another Methuselah's turn: one between your turns, using a master phase action
        // of your next master phase (Rulebook p. 9)
        // "This card is playable during your minion phase" (Absolution of the Diabolist, tag own_minion_phase): the turn
        // player too, in their minion phase, as Emergency Preparations' second mode (ENGINE-CONV-030)
        boolean ownMinionPhase = seat == g.turnPlayer && g.phase == Phase.MINION;
        // "usable during your turn" (Leadership Vacuum, tag any_turn)
        boolean anyTurn = w == Window.TITLED_LEFT || w == Window.DIABLERIZED || w == Window.INFLUENCED || w == Window.INFLUENCE;
        if (w != Window.MASTER && w != Window.DISCARD && (seat != g.turnPlayer || ownMinionPhase || anyTurn)
                && !g.player(seat).outOfTurnPlayed) {
            for (int c : g.playable(seat)) {
                Ir.CardProgram card = g.find(c).orElse(null);
                if (card == null || !CardRegistry.is(card, CardType.MASTER)) {
                    continue;
                }
                for (int i = 0; i < card.modes().size(); i++) {
                    Ir.CardProgram program = card.as(i);
                    if (!program.tags().contains("out_of_turn") && program.modes().stream().noneMatch(m -> m.tags().contains("out_of_turn"))
                            || seat == g.turnPlayer && !program.tags().contains("own_minion_phase")
                            && !(anyTurn && program.tags().contains("any_turn"))) {
                        continue;
                    }
                    Play p = new Play(c, i, -1);
                    if (!seen.add(program.id() + ":" + i + ":-1")) {
                        continue;
                    }
                    try {
                        if (legal(g, seat, w, CardType.MASTER, program, p)) {
                            out.add(p);
                        }
                    } catch (RuntimeException e) {
                        g.leaveOut(e, c); // not offered
                    }
                }
            }
        }
        return out;
    }

    /**
     * "No more cards with the tag can be put in play" (Blood Trade: boons): a card with the tag that would go into play.
     * One that never does (Consanguineous Boon, a political action) is still played (LSJ 20040531-2).
     */
    static boolean banned(Game g, Ir.CardProgram program) {
        for (Statics.Effect e : Statics.of(g, "no_more")) {
            if (program.tags().contains(e.cardName().replace("#", "")) && program.modes().stream()
                    .anyMatch(m -> m.play() != null && (Prims.contains(m.play().effect(), "put_in_play")
                            || Prims.contains(m.play().effect(), "put_on")))) {
                return true;
            }
        }
        return false;
    }

    static boolean legal(Game g, int seat, Window w, CardType type, Ir.CardProgram program, Play p) {
        ActionState a = g.action;
        if (banned(g, program)) {
            return false;
        }
        Ir.ModeProgram mode = program.modes().get(p.mode);
        Ir.Play play = mode.play();
        checkRunnable(program, play);
        if (play.act() != null) {
            return false;
        }
        if (mode.selector().type() != null && mode.selector().type() != type) {
            return false;
        }
        // out-of-turn as a card, or in one mode only ("alternatively ... as an out-of-turn master": Vox Senis)
        if (type == CardType.MASTER && (program.tags().contains("out_of_turn") || mode.tags().contains("out_of_turn")) == (w == Window.MASTER)) {
            return false;
        }
        if (type == CardType.MASTER && g.contestable(p.card) && g.controlsCopy(seat, p.card)) {
            return false; // a unique card you have in play or contested: you cannot contest your own (p. 17)
        }
        if (type == CardType.EVENT && g.eventsPlayed.contains(program.name())) {
            return false; // each event only once in a game (p. 13)
        }
        if (!meetsRequirements(g, seat, program, mode, p.minion)) {
            return false;
        }
        if (g.card(p.card).zone == Zone.STORED && g.inscriptionBearer(p.card) >= 0 && g.inscriptionBearer(p.card) != p.minion) {
            return false; // "the vampire with this equipment" uses the inscribed card (Inscription)
        }
        // a reaction is played by a ready unlocked minion (Rulebook p. 25), a woken one as though unlocked; a locked ready
        // one only plays cards "only usable by a locked minion" and those "usable by a locked" one too (Organized
        // Resistance, tag usable_locked: locked or not). Never one in torpor: the candidates are ready minions (p. 34).
        // The would_burn window offers the vampire itself, "usable by a vampire in torpor ... by a locked vampire" (Reform Body)
        if (type == CardType.REACTION && w != Window.WOULD_BURN && p.minion >= 0 && !g.mayReact(seat).contains(p.minion) && !lockedOnly(play.requires())
                && !(program.tags().contains("usable_locked") && g.readyMinions(seat).contains(p.minion))) {
            return false;
        }
        if (type == CardType.REACTION && w == Window.AS_PLAYED && g.action == null && g.combat == null
                && !mode.tags().contains("no_action")) {
            return false; // a reaction needs an action, unless it says otherwise (Rewind Time [TEM])
        }
        if (type == CardType.REACTION && g.action != null && p.minion >= 0 && g.card(p.minion).locked
                && g.action.wakeOnly.containsKey(p.minion) && mode.selector().disciplines().stream()
                .noneMatch(d -> d.discipline().name().equals(g.action.wakeOnly.get(p.minion)))) {
            return false; // woken only for reactions that require Auspex (Helena)
        }
        if (type == CardType.ACTION_MODIFIER && g.action != null && !Statics.of(g, "no_action_modifiers").isEmpty()) {
            return false; // "no action modifiers can be played during or after this referendum" (Blood Siege)
        }
        if (type == CardType.REACTION && g.action != null && !Prims.contains(play.effect(), "intercept")) {
            // "reaction cards that require Dominate or Presence do not affect this vampire for the duration of this action"
            // (Perfect Clarity [tha]): only those giving intercept to a blocker affect another minion
            var sel = mode.selector();
            for (Statics.Effect e : Statics.of(g, "immune_to_reactions")) {
                if (e.minion() == g.action.acting && sel.disciplines().stream().anyMatch(l -> l.discipline().name().equals(e.cardName()))) {
                    return false;
                }
            }
        }
        if (w == Window.INTERCEPT && (play.when() == null || !play.when().timing().name().equals("block_attempted"))
                && !Prims.interceptFor(g, play, a.blocker, p.minion(), env(g, seat, p))) {
            return false;
        }
        if (Prims.contains(play.effect(), "attempt_block") && !(w == Window.INTERCEPT && Prims.interceptWithoutBlock(play.effect()))
                && (!mayDeclareBlock(g, seat, w, anySeat(play.effect()))
                || p.minion() >= 0 && (Statics.cannotBlock(g, p.minion()) || Statics.cannotBeBlocked(g, a.acting, a.kind, p.minion())))) {
            // a card's block attempt lifts the seating at most (Eagle's Sight, Falcon's Eye): the minion's own
            // restrictions still hold (Seduction, Blood Bond; RTR 19950413, LSJ 20030227)
            return false;
        }
        if (!play.limits().isEmpty() && !Abilities.limitsOk(g, play.limits(), env(g, seat, p), -program.id(), p.mode, seat)) {
            return false; // "only one On the Qui Vive between their unlock phases"
        }
        Set<String> windows = switch (w) {
            case ANNOUNCED, ANNOUNCED_REACT -> Set.of("action_announced");
            case POLLING -> Set.of("polling");
            case BEFORE_VOTES -> Set.of("before_votes_cast");
            // the block's combat is over and the action has resolved: the acting minion's "after resolution" cards may
            // come before a card that continues it (Freak Drive before Momentary Delay, LSJ 19981028)
            case AFTER_COMBAT -> g.action != null && p.minion() >= 0 && p.minion() == g.action.acting
                    ? Set.of("after_combat", "after_resolution") : Set.of("after_combat");
            case AFTER -> Set.of("after_resolution");
            case BLOCKED, BLOCKED_REACT -> Set.of("blocked_before_resolution");
            case BLOCKS_DECLINED, REACT_DECLINED -> Set.of("during_action", "blocks_declined");
            case MASTER -> Set.of("master_phase");
            case DISCARD -> Set.of("discard_phase");
            case MINION_PHASE -> Set.of("minion_phase");
            case AS_PLAYED -> Set.of("as_played");
            case OUSTING -> Set.of("being_ousted");
            case STRIKE_DECLARED -> Set.of("strike_declared");
            case COMBAT_STEP, COMBAT_REACT -> g.combat == null ? Set.of() : Set.of(g.combat.step);
            case BLOOD_HUNT_BURNS -> Set.of("blood_hunt_burns");
            case DIABLERIE_BEGINS -> Set.of("diablerie_begins");
            case WOULD_BURN -> Set.of("would_burn");
            case INFLUENCED -> Set.of("influenced");
            case INFLUENCE -> Set.of("influence_phase");
            case VAMPIRE_BURNED, DIABLERIZED -> Set.of("vampire_burned");
            case TITLED_LEFT -> Set.of("titled_leaves_ready");
            case BLEED_WOULD_SUCCEED -> Set.of("bleed_would_succeed");
            case BLOOD_WOULD_GAIN -> Set.of("blood_would_gain");
            case STEALTH, INTERCEPT -> Set.of("during_action", "block_attempted");
            case ATTEMPT -> Set.of("block_attempted");
            default -> Set.of("during_action");
        };
        // a card usable at any time (Angel of Berlin) in any window of an action but the "as played" one and combat,
        // so after a successful block, before its combat (LSJ 20060410)
        // "only usable after this vampire gains blood" (Slake the Thirst): wherever its type is played in an action, after
        // resolution and a diablerie included; the condition says whose gain
        if (play.when() != null && play.when().timing().name().equals("blood_gained")) {
            windows = g.action != null && !List.of(Window.AS_PLAYED, Window.OUSTING, Window.BLOOD_HUNT_BURNS, Window.DIABLERIZED,
                    Window.TITLED_LEFT, Window.STRIKE_DECLARED, Window.COMBAT_STEP, Window.COMBAT_REACT, Window.WOULD_BURN,
                    Window.DIABLERIE_BEGINS, Window.BLOOD_WOULD_GAIN).contains(w) || w == Window.VAMPIRE_BURNED ? Set.of("blood_gained") : Set.of();
        }
        if (play.when() != null && play.when().timing().name().equals("any_time") && w != Window.AS_PLAYED
                && w != Window.BLOOD_WOULD_GAIN
                && w != Window.COMBAT_STEP && w != Window.COMBAT_REACT && g.action != null) {
            windows = Set.of("any_time");
        }
        // a wake with no timing may be played after the action's resolution too, to play a reaction then (Eyes of Argus
        // for Fast Reaction, LSJ 20091123)
        if (w == Window.COMBAT_STEP && play.when() == null && (g.combat == null || !g.combat.step.equals("after_strikes"))) {
            return false; // a combat card with no timing: after strikes are chosen (Claws of the Dead), outsiders' too
        }
        boolean lateWake = play.when() == null && (w == Window.AFTER || w == Window.AFTER_COMBAT)
                && (mode.tags().contains("wake") || program.tags().contains("wake"));
        if (play.when() != null ? !windows.contains(play.when().timing().name())
                : !lateWake && List.of(Window.AS_PLAYED, Window.BLOOD_HUNT_BURNS, Window.DIABLERIE_BEGINS, Window.WOULD_BURN, Window.VAMPIRE_BURNED, Window.DIABLERIZED, Window.TITLED_LEFT, Window.BLEED_WOULD_SUCCEED, Window.BLOOD_WOULD_GAIN, Window.ANNOUNCED, Window.ANNOUNCED_REACT, Window.POLLING, Window.BEFORE_VOTES, Window.AFTER, Window.AFTER_COMBAT,
                Window.BLOCKED,
                Window.BLOCKED_REACT, Window.COMBAT_REACT).contains(w) || type == CardType.MASTER && w != Window.MASTER) {
            return false;
        }
        Map<String, Object> env = env(g, seat, p);
        if (play.condition() != null && !Eval.bool(g, play.condition(), env)) {
            return false;
        }
        // a card that would start a new combat or round with a minion that cannot be in combat (Heaven's Gate: no
        // Psyche!, ANK 20220429)
        if (g.combat != null && (Prims.contains(play.effect(), "queue_combat") || Prims.contains(play.effect(), "new_round"))
                && Statics.cannotFight(g, g.combat.minions[0], g.combat.minions[1])) {
            return false;
        }
        // only one combat may wait in an action (RTR 20020501): no card starts another after the block's combat while one
        // is queued (Hidden Lurker, Fast Reaction, Pocket Out of Time after Hedonism, ANK 20250613)
        if (w == Window.AFTER_COMBAT && Prims.contains(play.effect(), "enter_combat")
                && (g.combatAfterAction() || !g.combatsAfter.isEmpty())) {
            return false;
        }
        // "combat would end ... instead, start a new round" can't follow an "about to end" effect (ANK 20191219)
        if (g.combat != null && g.combat.aboutToEnd && Prims.contains(play.effect(), "new_round")) {
            return false;
        }
        if (!requiresMet(g, play, env, p.minion)) {
            return false;
        }
        // the same minion cannot play the same card more than once each action (Rulebook p. 25)
        if (a != null && w != Window.MASTER && a.played.contains(p.minion + ":" + program.id())) {
            return false;
        }
        // only a vampire with enough blood, a Methuselah with enough pool, can play a card with that cost (p. 8)
        if (!g.canPay(seat, p.card, p.minion, p.minion >= 0 ? bloodCost(g, program, p.mode, p.minion, p.x) : 0,
                poolCost(program, p.x)) || !Imbued.canPay(g, program, p.minion, p.x)) {
            return false; // affordable, if need be with a cost reduction (The Shard, LSJ 20090705)
        }
        // the cost with its changes for the chosen targets must be payable ("Villein costs +1 pool to play on this
        // vampire": a third one with 1 pool is not playable, ANK 20210714)
        if (!Abilities.exists(g, play.targets(), 0, env, e -> affordable(g, program, seat, e))) {
            return false;
        }
        if (w == Window.MASTER || w == Window.DISCARD || type == CardType.MASTER) {
            return true;
        }
        Prims.Shape shape = Prims.shape(g, play.effect(), env);
        if (limited(program, mode) && shape.bleed()
                && g.modifiers.stream().anyMatch(m -> m.action() == a.id && m.limited() && m.amount() > 0 && m.applies(g))) {
            return false; // Rulebook p. 20: the bleed is already increased by a card counting against the limit
        }
        if (w == Window.AS_PLAYED || w == Window.BLOOD_HUNT_BURNS || w == Window.DIABLERIE_BEGINS || w == Window.WOULD_BURN
                || w == Window.BLEED_WOULD_SUCCEED || w == Window.BLOOD_WOULD_GAIN) {
            return true;
        }
        if (play.when() != null && play.when().timing().name().equals("block_attempted")) {
            return true; // "only usable if a minion attempts to block": during the attempt, whoever it helps
        }
        return switch (w) {
            // stealth and intercept only when needed (Rulebook p. 26), even on a card that also does something else
            // (Bonding [DOM], TOM 19951109; ENGINE-CONV-018)
            // or a card that makes the action unblockable by the blocker: played after the attempt, it prevents the
            // block (Daring the Dawn, LSJ 20090810)
            case STEALTH -> shape.stealth() > 0 || a != null && a.blocker >= 0 && g.isVampire(a.blocker)
                    && Prims.contains(play.effect(), "cannot_be_blocked");
            case INTERCEPT -> shape.intercept() > 0;
            default -> shape.anyTime();
        };
    }

    /** A requirement "this != action.acting": the card is played by a minion other than the acting one (Cloak the Gathering). */
    static boolean otherMinion(Ir.Expr e) {
        return switch (e) {
            case Ir.Binary b when b.op().equals("and") || b.op().equals("or") -> otherMinion(b.left()) || otherMinion(b.right());
            case Ir.Binary b when b.op().equals("!=") -> isThis(b.left()) && isActing(b.right())
                    || isThis(b.right()) && isActing(b.left());
            case null, default -> false;
        };
    }

    private static boolean isThis(Ir.Expr e) {
        return e instanceof Ir.Var v && (v.name().equals("this") || v.name().equals("self"));
    }

    private static boolean isActing(Ir.Expr e) {
        return e instanceof Ir.Prop pr && pr.property().name().equals("acting") && pr.target() instanceof Ir.Var v
                && v.name().equals("action");
    }

    /** A card "only usable by a locked minion": its requirements include {@code this.locked}. */
    /** Whether the requirement says "only usable by a vampire in torpor" ({@code this.in_torpor}). */
    static boolean torporOnly(Ir.Expr e) {
        return switch (e) {
            case Ir.Binary b when b.op().equals("and") -> torporOnly(b.left()) || torporOnly(b.right());
            case Ir.Prop pr -> pr.property().name().equals("in_torpor") && pr.target() instanceof Ir.Var v && v.name().equals("this");
            case null, default -> false;
        };
    }

    static boolean lockedOnly(Ir.Expr e) {
        return switch (e) {
            case Ir.Binary b when b.op().equals("and") -> lockedOnly(b.left()) || lockedOnly(b.right());
            case Ir.Prop pr -> pr.property().name().equals("locked") && pr.target() instanceof Ir.Var v && v.name().equals("this");
            case null, default -> false;
        };
    }

    /**
     * Whether the seat may declare a block now: a card that declares a block attempt (Second Tradition's "attempt to
     * block") is a block declaration, only in state A (p. 26), by a Methuselah who may block this action and hasn't
     * declined to. "Ignoring the normal prey, predator or target restrictions" (Eagle's
     * Sight [AUS], {@code any_seat}) lifts only the seating: an earlier decision not to block still holds (RTR 19950413).
     */
    private static boolean mayDeclareBlock(Game g, int seat, Window w, boolean anySeat) {
        ActionState a = g.action;
        return a != null && w == Window.REACT && a.blocker < 0 && !a.blocked && !a.passed.contains(seat)
                && (anySeat ? seat != a.actingSeat : ActionTask.eligible(g, a).contains(seat));
    }

    /** Whether the minion may declare a block of the current action now, its own restrictions included. */
    static boolean mayBlockWith(Game g, int seat, int minion) {
        ActionState a = g.action;
        return mayDeclareBlock(g, seat, Window.REACT, false) && !Statics.cannotBlock(g, minion)
                && !Statics.cannotBeBlocked(g, a.acting, a.kind, minion);
    }

    /** An {@code attempt_block(..., any_seat: true)} in the effect. */
    private static boolean anySeat(Ir.Effect e) {
        return Prims.invokes(e, "attempt_block").stream().anyMatch(inv -> inv.args().size() > 1 && inv.args().get(1) != null
                && inv.args().get(1) instanceof Ir.Const l && Boolean.TRUE.equals(l.value()));
    }

    /** An action card or equipment the minion could use for an action now (Rulebook pp. 19-21). */
    /** The mode's action is directed (Aabbt Kindred "cannot perform directed actions"). */
    static boolean directed(Ir.CardProgram program, int mode) {
        if (program.modes().isEmpty()) {
            return false;
        }
        Ir.Play play = program.modes().get(Math.min(mode, program.modes().size() - 1)).play();
        return play != null && play.act() != null && play.act().directed();
    }

    record ActionPlay(int card, int mode, int minion, String kind, int target, String label, String suffix) {
        ActionPlay(int card, int mode, int minion, String kind, int target, String label) {
            this(card, mode, minion, kind, target, label, "");
        }

        String id() {
            return "act:" + card + ":" + mode + ":" + minion + suffix;
        }
    }

    static List<ActionPlay> actions(Game g, int seat, List<Integer> minions) {
        List<ActionPlay> out = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (int c : g.playable(seat)) {
            Ir.CardProgram inHand = g.find(c).orElse(null);
            if (inHand == null) {
                continue;
            }
            Ir.CardProgram program = inHand.as(0);
            boolean equipment = CardRegistry.is(program, CardType.EQUIPMENT);
            boolean political = CardRegistry.is(program, CardType.POLITICAL_ACTION);
            boolean ally = CardRegistry.is(program, CardType.ALLY);
            boolean retainer = CardRegistry.is(program, CardType.RETAINER);
            boolean power = CardRegistry.is(program, CardType.POWER);
            if (power) {
                // "an imbued may get a power as a +1 stealth action, like equipment" (the VEKN imbued appendix)
                for (int m : minions) {
                    ActionPlay a = power(g, seat, program, c, m);
                    if (a != null && g.mayTake(m, "card:" + program.id()) && seen.add(program.id() + ":p:" + m)) {
                        out.add(a);
                    }
                }
                continue;
            }
            if (!equipment && !political && !ally && !retainer && !CardRegistry.is(program, CardType.ACTION)) {
                continue;
            }
            if (banned(g, program)) {
                continue;
            }
            for (int i = 0; i < Math.max(1, inHand.modes().size()); i++) {
                program = inHand.as(i);
                political = CardRegistry.is(program, CardType.POLITICAL_ACTION); // not in a draft mode that is an action (Warrant)
                for (int m : minions) {
                    if (g.card(c).playableBy >= 0 && g.card(c).playableBy != m) {
                        continue; // only the vampire it is stored on plays it (Echo of Harmonies [MEL])
                    }
                    if (g.card(c).zone == Zone.ASH_HEAP && !g.ashHeapGrant(m, program.name()) && !g.othersAshHeapGrant(m, c)) {
                        continue; // from the ash heap only by the vampire allowed (Imperator)
                    }
                    if (!seen.add(program.id() + ":" + i + ":" + m)) {
                        continue;
                    }
                    // Depravity, Beast: "cannot recruit allies or employ retainers", "cannot have equipment", "cannot
                    // play action cards" (political action cards are not action cards)
                    if (ally && Statics.has(g, "cannot_recruit", m) || retainer && Statics.has(g, "cannot_employ", m)
                            || equipment && !program.tags().contains("not_equipment_in_play")
                            && Statics.has(g, "cannot_have_equipment", m) // a location may (LSJ 20050315)
                            // a location that is equipment, played from hand, is played as an action card: not by
                            // a minion that cannot play them (Beast, LSJ 20050413-1); Vast Wealth's action may give it
                            || equipment && program.tags().contains("not_equipment_in_play")
                            && Statics.has(g, "cannot_play_action_cards", m)
                            || !ally && !retainer && !equipment && !political && Statics.has(g, "cannot_play_action_cards", m)) {
                        continue;
                    }
                    try {
                        // a retainer with an action of its own (Charnas the Imp: "a +1 stealth (D) action if the target
                        // minion is controlled by another Methuselah") is offered as that action, with its targets
                        boolean own = retainer && !program.modes().isEmpty() && program.modes().get(i).play() != null
                                && program.modes().get(i).play().act() != null;
                        ActionPlay a = own ? null : ally ? recruit(g, seat, program, c, i, m, xCost(program) ? 0 : -1) : retainer ? employ(g, seat, program, c, i, m)
                                : equipment ? equip(g, seat, program, c, i, m)
                                : political ? political(g, seat, program, c, i, m, xCost(program) ? 0 : -1)
                                : action(g, seat, program, c, i, m, xCost(program) || program.tags().contains("announced_count") ? 0 : -1);
                        // a cost of X (Chain of Command): each X the acting minion can pay is an action of its own
                        // a political action's too (The Eldest Command Undeath: the X its terms read)
                        // every X, even when X = 0 is not legal (Chameleon: "requires X >= 1")
                        // a number announced as the action is, of cards in hand (Gift of Proteus: PIB 20150428)
                        boolean counted = program.tags().contains("announced_count");
                        if ((xCost(program) || counted) && !retainer && !equipment || political && xCost(program)) {
                            int top = counted ? g.player(seat).zone(Zone.HAND).size() : g.card(m).counters + g.player(seat).pool;
                            for (int x = 0; x <= top; x++) {
                                ActionPlay ax = political ? political(g, seat, program, c, i, m, x) : ally ? recruit(g, seat, program, c, i, m, x)
                                        : action(g, seat, program, c, i, m, x);
                                if (ax != null && mayTake(g, seat, program, ax, x)) {
                                    out.add(new ActionPlay(ax.card(), ax.mode(), ax.minion(), ax.kind(), ax.target(),
                                            ax.label() + " (X = " + x + ")", ":x" + x));
                                }
                            }
                            continue;
                        }
                        if (a != null && mayTake(g, seat, program, a, -1)) {
                            // "the controller can choose how he meets it" (Vlad Tepes, PIB 20150306): an action of its own
                            // for each title he may meet the requirements as
                            List<String> titles = asIfTitles(g, seat, new Play(c, i, m));
                            if (titles.size() >= 2) {
                                for (String t : titles) {
                                    out.add(new ActionPlay(a.card(), a.mode(), a.minion(), a.kind(), a.target(),
                                            a.label() + " as a " + t.replace('_', ' '), a.suffix() + ":t" + t));
                                }
                            } else {
                                out.add(a);
                            }
                        }
                        if (own) {
                            ActionPlay b = action(g, seat, program, c, i, m, -1);
                            if (b != null && mayTake(g, seat, program, b, -1)) {
                                out.add(new ActionPlay(b.card(), b.mode(), b.minion(), b.kind(), b.target(), b.label(), ":own"));
                            }
                        }
                    } catch (RuntimeException e) {
                        g.leaveOut(e, c); // not offered
                    }
                }
            }
        }
        return out;
    }

    /** Whether nothing keeps the minion from that action, and the cost in the card's own text can be paid. */
    private static boolean mayTake(Game g, int seat, Ir.CardProgram program, ActionPlay a, int x) {
        int m = a.minion();
        boolean directed = directed(program, a.mode());
        if (!g.mayTake(m, "card:" + program.id())
                || a.kind().equals("bleed") && a.target() >= 0 && Statics.cannotBleed(g, m, a.target())
                || directed && Statics.has(g, "cannot_take_directed_actions", m)
                || !directed && !a.kind().equals("hunt") && Statics.has(g, "cannot_take_undirected_actions", m)) {
            return false;
        }
        Ir.Play play = program.modes().isEmpty() ? null : program.modes().get(a.mode()).play();
        if (play == null || empty(play.cost())) {
            return true;
        }
        Map<String, Object> env = env(g, seat, new Play(a.card(), a.mode(), m, x));
        env.remove("action");
        List<Ir.Target> targets = new ArrayList<>();
        if (play.act() != null && play.act().at() != null) {
            targets.add(play.act().at());
        }
        targets.addAll(play.targets());
        return Abilities.exists(g, targets, 0, env, e -> Abilities.payable(g, play.cost(), e));
    }

    /**
     * Recruit ally (Rulebook p. 22): any ready minion, undirected, +1 stealth, the cost paid on success. A unique ally
     * you already control would contest your own card, which you cannot do voluntarily (p. 17).
     */
    private static ActionPlay recruit(Game g, int seat, Ir.CardProgram program, int c, int i, int m, int x) {
        checkMembers(program);
        // each mode its own action (Shambling Hordes [nec] or [NEC]), as for retainers
        Ir.ModeProgram mode = program.modes().isEmpty() ? null : program.modes().get(i);
        int[] cost = allyCost(g, program, m, x, false);
        if (mode != null && !meetsRequirements(g, seat, program, mode, m) || !g.canPay(seat, c, m, cost[0], cost[1])
                || !Rearrange.mayHold(g, c, m)) {
            return null; // nor beyond its holding limit ("a minion may have only 1 vehicle")
        }
        // the script's own requirements ("Requires a ready cardinal or regent": Harzomatuili; "Requires an Anarch": Cry Wolf)
        if (mode != null && mode.play() != null && !requiresMet(g, mode.play(), env(g, seat, new Play(c, i, m)), m)) {
            return null;
        }
        if (program.tags().contains("unique") || program.traits().text().startsWith("Unique")) {
            for (int iid : Abilities.inPlay(g)) {
                if (g.controller(iid) == seat && g.name(iid).equals(program.name())) {
                    return null;
                }
            }
        }
        String sel = mode == null || program.modes().size() < 2 ? "" : i >= program.ownModes() ? selector(mode)
                : String.join("", mode.selector().disciplines().stream().map(DisciplineLevel::toString).toList());
        return new ActionPlay(c, i, m, "recruit", -1, g.name(m) + " recruits " + program.name() + (sel.isEmpty() ? "" : " " + sel));
    }

    /**
     * Employ retainer (Rulebook p. 22): any ready minion, undirected, +1 stealth, the cost paid on success; each mode
     * requiring its Discipline is an action of its own (Homunculus [pro] or [PRO]). A unique retainer you already
     * control would contest your own card (p. 17).
     */
    private static ActionPlay employ(Game g, int seat, Ir.CardProgram program, int c, int i, int m) {
        checkMembers(program);
        Ir.ModeProgram mode = program.modes().isEmpty() ? null : program.modes().get(i);
        int[] cost = allyCost(g, program, m);
        if (mode != null && !meetsRequirements(g, seat, program, mode, m) || !g.canPay(seat, c, m, cost[0], cost[1])) {
            return null;
        }
        if (program.tags().contains("unique") && g.controlsCopy(seat, c)) {
            return null;
        }
        String sel = mode == null ? "" : selector(mode);
        return new ActionPlay(c, i, m, "employ", -1, g.name(m) + " employs " + program.name() + (sel.isEmpty() ? "" : " " + sel));
    }

    /**
     * An ally's or retainer's cost for the minion: blood and pool, less what cards for its kind take off ("Wraiths cost
     * Erebus 1 fewer blood or pool": off the blood cost and the pool cost alike, ENGINE-CONV-027; only the one named when
     * {@code of} says so: Grimgroth's "2 fewer pool").
     */
    static int[] allyCost(Game g, Ir.CardProgram program, int minion) {
        return allyCost(g, program, minion, -1, false);
    }

    /** The same, for a card put in play outside an action (Piper): reductions of the actions don't apply (G00131). */
    static int[] allyCost(Game g, Ir.CardProgram program, int minion, boolean outsideAction) {
        return allyCost(g, program, minion, -1, outsideAction);
    }

    /** The same, for an ally recruited with X chosen ({@code x}, -1 for a fixed cost). */
    static int[] allyCost(Game g, Ir.CardProgram program, int minion, int x, boolean outsideAction) {
        // "with the cost increased by 1 blood (cumulative)" (Nocturn [OBT])
        int blood = (x >= 0 && "X".equals(program.traits().bloodCost()) ? x : bloodCost(program))
                + (minion >= 0 && !outsideAction ? g.repeatCost(minion, program.id()) : 0);
        int pool = poolCost(program, x);
        String first = program.traits().text();
        int dot = first.indexOf('.');
        String kind = (dot < 0 ? first : first.substring(0, dot)).toLowerCase(java.util.Locale.ROOT)
                // "allies and retainers cost Regina 1 fewer" match by card type too
                + (CardRegistry.is(program, com.github.enerccio.vtes.cards.CardType.ALLY) ? " ally" : "")
                + (CardRegistry.is(program, com.github.enerccio.vtes.cards.CardType.RETAINER) ? " retainer" : "");
        for (Statics.Effect e : Statics.of(g, "kind_cost")) {
            if ((e.minion() == minion || e.target() == 1 && minion >= 0 && g.controller(e.minion()) == g.controller(minion))
                    && kind.contains(e.cardName().toLowerCase(java.util.Locale.ROOT))
                    && (e.by() == null || !program.tags().contains(e.by()))
                    && !(outsideAction && "actions_only".equals(e.except()))) {
                int change = e.amount();
                Object of = e.value();
                if ("blood".equals(of)) {
                    blood = Math.max(0, blood + change);
                } else if ("pool".equals(of)) {
                    pool = Math.max(0, pool + change);
                } else if (change < 0) {
                    // "1 fewer blood or pool": off each cost the card has (ENGINE-CONV-027)
                    pool = Math.max(0, pool + change);
                    blood = Math.max(0, blood + change);
                } else {
                    pool += change;
                }
            }
        }
        // "allies and retainers requiring a Tzimisce or Vicissitude cost the Tailor 1 fewer blood or pool"
        for (Statics.Effect e : Statics.of(g, "requirement_cost")) {
            if (e.minion() != minion) {
                continue;
            }
            if ("allies_only".equals(e.except()) && !CardRegistry.is(program, CardType.ALLY)) {
                continue;
            }
            boolean clan = program.traits().clans().stream().anyMatch(cl -> cl.equalsIgnoreCase(e.cardName()));
            boolean disc = e.value() instanceof DisciplineLevel d && program.traits().disciplines().stream()
                    .anyMatch(alt -> alt.stream().anyMatch(l -> l.discipline() == d.discipline()));
            if (clan || disc) {
                pool = Math.max(0, pool + e.amount());
                blood = Math.max(0, blood + e.amount());
            }
        }
        // "cards requiring Hecata and/or Oblivion cost Roger -1 blood" (Roger de Camden): an ally or retainer too, once
        // for a card requiring both
        for (Statics.Effect e : Statics.of(g, "clan_requirement_cost")) {
            if (e.minion() != minion) {
                continue;
            }
            boolean disc = e.value() instanceof DisciplineLevel d && program.traits().disciplines().stream()
                    .anyMatch(alt -> alt.stream().anyMatch(l -> l.discipline() == d.discipline()));
            if (requiresClan(program, e.cardName()) || disc) {
                blood = Math.max(0, blood + e.amount());
                if (!"blood_only".equals(e.by())) {
                    pool = Math.max(0, pool + e.amount());
                }
            }
        }
        return new int[]{blood, pool};
    }

    /**
     * A power for an imbued: its virtue requirement met (or Edge Explosion's one power without it), and no second copy
     * on it (the appendix). An equip action that puts the card on the imbued, which unlocks if it succeeds.
     */
    private static ActionPlay power(Game g, int seat, Ir.CardProgram program, int c, int m) {
        if (!g.isImbued(m)) {
            return null;
        }
        for (int on : g.card(m).attached) {
            if (g.name(on).equals(program.name())) {
                return null;
            }
        }
        if (!Imbued.meetsPower(g, seat, program, m)) {
            return null;
        }
        return new ActionPlay(c, 0, m, "equip", -1, g.name(m) + " gains the power " + program.name());
    }

    private static ActionPlay equip(Game g, int seat, Ir.CardProgram program, int c, int i, int m) {
        if (i > 0 && i < program.ownModes()) {
            return null; // the bearer uses it at its own level: one action for the card's own modes, one for each draft mode
        }
        Ir.ModeProgram mode = program.modes().isEmpty() ? null : program.modes().get(i);
        int[] cost = equipCost(g, program, m);
        if (mode != null && !meetsRequirements(g, seat, program, mode, m) || !g.canPay(seat, c, m, cost[0], cost[1])) {
            return null;
        }
        if (program.tags().contains("unique") && g.controlsCopy(seat, c)) {
            return null; // a unique equipment you control already: you cannot contest your own card (p. 17)
        }
        if (i > 0 && mode.play() != null && !requiresMet(g, mode.play(), env(g, seat, new Play(c, i, m)), m)) {
            return null;
        }
        return new ActionPlay(c, i, m, "equip", -1, g.name(m) + " equips with " + program.name() + (i == 0 ? "" : " " + selector(mode)));
    }

    /**
     * A political action: any ready vampire, at most one each turn; undirected, +1 stealth (Rulebook p. 22). Its terms
     * are chosen only once it succeeds (p. 27).
     */
    private static ActionPlay political(Game g, int seat, Ir.CardProgram program, int c, int i, int m, int x) {
        Ir.ModeProgram mode = program.modes().get(i);
        Ir.Play play = mode.play();
        checkPolitical(program, play);
        if (!g.isVampire(m) || g.card(m).politicalTurn == g.turnNumber || Statics.has(g, "cannot_take_political_actions", m)
                || !meetsRequirements(g, seat, program, mode, m)) {
            return null;
        }
        Map<String, Object> env = env(g, seat, new Play(c, i, m));
        env.remove("action");
        if (x >= 0) {
            env.put("X", x);
        }
        if (play.condition() != null && !Eval.bool(g, play.condition(), env)
                || !requiresMet(g, play, env, m)
                || !g.canPay(seat, c, m, bloodCost(g, program, i, m, x), poolCost(program, x))
                || !Imbued.canPay(g, program, m, x)
                || !Choices.targetsExist(g, play.targets(), 0, env) || !termsPossibleAsIf(g, play, env, m, seat)
                || !play.limits().isEmpty() && !Abilities.limitsOk(g, play.limits(), env, -program.id(), i, seat)) {
            return null;
        }
        return new ActionPlay(c, i, m, "political", -1, g.name(m) + " plays " + program.name() + (i < program.ownModes() ? "" : " " + selector(mode)));
    }

    /**
     * A political action whose terms can't be met can't be played (G00158, LSJ 20100129): each {@code choose} of its
     * terms has a candidate now (Parity Shift needs a Methuselah with more pool, Toreador Justicar a Camarilla Toreador).
     */
    /**
     * The terms as they would be chosen once the vampire's action succeeds: with no action under way, they read the
     * vampire as the acting minion (Veles' Hunt: "younger than the acting vampire").
     */
    /**
     * The terms as a vampire meeting a title requirement "as if" (Vlad Tepes) would choose them: of the title's sect for the
     * card's effects (LSJ 20050128), so he may Archon himself (ANK 20201028).
     */
    static boolean termsPossibleAsIf(Game g, Ir.Play play, Map<String, Object> env, int minion, int seat) {
        if (termsPossibleFor(g, play.terms(), env, minion, seat)) {
            return true;
        }
        if (play.requires() == null || Eval.bool(g, play.requires(), env)) {
            return false;
        }
        int card = env.get("self") instanceof Eval.CardRef self ? self.iid() : -1;
        List<String> clans = g.clans(minion).isEmpty() ? List.of("") : g.clans(minion);
        String[] t = asIfTrait(g, play, env, minion, card, clans, List.of(g.sect(minion)));
        if (t == null || !t[0].equals("title")) {
            return false;
        }
        String savedT = g.titleProbe;
        String savedC = g.clanSectProbe;
        try {
            g.titleProbe = minion + ":" + t[1];
            g.clanSectProbe = minion + "|" + t[2] + "|" + t[3];
            return termsPossibleFor(g, play.terms(), env, minion, seat);
        } finally {
            g.titleProbe = savedT;
            g.clanSectProbe = savedC;
        }
    }

    static boolean termsPossibleFor(Game g, Ir.Effect terms, Map<String, Object> env, int minion, int seat) {
        if (g.action != null) {
            return termsPossible(g, terms, env);
        }
        g.action = new ActionState(-1, minion, seat, "political", -1);
        Map<String, Object> probe = new java.util.HashMap<>(env);
        probe.put("action", new Eval.ActionRef());
        try {
            return termsPossible(g, terms, probe);
        } finally {
            g.action = null;
        }
    }

    static boolean termsPossible(Game g, Ir.Effect terms, Map<String, Object> env) {
        return termsPossible(g, terms == null ? List.of() : List.of(terms), env);
    }

    /** The steps in their order: a later choice may name an earlier one ("move two cards": {@code b != a}, Undele). */
    private static boolean termsPossible(Game g, List<Ir.Effect> steps, Map<String, Object> env) {
        if (steps.isEmpty()) {
            return true;
        }
        List<Ir.Effect> rest = steps.subList(1, steps.size());
        return switch (steps.getFirst()) {
            case Ir.Seq s -> termsPossible(g, joined(s.steps(), rest), env);
            case Ir.Together t -> termsPossible(g, joined(t.parts(), rest), env);
            case Ir.Choose c -> {
                List<Object> found = Choices.candidates(g, c.name(), c.type(), c.zone(), c.where(), env);
                if (c.body() != null || !names(rest, c.name())) {
                    yield !found.isEmpty() && termsPossible(g, rest, env);
                }
                yield found.stream().anyMatch(o -> {
                    Map<String, Object> e = new HashMap<>(env);
                    e.put(c.name(), o);
                    return termsPossible(g, rest, e);
                });
            }
            // "allocate 5 points among two or more other Methuselahs" needs that many recipients (Camarilla's Iron
            // Fist can't be played with one opponent left: LSJ 20100129)
            case Ir.Let l when l.value() instanceof Ir.Query q && q.primitive().name().equals("allocate") -> {
                List<Ir.Expr> a = q.args();
                int min = a.size() > 1 && a.get(1) != null ? Prims.intArg(g, a.get(1), env) : 1;
                int excluded = a.size() > 2 && a.get(2) != null ? 1 : 0;
                yield g.alive().size() - excluded >= min && termsPossible(g, rest, env);
            }
            default -> termsPossible(g, rest, env);
        };
    }

    private static List<Ir.Effect> joined(List<Ir.Effect> first, List<Ir.Effect> rest) {
        List<Ir.Effect> out = new ArrayList<>(first);
        out.addAll(rest);
        return out;
    }

    /** Whether a choice among these steps names {@code name}. */
    private static boolean names(List<Ir.Effect> steps, String name) {
        return steps.stream().anyMatch(e -> switch (e) {
            case Ir.Seq s -> names(s.steps(), name);
            case Ir.Together t -> names(t.parts(), name);
            case Ir.Choose c -> names(c.zone(), name) || names(c.where(), name);
            case null, default -> false;
        });
    }

    private static boolean names(Ir.Expr e, String name) {
        return switch (e) {
            case null -> false;
            case Ir.Var v -> v.name().equals(name);
            case Ir.Prop p -> names(p.target(), name) || p.args().stream().anyMatch(x -> names(x, name));
            case Ir.Query q -> q.args().stream().anyMatch(x -> names(x, name));
            case Ir.Binary x -> names(x.left(), name) || names(x.right(), name);
            case Ir.Unary x -> names(x.operand(), name);
            case Ir.In x -> names(x.value(), name) || x.options().stream().anyMatch(o -> names(o, name));
            default -> false;
        };
    }

    static void checkPolitical(Ir.CardProgram program, Ir.Play play) {
        // "Only one Ancient Influence can be played or called in a game": a limit per game
        if (play == null || play.act() != null || play.replaceUntil() != null
                // "only one ... can be called each turn" (My Kin Against the World): per turn too
                || play.limits().stream().anyMatch(l -> !l.scope().equals("game") && !l.scope().equals("turn"))
                || program.traits().requirement() != null && play.requires() == null || !play.targets().isEmpty()
                || !empty(play.effect())) {
            throw new Unsupported("political action not runnable yet");
        }
        Prims.check(play.cost());
        Prims.check(play.terms());
        Prims.check(play.passes());
    }

    private static ActionPlay action(Game g, int seat, Ir.CardProgram program, int c, int i, int m, int x) {
        Ir.ModeProgram mode = program.modes().get(i);
        Ir.Play play = mode.play();
        if (play == null || play.act() == null) {
            return null;
        }
        checkRunnable(program, play);
        if (mode.selector().type() != null && mode.selector().type() != CardType.ACTION || play.when() != null
                || !meetsRequirements(g, seat, program, mode, m)) {
            return null;
        }
        Map<String, Object> env = env(g, seat, new Play(c, i, m,
                xCost(program) || program.tags().contains("announced_count") ? Math.max(0, x) : -1));
        env.remove("action");
        if (play.condition() != null && !Eval.bool(g, play.condition(), env)
                || !requiresMet(g, play, env, m)
                || !g.canPay(seat, c, m, bloodCost(g, program, i, m, x), poolCost(program, x))
                || !Imbued.canPay(g, program, m, x)) {
            return null;
        }
        List<Ir.Target> targets = new ArrayList<>();
        if (play.act().at() != null) {
            targets.add(play.act().at()); // first, as ActionTask chooses them
        }
        targets.addAll(play.targets());
        if (!Choices.targetsExist(g, targets, 0, env, seat)) {
            return null;
        }
        String kind = play.act().kind();
        int target = -1;
        if (kind.equals("bleed")) {
            // one bleed action each turn (p. 20); a bleed is directed at the prey by default (p. 20)
            if (g.card(m).bledTurn == g.turnNumber || play.act().at() == null && g.prey(seat) < 0) {
                return null;
            }
            target = play.act().at() == null ? g.prey(seat) : -1;
        }
        // directed with no Methuselah named: at the controller of the card it targets, chosen as it is played (ActionTask)
        String sel = selector(mode);
        return new ActionPlay(c, i, m, kind, target, g.name(m) + " plays " + program.name() + (sel.isEmpty() ? "" : " " + sel));
    }

    /** Throws {@link Unsupported} unless the kernel can run every part of the play. */
    static void checkRunnable(Ir.CardProgram program, Ir.Play play) {
        // an action card's terms are run with the referendum it calls (Charming Lobby [PRE]); other terms are not
        boolean lobby = play != null && play.act() != null && "political".equals(play.act().kind()) && empty(play.passes());
        if (play == null || !empty(play.terms()) && !lobby || !empty(play.passes())
                || play.limits().stream().anyMatch(l -> !SCOPES.contains(l.scope()))
                || program.traits().requirement() != null && play.requires() == null) {
            throw new Unsupported("not runnable yet");
        }
        if (play.replaceUntil() != null && !RELEASES.contains(play.replaceUntil().timing().name())) {
            throw new Unsupported("replace until " + play.replaceUntil().timing().name());
        }
        checkMembers(program);
        if (lobby) {
            Prims.check(play.terms());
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

    /** Limit scopes the kernel counts. */
    static final Set<String> SCOPES = Set.of("turn", "action", "combat", "round", "game", "unlock_cycle", "referendum");
    /** Release points of "do not replace until" the kernel raises. */
    static final Set<String> RELEASES = Set.of("card_resolved", "unlock_phase", "master_phase", "minion_phase", "influence_phase", "discard_phase",
            "leaves_play", "diablerie", "successful_hunt", "leaves_torpor", "combat_ends", "action_resolved", "minion_phase_ends",
            "methuselah_ousted", "titled_to_torpor", "becomes_liaison", "turn_ends");

    /**
     * What the card does once in play must be runnable too: its statics applied ({@link Statics#APPLIED}) and its
     * triggers' bodies. A card that would stay in play half working is not offered.
     */
    static void checkMembers(Ir.CardProgram program) {
        for (Ir.ModeProgram m : program.modes()) {
            for (Ir.StaticEffect st : m.statics()) {
                Statics.check(st);
            }
            for (Ir.Trigger t : m.triggers()) {
                if (!Triggers.RAISED.contains(t.on().timing().name())) {
                    throw new Unsupported("trigger on " + t.on().timing().name());
                }
                Prims.checkExpr(t.condition());
                Prims.check(t.body());
            }
        }
    }

    /** The compiler writes a left-out block as an empty sequence. */
    static boolean empty(Ir.Effect e) {
        return e == null || e instanceof Ir.Seq seq && seq.steps().isEmpty();
    }

    /**
     * A minion card: the minion meets its disciplines and clan. A master card: the Methuselah controls a ready minion
     * who does (Rulebook p. 8).
     */
    static boolean meetsRequirements(Game g, int seat, Ir.CardProgram card, Ir.ModeProgram mode, int minion) {
        Ir.CardProgram program = card.as(mode);
        if (minion >= 0 && CardRegistry.is(program, CardType.ALLY)) {
            // "She can recruit a werewolf ally as if she met the requirements of playing that card" (Petaniqua [ADV])
            String text = program.traits().text();
            int dot = text.indexOf('.');
            String first = (dot < 0 ? text : text.substring(0, dot)).toLowerCase(java.util.Locale.ROOT);
            for (Statics.Effect e : Statics.of(g, "recruit_as_if")) {
                if (e.minion() == minion && first.contains(String.valueOf(e.value()).toLowerCase(java.util.Locale.ROOT))) {
                    return true;
                }
            }
        }
        if (minion >= 0) {
            return meetsDisciplines(g, program, mode, minion) && !disciplineBanned(g, program, mode, minion) && meetsClan(g, program, minion) && meetsPath(g, program, minion);
        }
        if (mode.selector().disciplines().isEmpty() && program.traits().disciplines().isEmpty() && program.traits().clans().isEmpty()
                && program.traits().path() == null) {
            return true;
        }
        return g.player(seat).zone(Zone.READY).stream()
                .anyMatch(m -> g.isMinion(m) && meetsDisciplines(g, program, mode, m) && meetsClan(g, program, m)
                        && meetsPath(g, program, m));
    }

    /** A card requiring a path needs a Sabbat vampire following it (VEKN rulebook 1.1, 6 Vampire Sects). */
    private static boolean meetsPath(Game g, Ir.CardProgram program, int minion) {
        String path = program.traits().crypt() ? null : program.traits().path();
        return path == null || g.follows(minion, path);
    }

    private static boolean meetsDisciplines(Game g, Ir.CardProgram program, Ir.ModeProgram mode, int minion) {
        List<DisciplineLevel> sel = mode.selector().disciplines();
        // "cannot play cards requiring any superior Disciplines" (Fata Amria)
        if (sel.stream().anyMatch(DisciplineLevel::superior) && Statics.has(g, "cannot_play_superior", minion)) {
            return false;
        }
        // "Cancel a minion card that would change the target of the bleed as it is played (no cost is paid)"
        // (Contingency Planning): such a card is not offered while it is in effect, which comes to the same
        if (g.action != null && g.action.kind.equals("bleed") && mode.play() != null && Prims.contains(mode.play().effect(), "change_target")
                && !Statics.of(g, "no_target_change").isEmpty()) {
            return false;
        }
        if (g.mirrorOpen() && !g.mirror.own() && g.mirror.minion() == minion && g.card(g.mirror.card()).cardId == program.id()) {
            // Reality Mirror: "as if this vampire had the basic level of 1 of the Discipline(s) required": its own
            // levels, or the basic level of one of them
            List<DisciplineLevel> req = !sel.isEmpty() ? sel : program.traits().disciplines().isEmpty() ? List.of()
                    : program.traits().disciplines().getFirst();
            long missing = req.stream().filter(d -> !g.has(minion, d)).count();
            if (missing == 0 || missing == 1 && req.stream().filter(d -> !g.has(minion, d)).allMatch(d -> !d.superior())) {
                return true;
            }
            if (sel.isEmpty() && program.traits().disciplines().stream().anyMatch(gr -> gr.stream()
                    .filter(d -> !g.has(minion, d)).allMatch(d -> !d.superior()) && gr.stream().filter(d -> !g.has(minion, d)).count() <= 1)) {
                return true;
            }
        }
        // Inceptor: "this vampire may play other copies of these cards as if he or she had the Discipline required (if any)
        // at superior"
        for (Statics.Effect e : Statics.of(g, "stored_names_as_superior")) {
            if (e.minion() == minion && e.target() >= 0
                    && g.card(e.target()).stored.stream().anyMatch(s -> g.name(s).equals(program.name()))) {
                return true;
            }
        }
        if (storedOn(g, program, minion)) {
            // Shadow Court Satyr uses the card on him "as a vampire with the basic level of 1 of the Discipline(s)": any
            // one basic Discipline effect of the card (a split card's too)
            return sel.isEmpty() ? program.traits().disciplines().isEmpty()
                    || program.traits().disciplines().stream().anyMatch(gr -> gr.size() == 1 && !gr.getFirst().superior())
                    : sel.size() == 1 && !sel.getFirst().superior();
        }
        if (sel.size() > 1 && sel.stream().anyMatch(d -> !g.has(minion, d) && exclusiveGrant(g, minion, d))) {
            return false; // Grey Thorne: "Celerity or Potence", not a card requiring both (ANK 20180731-1)
        }
        if (!sel.isEmpty()) {
            return meetsAll(g, program, minion, sel);
        }
        List<List<DisciplineLevel>> groups = program.traits().disciplines();
        return groups.isEmpty() || groups.stream().anyMatch(gr -> !(gr.size() > 1 && gr.stream().anyMatch(d -> !g.has(minion, d)
                && exclusiveGrant(g, minion, d))) && meetsAll(g, program, minion, gr));
    }

    /**
     * Every Discipline of the requirement is met. "As if it had the basic level of any Discipline" (Ian Forestal, Infernal
     * Familiar) meets a single one of them, two such effects together no more (G00084, G00085, LSJ 20020218).
     */
    private static boolean meetsAll(Game g, Ir.CardProgram program, int minion, List<DisciplineLevel> req) {
        int byAnyBasic = 0;
        for (DisciplineLevel d : req) {
            if (g.has(minion, d) || asVampire(g, minion, d) || asSuperior(g, program, minion, d) || chosenSuperior(g, minion, d)
                    || inscribed(g, program, minion, d) || echoed(g, program, minion, d) || borrowed(g, minion, d)) {
                continue;
            }
            if (!anyBasic(g, minion, d)) {
                return false;
            }
            if (!namedBasic(g, minion, d)) {
                byAnyBasic++;
            }
        }
        return byAnyBasic <= 1;
    }

    /**
     * The card is stored on a Persistent Echo of the vampire's controller: "as if they had basic Melpominee" ([MEL]:
     * superior), for that Discipline only.
     */
    private static boolean echoed(Game g, Ir.CardProgram program, int minion, DisciplineLevel d) {
        if (minion < 0 || !g.isVampire(minion)) {
            return false;
        }
        int seat = g.controller(minion);
        List<Integer> cards = new ArrayList<>(g.player(seat).zone(Zone.SET_ASIDE)); // played from it, until it resolves
        for (int h : g.player(seat).zone(Zone.IN_PLAY)) {
            cards.addAll(g.card(h).stored);
        }
        for (int s : cards) {
            CardInstance sc = g.card(s);
            if (sc.cardId == program.id() && sc.storedAsIf != null && sc.storedForSeat == seat
                    && sc.storedAsIf.discipline() == d.discipline() && (!d.superior() || sc.storedAsIf.superior())) {
                return true;
            }
        }
        return false;
    }

    /**
     * The card is on the minion's Inscription: its Thaumaturgy requirement is met at the Inscription's level, basic, or
     * superior with [THA] (a counter "superior"); every other requirement stands (LSJ 20031116).
     */
    private static boolean inscribed(Game g, Ir.CardProgram program, int minion, DisciplineLevel d) {
        if (!d.discipline().name().equals("THAUMATURGY")) {
            return false;
        }
        int ins = g.inscribedFor(minion, program.id());
        return ins >= 0 && (!d.superior() || g.card(ins).kinds.getOrDefault("superior", 0) > 0);
    }

    /** The card is stored on the minion, which may use it as a vampire (Shadow Court Satyr, tag play_stored_combat). */
    static boolean storedOn(Game g, Ir.CardProgram program, int minion) {
        if (minion < 0 || !g.program(minion).tags().contains("play_stored_combat")) {
            return false;
        }
        for (int c : g.card(minion).stored) {
            if (g.card(c).cardId == program.id()) {
                return true;
            }
        }
        return false;
    }

    /**
     * "The attached vampire cannot play cards requiring Disciplines" (Mind of a Child), or a given one (Blessing of
     * Chaos: Dementation, Chimerstry, Dominate or Presence), of a given card type if the ban says so.
     */
    /** The mode's effect (or its strike's) puts the card on the minion playing it ({@code put_on(self, this)}). */
    static boolean placesItselfOnPlayer(Ir.ModeProgram mode) {
        List<Ir.Effect> effects = new ArrayList<>();
        if (mode.play() != null) {
            effects.add(mode.play().effect());
        }
        for (Ir.Strike st : mode.strikes()) {
            if (st.play() != null) {
                effects.add(st.play().effect());
            }
        }
        for (Ir.Effect e : effects) {
            java.util.Set<String> self = new java.util.HashSet<>(Set.of("this"));
            if (e instanceof Ir.Seq seq) {
                for (Ir.Effect step : seq.steps()) {
                    if (step instanceof Ir.Let l && l.value() instanceof Ir.Var v && v.name().equals("this")) {
                        self.add(l.name());
                    }
                }
            }
            for (Ir.Invoke inv : Prims.invokesDeep(e, "put_on")) {
                if (inv.args().size() > 1 && inv.args().get(1) instanceof Ir.Var v && self.contains(v.name())) {
                    return true;
                }
            }
        }
        return false;
    }

    /** The mode requires that Discipline, or the card that clan ({@code clan:X}). */
    private static boolean requiresName(Ir.CardProgram program, Ir.ModeProgram mode, String name) {
        if (name.startsWith("clan:")) {
            return program.traits().clans().stream().anyMatch(c -> c.equals(name.substring(5)));
        }
        return mode.selector().disciplines().stream().anyMatch(l -> l.discipline().name().equals(name));
    }

    /**
     * "Blood this vampire spends to play cards requiring Celerity or Quietus can be put on this card instead of returning
     * to the blood bank" (Retain the Quick Blood): always put there.
     */
    static void spentBlood(Game g, Ir.CardProgram program, int mode, int minion, int spent) {
        if (spent <= 0 || program.modes().isEmpty()) {
            return;
        }
        Ir.ModeProgram m = program.modes().get(Math.min(Math.max(mode, 0), program.modes().size() - 1));
        for (Statics.Effect e : Statics.of(g, "spent_blood_to_card")) {
            if (e.minion() == minion && e.target() >= 0 && e.value() instanceof List<?> ds && m.selector().disciplines().stream()
                    .anyMatch(d -> ds.stream().anyMatch(x -> x instanceof DisciplineLevel l && l.discipline() == d.discipline()))) {
                g.card(e.target()).counters += spent;
                g.log(spent + " blood goes onto " + g.name(e.target()));
                return;
            }
        }
    }

    private static final java.util.regex.Pattern TITLE_REQUIREMENT = java.util.regex.Pattern.compile("Requires an? [^.]*\\b("
            + "princes?|justicars?|primogen|barons?|bishops?|archbishops?|cardinals?|prisci|priscus|regents?|Inner Circle|magaji"
            + "|kholo|imperator)\\b");

    /**
     * The card requires a title of another sect than each of the given ones' (Hiding in the Open: "a non-Laibon title";
     * the Laibon titles are magaji and kholo). An empty list: no restriction.
     */
    static boolean requiresTitleOutside(Game g, Ir.CardProgram program, List<String> exceptSects) {
        if (exceptSects.isEmpty()) {
            return false;
        }
        var m = TITLE_REQUIREMENT.matcher(program.traits().text());
        while (m.find()) {
            String t = m.group(1).toLowerCase(java.util.Locale.ROOT);
            boolean laibon = t.startsWith("magaji") || t.startsWith("kholo");
            if (exceptSects.stream().anyMatch(s -> s == null || !(laibon && s.equalsIgnoreCase("Laibon")))) {
                return true;
            }
        }
        return false;
    }

    static boolean disciplineBanned(Game g, Ir.CardProgram program, Ir.ModeProgram mode, int minion) {
        // "the attached minion cannot play cards" (Fantasy World); "cannot play cards named Torn Signpost"
        if (Statics.has(g, "cannot_play_cards", minion) || Statics.of(g, "cannot_play_named").stream()
                .anyMatch(e -> e.minion() == minion && program.name().equals(e.cardName()))
                || Statics.of(g, "no_more_named").stream().anyMatch(e -> program.name().equals(e.cardName()))) {
            return true;
        }
        // "this combat, this minion cannot cancel frenzy cards" (Taming the Beast)
        if (!g.asPlayed.isEmpty() && Statics.has(g, "cannot_cancel_frenzy", minion)
                && (program.tags().contains("cancel_as_played") || mode.tags().contains("cancel_as_played"))
                && (g.program(g.asPlayed.getLast().card()).tags().contains("frenzy")
                || g.program(g.asPlayed.getLast().card()).modes().stream().anyMatch(md -> md.tags().contains("frenzy")))) {
            return true;
        }
        // "cards which require a non-Laibon title cannot be played ... while this Laibon is acting" (Hiding in the Open)
        if (g.action != null && requiresTitleOutside(g, program, Statics.of(g, "no_cards_requiring_title").stream()
                .filter(e -> e.minion() == g.action.acting).map(Statics.Effect::cardName).toList())) {
            return true;
        }
        // a card used on the opposing minion (tag affects_opponent: Dam the Heart's River) is not used on one immune to
        // cards of its tags (Blade of Enoch against frenzy cards, ANK 20220409)
        if (g.combat != null && program.tags().contains("affects_opponent") && g.combat.side(minion) >= 0) {
            int o = g.combat.minions[1 - g.combat.side(minion)];
            for (Statics.Effect e : Statics.of(g, "immune_to_tag")) {
                if (e.minion() == o && program.tags().contains(String.valueOf(e.value()))) {
                    return true;
                }
            }
        }
        // "the opposing minion cannot play grapple cards this combat" (Immense Size)
        for (Statics.Effect e : Statics.of(g, "cannot_play_tagged")) {
            if (e.minion() == minion && e.except() != null && (program.tags().contains(e.except()) || mode.tags().contains(e.except()))) {
                return true;
            }
        }
        // "the bearer cannot have cards requiring ..." (Martinelli's Ring): no such card that puts itself on the bearer
        // (Mummify, LSJ 20080212)
        if (placesItselfOnPlayer(mode)) {
            for (Statics.Effect e : Statics.of(g, "untargetable")) {
                if (e.minion() == minion && e.cardName() != null && requiresName(program, mode, e.cardName())) {
                    return true;
                }
            }
        }
        // the Disciplines of the mode played, not the card's other modes: a True Brujah plays a card's other
        // Discipline, its Celerity unused (LSJ 20050322-2)
        List<DisciplineLevel> req = new java.util.ArrayList<>(mode.selector().disciplines());
        if (req.isEmpty()) {
            program.traits().disciplines().forEach(req::addAll);
        }
        req.removeIf(d -> d.discipline().kind() != com.github.enerccio.vtes.cards.Discipline.Kind.DISCIPLINE);
        if (req.isEmpty()) {
            return false;
        }
        for (Statics.Effect e : Statics.of(g, "cannot_play_discipline_cards")) {
            if (e.minion() != minion || e.except() != null && program.traits().types().stream()
                    .noneMatch(t -> t.name().equalsIgnoreCase(e.except()) || t.toString().equalsIgnoreCase(e.except()))) {
                continue;
            }
            if (e.value() == null || e.value() instanceof DisciplineLevel l
                    && req.stream().anyMatch(d -> d.discipline() == l.discipline())) {
                return true;
            }
        }
        return false;
    }

    /**
     * "May play cards as if he or she possessed all of the chosen Blood Brothers' Disciplines" (Gestalt [SAN]): only to
     * play cards, the vampire not having them (G00085, LSJ 19980303).
     */
    static boolean borrowed(Game g, int minion, DisciplineLevel d) {
        for (Statics.Effect e : Statics.of(g, "disciplines_of")) {
            if (e.minion() == minion && e.target() >= 0 && e.target() != minion && g.isMinion(e.target()) && g.has(e.target(), d)) {
                return true;
            }
        }
        return false;
    }

    /** "Can play cards that require that Discipline as though he or she has the superior version" (Infernal Pact). */
    static boolean chosenSuperior(Game g, int minion, DisciplineLevel d) {
        for (Statics.Effect e : Statics.of(g, "discipline_as_superior")) {
            if (e.minion() == minion && e.value() instanceof DisciplineLevel l && l.discipline() == d.discipline()
                    && !("once_combat".equals(e.by()) && g.combat != null && g.card(minion).asVampireCombat == g.combat.id)) {
                return true;
            }
        }
        return false;
    }

    /**
     * "Ian may play cards that require a Discipline as though he has the basic level of that Discipline": a basic
     * requirement of a real Discipline (not Maleficia or Striga, "not a Discipline") is met.
     */
    /**
     * A grant "can be used only once each turn" (Amulet of Temporal Perception, tag {@code grant_once_each_turn}) used
     * already this turn; a second copy is a second use (ANK 20230316).
     */
    static boolean grantUsed(Game g, Statics.Effect e) {
        return e.source() >= 0 && g.program(e.source()).tags().contains("grant_once_each_turn")
                && g.uses.contains("grant:" + e.source() + ":" + g.turnNumber);
    }

    /** A card played through such a grant uses it: the first unused one meeting a requirement the minion lacks. */
    static void useGrant(Game g, Ir.CardProgram program, int mode, int minion) {
        if (mode < 0 || mode >= program.modes().size() || !g.isVampire(minion)) {
            return;
        }
        for (var sel : program.modes().get(mode).selector().disciplines()) {
            if (sel.superior() || g.has(minion, new DisciplineLevel(sel.discipline(), false))) {
                continue;
            }
            for (Statics.Effect e : Statics.of(g, "discipline_basic_for")) {
                if (e.player() == g.controller(minion) && e.value() instanceof DisciplineLevel l && (e.minion() < 0 || e.minion() == minion)
                        && l.discipline() == sel.discipline() && !grantUsed(g, e)) {
                    if (e.source() >= 0 && g.program(e.source()).tags().contains("grant_once_each_turn")) {
                        g.uses.add("grant:" + e.source() + ":" + g.turnNumber);
                    }
                    return;
                }
            }
        }
    }

    static boolean anyBasic(Game g, int minion, DisciplineLevel d) {
        if (d.superior()) {
            return false;
        }
        if (namedBasic(g, minion, d)) {
            return true;
        }
        return d.discipline().kind() == com.github.enerccio.vtes.cards.Discipline.Kind.DISCIPLINE
                && Statics.has(g, "any_discipline_basic", minion);
    }

    /** The basic level of this Discipline from an effect naming it (Spontaneous Power, Phagian). */
    private static boolean namedBasic(Game g, int minion, DisciplineLevel d) {
        if (d.superior()) {
            return false;
        }
        for (Statics.Effect e : Statics.of(g, "discipline_basic_for")) {
            if (e.player() == g.controller(minion) && g.isVampire(minion) && e.value() instanceof DisciplineLevel l
                    && (e.minion() < 0 || e.minion() == minion) && l.discipline() == d.discipline() && !grantUsed(g, e)) {
                return true;
            }
        }
        return false;
    }

    /**
     * "Vampires with basic Thaumaturgy can play combat cards requiring Thaumaturgy as if they had superior Thaumaturgy"
     * (Tremere Convocation): a superior requirement of a combat card met with the basic level.
     */
    static boolean asSuperior(Game g, Ir.CardProgram program, int minion, DisciplineLevel d) {
        if (!d.superior() || !g.isVampire(minion) || !program.traits().types().contains(CardType.COMBAT)
                || !g.has(minion, new DisciplineLevel(d.discipline(), false))) {
            return false;
        }
        for (Statics.Effect e : Statics.of(g, "combat_cards_as_superior")) {
            if (e.value() instanceof DisciplineLevel l && l.discipline() == d.discipline()) {
                return true;
            }
        }
        // "can play combat cards ... as if they had the superior level of all their Disciplines" (Haven Affinity)
        return Statics.has(g, "combat_disciplines_superior", minion);
    }

    /**
     * An ally that "can play cards requiring basic X ... as a vampire" (Rulebook p. 11, G00011: Infernal Servitor [DAI]):
     * the basic level of X, for the requirements of the cards it plays. Each grant combines with the others ("and/or").
     */
    /** The minion plays cards requiring this Discipline as a vampire only through an exclusive grant. */
    private static boolean exclusiveGrant(Game g, int minion, DisciplineLevel d) {
        return !g.isVampire(minion) && Statics.of(g, "play_as_vampire").stream().anyMatch(e -> e.minion() == minion && e.amount() == 1
                && e.value() instanceof DisciplineLevel l && l.discipline() == d.discipline());
    }

    static boolean asVampire(Game g, int minion, DisciplineLevel d) {
        if (d.superior() || g.isVampire(minion)) {
            return false;
        }
        for (Statics.Effect e : Statics.of(g, "play_as_vampire")) {
            if (e.minion() == minion && e.value() instanceof DisciplineLevel l && l.discipline() == d.discipline()
                    && !("once_combat".equals(e.by()) && g.combat != null && g.card(minion).asVampireCombat == g.combat.id)
                    // "once each turn, she may play a card that requires basic Animalism as a vampire" (Ananasi)
                    && !("once_turn".equals(e.by()) && g.card(minion).asVampireTurn == g.turnNumber)) {
                return true;
            }
        }
        // "Bima can play cards requiring the basic level of that Discipline as a vampire": the Master: Discipline card on it
        if (Statics.has(g, "play_as_vampire_from_card", minion)) {
            for (Statics.Effect e : Statics.of(g, "master_discipline")) {
                if (e.minion() == minion && e.value() instanceof DisciplineLevel l && l.discipline() == d.discipline()) {
                    return true;
                }
            }
        }
        return false;
    }

    private static boolean meetsClan(Game g, Ir.CardProgram program, int minion) {
        List<String> clans = program.traits().clans();
        if (clans.isEmpty()) {
            return true;
        }
        if (asIfClan(g, minion) && !g.noAsIf) {
            // as if of the required clan (Mata Hari), even while treated as an ally (LSJ 20070301); Vidal once each clan
            // its own play keeps it, while that copy is still being played or in play: another copy, or the same one
            // cancelled to the ash heap, doesn't (ANK 20200710)
            return clans.stream().anyMatch(c -> {
                if (asIfFree(g, minion, "clan", c, -1)) {
                    return true;
                }
                Integer by = g.asIfUsed.get(minion + "|clan|" + c.replace('_', ' '));
                return by != null && program.name().equals(g.name(by))
                        && g.card(by).zone != Zone.HAND && g.card(by).zone != Zone.ASH_HEAP && g.card(by).zone != Zone.LIBRARY;
            });
        }
        if (!g.isVampire(minion)) {
            return false; // an ally has no clan: Nephandus (an ally) can't recruit a second one (Tremere antitribu required)
        }
        List<String> own = g.clans(minion);
        return !own.isEmpty() && clans.contains(own.getFirst());
    }

    static boolean limited(Ir.CardProgram program, Ir.ModeProgram mode) {
        return program.tags().contains("limited") || mode.tags().contains("limited");
    }

    static int bloodCost(Ir.CardProgram program) {
        return cost(program.traits().bloodCost());
    }

    /**
     * The blood the minion pays to play the card in that mode, with the changes of cards in play: "cards requiring a
     * Discipline at the superior level cost +1 blood" (The Slow Withering; superior_only).
     */
    static int bloodCost(Game g, Ir.CardProgram program, int mode, int minion) {
        return bloodCost(g, program, mode, minion, -1);
    }

    /** The same, for a card played with X chosen ({@code x}, -1 for a fixed cost). */
    static int bloodCost(Game g, Ir.CardProgram program, int mode, int minion, int x) {
        return bloodCost(g, program, mode, minion, x, 0);
    }

    /**
     * The same, with an extra cost the card takes on as it is played, which its reductions then apply to: a strike card's
     * extra blood as it is chosen as the strike (Lucian's, LSJ 20090529: Jann Berger's -1 comes off it then).
     */
    static int bloodCost(Game g, Ir.CardProgram card, int mode, int minion, int x, int extra) {
        Ir.CardProgram program = card.as(mode);
        int cost = x >= 0 && "X".equals(program.traits().bloodCost()) ? x : bloodCost(program);
        if (minion < 0 || program.modes().isEmpty()) {
            return cost;
        }
        if (g.inscribedFor(minion, program.id()) >= 0) {
            return 0; // paid by the acting vampire as the card was inscribed
        }
        if (freeFor(g, minion, program.id())) {
            return 0; // "use the first aim card you find in your library": no cost (Mikael Birkholm, LSJ 20100511)
        }
        // "the cost to employ this retainer is reduced by 1 blood" (Redcap Wilder [MYT])
        if (mode >= 0 && mode < program.modes().size() && program.modes().get(mode).tags().contains("one_blood_less")) {
            cost = Math.max(0, cost - 1);
        }
        // multiplication and division first, then additions and subtractions (The Ankara Citadel, RTR 20070707)
        for (Statics.Effect e : Statics.of(g, "half_blood_cost")) {
            if (e.minion() == minion && cost > 0 && (e.except() == null
                    || program.traits().types().stream().noneMatch(t -> String.valueOf(t).equals(e.except())))) {
                cost /= 2;
            }
        }
        // "cards that cost blood cost this vampire twice as much blood" (Thin-Blooded Seer)
        for (Statics.Effect e : Statics.of(g, "double_blood_costs")) {
            if (e.minion() == minion) {
                cost *= 2;
            }
        }
        // "locations cost you 1 less blood or pool" (Therbold Realty, the blood half; LSJ 20080107)
        for (Statics.Effect e : Statics.of(g, "tag_blood_cost")) {
            if (program.tags().contains(e.cardName()) && (e.player() < 0 || e.player() == g.controller(minion)) && cost > 0) {
                cost = Math.max(0, cost + e.amount());
            }
        }
        List<DisciplineLevel> sel = program.modes().get(Math.min(mode, program.modes().size() - 1)).selector().disciplines();
        if (sel.isEmpty() && program.ownModes() == 1 && !program.traits().disciplines().isEmpty()) {
            sel = program.traits().disciplines().getFirst();
        }
        List<DisciplineLevel> required = sel;
        // "reaction cards requiring any of those Disciplines cost 1 additional blood while this ally is acting" (Orb of Ulain)
        // "actions to put vampires in play cost Azaneal -1 blood or pool" (The Embrace and the other cards become vampires)
        if (CardRegistry.is(program, CardType.ACTION) && !program.modes().isEmpty()) {
            Ir.Play ap = program.modes().get(Math.min(Math.max(mode, 0), program.modes().size() - 1)).play();
            if (ap != null && !Prims.invokes(ap.effect(), "become_vampire").isEmpty()) {
                for (Statics.Effect e : Statics.of(g, "vampire_action_cost")) {
                    if (e.minion() == minion) {
                        cost = Math.max(0, cost + e.amount());
                    }
                }
            }
        }
        // (one surcharge for each card, however many of its Disciplines the reaction requires)
        if (g.action != null && playedAs(g, program, mode, minion).contains(CardType.REACTION)) {
            java.util.Set<Integer> charged = new java.util.HashSet<>();
            for (Statics.Effect e : Statics.of(g, "acting_reaction_cost")) {
                // with no Discipline, every reaction card (Nergal)
                // "reaction cards that grant intercept for this action cost an additional blood" (Din of the Damned)
                if ("intercept".equals(e.cardName()) && (mode < 0 || mode >= program.modes().size()
                        || !Prims.contains(program.modes().get(mode).play().effect(), "intercept"))) {
                    continue;
                }
                if (e.minion() == g.action.acting && e.minion() != minion && (e.value() == null || e.value() instanceof DisciplineLevel l
                        && required.stream().anyMatch(d -> l.discipline() == d.discipline())) && charged.add(e.source())) {
                    cost += e.amount();
                }
            }
        }
        // "while Conrad is acting, reaction cards cost younger vampires 1 additional blood" (Conrad Adoula)
        // a card of two types is the type it is played as (PIB 20150924-2: Fata Amria as a strike is no reaction)
        if (g.action != null && playedAs(g, program, mode, minion).contains(CardType.REACTION) && g.isVampire(minion)) {
            for (Statics.Effect e : Statics.of(g, "younger_reaction_cost")) {
                if (e.minion() == g.action.acting && e.minion() != minion && g.isVampire(e.minion())
                        && g.capacity(minion) < g.capacity(e.minion())) {
                    cost += e.amount();
                }
            }
        }
        // "cards requiring Dominate or Presence cost other minions +1 blood while this Anarch is acting, attempting to
        // block or in combat" (Libertas); not once its block attempt has failed (LSJ 20080818)
        for (Statics.Effect e : Statics.of(g, "opposing_discipline_cost")) {
            if (e.minion() != minion && opposing(g, e.minion()) && e.value() instanceof List<?> ds
                    && required.stream().anyMatch(d -> ds.stream().anyMatch(o -> ((DisciplineLevel) o).discipline() == d.discipline()))) {
                cost += e.amount();
            }
        }
        // "minion cards that reduce the bleed or change its target cost 1 additional blood or life" (Suspension of
        // Disbelief [CHI]): a card whose effect lowers a bleed or redirects it
        if (g.action != null && g.action.kind.equals("bleed") && program.modes().stream().anyMatch(m -> m.play() != null
                && (Prims.contains(m.play().effect(), "change_target") || CardRegistry.is(program, CardType.REACTION) && Prims.contains(m.play().effect(), "bleed")))) {
            cost += g.action.bleedReduceCost;
        }
        // "minion cards that change the target of a bleed action cost +1 blood or life" (Narrow Minds)
        if (g.action != null && g.action.kind.equals("bleed")
                && program.modes().stream().anyMatch(m -> m.play() != null && Prims.contains(m.play().effect(), "change_target"))) {
            for (Statics.Effect e : Statics.of(g, "retarget_cost")) {
                cost += e.amount();
            }
        }
        // "and action modifiers that increase the bleed amount cost an additional blood or life" (Narrow Minds' draft effect)
        if (g.action != null && g.action.kind.equals("bleed") && CardRegistry.is(program, CardType.ACTION_MODIFIER) && g.action.acting == minion) {
            Ir.Play modifier = program.modes().get(Math.min(Math.max(mode, 0), program.modes().size() - 1)).play();
            if (modifier != null && (Prims.contains(modifier.effect(), "bleed") || Prims.contains(modifier.effect(), "conditional_bleed"))) {
                for (Statics.Effect e : Statics.of(g, "retarget_cost")) {
                    cost += e.target() == 1 ? e.amount() : 0;
                }
            }
        }
        // "the chosen action costs that Methuselah's vampires an additional blood" (the Holds of Anarchs)
        for (Statics.Effect e : Statics.of(g, "hold_cost")) {
            if (minion >= 0 && g.isVampire(minion) && g.controller(e.minion()) == g.controller(minion)
                    && g.card(e.minion()).stored.stream().anyMatch(st -> g.name(st).equals(program.name()))) {
                cost += 1;
            }
        }
        // Imprison: "strikes other than strikes to end combat cost the opposing monster an additional blood or life" is a
        // card cost for a strike card, so cost reductions apply to it (G00144, LSJ 20070829-1)
        cost += extra;
        if (g.combat != null && CardRegistry.is(program, CardType.COMBAT)) {
            List<Ir.Strike> strikes = program.modes().get(Math.min(Math.max(mode, 0), program.modes().size() - 1)).strikes();
            if (!strikes.isEmpty() && strikes.stream().noneMatch(st -> CombatTask.combatEnds(st.play().effect()))) {
                for (Statics.Effect e : Statics.of(g, "strike_tax")) {
                    if (e.minion() == minion) {
                        cost += e.amount();
                    }
                }
            }
        }
        // "combat cards requiring Fortitude cost Una 1 fewer blood": of the type, requiring the Discipline at any level;
        // a card of two types is of the type it is played as (Rex, The Necronomist, PIB 20150924-2)
        List<CardType> playedAs = playedAs(g, program, mode, minion);
        for (Statics.Effect e : Statics.of(g, "blood_cost_change")) {
            if (e.minion() == minion && (cost > 0 || e.amount() > 0) && (e.target() != 1 || cost > 0)
                    && (e.except() == null || playedAs.stream().anyMatch(t -> String.valueOf(t).equals(e.except())))
                    && (!"strike".equals(e.by()) || !program.modes().get(Math.min(mode, program.modes().size() - 1)).strikes().isEmpty())
                    && (!"maneuver_press".equals(e.by()) || maneuverOrPress(program, mode))
                    && (e.value() == null || required.stream().anyMatch(d -> d.discipline() == ((DisciplineLevel) e.value()).discipline()))
                    && (e.cardName() == null
                    || e.cardName().equals("any_discipline") && !required.isEmpty()
                    || e.cardName().startsWith("without:") && required.stream().noneMatch(d -> d.discipline().name().equals(e.cardName().substring(8))))) {
                cost = Math.max(0, cost + e.amount());
            }
        }
        // Phagian: a card requiring the Discipline, played by a vampire that lacks it, costs more
        for (Statics.Effect e : Statics.of(g, "discipline_basic_for")) {
            if (e.player() == g.controller(minion) && g.isVampire(minion) && e.value() instanceof DisciplineLevel l
                    && (e.minion() < 0 || e.minion() == minion) && required.stream().anyMatch(d -> d.discipline() == l.discipline() && !d.superior())
                    && !g.has(minion, new DisciplineLevel(l.discipline(), false)) && !grantUsed(g, e)) {
                cost += e.amount();
            }
        }
        cost += Statics.bloodCostChange(g, program.name(), minion);
        // "... and Anarchs you control 1 fewer blood or pool" (Salvador Garcia)
        for (Statics.Effect e : Statics.of(g, "sect_requirement_cost")) {
            if (minion >= 0 && cost > 0 && e.player() == g.controller(minion) && e.cardName().equals(g.sect(minion))
                    && Eval.requiresSect(program, e.cardName())) {
                cost = Math.max(0, cost + e.amount());
            }
        }
        // "cards requiring a Gargoyle cost Chalcedony 1 fewer blood or pool"
        for (Statics.Effect e : Statics.of(g, "clan_requirement_cost")) {
            // or_discipline: "cards requiring Hecata and/or Oblivion" (Roger de Camden), once for a card requiring both
            if (minion >= 0 && cost > 0 && e.minion() == minion && (requiresClan(program, e.cardName())
                    || e.value() instanceof DisciplineLevel dl && required.stream().anyMatch(d -> d.discipline() == dl.discipline()))) {
                cost = Math.max(0, cost + e.amount());
            }
        }
        // "this card costs Followers of Set 1 fewer blood" (Mental Maze)
        if (mode >= 0 && mode < program.modes().size() && program.modes().get(mode).tags().contains("setite_discount")
                && g.clans(minion).stream().anyMatch(c -> c.replace('_', ' ').equalsIgnoreCase("Follower of Set")
                || c.equalsIgnoreCase("Ministry"))) {
            cost = Math.max(0, cost - 1);
        }
        // "cards requiring Necromancy cost Giovanni 1 fewer blood" (The Path of Bone)
        for (Statics.Effect e : Statics.of(g, "clan_blood_cost_change")) {
            if (minion >= 0 && g.isVampire(minion) && g.clans(minion).contains(e.cardName()) && (cost > 0 || e.amount() > 0)
                    && (e.player() < 0 || e.player() == g.controller(minion)) && (e.value() == null || required.stream().anyMatch(d -> d.discipline() == ((DisciplineLevel) e.value()).discipline()))) {
                cost = Math.max(0, cost + e.amount());
            }
        }
        if (sel.isEmpty()) {
            return cost;
        }
        boolean superior = sel.stream().anyMatch(DisciplineLevel::superior);
        for (Statics.Effect e : Statics.of(g, "discipline_card_cost")) {
            if (e.minion() == minion && (e.by() == null || superior)) {
                cost += e.amount();
            }
        }
        return cost;
    }

    /**
     * The types a card counts as while played: one of a two-type card's types, the one its mode names, or else combat
     * when its minion is in combat and the others otherwise (PIB 20150924-2).
     */
    static List<CardType> playedAs(Game g, Ir.CardProgram program, int mode, int minion) {
        List<CardType> types = program.traits().types();
        if (types.size() < 2) {
            return types;
        }
        if (!program.modes().isEmpty()) {
            CardType t = program.modes().get(Math.max(0, Math.min(mode, program.modes().size() - 1))).selector().type();
            if (t != null) {
                return List.of(t);
            }
        }
        if (!types.contains(CardType.COMBAT)) {
            // an action modifier and reaction by the role of who plays it: the acting Methuselah's minions play it as an
            // action modifier, the others' as a reaction (Madrigal [mel] by Scout Youngwood, PIB 20150924-2)
            if (types.contains(CardType.ACTION_MODIFIER) && types.contains(CardType.REACTION) && g.action != null && minion >= 0) {
                return List.of(g.controller(minion) == g.controller(g.action.acting) ? CardType.ACTION_MODIFIER : CardType.REACTION);
            }
            return types;
        }
        boolean inCombat = g.combat != null && minion >= 0 && g.combat.side(minion) >= 0;
        return inCombat ? List.of(CardType.COMBAT) : types.stream().filter(t -> t != CardType.COMBAT).toList();
    }

    /** The minion is acting, attempting to block (not after the attempt failed) or in combat (Libertas). */
    private static boolean opposing(Game g, int minion) {
        ActionState a = g.action;
        return a != null && (a.acting == minion || a.blocker == minion && !a.blockFailed)
                || g.combat != null && g.combat.side(minion) >= 0;
    }

    /**
     * Equipment's cost for the minion: blood and pool, less "non-electronic, non-vehicle, non-weapon equipment cards cost
     * minions you control -1 blood or pool" (The British Museum, London: off each cost, never below 0, as ENGINE-CONV-027).
     */
    static int[] equipCost(Game g, Ir.CardProgram program, int minion) {
        int blood = bloodCost(program);
        int pool = poolCost(program);
        if (!program.tags().contains("electronic") && !program.tags().contains("vehicle") && !program.tags().contains("weapon")) {
            for (Statics.Effect e : Statics.of(g, "plain_equipment_cost")) {
                if (e.player() == g.controller(minion)) {
                    blood = Math.max(0, blood + e.amount());
                    pool = Math.max(0, pool + e.amount());
                }
            }
        }
        // "locations cost you 1 less blood or pool" (Therbold Realty: Palatial Estate, LSJ 20080107)
        for (Statics.Effect e : Statics.of(g, "tag_pool_cost")) {
            if (program.tags().contains(e.cardName()) && (e.player() < 0 || e.player() == g.controller(minion))) {
                pool = Math.max(0, pool + e.amount());
            }
        }
        for (Statics.Effect e : Statics.of(g, "tag_blood_cost")) {
            if (program.tags().contains(e.cardName()) && (e.player() < 0 || e.player() == g.controller(minion))) {
                blood = Math.max(0, blood + e.amount());
            }
        }
        // "weapons cost an additional pool" (Centralized Background Check)
        if (program.tags().contains("weapon")) {
            for (Statics.Effect e : Statics.of(g, "weapon_cost")) {
                pool = Math.max(0, pool + e.amount());
            }
        }
        // "Equipment costs Black Cat 1 less pool (but never less than 0 pool)": kind "equipment"; "weapons cost him 1 fewer
        // blood or pool" (Izhim abd Azrael): kind "weapon", off each cost the card has (ENGINE-CONV-027)
        for (Statics.Effect e : Statics.of(g, "kind_cost")) {
            if (e.minion() == minion && ("equipment".equalsIgnoreCase(e.cardName())
                    || "weapon".equalsIgnoreCase(e.cardName()) && program.tags().contains("weapon"))
                    && (e.by() == null || !program.tags().contains(e.by()))) {
                if (!"blood".equals(e.value())) {
                    pool = Math.max(0, pool + e.amount());
                }
                if (!"pool".equals(e.value())) {
                    blood = Math.max(0, blood + e.amount());
                }
            }
        }
        return new int[]{blood, pool};
    }

    /** The card's pool cost, changed by cost changes for these targets (Statics.costChange). */
    static int poolCost(Ir.CardProgram program, int x) {
        return x >= 0 && "X".equals(program.traits().poolCost()) ? x : poolCost(program);
    }

    /** The cards a play names (its bindings but itself). */
    static List<Integer> targets(Map<String, Object> env) {
        List<Integer> targets = new ArrayList<>();
        for (Object v : env.values()) {
            if (v instanceof Eval.CardRef c) {
                targets.add(c.iid());
            }
        }
        targets.remove(env.get("self") instanceof Eval.CardRef s ? Integer.valueOf(s.iid()) : null);
        return targets;
    }

    /** A card of that id stored on (or being played from) the minion at no cost. */
    static boolean freeFor(Game g, int minion, int cardId) {
        if (minion < 0) {
            return false;
        }
        for (int s : g.card(minion).stored) {
            if (g.card(s).freePlay && g.card(s).cardId == cardId) {
                return true;
            }
        }
        for (PlayerState p : g.players()) {
            for (int s : p.zone(Zone.SET_ASIDE)) {
                if (g.card(s).freePlay && g.card(s).playableBy == minion && g.card(s).cardId == cardId) {
                    return true;
                }
            }
        }
        return false;
    }

    static int poolCost(Game g, Ir.CardProgram program, int seat, Map<String, Object> env) {
        List<Integer> targets = targets(env);
        int x = env.get("X") instanceof Integer i ? i : -1;
        int tagged = 0;
        for (Statics.Effect e : Statics.of(g, "tag_pool_cost")) {
            if (program.tags().contains(e.cardName()) && (e.player() < 0 || e.player() == seat)) {
                tagged += e.amount(); // Guarded Rubrics: Gehenna cards cost an additional pool
            }
        }
        if (CardRegistry.is(program, CardType.MASTER)) {
            for (Statics.Effect e : Statics.of(g, "master_cost")) {
                if (e.player() == seat) {
                    tagged += e.amount(); // "Master cards cost you 1 additional pool to play" (Walks-With-Might)
                }
            }
        }
        int cost = poolCost(program, x) + Statics.costChange(g, program.name(), seat, targets)
                + Statics.targetingCost(g, program, targets, seat) + tagged;
        // "cards requiring an Anarch cost you ... 1 fewer blood or pool" (Salvador Garcia)
        for (Statics.Effect e : Statics.of(g, "sect_requirement_cost")) {
            if (e.player() == seat && cost > 0 && Eval.requiresSect(program, e.cardName())) {
                cost = Math.max(0, cost + e.amount());
            }
        }
        int by = env.get("this") instanceof Eval.CardRef r ? r.iid() : -1;
        for (Statics.Effect e : Statics.of(g, "clan_requirement_cost")) {
            if (by >= 0 && cost > 0 && e.minion() == by && !"blood_only".equals(e.by()) && requiresClan(program, e.cardName())) {
                cost = Math.max(0, cost + e.amount());
            }
        }
        return cost;
    }

    /** The card requires that clan (its clan trait names it). */
    static boolean requiresClan(Ir.CardProgram program, String clan) {
        return program.traits().clans().stream().anyMatch(c -> c.replace('_', ' ').equalsIgnoreCase(clan.replace('_', ' ')));
    }

    static boolean affordable(Game g, Ir.CardProgram program, int seat, Map<String, Object> env) {
        return poolCost(g, program, seat, env) <= g.player(seat).pool;
    }

    static int poolCost(Ir.CardProgram program) {
        return cost(program.traits().poolCost());
    }

    private static int cost(String c) {
        if (c == null) {
            return 0;
        }
        try {
            return Integer.parseInt(c);
        } catch (NumberFormatException e) {
            throw new Unsupported("cost " + c);
        }
    }

    /** you, self, this (the minion playing it), action. */
    /** The play's requirements hold for the minion, or would with a title it may play as (Will of the Council). */
    static boolean requiresMet(Game g, Ir.Play play, Map<String, Object> env, int minion) {
        if (play.requires() == null || Eval.bool(g, play.requires(), env)) {
            return true;
        }
        return titleGrant(g, play, env, minion) != null || asAnyClanAndSect(g, play, env, minion);
    }

    private static final List<String> SECTS = List.of("Camarilla", "Sabbat", "Anarch", "Independent", "Laibon");

    /**
     * "You and Mata Hari can play cards requiring a sect and/or clan as if she were of that required sect and/or clan":
     * the requirements hold for some sect and clan she could be taken to have.
     */
    private static boolean asAnyClanAndSect(Game g, Ir.Play play, Map<String, Object> env, int minion) {
        if (minion < 0 || play.requires() == null) {
            return false;
        }
        List<String> clans = new java.util.ArrayList<>(g.clans(minion));
        List<String> sects = new java.util.ArrayList<>(List.of(String.valueOf(g.sect(minion))));
        if (Statics.has(g, "as_any_clan_and_sect", minion)) {
            int card = env.get("self") instanceof Eval.CardRef self ? self.iid() : -1;
            for (String c : com.github.enerccio.vtes.cards.Clans.ALL) {
                if (asIfClan(g, minion) && !clans.contains(c) && asIfFree(g, minion, "clan", c, card)) {
                    clans.add(c);
                }
            }
            for (String c : SECTS) {
                if (!sects.contains(c) && asIfFree(g, minion, "sect", c, card)) {
                    sects.add(c);
                }
            }
        } else {
            // "as if she were of that required clan" for named clans (Tatiana Stepanova), sects (Kemintiri [MERGED])
            boolean any = false;
            for (Statics.Effect e : Statics.of(g, "play_as_clan")) {
                if (e.minion() == minion) {
                    clans.add(String.valueOf(e.value()).replace('_', ' '));
                    any = true;
                }
            }
            for (Statics.Effect e : Statics.of(g, "play_as_sect")) {
                if (e.minion() == minion) {
                    sects.add(String.valueOf(e.value()));
                    any = true;
                }
            }
            if (!any) {
                return false;
            }
        }
        String saved = g.clanSectProbe;
        try {
            for (String sect : sects) {
                for (String clan : clans) {
                    g.clanSectProbe = minion + "|" + sect + "|" + clan;
                    if (Eval.bool(g, play.requires(), env)) {
                        return true;
                    }
                }
            }
        } finally {
            g.clanSectProbe = saved;
        }
        int card = env.get("self") instanceof Eval.CardRef self ? self.iid() : -1;
        return asIfTrait(g, play, env, minion, card, clans, sects) != null;
    }

    private static final List<String> TITLES = List.of("primogen", "prince", "justicar", "inner_circle", "bishop",
            "archbishop", "priscus", "cardinal", "regent", "baron", "magaji", "kholo", "liaison");

    private static final List<String> TRAITS = List.of("red_list", "black_hand", "seraph", "flight");

    /**
     * "Vidal can meet the clan, sect, or non-infernal vampire trait (e.g., Black Hand) requirement to play any card. He can
     * meet a given requirement only once each game": a title (a member of its sect then, LSJ 20050128; each generic title
     * once, PIB 20150306), Red List, Black Hand, Seraph or flight, or the lack of one ("non-Red List", LSJ 20081120-1), with
     * the clans and sects he may still meet. The first that meets the requirements, as {kind, value, sect, clan}, or null.
     */
    static String[] asIfTrait(Game g, Ir.Play play, Map<String, Object> env, int minion, int card, List<String> clans,
                              List<String> sects) {
        if (Statics.of(g, "as_any_clan_and_sect").stream().noneMatch(e -> e.minion() == minion
                && ("traits".equals(e.value()) || "titles".equals(e.value())))) {
            return null;
        }
        boolean titlesOnly = Statics.of(g, "as_any_clan_and_sect").stream().noneMatch(e -> e.minion() == minion
                && "traits".equals(e.value()));
        String savedT = g.titleProbe;
        String savedR = g.traitProbe;
        String savedC = g.clanSectProbe;
        try {
            for (String t : TITLES) {
                if (t.equals(g.title(minion)) || !asIfFree(g, minion, "title", t, card)) {
                    continue;
                }
                g.titleProbe = minion + ":" + t;
                String sect = titleSect(t);
                for (String clan : clans) {
                    g.clanSectProbe = minion + "|" + sect + "|" + clan;
                    if (Eval.bool(g, play.requires(), env)) {
                        return new String[] {"title", t, sect, clan};
                    }
                }
            }
            g.titleProbe = savedT;
            for (String trait : titlesOnly ? List.<String>of() : TRAITS) {
                boolean now = switch (trait) {
                    case "red_list" -> g.redList(minion);
                    case "black_hand" -> g.blackHand(minion);
                    case "seraph" -> g.seraph(minion);
                    default -> g.has(minion, new com.github.enerccio.vtes.cards.DisciplineLevel(
                            com.github.enerccio.vtes.cards.Discipline.FLIGHT, false));
                };
                if (trait.equals("flight") && now || !asIfFree(g, minion, "trait", trait + "=" + !now, card)) {
                    continue;
                }
                g.traitProbe = minion + "|" + trait + "|" + !now;
                for (String sect : sects) {
                    for (String clan : clans) {
                        g.clanSectProbe = minion + "|" + sect + "|" + clan;
                        if (Eval.bool(g, play.requires(), env)) {
                            return new String[] {"trait", trait + "=" + !now, sect, clan};
                        }
                    }
                }
            }
            return null;
        } finally {
            g.titleProbe = savedT;
            g.traitProbe = savedR;
            g.clanSectProbe = savedC;
        }
    }

    /**
     * The titles a minion under "as if he had that required title" (Vlad Tepes, titles only) may meet a card's requirements
     * as, when it doesn't meet them itself; empty otherwise.
     */
    static List<String> asIfTitles(Game g, int seat, Play p) {
        if (Statics.of(g, "as_any_clan_and_sect").stream().noneMatch(e -> e.minion() == p.minion && "titles".equals(e.value()))) {
            return List.of();
        }
        Ir.Play play = g.program(p.card).modes().isEmpty() ? null : g.program(p.card).modes().get(p.mode).play();
        if (play == null || play.requires() == null) {
            return List.of();
        }
        Map<String, Object> env = env(g, seat, p);
        if (Eval.bool(g, play.requires(), env)) {
            return List.of();
        }
        List<String> out = new ArrayList<>();
        String savedT = g.titleProbe;
        String savedC = g.clanSectProbe;
        try {
            String clan = g.clans(p.minion).isEmpty() ? "" : g.clans(p.minion).getFirst();
            for (String sect : List.of("Camarilla", "Sabbat", "Anarch", "Laibon", "Independent")) {
                g.clanSectProbe = p.minion + "|" + sect + "|" + clan;
                if (Eval.bool(g, play.requires(), env)) {
                    return List.of(); // a sect alone meets it (Abbot): no title to choose
                }
            }
            g.clanSectProbe = savedC;
            for (String t : TITLES) {
                if (t.equals(g.title(p.minion)) || !asIfFree(g, p.minion, "title", t, p.card)) {
                    continue;
                }
                g.titleProbe = p.minion + ":" + t;
                g.clanSectProbe = p.minion + "|" + titleSect(t) + "|" + clan;
                if (Eval.bool(g, play.requires(), env)) {
                    out.add(t);
                }
            }
        } finally {
            g.titleProbe = savedT;
            g.clanSectProbe = savedC;
        }
        return out;
    }

    /** The as-if grant covers clans too (Mata Hari, Vidal), not titles and sects alone (Vlad Tepes). */
    static boolean asIfClan(Game g, int minion) {
        return Statics.of(g, "as_any_clan_and_sect").stream().anyMatch(e -> e.minion() == minion && !"titles".equals(e.value()));
    }

    static String titleSect(String title) {
        return switch (title) {
            case "bishop", "archbishop", "priscus", "cardinal", "regent" -> "Sabbat";
            case "baron" -> "Anarch";
            case "magaji", "kholo" -> "Laibon";
            case "liaison" -> "Independent";
            default -> "Camarilla";
        };
    }

    /** Whether the grant may still meet that clan or sect: always, unless it is once each game and used by another card. */
    static boolean asIfFree(Game g, int minion, String kind, String value, int card) {
        boolean once = Statics.of(g, "as_any_clan_and_sect").stream().anyMatch(e -> e.minion() == minion && e.amount() > 0);
        if (!once) {
            return true;
        }
        Integer by = g.asIfUsed.get(minion + "|" + kind + "|" + value.replace('_', ' '));
        return by == null || by == card;
    }

    /**
     * As a card is played by a vampire that meets a clan or sect only once each game (Vidal Jarbeaux): the clan and sect
     * its requirements needed beyond its own are used, a cancelled card's too (ANK 20200710).
     */
    static void useClanSectGrant(Game g, int seat, Play p) {
        if (p.minion < 0 || !Statics.of(g, "as_any_clan_and_sect").stream().anyMatch(e -> e.minion() == p.minion && e.amount() > 0)) {
            return;
        }
        Ir.CardProgram program = g.program(p.card);
        java.util.Map<String, Integer> used = new HashMap<>(g.asIfUsed);
        List<String> own = g.clans(p.minion);
        List<String> clans = program.traits().clans();
        if (!clans.isEmpty() && clans.stream().noneMatch(c -> !own.isEmpty() && own.getFirst().equals(c))) {
            clans.stream().filter(c -> asIfFree(g, p.minion, "clan", c, -1)).findFirst()
                    .ifPresent(c -> used.put(p.minion + "|clan|" + c.replace('_', ' '), p.card));
        }
        Ir.Play play = program.modes().get(p.mode).play();
        if (play != null && play.requires() != null) {
            Map<String, Object> env = env(g, seat, p);
            if (!Eval.bool(g, play.requires(), env)) {
                String ownSect = String.valueOf(g.sect(p.minion));
                List<String> cl = new java.util.ArrayList<>(own);
                for (String c : com.github.enerccio.vtes.cards.Clans.ALL) {
                    if (!cl.contains(c) && asIfFree(g, p.minion, "clan", c, -1)) {
                        cl.add(c);
                    }
                }
                List<String> se = new java.util.ArrayList<>(List.of(ownSect));
                for (String c : SECTS) {
                    if (!se.contains(c) && asIfFree(g, p.minion, "sect", c, -1)) {
                        se.add(c);
                    }
                }
                String saved = g.clanSectProbe;
                try {
                    outer:
                    for (String sect : se) {
                        for (String clan : cl) {
                            g.clanSectProbe = p.minion + "|" + sect + "|" + clan;
                            if (Eval.bool(g, play.requires(), env)) {
                                if (!sect.equals(ownSect)) {
                                    used.put(p.minion + "|sect|" + sect, p.card);
                                }
                                if (!own.contains(clan)) {
                                    used.put(p.minion + "|clan|" + clan.replace('_', ' '), p.card);
                                }
                                break outer;
                            }
                        }
                    }
                } finally {
                    g.clanSectProbe = saved;
                }
                g.clanSectProbe = null;
                boolean met;
                String probe = saved;
                try {
                    met = false;
                    for (String sect : se) {
                        for (String clan : cl) {
                            g.clanSectProbe = p.minion + "|" + sect + "|" + clan;
                            met |= Eval.bool(g, play.requires(), env);
                        }
                    }
                } finally {
                    g.clanSectProbe = probe;
                }
                String[] t = met ? null : asIfTrait(g, play, env, p.minion, -1, cl, se);
                if (t != null) {
                    used.put(p.minion + "|" + t[0] + "|" + t[1].replace('_', ' '), p.card);
                    if (!t[2].equals(ownSect)) {
                        used.put(p.minion + "|sect|" + t[2], p.card);
                    }
                    if (!own.contains(t[3])) {
                        used.put(p.minion + "|clan|" + t[3].replace('_', ' '), p.card);
                    }
                    if (t[0].equals("title")) {
                        Map<Integer, String> grants = new HashMap<>(g.titleGrants);
                        grants.put(p.card, p.minion + ":" + t[1]);
                        g.titleGrants = Map.copyOf(grants);
                    } else {
                        Map<Integer, String> grants = new HashMap<>(g.traitGrants);
                        grants.put(p.card, p.minion + "|" + t[1].replace('=', '|'));
                        g.traitGrants = Map.copyOf(grants);
                    }
                    g.log(g.name(p.minion) + " plays " + g.name(p.card) + " as if " + t[1].replace('_', ' ')
                            .replace("=true", "").replace("=false", " (not)"));
                }
            }
        }
        if (!used.equals(g.asIfUsed)) {
            g.asIfUsed = Map.copyOf(used);
            g.log(g.name(p.minion) + " meets " + g.name(p.card) + "'s requirements as if of another clan or sect");
        }
    }

    /** The "play as if a title" effect that lets the minion meet the requirements, or null. */
    private static Statics.Effect titleGrant(Game g, Ir.Play play, Map<String, Object> env, int minion) {
        if (minion < 0 || play.requires() == null) {
            return null;
        }
        String cardName = env.get("self") instanceof Eval.CardRef sc && sc.iid() >= 0 ? g.name(sc.iid()) : null;
        for (Statics.Effect e : Statics.of(g, "play_as_title")) {
            if (e.minion() != minion || e.cardName() != null && !e.cardName().equals(cardName)) {
                continue;
            }
            // "burn 1 additional blood to play an action card" (Matteus): only an action card, with the blood to spare
            if ("action_only".equals(e.except()) && !(env.get("self") instanceof Eval.CardRef ac && ac.iid() >= 0
                    && CardRegistry.is(g.program(ac.iid()), com.github.enerccio.vtes.cards.CardType.ACTION))
                    || e.amount() > 0 && g.card(minion).counters < e.amount()) {
                continue;
            }
            String saved = g.titleProbe;
            g.titleProbe = minion + ":" + e.value();
            try {
                if (Eval.bool(g, play.requires(), env)) {
                    return e;
                }
            } finally {
                g.titleProbe = saved;
            }
        }
        return null;
    }

    /**
     * As a card is played: if the minion meets its requirements only through "as if he or she were a prince" (Will of
     * the Council), the card giving it is burned, and the card's own requirements see the title from now on.
     */
    static void useTitleGrant(Game g, int seat, Play p) {
        useTitleGrant(g, seat, p, null);
    }

    /** As above, the title chosen as the action was (Vlad Tepes: "as a prince"), or null. */
    static void useTitleGrant(Game g, int seat, Play p, String chosen) {
        if (p.minion < 0) {
            return;
        }
        useClanSectGrant(g, seat, p);
        Ir.Play play = g.program(p.card).modes().get(p.mode).play();
        if (play == null) {
            return;
        }
        Map<String, Object> env = env(g, seat, p);
        if (play.requires() == null || Eval.bool(g, play.requires(), env)) {
            return;
        }
        Statics.Effect e = titleGrant(g, play, env, p.minion);
        if (e == null) {
            // "as if he had that required title" (Vlad Tepes): its effects see the title, and its sect (ANK 20201028,
            // LSJ 20050128); a grant once each game (Vidal Jarbeaux) is recorded as it is used
            if (!g.titleGrants.containsKey(p.card) && Statics.of(g, "as_any_clan_and_sect").stream()
                    .anyMatch(x -> x.minion() == p.minion && x.amount() == 0)) {
                List<String> clans = g.clans(p.minion).isEmpty() ? List.of("") : g.clans(p.minion);
                String[] t = chosen != null ? new String[] {"title", chosen}
                        : asIfTrait(g, play, env, p.minion, p.card, clans, List.of(String.valueOf(g.sect(p.minion))));
                if (t != null && t[0].equals("title")) {
                    Map<Integer, String> grants = new HashMap<>(g.titleGrants);
                    grants.put(p.card, p.minion + ":" + t[1]);
                    g.titleGrants = Map.copyOf(grants);
                    g.log(g.name(p.minion) + " plays " + g.name(p.card) + " as if " + t[1].replace('_', ' '));
                }
            }
            return;
        }
        Map<Integer, String> grants = new HashMap<>(g.titleGrants);
        grants.put(p.card, p.minion + ":" + e.value());
        g.titleGrants = Map.copyOf(grants);
        g.log(g.name(p.minion) + " plays " + g.name(p.card) + " as if " + e.value()
                + (e.target() >= 0 ? " (" + g.name(e.target()) + ")" : ""));
        if (e.target() >= 0) {
            g.burn(e.target());
        }
        if (e.amount() > 0) {
            // "burn 1 additional blood" (Matteus)
            CardInstance mc = g.card(p.minion);
            int paid = Math.min(mc.counters, e.amount());
            mc.counters -= paid;
            g.log(g.name(p.minion) + " burns " + paid + " blood, " + mc.counters + " left");
        }
    }

    static Map<String, Object> env(Game g, int seat, Play p) {
        g.reading = p.card;
        Map<String, Object> env = new HashMap<>();
        if (p.minion >= 0) {
            env.put("this", new Eval.CardRef(p.minion));
        }
        env.put("you", new Eval.Meth(seat));
        env.put("self", new Eval.CardRef(p.card));
        if (p.x >= 0) {
            env.put("X", p.x);
        }
        if (g.action != null) {
            env.put("action", new Eval.ActionRef());
            // the minion attempting to block, or the one that blocked, until block resolution (Obedience: "about to
            // enter combat with an acting younger vampire")
            if (g.action.blocker >= 0) {
                env.put("blocker", new Eval.CardRef(g.action.blocker));
            }
        }
        if (g.referendum != null) {
            env.put("referendum", new Eval.ReferendumRef());
        }
        if (g.beingOusted >= 0) {
            env.put("ousted", new Eval.Meth(g.beingOusted));
        }
        if (g.combat != null || g.lastCombat != null && g.action != null) {
            env.put("combat", new Eval.CombatRef()); // after combat: the combat just ended (Transfusion [THN])
        }
        if (g.combat != null && g.combat.torporCandidate >= 0) {
            env.put("vampire", new Eval.CardRef(g.combat.torporCandidate)); // torpor_replacement
        }
        if (g.combat != null && g.combat.preventing >= 0) {
            env.put("damage", new Eval.DamageRef(g.combat.preventing)); // damage_prevention (Hidden Strength)
        }
        if (g.combat != null && p.minion >= 0 && g.combat.side(p.minion) >= 0) {
            env.put("opponent", new Eval.CardRef(g.combat.opponent(p.minion)));
        }
        if (g.bloodHuntBurning >= 0) {
            env.put("vampire", new Eval.CardRef(g.bloodHuntBurning)); // blood_hunt_burns
        }
        if (g.wouldGain >= 0) {
            env.put("gainer", new Eval.CardRef(g.wouldGain)); // blood_would_gain
            env.put("gained", g.wouldGainAmount);
        }
        if (g.wouldBurn >= 0) {
            env.put("vampire", new Eval.CardRef(g.wouldBurn)); // would_burn
        }
        if (g.influenced >= 0) {
            env.put("vampire", new Eval.CardRef(g.influenced)); // influenced
        }
        if (g.titledLeaving >= 0) {
            env.put("leaving", new Eval.CardRef(g.titledLeaving)); // titled_leaves_ready
        }
        if (g.burnedBy != null) {
            env.put("burner", new Eval.CardRef(g.burnedBy[0])); // vampire_burned
            env.put("burned", new Eval.CardRef(g.burnedBy[1]));
        }
        if (g.diablerieDone != null) {
            env.put("diablerist", new Eval.CardRef(g.diablerieDone[0])); // diablerie_begins
            env.put("victim", new Eval.CardRef(g.diablerieDone[1]));
        }
        if (!g.asPlayed.isEmpty()) {
            env.put("played", new Eval.CardRef(g.asPlayed.getLast().card()));
        }
        return env;
    }

    /** Whether the card's mode gives a maneuver or a press (Wave of Lethargy). */
    static boolean maneuverOrPress(Ir.CardProgram program, int mode) {
        Ir.ModeProgram m = program.modes().get(Math.min(mode, program.modes().size() - 1));
        return m.play() != null && m.play().effect() != null
                && (Prims.contains(m.play().effect(), "maneuver") || Prims.contains(m.play().effect(), "press"));
    }
}
