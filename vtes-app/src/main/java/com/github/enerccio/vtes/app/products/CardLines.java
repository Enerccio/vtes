package com.github.enerccio.vtes.app.products;

import com.github.enerccio.vtes.engine.CardNames;
import com.github.enerccio.vtes.engine.CardRegistry;
import com.github.enerccio.vtes.engine.draft.ProductPlan;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * A list of cards as people type it: a name on a line stands for one copy, "3 Name", "3x Name" and "Name x3" for three. Deck lists are such lists too.
 * What it makes is a deck list for {@link com.github.enerccio.vtes.app.decks.DeckImport}, in which every line that is neither a card nor a heading is
 * there as a card, so that it is shown as one that isn't known.
 */
public final class CardLines {

    private static final Pattern COUNTED = Pattern.compile("^(\\d{1,9})(?:\\s*[xX\u00d7])?\\s+(\\S.*)$|^(\\d{1,9})[xX\u00d7](\\S.*)$");
    private static final Pattern BEHIND = Pattern.compile("^(.+?)\\s+[xX\u00d7]\\s?(\\d{1,9})$");
    private static final Pattern PRECON = Pattern.compile("^\\d+\\t\\d+\\t.*$");
    private static final Pattern RULE = Pattern.compile("^[\\s=_*#~\u2013\u2014-]*$");
    /** "Crypt (12 cards, min=4 max=36 avg=5.5)", "Master (14; 3 trifle)", "Library", "Combat [8]". */
    private static final Pattern HEADING = Pattern.compile("(?i)^\\W*(crypt|library|master|conviction|power|action|political action|ally|equipment|retainer|action modifier|reaction|combat|event|other|imbued|vampire"
            + ")s?(\\s*/\\s*(action|combat|reaction|action modifier))*( cards?)?\\s*(:|[(:\\[].*)?$");
    private static final Pattern FIELD = Pattern.compile("(?i)^(deck name|author|created by|description)\\s*:.*$");

    private CardLines() {
    }

    public static String list(String text, CardRegistry registry) {
        List<String> lines = text.replace("\uFEFF", "").lines().toList();
        boolean deck = lines.stream().anyMatch(l -> FIELD.matcher(l.strip()).matches()) && lines.stream().anyMatch(l -> HEADING.matcher(l.strip()).matches());
        List<String> out = new ArrayList<>();
        boolean cards = !deck; // a deck's description is no list of cards: they begin with a heading
        for (String line : lines) {
            String l = line.strip();
            if (!cards && !HEADING.matcher(l).matches()) {
                continue;
            }
            cards = true;
            if (PRECON.matcher(l).matches()) {
                out.add(l);
            } else if (!RULE.matcher(l).matches() && !FIELD.matcher(l).matches()) {
                String card = line(l.replaceAll("\\s+", " "), registry);
                if (card != null) {
                    out.add(card);
                }
            }
        }
        return String.join("\n", out);
    }

    private static String line(String l, CardRegistry registry) {
        if (known(l, registry)) { // also "419 Operation", and a card that is called like a type
            return "1x " + l;
        }
        Matcher m = COUNTED.matcher(l);
        if (m.matches()) {
            String count = m.group(1) == null ? m.group(3) : m.group(1);
            return counted(count, m.group(2) == null ? m.group(4) : m.group(2), l);
        }
        m = BEHIND.matcher(l);
        if (m.matches() && known(m.group(1), registry)) {
            return counted(m.group(2), m.group(1), l);
        }
        return HEADING.matcher(l).matches() ? null : "1x " + l;
    }

    private static String counted(String count, String name, String line) {
        int n = count.length() > 6 ? 0 : Integer.parseInt(count);
        return n < 1 || n > ProductPlan.MOST ? "1x " + line : n + "x " + name;
    }

    private static boolean known(String name, CardRegistry registry) {
        return !registry.names().find(name, null, true).isEmpty() || !registry.names().find(name, null, false).isEmpty() || CardNames.official(name) != null;
    }
}
