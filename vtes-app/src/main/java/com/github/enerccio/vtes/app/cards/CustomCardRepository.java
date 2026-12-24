package com.github.enerccio.vtes.app.cards;

import com.github.enerccio.llm.commons.domain.repository.OwnedRepository;
import com.github.enerccio.llm.commons.domain.security.model.User;

import java.util.Collection;
import java.util.Date;
import java.util.List;
import java.util.Map;

/** The repository of the users' cards, their versions and the numbers given to them. */
public interface CustomCardRepository extends OwnedRepository<CustomCard> {

    /** The last published version of every card the user may use, theirs or shared, not deleted; with its card. */
    List<CustomCardVersion> usable(User user) throws Exception;

    /** Of these numbers, those of {@link #usable}. */
    List<CustomCardVersion> usable(User user, Collection<Integer> numbers) throws Exception;

    /** The cards of the user that are in the trash, the last deleted first. */
    List<CustomCard> findDeleted(User user) throws Exception;

    /** The versions of a card, the last one first. */
    List<CustomCardVersion> versions(CustomCard card) throws Exception;

    CustomCardVersion saveVersion(CustomCardVersion version) throws Exception;

    /** What is known of a number, null when it was never given. */
    CustomCardNumber number(int number) throws Exception;

    /** The highest number ever given, null for none. */
    Integer lastNumber() throws Exception;

    CustomCardNumber saveNumber(CustomCardNumber number) throws Exception;

    /** The row ids of the cards of a set that are not in the trash, in their order. */
    List<Long> order(Long set) throws Exception;

    /** The numbers of all cards of the user, those in the trash too. */
    List<Integer> allNumbers(User user) throws Exception;

    /** The names of the user's published cards that are not in the trash, by the cards' numbers. */
    Map<Integer, String> publishedNames(User user) throws Exception;

    /**
     * Of these cards, those that do something else now than at that time: the script of the version they had then is another one than that of
     * the last. A card that had no version then is not among them.
     */
    List<Integer> playedDifferently(Collection<Integer> numbers, Date time) throws Exception;

    /** The numbers of the cards with these row ids. */
    List<Integer> numbers(Collection<Long> ids) throws Exception;
}
