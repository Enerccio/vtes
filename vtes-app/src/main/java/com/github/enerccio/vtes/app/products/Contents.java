package com.github.enerccio.vtes.app.products;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.github.enerccio.vtes.app.decks.Cards;
import com.github.enerccio.vtes.app.decks.Known;
import com.github.enerccio.vtes.cards.CardType;
import com.github.enerccio.vtes.engine.CardNames;
import com.github.enerccio.vtes.engine.CardRegistry;
import com.github.enerccio.vtes.engine.CardSets;
import com.github.enerccio.vtes.engine.Rarity;
import com.github.enerccio.vtes.engine.draft.ProductPlan;
import com.github.enerccio.vtes.engine.draft.ProductPlan.From;
import com.github.enerccio.vtes.engine.draft.ProductPlan.Kind;
import com.github.enerccio.vtes.engine.draft.ProductPlan.Pool;
import com.github.enerccio.vtes.engine.draft.ProductPlan.Slot;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.Collectors;

/**
 * What is in a product: its plan, and the lines of pasted lists that name no card there is, as written ("2x Name"). As JSON it is what the
 * database keeps, and with a name a file that goes to another copy of the app.
 */
public record Contents(ProductPlan plan, List<String> missing) {

    private static final ObjectMapper JSON = new ObjectMapper();
    private static final int SLOTS = 40;
    private static final int LINES = 2_000;

