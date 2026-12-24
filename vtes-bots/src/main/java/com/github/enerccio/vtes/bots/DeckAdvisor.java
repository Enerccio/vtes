package com.github.enerccio.vtes.bots;

import com.github.enerccio.vtes.bots.Suggestions.Add;
import com.github.enerccio.vtes.bots.Suggestions.Against;
import com.github.enerccio.vtes.bots.Suggestions.Compared;
import com.github.enerccio.vtes.bots.Suggestions.Cut;
import com.github.enerccio.vtes.bots.Suggestions.Gap;
import com.github.enerccio.vtes.bots.Suggestions.Kind;
import com.github.enerccio.vtes.cards.CardType;
import com.github.enerccio.vtes.cards.Discipline;
import com.github.enerccio.vtes.cards.DisciplineLevel;
import com.github.enerccio.vtes.dsl.ir.Ir;
import com.github.enerccio.vtes.engine.CardRegistry;
import com.github.enerccio.vtes.engine.CardSets;
import com.github.enerccio.vtes.engine.Deck;
import com.github.enerccio.vtes.engine.DeckList;
import com.github.enerccio.vtes.engine.DeckRules;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.IntUnaryOperator;
import java.util.function.ToIntFunction;
import java.util.stream.Collectors;

/**
 * Suggests cards for a deck by what other decks play: those that won tournaments with a similar crypt ({@link WinningDecks}), or, without
 * the archive, the tournament decks of the app. What is "little" is little beside them: less than three quarters of them have. No game is
 * played. A card that is suggested is legal and somebody in the crypt can play it as printed; a crypt card keeps to the group rule
 * (Rulebook p. 3).
 * <p>
 * One is made for a set of cards and decks and asked for any number of decks, from any thread.
 */
public final class DeckAdvisor {

    /** How alike a crypt has to be ({@link WinningDecks.Likeness#all}) and how many of the most alike are compared with. */
    static final double SIMILAR = 0.45;
    private static final int MOST = 40;
    /** Fewer decks say nothing about what decks do. */
    private static final int LEAST = 8;
    /** A deck with so much of its cards in common is the same deck, and says nothing about it. */
    private static final double SAME = 0.9;
    /** A card is played together with a crypt when this part of the decks play it. */
    private static final double OFTEN = 0.25;
    /** It fills a gap when this part of them do. */
    private static final double RARE = 0.1;
    /** Without an archive also when so many of the decks at hand have it, the preconstructed ones among them. */
    private static final int SOLD = 5;
    private static final int GAPS = 6;
    private static final int PER_GAP = 4;
    private static final int TOGETHER = 15;
    /** A gap is as wide as this many cards at least, by type so many: types vary more and say less. */
    private static final int WIDTH = 2;
    private static final int TYPE_WIDTH = 5;
    /** What fewer cards of the others are for is nothing to miss. */
    private static final int COMMON = 3;
    /** As {@link DeckAnalysis}: a card that at most a quarter of the crypt can play is one that few can. */
    private static final int FEW = 4;

    /** Purposes whose number says nothing: nearly every deck has cards that stay in play. */
    private static final Set<CardRoles> COUNTED = EnumSet.complementOf(EnumSet.of(CardRoles.PERMANENT));

    /** What a library card is for, and the Disciplines it has a use for. */
    private record Facts(Set<CardRoles> roles, Set<Discipline> disciplines) {
    }

    /** A deck to compare with. */
    private record Other(Map<Integer, Integer> crypt, Map<Integer, Integer> library, int size) {
    }

    /** What the compared decks have of something, in a library of the deck's size. */
    private record Spread(int low, int middle, int high) {
    }

    private final CardRegistry registry;
    private final WinningDecks archive;
    private final List<Other> bundled;
    /** Without an archive: how many of the app's decks and of the preconstructed ones have a card. */
    private final Map<Integer, Integer> bundledUse = new HashMap<>();
    private final Map<Integer, Facts> facts = new HashMap<>();
    /** Every deck of the archive, made when a crypt has nothing like it there. */
    private List<Other> winners;

