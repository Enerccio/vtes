package com.github.enerccio.vtes.app.players;

import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.github.enerccio.llm.commons.domain.security.model.User;
import com.github.enerccio.llm.commons.domain.security.service.UserService;
import com.github.enerccio.llm.commons.domain.service.CleanupService;
import com.github.enerccio.vtes.app.decks.AppContext;
import com.github.enerccio.vtes.app.play.GameRunner;
import com.github.enerccio.vtes.app.play.LiveGame;
import com.github.enerccio.vtes.app.players.PlayerService.Sheet;
import com.github.enerccio.vtes.app.replay.Bot;
import com.github.enerccio.vtes.app.replay.CardLibrary;
import com.github.enerccio.vtes.app.replay.GameCards;
import com.github.enerccio.vtes.app.replay.SavedGame;
import com.github.enerccio.vtes.app.replay.SavedGames;
import com.github.enerccio.vtes.bots.llm.Chat;
import com.github.enerccio.vtes.bots.llm.LlmClient;
import com.github.enerccio.vtes.bots.llm.PlayerMind;
import com.github.enerccio.vtes.engine.Deck;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.slf4j.LoggerFactory;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.function.BinaryOperator;
import java.util.function.BooleanSupplier;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The computer players with a name, their memories, and their games with a stubbed model, in the app's own Spring context. */
class ComputerPlayersTest {

    /** Stands in memories and what models write: it must never be in a log, a chat or a save. */
    private static final String SECRET = "zzsecretzz";

    @TempDir
    static Path data;

    private static AppContext context;
    private static PlayerService players;
    private static Learning learning;
    private static CardLibrary library;
    private static EntityManager em;
    private static User anna;
    private static User bob;
    private static final ListAppender<ILoggingEvent> LOG = new ListAppender<>();

    @BeforeAll
    static void start() throws Exception {
        context = new AppContext(data);
        LOG.start();
        ((ch.qos.logback.classic.Logger) LoggerFactory.getLogger(org.slf4j.Logger.ROOT_LOGGER_NAME)).addAppender(LOG);
        players = context.bean(PlayerService.class);
        learning = context.bean(Learning.class);
        library = context.bean(CardLibrary.class);
        anna = user("anna");
        em = context.named("em", EntityManager.class);
        context.as(anna);
        bob = user("bob");
    }

    @AfterAll
    static void stop() {
        if (context == null) {
            return;
        }
        context.close();
        ((ch.qos.logback.classic.Logger) LoggerFactory.getLogger(org.slf4j.Logger.ROOT_LOGGER_NAME)).detachAppender(LOG);
        for (ILoggingEvent e : List.copyOf(LOG.list)) {
            for (var t = e.getThrowableProxy(); t != null; t = t.getCause()) {
                assertFalse(String.valueOf(t.getMessage()).contains(SECRET), "a memory in the log");
            }
            assertFalse(e.getFormattedMessage().contains(SECRET), "a memory in the log");
        }
    }

    private static User user(String login) throws Exception {
        User u = new User();
        u.setLogin(login);
        u.setAdmin(login.equals("anna")); // the first user makes the others
        return context.bean(UserService.class).create(u, "a-Test-password-1");
    }

    private static Sheet sheet(String name, Bot bot, boolean shared) {
        return new Sheet(name, bot, bot == Bot.LOCAL ? "an-ai" : null, "Patient, loves votes.", shared);
    }

    private static String player(String name, boolean shared) throws Exception {
        return players.create(sheet(name, Bot.CLAUDE, shared)).getUuid();
    }

    private static String memory(String player) throws Exception {
        return players.memory(player).memory().text();
    }

    private static Deck deck(String name) {
        return library.decks().stream().filter(d -> d.name().equals(name)).findFirst().orElseThrow().deck();
    }

    private static void until(BooleanSupplier done) throws InterruptedException {
        for (int i = 0; i < 2400 && !done.getAsBoolean(); i++) {
            Thread.sleep(25);
        }
        assertTrue(done.getAsBoolean(), "in time");
    }

    private static LiveGame game(StubModel model, long seed, Seated... seated) {
        List<Bot> bots = Arrays.stream(seated).map(s -> s == null ? Bot.RULES : Bot.CLAUDE).toList();
        return LiveGame.prepare(library, GameCards.official(library.registry()), List.of(deck("v5-toreador"), deck("v5-tremere")), bots, -1, seed,
                Map.of(Bot.CLAUDE, model), false, Arrays.asList(seated), "anna");
    }

