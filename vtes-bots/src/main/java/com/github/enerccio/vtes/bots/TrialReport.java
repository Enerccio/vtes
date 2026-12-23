package com.github.enerccio.vtes.bots;

import java.util.List;

/**
 * What a {@link DeckTrial} found: plain numbers, also of a trial that still goes on or was stopped. They are of the first
 * {@code games} games of those asked for, whichever threads finished them, so a stopped trial says the same as a shorter one.
 *
 * @param asked      how many games the trial was to play (with two versions: pairs of games)
 * @param games      how many of them the numbers are of
 * @param failed     how many more broke off with an error of the engine; they are in no number
 * @param errors     the first of these errors, with what it takes to play the game again
 * @param tested     how the deck did
 * @param other      how the other version did at the same tables, null without one
 * @param difference {@code tested} less {@code other}, null without one
 */
public record TrialReport(int asked, int games, int failed, List<String> errors, Result tested, Result other, Difference difference) {

    /** The mean of a number over the games and its standard error. */
    public record Mean(double value, double error) {

        /** The half width of the 95% interval. */
        public double margin() {
            return 1.96 * error;
        }
    }

    /**
     * How one deck did.
     *
     * @param vp          its victory points a game (Tournament Rules 3.7: 1/2 for being in at the time limit)
     * @param wins        the share of games it won: at least 2 victory points and more than anyone else
     * @param averageVp   the victory points of an average seat at these tables
     * @param averageWins the share of games an average seat won
     * @param rounds      round by round, the first one first; a round is as many turns as there are seats, whoever is still in
     * @param endings     how the games ended for it
     * @param crypt       its crypt cards, the one that came into play most often first
     * @param library     its library cards, the one most often left unplayed first
     * @param firstMinion the round its first minion came into play, on average; 0 when none ever did
     * @param drawn       the library cards that came to its hand in a game
     * @param played      those of them it played
     */
    public record Result(Mean vp, Mean wins, double averageVp, double averageWins, List<Round> rounds, Endings endings,
                         List<CryptUse> crypt, List<LibraryUse> library, double firstMinion, double drawn, double played) {
    }

    /**
     * A round of the games.
     *
     * @param in      the games the deck was still playing at the end of it
     * @param made    the Methuselahs it ousted during it, over all games
     * @param ousted  the games it was ousted in during it
     * @param pool    its pool at the end of the round, the mean over the games it was still playing
     * @param low     a quarter of these games had this pool or less
     * @param high    a quarter of them had this pool or more
     * @param others  the mean pool of the others still in, in the same games
     */
    public record Round(int round, int in, int made, int ousted, double pool, double low, double high, double others) {
    }

    /**
     * How the games ended for the deck; the numbers add up to the games.
     *
     * @param last      it was the last one in
     * @param time      still in at the time limit
     * @param ousted    ousted
     * @param withdrawn withdrew
     * @param stuck     the game asked questions without end and was broken off
     */
    public record Endings(int last, int time, int ousted, int withdrawn, int stuck) {
    }

    /**
     * What became of a crypt card.
     *
     * @param copies in the deck
     * @param drawn  the games it was drawn in
     * @param played the games it came into play in
     * @param round  the round it did, on average; 0 when it never did
     */
    public record CryptUse(int card, int copies, int drawn, int played, double round) {
    }

    /**
     * What became of a library card, copy by copy over all games.
     *
     * @param copies    in the deck
     * @param drawn     that came to the hand
     * @param played    that were played
     * @param discarded that were discarded, or lost from the hand some other way
     * @param kept      that were still in the hand at the end
     * @param held      the rounds a copy lay in the hand, on average
     */
    public record LibraryUse(int card, int copies, int drawn, int played, int discarded, int kept, double held) {

        /** The share of the drawn copies that were never played. */
        public double unplayed() {
            return drawn == 0 ? 0 : 1 - (double) played / drawn;
        }
    }

    /** What the comparison of two versions allows to say. */
    public enum Verdict {
        /** Every game went the same way. */
        SAME,
        /** More victory points than the other version, by more than chance explains. */
        BETTER,
        WORSE,
        /** The difference is no larger than chance makes it. */
        TOO_SMALL,
        /** Too few games to say anything. */
        TOO_FEW
    }

    /**
     * Two versions of a deck at the same tables, game by game.
     *
     * @param vp       the difference in victory points, with the error of the paired difference
     * @param wins     the difference in the share of games won, likewise
     * @param unpaired the error the difference in victory points would have if the two had played different games
     * @param same     the games that went the same way for both
     */
    public record Difference(Mean vp, Mean wins, double unpaired, int same, int games) {

        /** Fewer pairs, or fewer that went differently, are not enough for the error to mean anything. */
        static final int LEAST = 30;
        static final int LEAST_DIFFERENT = 10;

        public Verdict verdict() {
            return games > 0 && same == games ? Verdict.SAME
                    : games < LEAST || games - same < LEAST_DIFFERENT ? Verdict.TOO_FEW
                    : Math.abs(vp.value) <= vp.margin() ? Verdict.TOO_SMALL
                    : vp.value > 0 ? Verdict.BETTER : Verdict.WORSE;
        }

        /** The pairs of games to find a difference of so many victory points with, four times out of five; 0 when it can't be told. */
        public int needed(double difference) {
            return games < LEAST ? 0 : TrialReport.needed(vp.error * Math.sqrt(games), difference);
        }
    }

    /** The games it takes to find a difference four times out of five (at 95%), for a number that varies so much from game to game. */
    static int needed(double deviation, double difference) {
        double z = 1.96 + 0.84;
        return (int) Math.ceil(z * z * deviation * deviation / (difference * difference));
    }
}
