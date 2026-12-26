package com.github.enerccio.vtes.app.tables;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.github.enerccio.vtes.app.decks.DeckShelf;
import com.github.enerccio.vtes.app.play.SharedGame.Times;
import com.github.enerccio.vtes.app.players.Seated;
import com.github.enerccio.vtes.app.replay.Bot;
import com.github.enerccio.vtes.app.replay.BotPlan;
import com.github.enerccio.vtes.app.replay.CardLibrary.DeckOption;
import com.github.enerccio.vtes.app.replay.SavedGame;
import com.github.enerccio.vtes.engine.Deck;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.TreeSet;
import java.util.Set;
import java.util.stream.IntStream;

/**
 * What is played at a table and by whom. Of what stands here a person is told only what {@link Tables} says to them: the decks and the seed are known to nobody.
 *
 * @param places     the seats in the order of play, once the game has begun
 * @param drawn      the order is drawn when it begins
 * @param effects    draft effects can be used
 * @param away       the ids of those the host has taken off: they can't sit down again with this link
 * @param seed       of the game, 0 before it begins
 * @param begun      the id of who began the game: its models are theirs
 * @param ai         the id of the AI of its local model, or null
 * @param turns      the last turn of the game, 0 for no limit
 * @param recursions of limited play, 0 for a game with decks of any other kind
 * @param of         what the game belongs to, for {@link Tables#owned}; null for a table of its own
 */
public record TableSheet(List<Place> places, boolean drawn, boolean effects, Times times, Set<Long> away, long seed, Long begun, Long ai, int turns, int recursions, String of) {

    private static final ObjectMapper JSON = new ObjectMapper().configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);

    /**
     * A seat.
     *
     * @param name   the login of the person, or what the computer player is called; null for a free seat
     * @param person for a person: {@code user}, or nobody yet
     * @param user   the id of the person who sits, or sat, there
     * @param left   they have left the game, and a bot plays on
     * @param bot    who plays a seat that is not for a person
     * @param named  the uuid of the computer player with that name, or null
     * @param mind   what that player brings to the game, from its beginning on
     */
    public record Place(String name, boolean person, Long user, boolean left, Bot bot, String named, Seated mind, Hand deck) {

        static Place free() {
            return new Place(null, true, null, false, null, null, null, null);
        }

        public static Place of(String login, Long user, Hand deck) {
            return new Place(login, true, user, false, null, null, null, deck);
        }

        /** Somebody sits there now. */
        boolean taken() {
            return user != null && !left;
        }

        Place with(Hand deck) {
            return new Place(name, person, user, left, bot, named, mind, deck);
        }

        Place gone() {
            return new Place(name, person, user, true, bot, named, mind, deck);
        }
    }

    /**
     * A deck as it was chosen.
     *
     * @param origin which one it is, or null
     * @param cards  the scripts of its custom cards, by number, as who chose it could use them
     * @param plan   what a bot plays it to, or null
     */
    public record Hand(String name, List<Integer> crypt, List<Integer> library, SavedGame.Origin origin, Map<Integer, String> cards, BotPlan plan) {

        /**
         * A deck the current user may play, with their right to its custom cards.
         *
         * @throws IllegalArgumentException when it can't be played, for people
         */
        public static Hand of(DeckShelf shelf, List<DeckOption> decks, String id) {
            DeckOption d = DeckShelf.find(decks, id);
            if (d == null || !d.playable()) {
                throw new IllegalArgumentException("That deck can\u2019t be played" + (d == null ? "." : ": " + d.problem() + "."));
            }
            return of(shelf, d);
        }

        public static Hand of(DeckShelf shelf, DeckOption d) {
            return new Hand(d.name(), d.deck().crypt(), d.deck().library(), shelf.origin(d), shelf.game(List.of(d.deck())).scripts(), null);
        }

        public Deck deck() {
            return new Deck(name, crypt, library);
        }
    }

    public TableSheet {
        places = List.copyOf(places);
        away = new TreeSet<>(away);
    }

    /** Where a user sits, -1 for nowhere: who has left does not. */
    int seat(Long user) {
        return IntStream.range(0, places.size()).filter(i -> places.get(i).taken() && Objects.equals(places.get(i).user, user)).findFirst().orElse(-1);
    }

    /** It is a game of something else. */
    boolean held() {
        return of != null;
    }

    /** The people who sit there, by seat. */
    List<Integer> taken() {
        return IntStream.range(0, places.size()).filter(i -> places.get(i).taken()).boxed().toList();
    }

    int free() {
        return IntStream.range(0, places.size()).filter(i -> places.get(i).person && places.get(i).user == null).findFirst().orElse(-1);
    }

    TableSheet with(List<Place> places) {
        return new TableSheet(places, drawn, effects, times, away, seed, begun, ai, turns, recursions, of);
    }

    TableSheet with(int seat, Place place) {
        List<Place> all = new ArrayList<>(places);
        all.set(seat, place);
        return with(all);
    }

    TableSheet drawn(boolean on) {
        return new TableSheet(places, on, effects, times, away, seed, begun, ai, turns, recursions, of);
    }

    TableSheet away(Set<Long> away) {
        return new TableSheet(places, drawn, effects, times, away, seed, begun, ai, turns, recursions, of);
    }

    TableSheet begin(long seed, Long begun, Long ai) {
        return new TableSheet(places, drawn, effects, times, away, seed, begun, ai, turns, recursions, of);
    }

    static String write(Object of) {
        try {
            return JSON.writeValueAsString(of);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException(e);
        }
    }

    static <T> T read(String json, Class<T> type) {
        try {
            return JSON.readValue(json, type);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("the table can't be read: " + e.getOriginalMessage(), e);
        }
    }

    @Override
    public String toString() {
        return "TableSheet[" + places.size() + "]"; // never in a log
    }
}
