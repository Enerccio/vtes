package com.github.enerccio.vtes.app.decks;

import com.github.enerccio.vtes.engine.CardRegistry;
import com.github.enerccio.vtes.engine.CardSets;
import com.github.enerccio.vtes.engine.DeckList;

import java.io.IOException;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * A link that carries its whole deck: VDB's "Deck-in-URL", {@code https://vdb.im/decks/deck?name=...&author=...&description=...#200107=12;101=1},
 * with the cards by their VEKN ids. Nothing is asked of the site.
 */
public final class DeckLink {

    private static final Pattern LINK = Pattern.compile("(?i)^https?://(?:www\\.)?([^/?#\\s]+)([^?#\\s]*)(?:\\?([^#\\s]*))?(?:#(\\S*))?$");
    private static final Pattern CARD = Pattern.compile("(\\d{6})=(\\d{1,3})");
    /** More copies than any deck has of a card. */
    private static final int MOST = 999;

    private DeckLink() {
    }

    /**
     * @return the deck, null when the text is not a link
     * @throws IOException when it is a link with no deck in it, with what to tell the user
     */
    public static DeckList read(String text, CardRegistry registry) throws IOException {
        Matcher m = LINK.matcher(text.strip());
        if (!m.matches()) {
            return null;
        }
        String site = m.group(1).toLowerCase(Locale.ROOT);
        if (site.equals("amaranth.vtes.co.nz")) {
            throw new IOException("A link of Amaranth says only where the deck is, and it is not fetched from there. Export the deck in Amaranth as text and paste that.");
        }
        if (!site.equals("vdb.im")) {
            throw new IOException("A link of " + site + " can't be read. Paste the deck's list instead.");
        }
        List<DeckList.Line> lines = new ArrayList<>();
        for (String part : (m.group(4) == null ? "" : decoded(m.group(4))).split(";")) {
            Matcher c = CARD.matcher(part.strip());
            if (c.matches() && Integer.parseInt(c.group(2)) > 0) {
                lines.add(line(Integer.parseInt(c.group(1)), Math.min(MOST, Integer.parseInt(c.group(2))), registry));
            }
        }
        if (lines.isEmpty()) {
            throw new IOException("This link of VDB says only where the deck is, and it is not fetched from there. In VDB choose Copy URL, then Deck-in-URL, "
                    + "and paste that link; or export the deck as text.");
        }
        String name = "Unnamed deck";
        String author = "";
        String description = "";
        for (String p : (m.group(3) == null ? "" : m.group(3)).split("&")) {
            String value = decoded(p.substring(p.indexOf('=') + 1)).strip();
            if (p.startsWith("name=") && !value.isEmpty()) {
                name = value.replaceAll("\\s+", " ");
            } else if (p.startsWith("author=")) {
                author = value.replaceAll("\\s+", " ");
            } else if (p.startsWith("description=")) {
                description = value;
            }
        }
        return new DeckList(name, author, description, lines);
    }

    private static DeckList.Line line(int id, int count, CardRegistry registry) {
        var card = registry.find(id);
        if (card.isPresent()) {
            return new DeckList.Line(card.get().traits().crypt(), count, card.get().name(), id, List.of());
        }
        CardSets.Official o = CardSets.card(id);
        return o != null ? new DeckList.Line(o.crypt(), count, o.name(), null, List.of(), id)
                : new DeckList.Line(id >= 200_000, count, "Card number " + id, null, List.of());
    }

    /** VDB writes a plus as it is, and a half-written escape stays as written. */
    private static String decoded(String s) {
        try {
            return URLDecoder.decode(s.replace("+", "%2B"), StandardCharsets.UTF_8);
        } catch (IllegalArgumentException e) {
            return s;
        }
    }
}
