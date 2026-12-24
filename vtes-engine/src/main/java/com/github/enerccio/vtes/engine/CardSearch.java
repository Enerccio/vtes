package com.github.enerccio.vtes.engine;

import com.github.enerccio.vtes.cards.CardType;
import com.github.enerccio.vtes.cards.Discipline;
import com.github.enerccio.vtes.cards.DisciplineLevel;
import com.github.enerccio.vtes.dsl.ir.Ir;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Stream;

/** Finds cards by what is on them, among every scripted card, in memory. One may lie over another, as registries do: its cards are found first. */
public final class CardSearch {

    /**
     * What is looked for. A field left empty asks for nothing; of several values in one field a card needs one, but for
     * {@link #disciplines}, of which a crypt card needs all.
     */
    public static final class Query {
        /** Words (or their beginnings and parts) of the name; accents and capitals don't matter. */
        public String name = "";
        /** Words the text has to hold, all of them. */
        public String text = "";
        /** Crypt cards only (true), library cards only (false), or both (null). */
        public Boolean crypt;
        public Set<CardType> types = Set.of();
        /** As {@link DeckList#clan} writes them. */
        public Set<String> clans = Set.of();
        public Set<Discipline> disciplines = Set.of();
        /** A crypt card has the Disciplines at superior; a library card has a use for the superior level. */
        public boolean superior;
        public Set<String> groups = Set.of();
        public Set<String> titles = Set.of();
        public Integer capacityFrom;
        public Integer capacityTo;
        /** At most this much; a cost of X passes. Library cards only. */
        public Integer poolTo;
        public Integer bloodTo;
        /** Codes of {@link CardSets}. */
        public Set<String> sets = Set.of();
        /** Of a card in one of {@link #sets}; without these, in any set. Official cards only. */
        public Set<Rarity> rarities = Set.of();
        /** Of {@link #tags}. */
        public Set<String> tags = Set.of();
        public boolean legal;
        /** Custom cards only (true), official ones only (false), or both (null). */
        public Boolean custom;
    }

    /** The keywords worth asking for, of those the scripts have. */
    private static final Set<String> KEYWORDS = Set.of("unique", "location", "hunting_ground", "title", "limited", "gehenna", "trifle", "weapon",
            "melee", "gun", "trophy", "out_of_turn", "frenzy", "vehicle", "archetype", "bystander", "grapple", "first_strike", "boon", "watchtower",
            "wake", "contract", "red_list", "infernal", "haven", "corruption", "discipline");

    private record Entry(Ir.CardProgram card, String name, List<String> words, String text, Set<String> tags) {
    }

    private final List<Entry> cards;
    private final CardNames names;
    /** The search this one lies over, null for one that stands alone. */
    private final CardSearch base;

    public CardSearch(CardRegistry registry) {
        this(null, registry.names(), registry.cards());
    }

    /** The search over a registry that lies over the one {@code official} was made for: its own cards come first. */
    public static CardSearch over(CardSearch official, CardRegistry registry) {
        return registry.extra().isEmpty() ? official : new CardSearch(official, registry.names(), registry.extra());
    }

    private CardSearch(CardSearch base, CardNames names, List<Ir.CardProgram> programs) {
        this.base = base;
        this.names = names;
        cards = programs.stream().map(p -> new Entry(p, CardNames.key(p.name()), List.of(plain(p.name()).split("[^\\p{L}\\p{N}]+")),
                plain(p.traits().text()), tags(p))).sorted(Comparator.comparing(Entry::name).thenComparing(e -> e.card().id())).toList();
    }

    private static Set<String> tags(Ir.CardProgram p) {
        Set<String> out = new TreeSet<>(p.tags());
        p.modes().forEach(m -> out.addAll(m.tags()));
        out.retainAll(KEYWORDS);
        return out;
    }

    /** The cards that fit, by name; with a name asked for, the best fitting name first. Custom cards stand before the official ones. */
    public List<Ir.CardProgram> find(Query q) {
        List<Ir.CardProgram> below = base == null || Boolean.TRUE.equals(q.custom) ? List.of() : base.find(q);
        List<Ir.CardProgram> own = base != null && Boolean.FALSE.equals(q.custom) ? List.of() : own(q);
        return Stream.concat(own.stream(), below.stream()).toList();
    }

    private List<Ir.CardProgram> own(Query q) {
        List<String> nameWords = Stream.of(plain(q.name).split("[\\s,]+")).map(CardNames::key).filter(w -> !w.isEmpty()).toList();
        List<String> textWords = Stream.of(plain(q.text).split("\\s+")).filter(w -> !w.isEmpty()).toList();
        String whole = CardNames.key(q.name);
        Set<Integer> also = new TreeSet<>();
        if (!whole.isEmpty()) { // the other names of cards
            names.find(q.name, null, true).forEach(p -> also.add(p.id()));
            names.find(q.name, null, false).forEach(p -> also.add(p.id()));
        }
        Map<Integer, Integer> rank = new HashMap<>();
        List<Ir.CardProgram> out = new ArrayList<>();
        for (Entry e : cards) {
            int r = nameWords.isEmpty() ? 0 : also.contains(e.card().id()) ? 0 : rank(e, whole, nameWords);
            if (r >= 0 && textWords.stream().allMatch(e.text()::contains) && e.tags().containsAll(q.tags) && fits(e.card(), q)) {
                rank.put(e.card().id(), r);
                out.add(e.card());
            }
        }
        out.sort(Comparator.comparing(p -> rank.get(p.id())));
        return out;
    }

