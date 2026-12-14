package com.github.enerccio.vtes.cards;

import java.util.Optional;

/** A discipline at inferior or superior level, written {@code [aus]} / {@code [AUS]} in card text and scripts. */
public record DisciplineLevel(Discipline discipline, boolean superior) {

    /**
     * Parses {@code aus}, {@code AUS}, {@code [aus]}. All lowercase is inferior, all uppercase superior; mixed case is
     * not a level.
     */
    public static Optional<DisciplineLevel> parse(String text) {
        String s = text.trim();
        if (s.startsWith("[") && s.endsWith("]")) {
            s = s.substring(1, s.length() - 1);
        }
        // "[FLIGHT]" in card text: flight has one level
        if (s.equals("FLIGHT")) {
            return Optional.of(new DisciplineLevel(Discipline.FLIGHT, false));
        }
        boolean lower = s.equals(s.toLowerCase(java.util.Locale.ROOT));
        boolean upper = s.equals(s.toUpperCase(java.util.Locale.ROOT));
        if (lower == upper || s.length() > 4) {
            return Optional.empty();
        }
        return Discipline.find(s).map(d -> new DisciplineLevel(d, upper));
    }

    @Override
    public String toString() {
        String a = discipline.abbreviation();
        return "[" + (superior ? a.toUpperCase(java.util.Locale.ROOT) : a) + "]";
    }
}
