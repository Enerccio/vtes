package com.github.enerccio.vtes.engine;

import com.github.enerccio.vtes.dsl.ir.Ir;
import java.util.ArrayList;
import java.util.List;

/**
 * Unlock all your cards, except those that do not unlock as normal, and deal with contested titles (Rulebook pp. 3, 18):
 * a vampire left alone by the others' yielding acquires its title, a ready vampire pays 1 blood or yields, one with no
 * blood or in torpor yields; a contested card is turned face up when its rivals are gone, else its controller pays 1 pool
 * or yields it (p. 17). Then the unlock-phase effects in the order you choose (Rulebook p. 17): gaining 1 pool if you have the Edge, which is optional, and the abilities of your cards that
 * are used during your unlock phase (hunting grounds, Vessel).
 */
final class UnlockPhase extends Task {

    private boolean unlocked;
    private boolean contestsDone;
    /** The vampires whose title contest has been dealt with this phase (immutable: tasks are copied shallowly). */
    private List<Integer> contested = List.of();
    /** The triggers of the phase the turn player has not resolved yet (immutable). */
    private List<Game.Firing> triggers = List.of();
    /** The cards of those triggers that were in play as they were raised (immutable). */
    private List<Integer> inPlayAtRaise = List.of();
    private boolean edgeDone;
    private boolean finished;
    /** Began the turn with an exhausted library and less than a full hand: may withdraw (Rulebook p. 38). */
    private boolean mayWithdraw;
    private boolean replaced;

