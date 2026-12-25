package com.github.enerccio.vtes.bots;

import com.github.enerccio.vtes.bots.llm.DeckCount;
import com.github.enerccio.vtes.cards.Discipline;
import com.github.enerccio.vtes.cards.DisciplineLevel;
import com.github.enerccio.vtes.dsl.ir.Ir;
import com.github.enerccio.vtes.engine.CardRegistry;
import com.github.enerccio.vtes.engine.Deck;
import com.github.enerccio.vtes.engine.DeckList;
import com.github.enerccio.vtes.engine.Game;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.function.Predicate;

/**
 * The numbers of a deck, counted from its list with no game played: what the crypt is, what the library asks of it, who can play
 * what ({@link CryptFit}), what the cards are for ({@link CardRoles}) and the exact chances to begin with them. It takes milliseconds,
 * so a page can have it on every edit. Any deck can be counted, an unfinished or illegal one too.
 *
 * @param disciplines the most used by the library first, then those the crypt has and nothing uses
 * @param asks        clans, titles, sects and the like that cards require, the most cards first
 * @param cards       every library card with who can play it, in the order of the deck's list
 * @param roles       the cards of each role with their copies; only roles that some card has
 */
public record DeckAnalysis(Crypt crypt, Library library, List<DisciplineUse> disciplines, List<Asked> asks, List<Playable> cards,
                           Map<CardRoles, Map<Ir.CardProgram, Integer>> roles) {

    /** The vampires a player begins with (Rulebook p. 14) and the starting hand (Rulebook p. 7). */
    public static final int CRYPT_DRAW = 4;
    public static final int HAND = 7;
    /** A card that at most this part of the crypt can play is one that few can. */
    private static final int FEW = 4;

    /**
     * @param least      the capacities of the four smallest together, {@code most} of the four largest
     * @param capacities how many have each capacity
     * @param clans      how many are of each clan, the most first; so with sects and titles
     * @param votes      of all the titles together; a priscus has none of its own
     */
    public record Crypt(Map<Ir.CardProgram, Integer> cards, int size, double average, int least, int most, Map<Integer, Integer> capacities,
                        Set<String> groups, Map<String, Integer> clans, Map<String, Integer> sects, Map<String, Integer> titles, int votes) {

        /** The chance to have one of these among the first four. */
        public double opening(Predicate<Ir.CardProgram> which) {
            return openingWith(count(which));
        }

        /** The chance to have one of {@code copies} vampires among the first four. */
        public double openingWith(int copies) {
            return DeckCount.chance(size, copies, CRYPT_DRAW);
        }

        public int count(Predicate<Ir.CardProgram> which) {
            return cards.entrySet().stream().filter(e -> which.test(e.getKey())).mapToInt(Map.Entry::getValue).sum();
        }

        /** The chance to have one of that capacity or less among the first four. */
        public double openingUpTo(int capacity) {
            return opening(p -> capacity(p) <= capacity);
        }
    }

    /**
     * @param types   the cards by type, as the deck's list has them ("Action Modifier/Combat")
     * @param trifles master cards that are trifles
     */
    public record Library(int size, List<OfType> types, int trifles, Cost pool, Cost blood, Cost conviction) {

        /** The chance to have one of {@code copies} cards in the starting hand. */
        public double opening(int copies) {
            return DeckCount.chance(size, copies, HAND);
        }
    }

    /**
     * @param share   of the library, 0 to 1
     * @param opening the chance to have one in the starting hand
     */
    public record OfType(String type, int cards, double share, double opening) {
    }

    /** The cards with a cost: their number, the sum of the fixed costs, and how many cost X. */
    public record Cost(int cards, int total, int x) {
    }

    /**
     * A Discipline: what the library has for it and who has it.
     *
     * @param cards         library cards with a use for it
     * @param superiorCards those of them with a use for the superior level
     * @param vampires      how many of the crypt have it, at any level; {@code superior} at the superior one
     * @param opening       the chance that one of the first four has it, {@code openingSuperior} at the superior level
     */
    public record DisciplineUse(Discipline discipline, int cards, int superiorCards, int vampires, int superior, double opening, double openingSuperior) {
    }

    /**
     * Something other than a Discipline that cards require of a minion ("prince or justicar").
     *
     * @param vampires how many of the crypt are it as printed
     */
    public record Asked(String what, int cards, int vampires, double opening) {
    }

    public enum Who {
        /** Needs no minion, or none in particular. */
        ANYONE,
        /** Some of the crypt. */
        SOME,
        /** Few of the crypt: a quarter of it at most. */
        FEW,
        /** Nobody as printed; a card of the deck, or becoming Anarch, may change that. */
        HELPED,
        /** Nobody. */
        NOBODY,
        /** Nobody as printed, by a requirement that is not judged here. */
        UNJUDGED
    }

    /**
     * @param players  the crypt cards that can play it, each with its modes ("dom", "DOM", "basic")
     * @param vampires how many of the crypt that is, copies counted
     * @param opening  the chance that one of the first four is one of them
     * @param missing  what the others lack ("prince or justicar"); empty when anyone can play it
     * @param later    how many more of the crypt could, with what may give it to them: {@code helpers}, cards of the deck or
     *                 "becoming Anarch"
     */
    public record Playable(Ir.CardProgram card, int copies, Who who, Map<Ir.CardProgram, List<String>> players, int vampires, double opening,
                           String missing, int later, List<String> helpers) {
    }

    public static DeckAnalysis of(Deck deck, CardRegistry registry) {
        Map<Ir.CardProgram, Integer> vampires = DeckList.crypt(deck, registry);
        Crypt crypt = crypt(vampires);
        Map<Ir.CardProgram, Integer> cards = new LinkedHashMap<>();
        List<OfType> types = new ArrayList<>();
        int size = deck.library().size();
        DeckList.library(deck, registry).forEach((type, of) -> {
            cards.putAll(of);
            int n = of.values().stream().mapToInt(x -> x).sum();
            types.add(new OfType(type, n, n / (double) size, DeckCount.chance(size, n, HAND)));
        });
        int trifles = cards.entrySet().stream().filter(e -> trifle(e.getKey())).mapToInt(Map.Entry::getValue).sum();
        Library library = new Library(size, List.copyOf(types), trifles, cost(cards, Ir.Traits::poolCost), cost(cards, Ir.Traits::bloodCost),
                cost(cards, Ir.Traits::convictionCost));
        return new DeckAnalysis(crypt, library, disciplines(crypt, cards), asks(crypt, cards), playable(crypt, cards), roles(cards));
    }

    /** The cards of these kinds, in the order of the deck's list. */
    public List<Playable> cards(Who who) {
        return cards.stream().filter(p -> p.who() == who).toList();
    }

    public int count(CardRoles role) {
        return roles.getOrDefault(role, Map.of()).values().stream().mapToInt(x -> x).sum();
    }

    /** Which part of a library card a crypt card can use as printed. */
    public enum Use {
        NOTHING,
        /** Nothing as printed, but something once the vampire has become Anarch. */
        LATER,
        /** Its inferior level, where it has a superior one too. */
        LESSER,
        /** All of it. */
        ALL,
        /** It asks for nobody in particular. */
        ANYONE
    }

    /** What that crypt card alone could do with a library card. */
    public static Use use(Ir.CardProgram minion, Ir.CardProgram card) {
        CryptFit.Fit f = CryptFit.asPrinted(Map.of(minion, 1), List.of(card)).getFirst();
        if (f.status() == CryptFit.Status.ANYONE) {
            return Use.ANYONE;
        }
        List<String> modes = f.players().getOrDefault(minion, List.of());
        if (modes.isEmpty() && CryptFit.of(Map.of(minion, 1), List.of(card)).getFirst().helpers().contains(CryptFit.BECOMING_ANARCH)) {
            return Use.LATER;
        }
        boolean superior = card.modes().stream().anyMatch(m -> m.selector().disciplines().stream().anyMatch(DisciplineLevel::superior));
        return modes.isEmpty() ? Use.NOTHING : superior && modes.stream().allMatch(m -> m.equals(m.toLowerCase(java.util.Locale.ROOT))) ? Use.LESSER : Use.ALL;
    }

    static int capacity(Ir.CardProgram p) {
        return p.traits().capacity() != null ? p.traits().capacity() : p.traits().life() != null ? p.traits().life() : 0;
    }

    private static boolean trifle(Ir.CardProgram p) {
        return p.tags().contains("trifle") || p.modes().stream().anyMatch(m -> m.tags().contains("trifle"));
    }

    private static Crypt crypt(Map<Ir.CardProgram, Integer> cards) {
        List<Integer> sizes = new ArrayList<>();
        Map<Integer, Integer> capacities = new TreeMap<>();
        Set<String> groups = new TreeSet<>();
        Map<String, Integer> clans = new TreeMap<>();
        Map<String, Integer> sects = new TreeMap<>();
        Map<String, Integer> titles = new TreeMap<>();
        int votes = 0;
        for (Map.Entry<Ir.CardProgram, Integer> e : cards.entrySet()) {
            Ir.Traits t = e.getKey().traits();
            int n = e.getValue();
            for (int i = 0; i < n; i++) {
                sizes.add(capacity(e.getKey()));
            }
            capacities.merge(capacity(e.getKey()), n, Integer::sum);
            if (t.group() != null) {
                groups.add(t.group());
            }
            clans.merge(DeckList.clan(e.getKey()), n, Integer::sum);
            if (t.sect() != null) {
                sects.merge(t.sect(), n, Integer::sum);
            }
            if (t.title() != null) {
                titles.merge(CryptFit.title(t.title()), n, Integer::sum);
                votes += n * Game.titleVotes(t.title());
            }
        }
        sizes.sort(null);
        int four = Math.min(CRYPT_DRAW, sizes.size());
        return new Crypt(cards, sizes.size(), sizes.stream().mapToInt(x -> x).average().orElse(0), sum(sizes.subList(0, four)),
                sum(sizes.subList(sizes.size() - four, sizes.size())), capacities, groups, most(clans), most(sects), most(titles), votes);
    }

    private static int sum(List<Integer> of) {
        return of.stream().mapToInt(x -> x).sum();
    }

    private static Map<String, Integer> most(Map<String, Integer> of) {
        Map<String, Integer> out = new LinkedHashMap<>();
        of.entrySet().stream().sorted(Map.Entry.<String, Integer>comparingByValue().reversed()).forEach(e -> out.put(e.getKey(), e.getValue()));
        return out;
    }

    private static Cost cost(Map<Ir.CardProgram, Integer> cards, java.util.function.Function<Ir.Traits, String> which) {
        int n = 0;
        int total = 0;
        int x = 0;
        for (Map.Entry<Ir.CardProgram, Integer> e : cards.entrySet()) {
            String c = which.apply(e.getKey().traits());
            if (c == null || c.equals("0")) {
                continue;
            }
            n += e.getValue();
            if (c.equals("X")) {
                x += e.getValue();
            } else {
                total += e.getValue() * Integer.parseInt(c);
            }
        }
        return new Cost(n, total, x);
    }

    private static List<DisciplineUse> disciplines(Crypt crypt, Map<Ir.CardProgram, Integer> cards) {
        Map<Discipline, int[]> uses = new EnumMap<>(Discipline.class);
        cards.forEach((p, n) -> {
            Set<Discipline> any = new HashSet<>();
            Set<Discipline> superior = new HashSet<>();
            p.traits().disciplines().forEach(g -> g.forEach(d -> any.add(d.discipline())));
            p.modes().forEach(m -> m.selector().disciplines().forEach(d -> {
                any.add(d.discipline());
                if (d.superior()) {
                    superior.add(d.discipline());
                }
            }));
            any.forEach(d -> uses.computeIfAbsent(d, k -> new int[2])[0] += n);
            superior.forEach(d -> uses.computeIfAbsent(d, k -> new int[2])[1] += n);
        });
        crypt.cards().keySet().forEach(p -> levels(p).forEach(d -> uses.computeIfAbsent(d.discipline(), k -> new int[2])));
        List<DisciplineUse> out = new ArrayList<>();
        uses.forEach((d, n) -> {
            Predicate<Ir.CardProgram> has = p -> levels(p).stream().anyMatch(l -> l.discipline() == d);
            Predicate<Ir.CardProgram> superior = p -> levels(p).stream().anyMatch(l -> l.discipline() == d && l.superior());
            out.add(new DisciplineUse(d, n[0], n[1], crypt.count(has), crypt.count(superior), crypt.opening(has), crypt.opening(superior)));
        });
        out.sort(Comparator.comparingInt(DisciplineUse::cards).thenComparingInt(DisciplineUse::vampires).reversed()
                .thenComparing(u -> u.discipline().name()));
        return List.copyOf(out);
    }

    private static List<DisciplineLevel> levels(Ir.CardProgram p) {
        return p.traits().disciplines().stream().flatMap(List::stream).toList();
    }

    private static List<Asked> asks(Crypt crypt, Map<Ir.CardProgram, Integer> cards) {
        Map<String, Integer> n = new LinkedHashMap<>();
        Map<String, Set<Ir.CardProgram>> who = new LinkedHashMap<>();
        cards.forEach((p, copies) -> {
            String what = CryptFit.asks(p);
            if (!what.isEmpty()) {
                n.merge(what, copies, Integer::sum);
                who.computeIfAbsent(what, k -> new LinkedHashSet<>()).addAll(CryptFit.meet(p, crypt.cards()));
            }
        });
        return n.entrySet().stream().map(e -> new Asked(e.getKey(), e.getValue(), crypt.count(who.get(e.getKey())::contains),
                crypt.opening(who.get(e.getKey())::contains))).sorted(Comparator.comparingInt(Asked::cards).reversed().thenComparing(Asked::what)).toList();
    }

    private static List<Playable> playable(Crypt crypt, Map<Ir.CardProgram, Integer> cards) {
        return CryptFit.of(crypt.cards(), cards.keySet()).stream().map(f -> {
            int n = crypt.count(f.players()::containsKey);
            Who who = switch (f.status()) {
                case ANYONE -> Who.ANYONE;
                case SOME -> n * FEW <= crypt.size() ? Who.FEW : Who.SOME;
                case HELPED -> Who.HELPED;
                case NOBODY -> Who.NOBODY;
                case UNJUDGED -> Who.UNJUDGED;
            };
            return new Playable(f.card(), cards.get(f.card()), who, f.players(), n, crypt.opening(f.players()::containsKey), f.missing(),
                    crypt.count(f.later()::contains), f.helpers());
        }).toList();
    }

    private static Map<CardRoles, Map<Ir.CardProgram, Integer>> roles(Map<Ir.CardProgram, Integer> cards) {
        Map<CardRoles, Map<Ir.CardProgram, Integer>> out = new EnumMap<>(CardRoles.class);
        cards.forEach((p, n) -> CardRoles.of(p).forEach(r -> out.computeIfAbsent(r, k -> new LinkedHashMap<>()).put(p, n)));
        return out;
    }
}
