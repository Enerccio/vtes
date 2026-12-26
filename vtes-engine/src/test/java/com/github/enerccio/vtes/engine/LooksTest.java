package com.github.enerccio.vtes.engine;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Who may look at hidden cards is shown them, by their names, and nobody else is; and what a sampled copy of the game keeps of an uncontrolled region. */
class LooksTest {

    private static List<String> names(Scenario s, Game.Look l) {
        return l.cards().stream().map(c -> s.g.registry().get(c).name()).toList();
    }

    private static boolean reads(Scenario s, String who, String line) {
        return s.g.log(s.seat(who), 0).stream().anyMatch(line::equals);
    }

    /** Icarus, The Manchurian: "When Icarus bleeds a Methuselah successfully, you may look at that Methuselah's hand." */
    @Test
    void aHand() {
        Scenario s = Scenario.table("Anna", "Bob", "Cid");
        int icarus = s.ready("Anna", "Icarus, The Manchurian", 5);
        s.hand("Bob", "Deflection", "Blood Doll", "Deflection");
        s.turn("Anna", Phase.MINION).answer("Anna: bleed:" + icarus);
        while (s.g.looks(0).isEmpty()) {
            Question q = s.g.next();
            s.g.answer(q.kind().equals("effect.may") ? q.options().stream().filter(o -> !o.pass()).findFirst().orElseThrow().id()
                    : q.options().stream().filter(Question.Option::pass).findFirst().orElse(q.options().getFirst()).id());
        }
        Game.Look l = s.g.looks(0).getFirst();
        assertEquals(s.seat("Anna"), l.seat());
        assertEquals("Bob's hand", l.where());
        assertEquals(List.of("Deflection", "Blood Doll", "Deflection"), names(s, l));
        assertTrue(reads(s, "Anna", "Anna looks at Bob's hand: Deflection, Blood Doll, Deflection"), s.g.log(0, 0).toString());
        for (String other : List.of("Bob", "Cid")) {
            assertTrue(reads(s, other, "Anna looks at Bob's hand"));
            assertFalse(s.g.log(s.seat(other), 0).stream().anyMatch(x -> x.contains("Blood Doll")));
        }
        assertEquals(1, s.g.copy().looks(0).size());
        assertEquals(List.of(), s.g.sample(0, 1).looks(0), "a bot's copy has no history");
    }

    /** Brainwash: "Any minion may burn this card as a +1 stealth (D) action", in every copy with the hidden cards dealt again too: the vampire under it is another one there. */
    @Test
    void whatLiesOnAnUncontrolledVampire() {
        Scenario s = Scenario.table("Anna", "Bob");
        int lauren = s.ready("Anna", "Lauren", 3);
        for (String v : List.of("Tamoszius", "Ayelech", "Lauren")) {
            s.uncontrolled("Bob", v, 1);
        }
        s.crypt("Bob", "Lauren", "Lauren", "Ayelech", "Tamoszius");
        int wash = s.on("Bob", "Brainwash", s.g.player(s.seat("Bob")).cards(Zone.UNCONTROLLED).get(1));
        s.turn("Anna", Phase.MINION);
        s.g.next();
        assertTrue(Abilities.actions(s.g, 0, List.of(lauren)).stream().anyMatch(a -> a.card() == wash), Abilities.actions(s.g, 0, List.of(lauren)).toString());
        for (int seed = 0; seed < 50; seed++) {
            Game g = s.g.sample(0, seed);
            assertEquals(g.player(1).cards(Zone.UNCONTROLLED).get(1), g.card(wash).host());
            assertEquals(3, g.player(1).cards(Zone.UNCONTROLLED).size());
            assertEquals(1, g.cards().stream().filter(c -> c.attached().contains(wash)).count());
            assertTrue(Abilities.actions(g, 0, List.of(lauren)).stream().anyMatch(a -> a.card() == wash), "seed " + seed);
        }
    }
}