    @Override
    protected Step step(Game g) {
        int seat = g.turnPlayer;
        if (!replaced) {
            // cards held back until this unlock phase (Port Authority) are replaced before anything unlocks, and no other
            // unlock effect can be ordered before them (ANK 20200629-2, LSJ 20091208)
            replaced = true;
            g.raise("unlock_begins", seat, -1, java.util.Map.of());
            return AGAIN;
        }
        if (!unlocked) {
            // a withdrawal announced in the last unlock phase succeeds or fails as this one starts (Rulebook p. 38)
            if (g.resolveWithdrawal(seat) || g.player(seat).ousted) {
                return DONE;
            }
            PlayerState me = g.player(seat);
            // a short hand counts only where hands follow the hand size (a scenario table's hand is as written)
            // who has a recursion left has not exhausted their library (VEKN tournament rules 7.2.2)
            mayWithdraw = g.handRule && me.zone(Zone.LIBRARY).isEmpty() && me.recursions == 0 && me.zone(Zone.HAND).size() < g.handSize(seat);
            // "any Methuselah who has exhausted his or her library and begins his or her unlock phase with less than a
            // full hand must attempt to withdraw" (Brinksmanship)
            if (mayWithdraw && !Statics.of(g, "forces_withdrawal").isEmpty()) {
                g.startWithdrawal(seat, true);
                mayWithdraw = false;
            }
            unlocked = true;
            // "until your next unlock phase" ends before unlocking or contests (Malkavian Dementia, ANK 20200629-2)
            g.endTemporaryControl(CardInstance.NEXT_UNLOCK, seat);
            PlayerState p = g.player(seat);
            // "if Dr. Jest is unlocked at the start of your turn": read before anything unlocks
            g.unlockedAtTurnStart.clear();
            for (int iid : p.zone(Zone.READY)) {
                if (!g.card(iid).locked) {
                    g.unlockedAtTurnStart.add(iid);
                }
            }
            List<Integer> all = new ArrayList<>();
            for (Zone z : List.of(Zone.READY, Zone.TORPOR, Zone.IN_PLAY, Zone.INCAPACITATED)) {
                for (int iid : p.zone(z)) {
                    all.add(iid);
                    all.addAll(g.card(iid).attached);
                }
            }
            // an infernal minion does not unlock as normal (Rulebook p. 41): its controller may pay for it below
            for (int iid : all) {
                if (Statics.doesNotUnlock(g, iid) || infernal(g, iid)) {
                    continue;
                }
                // "burns 1 additional blood to unlock" (Whispers of the Nictuku): one that can't pay stays locked
                int cost = g.card(iid).locked ? Statics.unlockBloodCost(g, iid) : 0;
                if (cost > 0) {
                    if (g.card(iid).counters < cost) {
                        g.log(g.name(iid) + " can't burn " + cost + " blood to unlock and stays locked");
                        continue;
                    }
                    g.card(iid).counters -= cost;
                    g.log(g.name(iid) + " burns " + cost + " blood to unlock");
                }
                g.unlock(iid);
            }
            p.unlocks++; // the unlocking is the boundary between unlock cycles
            for (int v : vampires(g, seat)) {
                CardInstance c = g.card(v);
                if (c.titleWaits != null) {
                    c.titleWaits = null; // the others yielded: it has the title now, unless another claims it already
                    if (g.title(v) != null) {
                        g.log(g.name(v) + " acquires the title");
                    }
                }
            }
            return AGAIN;
        }
        if (!contestsDone) {
            Question contest = contest(g, seat);
            if (contest != null) {
                return ask(contest);
            }
            contestsDone = true;
            g.lookAtTops(seat);
            // then the unlock phase's effects: delayed replacements, triggers (Rulebook p. 17). The triggers are
            // effects of the phase, which the turn player orders with the others ("you may choose the order"): kept
            // here as options, so Arika's prey can use a location before burning it (ANK 20200629)
            int before = g.queued.size();
            g.raise("unlock_phase", seat, -1, java.util.Map.of());
            List<Game.Firing> raised = List.copyOf(g.queued.subList(before, g.queued.size()));
            g.queued.subList(before, g.queued.size()).clear();
            // a trigger that opens with a choice nobody can make does nothing (Recalled to the Founder with no 3 of a
            // clan): not offered, so the turn player isn't asked to order an effect that can't change anything
            triggers = raised.stream().filter(f -> !(f.body() instanceof Ir.Choose c
                    && Choices.candidates(g, c.name(), c.type(), c.zone(), c.where(), f.env()).isEmpty())).toList();
            inPlayAtRaise = triggers.stream().map(Game.Firing::card).filter(c -> c >= 0 && Game.inPlay(g.card(c).zone)).toList();
            return AGAIN;
        }
        // a card that has left play since its trigger was raised has no effect left to resolve (Khobar Towers used on
        // Nocturn before it burns, ANK 20170625)
        List<Integer> gone = inPlayAtRaise;
        triggers = triggers.stream().filter(f -> !gone.contains(f.card()) || Game.inPlay(g.card(f.card()).zone)).toList();
        if (finished) {
            if (!triggers.isEmpty()) {
                fire(g, triggers); // what the turn player left for last
                triggers = List.of();
                return AGAIN;
            }
            return end(g);
        }
        List<Question.Option> options = new ArrayList<>();
        if (!edgeDone && g.edge == seat) {
            options.add(Question.Option.of("edge", "gain 1 pool from the Edge"));
            // "if you gain pool from the Edge, you may move it to Heather (instead of putting it in your pool)"
            for (Statics.Effect e : Statics.of(g, "edge_pool_to")) {
                if (g.controller(e.minion()) == seat && g.inPlayNow(e.minion())) {
                    options.add(Question.Option.of("edge:to:" + e.minion(), "gain 1 pool from the Edge, moved to "
                            + g.name(e.minion()) + " as 1 blood"));
                }
            }
        }
        // "during its controller's unlock phase, they may burn 1 pool to unlock that infernal minion" (Rulebook p. 41)
        if (g.player(seat).pool() >= 1) {
            for (int m : g.player(seat).zone(Zone.READY)) {
                // "does not unlock as normal" is redundant with being infernal: the pool still unlocks it (G00005, LSJ 20050114)
                if (infernal(g, m) && g.card(m).locked) {
                    options.add(Question.Option.of("infernal:" + m, "burn 1 pool to unlock " + g.name(m)));
                }
            }
        }
        options.addAll(Abilities.options(g, Abilities.legal(g, seat, Abilities.Window.PHASE)));
        options.addAll(BurnOption.options(g, seat));
        options.addAll(Imbued.unlockOptions(g, seat));
        if (mayWithdraw && !g.player(seat).withdrawing) {
            options.add(Question.Option.of("withdraw", "announce the intent to withdraw from the game"));
        }
        if (options.isEmpty()) {
            if (!triggers.isEmpty()) {
                fire(g, triggers); // nothing to order them against: in the order raised
                triggers = List.of();
                return AGAIN;
            }
            return end(g);
        }
        for (int i = 0; i < triggers.size(); i++) {
            options.add(Question.Option.of("trigger:" + i, "resolve the effect of " + g.name(triggers.get(i).card())));
        }
        options.add(Question.Option.pass("end the unlock phase"));
        return ask(new Question(seat, "unlock", "Unlock phase", options, false));
    }

