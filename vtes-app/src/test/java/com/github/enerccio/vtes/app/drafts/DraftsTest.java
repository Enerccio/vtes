package com.github.enerccio.vtes.app.drafts;

import com.github.enerccio.llm.commons.domain.security.model.User;
import com.github.enerccio.llm.commons.domain.security.service.UserService;
import com.github.enerccio.vtes.app.decks.AppContext;
import com.github.enerccio.vtes.app.drafts.Drafts.Entry;
import com.github.enerccio.vtes.app.drafts.Drafts.Player;
import com.github.enerccio.vtes.app.drafts.Drafts.Request;
import com.github.enerccio.vtes.app.drafts.Drafts.Seen;
import com.github.enerccio.vtes.app.play.LiveGame;
import com.github.enerccio.vtes.app.play.Prompt;
import com.github.enerccio.vtes.app.players.PlayerService;
import com.github.enerccio.vtes.app.replay.Bot;
import com.github.enerccio.vtes.app.replay.SavedGame;
import com.github.enerccio.vtes.app.replay.SavedGames;
import com.github.enerccio.vtes.app.tournaments.TournamentService;
import com.github.enerccio.vtes.app.tournaments.Tournaments;
import com.github.enerccio.vtes.app.ui.decks.DraftView;
import com.github.enerccio.vtes.app.ui.decks.DraftsView;
import com.github.enerccio.vtes.app.ui.decks.NewDraftView;
import com.github.enerccio.vtes.app.ui.decks.ProductsView;
import com.github.enerccio.vtes.engine.Deck;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.html.Image;
import com.vaadin.flow.component.tabs.TabSheet;
import com.vaadin.flow.shared.Registration;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** A user's drafts with computer players in the app's own Spring context: picked, left and carried on, over a restart, with a deck and its games, and what of it is to be seen. */
class DraftsTest {

    @TempDir
    Path data;

    private AppContext context;
    private Drafts drafts;
    private User anna;
    private User bob;
    /** Held here: the current page is known only weakly. */
    private UI ui;

    @BeforeEach
    void start() throws Exception {
        open();
        anna = user("anna");
        context.as(anna);
        bob = user("bob");
        context.as(anna);
        ui = new UI();
        UI.setCurrent(ui);
    }

    private void open() {
        context = new AppContext(data);
        drafts = context.bean(Drafts.class);
    }

    @AfterEach
    void stop() {
        UI.setCurrent(null);
        context.close();
    }

    private User user(String login) throws Exception {
        User u = new User();
        u.setLogin(login);
        u.setAdmin(login.equals("anna")); // the first user makes the others
        return context.bean(UserService.class).create(u, "a-Test-password-1");
    }

    private static Request request(int players, int each, int seconds, long seed) {
        return new Request("A draft", "official:KoT", Collections.nCopies(players - 1, new Entry(Bot.RULES, null)), each, seconds, true, seed);
    }

    private String begin(int players, int each, int seconds, long seed) throws Exception {
        return drafts.start(request(players, each, seconds, seed)).getUuid();
    }

    /** One card in three from the crypt, else the first one. */
    private static int choice(Seen s) {
        boolean crypt = s.picks().size() % 3 == 0;
        return s.pack().stream().filter(c -> s.registry().get(c).traits().crypt() == crypt).findFirst().orElse(s.pack().getFirst());
    }

    /** Takes so many cards. */
    private Seen take(String id, int cards) throws Exception {
        Seen s = drafts.look(id);
        for (int i = 0; i < cards && !s.over(); i++) {
            s = drafts.pick(id, s.picks().size(), choice(s));
        }
        return s;
    }

    private static List<Integer> sorted(List<Integer> cards) {
        return cards.stream().sorted().toList();
    }

