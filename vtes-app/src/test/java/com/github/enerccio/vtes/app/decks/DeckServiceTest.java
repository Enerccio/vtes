package com.github.enerccio.vtes.app.decks;

import com.github.enerccio.llm.commons.domain.security.model.User;
import com.github.enerccio.llm.commons.domain.security.service.UserService;
import com.github.enerccio.vtes.app.replay.CardLibrary;
import com.github.enerccio.vtes.app.replay.CardLibrary.DeckOption;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.context.support.GenericXmlApplicationContext;
import org.springframework.context.support.SimpleThreadScope;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The users' decks in the app's own Spring context, with a database of its own made by the migrations. */
class DeckServiceTest {

    @TempDir
    static Path data;

    private static GenericXmlApplicationContext context;
    private static DeckService decks;
    private static DeckShelf shelf;
    private static User anna;
    private static User bob;

    @BeforeAll
    static void start() throws Exception {
        System.setProperty("vtes.data", data.toString());
        context = new GenericXmlApplicationContext();
        for (String scope : List.of("session", "request")) {
            context.getBeanFactory().registerScope(scope, new SimpleThreadScope());
        }
        context.load("classpath:META-INF/spring/application-config.xml");
        context.refresh();
        decks = context.getBean(DeckService.class);
        shelf = context.getBean(DeckShelf.class);
        anna = user("anna");
        as(anna);
        bob = user("bob");
    }

    @AfterAll
    static void stop() {
        System.clearProperty("vtes.data");
        if (context != null) {
            context.close();
        }
    }

    private static User user(String login) throws Exception {
        User u = new User();
        u.setLogin(login);
        u.setAdmin(login.equals("anna")); // the first user makes the others
        return context.getBean(UserService.class).create(u, "a-Test-password-1");
    }

    /** The session is this user's from here on. */
    private static void as(User u) {
        User session = context.getBean("user", User.class);
        session.setId(u.getId());
        session.setLogin(u.getLogin());
    }

    private static Cards cards(int villeins) {
        return new Cards(Map.of(200107, 12), Map.of(101, 1, 102, villeins), List.of());
    }

    @Test
    void aDeckKeepsItsVersions() throws Exception {
        as(anna);
        DeckService.Shelved s = decks.create("Versions", "Someone", "What it does", cards(3));
        String id = s.deck().getUuid();
        assertEquals(1, decks.addVersion(id, cards(3), null).getNumber(), "nothing changed");
        assertEquals(2, decks.addVersion(id, cards(4), "four").getNumber());
        assertEquals(List.of(2, 1), decks.versions(id).stream().map(StoredDeckVersion::getNumber).toList());
        assertEquals(cards(4), decks.visible(id).cards());
        assertEquals(cards(3), decks.versions(id).getLast().cards());
        decks.label(id, 1, "three");
        assertEquals("three", decks.versions(id).getLast().getLabel());
        assertEquals("What it does", decks.named("Versions (anna)").getDescription());
        assertNull(decks.named("Versions (bob)"));
    }

    @Test
    void namesAreUniqueForAUser() throws Exception {
        as(anna);
        assertEquals("Same", decks.create("Same", null, null, cards(1)).deck().getName());
        DeckService.Shelved second = decks.create("Same", null, null, cards(1));
        assertEquals("Same (2)", second.deck().getName());
        assertEquals("Same (2)", decks.describe(second.deck().getUuid(), "Same", null, null, null, false).getName());
        as(bob);
        assertEquals("Same", decks.create("Same", null, null, cards(1)).deck().getName());
    }

    /** Others see a deck once it is shared, and never change it. */
    @Test
    void onlySharedDecksAreSeenAndOnlyTheOwnerChangesThem() throws Exception {
        as(anna);
        String id = decks.create("Hers", null, null, cards(2)).deck().getUuid();
        as(bob);
        assertNull(decks.visible(id));
        assertTrue(decks.versions(id).isEmpty());
        assertThrows(IllegalArgumentException.class, () -> shelf.copy(id));
        as(anna);
        decks.describe(id, "Hers", null, null, "fast, stealth", true);
        as(bob);
        assertNotNull(decks.visible(id));
        assertTrue(decks.shared().stream().anyMatch(s -> s.deck().getUuid().equals(id)));
        assertTrue(decks.own().stream().noneMatch(s -> s.deck().getUuid().equals(id)));
        assertThrows(Exception.class, () -> decks.addVersion(id, cards(9), null));
        assertThrows(Exception.class, () -> decks.describe(id, "Mine", null, null, null, false));
        assertThrows(Exception.class, () -> decks.trash(id, true));
        DeckService.Shelved copy = shelf.copy(id);
        assertTrue(decks.mine(copy.deck()));
        assertEquals(cards(2), copy.cards());
    }

    @Test
    void theTrashGivesADeckBack() throws Exception {
        as(anna);
        String id = decks.create("Thrown away", null, null, cards(1)).deck().getUuid();
        decks.trash(id, true);
        assertNull(decks.visible(id));
        decks.create("Thrown away", null, null, cards(1));
        decks.trash(id, false);
        assertEquals("Thrown away (2)", decks.visible(id).deck().getName());
    }

