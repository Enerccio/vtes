package com.github.enerccio.vtes.app.tournaments;

import com.github.enerccio.llm.commons.domain.security.model.User;
import com.github.enerccio.llm.commons.domain.security.service.UserService;
import com.github.enerccio.vtes.app.cards.CustomCards;
import com.github.enerccio.vtes.app.decks.AppContext;
import com.github.enerccio.vtes.app.play.ClaudeAccess;
import com.github.enerccio.vtes.app.play.GameRunner;
import com.github.enerccio.vtes.app.play.LiveGame;
import com.github.enerccio.vtes.app.play.Models;
import com.github.enerccio.vtes.app.play.Prompt;
import com.github.enerccio.vtes.app.players.PlayerService;
import com.github.enerccio.vtes.app.players.StubModel;
import com.github.enerccio.vtes.app.replay.Bot;
import com.github.enerccio.vtes.app.replay.CardLibrary;
import com.github.enerccio.vtes.app.replay.ReplayService;
import com.github.enerccio.vtes.app.replay.SavedGame;
import com.github.enerccio.vtes.app.replay.SavedGames;
import com.github.enerccio.vtes.app.tournaments.Tournaments.Entry;
import com.github.enerccio.vtes.app.tournaments.Tournaments.Request;
import com.github.enerccio.vtes.app.tournaments.Tournaments.Shown;
import com.github.enerccio.vtes.app.tournaments.Tournaments.Stage;
import com.github.enerccio.vtes.app.ui.tournaments.NewTournamentView;
import com.github.enerccio.vtes.app.ui.tournaments.TournamentView;
import com.github.enerccio.vtes.app.ui.tournaments.TournamentsView;
import com.github.enerccio.vtes.bots.event.Event;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.combobox.ComboBox;
import com.vaadin.flow.component.html.Anchor;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The users' tournaments in the app's own Spring context: played in the background by bots, with a person's games, stopped and carried on, over a restart, and who sees them. */
class TournamentsTest {

    private static final List<String> DECKS = List.of("bundled:v5-toreador", "bundled:v5-tremere", "bundled:v5-ventrue", "bundled:v5-malkavian", "bundled:v5-nosferatu");

    @TempDir
    Path data;

    private AppContext context;
    private Tournaments tournaments;
    private TournamentService service;
    private SavedGames saves;
    private User anna;
    private User bob;

    @BeforeEach
    void start() throws Exception {
        open();
        anna = user("anna");
        context.as(anna);
        bob = user("bob");
        context.as(anna);
    }

    private void open() {
        context = new AppContext(data);
        tournaments = context.bean(Tournaments.class);
        service = context.bean(TournamentService.class);
        saves = context.bean(SavedGames.class);
    }

    @AfterEach
    void stop() {
        context.close();
    }

    private User user(String login) throws Exception {
        User u = new User();
        u.setLogin(login);
        u.setAdmin(login.equals("anna")); // the first user makes the others
        return context.bean(UserService.class).create(u, "a-Test-password-1");
    }

    /** @param person whether the first player is the user */
    private static Request request(String name, int players, int rounds, int limit, boolean person, long seed) {
        List<Entry> all = new ArrayList<>();
        for (int i = 0; i < players; i++) {
            all.add(new Entry(DECKS.get(i % DECKS.size()), person && i == 0 ? null : Bot.RULES, null));
        }
        return new Request(name, all, rounds, limit, false, seed);
    }

    private Shown until(String uuid, Stage... stages) throws Exception {
        for (int i = 0; i < 2400; i++) {
            Shown s = tournaments.look(uuid);
            if (List.of(stages).contains(s.stage())) {
                return s;
            }
            Thread.sleep(25);
        }
        throw new AssertionError("still " + tournaments.look(uuid).stage());
    }

