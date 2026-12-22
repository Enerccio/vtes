package com.github.enerccio.vtes.engine;

import com.github.enerccio.vtes.cards.CardType;
import com.github.enerccio.vtes.dsl.ir.Ir;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The referendum of a successful political action (Rulebook pp. 27-28): choose the terms, then polling, then resolve
 * (passes on more votes for than against; ties fail).
 * <p>
 * Polling runs in the turn-based mode of ENGINE-CONV-001: the impulse order of an undirected action (the acting
 * Methuselah, prey, predator, then the rest clockwise); each Methuselah in turn casts a vote source, plays a card or uses
 * an effect, or is done; anything but "done" gives the impulse back to the acting Methuselah, and polling closes when all
 * are done in a row. Votes come from ready vampires (titles, p. 28; cards that give votes), the card that called the
 * referendum (1 vote for its caller), the Edge burned for 1 vote, and one political action card each from hand for
 * 1 vote, except for the caller, whose card already gave theirs (p. 28 and FAQ p. 46). All votes of a source are cast
 * the same way.
 */
final class ReferendumTask extends Task {

    private enum State { BEFORE, TERMS, TERMS_READ, BEFORE_VOTES, POLLING, RESOLVE, BURN, END }

    /** The political action card that called it; -1 for a blood hunt. */
    private final int card;
    private final int mode;
    /** The diablerist of a blood hunt, burned if it passes (Rulebook p. 35); -1 for a political action's referendum. */
    private final int diablerist;
    /**
     * The play of a card in play's ability that is a political action ("vampires can call a referendum to burn this
     * card"), null for a political action card or a blood hunt. No card called it, so its caller may discard a political
     * action card for a vote, as any Methuselah (p. 28).
     */
    private final Ir.Play own;
    /** Terms of the action card that called this political action card's referendum (Charming Lobby [PRE]); null if none. */
    private Ir.Effect lobbyTerms;
    /** The referendum of a card in an ash heap (Bujo): not played to call it, so no vote from it (LSJ 20080219). */
    private boolean fromAshHeap;
    private State state = State.BEFORE;
    private Map<String, Object> env;
    private int impulse;

    ReferendumTask(int card, int mode, Map<String, Object> env) {
        this(card, mode, env, -1);
    }

    private ReferendumTask(int card, int mode, Map<String, Object> env, int diablerist) {
        this(card, mode, env, diablerist, null);
    }

    private ReferendumTask(int card, int mode, Map<String, Object> env, int diablerist, Ir.Play own) {
        this.card = card;
        this.mode = mode;
        this.env = Map.copyOf(env);
        this.diablerist = diablerist;
        this.own = own;
    }

    /**
     * The referendum on a political action card in hand called by an action card (Charming Lobby): the card is the
     * calling card, with its inherent vote (ANK 20220704); the action card's own terms come with its terms.
     */
    static ReferendumTask lobby(int card, Map<String, Object> env, Ir.Effect lobbyTerms) {
        ReferendumTask t = new ReferendumTask(card, 0, env);
        t.lobbyTerms = lobbyTerms;
        return t;
    }

    /**
     * The referendum listed on a political action card in an ash heap (Bujo): the card gives no vote and its caller may
     * discard another political action card for 1 (LSJ 20080219); it was not played, so Delaying Tactics returns
     * nothing (LSJ 20100527).
     */
    static ReferendumTask fromAshHeap(int card, Map<String, Object> env, Ir.Effect lobbyTerms) {
        ReferendumTask t = lobby(card, env, lobbyTerms);
        t.fromAshHeap = true;
        return t;
    }

    /** The referendum of an ability of the card in play that is a political action. */
    static ReferendumTask ofAbility(int card, Ir.Play play, Map<String, Object> env) {
        return new ReferendumTask(card, -1, env, -1, play);
    }

    /** Called by playing a political action card. */
    private boolean byCard() {
        return !bloodHunt() && own == null && !fromAshHeap;
    }