    /**
     * @param archive    the winning decks, or null
     * @param tournament the tournament decks at hand, for when there is no archive
     */
    public DeckAdvisor(CardRegistry registry, WinningDecks archive, Collection<Deck> tournament) {
        this.registry = registry;
        this.archive = archive;
        this.bundled = tournament.stream().map(d -> new Other(counts(d.crypt()), counts(d.library()), d.library().size())).toList();
        List<Set<Integer>> all = new ArrayList<>(bundled.stream().map(o -> o.library().keySet()).toList());
        CardSets.precons().forEach(p -> all.add(p.cards().keySet()));
        all.forEach(d -> d.forEach(c -> bundledUse.merge(c, 1, Integer::sum)));
        facts(registry.cards(), facts);
    }

    private static void facts(List<Ir.CardProgram> cards, Map<Integer, Facts> facts) {
        for (Ir.CardProgram p : cards) {
            if (!p.traits().crypt()) {
                facts.put(p.id(), new Facts(CardRoles.of(p), disciplines(p)));
            }
        }
    }

    /** Whether there is an archive to compare with. */
    public boolean archive() {
        return archive != null;
    }

    /** @param free how many copies of a card can be used for the deck, those in it counted; null when it doesn't matter */
    public Suggestions suggest(Deck deck, IntUnaryOperator free) {
        return suggest(deck, free, registry);
    }

    /** @param registry of a deck with custom cards: they are read for what they are, and never suggested */
    public Suggestions suggest(Deck deck, IntUnaryOperator free, CardRegistry registry) {
        return new Look(deck, free, registry).suggestions();
    }

    private static Set<Discipline> disciplines(Ir.CardProgram p) {
        Set<Discipline> out = EnumSet.noneOf(Discipline.class);
        p.traits().disciplines().forEach(g -> g.forEach(d -> out.add(d.discipline())));
        p.modes().forEach(m -> m.selector().disciplines().stream().map(DisciplineLevel::discipline).forEach(out::add));
        return out;
    }

    private static Map<Integer, Integer> counts(List<Integer> cards) {
        Map<Integer, Integer> out = new LinkedHashMap<>();
        cards.forEach(c -> out.merge(c, 1, Integer::sum));
        return out;
    }

    private static Other other(WinningDecks.Won w) {
        return new Other(w.cryptCards(), w.libraryCards(), w.librarySize());
    }

    private synchronized List<Other> winners() {
        if (winners == null) {
            winners = archive.decks().stream().map(DeckAdvisor::other).toList();
        }
        return winners;
    }

    /** How many of all the decks known have a library card. */
    private int everywhere(int card) {
        return archive != null ? archive.playing(card) : bundledUse.getOrDefault(card, 0);
    }

    /** One deck looked at. */
    private final class Look {
        private final CardRegistry registry;
        private final Map<Integer, Facts> facts;
        private final IntUnaryOperator free;
        private final DeckAnalysis analysis;
        private final Map<Integer, Integer> crypt;
        private final Map<Integer, Integer> library;
        private final int librarySize;
        /** The size the other libraries are measured at. */
        private final int measure;
        private final Compared compared;
        private final List<Other> others;
        /** In how many of the compared decks each card is, and the copies there. */
        private final Map<Integer, List<Integer>> use = new HashMap<>();
        private final Map<Integer, Integer> unplayable;
        /** The purposes and types the deck has little of, and the types it has much of: they say which card goes out first. */
        private final Set<CardRoles> scarce = EnumSet.noneOf(CardRoles.class);
        private final Set<CardType> rare = EnumSet.noneOf(CardType.class);
        private final Set<CardType> plenty = EnumSet.noneOf(CardType.class);

