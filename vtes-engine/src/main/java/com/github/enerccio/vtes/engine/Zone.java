package com.github.enerccio.vtes.engine;

/**
 * Where a card is. Each zone but {@link #ON_CARD} belongs to one Methuselah's area; a card on a minion lives in its
 * host's list of attached cards. Library and crypt lists are ordered top first.
 */
public enum Zone {
    LIBRARY, HAND, CRYPT, UNCONTROLLED, READY, TORPOR, ASH_HEAP, REMOVED,
    /** Master cards in play (locations, titles) in their controller's area. */
    IN_PLAY,
    /** Played and set aside until it resolves (an action card, Rulebook p. 25). */
    SET_ASIDE,
    /**
     * Contested unique cards (Rulebook p. 17): face down and out of play in their controller's area, with the cards and
     * counters on them, until the contest ends.
     */
    CONTESTED,
    ON_CARD,
    /** Stored face down and out of play on another card (Shilmulo Tarot), in its holder's {@code stored} list. */
    STORED,
    /**
     * Imbued with no life left (the VEKN imbued appendix): "controlled but not ready", in place of torpor, with the cards
     * on them.
     */
    INCAPACITATED;

    /** The controlled region: minions here are controlled (Rulebook p. 14), an incapacitated imbued too. */
    public boolean controlled() {
        return this == READY || this == TORPOR || this == INCAPACITATED;
    }
}
