package com.github.enerccio.vtes.app.statistics;

import com.github.enerccio.llm.commons.domain.security.model.User;
import com.github.enerccio.llm.commons.domain.security.service.UserService;
import com.github.enerccio.vtes.app.decks.AppContext;
import com.github.enerccio.vtes.app.decks.Cards;
import com.github.enerccio.vtes.app.decks.DeckService;
import com.github.enerccio.vtes.app.decks.DeckShelf;
import com.github.enerccio.vtes.app.play.GameRunner;
import com.github.enerccio.vtes.app.play.LiveGame;
import com.github.enerccio.vtes.app.play.Prompt;
import com.github.enerccio.vtes.app.replay.Bot;
import com.github.enerccio.vtes.app.replay.CardLibrary;
import com.github.enerccio.vtes.app.replay.CardLibrary.DeckOption;
import com.github.enerccio.vtes.app.replay.NoLongerReplays;
import com.github.enerccio.vtes.app.replay.ReplayService;
import com.github.enerccio.vtes.app.replay.SavedGame;
import com.github.enerccio.vtes.app.replay.SavedGame.Origin;
import com.github.enerccio.vtes.app.replay.SavedGames;
import com.github.enerccio.vtes.app.statistics.GameFacts.State;
import com.github.enerccio.vtes.engine.Deck;
import com.github.enerccio.vtes.engine.PlayerState;
import com.github.enerccio.vtes.engine.Zone;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** What the saved games tell of a deck: real games, saved as the Play page does, found again whatever became of the deck, and seen by two users. */
class PlayedGamesTest {

    @TempDir
    static Path data;

    private static AppContext context;
    private static DeckService decks;
    private static DeckShelf shelf;
    private static CardLibrary library;
    private static SavedGames saves;
    private static PlayedGames games;
    private static ReplayService replays;
    private static User anna;
    private static User bob;

    @BeforeAll
    static void start() throws Exception {
        context = new AppContext(data);
        decks = context.bean(DeckService.class);
        shelf = context.bean(DeckShelf.class);
        library = context.bean(CardLibrary.class);
        saves = context.bean(SavedGames.class);
        games = context.bean(PlayedGames.class);
        replays = context.bean(ReplayService.class);
        anna = user("anna");
        context.as(anna);
        bob = user("bob");
    }

    @AfterAll
    static void stop() {
        if (context != null) {
            context.close();
        }
    }

    @BeforeEach
    void empty() throws Exception {
        context.as(anna);
        if (Files.isDirectory(saves.folder())) {
            try (Stream<Path> files = Files.list(saves.folder())) {
                for (Path f : files.toList()) {
                    Files.delete(f);
                }
            }
        }
    }

    private static User user(String login) throws Exception {
        User u = new User();
        u.setLogin(login);
        u.setAdmin(login.equals("anna"));
        return context.bean(UserService.class).create(u, "a-Test-password-1");
    }

    private static DeckOption bundled(String name) {
        return library.decks().stream().filter(d -> d.name().equals(name)).findFirst().orElseThrow();
    }

    private static List<Deck> table(String... names) {
        return Arrays.stream(names).map(n -> bundled(n).deck()).toList();
    }

    private static DeckOption own(String uuid) {
        return shelf.options().stream().filter(o -> o.source().equals(uuid)).findFirst().orElseThrow();
    }

    /** A game of rule bots, played to its end. */
    private static LiveGame automatic(List<Deck> table, long seed) throws Exception {
        LiveGame live = LiveGame.prepare(library, table, Collections.nCopies(table.size(), Bot.RULES), -1, seed);
        try (GameRunner r = new GameRunner(live, library, () -> {
        })) {
            r.start();
            for (int i = 0; i < 2400 && !live.frame().over() && r.failure() == null; i++) {
                Thread.sleep(50);
            }
            assertNull(r.failure());
        }
        assertTrue(live.frame().over());
        return live;
    }

