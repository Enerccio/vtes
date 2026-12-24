package com.github.enerccio.vtes.engine;

import java.util.Optional;
import java.util.stream.Stream;

/** How often a card comes out of a booster: which of its set's sheets it is printed on. A card that is only in precons, promos and boxes has none. */
public enum Rarity {
    COMMON('C', "common"), UNCOMMON('U', "uncommon"), RARE('R', "rare"), VAMPIRE('V', "vampire");

    private final char code;
    private final String word;

    Rarity(char code, String word) {
        this.code = code;
        this.word = word;
    }

    /** As the lists of cards write it: C, U, R, V. */
    public char code() {
        return code;
    }

    /** For people, in the middle of a sentence. */
    public String word() {
        return word;
    }

    public static Optional<Rarity> of(char code) {
        return Stream.of(values()).filter(r -> r.code == code).findFirst();
    }
}
