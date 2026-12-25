package com.github.enerccio.vtes.app.replay;

import com.github.enerccio.vtes.engine.CardRegistry;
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
 * @param players  the computer player with a name at each seat, null for none; empty when there was none
 * @param draft    draft effects could be used (docs/draft.md); off for games saved before them
 * @param turns    the last turn of a game of a tournament, its time limit: such a game is played to its end, also when the person is out of it; 0 for any other game
 * @param recursions limited play: how often each could shuffle their ash heap into their library ({@link com.github.enerccio.vtes.engine.Game#recursions}); 0 for any other game
 * @param cards    the scripts of its custom cards as it was played with them, by number: it is replayed with these, whatever the cards are now
 */
public record SavedGame(String id, String title, Instant saved, String version, long seed, int human, List<Deck> decks,
                        List<Bot> bots, List<String> answers, String result, boolean bargains, boolean pleas,
                        boolean traitors, List<BotPlan> plans, Map<Integer, String> cards, List<Origin> origins, List<Player> players, boolean draft, int turns, int recursions) {

    /**
     * A computer player with a name, as it was called then. What it remembered is not here: everybody can read a save.
     *
     * @param id      its uuid
     * @param memory  the uuid of what it remembered of the user whose game it was, null for none
     * @param version the version of it when the game began
     */
    public record Player(String id, String name, String memory, int version) {
    }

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
        players = java.util.Collections.unmodifiableList(new java.util.ArrayList<>(players));
    }

    public SavedGame(String id, String title, Instant saved, String version, long seed, int human, List<Deck> decks, List<Bot> bots, List<String> answers, String result,
                     boolean bargains, boolean pleas, boolean traitors, List<BotPlan> plans, Map<Integer, String> cards) {
        this(id, title, saved, version, seed, human, decks, bots, answers, result, bargains, pleas, traitors, plans, cards, List.of(), List.of(), false, 0, 0);
    }

    /** The same with draft effects, or without. */
    public SavedGame draft(boolean draft) {
        return new SavedGame(id, title, saved, version, seed, human, decks, bots, answers, result, bargains, pleas, traitors, plans, cards, origins, players, draft, turns, recursions);
    }

    /** The same as a game of a tournament that ends with that turn. */
    public SavedGame turns(int turns) {
        return new SavedGame(id, title, saved, version, seed, human, decks, bots, answers, result, bargains, pleas, traitors, plans, cards, origins, players, draft, turns, recursions);
    }

    /** The same as a game of limited play with so many recursions. */
    public SavedGame recursions(int recursions) {
        return new SavedGame(id, title, saved, version, seed, human, decks, bots, answers, result, bargains, pleas, traitors, plans, cards, origins, players, draft, turns, recursions);
    }

    /** The turn the game ends with at the latest, 0 for none. */
    public int turnLimit() {
        return turns > 0 ? turns : human < 0 ? ReplayService.TURN_LIMIT : 0;
    }

    /** The seat whose player's end is the end of the game, -1 for none. */
    public int only() {
        return turns > 0 ? -1 : human;
    }

    /** The cards as this game was played with them: of these, with their draft effects or without. */
    public CardRegistry registry(CardRegistry cards) {
        return draft ? cards.withDraft() : cards;
    }

    /** The same with what is known of its decks. */
    public SavedGame of(List<Origin> origins) {
        return new SavedGame(id, title, saved, version, seed, human, decks, bots, answers, result, bargains, pleas, traitors, plans, cards, origins, players, draft, turns, recursions);
    }

    /** The same with the computer players at its table. */
    public SavedGame with(List<Player> players) {
        return new SavedGame(id, title, saved, version, seed, human, decks, bots, answers, result, bargains, pleas, traitors, plans, cards, origins, players, draft, turns, recursions);
    }

    /** The computer player with a name at a seat, or null. */
    public Player player(int seat) {
        return seat < players.size() ? players.get(seat) : null;
    }

    /** Who played a seat, for people. */
    public String who(int seat) {
        Player p = player(seat);
        String bot = seat == human ? "a person" : seat < bots.size() && bots.get(seat) != null ? bots.get(seat).label() : "a bot";
        return p == null ? bot : p.name() + " (" + bot + ")";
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
