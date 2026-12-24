package com.github.enerccio.vtes.dsl.compile;

import com.github.enerccio.vtes.dsl.catalog.Type;

import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

/** Names visible at a point of a script, with their types. Inner scopes shadow nothing: a redefinition is an error. */
final class Scope {

    private final Scope parent;
    private final Map<String, Type> names = new LinkedHashMap<>();

    Scope(Scope parent) {
        this.parent = parent;
    }

    Scope child() {
        return new Scope(this);
    }

    Type lookup(String name) {
        for (Scope s = this; s != null; s = s.parent) {
            Type t = s.names.get(name);
            if (t != null) {
                return t;
            }
        }
        return null;
    }

    /** Every name that can be seen here. */
    Set<String> names() {
        Set<String> out = new LinkedHashSet<>(names.keySet());
        if (parent != null) {
            out.addAll(parent.names());
        }
        return out;
    }

    /** Window bindings may be redefined by a narrower window (e.g. a {@code when} over a card type's default). */
    void bind(String name, Type type) {
        names.put(name, type);
    }

    /** @return false if the name is already visible */
    boolean define(String name, Type type) {
        if (lookup(name) != null) {
            return false;
        }
        names.put(name, type);
        return true;
    }
}
