package com.github.enerccio.vtes.app.replay;

import com.github.enerccio.vtes.dsl.CardScripts;
import com.github.enerccio.vtes.engine.CardRegistry;
import com.github.enerccio.vtes.engine.Deck;
import com.github.enerccio.vtes.scripts.CardScriptSources;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;

/**
 * The compiled card scripts (compiled once, at start) and the deck lists of {@code data/decks/} under the repository
 * root. A deck is playable when it reads as a precon list and every card in it has a script; the others are listed
 * with the reason, so the view can show why they can't be chosen yet.
 */
public final class CardLibrary {

    /** A deck list file: {@code deck} is null when it can't be played, and {@code problem} says why. */
    public record DeckOption(String name, Path file, Deck deck, String problem) {
        public boolean playable() {
            return deck != null;
        }
    }

    private final Path decks;
    private final CardRegistry registry;

    public CardLibrary(String root) {
        this.decks = Path.of(root).toAbsolutePath().normalize().resolve("data/decks");
        CardScripts.Result r = CardScripts.compileCardFiles(CardScriptSources.load(), null);
        if (!r.ok()) {
            throw new IllegalStateException("the card scripts do not compile: " + r.errors());
        }
        this.registry = new CardRegistry(r.scripts());
    }

    public CardRegistry registry() {
        return registry;
    }

    /** Every deck file, playable ones first, each group by name. */
    public List<DeckOption> decks() {
        List<DeckOption> out = new ArrayList<>();
        try (Stream<Path> files = Files.list(decks)) {
            for (Path f : files.filter(p -> p.toString().endsWith(".txt")).toList()) {
                out.add(option(f));
            }
        } catch (IOException e) {
            throw new IllegalStateException("cannot list " + decks, e);
        }
        out.sort(Comparator.comparing((DeckOption d) -> !d.playable()).thenComparing(DeckOption::name));
        return out;
    }

    private DeckOption option(Path f) {
        String name = f.getFileName().toString().replaceFirst("\\.txt$", "");
        Deck d;
        try {
            d = Deck.read(f);
        } catch (IOException e) {
            return new DeckOption(name, f, null, "cannot be read: " + e.getMessage());
        }
        if (d.crypt().isEmpty() || d.library().isEmpty()) {
            return new DeckOption(name, f, null, "not in the precon format (count, id, name)");
        }
        long missing = Stream.concat(d.crypt().stream(), d.library().stream()).distinct()
                .filter(id -> registry.find(id).isEmpty()).count();
        if (missing > 0) {
            return new DeckOption(name, f, null, missing + " cards not scripted yet");
        }
        return new DeckOption(name, f, new Deck(name, d.crypt(), d.library()), null);
    }
}