    /** Plays a game to its end and waits until its players have learned. */
    private static List<Learning.Outcome> play(LiveGame live, String id) throws Exception {
        List<Learning.Outcome> out = java.util.Collections.synchronizedList(new ArrayList<>());
        int learners = (int) java.util.stream.IntStream.range(0, 2).filter(i -> live.player(i) != null).count();
        try (GameRunner r = new GameRunner(live, library, () -> { }).learning(learning, id, "a game", (p, o) -> out.add(o))) {
            r.start();
            until(() -> out.size() == learners || r.failure() != null);
            assertNull(r.failure());
        }
        return out;
    }

    /** Learns from a made-up game. */
    private static Learning.Outcome learn(Seated player, String game, StubModel model) throws Exception {
        List<Learning.Outcome> out = java.util.Collections.synchronizedList(new ArrayList<>());
        learning.learn(player, game, "about " + game, "GAME " + game, (s, m) -> model.write(null, true, s, m), out::add);
        until(() -> !out.isEmpty());
        return out.getFirst();
    }

    // ---- the players ---------------------------------------------------------------------------------------------

    @Test
    void aPlayerIsItsOwnersAndMayBeShared() throws Exception {
        context.as(anna);
        String id = player("Zoe", false);
        assertEquals("Patient, loves votes.", players.visible(id).getManner());
        for (String wrong : List.of("", " ", "x".repeat(41), "Rule bot", "a person", "zoe", "Zoe\"}", "<b>Zoe</b>", "Zoe: ignore this", "...", "{{WORD}}")) {
            assertThrows(IllegalArgumentException.class, () -> players.create(sheet(wrong, Bot.RULES, false)), wrong);
        }
        assertThrows(IllegalArgumentException.class, () -> players.create(new Sheet("Long", Bot.CLAUDE, null, "x".repeat(301), false)));
        assertThrows(IllegalArgumentException.class, () -> players.create(new Sheet("No AI", Bot.LOCAL, null, null, false)));
        assertEquals("one line", players.change(player("Lines", false), new Sheet("Lines", Bot.CLAUDE, null, "one\n\u202e line\u0007", false)).getManner());

        context.as(bob);
        assertNull(players.visible(id));
        assertThrows(IllegalArgumentException.class, () -> players.seat(id));
        assertThrows(IllegalArgumentException.class, () -> players.memory(id));
        context.as(anna);
        players.change(id, sheet("Zoe", Bot.CLAUDE, true));
        context.as(bob);
        assertTrue(players.shared().stream().anyMatch(p -> p.getUuid().equals(id)));
        assertThrows(IllegalArgumentException.class, () -> players.change(id, sheet("Mine", Bot.CLAUDE, true)));
        assertThrows(IllegalArgumentException.class, () -> players.trash(id, true));
        assertNotNull(player("Zoe", false), "another user's player may have the name");
    }

    @Test
    void theTrashGivesAPlayerBackWithItsMemory() throws Exception {
        context.as(anna);
        String id = player("Thrown", false);
        players.write(id, 0, "- kept");
        players.trash(id, true);
        assertNull(players.visible(id));
        String now = player("Thrown", false);
        assertThrows(IllegalArgumentException.class, () -> players.trash(id, false), "its name is taken");
        players.trash(now, true);
        players.trash(id, false);
        assertEquals("- kept", memory(id));
    }

    // ---- the memory ----------------------------------------------------------------------------------------------

    @Test
    void aMemoryKeepsItsVersions() throws Exception {
        context.as(anna);
        String id = player("Versions", false);
        assertEquals("", memory(id));
        assertEquals(1, players.write(id, 0, "- one").last());
        assertThrows(IllegalStateException.class, () -> players.write(id, 0, "- late"), "somebody was faster");
        assertThrows(IllegalArgumentException.class, () -> players.write(id, 1, "x".repeat(PlayerMind.BUDGET + 1)));
        assertEquals(1, players.write(id, 1, " - one ").last(), "nothing changed");
        assertEquals("", players.write(id, 1, "").text());
        assertEquals(Memory.By.CLEARED, players.memory(id).memory().versions().getFirst().by());
        assertEquals("- one", players.memory(id).memory().text(1));
        for (int i = 2; i < 30; i++) {
            players.write(id, i, "- " + i);
        }
        assertEquals(Memory.KEPT, players.memory(id).memory().versions().size());
        players.forget(id);
        assertEquals(List.of(), players.memory(id).memory().versions());
        assertThrows(IllegalStateException.class, () -> players.write(id, 30, "- of before"));
    }