    /** With what stands behind the tabs. */
    private static Stream<Component> all(Component of) {
        Stream<Component> in = of instanceof TabSheet t ? IntStream.range(0, t.getTabCount()).mapToObj(i -> t.getComponent(t.getTabAt(i))) : of.getChildren();
        return Stream.concat(Stream.of(of), in.flatMap(DraftsTest::all));
    }

    /** Left after any pick, with the server down in between, it goes on as if it had never been left. */
    @Test
    void itGoesOnWhereItWasLeft() throws Exception {
        String straight = begin(5, 3, 0, 7);
        Seen whole = take(straight, 100);
        assertTrue(whole.over());
        assertEquals(33, whole.picks().size());
        drafts.open(straight);
        List<Player> table = drafts.everybody(straight).pods().getFirst();

        String id = begin(5, 3, 0, 7);
        for (int i = 0; i < 33; i++) {
            if (i % 8 == 3) {
                context.close();
                open();
                context.as(context.bean(UserService.class).findByName("anna"));
            }
            Seen s = drafts.look(id);
            assertEquals(i, s.picks().size());
            assertEquals(whole.pool().subList(0, i), s.pool());
            assertEquals(i / 11 + 1, s.booster());
            assertEquals(11 - i % 11, s.pack().size());
            assertEquals(Math.min(4, 10 - i % 11), s.waiting(), "the computer players are done with theirs");
            assertEquals(s.booster() % 2 == 1, s.left());
            assertNull(s.deck());
            Seen next = drafts.pick(id, i, choice(s));
            assertEquals(next.pool(), drafts.pick(id, i, next.pack().isEmpty() ? 0 : next.pack().getFirst()).pool(), "the same click again takes nothing");
        }
        assertEquals(whole.pool(), drafts.look(id).pool());
        assertEquals(StoredDraft.State.DRAFTED, context.bean(DraftService.class).own(id).getState());
        assertNotNull(context.bean(DraftService.class).own(id).getEnded());
        drafts.open(id);
        assertEquals(table, drafts.everybody(id).pods().getFirst(), "the others took and built the same");
        // every booster is gone, each card once
        assertEquals(5 * 33, table.stream().mapToInt(p -> p.picks().size()).sum());
        assertEquals(1, table.stream().flatMap(p -> p.picks().stream()).filter(t -> t.booster() == 1 && t.pack().size() == 11).map(t -> sorted(t.pack())).distinct().count() / 5);
    }

    /** What the user is told, and what the page holds, has no card but those they saw. */
    @Test
    void whatOthersHaveIsNotToBeSeen() throws Exception {
        String id = begin(8, 2, 0, 3);
        Set<Integer> seen = new TreeSet<>();
        DraftView view = new DraftView();
        Seen s = drafts.look(id);
        assertEquals(4, s.pod().size());
        while (!s.over()) {
            seen.addAll(s.pack());
            view.show(id);
            Set<Integer> shown = pictures(view);
            assertTrue(seen.containsAll(shown), shown + " beyond " + seen);
            assertTrue(shown.containsAll(s.pack()), shown + " of " + s.pack());
            s.picks().forEach(t -> assertTrue(seen.containsAll(t.pack())));
            String page = view.getElement().getTextRecursively();
            assertFalse(page.contains("seed") || page.contains("Seed"));
            assertThrows(IllegalArgumentException.class, () -> drafts.everybody(id));
            assertThrows(IllegalArgumentException.class, () -> drafts.open(id), "not while cards are taken");
            assertThrows(IllegalArgumentException.class, () -> drafts.suggestion(id));
            assertThrows(IllegalArgumentException.class, () -> drafts.play(id, 3, 12));
            s = drafts.pick(id, s.picks().size(), s.pack().getLast());
        }
        assertThrows(IllegalArgumentException.class, () -> drafts.everybody(id), "nor before the games");
        // the page of the decks: only the pool, and no word of the others
        DraftView built = new DraftView();
        built.show(id);
        assertTrue(new TreeSet<>(s.pool()).containsAll(pictures(built)));
        assertTrue(all(built).anyMatch(c -> c instanceof Button b && b.getText().equals("Show it now")));
        // a card that isn't in the pack, or not theirs, can't be taken
        String other = begin(5, 1, 0, 4);
        Seen before = drafts.look(other);
        assertEquals(0, drafts.pick(other, 0, 1).picks().size());
        assertEquals(before.pack(), drafts.look(other).pack());
    }