    @Test
    void botsPlayItToTheEnd() throws Exception {
        String id = tournaments.start(request("Ten", 10, 3, 12, false, 5)).getUuid();
        Shown s = until(id, Stage.FINISHED);
        assertEquals(StoredTournament.State.FINISHED, s.stored().getState());
        assertNotNull(s.stored().getEnded());
        assertEquals(7, s.event().results().size());
        assertEquals(1, s.event().standings().getFirst().rank());
        assertNull(s.yours());
        long size = 0;
        for (Event.Result r : s.event().results()) {
            String game = Tournaments.id(id, r.round(), r.table());
            SavedGame g = tournaments.game(game);
            assertEquals(5, g.decks().size());
            assertEquals(60, g.turns());
            assertNotNull(g.result());
            // the replay ends as the game did
            var replay = context.bean(ReplayService.class).replay(g, context.bean(CustomCards.class).of(g.cards()));
            assertEquals(g.answers(), replay.answers());
            assertTrue(replay.result().endsWith("turn " + r.turns()) || replay.result().contains("turn " + r.turns() + " (the limit)"), replay.result() + " / " + r);
            size += Files.size(saves.folder().resolve(game + ".vtes-game.gz"));
        }
        System.out.println("the games of the tournament: " + size + " bytes");
        assertEquals(List.of(), saves.list(), "they are not among the games of the play page");
        // the same tournament again
        String again = tournaments.start(request("Ten", 10, 3, 12, false, 5)).getUuid();
        assertEquals(s.event().standings(), until(again, Stage.FINISHED).event().standings());
        // from the database, as another page sees it
        assertEquals(s.event().standings(), service.own(id).event().standings());
        assertEquals(List.of(again, id), service.own().stream().map(StoredTournament::getUuid).toList());
        // what the pages say
        assertTrue(new TournamentsView().getElement().getTextRecursively().contains(" won"));
        TournamentView view = new TournamentView();
        view.show(id);
        String text = view.getElement().getTextRecursively();
        assertTrue(text.contains("Final") && text.contains("Round 3") && text.contains("Table 2") && !text.contains("*"), text);
        assertEquals(7, all(view).filter(c -> c instanceof Anchor a && a.getHref().startsWith("replay?game=" + id + "/r")).count());
        tournaments.remove(id);
        assertNull(tournaments.look(id));
        assertFalse(Files.exists(saves.folder().resolve(id)));
        assertThrows(IllegalArgumentException.class, () -> tournaments.game(Tournaments.id(id, 1, 1)));
    }

    private static Stream<Component> all(Component of) {
        return Stream.concat(Stream.of(of), of.getChildren().flatMap(TournamentsTest::all));
    }

    @Test
    void whatCantBePlayed() {
        assertThrows(IllegalArgumentException.class, () -> tournaments.start(request("", 5, 2, 3, false, 1)), "no name");
        assertThrows(IllegalArgumentException.class, () -> tournaments.start(request("Six", 6, 2, 3, false, 1)));
        assertThrows(IllegalArgumentException.class, () -> tournaments.start(request("Long", 5, 2, 31, false, 1)));
        for (Entry e : List.of(new Entry("bundled:None", Bot.RULES, null), new Entry(DECKS.getFirst(), Bot.CLAUDE, null), new Entry(DECKS.getFirst(), null, null))) {
            List<Entry> two = new ArrayList<>(request("x", 5, 2, 3, true, 1).players());
            two.set(3, e);
            assertThrows(IllegalArgumentException.class, () -> tournaments.start(new Request("x", two, 2, 3, false, 1)), e.toString());
        }
    }

