package com.github.enerccio.vtes.app.cards;

import com.github.enerccio.llm.commons.bound.ThreadCopyRequestAttributes;
import com.github.enerccio.llm.commons.domain.service.run.Runs;
import com.vaadin.flow.component.UI;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.context.request.RequestAttributes;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Work on many cards at once that goes on in the background, whether the page that began it stays open or not. A page has one at a time; what came of the
 * last one is kept until the next, or until the user has seen it.
 */
public class CardWorks {

    private static final Logger log = LoggerFactory.getLogger(CardWorks.class);
    private static final String RUN = "card-work";

    /** Does the work, says how far it is, and looks now and then whether it shall stop. */
    public interface Job<R> {
        R run(Work<R> work) throws Exception;
    }

    /** One such work. */
    public static final class Work<R> {
        private final String label;
        private final String key;
        private volatile int total;
        private volatile int done;
        private volatile boolean stopped;
        private volatile boolean ended;
        private volatile R result;
        private volatile String failure;
        private Runs.Run run;
        private final List<Runnable> listeners = new ArrayList<>();

        private Work(String label, String key, int total) {
            this.label = label;
            this.key = key;
            this.total = total;
        }

        public String label() {
            return label;
        }

        public int total() {
            return total;
        }

        public int done() {
            return done;
        }

        public void done(int now) {
            done = now;
            if (run != null) {
                run.touch();
                run.relabel();
            }
            tell();
        }

        public boolean stopped() {
            return stopped;
        }

        public void stop() {
            stopped = true;
        }

        public boolean ended() {
            return ended;
        }

        /** What came of it, null while it is at work and when it failed. */
        public R result() {
            return result;
        }

        /** Why nothing came of it, for people, or null. */
        public String failure() {
            return failure;
        }

        /** @param listener told from any thread that something is new; the returned one ends that */
        public Runnable listen(Runnable listener) {
            synchronized (listeners) {
                listeners.add(listener);
            }
            return () -> {
                synchronized (listeners) {
                    listeners.remove(listener);
                }
            };
        }

        private void tell() {
            List<Runnable> all;
            synchronized (listeners) {
                all = List.copyOf(listeners);
            }
            all.forEach(Runnable::run);
        }
    }

    private final Map<String, Work<?>> works = new ConcurrentHashMap<>();

    /**
     * Begins a work for a user from a request of theirs.
     *
     * @param page  where its progress can be seen: the address of the page
     * @param total how many steps it has
     * @param after done at the end, whatever came of it; may be null
     * @throws IllegalArgumentException when that page has one that is not at its end
     */
    public <R> Work<R> start(Long user, String page, String label, int total, Job<R> job, Runnable after) {
        String key = user + " " + page;
        Work<R> w = new Work<>(label, key, total);
        works.compute(key, (_, last) -> {
            if (last != null && !last.ended) {
                throw new IllegalArgumentException("Something is being done here already: " + last.label + ".");
            }
            return w;
        });
        RequestAttributes request = ThreadCopyRequestAttributes.create();
        w.run = Runs.run(RUN, () -> w.label + (w.total == 0 ? "" : ", " + w.done + " of " + w.total)).owner(user).currentPage().quiet().onStop(w::stop).start();
        w.run.setOnOpen(() -> UI.getCurrent().navigate(page));
        Thread.ofVirtual().name("vtes-card-work").start(() -> {
            try (var _ = new ThreadCopyRequestAttributes.InRequestScope(request)) {
                w.result = job.run(w);
            } catch (IllegalArgumentException e) {
                w.failure = e.getMessage();
            } catch (Throwable e) { // an Error too must not leave the work without an end
                log.error("The work \u201c{}\u201d failed", w.label, e);
                w.failure = "Something went wrong on the server.";
            } finally {
                w.ended = true;
                w.run.end(w.failure != null ? Runs.Outcome.FAILED : w.stopped ? Runs.Outcome.STOPPED : Runs.Outcome.FINISHED);
                if (after != null) {
                    after.run();
                }
                w.tell();
            }
        });
        return w;
    }

    /** What is at work for a page of the user, or what came of the last one; null for none. */
    public Work<?> of(Long user, String page) {
        return works.get(user + " " + page);
    }

    /** The user has seen what came of it. */
    public void seen(Work<?> work) {
        if (work.ended) {
            works.remove(work.key, work);
            work.run.dismiss();
        }
    }
}
