package com.github.enerccio.vtes.cards;

import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVRecord;

import java.io.IOException;
import java.io.Reader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * The VEKN card CSVs, loaded once into an immutable registry. Card data is static and never goes into the database
 * (docs/design.md, Technology and modules).
 */
public final class CardDatabase {

    private static final CSVFormat FORMAT = CSVFormat.DEFAULT.builder().setHeader().setSkipHeaderRecord(true).get();

    private final Map<Integer, Card> byId;

    private CardDatabase(Map<Integer, Card> byId) {
        this.byId = Collections.unmodifiableMap(byId);
    }

    /** Loads {@code vteslib.csv}, {@code vtescrypt.csv} and {@code vteslibmeta.csv} from the repository root. */
    public static CardDatabase load(Path root) {
        Map<String, String> requirements = new HashMap<>();
        for (CSVRecord r : read(root.resolve("vteslibmeta.csv"))) {
            requirements.put(r.get("Id"), r.get("Requirement"));
        }
        Map<Integer, Card> cards = new LinkedHashMap<>();
        for (CSVRecord r : read(root.resolve("vteslib.csv"))) {
            int id = Integer.parseInt(r.get("Id"));
            cards.put(id, new Card.Library(id, r.get("Name"), types(r.get("Type")), r.get("Clan"),
                    libraryDisciplines(r.get("Discipline")), r.get("Pool Cost"), r.get("Blood Cost"), r.get("Conviction Cost"),
                    r.get("Burn Option").startsWith("Y"), r.get("Card Text"),
                    requirements.getOrDefault(r.get("Id"), ""), r.get("Path"), sets(r.get("Set"))));
        }
        for (CSVRecord r : read(root.resolve("vtescrypt.csv"))) {
            int id = Integer.parseInt(r.get("Id"));
            CardType type = CardType.find(r.get("Type")).orElseThrow(() -> new IllegalStateException("crypt type " + r.get("Type")));
            cards.put(id, new Card.Crypt(id, r.get("Name"), type, r.get("Clan"), parseInt(r.get("Capacity")), r.get("Group"),
                    cryptDisciplines(r.get("Disciplines")), r.get("Title"), !r.get("Adv").isBlank(), r.get("Card Text"),
                    r.get("Path"), sets(r.get("Set"))));
        }
        return new CardDatabase(cards);
    }

    private static List<CSVRecord> read(Path file) {
        try (Reader in = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            return FORMAT.parse(in).getRecords();
        } catch (IOException e) {
            throw new UncheckedIOException("reading " + file, e);
        }
    }

    private static List<String> sets(String column) {
        return java.util.Arrays.stream(column.split(",")).map(String::trim).filter(p -> !p.isEmpty()).toList();
    }

    private static int parseInt(String s) {
        try {
            return Integer.parseInt(s.trim());
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    private static List<CardType> types(String csv) {
        List<CardType> out = new ArrayList<>();
        for (String part : csv.split("/")) {
            out.add(CardType.find(part).orElseThrow(() -> new IllegalStateException("library type " + csv)));
        }
        return List.copyOf(out);
    }

    /** "Celerity & Presence" needs both, "Auspex/Dominate" either: a list of alternatives, each a list needed together. */
    private static List<List<Discipline>> libraryDisciplines(String csv) {
        if (csv.isBlank()) {
            return List.of();
        }
        List<List<Discipline>> out = new ArrayList<>();
        for (String alt : csv.split("/")) {
            List<Discipline> all = new ArrayList<>();
            for (String d : alt.split("&")) {
                all.add(Discipline.find(d).orElseThrow(() -> new IllegalStateException("discipline " + d)));
            }
            out.add(List.copyOf(all));
        }
        return List.copyOf(out);
    }

    private static Map<Discipline, Boolean> cryptDisciplines(String csv) {
        Map<Discipline, Boolean> out = new EnumMap<>(Discipline.class);
        for (String d : csv.trim().split("\\s+")) {
            DisciplineLevel.parse(d).ifPresent(l -> out.put(l.discipline(), l.superior()));
        }
        return Collections.unmodifiableMap(out);
    }

    public Optional<Card> find(int id) {
        return Optional.ofNullable(byId.get(id));
    }

    public Collection<Card> all() {
        return byId.values();
    }
}
