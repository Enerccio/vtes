package com.github.enerccio.vtes.dsl.catalog;

import java.util.List;

/**
 * A built-in operation the engine implements once and every script calls by name.
 *
 * @param kind     EFFECT: a one-shot change (lock, burn, gain); MODIFIER: changes a value or rule while its scope lasts
 *                 (+1 bleed, cannot block), allowed in {@code static}, {@code act} and {@code lasting} blocks and, in an
 *                 effect, lasting the current action; QUERY: returns a value, used in expressions
 * @param costable allowed in a {@code cost} block (paid before the effect; "lock X to do Y" is a cost)
 */
public record Primitive(String name, Kind kind, Type result, List<Param> params, boolean costable, String doc) {

    public enum Kind { EFFECT, MODIFIER, QUERY }
}
