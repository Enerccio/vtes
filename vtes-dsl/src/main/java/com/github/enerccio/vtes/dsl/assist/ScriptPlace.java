package com.github.enerccio.vtes.dsl.assist;

import com.github.enerccio.vtes.cards.Discipline;
import com.github.enerccio.vtes.dsl.assist.Signature.Parameter;
import com.github.enerccio.vtes.dsl.assist.Signature.Value;
import com.github.enerccio.vtes.dsl.catalog.Catalog;
import com.github.enerccio.vtes.dsl.catalog.Param;
import com.github.enerccio.vtes.dsl.catalog.Primitive;
import com.github.enerccio.vtes.dsl.catalog.Property;
import com.github.enerccio.vtes.dsl.catalog.Timing;
import com.github.enerccio.vtes.dsl.catalog.Type;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Predicate;

/**
 * Where a place in a script is, for the hints of an editor: in which call and at which of its parameters, and what fits there. It reads the
 * words only and never compiles, so a script half written is as good as a whole one, and it is quick enough to be asked at every key.
 *
 * @param kind   what stands there
 * @param from   where the word begins that is being written, the quotes, {@code #} or bracket of it included; the place itself when there is none
 * @param to     where that word ends: what is chosen from {@code fits} takes the place from {@code from} to here
 * @param typed  that word as far as it is written, up to the place
 * @param call   the call whose brackets the place is in, null outside of all
 * @param param  which parameter of it the place is at, null when there is none left or its name is unknown
 * @param unused the parameters that have no value yet, the one at the place not among them
 * @param fits   what can be written there, the nearest first: the words of the parameter, the names that are known, what gives a value of its type
 */
public record ScriptPlace(Kind kind, int from, int to, String typed, Signature call, Parameter param, List<Parameter> unused, List<Fit> fits) {

    public enum Kind {
        /** In the brackets of a call. */
        ARGUMENT,
        /** Behind == or != : what the value before it can be. */
        COMPARED,
        /** Behind a dot. */
        PROPERTY,
        /** After when, on, during or until. */
        MOMENT,
        /** After a word of the language that only certain words follow: lasting, act, per, range, tags. */
        WORD,
        /** After the colon of a target, a choice, or for each. */
        TYPE,
        /** In the text of the card. */
        TEXT,
        COMMENT,
        /** Anywhere else, among statements and conditions. */
        OTHER
    }

    /** What a proposal is, from the nearest to the farthest. */
    public enum From {
        /** One of the words a parameter takes. */
        WORD,
        /** A name that is known there: you, self, a target. */
        NAME,
        /** A name of the parameter's type: a clan, a title. */
        CONSTANT,
        /** A word that gives a value of the type. */
        VALUE
    }

    /** @param text as it is written; a call ends with its opening bracket when it takes something */
    public record Fit(String text, From from, String doc) {
    }

    private enum T { WORD, NUMBER, STRING, TEXT, BRACKET, TAG, SIGN, COMMENT }

    private record Token(T type, String text, int from, int to) {
        boolean is(String s) {
            return text.equals(s) && (type == T.SIGN || type == T.WORD);
        }
    }

    private static final Set<String> MOMENT = Set.of("when", "on", "during", "until");
    private static final Set<String> CHOICES = Set.of("target", "choose", "each", "at");
    /** The blocks that are run as an effect. */
    private static final Set<String> RUN = Set.of("effect", "passes", "terms", "on", "act");
    /** Words before a bracket that are no call. */
    private static final Set<String> NO_CALL = Set.of("if", "and", "or", "not", "where", "in", "by", "requires", "when", "on", "else");

    /** @param offset counted in characters, as an editor does; one outside of the script is taken as its nearest end */
    public static ScriptPlace at(String script, int offset) {
        return new Reader(script, Math.clamp(offset, 0, script.length())).place();
    }

    private static final class Reader {
        private final int at;
        /** All tokens but the comments. */
        private final List<Token> tokens;
        /** How many of them end before the place; the one the place is in or at the end of is {@link #inside}. */
        private int before;
        private Token inside;
        private boolean comment;
        private final String script;

        Reader(String script, int at) {
            this.script = script;
            this.at = at;
            List<Token> all = tokens(script);
            for (Token t : all) {
                if (t.type() == T.COMMENT && t.from() < at && (at < t.to() || at == t.to() && !t.text().endsWith("*/"))) {
                    comment = true;
                }
            }
            tokens = all.stream().filter(t -> t.type() != T.COMMENT).toList();
            for (Token t : tokens) {
                if (t.type() != T.SIGN && t.from() < at && (at < t.to() || at == t.to() && open(t))) {
                    inside = t;
                } else if (t.to() <= at) {
                    before++;
                }
            }
        }

