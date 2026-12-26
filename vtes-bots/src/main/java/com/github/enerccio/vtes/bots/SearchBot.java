package com.github.enerccio.vtes.bots;

import com.github.enerccio.vtes.engine.ActionState;
import com.github.enerccio.vtes.engine.Agent;
import com.github.enerccio.vtes.engine.Game;
import com.github.enerccio.vtes.engine.GameStopped;
import com.github.enerccio.vtes.engine.NotPossible;
import com.github.enerccio.vtes.engine.PlayerView;
import com.github.enerccio.vtes.engine.Question;

import java.util.List;
import java.util.Set;

/**
 * Layer 1 of the bot plan (docs/design.md, Bots): a shallow search over copied games. At a decision it searches, it
 * tries every option on a few samples of the game as its player could imagine it ({@link PlayerView#sample}: hidden
 * cards dealt again at random), plays each sample on with {@link RuleBot}s for every seat, and keeps the option whose
 * positions score best on average ({@link Evaluation}). Every option sees the same samples, so they are compared on
 * equal luck; one that is not possible in a sample, because the hidden cards lie otherwise there, is scored by the others, and when that is so in all of them the RuleBot decides. Other decisions go to its own RuleBot. Deterministic: the samples' seeds come from its seed and a count of
 * its searches.
 * <p>
 * Two horizons, by question kind ({@link Config}): the decisions that shape a turn (minion phase actions, master cards)
 * are played on to the end of the next turn; the small decisions inside an action (votes, blocks, strikes, modifiers and
 * reactions) only until that action is over (the lookahead), which is far cheaper and settles them.
 */
public final class SearchBot implements Agent {

    /** Decisions played on to the end of the next turn. */
    public static final Set<String> TURN = Set.of("minion.action", "master", "action.block");
    /** Decisions inside an action, played on until it is over: every kind the lookahead may take. */
    public static final Set<String> ACTION = Set.of("action.block", "referendum.polling", "combat.strike",
            "combat.maneuver", "combat.press", "combat.prevent", "action.modifiers", "action.reactions", "action.announced",
            "action.blocked", "action.after", "block.stealth", "block.intercept", "effect.choose", "effect.may",
            "effect.either", "play.target", "action.target", "torpor.diablerie");

    /**
     * What it searches.
     *
     * @param samples    how many sampled games each option is played on
     * @param turn       question kinds played on to the end of the next turn
     * @param action     question kinds asked during an action, played on until the action is over; a kind in both
     *                   uses the turn horizon
     * @param prey       the prey's weight in the score ({@link Evaluation#of(Game, int, double)}), 0 for the mean
     * @param evaluation how positions are scored
     * @param plans      deck plans: its own rule bot, and its own seat's in the rollouts, play to its deck's plan
     */
    public record Config(int samples, Set<String> turn, Set<String> action, double prey, Evaluation evaluation,
                         DeckPlan.Library plans) {

        public Config(int samples, Set<String> turn, Set<String> action, double prey) {
            this(samples, turn, action, prey, Evaluation.DEFAULT);
        }

        public Config(int samples, Set<String> turn, Set<String> action, double prey, Evaluation evaluation) {
            this(samples, turn, action, prey, evaluation, DeckPlan.Library.NONE);
        }

        /** The first search: turn decisions only. */
        public static Config turnOnly(int samples) {
            return new Config(samples, TURN, Set.of(), 0);
        }

        /** The lookahead alone: the rule bot's turn, the action's decisions searched. */
        public static Config lookahead(int samples, Set<String> kinds) {
            return new Config(samples, Set.of(), kinds, 0);
        }

        public Config withPrey(double weight) {
            return new Config(samples, turn, action, weight, evaluation, plans);
        }

        public Config with(Evaluation e) {
            return new Config(samples, turn, action, prey, e, plans);
        }

        public Config with(DeckPlan.Library p) {
            return new Config(samples, turn, action, prey, evaluation, p);
        }
    }

    /** Questions a rollout to the end of an action may take at most, in case an action never ends. */
    static final int ACTION_ROLLOUT = 5_000;
    /** The score of an option that stops the sampled game ({@link GameStopped}): worse than any position. */
    private static final double WORTHLESS = -1e9;
    /** Sampled games stopped before the bot searches no more in this game: each took as much work as a game may. */
    static final int STOPPED = 12;

