package com.github.enerccio.vtes.engine;

import com.github.enerccio.vtes.cards.CardType;

import java.util.ArrayList;
import java.util.List;

/**
 * The torpor actions and diablerie (Rulebook pp. 22-23, 34-35): leave torpor (2 blood, +1 stealth; blocked, no combat
 * but the blocking vampire may diablerise), rescue (2 blood split between the two vampires as the acting Methuselah
 * chooses) and diablerise (a vampire in torpor; directed when it is another Methuselah's, with no stealth then). The
 * diablerie itself: the victim's blood moves to the diablerist (excess drains), the diablerist may take its equipment,
 * the victim is burned with what is on it, then a blood hunt referendum (p. 35).
 */
final class Torpor {

    private Torpor() {
    }

    /** Ways the rescue cost of 2 blood can be split: blood paid by the acting vampire (the rest by the rescued one). */
    static List<Integer> rescueSplits(Game g, int acting, int rescued) {
        List<Integer> out = new ArrayList<>();
        int cost = rescueCost(g, acting, rescued);
        for (int k = 0; k <= cost; k++) {
            if (g.card(acting).counters >= k && g.card(rescued).counters >= cost - k) {
                out.add(k);
            }
        }
        return out;
    }

    /**
     * 2 blood (p. 23), more under Torpid Blood ("+1 to rescue a vampire older than the rescuer": older_only), less for
     * one rescuer (Frondator: "costs Frondator 1 fewer blood") or more for one rescued vampire (Mitchell, The Headhunter),
     * never below 0.
     */
    static int rescueCost(Game g, int acting, int rescued) {
        int cost = 2;
        for (Statics.Effect e : Statics.of(g, "rescue_cost")) {
            if (e.minion() >= 0 && e.minion() != acting) {
                continue;
            }
            if (e.target() >= 0 && e.target() != rescued) {
                continue; // "rescuing Mitchell from torpor costs +1 blood"
            }
            if ("non_tremere".equals(e.by())) {
                if (!g.clans(rescued).contains("Tremere")) {
                    cost += e.amount(); // "rescuing a non-Tremere vampire from torpor costs this Salubri -2 blood"
                }
            } else if (e.by() == null || g.capacity(rescued) > g.capacity(acting)) {
                cost += e.amount();
            }
        }
        return Math.max(0, cost);
    }

    /** Extra blood the minion's actions cost (Torpid Blood: +1 for a vampire in torpor). */
    static int actionCost(Game g, int minion) {
        int cost = 0;
        for (Statics.Effect e : Statics.of(g, "action_cost")) {
            if (e.minion() == minion && e.except() == null) {
                cost += e.amount();
            }
        }
        return cost;
    }

    /**
     * Blood the minion burns as it announces an action of that kind against that Methuselah ("burns 1 additional blood when
     * attempting an action": Seeds of Corruption; "must burn 1 additional blood to announce a bleed action against you":
     * Tainted Vitae). kind null and target -1: any action.
     */
    static int announceCost(Game g, int minion, String kind, int target) {
        return announceCost(g, minion, kind, target, false);
    }

    /** combat: the action is one to enter combat ("except hunts and actions to enter combat": Enrage [PRE]). */
    static int announceCost(Game g, int minion, String kind, int target, boolean combat) {
        int cost = 0;
        for (Statics.Effect e : Statics.of(g, "announce_cost")) {
            if (e.minion() == minion && "not_hunt_or_combat".equals(e.by())) {
                if (kind != null && !kind.equals("hunt") && !combat && (e.player() < 0 || e.player() == target)) {
                    cost += e.amount();
                }
                continue;
            }
            if (e.minion() == minion && (e.except() == null || kind != null && kind.equals(e.except()))
                    && (e.player() < 0 || e.player() == target)) {
                cost += e.amount();
            }
        }
        return cost;
    }

    /** Extra blood the minion's actions of the kind cost (Marciana Giovanni: "bleed actions cost Marciana 1 additional blood"). */
    static int kindCost(Game g, int minion, String kind) {
        int cost = 0;
        for (Statics.Effect e : Statics.of(g, "action_cost")) {
            if (e.minion() == minion && kind.equals(e.except())) {
                cost += e.amount();
            }
        }
        return cost;
    }