        /** Whether one goes on writing the token at its end. */
        private static boolean open(Token t) {
            return switch (t.type()) {
                case WORD, TAG, NUMBER -> true;
                case STRING -> t.text().length() < 2 || !t.text().endsWith("\"");
                case TEXT -> t.text().length() < 6 || !t.text().endsWith("\"\"\"");
                case BRACKET -> !t.text().endsWith("]");
                default -> false;
            };
        }

        private Token last(int back) {
            return before - back >= 0 ? tokens.get(before - back) : null;
        }

        private boolean behind(int back, String s) {
            Token t = last(back);
            return t != null && t.is(s);
        }

        ScriptPlace place() {
            int from = inside == null ? at : inside.from();
            int to = inside == null ? at : inside.to();
            String typed = script.substring(from, at);
            if (comment) {
                return new ScriptPlace(Kind.COMMENT, at, at, "", null, null, List.of(), List.of());
            }
            if (inside != null && inside.type() == T.TEXT) {
                return new ScriptPlace(Kind.TEXT, at, at, "", null, null, List.of(), List.of());
            }
            Map<String, Type> names = names();
            Call c = call(names);
            Signature call = c == null ? null : c.signature();
            Parameter param = c == null ? null : c.param();
            List<Parameter> unused = c == null ? List.of() : c.unused();
            if (behind(1, ".")) {
                Type of = value(before - 2, names);
                return new ScriptPlace(Kind.PROPERTY, from, to, typed, call, param, unused, properties(of));
            }
            if (behind(1, "=") && (behind(2, "=") || behind(2, "!"))) {
                return new ScriptPlace(Kind.COMPARED, from, to, typed, call, param, unused, compared(before - 3, names));
            }
            if (c == null) {
                Token b = last(1);
                if (b != null && b.type() == T.WORD && MOMENT.contains(b.text())) {
                    Predicate<Timing> fit = switch (b.text()) {
                        case "during" -> t -> Catalog.DURING.contains(t.name());
                        case "until" -> t -> Catalog.RELEASES.contains(t.name());
                        case "on" -> inEffect() ? t -> Catalog.AWAITED.contains(t.name()) : t -> t.usableAsEvent() && !Catalog.ONLY_AWAITED.contains(t.name());
                        default -> Timing::usableAsWindow;
                    };
                    return new ScriptPlace(Kind.MOMENT, from, to, typed, null, null, List.of(), Catalog.timings().values().stream()
                            .filter(fit).map(t -> new Fit(t.name(), From.WORD, t.doc())).toList());
                }
                if (behind(1, ":") && last(3) != null && CHOICES.contains(last(3).text())) {
                    return new ScriptPlace(Kind.TYPE, from, to, typed, null, null, List.of(), java.util.Arrays.stream(Type.values()).filter(Type::choosable)
                            .map(t -> new Fit(t.dslName(), From.WORD, t.words())).toList());
                }
                Collection<String> words = words();
                if (!words.isEmpty()) {
                    return new ScriptPlace(Kind.WORD, from, to, typed, null, null, List.of(), new TreeSet<>(words).stream().map(w -> new Fit(w, From.WORD, "")).toList());
                }
                return new ScriptPlace(Kind.OTHER, from, to, typed, null, null, List.of(), fits(Type.ANY, List.of(), names).stream().filter(f -> f.from() == From.NAME).toList());
            }
            return new ScriptPlace(Kind.ARGUMENT, from, to, typed, call, param, unused, param == null ? List.of() : fits(param.type(), param.values(), names));
        }

        /** Whether the block around the place is run as an effect, or one around that. */
        private boolean inEffect() {
            int depth = 0;
            for (int i = before - 1; i >= 0; i--) {
                if (tokens.get(i).is("}")) {
                    depth++;
                } else if (tokens.get(i).is("{") && depth-- == 0) {
                    depth = 0;
                    for (int k = i - 1; k >= 0 && !tokens.get(k).is("{") && !tokens.get(k).is("}"); k--) {
                        if (tokens.get(k).type() == T.WORD && RUN.contains(tokens.get(k).text())) {
                            return true;
                        }
                    }
                }
            }
            return false;
        }

