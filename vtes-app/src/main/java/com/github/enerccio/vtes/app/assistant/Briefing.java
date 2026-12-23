package com.github.enerccio.vtes.app.assistant;

import com.github.enerccio.vtes.engine.CardRegistry;

import java.util.ArrayList;
import java.util.List;

/**
 * What a model is told when a person asks something. Every question is a conversation of its own for the model: the earlier questions
 * and answers stand in it as text, the latest ones only ({@link #TALK} characters), and nothing of what the tools told it then. So a
 * long conversation doesn't make a long prompt. The proposals and the tests stay known longer: they are what it is built on.
 */
final class Briefing {

    /** How much of the earlier questions and answers the model sees. */
    static final int TALK = 16_000;
    private static final int ANSWER = 4_000;
    private static final int PROPOSALS = 12;
    private static final int TESTS = 20;

    private Briefing() {
    }

    /** The first of the turns the model still sees. */
    static int from(Talk talk) {
        int size = 0;
        int i = talk.turns().size();
        while (i > 0 && (size += size(talk.turns().get(i - 1))) <= TALK) {
            i--;
        }
        return i;
    }

    private static int size(Talk.Turn t) {
        return t.question().length() + Math.min(ANSWER, t.answer().length());
    }

    static String question(Talk talk, Seen deck, String question, CardRegistry registry) {
        StringBuilder b = new StringBuilder();
        int from = from(talk);
        if (!talk.turns().isEmpty()) {
            b.append("THE CONVERSATION SO FAR").append(from > 0 ? " (" + from + " earlier questions are left out)" : "")
                    .append("\nWhat you looked up for these answers is gone, and the deck may have changed since: look up again what you need.");
            for (Talk.Turn t : talk.turns().subList(from, talk.turns().size())) {
                b.append("\n\nThe person asked:\n").append(Seen.quoted(t.question()));
                if (!t.answer().isBlank()) {
                    b.append("\nYou answered:\n").append(Seen.quoted(Seen.cut(t.answer(), ANSWER)));
                }
                if (t.failure() != null) {
                    b.append("\n(That answer broke off.)");
                }
            }
            b.append("\n\n");
        }
        if (!talk.proposals().isEmpty()) {
            b.append("THE CHANGES YOU PROPOSED\n");
            for (Talk.Proposal p : last(talk.proposals(), PROPOSALS)) {
                b.append("- change ").append(p.number()).append(": ").append(p.change().words(registry)).append(": ").append(switch (p.state()) {
                    case APPLIED -> "the person APPLIED it";
                    case DISCARDED -> "the person DISCARDED it: don't propose it again";
                    case OPEN -> "the person has not decided; it is NOT in the deck";
                }).append('\n');
            }
            b.append('\n');
        }
        if (!talk.tests().isEmpty()) {
            b.append("THE TESTS PLAYED IN THIS CONVERSATION\n");
            for (Talk.Tested t : last(talk.tests(), TESTS)) {
                b.append("- ").append(t.what()).append(" (").append(t.games()).append(" games): ").append(t.result())
                        .append(t.before().equals(deck.cards().fingerprint()) ? "" : " [the deck had other cards then]").append('\n');
            }
            b.append('\n');
        }
        if (talk.seen() != null) {
            List<String> changed = deck.cards().since(talk.seen(), registry);
            b.append(changed.isEmpty() ? "The deck has not changed since your last answer.\n\n"
                    : "THE DECK HAS CHANGED since your last answer (by an applied change, an undo or the person's own edit): " + String.join(", ", changed) + "\n\n");
        }
        return b.append("THE DECK NOW\n").append(deck.words(registry)).append("\n\nTHE PERSON'S NEW QUESTION\n").append(question).toString();
    }

    static String review(Seen deck, CardRegistry registry) {
        return "Review this deck, and hand your report in with submit_report.\n\nTHE DECK\n" + deck.words(registry);
    }

    private static <T> List<T> last(List<T> all, int n) {
        return new ArrayList<>(all.subList(Math.max(0, all.size() - n), all.size()));
    }
}
