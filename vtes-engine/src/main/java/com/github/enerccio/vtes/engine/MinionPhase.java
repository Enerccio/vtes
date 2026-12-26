package com.github.enerccio.vtes.engine;

import com.github.enerccio.vtes.cards.CardType;

import com.github.enerccio.vtes.dsl.ir.Ir;

import java.util.ArrayList;
import java.util.List;

/**
 * The turn player's ready unlocked minions take actions one at a time (Rulebook pp. 18-19). A ready unlocked vampire
 * with no blood must hunt, and while one has a hunt to make no other action can be taken (p. 21); so must one a card
 * says must hunt this turn (Childe of the Revolution), until it has.
 * <p>
 * Sequencing applies at every stage (p. 8): the turn player may also use abilities usable in the minion phase; once
 * they are done, the other Methuselahs, clockwise, may use theirs ("during any Methuselah's minion phase, this
 * vampire can lock this card to take an action": Enkil Cog), and anything used gives the impulse back to the turn
 * player. The phase ends when all pass in a row. An action taken that way has its minion's controller as the acting
 * Methuselah, while the turn player stays who it is (ENGINE-CONV-005).
 */
final class MinionPhase extends Task {

    /** The turn player has passed: the others are asked, from {@link #other} places to the turn player's left. */
    private boolean passed;
    private int other = 1;

    /** The actions offered, and whether a hunt is mandatory (then nothing else is offered and there is no pass). */
    record Offer(List<Question.Option> options, boolean mandatory) {
    }

