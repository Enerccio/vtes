package com.github.enerccio.vtes.bots.event;

import com.github.enerccio.vtes.bots.Tournament;
import com.github.enerccio.vtes.engine.Game;

import java.util.Arrays;
import java.util.List;
import java.util.stream.IntStream;

/** What a game of a tournament is worth (VEKN Tournament Rules 3.7). */
public final class Scores {

    /** By the place at the table; one of four has no third place (3.7.3). */
    private static final int[] FIVE = {60, 48, 36, 24, 12};
    private static final int[] FOUR = {60, 48, 24, 12};

    /**
     * What a seat got.
     *
     * @param win    a game win: at least 2 victory points and more than anyone else (3.7.1)
     * @param points tournament points, shared by those who are tied (3.7.3)
     */
    public record Score(double vp, boolean win, int points) {
    }

    private Scores() {
    }

    /**
     * The victory points of the seats of a game that is over or was ended at its time limit: half a point for each Methuselah still in then, and only half a point for
     * withdrawing (3.7.2). A game that broke off counts as ended there.
     */
    public static List<Double> points(Game g) {
        return Arrays.stream(Tournament.score(g, true, Tournament.Scoring.TOURNAMENT).vps()).boxed().toList();
    }

    /** The scores of a table by its seats' victory points. */
    public static List<Score> of(List<Double> vps) {
        int[] worth = vps.size() == 5 ? FIVE : FOUR;
        return vps.stream().map(vp -> {
            int better = (int) vps.stream().filter(o -> o > vp).count();
            int tied = (int) vps.stream().filter(o -> o.equals(vp)).count();
            return new Score(vp, vp >= 2 && better == 0 && tied == 1, IntStream.range(better, better + tied).map(i -> worth[i]).sum() / tied);
        }).toList();
    }
}
