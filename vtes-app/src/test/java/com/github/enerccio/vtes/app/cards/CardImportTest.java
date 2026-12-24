package com.github.enerccio.vtes.app.cards;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.github.enerccio.llm.commons.domain.security.model.User;
import com.github.enerccio.llm.commons.domain.security.service.UserService;
import com.github.enerccio.vtes.app.cards.CardImport.Preview;
import com.github.enerccio.vtes.app.cards.CardImport.Result;
import com.github.enerccio.vtes.app.cards.CardImport.Row;
import com.github.enerccio.vtes.app.cards.CardImport.Status;
import com.github.enerccio.vtes.app.cards.CustomCardService.Own;
import com.github.enerccio.vtes.app.cards.draw.ArtReaderTest;
import com.github.enerccio.vtes.app.decks.AppContext;
import com.github.enerccio.vtes.cards.CardType;
import com.github.enerccio.vtes.dsl.compile.ScriptTraits;
import com.github.enerccio.vtes.dsl.ir.Ir;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.awt.image.BufferedImage;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The card maker's files, with cards made up here: what becomes of them, a second import, and files that are none. */
class CardImportTest {

    private static final String A = "aaaaaaaa-0000-0000-0000-000000000001";
    private static final String B = "aaaaaaaa-0000-0000-0000-000000000002";
    private static final String C = "aaaaaaaa-0000-0000-0000-000000000003";
    private static final String V = "aaaaaaaa-0000-0000-0000-000000000004";
    private static final String SCRIPT = """
            card 1000000 "Paper Lantern" {
              traits {
                type: [ACTION MODIFIER]
                disciplines: [aus]
                text: \"""[aus] +1 stealth.
            [AUS] +2 stealth.\"""
              }
              mode [aus] { effect { stealth(+1) } }
              mode [AUS] { effect { stealth(+2) } }
            }
            """;

    @TempDir
    Path data;

    private AppContext context;
    private CustomCardService cards;
    private CustomSetService sets;
    private CustomCardImages images;
    private CardImport imports;

    @BeforeEach
    void start() throws Exception {
        context = new AppContext(data);
        cards = context.bean(CustomCardService.class);
        sets = context.bean(CustomSetService.class);
        images = context.bean(CustomCardImages.class);
        imports = context.bean(CardImport.class);
        User u = new User();
        u.setLogin("anna");
        u.setAdmin(true);
        context.as(context.bean(UserService.class).create(u, "a-Test-password-1"));
    }

    @AfterEach
    void stop() {
        context.close();
    }

