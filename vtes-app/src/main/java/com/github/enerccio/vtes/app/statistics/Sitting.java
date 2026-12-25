package com.github.enerccio.vtes.app.statistics;

import com.github.enerccio.vtes.app.decks.Cards;
import com.github.enerccio.vtes.app.replay.Bot;
import com.github.enerccio.vtes.app.replay.SavedGame;

import java.time.Instant;
import java.util.List;

/**
 * The deck at one seat of a saved game. A game in which it sat twice has two.
 *
 * @param game    the id of the saved game
 * @param version the version of the deck, 0 when its cards are those of none that is kept (of a bundled deck: another list than today's)
 * @param renamed the save has another name for the deck, and it is known by its cards alone
 * @param decks   the names of the decks at the table, by seat, as the user may know them
 * @param people  the seats of the people who did not leave it
 * @param left    the people who left the game for a bot
 * @param bots    the bots of the seats, empty when the save doesn't say
 * @param players the computer players with a name, as in {@link SavedGame#players}
 * @param cards   the cards it was played with
 */
public record Sitting(String game, Instant saved, int seat, int version, boolean renamed, List<String> decks, List<Integer> people, List<SavedGame.Left> left, List<Bot> bots, List<SavedGame.Player> players, Cards cards,
                      GameFacts facts) {

    /** Whether the deck's own result is known: the game was played to its end, or until its people were out of it and its player is one of them. */
    public boolean counts() {
        return facts.state().whole() || facts.state() == GameFacts.State.LEFT && people.contains(seat);
    }

    public GameFacts.Seat own() {
        return facts.seats().get(seat);
    }

    /** The victory points of a seat, with the half point for being in at the time limit (Tournament Rules 3.7.2). */
    public double vp(int of) {
        GameFacts.Seat s = facts.seats().get(of);
        return s.vp() + (facts.state() == GameFacts.State.LIMIT && s.end() == GameFacts.End.IN ? 0.5 : 0);
    }

    /** Whether it won: at least 2 victory points and more than anyone else (Tournament Rules 3.7.1); null when the game was left before that was known. */
    public Boolean won() {
        double mine = vp(seat);
        boolean beaten = mine < 2;
        for (int s = 0; s < facts.seats().size(); s++) {
            beaten |= s != seat && vp(s) >= mine;
        }
        return beaten ? Boolean.FALSE : facts.state().whole() ? Boolean.TRUE : null;
    }

    /** Who played it, for people. */
    public String player() {
        SavedGame.Left gone = left.stream().filter(l -> l.seat() == seat).findFirst().orElse(null);
        return named() != null ? named().name() : gone != null ? "A person, then " + gone.bot().label() : people.contains(seat) ? "A person" : seat < bots.size() && bots.get(seat) != null ? bots.get(seat).label() : "A bot, the save doesn't say which";
    }

    /** By what its player is told from others: a computer player with a name may be renamed, and two may have one name. */
    String playerKey() {
        return named() != null ? named().id() : player();
    }

    private SavedGame.Player named() {
        return seat < players.size() ? players.get(seat) : null;
    }

    /** The rounds the game took it: until it was out, or the game over. */
    public int rounds() {
        return own().out() > 0 ? own().out() : (Math.max(1, facts.turns()) - 1) / facts.seats().size() + 1;
    }
}
