package com.github.enerccio.vtes.app.cards.draw;

import com.github.enerccio.vtes.cards.CardType;
import com.github.enerccio.vtes.cards.DisciplineLevel;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The text of a card as it is printed: paragraphs of words, with icons for {@code [dom]}, {@code (D)}, {@code [ACTION MODIFIER]} and the
 * like, without the braces around errata, and with what official cards set in bold and in italics.
 */
record CardText(List<Paragraph> paragraphs) {

    enum Style {
        PLAIN, BOLD, ITALIC, BOLD_ITALIC;

        static Style of(boolean bold, boolean italic) {
            return bold ? italic ? BOLD_ITALIC : BOLD : italic ? ITALIC : PLAIN;
        }
    }

    /** What stands for a marker in the text. */
    sealed interface Icon {
    }

    record DisciplineIcon(DisciplineLevel level) implements Icon {
    }

    record TypeIcon(CardType type) implements Icon {
    }

    /** One of the files of {@link Frames}, or its name in a box. */
    record Sign(String file, String name) implements Icon {
    }

    /** A cost in conviction. */
    record Conviction(int count) implements Icon {
    }

    /** Text of one style, or an icon. */
    record Piece(String text, Style style, Icon icon) {
    }

    /** What isn't broken: pieces without a space between them. */
    record Word(List<Piece> pieces) {
    }

    record Paragraph(List<Word> words) {
    }

    private static final Pattern MARKER = Pattern.compile("\\[([^\\[\\]\\n]{1,20})]|\\(D\\)");
    private static final Pattern CONVICTION = Pattern.compile("([1-9]) CONVICTION");
    private static final Pattern CARD_NAME = Pattern.compile("(?<![\\p{L}\\p{N}])/(\\p{L}[^/\\n]{0,40})/(?![\\p{L}\\p{N}])");
    /** A reminder in brackets; a word or two in brackets, as "(limited)", is no reminder. */
    private static final Pattern REMINDER = Pattern.compile("\\((?!D\\))(?=[^()\\n]*\\s[^()\\n]*\\s)(?:[^()\\n]++|\\(D\\))*+\\)");
    /** What a vampire is, before what he does. */
    private static final Pattern STATUS = Pattern.compile("(?:Advanced, )?(?:Camarilla|Sabbat|Anarch|Independent|Laibon)\\b[^:\\n]{0,110}?(?::|$)");
    private static final Pattern SECT = Pattern.compile("(?:Advanced, )?(?:Camarilla|Sabbat|Anarch|Independent|Laibon)\\b[^:.\\n]{0,60}\\.");
    /** What a vampire is, behind what he does. */
    private static final Pattern KEYWORDS = Pattern.compile("(?<=[.:)] |^)(?:(?:[+-]\\d (?:bleed|strength|stealth|intercept|hand size)|Infernal|Sterile|Scarce|Red List|Black Hand"
            + "|Seraph|Blood [Cc]ursed|\\p{Lu}\\p{L}+ circle|Flight [\\uE000-\\uE0FF]|[\\p{L} ]{1,30} [Ss]lave)\\.\\s*)+$");
    /** A longer first line is a text like any other. */
    private static final int HEADING = 160;

    /** The words and lines of a flavour text, in italics. */
    static CardText flavor(String text) {
        List<Paragraph> out = new ArrayList<>();
        for (String line : text.split("\n")) {
            if (!line.isBlank()) {
                out.add(paragraph(line.strip(), List.of(), 0, line.length(), true));
            }
        }
        return new CardText(List.copyOf(out));
    }

    static CardText of(String text, boolean crypt) {
        List<Paragraph> out = new ArrayList<>();
        String[] lines = text.replace("{", "").replace("}", "").strip().split("\\n+");
        for (int i = 0; i < lines.length; i++) {
            List<Icon> icons = new ArrayList<>();
            StringBuilder s = new StringBuilder();
            Matcher m = MARKER.matcher(lines[i].strip());
            while (m.find()) {
                Icon icon = icon(m.group(1));
                if (icon != null) {
                    m.appendReplacement(s, "");
                    s.append((char) (FIRST + icons.size()));
                    icons.add(icon);
                } else {
                    m.appendReplacement(s, Matcher.quoteReplacement(m.group()));
                }
            }
            m.appendTail(s);
            String line = s.toString();
            if (line.isBlank()) {
                continue;
            }
            int from = leading(line);
            int bold = crypt ? status(line, from) : heading(line, icons, from, i == 0 && lines.length > 1) ? line.length() : 0;
            int again = line.length();
            if (crypt) {
                Matcher k = KEYWORDS.matcher(line);
                again = k.find() ? k.start() : again;
            }
            out.add(paragraph(line, icons, bold, again, false));
        }
        return new CardText(List.copyOf(out));
    }

