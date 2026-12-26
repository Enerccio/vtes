package com.github.enerccio.vtes.engine;

/** An option that was offered can't be taken: only in a {@linkplain Game#sample sample}, whose hidden cards are not those of the game the question comes from. */
public final class NotPossible extends RuntimeException {

    NotPossible(String option) {
        super(option + " is not possible");
    }
}
