package com.github.enerccio.vtes.engine;

import com.github.enerccio.vtes.dsl.ir.Ir;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BinaryOperator;
import java.util.function.Function;

/**
 * What is worked out once from a card's program and kept for every game of the server: by the card's id and its script's
 * version, since a custom card has another script in another game. Custom cards change as they are written, so their entries
 * are dropped when there are many.
 */
public final class ProgramCache<V> {

    /** The official cards' ids are below: the test table's stand-ins ({@code CardCheck}) are made of custom cards, and change with them. */
    private static final int STAND_INS = 900_000;
    /** Custom cards' entries kept at most. */
    static final int CUSTOM_ENTRIES = 1_000;

    private record Key(int id, String version, int otherId, String otherVersion) {
    }

    private final Map<Key, V> official = new ConcurrentHashMap<>();
    private final Map<Key, V> custom = new ConcurrentHashMap<>();

    public V get(Ir.CardProgram p, Function<Ir.CardProgram, V> compute) {
        return get(new Key(p.id(), p.version(), 0, null), p.id() >= STAND_INS, () -> compute.apply(p));
    }

    /** What two cards make together (a merged vampire). */
    static Ir.CardProgram get(ProgramCache<Ir.CardProgram> cache, Ir.CardProgram a, Ir.CardProgram b, BinaryOperator<Ir.CardProgram> compute) {
        return cache.get(new Key(a.id(), a.version(), b.id(), b.version()), a.id() >= STAND_INS || b.id() >= STAND_INS,
                () -> compute.apply(a, b));
    }

    private V get(Key key, boolean isCustom, java.util.function.Supplier<V> compute) {
        Map<Key, V> map = isCustom ? custom : official;
        V v = map.get(key);
        if (v == null) {
            if (isCustom && custom.size() >= CUSTOM_ENTRIES) {
                custom.clear();
            }
            v = compute.get();
            V before = map.putIfAbsent(key, v);
            v = before == null ? v : before;
        }
        return v;
    }

    int size() {
        return official.size() + custom.size();
    }
}
