package com.github.enerccio.vtes.app.tournaments;

import com.github.enerccio.llm.commons.domain.security.model.User;
import com.github.enerccio.llm.commons.domain.security.service.UserService;
import com.github.enerccio.vtes.app.cards.CustomCards;
import com.github.enerccio.vtes.app.decks.AppContext;
import com.github.enerccio.vtes.app.decks.DeckShelf;
import com.github.enerccio.vtes.app.play.Prompt;
import com.github.enerccio.vtes.app.play.SharedGame.Times;
import com.github.enerccio.vtes.app.play.TestStage;
import com.github.enerccio.vtes.app.players.PlayerService;
import com.github.enerccio.vtes.app.replay.Bot;
import com.github.enerccio.vtes.app.replay.CardLibrary;
import com.github.enerccio.vtes.app.replay.ReplayService;
import com.github.enerccio.vtes.app.replay.SavedGame;
import com.github.enerccio.vtes.app.replay.SavedGames;
import com.github.enerccio.vtes.app.tables.StoredTable;
import com.github.enerccio.vtes.app.tables.TableSheet.Hand;
import com.github.enerccio.vtes.app.tables.Tables;
import com.github.enerccio.vtes.app.tables.TestTables;
import com.github.enerccio.vtes.app.tournaments.Signups.Gathering;
import com.github.enerccio.vtes.app.tournaments.Signups.Person;
import com.github.enerccio.vtes.app.tournaments.Tournaments.Entry;
import com.github.enerccio.vtes.app.tournaments.Tournaments.Shown;
import com.github.enerccio.vtes.app.tournaments.Tournaments.Stage;
import com.github.enerccio.vtes.app.ui.tournaments.JoinTournamentView;
import com.github.enerccio.vtes.app.ui.tournaments.NewTournamentView;
import com.github.enerccio.vtes.app.ui.tournaments.TournamentView;
import com.github.enerccio.vtes.app.ui.tournaments.TournamentsView;
import com.github.enerccio.vtes.bots.event.Event;
import com.github.enerccio.vtes.bots.event.Scores;
import com.github.enerccio.vtes.engine.Game;
import com.github.enerccio.vtes.engine.Question;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.shared.Registration;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Predicate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Tournaments of several users in the app's own Spring context: how they come together, their games at tables, who leaves or is not there, the final, a restart, and what each is told. */
class SharedTournamentsTest {

    private static final Times TIMES = new Times(3000, 30_000, 60_000);
    private static final List<String> DECKS = List.of("bundled:v5-toreador", "bundled:v5-tremere", "bundled:v5-ventrue", "bundled:v5-malkavian", "bundled:v5-nosferatu");

    @TempDir
    Path data;

    private AppContext context;
    private Tournaments tournaments;
    private Signups signups;
    private TournamentService service;
    private Tables tables;
    private SavedGames saves;
    private User anna;
    private User bob;
    private User cyril;
    private User eve;
    private final List<TestStage> stages = new CopyOnWriteArrayList<>();
    /** The pages of the tables that are open, by table and user. */
    private final Map<String, Registration> pages = new HashMap<>();
    private final Random rnd = new Random(4);
    /** Held here: the current page is known only weakly. */
    private UI ui;

    @BeforeEach
    void start() throws Exception {
        open();
        anna = user("anna");
        context.as(anna);
        bob = user("bob");
        cyril = user("cyril");
        eve = user("eve");
        context.as(anna);
        ui = new UI();
        UI.setCurrent(ui);
    }

    private void open() {
        context = new AppContext(data);
        tournaments = context.bean(Tournaments.class);
        signups = context.bean(Signups.class);
        service = context.bean(TournamentService.class);
        tables = context.bean(Tables.class);
        saves = context.bean(SavedGames.class);
        stages.clear();
        TestTables.stages(tables, () -> {
            TestStage s = new TestStage();
            stages.add(s);
            return s;
        });
    }

    @AfterEach
    void stop() {
        UI.setCurrent(null);
        context.close();
    }

    private void restart() {
        context.close();
        pages.clear();
        open();
    }

    private User user(String login) throws Exception {
        User u = new User();
        u.setLogin(login);
        u.setAdmin(login.equals("anna") || login.equals("dora")); // the first user makes the others
        return context.bean(UserService.class).create(u, "a-Test-password-1");
    }