        /** The words that follow the one before the place. */
        private Collection<String> words() {
            Token b = last(1);
            Token c = last(2);
            if (b == null || c != null && c.is(".")) {
                return List.of();
            }
            if (b.is("lasting")) {
                return Catalog.LASTING_SCOPES;
            }
            if (b.is("act")) {
                return Catalog.ACTION_KINDS;
            }
            if (c != null && c.is("act")) {
                return Catalog.DIRECTIONS;
            }
            if (b.is("per")) {
                return c != null && c.type() == T.NUMBER ? Catalog.LIMIT_SCOPES : Catalog.LIMIT_SUBJECTS;
            }
            if (b.is("as")) {
                return Set.of("above"); // mode [aus] as above
            }
            if (b.is("range")) {
                return Catalog.RANGES;
            }
            for (int i = 1; last(i) != null && (last(i).type() == T.WORD || last(i).is(",")); i++) {
                if (last(i).is("tags")) {
                    return i == 1 || behind(1, ",") ? Catalog.TAGS : List.of();
                }
            }
            return List.of();
        }

        // ---- the call -----------------------------------------------------------------------------------------------

        private record Call(Signature signature, Parameter param, List<Parameter> unused) {
        }

        /** The innermost call around the place. */
        private Call call(Map<String, Type> names) {
            int depth = 0;
            for (int i = before - 1; i >= 0; i--) {
                Token t = tokens.get(i);
                if (t.type() != T.SIGN) {
                    continue;
                }
                switch (t.text()) {
                    case ")" -> depth++;
                    case "{", "}" -> {
                        // "x in {a, b}" is part of an expression, any other brace is a block
                        if (t.text().equals("}") || i == 0 || !tokens.get(i - 1).is("in")) {
                            return null;
                        }
                    }
                    case "(" -> {
                        if (depth-- == 0) {
                            Signature s = signature(i, names);
                            if (s != null) {
                                return arguments(i, s);
                            }
                            depth = 0; // brackets of an expression: what is around them counts
                        }
                    }
                    default -> {
                    }
                }
            }
            return null;
        }

        private Signature signature(int bracket, Map<String, Type> names) {
            Token word = bracket == 0 ? null : tokens.get(bracket - 1);
            if (word == null || word.type() != T.WORD || NO_CALL.contains(word.text())) {
                return null;
            }
            if (bracket > 1 && tokens.get(bracket - 2).is(".")) {
                Type of = value(bracket - 3, names);
                Property p = of == null ? null : Catalog.property(of, word.text()).orElse(null);
                return p != null && p.callable() ? Signature.of(p)
                        : Catalog.properties().stream().filter(x -> x.name().equals(word.text()) && x.callable()).findFirst().map(Signature::of).orElse(null);
            }
            boolean moment = bracket > 1 && tokens.get(bracket - 2).type() == T.WORD && MOMENT.contains(tokens.get(bracket - 2).text());
            Timing t = Catalog.timing(word.text()).orElse(null);
            Primitive p = Catalog.primitive(word.text()).orElse(null);
            return t != null && (moment || p == null) ? Signature.of(t) : p != null ? Signature.of(p) : null;
        }

        /** Which parameter the place is at, by the rule of the compiler: as many values as there are required parameters fill these, more fill all in their order. */
        private Call arguments(int bracket, Signature s) {
            List<String> given = new ArrayList<>(); // the name of each argument, null for one without
            int here = -1;
            int depth = 0;
            boolean begun = false;
            String name = null;
            for (int i = bracket + 1; i <= tokens.size(); i++) {
                Token t = i < tokens.size() ? tokens.get(i) : null;
                if (here < 0 && (t == null || t.from() >= at || t == inside)) {
                    here = given.size();
                    begun |= t != null && t == inside;
                }
                boolean end = t == null || depth == 0 && (t.is(")") || t.is("{") || t.is("}"));
                if (end || depth == 0 && t.is(",")) {
                    if (begun || here == given.size()) {
                        given.add(name);
                    }
                    begun = false;
                    name = null;
                    if (end) {
                        break;
                    }
                    continue;
                }
                depth += t.is("(") || t.is("{") ? 1 : t.is(")") || t.is("}") ? -1 : 0;
                if (!begun && t.type() == T.WORD && i + 1 < tokens.size() && tokens.get(i + 1).is(":")) {
                    name = t.text();
                }
                begun = true;
            }
            List<Parameter> params = s.params();
            int plain = (int) given.stream().filter(Objects::isNull).count();
            List<Parameter> slots = plain <= params.stream().filter(p -> !p.optional()).count() ? params.stream().filter(p -> !p.optional()).toList() : params;
            Set<String> used = new HashSet<>();
            Parameter at = null;
            for (int i = 0, slot = 0; i < given.size(); i++) {
                String n = given.get(i);
                Parameter p = n != null ? s.param(n).orElse(null) : slot < slots.size() ? slots.get(slot++) : null;
                if (p != null) {
                    used.add(p.name());
                }
                at = i == here ? p : at;
            }
            return new Call(s, at, params.stream().filter(p -> !used.contains(p.name())).toList());
        }

