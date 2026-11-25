package com.github.enerccio.vtes.engine;

/**
 * One frame of the engine's explicit stack: a phase, an action, a combat, a card being played. The engine runs the top
 * task until it finishes, pushes children, or asks a question; so the whole game, including where it is inside an
 * action, is data that can be copied at any question (bots search from copies; docs/design.md, Agents).
 * <p>
 * Rule for subclasses: fields hold only immutable values (primitives, enums, strings, records, immutable lists), and
 * changes reassign them, so {@link #copy()} can be a shallow clone.
 */
public abstract class Task implements Cloneable {

    public sealed interface Step permits Done, Again, Ask {
    }

    /** Finished: pop it. A task that pushed children must return {@link #AGAIN}, never DONE. */
    public record Done() implements Step {
    }

    /** Run the top of the stack again (a child this task pushed, or this task in its next state). */
    public record Again() implements Step {
    }

    public record Ask(Question question) implements Step {
    }

    public static final Step DONE = new Done();
    public static final Step AGAIN = new Again();

    public static Step ask(Question q) {
        return new Ask(q);
    }

    protected abstract Step step(Game g);

    /** Receives the answer to the question this task asked last. */
    protected void answer(Game g, Question q, Question.Option chosen) {
        throw new IllegalStateException(getClass().getSimpleName() + " asked nothing");
    }

    final Task copy() {
        try {
            return (Task) super.clone();
        } catch (CloneNotSupportedException e) {
            throw new AssertionError(e);
        }
    }
}
