package com.github.enerccio.vtes.app.cards;

import com.github.enerccio.llm.commons.domain.service.OwnedService;
import com.github.enerccio.vtes.app.cards.CustomCardService.Own;
import com.github.enerccio.vtes.app.cards.CustomCardService.Published;
import com.github.enerccio.vtes.engine.Rarity;

import java.util.Collection;
import java.util.List;
import java.util.Map;

/**
 * The users' sets of their own cards. A card is in one set at most. The number of a card and the size of its set are counted from the order, never
 * given. What a user can't do is refused with an {@link IllegalArgumentException} whose text is for people.
 */
public interface CustomSetService extends OwnedService<CustomSet, CustomSetRepository> {

    /** A set of the current user, with how many cards are in it. */
    record Counted(CustomSet set, int cards) {
    }

    /**
     * A set that somebody shares, with those of its cards the user may use, in the set's order.
     *
     * @param owner the login of who made it
     * @param mine  it is the user's own
     */
    record Shown(String uuid, String name, String abbreviation, String symbol, String owner, boolean mine, List<Published> cards) {
    }

    /**
     * A set whose cards can be opened from boosters.
     *
     * @param owner null for the user's own
     * @param cards the numbers of its cards in their order, each with its rarity or null; of a set of others only the cards the user may use
     */
    record Rated(String uuid, String name, String owner, Map<Integer, Rarity> cards) {
    }

    // ---- reading ------------------------------------------------------------------------------------------------

    /** The sets of the current user, by name. */
    List<Counted> own() throws Exception;

    /** A set of the current user, null for any other. */
    CustomSet own(String uuid) throws Exception;

    /** The cards of a set of the current user, in their order; those in the trash are left out. */
    List<Own> cards(String uuid) throws Exception;

    /** The sets of others that are shared and have a card the current user may use, by name. */
    List<Shown> shared() throws Exception;

    /** The set behind a link: the current user's own, or a shared one; null for any other. */
    Shown visible(String uuid) throws Exception;

    /** The user's own sets, by name, then those {@link #shared}, with the rarities of their cards. */
    List<Rated> rated() throws Exception;

    // ---- changing -----------------------------------------------------------------------------------------------

    CustomSet create(String name) throws Exception;

    /**
     * Changes what the set is called and how it numbers its cards.
     *
     * @param abbreviation null for none
     * @param format       with {@code {position}} and {@code {total}}, null for {@link CustomSet#FORMAT}
     */
    void change(String uuid, String name, String abbreviation, String format) throws Exception;

    /** Gives the set the symbol that {@link CustomCardImages} keeps, or takes it away with null. */
    void symbol(String uuid, String symbol) throws Exception;

    /** Lets every user see the set with those of its cards they may use, or no longer. */
    void share(String uuid, boolean shared) throws Exception;

    /** Puts cards of the current user at the end of the set, in this order; from other sets too. Cards that are in it already stay where they are. */
    void add(String uuid, List<String> cards) throws Exception;

    /** Takes cards of the current user out of the sets they are in. Their rarity goes with that. */
    void takeOut(Collection<String> cards) throws Exception;

    /**
     * Moves cards within their set, in the order they have there, so that the first of them gets this number.
     *
     * @param number from 1; too large a one is the end
     */
    void move(String uuid, Collection<String> cards, int number) throws Exception;

    /** @param rarity null for none */
    void rarity(Collection<String> cards, Rarity rarity) throws Exception;

    // ---- the trash ----------------------------------------------------------------------------------------------

    /** Puts a set of the current user in the trash, or takes it out again. Its cards stay as they are; until it comes back they are in no set. */
    void trash(String uuid, boolean trashed) throws Exception;

    /** The sets of the current user that are in the trash, the last deleted first. */
    List<CustomSet> thrown() throws Exception;

    /** Removes a set of the current user that is in the trash for good, without its cards. */
    void remove(String uuid) throws Exception;
}
