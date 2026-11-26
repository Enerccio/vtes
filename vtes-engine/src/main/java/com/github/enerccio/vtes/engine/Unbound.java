package com.github.enerccio.vtes.engine;

/**
 * A script names something never bound: a {@code choose} that had nothing to choose from ("choose up to thirteen
 * cards ... move one of the chosen cards to your hand" with none chosen). The statement that names it does nothing.
 */
final class Unbound extends Unsupported {
    Unbound(String what) {
        super(what);
    }
}
