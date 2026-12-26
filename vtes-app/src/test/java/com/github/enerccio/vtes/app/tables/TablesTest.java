package com.github.enerccio.vtes.app.tables;

import com.github.enerccio.llm.commons.domain.security.model.User;
import com.github.enerccio.llm.commons.domain.security.service.UserService;
import com.github.enerccio.vtes.app.cards.CustomCardService;
import com.github.enerccio.vtes.app.cards.CustomCardService.Own;
import com.github.enerccio.vtes.app.decks.AppContext;
import com.github.enerccio.vtes.app.decks.Cards;
import com.github.enerccio.vtes.app.decks.DeckService;
import com.github.enerccio.vtes.app.decks.DeckShelf;
import com.github.enerccio.vtes.app.play.Prompt;
import com.github.enerccio.vtes.app.play.SharedGame;
import com.github.enerccio.vtes.app.play.SharedGame.Skip;
import com.github.enerccio.vtes.app.play.SharedGame.Times;
import com.github.enerccio.vtes.app.play.TestStage;
import com.github.enerccio.vtes.app.replay.Bot;
import com.github.enerccio.vtes.app.replay.CardLibrary;
import com.github.enerccio.vtes.app.replay.Replay;
import com.github.enerccio.vtes.app.replay.ReplayService;
import com.github.enerccio.vtes.app.replay.SavedGame;
import com.github.enerccio.vtes.app.replay.SavedGames;
import com.github.enerccio.vtes.app.statistics.PlayedGames;
import com.github.enerccio.vtes.app.tables.Tables.At;
import com.github.enerccio.vtes.app.tables.Tables.Chair;
import com.github.enerccio.vtes.app.tables.Tables.Entry;
import com.github.enerccio.vtes.app.tables.Tables.Gathering;
import com.github.enerccio.vtes.app.tables.Tables.Request;
import com.vaadin.flow.shared.Registration;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Several users at one game table in the app's own Spring context: how they come together, what each may do and is told, the game over a restart, who leaves, and what is left of it at the end. */
class TablesTest {

    private static final Times TIMES = new Times(3000, 60_000, 300_000);
    private static final List<String> DECKS = List.of("bundled:v5-toreador", "bundled:v5-ventrue", "bundled:v5-tremere", "bundled:v5-nosferatu", "bundled:v5-malkavian");

    @TempDir
    Path data;

    private AppContext context;
    private Tables tables;
    private User anna;
    private User bob;
    private User cyril;
    private User eve;
    private final List<TestStage> stages = new ArrayList<>();
    private final List<Registration> pages = new ArrayList<>();
    private Random rnd = new Random(1);

    @BeforeEach
    void start() throws Exception {
        open();
        anna = user("anna");
        context.as(anna);
        bob = user("bob");
        cyril = user("cyril");
        eve = user("eve");
    }

    private void open() {
        context = new AppContext(data);
        tables = context.bean(Tables.class);
        stages.clear();
        tables.stages = () -> {
            TestStage s = new TestStage();
            stages.add(s);
            return s;
        };
    }

    @AfterEach
    void stop() {
        context.close();
    }

    private void restart() {
        context.close();
        open();
        pages.clear();
    }

    private User user(String login) throws Exception {
        User u = new User();
        u.setLogin(login);
        u.setAdmin(login.equals("anna")); // the first user makes the others
        return context.bean(UserService.class).create(u, "a-Test-password-1");
    }

    private static Request request(int seats, int people) {
        List<Entry> all = new ArrayList<>();
        all.add(Entry.mine(DECKS.getFirst()));
        for (int i = 1; i < people; i++) {
            all.add(Entry.free());
        }
        for (int i = people; i < seats; i++) {
            all.add(Entry.bot(Bot.RULES, DECKS.get(i)));
        }
        return new Request("Friday", all, false, false, TIMES);
    }