    /**
     * After a diablerie, before its blood hunt: each Methuselah from the turn player clockwise may play an out-of-turn
     * master card answering it (Subdued by the Blood: "before the blood hunt referendum, if any. Usable on your own turn").
     */
    static final class DiablerizedMasters extends Task {
        private int next;

        @Override
        protected Step step(Game g) {
            while (g.burnedBy != null && next < g.players.size()) {
                int s = g.around(g.turnPlayer, next++);
                if (!g.player(s).ousted() && SoloWindow.any(g, s, CardPlays.Window.DIABLERIZED)) {
                    g.push(new SoloWindow(s, CardPlays.Window.DIABLERIZED));
                    return AGAIN;
                }
            }
            return DONE;
        }
    }

    /** Pays the rescue cost (Rulebook p. 23), asking how to split it when there is a choice, then moves the vampire. */
    static final class Rescue extends Task {

        private final int acting;
        private final int rescued;
        private boolean paid;

        Rescue(int acting, int rescued) {
            this.acting = acting;
            this.rescued = rescued;
        }

        @Override
        protected Step step(Game g) {
            if (paid) {
                // moved to the ready region, neither locked nor unlocked by it; no longer wounded (p. 23)
                g.move(rescued, Zone.READY, g.card(rescued).zoneSeat);
                g.log(g.name(rescued) + " is rescued from torpor");
                Bargains.rescued(g, g.controller(acting), rescued);
                return DONE;
            }
            List<Integer> splits = rescueSplits(g, acting, rescued);
            if (splits.size() <= 1) {
                pay(g, splits.isEmpty() ? Math.min(rescueCost(g, acting, rescued), g.card(acting).counters) : splits.getFirst());
                return AGAIN;
            }
            List<Question.Option> options = new ArrayList<>();
            for (int k : splits) {
                options.add(Question.Option.of("rescue:" + k, g.name(acting) + " pays " + k + ", " + g.name(rescued)
                        + " pays " + (rescueCost(g, acting, rescued) - k)));
            }
            return ask(new Question(g.controller(acting), "rescue.cost", "Rescue: who pays the blood", options, false));
        }

        @Override
        protected void answer(Game g, Question q, Question.Option chosen) {
            pay(g, Integer.parseInt(chosen.id().substring("rescue:".length())));
        }

        private void pay(Game g, int fromActing) {
            CardInstance a = g.card(acting);
            CardInstance r = g.card(rescued);
            int x = Math.min(fromActing, a.counters);
            a.counters -= x;
            r.counters -= Math.min(rescueCost(g, acting, rescued) - x, r.counters);
            paid = true;
        }
    }

    /** The blocker of a leave torpor action may diablerise the acting vampire instead of combat (Rulebook p. 23). */
    static final class OfferDiablerie extends Task {

        private final int blocker;
        private final int victim;
        private boolean answered;

        OfferDiablerie(int blocker, int victim) {
            this.blocker = blocker;
            this.victim = victim;
        }

        @Override
        protected Step step(Game g) {
            if (answered) {
                return DONE;
            }
            List<Question.Option> options = List.of(
                    Question.Option.of("diablerie:" + blocker, g.name(blocker) + " diablerises " + g.name(victim)),
                    Question.Option.pass("no diablerie: the action fails"));
            return ask(new Question(g.controller(blocker), "torpor.diablerie", "Leave torpor blocked", options, false));
        }

        @Override
        protected void answer(Game g, Question q, Question.Option chosen) {
            answered = true;
            if (chosen.pass()) {
                g.log(g.name(victim) + " stays in torpor");
            } else {
                g.push(new Diablerie(blocker, victim));
            }
        }
    }

    /**
     * Diablerie (Rulebook p. 34), one unit nothing can interrupt: blood, then the equipment the diablerist chooses to
     * take, then the burn; then the blood hunt (p. 35). Steps 4 and 5 (a Discipline for diablerising an older vampire, Red
     * List trophies) are advanced rules no Milestone 1 card reaches: no master Discipline cards and no Red List.
     */
    static final class Diablerie extends Task {

