package com.github.enerccio.vtes.bots.llm;

import com.github.enerccio.vtes.cards.CardType;
import com.github.enerccio.vtes.dsl.catalog.Primitive;
import com.github.enerccio.vtes.dsl.ir.Ir;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * A card for a model to read (docs/llm-player-prompt.md): its data and exact text, then how the engine plays it, written
 * from the compiled script, so it can't disagree with the game. When the card is offered, its modes, costs, targets,
 * limits and lasting effects are lines in words; the effects themselves are the script's calls in a short notation
 * ({@code gain blood(this minion, 1)}). {@link #glossary} adds the catalog's own explanation of the calls a card uses.
 */
public final class CardRules {

    private CardRules() {
    }

    /** Name, type, cost, requirements and the exact text. */
    public static String card(Ir.CardProgram p) {
        Ir.Traits t = p.traits();
        StringBuilder b = new StringBuilder(p.name()).append(" (")
                .append(t.types().stream().map(x -> words(x.name())).collect(Collectors.joining("/")));
        if (t.capacity() != null) {
            b.append(", capacity ").append(t.capacity());
        }
        if (t.group() != null) {
            b.append(", group ").append(t.group());
        }
        if (t.advanced()) {
            b.append(", advanced");
        }
        if (!t.clans().isEmpty()) {
            b.append(", ").append(String.join(" or ", t.clans()));
        }
        if (!t.disciplines().isEmpty()) {
            b.append(", ").append(t.disciplines().stream().map(g -> g.stream().map(Object::toString)
                    .collect(Collectors.joining(t.crypt() ? " " : " and "))).collect(Collectors.joining(" or ")));
        }
        if (t.title() != null) {
            b.append(", ").append(t.title());
        }
        if (t.poolCost() != null) {
            b.append(", costs ").append(t.poolCost()).append(" pool");
        }
        if (t.bloodCost() != null) {
            b.append(", costs ").append(t.bloodCost()).append(" blood");
        }
        if (t.convictionCost() != null) {
            b.append(", costs ").append(t.convictionCost()).append(" conviction");
        }
        if (t.life() != null) {
            b.append(", ").append(t.life()).append(" life");
        }
        if (t.strength() != null) {
            b.append(", strength ").append(t.strength());
        }
        if (t.bleed() != null) {
            b.append(", bleed ").append(t.bleed());
        }
        return b.append("): ").append(t.text().replaceAll("\\s*\\n\\s*", " / ")).toString();
    }

    /** How the engine plays the card, one line an item; empty for a card with nothing to say (a plain vampire). */
    public static List<String> engine(Ir.CardProgram p) {
        List<String> out = new ArrayList<>();
        if (p.nativeId() != null) {
            out.add("played by its own code: see the text");
        }
        boolean several = p.modes().size() > 1;
        for (Ir.ModeProgram m : p.modes()) {
            String name = mode(m.selector());
            String at = name.isEmpty() ? several ? "basic: " : "" : name + ": ";
            for (String line : mode(m)) {
                out.add(at + line);
            }
        }
        return List.copyOf(out);
    }

    /** What the calls a card uses mean, from the catalog. */
    public static Map<String, String> glossary(Ir.CardProgram p) {
        Map<String, String> out = new LinkedHashMap<>();
        Walk w = new Walk(out);
        for (Ir.ModeProgram m : p.modes()) {
            w.play(m.play());
            m.statics().forEach(s -> w.effect(s.body()));
            m.triggers().forEach(t -> w.effect(t.body()));
            m.abilities().forEach(w::ability);
            for (Ir.Strike s : m.strikes()) {
                w.play(s.play());
                s.abilities().forEach(w::ability);
            }
        }
        return out;
    }

    private static String mode(Ir.Selector s) {
        List<String> parts = new ArrayList<>();
        if (!s.disciplines().isEmpty()) {
            parts.add(s.disciplines().stream().map(Object::toString).collect(Collectors.joining()));
        }
        if (s.type() != null) {
            parts.add("as " + words(s.type().name()));
        }
        if (s.label() != null) {
            parts.add('"' + s.label() + '"');
        }
        return String.join(" ", parts);
    }

    private static List<String> mode(Ir.ModeProgram m) {
        List<String> out = new ArrayList<>(play(m.play()));
        for (Ir.StaticEffect s : m.statics()) {
            out.add("while in play" + (s.during() == null ? "" : ", during " + timing(s.during())) + condition(s.condition())
                    + ": " + effect(s.body()));
        }
        for (Ir.Trigger t : m.triggers()) {
            out.add("on " + timing(t.on()) + condition(t.condition()) + ": " + effect(t.body()));
        }
        for (Ir.Ability a : m.abilities()) {
            out.add(ability(a));
        }
        for (Ir.Strike s : m.strikes()) {
            out.add("strike" + (s.label() == null ? "" : " \"" + s.label() + '"') + (s.range() == null ? "" : ", " + s.range())
                    + ": " + String.join("; ", play(s.play())));
            s.abilities().forEach(a -> out.add("with that strike, " + ability(a)));
        }
        if (m.holdingLimit() != null) {
            out.add("a minion may have only " + m.holdingLimit().count() + (m.holdingLimit().tag() == null ? " of these"
                    : " " + words(m.holdingLimit().tag())));
        }
        return out;
    }

    private static String ability(Ir.Ability a) {
        return "ability" + (a.label() == null ? "" : " \"" + a.label() + '"') + (a.by() == null ? "" : ", used by " + expr(a.by()))
                + ": " + String.join("; ", java.util.stream.Stream.concat(play(a.play()).stream(),
                a.statics().stream().map(s -> effect(s.body()))).toList());
    }

    private static List<String> play(Ir.Play p) {
        List<String> out = new ArrayList<>();
        if (p == null) {
            return out;
        }
        if (p.when() != null || p.condition() != null) {
            out.add("when: " + (p.when() == null ? "its usual window" : timing(p.when())) + condition(p.condition()));
        }
        if (p.requires() != null) {
            out.add("requires: " + expr(p.requires()));
        }
        if (p.act() != null) {
            Ir.Act a = p.act();
            out.add((a.directed() ? "directed " : "undirected ") + words(a.kind()) + " action"
                    + (a.at() == null ? "" : ", at " + target(a.at())) + (a.modifiers() == null ? "" : ", " + effect(a.modifiers())));
        }
        if (!p.targets().isEmpty()) {
            out.add("targets: " + p.targets().stream().map(CardRules::target).collect(Collectors.joining("; ")));
        }
        add(out, "cost: ", p.cost());
        add(out, "effect: ", p.effect());
        add(out, "terms: ", p.terms());
        add(out, "if the referendum passes: ", p.passes());
        for (Ir.Limit l : p.limits()) {
            out.add("limit: " + l.count() + " per " + words(l.scope()) + (l.subject() == null ? "" : " for each " + words(l.subject()))
                    + (l.sharedTag() == null ? "" : ", shared by every card tagged " + words(l.sharedTag())));
        }
        if (p.replaceUntil() != null) {
            out.add("not replaced in hand until " + timing(p.replaceUntil()));
        }
        return out;
    }

    private static void add(List<String> out, String label, Ir.Effect e) {
        String s = e == null ? "" : effect(e);
        if (!s.isEmpty()) {
            out.add(label + s);
        }
    }

    private static String condition(Ir.Expr e) {
        return e == null ? "" : ", if " + expr(e);
    }

    private static String target(Ir.Target t) {
        return t.name() + ", a " + words(t.type().toString()) + (t.zone() == null ? "" : " in " + expr(t.zone()))
                + (t.where() == null ? "" : " where " + expr(t.where())) + (t.hidden() ? " (not shown to the others)" : "");
    }

    private static String timing(Ir.TimingUse t) {
        return words(t.timing().name()) + (t.args().stream().allMatch(java.util.Objects::isNull) ? ""
                : "(" + t.args().stream().filter(java.util.Objects::nonNull).map(CardRules::expr).collect(Collectors.joining(", ")) + ")");
    }

    static String effect(Ir.Effect e) {
        return switch (e) {
            case null -> "";
            case Ir.Seq s -> s.steps().stream().map(CardRules::effect).filter(x -> !x.isEmpty()).collect(Collectors.joining("; "));
            case Ir.Together t -> t.parts().stream().map(CardRules::effect).collect(Collectors.joining(" and "));
            case Ir.If i -> "if " + expr(i.condition()) + " {" + effect(i.then()) + "}"
                    + (i.otherwise() == null ? "" : " else {" + effect(i.otherwise()) + "}");
            case Ir.Choose c -> (c.by() == null ? "choose " : expr(c.by()) + " chooses ") + of(c.name(), c.type(), c.zone(), c.where())
                    + (c.body() == null ? "" : " {" + effect(c.body()) + "}");
            case Ir.ForEach f -> "for each " + of(f.name(), f.type(), f.zone(), f.where()) + " {" + effect(f.body()) + "}";
            case Ir.Let l -> l.name() + " = " + expr(l.value());
            case Ir.May m -> (m.by() == null ? "may" : expr(m.by()) + " may") + " {" + effect(m.body()) + "}";
            case Ir.Either x -> (x.by() == null ? "choose one" : expr(x.by()) + " chooses one") + ": "
                    + x.options().stream().map(o -> "{" + effect(o) + "}").collect(Collectors.joining(" or "));
            case Ir.Lasting l -> "for the " + words(l.scope()) + " {" + effect(l.body()) + "}";
            case Ir.On o -> "later, on " + timing(o.timing()) + condition(o.condition()) + " {" + effect(o.body()) + "}";
            case Ir.Grant g -> "gives " + ability(g.ability());
            case Ir.Invoke i -> call(i.primitive(), i.args());
        };
    }

    private static String of(String name, com.github.enerccio.vtes.dsl.catalog.Type type, Ir.Expr zone, Ir.Expr where) {
        return name + ", a " + words(type.toString()) + (zone == null ? "" : " in " + expr(zone)) + (where == null ? "" : " where " + expr(where));
    }

    private static String call(Primitive p, List<Ir.Expr> args) {
        List<String> parts = new ArrayList<>();
        for (int i = 0; i < args.size(); i++) {
            if (args.get(i) != null) { // a left-out optional argument is null; an optional one given is named
                boolean named = i < p.params().size() && p.params().get(i).optional();
                parts.add((named ? words(p.params().get(i).name()) + ": " : "") + expr(args.get(i)));
            }
        }
        return words(p.name()) + "(" + String.join(", ", parts) + ")";
    }

    static String expr(Ir.Expr e) {
        return switch (e) {
            case null -> "";
            case Ir.Const c -> c.value() instanceof CardType t ? words(t.name()) : words(String.valueOf(c.value()));
            case Ir.Var v -> switch (v.name()) {
                case "self" -> "this card";
                case "this" -> "this minion";
                default -> words(v.name());
            };
            case Ir.Prop p -> expr(p.target()) + "." + words(p.property().name()) + (p.property().callable() ? args(p.args()) : "");
            case Ir.Query q -> call(q.primitive(), q.args());
            case Ir.Unary u -> u.op().equals("not") ? "not " + group(u.operand()) : u.op() + group(u.operand());
            case Ir.Binary b -> group(b.left()) + " " + (b.op().equals("==") ? "is" : b.op().equals("!=") ? "is not" : b.op()) + " "
                    + group(b.right());
            case Ir.In i -> expr(i.value()) + " is one of " + i.options().stream().map(CardRules::expr).collect(Collectors.joining(", "));
        };
    }

    private static String group(Ir.Expr e) {
        return e instanceof Ir.Binary b && (b.op().equals("or") || b.op().equals("and")) ? "(" + expr(e) + ")" : expr(e);
    }

    private static String args(List<Ir.Expr> args) {
        return "(" + args.stream().filter(java.util.Objects::nonNull).map(CardRules::expr).collect(Collectors.joining(", ")) + ")";
    }

    /** A name of the language as words: "gain_blood" is "gain blood", "ACTION_MODIFIER" "action modifier". */
    static String words(String name) {
        String s = name.replace('_', ' ').strip();
        return s.length() > 3 && s.equals(s.toUpperCase(Locale.ROOT)) ? s.toLowerCase(Locale.ROOT) : s;
    }

    /** Collects the catalog's explanations of every primitive called. */
    private record Walk(Map<String, String> out) {

        void ability(Ir.Ability a) {
            play(a.play());
            a.statics().forEach(s -> effect(s.body()));
        }

        void play(Ir.Play p) {
            if (p == null) {
                return;
            }
            effect(p.cost());
            effect(p.effect());
            effect(p.terms());
            effect(p.passes());
            if (p.act() != null) {
                effect(p.act().modifiers());
            }
        }

        void effect(Ir.Effect e) {
            switch (e) {
                case null -> {
                }
                case Ir.Seq s -> s.steps().forEach(this::effect);
                case Ir.Together t -> t.parts().forEach(this::effect);
                case Ir.If i -> {
                    effect(i.then());
                    effect(i.otherwise());
                }
                case Ir.Choose c -> effect(c.body());
                case Ir.ForEach f -> effect(f.body());
                case Ir.Let l -> {
                }
                case Ir.May m -> effect(m.body());
                case Ir.Either x -> x.options().forEach(this::effect);
                case Ir.Lasting l -> effect(l.body());
                case Ir.On o -> effect(o.body());
                case Ir.Grant g -> ability(g.ability());
                case Ir.Invoke i -> out.putIfAbsent(words(i.primitive().name()), i.primitive().doc());
            }
        }
    }
}