    /** Anna's table with these other people, each with a deck and a page; begun. */
    private String begun(int seats, User... others) throws Exception {
        context.as(anna);
        String id = tables.open(request(seats, others.length + 1));
        String token = tables.gathering(id).token();
        for (int i = 0; i < others.length; i++) {
            context.as(others[i]);
            assertEquals(id, tables.join(token));
            tables.choose(id, DECKS.get(i + 1));
        }
        context.as(anna);
        tables.begin(id);
        follow(id, anna);
        for (User u : others) {
            follow(id, u);
        }
        return id;
    }

    private void follow(String id, User u) throws Exception {
        context.as(u);
        pages.add(tables.follow(id, () -> { }));
    }

    private At look(User u, String id) throws Exception {
        context.as(u);
        return tables.look(id);
    }

    private static Prompt prompt(At a) {
        return a == null || a.view() == null ? null : a.view().frame().prompt();
    }

    /** One of them answers, or the time goes on to where something happens. */
    private void step(String id, User... who) throws Exception {
        for (User u : who) {
            Prompt p = prompt(look(u, id));
            if (p != null) {
                tables.answer(id, p.seq(), p.passId() != null && (p.choices().isEmpty() || rnd.nextInt(3) == 0) ? p.passId() : p.choices().get(rnd.nextInt(p.choices().size())).id());
                return;
            }
        }
        stages.getLast().next();
    }

    private void until(String id, java.util.function.Predicate<At> so, User... who) throws Exception {
        for (int i = 0; i < 100_000; i++) {
            At a = look(who[0], id);
            if (so.test(a) || a == null || a.view() == null || a.view().frame().over()) {
                return;
            }
            step(id, who);
        }
        throw new AssertionError("it does not end");
    }

    private void over(String id) throws Exception {
        for (int i = 0; i < 500 && context.bean(TableService.class).any(id).getState() != StoredTable.State.OVER; i++) {
            Thread.sleep(20);
        }
        assertEquals(StoredTable.State.OVER, context.bean(TableService.class).any(id).getState());
    }

    private void refused(org.junit.jupiter.api.function.Executable what) {
        assertThrows(IllegalArgumentException.class, what);
    }

