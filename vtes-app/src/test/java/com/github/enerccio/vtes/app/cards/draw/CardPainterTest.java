package com.github.enerccio.vtes.app.cards.draw;

import com.github.enerccio.vtes.app.cards.Look;
import com.github.enerccio.vtes.app.cards.draw.CardText.Piece;
import com.github.enerccio.vtes.app.cards.draw.CardText.Style;
import com.github.enerccio.vtes.cards.Discipline;
import com.github.enerccio.vtes.dsl.CardScripts;
import com.github.enerccio.vtes.dsl.ir.Ir;
import com.github.enerccio.vtes.scripts.CardScriptSources;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTimeout;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Cards as they are drawn without any graphics or fonts but the JDK's: the text's words, lines and size, and the plain card. */
class CardPainterTest {

    @TempDir
    Path folder;

    private CardPainter painter() {
        return new CardPainter(new CardAssets(folder.resolve("assets").toString(), null));
    }

    private static Ir.CardProgram card(String traits) {
        return CardScripts.compileCustom(1_000_000, "card 1000000 \"Test\" {\n traits {\n" + traits + "\n }\n}\n", null).scripts().cards().getFirst();
    }

    private static Ir.CardProgram action(String text) {
        return card("type: [ACTION]\n disciplines: [dom]\n text: \"\"\"" + text + "\"\"\"");
    }

    /** "b:" before bold, "i:" before italic, [icon] for an icon. */
    private static String shown(CardText text) {
        return text.paragraphs().stream().map(p -> p.words().stream().map(w -> w.pieces().stream().map(CardPainterTest::shown).collect(Collectors.joining()))
                .collect(Collectors.joining(" "))).collect(Collectors.joining("\n"));
    }

    private static String shown(Piece p) {
        String s = switch (p.icon()) {
            case null -> p.text();
            case CardText.DisciplineIcon d -> "[" + d.level() + "]";
            case CardText.TypeIcon t -> "[" + t.type() + "]";
            case CardText.Sign g -> "[" + g.name() + "]";
            case CardText.Conviction c -> "[" + c.count() + "]";
        };
        return p.icon() != null ? "#" : p.style() == Style.BOLD ? "b:" + s : p.style() == Style.ITALIC ? "i:" + s : p.style() == Style.BOLD_ITALIC ? "bi:" + s : s;
    }

    @Test
    void theTextIsReadAsItIsPrinted() {
        assertEquals("b:+1 b:stealth b:action.\n# # Bleed at +1.\n# b:As b:above.", shown(CardText.of("+1 stealth action.\n[dom] (D) Bleed {at} +1.\n[DOM] As above.", false)));
        assertEquals("b:Camarilla b:Prince b:of b:Praha: He is. b:+1 b:bleed.", shown(CardText.of("Camarilla Prince of Praha: He is. +1 bleed.", true)));
        assertEquals("Lock (limited) now i:(this i:is i:a i:reminder).", shown(CardText.of("Lock (limited) now (this is a reminder).", false)));
        assertEquals("Not [known], # nor [Such].", shown(CardText.of("Not [known], [2 CONVICTION] nor [Such].", false)));
        assertEquals("", shown(CardText.of("", false)));
        assertEquals("i:(or i:a # i:action i:of i:yours) (D)".replace("(D)", "#"), shown(CardText.of("(or a (D) action of yours) (D)", false)));
        // a bracket that is never closed, in a text as long as a script can be
        assertTimeout(Duration.ofSeconds(2), () -> CardText.of("(" + "a ".repeat(19_000), false));
    }

    private static String library(String text) {
        return shown(CardText.of(text, false));
    }

