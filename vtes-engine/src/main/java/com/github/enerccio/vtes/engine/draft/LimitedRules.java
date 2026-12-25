package com.github.enerccio.vtes.engine.draft;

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

    /** For players who get so many cards each. */
    public static LimitedRules of(int cards) {
        int n = Math.max(1, Math.round(cards / (float) ProductPlan.BOOSTER));
        return new LimitedRules(n, Math.min(12, n), Math.min(40, 5 * n), n >= 8 ? 0 : RECURSIONS[n]);
    }
}
