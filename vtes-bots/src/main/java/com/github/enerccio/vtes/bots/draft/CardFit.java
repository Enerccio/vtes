package com.github.enerccio.vtes.bots.draft;

import com.github.enerccio.vtes.bots.DeckAnalysis;
import com.github.enerccio.vtes.cards.CardType;
import com.github.enerccio.vtes.cards.DisciplineLevel;
import com.github.enerccio.vtes.dsl.ir.Ir;
import com.github.enerccio.vtes.engine.CardRegistry;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.ToDoubleFunction;

/**
 * What a bot that drafts knows of the cards of a product: how good each is ({@link CardWorth}), and which vampires can use which library cards. It is worked out once for each card
 * and pair and shared by all seats and drafts, on any threads.
 */
public final class CardFit {

    /** What the inferior level of a card is worth, to all of it. */
    static final double LESSER = 0.65;
    /** What a card is worth to a vampire that has to become Anarch for it. */
    static final double LATER = 0.25;

    private final CardRegistry registry;
    private final ToDoubleFunction<Ir.CardProgram> judge;
    private final Map<Integer, Double> worth = new ConcurrentHashMap<>();
    private final Map<Long, Double> uses = new ConcurrentHashMap<>();
    private final Map<Long, Double> alike = new ConcurrentHashMap<>();

    /** @param registry the cards as they are played: with draft effects when these can be used */
    public CardFit(CardRegistry registry) {
        this(registry, CardWorth::of);
    }

    CardFit(CardRegistry registry, ToDoubleFunction<Ir.CardProgram> judge) {
        this.registry = registry;
        this.judge = judge;
    }

    public CardRegistry registry() {
        return registry;
    }

    Ir.CardProgram card(int id) {
        return registry.get(id);
    }

    boolean crypt(int id) {
        return card(id).traits().crypt();
    }

    boolean master(int id) {
        return card(id).traits().types().contains(CardType.MASTER);
    }

    double worth(int id) {
        return worth.computeIfAbsent(id, k -> judge.applyAsDouble(card(k)));
    }

    private static long pair(int a, int b) {
        return ((long) a << 32) | b;
    }

    /** How much of a library card a crypt card can use, 0 to 1. */
    double use(int minion, int library) {
        return uses.computeIfAbsent(pair(minion, library), k -> switch (DeckAnalysis.use(card(minion), card(library))) {
            case NOTHING -> 0.0;
            case LATER -> LATER;
            case LESSER -> LESSER;
            case ALL, ANYONE -> 1.0;
        });
    }

    /** How much two crypt cards have in common: the part of the first one's Disciplines that the other has, a clan counting as one. */
    double alike(int a, int b) {
        return alike.computeIfAbsent(pair(a, b), k -> {
            Ir.Traits x = card(a).traits();
            Ir.Traits y = card(b).traits();
            double all = 1;
            double both = x.clans().stream().anyMatch(y.clans()::contains) ? 1 : 0;
            for (var g : x.disciplines()) {
                for (DisciplineLevel d : g) {
                    all += d.superior() ? 1 : 0.5;
                    both += y.disciplines().stream().flatMap(java.util.List::stream).filter(o -> o.discipline() == d.discipline()).mapToDouble(o -> o.superior() && d.superior() ? 1 : 0.5).max().orElse(0);
                }
            }
            return both / all;
        });
    }
}
