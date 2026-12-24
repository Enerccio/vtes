package com.github.enerccio.vtes.dsl.compile;

import com.github.enerccio.vtes.cards.CardType;
import com.github.enerccio.vtes.cards.Clans;
import com.github.enerccio.vtes.cards.DisciplineLevel;
import com.github.enerccio.vtes.dsl.CardMarkup;
import com.github.enerccio.vtes.dsl.Diagnostic;
import com.github.enerccio.vtes.dsl.Near;
import com.github.enerccio.vtes.dsl.ast.Ast;
import com.github.enerccio.vtes.dsl.catalog.Catalog;
import com.github.enerccio.vtes.dsl.catalog.Type;
import com.github.enerccio.vtes.dsl.ir.Ir;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * {@code traits { }} → {@link Ir.Traits}. Values are literals or constants only. Which traits a card may have depends on
 * its {@code type}: library, crypt (vampire, imbued), or ally/retainer.
 */
final class TraitCompiler {

    private enum Kind { ANY, LIBRARY, CRYPT, ALLY }

    private enum Value { TYPES, TEXT, STRING, INT, COST, BOOL, CLANS, DISCIPLINES, SECT, TITLE, GROUP, PATH }

    private record Spec(Kind kind, Value value) {
    }

    private static final Map<String, Spec> SPECS = Map.ofEntries(
            Map.entry("type", new Spec(Kind.ANY, Value.TYPES)),
            Map.entry("text", new Spec(Kind.ANY, Value.TEXT)),
            Map.entry("clan", new Spec(Kind.ANY, Value.CLANS)),
            Map.entry("disciplines", new Spec(Kind.ANY, Value.DISCIPLINES)),
            Map.entry("pool_cost", new Spec(Kind.LIBRARY, Value.COST)),
            Map.entry("blood_cost", new Spec(Kind.LIBRARY, Value.COST)),
            Map.entry("conviction_cost", new Spec(Kind.LIBRARY, Value.COST)),
            Map.entry("burn_option", new Spec(Kind.LIBRARY, Value.BOOL)),
            Map.entry("requirement", new Spec(Kind.LIBRARY, Value.STRING)),
            Map.entry("capacity", new Spec(Kind.CRYPT, Value.INT)),
            Map.entry("sect", new Spec(Kind.CRYPT, Value.SECT)),
            Map.entry("title", new Spec(Kind.CRYPT, Value.TITLE)),
            Map.entry("city", new Spec(Kind.CRYPT, Value.STRING)),
            // a Sabbat path (VEKN rulebook 1.1, 6 Vampire Sects): printed on a vampire, or required by a library card
            Map.entry("path", new Spec(Kind.ANY, Value.PATH)),
            Map.entry("group", new Spec(Kind.CRYPT, Value.GROUP)),
            Map.entry("advanced", new Spec(Kind.CRYPT, Value.BOOL)),
            Map.entry("life", new Spec(Kind.ALLY, Value.INT)),
            Map.entry("strength", new Spec(Kind.ALLY, Value.INT)),
            Map.entry("bleed", new Spec(Kind.ALLY, Value.INT)),
            Map.entry("plays_as_capacity", new Spec(Kind.ALLY, Value.INT)));

    private final List<Diagnostic> diagnostics;

    /** Only values that can't be read are errors: not what is missing, unknown or for another type of card. */
    private final boolean valuesOnly;

    TraitCompiler(List<Diagnostic> diagnostics) {
        this(diagnostics, false);
    }

    TraitCompiler(List<Diagnostic> diagnostics, boolean valuesOnly) {
        this.diagnostics = diagnostics;
        this.valuesOnly = valuesOnly;
    }

    private void error(Ast.Pos pos, String message) {
        diagnostics.add(Diagnostic.error(pos, message));
    }

