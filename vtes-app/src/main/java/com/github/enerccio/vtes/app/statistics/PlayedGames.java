package com.github.enerccio.vtes.app.statistics;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.github.enerccio.llm.commons.Configuration;
import com.github.enerccio.llm.commons.domain.security.model.User;
import com.github.enerccio.vtes.app.cards.CustomCards;
import com.github.enerccio.vtes.app.decks.Cards;
import com.github.enerccio.vtes.app.decks.DeckService;
import com.github.enerccio.vtes.app.decks.DeckShelf;
import com.github.enerccio.vtes.app.decks.StoredDeck;
import com.github.enerccio.vtes.app.decks.StoredDeckVersion;
import com.github.enerccio.vtes.app.replay.CardLibrary;
import com.github.enerccio.vtes.app.replay.CardLibrary.DeckOption;
import com.github.enerccio.vtes.app.replay.SavedGame;
import com.github.enerccio.vtes.app.replay.SavedGames;
import com.github.enerccio.vtes.app.tables.Tables;
import com.github.enerccio.vtes.engine.CardRegistry;
import com.github.enerccio.vtes.engine.Deck;
import com.github.enerccio.vtes.engine.Game;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.DisposableBean;
import org.springframework.beans.factory.annotation.Autowired;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CancellationException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Finds the saved games a deck sat in and what they tell of it. Each game is played through once, in the background, and what was found is kept
 * ({@link GameFacts}, a file for each save in {@code game-facts} of the data folder) for every deck that sat in it, until the save, the cards or the
 * engine change. Those files can be deleted at any time.
 * <p>
 * <b>Which deck a seat had:</b> a save says it ({@link SavedGame.Origin}). One that doesn't has the deck's name at the table and its cards: a bundled
 * deck is known by its name; a user's by its name and the cards of one of its versions, or, when it had another name then, by the cards alone, as long as no other deck of
 * its owner is meant. What is in doubt is counted and left out.
 */
public class PlayedGames implements DisposableBean {

    private static final Logger log = LoggerFactory.getLogger(PlayedGames.class);

    private static final ObjectMapper JSON = new ObjectMapper();
    /** Changed with what {@link GameFacts} means, so that the files are made again. */
    private static final String FORMAT = "1";
    private static final int THREADS = 2;
    private static final long TELL_NANOS = 700_000_000L;
    /** What a deck is called that the user may not see. */
    static final String HIDDEN = "A deck not shared with you";

    /**
     * What was found so far.
     *
     * @param done    the games looked at, of {@code all} the deck sat in
     * @param doubt   games under the deck's name with cards it never had, as far as that is kept; they are left out
     * @param over    nothing more is coming
     */
    public record Found(List<Sitting> sittings, int done, int all, int doubt, boolean over) {
    }

    /** The deck whose games are looked for, with what the user may know. */
    private record Wanted(String id, StoredDeck stored, String name, List<StoredDeckVersion> versions, Cards bundled, Set<String> visible, String login) {
    }

    /** A seat with the deck. */
    private record Seat(SavedGame save, int seat, int version, boolean renamed) {
    }

    private final CardLibrary library;
    private final SavedGames saves;
    private final CustomCards customs;
    private final Configuration configuration;
    private final ExecutorService pool = Executors.newFixedThreadPool(THREADS, Thread.ofPlatform().name("vtes-games-", 0).daemon(true).priority(Thread.MIN_PRIORITY).factory());
    /** One of them is held while a save is played through, so that nobody does it twice. */
    private final Object[] locks = Stream.generate(Object::new).limit(64).toArray();
    private volatile boolean closed;
    private String engine;

    @Autowired
    private DeckService decks;

    @Autowired
    private DeckShelf shelf;

    @Autowired
    private Tables tables;

    @Autowired
    private User user;

    public PlayedGames(CardLibrary library, SavedGames saves, CustomCards customs, Configuration configuration) {
        this.library = library;
        this.saves = saves;
        this.customs = customs;
        this.configuration = configuration;
    }

    @Override
    public void destroy() {
        closed = true;
        pool.shutdownNow();
    }

    /**
     * Looks for the games of a deck the current user may see. Every user may replay every saved game, so all of them count, and those of tables of several people for who sat there; the names of decks that are
     * not shared with the user are left out.
     *
     * @param deck its id, as in {@link DeckShelf}
     * @param tell told on another thread of what was found, now and then and once more at the end
     * @return stops the search
     * @throws IllegalArgumentException when the user may not see the deck
     */
    public Runnable look(String deck, Consumer<Found> tell) throws Exception {
        Wanted w = wanted(deck);
        List<SavedGame> together = tables.games();
        boolean[] stopped = new boolean[1];
        BooleanSupplier on = () -> {
            synchronized (stopped) {
                return !stopped[0] && !closed;
            }
        };
        pool.execute(() -> {
            try {
                search(w, together, tell, on);
            } catch (CancellationException e) {
                // nobody waits for it any more
            } catch (Exception | StackOverflowError e) {
                log.error("The saved games of the deck {} could not be read", deck, e);
                tell.accept(null);
            }
        });
        return () -> {
            synchronized (stopped) {
                stopped[0] = true;
            }
        };
    }