    /**
     * The blood hunt called on a diablerist (Rulebook p. 35): not an action, so no action modifiers or reactions; no
     * card called it, so every Methuselah may discard a political action card for 1 vote; it starts with the turn
     * player (ENGINE-CONV-001). If it passes, the diablerist is burned.
     */
    static ReferendumTask bloodHunt(int diablerist) {
        return new ReferendumTask(-1, 0, Map.of(), diablerist);
    }

    private boolean bloodHunt() {
        return card < 0;
    }

    private String title(Game g) {
        return bloodHunt() ? "blood hunt on " + g.name(diablerist) : g.name(card);
    }

    /** Polling order: the impulse order of an undirected action of the acting Methuselah, or of the turn player. */
    private List<Integer> order(Game g) {
        return bloodHunt() ? ActionTask.order(g, g.turnPlayer, -1) : ActionTask.order(g, g.action);
    }

    /** Who called it: they may not discard a political action card for a vote (p. 28); nobody for a blood hunt. */
    /** "Cannot cast votes or ballots against referendums called by a prince" (Samira): the caller's title now. */
    private boolean noVotesAgainst(Game g, int v) {
        if (bloodHunt() || g.action == null || !g.isMinion(g.action.acting)) {
            return false;
        }
        String title = g.title(g.action.acting);
        return Statics.of(g, "no_votes_against").stream().anyMatch(e -> e.minion() == v && e.cardName().equals(title));
    }

    private int caller(Game g) {
        return bloodHunt() ? -1 : g.action.actingSeat;
    }

    private Ir.Play play(Game g) {
        return own != null ? own : g.program(card).modes().get(mode).play();
    }

    /** The acting vampire left the ready region before the referendum (Yawp Court's combat). */
    private boolean leftReady;

