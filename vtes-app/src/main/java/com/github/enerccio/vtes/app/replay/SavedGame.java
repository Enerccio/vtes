package com.github.enerccio.vtes.app.replay;

import com.github.enerccio.vtes.engine.CardRegistry;
import com.github.enerccio.vtes.engine.Deck;
import com.github.enerccio.vtes.engine.Game;

import java.time.Instant;
import java.util.List;
import java.util.Map;

/**
 * A game saved to be replayed: the decks, the seed and every answer given, by option id, which replay it exactly (the
 * engine is deterministic). {@code version} is the card scripts' version when it was played; a replay under other
 * scripts may stop matching.
 *
 * @param id     the file's name (without its extension), unique
 * @param humans the seats that people sat down at, in order; empty for a game of bots
 * @param bots   the bot of each seat, null for a person's; empty when the save doesn't say (saved before bots were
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
 * @param left     the seats whose people left the game for a bot, in the order they did
 * @param cards    the scripts of its custom cards as it was played with them, by number: it is replayed with these, whatever the cards are now
 */
public record SavedGame(String id, String title, Instant saved, String version, long seed, List<Integer> humans, List<Deck> decks,
                        List<Bot> bots, List<String> answers, String result, boolean bargains, boolean pleas,
                        boolean traitors, List<BotPlan> plans, Map<Integer, String> cards, List<Origin> origins, List<Player> players, boolean draft, int turns, int recursions, List<Left> left) {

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

    /**
     * A person who left the game: the bot plays the seat from there to the end.
     *
     * @param answer how many answers the game had by then
     */
    public record Left(int seat, int answer, Bot bot) {
    }

    public SavedGame {
        humans = List.copyOf(humans);
        left = List.copyOf(left);
        decks = List.copyOf(decks);
        bots = java.util.Collections.unmodifiableList(new java.util.ArrayList<>(bots));
        answers = List.copyOf(answers);
        plans = java.util.Collections.unmodifiableList(new java.util.ArrayList<>(plans));
        cards = java.util.Collections.unmodifiableMap(new java.util.TreeMap<>(cards));
        origins = java.util.Collections.unmodifiableList(new java.util.ArrayList<>(origins));
        players = java.util.Collections.unmodifiableList(new java.util.ArrayList<>(players));
    }

    /** @param human the seat of the person, -1 for none */
    public SavedGame(String id, String title, Instant saved, String version, long seed, int human, List<Deck> decks, List<Bot> bots, List<String> answers, String result,
                     boolean bargains, boolean pleas, boolean traitors, List<BotPlan> plans, Map<Integer, String> cards) {
        this(id, title, saved, version, seed, human < 0 ? List.of() : List.of(human), decks, bots, answers, result, bargains, pleas, traitors, plans, cards, List.of(), List.of(), false, 0, 0, List.of());
    }

    /** The same with draft effects, or without. */
    public SavedGame draft(boolean draft) {
        return new SavedGame(id, title, saved, version, seed, humans, decks, bots, answers, result, bargains, pleas, traitors, plans, cards, origins, players, draft, turns, recursions, left);
    }

    /** The same as a game of a tournament that ends with that turn. */
    public SavedGame turns(int turns) {
        return new SavedGame(id, title, saved, version, seed, humans, decks, bots, answers, result, bargains, pleas, traitors, plans, cards, origins, players, draft, turns, recursions, left);
    }

    /** The same as a game of limited play with so many recursions. */
    public SavedGame recursions(int recursions) {
        return new SavedGame(id, title, saved, version, seed, humans, decks, bots, answers, result, bargains, pleas, traitors, plans, cards, origins, players, draft, turns, recursions, left);
    }

    /** The turn the game ends with at the latest, 0 for none. */
    public int turnLimit() {
        return turns > 0 ? turns : humans.isEmpty() ? ReplayService.TURN_LIMIT : 0;
    }

    /** The people still at the table when it was saved: those who did not leave. */
    public List<Integer> people() {
        return humans.stream().filter(s -> left.stream().noneMatch(l -> l.seat() == s)).toList();
    }

    /** Whether the game ends as it stands because all its people are ousted: what the others would make of it is of no use to them, but in a tournament. */
    public boolean leftBy(Game g) {
        return turns == 0 && !humans.isEmpty() && people().stream().allMatch(s -> g.player(s).ousted());
    }

    /** The seats of its people as a save writes them: "2", "0,3", -1 for none. */
    public String seats() {
        return humans.isEmpty() ? "-1" : String.join(",", humans.stream().map(String::valueOf).toList());
    }

    /** A game of several people that is not over. Its answers and its replay show what is hidden from them, so nobody gets to see it yet. */
    public boolean withheld() {
        return humans.size() > 1 && result == null;
    }

    /** The same with the people who sit in it and those of them who left. */
    public SavedGame people(List<Integer> humans, List<Left> left) {
        return new SavedGame(id, title, saved, version, seed, humans, decks, bots, answers, result, bargains, pleas, traitors, plans, cards, origins, players, draft, turns, recursions, left);
    }

    /** The cards as this game was played with them: of these, with their draft effects or without. */
    public CardRegistry registry(CardRegistry cards) {
        return draft ? cards.withDraft() : cards;
    }

    /** The same under another id and title. */
    public SavedGame as(String id, String title) {
        return new SavedGame(id, title, saved, version, seed, humans, decks, bots, answers, result, bargains, pleas, traitors, plans, cards, origins, players, draft, turns, recursions, left);
    }

    /** The same, ended where it stands. */
    public SavedGame ended(String result) {
        return new SavedGame(id, title, saved, version, seed, humans, decks, bots, answers, result, bargains, pleas, traitors, plans, cards, origins, players, draft, turns, recursions, left);
    }

    /** The same with what is known of its decks. */
    public SavedGame of(List<Origin> origins) {
        return new SavedGame(id, title, saved, version, seed, humans, decks, bots, answers, result, bargains, pleas, traitors, plans, cards, origins, players, draft, turns, recursions, left);
    }

    /** The same with the computer players at its table. */
    public SavedGame with(List<Player> players) {
        return new SavedGame(id, title, saved, version, seed, humans, decks, bots, answers, result, bargains, pleas, traitors, plans, cards, origins, players, draft, turns, recursions, left);
    }

    /** The computer player with a name at a seat, or null. */
    public Player player(int seat) {
        return seat < players.size() ? players.get(seat) : null;
    }

    /** Who played a seat, for people. */
    public String who(int seat) {
        Player p = player(seat);
        Left gone = left.stream().filter(l -> l.seat() == seat).findFirst().orElse(null);
        String bot = gone != null ? "a person, then " + gone.bot().label() : humans.contains(seat) ? "a person" : seat < bots.size() && bots.get(seat) != null ? bots.get(seat).label() : "a bot";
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

    /** The bot of a seat other than a person's; a save that doesn't say had the rule bot (the play page's default). */
    public Bot bot(int seat) {
        return seat < bots.size() && bots.get(seat) != null ? bots.get(seat) : Bot.RULES;
    }
}
