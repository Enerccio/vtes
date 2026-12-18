package com.github.enerccio.vtes.engine;

import com.github.enerccio.vtes.cards.Card;
import com.github.enerccio.vtes.cards.CardDatabase;
import com.github.enerccio.vtes.cards.CardType;
import com.github.enerccio.vtes.cards.DisciplineLevel;
import com.github.enerccio.vtes.dsl.ir.Ir;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.SplittableRandom;

/**
 * Random decks from a pool of cards (a set's scripted cards): legal by the deck construction rules (Rulebook p. 3: at
 * least 12 crypt cards, 60 to 90 library cards, a crypt from one group or two consecutive groups), in one of two modes.
 * <ul>
 *   <li>{@link Mode#RANDOM}: like the randomized Jyhad starters, cards drawn by their rarity in the set with no regard
 *   for each other. A fuzzer for the engine: anything may meet anything.</li>
 *   <li>{@link Mode#COHERENT}: one or two clans in the crypt, and library cards its vampires can play (their clans, the
 *   Disciplines the crypt has, no Discipline at all), so the deck plays as a deck.</li>
 * </ul>
 * The same pool, mode and seed give the same deck.
 */
public final class DeckGenerator {

    public enum Mode { RANDOM, COHERENT }

    /** The cards to build from, each with a weight (its rarity in the set). */
    public record Pool(Map<Integer, Double> crypt, Map<Integer, Double> library) {
        public Pool {
            // in the order given: Map.copyOf's iteration order changes from one JVM to the next, and the draws walk it
            crypt = java.util.Collections.unmodifiableMap(new LinkedHashMap<>(crypt));
            library = java.util.Collections.unmodifiableMap(new LinkedHashMap<>(library));
        }
    }

    private final CardRegistry registry;

    public DeckGenerator(CardRegistry registry) {
        this.registry = registry;
    }

    /**
     * The scripted cards of a set (its abbreviation in vtessets.csv: "Jyhad"), weighted by rarity: common 4, uncommon 2,
     * rare and vampire 1, times the number after the letter ("U2" is printed twice as often as "U").
     */
    public Pool pool(CardDatabase db, String set) {
        Map<Integer, Double> crypt = new LinkedHashMap<>();
        Map<Integer, Double> library = new LinkedHashMap<>();
        for (Card c : db.all()) {
            if (!c.inSet(set) || registry.find(c.id()).isEmpty()) {
                continue;
            }
            double w = 0;
            for (String r : c.rarities(set)) {
                w += weight(r);
            }
            (c instanceof Card.Crypt ? crypt : library).put(c.id(), Math.max(w, 1));
        }
        return new Pool(crypt, library);
    }

    static double weight(String rarity) {
        if (rarity.isEmpty()) {
            return 1;
        }
        double base = switch (rarity.charAt(0)) {
            case 'C' -> 4;
            case 'U' -> 2;
            default -> 1; // R, V, precon slots
        };
        String n = rarity.substring(1).replaceAll("[^0-9]", "");
        return n.isEmpty() ? base : base * Integer.parseInt(n);
    }

    public Deck generate(Pool pool, Mode mode, long seed) {
        SplittableRandom rng = new SplittableRandom(seed);
        String name = "random-" + mode.name().toLowerCase(java.util.Locale.ROOT) + "-" + seed;
        return switch (mode) {
            case RANDOM -> random(pool, rng, name);
            case COHERENT -> coherent(pool, rng, name);
        };
    }

    private Deck random(Pool pool, SplittableRandom rng, String name) {
        Map<Integer, Double> crypt = groupWindow(pool.crypt(), rng);
        List<Integer> c = draw(crypt, 12, rng);
        List<Integer> l = draw(pool.library(), 60 + rng.nextInt(31), rng);
        return new Deck(name, c, l);
    }

    private Deck coherent(Pool pool, SplittableRandom rng, String name) {
        Map<Integer, Double> window = groupWindow(pool.crypt(), rng);
        // the clans by how many vampires the window has of each; one, or two half the time
        Map<String, Double> clans = new LinkedHashMap<>();
        for (int id : window.keySet()) {
            for (String clan : program(id).traits().clans()) {
                clans.merge(clan, 1.0, Double::sum);
            }
        }
        Set<String> chosen = new HashSet<>();
        chosen.add(pick(clans, rng));
        if (clans.size() > 1 && rng.nextBoolean()) {
            Map<String, Double> rest = new LinkedHashMap<>(clans);
            rest.keySet().removeAll(chosen);
            chosen.add(pick(rest, rng));
        }
        Map<Integer, Double> crypt = new LinkedHashMap<>();
        window.forEach((id, w) -> {
            if (program(id).traits().clans().stream().anyMatch(chosen::contains)) {
                crypt.put(id, w);
            }
        });
        // no more than 4 copies of a vampire, so a small clan gets several vampires, not one 12 times
        List<Integer> c = drawCapped(crypt, 12, 4, rng);
        // what the crypt can play: its clans, sects and Disciplines (at the level any of them has)
        Set<String> sects = new HashSet<>();
        Map<String, Boolean> disciplines = new HashMap<>();
        for (int id : c) {
            Ir.Traits t = program(id).traits();
            if (t.sect() != null) {
                sects.add(t.sect());
            }
            for (List<DisciplineLevel> d : t.disciplines()) {
                for (DisciplineLevel level : d) {
                    disciplines.merge(level.discipline().name(), level.superior(), Boolean::logicalOr);
                }
            }
        }
        Map<Integer, Double> masters = new LinkedHashMap<>();
        Map<Integer, Double> minion = new LinkedHashMap<>();
        pool.library().forEach((id, w) -> {
            Ir.Traits t = program(id).traits();
            if (!playable(t, chosen, sects, disciplines)) {
                return;
            }
            (t.types().contains(CardType.MASTER) ? masters : minion).put(id, w);
        });
        int size = 70 + rng.nextInt(11);
        int nMasters = masters.isEmpty() ? 0 : Math.min(size / 5, 4 * masters.size());
        List<Integer> l = new ArrayList<>(drawCapped(masters, nMasters, 4, rng));
        Map<Integer, Double> rest = minion.isEmpty() ? pool.library() : minion;
        int cap = Math.max(4, (size - l.size() + rest.size() - 1) / Math.max(1, rest.size()));
        l.addAll(drawCapped(rest, size - l.size(), cap, rng));
        return new Deck(name, c, l);
    }

