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
    private final List<Ir.CardProgram> cards;
    private final Map<Integer, Ir.CardProgram> byId = new HashMap<>();
    private final Map<String, List<Ir.CardProgram>> byName = new HashMap<>();
    private final CardNames names;

    public CardRegistry(Ir.ScriptSet scripts) {
        this.scripts = scripts;
        List<Ir.CardProgram> all = new java.util.ArrayList<>();
        for (Ir.CardProgram p0 : scripts.cards()) {
            Ir.CardProgram p = p0.tags().contains("combine_modes") ? combined(p0) : p0;
            all.add(p);
            byId.put(p.id(), p);
            byName.computeIfAbsent(p.name(), k -> new java.util.ArrayList<>()).add(p);
        }
        cards = List.copyOf(all);
        names = new CardNames(this);
    }

    /** The cards by name as deck lists write them. */
    public CardNames names() {
        return names;
    }

    /**
     * "More than one Discipline can be used to play this card" (Illegalism, tag {@code combine_modes}): each set of two
     * or more of its modes is a mode of its own, after the card's own, requiring every Discipline it uses (G00086) and
     * doing all of their effects, in the card's order: one action, its modifiers together.
     */
    static Ir.CardProgram combined(Ir.CardProgram p) {
        List<Ir.ModeProgram> modes = new java.util.ArrayList<>(p.modes());
        int n = p.modes().size();
        for (int mask = 1; mask < (1 << n); mask++) {
            if (Integer.bitCount(mask) < 2) {
                continue;
            }
            List<Ir.ModeProgram> parts = new java.util.ArrayList<>();
            for (int i = 0; i < n; i++) {
                if ((mask & (1 << i)) != 0) {
                    parts.add(p.modes().get(i));
                }
            }
            modes.add(merge(parts));
        }
        return new Ir.CardProgram(p.id(), p.name(), p.file(), p.version(), p.traits(), p.tags(), List.copyOf(modes),
                p.nativeId(), p.rulings());
    }

    private static Ir.ModeProgram merge(List<Ir.ModeProgram> parts) {
        Ir.ModeProgram first = parts.getFirst();
        List<com.github.enerccio.vtes.cards.DisciplineLevel> disciplines = new java.util.ArrayList<>();
        List<String> tags = new java.util.ArrayList<>();
        List<Ir.Target> targets = new java.util.ArrayList<>();
        List<Ir.Effect> costs = new java.util.ArrayList<>();
        List<Ir.Effect> effects = new java.util.ArrayList<>();
        List<Ir.Effect> modifiers = new java.util.ArrayList<>();
        for (Ir.ModeProgram m : parts) {
            disciplines.addAll(m.selector().disciplines());
            m.tags().stream().filter(t -> !tags.contains(t)).forEach(tags::add);
            Ir.Play play = m.play();
            for (Ir.Target t : play.targets()) {
                if (targets.stream().noneMatch(o -> o.name().equals(t.name()))) {
                    targets.add(t);
                }
            }
            if (play.cost() != null) {
                costs.add(play.cost());
            }
            if (play.effect() != null) {
                effects.add(play.effect());
            }
            if (play.act() != null && play.act().modifiers() != null) {
                modifiers.add(play.act().modifiers());
            }
        }
        Ir.Play f = first.play();
        Ir.Act act = f.act() == null ? null
                : new Ir.Act(f.act().kind(), f.act().directed(), f.act().at(), modifiers.isEmpty() ? null : new Ir.Seq(List.copyOf(modifiers)));
        Ir.Play play = new Ir.Play(f.when(), f.condition(), f.requires(), List.copyOf(targets),
                costs.isEmpty() ? null : new Ir.Seq(List.copyOf(costs)), effects.isEmpty() ? null : new Ir.Seq(List.copyOf(effects)),
                act, f.terms(), f.passes(), f.replaceUntil(), f.limits());
        Ir.Selector sel = new Ir.Selector(List.copyOf(disciplines), first.selector().type(), null);
        return new Ir.ModeProgram(sel, List.copyOf(tags), play, first.statics(), first.triggers(), first.abilities(),
                first.strikes(), first.holdingLimit());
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
        return cards;
    }

    public Optional<Ir.CardProgram> find(int id) {
        return Optional.ofNullable(byId.get(id));
    }

    static boolean is(Ir.CardProgram p, CardType t) {
        return p.traits().types().contains(t);
    }
}
