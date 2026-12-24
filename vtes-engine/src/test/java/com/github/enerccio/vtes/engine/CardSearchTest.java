package com.github.enerccio.vtes.engine;

import com.github.enerccio.vtes.cards.CardType;
import com.github.enerccio.vtes.cards.Discipline;
import com.github.enerccio.vtes.dsl.ir.Ir;
import org.apache.commons.csv.CSVFormat;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The card search, and the sets it knows ({@code sets.txt} against the CSVs and the precons of data/decks). */
class CardSearchTest {

    private static final CardRegistry REGISTRY = Scenario.REGISTRY;
    private static final CardSearch SEARCH = new CardSearch(REGISTRY);
    private static final Path ROOT = Path.of(System.getProperty("vtes.root", ".."));

    private static List<Ir.CardProgram> find(Consumer<CardSearch.Query> set) {
        CardSearch.Query q = new CardSearch.Query();
        set.accept(q);
        return SEARCH.find(q);
    }

    @Test
    void byName() {
        assertEquals("Villein", find(q -> q.name = "vill").getFirst().name());
        assertEquals("Sudden Reversal", find(q -> q.name = "sud rev").getFirst().name());
        assertEquals("Blood Doll", find(q -> q.name = "blood doll").getFirst().name(), "the exact name comes first");
        assertTrue(find(q -> q.name = "etienne").stream().anyMatch(p -> p.name().equals("Étienne Fauberge")));
        assertEquals("Flamethrower", find(q -> q.name = "Flame Thrower").getFirst().name());
        assertTrue(find(q -> q.name = "no such card").isEmpty());
        assertEquals(REGISTRY.cards().size(), find(q -> { }).size());
    }

    @Test
    void byWhatIsOnTheCard() {
        List<Ir.CardProgram> princes = find(q -> {
            q.clans = Set.of("Ventrue");
            q.titles = Set.of("prince");
            q.disciplines = Set.of(Discipline.DOMINATE, Discipline.FORTITUDE);
            q.superior = true;
            q.capacityTo = 7;
        });
        assertFalse(princes.isEmpty());
        for (Ir.CardProgram p : princes) {
            assertEquals("prince", p.traits().title());
            assertTrue(p.traits().capacity() <= 7);
            assertTrue(DeckList.disciplines(p).contains("DOM") && DeckList.disciplines(p).contains("FOR"), p.name());
        }
        List<Ir.CardProgram> wakes = find(q -> {
            q.types = Set.of(CardType.REACTION);
            q.text = "Wakes";
            q.poolTo = 0;
            q.crypt = false;
        });
        assertTrue(wakes.stream().anyMatch(p -> p.name().equals("On the Qui Vive")));
        assertTrue(find(q -> q.clans = Set.of("Ministry")).size() > 50, "clans by today's names");
        assertTrue(find(q -> q.tags = Set.of("hunting_ground")).size() > 20);
        assertTrue(find(q -> q.legal = true).stream().noneMatch(p -> DeckRules.banned(p.id())));
        assertTrue(find(q -> q.sets = Set.of("Jyhad")).size() > 300);
    }

