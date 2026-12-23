package com.github.enerccio.vtes.engine;

import com.github.enerccio.vtes.dsl.ir.Ir;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Cards by the names people and other programs write: with the article in front or behind ("The Barrens", "Barrens,
 * The"), without accents, punctuation or capitals ("Etienne Fauberge"), and for crypt cards with what tells namesakes
 * apart, "(ADV)" and the group ("Theo Bell (G6)"). Names a card had or is also known by ({@code also.txt}) count too, where
 * no card has them as its own. A name that fits no card has near ones to choose from.
 */
public final class CardNames {

    private static final Pattern ADVANCED = Pattern.compile("(?i)\\s*(?:\\(adv(?:anced)?\\.?\\)|\\badv\\.?)$");
    private static final Pattern GROUP = Pattern.compile("(?i)\\s*\\((?:g|group\\s*)(\\d+|any)\\)$");

    private final Map<String, List<Ir.CardProgram>> crypt = new HashMap<>();
    private final Map<String, List<Ir.CardProgram>> library = new HashMap<>();

    public CardNames(CardRegistry registry) {
        for (Ir.CardProgram p : registry.cards()) {
            (p.traits().crypt() ? crypt : library).computeIfAbsent(key(p.name()), k -> new ArrayList<>()).add(p);
        }
        Map<String, List<Ir.CardProgram>> alsoCrypt = new HashMap<>();
        Map<String, List<Ir.CardProgram>> alsoLibrary = new HashMap<>();
        for (String line : also()) {
            String[] f = line.split("\t", 2);
            registry.find(Integer.parseInt(f[0])).ifPresent(p -> {
                List<Ir.CardProgram> named = (p.traits().crypt() ? alsoCrypt : alsoLibrary).computeIfAbsent(key(f[1]), k -> new ArrayList<>());
                if (!named.contains(p)) {
                    named.add(p);
                }
            });
        }
        alsoCrypt.forEach(crypt::putIfAbsent);
        alsoLibrary.forEach(library::putIfAbsent);
    }

    /** Lines of a card id, a tab and another name of the card. */
    static List<String> also() {
        try (InputStream in = CardNames.class.getResourceAsStream("/also.txt")) {
            if (in == null) {
                throw new IllegalStateException("also.txt is missing");
            }
            return new String(in.readAllBytes(), StandardCharsets.UTF_8).lines().filter(l -> l.matches("\\d+\t.+")).toList();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** The cards of that name: more than one when namesakes can't be told apart by it. {@code group} may be null. */
    public List<Ir.CardProgram> find(String name, String group, boolean inCrypt) {
        String n = name.strip();
        if (!inCrypt) {
            return exact(library.getOrDefault(key(n), List.of()), n);
        }
        String g = group;
        Matcher m = GROUP.matcher(n);
        if (m.find()) {
            g = m.group(1);
            n = n.substring(0, m.start());
        }
        Matcher a = ADVANCED.matcher(n);
        boolean advanced = a.find();
        if (advanced) {
            n = n.substring(0, a.start());
            m = GROUP.matcher(n); // "Name (G2) (ADV)" is written either way round
            if (m.find()) {
                g = m.group(1);
                n = n.substring(0, m.start());
            }
        }
        List<Ir.CardProgram> found = exact(crypt.getOrDefault(key(n), List.of()).stream()
                .filter(p -> p.traits().advanced() == advanced).toList(), n);
        if (found.size() > 1 && g != null) {
            String wanted = g;
            found = found.stream().filter(p -> wanted.equalsIgnoreCase(p.traits().group())).toList();
        }
        return found;
    }

    /** The official cards by name, those without a script too. */
    private static final class Officials {
        static final Map<String, List<CardSets.Official>> BY_NAME = new HashMap<>();

        static {
            for (CardSets.Official o : CardSets.cards()) {
                BY_NAME.computeIfAbsent(key(ADVANCED.matcher(o.name()).replaceFirst("")), k -> new ArrayList<>()).add(o);
            }
        }
    }

    /** The one official card of that name, whether it has a script or not; null when there is none, or when namesakes can't be told apart by it. */
    public static CardSets.Official official(String name) {
        String n = name.strip();
        String group = null;
        boolean advanced = false;
        for (int i = 0; i < 2; i++) { // "Name (G2) (ADV)" is written either way round
            Matcher m = GROUP.matcher(n);
            if (m.find()) {
                group = m.group(1);
                n = n.substring(0, m.start());
            }
            m = ADVANCED.matcher(n);
            if (m.find()) {
                advanced = true;
                n = n.substring(0, m.start());
            }
        }
        List<CardSets.Official> found = new ArrayList<>();
        for (CardSets.Official o : Officials.BY_NAME.getOrDefault(key(n), List.of())) {
            if (ADVANCED.matcher(o.name()).find() == advanced && (group == null || group.equalsIgnoreCase(o.group()))) {
                found.add(o);
            }
        }
        return found.size() == 1 ? found.getFirst() : null;
    }

    /** Of the cards whose names differ in accents or punctuation only, those written exactly so, if any. */
    private static List<Ir.CardProgram> exact(List<Ir.CardProgram> found, String name) {
        List<Ir.CardProgram> same = found.stream().filter(p -> p.name().equalsIgnoreCase(name)).toList();
        return same.isEmpty() ? found : same;
    }

    /** The cards with the most similar names, the most similar first; empty when none is similar. */
    public List<Ir.CardProgram> near(String name, boolean inCrypt, int limit) {
        String n = GROUP.matcher(ADVANCED.matcher(name.strip()).replaceFirst("")).replaceFirst("");
        Set<String> wanted = pairs(key(n));
        record Hit(Ir.CardProgram card, double score) {
        }
        List<Hit> hits = new ArrayList<>();
        (inCrypt ? crypt : library).forEach((k, cards) -> {
            double score = similarity(wanted, pairs(k));
            if (score >= 0.4) {
                cards.forEach(c -> hits.add(new Hit(c, score)));
            }
        });
        return hits.stream().sorted(Comparator.comparingDouble(Hit::score).reversed().thenComparing(h -> h.card().name())
                .thenComparing(h -> h.card().id())).limit(limit).map(Hit::card).toList();
    }

    private static double similarity(Set<String> a, Set<String> b) {
        long both = a.stream().filter(b::contains).count();
        return a.isEmpty() || b.isEmpty() ? 0 : 2.0 * both / (a.size() + b.size());
    }

    private static Set<String> pairs(String s) {
        String t = " " + s + " ";
        Set<String> out = new HashSet<>();
        for (int i = 0; i + 2 <= t.length(); i++) {
            out.add(t.substring(i, i + 2));
        }
        return out;
    }

    /** What two spellings of one name have in common. */
    static String key(String name) {
        String n = Normalizer.normalize(name.toLowerCase(Locale.ROOT), Normalizer.Form.NFD).replaceAll("\\p{M}+", "")
                .replace("ł", "l").replace("ø", "o").replace("đ", "d").replace("æ", "ae").replace("œ", "oe").replace("ß", "ss").replace("ı", "i");
        n = n.strip().replaceFirst("^(.*), the$", "the $1").replaceFirst("^the\\s+", "");
        return n.replaceAll("[^\\p{L}\\p{N}]", "");
    }
}
