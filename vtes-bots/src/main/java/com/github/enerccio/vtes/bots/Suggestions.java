package com.github.enerccio.vtes.bots;

import com.github.enerccio.vtes.dsl.ir.Ir;

import java.util.List;

/**
 * What {@link DeckAdvisor} found for a deck. None of it says that a card makes the deck better: it says what other decks do. Only games
 * can tell more ({@link DeckTrial}).
 *
 * @param compared with which decks
 * @param gaps     what the deck has little of, or too much, beside them; the widest gap first
 * @param together cards they play and the deck doesn't, the most played first
 * @param cuts     cards of the deck that none of them plays, the least played anywhere first
 */
public record Suggestions(Compared compared, List<Gap> gaps, List<Add> together, List<Cut> cuts) {

    /** Which decks the deck is compared with. */
    public enum Against {
        /** Decks of the archive that won with a similar crypt. */
        SIMILAR("winning decks with a similar crypt"),
        /** Every deck of the archive: too few have a similar crypt. */
        WINNERS("winning decks of every kind"),
        /** The tournament decks of the app: there is no archive. */
        BUNDLED("tournament decks that come with the app");

        private final String text;

        Against(String text) {
            this.text = text;
        }

        public String text() {
            return text;
        }
    }

    /**
     * @param decks   how many they are
     * @param closest with {@link Against#SIMILAR} the decks themselves, the most similar first; empty otherwise
     * @param from    the year of the oldest of them, with {@code to} the newest; 0 when not known
     * @param library the part of the deck's library that such a deck has too, on average; 0 when there are none
     */
    public record Compared(Against against, int decks, List<WinningDecks.Similar> closest, int from, int to, double library) {

        /** Less in common than this is another way to play the crypt, and what those decks play may not fit it. */
        private static final double UNLIKE = 0.22;

        public boolean unlike() {
            return against == Against.SIMILAR && library < UNLIKE;
        }
    }

    public enum Kind {
        /** Cards for a purpose ({@link CardRoles}). */
        ROLE,
        /** Cards of a type. */
        TYPE,
        /** A Discipline of the crypt that no card uses. */
        DISCIPLINE,
        /** A card nobody in the crypt can play. */
        UNPLAYABLE
    }

    /**
     * Something the deck has much less or much more of than the others.
     *
     * @param what   in words ("Gains pool")
     * @param reason the comparison, in words
     * @param has    how many cards the deck has for it
     * @param low    a quarter of the others have this many or fewer, in a library of the deck's size
     * @param high   a quarter have this many or more
     * @param cards  what the crypt can play for it, the most played first; empty where the deck has more than the others
     * @param out    the card it is about, for {@link Kind#UNPLAYABLE}; null otherwise
     */
    public record Gap(Kind kind, String what, String reason, int has, int low, int high, List<Add> cards, Ir.CardProgram out) {
    }

    /**
     * A card that could come in.
     *
     * @param copies   how many more
     * @param has      how many the deck has
     * @param vampires how many of the crypt can play it, -1 when it takes nobody in particular, or for a crypt card
     * @param decks    how many of the compared decks play it
     * @param of       how many those are
     * @param usual    the copies such a deck usually has
     * @param reason   all of this in words
     * @param out      the card to go out for it, for a start; null when there is room
     */
    public record Add(Ir.CardProgram card, int copies, int has, int vampires, int decks, int of, int usual, String reason, Ir.CardProgram out) {
    }

    /**
     * A card none of the compared decks plays.
     *
     * @param copies     in the deck
     * @param everywhere how many of all the decks known play it
     */
    public record Cut(Ir.CardProgram card, int copies, int everywhere, String reason) {
    }
}
