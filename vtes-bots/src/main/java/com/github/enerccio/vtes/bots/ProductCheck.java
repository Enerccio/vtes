package com.github.enerccio.vtes.bots;

import com.github.enerccio.vtes.cards.Discipline;
import com.github.enerccio.vtes.dsl.ir.Ir;
import com.github.enerccio.vtes.engine.CardRegistry;
import com.github.enerccio.vtes.engine.Deck;
import com.github.enerccio.vtes.engine.DeckList;
import com.github.enerccio.vtes.engine.draft.LimitedRules;
import com.github.enerccio.vtes.engine.draft.Product;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Predicate;

/**
 * What can be said of a product for a draft before anybody opens it: whether it has cards enough for a table, how much crypt there is, and which
 * cards go together. Numbers of copies are what is to be expected at the table.
 *
 * @param needed  how many boosters the table opens
 * @param most    how many can be opened, no limit for boosters by slots
 * @param rules   the least numbers of a deck
 * @param crypt   the crypt cards there are for each player
 * @param library the same of the library
 * @param seen    about how many crypt cards pass through a player's hands
 * @param clans   the clans of the crypt and those that library cards ask for, the most vampires first
 * @param disciplines the same of the Disciplines
 * @param nobody  library cards that nobody in the product can use as printed
 * @param warnings what is wrong, for people
 */
public record ProductCheck(int seats, int each, int needed, int most, LimitedRules rules, double crypt, double library, double seen,
                           List<Use> clans, List<Use> disciplines, List<Nobody> nobody, List<String> warnings) {

    /**
     * A clan or Discipline.
     *
     * @param crypt   crypt cards that have it, at the table; {@code library} the cards that ask for it or have a use for it
     * @param different how many different library cards these are
     */
    public record Use(String name, double crypt, double library, int different) {
    }

    /**
     * @param missing what is asked for ("prince or justicar")
     * @param helpers cards of the product that may give it to somebody
     */
    public record Nobody(Ir.CardProgram card, String missing, List<String> helpers) {
    }

    /**
     * @param each  boosters for each player
     * @param draft whether draft effects count as uses of a card
     */
    public static ProductCheck of(Product product, CardRegistry registry, int seats, int each, boolean draft) {
        CardRegistry cards = draft ? registry.withDraft() : registry;
        int needed = seats * each;
        int opened = Math.min(needed, product.most());
        Map<Ir.CardProgram, Double> crypt = new TreeMap<>(Comparator.comparingInt(Ir.CardProgram::id));
        Map<Ir.CardProgram, Double> library = new TreeMap<>(Comparator.comparingInt(Ir.CardProgram::id));
        product.expected(opened).forEach((id, n) -> {
            Ir.CardProgram p = cards.get(id);
            (p.traits().crypt() ? crypt : library).put(p, n);
        });
        double ofCrypt = sum(crypt, p -> true);
        double ofLibrary = sum(library, p -> true);
        LimitedRules rules = LimitedRules.of(each * product.size());
        int inHand = 0; // of the cards of one round
        for (int i = 0; i < Math.min(seats, product.size()); i++) {
            inHand += product.size() - i;
        }
        double seen = ofCrypt + ofLibrary == 0 ? 0 : inHand * each * ofCrypt / (ofCrypt + ofLibrary);
        List<Nobody> nobody = new ArrayList<>();
        if (!crypt.isEmpty()) {
            Deck all = new Deck("", crypt.keySet().stream().map(Ir.CardProgram::id).toList(), library.keySet().stream().map(Ir.CardProgram::id).toList());
            // whoever drafts such a card would have to draft the one that helps as well; Anarch is what every vampire may become
            DeckAnalysis.of(all, cards).cards().stream().filter(p -> p.who() == DeckAnalysis.Who.NOBODY || p.who() == DeckAnalysis.Who.HELPED && !p.helpers().contains(CryptFit.BECOMING_ANARCH))
                    .forEach(p -> nobody.add(new Nobody(p.card(), p.missing(), p.helpers())));
        }
        List<String> warnings = new ArrayList<>();
        if (opened < needed) {
            warnings.add("There are cards for " + product.most() + " boosters; " + seats + " players with " + each + " each need " + needed + ".");
        } else {
            few(warnings, ofCrypt / seats, rules.crypt(), "crypt");
            few(warnings, ofLibrary / seats, rules.library(), "library");
        }
        return new ProductCheck(seats, each, needed, product.most(), rules, ofCrypt / seats, ofLibrary / seats, seen, clans(crypt, library), disciplines(crypt, library),
                List.copyOf(nobody), List.copyOf(warnings));
    }

    private static void few(List<String> warnings, double there, int least, String what) {
        if (there < least) {
            warnings.add(String.format(Locale.ROOT, "There are about %.1f %s cards for each player, and a deck needs at least %d.", there, what, least));
        }
    }

    private static double sum(Map<Ir.CardProgram, Double> cards, Predicate<Ir.CardProgram> which) {
        return cards.entrySet().stream().filter(e -> which.test(e.getKey())).mapToDouble(Map.Entry::getValue).sum();
    }

    private static List<Use> clans(Map<Ir.CardProgram, Double> crypt, Map<Ir.CardProgram, Double> library) {
        Set<String> all = new java.util.TreeSet<>();
        crypt.keySet().forEach(p -> all.addAll(names(p)));
        library.keySet().forEach(p -> all.addAll(names(p)));
        return uses(all.stream().map(c -> use(c, crypt, library, p -> names(p).contains(c))).toList());
    }

    private static List<String> names(Ir.CardProgram p) {
        return p.traits().clans().isEmpty() ? List.of() : List.of(DeckList.clan(p).split("/"));
    }

    private static List<Use> disciplines(Map<Ir.CardProgram, Double> crypt, Map<Ir.CardProgram, Double> library) {
        return uses(EnumSet.allOf(Discipline.class).stream().map(d -> use(d.names().getLast(), crypt, library, p -> disciplines(p).contains(d)))
                .filter(u -> u.crypt() > 0 || u.library() > 0).toList());
    }

    /** Those of a crypt card, or that a library card has a use for. */
    private static Set<Discipline> disciplines(Ir.CardProgram p) {
        Set<Discipline> out = EnumSet.noneOf(Discipline.class);
        p.traits().disciplines().forEach(g -> g.forEach(d -> out.add(d.discipline())));
        if (!p.traits().crypt()) {
            p.modes().forEach(m -> m.selector().disciplines().forEach(d -> out.add(d.discipline())));
        }
        return out;
    }

    private static Use use(String name, Map<Ir.CardProgram, Double> crypt, Map<Ir.CardProgram, Double> library, Predicate<Ir.CardProgram> has) {
        return new Use(name, sum(crypt, has), sum(library, has), (int) library.keySet().stream().filter(has).count());
    }

    private static List<Use> uses(List<Use> all) {
        return all.stream().sorted(Comparator.comparingDouble(Use::crypt).thenComparingDouble(Use::library).reversed().thenComparing(Use::name)).toList();
    }
}
