package com.github.enerccio.vtes.engine;

/**
 * The kernel cannot run this part of a card's program yet. Legal-move generation leaves such a card out instead of
 * guessing (docs/design.md: tolerate unimplemented cards).
 */
final class Unsupported extends RuntimeException {
    Unsupported(String what) {
        super(what, null, false, false);
    }
}