    private static SavedGame save(LiveGame live, String id, List<Origin> origins) throws Exception {
        SavedGame s = live.toSave(id, "a game", library.registry().version()).of(origins);
        saves.save(s);
        return s;
    }

    private static SavedGame with(SavedGame s, String id, List<String> answers, String result) {
        return new SavedGame(id, s.title(), s.saved(), s.version(), s.seed(), s.humans(), s.decks(), s.bots(), answers, result, s.bargains(), s.pleas(), s.traitors(),
                s.plans(), s.cards(), s.origins(), s.players(), s.draft(), s.turns(), s.recursions(), s.left());
    }

    private static PlayedGames.Found look(String deck) throws Exception {
        CountDownLatch over = new CountDownLatch(1);
        PlayedGames.Found[] last = new PlayedGames.Found[1];
        games.look(deck, f -> {
            last[0] = f;
            if (f == null || f.over()) {
                over.countDown();
            }
        });
        assertTrue(over.await(120, TimeUnit.SECONDS));
        assertNotNull(last[0]);
        return last[0];
    }

    /** The numbers are those of the game as it was played. */
    @Test
    void theFactsAreThoseOfTheGame() throws Exception {
        List<Deck> table = table("v5-toreador", "v5-tremere", "Arika Turbo", "v5-toreador");
        for (long seed : new long[]{4, 5, 6}) {
            LiveGame live = automatic(table, seed);
            GameFacts f = games.facts(save(live, "g" + seed, List.of()), () -> true);
            assertEquals(live.game().over() ? State.ENDED : State.LIMIT, f.state(), String.valueOf(f.why()));
            assertEquals(live.game().turnNumber(), f.turns());
            assertTrue(f.scripts());
            int ousts = 0;
            for (PlayerState p : live.game().players()) {
                GameFacts.Seat x = f.seats().get(p.seat());
                assertEquals((double) p.vp().num() / p.vp().den(), x.vp());
                assertEquals(p.ousted(), x.out() > 0);
                ousts += x.by() >= 0 ? 1 : 0;
                assertEquals(live.game().player(p.seat()).cards(Zone.HAND).stream().filter(i -> live.game().card(i).owner() == p.seat()).count(),
                        x.library().stream().mapToInt(GameFacts.Use::kept).sum());
                x.library().forEach(u -> assertEquals(u.drawn(), u.played() + u.lost() + u.kept()));
                assertTrue(x.library().stream().mapToInt(GameFacts.Use::played).sum() > 0);
                assertTrue(x.crypt().stream().mapToInt(GameFacts.Use::drawn).sum() >= 4);
                assertTrue(p.ousted() ? x.pool().size() == x.out() - 1 : x.pool().size() >= (f.turns() - 1) / 4, "its pool at the end of each round it was in");
            }
            assertEquals(f.seats().stream().mapToDouble(GameFacts.Seat::vp).sum(), ousts + (f.state() == State.ENDED ? 1 : 0), 1e-9, "the last one in has a point more");
        }
        PlayedGames.Found found = look("bundled:v5-toreador");
        assertEquals(6, found.sittings().size(), "it sat twice at each table");
        DeckRecord r = DeckRecord.of(found.sittings());
        assertEquals(3, r.games());
        assertEquals(6, r.counted().size());
        assertEquals(6, r.spread().values().stream().mapToInt(x -> x).sum());
        assertEquals(6, r.endings().values().stream().mapToInt(x -> x).sum());
        assertEquals(2, r.positions().size());
        assertEquals(List.of("Rule bot"), r.players().stream().map(DeckRecord.Group::name).toList());
        assertEquals(6, opponent(r, "v5-toreador").met());
        assertEquals(3, opponent(r, "v5-tremere").prey());
        assertEquals(3, opponent(r, "Arika Turbo").predator());
        assertEquals(6 * bundled("v5-toreador").deck().library().size(), r.library().stream().mapToInt(DeckRecord.CardUse::copies).sum());
        assertEquals(r.library().stream().mapToInt(DeckRecord.CardUse::drawn).sum(), r.library().stream().mapToDouble(DeckRecord.CardUse::expected).sum(), 1);
        assertEquals(3, DeckRecord.of(look("bundled:v5-tremere").sittings()).games());
        assertEquals(0, look("bundled:v5-ventrue").sittings().size());
    }

