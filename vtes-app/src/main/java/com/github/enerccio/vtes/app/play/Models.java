package com.github.enerccio.vtes.app.play;

import com.github.enerccio.vtes.bots.llm.ClaudeCli;
import com.github.enerccio.vtes.bots.llm.LlmClient;
import com.github.enerccio.vtes.bots.llm.Toolbox;
import com.github.enerccio.vtes.engine.Deck;

/** Where a game's model seats get their model: Claude's command line, or an AI set up in the app ({@link PlatformModels}). */
public interface Models {

    /**
     * Whose prompts these are. A model server that keeps prompt caches keeps one for each: the seats of a game take turns on
     * one GPU, and each finds its own prompt still read when its turn comes.
     *
     * @param game what tells the game from others; the same when it is carried on
     * @param deck what tells the seat's deck from others
     */
    record Seat(String game, int seat, String deck) {
        /** Stands for a deck studied outside a game. */
        public static Seat study(Deck deck) {
            return new Seat("study", 0, LiveGame.hash(deck));
        }

        /** Stands for a conversation about a deck, by its id: all its questions begin with the same prompt. */
        public static Seat talk(String id) {
            return new Seat("talk:" + id, 0, "");
        }

        /** The text the cache's key is made of. */
        public String key() {
            return "game:" + game + "/seat:" + seat + "/deck:" + deck;
        }
    }

    /** The client a seat plays through. */
    LlmClient client(Seat seat, String system, Toolbox tools);

    /** The client that works out a deck's strategy ({@link com.github.enerccio.vtes.bots.llm.DeckStudy}). */
    LlmClient strategist(Seat seat, String system, Toolbox tools);

    /**
     * The client that answers a person's question about a deck in words ({@link LlmClient#listen}).
     *
     * @param review the question is a full review, which takes long
     */
    LlmClient assistant(Seat seat, boolean review, String system, Toolbox tools);

    /**
     * One text, with no tools: a round's summary, the lessons of a game.
     *
     * @param careful written once and read often: more thought is worth it
     */
    String write(Seat seat, boolean careful, String system, String message);

    /** The folder among the deck notes these models keep theirs in, empty for the folder itself: a model learns from its own games. */
    default String notes() {
        return "";
    }

    /** Claude Sonnet through {@code claude -p}, which keeps its own caches. */
    Models CLAUDE = new Models() {
        @Override
        public LlmClient client(Seat seat, String system, Toolbox tools) {
            return new ClaudeCli(ClaudeCli.Config.SONNET_STORY, system, tools);
        }

        @Override
        public LlmClient strategist(Seat seat, String system, Toolbox tools) {
            return new ClaudeCli(ClaudeCli.Config.STRATEGY, system, tools);
        }

        @Override
        public LlmClient assistant(Seat seat, boolean review, String system, Toolbox tools) {
            return new ClaudeCli(review ? ClaudeCli.Config.REVIEW : ClaudeCli.Config.ASSISTANT, system, tools);
        }

        @Override
        public String write(Seat seat, boolean careful, String system, String message) {
            return ClaudeCli.write(careful ? ClaudeCli.Config.STUDY : ClaudeCli.Config.SONNET, system, message);
        }
    };
}