    /**
     * The actions {@code minions} (ready unlocked ones, and ones in torpor, which may only leave it) of {@code seat}
     * may take now.
     */
    static Offer actions(Game g, int seat, List<Integer> minions) {
        List<Question.Option> options = new ArrayList<>();
        List<Integer> mandatory = new ArrayList<>();
        List<Integer> free = new ArrayList<>();
        List<Integer> torpor = new ArrayList<>();
        List<Integer> locked = new ArrayList<>();
        List<Integer> restricted = new ArrayList<>();
        List<Integer> huntOnly = new ArrayList<>();
        // "if there are any vampires in torpor that the attached vampire can diablerize, they cannot perform any action
        // other than diablerie" (Undying Thirst)
        List<Integer> thirsty = new ArrayList<>();
        for (int m : minions) {
            CardInstance c = g.card(m);
            if (Statics.has(g, "cannot_act", m)) {
                continue; // Ponticulus: "He cannot act"
            }
            if (c.zone == Zone.TORPOR) {
                torpor.add(m);
                continue;
            }
            if (c.zone != Zone.READY || !g.isMinion(m)
                    || c.recruitedTurn == g.turnNumber && !g.program(m).tags().contains("acts_when_recruited")) {
                continue; // an ally cannot act the turn it is recruited (p. 22), unless it says so (Infernal Servitor)
            }
            if (c.locked) {
                locked.add(m); // only for action cards "only usable by a locked vampire" (Force of Will)
                continue;
            }
            boolean mustHunt = g.isVampire(m) && (c.counters == 0
                    || Statics.has(g, "must_hunt", m) && c.huntedTurn != g.turnNumber);
            if (g.isVampire(m) && c.counters < Torpor.announceCost(g, m, null, -1)) {
                continue; // it can't burn the blood to attempt any action (Seeds of Corruption)
            }
            if (!mustHunt && basicBleedOnly(g, m) && c.bledTurn == g.turnNumber && c.forcedBledTurn != g.turnNumber) {
                continue; // a bleed made mandatory after she has bled this turn: stuck (Elen Kamjian, ANK 20211009-2)
            }
            if (!mustHunt && Statics.of(g, "must_take_card_action").stream().filter(e -> e.minion() == m).count() >= 2) {
                continue; // "if a minion has two of those, he is stuck and cannot act" (Lunatic Eruption, LSJ 20041103)
            }
            boolean thirst = g.isVampire(m) && !thirstDiableries(g, m).isEmpty();
            if (thirst) {
                thirsty.add(m); // only diableries, free not to act; if it must hunt, a diablerie may replace the hunt
                if (mustHunt) {
                    mandatory.add(m);
                }
            } else if (Statics.has(g, "only_card_actions", m)) {
                restricted.add(m); // Reality [chi]: "cannot perform actions except to burn this card"
            } else if (mustHunt) {
                mandatory.add(m);
            } else if (Statics.has(g, "hunt_only", m)) {
                huntOnly.add(m); // "cannot perform non-hunt actions" (Nosferatu Bestial)
            } else {
                free.add(m);
            }
        }
        // a vampire that must hunt takes a hunt action: the basic one, or another hunt (Restricted Vitae's "can steal 1
        // blood from a younger vampire as a (D) hunt action"); one that may take none (Change of Target) is stuck and
        // cannot act (LSJ 19980112)
        for (int m : mandatory) {
            if (thirsty.contains(m)) {
                options.addAll(thirstDiableries(g, m)); // "they must either hunt or diablerize" (LSJ 20081213-2)
            }
            if (g.mayTake(m, "basic:hunt:-1") && !Statics.has(g, "cannot_hunt", m)) {
                options.add(Question.Option.of("hunt:" + m, g.name(m) + " hunts"));
            }
            // "the attached vampire cannot hunt; if they must hunt, they go to torpor instead" (Pulled Fangs)
            if (Statics.has(g, "torpor_instead_of_hunt", m)) {
                options.add(Question.Option.of("fangs:" + m, g.name(m) + " must hunt: goes to torpor instead"));
            }
        }
        if (!mandatory.isEmpty()) {
            for (CardPlays.ActionPlay a : CardPlays.actions(g, seat, mandatory)) {
                if (a.kind().equals("hunt")) {
                    options.add(Question.Option.of(a.id(), a.label()));
                }
            }
            for (CardPlays.ActionPlay a : Abilities.actions(g, seat, mandatory)) {
                if (a.kind().equals("hunt")) {
                    options.add(Question.Option.of(Abilities.actionId(a), a.label()));
                }
            }
        }
        if (!options.isEmpty()) {
            return new Offer(options, true);
        }
        // "the attached minion must enter combat with a minion controlled by their prey as a (D) action unless they must
        // hunt" (Lunatic Eruption): before any action that is not mandatory (LSJ 20001127); the action a card tagged
        // forced_action on it gives; once taken, or with none it can take, the minion is free (LSJ 20090226)
        List<Integer> forced = free.stream().filter(m -> Statics.has(g, "must_take_card_action", m)).toList();
        if (!forced.isEmpty()) {
            for (CardPlays.ActionPlay a : Abilities.actions(g, seat, forced)) {
                if (g.program(a.card()).tags().contains("forced_action")
                        && "forced".equals(Abilities.mode(g, a.card()).abilities().get(a.mode()).label())) {
                    options.add(Question.Option.of(Abilities.actionId(a), a.label()));
                }
            }
            if (!options.isEmpty()) {
                return new Offer(options, true);
            }
        }
        // "when any older vampires are in torpor that Phillipe may diablerize, he must attempt a diablerie action (unless
        // he must hunt)": the diablerie actions are mandatory for him
        for (int m : free) {
            if (!Statics.has(g, "must_diablerise", m) || Statics.has(g, "cannot_diablerise", m)) {
                continue;
            }
            for (int s : g.alive()) {
                for (int v : g.player(s).zone(Zone.TORPOR)) {
                    if (v != m && g.isVampire(v) && g.capacity(v) > g.capacity(m) && !Statics.has(g, "held_in_torpor", v)
                            && g.mayTake(m, ActionTask.basicKey("diablerise", ActionTask.victimTarget(g, m, v), v))) {
                        options.add(Question.Option.of("diablerise:" + m + ":" + v, g.name(m) + " diablerises " + g.name(v)));
                    }
                }
            }
        }
        if (!options.isEmpty()) {
            return new Offer(options, true);
        }
        int prey = g.prey(seat);
        // "that minion must bleed your prey unless they must hunt" (Spirit Marionette [OBE]), before any action that is
        // not mandatory (LSJ 20011216-2), with a card too (LSJ 20021121-2)
        // "each of these vampires must bleed this turn" (Chain of Command): the same, as a lasting modifier
        List<Integer> bleeders = free.stream().filter(m -> (g.card(m).mustBleedPrey || Statics.has(g, "must_bleed", m))
                && g.card(m).bledTurn != g.turnNumber).toList();
        for (int m : bleeders) {
            if (prey >= 0 && !Statics.cannotBleed(g, m, prey) && g.mayTake(m, "basic:bleed:" + prey)
                    && !Statics.has(g, "cannot_take_directed_actions", m)) {
                options.add(Question.Option.of("bleed:" + m, g.name(m) + " bleeds " + g.seatName(prey)));
            }
        }
        if (!bleeders.isEmpty()) {
            // a bleed action card doesn't meet a basic must_bleed (Elen Kamjian: not Flurry of Action, ANK 20211009-2)
            for (CardPlays.ActionPlay a : CardPlays.actions(g, seat, bleeders.stream().filter(m -> !basicBleedOnly(g, m)).toList())) {
                if (a.kind().equals("bleed")) {
                    options.add(Question.Option.of(a.id(), a.label()));
                }
            }
        }
        if (!options.isEmpty()) {
            return new Offer(options, true);
        }
        for (int m : free) {
            // one bleed action each turn, even if the minion unlocks (Rulebook p. 20)
            if (prey >= 0 && g.card(m).bledTurn != g.turnNumber && !Statics.cannotBleed(g, m, prey) && g.mayTake(m, "basic:bleed:" + prey)
                    && g.card(m).counters >= Torpor.kindCost(g, m, "bleed") + Torpor.announceCost(g, m, "bleed", prey) && !Statics.has(g, "cannot_take_directed_actions", m)) {
                options.add(Question.Option.of("bleed:" + m, g.name(m) + " bleeds " + g.seatName(prey)));
            }
            if (g.isVampire(m) && g.mayTake(m, "basic:hunt:-1") && !Statics.has(g, "cannot_hunt", m)) {
                options.add(Question.Option.of("hunt:" + m, g.name(m) + " hunts"));
            }
            // "Pariah cannot take undirected actions other than hunting": a rescue or diablerie of another's vampire is
            // directed, of your own undirected
            boolean undirectedOk = !Statics.has(g, "cannot_take_undirected_actions", m);
            if (g.isVampire(m)) {
                List<Question.Option> t = new ArrayList<>();
                torporActions(g, m, t);
                for (Question.Option o : t) {
                    int v = Integer.parseInt(o.id().split(":")[2]);
                    if (undirectedOk || g.controller(v) != seat) {
                        options.add(o);
                    }
                }
                redListActions(g, seat, m, options);
            }
            if (undirectedOk) {
                equipFrom(g, seat, m, options);
                becomeAnarch(g, seat, m, options);
            }
            // "any minion may burn an incapacitated imbued and take its equipment as a (D) action" (the imbued appendix)
            for (int s : g.alive()) {
                for (int t : g.player(s).zone(Zone.INCAPACITATED)) {
                    int target = ActionTask.victimTarget(g, m, t);
                    if ((target >= 0 || undirectedOk) && g.mayTake(m, ActionTask.basicKey("burnimbued", target, t))) {
                        options.add(Question.Option.of("burnimbued:" + m + ":" + t, g.name(m) + " burns the incapacitated " + g.name(t)));
                    }
                }
            }
        }
        for (int m : thirsty) {
            options.addAll(thirstDiableries(g, m));
        }
        for (int m : huntOnly) {
            if (g.mayTake(m, "basic:hunt:-1") && !Statics.has(g, "cannot_hunt", m)) {
                options.add(Question.Option.of("hunt:" + m, g.name(m) + " hunts"));
            }
        }
        if (!huntOnly.isEmpty()) {
            for (CardPlays.ActionPlay a : CardPlays.actions(g, seat, huntOnly)) {
                if (a.kind().equals("hunt")) {
                    options.add(Question.Option.of(a.id(), a.label()));
                }
            }
            for (CardPlays.ActionPlay a : Abilities.actions(g, seat, huntOnly)) {
                if (a.kind().equals("hunt")) {
                    options.add(Question.Option.of(Abilities.actionId(a), a.label()));
                }
            }
        }
        // a vampire in torpor can take no action but leave torpor (Rulebook p. 34): 2 blood (p. 23)
        for (int m : torpor) {
            if (g.isVampire(m) && !g.card(m).locked && !Statics.has(g, "held_in_torpor", m) && g.card(m).counters >= 2 + Torpor.actionCost(g, m) + Torpor.kindCost(g, m, "leave_torpor")
                    && g.mayTake(m, ActionTask.basicKey("leave_torpor", -1, -1))) {
                options.add(Question.Option.of("leave_torpor:" + m, g.name(m) + " leaves torpor"));
            }
        }
        for (CardPlays.ActionPlay a : CardPlays.actions(g, seat, free)) {
            options.add(Question.Option.of(a.id(), a.label()));
        }
        // a locked minion takes no action (p. 18) but with a card that says it may (Force of Will)
        for (CardPlays.ActionPlay a : CardPlays.actions(g, seat, locked)) {
            Ir.CardProgram program = g.program(a.card());
            Ir.Play play = program.modes().isEmpty() ? null : program.modes().get(a.mode()).play();
            if (play != null && CardPlays.lockedOnly(play.requires())) {
                options.add(Question.Option.of(a.id(), a.label()));
            }
        }
        // a vampire in torpor takes no action but leave torpor (p. 34), or one a card says it may (Rapid Healing: "only
        // usable by a vampire in torpor")
        for (CardPlays.ActionPlay a : CardPlays.actions(g, seat, torpor)) {
            Ir.CardProgram program = g.program(a.card());
            Ir.Play play = program.modes().isEmpty() ? null : program.modes().get(a.mode()).play();
            if (play != null && CardPlays.torporOnly(play.requires())) {
                options.add(Question.Option.of(a.id(), a.label()));
            }
        }
        for (CardPlays.ActionPlay a : Abilities.actions(g, seat, free)) {
            options.add(Question.Option.of(Abilities.actionId(a), a.label()));
        }
        for (CardPlays.ActionPlay a : Abilities.actions(g, seat, restricted)) {
            for (Statics.Effect e : Statics.of(g, "only_card_actions")) {
                if (e.minion() == a.minion() && e.target() == a.card()) {
                    options.add(Question.Option.of(Abilities.actionId(a), a.label()));
                }
            }
        }
        return new Offer(options, false);
    }