    /** A computer player with a name is counted by it, under its last one when it was renamed, and not together with another of that name. */
    @Test
    void aPlayerIsCountedByItsName() throws Exception {
        List<Deck> table = table("v5-toreador", "v5-tremere");
        String[][] who = {{"id-1", "Old"}, {"id-2", "New"}, {"id-1", "New"}, null};
        for (int i = 0; i < who.length; i++) {
            SavedGame s = automatic(table, 40 + i).toSave("p" + i, "a game", library.registry().version());
            saves.save(new SavedGame(s.id(), s.title(), java.time.Instant.ofEpochSecond(1_000_000 + i), s.version(), s.seed(), s.humans(), s.decks(), s.bots(), s.answers(), s.result(), s.bargains(),
                    s.pleas(), s.traitors(), s.plans(), s.cards(), List.of(), who[i] == null ? List.of() : List.of(new SavedGame.Player(who[i][0], who[i][1], null, 0)), s.draft(), s.turns(), s.recursions(), s.left()));
        }
        DeckRecord r = DeckRecord.of(look("bundled:v5-toreador").sittings());
        assertEquals(List.of("New 2", "New 1", "Rule bot 1"), r.players().stream().map(g -> g.name() + " " + g.results()).sorted(java.util.Comparator.reverseOrder()).sorted(
                java.util.Comparator.comparing((String x) -> x.startsWith("Rule"))).toList());
    }

    private static DeckRecord.Opponent opponent(DeckRecord r, String name) {
        return r.opponents().stream().filter(o -> o.name().equals(name)).findFirst().orElseThrow();
    }

    /** The numbers of a game that several people still play would tell them what the others hold: it is counted when it is over. */
    @Test
    void aGameOfSeveralPeopleIsCountedWhenItIsOver() throws Exception {
        List<Deck> table = table("v5-toreador", "v5-tremere", "v5-ventrue");
        LiveGame live = LiveGame.prepare(library, com.github.enerccio.vtes.app.replay.GameCards.official(library.registry()), table, Arrays.asList(null, Bot.RULES, null),
                java.util.Map.of(0, "anna", 2, "bob"), 3, java.util.Map.of(), false, List.of()).playOn();
        save(live, "several", List.of());
        assertEquals(List.of(), look("bundled:v5-toreador").sittings());
        assertTrue(live.leave(2, Bot.RULES));
        while (live.asked() >= 0) {
            var p = live.prompt();
            live.answer(live.asked(), p.seq(), p.passId() != null ? p.passId() : p.choices().getFirst().id());
        }
        save(live, "several", List.of());
        assertEquals("A person", look("bundled:v5-toreador").sittings().getFirst().player());
        assertTrue(look("bundled:v5-toreador").sittings().getFirst().counts());
        assertEquals("A person, then Rule bot", look("bundled:v5-ventrue").sittings().getFirst().player());
    }