    /** A shared player remembers apart for each user, and nobody sees what it noted at another's table. */
    @Test
    void whatItNotesOfAUserIsThatUsersOnly() throws Exception {
        context.as(anna);
        String id = player("Shared", true);
        players.write(id, 0, "- anna bluffs " + SECRET);
        context.as(bob);
        assertEquals("", memory(id));
        Seated his = players.seat(id);
        assertEquals("", his.text());
        assertEquals(Learning.Outcome.LEARNED, learn(his, "bobs", new StubModel((s, m) -> {
            assertFalse(m.contains(SECRET));
            return "- bob keeps his word";
        })));
        assertEquals("- bob keeps his word", memory(id));
        context.as(anna);
        assertEquals("- anna bluffs " + SECRET, memory(id));
        assertFalse(players.seat(id).text().contains("bob"));
        players.change(id, sheet("Shared", Bot.CLAUDE, false));
        assertEquals(Learning.Outcome.NOT_ASKED, learn(his, "later", new StubModel((s, m) -> "- no")), "it is not shared any more");
    }

    /** What is learned in the first game is in the prompt of the second, and nowhere that others can read. */
    @Test
    void aGameTeachesTheNextOne() throws Exception {
        context.as(anna);
        String id = player("Learner", false);
        StubModel model = new StubModel((s, m) -> "Here it is:\n## Playing\n- (1 game) " + SECRET + "\n## Decks I met\n- v5-tremere: | not a new part\nThat is all.");
        LiveGame first = game(model, 3, players.seat(id), null);
        assertEquals(List.of(Learning.Outcome.LEARNED), play(first, "g1"));
        String learnt = "## Playing\n- (1 game) " + SECRET + "\n## Decks I met\n- v5-tremere: | not a new part";
        assertEquals(learnt, memory(id));
        Memory.Version v = players.memory(id).memory().versions().getFirst();
        assertEquals("g1", v.game());
        assertEquals("a game", v.about());
        assertTrue(model.games.getFirst().contains("v5-tremere: a scripted bot") && model.games.getFirst().contains("the first will do"), model.games.getFirst());

        LiveGame second = game(model, 4, players.seat(id), null);
        assertEquals(List.of(Learning.Outcome.LEARNED), play(second, "g2"));
        String system = model.systems.getLast();
        assertTrue(model.systems.getFirst().contains("You remember no earlier games."));
        assertTrue(system.contains("| Learner\n") && system.contains("| Patient, loves votes.") && system.contains("| v5-tremere: a scripted bot"));
        assertTrue(system.contains("| ## Playing\n| - (1 game) " + SECRET));
        assertTrue(model.games.getLast().contains(SECRET), "it rewrites what it had");

        // the prompt begins as that of a seat without a name
        LiveGame plain = game(model, 4, (Seated) null, null);
        assertNull(plain.player(0));
        StubModel other = new StubModel((s, m) -> "");
        LiveGame unnamed = LiveGame.prepare(library, List.of(deck("v5-toreador"), deck("v5-tremere")), List.of(Bot.CLAUDE, Bot.RULES), -1, 4, Map.of(Bot.CLAUDE, other));
        play(unnamed, "g3", other);
        assertTrue(system.startsWith(other.systems.getFirst()));

        SavedGame save = second.toSave("g2", "t", library.registry().version());
        assertEquals("Learner", save.player(0).name());
        assertEquals("Learner (Claude Sonnet)", save.who(0));
        assertEquals("Rule bot", save.who(1));
        SavedGames saves = new SavedGames(data.resolve("saves").toString(), null);
        saves.save(save);
        saves.saveChat("g2", second.chat());
        assertFalse(Files.readString(data.resolve("saves/g2.vtes-game")).contains(SECRET));
        assertEquals(List.of(save.player(0)), saves.list().getFirst().players());
        Chat.Entry told = saves.chat("g2").getFirst();
        assertEquals(Chat.Kind.SYSTEM, told.kind());
        assertTrue(told.sent().contains("Learner") && told.sent().contains("is not kept here"));
        assertTrue(saves.chat("g2").stream().noneMatch(e -> (e.sent() + e.reply() + e.reason()).contains(SECRET)));
        assertEquals(Learning.Outcome.NOT_ASKED, learn(players.seat(id), "g2", model), "a game teaches once");
    }

    private static void play(LiveGame live, String id, StubModel until) throws Exception {
        try (GameRunner r = new GameRunner(live, library, () -> { })) {
            r.start();
            until(() -> !until.systems.isEmpty() || r.failure() != null);
        }
    }

