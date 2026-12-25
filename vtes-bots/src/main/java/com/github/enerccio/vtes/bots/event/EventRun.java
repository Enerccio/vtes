package com.github.enerccio.vtes.bots.event;

import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * Plays the games of an {@link Event} on other threads: all those of a round that are open, then those of the next. It ends when the tournament is over, was stopped, or waits for a
 * game that it is not to play (a person's); then another one can be started for the rest. How many threads play makes no difference to the result.
 */
public final class EventRun {

    /** Plays a game; null when it was given up. */
    @FunctionalInterface
    public interface Games {
        Event.Result play(Event.Table table) throws Exception;
    }

    private final Event event;
    private final Function<Event.Table, Executor> where;
    private final Games games;
    private final BooleanSupplier on;
    private final Consumer<Event.Result> played;
    private final Set<Event.Table> given = new HashSet<>();
    private final CompletableFuture<Void> over = new CompletableFuture<>();
    private int running;
    private Throwable failure;

    private EventRun(Event event, Function<Event.Table, Executor> where, Games games, BooleanSupplier on, Consumer<Event.Result> played) {
        this.event = event;
        this.where = where;
        this.games = games;
        this.on = on;
        this.played = played;
    }

    /**
     * @param where  the threads a game is played on, null for a game that is not to be played here
     * @param on     false when no further game is to be begun; a game being played may ask it too and give up
     * @param played told of each result once the event has it, one after the other
     * @return done when nothing is being played any more; failed when a game threw something
     */
    public static CompletableFuture<Void> start(Event event, Function<Event.Table, Executor> where, Games games, BooleanSupplier on, Consumer<Event.Result> played) {
        EventRun r = new EventRun(event, where, games, on, played);
        r.next();
        return r.over;
    }

    private void next() {
        synchronized (this) {
            if (failure == null && on.getAsBoolean()) {
                for (Event.Table t : event.open()) {
                    Executor e = given.contains(t) ? null : where.apply(t);
                    if (e != null) {
                        given.add(t);
                        running++;
                        try {
                            e.execute(() -> play(t));
                        } catch (RuntimeException x) { // its threads are gone
                            running--;
                            failure = x;
                            break;
                        }
                    }
                }
            }
            if (running > 0) {
                return;
            }
        }
        if (failure == null) {
            over.complete(null);
        } else {
            over.completeExceptionally(failure);
        }
    }

    private void play(Event.Table t) {
        Throwable failed = null;
        try {
            Event.Result r = on.getAsBoolean() ? games.play(t) : null;
            if (r != null) {
                synchronized (this) {
                    if (event.played(r)) {
                        played.accept(r);
                    }
                }
            }
        } catch (Throwable e) {
            failed = e;
        }
        synchronized (this) {
            running--;
            failure = failure == null ? failed : failure;
        }
        next();
    }
}