    /** Runs triggers raised by the phase, in order (pushed in reverse). */
    private static void fire(Game g, List<Game.Firing> fs) {
        for (int i = fs.size() - 1; i >= 0; i--) {
            Game.Firing f = fs.get(i);
            g.push(new EffectTask(f.body(), f.env(), f.seat(), f.card()));
        }
    }

    private static List<Integer> vampires(Game g, int seat) {
        List<Integer> out = new ArrayList<>();
        for (Zone z : List.of(Zone.READY, Zone.TORPOR)) {
            for (int v : g.player(seat).zone(z)) {
                if (g.isVampire(v)) {
                    out.add(v);
                }
            }
        }
        return out;
    }

    /**
     * The next contested title of the seat's vampires: yielded at once when the vampire must (in torpor, or no blood to
     * pay), else a question; null when none is left.
     */
    private Question contest(Game g, int seat) {
        for (int v : vampires(g, seat)) {
            if (contested.contains(v)) {
                continue;
            }
            List<Statics.Effect> all = Statics.all(g);
            Game.Held h = g.held(all, v);
            String key = h == null ? null : g.uniqueKey(h, v);
            if (key == null || g.rivals(all, v, key).isEmpty()) {
                continue;
            }
            contested = append(contested, v);
            CardInstance c = g.card(v);
            int cost = contestCost(g, all, v, key);
            if (c.zone != Zone.READY || c.counters < cost) {
                g.yieldTitle(v); // only ready vampires can contest titles; no blood, no contest (p. 18)
                continue;
            }
            if (!Game.titleFitsSect(h.title(), g.sect(v)) || !g.titleFitsClan(v)) {
                // a title inappropriate for the vampire's clan or sect is yielded at once when contested (RTR 20201130,
                // LSJ 20060904)
                g.log(g.name(v) + "'s title doesn't fit its clan or sect");
                g.yieldTitle(v);
                continue;
            }
            // "any vampire contesting Hardestadt's title must yield during their unlock phase"
            if (g.rivals(all, v, key).stream().anyMatch(r -> Statics.has(g, "title_wins_contest", r))) {
                g.log(g.name(v) + " must yield the title");
                g.yieldTitle(v);
                continue;
            }
            return new Question(seat, "unlock.contest", g.name(v) + "'s title is contested", List.of(
                    Question.Option.of("contest:pay:" + v, g.name(v) + " pays " + cost + " blood to contest the title"),
                    Question.Option.of("contest:yield:" + v, g.name(v) + " yields the title")), false);
        }
        // contested cards (p. 17): left alone by the others' yielding, the card is unlocked and turned face up; else
        // 1 pool to go on contesting it, or it is yielded (burned, with the cards and counters on it)
        for (int card : List.copyOf(g.player(seat).zone(Zone.CONTESTED))) {
            if (contested.contains(card)) {
                continue;
            }
            contested = append(contested, card);
            if (g.contestRivals(card).isEmpty()) {
                g.endContest(card);
                continue;
            }
            List<Question.Option> options = new ArrayList<>();
            int cost = contestCost(g, card);
            int payer = contestPayer(g, card);
            if (g.player(payer).pool() >= cost) {
                options.add(Question.Option.of("contestcard:pay:" + card, (payer == seat ? "pay " : g.seatName(payer) + " pays ")
                        + cost + " pool to go on contesting " + g.name(card)));
            } else if (payer != seat) {
                // another Methuselah who can't afford it (Thanks for the Donation): pays what they have, is ousted, and
                // the card is still yielded (RTR 20010711)
                options.add(Question.Option.of("contestcard:drain:" + card, g.seatName(payer) + " pays the "
                        + g.player(payer).pool() + " pool they have, and yield " + g.name(card)));
            }
            // "if you are contesting a vampire, you can use the blood on that vampire or on Olugbenga as pool to pay for
            // that contest" (Olugbenga)
            if (payer == seat && g.program(card).traits().crypt()) {
                for (Statics.Effect e : Statics.of(g, "contest_in_blood")) {
                    if (e.player() != seat) {
                        continue;
                    }
                    for (int src : new int[]{card, e.minion()}) {
                        if (g.card(src).counters >= cost && (src == card || g.card(src).zone == Zone.READY)
                                && options.stream().noneMatch(o -> o.id().equals("contestcard:blood:" + card + ":" + src))) {
                            options.add(Question.Option.of("contestcard:blood:" + card + ":" + src, "pay " + cost
                                    + " blood from " + (src == card ? "the contested " + g.name(card) : g.name(src))
                                    + " to go on contesting " + g.name(card)));
                        }
                    }
                }
            }
            options.add(Question.Option.of("contestcard:yield:" + card, "yield " + g.name(card) + " (burn it)"));
            return new Question(seat, "unlock.contest_card", g.name(card) + " is contested", options, false);
        }
        return null;
    }

