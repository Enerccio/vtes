package com.github.enerccio.vtes.dsl;

import com.github.enerccio.vtes.cards.Card;
import com.github.enerccio.vtes.dsl.ir.Ir;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

/** Compiles every script in cards/: a broken script fails the build (docs/design.md, Card scripting). */
class CardScriptsTest {

    static CardScripts.Result result;

    @BeforeAll
    static void compileAll() {
        result = CardScripts.compileDirectory(TestData.ROOT.resolve("cards"), TestData.CARDS, TestData.RULINGS);
    }

    @Test
    void allScriptsCompileWithoutErrorsOrWarnings() {
        if (!result.diagnostics().isEmpty()) {
            fail(result.diagnostics().stream().map(Diagnostic::toString).collect(Collectors.joining("\n")));
        }
    }

    /** Milestone 1: every non-vanilla card of the two precons has a script. */
    @Test
    void milestoneOneIsCovered() throws IOException {
        Set<Integer> scripted = result.scripts().cards().stream().map(Ir.CardProgram::id).collect(Collectors.toSet());
        List<String> missing = new ArrayList<>();
        for (String deck : List.of("v5-toreador.txt", "v5-tremere.txt")) {
            for (String line : Files.readAllLines(TestData.ROOT.resolve("data/decks").resolve(deck))) {
                String[] parts = line.split("\t");
                if (parts.length != 3 || !parts[1].matches("\\d+")) {
                    continue;
                }
                int id = Integer.parseInt(parts[1]);
                Card card = TestData.CARDS.find(id).orElseThrow();
                if (!scripted.contains(id) && !vanilla(card)) {
                    missing.add(id + " " + card.name());
                }
            }
        }
        assertEquals(List.of(), missing);
    }

    /** A crypt card whose text is only its sect and title ("Camarilla Prince of Cape Town.") has nothing to script. */
    static boolean vanilla(Card card) {
        return card instanceof Card.Crypt && !card.text().contains(":") && card.text().trim().split("\\.\\s").length == 1;
    }

    @Test
    void versionsAreStable() {
        CardScripts.Result again = CardScripts.compileDirectory(TestData.ROOT.resolve("cards"), TestData.CARDS, TestData.RULINGS);
        assertEquals(result.scripts().version(), again.scripts().version());
        assertTrue(result.scripts().cards().stream().allMatch(c -> c.version().length() == 12));
    }
}
