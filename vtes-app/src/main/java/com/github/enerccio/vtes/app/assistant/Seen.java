package com.github.enerccio.vtes.app.assistant;

import com.github.enerccio.vtes.app.decks.Cards;
import com.github.enerccio.vtes.app.decks.Holdings;
import com.github.enerccio.vtes.app.decks.Known;
import com.github.enerccio.vtes.app.decks.StoredDeck;
import com.github.enerccio.vtes.app.decks.StoredDeckVersion;
import com.github.enerccio.vtes.bots.llm.DeckWords;
import com.github.enerccio.vtes.dsl.ir.Ir;
import com.github.enerccio.vtes.engine.CardRegistry;
import com.github.enerccio.vtes.engine.Deck;
import com.github.enerccio.vtes.engine.DeckRules;

import java.util.List;
import java.util.stream.Collectors;

/**
 * A deck as the user of a conversation sees it at the moment, and as the model is told of it.
 *
 * @param name     as the page shows it
 * @param playing  as the notes of the models know it
 * @param about    its description, or null
 * @param stored   the stored deck, null for a bundled one
 * @param mine     whether the user may change it
 * @param number   the version, 0 for a bundled deck
 * @param older    whether there is a newer version than this one
 * @param versions what the user may know of its versions, the last one first
 * @param known    the cards the user may use, and what they know of the others in these versions
 */
record Seen(String name, String playing, String about, StoredDeck stored, boolean mine, int number, boolean older, Cards cards, Holdings holdings,
            List<StoredDeckVersion> versions, Known known) {

    private static final int VERSIONS = 8;
    private static final int ABOUT = 2500;

    CardRegistry registry() {
        return known.registry();
    }

    Deck deck() {
        return cards.deck(playing, registry());
    }

    /** The deck in words: what it is, its cards, whether it is legal, and how its last versions differ. */
    String words() {
        CardRegistry registry = registry();
        StringBuilder b = new StringBuilder("Name:\n").append(quoted(name));
        if (about != null && !about.isBlank()) {
            b.append("\nDescription, by whoever wrote the deck's page:\n").append(quoted(cut(about.strip(), ABOUT)));
        }
        b.append("\n").append(stored == null ? "It is a deck that comes with the app: the person can't change it, only copy it."
                : !mine ? "It is another user's deck, shared with everybody: the person can't change it, only copy it." : "It is the person's own deck.");
        if (number > 0 && mine) {
            b.append(" This is version ").append(number).append(older ? ", an older one: it can't be changed, only restored." : ", the last one.");
        }
        List<String> problems = DeckRules.check(cards.whole(playing), registry).stream().map(DeckRules.Problem::text).toList();
        b.append("\nLegality: ").append(problems.isEmpty() ? "legal." : "NOT LEGAL. " + String.join(" ", problems));
        if (!cards.missing().isEmpty()) {
            b.append("\nLines of the list that name no card the app knows:\n").append(quoted(String.join("\n", cards.missing())));
        }
        if (!cards.unscripted(registry).isEmpty()) {
            b.append("\nCards of it that this app has no script for yet: they are real cards and count, but the deck can't be played or tested here with them:\n");
            cards.unscripted(registry).forEach((o, n) -> b.append("- ").append(n).append("x ").append(o.name()).append(" (").append(o.type()).append(")\n"));
        }
        String note = DeckRules.note(cards.whole(playing));
        if (note != null) {
            b.append("\nIt has cards that a user of this server made, marked (custom <number>). They can be played and tested here. ").append(note);
        }
        cards.custom().stream().filter(known.lost()::containsKey).forEach(c -> b.append("\nA custom card of it can't be used now, so the deck can't be played or tested: ").append(cards.count(c)).append("x, ")
                .append(known.lost().get(c).why()));
        b.append("\n").append(holdings.kept() ? "The person keeps a collection; cards it has too few of are marked." : "The person keeps no collection here: nothing is known of which cards they own.");
        b.append("\n\n").append(DeckWords.list(deck(), registry, this::lacking));
        return b.toString();
    }

    /** How the last versions differ, or an empty text. */
    String history() {
        if (versions.size() < 2) {
            return "";
        }
        StringBuilder b = new StringBuilder("VERSIONS (each with what changed since the one before)");
        for (int i = 0; i < Math.min(VERSIONS, versions.size()); i++) {
            StoredDeckVersion v = versions.get(i);
            b.append("\n- version ").append(v.getNumber());
            if (v.getLabel() != null) {
                b.append(" | named by the person: ").append(v.getLabel()).append(" |");
            }
            if (i + 1 < versions.size()) {
                List<String> since = v.cards().since(versions.get(i + 1).cards(), known);
                b.append(": ").append(since.isEmpty() ? "the same cards" : String.join(", ", since));
            } else {
                b.append(": the first one");
            }
        }
        return b.toString();
    }

    private String lacking(Ir.CardProgram p) {
        int free = holdings.free(p.id());
        return !holdings.kept() || free >= cards.count(p.id()) ? "" : "the person has " + (free == 0 ? "none" : "only " + free) + " free";
    }

    /** Text that somebody wrote, line by line behind a mark, so that no line of it can pass for anything else. */
    static String quoted(String text) {
        return text.lines().map(l -> "| " + l).collect(Collectors.joining("\n"));
    }

    static String cut(String text, int most) {
        return text.length() <= most ? text : text.substring(0, most) + " (cut)";
    }
}