    /**
     * 1 pool, and 1 more for each card of a rival's controller that says so ("any Methuselah contesting a card with you
     * burns 1 extra pool to avoid yielding that card": Democritus, while ready).
     */
    /** The Political Seizure contesting the location, when it is the location's only rival, or -1. */
    static int seizedBy(Game g, int card) {
        List<Integer> rivals = g.contestRivals(card);
        if (rivals.size() == 1 && g.card(rivals.getFirst()).seizes == card) {
            return rivals.getFirst();
        }
        return -1;
    }

    /** Who pays to go on contesting the card: its controller, or another (Thanks for the Donation: your prey). */
    static int contestPayer(Game g, int card) {
        for (Statics.Effect e : Statics.of(g, "contest_paid_by")) {
            if (e.target() == card && e.player() >= 0 && !g.player(e.player()).ousted) {
                return e.player();
            }
        }
        return g.controller(card);
    }

    static int contestCost(Game g, int card) {
        java.util.Set<Integer> rivals = new java.util.HashSet<>();
        for (int r : g.contestRivals(card)) {
            rivals.add(g.controller(r));
        }
        int cost = 1;
        for (Statics.Effect e : Statics.of(g, "contest_cost")) {
            if (rivals.contains(e.player()) && e.player() != g.controller(card)) {
                cost += e.amount();
            }
        }
        return cost;
    }

    private static List<Integer> append(List<Integer> l, int v) {
        List<Integer> out = new ArrayList<>(l);
        out.add(v);
        return List.copyOf(out);
    }

