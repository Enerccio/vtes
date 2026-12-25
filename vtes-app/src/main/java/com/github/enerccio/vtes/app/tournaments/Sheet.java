package com.github.enerccio.vtes.app.tournaments;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.github.enerccio.vtes.app.replay.Bot;
import com.github.enerccio.vtes.app.replay.BotPlan;
import com.github.enerccio.vtes.app.replay.SavedGame;
import com.github.enerccio.vtes.bots.event.Event;
import com.github.enerccio.vtes.engine.Deck;

import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;

/**
 * What a tournament is played with, as it was when it was made: nothing in it changes with the decks or cards afterwards.
 *
 * @param draft draft effects can be used
 * @param cards the scripts of the custom cards in its decks and plans, by number
 * @param recursions of limited play ({@link com.github.enerccio.vtes.engine.Game#recursions}), 0 for decks of any other kind
 * @param drafted the uuid of the draft its decks are from, or null
 */
public record Sheet(Event.Plan plan, boolean draft, List<Player> players, Map<Integer, String> cards, int recursions, String drafted) {

    static final ObjectMapper JSON = new ObjectMapper().configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);

    /**
     * @param name   of the person or the computer player, null for a bot without one
     * @param origin which deck of the app it is
     * @param plan   what the bot plays the deck to, or null
     * @param bot    null for the person
     * @param named  the uuid of the computer player with that name, or null
     */
    public record Player(String name, Deck deck, SavedGame.Origin origin, BotPlan plan, Bot bot, String named) {

        public boolean model() {
            return bot != null && bot.model();
        }
    }

    public Sheet {
        players = List.copyOf(players);
        cards = Map.copyOf(cards);
    }

    Sheet(Event.Plan plan, boolean draft, List<Player> players, Map<Integer, String> cards) {
        this(plan, draft, players, cards, 0, null);
    }

    /** It is a single game, not a tournament. */
    public boolean single() {
        return plan.games() == 1;
    }

    /** The person's number, -1 for none. */
    public int person() {
        return IntStream.range(0, players.size()).filter(p -> players.get(p).bot == null).findFirst().orElse(-1);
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
