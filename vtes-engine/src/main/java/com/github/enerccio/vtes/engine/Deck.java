package com.github.enerccio.vtes.engine;

import com.github.enerccio.vtes.dsl.ir.Ir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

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

    /** Reads a deck list in either format ({@link #parse(String, List, CardRegistry)}); named after the file. */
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

    private static final Pattern VDB_CARD = Pattern.compile("^(\\d+)x\\s+(.+?)\\s*$");
    /** A crypt line: name, capacity, disciplines, title, then clan:group ("4x Erlik  10 AUS CEL ...  Harbinger of Skulls:3"). */
    private static final Pattern VDB_CRYPT = Pattern.compile("^(.+?)\\s+\\d+(?:\\s.*?)?(?::(\\S+))?$");

    /**
     * Reads a deck list in the precon format, or in VDB's text export (a "Crypt (...)" and a "Library (...)" section,
     * {@code 2x Name} lines; a crypt line goes on with capacity, disciplines, title and {@code clan:group}). VDB names are
     * the VEKN CSV names ("Barrens, The"), resolved against the scripts' names; a crypt name shared by several scripts
     * (base and advanced, other groups) is told apart by its group and "(ADV)".
     */
    public static Read parse(String name, List<String> lines, CardRegistry registry) {
        boolean vdb = lines.stream().anyMatch(l -> l.startsWith("Crypt (")) && lines.stream().anyMatch(l -> l.startsWith("Library ("));
        if (!vdb) {
            Deck d = parse(name, lines);
            List<String> unknown = new ArrayList<>();
            for (int id : concat(d)) {
                if (registry.find(id).isEmpty() && !unknown.contains(String.valueOf(id))) {
                    unknown.add(String.valueOf(id));
                }
            }
            return new Read(d, unknown);
        }
        List<Integer> crypt = new ArrayList<>();
        List<Integer> library = new ArrayList<>();
        List<String> unknown = new ArrayList<>();
        Boolean inCrypt = null;
        for (String line : lines) {
            if (line.startsWith("Crypt (")) {
                inCrypt = true;
                continue;
            }
            if (line.startsWith("Library (")) {
                inCrypt = false;
                continue;
            }
            Matcher m = VDB_CARD.matcher(line);
            if (inCrypt == null || !m.matches()) {
                continue;
            }
            int count = Integer.parseInt(m.group(1));
            String rest = m.group(2);
            Integer id;
            String card;
            if (inCrypt) {
                Matcher c = VDB_CRYPT.matcher(rest);
                card = c.matches() ? c.group(1).strip() : rest;
                id = cryptId(registry, card, c.matches() ? c.group(2) : null);
            } else {
                card = rest;
                id = libraryId(registry, card);
            }
            if (id == null) {
                if (!unknown.contains(card)) {
                    unknown.add(card);
                }
                continue;
            }
            for (int i = 0; i < count; i++) {
                (inCrypt ? crypt : library).add(id);
            }
        }
        return new Read(new Deck(name, crypt, library), unknown);
    }

    private static List<Integer> concat(Deck d) {
        List<Integer> all = new ArrayList<>(d.crypt());
        all.addAll(d.library());
        return all;
    }

    private static Integer cryptId(CardRegistry registry, String name, String group) {
        boolean advanced = name.endsWith("(ADV)");
        String base = advanced ? name.substring(0, name.length() - "(ADV)".length()).strip() : name;
        List<Ir.CardProgram> found = registry.cards().stream()
                .filter(p -> p.traits().crypt() && same(p.name(), base) && p.traits().advanced() == advanced)
                .toList();
        if (found.size() > 1 && group != null) {
            found = found.stream().filter(p -> group.equalsIgnoreCase(p.traits().group())).toList();
        }
        return found.size() == 1 ? found.getFirst().id() : null;
    }

    private static Integer libraryId(CardRegistry registry, String name) {
        List<Ir.CardProgram> found = registry.cards().stream()
                .filter(p -> !p.traits().crypt() && same(p.name(), name))
                .toList();
        return found.size() == 1 ? found.getFirst().id() : null;
    }

    /** Names as VDB and the CSV write them, also with the article moved ("The Barrens" for "Barrens, The"). */
    private static boolean same(String script, String listed) {
        return norm(script).equals(norm(listed));
    }

    private static String norm(String s) {
        String n = s.strip().toLowerCase(Locale.ROOT);
        if (n.endsWith(", the")) {
            n = "the " + n.substring(0, n.length() - ", the".length());
        }
        return n;
    }
}