    @Override
    protected Step step(Game g) {
        ActionState a = g.action;
        if (g.referendum != null && (g.referendum.failed || g.referendum.autoPass)
                && (state == State.BEFORE_VOTES || state == State.POLLING)) {
            state = State.RESOLVE; // no more votes: it fails as it is resolved
        }
        if (g.referendum != null && g.referendum.cancelled && state != State.END) {
            g.referendum.resolved = true; // neither passed nor failed: nothing more is counted
            state = State.END;
        }
        switch (state) {
            case BEFORE -> {
                // a political action is successful, "before the referendum" (Yawp Court): abilities in the action's
                // impulse order; if the acting vampire is no longer ready after them, the action ends with no
                // referendum (LSJ 20060902, LSJ 20090325-1)
                if (bloodHunt() || a == null) {
                    state = State.TERMS;
                    return AGAIN;
                }
                if (g.card(a.acting).zone != Zone.READY) {
                    leftReady = true; // out and back (Warsaw Station) still ends it (LSJ 20090325-1)
                }
                List<Integer> order = ActionTask.order(g, a);
                while (impulse < order.size()) {
                    int seat = order.get(impulse);
                    List<Question.Option> options = new ArrayList<>(
                            Abilities.options(g, Abilities.legal(g, seat, Abilities.Window.BEFORE_REFERENDUM)));
                    if (!options.isEmpty()) {
                        options.add(Question.Option.pass("pass"));
                        return ask(new Question(seat, "referendum.before", "Before the referendum", options, false));
                    }
                    impulse++;
                }
                impulse = 0;
                if (leftReady || g.card(a.acting).zone != Zone.READY) {
                    g.log(g.name(a.acting) + " left the ready region: no referendum");
                    return DONE;
                }
                state = State.TERMS;
                return AGAIN;
            }
            case TERMS -> {
                g.referendum = bloodHunt() ? new ReferendumState(-1, false) : new ReferendumState(a.id, true);
                g.referendum.id = g.nextReferendumId++;
                // "each Methuselah gets an additional vote during each referendum" (Vox Senis): a source of each one's
                for (Statics.Effect e : Statics.of(g, "every_methuselah_votes")) {
                    for (int seat = 0; seat < g.players().size(); seat++) {
                        if (!g.player(seat).ousted && e.source() >= 0) {
                            g.referendum.extra.merge("extra:" + seat + ":" + e.source(), e.amount(), Integer::sum);
                        }
                    }
                }
                if (bloodHunt()) {
                    g.referendum.huntOn = diablerist;
                }
                if (byCard()) {
                    g.referendum.card = card;
                }
                if (!bloodHunt()) {
                    g.referendum.caller = a.acting;
                    // "the next referendum a vampire you control calls this turn passes automatically" (Cryptic Rider)
                    PlayerState caller = g.player(a.actingSeat);
                    if ((caller.autoPassTurn == g.turnNumber || caller.autoPassTurn == Prims.ANY_TURN)
                            && (caller.autoPassSect == null || caller.autoPassSect.equals(g.sect(a.acting)))) {
                        caller.autoPassTurn = -1;
                        g.referendum.autoPass = true;
                    } else if (g.autoPassNext) {
                        // "the next referendum called by any vampire thereafter passes automatically" (Charming
                        // Lobby; a blood hunt is not called by a vampire, TOM 19950921)
                        g.autoPassNext = false;
                        g.referendum.autoPass = true;
                    }
                }
                Map<String, Object> e = new HashMap<>(env);
                e.put("referendum", new Eval.ReferendumRef());
                env = Map.copyOf(e);
                g.log("referendum: " + title(g));
                Ir.Effect terms = bloodHunt() ? null : play(g).terms();
                if (CardPlays.empty(terms)) {
                    // no terms to choose: the "before votes and ballots are cast" sub-step still comes (p. 27)
                    Bargains.termsKnown(g);
                    state = bloodHunt() ? State.POLLING : State.BEFORE_VOTES;
                    impulse = 0;
                } else {
                    state = State.TERMS_READ;
                    g.effectEnv = Map.of();
                    g.push(new EffectTask(terms, env, a.actingSeat, card));
                }
                if (!CardPlays.empty(lobbyTerms)) {
                    g.push(new EffectTask(lobbyTerms, env, a.actingSeat, card));
                }
                return AGAIN;
            }
            case TERMS_READ -> {
                Map<String, Object> e = new HashMap<>(env);
                e.putAll(g.effectEnv);
                env = Map.copyOf(e);
                java.util.List<Integer> chosen = new ArrayList<>();
                java.util.List<Integer> cards = new ArrayList<>();
                for (Object x : g.effectEnv.values()) {
                    if (x instanceof Eval.Alloc al && g.referendum.allocation == null) {
                        g.referendum.allocation = al.points();
                    } else if (x instanceof Eval.Meth m) {
                        chosen.add(m.seat());
                    } else if (x instanceof Eval.CardRef cr) {
                        cards.add(cr.iid());
                    }
                }
                g.referendum.chosen = java.util.List.copyOf(chosen);
                g.referendum.chosenCards = java.util.List.copyOf(cards);
                Bargains.termsKnown(g);
                state = State.BEFORE_VOTES;
                impulse = 0;
                return AGAIN;
            }
            case BEFORE_VOTES -> {
                // the polling step's first sub-step: cards usable "before votes and ballots are cast" (p. 27), in
                // the polling order, anything played giving the impulse back to the acting Methuselah
                List<Integer> order = order(g);
                while (impulse < order.size()) {
                    int seat = order.get(impulse);
                    List<Question.Option> options = new ArrayList<>(
                            CardPlays.options(g, CardPlays.legal(g, seat, CardPlays.Window.BEFORE_VOTES)));
                    // abilities "during the polling step ... before votes and ballots are cast" (Fakir al Sidi)
                    options.addAll(Abilities.options(g, Abilities.legal(g, seat, Abilities.Window.BEFORE_VOTES)));
                    if (!options.isEmpty()) {
                        options.add(Question.Option.pass("pass"));
                        return ask(new Question(seat, "referendum.before_votes", "Before votes are cast: " + title(g),
                                options, false));
                    }
                    impulse++;
                }
                impulse = 0;
                state = State.POLLING;
                return AGAIN;
            }
            case POLLING -> {
                List<Integer> order = order(g);
                while (impulse < order.size()) {
                    int seat = order.get(impulse);
                    List<Question.Option> options = options(g, seat);
                    if (!options.isEmpty()) {
                        options.add(Question.Option.pass("done voting"));
                        return ask(new Question(seat, "referendum.polling", "Polling: " + title(g), options, false));
                    }
                    impulse++;
                }
                state = State.RESOLVE;
                return AGAIN;
            }
            case RESOLVE -> {
                state = State.END;
                Bargains.votesCast(g);
                ReferendumState r = g.referendum;
                // a vampire that gained a corruption counter after casting votes against Khay'tall's referendum: its
                // votes are cancelled and it abstains (PIB 20141026-2)
                for (String k : List.copyOf(r.cast.keySet())) {
                    if (k.startsWith("minion:") && !r.cast.get(k) && withCounters(g, Integer.parseInt(k.substring(7)))) {
                        int v = Integer.parseInt(k.substring(7));
                        r.cast.remove(k);
                        r.abstained.add(v);
                        g.log(g.name(v) + "'s votes against are cancelled: it abstains");
                    }
                }
                // "any Tremere who are not abstaining cast votes and ballots with Astrid (unless Astrid abstains)"
                Map<String, Boolean> cast = new java.util.LinkedHashMap<>(r.cast);
                for (Statics.Effect e : Statics.of(g, "votes_with")) {
                    Boolean way = cast.get("minion:" + e.minion());
                    if (way == null || g.card(e.minion()).zone != Zone.READY) {
                        continue;
                    }
                    for (Map.Entry<String, Boolean> c : cast.entrySet()) {
                        if (c.getKey().startsWith("minion:")) {
                            int v = Integer.parseInt(c.getKey().substring(7));
                            if (v != e.minion() && g.clans(v).contains(e.cardName()) && c.getValue() != way) {
                                c.setValue(way);
                                g.log(g.name(v) + " casts its votes with " + g.name(e.minion()));
                            }
                        }
                    }
                }
                Map<Integer, Integer> castBy = new java.util.HashMap<>();
                for (Map.Entry<String, Boolean> c : cast.entrySet()) {
                    // net negative votes don't subtract from the total (G00146: Camarilla Conclave)
                    int n = c.getKey().startsWith("minion:") ? Math.max(0, g.votes(Integer.parseInt(c.getKey().substring(7))))
                            : r.extra.getOrDefault(c.getKey(), 1);
                    if (c.getKey().startsWith("edge:")) {
                        int seat = Integer.parseInt(c.getKey().substring(5));
                        for (Statics.Effect e : Statics.of(g, "edge_votes")) {
                            if (e.player() < 0 || e.player() == seat) {
                                n += e.amount(); // "burning the Edge is worth 1 additional vote" (Eat the Rich, Fiorenza)
                            }
                        }
                    }
                    if (c.getKey().startsWith("card:")) {
                        int seat = Integer.parseInt(c.getKey().substring(5));
                        for (Statics.Effect e : Statics.of(g, "card_votes")) {
                            if (e.player() == seat) {
                                n += e.amount(); // "if you burn a political action card for a vote, +1 vote" (Fiorenza)
                            }
                        }
                    }
                    if (c.getKey().startsWith("minion:")) {
                        int v = Integer.parseInt(c.getKey().substring(7));
                        // "the acting vampire's votes are doubled when tallying results" (Hall of Hades' Court [TEM])
                        if (Statics.has(g, "double_votes", v) || Statics.of(g, "double_votes_of").stream()
                                .anyMatch(e -> e.player() == g.controller(v))) {
                            n *= 2;
                        }
                        // "any votes or ballots any magaji cast in favor of this referendum are ignored" (Overseer)
                        if (c.getValue() && ignoredFor(g, v)) {
                            n = 0;
                        }
                    }
                    if (c.getKey().startsWith("minion:")) {
                        castBy.merge(Integer.parseInt(c.getKey().substring(7)), n, Integer::sum);
                    }
                    if (c.getValue()) {
                        r.votesFor += n;
                    } else {
                        r.votesAgainst += n;
                    }
                }
                // Unexpected Coalition: each Brujah antitribu that cast votes gets +1, none counted if the card's
                // Brujah antitribu abstained or any Brujah antitribu cast votes against it
                for (int b : r.coalition) {
                    Boolean way = cast.get("minion:" + b);
                    if (way == null || r.abstained.contains(b)) {
                        continue;
                    }
                    boolean opposed = false;
                    java.util.List<Integer> brujah = new java.util.ArrayList<>();
                    for (Map.Entry<String, Boolean> c : cast.entrySet()) {
                        if (c.getKey().startsWith("minion:")) {
                            int v = Integer.parseInt(c.getKey().substring(7));
                            if (g.clans(v).contains("Brujah antitribu")) {
                                opposed |= c.getValue() != way;
                                brujah.add(v);
                            }
                        }
                    }
                    if (opposed) {
                        g.log("Unexpected Coalition's votes are not counted");
                        continue;
                    }
                    for (int v : brujah) {
                        if (cast.get("minion:" + v)) {
                            r.votesFor++;
                        } else {
                            r.votesAgainst++;
                        }
                    }
                }
                // the votes each vampire cast, for "a vampire who cast any votes in the most recent referendum"
                // (Tribunal Judgment)
                g.lastVotesCast = Map.copyOf(castBy);
                g.lastReferendumTurn = g.turnNumber;
                // the prisci block (p. 40): the side with more ballots in the sub-referendum gains its 3 votes; a tie
                // abstains. Ballots are cast with the vampire's votes, and counted as it has them now, as votes are
                int ballotsFor = 0;
                int ballotsAgainst = 0;
                for (Map.Entry<String, Boolean> c : cast.entrySet()) {
                    if (c.getKey().startsWith("minion:")) {
                        int b = g.ballots(Integer.parseInt(c.getKey().substring(7)));
                        if (c.getValue() && ignoredFor(g, Integer.parseInt(c.getKey().substring(7)))) {
                            b = 0;
                        }
                        if (c.getValue()) {
                            ballotsFor += b;
                        } else {
                            ballotsAgainst += b;
                        }
                    }
                }
                if (ballotsFor != ballotsAgainst) {
                    g.log("the prisci block casts 3 votes " + (ballotsFor > ballotsAgainst ? "for" : "against") + ", "
                            + Math.max(ballotsFor, ballotsAgainst) + " ballots to " + Math.min(ballotsFor, ballotsAgainst));
                    if (ballotsFor > ballotsAgainst) {
                        r.votesFor += 3;
                    } else {
                        r.votesAgainst += 3;
                    }
                }
                if (r.igoli) {
                    for (Map.Entry<String, Boolean> c : cast.entrySet()) {
                        if (!c.getValue() && c.getKey().startsWith("minion:")) {
                            int v = Integer.parseInt(c.getKey().substring(7));
                            int n = Math.min(2, g.card(v).counters);
                            g.card(v).counters -= n;
                            g.log(g.name(v) + " burns " + n + " blood for voting against (Igoli's Loyalty)");
                        }
                    }
                }
                if (bloodHunt()) {
                    for (Statics.Effect e : Statics.of(g, "blood_hunt_votes_against")) {
                        if (e.minion() < 0) {
                            r.votesAgainst += e.amount(); // Urban Jungle
                        } else if (Boolean.FALSE.equals(r.cast.get("minion:" + e.minion()))) {
                            r.votesAgainst += e.amount(); // Jason "Son" Newberry, casting his votes against
                        }
                    }
                    for (Statics.Effect e : Statics.of(g, "blood_hunt_votes_on")) {
                        if (e.minion() == diablerist) {
                            r.votesFor += e.amount(); // Styles Margs: "+2 votes in favor"
                        }
                    }
                }
                r.resolved = true;
                r.passed = r.autoPass || !r.failed && r.votesFor > r.votesAgainst; // ties fail (p. 28)
                g.log(r.autoPass ? "the referendum passes automatically"
                        : "the referendum " + (r.passed ? "passes" : "fails") + ", " + r.votesFor + " to " + r.votesAgainst);
                if (bloodHunt()) {
                    if (r.passed && g.card(diablerist).zone.controlled() && Statics.has(g, "torpor_instead_of_blood_hunt", diablerist)) {
                        // "she goes to torpor instead of being burned": nothing would burn her, so no card is played
                        // as she would burn (Genina and Lay Low, ANK 20220810)
                        g.log(g.name(diablerist) + " goes to torpor instead of being burned");
                        if (g.card(diablerist).zone == Zone.READY) {
                            g.sendToTorpor(diablerist);
                        }
                    } else if (r.passed && g.card(diablerist).zone.controlled()) {
                        // "when a blood hunt referendum passes and would burn this anarch": its controller may play a card
                        // instead (Lay Low), then the burn, if the vampire is still there
                        g.bloodHuntBurning = diablerist;
                        g.bloodHuntCancelled = false;
                        state = State.BURN;
                        // the vampire's controller first (Lay Low), then the others clockwise from them, who may cancel
                        // the blood hunt with an out-of-turn master card (Absolution of the Diabolist)
                        int first = g.controller(diablerist);
                        for (int i = g.players.size() - 1; i >= 0; i--) {
                            int seat = g.around(first, i);
                            if (!g.player(seat).ousted) {
                                g.push(new SoloWindow(seat, CardPlays.Window.BLOOD_HUNT_BURNS));
                            }
                        }
                        return AGAIN;
                    }
                } else if (r.passed && !CardPlays.empty(play(g).passes())) {
                    g.push(new EffectTask(play(g).passes(), env, a.actingSeat, card));
                }
                // "once results are tallied" (Hartmut Stover), and the action's own triggers (Scorn of Adonis, Bribes)
                g.raise("referendum_resolved", -1, -1, Map.of("referendum", new Eval.ReferendumRef(),
                        "action", new Eval.ActionRef()));
                if (!bloodHunt()) {
                    g.fire("referendum_resolved", Map.of("referendum", new Eval.ReferendumRef(), "action", new Eval.ActionRef()));
                }
                return AGAIN;
            }
            case BURN -> {
                g.bloodHuntBurning = -1;
                state = State.END;
                Zone z = g.card(diablerist).zone;
                if (g.bloodHuntCancelled) {
                    g.bloodHuntCancelled = false;
                    g.log("the blood hunt is cancelled");
                } else if (z == Zone.READY || z == Zone.TORPOR) {
                    g.log(g.name(diablerist) + " is burned by the blood hunt");
                    g.burn(diablerist);
                }
                g.raise("referendum_resolved", -1, -1, Map.of("referendum", new Eval.ReferendumRef(),
                        "action", new Eval.ActionRef()));
                return AGAIN;
            }
            case END -> {
                if (bloodHunt()) {
                    // inside an action that is not a political action (no Milestone 1 card nests it in one), so no
                    // other referendum to go back to
                    g.referendum = null;
                }
                return DONE;
            }
        }
        throw new IllegalStateException(state.toString());
    }

