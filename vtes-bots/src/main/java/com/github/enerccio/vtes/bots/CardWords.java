package com.github.enerccio.vtes.bots;

import com.github.enerccio.vtes.dsl.catalog.Type;
import com.github.enerccio.vtes.dsl.ir.Ir;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;

/** The conditions of a compiled card, in words where they are common ones, else as a script writes them. */
final class CardWords {

    private CardWords() {
    }

    /** What must hold for the one who plays the card, or for the moment: "a prince or a justicar", "a Black Hand vampire that is ready". */
    static String requirement(Ir.Expr e) {
        List<String> words = new ArrayList<>();
        List<String> rest = new ArrayList<>();
        for (Ir.Expr part : parts(e)) {
            String w = known(part);
            if (w == null) {
                rest.add(source(part));
            } else {
                words.add(w);
            }
        }
        if (!rest.isEmpty()) {
            words.add("what the script says with \u201c" + String.join(" and ", rest) + "\u201d");
        }
        return String.join(" and ", words);
    }

    private static List<Ir.Expr> parts(Ir.Expr e) {
        if (e instanceof Ir.Binary b && b.op().equals("and")) {
            List<Ir.Expr> all = new ArrayList<>(parts(b.left()));
            all.addAll(parts(b.right()));
            return all;
        }
        return List.of(e);
    }

    /** One condition in words, null for one that has none. */
    private static String known(Ir.Expr e) {
        if (e instanceof Ir.Binary b) {
            if (b.op().equals("or")) {
                String l = known(b.left());
                String r = known(b.right());
                return l == null || r == null ? null : l + " or " + r;
            }
            String of = property(b.left());
            if (of != null && b.right() instanceof Ir.Const c) {
                String v = String.valueOf(c.value()).replace('_', ' ');
                switch (of) {
                    case "title" -> {
                        return b.op().equals("==") ? a(v) : null;
                    }
                    case "sect", "clan" -> {
                        return b.op().equals("==") ? a(v + " vampire") : "a vampire that is not " + v;
                    }
                    case "capacity" -> {
                        int n = c.value() instanceof Integer i ? i : 0;
                        return "a vampire of capacity " + switch (b.op()) {
                            case ">" -> n + 1 + " or more";
                            case ">=" -> n + " or more";
                            case "<" -> n - 1 + " or less";
                            case "<=" -> n + " or less";
                            default -> String.valueOf(n);
                        };
                    }
                    case "range" -> {
                        return v.replace(" range", "") + " range";
                    }
                    case "round" -> {
                        return b.op().equals(">") && v.equals("1") ? "a later round than the first" : null;
                    }
                    default -> {
                        return null;
                    }
                }
            }
        }
        if (e instanceof Ir.In in && ("title".equals(property(in.value())) || "sect".equals(property(in.value()))) && in.options().stream().allMatch(Ir.Const.class::isInstance)) {
            boolean title = "title".equals(property(in.value()));
            return in.options().stream().map(o -> a(String.valueOf(((Ir.Const) o).value()).replace('_', ' ') + (title ? "" : " vampire"))).collect(Collectors.joining(" or "));
        }
        String of = property(e);
        return of == null ? null : switch (of) {
            case "titled" -> "a titled vampire";
            case "ready" -> "a ready minion";
            case "is_vampire" -> "a vampire";
            case "is_ally" -> "an ally";
            case "is_imbued" -> "an imbued";
            case "black_hand" -> "a member of the Black Hand";
            case "seraph" -> "a seraph";
            case "infernal" -> "an infernal minion";
            case "locked" -> "a locked minion";
            default -> null;
        };
    }

    /** What a target may be: "a vampire (v.controller == you)". */
    static String target(Ir.Target t) {
        return a(t.type().toString().toLowerCase(Locale.ROOT)) + (t.where() == null ? "" : " with " + source(t.where()));
    }

    private static String a(String s) {
        return ("aeiou".indexOf(Character.toLowerCase(s.charAt(0))) >= 0 ? "an " : "a ") + s;
    }

    /** The property that is asked of the minion, null for anything else. */
    private static String property(Ir.Expr e) {
        return e instanceof Ir.Prop p && p.target() instanceof Ir.Var ? p.property().name() : null;
    }

    /** As a script writes it. */
    static String source(Ir.Expr e) {
        return switch (e) {
            case null -> "";
            case Ir.Const c -> c.type() == Type.STRING ? "\"" + c.value() + "\"" : String.valueOf(c.value());
            case Ir.Var v -> v.name();
            case Ir.Prop p -> source(p.target()) + "." + p.property().name() + arguments(p.args());
            case Ir.Query q -> q.primitive().name() + (q.args().stream().allMatch(java.util.Objects::isNull) ? "()" : arguments(q.args()));
            case Ir.Unary u -> (u.op().equals("not") ? "not " : u.op()) + part(u.operand(), u.op().equals("not") ? 3 : 6);
            case Ir.Binary b -> part(b.left(), binds(b)) + " " + b.op() + " " + part(b.right(), binds(b) + 1);
            case Ir.In in -> source(in.value()) + " in {" + in.options().stream().map(CardWords::source).collect(Collectors.joining(", ")) + "}";
        };
    }

    /** A part of an expression, in brackets when it would be read otherwise without them. */
    private static String part(Ir.Expr e, int least) {
        return e instanceof Ir.Binary b && binds(b) < least ? "(" + source(e) + ")" : source(e);
    }

    /** What binds tighter has the higher number. */
    private static int binds(Ir.Binary b) {
        return switch (b.op()) {
            case "or" -> 1;
            case "and" -> 2;
            case "+", "-" -> 4;
            case "*", "/", "%" -> 5;
            default -> 3;
        };
    }

    private static String arguments(List<Ir.Expr> args) {
        List<Ir.Expr> given = args.stream().filter(java.util.Objects::nonNull).toList();
        return given.isEmpty() ? "" : "(" + given.stream().map(CardWords::source).collect(Collectors.joining(", ")) + ")";
    }
}
