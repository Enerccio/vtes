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

    record Library(int id, String name, List<CardType> types, String clan, List<List<Discipline>> disciplines,
                   String poolCost, String bloodCost, String convictionCost, boolean burnOption, String text,
                   String requirement, String path) implements Card {
    }

    record Crypt(int id, String name, CardType type, String clan, int capacity, String group,
                 Map<Discipline, Boolean> disciplines, String title, boolean advanced, String text, String path) implements Card {
        @Override
        public List<CardType> types() {
            return List.of(type);
        }
    }
}
