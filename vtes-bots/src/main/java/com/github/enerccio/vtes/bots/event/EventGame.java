package com.github.enerccio.vtes.bots.event;

import com.github.enerccio.vtes.bots.DeckTrial;
import com.github.enerccio.vtes.bots.DeckPlan;
import com.github.enerccio.vtes.engine.Agent;
import com.github.enerccio.vtes.engine.CardRegistry;
import com.github.enerccio.vtes.engine.Game;

import java.util.List;
import java.util.Map;

/** A game of a tournament between bots, by itself: nothing of it is kept but its result. For many tournaments, and for measuring. */
public final class EventGame {

    /** Far more than a game has. */
    public static final int MAX_QUESTIONS = 200_000;

    private EventGame() {
    }

    /** A game that is over, with all that can be read from it. */
    public record Played(Event.Result result, Game game) {
    }

    /**
     * @param registry the cards, with draft effects or without
     * @param players  the decks of all players of the tournament, by their numbers, with the bots' plans for them
     */
    public static Event.Result play(CardRegistry registry, Event.Plan plan, List<DeckTrial.Entrant> players, DeckTrial.Bot bot, Event.Table table) {
        return play(registry, plan, players, bot, table, 0).result();
    }

    /** @param recursions of limited play ({@link Game#recursions}), 0 for any other */
    public static Played play(CardRegistry registry, Event.Plan plan, List<DeckTrial.Entrant> players, DeckTrial.Bot bot, Event.Table table, int recursions) {
        List<DeckTrial.Entrant> at = table.seats().stream().map(players::get).toList();
        Game g = Game.start(registry, at.stream().map(DeckTrial.Entrant::deck).toList(), table.seed());
        g.turnLimit(plan.turns(at.size()));
        g.bargains(true).pleas(true).recursions(recursions);
        Agent[] agents = new Agent[at.size()];
        for (int s = 0; s < agents.length; s++) {
            DeckTrial.Entrant e = at.get(s);
            agents[s] = bot.make(table.seed() * 31 + s * 7 + 1, e.plan() == null ? DeckPlan.Library.NONE : new DeckPlan.Library(Map.of(e.deck().name().replaceFirst("\\.txt$", ""), e.plan())));
        }
        boolean done;
        try {
            done = g.play(s -> agents[s], MAX_QUESTIONS);
        } catch (RuntimeException e) {
            done = false;
        }
        return new Played(new Event.Result(table.round(), table.table(), Scores.points(g), !done ? Event.End.BROKEN : g.over() ? Event.End.OVER : Event.End.TIME, g.turnNumber()), g);
    }
}
