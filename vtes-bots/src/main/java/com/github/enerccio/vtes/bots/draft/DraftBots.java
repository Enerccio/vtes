package com.github.enerccio.vtes.bots.draft;

import com.github.enerccio.vtes.bots.event.Seatings;
import com.github.enerccio.vtes.engine.CardRegistry;
import com.github.enerccio.vtes.engine.Deck;
import com.github.enerccio.vtes.engine.draft.Draft;
import com.github.enerccio.vtes.engine.draft.LimitedRules;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.function.IntPredicate;

/**
 * The computer players of a draft with people: they pick when a pack lies in front of them ({@link Drafter}) and build their decks ({@link DeckMaker}). What each takes depends on nothing but
 * its own cards, its pack and the seed. Not for several threads.
 */
public final class DraftBots {

    /** The players of a draft at a single table of four, which a tournament doesn't have. */
    public static final int LEAST = 4;

    private final Drafter drafter;
    private final DeckMaker maker;
    private final LimitedRules rules;
    private final long seed;

    /**
     * @param registry the cards as they are played: with draft effects when these can be used
     * @param expected the cards of the product by how many of them are to be expected in what is opened
     * @param cards    how many each player gets
     */
    public DraftBots(CardRegistry registry, Map<Integer, Double> expected, int cards, long seed) {
        CardFit fit = new CardFit(registry);
        this.drafter = new Drafter(fit, expected, cards);
        this.maker = new DeckMaker(fit);
        this.rules = LimitedRules.of(cards);
        this.seed = seed;
    }

    public LimitedRules rules() {
        return rules;
    }

    /** Who drafts together, in the order they sit: the tables of the first round of the tournament with that seed (VEKN tournament rules 7.5.1). */
    public static List<List<Integer>> pods(int players, long seed) {
        return Seatings.next(players, List.of(), seed);
    }

    /** What a computer player would take. */
    public int pick(Draft draft, int seat) {
        return drafter.pick(draft.picks(seat), draft.pack(seat), ProductRuns.STEADY_NOISE, seed * 31 + seat);
    }

    /** All computer players pick until each of them waits for a person, or the draft is over. */
    public void pick(Draft draft, IntPredicate bot) {
        boolean more = true;
        while (more) {
            more = false;
            for (int s = 0; s < draft.seats(); s++) {
                if (bot.test(s) && !draft.pack(s).isEmpty()) {
                    draft.pick(s, pick(draft, s));
                    more = true;
                }
            }
        }
    }

    /** The deck a computer player builds of these cards. */
    public Deck deck(String name, Collection<Integer> pool) {
        return maker.build(name, pool, rules);
    }
}
