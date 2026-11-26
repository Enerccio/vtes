package com.github.enerccio.vtes.engine;

import com.github.enerccio.vtes.cards.CardType;
import com.github.enerccio.vtes.dsl.ir.Ir;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * The compiled card scripts, by id and name: the engine's only card source (it never reads the CSVs or images).
 * Immutable and shared between game copies.
 */
public final class CardRegistry {

    private final Ir.ScriptSet scripts;
    private final Map<Integer, Ir.CardProgram> byId = new HashMap<>();
    private final Map<String, List<Ir.CardProgram>> byName = new HashMap<>();

    public CardRegistry(Ir.ScriptSet scripts) {
        this.scripts = scripts;
        for (Ir.CardProgram p : scripts.cards()) {
            byId.put(p.id(), p);
            byName.computeIfAbsent(p.name(), k -> new java.util.ArrayList<>()).add(p);
        }
    }

    public String version() {
        return scripts.version();
    }

    public Ir.CardProgram get(int id) {
        Ir.CardProgram p = byId.get(id);
        if (p == null) {
            throw new IllegalArgumentException("card " + id + " has no script");
        }
        return p;
    }

    /** The one script with this name; fails when none or several (advanced and base vampires share a name). */
    public Ir.CardProgram byName(String name) {
        List<Ir.CardProgram> all = byName.getOrDefault(name, List.of());
        if (all.size() != 1) {
            throw new IllegalArgumentException(all.isEmpty() ? "no script named " + name : "several scripts named " + name);
        }
        return all.getFirst();
    }

    /** Every scripted card, in the script set's order. */
    public List<Ir.CardProgram> cards() {
        return scripts.cards();
    }

    public Optional<Ir.CardProgram> find(int id) {
        return Optional.ofNullable(byId.get(id));
    }

    static boolean is(Ir.CardProgram p, CardType t) {
        return p.traits().types().contains(t);
    }
}
