package com.github.enerccio.vtes.scripts;

import com.github.enerccio.vtes.cards.Card;
import com.github.enerccio.vtes.cards.CardDatabase;
import com.github.enerccio.vtes.dsl.csv.CsvImport;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Imports cards from the VEKN CSVs into scripts. The CSV is an import source only; after import the script is the
 * card's source of truth.
 *
 * <pre>
 * mvn -q -pl vtes-scripts exec:java -Dexec.args="data/decks/v5-tremere.txt 101654"
 * mvn -q -pl vtes-scripts exec:java -Dexec.args="--update data/decks/v5-tremere.txt"
 * </pre>
 * Arguments are card ids or deck files ({@code count<TAB>id<TAB>name} lines). A card without a script gets a skeleton:
 * its traits, its play requirement as {@code requires} when it translates, and an empty mode per text marker; it does
 * not compile until its rules are written. {@code --update} rewrites the traits block of existing scripts from the
 * CSV (after errata), leaving the rules alone.
 */
public final class ImportCards {

    private static final Pattern HEADER = Pattern.compile("^card \\d+ \"(?:[^\"\\\\]|\\\\.)*\" \\{\\n");
    private static final Pattern HAND_TRAIT = Pattern.compile("    (life|strength|bleed|plays_as_capacity):.*");
    private static final Pattern TRAITS = Pattern.compile("(?m)^  traits \\{\\n(?:.*\\n)*?  }\\n");
    private static final Pattern MARKERS = Pattern.compile("(?m)^((?:\\[[^\\]]+]\\s*)+)");

    private ImportCards() {
    }

    public static void main(String[] args) throws IOException {
        Path root = Path.of(System.getProperty("vtes.root", "."));
        Path scripts = root.resolve("vtes-scripts/src/main/resources/cards");
        CardDatabase cards = CardDatabase.load(root);
        boolean update = false;
        Set<Integer> ids = new LinkedHashSet<>();
        for (String a : args) {
            if (a.equals("--update")) {
                update = true;
            } else if (a.matches("\\d+")) {
                ids.add(Integer.parseInt(a));
            } else {
                ids.addAll(deck(root.resolve(a)));
            }
        }
        for (int id : ids) {
            Card card = cards.find(id).orElseThrow(() -> new IllegalArgumentException("no card " + id + " in the CSVs"));
            Path file = scripts.resolve(CsvImport.fileName(card));
            if (Files.exists(file)) {
                if (update) {
                    String before = Files.readString(file, StandardCharsets.UTF_8);
                    String after = withTraits(before, card);
                    if (!after.equals(before)) {
                        Files.writeString(file, after, StandardCharsets.UTF_8);
                        System.out.println("updated  " + scripts.relativize(file));
                    }
                }
            } else {
                Files.createDirectories(file.getParent());
                Files.writeString(file, skeleton(card), StandardCharsets.UTF_8);
                System.out.println("created  " + scripts.relativize(file));
            }
        }
    }

    /** Card ids from a deck file in the precon format ({@code count<TAB>id<TAB>name}). */
    static List<Integer> deck(Path file) throws IOException {
        List<Integer> out = new ArrayList<>();
        for (String line : Files.readAllLines(file, StandardCharsets.UTF_8)) {
            String[] parts = line.split("\t");
            if (parts.length == 3 && parts[1].matches("\\d+")) {
                out.add(Integer.parseInt(parts[1]));
            }
        }
        if (out.isEmpty()) {
            throw new IllegalArgumentException(file + ": no count<TAB>id<TAB>name lines (VDB name lists are not supported yet)");
        }
        return out;
    }

    /** Replaces the script's traits block, or inserts it after the card header. */
    static String withTraits(String script, Card card) {
        String block = CsvImport.traitsBlock(card, "  ");
        Matcher t = TRAITS.matcher(script);
        if (t.find()) {
            // the CSV has no life, strength or bleed for allies and retainers: keep those written by hand
            StringBuilder kept = new StringBuilder();
            for (String line : t.group().split("\n")) {
                Matcher k = HAND_TRAIT.matcher(line);
                if (k.matches() && !block.contains("\n    " + k.group(1) + ":")) {
                    kept.append(line).append('\n');
                }
            }
            int close = block.lastIndexOf("  }\n");
            return script.substring(0, t.start()) + block.substring(0, close) + kept + block.substring(close)
                    + script.substring(t.end());
        }
        Matcher h = HEADER.matcher(script);
        int at = script.indexOf("\ncard ");
        int start = script.startsWith("card ") ? 0 : at + 1;
        if (!h.region(start, script.length()).lookingAt()) {
            throw new IllegalStateException(card.id() + ": no 'card ... {' header line to put the traits under");
        }
        return script.substring(0, h.end()) + block + script.substring(h.end());
    }

    static String skeleton(Card card) {
        StringBuilder b = new StringBuilder("card ").append(card.id()).append(' ').append(CsvImport.quote(card.name()))
                .append(" {\n");
        b.append(CsvImport.traitsBlock(card, "  "));
        if (card instanceof Card.Library l) {
            CsvImport.Requirement r = CsvImport.requirement(l);
            if (r.requires() != null) {
                b.append("  requires ").append(r.requires()).append('\n');
            }
        }
        Matcher m = MARKERS.matcher(card.text());
        while (m.find()) {
            if (m.group(1).trim().equals("[MERGED]")) {
                continue; // an advanced vampire's merged text: members guarded by self.merged, not a mode
            }
            b.append("  mode ").append(m.group(1).trim().replaceAll("]\\s+\\[", "] [")).append(" {\n  }\n");
        }
        return b.append("}\n").toString();
    }
}
