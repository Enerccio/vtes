package com.github.enerccio.vtes.bots;

import com.github.enerccio.vtes.cards.CardType;
import com.github.enerccio.vtes.dsl.ir.Ir;

import java.util.EnumSet;
import java.util.List;
import java.util.Set;

/**
 * What a library card does for its deck, read from the primitives its script calls and never from its text. A card has every role one of
 * its modes has.
 */
public enum CardRoles {
    POOL("Gains pool"),
    /** A bleed action, or more bleed. */
    BLEED("Bleeds"),
    STEALTH("Stealth"),
    VOTES("Votes, titles"),
    INTERCEPT("Intercept"),
    /** A wake, or a reaction that unlocks the minion that plays it. */
    WAKE("Wakes to block"),
    BOUNCE("Redirects bleeds"),
    LESS_BLEED("Reduces bleeds"),
    CANCEL("Cancels cards"),
    RUSH("Starts combat"),
    PREVENT("Prevents damage"),
    END_COMBAT("Ends combat"),
    UNLOCK("Unlocks to act"),
    BLOOD("Gives blood"),
    /** Blood on the uncontrolled region, transfers, crypt cards drawn. */
    CRYPT("Speeds vampires up"),
    DRAW("Draws, fetches"),
    PERMANENT("Stays in play");

    private final String text;

    CardRoles(String text) {
        this.text = text;
    }

    /** In words, for a page or a model. */
    public String text() {
        return text;
    }

    private static final Set<String> OWN = Set.of("this", "self", "bearer");

    public static Set<CardRoles> of(Ir.CardProgram p) {
        Set<CardRoles> out = EnumSet.noneOf(CardRoles.class);
        List<CardType> types = p.traits().types();
        boolean reaction = types.contains(CardType.REACTION);
        if (types.contains(CardType.EQUIPMENT) || types.contains(CardType.ALLY) || types.contains(CardType.RETAINER) || types.contains(CardType.EVENT)) {
            out.add(PERMANENT);
        }
        for (Ir.ModeProgram m : p.modes()) {
            if (m.play() != null && m.play().act() != null && "bleed".equals(m.play().act().kind())) {
                out.add(BLEED);
            }
            if (m.tags().contains("wake")) {
                out.add(WAKE);
            }
        }
        if (p.tags().contains("wake")) {
            out.add(WAKE);
        }
        CardSense.invokes(p, i -> {
            Ir.Expr first = i.args().isEmpty() ? null : i.args().getFirst();
            int sign = i.args().size() < 2 ? 1 : sign(i.args().get(1));
            switch (i.primitive().name()) {
                case "gain_pool" -> add(out, POOL, you(first) && sign > 0);
                case "blood_to_pool" -> add(out, POOL, i.args().size() < 3 || i.args().get(2) == null || you(i.args().get(2)));
                case "bleed" -> {
                    add(out, BLEED, sign > 0 && !reaction);
                    add(out, LESS_BLEED, sign < 0 && (reaction || acting(first)));
                }
                case "bleed_fails", "bleed_burn_cap" -> add(out, LESS_BLEED, true);
                case "conditional_bleed", "bleed_bonus_vs" -> add(out, BLEED, true);
                case "stealth" -> // with no minion named, an action card means its own action
                        add(out, STEALTH, sign > 0 && !reaction && (first != null || types.contains(CardType.ACTION_MODIFIER)));
                case "next_action_stealth", "next_actions_stealth", "actions_stealth", "directed_stealth" -> add(out, STEALTH, true);
                case "intercept", "clan_intercept", "sect_intercept" -> add(out, INTERCEPT, sign > 0);
                case "votes", "standing_votes", "loyal_votes" -> add(out, VOTES, sign > 0);
                case "gain_votes" -> add(out, VOTES, you(first));
                case "title", "make_liaison" -> add(out, VOTES, true);
                case "wake" -> add(out, WAKE, true);
                case "unlock" -> add(out, reaction ? WAKE : UNLOCK, !reaction || own(first));
                case "change_target" -> add(out, BOUNCE, reaction);
                case "cancel" -> add(out, CANCEL, true);
                case "enter_combat" -> add(out, RUSH, true);
                case "prevent" -> add(out, PREVENT, true);
                case "end_combat" -> add(out, END_COMBAT, true);
                case "gain_blood" -> add(out, BLOOD, sign > 0 && !named(first, "opponent"));
                case "steal_blood" -> add(out, BLOOD, true);
                case "add_blood", "draw_crypt" -> add(out, CRYPT, true);
                case "transfers" -> add(out, CRYPT, sign > 0 && you(first));
                case "draw" -> add(out, DRAW, you(first));
                case "move_to_hand" -> add(out, DRAW, true);
                case "put_in_play", "put_on" -> add(out, PERMANENT, own(first) || named(first, "card"));
                default -> {
                }
            }
        });
        return out;
    }

    private static void add(Set<CardRoles> out, CardRoles role, boolean yes) {
        if (yes) {
            out.add(role);
        }
    }

    private static boolean named(Ir.Expr e, String name) {
        return e instanceof Ir.Var v && v.name().equals(name);
    }

    /** {@code action.acting}. */
    private static boolean acting(Ir.Expr e) {
        return e instanceof Ir.Prop p && p.property().name().equals("acting") && named(p.target(), "action");
    }

    private static boolean own(Ir.Expr e) {
        return e instanceof Ir.Var v && OWN.contains(v.name());
    }

    /** The player of the card: "you", or the controller of the card, its bearer or its minion. */
    private static boolean you(Ir.Expr e) {
        return named(e, "you") || e instanceof Ir.Prop p && p.property().name().equals("controller") && own(p.target());
    }

    private static int sign(Ir.Expr e) {
        return e instanceof Ir.Const c && c.value() instanceof Integer n ? Integer.signum(n) : e instanceof Ir.Unary u && u.op().equals("-") ? -1 : 1;
    }
}
