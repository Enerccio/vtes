package com.github.enerccio.vtes.dsl.catalog;

/** A parameter of a primitive, property or timing. Optional parameters may be left out; the engine supplies the default. */
public record Param(String name, Type type, boolean optional) {

    public static Param req(String name, Type type) {
        return new Param(name, type, false);
    }

    public static Param opt(String name, Type type) {
        return new Param(name, type, true);
    }
}
