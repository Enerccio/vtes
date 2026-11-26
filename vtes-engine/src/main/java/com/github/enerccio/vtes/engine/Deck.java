package com.github.enerccio.vtes.engine;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/** A deck as card ids, one entry per copy. */
public record Deck(String name, List<Integer> crypt, List<Integer> library) {
    public Deck {
        crypt = List.copyOf(crypt);
        library = List.copyOf(library);
    }

    /**
     * Reads a deck list in the precon format of {@code data/decks/} ({@code count<TAB>id<TAB>name} lines, crypt first,
     * then {@code [library]}); named after the file.
     */
    public static Deck read(Path file) throws IOException {
        return parse(file.getFileName().toString(), Files.readAllLines(file));
    }

    /** The same format from lines read elsewhere (a deck bundled as a resource). */
    public static Deck parse(String name, List<String> lines) {
        List<Integer> crypt = new ArrayList<>();
        List<Integer> library = new ArrayList<>();
        List<Integer> into = crypt;
        for (String line : lines) {
            if (line.startsWith("[library]")) {
                into = library;
            }
            String[] f = line.split("\t");
            if (f.length >= 3 && f[0].matches("\\d+")) {
                for (int i = 0; i < Integer.parseInt(f[0]); i++) {
                    into.add(Integer.parseInt(f[1]));
                }
            }
        }
        return new Deck(name, crypt, library);
    }
}
