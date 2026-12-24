package com.github.enerccio.vtes.app.replay;

import com.github.enerccio.llm.commons.Configuration;
import com.github.enerccio.vtes.bots.DeckPlan;
import com.github.enerccio.vtes.bots.llm.DeckNotes;
import com.github.enerccio.vtes.bots.llm.DeckStudy;
import com.github.enerccio.vtes.bots.llm.LlmClient;
import com.github.enerccio.vtes.bots.llm.Toolbox;
import com.github.enerccio.vtes.dsl.CardScripts;
import com.github.enerccio.vtes.engine.CardRegistry;
import com.github.enerccio.vtes.engine.CardSearch;
import com.github.enerccio.vtes.engine.Deck;
import com.github.enerccio.vtes.engine.DeckList;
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
import java.util.Set;
import java.util.TreeSet;
import java.util.function.BiFunction;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * The compiled card scripts (compiled once, at start) and the deck lists. The deck lists are the files named in
 * {@code index.txt} ({@code data/decks/index.txt}, one file per line), read by name, never by listing a folder or scanning
 * the classpath. {@code data/decks} is bundled in the app (classpath {@code decks/}), so it runs in any servlet container;
 * a folder named by the setting {@code vtes.decks} is read instead when it exists (the repository's {@code data/decks}
 * under {@code mvn jetty:run}, so lists edited there show up without a rebuild), by its own {@code index.txt}. A deck is playable when it reads as a precon list or a VDB text export and
 * every card in it has a script; the others are listed with the reason, so the view can show why they can't be chosen yet.
 */
public final class CardLibrary {

    private static final Logger log = LoggerFactory.getLogger(CardLibrary.class);

    /** The list of deck files, one name per line: {@code data/decks/index.txt}, bundled as {@code decks/index.txt}. */
    static final String INDEX_FILE = "index.txt";

    /** A deck list: {@code deck} is null when it can't be played, and {@code problem} says why. */
    public record DeckOption(String name, String source, Deck deck, String problem) {
        public boolean playable() {
            return deck != null;
        }
    }

    private final Path folder;
    private final CardRegistry registry;

    private CardSearch search;

    /** What is kept about a deck that is none of the lists, by its name; null when it isn't known. */
    private java.util.function.Function<String, About> stored = name -> null;

    /**
     * What a deck's author says about it, and the bots' plan for it; either may be null.
     *
     * @param versions the deck as it is and as it was, with all its cards: the plan may name cards of any of them
     */
    public record About(String comments, String plan, Supplier<List<Deck>> versions) {
    }

    /** Where the models' notes on the decks are kept, null for none. */
    private Supplier<Path> notesFolder;

    /** @param notesFolder the folder of the models' notes on the decks; blank for {@code deck-notes} in the app's data folder */
    public CardLibrary(String decksFolder, String notesFolder, Configuration configuration) {
        this(decksFolder);
        this.notesFolder = () -> notesFolder == null || notesFolder.isBlank()
                ? configuration.getFolder().toPath().resolve("deck-notes") : Path.of(notesFolder);
    }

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

    /** The search over every card, made when it is first asked for. */
    public synchronized CardSearch search() {
        if (search == null) {
            search = new CardSearch(registry);
        }
        return search;
    }

    public CardRegistry registry() {
        return registry;
    }

    /** Where the deck lists come from, for people: the folder, or "bundled". */
    public String decksSource() {
        return folder == null ? "bundled" : folder.toString();
    }

