package com.github.enerccio.vtes.engine.draft;

import com.github.enerccio.vtes.engine.Deck;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.stream.Stream;

/**
 * The least numbers of a deck in limited play (VEKN tournament rules 7.2.1 and 7.2.2), by the cards each player gets.
 *
 * @param boosters   the cards counted in boosters of 11
 * @param recursions how often a player may shuffle the ash heap's library cards into the library
 */
public record LimitedRules(int boosters, int crypt, int library, int recursions) {

    /** At most so many library cards. */
    public static final int MOST_LIBRARY = 90;
    private static final int[] RECURSIONS = {11, 11, 5, 3, 2, 1, 1, 1};

    /** Why a deck is not one for limited play: {@code pool} is what its player drafted and was given. The crypt may be of any groups. Empty for a legal one. */
    public List<String> check(Deck deck, Collection<Integer> pool) {
        List<String> out = new ArrayList<>();
        if (deck.crypt().size() < crypt) {
            out.add("The crypt has " + deck.crypt().size() + " cards, it needs at least " + crypt + ".");
        }
        if (deck.library().size() < library || deck.library().size() > MOST_LIBRARY) {
            out.add("The library has " + deck.library().size() + " cards, it needs " + library + " to " + MOST_LIBRARY + ".");
        }
        List<Integer> left = new ArrayList<>(pool);
        long more = Stream.concat(deck.crypt().stream(), deck.library().stream()).filter(c -> !left.remove(c)).count();
        if (more > 0) {
            out.add(more + (more == 1 ? " card is" : " cards are") + " not among those drafted.");
        }
        return out;
    }

    /** For players who get so many cards each. */
    public static LimitedRules of(int cards) {
        int n = Math.max(1, Math.round(cards / (float) ProductPlan.BOOSTER));
        return new LimitedRules(n, Math.min(12, n), Math.min(40, 5 * n), n >= 8 ? 0 : RECURSIONS[n]);
    }
}
