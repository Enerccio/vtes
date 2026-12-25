package com.github.enerccio.vtes.bots.draft;

import com.github.enerccio.vtes.engine.Rng;
import com.github.enerccio.vtes.engine.draft.LimitedRules;

import java.util.Collection;
import java.util.List;
import java.util.Map;

/**
 * A computer player's picks in a draft. At first it takes what is good by itself and can be used by many of the vampires there are in the product; the more vampires it holds, the
 * more a card counts by who of them can use it, those most of all that fit the rest of what it holds. It sees to it that it gets vampires enough, and not many more. A pick depends on nothing but
 * what the seat holds and sees and on the {@code taste}, so a draft carried on goes on in the same way.
 */
public final class Drafter {

    /** How many vampires the outlook of the product as a whole weighs as much as. */
    private static final double OUTLOOK = 2.5;
    /** Vampires it wants beyond the least number of a crypt: to choose from. */
    private static final int SPARE = 4;

    private final CardFit fit;
    private final LimitedRules rules;
    private final Map<Integer, Double> crypt;
    private final double vampires;
    private final int cards;
    /** By library card, how much of it the crypt cards of the product can use on average. */
    private final Map<Integer, Double> outlook = new java.util.concurrent.ConcurrentHashMap<>();

    /**
     * @param expected the cards of the product by how many of them are to be expected
     * @param cards    how many each player gets
     */
    public Drafter(CardFit fit, Map<Integer, Double> expected, int cards) {
        this.fit = fit;
        this.cards = cards;
        this.rules = LimitedRules.of(cards);
        this.crypt = new java.util.TreeMap<>();
        expected.forEach((c, n) -> {
            if (fit.crypt(c)) {
                crypt.put(c, n);
            }
        });
        this.vampires = crypt.values().stream().mapToDouble(n -> n).sum();
    }

    private double outlook(int library) {
        return outlook.computeIfAbsent(library, c -> vampires == 0 ? 1 : crypt.entrySet().stream().mapToDouble(e -> e.getValue() * fit.use(e.getKey(), c)).sum() / vampires);
    }

    /**
     * Which card the seat takes.
     *
     * @param held  what it has taken so far
     * @param pack  what it can take
     * @param noise 0 for the best by its judgement; the higher, the more it goes by its fancy. At 1 a card half as good is taken nearly as often
     * @param taste makes the fancy of this seat
     */
    public int pick(Collection<Integer> held, List<Integer> pack, double noise, long taste) {
        Rng rng = new Rng(taste * 1_000_003 + held.size());
        List<Integer> mine = held.stream().filter(fit::crypt).toList();
        List<Integer> library = held.stream().filter(c -> !fit.crypt(c)).toList();
        double[] core = core(fit, mine, library);
        int left = Math.max(1, cards - held.size());
        boolean only = mine.size() + left <= rules.crypt();
        int best = pack.getFirst();
        double most = Double.NEGATIVE_INFINITY;
        for (int c : pack.stream().distinct().toList()) {
            double w = fit.crypt(c) ? vampire(c, mine, core, library) + (only ? 100 : 0) : card(c, mine, core, library);
            w *= Math.exp(noise * gauss(rng));
            if (w > most) {
                most = w;
                best = c;
            }
        }
        return best;
    }

    /** What a player with a fancy thinks of a card when building the deck: so that every card is in a deck now and then. */
    double fancied(int card, double noise, long taste) {
        return fit.worth(card) * Math.exp(noise * gauss(new Rng(taste * 1_000_003 + card)));
    }

    private static double gauss(Rng rng) {
        double sum = 0;
        for (int i = 0; i < 6; i++) {
            sum += rng.nextInt(1_000_000) / 1_000_000.0;
        }
        return (sum - 3) * Math.sqrt(2);
    }

    /** How much each of the vampires counts: those that fit the others and the library cards held count most. */
    static double[] core(CardFit fit, List<Integer> crypt, List<Integer> library) {
        double[] out = new double[crypt.size()];
        double most = 0;
        for (int i = 0; i < out.length; i++) {
            double sum = 1;
            for (int j = 0; j < out.length; j++) {
                sum += i == j ? 0 : fit.alike(crypt.get(i), crypt.get(j));
            }
            for (int c : library) {
                sum += 0.7 * fit.worth(c) * fit.use(crypt.get(i), c);
            }
            out[i] = sum;
            most = Math.max(most, sum);
        }
        for (int i = 0; i < out.length; i++) {
            out[i] = Math.pow(out[i] / most, 3);
        }
        return out;
    }

    private double card(int c, List<Integer> mine, double[] core, List<Integer> library) {
        double all = OUTLOOK;
        double use = OUTLOOK * outlook(c);
        for (int i = 0; i < core.length; i++) {
            all += core[i];
            use += core[i] * fit.use(mine.get(i), c);
        }
        double w = fit.worth(c) * DeckMaker.played(use / all);
        if (fit.master(c) && library.stream().filter(fit::master).count() >= DeckMaker.masters(rules.library())) {
            w *= 0.5;
        }
        return w;
    }

    private double vampire(int v, List<Integer> mine, double[] core, List<Integer> library) {
        double w = fit.worth(v) * (mine.contains(v) ? 0.6 : 1);
        double all = OUTLOOK;
        double use = OUTLOOK * 0.4;
        for (int i = 0; i < core.length; i++) {
            all += core[i];
            use += core[i] * fit.alike(v, mine.get(i));
        }
        double of = OUTLOOK;
        double can = OUTLOOK * 0.5;
        for (int c : library) {
            double x = fit.worth(c);
            of += x;
            can += x * fit.use(v, c);
        }
        w *= 0.35 + 0.65 * use / all + 0.65 * can / of;
        double want = rules.crypt() + SPARE;
        double due = want * (cards - Math.max(1, cards - mine.size() - library.size())) / cards; // had they come evenly
        double short_ = (due - mine.size()) / want;
        return w * (mine.size() >= want ? 0.5 : Math.clamp(1 + 1.2 * short_, 0.6, 1.8));
    }
}
