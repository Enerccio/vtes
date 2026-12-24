package com.github.enerccio.vtes.app.cards;

import com.github.enerccio.vtes.engine.Deck;
import com.github.enerccio.vtes.engine.CardSearch;
import com.github.enerccio.vtes.app.replay.GameCards;
import com.github.enerccio.vtes.app.decks.Known;
import com.github.enerccio.llm.commons.domain.security.model.User;
import com.github.enerccio.vtes.app.cards.CustomCardService.Published;
import com.github.enerccio.vtes.app.decks.Cards;
import com.github.enerccio.vtes.app.replay.CardLibrary;
import com.github.enerccio.vtes.dsl.CardScripts;
import com.github.enerccio.vtes.dsl.Diagnostic;
import com.github.enerccio.vtes.dsl.ir.Ir;
import com.github.enerccio.vtes.engine.CardRegistry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.stream.Collectors;

/**
 * The registries that hold custom cards: the official cards with a few of the users' laid over them. The user is always asked for:
 * no registry has a card that the user may not use.
 */
public class CustomCards {

    private static final Logger log = LoggerFactory.getLogger(CustomCards.class);

    private static final int REGISTRIES = 32;
    private static final int PROGRAMS = 2_000;

    /** What compiles to it: the number and the script. */
    private record Source(int number, String script) {
    }

    private final CardLibrary library;
    private final CustomCardService service;
    private final Map<Source, CardScripts.Result> programs = kept(PROGRAMS);
    /** By their cards' numbers and versions. */
    private final Map<Map<Integer, String>, CardRegistry> registries = kept(REGISTRIES);
    private final Map<CardRegistry, CardSearch> searches = kept(REGISTRIES);

    public CustomCards(CardLibrary library, CustomCardService service) {
        this.library = library;
        this.service = service;
    }

    private static <K, V> Map<K, V> kept(int most) {
        return Collections.synchronizedMap(new LinkedHashMap<>(16, 0.75f, true) {
            @Override
            protected boolean removeEldestEntry(Map.Entry<K, V> eldest) {
                return size() > most;
            }
        });
    }

    /** The search over a registry of these; its custom cards are found first. */
    public CardSearch search(CardRegistry registry) {
        CardSearch s = searches.get(registry);
        if (s == null) {
            s = CardSearch.over(library.search(), registry);
            searches.put(registry, s);
        }
        return s;
    }

    /** The official cards, the user's own published ones and those that are shared: what a user builds decks from. */
    public CardRegistry of(User user) {
        return registry(read(() -> service.usable(user)));
    }

    /** The official cards and the custom ones in these decks: what a game or a test needs. A card the user may not use is not in it. */
    public CardRegistry of(User user, Collection<Cards> decks) {
        TreeSet<Integer> numbers = new TreeSet<>();
        decks.forEach(d -> d.all().keySet().stream().filter(CardRegistry::custom).forEach(numbers::add));
        return numbers.isEmpty() ? library.registry() : registry(read(() -> service.usable(user, numbers)));
    }

    /** What the user knows of the cards of these decks: {@link #of(User)}, and what is with the custom cards in them that are not there. */
    public Known known(User user, Collection<Cards> decks) {
        CardRegistry registry = of(user);
        Map<Integer, Known.Lost> lost = new TreeMap<>();
        decks.stream().flatMap(d -> d.custom().stream()).distinct().filter(n -> registry.find(n).isEmpty())
                .forEach(n -> lost.put(n, new Known.Lost(read(() -> service.name(user, n)), Objects.requireNonNullElse(why(user, n), "custom card " + n + " can't be read"))));
        return new Known(registry, lost);
    }

    /** What a game of these decks needs, as far as the user may use the cards ({@link CardLibrary#custom}). */
    public GameCards game(User user, Collection<Deck> decks) {
        TreeSet<Integer> numbers = new TreeSet<>();
        decks.forEach(d -> numbers.addAll(library.custom(d)));
        if (numbers.isEmpty()) {
            return GameCards.official(library.registry());
        }
        List<Published> cards = read(() -> service.usable(user, numbers));
        CardRegistry registry = registry(cards);
        return new GameCards(registry, cards.stream().filter(c -> registry.find(c.number()).isPresent()).collect(Collectors.toMap(Published::number, c -> c.version().getScript())));
    }

