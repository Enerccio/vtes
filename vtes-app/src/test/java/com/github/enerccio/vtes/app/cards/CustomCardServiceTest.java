package com.github.enerccio.vtes.app.cards;

import com.github.enerccio.llm.commons.domain.security.model.User;
import com.github.enerccio.llm.commons.domain.security.service.UserService;
import com.github.enerccio.llm.commons.domain.service.CleanupService;
import com.github.enerccio.vtes.bots.CardCheck;
import com.github.enerccio.vtes.app.play.LiveGame;
import com.github.enerccio.vtes.app.replay.Bot;
import com.github.enerccio.vtes.app.replay.ReplayService;
import com.github.enerccio.vtes.dsl.ir.Ir;
import com.github.enerccio.vtes.app.cards.CustomCardService.Own;
import com.github.enerccio.vtes.app.cards.CustomCardService.Published;
import com.github.enerccio.vtes.app.cards.draw.ArtReaderTest;
import com.github.enerccio.vtes.app.cards.draw.CardPainter;
import com.github.enerccio.vtes.app.decks.AppContext;
import com.github.enerccio.vtes.app.decks.Cards;
import com.github.enerccio.vtes.app.replay.CardLibrary;
import com.github.enerccio.vtes.app.replay.GameCards;
import com.github.enerccio.vtes.dsl.CardScripts;
import com.github.enerccio.vtes.dsl.compile.CustomChecks;
import com.github.enerccio.vtes.dsl.ir.Ir;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The users' cards in the app's own Spring context: what the owner does, what another user sees of it, and what is left when a card is gone. */
class CustomCardServiceTest {

    @TempDir
    static Path data;

    private static AppContext context;
    private static CustomCardService service;
    private static CustomCards registries;
    private static CustomCardImages images;
    private static CardLibrary library;
    private static User anna;
    private static User bob;

