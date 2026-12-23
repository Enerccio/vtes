package com.github.enerccio.vtes.app.decks;

import com.github.enerccio.vtes.app.replay.CardLibrary;
import com.github.enerccio.vtes.engine.DeckList;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Files of deck lists, as they are uploaded. */
class DeckImportTest {

    private static final CardLibrary LIBRARY = new CardLibrary("");

    private static byte[] zip(Object... namesAndContents) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (ZipOutputStream z = new ZipOutputStream(out)) {
            for (int i = 0; i < namesAndContents.length; i += 2) {
                z.putNextEntry(new ZipEntry((String) namesAndContents[i]));
                z.write((byte[]) namesAndContents[i + 1]);
                z.closeEntry();
            }
        }
        return out.toByteArray();
    }

    private static byte[] utf8(String s) {
        return s.getBytes(StandardCharsets.UTF_8);
    }

    @Test
    void aZipOfDecks() throws IOException {
        List<DeckList> all = DeckImport.read("decks.zip", zip("a/One [by Márcio].txt", utf8("4xVillein\n"), "a/picture.png", new byte[]{1, 2},
                "__MACOSX/a/._One.txt", utf8("4xVillein\n"), "Two.TXT", utf8("Deck Name: The Second\n\nCrypt (0 cards)\nLibrary (2 cards)\n2x Vilein\n")), LIBRARY.registry());
        assertEquals(2, all.size());
        assertTrue(all.getFirst().resolved());
        assertEquals("The Second", all.get(1).name());
        DeckList chosen = DeckImport.choose(all.get(1), 0, LIBRARY.registry().byName("Villein"));
        assertEquals(List.of("2x Vilein"), Cards.of(all.get(1)).missing());
        assertEquals(2, chosen.deck().library().size());
        assertTrue(Cards.of(chosen).missing().isEmpty());
    }

    /** A small file that unpacks to more than any decks are is refused. */
    @Test
    void aBombIsRefused() throws IOException {
        byte[] bomb = zip("a.txt", new byte[DeckImport.MAX_BYTES + 1]);
        assertThrows(IOException.class, () -> DeckImport.read("bomb.zip", bomb, LIBRARY.registry()));
    }

    @Test
    void oldEncodingsAreRead() throws IOException {
        DeckList d = DeckImport.read("Alt.txt", "Description: très\nCrypt (0)\nLibrary (4)\n4x Villein\n".getBytes(Charset.forName("windows-1252")), LIBRARY.registry()).getFirst();
        assertEquals("très", d.description());
        assertEquals("Alt", d.name());
        assertTrue(DeckImport.read("x.txt", utf8("nothing here"), LIBRARY.registry()).isEmpty());
    }
}
