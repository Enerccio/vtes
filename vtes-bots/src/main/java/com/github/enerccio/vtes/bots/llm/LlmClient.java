package com.github.enerccio.vtes.bots.llm;

/**
 * Carries a question to a model that has the seat's {@link PlayerTools}. The model answers through the tool
 * {@code answer}; what it writes besides is of no use to the game.
 */
public interface LlmClient extends AutoCloseable {

    /**
     * Sends a message and waits until the model has answered the question or is done with it.
     *
     * @throws LlmException if the model could not be reached, ran out of time or of its allowance
     */
    void ask(String message);

    /** Told what the model writes in words, piece by piece while it writes, on a thread of the client. It must not take long. */
    interface Listener {

        /** The model begins a text; it may write several, with calls of its tools between them. */
        void begins();

        void writes(String piece);
    }

    /** Has the words of the model told to a listener: they are the answer where there is no game. */
    default void listen(Listener listener) {
    }

    /** Forgets the conversation so far: the next message starts a new one. */
    void reset();

    Usage usage();

    @Override
    void close();

    /**
     * What the seat has used up.
     *
     * @param messages questions asked
     * @param calls    calls of the model they took
     * @param input    tokens read that no cache held or was to hold, over all calls
     * @param written  tokens written to the cache
     * @param cached   tokens read from it
     * @param output   tokens written by the model, its thinking among them
     */
    record Usage(int messages, int calls, long input, long written, long cached, long output, long millis) {
        public static final Usage NONE = new Usage(0, 0, 0, 0, 0, 0, 0);

        public Usage plus(Usage o) {
            return new Usage(messages + o.messages, calls + o.calls, input + o.input, written + o.written, cached + o.cached,
                    output + o.output, millis + o.millis);
        }
    }

    /** @see #ask */
    final class LlmException extends RuntimeException {
        /** Asking again will not help for now: not installed, not logged in, or the allowance is used up. */
        private final boolean lasting;

        public LlmException(String message, boolean lasting, Throwable cause) {
            super(message, cause);
            this.lasting = lasting;
        }

        public boolean lasting() {
            return lasting;
        }
    }
}