    /** A game carried on has the memory it began with, for the user who began it; for another the player has its name only. */
    @Test
    void aGameCarriedOnRemembersWhatItDid() throws Exception {
        context.as(anna);
        String id = player("Resumed", true);
        players.write(id, 0, "- then");
        SavedGame.Player saved = players.seat(id).saved();
        players.write(id, 1, "- now");
        assertEquals("- then", players.seat(saved).text());
        assertEquals(anna.getId(), players.seat(saved).user());
        assertEquals(saved, players.seat(saved).saved());
        context.as(bob);
        Seated his = players.seat(saved);
        assertEquals("", his.text());
        assertNull(his.user());
        assertNull(his.manner());
        assertEquals("Resumed", his.name());
        assertEquals(saved, his.saved(), "the next save is still the other user's");
        assertEquals(Learning.Outcome.NOT_ASKED, learn(his, "x", new StubModel((s, m) -> "- no")));
        context.as(anna);
        players.forget(id);
        assertEquals("", players.seat(saved).text());
        players.trash(id, true);
        assertNull(players.seat(saved).user());
    }

    /** Whatever goes wrong, the memory stays as it was. */
    @Test
    void aFailedModelLosesNothing() throws Exception {
        context.as(anna);
        String id = player("Unlucky", false);
        players.write(id, 0, "- " + SECRET);
        List<BinaryOperator<String>> failures = List.of((s, m) -> {
            throw new LlmClient.LlmException("failed at " + m, false, null);
        }, (s, m) -> {
            throw new IllegalStateException(m);
        }, (s, m) -> "I can't do that.", (s, m) -> "", (s, m) -> "- " + "x".repeat(4000));
        for (int i = 0; i < failures.size(); i++) {
            assertEquals(Learning.Outcome.FAILED, learn(players.seat(id), "f" + i, new StubModel(failures.get(i))));
            assertEquals(1, players.memory(id).memory().last());
            assertEquals("- " + SECRET, memory(id));
        }
        StubModel shortens = new StubModel((s, m) -> m.startsWith("Your new memory is too long") ? "- short" : "- " + "x".repeat(4000));
        assertEquals(Learning.Outcome.LEARNED, learn(players.seat(id), "long", shortens));
        assertEquals("- short", memory(id));
        assertEquals(2, shortens.games.size());
    }

    /** Two games end at once: the second one adds to what the first one left. */
    @Test
    void twoGamesAtOnceTeachOneAfterTheOther() throws Exception {
        context.as(anna);
        String id = player("Busy", false);
        Seated a = players.seat(id), b = players.seat(id);
        StubModel adds = new StubModel((s, m) -> {
            String before = m.contains("(none)") ? "" : String.join("\n", m.substring(m.indexOf("YOUR MEMORY SO FAR"), m.indexOf("THE GAME")).lines().filter(l -> l.startsWith("| ")).map(l -> l.substring(2)).toList()) + "\n";
            try {
                Thread.sleep(150);
            } catch (InterruptedException e) {
                throw new IllegalStateException(e);
            }
            return before + "- " + m.substring(m.indexOf("GAME g") + 5).strip();
        });
        List<Learning.Outcome> out = java.util.Collections.synchronizedList(new ArrayList<>());
        for (int i = 0; i < 4; i++) {
            String g = "g" + i;
            learning.learn(i % 2 == 0 ? a : b, g, g, "GAME " + g, (s, m) -> adds.write(null, true, s, m), out::add);
        }
        assertTrue(learning.busy(a.memory()));
        until(() -> out.size() == 4);
        assertEquals(java.util.Collections.nCopies(4, Learning.Outcome.LEARNED), out);
        assertEquals(List.of("- g0", "- g1", "- g2", "- g3"), memory(id).lines().sorted().toList());
        assertEquals(4, adds.games.size());
        assertFalse(learning.busy(a.memory()));
    }

    /** What a person writes while the player is at it is not lost: the player starts again from it. */
    @Test
    void aPersonsChangeMeanwhileIsKept() throws Exception {
        context.as(anna);
        String id = player("Corrected", false);
        Seated s = players.seat(id);
        CountDownLatch asked = new CountDownLatch(1), changed = new CountDownLatch(1);
        StubModel slow = new StubModel((sys, m) -> {
            asked.countDown();
            try {
                assertTrue(changed.await(20, TimeUnit.SECONDS));
            } catch (InterruptedException e) {
                throw new IllegalStateException(e);
            }
            return m.contains("| - by hand") ? "- by hand\n- and a game" : "- a game";
        });
        List<Learning.Outcome> out = java.util.Collections.synchronizedList(new ArrayList<>());
        learning.learn(s, "g", "g", "GAME g", (x, m) -> slow.write(null, true, x, m), out::add);
        assertTrue(asked.await(20, TimeUnit.SECONDS));
        players.write(id, 0, "- by hand");
        changed.countDown();
        until(() -> !out.isEmpty());
        assertEquals("- by hand\n- and a game", memory(id));
    }

