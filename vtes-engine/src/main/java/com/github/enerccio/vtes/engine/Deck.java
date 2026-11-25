package com.github.enerccio.vtes.engine;

import java.util.List;

/** A deck as card ids, one entry per copy. */
public record Deck(String name, List<Integer> crypt, List<Integer> library) {
    public Deck {
        crypt = List.copyOf(crypt);
        library = List.copyOf(library);
    }
}