    /** What a card is stands in bold, wherever its line is; a sentence that only begins so is a sentence. */
    @Test
    void linesOfKeywordsAreBold() {
        assertEquals("b:Unique.", library("Unique."));
        assertEquals("b:Master: b:unique b:location.", library("Master: unique location."));
        assertEquals("b:Lock b:it.\nb:Unique b:melee b:weapon.", library("Lock it.\nUnique melee weapon."));
        assertEquals("b:Trifle. b:Unique b:location. b:Hunting b:ground.", library("Trifle. Unique location. Hunting ground."));
        assertEquals("Unique locations burn.", library("Unique locations burn."));
        assertEquals("Gain 1 pool.", library("Gain 1 pool."));
    }

    /** What the writer marks goes before what is bold and italic by itself. */
    @Test
    void marksOfTheWriter() {
        assertEquals("b:Unique equipment. Lock it.", library("[B]Unique[b] equipment. Lock it."));
        assertEquals("b:Unique location.", library("[B]Unique[b] location."), "in a line with a mark only that is bold");
        assertEquals("+1 stealth action.\n# Bleed.", library("[N]+1 stealth action.[n]\n[dom] Bleed."));
        assertEquals("# As b:above.", library("[DOM] As [B]above[b]."));
        assertEquals("(this is a reminder)", library("[N](this is a reminder)[n]"));
        assertEquals("i:Lock it. # #", library("[I]Lock[i] it. [D] (D)"));
        assertEquals("b:abi:bi:c d", library("[B]a[I]b[b]c[i] d"), "crossed");
        assertEquals("b:a b:b\nc", library("[B]a b\nc"), "not closed");
        assertEquals("b:Unique.\nLock it.", library("[B]\nUnique.\n[b]\nLock it."));
        assertEquals("b:Sabbat: He b:is b:it.", shown(CardText.of("Sabbat: He [B]is it.[b]", true)));
        assertEquals("Lock [pott] it.", library("Lock [pott] it."));
        // the picture has the marks' look, the rules have the text without
        Ir.CardProgram p = action("[dom] (D) [B]Bleed[b] it.");
        assertEquals("[dom] (D) Bleed it.", p.traits().text());
        assertTrue(painter().fitted(p.traits(), Look.DEFAULT).lines().getFirst().pieces().stream().anyMatch(x -> x.piece().style() == Style.BOLD));
    }

    @Test
    void linesStayInTheirBoxAndTheSizeIsTheLargestThatFits() {
        CardPainter painter = painter();
        double before = 100;
        for (int n : new int[]{1, 4, 8, 12, 16}) {
            Ir.Traits t = action("Only usable if a minion is bleeding you, after blocks are declined. ".repeat(n).strip()).traits();
            TextLayout.Fitted f = painter.fitted(t, Look.DEFAULT);
            assertTrue(f.fits(), n + " sentences");
            assertTrue(f.size() <= before && f.size() >= Look.LEAST_TEXT);
            before = f.size();
            assertTrue(f.lines().stream().allMatch(l -> l.width() <= 532), n + " sentences");
            double last = 0;
            for (TextLayout.Line l : f.lines()) {
                assertTrue(l.baseline() > last && l.baseline() < 325, n + " sentences");
                last = l.baseline();
            }
            String words = f.lines().stream().flatMap(l -> l.pieces().stream()).map(p -> p.piece().text()).collect(Collectors.joining());
            assertEquals(t.text().replace(" ", ""), words);
        }
        assertEquals(CardPainter.LIBRARY_TEXT, painter.fitted(action("Trifle.").traits(), Look.DEFAULT).size());
        assertEquals(20, painter.fitted(action("Trifle.").traits(), new Look(null, null, null, null, null, null, 20., null, null)).size());
        assertTrue(painter.fitted(action("Trifle.").traits(), new Look(null, null, "A flavour.", null, null, null, null, null, null)).lines().getLast().flavor());
        assertFalse(painter.fitted(action("W".repeat(1_900)).traits(), Look.DEFAULT).fits());
    }

    @Test
    void aTextTooLongIsSaid() {
        Ir.CardProgram p = action("Only usable if a minion is bleeding you. ".repeat(48).strip());
        assertEquals(List.of("The text is too long for the card."), painter().draw(new CardPainter.Face("Long", p.traits(), Look.DEFAULT, null)).problems());
        assertEquals(List.of(), painter().draw(new CardPainter.Face("Short", action("Short.").traits(), Look.DEFAULT, null)).problems());
    }