    @Test
    void comingTogether() throws Exception {
        context.as(anna);
        refused(() -> tables.open(request(5, 1)));
        refused(() -> tables.open(new Request("x", List.of(Entry.free(), Entry.free()), false, false, TIMES)));
        refused(() -> tables.open(new Request("x", List.of(Entry.mine("no such deck"), Entry.free()), false, false, TIMES)));
        refused(() -> tables.open(new Request("x", List.of(Entry.mine(null), Entry.free(), Entry.bot(Bot.CLAUDE, DECKS.get(1))), false, false, TIMES)));
        refused(() -> tables.open(new Request(" ", request(3, 2).seats(), false, false, TIMES)));
        String id = tables.open(request(5, 3));
        Gathering g = tables.gathering(id);
        String token = g.token();
        assertTrue(g.yours() && g.sits() && g.free());
        assertEquals("v5-toreador", g.chairs().getFirst().deck());
        assertEquals("v5-nosferatu", g.chairs().get(3).deck());
        refused(() -> tables.begin(id));

        context.as(eve); // who doesn't have the link
        assertNull(tables.gathering(id));
        assertNull(tables.look(id));
        assertEquals(List.of(), tables.own());
        refused(() -> tables.join("A".repeat(32)));
        refused(() -> tables.begin(id));
        refused(() -> tables.choose(id, DECKS.get(1)));
        refused(() -> tables.close(id));
        refused(() -> tables.link(id, true));
        refused(() -> tables.follow(id, () -> { }));

        context.as(bob);
        Gathering seen = tables.invited(token);
        assertFalse(seen.sits() || seen.yours());
        assertNull(seen.token());
        assertTrue(seen.chairs().stream().allMatch(c -> c.deck() == null), "no deck is told");
        assertTrue(seen.chairs().getFirst().chosen());
        assertEquals(id, tables.join(token));
        assertEquals(id, tables.join(token), "the seat they have");
        assertEquals(1, tables.gathering(id).chairs().stream().filter(c -> "bob".equals(c.name())).count());
        tables.choose(id, DECKS.get(1));
        assertEquals("v5-ventrue", tables.gathering(id).chairs().get(1).deck());
        refused(() -> tables.choose(id, "bundled:nothing"));
        refused(() -> tables.move(id, 0, 1));
        refused(() -> tables.takeOff(id, anna.getId()));
        refused(() -> tables.begin(id));

        context.as(cyril);
        tables.join(token);
        context.as(eve);
        refused(() -> tables.join(token)); // full

        context.as(anna);
        assertNull(tables.gathering(id).chairs().get(1).deck());
        assertTrue(tables.gathering(id).chairs().get(1).chosen());
        refused(() -> tables.begin(id)); // cyril has no deck
        tables.move(id, 1, 1);
        assertEquals(List.of("anna", "cyril", "bob"), tables.gathering(id).chairs().stream().filter(Chair::person).map(Chair::name).toList());
        tables.takeOff(id, cyril.getId());
        context.as(cyril);
        assertNull(tables.gathering(id));
        refused(() -> tables.join(token));
        context.as(anna);
        tables.link(id, false);
        assertNull(tables.gathering(id).token());
        context.as(cyril);
        assertNull(tables.invited(token));
        refused(() -> tables.join(token));
        context.as(anna);
        tables.link(id, true);
        String fresh = tables.gathering(id).token();
        assertNotEquals(token, fresh);
        context.as(cyril);
        tables.join(fresh);
        tables.leave(id);
        assertNull(tables.gathering(id));
        context.as(anna);
        tables.begin(id); // the free seat is a bot's
        assertNull(tables.gathering(id));
        assertEquals(2, tables.look(id).people().size());
        context.as(cyril);
        assertNull(tables.invited(fresh));
        refused(() -> tables.join(fresh));
        assertNull(tables.look(id));
        // a host who leaves before it begins leaves the table to the next
        context.as(anna);
        String other = tables.open(request(3, 2));
        String link = tables.gathering(other).token();
        context.as(bob);
        tables.join(link);
        context.as(anna);
        tables.leave(other);
        context.as(bob);
        assertTrue(tables.gathering(other).yours());
        assertNotNull(tables.gathering(other).token());
        tables.close(other);
        assertNull(tables.gathering(other));
    }