    /** How well a name fits, 0 best; -1 when it doesn't. */
    private static int rank(Entry e, String whole, List<String> words) {
        if (e.name().equals(whole)) {
            return 0;
        }
        if (!words.stream().allMatch(e.name()::contains)) {
            return -1;
        }
        return e.name().startsWith(whole) ? 1 : words.stream().allMatch(w -> e.words().stream().anyMatch(x -> x.startsWith(w))) ? 2 : 3;
    }

    private static boolean fits(Ir.CardProgram p, Query q) {
        Ir.Traits t = p.traits();
        if (q.custom != null && q.custom != CardRegistry.custom(p.id()) || q.crypt != null && q.crypt != t.crypt() || q.legal && DeckRules.banned(p.id())) {
            return false;
        }
        if (!any(q.types, t.types()) || !any(q.clans, clans(p)) || !printed(p.id(), q)
                || !any(q.groups, t.group() == null ? List.of() : List.of(t.group())) || !any(q.titles, t.title() == null ? List.of() : List.of(t.title()))) {
            return false;
        }
        if (!q.disciplines.isEmpty() && !disciplines(p, q)) {
            return false;
        }
        if (q.capacityFrom != null || q.capacityTo != null) {
            Integer c = t.capacity();
            if (!t.crypt() || c == null || q.capacityFrom != null && c < q.capacityFrom || q.capacityTo != null && c > q.capacityTo) {
                return false;
            }
        }
        return atMost(t, t.poolCost(), q.poolTo) && atMost(t, t.bloodCost(), q.bloodTo);
    }

    /** In one of the sets asked for, and with the rarity asked for there. */
    private static boolean printed(int card, Query q) {
        return q.sets.isEmpty() && q.rarities.isEmpty() || CardSets.of(card).stream().filter(s -> q.sets.isEmpty() || q.sets.contains(s))
                .anyMatch(s -> q.rarities.isEmpty() || CardSets.sheets(card, s).stream().anyMatch(x -> q.rarities.contains(x.rarity())));
    }

    private static boolean atMost(Ir.Traits t, String cost, Integer most) {
        return most == null || !t.crypt() && (cost == null || !cost.matches("\\d+") || Integer.parseInt(cost) <= most);
    }

    private static boolean disciplines(Ir.CardProgram p, Query q) {
        List<DisciplineLevel> has = p.traits().disciplines().stream().flatMap(List::stream).toList();
        if (p.traits().crypt()) {
            return q.disciplines.stream().allMatch(d -> has.stream().anyMatch(l -> l.discipline() == d && (l.superior() || !q.superior)));
        }
        List<DisciplineLevel> uses = p.modes().stream().flatMap(m -> m.selector().disciplines().stream()).toList();
        return q.disciplines.stream().anyMatch(d -> has.stream().anyMatch(l -> l.discipline() == d)
                && (!q.superior || uses.stream().anyMatch(l -> l.discipline() == d && l.superior())));
    }

    private static <T> boolean any(Set<T> wanted, Collection<T> has) {
        return wanted.isEmpty() || has.stream().anyMatch(wanted::contains);
    }

    private static List<String> clans(Ir.CardProgram p) {
        return p.traits().clans().isEmpty() ? List.of() : List.of(DeckList.clan(p).split("/"));
    }

    // ---- what there is to ask for -----------------------------------------------------------------------------------

    /** Whether there is a custom card to find. */
    public boolean custom() {
        return base != null;
    }

    private Stream<Entry> all() {
        return base == null ? cards.stream() : Stream.concat(base.all(), cards.stream());
    }

    public List<String> clans() {
        return all().flatMap(e -> clans(e.card()).stream()).distinct().sorted().toList();
    }

    public List<String> titles() {
        return all().map(e -> e.card().traits()).filter(Ir.Traits::crypt).map(Ir.Traits::title).filter(t -> t != null && !t.isBlank())
                .distinct().sorted().toList();
    }

    public List<String> groups() {
        return all().map(e -> e.card().traits().group()).filter(g -> g != null && !g.isBlank()).distinct().sorted().toList();
    }

    /** The keywords cards have ("unique", "hunting_ground"). */
    public List<String> tags() {
        return all().flatMap(e -> e.tags().stream()).distinct().sorted().toList();
    }

    private static String plain(String s) {
        return s == null ? "" : Normalizer.normalize(s.toLowerCase(Locale.ROOT), Normalizer.Form.NFD).replaceAll("\\p{M}+", "").replace('’', '\'');
    }
}
