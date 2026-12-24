package com.github.enerccio.vtes.app.decks;

import com.github.enerccio.llm.commons.domain.security.model.User;
import com.github.enerccio.llm.commons.domain.security.service.UserService;
import com.github.enerccio.llm.commons.domain.service.CleanupService;
import com.github.enerccio.vtes.app.cards.CardFile;
import com.github.enerccio.vtes.app.cards.CustomCardImages;
import com.github.enerccio.vtes.app.cards.CustomCardService;
import com.github.enerccio.vtes.app.cards.CustomCardService.Own;
import com.github.enerccio.vtes.app.cards.CustomCards;
import com.github.enerccio.vtes.app.cards.Skeleton;
import com.github.enerccio.vtes.app.cards.draw.ArtReaderTest;
import com.github.enerccio.vtes.app.play.GameRunner;
import com.github.enerccio.vtes.app.play.LiveGame;
import com.github.enerccio.vtes.app.play.Prompt;
import com.github.enerccio.vtes.app.replay.Bot;
import com.github.enerccio.vtes.app.replay.CardLibrary;
import com.github.enerccio.vtes.app.replay.CardLibrary.DeckOption;
import com.github.enerccio.vtes.app.replay.GameCards;
import com.github.enerccio.vtes.app.replay.Replay;
import com.github.enerccio.vtes.app.replay.ReplayService;
import com.github.enerccio.vtes.app.replay.SavedGame;
import com.github.enerccio.vtes.app.replay.SavedGames;
import com.github.enerccio.vtes.app.suggestions.WinningDeckArchive;
import com.github.enerccio.vtes.app.trials.StoredTrial;
import com.github.enerccio.vtes.app.trials.TrialService;
import com.github.enerccio.vtes.app.trials.Trials;
import com.github.enerccio.vtes.bots.DeckAnalysis;
import com.github.enerccio.vtes.bots.DeckTrial;
import com.github.enerccio.vtes.bots.Suggestions;
import com.github.enerccio.vtes.bots.TrialReport;
import com.github.enerccio.vtes.engine.CardRegistry;
import com.github.enerccio.vtes.engine.CardSearch;
import com.github.enerccio.vtes.engine.Deck;
import com.github.enerccio.vtes.engine.DeckList;
import com.github.enerccio.vtes.engine.DeckRules;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.awt.image.BufferedImage;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Custom cards in decks and games, from the first deck to the replay of a game whose card is gone, and what a second user sees of it all. */
class CustomDecksTest {

    @TempDir
    static Path data;

    private static AppContext context;
    private static CustomCardService service;
    private static CustomCards customs;
    private static CustomCardImages images;
    private static DeckService decks;
    private static DeckShelf shelf;
    private static CardLibrary library;
    private static ReplayService replays;
    private static User anna;
    private static User bob;