    @Override
    protected Step step(Game g) {
        int seat = g.turnPlayer;
        if (g.lastStandNext >= 0) {
            return DONE; // Last Stand: the turn ends once the action is over
        }
        if (!passed) {
            List<Integer> minions = new ArrayList<>(g.readyMinions(seat));
            minions.addAll(g.player(seat).zone(Zone.TORPOR));
            Offer c = actions(g, seat, minions);
            List<Question.Option> options = new ArrayList<>(c.options());
            if (!c.mandatory()) {
                options.addAll(Abilities.options(g, Abilities.legal(g, seat, Abilities.Window.PHASE)));
                // out-of-turn master cards whose text lets them be played in your minion phase (Emergency Preparations)
                options.addAll(CardPlays.options(g, CardPlays.legal(g, seat, CardPlays.Window.MINION_PHASE)));
            }
            if (!options.isEmpty()) {
                if (!c.mandatory()) {
                    options.add(Question.Option.pass("end the minion phase"));
                }
                return ask(new Question(seat, "minion.action", "Minion phase", options, true));
            }
            passed = true;
            other = 1;
        }
        int n = g.players.size();
        while (other < n) {
            int s = g.around(seat, other);
            if (!g.player(s).ousted) {
                List<Question.Option> options = new ArrayList<>(Abilities.options(g, Abilities.legal(g, s, Abilities.Window.PHASE)));
                options.addAll(offTurn(g, s));
                if (!options.isEmpty()) {
                    options.add(Question.Option.pass("done"));
                    return ask(new Question(s, "minion.others", "minion phase of " + g.seatName(seat), options, false));
                }
            }
            other++;
        }
        return DONE;
    }

