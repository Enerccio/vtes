package com.github.enerccio.vtes.app.statistics;

import com.github.enerccio.vtes.app.replay.NoLongerReplays;
import com.github.enerccio.vtes.app.replay.ReplayService;
import com.github.enerccio.vtes.app.replay.SavedGame;
import com.github.enerccio.vtes.engine.CardInstance;
import com.github.enerccio.vtes.engine.CardRegistry;
import com.github.enerccio.vtes.engine.Game;
import com.github.enerccio.vtes.engine.GameStopped;
import com.github.enerccio.vtes.engine.PlayerState;
import com.github.enerccio.vtes.engine.Question;
import com.github.enerccio.vtes.engine.Zone;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.concurrent.CancellationException;
import java.util.function.BooleanSupplier;

/** Plays a saved game through from its answers and writes down what became of each seat. No bot is asked and no table drawn, so it takes well under a second. */
final class GameFactsReader {

    private static final int DRAWN = 0;
    private static final int PLAYED = 1;
    private static final int LOST = 2;
    private static final int KEPT = 3;

    private final Game g;
    private final int seats;
    private final Watch[] watches;
    private int turn = 1;
    private List<Integer> alive;
    /** Who would get the victory point of each seat, by the seating before an oust. */
    private final int[] predators;

    private GameFactsReader(Game g) {
        this.g = g;
        this.seats = g.players().size();
        this.watches = new Watch[seats];
        for (int s = 0; s < seats; s++) {
            watches[s] = new Watch(s);
        }
        this.predators = new int[seats];
        this.alive = g.alive();
        seating();
    }

    /**
     * @param registry the official cards with those of the save
     * @param scripts  the version of the official card scripts
     * @param wanted   asked now and then; false gives it up with a {@link CancellationException}
     */
    static GameFacts read(SavedGame save, CardRegistry registry, String scripts, String key, BooleanSupplier wanted) {
        boolean same = scripts.equals(save.version());
        GameFactsReader r = null;
        try {
            Game g = Game.start(save.registry(registry), save.decks(), save.seed());
            g.bargains(save.bargains()).pleas(save.pleas());
            if (save.human() < 0) {
                g.turnLimit(ReplayService.TURN_LIMIT);
            }
            r = new GameFactsReader(g);
            ReplayService.Answers answers = new ReplayService.Answers(save, g, scripts);
            boolean asked = false;
            try {
                for (int n = 0; !answers.left(); n++) {
                    if (n % 50 == 0 && !wanted.getAsBoolean()) {
                        throw new CancellationException();
                    }
                    Question q = g.next();
                    r.look();
                    String id = q == null ? null : answers.next(q);
                    if (id == null) {
                        asked = q != null;
                        break;
                    }
                    g.answer(id);
                }
                r.look();
                answers.end(false);
            } catch (GameStopped | NoLongerReplays | CancellationException e) {
                throw e;
            } catch (RuntimeException e) {
                throw answers.misfit("the game breaks off with an error", e);
            }
            boolean stopped = save.result() != null && save.result().startsWith(ReplayService.STOPPED);
            GameFacts.State state = stopped ? GameFacts.State.STOPPED : g.over() ? GameFacts.State.ENDED : answers.left() ? GameFacts.State.LEFT
                    : asked ? GameFacts.State.UNFINISHED : GameFacts.State.LIMIT;
            return r.facts(key, state, stopped ? save.result() : null, same);
        } catch (GameStopped e) {
            return r == null ? lost(key, e, same) : r.facts(key, GameFacts.State.STOPPED, ReplayService.stopped(e), same);
        } catch (CancellationException e) {
            throw e;
        } catch (RuntimeException e) {
            return lost(key, e, same);
        }
    }

    static GameFacts lost(String key, RuntimeException e, boolean same) {
        return new GameFacts(key, GameFacts.State.LOST, e.getMessage() == null ? "It can't be played through any more." : e.getMessage(), 0, same, List.of());
    }

    private GameFacts facts(String key, GameFacts.State state, String why, boolean same) {
        if (state == GameFacts.State.LIMIT) {
            close(round(turn));
        }
        return new GameFacts(key, state, why, g.turnNumber(), same, Arrays.stream(watches).map(Watch::seat).toList());
    }

    private int round(int turn) {
        return (Math.max(1, turn) - 1) / seats + 1;
    }

