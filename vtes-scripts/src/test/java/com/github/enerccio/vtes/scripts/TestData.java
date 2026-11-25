package com.github.enerccio.vtes.scripts;

import com.github.enerccio.vtes.cards.CardDatabase;
import com.github.enerccio.vtes.cards.Rulings;
import com.github.enerccio.vtes.dsl.CardScripts;

import java.nio.file.Path;

/** The repository's card data, loaded once for all tests. */
final class TestData {

    static final Path ROOT = Path.of(System.getProperty("vtes.root", ".."));
    static final CardDatabase CARDS = CardDatabase.load(ROOT);
    static final Rulings RULINGS = Rulings.load(ROOT);

    private TestData() {
    }

    /** The scripts this module ships, loaded the way the engine will load them. */
    static CardScripts.Result compileShipped() {
        return CardScripts.compileCardFiles(CardScriptSources.load(), RULINGS);
    }
}
