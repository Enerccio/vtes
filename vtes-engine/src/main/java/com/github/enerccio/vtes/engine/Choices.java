package com.github.enerccio.vtes.engine;

import com.github.enerccio.vtes.cards.Clans;
import com.github.enerccio.vtes.dsl.catalog.Type;
import com.github.enerccio.vtes.dsl.ir.Ir;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * What a {@code target}, {@code choose} or {@code for each} can pick from. A card target without a zone must be in
 * play, that is controlled: the ready and torpor regions and cards in play (Rulebook p. 8: "Vampires in the torpor
 * region are eligible targets by default, but vampires in the uncontrolled region and contested cards are not").
 */
final class Choices {

    /** A zone named in a script: {@code uncontrolled(you)}, {@code torpor()} (seat -1: every player's), {@code library(you)}. */
    record ZoneRef(int seat, Zone zone) {
    }

    /** Numbers a script can choose ({@code target n: int}). */
    static final int MAX_INT = 30;

    private Choices() {
    }

    static List<Object> candidates(Game g, String name, Type type, Ir.Expr zone, Ir.Expr where, Map<String, Object> env) {
        List<Object> all = new ArrayList<>();
        switch (type) {
            case METHUSELAH -> g.alive().forEach(s -> all.add(new Eval.Meth(s)));
            case CLAN -> Clans.ALL.forEach(all::add);
            case INT -> {
                for (int i = 0; i <= MAX_INT; i++) {
                    all.add(i);
                }
            }
            case CARD, MINION, VAMPIRE -> {
                List<Integer> domain = cards(g, zone, env);
                // a condition naming the uncontrolled region widens the default domain to it ("add 1 blood to a vampire
                // in your uncontrolled region", chosen as the card is played: Break the Bonds [pre], Feast of the
                // Soul's Secrets [DOM], Brutal Influence)
                if (zone == null && where != null && where.toString().contains("in_uncontrolled")) {
                    domain = new ArrayList<>(domain);
                    for (PlayerState p : g.players) {
                        domain.addAll(p.zone(Zone.UNCONTROLLED));
                    }
                }
                for (int iid : domain) {
                    // a card attempting to block as a vampire (Unleash Hell's Fury) is a minion for the cards that
                    // affect its attempt (KRCG News Radio's intercept, ANK 20211112-2)
                    boolean blocking = g.action != null && g.action.blocker == iid && g.blocksAsVampire(iid) >= 0;
                    if (type == Type.VAMPIRE && !g.isVampire(iid) && !blocking || type == Type.MINION && !g.isMinion(iid) && !blocking) {
                        continue;
                    }
                    all.add(new Eval.CardRef(iid));
                }
            }
            default -> throw new Unsupported("choosing a " + type);
        }
        g.work(all.size());
        if (where == null) {
            return all;
        }
        List<Object> out = new ArrayList<>();
        Map<String, Object> e = new HashMap<>(env);
        for (Object o : all) {
            e.put(name, o);
            try {
                if (Eval.bool(g, where, e)) {
                    out.add(o);
                }
            } catch (Unbound u) {
                // the condition names something this candidate lacks ("e.bearer == opponent" for a card on no
                // minion): not a match
            }
        }
        return out;
    }

    /** The cards of a zone value: a {@link ZoneRef} (in the zone's order, top first) or {@link Eval.Cards}. */
    static List<Integer> zoneCards(Game g, Object zone) {
        if (zone instanceof Eval.Cards c) {
            return c.iids();
        }
        ZoneRef z = (ZoneRef) zone;
        List<Integer> out = new ArrayList<>();
        for (PlayerState p : g.players) {
            if (z.seat() < 0 || z.seat() == p.seat) {
                out.addAll(p.zone(z.zone()));
            }
        }
        g.work(out.size() / 8);
        return out;
    }

    private static List<Integer> cards(Game g, Ir.Expr zone, Map<String, Object> env) {
        if (zone != null) {
            return zoneCards(g, Eval.expr(g, zone, env));
        }
        List<Integer> out = new ArrayList<>();
        for (PlayerState p : g.players) {
            for (Zone z : List.of(Zone.READY, Zone.TORPOR, Zone.INCAPACITATED, Zone.IN_PLAY)) {
                for (int iid : p.zone(z)) {
                    out.add(iid);
                    out.addAll(g.card(iid).attached);
                }
            }
        }
        return out;
    }

    static String label(Game g, Object o) {
        return switch (o) {
            case Eval.Meth m -> g.seatName(m.seat());
            case Eval.CardRef c -> g.name(c.iid());
            default -> String.valueOf(o);
        };
    }

    /**
     * The label as the choosing Methuselah sees it: a card hidden from them in another Methuselah's uncontrolled region
     * or crypt is named by its position there, so the choice reveals nothing (Brainwash, LSJ 20040728).
     */
    static String label(Game g, Object o, int viewer) {
        if (o instanceof Eval.CardRef c && c.iid() >= 0) {
            CardInstance ci = g.card(c.iid());
            int area = g.areaSeat(ci);
            if ((ci.zone == Zone.UNCONTROLLED || ci.zone == Zone.CRYPT) && area != viewer && !g.knows(viewer, c.iid())) {
                List<Integer> z = g.player(area).zone(ci.zone);
                return "card " + (z.indexOf(c.iid()) + 1) + " of " + g.seatName(area) + "'s "
                        + (ci.zone == Zone.CRYPT ? "crypt" : "uncontrolled region");
            }
        }
        return label(g, o);
    }

    static String id(Object o) {
        return switch (o) {
            case Eval.Meth m -> "methuselah:" + m.seat();
            case Eval.CardRef c -> "card:" + c.iid();
            case Integer i -> "int:" + i;
            default -> "value:" + o;
        };
    }

    static Object parse(String id) {
        String kind = id.substring(0, id.indexOf(':'));
        String v = id.substring(id.indexOf(':') + 1);
        return switch (kind) {
            case "methuselah" -> new Eval.Meth(Integer.parseInt(v));
            case "card" -> new Eval.CardRef(Integer.parseInt(v));
            case "int" -> Integer.parseInt(v);
            default -> v;
        };
    }

    /** Whether the targets can all be chosen together (a later target's {@code where} may name an earlier one). */
    static boolean targetsExist(Game g, List<Ir.Target> targets, int index, Map<String, Object> env) {
        return targetsExist(g, targets, index, env, -1);
    }

    /**
     * The candidates for a target of an action by {@code seat}: minions that can't be the target of that Methuselah's
     * actions are left out (Secure Haven). {@code seat} -1: not an action's target.
     */
    static List<Object> targetCandidates(Game g, Ir.Target t, Map<String, Object> env, int seat) {
        List<Object> out = new ArrayList<>(candidates(g, t.name(), t.type(), t.zone(), t.where(), env));
        // "immune to frenzy cards" (Sire's Index Finger): a card with the tag can't choose the minion
        if (env.get("self") instanceof Eval.CardRef sc && sc.iid() >= 0 && !g.isMinion(sc.iid())) {
            List<String> tags = g.program(sc.iid()).tags();
            for (Statics.Effect e : Statics.of(g, "immune_to_tag")) {
                if (tags.contains(String.valueOf(e.value()))) {
                    out.removeIf(o -> o instanceof Eval.CardRef c && c.iid() == e.minion());
                }
            }
        }
        // "cards named Ecstasy ... cannot target Johann" (Johann Matheson)
        if (env.get("self") instanceof Eval.CardRef sn && sn.iid() >= 0 && !g.isMinion(sn.iid())) {
            String name = g.name(sn.iid());
            // "cards which require a non-Laibon title cannot be played on this Laibon" (Hiding in the Open)
            for (Statics.Effect e : Statics.of(g, "no_cards_requiring_title")) {
                if (CardPlays.requiresTitleOutside(g, g.program(sn.iid()), java.util.Collections.singletonList(e.cardName()))) {
                    out.removeIf(o -> o instanceof Eval.CardRef c && c.iid() == e.minion());
                }
            }
            for (Statics.Effect e : Statics.of(g, "immune_to_named")) {
                if (name.equals(e.cardName())) {
                    out.removeIf(o -> o instanceof Eval.CardRef c && c.iid() == e.minion());
                }
            }
        }
        if (seat >= 0) {
            int actor = env.get("this") instanceof Eval.CardRef a ? a.iid() : -1;
            int played = env.get("self") instanceof Eval.CardRef p && p.iid() >= 0 && !g.isMinion(p.iid()) ? p.iid() : -1;
            out.removeIf(o -> o instanceof Eval.CardRef c && g.isMinion(c.iid()) && Statics.untargetable(g, c.iid(), seat, actor, played));
        }
        // a bleed redirected by a card: not to a Methuselah the acting minion cannot bleed (Minor Boon, PIB 20130711)
        if (g.action != null && g.action.kind.equals("bleed") && env.get("self") instanceof Eval.CardRef self
                && g.find(self.iid()).map(Choices::retargets).orElse(false)) {
            int acting = g.action.acting;
            out.removeIf(o -> o instanceof Eval.Meth m && Statics.cannotBleed(g, acting, m.seat()));
        }
        return out;
    }

    private static boolean retargets(Ir.CardProgram program) {
        return program.modes().stream().anyMatch(m -> m.play() != null && Prims.contains(m.play().effect(), "change_target"));
    }

    static boolean targetsExist(Game g, List<Ir.Target> targets, int index, Map<String, Object> env, int seat) {
        if (index == targets.size()) {
            return true;
        }
        Ir.Target t = targets.get(index);
        for (Object o : targetCandidates(g, t, env, seat)) {
            Map<String, Object> e = new HashMap<>(env);
            e.put(t.name(), o);
            if (targetsExist(g, targets, index + 1, e, seat)) {
                return true;
            }
        }
        return false;
    }
}
