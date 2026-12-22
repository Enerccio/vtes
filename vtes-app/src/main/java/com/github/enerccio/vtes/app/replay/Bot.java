package com.github.enerccio.vtes.app.replay;

import com.github.enerccio.vtes.bots.LlmAgent;
import com.github.enerccio.vtes.bots.RuleBot;
import com.github.enerccio.vtes.bots.SearchBot;
import com.github.enerccio.vtes.bots.llm.ClaudeCli;
import com.github.enerccio.vtes.engine.Agent;

import java.util.function.Function;

/** The bots a seat can be played by. */
public enum Bot {
    RULES("Rule bot"),
    SEARCH("Search bot"),
    LOOKAHEAD("Lookahead bot"),
    /** Claude, asked through Claude Code's command line on this machine; it takes seconds over a decision. */
    CLAUDE("Claude Sonnet");

    private final String label;

    Bot(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }

    /** Fast enough to play a whole game while a page waits for it. */
    public boolean quick() {
        return this != CLAUDE;
    }

    /** @param plans the text of a deck's plan by the deck's name, or null: a model plays its deck to it */
    public Agent create(long seed, Function<String, String> plans) {
        return switch (this) {
            case RULES -> new RuleBot(seed);
            case SEARCH -> new SearchBot(seed, 2);
            case LOOKAHEAD -> new SearchBot(seed, SearchBot.Config.lookahead(4, SearchBot.ACTION));
            case CLAUDE -> new LlmAgent(LlmAgent.Config.STORY, (system, tools) -> new ClaudeCli(ClaudeCli.Config.SONNET_STORY, system, tools),
                    plans, new RuleBot(seed));
        };
    }
}