    @Override
    protected void answer(Game g, Question q, Question.Option chosen) {
        if (q.kind().equals("minion.others")) {
            if (chosen.pass()) {
                other++;
            } else {
                passed = false; // anything used gives the impulse back to the turn player (p. 8)
                if (chosen.id().startsWith("use:")) {
                    g.push(new AbilityTask(g, q.seat(), Abilities.Use.parse(chosen.id())));
                } else {
                    start(g, q.seat(), chosen.id()); // an off-turn action: its controller is the acting Methuselah
                }
            }
            return;
        }
        if (chosen.pass()) {
            passed = true;
            other = 1;
            return;
        }
        if (chosen.id().startsWith("use:")) {
            g.push(new AbilityTask(g, q.seat(), Abilities.Use.parse(chosen.id())));
            return;
        }
        if (chosen.id().startsWith("play:")) {
            g.push(new PlayTask(g, q.seat(), CardPlays.Play.parse(chosen.id())));
            return;
        }
        start(g, q.seat(), chosen.id());
    }

    /**
     * "Unlocked Malkavians can take actions in any Methuselah's minion phase (follow normal sequencing rules)" (Madness
     * Network): the actions of the seat's unlocked minions of that clan, ready or in torpor (RTR 19950509), offered when
     * the seat has the impulse in another Methuselah's minion phase. Its controller is the acting Methuselah, the turn
     * player stays (ENGINE-CONV-005); a must-hunt still applies to the minion, but nothing is forced off turn.
     */
    static List<Question.Option> offTurn(Game g, int seat) {
        List<String> clans = Statics.of(g, "off_turn_actions").stream().map(Statics.Effect::cardName).toList();
        if (seat == g.turnPlayer) {
            return List.of();
        }
        // "the Ankou can burn that vampire as a (D) action that turn (even on another Methuselah's turn)": an ability
        // action of a card tagged acts_off_turn, offered to its ready unlocked vampire
        List<Question.Option> own = new ArrayList<>();
        for (int m : g.player(seat).zone(Zone.READY)) {
            if (g.program(m).tags().contains("acts_off_turn") && !g.card(m).locked) {
                for (Question.Option o : actions(g, seat, List.of(m)).options()) {
                    if (o.id().startsWith("useact:" + m + ":")) {
                        own.add(o);
                    }
                }
            }
        }
        if (clans.isEmpty()) {
            return own;
        }
        List<Integer> minions = new ArrayList<>();
        for (Zone z : List.of(Zone.READY, Zone.TORPOR)) {
            for (int m : g.player(seat).zone(z)) {
                if (g.isVampire(m) && !g.card(m).locked && g.clans(m).stream().anyMatch(clans::contains)) {
                    minions.add(m);
                }
            }
        }
        List<Question.Option> out = new ArrayList<>(minions.isEmpty() ? List.of() : actions(g, seat, minions).options());
        own.stream().filter(o -> out.stream().noneMatch(x -> x.id().equals(o.id()))).forEach(out::add);
        return out;
    }

