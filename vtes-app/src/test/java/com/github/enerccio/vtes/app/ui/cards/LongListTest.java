package com.github.enerccio.vtes.app.ui.cards;

import com.vaadin.flow.component.html.Span;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** A list that comes in steps shows each of its items once and in their order. */
class LongListTest {

    private static List<String> shown(LongList<Integer> l) {
        return l.getChildren().filter(c -> c instanceof Span).map(c -> ((Span) c).getText()).toList();
    }

    private static List<String> first(int n) {
        return IntStream.range(0, n).mapToObj(String::valueOf).toList();
    }

    @Test
    void allOfItComesInSteps() {
        LongList<Integer> l = new LongList<>(IntStream.range(0, 45).boxed().toList(), i -> new Span(i + ""));
        assertEquals(first(20), shown(l));
        l.more();
        assertEquals(first(40), shown(l));
        assertEquals(41, l.getComponentCount(), "with its end, which asks for more");
        l.more();
        assertEquals(first(45), shown(l));
        assertEquals(45, l.getComponentCount(), "nothing more to ask for");
    }

    @Test
    void aShortOneHasNoEnd() {
        assertEquals(LongList.STEP, new LongList<>(IntStream.range(0, LongList.STEP).boxed().toList(), i -> new Span(i + "")).getComponentCount());
        assertEquals(0, new LongList<Integer>(List.of(), i -> new Span()).getComponentCount());
    }
}