    private static Set<Integer> pictures(Component of) {
        return all(of).filter(Image.class::isInstance).map(i -> Integer.valueOf(((Image) i).getSrc().replaceAll("\\D", ""))).collect(Collectors.toCollection(TreeSet::new));
    }

    @Test
    void theTimeForAPick() throws Exception {
        assertThrows(IllegalArgumentException.class, () -> begin(5, 1, 2, 1));
        String id = begin(5, 1, 5, 1);
        Seen s = drafts.look(id);
        assertEquals(5000, s.millis());
        Thread.sleep(300);
        assertEquals(5000, drafts.look(id).millis(), "it stands still while no page is open");
        int wanted = s.pack().getLast();
        CountDownLatch told = new CountDownLatch(1);
        Registration page = drafts.follow(id, told::countDown);
        drafts.choose(id, wanted);
        assertTrue(drafts.look(id).millis() <= 5000);
        assertEquals(wanted, drafts.look(id).chosen());
        Thread.sleep(500);
        page.remove();
        long left = drafts.look(id).millis();
        assertTrue(left < 4600 && left > 3000, "it goes on where it stood: " + left);
        page = drafts.follow(id, told::countDown);
        assertTrue(told.await(10, TimeUnit.SECONDS));
        s = drafts.look(id);
        assertEquals(List.of(wanted), s.pool(), "the chosen card is taken");
        assertEquals(1, context.bean(DraftService.class).own(id).progress().picks().getFirst().size(), "and kept");
        assertEquals(0, s.chosen());
        // nothing chosen: a computer player's pick
        CountDownLatch again = new CountDownLatch(1);
        Registration second = drafts.follow(id, again::countDown);
        assertTrue(again.await(10, TimeUnit.SECONDS));
        assertEquals(2, drafts.look(id).picks().size());
        // a pick begins the time anew
        s = drafts.look(id);
        assertTrue(drafts.pick(id, 2, s.pack().getFirst()).millis() > 4500);
        page.remove();
        second.remove();
        Thread.sleep(200);
        assertEquals(3, drafts.look(id).picks().size());
    }

    private static void play(LiveGame g) {
        for (int i = 0; i < 100_000 && !g.over() && g.prompt() != null; i++) {
            Prompt p = g.prompt();
            g.answer(p.seq(), p.passId() != null ? p.passId() : p.choices().getFirst().id());
        }
    }