    /** Every official card can be drawn plainly, whatever it has: types, clans, paths, costs, twelve disciplines. */
    @Test
    void everyKindOfCardIsDrawn() {
        CardPainter painter = painter();
        List<Ir.CardProgram> all = CardScripts.compileCardFiles(CardScriptSources.load(), null).scripts().cards();
        for (int i = 0; i < all.size(); i += 9) {
            Ir.CardProgram p = all.get(i);
            painter.draw(new CardPainter.Face(p.name(), p.traits(), Look.DEFAULT, null));
        }
        Ir.CardProgram crowded = card("type: [VAMPIRE]\n clan: Ventrue\n capacity: 11\n group: ANY\n advanced: true\n path: \"Caine\"\n sect: Sabbat\n disciplines: "
                + Arrays.stream(Discipline.values()).limit(12).map(d -> "[" + d.abbreviation() + "]").collect(Collectors.joining(" ")) + "\n text: \"\"\"Sabbat.\"\"\"");
        assertEquals(12, crowded.traits().disciplines().getFirst().size());
        BufferedImage drawn = painter.draw(new CardPainter.Face("Příšerně žluťoučký kůň Łukasz 漢字", crowded.traits(),
                new Look("Tremere", null, null, "Me", "Mine", "#a02020", null, Look.Align.CENTER, 30), null)).image();
        assertEquals(0xffa02020, drawn.getRGB(10, 500));
        assertEquals(0xffa02020, drawn.getRGB(740, 500));
    }

