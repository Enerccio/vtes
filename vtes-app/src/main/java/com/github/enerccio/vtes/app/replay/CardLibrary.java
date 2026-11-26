package com.github.enerccio.vtes.app.replay;

import com.github.enerccio.vtes.dsl.CardScripts;
import com.github.enerccio.vtes.engine.CardRegistry;
import com.github.enerccio.vtes.engine.Deck;
import com.github.enerccio.vtes.scripts.CardScriptSources;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;

/**
 * The compiled card scripts (compiled once, at start) and the deck lists. The deck lists of {@code data/decks/} are
 * bundled in the app (classpath {@code decks/}, named in {@code decks/index.txt}: read by name, never by scanning), so it
 * runs in any servlet container; a folder named by the setting
 * {@code vtes.decks} is read instead when it exists (the repository's {@code data/decks} under {@code mvn jetty:run},
 * so new lists show up without a rebuild). A deck is playable when it reads as a precon list and every card in it has
 * a script; the others are listed with the reason, so the view can show why they can't be chosen yet.
 */
public final class CardLibrary {

    private static final Logger log = LoggerFactory.getLogger(CardLibrary.class);

    /** One deck file name per line, written by the build (maven-antrun-plugin). */
    static final String INDEX = "decks/index.txt";

    /** A deck list: {@code deck} is null when it can't be played, and {@code problem} says why. */
    public record DeckOption(String name, String source, Deck deck, String problem) {
        public boolean playable() {
            return deck != null;
        }
    }

    private final Path folder;
    private final CardRegistry registry;

    /** @param decksFolder a folder of deck lists read instead of the bundled ones; blank or missing for those */
    public CardLibrary(String decksFolder) {
        Path f = decksFolder == null || decksFolder.isBlank() ? null : Path.of(decksFolder).toAbsolutePath().normalize();
        if (f != null && !Files.isDirectory(f)) {
            log.warn("The decks folder {} does not exist, the bundled deck lists are used", f);
            f = null;
        }
        this.folder = f;
        CardScripts.Result r = CardScripts.compileCardFiles(CardScriptSources.load(), null);
        if (!r.ok()) {
            throw new IllegalStateException("the card scripts do not compile: " + r.errors());
        }
        this.registry = new CardRegistry(r.scripts());
    }

    public CardRegistry registry() {
        return registry;
    }

    /** Where the deck lists come from, for people: the folder, or "bundled". */
    public String decksSource() {
        return folder == null ? "bundled" : folder.toString();
    }

    /** Every deck list, playable ones first, each group by name. A list that can't be read is shown with why. */
    public List<DeckOption> decks() {
        List<DeckOption> out = new ArrayList<>();
        try {
            if (folder != null) {
                try (Stream<Path> files = Files.list(folder)) {
                    for (Path p : files.filter(x -> x.toString().endsWith(".txt")).sorted().toList()) {
                        out.add(option(p.getFileName().toString(), p.toString(), Files.readAllLines(p)));
                    }
                }
            } else {
                ClassLoader cl = getClass().getClassLoader();
                String index;
                try (InputStream in = cl.getResourceAsStream(INDEX)) {
                    if (in == null) {
                        log.warn("{} is not on the classpath: no bundled deck lists", INDEX);
                        return out;
                    }
                    index = new String(in.readAllBytes(), StandardCharsets.UTF_8);
                }
                for (String file : index.lines().map(String::strip).filter(l -> !l.isEmpty()).toList()) {
                    try (InputStream in = cl.getResourceAsStream("decks/" + file)) {
                        if (in == null) {
                            log.warn("{} names {}, which is not on the classpath", INDEX, file);
                            continue;
                        }
                        List<String> lines = new String(in.readAllBytes(), StandardCharsets.UTF_8).lines().toList();
                        out.add(option(file, "decks/" + file, lines));
                    }
                }
            }
        } catch (IOException e) {
            log.error("The deck lists of {} could not be read", decksSource(), e);
        }
        out.sort(Comparator.comparing((DeckOption d) -> !d.playable()).thenComparing(DeckOption::name));
        return out;
    }

    private DeckOption option(String file, String source, List<String> lines) {
        String name = file.replaceFirst("\\.txt$", "");
        Deck d = Deck.parse(name, lines);
        if (d.crypt().isEmpty() || d.library().isEmpty()) {
            return new DeckOption(name, source, null, "not in the precon format (count, id, name)");
        }
        long missing = Stream.concat(d.crypt().stream(), d.library().stream()).distinct()
                .filter(id -> registry.find(id).isEmpty()).count();
        if (missing > 0) {
            return new DeckOption(name, source, null, missing + " cards not scripted yet");
        }
        return new DeckOption(name, source, d, null);
    }
}
