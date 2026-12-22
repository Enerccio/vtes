package com.github.enerccio.vtes.bots.llm;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * What a seat remembers of the game, told to the model with every question instead of the conversation so far: a summary of
 * each earlier cycle (from the start of one of its turns to the start of the next), and this cycle's public log with the
 * seat's own decisions and reasons where they were made. Answers that changed nothing are left out: a run of "pass" teaches a
 * model to pass.
 */
public final class Story {

    private static final int SUMMARIES = 3;
    /** How many lines are left out at a time when there are more. */
    private static final int STEP = 40;
    private static final int LINES = 260;
    /** Windows of the others' plays, asked all the time: a pass there is no news. */
    private static final Set<String> WINDOWS = Set.of("card.as_played", "action.announced", "action.reactions", "action.modifiers",
            "action.after", "action.blocked", "action.would_succeed", "block.stealth", "block.intercept", "combat.prevent",
            "referendum.before", "referendum.before_votes", "bargain.offer");

    private final List<String> summaries = new ArrayList<>();
    private final List<String> cycle = new ArrayList<>();
    private boolean decided;
    private int from;

    /** The public log since the last call. */
    public void log(List<String> lines) {
        cycle.addAll(lines);
    }

    /** A decision of the seat's: {@code reason} is empty for one made without the model. */
    public void decision(String kind, String option, boolean pass, String reason) {
        if (pass && (WINDOWS.contains(kind) || reason.isEmpty())) {
            return;
        }
        decided = true;
        cycle.add("  > You (" + kind + "): " + option + (reason.isEmpty() ? "" : ". " + reason));
    }

    /** Whether there is a cycle to sum up. */
    public boolean told() {
        return decided;
    }

    /** The cycle under way is over: {@code writer} sums it up; without one, or when it fails, the own decisions stand for it. */
    public void nextCycle(int turn, DeckNotes.Writer writer, String system) {
        String summary = null;
        if (writer != null && decided) {
            try {
                summary = writer.write(system, text()).strip();
            } catch (LlmClient.LlmException e) {
                summary = null; // the decisions below will do
            }
        }
        if (summary == null || summary.isEmpty()) {
            List<String> own = cycle.stream().filter(l -> l.startsWith("  > ")).map(l -> l.substring(4)).toList();
            summary = String.join("\n", own.subList(Math.max(0, own.size() - 8), own.size()));
        }
        if (!summary.isEmpty()) {
            summaries.add("Turns " + from + " to " + (turn - 1) + ": " + (summary.length() > 1200 ? summary.substring(0, 1200) : summary));
            if (summaries.size() > SUMMARIES) {
                summaries.removeFirst();
            }
        }
        cycle.clear();
        decided = false;
        from = turn;
    }

    public void begin(int turn) {
        from = turn;
    }

    public List<String> summaries() {
        return List.copyOf(summaries);
    }

    public String text() {
        StringBuilder b = new StringBuilder();
        if (!summaries.isEmpty()) {
            b.append("EARLIER, AS YOU SUMMED IT UP\n").append(String.join("\n\n", summaries)).append("\n\n");
        }
        b.append("SINCE YOUR LAST TURN BEGAN (your own decisions are marked >)\n");
        if (cycle.isEmpty()) {
            b.append("nothing yet");
        }
        // left out many at a time, not one with every new line: what comes before the end stays the same, for a prompt cache
        int out = cycle.size() <= LINES ? 0 : (cycle.size() - LINES + STEP - 1) / STEP * STEP;
        if (out > 0) {
            b.append("(").append(out).append(" earlier lines: get_log)\n");
        }
        return b.append(String.join("\n", cycle.subList(out, cycle.size()))).toString();
    }
}