    @Test
    void aNamedPlayerTakesPartOnce() throws Exception {
        String named = context.bean(PlayerService.class).create(new PlayerService.Sheet("Grim", Bot.RULES, null, null, false)).getUuid();
        List<Entry> all = new ArrayList<>(request("x", 5, 2, 3, false, 1).players());
        all.set(2, new Entry(DECKS.getFirst(), null, named));
        String id = tournaments.start(new Request("With Grim", all, 2, 3, true, 1)).getUuid();
        Shown s = until(id, Stage.FINISHED);
        assertEquals("Grim", s.sheet().name(2));
        assertEquals("Rule bot 2", s.sheet().name(1));
        SavedGame g = tournaments.game(Tournaments.id(id, 1, 1));
        assertTrue(g.draft());
        assertEquals("Grim", g.player(s.event().tables(1).getFirst().seats().indexOf(2)).name());
        all.set(3, all.get(2));
        assertThrows(IllegalArgumentException.class, () -> tournaments.start(new Request("Twice", all, 2, 3, false, 1)));
        context.as(bob);
        all.set(3, all.get(1));
        assertThrows(IllegalArgumentException.class, () -> tournaments.start(new Request("Not his", all, 2, 3, false, 1)));
    }

    /** Answers what the person is asked: passes when it can. */
    private static void play(LiveGame g, int questions) {
        for (int i = 0; i < questions && !g.over() && g.prompt() != null; i++) {
            Prompt p = g.prompt();
            g.answer(p.seq(), p.passId() != null ? p.passId() : p.choices().getFirst().id());
        }
    }

    @Test
    void aPersonPlaysTheirGames() throws Exception {
        String id = tournaments.start(request("Mine", 8, 2, 12, true, 3)).getUuid();
        Shown s = until(id, Stage.PERSON);
        assertEquals(1, s.event().results().size(), "the other table is over, the round waits");
        assertEquals(1, s.yours().round());
        // half a game, left and begun again where it was
        Tournaments.Seat seat = tournaments.seat(id);
        LiveGame g = seat.game().playOn();
        assertEquals(s.yours().seats().indexOf(0), g.human());
        assertEquals(48, g.turns());
        play(g, 12);
        seat.save();
        List<String> answers = g.frame().answers();
        seat.leave();
        assertEquals(Stage.PERSON, tournaments.look(id).stage());
        seat = tournaments.seat(id);
        assertEquals(answers, seat.game().frame().answers());
        assertFalse(seat.again());
        // on to the person's end; the rest is left to the bots
        g = seat.game().playOn();
        for (int i = 0; i < 5000 && !g.over() && !g.out(); i++) {
            play(g, 1);
        }
        assertTrue(g.over(), "played on past the person's end, to the end of the game");
        seat.save();
        seat.leave();
        Shown next = until(id, Stage.PERSON);
        assertEquals(2, next.yours().round());
        assertEquals(3, next.event().results().size());
        SavedGame first = tournaments.game(Tournaments.id(id, 1, s.yours().table()));
        assertNotNull(first.result());
        context.bean(ReplayService.class).replay(first, context.bean(CustomCards.class).of(first.cards()));
    }

    /** The person is ousted and leaves the page: the bots finish the game, and the round ends. */
    @Test
    void aGameTheyLeaveWhenTheyAreOut() throws Exception {
        for (long seed = 1; seed < 30; seed++) {
            String id = tournaments.start(request("Left", 5, 2, 12, true, seed)).getUuid();
            Tournaments.Seat seat = tournaments.seat(id);
            LiveGame mine = seat.game();
            CountDownLatch left = new CountDownLatch(1);
            GameRunner[] page = new GameRunner[1];
            page[0] = new GameRunner(mine, context.bean(CardLibrary.class), () -> { // on the game's thread, as the page is told
                Prompt p = mine.frame().prompt();
                if (mine.out() || mine.over()) {
                    page[0].close();
                    left.countDown();
                } else if (p != null) {
                    page[0].answer(p.seq(), p.passId() != null ? p.passId() : p.choices().getFirst().id());
                }
            });
            page[0].start();
            assertTrue(left.await(60, TimeUnit.SECONDS));
            if (mine.over()) {
                tournaments.remove(id);
                continue;
            }
            seat.save();
            assertEquals(1, service.own(id).progress().out());
            assertEquals(0, service.own(id).progress().results().size());
            Tournaments.Seat second = tournaments.seat(id); // another page with the game
            seat.leave();
            assertEquals(1, tournaments.look(id).event().round(), "one page is still open");
            second.leave();
            for (int i = 0; i < 1000 && tournaments.look(id).event().round() == 1; i++) {
                Thread.sleep(10);
            }
            Shown s = until(id, Stage.PERSON);
            assertEquals(2, s.yours().round());
            assertEquals(1, s.event().results().size(), "the next game is the person's again");
            SavedGame game = tournaments.game(Tournaments.id(id, 1, 1));
            assertNotNull(game.result());
            assertTrue(game.answers().size() > mine.frame().answers().size());
            assertEquals(mine.frame().answers(), game.answers().subList(0, mine.frame().answers().size()));
            return;
        }
        throw new AssertionError("never out");
    }

