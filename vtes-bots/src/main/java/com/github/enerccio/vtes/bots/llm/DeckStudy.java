package com.github.enerccio.vtes.bots.llm;

import com.github.enerccio.vtes.bots.LlmAgent;
import com.github.enerccio.vtes.engine.CardRegistry;
import com.github.enerccio.vtes.engine.Deck;

import java.util.Map;
import java.util.function.BiFunction;
import java.util.function.Consumer;

/**
 * A model works out how to play a deck: it reads the deck, looks things up and counts with {@link DeckTools}, and hands in a
 * strategy whose combinations are checked against the deck. The strategy stands in its prompt when it plays the deck.
 */
public final class DeckStudy {

    private static final int TRIES = 3;

    private DeckStudy() {
    }

    /**
     * What the model is given besides the deck; each may be null.
     *
     * @param botPlan the plan of the scripted bots
     * @param before  its strategy so far, to be improved
     * @param lessons the lessons of its games with the deck
     * @param wish    what a person tells it about the deck
     */
    public record Given(String botPlan, String before, String lessons, String wish) {
        public static final Given NOTHING = new Given(null, null, null, null);
    }

    /** @param calls how often it called each tool */
    public record Result(String strategy, Map<String, Integer> calls, LlmClient.Usage usage) {
    }

    /**
     * Has the strategy written; it takes minutes.
     *
     * @param clients  makes the model's client from its system prompt and tools
     * @param progress told in words what the model does
     * @throws LlmClient.LlmException when none was handed in
     */
    public static Result write(CardRegistry registry, Deck deck, Given given, BiFunction<String, Toolbox, LlmClient> clients,
                               Consumer<String> progress) {
        DeckTools tools = new DeckTools(registry, deck, progress);
        try (LlmClient client = clients.apply(LlmAgent.system(registry, deck, null) + "\n\n" + DeckNotes.resource("study-prompt.md"), tools)) {
            String message = message(given);
            for (int i = 0; i < TRIES && !tools.answered(); i++) {
                client.ask(message);
                message = "No strategy was handed in. Finish it and call submit_strategy.";
            }
            if (!tools.answered()) {
                throw new LlmClient.LlmException("no strategy was handed in", false, null);
            }
            return new Result(tools.strategy(), tools.calls(), client.usage());
        }
    }

    private static String message(Given g) {
        StringBuilder b = new StringBuilder("Work out the strategy for the deck, then hand it in with submit_strategy.");
        part(b, "FROM THE DECK'S OWNER (follow it, unless the cards can't do it)", g.wish());
        part(b, "THE PLAN FOR THE SIMPLE BOT", g.botPlan());
        part(b, "YOUR STRATEGY SO FAR (improve it: keep what is right, correct what is wrong or missing)", g.before());
        part(b, "LESSONS FROM YOUR GAMES WITH THE DECK", g.lessons());
        return b.toString();
    }

    private static void part(StringBuilder b, String title, String text) {
        if (text != null && !text.isBlank()) {
            b.append("\n\n").append(title).append('\n').append(text.strip());
        }
    }
}