    private final long seed;
    private final Config config;
    private final RuleBot rules;
    private long searches;
    /** Sampled games that stopped so far. */
    int stopped;
    /** The last sampled game that broke off by an error of the engine, null when none did: for tests, the bot goes on without that sample. */
    RuntimeException failure;

    /** @param samples how many sampled games each option is played on */
    public SearchBot(long seed, int samples) {
        this(seed, Config.turnOnly(samples));
    }

    public SearchBot(long seed, Config config) {
        this.seed = seed;
        this.config = config;
        this.rules = new RuleBot(seed, RuleBot.Params.DEFAULT, config.plans());
    }

    @Override
    public String choose(PlayerView v, Question q) {
        boolean turn = config.turn().contains(q.kind());
        boolean action = !turn && config.action().contains(q.kind()) && v.action() != null;
        if (!turn && !action || q.options().size() < 2 || stopped >= STOPPED) {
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
        int[] played = new int[options.size()];
        for (int k = 0; k < config.samples(); k++) {
            long s = mix(seed, search, k);
            for (int i = 0; i < total.length; i++) {
                if (total[i] <= WORTHLESS / 2) {
                    continue;
                }
                Game g = v.sample(s);
                int actionId = g.action() == null ? -1 : g.action().id();
                try {
                    g.answer(options.get(i).id());
                    total[i] += turn ? rollout(g, s, v.turnNumber() + 1, v.seat())
                            : actionRollout(g, s, actionId, v.turnNumber(), v.seat());
                    played[i]++;
                } catch (NotPossible e) {
                    // not in this sample
                } catch (GameStopped e) {
                    total[i] = WORTHLESS + g.answers().size(); // of several such lines, the one that lasts longest
                    played[i] = 1;
                    stopped++;
                } catch (RuntimeException e) {
                    failure = e; // a sample is no game that anybody plays: it must not end the one that is
                }
            }
        }
        int best = -1;
        for (int i = 0; i < total.length; i++) {
            if (played[i] > 0 && (best < 0 || total[i] / played[i] > total[best] / played[best])) {
                best = i;
            }
        }
        if (best < 0) {
            return rules.choose(v, q);
        }
        rules.record(v, q, options.get(best));
        return options.get(best).id();
    }

    /** Plays the sample on with rule bots to the end of turn {@code lastTurn}, and scores it for {@code seat}. */
    private double rollout(Game g, long s, int lastTurn, int seat) {
        // the game's own time limit (a tournament round's) may come first: then the rollout ends with the game
        int limit = g.turnLimit();
        boolean timeUp = limit > 0 && limit <= lastTurn;
        g.turnLimit(timeUp ? limit : lastTurn);
        Agent[] bots = bots(g, s, seat);
        g.play(x -> bots[x], 20_000);
        return config.evaluation().of(g, seat, config.prey(), timeUp && !g.over());
    }

    /**
     * Plays the sample on with rule bots until the action {@code actionId} is over (no action, another one, or another
     * turn), and scores it for {@code seat}.
     */
    private double actionRollout(Game g, long s, int actionId, int turn, int seat) {
        Agent[] bots = bots(g, s, seat);
        for (int i = 0; i < ACTION_ROLLOUT; i++) {
            Question q = g.next();
            ActionState a = g.action();
            if (q == null || a == null || a.id() != actionId || g.turnNumber() != turn) {
                break;
            }
            g.answer(bots[q.seat()].choose(g.view(q.seat()), q));
        }
        return config.evaluation().of(g, seat, config.prey());
    }

    /** Rule bots for every seat of a rollout, the searching seat's playing to its plan. */
    private Agent[] bots(Game g, long s, int seat) {
        int n = g.players().size();
        Agent[] bots = new Agent[n];
        for (int i = 0; i < n; i++) {
            bots[i] = new RuleBot(s * 31 + i, RuleBot.Params.DEFAULT, i == seat ? config.plans() : DeckPlan.Library.NONE);
        }
        return bots;
    }

    private static long mix(long seed, long search, int k) {
        long z = seed * 0x9E3779B97F4A7C15L + search * 0xBF58476D1CE4E5B9L + k * 0x94D049BB133111EBL;
        return z ^ (z >>> 31);
    }
}