    /**
     * Every deck list, playable ones first, each group by name. A list that can't be read is shown with why. The lists
     * are the files named in {@code index.txt} (one per line), read by name from the folder or the classpath alike.
     */
    public List<DeckOption> decks() {
        List<DeckOption> out = new ArrayList<>();
        try {
            String index = read(INDEX_FILE);
            if (index == null) {
                log.warn("{} has no {}: no deck lists", decksSource(), INDEX_FILE);
                return out;
            }
            for (String file : index.lines().map(String::strip).filter(l -> !l.isEmpty()).toList()) {
                String text = read(file);
                if (text == null) {
                    log.warn("{} in {} names {}, which is not there", INDEX_FILE, decksSource(), file);
                    continue;
                }
                out.add(option(file, folder == null ? "decks/" + file : folder.resolve(file).toString(), text.lines().toList()));
            }
        } catch (IOException e) {
            log.error("The deck lists of {} could not be read", decksSource(), e);
        }
        out.sort(Comparator.comparing((DeckOption d) -> !d.playable()).thenComparing(DeckOption::name));
        return out;
    }

    /** Whether a bundled deck is one that was sold so: their files begin with the product ({@code v5-toreador}, {@code sw-lasombra}). */
    public static boolean precon(String deck) {
        return deck.matches("[a-z]{1,2}\\d?[a-z]?-.+");
    }

    /** The plan of a deck by the deck's name ({@code plans/<deck>.yaml} among the deck lists), as written, or null. */
    public String plan(String deck) {
        try {
            String plan = read("plans/" + deck.replaceFirst("\\.txt$", "") + ".yaml");
            About about = plan == null ? stored.apply(deck) : null;
            return about == null ? plan : about.plan();
        } catch (IOException e) {
            log.warn("The plan of {} could not be read: {}", deck, e.toString());
            return null;
        }
    }

    public BotPlan botPlan(Deck deck) {
        return botPlan(deck, registry);
    }

    /**
     * The plan the bots play a deck to, by the deck's name; null when it has none, or one that can't be used (which is logged).
     *
     * @param registry the cards of the game: those of {@link #custom}
     */
    public BotPlan botPlan(Deck deck, CardRegistry registry) {
        String text = plan(deck.name());
        if (text == null || text.isBlank()) {
            return null;
        }
        List<Integer> crypt = new ArrayList<>(deck.crypt());
        List<Integer> library = new ArrayList<>(deck.library());
        for (Deck d : versions(deck.name())) {
            crypt.addAll(d.crypt());
            library.addAll(d.library());
        }
        BotPlan plan = new BotPlan(text, new Deck(deck.name(), known(crypt, registry), known(library, registry)));
        return plans(deck, plan, registry) == DeckPlan.Library.NONE ? null : plan;
    }

    private static List<Integer> known(List<Integer> cards, CardRegistry registry) {
        return cards.stream().distinct().sorted().filter(id -> registry.find(id).isPresent()).toList();
    }

    private List<Deck> versions(String deck) {
        About about = stored.apply(deck);
        return about == null ? List.of() : about.versions().get();
    }

    /** The numbers of the custom cards a game with the deck has to know: its own, and those of its versions when it has a plan, which may name them. */
    public Set<Integer> custom(Deck deck) {
        String plan = plan(deck.name());
        return Stream.concat(Stream.of(deck), plan == null || plan.isBlank() ? Stream.empty() : versions(deck.name()).stream())
                .flatMap(d -> Stream.concat(d.crypt().stream(), d.library().stream())).filter(CardRegistry::custom).collect(Collectors.toCollection(TreeSet::new));
    }

    public DeckPlan.Library plans(Deck deck, BotPlan plan) {
        return plans(deck, plan, registry);
    }

    /** The plan for a bot that plays the deck; none when it is null, or can't be used (any more). */
    public DeckPlan.Library plans(Deck deck, BotPlan plan, CardRegistry registry) {
        try {
            return plan == null ? DeckPlan.Library.NONE : plan.of(deck, registry);
        } catch (RuntimeException e) {
            log.warn("The bots play {} without its plan: {}", deck.name(), e.getMessage());
            return DeckPlan.Library.NONE;
        }
    }

    /** What the deck's author says about it in the deck list, or null; {@code deck} is the name of its file. */
    public String comments(String deck) {
        try {
            String text = read(deck.endsWith(".txt") ? deck : deck + ".txt");
            if (text == null) {
                About about = stored.apply(deck);
                return about == null ? null : about.comments();
            }
            return DeckNotes.comments(text.lines().toList());
        } catch (IOException e) {
            log.warn("The list of {} could not be read: {}", deck, e.toString());
            return null;
        }
    }

