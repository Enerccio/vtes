package com.github.enerccio.vtes.engine;

import com.github.enerccio.vtes.dsl.ir.Ir;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Deck lists in the formats of the programs that write them, and what makes a deck legal. */
class DeckListTest {

    private static final CardRegistry REGISTRY = Scenario.REGISTRY;
    private static final Path ROOT = Path.of(System.getProperty("vtes.root", ".."));

    private static DeckList read(String text) {
        return DeckList.read("x", text.lines().toList(), REGISTRY);
    }

    private static List<Integer> sorted(List<Integer> cards) {
        List<Integer> l = new ArrayList<>(cards);
        Collections.sort(l);
        return l;
    }

    private static void same(Deck a, Deck b, String what) {
        assertEquals(sorted(a.crypt()), sorted(b.crypt()), what);
        assertEquals(sorted(a.library()), sorted(b.library()), what);
    }

    private static List<Path> files() throws IOException {
        Path dir = ROOT.resolve("data/decks");
        return Files.readAllLines(dir.resolve("index.txt")).stream().filter(l -> !l.isBlank()).map(l -> dir.resolve(l.strip())).toList();
    }

    /** Every bundled deck, written in VDB's format, Lackey's and JOL's, reads back as it was. */
    @Test
    void whatIsWrittenReadsBack() throws IOException {
        for (Path file : files()) {
            Deck deck = Deck.read(file, REGISTRY).deck();
            DeckList back = read(DeckList.write(deck, "An Author", "Two lines\n\nof it: 3x something", REGISTRY));
            assertTrue(back.resolved(), file + ": " + back.lines());
            assertEquals("An Author", back.author());
            assertEquals("Two lines\n\nof it: 3x something", back.description());
            assertEquals(deck.name().strip(), back.name());
            same(deck, back.deck(), file.toString());
            // the formats of VDB's exportDeck.js: Lackey "4       Name" with "Crypt:" after the library, JOL "4xName"
            StringBuilder crypt = new StringBuilder();
            StringBuilder library = new StringBuilder();
            DeckList.crypt(deck, REGISTRY).forEach((p, n) -> crypt.append(n).append("|").append(p.name())
                    .append(p.traits().advanced() ? " (ADV)" : "").append(" (G").append(p.traits().group()).append(")\n"));
            DeckList.library(deck, REGISTRY).values().forEach(m -> m.forEach((p, n) -> library.append(n).append("|").append(p.name()).append('\n')));
            same(deck, read((library + "Crypt:\n" + crypt).replace("/", "").replace("|", "       ")).deck(), "Lackey: " + file);
            same(deck, read((crypt.toString() + library).replace("|", "x")).deck(), "JOL: " + file);
        }
    }

    /** VDB's own export of a deck is written the same way, line by line. */
    @Test
    void theTextIsVdbs() throws IOException {
        String text = Files.readString(ROOT.resolve("data/decks/Banu.txt"));
        String ours = DeckList.write(read(text).deck(), "", "", REGISTRY);
        List<String> cards = text.lines().filter(l -> l.matches("\\d+x .*|(Crypt|Library|Master|Action|Reaction|Ally|Combat) \\(.*")).map(String::strip).sorted().toList();
        List<String> written = ours.lines().filter(l -> l.matches("\\d+x .*|(Crypt|Library|Master|Action|Reaction|Ally|Combat) \\(.*")).map(String::strip).sorted().toList();
        assertEquals(cards, written);
    }