    private static void refused(Executable... all) {
        for (Executable e : all) {
            assertThrows(IllegalArgumentException.class, e);
        }
    }

    private static String text(Component of) {
        return of.getElement().getTextRecursively();
    }

    private static Signups.Request request(int places, int bots, int rounds, int limit) {
        List<Entry> others = new ArrayList<>();
        for (int i = 0; i < bots; i++) {
            others.add(new Entry(DECKS.get(i % 5), Bot.RULES, null));
        }
        return new Signups.Request("Friday", DECKS.getFirst(), places, others, rounds, limit, false, TIMES);
    }

    /** A tournament with that seed, begun by anna: she is the first player, the others the next ones, then come rule bots. */
    private String begun(int players, int rounds, int limit, long seed, User... others) throws Exception {
        DeckShelf shelf = context.bean(DeckShelf.class);
        List<Sheet.Player> all = new ArrayList<>();
        List<User> people = new ArrayList<>(List.of(anna));
        people.addAll(List.of(others));
        for (int i = 0; i < players; i++) {
            Hand h = Hand.of(shelf, shelf.options(), DECKS.get(i % 5));
            all.add(i < people.size() ? new Sheet.Player(people.get(i).getLogin(), h.deck(), h.origin(), null, null, null, people.get(i).getId())
                    : new Sheet.Player(null, h.deck(), h.origin(), null, Bot.RULES, null));
        }
        context.as(anna);
        return tournaments.start("Friday", new Sheet(new Event.Plan(players, rounds, limit, seed), false, all, Map.of(), 0, null, TIMES)).getUuid();
    }

    /** A seed that seats these two at one table in the first round and apart in the second, or the other way round. */
    private static long seed(int players, int rounds, Predicate<List<List<Integer>>> first) {
        for (long s = 1; s < 1000; s++) {
            Event e = new Event(new Event.Plan(players, rounds, 3, s), -1);
            if (first.test(e.tables(1).stream().map(Event.Table::seats).toList())) {
                return s;
            }
        }
        throw new AssertionError("no such seed");
    }

    private static boolean together(List<List<Integer>> tables) {
        return tables.stream().anyMatch(t -> t.contains(0) && t.contains(1));
    }

    private Shown look(User u, String id) throws Exception {
        context.as(u);
        return tournaments.look(id);
    }

    /** One of them chooses a place or answers at their table, whose page they have open; or the time of all tables goes on. */
    private void step(String id, User... who) throws Exception {
        for (User u : who) {
            Shown s = look(u, id);
            if (s.event().chooser() >= 0 && s.event().chooser() == s.you()) {
                List<Integer> places = s.event().places();
                tournaments.choose(id, places.get(rnd.nextInt(places.size())));
                return;
            }
            if (s.table() == null) {
                continue;
            }
            String page = s.table() + u.getLogin();
            if (!pages.containsKey(page)) {
                pages.put(page, tables.follow(s.table(), () -> { }));
            }
            Tables.At a = tables.look(s.table());
            Prompt p = a == null || a.view() == null ? null : a.view().frame().prompt();
            if (p != null) {
                tables.answer(s.table(), p.seq(), p.passId() != null && (p.choices().isEmpty() || rnd.nextInt(3) == 0) ? p.passId() : p.choices().get(rnd.nextInt(p.choices().size())).id());
                return;
            }
        }
        boolean moved = false;
        for (TestStage s : stages) {
            moved |= s.next();
        }
        if (!moved) {
            Thread.sleep(2); // the bots play, or a result is on its way
        }
    }

    private Shown until(String id, Predicate<Shown> so, User... who) throws Exception {
        long end = System.nanoTime() + 240_000_000_000L;
        while (System.nanoTime() < end) {
            Shown s = look(who[0], id);
            if (so.test(s)) {
                return s;
            }
            step(id, who);
        }
        throw new AssertionError("it does not end: " + look(who[0], id));
    }

    private static boolean finished(Shown s) {
        return s.stage() == Stage.FINISHED;
    }