    /** Where {@link #comments} and {@link #plan} look for the decks that are none of the lists (the users' decks). */
    public void storedDecks(java.util.function.Function<String, About> stored) {
        this.stored = stored;
    }

    /** The author a bundled deck list names, or null. */
    public String author(String deck) {
        try {
            String text = read(deck.endsWith(".txt") ? deck : deck + ".txt");
            return text == null ? null : DeckList.read(deck, text.lines().toList(), registry).author();
        } catch (IOException e) {
            log.warn("The list of {} could not be read: {}", deck, e.toString());
            return null;
        }
    }

    /** Gives a deck what every kind of models knows about another one (its copy, or the deck under its old name), unless it has notes. */
    public void copyNotes(String from, String to) {
        if (notesFolder == null || from.equals(to) || !Files.isDirectory(notesFolder.get())) {
            return;
        }
        List<Path> folders = new ArrayList<>(List.of(notesFolder.get()));
        try (var all = Files.list(notesFolder.get())) {
            all.filter(Files::isDirectory).forEach(folders::add);
        } catch (IOException e) {
            log.warn("The notes on the decks could not be read: {}", e.toString());
        }
        for (Path f : folders) {
            DeckNotes n = new DeckNotes(f);
            if (n.plan(to) == null && n.lessons(to) == null && (n.plan(from) != null || n.lessons(from) != null)) {
                n.keep(to, n.plan(from));
                n.keepLessons(to, n.lessons(from));
            }
        }
    }

    /** What the models wrote about the decks, or null when it isn't kept; {@code of} is the folder of a kind of models, or empty. */
    public DeckNotes notes(String of) {
        return notesFolder == null ? null : new DeckNotes(of.isEmpty() ? notesFolder.get() : notesFolder.get().resolve(of));
    }

    /**
     * What a model gets to play the deck by: its own strategy for it, worked out now if there is none yet (minutes),
     * and the lessons of its earlier games; the bots' plan when it can't be made. Null when there is nothing.
     *
     * @param registry the cards of the game
     * @param of     as in {@link #notes}
     * @param clients makes the client of the model that works the strategy out
     */
    public String modelPlan(Deck deck, CardRegistry registry, String of, BiFunction<String, Toolbox, LlmClient> clients) {
        DeckNotes notes = notes(of);
        if (notes == null) {
            return plan(deck.name());
        }
        if (notes.plan(deck.name()) == null) {
            try {
                notes.study(registry, deck, new DeckStudy.Given(plan(deck.name()), null, notes.lessons(deck.name()), comments(deck.name())),
                        clients, s -> log.debug("{}: {}", deck.name(), s));
            } catch (RuntimeException e) {
                log.warn("The model could not study {}: {}", deck.name(), e.toString());
            }
        }
        return notes.text(deck.name(), this::plan);
    }

    /** A file of the deck lists by name, from the folder or the bundled {@code decks/}; null when it isn't there. */
    private String read(String file) throws IOException {
        if (folder != null) {
            Path p = folder.resolve(file);
            return Files.isRegularFile(p) ? Files.readString(p, StandardCharsets.UTF_8) : null;
        }
        try (InputStream in = getClass().getClassLoader().getResourceAsStream("decks/" + file)) {
            return in == null ? null : new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    private DeckOption option(String file, String source, List<String> lines) {
        String name = file.replaceFirst("\\.txt$", "");
        Deck.Read r = Deck.parse(name, lines, registry);
        if (!r.unknown().isEmpty()) {
            return new DeckOption(name, source, null, r.unknown().size() + " cards not scripted yet");
        }
        if (r.deck().crypt().isEmpty() || r.deck().library().isEmpty()) {
            return new DeckOption(name, source, null, "not a deck list (precon format, or a VDB text export)");
        }
        return new DeckOption(name, source, r.deck(), null);
    }
}
