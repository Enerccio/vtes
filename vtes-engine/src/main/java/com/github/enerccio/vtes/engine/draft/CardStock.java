package com.github.enerccio.vtes.engine.draft;

import com.github.enerccio.vtes.cards.CardType;
import com.github.enerccio.vtes.engine.CardRegistry;
import com.github.enerccio.vtes.engine.CardSets;
import com.github.enerccio.vtes.engine.CardSets.Sheet;
import com.github.enerccio.vtes.engine.Rarity;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/** The cards products are made of: those of a registry, and which are in which set and how rare they are there, official sets by their code and custom ones by whatever id they are given. */
public final class CardStock {

    /** By set, its cards with the sheets they are on. */
    private static final Map<String, Map<Integer, List<Sheet>>> OFFICIAL = new HashMap<>();

    static {
        for (CardSets.Official o : CardSets.cards()) {
            CardSets.of(o.id()).forEach(s -> OFFICIAL.computeIfAbsent(s, k -> new TreeMap<>()).put(o.id(), CardSets.sheets(o.id(), s)));
        }
    }

    private final CardRegistry registry;
    private final Map<String, Map<Integer, List<Sheet>>> custom = new HashMap<>();
    private final Map<Integer, Rarity> rarities = new HashMap<>();

    public CardStock(CardRegistry registry) {
        this(registry, Map.of());
    }

    /** @param custom the custom sets by id: their cards with the rarity each has there, null for none */
    public CardStock(CardRegistry registry, Map<String, Map<Integer, Rarity>> custom) {
        this.registry = registry;
        custom.forEach((id, cards) -> {
            Map<Integer, List<Sheet>> of = new LinkedHashMap<>();
            cards.forEach((card, r) -> {
                of.put(card, r == null ? List.of() : List.of(new Sheet(r, "")));
                rarities.put(card, r);
            });
            this.custom.put(id, of);
        });
    }

    public CardRegistry registry() {
        return registry;
    }

    /** Whether there is such a set. */
    public boolean has(String set) {
        return custom.containsKey(set) || OFFICIAL.containsKey(set);
    }

    /** The cards of a set with the sheets they are on there, those without a script too. */
    public Map<Integer, List<Sheet>> set(String set) {
        return custom.containsKey(set) ? custom.get(set) : OFFICIAL.getOrDefault(set, Map.of());
    }

    /** The rarity a card has without a set being named: in its custom set, or in the last official one whose boosters had it; null for none. */
    public Rarity rarity(int card) {
        if (rarities.containsKey(card)) {
            return rarities.get(card);
        }
        for (String s : CardSets.of(card).reversed()) {
            List<Sheet> sheets = CardSets.sheets(card, s);
            if (!sheets.isEmpty()) {
                return sheets.getFirst().rarity();
            }
        }
        return null;
    }

    /** Whether the card can be played, so that it can be opened. */
    public boolean scripted(int card) {
        return registry.find(card).isPresent();
    }

    boolean crypt(int card) {
        return registry.get(card).traits().crypt();
    }

    Set<CardType> types(int card) {
        return Set.copyOf(registry.get(card).traits().types());
    }

    /** Of these, the ones without a script. */
    List<Integer> unscripted(Collection<Integer> cards) {
        return new ArrayList<>(cards.stream().filter(c -> !scripted(c)).sorted().toList());
    }
}
