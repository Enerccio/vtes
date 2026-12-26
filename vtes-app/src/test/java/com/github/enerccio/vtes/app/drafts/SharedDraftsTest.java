package com.github.enerccio.vtes.app.drafts;

import com.github.enerccio.llm.commons.domain.security.model.User;
import com.github.enerccio.llm.commons.domain.security.service.UserService;
import com.github.enerccio.vtes.app.cards.CustomCardService;
import com.github.enerccio.vtes.app.cards.Skeleton;
import com.github.enerccio.vtes.app.decks.AppContext;
import com.github.enerccio.vtes.app.drafts.Drafts.Entry;
import com.github.enerccio.vtes.app.drafts.Drafts.Listed;
import com.github.enerccio.vtes.app.drafts.Drafts.Person;
import com.github.enerccio.vtes.app.drafts.Drafts.Player;
import com.github.enerccio.vtes.app.drafts.Drafts.Request;
import com.github.enerccio.vtes.app.drafts.Drafts.Seen;
import com.github.enerccio.vtes.app.drafts.Drafts.Table;
import com.github.enerccio.vtes.app.play.LiveGame;
import com.github.enerccio.vtes.app.play.Prompt;
import com.github.enerccio.vtes.app.play.SharedGame.Times;
import com.github.enerccio.vtes.app.play.TestStage;
import com.github.enerccio.vtes.app.players.PlayerService;
import com.github.enerccio.vtes.app.products.Contents;
import com.github.enerccio.vtes.app.products.ProductService;
import com.github.enerccio.vtes.app.products.Products;
import com.github.enerccio.vtes.app.replay.Bot;
import com.github.enerccio.vtes.app.tables.Tables;
import com.github.enerccio.vtes.app.tables.TestTables;
import com.github.enerccio.vtes.app.tournaments.TournamentService;
import com.github.enerccio.vtes.app.tournaments.Tournaments;
import com.github.enerccio.vtes.app.ui.decks.DraftView;
import com.github.enerccio.vtes.app.ui.decks.DraftsView;
import com.github.enerccio.vtes.app.ui.decks.JoinDraftView;
import com.github.enerccio.vtes.app.ui.decks.NewDraftView;
import com.github.enerccio.vtes.engine.Deck;
import com.github.enerccio.vtes.engine.draft.ProductPlan;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.html.Image;
import com.vaadin.flow.component.tabs.TabSheet;
import com.vaadin.flow.shared.Registration;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.CopyOnWriteArrayList;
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

/** Several users in one draft: how they come together, what each is told, picks at the same moment, somebody who is not there, their decks and games. Each thread is a session of its own. */
class SharedDraftsTest {

    @TempDir
    Path data;

    private AppContext context;
    private Drafts drafts;
    private User anna;
    private User bob;
    private User cyril;
    private User dora;
    /** Held here: the current page is known only weakly. */
    private UI ui;