    /** A library card the crypt can play: its clan requirement met, its sect, and the Disciplines of at least one mode. */
    static boolean playable(Ir.Traits t, Set<String> clans, Set<String> sects, Map<String, Boolean> disciplines) {
        if (!t.clans().isEmpty() && t.clans().stream().noneMatch(clans::contains)) {
            return false;
        }
        String req = t.requirement() == null ? "" : t.requirement().toLowerCase(java.util.Locale.ROOT);
        for (String sect : List.of("camarilla", "sabbat", "anarch", "independent", "laibon")) {
            if (req.contains(sect) && sects.stream().noneMatch(s -> s.equalsIgnoreCase(sect))) {
                return false;
            }
        }
        if (t.disciplines().isEmpty()) {
            return true;
        }
        for (List<DisciplineLevel> mode : t.disciplines()) {
            if (mode.stream().allMatch(d -> disciplines.containsKey(d.discipline().name()))) {
                return true; // the basic level is enough for some mode of it; superior is a bonus
            }
        }
        return false;
    }

    /** The crypt cards of one group or two consecutive groups (Rulebook p. 3), chosen by the weight they hold. */
    private Map<Integer, Double> groupWindow(Map<Integer, Double> crypt, SplittableRandom rng) {
        Map<Integer, List<Integer>> byGroup = new LinkedHashMap<>();
        for (int id : crypt.keySet()) {
            byGroup.computeIfAbsent(group(id), k -> new ArrayList<>()).add(id);
        }
        Map<Integer, Double> windows = new LinkedHashMap<>();
        for (int g : byGroup.keySet()) {
            double w = 0;
            for (int x = g; x <= g + 1; x++) {
                for (int id : byGroup.getOrDefault(x, List.of())) {
                    w += crypt.get(id);
                }
            }
            windows.put(g, w);
        }
        int first = windows.size() == 1 ? windows.keySet().iterator().next() : pickInt(windows, rng);
        Map<Integer, Double> out = new LinkedHashMap<>();
        crypt.forEach((id, w) -> {
            int g = group(id);
            if (g == first || g == first + 1 || g < 0) {
                out.put(id, w);
            }
        });
        return out;
    }

    /** The group as a number; "ANY" (and none) as -1, which goes with every window. */
    private int group(int id) {
        String g = program(id).traits().group();
        try {
            return g == null ? -1 : Integer.parseInt(g.trim());
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    private Ir.CardProgram program(int id) {
        return registry.find(id).orElseThrow();
    }

    private static List<Integer> draw(Map<Integer, Double> weights, int n, SplittableRandom rng) {
        return drawCapped(weights, n, Integer.MAX_VALUE, rng);
    }

    /** n cards by weight, with no more than cap copies of each (more if there aren't enough cards for n). */
    private static List<Integer> drawCapped(Map<Integer, Double> weights, int n, int cap, SplittableRandom rng) {
        List<Integer> out = new ArrayList<>();
        if (weights.isEmpty()) {
            return out;
        }
        Map<Integer, Double> left = new LinkedHashMap<>(weights);
        Map<Integer, Integer> copies = new HashMap<>();
        while (out.size() < n) {
            if (left.isEmpty()) {
                left.putAll(weights); // fewer cards than n / cap: the cap gives way
                copies.clear();
            }
            int id = pickInt(left, rng);
            out.add(id);
            if (copies.merge(id, 1, Integer::sum) >= cap) {
                left.remove(id);
            }
        }
        return out;
    }

    private static int pickInt(Map<Integer, Double> weights, SplittableRandom rng) {
        double total = weights.values().stream().mapToDouble(Double::doubleValue).sum();
        double r = rng.nextDouble() * total;
        int last = -1;
        for (Map.Entry<Integer, Double> e : weights.entrySet()) {
            last = e.getKey();
            r -= e.getValue();
            if (r < 0) {
                return last;
            }
        }
        return last;
    }

    private static String pick(Map<String, Double> weights, SplittableRandom rng) {
        double total = weights.values().stream().mapToDouble(Double::doubleValue).sum();
        double r = rng.nextDouble() * total;
        String last = null;
        for (Map.Entry<String, Double> e : weights.entrySet()) {
            last = e.getKey();
            r -= e.getValue();
            if (r < 0) {
                return last;
            }
        }
        return last;
    }
}
