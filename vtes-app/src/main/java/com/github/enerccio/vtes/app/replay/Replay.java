package com.github.enerccio.vtes.app.replay;

import java.util.List;

/**
 * A finished bot game, step by step. Step 0 is the table as dealt; each later step is a decision that wrote to the log,
 * with the table after it. Decisions that changed nothing visible in the log (passes, most "no block") are folded into
 * the next step that did.
 *
 * @param log     the whole game log
 * @param steps   in order; a step's log lines are {@code log[logFrom, logTo)}
 * @param answers the game's answers by option id: with the seed and the decks they replay it exactly
 * @param result  who won, or why it stopped
 */
public record Replay(long seed, List<String> deckNames, List<String> log, List<Step> steps, List<String> answers,
                     String scripts, String result) {

    /**
     * @param decision the answer that caused it ("Tremere: Bleed with Ayelech"), null for the start
     * @param answered how many of the game's answers were given by then
     */
    public record Step(int logFrom, int logTo, String decision, int answered, TableSnapshot table) {
    }

    public Replay {
        deckNames = List.copyOf(deckNames);
        log = List.copyOf(log);
        steps = List.copyOf(steps);
        answers = List.copyOf(answers);
    }
}