    /** The results are those of the games as they were saved, played again by the engine alone. */
    private void scored(String id) throws Exception {
        Shown s = tournaments.look(id);
        assertEquals(s.sheet().plan().games(), s.event().results().size());
        CardLibrary library = context.bean(CardLibrary.class);
        for (Event.Result r : s.event().results()) {
            SavedGame g = tournaments.game(Tournaments.id(id, r.round(), r.table()));
            assertNotNull(g.result());
            Game again = Game.start(g.registry(library.registry()), g.decks(), g.seed());
            again.bargains(g.bargains()).pleas(g.pleas()).recursions(g.recursions());
            again.turnLimit(g.turns());
            for (String a : g.answers()) {
                Question q = again.next();
                assertNotNull(q);
                again.answer(a);
            }
            assertNull(again.next(), "it was played to its end");
            assertEquals(Scores.points(again), r.vps());
            assertEquals(again.turnNumber(), r.turns());
            assertEquals(s.event().tables(r.round()).get(r.table() - 1).seats().size(), g.decks().size());
            context.bean(ReplayService.class).replay(g, context.bean(CustomCards.class).of(g.cards()));
        }
    }

    // ---- before it begins -------------------------------------------------------------------------------------------

    @Test
    void peopleComeTogether() throws Exception {
        refused(() -> signups.open(request(1, 4, 2, 3)), () -> signups.open(request(3, 4, 2, 3)), () -> signups.open(request(3, 2, 1, 3)), () -> signups.open(request(3, 2, 2, 99)),
                () -> signups.open(new Signups.Request("x", null, 4, List.of(new Entry(DECKS.getFirst(), Bot.CLAUDE, null)), 2, 3, false, TIMES)),
                () -> signups.open(new Signups.Request("x", null, 5, List.of(), 2, 3, false, new Times(3000, 0, 0))), () -> signups.open(new Signups.Request(" ", null, 5, List.of(), 2, 3, false, TIMES)));
        String id = signups.open(request(8, 1, 2, 3));
        Gathering g = signups.gathering(id);
        String token = g.token();
        assertTrue(g.yours() && g.sits() && g.free());
        assertEquals(List.of(5, 8, 9), g.sizes());
        assertEquals("v5-toreador", g.deck());
        assertNull(tournaments.look(id), "there is nothing to be seen of it yet");
        refused(() -> signups.begin(id, 5), () -> signups.leave(id), () -> signups.takeOff(id, anna.getId()), () -> tournaments.leave(id), () -> service.share(id, true), () -> tournaments.seat(id));

        context.as(eve);
        assertNull(signups.gathering(id), "the uuid alone opens nothing");
        assertNull(tournaments.look(id));
        assertEquals(List.of(), signups.own());
        refused(() -> signups.begin(id, 5), () -> signups.join("A".repeat(32)), () -> signups.choose(id, DECKS.get(1)), () -> signups.link(id, true), () -> signups.leave(id), () -> tournaments.remove(id), () -> tournaments.forget(id));

        context.as(bob);
        Gathering his = signups.invited(token);
        assertFalse(his.sits() || his.yours());
        assertNull(his.token());
        assertNull(his.deck());
        assertFalse(his.others().toString().contains("toreador"), "the host's bots have decks he isn't told");
        JoinTournamentView join = new JoinTournamentView();
        join.show(token);
        assertTrue(text(join).contains("Take part") && !text(join).contains("Begin the tournament") && !text(join).contains("toreador"), text(join));
        assertEquals(id, signups.join(token));
        assertEquals(id, signups.join(token));
        assertEquals(2, signups.gathering(id).people().size());
        signups.choose(id, DECKS.get(2));
        assertEquals("v5-ventrue", signups.gathering(id).deck());
        TournamentView view = new TournamentView();
        view.show(id);
        assertTrue(text(view).contains("bob (you)") && text(view).contains("Leave") && !text(view).contains("Take off"), text(view));
        assertTrue(text(new TournamentsView()).contains("made by anna"));
        refused(() -> signups.begin(id, 5), () -> signups.takeOff(id, anna.getId()), () -> signups.link(id, false), () -> tournaments.remove(id));
        context.as(cyril);
        signups.join(token);

        context.as(anna);
        g = signups.gathering(id);
        assertEquals(List.of(true, true, false), g.people().stream().map(Person::chosen).toList());
        view = new TournamentView();
        view.show(id);
        assertTrue(text(view).contains("has chosen a deck") && !text(view).contains("ventrue"), text(view));
        refused(() -> signups.begin(id, 8)); // cyril has no deck
        signups.takeOff(id, cyril.getId());
        context.as(cyril);
        assertNull(signups.gathering(id));
        refused(() -> signups.join(token));
        context.as(anna);
        signups.link(id, false);
        context.as(cyril);
        assertNull(signups.invited(token));
        refused(() -> signups.join(token));
        context.as(anna);
        signups.link(id, true);
        String fresh = signups.gathering(id).token();
        assertNotEquals(token, fresh);
        restart();
        context.as(cyril);
        signups.join(fresh);
        signups.choose(id, DECKS.get(3));

        // the host is deleted: the next one is it
        context.as(anna);
        context.bean(UserService.class).delete(context.bean(UserService.class).find(anna.getId()), false);
        context.as(bob);
        g = signups.gathering(id);
        assertTrue(g.yours());
        assertEquals(List.of("bob", "cyril"), g.people().stream().map(Person::name).toList());
        refused(() -> signups.begin(id, 6), () -> signups.begin(id, 10), () -> signups.begin(id, 4));
        signups.begin(id, 5); // two people, the bot of the host, and two more
        assertNull(signups.gathering(id));
        assertNull(signups.invited(fresh));
        refused(() -> signups.begin(id, 5), () -> signups.choose(id, DECKS.get(1)));
        Shown s = tournaments.look(id);
        assertEquals(5, s.sheet().players().size());
        assertEquals(1, s.event().tables(1).size());
        assertNotNull(s.table());
        assertEquals(tables.own().getFirst().stored().getUuid(), s.table());
        context.as(eve);
        assertNull(tournaments.look(id));
        refused(() -> signups.join(fresh));
        assertFalse(text(new NewTournamentView()).isEmpty());
    }