    /**
     * Three users play a whole game: strangers get at nothing, late and doubled clicks change nothing, every page is told of its own user's news, the server goes down in between, and at the end there
     * is a replay for those three and nobody else.
     */
    @Test
    void aWholeGame() throws Exception {
        String id = begun(5, bob, cyril);
        SavedGames saves = context.bean(SavedGames.class);
        for (int i = 0; i < 60; i++) {
            step(id, anna, bob, cyril);
        }
        Map<User, At> before = new HashMap<>();
        for (User u : List.of(anna, bob, cyril)) {
            before.put(u, look(u, id));
        }
        assertEquals(3, before.values().stream().map(At::seat).distinct().count());
        assertEquals("anna", before.get(anna).view().frame().table().seats().get(before.get(anna).seat()).name(), "no deck's name at the table");
        // each hand is their own
        for (User u : before.keySet()) {
            At a = before.get(u);
            a.view().frame().table().seats().stream().filter(x -> x.seat() != a.seat()).forEach(x -> assertTrue(x.hand().stream().allMatch(c -> c.back())));
            assertTrue(a.view().frame().table().seats().get(a.seat()).hand().stream().noneMatch(c -> c.back()));
        }
        // a stranger
        context.as(eve);
        assertNull(tables.look(id));
        refused(() -> tables.answer(id, 1, "pass"));
        refused(() -> tables.goOn(id));
        refused(() -> tables.hold(id));
        refused(() -> tables.pause(id, true));
        refused(() -> tables.say(id, "hello"));
        refused(() -> tables.warn(id, 0));
        refused(() -> tables.leave(id));
        refused(() -> tables.close(id));
        refused(() -> tables.skip(id, Skip.TURN));
        refused(() -> tables.game(SavedGames.ofTable(id)));
        context.as(bob);
        refused(() -> tables.close(id)); // a guest is not the host
        refused(() -> tables.warn(id, 0));
        refused(() -> tables.game(SavedGames.ofTable(id))); // it goes on
        SavedGame now = saves.ofTournament(SavedGames.ofTable(id));
        assertTrue(now.withheld());
        assertThrows(IllegalStateException.class, () -> context.bean(ReplayService.class).replay(now));
        assertTrue(saves.list().isEmpty());
        assertTrue(tables.games().isEmpty());
        // doubled, late and foreign clicks
        int tried = 0;
        for (int i = 0; i < 2000 && tried < 25; i++) {
            for (User u : List.of(anna, bob, cyril)) {
                Prompt p = prompt(look(u, id));
                At a = tables.look(id);
                if (p != null && a.waited() == a.seat()) {
                    String choice = p.passId() != null ? p.passId() : p.choices().getFirst().id();
                    tables.answer(id, p.seq(), choice);
                    List<String> then = saves.ofTournament(SavedGames.ofTable(id)).answers();
                    Prompt next = prompt(tables.look(id));
                    tables.answer(id, p.seq(), choice);
                    tables.answer(id, p.seq() + 100, choice);
                    assertEquals(then, saves.ofTournament(SavedGames.ofTable(id)).answers());
                    assertEquals(next, prompt(tables.look(id)));
                    tried++;
                }
            }
            step(id, anna, bob, cyril);
        }
        assertEquals(25, tried, 2);
        // the server goes down
        before.replaceAll((u, a) -> {
            try {
                return look(u, id);
            } catch (Exception e) {
                throw new AssertionError(e);
            }
        });
        restart();
        for (User u : before.keySet()) {
            follow(id, u);
        }
        for (User u : before.keySet()) {
            At a = look(u, id);
            assertEquals(before.get(u).view().frame().table(), a.view().frame().table());
            assertEquals(before.get(u).view().frame().log(), a.view().frame().log());
            assertEquals(before.get(u).view().frame().looks(), a.view().frame().looks());
            assertEquals(before.get(u).view().reserves(), a.view().reserves());
            assertNull(a.result());
        }
        until(id, a -> false, anna, bob, cyril);
        over(id);
        for (User u : before.keySet()) {
            At a = look(u, id);
            assertNotNull(a.result());
            SavedGame g = tables.game(SavedGames.ofTable(id));
            assertEquals(a.result(), g.result());
            assertEquals(List.of(id), tables.games().stream().map(x -> x.id().replace("/table", "")).toList());
            Replay r = context.bean(ReplayService.class).replay(g);
            assertEquals(g.answers(), r.answers());
            assertEquals(StoredTable.State.OVER, tables.own().getFirst().stored().getState());
        }
        context.as(eve);
        refused(() -> tables.game(SavedGames.ofTable(id)));
        assertTrue(tables.games().isEmpty());
        assertTrue(context.bean(SavedGames.class).list().isEmpty(), "not among those everybody sees");
        // the numbers of a deck: for who sat there
        assertEquals(1, sittings(bob, DECKS.get(1)));
        assertEquals(0, sittings(eve, DECKS.get(1)));
        // each takes it from their list, and with the last one it is gone
        for (User u : before.keySet()) {
            context.as(u);
            assertTrue(Files.exists(data.resolve("games").resolve(id)));
            tables.forget(id);
            assertTrue(tables.own().isEmpty());
        }
        assertFalse(Files.exists(data.resolve("games").resolve(id)));
        assertNull(context.bean(TableService.class).any(id));
    }

    private int sittings(User u, String deck) throws Exception {
        context.as(u);
        BlockingQueue<PlayedGames.Found> found = new LinkedBlockingQueue<>();
        context.bean(PlayedGames.class).look(deck, found::add);
        PlayedGames.Found f;
        do {
            f = found.poll(60, TimeUnit.SECONDS);
        } while (!f.over());
        return f.sittings().size();
    }