    /** A save says which deck and version it was; one that doesn't is matched by name and cards, and what is in doubt is not counted. */
    @Test
    void aDeckIsFoundWhateverItIsCalled() throws Exception {
        String id = shelf.copy("bundled:v5-toreador").deck().getUuid();
        Cards one = decks.visible(id).cards();
        DeckOption first = own(id);
        Deck foe = bundled("v5-tremere").deck();
        SavedGame game = save(automatic(List.of(first.deck(), foe), 1), "told", List.of(shelf.origin(first), shelf.origin(bundled("v5-tremere"))));
        assertEquals(List.of(new Origin(id, 1), new Origin("bundled:v5-tremere", 0)), saves.list().getFirst().origins());
        int card = one.library().keySet().iterator().next();
        decks.addVersion(id, one.with(card, 1), null);
        DeckOption second = own(id);
        assertEquals(2, shelf.origin(second).version());
        assertEquals(1, shelf.origin(first).version(), "as it was when it was chosen");
        save(automatic(List.of(second.deck(), foe), 2), "silent", List.of());
        // a list that was under the name once and is not kept
        save(automatic(List.of(new Deck(first.name(), first.deck().crypt(), first.deck().library().subList(0, 70)), foe), 3), "doubt", List.of());
        PlayedGames.Found f = look(id);
        assertEquals(List.of("silent:2", "told:1"), f.sittings().stream().map(s -> s.game() + ":" + s.version()).sorted().toList());
        assertEquals(1, f.doubt());

        // renamed: one that names it is found by that, the other by its cards
        shelf.describe(decks.visible(id).deck(), d -> new DeckShelf.Details("Another name", d.author(), d.description(), d.tags(), false));
        assertEquals(List.of("silent:true", "told:false"), look(id).sittings().stream().map(s -> s.game() + ":" + s.renamed()).sorted().toList());
        // the owner's copy has the same cards: now nobody can tell whose game it was
        String copy = shelf.copy(id).deck().getUuid();
        assertEquals(List.of("told"), look(id).sittings().stream().map(Sitting::game).toList());
        assertEquals(0, look(copy).sittings().size());
        // in the trash it is still one of the owner's; purged it is none
        decks.trash(copy, true);
        assertEquals(1, look(id).sittings().size());
        decks.remove(copy);
        assertEquals(2, look(id).sittings().size());
        // a version that isn't there: it was the deck all the same, and its cards say which version
        saves.save(with(game, "again", game.answers(), game.result()).of(List.of(new Origin(id, 9), new Origin("bundled:v5-tremere", 0))));
        assertEquals(1, look(id).sittings().stream().filter(s -> s.game().equals("again")).findFirst().orElseThrow().version());
        // the same game twice is one game
        DeckRecord r = DeckRecord.of(look(id).sittings());
        assertEquals(3, r.games());
        assertEquals(2, r.counted().size());
        assertEquals(1, r.twice());
    }

    @Test
    void whatCantBePlayedThroughIsSaidPlainly() throws Exception {
        SavedGame s = save(automatic(table("v5-toreador", "v5-tremere", "v5-ventrue"), 8), "good", List.of());
        List<String> answers = new ArrayList<>(s.answers());
        int half = answers.size() / 2;
        answers.set(half, "nothing-like-it");
        SavedGame other = with(s, "other", answers, s.result());
        SavedGame longer = with(s, "longer", Stream.concat(s.answers().stream(), Stream.of("pass")).toList(), s.result());
        SavedGame elsewhere = with(s, "elsewhere", s.answers().subList(0, half), s.result());
        for (SavedGame b : List.of(other, longer, elsewhere)) {
            saves.save(b);
            GameFacts f = games.facts(b, () -> true);
            assertEquals(State.LOST, f.state(), b.id());
            String said = assertThrows(NoLongerReplays.class, () -> replays.replay(b), b.id()).getMessage();
            for (String text : List.of(f.why(), said)) {
                assertTrue(text.startsWith("This saved game can't be played through any more."), text);
                assertFalse(text.contains("Exception") || text.contains("nothing-like-it"), text);
            }
        }
        String said = assertThrows(NoLongerReplays.class, () -> replays.replay(other)).getMessage();
        assertTrue(said.contains("after " + half + " of its " + answers.size() + " decisions"), said);
        assertThrows(NoLongerReplays.class, () -> LiveGame.restore(library, with(other, "x", answers, null)));
        saves.save(with(s, "middle", s.answers().subList(0, half), null));
        DeckRecord r = DeckRecord.of(look("bundled:v5-tremere").sittings());
        assertEquals(5, r.games());
        assertEquals(1, r.counted().size());
        assertEquals(3, r.lost().size());
        assertEquals(1, r.unfinished());
        assertEquals(s.answers(), replays.replay(s).answers());
    }