    private Wanted wanted(String id) throws Exception {
        Set<String> visible = shelf.options().stream().map(DeckOption::name).collect(Collectors.toSet());
        String login = user.getLogin();
        DeckOption bundled = shelf.bundled(id);
        if (bundled != null) {
            return new Wanted(id, null, bundled.name(), List.of(), bundled.playable() ? Cards.of(bundled.deck(), List.of()) : Cards.NONE, visible, login);
        }
        DeckService.Shelved s = decks.visible(id);
        if (s == null) {
            throw new IllegalArgumentException("the deck is not there any more, or it is not shared with you");
        }
        return new Wanted(id, s.deck(), s.deck().playingName(), decks.versions(id), null, visible, login);
    }

    private void search(Wanted w, List<SavedGame> together, Consumer<Found> tell, BooleanSupplier on) {
        List<SavedGame> all = Stream.concat(saves.list().stream(), together.stream()).sorted(java.util.Comparator.comparing(SavedGame::saved).reversed()).toList();
        List<Seat> seats = new ArrayList<>();
        Map<String, List<Cards>> others = null;
        Set<String> doubt = new HashSet<>();
        for (SavedGame g : all) {
            if (g.withheld()) {
                continue; // its numbers would tell its people what the others hold
            }
            for (int i = 0; i < g.decks().size(); i++) {
                if (others == null && w.stored != null && g.origin(i) == null) {
                    others = decks.others(w.stored);
                }
                Seat s = seat(w, g, i, others);
                if (s != null && s.version < 0) {
                    doubt.add(g.id());
                } else if (s != null) {
                    seats.add(s);
                }
            }
        }
        tidy(all);
        List<SavedGame> games = seats.stream().map(Seat::save).distinct().toList();
        List<Sitting> found = new ArrayList<>();
        long told = System.nanoTime();
        for (int i = 0; i < games.size(); i++) {
            if (!on.getAsBoolean()) {
                return;
            }
            if (i == 0 || System.nanoTime() - told > TELL_NANOS) {
                told = System.nanoTime();
                tell.accept(new Found(List.copyOf(found), i, games.size(), doubt.size(), false));
            }
            SavedGame g = games.get(i);
            GameFacts facts = facts(g, on);
            List<String> names = g.decks().stream().map(d -> name(w, d.name())).toList();
            for (Seat s : seats) {
                if (s.save == g) {
                    found.add(new Sitting(g.id(), g.saved(), s.seat, s.version, s.renamed, names, g.people(), g.left(), g.bots(), g.players(), Cards.of(g.decks().get(s.seat), List.of()), facts));
                }
            }
        }
        if (on.getAsBoolean()) {
            tell.accept(new Found(List.copyOf(found), games.size(), games.size(), doubt.size(), true));
        }
    }

    /** What the user may call a deck of a table: their own and those they see now have their names. */
    private static String name(Wanted w, String deck) {
        String plain = deck.replaceFirst("\\.txt$", "");
        boolean users = plain.matches(".* \\([^()]+\\)") && !w.visible.contains(plain);
        return !users || plain.endsWith(" (" + w.login + ")") ? plain : HIDDEN;
    }

    // ---- which deck it was --------------------------------------------------------------------------------------------

    /** The seat when it had the deck, with -1 for its version when that is in doubt; null when it had another. */
    private static Seat seat(Wanted w, SavedGame g, int seat, Map<String, List<Cards>> others) {
        Deck deck = g.decks().get(seat);
        SavedGame.Origin origin = g.origin(seat);
        if (origin != null && !origin.deck().equals(w.id)) {
            return null;
        }
        String name = deck.name().replaceFirst("\\.txt$", "");
        if (w.stored == null) {
            return origin == null && !name.equals(w.name) ? null : new Seat(g, seat, Cards.of(deck, List.of()).equals(w.bundled) ? 1 : 0, false);
        }
        if (origin == null && !name.equals(w.name) && !name.endsWith(" (" + w.stored.getOwner().getLogin() + ")")) {
            return null;
        }
        Cards cards = Cards.of(deck, List.of());
        int version = 0;
        for (StoredDeckVersion v : w.versions) {
            if (same(v.cards(), cards) && (version == 0 || origin != null && origin.version() == v.getNumber())) {
                version = v.getNumber(); // a deck that came back to its old cards has them twice: the last one, unless the save says
            }
        }
        if (origin != null) {
            return new Seat(g, seat, version, false);
        }
        if (name.equals(w.name)) {
            return new Seat(g, seat, version == 0 ? -1 : version, false);
        }
        if (version == 0 || others.containsKey(name) || others.values().stream().flatMap(List::stream).anyMatch(c -> same(c, cards))) {
            return null;
        }
        return new Seat(g, seat, version, true);
    }

