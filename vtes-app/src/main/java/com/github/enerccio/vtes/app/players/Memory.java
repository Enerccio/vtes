package com.github.enerccio.vtes.app.players;

import java.util.ArrayList;
import java.util.List;

/**
 * What a computer player remembers, with its earlier versions.
 *
 * @param last     the number of the last version there ever was
 * @param versions the latest first, at most {@value #KEPT}
 */
public record Memory(int last, List<Version> versions) {

    static final int KEPT = 20;
    static final Memory EMPTY = new Memory(0, List.of());

    /** Where a version came from. */
    public enum By {
        /** The player wrote it after a game. */
        GAME,
        /** A person wrote it. */
        PERSON,
        /** A person cleared it. */
        CLEARED
    }

    /**
     * @param at    when, in milliseconds since 1970
     * @param game  the id of the saved game it was written after, or null
     * @param about that game, for people, or null
     */
    public record Version(int number, long at, By by, String game, String about, String text) {
        @Override
        public String toString() {
            return "Version[" + number + ", " + by + ", " + (text == null ? 0 : text.length()) + " characters]"; // never in a log
        }
    }

    public Memory {
        versions = versions == null ? List.of() : List.copyOf(versions);
    }

    /** The memory as it is, empty for none. */
    public String text() {
        return versions.isEmpty() ? "" : versions.getFirst().text();
    }

    /** A version's text, or null when it isn't kept. */
    public String text(int number) {
        return versions.stream().filter(v -> v.number() == number).map(Version::text).findFirst().orElse(null);
    }

    /** Whether the player has written down what it learned in that game. */
    boolean has(String game) {
        return game != null && versions.stream().anyMatch(v -> game.equals(v.game()));
    }

    Memory next(By by, String game, String about, String text) {
        List<Version> all = new ArrayList<>(versions);
        all.addFirst(new Version(last + 1, System.currentTimeMillis(), by, game, about, text));
        return new Memory(last + 1, all.subList(0, Math.min(KEPT, all.size())));
    }
}
