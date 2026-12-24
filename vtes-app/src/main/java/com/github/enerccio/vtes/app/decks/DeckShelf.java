package com.github.enerccio.vtes.app.decks;

import org.springframework.beans.factory.annotation.Autowired;
import com.github.enerccio.llm.commons.domain.security.model.User;
import com.github.enerccio.vtes.engine.CardSearch;
import com.github.enerccio.vtes.app.replay.GameCards;
import com.github.enerccio.vtes.app.cards.CustomCards;
import com.github.enerccio.vtes.app.replay.CardLibrary;
import com.github.enerccio.vtes.app.replay.CardLibrary.DeckOption;
import com.github.enerccio.vtes.app.replay.SavedGame;
import com.github.enerccio.vtes.engine.Deck;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.Collection;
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
    private final CustomCards customs;

    @Autowired
    private User user;

    public DeckShelf(CardLibrary library, DeckService decks, CustomCards customs) {
        this.library = library;
        this.decks = decks;
        this.customs = customs;
        library.storedDecks(name -> {
            StoredDeck d = decks.named(name);
            return d == null ? null : new CardLibrary.About(d.getDescription(), d.getPlan(),
                    () -> decks.lists(d).stream().map(c -> c.whole(name)).toList());
        });
    }

    /** The choices for a seat, those that can be played first: own decks, shared ones, bundled ones. */
    public List<DeckOption> options() {
        List<DeckOption> out = new ArrayList<>();
        try {
            List<DeckService.Shelved> all = new ArrayList<>(decks.own());
            all.addAll(decks.shared());
            Known known = known(all.stream().map(DeckService.Shelved::cards).toList());
            all.forEach(s -> out.add(option(s, known)));
        } catch (Exception e) {
            log.error("The stored decks could not be read", e);
        }
        out.addAll(library.decks());
        out.sort(java.util.Comparator.comparing((DeckOption d) -> !d.playable())); // stable: the groups stay in order
        return out;
    }

    private static DeckOption option(DeckService.Shelved s, Known known) {
        String name = s.deck().playingName();
        String problem = s.cards().problem(known);
        return new DeckOption(name, s.deck().getUuid(), problem == null ? s.cards().deck(name, known.registry()) : null, problem);
    }

    /** What the current user knows of the cards of these decks. */
    public Known known(Collection<Cards> of) {
        return customs.known(user, of);
    }

    /** The cards of a game of these decks, played for the current user. */
    public GameCards game(Collection<Deck> of) {
        return customs.game(user, of);
    }

    /** The custom cards of a deck's version of which there is another version since it was saved, by name. */
    public List<String> republished(StoredDeckVersion version) {
        return customs.since(user, version.cards().custom(), version.getModification() == null ? version.getCreation() : version.getModification());
    }

    /** The custom cards of these decks that only the current user can use, by name. */
    public List<String> unshared(Collection<Deck> of) {
        return customs.unshared(user, of.stream().map(d -> Cards.of(d, List.of())).toList());
    }

    /** The search over the cards the current user may use. */
    public CardSearch search() {
        return customs.search(customs.of(user));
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

    /** Which deck a choice is, for a game that is saved: with the version that has the cards it is played with. */
    public SavedGame.Origin origin(DeckOption option) {
        if (!option.source().matches(UUID)) {
            return new SavedGame.Origin(id(option), 0);
        }
        int version = 0;
        try {
            Cards played = Cards.of(option.deck(), List.of());
            version = decks.versions(option.source()).stream().filter(v -> v.cards().equals(played)).mapToInt(StoredDeckVersion::getNumber).findFirst().orElse(0);
        } catch (Exception e) {
            log.warn("The versions of the deck {} could not be read: {}", option.name(), e.toString());
        }
        return new SavedGame.Origin(option.source(), version);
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
