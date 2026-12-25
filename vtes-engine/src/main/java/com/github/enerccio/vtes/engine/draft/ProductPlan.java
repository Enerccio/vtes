package com.github.enerccio.vtes.engine.draft;

import com.github.enerccio.vtes.cards.CardType;
import com.github.enerccio.vtes.engine.CardSets.Sheet;
import com.github.enerccio.vtes.engine.Rarity;
import com.github.enerccio.vtes.engine.draft.Boosters.Place;
import com.github.enerccio.vtes.engine.draft.Boosters.Weighted;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

/**
 * A product as its maker writes it: a cube, or boosters by their slots. {@link #product} makes what is opened.
 *
 * @param cards     the product's own cards with their copies: all of a cube, and for boosters what slots may be filled from
 * @param rarities  the cards that have another rarity here than in their sets, empty for none at all
 * @param size      the cards of a cube's booster
 * @param cryptEach how many of them are of the crypt, 0 for as they come
 * @param slots     of a booster; none for a cube
 */
public record ProductPlan(Kind kind, Map<Integer, Integer> cards, Map<Integer, Optional<Rarity>> rarities, int size, int cryptEach, List<Slot> slots) {

    /** The cards of a booster since 2000, which the rules of limited play count by. */
    public static final int BOOSTER = 11;
    /** More of one card, or in one booster, is a typing error. */
    public static final int MOST = 500;

    public enum Kind {
        CUBE, BOOSTERS
    }

    /** What a slot is filled from. */
    public enum From {
        /** A set, official or custom. */
        SET,
        /** The product's own cards. */
        PRODUCT,
        /** The slot's own list. */
        LIST
    }

    /**
     * Cards to fill a slot from; whatever is asked for has to fit.
     *
     * @param set      its code or id, for {@link From#SET}
     * @param rarities one of these, and then a card comes as often as it is on their sheets; empty for any card, all as often
     * @param crypt    true for the crypt only, false for the library only, null for both
     * @param type     of a library card, or null
     * @param cards    the slot's own list with how often each comes, for {@link From#LIST}
     */
    public record Pool(From from, String set, Set<Rarity> rarities, Boolean crypt, CardType type, Map<Integer, Integer> cards) {
        public Pool {
            rarities = rarities.isEmpty() ? Set.of() : Collections.unmodifiableSet(EnumSet.copyOf(rarities));
            cards = Collections.unmodifiableMap(new TreeMap<>(cards));
        }

        public static Pool set(String set, Rarity... rarities) {
            return new Pool(From.SET, set, Set.of(rarities), null, null, Map.of());
        }

        public static Pool product(Rarity... rarities) {
            return new Pool(From.PRODUCT, null, Set.of(rarities), null, null, Map.of());
        }

        public static Pool list(Map<Integer, Integer> cards) {
            return new Pool(From.LIST, null, Set.of(), null, null, cards);
        }

        public Pool only(Boolean crypt) {
            return new Pool(from, set, rarities, crypt, type, cards);
        }

        public Pool of(CardType type) {
            return new Pool(from, set, rarities, crypt, type, cards);
        }
    }

    /**
     * Places of a booster.
     *
     * @param times     each place is filled so from {@code pool} so often in {@code in} cases; 1 in 1 for always
     * @param otherwise what fills it in the other cases, null when it stays empty
     */
    public record Slot(int count, Pool pool, int times, int in, Pool otherwise) {
        public Slot(int count, Pool pool) {
            this(count, pool, 1, 1, null);
        }

        public boolean always() {
            return times >= in;
        }
    }

    public ProductPlan {
        cards = Collections.unmodifiableMap(new TreeMap<>(cards));
        rarities = Collections.unmodifiableMap(new TreeMap<>(rarities));
        slots = List.copyOf(slots);
    }

    public static ProductPlan cube(Map<Integer, Integer> cards, int size) {
        return new ProductPlan(Kind.CUBE, cards, Map.of(), size, 0, List.of());
    }

    public static ProductPlan boosters(List<Slot> slots) {
        return new ProductPlan(Kind.BOOSTERS, Map.of(), Map.of(), BOOSTER, 0, slots);
    }

    public ProductPlan withCards(Map<Integer, Integer> cards) {
        return new ProductPlan(kind, cards, rarities, size, cryptEach, slots);
    }

    public ProductPlan withRarities(Map<Integer, Optional<Rarity>> rarities) {
        return new ProductPlan(kind, cards, rarities, size, cryptEach, slots);
    }

    public ProductPlan withSize(int size, int cryptEach) {
        return new ProductPlan(kind, cards, rarities, size, cryptEach, slots);
    }

    public ProductPlan withSlots(List<Slot> slots) {
        return new ProductPlan(kind, cards, rarities, size, cryptEach, slots);
    }

    /** The rarity a card has in this product: as it is changed here, else as in its sets. */
    public Rarity rarity(int card, CardStock stock) {
        return rarities.containsKey(card) ? rarities.get(card).orElse(null) : stock.rarity(card);
    }

    /** The cards that can fill a slot from this pool, by id; those without a script are left out. */
    public List<Weighted> cards(Pool pool, CardStock stock) {
        List<Weighted> out = new ArrayList<>();
        raw(pool, stock).forEach((card, weight) -> {
            if (stock.scripted(card) && (pool.crypt() == null || pool.crypt() == stock.crypt(card)) && (pool.type() == null || stock.types(card).contains(pool.type()))) {
                out.add(new Weighted(card, weight));
            }
        });
        return out;
    }