    /** A whole draft of five: the deck by the rules, one game with its recursions, the picks of all when it is over, and another game with the same decks. */
    @Test
    void aWholeDraftWithItsGame() throws Exception {
        String named = context.bean(PlayerService.class).create(new PlayerService.Sheet("Grim", Bot.RULES, null, null, false)).getUuid();
        List<Entry> others = new ArrayList<>(request(5, 3, 0, 9).others());
        others.set(0, new Entry(null, named));
        String id = drafts.start(new Request("Friday", "official:KoT", others, 3, 0, true, 9)).getUuid();
        Seen s = take(id, 33);
        assertEquals(3, s.rules().recursions());
        assertFalse(s.problems().isEmpty(), "an empty deck");
        assertThrows(IllegalArgumentException.class, () -> drafts.play(id, 1, 12));
        List<Integer> pool = s.pool();
        assertThrows(IllegalArgumentException.class, () -> drafts.deck(id, List.of(), Collections.nCopies(12, pool.stream().filter(c -> !s.registry().get(c).traits().crypt()).findFirst().orElseThrow())));
        assertThrows(IllegalArgumentException.class, () -> drafts.deck(id, pool, List.of()), "library cards in the crypt");
        Deck by = drafts.suggestion(id);
        assertEquals(List.of(), drafts.deck(id, by.crypt(), by.library()).problems());
        assertEquals(1, drafts.deck(id, by.crypt(), by.library().subList(1, 15)).problems().size());
        List<Integer> crypt = pool.stream().filter(c -> s.registry().get(c).traits().crypt()).sorted().toList();
        List<Integer> library = pool.stream().filter(c -> !s.registry().get(c).traits().crypt()).sorted().toList();
        assertEquals(List.of(), drafts.deck(id, crypt, library).problems(), "all of it, whatever the groups");

        String game = drafts.play(id, 1, 12).getUuid();
        Tournaments tournaments = context.bean(Tournaments.class);
        Tournaments.Shown shown = tournaments.look(game);
        assertEquals("Friday, game 1", shown.stored().getName());
        assertTrue(shown.sheet().single());
        assertEquals(id, shown.sheet().drafted());
        assertEquals(drafts.look(id).pod().stream().map(Drafts.Neighbour::name).toList(), shown.yours().seats().stream().map(shown.sheet()::name).toList(), "they sit as they drafted");
        Tournaments.Seat seat = tournaments.seat(game);
        LiveGame g = seat.game().playOn();
        play(g);
        seat.save();
        seat.leave();
        for (int i = 0; i < 1000 && tournaments.look(game).stage() != Tournaments.Stage.FINISHED; i++) {
            Thread.sleep(20);
        }
        SavedGame saved = tournaments.game(Tournaments.id(game, 1, 1));
        assertTrue(saved.draft());
        assertEquals(3, saved.recursions());
        assertEquals(library, sorted(saved.decks().get(saved.humans().getFirst()).library()));

        assertTrue(drafts.look(id).open(), "the game is over");
        List<Player> table = drafts.everybody(id).pods().getFirst();
        assertTrue(table.stream().anyMatch(p -> p.name().equals("Grim")));
        table.stream().filter(p -> !p.you()).forEach(p -> assertEquals(List.of(), s.rules().check(p.deck(), p.picks().stream().map(Drafts.Taken::card).toList()), p.name()));
        DraftView view = new DraftView();
        view.show(id);
        String page = all(view).filter(c -> c.getClass().getSimpleName().startsWith("Draft")).map(c -> c.getElement().getTextRecursively()).collect(Collectors.joining());
        assertTrue(page.contains("Friday, game 1") && page.contains("1. ") && page.contains("Grim"), page);
        // as often as they like
        String second = drafts.play(id, 2, 3).getUuid();
        assertEquals(List.of(second, game), drafts.games(id).stream().map(x -> x.stored().getUuid()).toList());
        assertEquals("Friday, tournament 2", tournaments.look(second).stored().getName());
        tournaments.remove(second);
        assertEquals(1, drafts.games(id).size());
        // all of it goes
        drafts.remove(id);
        assertNull(drafts.look(id));
        assertNull(tournaments.look(game));
        assertFalse(Files.exists(context.bean(SavedGames.class).folder().resolve(game)));
    }