    // ---- the games ----------------------------------------------------------------------------------------------------

    /** Three people among eight, together and apart, to the end; what each is told on the way, and the final with some of them. */
    @Test
    void aWholeTournament() throws Exception {
        for (long seed = seed(8, 2, SharedTournamentsTest::together); ; seed++) {
            String id = begun(8, 2, 3, seed, bob, cyril);
            Shown s = look(anna, id);
            assertEquals(Stage.PERSON, s.stage());
            assertNotNull(s.table());
            // what a stranger, and what the others are told
            context.as(eve);
            assertNull(tournaments.look(id));
            String table = s.table();
            assertNull(tables.look(table));
            refused(() -> tournaments.leave(id), () -> tournaments.stop(id), () -> tournaments.remove(id), () -> tournaments.game(Tournaments.id(id, 1, 1)), () -> tournaments.choose(id, 1), () -> service.share(id, true),
                    () -> tournaments.forget(id));
            context.as(bob);
            refused(() -> tournaments.stop(id), () -> tournaments.carryOn(id), () -> tournaments.remove(id), () -> service.share(id, true), () -> tournaments.seat(id), () -> tournaments.choose(id, 1),
                    () -> tournaments.game(Tournaments.id(id, 1, look(bob, id).yours().table())), () -> tournaments.forget(id));
            s = look(bob, id);
            assertFalse(s.mine());
            assertEquals(1, s.you());
            assertEquals("v5-tremere", s.sheet().players().get(1).deck().name());
            for (int other : List.of(0, 2)) {
                assertTrue(s.sheet().players().get(other).deck().crypt().isEmpty(), "which deck is not told");
                assertNull(s.sheet().players().get(other).origin());
            }
            TournamentView view = new TournamentView();
            view.show(id);
            assertTrue(text(view).contains("Go to your table in round 1") && text(view).contains("tremere") && !text(view).contains("v5-toreador with"), text(view));
            until(id, x -> x.event().round() > 1 || finished(x), anna, bob, cyril);
            s = until(id, SharedTournamentsTest::finished, anna, bob, cyril);
            assertEquals(StoredTournament.State.FINISHED, s.stored().getState());
            scored(id);
            Set<Integer> last = Set.copyOf(s.event().tables(3).getFirst().seats());
            for (User u : List.of(bob, cyril)) {
                s = look(u, id);
                assertEquals("v5-toreador", s.sheet().players().getFirst().deck().name(), "now all are told");
                scored(id);
                assertEquals(List.of(), tables.own(), "the tournament has the games now");
            }
            // as if it was read anew
            assertEquals(s.event().standings(), service.any(id).event().standings());
            view = new TournamentView();
            view.show(id);
            assertTrue(text(view).contains("Final") && text(view).contains("Remove from my list"), text(view));
            tournaments.forget(id);
            assertNull(tournaments.look(id));
            context.as(eve);
            refused(() -> tournaments.game(Tournaments.id(id, 1, 1)));
            context.as(anna);
            service.share(id, true);
            context.as(eve);
            assertNotNull(tournaments.game(Tournaments.id(id, 1, 1)));
            refused(() -> tournaments.leave(id));
            context.as(anna);
            tournaments.remove(id);
            assertNull(tables.state(table));
            assertFalse(Files.exists(saves.folder().resolve(id)));
            assertFalse(Files.exists(saves.folder().resolve(table)));
            if (last.contains(0) || last.contains(1) || last.contains(2)) {
                return;
            }
        }
    }