    /** A copy of a bundled deck can be played beside it, and the models know what they knew about it, also under a new name. */
    @Test
    void aCopyTakesTheNotesAlong() throws Exception {
        as(anna);
        CardLibrary library = context.getBean(CardLibrary.class);
        DeckOption banu = library.decks().stream().filter(d -> d.name().equals("Banu")).findFirst().orElseThrow();
        library.notes("").keep("Banu", "Ashur Tablets first.");
        DeckService.Shelved copy = shelf.copy(DeckShelf.id(banu));
        assertEquals("Banu", copy.deck().getName());
        assertEquals("Enerccio", copy.deck().getAuthor());
        assertEquals("Ashur Tablets first.", library.notes("").plan("Banu (anna)"));
        List<DeckOption> options = shelf.options();
        DeckOption own = DeckShelf.find(options, copy.deck().getUuid());
        assertTrue(own.playable());
        assertEquals("Banu (anna)", own.deck().name());
        assertEquals(banu.deck().crypt().stream().sorted().toList(), own.deck().crypt());
        assertEquals(banu.deck().library().size(), own.deck().library().size());
        assertEquals("Banu", DeckShelf.find(options, DeckShelf.id(banu)).name());
        shelf.describe(copy.deck(), d -> new DeckShelf.Details("Banu again", d.author(), "It bloats.", d.tags(), d.shared()));
        assertEquals("Ashur Tablets first.", library.notes("").plan("Banu again (anna)"));
        assertEquals("It bloats.", library.comments("Banu again (anna)"));
        assertTrue(Files.exists(data));
    }

    /** An edit is one version, and none when it ends where it began. */
    @Test
    void anEditIsOneVersion() throws Exception {
        as(anna);
        String id = decks.create("Edited", null, null, cards(3)).deck().getUuid();
        DeckService.Edit e = decks.edit(id, null, cards(4));
        assertEquals(2, e.open());
        e = decks.edit(id, e.open(), cards(5));
        assertEquals(2, decks.versions(id).size());
        assertEquals(cards(5), decks.visible(id).cards());
        assertEquals(cards(3), decks.versions(id).getLast().cards(), "the version before the edit stays");
        e = decks.edit(id, e.open(), cards(3));
        assertNull(e.open());
        assertEquals(1, decks.versions(id).size());
        e = decks.edit(id, e.open(), cards(6));
        decks.addVersion(id, cards(7), null); // from another window
        e = decks.edit(id, e.open(), cards(8));
        assertEquals(List.of(cards(8), cards(7), cards(6), cards(3)), decks.versions(id).stream().map(StoredDeckVersion::cards).toList());
        decks.label(id, 4, "good");
        decks.edit(id, e.open(), cards(9));
        assertEquals(5, decks.versions(id).size(), "a named version is kept");
        as(bob);
        assertThrows(Exception.class, () -> decks.edit(id, null, cards(1)));
    }

    @Test
    void theCollectionAndTheDecksBuiltWithIt() throws Exception {
        CollectionService collection = context.getBean(CollectionService.class);
        as(bob);
        assertFalse(collection.holdings(null).kept());
        collection.set(cards(5));
        String built = decks.create("Built", null, null, cards(4)).deck().getUuid();
        String other = decks.create("Other", null, null, cards(3)).deck().getUuid();
        assertTrue(collection.holdings(other).missing(cards(3)).isEmpty(), "decks share the cards");
        decks.built(built, true);
        assertEquals(Map.of(101, 1, 102, 2, 200107, 12), collection.holdings(other).missing(cards(3)));
        assertTrue(collection.holdings(built).missing(cards(4)).isEmpty(), "its own cards are its own");
        collection.set(cards(5).plus(cards(5)));
        assertEquals(10, collection.cards().count(102));
        assertTrue(collection.holdings(other).missing(cards(3)).isEmpty());
        as(anna);
        assertEquals(0, collection.cards().size());
    }

    @Test
    void whatChangedBetweenTwoLists() {
        CardLibrary library = context.getBean(CardLibrary.class);
        var villein = library.registry().byName("Villein");
        var doll = library.registry().byName("Blood Doll");
        Cards before = Cards.NONE.with(villein, 2).with(doll, 1);
        assertEquals(List.of("+1 Villein", "\u22121 Blood Doll"), before.with(villein, 1).with(doll, -3).since(before, library.registry()));
        assertEquals(before, before.with(villein, 1).with(villein, -1));
    }

    @Test
    void aCopyHasTheBotsPlan() throws Exception {
        as(anna);
        CardLibrary library = context.getBean(CardLibrary.class);
        assertNotNull(library.plan("Arika Turbo"));
        shelf.copy("bundled:Arika Turbo");
        assertEquals(library.plan("Arika Turbo"), library.plan("Arika Turbo (anna)"));
        assertNull(library.plan("Nobody's (anna)"));
    }

    /** Unknown cards are in the exported list too, and come back from it. */
    @Test
    void theExportKeepsUnknownCards() {
        CardLibrary library = context.getBean(CardLibrary.class);
        Cards c = new Cards(Map.of(200107, 12), Map.of(library.registry().byName("Villein").id(), 4), List.of("2x Monocle of Clarity"));
        String text = c.text("Unknown", "Me", "About it", library.registry());
        var back = DeckImport.read("x.txt", text, library.registry()).getFirst();
        assertEquals("Unknown", back.name());
        assertEquals(c, Cards.of(back));
    }

    @Test
    void aDeckWithUnknownCardsIsKeptButNotPlayed() throws Exception {
        as(anna);
        DeckService.Shelved s = decks.create("Unknown", null, null, new Cards(Map.of(200107, 12), Map.of(), List.of("2x Monocle of Clarity")));
        assertEquals(List.of("2x Monocle of Clarity"), decks.visible(s.deck().getUuid()).cards().missing());
        DeckOption o = DeckShelf.find(shelf.options(), s.deck().getUuid());
        assertFalse(o.playable());
        assertEquals("a card is not known", o.problem());
    }
}
