package com.github.enerccio.vtes.dsl.catalog;

import java.util.List;
import java.util.Map;

/**
 * A named point in the game a card can be used at ({@code when}), react to ({@code on}) or wait for
 * ({@code replace until}). Each timing binds the names its window provides (e.g. {@code action}, {@code referendum}).
 *
 * @param kind WINDOW: a timing window where cards are played (impulse applies); EVENT: something that happened, for
 *             triggers only; WINDOW_AND_EVENT: a point that is both (a player's phase: the window, and its start as an
 *             event; a successful block before block resolution)
 */
public record Timing(String name, Kind kind, List<Param> params, Map<String, Type> bindings, String doc) {

    public enum Kind { WINDOW, EVENT, WINDOW_AND_EVENT }

    public boolean usableAsWindow() {
        return kind != Kind.EVENT;
    }

    public boolean usableAsEvent() {
        return kind != Kind.WINDOW;
    }
}
