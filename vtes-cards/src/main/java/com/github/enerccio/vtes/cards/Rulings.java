package com.github.enerccio.vtes.cards;

import org.yaml.snakeyaml.LoaderOptions;
import org.yaml.snakeyaml.Yaml;

import java.io.IOException;
import java.io.Reader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The read-only upstream rulings in {@code data/rulings} (vtes-biased/vtes-rulings). A card's rulings are its own plus
 * those of every group it belongs to. A ruling is a string, or a map {@code {text, overrides}} for group rulings with
 * per-card wording.
 */
public final class Rulings {

    private static final Pattern TAG = Pattern.compile("\\[([A-Z]{3} \\d{8}(?:-\\d+)*)]");

    /** One ruling text with the reference tags found in it. */
    public record Ruling(String text, List<String> references, String group) {
    }

    private final Map<Integer, List<Ruling>> byCard;
    private final Set<String> references;

    private Rulings(Map<Integer, List<Ruling>> byCard, Set<String> references) {
        this.byCard = byCard;
        this.references = references;
    }

    public static Rulings load(Path root) {
        Path dir = root.resolve("data").resolve("rulings");
        Map<String, Object> rulings = yaml(dir.resolve("rulings.yaml"));
        Map<String, Object> groups = yaml(dir.resolve("groups.yaml"));
        Map<String, Object> refs = yaml(dir.resolve("references.yaml"));

        Map<Integer, List<Ruling>> byCard = new HashMap<>();
        Map<String, List<Integer>> groupMembers = new HashMap<>();
        for (Map.Entry<String, Object> g : groups.entrySet()) {
            List<Integer> members = new ArrayList<>();
            if (g.getValue() instanceof Map<?, ?> m) {
                for (Object key : m.keySet()) {
                    members.add(cardId(String.valueOf(key)));
                }
            }
            groupMembers.put(g.getKey(), members);
        }
        for (Map.Entry<String, Object> e : rulings.entrySet()) {
            String key = e.getKey();
            if (!(e.getValue() instanceof List<?> list)) {
                continue;
            }
            for (Object item : list) {
                String text = item instanceof Map<?, ?> m ? String.valueOf(m.get("text")) : String.valueOf(item);
                if (key.startsWith("G")) {
                    Ruling r = new Ruling(text, tags(text), key);
                    for (int id : groupMembers.getOrDefault(key, List.of())) {
                        byCard.computeIfAbsent(id, k -> new ArrayList<>()).add(r);
                    }
                } else {
                    byCard.computeIfAbsent(cardId(key), k -> new ArrayList<>()).add(new Ruling(text, tags(text), null));
                }
            }
        }
        byCard.replaceAll((k, v) -> List.copyOf(v));
        return new Rulings(Collections.unmodifiableMap(byCard), Set.copyOf(refs.keySet()));
    }

    private static int cardId(String key) {
        return Integer.parseInt(key.substring(0, key.indexOf('|')));
    }

    private static List<String> tags(String text) {
        List<String> out = new ArrayList<>();
        Matcher m = TAG.matcher(text);
        while (m.find()) {
            out.add(m.group(1));
        }
        return out;
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> yaml(Path file) {
        LoaderOptions options = new LoaderOptions();
        options.setCodePointLimit(64 * 1024 * 1024);
        try (Reader in = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            Object o = new Yaml(options).load(in);
            return o instanceof Map<?, ?> m ? (Map<String, Object>) m : Map.of();
        } catch (IOException e) {
            throw new UncheckedIOException("reading " + file, e);
        }
    }

    /** The card's own rulings and its groups' rulings. */
    public List<Ruling> forCard(int id) {
        return byCard.getOrDefault(id, List.of());
    }

    /** Reference tags (e.g. {@code LSJ 19980302-2}) cited by the card's rulings. */
    public Set<String> referencesForCard(int id) {
        Set<String> out = new HashSet<>();
        for (Ruling r : forCard(id)) {
            out.addAll(r.references());
        }
        return out;
    }

    /** Whether {@code references.yaml} knows the tag. */
    public boolean referenceExists(String tag) {
        return references.contains(tag);
    }
}
