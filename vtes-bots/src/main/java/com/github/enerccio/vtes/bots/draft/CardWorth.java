package com.github.enerccio.vtes.bots.draft;

import com.github.enerccio.vtes.bots.CardRoles;
import com.github.enerccio.vtes.cards.CardType;
import com.github.enerccio.vtes.cards.DisciplineLevel;
import com.github.enerccio.vtes.dsl.ir.Ir;
import com.github.enerccio.vtes.engine.Game;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * How good a card is by itself in limited play, for somebody who can use it: about 1 for an ordinary one. It is what helps the bots: a card that needs a plan is worth more to a person. It is read from the card's script: what the card does ({@link CardRoles}), what
 * it is and what it costs ({@link #features}).
 */
final class CardWorth {

    private static final List<CardType> TYPES = List.of(CardType.MASTER, CardType.ACTION, CardType.POLITICAL_ACTION, CardType.ACTION_MODIFIER, CardType.REACTION, CardType.COMBAT,
            CardType.EQUIPMENT, CardType.ALLY, CardType.RETAINER, CardType.EVENT);

    /** What is looked at, in the order of {@link #features}. */
    static final List<String> FEATURES = names();

    private CardWorth() {
    }

    private static List<String> names() {
        List<String> out = new ArrayList<>();
        out.add("card");
        TYPES.forEach(t -> out.add(t.name()));
        for (CardRoles r : CardRoles.values()) {
            out.add("does " + r);
        }
        out.addAll(List.of("pool", "blood"));
        out.addAll(List.of("vampire", "capacity", "capacity over 7", "capacity under 4", "disciplines", "votes", "ally"));
        for (CardRoles r : CardRoles.values()) {
            out.add("vampire " + r);
        }
        return List.copyOf(out);
    }

    /** A library card's or a crypt card's numbers; those of the other kind are 0. */
    static double[] features(Ir.CardProgram p) {
        double[] f = new double[FEATURES.size()];
        Ir.Traits t = p.traits();
        Set<CardRoles> roles = CardRoles.of(p);
        int at = 0;
        boolean crypt = t.crypt();
        f[at++] = crypt ? 0 : 1;
        for (CardType type : TYPES) {
            f[at++] = !crypt && t.types().contains(type) ? 1 : 0;
        }
        for (CardRoles r : CardRoles.values()) {
            f[at++] = !crypt && roles.contains(r) ? 1 : 0;
        }
        f[at++] = crypt ? 0 : cost(t.poolCost());
        f[at++] = crypt ? 0 : cost(t.bloodCost());
        if (crypt) {
            int capacity = t.capacity() != null ? t.capacity() : t.life() != null ? t.life() : 5;
            f[at++] = 1;
            f[at++] = capacity;
            f[at++] = Math.max(0, capacity - 7);
            f[at++] = Math.max(0, 4 - capacity);
            for (List<DisciplineLevel> g : t.disciplines()) {
                for (DisciplineLevel d : g) {
                    f[at] += d.superior() ? 2 : 1;
                }
            }
            at++;
            f[at++] = t.title() == null ? 0 : Game.titleVotes(t.title());
            f[at++] = t.capacity() == null ? 1 : 0;
            for (CardRoles r : CardRoles.values()) {
                f[at++] = roles.contains(r) ? 1 : 0;
            }
        }
        return f;
    }

    private static int cost(String of) {
        return of == null ? 0 : of.matches("\\d+") ? Integer.parseInt(of) : 1;
    }

    /**
     * What each number counts for, beside 1 for the card itself. They come from what 25,000 decks of cards picked at random from the boosters of the official sets scored in the bots' games
     * (DraftBotsTest.fit): the slopes of a regression, scaled, rounded, and left out where they were within their error.
     * Equipment and political actions count less, because the bots seldom come to them: they bleed first.
     */
    private static final Map<String, Double> COUNTS = Map.ofEntries(Map.entry("ACTION", -0.25), Map.entry("MASTER", -0.15), Map.entry("RETAINER", -0.3), Map.entry("EQUIPMENT", -0.3), Map.entry("POLITICAL_ACTION", -0.1), Map.entry("ALLY", 0.25),
            Map.entry("REACTION", 0.1), Map.entry("COMBAT", -0.15), Map.entry("does POOL", 0.4), Map.entry("does BLEED", 0.5), Map.entry("does PERMANENT", 0.05),
            Map.entry("does CRYPT", 0.1), Map.entry("does STEALTH", -0.1), Map.entry("does INTERCEPT", -0.1), Map.entry("does RUSH", -0.2), Map.entry("pool", -0.12), Map.entry("vampire", 0.75), Map.entry("capacity", -0.15), Map.entry("capacity over 7", 0.05),
            Map.entry("capacity under 4", -0.1), Map.entry("vampire BLEED", 0.45), Map.entry("vampire RUSH", -0.3));

    static double of(Ir.CardProgram p) {
        double[] f = features(p);
        double w = 1;
        for (int i = 0; i < f.length; i++) {
            w += f[i] * COUNTS.getOrDefault(FEATURES.get(i), 0.0);
        }
        return Math.max(0.15, w);
    }
}