    /** From here on each of them is a thread and a session of their own, and the clock is the real one. */
    @Test
    void manyAnswerAtOnce() throws Exception {
        tables.stages = SharedGame.Stage::real;
        String id = begun(4, bob, cyril);
        ConcurrentLinkedQueue<Throwable> wrong = new ConcurrentLinkedQueue<>();
        List<Thread> all = new ArrayList<>();
        long end = System.nanoTime() + TimeUnit.SECONDS.toNanos(8);
        for (User u : List.of(anna, bob, cyril, anna, bob, cyril)) { // two pages each
            all.add(Thread.ofPlatform().start(() -> {
                Random mine = new Random(u.getId());
                context.as(u);
                try {
                    while (System.nanoTime() < end) {
                        At a = tables.look(id);
                        assertEquals(u.getLogin(), a.people().stream().filter(Tables.Person::you).findFirst().orElseThrow().name());
                        Prompt p = prompt(a);
                        if (p != null) {
                            tables.answer(id, p.seq(), p.passId() != null && (p.choices().isEmpty() || mine.nextBoolean()) ? p.passId() : p.choices().get(mine.nextInt(p.choices().size())).id());
                        }
                        tables.goOn(id);
                        if (mine.nextInt(20) == 0) {
                            tables.say(id, "hello");
                        }
                        Thread.sleep(mine.nextInt(5));
                    }
                } catch (Throwable e) {
                    wrong.add(e);
                }
            }));
        }
        for (Thread t : all) {
            t.join();
        }
        assertTrue(wrong.isEmpty(), wrong.toString());
        At a = look(anna, id);
        assertNull(a.view().failure());
        assertTrue(a.view().frame().turn() > 1, "it went on");
        assertTrue(a.said().size() > 1 && a.said().size() <= 100);
        pages.forEach(Registration::remove);
        Thread.sleep(300);
        SavedGame kept = context.bean(SavedGames.class).ofTournament(SavedGames.ofTable(id));
        List<String> log = look(anna, id).view().frame().log();
        restart();
        follow(id, anna);
        assertEquals(log, look(anna, id).view().frame().log(), "what was shown was kept");
        assertEquals(kept.answers(), context.bean(SavedGames.class).ofTournament(SavedGames.ofTable(id)).answers());
    }

    @Test
    void leavingAndTheHost() throws Exception {
        String id = begun(4, bob, cyril);
        for (int i = 0; i < 40; i++) {
            step(id, anna, bob, cyril);
        }
        // a closed page is not leaving: the game stands while nobody is there
        pages.forEach(Registration::remove);
        assertFalse(stages.getLast().next());
        follow(id, bob);
        follow(id, cyril);
        assertTrue(look(bob, id).people().stream().anyMatch(p -> p.name().equals("anna") && !p.here() && !p.left()));
        // the host leaves: the next one is it, and a bot plays on
        context.as(anna);
        tables.leave(id);
        assertNull(tables.look(id));
        refused(() -> tables.goOn(id));
        refused(() -> tables.game(SavedGames.ofTable(id)));
        assertTrue(tables.own().isEmpty(), "not before it is over");
        At a = look(bob, id);
        assertTrue(a.host());
        assertTrue(a.people().stream().anyMatch(p -> p.name().equals("anna") && p.left()));
        for (int i = 0; i < 40; i++) {
            step(id, bob, cyril);
        }
        // over a restart too
        List<String> log = look(bob, id).view().frame().log();
        restart();
        follow(id, bob);
        assertEquals(log, look(bob, id).view().frame().log());
        // a user is deleted
        context.as(anna);
        context.bean(UserService.class).delete(context.bean(UserService.class).find(cyril.getId()), false);
        tables.sweep();
        a = look(bob, id);
        assertTrue(a.people().stream().anyMatch(p -> p.name().equals("cyril") && p.left()));
        for (int i = 0; i < 40; i++) {
            step(id, bob);
        }
        context.as(bob);
        tables.leave(id);
        over(id);
        context.as(anna);
        SavedGame g = tables.game(SavedGames.ofTable(id));
        assertTrue(g.result().startsWith(ReplayService.UNFINISHED), g.result());
        assertEquals(2, g.left().size());
        assertFalse(context.bean(ReplayService.class).replay(g).steps().isEmpty());
        assertEquals(g.result(), tables.own().getFirst().stored().getResult());
        context.as(eve);
        refused(() -> tables.game(SavedGames.ofTable(id)));
    }