        private final int diablerist;
        private final int victim;
        private boolean bloodMoved;
        /** The diablerist's blood_would_gain window was opened. */
        private boolean gainAsked;
        /** The window as the diablerie begins (Ritual of the Bitter Rose, ENGINE-CONV-031) has been opened. */
        private boolean opened;
        /** Equipment already asked about. */
        private List<Integer> asked = List.of();
        private boolean done;
        /** The window after the burn, before the blood hunt (Soul Stealing), has been opened. */
        private boolean burnedOpened;
        /** The would_burn window for the victim (Reform Body) has been opened. */
        private boolean burnAsked;
        private boolean burnAskedDiablerist;

        Diablerie(int diablerist, int victim) {
            this.diablerist = diablerist;
            this.victim = victim;
        }

        @Override
        protected Step step(Game g) {
            if (done) {
                g.burnedBy = null;
                return DONE;
            }
            if (!opened) {
                // as the diablerie begins, before the blood is taken, the diablerist's controller may play cards
                // (Ritual of the Bitter Rose: the victim's blood is still on it, ENGINE-CONV-031)
                opened = true;
                if (g.card(diablerist).zone == Zone.READY) {
                    g.diablerieDone = new int[]{diablerist, victim};
                    g.push(new SoloWindow(g.controller(diablerist), CardPlays.Window.DIABLERIE_BEGINS));
                    return AGAIN;
                }
            }
            g.diablerieDone = null;
            if (!burnAsked) {
                // the victim would be burned: its controller may save it (Reform Body), and then the diablerie is
                // unsuccessful, nothing is taken and no blood hunt is called (LSJ 19970224)
                burnAsked = true;
                g.wouldBurn = victim;
                g.wouldBurnBy = diablerist;
                g.burnAverted = false;
                // a victim in torpor, or a ready one diablerised in combat instead of going to torpor (Amaranth)
                Zone vz = g.card(victim).zone;
                if ((vz == Zone.TORPOR || vz == Zone.READY) && SoloWindow.any(g, g.controller(victim), CardPlays.Window.WOULD_BURN)) {
                    g.push(new SoloWindow(g.controller(victim), CardPlays.Window.WOULD_BURN));
                    return AGAIN;
                }
            }
            if (!burnAskedDiablerist) {
                // then the diablerist's Methuselah, if it is still to burn (Charigger, The Axe: "if a minion controlled by
                // your prey would be burned", LSJ 20071003-2)
                burnAskedDiablerist = true;
                Zone vz = g.card(victim).zone;
                int d = g.controller(diablerist);
                if (g.wouldBurn == victim && !g.burnAverted && (vz == Zone.TORPOR || vz == Zone.READY)
                        && d != g.controller(victim) && SoloWindow.any(g, d, CardPlays.Window.WOULD_BURN)) {
                    g.push(new SoloWindow(d, CardPlays.Window.WOULD_BURN));
                    return AGAIN;
                }
            }
            if (g.wouldBurn == victim) {
                g.wouldBurn = -1;
                g.wouldBurnBy = -1;
                if (g.burnAverted) {
                    g.burnAverted = false;
                    g.log(g.name(victim) + " is saved from the diablerie: it is unsuccessful");
                    if (g.card(victim).zone == Zone.READY) {
                        if (g.combat != null && !g.combat.ended && g.combat.side(victim) >= 0) {
                            // it goes to torpor again, so another Amaranth may be played (Byzar, ANK 20210424)
                            g.combat.torporAgain = victim;
                        } else {
                            g.sendToTorpor(victim); // it was going to torpor (Amaranth; Ashes to Ashes [for], LSJ 19970224)
                        }
                    }
                    done = true;
                    return AGAIN;
                }
            }
            if (!bloodMoved && !gainAsked) {
                // the diablerist would gain the victim's blood: its replacements first (Final Loosening [aus])
                gainAsked = true;
                if (GainWindow.applies(g, diablerist, g.card(victim).counters)) {
                    g.push(new GainWindow(diablerist, g.card(victim).counters, false));
                    return AGAIN;
                }
            }
            if (!bloodMoved) {
                bloodMoved = true;
                CardInstance v = g.card(victim);
                int blood = v.counters;
                v.counters = 0;
                g.log(g.name(diablerist) + " diablerises " + g.name(victim) + " and takes " + blood + " blood");
                // the replaced part goes to the bank (Final Loosening [aus]); excess over capacity drains (p. 34)
                g.gainBlood(diablerist, Math.max(0, blood - g.takeGainCut(diablerist)));
            }
            for (int e : g.card(victim).attached) {
                if (asked.contains(e) || !CardRegistry.is(g.program(e), CardType.EQUIPMENT)
                        || Statics.of(g, "diablerist_cannot_take").stream().anyMatch(x -> x.target() == e)) {
                    continue; // "the diablerizing vampire cannot take the Soul Gem"
                }
                return ask(new Question(g.controller(diablerist), "diablerie.equipment", "Diablerie: take equipment",
                        List.of(Question.Option.of("take:" + e, g.name(diablerist) + " takes " + g.name(e)),
                                Question.Option.pass("leave " + g.name(e))), false));
            }
            List<String> victimClans = g.clans(victim);
            g.burn(victim);
            done = true;
            CardInstance d = g.card(diablerist);
            List<String> dc = new java.util.ArrayList<>(d.diablerizedClans);
            for (String cl : victimClans) {
                dc.add(g.turnNumber + "|" + cl);
            }
            d.diablerizedClans = List.copyOf(dc);
            d.diablerieTurn = g.turnNumber;
            d.diablerieSinceGehenna = true;
            g.raise("diablerie", -1, diablerist, java.util.Map.of("diablerist", new Eval.CardRef(diablerist),
                    "victim", new Eval.CardRef(victim)));
            // then the blood hunt (Rulebook p. 35), decided once the trophies are placed: a Trophy: Diablerie taken for
            // this victim protects the diablerist in it (LSJ 20050222)
            g.push(new BloodHuntCall(diablerist, victim));
            // trophies for a Red List victim, before the blood hunt (Rulebook p. 41)
            if (g.card(victim).burnedRedList && g.card(diablerist).zone == Zone.READY) {
                g.push(new TrophyTask(diablerist));
            }
            // before it, the diablerist's cards for having burned the victim (Soul Stealing [nec], RTR 19991206)
            if (g.card(diablerist).zone == Zone.READY) {
                g.burnedBy = new int[]{diablerist, victim};
                // out-of-turn master cards answering the diablerie, before the blood hunt (Subdued by the Blood)
                g.push(new DiablerizedMasters());
                g.push(new SoloWindow(g.controller(diablerist), CardPlays.Window.VAMPIRE_BURNED));
            }
            return AGAIN;
        }

