package com.github.enerccio.vtes.scripts;

import com.github.enerccio.vtes.cards.CardType;
import com.github.enerccio.vtes.cards.DisciplineLevel;
import com.github.enerccio.vtes.dsl.compile.ScriptTraits;
import com.github.enerccio.vtes.dsl.ir.Ir;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The form and the script of a card change the same traits: neither destroys what the other wrote. */
class ScriptTraitsTest {

    private static Ir.Traits traits(List<CardType> types, String text, String pool, List<String> clans, Integer capacity) {
        return new Ir.Traits(types, text, pool, null, null, false, clans, List.of(), null, capacity, null, null, null, null, false, null, null, null, null, null);
    }

    private static Ir.Traits read(String script) {
        ScriptTraits.Read r = ScriptTraits.read(script);
        assertNull(r.problem(), script);
        return r.traits();
    }

    /** Every official script: read as the compiler reads it, unchanged when nothing is, and the same after all of it was taken out and written anew. */
    @Test
    void theOfficialScripts() {
        int n = 0;
        for (Map.Entry<String, String> s : CardScriptSources.load().entrySet()) {
            ScriptTraits.Read r = ScriptTraits.read(s.getValue());
            assertNull(r.problem(), s.getKey() + ": " + r.problem());
            assertEquals(s.getValue(), ScriptTraits.write(s.getValue(), r.name(), r.traits()), s.getKey());
            Ir.Traits none = traits(List.of(), "", null, List.of(), null);
            String bare = ScriptTraits.write(s.getValue(), "Another", none);
            assertEquals(none, read(bare), s.getKey());
            String again = ScriptTraits.write(bare, r.name(), r.traits());
            assertEquals(r.traits(), read(again), again);
            assertEquals(r.name(), ScriptTraits.read(again).name());
            n++;
        }
        assertTrue(n > 4000, "read " + n);
    }

    @Test
    void onlyWhatChangedIsWritten() {
        String script = """
                // my first card
                card 1000001 "Night \\"Owl\\"" {
                  traits {
                    text: \"""Gain 1 pool.\"""   // short
                    pool_cost: 2 // too dear?
                    /* the type */ type: [MASTER]
                    colour: "red"
                    capacity: 4
                  }
                  effect { gain_pool(you, 1) this is half written
                }
                """;
        ScriptTraits.Read r = ScriptTraits.read(script);
        assertEquals("Night \"Owl\"", r.name());
        assertEquals("2", r.traits().poolCost());
        Ir.Traits now = traits(List.of(CardType.MASTER), "Gain 2 pool.\r\nSay \"hoo\"", "3", List.of("Blood Brother", "Tremere"), null);
        String out = ScriptTraits.write(script, "Night Owl", now);
        assertEquals("""
                // my first card
                card 1000001 "Night Owl" {
                  traits {
                    text: \"""Gain 2 pool.
                Say "hoo" \"""   // short
                    pool_cost: 3 // too dear?
                    clan: Blood_Brother, Tremere
                    /* the type */ type: [MASTER]
                    colour: "red"
                  }
                  effect { gain_pool(you, 1) this is half written
                }
                """, out);
    }

    @Test
    void aBlockOnOneLine() {
        String s = "card 1000001 \"A\" { traits { type: [VAMPIRE] text: \"\"\"\u5b57 \ud83d\ude00\"\"\" } }";
        Ir.Traits t = new Ir.Traits(List.of(CardType.VAMPIRE), "x", null, null, null, false, List.of("Tremere"),
                List.of(List.of(DisciplineLevel.parse("aus").orElseThrow(), DisciplineLevel.parse("DOM").orElseThrow())), null, 5, null, null, null, null, false, null, null, null, null, null);
        assertEquals(t, read(ScriptTraits.write(s, "\u5b57", t)));
        assertEquals("card 1000001 \"\u5b57\" { traits { type: [VAMPIRE] clan: Tremere capacity: 5 disciplines: [aus] [DOM] text: \"\"\"x\"\"\" } }", ScriptTraits.write(s, "\u5b57", t));
    }

    /** What can't be read is left alone, and said. */
    @Test
    void locked() {
        for (String s : List.of("", "card x", "card 1 \"a\" { }", "card 1 \"a\" { traits { type: [MASTER]", "card 1 \"a\" { traits { type: [NOTHING] } }",
                "card 1 \"a\" { traits { capacity: many } }", "card 1 \"a\" { traits { type: [MASTER] type: [ACTION] } }", "card 1 \"a\" { traits { 5 } }",
                "card 1 \"a\" { traits { type: [MASTER] } traits { text: \"\"\"a\"\"\" } }", "card 1 \"a\" { traits { text: \"\"\"a } }")) {
            assertNotNull(ScriptTraits.read(s).problem(), s);
            assertNull(ScriptTraits.read(s).traits(), s);
        }
        assertEquals(3, ScriptTraits.read("card 1 \"a\" {\n traits {\n  capacity: many\n } }").line());
        assertNull(ScriptTraits.read("card 1 \"a\" { traits { } effect { ( }").problem(), "the rules don't matter");
    }
}
