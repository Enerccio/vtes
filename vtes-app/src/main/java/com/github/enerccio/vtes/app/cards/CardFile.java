package com.github.enerccio.vtes.app.cards;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.StandardCharsets;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

import com.github.enerccio.vtes.app.cards.draw.ArtReader;

/**
 * A custom card as a file: a zip with its script ({@code card.vtes}), what only its picture needs ({@code look.json}, {@link Look}) and its art
 * ({@code art.jpg}).
 *
 * @param art a JPEG or PNG, null for none
 */
public record CardFile(String script, Look look, byte[] art) {

    /** The most a file may have, zipped. */
    public static final int BYTES = 11 << 20;

    private static final String SCRIPT = "card.vtes";
    private static final String LOOK = "look.json";
    private static final String ART = "art.jpg";
    private static final int ENTRIES = 20;
    private static final int TEXT = 200_000;

    public byte[] zip() throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(out)) {
            entry(zip, SCRIPT, script.getBytes(StandardCharsets.UTF_8));
            entry(zip, LOOK, look.json().getBytes(StandardCharsets.UTF_8));
            if (art != null) {
                entry(zip, ART, art);
            }
        }
        return out.toByteArray();
    }

    private static void entry(ZipOutputStream zip, String name, byte[] data) throws IOException {
        zip.putNextEntry(new ZipEntry(name));
        zip.write(data);
        zip.closeEntry();
    }

    /**
     * Reads what somebody sent; the art is as it came, for {@link ArtReader} to read.
     *
     * @throws IllegalArgumentException when it is no such file, with the reason for people
     */
    public static CardFile read(byte[] data) {
        String script = null;
        Look look = Look.DEFAULT;
        byte[] art = null;
        try (ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(data))) {
            int n = 0;
            for (ZipEntry e = zip.getNextEntry(); e != null; e = zip.getNextEntry()) {
                if (++n > ENTRIES) {
                    throw new IllegalArgumentException("There is too much in the file for a card.");
                }
                switch (e.getName()) {
                    case SCRIPT -> script = StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(bytes(zip, TEXT))).toString();
                    case LOOK -> look = Look.of(new String(bytes(zip, TEXT), StandardCharsets.UTF_8));
                    case ART -> art = bytes(zip, ArtReader.BYTES);
                    default -> bytes(zip, ArtReader.BYTES); // nothing of a card's
                }
            }
        } catch (CharacterCodingException e) {
            throw new IllegalArgumentException("The script in the file is no text.");
        } catch (IOException e) {
            throw new IllegalArgumentException("The file can't be read.");
        }
        if (script == null) {
            throw new IllegalArgumentException("This is no file of a custom card: it is a zip with a " + SCRIPT + " in it.");
        }
        return new CardFile(script, look, art);
    }

    private static byte[] bytes(ZipInputStream zip, int most) throws IOException {
        byte[] b = zip.readNBytes(most + 1);
        if (b.length > most) {
            throw new IllegalArgumentException("What is in the file is too large for a card.");
        }
        return b;
    }
}