    Ir.Traits compile(Ast.CardDecl decl) {
        List<Ast.Trait> traits = new ArrayList<>();
        int blocks = 0;
        for (Ast.Member m : decl.members()) {
            if (m instanceof Ast.Traits t) {
                blocks++;
                traits.addAll(t.traits());
            }
        }
        if (blocks != 1) {
            error(decl.pos(), blocks == 0 ? "the card needs a traits block (at least its type and text)" : "traits given more than once");
        }
        Set<String> seen = new HashSet<>();
        List<CardType> types = List.of();
        for (Ast.Trait t : traits) {
            if (t.name().equals("type")) {
                types = types(t);
            }
        }
        boolean crypt = types.stream().anyMatch(CardType::crypt);
        boolean ally = types.contains(CardType.ALLY) || types.contains(CardType.RETAINER);

        String text = null, pool = null, blood = null, conviction = null, requirement = null, sect = null, title = null,
                city = null, group = null, path = null;
        boolean burn = false, advanced = false;
        List<String> clans = List.of();
        List<List<DisciplineLevel>> disciplines = List.of();
        Integer capacity = null, life = null, strength = null, bleed = null, playsAs = null;
        for (Ast.Trait t : traits) {
            Spec spec = SPECS.get(t.name());
            if (spec == null) {
                if (valuesOnly) {
                    continue;
                }
                error(t.pos(), "unknown trait '" + t.name() + "'" + Near.question(t.name(), SPECS.keySet()) + " (known: " + String.join(", ", new java.util.TreeSet<>(SPECS.keySet())) + ")");
                continue;
            }
            if (!seen.add(t.name())) {
                error(t.pos(), "trait '" + t.name() + "' given twice");
            }
            boolean fits = switch (spec.kind()) {
                case ANY -> true;
                case LIBRARY -> !crypt;
                case CRYPT -> crypt;
                case ALLY -> ally;
            };
            if (!fits && !valuesOnly) {
                error(t.pos(), "trait '" + t.name() + "' is for " + spec.kind().name().toLowerCase(java.util.Locale.ROOT) + " cards");
            }
            switch (t.name()) {
                case "type" -> {
                }
                case "text" -> text = string(t);
                case "pool_cost" -> pool = cost(t);
                case "blood_cost" -> blood = cost(t);
                case "conviction_cost" -> conviction = cost(t);
                case "burn_option" -> burn = bool(t);
                case "requirement" -> requirement = string(t);
                case "clan" -> clans = clans(t, crypt);
                // an ally's are the requirement too, never Disciplines it has: "[obl] or [tha]" (Freakish Conglomeration)
                case "disciplines" -> disciplines = disciplines(t, !crypt);
                case "capacity" -> capacity = integer(t);
                case "sect" -> sect = constant(t, Type.SECT);
                case "title" -> title = constant(t, Type.TITLE);
                case "city" -> city = string(t);
                case "path" -> path = path(t);
                case "group" -> group = group(t);
                case "advanced" -> advanced = bool(t);
                case "life" -> life = integer(t);
                case "strength" -> strength = integer(t);
                case "bleed" -> bleed = integer(t);
                case "plays_as_capacity" -> playsAs = integer(t);
                default -> throw new IllegalStateException(t.name());
            }
        }
        if (blocks > 0 && !valuesOnly) {
            if (types.isEmpty()) {
                error(decl.pos(), "traits: 'type' is missing");
            }
            if (text == null) {
                error(decl.pos(), "traits: 'text' is missing");
            }
            if (crypt && capacity == null) {
                error(decl.pos(), "traits: a crypt card needs 'capacity'");
            }
            if (crypt && clans.isEmpty()) {
                error(decl.pos(), "traits: a crypt card needs 'clan'");
            }
        }
        String written = text == null ? "" : text;
        String plain = CardMarkup.plain(written);
        return new Ir.Traits(types, plain, pool, blood, conviction, burn, clans, disciplines, requirement,
                capacity, sect, title, city, group, advanced, life, strength, bleed, playsAs, path, plain.equals(written) ? null : written);
    }

    // ---- value kinds --------------------------------------------------------------------------------------------

    private List<CardType> types(Ast.Trait t) {
        if (t.brackets() == null || t.brackets().size() != 1) {
            error(t.pos(), "type: card types in brackets side by side, e.g. [ACTION MODIFIER] [COMBAT]");
            return List.of();
        }
        List<CardType> out = new ArrayList<>();
        for (String s : t.brackets().getFirst()) {
            CardType.find(s).ifPresentOrElse(out::add, () -> error(t.pos(), "[" + s + "] is not a card type"));
        }
        if (out.stream().anyMatch(CardType::crypt) && out.size() > 1) {
            error(t.pos(), "a crypt card has one type");
        }
        return List.copyOf(out);
    }

