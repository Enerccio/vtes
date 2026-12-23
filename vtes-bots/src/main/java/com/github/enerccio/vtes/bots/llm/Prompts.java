package com.github.enerccio.vtes.bots.llm;

/** The system prompts of the models that help a person with a deck; the rules in them are those the players of a seat learn. */
public final class Prompts {

    private static final String RULES = rules();

    private Prompts() {
    }

    /** For answering questions about a deck in a chat. */
    public static String assistant() {
        return RULES + DeckNotes.resource("assistant-prompt.md");
    }

    /** For the full review of a deck. */
    public static String review() {
        return RULES + DeckNotes.resource("review-prompt.md");
    }

    /** The first part of the player's prompt: the rules of the game, without how to play it well. */
    private static String rules() {
        String all = DeckNotes.resource("player-prompt.md");
        String line = "=".repeat(20);
        int from = all.indexOf("# The goal");
        int to = all.lastIndexOf("\n" + line, all.indexOf("PART 2:"));
        if (from < 0 || to < from) {
            throw new IllegalStateException("the player's prompt has no part with the rules");
        }
        return "THE RULES OF VAMPIRE: THE ETERNAL STRUGGLE (as a player learns them: \"you\" is the player of a deck)\n\n" + all.substring(from, to).strip() + "\n\n";
    }
}
