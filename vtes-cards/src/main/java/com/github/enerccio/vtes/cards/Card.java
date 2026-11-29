package com.github.enerccio.vtes.cards;

import java.util.List;
import java.util.Map;

/** A card as the VEKN CSVs describe it. Immutable; the engine reads rules from scripts, never from these texts alone. */
public sealed interface Card {

    int id();

    String name();

    List<CardType> types();

    /** The CSV "Card Text", with {@code {…}} errata markup kept as is. */
    String text();

    /** The CSV "Set" column, split: each printing as {@code <set>:<rarity or precon>} ("Jyhad:C", "V5:PTo1"). */
    List<String> sets();

    /** The card was printed in the set (its abbreviation, as in vtessets.csv: "Jyhad", "V5"). */
    default boolean inSet(String set) {
        return sets().stream().anyMatch(p -> p.equals(set) || p.startsWith(set + ":"));
    }

    /** The rarities or precon slots of its printings in the set ("C", "U2", "R", "V", "PTo1"). */
    default List<String> rarities(String set) {
        return sets().stream().filter(p -> p.startsWith(set + ":")).map(p -> p.substring(set.length() + 1)).toList();
    }

    record Library(int id, String name, List<CardType> types, String clan, List<List<Discipline>> disciplines,
                   String poolCost, String bloodCost, String convictionCost, boolean burnOption, String text,
                   String requirement, String path, List<String> sets) implements Card {
    }

    record Crypt(int id, String name, CardType type, String clan, int capacity, String group,
                 Map<Discipline, Boolean> disciplines, String title, boolean advanced, String text, String path,
                 List<String> sets) implements Card {
        @Override
        public List<CardType> types() {
            return List.of(type);
        }
    }
}
