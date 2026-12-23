package com.github.enerccio.vtes.bots.llm;

import com.fasterxml.jackson.databind.JsonNode;

import java.util.List;

/** The tools a model is given, and the one of them that takes its answer: a seat's ({@link PlayerTools}) or a deck's ({@link DeckTools}). */
public interface Toolbox {

    List<PlayerTools.Tool> tools();

    /** Runs a tool. A mistake of the model comes back as text it can act on. */
    String call(String name, JsonNode in);

    /** Whether what was asked for has been handed in. */
    boolean answered();

    /** Whether it was handed in since this was last asked: true once for each answer. */
    boolean takeFresh();

    /** How often the model may be asked again after tool calls, before what it was asked counts as unanswered. */
    default int rounds() {
        return 12;
    }

    /** Whether the model answers in words, not through a tool: when its rounds are used up it is asked once more, without tools. */
    default boolean words() {
        return false;
    }
}