    /** The final: people choose their places in their order, one of them not in time. */
    @Test
    void placesInTheFinal() throws Exception {
        tournaments.placing = 400;
        for (long seed = 1; ; seed++) {
            String id = begun(8, 2, 3, seed, bob, cyril);
            Shown s = until(id, x -> x.event().last(x.event().round()), anna, bob, cyril);
            List<Integer> in = s.event().finalists().stream().filter(p -> p < 3).toList();
            if (in.size() < 2 || in.contains(s.event().finalists().getLast())) { // the fifth sits down first and chooses nothing
                context.as(anna);
                tournaments.remove(id);
                continue;
            }
            List<User> people = List.of(anna, bob, cyril);
            int first = in.getLast(), second = in.get(in.size() - 2);
            assertEquals(first, s.event().chooser());
            for (int i = 0; i < 100 && s.left() < 0; i++) {
                Thread.sleep(2);
                s = tournaments.look(id);
            }
            assertTrue(s.left() <= 400);
            assertTrue(tournaments.look(id).event().open().isEmpty());
            context.as(people.get(second));
            refused(() -> tournaments.choose(id, look(people.get(second), id).event().places().getFirst())); // not yet
            TournamentView view = new TournamentView();
            view.show(id);
            assertTrue(text(view).contains(s.sheet().name(first) + " chooses a place in the final."), text(view));
            for (int i = 0; i < 300 && look(people.get(second), id).event().chooser() == first; i++) {
                Thread.sleep(10);
            }
            s = look(people.get(second), id);
            assertEquals(second, s.event().chooser(), "the first one's place was drawn");
            assertTrue(s.progress().drawn().contains(first));
            int predator = s.event().places().getLast();
            view = new TournamentView();
            view.show(id);
            assertTrue(text(view).contains("Where do you sit down?"));
            tournaments.choose(id, predator);
            for (int i = 0; i < 300 && tournaments.look(id).event().open().isEmpty(); i++) {
                Thread.sleep(10);
            }
            s = tournaments.look(id);
            List<Integer> seats = s.event().tables(3).getFirst().seats();
            int at = seats.indexOf(predator);
            // nobody but a later one can have sat down between them
            List<Integer> after = new ArrayList<>(seats.subList(at + 1, 5));
            after.addAll(seats.subList(0, at));
            int between = after.indexOf(second);
            List<Integer> later = s.event().finalists().subList(0, s.event().finalists().indexOf(second));
            assertTrue(later.containsAll(after.subList(0, between)), seats + " " + later);
            restart();
            assertEquals(seats, look(anna, id).event().tables(3).getFirst().seats());
            until(id, SharedTournamentsTest::finished, anna, bob, cyril);
            scored(id);
            return;
        }
    }