        // ---- names and types ----------------------------------------------------------------------------------------

        /** The names that are known at the place: those that are always there, those the moments before it give, and those that were given in a block around it. */
        private Map<String, Type> names() {
            boolean crypt = false;
            List<Map<String, Type>> blocks = new ArrayList<>();
            Map<String, Type> top = new LinkedHashMap<>();
            top.put("you", Type.METHUSELAH);
            blocks.add(top);
            for (int i = 0; i < before; i++) {
                Token t = tokens.get(i);
                Token next = i + 1 < before ? tokens.get(i + 1) : null;
                Map<String, Type> now = blocks.getLast();
                if (t.type() == T.BRACKET && blocks.size() == 3) {
                    crypt |= t.text().equals("[VAMPIRE]") || t.text().equals("[IMBUED]");
                } else if (t.is("{")) {
                    blocks.add(new LinkedHashMap<>());
                } else if (t.is("}") && blocks.size() > 1) {
                    blocks.removeLast();
                } else if (next != null && t.type() == T.WORD && next.type() == T.WORD) {
                    if (MOMENT.contains(t.text())) {
                        Catalog.timing(next.text()).ifPresent(m -> now.putAll(m.bindings()));
                    } else if (CHOICES.contains(t.text()) && i + 3 < before && tokens.get(i + 2).is(":")) {
                        Type.byName(tokens.get(i + 3).text()).ifPresent(type -> now.put(next.text(), type));
                    } else if (t.is("let")) {
                        now.put(next.text(), Type.ANY);
                    } else if (t.is("act")) {
                        now.put("action", Type.ACTION);
                    }
                } else if (t.is("strike") && next != null) {
                    now.put("combat", Type.COMBAT);
                    now.put("opponent", Type.MINION);
                }
            }
            top.put("self", crypt ? Type.VAMPIRE : Type.CARD);
            top.put("this", crypt ? Type.VAMPIRE : Type.MINION);
            if (!crypt) {
                top.put("bearer", Type.MINION);
            }
            Map<String, Type> out = new LinkedHashMap<>();
            for (int i = blocks.size() - 1; i >= 0; i--) {
                blocks.get(i).forEach(out::putIfAbsent);
            }
            return out;
        }

        /** The type of the value that ends with this token, null when that isn't plain. */
        private Type value(int end, Map<String, Type> names) {
            int i = end;
            if (i >= 0 && tokens.get(i).is(")")) {
                int depth = 0;
                for (; i >= 0; i--) {
                    depth += tokens.get(i).is(")") ? 1 : tokens.get(i).is("(") ? -1 : 0;
                    if (depth == 0) {
                        break;
                    }
                }
                i--;
            }
            if (i < 0 || tokens.get(i).type() != T.WORD) {
                return null;
            }
            String word = tokens.get(i).text();
            if (i > 1 && tokens.get(i - 1).is(".")) {
                Type of = value(i - 2, names);
                return of == null ? null : Catalog.property(of, word).map(Property::result).orElse(null);
            }
            if (i < end) {
                return Catalog.primitive(word).map(Primitive::result).orElse(null);
            }
            Type t = names.getOrDefault(word, Catalog.constant(word).map(Catalog.Const::type).orElse(null));
            return t == null && Set.of("action", "combat", "referendum", "opponent").contains(word) ? word.equals("opponent") ? Type.MINION : Type.byName(word).orElseThrow() : t;
        }

        /** What can stand beside the value that ends with this token. */
        private List<Fit> compared(int end, Map<String, Type> names) {
            Type t = value(end, names);
            if (t == null) {
                return List.of();
            }
            Type of = end > 1 && tokens.get(end - 1).is(".") ? value(end - 2, names) : null;
            Property p = of == null ? null : Catalog.property(of, tokens.get(end).text()).orElse(null);
            return fits(t, Signature.written(p != null ? Catalog.values(p) : Catalog.values(t), t), names).stream().filter(f -> f.from() != From.VALUE || t == Type.METHUSELAH).toList();
        }