    @Test
    void theArtFillsItsWindow() {
        BufferedImage art = new BufferedImage(400, 100, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = art.createGraphics();
        g.setColor(Color.RED);
        g.fillRect(0, 0, 200, 100);
        g.setColor(Color.GREEN);
        g.fillRect(200, 0, 200, 100);
        g.dispose();
        BufferedImage middle = CardPainter.window(art, null, false);
        assertEquals(CardPainter.ART_WIDTH, middle.getWidth());
        assertEquals(0xffff0000, middle.getRGB(5, 200));
        assertEquals(0xff00ff00, middle.getRGB(CardPainter.ART_WIDTH - 5, 200));
        BufferedImage right = CardPainter.window(art, new Look.Crop(0.5, 0, 0.5, 1), true);
        assertEquals(CardPainter.PORTRAIT_HEIGHT, right.getHeight());
        assertEquals(0xff00ff00, right.getRGB(5, 5));
        BufferedImage drawn = painter().draw(new CardPainter.Face("Art", action("Art.").traits(), Look.DEFAULT, middle)).image();
        assertEquals(0xffff0000, drawn.getRGB(200, 300));
        assertEquals(0xff00ff00, drawn.getRGB(650, 300));
    }

    @Test
    void theLookIsCheckedAndKept() {
        Look l = new Look("Tremere", new Look.Crop(0.1, 0.2, 0.5, 0.5), " A line\nand another ", "Me", null, "#0a0b0c", 30., Look.Align.LEFT, 40);
        assertEquals("A line\nand another", l.flavor());
        assertEquals(l, Look.of(l.json()));
        assertEquals("{}", Look.DEFAULT.json());
        assertEquals(Look.DEFAULT, Look.of("{\"frame\":\"no such frame\"}"));
        for (Runnable r : List.<Runnable>of(() -> new Look("../../x", null, null, null, null, null, null, null, null), () -> new Look(null, null, "x".repeat(501), null, null, null, null, null, null),
                () -> new Look(null, null, null, "a\nb", null, null, null, null, null), () -> new Look(null, null, null, "a\u202eb", null, null, null, null, null),
                () -> new Look(null, null, null, null, null, "red", null, null, null), () -> new Look(null, null, null, null, null, null, 200., null, null),
                () -> new Look(null, null, null, null, null, null, Double.NaN, null, null), () -> new Look.Crop(0.6, 0, 0.6, 1), () -> new Look.Crop(Double.NaN, 0, 0.6, 1))) {
            assertThrows(IllegalArgumentException.class, r::run);
        }
    }

    // ---- the import ---------------------------------------------------------------------------------------------

    private Path maker() throws Exception {
        Path maker = folder.resolve("maker");
        BufferedImage red = new BufferedImage(8, 8, BufferedImage.TYPE_INT_ARGB);
        for (int i = 0; i < 64; i++) {
            red.setRGB(i % 8, i / 8, 0xffff0000);
        }
        java.io.ByteArrayOutputStream png = new java.io.ByteArrayOutputStream();
        javax.imageio.ImageIO.write(red, "png", png);
        for (String f : Frames.pictures()) {
            Path p = maker.resolve("Template").resolve(f);
            Files.createDirectories(p.getParent());
            Files.write(p, png.toByteArray());
        }
        Files.createDirectories(maker.resolve("Template/Fonts/Latin"));
        return maker;
    }

    @Test
    void theImportTakesWhatIsOnTheListAndNothingElse() throws Exception {
        CardAssets assets = new CardAssets(folder.resolve("assets").toString(), null);
        assertEquals(CardAssets.files(), assets.missing());
        String before = assets.stamp();
        Path maker = maker();
        List<String> pictures = new ArrayList<>(Frames.pictures());
        Path template = maker.resolve("Template");
        Files.writeString(template.resolve("secret.txt"), "not on the list");
        Path outside = Files.copy(template.resolve(pictures.get(0)), folder.resolve("outside.png"));
        Files.delete(template.resolve(pictures.get(0)));
        Files.createSymbolicLink(template.resolve(pictures.get(0)), outside);
        Files.writeString(template.resolve(pictures.get(1)), "no picture");
        Files.delete(template.resolve(pictures.get(2)));
        Files.writeString(template.resolve(Frames.fonts().getFirst()), "no font");

        CardAssets.Imported r = assets.importFrom(maker.toString());
        assertEquals(pictures.size() - 3, r.copied());
        assertTrue(r.missing().contains(pictures.get(2)) && r.missing().containsAll(Frames.fonts().subList(1, Frames.fonts().size())), r.missing().toString());
        assertEquals(3, r.refused().size(), r.refused().toString());
        assertTrue(r.refused().stream().anyMatch(s -> s.equals(pictures.get(0) + ": a link out of the folder")));
        assertFalse(Files.exists(assets.folder().resolve("secret.txt")));
        assertFalse(Files.exists(assets.folder().resolve(pictures.get(0))));
        assertNotEquals(before, assets.stamp(), "pictures drawn before are drawn again");
        assertEquals(CardAssets.files().size() - r.copied(), assets.missing().size());
        // with the pictures and without the fonts cards are drawn
        new CardPainter(assets).draw(new CardPainter.Face("Test", action("Text.").traits(), Look.DEFAULT, null));
    }

    @Test
    void onlyAFolderOfTheMakerIsTaken() throws Exception {
        CardAssets assets = new CardAssets(folder.resolve("assets").toString(), null);
        for (String f : new String[]{null, " ", "relative/folder", folder.resolve("nowhere").toString(), folder.toString(), "/etc", "\0"}) {
            assertThrows(IllegalArgumentException.class, () -> assets.importFrom(f), String.valueOf(f));
        }
        Path maker = maker();
        assertThrows(IllegalArgumentException.class, () -> new CardAssets(maker.resolve("Template/own").toString(), null).importFrom(maker.toString()));
        assertFalse(Files.exists(assets.folder()));
    }

    private static int ink(BufferedImage a, BufferedImage b, int x, int y, int w, int h) {
        int n = 0;
        for (int i = x; i < x + w; i++) {
            for (int k = y; k < y + h; k++) {
                n += a.getRGB(i, k) == b.getRGB(i, k) ? 0 : 1;
            }
        }
        return n;
    }

    /** What is switched on by itself is drawn in its place and changes nothing elsewhere; the line that says that the card is custom always stays. */
    @Test
    void whatElseIsPrinted() {
        CardPainter painter = painter();
        BufferedImage red = new BufferedImage(40, 40, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = red.createGraphics();
        g.setColor(Color.RED);
        g.fillRect(0, 0, 40, 40);
        g.dispose();
        for (boolean crypt : new boolean[]{false, true}) {
            Ir.CardProgram p = crypt ? card("type: [VAMPIRE]\n clan: Tremere\n capacity: 4\n group: 5\n text: \"A text.\"") : card("type: [MASTER]\n clan: Tremere\n text: \"A text.\"");
            Look artist = new Look(null, null, null, "A. Painter", null, null, null, null, null);
            java.util.function.BiFunction<Look, CardPainter.Extra, BufferedImage> draw = (l, x) -> painter.draw(new CardPainter.Face("Test", p.traits(), l, null, x)).image();
            CardPainter.Extra none = new CardPainter.Extra("anna", null, null, null);
            BufferedImage plain = draw.apply(artist, none);
            int all = 752 * 1050;
            assertEquals(0, ink(plain, draw.apply(artist.print(new Look.Print(true, true, false, false, null, null)), none), 0, 0, 752, 1050), "a set that gives nothing");

            BufferedImage number = draw.apply(artist, new CardPainter.Extra("anna", "3/20", null, null));
            assertTrue(ink(plain, number, 130, 990, 300, 40) > 50);
            assertEquals(ink(plain, number, 0, 0, 752, 1050), ink(plain, number, 130, 990, 300, 40));
            BufferedImage symbol = draw.apply(artist, new CardPainter.Extra("anna", null, red, null));
            assertEquals(Color.RED.getRGB(), symbol.getRGB(crypt ? 657 : 667, crypt ? 137 : 72));
            BufferedImage clan = draw.apply(artist, new CardPainter.Extra("anna", null, null, red));
            assertTrue(ink(plain, clan, 0, 0, 180, 1050) > 1000);
            BufferedImage legal = draw.apply(artist.print(new Look.Print(null, null, null, true, null, null)), none);
            int box = ink(plain, legal, 440, crypt ? 800 : 625, 270, 32);
            assertTrue(box > 100 && box == ink(plain, legal, 0, 0, 752, 1050), box + " of " + all);
            BufferedImage bare = draw.apply(artist.print(new Look.Print(null, null, true, null, null, null)), none);
            assertTrue(ink(plain, bare, 130, 990, 300, 40) > 50);
            BufferedImage group = draw.apply(artist.print(new Look.Print(null, null, null, null, true, null)), none);
            assertEquals(crypt, ink(plain, group, 0, 0, 752, 1050) > 0);

            // another line of the designer's goes beside it, not in its place
            BufferedImage own = draw.apply(artist.copyright("Somebody"), none);
            BufferedImage other = draw.apply(artist.copyright("Nobody at all"), none);
            assertTrue(ink(own, other, 400, 975, 310, 26) > 20);
            assertEquals(0, ink(own, other, 400, 1003, 310, 20), "the line below says that the card is custom");
            assertTrue(ink(own, draw.apply(artist.copyright("Somebody"), new CardPainter.Extra("bob", null, null, null)), 400, 1000, 310, 25) > 5);
        }
    }

    @Test
    void whatIsPrintedIsKeptInTheLook() {
        Look l = Look.DEFAULT.print(new Look.Print(true, null, false, true, null, "0123456789abcdef01234567"));
        assertEquals(l, Look.of(l.json()));
        assertFalse(l.json().contains("plainArtist"));
        assertEquals(Look.DEFAULT, Look.DEFAULT.print(new Look.Print(false, false, false, false, false, null)));
        assertThrows(IllegalArgumentException.class, () -> new Look.Print(null, null, null, null, null, "../../x"));
    }
}