    private List<List<DisciplineLevel>> disciplines(Ast.Trait t, boolean alternativesAllowed) {
        if (t.values() != null && t.values().size() == 1 && t.values().getFirst() instanceof Ast.Name n && n.name().equals("none")) {
            return List.of();
        }
        if (t.brackets() == null) {
            error(t.pos(), "disciplines: discipline levels in brackets, e.g. [aus] [DOM], or none");
            return List.of();
        }
        if (!alternativesAllowed && t.brackets().size() > 1) {
            error(t.pos(), "disciplines: alternatives (commas) are only for a library card's requirement");
        }
        List<List<DisciplineLevel>> out = new ArrayList<>();
        for (List<String> group : t.brackets()) {
            List<DisciplineLevel> levels = new ArrayList<>();
            Set<Object> seen = new HashSet<>();
            for (String s : group) {
                var level = DisciplineLevel.parse(s);
                if (level.isEmpty()) {
                    error(t.pos(), "[" + s + "] is not a discipline level");
                } else if (!seen.add(level.get().discipline())) {
                    error(t.pos(), "discipline " + level.get().discipline() + " given twice");
                } else {
                    levels.add(level.get());
                }
            }
            out.add(List.copyOf(levels));
        }
        return List.copyOf(out);
    }

    private Ast.Expr single(Ast.Trait t) {
        if (t.values() == null || t.values().size() != 1) {
            error(t.pos(), "trait '" + t.name() + "' takes one value");
            return null;
        }
        return t.values().getFirst();
    }

    private String string(Ast.Trait t) {
        if (single(t) instanceof Ast.StrLit s) {
            return s.value();
        }
        error(t.pos(), "trait '" + t.name() + "' takes a string");
        return null;
    }

    private Integer integer(Ast.Trait t) {
        Ast.Expr e = single(t);
        if (e instanceof Ast.IntLit i) {
            return i.value();
        }
        if (e instanceof Ast.Unary u && u.op().equals("-") && u.operand() instanceof Ast.IntLit i) {
            return -i.value();
        }
        error(t.pos(), "trait '" + t.name() + "' takes a number");
        return null;
    }

    private boolean bool(Ast.Trait t) {
        if (single(t) instanceof Ast.BoolLit b) {
            return b.value();
        }
        error(t.pos(), "trait '" + t.name() + "' takes true or false");
        return false;
    }

    /** A number or X. */
    private String cost(Ast.Trait t) {
        Ast.Expr e = single(t);
        if (e instanceof Ast.IntLit i) {
            return Integer.toString(i.value());
        }
        if (e instanceof Ast.Name n && n.name().equals("X")) {
            return "X";
        }
        error(t.pos(), "trait '" + t.name() + "' takes a number or X");
        return null;
    }

    private String group(Ast.Trait t) {
        Ast.Expr e = single(t);
        if (e instanceof Ast.IntLit i) {
            return Integer.toString(i.value());
        }
        if (e instanceof Ast.Name n && n.name().equals("ANY")) {
            return "ANY";
        }
        error(t.pos(), "group takes a number or ANY");
        return null;
    }

    /** A Sabbat path, as the CSV names it ("Caine", "Death and the Soul"). */
    private String path(Ast.Trait t) {
        String s = string(t);
        if (s != null && !Catalog.PATHS.contains(s)) {
            error(t.pos(), "path: one of " + Catalog.PATHS);
            return null;
        }
        return s;
    }

    private String constant(Ast.Trait t, Type type) {
        if (single(t) instanceof Ast.Name n) {
            var c = Catalog.constant(n.name());
            if (c.isPresent() && c.get().type() == type) {
                return (String) c.get().value();
            }
        }
        error(t.pos(), "trait '" + t.name() + "' takes a " + type + " name");
        return null;
    }

    private List<String> clans(Ast.Trait t, boolean crypt) {
        if (t.values() == null) {
            error(t.pos(), "clan takes clan names");
            return List.of();
        }
        if (crypt && t.values().size() != 1) {
            error(t.pos(), "a crypt card has one clan");
        }
        List<String> out = new ArrayList<>();
        for (Ast.Expr e : t.values()) {
            String clan = e instanceof Ast.Name n ? Clans.canonical(n.name()).orElse(null) : null;
            if (clan == null) {
                error(e.pos(), "clan: not a clan name");
            } else {
                out.add(clan);
            }
        }
        return List.copyOf(out);
    }
}
