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

    private enum State { TERMS, TERMS_READ, POLLING, RESOLVE, END }

    /** The political action card that called it. */
    private final int card;
    private final int mode;
    private State state = State.TERMS;
    private Map<String, Object> env;
    private int impulse;

    ReferendumTask(int card, int mode, Map<String, Object> env) {
        this.card = card;
        this.mode = mode;
        this.env = Map.copyOf(env);
    }

    private Ir.Play play(Game g) {
        return g.program(card).modes().get(mode).play();
    }

    @Override
    protected Step step(Game g) {
        ActionState a = g.action;
        switch (state) {
            case TERMS -> {
                g.referendum = new ReferendumState(a.id, true);
                Map<String, Object> e = new HashMap<>(env);
                e.put("referendum", new Eval.ReferendumRef());
                env = Map.copyOf(e);
                g.log("referendum: " + g.name(card));
                Ir.Effect terms = play(g).terms();
                if (CardPlays.empty(terms)) {
                    state = State.POLLING;
                } else {
                    state = State.TERMS_READ;
                    g.effectEnv = Map.of();
                    g.push(new EffectTask(terms, env, a.actingSeat, card));
                }
                return AGAIN;
            }
            case TERMS_READ -> {
                Map<String, Object> e = new HashMap<>(env);
                e.putAll(g.effectEnv);
                env = Map.copyOf(e);
                state = State.POLLING;
                return AGAIN;
            }
            case POLLING -> {
                List<Integer> order = ActionTask.order(g, a);
                while (impulse < order.size()) {
                    int seat = order.get(impulse);
                    List<Question.Option> options = options(g, seat);
                    if (!options.isEmpty()) {
                        options.add(Question.Option.pass("done voting"));
                        return ask(new Question(seat, "referendum.polling", "Polling: " + g.name(card), options, false));
                    }
                    impulse++;
                }
                state = State.RESOLVE;
                return AGAIN;
            }
            case RESOLVE -> {
                state = State.END;
                ReferendumState r = g.referendum;
                for (Map.Entry<String, Boolean> c : r.cast.entrySet()) {
                    int n = c.getKey().startsWith("minion:") ? g.votes(Integer.parseInt(c.getKey().substring(7))) : 1;
                    if (c.getValue()) {
                        r.votesFor += n;
                    } else {
                        r.votesAgainst += n;
                    }
                }
                r.resolved = true;
                r.passed = r.votesFor > r.votesAgainst; // ties fail (p. 28)
                g.log("the referendum " + (r.passed ? "passes" : "fails") + ", " + r.votesFor + " to " + r.votesAgainst);
                if (r.passed && !CardPlays.empty(play(g).passes())) {
                    g.push(new EffectTask(play(g).passes(), env, a.actingSeat, card));
                }
                return AGAIN;
            }
            case END -> {
                return DONE;
            }
        }
        throw new IllegalStateException(state.toString());
    }

    /** What {@code seat} may do in polling now, "done" aside. */
    private List<Question.Option> options(Game g, int seat) {
        ReferendumState r = g.referendum;
        ActionState a = g.action;
        List<Question.Option> out = new ArrayList<>();
        for (int v : g.player(seat).zone(Zone.READY)) {
            int n = g.votes(v);
            if (n > 0 && !r.cast.containsKey("minion:" + v) && !r.abstained.contains(v)) {
                votes(out, "minion:" + v, g.name(v) + ": " + n + (n == 1 ? " vote" : " votes"));
            }
        }
        if (seat == a.actingSeat && !r.cast.containsKey("caller")) {
            votes(out, "caller", g.name(card) + ": 1 vote");
        }
        if (g.edge == seat && !r.cast.containsKey("edge:" + seat)) {
            votes(out, "edge:" + seat, "burn the Edge: 1 vote");
        }
        // the caller's political action card is their 1 vote from such cards (p. 28)
        if (seat != a.actingSeat && !r.cast.containsKey("card:" + seat)) {
            Set<String> seen = new LinkedHashSet<>();
            for (int c : g.player(seat).zone(Zone.HAND)) {
                Ir.CardProgram p = g.registry.find(g.card(c).cardId).orElse(null);
                if (p != null && CardRegistry.is(p, CardType.POLITICAL_ACTION) && seen.add(p.name())) {
                    votes(out, "card:" + seat + ":" + c, "discard " + p.name() + ": 1 vote");
                }
            }
        }
        out.addAll(CardPlays.options(g, CardPlays.legal(g, seat, CardPlays.Window.POLLING)));
        out.addAll(Abilities.options(g, Abilities.legal(g, seat, Abilities.Window.POLLING)));
        return out;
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
        boolean inFavour = id.endsWith(":for");
        String source = id.substring(5, id.lastIndexOf(':'));
        ReferendumState r = g.referendum;
        if (source.startsWith("card:")) {
            // a political action card used for a vote is burned without regard to its text, and replaced (p. 28)
            String[] p = source.split(":");
            int c = Integer.parseInt(p[2]);
            g.log(g.seatName(q.seat()) + " discards " + g.name(c) + " for 1 vote");
            g.move(c, Zone.ASH_HEAP, g.card(c).owner);
            g.draw(q.seat());
            source = "card:" + p[1];
        } else if (source.startsWith("edge:")) {
            g.edge = -1; // burned: back to the central area, uncontrolled (p. 28)
        }
        r.cast.put(source, inFavour);
        g.log(g.seatName(q.seat()) + " casts " + chosen.label());
    }
}