    /** The one who is waited for doesn't answer: without a clock the host warns them, and a bot takes the seat; an answer in time ends the warning. The host closes a table nobody plays on. */
    /** The last person leaves a game that is not on the table: after a restart, before anybody has opened it. */
    @Test
    void theLastLeavesUnopened() throws Exception {
        String id = begun(4, bob);
        for (int i = 0; i < 20; i++) {
            step(id, anna, bob);
        }
        restart();
        context.as(anna);
        tables.leave(id);
        context.as(bob);
        tables.leave(id);
        SavedGame g = tables.game(SavedGames.ofTable(id));
        assertTrue(g.result().startsWith(ReplayService.UNFINISHED), g.result());
        assertEquals(1, tables.own().size());
        context.as(anna);
        assertFalse(context.bean(ReplayService.class).replay(tables.game(SavedGames.ofTable(id))).steps().isEmpty());
    }

    @Test
    void warnedAndClosed() throws Exception {
        tables.warned = 300;
        context.as(anna);
        String id = tables.open(new Request("Slow", request(3, 2).seats(), false, false, new Times(1000, 0, 0)));
        String token = tables.gathering(id).token();
        context.as(bob);
        tables.join(token);
        tables.choose(id, DECKS.get(1));
        context.as(anna);
        tables.begin(id);
        follow(id, anna);
        follow(id, bob);
        int seat = look(bob, id).seat();
        for (int round = 0; round < 2; round++) {
            for (int i = 0; i < 5000 && look(anna, id).waited() != seat; i++) {
                step(id, anna);
            }
            context.as(anna);
            assertEquals(seat, tables.look(id).waited());
            assertFalse(stages.getLast().next(), "no time runs out");
            tables.warn(id, seat);
            assertTrue(look(bob, id).people().get(seat).warned() > 0);
            if (round == 0) {
                step(id, bob);
                assertEquals(-1, look(bob, id).people().get(seat).warned());
                Thread.sleep(500);
                assertFalse(look(bob, id).people().get(seat).left());
            }
        }
        for (int i = 0; i < 200 && look(bob, id) != null; i++) {
            Thread.sleep(20);
        }
        assertNull(look(bob, id));
        assertTrue(look(anna, id).people().get(seat).left());
        restart(); // nobody has it open, and it is closed all the same
        context.as(anna);
        tables.close(id);
        over(id);
        context.as(bob);
        SavedGame g = tables.game(SavedGames.ofTable(id));
        assertTrue(g.result().startsWith(ReplayService.UNFINISHED));
        assertFalse(context.bean(ReplayService.class).replay(g).steps().isEmpty());
        assertNotNull(look(anna, id).result());
    }

    /** A pause is for all, by anybody, and says who. */
    @Test
    void paused() throws Exception {
        String id = begun(3, bob);
        stages.getLast().pass(1000);
        context.as(bob);
        tables.pause(id, true);
        At a = look(anna, id);
        assertEquals("bob", a.pausedBy());
        assertTrue(a.view().paused());
        assertFalse(stages.getLast().next());
        tables.pause(id, false);
        assertNull(look(bob, id).pausedBy());
        assertTrue(stages.getLast().next());
    }

