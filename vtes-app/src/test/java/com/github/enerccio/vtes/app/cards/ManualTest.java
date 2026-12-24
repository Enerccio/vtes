package com.github.enerccio.vtes.app.cards;

import com.github.enerccio.vtes.app.replay.CardLibrary;
import com.github.enerccio.vtes.bots.CardCheck;
import com.github.enerccio.vtes.dsl.CardScripts;
import com.github.enerccio.vtes.dsl.Diagnostic;
import com.github.enerccio.vtes.dsl.catalog.Catalog;
import com.github.enerccio.vtes.dsl.compile.CustomChecks;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The manual of the card language ({@code manual/}): its reference is that of the language as it is, and its examples are cards that work. */
class ManualTest {

    private static final Path MANUAL = Path.of(System.getProperty("vtes.root", "..")).resolve("manual");
    private static final CardLibrary LIBRARY = new CardLibrary(null);
    private static final String HOW = " is stale. Write the reference again with: mvn test -pl vtes-app -am -Dtest=ManualTest -Dsurefire.failIfNoSpecifiedTests=false -Dmanual.write=true";

    /** The pages of {@code manual/reference} are made from the catalog and the card scripts; with {@code -Dmanual.write=true} they are written. */
    @Test
    void theReferenceIsCurrent() throws IOException {
        Path folder = MANUAL.resolve("reference");
        Map<String, String> pages = ManualReference.pages();
        if (Boolean.getBoolean("manual.write")) {
            for (String old : written(folder).keySet()) {
                if (!pages.containsKey(old)) {
                    Files.delete(folder.resolve(old));
                }
            }
            for (Map.Entry<String, String> p : pages.entrySet()) {
                Files.createDirectories(folder.resolve(p.getKey()).getParent());
                Files.writeString(folder.resolve(p.getKey()), p.getValue());
            }
        }
        Map<String, String> there = written(folder);
        assertEquals(pages.keySet(), there.keySet(), "manual/reference" + HOW);
        pages.forEach((name, text) -> assertEquals(text, there.get(name), "manual/reference/" + name + HOW));
    }

    /**
     * Every script of the pages compiles as a custom card without a message, or gives the one that stands under it; the whole cards also
     * work at the test table, and the engine can run the parts.
     */
    @Test
    void theExamplesWork() throws IOException {
        List<String> wrong = new ArrayList<>();
        List<ManualExamples.Example> cards = new ArrayList<>();
        List<ManualExamples.Example> parts = new ArrayList<>();
        for (Map.Entry<String, String> p : written(MANUAL.resolve("cards")).entrySet()) {
            for (ManualExamples.Example e : ManualExamples.of("cards/" + p.getKey(), p.getValue())) {
                CardScripts.Result r = e.compile();
                List<String> says = r.diagnostics().stream().map(Diagnostic::message).toList();
                if (e.wrong() != null) {
                    if (!e.wrong().lines().allMatch(says::contains)) {
                        wrong.add(e + "should say " + e.wrong() + "\nand says " + says);
                    }
                } else if (!says.isEmpty()) {
                    wrong.add(e + "\n" + r.diagnostics() + (e.whole() ? "" : "\n" + e.card()));
                } else if (e.whole()) {
                    cards.add(e);
                    String name = r.scripts().cards().getFirst().name();
                    if (LIBRARY.registry().cards().stream().anyMatch(c -> c.name().equalsIgnoreCase(name))) {
                        wrong.add(e + "has the name of an official card");
                    }
                } else {
                    parts.add(e);
                }
            }
        }
        cards.parallelStream().forEach(e -> {
            CardCheck.Report c = CardCheck.run(LIBRARY.registry().with(e.compile().scripts().cards()), CustomChecks.FIRST_ID, 60_000);
            if (e.part() ? !c.offered() && !c.works() || c.passed() : !c.passed()) {
                synchronized (wrong) {
                    wrong.add(e + "at the test table: " + (c.passed() ? "works, so it needs no 'part'" : c));
                }
            }
        });
        parts.parallelStream().forEach(e -> {
            CardCheck.Report c = CardCheck.run(LIBRARY.registry().with(e.compile().scripts().cards()), CustomChecks.FIRST_ID, 60_000);
            if (c.stopped() != null || c.missing().stream().anyMatch(x -> x.contains("can't run"))) {
                synchronized (wrong) {
                    wrong.add(e + "\nat the test table: " + c);
                }
            }
        });
        assertEquals(List.of(), wrong);
        assertTrue(cards.size() >= 30 && parts.size() >= 200, cards.size() + " cards and " + parts.size() + " parts");
    }

