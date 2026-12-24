package com.github.enerccio.vtes.app.cards;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

import com.github.enerccio.vtes.app.cards.draw.ArtReader;

/**
 * A custom card as a file: a zip with its script ({@code card.vtes}), what only its picture needs ({@code look.json}, {@link Look}) and its art
 * ({@code art.jpg}), and a symbol for the clan's place ({@code clan.png}). Which set it is in is not in the file, though its look may ask for the set's number.
 *
 * @param art  a JPEG or PNG, null for none
 * @param clan the same
 */
public record CardFile(String script, Look look, byte[] art, byte[] clan) {

    /** The most a file may have, zipped. */
    public static final int BYTES = 12 << 20;

    static final String SCRIPT = "card.vtes";
    static final String LOOK = "look.json";
    static final String ART = "art.jpg";
    static final String CLAN = "clan.png";
    private static final int ENTRIES = 20;
    static final int TEXT = 200_000;

    public byte[] zip() throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(out)) {
            for (Map.Entry<String, byte[]> f : files().entrySet()) {
                zip.putNextEntry(new ZipEntry(f.getKey()));
                zip.write(f.getValue());
                zip.closeEntry();
            }
        }
        return out.toByteArray();
    }

    /** What is in the zip, by the names there. */
    Map<String, byte[]> files() {
        Map<String, byte[]> out = new LinkedHashMap<>();
        out.put(SCRIPT, script.getBytes(StandardCharsets.UTF_8));
        out.put(LOOK, look.json().getBytes(StandardCharsets.UTF_8));
        if (art != null) {
            out.put(ART, art);
        }
        if (clan != null) {
            out.put(CLAN, clan);
        }
        return out;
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
        byte[] clan = null;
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
                    case CLAN -> clan = bytes(zip, ArtReader.BYTES);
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
        return new CardFile(script, look, art, clan);
    }

    private static byte[] bytes(ZipInputStream zip, int most) throws IOException {
        byte[] b = zip.readNBytes(most + 1);
        if (b.length > most) {
            throw new IllegalArgumentException("What is in the file is too large for a card.");
        }
        return b;
    }
}