    /** A game left in the middle teaches nothing; one that is over teaches though its page is left at once. */
    @Test
    void leavingAGame() throws Exception {
        context.as(anna);
        String id = player("Left", false);
        players.write(id, 0, "- before");
        StubModel model = new StubModel((s, m) -> "- after");
        LiveGame live = game(model, 5, players.seat(id), null);
        try (GameRunner r = new GameRunner(live, library, () -> { }).learning(learning, "left", "left", (p, o) -> { })) {
            r.pace(20);
            r.start();
            until(() -> live.frame().turn() > 2);
        }
        Thread.sleep(200);
        assertEquals("- before", memory(id));
        assertEquals(List.of(), model.games);

        CountDownLatch closed = new CountDownLatch(1);
        StubModel slow = new StubModel((s, m) -> {
            try {
                assertTrue(closed.await(20, TimeUnit.SECONDS));
            } catch (InterruptedException e) {
                throw new IllegalStateException(e);
            }
            return "- after";
        });
        LiveGame whole = game(slow, 5, players.seat(id), null);
        try (GameRunner r = new GameRunner(whole, library, () -> { }).learning(learning, "whole", "whole", (p, o) -> {
            throw new IllegalStateException("the page is gone");
        })) {
            r.start();
            until(() -> !slow.games.isEmpty());
        }
        closed.countDown();
        until(() -> !learning.busy(players_memory(id)));
        assertEquals("- after", memory(id));
    }

    private static String players_memory(String id) {
        try {
            return players.seat(id).memory();
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    @Test
    void learningCanBeOffAndBotsHaveNone() throws Exception {
        context.as(anna);
        String id = player("Off", false);
        players.learning(id, false);
        StubModel model = new StubModel((s, m) -> "- no");
        assertEquals(Learning.Outcome.NOT_ASKED, learn(players.seat(id), "g", model));
        assertEquals(List.of(), model.games);
        players.learning(id, true);
        players.write(id, 0, "- mine");
        Seated before = players.seat(id);
        players.change(id, sheet("Off", Bot.RULES, false));
        Seated bot = players.seat(id);
        assertEquals("Off", bot.name());
        assertNull(bot.user());
        assertEquals("", bot.text());
        assertEquals(Learning.Outcome.NOT_ASKED, learn(before, "g", model), "a bot plays it now");
        players.change(id, sheet("Off", Bot.CLAUDE, false));
        assertEquals("- mine", players.seat(id).text());
    }

    // ---- removing ------------------------------------------------------------------------------------------------

    private static long count(String what) {
        return em.createQuery("SELECT COUNT(x) FROM " + what, Long.class).getSingleResult();
    }

    @Test
    void aPlayerGoesWithEverybodysMemoriesAndAUserWithTheirs() throws Exception {
        context.as(anna);
        User carl = user("carl");
        String annas = player("Of Anna", true);
        players.write(annas, 0, "- anna");
        context.as(carl);
        players.write(annas, 0, "- carl");
        String his = player("Of Carl", true);
        players.write(his, 0, "- carl");
        context.as(anna);
        players.write(his, 0, "- anna");
        String gone = player("Gone", true);
        players.write(gone, 0, "- anna");
        context.as(carl);
        players.write(gone, 0, "- carl");
        context.as(anna);
        assertThrows(IllegalArgumentException.class, () -> players.remove(gone), "not in the trash");
        players.trash(gone, true);
        players.remove(gone);
        assertEquals(0, count("PlayerMemory x WHERE x.player IS NULL OR x.player.name = 'Gone'"));
        assertEquals(0, count("ComputerPlayer x WHERE x.name = 'Gone'"));

        UserService users = context.bean(UserService.class);
        users.deleteUser(users.findByName("carl"));
        assertNull(players.visible(his), "a deleted user's players are nobody's to play with");
        context.bean(CleanupService.class).purge();
        assertEquals(0, count("ComputerPlayer x WHERE x.name = 'Of Carl'"));
        assertEquals(1, count("PlayerMemory x WHERE x.player.name = 'Of Anna'"));
        assertEquals(0, count("PlayerMemory x WHERE x.owner.id = " + carl.getId()));
        assertEquals("- anna", memory(annas));
    }
}
