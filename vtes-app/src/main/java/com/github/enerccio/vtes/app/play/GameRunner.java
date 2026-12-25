package com.github.enerccio.vtes.app.play;

import com.github.enerccio.vtes.app.players.Learning;
import com.github.enerccio.vtes.app.players.Seated;
import com.github.enerccio.vtes.app.replay.Bot;
import com.github.enerccio.vtes.app.replay.CardLibrary;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.BiConsumer;
import java.util.function.BooleanSupplier;

/**
 * Plays a {@link LiveGame} in the background, for a game with models at the table (a decision takes seconds) and for an
 * automatic one (watched as it goes): one thread plays it, step by step, and tells the page after each. It rests while the
 * person is asked, {@link #answer} sets it going again. With several people at the table everything they do comes here, one after the other. Pausing holds the game before its next step.
 */
public final class GameRunner implements AutoCloseable {

    private static final Logger log = LoggerFactory.getLogger(GameRunner.class);

    private final LiveGame game;
    private final CardLibrary library;
    private final Runnable changed;
    private final ExecutorService thread = Executors.newSingleThreadExecutor(Thread.ofVirtual().name("vtes-game-", 0).factory());
    private final Object gate = new Object();
    private boolean paused;
    private long pauseMs;
    private volatile boolean closed;
    private volatile String failure;
    private Remember remember = g -> { };

    /** Has the players of a finished game learn from it. */
    @FunctionalInterface
    private interface Remember {
        void of(LiveGame game);
    }

    /** @param changed called on the game's thread whenever there are new frames ({@link LiveGame#frame(int)}) to show */
    public GameRunner(LiveGame game, CardLibrary library, Runnable changed) {
        this.game = game;
        this.library = library;
        this.changed = changed;
        game.watched();
    }

    /**
     * The computer players at the table write down what they learned when the game is over ({@link LiveGame#remember}).
     *
     * @param id   the game's id as it is saved
     * @param done told of each that has, or could not
     */
    public GameRunner learning(Learning learning, String id, String about, BiConsumer<Seated, Learning.Outcome> done) {
        remember = g -> g.remember(learning, id, about, done);
        return this;
    }

    public void start() {
        thread.submit(this::run);
    }

    /** The answer of the only person. */
    public void answer(int seq, String optionId) {
        answer(game.human(), seq, optionId);
    }

    /** The answer of the person at a seat ({@link LiveGame#answer(int, int, String)}). */
    public void answer(int seat, int seq, String optionId) {
        thread.submit(() -> after(() -> game.accept(seat, seq, optionId)));
    }

    /** The person at a seat leaves, and a bot plays on ({@link LiveGame#leave}): when the game next waits for somebody, if it is running. */
    public void leave(int seat, Bot bot) {
        thread.submit(() -> after(() -> game.leave(seat, bot)));
    }

    /** How long the windows of a seat wait ({@link LiveGame#graceMs(int, int)}). */
    public void graceMs(int seat, int ms) {
        thread.submit(() -> {
            game.graceMs(seat, ms);
            changed.run();
        });
    }

    /** Plays on if that changed the game. */
    private void after(BooleanSupplier act) {
        boolean on;
        try {
            on = act.getAsBoolean();
        } catch (RuntimeException e) {
            failed(e);
            return;
        }
        if (on) {
            run();
        } else {
            changed.run();
        }
    }

    private void failed(RuntimeException e) {
        if (!closed) {
            log.error("The game failed", e);
            failure = String.valueOf(e.getMessage());
            changed.run();
        }
    }

    /** How long each step that writes to the log stays on the table, so it can be watched; 0: as fast as it goes. */
    public void pace(long ms) {
        synchronized (gate) {
            pauseMs = Math.max(0, ms);
            gate.notifyAll();
        }
    }

    public void pause(boolean on) {
        synchronized (gate) {
            paused = on;
            gate.notifyAll();
        }
    }

    public boolean paused() {
        synchronized (gate) {
            return paused;
        }
    }

    /** Why the game broke off, or null. */
    public String failure() {
        return failure;
    }

    private void run() {
        try {
            int lines = game.log().size();
            boolean more = true;
            while (more && !closed) {
                hold(0);
                if (closed) {
                    return;
                }
                more = game.step(() -> !closed);
                if (closed) {
                    return;
                }
                int now = game.log().size();
                if (now > lines || !more || game.thinking()) {
                    changed.run();
                }
                if (now > lines && more) {
                    hold(System.nanoTime());
                }
                lines = now;
            }
            if (game.over() && !closed) {
                remember.of(game); // on threads of their own: it goes on when the page is left
                try {
                    game.learn(library);
                } catch (RuntimeException e) {
                    log.warn("The models drew no lessons from the game: {}", e.toString()); // the game itself is over and fine
                }
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt(); // closed
        } catch (RuntimeException e) {
            failed(e);
        }
    }

    /** Waits while the game is paused and, from {@code since} on (0: not), for the pace. */
    private void hold(long since) throws InterruptedException {
        synchronized (gate) {
            while (!closed) {
                long left = since == 0 ? 0 : pauseMs - (System.nanoTime() - since) / 1_000_000;
                if (paused) {
                    gate.wait();
                } else if (left > 0) {
                    gate.wait(left);
                } else {
                    return;
                }
            }
        }
    }

    /** Stops the game where it is and ends the models' processes. */
    @Override
    public void close() {
        closed = true;
        synchronized (gate) {
            gate.notifyAll();
        }
        thread.shutdownNow();
        game.close();
    }
}
