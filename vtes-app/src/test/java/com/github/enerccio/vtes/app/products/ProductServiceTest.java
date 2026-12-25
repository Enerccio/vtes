package com.github.enerccio.vtes.app.products;

import com.github.enerccio.llm.commons.domain.security.model.User;
import com.github.enerccio.llm.commons.domain.security.service.UserService;
import com.github.enerccio.vtes.app.cards.CustomCardService;
import com.github.enerccio.vtes.app.cards.CustomSetService;
import com.github.enerccio.vtes.app.cards.Skeleton;
import com.github.enerccio.vtes.app.decks.AppContext;
import com.github.enerccio.vtes.app.decks.Cards;
import com.github.enerccio.vtes.app.decks.DeckImport;
import com.github.enerccio.vtes.app.decks.DeckShelf;
import com.github.enerccio.vtes.app.decks.Known;
import com.github.enerccio.vtes.app.products.Products.Shown;
import com.github.enerccio.vtes.cards.CardType;
import com.github.enerccio.vtes.engine.CardRegistry;
import com.github.enerccio.vtes.engine.CardSets;
import com.github.enerccio.vtes.engine.DeckList;
import com.github.enerccio.vtes.engine.Rarity;
import com.github.enerccio.vtes.engine.draft.ProductPlan;
import com.github.enerccio.vtes.engine.draft.ProductPlan.From;
import com.github.enerccio.vtes.engine.draft.ProductPlan.Pool;
import com.github.enerccio.vtes.engine.draft.ProductPlan.Slot;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The users' products for drafts in the app's own Spring context: who sees and changes what, lists as people paste them, and files. */
class ProductServiceTest {

    private static final int BLOOD_DOLL = 100199;

    @TempDir
    Path data;

    private AppContext context;
    private ProductService service;
    private Products products;
    private User anna;
    private User bob;

