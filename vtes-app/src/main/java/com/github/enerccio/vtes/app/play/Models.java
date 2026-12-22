package com.github.enerccio.vtes.app.play;

import com.github.enerccio.vtes.bots.llm.ClaudeCli;
import com.github.enerccio.vtes.bots.llm.LlmClient;
import com.github.enerccio.vtes.bots.llm.PlayerTools;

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
        /** The text the cache's key is made of. */
        public String key() {
            return "game:" + game + "/seat:" + seat + "/deck:" + deck;
        }
    }

    /** The client a seat plays through. */
    LlmClient client(Seat seat, String system, PlayerTools tools);

    /**
     * One text, with no tools: a round's summary, a deck's study, the lessons of a game.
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
        public LlmClient client(Seat seat, String system, PlayerTools tools) {
            return new ClaudeCli(ClaudeCli.Config.SONNET_STORY, system, tools);
        }

        @Override
        public String write(Seat seat, boolean careful, String system, String message) {
            return ClaudeCli.write(careful ? ClaudeCli.Config.STUDY : ClaudeCli.Config.SONNET, system, message);
        }
    };
}
