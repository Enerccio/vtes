package com.github.enerccio.vtes.engine.draft;

import com.github.enerccio.vtes.engine.Rng;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/** Boosters that are printed as many as are wanted: each place of one is filled by chance from its sheet. A card is in a booster once as long as the sheet has others. */
public record Boosters(String name, List<Place> places) implements Product {

    /** @param weight how often the card is on its sheet, against the others there */
    public record Weighted(int card, int weight) {
    }

    /**
     * Places of a booster that are filled in the same way.
     *
     * @param times  so often, {@code in} so many cases, a place is filled from {@code from}, else from {@code otherwise}; the same number for always
     * @param otherwise empty when the place stays empty then
     */
    public record Place(int count, List<Weighted> from, int times, int in, List<Weighted> otherwise) {
        public Place {
            from = List.copyOf(from);
            otherwise = List.copyOf(otherwise);
            if (count < 1 || times < 1 || times > in || from.isEmpty()) {
                throw new IllegalArgumentException("a place of a booster can't be filled");
            }
        }
    }

    public Boosters {
        places = List.copyOf(places);
        if (places.isEmpty()) {
            throw new IllegalArgumentException("a booster without places");
        }
    }

    @Override
    public int size() {
        return places.stream().mapToInt(Place::count).sum();
    }

    @Override
    public int most() {
        return Integer.MAX_VALUE;
    }

    @Override
    public List<List<Integer>> open(int boosters, long seed) {
        Rng seeds = new Rng(seed);
        List<List<Integer>> out = new ArrayList<>();
        for (int i = 0; i < boosters; i++) {
            Rng rng = new Rng(seeds.nextLong());
            List<Integer> booster = new ArrayList<>();
            Set<Integer> there = new HashSet<>();
            for (Place p : places) {
                for (int n = 0; n < p.count(); n++) {
                    List<Weighted> sheet = p.times() == p.in() || rng.nextInt(p.in()) < p.times() ? p.from() : p.otherwise();
                    if (!sheet.isEmpty()) {
                        int card = draw(sheet, there, rng);
                        there.add(card);
                        booster.add(card);
                    }
                }
            }
            out.add(List.copyOf(booster));
        }
        return List.copyOf(out);
    }

    private static int draw(List<Weighted> sheet, Set<Integer> there, Rng rng) {
        List<Weighted> left = sheet.stream().filter(w -> !there.contains(w.card())).toList();
        if (left.isEmpty()) {
            left = sheet;
        }
        int at = rng.nextInt(left.stream().mapToInt(Weighted::weight).sum());
        for (Weighted w : left) {
            at -= w.weight();
            if (at < 0) {
                return w.card();
            }
        }
        throw new IllegalStateException();
    }

    /** That a card is in a booster only once is left out: it changes little. */
    @Override
    public Map<Integer, Double> expected(int boosters) {
        Map<Integer, Double> out = new TreeMap<>();
        for (Place p : places) {
            double chance = (double) p.times() / p.in();
            add(out, p.from(), boosters * p.count() * chance);
            add(out, p.otherwise(), boosters * p.count() * (1 - chance));
        }
        return out;
    }

    private static void add(Map<Integer, Double> out, List<Weighted> sheet, double cards) {
        double all = sheet.stream().mapToInt(Weighted::weight).sum();
        if (cards > 0) {
            sheet.forEach(w -> out.merge(w.card(), cards * w.weight() / all, Double::sum));
        }
    }
}
