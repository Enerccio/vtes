package com.github.enerccio.vtes.app.replay;

import com.github.enerccio.vtes.bots.DeckPlan;
import com.github.enerccio.vtes.bots.LlmAgent;
import com.github.enerccio.vtes.bots.RuleBot;
import com.github.enerccio.vtes.bots.SearchBot;
import com.github.enerccio.vtes.bots.llm.LlmClient;
import com.github.enerccio.vtes.bots.llm.Toolbox;
import com.github.enerccio.vtes.engine.Agent;

import java.util.function.BiFunction;
import java.util.function.Function;

/** The bots a seat can be played by. */
public enum Bot {
    RULES("Rule bot"),
    SEARCH("Search bot"),
    LOOKAHEAD("Lookahead bot"),
    /** Claude, asked through Claude Code's command line on this machine; it takes seconds over a decision. */
    CLAUDE("Claude Sonnet"),
    /** A model of an AI set up in the app, a local one above all. */
    LOCAL("Local model");

    private final String label;

    Bot(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }

    /** Fast enough to play a whole game while a page waits for it. */
    public boolean quick() {
        return !model();
    }

    /** Played by a language model. */
    public boolean model() {
        return this == CLAUDE || this == LOCAL;
    }

    /**
     * @param plans   the text of a deck's plan by the deck's name, or null: a model plays its deck to it
     * @param clients makes the client of a model's seat from its system prompt and tools; not used for the other bots
     * @param traitor a model's seat may break its promises when that decides something; the other bots always keep theirs
     * @param plan    what the other bots play their deck to
     */
    public Agent create(long seed, Function<String, String> plans, BiFunction<String, Toolbox, LlmClient> clients, boolean traitor, DeckPlan.Library plan) {
        return switch (this) {
            case RULES -> new RuleBot(seed, RuleBot.Params.DEFAULT, plan);
            case SEARCH -> new SearchBot(seed, SearchBot.Config.turnOnly(2).with(plan));
            case LOOKAHEAD -> new SearchBot(seed, SearchBot.Config.lookahead(4, SearchBot.ACTION).with(plan));
            case CLAUDE, LOCAL -> new LlmAgent(LlmAgent.Config.STORY.traitor(traitor), (system, tools) -> clients.apply(system, tools), plans,
                    new RuleBot(seed));
        };
    }
}
