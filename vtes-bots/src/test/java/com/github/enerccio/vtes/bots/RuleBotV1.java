package com.github.enerccio.vtes.bots;

import com.github.enerccio.vtes.cards.CardType;
import com.github.enerccio.vtes.dsl.ir.Ir;
import com.github.enerccio.vtes.engine.Agent;
import com.github.enerccio.vtes.engine.CardInstance;
import com.github.enerccio.vtes.engine.PlayerView;
import com.github.enerccio.vtes.engine.Question;
import com.github.enerccio.vtes.engine.Zone;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

/**
 * A frozen copy of the first {@link RuleBot} (2026-11-26), the baseline the tournaments measure later versions
 * against. Never change it.
 * <p>
 * The first scripted bot (docs/design.md, Bots, layer 1 without its search yet): it scores each legal option with
 * fixed rules of thumb and picks the best, ties broken by its own seeded random, so a game between such bots is
 * deterministic. It sees only its player's view.
 * <p>
 * The rules, in short: leave and rescue torpor first, hunt when low, then bleed and play action cards; block bleeds and
 * political actions aimed at it; play every modifier and reaction the engine offers (stealth and intercept are offered
 * only when needed); vote for its own referendums and against the others', and for a blood hunt unless the
 * diablerist is its own; influence the vampire nearest to its capacity while pool lasts; put events in play in the
 * discard phase; never press or maneuver. It knows a few cards by name (whose targets are hostile) and reads "burn" in
 * a card's text as an allocation that hurts.
 */
public final class RuleBotV1 implements Agent {

    /** Cards whose target the bot gives to an opponent's minion: the effect hurts its target. */
    private static final Set<String> HOSTILE = Set.of("Pentex(TM) Subversion", "Scalpel Tongue", "Rötschreck");
    /** Pool the bot keeps out of reach of master cards and transfers. */
    private static final int RESERVE = 5;

    private final Random random;
    /** Abilities used this turn, so a repeatable one can't loop: option id → count. */
    private final Map<String, Integer> uses = new HashMap<>();
    private int usesTurn = -1;
    /**
     * Block attempts made this turn, "acting minion:blocker". A minion may attempt to block as often as its Methuselah
     * wishes (Rulebook p. 25), so declining is the agent's part: the bot attempts once per minion and action, since
     * nothing it does would make a failed attempt succeed the next time.
     */
    private final java.util.Set<String> attempts = new java.util.HashSet<>();

    public RuleBotV1(long seed) {
        this.random = new Random(seed);
    }

    @Override
    public String choose(PlayerView v, Question q) {
        observe(v);
        Question.Option best = null;
        double bestScore = Double.NEGATIVE_INFINITY;
        for (Question.Option o : q.options()) {
            double s = (excluded(v, q, o) ? -1 : score(v, q, o)) + random.nextDouble() * 0.01;
            if (s > bestScore) {
                best = o;
                bestScore = s;
            }
        }
        record(v, q, best);
        return best.id();
    }

    /** Starts a new turn's memory when the turn changes. */
    void observe(PlayerView v) {
        if (v.turnNumber() != usesTurn) {
            uses.clear();
            attempts.clear();
            usesTurn = v.turnNumber();
        }
    }

    /** An option the bot won't take again: a block it already attempted this action, an ability used twice this turn. */
    boolean excluded(PlayerView v, Question q, Question.Option o) {
        if (o.id().startsWith("use:") && uses.getOrDefault(o.id(), 0) >= 2) {
            return true;
        }
        return q.kind().equals("action.block") && !o.pass() && v.action() != null
                && attempts.contains(v.action().acting() + ":" + o.id());
    }

    /** Remembers the choice, whoever made it (the search bot records its own choices here too). */
    void record(PlayerView v, Question q, Question.Option chosen) {
        if (chosen.id().startsWith("use:")) {
            uses.merge(chosen.id(), 1, Integer::sum);
        }
        if (q.kind().equals("action.block") && !chosen.pass() && v.action() != null) {
            attempts.add(v.action().acting() + ":" + chosen.id());
        }
    }

    private double score(PlayerView v, Question q, Question.Option o) {
        return switch (q.kind()) {
            case "minion.action" -> minionAction(v, o);
            case "master" -> master(v, o);
            case "influence" -> influence(v, o);
            case "unlock" -> o.pass() ? 0 : o.id().startsWith("trigger:") ? 30 : 40; // its own effects first
            case "unlock.contest" -> o.id().startsWith("contest:pay") ? 10 : 0; // keep a title while blood lasts
            case "discard" -> discard(o);
            case "action.block" -> block(v, o);
            case "action.after" -> o.pass() ? 0 : o.id().startsWith("after:") ? 5 : 20; // cards before the damage
            case "action.announced", "action.modifiers", "action.reactions", "action.blocked",
                 "block.stealth", "block.intercept", "combat.prevent" -> o.pass() ? 0 : 20;
            case "referendum.polling" -> polling(v, q, o);
            case "effect.allocate" -> allocate(v, q, o);
            case "effect.choose", "play.target", "ability.target", "action.target" -> target(v, q, o);
            case "effect.may", "torpor.diablerie", "diablerie.equipment" -> o.pass() ? 0 : 10;
            case "effect.either" -> -q.options().indexOf(o);
            case "combat.strike" -> strike(v, q, o);
            case "combat.maneuver", "combat.press" -> o.pass() ? 0 : -1;
            case "rescue.cost" -> rescueCost(v, q, o);
            default -> o.pass() ? 1 : 0; // a question it doesn't know: decline, so it never loops on one
        };
    }