    /** A deck of the tournament winning deck archive, with the report around it. */
    @Test
    void theArchivesListsRead() {
        DeckList d = read("""
                Cleansing Ritual
                Metairie, United States
                October 25th 2026
                2R+F
                14 players

                -- 1GW3 + 1.5vp in final

                Deck Name: Tzimisce nac

                Crypt (12 cards, min=22, max=30, avg=6.67)
                ------------------------------------------
                2x Theo Bell\t\t  7  CEL POT dom pre pro  Brujah:2
                10x Anson  8  CEL PRE aus dom   prince  Toreador:1

                Library (90 cards)
                Master (19; 7 trifle)
                4x Barrens, The -- a remark
                6x Villein
                """);
        assertTrue(d.resolved(), d.lines().toString());
        assertEquals("Tzimisce nac", d.name());
        assertEquals(12, d.deck().crypt().size());
        assertEquals(10, d.deck().library().size());
    }

    @Test
    void namesAreFoundAsPeopleWriteThem() {
        CardNames names = REGISTRY.names();
        int barrens = names.find("Barrens, The", null, false).getFirst().id();
        for (String s : List.of("The Barrens", "the barrens", "Barrens", "BARRENS, THE")) {
            assertEquals(barrens, names.find(s, null, false).getFirst().id(), s);
        }
        assertTrue(names.near("Govern the Unalinged", false, 5).stream().anyMatch(p -> p.name().equals("Govern the Unaligned")));
        assertTrue(names.near("zzzzzz", false, 5).isEmpty());
    }

    /** Namesakes of several groups: the group tells them apart, else the rest of the crypt, else it is asked. */
    @Test
    void namesakesAreToldApart() {
        Map<String, List<Integer>> versions = REGISTRY.cards().stream().filter(p -> p.traits().crypt() && !p.traits().advanced())
                .collect(Collectors.groupingBy(p -> CardNames.key(p.name()), TreeMap::new, Collectors.mapping(p -> p.id(), Collectors.toList())));
        List<Integer> two = versions.values().stream().filter(v -> v.size() == 2 && Math.abs(group(v.get(0)) - group(v.get(1))) > 1)
                .findFirst().orElseThrow();
        String name = REGISTRY.get(two.getFirst()).name();
        for (int id : two) {
            assertEquals(id, read("1x " + name + " (G" + group(id) + ")").lines().getFirst().card());
            String friend = REGISTRY.cards().stream().filter(p -> p.traits().crypt() && versions.getOrDefault(CardNames.key(p.name()), List.of()).size() == 1
                    && String.valueOf(group(id)).equals(p.traits().group())).findFirst().orElseThrow().name();
            assertEquals(id, read("2x " + friend + "\n1x " + name).lines().getLast().card(), "with " + friend);
        }
        DeckList.Line open = read("1x " + name).lines().getFirst();
        assertNull(open.card());
        assertEquals(sorted(two), sorted(open.near()));
    }

    private static int group(int id) {
        return Integer.parseInt(REGISTRY.get(id).traits().group());
    }

    @Test
    void nothingIsDroppedSilently() {
        DeckList d = read("Crypt (1 cards)\n1x Nobody At All   5 aus   Toreador:5\nLibrary (2 cards)\n2x Vilein\n");
        assertFalse(d.resolved());
        assertEquals(2, d.lines().size());
        assertEquals("Nobody At All", d.lines().getFirst().written());
        assertTrue(d.lines().getFirst().crypt());
        assertEquals("Villein", REGISTRY.get(d.lines().get(1).near().getFirst()).name());
    }