    /** Starts the action an option of {@link #actions} stands for. */
    static void start(Game g, int seat, String id) {
        String[] parts = id.split(":");
        if (parts[0].equals("act")) {
            int card = Integer.parseInt(parts[1]);
            int mode = Integer.parseInt(parts[2]);
            int minion = Integer.parseInt(parts[3]);
            CardPlays.ActionPlay a = CardPlays.actions(g, seat, List.of(minion)).stream()
                    .filter(x -> x.id().equals(id)).findFirst().orElseThrow(() -> new NotPossible(id));
            int x = parts.length > 4 && parts[4].startsWith("x") ? Integer.parseInt(parts[4].substring(1)) : -1;
            String title = parts.length > 4 && parts[parts.length - 1].startsWith("t") ? parts[parts.length - 1].substring(1) : null;
            CardPlays.useTitleGrant(g, seat, new CardPlays.Play(card, mode, minion, x), title);
            g.push(new ActionTask(minion, a.kind(), a.target(), card, mode).withX(x));
            return;
        }
        if (parts[0].equals("useact")) {
            int card = Integer.parseInt(parts[1]);
            int index = Integer.parseInt(parts[2]);
            int minion = Integer.parseInt(parts[3]);
            CardPlays.ActionPlay a = Abilities.actions(g, seat, List.of(minion)).stream()
                    .filter(x -> x.card() == card && x.mode() == index).findFirst().orElseThrow(() -> new NotPossible(id));
            g.push(new ActionTask(minion, a.kind(), a.target(), card, index, true).ofBorne(g));
            return;
        }
        int minion = Integer.parseInt(parts[1]);
        if (parts[0].equals("fangs")) {
            g.log(g.name(minion) + " must hunt and cannot: goes to torpor instead");
            g.sendToTorpor(minion);
            return;
        }
        if (parts[0].equals("equipfrom")) {
            g.push(ActionTask.equipFrom(minion, Integer.parseInt(parts[2])));
            return;
        }
        if (parts[0].equals("redlist")) {
            g.card(minion).redHuntTurn = g.turnNumber; // once each turn, blocked or not
            g.push(ActionTask.atVictim(g, minion, "redlist", Integer.parseInt(parts[2])));
            return;
        }
        if (parts[0].equals("rescue") || parts[0].equals("diablerise") || parts[0].equals("burnimbued")) {
            g.push(ActionTask.atVictim(g, minion, parts[0], Integer.parseInt(parts[2])));
            return;
        }
        int target = parts[0].equals("bleed") ? g.prey(seat) : -1;
        g.push(new ActionTask(minion, parts[0], target));
    }

