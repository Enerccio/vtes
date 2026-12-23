package com.github.enerccio.vtes.app.decks;

import com.github.enerccio.llm.commons.domain.security.model.User;
import com.github.enerccio.llm.commons.domain.security.service.UserService;
import com.github.enerccio.vtes.app.replay.CardLibrary;
import com.github.enerccio.vtes.app.replay.CardLibrary.DeckOption;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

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

    private static AppContext context;
    private static DeckService decks;
    private static DeckShelf shelf;
    private static User anna;
    private static User bob;

    @BeforeAll
    static void start() throws Exception {
        context = new AppContext(data);
        decks = context.bean(DeckService.class);
        shelf = context.bean(DeckShelf.class);
        anna = user("anna");
        as(anna);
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

    /** The session is this user's from here on. */
    private static void as(User u) {
        context.as(u);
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
        CardLibrary library = context.bean(CardLibrary.class);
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
        CollectionService collection = context.bean(CollectionService.class);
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
        CardLibrary library = context.bean(CardLibrary.class);
        var villein = library.registry().byName("Villein");
        var doll = library.registry().byName("Blood Doll");
        Cards before = Cards.NONE.with(villein, 2).with(doll, 1);
        assertEquals(List.of("+1 Villein", "\u22121 Blood Doll"), before.with(villein, 1).with(doll, -3).since(before, library.registry()));
        assertEquals(before, before.with(villein, 1).with(villein, -1));
    }

    @Test
    void aCopyHasTheBotsPlan() throws Exception {
        as(anna);
        CardLibrary library = context.bean(CardLibrary.class);
        assertNotNull(library.plan("Arika Turbo"));
        shelf.copy("bundled:Arika Turbo");
        assertEquals(library.plan("Arika Turbo"), library.plan("Arika Turbo (anna)"));
        assertNull(library.plan("Nobody's (anna)"));
        // the plan goes on when cards it names are out of the deck, and knows none of another's
        String id = decks.own().stream().filter(s -> s.deck().playingName().equals("Arika Turbo (anna)")).findFirst().orElseThrow().deck().getUuid();
        var gone = library.registry().byName("Distraction");
        Cards now = decks.visible(id).cards();
        int copies = now.count(gone.id());
        assertTrue(copies > 0 && library.plan("Arika Turbo").contains("Distraction"));
        decks.addVersion(id, now.with(gone, -copies).with(library.registry().byName("Villein"), copies), null);
        DeckOption o = DeckShelf.find(shelf.options(), id);
        assertNotNull(library.botPlan(o.deck()));
        assertNotNull(library.botPlan(o.deck()).of(o.deck(), library.registry()).forDeck("Arika Turbo (anna)"));
        assertNull(library.botPlan(new com.github.enerccio.vtes.engine.Deck("Nobody's (anna)", List.of(), List.of())));
    }

    /** Unknown cards are in the exported list too, and come back from it. */
    @Test
    void theExportKeepsUnknownCards() {
        CardLibrary library = context.bean(CardLibrary.class);
        Cards c = new Cards(Map.of(200107, 12), Map.of(library.registry().byName("Villein").id(), 4), List.of("2x Monocle of Obscurity"));
        String text = c.text("Unknown", "Me", "About it", library.registry());
        var back = DeckImport.read("x.txt", text, library.registry()).getFirst();
        assertEquals("Unknown", back.name());
        assertEquals(c, Cards.of(back));
    }

    @Test
    void aDeckWithUnknownCardsIsKeptButNotPlayed() throws Exception {
        as(anna);
        DeckService.Shelved s = decks.create("Unknown", null, null, new Cards(Map.of(200107, 12), Map.of(), List.of("2x Monocle of Obscurity")));
        assertEquals(List.of("2x Monocle of Obscurity"), decks.visible(s.deck().getUuid()).cards().missing());
        DeckOption o = DeckShelf.find(shelf.options(), s.deck().getUuid());
        assertFalse(o.playable());
        assertEquals("a card is not known", o.problem());
    }

    /** A card without a script is a card: it is counted, kept and exported, only not played; also one that an earlier version kept as an unknown line. */
    @Test
    void aCardWithoutAScriptIsNoUnknownCard() throws Exception {
        as(anna);
        CardLibrary library = context.bean(CardLibrary.class);
        Cards read = Cards.of(DeckImport.read("x.txt", "Crypt (0)\nLibrary (5)\n2x Monocle of Clarity\n1x Playing for Keeps\n2x Villein\n", library.registry()).getFirst());
        assertEquals(List.of(), read.missing());
        assertEquals(5, read.size());
        assertEquals(5, read.whole("").library().size());
        assertEquals(2, read.deck("", library.registry()).library().size());
        assertEquals(Map.of("Monocle of Clarity", 2, "Playing for Keeps", 1), read.unscripted(library.registry()).entrySet().stream()
                .collect(java.util.stream.Collectors.toMap(e -> e.getKey().name(), Map.Entry::getValue)));
        assertEquals("2 cards have no script yet", read.problem(library.registry()));
        String id = decks.create("Monocles", null, null, read).deck().getUuid();
        assertEquals(read, decks.visible(id).cards());
        DeckOption o = DeckShelf.find(shelf.options(), id);
        assertFalse(o.playable());
        String text = read.text("Monocles", null, null, library.registry());
        assertTrue(text.contains("Library (5 cards)") && text.contains("Equipment (2)\n-------------\n2x Monocle of Clarity"), text);
        assertEquals(read, Cards.of(DeckImport.read("x.txt", text, library.registry()).getFirst()));
        assertEquals(List.of("+1 Monocle of Clarity"), read.with(101240, 1).since(read, library.registry()));
        assertEquals(new Cards(Map.of(), Map.of(101240, 2), List.of("1x Monocle of Obscurity")), Cards.of("", "", "2x Monocle of Clarity\n1x Monocle of Obscurity"));
    }
}