    /** @param vtesProduct 1, which also says what the file is; @param names the names of the custom cards, whose numbers another server gave to others */
    @JsonInclude(JsonInclude.Include.NON_EMPTY)
    @JsonIgnoreProperties(ignoreUnknown = true)
    private record Written(Integer vtesProduct, String name, String description, Kind kind, Integer size, Integer crypt, Map<Integer, Integer> cards,
                           Map<Integer, String> rarities, List<WrittenSlot> slots, List<String> missing, Map<Integer, String> names) {
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    @JsonIgnoreProperties(ignoreUnknown = true)
    private record WrittenSlot(int count, WrittenPool pool, Integer times, Integer in, WrittenPool otherwise) {
    }

    @JsonInclude(JsonInclude.Include.NON_EMPTY)
    @JsonIgnoreProperties(ignoreUnknown = true)
    private record WrittenPool(From from, String set, String rarities, Boolean crypt, CardType type, Map<Integer, Integer> cards) {
    }

    /** A product as a file has it. */
    public record File(String name, String description, Contents contents) {
    }

    public Contents {
        missing = List.copyOf(missing);
    }

    public static Contents of(ProductPlan plan) {
        return new Contents(plan, List.of());
    }

    public Contents with(ProductPlan plan) {
        return new Contents(plan, missing);
    }

    public Contents withMissing(List<String> missing) {
        return new Contents(plan, missing);
    }

    /** With these cards beside its own, or in place of them. */
    public Contents plus(Cards more, boolean replace) {
        Map<Integer, Integer> cards = new TreeMap<>(replace ? Map.of() : plan.cards());
        more.all().forEach((card, n) -> cards.merge(card, n, (a, b) -> Math.min(ProductPlan.MOST, a + b)));
        List<String> lines = new ArrayList<>(replace ? List.of() : missing);
        lines.addAll(more.missing());
        return new Contents(plan.withCards(cards), lines);
    }

    /** Its own cards as those of a deck, to write them down. */
    public Cards cards(CardRegistry registry) {
        Map<Integer, Integer> crypt = new TreeMap<>();
        Map<Integer, Integer> library = new TreeMap<>();
        plan.cards().forEach((card, n) -> (registry.find(card).map(p -> p.traits().crypt()).orElseGet(() -> CardSets.card(card) != null && CardSets.card(card).crypt())
                ? crypt : library).put(card, n));
        return new Cards(crypt, library, missing);
    }

    /** Every card it names, in lists and in changed rarities. */
    public Set<Integer> named() {
        Set<Integer> out = new java.util.TreeSet<>(plan.cards().keySet());
        out.addAll(plan.rarities().keySet());
        plan.pools().forEach(p -> out.addAll(p.cards().keySet()));
        return out;
    }

    /** Itself, when nothing in it is out of bounds. */
    Contents checked() {
        if (plan.size() < 1 || plan.size() > ProductPlan.MOST || plan.cryptEach() < 0 || plan.cryptEach() > plan.size()) {
            throw new IllegalArgumentException("A booster has 1 to " + ProductPlan.MOST + " cards, and not more of the crypt than that.");
        }
        if (plan.slots().size() > SLOTS || plan.slots().stream().anyMatch(s -> s.count() < 1 || s.count() > ProductPlan.MOST || s.times() < 1 || s.in() < 1 || s.in() > 10_000)) {
            throw new IllegalArgumentException("A booster has at most " + SLOTS + " slots, each of 1 to " + ProductPlan.MOST + " cards.");
        }
        List<Map<Integer, Integer>> lists = new ArrayList<>(plan.pools().stream().map(Pool::cards).toList());
        lists.add(plan.cards());
        if (lists.stream().flatMap(l -> l.values().stream()).anyMatch(n -> n < 1 || n > ProductPlan.MOST)) {
            throw new IllegalArgumentException("A card has 1 to " + ProductPlan.MOST + " copies.");
        }
        if (missing.size() > LINES) {
            throw new IllegalArgumentException("Too many lines name no card: at most " + LINES + " are kept.");
        }
        return this;
    }

    // ---- written down -------------------------------------------------------------------------------------------

    String json() {
        return write(null, null, null, Map.of());
    }

    /** As a file for another copy of the app. */
    public String file(String name, String description, Known known) {
        Map<Integer, String> names = named().stream().filter(CardRegistry::custom).collect(Collectors.toMap(c -> c, known::name, (a, b) -> a, TreeMap::new));
        return write(1, name, description, names);
    }

    private String write(Integer version, String name, String description, Map<Integer, String> names) {
        Map<Integer, String> rarities = new TreeMap<>();
        plan.rarities().forEach((card, r) -> rarities.put(card, r.map(x -> String.valueOf(x.code())).orElse("N")));
        boolean cube = plan.kind() == Kind.CUBE;
        Written w = new Written(version, name, description, plan.kind(), cube ? plan.size() : null, cube && plan.cryptEach() > 0 ? plan.cryptEach() : null, plan.cards(), rarities,
                plan.slots().stream().map(s -> new WrittenSlot(s.count(), written(s.pool()), s.always() ? null : s.times(), s.always() ? null : s.in(),
                        s.always() ? null : written(s.otherwise()))).toList(), missing, names);
        try {
            return (version == null ? JSON.writer() : JSON.writerWithDefaultPrettyPrinter()).writeValueAsString(w);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException(e);
        }
    }

    private static WrittenPool written(Pool p) {
        return p == null ? null : new WrittenPool(p.from(), p.set(), p.rarities().stream().map(r -> String.valueOf(r.code())).collect(Collectors.joining()), p.crypt(), p.type(), p.cards());
    }

    static Contents of(String json) {
        try {
            return read(JSON.readValue(json, Written.class));
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("A product can't be read", e);
        }
    }

    /**
     * Reads a file that {@link #file} wrote. A card that isn't there, or a custom card whose number is another card's here, becomes a line of the
     * {@link #missing}.
     *
     * @throws IllegalArgumentException when it is none, with what to tell the user
     */
    public static File file(byte[] file, CardRegistry registry) {
        Written w;
        try {
            w = JSON.readValue(file, Written.class);
        } catch (java.io.IOException e) {
            throw new IllegalArgumentException("This is not a file of a cube or of boosters.");
        }
        if (w == null || !Objects.equals(w.vtesProduct(), 1) || w.kind() == null) {
            throw new IllegalArgumentException(w != null && w.vtesProduct() != null && w.vtesProduct() > 1 ? "The file is of a later version of the app."
                    : "This is not a file of a cube or of boosters.");
        }
        Contents read;
        try {
            read = read(w).checked();
        } catch (NullPointerException | IllegalArgumentException e) {
            throw new IllegalArgumentException("The file can't be read: " + (e.getMessage() == null || e instanceof NullPointerException ? "something is missing in it." : e.getMessage()));
        }
        Map<Integer, String> names = w.names() == null ? Map.of() : w.names();
        Set<Integer> gone = read.named().stream().filter(c -> CardRegistry.custom(c)
                ? registry.find(c).filter(p -> CardNames.key(Known.official(registry).name(c)).equals(CardNames.key(names.getOrDefault(c, "")))).isEmpty()
                : CardSets.card(c) == null).collect(Collectors.toSet());
        List<String> missing = new ArrayList<>(read.missing());
        List<Map<Integer, Integer>> lists = new ArrayList<>(read.plan().pools().stream().map(Pool::cards).toList());
        lists.addFirst(read.plan().cards());
        lists.forEach(l -> l.forEach((card, n) -> {
            if (gone.contains(card)) {
                missing.add(n + "x " + (names.containsKey(card) ? names.get(card) + CardNames.number(card) : "card " + card));
            }
        }));
        ProductPlan p = read.plan();
        Map<Integer, Optional<Rarity>> rarities = new TreeMap<>(p.rarities());
        rarities.keySet().removeAll(gone);
        ProductPlan plan = new ProductPlan(p.kind(), without(p.cards(), gone), rarities, p.size(), p.cryptEach(), p.slots().stream()
                .map(s -> new Slot(s.count(), without(s.pool(), gone), s.times(), s.in(), without(s.otherwise(), gone))).toList());
        return new File(w.name() == null || w.name().isBlank() ? "Imported" : w.name(), w.description(), new Contents(plan, missing.stream().distinct().toList()));
    }

    private static Map<Integer, Integer> without(Map<Integer, Integer> cards, Set<Integer> gone) {
        Map<Integer, Integer> out = new TreeMap<>(cards);
        out.keySet().removeAll(gone);
        return out;
    }

    private static Pool without(Pool p, Set<Integer> gone) {
        return p == null ? null : new Pool(p.from(), p.set(), p.rarities(), p.crypt(), p.type(), without(p.cards(), gone));
    }

    private static Contents read(Written w) {
        Map<Integer, Optional<Rarity>> rarities = new TreeMap<>();
        if (w.rarities() != null) {
            w.rarities().forEach((card, r) -> rarities.put(card, r.isEmpty() ? Optional.empty() : Rarity.of(r.charAt(0))));
        }
        List<Slot> slots = w.slots() == null ? List.of() : w.slots().stream().map(s -> new Slot(s.count(), read(Objects.requireNonNull(s.pool())),
                s.times() == null ? 1 : s.times(), s.in() == null ? 1 : s.in(), s.otherwise() == null ? null : read(s.otherwise()))).toList();
        return new Contents(new ProductPlan(w.kind(), w.cards() == null ? Map.of() : w.cards(), rarities, w.size() == null ? ProductPlan.BOOSTER : w.size(),
                w.crypt() == null ? 0 : w.crypt(), slots), w.missing() == null ? List.of() : w.missing());
    }

    private static Pool read(WrittenPool p) {
        Set<Rarity> rarities = p.rarities() == null ? Set.of() : p.rarities().chars().mapToObj(c -> Rarity.of((char) c)).flatMap(Optional::stream).collect(Collectors.toSet());
        return new Pool(Objects.requireNonNull(p.from()), p.set(), rarities, p.crypt(), p.type(), p.cards() == null ? Map.of() : p.cards());
    }
}
