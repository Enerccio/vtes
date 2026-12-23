package com.github.enerccio.vtes.app.assistant;

import com.github.enerccio.vtes.app.decks.Cards;
import com.github.enerccio.vtes.bots.TrialReport;

import java.util.ArrayList;
import java.util.List;
import java.util.function.UnaryOperator;

/**
 * A conversation about a deck as it is kept: the questions with their answers, the changes that were proposed in it and the tests
 * that were played for it. What the tools told the model is not kept.
 *
 * @param seen the deck's cards when the last answer was finished, by which the next question says what the person changed since; null before
 */
public record Talk(List<Turn> turns, List<Proposal> proposals, List<Tested> tests, Cards seen) {

    public static final Talk EMPTY = new Talk(List.of(), List.of(), List.of(), null);

    /**
     * A question and what came of it.
     *
     * @param version the version of the deck it was asked about, 0 for a bundled deck
     * @param steps   what was looked up, in words
     * @param answer  in Markdown; empty when there is none
     * @param failure why there is none, or why it breaks off; null otherwise
     * @param tokens  read and written for it, all calls of the model together
     * @param at      when it was answered, in milliseconds
     */
    public record Turn(String question, int version, List<String> steps, String answer, String failure, String model, long tokens, long at) {
        public Turn {
            steps = List.copyOf(steps);
        }
    }

    public enum State { OPEN, APPLIED, DISCARDED }

    /**
     * A change the model proposed. The person applies it, or not.
     *
     * @param number   from 1
     * @param turn     the index of the turn it belongs to
     * @param problems what is illegal about the deck with it, as it was then
     */
    public record Proposal(int number, int turn, Change change, String reason, List<String> problems, State state) {
        public Proposal {
            problems = List.copyOf(problems);
        }

        Proposal as(State s) {
            return new Proposal(number, turn, change, reason, problems, s);
        }
    }

    /**
     * A test that was played for the conversation.
     *
     * @param what    the change in words, or "the deck as it is"
     * @param change  null for a test of the deck alone
     * @param games   that were played, both sides of a pair counted
     * @param verdict what the test of a change allows to say; null for a test of the deck alone
     * @param result  in words, short
     * @param before  the fingerprint of the cards the deck had, {@code after} of those with the change; null for a test of the deck alone
     */
    public record Tested(int turn, String what, Change change, int games, TrialReport.Verdict verdict, String result, String before, String after) {
    }

    public Talk {
        turns = List.copyOf(turns);
        proposals = List.copyOf(proposals);
        tests = List.copyOf(tests);
    }

    /** The games of all its tests. */
    public int played() {
        return tests.stream().mapToInt(Tested::games).sum();
    }

    Talk with(Turn turn, Cards seen) {
        return new Talk(plus(turns, turn), proposals, tests, seen);
    }

    Talk with(Proposal p) {
        return new Talk(turns, plus(proposals, p), tests, seen);
    }

    Talk with(Tested t) {
        return new Talk(turns, proposals, plus(tests, t), seen);
    }

    Talk with(int proposal, UnaryOperator<Proposal> change) {
        return new Talk(turns, proposals.stream().map(p -> p.number() == proposal ? change.apply(p) : p).toList(), tests, seen);
    }

    private static <T> List<T> plus(List<T> list, T last) {
        List<T> out = new ArrayList<>(list);
        out.add(last);
        return out;
    }
}