    @BeforeAll
    static void start() throws Exception {
        context = new AppContext(data);
        service = context.bean(CustomCardService.class);
        customs = context.bean(CustomCards.class);
        images = context.bean(CustomCardImages.class);
        decks = context.bean(DeckService.class);
        shelf = context.bean(DeckShelf.class);
        library = context.bean(CardLibrary.class);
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

    private static User user(String login) throws Exception {
        User u = new User();
        u.setLogin(login);
        u.setAdmin(login.equals("anna")); // the first user makes the others
        return context.bean(UserService.class).create(u, "a-Test-password-1");
    }

    /** A published card of the current user that begins as the skeleton. */
    private static int published(String name, Skeleton as) throws Exception {
        Own o = service.create(name, as);
        service.publish(o.card().getUuid(), null);
        return o.card().getNumber();
    }

    private static String uuid(int number) throws Exception {
        return service.own().stream().filter(o -> o.card().getNumber() == number).findFirst().orElseThrow().card().getUuid();
    }

    /** Publishes the card with this in place of that in its script. */
    private static void changed(int number, String that, String with) throws Exception {
        Own o = service.own(uuid(number));
        assertTrue(o.card().getDraft().contains(that), o.card().getDraft());
        service.draft(o.card().getUuid(), o.card().getDraft().replace(that, with), null);
        service.publish(o.card().getUuid(), null);
    }

    /** A copy of the bundled deck in which this vampire stands four times and this card twenty times, for others. */
    private static String deck(String name, int vampire, int card) throws Exception {
        Cards c = Cards.of(library.decks().stream().filter(d -> d.name().equals("v5-toreador")).findFirst().orElseThrow().deck(), List.of());
        CardRegistry mine = shelf.known(List.of()).registry();
        int out = 4;
        for (int v : new ArrayList<>(c.crypt().keySet())) {
            int n = Math.min(out, c.count(v));
            c = c.with(v, -n);
            out -= n;
        }
        out = 20;
        for (int v : new ArrayList<>(c.library().keySet())) {
            int n = Math.min(out, c.count(v));
            c = c.with(v, -n);
            out -= n;
        }
        return decks.create(name, "me", null, c.with(mine.get(vampire), 4).with(mine.get(card), 20)).deck().getUuid();
    }

    private static DeckOption option(String deck) {
        return DeckShelf.find(shelf.options(), deck);
    }

    private static Deck bundled(String name) {
        return library.decks().stream().filter(d -> d.name().equals(name)).findFirst().orElseThrow().deck();
    }

    /** Plays the person's seat, the custom cards first, as far as that. */
    private static void play(LiveGame live, int prompts, Random rnd) {
        for (int n = 0; n < prompts && live.prompt() != null; n++) {
            Prompt p = live.prompt();
            Set<Integer> hers = live.table().seats().getFirst().hand().stream().filter(c -> c.name().startsWith("Anna's")).map(c -> c.iid()).collect(java.util.stream.Collectors.toSet());
            Prompt.Choice pick = p.choices().stream().filter(c -> c.cards().stream().anyMatch(hers::contains)).findFirst()
                    .orElseGet(() -> !p.choices().isEmpty() && (p.passId() == null || rnd.nextInt(3) > 0) ? p.choices().get(rnd.nextInt(p.choices().size())) : null);
            live.answer(p.seq(), pick != null ? pick.id() : p.passId());
        }
    }

    /**
     * The whole way of a deck with a custom vampire and a custom action: built, analysed, tested, played by a person and by bots, saved; then the
     * cards are changed, and at last deleted for good, and the saved games are as they were.
     */
    @Test
    void aDeckWithCustomCards() throws Exception {
        context.as(anna);
        int vampire = published("Anna's Vampire", Skeleton.VAMPIRE);
        int action = published("Anna's Bleed", Skeleton.ACTION);
        String id = deck("Homemade", vampire, action);

        // the deck
        DeckService.Shelved s = decks.visible(id);
        Known known = shelf.known(List.of(s.cards()));
        assertNull(s.cards().problem(known));
        assertEquals(List.of(), DeckRules.check(s.cards().whole("x"), known.registry()));
        assertEquals("Not legal in tournaments: 2 custom cards.", DeckRules.note(s.cards().whole("x")));
        String text = s.cards().text("Homemade", "me", null, known);
        assertTrue(text.contains("4x Anna's Vampire (custom " + vampire + ")") && text.contains("20x Anna's Bleed (custom " + action + ")"), text);
        assertEquals(s.cards(), Cards.of(DeckImport.read("x", text, known.registry()).getFirst()));

        // the search
        CardSearch search = shelf.search();
        CardSearch.Query q = new CardSearch.Query();
        q.custom = true;
        assertTrue(search.find(q).stream().map(p -> p.id()).toList().containsAll(List.of(vampire, action)));
        assertFalse(library.search().custom());

        // the analysis and the suggestions
        Deck deck = option(id).deck();
        assertTrue(DeckAnalysis.of(deck, known.registry()).toString().contains("Anna's Bleed"));
        Suggestions sug = context.bean(WinningDeckArchive.class).advisor().suggest(deck, null, known.registry());
        assertTrue(sug.together().stream().noneMatch(a -> CardRegistry.custom(a.card().id())) && sug.cuts().stream().noneMatch(a -> CardRegistry.custom(a.card().id())), sug.toString());

        // a test by bots
        Trials trials = context.bean(Trials.class);
        trials.start(new Trials.Request(id, null, null, Set.of(Trials.Field.PRECONS), 5, DeckTrial.Bot.RULES)).over().get(120, TimeUnit.SECONDS);
        StoredTrial t = context.bean(TrialService.class).ended(id).getFirst();
        TrialReport r = t.report();
        assertEquals(List.of(), r.errors());
        assertTrue(r.tested().library().stream().anyMatch(c -> c.card() == action), "the card was drawn");
        assertEquals(t.getCards(), s.cards().fingerprint(known.registry()));

        // a game against bots of every quick kind, begun, saved, carried on
        List<Deck> table = List.of(deck, bundled("v5-ventrue"), bundled("v5-tremere"), bundled("v5-nosferatu"));
        List<Bot> bots = Arrays.asList(null, Bot.RULES, Bot.SEARCH, Bot.LOOKAHEAD);
        GameCards cards = shelf.game(table);
        assertEquals(Set.of(vampire, action), cards.scripts().keySet());
        assertEquals(List.of("Anna's Bleed", "Anna's Vampire"), shelf.unshared(table));
        LiveGame live = LiveGame.start(library, cards, table, bots, 0, 7);
        play(live, 15, new Random(1));
        assertFalse(live.over());
        SavedGames saves = context.bean(SavedGames.class);
        saves.save(live.toSave("half", "half a game", library.registry().version()));
        SavedGame half = saves.list().stream().filter(g -> g.id().equals("half")).findFirst().orElseThrow();
        assertEquals(cards.scripts(), half.cards());
        assertTrue(String.join("\n", live.log()).contains("Anna's"), "its cards came up");

        // a game of bots alone, with an official-only game beside it
        Replay game = replays.play(cards.registry(), table, List.of(Bot.RULES, Bot.RULES, Bot.RULES, Bot.RULES), 11, 30);
        assertTrue(game.log().stream().anyMatch(l -> l.contains("Anna's Bleed")), "a bot plays the action");
        GameCards plain = shelf.game(table.subList(1, 4));
        assertEquals(Map.of(), plain.scripts());
        assertEquals(library.registry(), plain.registry());

        // the cards change, and the saved game goes on as it was
        List<String> log = List.copyOf(live.log());
        String before = images.played(anna, half.cards()).get(action);
        assertTrue(before.startsWith("card-image/" + action + ".jpg"), before);
        String fingerprint = t.getCards();
        Thread.sleep(5);
        changed(action, "bleed(+1)", "bleed(+3)");
        changed(vampire, "capacity: 5", "capacity: 9");
        assertEquals(List.of("Anna's Bleed", "Anna's Vampire"), shelf.republished(decks.versions(id).getFirst()));
        assertNotEquals(fingerprint, s.cards().fingerprint(shelf.known(List.of()).registry()), "the test is of the cards as they were");
        assertEquals(9, shelf.game(table).registry().get(vampire).traits().capacity());
        LiveGame again = LiveGame.resume(library, customs.game(half.cards()), half, List.of());
        assertEquals(log, again.log());
        List<String> replayed = replays.replay(half, customs.of(half.cards())).log(); // the bots go on to the person's next question
        assertEquals(log, replayed.subList(0, log.size()));
        assertEquals(log, LiveGame.restore(library, customs.game(half.cards()), half, List.of(), Map.of()).log());
        String then = images.played(anna, half.cards()).get(action);
        assertTrue(then.startsWith("card-image/played/"), then);
        String key = then.substring(then.indexOf("v=") + 2);
        assertNotNull(images.played(key).jpeg());
        assertNull(images.played("0".repeat(24)));

        // an edit saves the deck with the cards as they are
        Thread.sleep(5);
        decks.edit(id, null, s.cards().with(action, 1));
        assertEquals(List.of(), shelf.republished(decks.versions(id).getFirst()));

        // the cards are deleted for good
        DeckService.Holding held = decks.holding(action);
        assertEquals(List.of("Homemade"), held.own());
        assertEquals(0, held.others());
        for (int c : List.of(vampire, action)) {
            String u = uuid(c);
            service.trash(u, true);
            assertTrue(shelf.known(List.of(s.cards())).lost().get(c).why().contains(" is in the trash"), option(id).problem());
            service.remove(u);
        }
        context.bean(CleanupService.class).purge();
        assertFalse(option(id).playable());
        assertTrue(option(id).problem().contains("Anna's Vampire was deleted (and another custom card)"), option(id).problem());
        String left = decks.visible(id).cards().text("Homemade", null, null, shelf.known(List.of(decks.visible(id).cards())));
        assertTrue(left.contains("Anna's Bleed (custom " + action + ")"), left);
        again = LiveGame.resume(library, customs.game(half.cards()), half, List.of());
        assertEquals(log, again.log());
        play(again, 20, new Random(2));
        assertTrue(again.log().size() > log.size() || again.over());
        assertNotNull(images.played(images.played(anna, half.cards()).get(action).replaceAll(".*v=", "")), "drawn plain");
    }

    /** A card whose text takes too long ends the game there: the game is saved with the reason, and is shown up to that point. */
    @Test
    void aGameThatACardStopped() throws Exception {
        context.as(anna);
        int card = published("Anna's Riddle", Skeleton.MASTER);
        String each = "for each a: card in library(you) { for each b: card in library(you) { for each c: card in library(you) { if you.pool" + " + you.pool".repeat(90) + " < 0 { gain_pool(you, 1) } } } }";
        changed(card, "gain_pool(you, 2)", each);
        String id = deck("Riddles", shelf.known(List.of()).registry().byName("Anson").id(), card);
        List<Deck> table = List.of(option(id).deck(), bundled("v5-ventrue"));
        for (int human : List.of(0, -1)) {
            LiveGame live = human == 0 ? LiveGame.start(library, shelf.game(table), table, Arrays.asList(null, Bot.RULES), 0, 4)
                    : LiveGame.prepare(library, shelf.game(table), table, List.of(Bot.RULES, Bot.RULES), -1, 4, Map.of(), false);
            if (human == 0) {
                play(live, 200, new Random(3));
            } else {
                try (GameRunner r = new GameRunner(live, library, () -> { })) {
                    r.start();
                    for (int n = 0; n < 600 && !live.frame().over() && r.failure() == null; n++) {
                        Thread.sleep(100);
                    }
                    assertNull(r.failure());
                }
            }
            assertTrue(live.over());
            assertTrue(live.result().startsWith(ReplayService.STOPPED) && live.result().contains("Anna's Riddle"), live.result());
            SavedGames saves = context.bean(SavedGames.class);
            saves.save(live.toSave("stopped" + human, "stopped", library.registry().version()));
            SavedGame saved = saves.list().stream().filter(g -> g.id().equals("stopped" + human)).findFirst().orElseThrow();
            assertFalse(saved.resumable());
            Replay r = replays.replay(saved, customs.of(saved.cards()));
            assertEquals(live.result(), r.result());
            assertEquals(live.log(), r.log());
            assertTrue(r.steps().size() > 1);
        }
    }

    /** Whoever a deck is shared with plays it as long as its cards are shared, and is told what is missing after that. */
    @Test
    void aSharedDeckForAnotherUser() throws Exception {
        context.as(anna);
        int vampire = published("Shared Vampire", Skeleton.VAMPIRE);
        int action = published("Shared Bleed", Skeleton.ACTION);
        String id = deck("For everybody", vampire, action);
        String refused = assertThrows(IllegalArgumentException.class, () -> decks.describe(id, "For everybody", null, null, null, true)).getMessage();
        assertTrue(refused.contains("Shared Vampire is your own card, and not shared"), refused);
        service.share(uuid(vampire), true);
        service.share(uuid(action), true);
        decks.describe(id, "For everybody", null, null, null, true);
        int secret = published("Not For Them", Skeleton.MASTER);
        Cards with = decks.visible(id).cards().with(shelf.known(List.of()).registry().get(secret), 1);
        assertThrows(IllegalArgumentException.class, () -> decks.edit(id, null, with));

        context.as(bob);
        assertTrue(option(id).playable(), option(id).problem());
        List<Deck> table = List.of(option(id).deck(), bundled("v5-ventrue"));
        assertEquals(List.of(), shelf.unshared(table));
        assertTrue(replays.play(shelf.game(table).registry(), table, List.of(Bot.RULES, Bot.RULES), 3, 20).log().stream().anyMatch(l -> l.contains("Shared ")));
        String copy = shelf.copy(id).deck().getUuid();
        assertTrue(option(copy).playable());
        assertEquals(new DeckService.Holding(List.of("For everybody"), 0, 1), decks.holding(action));

        context.as(anna);
        assertEquals(new DeckService.Holding(List.of("For everybody"), 1, 1), decks.holding(action));
        service.share(uuid(action), false);
        changed(action, "Shared Bleed", "Renamed In Secret");
        context.as(bob);
        for (String d : List.of(id, copy)) {
            assertFalse(option(d).playable());
            assertTrue(option(d).problem().contains("Shared Bleed is not shared any more, or it was deleted"), option(d).problem());
        }
        Known known = shelf.known(List.of(decks.visible(copy).cards()));
        assertEquals("Shared Bleed", known.name(action), "the name it had while they could see it");
        assertFalse(decks.visible(copy).cards().text("x", null, null, known).contains("Renamed"));
        assertNull(images.key(bob, action));

        // a card that no longer compiles is one that can't be used
        context.as(anna);
        assertTrue(option(id).playable(), "she may");
    }

    /** A card that was never shared: nobody else learns more of it than that its number can't be used, whichever way they ask. */
    @Test
    void aPrivateCardStaysPrivate() throws Exception {
        context.as(anna);
        Own o = service.create("Zyxomma Whisper", Skeleton.ACTION);
        service.draft(o.card().getUuid(), o.card().getDraft().replace("(D) Bleed", "(D) Quetzal Bleed"), null);
        service.publish(o.card().getUuid(), null);
        images.art(o.card().getUuid(), ArtReaderTest.png(200, 200, BufferedImage.TYPE_INT_RGB));
        int number = o.card().getNumber();
        int never = number + 5_000;

        context.as(bob);
        List<String> seen = new ArrayList<>();
        // an import by its number, and by its name
        CardRegistry his = shelf.known(List.of()).registry();
        for (String line : List.of("1x Zyxomma (custom " + number + ")", "1x Card (custom " + number + ")", "1x Zyxoma Whispr")) {
            DeckList l = DeckImport.read("x", "Library (1)\n" + line + "\n", his).getFirst();
            assertTrue(l.lines().getFirst().unknown());
            assertTrue(l.lines().getFirst().near().stream().noneMatch(CardRegistry::custom));
        }
        CardSearch.Query q = new CardSearch.Query();
        q.name = "zyxomma";
        assertTrue(shelf.search().find(q).stream().noneMatch(p -> p.id() == number));
        q.name = "";
        q.text = "quetzal";
        assertEquals(List.of(), shelf.search().find(q));

        // a deck that holds the number all the same, as one kept from elsewhere would
        Cards c = Cards.of(bundled("v5-toreador"), List.of());
        Map<Integer, Integer> lib = new java.util.TreeMap<>(c.library());
        lib.put(number, 2);
        lib.put(never, 1);
        String id = decks.create("Guessed", null, null, new Cards(c.crypt(), lib, List.of())).deck().getUuid();
        Known known = shelf.known(List.of(decks.visible(id).cards()));
        seen.add(option(id).problem());
        seen.add(known.name(number));
        seen.add(known.lost().toString());
        seen.add(decks.visible(id).cards().text("x", null, null, known));
        seen.add(decks.visible(id).cards().since(c, known).toString());
        seen.add(assertThrows(IllegalArgumentException.class, () -> decks.describe(id, "Guessed", null, null, null, true)).getMessage());
        seen.add(assertThrows(IllegalArgumentException.class, () -> context.bean(Trials.class)
                .start(new Trials.Request(id, null, null, Set.of(Trials.Field.PRECONS), 5, DeckTrial.Bot.RULES))).getMessage());
        assertNull(known.lost().get(number).name());
        assertNull(images.key(bob, number));
        assertNull(images.url(bob, number));
        assertNull(images.artKey(o.card().getUuid()));
        assertNull(images.draftKey(o.card().getUuid()));
        assertThrows(IllegalArgumentException.class, () -> images.file(o.card().getUuid()));
        assertThrows(IllegalArgumentException.class, () -> images.copy(number));
        assertEquals(Set.of(), shelf.game(List.of(decks.visible(id).cards().whole("x"))).scripts().keySet());
        for (String s : seen) {
            assertNotNull(s);
            assertFalse(s.toLowerCase().contains("zyxomma") || s.toLowerCase().contains("quetzal"), s);
        }
    }

    /** A card goes out as a file and comes in again as a new card; what is in a file from elsewhere is not trusted. */
    @Test
    void aCardAsAFile() throws Exception {
        context.as(anna);
        Own o = service.create("Card To Send", Skeleton.VAMPIRE);
        images.art(o.card().getUuid(), ArtReaderTest.png(300, 300, BufferedImage.TYPE_INT_RGB));
        service.draft(o.card().getUuid(), o.card().getDraft(), o.card().look().copyright("By me"));
        byte[] file = images.file(o.card().getUuid());
        context.as(bob);
        Own got = images.read(file);
        assertNotEquals(o.card().getNumber(), got.card().getNumber());
        assertEquals("Card To Send", got.card().getName());
        assertTrue(got.card().isCrypt());
        assertEquals("By me", got.card().look().copyright());
        assertNotNull(got.card().getDraftArt());
        assertNull(got.published());
        service.publish(got.card().getUuid(), null);

        CardFile real = CardFile.read(file);
        int had = service.own().size();
        for (byte[] bad : List.of(new byte[]{1, 2, 3}, new byte[0], new CardFile("x".repeat(300_000), real.look(), null, null).zip(),
                new CardFile(real.script(), real.look(), "<svg/>".getBytes(), null).zip())) {
            assertThrows(IllegalArgumentException.class, () -> images.read(bad));
        }
        assertEquals(had, service.own().size(), "nothing is left of a file that can't be used");
        Own odd = images.read(new CardFile("no card at all", real.look(), null, null).zip());
        assertEquals("Imported card", odd.card().getName());
        assertFalse(service.obstacles(odd.card().getUuid()).isEmpty());
    }

    /** The cards someone owns are printed ones. */
    @Test
    void aCollectionHasNoCustomCards() throws Exception {
        context.as(anna);
        int card = published("Owned By Nobody", Skeleton.MASTER);
        CollectionService collection = context.bean(CollectionService.class);
        int villein = library.registry().byName("Villein").id();
        collection.set(Cards.NONE.with(villein, 3).with(shelf.known(List.of()).registry().get(card), 2));
        assertEquals(Map.of(villein, 3), collection.cards().all());
        Holdings h = collection.holdings(null);
        assertTrue(h.free(card) > 100);
        assertEquals(Map.of(villein, 1), h.missing(Cards.NONE.with(villein, 4).with(shelf.known(List.of()).registry().get(card), 4)));
        collection.set(Cards.NONE);
    }
}