    /**
     * Equip with an equipment card one of your other minions has (Rulebook p. 21): no cost, and the card's own
     * requirements are not checked, since it is not played (Femur of Toomler, ANK 20180719-3). One card per action.
     */
    private static void equipFrom(Game g, int seat, int m, List<Question.Option> options) {
        List<Integer> others = new ArrayList<>(g.player(seat).zone(Zone.READY));
        others.addAll(g.player(seat).zone(Zone.TORPOR));
        for (int o : others) {
            if (o == m || !g.isMinion(o)) {
                continue;
            }
            for (int e : g.card(o).attached) {
                if (CardRegistry.is(g.program(e), CardType.EQUIPMENT) && (g.program(e).tags().contains("not_equipment_in_play")
                        || !Statics.has(g, "cannot_have_equipment", m))
                        && !g.unmovable(e) && g.mayTake(m, ActionTask.basicKey("equip", -1, e))) {
                    options.add(Question.Option.of("equipfrom:" + m + ":" + e,
                            g.name(m) + " takes " + g.name(e) + " from " + g.name(o)));
                }
            }
        }
    }

    /**
     * Become Anarch (Rulebook, advanced rules): any ready untitled non-Anarch vampire, as an undirected +1 stealth action
     * costing 2 blood, or 1 blood if its controller controls another ready Anarch, paid on success; a card in play may set
     * the cost (Brunhilde: 0).
     */
    static int anarchCost(Game g, int seat, int m) {
        for (Statics.Effect e : Statics.of(g, "become_anarch_cost")) {
            if (e.player() == seat) {
                return e.amount();
            }
        }
        boolean other = g.player(seat).zone(Zone.READY).stream()
                .anyMatch(v -> v != m && g.isVampire(v) && "Anarch".equals(g.sect(v)));
        return other ? 1 : 2;
    }

