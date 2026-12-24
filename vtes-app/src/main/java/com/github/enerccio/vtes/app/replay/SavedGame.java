package com.github.enerccio.vtes.app.replay;

import com.github.enerccio.vtes.engine.Deck;

import java.time.Instant;
import java.util.List;
import java.util.Map;

/**
 * A game saved to be replayed: the decks, the seed and every answer given, by option id, which replay it exactly (the
 * engine is deterministic). {@code version} is the card scripts' version when it was played; a replay under other
 * scripts may stop matching.
 *
 * @param id     the file's name (without its extension), unique
 * @param human  the seat that was played by a person, -1 for a game of bots
 * @param bots   the bot of each seat, null for the person's; empty when the save doesn't say (saved before bots were
 *               written down)
 * @param result how it ended, null when it was saved in the middle
 * @param bargains the table could strike bargains (docs/design.md, Bots → Bargains); off for games saved before them
 * @param pleas    rescues could be asked for across the table; off for games saved before that
 * @param traitors the models' seats may break their promises (docs/llm-player-prompt.md, Traitors)
 * @param plans    the plan each seat's bot played its deck to, null for none; empty for a game whose bots had none (saved before they did)
 * @param origins  which deck each seat's cards are, null where that isn't known; empty in a save that doesn't say (its decks have only the names
 *                 they had at the table)
 * @param cards    the scripts of its custom cards as it was played with them, by number: it is replayed with these, whatever the cards are now
 */
public record SavedGame(String id, String title, Instant saved, String version, long seed, int human, List<Deck> decks,
                        List<Bot> bots, List<String> answers, String result, boolean bargains, boolean pleas,
                        boolean traitors, List<BotPlan> plans, Map<Integer, String> cards, List<Origin> origins) {

    /**
     * A deck as it was chosen for a game.
     *
     * @param deck    its id, as in {@link com.github.enerccio.vtes.app.decks.DeckShelf}
     * @param version the version of it, 0 for a bundled one or when it is not known
     */
    public record Origin(String deck, int version) {
    }

    public SavedGame {
        decks = List.copyOf(decks);
        bots = java.util.Collections.unmodifiableList(new java.util.ArrayList<>(bots));
        answers = List.copyOf(answers);
        plans = java.util.Collections.unmodifiableList(new java.util.ArrayList<>(plans));
        cards = java.util.Collections.unmodifiableMap(new java.util.TreeMap<>(cards));
        origins = java.util.Collections.unmodifiableList(new java.util.ArrayList<>(origins));
    }

    public SavedGame(String id, String title, Instant saved, String version, long seed, int human, List<Deck> decks, List<Bot> bots, List<String> answers, String result,
                     boolean bargains, boolean pleas, boolean traitors, List<BotPlan> plans, Map<Integer, String> cards) {
        this(id, title, saved, version, seed, human, decks, bots, answers, result, bargains, pleas, traitors, plans, cards, List.of());
    }

    /** The same with what is known of its decks. */
    public SavedGame of(List<Origin> origins) {
        return new SavedGame(id, title, saved, version, seed, human, decks, bots, answers, result, bargains, pleas, traitors, plans, cards, origins);
    }

    /** Which deck a seat's cards are, or null. */
    public Origin origin(int seat) {
        return seat < origins.size() ? origins.get(seat) : null;
    }

    /** A game that hasn't ended: it can be carried on in the play page. */
    public boolean resumable() {
        return result == null;
    }

    /** The plan of a seat's bot, or null. */
    public BotPlan plan(int seat) {
        return seat < plans.size() ? plans.get(seat) : null;
    }

    /** The bot of a seat other than the person's; a save that doesn't say had the rule bot (the play page's default). */
    public Bot bot(int seat) {
        return seat < bots.size() && bots.get(seat) != null ? bots.get(seat) : Bot.RULES;
    }
}