    /** By the pool's set or list and its rarities alone. */
    private Map<Integer, Integer> raw(Pool pool, CardStock stock) {
        Map<Integer, Integer> out = new TreeMap<>();
        if (pool.from() == From.SET) {
            stock.set(pool.set()).forEach((card, sheets) -> {
                int weight = pool.rarities().isEmpty() ? 1 : weight(card, sheets, pool.rarities());
                if (weight > 0) {
                    out.put(card, weight);
                }
            });
        } else {
            (pool.from() == From.PRODUCT ? cards : pool.cards()).forEach((card, n) -> {
                if (n > 0 && (pool.rarities().isEmpty() || pool.rarities().contains(rarity(card, stock)))) {
                    out.put(card, n);
                }
            });
        }
        return out;
    }

    /** How often a card of a set is on the sheets of these rarities, in halves. One whose rarity is changed here is on the other sheet as often. */
    private int weight(int card, List<Sheet> sheets, Set<Rarity> of) {
        if (rarities.containsKey(card)) {
            return rarities.get(card).filter(of::contains).isEmpty() ? 0 : sheets.isEmpty() ? 2 : halves(sheets.getFirst());
        }
        return sheets.stream().filter(s -> of.contains(s.rarity())).mapToInt(ProductPlan::halves).sum();
    }

    private static int halves(Sheet s) {
        return s.times().equals("\u00bd") ? 1 : s.times().isEmpty() ? 2 : 2 * Integer.parseInt(s.times());
    }

    /** The pools of the slots, in their order. */
    public List<Pool> pools() {
        List<Pool> out = new ArrayList<>();
        for (Slot s : slots) {
            out.add(s.pool());
            if (!s.always() && s.otherwise() != null) {
                out.add(s.otherwise());
            }
        }
        return out;
    }

    /** Every card that can be opened. */
    public Set<Integer> all(CardStock stock) {
        Set<Integer> out = new TreeSet<>();
        if (kind == Kind.CUBE) {
            cards.keySet().stream().filter(stock::scripted).forEach(out::add);
        } else {
            pools().forEach(p -> cards(p, stock).forEach(w -> out.add(w.card())));
        }
        return out;
    }

    /** The cards that would be in it but have no script here (or are not known to the one who asks), so they can't be opened. */
    public Set<Integer> missing(CardStock stock) {
        Set<Integer> out = new TreeSet<>(stock.unscripted(cards.keySet()));
        if (kind == Kind.BOOSTERS) {
            pools().forEach(p -> out.addAll(stock.unscripted(raw(p, stock).keySet())));
        }
        return out;
    }

    /** Why nothing can be opened, for people; empty when it can. */
    public List<String> problems(CardStock stock) {
        List<String> out = new ArrayList<>();
        if (kind == Kind.CUBE) {
            if (size < 1 || cryptEach < 0 || cryptEach > size) {
                out.add("A booster needs at least one card, and not more of the crypt than it has cards.");
            } else if (all(stock).isEmpty()) {
                out.add("The cube has no cards yet.");
            } else if (cube("", stock).most() < 1) {
                out.add("There are not cards enough for one booster.");
            }
            return out;
        }
        if (slots.isEmpty()) {
            out.add("A booster needs a slot.");
        }
        for (int i = 0; i < slots.size(); i++) {
            Slot s = slots.get(i);
            if (s.count() < 1 || s.count() > MOST || s.times() < 1 || s.in() < 1) {
                out.add("Slot " + (i + 1) + " needs a number of cards, and a chance such as 1 in 8.");
            }
            for (Pool p : s.always() || s.otherwise() == null ? List.of(s.pool()) : List.of(s.pool(), s.otherwise())) {
                if (p.from() == From.SET && !stock.has(p.set())) {
                    out.add("Slot " + (i + 1) + ": its set is not there" + (p.set() == null ? "." : " any more, or you may not see it."));
                } else if (cards(p, stock).isEmpty()) {
                    out.add("Slot " + (i + 1) + ": no card fits what it asks for.");
                }
            }
        }
        return out;
    }

    /**
     * What is opened. Cards without a script are left out.
     *
     * @throws IllegalArgumentException when it can't be, with the first of the {@link #problems}
     */
    public Product product(String name, CardStock stock) {
        List<String> problems = problems(stock);
        if (!problems.isEmpty()) {
            throw new IllegalArgumentException(problems.getFirst());
        }
        return kind == Kind.CUBE ? cube(name, stock) : new Boosters(name, slots.stream().map(s -> new Place(s.count(), cards(s.pool(), stock), s.always() ? 1 : s.times(),
                s.always() ? 1 : s.in(), s.always() || s.otherwise() == null ? List.of() : cards(s.otherwise(), stock))).toList());
    }

    private Cube cube(String name, CardStock stock) {
        Map<Integer, Integer> crypt = new TreeMap<>();
        Map<Integer, Integer> library = new TreeMap<>();
        cards.forEach((card, n) -> {
            if (n > 0 && stock.scripted(card)) {
                (stock.crypt(card) ? crypt : library).put(card, n);
            }
        });
        return new Cube(name, size, cryptEach, crypt, library);
    }
}
