package com.github.enerccio.vtes.app.players;

import com.github.enerccio.vtes.bots.llm.DeckNotes;
import com.github.enerccio.vtes.bots.llm.PlayerMind;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.Consumer;

/**
 * Has the computer players write down what they learned from a finished game, each on a thread of its own, so that it is not lost when the page of the game
 * is left. It is one call of the model, two when the text is too long. Whatever goes wrong, the memory stays as it was. A player that finishes two games at
 * once learns from one after the other, so that the second adds to what the first left; when a person changes the memory meanwhile, the
 * player starts over once from the changed one.
 */
public class Learning {

    private static final Logger log = LoggerFactory.getLogger(Learning.class);
    private static final int TRIES = 2;

    private final PlayerService players;
    /** One for each memory; as few as there are players. */
    private final Map<String, ReentrantLock> locks = new ConcurrentHashMap<>();
    private final Set<Thread> running = ConcurrentHashMap.newKeySet();
    /** The memories being written, with how many games are waiting. */
    private final Map<String, Integer> busy = new ConcurrentHashMap<>();

    public Learning(PlayerService players) {
        this.players = players;
    }

    /** How it went, for the page of the game. */
    public enum Outcome {
        /** The memory has a new version. */
        LEARNED,
        /** It was not to learn, or knew the game. */
        NOT_ASKED,
        /** Nothing usable came, or the model failed. */
        FAILED
    }

    /**
     * @param game  the id of the game as it is saved
     * @param about the game, for people
     * @param told  the game as the player saw it
     * @param model asked for the text
     * @param done  told how it went, on the thread of the work
     */
    public void learn(Seated player, String game, String about, String told, DeckNotes.Writer model, Consumer<Outcome> done) {
        if (player.user() == null || player.memory() == null) {
            done.accept(Outcome.NOT_ASKED);
            return;
        }
        busy.merge(player.memory(), 1, Integer::sum);
        Thread t = Thread.ofVirtual().name("vtes-learning").unstarted(() -> {
            Outcome o = Outcome.FAILED;
            try {
                o = learned(player, game, about, told, model);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt(); // the app is going down
            } catch (Exception e) {
                // only what kind of failure it was: a message could quote what the model was sent
                log.warn("The player {} could not write down what it learned from the game {}: {}", player.player(), game, e.getClass().getSimpleName());
            } finally {
                busy.computeIfPresent(player.memory(), (k, n) -> n == 1 ? null : n - 1);
                running.remove(Thread.currentThread());
                tell(done, o);
            }
        });
        running.add(t);
        t.start();
    }

    private static void tell(Consumer<Outcome> done, Outcome o) {
        try {
            done.accept(o);
        } catch (RuntimeException e) {
            log.debug("The page of the game is gone", e);
        }
    }

    /** Whether something is being written to the memory with that uuid. */
    public boolean busy(String memory) {
        return memory != null && busy.containsKey(memory);
    }

    private Outcome learned(Seated player, String game, String about, String told, DeckNotes.Writer model) throws Exception {
        ReentrantLock lock = locks.computeIfAbsent(player.memory(), k -> new ReentrantLock(true));
        lock.lockInterruptibly();
        try {
            for (int i = 0; i < TRIES; i++) {
                Memory now = players.toLearn(player, game);
                if (now == null) {
                    return Outcome.NOT_ASKED;
                }
                String text = PlayerMind.rewrite(player.name(), now.text(), told, model);
                if (text == null) {
                    log.info("The player {} wrote nothing usable about the game {}", player.player(), game);
                    return Outcome.FAILED;
                }
                if (players.learned(player, now.last(), game, about, text)) {
                    return Outcome.LEARNED;
                }
            }
            return players.toLearn(player, game) == null ? Outcome.NOT_ASKED : Outcome.FAILED;
        } finally {
            lock.unlock();
        }
    }

    /** Ends the work under way; the memories stay as they are. */
    public void stop() {
        running.forEach(Thread::interrupt);
    }
}