    /** A guest's custom cards are played at this table and there alone. */
    @Test
    void customCards() throws Exception {
        context.as(bob);
        CustomCardService cards = context.bean(CustomCardService.class);
        Own own = cards.create("Bob's Secret", com.github.enerccio.vtes.app.cards.Skeleton.ACTION);
        cards.publish(own.card().getUuid(), null);
        int number = own.card().getNumber();
        Cards c = Cards.of(context.bean(CardLibrary.class).decks().stream().filter(d -> d.name().equals("v5-ventrue")).findFirst().orElseThrow().deck(), List.of());
        DeckShelf shelf = context.bean(DeckShelf.class);
        int first = c.library().keySet().iterator().next();
        c = c.with(first, -c.count(first)).with(shelf.known(List.of()).registry().get(number), 30);
        String deck = context.bean(DeckService.class).create("Homemade", "me", null, c).deck().getUuid();
        assertTrue(DeckShelf.find(shelf.options(), deck).playable(), String.valueOf(DeckShelf.find(shelf.options(), deck).problem()));

        context.as(anna);
        String id = tables.open(request(3, 2));
        String token = tables.gathering(id).token();
        context.as(bob);
        tables.join(token);
        tables.choose(id, deck);
        context.as(anna);
        refused(() -> tables.choose(id, deck)); // not hers
        tables.begin(id);
        follow(id, anna);
        follow(id, bob);
        assertTrue(look(bob, id).pictures().containsKey(number));
        assertFalse(look(anna, id).pictures().containsKey(number), "before she has seen it");
        Set<Integer> hers = new TreeSet<>();
        for (int i = 0; i < 4000 && hers.isEmpty(); i++) {
            Prompt p = prompt(look(bob, id));
            Prompt.Choice play = p == null ? null : p.choices().stream().filter(x -> x.label().contains("Bob's Secret")).findFirst().orElse(null);
            if (play != null) {
                tables.answer(id, p.seq(), play.id());
            } else {
                step(id, bob, anna);
            }
            if (tables.look(id) != null && look(anna, id).view() != null && !look(anna, id).pictures().isEmpty()) {
                hers.addAll(look(anna, id).pictures().keySet());
            }
        }
        assertEquals(Set.of(number), hers, "played before her");
        assertTrue(shelf.known(List.of()).registry().find(number).isEmpty(), "not hers to use");
        context.as(bob);
        cards.publish(own.card().getUuid(), null);
        restart();
        At a = look(anna, id);
        assertNull(a.problem());
        tables.close(id);
        over(id);
        assertTrue(tables.game(SavedGames.ofTable(id)).cards().containsKey(number));
    }

    private Tables.Owner owner(BlockingQueue<String> told) {
        return new Tables.Owner() {
            @Override
            public void over(String of) {
                told.add("over " + of);
            }

            @Override
            public void left(String of, Long user) {
                told.add("left " + of + " " + user);
            }
        };
    }

    private TableSheet sheet(int turns, User... people) throws Exception {
        List<TableSheet.Place> all = new ArrayList<>();
        DeckShelf shelf = context.bean(DeckShelf.class);
        for (int i = 0; i < 4; i++) {
            TableSheet.Hand hand = TableSheet.Hand.of(shelf, shelf.options(), DECKS.get(i));
            all.add(i < people.length ? TableSheet.Place.of(people[i].getLogin(), people[i].getId(), hand) : new TableSheet.Place("A bot", false, null, false, Bot.RULES, null, null, hand));
        }
        return new TableSheet(all, false, false, TIMES, Set.of(), 77, null, null, turns, 0, "test:x/1");
    }