    /** Words in the text exist, links lead somewhere, and every wording is in the list of wordings. */
    @Test
    void whatThePagesNameIsThere() throws IOException {
        Map<String, String> pages = written(MANUAL);
        Set<String> known = new HashSet<>();
        new ScriptHelp(LIBRARY).all().forEach(w -> known.add(w.name()));
        Catalog.timings().values().forEach(t -> known.addAll(t.bindings().keySet()));
        Catalog.primitives().values().forEach(w -> w.params().forEach(x -> known.add(x.name())));
        known.addAll(Catalog.LASTING_SCOPES);
        known.addAll(Catalog.LIMIT_SCOPES);
        List<String> wrong = new ArrayList<>();
        Map<String, Set<String>> places = new HashMap<>();
        pages.forEach((name, text) -> places.put(name, headings(text).stream().map(ManualReference::slug).collect(Collectors.toSet())));
        pages.forEach((name, text) -> {
            if (!name.startsWith("reference/")) {
                wrong.addAll(ManualExamples.unknown(name, text, known));
            }
            for (Matcher m = LINK.matcher(text); m.find(); ) {
                String to = m.group(1).isEmpty() ? name : Path.of(name).resolveSibling(m.group(1)).normalize().toString().replace('\\', '/');
                if (!pages.containsKey(to)) {
                    wrong.add(name + ": there is no " + m.group(1));
                } else if (m.group(2) != null && !places.get(to).contains(m.group(2))) {
                    wrong.add(name + ": there is no " + m.group(1) + "#" + m.group(2));
                }
            }
        });
        String list = pages.get("cards/wordings/index.md");
        pages.forEach((name, text) -> {
            if (name.startsWith("cards/wordings/") && !name.endsWith("index.md")) {
                headings(text).stream().skip(1).filter(h -> !list.contains("(" + name.substring("cards/wordings/".length()) + "#" + ManualReference.slug(h) + ")"))
                        .forEach(h -> wrong.add("cards/wordings/index.md does not name \"" + h + "\" of " + name));
            }
        });
        assertEquals(List.of(), wrong);
    }

    /** The app links to pages that exist, and to none when no address is set. */
    @Test
    void theAppsLinks() {
        assertEquals("https://example.org/vtes/cards/wordings/", new Manual("https://example.org/vtes/").page("cards/wordings"));
        assertNull(new Manual("").page("cards"));
        for (String page : List.of("cards", "cards/wordings", "reference")) {
            assertTrue(Files.isRegularFile(MANUAL.resolve(page).resolve("index.md")), page);
        }
    }

    private static final Pattern LINK = Pattern.compile("]\\((?!https?:)([^)#\\s]*)(?:#([^)\\s]*))?\\)");

    private static List<String> headings(String text) {
        List<String> out = new ArrayList<>();
        boolean block = false;
        for (String line : text.lines().toList()) {
            block ^= line.startsWith("```");
            if (!block && line.matches("#{1,4} .*")) {
                out.add(line.replaceFirst("#+ ", "").replace("`", ""));
            }
        }
        return out;
    }

    private static Map<String, String> written(Path folder) throws IOException {
        Map<String, String> out = new TreeMap<>();
        if (Files.isDirectory(folder)) {
            try (Stream<Path> files = Files.walk(folder)) {
                for (Path f : files.filter(Files::isRegularFile).toList()) {
                    if (f.toString().endsWith(".md")) {
                        out.put(folder.relativize(f).toString().replace('\\', '/'), Files.readString(f, StandardCharsets.UTF_8));
                    }
                }
            }
        }
        return out;
    }
}