    private static boolean same(Cards a, Cards b) {
        return a.crypt().equals(b.crypt()) && a.library().equals(b.library());
    }

    // ---- what became of it --------------------------------------------------------------------------------------------

    /** What a save tells, as kept or found by playing it through. */
    GameFacts facts(SavedGame save, BooleanSupplier on) {
        String key = key(save);
        synchronized (locks[Math.floorMod(save.id().hashCode(), locks.length)]) {
            Path file = folder().resolve(file(save.id()) + ".json");
            try {
                if (Files.isRegularFile(file)) {
                    GameFacts kept = JSON.readValue(file.toFile(), GameFacts.class);
                    if (key.equals(kept.key())) {
                        return kept;
                    }
                }
            } catch (IOException e) {
                log.warn("{} can't be read and is made again: {}", file, e.toString());
            }
            GameFacts facts;
            CardRegistry registry = null;
            RuntimeException none = null;
            try {
                registry = customs.of(save.cards());
            } catch (RuntimeException e) {
                none = e;
            }
            String scripts = library.registry().version();
            facts = registry == null ? GameFactsReader.lost(key, none, scripts.equals(save.version())) : GameFactsReader.read(save, registry, scripts, key, on);
            if (facts.state() == GameFacts.State.LOST) {
                log.info("The saved game {} can't be played through: {}", save.id(), facts.why());
            }
            try {
                Files.createDirectories(folder());
                Path tmp = folder().resolve(file(save.id()) + ".tmp");
                JSON.writeValue(tmp.toFile(), facts);
                Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING);
            } catch (IOException e) {
                log.warn("What the saved game {} tells could not be kept: {}", save.id(), e.toString());
            }
            return facts;
        }
    }

    /** The name of the file of a game: that of a table has a folder in its id. */
    private static String file(String game) {
        return game.replace('/', '.');
    }

    Path folder() {
        return configuration.getFolder().toPath().resolve("game-facts");
    }

    /** Takes away what is kept of games that are not there any more. */
    private void tidy(List<SavedGame> all) {
        Set<String> there = all.stream().map(g -> file(g.id()) + ".json").collect(Collectors.toSet());
        try {
            saves.tables().forEach(t -> there.add(file(SavedGames.ofTable(t)) + ".json")); // also those the user of now can't see
        } catch (IOException e) {
            log.warn("The games of the tables could not be listed: {}", e.toString());
            return;
        }
        if (!Files.isDirectory(folder())) {
            return;
        }
        try (Stream<Path> files = Files.list(folder())) {
            for (Path f : files.filter(f -> f.toString().endsWith(".json") && !there.contains(f.getFileName().toString())).toList()) {
                Files.deleteIfExists(f);
            }
        } catch (IOException e) {
            log.warn("The folder {} could not be tidied: {}", folder(), e.toString());
        }
    }

    /** The same as long as playing the save through gives the same: its decks and answers, the cards and the engine. */
    private String key(SavedGame g) {
        return hash(String.join("\n", FORMAT, engine(), library.registry().version(), g.version(), String.valueOf(g.seed()), g.seats(), g.bargains() + "," + g.pleas() + (g.draft() ? ",draft" : "") + (g.turns() > 0 ? "," + g.turns() : "") + (g.recursions() > 0 ? ",recursions " + g.recursions() : "") + (g.left().isEmpty() ? "" : "," + g.left()),
                String.valueOf(g.result()), g.cards().toString(), g.decks().toString(), g.answers().toString()).getBytes(StandardCharsets.UTF_8));
    }

    /** Which engine this is: its JAR's content; where it is no JAR (a build in an IDE), this start of the app. */
    private synchronized String engine() {
        if (engine == null) {
            try {
                Path jar = Path.of(Game.class.getProtectionDomain().getCodeSource().getLocation().toURI());
                engine = Files.isRegularFile(jar) ? hash(Files.readAllBytes(jar)) : null;
            } catch (Exception e) {
                log.debug("The engine is in no file: {}", e.toString());
            }
            if (engine == null) {
                engine = UUID.randomUUID().toString();
            }
        }
        return engine;
    }

    private static String hash(byte[] of) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(of), 0, 16);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
