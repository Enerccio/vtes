package com.github.enerccio.vtes.app.replay;

import com.github.enerccio.vtes.bots.RuleBot;
import com.github.enerccio.vtes.bots.SearchBot;
import com.github.enerccio.vtes.engine.Agent;

/** The bots a seat can be played by. */
public enum Bot {
    RULES("Rule bot"),
    SEARCH("Search bot"),
    LOOKAHEAD("Lookahead bot");

    private final String label;

    Bot(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }

    public Agent create(long seed) {
        return switch (this) {
            case RULES -> new RuleBot(seed);
            case SEARCH -> new SearchBot(seed, 2);
            case LOOKAHEAD -> new SearchBot(seed, SearchBot.Config.lookahead(4, SearchBot.ACTION));
        };
    }
}