    /** More than a table: the pods are the tables of the first round. */
    @Test
    void aDraftOfNineIsATournament() throws Exception {
        String id = begin(9, 2, 0, 5);
        Seen s = take(id, 22);
        Deck by = drafts.suggestion(id);
        drafts.deck(id, by.crypt(), by.library());
        assertThrows(IllegalArgumentException.class, () -> drafts.play(id, 1, 12));
        String game = drafts.play(id, 2, 3).getUuid();
        Tournaments.Shown shown = context.bean(Tournaments.class).look(game);
        List<List<String>> tables = shown.event().tables(1).stream().map(t -> t.seats().stream().map(shown.sheet()::name).toList()).toList();
        assertEquals(2, tables.size());
        assertTrue(tables.contains(s.pod().stream().map(Drafts.Neighbour::name).toList()));
        drafts.remove(id); // while the bots of the other table play
        assertNull(context.bean(TournamentService.class).own(game));
        // four sit at one table and play one game
        String four = begin(4, 2, 0, 5);
        take(four, 22);
        Deck of = drafts.suggestion(four);
        drafts.deck(four, of.crypt(), of.library());
        assertThrows(IllegalArgumentException.class, () -> drafts.play(four, 3, 12));
        String single = drafts.play(four, 1, 12).getUuid();
        assertEquals(4, context.bean(Tournaments.class).look(single).yours().seats().size());
    }

    @Test
    void whatCantBeDrafted() throws Exception {
        for (int players : List.of(3, 6, 7, 11, 21)) {
            assertThrows(IllegalArgumentException.class, () -> begin(players, 1, 0, 1), players + " players");
        }
        assertThrows(IllegalArgumentException.class, () -> begin(5, 0, 0, 1));
        assertThrows(IllegalArgumentException.class, () -> begin(5, 31, 0, 1));
        assertThrows(IllegalArgumentException.class, () -> drafts.start(new Request("x", "official:None", request(5, 1, 0, 1).others(), 1, 0, true, 1)));
        assertThrows(IllegalArgumentException.class, () -> drafts.start(new Request(" ", "official:KoT", request(5, 1, 0, 1).others(), 1, 0, true, 1)));
        for (Bot b : new Bot[]{null, Bot.CLAUDE}) {
            assertThrows(IllegalArgumentException.class, () -> drafts.start(new Request("x", "official:KoT", Collections.nCopies(4, new Entry(b, null)), 1, 0, true, 1)));
        }
        for (int i = 0; i < Drafts.MOST_OPEN; i++) {
            begin(4, 1, 0, i + 1);
        }
        assertThrows(IllegalArgumentException.class, () -> begin(4, 1, 0, 1), "enough open ones");
    }

    /** Another user knows nothing of it, and has drafts of their own. */
    @Test
    void whoSeesWhat() throws Exception {
        String hers = begin(5, 1, 0, 1);
        take(hers, 11);
        context.as(bob);
        assertNull(drafts.look(hers));
        assertEquals(List.of(), drafts.own());
        List<org.junit.jupiter.api.function.Executable> none = List.of(() -> drafts.pick(hers, 0, 1), () -> drafts.choose(hers, 1), () -> drafts.deck(hers, List.of(), List.of()), () -> drafts.suggestion(hers),
                () -> drafts.play(hers, 1, 12), () -> drafts.games(hers), () -> drafts.open(hers), () -> drafts.everybody(hers), () -> drafts.models(hers), () -> drafts.follow(hers, () -> { }), () -> drafts.remove(hers));
        none.forEach(x -> assertThrows(IllegalArgumentException.class, x));
        DraftView view = new DraftView();
        view.show(hers);
        assertTrue(view.getElement().getTextRecursively().contains("There is no such draft"));
        String his = begin(5, 1, 0, 1);
        take(his, 1);
        assertEquals(1, drafts.own().getFirst().picked());
        assertTrue(new ProductsView().getElement().getTextRecursively().contains("Your drafts to be carried on"));
        context.as(anna);
        assertNull(drafts.look(his));
        assertNotNull(drafts.look(hers).deck());
        assertTrue(new DraftsView().getElement().getTextRecursively().contains("Drafted: decks and games"));
        assertFalse(new ProductsView().getElement().getTextRecursively().contains("Your drafts to be carried on"));
        assertNotEquals(hers, his);
        NewDraftView make = new NewDraftView();
        make.choose("official:SW");
        assertTrue(make.getElement().getTextRecursively().contains("at least 7 crypt and 35 library cards; once in a game"), make.getElement().getTextRecursively());
    }
}
