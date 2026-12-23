package com.github.enerccio.vtes.app.decks;

import com.github.enerccio.vtes.dsl.ir.Ir;
import com.github.enerccio.vtes.engine.CardRegistry;
import com.github.enerccio.vtes.engine.DeckList;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/** Reads deck lists out of texts, files and ZIP files of them ({@link DeckList} knows the formats). */
public final class DeckImport {

    /** The most a text or an unpacked ZIP file may hold. */
    static final int MAX_BYTES = 20_000_000;
    static final int MAX_FILES = 2_000;
    /** The most decks of one import: a page of more can't be looked through. */
    public static final int MAX_DECKS = 500;

    private DeckImport() {
    }

    /**
     * @param file the file's name; a deck that has none is called after it
     * @throws IOException when it can't be read, with what to tell the user
     */
    public static List<DeckList> read(String file, byte[] content, CardRegistry registry) throws IOException {
        List<DeckList> out = new ArrayList<>();
        if (content.length > 3 && content[0] == 'P' && content[1] == 'K' && content[2] == 3) {
            int left = MAX_BYTES;
            int files = 0;
            // a name that is not in UTF-8 is only a fallback for the deck's: ISO 8859-1 reads any
            try (ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(content), StandardCharsets.ISO_8859_1)) {
                for (ZipEntry e = zip.getNextEntry(); e != null; e = zip.getNextEntry()) {
                    if (++files > MAX_FILES) {
                        throw new IOException(file + " has more than " + MAX_FILES + " files.");
                    }
                    String name = e.getName().substring(e.getName().lastIndexOf('/') + 1);
                    if (e.isDirectory() || name.startsWith(".") || e.getName().startsWith("__MACOSX") || !name.toLowerCase(Locale.ROOT).endsWith(".txt")) {
                        continue;
                    }
                    byte[] b = most(zip, left, file);
                    left -= b.length;
                    out.addAll(read(name, text(b), registry));
                }
            }
        } else {
            if (content.length > MAX_BYTES) {
                throw new IOException(file + " is too large.");
            }
            out.addAll(read(file, text(content), registry));
        }
        if (out.size() > MAX_DECKS) {
            throw new IOException(file + " holds " + out.size() + " decks; import at most " + MAX_DECKS + " at once.");
        }
        return out;
    }

    /** @param file what a deck is called that doesn't say, without the extension */
    public static List<DeckList> read(String file, String text, CardRegistry registry) {
        String name = file.replaceFirst("(?i)\\.(txt|dek|deck)$", "");
        return DeckList.readAll(name, text.replace("\uFEFF", "").lines().toList(), registry);
    }

    private static byte[] most(InputStream in, int limit, String file) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buffer = new byte[8192];
        for (int n = in.read(buffer); n >= 0; n = in.read(buffer)) {
            out.write(buffer, 0, n);
            if (out.size() > limit) {
                throw new IOException(file + " is too large when unpacked.");
            }
        }
        return out.toByteArray();
    }

    /** UTF-8, else the Windows encoding older programs write. */
    private static String text(byte[] b) {
        try {
            return StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(b)).toString();
        } catch (CharacterCodingException e) {
            return new String(b, Charset.forName("windows-1252"));
        }
    }

    /** The list with a card chosen for one of its lines. */
    public static DeckList choose(DeckList list, int line, Ir.CardProgram card) {
        List<DeckList.Line> lines = new ArrayList<>(list.lines());
        DeckList.Line l = lines.get(line);
        lines.set(line, card == null ? new DeckList.Line(l.crypt(), l.count(), l.written(), null, l.near(), l.unscripted())
                : new DeckList.Line(card.traits().crypt(), l.count(), l.written(), card.id(), l.near()));
        return new DeckList(list.name(), list.author(), list.description(), lines);
    }
}
