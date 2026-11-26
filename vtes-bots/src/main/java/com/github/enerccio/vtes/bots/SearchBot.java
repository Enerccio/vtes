package com.github.enerccio.vtes.bots;

import com.github.enerccio.vtes.engine.Agent;
import com.github.enerccio.vtes.engine.Game;
import com.github.enerccio.vtes.engine.PlayerView;
import com.github.enerccio.vtes.engine.Question;

import java.util.List;
import java.util.Set;

/**
 * Layer 1 of the bot plan (docs/design.md, Bots): a shallow search over copied games. At the decisions that shape a
 * turn (minion phase actions, master cards, blocks) it tries every option on a few samples of the game as its player
 * could imagine it ({@link PlayerView#sample}: hidden cards dealt again at random), plays each sample on with
 * {@link RuleBot}s for every seat to the end of the next turn, and keeps the option whose positions score best on
 * average ({@link Evaluation}). Every option sees the same samples, so they are compared on equal luck. Other
 * decisions go to its own RuleBot. Deterministic: the samples' seeds come from its seed and a count of its searches.
 */
public final class SearchBot implements Agent {

    static final Set<String> SEARCHED = Set.of("minion.action", "master", "action.block");

    private final long seed;
    private final int samples;
    private final RuleBot rules;
    private long searches;

    /** @param samples how many sampled games each option is played on */
    public SearchBot(long seed, int samples) {
        this.seed = seed;
        this.samples = samples;
        this.rules = new RuleBot(seed);
    }

    @Override
    public String choose(PlayerView v, Question q) {
        if (!SEARCHED.contains(q.kind()) || q.options().size() < 2) {
            return rules.choose(v, q);
        }
        rules.observe(v);
        // what the rule bot would never do again (a block already attempted this action) is not searched: a search
        // that finds the same failed block best each time would try it for ever (Rulebook p. 25: as often as wished)
        List<Question.Option> options = q.options().stream().filter(o -> !rules.excluded(v, q, o)).toList();
        if (options.size() < 2) {
            Question.Option only = options.isEmpty() ? q.options().getFirst() : options.getFirst();
            rules.record(v, q, only);
            return only.id();
        }
        long search = searches++;
        double[] total = new double[options.size()];
        for (int k = 0; k < samples; k++) {
            long s = mix(seed, search, k);
            for (int i = 0; i < total.length; i++) {
                Game g = v.sample(s);
                g.answer(options.get(i).id());
                total[i] += rollout(g, s, v.turnNumber() + 1, v.seat());
            }
        }
        int best = 0;
        for (int i = 1; i < total.length; i++) {
            if (total[i] > total[best]) {
                best = i;
            }
        }
        rules.record(v, q, options.get(best));
        return options.get(best).id();
    }

    /** Plays the sample on with rule bots to the end of turn {@code lastTurn}, and scores it for {@code seat}. */
    private static double rollout(Game g, long s, int lastTurn, int seat) {
        g.turnLimit(lastTurn);
        int n = g.players().size();
        Agent[] bots = new Agent[n];
        for (int i = 0; i < n; i++) {
            bots[i] = new RuleBot(s * 31 + i);
        }
        g.play(x -> bots[x], 20_000);
        return Evaluation.score(g, seat);
    }

    private static long mix(long seed, long search, int k) {
        long z = seed * 0x9E3779B97F4A7C15L + search * 0xBF58476D1CE4E5B9L + k * 0x94D049BB133111EBL;
        return z ^ (z >>> 31);
    }
}