    private static void becomeAnarch(Game g, int seat, int m, List<Question.Option> options) {
        if (g.card(m).zone != Zone.READY || !g.isVampire(m) || "Anarch".equals(g.sect(m)) || g.title(m) != null
                || g.card(m).counters < anarchCost(g, seat, m) + Torpor.kindCost(g, m, "anarch")
                || !g.mayTake(m, ActionTask.basicKey("anarch", -1, -1))) {
            return;
        }
        options.add(Question.Option.of("anarch:" + m, g.name(m) + " becomes Anarch"));
    }

    /**
     * A ready vampire may enter combat with a Red List minion its Methuselah marked this turn, as a +1 stealth (D) action
     * that costs 1 blood, once each turn (Rulebook p. 41).
     */
    private static void redListActions(Game g, int seat, int m, List<Question.Option> options) {
        if (g.card(m).redHuntTurn == g.turnNumber || g.card(m).counters < 1) {
            return;
        }
        for (int s : g.alive()) {
            for (int t : g.player(s).zone(Zone.READY)) {
                if (t != m && g.redMarked(seat, t) && g.redList(t)
                        && g.mayTake(m, ActionTask.basicKey("redlist", ActionTask.victimTarget(g, m, t), t))) {
                    options.add(Question.Option.of("redlist:" + m + ":" + t, g.name(m) + " enters combat with " + g.name(t)
                            + " (Red List)"));
                }
            }
        }
    }

    /**
     * A ready vampire may rescue or diablerise a vampire in any Methuselah's torpor region (Rulebook p. 23); a rescue
     * costs 2 blood, from either vampire or split between them.
     */
    /** The diableries a vampire under Undying Thirst ({@code only_diablerie}) may take; none if it can't diablerise (LSJ 20050324-2). */
    private static List<Question.Option> thirstDiableries(Game g, int m) {
        if (!Statics.has(g, "only_diablerie", m) || Statics.has(g, "cannot_diablerise", m)) {
            return List.of();
        }
        List<Question.Option> t = new ArrayList<>();
        torporActions(g, m, t);
        t.removeIf(o -> !o.id().startsWith("diablerise:"));
        return t;
    }

    private static void torporActions(Game g, int m, List<Question.Option> options) {
        for (int seat : g.alive()) {
            for (int v : g.player(seat).zone(Zone.TORPOR)) {
                if (v == m || !g.isVampire(v) || Statics.has(g, "held_in_torpor", v)) {
                    continue; // a hostage cannot be moved to the ready region or diablerised (Carver's Meat Packing)
                }
                int at = ActionTask.victimTarget(g, m, v);
                if (!Torpor.rescueSplits(g, m, v).isEmpty() && g.mayTake(m, ActionTask.basicKey("rescue", at, v))
                        && !Statics.has(g, "cannot_rescue", m)) {
                    options.add(Question.Option.of("rescue:" + m + ":" + v, g.name(m) + " rescues " + g.name(v)));
                }
                if (g.mayTake(m, ActionTask.basicKey("diablerise", at, v)) && !Statics.has(g, "cannot_diablerise", m)) {
                    options.add(Question.Option.of("diablerise:" + m + ":" + v, g.name(m) + " diablerises " + g.name(v)));
                }
            }
        }
    }


    /** The minion must take the basic bleed (must_bleed with basic: true, Elen Kamjian). */
    static boolean basicBleedOnly(Game g, int m) {
        return Statics.of(g, "must_bleed").stream().anyMatch(e -> e.minion() == m && e.amount() == 1);
    }
}