    /** The person comes into the final: they choose their place, then play it. */
    @Test
    void aPersonInTheFinal() throws Exception {
        for (long seed = 1; seed < 30; seed++) {
            String id = tournaments.start(request("Final", 8, 2, 3, true, seed)).getUuid();
            Shown s = null;
            for (int round = 1; round <= 2; round++) {
                s = until(id, Stage.PERSON);
                Tournaments.Seat seat = tournaments.seat(id);
                play(seat.game().playOn(), 100_000);
                assertTrue(seat.game().over());
                seat.save();
                seat.leave();
            }
            s = until(id, Stage.PERSON, Stage.FINISHED);
            if (s.event().places().isEmpty()) {
                tournaments.remove(id);
                continue;
            }
            assertThrows(IllegalArgumentException.class, () -> tournaments.seat(id), "a place first");
            TournamentView view = new TournamentView();
            view.show(id);
            assertTrue(view.getElement().getTextRecursively().contains("Where do you sit down?"));
            int predator = s.event().places().getFirst();
            tournaments.choose(id, predator);
            s = tournaments.look(id);
            assertEquals(3, s.yours().round());
            assertEquals(predator, s.progress().after());
            Tournaments.Seat seat = tournaments.seat(id);
            play(seat.game().playOn(), 100_000);
            seat.save();
            seat.leave();
            assertEquals(Stage.FINISHED, tournaments.look(id).stage());
            assertEquals(5, service.own(id).event().standings().stream().filter(x -> x.last() != null).count());
            return;
        }
        throw new AssertionError("never in the final");
    }

    private void claude(Models is) throws Exception {
        Field f = Tournaments.class.getDeclaredField("claude");
        f.setAccessible(true);
        f.set(tournaments, new ClaudeAccess() {
            @Override
            public Models models() {
                return is;
            }
        });
    }