    /** Somebody leaves in the middle of a game, the host after them, and the last one: bots play it to its end. */
    @Test
    void whoLeaves() throws Exception {
        String id = begun(8, 2, 3, seed(8, 2, SharedTournamentsTest::together), bob, cyril);
        for (int i = 0; i < 30; i++) {
            step(id, anna, bob, cyril);
        }
        Shown s = look(bob, id);
        String table = s.table();
        tables.leave(table); // his game, and so the tournament
        for (int i = 0; i < 200 && look(bob, id).plays(); i++) {
            Thread.sleep(10);
        }
        s = tournaments.look(id);
        assertEquals(Set.of(1), s.progress().gone());
        assertNull(s.yours());
        assertEquals(1, s.you(), "he can look at it");
        assertEquals(StoredTable.State.PLAYING, tables.state(table), "anna still plays there");
        refused(() -> tournaments.leave(id));
        TournamentView view = new TournamentView();
        view.show(id);
        assertTrue(text(view).contains("You have left") && text(view).contains("a bot plays on"), text(view));
        // the host goes
        context.as(anna);
        tournaments.leave(id);
        assertEquals(cyril.getId(), service.any(id).getOwner().getId());
        assertTrue(look(cyril, id).mine());
        refused(() -> tables.leave(table));
        context.as(anna);
        refused(() -> tournaments.stop(id), () -> tournaments.remove(id));
        int hers = look(anna, id).event().tables(1).stream().filter(t -> t.seats().contains(0)).findFirst().orElseThrow().table();
        s = until(id, x -> x.event().result(1, hers) != null, cyril);
        assertEquals(Set.of(0, 1), s.progress().gone());
        SavedGame g = tournaments.game(Tournaments.id(id, 1, hers));
        assertEquals(2, g.left().size());
        // the last one goes too
        s = until(id, x -> x.event().round() == 2, cyril);
        assertEquals(1, tables.own().size(), "one table for people in the second round");
        tournaments.leave(id);
        s = until(id, SharedTournamentsTest::finished, cyril);
        assertTrue(s.mine(), "nobody else can have it");
        scored(id);
    }

    /** Nobody opens a page: the tables begin without them, the clocks run, and the tournament ends. */
    @Test
    void nobodyIsThere() throws Exception {
        TestTables.grace(tables, 200);
        tournaments.placing = 100;
        String id = begun(8, 2, 3, 5, bob, cyril);
        context.as(anna);
        long end = System.nanoTime() + 240_000_000_000L;
        while (!finished(tournaments.look(id)) && System.nanoTime() < end) {
            boolean moved = false;
            for (TestStage s : stages) {
                moved |= s.next();
            }
            if (!moved) {
                Thread.sleep(5);
            }
        }
        assertTrue(finished(tournaments.look(id)));
        assertEquals(Set.of(), tournaments.look(id).progress().gone(), "the seats stay theirs");
        scored(id);
    }

    /** The server goes down in a round, just when a game was over and nobody had told the tournament, and while others are played. */
    @Test
    void aRestartInARound() throws Exception {
        String id = begun(8, 2, 3, seed(8, 2, t -> !together(t)), bob);
        String hers = look(anna, id).table(), his = look(bob, id).table();
        assertNotEquals(hers, his);
        for (int i = 0; i < 20; i++) {
            step(id, anna, bob);
        }
        tables.owned(Tournaments.KIND, new Tables.Owner() { // nobody listens
            @Override
            public void over(String of) {
            }

            @Override
            public void left(String of, Long user) {
            }
        });
        for (int i = 0; i < 100_000 && tables.state(hers) == StoredTable.State.PLAYING; i++) {
            step(id, anna);
        }
        for (int i = 0; i < 300 && tables.state(hers) == StoredTable.State.PLAYING; i++) {
            Thread.sleep(10);
        }
        assertEquals(StoredTable.State.OVER, tables.state(hers));
        assertEquals(List.of(), service.any(id).progress().results());
        List<String> before = saves.ofTournament(SavedGames.ofTable(his)).answers();
        Event.Table one = look(anna, id).yours();
        restart();
        Shown s = until(id, x -> !x.event().results().isEmpty(), anna);
        assertEquals(1, s.event().results().size());
        assertEquals(one.table(), s.event().results().getFirst().table());
        assertEquals(his, look(bob, id).table(), "the same table");
        assertEquals(before, saves.ofTournament(SavedGames.ofTable(his)).answers().subList(0, before.size()));
        until(id, x -> x.event().round() == 2, anna, bob);
        restart(); // and once more, when the tables of the second round have just been laid
        until(id, SharedTournamentsTest::finished, anna, bob);
        scored(id);
        restart();
        assertTrue(finished(look(anna, id)));
        assertEquals(5, look(anna, id).event().results().size());
    }

