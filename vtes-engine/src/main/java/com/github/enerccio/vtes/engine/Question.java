package com.github.enerccio.vtes.engine;

import java.util.List;

/**
 * A decision the engine asks one Methuselah, with every legal answer attached (the engine never decides for a
 * player). Answers are recorded by option id, so seed + answers replay the game.
 *
 * @param kind a stable name for the decision point (bots and tests key on it)
 * @param main a phase-level decision of the turn player ("what next in my minion phase"), as opposed to a response
 *             inside an action or a window
 */
public record Question(int seat, String kind, String prompt, List<Option> options, boolean main) {

    /**
     * @param pass the option that declines (pass, no block, end the phase); at most one per question
     */
    public record Option(String id, String label, boolean pass) {
        public static Option of(String id, String label) {
            return new Option(id, label, false);
        }

        public static Option pass(String label) {
            return new Option("pass", label, true);
        }
    }

    public Question {
        options = List.copyOf(options);
        if (options.isEmpty()) {
            throw new IllegalArgumentException("a question needs options: " + kind);
        }
    }

    public Option option(String id) {
        return options.stream().filter(o -> o.id().equals(id)).findFirst()
                .orElseThrow(() -> new IllegalArgumentException("no option " + id + " in " + this));
    }

    @Override
    public String toString() {
        StringBuilder b = new StringBuilder("seat ").append(seat).append(' ').append(kind).append(": ").append(prompt);
        for (Option o : options) {
            b.append("\n  - ").append(o.label()).append(" [").append(o.id()).append(o.pass() ? ", pass" : "").append(']');
        }
        return b.toString();
    }
}