    /** A new set or errata in the CSVs: run scripts/sets.py. */
    @Test
    void theSetsAreTheCsvs() throws IOException {
        for (String file : List.of("vtescrypt.csv", "vteslib.csv")) {
            try (var in = Files.newBufferedReader(ROOT.resolve(file)); var records = CSVFormat.DEFAULT.builder().setHeader().setSkipHeaderRecord(true).get().parse(in)) {
                records.forEach(r -> {
                    int id = Integer.parseInt(r.get(0));
                    assertEquals(Stream.of(r.get("Set").split(",")).map(s -> s.strip().split(":")[0]).filter(s -> !s.isEmpty())
                            .map(s -> s.toLowerCase().startsWith("promo") ? "Promo" : s).distinct().toList(), CardSets.of(id), r.get("Name"));
                    for (String s : r.get("Set").split(",")) {
                        String[] printed = s.strip().split(":");
                        if (!printed[0].isEmpty()) {
                            assertEquals(printed.length == 1 ? List.of() : Stream.of(printed[1].split("/")).map(String::strip).filter(x -> x.matches("[CURV](\\d+½?|½)?")).toList(),
                                    CardSets.sheets(id, printed[0].toLowerCase().startsWith("promo") ? "Promo" : printed[0]).stream().map(x -> x.rarity().code() + x.times()).toList(), r.get("Name"));
                        }
                    }
                    boolean crypt = file.equals("vtescrypt.csv");
                    assertEquals(new CardSets.Official(id, r.get("Type"), crypt ? r.get("Group") : "",
                            r.get("Name") + (crypt && !r.get("Adv").isEmpty() ? " (ADV)" : "")), CardSets.card(id));
                    assertEquals(crypt, CardSets.card(id).crypt());
                    assertEquals(id, CardNames.official(CardSets.card(id).name() + (crypt ? " (G" + r.get("Group") + ")" : "")).id(), "found by its name");
                });
            }
        }
    }

    /** The rarity is the one in the set asked for. */
    @Test
    void byRarity() {
        assertEquals(List.of("uncommon", "rare"), CardSets.sheets(100819, "KoT").stream().map(s -> s.rarity().word()).toList(), "on two sheets");
        assertEquals("rare, 2 on the sheet", CardSets.sheets(100819, "Jyhad").getFirst().toString());
        assertEquals(List.of(), CardSets.sheets(100819, "V5"));
        List<Integer> uncommon = find(q -> {
            q.sets = Set.of("KoT");
            q.rarities = Set.of(Rarity.UNCOMMON);
        }).stream().map(Ir.CardProgram::id).toList();
        assertTrue(uncommon.contains(100819));
        assertEquals(100, uncommon.size());
        assertFalse(find(q -> {
            q.sets = Set.of("Jyhad");
            q.rarities = Set.of(Rarity.UNCOMMON);
        }).stream().anyMatch(p -> p.id() == 100819), "it was rare there");
        List<Ir.CardProgram> any = find(q -> q.rarities = Set.of(Rarity.values()));
        assertEquals(CardSets.cards().stream().filter(o -> CardSets.of(o.id()).stream().anyMatch(s -> !CardSets.sheets(o.id(), s).isEmpty())
                && REGISTRY.find(o.id()).isPresent()).count(), any.size());
        assertTrue(any.size() > 3000 && any.size() < REGISTRY.cards().size(), "cards of precons and promos have none: " + any.size());
        assertEquals("Jyhad (rare, 2 on the sheet), Vampire: The Eternal Struggle (rare), Camarilla Edition (rare, 2 on the sheet), Keepers of Tradition (uncommon; rare)",
                CardSets.printed(100819));
        assertEquals("", CardSets.printed(1_000_000));
    }

    /** The precons of data/decks were made from the same codes: each is one of the list. */
    @Test
    void thePreconsAreThoseOfTheDecks() throws IOException {
        List<Deck> ours = new ArrayList<>();
        try (var files = Files.list(ROOT.resolve("data/decks"))) {
            for (Path f : files.filter(f -> f.getFileName().toString().matches("(v5|v5a|nb|nb3|sp|sv5|sw)-.*\\.txt")).toList()) {
                ours.add(DeckList.read(f.getFileName().toString(), Files.readAllLines(f), REGISTRY).deck());
            }
        }
        assertTrue(ours.size() > 20);
        List<List<Integer>> all = CardSets.precons().stream().map(p -> p.cards().entrySet().stream()
                .flatMap(e -> java.util.Collections.nCopies(e.getValue(), e.getKey()).stream()).sorted().toList()).toList();
        for (Deck d : ours) {
            assertTrue(all.contains(Stream.concat(d.crypt().stream(), d.library().stream()).sorted().toList()), d.name());
        }
        assertEquals(CardSets.precons().size(), CardSets.precons().stream().map(CardSets.Precon::label).distinct().count(), "each has a name of its own");
    }
}