    /** A card as the maker saves it. */
    private static Map<String, Object> saved(String id, String name, String type, String position, String effect) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("uuid", id);
        m.put("name", name);
        m.put("card_type", type.equals("Vampire") ? "Vampire" : "Minion");
        m.put("minion_type", type);
        m.put("clan", "None");
        m.put("discipline_icons", List.of());
        m.put("effect", effect);
        m.put("set_number", position);
        m.put("copyright", "Somebody");
        m.put("border_color", List.of(0, 0, 0, 255));
        m.put("art_path", "Template/Dummy.png");
        m.put("advanced", "False");
        return m;
    }

    private static byte[] json(List<Map<String, Object>> cards) throws Exception {
        Map<String, Object> all = new LinkedHashMap<>();
        cards.forEach(c -> all.put(String.valueOf(all.size()), c));
        return new ObjectMapper().writeValueAsBytes(all);
    }

    private Path zip(Map<String, byte[]> files) throws Exception {
        Path p = Files.createTempFile(data, "import", ".zip");
        try (ZipOutputStream z = new ZipOutputStream(Files.newOutputStream(p))) {
            for (var f : files.entrySet()) {
                z.putNextEntry(new ZipEntry(f.getKey()));
                z.write(f.getValue());
                z.closeEntry();
            }
        }
        return p;
    }

    private Map<String, byte[]> files() throws Exception {
        Map<String, Object> lantern = saved(A, "Paper Lantern", "Modifier", "1", "[C][aus] [B]+1 stealth.[b]\n[C][AUS] [B]+2 stealth.");
        lantern.put("discipline_icons", List.of("Inferior Auspex"));
        lantern.put("art_path", "paper Arts/" + A + ".png");
        lantern.put("art_box", List.of(100, 0, 300, 150));
        lantern.put("artist", "A. Painter");
        lantern.put("illust_prefix_ignore", true);
        lantern.put("legalmark", true);
        lantern.put("set_info", true);
        lantern.put("set_info_format", "{position} of {total}");
        lantern.put("set_image", "paper Arts/" + A + "_set.png");
        lantern.put("border_color", List.of(255, 128, 0, 255));
        Map<String, Object> axe = saved(B, "Tin Axe", "CombatEquipment", "0", "[C]Weapon.\\[C][cOm] Strike: strength+1 damage. [Ban] only. [D] [Blood]");
        axe.put("blood", "X");
        axe.put("pool", "2");
        axe.put("clan", "Banu Haquim");
        axe.put("discipline_icons", List.of("Superior Potence", "Inferior Blood Sorcery", "Burn", "ACaine"));
        axe.put("art_path", "paper Arts/gone.png");
        Map<String, Object> half = saved(C, "Half a Bridge", "Master", "2", "Gain 1 pool.");
        Map<String, Object> vampire = saved(V, "Mr. Nobody", "Vampire", "0", "[C]Camarilla Prince of Testville: He waits. [i]\n");
        vampire.put("clan", "Tremere");
        vampire.put("capacity", 7);
        vampire.put("block_number", "4,6");
        vampire.put("discipline_icons", List.of("Superior Auspex", "Inferior Dominate"));
        vampire.put("advanced", true);
        Map<String, byte[]> files = new LinkedHashMap<>();
        files.put("pack/paper.json", json(List.of(lantern, axe, half)));
        files.put("pack/crypt.json", json(List.of(vampire, half)));
        files.put("pack/paper Arts/" + A + ".png", ArtReaderTest.png(400, 300, BufferedImage.TYPE_INT_RGB));
        files.put("pack/paper Arts/" + A + "_set.png", ArtReaderTest.png(50, 50, BufferedImage.TYPE_INT_ARGB));
        files.put("pack/scripts/" + A + ".vtes", SCRIPT.getBytes(StandardCharsets.UTF_8));
        files.put("pack/scripts-partial/" + C + ".vtes", SCRIPT.replace("Paper Lantern", "Half a Bridge").getBytes(StandardCharsets.UTF_8));
        files.put("pack/unfinished/" + C + ".txt", "The other half.\n".getBytes(StandardCharsets.UTF_8));
        files.put("pack/notes.json", "[1, 2".getBytes(StandardCharsets.UTF_8));
        files.put("__MACOSX/pack/._paper.json", new byte[]{0, 5, 22, 7});
        files.put("pack/.DS_Store", new byte[]{0, 0});
        return files;
    }

    private Preview preview(Map<String, byte[]> files) throws Exception {
        return imports.preview(ImportFile.open(zip(files)));
    }

    private Result all(Preview p) throws Exception {
        return imports.run(p, p.rows().stream().filter(Row::wanted).toList(), () -> false, _ -> { });
    }

    private Own named(String name) throws Exception {
        return cards.own().stream().filter(o -> o.card().getName().equals(name)).findFirst().orElseThrow();
    }

    @Test
    void theMakersCardsBecomeDraftsInSets() throws Exception {
        Preview p = preview(files());
        assertEquals(List.of("paper: Tin Axe, Paper Lantern, Half a Bridge", "crypt: Mr. Nobody"), p.file().groups().stream()
                .map(g -> g.name() + ": " + String.join(", ", g.cards().stream().map(ImportFile.Incoming::name).toList())).toList());
        assertTrue(p.file().remarks().stream().anyMatch(r -> r.contains("notes.json")));
        assertTrue(p.file().remarks().stream().anyMatch(r -> r.contains("in another file too")));
        assertEquals(List.of("Paper Lantern"), p.rows().stream().filter(Row::ready).map(r -> r.card().name()).toList());
        assertEquals(List.of("Tin Axe"), p.rows().stream().filter(r -> r.card().artMissing()).map(r -> r.card().name()).toList());
        assertEquals(0, cards.own().size(), "looking makes nothing");
        Result r = all(p);
        assertEquals(4, r.made());
        assertEquals(List.of(), r.troubles());
        assertEquals(List.of("paper", "crypt"), List.copyOf(r.sets().keySet()));
        assertTrue(cards.own().stream().allMatch(o -> o.published() == null && o.card().getRarity() == null));

        Own lantern = named("Paper Lantern");
        assertEquals(new Place(r.sets().get("paper"), "paper", 2, 3, "2 of 3", sets.own(r.sets().get("paper")).getSymbol()), lantern.place());
        assertEquals(new Printed("2 of 3", lantern.place().symbol()), lantern.printed());
        assertNotNull(lantern.printed().symbol());
        assertTrue(lantern.card().getDraft().contains("[aus] [B]+1 stealth.[b]\n"), lantern.card().getDraft());
        assertTrue(lantern.card().getDraft().contains("mode [AUS]"));
        Look l = lantern.card().look();
        assertEquals(new Look.Crop(0.25, 0, 0.5, 0.5), l.crop());
        assertEquals(List.of("A. Painter", "Somebody", "#ff8000"), List.of(l.artist(), l.copyright(), l.border()));
        assertEquals(new Look.Print(true, true, true, true, null, null), l.print());
        assertNotNull(images.art(lantern.card().getUuid()));
        assertEquals(List.of(), cards.obstacles(lantern.card().getUuid()));

        Own axe = named("Tin Axe");
        Ir.Traits t = ScriptTraits.read(axe.card().getDraft()).traits();
        assertEquals(List.of(CardType.COMBAT, CardType.EQUIPMENT), t.types());
        assertEquals("Weapon.\n[COMBAT] Strike: strength+1 damage. Banu Haqim only. (D) blood", t.text());
        assertEquals(List.of("X", "2"), List.of(t.bloodCost(), t.poolCost()));
        assertTrue(t.burnOption());
        assertEquals(List.of("Banu Haqim"), t.clans());
        assertEquals("[[[pot]], [[tha]]]", t.disciplines().toString());
        assertTrue(p.rows().getFirst().card().remarks().stream().anyMatch(x -> x.contains("ACaine")));
        assertFalse(cards.obstacles(axe.card().getUuid()).isEmpty());
        assertEquals("The other half.", named("Half a Bridge").card().getUnfinished());

        Ir.Traits v = ScriptTraits.read(named("Mr. Nobody").card().getDraft()).traits();
        assertEquals("7 ANY true Camarilla prince Testville [Tremere]", v.capacity() + " " + v.group() + " " + v.advanced() + " " + v.sect() + " " + v.title() + " " + v.city() + " " + v.clans());
        assertTrue(named("Mr. Nobody").card().isCrypt());
    }

    @Test
    void aSecondImportFindsTheCardsAgain() throws Exception {
        Map<String, byte[]> files = files();
        all(preview(files));
        String set = named("Tin Axe").place().set();
        sets.change(set, "Renamed", null, null);
        sets.move(set, List.of(named("Tin Axe").card().getUuid()), 3);
        sets.rarity(List.of(named("Tin Axe").card().getUuid()), com.github.enerccio.vtes.engine.Rarity.RARE);
        Preview again = preview(files);
        assertTrue(again.rows().stream().allMatch(r -> r.status() == Status.SAME), again.rows().stream().map(Row::status).toList().toString());

        // one is another in the file, one was changed here, one is in the trash
        files.put("pack/scripts/" + A + ".vtes", SCRIPT.replace("Paper Lantern", "Silk Lantern").getBytes(StandardCharsets.UTF_8));
        String mine = named("Half a Bridge").card().getUuid();
        cards.draft(mine, named("Half a Bridge").card().getDraft() + "// mine\n", null);
        cards.trash(named("Mr. Nobody").card().getUuid(), true);
        Preview p = preview(files);
        assertEquals(Map.of("Silk Lantern", Status.UPDATED, "Half a Bridge", Status.CHANGED_HERE, "Tin Axe", Status.SAME, "Mr. Nobody", Status.IN_TRASH),
                p.rows().stream().collect(java.util.stream.Collectors.toMap(r -> r.card().name(), Row::status)));
        Result r = all(p);
        assertEquals(List.of(0, 1), List.of(r.made(), r.updated()));
        assertEquals(3, cards.own().size());
        assertEquals(1, sets.own().stream().filter(s -> s.cards() == 3).count());
        assertEquals("Renamed 1/3", named("Silk Lantern").place().name() + " " + named("Silk Lantern").place().printed(), "the order is the user's");
        assertTrue(cards.own(mine).card().getDraft().contains("// mine"));
        // only when the user says so
        p = preview(files);
        imports.run(p, p.rows().stream().filter(x -> x.status() == Status.CHANGED_HERE).toList(), () -> false, _ -> { });
        assertFalse(cards.own(mine).card().getDraft().contains("// mine"));
        assertEquals(com.github.enerccio.vtes.engine.Rarity.RARE, named("Tin Axe").card().getRarity());
        // a card the user put elsewhere stays there
        String other = sets.create("Other").getUuid();
        sets.add(other, List.of(mine));
        files.put("pack/unfinished/" + C + ".txt", "Another half.".getBytes(StandardCharsets.UTF_8));
        all(preview(files));
        assertEquals("Another half.", cards.own(mine).card().getUnfinished());
        assertEquals("Other", cards.own(mine).place().name());
    }

    @Test
    void namesThatAreTakenAreSaid() throws Exception {
        cards.create("Tin Axe", false);
        Map<String, byte[]> files = files();
        files.put("pack/more.json", json(List.of(saved("bbbbbbbb-0000-0000-0000-000000000001", "Blood Doll", "Master", "0", "Text."),
                saved("bbbbbbbb-0000-0000-0000-000000000002", "", "Master", "x", "Text."))));
        Map<String, Row> rows = new LinkedHashMap<>();
        preview(files).rows().forEach(r -> rows.put(r.card().name(), r));
        assertTrue(rows.get("Tin Axe").clash().contains("You have"));
        assertTrue(rows.get("Blood Doll").clash().contains("official"));
        assertNull(rows.get("Paper Lantern").clash());
        assertTrue(rows.containsKey("Card without a name"));
    }

    @Test
    void stylesAreCarriedOver() {
        assertEquals("[aus] [B]+1 stealth[b] action.\nGive it [I]to them,[i] (D) then.", MakerCard.carried("[aus] [B]+1 stealth[b] action\n(D) give it [I]to them[i]",
                "[aus] +1 stealth action.\nGive it to them, (D) then."));
        assertEquals("[B]Only the word[b] here.", MakerCard.carried("[B]Only word[b] here", "Only the word here."));
        assertEquals("Nothing.", MakerCard.carried("Nothing.", "Nothing."));
        assertEquals("[B]a[b]\n[I]b[i]", MakerCard.effect("[C][B]a\n[I][I]b[b]\n"));
    }

    @Test
    void aBadPictureLeavesOnlyThePictureOut() throws Exception {
        Map<String, byte[]> files = files();
        files.put("pack/paper Arts/" + A + ".png", "<svg/>".getBytes(StandardCharsets.UTF_8));
        files.put("pack/paper Arts/" + A + "_set.png", new byte[11 << 20]);
        Result r = all(preview(files));
        assertEquals(4, r.made());
        assertEquals(2, r.troubles().size(), r.troubles().toString());
        assertNull(images.art(named("Paper Lantern").card().getUuid()));
        assertNull(named("Paper Lantern").place().symbol());
        assertTrue(preview(files).rows().stream().allMatch(x -> x.status() == Status.SAME));
    }

    @Test
    void whatIsNoFileOfCardsIsRefused() throws Exception {
        Path text = data.resolve("a.zip");
        Files.writeString(text, "no zip");
        assertThrows(IllegalArgumentException.class, () -> ImportFile.open(text));
        assertFalse(Files.exists(text));
        Files.write(text, new byte[0]);
        assertThrows(IllegalArgumentException.class, () -> ImportFile.open(text));
        assertThrows(IllegalArgumentException.class, () -> preview(Map.of("readme.txt", new byte[3])));
        assertThrows(IllegalArgumentException.class, () -> preview(Map.of("cards.json", "{\"0\": {\"name\": 5}}".getBytes())));
        assertThrows(IllegalArgumentException.class, () -> preview(Map.of("set.json", "{".getBytes())));
        assertThrows(IllegalArgumentException.class, () -> preview(Map.of("set.json", "{\"vtes\": 2, \"cards\": []}".getBytes())));
        // a zip that says to have more than it may, and one that swells
        Map<String, byte[]> many = new LinkedHashMap<>();
        for (int i = 0; i < 6_100; i++) {
            many.put("f" + i, new byte[0]);
        }
        assertThrows(IllegalArgumentException.class, () -> preview(many));
        assertThrows(IllegalArgumentException.class, () -> preview(Map.of("cards.json", new byte[20 << 20])));
        Path cut = zip(files());
        Files.write(cut, java.util.Arrays.copyOf(Files.readAllBytes(cut), 700));
        assertThrows(IllegalArgumentException.class, () -> ImportFile.open(cut));
        assertEquals(0, cards.own().size());
    }

    /** Names in a zip that point out of it are names like others: nothing is written by them, and what they name isn't read from the disk. */
    @Test
    void namesInTheFileAreOnlyNames() throws Exception {
        Path secret = data.resolve("secret.png");
        Files.write(secret, ArtReaderTest.png(300, 300, BufferedImage.TYPE_INT_RGB));
        Map<String, Object> card = saved(A, "Paper Lantern", "Master", "0", "Text.");
        card.put("art_path", secret.toString());
        Map<String, Object> second = saved(B, "Tin Axe", "Master", "1", "Text.");
        second.put("art_path", "../../secret.png");
        Map<String, byte[]> files = new LinkedHashMap<>();
        files.put("../../../evil.json", json(List.of(card, second)));
        files.put("/etc/evil.txt", new byte[]{1});
        files.put("..\\..\\evil.bat", new byte[]{1});
        Preview p = preview(files);
        assertTrue(p.rows().stream().allMatch(r -> r.card().artMissing()));
        all(p);
        assertNull(images.art(named("Paper Lantern").card().getUuid()));
        try (var all = Files.walk(data)) {
            assertTrue(all.noneMatch(f -> f.getFileName().toString().startsWith("evil")));
        }
    }

    @Test
    void itStopsWhenItIsTold() throws Exception {
        Preview p = preview(files());
        int[] done = {0};
        Result r = imports.run(p, p.rows(), () -> done[0] == 2, n -> done[0] = n);
        assertEquals(2, r.made());
        assertEquals(2, cards.own().size());
        assertEquals(4, preview(files()).rows().stream().map(Row::status).filter(s -> s == Status.SAME || s == Status.NEW).count());
    }
}
