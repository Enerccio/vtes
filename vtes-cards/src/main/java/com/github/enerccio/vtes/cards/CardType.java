package com.github.enerccio.vtes.cards;

import java.util.Locale;
import java.util.Optional;

/** Card types as the CSVs name them. A library card can have two ("Action Modifier/Combat"). */
public enum CardType {
    ACTION("Action"),
    ACTION_MODIFIER("Action Modifier"),
    REACTION("Reaction"),
    COMBAT("Combat"),
    POLITICAL_ACTION("Political Action"),
    EQUIPMENT("Equipment"),
    ALLY("Ally"),
    RETAINER("Retainer"),
    MASTER("Master"),
    EVENT("Event"),
    POWER("Power"),
    CONVICTION("Conviction"),
    VAMPIRE("Vampire"),
    IMBUED("Imbued");

    private final String csvName;

    CardType(String csvName) {
        this.csvName = csvName;
    }

    public String csvName() {
        return csvName;
    }

    /** "Action Modifier", "ACTION MODIFIER" (the card-text marker) and "action_modifier" all match. */
    public static Optional<CardType> find(String name) {
        String key = name.trim().replace('_', ' ');
        for (CardType t : values()) {
            if (t.csvName.equalsIgnoreCase(key)) {
                return Optional.of(t);
            }
        }
        return Optional.empty();
    }

    /** Cards a minion plays (so the card has an acting or reacting minion). */
    public boolean playedByMinion() {
        return switch (this) {
            case ACTION, ACTION_MODIFIER, REACTION, COMBAT, POLITICAL_ACTION, EQUIPMENT, ALLY, RETAINER -> true;
            default -> false;
        };
    }

    public boolean crypt() {
        return this == VAMPIRE || this == IMBUED;
    }

    @Override
    public String toString() {
        return csvName.toUpperCase(Locale.ROOT);
    }
}