        Look(Deck deck, IntUnaryOperator free, CardRegistry registry) {
            this.registry = registry;
            this.free = free;
            Map<Integer, Facts> all = DeckAdvisor.this.facts;
            if (!registry.extra().isEmpty()) {
                all = new HashMap<>(all);
                facts(registry.extra(), all);
            }
            facts = all;
            analysis = DeckAnalysis.of(deck, registry);
            crypt = counts(deck.crypt());
            library = counts(deck.library());
            librarySize = deck.library().size();
            measure = Math.clamp(librarySize, DeckRules.LIBRARY_LEAST, DeckRules.LIBRARY_MOST);
            List<WinningDecks.Similar> similar = archive == null || deck.crypt().isEmpty() ? List.of()
                    : archive.similar(analysis.crypt().cards(), library, SIMILAR, MOST).stream().filter(s -> !same(s)).toList();
            if (similar.size() >= LEAST) {
                others = similar.stream().map(s -> other(s.deck())).toList();
                List<Integer> years = similar.stream().map(s -> s.deck().date()).filter(d -> !d.isEmpty()).map(d -> Integer.valueOf(d.substring(0, 4))).sorted().toList();
                compared = new Compared(Against.SIMILAR, others.size(), similar, years.isEmpty() ? 0 : years.getFirst(), years.isEmpty() ? 0 : years.getLast(),
                        similar.stream().mapToDouble(WinningDecks.Similar::library).average().orElse(0));
            } else if (archive != null && archive.decks().size() >= LEAST) {
                others = winners();
                compared = new Compared(Against.WINNERS, others.size(), List.of(), 0, 0, 0);
            } else {
                others = bundled.stream().filter(o -> !(common(o.crypt(), crypt) >= SAME && common(o.library(), library) >= SAME)).toList();
                compared = new Compared(Against.BUNDLED, others.size(), List.of(), 0, 0, 0);
            }
            for (Other o : others) {
                o.crypt().forEach((c, n) -> use.computeIfAbsent(c, k -> new ArrayList<>()).add(n));
                o.library().forEach((c, n) -> use.computeIfAbsent(c, k -> new ArrayList<>()).add(n));
            }
            unplayable = analysis.cards(DeckAnalysis.Who.NOBODY).stream().collect(Collectors.toMap(p -> p.card().id(), DeckAnalysis.Playable::copies));
        }

        private boolean same(WinningDecks.Similar s) {
            return s.likeness().cards() >= SAME && s.library() >= SAME;
        }

        Suggestions suggestions() {
            List<Measured> found = others.size() < LEAST ? List.of() : measured();
            for (Measured m : found) {
                boolean little = m.has() < m.spread().low();
                if (m.role() != null) {
                    scarce.add(m.role());
                } else if (m.type() != null) {
                    (little ? rare : plenty).add(m.type());
                }
            }
            List<Gap> gaps = new ArrayList<>(analysis.cards(DeckAnalysis.Who.NOBODY).stream().map(this::unplayable).toList());
            Set<Integer> shown = new HashSet<>();
            for (Measured m : found) {
                Gap g = gap(m);
                // the same cards are often for several things; a gap that shows no new one says nothing new
                if (g.cards().stream().map(a -> a.card().id()).filter(shown::add).count() > 0 || g.cards().isEmpty()) {
                    gaps.add(g);
                }
            }
            return new Suggestions(compared, List.copyOf(gaps), together(), cuts());
        }

        // ---- what the deck has little of ------------------------------------------------------------------------------

        /** One of the first three is not null. */
        private record Measured(CardRoles role, CardType type, Discipline discipline, int has, Spread spread) {
            /** How far the deck is from the others, beside what they have. */
            double width() {
                return (has < spread.low ? spread.low - has : has - spread.high) / (double) Math.max(COMMON, spread.middle);
            }
        }

