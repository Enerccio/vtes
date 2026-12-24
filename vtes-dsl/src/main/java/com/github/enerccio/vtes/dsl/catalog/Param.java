package com.github.enerccio.vtes.dsl.catalog;

/**
 * A parameter of a primitive, property or timing. Optional parameters may be left out; the engine supplies the default.
 *
 * @param words which words it takes, of a parameter that is text in quotes; null for those whose type says it ({@link Catalog#values})
 */
public record Param(String name, Type type, boolean optional, Values words) {

    public static Param req(String name, Type type) {
        return new Param(name, type, false, null);
    }

    public static Param opt(String name, Type type) {
        return new Param(name, type, true, null);
    }

    static Param req(String name, Values words) {
        return new Param(name, Type.STRING, false, words);
    }

    static Param opt(String name, Values words) {
        return new Param(name, Type.STRING, true, words);
    }
}