    /** A person's game ends with them: the result is known of their deck alone. */
    @Test
    void aGameLeftByItsPersonCountsForTheirDeckOnly() throws Exception {
        LiveGame live = null;
        for (long seed = 1; seed < 6 && (live == null || !live.game().player(0).ousted() || live.game().over()); seed++) {
            live = LiveGame.start(library, table("v5-toreador", "v5-tremere", "v5-ventrue"), Arrays.asList(null, Bot.RULES, Bot.RULES), 0, seed);
            for (int n = 0; n < 5000 && live.prompt() != null; n++) {
                Prompt p = live.prompt();
                live.answer(p.seq(), p.passId() != null ? p.passId() : p.choices().getFirst().id()); // does next to nothing
            }
        }
        assertTrue(live.game().player(0).ousted() && !live.game().over());
        SavedGame s = save(live, "left", List.of());
        assertEquals("You were ousted on turn " + live.game().turnNumber(), s.result());
        assertEquals(State.LEFT, games.facts(s, () -> true).state());
        assertTrue(replays.replay(s).result().startsWith(s.result()));
        DeckRecord mine = DeckRecord.of(look("bundled:v5-toreador").sittings());
        assertEquals(1, mine.counted().size());
        assertEquals("A person", mine.players().getFirst().name());
        assertEquals(0, mine.averageOf());
        DeckRecord theirs = DeckRecord.of(look("bundled:v5-tremere").sittings());
        assertEquals(0, theirs.counted().size());
        assertEquals(1, theirs.left());
    }

    /** What was found is kept until the save changes, and goes with it. */
    @Test
    void aGameIsPlayedThroughOnce() throws Exception {
        SavedGame s = save(automatic(table("v5-toreador", "v5-tremere"), 9), "kept", List.of());
        GameFacts f = games.facts(s, () -> true);
        Path file = games.folder().resolve("kept.json");
        assertTrue(Files.isRegularFile(file));
        assertEquals(f, games.facts(s, () -> {
            throw new AssertionError("played again");
        }));
        Files.writeString(file, "{ broken");
        assertEquals(f, games.facts(s, () -> true));
        saves.save(with(s, "kept", s.answers().subList(0, 40), null));
        assertEquals(State.UNFINISHED, look("bundled:v5-toreador").sittings().getFirst().facts().state());
        Files.delete(saves.folder().resolve("kept.vtes-game"));
        assertEquals(0, look("bundled:v5-toreador").sittings().size());
        assertFalse(Files.exists(file));
        assertThrows(CancellationException.class, () -> games.facts(s, () -> false));
        assertFalse(Files.exists(file), "given up in the middle nothing is kept");
    }

    /** Bob sees the games of a deck shared with him, and no name of one that isn't. */
    @Test
    void onlyDecksOneMaySee() throws Exception {
        String shared = shelf.copy("bundled:v5-toreador").deck().getUuid();
        shelf.describe(decks.visible(shared).deck(), d -> new DeckShelf.Details("For all", null, null, null, true));
        String secret = shelf.copy("bundled:v5-tremere").deck().getUuid();
        shelf.describe(decks.visible(secret).deck(), d -> new DeckShelf.Details("My secret", null, null, null, false));
        List<DeckOption> table = List.of(own(shared), own(secret), bundled("v5-ventrue"));
        save(automatic(table.stream().map(DeckOption::deck).toList(), 3), "both", table.stream().map(o -> shelf.origin(o)).toList());
        assertEquals(List.of("For all (anna)", "My secret (anna)", "v5-ventrue"), look(shared).sittings().getFirst().decks());
        context.as(bob);
        assertEquals(List.of("For all (anna)", PlayedGames.HIDDEN, "v5-ventrue"), look(shared).sittings().getFirst().decks());
        assertThrows(IllegalArgumentException.class, () -> games.look(secret, x -> {
        }));
        assertThrows(IllegalArgumentException.class, () -> games.look("no-such-deck", x -> {
        }));
        context.as(anna);
        decks.trash(shared, true);
        assertThrows(IllegalArgumentException.class, () -> games.look(shared, x -> {
        }));
    }
}