        private List<Measured> measured() {
            List<Measured> out = new ArrayList<>();
            for (CardRoles r : COUNTED) {
                measure(out, new Measured(r, null, null, 0, null), p -> facts.get(p).roles().contains(r), WIDTH, false);
            }
            // which types a deck has depends on what kind of deck it is: only alike ones say something about it
            for (CardType t : compared.against() == Against.SIMILAR ? CardType.values() : new CardType[0]) {
                measure(out, new Measured(null, t, null, 0, null), p -> registry.get(p).traits().types().contains(t), TYPE_WIDTH, true);
            }
            for (DeckAnalysis.DisciplineUse d : analysis.disciplines()) {
                if (d.cards() == 0 && librarySize > 0 && d.vampires() * FEW > analysis.crypt().size()) {
                    measure(out, new Measured(null, null, d.discipline(), 0, null), p -> facts.get(p).disciplines().contains(d.discipline()), WIDTH, false);
                }
            }
            out.sort(Comparator.comparing((Measured m) -> m.has() > m.spread().high()).thenComparing(Comparator.comparingDouble(Measured::width).reversed()));
            return List.copyOf(out.subList(0, Math.min(GAPS, out.size())));
        }

        private void measure(List<Measured> out, Measured what, java.util.function.IntPredicate counts, int width, boolean much) {
            int has = library.entrySet().stream().filter(e -> !unplayable.containsKey(e.getKey()) && counts.test(e.getKey())).mapToInt(Map.Entry::getValue).sum();
            int[] theirs = others.stream().mapToInt(o -> {
                int n = 0;
                for (Map.Entry<Integer, Integer> e : o.library().entrySet()) {
                    n += counts.test(e.getKey()) ? e.getValue() : 0;
                }
                return Math.round((float) n * measure / o.size());
            }).sorted().toArray();
            Spread s = new Spread(theirs[theirs.length / 4], theirs[theirs.length / 2], theirs[theirs.length * 3 / 4]);
            // an unfinished library has too little of everything, never too much
            if (s.middle() >= COMMON && s.low() - has >= width || much && librarySize >= DeckRules.LIBRARY_LEAST && has - s.high() >= width) {
                out.add(new Measured(what.role(), what.type(), what.discipline(), has, s));
            }
        }

        private Gap gap(Measured m) {
            Spread s = m.spread();
            boolean little = m.has() < s.low();
            String what = m.role() != null ? m.role().text() : m.type() != null ? m.type().csvName() + " cards" : m.discipline().names().getLast();
            String reason = (m.discipline() != null ? "The crypt has it and no card uses it" : m.has() == 0 ? "None here" : m.has() + (m.has() == 1 ? " card" : " cards") + " here")
                    + "; half of the " + others.size() + " " + compared.against().text() + " have " + (s.low() == s.high() ? s.low() : s.low() + " to " + s.high())
                    + (measure == librarySize ? "." : ", for a library of " + measure + ".");
            java.util.function.IntPredicate fits = p -> m.role() != null ? facts.get(p).roles().contains(m.role()) : m.type() != null
                    ? registry.get(p).traits().types().contains(m.type()) : facts.get(p).disciplines().contains(m.discipline());
            List<Add> cards = little ? fill(fits, Math.max(1, s.middle() - m.has())) : List.of();
            return new Gap(m.role() != null ? Kind.ROLE : m.type() != null ? Kind.TYPE : Kind.DISCIPLINE, what, reason, m.has(), s.low(), s.high(), cards, null);
        }

        /** A card for nobody, with cards for the same purposes that somebody can play. */
        private Gap unplayable(DeckAnalysis.Playable p) {
            Set<CardRoles> roles = EnumSet.copyOf(facts.get(p.card().id()).roles());
            roles.retainAll(COUNTED);
            List<Add> cards = fill(c -> facts.get(c).roles().stream().anyMatch(roles::contains), p.copies()).stream()
                    .map(a -> new Add(a.card(), a.copies(), a.has(), a.vampires(), a.decks(), a.of(), a.usual(), a.reason(), p.card())).toList();
            return new Gap(Kind.UNPLAYABLE, p.card().name(), "Nobody in the crypt can play it: it needs " + p.missing() + ".", p.copies(), 0, 0, cards, p.card());
        }