    /** What {@code seat} may do in polling now, "done" aside. */
    private List<Question.Option> options(Game g, int seat) {
        ReferendumState r = g.referendum;
        int caller = caller(g);
        List<Question.Option> out = new ArrayList<>();
        for (int v : g.player(seat).zone(Zone.READY)) {
            int n = g.votes(v);
            int b = g.ballots(v);
            // "cannot cast votes or ballots during this referendum" (Closed Session)
            if ((n > 0 || b > 0) && !r.cast.containsKey("minion:" + v) && !r.abstained.contains(v) && !Statics.has(g, "cannot_vote", v)) {
                // a vampire casts all of its votes and ballots in agreement (p. 40)
                String label = g.name(v) + ": " + (n > 0 ? n + (n == 1 ? " vote" : " votes") : "")
                        + (n > 0 && b > 0 ? " and " : "") + (b > 0 ? b + (b == 1 ? " ballot" : " ballots") : "");
                Boolean way = r.forced.get(v);
                if (way != null) {
                    // "you may change the votes ... to votes of your choice": that way, or none (Kindred Coercion [DOM])
                    out.add(Question.Option.of("vote:minion:" + v + ":" + (way ? "for" : "against"), label + (way ? " for" : " against")));
                } else if (bloodHunt() && Statics.has(g, "no_votes_against_blood_hunt", v) || withCounters(g, v)) {
                    out.add(Question.Option.of("vote:minion:" + v + ":for", label + " for")); // Troius
                } else if (bloodHunt() && Statics.has(g, "no_votes_for_blood_hunt", v)) {
                    out.add(Question.Option.of("vote:minion:" + v + ":against", label + " against")); // Warding the Beast [VAL]
                } else {
                    votes(out, "minion:" + v, label);
                    if (noVotesAgainst(g, v)) {
                        out.removeIf(o -> o.id().equals("vote:minion:" + v + ":against")); // Samira, against a prince's
                    }
                    if (g.card(v).counters < againstCost(g, v)) {
                        out.removeIf(o -> o.id().equals("vote:minion:" + v + ":against")); // De Sade: no blood to pay
                    }
                }
            }
        }
        // "any ready vampire can gain votes during this referendum by burning one blood per vote gained" (Blood Siege)
        if (!Statics.of(g, "votes_for_blood").isEmpty()) {
            for (int v : g.player(seat).zone(Zone.READY)) {
                int per = bloodVotes(g, v);
                if (per > 0 && g.isVampire(v) && g.card(v).counters > 0 && !r.abstained.contains(v) && !Statics.has(g, "cannot_vote", v)) {
                    out.add(Question.Option.of("bloodvote:" + v, g.name(v) + ": burn 1 blood for " + per + (per == 1 ? " vote" : " votes")));
                }
            }
        }
        if (seat == caller && byCard() && !r.cast.containsKey("caller")) {
            votes(out, "caller", g.name(card) + ": 1 vote");
        }
        for (Map.Entry<String, Integer> x : r.extra.entrySet()) {
            String[] f = x.getKey().split(":");
            if (Integer.parseInt(f[1]) == seat && !r.cast.containsKey(x.getKey())) {
                votes(out, x.getKey(), g.name(Integer.parseInt(f[2])) + ": " + x.getValue() + (x.getValue() == 1 ? " vote" : " votes"));
            }
        }
        if (g.edge == seat && !r.cast.containsKey("edge:" + seat)) {
            votes(out, "edge:" + seat, "burn the Edge: 1 vote");
        }
        // the caller's political action card is their 1 vote from such cards (p. 28)
        if ((seat != caller || !byCard()) && !r.cast.containsKey("card:" + seat)) {
            Set<String> seen = new LinkedHashSet<>();
            for (int c : g.player(seat).zone(Zone.HAND)) {
                Ir.CardProgram p = g.find(c).orElse(null);
                if (p != null && CardRegistry.is(p, CardType.POLITICAL_ACTION) && seen.add(p.name())) {
                    votes(out, "card:" + seat + ":" + c, "discard " + p.name() + ": 1 vote");
                }
            }
        }
        out.addAll(CardPlays.options(g, CardPlays.legal(g, seat, CardPlays.Window.POLLING)));
        out.addAll(Abilities.options(g, Abilities.legal(g, seat, Abilities.Window.POLLING)));
        return out;
    }

