package com.github.enerccio.vtes.app.tournaments;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.github.enerccio.vtes.app.play.SharedGame.Times;
import com.github.enerccio.vtes.app.replay.Bot;
import com.github.enerccio.vtes.app.replay.BotPlan;
import com.github.enerccio.vtes.app.replay.SavedGame;
import com.github.enerccio.vtes.bots.event.Event;
import com.github.enerccio.vtes.engine.Deck;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

/**
 * What a tournament is played with, as it was when it was made: nothing in it changes with the decks or cards afterwards.
 *
 * @param draft draft effects can be used
 * @param cards the scripts of the custom cards in its decks and plans, by number
 * @param recursions of limited play ({@link com.github.enerccio.vtes.engine.Game#recursions}), 0 for decks of any other kind
 * @param drafted the uuid of the draft its decks are from, or null
 * @param together the times at the tables of a tournament of several people, null for one of bots and at most one person
 */
public record Sheet(Event.Plan plan, boolean draft, List<Player> players, Map<Integer, String> cards, int recursions, String drafted, Times together) {

    static final ObjectMapper JSON = new ObjectMapper().configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);

    /**
     * @param name   of the person or the computer player, null for a bot without one
     * @param origin which deck of the app it is
     * @param plan   what the bot plays the deck to, or null
     * @param bot    null for the person
     * @param named  the uuid of the computer player with that name, or null
     * @param user   the id of the person, one of several; null for the only one
     */
    public record Player(String name, Deck deck, SavedGame.Origin origin, BotPlan plan, Bot bot, String named, Long user) {

        public Player(String name, Deck deck, SavedGame.Origin origin, BotPlan plan, Bot bot, String named) {
            this(name, deck, origin, plan, bot, named, null);
        }

        public boolean model() {
            return bot != null && bot.model();
        }
    }

    public Sheet {
        players = List.copyOf(players);
        cards = Map.copyOf(cards);
    }

    Sheet(Event.Plan plan, boolean draft, List<Player> players, Map<Integer, String> cards) {
        this(plan, draft, players, cards, 0, null, null);
    }

    /** Several people take part. */
    public boolean several() {
        return together != null;
    }

    /** The numbers of the people, of several. */
    public Set<Integer> people() {
        return IntStream.range(0, players.size()).filter(p -> players.get(p).user != null).boxed().collect(Collectors.toSet());
    }

    /** The number of a user among several people, -1 when they don't take part. */
    public int player(Long user) {
        return IntStream.range(0, players.size()).filter(p -> user != null && user.equals(players.get(p).user)).findFirst().orElse(-1);
    }

    /** What others than that player may know while it goes on: which decks the people have is not said, nor which custom cards are in them. */
    Sheet masked(int player) {
        return new Sheet(plan, draft, IntStream.range(0, players.size()).mapToObj(i -> {
            Player p = players.get(i);
            return p.user == null || i == player ? p : new Player(p.name, new Deck(p.name, List.of(), List.of()), null, null, null, null, p.user);
        }).toList(), Map.of(), recursions, drafted, together);
    }

    /** It is a single game, not a tournament. */
    public boolean single() {
        return plan.games() == 1;
    }

    /** The number of the only person, -1 for none or several. */
    public int person() {
        return IntStream.range(0, players.size()).filter(p -> players.get(p).bot == null && players.get(p).user == null).findFirst().orElse(-1);
    }

    /** What a player is called. */
    public String name(int player) {
        Player p = players.get(player);
        return p.name == null ? p.bot.label() + " " + (player + 1) : p.name;
    }

    String json() {
        return write(this);
    }

    static Sheet of(String json) {
        return read(json, Sheet.class);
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
            throw new IllegalStateException("the tournament can't be read: " + e.getOriginalMessage(), e);
        }
    }
}
