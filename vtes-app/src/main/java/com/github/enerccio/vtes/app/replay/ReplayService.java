package com.github.enerccio.vtes.app.replay;

import com.github.enerccio.vtes.dsl.ir.Ir;
import com.github.enerccio.vtes.engine.Agent;
import com.github.enerccio.vtes.engine.CardRegistry;
import com.github.enerccio.vtes.engine.Deck;
import com.github.enerccio.vtes.engine.Game;
import com.github.enerccio.vtes.engine.GameStopped;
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
    /** What the result of a game begins with that a card's text stopped. */
    public static final String STOPPED = "The game was stopped: ";
    /** What the result of a game begins with that its people did not play to the end. */
    public static final String UNFINISHED = "Not finished: ";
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
        return play(library.registry(), decks, bots, seed, TURN_LIMIT);
    }

    /** @param registry the cards of the game: the official ones and perhaps some of the users' */
    public Replay play(CardRegistry registry, List<Deck> decks, List<Bot> bots, long seed, int turns) {
        Game g = Game.start(registry, decks, seed);
        g.turnLimit(turns);
        g.bargains(true).pleas(true); // the bots strike bargains, shown in the log
        Agent[] agents = new Agent[decks.size()];
        for (int i = 0; i < agents.length; i++) {
            agents[i] = bots.get(i).create(seed * 31 + i * 7 + 1, library::plan, null, false, library.plans(decks.get(i), library.botPlan(decks.get(i), registry), registry));
        }
        return run(g, seed, q -> agents[q.seat()].choose(g.view(q.seat()), q), () -> false);
    }

    public Replay replay(SavedGame save) {
        return replay(save, library.registry());
    }

    /**
     * A saved game played again from its answers, which gives the same game; a game saved in the middle stops where it
     * was, and one that a card's text stopped there.
     *
     * @param registry the official cards with those of the save ({@link SavedGame#cards})
     * @throws IllegalStateException when the game is {@linkplain SavedGame#withheld() withheld}
     * @throws NoLongerReplays when an answer is no longer one of the options, or the game ends in another way
     */
    public Replay replay(SavedGame save, CardRegistry registry) {
        if (save.withheld()) {
            throw new IllegalStateException("Several people are still playing this game. It can be replayed when it is over.");
        }
        Game g = Game.start(save.registry(registry), save.decks(), save.seed());
        g.bargains(save.bargains()).pleas(save.pleas()).recursions(save.recursions());
        g.turnLimit(save.turnLimit());
        String note = library.registry().version().equals(save.version()) ? null
                : "the card scripts changed since this game was played";
        Answers answers = new Answers(save, g, library.registry().version());
        Replay r;
        try {
            r = run(g, save.seed(), answers::next, answers::left);
        } catch (NoLongerReplays e) {
            throw e;
        } catch (RuntimeException e) {
            throw answers.misfit("the game breaks off with an error", e);
        }
        // a game that stops where it once went on ends there all the same
        boolean stops = r.result().startsWith(STOPPED);
        if (!stops) {
            answers.end(r.answers().size() >= MAX_QUESTIONS);
        }
        String result = save.result() == null || stops && !save.result().startsWith(STOPPED) ? r.result() : save.result();
        return new Replay(r.seed(), r.deckNames(), r.log(), r.steps(), r.answers(), r.scripts(),
                note == null ? result : result + " (" + note + ")");
    }

    /** The answers of a save, given one after the other to the questions of its game; {@link NoLongerReplays} when one doesn't fit. */
    public static final class Answers {
        private final SavedGame save;
        private final Game g;
        private final String scripts;
        private int given;

        /** @param scripts the version of the official card scripts */
        public Answers(SavedGame save, Game g, String scripts) {
            this.save = save;
            this.g = g;
            this.scripts = scripts;
        }

        /** The answer to a question, null when the save has no more. */
        public String next(Question q) {
            if (given == save.answers().size()) {
                return null;
            }
            String id = save.answers().get(given);
            if (q.options().stream().noneMatch(o -> o.id().equals(id))) {
                throw misfit("the decision made then can't be made any more", new IllegalArgumentException("no option " + id + " of " + q.kind()));
            }
            given++;
            return id;
        }

        /** Whether the game was left here: its people are ousted, and what the others did afterwards was not played. */
        public boolean left() {
            return given == save.answers().size() && save.leftBy(g);
        }

        /**
         * Looks whether the game ended as it did then, once it has no more questions or the save no more answers.
         *
         * @param cut the replay was broken off before that
         */
        public void end(boolean cut) {
            if (cut) {
                return;
            }
            if (given < save.answers().size()) {
                throw misfit("the game is over", null);
            }
            if (save.result() != null && !save.result().startsWith(STOPPED) && !save.result().startsWith(UNFINISHED)) {
                boolean limit = g.turnLimit() > 0 && g.turnNumber() >= g.turnLimit();
                String now = ending(g, save.leftBy(g), save.humans().size() > 1, limit);
                if (now == null || !alike(now, save.result())) {
                    throw misfit("the game ends in another way", new IllegalStateException("then: " + save.result() + ", now: " + now));
                }
            }
        }

        /** On the same turn, and nobody else wins. */
        private static boolean alike(String now, String then) {
            return now.replaceFirst(".* on turn |.* by turn ", "").equals(then.replaceFirst(".* on turn |.* by turn ", ""))
                    && (now.equals(then) || !now.contains(" wins on ") || !then.contains(" wins on "));
        }

        public NoLongerReplays misfit(String what, Throwable cause) {
            return NoLongerReplays.at(save, scripts, g.turnNumber(), given, what, cause);
        }
    }

    /**
     * How a game played in the play page ended, null while it goes on.
     *
     * @param left    its people are ousted, and it ends with that
     * @param several it had more than one person
     * @param limit it has come to its last turn
     */
    public static String ending(Game g, boolean left, boolean several, boolean limit) {
        if (left) {
            return (several ? "The last person was" : "You were") + " ousted on turn " + g.turnNumber();
        }
        if (!g.over()) {
            return limit ? "No winner by turn " + g.turnNumber() + " (the limit)" : null;
        }
        List<String> standing = g.players().stream().filter(p -> !p.ousted()).map(PlayerState::name).toList();
        return standing.size() == 1 ? standing.getFirst() + " wins on turn " + g.turnNumber() : "Game over on turn " + g.turnNumber();
    }

    /** Steps the game until it is over or {@code left}, each question answered by {@code answerer} (null: stop here), a snapshot at each step. */
    private Replay run(Game g, long seed, java.util.function.Function<Question, String> answerer, java.util.function.BooleanSupplier left) {
        List<Replay.Step> steps = new ArrayList<>();
        int logged = 0;
        String decision = null;
        String result = null;
        // a step ends where the engine stops for the next question: it writes the lines of what was decided as it
        // runs on (a card's play is logged as it resolves), so the log is read after next(), not after answer()
        for (int n = 0; ; n++) {
            Question q;
            try {
                q = left.getAsBoolean() ? null : g.next();
            } catch (GameStopped e) {
                result = stopped(e);
                q = null;
            }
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
            String id;
            try {
                id = answerer.apply(q);
            } catch (GameStopped e) {
                result = stopped(e);
                break;
            }
            if (id == null) {
                result = "saved at turn " + g.turnNumber();
                break;
            }
            decision = decision(g, q, id);
            try {
                g.answer(id);
            } catch (GameStopped e) {
                result = stopped(e);
                break;
            }
        }
        if (result == null) {
            result = result(g);
        }
        for (Game.Skipped s : g.skipped()) {
            result += " \u00b7 left out of the game: " + left(g.registry(), s);
        }
        List<String> names = g.players().stream().map(PlayerState::name).toList();
        return new Replay(seed, names, g.log(), steps, g.answers(), g.registry().version(), result);
    }

    /** "seat: option", with the question's prompt when the option alone says nothing ("5", "yes"). */
    static String decision(Game g, Question q, String id) {
        String label = q.option(id).label();
        boolean bare = label.matches("-?\\d+") || label.equalsIgnoreCase("yes") || label.equalsIgnoreCase("no");
        return g.seatName(q.seat()) + ": " + (bare ? q.prompt() + " → " + label : label);
    }

    /** Why a card's text stopped the game: its message names the card. */
    public static String stopped(GameStopped e) {
        return STOPPED + e.getMessage();
    }

    /** A part of a card that could not be run. */
    public static String left(CardRegistry registry, Game.Skipped s) {
        return "a part of " + registry.find(s.card()).map(Ir.CardProgram::name).orElse("a card") + " (" + s.why() + ")";
    }

    private static String result(Game g) {
        List<String> standing = g.players().stream().filter(p -> !p.ousted()).map(PlayerState::name).toList();
        if (g.over()) {
            return standing.size() == 1 ? standing.getFirst() + " wins on turn " + g.turnNumber()
                    : "game over on turn " + g.turnNumber();
        }
        return "no result by turn " + g.turnNumber() + " (the limit)";
    }
}