    /** A player of a model: stopped in the middle of its game it goes on there, it learns, and after a restart it asks before it uses anybody's allowance. */
    @Test
    void aModelTakesPart() throws Exception {
        PlayerService players = context.bean(PlayerService.class);
        String vera = players.create(new PlayerService.Sheet("Vera", Bot.CLAUDE, null, null, false)).getUuid();
        StubModel model = new StubModel((s, m) -> "## Playing\n- (1 game) Keep some pool.");
        claude(model);
        CountDownLatch asked = new CountDownLatch(30);
        Semaphore go = new Semaphore(30);
        model.before = () -> {
            asked.countDown();
            go.acquireUninterruptibly();
        };
        List<Entry> all = new ArrayList<>(request("x", 5, 2, 3, false, 4).players());
        all.set(1, new Entry(DECKS.get(1), null, vera));
        Request r = new Request("With Vera", all, 2, 3, false, 4);
        String id = tournaments.start(r).getUuid();
        assertTrue(asked.await(60, TimeUnit.SECONDS));
        tournaments.stop(id);
        go.release(100_000);
        SavedGame half = null;
        for (int i = 0; i < 400 && half == null; i++) {
            Thread.sleep(25);
            half = saves.ofTournament(Tournaments.id(id, 1, 1));
        }
        assertNotNull(half, "a model's game is kept when it is given up");
        assertNull(half.result());
        assertEquals(StoredTournament.State.STOPPED, service.own(id).getState());
        tournaments.carryOn(id);
        Shown s = until(id, Stage.FINISHED);
        SavedGame whole = tournaments.game(Tournaments.id(id, 1, 1));
        assertEquals(half.answers(), whole.answers().subList(0, half.answers().size()));
        assertEquals("Vera", s.sheet().name(1));
        assertFalse(saves.chat(whole.id()).isEmpty());
        for (int i = 0; i < 400 && players.memory(vera).memory().last() < 2; i++) {
            Thread.sleep(25);
        }
        assertTrue(players.memory(vera).memory().text().contains("Keep some pool"));
        assertEquals(2, model.games.size(), "it learned from both games");

        // what it costs is said before
        NewTournamentView view = new NewTournamentView();
        assertFalse(view.getElement().getTextRecursively().isEmpty());
        @SuppressWarnings("unchecked")
        List<ComboBox<Object>> boxes = all(view).filter(c -> c instanceof ComboBox<?>).map(c -> (ComboBox<Object>) c).toList();
        ComboBox<Object> who = boxes.get(1);
        who.setValue(who.getListDataView().getItems().filter(x -> x.toString().contains("Vera")).findFirst().orElseThrow());
        String text = view.getElement().getTextRecursively();
        assertTrue(text.contains("Vera is played by a language model, in 3 games and perhaps the final: 3 to 4 seats in all."), text);

        CountDownLatch begun = new CountDownLatch(1);
        List<Entry> many = new ArrayList<>(request("x", 20, 8, 3, false, 4).players());
        many.set(7, new Entry(DECKS.get(1), null, vera));
        model.before = () -> {
            begun.countDown();
            try {
                Thread.sleep(20);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        };
        String slow = tournaments.start(new Request("Over a restart", many, 8, 3, false, 4)).getUuid();
        assertTrue(begun.await(60, TimeUnit.SECONDS));
        context.close();
        open();
        context.as(anna);
        s = tournaments.look(slow);
        assertEquals(Stage.STOPPED, s.stage());
        assertTrue(s.progress().problem().contains("started again"));
        context.as(bob);
        assertEquals(List.of(), service.own());
    }

    @Test
    void stoppedAndCarriedOnAndOneAtATime() throws Exception {
        String one = tournaments.start(request("One", 15, 3, 12, false, 8)).getUuid();
        String two = tournaments.start(request("Two", 5, 2, 12, false, 8)).getUuid();
        assertEquals(Stage.WAITING, tournaments.look(two).stage());
        tournaments.stop(one);
        assertEquals(StoredTournament.State.STOPPED, service.own(one).getState());
        until(two, Stage.FINISHED);
        Shown s = tournaments.look(one);
        assertEquals(Stage.STOPPED, s.stage());
        assertFalse(s.event().over());
        tournaments.carryOn(one);
        s = until(one, Stage.FINISHED);
        // as if nothing had been
        String again = tournaments.start(request("One", 15, 3, 12, false, 8)).getUuid();
        assertEquals(until(again, Stage.FINISHED).event().standings(), s.event().standings());
        // one that waits is stopped, and goes on once it is carried on
        one = tournaments.start(request("One", 15, 3, 12, false, 8)).getUuid();
        two = tournaments.start(request("Two", 5, 2, 12, false, 8)).getUuid();
        tournaments.stop(two);
        assertEquals(Stage.STOPPED, tournaments.look(two).stage());
        tournaments.carryOn(two);
        until(one, Stage.FINISHED);
        until(two, Stage.FINISHED);
    }

    @Test
    void aRestartLosesNothing() throws Exception {
        String id = tournaments.start(request("Over a restart", 20, 3, 12, false, 21)).getUuid();
        String waits = tournaments.start(request("Waits for me", 5, 2, 12, true, 21)).getUuid();
        for (int i = 0; i < 2000 && service.own(id).progress().results().size() < 3; i++) {
            Thread.sleep(5);
        }
        context.close();
        Files.createDirectories(data.resolve("games/00000000-0000-0000-0000-000000000000"));
        open();
        context.as(anna);
        assertFalse(Files.exists(data.resolve("games/00000000-0000-0000-0000-000000000000")), "games of no tournament");
        Shown s = until(id, Stage.FINISHED);
        assertEquals(13, s.event().results().size());
        assertEquals(Stage.PERSON, tournaments.look(waits).stage());
        assertNotNull(tournaments.seat(waits).game());
        String again = tournaments.start(request("Without one", 20, 3, 12, false, 21)).getUuid();
        assertEquals(until(again, Stage.FINISHED).event().standings(), s.event().standings());
    }

    @Test
    void whoSeesWhat() throws Exception {
        String id = tournaments.start(request("Hers", 5, 2, 3, true, 2)).getUuid();
        until(id, Stage.PERSON);
        String over = tournaments.start(request("Bots", 5, 2, 3, false, 2)).getUuid();
        until(over, Stage.FINISHED);
        context.as(bob);
        assertNull(tournaments.look(id));
        assertEquals(List.of(), service.own());
        assertEquals(List.of(), service.shared());
        String game = Tournaments.id(over, 1, 1);
        assertThrows(IllegalArgumentException.class, () -> tournaments.game(game));
        nothingOfHers(id);
        context.as(anna);
        service.share(id, true);
        service.share(over, true);
        context.as(bob);
        assertEquals(List.of(over, id), service.shared().stream().map(StoredTournament::getUuid).toList());
        Shown s = tournaments.look(id);
        assertFalse(s.mine());
        assertNull(s.yours(), "her game is hers");
        assertNotNull(tournaments.game(game));
        nothingOfHers(id);
        TournamentView view = new TournamentView();
        view.show(over);
        assertTrue(view.getElement().getTextRecursively().contains("by anna"));
        context.as(anna);
        assertEquals(Stage.PERSON, tournaments.look(id).stage());
        for (String bad : List.of("../" + over + "/r1-t1", over + "/../../vtes.sqlite", over, "/r1-t1")) {
            assertThrows(IllegalArgumentException.class, () -> tournaments.game(bad), bad);
        }
    }

    private void nothingOfHers(String id) {
        assertThrows(IllegalArgumentException.class, () -> tournaments.stop(id));
        assertThrows(IllegalArgumentException.class, () -> tournaments.carryOn(id));
        assertThrows(IllegalArgumentException.class, () -> tournaments.remove(id));
        assertThrows(IllegalArgumentException.class, () -> tournaments.seat(id));
        assertThrows(IllegalArgumentException.class, () -> tournaments.choose(id, 1));
        assertThrows(IllegalArgumentException.class, () -> service.share(id, true));
    }

    @Test
    void theGamesOfOldTournamentsMakeRoom() throws Exception {
        List<String> ids = new ArrayList<>();
        for (int i = 0; i <= Tournaments.KEPT; i++) {
            ids.add(tournaments.start(request("Number " + i, 5, 2, 3, false, i)).getUuid());
            until(ids.getLast(), Stage.FINISHED);
        }
        for (int i = 0; i < 200 && !service.own(ids.getFirst()).progress().cleared(); i++) {
            Thread.sleep(25);
        }
        StoredTournament first = service.own(ids.getFirst());
        assertTrue(first.progress().cleared());
        assertEquals(2, first.progress().results().size());
        assertFalse(Files.exists(saves.folder().resolve(first.getUuid())));
        assertFalse(service.own(ids.get(1)).progress().cleared());
        TournamentView view = new TournamentView();
        view.show(ids.getFirst());
        assertTrue(view.getElement().getTextRecursively().contains("The game is not kept any more."));
    }
}
