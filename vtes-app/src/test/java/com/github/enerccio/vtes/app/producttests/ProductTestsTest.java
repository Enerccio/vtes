package com.github.enerccio.vtes.app.producttests;

import com.github.enerccio.llm.commons.domain.security.model.User;
import com.github.enerccio.llm.commons.domain.security.service.UserService;
import com.github.enerccio.vtes.app.cards.CustomCards;
import com.github.enerccio.vtes.app.decks.AppContext;
import com.github.enerccio.vtes.app.producttests.ProductTests.Request;
import com.github.enerccio.vtes.app.producttests.ProductTests.Shown;
import com.github.enerccio.vtes.app.products.Contents;
import com.github.enerccio.vtes.app.products.ProductService;
import com.github.enerccio.vtes.app.replay.ReplayService;
import com.github.enerccio.vtes.app.replay.SavedGame;
import com.github.enerccio.vtes.app.replay.SavedGames;
import com.github.enerccio.vtes.app.ui.decks.ProductTestView;
import com.github.enerccio.vtes.bots.DeckTrial;
import com.github.enerccio.vtes.bots.draft.ProductReport;
import com.github.enerccio.vtes.bots.draft.ProductRuns;
import com.github.enerccio.vtes.bots.event.Event;
import com.github.enerccio.vtes.engine.draft.ProductPlan;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.html.Anchor;
import com.vaadin.flow.component.tabs.TabSheet;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The tests of products in the app's own Spring context: played in the background, stopped, carried on, over a restart, and whose they are. */
class ProductTestsTest {

    private static final String SET = "official:SW";

    @TempDir
    Path data;

