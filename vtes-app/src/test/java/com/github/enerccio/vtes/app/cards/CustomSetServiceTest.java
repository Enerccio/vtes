package com.github.enerccio.vtes.app.cards;

import com.github.enerccio.llm.commons.domain.security.model.User;
import com.github.enerccio.llm.commons.domain.security.service.UserService;
import com.github.enerccio.vtes.app.cards.CustomCardService.Own;
import com.github.enerccio.vtes.app.cards.draw.ArtReaderTest;
import com.github.enerccio.vtes.app.decks.AppContext;
import com.github.enerccio.vtes.engine.Rarity;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The users' sets in the app's own Spring context: order and numbers, what a published card keeps of them, who sees what, and a set as a file. */
class CustomSetServiceTest {

    static final Look.Print PRINT = new Look.Print(true, true, null, null, null, null);

    @TempDir
    Path data;

    private AppContext context;
    private CustomCardService cards;
    private CustomSetService sets;
    private CustomCardImages images;
    private User anna;
    private User bob;

    @BeforeEach
    void start() throws Exception {
        context = new AppContext(data);
        cards = context.bean(CustomCardService.class);
        sets = context.bean(CustomSetService.class);
        images = context.bean(CustomCardImages.class);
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

    /** A card with a script that works, whose look has what is given. */
    private String card(String name, Look.Print print) throws Exception {
        Own o = cards.create(name, false);
        cards.draft(o.card().getUuid(), "card %d \"%s\" { traits { type: [MASTER] text: \"Gain 1 pool.\" } effect { gain_pool(you, 1) } }".formatted(o.card().getNumber(), name),
                Look.DEFAULT.print(print));
        return o.card().getUuid();
    }

    private String names(String set) throws Exception {
        return String.join(" ", sets.cards(set).stream().map(o -> o.place().number() + o.card().getName().substring(5)).toList());
    }

    private String set(String name, String... which) throws Exception {
        String s = sets.create(name).getUuid();
        List<String> ids = new ArrayList<>();
        for (String w : which) {
            ids.add(card("Test " + w, PRINT));
        }
        sets.add(s, ids);
        return s;
    }

    private String id(String set, String name) throws Exception {
        return sets.cards(set).stream().filter(o -> o.card().getName().equals("Test " + name)).findFirst().orElseThrow().card().getUuid();
    }

    @Test
    void theOrderIsTheUsersAndTheNumbersFollow() throws Exception {
        String s = set("Night", "a", "b", "c", "d", "e");
        assertEquals("1a 2b 3c 4d 5e", names(s));
        assertEquals("1/5", sets.cards(s).getFirst().printed().number());
        sets.move(s, List.of(id(s, "e")), 1);
        assertEquals("1e 2a 3b 4c 5d", names(s));
        sets.move(s, List.of(id(s, "c"), id(s, "a")), 99);
        assertEquals("1e 2b 3d 4a 5c", names(s), "in the order they had");
        sets.move(s, List.of(id(s, "b")), 3);
        assertEquals("1e 2d 3b 4a 5c", names(s));
        sets.move(s, List.of(id(s, "b")), -7);
        assertEquals("1b 2e 3d 4a 5c", names(s));

        sets.add(s, List.of(id(s, "e"), card("Test f", PRINT)));
        assertEquals("1b 2e 3d 4a 5c 6f", names(s), "one that is in it stays where it is");
        String thrown = id(s, "e");
        cards.trash(thrown, true);
        assertEquals("1b 2d 3a 4c 5f", names(s));
        cards.trash(thrown, false);
        assertEquals("1b 2e 3d 4a 5c 6f", names(s));

        String other = sets.create("Day").getUuid();
        sets.rarity(List.of(id(s, "d"), id(s, "a")), Rarity.RARE);
        String d = id(s, "d");
        sets.add(other, List.of(d));
        assertEquals("1b 2e 3a 4c 5f", names(s), "a card is in one set");
        assertEquals("1d", names(other));
        assertEquals(Rarity.RARE, cards.own(d).card().getRarity());
        sets.takeOut(List.of(d));
        assertNull(cards.own(d).place());
        assertNull(cards.own(d).card().getRarity());
        assertEquals(List.of("Day 0", "Night 5"), sets.own().stream().map(c -> c.set().getName() + " " + c.cards()).toList());
    }

    @Test
    void aFormatAndANameArePutInOrder() throws Exception {
        String s = set("  Night ", "a", "b");
        sets.change(s, " Night ", " N ", "No. {position} of {total}");
        assertEquals("No. 1 of 2", sets.cards(s).getFirst().printed().number());
        assertEquals("N", sets.own(s).getAbbreviation());
        sets.change(s, "Night", null, CustomSet.FORMAT);
        assertNull(sets.own(s).getFormat());
        for (String bad : List.of("just text", "{position}".repeat(9))) {
            assertThrows(IllegalArgumentException.class, () -> sets.change(s, "Night", null, bad));
        }
        assertThrows(IllegalArgumentException.class, () -> sets.change(s, " ", null, null));
        assertThrows(IllegalArgumentException.class, () -> sets.change(s, "x".repeat(61), null, null));
        assertThrows(IllegalArgumentException.class, () -> sets.create(null));
    }

    @Test
    void aPublishedCardKeepsTheNumberItWasPublishedWith() throws Exception {
        String s = set("Night", "a", "b", "c");
        String plain = card("Test d", null);
        sets.add(s, List.of(plain));
        images.symbol(s, ArtReaderTest.png(100, 60, BufferedImage.TYPE_INT_ARGB));
        String symbol = sets.own(s).getSymbol();
        SetPublisher publisher = context.bean(SetPublisher.class);
        SetPublisher.Plan plan = publisher.plan(s, _ -> { });
        assertEquals(4, plan.ready().size());
        assertEquals(4, publisher.publish(plan.ready(), null, () -> false, _ -> { }).published());
        String a = id(s, "a");
        Own before = cards.own(a);
        assertEquals(new Printed("1/4", symbol), before.published().printed());
        assertEquals(Printed.NONE, cards.own(plain).published().printed(), "its look asks for nothing");
        String key = images.key(anna, before.card().getNumber());
        Date then = new Date();
        assertEquals(4, publisher.plan(s, _ -> { }).published());

        // everything of the set changes: what is published stays as it is
        sets.move(s, List.of(a), 4);
        images.symbol(s, ArtReaderTest.png(90, 90, BufferedImage.TYPE_INT_RGB));
        assertNotEquals(symbol, sets.own(s).getSymbol());
        Own after = cards.own(a);
        assertFalse(after.changed());
        assertTrue(after.renumbered());
        assertEquals("4/4", after.printed().number());
        assertEquals(new Printed("1/4", symbol), after.published().printed());
        assertEquals(key, images.key(anna, after.card().getNumber()));
        assertNotNull(images.symbol(symbol), "a published card still shows the old one");
        plan = publisher.plan(s, _ -> { });
        assertEquals(List.of("Test b", "Test c", "Test a"), plan.renumbered().stream().map(o -> o.card().getName()).toList());
        assertEquals(1, plan.published());
        publisher.publish(plan.renumbered(), "new numbers", () -> false, _ -> { });
        assertEquals(2, cards.own(a).published().getNumber());
        assertEquals("4/4", cards.own(a).published().printed().number());
        assertEquals(1, cards.versions(a).getLast().getNumber());
        assertEquals("1/4", cards.versions(a).getLast().printed().number());
        assertNotEquals(key, images.key(anna, after.card().getNumber()));
        assertEquals(List.of(), context.bean(CustomCards.class).since(anna, List.of(after.card().getNumber()), then), "a new number is no new card");

        cards.draft(plain, "card 5 no {", Look.DEFAULT);
        plan = publisher.plan(s, _ -> { });
        assertEquals("Test d", plan.held().getFirst().card().card().getName());
        assertFalse(plan.held().getFirst().why().isEmpty());
        assertEquals(1, publisher.publish(List.of(cards.own(plain)), null, () -> false, _ -> { }).held().size());
    }

    @Test
    void whatIsNotFinishedIsNotPublished() throws Exception {
        String a = card("Test a", null);
        cards.unfinished(a, " Write the rules. ");
        assertTrue(cards.obstacles(a).getFirst().contains("Write the rules."));
        assertThrows(IllegalArgumentException.class, () -> cards.publish(a, null));
        cards.unfinished(a, null);
        assertEquals(1, cards.publish(a, null).getNumber());
    }

    @Test
    void aSetIsItsOwnersAndASharedOneShowsOnlyWhatOneMaySee() throws Exception {
        String s = set("Night", "a", "b", "c");
        String a = id(s, "a");
        String c = id(s, "c");
        for (String x : List.of(a, id(s, "b"), c)) {
            cards.publish(x, null);
        }
        cards.share(a, true);
        cards.share(c, true);
        images.symbol(s, ArtReaderTest.png(60, 60, BufferedImage.TYPE_INT_ARGB));

        context.as(bob);
        assertNull(sets.own(s));
        assertNull(sets.visible(s), "not shared");
        assertNull(images.symbolOf(s));
        assertEquals(List.of(), sets.shared());
        assertEquals(List.of(), sets.cards(s));
        for (org.junit.jupiter.api.function.Executable no : List.<org.junit.jupiter.api.function.Executable>of(() -> sets.change(s, "Mine", null, null), () -> sets.share(s, true),
                () -> sets.add(s, List.of()), () -> sets.move(s, List.of(a), 1), () -> sets.rarity(List.of(a), Rarity.RARE), () -> sets.takeOut(List.of(a)), () -> sets.trash(s, true),
                () -> sets.remove(s), () -> images.symbol(s, null), () -> context.bean(SetFile.class).write(s, new ByteArrayOutputStream()))) {
            assertThrows(IllegalArgumentException.class, no);
        }
        String mine = sets.create("Mine").getUuid();
        assertThrows(IllegalArgumentException.class, () -> sets.add(mine, List.of(a)), "somebody else's card");

        context.as(anna);
        sets.share(s, true);
        context.as(bob);
        CustomSetService.Shown shown = sets.shared().getFirst();
        assertEquals(List.of("Test a", "Test c"), shown.cards().stream().map(CustomCardService.Published::name).toList());
        assertEquals("anna", shown.owner());
        assertFalse(sets.visible(s).mine());
        assertNotNull(images.symbolOf(s));
        context.as(anna);
        cards.share(a, false);
        cards.share(c, false);
        context.as(bob);
        assertEquals(List.of(), sets.shared(), "a set with nothing to see is not listed");
        context.as(anna);
        assertEquals(3, sets.visible(s).cards().size());
        assertEquals(List.of(), sets.shared(), "one's own is not among the others'");
    }

    @Test
    void aSetGoesWithoutItsCards() throws Exception {
        String s = set("Night", "a", "b");
        String a = id(s, "a");
        images.symbol(s, ArtReaderTest.png(60, 60, BufferedImage.TYPE_INT_ARGB));
        assertThrows(IllegalArgumentException.class, () -> sets.remove(s), "not in the trash");
        sets.trash(s, true);
        assertNull(cards.own(a).place());
        assertEquals(Printed.NONE, cards.own(a).printed());
        assertEquals(List.of("Night"), sets.thrown().stream().map(CustomSet::getName).toList());
        assertNull(sets.visible(s));
        sets.trash(s, false);
        assertEquals("1a 2b", names(s));
        sets.trash(s, true);
        sets.remove(s);
        assertEquals(List.of(), sets.thrown());
        assertNull(cards.own(a).place());
        String next = sets.create("Day").getUuid();
        sets.add(next, List.of(a));
        assertEquals("1a", names(next));
    }

    @Test
    void aSetAsAFileAndBack() throws Exception {
        String s = set("Night", "a", "b", "c");
        sets.change(s, "Night", "N", "{position}|{total}");
        images.symbol(s, ArtReaderTest.png(60, 40, BufferedImage.TYPE_INT_ARGB));
        String a = id(s, "a");
        String b = id(s, "b");
        images.art(a, ArtReaderTest.png(400, 300, BufferedImage.TYPE_INT_RGB));
        images.clan(b, ArtReaderTest.png(50, 50, BufferedImage.TYPE_INT_ARGB));
        assertNotNull(cards.own(b).card().look().clan());
        cards.unfinished(b, "The second half.");
        sets.rarity(List.of(b), Rarity.UNCOMMON);
        Path file = data.resolve("set.zip");
        try (var out = Files.newOutputStream(file)) {
            context.bean(SetFile.class).write(s, out);
        }
        byte[] bytes = Files.readAllBytes(file);

        context.as(bob);
        CardImport imports = context.bean(CardImport.class);
        CardImport.Preview p = imports.preview(ImportFile.open(file));
        assertFalse(Files.exists(file), "nothing is left on the disk");
        assertTrue(p.rows().stream().allMatch(r -> r.status() == CardImport.Status.NEW && r.errors().isEmpty()));
        CardImport.Result r = imports.run(p, p.rows(), () -> false, _ -> { });
        assertEquals(List.of(), r.troubles());
        assertEquals(3, r.made());
        String copy = r.sets().get("Night");
        assertEquals("1a 2b 3c", names(copy));
        assertEquals("1|3", sets.cards(copy).getFirst().printed().number());
        assertEquals("N", sets.own(copy).getAbbreviation());
        assertNotNull(images.symbolOf(copy));
        assertNotNull(images.art(id(copy, "a")));
        assertNotNull(images.clan(id(copy, "b")));
        assertEquals(Rarity.UNCOMMON, cards.own(id(copy, "b")).card().getRarity());
        assertEquals("The second half.", cards.own(id(copy, "b")).card().getUnfinished());
        Files.write(file, bytes);
        assertTrue(imports.preview(ImportFile.open(file)).rows().stream().allMatch(x -> x.status() == CardImport.Status.SAME));

        context.as(anna);
        Files.write(file, bytes);
        assertTrue(imports.preview(ImportFile.open(file)).rows().stream().allMatch(x -> x.there() != null && !x.wanted()), "one's own cards don't double");
    }
}
