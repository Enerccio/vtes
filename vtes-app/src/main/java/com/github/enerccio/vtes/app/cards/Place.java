package com.github.enerccio.vtes.app.cards;

/**
 * Where a card is in a set of its designer's.
 *
 * @param set    the set's uuid
 * @param name   the set's name
 * @param number from 1; the cards in the trash don't count
 * @param total  how many cards the set has
 * @param printed the number as the set writes it
 * @param symbol the set's symbol, or null
 */
public record Place(String set, String name, int number, int total, String printed, String symbol) {
}