    private AppContext context;
    private ProductTests tests;
    private ProductTestService service;
    private RunFiles files;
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
        tests = context.bean(ProductTests.class);
        service = context.bean(ProductTestService.class);
        files = context.bean(RunFiles.class);
    }

    @AfterEach
    void stop() {
        context.close();
    }

    private User user(String login) throws Exception {
        User u = new User();
        u.setLogin(login);
        u.setAdmin(login.equals("anna"));
        return context.bean(UserService.class).create(u, "a-Test-password-1");
    }

    private static Request request(String product, int runs, long seed) {
        return new Request(product, runs, new ProductRuns.Setup(5, 4, 2, 6, true, DeckTrial.Bot.RULES, seed));
    }

    private Shown until(String uuid, StoredProductTest.State state) throws Exception {
        for (int i = 0; i < 2400; i++) {
            Shown s = tests.look(uuid);
            if (s.stored().getState() == state && !s.playing()) {
                return s;
            }
            Thread.sleep(25);
        }
        throw new AssertionError("still " + tests.look(uuid));
    }

    private Shown until(String uuid, int done) throws Exception {
        for (int i = 0; i < 2400; i++) {
            Shown s = tests.look(uuid);
            if (s.done() >= done) {
                return s;
            }
            Thread.sleep(10);
        }
        throw new AssertionError("still " + tests.look(uuid));
    }

    private static Stream<Component> all(Component of) {
        return Stream.concat(Stream.of(of), of.getChildren().flatMap(ProductTestsTest::all));
    }

    private static Component shown(TabSheet tabs) {
        return tabs.getComponent(tabs.getSelectedTab());
    }

    private static String text(TabSheet tabs) {
        return shown(tabs).getElement().getTextRecursively();
    }

    /** Played to the end; a game of it is replayed though it was not kept; the pages show it; the same settings give the same report; it is removed with its file. */
    @Test
    void playedToTheEnd() throws Exception {
        String id = tests.start(request(SET, 4, 1)).getUuid();
        Shown s = until(id, StoredProductTest.State.FINISHED);
        ProductReport r = s.report();
        assertEquals(4, r.runs());
        assertEquals(8, r.whole().games());
        assertEquals(4 * 5 * 4 * 11, r.cards().stream().mapToInt(ProductReport.CardLine::opened).sum(), "every card is counted");
        assertEquals(4 * 5 * (4 + 20), r.cards().stream().mapToInt(ProductReport.CardLine::decked).sum(), "decks of 4 crypt and 20 library cards");
        assertEquals(2, r.whole().recursions());
        assertTrue(Files.size(files.folder().resolve(id + ".runs.gz")) < 40_000, "small: " + Files.size(files.folder().resolve(id + ".runs.gz")));
        assertEquals(List.of(), context.bean(SavedGames.class).list());
        assertFalse(Files.exists(context.bean(SavedGames.class).folder()), "no game is kept");

        var kept = tests.runs(id);
        for (Event.Result x : kept.runs().get(2).results()) {
            SavedGame g = tests.game(ProductTests.id(id, 2, x.round(), x.table()));
            assertEquals(2, g.recursions());
            assertTrue(g.draft());
            var replay = context.bean(ReplayService.class).replay(g, context.bean(CustomCards.class).of(g.cards()));
            assertEquals(g.answers(), replay.answers());
            assertTrue(replay.result().contains("turn " + x.turns()), replay.result() + " / " + x);
        }
        assertThrows(IllegalArgumentException.class, () -> tests.game(ProductTests.id(id, 5, 1, 1)));
        assertThrows(IllegalArgumentException.class, () -> tests.game(ProductTests.id(id, 2, 1, 2)));

        String again = tests.start(request(SET, 4, 1)).getUuid();
        assertEquals(r, until(again, StoredProductTest.State.FINISHED).report(), "whatever threads played it");
        String other = tests.start(request(SET, 4, 2)).getUuid();
        assertFalse(r.equals(until(other, StoredProductTest.State.FINISHED).report()));

        ProductTestView view = new ProductTestView();
        view.show(id);
        TabSheet tabs = (TabSheet) all(view).filter(TabSheet.class::isInstance).findFirst().orElseThrow();
        assertTrue(text(tabs).contains("rounds of the table in a game"), text(tabs));
        tabs.setSelectedIndex(3);
        assertEquals(2, all(shown(tabs)).filter(c -> c instanceof Anchor a && a.getHref().startsWith("replay?game=" + id + "/d1-")).count());
        tabs.setSelectedIndex(4);
        assertTrue(text(tabs).contains("Decks short of cards they can play"));
        assertEquals(List.of(other, again, id), tests.of(SET).stream().map(x -> x.stored().getUuid()).toList());

        tests.remove(id);
        assertNull(tests.look(id));
        assertFalse(files.there(id));
        // more drafts of one that is over
        tests.carryOn(again, 6);
        Shown more = until(again, StoredProductTest.State.FINISHED);
        assertEquals(6, more.report().runs());
        assertEquals(6, more.stored().getRuns());
    }

    /** Stopped in the middle and carried on, over a restart of the app too, it finds what it would have found at once. */
    @Test
    void stoppedCarriedOnAndRestarted() throws Exception {
        String id = tests.start(request(SET, 14, 3)).getUuid();
        until(id, 2);
        tests.stop(id);
        Shown s = until(id, StoredProductTest.State.STOPPED);
        assertTrue(s.done() >= 2 && s.done() <= 14, "" + s.done());
        for (int i = 0; ; i++) {
            try {
                tests.carryOn(id, 0);
                break;
            } catch (IllegalArgumentException e) { // it is just being stopped
                assertTrue(i < 400, e.getMessage());
                Thread.sleep(25);
            }
        }
        until(id, Math.min(14, s.done() + 1));
        context.close();
        Path file = data.resolve("product-tests").resolve(id + ".runs.gz");
        assertTrue(Files.exists(file), "" + file);
        Files.write(file, new byte[]{31, -117, 8, 0, 1, 2}, StandardOpenOption.APPEND); // as if the app had died while it wrote
        Files.write(file.resolveSibling("gone.runs.gz"), new byte[3]);
        open();
        context.as(anna);
        Shown end = until(id, StoredProductTest.State.FINISHED);
        assertEquals(14, end.report().runs());
        assertFalse(files.there("gone"), "the file of a test that is no more");
        assertEquals(IntStream.rangeClosed(1, 14).boxed().toList(), List.copyOf(tests.runs(id).runs().keySet()));
        String whole = tests.start(request(SET, 14, 3)).getUuid();
        assertEquals(until(whole, StoredProductTest.State.FINISHED).report(), end.report());
    }

    /** Bob tests what Anna shares; each sees their own tests only, also when the product is gone. */
    @Test
    void twoUsers() throws Exception {
        ProductService products = context.bean(ProductService.class);
        Map<Integer, Integer> cards = new java.util.TreeMap<>();
        context.bean(com.github.enerccio.vtes.app.products.Products.class).product(SET).expected(1).keySet().forEach(c -> cards.put(c, 2));
        String cube = products.create("Anna's cube", null, Contents.of(ProductPlan.cube(cards, 11))).getUuid();
        context.as(bob);
        assertThrows(IllegalArgumentException.class, () -> tests.start(request(cube, 1, 1)), "not shared");
        context.as(anna);
        products.share(cube, true);
        String hers = tests.start(request(cube, 2, 1)).getUuid();
        context.as(bob);
        String his = tests.start(request(cube, 2, 1)).getUuid();
        until(his, StoredProductTest.State.FINISHED);
        assertEquals(List.of(his), tests.of(cube).stream().map(x -> x.stored().getUuid()).toList());
        assertNull(tests.look(hers));
        assertThrows(IllegalArgumentException.class, () -> tests.stop(hers));
        assertThrows(IllegalArgumentException.class, () -> tests.remove(hers));
        assertThrows(IllegalArgumentException.class, () -> tests.runs(hers));
        assertThrows(IllegalArgumentException.class, () -> tests.game(ProductTests.id(hers, 1, 1, 1)));
        ProductTestView view = new ProductTestView();
        view.show(hers);
        assertTrue(view.getElement().getTextRecursively().contains("No such test"));
        context.as(anna);
        assertEquals(2, until(hers, StoredProductTest.State.FINISHED).report().runs());
        products.trash(cube, true);
        context.as(bob);
        assertEquals("Anna's cube", tests.look(his).stored().getName());
        tests.game(ProductTests.id(his, 1, 1, 1)); // the test has its cards
        assertThrows(IllegalArgumentException.class, () -> tests.start(request(cube, 1, 1)));
    }

    @Test
    void whatCantBeTested() {
        assertThrows(IllegalArgumentException.class, () -> tests.start(request("official:none", 1, 1)));
        assertThrows(IllegalArgumentException.class, () -> tests.start(request(SET, 0, 1)));
        assertThrows(IllegalArgumentException.class, () -> tests.start(request(SET, ProductTests.MOST_RUNS + 1, 1)));
        assertThrows(IllegalArgumentException.class, () -> tests.start(new Request(SET, 1, new ProductRuns.Setup(6, 4, 2, 6, true, DeckTrial.Bot.RULES, 1))));
        assertThrows(IllegalArgumentException.class, () -> tests.start(new Request(SET, 1, new ProductRuns.Setup(5, 0, 2, 6, true, DeckTrial.Bot.RULES, 1))));
    }
}