    private void seating() {
        for (int s : alive) {
            predators[s] = g.predator(s);
        }
    }

    /** Looks at the table where the game stops for a question. */
    private void look() {
        int now = g.turnNumber();
        if (now != turn) {
            ousts(round(turn));
            for (int r = round(turn); r < round(now); r++) {
                close(r);
            }
            turn = now;
        } else {
            ousts(round(now));
        }
        for (Watch w : watches) {
            w.look();
        }
    }

    private void ousts(int round) {
        List<Integer> left = g.alive();
        if (left.size() == alive.size()) {
            return;
        }
        for (int s : alive) {
            if (!left.contains(s)) {
                watches[s].out = round;
                watches[s].by = g.player(s).withdrawn() ? -1 : predators[s];
            }
        }
        alive = left;
        seating();
    }

    private void close(int round) {
        for (Watch w : watches) {
            if (!w.me.ousted() && w.pool.size() < round) {
                w.pool.add(w.me.pool());
            }
        }
    }

    /** Follows one seat. */
    private final class Watch {
        final int seat;
        final PlayerState me;
        final List<Integer> pool = new ArrayList<>();
        int out;
        int by = -1;
        /** The cards in the hand now, and the crypt cards seen, by their numbers in the game. */
        final Set<Integer> hand = new HashSet<>();
        final Set<Integer> drawn = new HashSet<>();
        final Set<Integer> played = new HashSet<>();
        final Map<Integer, int[]> library = new TreeMap<>();
        final Map<Integer, int[]> crypt = new TreeMap<>();
        List<Integer> lastHand = List.of();

        Watch(int seat) {
            this.seat = seat;
            this.me = g.player(seat);
        }

        void look() {
            for (int iid : me.cards(Zone.UNCONTROLLED)) {
                own(iid, false);
            }
            for (Zone z : List.of(Zone.READY, Zone.TORPOR, Zone.INCAPACITATED)) {
                for (int iid : me.cards(z)) {
                    own(iid, true);
                }
            }
            List<Integer> now = me.cards(Zone.HAND);
            if (now.equals(lastHand)) {
                return;
            }
            lastHand = now;
            for (int iid : List.copyOf(hand)) {
                if (!now.contains(iid)) {
                    hand.remove(iid);
                    CardInstance c = g.card(iid);
                    boolean gone = c.zone() == Zone.ASH_HEAP || c.zone() == Zone.REMOVED || c.zone() == Zone.LIBRARY || c.zone() == Zone.HAND;
                    count(library, c, c.playedSeat() == seat || !gone ? PLAYED : LOST);
                }
            }
            for (int iid : now) {
                if (g.card(iid).owner() == seat && hand.add(iid)) {
                    count(library, g.card(iid), DRAWN);
                }
            }
        }

        private void own(int iid, boolean inPlay) {
            CardInstance c = g.card(iid);
            if (c.owner() != seat || drawn.contains(iid) && (!inPlay || played.contains(iid)) || !g.registry().get(c.cardId()).traits().crypt()) {
                return;
            }
            if (drawn.add(iid)) {
                count(crypt, c, DRAWN);
            }
            if (inPlay && played.add(iid)) {
                count(crypt, c, PLAYED);
            }
        }

        private void count(Map<Integer, int[]> in, CardInstance c, int what) {
            in.computeIfAbsent(c.cardId(), k -> new int[KEPT + 1])[what]++;
        }

        GameFacts.Seat seat() {
            hand.forEach(iid -> count(library, g.card(iid), KEPT));
            crypt.values().forEach(n -> n[KEPT] = n[DRAWN] - n[PLAYED]);
            GameFacts.End end = me.withdrawn() ? GameFacts.End.WITHDREW : me.ousted() ? GameFacts.End.OUSTED : g.over() ? GameFacts.End.LAST : GameFacts.End.IN;
            return new GameFacts.Seat((double) me.vp().num() / me.vp().den(), end, out, by, List.copyOf(pool), uses(crypt), uses(library));
        }

        private static List<GameFacts.Use> uses(Map<Integer, int[]> of) {
            return of.entrySet().stream().map(e -> new GameFacts.Use(e.getKey(), e.getValue()[DRAWN], e.getValue()[PLAYED], e.getValue()[LOST], e.getValue()[KEPT])).toList();
        }
    }
}
