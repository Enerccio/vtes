package com.github.enerccio.vtes.engine.draft;

import com.github.enerccio.vtes.engine.CardSets;
import com.github.enerccio.vtes.engine.Rarity;
import com.github.enerccio.vtes.engine.draft.ProductPlan.Pool;
import com.github.enerccio.vtes.engine.draft.ProductPlan.Slot;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Collectors;

/**
 * The boosters of an official set ({@code boosters.txt}).
 *
 * @param inside  what is in one, for people ("7 common, 3 uncommon, 1 rare")
 * @param sources where that is from, empty when it is a guess
 * @param note    what else to know, or empty
 */
public record OfficialBoosters(CardSets.CardSet set, ProductPlan plan, String inside, List<String> sources, String note) {

    private static final Map<String, String> SOURCES = Map.of("W", "Wikipedia", "V", "VEKN card lists");
    private static final List<OfficialBoosters> ALL = read();

    /** Whether the set was never sold in boosters. */
    public boolean guess() {
        return sources.isEmpty();
    }

    /** Those of every set, the oldest first. */
    public static List<OfficialBoosters> all() {
        return ALL;
    }

    /** Those of a set by its code, null when it has none. */
    public static OfficialBoosters of(String set) {
        return ALL.stream().filter(b -> b.set().code().equals(set)).findFirst().orElse(null);
    }

    private static List<OfficialBoosters> read() {
        Map<String, CardSets.CardSet> sets = CardSets.all().stream().collect(Collectors.toMap(CardSets.CardSet::code, s -> s));
        try (InputStream in = OfficialBoosters.class.getResourceAsStream("/boosters.txt")) {
            if (in == null) {
                throw new IllegalStateException("boosters.txt is missing");
            }
            return new String(in.readAllBytes(), StandardCharsets.UTF_8).lines().filter(l -> !l.startsWith("#")).map(l -> {
                String[] f = l.split("\t", -1);
                List<Slot> slots = Arrays.stream(f[1].split(", ")).map(s -> slot(f[0], s)).toList();
                return new OfficialBoosters(sets.get(f[0]), ProductPlan.boosters(slots), inside(f[1]),
                        f[2].isEmpty() ? List.of() : Arrays.stream(f[2].split(", ")).map(SOURCES::get).toList(), f[3]);
            }).toList();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static Slot slot(String set, String text) {
        String[] chance = text.split(": ");
        if (chance.length == 1) {
            return new Slot(count(text), pool(set, text.substring(text.indexOf(' ') + 1)));
        }
        String[] in = chance[0].split(" in ");
        String[] what = chance[1].split(" else ");
        return new Slot(count(what[0]), pool(set, what[0].substring(what[0].indexOf(' ') + 1)), Integer.parseInt(in[0]), Integer.parseInt(in[1]), pool(set, what[1]));
    }

    private static int count(String text) {
        return Integer.parseInt(text.substring(0, text.indexOf(' ')));
    }

    private static Pool pool(String set, String text) {
        String[] f = text.split(" ");
        Pool p = Pool.set(set, Arrays.stream(f[0].split("\\+")).map(r -> Rarity.of(r.charAt(0)).orElseThrow()).toArray(Rarity[]::new));
        if (f.length == 1) {
            return p;
        }
        return switch (f[1]) {
            case "crypt" -> p.only(true);
            case "library" -> p.only(false);
            default -> {
                boolean with = f[1].startsWith("+");
                Map<Integer, Integer> cards = new TreeMap<>();
                CardSets.cards().stream().filter(c -> CardSets.sheets(c.id(), set).stream().anyMatch(s -> p.rarities().contains(s.rarity())))
                        .filter(c -> CardSets.of(c.id()).contains(f[1].substring(1)) == with).forEach(c -> cards.put(c.id(), 1));
                yield Pool.list(cards);
            }
        };
    }

    private static String inside(String text) {
        List<String> out = new ArrayList<>();
        for (String s : text.replaceAll("\\d+ in \\d+: | else .*| [+-]\\w+", "").split(", ")) {
            String[] f = s.split(" ");
            String word = Arrays.stream(f[1].split("\\+")).map(r -> Rarity.of(r.charAt(0)).orElseThrow().word()).collect(Collectors.joining(" or "));
            out.add(f[0] + " " + word + (f.length > 2 ? " " + f[2] : ""));
        }
        return String.join(", ", out);
    }
}
