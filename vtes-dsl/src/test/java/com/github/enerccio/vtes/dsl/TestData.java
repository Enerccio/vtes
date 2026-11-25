package com.github.enerccio.vtes.dsl;

import com.github.enerccio.vtes.cards.CardDatabase;
import com.github.enerccio.vtes.cards.Rulings;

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
        return CardScripts.compile(Map.of("test.vtes", source), CARDS, RULINGS);
    }
}