    // ---- the turn's own phases ------------------------------------------------------------------------------------

    private double minionAction(PlayerView v, Question.Option o) {
        String[] p = o.id().split(":");
        switch (p[0]) {
            case "pass" -> {
                return 0;
            }
            case "leave_torpor" -> {
                return 90;
            }
            case "rescue" -> {
                return controller(v, num(p[2])) == v.seat() ? 80 : -1;
            }
            case "diablerise" -> {
                return controller(v, num(p[2])) == v.seat() ? -1 : 40;
            }
            case "hunt" -> {
                int m = num(p[1]);
                int blood = v.card(m).counters();
                int capacity = capacity(v, m);
                return blood <= 1 ? 70 : blood < capacity ? 20 : -1;
            }
            case "bleed" -> {
                Integer b = v.program(num(p[1])).traits().bleed();
                return 50 + (b == null ? 1 : b);
            }
            case "act" -> {
                Ir.CardProgram c = v.program(num(p[1]));
                return c.traits().types().contains(CardType.EQUIPMENT) ? 60
                        : c.traits().types().contains(CardType.POLITICAL_ACTION) ? 45 : 55;
            }
            case "useact" -> {
                return controller(v, num(p[1])) == v.seat() ? -1 : 45; // burn an opponent's card
            }
            default -> {
                return 0;
            }
        }
    }

    private double master(PlayerView v, Question.Option o) {
        if (o.pass()) {
            return 0;
        }
        if (!o.id().startsWith("play:")) {
            return 20;
        }
        Ir.CardProgram c = v.program(num(o.id().split(":")[1]));
        int cost = cost(c.traits().poolCost());
        return v.pool(v.seat()) - cost < RESERVE ? -1 : 30 + (c.tags().contains("trifle") ? 5 : 0);
    }

    private double influence(PlayerView v, Question.Option o) {
        String[] p = o.id().split(":");
        int pool = v.pool(v.seat());
        switch (p[0]) {
            case "ready" -> {
                return 100;
            }
            case "transfer" -> {
                if (pool <= RESERVE || readyMinions(v) >= 5) {
                    return -1;
                }
                int m = num(p[1]);
                int capacity = Math.max(1, capacity(v, m));
                return 40 + 10.0 * v.card(m).counters() / capacity;
            }
            case "crypt" -> {
                return v.uncontrolled().isEmpty() && pool > RESERVE + 4 ? 30 : -1;
            }
            case "withdraw" -> {
                return -1;
            }
            default -> {
                return 0;
            }
        }
    }

    /**
     * The discard phase: put an event in play whenever one is offered (the engine offers only those it can run, each once
     * a game), use the phase's abilities, and otherwise keep the hand rather than cycle a card.
     */
    private double discard(Question.Option o) {
        if (o.pass()) {
            return 1;
        }
        return o.id().startsWith("play:") ? 30 : o.id().startsWith("use:") ? 20 : 0;
    }

    // ---- responses ------------------------------------------------------------------------------------------------

    private double block(PlayerView v, Question.Option o) {
        PlayerView.ActionInfo a = v.action();
        if (o.pass() || a == null) {
            return 0;
        }
        int blocker = num(o.id().split(":")[1]);
        int blood = v.card(blocker).counters();
        if (blood == 0) {
            return -1;
        }
        return switch (a.kind()) {
            case "bleed" -> a.target() == v.seat() ? 60 + blood : -1;
            case "political" -> 40 + blood;
            case "leave_torpor", "rescue" -> 50 + blood;
            case "diablerise" -> controller(v, a.victim()) == v.seat() ? 70 + blood : -1;
            default -> -1;
        };
    }

    private double polling(PlayerView v, Question q, Question.Option o) {
        if (o.pass()) {
            return 0;
        }
        String[] p = o.id().split(":");
        if (!p[0].equals("vote")) {
            return 15; // a card or an effect (Elysium, Scalpel Tongue): its targets decide whom it helps
        }
        boolean inFavour = o.id().endsWith(":for");
        String about = q.prompt().substring(q.prompt().indexOf(": ") + 2);
        boolean want;
        if (about.startsWith("blood hunt on ")) {
            want = !ownsNamed(v, about.substring("blood hunt on ".length()));
        } else {
            want = v.action() != null && v.action().actingSeat() == v.seat();
        }
        if (inFavour != want) {
            return -1;
        }
        return switch (p[1]) {
            case "edge" -> -1; // the Edge is worth more than a vote here
            case "card" -> about.startsWith("blood hunt on ") && !want ? 10 : -1;
            default -> 30;
        };
    }

