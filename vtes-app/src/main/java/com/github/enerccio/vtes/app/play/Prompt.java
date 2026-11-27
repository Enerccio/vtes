package com.github.enerccio.vtes.app.play;

import com.github.enerccio.vtes.app.replay.TableSnapshot;

import java.util.List;
import java.util.Map;

/**
 * What the table asks the player now, as the table canvas shows it: the engine's question with every option tied to the
 * cards it is about, so the canvas can highlight those cards and write the options on them.
 *
 * @param seq     the question's number, so an answer to an older one (a double click, a timer that ran late) is ignored
 * @param mode    how much the game waits for the answer
 * @param passId  the option that declines (pass, no block, end the phase), null when there is none
 * @param graceMs for a {@link Mode#WINDOW}: how long the table waits before it passes for the player (0: it waits)
 */
public record Prompt(int seq, Mode mode, String text, String passId, String passLabel, int graceMs, List<Choice> choices) {

    /**
     * {@code MANDATORY}: there is no way to decline, the game waits (a forced hunt, a target, a block's cost...).
     * {@code TURN}: the player's own phase: the game waits, but nothing is required; the next phase is one click away,
     * and a play of a later phase passes the rest of this one. {@code DECISION}: a response the game waits for with an
     * explicit decline (to block or not, the votes, the strike). {@code WINDOW}: an optional play the game does not wait
     * for: the options flash lightly, and when nothing is chosen in the grace time the table passes.
     */
    public enum Mode {
        MANDATORY, TURN, DECISION, WINDOW
    }

    /**
     * An option of the question.
     *
     * @param later  a play of a later phase of the player's own turn (passing this phase first), not an option of this
     *               question; {@code phase} names that phase
     * @param anchor "edge" for the options that sit on the Edge, null otherwise
     * @param cards  the cards (iids) the option is about, the main one first; none when it is not about a card on the
     *               table (it is then a button of the bar)
     * @param texts  what the option is called on each of those cards
     */
    public record Choice(String id, String label, boolean later, String phase, String anchor, List<Integer> cards,
                         Map<Integer, String> texts) {
    }

    public String toJson() {
        StringBuilder b = new StringBuilder("{\"seq\":").append(seq).append(",\"mode\":");
        TableSnapshot.str(b, mode.name().toLowerCase());
        b.append(",\"text\":");
        TableSnapshot.str(b, text);
        b.append(",\"passId\":");
        TableSnapshot.str(b, passId);
        b.append(",\"passLabel\":");
        TableSnapshot.str(b, passLabel);
        b.append(",\"graceMs\":").append(graceMs).append(",\"choices\":[");
        for (int i = 0; i < choices.size(); i++) {
            Choice c = choices.get(i);
            b.append(i == 0 ? "" : ",").append("{\"id\":");
            TableSnapshot.str(b, c.id());
            b.append(",\"label\":");
            TableSnapshot.str(b, c.label());
            b.append(",\"later\":").append(c.later()).append(",\"phase\":");
            TableSnapshot.str(b, c.phase());
            b.append(",\"anchor\":");
            TableSnapshot.str(b, c.anchor());
            b.append(",\"cards\":").append(c.cards()).append(",\"texts\":{");
            boolean first = true;
            for (Map.Entry<Integer, String> e : c.texts().entrySet()) {
                b.append(first ? "" : ",").append('"').append(e.getKey()).append("\":");
                TableSnapshot.str(b, e.getValue());
                first = false;
            }
            b.append("}}");
        }
        return b.append("]}").toString();
    }
}
