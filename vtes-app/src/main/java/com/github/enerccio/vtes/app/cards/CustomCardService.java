package com.github.enerccio.vtes.app.cards;

import com.github.enerccio.llm.commons.domain.security.model.User;
import com.github.enerccio.llm.commons.domain.service.OwnedService;
import com.github.enerccio.vtes.engine.Rarity;

import java.nio.charset.StandardCharsets;
import java.util.Collection;
import java.util.Date;
import java.util.List;
import java.util.UUID;

/**
 * The cards the users make. The owner works on a draft and publishes versions of it; what others get, of a shared card, is its last
 * published version ({@link Published}) and nothing else. What a user can't do is refused with an {@link IllegalArgumentException} whose text is for people.
 */
public interface CustomCardService extends OwnedService<CustomCard, CustomCardRepository> {

    /**
     * A card of the current user.
     *
     * @param published its last published version, null when there is none
     * @param changed   the draft is another one than that version
     * @param place     where it is in a set, or null
     * @param printed   what the picture of the draft shows of the set
     */
    record Own(CustomCard card, CustomCardVersion published, boolean changed, Place place, Printed printed) {

        /** The published picture shows another number or symbol than the set gives the card now. */
        public boolean renumbered() {
            return published != null && !published.printed().equals(printed);
        }

        /** Known by this: the draft, its look and its art as they are now. */
        public String state() {
            String all = String.join("\u0000", card.getDraft(), card.look().json(), String.valueOf(card.getDraftArt()));
            return UUID.nameUUIDFromBytes(all.getBytes(StandardCharsets.UTF_8)).toString();
        }
    }

    /** What was to be kept was written over something its writer hadn't seen: another window changed it. */
    final class Stale extends IllegalArgumentException {
        Stale() {
            super("The card was changed in another window.");
        }
    }

    /**
     * A card as others may use it.
     *
     * @param uuid  the card's, which links to it
     * @param owner the login of who made it
     * @param mine  it is the user's own
     */
    record Published(String uuid, int number, String owner, boolean mine, boolean shared, boolean crypt, CustomCardVersion version) {
        public String name() {
            return version.getName();
        }
    }

    // ---- reading ------------------------------------------------------------------------------------------------

    /** The cards of the current user, by name. */
    List<Own> own() throws Exception;

    /** A card of the current user, null for any other. */
    Own own(String uuid) throws Exception;

    /** These cards of the current user, in this order, with what belongs to them. */
    List<Own> own(List<CustomCard> cards) throws Exception;

    /** The numbers of all cards of the current user, those in the trash too. */
    List<Integer> allNumbers() throws Exception;

    /** The cards other users share, by name. */
    List<Published> shared() throws Exception;

    /** The card behind a link: the current user's own once published, or a shared one; null for any other. */
    Published visible(String uuid) throws Exception;

    /** Every published card the user may use: their own and the shared ones. */
    List<Published> usable(User user) throws Exception;

    /** Of these numbers, the published cards the user may use. */
    List<Published> usable(User user, Collection<Integer> numbers) throws Exception;

    /**
     * Why the user can't use the card of that number, for people, null when they can. A card that was never shared is not
     * named to anyone but its maker.
     */
    String why(User user, int number) throws Exception;

    /** What the user may call the card of that number: its name when it is theirs or was shared once, else null. */
    String name(User user, int number) throws Exception;

    /** Of these cards, those whose script is another one now than what was published at that time. */
    List<Integer> playedDifferently(Collection<Integer> numbers, Date time) throws Exception;

    /** The versions of a card of the current user, the last one first; none for a card of others. */
    List<CustomCardVersion> versions(String uuid) throws Exception;

    // ---- making -------------------------------------------------------------------------------------------------

    /** A new card of the current user, with little in it. */
    Own create(String name, boolean crypt) throws Exception;

    /** A new card of the current user that begins as this one. */
    Own create(String name, Skeleton as) throws Exception;

    /**
     * A new card that begins as a copy: of an official card, or of a custom one the current user may use, with its look. The art of a custom card is
     * copied by {@link CustomCardImages#copy}, which calls this.
     */
    Own copy(int number) throws Exception;

    /**
     * A new card of the current user from a script and a look that came from elsewhere ({@link CardFile}). It gets a number of its own; its art is
     * given by {@link CustomCardImages#read}, which calls this.
     */
    Own read(String script, Look look) throws Exception;

    /**
     * What an import has for a card beside its script and look.
     *
     * @param source     the card's id where it came from
     * @param hash       of what it was made of there
     * @param unfinished as {@link #unfinished}, or null
     */
    record Origin(String source, String hash, Rarity rarity, String unfinished) {
    }

    /**
     * Makes a card of what an import has, or writes that over the draft of one. A new card gets a number of its own; the art is given apart, and
     * {@link #arrived} ends it.
     *
     * @param uuid the card of the current user that becomes this one, null for a new card; its rarity stays when it has one
     */
    Own arrive(String uuid, String script, Look look, Origin origin) throws Exception;

    /** Remembers the draft as it is now as the one the import left: whatever differs from it later was changed here. */
    void arrived(String uuid) throws Exception;

    /** Says what still has to be done before the card may be published; null for nothing. */
    void unfinished(String uuid, String what) throws Exception;

    /**
     * Keeps the draft, whatever state the script is in. The number in it is the card's own, which publishing checks.
     *
     * @param look null leaves it as it is
     */
    Own draft(String uuid, String script, Look look) throws Exception;

    /**
     * The same, unless somebody else changed the draft meanwhile.
     *
     * @param seen {@link Own#state} as the writer last saw it
     * @throws Stale when it is another one now
     */
    Own draft(String uuid, String script, Look look, String seen) throws Exception;

    /** Makes a version the draft again: its script, look and art. */
    Own restore(String uuid, int version) throws Exception;

    /** Gives the draft art that {@link CustomCardImages} keeps, or takes it away with null. */
    void art(String uuid, String art) throws Exception;

    /**
     * Keeps the designer's notes.
     *
     * @param seen the notes as the writer last saw them
     * @throws Stale when they are others now
     */
    void notes(String uuid, String notes, String seen) throws Exception;

    /** Why the draft can't be published, for people; empty when it can. */
    List<String> obstacles(String uuid) throws Exception;

    /** Makes the draft the version that decks use; the last version is returned when nothing changed, neither in the draft nor in what it shows of its set. */
    CustomCardVersion publish(String uuid, String label) throws Exception;

    /** Gives a version a label, or takes it away. */
    void label(String uuid, int version, String label) throws Exception;

    /** Lets every user see, copy and use the published card, or no longer. */
    void share(String uuid, boolean shared) throws Exception;

    // ---- the trash ----------------------------------------------------------------------------------------------

    /**
     * Puts a card of the current user in the trash, or takes it out again. A published card stays there while another one of the user's
     * has its name.
     */
    void trash(String uuid, boolean trashed) throws Exception;

    /** The cards of the current user that are in the trash, the last deleted first. */
    List<CustomCard> thrown() throws Exception;

    /** Removes a card of the current user that is in the trash for good, with its versions, art and pictures. Its number stays taken. */
    void remove(String uuid) throws Exception;
}