    /** An official card without a script is no typing error: it has no near names, isn't in the deck to play, and is written again. */
    @Test
    void cardsWithoutAScript() {
        CardRegistry few = new CardRegistry(new Ir.ScriptSet(REGISTRY.cards().stream().filter(p -> !p.name().equals("Villein") && p.id() != 200107).toList(), "x"));
        CardSets.Official vampire = CardSets.card(200107);
        String text = "Crypt (2 cards)\n1x " + vampire.name() + "   5 aus   Toreador:" + vampire.group()
                + "\nLibrary (6 cards)\n2x Villein\n3x Blood Doll\n1x monocle of clarity\n1x Vilein\n";
        DeckList d = DeckList.read("x", text.lines().toList(), few);
        assertFalse(d.resolved());
        assertEquals(3, d.deck().library().size());
        assertEquals(java.util.Arrays.asList(200107, REGISTRY.byName("Villein").id(), null, 101240, null), d.lines().stream().map(DeckList.Line::unscripted).toList());
        assertEquals("Monocle of Clarity", d.lines().get(3).written());
        assertEquals(List.of(), d.lines().get(3).near());
        assertEquals(List.of("Vilein"), d.lines().stream().filter(DeckList.Line::unknown).map(DeckList.Line::written).toList());
        Deck whole = new Deck("x", List.of(200107), List.of(101240, 101240, REGISTRY.byName("Villein").id(), REGISTRY.byName("Blood Doll").id()));
        String written = DeckList.write(whole, "", "", few);
        assertTrue(written.contains("Library (4 cards)"), written);
        assertTrue(written.contains("Master (2)") && written.contains("Equipment (2)"), written);
        DeckList back = DeckList.read("x", written.lines().toList(), few);
        assertEquals(d.lines().stream().filter(l -> l.unscripted() != null).map(DeckList.Line::unscripted).sorted().toList(),
                back.lines().stream().filter(l -> l.unscripted() != null).map(DeckList.Line::unscripted).sorted().toList());
        assertEquals("Monocle of Clarity", DeckList.read("x", List.of("[crypt]", "1\t101240\tMonocle"), few).lines().getFirst().written());
        assertEquals("The library has 4 cards, it needs 60 to 90.", DeckRules.check(whole, few).get(1).text());
        assertEquals("High Stakes is banned.", DeckRules.check(new Deck("x", List.of(), List.of(100928)), few).getLast().text());
        assertNull(CardNames.official("Vilein"));
        assertNull(CardNames.official("Theo Bell"), "several of that name");
    }

    @Test
    void aTextWithSeveralDecks() throws IOException {
        String banu = Files.readString(ROOT.resolve("data/decks/Banu.txt"));
        String arika = Files.readString(ROOT.resolve("data/decks/Arika Turbo.txt"));
        List<DeckList> all = DeckList.readAll("x", (banu + "\n" + arika).lines().toList(), REGISTRY);
        assertEquals(List.of("Banu", "Arika Turbo"), all.stream().map(DeckList::name).toList());
        same(read(arika).deck(), all.get(1).deck(), "the second");
        assertTrue(DeckList.readAll("x", List.of("no deck", "at all"), REGISTRY).isEmpty());
    }

    @Test
    void whatMakesADeckLegal() throws IOException {
        Deck banu = Deck.read(ROOT.resolve("data/decks/Banu.txt"), REGISTRY).deck();
        assertEquals(List.of(), DeckRules.check(banu, REGISTRY));
        List<Integer> crypt = new ArrayList<>(banu.crypt().subList(0, 11));
        assertEquals(1, DeckRules.check(new Deck("x", crypt, banu.library()), REGISTRY).size(), "11 crypt cards");
        crypt.add(REGISTRY.cards().stream().filter(p -> "1".equals(p.traits().group())).findFirst().orElseThrow().id());
        assertTrue(DeckRules.check(new Deck("x", crypt, banu.library()), REGISTRY).getFirst().text().contains("groups 1, 6"));
        List<Integer> library = new ArrayList<>(banu.library().subList(0, 59));
        assertEquals(1, DeckRules.check(new Deck("x", banu.crypt(), library), REGISTRY).size(), "59 library cards");
        library.add(REGISTRY.byName("Dramatic Upheaval").id());
        List<DeckRules.Problem> p = DeckRules.check(new Deck("x", banu.crypt(), library), REGISTRY);
        assertEquals("Dramatic Upheaval is banned.", p.getFirst().text());
        assertEquals(1, p.size());
    }