    /** Icons are single characters while a line is read, from here on; no text of a card has these. */
    private static final char FIRST = '\uE000';

    private static boolean isIcon(char c, List<Icon> icons) {
        return c >= FIRST && c < FIRST + icons.size();
    }

    private static Icon icon(String marker) {
        if (marker == null) {
            return new Sign(Frames.DIRECTED, "D");
        }
        var level = DisciplineLevel.parse(marker);
        if (level.isPresent()) {
            return new DisciplineIcon(level.get());
        }
        Matcher c = CONVICTION.matcher(marker);
        if (c.matches()) {
            return new Conviction(Integer.parseInt(c.group(1)));
        }
        if (!marker.equals(marker.toUpperCase(java.util.Locale.ROOT))) {
            return null;
        }
        return switch (marker) {
            case "MERGED" -> new Sign(Frames.MERGED, "M");
            case "REFLEX" -> new Sign(Frames.REFLEX, "R");
            default -> CardType.find(marker).filter(t -> !t.crypt()).map(TypeIcon::new).orElse(null);
        };
    }

    /** Where the text begins behind the icons in front of it. */
    private static int leading(String line) {
        int i = 0;
        while (i < line.length() && (line.charAt(i) >= FIRST && line.charAt(i) < FIRST + 200 || line.charAt(i) == ' ')) {
            i++;
        }
        return i;
    }

    /** The line of a superior discipline is bold, and a first line that says when or by whom the card can be used. */
    private static boolean heading(String line, List<Icon> icons, int from, boolean first) {
        for (int i = 0; i < from; i++) {
            if (isIcon(line.charAt(i), icons) && icons.get(line.charAt(i) - FIRST) instanceof DisciplineIcon d) {
                return d.level().superior();
            }
        }
        return first && from == 0 && line.length() <= HEADING;
    }

    /** How much of a line of a crypt card is bold: "Camarilla Prince of Rotterdam:", or a line that is nothing else. */
    private static int status(String line, int from) {
        Matcher m = STATUS.matcher(line).region(from, line.length());
        if (m.lookingAt() && (m.group().endsWith(":") || line.length() - from <= 60)) {
            return m.end();
        }
        m = SECT.matcher(line).region(from, line.length());
        return m.lookingAt() ? m.end() : 0;
    }

    /** The words of a line, bold before {@code plain} and again from {@code bold} on. */
    private static Paragraph paragraph(String line, List<Icon> icons, int plain, int bold, boolean allItalic) {
        boolean[] italic = new boolean[line.length()];
        boolean[] drop = new boolean[line.length()];
        if (allItalic) {
            java.util.Arrays.fill(italic, true);
        } else {
            Matcher m = REMINDER.matcher(line);
            while (m.find()) {
                java.util.Arrays.fill(italic, m.start(), m.end(), true);
            }
            m = CARD_NAME.matcher(line);
            while (m.find()) {
                java.util.Arrays.fill(italic, m.start(), m.end(), true);
                drop[m.start()] = true;
                drop[m.end() - 1] = true;
            }
        }
        List<Word> words = new ArrayList<>();
        List<Piece> word = new ArrayList<>();
        StringBuilder run = new StringBuilder();
        Style style = Style.PLAIN;
        for (int i = 0; i <= line.length(); i++) {
            char c = i == line.length() ? ' ' : line.charAt(i);
            boolean space = c == ' ' || c == '\t';
            boolean icon = !space && isIcon(c, icons);
            Style next = i < line.length() ? Style.of(i < plain || i >= bold, italic[i]) : style;
            if (!run.isEmpty() && (space || icon || next != style)) {
                word.add(new Piece(run.toString(), style, null));
                run.setLength(0);
            }
            if (space) {
                if (!word.isEmpty()) {
                    words.add(new Word(List.copyOf(word)));
                    word.clear();
                }
            } else if (icon) {
                word.add(new Piece("", next, icons.get(c - FIRST)));
            } else if (!drop[i]) {
                style = next;
                run.append(c);
            }
        }
        return new Paragraph(List.copyOf(words));
    }
}