    /**
     * Votes 1 blood buys the vampire now, 0 if no votes_for_blood effect covers it: by clan and sect (Tegyrius, Rant!),
     * by capacity, and 2 above double_above (Mob Rule: "an additional vote for each blood").
     */
    static int bloodVotes(Game g, int v) {
        int best = 0;
        for (Statics.Effect e : Statics.of(g, "votes_for_blood")) {
            if (e.cardName() != null && !g.clans(v).contains(e.cardName())) {
                continue;
            }
            if (e.except() != null && !e.except().equalsIgnoreCase(String.valueOf(g.sect(v)))) {
                continue;
            }
            int cap = g.capacity(v);
            if (cap < e.amount()) {
                continue;
            }
            best = Math.max(best, e.target() >= 0 && cap > e.target() ? 2 : 1);
        }
        return best;
    }

    /** "Vampires with any corruption counters cannot cast votes or ballots against" (Khay'tall's referendums). */
    private static boolean withCounters(Game g, int v) {
        for (Statics.Effect e : Statics.of(g, "no_votes_against_with_counters")) {
            String kind = e.cardName();
            if (g.card(v).kinds.entrySet().stream().anyMatch(k -> (k.getKey().equals(kind) || k.getKey().startsWith(kind + "@"))
                    && k.getValue() > 0)) {
                return true;
            }
        }
        return false;
    }

