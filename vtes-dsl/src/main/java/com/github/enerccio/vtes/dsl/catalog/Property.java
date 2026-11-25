package com.github.enerccio.vtes.dsl.catalog;

import java.util.List;

/**
 * A read-only attribute of a game object ({@code v.blood}) or a predicate with arguments ({@code v.has([aus])}). The
 * engine evaluates it on read through the layered attribute model (docs/design.md), so continuous effects apply.
 *
 * @param params null for a plain property, a (possibly empty) list for one called with parentheses
 */
public record Property(Type owner, String name, Type result, List<Param> params, String doc) {

    public boolean callable() {
        return params != null;
    }
}
