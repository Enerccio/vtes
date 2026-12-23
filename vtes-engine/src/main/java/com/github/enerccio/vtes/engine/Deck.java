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
     * A deck list read against the card scripts: {@code unknown} names the cards that have no script (or no single one:
     * an ambiguous crypt name), each once; the deck holds the others.
     */
    public record Read(Deck deck, List<String> unknown) {
        public Read {
            unknown = List.copyOf(unknown);
        }

        public boolean complete() {
            return unknown.isEmpty() && !deck.crypt().isEmpty() && !deck.library().isEmpty();
        }
    }

    /**
     * Reads a deck list in the precon format of {@code data/decks/} ({@code count<TAB>id<TAB>name} lines, crypt first,
     * then {@code [library]}); named after the file.
     */
    public static Deck read(Path file) throws IOException {
        return parse(file.getFileName().toString(), Files.readAllLines(file));
    }

    /** Reads a deck list in any format ({@link #parse(String, List, CardRegistry)}); named after the file. */
    public static Read read(Path file, CardRegistry registry) throws IOException {
        return parse(file.getFileName().toString(), Files.readAllLines(file), registry);
    }

    /** The precon format from lines read elsewhere (a deck bundled as a resource). */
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

    /**
     * Reads a deck list in any format of {@link DeckList}. {@code unknown} has the names (in the precon format the ids) that fit
     * no card, or several namesakes.
     */
    public static Read parse(String name, List<String> lines, CardRegistry registry) {
        DeckList list = DeckList.read(name, lines, registry);
        List<String> unknown = list.lines().stream().filter(l -> l.card() == null).map(DeckList.Line::written).distinct().toList();
        Deck d = list.deck();
        return new Read(new Deck(name, d.crypt(), d.library()), unknown);
    }
}
