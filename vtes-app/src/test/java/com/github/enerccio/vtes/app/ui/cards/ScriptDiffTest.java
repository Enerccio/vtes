package com.github.enerccio.vtes.app.ui.cards;

import org.junit.jupiter.api.Test;

import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** The change of a script, line by line. */
class ScriptDiffTest {

    private static String diff(String a, String b) {
        return ScriptDiff.shown(ScriptDiff.lines(a.replace(' ', '\n'), b.replace(' ', '\n'))).stream().map(l -> switch (l.kind()) {
            case SAME -> l.text();
            case IN -> "+" + l.text();
            case OUT -> "-" + l.text();
            case GAP -> "(" + l.text() + ")";
        }).collect(Collectors.joining(" "));
    }

    @Test
    void linesThatDiffer() {
        assertEquals("a -b +x c", diff("a b c", "a x c"));
        assertEquals("(3) d e f +x", diff("a b c d e f", "a b c d e f x"));
        assertEquals("-a -b +x +y", diff("a b", "x y"));
        assertEquals("+k a -b c d +e", diff("a b c d", "k a c d e"));
        assertEquals("(4)", diff("a b c d", "a b c d"));
        assertEquals("-a b c d (2) g h i -j", diff("a b c d e f g h i j", "b c d e f g h i"));
    }
}
