package com.github.enerccio.vtes.app.tournaments;

import com.github.enerccio.vtes.bots.event.Event;

import java.util.List;

/**
 * How far a tournament is; the seating and the standings follow from it.
 *
 * @param after   whom the person sits down after in the final, -1 while that is not said
 * @param out     the round whose game the person is out of, 0 for none: the bots play it to its end
 * @param problem why it was stopped, for people, or null
 * @param cleared its games were removed, the results are kept
 */
public record Progress(List<Event.Result> results, int after, int out, String problem, boolean cleared) {

    static final Progress NONE = new Progress(List.of(), -1, 0, null, false);

    public Progress {
        results = List.copyOf(results);
    }

    Progress stopped(String problem) {
        return new Progress(results, after, out, problem, cleared);
    }

    Progress withoutGames() {
        return new Progress(results, after, out, problem, true);
    }
}