        /** Cards of a kind that more than a few of the crypt can play, or that the others often play all the same; the most played first. */
        private List<Add> fill(java.util.function.IntPredicate fits, int most) {
            // one or two decks that play a card may have reasons of their own
            double least = Math.max(2, RARE * others.size());
            boolean alone = compared.against() == Against.BUNDLED;
            Set<Integer> known = alone ? bundledUse.keySet() : use.keySet();
            List<Ir.CardProgram> cards = known.stream().filter(facts::containsKey).filter(fits::test)
                    .filter(c -> use.getOrDefault(c, List.of()).size() >= least || alone && everywhere(c) >= SOLD).map(registry::get).toList();
            return playable(cards, true, most).stream().sorted(best()).limit(PER_GAP).toList();
        }

        private Comparator<Add> best() {
            return Comparator.comparingInt(Add::decks).thenComparingInt(a -> everywhere(a.card().id())).reversed().thenComparing(a -> a.card().name());
        }

        // ---- what the others play -------------------------------------------------------------------------------------

        private List<Add> together() {
            if (compared.against() != Against.SIMILAR) {
                return List.of();
            }
            List<Ir.CardProgram> often = new ArrayList<>();
            List<Add> out = new ArrayList<>();
            use.keySet().forEach(c -> {
                Ir.CardProgram p = registry.get(c);
                if (!often(c) || library.containsKey(c) || crypt.containsKey(c)) {
                    return;
                }
                if (!p.traits().crypt()) {
                    often.add(p);
                } else if (grouped(p) && !DeckRules.banned(c)) {
                    add(out, p, -1, DeckRules.LIBRARY_MOST);
                }
            });
            out.addAll(playable(often, false, DeckRules.LIBRARY_MOST));
            return out.stream().sorted(best()).limit(TOGETHER).toList();
        }

        /** Whether the crypt still is of one group or two consecutive ones with it (Rulebook p. 3). */
        private boolean grouped(Ir.CardProgram p) {
            TreeSet<Integer> groups = new TreeSet<>();
            List<Ir.CardProgram> all = new ArrayList<>(analysis.crypt().cards().keySet());
            all.add(p);
            for (Ir.CardProgram c : all) {
                if (c.traits().group() != null && c.traits().group().matches("\\d+")) {
                    groups.add(Integer.valueOf(c.traits().group()));
                }
            }
            return groups.isEmpty() || groups.last() - groups.first() <= 1;
        }

        private boolean often(int card) {
            return compared.against() == Against.SIMILAR && use.getOrDefault(card, List.of()).size() >= Math.max(3, OFTEN * others.size());
        }

        private List<Add> playable(List<Ir.CardProgram> cards, boolean byMany, int most) {
            List<Add> out = new ArrayList<>();
            List<Ir.CardProgram> legal = cards.stream().filter(p -> !DeckRules.banned(p.id())).toList();
            for (CryptFit.Fit f : CryptFit.asPrinted(analysis.crypt().cards(), legal)) {
                int vampires = f.status() == CryptFit.Status.ANYONE ? -1 : analysis.crypt().count(f.players()::containsKey);
                if (vampires == -1 || vampires > 0 && (!byMany || vampires * FEW > analysis.crypt().size() || often(f.card().id()))) {
                    add(out, f.card(), vampires, most);
                }
            }
            return out;
        }

