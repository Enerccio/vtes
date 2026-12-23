package com.github.enerccio.vtes.app.replay;

import com.github.enerccio.vtes.engine.Agent;
import com.github.enerccio.vtes.engine.Deck;
import com.github.enerccio.vtes.engine.Game;
import com.github.enerccio.vtes.engine.PlayerState;
import com.github.enerccio.vtes.engine.Question;

import java.util.ArrayList;
import java.util.List;

/**
 * Plays a bot game to the end and keeps a snapshot of the table at each step, so a viewer can move back and forth
 * without replaying. Deterministic: the same decks, seed and bots give the same replay.
 */
public final class ReplayService {

    public static final int TURN_LIMIT = 80;
    static final int MAX_QUESTIONS = 100_000;

    private final CardLibrary library;

    public ReplayService(CardLibrary library) {
        this.library = library;
    }

    public CardLibrary library() {
        return library;
    }

    /** Seat 0 plays {@code decks[0]} and takes the first turn. */
    public Replay play(List<Deck> decks, List<Bot> bots, long seed) {
        Game g = Game.start(library.registry(), decks, seed);
        g.turnLimit(TURN_LIMIT);
        g.bargains(true).pleas(true); // the bots strike bargains, shown in the log
        Agent[] agents = new Agent[decks.size()];
        for (int i = 0; i < agents.length; i++) {
            agents[i] = bots.get(i).create(seed * 31 + i * 7 + 1, library::plan, null, false, library.plans(decks.get(i), library.botPlan(decks.get(i))));
        }
        return run(g, seed, q -> agents[q.seat()].choose(g.view(q.seat()), q));
    }

    /**
     * A saved game played again from its answers, which gives the same game; a game saved in the middle stops where it
     * was. Fails when an answer is no longer one of the options (the card scripts changed since).
     */
    public Replay replay(SavedGame save) {
        Game g = Game.start(library.registry(), save.decks(), save.seed());
        g.bargains(save.bargains()).pleas(save.pleas());
        java.util.Iterator<String> answers = save.answers().iterator();
        String note = library.registry().version().equals(save.version()) ? null
                : "the card scripts changed since this game was played";
        try {
            Replay r = run(g, save.seed(), q -> answers.hasNext() ? answers.next() : null);
            String result = save.result() != null ? save.result() : r.result();
            return new Replay(r.seed(), r.deckNames(), r.log(), r.steps(), r.answers(), r.scripts(),
                    note == null ? result : result + " (" + note + ")");
        } catch (IllegalArgumentException e) {
            throw new IllegalStateException("The saved game no longer replays" + (note == null ? "" : " (" + note + ")")
                    + ": " + e.getMessage(), e);
        }
    }

    /** Steps the game, each question answered by {@code answerer} (null: stop here), a snapshot at each step. */
    private Replay run(Game g, long seed, java.util.function.Function<Question, String> answerer) {
        List<Replay.Step> steps = new ArrayList<>();
        int logged = 0;
        String decision = null;
        String result = null;
        // a step ends where the engine stops for the next question: it writes the lines of what was decided as it
        // runs on (a card's play is logged as it resolves), so the log is read after next(), not after answer()
        for (int n = 0; ; n++) {
            Question q = g.next();
            List<String> log = g.log();
            if (log.size() > logged || steps.isEmpty()) {
                steps.add(new Replay.Step(logged, log.size(), decision, n, TableSnapshot.of(g)));
                logged = log.size();
            }
            if (q == null) {
                break;
            }
            if (n == MAX_QUESTIONS) {
                result = "stopped after " + MAX_QUESTIONS + " decisions";
                break;
            }
            String id = answerer.apply(q);
            if (id == null) {
                result = "saved at turn " + g.turnNumber();
                break;
            }
            g.answer(id);
            decision = decision(g, q, id);
        }
        if (result == null) {
            result = result(g);
        }
        List<String> names = g.players().stream().map(PlayerState::name).toList();
        return new Replay(seed, names, g.log(), steps, g.answers(), library.registry().version(), result);
    }

    /** "seat: option", with the question's prompt when the option alone says nothing ("5", "yes"). */
    static String decision(Game g, Question q, String id) {
        String label = q.option(id).label();
        boolean bare = label.matches("-?\\d+") || label.equalsIgnoreCase("yes") || label.equalsIgnoreCase("no");
        return g.seatName(q.seat()) + ": " + (bare ? q.prompt() + " → " + label : label);
    }

    private static String result(Game g) {
        List<String> standing = g.players().stream().filter(p -> !p.ousted()).map(PlayerState::name).toList();
        if (g.over()) {
            return standing.size() == 1 ? standing.getFirst() + " wins on turn " + g.turnNumber()
                    : "game over on turn " + g.turnNumber();
        }
        return "no result by turn " + g.turnNumber() + " (the limit is " + TURN_LIMIT + ")";
    }
}
