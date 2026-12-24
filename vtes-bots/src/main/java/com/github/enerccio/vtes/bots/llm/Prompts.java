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
        return "THE RULES OF VAMPIRE: THE ETERNAL STRUGGLE (as a player learns them: \"you\" is the player of a deck)\n\n" + part("# The goal", "PART 2:") + "\n\n";
    }

    /** The second part of the player's prompt: how to play well, which every model with a seat is told. */
    static String advice() {
        return part("# The shape of a game", "PART 3:");
    }

    private static String part(String begins, String next) {
        String all = DeckNotes.resource("player-prompt.md");
        int from = all.indexOf(begins);
        int to = all.lastIndexOf("\n" + "=".repeat(20), all.indexOf(next));
        if (from < 0 || to < from) {
            throw new IllegalStateException("the player's prompt has no part from " + begins + " to " + next);
        }
        return all.substring(from, to).strip();
    }
}