    @BeforeAll
    static void start() throws Exception {
        context = new AppContext(data);
        service = context.bean(CustomCardService.class);
        registries = context.bean(CustomCards.class);
        images = context.bean(CustomCardImages.class);
        library = context.bean(CardLibrary.class);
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

    private static String master(int number, String name, int pool) {
        return """
                card %d "%s" {
                  traits {
                    type: [MASTER]
                    text: \"""Gain %d pool.\"""
                  }
                  effect { gain_pool(you, %d) }
                }
                """.formatted(number, name, pool, pool);
    }

    /** A published card of the current user. */
    private static Own published(String name, int pool) throws Exception {
        Own o = service.create(name, false);
        service.draft(o.card().getUuid(), master(o.card().getNumber(), name, pool), null);
        service.publish(o.card().getUuid(), null);
        return service.own(o.card().getUuid());
    }

    private static Cards deck(int... cards) {
        Cards c = Cards.NONE;
        Map<Integer, Integer> all = new java.util.HashMap<>();
        for (int id : cards) {
            all.put(id, 2);
        }
        return new Cards(c.crypt(), all, List.of());
    }

    @Test
    void decksHaveTheLastPublishedVersionWhateverTheDraftIs() throws Exception {
        context.as(anna);
        Own o = service.create("Blood Rain", false);
        String id = o.card().getUuid();
        int number = o.card().getNumber();
        assertTrue(CustomChecks.FIRST_ID <= number);
        assertNull(o.published());
        assertFalse(registries.of(anna).find(number).isPresent());
        assertEquals("Blood Rain is not published yet.", registries.why(anna, number));

        service.draft(id, "card oh no {", null); // kept as it is
        assertEquals("card oh no {", service.own(id).card().getDraft());
        assertFalse(service.obstacles(id).isEmpty());
        assertThrows(IllegalArgumentException.class, () -> service.publish(id, null));

        service.draft(id, master(number, "Blood Rain", 1), new Look(null, null, "It rains.", "Me", null, null, null, null, null));
        assertEquals(List.of(), service.obstacles(id));
        assertEquals(1, service.publish(id, "first").getNumber());
        assertEquals(1, service.publish(id, null).getNumber(), "nothing changed");
        assertFalse(service.own(id).changed());
        assertEquals("Gain 1 pool.", registries.of(anna).find(number).orElseThrow().traits().text());
        assertNull(registries.why(anna, number));

        service.draft(id, master(number, "Red Rain", 2), null);
        assertTrue(service.own(id).changed());
        assertEquals("Red Rain", service.own(id).card().getName());
        assertEquals("Blood Rain", registries.of(anna, List.of(deck(number))).find(number).orElseThrow().name());
        assertEquals(2, service.publish(id, null).getNumber());
        assertEquals("Red Rain", registries.of(anna, List.of(deck(number))).find(number).orElseThrow().name());
        List<CustomCardVersion> versions = service.versions(id);
        assertEquals(List.of(2, 1), versions.stream().map(CustomCardVersion::getNumber).toList());
        assertEquals("first", versions.getLast().getLabel());
        assertEquals("It rains.", versions.getLast().look().flavor());
        assertTrue(versions.getLast().getScript().contains("Gain 1 pool."));
        service.label(id, 1, " ");
        assertNull(service.versions(id).getLast().getLabel());
    }

    /** A crypt card stays one once it is published; the number in the script is the card's own. */
    @Test
    void theSideAndTheNumberOfACardStay() throws Exception {
        context.as(anna);
        Own o = service.create("Someone", true);
        String id = o.card().getUuid();
        assertTrue(o.card().isCrypt());
        assertEquals(List.of(), service.obstacles(id), "a new vampire is a card");
        service.draft(id, master(o.card().getNumber(), "Someone", 1), null);
        assertFalse(service.own(id).card().isCrypt(), "not published yet, it may change");
        service.publish(id, null);
        service.draft(id, Skeleton.BLANK_VAMPIRE.script(o.card().getNumber(), "Someone"), null);
        assertTrue(service.obstacles(id).getFirst().contains("library card, and stays one"), service.obstacles(id).toString());
        assertFalse(service.own(id).card().isCrypt());
        service.draft(id, master(o.card().getNumber() + 1, "Someone", 1), null);
        assertTrue(service.obstacles(id).getFirst().contains("the card's number is"));
    }

    @Test
    void othersSeeAndUseWhatIsSharedAndChangeNothing() throws Exception {
        context.as(anna);
        Own own = published("Hers Alone", 1);
        String id = own.card().getUuid();
        int number = own.card().getNumber();
        images.art(id, ArtReaderTest.png(300, 200, BufferedImage.TYPE_INT_RGB));
        service.publish(id, null);
        service.notes(id, "Is one pool too much?", null);

        context.as(bob);
        assertNull(service.own(id));
        assertNull(service.visible(id));
        assertEquals(List.of(), service.versions(id));
        assertTrue(service.usable(bob).stream().noneMatch(p -> p.number() == number));
        assertFalse(registries.of(bob).find(number).isPresent());
        assertFalse(registries.of(bob, List.of(deck(number))).find(number).isPresent(), "nor through a deck that names it");
        assertEquals("The custom card " + number + " is not shared.", registries.why(bob, number), "its name is not told");
        assertNull(images.picture(bob, number));
        assertNull(images.url(bob, number));
        assertNull(images.draft(id));
        assertNull(images.draftKey(id));
        for (Refused r : List.<Refused>of(() -> service.draft(id, "x", null), () -> service.publish(id, null), () -> service.share(id, true), () -> service.trash(id, true),
                () -> service.remove(id), () -> service.notes(id, "x", null), () -> service.label(id, 1, "x"), () -> service.art(id, null), () -> images.noArt(id), () -> images.art(id),
                () -> images.art(id, ArtReaderTest.png(300, 200, BufferedImage.TYPE_INT_RGB)), () -> service.copy(number), () -> images.copy(number), () -> service.obstacles(id))) {
            assertThrows(IllegalArgumentException.class, r::run);
        }
        assertThrows(SecurityException.class, () -> service.save(own.card()));

        context.as(anna);
        service.share(id, true);
        service.draft(id, master(number, "Secret Plans", 9), null);

        context.as(bob);
        Published p = service.visible(id);
        assertEquals("Hers Alone", p.name());
        assertEquals("anna", p.owner());
        assertFalse(p.mine());
        assertTrue(service.shared().stream().anyMatch(s -> s.number() == number));
        assertEquals("Hers Alone", registries.of(bob).find(number).orElseThrow().name(), "the draft stays hers");
        assertNotNull(images.picture(bob, number));
        assertNull(images.draft(id));
        assertThrows(IllegalArgumentException.class, () -> service.publish(id, null));

        // a copy is his own: another number, the art copied
        Own copy = images.copy(number);
        assertEquals("A copy of Hers Alone", copy.card().getName());
        assertEquals("bob", copy.card().getOwner().getLogin());
        assertNotEquals(number, copy.card().getNumber());
        assertEquals(number, copy.card().getCopiedFrom());
        assertNull(copy.card().getNotes());
        assertNotNull(images.art(copy.card().getUuid()));
        assertEquals(List.of(), service.obstacles(copy.card().getUuid()));

        context.as(anna);
        service.share(id, false);
        context.as(bob);
        assertNull(service.visible(id));
        assertEquals("Hers Alone is not shared any more, or it was deleted.", registries.why(bob, number));
        assertNotNull(images.art(copy.card().getUuid()));
    }

    /** Two windows on one card: what the one hasn't seen it doesn't write over, neither the draft nor the notes. */
    @Test
    void aStaleWindowWritesNothingOver() throws Exception {
        context.as(anna);
        Own first = service.create("Two Windows", false);
        String id = first.card().getUuid();
        int n = first.card().getNumber();
        Own second = service.draft(id, master(n, "Two Windows", 2), null, first.state());
        assertThrows(CustomCardService.Stale.class, () -> service.draft(id, master(n, "Two Windows", 3), null, first.state()));
        assertTrue(service.own(id).card().getDraft().contains("Gain 2 pool."));
        images.art(id, ArtReaderTest.png(300, 200, BufferedImage.TYPE_INT_RGB));
        assertThrows(CustomCardService.Stale.class, () -> service.draft(id, master(n, "Two Windows", 3), null, second.state()), "the art is part of it");
        service.draft(id, master(n, "Two Windows", 3), null, service.own(id).state());
        service.notes(id, "a", "");
        assertThrows(CustomCardService.Stale.class, () -> service.notes(id, "b", ""));
        service.notes(id, "b", "a");
        assertEquals("b", service.own(id).card().getNotes());
    }

    @Test
    void aVersionBecomesTheDraftAgain() throws Exception {
        context.as(anna);
        Own o = published("Once More", 1);
        String id = o.card().getUuid();
        service.draft(id, master(o.card().getNumber(), "Once Less", 4), new Look(null, null, "New.", null, null, null, null, null, null));
        assertTrue(service.own(id).changed());
        Own back = service.restore(id, 1);
        assertFalse(back.changed());
        assertEquals("Once More", back.card().getName());
        assertNull(back.card().look().flavor());
        assertThrows(IllegalArgumentException.class, () -> service.restore(id, 2));
    }

    /** While a card is in the trash its name can be taken: it stays there until the name is free again. */
    @Test
    void aRestoredCardHasItsNameForItself() throws Exception {
        context.as(anna);
        String old = published("Phoenix", 1).card().getUuid();
        service.trash(old, true);
        String now = published("Phoenix", 2).card().getUuid();
        assertTrue(assertThrows(IllegalArgumentException.class, () -> service.trash(old, false)).getMessage().contains("another card named Phoenix"));
        assertTrue(service.thrown().stream().anyMatch(c -> c.getUuid().equals(old)));
        service.trash(now, true);
        service.trash(old, false);
        assertNotNull(service.own(old));
    }

    /** What a new card can begin as: each can be published at once, and does what it says. */
    @Test
    void theCardsToBeginWithWork() throws Exception {
        context.as(anna);
        for (Skeleton k : Skeleton.values()) {
            Own o = service.create("My " + k.title().replace(":", "") + " " + k.ordinal(), k);
            assertEquals(k.crypt(), o.card().isCrypt());
            var r = com.github.enerccio.vtes.dsl.CardScripts.compileCustom(o.card().getNumber(), o.card().getDraft(), null);
            assertEquals(List.of(), service.obstacles(o.card().getUuid()), k + "\n" + o.card().getDraft());
            assertEquals(List.of(), r.diagnostics(), k.toString());
            if (!k.blank()) {
                var registry = library.registry().with(r.scripts().cards());
                CardCheck.Report c = CardCheck.run(registry, o.card().getNumber(), 60_000);
                assertTrue(c.passed(), k + ": " + c);
            }
        }
    }

    /** A draft is tried in a game, unpublished: its deal has the card at hand, and the replay begins where the card is used. */
    @Test
    void aDraftIsTriedInAGame() throws Exception {
        context.as(anna);
        CardTries tries = context.bean(CardTries.class);
        String id = service.create("Quick Money", Skeleton.MASTER).card().getUuid();
        Ir.CardProgram card = tries.draft(id);
        CardTries.Shown s = tries.watch(card, 1, () -> false);
        assertTrue(s.used(), s.note());
        var step = s.replay().steps().get(s.step());
        assertTrue(s.replay().log().subList(step.logFrom(), step.logTo()).stream().anyMatch(l -> l.contains("Quick Money")));
        assertFalse(s.table().decks().getFirst().name().contains("Quick Money"), "the player's name in the log would count as the card");
        assertTrue(s.replay().steps().getFirst().table().seats().getFirst().hand().stream().anyMatch(c -> c.cardId() == card.id()));
        LiveGame mine = LiveGame.start(library, new GameCards(s.table().registry(), Map.of()), s.table().decks(), java.util.Arrays.asList(null, Bot.RULES, Bot.RULES, Bot.RULES), 0, s.table().seed());
        assertTrue(mine.table().seats().getFirst().hand().stream().anyMatch(c -> c.name().equals("Quick Money")));

        CardTries.Shown v = tries.watch(tries.draft(service.create("Somebody New", Skeleton.VAMPIRE).card().getUuid()), 1, () -> false);
        assertTrue(v.used(), v.note());

        // one whose text never ends stops the game, and the reason names it; the table stays as it was
        service.draft(id, service.own(id).card().getDraft().replace("effect { gain_pool(you, 2) }", "effect { for each a: card in library(you) { for each b: card in library(you) { "
                + "for each c: card in library(you) { if you.pool" + " + you.pool".repeat(90) + " < 0 { gain_pool(you, 1) } } } } }"), null);
        s = tries.watch(tries.draft(id), 1, () -> false);
        assertTrue(s.replay().result().startsWith(ReplayService.STOPPED) && s.replay().result().contains("Quick Money"), s.replay().result());
        assertEquals(s.replay().steps().size() - 1, s.step());

        service.draft(id, "card oh", null);
        assertTrue(assertThrows(IllegalArgumentException.class, () -> tries.draft(id)).getMessage().contains("line 1"));
    }

    private interface Refused {
        void run() throws Exception;
    }

    @Test
    void namesOfOfficialCardsAreRefused() throws Exception {
        context.as(anna);
        Own o = service.create("Free", false);
        String id = o.card().getUuid();
        int n = o.card().getNumber();
        for (String name : List.of("Villein", "villéin", "Barrens, The", "Monocle of Clarity", "Theo Bell", "Mine (ADV)", "Mine (G2)", "Mine (custom 1000001)")) {
            service.draft(id, master(n, name, 1), null);
            assertEquals(1, service.obstacles(id).size(), name);
            assertThrows(IllegalArgumentException.class, () -> service.publish(id, null), name);
        }
        published("Taken by Me", 1);
        service.draft(id, master(n, "Taken by me!", 1), null);
        assertTrue(service.obstacles(id).getFirst().startsWith("You have another card named"));
        assertThrows(IllegalArgumentException.class, () -> service.create("a|b", false));
        assertThrows(IllegalArgumentException.class, () -> service.create("x".repeat(61), false));

        // an advanced version of a vampire has his name, but once in a group
        Ir.CardProgram advanced = library.registry().cards().stream().filter(c -> c.traits().crypt() && c.traits().advanced()).findFirst().orElseThrow();
        assertNotNull(CustomNames.problem(advanced.name(), advanced.traits()));
        Ir.CardProgram plain = library.registry().cards().stream().filter(c -> c.traits().crypt() && library.registry().cards().stream()
                .noneMatch(a -> a.traits().advanced() && a.name().equals(c.name()))).findFirst().orElseThrow();
        assertNotNull(CustomNames.problem(plain.name(), plain.traits()));
        assertNull(CustomNames.problem(plain.name(), advanced.traits()));

        // another user's card may have the name of mine
        context.as(bob);
        assertNotNull(published("Taken by Me", 3).published());
    }

    /** A draft can have anything in quotes on its first line; what is far too long for a name is none. */
    @Test
    void aNameWithoutEnd() {
        assertNull(ScriptText.name("card 1000001 \"" + "a".repeat(15_000) + "\" {"));
        assertEquals("Blood \"Tithe\"", ScriptText.name("// mine\ncard 1000001 \"Blood \\\"Tithe\\\"\" {"));
    }

    /** Copying any official card gives a card that can be published at once, under another name. */
    @Test
    void everyOfficialCardCanBeCopied() throws Exception {
        List<String> wrong = new ArrayList<>();
        for (Ir.CardProgram card : library.registry().cards()) {
            String name = ScriptText.copyName(card.name());
            CardScripts.Result r = CardScripts.compileCustom(1_000_000, ScriptText.copied(ScriptText.official(card), 1_000_000, name), card.traits().crypt());
            if (!r.ok() || !r.scripts().cards().getFirst().name().equals(name) || !r.scripts().cards().getFirst().traits().equals(card.traits())
                    || r.scripts().cards().getFirst().modes().size() != ScriptTextModes.of(card)) {
                wrong.add(card.id() + " " + card.name() + " " + r.errors());
            }
        }
        assertEquals(List.of(), wrong);
        context.as(bob);
        int govern = library.registry().byName("Govern the Unaligned").id();
        Own copy = service.copy(govern);
        assertEquals("A copy of Govern the Unaligned", copy.card().getName());
        assertEquals(govern, copy.card().getCopiedFrom());
        assertEquals(1, service.publish(copy.card().getUuid(), null).getNumber());
    }

    /** How many modes a card has before the registry adds the combined ones. */
    private static final class ScriptTextModes {
        static int of(Ir.CardProgram p) {
            return p.tags().contains("combine_modes") ? CardScripts.compile(Map.of("x", ScriptText.official(p)), null).scripts().cards().getFirst().modes().size() : p.modes().size();
        }
    }

    @Test
    void aNumberIsNeverGivenTwice() throws Exception {
        context.as(bob);
        Own last = published("Short Lived", 1);
        String id = last.card().getUuid();
        int number = last.card().getNumber();
        images.art(id, ArtReaderTest.png(300, 200, BufferedImage.TYPE_INT_RGB));
        assertNotNull(images.picture(bob, number));
        assertThrows(IllegalArgumentException.class, () -> service.remove(id), "not in the trash");
        service.trash(id, true);
        assertNull(service.own(id));
        assertFalse(registries.of(bob).find(number).isPresent());
        assertNull(images.picture(bob, number));
        assertEquals("Short Lived is in the trash.", registries.why(bob, number));
        service.trash(id, false);
        assertTrue(registries.of(bob).find(number).isPresent());
        service.trash(id, true);
        assertEquals(List.of(number), service.thrown().stream().map(CustomCard::getNumber).toList());
        assertTrue(Files.isDirectory(images.folder(number)));
        service.remove(id);
        assertEquals(List.of(), service.thrown());
        assertFalse(Files.exists(images.folder(number)), "its pictures go with it");
        assertEquals("Short Lived was deleted.", registries.why(bob, number));
        assertEquals("There is no custom card " + (number + 100) + ".", registries.why(bob, number + 100));
        Own next = service.create("Next", false);
        assertEquals(number + 1, next.card().getNumber());

        // the platform's own cleanup of everything that is deleted
        Own second = published("Cleaned Up", 1);
        images.art(second.card().getUuid(), ArtReaderTest.png(300, 200, BufferedImage.TYPE_INT_RGB));
        service.trash(second.card().getUuid(), true);
        context.as(anna);
        context.bean(CleanupService.class).purge();
        context.as(bob);
        assertEquals(List.of(), service.thrown());
        assertFalse(Files.exists(images.folder(second.card().getNumber())));
        assertEquals("Cleaned Up was deleted.", registries.why(bob, second.card().getNumber()));
        assertEquals(second.card().getNumber() + 1, service.create("After", false).card().getNumber());
        assertNotNull(service.own(next.card().getUuid()), "the others are untouched");
    }

    @Test
    void registriesAreSharedAndSavedGamesKeepTheirCards() throws Exception {
        context.as(anna);
        Own o = published("Kept in a Game", 1);
        int number = o.card().getNumber();
        assertSame(library.registry(), registries.of(anna, List.of(deck(101, 102))));
        assertSame(registries.of(anna, List.of(deck(number))), registries.of(anna, List.of(deck(number), deck(101))));
        String then = o.published().getScript();
        service.draft(o.card().getUuid(), master(number, "Kept in a Game", 5), null);
        service.publish(o.card().getUuid(), null);
        assertEquals("Gain 1 pool.", registries.of(Map.of(number, then)).find(number).orElseThrow().traits().text());
        assertEquals("Gain 5 pool.", registries.of(anna, List.of(deck(number))).find(number).orElseThrow().traits().text());
        assertThrows(IllegalArgumentException.class, () -> registries.of(Map.of(number, "card of a language long gone")));
    }

    /** The picture follows the version, the draft's is the owner's, and files nobody needs are deleted. */
    @Test
    void picturesFollowTheCard() throws Exception {
        context.as(anna);
        Own o = published("In the Picture", 1);
        String id = o.card().getUuid();
        int number = o.card().getNumber();
        CustomCardImages.Picture plain = images.picture(anna, number);
        BufferedImage drawn = ImageIO.read(new ByteArrayInputStream(plain.jpeg()));
        assertEquals(CardPainter.WIDTH, drawn.getWidth());
        assertEquals(CardPainter.HEIGHT, drawn.getHeight());
        assertEquals("card-image/" + number + ".jpg?v=" + plain.key(), images.url(anna, number));
        assertArrayEquals(plain.jpeg(), images.picture(anna, number).jpeg());

        images.art(id, ArtReaderTest.png(300, 200, BufferedImage.TYPE_INT_RGB));
        assertEquals(plain.key(), images.key(anna, number), "the draft's art is not the published card's");
        assertNotEquals(plain.key(), images.draftKey(id));
        assertEquals(images.draftKey(id), images.draft(id).key());
        service.publish(id, null);
        assertNotEquals(plain.key(), images.picture(anna, number).key());
        images.art(id, ArtReaderTest.png(301, 200, BufferedImage.TYPE_INT_RGB));
        images.art(id, ArtReaderTest.png(302, 200, BufferedImage.TYPE_INT_RGB));
        assertEquals(3, files(number), "a picture, the version's art and the draft's");
        images.noArt(id);
        assertNull(images.art(id));
        assertEquals(2, files(number));
        service.draft(id, "nothing to draw", null);
        assertNull(images.draft(id));
        assertNotNull(images.picture(anna, number));
    }

    private static long files(int number) throws Exception {
        try (Stream<Path> s = Files.list(images.folder(number))) {
            return s.count();
        }
    }
}