    /** The names of those of these cards the user may use whose script is another one than at that time; a new picture is no change. */
    public List<String> since(User user, Collection<Integer> numbers, Date time) {
        if (numbers.isEmpty()) {
            return List.of();
        }
        List<Published> again = read(() -> service.usable(user, numbers)).stream().filter(c -> c.version().getNumber() > 1 && c.version().getCreation().after(time)).toList();
        if (again.isEmpty()) {
            return List.of();
        }
        List<Integer> other = read(() -> service.playedDifferently(again.stream().map(Published::number).toList(), time));
        return again.stream().filter(c -> other.contains(c.number())).map(Published::name).sorted().toList();
    }

    /** The names of the cards in these decks that the user may use and other users may not. */
    public List<String> unshared(User user, Collection<Cards> decks) {
        List<Integer> numbers = decks.stream().flatMap(d -> d.custom().stream()).distinct().toList();
        return numbers.isEmpty() ? List.of() : read(() -> service.usable(user, numbers)).stream().filter(c -> !c.shared()).map(Published::name).sorted().toList();
    }

    /** The cards of a saved game ({@link com.github.enerccio.vtes.app.replay.SavedGame#cards}), as {@link #of(Map)}. */
    public GameCards game(Map<Integer, String> scripts) {
        return new GameCards(of(scripts), scripts);
    }

    /**
     * The official cards and those of a saved game, as they were when it was played.
     *
     * @param scripts by the cards' numbers
     * @throws IllegalArgumentException when one can't be played any more, with the reason
     */
    public CardRegistry of(Map<Integer, String> scripts) {
        List<Ir.CardProgram> all = new ArrayList<>();
        new TreeMap<>(scripts).forEach((number, script) -> {
            CardScripts.Result r = compiled(number, script);
            if (!r.ok()) {
                throw new IllegalArgumentException(name(r, number) + " can't be played any more: " + r.errors().getFirst().message());
            }
            all.add(r.scripts().cards().getFirst());
        });
        return with(all);
    }

    /** Why the user can't play a custom card, for people; null when they can. */
    public String why(User user, int number) {
        List<Published> found = read(() -> service.usable(user, List.of(number)));
        if (found.isEmpty()) {
            return read(() -> service.why(user, number));
        }
        CardScripts.Result r = compiled(found.getFirst());
        return r.ok() ? null : found.getFirst().name() + " has an error: " + r.errors().getFirst().message();
    }

    /** A version of a card, compiled; kept, as versions never change. It can have errors when the language is not what it was. */
    public CardScripts.Result compiled(Published card) {
        return compiled(card.number(), card.version().getScript());
    }

    /** A script of this number, compiled; kept too. */
    CardScripts.Result compiled(int number, String script) {
        Source s = new Source(number, script);
        CardScripts.Result r = programs.get(s);
        if (r == null) {
            r = CardScripts.compileCustom(number, script, null);
            programs.put(s, r);
        }
        return r;
    }

    private static String name(CardScripts.Result r, int number) {
        return r.scripts().cards().isEmpty() ? "Custom card " + number : r.scripts().cards().getFirst().name();
    }

    private CardRegistry registry(List<Published> cards) {
        List<Ir.CardProgram> all = new ArrayList<>();
        for (Published c : cards) {
            CardScripts.Result r = compiled(c);
            if (r.ok()) {
                all.add(r.scripts().cards().getFirst());
            } else {
                log.debug("The custom card {} is left out: {}", c.number(), r.errors().stream().map(Diagnostic::toString).findFirst().orElse(""));
            }
        }
        return with(all);
    }

    /** The official cards and these. */
    CardRegistry with(List<Ir.CardProgram> cards) {
        if (cards.isEmpty()) {
            return library.registry();
        }
        Map<Integer, String> key = new TreeMap<>();
        cards.forEach(p -> key.put(p.id(), p.version()));
        CardRegistry r = registries.get(key);
        if (r == null) {
            r = library.registry().with(cards);
            registries.put(key, r);
        }
        return r;
    }

    private interface Read<T> {
        T read() throws Exception;
    }

    private static <T> T read(Read<T> what) {
        try {
            return what.read();
        } catch (RuntimeException e) {
            throw e;
        } catch (Exception e) {
            throw new IllegalStateException("The custom cards could not be read", e);
        }
    }
}