        private static List<Fit> properties(Type of) {
            return Catalog.properties().stream().filter(p -> of == null || of == Type.ANY || of.isAssignableTo(p.owner()))
                    .map(p -> new Fit(p.callable() ? p.name() + "(" : p.name(), From.VALUE, p.doc())).distinct().toList();
        }

        private static List<Fit> fits(Type type, List<Value> words, Map<String, Type> names) {
            List<Fit> out = new ArrayList<>();
            words.forEach(v -> out.add(new Fit(v.text(), From.WORD, v.doc())));
            if (type == Type.STRING) {
                return out;
            }
            if (type == Type.BOOL) {
                out.add(new Fit("true", From.WORD, ""));
                out.add(new Fit("false", From.WORD, ""));
            }
            names.forEach((n, t) -> {
                if (t.isAssignableTo(type) || t == Type.ANY) {
                    out.add(new Fit(n, From.NAME, t == Type.ANY ? "" : t.words()));
                }
            });
            if (type == Type.TAG) {
                new TreeSet<>(Catalog.TAGS).forEach(t -> out.add(new Fit("#" + t, From.CONSTANT, "")));
            } else if (type == Type.DISCIPLINE) {
                for (Discipline d : Discipline.values()) {
                    out.add(new Fit("[" + d.abbreviation() + "]", From.CONSTANT, d.names().getFirst()));
                    out.add(new Fit("[" + d.abbreviation().toUpperCase(java.util.Locale.ROOT) + "]", From.CONSTANT, d.names().getFirst() + ", superior"));
                }
            } else if (type != Type.ANY && words.isEmpty()) {
                Catalog.constants().values().stream().filter(c -> c.type() == type).map(Catalog.Const::name).sorted().forEach(c -> out.add(new Fit(c, From.CONSTANT, "")));
            }
            if (type != Type.ANY) {
                Catalog.primitives().values().stream().filter(p -> p.kind() == Primitive.Kind.QUERY && p.result() != Type.ANY && p.result().isAssignableTo(type))
                        .forEach(p -> out.add(new Fit(p.name() + (p.params().stream().allMatch(Param::optional) ? "()" : "("), From.VALUE, p.doc())));
            }
            return out;
        }
    }

    // ---- reading ----------------------------------------------------------------------------------------------------

    /** The script in pieces; quotes and brackets that are not closed end with their line, the text of the card and a comment with the script. */
    private static List<Token> tokens(String s) {
        List<Token> out = new ArrayList<>();
        int n = s.length();
        for (int i = 0; i < n; ) {
            char c = s.charAt(i);
            int from = i;
            T type;
            if (Character.isWhitespace(c)) {
                i++;
                continue;
            }
            if (s.startsWith("\"\"\"", i)) {
                int end = s.indexOf("\"\"\"", i + 3);
                i = end < 0 ? n : end + 3;
                type = T.TEXT;
            } else if (c == '"') {
                for (i++; i < n && s.charAt(i) != '"' && s.charAt(i) != '\n'; i++) {
                    if (s.charAt(i) == '\\' && i + 1 < n && s.charAt(i + 1) != '\n') {
                        i++;
                    }
                }
                i = i < n && s.charAt(i) == '"' ? i + 1 : i;
                type = T.STRING;
            } else if (s.startsWith("//", i)) {
                int end = s.indexOf('\n', i);
                i = end < 0 ? n : end;
                type = T.COMMENT;
            } else if (s.startsWith("/*", i)) {
                int end = s.indexOf("*/", i + 2);
                i = end < 0 ? n : end + 2;
                type = T.COMMENT;
            } else if (c == '[') {
                for (i++; i < n && (Character.isLetter(s.charAt(i)) || s.charAt(i) == ' '); i++) {
                    // on
                }
                i = i < n && s.charAt(i) == ']' ? i + 1 : i;
                type = T.BRACKET;
            } else if (word(c) || c == '#') {
                for (i++; i < n && word(s.charAt(i)); i++) {
                    // on
                }
                type = c == '#' ? T.TAG : Character.isDigit(c) ? T.NUMBER : T.WORD;
            } else {
                i++;
                type = T.SIGN;
            }
            out.add(new Token(type, s.substring(from, i), from, i));
        }
        return out;
    }

    private static boolean word(char c) {
        return Character.isLetterOrDigit(c) || c == '_';
    }
}
