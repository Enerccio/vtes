package com.github.enerccio.vtes.dsl.assist;

import com.github.enerccio.vtes.dsl.catalog.Catalog;
import com.github.enerccio.vtes.dsl.catalog.Param;
import com.github.enerccio.vtes.dsl.catalog.Primitive;
import com.github.enerccio.vtes.dsl.catalog.Property;
import com.github.enerccio.vtes.dsl.catalog.Timing;
import com.github.enerccio.vtes.dsl.catalog.Type;
import com.github.enerccio.vtes.dsl.catalog.Values;

import java.util.List;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * How a word of the language is called, in words for people.
 *
 * @param word   the word
 * @param owner  what it is a property of, null for the others
 * @param result what it gives: "a number"; "nothing" for effects, modifiers and moments
 * @param doc    what it does, empty when its name says it
 * @param params what stands in its brackets, in order; empty for a word without
 */
public record Signature(String word, Type owner, Type result, String doc, List<Parameter> params) {

    /**
     * @param type     the type as the language names it
     * @param means    the type in plain words, or what its words are: "a number", "a phase of the turn"
     * @param optional it may be left out, or be given by its name
     * @param doc      what is written about it, often empty
     * @param values   the words it takes, each as it is written in a script; empty when anything of its type does
     * @param only     nothing but the {@code values} works; otherwise they are the usual ones
     */
    public record Parameter(String name, Type type, String means, boolean optional, String doc, List<Value> values, boolean only) {
    }

    /** A word as it is written ({@code "master"} with its quotes, {@code allies} without), and what it means when that isn't plain. */
    public record Value(String text, String doc) {
    }

    public static Signature of(Primitive p) {
        return new Signature(p.name(), null, p.result(), p.doc(), parameters(p.params(), p.doc()));
    }

    public static Signature of(Property p) {
        return new Signature(p.name(), p.owner(), p.result(), p.doc(), p.callable() ? parameters(p.params(), p.doc()) : List.of());
    }

    public static Signature of(Timing t) {
        return new Signature(t.name(), null, Type.VOID, t.doc(), parameters(t.params(), t.doc()));
    }

    /** All that a word can mean; more than one when several things have a property of that name. */
    public static List<Signature> named(String word) {
        return Stream.of(Catalog.primitive(word).map(Signature::of).stream(), Catalog.timing(word).map(Signature::of).stream(),
                Catalog.properties().stream().filter(p -> p.name().equals(word)).map(Signature::of)).flatMap(s -> s).toList();
    }

    private static List<Parameter> parameters(List<Param> of, String doc) {
        return of.stream().map(p -> parameter(p, doc)).toList();
    }

    private static Parameter parameter(Param p, String doc) {
        Values v = Catalog.values(p);
        return new Parameter(p.name(), p.type(), v == null ? p.type().words() : v.what(), p.optional(), about(p.name(), doc), written(v, p.type()), v != null && v.closed());
    }

    /** The words as a script has them: those of a text in quotes. */
    static List<Value> written(Values v, Type type) {
        return v == null ? List.of() : v.words().entrySet().stream().map(e -> new Value(type == Type.STRING ? "\"" + e.getKey() + "\"" : e.getKey(), e.getValue())).toList();
    }

    /** What the explanation of a word says about one parameter: "...; against: only against that kind (Carlton Van Wyk)." */
    static String about(String param, String doc) {
        Matcher m = Pattern.compile("(?:^|[\\s(;.])" + Pattern.quote(param) + ": ").matcher(doc);
        if (!m.find()) {
            return "";
        }
        int depth = 0;
        int i = m.end();
        for (; i < doc.length(); i++) {
            char c = doc.charAt(i);
            depth += c == '(' ? 1 : c == ')' ? -1 : 0;
            if (depth < 0 || depth == 0 && (c == ';' || c == '.' && (i + 1 == doc.length() || doc.charAt(i + 1) == ' '))) {
                break;
            }
        }
        return doc.substring(m.end(), i).strip();
    }

    /** The parameter of this name. */
    public Optional<Parameter> param(String name) {
        return params.stream().filter(p -> p.name().equals(name)).findFirst();
    }
}