    /** "1 point to X": to its prey on a card that burns pool (Kine Resources Contested), else to itself (Parity Shift). */
    private double allocate(PlayerView v, Question q, Question.Option o) {
        int seat = num(o.id().split(":")[1]);
        Ir.CardProgram source = source(v, q);
        boolean hurts = source != null && source.traits().text().toLowerCase().contains("burn");
        if (hurts) {
            return seat == v.seat() ? -1 : seat == v.prey(v.seat()) ? 30 : 20;
        }
        return seat == v.seat() ? 30 : 0;
    }

    /** Targets: Methuselahs are opponents (its prey first); cards are its own, unless the card hurts its target. */
    private double target(PlayerView v, Question q, Question.Option o) {
        String[] p = o.id().split(":", 2);
        Ir.CardProgram source = source(v, q);
        switch (p[0]) {
            case "methuselah" -> {
                int seat = num(p[1]);
                return seat == v.seat() ? -1 : (seat == v.prey(v.seat()) ? 30 : 20) + v.pool(seat) / 100.0;
            }
            case "card" -> {
                int c = num(p[1]);
                int owner = controller(v, c);
                boolean mine = owner < 0 || owner == v.seat();
                boolean hostile = source != null && HOSTILE.contains(source.name());
                double blood = visible(v, c) ? v.card(c).counters() / 10.0 : 0;
                return mine != hostile ? 20 + blood : -1;
            }
            case "value" -> {
                // a clan (Consanguineous Boon): the one it has most ready vampires of
                long n = v.publicZone(v.seat(), Zone.READY).stream()
                        .filter(m -> v.program(m).traits().clans().contains(p[1])).count();
                return n;
            }
            case "int" -> {
                return num(p[1]);
            }
            default -> {
                return 0;
            }
        }
    }

    private double strike(PlayerView v, Question q, Question.Option o) {
        if (o.pass()) {
            return 10; // the hand strike
        }
        if (o.label().contains("dodge")) {
            Integer mine = combatant(v, q);
            return mine != null && v.card(mine).counters() <= 1 ? 30 : 5;
        }
        return 20;
    }

    /** Splits the rescue's 2 blood so both vampires keep about the same. */
    private double rescueCost(PlayerView v, Question q, Question.Option o) {
        PlayerView.ActionInfo a = v.action();
        int k = num(o.id().split(":")[1]);
        int acting = v.card(a.acting()).counters() - k;
        int rescued = v.card(a.victim()).counters() - (2 - k);
        return -Math.abs(acting - rescued);
    }

    // ---- reading the view -----------------------------------------------------------------------------------------

    /** The card named at the start of the prompt ("Kine Resources Contested: allocate 3 point(s)"), or null. */
    private static Ir.CardProgram source(PlayerView v, Question q) {
        int colon = q.prompt().indexOf(": ");
        if (colon < 0) {
            return null;
        }
        try {
            return v.registry().byName(q.prompt().substring(0, colon));
        } catch (RuntimeException e) {
            return null;
        }
    }

    /** The bot's own minion in the combat a strike question is about, from the prompt's name; null if unknown. */
    private static Integer combatant(PlayerView v, Question q) {
        for (int m : v.publicZone(v.seat(), Zone.READY)) {
            if (q.prompt().startsWith(v.cardName(m))) {
                return m;
            }
        }
        return null;
    }

    /** Who controls a card in a public zone or the bot's own hidden ones; -1 if it can't tell. */
    private static int controller(PlayerView v, int iid) {
        if (v.hand().contains(iid) || v.uncontrolled().contains(iid)) {
            return v.seat();
        }
        if (!visible(v, iid)) {
            return -1;
        }
        CardInstance c = v.card(iid);
        while (c.zone() == Zone.ON_CARD) {
            c = v.card(c.host());
        }
        for (int s = 0; s < v.players(); s++) {
            for (Zone z : List.of(Zone.READY, Zone.TORPOR, Zone.IN_PLAY)) {
                if (v.publicZone(s, z).contains(c.iid())) {
                    // a master card in play on a minion is controlled by who played it (Rulebook p. 9): not seen here
                    return s;
                }
            }
        }
        return -1;
    }

    private static boolean visible(PlayerView v, int iid) {
        try {
            v.card(iid);
            return true;
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    private static boolean ownsNamed(PlayerView v, String name) {
        for (Zone z : List.of(Zone.READY, Zone.TORPOR)) {
            for (int m : v.publicZone(v.seat(), z)) {
                if (v.cardName(m).equals(name)) {
                    return true;
                }
            }
        }
        return false;
    }

    private static int readyMinions(PlayerView v) {
        return v.publicZone(v.seat(), Zone.READY).size() + v.publicZone(v.seat(), Zone.TORPOR).size();
    }

    private static int capacity(PlayerView v, int iid) {
        Integer c = v.program(iid).traits().capacity();
        return c == null ? 0 : c;
    }

    private static int cost(String c) {
        try {
            return c == null ? 0 : Integer.parseInt(c);
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    private static int num(String s) {
        return Integer.parseInt(s);
    }
}