    @BeforeEach
    void start() throws Exception {
        open();
        anna = user("anna");
        context.as(anna);
        bob = user("bob");
        cyril = user("cyril");
        dora = user("dora");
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

    private static Request request(int bots, int each, int seconds) {
        return new Request("Together", "official:KoT", Collections.nCopies(bots, new Entry(Bot.RULES, null)), each, seconds, true, 1);
    }

    /** Anna's draft of five, with these other people; begun. */
    private String begun(int each, int seconds, User... others) throws Exception {
        context.as(anna);
        String id = drafts.gather(request(4 - others.length, each, seconds), others.length + 1, Bot.RULES).getUuid();
        String token = drafts.table(id).token();
        for (User u : others) {
            context.as(u);
            assertEquals(id, drafts.join(token));
        }
        context.as(anna);
        drafts.begin(id);
        return id;
    }

    private Seen look(User u, String id) throws Exception {
        context.as(u);
        return drafts.look(id);
    }

    /** Everybody picks what lies in front of them, until all is taken. */
    private void drafted(String id, User... people) throws Exception {
        for (boolean more = true; more; ) {
            more = false;
            for (User u : people) {
                Seen s = look(u, id);
                if (!s.over() && !s.pack().isEmpty()) {
                    boolean crypt = s.picks().size() % 3 == 0;
                    drafts.pick(id, s.picks().size(), s.pack().stream().filter(c -> s.registry().get(c).traits().crypt() == crypt).findFirst().orElse(s.pack().getFirst()));
                    more = true;
                }
            }
        }
    }

    private void ready(String id, User u) throws Exception {
        context.as(u);
        Deck d = drafts.suggestion(id);
        assertFalse(drafts.deck(id, d.crypt(), d.library()).ready());
        assertTrue(drafts.ready(id, true).ready());
    }

    private static void refused(Executable... all) {
        for (Executable e : all) {
            assertThrows(IllegalArgumentException.class, e);
        }
    }

    /** With what stands behind the tabs. */
    private static Stream<Component> all(Component of) {
        Stream<Component> in = of instanceof TabSheet t ? IntStream.range(0, t.getTabCount()).mapToObj(i -> t.getComponent(t.getTabAt(i))) : of.getChildren();
        return Stream.concat(Stream.of(of), in.flatMap(SharedDraftsTest::all));
    }

    private static String text(Component of) {
        return of.getElement().getTextRecursively();
    }

    // ---- sitting down -----------------------------------------------------------------------------------------------

    @Test
    void peopleSitDown() throws Exception {
        context.as(anna);
        String id = drafts.gather(request(2, 1, 0), 3, Bot.SEARCH).getUuid();
        Table t = drafts.table(id);
        String token = t.token();
        assertEquals(32, token.length());
        assertEquals(List.of("anna"), t.people().stream().map(Drafts.Sitter::name).toList());
        assertNull(drafts.look(id), "there is nothing to be seen of it yet");
        StoredDraft kept = context.bean(DraftService.class).own(id);
        assertEquals(StoredDraft.State.GATHERING, kept.getState());
        assertNotNull(kept.plan(), "and nothing is opened that could be read");
        refused(() -> drafts.pick(id, 0, 1), () -> drafts.leave(id), () -> drafts.takeOff(id, anna.getId()), () -> drafts.gather(request(4, 1, 0), 1, Bot.RULES), () -> drafts.gather(request(3, 1, 0), 3, Bot.RULES),
                () -> drafts.gather(request(2, 1, 0), 3, Bot.CLAUDE), () -> drafts.open(id), () -> drafts.giveUp(id));

        int[] told = new int[1];
        context.as(bob);
        assertNull(drafts.table(id), "the uuid alone opens nothing");
        refused(() -> drafts.follow(id, () -> { }), () -> drafts.begin(id), () -> drafts.link(id, true), () -> drafts.remove(id), () -> drafts.join("x"), () -> drafts.join(token.toLowerCase()));
        Table his = drafts.invited(token);
        assertFalse(his.sits());
        assertNull(his.token(), "the link is the host's to give");
        assertEquals("anna", his.host());
        JoinDraftView join = new JoinDraftView();
        join.show(token);
        assertTrue(text(join).contains("Take a seat") && text(join).contains("1 of 3 seats"), text(join));
        Registration caller = drafts.call(token, () -> told[0]++);
        assertEquals(id, drafts.join(token));
        assertEquals(id, drafts.join(token), "again changes nothing");
        assertEquals(1, told[0]);
        assertEquals(2, drafts.table(id).people().size());
        DraftView view = new DraftView();
        view.show(id);
        assertTrue(text(view).contains("bob (you)") && text(view).contains("Leave") && !text(view).contains("Take off") && !text(view).contains("Open the boosters"), text(view));
        refused(() -> drafts.begin(id), () -> drafts.link(id, false), () -> drafts.takeOff(id, anna.getId()), () -> drafts.remove(id));
        Listed listed = drafts.own().getFirst();
        assertEquals("anna", listed.host());
        assertEquals(2, listed.people());
        assertTrue(text(new DraftsView()).contains("made by anna"));

        context.as(cyril);
        drafts.join(token);
        context.as(dora);
        assertEquals("All seats are taken.", assertThrows(IllegalArgumentException.class, () -> drafts.join(token)).getMessage());
        context.as(cyril);
        drafts.leave(id);
        assertNull(drafts.table(id));
        assertEquals(List.of(), drafts.own());
        context.as(dora);
        drafts.join(token);

        context.as(anna);
        drafts.takeOff(id, dora.getId());
        context.as(dora);
        assertNull(drafts.table(id));
        refused(() -> drafts.join(token));
        context.as(anna);
        drafts.link(id, false);
        assertNull(drafts.table(id).token());
        context.as(cyril);
        assertNull(drafts.invited(token));
        refused(() -> drafts.join(token));
        context.as(anna);
        drafts.link(id, true);
        String fresh = drafts.table(id).token();
        assertNotEquals(token, fresh);
        context.as(dora);
        refused(() -> drafts.join(token));
        drafts.join(fresh);

        // over a restart
        context.close();
        open();
        context.as(anna);
        assertEquals(List.of("anna", "bob", "dora"), drafts.table(id).people().stream().map(Drafts.Sitter::name).toList());
        drafts.begin(id);
        assertNull(drafts.table(id));
        Seen s = drafts.look(id);
        assertEquals(List.of("anna", "bob", "dora"), s.people().stream().map(Person::name).toList());
        assertEquals(5, s.players());
        refused(() -> drafts.begin(id), () -> drafts.link(id, true), () -> drafts.takeOff(id, bob.getId()));
        context.as(cyril);
        assertNull(drafts.invited(fresh), "it has begun");
        assertNull(drafts.look(id));
        refused(() -> drafts.join(fresh), () -> drafts.pick(id, 0, 1));
        context.as(bob);
        assertEquals(id, drafts.join(fresh), "it leads who sits in it back");
        caller.remove();

        // nobody came: a draft of one
        context.as(anna);
        String alone = drafts.gather(request(1, 1, 0), 4, Bot.LOOKAHEAD).getUuid();
        drafts.begin(alone);
        assertEquals(List.of(), drafts.look(alone).people());
        assertEquals(1, drafts.look(alone).pod().stream().filter(Drafts.Neighbour::you).count());
        NewDraftView make = new NewDraftView();
        assertTrue(text(make).contains("Open the boosters"));
    }

    @Test
    void manyWantTheLastSeat() throws Exception {
        context.as(anna);
        String id = drafts.gather(request(3, 1, 0), 2, Bot.RULES).getUuid();
        String token = drafts.table(id).token();
        CountDownLatch go = new CountDownLatch(1);
        ConcurrentLinkedQueue<String> in = new ConcurrentLinkedQueue<>();
        List<Thread> all = new ArrayList<>();
        for (User u : List.of(bob, cyril, dora)) {
            all.add(Thread.ofPlatform().start(() -> {
                context.as(u);
                try {
                    go.await();
                    drafts.join(token);
                    in.add(u.getLogin());
                } catch (Exception e) {
                    // too late
                }
            }));
        }
        go.countDown();
        for (Thread t : all) {
            t.join();
        }
        assertEquals(1, in.size());
        assertEquals(List.of("anna", in.peek()), drafts.table(id).people().stream().map(Drafts.Sitter::name).toList());
    }

    // ---- picking ----------------------------------------------------------------------------------------------------

    /** At every step each of three is told only what lay in front of them, and so is their page. */
    @Test
    void nobodySeesTheOthersCards() throws Exception {
        String id = begun(2, 0, bob, cyril);
        Map<User, DraftView> pages = new HashMap<>();
        Map<User, Set<Integer>> known = new HashMap<>();
        for (User u : List.of(anna, bob, cyril)) {
            context.as(u);
            DraftView v = new DraftView();
            v.show(id);
            pages.put(u, v);
            known.put(u, new TreeSet<>());
        }
        int waits = 0;
        for (int i = 0; i < 1000; i++) {
            boolean more = false;
            for (User u : List.of(anna, bob, cyril)) {
                Seen s = look(u, id);
                if (s.over()) {
                    continue;
                }
                known.get(u).addAll(s.pack());
                s.picks().forEach(t -> assertTrue(known.get(u).containsAll(t.pack())));
                pages.get(u).show(id);
                Set<Integer> shown = all(pages.get(u)).filter(Image.class::isInstance).map(x -> Integer.valueOf(((Image) x).getSrc().replaceAll("\\D", ""))).collect(Collectors.toCollection(TreeSet::new));
                assertTrue(known.get(u).containsAll(shown) && shown.containsAll(s.pack()));
                refused(() -> drafts.everybody(id), () -> drafts.open(id), () -> drafts.suggestion(id), () -> drafts.ready(id, true), () -> drafts.play(id, 1, 12), () -> drafts.deck(id, List.of(), List.of()));
                if (s.pack().isEmpty()) {
                    waits++;
                    assertFalse(s.waited().isEmpty());
                    assertTrue(text(pages.get(u)).contains(s.waited().getFirst()), "it says who is waited for");
                    assertEquals(s.picks().size(), drafts.pick(id, s.picks().size(), 1).picks().size());
                } else if (i % (u == cyril ? 3 : 1) == 0) { // one of them is slow
                    drafts.pick(id, s.picks().size(), s.pack().getLast());
                }
                more = true;
            }
            if (!more) {
                break;
            }
        }
        assertTrue(waits > 0);
        for (User u : List.of(anna, bob, cyril)) {
            Seen s = look(u, id);
            assertEquals(22, s.picks().size());
            assertEquals(List.of(), s.deck().crypt());
            refused(() -> drafts.everybody(id), () -> drafts.open(id));
        }
    }

    /** Two click at the same moment, each twice and in two tabs: it comes to the same as one after the other, and what is kept is what is seen. */
    @Test
    void picksAtTheSameMoment() throws Exception {
        String id = begun(3, 0, bob, cyril);
        ConcurrentLinkedQueue<Throwable> failed = new ConcurrentLinkedQueue<>();
        List<Thread> all = new ArrayList<>();
        for (User u : List.of(anna, bob, cyril, anna, bob, cyril)) {
            all.add(Thread.ofPlatform().start(() -> {
                context.as(u);
                try {
                    Registration page = drafts.follow(id, () -> { });
                    for (Seen s = drafts.look(id); !s.over(); s = drafts.look(id)) {
                        if (!s.pack().isEmpty()) {
                            int n = s.picks().size();
                            int card = s.pack().getFirst();
                            assertTrue(drafts.pick(id, n, card).picks().size() > n);
                            assertTrue(drafts.pick(id, n, card).picks().size() > n);
                        }
                    }
                    page.remove();
                } catch (Throwable e) {
                    failed.add(e);
                }
            }));
        }
        for (Thread t : all) {
            t.join(60_000);
        }
        assertEquals(List.of(), List.copyOf(failed));
        context.as(anna);
        StoredDraft kept = context.bean(DraftService.class).own(id);
        assertEquals(StoredDraft.State.DRAFTED, kept.getState());
        List<List<Integer>> picks = kept.progress().picks();
        assertEquals(List.of(33, 33, 33, 33, 33), picks.stream().map(List::size).toList());
        Map<Integer, Integer> opened = new TreeMap<>();
        kept.sheet().boosters().forEach(s -> s.forEach(b -> b.forEach(c -> opened.merge(c, 1, Integer::sum))));
        Map<Integer, Integer> taken = new TreeMap<>();
        picks.forEach(p -> p.forEach(c -> taken.merge(c, 1, Integer::sum)));
        assertEquals(opened, taken, "every card once");
        for (User u : List.of(anna, bob, cyril)) {
            Seen s = look(u, id);
            assertEquals(picks.get(kept.sheet().seat(u.getId())), s.pool());
        }
    }

    /** With a limit the draft goes on without Bob while anybody is there, and stands still when nobody is; after a restart the time begins anew. */
    @Test
    void theTimeOfSomebodyWhoIsNotThere() throws Exception {
        String id = begun(1, 5, bob);
        assertEquals(5000, look(bob, id).millis());
        Thread.sleep(200);
        assertEquals(5000, look(bob, id).millis(), "nobody is there");
        context.as(anna);
        CountDownLatch told = new CountDownLatch(1);
        Registration page = drafts.follow(id, () -> {
            if (drafts0(id, bob) > 0) {
                told.countDown();
            }
        });
        int wanted = look(bob, id).pack().getLast();
        drafts.choose(id, wanted);
        context.as(anna);
        drafts.pick(id, 0, drafts.look(id).pack().getFirst());
        assertTrue(told.await(9, TimeUnit.SECONDS));
        assertEquals(wanted, look(bob, id).pool().getFirst(), "what he had his eye on");
        page.remove();
        context.close();
        open();
        Seen s = look(bob, id);
        assertTrue(!s.picks().isEmpty());
        assertEquals(s.pack().isEmpty() ? -1 : 5000, s.millis());
        context.as(anna);
        CountDownLatch over = new CountDownLatch(3);
        drafts.follow(id, over::countDown); // nobody picks: the clock does, for both
        assertTrue(over.await(20, TimeUnit.SECONDS));
    }

    /** How many cards somebody has, as it was kept. */
    private int drafts0(String id, User u) {
        try {
            StoredDraft d = context.bean(DraftService.class).any(id);
            return d.progress().picks().get(d.sheet().seat(u.getId())).size();
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    @Test
    void aBotTakesASeat() throws Exception {
        String id = begun(1, 0, bob, cyril);
        drafts.warnedPick = 400;
        int his = look(bob, id).people().get(1).seat();
        refused(() -> drafts.warn(id, 0));
        context.as(anna);
        refused(() -> drafts.warn(id, drafts.look(id).people().getFirst().seat()), () -> drafts.warn(id, 4), () -> drafts.warn(id, 9), () -> drafts.warn(id, -1));
        // he answers
        drafts.warn(id, his);
        drafts.warn(id, his);
        Person p = look(bob, id).people().get(1);
        assertTrue(p.warned() >= 0 && p.warned() <= 400);
        DraftView view = new DraftView();
        view.show(id);
        assertTrue(text(view).contains("I am here"));
        drafts.here(id);
        Thread.sleep(600);
        assertNotNull(look(bob, id));
        // a card is an answer too
        context.as(anna);
        drafts.warn(id, his);
        Seen s = look(bob, id);
        drafts.pick(id, 0, s.pack().getFirst());
        Thread.sleep(600);
        assertNotNull(look(bob, id));
        // he does not
        for (User u : List.of(anna, cyril)) {
            s = look(u, id);
            drafts.pick(id, 0, s.pack().getFirst());
        }
        context.as(anna);
        drafts.warn(id, his);
        for (int i = 0; i < 100 && look(bob, id) != null; i++) {
            Thread.sleep(20);
        }
        assertNull(look(bob, id));
        assertEquals(List.of(), drafts.own());
        refused(() -> drafts.pick(id, 1, 1), () -> drafts.here(id), () -> drafts.giveUp(id));
        s = look(anna, id);
        assertEquals(List.of("anna", "cyril"), s.people().stream().map(Person::name).toList());
        assertTrue(s.pod().stream().anyMatch(n -> n.name().equals("bob (bot)")));
        // the host goes: the next one is it
        assertTrue(s.host());
        drafts.giveUp(id);
        assertNull(drafts.look(id));
        refused(() -> drafts.remove(id));
        s = look(cyril, id);
        assertTrue(s.host());
        assertEquals(cyril.getId(), context.bean(DraftService.class).any(id).getOwner().getId());
        refused(() -> drafts.giveUp(id));
        // it goes on with him alone, also after a restart
        context.close();
        open();
        drafted(id, cyril);
        ready(id, cyril);
        assertEquals(3 + 1, drafts.look(id).pod().stream().filter(n -> !n.you()).count());
        assertNotNull(drafts.play(id, 1, 12));
        drafts.remove(id);
        assertNull(drafts.look(id));
    }

    // ---- decks and games ----------------------------------------------------------------------------------------------

    private static void play(LiveGame g) {
        for (int i = 0; i < 100_000 && !g.over() && g.prompt() != null; i++) {
            Prompt p = g.prompt();
            g.answer(p.seq(), p.passId() != null ? p.passId() : p.choices().getFirst().id());
        }
    }

    @Test
    void decksAndGames() throws Exception {
        context.as(anna);
        String grim = context.bean(PlayerService.class).create(new PlayerService.Sheet("Grim", Bot.RULES, null, null, false)).getUuid();
        List<Entry> others = new ArrayList<>(request(3, 3, 0).others());
        others.set(0, new Entry(null, grim));
        String id = drafts.gather(new Request("Friday", "official:KoT", others, 3, 0, true, 1), 2, Bot.RULES).getUuid();
        String token = drafts.table(id).token();
        context.as(bob);
        drafts.join(token);
        context.as(anna);
        drafts.begin(id);
        drafted(id, anna, bob);

        context.as(anna);
        refused(() -> drafts.ready(id, true), () -> drafts.play(id, 1, 12), () -> drafts.open(id));
        ready(id, anna);
        refused(() -> drafts.play(id, 1, 12), () -> drafts.open(id));
        Seen s = look(bob, id);
        assertEquals(List.of(true, false), s.people().stream().map(Person::ready).toList());
        refused(() -> drafts.play(id, 1, 12), () -> drafts.everybody(id));
        ready(id, bob);
        // until somebody plays a deck can be changed, and is not ready then
        Deck d = drafts.look(id).deck();
        assertFalse(drafts.deck(id, d.crypt(), d.library().subList(1, d.library().size())).ready());
        context.as(anna);
        refused(() -> drafts.play(id, 1, 12));
        ready(id, bob);
        refused(() -> drafts.open(id));

        // anna plays: from then on nobody can build against what she may tell them, nor she against what she sees
        context.as(anna);
        String game = drafts.play(id, 1, 12).getUuid();
        Tournaments tournaments = context.bean(Tournaments.class);
        Tournaments.Shown shown = tournaments.look(game);
        assertEquals("Friday, game 1", shown.stored().getName());
        assertEquals(Bot.RULES, shown.sheet().players().get(1).bot(), "a bot plays bob's deck");
        assertEquals(grim, shown.sheet().players().get(2).named());
        assertEquals(drafts.look(id).pod().stream().map(Drafts.Neighbour::name).toList(), shown.yours().seats().stream().map(shown.sheet()::name).toList());
        for (User u : List.of(anna, bob)) {
            s = look(u, id);
            assertTrue(s.fixed() && !s.open());
            Deck of = s.deck();
            refused(() -> drafts.deck(id, of.crypt(), of.library()), () -> drafts.ready(id, false), () -> drafts.ready(id, true), () -> drafts.everybody(id));
        }
        assertEquals(List.of(), drafts.games(id), "hers are hers");
        assertNull(tournaments.look(game));
        assertEquals(List.of(), drafts.models(id));
        String second = drafts.play(id, 1, 12).getUuid();
        shown = tournaments.look(second);
        assertEquals("Friday, game 1", shown.stored().getName());
        assertEquals(1, shown.sheet().person());
        assertNull(shown.sheet().players().get(2).named(), "anna's player is hers");
        assertEquals("Grim", shown.sheet().players().get(2).name());

        context.as(anna);
        Tournaments.Seat seat = tournaments.seat(game);
        LiveGame g = seat.game().playOn();
        play(g);
        seat.save();
        seat.leave();
        for (int i = 0; i < 1000 && tournaments.look(game).stage() != Tournaments.Stage.FINISHED; i++) {
            Thread.sleep(20);
        }
        // her game is over: all is shown to both
        s = look(bob, id);
        assertTrue(s.open() && !s.fixed());
        List<Player> table = drafts.everybody(id).pods().getFirst();
        assertEquals(1, table.stream().filter(Player::you).count());
        assertEquals("bob", table.stream().filter(Player::you).findFirst().orElseThrow().name());
        DraftView view = new DraftView();
        view.show(id);
        assertFalse(all(view).filter(c -> c.getClass().getSimpleName().startsWith("Draft")).map(SharedDraftsTest::text).anyMatch(x -> x.contains("Show it now")));

        // bob changes his: anna plays against the one that was ready until he says so
        Deck was = s.deck();
        Seen changed = drafts.deck(id, was.crypt(), was.library().subList(0, was.library().size() - 1));
        assertFalse(changed.ready());
        refused(() -> drafts.ready(id, false));
        context.as(anna);
        String third = drafts.play(id, 1, 12).getUuid();
        assertEquals("Friday, game 2", tournaments.look(third).stored().getName());
        assertEquals(was, tournaments.look(third).sheet().players().get(1).deck());

        // the draft goes, and hers with it; his game stays
        assertEquals(2, drafts.games(id).size());
        drafts.remove(id);
        assertNull(tournaments.look(game));
        context.as(bob);
        assertNull(drafts.look(id));
        assertNotNull(tournaments.look(second));
        assertNotNull(tournaments.seat(second).game());
    }

    /** One plays with the people of the draft at the table that is held for them, whoever is asked; the time of the table goes on when nobody is. */
    private void together(String game, List<TestStage> stages, User... people) throws Exception {
        Tournaments tournaments = context.bean(Tournaments.class);
        Tables tables = context.bean(Tables.class);
        Map<String, Registration> pages = new HashMap<>();
        long end = System.nanoTime() + 120_000_000_000L;
        while (System.nanoTime() < end) {
            boolean moved = false;
            for (User u : people) {
                context.as(u);
                Tournaments.Shown s = tournaments.look(game);
                if (s.stage() == Tournaments.Stage.FINISHED) {
                    return;
                }
                if (s.event().chooser() >= 0 && s.event().chooser() == s.you()) {
                    tournaments.choose(game, s.event().places().getFirst());
                }
                if (s.table() == null) {
                    continue;
                }
                if (!pages.containsKey(s.table() + u.getId())) {
                    pages.put(s.table() + u.getId(), tables.follow(s.table(), () -> { }));
                }
                Tables.At a = tables.look(s.table());
                Prompt p = a == null || a.view() == null ? null : a.view().frame().prompt();
                if (p != null) {
                    tables.answer(s.table(), p.seq(), p.passId() != null ? p.passId() : p.choices().getFirst().id());
                    moved = true;
                }
            }
            for (TestStage s : stages) {
                moved |= !moved && s.next();
            }
            if (!moved) {
                Thread.sleep(2);
            }
        }
        throw new AssertionError("it does not end");
    }

    /** The host has all play with each other, a game of three and a tournament: whose it is, what is seen of it and when, and what goes with the draft. */
    @Test
    void theyPlayWithEachOther() throws Exception {
        List<TestStage> stages = new CopyOnWriteArrayList<>();
        TestTables.stages(context.bean(Tables.class), () -> {
            TestStage s = new TestStage();
            stages.add(s);
            return s;
        });
        Times times = new Times(3000, 30_000, 60_000);
        Tournaments tournaments = context.bean(Tournaments.class);
        String id = begun(3, 0, bob, cyril);
        drafted(id, anna, bob, cyril);
        ready(id, anna);
        ready(id, bob);
        refused(() -> drafts.play(id, 1, 3, times));
        context.as(anna);
        refused(() -> drafts.play(id, 1, 3, times)); // cyril's is not ready
        ready(id, cyril);
        refused(() -> drafts.play(id, 1, 3, times)); // it is for the host
        context.as(dora);
        refused(() -> drafts.play(id, 1, 3, times));
        context.as(anna);
        refused(() -> drafts.play(id, 1, 3, new Times(3000, 0, 0)), () -> drafts.play(id, 1, 99, times));
        String game = drafts.play(id, 1, 3, times).getUuid();
        String table = tournaments.look(game).table();
        assertNotNull(table);
        for (User u : List.of(anna, bob, cyril)) {
            Seen s = look(u, id);
            assertTrue(s.fixed() && !s.open());
            Deck of = s.deck();
            refused(() -> drafts.deck(id, of.crypt(), of.library()), () -> drafts.everybody(id));
            Tournaments.Shown shown = drafts.games(id).getFirst();
            assertEquals("Together, game together 1", shown.stored().getName());
            assertEquals(table, shown.table());
            assertEquals(u.equals(anna), shown.mine());
            assertEquals(of, shown.sheet().players().get(shown.you()).deck());
            assertEquals(2, shown.sheet().players().stream().filter(p -> p.user() != null && p.deck().crypt().isEmpty()).count());
            assertEquals(drafts.look(id).pod().stream().map(Drafts.Neighbour::name).toList(), shown.yours().seats().stream().map(shown.sheet()::name).toList(), "they sit as they drafted");
            DraftView view = new DraftView();
            view.show(id);
            assertTrue(all(view).map(SharedDraftsTest::text).anyMatch(x -> x.contains("Go to your table")));
        }
        context.as(dora);
        assertNull(tournaments.look(game));
        // bob's own game goes on beside it
        context.as(bob);
        String own = drafts.play(id, 1, 3).getUuid();
        assertEquals("Together, game 1", tournaments.look(own).stored().getName());
        together(game, stages, anna, bob, cyril);
        for (User u : List.of(anna, bob, cyril)) {
            context.as(u);
            Tournaments.Shown shown = tournaments.look(game);
            assertTrue(shown.sheet().players().stream().noneMatch(p -> p.deck().crypt().isEmpty()));
            assertNotNull(tournaments.game(Tournaments.id(game, 1, 1)).result());
            assertEquals(u.equals(bob) ? 2 : 1, drafts.games(id).size());
        }
        // a tournament, and somebody who is not there for it
        context.as(anna);
        assertFalse(drafts.look(id).fixed() && drafts.look(id).open());
        String two = drafts.play(id, 2, 3, times).getUuid();
        assertEquals("Together, tournament together 2", tournaments.look(two).stored().getName());
        context.as(cyril);
        tournaments.leave(two);
        together(two, stages, anna, bob);
        assertEquals(2, tournaments.look(two).event().results().size());
        // the draft goes, and what its host began with it, while it is played
        context.as(anna);
        String three = drafts.play(id, 1, 3, times).getUuid();
        String last = tournaments.look(three).table();
        context.as(bob);
        refused(() -> drafts.remove(id));
        context.as(anna);
        drafts.remove(id);
        for (User u : List.of(anna, bob, cyril)) {
            context.as(u);
            assertNull(tournaments.look(game));
            assertNull(tournaments.look(three));
            assertNull(context.bean(Tables.class).look(last));
            assertEquals(List.of(), context.bean(Tables.class).own());
        }
        context.as(bob);
        assertNotNull(tournaments.look(own));
    }

    /** Alone with bots in the draft there is nobody to play with. */
    @Test
    void nobodyToPlayWith() throws Exception {
        String id = begun(1, 0, bob);
        drafted(id, anna, bob);
        ready(id, anna);
        context.as(bob);
        drafts.giveUp(id);
        context.as(anna);
        refused(() -> drafts.play(id, 1, 3, new Times(3000, 30_000, 60_000)));
        assertNotNull(drafts.play(id, 1, 3));
    }

    /** Who becomes the host can play though the computer players of the first one are not theirs. */
    @Test
    void theNextHostPlays() throws Exception {
        context.as(anna);
        String grim = context.bean(PlayerService.class).create(new PlayerService.Sheet("Grim", Bot.SEARCH, null, null, false)).getUuid();
        List<Entry> others = new ArrayList<>(request(2, 1, 0).others());
        others.add(new Entry(null, grim));
        String id = drafts.gather(new Request("Friday", "official:KoT", others, 1, 0, true, 1), 2, Bot.RULES).getUuid();
        String token = drafts.table(id).token();
        context.as(bob);
        drafts.join(token);
        context.as(anna);
        drafts.begin(id);
        drafts.giveUp(id);
        drafted(id, bob);
        ready(id, bob);
        var players = context.bean(Tournaments.class).look(drafts.play(id, 1, 12).getUuid()).sheet().players();
        var his = players.stream().filter(p -> p.name().equals("Grim")).findFirst().orElseThrow();
        assertEquals(Bot.SEARCH, his.bot());
        assertNull(his.named());
    }

    /** The host shows everybody's picks, once all decks are ready. */
    @Test
    void theHostShowsAll() throws Exception {
        String id = begun(1, 0, bob);
        drafted(id, anna, bob);
        ready(id, anna);
        refused(() -> drafts.open(id));
        ready(id, bob);
        refused(() -> drafts.open(id));
        context.as(anna);
        drafts.open(id);
        context.as(bob);
        assertEquals(5, drafts.everybody(id).pods().getFirst().size());
        // who doesn't build blocks nobody for ever
        String other = begun(1, 0, bob);
        drafted(other, anna, bob);
        ready(other, anna);
        drafts.warnedDeck = 100;
        drafts.warn(other, 1);
        for (int i = 0; i < 100 && look(bob, other) != null; i++) {
            Thread.sleep(20);
        }
        assertNull(look(bob, other));
        context.as(anna);
        assertNotNull(drafts.play(other, 1, 12));
    }

    // ---- users that go, and cards of one's own --------------------------------------------------------------------------

    @Test
    void aUserIsDeleted() throws Exception {
        UserService users = context.bean(UserService.class);
        String id = begun(1, 0, bob, cyril);
        String table = drafts.gather(request(1, 1, 0), 4, Bot.RULES).getUuid();
        String token = drafts.table(table).token();
        context.as(bob);
        drafts.join(token);
        context.as(anna);
        users.deleteUser(users.find(bob.getId()));
        Seen s = drafts.look(id);
        assertEquals(List.of("anna", "cyril"), s.people().stream().map(Person::name).toList());
        assertEquals(List.of("anna"), drafts.table(table).people().stream().map(Drafts.Sitter::name).toList());
        // the host: somebody else is it, though nobody looks
        String his = begun(1, 0, cyril);
        context.as(cyril);
        drafts.giveUp(his); // that one is anna's alone
        User eve = user2("eve");
        context.as(eve);
        String hers = drafts.gather(request(3, 1, 0), 2, Bot.RULES).getUuid();
        String link = drafts.table(hers).token();
        context.as(cyril);
        drafts.join(link);
        context.as(eve);
        drafts.begin(hers);
        context.as(anna);
        users.deleteUser(users.find(eve.getId()));
        drafts.sweep();
        assertEquals(cyril.getId(), context.bean(DraftService.class).any(hers).getOwner().getId());
        s = look(cyril, hers);
        assertTrue(s.host());
        drafted(hers, cyril);
        assertNotNull(look(cyril, hers).deck());
    }

    private User user2(String login) throws Exception {
        context.as(anna);
        return user(login);
    }

    /** A private cube with a private card: the guest drafts and plays it, and knows of it only what the draft shows. */
    @Test
    void cardsOfTheHost() throws Exception {
        context.as(anna);
        CustomCardService cards = context.bean(CustomCardService.class);
        var c = cards.create("Secret Deed", Skeleton.ACTION).card();
        cards.publish(c.getUuid(), null);
        int secret = c.getNumber();
        Map<Integer, Integer> cube = new TreeMap<>(Map.of(secret, 30));
        context.bean(Products.class).product("official:KoT").expected(1).keySet().stream().filter(x -> x > 200_000).limit(20).forEach(x -> cube.put(x, 2));
        context.bean(ProductService.class).create("Hers", null, Contents.of(ProductPlan.cube(cube, 11)));
        String product = context.bean(Products.class).own().getFirst().id();
        String id = drafts.gather(new Request("Cube", product, request(3, 1, 0).others(), 1, 0, true, 1), 2, Bot.RULES).getUuid();
        String token = drafts.table(id).token();
        context.as(bob);
        assertNull(context.bean(Products.class).find(product));
        assertEquals("Hers", drafts.invited(token).opened());
        drafts.join(token);
        context.as(anna);
        drafts.begin(id);
        assertTrue(drafts.look(id).pictures().getOrDefault(secret, "").startsWith("card-image/" + secret), drafts.look(id).pictures().toString());
        for (Seen s = look(bob, id); !s.over(); s = look(bob, id)) {
            assertEquals(s.pack().contains(secret) || s.picks().stream().anyMatch(t -> t.pack().contains(secret)), s.pictures().containsKey(secret), "a picture of what he has seen only");
            if (!s.pack().isEmpty()) {
                int card = s.pack().contains(secret) && s.picks().size() % 2 == 0 ? secret : s.pack().getFirst();
                assertTrue(s.pictures().values().stream().allMatch(p -> p.startsWith("card-image/played/")));
                drafts.pick(id, s.picks().size(), card);
            }
            Seen hers = look(anna, id);
            if (!hers.over() && !hers.pack().isEmpty()) {
                drafts.pick(id, hers.picks().size(), hers.pack().getFirst());
            }
        }
        assertEquals("Secret Deed", drafts.look(id).registry().get(secret).name());
        assertEquals(List.of(), cards.usable(bob, List.of(secret)), "it is not his to use");
        for (User u : List.of(anna, bob)) {
            context.as(u);
            Seen s = drafts.look(id);
            List<Integer> crypt = s.pool().stream().filter(x -> s.registry().get(x).traits().crypt()).toList();
            List<Integer> library = s.pool().stream().filter(x -> !s.registry().get(x).traits().crypt()).toList();
            drafts.deck(id, crypt, library);
            drafts.ready(id, true);
        }
        String game = drafts.play(id, 1, 3).getUuid();
        Tournaments tournaments = context.bean(Tournaments.class);
        Tournaments.Seat seat = tournaments.seat(game);
        LiveGame g = seat.game().playOn();
        play(g);
        assertTrue(g.over() || g.out());
        assertEquals("Secret Deed", g.game().registry().get(secret).name());
        assertThrows(IllegalArgumentException.class, () -> context.bean(TournamentService.class).share(game, true), "nor to show to everybody");
        seat.leave();
    }
}