    /** {@code banned.txt} is what the CSVs say. */
    @Test
    void theBannedCardsAreTheCsvs() throws IOException {
        List<Integer> csv = new ArrayList<>();
        for (String file : List.of("vtescrypt.csv", "vteslib.csv")) {
            try (var in = Files.newBufferedReader(ROOT.resolve(file)); var records = org.apache.commons.csv.CSVFormat.DEFAULT.builder()
                    .setHeader().setSkipHeaderRecord(true).get().parse(in)) {
                records.stream().filter(r -> !r.get("Banned").isBlank()).forEach(r -> csv.add(Integer.parseInt(r.get(0))));
            }
        }
        assertFalse(csv.isEmpty());
        List<Integer> ours = REGISTRY.cards().stream().map(p -> p.id()).filter(DeckRules::banned).toList();
        assertTrue(csv.containsAll(ours), ours.toString());
        csv.forEach(id -> assertTrue(DeckRules.banned(id), "banned: " + id));
    }

    /** {@code also.txt} is the CSVs' Aka column, and its names find their cards. */
    @Test
    void cardsAreFoundByTheirOtherNames() throws IOException {
        List<String> csv = new ArrayList<>();
        for (String file : List.of("vtescrypt.csv", "vteslib.csv")) {
            try (var in = Files.newBufferedReader(ROOT.resolve(file)); var records = org.apache.commons.csv.CSVFormat.DEFAULT.builder()
                    .setHeader().setSkipHeaderRecord(true).get().parse(in)) {
                records.forEach(r -> java.util.Arrays.stream(r.get("Aka").split(";")).filter(a -> !a.isBlank())
                        .forEach(a -> csv.add(r.get(0) + "\t" + a.strip())));
            }
        }
        assertEquals(csv, CardNames.also());
        CardNames names = REGISTRY.names();
        for (String line : csv) {
            String[] f = line.split("\t");
            int id = Integer.parseInt(f[0]);
            REGISTRY.find(id).ifPresent(p -> assertTrue(names.find(f[1] + (p.traits().advanced() ? " (ADV)" : ""), null, p.traits().crypt()).contains(p), line));
        }
        assertEquals(List.of(200240), names.find("Raven", null, true).stream().map(p -> p.id()).toList());
    }

    /** By hand: every deck of a file or folder ({@code -Dlists=}), with the lines that name no card. */
    @Test
    @EnabledIfSystemProperty(named = "lists", matches = ".+")
    void measure() throws IOException {
        Path at = Path.of(System.getProperty("lists"));
        List<Path> files;
        try (var s = Files.walk(at)) {
            files = s.filter(Files::isRegularFile).sorted().toList();
        }
        int decks = 0;
        int whole = 0;
        int lines = 0;
        int counts = 0;
        Map<String, Integer> unknown = new TreeMap<>();
        Pattern said = Pattern.compile("(?m)^(?:Crypt|Library)[ :]*[(\\[](\\d+) cards");
        for (Path f : files) {
            String text = Files.readString(f).replaceAll("<br>|</?p[^>]*>", "\n").replaceAll("<[^>]+>", "").replace("&#x27;", "'").replace("&amp;", "&").replace("&quot;", "\"");
            for (DeckList d : DeckList.readAll(f.getFileName().toString(), text.lines().toList(), REGISTRY)) {
                decks++;
                whole += d.resolved() ? 1 : 0;
                lines += d.lines().size();
                d.lines().stream().filter(l -> l.card() == null).forEach(l -> unknown.merge(l.written(), 1, Integer::sum));
            }
            Matcher m = said.matcher(text);
            while (m.find()) {
                counts += Integer.parseInt(m.group(1));
            }
        }
        System.out.println("LISTS " + decks + " decks, " + whole + " whole, " + lines + " lines, cards said " + counts + ", unknown names " + unknown.size());
        unknown.entrySet().stream().sorted(Map.Entry.<String, Integer>comparingByValue().reversed()).limit(40).forEach(e -> System.out.println("LISTS   " + e));
    }
}
