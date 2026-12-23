package com.github.enerccio.vtes.app.decks;

import com.github.enerccio.vtes.app.replay.CardLibrary;
import com.github.enerccio.vtes.engine.CardRegistry;
import com.github.enerccio.vtes.engine.DeckList;
import org.junit.jupiter.api.Test;

import java.io.IOException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The links of VDB that carry their deck, written as VDB writes them (its getDeckInUrl.js). */
class DeckLinkTest {

    private static final CardRegistry REGISTRY = new CardLibrary(null).registry();

    @Test
    void theDeckIsInTheLink() throws IOException {
        int monocle = com.github.enerccio.vtes.engine.CardNames.official("Monocle of Clarity").id();
        DeckList d = DeckLink.read(" https://vdb.im/decks/deck?name=Bleed%20+%20Votes&author=Some%20One&description=Line%20one%0AA%2C%20b%20%26%20c%20%23%201#"
                + "200107=12;100001=0;101=1;100519=2;" + monocle + "=1;999999=3 \n", REGISTRY);
        assertEquals("Bleed + Votes", d.name());
        assertEquals("Some One", d.author());
        assertEquals("Line one\nA, b & c # 1", d.description());
        assertEquals(4, d.lines().size());
        assertEquals(REGISTRY.get(200107).name(), d.lines().getFirst().written());
        assertEquals(12, d.deck().crypt().size());
        assertEquals(2, d.deck().library().size());
        assertEquals(monocle, d.lines().get(2).unscripted());
        assertTrue(d.lines().get(3).unknown());
    }

    @Test
    void otherLinksSayWhatToDo() throws IOException {
        assertNull(DeckLink.read("2x Villein\n1x Blood Doll", REGISTRY));
        assertTrue(assertThrows(IOException.class, () -> DeckLink.read("https://vdb.im/decks/a1b2c3d4e", REGISTRY)).getMessage().contains("Deck-in-URL"));
        assertTrue(assertThrows(IOException.class, () -> DeckLink.read("https://amaranth.vtes.co.nz/#deck/abc", REGISTRY)).getMessage().contains("Amaranth"));
        assertTrue(assertThrows(IOException.class, () -> DeckLink.read("https://vdb.im.example.com/decks/deck#200107=12", REGISTRY)).getMessage().contains("example.com"));
    }
}
