package com.github.enerccio.vtes.app.decks;

import com.github.enerccio.vtes.app.replay.CardLibrary;
import com.github.enerccio.vtes.app.replay.CardLibrary.DeckOption;
import com.github.enerccio.vtes.engine.Deck;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.List;
import java.util.function.UnaryOperator;

/**
 * Every deck a user can choose: their own, those others share, and the bundled lists. A deck has an id for links
 * ({@code /decks/<id>}): the uuid of a stored one, {@code bundled:<name>} for a bundled one.
 */
public class DeckShelf {

    private static final Logger log = LoggerFactory.getLogger(DeckShelf.class);
    private static final String BUNDLED = "bundled:";
    /** The source of a stored deck's option; a bundled one's is where its list lies. */
    private static final String UUID = "\\p{XDigit}{8}(-\\p{XDigit}{4}){3}-\\p{XDigit}{12}";

    private final CardLibrary library;
    private final DeckService decks;

    public DeckShelf(CardLibrary library, DeckService decks) {
        this.library = library;
        this.decks = decks;
        library.storedDecks(name -> {
            StoredDeck d = decks.named(name);
            return d == null ? null : new CardLibrary.About(d.getDescription(), d.getPlan(),
                    () -> decks.lists(d).stream().map(c -> c.deck(name, library.registry())).toList());
        });
    }

    /** The choices for a seat, those that can be played first: own decks, shared ones, bundled ones. */
    public List<DeckOption> options() {
        List<DeckOption> out = new ArrayList<>();
        try {
            for (DeckService.Shelved s : decks.own()) {
                out.add(option(s));
            }
            for (DeckService.Shelved s : decks.shared()) {
                out.add(option(s));
            }
        } catch (Exception e) {
            log.error("The stored decks could not be read", e);
        }
        out.addAll(library.decks());
        out.sort(java.util.Comparator.comparing((DeckOption d) -> !d.playable())); // stable: the groups stay in order
        return out;
    }

    private DeckOption option(DeckService.Shelved s) {
        String name = s.deck().playingName();
        String problem = s.cards().problem(library.registry());
        return new DeckOption(name, s.deck().getUuid(), problem == null ? s.cards().deck(name, library.registry()) : null, problem);
    }

    /** The bundled deck of a link, or null when the id is none's. */
    public DeckOption bundled(String id) {
        return !id.startsWith(BUNDLED) ? null : library.decks().stream().filter(d -> d.name().equals(id.substring(BUNDLED.length()))).findFirst().orElse(null);
    }

    public static String id(DeckOption bundled) {
        return BUNDLED + bundled.name();
    }

    /** The option a link names, among {@link #options}; null when it is not there. */
    public static DeckOption find(List<DeckOption> options, String id) {
        return options.stream().filter(o -> o.source().equals(id) || id(o).equals(id) && !o.source().matches(UUID)).findFirst().orElse(null);
    }

    /** Copies a deck the user may see to their own, with what the models know about it. */
    public DeckService.Shelved copy(String id) throws Exception {
        DeckOption b = bundled(id);
        DeckService.Shelved copy;
        String from;
        if (b != null) {
            if (!b.playable()) {
                throw new IllegalArgumentException("The list can't be read: " + b.problem());
            }
            Deck d = b.deck();
            copy = decks.create(b.name(), library.author(b.name()), library.comments(b.name()), Cards.of(d, List.of()), library.plan(b.name()));
            from = d.name();
        } else {
            DeckService.Shelved s = decks.visible(id);
            if (s == null) {
                throw new IllegalArgumentException("The deck is not there any more.");
            }
            copy = decks.create(s.deck().getName(), s.deck().getAuthor(), s.deck().getDescription(), s.cards(), s.deck().getPlan());
            from = s.deck().playingName();
        }
        library.copyNotes(from, copy.deck().playingName());
        return copy;
    }

    /** Changes what is written about a deck; the models' notes follow its name. */
    public StoredDeck describe(StoredDeck deck, UnaryOperator<Details> change) throws Exception {
        String before = deck.playingName();
        Details d = change.apply(new Details(deck.getName(), deck.getAuthor(), deck.getDescription(), deck.getTags(), deck.isShared()));
        StoredDeck after = decks.describe(deck.getUuid(), d.name(), d.author(), d.description(), d.tags(), d.shared());
        if (!after.playingName().equals(before)) {
            library.copyNotes(before, after.playingName());
        }
        return after;
    }

    /** What a user writes about a deck. */
    public record Details(String name, String author, String description, String tags, boolean shared) {
        public Details withShared(boolean on) {
            return new Details(name, author, description, tags, on);
        }
    }
}