    private static void votes(List<Question.Option> out, String source, String label) {
        out.add(Question.Option.of("vote:" + source + ":for", label + " for"));
        out.add(Question.Option.of("vote:" + source + ":against", label + " against"));
    }

    @Override
    protected void answer(Game g, Question q, Question.Option chosen) {
        String id = chosen.id();
        if (chosen.pass()) {
            impulse++;
            return;
        }
        impulse = 0; // anything done gives the impulse back to the acting Methuselah (ENGINE-CONV-001)
        if (id.startsWith("play:")) {
            g.push(new PlayTask(g, q.seat(), CardPlays.Play.parse(id)));
            return;
        }
        if (id.startsWith("use:")) {
            g.push(new AbilityTask(g, q.seat(), Abilities.Use.parse(id)));
            return;
        }
        if (id.startsWith("bloodvote:")) {
            int v = Integer.parseInt(id.substring("bloodvote:".length()));
            int per = bloodVotes(g, v);
            g.card(v).counters--;
            g.referendum.bloodVotes.merge(v, per, Integer::sum);
            g.log(g.name(v) + " burns 1 blood for " + per + (per == 1 ? " vote" : " votes"));
            return;
        }
        boolean inFavour = id.endsWith(":for");
        String source = id.substring(5, id.lastIndexOf(':'));
        ReferendumState r = g.referendum;
        if (source.startsWith("card:")) {
            // a political action card used for a vote is burned without regard to its text, and replaced (p. 28)
            String[] p = source.split(":");
            int c = Integer.parseInt(p[2]);
            g.log(g.seatName(q.seat()) + " discards " + g.name(c) + " for 1 vote");
            g.move(c, Zone.ASH_HEAP, g.card(c).owner);
            g.replace(q.seat(), c, -1, null, Map.of());
            source = "card:" + p[1];
        } else if (source.startsWith("edge:")) {
            g.edge = -1; // burned: back to the central area, uncontrolled (p. 28)
            g.raise("edge_burned_for_vote", q.seat(), -1, Map.of("player", new Eval.Meth(q.seat())));
        }
        r.cast.put(source, inFavour);
        g.log(g.seatName(q.seat()) + " casts " + chosen.label());
        if (!inFavour && source.startsWith("minion:")) {
            int v = Integer.parseInt(source.substring("minion:".length()));
            int cost = Math.min(againstCost(g, v), g.card(v).counters);
            if (cost > 0) {
                g.card(v).counters -= cost;
                g.log(g.name(v) + " burns " + cost + " blood to vote against");
            }
        }
        if (r.lockVoters && source.startsWith("minion:")) {
            // "when a vampire votes in this referendum, lock him or her" (Disarming Presence; RTR 19970425)
            int v = Integer.parseInt(source.substring("minion:".length()));
            if (g.controller(v) != r.lockExcept && !g.card(v).locked) {
                g.lock(v);
            }
        }
    }

    /**
     * The blood a vampire burns to cast votes and ballots against this referendum: "vampires must burn 1 blood to cast
     * votes and ballots against referendums called by De Sade".
     */
    static int againstCost(Game g, int v) {
        if (g.referendum == null || !g.isVampire(v)) {
            return 0;
        }
        int cost = 0;
        for (Statics.Effect e : Statics.of(g, "votes_against_cost")) {
            if (e.minion() == g.referendum.caller && (e.cardName() == null || g.capacity(v) < g.capacity(e.minion()))) {
                cost += e.amount();
            }
        }
        return cost;
    }

    /** Votes and ballots cast for by a vampire of that title are ignored (Overseer: magaji). */
    private static boolean ignoredFor(Game g, int v) {
        String t = g.title(v);
        return t != null && Statics.of(g, "ignore_votes_for_title").stream().anyMatch(e -> t.equals(e.cardName()));
    }

}
