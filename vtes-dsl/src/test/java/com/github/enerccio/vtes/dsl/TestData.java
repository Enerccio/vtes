package com.github.enerccio.vtes.dsl;

import com.github.enerccio.vtes.cards.Card;
import com.github.enerccio.vtes.cards.CardDatabase;
import com.github.enerccio.vtes.cards.Rulings;
import com.github.enerccio.vtes.dsl.csv.CsvImport;

import java.nio.file.Path;
import java.util.Map;

/** The repository's card data, loaded once for all tests. */
final class TestData {

    static final Path ROOT = Path.of(System.getProperty("vtes.root", ".."));
    static final CardDatabase CARDS = CardDatabase.load(ROOT);
    static final Rulings RULINGS = Rulings.load(ROOT);

    private TestData() {
    }

    static CardScripts.Result compile(String source) {
        return CardScripts.compile(Map.of("test.vtes", source), RULINGS);
    }

    /** A script for the card with its traits imported from the CSV, then {@code body}. */
    static String card(int id, String body) {
        Card card = CARDS.find(id).orElseThrow();
        return "card " + id + " \"" + card.name() + "\" {\n" + CsvImport.traitsBlock(card, "  ") + body + "\n}\n";
    }
}
