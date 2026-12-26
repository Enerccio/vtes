package com.github.enerccio.vtes.app.play;

import java.util.ArrayDeque;
import java.util.Comparator;
import java.util.Deque;
import java.util.PriorityQueue;

/** A stage whose clock goes when the test says so, everything on its thread. */
public final class TestStage implements SharedGame.Stage {

    private record Due(long at, long number, Runnable task) {
    }

    private final PriorityQueue<Due> due = new PriorityQueue<>(Comparator.comparingLong(Due::at).thenComparingLong(Due::number));
    private final Deque<Runnable> now = new ArrayDeque<>();
    private boolean running;
    private long time;
    private long number;

    @Override
    public synchronized long now() {
        return time;
    }

    @Override
    public synchronized void run(Runnable task) {
        now.add(task);
        if (!running) {
            running = true;
            try {
                while (!now.isEmpty()) {
                    now.poll().run();
                }
            } finally {
                running = false;
            }
        }
    }

    @Override
    public synchronized Runnable later(long millis, Runnable task) {
        Due d = new Due(time + millis, number++, task);
        due.add(d);
        return () -> {
            synchronized (this) {
                due.remove(d);
            }
        };
    }

    /** Lets so much time pass. */
    public synchronized void pass(long millis) {
        long until = time + millis;
        while (!due.isEmpty() && due.peek().at() <= until) {
            Due d = due.poll();
            time = d.at();
            run(d.task());
        }
        time = until;
    }

    /** Goes to the next moment something is due; false when nothing is. */
    public synchronized boolean next() {
        if (due.isEmpty()) {
            return false;
        }
        pass(due.peek().at() - time);
        return true;
    }

    @Override
    public synchronized void close() {
        due.clear();
    }
}