    /** A game of something else is held as one of a table's own; its people can't stop or end it, and what it belongs to is told when it is over. */
    @Test
    void heldForSomethingElse() throws Exception {
        LinkedBlockingQueue<String> told = new LinkedBlockingQueue<>();
        tables.owned("test", owner(told));
        String held = "11111111-2222-3333-4444-555555555555";
        context.as(eve); // whoever is at the page
        tables.hold(held, "A round", sheet(8, anna, bob), bob.getId());
        tables.hold(held, "Another", sheet(8, anna, bob, cyril), anna.getId());
        assertNull(tables.look(held));
        assertThrows(IllegalArgumentException.class, () -> tables.hold(held.replace('1', '6'), "Without its host", sheet(8, anna, bob), eve.getId()));
        At a = look(bob, held);
        assertTrue(a.stopped(), "it was not begun");
        assertEquals("A round", a.name());
        assertEquals("test:x/1", a.of());
        tables.wake(held);
        follow(held, anna);
        assertTrue(look(anna, held).begins() > 0);
        assertFalse(stages.getLast().next(), "it waits for bob");
        follow(held, bob);
        assertEquals(-1, look(bob, held).begins());
        assertEquals(2, a.rounds());
        assertFalse(tables.own().stream().filter(l -> l.stored().getUuid().equals(held)).findFirst().orElseThrow().people().isEmpty());
        for (User u : List.of(bob, anna)) {
            context.as(u);
            refused(() -> tables.close(held));
            refused(() -> tables.pause(held, true));
            refused(() -> tables.forget(held));
            refused(() -> tables.warn(held, 0));
        }
        for (int i = 0; i < 10; i++) {
            step(held, anna, bob);
        }
        // it stands still, and goes on
        tables.still(held);
        assertTrue(look(anna, held).stopped());
        List<String> answers = context.bean(SavedGames.class).ofTournament(SavedGames.ofTable(held)).answers();
        stages.getLast().next();
        stages.getLast().pass(1_000_000);
        assertEquals(answers, context.bean(SavedGames.class).ofTournament(SavedGames.ofTable(held)).answers());
        tables.wake(held);
        // the pages are closed, and it goes on: their time runs
        pages.forEach(Registration::remove);
        until(held, x -> false, anna, bob);
        over(held);
        assertEquals("over test:x/1", told.poll(5, TimeUnit.SECONDS));
        context.as(bob);
        assertEquals(List.of(), tables.own(), "what it belongs to shows it now");
        assertEquals(List.of(), tables.games());
        refused(() -> tables.forget(held));
        assertNotNull(tables.game(SavedGames.ofTable(held)).result());
        tables.drop(held);
        assertNull(tables.look(held));
        assertNull(tables.state(held));
    }

    /** Who doesn't come is not waited for long; and when no person plays any more the rest of the game is its owner's. */
    @Test
    void heldForPeopleWhoGo() throws Exception {
        LinkedBlockingQueue<String> told = new LinkedBlockingQueue<>();
        tables.owned("test", owner(told));
        tables.grace = 300;
        String held = "11111111-2222-3333-4444-555555555555";
        tables.hold(held, "A round", sheet(48, anna, bob), anna.getId());
        tables.wake(held);
        for (int i = 0; i < 500 && look(anna, held).begins() >= 0; i++) {
            Thread.sleep(10);
        }
        for (int i = 0; i < 5; i++) {
            stages.getLast().next();
        }
        assertFalse(context.bean(SavedGames.class).ofTournament(SavedGames.ofTable(held)).answers().isEmpty(), "nobody has come");
        context.as(anna);
        tables.leave(held);
        assertEquals("left test:x/1 " + anna.getId(), told.poll(5, TimeUnit.SECONDS));
        assertEquals(StoredTable.State.PLAYING, tables.state(held));
        assertTrue(look(bob, held).host());
        assertEquals(Set.of(anna.getId()), tables.left(held));
        restart(); // and nobody has told it to go on
        tables.owned("test", owner(told));
        context.as(bob);
        assertTrue(tables.look(held).stopped());
        tables.giveUp(held, bob.getId());
        tables.giveUp(held, bob.getId());
        over(held);
        Set<String> two = Set.of(told.poll(5, TimeUnit.SECONDS), told.poll(5, TimeUnit.SECONDS));
        assertEquals(Set.of("left test:x/1 " + bob.getId(), "over test:x/1"), two);
        assertNull(told.poll(200, TimeUnit.MILLISECONDS));
        SavedGame g = context.bean(SavedGames.class).ofTournament(SavedGames.ofTable(held));
        assertNull(g.result(), "it is not over");
        assertEquals(2, g.left().size());
        assertThrows(IllegalArgumentException.class, () -> tables.game(SavedGames.ofTable(held)));
    }
}