    /** The host stops it: all tables stand still, also after a restart; then it goes on. Its removal removes the tables. */
    @Test
    void stoppedAndDeleted() throws Exception {
        String id = begun(5, 2, 3, 3, bob);
        for (int i = 0; i < 20; i++) {
            step(id, anna, bob);
        }
        String table = look(anna, id).table();
        tournaments.stop(id);
        assertEquals(Stage.STOPPED, look(bob, id).stage());
        refused(() -> tournaments.carryOn(id));
        assertTrue(tables.look(table).stopped());
        List<String> answers = saves.ofTournament(SavedGames.ofTable(table)).answers();
        stages.forEach(x -> x.pass(1_000_000));
        restart();
        Thread.sleep(300);
        assertEquals(Stage.STOPPED, look(bob, id).stage());
        context.as(bob);
        pages.put("his", tables.follow(table, () -> { }));
        assertTrue(tables.look(table).stopped());
        stages.forEach(x -> x.pass(1_000_000));
        assertEquals(answers, saves.ofTournament(SavedGames.ofTable(table)).answers());
        context.as(anna);
        tournaments.carryOn(id);
        assertFalse(tables.look(table).stopped());
        until(id, x -> x.event().round() == 2 && x.table() != null, anna, bob);
        String next = look(anna, id).table();
        assertNotEquals(table, next);
        tournaments.remove(id);
        for (User u : List.of(anna, bob)) {
            assertNull(look(u, id));
            assertNull(tables.look(next));
            assertNull(tables.look(table));
            assertEquals(List.of(), tables.own());
        }
        assertFalse(Files.exists(saves.folder().resolve(next)));
    }

    /** Users are deleted while it goes on: bots play for them, and the next one is the host. */
    @Test
    void usersAreDeleted() throws Exception {
        String id = begun(8, 2, 3, 2, bob, cyril);
        for (int i = 0; i < 20; i++) {
            step(id, anna, bob, cyril);
        }
        context.as(anna);
        User dora = user("dora");
        UserService users = context.bean(UserService.class);
        context.as(dora);
        users.delete(users.find(anna.getId()), false);
        tournaments.sweep();
        Shown s = look(bob, id);
        assertTrue(s.mine());
        assertEquals(Set.of(0), s.progress().gone());
        // and while the server was down
        context.as(dora);
        users.delete(users.find(bob.getId()), false);
        restart();
        s = look(cyril, id);
        assertTrue(s.mine());
        assertEquals(Set.of(0, 1), s.progress().gone());
        until(id, SharedTournamentsTest::finished, cyril);
        scored(id);
    }

    /** A named computer player of the host sits with people; its games are counted once. */
    @Test
    void aNamedPlayerSitsWithThem() throws Exception {
        String grim = context.bean(PlayerService.class).create(new PlayerService.Sheet("Grim", Bot.RULES, null, null, false)).getUuid();
        List<Entry> others = new ArrayList<>(Collections.nCopies(3, new Entry(DECKS.get(2), Bot.RULES, null)));
        others.set(0, new Entry(DECKS.get(3), null, grim));
        String id = signups.open(new Signups.Request("With Grim", DECKS.getFirst(), 2, others, 2, 3, true, TIMES));
        String token = signups.gathering(id).token();
        context.as(bob);
        signups.join(token);
        signups.choose(id, DECKS.get(1));
        context.as(anna);
        signups.begin(id, 5);
        until(id, SharedTournamentsTest::finished, anna, bob);
        scored(id);
        SavedGame g = tournaments.game(Tournaments.id(id, 1, 1));
        assertTrue(g.draft());
        int seat = tournaments.look(id).event().tables(1).getFirst().seats().indexOf(2);
        assertEquals("Grim", g.player(seat).name());
        assertEquals(2, g.humans().size());
        assertFalse(g.decks().stream().anyMatch(d -> d.name().equals("v5-toreador")), "a person's deck has their name at the table");
    }
}
