package com.github.enerccio.vtes.app.cards;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.github.enerccio.vtes.app.cards.draw.Frames;

import java.util.regex.Pattern;

/**
 * What only the picture of a custom card needs and its script has no place for. Everything may be null, which is what an official card has.
 *
 * @param frame     the frame of another clan or type ({@link Frames#known}), null for the card's own
 * @param crop      the part of the art that is shown, null for its middle
 * @param flavor    the flavour text
 * @param artist    who made the art
 * @param copyright the line at the bottom, null for {@link #COPYRIGHT} with the designer's name
 * @param border    the colour of the border as {@code #rrggbb}, null for black
 * @param textSize  the size of the text in pixels, null for the largest that fits
 * @param align     where the lines of the text stand, null for as on official cards
 * @param nameSize  the size of the name in pixels, null for the largest that fits
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record Look(String frame, Crop crop, String flavor, String artist, String copyright, String border, Double textSize, Align align,
                   Integer nameSize) {

    public static final Look DEFAULT = new Look(null, null, null, null, null, null, null, null, null);
    /** What stands on the copyright line, before the designer's name, unless the designer writes something else. */
    public static final String COPYRIGHT = "Custom card, not official";

    public static final int LEAST_TEXT = 14;
    public static final int MOST_TEXT = 44;
    public static final int LEAST_NAME = 20;
    public static final int MOST_NAME = 52;

    private static final int FLAVOR = 500;
    private static final int LINE = 80;
    private static final Pattern COLOR = Pattern.compile("#[0-9a-fA-F]{6}");
    private static final ObjectMapper JSON = new ObjectMapper().configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);

    public enum Align {LEFT, CENTER}

    /** A part of the art, in fractions of its width and height. */
    public record Crop(double x, double y, double width, double height) {
        public Crop {
            if (!(x >= 0 && y >= 0 && width >= 0.01 && height >= 0.01 && x + width <= 1.0001 && y + height <= 1.0001)) {
                throw new IllegalArgumentException("The part of the picture lies outside of it, or it is too small.");
            }
        }
    }

    public Look {
        flavor = text(flavor, "The flavour text", FLAVOR, true);
        artist = text(artist, "The artist's name", LINE, false);
        copyright = text(copyright, "The copyright line", LINE, false);
        if (frame != null && !Frames.known().contains(frame)) {
            throw new IllegalArgumentException("There is no frame " + (frame.length() > 40 ? "of that name" : frame) + ".");
        }
        if (border != null && !COLOR.matcher(border).matches()) {
            throw new IllegalArgumentException("The border's colour is written as #rrggbb.");
        }
        if (textSize != null && !(textSize >= LEAST_TEXT && textSize <= MOST_TEXT)) {
            throw new IllegalArgumentException("The size of the text goes from " + LEAST_TEXT + " to " + MOST_TEXT + ".");
        }
        if (nameSize != null && !(nameSize >= LEAST_NAME && nameSize <= MOST_NAME)) {
            throw new IllegalArgumentException("The size of the name goes from " + LEAST_NAME + " to " + MOST_NAME + ".");
        }
    }

    private static String text(String s, String what, int most, boolean lines) {
        if (s == null || s.isBlank()) {
            return null;
        }
        String t = s.replace("\r\n", "\n").strip();
        if (t.length() > most) {
            throw new IllegalArgumentException(what + " is too long: at most " + most + " characters.");
        }
        if (t.codePoints().anyMatch(c -> !(lines && c == '\n') && switch (Character.getType(c)) {
            case Character.CONTROL, Character.FORMAT, Character.SURROGATE, Character.PRIVATE_USE, Character.UNASSIGNED,
                 Character.LINE_SEPARATOR, Character.PARAGRAPH_SEPARATOR -> true;
            default -> false;
        })) {
            throw new IllegalArgumentException(what + " has a character that can't be seen.");
        }
        return t;
    }

    /** With another copyright line. */
    public Look copyright(String line) {
        return new Look(frame, crop, flavor, artist, line, border, textSize, align, nameSize);
    }

    /** With another part of the art shown, null for its middle. */
    public Look crop(Crop part) {
        return new Look(frame, part, flavor, artist, copyright, border, textSize, align, nameSize);
    }

    /** As kept in the database. */
    public String json() {
        try {
            return JSON.writeValueAsString(this);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Read from what {@link #json} wrote; null and what can't be read is {@link #DEFAULT}. */
    public static Look of(String json) {
        try {
            Look l = json == null || json.isBlank() ? null : JSON.readValue(json, Look.class);
            return l == null ? DEFAULT : l;
        } catch (JsonProcessingException e) {
            return DEFAULT;
        }
    }
}
