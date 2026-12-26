package com.github.enerccio.vtes.app.tournaments;

import com.github.enerccio.vtes.bots.event.Event;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

/**
 * How far a tournament is; the seating and the standings follow from it.
 *
 * @param after   whom the person sits down after in the final, -1 while that is not said; of one person alone
 * @param out     the round whose game the person is out of, 0 for none: the bots play it to its end; of one person alone
 * @param problem why it was stopped, for people, or null
 * @param cleared its games were removed, the results are kept
 * @param gone    of several people: the players for whom a bot plays from now on
 * @param afters  of several people: whom each player sits down after in the final, for those who have said it
 * @param drawn   of several people: the players whose place in the final is drawn because they didn't say it in time
 */
public record Progress(List<Event.Result> results, int after, int out, String problem, boolean cleared, Set<Integer> gone, Map<Integer, Integer> afters, Set<Integer> drawn) {

    static final Progress NONE = new Progress(List.of(), -1, 0, null, false);

    public Progress {
        results = List.copyOf(results);
        gone = gone == null ? Set.of() : java.util.Collections.unmodifiableSet(new TreeSet<>(gone));
        afters = afters == null ? Map.of() : java.util.Collections.unmodifiableMap(new TreeMap<>(afters));
        drawn = drawn == null ? Set.of() : java.util.Collections.unmodifiableSet(new TreeSet<>(drawn));
    }

    Progress(List<Event.Result> results, int after, int out, String problem, boolean cleared) {
        this(results, after, out, problem, cleared, null, null, null);
    }

    Progress stopped(String problem) {
        return new Progress(results, after, out, problem, cleared, gone, afters, drawn);
    }

    Progress withoutGames() {
        return new Progress(results, after, out, problem, true, gone, afters, drawn);
    }
}