        @Override
        protected void answer(Game g, Question q, Question.Option chosen) {
            int e = Integer.parseInt(q.options().getFirst().id().substring("take:".length()));
            List<Integer> a = new ArrayList<>(asked);
            a.add(e);
            asked = List.copyOf(a);
            if (!chosen.pass()) {
                g.putOn(e, diablerist);
            }
        }
    }

    /**
     * "No blood hunt is called when the vampire commits diablerie" (Fueled by Heart's Blood: on an older diablerist,
     * younger_victim_only, read with the victim's capacity as it was when burned).
     */
    static boolean noBloodHunt(Game g, int diablerist, int victim) {
        for (Statics.Effect e : Statics.of(g, "no_blood_hunt")) {
            if (e.minion() == diablerist && (e.by() == null || victim >= 0 && g.capacity(victim) < g.capacity(diablerist))) {
                return true;
            }
        }
        return false;
    }

    /** Calls the blood hunt for a diablerie unless an effect says none may be called (Trophy: Diablerie). */
    static final class BloodHuntCall extends Task {
        private final int diablerist;
        private final int victim;

        BloodHuntCall(int diablerist, int victim) {
            this.diablerist = diablerist;
            this.victim = victim;
        }

        private boolean called;

        @Override
        protected Step step(Game g) {
            if (called) {
                return DONE;
            }
            called = true;
            if (noBloodHunt(g, diablerist, victim)) {
                g.log("no blood hunt is called");
                return DONE;
            }
            g.push(ReferendumTask.bloodHunt(diablerist));
            return AGAIN;
        }
    }
}
