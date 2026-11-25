package com.github.enerccio.vtes.engine;

/**
 * Who answers a Methuselah's questions: a human, a scripted bot, an LLM bot or the judge, all through the same
 * interface. The agent sees only that player's view.
 */
public interface Agent {

    /** The id of one of the question's options. */
    String choose(PlayerView view, Question question);
}
