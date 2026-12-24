package com.github.enerccio.vtes.dsl.catalog;

import java.util.List;
import java.util.Set;

/**
 * A built-in operation the engine implements once and every script calls by name.
 *
 * @param kind     EFFECT: a one-shot change (lock, burn, gain); MODIFIER: changes a value or rule while its scope lasts
 *                 (+1 bleed, cannot block), allowed in {@code static}, {@code act} and {@code lasting} blocks and, in an
 *                 effect, lasting the current action; QUERY: returns a value, used in expressions
 * @param costable allowed in a {@code cost} block (paid before the effect; "lock X to do Y" is a cost)
 * @param places   where the engine can run it; a query is part of an expression and has none
 */
public record Primitive(String name, Kind kind, Type result, List<Param> params, boolean costable, String doc, Set<Place> places) {

    public enum Kind { EFFECT, MODIFIER, QUERY }

    /** STATIC: {@code static}, while the card is in play; LASTING: {@code lasting}, for a while; EFFECT: an effect, for the action under way ({@code act} too). */
    public enum Place { STATIC, LASTING, EFFECT }

    /** A sentence for a modifier that doesn't work in every place, empty for the others. */
    public String where() {
        if (kind != Kind.MODIFIER || places.size() == Place.values().length) {
            return "";
        }
        return places.contains(Place.STATIC) ? "Only in static." : places.contains(Place.LASTING) ? "Only in an effect or in lasting, not in static." : "Only in an effect itself or in act, not in static or lasting.";
    }
}