        /** Adds the card unless the deck has as many as is usual, or no copy is free. */
        private void add(List<Add> out, Ir.CardProgram p, int vampires, int most) {
            List<Integer> copies = use.getOrDefault(p.id(), List.of()).stream().sorted().toList();
            int usual = copies.isEmpty() ? 1 : copies.get(copies.size() / 2);
            int has = library.getOrDefault(p.id(), crypt.getOrDefault(p.id(), 0));
            int more = Math.min(usual - has, most);
            if (free != null) {
                more = Math.min(more, free.applyAsInt(p.id()) - has);
            }
            if (more < 1) {
                return;
            }
            Ir.CardProgram goes = out(p, more);
            if (goes == null) {
                more = p.traits().crypt() ? more : Math.min(more, DeckRules.LIBRARY_MOST - librarySize);
            } else {
                more = Math.min(more, p.traits().crypt() ? crypt.get(goes.id()) : library.get(goes.id()));
            }
            List<String> why = new ArrayList<>();
            why.add(compared.against() == Against.BUNDLED && copies.isEmpty() ? "in " + everywhere(p.id()) + " preconstructed decks"
                    : "in " + copies.size() + " of " + others.size() + " decks" + (copies.isEmpty() ? "" : ", usually " + usual));
            if (vampires >= 0) {
                why.add(vampires + " of " + analysis.crypt().size() + " can play it");
            }
            if (has > 0) {
                why.add("this deck has " + has);
            }
            out.add(new Add(p, more, has, vampires, copies.size(), others.size(), usual, String.join("; ", why), goes));
        }

        // ---- what could go out ----------------------------------------------------------------------------------------

        private List<Cut> cuts() {
            if (compared.against() != Against.SIMILAR) {
                return List.of();
            }
            List<Cut> out = new ArrayList<>();
            analysis.cards().forEach(p -> {
                if (!CardRegistry.custom(p.card().id()) && !use.containsKey(p.card().id())) { // nobody else can have a custom one
                    int all = everywhere(p.card().id());
                    out.add(new Cut(p.card(), p.copies(), all, "none of these " + others.size() + " decks plays it; "
                            + (all == 0 ? "no winning deck at all does" : all + " of all " + archive.decks().size() + " winning decks do")));
                }
            });
            out.sort(Comparator.comparingInt(Cut::everywhere).thenComparing(c -> c.card().name()));
            return List.copyOf(out);
        }

        /**
         * The card to go out for one that comes in, for a start: null while there is room; else the one with the most against it, a card
         * nobody can play before one the others don't play. One the deck has many of is what it is about, and stays.
         */
        private Ir.CardProgram out(Ir.CardProgram in, int copies) {
            boolean ofCrypt = in.traits().crypt();
            if (ofCrypt ? analysis.crypt().size() < DeckRules.CRYPT : librarySize < DeckRules.LIBRARY_LEAST) {
                return null;
            }
            Map<Integer, Integer> from = ofCrypt ? crypt : library;
            ToIntFunction<Integer> against = c -> {
                int n = from.get(c);
                double played = use.getOrDefault(c, List.of()).size() / (double) Math.max(1, others.size());
                double score = 1 - played;
                if (n > 4) {
                    score -= 0.15 * (n - 4);
                }
                if (n < copies) {
                    score -= 0.2;
                }
                if (!ofCrypt) {
                    Ir.CardProgram p = registry.get(c);
                    score += unplayable.containsKey(c) ? 2 : 0;
                    score -= facts.get(c).roles().stream().anyMatch(scarce::contains) ? 0.5 : 0;
                    score += p.traits().types().stream().anyMatch(plenty::contains) ? 0.4 : 0;
                    score -= p.traits().types().stream().anyMatch(rare::contains) ? 0.4 : 0;
                    score += p.traits().types().stream().anyMatch(in.traits().types()::contains) ? 0.3 : 0;
                }
                return (int) Math.round(1000 * score);
            };
            // that no other deck plays a custom card says nothing against it
            return from.keySet().stream().filter(c -> c != in.id() && (!CardRegistry.custom(c) || unplayable.containsKey(c))).max(Comparator.comparingInt(against).thenComparing(Comparator.<Integer>reverseOrder()))
                    .map(registry::get).orElse(null);
        }
    }

    /** The part of the first deck's cards that is in the second too. */
    private static double common(Map<Integer, Integer> a, Map<Integer, Integer> b) {
        int size = Math.max(a.values().stream().mapToInt(x -> x).sum(), b.values().stream().mapToInt(x -> x).sum());
        return size == 0 ? 0 : a.entrySet().stream().mapToInt(e -> Math.min(e.getValue(), b.getOrDefault(e.getKey(), 0))).sum() / (double) size;
    }
}