    @Override
    protected void answer(Game g, Question q, Question.Option chosen) {
        if (chosen.id().startsWith("contestcard:")) {
            String[] parts = chosen.id().split(":");
            int card = Integer.parseInt(parts[2]);
            if (parts[1].equals("drain")) {
                int payer = contestPayer(g, card);
                int all = g.player(payer).pool();
                g.payPool(payer, all, "the contest of " + g.name(card));
            }
            if (parts[1].equals("blood")) {
                int src = Integer.parseInt(parts[3]);
                int cost = contestCost(g, card);
                g.card(src).counters -= cost;
                g.log(g.name(src) + " burns " + cost + " blood for the contest of " + g.name(card) + " (Olugbenga)");
            } else if (parts[1].equals("pay")) {
                g.payPool(contestPayer(g, card), contestCost(g, card), "the contest of " + g.name(card));
            } else if (seizedBy(g, card) >= 0) {
                // "If the last copy of that location would be yielded, instead burn this card and take control of the
                // other card, face up" (Political Seizure)
                int seizure = seizedBy(g, card);
                int w = g.controller(seizure);
                g.log(g.seatName(q.seat()) + " yields " + g.name(card) + ": " + g.name(seizure) + " is burned instead, and "
                        + g.seatName(w) + " takes control of " + g.name(card));
                g.burn(seizure);
                CardInstance ci = g.card(card);
                g.player(ci.zoneSeat).zone(Zone.CONTESTED).remove(Integer.valueOf(card));
                g.player(w).zone(Zone.CONTESTED).add(card);
                ci.zoneSeat = w;
                ci.controlReturnsTo = -1;
                g.endContest(card);
            } else {
                g.log(g.seatName(q.seat()) + " yields " + g.name(card));
                g.burn(card);
            }
        } else if (chosen.id().startsWith("contest:")) {
            String[] parts = chosen.id().split(":");
            int v = Integer.parseInt(parts[2]);
            if (parts[1].equals("pay")) {
                List<Statics.Effect> all = Statics.all(g);
                Game.Held h = g.held(all, v);
                int cost = h == null ? 1 : contestCost(g, all, v, g.uniqueKey(h, v));
                g.card(v).counters -= cost;
                g.log(g.name(v) + " pays " + cost + " blood to contest the title");
            } else {
                g.yieldTitle(v);
            }
        } else if (chosen.id().startsWith("trigger:")) {
            int i = Integer.parseInt(chosen.id().substring("trigger:".length()));
            List<Game.Firing> left = new ArrayList<>(triggers);
            Game.Firing f = left.remove(i);
            triggers = List.copyOf(left);
            fire(g, List.of(f));
        } else if (chosen.pass()) {
            finished = true;
        } else if (chosen.id().startsWith("infernal:")) {
            int m = Integer.parseInt(chosen.id().substring("infernal:".length()));
            g.burnPool(q.seat(), 1, "unlocking " + g.name(m));
            g.unlock(m);
            // "put pool you burn to unlock infernal minions you control using the infernal trait on this card" (Ruins of Charizel)
            g.raise("infernal_unlock_paid", -1, m, java.util.Map.of("payer", new Eval.Meth(q.seat())));
        } else if (chosen.id().startsWith(BurnOption.PREFIX)) {
            BurnOption.answer(g, q.seat(), chosen.id());
        } else if (Imbued.answer(g, q.seat(), chosen.id())) {
            // a conviction played, or an imbued leaving the incapacitated region
        } else if (chosen.id().equals("withdraw")) {
            g.startWithdrawal(g.turnPlayer, false);
        } else if (chosen.id().equals("edge")) {
            edgeDone = true;
            g.gainPool(q.seat(), 1, "the Edge");
        } else if (chosen.id().startsWith("edge:to:")) {
            edgeDone = true;
            int m = Integer.parseInt(chosen.id().substring("edge:to:".length()));
            g.log("the pool from the Edge goes to " + g.name(m));
            g.gainBlood(m, 1);
        } else {
            g.push(new AbilityTask(g, q.seat(), Abilities.Use.parse(chosen.id())));
        }
    }

    /** An infernal minion (Rulebook p. 41): the tag on its card. */
    static boolean infernal(Game g, int iid) {
        return g.infernal(iid);
    }

    private boolean others;

    /** The turn player is done: the others may use the phase's effects (OthersInPhase), then the phase ends. */
    private Step end(Game g) {
        if (!others) {
            others = true;
            g.push(new OthersInPhase());
            // "by the end of the unlock phase" (Anarch Revolt, LSJ 20080106): the turn player's mandatory effects are
            // applied before the others get to use theirs (Owain Evans, LSJ 20100723)
            g.raise("unlock_phase_ends", g.turnPlayer, -1, java.util.Map.of());
            return AGAIN;
        }
        return DONE;
    }

    /** 1 blood, more against a rival whose title costs more to contest (Wilhelm Waldburg: "+1 blood for the other vampires"). */
    private static int contestCost(Game g, List<Statics.Effect> all, int v, String key) {
        int cost = 1 + Statics.minionTotal(g, "own_title_contest_cost", v); // Vasily
        if (key != null) {
            for (int r : g.rivals(all, v, key)) {
                cost += Statics.minionTotal(g, "title_contest_cost", r);
            }
        }
        return cost;
    }
}
