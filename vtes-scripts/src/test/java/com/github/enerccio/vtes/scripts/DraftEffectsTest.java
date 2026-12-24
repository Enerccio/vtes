package com.github.enerccio.vtes.scripts;

import com.github.enerccio.vtes.dsl.ir.Ir;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The draft blocks of the scripts against the list of draft texts ({@code data/draft}). */
class DraftEffectsTest {

    /** A row of the list. */
    private record Row(int id, String name, String sets, String kind, String text) {
    }

    private static List<Row> rows() throws IOException {
        return Files.readAllLines(TestData.ROOT.resolve("data/draft/draft-effects.tsv")).stream().skip(1).map(l -> l.split("\t"))
                .map(f -> new Row(Integer.parseInt(f[0]), f[1], f[2], f[3], f[4].replace("\\n", "\n"))).toList();
    }

    @Test
    void theScriptsSayWhatTheListSays() throws IOException {
        Map<Integer, Ir.CardProgram> cards = TestData.compileShipped().scripts().cards().stream().collect(Collectors.toMap(Ir.CardProgram::id, p -> p));
        Map<Integer, Row> rows = rows().stream().collect(Collectors.toMap(Row::id, r -> r, (a, b) -> a, TreeMap::new));
        assertEquals(223, rows.size());
        StringBuilder wrong = new StringBuilder();
        for (Row r : rows.values()) {
            Ir.CardProgram p = cards.get(r.id());
            assertEquals(p.name(), TestData.CARDS.find(r.id()).orElseThrow().name());
            assertEquals(p.name(), r.name());
            if (p.draft() == null) {
                assertEquals("own", r.kind(), r.name() + " only repeats a mode, and has no draft block");
            } else if (!r.text().equals(p.draft().text())) {
                wrong.append(r.id()).append(' ').append(r.name()).append(": ").append(p.draft().text()).append("\n  the list: ").append(r.text()).append('\n');
            }
        }
        cards.values().stream().filter(p -> p.draft() != null && !p.draft().text().isEmpty() && !rows.containsKey(p.id()))
                .forEach(p -> wrong.append(p.name()).append(" has a draft text that is not in the list\n"));
        assertEquals("", wrong.toString());
    }

    /** The program a game without draft effects reads has none of them; with them they stand behind the card's own modes. */
    @Test
    void theyAreBesideTheCardsOwnModes() {
        for (Ir.CardProgram p : TestData.compileShipped().scripts().cards()) {
            assertFalse(p.drafted());
            assertEquals(p.traits().text(), p.says());
            assertTrue(p.modes().stream().allMatch(m -> m.traits() == null));
            Ir.CardProgram d = p.withDraft();
            if (p.draft() == null) {
                assertTrue(d == p);
                continue;
            }
            assertEquals(p.modes(), d.modes().subList(0, d.ownModes()), p.name());
            assertEquals(p.draft().modes(), d.modes().subList(d.ownModes(), d.modes().size()), p.name());
            assertTrue(d.says().startsWith(p.traits().text()) && d.says().endsWith(p.draft().text()), d.says());
            for (int i = d.ownModes(); i < d.modes().size(); i++) {
                Ir.CardProgram as = d.as(i);
                assertEquals(d.modes().get(i).traits(), as.traits());
                assertEquals(d.modes().get(i).tags(), as.tags());
                assertEquals(p.traits(), as.as(0).traits(), "the card's own mode again");
                assertEquals(p.tags(), as.as(0).tags());
                assertNull(as.modes().getFirst().traits());
            }
        }
    }
}
