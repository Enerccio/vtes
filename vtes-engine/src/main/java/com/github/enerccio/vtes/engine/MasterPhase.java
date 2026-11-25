package com.github.enerccio.vtes.engine;

/**
 * One master phase action by default (Rulebook p. 18). Master cards are not playable yet, so with only "pass" left
 * the phase asks nothing.
 */
final class MasterPhase extends Task {

    @Override
    protected Step step(Game g) {
        return DONE;
    }
}
