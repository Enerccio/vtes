package com.github.enerccio.vtes.app.replay;

/** A saved game whose answers no longer lead through the same game, in words for people: the cards or the rules of the app are others now. */
public final class NoLongerReplays extends IllegalStateException {

    private NoLongerReplays(String message, Throwable cause) {
        super(message, cause);
    }

    /**
     * @param scripts the version of the card scripts now
     * @param turn    where the game was then, or 0
     * @param answers how many of the save's answers still fitted
     * @param what    what is the matter there: "the decision made then can't be made any more"
     */
    static NoLongerReplays at(SavedGame save, String scripts, int turn, int answers, String what, Throwable cause) {
        return new NoLongerReplays("This saved game can't be played through any more. " + (scripts.equals(save.version()) ? "The app plays by other rules" : "The cards of the app are written in another way")
                + " than when it was saved: after " + answers + " of its " + save.answers().size() + " decisions" + (turn > 0 ? ", on turn " + turn : "") + ", " + what + ".", cause);
    }
}