    @BeforeEach
    void start() throws Exception {
        context = new AppContext(data);
        service = context.bean(ProductService.class);
        products = context.bean(Products.class);
        anna = user("anna");
        context.as(anna);
        bob = user("bob");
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

    private int card(String name, boolean shared) throws Exception {
        CustomCardService cards = context.bean(CustomCardService.class);
        var c = cards.create(name, Skeleton.ACTION).card();
        cards.publish(c.getUuid(), null);
        cards.share(c.getUuid(), shared);
        return c.getNumber();
    }

    private CardRegistry registry() {
        return context.bean(DeckShelf.class).known(List.of()).registry();
    }

    private static Contents cube(Map<Integer, Integer> cards) {
        return Contents.of(ProductPlan.cube(cards, 1));
    }

    @Test
    void aProductIsItsOwnersUntilItIsShared() throws Exception {
        String uuid = service.create(" My  cube ", " About it ", cube(Map.of(BLOOD_DOLL, 3))).getUuid();
        assertEquals("My cube", service.own(uuid).getName());
        assertEquals("About it", service.own(uuid).getDescription());
        assertThrows(IllegalArgumentException.class, () -> service.create(" ", null, cube(Map.of())));
        assertThrows(IllegalArgumentException.class, () -> service.fill(uuid, cube(Map.of(BLOOD_DOLL, 501))));
        assertThrows(IllegalArgumentException.class, () -> service.fill(uuid, Contents.of(ProductPlan.cube(Map.of(), 0))));

        context.as(bob);
        assertNull(products.find(uuid));
        assertEquals(List.of(), products.shared());
        assertThrows(IllegalArgumentException.class, () -> products.product(uuid));
        for (org.junit.jupiter.api.function.Executable e : List.<org.junit.jupiter.api.function.Executable>of(() -> service.fill(uuid, cube(Map.of())), () -> service.describe(uuid, "x", null),
                () -> service.share(uuid, true), () -> service.trash(uuid, true), () -> service.remove(uuid))) {
            assertThrows(IllegalArgumentException.class, e);
        }
        context.as(anna);
        service.share(uuid, true);
        context.as(bob);
        Shown s = products.shared().getFirst();
        assertEquals("anna", s.owner());
        assertFalse(s.mine());
        assertEquals(List.of(List.of(BLOOD_DOLL)), products.product(uuid).open(1, 1));
        assertThrows(IllegalArgumentException.class, () -> service.fill(uuid, cube(Map.of())), "shared is not given away");
        String copy = products.copy(s).getUuid();
        service.fill(copy, cube(Map.of(BLOOD_DOLL, 9)));
        assertFalse(service.own(copy).isShared());

        context.as(anna);
        assertEquals(Map.of(BLOOD_DOLL, 3), service.own(uuid).contents().plan().cards());
        service.trash(uuid, true);
        assertEquals(List.of(), products.own());
        assertEquals(List.of("My cube"), service.thrown().stream().map(StoredProduct::getName).toList());
        context.as(bob);
        assertNull(products.find(uuid));
        assertThrows(IllegalArgumentException.class, () -> service.trash(uuid, false));
        context.as(anna);
        service.trash(uuid, false);
        assertEquals("My cube", products.own().getFirst().name());
        assertThrows(IllegalArgumentException.class, () -> service.remove(uuid), "only from the trash");
        service.trash(uuid, true);
        service.remove(uuid);
        assertEquals(List.of(), service.thrown());
    }

    @Test
    void aSharedProductHasOnlyTheCardsItsViewerMaySee() throws Exception {
        int open = card("Open Card", true);
        int secret = card("Secret Card", false);
        CustomSetService sets = context.bean(CustomSetService.class);
        CustomCardService cards = context.bean(CustomCardService.class);
        String set = sets.create("My set").getUuid();
        List<String> uuids = cards.own().stream().map(o -> o.card().getUuid()).toList();
        sets.add(set, uuids);
        sets.rarity(uuids, Rarity.COMMON);
        String cube = service.create("Cube", null, cube(Map.of(open, 1, secret, 1, BLOOD_DOLL, 1))).getUuid();
        String boosters = service.create("Boosters", null, Contents.of(ProductPlan.boosters(List.of(new Slot(2, Pool.set(set, Rarity.COMMON)))))).getUuid();
        service.share(cube, true);
        service.share(boosters, true);
        assertEquals(List.of("Secret Card"), products.unshared(products.find(cube).contents().named()));
        assertEquals(3, products.find(cube).contents().plan().all(products.stock()).size());
        assertEquals(Set.of(open, secret), Set.copyOf(products.product(boosters).open(1, 1).getFirst()));

        context.as(bob);
        Shown his = products.find(cube);
        assertEquals(Set.of(open, BLOOD_DOLL), his.contents().plan().all(products.stock()));
        assertEquals(Set.of(secret), his.contents().plan().missing(products.stock()));
        assertFalse(products.known(Set.of(secret)).name(secret).contains("Secret"), "its name is not told");
        assertThrows(IllegalArgumentException.class, () -> products.product(boosters), "the set isn't shared");
        context.as(anna);
        sets.share(set, true);
        context.as(bob);
        assertEquals(List.of(open, open), products.product(boosters).open(1, 1).getFirst());
        assertEquals(1, sets.rated().size());
        assertEquals("anna", sets.rated().getFirst().owner());
    }

    @Test
    void whatIsKeptIsTheSamePlan() throws Exception {
        ProductPlan plan = new ProductPlan(ProductPlan.Kind.BOOSTERS, Map.of(BLOOD_DOLL, 2), Map.of(BLOOD_DOLL, Optional.empty(), 100001, Optional.of(Rarity.RARE)), 11, 0,
                List.of(new Slot(7, Pool.set("CE", Rarity.COMMON).only(false)), new Slot(1, new Pool(From.LIST, null, Set.of(), null, CardType.MASTER, Map.of(BLOOD_DOLL, 4)), 1, 8, null),
                        new Slot(2, Pool.product(Rarity.RARE, Rarity.UNCOMMON), 3, 4, Pool.set("SW", Rarity.VAMPIRE).only(true))));
        Contents c = new Contents(plan, List.of("2x Nothing"));
        String uuid = service.create("All of it", null, c).getUuid();
        assertEquals(c, service.own(uuid).contents());
        ProductPlan cube = ProductPlan.cube(Map.of(BLOOD_DOLL, 2), 15).withSize(15, 3);
        service.fill(uuid, Contents.of(cube));
        assertEquals(cube, service.own(uuid).contents().plan());

        Contents.File f = Contents.file(c.file("All of it", "Words", Known.official(registry())).getBytes(StandardCharsets.UTF_8), registry());
        assertEquals(new Contents.File("All of it", "Words", c), f);
        for (String bad : List.of("", "x", "{}", "[]", "null", "{\"vtesProduct\": 1}", "{\"vtesProduct\": 2, \"kind\": \"CUBE\"}", "{\"vtesProduct\": 1, \"kind\": \"CUBE\", \"size\": -4}",
                "{\"vtesProduct\": 1, \"kind\": \"CUBE\", \"cards\": {\"100199\": 9999}}", "{\"vtesProduct\": 1, \"kind\": \"BOOSTERS\", \"slots\": [{\"count\": 1}]}")) {
            assertThrows(IllegalArgumentException.class, () -> Contents.file(bad.getBytes(StandardCharsets.UTF_8), registry()), bad);
        }
    }

    /** A custom card is known by its number on one server only. */
    @Test
    void aFileFromElsewhereNamesWhatIsNotHere() throws Exception {
        int mine = card("Mine", false);
        String file = cube(Map.of(mine, 2, BLOOD_DOLL, 1)).file("Cube", null, products.known(Set.of(mine)));
        assertEquals(Map.of(mine, 2, BLOOD_DOLL, 1), Contents.file(file.getBytes(StandardCharsets.UTF_8), registry()).contents().plan().cards());
        Contents other = Contents.file(file.replace("\"Mine\"", "\"Theirs\"").getBytes(StandardCharsets.UTF_8), registry()).contents();
        assertEquals(Map.of(BLOOD_DOLL, 1), other.plan().cards());
        assertEquals(List.of("2x Theirs (custom " + mine + ")"), other.missing());
        assertEquals(List.of("3x card 7"), Contents.file("{\"vtesProduct\": 1, \"kind\": \"CUBE\", \"cards\": {\"7\": 3}}".getBytes(StandardCharsets.UTF_8), registry()).contents().missing());
    }

    private Cards read(String text) {
        return DeckImport.read("", CardLines.list(text, registry()), registry()).stream().map(Cards::of).reduce(Cards.NONE, Cards::plus);
    }

    @Test
    void aListMayBeTypedAsPeopleDo() {
        Cards c = read("""
                Blood Doll
                3 Govern the Unaligned
                2x Majesty
                Deflection x4
                4xVillein
                419 Operation
                The Barrens

                Nosuch Card
                2x Another That Isn't
                0x Blood Doll
                9999 Blood Doll
                Theo Bell (G6)
                """);
        assertEquals(1, c.count(BLOOD_DOLL));
        assertEquals(3, c.count(id("Govern the Unaligned")));
        assertEquals(2, c.count(id("Majesty")));
        assertEquals(4, c.count(id("Deflection")));
        assertEquals(4, c.count(id("Villein")));
        assertEquals(1, c.count(id("419 Operation")));
        assertEquals(1, c.count(id("Barrens, The")));
        assertEquals(1, c.crypt().size());
        assertEquals(List.of("1x Nosuch Card", "2x Another That Isn't", "1x 0x Blood Doll", "1x 9999 Blood Doll"), c.missing());
    }

    private int id(String name) {
        return registry().names().find(name, null, false).getFirst().id();
    }

    @Test
    void aDeckListIsAListToo() throws Exception {
        Shown third = products.find("official:KoT");
        Map<Integer, Integer> all = third.contents().plan().all(products.stock()).stream().collect(Collectors.toMap(c -> c, c -> 1 + c % 3));
        Contents cube = cube(all);
        String text = cube.cards(registry()).text("A cube", "Someone", "3 words\nMajesty", registry());
        assertEquals(all, read(text).all());
        assertEquals(List.of(), read(text).missing());
        // the names alone, one a line, as a cube of single cards is written
        String names = String.join("\n", all.keySet().stream().map(id -> CardSets.card(id).name() + (CardSets.card(id).crypt() ? " (G" + CardSets.card(id).group() + ")" : "")).toList());
        assertEquals(all.keySet(), read(names).all().keySet());
        assertEquals(List.of(), read(names).missing());
        assertTrue(read(names).all().values().stream().allMatch(n -> n == 1));
    }

    @Test
    void theOfficialBoostersAreThere() throws Exception {
        assertEquals(25, products.official().size());
        Shown k = products.find("official:KoT");
        assertEquals("Keepers of Tradition", k.name());
        assertEquals(11, products.product(k.id()).open(1, 5).getFirst().size());
        String copy = products.copy(k).getUuid();
        assertEquals(products.product(k.id()).open(4, 9), products.product(copy).open(4, 9));
        assertNull(products.find("official:V5"));
        assertNull(products.find("official:"));
    }
}
